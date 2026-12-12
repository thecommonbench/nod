use crate::number;
use crate::pack::Pack;
use crate::score::Tag;
use crate::store::Store;
use axum::body::Bytes;
use axum::extract::{ConnectInfo, DefaultBodyLimit, Path, Request, State};
use axum::http::{HeaderMap, Method, StatusCode, header};
use axum::middleware::{self, Next};
use axum::response::{IntoResponse, Response};
use axum::routing::{delete, get, post};
use axum::{Json, Router};
use serde::Deserialize;
use std::collections::HashMap;
use std::net::{IpAddr, Ipv6Addr, SocketAddr};
use std::sync::mpsc::SyncSender;
use std::sync::{Arc, Mutex, RwLock};
use tower_http::compression::CompressionLayer;

// Many phones in India share one address, so these only stop floods. Every phone checks for updates each hour, but few send reports.
const DOWNLOADS_PER_HOUR: u32 = 20_000;
const WRITES_PER_HOUR: u32 = 600;
const PUBLISH_BATCH: i64 = 100;

pub struct Published(RwLock<(u64, Bytes)>);

impl Published {
    pub fn new(pack: Pack) -> Self {
        Published(RwLock::new((pack.version, pack.bytes.into())))
    }

    pub fn replace(&self, pack: Pack) {
        *self.0.write().unwrap() = (pack.version, pack.bytes.into());
    }

    // Served from memory, and a phone that already has this version gets an empty reply.
    fn reply(&self, headers: &HeaderMap) -> Response {
        let (version, bytes) = self.0.read().unwrap().clone();
        let etag = format!("\"{version}\"");
        // Compression marks the tag as weak, so only the version inside is compared.
        if headers
            .get(header::IF_NONE_MATCH)
            .and_then(|v| v.to_str().ok())
            .is_some_and(|v| v.trim_start_matches("W/") == etag)
        {
            return (StatusCode::NOT_MODIFIED, [(header::ETAG, etag)]).into_response();
        }
        ([(header::ETAG, etag), (header::CONTENT_TYPE, "application/octet-stream".into())], bytes).into_response()
    }
}

pub struct Server {
    pub store: Mutex<Store>,
    pub numbers: Published,
    pub content: Published,
    pub publish: SyncSender<()>,
    // Addresses stay in memory, are never written down, and are cleared every hour.
    pub visits: Mutex<HashMap<(IpAddr, bool), u32>>,
    pub behind_proxy: bool,
}

pub fn router(server: Arc<Server>) -> Router {
    Router::new()
        .route("/v1/reports", post(report))
        .route("/v1/devices/{id}", delete(forget))
        .route(
            "/v1/numbers",
            get(|State(s): State<Arc<Server>>, headers: HeaderMap| async move { s.numbers.reply(&headers) }),
        )
        .route(
            "/v1/content",
            get(|State(s): State<Arc<Server>>, headers: HeaderMap| async move { s.content.reply(&headers) }),
        )
        .layer(middleware::from_fn_with_state(server.clone(), limit))
        .route("/health", get(|| async { "ok" }))
        .layer(CompressionLayer::new())
        .layer(DefaultBodyLimit::max(16 * 1024))
        .with_state(server)
}

async fn limit(State(server): State<Arc<Server>>, ConnectInfo(peer): ConnectInfo<SocketAddr>, request: Request, next: Next) -> Response {
    // The proxy appends the real address last; anything before it can be made up by the caller.
    let forwarded = request
        .headers()
        .get("x-forwarded-for")
        .and_then(|v| v.to_str().ok()?.rsplit(',').next()?.trim().parse().ok());
    let address = household(forwarded.filter(|_| server.behind_proxy).unwrap_or(peer.ip()));
    let write = request.method() != Method::GET;
    let visits = {
        let mut visits = server.visits.lock().unwrap();
        let count = visits.entry((address, write)).or_default();
        *count += 1;
        *count
    };
    if visits > if write { WRITES_PER_HOUR } else { DOWNLOADS_PER_HOUR } {
        StatusCode::TOO_MANY_REQUESTS.into_response()
    } else {
        next.run(request).await
    }
}

// One IPv6 customer gets a whole /64 and could use a new address for every request.
fn household(address: IpAddr) -> IpAddr {
    match address {
        IpAddr::V6(v6) => Ipv6Addr::from_bits(v6.to_bits() >> 64 << 64).into(),
        v4 => v4,
    }
}

#[derive(Deserialize)]
struct Upload {
    device: String,
    reports: Vec<Vote>,
}

#[derive(Deserialize)]
struct Vote {
    number: String,
    tag: Option<Tag>,
}

fn is_device(id: &str) -> bool {
    id.len() == 32 && id.bytes().all(|b| b.is_ascii_hexdigit())
}

async fn report(State(server): State<Arc<Server>>, Json(upload): Json<Upload>) -> Response {
    if !is_device(&upload.device) || upload.reports.len() > 50 {
        return StatusCode::BAD_REQUEST.into_response();
    }
    let mut results = vec!["invalid"; upload.reports.len()];
    let (indices, votes): (Vec<_>, Vec<_>) = upload
        .reports
        .iter()
        .enumerate()
        .filter_map(|(i, v)| Some((i, (number::parse(&v.number)?, v.tag))))
        .unzip();
    if votes.is_empty() {
        return Json(results).into_response();
    }
    match write(&server, move |store| {
        let accepted = store.report(&upload.device.to_ascii_lowercase(), &votes, crate::now())?;
        Ok((accepted, store.batch_ready(PUBLISH_BATCH)?))
    })
    .await
    {
        Ok((accepted, ready)) => {
            for (i, accepted) in indices.into_iter().zip(accepted) {
                results[i] = if accepted { "accepted" } else { "deferred" };
            }
            if ready {
                let _ = server.publish.try_send(());
            }
            Json(results).into_response()
        }
        Err(error) => error.into_response(),
    }
}

