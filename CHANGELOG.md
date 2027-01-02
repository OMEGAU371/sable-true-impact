# Changelog

All notable changes to this project will be documented here.  
Format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/).  
Version scheme: `MAJOR.MINOR.PATCH-PHASE[-build]`

---

## [0.7.4-delta] — 2027-01-02

### Added

- Simulated 1.3.3 contraption diagrams have an optional **Structural stress** tab. Check self-weight
  utilization, locate the critical joint or support and compare two readings on a selected seam.
  The main drawing and magnified note use their own camera and clipping area.
- Simulated 1.3.3 的结构图解新增可选的**结构应力**纸签。可查看静载承载率、定位危险接缝或支点，
  对照选中接缝的两次读数。主图和放大便笺各自使用原有视角和裁剪范围。
- Server-side inspection shares the operator command's sampling budget. It stops when the tab closes.
  Invalid readings hide the overlay and explain why. Automatic self-weight damage remains off by default.
- 图解按需读取服务端数据，与管理员命令共用查询预算。关页停止请求，读数失效时隐藏标记并说明原因。
  自动静载破坏仍默认关闭。

## [0.7.3-delta] — 2027-01-02

### Added

- Sculk, veins, catalysts, shriekers and both sensors release dark teal dust and cyan motes.
  The motes flicker independently and share the existing particle budget.
  Calibrated sensors shed amethyst tips and flakes. Shriekers and catalysts shed bone fragments.
- 幽匿块、幽匿脉络、催发体、尖啸体和两种感测体破碎时会出现暗青烟尘和独立闪烁的悬浮光点，沿用现有粒子预算。
  校频幽匿感测体还会掉出紫水晶尖和薄片，尖啸体与催发体会飞出骨质碎片。
- Hold Use in the air for 6 ticks with Creative Structural Glue. Release to save the energy threshold.
  Shift + right-click opens five protection options. Direct impact, shear and shock waves share the threshold.
  Self-weight overload and loose block detachment have independent switches.
- Each tube stores its own settings. Repainting updates a seam and both endpoints. Settings follow the
  seam through assembly and splits. Existing creative seams retain full protection against TI damage.
- The purple energy slider uses Create's `ValueSettingsScreen`. The protection panel uses the schedule background and custom buttons.
  Both screens also work without Create.
- 手持创造结构胶对空长按右键 6 刻，松开保存能量阈值。Shift + 右键可选择五种保护。
  直接撞击、冲击剪切和冲击波共用阈值，自重超载和松动脱块可独立开关。
- 每支胶管独立保存设置，重涂后更新接缝两端的保护。组装或拆分时，仍相接的方块保留规则。
  旧存档中的创造胶继续免疫全部 TI 伤害。
- 安装机械动力时使用紫色调的 `ValueSettingsScreen`，保护面板采用时刻表底图和自绘按钮。未安装时保留独立界面。

### Changed

- Normal glue use no longer displays status messages or durability counts. Click sounds come from the selected block.
  With Create installed, first-click particles appear on the clicked face and confirmed boxes briefly highlight.
- Survival edits cost 1 durability per successful action, including a whole box. Unchanged selections are free.
  Blue and bronze selections allow 9 and 16 blocks per axis respectively.
- Creative glue overwrites existing coatings. Creative glue and empty tubes have no side limit.
  Selections over 4,096 cells run in batches. If interrupted, completed batches stay in place.
- 正常涂胶时不再显示状态文字或耐久消耗，点击声从选中的方块发出。安装机械动力后，首点在点击面产生粒子，确认涂胶后选区短暂高亮。
- 生存模式每次成功涂胶扣 1 点耐久，批量涂胶也只扣 1 点，无改动免费。灰蓝、古铜每轴上限分别为 9 格和 16 格。
- 创造胶直接覆盖原涂层。创造胶和空管不限选区边长，超过 4,096 格时分批处理，中断后保留已完成的批次。

### Fixed

- Fast structures use smaller physics steps near terrain or approaching bodies. A launch from rest
  is checked on the first tick. The automatic increase is capped at 10 steps per tick.
- Leaves, pumpkins and melons now break after the physics step and emit their own debris.
  Ice uses the normal damage calculation. Snow yields more readily under structural shock.
- Fast hits accelerate fragments over several ticks. Glass sheds fine dust. Sculk, soul sand and
  soul soil release rising wisps that fade while solid fragments fall and skid.
- 高速结构接近地形或其他结构时临时增加物理子步，覆盖静止发射的第一刻，自动调整最多增至每刻 10 步。
- 树叶、南瓜和西瓜在物理解算结束后破坏并生成专属碎屑。冰按正常受力结算，雪块在结构冲击下更易碎。
- 高速撞击时碎屑分几刻加速，落地后可滑停。玻璃恢复细尘。幽匿、灵魂沙和灵魂土会飘出逐渐淡去的灵魂。

## [0.7.2-delta] — 2027-01-02

### Added

- With Create installed, structural glue uses the Super Glue outliner, face texture and
  connected block contour in the tube's colour. Without Create, a smooth frame uses an
  independent 16×16 tile. The selection no longer draws a grid over every seam.
  TI still validates contacts and charges durability on the server.
- 装有机械动力时，结构胶调用强力胶的选框、面纹理和连通轮廓，按胶种着色。
  未安装时使用独立平滑选框和 16×16 密铺纹理。框选时移除逐缝网格。接触判定和耐久扣除仍由 TI 服务端处理。

