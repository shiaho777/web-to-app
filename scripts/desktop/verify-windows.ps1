param(
    [Parameter(Mandatory)][string]$Archive,
    [Parameter(Mandatory)][ValidatePattern('^[0-9a-fA-F]{64}$')][string]$Hash,
    [Parameter(Mandatory)][ValidatePattern('^(WTA-[0-9a-f]{8}-[0-9a-f]{3}|WEB-harbor|RUN-OPEN|RUN-GUARD|RUN-PRIVATE|SECURE|SEALED|BASIC|SOCKS|PAC|DNS|FOX|BOARD|ISOLATION|Example Domain|VITE-[0-9a-f]{12})$')][string]$Title,
    [switch]$WebSession
)
$ErrorActionPreference = 'Stop'
$actual = (Get-FileHash -Algorithm SHA256 $Archive).Hash
if ($actual -ne $Hash) { throw "Unexpected archive $actual" }
$folder = Join-Path ([System.IO.Path]::GetTempPath()) ([Guid]::NewGuid().ToString())
New-Item -ItemType Directory -Path evidence -Force | Out-Null
$env:GH_TOKEN = $null
if ($Title -in 'SECURE','SEALED','BOARD','BASIC','SOCKS','PAC','DNS','FOX') {
    if ($Title -in 'SOCKS','BASIC','PAC','DNS','FOX') {
        python -c "import cryptography"
        if ($LASTEXITCODE -ne 0) {
            python -m pip install --only-binary=:all: cryptography
            if ($LASTEXITCODE -ne 0) { throw 'Cannot prepare HTTPS verification service' }
        }
    }
    try {
        Expand-Archive -LiteralPath $Archive -DestinationPath $folder
        $name = if ($Title -in 'SEALED','BOARD') { 'Harbor Board' } else { 'Harbor Secure' }
        python -X utf8 "$PSScriptRoot/protected-fixture.py" "$folder/$name/$name.exe" evidence $Title
        if ($LASTEXITCODE -ne 0) { throw 'Protected export verification failed' }
    } finally {
        if (Test-Path $folder) { Remove-Item -LiteralPath $folder -Recurse }
    }
    return
}
if ($Title -eq 'ISOLATION') {
    try {
        Expand-Archive -LiteralPath $Archive -DestinationPath $folder
        python "$PSScriptRoot/verify-isolation.py" $folder
        if ($LASTEXITCODE -ne 0) { throw 'Storage isolation failed' }
    } finally {
        if (Test-Path "$folder/isolation") { Move-Item "$folder/isolation" evidence/ }
        if (Test-Path $folder) { Remove-Item -LiteralPath $folder -Recurse }
    }
    return
}
if ($Title -eq 'WEB-harbor' -and -not $WebSession) {
    python "$PSScriptRoot/web-fixture.py" evidence/web.json pwsh -NoProfile -File $PSCommandPath -Archive $Archive -Hash $Hash -Title $Title -WebSession
    if ($LASTEXITCODE -ne 0) { throw 'Website verification failed' }
    return
}
if ($Title.StartsWith('RUN-') -and -not $WebSession) {
    $mode = $Title.Substring(4).ToLowerInvariant()
    python "$PSScriptRoot/interaction-fixture.py" $mode evidence/windows-events.json pwsh -NoProfile -File $PSCommandPath -Archive $Archive -Hash $Hash -Title $Title -WebSession
    if ($LASTEXITCODE -ne 0) { throw 'Interaction verification failed' }
    return
}
Expand-Archive -LiteralPath $Archive -DestinationPath $folder
$project = switch -Wildcard ($Title) {
    'WTA-*' { 'Orbit Notes' }
    'WEB-*' { 'Harbor Live' }
    'RUN-OPEN' { 'Harbor Open' }
    'RUN-GUARD' { 'Harbor Guard' }
    'RUN-PRIVATE' { 'Harbor Private' }
    'Example Domain' { 'Example Web' }
    'VITE-*' { 'Harbor Board' }
}
$expectedTitle = $Title
$suffix = ''
if ($env:WTA_STAGE -eq 'restart') {
    $suffix = '-restart'
    $expectedTitle = $Title.Replace('RUN-', 'SESSION-')
}
$exe = (Get-Item -LiteralPath "$folder/$project/$project.exe").FullName
Add-Type -AssemblyName System.Drawing
$icon = [System.Drawing.Icon]::ExtractAssociatedIcon($exe).ToBitmap()
$icon.Save("$PWD/evidence/icon.png")
if ($project -eq 'Orbit Notes' -and $icon.GetPixel(1,1).ToArgb() -ne [System.Drawing.Color]::FromArgb(21,38,67).ToArgb()) {
    throw "Unexpected executable icon"
}
$icon.Dispose()
$env:EXPECTED_TITLE = $null
Add-Type -TypeDefinition @'
using System;
using System.Runtime.InteropServices;
public static class AppWindow {
    [DllImport("user32.dll", CharSet = CharSet.Unicode)]
    private static extern IntPtr FindWindowEx(IntPtr parent, IntPtr after, string cls, string name);
    [DllImport("user32.dll")]
    private static extern uint GetWindowThreadProcessId(IntPtr window, out uint pid);
    [DllImport("user32.dll")]
    private static extern bool IsWindowVisible(IntPtr window);
    [DllImport("user32.dll", CharSet = CharSet.Unicode)]
    private static extern int GetWindowText(IntPtr window, System.Text.StringBuilder value, int length);
    public static string Title(IntPtr window) {
        var value = new System.Text.StringBuilder(512);
        GetWindowText(window, value, value.Capacity);
        return value.ToString();
    }
    public static IntPtr Locate(uint pid, string title) {
        IntPtr window = IntPtr.Zero;
        while ((window = FindWindowEx(IntPtr.Zero, window, null, title)) != IntPtr.Zero) {
            GetWindowThreadProcessId(window, out uint owner);
            if (owner == pid && IsWindowVisible(window) && Title(window) == title) return window;
        }
        return IntPtr.Zero;
    }
    [StructLayout(LayoutKind.Sequential)]
    public struct Bounds { public int Left, Top, Right, Bottom; }
    [StructLayout(LayoutKind.Sequential)]
    struct Point { public int X, Y; }
    [DllImport("user32.dll")]
    static extern bool ClientToScreen(IntPtr window, ref Point point);
    [DllImport("user32.dll")]
    static extern bool GetClientRect(IntPtr window, out Bounds bounds);
    [DllImport("user32.dll")]
    static extern bool SetForegroundWindow(IntPtr window);
    [DllImport("user32.dll")]
    static extern bool SetCursorPos(int x, int y);
    [DllImport("user32.dll")]
    static extern IntPtr WindowFromPoint(Point point);
    [DllImport("user32.dll")]
    static extern IntPtr GetAncestor(IntPtr window, uint flags);
    [DllImport("user32.dll")]
    static extern uint GetDpiForWindow(IntPtr window);
    [DllImport("user32.dll")]
    static extern void mouse_event(uint flags, uint dx, uint dy, uint data, UIntPtr info);
    public static void ClickControl(IntPtr window, bool back) {
        SetForegroundWindow(window);
        System.Threading.Thread.Sleep(120);
        if (!GetClientRect(window, out Bounds rect)) throw new Exception("Missing client area");
        double scale = GetDpiForWindow(window)/96.0;
        Point point = new Point { X=back ? (int)(36*scale) : rect.Right-(int)(64*scale), Y=(int)((back ? 36 : 34)*scale) };
        if (!ClientToScreen(window, ref point) || !SetCursorPos(point.X, point.Y))
            throw new Exception("Cannot position cursor");
        System.Threading.Thread.Sleep(70);
        if (GetAncestor(WindowFromPoint(point),2)!=window) throw new Exception("Countdown covered");
        Console.WriteLine("Win32 mouse click at {0},{1}", point.X, point.Y);
        mouse_event(2,0,0,0,UIntPtr.Zero);
        System.Threading.Thread.Sleep(65);
        mouse_event(4,0,0,0,UIntPtr.Zero);
    }
    [DllImport("user32.dll")]
    public static extern bool GetWindowRect(IntPtr window, out Bounds bounds);
    [DllImport("user32.dll")]
    public static extern bool PrintWindow(IntPtr window, IntPtr dc, uint flags);
}
'@
function Save-WindowCapture([string]$Destination) {
    $bounds = New-Object 'AppWindow+Bounds'
    if (-not [AppWindow]::GetWindowRect($handle, [ref]$bounds)) { throw "Cannot locate window" }
    $image = [System.Drawing.Bitmap]::new(($bounds.Right - $bounds.Left), ($bounds.Bottom - $bounds.Top))
    $graphics = [System.Drawing.Graphics]::FromImage($image)
    $dc = $graphics.GetHdc()
    try {
        $captured = [AppWindow]::PrintWindow($handle, $dc, 2)
    } finally {
        $graphics.ReleaseHdc($dc)
        $graphics.Dispose()
    }
    if (-not $captured) { throw 'Window capture failed' }
    $image.Save($Destination, [System.Drawing.Imaging.ImageFormat]::Png)
    $image.Dispose()
}

