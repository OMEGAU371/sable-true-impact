# True Impact

**Structural damage for [Sable](https://github.com/ryanhcode/sable) · 为 Sable 物理结构与地形加入碰撞破坏**

[![Download 0.7.4-delta](https://img.shields.io/badge/Download-0.7.4--delta-26834a)](https://github.com/OMEGAU371/sable-true-impact/releases/latest)
[![Discord](https://img.shields.io/badge/Discord-Join-5865F2)](https://discord.com/invite/QrRpR8XMHs)
**QQ 交流群 / QQ Group** · `775113798` · [Changelog / 更新日志](CHANGELOG.md)

Minecraft 1.21.1 · NeoForge 21.1.228+ · Java 21 · Sable 2.0.7 (tested / 实测) · Mod ID `true_impact`

<img width="2672" height="1024" alt="True Impact" src="https://github.com/user-attachments/assets/99aa9a21-0592-42d1-9043-d6e72821609a" />

## Structural glue · 结构胶

**Right-click one corner, aim at the opposite corner and right-click again to apply.**
Both blocks must be inside the box, touch across a face and belong to the same Sable body or terrain.
Tap Use in the air to cancel. Holding a tube shows up to 192 coated seams within 12 blocks.

**右键选定起点，瞄准对角后再次右键确认。** 只计算两端都在选区内、实际接触且同属地形或同一刚体的接缝。
对空短按右键取消选区。持胶时可看到 12 格内最多 192 条胶缝。

| Tube · 胶管 | Max per axis · 每轴上限 | Use · 用法 |
| --- | --- | --- |
| Structural Glue · 结构胶 | 9 blocks · 9 格 | 64 uses · 可用 64 次 |
| Toughened Structural Glue · 增韧结构胶 | 16 blocks · 16 格 | 128 uses, stronger impact bonds · 可用 128 次，抗冲击更强 |
| Creative Structural Glue · 创造结构胶 | No side limit · 不限边长 | Overwrite protection in Creative · 创造模式直接覆盖保护规则 |
| Empty tube · 空胶管 | No side limit · 不限边长 | Clear seams in Creative · 创造模式清除胶缝 |

Structural Glue and Toughened Structural Glue fill empty seams by default. Sneak while confirming to replace coatings, or right-click a coated edge to swap one seam.
**One successful edit costs 1 durability in Survival**, even if it changes a whole wall. Unchanged selections and Creative edits are free.
The last use returns an empty tube. Survival players cannot change creative protection.

结构胶和增韧结构胶默认只补空缝，潜行确认可批量换胶，对准已涂胶的边缘右键可单独换胶。
**生存模式每次成功涂胶只扣 1 点耐久**，一次涂整面墙也一样。没有改动或处于创造模式时免费，用尽返还空管。
生存玩家不能改动创造结构胶的保护设置。

For boxes over 4,096 cells the server previews and applies changes in batches. Keep holding the same tube.
Reach, loaded chunks and build permissions still apply. If work stops, completed batches remain in place.

超过 4,096 格的选区会分批预览和施工，请一直手持同一支胶管。仍需满足交互距离、区块加载和建造权限要求。
中途停止时，已完成的批次会保留。

### Creative protection · 创造结构胶保护

- **Hold Use in the air for 6 ticks** to open the energy slider. Release to save or press Esc to cancel.
  The leftmost stop is ∞. Finite thresholds decrease to the right. The server sets the range under
  `[creativeGlue]` in `true_impact-server.toml` with `minJoules` and `maxJoules`, defaulting to 100–100,000,000 J.
- **Shift + right-click** to choose protection types. Direct impact, shear and shock waves share the threshold.
  Self-weight overload and loose block detachment have separate switches. At or below the threshold the selected
  impact is blocked. Above it, TI evaluates the full hit normally.
- Each tube remembers its settings. **Reapply glue to update existing seams.** Both endpoints are protected.
  Where seams meet, the highest threshold for each type wins. New tubes and older creative seams default to all five types at ∞.
  Protection covers TI damage only. Mining and vanilla explosions can still break blocks.

- **对空长按右键 6 刻**打开能量滑块，松开保存，按 Esc 取消。最左端为 ∞，向右阈值逐渐降低。
  服务端可在 `true_impact-server.toml` 的 `[creativeGlue]` 下设置 `minJoules` 和 `maxJoules`，默认范围为 100～100,000,000 J。
- **Shift + 右键**选择保护类型。直接撞击、冲击剪切和冲击波共用阈值，自重超载和松动脱块各有独立开关。
  所选冲击的局部入射能量小于或等于阈值时免伤，超过后按整次冲击正常结算。
- 每支胶管独立保存设置，**已有接缝需要重涂才会更新**。保护覆盖接缝两端，同一方块有多条胶缝时，各类阈值分别取最高值。
  新管和旧存档中的创造结构胶默认开启全部五项保护，冲击阈值为 ∞。保护仅限 TI 伤害，普通挖掘和原版爆炸仍可破坏方块。

With Create installed, TI uses the Super Glue outline and first-click particles. The energy slider uses Create's
`ValueSettingsScreen`, and the protection panel pairs a purple schedule background with custom controls.
Without Create, TI provides its own screens and selection frame. Normal use shows no status text or durability counts.
Seams and their settings survive saves and follow both blocks during assembly. Separating the ends or replacing a block removes the seam.

安装机械动力后，TI 调用强力胶的选框和首点粒子。能量滑块使用机械动力的 `ValueSettingsScreen`，保护面板使用调成紫色的时刻表底图和自绘控件。
未安装时仍可使用独立的设置界面和平滑选框。正常操作不显示状态文字或耐久消耗。
胶缝与规则会随存档保留，组装时跟随两端方块，拆开两端或替换方块会移除旧缝。

Both survival glues raise local tension, shear and bending capacity by up to 50% under self-weight.
Toughened Structural Glue can double impact bond strength. Weak materials limit the gain. Compression,
direct material strength and existing cracks are unchanged. TI glue does not assemble builds.
Use `/trueimpact stress joints` to check where the next weak point lies. Static damage defaults to off.

两种生存胶都能将局部抗拉、抗剪和抗弯的静载上限提高最多 50%。增韧结构胶在冲击下的接缝强度最高可达两倍。
弱材料会限制增益。涂胶不提高抗压或材料本体强度，不修复已有裂纹，也不会自动组装刚体。
用 `/trueimpact stress joints` 可检查下一处薄弱点。默认关闭静载破坏。

### Structural stress · 结构应力

Open a **Contraption Diagram** mounted on a Sable structure and click the bar chart tab on the left.
This optional page requires Simulated 1.3.3 and matching TI support on both ends. The diamond marks the
critical joint or ground support. Hover or click a visible seam to inspect it. Click the legend to return
to the peak. Drag on the drawing to magnify a section in the original sticky note.

- **100%** means the joint has reached its limit in the displayed mode. Red hatching marks overload.
  The two values in J are equivalent demand and capacity. Coordinates are local to the structure.
  The two T rows show the server tick of each reading for the same joint and mode.
  The diagram colours visible seams. The diamond can also locate a hidden joint. Hover over the
  legend for full material names. A narrow window may clip the far edge of Simulated's zoom note.
- The page estimates self-weight on terrain. Motion, missing support and incomplete data hide the overlay.
  An old value is labelled separately. A predicted first break assumes sustained load and no protection.
  **Opening the page never enables damage.** Other Simulated versions retain their original diagram.

打开挂在 Sable 物理结构上的**结构图解**，点左侧柱状图纸签。客户端和服务端都需要 Simulated 1.3.3
及支持此功能的 TI。菱形标出最危险的接缝或地面支点。悬停查看接缝，单击锁定，点击图例回到峰值。
在图上拖框仍可用原有便笺放大查看。

- **100%** 表示接缝达到当前失效模式的承载上限。红色斜纹表示超载。两个 J 值依次为等效需求和承力。
  坐标相对当前刚体。两行 T 用服务端刻数标出同一接缝、同一模式的前后两次读数。
  只给可见接缝着色，菱形也可定位内部弱点。悬停图例查看完整材料名。窄屏下原版便笺右侧可能超出屏幕。
- 这里只估算地形支撑下的静态自重。运动、无支撑或数据不全时会隐藏覆盖层，旧值单独标明。
  预计首断以持续超载且无保护为前提。**打开页面不会启用静载破坏。** 其他版本的 Simulated 保留原图解。

### Recipes · 配方

Find all four tubes in Tools & Utilities. Creative Structural Glue has no recipe. Create adds the
five recipes below. Without Create the tubes and fluids remain registered for existing saves
and data packs. Transfer resin with pipes and tanks. There are no resin buckets.

四种胶管都在「工具与实用物品」中，创造结构胶没有配方。
下列五个配方需要机械动力，无需航空学。不装机械动力也保留四种物品和两种胶液，整合包可以自配配方。
胶液用管道和储罐转运，暂无桶装物品。

| Process · 工序 | Input · 投入 | Output · 产出 |
| --- | --- | --- |
| Craft in one row · 同行合成 | Paper, iron sheet, paper · 纸、铁板、纸 | 4 × Empty Glue Tube · 空胶管 |
| Heated mixing · 加热搅拌 | 750 mB water, 250 mB honey, 2 slimeballs, bone meal, blue dye · 水 750 mB、蜂蜜 250 mB、黏液球 ×2、骨粉、蓝色染料 | 1,000 mB Structural Resin · 结构胶原液 |
| Heated mixing · 加热搅拌 | 500 mB Structural Resin, copper sheet, 2 string · 原液 500 mB、铜板、线 ×2 | 500 mB Toughened Resin · 增韧结构胶液 |
| Spout · 注液器 | Empty tube + 250 mB Structural Resin · 空胶管 + 原液 250 mB | Structural Glue · 结构胶 |
| Spout · 注液器 | Empty tube + 500 mB Toughened Resin · 空胶管 + 增韧胶液 500 mB | Toughened Structural Glue · 增韧结构胶 |

## In game · 实机展示

![Three moving structures punching through stained glass / 三组物理结构击穿彩色玻璃](docs/gameplay/glass.gif)

**0.6.1-delta · Slow motion / 慢放**

Watch the blocks after they clear the glass. Breaking the wall costs energy. If the opening is wide enough, the remaining energy carries the structure forward.

看重物穿过玻璃后的轨迹。击碎玻璃会消耗能量，缺口足够大时，重物还能靠剩余动能继续前进。

| Concrete powder · 混凝土粉末 | Cake · 蛋糕 |
|:---:|:---:|
| ![Coloured dust plumes / 彩色粉尘翻涌](docs/gameplay/powder.gif) | ![Crumbs, icing and cherries / 蛋糕屑、奶油和樱桃](docs/gameplay/cake.gif) |

**0.6 particle showcase · 粒子实拍**

Each colour of concrete powder kicks up its own dust. Break a cake and watch the crumbs bounce while the icing sticks to surfaces.

不同颜色的混凝土粉末扬起各自的尘云。敲碎蛋糕，能看见碎屑弹起，奶油则会黏在表面上。

### Cherry leaves · 樱花树叶

![Pink petals and small green leaves drifting from a row of cherry leaves / 樱花方块破碎后落下粉色花瓣和少量绿叶](docs/gameplay/blossoms.webp)

**0.6.3-delta** · Each pink petal uses five visible pixels on a 3 × 3 grid. Watch for the smaller green leaves. Each fragment picks a visible pixel from the cherry leaf texture. A resource pack can change both the colours and their proportions.

每片粉色花瓣在 3×3 网格内占五个像素，其间夹着更小的绿叶。每片碎屑都从樱花树叶贴图中抽取一个可见像素。原版贴图大约每九个像素里有一个绿色，换资源包后颜色和比例也会跟着变。

With full blocks, fragments can start anywhere inside the broken cube. Fences and other shaped blocks still use the occupied parts of their models.

完整方块破碎时，碎片从整个方块内部散开。栅栏等异形方块仍按模型实际占据的位置生成碎片。

### A closer look · 粒子特写

| Campfire · 篝火 | Soul campfire · 灵魂篝火 |
|:---:|:---:|
| ![Burning embers / 炭屑和余火](docs/gameplay/ember.webp) | ![Blue soul fire / 青蓝色灵魂余焰](docs/gameplay/soulfury.webp) |
| **Create gears · 机械动力齿轮** | **Amethyst and diamond · 紫水晶与钻石** |
| ![Gear teeth and casing fragments / 齿牙和机壳碎片](docs/gameplay/cogs.webp) | ![Purple and blue shards / 紫色晶片和蓝色宝石碎屑](docs/gameplay/geode.webp) |

Watch the last sparks fade above the campfires, then compare the chunky gear teeth with the thin crystal shards. These four clips come from the 0.6 particle tests.

看两种篝火上方最后几粒火星慢慢变暗，再对比齿轮崩出的厚齿牙和晶体飞出的薄碎片。这四段取自 0.6 粒子实测。

## Quick start · 快速上手

1. Install NeoForge and put the [True Impact JAR](https://github.com/OMEGAU371/sable-true-impact/releases/latest) in `mods/`. Replace older copies. Install Sable for moving structures. For multiplayer, update both the server and clients to the same version.<br>
   安装 NeoForge，将 [True Impact 发布包](https://github.com/OMEGAU371/sable-true-impact/releases/latest)中的 JAR 放进 `mods/`，移除旧版。移动结构需要 Sable。联机时服务端与客户端请更新至同一版本。
2. In a test world, drop a Sable structure onto glass, then try the same drop onto stone. Change the angle to see how the first point of contact affects the break.<br>
   在测试世界里，让同一个 Sable 结构从相同高度分别砸向玻璃和石头。再让它倾斜着地，观察裂口从哪里开始。
3. Tune particles locally in `config/true_impact-client.toml` under `[particles]`. Server damage settings live in `config/true_impact-server.toml`.<br>
   在客户端配置的 `[particles]` 中调节粒子效果。要修改破坏强度，请调整服务端配置。

## Guide · 使用指南

<details>
<summary><b>English · Physics, materials, commands and configuration</b></summary>

## Features

### How an impact travels

A severe collision sends a pulse through face-connected blocks. Walls and columns share the available work. A junction combines arrivals from the same round. Material changes reflect part of the pulse, and a free end can send an echo back through the surviving structure. Fracture and damping consume work along the way. Only the remainder can continue.

The server evaluates up to 48 outward steps and one return sweep within a tick. A smaller local fracture can pass excess work up to five steps. Two colliding bodies share the relative collision budget. Separated parts share a reserve for translation and spin, including the tangential velocity at each part’s centre. These balances cover True Impact’s damage model. They do not measure the full energy of the world or replace Sable’s collision solver.

### Hard landings and loose blocks

A sharp landing can break joints far from the impact. Matching blocks hold together better than mixed joints. An exposed block below its crush threshold can come loose as a physical block. This skips block entities, waterlogged blocks and straight members supported on opposite faces.

When a collision record is available, newly separated bodies retain part of the lost motion at their centres, including spin. The correction is limited to 32% of the missing velocity and shares an energy cap of 8% of the recorded impact work between pieces. These are gameplay settings in the model, not measured material constants.

After TI breaks a block on a body, the server waits eight ticks from the first break for Sable to split it, then checks the remaining plot for face-connected groups. If Sable still has work queued, the server retries four ticks later. A finished scan can remain in the clearing phase, so TI checks the pending work directly. An air gap separates groups even when Sable kept them on the same body. Diagonal contact alone does not count. The check is limited to 32,768 bounding cells, four plots and eight transfers per tick. It requires structure damage, block breaking and the stress system.

### Overview

True Impact adds structural damage to Sable bodies and terrain. Material thresholds start
with Minecraft's block properties. The impact direction and the support behind each face
determine how much work a particular block can take.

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

For a direct hit on terrain, the server projects the moving face onto the struck layer.
A brittle wall also takes into account the wider part behind a tapered tip, up to three
blocks deep over the next two ticks. Overlapping cells pay for the same break once.
Speed recovery requires a clear sampled path and a successful terrain break. Air ends
the probe. Each separate wall needs another contact.

The material share limits damage to the striker. The remaining speed depends on the
normal kinetic energy and the work spent on breakage. The default 40,000 J budget limits
excavation and speed recovery through thick terrain. A single layer with air behind it
only costs the work spent, including the loss multiplier. Recovery still respects the
30 m/s default speed cap. A fast body that Sable never reports as hitting terrain cannot
trigger this calculation.

When a plate hits the floor, the reaction loads the blocks behind its striking face.
Iron blocks and stone both have vanilla blast resistance 6. For normal terrain impacts,
iron blocks have about **1.83×** the base break threshold of stone with default settings.
A metal cell hitting a weaker floor takes at most its share of the work that a fully
supported floor cell can resist. Repeated hits still accumulate damage. Shear and penetration
keep their own strength rules. A penetration probe can find a harder layer beyond glass.
It does not charge the striker for that deeper layer before the actual contact.

Fast approaches can temporarily raise the Sable step count for that dimension. The target is
0.4 blocks of relative travel per substep, with at most 10 automatic steps per tick. A higher
server setting is preserved. Very fast projectiles can still skip thin shapes.

Fast hits accelerate ordinary fragments over their first four ticks. Landing chips can skid
until surface friction slows them. Broken sculk, soul sand and soul soil share a limit of two
rising wisps per batch. The wisps fade over the last part of their flight. Sculk blocks and
devices also shed dark teal dust and hovering specks. Each speck pulses independently for
2.5–4 seconds at the default lifetime. Its glow never changes the surrounding light level.

Ordinary chips use the vanilla block particle texture, tint and render layer. Each 2 × 2
crop spans 1/8 of a block. Other materials have dedicated sprites. Moving debris inherits both
translation and rotation at the break. Static terrain has no inherited velocity. Cracks and critical damage
can shed a few particles before a block breaks. Fast sliding can leave a scrape even
when the block stays intact. Iron and steel can spark on a verified slide (tangential
speed above 4 blocks/s, absolute normal speed below 2) or a confirmed impact with
at least 10 blocks/s of relative approach along the normal. Mixed fittings release fewer
sparks. Gold, copper and brass do not throw steel sparks. Iron sparks cool from bright yellow to
dull red in 24–32 ticks. Within 16 blocks the client can draw a faint halo and up to three
afterimages along the last tick of motion. They never light surrounding blocks.

With vanilla particles set to All, a large nearby crash can emit up to 768 effects
per tick and per frame by default. The server keeps samples from both the structure
and the ground. During fast impacts within 24 blocks it can send up to 96 actual
break positions in one batch. Older clients and distant impacts use up to 12 positions
within 48 blocks. Setting the server's `feedbackBudgetPerTick` below 12 also disables
the extra samples. Even at full settings a large collapse can exceed the sample count.

Loose blocks release up to six puffs in an ordinary break. Rock and brick
shed more powder when fractured. Soil dust spreads along the impact surface and rises at the edges. Some moving splinters
ricochet while others follow the descending structure.

With All particles and default TI density, a single full cube broken by TI within
12 blocks has 76–92 slots at 45 FPS or above. Pulverization may use fewer. The first
64 chips, when present, each come from a different cell in a 4×4×4 grid. This extra detail requires
a fresh tick and frame, respects `burstLimit` and pauses after a slow frame.
Ordinary groups still share 48 particles per tick and frame, or 72 at 90 FPS or
above. Decreased allows 16 and Minimal disables TI effects. Distance and slow frames
can reduce the budget further. Particle settings do not change damage.

True Impact groups the sounds of its own breaks and replaces their vanilla debris event.
Mods that customize that event may show different effects for these breaks. Normal mining
keeps its own sounds, drops and particles. By default the local player's tool also
sheds a few TI chips out of the struck face. Faster mining advances the pulses sooner.
On Sable structures, chips start at the hit in world space, leave along the rotated
face and inherit the velocity of that point. This feature never requests a block break
or changes tool speed.

### Particle settings

Open Mods → True Impact → Config → Client → Particles, or edit
`config/true_impact-client.toml` under `[particles]`. These settings belong to the local player.
The vanilla Minimal setting and shared frame and tick limits still apply.

| Setting | Effect |
| --- | --- |
| `particleLimit` | Simultaneous TI particles, 0–16,384. Default 16,384. Zero stops new effects. |
| `burstLimit` | New particles per tick and frame, 1–2,048. Default 768. |
| `effectDensity` | `OFF`, `SPARSE`, `MODERATE`, `DEFAULT`, `HIGH`, `FANCY` request 0, 25%, 60%, 100%, 140% or 200% before caps. |
| `groundRestSeconds` | 0–60 seconds, default 5. Solid fragments wait after the final bounce before sinking. The lifetime multiplier applies. |
| `particleLifetime` | 0.1–4.0, default 1.0. Scales airborne timeout, ground rest, dust and wisps. A collision can still end an effect earlier. |
| `splashSpread` / `splashForce` | 0.0–3.0, default 1.0. Adjust sideways scatter and local launch speed. Chips keep the motion of the structure and any spinning part. |
| `particlePhysics` | On by default. Off uses short, damped drift with wall clipping for chips. |
| `miningParticles` | 1 adds mining particles at the hit face. 0 keeps only vanilla mining feedback. |
| `adaptiveParticles` | On by default. Read synced crafting and stonecutting ingredients for unknown blocks, then check tags and sounds. |

`blockParticles` takes exact IDs. `modParticles` takes namespaces. For example, the following
gives Create generic tinted fragments except for its shaft, which keeps the built-in behaviour.

```toml
blockParticles = ["create:shaft=auto", "minecraft:iron_trapdoor=metal"]
modParticles = ["create=generic"]
```

Exact IDs take priority. The last valid rule at each level wins. Styles are `auto`, `off`,
`adaptive`, `generic`, `vanilla`, `wood`, `log`, `leaves`, `stone`, `brick`, `metal`, `glass`,
`wool` and `gem`. `vanilla` uses only original block chips within the TI effect.
`adaptive` asks for a recipe lookup even for a known block. Each ingredient slot gets one
vote. A material needs at least two thirds of the slots and compatible recipes. Unsupported
or mixed recipes can fall back to material hints or eight neutral shapes tinted from the
block texture. This is a one-step estimate, with no recursive crafting or machine recipes.

### Shards, leaves and other fragments

Bricks shed small bricks and rubble. Planks splinter. Logs with a known world axis can split along the grain.
Unstripped logs also shed bark and twigs. Wool throws threads and yarn, and glass sends out
two shapes of shards. Stained glass and panes use the same local texture colour, including
light gray. Deepslate splits into thin plates. Cobblestone throws heavier, bouncier pieces.
Diamond blocks shed icy blue fragments with a broad top and a pointed tip. Emerald blocks
break into green pieces with bevelled corners. Both mix larger facets with small chips.
Amethyst and quartz keep their slender crystal splinters. Sculk sheds dark chips and blue wisps. Each type has its own drag, weight, spin and rebound.
These particles appear only on the client and never become item drops.

Gold strips and flecks of foil fall under full gravity. Thin foil slows down more in the air.
Raw gold blocks shed nuggets and grit. Neither produces iron sparks. Gold ores retain their existing effects.

Create sails and Simulated symmetric sails tear into cloth corners and strips. Aeronautics
balloon envelopes shed stitched patches and strips. Their encased shafts also shed steel pins.
All four sets support the 16 dye colours. The fabric on a shaft takes its colour from the
matching envelope, leaving the pin grey. These effects use the installed block models.

Moving fragments inherit the velocity at the break. Ordinary solid pieces share the
dimension's gravity. Their effective density, thickness and orientation govern air drag.
Material elasticity controls rebound and friction slows motion along the contact face.
Where available, the client reads Sable's synced mass, volume, restitution and friction
once per burst from the source block state. These estimates affect visible debris only.

A torn belt, rope end or spring
releases half of its local impulse over four ticks. Flat shards slow down more as they
turn broadside at speed. Both types of levitite drift without gravity and slow down
under drag.

When a Create machine breaks, the server reads its signed speed and axis before removal.
A drill tip or saw tooth keeps the motion at the break plus its own tangential velocity.
The casing receives only the bulk motion and fracture impulse. Fans and mixers use the
blade or mixing head speed. Belts carry rubber along the moving surface, including slopes.
One axis is sampled per block. Gearboxes use the input shaft, and saws use the drive
speed in the plane of the blade. Sable plot axes are rotated into world space.

Create pipes and pumps only spray liquid when the server finds active flow inside.
A waterlogged exterior does not count. Tanks check the layer that broke, and spouts,
basins, drains and hose pulleys check local storage. A branch uses the strongest outlet,
and a basin with several liquids uses the largest stored amount. Water, lava, honey
and chocolate have distinct effects. No fluid is placed in the world by the effect.
Update both sides for machine motion and contents. The original fragment packet remains
available to older peers. Create is optional.

Small blocks shed fewer, smaller pieces. The client estimates the occupied fraction of the
pre-break baked model on a 16 × 16 × 16 grid. Solid chips start on the post and rails of a
fence, the occupied half of a slab or the visible parts of an open trapdoor. A copycat
panel keeps its own shape while its cover supplies the material. Rotation follows the
moving structure. Update both sides for rotated shapes, covers and fast contact effects.

Open models use visible texels. Special renderers can fall back to a known part shape,
outline or collision shape. This is an estimate. Random variants, animated parts and
resource packs can differ from the sampled state. A single candle gets at most two
particles and four candles at most five. Only lit candles can shed a flame. These rules
leave mass, fracture thresholds and the shared particle budget unchanged.

The 1,844 block IDs in the tested pack now have material, device, fluid, fire or explicit
exclusion rules. Related blocks share artwork. Examples include crop fragments based on
maturity, coral, stonework, coloured powder and machine fittings. Iron trapdoors, doors,
bars and heavy pressure plates use neutral metal shapes tinted from the block texture
alongside vanilla chips. A composter sheds wood from the base and sides. Its fill level
sets the available depth for compost fragments. Bone meal appears only at level 8.

Cake sheds sponge chunks and crumbs from the base, cream from the icing and cherry
pieces from the red pixels on top. Each bite removes two more columns. Cream clings to
a wall for ten ticks before slowly sliding down. It can flatten into a patch on the
floor. A candle on cake sheds at most one wisp and only when lit.

Lit campfires and torches shed cooling charcoal, sparks, thin strands of fire and ash.
The strands curl into wisps of smoke. Soul fire uses a cyan palette. Bare fire only
releases strands and sparks. Knocking out a support can also extinguish a fire or
dislodge a torch. The effect runs only if the flame or torch actually disappears.
Lit candles, furnaces, lanterns, jack o'lanterns, Create burners, Aeronautics adjustable
burners and running Simulated portable engines have their own combinations. Update
both sides for support changes and the adjustable burner's signal.

A single redstone line raises at most two small puffs. They start at the height of the
wire and use the vanilla colour for its last signal level. The core stays bright as
the edges darken. Within a six-block radius in the same batch, larger clouds need
at least three redstone breaks and 2,700 J. The largest need five and 5,400 J.
Each source contributes at most 1,800 J. Sparks, fragments and dust share the existing limits.

Create seats shed cloth, dyed fibres, stuffing and small crops from the seat top.
Fabric tablecloths shed thread in their own colour. Wooden fences and gates follow the
wood species. Open gates and trapdoors shed more grain-textured pieces. Wood, wool, brick and several
other materials also mix original block textures with shaped fragments. Lava drops
cool from orange to a dark crust, including splashes spread across a floor.

Devices use the state captured before removal. Extended pistons eject parts along the
piston axis. An open chest sheds more lid pieces, and a brewing stand produces bubbles
only during brewing. For selected containers the server checks whether they hold anything
without opening an ungenerated loot table or sending item stacks. Simulated engines
distinguish idle, burning and superheated states. Spinning parts follow shaft motion.
The velocity sensor uses the server's target speed and the wheel uses spruce colours.
Update both sides for the extra device data. Create and Simulated remain optional.

Ore fragments reflect both the mineral and its host. For example, diamond ore releases
blue facets with stone chips, while deepslate diamond ore sheds darker flakes. Create
zinc ores and blocks of raw zinc, iron, copper and gold have their own fragments.

Wooden, andesite and smart propellers use different blade pieces. Gears, shafts,
chains, belts and pulleys shed teeth, bushings, links, rubber or fibres. Create window
frames sample the outside edge of their texture, keeping the glass clear. Copper
fragments follow the patina on the block. Brass, zinc, cardboard and rose quartz
also have their own fragments. Rope pulleys and winches only shed fibres when the server
confirms that a rope is deployed or attached before the block breaks. Update both ends for
this check. When the signal is absent, you will see only the drum and metal fragments.

Solid fragments also respond to the blocks they hit. Ice, packed ice and frosted ice
let them slide. Blue ice carries them farther. They can slide over an edge or onto a
different surface. Slime returns part of the impact speed. Wool, soil and sand cushion
the landing. Planks, logs and common metal blocks have their own contact response.
Solid chips stick to the top, sides and underside of honey blocks. They stay visible on
the outer face and shrink in place. Removing the honey releases them. These effects use
client-side block collisions in the world. Moving Sable sublevels have separate collision
geometry and are outside this surface check.

Honey droplets, slime beads, water and lava stick to vertical faces and leave a fading streak as they slide. Losing contact
releases the drop. A strong True Impact hit on a waterlogged block or near an exposed
liquid surface can spend some of its particle allowance on splashes. This effect
requires impact feedback and leaves no blocks or permanent marks behind. Water beads are one
translucent pixel and pick up the local biome water colour. Honey is translucent and lava
darkens as it cools. A drop still on a wall after 48 ticks turns into a solid fleck.
It has an equal chance to break loose or stick in place for a second and then fade over
1.5 seconds. Removing the wall frees the fleck.

Wet particles spread into flat patches on landing and fade over their last 18 ticks.
Slime can bounce up to three times with diminishing height. Once settled, it keeps its
shape for two ticks and melts into a puddle over the next 14 ticks.

Leaf masks use a 2 × 2 grid, except for the five-pixel cherry petal. The client samples the leaf texture
and applies the block tint at the impact site. Cherry petals and small leaves sample distinct texels instead of sharing a single average colour. Flowering azalea
uses separate shades for blossoms and leaves. A vanilla texture pixel and a bundled TI particle
pixel both span 1/16 of a block during normal flight.

A broken vanilla chain can shed up to five individual square links along its axis.
Each has a one-pixel gap. A dry, fast impact can also throw sparks.

With particle physics on, solid chips carry their spin into the last contact and settle
over five ticks. Each chip has a one-in-three chance of lying flat. The others lean at
12° to 72° to the surface. Their final angles stay fixed as you move the camera.
Hard walls allow a bounce. Honey holds the chip against its outer face.
Solid fragments rest for five seconds by default once
bouncing and sliding stop. Over the next 18 ticks tilted floor chips sink, while flat
or stuck chips shrink in place. If the support disappears, they can fall again.
After 600 ticks in the air, levitite shrinks away over 80 ticks. Other airborne fragments
shrink over 24 ticks. Dust, fragments, sparks and flame wisps share one live particle
limit. Minecraft also caps each render layer at 16,384. Reloading resources or leaving
the world can clear particles earlier.

### Impact dust

Dry solids can shed a small puff on contact, even before cracking. These light
terrain contacts use spare feedback slots and the normal cooldown. Waterlogged
blocks, wet sponges and liquids do not generate dry powder. Scrapes and mining
keep their own effects.

On a confirmed break, the energy delivered to that block determines how much of
it turns into dust. The visual threshold uses the local break energy, with a
400 J floor and higher thresholds for wood and tough metals. The fraction rises
logarithmically to complete pulverization at 32 times the onset energy. The
largest clouds combine a 48-pixel core with smaller puffs. One isolated block
can produce up to 24 puffs. Secondary stress fractures use the work consumed
at each point. The effect does not change damage, drops or the solver.

Between ordinary fracture and complete pulverization, a spray of one-pixel grains
overtakes the cloud. Each grain samples a visible texel of the block and measures
1/16 of a block across. Grains inherit the motion of the break point, including
rotation. The energy of the break drives a separate outward kick that air resistance
quickly slows. Stationary terrain gets only the kick. As the block approaches
complete pulverization, the spray thins out until only dust remains.

A low spray moves along the contact while a slower cloud rises behind it. Dirt lifts in
clumps, sand rises in a central plume with smaller puffs around it, gravel throws more
chips, and all 16 concrete powders leave a coloured cloud. The client samples the block's particle texture, including resource
pack changes. Hardened concrete releases rock dust on fracture. Immersed loose blocks
skip the airborne dust. The effects respond to TI impacts and breaks, including moving
structures. Walking and ordinary mining do not raise impact dust.
Dust follows a swept path against collision shapes. A nearby wall can also hide a large
cloud to avoid its edges sticking through. Sunlit dust under a moving plate samples world light.

Fast, energetic impacts can raise larger clouds of loose material. Dirt, sand, gravel and concrete
powder have five sizes with twelve frames each. Rock dust appears on fracture and has
four sizes from 8 to 32 pixels. Brittleness, toughness, ductility, block hardness and
grain determine how easily a material produces fines. Impact energy and nearby breaks
affect the number and size of the puffs. At the same energy, sandstone releases more
dust than stone, and deepslate releases less. Glass keeps its shards. Planks, logs
and wooden building parts under ordinary impacts can shed one to three translucent puffs of sawdust alongside
their splinters. Sawdust uses the block's particle texture for its colour and only
the 8 and 16 pixel sizes. Ordinary concrete powder breaks now mix 24 pixel cores
with smaller puffs. Each bundled texel spans 1/16 of a block. Larger clouds disperse more slowly.
Big impacts mix smaller, separately drawn puffs around the main cloud. Consecutive
single-puff breaks can alternate sizes within four ticks.
All effects share the existing particle budget.

| Sprite width (pixels) | 8 | 16 | 24 | 32 | 48 |
| --- | --- | --- | --- | --- | --- |
| Lifetime (ticks) | 12–19 | 20–27 | 29–36 | 40–47 | 55–62 |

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

`/trueimpact stress joints [id]` lists up to three joints closest to failure.
Use `/trueimpact stress joints <id> <x> <y> <z>` for up to six joints touching one local block.
The solver uses the overlap of the two collision faces. A gap between two slabs carries no load.
Area, equivalent demand and capacity (J) refer to the joint. Force (N) and moment (N·m)
refer to the whole cross section. The summary can also identify a ground support as the weak point.
Operator queries and diagram viewers share a per-tick allowance separate from the automatic scan budget.
While the tab is open it requests one reading every 20 client ticks. The server batches requests for the
same structure every five ticks and checks the diagram, dimension, tracking and eight-block range.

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
| Sable | 2.0.7 (tested) | Required for moving structures. Terrain glue works without it. |
| Create | 6.0.10 | Optional. Adds glue recipes, native selection and settings controls, and contraption anchor damage. |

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

Under **General → Structure failure priority** (`[general].failurePriority`),
`SHATTER` keeps the existing crushing behaviour. `FRACTURE` tries to separate
overloaded Sable members along material boundaries, retaining the blocks and
sharing the original motion budget. This mode requires the stress system.
For a moving or rotating structure, the client starts each separated piece at
its original location on the structure with its own rotation pivot. Up to six
pieces of at most 32 face-connected blocks can separate this way per server tick.
Brittle blocks, loose soil, block entities, wet cells, unsupported splits and
overflow still follow the normal break rules. Terrain damage is unchanged.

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
<summary><b>中文 · 物理机制、材料特效、命令与配置</b></summary>

## 功能

### 冲击如何传过结构

强撞击产生的冲击沿相邻方块的接触面传播。遇到岔路时，墙体和柱子分摊能量。同一轮从多条路径传到接头的能量会合并。材料交界面会反射部分能量，自由端也能产生回波。断裂和阻尼扣除各自消耗，余量才能继续传播。回波不能穿过已断开的部分。

服务端在一刻内完成最多 48 步向外传播和一轮回传。局部破坏的余量最多再传 5 步。两个物理结构相撞时共享相对碰撞能量。分离出的部分共享平移和旋转补偿预算，计算各自质心的切向速度。能量核算范围限于 TI 的结构伤害模型，不覆盖整个世界和 Sable 求解器。

### 高速着地与单块脱落

高速着地的冲击能传到远处的接头。同种方块之间的连接比异种更牢。连接较少的边缘方块在未达到压碎阈值时也可能整块脱落，成为独立物理方块。单块脱落跳过方块实体、含水方块和两面相对支撑的杆件。

有碰撞记录时，新分离的刚体会按各自质心的位置继承部分损失的平移和旋转速度。最多补回速度差的 32%，同次冲击分出的部分共用碰撞能量 8% 的补偿上限。这两个系数用于游戏调校。

TI 在物理结构上破坏方块后，从首次破坏起留给 Sable 8 刻处理分离，后续破坏不会重置倒计时，再复查原刚体。若 Sable 仍有待处理的分离工作，4 刻后重试。即使扫描状态一直显示为清理中，队列一空也能继续复查。隔空的部分按面连接分组，只有棱角接触不算相连。复查限包围盒 32,768 格，每刻最多查 4 个结构、转移 8 组。需开启物理结构伤害、方块破坏与应力系统。

### 总览

True Impact 为 Sable 物理结构和地形加入结构性伤害。材料阈值从原版方块属性推导，实际承载能力还取决于撞击方向和受力面背后的支撑。

### 世界方块与结构伤害

每一次真实的物理接触——不管是坠落的结构砸在地上,还是挥动的物体擦过一堵墙——都会按接触
实际承载的力度,在它触碰到的具体方块上累积伤害。方块的实际抗性还取决于周围有什么在支撑它:
埋在大型结构内部的材料,明显比裸露在表面的同种材料更难打碎。低于可配置疲劳阈值的轻微反复
接触完全不造成伤害,累积的伤害如果不再被命中还会随时间衰减——所以日常操作不会把一个建筑
慢慢磨没。

### 平面冲击、旋转和碎屑惯性

开启默认的驾驶保护后，重板水平落地时，服务端会核对板底和地面的完整碰撞面。各格按重叠面积和到质心投影的距离分摊冲击，再按相对面的材料结算。双轨之间的空隙不承重。斜着落地、单点支撑和擦碰沿用实际触点。旋转长梁撞击会计入转动惯量，穿透后只沿入射法线恢复速度。

直接撞击地形时，服务端将旋转后的撞击面投影到受撞层。面对玻璃等脆性材料，还会检查接下来两刻内可能进入洞口的较宽部分，最多向锤头后方检查三格。重叠投影中的同一格只结算一次。实际打碎地形且采样通道畅通，才会恢复速度。遇到空气便停止探测，下一面墙必须另有真实接触。

材料分摊限制撞击物自身的损伤。剩余速度按法向动能扣除破坏消耗计算。默认 40,000 J 预算限制单次开孔和厚地形中的速度恢复。单层后方是空气时，只扣除计入损耗倍率的破坏功，恢复速度仍受默认 30 格/秒上限约束。若 Sable 未报告高速接触，这套计算不会触发。

这套近似适用于水平地形。单个底面最多扫描 2048 格，每侧最多选取 64 格。超出预算的能量不会转给剩余方块。大平面受压时不会沿某个角点向下钻孔。

高速接近时，TI 会临时增加当前维度的 Sable 物理子步，目标是每步相对移动不超过 0.4 格。自动调整最多增至每刻 10 步，保留服务器原先更高的设置。极高速物体仍可能穿过薄碰撞体。

高速撞碎时，普通碎屑会在前 4 刻逐步加速，落地后随摩擦减速滑停。幽匿、灵魂沙和灵魂土破碎时，每批合计最多飘出两缕灵魂，升空后逐渐淡出。幽匿系列还有暗青色烟尘和悬浮光点。光点各自闪烁，默认持续 2.5～4 秒，不会照亮周围方块。

重板落地时，反作用力由撞击面背后的方块承受。原版铁块和石头的抗爆值都是 6。按默认设置，地形正向撞击中铁块的基础破坏阈值约为石头的 **1.83 倍**。金属撞上较弱地板时，自身损伤以地板单元充分支撑时能承受的功为上限，再按材料分摊。反复撞击仍会累积损伤。剪切与穿透保留各自的强度规则。穿透探测即使在玻璃后方找到硬层，也会等到实际接触后才结算该层的反作用力。

普通碎屑沿用原版方块粒子的纹理、染色和渲染层，每片截取 2×2 像素，宽 1/8 格。部分材料有专属贴图。碎屑继承移动结构断裂处的平移和旋转速度。静止地面不会继承撞击物的速度。受撞开裂或接近破坏时会掉少量碎片。铁、钢等部件高速擦碰（切向速度大于 4 格/秒且法向速度绝对值小于 2 格/秒），或沿接触法线以至少 10 格/秒相对接近并确认撞击时，才可能迸出金属火星。混合铁件火星更少。单纯压碎、纯铜、黄铜和金块不会产生钢铁火星。铁火星在 24～32 刻内由亮黄冷却为暗红。16 格内可见微光和沿上一刻真实轨迹绘制的至多三道残影，不会照亮周围方块。原版粒子选“全部”时，近处大面积高速撞击默认每刻、每帧各最多新增 768 个粒子。普通多块破坏共享 48 个名额，近处达到 90 FPS 时可用 72 个。“少量”和“最少”分别限制为 16 和 0。远处和卡顿时会进一步减量。

原版粒子设为“全部”、TI 密度为默认时，在 12 格内单独撞碎一个完整方块，帧率稳定在 45 FPS 以上时会生成 76～92 个粒子。大部分是实物碎屑，前 64 片从 4×4×4 网格中的不同位置飞出。只有本刻和本帧尚未生成其他 TI 撞击粒子时才能获得这次加量，仍受 `burstLimit` 限制。

服务端为地面和移动结构分别保留取样位置。双方更新后，24 格内的高速破坏每刻每位玩家最多收到 96 个真实位置。更远的撞击和旧客户端仍在 48 格内最多取 12 处。把服务端 `feedbackBudgetPerTick` 调到 12 以下也会关闭额外取样。超过取样数量的超大碰撞仍可能有个别方块没有独立粒子。受压泥土沿接触面向外喷出，部分木屑在受力面弹开。画质选项不影响伤害。

TI 会合并自己造成的破坏声，并替换这类破坏的原版碎屑事件。依赖该事件的其他模组可能显示不同的特效。普通挖掘保留原来的声音、掉落和粒子。默认还会从本地玩家命中的表面向外发出少量 TI 碎片，挖得越快，喷发越密集。挖掘 Sable 结构时，碎片从实际命中点沿旋转后的表面法线飞出，继承结构在该点的速度。该功能不会改变挖掘速度或向服务器发送破坏请求。

### 粒子专项配置

在模组列表中打开 True Impact 的配置，选择客户端的粒子效果页。也可修改 `config/true_impact-client.toml` 的 `[particles]`。设置只影响本机，原版粒子选项、每刻和每帧的总预算仍然生效。

| 设置 | 用法 |
| --- | --- |
| `particleLimit` | 同时存活的 TI 粒子数，范围 0～16,384，默认 16,384。设为 0 停止生成。 |
| `burstLimit` | 每刻和每帧各自允许新增的数量，范围 1～2,048，默认 768。 |
| `effectDensity` | 无、少量、适中、默认、大量、华丽分别对应 `OFF`、`SPARSE`、`MODERATE`、`DEFAULT`、`HIGH`、`FANCY`，限流前为 0、25%、60%、100%、140%、200%。 |
| `groundRestSeconds` | 固体碎屑停稳后到开始下沉的秒数，范围 0～60，默认 5 秒，受粒子时长倍率影响。 |
| `particleLifetime` | 存留时间倍率 0.1～4，默认 1，影响滞空上限、落地停留、扬尘与余焰。碰撞仍可提前结束特效。 |
| `splashSpread`、`splashForce` | 溅射范围与力度各 0～3 倍，默认 1。前者调整横向散布，后者调整局部喷射速度，保留结构运动与零件旋转带来的速度。 |
| `particlePhysics` | 默认开启。关闭后，碎片短暂滑行并减速，遇墙仍受阻。 |
| `miningParticles` | 1 默认开启，0 关闭额外挖掘粒子。 |
| `adaptiveParticles` | 默认开启。陌生方块优先查已同步的工作台和切石机配方，再查材料标签和声音。 |

`blockParticles` 按完整方块 ID 设置，优先于按模组命名空间设置的 `modParticles`。同级最后一条有效规则生效。下面让机械动力默认使用通用碎片，单独保留传动杆内置效果，并将铁活板门指定为金属。

```toml
blockParticles = ["create:shaft=auto", "minecraft:iron_trapdoor=metal"]
modParticles = ["create=generic"]
```

可用样式有 `auto` 内置行为、`off` 关闭、`adaptive` 强制自适应、`generic` 通用原色碎片、`vanilla` 只取原版碎片，以及 `wood`、`log`、`leaves`、`stone`、`brick`、`metal`、`glass`、`wool`、`gem`。自适应只看一层配方，每个原料槽一票。同类原料至少占三分之二且配方间没有冲突时才采用。模组专有机器配方和混合材料可能无法识别，缺少可靠线索时会从方块贴图与群系取色，搭配 8 种通用碎片和原版切片。

### 碎片与落叶

砖块会掉出小砖和碎块，木板会飞出木屑，未去皮原木还会剥落树皮和细枝。羊毛散出纤维和线团，玻璃碎成两种薄片。染色玻璃和对应玻璃板从纹理取色。深板岩剥成薄片，圆石带出更重、回弹更明显的小块。钻石块飞出宽顶尖底的冰蓝色碎片，绿宝石块飞出削角的绿色长方片，两种宝石各有自己的小碎角。紫水晶和石英块保留细长的晶体棱片。幽匿方块会迸出深色碎屑和蓝色微光。各类碎片的重量、阻力、旋转和回弹各不相同。它们只在客户端显示，不生成掉落物。

金卷和金箔都按完整重力下落，薄箔在空中受到的阻力更大。粗金块掉出金粒和金砂。两种金块都不会冒出铁火星。金矿石和深层金矿石仍使用原有效果。

机械动力的风帆和 Simulated 的对称风帆撕出帆角和布条。航空学的气球蒙皮散出带缝线的布片和碎布条，蒙皮传动杆箱还会弹出钢灰色轴销。四种方块都支持 16 种染色。传动杆箱的碎布从同色蒙皮模型取色，轴销保持原色。

皮带、绳头和弹簧在断开后的前 4 刻逐步释放一半局部冲量。薄片翻转时，迎风面越大、速度越快，减速越明显。两种浮空石碎片不受重力，沿初速度漂移并逐渐减速。移动碎片继承断裂点的速度。

机械动力的设备破坏前，服务端会读取带正负号的转速和转轴。钻头、锯齿等旋转零件叠加断裂处的切向速度，外壳只受整体运动和破碎冲量影响。鼓风机和搅拌器读取扇叶或搅拌头的速度。传送带的橡胶碎片沿带面方向飞出，包括上坡和下坡。每个方块取一根代表轴，齿轮箱取输入轴，锯片按驱动转速和刀盘平面计算。Sable 移动结构上的方向会转换到世界坐标。

管道和泵只有内部存在有效流动才会喷液，外部含水不算。储罐按破裂层和液位判断，注液器、工作盆、排液器和软管滑轮读取本地存液。分支管优先取压力最强的出口，混合工作盆取存量最多的一种液体。水、熔岩、蜂蜜和巧克力有各自的液滴，特效不会在世界里放置液体。联机时两端都更新才能同步机械运动和存液。旧版仍可接收基础碎屑包，机械动力保持可选。

小方块破坏时，碎片更少也更小。客户端按照破坏前的方块状态读取模型，在 16 × 16 × 16 网格上估算用料。栅栏的碎片从立柱和横杆飞出，台阶只从有材料的半格飞出。活板门根据开合状态和贴图孔洞调整位置。伪装面板沿用自身形状和覆材的材质，移动结构的出生点跟着结构旋转。联机时两端都更新才能同步旋转、伪装形状和快速撞击标记。

薄片按可见像素取样。特殊渲染的方块会参考已知部件尺寸、选框或碰撞形状。随机模型、动画部件和部分资源包仍可能有偏差。单根蜡烛最多产生 2 个粒子，四根最多 5 个，只有点燃的蜡烛才有余焰。体积估算不改变质量、断裂阈值和粒子总预算。

测试整合环境中的 1,844 个方块 ID 均已明确归类，同类方块共用部分贴图。作物按成熟度掉落不同碎片，珊瑚、石材、混凝土粉末和机械零件按材质区分。铁活板门、铁门、铁栏杆和重质测重压力板使用原贴图取色的中性铁件，混入原版方块碎屑。堆肥桶的木片只从桶壁和底板飞出。堆肥来自实际填充区域，成熟到第 8 级才有骨粉。

蛋糕按剩余份量分层破碎，蛋糕胚掉小块和细屑，奶油从上层飞出，樱桃只取原版顶面剩余的红点。奶油在墙面停留 10 刻后缓慢下滑，在地面摊成薄片。蜡烛蛋糕只在点燃时出现一缕余焰。

大范围扬尘混用多档原生尺寸，连续 4 刻内每次只分到一团烟尘的破坏也能交替出现不同大小。

点燃的篝火和火把会飞出逐渐冷却的炭屑、火星、细丝状余焰和灰烬。余焰卷曲后化为轻烟，灵魂火使用青蓝色。裸火只产生余焰和火星。撞坏支撑时，只有火或火把确实消失才触发对应效果。蜡烛、炉具、灯笼、南瓜灯、机械动力燃烧室、航空学可调燃烧器和 Simulated 便携引擎也按实际状态搭配特效。联机时两端都更新才能同步支撑脱落和可调燃烧器信号。

单格红石线断裂时，最多两小团红尘从线面扬起。颜色按断裂前的 0～15 级信号取自原版，云团边缘先暗下来。同一批反馈中，半径 6 格内至少有 3 格红石线或红石块破坏，且总能量达到 2,700 J，才会出现较大的尘云。最大一档需要 5 格和 5,400 J，每格最多计入 1,800 J。粉尘、碎块和火花共用原有粒子上限。

机械动力的坐垫散出布片、同色线头、填充物和坐垫顶面原图切片，布制桌布的缝线和散线也跟随布面颜色。木栅栏、栅栏门和活板门按木种取色，打开时门板会散出更多原图切片。木板、原木、羊毛、砖块等也会混入原方块的小块纹理。熔滴以橙红为主，落地摊开后逐渐冷却结壳。

设备按破坏前的状态掉出碎片。伸出的活塞沿朝向甩出推杆，打开的箱子有更多箱盖碎片，酿造台只在酿造时冒泡。部分容器只判断有无物品，既不提前生成战利品，也不传输物品列表。Simulated 便携引擎区分熄火、燃烧和超级加热，旋转件跟随实际转轴。速度传感器按服务端目标转速处理，舵轮按默认云杉色处理。联机请双端更新以同步额外状态，机械动力和 Simulated 均为可选依赖。

矿石同时带出矿物和母岩。钻石矿飞出蓝色晶片和石屑，深层钻石矿则夹杂深板岩薄片。机械动力的锌矿、深层锌矿以及粗锌、粗铁、粗铜和粗金块也有对应的碎屑。

木制、安山和智能螺旋桨分别掉出木刃、合金刃和带黄铜件的桨片。齿轮、轴、锁链、皮带和绳索滑轮会散出齿牙、轴套、链节、橡胶和麻绳纤维。机械动力的窗框从贴图外缘取色，玻璃单独着色。铜片保留氧化层的颜色。黄铜、锌、纸板和玫瑰石英也有独立碎片。绳索滑轮和绞盘破坏前，服务端会检查绳索是否已放出或已连接。两端均更新即可看到对应效果。没有挂绳信号时，只会飞出轮壳和金属零件。

固体碎片撞墙会按材质回弹。蜂蜜、黏液、水和熔岩会黏在竖直表面，沿墙下滑，留下逐渐淡出的痕迹。墙面消失后液滴会继续下落。TI 在含水方块或露出的液面附近收到足够强的撞击反馈时，会把部分碎片名额留给飞溅的水珠或熔岩滴。水珠为单像素半透明粒子，颜色取自当地群系。蜂蜜能透出背景，熔岩会逐渐变暗冷却。这四种粒子在最后一次落地后会铺成平面，最后 18 刻逐渐淡出。效果不改变地形，也不永久保存在世界里。

除五像素樱花花瓣外，树叶使用 2×2 像素网格。客户端从树叶纹理取色，再应用撞击位置的方块染色。樱花花瓣和少量绿叶分别取色，盛开的杜鹃叶分别绘制花瓣和叶面。正常飞行时，内置粒子与原版方块的每个像素都占 1/16 格。

原版锁链破坏时，沿链条方向最多散出五个单独的方环，每个环有一像素的断口。干燥环境下高速撞断还可能溅出火星。

开启粒子物理后，固态碎屑的下缘跟随碰撞盒底部，弹跳和滑行时也保持对齐。碎屑顺着原来的转向，在接触面上用 5 刻逐渐停稳。每片有三分之一概率贴平，其余与表面成 12° 到 72° 的夹角。停稳后转动镜头不会改变碎片的姿态。硬墙可以反弹，蜂蜜块会把碎片黏在外表面。停止弹跳和滑动后，默认各自停留 5 秒（100 刻），接下来 18 刻内，倾斜的落地碎屑逐渐下沉，贴平或黏住的碎屑原地缩小。支撑被拆掉时可以继续下落。默认持续悬空 600 刻后，浮空石碎片会用 80 刻缩小消失，其他碎片用 24 刻。碎屑、烟尘、火星和火丝共用同时存活上限，原版还对每个渲染层限制 16,384 个粒子。重载资源或退出世界可能提前清除粒子。

### 撞击扬尘

干燥固体受撞时能扬起一小团粉尘。尚未开裂的地形方块只用反馈预算的剩余名额，并遵守冷却时间。含水方块、湿海绵和液体不产生干粉。刮擦和挖掘沿用各自的效果。

确认破坏后，按该方块收到的能量分配碎屑和粉尘。粉化起点参考材料破坏能量，最低 400 J，木材和韧性高的金属需要更多能量。超过起点后粉化比例随能量对数上升，达到起点的 32 倍时只剩粉尘。最大尘云由 48 像素的主团和更小的尘团组成，单个方块最多 24 团。应力传递引起的次生断裂按各点消耗的能量出尘。该效果不改变伤害、掉落或物理求解。

从普通破裂到完全粉化之间，单像素细屑会先冲出尘云，再受空气阻力迅速减速。每粒细屑截取方块贴图上的一个可见像素，边长为方块的 1/16。运动结构的细屑继承断裂点的平移和旋转速度，沿接触面向外喷出的速度由局部能量决定。静止地形只有喷射速度。接近完全粉化时细屑逐渐减少，最后只剩尘云。

撞击处先有碎屑和贴地喷出的尘土，后方的尘团再缓慢升起。泥土成团，沙尘从中心隆起，周围散开小尘团，砂砾带出更多碎块，16 色混凝土粉末各自扬起对应颜色的粉雾。颜色取自方块的粒子贴图，随资源包变化。硬化混凝土在破裂时产生岩粉，浸水的松散方块不扬尘。撞击尘云由 TI 撞击和破坏触发，普通行走和挖掘不会扬起这种尘云。尘土沿移动路径检测碰撞，大尘团贴墙时可能提前隐藏，以免画面穿墙。移动重板下的尘土按世界位置采光。

泥土、沙子、砂砾、雪和混凝土粉末普通破坏时最多扬起 6 团烟尘，高速强撞击时可以扬起更大的尘云。泥土、沙子、砂砾和混凝土粉末各有五档尺寸，每档 12 帧。岩粉只在破裂时出现，分 8、16、24、32 像素四档。脆性、韧性、延展性、方块硬度与颗粒结构共同决定材料有多容易起尘，冲击能量和邻近破坏范围也影响尘团数量和大小。相同能量下，砂岩比石头更容易起尘，深板岩更少。玻璃仍以碎片为主。木板、原木和木制建材在普通冲击下破坏时，木屑间能看到 1～3 团半透明木粉，按方块的粒子贴图取色，只用 8 和 16 像素两档。普通混凝土粉末破坏时，24 像素的主尘团周围还会出现较小的尘团。烟尘与碎块共用原有的粒子预算。内置贴图的每个像素始终占 1/16 格，动画靠换帧扩散。

| 贴图宽度（像素） | 8 | 16 | 24 | 32 | 48 |
| --- | --- | --- | --- | --- | --- |
| 存在时间（刻） | 12–19 | 20–27 | 29–36 | 40–47 | 55–62 |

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

`/trueimpact stress joints [运行时ID]` 列出承载率最高的三条接缝。要定位单块，用
`/trueimpact stress joints <运行时ID> <x> <y> <z>` 查看其周围最多六条接缝。
按两侧碰撞面的实际重叠计算接触面积，相邻但侧面错开的上下半砖之间不传力。
面积、等效需求与承载上限（J）对应单条接缝，力（N）和弯矩（N·m）对应整个截面。总览也会检查接地支点。
管理员命令和图解共用一份独立的每刻查询预算，额度与自动扫描相同。
纸签打开时每 20 个客户端刻请求一次。服务端每 5 刻合并同一结构的请求，校验图解、维度、追踪状态和 8 格距离。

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
| Sable | 2.0.7（实测） | 移动结构需要。未安装时仍可给地形涂胶。 |
| Create | 6.0.10 | 可选。提供制胶配方、原生选框与设置控件，并启用机械装置锚点伤害。 |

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

服务端「通用 → 结构失效偏好」对应 `[general]` 下的 `failurePriority`。默认 `SHATTER`（优先破碎）沿用原有破坏方式。选择 `FRACTURE`（优先断裂）并开启应力系统后，Sable 结构中超载的相同方块会尽量成段脱开，继承原结构的运动，分离部分不会再掉落一份物品。结构移动或旋转时，客户端从各个断块在原结构上的位置开始显示，并保留各自的旋转中心。每个服务器刻最多优先分离 6 段，每段最多 32 格，只按面连接。易碎材料、松土、含流体的方块、方块实体、不适合分离或超出预算的部分仍按原规则处理。地形伤害不变。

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