## [0.7.1-delta] — 2027-01-02

### Added

- Select two corners to preview and coat touching faces. Right-click a coated edge to swap
  one joint, sneak to replace a whole selection, or use an empty tube in Creative to clear it.
- The server validates the selection and price. The final charge returns an empty tube.
  Blue, bronze and pink markings show nearby coatings on terrain and Sable structures.
- Coatings persist across saves and follow the two endpoints during assembly and splits.
  Replacing an endpoint or separating a pair removes the joint.

### Changed

- Reinforced joints resist tension, bending, shear, impact propagation and detachment.
  Toughened glue offers extra impact resistance. Neither survival glue increases compression
  capacity or heals cracks. Creative glue protects both endpoints from True Impact damage.

## [0.7.0-delta] — 2027-01-02

### Added

- Operators can inspect the most heavily loaded joints with `/trueimpact stress joints [id]` or
  select one block with `/trueimpact stress joints <id> <x> <y> <z>` in local coordinates.
  Readings include the failure mode, contact area, equivalent demand and capacity, section load and moment.
- Added four tubes and two animated resins. Create supplies five recipes for crafting tubes,
  mixing both resins and filling the two survival variants. Creative Structural Glue has no recipe.
  Applying glue to structures is still in development.

### Changed

- Static loads now depend on the overlap, centroid and distribution of actual collision faces.
  Gaps carry no load. Sustained overload tracks the joint that is failing.
- Operator queries have an independent scan budget. They leave crack progression unchanged.

## [0.6.13-delta] — 2027-01-01

### Changed

- Hard impacts on dry blocks now eject a dense spray of one-pixel grains as larger fragments break down. The spray thins out near complete pulverization. Extreme impacts still leave only the layered dust cloud.
- Grains sample visible texels from the block, inherit motion at the break and shoot out along the contact normal. Air resistance slows the initial burst. They share the existing particle limits, collision handling and ground lifetime.

## [0.6.12-delta] — 2027-01-01

### Changed

- Dry solids can release a little dust on impact. A broken block sheds fewer large pieces and more dust as the received energy rises. Extreme breaks leave only a layered cloud. Wet blocks and liquids keep their own effects.
- Ordinary breaks of planks, logs and wooden building parts can shed up to three small puffs of sawdust. The active resource pack supplies the colour. Larger stone and concrete powder puffs use the existing pixel grid and particle budgets.

### Fixed

- Secondary stress fractures now use the energy spent at each break for visual feedback. Previously each piece reused the full initial impact.
- Solid fragments now draw from the bottom of their collision box during flight, bounces, sliding and settling. Their lower edge could briefly dip into the floor and pop back up. Tilted fragments still sink away at the end of their ground lifetime.

## [0.6.11-delta] — 2027-01-01

### Changed

- Breaking a single full cube nearby now scatters chips throughout a 4×4×4 grid. At default density with All particles, a healthy client gets 76–92 particles within 12 blocks. Most are fragments. Spark and splash budgets stay the same.
- Stone and brick shed powder more readily. Soil, sand, gravel, snow and concrete powder can shed up to six puffs on an ordinary break. High-speed impacts on loose ground also kick up denser dust.
- Single breaks share the configured burst limit with later impacts in the same tick or frame. Multi-block events, partial shapes, mining feedback and low particle settings keep their existing budgets.

## [0.6.10-delta] — 2027-01-01

### Changed

- Solid debris now slows its spin over five ticks as it settles. Each piece has a one-in-three chance of resting flat. The others keep a 12°–72° tilt on floors and sticky surfaces. A rebound off a hard wall no longer swaps in a random orientation for one tick.
- A vanilla chain breaks into separate blue-grey square links along its axis. Each link has a one-pixel break. Fast impacts can still produce sparks.

## [0.6.9-delta] — 2027-01-01

### Fixed

- After a support breaks, the server now checks whether Sable still has work queued. A finished scan could previously postpone the connectivity check forever, leaving pieces attached by an edge alone.

## [0.6.8-delta] — 2027-01-01

### Fixed

- Detached pieces now keep the starting position and rotation pivot that Sable records for each piece. This fixes a client interpolation error that could place a fragment far from its parent and make Sable skip collision checks during a rotating split.

## [0.6.7-delta] — 2027-01-01

### Added

- General server setting `failurePriority` selects normal crushing (`SHATTER`, default) or intact separation of overloaded Sable members where possible (`FRACTURE`).
- About a third of solid chips lie flat at floor and wall contacts. Other chips tilt at a random angle relative to the face.
- Solid fragments wait five seconds after settling before sinking or shrinking. Adjust `groundRestSeconds` in the client settings.
- Client settings `particleLimit` and `burstLimit` default to 16,384 live effects and 768 new effects per tick and frame for nearby collapses.

### Fixed

- Fast impacts sample up to 96 break positions on updated clients, keeping both structural and terrain effects visible. Older clients keep the existing packet format.
- Dirt plumes use nearby breaks and spread out from under the impact. A portion of moving chips rebounds off the loaded face.

## [0.6.6-delta] — 2027-01-01

### Fixed

- Repeated breaks no longer postpone the first connectivity check indefinitely. Busy Sable splits still retry after four ticks.
- 持续掉块不会反复推迟首次连通性复查。Sable 正在拆分时仍会等待 4 刻再试。

