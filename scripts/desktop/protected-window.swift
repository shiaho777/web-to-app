import AppKit
import ApplicationServices
let args = CommandLine.arguments
let pid = pid_t(args[1])!
let action = args[2]
guard let app = NSRunningApplication(processIdentifier:pid) else {exit(3)}
let firefox = ProcessInfo.processInfo.environment["WTA_FIREFOX_BIN"]
guard app.executableURL?.lastPathComponent=="WebToApp" || (firefox != nil && app.executableURL?.path == firefox) || app.executableURL?.lastPathComponent=="WebToApp.exe" else {exit(4)}
if action=="ready" {
    let windows=CGWindowListCopyWindowInfo([.optionOnScreenOnly,.excludeDesktopElements],kCGNullWindowID) as! [[String:Any]]
    exit(app.isFinishedLaunching && windows.contains(where:{$0[kCGWindowOwnerPID as String] as? Int32==pid && $0[kCGWindowLayer as String] as? Int==0}) ? 0 : 3)
}
func key(_ code: CGKeyCode,_ string:String="",shift:Bool=false) {
    for down in [true,false] {
        let event=CGEvent(keyboardEventSource:nil,virtualKey:code,keyDown:down)!
        if shift {event.flags = .maskShift}
        if !string.isEmpty {
            let data=Array(string.utf16)
            event.keyboardSetUnicodeString(stringLength:data.count,unicodeString:data)
        }
        event.postToPid(pid)
        Thread.sleep(forTimeInterval:0.025)
    }
}
func shot(_ path:String) {
    let windows=CGWindowListCopyWindowInfo([.optionOnScreenOnly,.excludeDesktopElements],kCGNullWindowID) as! [[String:Any]]
    for window in windows where window[kCGWindowOwnerPID as String] as? Int32 == pid && window[kCGWindowLayer as String] as? Int == 0 {
        guard let bounds = window[kCGWindowBounds as String] as? NSDictionary, let rect=CGRect(dictionaryRepresentation:bounds), rect.width>=450 && rect.height>=450 else {continue}
        let num = window[kCGWindowNumber as String] as! Int
        print(pid,num,window[kCGWindowName as String] as? String ?? "")
        let task=Process()
        task.executableURL=URL(fileURLWithPath:"/usr/sbin/screencapture")
        task.arguments=["-x","-o","-l",String(num),path]
        try! task.run()
        task.waitUntilExit()
        exit(task.terminationStatus)
    }
    exit(3)
}
if action=="shot" {shot(args[3])}
if action=="background" {app.hide();exit(0)}
func testBounds() -> CGRect? {
    let rows=CGWindowListCopyWindowInfo([.optionOnScreenOnly,.excludeDesktopElements],kCGNullWindowID) as! [[String:Any]]
    guard let row=rows.first(where:{ item in
        guard let b=item[kCGWindowBounds as String] as? NSDictionary, let r=CGRect(dictionaryRepresentation:b) else {return false}
        return item[kCGWindowOwnerPID as String] as? Int32==pid && item[kCGWindowLayer as String] as? Int==0 && r.width>=450 && r.height>=450
    }),
          let bounds=row[kCGWindowBounds as String] as? NSDictionary,
          let rect=CGRect(dictionaryRepresentation:bounds),
          rect.width>=450 && rect.height>=450 else {return nil}
    return rect
}
func focus() {
    let element=AXUIElementCreateApplication(pid)
    let until=Date(timeIntervalSinceNow:12)
    var requested=Date.distantPast
    var since=Date()
    while Date()<until && !app.isTerminated {
        RunLoop.current.run(until:Date(timeIntervalSinceNow:0.1))
        guard testBounds() != nil else {since=Date();continue}
        if app.isActive && NSWorkspace.shared.frontmostApplication?.processIdentifier==pid {
            if Date().timeIntervalSince(since)>0.25 {return}
            continue
        }
        since=Date()
        if Date().timeIntervalSince(requested)<2 {continue}
        requested=Date()
        app.activate(options:[.activateAllWindows])
        AXUIElementSetAttributeValue(element,kAXFrontmostAttribute as CFString,kCFBooleanTrue)
        var value:CFTypeRef?
        if AXUIElementCopyAttributeValue(element,kAXWindowsAttribute as CFString,&value) == .success,
           let window=(value as? [AXUIElement])?.first {
            AXUIElementPerformAction(window,kAXRaiseAction as CFString)
            AXUIElementSetAttributeValue(window,kAXMainAttribute as CFString,kCFBooleanTrue)
        }
    }
    exit(8)
}
if action != "blur" && action != "exit" {focus()}
if action=="point" || action=="submit" {
    guard let rect=testBounds() else {exit(7)}
    let point=action=="submit" ? CGPoint(x:rect.midX,y:rect.maxY-262) : CGPoint(x:rect.maxX-Double(args[3])!, y:rect.maxY-Double(args[4])!)
    guard rect.contains(point),app.isActive else {exit(8)}
    func foremost() -> Bool {
        let list=CGWindowListCopyWindowInfo([.optionOnScreenOnly,.excludeDesktopElements],kCGNullWindowID) as! [[String:Any]]
        let hit=list.first { row in
            guard row[kCGWindowLayer as String] as? Int == 0, let b=row[kCGWindowBounds as String] as? NSDictionary,
                  let r=CGRect(dictionaryRepresentation:b) else {return false}
            return r.contains(point)
        }
        return hit?[kCGWindowOwnerPID as String] as? Int32==pid && NSWorkspace.shared.frontmostApplication?.processIdentifier==pid
    }
    let native = foremost() && CGPreflightPostEventAccess()
    FileHandle.standardError.write(Data("Input \(point), foreground \(native), active \(app.isActive)\n".utf8))
    if action=="point" {
        guard native else {exit(10)}
        CGWarpMouseCursorPosition(point)
        RunLoop.current.run(until:Date(timeIntervalSinceNow:0.07))
    }
    for type in [CGEventType.mouseMoved,.leftMouseDown,.leftMouseUp] {
        let event=CGEvent(mouseEventSource:nil,mouseType:type,mouseCursorPosition:point,mouseButton:.left)!
        event.setIntegerValueField(.mouseEventClickState,value:1)
        if action=="point" {
            guard foremost() else {exit(10)}
            event.post(tap:.cghidEventTap)
        } else {
            event.postToPid(pid)
        }
        RunLoop.current.run(until:Date(timeIntervalSinceNow:0.035))
    }
    if action=="point" {exit(0)}
}
if action=="submit" {
    guard app.isActive else {exit(8)}
    for (i,v) in args.dropFirst(3).enumerated() {
        if i>0 {key(48)}
        for char in v {key(0,String(char))}
    }
    key(36)
}
if action=="search" {
    if args[3]=="next" || args[3]=="prev" {key(36,shift:args[3]=="prev")}
    else {for letter in args[3] {key(0,String(letter))}}
}
if action=="exit" {app.terminate()}
if action=="blur" {
    let application=NSApplication.shared
    application.setActivationPolicy(.accessory)
    application.finishLaunching()
    let panel=NSWindow(contentRect:NSRect(x:40,y:80,width:220,height:60),styleMask:[.titled],backing:.buffered,defer:false)
    panel.title="WebToApp · Focus test"
    panel.makeKeyAndOrderFront(nil)
    application.activate(ignoringOtherApps:true)
    RunLoop.current.run(until:Date(timeIntervalSinceNow:15))
    panel.orderOut(nil)
}
if action=="click" {
    let target=AXUIElementCreateApplication(pid)
    AXUIElementSetAttributeValue(target,"AXEnhancedUserInterface" as CFString,kCFBooleanTrue)
    func attribute(_ element:AXUIElement,_ name:String)->CFTypeRef? {
        var value:CFTypeRef?
        AXUIElementCopyAttributeValue(element,name as CFString,&value)
        return value
    }
    let menu=args[3]=="38"
    func press(_ item:AXUIElement,_ depth:Int) -> Bool {
        if depth>17 {return false}
        if attribute(item,kAXRoleAttribute) as? String == kAXButtonRole {
            let description=[kAXTitleAttribute,kAXDescriptionAttribute,kAXHelpAttribute,kAXValueAttribute].compactMap{attribute(item,$0) as? String}.joined(separator:" ")
            FileHandle.standardError.write(Data(("AX button "+description+"\n").utf8))
            if menu ? (description.contains("⊞") || description.contains("管理插件")) : (description.contains("Dark Mode") && !description.contains("⚙")) {
                return AXUIElementPerformAction(item,kAXPressAction as CFString) == .success
            }
        }
        for child in attribute(item,kAXChildrenAttribute) as? [AXUIElement] ?? [] {
            if press(child,depth+1) {return true}
        }
        return false
    }
    guard let window=(attribute(target,kAXWindowsAttribute) as? [AXUIElement])?.first else {exit(8)}
    AXUIElementPerformAction(window,kAXRaiseAction as CFString)
    Thread.sleep(forTimeInterval:0.55)
    for _ in 0..<3 {
        if press(window,0) {exit(0)}
        Thread.sleep(forTimeInterval:0.5)
    }
    exit(9)
}
