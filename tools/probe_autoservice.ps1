# Read-only probe of BYD autoservice via ADB shell (tx 5 = getInt, tx 7 = getFloat).
# Derived from GitHub research: shihabal3amri/DiPlay docs/BYD_NAVIGATION.md and AndyShaman/BYDMate FidMap.kt.
# SAFETY: this script only calls read transactions 5 and 7. It never sends tx 6 (write) or any broadcast/input.
param(
    [string]$Adb = 'adb',
    [string]$Serial = ''
)

$ErrorActionPreference = 'Continue'
if (-not (Test-Path $Adb)) { Write-Output "adb not found: $Adb"; exit 1 }

function Invoke-Adb([string[]]$AdbArgs) {
    $out = & $Adb @AdbArgs 2>&1
    return ($out | Out-String).Trim()
}

$devs = Invoke-Adb @('devices')
Write-Output '=== adb devices ==='
Write-Output $devs
if ($devs -notmatch '\sdevice\s*$' -and $devs -notmatch "`tdevice") {
    Write-Output 'No authorized device found. Connect the head unit by USB (ADB enabled) and retry.'
    exit 0
}
if (-not $Serial) {
    $m = [regex]::Match($devs, '(?m)^(\S+)\s+device')
    if ($m.Success) { $Serial = $m.Groups[1].Value }
}
Write-Output "Using device: $Serial"

$pre = @('-s', $Serial)
Write-Output '=== build / protocol ==='
foreach ($p in 'ro.build.version.release','ro.build.version.sdk','ro.car.protocol','ro.product.model','sys.usb.config') {
    $v = Invoke-Adb ($pre + @('shell', "getprop $p"))
    Write-Output ("{0} = {1}" -f $p, $v)
}
Write-Output '=== autoservice in service list ==='
$svc = Invoke-Adb ($pre + @('shell', 'service list'))
$auto = ($svc -split "`n") | Where-Object { $_ -match 'autoservice' }
if ($auto) { $auto | ForEach-Object { Write-Output $_.Trim() } } else { Write-Output 'autoservice: NOT FOUND in service list' }

# field, dev, fid, tx, kind (int/float), scale, offset, note
$probes = @(
    @('soc_canfd',          1014, 1246777400, 7, 'float', 1,    0,   '% SOC (CANFD address)'),
    @('soc_can',            1014, 1033543720, 7, 'float', 1,    0,   '% SOC (CAN address)'),
    @('range_canfd',        1014, 1246765118, 5, 'int',   1,    0,   'km electric range (CANFD)'),
    @('range_can',          1014, 1033203771, 5, 'int',   1,    0,   'km electric range (CAN)'),
    @('soh',                1014, 1145045032, 5, 'int',   1,    0,   '% battery health index'),
    @('batteryRemainKwh',   1005, 882901008,  7, 'float', 1,    0,   'kWh remaining (float only)'),
    @('bmsState',           1009, 876609560,  5, 'int',   1,    0,   '1=charging 2=finish 13=pause'),
    @('bmsState_old',       1009, 876611608,  5, 'int',   1,    0,   'legacy BMS state'),
    @('chargeGunState',     1009, 876609586,  5, 'int',   1,    0,   'gun connect state'),
    @('chargingType',       1009, 876609592,  5, 'int',   1,    0,   'charging type enum'),
    @('batteryType',        1009, -1728053169,5, 'int',   1,    0,   'battery type enum'),
    @('chargingCapacity',   1009, 666894360,  7, 'float', 1,    0,   'kWh charge capacity'),
    @('hvVoltage',          1009, 1145045000, 5, 'int',   1,    0,   'HV pack voltage raw'),
    @('hvCurrent',          1009, 1145045016, 7, 'float', 1,    0,   'HV current A (neg = charging)'),
    @('maxCellVoltage',     1014, 1147142192, 5, 'int',   0.001,0,   'V highest cell'),
    @('minCellVoltage',     1014, 1147142160, 5, 'int',   0.001,0,   'V lowest cell'),
    @('maxBatTemp',         1014, 1148190752, 5, 'int',   1,   -40,  'C highest battery temp'),
    @('minBatTemp',         1014, 1148190736, 5, 'int',   1,   -40,  'C lowest battery temp'),
    @('bmsMaxChargeKw',     1014, 877658136,  5, 'int',   0.1,  0,   'kW charge power allowed'),
    @('bmsMaxDischAllowKw', 1014, 877658120,  5, 'int',   0.1,  0,   'kW discharge power allowed'),
    @('bmsMaxDischargeKw',  1014, 1145045048, 5, 'int',   1,    0,   'kW battery available power'),
    @('insulationKohm',     1039, 1134559256, 5, 'int',   1,    0,   'kOhm insulation'),
    @('motorTempFront',     1039, 1154482192, 5, 'int',   1,    0,   'C front motor'),
    @('motorTempRear',      1039, 1155530768, 5, 'int',   1,    0,   'C rear motor'),
    @('inverterTempFront',  1039, 1154482184, 5, 'int',   1,    0,   'C front inverter'),
    @('inverterTempRear',   1039, 1155530760, 5, 'int',   1,    0,   'C rear inverter'),
    @('motorRpmFront',      1012, 1141899272, 5, 'int',   1,    0,   'rpm front motor'),
    @('motorRpmRear',       1012, 621805576,  5, 'int',   1,    0,   'rpm rear motor'),
    @('motorCurrFront',     1009, 1186988040, 7, 'float', 1,    0,   'A front motor current'),
    @('motorCurrRear',      1009, 1186988056, 7, 'float', 1,    0,   'A rear motor current'),
    @('totalElecConsumption',1014,1032871984, 7, 'float', 1,    0,   'kWh lifetime'),
    @('mileage',            1014, 1246765072, 5, 'int',   0.1,  0,   'km total'),
    @('voltage12v',         1001, 1128267816, 7, 'float', 1,    0,   'V 12V rail'),
    @('speed',              1013, -1807745016,7, 'float', 1,    0,   'km/h'),
    @('gear',               1011, 555745336,  5, 'int',   1,    0,   '1P 2R 3N 4D')
)

