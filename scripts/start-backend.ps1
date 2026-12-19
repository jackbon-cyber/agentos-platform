# d:\myproject\agentos-platform\scripts\start-backend.ps1
#
# 启动 AgentOS 后端。
#
# 为什么显式指定 JDK：本机 PATH 上的 java 可能是 17，
# 而工程以 21 编译（release 21），用错版本会在启动时抛 UnsupportedClassVersionError。

param(
  [string]$JavaHome = "F:\tools\jdk21\jdk-21.0.13+9",
  [int]$Port = 8082,
  [switch]$SkipBuild
)

$ErrorActionPreference = "Stop"
$root = Split-Path -Parent $PSScriptRoot
$env:JAVA_HOME = $JavaHome

$javaExe = Join-Path $JavaHome "bin\java.exe"
if (-not (Test-Path $javaExe)) {
  throw "找不到 JDK: $javaExe"
}

Push-Location $root
try {
  if (-not $SkipBuild) {
    mvn -B -q -pl agentos-app -am -DskipTests package
    if ($LASTEXITCODE -ne 0) { throw "Maven 构建失败（退出码 $LASTEXITCODE）" }
  }

  $jar = Join-Path $root "agentos-app\target\agentos-app-0.1.0-SNAPSHOT.jar"
  if (-not (Test-Path $jar)) { throw "找不到可执行 jar: $jar" }

  & $javaExe "-Dserver.port=$Port" -jar $jar
} finally {
  Pop-Location
}
