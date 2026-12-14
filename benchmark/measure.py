import argparse
import datetime
import json
import re
import subprocess
from pathlib import Path


RUNNER = "com.webtoapp.benchmark/androidx.test.runner.AndroidJUnitRunner"
BENCHMARK = "com.webtoapp.benchmark.EditorBenchmark"


def adb(serial, *args):
    return subprocess.run(
        ["adb", "-s", serial, *args], check=True, stdout=subprocess.PIPE,
        stderr=subprocess.STDOUT, text=True
    ).stdout.strip()


def environment(serial):
    display = adb(serial, "shell", "dumpsys", "display")
    battery = adb(serial, "shell", "dumpsys", "battery")
    return {
        "model": adb(serial, "shell", "getprop", "ro.product.model"),
        "os": adb(serial, "shell", "getprop", "ro.build.fingerprint"),
        "display": [line.strip() for line in display.splitlines() if "mActiveModeId=" in line or "mRefreshRate=" in line],
        "battery": [line.strip() for line in battery.splitlines() if "temperature:" in line or "level:" in line],
        "thermal": adb(serial, "shell", "dumpsys", "thermalservice"),
        "animations": adb(serial, "shell", "settings", "get", "global", "animator_duration_scale"),
        "powerSave": adb(serial, "shell", "settings", "get", "global", "low_power"),
    }


def run(serial, directory, compilation, blur, scenario):
    directory.mkdir(parents=True)
    remote = "/sdcard/Android/media/com.webtoapp.benchmark/" + directory.parent.name + "-" + directory.name
    options = {
        "additionalTestOutputDir": remote,
        "androidx.benchmark.output.enable": "true",
        "class": BENCHMARK + ("#creationSheet" if scenario == "blur" else ""),
        "uiCompilation": compilation,
        "blurOverlays": str(blur).lower(),
    }
    before = environment(serial)
    if before["powerSave"] == "1" or before["animations"] not in ("null", "1", "1.0"):
        raise RuntimeError("Use default animation speed and turn off battery saver on the test phone")
    if scenario == "blur":
        status = adb(serial, "shell", "wm", "disable-blur")
        if "Blur enabled: true" not in status:
            raise RuntimeError(status)
        before["windowBlur"] = status
    (directory / "before.json").write_text(json.dumps(before, indent=2))
    print(directory, flush=True)
    flags = [token for key, value in options.items() for token in ("-e", key, value)]
    output = adb(serial, "shell", "am", "instrument", "-w", *flags, RUNNER)
    (directory / "instrumentation.txt").write_text(output)
    (directory / "after.json").write_text(json.dumps(environment(serial), indent=2))
    expected = 1 if scenario == "blur" else 4
    if not re.search(rf"OK \({expected} tests?\)", output):
        raise RuntimeError(output)
    adb(serial, "pull", remote + "/.", str(directory))
    reports = list(directory.rglob("*benchmarkData.json"))
    traces = list(directory.rglob("*.perfetto-trace"))
    if len(reports) != 1 or len(traces) < expected * 10:
        raise RuntimeError("Missing benchmark JSON or Perfetto traces in " + str(directory))
    results = json.loads(reports[0].read_text())["benchmarks"]
    if len(results) != expected:
        raise RuntimeError("Incomplete benchmark run in " + str(directory))


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("serial")
    parser.add_argument("scenario", choices=["profile", "blur"])
    args = parser.parse_args()
    if adb(args.serial, "shell", "getprop", "ro.kernel.qemu") == "1":
        parser.error("Use a physical device for timings")
    stamp = datetime.datetime.now(datetime.timezone.utc).strftime("%Y%m%dT%H%M%SZ")
    root = Path(__file__).parent / "build" / "measurements" / (stamp + "-" + args.scenario)
    cases = [("none", False), ("profile", False)] if args.scenario == "profile" else [("profile", False), ("profile", True)]
    for index in range(1, 4):
        for compilation, blur in cases:
            label = f"round-{index}-{compilation}-blur-{int(blur)}"
            run(args.serial, root / label, compilation, blur, args.scenario)
        cases.reverse()


if __name__ == "__main__":
    main()
