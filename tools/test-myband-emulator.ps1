[CmdletBinding()]
param(
    [Parameter(Mandatory)][string]$Serial,
    [string]$Apk = 'result/MyBand-Personal-v1.0.0.apk',
    [string]$AppId = 'com.personal.myband',
    [string]$Adb = (Join-Path $env:LOCALAPPDATA 'MyBandToolchain/sdk/platform-tools/adb.exe')
)
$ErrorActionPreference = 'Stop'

function Invoke-Adb {
    $output = & $Adb -s $Serial @args
    if ($LASTEXITCODE) { throw ($output -join [Environment]::NewLine) }
    $output
}

function Get-Screen {
    $dump = '/data/local/tmp/myband-smoke.xml'
    $null = Invoke-Adb shell uiautomator dump $dump
    [xml]((Invoke-Adb shell cat $dump) -join '')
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
Invoke-Adb shell am start -W -n $launcher

$home = Get-Screen
$null = Find-Node $home "//node[contains(@resource-id, ':id/band_action')]"
foreach ($tab in @('health', 'workouts', 'devices')) { $null = Show-Tab $tab }
$settings = Show-Tab 'settings'
$sync = Find-Node $settings "//node[@text='Automatic band sync' and @checkable='true']"
$before = $sync.GetAttribute('checked')
Tap-Node $sync
$changed = Find-Node (Get-Screen) "//node[@text='Automatic band sync' and @checkable='true']"
if ($changed.GetAttribute('checked') -eq $before) { throw 'Automatic band sync toggle did not change.' }
Tap-Node $changed

Tap-Node (Find-Node (Get-Screen) "//node[@text='Connection diagnostics']")
$null = Find-Node (Get-Screen) "//node[contains(@text, 'Last authentication attempt')]"
$null = Invoke-Adb shell input keyevent 4
$home = Show-Tab 'dashboard'
Tap-Node (Find-Node $home "//node[contains(@resource-id, ':id/band_action')]")
$firstPairScreen = Get-Screen
$null = Find-Node $firstPairScreen "//node[contains(@resource-id, ':id/discovery_requirements_primary') or contains(@resource-id, ':id/discovery_start')]"

$null = Invoke-Adb shell am force-stop $AppId
Invoke-Adb shell am start -W -n $launcher
$null = Find-Node (Get-Screen) "//node[contains(@resource-id, ':id/band_action')]"
'Installed, launched, opened each tab, exercised sync settings and diagnostics, opened pairing, and relaunched.'
