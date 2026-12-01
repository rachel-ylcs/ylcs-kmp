#requires -Version 7.4
[CmdletBinding()]
param(
    [Parameter(Mandatory)]
    [string] $NativeSdk,
    [string] $OfficialNative,
    [switch] $Offline,
    [switch] $ReuseToolchain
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
$vendor = Join-Path $harmonyDirectory 'vendor'
$upstream = Join-Path $vendor "kotlin-$version"
$patch = Join-Path $harmonyDirectory 'upstream/patches/kotlin-ohos-arm64.patch'
$patchHash = (Get-FileHash -LiteralPath $patch).Hash.Substring(0, 12).ToLowerInvariant()
$workspace = [IO.Directory]::CreateDirectory((Join-Path $vendor "ohos-$version-$patchHash")).FullName
$source = Join-Path $workspace 'source'
$dist = Join-Path $workspace 'dist'
$compilerPath = 'konan/lib/kotlin-native-compiler-embeddable.jar'
$java = Join-Path $env:JAVA_HOME 'bin/java.exe'

$oldGradle = $env:GRADLE_USER_HOME
$oldKonan = $env:KONAN_DATA_DIR
$oldSdk = $env:OHOS_NATIVE_SDK
$lock = [IO.File]::Open((Join-Path $vendor 'ohos-build.lock'), 'OpenOrCreate', 'ReadWrite', 'None')
try {
    $env:GRADLE_USER_HOME = Join-Path $vendor 'gradle-home'
    $env:KONAN_DATA_DIR = Join-Path $vendor 'konan-data'
    & (Join-Path $PSScriptRoot 'build-kotlin-baseline.ps1') -PrepareOnly -Offline:$Offline

    $gradleOptions = @('--no-daemon', '--console=plain')
    if ($Offline) { $gradleOptions += '--offline' }
    $env:OHOS_NATIVE_SDK = (Resolve-Path -LiteralPath $NativeSdk).Path.Replace('\', '/')

    $runtime = Join-Path $dist 'konan/targets/ohos_arm64/native/runtime.bc'
    $stdlibManifest = Join-Path $dist 'klib/common/stdlib/default/manifest'
    if ($ReuseToolchain -and (Test-Path -LiteralPath $runtime -PathType Leaf) -and
        (Test-Path -LiteralPath $stdlibManifest -PathType Leaf) -and
        (Select-String -LiteralPath $stdlibManifest -Pattern '^native_targets=.*\bohos_arm64\b' -Quiet)) {
        Write-Output "Kotlin/Native OHOS distribution at $dist."
        return
    }

    if (!(Test-Path -LiteralPath $source)) {
        git -C $upstream worktree add --detach $source "v$version"
    }
    $head = git -C $source rev-parse --verify HEAD
    $tagHead = git -C $upstream rev-parse --verify "refs/tags/v$version^{commit}"
    if ($head -ne $tagHead) { throw "Expected the isolated checkout at $source to use v$version." }
    $staged = git -C $source diff --cached --name-only
    if (!$staged) {
        git -C $source apply --index --check $patch
        git -C $source apply --index $patch
    }
    else {
        git -C $source apply --cached --reverse --check $patch
    }
    # The upstream stdlib version task updates this generated source.
    $unstaged = git -C $source diff --name-only -- . ':(exclude)libraries/stdlib/src/kotlin/util/KotlinVersion.kt'
    if ($unstaged) { throw "Review unstaged changes in $source before building." }

    if (!$OfficialNative) {
        $bundleName = "kotlin-native-prebuilt-windows-x86_64-$version"
        $cachedBundle = Join-Path $env:USERPROFILE ".konan/$bundleName"
        $officialDir = Join-Path $vendor 'official'
        $downloadedBundle = Join-Path $officialDir $bundleName
        if (Test-Path -LiteralPath (Join-Path $cachedBundle $compilerPath)) {
            $OfficialNative = $cachedBundle
        }
        else {
            $OfficialNative = $downloadedBundle
            $downloadMarker = Join-Path $downloadedBundle '.rachel-download-complete'
            if (!(Test-Path -LiteralPath $downloadMarker)) {
                if ($Offline) { throw "The official v$version Native distribution is unavailable offline." }
                [void] [IO.Directory]::CreateDirectory($officialDir)
                $archive = Join-Path $officialDir "$bundleName.zip"
                $url = "https://github.com/JetBrains/kotlin/releases/download/v$version/$bundleName.zip"
                $checksum = (Invoke-RestMethod "$url.sha256").Trim()
                if (!(Test-Path -LiteralPath $archive) -or (Get-FileHash -LiteralPath $archive).Hash -ne $checksum) {
                    Invoke-WebRequest -Uri $url -OutFile $archive
                }
                if ((Get-FileHash -LiteralPath $archive).Hash -ne $checksum) {
                    throw "SHA-256 mismatch for $archive."
                }
                [IO.Compression.ZipFile]::ExtractToDirectory($archive, $officialDir, $true)
                New-Item -ItemType File -Path $downloadMarker | Out-Null
            }
        }
    }

    $stock = (Resolve-Path -LiteralPath $OfficialNative).Path
    $baseCompiler = Join-Path $stock $compilerPath
    $stockVersion = & $java --enable-native-access=ALL-UNNAMED "-Dkonan.home=$stock" -cp $baseCompiler org.jetbrains.kotlin.cli.utilities.MainKt konanc -version
    if ($stockVersion -notcontains "Kotlin/Native: $version") { throw "Expected official Kotlin/Native $version at $stock." }

    $jvmCompiler = @('-cp', $baseCompiler, 'org.jetbrains.kotlin.cli.jvm.K2JVMCompiler',
        '-no-stdlib', '-no-reflect', '-cp', $baseCompiler, "-Xfriend-paths=$baseCompiler")
    $utilsSources = Get-ChildItem -LiteralPath (Join-Path $source 'native/utils/src') -Recurse -Filter '*.kt' -File
    $utilsArgs = Join-Path $workspace 'native-utils.args'
    $utilsSources.FullName | ForEach-Object { '"' + $_.Replace('\', '/') + '"' } | Set-Content -LiteralPath $utilsArgs -Encoding utf8
    $utilsJar = Join-Path $workspace 'kotlin-native-utils.jar'
    & $java @jvmCompiler -module-name kotlin-native-utils -d $utilsJar "@$utilsArgs"

    $changedSources = git -C $source diff --cached --name-only -- 'native/utils/src/*.kt' 'kotlin-native/backend.native/*.kt'
    $overlaySources = @($changedSources | ForEach-Object { Join-Path $source $_ })
    $overlayJar = Join-Path $workspace 'ohos-compiler.jar'
    & $java @jvmCompiler '-opt-in=kotlinx.cinterop.ExperimentalForeignApi' -module-name rachel_ohos_konan -d $overlayJar @overlaySources

    foreach ($directory in @('bin', 'konan', 'klib/common', 'licenses', 'tools')) {
        $destination = Join-Path $dist $directory
        [void] [IO.Directory]::CreateDirectory($destination)
        Copy-Item -Path (Join-Path $stock "$directory/*") -Destination $destination -Recurse -Force
    }
    # The upstream batch launcher must unquote a version such as "25" before parsing its major number.
    $launcher = Join-Path $dist 'bin/run_konan.bat'
    $launcherContent = [IO.File]::ReadAllText($launcher)
    if ($launcherContent.Contains('in ("%%i") do (') -and $launcherContent.Contains('!_version:~1!')) {
        $launcherContent = $launcherContent.Replace('in ("%%i") do (', 'in ("%%~i") do (').Replace('!_version:~1!', '!_version!')
        $launcherContent = $launcherContent.Replace('Note the leading quote.', 'The surrounding quotes have been removed.').
            Replace('Strip the leading quote.', 'Use the parsed major version.')
        [IO.File]::WriteAllText($launcher, $launcherContent)
    }
    $properties = Join-Path $dist 'konan/konan.properties'
    $targetProperties = Get-Content -LiteralPath (Join-Path $source 'kotlin-native/konan/konan.properties') |
        Where-Object { $_ -match '^[^=]+\.ohos_arm64\s*=' }
    Add-Content -LiteralPath $properties -Value (@('') + @($targetProperties)) -Encoding utf8

    $compiler = [IO.Compression.ZipFile]::Open((Join-Path $dist $compilerPath), [IO.Compression.ZipArchiveMode]::Update)
    try {
        $overlay = [IO.Compression.ZipFile]::OpenRead($overlayJar)
        try {
            foreach ($entry in $overlay.Entries) {
                if ($entry.FullName -notlike '*.class' -and $entry.FullName -notlike '*.kotlin_module') { continue }
                $compiler.GetEntry($entry.FullName)?.Delete()
                $inputStream = $entry.Open()
                $outputStream = $compiler.CreateEntry($entry.FullName).Open()
                try { $inputStream.CopyTo($outputStream) }
                finally { $inputStream.Dispose(); $outputStream.Dispose() }
            }
        }
        finally { $overlay.Dispose() }
    }
    finally { $compiler.Dispose() }

    $runtimeArgs = @(
        '-Pkotlin.native.enabled=true', '-Pkotlin.build.internal.gradle.setup=false'
        "-PohosNativeUtils=$utilsJar", "-Pkonan.home=$dist", "-PdeployVersion=$version"
        '-x', ':kotlin-native:distInvalidateStaleCaches', ':kotlin-native:ohos_arm64CrossDistRuntime'
    )
    & (Join-Path $source 'gradlew.bat') -p $source @gradleOptions @runtimeArgs

    $dlls = @(Get-ChildItem -LiteralPath (Join-Path $stock 'konan/nativelib') -Filter '*.dll' -File)
    if (!$dlls) { throw "No official Windows host DLLs found at $stock." }
    foreach ($dll in $dlls) {
        if ((Get-FileHash -LiteralPath $dll.FullName).Hash -ne
            (Get-FileHash -LiteralPath (Join-Path $dist "konan/nativelib/$($dll.Name)")).Hash) {
            throw "The official host DLL $($dll.Name) was modified."
        }
    }
    Write-Output "Verified $($dlls.Count) official Kotlin $version Windows host DLLs by SHA-256."
    $targets = & (Join-Path $dist 'bin/konanc.bat') -list-targets
    if ($targets -notcontains 'ohos_arm64') { throw 'The distribution launcher does not expose ohos_arm64.' }
    Write-Output "Kotlin/Native OHOS distribution at $dist."
}
finally {
    $lock.Dispose()
    $env:GRADLE_USER_HOME = $oldGradle
    $env:KONAN_DATA_DIR = $oldKonan
    $env:OHOS_NATIVE_SDK = $oldSdk
}
