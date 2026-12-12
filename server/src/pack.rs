use crate::number::Number;
use base64::{Engine, prelude::BASE64_STANDARD};
use p256::ecdsa::{Signature, SigningKey, signature::Signer};
use p256::pkcs8::EncodePublicKey;
use serde::Deserialize;
use std::collections::{BTreeMap, BTreeSet};

// What phones download: a signature line, a header line naming the kind and version, then the body.
// The signature covers the header too, so a file can't be passed off as another kind or a newer version.
pub struct Pack {
    pub version: u64,
    pub bytes: Vec<u8>,
}

// P-256 rather than Ed25519, because Android 10 can only check the former.
pub struct Signer256(SigningKey);

impl Signer256 {
    pub fn from_secret(secret: &str) -> Result<Self, String> {
        let bytes = BASE64_STANDARD.decode(secret.trim()).map_err(|e| e.to_string())?;
        SigningKey::from_slice(&bytes).map(Self).map_err(|e| e.to_string())
    }

    pub fn public_key(&self) -> String {
        BASE64_STANDARD.encode(self.0.verifying_key().to_public_key_der().expect("valid keys encode"))
    }

    fn seal(&self, kind: &str, version: u64, body: &[u8]) -> Pack {
        let mut signed = format!("{{\"kind\":\"{kind}\",\"version\":{version}}}\n").into_bytes();
        signed.extend_from_slice(body);
        let signature: Signature = self.0.sign(&signed);
        let mut bytes = BASE64_STANDARD.encode(signature.to_der()).into_bytes();
        bytes.push(b'\n');
        bytes.append(&mut signed);
        Pack { version, bytes }
    }

    // Sorted eight-byte numbers, which a phone can search on disk without loading the list.
    pub fn numbers(&self, numbers: &BTreeSet<Number>, version: u64) -> Pack {
        let body: Vec<u8> = numbers.iter().flat_map(|n| n.to_be_bytes()).collect();
        self.seal("numbers", version, &body)
    }

    // Refuses a broken file here, before it can reach a phone.
    pub fn content(&self, json: &str) -> Result<Pack, String> {
        let content: Content = serde_json::from_str(json).map_err(|e| e.to_string())?;
        content.check()?;
        Ok(self.seal("content", content.version, json.as_bytes()))
    }
}

#[derive(Deserialize)]
#[serde(deny_unknown_fields)]
struct Content {
    version: u64,
    verified: Vec<String>,
    promotion: Vec<String>,
    // Replacement app texts by language and name, for fixing wording without an app update.
    texts: BTreeMap<String, BTreeMap<String, String>>,
    guides: Vec<Guide>,
}

#[derive(Deserialize)]
#[serde(deny_unknown_fields)]
struct Guide {
    id: String,
    #[expect(dead_code, reason = "read only to check its spelling")]
    tone: Tone,
    strong: Vec<String>,
    weak: Vec<String>,
    text: BTreeMap<String, GuideText>,
}

#[derive(Deserialize)]
#[serde(rename_all = "snake_case")]
enum Tone {
    Scam,
    Suspicious,
}

#[derive(Deserialize)]
#[serde(deny_unknown_fields)]
#[expect(dead_code, reason = "read only to check that every field is there")]
struct GuideText {
    phrase: String,
    who: String,
    summary: String,
    never: String,
    giveaway: String,
    act: String,
    story: String,
    flags: String,
    verdict: String,
    why: String,
}

impl Content {
    fn check(&self) -> Result<(), String> {
        let series = |list: &[String]| !list.is_empty() && list.iter().all(|s| s.len() >= 3 && s.bytes().all(|b| b.is_ascii_digit()));
        if !series(&self.verified) || !series(&self.promotion) {
            return Err("number series must be at least three digits".into());
        }
        // The app opens these two by name from a caller's details.
        for id in ["arrest", "abroad"] {
            if !self.guides.iter().any(|g| g.id == id) {
                return Err(format!("the {id} guide is missing"));
            }
        }
        if let Some(language) = self.texts.keys().find(|l| !["en", "ta"].contains(&l.as_str())) {
            return Err(format!("unknown language {language}"));
        }
        for guide in &self.guides {
            if guide.strong.is_empty() || guide.strong.iter().chain(&guide.weak).any(|w| w.trim().is_empty() || *w != w.to_lowercase()) {
                return Err(format!("{}: matching words must be present and lowercase", guide.id));
            }
            if !guide.text.keys().map(String::as_str).eq(["en", "ta"]) {
                return Err(format!("{}: needs English and Tamil text", guide.id));
            }
        }
        Ok(())
    }
}

#[cfg(test)]
pub mod tests {
    use super::*;
    use p256::ecdsa::{VerifyingKey, signature::Verifier};
    use p256::pkcs8::DecodePublicKey;

    pub const SECRET: &str = "AQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQE=";

    // Checks a file the way a phone does and returns its header and body.
    pub fn open(bytes: &[u8], public_key: &str) -> (String, Vec<u8>) {
        let line = |from: usize| from + bytes[from..].iter().position(|&b| b == b'\n').unwrap();
        let first = line(0);
        let second = line(first + 1);
        let key = VerifyingKey::from_public_key_der(&BASE64_STANDARD.decode(public_key).unwrap()).unwrap();
        let signature = Signature::from_der(&BASE64_STANDARD.decode(&bytes[..first]).unwrap()).unwrap();
        key.verify(&bytes[first + 1..], &signature).unwrap();
        (String::from_utf8(bytes[first + 1..second].to_vec()).unwrap(), bytes[second + 1..].to_vec())
    }

    #[test]
    fn numbers_are_signed_and_sorted() {
        let signer = Signer256::from_secret(SECRET).unwrap();
        let pack = signer.numbers(&BTreeSet::from([447700900123, 12025550123]), 7);
        let (header, body) = open(&pack.bytes, &signer.public_key());
        assert_eq!(header, r#"{"kind":"numbers","version":7}"#);
        assert_eq!(body, [12025550123_i64.to_be_bytes(), 447700900123_i64.to_be_bytes()].concat());
    }

    #[test]
    fn the_shipped_content_is_valid() {
        let signer = Signer256::from_secret(SECRET).unwrap();
        signer.content(include_str!("../../content/content.json")).unwrap();
    }

    #[test]
    fn broken_content_is_refused() {
        let signer = Signer256::from_secret(SECRET).unwrap();
        assert!(signer.content("{}").is_err());
        assert!(
            signer
                .content(&include_str!("../../content/content.json").replace("\"arrest\"", "\"other\""))
                .is_err()
        );
    }
}
