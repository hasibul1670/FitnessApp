[CmdletBinding()]
param(
    [Parameter(Mandatory)][string]$Serial,
    [string]$Apk = 'result/ZenPulse-v1.2.0.apk',
    [string]$AppId = 'com.personal.myband',
    [ValidateSet('true', 'false')][string]$ExpectedSyncSetting,
    [string]$ScreenshotDirectory,
    [string]$Adb = (Join-Path $env:LOCALAPPDATA 'MyBandToolchain/sdk/platform-tools/adb.exe')
)
$ErrorActionPreference = 'Stop'

function Invoke-Adb {
    $output = & $Adb -s $Serial @args
    if ($LASTEXITCODE) { throw ($output -join [Environment]::NewLine) }
    $output
}

function Save-Screenshot([string]$Name) {
    if (!$ScreenshotDirectory) { return }
    $directory = New-Item -ItemType Directory -Force $ScreenshotDirectory
    & $Adb -s $Serial exec-out screencap -p > (Join-Path $directory.FullName "$Name.png")
    if ($LASTEXITCODE) { throw "Could not capture $Name" }
}

function Get-Screen {
    $dump = '/data/local/tmp/myband-smoke.xml'
    for ($attempt = 0; $attempt -lt 6; $attempt++) {
        $status = (& $Adb -s $Serial shell uiautomator dump $dump 2>&1) -join ''
        if ($LASTEXITCODE -eq 0 -and $status -match 'dumped to:') {
            return [xml]((Invoke-Adb shell cat $dump) -join '')
        }
        Start-Sleep -Milliseconds 750
    }
    throw 'Android UI Automator did not return a current screen.'
}

function Find-Node([xml]$Screen, [string]$XPath) {
    $node = $Screen.SelectSingleNode($XPath)
    if (!$node) { throw "Expected a visible element matching $XPath" }
    $node
}

function Tap-Node([System.Xml.XmlElement]$Node) {
    $bounds = [regex]::Match($Node.GetAttribute('bounds'), '^\[(\d+),(\d+)\]\[(\d+),(\d+)\]$')
    if (!$bounds.Success) { throw 'Could not parse element bounds' }
    $x = [int](([int]$bounds.Groups[1].Value + [int]$bounds.Groups[3].Value) / 2)
    $y = [int](([int]$bounds.Groups[2].Value + [int]$bounds.Groups[4].Value) / 2)
    $null = Invoke-Adb shell input tap $x $y
    Start-Sleep -Milliseconds 800
}

function Show-Tab([string]$Tab) {
    Tap-Node (Find-Node (Get-Screen) "//node[contains(@resource-id, ':id/bottom_nav_$Tab')]")
    $screen = Get-Screen
    $null = Find-Node $screen "//node[contains(@resource-id, ':id/bottom_nav_$Tab') and @selected='true']"
    $screen
}

if ((Invoke-Adb shell getprop ro.kernel.qemu).Trim() -ne '1') { throw 'Use a disposable Android emulator.' }
if ((Invoke-Adb shell getprop sys.boot_completed).Trim() -ne '1') { throw 'The emulator has not finished booting.' }
$apkPath = (Resolve-Path -LiteralPath $Apk).Path
Invoke-Adb install -r $apkPath
$launcher = "$AppId/nodomain.freeyourgadget.gadgetbridge.activities.ControlCenterv2"
$null = Invoke-Adb shell am force-stop $AppId
Invoke-Adb shell am start -S -W -n $launcher

$homeOrWelcome = "//node[contains(@resource-id, ':id/band_action') or @text='Explore ZenPulse']"
for ($attempt = 0; $attempt -lt 6; $attempt++) {
    $dashboardScreen = Get-Screen
    if ($dashboardScreen.SelectSingleNode($homeOrWelcome)) { break }
    Start-Sleep -Milliseconds 750
}
$welcome = $dashboardScreen.SelectSingleNode("//node[@text='Explore ZenPulse']")
if ($welcome) {
    if ($ExpectedSyncSetting) { throw 'Welcome reopened on an existing installation.' }
    Save-Screenshot 'onboarding'
    Tap-Node $welcome
    $dashboardScreen = Get-Screen
}
$null = Find-Node $dashboardScreen "//node[contains(@resource-id, ':id/band_action')]"
$null = Find-Node $dashboardScreen "//node[@text='Find Your Rhythm.']"
Save-Screenshot 'home'