## [0.6.5-delta] — 2027-01-01

### Changed

- Route impact work through connected supports. Branches divide the pulse and merge at joints. Damping, fracture and returning waves are accounted for separately.
- Deduct the shared split-motion reserve before damage. Carry spin and tangential velocity into same-tick secondary splits. Single-block bodies keep the full crushing budget.
- Split one relative collision budget between both bodies. Check for disconnected islands after eight ticks and defer while Sable is still separating parts.
- 冲击沿连接传播，分叉分流、接头合流。断裂、阻尼和回波分别计量。
- 先扣除共享的分离动能预算，同刻二次分裂也继承旋转和切向速度。单块刚体保留完整的压碎预算。
- 两个刚体共享一次相对碰撞的能量。最近一次破坏后等待 8 刻复查分离，Sable 仍在处理时延后。

## [0.6.4-delta] — 2026-12-31

### Changed

- Carry residual linear and angular motion into separated bodies, accounting for velocity already applied by Sable.
- 分离的单块和整段结构继承部分平移和旋转运动，计算时扣除 Sable 已有速度。
- Recheck disconnected islands after native splitting. Exposed blocks can detach whole below the crush threshold. Matching blocks resist separation more strongly.
- 复查原生分离后仍然隔空相连的部分。未压碎的边缘方块可能整块脱落，同种方块之间的连接更牢。
- High-speed landings can break connected parts of a Sable structure away from the contact. Ground confinement, glass yield, load paths and continuous timber affect which parts survive. The server limits each shock to 420 breaks and skips oversized structures.
- Brick, slime, sculk, snow and sand have revised debris. Strong impacts can raise larger powder clouds. Sculk uses blue wisps again.
- 高速着地时，冲击沿相连的方块传递。土层围压、玻璃承载上限、支撑路径和原木轴向影响断裂位置。单次最多破坏 420 块，超大结构跳过这一步。
- 更新红砖、黏液、幽匿、雪和沙的碎屑。强撞击能扬起更大的粉尘，幽匿恢复蓝色微光。

## [0.6.3-delta] — 2026-12-31

### Changed

- Cherry petals now use five visible pixels on a 3 × 3 grid. Green leaves stay small.
- Full cubes scatter fragments from their whole volume. Shaped blocks, mining contact points and special cases such as cake retain their own placement rules.
- Sculk effects use the vanilla soul particle provider, with the existing wisp as a fallback. The cap remains two per packet.
- 樱花花瓣改为五个可见像素，保留小绿叶。完整方块从整个体积内散出碎屑，异形模型、挖掘接触点和蛋糕等特例保留各自的取样规则。幽匿优先调用原版灵魂粒子，每包最多两个。

## [0.6.2-delta] — 2026-12-31

### Changed

- Cherry leaves now shed petals and occasional green leaves instead of regularly spawning twigs. The client samples individual visible texels from the active leaf texture, retaining its colour variation and adapting to resource packs.
- 樱花树叶破碎时飘出深浅不同的花瓣和少量绿叶，取消固定出现的树枝。客户端从当前资源包的树叶贴图逐点取色，保留花叶的颜色和比例。

## [0.6.1-delta] — 2026-12-31

### Fixed

- Direct terrain hits now keep the striker's damage share separate from the kinetic energy available after breaking a wall. A single perforated layer no longer discards all energy above the excavation budget.
- Project rotated faces and their short sideways travel onto the actual terrain grid. Include the near shoulder of a tapered striker against brittle material. Charge overlapping cells once and require a clear sampled opening before restoring forward speed.
- Stop penetration at air gaps and keep grazing contacts from starting another drill along the wall. Hard backing, low-speed contacts, the speed cap and flat compression retain their safeguards.

## [0.6.0-delta] — 2026-12-31

### Particle milestone

- The 0.5 particle work is now the baseline for 0.6. Material fragments, sampled block shapes, dust, sparks, liquid films and local mining effects share the client particle controls. Existing 0.5.36 settings carry over.

### Fixed

- Transform hits on Sable structures into world space before checking camera distance. Mining chips follow the rotated face and inherit its point velocity.
- Apply `splashSpread` and `splashForce` to the scatter of rotary parts while keeping the motion of the shaft and the structure.

## [0.5.36-delta] — 2026-12-31

### Added

- Add a client configuration with six density presets, lifetime, spread, launch force, debris physics, local mining particles and per-block and per-mod style rules. Mining effects default to on and follow tool progress at the struck face.
- Infer unknown materials from synced crafting and stonecutting recipes, tags and sound types. Eight new neutral sprites take the block colour when there is no reliable match.
- Give cake five new sprites. Crumbs, sponge, cream and cherry pieces start on the remaining slices. Cream sticks briefly to walls, runs down and spreads on the floor. A lit candle cake emits one wisp. Retire the old icing and crumb sprites.
- Resolve the 510 entries left in the previous material audit. The tested registry covers 1,844 IDs, including technical blocks with explicit exclusions. Add 84 sprites for natural materials, masonry, machinery and levitite blend.
- Estimate occupied volume from baked block models at 16 cells per axis. Sample solid debris from the same geometry, including multipart fences, stairs, perforated panels, grates and open containers. Open faces use visible texels. Special renderers may use shape estimates.
- Send the physical state and orientation when a cover or rotation needs them. Older clients can receive the existing feedback packets.

### Changed

