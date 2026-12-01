#requires -Version 7.4
[CmdletBinding()]
param(
    [Parameter(Mandatory)]
    [string] $NativeLibrary,

    [Parameter(Mandatory)]
    [string] $NativeSdk
)

$ErrorActionPreference = 'Stop'
$PSNativeCommandUseErrorActionPreference = $true
$harmonyDirectory = Split-Path -Parent $PSScriptRoot

$sdk = (Resolve-Path -LiteralPath $NativeSdk).Path
$probe = Get-Item -LiteralPath $NativeLibrary
$sdkPlatform = (Get-Item -LiteralPath $sdk).Parent.Parent
$sdkHome = $sdkPlatform.Parent.FullName
$studio = $sdkPlatform.Parent.Parent.FullName
$node = Join-Path $studio 'tools/node/node.exe'
$hvigor = Join-Path $studio 'tools/hvigor/bin/hvigorw.js'
$ohpm = Join-Path $studio 'tools/ohpm/bin/ohpm.bat'
$sdkPackage = Join-Path $sdkPlatform.FullName 'sdk-pkg.json'
foreach ($file in @($node, $hvigor, $ohpm, $sdkPackage)) {
    if (!(Test-Path -LiteralPath $file -PathType Leaf)) {
        throw 'HAP assembly needs the integrated DevEco Studio SDK and tools. Configure harmony.sdk.dir.'
    }
}

$project = [IO.Directory]::CreateDirectory((Join-Path $harmonyDirectory 'build/hap/project')).FullName
Copy-Item -Path (Join-Path $harmonyDirectory 'verification/hap/*') -Destination $project -Recurse -Force
$sdkInfo = (Get-Content -LiteralPath $sdkPackage -Raw | ConvertFrom-Json).data
$openHarmonySdk = [IO.Directory]::CreateDirectory((Join-Path $harmonyDirectory 'build/hap/openharmony-sdk')).FullName
$apiDirectory = Join-Path $openHarmonySdk $sdkInfo.platformVersion
$sdkComponents = (Get-Item -LiteralPath $sdk).Parent.FullName
if (!(Test-Path -LiteralPath $apiDirectory)) {
    New-Item -ItemType Junction -Path $apiDirectory -Target $sdkComponents | Out-Null
}
$sdkLink = Get-Item -LiteralPath $apiDirectory
if ($sdkLink.LinkType -ne 'Junction' -or $sdkLink.Target -ne $sdkComponents) {
    throw "Expected the generated SDK junction at $apiDirectory to point to $sdkComponents."
}
$profile = @{
    app = @{
        products = @(@{
            name = 'default'
            runtimeOS = 'OpenHarmony'
            compileSdkVersion = $sdkInfo.platformVersion
            # Keep the install floor in the plain API level format understood by the OpenHarmony guest.
            compatibleSdkVersion = 25
            targetSdkVersion = $sdkInfo.platformVersion
        })
        buildModeSet = @(@{ name = 'debug' })
    }
    modules = @(@{ name = 'entry'; srcPath = './entry'; targets = @(@{ name = 'default'; applyToProducts = @('default') }) })
}
$profile | ConvertTo-Json -Depth 8 | Set-Content -LiteralPath (Join-Path $project 'build-profile.json5') -Encoding utf8

$hvigorConfigDir = [IO.Directory]::CreateDirectory((Join-Path $project 'hvigor')).FullName
$hvigorPackage = Join-Path $studio 'tools/hvigor/hvigor/package.json'
$hvigorVersion = (Get-Content -LiteralPath $hvigorPackage -Raw | ConvertFrom-Json).version
@{ modelVersion = $hvigorVersion; dependencies = @{} } |
    ConvertTo-Json | Set-Content -LiteralPath (Join-Path $hvigorConfigDir 'hvigor-config.json5') -Encoding utf8
$projectPackage = Join-Path $project 'oh-package.json5'
$projectMetadata = Get-Content -LiteralPath $projectPackage -Raw | ConvertFrom-Json -AsHashtable
$projectMetadata.modelVersion = $hvigorVersion
$projectMetadata | ConvertTo-Json | Set-Content -LiteralPath $projectPackage -Encoding utf8

$abi = 'arm64-v8a'
$nativeLibs = [IO.Directory]::CreateDirectory((Join-Path $project "entry/libs/$abi")).FullName
$probeOut = $probe.Directory.FullName
$probeLib = 'librachel_ohos_probe.so'
$napiLib = 'librachel_probe_napi.so'
$cppLib = 'libc++_shared.so'
Copy-Item -LiteralPath $probe.FullName -Destination (Join-Path $nativeLibs $probeLib) -Force
Copy-Item -LiteralPath (Join-Path $sdk "llvm/lib/aarch64-linux-ohos/$cppLib") -Destination $nativeLibs -Force
$clangArgs = @(
    '--target=aarch64-linux-ohos', "--sysroot=$sdk/sysroot", '-fPIC', '-shared', '-O2'
    '-Wall', '-Wextra', '-Werror', "-I$probeOut", "-L$nativeLibs", '-Wl,--no-undefined', "-Wl,-soname,$napiLib"
    (Join-Path $project 'entry/src/main/cpp/probe_napi.c'), '-lrachel_ohos_probe', '-lace_napi.z', '-o', (Join-Path $nativeLibs $napiLib)
)
& (Join-Path $sdk 'llvm/bin/clang.exe') @clangArgs

$oldSdkHome = $env:DEVECO_SDK_HOME
$oldBaseSdkHome = $env:OHOS_BASE_SDK_HOME
$oldHvigorHome = $env:HVIGOR_USER_HOME
$oldPath = $env:Path
Push-Location $project
try {
    $env:DEVECO_SDK_HOME = $sdkHome
    $env:OHOS_BASE_SDK_HOME = $openHarmonySdk
    $env:HVIGOR_USER_HOME = Join-Path $harmonyDirectory 'vendor/hvigor-home'
    $env:Path = "$(Split-Path -Parent $node);$env:JAVA_HOME/bin;$oldPath"
    & $ohpm install --all
    & $node $hvigor --mode module -p 'module=entry@default' -p 'buildMode=debug' assembleHap --no-daemon
}
finally {
    Pop-Location
    $env:DEVECO_SDK_HOME = $oldSdkHome
    $env:OHOS_BASE_SDK_HOME = $oldBaseSdkHome
    $env:HVIGOR_USER_HOME = $oldHvigorHome
    $env:Path = $oldPath
}

$hap = Join-Path $project 'entry/build/default/outputs/default/entry-default-unsigned.hap'
$archive = [IO.Compression.ZipFile]::OpenRead($hap)
try {
    if (!$archive.GetEntry('ets/modules.abc')) { throw 'HAP is missing its compiled ArkTS entry.' }
    foreach ($name in @($probeLib, $napiLib, $cppLib)) {
        $entry = $archive.GetEntry("libs/$abi/$name")
        if (!$entry) { throw "HAP is missing libs/$abi/$name." }
        $stream = $entry.Open()
        try { $packagedHash = (Get-FileHash -InputStream $stream).Hash }
        finally { $stream.Dispose() }
        if ($packagedHash -ne (Get-FileHash -LiteralPath (Join-Path $nativeLibs $name)).Hash) {
            throw "HAP changed the contents of $name."
        }
    }
}
finally {
    $archive.Dispose()
}

$artifact = Join-Path $harmonyDirectory 'build/hap/rachel-ohos-probe-arm64-unsigned.hap'
Copy-Item -LiteralPath $hap -Destination $artifact -Force
Write-Output "HAP verified at $artifact."
