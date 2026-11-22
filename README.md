# Baron’s Fantastic World · 冰冠裂谷

Minecraft Java 1.21.1、NeoForge 21.1.267、JDK 21。把 alpha.2 JAR 放进游戏实例的 mods 文件夹。新建世界时，在“世界”页选择“冰冠裂谷”。推荐种子 667。

## 从一个函数开始学 Java

打开 [RiftProfile.java](src/main/java/com/baronwu/fantasticworld/RiftProfile.java)。游戏先根据种子得到一个表示离裂谷中心远近的值 distance，然后调用 height(distance)。它返回基础高度，单位为方块。最后还会叠加山脊和碎石的起伏。

先看这一行：

```java
height += rise(distance, 0.215, 0.275, 68);
```

这是下段岩壁。距离小于或等于 0.215 时，这段岩壁贡献 0 格。到 0.245 时爬升了一半，贡献 34 格。达到 0.275 后，它贡献完整的 68 格。height += 会把这段爬升加到前面已经算出的高度上。把 68 改成 100，中点就会贡献 50 格。这一个数字会同时抬高岩壁之后的平台和山峰。

只试数学部分时，在项目根目录执行以下两条命令（JDK 21）：

```sh
javac -encoding UTF-8 -d build/lesson src/main/java/com/baronwu/fantasticworld/RiftProfile.java
jshell --class-path build/lesson
```

在 jshell 中逐行输入：

```text
import com.baronwu.fantasticworld.RiftProfile;
RiftProfile.height(0)
RiftProfile.height(0.245)
RiftProfile.height(1)
```

结果约为 61、138、342。这里使用的是地形噪声距离，同一个世界内每格对应的距离变化会随地点改变。

接着读 [RiftProfileDensity.java](src/main/java/com/baronwu/fantasticworld/RiftProfileDensity.java)。compute 从游戏取得当前位置的距离，调用上述函数，把结果换算成预设的单位。最后读 [BaronsFantasticWorld.java](src/main/java/com/baronwu/fantasticworld/BaronsFantasticWorld.java)，它把这个 Java 算法注册成游戏认识的 rift_profile 类型。世界预设通过 relief.json 引用它。群系、冰雪和地表材质可以继续在资源文件中调整。

## 运行或构建

先将 JAVA_HOME 指向 JDK 21。在 macOS 或 Linux 上运行 `./gradlew runClient` 可以直接启动开发客户端，运行 `./gradlew build` 可以构建模组。Windows 使用 `.\gradlew.bat runClient` 或 `.\gradlew.bat build`。第一次需要联网获取依赖。成品在 build/libs 下。

对比地形改动时，两次都用同一种子、新建冰冠裂谷世界，并前往同一坐标。已生成的区块会保留原有地形。
