# 发现：地表高度估算与实际地形不一致（alpha.11 原版既有）

## 症状

用 RCON 在专用服务器（种子 667）上对比 `locate biome` 报告的高度与真实方块地表：

| 查询 | locate 报告 Y | 实际地表最高方块 Y |
|---|---:|---:|
| `#minecraft:is_mountain`（snowy_slopes） | 640 | **71** |
| `minecraft:plains` | 512 | **62** |
| `minecraft:snowy_plains` | 576 | **63** |
| `minecraft:desert` | 64 | 63 |

差距 500 格以上，而且在**未改动的 alpha.11 上同样存在**，不是后来改出来的。

另外沿 Z=0、X 从 -1280 到 +1280 采样 20 列，**全部是海平面（Y=62）的水**，没有陆地。

## 推测的机制

- 群系的 `depth` 参数、`locate`、出生点、结构放置都依赖 **`initial_density_without_jaggedness`** 求出的“地表高度”。
- 实际方块由 **`final_density`** 决定。
- 两者目前一个认为地表在 500–640，一个把地表压在 62–71。

## 后果（与已知问题对应）

1. **群系按“假的高山”分配**：雪原、雪山出现在海平面，所以玩家找不到真正的雪山。
2. **裂谷/高山看不出来**：`final_density` 在低处就把地形封住，抬不动。
3. **出生点可能落在水里**：出生点用同一套错误的高度估算。

## 下一步要查的

`final_density` 里按 `rift_weight` 分支：权重接近 0 时走 `when_in_range`（原版路径），
稍有权重就走 `when_out_of_range`，而后者混合的目标是 `rift_height`，它的基准值是 **62**。
如果大范围区域的 `rift_weight` 是“接近但不等于 0”，地形就会被拉向 62 —— 这正好解释“到处是海平面”。

验证方法：把 `rift_weight` 的 `range_choice` 阈值从 `1e-5` 改成更严格的判断，
或者直接在噪声设置里单独输出 `rift_height` 采样对比。

## 复现

```bash
./gradlew runServer          # run/server.properties 里开启 rcon
# RCON: locate biome minecraft:plains
# RCON: execute if block <x> <y> <z> minecraft:air   # 从 1020 往下逐格找地表
```
