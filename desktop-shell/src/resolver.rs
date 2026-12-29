use reqwest::blocking::Client;
use std::collections::HashMap;
use std::io::{self, Read};
use std::net::{IpAddr, Ipv4Addr, Ipv6Addr};
use std::sync::Mutex;
use std::time::{Duration, Instant};
use tauri::Url;

type Cache = HashMap<String, (Instant, Vec<IpAddr>)>;

pub struct Resolver {
    hosts: HashMap<String, IpAddr>,
    endpoint: Option<(Client, Url)>,
    strict: bool,
    cache: Mutex<Cache>,
}

fn invalid() -> io::Error {
    io::ErrorKind::InvalidData.into()
}

fn word(bytes: &[u8], offset: usize) -> io::Result<u16> {
    Ok(u16::from_be_bytes([*bytes.get(offset).ok_or_else(invalid)?, *bytes.get(offset + 1).ok_or_else(invalid)?]))
}

fn name(bytes: &[u8], at: &mut usize) -> io::Result<String> {
    let mut index = *at;
    let mut jumped = false;
    let mut value = String::new();
    for _ in 0..128 {
        let size = *bytes.get(index).ok_or_else(invalid)? as usize;
        if size >= 192 {
            let target = (word(bytes, index)? & 0x3fff) as usize;
            if target >= index {
                return Err(invalid());
            }
            if !jumped {
                *at = index + 2;
                jumped = true;
            }
            index = target;
            continue;
        }
        if size > 63 {
            return Err(invalid());
        }
        index += 1;
        if size == 0 {
            if !jumped {
                *at = index;
            }
            return Ok(value);
        }
        let part = bytes.get(index..index+size).ok_or_else(invalid)?;
        if !part.is_ascii() || part.contains(&b'.') {
            return Err(invalid());
        }
        if !value.is_empty() {
            value.push('.');
        }
        value.push_str(&String::from_utf8_lossy(part).to_ascii_lowercase());
        if value.len() > 253 {
            return Err(invalid());
        }
        index += size;
    }
    Err(invalid())
}

fn query(client: &Client, url: &Url, host: &str, kind: u16, budget: Duration) -> io::Result<(Vec<IpAddr>, u32)> {
    if budget.is_zero() || host.len() > 253 {
        return Err(invalid());
    }
    let mut data = vec![0,0,1,0,0,1,0,0,0,0,0,0];
    for label in host.split('.') {
        if label.is_empty() || label.len() > 63 || !label.is_ascii() {
            return Err(invalid());
        }
        data.push(label.len() as u8);
        data.extend_from_slice(label.as_bytes());
    }
    data.push(0);
    data.extend_from_slice(&kind.to_be_bytes());
    data.extend_from_slice(&[0,1]);
    let response = client.post(url.clone()).timeout(budget)
        .header("Content-Type", "application/dns-message")
        .header("Accept", "application/dns-message")
        .body(data).send().map_err(|_| invalid())?;
    if !response.status().is_success() {
        return Err(invalid());
    }
    let mut bytes = Vec::new();
    response.take(65536).read_to_end(&mut bytes)?;
    let flags = word(&bytes, 2)?;
    if bytes.len() > 65535 || word(&bytes,0)? != 0 || flags & 0xfa00 != 0x8000 ||
        word(&bytes,4)? != 1 || !matches!(flags & 15, 0 | 3) {
        return Err(invalid());
    }
    let mut index = 12;
    if name(&bytes, &mut index)? != host || word(&bytes,index)? != kind || word(&bytes,index+2)? != 1 {
        return Err(invalid());
    }
    index += 4;
    if flags & 15 == 3 {
        return Ok((Vec::new(), 20));
    }
    let mut aliases = HashMap::new();
    let mut records = Vec::new();
    let mut ttl = 600;
    for _ in 0..word(&bytes,6)?.min(128) {
        let owner = name(&bytes,&mut index)?;
        let record = word(&bytes,index)?;
        let class = word(&bytes,index+2)?;
        let life = (u32::from(word(&bytes,index+4)?) << 16) | u32::from(word(&bytes,index+6)?);
        let size = usize::from(word(&bytes,index+8)?);
        index += 10;
        let end = index + size;
        let value = bytes.get(index..end).ok_or_else(invalid)?;
        if class == 1 {
            ttl = ttl.min(life);
            if record == 5 {
                let alias = name(&bytes,&mut index)?;
                if index != end {
                    return Err(invalid());
                }
                aliases.insert(owner, alias);
            } else if record == kind {
                let ip = match (kind,size) {
                    (1,4) => IpAddr::V4(Ipv4Addr::from(<[u8;4]>::try_from(value).map_err(|_| invalid())?)),
                    (28,16) => IpAddr::V6(Ipv6Addr::from(<[u8;16]>::try_from(value).map_err(|_| invalid())?)),
                    _ => return Err(invalid()),
                };
                records.push((owner,ip));
            }
        }
        index = end;
    }
    let mut canonical = host;
    for _ in 0..16 {
        let Some(next) = aliases.get(canonical) else { break };
        canonical = next;
    }
    Ok((records.into_iter().filter_map(|(key,ip)| (key == canonical).then_some(ip)).collect(),ttl))
}