async fn forget(State(server): State<Arc<Server>>, Path(id): Path<String>) -> StatusCode {
    if !is_device(&id) {
        return StatusCode::BAD_REQUEST;
    }
    match write(&server, move |store| store.forget(&id.to_ascii_lowercase())).await {
        Ok(()) => {
            let _ = server.publish.try_send(());
            StatusCode::NO_CONTENT
        }
        Err(error) => error,
    }
}

// Disk work runs off the request threads, so downloads stay quick while reports are being saved.
async fn write<T: Send + 'static>(server: &Arc<Server>, work: impl FnOnce(&mut Store) -> rusqlite::Result<T> + Send + 'static) -> Result<T, StatusCode> {
    let server = server.clone();
    match tokio::task::spawn_blocking(move || work(&mut server.store.lock().unwrap())).await {
        Ok(Ok(value)) => Ok(value),
        Ok(Err(error)) => {
            eprintln!("could not save: {error}");
            Err(StatusCode::INTERNAL_SERVER_ERROR)
        }
        Err(error) => {
            eprintln!("could not complete write: {error}");
            Err(StatusCode::INTERNAL_SERVER_ERROR)
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::pack::{Signer256, tests::SECRET};
    use axum::body::{Body, to_bytes};
    use std::collections::BTreeSet;
    use tower::ServiceExt;

    fn server() -> Arc<Server> {
        let signer = Signer256::from_secret(SECRET).unwrap();
        Arc::new(Server {
            store: Mutex::new(Store::open(std::path::Path::new(":memory:")).unwrap()),
            numbers: Published::new(signer.numbers(&BTreeSet::from([447700900123]), 5)),
            content: Published::new(signer.content(include_str!("../../content/content.json")).unwrap()),
            publish: std::sync::mpsc::sync_channel(1).0,
            visits: Mutex::default(),
            behind_proxy: false,
        })
    }

    async fn send(server: &Arc<Server>, method: Method, path: &str, headers: &[(&str, &str)], body: &str) -> Response {
        let mut request = Request::builder()
            .method(method)
            .uri(path)
            .extension(ConnectInfo(SocketAddr::from(([10, 0, 0, 1], 1))));
        for (name, value) in headers {
            request = request.header(*name, *value);
        }
        router(server.clone())
            .oneshot(request.body(Body::from(body.to_string())).unwrap())
            .await
            .unwrap()
    }

    const JSON: &[(&str, &str)] = &[("content-type", "application/json")];

    #[tokio::test]
    async fn phones_only_download_what_changed() {
        let server = server();
        let first = send(&server, Method::GET, "/v1/numbers", &[], "").await;
        assert_eq!(first.headers()[header::ETAG], "\"5\"");
        assert!(!to_bytes(first.into_body(), usize::MAX).await.unwrap().is_empty());
        for tag in ["\"5\"", "W/\"5\""] {
            assert_eq!(
                send(&server, Method::GET, "/v1/numbers", &[("if-none-match", tag)], "").await.status(),
                StatusCode::NOT_MODIFIED
            );
        }
        assert_eq!(send(&server, Method::GET, "/v1/content", &[], "").await.status(), StatusCode::OK);
    }

    #[tokio::test]
    async fn reports_are_saved_and_junk_is_refused() {
        let server = server();
        let device = "a".repeat(32);
        let good = format!(
            r#"{{"device":"{device}","reports":[{{"number":"8765432109","tag":"LoanAgent"}},{{"number":"112","tag":"Scam"}},{{"number":"8765432100","tag":null}}]}}"#
        );
        let result = send(&server, Method::POST, "/v1/reports", JSON, &good).await;
        assert_eq!(result.status(), StatusCode::OK);
        assert_eq!(to_bytes(result.into_body(), usize::MAX).await.unwrap(), r#"["accepted","invalid","accepted"]"#);
        assert_eq!(
            send(&server, Method::DELETE, &format!("/v1/devices/{device}"), &[], "").await.status(),
            StatusCode::NO_CONTENT
        );
        for bad in [r#"{"device":"me","reports":[]}"#, "nonsense"] {
            assert!(send(&server, Method::POST, "/v1/reports", JSON, bad).await.status().is_client_error());
        }
    }

    #[tokio::test]
    async fn floods_are_stopped() {
        let server = server();
        let address = IpAddr::from([10, 0, 0, 1]);
        server.visits.lock().unwrap().insert((address, true), WRITES_PER_HOUR);
        assert_eq!(
            send(&server, Method::POST, "/v1/reports", JSON, "{}").await.status(),
            StatusCode::TOO_MANY_REQUESTS
        );
        // Someone flooding reports must not cut their neighbours off from the list.
        assert_eq!(send(&server, Method::GET, "/v1/numbers", &[], "").await.status(), StatusCode::OK);
        server.visits.lock().unwrap().insert((address, false), DOWNLOADS_PER_HOUR);
        assert_eq!(send(&server, Method::GET, "/v1/numbers", &[], "").await.status(), StatusCode::TOO_MANY_REQUESTS);
        // Without a proxy in front, the header is just something the caller typed.
        assert_eq!(
            send(&server, Method::GET, "/v1/numbers", &[("x-forwarded-for", "1.2.3.4")], "").await.status(),
            StatusCode::TOO_MANY_REQUESTS
        );
    }
}
