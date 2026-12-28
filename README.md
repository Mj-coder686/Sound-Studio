# 音坊 YinFang

音坊 - 安卓铃声剪辑 App，Kotlin + Jetpack Compose，纯本地无广告，截歌曲前奏当铃声。

## 简介
- 纯本地、无广告、无账号、不绑音乐 App、不上传文件
- 扫描手机音频，按时间最新在前，手动分组管理
- 波形选段截取，导出后可设为铃声 / 通知音 / 闹钟，也可只保存文件
- iOS 式极简、偏白色玻璃拟态 UI

## 版本
- `main` / tag `v3.0`：v3（versionCode 3 / versionName 3.0，包名 `com.mj.ringtone`），前后端合并版，含前端 `ui/` 与后端 `core/`
- `v2` 分支 / tag `v2.0`：v2 后端版

## 结构
```
ringtone-app/   Android 工程（Kotlin + Compose）
  app/src/main/java/com/mj/ringtone/
    ui/         前端界面
    core/       后端核心（扫描、导出、波形）
    contract/   前后端合同
```

## 构建
Android Studio 打开 `ringtone-app`，Gradle Sync 后 Run。要求 JDK 17、Android 8.0+（minSdk 26）。

## 已知待修（v3）
- 流畅度、全面屏误退、只保存文件落点、前端排序等，见 `音坊-v3修复派单.md`
