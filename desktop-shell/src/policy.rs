use super::Project;
use base64::{engine::general_purpose::STANDARD, Engine};
use std::{error::Error, sync::Arc};
use tauri::{Url, WebviewWindow};

#[derive(Clone)]
pub struct Policy {
    origin: String,
    camera: bool,
    microphone: bool,
    location: bool,
    notifications: bool,
    popup: bool,
    #[cfg(windows)]
    pack: Option<Arc<super::static_pack::Pack>>,
    #[cfg(target_os = "linux")]
    labels: serde_json::Value,
    #[cfg(target_os = "linux")]
    autoplay: bool,
    #[cfg(windows)]
    verifier: Option<Arc<rustls::client::WebPkiServerVerifier>>,
    #[cfg(target_os = "macos")]
    anchors: String,
    #[cfg(target_os = "macos")]
    system: bool,
    #[cfg(target_os = "macos")]
    port: u16,
    #[cfg(target_os = "macos")]
    identity: bool,
    #[cfg(windows)]
    routed: bool,
}

impl Policy {
    pub fn new(
        project: &Project,
        _pack: Option<Arc<super::static_pack::Pack>>,
    ) -> Result<Self, Box<dyn Error>> {
        let desktop = &project.page["desktop"];
        let network = &project.page["network"];
        let origin = if let Some(raw) = project.site_origin.as_ref().or(project.url.as_ref()) {
            Url::parse(raw)?.origin().ascii_serialization()
        } else if cfg!(windows) {
            "http://tauri.localhost".into()
        } else {
            "tauri://localhost".into()
        };
        let mut roots = rustls::RootCertStore::empty();
        for item in network["anchors"].as_array().into_iter().flatten() {
            let der = STANDARD.decode(item.as_str().ok_or("Invalid CA")?)?;
            if der.len() > 262144 || roots.len() >= 128 {
                return Err("Invalid trust store".into());
            }
            roots.add(der.into())?;
        }
        let system = network["systemTrust"] != false;
        if !system && roots.is_empty() {
            return Err("Missing project CA".into());
        }
        #[cfg(windows)]
        let verifier = if roots.is_empty() {
            None
        } else {
            Some(
                rustls::client::WebPkiServerVerifier::builder_with_provider(
                    Arc::new(roots),
                    Arc::new(rustls::crypto::ring::default_provider()),
                )
                .build()?,
            )
        };
        Ok(Self {
            origin,
            camera: desktop["camera"] == true,
            microphone: desktop["microphone"] == true,
            location: desktop["geo"] == true,
            notifications: network["notifications"] == true,
            popup: false,
            #[cfg(windows)]
            pack: _pack,
            #[cfg(target_os = "linux")]
            labels: desktop["labels"].clone(),
            #[cfg(target_os = "linux")]
            autoplay: project.autoplay,
            #[cfg(windows)]
            verifier,
            #[cfg(target_os = "macos")]
            anchors: network["anchors"]
                .as_array()
                .map(|_| network["anchors"].to_string())
                .unwrap_or_else(|| "[]".into()),
            #[cfg(target_os = "macos")]
            system,
            #[cfg(target_os = "macos")]
            port: project
                .proxy
                .as_ref()
                .filter(|u| u.scheme() == "http" && u.host_str() == Some("127.0.0.1"))
                .and_then(Url::port)
                .unwrap_or(0),
            #[cfg(target_os = "macos")]
            identity: network["clientIdentity"].is_array(),
            #[cfg(windows)]
            routed: !system || network["clientIdentity"].is_array() || network["http3"] == true,
        })
    }

    pub fn child(&self) -> Self {
        Self {
            popup: true,
            ..self.clone()
        }
    }

    pub fn script(&self, project: &Project) -> String {
        let desktop = &project.page["desktop"];
        let options = serde_json::json!({"origin":self.origin,"popup":self.popup,
            "camera":self.camera,"microphone":self.microphone,"location":self.location,
            "notifications":self.notifications,"ask":desktop["askGeo"],"coarse":desktop["accuracy"]=="COARSE",
            "label":desktop["labels"]["location"]});
        format!("({})({options});", include_str!("frame-policy.js"))
    }

    pub fn install(&self, window: &WebviewWindow) -> Result<(), Box<dyn Error>> {
        let policy = self.clone();
        let (tx, rx) = std::sync::mpsc::sync_channel(1);
        window.with_webview(move |view| {
            let result = policy.attach(view).map_err(|e| e.to_string());
            let _ = tx.send(result);
        })?;
        rx.recv_timeout(std::time::Duration::from_secs(5))
            .map_err(|_| "Could not attach WebView policy")??;
        Ok(())
    }

