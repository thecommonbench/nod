mod api;
mod number;
mod pack;
mod score;
mod store;

use api::{Published, Server};
use pack::Signer256;
use std::env;
use std::error::Error;
use std::net::SocketAddr;
use std::path::PathBuf;
use std::sync::{Arc, Mutex};
use std::time::{Duration, SystemTime, UNIX_EPOCH};
use store::Store;

const USAGE: &str = "nod-server serve | keygen | list <number> | unlist <number> | undecide <number>";
const REBUILD_EVERY: Duration = Duration::from_secs(3600);

pub fn now() -> i64 {
    SystemTime::now().duration_since(UNIX_EPOCH).expect("the clock is set").as_secs() as i64
}

fn setting(name: &str, default: &str) -> String {
    env::var(name).unwrap_or_else(|_| default.into())
}

#[tokio::main]
async fn main() -> Result<(), Box<dyn Error>> {
    let args: Vec<String> = env::args().skip(1).collect();
    let database = PathBuf::from(setting("NOD_DATABASE", "nod.db"));
    let decide = |number: &str, listed| -> Result<(), Box<dyn Error>> {
        let number = number::parse(number).ok_or("not a number Nod can list")?;
        Ok(Store::open(&database)?.decide(number, listed)?)
    };
    match args.iter().map(String::as_str).collect::<Vec<_>>()[..] {
        ["serve"] => serve(database).await,
        ["keygen"] => keygen(),
        ["list", number] => decide(number, Some(true)),
        ["unlist", number] => decide(number, Some(false)),
        ["undecide", number] => decide(number, None),
        _ => Err(USAGE.into()),
    }
}

fn keygen() -> Result<(), Box<dyn Error>> {
    let mut secret = [0; 32];
    getrandom::fill(&mut secret)?;
    let secret = base64::Engine::encode(&base64::prelude::BASE64_STANDARD, secret);
    println!(
        "Keep this secret, on the server only:\nNOD_SIGNING_KEY={secret}\n\nPut this in the app build:\nnod.key={}",
        Signer256::from_secret(&secret)?.public_key()
    );
    Ok(())
}

async fn serve(database: PathBuf) -> Result<(), Box<dyn Error>> {
    let signer = Signer256::from_secret(&env::var("NOD_SIGNING_KEY").map_err(|_| "NOD_SIGNING_KEY is not set; run nod-server keygen")?)?;
    let content_file = PathBuf::from(setting("NOD_CONTENT", "../content/content.json"));
    let mut content = std::fs::read_to_string(&content_file)?;
    // A second connection, so rebuilding the list never holds up incoming reports.
    let scorer = Store::open(&database)?;
    let mut listed = scorer.scammers(now())?;
    let server = Arc::new(Server {
        store: Mutex::new(Store::open(&database)?),
        numbers: Published::new(signer.numbers(&listed, now() as u64)),
        content: Published::new(signer.content(&content)?),
        visits: Mutex::default(),
        behind_proxy: env::var_os("NOD_BEHIND_PROXY").is_some(),
    });

    let shared = server.clone();
    std::thread::spawn(move || {
        loop {
            std::thread::sleep(REBUILD_EVERY);
            shared.visits.lock().unwrap().clear();
            match scorer.drop_old(now()).and_then(|()| scorer.scammers(now())) {
                // An unchanged list keeps its version, so phones don't download it again.
                Ok(fresh) if fresh != listed => {
                    shared.numbers.replace(signer.numbers(&fresh, now() as u64));
                    listed = fresh;
                }
                Ok(_) => {}
                Err(error) => eprintln!("kept the old list: {error}"),
            }
            match std::fs::read_to_string(&content_file) {
                Ok(fresh) if fresh != content => match signer.content(&fresh) {
                    Ok(pack) => {
                        shared.content.replace(pack);
                        content = fresh;
                    }
                    Err(error) => eprintln!("kept the old content: {error}"),
                },
                Ok(_) => {}
                Err(error) => eprintln!("kept the old content: {error}"),
            }
        }
    });

    let listener = tokio::net::TcpListener::bind(setting("NOD_ADDRESS", "127.0.0.1:8080")).await?;
    println!("listening on {}", listener.local_addr()?);
    axum::serve(listener, api::router(server).into_make_service_with_connect_info::<SocketAddr>())
        .with_graceful_shutdown(async { drop(tokio::signal::ctrl_c().await) })
        .await?;
    Ok(())
}
