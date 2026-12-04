# PSD-LCD 站台屏卡顿（已定位，待收尾 — 2026-12-05）

## 现象

- 1.20.1 Fabric，单机，站台 12×3 的 PSD-LCD。
- 无车 80~90 fps；列车进站、编组信息出现后掉到个位数，形态是「每几秒卡一下」。

## 根因（分段探针实测）

`[lte] psd lcd phase` 每 5 秒一行，单位 ms：

```
ad=37  card=2  logo=224  texts=2  arrival=3  right=1216  ticker=2
```

- `right` = 线路徽标 + 当前站 + **编组行**，占 1.2s —— 编组 12 节 = 12 张 2144×1024 卡片素材，**每次重绘都重新做 5 道逐级减半重采样**；
- `logo` = 地铁 M 标，同样是每次重绘重采样；
- 其余段（广告、卡片底、文字、到站行、标语）合计 < 50ms，全部可忽略。

结论：**不是读编组贵，是「画编组」贵**；车轮番进站导致内容哈希持续变化 → 频繁重绘 → 每帧叠 20ms 级重采样。

## 已修（仅 1.20.1，已刷实例验证通过）

1. `drawScaled` 成品缓存：按「素材身份 + 目标宽高」缓存缩放后的 `BufferedImage`，命中直接 blit；
   - 注意第一版实现有 bug：要求「减半后与目标差 ≤1px」才入缓存，实际永不命中 —— 已改成补最后一刀到目标尺寸再存。
   - 修复后用户实测「确实是修好了」。
2. 在此之前已做的（保留）：
   - `contentOf` 150ms 缓存（读时刻表/编组，非瓶颈但省 CPU）；
   - 链几何 `ChainInfo` 400ms 缓存（每格不再重复扫链）；
   - `upload` 脏矩形 + 上一帧像素数组（upload 316→80ms）；
   - `BITMAP_SCALE` 2.0 → 1.0（每格 520px，对齐 PIDS 512px 档）；
   - 关闭 Java2D 文字次像素 AA / 分数度量（paint 略有下降）；
   - `inkBounds` 墨迹包围盒缓存。

## 明天待办

1. **去掉临时探针**（发版前必做）：
   - `PsdLcdRenderer`：`perfHeartbeat`、`perf*` 字段与两行 INFO（`psd lcd perf` / `psd lcd phase`）；
   - `PsdLcdPainter`：`PHASE[]` 与各段 `System.nanoTime()` 包裹；
   - `PsdLcdTextures`：`reuses` / `recreates` / `Entry.uploadNs` 计数器；
   - 保留的有用部分（缓存、脏矩形、限流）不要一起删。
2. 复测帧率曲线（用户已确认不卡，收尾时再确认一次 `paint` < 100ms/5s）。
3. 同步其余七版（1.19.4 / 1.19.2 / 1.18.2 Fabric + 四个 Forge 的 java-gen）。
4. 同步后重新出 3.0.0 发布包（`release/` 目录现在是旧产物，不含这些修复）。

## 备注

- Forge 侧的 `PsdLcdPainter`/`PsdLcdRenderer`/`PsdLcdTextures` 在 `forge*/src/main/java-gen`，改法相同（反编译风格），同步时注意 `drawScaled` 的两处重载。