    #[cfg(windows)]
    fn valid(&self, url: &str, chain: &[rustls::pki_types::CertificateDer<'_>]) -> bool {
        use rustls::{
            client::danger::ServerCertVerifier,
            pki_types::{ServerName, UnixTime},
        };
        let Some(verifier) = &self.verifier else {
            return false;
        };
        let Ok(uri) = Url::parse(url) else {
            return false;
        };
        if uri.scheme() != "https" || !uri.username().is_empty() || uri.password().is_some() {
            return false;
        }
        let Some(host) = uri.host_str() else {
            return false;
        };
        let Ok(name) = ServerName::try_from(host.trim_matches(['[', ']'])) else {
            return false;
        };
        let Some((leaf, issuers)) = chain.split_first() else {
            return false;
        };
        verifier
            .verify_server_cert(leaf, issuers, &name, &[], UnixTime::now())
            .is_ok()
    }

    #[cfg(target_os = "linux")]
    fn attach(self, platform: tauri::webview::PlatformWebview) -> Result<(), Box<dyn Error>> {
        use gtk::prelude::{Cast, DialogExt, GtkWindowExt, WidgetExt};
        use webkit2gtk::{
            GeolocationPermissionRequest, NotificationPermissionRequest, PermissionRequestExt,
            UserMediaPermissionRequest, UserMediaPermissionRequestExt, WebViewExt,
        };
        use webkit2gtk::SettingsExt;
        let view = platform.inner();
        let settings = WebViewExt::settings(&view).ok_or("Missing WebKit settings")?;
        settings.set_media_playback_requires_user_gesture(!self.autoplay);
        let policy = self.clone();
        view.connect_permission_request(move |web, request| {
            let mut labels = Vec::new();
            let enabled = if let Some(media) = request.downcast_ref::<UserMediaPermissionRequest>()
            {
                let audio = media.is_for_audio_device();
                let video = media.is_for_video_device();
                if audio {
                    labels.push("microphone");
                }
                if video {
                    labels.push("camera");
                }
                (audio || video) && (!audio || policy.microphone) && (!video || policy.camera)
            } else if request
                .downcast_ref::<GeolocationPermissionRequest>()
                .is_some()
            {
                labels.push("location");
                policy.location
            } else if request
                .downcast_ref::<NotificationPermissionRequest>()
                .is_some()
            {
                labels.push("notice");
                policy.notifications
            } else {
                return false;
            };
            let trusted = |url: &str| {
                if policy.origin == "tauri://localhost" {
                    url.starts_with("tauri://localhost/")
                } else {
                    Url::parse(url).is_ok_and(|u| u.origin().ascii_serialization() == policy.origin)
                }
            };
            let Some(uri) = web.uri() else {
                request.deny();
                return true;
            };
            if !enabled || policy.popup || !trusted(&uri) {
                request.deny();
                return true;
            }
            let Some(parent) = web
                .toplevel()
                .and_then(|p| p.downcast::<gtk::Window>().ok())
            else {
                request.deny();
                return true;
            };
            let message = labels
                .iter()
                .map(|key| policy.labels[*key].as_str().unwrap_or(key))
                .collect::<Vec<_>>()
                .join(" + ");
            let dialog = gtk::MessageDialog::new(
                Some(&parent),
                gtk::DialogFlags::MODAL,
                gtk::MessageType::Question,
                gtk::ButtonsType::YesNo,
                &format!("{}\n{} ?", policy.origin, message),
            );
            dialog.set_default_response(gtk::ResponseType::No);
            let allow = dialog.run() == gtk::ResponseType::Yes && web.uri().as_ref() == Some(&uri);
            dialog.close();
            if allow {
                request.allow()
            } else {
                request.deny()
            }
            true
        });
        super::web_transport::register(WebViewExt::context(&view).ok_or("Missing WebKit context")?);
        Ok(())
    }

    #[cfg(target_os = "macos")]
    fn attach(self, platform: tauri::webview::PlatformWebview) -> Result<(), Box<dyn Error>> {
        extern "C" {
            fn wta_bind_policy(
                view: *mut std::ffi::c_void,
                anchors: *const u8,
                size: usize,
                origin: *const std::ffi::c_char,
                flags: u32,
                port: u16,
            ) -> bool;
        }
        let origin = std::ffi::CString::new(self.origin)?;
        let flags = self.system as u32
            | (self.camera as u32) << 1
            | (self.microphone as u32) << 2
            | (self.popup as u32) << 3
            | (self.identity as u32) << 4;
        if !unsafe {
            wta_bind_policy(
                platform.inner().cast(),
                self.anchors.as_ptr(),
                self.anchors.len(),
                origin.as_ptr(),
                flags,
                self.port,
            )
        } {
            return Err("Cannot install WKWebView policy".into());
        }
        Ok(())
    }
}

#[cfg(windows)]
impl Policy {
    fn attach(self, platform: tauri::webview::PlatformWebview) -> Result<(), Box<dyn Error>> {
        use rustls::pki_types::{pem::PemObject, CertificateDer};
        use webview2_com::{
            take_pwstr, Microsoft::Web::WebView2::Win32::*, PermissionRequestedEventHandler,
            ServerCertificateErrorDetectedEventHandler,
        };
        use windows::core::{Interface, PWSTR};
        let permissions = self.clone();
        unsafe {
            let view = platform.controller().CoreWebView2()?;
            let mut cookie = 0;
            view.add_PermissionRequested(
                &PermissionRequestedEventHandler::create(Box::new(move |sender, args| {
                    let Some(args) = args else { return Ok(()) };
                    let mut kind = COREWEBVIEW2_PERMISSION_KIND::default();
                    args.PermissionKind(&mut kind)?;
                    let enabled = match kind {
                        COREWEBVIEW2_PERMISSION_KIND_CAMERA => permissions.camera,
                        COREWEBVIEW2_PERMISSION_KIND_MICROPHONE => permissions.microphone,
                        COREWEBVIEW2_PERMISSION_KIND_GEOLOCATION => permissions.location,
                        COREWEBVIEW2_PERMISSION_KIND_NOTIFICATIONS => permissions.notifications,
                        COREWEBVIEW2_PERMISSION_KIND_CLIPBOARD_READ => true,
                        _ => return Ok(()),
                    };
                    let mut uri = PWSTR::null();
                    let mut top = PWSTR::null();
                    let matches = |s: String| {
                        Url::parse(&s)
                            .is_ok_and(|u| u.origin().ascii_serialization() == permissions.origin)
                    };
                    let trusted = enabled
                        && !permissions.popup
                        && args.Uri(&mut uri).is_ok()
                        && matches(take_pwstr(uri))
                        && sender.is_some_and(|web| {
                            web.Source(&mut top).is_ok() && matches(take_pwstr(top))
                        });
                    if !trusted {
                        if let Ok(request) =
                            args.cast::<ICoreWebView2PermissionRequestedEventArgs3>()
                        {
                            request.SetSavesInProfile(false)?;
                        }
                        args.SetState(COREWEBVIEW2_PERMISSION_STATE_DENY)?;
                    }
                    Ok(())
                })),
                &mut cookie,
            )?;
            if !self.popup {
                if let Some(pack) = &self.pack {
                    pack.register(&view, platform.environment(), &self.origin)?;
                }
            }
            if !self.routed && self.verifier.is_none() {
                return Ok(());
            }
            view.cast::<ICoreWebView2_14>()?
                .add_ServerCertificateErrorDetected(
                    &ServerCertificateErrorDetectedEventHandler::create(Box::new(
                        move |_, args| {
                            let Some(args) = args else { return Ok(()) };
                            args.SetAction(COREWEBVIEW2_SERVER_CERTIFICATE_ERROR_ACTION_CANCEL)?;
                            let mut status = COREWEBVIEW2_WEB_ERROR_STATUS::default();
                            args.ErrorStatus(&mut status)?;
                            if status != COREWEBVIEW2_WEB_ERROR_STATUS_CERTIFICATE_IS_INVALID {
                                return Ok(());
                            }
                            let mut ptr = PWSTR::null();
                            args.RequestUri(&mut ptr)?;
                            let url = take_pwstr(ptr);
                            let leaf = args.ServerCertificate()?;
                            leaf.ToPemEncoding(&mut ptr)?;
                            let Ok(end) =
                                CertificateDer::from_pem_slice(take_pwstr(ptr).as_bytes())
                            else {
                                return Ok(());
                            };
                            if self.routed {
                                if Url::parse(&url)
                                    .ok()
                                    .and_then(|url| url.host_str().map(str::to_owned))
                                    .is_some_and(|host| {
                                        super::web_transport::session_certificate(
                                            &host,
                                            end.as_ref(),
                                        )
                                    })
                                {
                                    args.SetAction(
                                        COREWEBVIEW2_SERVER_CERTIFICATE_ERROR_ACTION_ALWAYS_ALLOW,
                                    )?;
                                }
                                return Ok(());
                            }
                            let mut chain = vec![end];
                            let issuers = leaf.PemEncodedIssuerCertificateChain()?;
                            let mut count = 0;
                            issuers.Count(&mut count)?;
                            if count > 16 {
                                return Ok(());
                            }
                            for index in 0..count {
                                issuers.GetValueAtIndex(index, &mut ptr)?;
                                let Ok(issuer) =
                                    CertificateDer::from_pem_slice(take_pwstr(ptr).as_bytes())
                                else {
                                    return Ok(());
                                };
                                chain.push(issuer);
                            }
                            if self.valid(&url, &chain) {
                                args.SetAction(
                                    COREWEBVIEW2_SERVER_CERTIFICATE_ERROR_ACTION_ALWAYS_ALLOW,
                                )?;
                            }
                            Ok(())
                        },
                    )),
                    &mut cookie,
                )?;
        }
        Ok(())
    }
}