Write-Output '=== read-only autoservice probes ==='
$rx = [regex]'Parcel\(\s*00000000\s+([0-9a-fA-F]{8})'
$rows = @()
foreach ($p in $probes) {
    $name = $p[0]; $dev = [int]$p[1]; $fid = [int]$p[2]; $tx = [int]$p[3]; $kind = $p[4]; $scale = [double]$p[5]; $ofs = [double]$p[6]; $note = $p[7]
    $cmd = "service call autoservice $tx i32 $dev i32 $fid"
    $raw = Invoke-Adb ($pre + @('shell', $cmd))
    $m = $rx.Match($raw)
    $status = 'no-parcel'; $decoded = ''
    if ($m.Success) {
        $hex = $m.Groups[1].Value
        $u = [Convert]::ToUInt32($hex, 16)
        $i = [BitConverter]::ToInt32([BitConverter]::GetBytes($u), 0)
        if ($tx -eq 7) {
            $f = [BitConverter]::ToSingle([BitConverter]::GetBytes($u), 0)
            if ([double]::IsNaN($f) -or [double]::IsInfinity($f) -or [Math]::Abs($f) -gt 1e9) { $status = 'sentinel'; $decoded = "raw=$i" }
            else { $status = 'ok'; $decoded = ("{0:G6}" -f ($f * $scale + $ofs)) }
        } else {
            if ($i -le -10000 -or $i -eq 65535 -or $i -eq 2147483647) { $status = 'sentinel'; $decoded = "raw=$i" }
            else { $status = 'ok'; $decoded = ("{0:G6}" -f ($i * $scale + $ofs)) }
        }
    }
    $rows += [PSCustomObject]@{ field = $name; tx = $tx; dev = $dev; fid = $fid; status = $status; value = $decoded; note = $note }
    Write-Output ("{0,-22} tx={1} dev={2,-5} fid={3,-11} -> {4,-8} {5}" -f $name, $tx, $dev, $fid, $status, $decoded)
}
$outFile = Join-Path $PSScriptRoot 'probe_autoservice_result.csv'
$rows | Export-Csv -Path $outFile -NoTypeInformation -Encoding UTF8
Write-Output "Saved: $outFile"
Write-Output 'NOTE: sentinel means the field/address does not exist on this firmware. Do not send tx 6 (write) from this script.'