- Require a verified scrape or at least 10 blocks/s of normal approach on a confirmed impact for ferrous sparks. Carry that decision separately from damage energy and inherited velocity. Mixed iron fittings throw fewer sparks.
- Remove metal hoops from composters. Separate the slatted wood from the filled cavity and reserve bone meal for mature compost.
- Tint iron doors, trapdoors, bars and heavy pressure plate fragments from their own material and mix in vanilla chips. Keep the tangential speed cap on rotating pieces near the outer edge of a model.
- Redraw all 60 sand frames in five sizes with taller, overlapping clusters. Mix smaller native sizes into large clouds within the existing allowance. Retain the charge pattern of redstone dust. These visual changes leave damage and gravity unchanged.

## [0.5.35-delta] — 2026-12-31

### Added

- Fire breaks use 81 new pixel sprites. Two sizes of warm and soul-coloured wisps each run through 17 frames, cooling into smoke. Both charcoal palettes have five stages. Ash has three shapes. Bare fire emits only wisps and sparks.
- Campfires, torches, candles, lanterns, jack o'lanterns, furnace variants, Create burners, Aeronautics adjustable burners and Simulated portable engines select effects from the source state. The adjustable burner's signal uses the existing device packet.
- Impact removal checks the flame or floor torch above a broken support and observes wall torches released during the same update. A flame that continues burning does not emit a second burst.

### Changed

- Estimate occupied block volume before allocating fragment slots. Thin solids use smaller whole-pixel crops. Vanilla candles, torches, lanterns, campfires and fence posts have model-based estimates. Other shapes use the pre-break outline or collision shape, which can differ from the rendered model.
- A single candle allows at most two particles, including any wisp. A cluster of four allows five. Bare fire no longer plays a wool break sound or contributes to neighbouring rock dust.
- All effects share the existing client budget. The change leaves block damage, fluid simulation and normal mining unchanged.

## [0.5.34-delta] — 2026-12-31

### Added

- Device debris reads the state at the instant of a break. Examples include extended pistons, comparator output, loaded hoppers, open chests, active brewing stands and spinning Simulated engines. The server sends a small optional extension to the existing burst, with no inventory contents.
- Added 159 fragment sprites. The new selectors cover 166 redstone and control IDs, 319 utility IDs and 95 Simulated IDs in the reference registry. Variants share parts and some rules reuse existing sprites.

### Changed

- Broken redstone wire raises one or two small clouds from the line. Colour follows vanilla power levels 0–15. Larger clouds require several nearby redstone breaks and sufficient combined impact energy.
- Seats shed dyed threads, upholstery, stuffing and crops from the original top. Fabric tablecloths shed colour-matched thread. Planks, logs, wool and other solids keep a share of their own block texture.
- Wooden fences, gates and trapdoors use their own textures instead of a bright metal latch. Wooden splinters are less bright. Log twigs, pressure plates and buttons follow the wood species. Hot lava drops have orange-red edges and small gold highlights. Ground splashes darken into a crust before fading.

### Compatibility

- Update both sides for extra device state. Create and Simulated are optional. Clients without the new channel can keep using the previous packet formats.
- The Simulated velocity sensor uses its server target speed. Steering wheel fragments use the default spruce colour. The particle changes do not alter structural damage thresholds.

---

## [0.5.33-delta] — 2026-12-30

### Added
- Create machinery sheds distinct moving parts and casing fragments. Signed rotor and belt velocities combine with motion at the break. An optional packet carries the extra data only to compatible clients.
- Check Create pipe flow, local fluid storage and tank levels before spraying water, lava, honey or chocolate. Dry pipes stay dry even when waterlogged.
- Ore fragments combine mineral and host rock palettes, including both Create zinc ores and raw ore blocks.

### Changed
- Scale dust by material properties, impact energy and nearby fractures. Add 24 and 32 pixel rock dust animations alongside the original 8 and 16 pixel sets. The particle budget and structural damage thresholds are unchanged.

## [0.5.32-delta] — 2026-12-30

### Changed
- Combine a solid fragment's own friction and elasticity with the surface it hits. Ice allows continued sliding, blue ice carries chips farther and slime makes them bounce. Softer surfaces absorb more of the impact.
- Check for changing support, walls and ledges during a slide. Honey catches solid chips on all six faces and releases them if removed.

### Fixed
- Draw stuck fragments on the outside of honey's translucent shell and sample light from the exposed side. Keep their visible size if the block is removed during shrink.

## [0.5.31-delta] — 2026-12-30

### Added
- Add 33 sprites for mechanical parts, rubber, rope, wood and metal frames, copper, brass, alloys, cardboard, crystals, slime, honey, water and lava. The new material mappings cover 207 blocks in the tested registry, including a framed glass door and trapdoor that use existing shards.
- Draw temporary streaks for honey, slime, water and lava on vertical faces. Strong impacts on waterlogged blocks or near liquid surfaces can throw droplets. The droplets share the particle allowance. One-pixel water drops use the local biome colour. Honey is translucent. Cooled lava can fall from a wall as a solid chip or stay attached and fade. Wet fragments spread and fade on the ground. Slime bounces up to three times before melting.

