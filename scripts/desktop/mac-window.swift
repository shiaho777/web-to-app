import AppKit
import CoreGraphics

let path = URL(fileURLWithPath: CommandLine.arguments[1]).standardizedFileURL
let restart = ProcessInfo.processInfo.environment["WTA_STAGE"] == "restart"
let expected = restart ? CommandLine.arguments[2].replacingOccurrences(of: "RUN-", with: "SESSION-") : CommandLine.arguments[2]
let output = restart ? CommandLine.arguments[3].replacingOccurrences(of: "macos.png", with: "macos-restart.png") : CommandLine.arguments[3]
var pausedShot = false
let actions = expected == "RUN-GUARD" ? ["CLICK-", "CONTINUE-"] : ["CLICK-", "BACK-", "CONTINUE-"]
var clicks = 0
let config = NSWorkspace.OpenConfiguration()
config.createsNewApplicationInstance = true
config.activates = true
let gecko = FileManager.default.fileExists(atPath: path.appendingPathComponent("Contents/Resources/runtime/gecko/application.ini").path)
func browser(_ pid: pid_t) -> NSRunningApplication? {
    let command = Process()
    command.executableURL = URL(fileURLWithPath: "/usr/bin/pgrep")
    command.arguments = ["-P", String(pid), "-x", "firefox"]
    let output = Pipe()
    command.standardOutput = output
    do {
        try command.run()
        command.waitUntilExit()
    } catch { fail(String(describing: error)) }
    let value = String(decoding: output.fileHandleForReading.readDataToEndOfFile(), as: UTF8.self)
    guard let pid = pid_t(value.trimmingCharacters(in: .whitespacesAndNewlines)) else { return nil }
    return NSRunningApplication(processIdentifier: pid)
}

func fail(_ message: String) -> Never {
    FileHandle.standardError.write(Data("\(message)\n".utf8))
    exit(1)
}

func captureWindow(_ number: Int, path: String, app: NSRunningApplication) {
    let capture = Process()
    capture.executableURL = URL(fileURLWithPath: "/usr/sbin/screencapture")
    capture.arguments = ["-x", "-o", "-l", String(number), path]
    do {
        try capture.run()
        capture.waitUntilExit()
    } catch {
        app.terminate()
        fail(String(describing: error))
    }
    if capture.terminationStatus != 0 {
        app.terminate()
        fail("Window capture failed")
    }
}

func closeWindow(_ app: NSRunningApplication, title: String) {
    let process = AXUIElementCreateApplication(app.processIdentifier)
    var list: CFTypeRef?
    AXUIElementCopyAttributeValue(process, kAXWindowsAttribute as CFString, &list)
    for window in list as? [AXUIElement] ?? [] {
        var label: CFTypeRef?
        var close: CFTypeRef?
        AXUIElementCopyAttributeValue(window, kAXTitleAttribute as CFString, &label)
        if label as? String != title { continue }
        guard AXUIElementCopyAttributeValue(window, kAXCloseButtonAttribute as CFString, &close) == .success,
              let close, CFGetTypeID(close) == AXUIElementGetTypeID(),
              AXUIElementPerformAction(close as! AXUIElement, kAXPressAction as CFString) == .success else { break }
        for _ in 0..<60 {
            if app.isTerminated {
                print("Exited via window close button")
                return
            }
            Thread.sleep(forTimeInterval: 0.1)
        }
        break
    }
    app.terminate()
    fail("Could not exit via window close button")
}

