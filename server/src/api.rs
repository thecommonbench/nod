use crate::number;
use crate::pack::Pack;
use crate::score::Tag;
use crate::store::Store;
use axum::body::Bytes;
use axum::extract::{ConnectInfo, DefaultBodyLimit, Path, Request, State};
use axum::http::{HeaderMap, StatusCode, header};
use axum::middleware::{self, Next};
use axum::response::{IntoResponse, Response};
use axum::routing::{delete, get, post};
use axum::{Json, Router};
use serde::Deserialize;
use std::collections::HashMap;
use std::net::{IpAddr, Ipv6Addr, SocketAddr};
use std::sync::{Arc, Mutex, RwLock};
use tower_http::compression::CompressionLayer;

// Many phones in India share one address, so this only stops floods.
const REQUESTS_PER_HOUR: u32 = 600;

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
            return StatusCode::NOT_MODIFIED.into_response();
        }
        ([(header::ETAG, etag), (header::CONTENT_TYPE, "application/octet-stream".into())], bytes).into_response()
    }
}

pub struct Server {
    pub store: Mutex<Store>,
    pub numbers: Published,
    pub content: Published,
    // Addresses stay in memory, are never written down, and are cleared every hour.
    pub visits: Mutex<HashMap<IpAddr, u32>>,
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
    let visits = {
        let mut visits = server.visits.lock().unwrap();
        let count = visits.entry(address).or_default();
        *count += 1;
        *count
    };
    if visits > REQUESTS_PER_HOUR {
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

async fn report(State(server): State<Arc<Server>>, Json(upload): Json<Upload>) -> StatusCode {
    if !is_device(&upload.device) {
        return StatusCode::BAD_REQUEST;
    }
    // Unusable numbers are skipped rather than refused, or the phone would keep retrying the whole batch.
    let votes: Vec<_> = upload.reports.iter().filter_map(|v| Some((number::parse(&v.number)?, v.tag))).collect();
    write(server, move |store| store.report(&upload.device, &votes, crate::now())).await
}

async fn forget(State(server): State<Arc<Server>>, Path(id): Path<String>) -> StatusCode {
    if !is_device(&id) {
        return StatusCode::BAD_REQUEST;
    }
    write(server, move |store| store.forget(&id)).await
}

// Disk work runs off the request threads, so downloads stay quick while reports are being saved.
async fn write(server: Arc<Server>, work: impl FnOnce(&mut Store) -> rusqlite::Result<()> + Send + 'static) -> StatusCode {
    match tokio::task::spawn_blocking(move || work(&mut server.store.lock().unwrap())).await {
        Ok(Ok(())) => StatusCode::NO_CONTENT,
        failed => {
            eprintln!("could not save: {failed:?}");
            StatusCode::INTERNAL_SERVER_ERROR
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::pack::{Signer256, tests::SECRET};
    use axum::body::{Body, to_bytes};
    use axum::http::Method;
    use std::collections::BTreeSet;
    use tower::ServiceExt;

    fn server() -> Arc<Server> {
        let signer = Signer256::from_secret(SECRET).unwrap();
        Arc::new(Server {
            store: Mutex::new(Store::open(std::path::Path::new(":memory:")).unwrap()),
            numbers: Published::new(signer.numbers(&BTreeSet::from([447700900123]), 5)),
            content: Published::new(signer.content(include_str!("../../content/content.json")).unwrap()),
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
        assert_eq!(send(&server, Method::POST, "/v1/reports", JSON, &good).await.status(), StatusCode::NO_CONTENT);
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
        server.visits.lock().unwrap().insert([10, 0, 0, 1].into(), REQUESTS_PER_HOUR);
        assert_eq!(send(&server, Method::GET, "/v1/numbers", &[], "").await.status(), StatusCode::TOO_MANY_REQUESTS);
        // Without a proxy in front, the header is just something the caller typed.
        assert_eq!(
            send(&server, Method::GET, "/v1/numbers", &[("x-forwarded-for", "1.2.3.4")], "").await.status(),
            StatusCode::TOO_MANY_REQUESTS
        );
    }
}
