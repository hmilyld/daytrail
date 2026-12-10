#!/usr/bin/env pwsh
# DayTrail 验收脚本：Debug/Release 构建 + 单测 + lint + 格式化检查。
#
# 用法：
#   .\scripts\verify.ps1            # 完整校验（Debug + Release）
#   .\scripts\verify.ps1 -Quick     # 只跑 Debug 那组
#   .\scripts\verify.ps1 -Install   # 校验后安装到已连接设备并启动
#
# 注意：AGP 9 默认只给 debug 变体创建 host test（本地单元测试），
# Release 变体需要在 app/build.gradle.kts 的 androidComponents 里显式开启，
# 因此下面的任务名仍然带 debug / release 前缀。
param(
    [switch]$Quick,
    [switch]$Install
)

$ErrorActionPreference = 'Stop'

$root = Split-Path -Parent $PSScriptRoot
Set-Location $root

# JDK/SDK 探测放在 toolchain.ps1，与 setup-my-app.ps1 共用，
# 避免两处候选路径清单各写一套、改一处忘另一处。
. (Join-Path $PSScriptRoot 'toolchain.ps1')
Set-ToolchainEnvironment -Root $root | Out-Null

$gradlew = Join-Path $root 'gradlew.bat'

# dist/ 只放临时测试产物（手动拷过去的测试 APK、一键改造向导生成的卡片等）。
# 发布前必跑本脚本，这里统一清空：避免把上一版的测试包误当成本次发布产物，
# 或留下一个「看起来能装」的旧包被覆盖安装。
$dist = Join-Path $root 'dist'
if (Test-Path $dist) {
    Get-ChildItem -Path $dist -Force | Remove-Item -Force -Recurse
    Write-Host '已清空 dist/（临时测试产物）' -ForegroundColor DarkGray
}

function Invoke-Gradle {
    param([string[]]$Tasks)
    # Windows PowerShell 5.1 在 $ErrorActionPreference='Stop' 下会把原生命令的
    # stderr 当成终止错误——哪怕 Gradle 构建成功（例如 ktlint 的「无法自动修正
    # 全部违规」只是一条提示），脚本也会直接中断。必须在调用期间放宽。
    $previous = $ErrorActionPreference
    $ErrorActionPreference = 'Continue'
    try {
        & $gradlew @Tasks --console=plain 2>&1 | ForEach-Object { Write-Host $_ }
        $code = $LASTEXITCODE
    } finally {
        $ErrorActionPreference = $previous
    }
    if ($code -ne 0) {
        throw "Gradle 失败：$($Tasks -join ' ')"
    }
}

Write-Host '=== 1/4 格式化检查 (spotlessCheck) ===' -ForegroundColor Cyan
Invoke-Gradle @(':app:spotlessCheck')

Write-Host '=== 2/4 Debug 构建 + 单测 + lint ===' -ForegroundColor Cyan
Invoke-Gradle @(':app:assembleDebug', ':app:testDebugUnitTest', ':app:lintDebug')

if (-not $Quick) {
    Write-Host '=== 3/4 Release 构建 + 单测 + lint ===' -ForegroundColor Cyan
    Invoke-Gradle @(':app:assembleRelease', ':app:testReleaseUnitTest', ':app:lintRelease')
}

Write-Host '=== 4/4 产物 ===' -ForegroundColor Cyan
$apks = Get-ChildItem -Path 'app\build\outputs\apk' -Filter '*.apk' -Recurse -ErrorAction SilentlyContinue
foreach ($apk in $apks) {
    $sizeMb = [math]::Round($apk.Length / 1MB, 2)
    Write-Host ("  {0}  ({1} MB)" -f $apk.FullName, $sizeMb)
}

if ($Install) {
    Write-Host '=== 安装到已连接的设备 ===' -ForegroundColor Cyan
    $adb = Join-Path $env:ANDROID_HOME 'platform-tools\adb.exe'
    & $adb install -r 'app\build\outputs\apk\debug\app-debug.apk'
    if ($LASTEXITCODE -ne 0) { throw 'adb install 失败' }
    # 包名可被 fork 改成自己的，启动组件必须跟着走；MainActivity 位于 namespace 下。
    $appId = Get-AppApplicationId -Root $root
    $namespace = Get-AppNamespace -Root $root
    & $adb shell am start -n "$appId.debug/$namespace.MainActivity"
}

Write-Host ''
Write-Host '全部通过。' -ForegroundColor Green
