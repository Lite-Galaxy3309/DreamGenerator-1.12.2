# DreamGenerator(1.12.2)· 173generator

> Maven 模块名:`DreamGenerator-1.12.2`(`artifactId` 是 `b173gen`,版本 `2.4-MC1.12`),
> 产物 `DreamGenerator-1.12.2.jar`。
> **注意:`plugin.yml` 里的插件名是 `173generator`**,不是 OldGenerator ——
> `bukkit.yml`、SkyLands、`softdepend` 都要按 `173generator` 写。

这是 Barteks2x 的 **173generator**(b173gen)在本工作区的定制/打包版,
依赖 Bukkit 1.12.2 API,使用 `load: startup` 提前注册生成器。

---

## 和 1.20.1 版不是同一个插件

| | 1.12.2(本模块) | 1.20.1 |
|---|---|---|
| 代码来源 | Barteks2x 的 **b173gen** | Spottedleaf 的 **OldGenerator** |
| 插件名(`plugin.yml`) | **`173generator`** | `OldGenerator` |
| API | `bukkit:1.12.2` | `paper-api:1.20.1` |
| 生成器 id | `b173` / `sky`·`skylands`·`sb173` / `alpha` / `alpha_winter` / `infdev` / `hell`·`nether` | `b173` / `sb173` / `alpha` / `alpha_winter` / `infdev` |
| 指令 | `/173generator regenbiomes` | 无 |
| 配置文件 | `plugins/173generator/config.yml` | 无(或极简) |
| 月球 | 从来没有 | 已移除(改由 MoonDream 负责) |

两个模块的 jar **不能混装**:1.12.2 只能装这个,1.20.1 只能装 `DreamGenerator-1.20.1.jar`。

---

## 生成器 id

| id | 生成什么 |
|---|---|
| `b173` | Beta 1.7.3 主世界(默认) |
| `sky` / `skylands` / `sb173` | Beta 1.7.3 天域(浮空岛) |
| `alpha` | Alpha 1.2.3_02 主世界 —— 和 `b173` 是**同一套地形代码**,只差日志 |
| `alpha_winter` | Alpha 1.1.x 雪世界(b173 地形 + 强制雪原/雪林 + 雪层铺满) |
| `infdev` | InfDev 20100227 高度图地形(海洋多、砖块金字塔、没有基岩) |
| `hell` / `nether` | Alpha 1.2.3_02 下界(`hell` 是 `nether` 的本名,互为别名) |

`environment: NETHER` 的世界会自动用下界生成器,此时 `generator-id` 会被环境覆盖。

---

## 怎么用

### bukkit.yml(没有世界管理插件时)

```yaml
worlds:
  beta:
    generator: 173generator            # 等价于 173generator:b173
  skylands:
    generator: 173generator:sky
  winter:
    generator: 173generator:alpha_winter
  infdev:
    generator: 173generator:infdev
  alphanether:
    generator: 173generator:hell
    environment: NETHER
```

### 有世界管理插件时

按那个插件的方式填:生成器名 `173generator`,id 见上表。
本工作区的 **SkyLands-1.12.2** 就是这么用的:

```yaml
worlds:
  skylands:
    generator-id: sb173
```

---

## 指令

| 指令 | 权限 | 说明 |
|---|---|---|
| `/173generator regenbiomes [world=世界名] [maxTickMillis=毫秒]` | `b173gen.regenbiomes` | 重算该世界的群系数据;每 tick 最多花多少毫秒 |

控制台执行时必须写 `world=`;默认 `maxTickMillis` 是 10。

---

## 配置(`plugins/173generator/config.yml`)

```yaml
global:
  blockPopulator:
    # true = 所有矿/树/南瓜等装饰改用另一套种子(位置会变)
    modifyPopulatorSeed: false
    populatorSeedModConstant: 0
  experimental:
    # true = 用"温度/湿度最近"的新群系替换 Beta 群系
    biomesExperimental: false
    biomes:
      OCEAN: [5, 5]
      PLAINS: [8, 4]
      # ... BUKKIT_BIOME_ENUM_NAME: [温度×10, 湿度×10]
```

- `modifyPopulatorSeed: true` 后,矿石/树木等的分布会和标准 Beta 1.7.3 不同(但地形不变)
- `biomesExperimental: true` 时,`biomes` 里每个 Beta 群系按"温度/湿度平方距离"映射到最接近的现代群系

---

## 已知差异(相对 Beta 1.7.3)

- 沙砾/沙子的**方块物理不模拟**:地牢里的沙不会一进来就塌
- 下界的火、萤石、岩浆(岩浆海除外)位置不复现 —— 老 populator 不设区块种子,
  位置完全依赖区块生成顺序
- 大多数区块地形与 Beta 1.7.3 一致,但装饰物的触发顺序不同可能带来细微差别

---

## 构建

```bash
# 工作区根目录
scripts/build-dreamgenerator-1.12.2.cmd
```

产物:`target/DreamGenerator-1.12.2.jar`

---

## 上游状态与许可

原 README 的说明保留如下:

> **No longer updated!** This plugin is not maintained anymore. I am no longer working
> on bukkit and spigot plugins. If you need it updated, contact me directly,
> or update it yourself. The current code in this state should continue working even
> with Minecraft 1.13 and up, until spigot breaks backwards compatibility again.

- 上游项目:[Bukkit dev page](http://dev.bukkit.org/server-mods/b173gen/)
- 许可:**GPLv3**(见 `LICENCE.txt`)
- 世界生成代码来自 Mojang 的反编译源码,版权归 Mojang AB
