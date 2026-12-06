param(
    [string]$LibRoot = "",
    [string]$MavenRepo = "",
    [switch]$SkipLibBuild,
    [switch]$SkipTests
)

$ErrorActionPreference = "Stop"
$root = Split-Path -Parent $MyInvocation.MyCommand.Path
if ([string]::IsNullOrWhiteSpace($LibRoot)) {
    $LibRoot = Join-Path (Split-Path -Parent $root) "MoBoxGame-Lib"
}
if ([string]::IsNullOrWhiteSpace($MavenRepo)) {
    $MavenRepo = Join-Path (Split-Path -Parent $root) ".m2repo"
}
if (-not (Test-Path -LiteralPath $MavenRepo)) {
    New-Item -ItemType Directory -Force -Path $MavenRepo | Out-Null
}

Write-Host "==== MoBoxGame-Auth 构建 ===="
Write-Host "项目目录：$root"
Write-Host "Lib 目录：$LibRoot"
Write-Host "Maven 仓库：$MavenRepo"

if (-not $SkipLibBuild) {
    $libPom = Join-Path $LibRoot "pom.xml"
    $libMvn = Join-Path $LibRoot "mvnw.cmd"
    if (-not (Test-Path -LiteralPath $libPom)) {
        throw "找不到 MoBoxGame-Lib：$libPom"
    }
    if (-not (Test-Path -LiteralPath $libMvn)) {
        throw "找不到 Lib Maven Wrapper：$libMvn"
    }
    Push-Location $LibRoot
    try {
        $libArgs = @("-B", "-Dmaven.repo.local=$MavenRepo", "install", "-DskipTests")
        & $libMvn $libArgs
        if ($LASTEXITCODE -ne 0) {
            throw "MoBoxGame-Lib 安装失败，退出码：$LASTEXITCODE"
        }
    } finally {
        Pop-Location
    }
}

$mvn = Join-Path $root "mvnw.cmd"
Push-Location $root
try {
    if ($SkipTests) {
        $authArgs = @("-B", "-Dmaven.repo.local=$MavenRepo", "clean", "package", "-DskipTests")
    } else {
        $authArgs = @("-B", "-Dmaven.repo.local=$MavenRepo", "clean", "verify")
    }
    & $mvn $authArgs
    if ($LASTEXITCODE -ne 0) {
        throw "MoBoxGame-Auth 构建失败，退出码：$LASTEXITCODE"
    }
} finally {
    Pop-Location
}

Write-Host "构建完成：$(Join-Path $root 'target\MoBoxGame-Auth-0.1.0-SNAPSHOT.jar')"