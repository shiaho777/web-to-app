import argparse
import io
import struct
import subprocess
import zipfile
from pathlib import Path


ABIS = {"arm64-v8a": (2, 183), "armeabi-v7a": (1, 40), "x86": (1, 3), "x86_64": (2, 62)}
BRIDGE = b"Java_com_webtoapp_core_linux_StaticExecBridge_"


def require(ok, message):
    if not ok:
        raise ValueError(message)


def check_libraries(apk, host):
    names = {}
    label = "host" if host else "shell"
    for entry in apk.infolist():
        require(not entry.filename.lower().startswith("assets/fonts/misans"), f"{label}: unexpected MiSans asset")
        if not entry.filename.startswith("lib/") or not entry.filename.endswith(".so"):
            continue
        _, abi, name = entry.filename.split("/")
        libs = names.setdefault(abi, set())
        require(name not in libs, f"{label}: duplicate {entry.filename}")
        libs.add(name)
        data = apk.read(entry)
        require(data[:4] == b"\x7fELF" and data[5] == 1, entry.filename)
        machine = struct.unpack_from("<H", data, 18)[0]
        require((data[4], machine) == ABIS.get(abi), f"{label}: wrong ELF ABI in {entry.filename}")
        if name == "libwta_macos_sign.so":
            require(b"Java_com_webtoapp_core_desktopbuilder_MacOsSigner_sign\0" in data, f"{abi}: missing signer JNI export")
        if name == "libmusl-linker.so":
            width = "<Q" if data[4] == 2 else "<I"
            require(struct.unpack_from(width, data, 24)[0] != 0, f"{abi}: missing linker entry point")
        if name == "libsys_optimizer.so":
            for method in (b"nativeSpawn", b"nativeWaitpid", b"nativeKill"):
                present = BRIDGE + method + b"\0" in data
                require(present == (host and abi == "arm64-v8a"), f"{label}/{abi}: unexpected JNI exports for {method}")
    require(names.keys() == ABIS.keys(), f"{label}: expected four ABIs, found {sorted(names)}")
    union = set.union(*names.values())
    for abi, libs in names.items():
        require(libs == union, f"{label}/{abi}: missing {sorted(union - libs)}")
    require("libsys_optimizer.so" in union, f"{label}: system library missing")
    require(("libwta_macos_sign.so" in union) == host, f"{label}: unexpected signer packaging")
    require(("libmusl-linker.so" in union) == host, f"{label}: unexpected musl packaging")
    require("libstatic_exec.so" not in union, f"{label}: standalone static loader")
    print(f"{label}: {len(names)} ABIs, {len(union)} matching libraries per ABI")


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("apk", type=Path)
    parser.add_argument("--apkanalyzer", default="apkanalyzer")
    args = parser.parse_args()
    with zipfile.ZipFile(args.apk) as host:
        check_libraries(host, True)
        with zipfile.ZipFile(io.BytesIO(host.read("assets/template/webview_shell.apk"))) as shell:
            check_libraries(shell, False)
    manifest = subprocess.check_output([args.apkanalyzer, "manifest", "print", args.apk], text=True)
    require('android:usesCleartextTraffic="true"' not in manifest, "Global cleartext manifest flag")
    require("android:networkSecurityConfig=" in manifest, "Missing network security policy")
    print("Host manifest uses network security configuration")


if __name__ == "__main__":
    main()
