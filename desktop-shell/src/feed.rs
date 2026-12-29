use quick_xml::{Reader, events::Event, escape::unescape};
use serde_json::{json,Value};
use std::error::Error;
use tauri::Url;

type Result<T> = std::result::Result<T,Box<dyn Error>>;

fn xml(text:&str) -> Result<Vec<Value>> {
    let mut reader = Reader::from_str(text);
    reader.config_mut().expand_empty_elements = true;
    let mut depth = 0usize;
    let mut entry = None;
    let mut row = json!({});
    let mut field = "";
    let mut value = String::new();
    let mut rows = Vec::new();
    loop {
        match reader.read_event()? {
            Event::Start(node) => {
                depth += 1;
                if depth>64 {return Err("Feed nesting too deep".into());}
                let name = node.name().0.rsplit(':').next().unwrap_or_default();
                if entry.is_none() && matches!(name,"entry"|"item") {
                    entry = Some(depth);
                    row = json!({});
                } else if entry == Some(depth-1) {
                    field = match name {
                        "title" => "title",
                        "id"|"guid" => "id",
                        "link" => "url",
                        _ => "",
                    };
                    value.clear();
                    if field=="url" {
                        for attribute in node.attributes() {
                            let attr = attribute?;
                            if attr.key.0=="rel" && attr.value!="alternate" {field="";break;}
                            if attr.key.0=="href" {value = unescape(&attr.value)?.into_owned();}
                        }
                    }
                }
            }
            Event::End(_) => {
                if entry==Some(depth) {
                    rows.push(row.take());
                    entry=None;
                    if rows.len()==64 {break;}
                } else if depth>0 && entry==Some(depth-1) {
                    if !field.is_empty() && !value.trim().is_empty() {row[field]=json!(value.trim());}
                    field="";
                }
                depth=depth.checked_sub(1).ok_or("Invalid feed")?;
            }
            Event::Text(content) if !field.is_empty() => value.push_str(&content),
            Event::CData(content) if !field.is_empty() => value.push_str(&content),
            Event::GeneralRef(content) if !field.is_empty() => value.push_str(&unescape(&format!("&{};", &*content))?),
            Event::DocType(_) => return Err("Unsupported feed document type".into()),
            Event::Eof => {
                if depth!=0 {return Err("Incomplete feed".into());}
                break;
            }
            _ => {}
        }
    }
    if rows.is_empty() {return Err("No subscription entries".into());}
    Ok(rows)
}

pub fn articles(url:&Url,text:&str) -> Result<Vec<Value>> {
    let document=dom_query::Document::from(text);
    let base=document.select("base[href]").first().attr("href")
        .and_then(|value|url.join(&value).ok()).unwrap_or_else(||url.clone());
    if base.origin()!=url.origin() {return Err("External document base".into());}
    let mut rows=Vec::new();
    let mut seen=std::collections::HashSet::new();
    let selector=r#"h1 a[href], h2 a[href], h3 a[href], .entry-title a[href], a.u-url[href], a[rel~="bookmark"][href]"#;
    for article in document.select("article, .h-entry, .hentry").iter().take(128) {
        let anchor=article.select_single(selector);
        let Some(href)=anchor.attr("href") else {continue};
        let Ok(mut link)=base.join(&href) else {continue};
        link.set_fragment(None);
        let title=anchor.text().split_whitespace().collect::<Vec<_>>().join(" ");
        if title.is_empty() || link.origin()!=url.origin() || !link.username().is_empty() ||
            link.password().is_some() || link.query().is_some() || &link==url ||
            link.as_str().len()>2048 || !seen.insert(link.to_string()) {continue;}
        rows.push(json!({"title":title.chars().take(200).collect::<String>(),"body":"",
            "id":link.as_str(),"url":link.as_str()}));
        if rows.len()==64 {break;}
    }
    if rows.len()<2 {return Err("No public article list".into());}
    Ok(rows)
}

pub fn parse(url:&Url,text:&str) -> Result<Vec<Value>> {
    let text=text.trim_start_matches('\u{feff}').trim_start();
    let rows = if text.starts_with('<') {xml(text)?} else {
        let mut data:Value=serde_json::from_str(text)?;
        let list=if data["notifications"].is_array() {"notifications"} else {"items"};
        let rows = data[list].as_array_mut().ok_or("Not a notification feed")?;
        rows.truncate(64);
        std::mem::take(rows)
    };
    let mut result=Vec::new();
    for row in rows {
        let field=|names:&[&str]| names.iter().find_map(|name|match &row[*name] {
            Value::String(s) if !s.trim().is_empty()=>Some(s.trim().to_string()),
            Value::Number(n)=>Some(n.to_string()),
            _=>None,
        }).unwrap_or_default();
        let title=field(&["title"]);
        let body=field(&["body","summary"]);
        if title.is_empty() && body.is_empty() {continue;}
        let target=field(&["openUrl","url","clickUrl","link"]);
        let link=if target.is_empty() {None} else {
            url.join(&target).ok().filter(|u|u.origin()==url.origin() && u.username().is_empty() && u.password().is_none())
        };
        let mut id=field(&["id"]);
        if id.is_empty() {
            id=link.as_ref().map(|u|u.to_string()).unwrap_or_else(||super::offline::hash(&format!("{title}\n{body}")));
        }
        result.push(json!({"id":id,"title":title,"body":body,"url":link.map(|url|url.to_string())}));
    }
    Ok(result)
}
