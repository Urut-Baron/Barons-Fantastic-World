# Baron's Fantastic World

Minecraft 1.16.5 / Forge 36.2.42 / Java 8

这是一个以超高断层峡谷、垂直生态层、冰川、裸露岩层和温暖谷底为核心的世界生成模组。

## 当前状态

`0.1.0-alpha.3` 加入了第一套真正可见的地形生成：主世界的新区块会出现周期性巨型裂谷、绿色谷底、浅水河道、裸露岩层与冰雪冠层。当前版本先在原版 0～255 高度内验证造型，突破限高会在地形形态稳定后接入。

> 地形只会出现在新生成的区块。测试 alpha.3 时请新建世界，不要继续使用 alpha.2 已经探索过的存档。

进入测试世界后可以使用：

```text
/bfw climate
/bfw profile 200
```

`climate`报告玩家当前高度对应的生态层；`profile <y>`可以预览Y=-64到767范围内规划的生态层。alpha.3 在原版高度内使用 Y=86 和 Y=174 作为岩层与冰雪层的参考线，同时保留未来扩展高度的预览范围。

## macOS 一键构建

需要 Apple Silicon 原生版 Azul Zulu JDK 8，默认路径为：

```text
/Library/Java/JavaVirtualMachines/zulu-8.jdk/Contents/Home
```

在 Finder 中双击 `build-mac.command`，或者在终端中运行：

```bash
./build-mac.command
```

首次构建会下载 Forge、Gradle 和 Minecraft 开发依赖，所需时间取决于网络情况。成功生成的模组 JAR 位于 `build/libs/`。

## 手动构建

```bash
BFW_JAVA8_HOME="/Library/Java/JavaVirtualMachines/zulu-8.jdk/Contents/Home"
JAVA_HOME="$BFW_JAVA8_HOME" PATH="$BFW_JAVA8_HOME/bin:$PATH" ./gradlew clean build
```

## 启动开发客户端

```bash
BFW_JAVA8_HOME="/Library/Java/JavaVirtualMachines/zulu-8.jdk/Contents/Home"
JAVA_HOME="$BFW_JAVA8_HOME" PATH="$BFW_JAVA8_HOME/bin:$PATH" ./gradlew runClient
```

开发运行目录为 `run/`，不会使用或修改正式 Minecraft 存档。
