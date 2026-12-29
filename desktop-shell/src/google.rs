use super::{actions,remote};
use base64::{engine::general_purpose::URL_SAFE_NO_PAD as B64,Engine};
use ring::{rand::{SecureRandom,SystemRandom},signature};
use serde::Deserialize;
use serde_json::{json,Value};
use sha2::{Digest,Sha256};
use std::{io::Read,sync::atomic::{AtomicBool,Ordering},time::{Duration,Instant,SystemTime,UNIX_EPOCH}};
use tauri::Url;
use tiny_http::{Method,Response,Server};

#[derive(Deserialize,Clone)]
#[serde(deny_unknown_fields)]
pub struct Client {
    id: String,
    secret: String,
    complete: String,
}

type Result<T> = std::result::Result<T,&'static str>;

pub fn random() -> Result<String> {
    let mut bytes = [0;32];
    SystemRandom::new().fill(&mut bytes).map_err(|_|"RANDOM")?;
    Ok(B64.encode(bytes))
}

fn read(response: reqwest::blocking::Response) -> Result<Value> {
    if !response.status().is_success() { return Err("GOOGLE_HTTP"); }
    let mut bytes = Vec::new();
    response.take(256*1024).read_to_end(&mut bytes).map_err(|_|"NETWORK")?;
    serde_json::from_slice(&bytes).map_err(|_|"INVALID_RESPONSE")
}

fn decode(value:&str) -> Result<Vec<u8>> {
    B64.decode(value).map_err(|_|"INVALID_TOKEN")
}

fn verify(http:&reqwest::blocking::Client,token:&str,id:&str,nonce:&str) -> Result<Value> {
    let segments:Vec<_> = token.split('.').collect();
    if segments.len()!=3 || token.len()>24576 { return Err("INVALID_TOKEN"); }
    let header:Value = serde_json::from_slice(&decode(segments[0])?).map_err(|_|"INVALID_TOKEN")?;
    let kid = header["kid"].as_str().ok_or("INVALID_TOKEN")?;
    if header["alg"]!="RS256" { return Err("INVALID_TOKEN"); }
    let keys = read(http.get("https://www.googleapis.com/oauth2/v3/certs").send().map_err(|_|"NETWORK")?)?;
    let key = keys["keys"].as_array().and_then(|list|list.iter().find(|k|k["kid"]==kid &&
        k["kty"]=="RSA" && k["alg"]=="RS256" && k["use"]=="sig")).ok_or("INVALID_SIGNATURE")?;
    let n = decode(key["n"].as_str().ok_or("INVALID_KEY")?)?;
    let e = decode(key["e"].as_str().ok_or("INVALID_KEY")?)?;
    signature::RsaPublicKeyComponents{n:&n,e:&e}.verify(&signature::RSA_PKCS1_2048_8192_SHA256,
        format!("{}.{}",segments[0],segments[1]).as_bytes(),&decode(segments[2])?).map_err(|_|"INVALID_SIGNATURE")?;
    let claims:Value = serde_json::from_slice(&decode(segments[1])?).map_err(|_|"INVALID_TOKEN")?;
    let now = SystemTime::now().duration_since(UNIX_EPOCH).map_err(|_|"CLOCK")?.as_secs();
    if !matches!(claims["iss"].as_str(),Some("accounts.google.com"|"https://accounts.google.com")) ||
        claims["aud"]!=id || claims["nonce"]!=nonce || claims["exp"].as_u64().unwrap_or(0)<=now ||
        claims["iat"].as_u64().is_none_or(|time|time>now+120) || claims["sub"].as_str().is_none_or(str::is_empty) {
        return Err("INVALID_CLAIMS");
    }
    Ok(json!({"ok":true,"idToken":token,"displayName":claims["name"],"profilePictureUri":claims["picture"],
        "googleUserId":claims["sub"]}))
}

impl Client {
    fn authorize(&self) -> Result<Value> {
        let server = Server::http("127.0.0.1:0").map_err(|_|"LOOPBACK")?;
        let authority = server.server_addr().to_ip().ok_or("LOOPBACK")?.to_string();
        let callback = format!("http://{authority}/");
        let state = random()?;
        let verifier = random()?;
        let nonce = random()?;
        let challenge = B64.encode(Sha256::digest(verifier.as_bytes()));
        let mut auth = Url::parse("https://accounts.google.com/o/oauth2/v2/auth").map_err(|_|"URL")?;
        auth.query_pairs_mut().append_pair("client_id",&self.id).append_pair("redirect_uri",&callback)
            .append_pair("response_type","code").append_pair("scope","openid email profile")
            .append_pair("state",&state).append_pair("nonce",&nonce).append_pair("prompt","select_account")
            .append_pair("code_challenge",&challenge).append_pair("code_challenge_method","S256");
        actions::launch(&auth).map_err(|_|"BROWSER")?;
        let end = Instant::now()+Duration::from_secs(180);
        let code = loop {
            let Some(wait) = end.checked_duration_since(Instant::now()) else {return Err("TIMEOUT")};
            let Some(req) = server.recv_timeout(wait).map_err(|_|"LOOPBACK")? else {return Err("TIMEOUT")};
            let pairs:Vec<_> = url::form_urlencoded::parse(req.url().split_once('?').map_or("",|p|p.1).as_bytes()).into_owned().collect();
            if req.method()!=&Method::Get || !req.url().starts_with("/?") ||
                !req.headers().iter().any(|h|h.field.equiv("Host") && h.value.as_str()==authority) ||
                !pairs.iter().any(|(k,v)|k=="state" && v==&state) {
                req.respond(Response::empty(404)).map_err(|_|"LOOPBACK")?;
                continue;
            }
            req.respond(Response::from_string(self.complete.clone())).map_err(|_|"LOOPBACK")?;
            break pairs.into_iter().find(|(k,_)|k=="code").ok_or("CANCELLED")?.1;
        };
        let http = remote::client(None).map_err(|_|"NETWORK")?;
        let mut body = url::form_urlencoded::Serializer::new(String::new());
        body.append_pair("client_id",&self.id).append_pair("code",&code).append_pair("redirect_uri",&callback)
            .append_pair("code_verifier",&verifier).append_pair("grant_type","authorization_code");
        if !self.secret.is_empty() { body.append_pair("client_secret",&self.secret); }
        let response = read(http.post("https://oauth2.googleapis.com/token").header("content-type","application/x-www-form-urlencoded")
            .body(body.finish()).send().map_err(|_|"NETWORK")?)?;
        verify(&http,response["id_token"].as_str().ok_or("NO_ID_TOKEN")?,&self.id,&nonce)
    }

    pub fn sign_in(&self) -> Value {
        static BUSY:AtomicBool = AtomicBool::new(false);
        if BUSY.swap(true,Ordering::AcqRel) { return json!({"ok":false,"error":"BUSY","message":"BUSY"}); }
        let result = self.authorize();
        BUSY.store(false,Ordering::Release);
        result.unwrap_or_else(|code|json!({"ok":false,"error":code,"message":code}))
    }
}
