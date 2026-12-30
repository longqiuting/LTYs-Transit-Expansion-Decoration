# LTED · LTY's Transit Expansion Decoration

**3.0.2** 为 Minecraft 1.20.1 的 Fabric 和 Forge 提供独立安装包。LTED 在 MTR 3.x 基础上加入厦门、深圳、福州地铁与厦门 BRT 的站台门、乘客信息屏、闸机、售票机及车站装饰。模组 ID 为 `mtrlte`。

[GitHub 3.0.2](https://github.com/longqiuting/LTYs-Transit-Expansion-Decoration/releases/tag/v3.0.2) · [CurseForge](https://www.curseforge.com/minecraft/mc-mods/ltys-transit-expansion-decoration/files) · [网页版使用文档](https://longqiuting.github.io/LTYs-Transit-Expansion-Decoration/) · [离线使用文档](docs/USAGE.md) · [问题反馈](https://github.com/longqiuting/LTYs-Transit-Expansion-Decoration/issues)

## 安装

备份存档后，在客户端与服务端安装同一版本的 LTED 和对应加载器的 MTR 3.x 及依赖。Fabric 还需 Fabric API。两个 LTED 文件只选其一。按 **K** 打开仪表板，在资源包列表中可以按需启用内置高清包。

## 3.0.2 使用指南

- [厦门 BRT 站台、机柜、线路图与转角](docs/guide/brt.md)
- [地铁站台门、逃生门和紧急停车](docs/guide/station.md)
- [楼梯扶手与半砖扶梯](docs/guide/stairs.md)
- [票卡、常开闸机与单车租借](docs/guide/fares.md)
- [PIDS、PSD-LCD 与广告](docs/guide/pids.md)

![厦门 BRT 洞洞板扶手转角、金属格栅转角及自助票务处理机](docs/img/lted-302-brt.png)

## 协议

MITNC-1.0（MIT + NO CLAUDE）。屏蔽门部分移植自 MTR，MTR 部分仍按 MIT 授权。详见 [LICENSE](LICENSE) 和 [NOTICE.md](NOTICE.md)。

## 常用指令

主指令 `/mtr_lte`（旧别名 `/externallights`），无参数打开 LTED 仪表板。

```text
/mtr_lte dep                    倒数器读数方向翻到下一档
/mtr_lte dep status|next|normal|mirror|flip|rotate
/mtr_lte dep debug [on|off|status]   倒数器取证日志
```

其余配置都在**刷子右键**方块（单块 NBT）与 LTED 仪表板（PIDS / 时钟 / 装饰配色）里。

---

## 构建

Fabric 工程使用 JDK 21 和 Gradle 8.14。先准备 `v1.20.1/build.gradle` 中列出的编译依赖，再从仓库根目录运行 `gradle -p v1.20.1 build`。成品位于 `v1.20.1/build/libs/`。Forge 的工具链和构建步骤见 [Forge 说明](forge/README.md)。

## 目录结构

```
common/    与版本无关的两端共享代码（LteLog / HostProbe）
v1.20.1/   1.20.1 工程：方块 / 渲染 / 界面 / 资源
libs/      MTR / ANTE / Mod Menu 的编译期 jar（不进分发物）
docs/      设计与排障文档
tools/     构建、发布、校验脚本
```

---

## 已知限制

- 活塞 / 爆炸 / `/setblock` 移除绑定方块不会触发自动解绑（只会空屏，不会崩）
- 紧急停车需要兼容的 YMTR 调度接口，缺少接口时仅提供提示和报警。
