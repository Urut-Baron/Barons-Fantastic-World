# Baron's Fantastic World

Minecraft 1.16.5 / Forge 36.2.42 / Java 8

这是一个以超高断层峡谷、垂直生态层、冰川、裸露岩层和温暖谷底为核心的世界生成模组。

## 当前状态

`0.1.0-alpha.2` 加入了第一套可运行功能：目标世界高度参数、垂直气候层模型以及游戏内调试命令。突破限高和真正的地形替换将在后续版本中逐步接入。

进入测试世界后可以使用：

```text
/bfw climate
/bfw profile 600
```

`climate`报告玩家当前高度对应的生态层；`profile <y>`可以预览Y=-64到767范围内规划的生态层。当前三个层级分别是谷底植被、裸露岩层和冰雪冠层。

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
