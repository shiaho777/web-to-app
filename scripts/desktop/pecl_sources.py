import hashlib
import io
import json
import tarfile
from pathlib import PurePosixPath
from artifact_download import pinned


PINS = {
    "apcu-5.1.24.tgz": "5c28a55b27082c69657e25b7ecf553e2cf6b74ec3fa77d6b76f4fb982e001e43",
    "igbinary-3.2.16.tgz": "8bf25d465abc7973d9e2c9a3039a5f8eea635b23bc1477017ff3999ff95836da",
    "msgpack-3.0.0.tgz": "55306a84797d399c6b269181ec484634f18bea1330bbd9d7405043c597de69cd",
    "redis-6.1.0.tgz": "f10405f639fe415e9ed4ec99538e72c90694d8dbd62868edcfcd6a453466b48c",
    "xdebug-3.4.2.tgz": "a043888c86e1526ac5ddb220d37ed3a1809e79a16bbb059b9c7e2d2f83b43cc1",
    "yaml-2.2.4.tgz": "8eb353baf87f15b1b62ac6eb71c8b589685958a1fe8b0e3d22ac59560d0e8913",
}


def populate(root, target, cache):
    cache.mkdir(exist_ok=True, parents=True)
    releases = {"redis": "6.1.0", "igbinary": "3.2.16", "msgpack": "3.0.0", "apcu": "5.1.24", "xdebug": "3.4.2"}
    if any((root / "lib").glob("libyaml*")) or (root / "lib/yaml.lib").exists():
        releases["yaml"] = "2.2.4"
    windows = target == "WINDOWS_X64"
    for name, version in releases.items():
        output = root / "modules" / name
        if output.exists():
            continue
        package = f"{name}-{version}"
        path = cache / (package + ".tgz")
        limit = 32 * 1024 * 1024
        pinned(path, {"url": "https://pecl.php.net/get/" + path.name, "sha256": PINS[path.name]}, limit)
        data = path.read_bytes()
        with tarfile.open(fileobj=io.BytesIO(data), mode="r:gz") as tar:
            size = 0
            for entry in tar:
                size += entry.size
                parts = PurePosixPath(entry.name).parts
                if size > limit or ".." in parts or "\\" in entry.name:
                    raise ValueError(entry.name)
                if len(parts) < 2 or parts[0] != package or not entry.isreg():
                    continue
                if parts[1] in ("tests", "test", "examples", "benchmarks"):
                    continue
                item = output.joinpath(*parts[1:])
                if item.suffix not in (".c", ".h", ".inc") and not item.name.upper().startswith(("LICENSE", "COPYING", "CREDITS")):
                    continue
                item.parent.mkdir(parents=True, exist_ok=True)
                with item.open("xb") as stream:
                    stream.write(tar.extractfile(entry).read())
        sources = {
            "redis": "redis redis_commands library redis_session redis_array redis_array_impl redis_cluster cluster_library redis_sentinel sentinel_library backoff",
            "igbinary": "src/php7/igbinary src/php7/hash_si src/php7/hash_si_ptr",
            "msgpack": "msgpack msgpack_pack msgpack_unpack msgpack_class msgpack_convert",
            "apcu": "apc apc_lock apc_mutex php_apc apc_cache apc_mmap apc_shm apc_sma apc_stack apc_signal apc_time apc_iterator apc_persist",
            "yaml": "yaml parse emit detect"
        }
        if name == "xdebug":
            items = ["xdebug.c"] + sorted(file.relative_to(output).as_posix() for file in (output / "src").rglob("*.c"))
        else:
            items = [stem + ".c" for stem in sources[name].split()]
        for item in items:
            if not (output / item).is_file():
                raise FileNotFoundError(output / item)
        macros = {"redis": ["PHP_SESSION=1"], "igbinary": ["HAVE_IGBINARY=1"],
                  "apcu": ["APC_MMAP=1"] + ([] if windows else ["APC_PTHREADRW_LOCK=1"]),
                  "yaml": ["HAVE_YAML=1"], "xdebug": ["ZEND_ENABLE_STATIC_TSRMLS_CACHE=1"]}
        spec = dict(name=name, sources=items, defines=macros.get(name, []), version=version,
                    libraries=["yaml"] if name == "yaml" else [], sha256=hashlib.sha256(data).hexdigest())
        (output / "native.json").write_text(json.dumps(spec, sort_keys=True))
