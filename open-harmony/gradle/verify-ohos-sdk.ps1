#requires -Version 7.4
[CmdletBinding()]
param(
    [Parameter(Mandatory)]
    [string] $NativeSdk,

    [string] $KotlinClang
)

$ErrorActionPreference = 'Stop'
$PSNativeCommandUseErrorActionPreference = $true
$harmonyDirectory = Split-Path -Parent $PSScriptRoot

$sdk = (Get-Item -LiteralPath $NativeSdk).FullName
$clang = Join-Path $sdk 'llvm/bin/clang.exe'
$readobj = Join-Path $sdk 'llvm/bin/llvm-readobj.exe'
$sysroot = Join-Path $sdk 'sysroot'
if (!(Test-Path -LiteralPath $clang -PathType Leaf) -or
    !(Test-Path -LiteralPath $readobj -PathType Leaf) -or
    !(Test-Path -LiteralPath $sysroot -PathType Container)) {
    throw "Pass the Windows OHOS SDK native directory containing llvm/bin and sysroot. Found $sdk."
}

$build = [System.IO.Directory]::CreateDirectory((Join-Path $harmonyDirectory 'build/sdk-probe')).FullName
$inputFile = Join-Path $harmonyDirectory 'verification/sdk-probe.c'
$binary = Join-Path $build 'librachel_ohos_sdk_probe.so'
$targetArgs = @('--target=aarch64-linux-ohos', "--sysroot=$sysroot", '-fPIC')
$linkerArgs = @()

if ($KotlinClang) {
    $kotlinClangPath = (Get-Item -LiteralPath $KotlinClang).FullName
    $kotlinLinker = Join-Path (Split-Path -Parent $kotlinClangPath) 'ld.lld.exe'
    if (!(Test-Path -LiteralPath $kotlinLinker -PathType Leaf)) {
        throw "Expected Kotlin's ld.lld.exe alongside clang.exe at $kotlinLinker."
    }
    $linkerArgs += "--ld-path=$kotlinLinker"
    $bitcode = Join-Path $build 'sdk-probe-kotlin.bc'
    $objectFile = Join-Path $build 'sdk-probe-kotlin.o'
    & $kotlinClangPath @targetArgs '-O2' '-emit-llvm' '-c' $inputFile '-o' $bitcode
    & $kotlinClangPath @targetArgs '-x' 'ir' '-c' $bitcode '-o' $objectFile
    $inputFile = $objectFile
    $binary = Join-Path $build 'librachel_ohos_kotlin_llvm_probe.so'
}

& $clang @targetArgs @linkerArgs '-shared' '-Wl,--no-undefined' $inputFile '-o' $binary
$elf = & $readobj '--file-header' '--needed-libs' $binary
if (($elf -join "`n") -notmatch 'Machine:\s+EM_AARCH64' -or
    ($elf -join "`n") -notmatch 'Type:\s+SharedObject') {
    throw "Expected an AArch64 ELF shared object at $binary."
}

$elf
Write-Output "OHOS arm64-v8a SDK probe passed. Library is at $binary."