impl Resolver {
    pub fn new(project: &super::Project) -> Result<Self, Box<dyn std::error::Error>> {
        let config = &project.page["network"];
        let mut hosts = HashMap::new();
        if let Some(entries) = config["hosts"].as_object() {
            for (key,value) in entries {
                hosts.insert(key.to_ascii_lowercase(), value.as_str().ok_or_else(invalid)?.parse::<IpAddr>()?);
            }
        }
        let endpoint = if let Some(raw) = config["doh"].as_str() {
            let uri = Url::parse(raw)?;
            if uri.scheme() != "https" || uri.host().is_none() ||
                !uri.username().is_empty() || uri.password().is_some() || uri.fragment().is_some() {
                return Err(invalid().into());
            }
            Some((super::remote::client(None)?,uri))
        } else {
            None
        };
        Ok(Self { hosts, endpoint, strict:config["strict"] == true, cache:Mutex::new(HashMap::new()) })
    }

    pub fn required(&self, gecko: bool) -> bool {
        !self.hosts.is_empty() || !gecko && self.endpoint.is_some()
    }

    pub fn mapped(&self, host: &str) -> Option<IpAddr> {
        self.hosts.get(host.trim_end_matches('.')).copied()
    }

    pub fn lookup(&self, host: &str, budget: Duration) -> io::Result<Option<Vec<IpAddr>>> {
        let host = host.trim_end_matches('.');
        if let Some(ip) = self.mapped(host).or_else(|| host.parse().ok()) {
            return Ok(Some(vec![ip]));
        }
        let Some((client,uri)) = &self.endpoint else { return Ok(None) };
        if host == "localhost" || host.ends_with(".localhost") {
            return Ok(Some(vec![Ipv4Addr::LOCALHOST.into(),Ipv6Addr::LOCALHOST.into()]));
        }
        let now = Instant::now();
        if let Some((until, addresses)) = self.cache.lock().map_err(|_| invalid())?.get(host) {
            if *until > now {
                return Ok(Some(addresses.clone()));
            }
        }
        let (ipv4,ipv6) = std::thread::scope(|scope| {
            let ipv6 = scope.spawn(|| query(client,uri,host,28,budget));
            let ipv4 = query(client,uri,host,1,budget);
            (ipv4,ipv6.join().unwrap_or_else(|_| Err(invalid())))
        });
        if ipv4.is_err() && ipv6.is_err() {
            return if self.strict { Err(invalid()) } else { Ok(None) };
        }
        let mut ips = Vec::new();
        let mut ttl = 600;
        for (list,life) in [ipv4,ipv6].into_iter().flatten() {
            ttl = ttl.min(life);
            ips.extend(list);
        }
        if ttl > 0 && !ips.is_empty() {
            let mut cache = self.cache.lock().map_err(|_| invalid())?;
            if cache.len() >= 512 {
                cache.retain(|_,(until,_)| *until > now);
            }
            if cache.len() < 512 {
                cache.insert(host.to_owned(),(now+Duration::from_secs(u64::from(ttl)),ips.clone()));
            }
        }
        Ok(Some(ips))
    }
}
