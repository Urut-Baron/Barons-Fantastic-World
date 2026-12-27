# 离线地形渲染器（开发用）

不开游戏，直接把地表高度采样成 PNG，用来检查山形。

## 用法

```bash
./gradlew runServer \
  -Dbfw.render.out=/tmp/map.png \
  -Dbfw.render.size=192 \
  -Dbfw.render.step=6 \
  -Dbfw.render.x=-1024 \
  -Dbfw.render.z=1387
```

- `size`：输出像素边长
- `step`：每像素代表多少方块（越小越细）
- `x` / `z`：中心坐标

渲染完成后服务器自动停服。

## 输出

- 连续色带：绿（低）→ 黄 → 褐 → 灰 → 白（高，960 格封顶）
- 西北向光照，能看到脊和谷
- 水面按深度分四档蓝

## 性能

`getBaseHeight` 每列要建一次噪声列，很慢：96×96（12 格/像素）约 66 秒。
想高频迭代，下一步应改成直接复用 `NoiseChunk` 采样，或开多线程。

## 已知限制

- 只有高度图，悬挑、洞穴、镂空**看不到**
- 颜色只反映高度，不反映材质

## 剖面图（alpha.20）

```bash
./gradlew runServer \
  -Dbfw.section.out=/tmp/section.png \
  -Dbfw.section.z=1387 \
  -Dbfw.section.x=-1536 \
  -Dbfw.section.width=512 \
  -Dbfw.section.step=2
```

- 画的是 `getBaseColumn` 的实心/空气，所以**悬挑、镂空、洞穴都能看见**
- 棕色是岩石，蓝色是水，深蓝是空气
- 青色点线是海平面

和高度图可以同时开：一次启动输出两张图。

已知限制：剖面不应用 surface rule，所以看不到雪/黑岩，只看形状。

## 地球仪地势预览（alpha.105）

使用专门的测试实例。把以下参数交给测试服的 Java 进程，启动后会输出 PNG 并自动停服。可以与高度图和剖面同时导出。

```text
-Dbfw.globe.out=globe.png -Dbfw.globe.x=2450 -Dbfw.globe.z=2640 -Dbfw.globe.zoom=7
```

中心 X、Z 默认均为 0。缩放范围为 1 到 16，默认 4。图像为 320 × 320 像素。程序使用当前世界的地球仪地势采样和光照，不绘制文字或定位标记。中远景的蓝线提示宽度会随比例尺改变，实际河宽请在新生成的区块中核对。
