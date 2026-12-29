import hashlib
import os
import platform
import shutil
import subprocess
from pathlib import Path

root = Path(__file__).resolve().parents[2]
target = root / "build" / "desktop" / "runtime"
templates = root / "build" / "desktop" / "templates"
templates.mkdir(exist_ok=True, parents=True)
system = platform.system()
cpu = platform.machine().lower()
if system == "Darwin" and cpu == "arm64":
    key = "MACOS_ARM64"
elif system == "Windows" and cpu in ("amd64", "x86_64"):
    key = "WINDOWS_X64"
elif system == "Linux" and cpu == "x86_64":
    key = "LINUX_X64"
else:
    raise SystemExit(f"Unsupported template host: {system} {cpu}")
flags = os.environ.get("CARGO_ENCODED_RUSTFLAGS")
if flags is None:
    flags = "\x1f".join(os.environ.get("RUSTFLAGS", "").split())
remap = f"--remap-path-prefix={Path.home()}=/build"
environment = {**os.environ, "CARGO_TARGET_DIR": str(target),
               "CARGO_ENCODED_RUSTFLAGS": "\x1f".join(filter(None, (flags, remap)))}
if system != "Windows":
    environment["CFLAGS"] = " ".join(filter(None, (
        environment.get("CFLAGS"), f"-ffile-prefix-map={Path.home()}=/build"
    )))
subprocess.run(
    ["cargo", "build", "--manifest-path", "desktop-shell/Cargo.toml", "--locked", "--release"],
    cwd=root,
    env=environment,
    check=True,
)
binary = target / "release" / ("wta-desktop.exe" if system == "Windows" else "wta-desktop")
dest = templates / key
shutil.copy2(binary, dest)
if system == "Darwin":
    subprocess.run(["codesign", "--remove-signature", dest], check=True)
    if subprocess.run(["codesign", "-d", dest]).returncode == 0:
        raise SystemExit("The template still has a signature")
print(key, hashlib.sha256(dest.read_bytes()).hexdigest())
