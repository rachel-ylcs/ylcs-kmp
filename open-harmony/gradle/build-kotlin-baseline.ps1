#requires -Version 7.4
[CmdletBinding()]
param(
    [string] $Jdk17,
    [switch] $PrepareOnly,
    [switch] $Offline
)

$ErrorActionPreference = 'Stop'
$PSNativeCommandUseErrorActionPreference = $true
$harmonyDirectory = Split-Path -Parent $PSScriptRoot

$catalog = Get-Content -LiteralPath (Join-Path $harmonyDirectory '../libs.versions.toml') -Raw
$versionEntry = [regex]::Match($catalog, '(?m)^kotlin\s*=\s*"([0-9][A-Za-z0-9.-]*)"\s*$')
if (!$versionEntry.Success) {
    throw 'Cannot read the Kotlin version from libs.versions.toml.'
}

$version = $versionEntry.Groups[1].Value
$tag = "v$version"
$vendor = Join-Path $harmonyDirectory 'vendor'
$source = Join-Path $vendor "kotlin-$version"
$wrapper = Join-Path $source 'gradlew.bat'
$upstream = 'https://github.com/JetBrains/kotlin.git'

if (!(Test-Path -LiteralPath $source)) {
    if ($Offline) {
        throw "Kotlin $tag has no prepared checkout at $source."
    }
    [void] [System.IO.Directory]::CreateDirectory($vendor)
    git clone --config core.longpaths=true --depth=1 --single-branch --branch $tag --filter=blob:none -- $upstream $source
}

if (!(Test-Path -LiteralPath $wrapper -PathType Leaf)) {
    throw "The checkout at $source is incomplete. Verify the upstream checkout before building."
}

$origin = git -C $source remote get-url origin
if ($origin -ne $upstream) {
    throw "The checkout at $source has an unexpected origin ($origin)."
}

$revision = git -C $source rev-parse --verify HEAD
$tagRevision = git -C $source rev-parse --verify "refs/tags/$tag^{commit}"
$trackedChanges = git -C $source status --porcelain=v1 --untracked-files=no
if ($tagRevision -ne $revision -or $trackedChanges) {
    throw "The Kotlin baseline requires a clean checkout at $tag. Review $source."
}

Write-Output "Kotlin $tag ($revision): $source"
if ($PrepareOnly) {
    return
}

$gradleHome = $env:GRADLE_USER_HOME
$konanHome = $env:KONAN_DATA_DIR
try {
    $env:GRADLE_USER_HOME = Join-Path $vendor 'gradle-home'
    $env:KONAN_DATA_DIR = Join-Path $vendor 'konan-data'
    $buildArgs = @(
        '-p', $source
        '--no-daemon'
        '--console=plain'
        '-Pkotlin.native.enabled=true'
        '-Pkotlin.build.internal.gradle.setup=false'
        ':kotlin-native:dist'
    )
    if ($Offline) {
        $buildArgs += '--offline'
    }
    if ($Jdk17) {
        $jdkPath = (Resolve-Path -LiteralPath $Jdk17).Path
        $buildArgs += "-Porg.gradle.java.installations.paths=$jdkPath"
    }
    & $wrapper @buildArgs
}
finally {
    $env:GRADLE_USER_HOME = $gradleHome
    $env:KONAN_DATA_DIR = $konanHome
}