func clickControl(_ app: NSRunningApplication, item: [String: Any], back: Bool) {
    guard let bounds = item[kCGWindowBounds as String] as? [String: CGFloat],
          let x = bounds["X"], let y = bounds["Y"], let width = bounds["Width"],
          let height = bounds["Height"] else { fail("Missing window bounds") }
    let process = AXUIElementCreateApplication(app.processIdentifier)
    AXUIElementSetAttributeValue(process, kAXFrontmostAttribute as CFString, kCFBooleanTrue)
    var list: CFTypeRef?
    AXUIElementCopyAttributeValue(process, kAXWindowsAttribute as CFString, &list)
    for window in list as? [AXUIElement] ?? [] {
        var label: CFTypeRef?
        AXUIElementCopyAttributeValue(window, kAXTitleAttribute as CFString, &label)
        if label as? String == item[kCGWindowName as String] as? String {
            AXUIElementPerformAction(window, kAXRaiseAction as CFString)
        }
    }
    Thread.sleep(forTimeInterval: 0.25)
    let frame = NSRect(x: x, y: y, width: width, height: height)
    let content = NSWindow.contentRect(forFrameRect: frame, styleMask: [.titled, .closable, .resizable, .miniaturizable])
    let center = CGPoint(x: back ? frame.minX + 36 : frame.maxX - 64, y: frame.minY + frame.height - content.height + (back ? 36 : 34))
    guard CGPreflightPostEventAccess(), let source = CGEventSource(stateID: .combinedSessionState),
          let previous = CGEvent(source: nil)?.location else { fail("Accessibility access required") }
    func visible() -> Bool {
        var element: AXUIElement?
        var pid: pid_t = 0
        guard AXUIElementCopyElementAtPosition(AXUIElementCreateSystemWide(), Float(center.x), Float(center.y), &element) == .success,
              let element, AXUIElementGetPid(element, &pid) == .success else { return false }
        return pid == app.processIdentifier
    }
    guard visible() else {
        app.terminate()
        fail("Countdown covered")
    }
    print("CoreGraphics mouse click at \(center)")
    for type in [CGEventType.mouseMoved, .leftMouseDown, .leftMouseUp] {
        guard let event = CGEvent(mouseEventSource: source, mouseType: type, mouseCursorPosition: center, mouseButton: .left) else { fail("No mouse event") }
        if type != .mouseMoved {
            event.setIntegerValueField(.mouseEventClickState, value: 1)
            event.setIntegerValueField(.mouseEventNumber, value: 1024)
            event.setDoubleValueField(.mouseEventPressure, value: type == .leftMouseDown ? 1.0 : 0.0)
        }
        if type == .leftMouseDown && !visible() { app.terminate(); fail("Window lost focus") }
        event.post(tap: .cgSessionEventTap)
        Thread.sleep(forTimeInterval: type == .mouseMoved ? 0.25 : 0.09)
    }
    if CGEvent(source: nil)?.location == center {
        CGEvent(mouseEventSource: source, mouseType: .mouseMoved, mouseCursorPosition: previous, mouseButton: .left)?.post(tap: .cghidEventTap)
    }
}

func inspectWindow(_ running: NSRunningApplication) {
    let deadline = Date().addingTimeInterval(90)
    var last = ""
    while Date() < deadline {
        if running.isTerminated { fail("App exited before rendering") }
        let windows = CGWindowListCopyWindowInfo([.optionOnScreenOnly, .excludeDesktopElements], kCGNullWindowID) as? [[String: Any]] ?? []
        for item in windows where item[kCGWindowOwnerPID as String] as? pid_t == running.processIdentifier {
            guard let title = item[kCGWindowName as String] as? String,
                  let number = item[kCGWindowNumber as String] as? Int else { continue }
            if title != last {
                print(Date(), title)
                last = title
            }
            if expected.hasPrefix("RUN-") && title.contains(" — Error ") {
                running.terminate()
                fail(title)
            }
            if expected.hasPrefix("RUN-") && clicks < actions.count &&
                title.hasSuffix(expected.replacingOccurrences(of: "RUN-", with: actions[clicks])) {
                if actions[clicks] == "BACK-" {
                    Thread.sleep(forTimeInterval: 0.4)
                    captureWindow(number, path: output.replacingOccurrences(of: "macos.png", with: "macos-back.png"), app: running)
                }
                clickControl(running, item: item, back: actions[clicks] == "BACK-")
                clicks += 1
                continue
            }
            let paused = expected.hasPrefix("RUN-") && title.hasSuffix(expected.replacingOccurrences(of: "RUN-", with: "PAUSED-"))
            if title.hasSuffix(expected) || (paused && !pausedShot) {
                if expected.hasPrefix("RUN-") && !paused && clicks != actions.count { fail("Missing native clicks") }
                print("PID \(running.processIdentifier) window \(number) title \(title)")
                Thread.sleep(forTimeInterval: 0.6)
                let destination = paused ? output.replacingOccurrences(of: "macos.png", with: "macos-paused.png") : output
                captureWindow(number, path: destination, app: running)
                if paused {
                    pausedShot = true
                    continue
                }
                if ProcessInfo.processInfo.environment["WTA_CLOSE_WINDOW"] == "1" {
                    closeWindow(running, title: title)
                } else {
                    running.terminate()
                }
                exit(0)
            }
        }
        Thread.sleep(forTimeInterval: 0.35)
    }
    running.terminate()
    fail("No matching title. Last observed title: \(last)")
}
if gecko {
    let launcher = Process()
    launcher.executableURL = path.appendingPathComponent("Contents/MacOS/WebToApp")
    do {
        try launcher.run()
    } catch { fail(String(describing: error)) }
    let deadline = Date().addingTimeInterval(30)
    while launcher.isRunning && Date() < deadline {
        if let child = browser(launcher.processIdentifier) {
            print("Firefox PID \(child.processIdentifier), parent \(launcher.processIdentifier)")
            inspectWindow(child)
            break
        }
        Thread.sleep(forTimeInterval: 0.25)
    }
    if launcher.isRunning { launcher.terminate() }
    fail("Missing Firefox application process")
}
NSWorkspace.shared.openApplication(at: path, configuration: config) { running, error in
    guard let running else { fail(String(describing: error)) }
    guard running.bundleURL?.resolvingSymlinksInPath().path == path.resolvingSymlinksInPath().path else { fail("Unexpected bundle") }
    inspectWindow(running)
}
RunLoop.main.run(until: Date().addingTimeInterval(115))
fail("Launch timed out")
