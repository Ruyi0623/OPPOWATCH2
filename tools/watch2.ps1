# OPPOWATCH2 统一入口（Windows PowerShell）
# 用法: .\tools\watch2.ps1 <命令>
# 命令: root | su | lowbat | zmod | wifi | power <档位> | fanqie | ai | esim | verify
# 说明: su/zmod/wifi 等安装脚本为 bash，Windows 下自动调用 Git Bash 执行；
#       未装 Git Bash 时请先安装 Git for Windows。
param([string]$Cmd = "help", [string]$Arg = "")
$Root = Split-Path -Parent $PSScriptRoot
function Invoke-Bash([string]$Script) {
    $bash = Get-Command bash -ErrorAction SilentlyContinue
    if (-not $bash) { Write-Error "未找到 bash，请先安装 Git for Windows"; exit 1 }
    & $bash.Source -lc $Script
    if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
}
switch ($Cmd) {
    "root"   { Set-Location "$Root\OPPO手表-一键Root"; & ".\一键Root.bat" }
    "su"     { Invoke-Bash "cd '$Root/OPPO手表-系统维护' && ./install-su.sh && ./root-manager/install.sh" }
    "lowbat" { Invoke-Bash "cd '$Root/OPPO手表-系统维护' && ./install-lowbat.sh" }
    "zmod"   { Invoke-Bash "cd '$Root/OPPO手表-模块链路' && ./install-zmod.sh && ./install.sh" }
    "wifi"   { Invoke-Bash "cd '$Root/OPPO手表-WiFi认证修复' && ./install.sh" }
    "power"  { if (-not $Arg) { $Arg = "status" }; Invoke-Bash "cd '$Root/OPPO手表-省电调度' && ./power.sh $Arg" }
    "fanqie" { Invoke-Bash "cd '$Root/OPPO手表-番茄下载/app' && ./build.sh && cd .. && ./install.sh" }
    "ai"     { Invoke-Bash "cd '$Root/OPPO手表-AI聊天/app' && ./build.sh && cd .. && ./install.sh" }
    "esim"   { Invoke-Bash "cd '$Root/OPPO手表-eSIM开通' && ./install.sh" }
    "verify" { adb shell getprop init.svc.zcodesu; adb shell "su -c id" }
    default  { Write-Host "用法: .\tools\watch2.ps1 <root|su|lowbat|zmod|wifi|power 档位|fanqie|ai|esim|verify>" }
}
