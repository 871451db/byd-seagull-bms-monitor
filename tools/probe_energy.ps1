# Read-only probe: energy breakdown related fids (instant consumption, battery power, AC states).
# SAFETY: only tx 5 (getInt) and tx 7 (getFloat) read transactions. Never tx 6.
param(
    [string]$Adb = 'adb',
    [string]$Serial = ''
)

$ErrorActionPreference = 'Continue'
if (-not (Get-Command $Adb -ErrorAction SilentlyContinue) -and -not (Test-Path $Adb)) { Write-Output "adb not found: $Adb"; exit 1 }
if (-not $Serial) {
    $devs = (& $Adb devices 2>&1 | Out-String)
    $m = [regex]::Match($devs, '(?m)^(\S+)\s+device')
    if ($m.Success) { $Serial = $m.Groups[1].Value } else { Write-Output 'No authorized device found.'; exit 0 }
}
Write-Output "Using device: $Serial"

function Invoke-Adb([string[]]$A) { return ((& $Adb @A 2>&1) | Out-String).Trim() }

# name, dev, constant fid
$cands = @(
    @('instantEvConsume',          1014, 1146095664),
    @('avgInstantEv200m',          1014, 1277186064),
    @('avgInstantEv200mFlag',      1014, 1277186075),
    @('avgEnergy50km',             1007, 1033224260),
    @('last50kmPowerConsumeYun',   1007, 509),
    @('last50kmPowerConsumeDD',    1007, 669),
    @('batteryPower',              1001, 1146095624),
    @('batteryCapacity',           1001, 1146095632),
    @('totalElecConsumptionStat',  1014, 1033199632),
    @('totalElecConsumptionPhm',   1014, 1033195580),
    @('powerMotorPower',           1005, 858),
    @('remainingBatteryPowerEv',   1005, 882903056),
    @('gbBatInstantCurrent',       1039, 1151338528),
    @('refTotalElecKnown',         1014, 1032871984),
    @('acPowerState',              1000, 330301456),
    @('acCompressorMode',          1000, 330301449),
    @('acPtcState',                1000, 766509068),
    @('acWarmState',               1000, 766509116),
    @('acVentilationState',        1000, 766509066),
    @('acWindLevel',               1000, 330301468),
    @('acTempMain',                1000, 330301480),
    @('acTempOut',                 1000, 330301496),
    @('airHeatingDisplay',         1007, 538),
    @('motorPowerState',           1020, 798),
    @('motorSpeed',                1020, 800),
    @('motorState',                1020, 801)
)

$rx = [regex]'Parcel\(\s*00000000\s+([0-9a-fA-F]{8})'
$rows = @()
foreach ($c in $cands) {
    $name = $c[0]; $dev = [int]$c[1]; $base = [long]$c[2]
    $fids = @($base)
    if ($base -gt 10000) { $fids += ($base - 2048) }
    foreach ($fid in $fids) {
        foreach ($tx in 5, 7) {
            $raw = Invoke-Adb @('-s', $serial, 'shell', "service call autoservice $tx i32 $dev i32 $fid")
            $m = $rx.Match($raw)
            if (-not $m.Success) { continue }
            $u = [Convert]::ToUInt32($m.Groups[1].Value, 16)
            $i = [BitConverter]::ToInt32([BitConverter]::GetBytes($u), 0)
            $f = [BitConverter]::ToSingle([BitConverter]::GetBytes($u), 0)
            $val = if ($tx -eq 7) { if ([double]::IsNaN($f) -or [double]::IsInfinity($f)) { 'NaN' } else { ('{0:G7}' -f $f) } } else { "$i" }
            $tag = if ($fid -eq $base) { 'raw' } else { 'm2048' }
            $rows += [PSCustomObject]@{ field = $name; dev = $dev; fid = $fid; tag = $tag; tx = $tx; int = $i; val = $val }
            Write-Output ("{0,-26} {1,-6} fid={2,-11} tx={3} -> {4}" -f $name, $tag, $fid, $tx, $val)
        }
    }
}
$out = Join-Path $PSScriptRoot 'probe_energy_result.csv'
$rows | Export-Csv -Path $out -NoTypeInformation -Encoding UTF8
Write-Output "Saved: $out"