$pausedShot = $false
$clicks = 0
$actions = @('CLICK-', 'CONTINUE-')
if ($Title -eq 'RUN-OPEN' -or $Title -eq 'RUN-PRIVATE') { $actions = @('CLICK-', 'BACK-', 'CONTINUE-') }
$gecko = (Get-Content -LiteralPath "$folder/$project/runtime/config.json" -Raw | ConvertFrom-Json).gecko
$process = Start-Process -FilePath $exe -PassThru
$owner = $process.Id
$firefox = $null
$lastWindow = ''
try {
    $wanted = "$project $([char]0x2014) $expectedTitle"
    $end = [DateTime]::UtcNow.AddSeconds(90)
    while ([DateTime]::UtcNow -lt $end) {
        Start-Sleep -Milliseconds 160
        $process.Refresh()
        if ($gecko -and -not $firefox) {
            $instances = @(Get-CimInstance Win32_Process -Filter "Name='firefox.exe'")
            $direct = @($instances | Where-Object { $_.ParentProcessId -eq $process.Id })
            foreach ($candidate in $instances) {
                $related = $candidate.ParentProcessId -eq $process.Id -or $candidate.ParentProcessId -in $direct.ProcessId
                $matchesApp = $candidate.CommandLine -and $candidate.CommandLine.Replace('/', '\').Contains("$project\runtime\gecko\application.ini")
                if (-not ($related -or $matchesApp)) { continue }
                $appWindow = Get-Process -Id $candidate.ProcessId -ErrorAction SilentlyContinue
                if ($appWindow -and $appWindow.MainWindowHandle -ne [IntPtr]::Zero -and
                    ($matchesApp -or $appWindow.MainWindowTitle.StartsWith("$project "))) {
                    $owner = $candidate.ProcessId
                    $firefox = $appWindow
                    $child = $candidate
                    break
                }
            }
        }
        if ($process.HasExited) { throw "Application exited with code $($process.ExitCode)" }
        if ($env:WTA_STAGE -eq 'first' -and $clicks -lt $actions.Count) {
            $prefix = $actions[$clicks]
            $button = [AppWindow]::Locate($owner, $wanted.Replace('RUN-', $prefix))
            if ($button -ne [IntPtr]::Zero) {
                if ($prefix -eq 'BACK-') {
                    $handle = $button
                    Start-Sleep -Milliseconds 350
                    Save-WindowCapture "$PWD/evidence/windows-back.png"
                }
                [AppWindow]::ClickControl($button, ($prefix -eq 'BACK-'))
                $clicks++
            }
        }
        if (-not $pausedShot -and $env:WTA_STAGE -eq 'first') {
            $handle = [AppWindow]::Locate($owner, $wanted.Replace('RUN-', 'PAUSED-'))
            if ($handle -ne [IntPtr]::Zero) {
                Start-Sleep -Milliseconds 400
                Save-WindowCapture "$PWD/evidence/windows-paused.png"
                $pausedShot = $true
            }
        }
        $handle = [AppWindow]::Locate($owner, $wanted)
        if ($handle -ne [IntPtr]::Zero) { break }
        if ($gecko -and $firefox) {
            $firefox.Refresh()
            if ($firefox.MainWindowTitle -ne $lastWindow) {
                $lastWindow = $firefox.MainWindowTitle
                Write-Host "Gecko PID $owner, title $lastWindow"
            }
        }
    }
    if ($handle -eq [IntPtr]::Zero) {
        if ($gecko) {
            Get-CimInstance Win32_Process -Filter "Name='firefox.exe'" | ForEach-Object {
                $app = Get-Process -Id $_.ProcessId -ErrorAction SilentlyContinue
                Write-Host "Firefox PID $($_.ProcessId) parent $($_.ParentProcessId) app $($_.CommandLine -match 'application.ini') window $($app.MainWindowTitle)"
            }
            if ($firefox -and $firefox.MainWindowHandle -ne [IntPtr]::Zero) {
                $handle = $firefox.MainWindowHandle
                Save-WindowCapture "$PWD/evidence/windows-diagnostic.png"
            }
        }
        throw "No matching window for $wanted"
    }
    if ($env:WTA_STAGE -eq 'first' -and $clicks -ne $actions.Count) { throw "Missing native clicks" }
    $observedTitle = [AppWindow]::Title($handle)
    if ($observedTitle -cne $wanted) { throw "Unexpected title $observedTitle" }
    if ($gecko) {
        if (-not $firefox) { throw 'No Firefox child process' }
        $runtime = $child
    } else {
        $runtime = Get-CimInstance Win32_Process -Filter "ParentProcessId=$($process.Id)" |
            Where-Object { $_.Name -eq 'msedgewebview2.exe' } | Select-Object -First 1
        if (-not $runtime) { throw 'No WebView2 child process' }
    }
    Save-WindowCapture "$PWD/evidence/windows$suffix.png"
    $result = [ordered]@{
        system = [Environment]::OSVersion.VersionString
        archive = $actual
        executable = (Get-FileHash $exe).Hash
        title = $observedTitle
        engine = $runtime.Name
        webview = (Get-Item $runtime.ExecutablePath).VersionInfo.FileVersion
    } | ConvertTo-Json
    $result | Tee-Object -FilePath "evidence/windows$suffix.json"
} finally {
    if ($firefox -and -not $firefox.HasExited) { $firefox.CloseMainWindow() | Out-Null }
    if (-not $process.HasExited) {
        $process.CloseMainWindow() | Out-Null
        if (-not $process.WaitForExit(2500)) { $process.Kill($true); $process.WaitForExit() }
    }
    Remove-Item -LiteralPath $folder -Recurse
}
