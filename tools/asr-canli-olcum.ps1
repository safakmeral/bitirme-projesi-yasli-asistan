# A2-5b: system (on-device) recognizer with the LIVE microphone on the connected phone.
# The 40 commands of docs/olcum/komut-listesi.md appear one by one on the phone screen; the person
# holding the phone reads each green prompt aloud, then stays silent on the brown ones (silence check).
# Only the recognized text of the made-up commands and timings are kept; no audio is stored.
# Results: docs/olcum/sonuclar/<run>/ (sonuclar.csv, ozet.md, ...); deleted from the phone afterwards.
#
# Examples:
#   .\tools\asr-canli-olcum.ps1 -Limit 3 -Sessiz 1                 # short trial
#   .\tools\asr-canli-olcum.ps1 -Calistirma tur2-canli-sistem       # full: 40 commands + 5 silent
#   .\tools\asr-canli-olcum.ps1 -Baslangic 21 -Limit 20 -Calistirma tur2-canli-sistem-b   # continue
param(
    [int] $Limit = 40,
    [int] $Baslangic = 1,
    [int] $Sessiz = 5,
    [int] $HazirlikMs = 1500,
    [string] $Calistirma = ("canli-" + (Get-Date -Format "yyyyMMdd-HHmmss")),
    [switch] $DerlemeYok
)

$ErrorActionPreference = "Stop"
$kok = Split-Path -Parent $PSScriptRoot
$paket = "tr.yasliasistan.speech.test"
$cihazKok = "/sdcard/Android/data/$paket/files"
$apk = Join-Path $kok "speech\build\outputs\apk\androidTest\debug\speech-debug-androidTest.apk"

function Bul-Adb {
    $aday = @()
    if ($env:ANDROID_HOME) { $aday += Join-Path $env:ANDROID_HOME "platform-tools\adb.exe" }
    if ($env:LOCALAPPDATA) { $aday += Join-Path $env:LOCALAPPDATA "Android\Sdk\platform-tools\adb.exe" }
    foreach ($a in $aday) { if (Test-Path $a) { return $a } }
    $komut = Get-Command adb -ErrorAction SilentlyContinue
    if ($komut) { return $komut.Source }
    throw "adb bulunamadı (docs/KURULUM.md)."
}

$adb = Bul-Adb
if (-not ((& $adb devices) | Where-Object { $_ -match "\tdevice$" })) { throw "Telefon bağlı değil (adb devices boş)." }

if (-not $DerlemeYok) {
    Write-Host "Test APK'sı derleniyor..."
    & (Join-Path $kok "gradlew.bat") -p $kok :speech:assembleDebugAndroidTest -q "-Pkotlin.compiler.execution.strategy=in-process"
    if ($LASTEXITCODE -ne 0) { throw "Derleme başarısız." }
}
Write-Host "Kuruluyor (kaldırmadan)..."
& $adb install -r -t $apk | Out-Host
if ($LASTEXITCODE -ne 0) { throw "Kurulum başarısız." }
# Microphone permission for the TEST APK only (the user app is not touched).
& $adb shell pm grant $paket android.permission.RECORD_AUDIO
& $adb shell input keyevent KEYCODE_WAKEUP | Out-Null

Write-Host ""
Write-Host "Telefonun kilidini açın ve ekrana bakın. Yeşil ekranda yazan cümleyi normal sesle okuyun;"
Write-Host "kahverengi 'SESSİZ KALIN' ekranında hiçbir şey söylemeyin. Toplam ~$([int](($Limit + $Sessiz) * 8 / 60) + 1) dakika."
Write-Host "Çalıştırma: $Calistirma   (ilerleme: adb logcat -s G13Canli)"
Write-Host ""

$arg = @("-e", "canli", "1", "-e", "run", $Calistirma, "-e", "limit", "$Limit", "-e", "from", "$Baslangic",
    "-e", "silent", "$Sessiz", "-e", "prepMs", "$HazirlikMs")
& $adb shell am instrument -w -r @arg -e class tr.yasliasistan.speech.asr.SystemLiveMicTest "$paket/androidx.test.runner.AndroidJUnitRunner" |
    Select-String -Pattern "INSTRUMENTATION_STATUS: (stream|stack)|OK \(|FAILURES|Tests run|shortMsg" | Out-Host

$hedef = Join-Path $kok "docs\olcum\sonuclar"
New-Item -ItemType Directory -Force $hedef | Out-Null
$eski = $ErrorActionPreference; $ErrorActionPreference = "Continue"
& $adb pull "$cihazKok/asr-olcum/$Calistirma" $hedef 2>&1 | Out-Null
$ErrorActionPreference = $eski
& $adb shell "rm -rf $cihazKok/asr-olcum/$Calistirma" | Out-Null
& $adb shell input keyevent KEYCODE_HOME | Out-Null
$ozet = Join-Path $hedef "$Calistirma\ozet.md"
if (Test-Path $ozet) {
    Get-Content $ozet -Encoding UTF8 | Out-Host
    Write-Host "Sonuçlar: $(Join-Path $hedef $Calistirma)"
} else {
    Write-Host "Sonuç bulunamadı. Ayrıntı: adb logcat -d -s G13Canli TestRunner"
}
