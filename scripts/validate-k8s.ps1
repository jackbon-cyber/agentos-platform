# d:\myproject\agentos-platform\scripts\validate-k8s.ps1
<#
.SYNOPSIS
  校验 Kubernetes 清单的生产就绪约束。

.DESCRIPTION
  为什么需要脚本而不是「看一遍」：这些约束（探针、资源上限、非 root、密钥不落盘）
  一旦漏写，YAML 依然能 apply 成功，问题只在真实故障时才暴露。
  没有集群时也能执行，并对每条规则给出可核查的通过/失败。

.PARAMETER Overlay
  要校验的 overlay 目录；默认 base。
#>
[CmdletBinding()]
param(
  [string]$Overlay = "deploy/k8s/base"
)

$ErrorActionPreference = "Stop"
$root = Split-Path -Parent $PSScriptRoot
Set-Location $root

$rendered = kubectl kustomize $Overlay 2>&1
if ($LASTEXITCODE -ne 0) {
  Write-Output "FAIL: kustomize 渲染失败 ($Overlay)"
  $rendered | Select-Object -First 10
  exit 1
}
$text = $rendered -join "`n"

$failures = 0
function Check([string]$name, [bool]$ok, [string]$detail = "") {
  if ($ok) {
    Write-Output "  PASS  $name"
  } else {
    Write-Output "  FAIL  $name  $detail"
    $script:failures++
  }
}

Write-Output "校验 $Overlay"

# 1. 工作负载必须配置探针：没有探针，故障实例会一直收到流量。
foreach ($probe in @("startupProbe", "readinessProbe", "livenessProbe")) {
  Check "后端配置 $probe" ($text -match [regex]::Escape($probe))
}

# 2. 资源请求与上限：没有 limits 会被节点内存压力直接驱逐。
Check "配置了资源请求" ($text -match "requests:")
Check "配置了资源上限" ($text -match "limits:")

# 3. 非 root 与最小权限。
Check "runAsNonRoot" ($text -match "runAsNonRoot: true")
Check "禁用提权" ($text -match "allowPrivilegeEscalation: false")
Check "丢弃全部 capability" ($text -match 'drop: \["ALL"\]|drop:\s*\r?\n\s*- ALL')

# 4. 高可用：至少两个副本 + 中断预算。
Check "后端副本数 >= 2" ($text -match "replicas: 2")
Check "配置 PodDisruptionBudget" ($text -match "kind: PodDisruptionBudget")

# 5. 生产认证模式必须是 oidc：demo 模式不校验 IdP 令牌。
$isBase = $Overlay -like "*base*"
if ($isBase) {
  Check "生产清单使用 OIDC 模式" ($text -match "AGENTOS_IDP_MODE: oidc")
} else {
  Write-Output "  SKIP  认证模式（overlay 可覆盖，见 deploy/k8s/README.md）"
}

# 6. 不允许把真实密钥写进清单：只允许示例文件中的占位符。
Check "无明文密码" ($text -notmatch "password:\s*(?!REPLACE_ME)\S+" -or $text -match "secretKeyRef")

# 7. 网络策略存在：数据库端口不能对整个命名空间开放。
Check "存在 NetworkPolicy" ($text -match "kind: NetworkPolicy")

# 8. 优雅停机：滚动发布时不接受在途请求被切断。
Check "配置优雅停机宽限期" ($text -match "terminationGracePeriodSeconds:")

# 9. 镜像不可用 latest：不可复现的部署无法回滚到确定版本。
Check "未使用 latest 标签" ($text -notmatch "image: .*:latest")

# 10. 数据库账号在「应用配置」与「数据库初始化」之间必须一致。
#     真实集群验证时踩到过：应用连 agentos_app，而 PostgreSQL 只创建了 postgres，
#     结果应用能连上库却因角色不存在而全部失败。这是纯静态可查的不一致。
$dbUserInConfig = [regex]::Match($text, "AGENTOS_DB_USER\s*:\s*(\S+)").Groups[1].Value
$dbUserInPostgres = [regex]::Match($text, "name:\s*POSTGRES_USER\s*\r?\n\s*value:\s*(\S+)").Groups[1].Value
Check "数据库账号前后一致" `
  (-not $dbUserInConfig -or -not $dbUserInPostgres -or $dbUserInConfig -eq $dbUserInPostgres) `
  "config=$dbUserInConfig postgres=$dbUserInPostgres"

# 11. 迁移 Job 的 Pod 必须能被数据库的网络策略放行。
#     真实集群验证时踩到过：默认拒绝入站 + 数据库只放行 agentos-app，
#     迁移 Job 被静默阻断（超时而非报错），部署卡在第一步。
$migrateYaml = Get-Content "deploy/k8s/base/migrate-job.yaml" -Raw
$migrateLabel = [regex]::Match($migrateYaml, "(?s)template:.{0,200}?labels:\s*\r?\n\s*app:\s*(\S+)").Groups[1].Value
Check "迁移 Job 带可放行的 Pod 标签" ($migrateLabel -ne "" -and $text -match "app: $migrateLabel") `
  "migrate label='$migrateLabel'"

# 12. 控制台以非 root + 只读根文件系统运行时，nginx 的可写目录必须显式挂载。
#     真实集群验证时踩到过：/var/cache/nginx、/etc/nginx/conf.d 不可写导致 CrashLoopBackOff。
foreach ($path in @("/var/cache/nginx", "/etc/nginx/conf.d", "/var/run")) {
  Check "控制台挂载可写目录 $path" ($text -match [regex]::Escape("mountPath: $path"))
}

# 13. 非 root 进程写 emptyDir 需要 fsGroup，否则卷属主是 root。
Check "控制台配置 fsGroup" ($text -match "fsGroup: 101")

if ($failures -gt 0) {
  Write-Output "结果：$failures 项未通过"
  exit 1
}
Write-Output "结果：全部通过"
exit 0
