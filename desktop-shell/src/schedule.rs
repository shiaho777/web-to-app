use std::error::Error;
use std::fs;
use std::path::Path;
use std::process::Command;

type Result<T> = std::result::Result<T, Box<dyn Error>>;

fn run(command: &mut Command) -> Result<()> {
    if command.output()?.status.success() { Ok(()) } else { Err("Could not update notification schedule".into()) }
}

pub fn update(id: &str, minutes: u64, enable: bool) -> Result<()> {
    configure(id, minutes, enable, false)
}

pub fn configure(id:&str, minutes:u64, enable:bool, realtime:bool) -> Result<()> {
    let path = std::env::current_exe()?;
    let exe = path.to_str().ok_or("Invalid executable path")?;
    if exe.chars().any(char::is_control) { return Err("Invalid executable path".into()); }
    schedule(&format!("{id}.webtoapp-notifications"), exe, minutes.clamp(15,1440), enable, realtime)
}

#[cfg(not(target_os="windows"))]
fn write(path: &Path, body: String) -> Result<()> {
    use std::io::Write;
    let folder = path.parent().ok_or("Missing folder")?;
    fs::create_dir_all(folder)?;
    let mut file = tempfile::NamedTempFile::new_in(folder)?;
    file.write_all(body.as_bytes())?;
    file.persist(path)?;
    Ok(())
}

