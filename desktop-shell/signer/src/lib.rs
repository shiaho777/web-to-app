use apple_codesign::{SigningSettings, UnifiedSigner};
use jni::objects::{JObject, JString};
use jni::JNIEnv;
use std::panic::{catch_unwind, AssertUnwindSafe};
use std::path::Path;

fn sign(path: &Path) -> Result<(), String> {
    if !path.join("Contents/Info.plist").is_file() {
        return Err("Missing macOS bundle metadata".into());
    }
    UnifiedSigner::new(SigningSettings::default())
        .sign_path_in_place(path)
        .map_err(|error| format!("macOS bundle signing failed: {error}"))
}

#[no_mangle]
pub extern "system" fn Java_com_webtoapp_core_desktopbuilder_MacOsSigner_sign(
    mut env: JNIEnv,
    _receiver: JObject,
    path: JString,
) {
    let result = catch_unwind(AssertUnwindSafe(|| {
        let path: String = env.get_string(&path).map_err(|e| e.to_string())?.into();
        sign(Path::new(&path))
    }))
    .unwrap_or_else(|_| Err("macOS bundle signing panicked".into()));
    if let Err(error) = result {
        let _ = env.throw_new("java/io/IOException", error);
    }
}
