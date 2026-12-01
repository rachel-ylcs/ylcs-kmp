#requires -Version 7.4
[CmdletBinding()]
param(
    [Parameter(Mandatory)]
    [string] $DevEcoStudio,

    [Parameter(Mandatory)]
    [ValidatePattern('^[0-9a-fA-F]{64}$')]
    [string] $EmulatorUdid,

    [string] $Hap = (Join-Path (Split-Path -Parent $PSScriptRoot) 'build/hap/rachel-ohos-probe-arm64-unsigned.hap')
)

$ErrorActionPreference = 'Stop'
$PSNativeCommandUseErrorActionPreference = $true
$harmonyDirectory = Split-Path -Parent $PSScriptRoot

$bundle = (Get-Content -LiteralPath (Join-Path $harmonyDirectory 'verification/hap/AppScope/app.json5') -Raw |
    ConvertFrom-Json).app.bundleName
$hapPath = (Resolve-Path -LiteralPath $Hap).Path
$sdkLibs = Join-Path (Resolve-Path -LiteralPath $DevEcoStudio).Path 'sdk/default/openharmony/toolchains/lib'
$keytool = Join-Path $env:JAVA_HOME 'bin/keytool.exe'
$java = Join-Path $env:JAVA_HOME 'bin/java.exe'
$signTool = Join-Path $sdkLibs 'hap-sign-tool.jar'
# Public OpenHarmony SDK development keystore for the emulator.
$testPassword = '123456'
$signing = [IO.Directory]::CreateDirectory((Join-Path $harmonyDirectory 'build/hap/signing')).FullName
$testKeystore = Join-Path $signing 'OpenHarmony.p12'
Copy-Item -LiteralPath (Join-Path $sdkLibs 'OpenHarmony.p12') -Destination $testKeystore -Force
$appKeyAlias = 'openharmony application release'
$caKeyAlias = 'openharmony application ca'
$appLeaf = Join-Path $signing 'app-leaf.pem'

$appCertificate = Join-Path $signing 'app-cert.pem'
$authorities = @('ca', 'root ca') | ForEach-Object {
    $pem = Join-Path $signing "$_.pem"
    & $keytool -exportcert -rfc -alias "openharmony application $_" -keystore $testKeystore -storepass $testPassword -file $pem
    (Get-Content -LiteralPath $pem -Raw).Trim()
}
$dn = 'C=CN,O=OpenHarmony,OU=OpenHarmony Team,CN='
$issueOptions = @('-keyAlias', $appKeyAlias, '-issuerKeyAlias', $caKeyAlias,
    '-issuer', ($dn + 'OpenHarmony Application CA'), '-subject', ($dn + 'OpenHarmony Application Release'),
    '-keystoreFile', $testKeystore, '-keystorePwd', $testPassword, '-keyPwd', $testPassword, '-issuerKeyPwd', $testPassword,
    '-signAlg', 'SHA256withECDSA', '-outForm', 'cert', '-outFile', $appLeaf, '-validity', '8')
& $java -jar $signTool generate-app-cert @issueOptions
$developmentCert = (Get-Content -LiteralPath $appLeaf -Raw).Trim() -replace "`r`n", "`n"
[IO.File]::WriteAllText($appCertificate, ((@($developmentCert) + $authorities) -join "`n") + "`n")

$now = [DateTimeOffset]::UtcNow
$profile = Get-Content -LiteralPath (Join-Path $sdkLibs 'UnsgnedDebugProfileTemplate.json') -Raw | ConvertFrom-Json -AsHashtable
$profile.uuid = [guid]::NewGuid().ToString()
$profile.validity.'not-before' = $now.AddMinutes(-5).ToUnixTimeSeconds()
$profile.validity.'not-after' = $now.AddDays(7).ToUnixTimeSeconds()
$profile.'bundle-info'.'bundle-name' = $bundle
$profile.'bundle-info'.'development-certificate' = $developmentCert + "`n"
$profile.'debug-info'.'device-ids' = @($EmulatorUdid)
$profile.acls.'allowed-acls' = @()
$profile.permissions.'restricted-permissions' = @()
$profileJson = Join-Path $signing 'debug-profile.json'
$profile | ConvertTo-Json -Depth 8 | Set-Content -LiteralPath $profileJson -Encoding utf8

$signedProfile = Join-Path $signing 'debug-profile.p7b'
$signOptions = @('-signAlg', 'SHA256withECDSA', '-mode', 'localSign', '-keystoreFile', $testKeystore,
    '-keyPwd', $testPassword, '-keystorePwd', $testPassword)
& $java -jar $signTool sign-profile @signOptions -keyAlias 'openharmony application profile debug' -profileCertFile (Join-Path $sdkLibs 'OpenHarmonyProfileDebug.pem') -inFile $profileJson -outFile $signedProfile

$signedHap = Join-Path $harmonyDirectory 'build/hap/rachel-ohos-probe-arm64-emulator.hap'
& $java -jar $signTool sign-app @signOptions -keyAlias $appKeyAlias -appCertFile $appCertificate -profileFile $signedProfile -signCode '1' -inFile $hapPath -outFile $signedHap
& $java -jar $signTool verify-app -inFile $signedHap -outCertChain (Join-Path $signing 'verified-certs.cer') -outProfile (Join-Path $signing 'verified-profile.p7b')
Write-Output "Signed OpenHarmony emulator HAP at $signedHap."