#[cfg(target_os="windows")]
fn schedule(name: &str, exe: &str, minutes: u64, enable: bool, realtime: bool) -> Result<()> {

    let system = std::env::var_os("SystemRoot").ok_or("Missing Windows directory")?;
    let tool = Path::new(&system).join("System32").join("schtasks.exe");
    if !enable {
        return run(Command::new(tool).args(["/Delete","/TN",name,"/F"]));
    }
    if realtime {
        let who=Command::new(tool.with_file_name("whoami.exe")).args(["/user","/fo","csv","/nh"]).output()?;
        let data=String::from_utf8_lossy(&who.stdout);
        let sid=data.trim().rsplit(',').next().unwrap_or_default().trim_matches('"');
        if !who.status.success() || !sid.starts_with("S-1-") || !sid[2..].bytes().all(|b|b.is_ascii_digit() || b==b'-') {
            return Err("Missing interactive account".into());
        }
        let command=exe.replace('&',"&amp;").replace('<',"&lt;").replace('>',"&gt;");
        let xml=format!(r#"<?xml version="1.0" encoding="UTF-16"?>
<Task version="1.2" xmlns="http://schemas.microsoft.com/windows/2004/02/mit/task">
<RegistrationInfo><Description>WebToApp notifications for {name}</Description></RegistrationInfo>
<Triggers>
<TimeTrigger><Repetition><Interval>PT1M</Interval><StopAtDurationEnd>false</StopAtDurationEnd></Repetition><StartBoundary>2020-01-01T00:00:00</StartBoundary><Enabled>true</Enabled></TimeTrigger>
<LogonTrigger><Enabled>true</Enabled><UserId>{sid}</UserId></LogonTrigger>
<SessionStateChangeTrigger><Enabled>true</Enabled><UserId>{sid}</UserId><StateChange>SessionUnlock</StateChange></SessionStateChangeTrigger>
</Triggers>
<Principals><Principal id="User"><UserId>{sid}</UserId><LogonType>InteractiveToken</LogonType><RunLevel>LeastPrivilege</RunLevel></Principal></Principals>
<Settings>
<MultipleInstancesPolicy>IgnoreNew</MultipleInstancesPolicy><DisallowStartIfOnBatteries>false</DisallowStartIfOnBatteries>
<StopIfGoingOnBatteries>false</StopIfGoingOnBatteries><StartWhenAvailable>true</StartWhenAvailable>
<ExecutionTimeLimit>PT0S</ExecutionTimeLimit><RestartOnFailure><Interval>PT1M</Interval><Count>3</Count></RestartOnFailure>
</Settings>
<Actions Context="User"><Exec><Command>{command}</Command><Arguments>--webtoapp-notifications</Arguments></Exec></Actions>
</Task>"#);
        let doc=tempfile::Builder::new().suffix(".xml").tempfile()?.into_temp_path();
        let bytes:Vec<u8>=std::iter::once(0xfeffu16).chain(xml.encode_utf16()).flat_map(u16::to_le_bytes).collect();
        fs::write(&doc,bytes)?;
        let install=||run(Command::new(&tool).args(["/Create","/TN",name,"/XML"]).arg(&doc).arg("/F"));
        if install().is_ok() {return Ok(());}
        let regular=xml.lines().filter(|line|!line.starts_with("<LogonTrigger>") && !line.starts_with("<SessionStateChangeTrigger>")).collect::<Vec<_>>().join("\n");
        let bytes:Vec<u8>=std::iter::once(0xfeffu16).chain(regular.encode_utf16()).flat_map(u16::to_le_bytes).collect();
        fs::write(&doc,bytes)?;
        return install();
    }
    let action = format!("\"{exe}\" --webtoapp-notifications");
    let mut task=Command::new(tool);
    task.arg("/Create");
    if minutes==1440 {
        task.args(["/SC","DAILY"]);
    } else {
        task.args(["/SC","MINUTE","/MO",&minutes.to_string()]);
    }
    run(task.args(["/TN",name,"/TR",&action,"/IT","/F"]))
}

#[cfg(target_os="macos")]
fn schedule(name: &str, exe: &str, minutes: u64, enable: bool, realtime: bool) -> Result<()> {
    let path = dirs::home_dir().ok_or("Missing home directory")?.join("Library/LaunchAgents").join(format!("{name}.plist"));
    let uid = Command::new("/usr/bin/id").arg("-u").output()?;
    let uid: u32 = std::str::from_utf8(&uid.stdout)?.trim().parse()?;
    let domain = format!("gui/{uid}");
    let service = format!("{domain}/{name}");
    let launch = "/bin/launchctl";
    if Command::new(launch).args(["print",&service]).output()?.status.success() {
        run(Command::new(launch).args(["bootout",&service]))?;
    }
    if !enable {
        if path.try_exists()? { fs::remove_file(path)?; }
        return Ok(());
    }
    let escaped = exe.replace('&',"&amp;").replace('<',"&lt;").replace('>',"&gt;");
    let seconds = if realtime {60} else {minutes*60};
    let login=if realtime {"<key>RunAtLoad</key><true/><key>KeepAlive</key><dict><key>SuccessfulExit</key><false/></dict><key>ThrottleInterval</key><integer>5</integer>"} else {""};
    write(&path,format!(r#"<?xml version="1.0" encoding="UTF-8"?>
<plist version="1.0"><dict>
<key>Label</key><string>{name}</string>
<key>ProgramArguments</key><array><string>{escaped}</string><string>--webtoapp-notifications</string></array>
{login}
<key>StartInterval</key><integer>{seconds}</integer>
<key>LimitLoadToSessionType</key><string>Aqua</string>
</dict></plist>"#))?;
    if let Err(error) = run(Command::new(launch).args(["bootstrap",&domain]).arg(&path)) {
        fs::remove_file(path)?;
        return Err(error);
    }
    Ok(())
}

#[cfg(target_os="linux")]
fn schedule(name: &str, exe: &str, minutes: u64, enable: bool, realtime: bool) -> Result<()> {
    let dir = dirs::config_dir().ok_or("Missing config directory")?.join("systemd/user");
    let service = dir.join(format!("{name}.service"));
    let timer = format!("{name}.timer");
    let timer_path = dir.join(&timer);
    let systemctl = |args: &[&str]| run(Command::new("systemctl").arg("--user").args(args));
    if !enable {
        if timer_path.try_exists()? {
            systemctl(&["disable","--now",&timer])?;
            fs::remove_file(timer_path)?;
        }
        if service.try_exists()? {
            systemctl(&["stop",&format!("{name}.service")])?;
            fs::remove_file(service)?;
        }
        return systemctl(&["daemon-reload"]);
    }
    let path = exe.replace('\\',"\\\\").replace('"',"\\\"").replace('%',"%%");
    let kind = if realtime {"simple\nRestart=on-failure\nRestartForceExitStatus=SIGTERM SIGHUP SIGINT SIGPIPE\nRestartSec=2s"} else {"oneshot"};
    let limits = if realtime {"StartLimitIntervalSec=60s\nStartLimitBurst=6\n"} else {""};
    let timer_rules = if realtime {
        "OnActiveSec=1s\nOnUnitInactiveSec=75s\nAccuracySec=1s".to_owned()
    } else {
        format!("OnActiveSec={minutes}min\nOnUnitActiveSec={minutes}min")
    };
    write(&service, format!("[Unit]\nDescription=WebToApp notifications for {name}\n{limits}[Service]\nType={kind}\nExecStart=\"{path}\" --webtoapp-notifications\nTimeoutStartSec=120\n"))?;
    write(&timer_path, format!("[Unit]\nDescription=Check notifications for {name}\n[Timer]\n{timer_rules}\n[Install]\nWantedBy=timers.target\n"))?;
    let result=systemctl(&["daemon-reload"]).and_then(|_|systemctl(&["enable","--now",&timer]))
        .and_then(|_|systemctl(&["restart",&timer]));
    if result.is_err() {
        let _=systemctl(&["disable","--now",&timer]);
        fs::remove_file(timer_path)?;
        fs::remove_file(service)?;
    }
    result
}

pub fn start(id:&str)->Result<()> {
    let name=format!("{id}.webtoapp-notifications");
    #[cfg(target_os="windows")]
    {
        let root=std::env::var_os("SystemRoot").ok_or("Missing Windows directory")?;
        let tool=Path::new(&root).join("System32").join("schtasks.exe");
        run(Command::new(tool).args(["/Run","/TN",&name]))
    }
    #[cfg(target_os="macos")]
    {
        let output=Command::new("/usr/bin/id").arg("-u").output()?;
        let uid:u32=std::str::from_utf8(&output.stdout)?.trim().parse()?;
        run(Command::new("/bin/launchctl").args(["kickstart",&format!("gui/{uid}/{name}")]))
    }
    #[cfg(target_os="linux")]
    {
        run(Command::new("systemctl").args(["--user","start","--no-block",&format!("{name}.service")]))
    }
}
