# Baron’s Fantastic World

Minecraft Java 1.21.1 · NeoForge 21.1.267 · JDK 21

把模组 JAR 放入游戏实例的 `mods` 文件夹，新建世界时使用默认世界类型。推荐体验种子为 `667`。专用服务器使用 `level-type=minecraft:normal`。

默认主世界可在 Y=-64～1023 建造。深裂谷逐渐展开成宽谷和平原，台地可以向内、顺着出口或同时沿两个方向降低。部分谷底平缓延伸，部分逐渐爬升至高处平原。森林、繁花森林、针叶林和积雪针叶林中增加了树木生成机会。

主世界沿用游戏的群系选择器。修改同一套主世界噪声设置或维度高度的模组、数据包需要单独验证。建议用新世界体验新版地形，已生成的区块保留原有地貌。

## 运行与构建

将 `JAVA_HOME` 指向 JDK 21。在 macOS 或 Linux 上运行 `./gradlew runClient` 启动开发客户端，运行 `./gradlew build` 构建模组。Windows 使用 `.\gradlew.bat runClient` 或 `.\gradlew.bat build`。首次构建需要联网下载依赖，成品位于 `build/libs/`。
