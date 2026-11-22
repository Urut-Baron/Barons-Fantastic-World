# Baron’s Fantastic World · 冰冠裂谷

Minecraft Java 1.21.1 · NeoForge 21.1.x · Java 21 · 0.2.0-alpha.1

把 JAR 放入对应游戏实例的 `mods` 文件夹。在创建世界的“世界”页，把“世界类型”切换为 **冰冠裂谷 / Icecrown Rift**。推荐体验种子为 `667`。世界类型决定主世界的生成方式，默认类型会生成普通地形。

主世界可建造范围为 Y=-64～511。低处有河甸和冷杉林，沿岩壁上升经过裸岩、断续的浅色岩层与高台，直到雪脊和冰面。四个群系随高度和局部湿度变化，可用 F3 查看。地貌与泉眼由种子生成。

## 本地构建

使用 Python 3 运行 `python3 build.py`（Windows 可用 `py -3 build.py`）。JAR 会出现在 `build/libs/`。本分支使用 NeoForge 的 lowcodefml 加载器，生成规则位于 `src/main/resources/data/barons_fantastic_world/worldgen/`。打包仅使用 Python 标准库。

## 专用服务器

使用 Minecraft 1.21.1、NeoForge 21.1.x 和 Java 21，把相同 JAR 安装到服务端和客户端。首次生成世界之前，在 `server.properties` 中设置以下值。已有服务器可以指定新的 `level-name` 保存这张地图。

```properties
level-type=barons_fantastic_world:icecrown
level-seed=667
```

1.16.5 Forge 版本在本仓库的 `main` 分支。