### Changed
- Allow up to 24 particles for a nearby break and 72 per tick and frame on All at 90 FPS or higher. Share the allowance across sources. Decreased and Minimal retain their limits, and slow frames reduce emissions.
- Spread the local release impulse of belts, rope ends and springs over four ticks. Apply speed-dependent drag to tumbling pieces. Levitite drifts in zero gravity and slowly shrinks after 30 seconds. Refined gold now falls under full gravity.
- Use the source material and Sable's synced block properties to estimate air drag, bounce and friction. Use a darker cardboard palette.
- Match gear teeth, shaft pins, propeller blades and rope to their source materials. Empty pulleys and winches shed metal parts only. The server uses one existing flag bit to signal rope presence before removal. Damage thresholds and the packet layout are unchanged.

## [0.5.30-delta] — 2026-12-30

### Added
- Draw eight new fragment textures for gold, raw gold, sailcloth, balloon fabric and shaft pins.
- Give Create sails and Simulated symmetric sails torn corners and fabric strips. Aeronautics envelopes shed stitched patches, and encased shafts also shed metal pins. Sample the matching envelope for all 16 shaft colours because the default shaft particle icon is white.

### Changed
- Gold blocks shed curled strips and fluttering foil. Raw gold blocks throw heavier nuggets and grit. Both stop emitting hot iron sparks. The changes are client-side and use the existing particle budget.

## [0.5.29-delta] — 2026-12-30

### Changed
- Give diamond and emerald blocks separate hand-drawn facets and chips. Diamond fragments taper to a point. Emerald fragments have bevelled corners. Both use a light block tint to preserve the highlights.
- Show the main facet first, then two smaller chips when the particle budget allows. Keep the existing pixel scale, particle count and crystal motion. Amethyst, quartz, ores and item icons are unchanged.

## [0.5.28-delta] — 2026-12-30

### Added
- Add 264 original dust sprites. Loose materials use five sizes and stone uses only the two smallest. Each animation has twelve frames. Dirt clumps, sand spreads, gravel scatters, and all 16 concrete powders use their block colours. Heavy clouds roll and disperse more slowly than light sprays. On a stone break only about one in eight particles is a wisp of rock dust.
- Add 30 fragment sprites, including ten tiny leaf designs, bark, splinters, twigs, brick chips, yarn, glass shards and sparks. Foliage uses the local block tint and leaf texture. Different materials flutter, tumble or bounce.
- Split deepslate into plates, give cobblestone a stronger bounce, add bright-edged crystal shards and let sculk release small wisps. Stained glass and panes sample translucent texels by opacity. Light gray stays neutral. Wood no longer triggers large stone clouds.
- Give iron sparks a small glow and up to three afterimages along the last tick of travel. Their light fades over 24–32 ticks without changing block lighting.
- Let non-dust fragments finish falling and sink into the ground at staggered times. Check for removed support. After 30 seconds in the air they shrink away over 24 ticks.

### Changed
- Match the default 16-pixel block grid during flight, including small 2 × 2 crops from the vanilla block particle texture. Cap active non-dust fragments at 2,048. Keep the 12-source packet limit and shared 48 / 16 / 0 client allowances.
- Reserve room for ground breaks in a full packet. Start dust on the contact plane, skip submerged loose surfaces and combine nearby impacts into a wider front.
- Give iron blocks about 1.83 times the base break threshold of stone under normal terrain compression. Limit reaction work from a weaker floor.

### Fixed
- Apply the reaction force toward the support behind the striking face. Resolve contact materials at hole edges and avoid charging iron for a deeper layer before it strikes that layer.
- Use world lighting for airborne particles and surface light during burial. Sweep dust against collision shapes and hide obstructed large clouds near walls.

## [0.5.27-delta] — 2026-12-30

### Changed
- Reuse terrain contact records in first-hit order. Retain at most 32,768 reusable slots after a step and still process larger impacts in full.
- Reuse a completed floor scan buffer for compatible hulls within the same collision batch. Recognize the standard cube directly while retaining shape checks for custom blocks.
- Carry stress in the fracture queue and reuse a lookup cursor for repeated neighbour queries. Recheck each candidate before breaking it.
- Share gravity, camera position and sprite colour samples within one particle packet. Compute spray directions from a shared tangent basis per burst. Keep fragment inertia and particle budgets unchanged.
- Avoid allocating a return wrapper on each block replacement and remove a redundant options-screen mixin annotation.

### Tests
- Cover 40,000 terrain contacts, snapshot isolation, exact load ordering after buffer reuse, fracture traversal and seeded particle motion.

## [0.5.26-delta] — 2026-12-30

### Changed
- Skip redundant callbacks from ordinary blocks on moving plots. Keep the terrain callback that recovers simultaneous impacts when Rapier's shared contact list fills up.
- Use a separate plot collider cache with up to 256 states per physics pipeline. Reuse Sable's normal path for blocks with custom handlers, fluids, dynamic or offset shapes and uncertain plot boundaries.
- Handle passive contacts directly from the coordinates supplied by Sable. Reuse the neutral response and preserve motion and cancellation from other providers.
- Read final body velocities once per physics tick during normal play. Diagnostics and pending force experiments still receive intermediate snapshots.

### Tests
- Added a GameTest for repeated contacts, live driving-protection changes, surface motion and collision cancellation.

## [0.5.25-delta] — 2026-12-30

### Fixed
- Keep separate terrain contacts at large coordinates when driving protection is off. The previous coordinate key could merge adjacent blocks and change their energy shares.
- Scope Create assembly lookups to the current damage pass. An entity that changes its structure or reuses an ID can no longer inherit stale block positions or strength.

