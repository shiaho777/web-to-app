fn main() {
    if std::env::var("CARGO_CFG_TARGET_OS").as_deref() == Ok("macos") {
        println!("cargo:rerun-if-changed=src/policy.m");
        println!("cargo:rerun-if-changed=src/identity.m");
        println!("cargo:rerun-if-changed=src/profile_trust.c");
        cc::Build::new()
            .file("src/policy.m")
            .file("src/identity.m")
            .file("src/profile_trust.c")
            .flag("-fobjc-arc")
            .compile("desktop_policy");
        println!("cargo:rustc-link-lib=framework=Network");
        println!("cargo:rustc-link-lib=framework=Security");
        println!("cargo:rustc-link-lib=framework=SecurityInterface");
    }
    tauri_build::build()
}
