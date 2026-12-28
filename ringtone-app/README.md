# 音坊（RingtoneCutter）

纯本地安卓铃声剪辑 App：扫描手机里所有音频/视频，分组管理，波形选段截取，设为铃声/通知音/闹钟。无广告、无账号、不绑音乐 App、不上传文件。

## 功能清单
- 扫描：MediaStore 扫全部音频 + 视频（MP4 等可提取声音）
- 分组：全部 / 按文件夹 / 按格式 / 收藏 / 自定义分组 / 视频提声，带搜索
- 收藏与自定义分组：星标收藏，右上角菜单加入/新建分组（本地 SharedPreferences 保存）
- 剪辑：波形图双手柄拖动选段，也可输入起止秒数；试听选段（到结束点自动停）
- 淡入淡出：开关 + 0.5/1/2 秒可选
- 导出：m4a（AAC 128kbps）到「音乐/音坊」
- 设为铃声 / 通知音 / 闹钟：写入系统 Ringtones/Notifications/Alarms 并设为默认

## 构建步骤（在你的电脑）
1. Android Studio 打开本文件夹（ringtone-app），等 Gradle Sync 完成（首次会下载依赖，走代理更快）
2. 若提示缺 gradle-wrapper.jar：在终端执行 `gradle wrapper`，或让 Android Studio 自动修复/使用其自带 Gradle
3. 手机开启 USB 调试连电脑，或用模拟器；点 Run ▶ 安装到手机
4. 首次打开点「授权并扫描」，允许读取音频/视频
5. 设铃声时若跳到系统「修改系统设置」页，打开开关后返回再点一次

要求：Android Studio Hedgehog 或更新，JDK 17，手机 Android 8.0+（minSdk 26），compileSdk 34。

## 代码结构
```
app/src/main/java/com/mj/ringtone/
  MainActivity.kt    Compose 界面：列表/分组/波形选段/试听/导出（深色主题）
  Models.kt          AudioItem + GroupStore（收藏/自定义分组）   ← Freepi DeepSeek 写
  AudioScanner.kt    MediaStore 扫描音频+视频、按文件夹/格式分组  ← Freepi DeepSeek 写
  AudioTrimmer.kt    MediaExtractor+Muxer 样本拷贝截取（AAC 源） ← Freepi DeepSeek 写
  RingtoneSetter.kt  写 MediaStore 标记 + 设默认铃声/通知/闹钟   ← Freepi DeepSeek 写
  AudioEngine.kt     解码→淡入淡出→AAC 重编码导出 + 波形峰值    ← 缪斯补
```

## 已知限制
- 导出格式为 m4a（AAC）。mp3 导出需要第三方编码器（如 LAME/FFmpeg），v1 未引入；m4a 做铃声完全够用，系统铃声列表能识别。
- 实际剪辑走 AudioEngine 重编码路径（支持 mp3/flac/mp4 等源 + 淡入淡出）；AudioTrimmer 样本拷贝路径保留作无损快速截取备用，界面暂未切换。
- DRM 保护或系统解码器不支持的格式（如部分 wma/ape）无法解码，试听/导出会报错提示。
- 波形为解码峰值近似，长文件（>10 分钟）生成稍慢；界面先出、波形后到。
- 设默认铃声需要 WRITE_SETTINGS 特殊权限，必须用户在系统设置页手动开，这是安卓规定。
- 未在真机验证（缪斯云电脑无 Android SDK，未出 APK）；首次构建若有编译报错，把报错发回即可修。

## 界面精修建议（给 freecode 里的 Gemini）
界面在 MainActivity.kt，主题色在文件顶部（Bg/Card/Accent/Accent2）。建议让 Gemini 精修：波形选段手柄与选区高亮、列表行信息层级、空状态与加载动画、编辑页按钮排布。核心逻辑文件（Models/AudioScanner/AudioTrimmer/RingtoneSetter/AudioEngine）不要动。
