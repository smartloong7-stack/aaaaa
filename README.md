# 课表闹钟（ClassAlarm）

专为个人使用打造的原生 Android 智能课表、日程提醒与系统闹钟助手（针对 **vivo OriginOS 7** 深度适配）。

## 核心功能
- **AI 智能助手（自然语言指令 + 截图识图二合一）**：
  - 支持 OpenAI 兼容多模态大模型接口（内置智谱 `GLM-4V-Flash` 免费模型、通义千问 `Qwen-VL`、硅基流动、Gemini、自定义接口）。
  - 直接输入自然语言指令即可**添加 / 修改 / 删除课程或考试/作业日程**（自动结合今天的真实日期和当前周次换算「下周五」「明天」等相对日期）。
  - 可随指令附带**课表截图、考试安排截图或作业群聊截图**，AI 自动结构化提取并展示待确认卡片，核对微调后一键执行。
- **考试与作业提交日程（提前 N 天桌面 & 锁屏倒计时）**：
  - 支持手动添加或通过 AI 添加考试、作业提交等日程，每条可自定义「提前 N 天开始提醒」与「已完成」勾选。
  - 进入提前 N 天窗口后，自动在**桌面小组件**和**未解锁锁屏静默卡片**亮起倒计时提醒条，每天零点自动刷新剩余天数。
- **按每天第一节课写入手机自带「系统闹钟」**：
  - 自动根据单双周、起止周次与开学第一周日期，筛选出每天真正有课的最早一节课，提前 N 分钟计算起床闹钟。
  - 调用 Android 原生 `AlarmClock.ACTION_SET_ALARM` 写入 OriginOS 系统时钟，提供「明天一键写闹钟」与「按周写入（单次/循环）」两种模式。
- **桌面小组件 + 未解锁锁屏显示（OriginOS 7 适配）**：
  - 桌面小组件显示今明两天各几节课、早课时间与临近考试/作业倒计时（`home_screen|keyguard`）。
  - 未解锁锁屏静默常驻卡片（`VISIBILITY_PUBLIC`，不响铃不震动），点亮屏幕免解锁一眼看清，并在设置页内置 OriginOS 7 锁屏通知与自启动权限直达按钮。

## 打包生成 APK

### 方式一：GitHub Actions 云端 2 分钟出包（推荐，本地免装 SDK）
1. 将本目录推送到你自己的 GitHub 私有仓库
2. 打开仓库的 **Actions** → 运行 **Build ClassAlarm APK**
3. 等待约 2 分钟，在页面底部 **Artifacts** 下载 `ClassAlarm-debug-apk`，传到 vivo 手机安装即可

### 方式二：Windows 本地一键编译
在网速良好时，在项目目录执行：
```powershell
powershell -ExecutionPolicy Bypass -File .\setup-and-build.ps1
```
编译完成后 APK 位于：`app/build/outputs/apk/debug/app-debug.apk`
