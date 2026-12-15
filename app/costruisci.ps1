# Prova il codice e costruisce app\out\salta.apk. Bastano tre scaricamenti ufficiali, niente Android Studio:
#   JDK 21 (adoptium.net), build-tools 34 e piattaforma Android 34 (dl.google.com/android/repository).
# Uso: .\app\costruisci.ps1 -Jdk C:\...\jdk-21 -BuildTools C:\...\android-14 -Piattaforma C:\...\android-34 -Chiave C:\...\chiave
# -Chiave e' una cartella FUORI dal repository: la prima volta vi crea la firma. Chi perde la firma
# deve disinstallare l'app prima di aggiornarla.
param([Parameter(Mandatory)][string]$Jdk, [Parameter(Mandatory)][string]$BuildTools,
      [Parameter(Mandatory)][string]$Piattaforma, [Parameter(Mandatory)][string]$Chiave, [switch]$SoloProve)
$ErrorActionPreference = 'Stop'
$qui = $PSScriptRoot; $out = Join-Path $qui 'out'
$env:JAVA_HOME = $Jdk; $env:PATH = "$Jdk\bin;$env:PATH"
function Invoke-Passo([string]$nome, [scriptblock]$passo) { & $passo; if ($LASTEXITCODE -ne 0) { throw "$nome non riuscito" } }
if (Test-Path $out) { Remove-Item $out -Recurse -Force }
New-Item -ItemType Directory "$out\prove", "$out\classi", "$out\gen" | Out-Null

# 1. prove sul computer, senza le classi che usano Android
$puri = 'Json', 'Rete', 'Telecomando', 'Segmenti', 'Logica' | ForEach-Object { "$qui\src\salta\$_.java" }
Invoke-Passo 'Compilazione delle prove' { javac -encoding UTF-8 -d "$out\prove" $puri "$qui\test\salta\Prove.java" }
Invoke-Passo 'Prove' { java -cp "$out\prove" salta.Prove }
if ($SoloProve) { return }

# 2. app
$jar = "$Piattaforma\android.jar"
Invoke-Passo 'aapt2 compile' { & "$BuildTools\aapt2.exe" compile --dir "$qui\res" -o "$out\res.zip" }
Invoke-Passo 'aapt2 link' { & "$BuildTools\aapt2.exe" link -I $jar --manifest "$qui\AndroidManifest.xml" -o "$out\grezzo.apk" "$out\res.zip" }
$tutti = (Get-ChildItem "$qui\src" -Recurse -Filter *.java).FullName
# -parameters: senza, il d8 di build-tools 34 si blocca sulle classi anonime prodotte da JDK 21
Invoke-Passo 'javac' { javac -encoding UTF-8 -parameters -Xlint:-options -source 8 -target 8 -bootclasspath "$jar;$BuildTools\core-lambda-stubs.jar" -d "$out\classi" $tutti }
$classi = (Get-ChildItem "$out\classi" -Recurse -Filter *.class).FullName
Invoke-Passo 'd8' { java -cp "$BuildTools\lib\d8.jar" com.android.tools.r8.D8 --release --min-api 24 --lib $jar --output $out $classi }
Invoke-Passo 'unione' { jar -uf "$out\grezzo.apk" -C $out classes.dex }
Invoke-Passo 'zipalign' { & "$BuildTools\zipalign.exe" -f 4 "$out\grezzo.apk" "$out\salta.apk" }

# 3. firma
$ks = "$Chiave\salta.p12"; $pw = "$Chiave\password.txt"
if (-not (Test-Path $ks)) {
  New-Item -ItemType Directory -Force $Chiave | Out-Null
  [IO.File]::WriteAllText($pw, [guid]::NewGuid().ToString('N'))
  Invoke-Passo 'keytool' { keytool -genkeypair -keystore $ks -storetype PKCS12 -storepass:file $pw -alias salta -keyalg RSA -keysize 3072 -validity 10950 -dname 'CN=Salta pubblicita' }
}
Invoke-Passo 'firma' { java -jar "$BuildTools\lib\apksigner.jar" sign --ks $ks --ks-pass "file:$pw" "$out\salta.apk" }
Remove-Item "$out\grezzo.apk", "$out\res.zip", "$out\classes.dex" -Force
"Pronta: $out\salta.apk ($([math]::Round((Get-Item "$out\salta.apk").Length / 1KB)) KB)"
