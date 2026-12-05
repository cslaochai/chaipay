# 后端开发启动，跟 HIS 侧的 tools/backend-start.ps1 一套做法
#
# 做的事：
#   1. AppCDS：首次启动正常跑，退出时把加载过的类写成归档，之后启动直接映射，省类加载；
#   2. TieredStopAtLevel=1：只做 C1 编译，启动阶段不做 C2 优化（开发模式没人在意峰值性能）；
#   3. 关 JMX（IDEA 默认会开，注册几百个 MBean）；
#   4. 固定堆大小，避免启动期反复扩容。
#
# 用法：
#   .\tools\backend-start.ps1              # 启动（jar 不存在时才会尝试构建）
#   .\tools\backend-start.ps1 -Rebuild     # 强制重新打包
#
# 构建用 IDEA 自带的 Maven 3.9.9（Maven 面板 clean → package）；
# 命令行里 PATH 上的 mvn 是 3.2.5，构建不了 Boot 3，脚本会直接挡掉。
# 注意：AppCDS 第一次不会加速，正常退出（Ctrl+C 或让进程走 shutdown hook）后归档才生成。

param(
    [switch]$Rebuild
)

$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
$backend = Join-Path $root 'source\back_end'
$jar = Join-Path $backend 'corridor-web\target\corridor-web-1.0.0.jar'
$archive = Join-Path $backend 'corridor-web\target\corridor-app.jsa'

if ($Rebuild -or -not (Test-Path -LiteralPath $jar)) {
    $mvn = Get-Command mvn -ErrorAction SilentlyContinue
    if (-not $mvn) { throw '找不到 mvn，请在 IDEA 的 Maven 面板里 clean → package' }
    $ver = (& cmd /c "`"$($mvn.Source)`" -v" 2>$null | Select-Object -First 1)
    if ($ver -notmatch 'Maven (3\.[6-9]|[4-9]\.)') {
        throw "当前 mvn 版本过旧（$ver），构建不了 Spring Boot 3；请在 IDEA 的 Maven 面板里 clean → package"
    }
    Push-Location $backend
    try {
        & mvn -o -DskipTests -pl corridor-web -am package
        if ($LASTEXITCODE -ne 0) { throw "mvn 构建失败，退出码 $LASTEXITCODE" }
    } finally {
        Pop-Location
    }
}

if (-not (Test-Path -LiteralPath $jar)) { throw "jar 不存在：$jar" }

$jvm = @(
    '-XX:TieredStopAtLevel=1'
    '-Xms1024m'
    '-Xmx1024m'
    '-XX:+UseSerialGC'
    '-Dspring.jmx.enabled=false'
    '-Dspring.output.ansi.enabled=always'
    '-Dfile.encoding=UTF-8'
    "-XX:SharedArchiveFile=$archive"
    '-XX:+AutoCreateSharedArchive'
    '-Xlog:cds=warning'
)

Write-Host "[start] jar=$jar" -ForegroundColor Cyan
Write-Host "[start] cds=$archive $(if (Test-Path -LiteralPath $archive) { '(已存在，直接复用)' } else { '(首次运行，退出时生成)' })"
Write-Host "[start] workdir=$backend\corridor-web（H2 用的是相对路径 ./data/corridor）" -ForegroundColor Cyan

Push-Location (Join-Path $backend 'corridor-web')
try {
    & java @jvm -jar $jar @args
} finally {
    Pop-Location
}
