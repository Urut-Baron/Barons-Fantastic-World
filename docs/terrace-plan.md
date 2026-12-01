# 岩台（层理）实现计划

## 目标

山体上出现 **3–8 格厚、外伸 2–8 格的水平岩板**，间隔 8–24 格；板顶可长草积雪，板下是空的。

验收：**剖面图上能数出悬挑**。沿剖面每列扫描，同一列出现“实心 → 空气 → 实心”即记为一个悬挑列；
目标悬挑列占比 **15%–35%**（阶段 A 先看有没有，阶段 B 看自然度）。

## 现状

- 默认主世界**没有**任何三维岩台代码。
- `RiftProfile.java:13` 的“岩台”是冰冠预设的二维剖面台阶（`rise(distance, 0.290, 0.370, 20)`），
  只在该世界类型生效，与默认主世界无关。
- 已有的 `outcrop` / `massif` 噪声只用于地表材质斑块，不产生悬挑。

## 阶段

| 阶段 | 内容 | 验收 | 负责 |
|---|---|---|---|
| **A** | 规则层理：加周期刻蚀，不加随机 | 剖面出现周期约 16 格的齿状悬挑 | GPT |
| **B** | 随机化：相位由 2D 噪声偏移（±period/2）、只在海岸附近出现 | 悬挑不再水平一致 | lead（alpha.26 已做） |
| **C** | 层理材质：按 Y 周期交替深板岩/黑石/凝灰岩 | 进游戏看崖壁横条 | GPT |
| **D** | 平台植被与积雪：板顶按噪声铺草/雪，树密度跟随 | 进游戏看板上有草和树 | GPT |
| **E** | 收尾：层理只出现在 300–800 格，不影响平原与海面 | 高度统计 + 剖面 | 双方 |

## 阶段 A 技术规格

新增 Java 密度函数 `Strata`：

```java
record Strata(DensityFunction argument, int period, double amplitude, int minY, int maxY)
```

计算：

```
fade(y)  = smoothstep(minY, minY+60, y) * (1 - smoothstep(maxY-60, maxY, y))
t        = (y - phase(x,z)) / period
notch(t) = pow(max(0, cos(2π t)), 6)        // 每 period 一道窄槽
density' = density - amplitude * fade(y) * notch(t)
```

- `phase` 在阶段 A 固定为 0（先看规则形状），阶段 B 再换成 2D 噪声 × period
- `period` 默认 16，`amplitude` 默认 4
- `fade` 保证层理只在 300–800 格出现，海平面与山顶不受影响

**接线要求**：只包 `final_density` 外层，**不要动 `initial_density_without_jaggedness`**，
否则会改变出生点与结构放置的高度估算。

## 验收方法

1. 构建 + 渲染 64×64 @12 高度图与 Z=1387 剖面（脚本见 `docs/terrain-render.md`）
2. 我会统计悬挑列占比：
   - 阶段 A：> 5% 即说明刻蚀生效
   - 阶段 B：目标 15%–35%
3. 同时确认：平原高度不变、峰值下降不超过 5%、渲染时间不超 60 秒

## 风险

- 刻蚀会作用到所有山体（含不想出现的区域）→ 靠 `fade` 限制高度区间
- 与 `SummitRelief` 的脊线叠加可能互相干扰 → 先只看剖面，再调 `amplitude`
- 3D 噪声增加采样成本 → 沿用 alpha.22 的列缓存思路，必要时把 `Strata` 也缓存

## 规则

- 一次只改一层，本阶段**不碰**高度、山形、材质
- 提交信息写「预期效果 + 验证方法」
- 已有 `docs/verification.md` 条目不要修改，验证结果由 lead 追加

## alpha.26 实现说明（lead）

- `phase`：`strata_phase` 噪声（xz_scale 0.03）× period × 0.5，每 30–50 格一段崖壁各自错位
- `mask`：`clamp(1 - 3×|continents + 0.1|, 0, 1)`（海岸带）× `(0.45 + 0.55×region)`，**内陆为 0**
- `amplitude`：4 → 2
- 剖面已确认槽位呈波浪状错位；内陆是否完全不出现，需要在远离海岸的山地再切一刀验证
