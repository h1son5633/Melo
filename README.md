# Melo

Melo 是一个磨砂玻璃风格的 Android 音乐 App（Kotlin + Jetpack Compose，单模块）。

- 内置音源：网易云音乐、酷狗音乐（进程内 `MusicSource` 接口，含扫码 / 验证码 / 网页登录，会话经 Android Keystore AES-GCM 加密后只保存在本机）
- 播放：Media3 ExoPlayer + MediaSessionService（通知栏 / 锁屏 / 耳机按键），队列与进度持久化，睡眠定时，音质切换
- 界面：全部控件为自绘磨砂玻璃组件（`GlassTokens` 统一令牌），悬浮玻璃胶囊底栏 + 迷你播放器，封面取色播放页，逐行 / 逐字歌词
- 本地音乐：MediaStore 扫描播放

设计与实现参考了同作者的 MusicOne（架构、导航、歌词与播放内核）与松果 SONG（玻璃参数与动效）两个 GPL-3.0 项目，以及 figma-glass-ui 的磨砂规格。第三方声明见 `THIRD_PARTY_NOTICES.md`。

## 构建

需要 JDK 17 与 Android SDK（compileSdk 37）。

```bash
./gradlew assembleRelease
```

GitHub Actions（`.github/workflows/build.yml`）会在每次推送时构建 release APK 并上传构建产物；推送 `v*` 标签时自动创建 GitHub Release（附 APK 与 `mapping.txt`）。

## 签名

- 若仓库 Secrets 中配置了 `KEYSTORE_BASE64`、`KEYSTORE_PASSWORD`、`KEY_ALIAS`、`KEY_PASSWORD`，CI 使用该固定签名。
- 未配置时，CI 自动生成一次性 keystore 完成签名，保证始终产出可安装 APK。**注意：一次性签名每次不同，升级安装需使用同一签名**——长期使用请生成自己的 keystore 并写入上述 Secrets（keystore 文件本身不要提交进仓库）。

## 使用声明

Melo 不是任何音乐平台的官方客户端；本应用不存储、不分发音频，不破解会员或付费限制；播放依赖用户本人账号的权益或本地文件；全部数据只保存在本机，无统计与广告 SDK。

## 许可

GPL-3.0，见 `LICENSE`。
