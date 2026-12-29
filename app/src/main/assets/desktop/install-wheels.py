import sys
from pip._vendor.packaging import markers
from pip._internal.cli.main import main

target, version, output, requirements, cache = sys.argv[1:6]
major, minor = version.split(".")
system, machine, platforms = {
    "MACOS_ARM64": ("darwin", "arm64", ["macosx_11_0_arm64"]),
    "WINDOWS_X64": ("win32", "AMD64", ["win_amd64"]),
    "LINUX_X64": ("linux", "x86_64", [f"manylinux_2_{v}_x86_64" for v in range(31, 16, -1)] +
                  ["manylinux2014_x86_64", "manylinux2010_x86_64", "manylinux1_x86_64"])
}[target]
environment = markers.default_environment()
environment.update({
    "os_name": "nt" if system == "win32" else "posix",
    "platform_machine": machine,
    "platform_system": {"win32": "Windows", "linux": "Linux", "darwin": "Darwin"}[system],
    "platform_version": "",
    "platform_release": "",
    "python_version": version,
    "python_full_version": version + ".0",
    "implementation_version": version + ".0",
    "sys_platform": system
})
markers.default_environment = lambda: environment.copy()
args = ["install", "--isolated", "--disable-pip-version-check", "--no-input", "--no-compile",
        "--only-binary=:all:", "--index-url", "https://pypi.org/simple", "--cache-dir", cache,
        "--implementation", "cp", "--python-version", version, "--abi", "cp" + major + minor,
        "--abi", "abi3", "--abi", "none", "--target", output, "-r", requirements]
for platform in platforms:
    args.extend(["--platform", platform])
from pathlib import Path
wheelhouse = Path(requirements).parent / "wheels"
wheelhouse.mkdir(exist_ok=True)
if len(sys.argv) > 6:
    import runpy
    runpy.run_path(str(Path(__file__).with_name("native-wheels.py")), init_globals={
        "wheelhouse": wheelhouse, "python": version, "platform_tag": platforms[0], "system": system
    })
else:
    sys.exit(main(args + ["--find-links", str(wheelhouse)]))
