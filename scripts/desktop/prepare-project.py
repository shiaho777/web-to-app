import argparse
import os
import shutil
import subprocess
import tempfile
import zipfile
from pathlib import Path

from runtime_pack import architecture, executable_name, native_target, paths


def node(project, source, work):
    npm = source / ("node_modules" if os.name == "nt" else "lib/node_modules") / "npm/bin/npm-cli.js"
    for name in ("package.json", "package-lock.json"):
        shutil.copyfile(project / name, work / name)
    subprocess.run([source / executable_name(native_target(), "node"), npm, "ci",
                    "--omit=dev", "--no-bin-links", "--ignore-scripts", "--no-fund", "--no-audit"],
                   check=True, cwd=work)
    return "node_modules"


def python(project, source, work, requirements):
    manifest = (project / requirements).resolve(strict=True)
    if not manifest.is_relative_to(project):
        raise ValueError("Requirements must be inside the project")
    packages = work / ".pypackages"
    subprocess.run([source / executable_name(native_target(), "python"), "-I", "-m", "pip", "--isolated",
                    "--disable-pip-version-check", "install", "--only-binary=:all:", "--no-compile",
                    "--target", packages, "-r", manifest], check=True, cwd=work)
    for name in ("bin", "Scripts"):
        if (packages / name).is_dir():
            shutil.rmtree(packages / name)
    return packages.name


def go(project, source, work):
    if not (project / "go.mod").is_file():
        raise ValueError("Expected go.mod")
    env = {**os.environ, "GOROOT": str(source), "GOTOOLCHAIN": "local", "GOENV": "off",
           "GOWORK": "off", "GOFLAGS": "", "GOPATH": str(work / "go"), "CGO_ENABLED": "0"}
    subprocess.run([source / executable_name(native_target(), "go"), "mod", "vendor", "-o", work / "vendor"],
                   cwd=project, env=env, check=True)
    return "vendor"


def php(project, source, work, composer):
    if composer is None or not (project / "composer.lock").is_file():
        raise ValueError("Expected --composer and composer.lock")
    for name in ("composer.json", "composer.lock"):
        shutil.copyfile(project / name, work / name)
    env = {**os.environ, "COMPOSER_VENDOR_DIR": str(work / "vendor"), "WTA_PHP_EXT": str(source / "ext")}
    subprocess.run([source / executable_name(native_target(), "php"), "-c", source / "php.ini",
                    composer.resolve(strict=True), "install", "--no-dev", "--no-scripts", "--no-plugins",
                    "--no-interaction", "--prefer-dist"], cwd=work, env=env, check=True)
    return "vendor"


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("project", type=Path)
    parser.add_argument("source", type=Path)
    parser.add_argument("kind", choices=("node", "python", "php", "go"))
    parser.add_argument("--requirements", default="requirements.txt")
    parser.add_argument("--composer", type=Path)
    parser.add_argument("--archive", type=Path)
    parser.add_argument("--native", type=Path)
    parser.add_argument("--service", type=Path)
    parser.add_argument("--native-only", action="store_true")
    args = parser.parse_args()
    project = args.project.resolve(strict=True)
    source = args.source.resolve(strict=True) / args.kind
    target = native_target()
    if args.service and args.kind != "go":
        parser.error("--service requires go")
    if args.native_only and not (args.service or args.native):
        parser.error("--native-only requires --native or --service")
    if not args.native_only and not architecture(source / executable_name(target, args.kind), target):
        raise ValueError(f"Use a native {args.kind} distribution for {target}")
    output = project / ".webtoapp" / "desktop" / target
    if args.archive:
        args.archive.parent.mkdir(parents=True, exist_ok=True)
        if args.archive.exists():
            raise FileExistsError(args.archive)
    if not args.archive and (not output.resolve().is_relative_to(project) or output.exists()):
        raise ValueError(f"Use a fresh project dependency destination for {target}")
    parent = args.archive.parent if args.archive else output.parent
    parent.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory(dir=parent) as temp:
        work = Path(temp)
        if args.native_only:
            directory = None
        elif args.kind == "node":
            directory = node(project, source, work)
        elif args.kind == "python":
            directory = python(project, source, work, args.requirements)
        elif args.kind == "go":
            directory = go(project, source, work)
        else:
            directory = php(project, source, work, args.composer)
        stage = work / "output"
        if directory and (work / directory).exists():
            packages = (work / directory).resolve(strict=True)
            if not packages.is_relative_to(work):
                raise ValueError("Invalid package directory")
            for file in paths(packages):
                dest = stage / directory / file.relative_to(packages)
                dest.parent.mkdir(parents=True, exist_ok=True)
                shutil.copy2(file, dest)
        if args.native:
            native = args.native.resolve(strict=True)
            allowed = {"lib", "bin"}
            if args.kind != "go":
                allowed.add("nodejs_exts" if args.kind == "node" else args.kind + "_exts")
            for file in paths(native):
                rel = file.relative_to(native)
                if len(rel.parts) != 2 or rel.parts[0] not in allowed or not architecture(file, target):
                    raise ValueError(f"Invalid {target} native dependency: {rel}")
                dest = stage / rel
                dest.parent.mkdir(parents=True, exist_ok=True)
                shutil.copy2(file, dest)
        if args.service:
            if not architecture(args.service, target):
                raise ValueError(f"Expected a service binary for {target}")
            dest = stage / "bin" / ("service.exe" if os.name == "nt" else "service")
            dest.parent.mkdir(parents=True, exist_ok=True)
            shutil.copy2(args.service, dest)
        if args.archive and stage.exists():
            archive = work / "deps.zip"
            with zipfile.ZipFile(archive, "x", compression=zipfile.ZIP_DEFLATED, compresslevel=6) as bundle:
                for item in paths(stage.resolve()):
                    bundle.write(item, target + "/" + item.relative_to(stage.resolve()).as_posix())
            archive.rename(args.archive)
        elif stage.exists():
            stage.rename(output)


if __name__ == "__main__":
    main()
