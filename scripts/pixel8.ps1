param(
    [Parameter(Mandatory = $true)]
    [string]$Serial,
    [switch]$Pruebas,
    [switch]$Offline
)

$ErrorActionPreference = 'Stop'
$raiz = Split-Path -Parent $PSScriptRoot
$app = 'cl.inacap.lumina'
$adb = (Get-Command adb.exe -ErrorAction SilentlyContinue).Source
if (-not $adb) {
    $sdk = $env:ANDROID_HOME, $env:ANDROID_SDK_ROOT, "$env:LOCALAPPDATA\Android\Sdk" |
        Where-Object { $_ -and (Test-Path -LiteralPath (Join-Path $_ 'platform-tools\adb.exe')) } |
        Select-Object -First 1
    if (-not $sdk) { throw 'No se encuentra adb.exe. Configura ANDROID_HOME o agrega platform-tools al PATH.' }
    $adb = Join-Path $sdk 'platform-tools\adb.exe'
}

function Ejecutar-Adb {
    & $adb -s $Serial @args
    if ($LASTEXITCODE -ne 0) { throw "Error de ADB en $Serial (salida $LASTEXITCODE)." }
}

$avd = @(Ejecutar-Adb emu avd name)
if ($avd.Count -eq 0 -or $avd[0].Trim() -cne 'Pixel_8') {
    throw "El serial $Serial no corresponde a Pixel_8. Revisa los dispositivos con adb devices."
}

$tareas = @('--no-configuration-cache', ':app:assembleDebug')
if ($Pruebas) { $tareas += ':app:testDebugUnitTest', ':app:assembleDebugAndroidTest' }
if ($Offline) { $tareas += '--offline' }
& (Join-Path $raiz 'gradlew.bat') -p $raiz @tareas
if ($LASTEXITCODE -ne 0) { throw "Error de Gradle (salida $LASTEXITCODE)." }

Ejecutar-Adb install -r (Join-Path $raiz 'app\build\outputs\apk\debug\app-debug.apk')
try {
    if ($Pruebas) {
        Ejecutar-Adb install -r (Join-Path $raiz 'app\build\outputs\apk\androidTest\debug\app-debug-androidTest.apk')
        $resultado = Ejecutar-Adb shell am instrument -w -e clearPackageData false "$app.test/androidx.test.runner.AndroidJUnitRunner"
        $resultado
        if (($resultado -join "`n") -notmatch '(?m)^OK \([1-9]\d* tests?\)\s*$') {
            throw 'La suite instrumentada no finaliza con pruebas aprobadas.'
        }
    }
} finally {
    Ejecutar-Adb shell am start -n "$app/.MainActivity"
}
