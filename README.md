# True Impact

**Physics-based structural damage for [Sable](https://github.com/ryanhcode/sable) — damage thresholds derived from real block data, mutual structure-vs-structure damage, and energy-driven terrain penetration.**

NeoForge 1.21.1 · Java 21 · Mod ID: `true_impact` · Current: `0.5.27-delta`

💬 **QQ 交流群 / QQ Group:`775113798`** | **Discord:`https://discord.com/invite/QrRpR8XMHs`** — bugs, feedback, discussion welcome / 欢迎反馈问题、交流想法

<img width="2672" height="1024" alt="TICOVER" src="https://github.com/user-attachments/assets/99aa9a21-0592-42d1-9043-d6e72821609a" />

---

<details open>
<summary><b>English</b> (click to collapse)</summary>

## Features

### Overview

True Impact adds physics-based structural damage to Sable-simulated bodies and the surrounding
world. Break and crack thresholds are derived directly from each block's vanilla hardness and
blast resistance — the same numbers Minecraft itself already uses for mining and explosions —
so the damage model stays consistent with vanilla balance instead of introducing a separate set
of numbers to tune.

### World and structure damage

Every real physics contact — whether a falling structure hitting the ground or a swung object
grazing a wall — accumulates damage on the specific blocks it touches, weighted by how much
force that contact actually carried. A block's effective resistance also depends on what
surrounds it: material embedded deep inside a larger structure is measurably harder to break
than the same material sitting exposed on the surface. Light, repeated contact below a
configurable fatigue threshold causes no damage at all, and accumulated damage decays over time
if a structure isn't hit again — so casual handling doesn't slowly wear a build down to nothing.

### Flat landings, rotating beams and debris

With driving protection enabled, a level slab landing on a floor can press on many blocks at
once. The server checks the loaded, full-cube faces under the slab, including separate supports
such as two rails. It weights the overlap by distance from the projected centre of mass and
uses the material on the opposite face. A hole takes no load. A tilted edge, a single foot or
a glancing strike keeps the measured contact. This is a gameplay approximation for horizontal
terrain, with a scan limit of 2,048 cells per footprint and at most 64 samples per side.
Work outside the damage budget is discarded. Flat compression does not drill a penetration
column. A spinning beam uses its rotational inertia at the contact, and penetration can restore
speed only along the incoming normal.

Chips use the block texture. Debris from a moving structure inherits motion from both
translation and rotation at the break. Static terrain has no inherited velocity. Fast metal
scrapes can spark without causing impact damage. Minecraft's particle setting caps new
True Impact effects per tick and per frame at 48 (All), 16 (Decreased) or 0 (Minimal).
Slow frames and distant hits reduce the allowance. The server sends at most 12 nearby sources
within 48 blocks per player per tick. Particle quality has no effect on damage.

True Impact groups the sounds of its own breaks and replaces their vanilla debris event.
Mods that customize that event may show different effects for these breaks. Normal mining
keeps its own sounds and particles.

### Cover materials and impact shear

True Impact uses the cover material of supported Create, Copycats+ and FramedBlocks
blocks when calculating impact damage. Empty or ambiguous covers use the host block.
Changing the cover clears its previous damage on the next hit.

Experimental impact shear lets a sideways terrain impact break a thin joint away from
the contact point. It is **off by default**. To enable it, set `enableImpactShear = true`
under `[advanced.damageMultipliers]` in `true_impact-server.toml`. Keep structure damage
and block breaking enabled. This can split player builds. The current model evaluates
axis-aligned sections of up to four blocks and leaves separation to Sable.

### Structural mechanics

When a block is destroyed, the resulting stress can propagate through the structure and split it
into independent pieces along the break. Impacts carrying enough energy don't stop at the first
layer of material: the remaining kinetic energy is re-injected as velocity, letting a sufficiently
heavy or fast object continue through several layers of terrain in a single pass, governed by a
speed threshold rather than raw energy so that objects merely settling under gravity are never
mistaken for active impacts. Two physics structures colliding damage each other simultaneously,
with the outcome determined by their relative velocity and each side's material hardness — a
softer object cannot damage a harder one regardless of how it's swung.

### Terrain support and self-weight

Static damage is **off by default**, including in Realistic and Destruction modes.
An operator can use `/trueimpact stress` to inspect the nearest loaded structure in the current
dimension or `/trueimpact stress <id>` to select a Sable runtime ID. The command works with
automatic scans off and never advances damage. A reading of 1.0 means the most heavily loaded
section is at capacity. The coordinates refer to the structure's local grid.

To monitor without breaking blocks, edit the existing section in `config/true_impact-server.toml`.

```toml
[advanced.stress]
enableStressSystem = true
enableStaticSelfStress = true
stressPlayerBuiltStructures = false
stressSupportGraceMinutes = 1.0
stressCheckIntervalTicks = 20
stressMaxBlocksPerTick = 8192
stressBrittleMaterialScale = 1.0
logStaticStress = false
```

Set **`stressPlayerBuiltStructures = true`** to allow static damage after the initial grace period.
This includes structures of unknown origin. Structure damage and block breaking must also be
enabled. Practice mode protects builds. The master `enableStressSystem` switch also controls
impact shear and secondary fracture. `/trueimpact perf` includes scan counts and cell usage.

The server routes each block's weight through face neighbours to terrain contacts. It tests
compression, tension, shear and bending at cross sections. A sustained overload at the same
location builds a crack after three observations. Repairing the support before failure releases
the static contribution while retaining impact damage. Sable handles separation after a break.

This approximation uses 9.81 m/s² and loaded terrain support. It skips moving, held and freely
falling structures, tilt over 5°, incomplete geometry, and boxes above 4096 cells or 256 cells
on one axis. The tick budget is shared by all dimensions. Loads through ropes, joints or other
moving bodies, cargo mass and torsion are outside this version's model.

### Saved impact damage and multiplayer cracks

Terrain blocks and Sable structures now keep accumulated impact damage across restarts.
Damage is indexed by dimension and 16×16×16 section. On a moving structure the key also
includes its persistent UUID and the block's local coordinates. Splitting a structure
moves each affected record to its new block. Changing the block type clears old damage.
Loading checks both the original block and its cover material.

The default half-life is **60 game ticks**. A server that is shut down contributes no
extra ticks. Set `physicsStructureDamageHalfLife` to `0` to disable decay. The server
recomputes temporary support stress. Create contraption anchor counters, collision
impulses and physics queues stay in memory.

- Keep the world's `data/true_impact/` directory with the rest of a world backup.
  The server queues dirty sections every 600 ticks, on world saves and on unload.
  A worker writes checksummed binary batches with a previous generation for recovery.
  Shutdown drains pending writes. A crash can lose changes since the last committed batch.
- A malformed file is isolated with a `.bad-…` suffix. The server tries the section's
  previous snapshot and logs the affected path. A deleted record is removed from both
  generations when its section becomes empty.
- Nearby players receive vanilla crack stages for tracked blocks within 32 blocks.
  Joining, returning to range or switching dimensions rebuilds the visible marks.
  The server sends stage changes, removals and periodic refreshes before vanilla expiry.
- `/trueimpact perf` also reports loaded and total sections, resident impacts, dirty
  sections, current and peak write queue sizes, crack packets and I/O failures.
  Queue peaks, packets and failures cover the server session.

### Create integration

Anchor blocks that hold a Create contraption together — mechanical bearings, pistons, pulleys,
and similar components — accumulate damage the same way world blocks do, and the contraption
comes apart once that damage exceeds the anchor's structural threshold. Trains derail and
occupied minecart contraptions are destroyed outright on sufficiently high-speed collisions.

## Requirements

| Dependency | Version | Required |
|---|---|---|
| Minecraft | 1.21.1 | Yes |
| NeoForge | 21.1.228+ | Yes |
| Sable | 2.0.7 (tested) | Yes (mod loads without it, but does nothing) |
| Create | 6.0.10+ | Optional (enables contraption anchor damage) |

## Commands

```
/trueimpact status
```
Prints mod version, Minecraft/NeoForge version, Sable detection status, and runtime environment.

```
/trueimpact damage inspect last
/trueimpact damage inspect here
/trueimpact damage clear
/trueimpact damage breaking on|off
```
Inspect the last hit or the player's current position. The clear command removes saved
terrain damage across dimensions. The breaking toggle leaves accumulation and crack
overlays enabled.

```
/trueimpact debug status
/trueimpact debug contacts on|off
/trueimpact debug callbacks on|off
/trueimpact debug bodies on|off
/trueimpact debug all off
```
Diagnostic logging toggles — see the debug section of the config for the full per-path logging
matrix. All are opt-in and independent of whether damage effects apply.

### Driving protection and server modes

Driving protection is on by default. Sliding along a surface, slow landings and braking in open
air should leave the vehicle and the ground intact. The closing speed at the contact includes
rotation. A fast single block can also be detected when it abruptly stops inside a collision
shape and the physics engine omits its first contact.

With driving protection on, ordinary hull blocks can skip a duplicate notification when
the ground callback already identifies both blocks. This reduces server work while a large
hull stays in contact with the floor. Blocks with their own collision handlers keep them.
Turn on callback tracing before loading the structure if you need both sides in the log.
With protection off, the legacy detector now keeps adjacent ground hits separate even at
large coordinates. Existing worlds and server configs need no changes.

When several hulls hit at once, the server reuses scratch space for terrain contacts and
support scans. Each hull still gets its own pressure distribution. The client shares
gravity and sprite colour samples within a single particle packet. Your particle settings,
fragment inertia and Sable solver settings stay the same.

Operators (permission level 2) can run `/trueimpact mode` to inspect the mode and
`/trueimpact mode <name>` to change it for everyone until config reload or server restart.
Use `/trueimpact mode reset` to restore the configured mode. A mode change discards pending
impacts and preserves existing damage. For permanent changes, edit `[general]` in the server
config. Set `gameplayMode` to an uppercase name, `enableDrivingProtection` to toggle the
contact filter, and `drivingMinNormalSpeed` to adjust the threshold (default 2.0 m/s).

| Name | Effects on True Impact |
| --- | --- |
| `custom` | Default. Use the individual settings. |
| `practice` | Impact particles only. No new damage or compaction. |
| `survival` | 0.6× damage, no impact shear. With driving protection on, minimum speed is at least 3.5 m/s. |
| `combat` | Damage Sable structures while protecting terrain, tracks and Create machines. |
| `realistic` | Enable experimental impact shear at normal strength. |
| `destruction` | Enable experimental impact shear with 2.5× damage. |

The scale also applies to Create anchors. Existing material multipliers and master switches
still apply. Modes only govern effects from True Impact. For the old detection path, use
`custom` and disable driving protection.

`/trueimpact perf` reports up to 200 server ticks, including median, P95, P99, ticks over
50 ms, raw queue counts and shear scans. Tick timing spans TI's Pre and Post listeners.
The damage timer covers TI's Post processing only. It excludes the physics simulation.

## Configuration

Server config lives at `config/true_impact-server.toml` (global, not per-world — NeoForge 21.x
moved it out of the world folder). Edit in-game via NeoForge's built-in config screen. Covers:
master toggles + drop mode, per-material strength multipliers, penetration dynamics tuning,
structure-vs-structure toggle, damage presets (mild → dramatic), global damage multipliers,
Create integration toggles, crack overlay update rate, and tool-tier drop thresholds.

## Building

```powershell
.\gradlew.bat build            # compile + test + jar + sources jar
.\gradlew.bat test              # unit tests + ArchUnit
.\gradlew.bat deploy            # build + deploy to mods dirs + desktop
.\gradlew.bat copySableToRunMods runServer   # dev server with RCON
.\gradlew.bat runGameTestServer              # automated @GameTest suite
```

JAR produced at `build/libs/true_impact-<version>.jar`.

## Version scheme

`MAJOR.MINOR.PATCH-PHASE` — `0.x.x` is this rewrite line; `1.x.x` is the legacy line (archived,
read-only reference on the `gamma-legacy` branch). The version is defined once in
`gradle.properties` (`mod_version`); `TrueImpactVersion.java` is auto-generated from it.

## Architecture

See `CLAUDE.md` for the full damage-pipeline breakdown, Sable integration gotchas, and the
ArchUnit-enforced package boundaries. See `docs/architecture.md`, `docs/coordinate-systems.md`,
and `docs/physics-invariants.md` for the underlying design docs.

## Disclaimer

Except for art assets, part of this project's code is AI-assisted. All changes are manually
reviewed and released only after multiple rounds of testing.

## License

[LGPL-3.0-only](https://www.gnu.org/licenses/lgpl-3.0.html)

</details>

<details>
<summary><b>中文</b>(点击展开)</summary>

## 功能

### 总览

True Impact 给 Sable 模拟的物理结构和周围世界加入了基于物理的结构性伤害。破坏与裂纹阈值
直接从每个方块的原版硬度和爆炸抗性推导而来,跟 Minecraft 本身用于挖掘和爆炸判定的是同一套
数字,伤害模型因此与原版平衡保持一致,而不是另起一套脱节的数值需要单独调校。

### 世界方块与结构伤害

每一次真实的物理接触——不管是坠落的结构砸在地上,还是挥动的物体擦过一堵墙——都会按接触
实际承载的力度,在它触碰到的具体方块上累积伤害。方块的实际抗性还取决于周围有什么在支撑它:
埋在大型结构内部的材料,明显比裸露在表面的同种材料更难打碎。低于可配置疲劳阈值的轻微反复
接触完全不造成伤害,累积的伤害如果不再被命中还会随时间衰减——所以日常操作不会把一个建筑
慢慢磨没。

### 平面冲击、旋转和碎屑惯性

开启默认的驾驶保护后，重板水平落地时，服务端会核对板底和地面的完整碰撞面。各格按重叠面积和到质心投影的距离分摊冲击，再按相对面的材料结算。双轨之间的空隙不承重。斜着落地、单点支撑和擦碰沿用实际触点。旋转长梁撞击会计入转动惯量，穿透后只沿入射法线恢复速度。

这套近似适用于水平地形。单个底面最多扫描 2048 格，每侧最多选取 64 格。超出预算的能量不会转给剩余方块。大平面受压时不会沿某个角点向下钻孔。

碎屑采用方块纹理，继承移动结构断裂处的平移和旋转速度。静止地面不会继承撞击物的速度。金属高速擦地可以迸出火花。原版粒子选项“全部、少量、最少”对应每刻和每帧最多新增 48、16、0 个 TI 粒子。远处和卡顿时会进一步减量。服务端每刻向每位玩家发送 48 格内最多 12 个来源，画质设置不影响伤害。

TI 会合并自己造成的破坏声，并替换这类破坏的原版碎屑事件。依赖该事件的其他模组可能显示不同的特效。普通挖掘保留原来的声音和粒子。

### 覆面材料与撞击剪切

True Impact 会按 Create、Copycats+ 和 FramedBlocks 支持的覆面材料计算撞击伤害。
空白或多种材料冲突时采用本体属性。更换覆面后，下次受击会清除旧材料留下的损伤。

实验性撞击剪切允许横向撞击地形的结构在远离撞击点的薄弱接头处断开，**默认关闭**。
要开启此功能，请在 `true_impact-server.toml` 的 `[advanced.damageMultipliers]` 下设置
`enableImpactShear = true`，并开启物理结构伤害和方块破坏。该选项也会影响玩家建造的结构。
当前算法沿刚体局部轴评估最多含四个方块的截面，断开后由 Sable 分离刚体。

### 结构力学

方块被摧毁时,产生的应力可能沿结构传播,并沿断裂处把结构拆成独立的几块。能量足够的撞击不会
停在第一层材料——剩余动能会重新注入为速度,让足够重或足够快的物体一次贯穿好几层地形,这个
判定用的是速度阈值而不是绝对能量,确保单纯在重力下沉降的物体不会被误判为主动撞击。两个物理
结构相撞时双方会同时受伤,结果由相对速度和各自接触面的材质硬度决定——较软的一方无论怎么撞
都伤不了更硬的一方。

### 地形支撑、自重与结构应力

**默认关闭静载破坏**，真实和毁灭模式也不会自动开启。权限等级 2 及以上可用
`/trueimpact stress` 只读检查当前维度质心最近的已加载刚体，或用
`/trueimpact stress <运行时ID>` 指定刚体。关闭自动扫描也能检查，手动检查不会加快损伤。
结果中的坐标是刚体局部坐标，倍率为 1 表示最危险的截面刚好达到承载上限。

只监测时，在 `config/true_impact-server.toml` 已有的配置段中修改这些值。

```toml
[advanced.stress]
enableStressSystem = true
enableStaticSelfStress = true
stressPlayerBuiltStructures = false
stressSupportGraceMinutes = 1.0
stressCheckIntervalTicks = 20
stressMaxBlocksPerTick = 8192
stressBrittleMaterialScale = 1.0
logStaticStress = false
```

要让结构因自重断裂，再将 **`stressPlayerBuiltStructures` 改为 `true`**，并保持物理结构伤害与方块破坏开启。
来源不明的刚体也受该选项控制。初次观察后默认保护 1 分钟，练飞模式不会触发静载破坏。
`enableStressSystem` 总开关同时控制撞击剪切与二次断裂。`/trueimpact perf` 可查看扫描次数和格数。

服务端按方块质量、材料和实际接地面积计算载荷，沿共面的相邻方块传到支点，并检查受压、受拉、剪切和弯曲。
同一截面连续三次超载后开始积累裂纹。断裂前补回支撑可消除这部分静载损伤，保留已有撞击损伤。
接头断开后由 Sable 拆分刚体。

当前以 9.81 米/秒² 近似重力，只计算已加载的静态地形支撑。运动中、被魔杖拖动、无地形接触、倾斜超过 5°、
碰撞数据不完整、包围盒超过 4096 格或任意轴超过 256 格的刚体会跳过。所有维度共用每刻扫描预算。
跨刚体、绳索或机械关节传力、容器货物质量与扭转暂未计算。

### 损伤存档与多人裂纹同步

地形方块和 Sable 刚体的撞击损伤会随世界保存。每个维度按 16×16×16 区段记录受损方块。
刚体额外使用持久 UUID 和局部坐标定位，分裂时损伤跟随对应的方块迁移。更换方块会清掉旧伤，
恢复时还会核对方块本体和覆面材料。

默认半衰期为 **60 个游戏刻**，关服期间不衰减。将 `physicsStructureDamageHalfLife`
设为 `0` 可关闭衰减。临时自重应力会按当前支撑重新计算。Create 机械锚点的独立计数、
碰撞冲量和物理队列只保留在内存中。

- 备份世界时请一并保留 `data/true_impact/`。服务端每 600 刻、世界保存和区块或刚体卸载时
  提交有变化的区段，后台分批写入带校验值的二进制快照，并保留上一代。关服时等待队列排空。
  意外中断可能丢失上一次成功提交之后的变更。
- 遇到损坏的文件会记录路径、隔离为 `.bad-…` 并尝试恢复该区段的上一代快照。
  区段内的损伤全部清除后，两代数据都会删除。
- 玩家进入跟踪范围、重连或切换维度时，会收到 32 格内应显示的原版裂纹。之后仅在阶段变化、
  裂纹消失或原版显示即将过期时更新。
- `/trueimpact perf` 增加已加载区段和总区段、内存中的撞击记录、待保存区段、当前和峰值写入
  队列、裂纹包及读写失败数。峰值和累计数从本次开服开始统计。

### Create 联动

把 Create 契约装置固定在一起的锚点方块——机械轴承、活塞、滑轮及同类部件——会像世界方块
一样累积伤害,伤害超过锚点的结构阈值后契约就会散架。足够高速的撞击会让火车直接脱轨、载人的
矿车契约被当场摧毁。

## 依赖

| 依赖 | 版本 | 是否必须 |
|---|---|---|
| Minecraft | 1.21.1 | 是 |
| NeoForge | 21.1.228+ | 是 |
| Sable | 2.0.7（实测） | 是(没装也能进游戏,但不会有任何效果) |
| Create | 6.0.10+ | 可选(启用契约装置锚点伤害) |

## 命令

```
/trueimpact status
```
打印模组版本、Minecraft/NeoForge 版本、Sable 检测状态与运行环境。

```
/trueimpact damage inspect last
/trueimpact damage inspect here
/trueimpact damage clear
/trueimpact damage breaking on|off
```
查看上次命中位置或玩家当前位置的累积伤害。`clear` 会清除所有维度的地形损伤存档。
关闭方块破坏后，伤害仍会累积并显示裂纹。

```
/trueimpact debug status
/trueimpact debug contacts on|off
/trueimpact debug callbacks on|off
/trueimpact debug bodies on|off
/trueimpact debug all off
```
诊断日志开关——配置文件"调试"分区里有完整的按路径分类日志矩阵。全部默认关闭,且与伤害效果
本身是否生效相互独立。

### 驾驶保护和玩法模式

驾驶保护默认开启。服务器根据接触点垂直于碰撞面的相对接近速度判断撞击，计入旋转产生的速度。
贴地滑行、轻落地和空中刹车不会单凭速度变化造成伤害。物理引擎漏报单方块首次接触时，
还会核实它是否急停并与实际碰撞形状相交。

开启驾驶保护后，地面回调已经能识别接触双方，普通船体方块可以省去重复通知。
这样能减轻大面积船底持续接地时的服务端负担。方块自带的碰撞处理仍然生效。
需要记录双方的回调时，请在加载结构前开启回调日志。关闭驾驶保护时，
旧版检测也能区分远坐标处相邻的地面触点。现有存档和服务端配置无需调整。

多艘船同时落地时，服务端会复用记录地面接触和扫描支撑面所需的临时空间，各船仍独立计算压力分布。
客户端在同一个粒子包内复用重力和相同贴图的取色结果。粒子档位、碎屑惯性和 Sable 求解设置保持不变。

权限等级 2 及以上可用 `/trueimpact mode` 查看状态，用 `/trueimpact mode <名称>` 临时切换全服模式。
`/trueimpact mode reset`、配置重载或重启服务器会恢复配置值。切换时丢弃未结算的碰撞，保留已有损伤。
长期使用请在服务端配置 `[general]` 中填写大写的 `gameplayMode`。驾驶保护由 `enableDrivingProtection`
控制，门槛 `drivingMinNormalSpeed` 默认为 2.0 米/秒。

| 名称 | True Impact 的效果 |
| --- | --- |
| `custom` 自定义 | 默认，使用各项独立设置。 |
| `practice` 练飞 | 只显示碰撞粒子，不新增损伤，不压实地表。 |
| `survival` 生存 | 伤害乘 0.6，关闭撞击剪切。驾驶保护开启时门槛至少为 3.5 米/秒。 |
| `combat` 战斗 | Sable 结构可受损，保护地形、轨道和 Create 机械。 |
| `realistic` 真实 | 正常倍率，启用实验性撞击剪切。 |
| `destruction` 毁灭 | 伤害乘 2.5，启用实验性撞击剪切。 |

模式倍率也应用于 Create 锚点。原有材料倍率和破坏总开关继续生效。模式仅控制 True Impact 的效果。
选择自定义并关闭驾驶保护可恢复旧版碰撞检测。

`/trueimpact perf` 汇总最近最多 200 个服务端游戏刻，显示中位数、P95、P99、超过 50 毫秒的刻数、
各队列出队量和剪切扫描量。整刻计时从 TI 的 Pre 监听开始，到 Post 处理结束。伤害计时只覆盖
TI 的 Post 处理，不含物理引擎求解。

## 配置

服务端配置在 `config/true_impact-server.toml`(全局配置,不是按存档存放——NeoForge 21.x 把它
移出了存档目录)。游戏内可以通过 NeoForge 自带的配置界面编辑。涵盖:总开关与掉落模式、按材质
分类的强度倍率、贯穿动力学参数、结构互伤开关、伤害预设(温和到夸张)、全局伤害倍率、Create
兼容开关、裂纹更新频率、工具等级掉落阈值。

## 构建

```powershell
.\gradlew.bat build            # 编译 + 测试 + 打包 + 生成 sources jar
.\gradlew.bat test              # 单元测试 + ArchUnit 架构检查
.\gradlew.bat deploy            # 构建并部署到 mods 目录和桌面
.\gradlew.bat copySableToRunMods runServer   # 带 RCON 的开发服务器
.\gradlew.bat runGameTestServer              # 自动化 @GameTest 套件
```

JAR 产出在 `build/libs/true_impact-<version>.jar`。

## 版本号规则

`MAJOR.MINOR.PATCH-PHASE`——`0.x.x` 是本重写线,`1.x.x` 是 legacy 旧线(已归档,只读参考,在
`gamma-legacy` 分支)。版本号只在 `gradle.properties` 的 `mod_version` 里定义一处,
`TrueImpactVersion.java` 是从它自动生成的。

## 架构

完整的伤害管线拆解、Sable 集成的各种坑、ArchUnit 强制的包依赖边界都写在 `CLAUDE.md` 里。
底层设计文档见 `docs/architecture.md`、`docs/coordinate-systems.md`、
`docs/physics-invariants.md`。

## 免责声明

本项目除艺术资源外,项目代码其中部分由 AI 辅助生成,所有改动均由人工审核并经过多轮测试后
发布。

## 许可协议

[LGPL-3.0-only](https://www.gnu.org/licenses/lgpl-3.0.html)

</details>