### Changed
- Wrap Sable's resolved block callback and honor its collision veto. Defer diagnostic reflection, reuse static shape classifications and skip low-speed sampling when driving protection allows it.
- Index aligned Sable plots and active bodies. Reuse bounded flat-impact work buffers, reuse loaded chunks during a scan and rank the affected cells without renormalizing the retained subset.
- Separate Create damage and material sampling from the main event handler. Consolidate legacy contact collection and skip empty damage queues.

## [0.5.24-delta] — 2026-12-30

### Added
- Block-textured impact debris inherits the moving contact's linear and angular velocity. Metal scrapes can spark, while stationary terrain contributes no inherited motion.
- Batch nearby effects per viewer and cap new particles by frame, tick, distance and the player's particle setting. Group impact sounds and suppress duplicate vanilla debris on TI breaks.

### Fixed
- Distribute level floor impacts over verified supporting faces, including separate rails and offset supports. Pair material strength in both directions and propagate fractures from each loaded cell.
- Recover missing hulls from verified voxel callbacks when the shared native contact list fills. Bound sampling and reserve terrain queue slots across strikers.
- Limit rotating impacts using contact inertia. Account for structural damage in penetration work, require an open path and preserve tangential velocity.
- Reduce allocations when collecting terrain contacts and looking up striker strength.

## [0.5.23-delta] — 2026-12-30

### Added
- Save terrain and Sable impact damage by dimension, section, body UUID and local block. Reapply game-time decay on load.
- Write dirty sections asynchronously and recover interrupted batches or corrupt snapshots from the world save.
- Show nearby players existing cracks on entry and send stage changes, clears and expiry refreshes using vanilla packets.
- Report damage sections, write activity and crack packets in `/trueimpact perf`.

### Fixed
- Moving a block to a split body transfers its damage instead of leaving a damaged air cell in the parent.
- Replacing a block clears old damage, including removal followed by placing the same type again.
- Clear visible cracks from the previous dimension on travel. Disabling diagnostics preserves accumulated impacts.

## [0.5.22-delta] — 2026-12-30

### Added
- Added an opt-in self-weight model for stationary Sable structures. Terrain contact, material strength, beam depth and support spacing affect where a structure can fail.
- Added read-only `/trueimpact stress [id]` and self-weight scan counters in `/trueimpact perf`.
- Added monitoring and damage controls under `advanced.stress`. Static damage requires both `enableStaticSelfStress` and `stressPlayerBuiltStructures`.
- Sustained overload creates a reversible crack. Adding support before failure releases static stress while preserving collision damage.

## [0.5.21-delta] — 2026-12-30

### Added
- Driving protection uses relative speed into the contact surface, including rotation. The default threshold is 2 m/s. Disable `general.enableDrivingProtection` to use the legacy detector.
- Added five gameplay presets alongside custom settings. Operators can inspect and switch them with `/trueimpact mode` and restore `general.gameplayMode` with `/trueimpact mode reset`.
- Added `/trueimpact perf` for server tick and damage processing times, queue counts and shear scans over the last 200 ticks.

### Fixed
- A fast single block that stops without a first contact callback now requires a collision shape at the impact before damage can apply.
- Protected Create impacts check the moving block shape. Nearby bearings, tracks and minecarts no longer qualify from proximity alone.
- World hit deduplication and feedback cooldowns distinguish dimensions. Expired particle cooldowns are reclaimed during travel.

## [0.5.20-delta] — 2026-12-30

### Added
- Impact damage now follows single-material covers from Create, Copycats+ and FramedBlocks.
- Experimental impact shear can break thin connections when a structure strikes terrain sideways. Set `advanced.damageMultipliers.enableImpactShear` to `true` to opt in.

### Fixed
- Changing a cover clears stale damage and crack overlays on the next hit.
- Pending impacts and accumulated structure damage are isolated by dimension.
- Sable now handles separation after fractures. Block drops require successful removal.
- Create item drains and millstones keep their contents during assembly without dropping extra items.

## [0.5.0-delta] — 2026-07-10

Config redesign: clearer section layout, single-hit vs. accumulation crack semantics, gate consistency
between the world-block and physics-structure damage paths.

### Changed
- Reordered `[总体]` config section: 方块破坏 → 裂纹积累 → 世界方块受损 → 物理结构受损 → 互相碰撞受损 → 掉落模式;
  moved `ENABLE_STRUCTURE_VS_STRUCTURE` into this section
- Renamed 裂纹贴图/`ENABLE_VANILLA_CRACK_OVERLAY` → 裂纹积累/`ENABLE_DAMAGE_ACCUMULATION`. When disabled, damage
  no longer accumulates across hits — a block breaks outright the instant a single hit reaches its threshold
- Fixed `ENABLE_WORLD_BLOCK_DAMAGE` to act as a true comprehensive gate for the world-block damage path
  (previously did not fully suppress cracking/breaking when disabled)
- Fixed `ENABLE_BLOCK_BREAKING` scope inconsistency between the world-block and physics-structure paths —
  now consistently only gates final destruction in both, matching accumulation/crack behavior otherwise
- Renamed `[高级.物理结构]` config section → `[高级.贯穿动力学]` (now exclusively holds penetration-dynamics fields)
- Removed dead config fields: `DYNAMIC_STRUCTURE_DAMAGES_PHYSICS_STRUCTURE`, `DYNAMIC_STRUCTURE_DAMAGES_WORLD_BLOCK`,
  `CONTRAPTION_DAMAGE_THRESHOLD_J`

