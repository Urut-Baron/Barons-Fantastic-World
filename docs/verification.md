# 验证记录

每版提交后的实测结果。**只由验证方（lead）追加**，作者不要修改已有条目。

工具：`./gradlew runServer` + `AtlasExport`（见 `docs/terrain-render.md`）。
固定取样：中心 (-1024, 1387)，高度图 64×64 @12 格/像素；剖面 Z=1387、X 起 -1536、宽 512。

---

## alpha.19 — Sharpen summits and carve winding ridgelines

- 构建：通过
- 高度（64×64 @12）：min 88 / p50 426 / p90 618 / max 802
- 剖面：中心从亮点变为暗色斑驳
- 结论：**削峰过度**。`SummitRelief` 最多减 190 格，几乎全山都在减，主峰被削平。

## alpha.20 — Ease the summit carving and add a cross-section renderer

- 构建：通过
- 高度（64×64 @12）：min 88 / p50 429 / p90 634 / **max 845**
- 结论：削峰力度减半（126/64 → 60/30）生效，峰回升 43 格。
- 新增工具：剖面渲染器。剖面显示山体是**单一圆顶**，无脊、无沟、无悬挑。

## alpha.21 — Carve warped main ridges and tapering spurs

- 构建：通过
- 高度（64×64 @12）：min 88 / p50 413 / p90 622 / **max 873**
- 剖面：由单穹顶变为**双峰 + 鞍部**
- 性能：每列采样约 **40 ms**（64×64 渲染 166 s，比 alpha.20 慢 2.9 倍）
- 结论：形状方向正确，但**采样成本回归**，进游戏会拖慢区块生成。

## alpha.22 — Cache mountain lift per sampled column

- 构建：通过
- 高度（96×96 @6）：min 248 / p50 475 / p90 716 / **max 873**
- 剖面：与 alpha.21 **SHA256 完全一致**（`d8815326…`）→ 纯性能改动，无形状变化
- 性能：每列 **8.6 ms**（96×96 渲染 79 s；alpha.21 同分辨率约需 6 分钟）
- 结论：缓存修复成功，约 4.7 倍提速，形状零回归。

## alpha.23 — Deepen high gullies and narrow summit shoulders

- 构建：通过
- 高度（64×64 @12，与 alpha.21 同口径）：min 88 / p50 413 / p90 613 / **max 854**
- 与 alpha.21 对比：p90 −9，最高 −19；鞍部更深、峰肩更窄，代价是峰顶低了 19 格
- 剖面：SHA256 `16a0d8c1…`（alpha.22 为 `d8815326…`），确有变化；主峰冠部变窄
- 性能：64×64 渲染 35 s、剖面 6.9 s，未回归
- 结论：**方向正确、力度克制**。峰肩收窄成立，但峰顶从 873 降到 854，属于可接受范围；沟仍不够深。

## alpha.24 — Carve regular strata in final overworld density

- 构建：通过
- 高度（64×64 @12）：min 88 / p50 413 / p90 613 / max 854 —— 与 alpha.23 **完全一致**，峰顶无损失
- 剖面：出现周期 16 的水平刻槽；**悬挑列 82%**（目标 15–35%），平均每列 11 段实心
- 性能：64×64 渲染 56 s（alpha.23 为 35 s，+60%，已接近 60 s 预算）
- 结论：机制生效，但**刻槽过密、作用范围过广**，剖面上像"切片"而不是岩台。
  下一步：`period` 16 → 40–60、只在陡坡生效、再加随机相位（阶段 B）。

## alpha.25 — Space strata farther apart and restrict carving to steep slopes

- 构建：通过
- 高度：min 88 / p50 413 / p90 613 / max 854 —— 与 alpha.24 一致
- 剖面：间距生效，平均实心段 **11.1 → 4.25**（进入 3–5 目标区间）；但**刻槽过深**，
  多处横向贯穿山体，看起来像一层层楼板而不是岩台
- 悬挑列占比 75%（指标失真：列只要跨过槽就算一段，仍需人工看图）
- 性能：64×64 渲染 55 s（alpha.24 为 56 s），无改善
- 结论：间距对了，**深度和水平度不对**。下一步：amplitude 4 → 2、加随机相位、
  陡坡掩码收紧。

## alpha.26 — Jitter the strata phase and restrict shelves to coasts

- 构建：通过
- 剖面（Z=1387）：槽位随相位噪声上下错位，不再是水平直线；振幅减半后切槽变浅
- 掩码：`clamp(1-3|continents+0.1|,0,1) × (0.45+0.55×region)`，理论上内陆为 0
- 未验证：内陆山地的剖面是否完全没有层理（需要换坐标再切一刀）
- 结论：随机性与“海岸变体”两项都接上了；观感仍需进游戏确认

## alpha.27 — Route the preview through TerraBlender regions

- 构建：通过
- 高度一致性实测（`bfw.probe.out`，24 列）：`initialDensityWithoutJaggedness` 与真实方块地表
  相差 **≤1 格**，因此“预览地形高度不准”不成立，问题在群系链路
- 修复：`AtlasBiomes` 不再用 `stable(...)` 当门槛。只要装了 TerraBlender 且是
  `MultiNoiseBiomeSource`，就走 `initializeForTerraBlender` 的区域预览；失败回退并显示 `TB失败`
- 预览标题会显示实际路径（`TB` / `TB失败` / `普通` / `无TB`），便于定位
- 无头等价测试（`-Dbfw.probe.biomes`）：加载 TerraBlender 后，预览 lookup 与真实
  biome source 在 120 个坐标上 **120/120 一致**，说明 TB 链路修好了
- 局限：本机测试环境没有 BOP，只能证明 TB 初始化链路正确；BOP 的具体群系仍需整合包里确认

---

## 待办（按优先级）

1. **山形**：削弱“圆顶感”，脊线要更锐、沟要更深（`depth` 上限目前 150）
2. **岩台/层理**：沿 Y 的周期性刻蚀 + 随机相位，剖面可验收
3. **瀑布/冰瀑、中央镂空**：需要自定义 feature 与 3D 噪声
4. **结构随地形抬升**：山顶村庄目前悬空
5. **原始需求**：大陆/海洋/气候分布（`docs/worldgen-design.md`）

## 每版验收模板

```
## alpha.NN — <提交标题>

- 构建：
- 高度（分辨率）：min / p50 / p90 / max
- 剖面：与上一版相比的变化（或 SHA256 是否一致）
- 性能：每列耗时 / 渲染用时
- 结论：<一句话，方向对不对、有没有回归>
```
