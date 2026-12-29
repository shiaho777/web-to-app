import io
import zipfile


def launcher(source, target):
    data = (source / target).read_bytes()
    windows = source / "windows"
    if target != "WINDOWS_X64" or not windows.exists():
        return data
    files = {"launcher.exe": data}
    for name in ("WebView2Loader.dll", "libunwind.dll", "LICENSE-LLVM.txt"):
        files[name] = (windows / name).read_bytes()
    stream = io.BytesIO()
    with zipfile.ZipFile(stream, "w", zipfile.ZIP_STORED) as output:
        for name, content in files.items():
            output.writestr(zipfile.ZipInfo(name), content)
    return stream.getvalue()