$airplaneBefore = (Invoke-Adb shell settings get global airplane_mode_on).Trim()
$wifiBefore = (Invoke-Adb shell settings get global wifi_on).Trim()
try {
    $null = Invoke-Adb shell cmd connectivity airplane-mode enable
    $null = Invoke-Adb shell svc wifi disable
    Tap-Node (Find-Node $dashboardScreen "//node[contains(@resource-id, ':id/band_watch_faces')]")
    $gallery = Get-Screen
    $null = Find-Node $gallery "//node[@text='Xiaomi Smart Band 11 CN']"
    $null = Find-Node $gallery "//node[@text='Preview only']"
    $null = Find-Node $gallery "//node[@text='ZenPulse Studio']"
    Save-Screenshot 'studio'
    Tap-Node (Find-Node $gallery "//node[@text='Minimal White']")
    $null = Find-Node (Get-Screen) "//node[@text='Pure White']"
    Tap-Node (Find-Node (Get-Screen) "//node[@text='All watch faces']")
    $gallery = Get-Screen
    $null = Find-Node $gallery "//node[@text='All watch faces' and @selected='true']"
    # Switching back to All can preserve the visible collection's scroll position.
    for ($attempt = 0; $attempt -lt 8 -and !$gallery.SelectSingleNode("//node[@text='Pure Black']"); $attempt++) {
        $grid = Find-Node $gallery "//node[contains(@resource-id, ':id/watch_face_grid')]"
        $bounds = [regex]::Match($grid.GetAttribute('bounds'), '^\[(\d+),(\d+)\]\[(\d+),(\d+)\]$')
        $x = [int](([int]$bounds.Groups[1].Value + [int]$bounds.Groups[3].Value) / 2)
        $top = [int]$bounds.Groups[2].Value
        $bottom = [int]$bounds.Groups[4].Value
        $null = Invoke-Adb shell input swipe $x ($top + 50) $x ($bottom - 60) 330
        Start-Sleep -Milliseconds 500
        $gallery = Get-Screen
    }
    Tap-Node (Find-Node $gallery "//node[@text='Pure Black']")
    $detail = Get-Screen
    $null = Find-Node $detail "//node[contains(@text, 'verified wearable package')]"
    $null = Find-Node $detail "//node[contains(@text, 'Blood oxygen')]"
    Save-Screenshot 'studio-detail'
    Tap-Node (Find-Node $detail "//node[@text='Open full-screen preview']")
    $full = Get-Screen
    $null = Find-Node $full "//node[@content-desc='Pure Black']"
    Save-Screenshot 'studio-fullscreen'
    $null = Invoke-Adb shell input keyevent 4
    $detail = Get-Screen
    $favourite = Find-Node $detail "//node[@text='Favourite' or @text='Unfavourite']"
    if ($favourite.GetAttribute('text') -eq 'Favourite') { Tap-Node $favourite }
    $null = Find-Node (Get-Screen) "//node[@text='Unfavourite']"

    $null = Invoke-Adb shell am force-stop $AppId
    $null = Invoke-Adb shell am start -W -n $launcher
    Tap-Node (Find-Node (Get-Screen) "//node[contains(@resource-id, ':id/band_watch_faces')]")
    Tap-Node (Find-Node (Get-Screen) "//node[@text='Pure Black']")
    $null = Find-Node (Get-Screen) "//node[@text='Unfavourite']"
    $null = Invoke-Adb shell input keyevent 4
    Start-Sleep -Milliseconds 350
    $gallery = Get-Screen
    Tap-Node (Find-Node $gallery "//node[@class='android.widget.EditText']")
    $null = Invoke-Adb shell input text 'Oxygen%sFocus'
    $null = Find-Node (Get-Screen) "//node[@text='Oxygen Focus']"
} finally {
    if ($airplaneBefore -ne '1') { $null = Invoke-Adb shell cmd connectivity airplane-mode disable }
    if ($wifiBefore -eq '1') { $null = Invoke-Adb shell svc wifi enable }
}
$null = Invoke-Adb shell am force-stop $AppId
$null = Invoke-Adb shell am start -W -n $launcher
foreach ($tab in @('health', 'workouts', 'devices')) {
    $shownTab = Show-Tab $tab
    if ($tab -eq 'workouts' -and $shownTab.SelectSingleNode("//node[contains(@text, 'Jan 1, 1970')]")) {
        throw 'An empty workout history showed the Unix epoch as a recorded date.'
    }
    Save-Screenshot $tab
}
$settings = Show-Tab 'settings'
Save-Screenshot 'settings'
$sync = Find-Node $settings "//node[@text='Automatic band sync' and @checkable='true']"
$before = $sync.GetAttribute('checked')
if ($ExpectedSyncSetting -and $before -ne $ExpectedSyncSetting) { throw 'The existing sync preference did not survive the update.' }
Tap-Node $sync
$changed = Find-Node (Get-Screen) "//node[@text='Automatic band sync' and @checkable='true']"
if ($changed.GetAttribute('checked') -eq $before) { throw 'Automatic band sync toggle did not change.' }
Tap-Node $changed

$settings = Get-Screen
$diagnostics = $settings.SelectSingleNode("//node[@text='Connection diagnostics']")
if (!$diagnostics) {
    $pane = Find-Node $settings "//node[@class='android.widget.ScrollView' and @scrollable='true']"
    $bounds = [regex]::Match($pane.GetAttribute('bounds'), '^\[(\d+),(\d+)\]\[(\d+),(\d+)\]$')
    if (!$bounds.Success) { throw 'Could not parse the Settings scroll area.' }
    $x = [int](([int]$bounds.Groups[1].Value + [int]$bounds.Groups[3].Value) / 2)
    $top = [int]$bounds.Groups[2].Value
    $height = [int]$bounds.Groups[4].Value - $top
    $null = Invoke-Adb shell input swipe $x ($top + [int]($height * 0.84)) $x ($top + [int]($height * 0.26)) 350
    Start-Sleep -Milliseconds 800
    $diagnostics = Find-Node (Get-Screen) "//node[@text='Connection diagnostics']"
}
Tap-Node $diagnostics
$null = Find-Node (Get-Screen) "//node[contains(@text, 'Last authentication attempt')]"
$null = Invoke-Adb shell input keyevent 4
$dashboardScreen = Show-Tab 'dashboard'
Tap-Node (Find-Node $dashboardScreen "//node[contains(@resource-id, ':id/band_action')]")
$firstPairScreen = Get-Screen
$null = Find-Node $firstPairScreen "//node[contains(@resource-id, ':id/discovery_requirements_primary') or contains(@resource-id, ':id/discovery_start')]"

$null = Invoke-Adb shell am force-stop $AppId
Invoke-Adb shell am start -S -W -n $launcher
$null = Find-Node (Get-Screen) "//node[contains(@resource-id, ':id/band_action')]"
'Installed, confirmed offline ZenPulse Studio, detail, full-screen preview, search and favourite persistence, opened each tab, exercised sync settings and diagnostics, opened pairing, and relaunched.'
