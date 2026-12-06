import argparse
import hashlib
import json
from pathlib import Path
import re
import shutil
from tempfile import TemporaryDirectory


def replace_loader_part(loader, target, replacement):
    if loader.count(target) != 1:
        raise ValueError("Unsupported Godot loader. Export a compatible project or use the original loader.")
    return loader.replace(target, replacement, 1)


def patch_loader(loader, wasm_name, versioned_name):
    loader = replace_loader_part(
        loader,
        "const Preloader = ",
        f"""const directWasmResponses = new WeakMap();
const godotScriptUrl = globalThis.document?.currentScript?.src;
const originalWasmUrl = godotScriptUrl && new URL({json.dumps(wasm_name)}, godotScriptUrl).href;
const versionedWasmUrl = godotScriptUrl && new URL({json.dumps(versioned_name)}, godotScriptUrl).href;

const Preloader = """,
    )
    loader = replace_loader_part(
        loader,
        "\t\treturn fetch(file).then(function (response) {",
        """\t\tconst directWasm = raw && originalWasmUrl && new URL(file, document.baseURI).href === originalWasmUrl;
\t\treturn fetch(directWasm ? versionedWasmUrl : file).then(function (response) {""",
    )
    loader = replace_loader_part(
        loader,
        "\t\t\tconst tr = getTrackedResponse(response, tracker[file]);",
        """\t\t\tif (directWasm && response.url === versionedWasmUrl &&
\t\t\t\tresponse.headers.get('content-type') === 'application/wasm') {
\t\t\t\tdirectWasmResponses.set(response, { progress: tracker[file], claimed: false });
\t\t\t\treturn response;
\t\t\t}
\t\t\tconst tr = getTrackedResponse(response, tracker[file]);""",
    )
    loader = replace_loader_part(
        loader,
        "Config.prototype.getModuleConfig = function (loadPath, response) {",
        "Config.prototype.getModuleConfig = function (loadPath, response, onError) {",
    )
    loader = replace_loader_part(
        loader,
        "WebAssembly.instantiateStreaming(Promise.resolve(r), imports).then(done);",
        "WebAssembly.instantiateStreaming(Promise.resolve(r), imports).then(done, onError);",
    )
    loader = replace_loader_part(
        loader,
        """\t\t\t\t\tr.arrayBuffer().then(function (buffer) {
\t\t\t\t\t\tWebAssembly.instantiate(buffer, imports).then(done);
\t\t\t\t\t});""",
        """\t\t\t\t\tr.arrayBuffer().then(function (buffer) {
\t\t\t\t\t\treturn WebAssembly.instantiate(buffer, imports);
\t\t\t\t\t}).then(done, onError);""",
    )
    loader = replace_loader_part(
        loader,
        """\t\t\t\t\t\t\tconst cloned = new Response(response.clone().body, { 'headers': [['content-type', 'application/wasm']] });
\t\t\t\t\t\t\tGodot(me.config.getModuleConfig(loadPath, cloned)).then(function (module) {""",
        """\t\t\t\t\t\t\tconst direct = directWasmResponses.get(response);
\t\t\t\t\t\t\tif (!direct) {
\t\t\t\t\t\t\t\tconst cloned = new Response(response.clone().body, { headers: { 'content-type': 'application/wasm' } });
\t\t\t\t\t\t\t\treturn Godot(me.config.getModuleConfig(loadPath, cloned));
\t\t\t\t\t\t\t}
\t\t\t\t\t\t\tconst input = direct.claimed ? fetch(versionedWasmUrl) : Promise.resolve(response);
\t\t\t\t\t\t\tdirect.claimed = true;
\t\t\t\t\t\t\treturn input.then(function (source) {
\t\t\t\t\t\t\t\tif (!source.ok) throw new Error(`Failed loading WASM: ${source.status}`);
\t\t\t\t\t\t\t\treturn Godot(me.config.getModuleConfig(loadPath, source, reject));
\t\t\t\t\t\t\t}).then(function (module) {
\t\t\t\t\t\t\t\tdirect.progress.loaded = direct.progress.total || Number(response.headers.get('content-length'));
\t\t\t\t\t\t\t\tdirect.progress.done = true;
\t\t\t\t\t\t\t\treturn module;
\t\t\t\t\t\t\t});
\t\t\t\t\t\t}).then(function (module) {""",
    )
    return replace_loader_part(
        loader,
        "\t\t\t\t\t\t\t\t});\n\t\t\t\t\t\t\t});\n\t\t\t\t\t\t});\n\t\t\t\t\t});\n\t\t\t\t}",
        "\t\t\t\t\t\t\t\t}, reject);\n\t\t\t\t\t\t}, reject);\n\t\t\t\t\t});\n\t\t\t\t}",
    )


def prepare(source, output, entry):
    source = source.resolve(strict=True)
    output = output.resolve()
    if output.exists() or output.is_relative_to(source):
        raise ValueError("The output must be a new directory outside the source project.")
    if not re.fullmatch(r"[A-Za-z0-9_-]+", entry):
        raise ValueError("The export entry must be a file base name.")
    html = (source / f"{entry}.html").read_text(encoding="utf-8")
    match = re.search(r"(?m)^const GODOT_CONFIG = (\{[^\n]+\});$", html)
    config = json.loads(match[1]) if match else {}
    if not config or config.get("serviceWorker") or "const GODOT_THREADS_ENABLED = false;" not in html:
        raise ValueError("Use a supported single-threaded Godot web export with PWA disabled.")
    loader_path = source / f"{entry}.js"
    wasm_path = source / f"{entry}.wasm"
    if config.get("executable") != entry:
        raise ValueError("The entry must match the Godot executable.")
    with wasm_path.open("rb") as wasm:
        if wasm.read(8) != b"\x00asm\x01\x00\x00\x00":
            raise ValueError("Invalid WebAssembly file.")
        wasm.seek(0)
        digest = hashlib.sha256()
        for chunk in iter(lambda: wasm.read(1024 * 1024), b""):
            digest.update(chunk)
        fingerprint = digest.hexdigest()[:16]
    versioned_name = f"{entry}.{fingerprint}.wasm"
    if (source / versioned_name).exists():
        raise ValueError("The prepared WASM name already exists in the project.")
    loader = patch_loader(loader_path.read_text(encoding="utf-8"), wasm_path.name, versioned_name)
    with TemporaryDirectory(dir=output.parent) as temporary:
        project = Path(temporary) / "project"
        shutil.copytree(source, project)
        (project / loader_path.name).write_text(loader, encoding="utf-8")
        (project / wasm_path.name).rename(project / versioned_name)
        project.rename(output)
    return output / versioned_name


def main():
    parser = argparse.ArgumentParser(description="Prepare a compatible Godot web export for direct WASM streaming.")
    parser.add_argument("source", type=Path)
    parser.add_argument("output", type=Path)
    parser.add_argument("--entry", default="index")
    args = parser.parse_args()
    try:
        result = prepare(args.source, args.output, args.entry)
    except (OSError, ValueError) as error:
        parser.exit(1, f"{error}\n")
    print(result)


if __name__ == "__main__":
    main()
