# Third-Party Notices

Melo 以 GPL-3.0 发布。以下开源项目为 Melo 的设计与实现来源或依赖，版权归其各自作者所有：

## 参考并迁移思路/接口的项目

- **MusicOne**（https://github.com/h1son5633/MusicOne，GPL-3.0，上游 HGODLK/MusicOne）
  导航胶囊与透镜手势、歌词与播放内核思路、音源契约（SourceAuthentication / SourceContract）字段语义、网易云与酷狗音源的接口路径。
- **松果 SONG / Songguo-SONG**（https://github.com/h1son5633/Songguo-SONG，GPL-3.0）
  玻璃参数体系（GlassConfig / GlassParameters）、底栏收起与迷你播放器思路、LRC 与逐字歌词解析思路、R8 规则蓝本、网页登录路线。

## 主要依赖

- AndroidX Compose / Material3 / Lifecycle / Room / DataStore / Palette / ProfileInstaller（Apache-2.0，Google）
- Media3 ExoPlayer / Session（Apache-2.0，Google）
- Hilt / Dagger（Apache-2.0，Google）
- Coil 3（Apache-2.0，Coil Contributors）
- OkHttp（Apache-2.0，Square）
- kotlinx-coroutines（Apache-2.0，JetBrains）
- ZXing core（Apache-2.0，ZXing Authors）
- Kyant Backdrop / Shapes（Apache-2.0）——规格参考的玻璃渲染库；Melo 的玻璃组件为自绘实现，未直接打包该库，特此注明其设计参考来源。

各依赖的完整许可文本见其官方仓库。
