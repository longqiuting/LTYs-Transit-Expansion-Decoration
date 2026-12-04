# PSD-LCD 站台屏卡顿（未结，2026-12-04）

## 现象

- 1.20.1 Fabric，单机，站台上 12×3 的 PSD-LCD。
- 无车时 80~90 fps；列车进站、编组信息出现后掉到个位数，且是「每几秒卡一下」的形态。
- 用户在旁观点确认过：色带/画面无异常，纯性能问题。

## 已排除

| 怀疑 | 证据 | 结论 |
|---|---|---|
| 网络 | 单机 | 无关 |
| 服务端卡顿 | 日志有 `Can't keep up! Running 3248ms/64 ticks behind` | 是结果不是原因（客户端渲染线程被占满后整合服务端也停） |
| 贴图重建 | perf `recreate=0 reuse>0` | 无关 |
| 上传（setColor/glTexImage） | `upload` 316ms → 81ms（分辨率减半后） | 已优化，非主因 |
| 读取编组/时刻表 | `content` 仅 20~50ms / 5s | 无关（只是触发重绘） |
| 链扫描 | `chain` 1~2ms / 5s（已加 ChainInfo 缓存） | 无关 |

## 当前主因（数据）

```
psd lcd perf: calls=3484 drawn=1161 reuse=2322 recreate=0
  chain=1.2ms content=21.3ms paint=2449.9ms upload=81.9ms total=2572.6ms
```

`paint`（`PsdLcdPainter.paint()` 的 Java2D 绘制）占渲染线程 ~50% 时间。

## 已做（都在 1.20.1，已刷实例，未同步其余七版）

1. `PsdLcdRenderer`：内容 `contentOf` 150ms 缓存、链几何 `ChainInfo` 400ms 缓存；
2. `PsdLcdTextures.upload`：缓存上一帧像素 + 脏矩形，只写变化像素；
3. 重绘限流 `mayPaint(key, 500ms)`；
4. `PsdLcdLayout.BITMAP_SCALE` 2.0 → 1.0（每格 520px，对齐 PIDS 的 512px 档）；
5. `PsdLcdPainter.paint`：关掉文字次像素 AA / 分数度量 / RENDER_QUALITY；
6. `inkWidth/inkHeight/inkX0/inkY0` → 统一走 `inkBounds()` 缓存（`字体名|样式|字号|文字`，8192 条上限）；
7. perf 探针：`calls/drawn/reuse/recreate/chain/content/paint/upload/paints/total/avg`，5 秒一行。

**上述改完用户实测仍卡**，`paint` 仍在 2.3~2.6s/5s。

## 明天继续：下一步方向

1. **先看新日志的 `paint` 与 `paints`**（这次改动后才加了 `paints`）：
   - `paint` 高、`paints` 低 → 单次绘制本身贵，继续拆 `paintInto` 分段计时（card / logo / 文字 / 编组 / 广告图缩放）；
   - `paint` 中、`paints` 很高 → 改触发条件（倒计时秒级变化不该整屏重绘）。
2. 若确认是绘制本身：候选措施
   - 卡片素材 2144×1024 每次双线性缩放 → 预缩到目标尺寸缓存；
   - 分块重绘：只重画变化的行（编组行 / 倒计时行），其余从上一帧位图 blit；
   - 文字完全改成「预烘纹理 + 四边形拼装」（PIDS 走的那条路），彻底离开 Java2D；
   - 极端情况：编组行/倒计时降到 1 秒一次独立小贴图（像滚动标语那样），整屏位图只在站名/广告变化时重画。
3. 待用户拍板后再同步其余七版（现在只有 1.20.1 改过）。

## 未提交

本轮 PSD-LCD 的改动都在工作区，尚未 git commit（等验证通过再提交，避免半成品入库）。
