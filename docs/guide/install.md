# 安装 LTED 3.0.3

[GitHub 3.0.3](https://github.com/longqiuting/LTYs-Transit-Expansion-Decoration/releases/tag/v3.0.3) · [CurseForge](https://www.curseforge.com/minecraft/mc-mods/ltys-transit-expansion-decoration/files)

## 选择文件

| Minecraft 1.20.1 | 应安装的文件 | 依赖 |
| --- | --- | --- |
| Fabric | `MTR-LTED-1.20.1-fabric-3.0.3.jar` | Fabric API、Fabric 版 MTR 3.x 和对应依赖 |
| Forge 47 | `MTR-LTED-1.20.1-forge-3.0.3.jar` | Forge 版 MTR 3.x 和对应依赖 |

1. 备份存档，退出游戏。联机时也请先停止服务器。
2. 在当前实例的 `mods` 文件夹中移出旧 LTED，按上表放入一个对应加载器的文件。客户端和服务器都安装相同版本。
3. 启动游戏，进入世界后按 **K** 打开 LTED 仪表板。按键冲突时，在按键绑定中搜索 LTED。

本版按 MTR 3.6.7.4 构建。紧急停车依赖兼容的 YMTR 调度接口，缺少接口时仅提示和报警。需要城市票卡和充值时请安装兼容方速票务 V2 的版本，详见[票务指南](/guide/fares)。

## 高清资源包

默认使用精简材质。想使用原始分辨率时，在客户端「选项 → 资源包」启用 LTED 内置高清包。若启用后加载失败，先关闭高清包再试。个别设备仍显示旧贴图时，检查排在上方的资源包是否提供了同路径文件。

## 从旧版升级

- 旧 BRT 全高固定玻璃可能需要用刷子重新连接，参见[三块玻璃的连接示例](/guide/brt)。
- 使用过 3.0.2 测试版时，检查上半砖扶梯与平台的高度。
- 旧余额查询机沿用原方块 ID，现在显示为厦门自助票务处理机。