### Added
- `SublevelDamageAccumulatorTest` (previously untested directly)
- Single-hit-mode unit test coverage for both `BlockDamageAccumulator` and `SublevelDamageAccumulator`

---

## [0.4.0-delta] — 2026-07-09

### Changed
- Stripped internal development-phase jargon ("Phase 3A/3C" etc.) from user-facing docs and config comments
- README rewritten as bilingual (English/Chinese) wiki-style documentation covering all config-exposed features
- Repository reorganized: legacy gamma branch archived as `gamma-legacy`, delta rewrite promoted to `main`

---

## [0.3.9-delta] — 2026-07-09

Squashed commit covering the full delta-rewrite arc from Phase 1D through 3C (multiple prior development
sessions, condensed into one commit during the gamma→delta branch reorganization).

### Added
- Vanilla-hardness-derived damage threshold formula
- `ConfinementFactor` — structural confinement / contextual strength for embedded world blocks (D-3)
- Sublevel stress accumulation and penetration dynamics (deep terrain punch-through with velocity
  re-injection into the surviving rigid body)
- Structure-vs-structure mutual impact damage (active-vs-active, Newton's-third-law directionality)
- Create contraption impact interactions: anchor damage/destruction, anchor crack accumulation, train
  derailment, minecart-contraption destruction

### Fixed
- Dedicated-server crash on impact processing (GitHub issue #3, `hooks.rs:240`) — wrapped
  `DiagnosticContactCaptureMixin.TI$doProcess` in a try/catch so a single bad impact-processing exception
  can no longer bring down the server

---

## [0.4.9-phase1c] — 2026-06-12

Gate 1C (automated): Phase 1C damage calculation diagnostics. All outputs diagnostic-only.
DamageResolver remains NONE throughout. No block damage in any 0.4.x build.

### Key Phase 1C conclusions

- **forceAmountRaw retired as canonical** (T-8 audit, 0.4.4): `E_current = J^2/(2mEff)` is ~1000x
  larger than measured `kDelta`. Root cause: `forceAmountRaw` is a Sable solver/contact diagnostic
  with unresolved JNI units, not a physical impulse. Retained as `[TI capture T8-audit]` reference
  diagnostic only. Must NOT enter any damage formula.
- **Velocity-derived kImpact selected as canonical**: `kineticImpactEnergyJ = abs(kBefore - kAfter)`
  where `kBefore`/`kAfter` are tick-start PRE_STEP and last-substep POST_STEP relative kinetic
  energies. Uses `abs()` not `max(0,...)`: Rapier spring model + gravity makes `kAfter > kBefore`
  in genuine impacts.
- **kBand calibration labels** (0.4.6/0.4.7): TOUCH[0,1) / LIGHT[1,5) / MEDIUM[5,20) / HEAVY[20,80) /
  SEVERE[>=80]. Display-only; never enter formula. Calibrated from observed data
  (0.016->TOUCH, 13.9->MEDIUM, 156->SEVERE). SEVERE boundary raised from 50 to 80 in 0.4.7.
- **T-9 diagnostic infrastructure** (0.4.8): `MaterialThresholdProfile` in `damage/` (no Minecraft
  imports; R11 safe). Material classes: SOFT_SOIL/WOOD/STONE/METAL/HIGH_STRENGTH/GENERIC. Threshold
  values (5/20/50/120/300) are calibration targets; manual T-9 sessions required to finalize.
- **Capture gate performance fix** (0.4.9 P0): `SableImpactCapture.captureGate` volatile boolean.
  When `DiagnosticConfig.ENABLED=false`, both the contact loop and `SableEventBridge.onPostStep()`
  sub-level loop are skipped. Phase 1C only -- marked for removal in Phase 2.
- **Colored status output** (0.4.9 P1): `/trueimpact debug status` uses per-line ChatFormatting
  colors (AQUA capture, GOLD impact, LIGHT_PURPLE canonical/T8, RED threshold exceedance, DARK_GRAY paused).

### Added
- `physics/ImpactMetrics` -- 28-field data record: solver diagnostic, velocity-derived canonical,
  T-8 velocity flags/kinetic, unit audit, T-6 UC, threshold comparison
- `SableImpactCapture.computeMetrics()` -- ImpactMetrics computation per active-vs-active record
- `SableImpactCapture` T-8 rolling stats: 32-entry circular window, min/max/avg/p50;
  fixed circular buffer index arithmetic (bug: stale values caused avg>max when window not full)
- `command/KImpactBand` -- kBand label logic, no Minecraft imports (extracted from DiagnosticCommand
  to avoid `NoClassDefFoundError` when unit tests load `DiagnosticCommand`)
- `damage/MaterialThresholdProfile` -- T-9 material class thresholds; `wouldExceed(double, MaterialClass)`
- `SableImpactCapture.captureGate` -- Phase 1C performance gate (volatile boolean, R13-safe)
- 18 KImpactBandTest + 34 MaterialThresholdProfileTest + 13+ new SableImpactCaptureTest cases

### Architecture constraints preserved
- `DamageResolver.resolve()` always returns NONE (test-verified)
- `contactCount` not used in any formula (diagnostic metadata only)
- `impulseAlongNormalJ` not primary input (T-6 unconfirmed)
- ArchUnit R9/R11/R13 all 0 violations
- All string literals and comments ASCII-only

---

## [0.3.6-phase1b] — 2026-06-10

Gate 1B: Phase 1B damage pipeline skeleton implemented and verified in-game.

### Added
- `physics/` package: `ImpactRecord` (immutable data contract), `ContactType` enum
  (ACTIVE_IMPACT / ACTIVE_SUSTAINED; active-vs-active only)
- `damage/DamageResolver` skeleton -- always returns `DamageEvent.NONE`
- `sable/SableImpactCapture` -- contact pipeline: raw contacts -> ImpactRecord assembly
  (mEff, J = forceAmountRaw * substepDt, contactCount, contactType classification)
- `sable/SableEventBridge.onPostStep()` -- per-substep body snapshot rebuild (`lastPostSnaps`)
- ArchUnit R9 (physics/ no TI internal deps), R11 (damage/ no diagnostic/observation deps),
  R13 (SableImpactCapture no DiagnosticConfig dep) -- all enforced at build time
- `/trueimpact debug status` lines: `[TI capture]`, `[TI capture last-hit]`
- 25+ new unit tests: SableImpactCaptureTest, DamageResolverTest

### Safety verified
- DamageResolver returns NONE for all inputs (test-verified)
- Capture pipeline independent of all diagnostic flags (ArchUnit R13)
- World-vs-active and unknown body-pair types discarded at capture layer
- In-game (2026-06-10, 0.3.6-phase1b): active-vs-active collision detected; zero block breaks

---

## [0.2.0-sable-study] — 2026-06-06

Gate 1A: Phase 1A documentation and diagnostic experiments implemented.
Git commit: (see below)

### Added
- Sable `compileOnly` dependency (`sable-common-1.21.1:1.2.2`, `sable-companion-common-1.21.1:1.6.0`)
- `true_impact.mixins.json` — mixin configuration for 3 observation mixins
- `observation/` package: `BodySnapshot`, `RawContactRecord`, `SnapshotPhase`, `BodyType`,
  `DiagnosticConfig`, `GlobalRateLimiter` — all pure Java, no Sable API, no client-class refs
- `diagnostic/` package: `ExperimentLog`, `ContactLogger`, `T4ApplyForceExperiment`
- `sable/` package: `SableBodyReader`, `SableEventBridge`, `SableT4Command`
  (only loaded when Sable present — optional-dependency pattern)
- `mixin/DiagnosticPhysicsStepMixin` — PRE/POST body snapshot capture via mixin on SubLevelPhysicsSystem
- `mixin/DiagnosticCallbackWrapperMixin` — T-1/T-2 callback thread + coord observation
- `mixin/DiagnosticContactCaptureMixin` — T-3/T-5/T-6 raw contact array capture
- `command/DiagnosticCommand` — `/trueimpact debug` and `/trueimpact experiment t4` commands
- 4 documentation files: `docs/sable-integration-study.md`, `docs/coordinate-systems.md`,
  `docs/physics-invariants.md`, `docs/phase-1-observation-proposal.md`
- 19 new tests (total 39): BodySnapshotTest (4), GlobalRateLimiterTest (5), RawContactRecordTest (6),
  FoundationArchTest extended to 8 (added Phase 1A arch rules)

### Safety verified
- No-Sable runServer: mixin targets not found → graceful WARN, not crash
- All diagnostics default OFF; no production behavior changes
- `observation/diagnostic` packages verified by ArchUnit to not depend on future `damage/`
- `GlobalRateLimiter` hard limits enforced unconditionally (tests prove no exceptions)

---

## [0.1.0-foundation] — 2026-06-05

Gate 0 passed. Verified: build, 20 tests, server loads clean.  
Git commit: `82bdddd`

### Added
- NeoForge 1.21.1 / Java 21 project scaffold (package `io.github.omegau371.trueimpact`)
- `src/main/templates-java/TrueImpactVersion.java` — auto-generated from `gradle.properties`;
  `mod_version` is the single source of truth, no hardcoded version constant in production code
- `platform/DistInfo` — dist detection, Sable presence, mod version lookup;
  no client-only class references, safe on dedicated server
- `command/StatusCommand` — `/trueimpact status` reads TI version from live `ModContainer`
- `TrueImpactMod` — `@Mod` entry point, NeoForge event bus wiring
- Sources JAR via `java.withSourcesJar()`
- JAR `MANIFEST.MF` embeds `TI-Project-Line: rewrite2` for deploy safety identification
- Gradle `deploy` task:
  - Selects main JAR by explicit name `${mod_id}-${mod_version}.jar` (no `listFiles()[0]`)
  - Deletes only JARs with `TI-Project-Line: rewrite2` manifest attribute
  - Never touches legacy v1.x JARs, Sable, Create, or other mods
  - Never copies `-sources` or `-javadoc` JARs to mods directories
- 20 tests (all pass):
  - 4 ArchUnit: layer-boundary rules (platform↛command, no client-class refs)
  - 12 DeployFilter: safety assertions covering legacy JARs, third-party mods, corrupt files
  - 4 Unit: MOD_ID and VERSION constant format validation
- Git repository initialized with initial commit
- Documentation: README, CLAUDE.md, docs/architecture.md, docs/rewrite-roadmap.md, docs/acceptance-gates.md
