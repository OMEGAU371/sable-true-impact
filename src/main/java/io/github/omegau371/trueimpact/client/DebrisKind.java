package io.github.omegau371.trueimpact.client;

import java.util.Locale;

/** Small, purely visual fragments. Motion coefficients apply after inheriting the source velocity. */
enum DebrisKind {
   //         relative weight per area, drag   bounce spin  base rest time after landing (ticks)
   BRICK(      1.15, 0.98, 0.14, 0.17F, 18),
   RUBBLE(     1.00, 0.96, 0.23, 0.25F, 14),
   LEAF(       0.19, 0.942, 0.11F),
   LEAF_BIRCH( 0.14, 0.940, 0.14F),
   LEAF_SPRUCE(0.36, 0.955, 0.21F),
   LEAF_CHERRY(0.10, 0.938, 0.09F),
   LEAF_JUNGLE(0.28, 0.944, 0.08F),
   LEAF_ACACIA(0.22, 0.946, 0.18F),
   LEAF_DARK_OAK(0.26, 0.945, 0.10F),
   LEAF_MANGROVE(0.25, 0.946, 0.13F),
   LEAF_AZALEA(0.16, 0.940, 0.16F),
   LEAF_FLOWERING(0.18, 0.941, 0.12F),
   TWIG(       0.76, 0.96, 0.20, 0.26F, 19),
   SPLINTER(   0.62, 0.92, 0.23, 0.29F, 18),
   BARK(       0.53, 0.91, 0.15, 0.18F, 22),
   FIBRE(      0.15, 0.84, 0.00, 0.15F, 31),
   YARN(       0.65, 0.94, 0.34, 0.24F, 22),
   SHARD(      0.98, 0.97, 0.31, 0.41F, 13),
   SLIVER(     0.78, 0.95, 0.21, 0.51F, 10),
   SLATE(      0.94, 0.93, 0.12, 0.34F, 17),
   PEBBLE(     1.17, 0.98, 0.36, 0.21F, 20),
   CRYSTAL(    0.86, 0.96, 0.28, 0.46F, 19),
   DIAMOND(CRYSTAL),
   DIAMOND_CHIP(CRYSTAL),
   EMERALD(CRYSTAL),
   EMERALD_CHIP(CRYSTAL),
   GOLD_CURL(  1.00, 0.97, 0.09, 0.36F, 22),
   GOLD_FLAKE( 1.00, 0.95, 0.02, 0.27F, 25),
   GOLD_NUGGET(1.24, 0.98, 0.16, 0.22F, 18),
   GOLD_GRIT(  0.91, 0.96, 0.21, 0.34F, 16),
   SAIL_CORNER(0.25, 0.88, 0.00, 0.12F, 27),
   CANVAS_STRIP(0.18, 0.85, 0.00, 0.19F, 24),
   ENVELOPE_PATCH(0.22, 0.87, 0.00, 0.10F, 28),
   SHAFT_PIN(  1.09, 0.98, 0.37, 0.42F, 15),
   WOOD_BLADE(     0.51, 0.94, 0.13, 0.26F, 18),
   WOOD_SLIVER(    0.42, 0.91, 0.11, 0.31F, 19),
   BLADE_EDGE(     0.81, 0.96, 0.26, 0.40F, 15),
   BRASS_TIP(      0.75, 0.95, 0.19, 0.33F, 17),
   GEAR_TOOTH(     0.86, 0.95, 0.31, 0.28F, 17),
   BUSHING(        1.13, 0.98, 0.31, 0.35F, 15),
   STEEL_CHIP(     0.92, 0.97, 0.26, 0.39F, 13),
   RUBBER_STRIP(   0.49, 0.90, 0.28, 0.26F, 22),
   CORD_END(       0.57, 0.91, 0.10, 0.28F, 26),
   CORD_FIBRE(     0.23, 0.86, 0.00, 0.19F, 24),
   CHAIN_LINK(     1.14, 0.98, 0.28, 0.38F, 16),
   SPRING_COIL(    0.65, 0.97, 0.52, 0.49F, 17),
   FRAME_JOINT(    0.88, 0.95, 0.22, 0.29F, 17),
   COPPER_CURL(    0.70, 0.95, 0.16, 0.29F, 20),
   COPPER_CHIP(    0.61, 0.94, 0.12, 0.42F, 19),
   BRASS_SWARF(    0.76, 0.95, 0.19, 0.42F, 17),
   ALLOY_CHIP(     1.03, 0.98, 0.25, 0.37F, 16),
   CORRUGATION(    0.31, 0.89, 0.00, 0.16F, 27),
   CARD_FLAP(      0.24, 0.86, 0.00, 0.14F, 26),
   ROSE_POINT(     0.84, 0.96, 0.25, 0.37F, 19),
   ROSE_CHIP(      0.66, 0.94, 0.21, 0.40F, 17),
   LEVITITE_TIP(   0.00, 0.92, 0.11, 0.19F, 23),
   PEARL_TIP(      0.00, 0.93, 0.11, 0.15F, 22),
   LIFT_CHIP(      0.00, 0.91, 0.08, 0.26F, 21),
   GEL_CUBE(       0.69, 0.94, 0.57, 0.15F, 20),
   GEL_BIT(        0.55, 0.93, 0.55, 0.22F, 18),
   HONEY_DROP(     0.76, 0.93, 0.00, 0.08F, 31),
   HONEY_BEAD(     0.67, 0.92, 0.00, 0.12F, 29),
   WATER_DROP(     0.84, 0.94, 0.00, 0.11F, 9),
   WINCH_RIM(      1.10, 0.97, 0.23, 0.31F, 16),
   LAVA_DROP(      0.96, 0.96, 0.00, 0.12F, 25),
   LAVA_BEAD(      0.78, 0.95, 0.00, 0.14F, 20),
   LAVA_CRUST(     1.00, 0.97, 0.19, 0.22F, 17),
   SCULK_CHIP(0.53, 0.91, 0.10, 0.18F, 17),
   SOUL(       0.20, 0.88, 0.00, 0.01F, 13),
   FLINT(      1.08, 0.97, 0.18, 0.23F, 15),
   SHAVING(    0.92, 0.97, 0.38, 0.39F, 16),
   STRAW(      0.31, 0.89, 0.02, 0.24F, 26),
   CERAMIC(    1.00, 0.97, 0.24, 0.37F, 15),
   PAPER(      0.21, 0.86, 0.00, 0.13F, 28),
   SPARK(      0.89, 0.94, 0.32, 0.20F, 6),
   DRILL_FLUTE(STEEL_CHIP),
   DRILL_TIP(SHAFT_PIN),
   ANDESITE_RIVET(BUSHING),
   SAW_TOOTH(BLADE_EDGE),
   SAW_ARC(STEEL_CHIP),
   FAN_VANE(BLADE_EDGE),
   CRUSHER_RIM(SHAFT_PIN),
   GRINDSTONE(PEBBLE),
   WHISK(SPRING_COIL),
   PRESS_DIE(SHAFT_PIN),
   BRASS_FINGER(BRASS_TIP),
   HINGE_PIN(SHAFT_PIN),
   BRASS_BEZEL(BRASS_TIP),
   PISTON_COLLAR(BUSHING),
   RACK_TOOTH(STEEL_CHIP),
   PADDLE(WOOD_BLADE),
   FLYWHEEL_RIM(SHAFT_PIN),
   BEARING_RACE(BUSHING),
   MOTOR_PLATE(STEEL_CHIP),
   VALVE_ARC(COPPER_CURL),
   DIAL_NEEDLE(STEEL_CHIP),
   WHEEL_FLANGE(SHAFT_PIN),
   BURNER_BAR(STEEL_CHIP),
   PIPE_LIP(COPPER_CURL),
   COPPER_SEAM(COPPER_CHIP),
   VALVE_GATE(COPPER_CHIP),
   IMPELLER(BLADE_EDGE),
   TANK_RIVET(BUSHING),
   HOSE_END(RUBBER_STRIP),
   DRAIN_GRATE(STEEL_CHIP),
   SPOUT_TIP(COPPER_CHIP),
   BASIN_LIP(STEEL_CHIP),
   WHISTLE_LIP(BRASS_TIP),
   CHOCOLATE_DROP(HONEY_DROP),
   STONE_CHIP(FLINT),
   SHALE_CHIP(SLATE),
   NETHERRACK_CHIP(RUBBLE),
   BLACKSTONE_CHIP(PEBBLE),
   COAL_CHUNK(0.73, 0.95, 0.13, 0.31F, 15),
   IRON_NODULE(PEBBLE),
   IRON_GRIT(RUBBLE),
   COPPER_NODULE(PEBBLE),
   COPPER_GRIT(RUBBLE),
   ZINC_NODULE(PEBBLE),
   ZINC_GRIT(RUBBLE),
   LAPIS_CHIP(CRYSTAL),
   REDSTONE_CHIP(CRYSTAL),
   QUARTZ_POINT(CRYSTAL),
   ANCIENT_PLATE(GOLD_NUGGET),
   ANCIENT_CHIP(GOLD_GRIT),
   FLAKE(      0.18, 0.945, 0.00, 0.08F, 30),
   RED_WIRE(FIBRE),
   RED_GRAIN(FLINT),
   RED_WARM(FIBRE),
   RED_LIVE(FIBRE),
   RED_MOTE(FLINT),
   RED_TORCH(TWIG),
   RED_CAP(TWIG),
   RED_WAFER(CERAMIC),
   RED_LOCK(STEEL_CHIP),
   RED_LEVER(SHAFT_PIN),
   RED_CONTACT(STEEL_CHIP),
   RED_STRIKER(SHAFT_PIN),
   RED_HOOK(CHAIN_LINK),
   RED_NOZZLE(BUSHING),
   RED_HOPPER(STEEL_CHIP),
   RED_PISTON_ROD(SHAFT_PIN),
   RED_PISTON_PAD(WOOD_BLADE),
   RED_RAIL_CLIP(STEEL_CHIP),
   RED_LENS(SHARD),
   RED_SOLAR(SLIVER),
   RED_LAMP(SHARD),
   RED_AMBER(SHARD),
   RED_FILAMENT(STEEL_CHIP),
   RED_ARC(FIBRE),
   RED_TARGET(STRAW),
   RED_FUSE(CORD_END),
   RED_WRAP(PAPER),
   RED_SPEAKER(WOOD_BLADE),
   RED_DISC(SLIVER),
   RED_NEEDLE(STEEL_CHIP),
   RED_VIBRATION(FIBRE),
   RED_TENDRIL(TWIG),
   RED_ECHO(FIBRE),
   RED_COIL(COPPER_CURL),
   RED_TUBE(SHARD),
   RED_AERIAL(SHAFT_PIN),
   RED_FLAP(CARD_FLAP),
   RED_LATCH(HINGE_PIN),
   RED_LOCKPLATE(STEEL_CHIP),
   RED_DIODE(CRYSTAL),
   RED_GLASS_LIT(SHARD),
   RED_COPPER_PIN(STEEL_CHIP),
   UTIL_SHULKER(CERAMIC),
   UTIL_LINEN(FIBRE),
   UTIL_WAX(GEL_BIT),
   UTIL_ENAMEL(STEEL_CHIP),
   UTIL_CANVAS(CANVAS_STRIP),
   UTIL_LATCH(SHAFT_PIN),
   UTIL_TRAP_LATCH(SHAFT_PIN),
   UTIL_LID(WOOD_SLIVER),
   UTIL_HINGE(HINGE_PIN),
   UTIL_HOOP(BUSHING),
   UTIL_STAVE(WOOD_SLIVER),
   UTIL_END_LATCH(HINGE_PIN),
   UTIL_END_CHIP(SLATE),
   UTIL_MOTE(FLAKE),
   UTIL_OBSIDIAN(PEBBLE),
   UTIL_SHELL_RIB(CERAMIC),
   UTIL_GRID(WOOD_SLIVER),
   UTIL_TOOL(SHAFT_PIN),
   UTIL_BOOK(BARK),
   UTIL_PAGE(PAPER),
   UTIL_MAP(PAPER),
   UTIL_QUILL(FIBRE),
   UTIL_SHUTTLE(WOOD_SLIVER),
   UTIL_THREAD(FIBRE),
   UTIL_RUNE(PAPER),
   UTIL_BLADE(BLADE_EDGE),
   UTIL_ANVIL(SHAFT_PIN),
   UTIL_SCALE(STEEL_CHIP),
   UTIL_FIREBRICK(PEBBLE),
   UTIL_GRATE(STEEL_CHIP),
   UTIL_CHAR(COAL_CHUNK),
   UTIL_CINDER(STRAW),
   UTIL_SOUL_CINDER(STRAW),
   UTIL_BELL_RIM(GOLD_NUGGET),
   UTIL_CLAPPER(SHAFT_PIN),
   UTIL_GLINT(FLAKE),
   UTIL_VIAL(SHARD),
   UTIL_ROD(BRASS_TIP),
   UTIL_BUBBLE(FLAKE),
   UTIL_RIM(BUSHING),
   UTIL_FOOT(SHAFT_PIN),
   UTIL_SNOW(FLAKE),
   UTIL_COMPOST(BARK),
   UTIL_MEAL(FLAKE),
   UTIL_COMB(BARK),
   UTIL_CAGE(STEEL_CHIP),
   UTIL_LOCK(BUSHING),
   UTIL_CHARGE(CRYSTAL),
   UTIL_CORE(GOLD_NUGGET),
   UTIL_PRISM(SHARD),
   UTIL_STAR(CRYSTAL),
   UTIL_PEARL(CRYSTAL),
   UTIL_NAUTILUS(CERAMIC),
   UTIL_WICK(TWIG),
   UTIL_LANTERN(BUSHING),
   UTIL_LAMP(SHARD),
   UTIL_SOUL_LAMP(SHARD),
   UTIL_GLOW(CRYSTAL),
   UTIL_END_ROD(SLIVER),
   UTIL_SPORE(FLAKE),
   UTIL_PEARLY(SHARD),
   UTIL_VERDANT(SHARD),
   UTIL_OCHRE(SHARD),
   UTIL_LICHEN(BARK),
   UTIL_PICKLE(BARK),
   UTIL_RIND(BARK),
   UTIL_RUNG(WOOD_SLIVER),
   UTIL_BAMBOO(WOOD_SLIVER),
   UTIL_TIE(CORD_END),
   UTIL_CLAY(CERAMIC),
   UTIL_FLUFF(FIBRE),
   CAKE_CRUMB( 0.65, 0.87, 0.11, 0.26F, 16),
   CAKE_CHUNK( 0.96, 0.94, 0.12, 0.19F, 24),
   CAKE_CHERRY(0.93, 0.95, 0.21, 0.18F, 21),
   CAKE_CREAM( 0.82, 0.91, 0.00, 0.07F, 41),
   CAKE_BEAD(  0.73, 0.89, 0.00, 0.10F, 34),
   UTIL_CLIP(STEEL_CHIP),
   UTIL_DRAWER(BUSHING),
   UTIL_MAIL_SLOT(BUSHING),
   UTIL_TICKET(PAPER),
   UTIL_BLUEPRINT(PAPER),
   UTIL_XP(CRYSTAL),
   SIM_DIAL(BRASS_TIP),
   SIM_GYRO(BRASS_TIP),
   SIM_VANE(BLADE_EDGE),
   SIM_CLUTCH(GEAR_TOOTH),
   SIM_AUGER(STEEL_CHIP),
   SIM_AUGER_TOOTH(SHAFT_PIN),
   SIM_SHIFT(SHAFT_PIN),
   SIM_LINK(COPPER_CHIP),
   SIM_DOCK(BUSHING),
   SIM_CATCH(BUSHING),
   SIM_GRIP(RUBBER_STRIP),
   SIM_IRON_GRIP(SHAFT_PIN),
   SIM_COPPER_GRIP(COPPER_CHIP),
   SIM_PLATE(STEEL_CHIP),
   SIM_CASE(STEEL_CHIP),
   SIM_PISTON(SHAFT_PIN),
   SIM_EMBER(COPPER_CHIP),
   SIM_BLUE_EMBER(COPPER_CHIP),
   SIM_SAIL_HEM(SAIL_CORNER),
   SIM_LENS(SHARD),
   SIM_LASER(SLIVER),
   SIM_KEY(RUBBER_STRIP),
   SIM_GLUE(GEL_BIT),
   SIM_COMPASS(BRASS_BEZEL),
   SIM_LATCH(STEEL_CHIP),
   SIM_DIODE(SLIVER),
   SIM_LIVE_DIODE(SLIVER),
   SIM_WINDING(COPPER_CURL),
   SIM_MAGNET(BUSHING),
   SIM_RING(CHAIN_LINK),
   SIM_STRAND(CORD_FIBRE),
   SIM_DRUM(WINCH_RIM),
   SIM_SMALL_COIL(SPRING_COIL),
   SIM_WIDE_COIL(SPRING_COIL),
   SIM_WHEEL(WOOD_SLIVER),
   SIM_SWIVEL(BEARING_RACE),
   SIM_THROTTLE(HINGE_PIN),
   // Vegetation, coral, porous blocks, heads and shells.
   NAT_BLADE(0.15, 0.86, 0.01, 0.18F, 22),
   NAT_FROND(0.21, 0.87, 0.03, 0.15F, 24),
   NAT_LEAFLET(0.16, 0.87, 0.02, 0.12F, 23),
   NAT_CURL(0.22, 0.89, 0.03, 0.17F, 25),
   NAT_PETAL(0.09, 0.85, 0.00, 0.09F, 25),
   NAT_BELL(0.12, 0.85, 0.00, 0.11F, 25),
   NAT_TWIG(0.64, 0.93, 0.17, 0.24F, 19),
   NAT_ROOT(0.53, 0.91, 0.08, 0.19F, 17),
   NAT_RUSH(0.42, 0.92, 0.10, 0.18F, 20),
   NAT_PRICKLE(0.54, 0.93, 0.16, 0.26F, 16),
   NAT_MOSS(0.23, 0.88, 0.01, 0.19F, 22),
   NAT_CAP(0.47, 0.92, 0.07, 0.23F, 18),
   NAT_GILL(0.28, 0.88, 0.03, 0.25F, 21),
   NAT_SPORE(0.08, 0.84, 0.02, 0.09F, 18),
   NAT_BERRY(0.91, 0.96, 0.34, 0.32F, 21),
   NAT_GRAIN(0.59, 0.93, 0.27, 0.33F, 19),
   NAT_STRAW(0.25, 0.90, 0.02, 0.25F, 22),
   NAT_BEAN(0.84, 0.96, 0.27, 0.26F, 16),
   NAT_CARROT(0.79, 0.93, 0.14, 0.23F, 20),
   NAT_BEET(0.86, 0.94, 0.11, 0.25F, 18),
   NAT_TUBER(0.90, 0.93, 0.16, 0.19F, 18),
   NAT_RIND(0.54, 0.91, 0.07, 0.24F, 17),
   NAT_SEED(0.58, 0.95, 0.25, 0.32F, 20),
   NAT_PULP(0.78, 0.92, 0.06, 0.17F, 16),
   NAT_REEF(1.01, 0.96, 0.24, 0.23F, 15),
   NAT_FAN(0.44, 0.91, 0.12, 0.25F, 21),
   NAT_POLYP(0.58, 0.93, 0.11, 0.28F, 18),
   NAT_CORAL(1.02, 0.96, 0.21, 0.26F, 17),
   NAT_BONE(0.90, 0.95, 0.27, 0.26F, 20),
   NAT_SILK(0.07, 0.83, 0.00, 0.13F, 29),
   NAT_PORE(0.26, 0.89, 0.23, 0.19F, 22),
   NAT_DAMP(0.77, 0.93, 0.06, 0.17F, 20),
   NAT_SHELL(0.61, 0.93, 0.17, 0.30F, 18),
   NAT_CRACK(0.45, 0.91, 0.13, 0.28F, 16),
   NAT_SPAWN(0.62, 0.92, 0.09, 0.20F, 15),
   NAT_SCALE(0.67, 0.94, 0.16, 0.29F, 18),
   NAT_PLATE(0.97, 0.96, 0.18, 0.23F, 17),
   NAT_HORN(0.86, 0.95, 0.22, 0.28F, 19),
   MAS_BROKEN(RUBBLE),
   MAS_PRESSED(RUBBLE),
   MAS_FACET(FLINT),
   MAS_TILE(SLATE),
   MAS_RIB(SLATE),
   MAS_PLATE(SLATE),
   MAS_PUMICE(0.67, 0.96, 0.15, 0.31F, 15),
   MAS_FISSURE(FLINT),
   MAS_CLEAVAGE(CRYSTAL),
   MAS_PRISM(CRYSTAL),
   MAS_GLINT(CRYSTAL),
   MAS_SPIRE(FLINT),
   MAS_MOLTEN(FLINT),
   MAS_TEAR(CRYSTAL),
   MAS_SAND(0.37, 0.91, 0.05, 0.24F, 9),
   MAS_FINES(0.24, 0.86, 0.03, 0.22F, 10),
   MAS_CLOD(0.85, 0.94, 0.05, 0.27F, 11),
   MAS_CLAY(0.99, 0.96, 0.04, 0.21F, 13),
   MAS_MUD(1.07, 0.95, 0.01, 0.25F, 12),
   MAS_ROOT(0.51, 0.90, 0.04, 0.31F, 16),
   MAS_TURF(0.39, 0.89, 0.04, 0.21F, 16),
   MAS_REED(SPLINTER),
   MAS_NODE(BARK),
   // Structural frames, airship fixtures and vehicle parts.
   HW_PIN(0.97, 0.96, 0.29, 0.39F, 16),
   HW_ANGLE(1.07, 0.97, 0.24, 0.27F, 17),
   HW_BAR(1.03, 0.97, 0.19, 0.26F, 15),
   HW_WEB(0.79, 0.94, 0.16, 0.26F, 18),
   HW_RIVET(0.94, 0.96, 0.32, 0.41F, 16),
   HW_TIMBER(0.47, 0.92, 0.15, 0.27F, 18),
   HW_PEG(0.68, 0.93, 0.20, 0.32F, 16),
   HW_INLAY(0.48, 0.91, 0.09, 0.23F, 18),
   HW_RUST(0.35, 0.92, 0.08, 0.28F, 15),
   HW_STRIP(0.61, 0.93, 0.16, 0.28F, 17),
   HW_TAB(0.57, 0.91, 0.14, 0.18F, 20),
   HW_GRATE(0.90, 0.96, 0.20, 0.35F, 16),
   HW_JET(1.13, 0.96, 0.24, 0.26F, 15),
   HW_INDICATOR(0.46, 0.92, 0.07, 0.33F, 17),
   HW_BARREL(1.04, 0.96, 0.22, 0.23F, 19),
   HW_BELLOWS(0.58, 0.91, 0.23, 0.30F, 14),
   HW_VENT(0.81, 0.94, 0.26, 0.31F, 18),
   HW_RACE(1.08, 0.97, 0.22, 0.35F, 18),
   HW_TOOTH(1.18, 0.98, 0.27, 0.38F, 18),
   HW_TREAD(0.89, 0.96, 0.21, 0.32F, 17),
   HW_COIL(0.80, 0.95, 0.47, 0.36F, 19),
   HW_YOKE(1.04, 0.96, 0.24, 0.29F, 15),
   GENERIC_1(0.53, 0.92, 0.15, 0.28F, 15),
   GENERIC_2(0.91, 0.96, 0.19, 0.24F, 19),
   GENERIC_3(0.86, 0.95, 0.21, 0.26F, 17),
   GENERIC_4(0.42, 0.91, 0.14, 0.32F, 16),
   GENERIC_5(0.77, 0.94, 0.22, 0.29F, 18),
   GENERIC_6(0.68, 0.94, 0.20, 0.25F, 17),
   GENERIC_7(0.49, 0.92, 0.16, 0.35F, 18),
   GENERIC_8(0.62, 0.93, 0.18, 0.29F, 16),
   BLEND_MOTE(0.00, 0.88, 0.05, 0.11F, 15),
   SIM_TORSION(SPRING_COIL),
   UTIL_LINK_SIDE(CHAIN_LINK), UTIL_LINK_END(CHAIN_LINK),
   UTIL_LINK_UPPER(CHAIN_LINK), UTIL_LINK_BASE(CHAIN_LINK),
   RED_AMETHYST_TIP(CRYSTAL), RED_AMETHYST_FLAKE(CRYSTAL),
   RED_SCULK_RIB(NAT_BONE), RED_SCULK_BONE(NAT_BONE);

   final double weight, drag, bounce;
   final float spin;
   final int rest;
   final String texture;
   final boolean leaf;
   final boolean devicePart;

   DebrisKind(DebrisKind motion) {
      this(motion.weight, motion.drag, motion.bounce, motion.spin, motion.rest);
   }

   DebrisKind(double weight, double drag, float spin) {
      this(weight, drag, 0.0, spin, FragmentFlight.REST);
   }

   DebrisKind(double weight, double drag, double bounce, float spin, int rest) {
      this.weight = weight;
      this.drag = drag;
      this.bounce = bounce;
      this.spin = spin;
      this.rest = rest;
      this.leaf = name().startsWith("LEAF");
      this.devicePart = name().startsWith("RED_") || name().startsWith("UTIL_") || name().startsWith("SIM_");
      this.texture = "impact/debris/" + name().toLowerCase(Locale.ROOT);
   }

   int emittedLight(int age) {
      return switch (this) {
         case RED_LIVE, RED_MOTE, RED_TORCH, RED_AMBER, RED_FILAMENT, RED_ARC,
              RED_ECHO, RED_GLASS_LIT, UTIL_MOTE, UTIL_RUNE, UTIL_CINDER, UTIL_SOUL_CINDER,
              UTIL_GLINT, UTIL_BUBBLE, UTIL_CHARGE, UTIL_STAR, UTIL_PEARL, UTIL_LAMP,
              UTIL_SOUL_LAMP, UTIL_GLOW, UTIL_END_ROD, UTIL_SPORE, UTIL_PEARLY, UTIL_VERDANT,
              UTIL_OCHRE, UTIL_LICHEN, UTIL_XP, SIM_EMBER, SIM_BLUE_EMBER, SIM_LASER,
              SIM_LIVE_DIODE ->
            Math.max(0, 15 - age / 2);
         default -> 0;
      };
   }

   boolean openLink() {
      return this == UTIL_LINK_SIDE || this == UTIL_LINK_END || this == UTIL_LINK_UPPER || this == UTIL_LINK_BASE;
   }

   boolean snowflake() {
      return this == FLAKE || this == UTIL_SNOW;
   }

   int pixels() {
      if (snowflake() || this == SCULK_CHIP) return 3;
      return this == LEAF_CHERRY ? 3 : leaf ? 2 : this == TWIG ? 3 : this == SPARK || this == WATER_DROP ? 1 : 6;
   }

   float halfWidth() {
      return pixels() / 32F;
   }

   /** Multiply the actual leaf texture by the block tint at the burst, once per event. */
   static int foliageColor(int sprite, int tint) {
      int r = (sprite >> 16 & 255) * (tint >> 16 & 255) / 255;
      int g = (sprite >> 8 & 255) * (tint >> 8 & 255) / 255;
      int b = (sprite & 255) * (tint & 255) / 255;
      return (r << 16) | (g << 8) | b;
   }

   static int glassColor(int sampled, int dye) {
      // Light gray stained glass is exactly #999999. Only -1 means no visible texels.
      if (sampled != -1) return sampled;
      return dye != -1 ? dye & 0xffffff : 0xbfe6f6;
   }

   boolean floats() {
      return weight > 0 && weight < 0.4;
   }

   static DebrisKind leaf(String path) {
      return switch (path) {
         case "birch_leaves" -> LEAF_BIRCH;
         case "spruce_leaves" -> LEAF_SPRUCE;
         case "cherry_leaves" -> LEAF_CHERRY;
         case "jungle_leaves" -> LEAF_JUNGLE;
         case "acacia_leaves" -> LEAF_ACACIA;
         case "dark_oak_leaves" -> LEAF_DARK_OAK;
         case "mangrove_leaves" -> LEAF_MANGROVE;
         case "azalea_leaves" -> LEAF_AZALEA;
         case "flowering_azalea_leaves" -> LEAF_FLOWERING;
         default -> LEAF;
      };
   }

   enum Family {
      DEFAULT, BRICKWORK, FOLIAGE, BOARD, LOG, CLOTH, GLASS, ROCK, LAYERED, COBBLE, GEM, SCULK, METAL,
      GOLD, RAW_GOLD, SAIL, ENVELOPE, ENVELOPE_SHAFT, HAY, POTTERY, BOOK, SNOW,
      WOOD_ROTOR(WOOD_BLADE, WOOD_SLIVER, WOOD_SLIVER, SHAFT_PIN, WOOD_SLIVER),
      ALLOY_ROTOR(BLADE_EDGE, STEEL_CHIP, SHAFT_PIN, STEEL_CHIP),
      SMART_ROTOR(BLADE_EDGE, BRASS_TIP, STEEL_CHIP, SHAFT_PIN, STEEL_CHIP),
      COG(GEAR_TOOTH, WOOD_SLIVER, WOOD_SLIVER, SHAFT_PIN, WOOD_SLIVER),
      GEARBOX(GEAR_TOOTH, STEEL_CHIP, WOOD_SLIVER, BUSHING, WOOD_SLIVER),
      BRASS_GEARBOX(GEAR_TOOTH, BRASS_SWARF, WOOD_SLIVER, SHAFT_PIN, WOOD_SLIVER),
      AXLE(BUSHING, STEEL_CHIP, SHAFT_PIN, STEEL_CHIP),
      BELT(RUBBER_STRIP, RUBBER_STRIP, STEEL_CHIP),
      ROPE(CORD_END, CORD_FIBRE, CORD_FIBRE),
      DRUM(WINCH_RIM, STEEL_CHIP, SHAFT_PIN, STEEL_CHIP),
      WINCH(CORD_END, CORD_FIBRE, SHAFT_PIN, CORD_FIBRE, WINCH_RIM),
      CHAIN(CHAIN_LINK, STEEL_CHIP, SHAFT_PIN),
      COIL(SPRING_COIL, STEEL_CHIP, STEEL_CHIP),
      WOOD_WINDOW(SHARD, FRAME_JOINT, SLIVER, SPLINTER, SLIVER),
      IRON_WINDOW(SHARD, FRAME_JOINT, SLIVER, STEEL_CHIP, SLIVER),
      COPPER(COPPER_CURL, COPPER_CHIP, COPPER_CHIP),
      BRASS(BRASS_SWARF, BRASS_TIP, BRASS_SWARF),
      ALLOY(ALLOY_CHIP, SHAVING, ALLOY_CHIP),
      CARDBOARD(CORRUGATION, CARD_FLAP, CARD_FLAP),
      BOUND_BOARD(CORRUGATION, CARD_FLAP, CORD_END, CARD_FLAP, CORD_FIBRE),
      ROSE(ROSE_POINT, ROSE_CHIP, ROSE_CHIP),
      LIFT(LEVITITE_TIP, LIFT_CHIP, LIFT_CHIP),
      PEARL(PEARL_TIP, LIFT_CHIP, LIFT_CHIP),
      SLIME(GEL_CUBE, GEL_BIT, GEL_BIT),
      HONEY(HONEY_DROP, HONEY_BEAD, HONEY_BEAD),
      REDSTONE_DEVICE, WORKSTATION, SIMULATED,
      MASONRY, SEDIMENT, BAMBOO, NATURAL, HARDWARE, BLEND(BLEND_MOTE), FLAME, NO_DEBRIS,
      ORE,
      BRASS_CASE(BRASS_BEZEL, WOOD_SLIVER, BRASS_SWARF),
      COPPER_CASE(COPPER_SEAM, ANDESITE_RIVET, STEEL_CHIP),
      DRILL(DRILL_FLUTE, DRILL_TIP, SHAFT_PIN, DRILL_FLUTE, ANDESITE_RIVET),
      SAW(SAW_TOOTH, SAW_ARC, SHAFT_PIN, SAW_TOOTH, ANDESITE_RIVET),
      FAN(FAN_VANE, STEEL_CHIP, FAN_VANE, ANDESITE_RIVET),
      CRUSHER(CRUSHER_RIM, GRINDSTONE, STEEL_CHIP, GRINDSTONE, SHAFT_PIN),
      MILL(GRINDSTONE, GEAR_TOOTH, GRINDSTONE, WOOD_SLIVER),
      MIXER(WHISK, ANDESITE_RIVET, WHISK, STEEL_CHIP),
      PRESS(PRESS_DIE, SHAFT_PIN, PRESS_DIE, ANDESITE_RIVET, STEEL_CHIP),
      ARM(SHAFT_PIN, BRASS_FINGER, HINGE_PIN, BRASS_SWARF, ANDESITE_RIVET),
      CRAFTER(BRASS_BEZEL, GEAR_TOOTH, WOOD_SLIVER, BRASS_SWARF),
      ROLLER(CRUSHER_RIM, GRINDSTONE, SHAFT_PIN, ANDESITE_RIVET),
      CUTTER(SAW_TOOTH, STEEL_CHIP, ANDESITE_RIVET, WOOD_SLIVER),
      PISTON(PISTON_COLLAR, WOOD_SLIVER, SHAFT_PIN, ANDESITE_RIVET),
      CHASSIS(ANDESITE_RIVET, WOOD_SLIVER, WOOD_SLIVER, STEEL_CHIP),
      GANTRY(RACK_TOOTH, GEAR_TOOTH, ANDESITE_RIVET, SHAFT_PIN),
      RACK(RACK_TOOTH, SHAFT_PIN, STEEL_CHIP),
      WHEEL(PADDLE, WOOD_SLIVER, BUSHING, PADDLE, WOOD_SLIVER),
      FLYWHEEL(FLYWHEEL_RIM, BRASS_SWARF, BUSHING, FLYWHEEL_RIM),
      BEARING(BEARING_RACE, BUSHING, SHAFT_PIN, ANDESITE_RIVET),
      DRIVE(SHAFT_PIN, GEAR_TOOTH, ANDESITE_RIVET, BUSHING, WOOD_SLIVER),
      MOTOR(MOTOR_PLATE, SHAFT_PIN, MOTOR_PLATE, BUSHING),
      CRANK(HINGE_PIN, WOOD_SLIVER, SHAFT_PIN),
      HANDLE(VALVE_ARC, SHAFT_PIN, VALVE_ARC),
      DIAL(DIAL_NEEDLE, SHARD, BRASS_BEZEL, SHAFT_PIN),
      CLOCK(GEAR_TOOTH, DIAL_NEEDLE, WOOD_SLIVER, BRASS_SWARF),
      EJECTOR(SPRING_COIL, PRESS_DIE, SHAFT_PIN, ANDESITE_RIVET),
      BRASS_GATE(BRASS_BEZEL, RUBBER_STRIP, BRASS_SWARF, HINGE_PIN),
      CHUTE(ANDESITE_RIVET, STEEL_CHIP, PRESS_DIE),
      PORT(PISTON_COLLAR, RUBBER_STRIP, HINGE_PIN, ANDESITE_RIVET),
      VAULT(PRESS_DIE, ANDESITE_RIVET, HINGE_PIN),
      BOGEY(WHEEL_FLANGE, HINGE_PIN, SPRING_COIL, STEEL_CHIP),
      RAIL(WHEEL_FLANGE, STEEL_CHIP, WOOD_SLIVER),
      CONTROLS(HINGE_PIN, STEEL_CHIP, BRASS_BEZEL, SHARD),
      CANNON(PRESS_DIE, BRASS_BEZEL, HINGE_PIN),
      BURNER(BURNER_BAR, PRESS_DIE, STEEL_CHIP),
      PIPE(PIPE_LIP, COPPER_SEAM, PIPE_LIP),
      CLEAR_PIPE(SHARD, PIPE_LIP, SLIVER, COPPER_SEAM),
      CASED_PIPE(PIPE_LIP, ANDESITE_RIVET, COPPER_SEAM, STEEL_CHIP),
      SMART_PIPE(BRASS_BEZEL, PIPE_LIP, COPPER_SEAM, BRASS_SWARF),
      VALVE(VALVE_GATE, PIPE_LIP, SHAFT_PIN, COPPER_SEAM),
      PUMP(IMPELLER, PIPE_LIP, SHAFT_PIN, IMPELLER, COPPER_SEAM),
      TANK(TANK_RIVET, COPPER_SEAM, SHARD, PIPE_LIP, SLIVER),
      UNWINDOWED_TANK(TANK_RIVET, COPPER_SEAM, PIPE_LIP),
      CREATIVE_TANK(MOTOR_PLATE, TANK_RIVET, SHARD, MOTOR_PLATE, SLIVER),
      HOSE(HOSE_END, RUBBER_STRIP, PIPE_LIP, SHAFT_PIN),
      DRAIN(DRAIN_GRATE, PIPE_LIP, STEEL_CHIP, COPPER_SEAM),
      SPOUT(SPOUT_TIP, COPPER_SEAM, RUBBER_STRIP, PIPE_LIP),
      FLUID_PORT(PIPE_LIP, PISTON_COLLAR, RUBBER_STRIP, COPPER_SEAM),
      BASIN(BASIN_LIP, PRESS_DIE, STEEL_CHIP),
      STEAM(PISTON_COLLAR, COPPER_SEAM, HINGE_PIN, TANK_RIVET),
      WHISTLE(WHISTLE_LIP, BRASS_SWARF, PIPE_LIP),
      BACKTANK(TANK_RIVET, GEAR_TOOTH, COPPER_SEAM),
      NOZZLE(FAN_VANE, ANDESITE_RIVET, STEEL_CHIP),
      LIFT_PULLEY(WINCH_RIM, RUBBER_STRIP, SHAFT_PIN, STEEL_CHIP),
      ARMOURED_TANK(PRESS_DIE, GEAR_TOOTH, TANK_RIVET),
      CHOCOLATE(CHOCOLATE_DROP),
      WATER(WATER_DROP),
      LAVA(LAVA_DROP, LAVA_BEAD, LAVA_BEAD);

      private final DebrisKind[] cycle;

      Family(DebrisKind... cycle) {
         this.cycle = cycle;
      }

      Family withRope(boolean attached) {
         return this == DRUM && attached ? WINCH : this;
      }

      boolean shedsRockDust(boolean stone, String path) {
         return switch (this) {
            case ROCK, LAYERED, COBBLE, BRICKWORK, POTTERY, ORE, MILL, CRUSHER, MASONRY -> true;
            case DEFAULT -> stone;
            default -> false;
         };
      }

      DebrisKind piece(String path, int index) {
         if (cycle.length != 0) return cycle[index % cycle.length];
         return switch (this) {
            case DEFAULT -> GenericFragments.piece(index);
            case REDSTONE_DEVICE -> RedstoneFragments.piece(path, DeviceState.EMPTY, index);
            case WORKSTATION -> UtilityFragments.piece(path, DeviceState.EMPTY, index);
            case SIMULATED -> SimulatedFragments.piece(path, DeviceState.EMPTY, index);
            case ORE -> OreFragments.piece(path, index);
            case HARDWARE -> HardwareFragments.piece(path, DeviceState.EMPTY, index);
            case NATURAL -> NaturalFragments.piece(path, DeviceState.EMPTY, index);
            case MASONRY, SEDIMENT, BAMBOO -> MasonryFragments.piece(path, DeviceState.EMPTY, index);
            // A null slot retains the original TerrainParticle, including the active pack and its tint.
            case BRICKWORK -> index % 5 == 4 ? null : index % 3 == 0 ? BRICK : RUBBLE;
            case FOLIAGE -> index % 5 == 3 && !path.equals("cherry_leaves") ? TWIG : leaf(path);
            case BOARD -> index % 4 == 3 ? null : SPLINTER;
            case LOG -> switch (index % 5) {
               case 1 -> BARK;
               case 3 -> TWIG;
               case 4 -> null;
               default -> SPLINTER;
            };
            case CLOTH -> index % 5 == 4 ? null : index % 3 == 1 ? YARN : FIBRE;
            case GLASS -> index % 2 == 0 ? SHARD : SLIVER;
            case LAYERED -> index % 3 == 2 ? null : SLATE;
            case COBBLE -> index % 3 == 2 ? null : PEBBLE;
            // Keep the first facet visible even if the client grants a single particle.
            case GEM -> switch (path) {
               case "diamond_block" -> index % 3 == 0 ? DIAMOND : DIAMOND_CHIP;
               case "emerald_block" -> index % 3 == 0 ? EMERALD : EMERALD_CHIP;
               default -> CRYSTAL;
            };
            case GOLD -> index % 3 == 0 ? GOLD_CURL : GOLD_FLAKE;
            case RAW_GOLD -> index % 3 == 0 ? GOLD_NUGGET : GOLD_GRIT;
            case SAIL -> index % 3 == 0 ? SAIL_CORNER : CANVAS_STRIP;
            case ENVELOPE -> index % 3 == 0 ? ENVELOPE_PATCH : CANVAS_STRIP;
            case ENVELOPE_SHAFT -> switch (index % 4) {
               case 0 -> ENVELOPE_PATCH;
               case 3 -> SHAFT_PIN;
               default -> CANVAS_STRIP;
            };
            case SCULK -> index == 0 ? SOUL : index % 4 == 3 ? null : SCULK_CHIP;
            case ROCK -> index % 3 == 0 ? FLINT : null;
            case METAL -> index % 4 == 1 ? SHAVING : null;
            case HAY -> index % 4 == 3 ? null : STRAW;
            case POTTERY -> index % 4 == 3 ? null : CERAMIC;
            case BOOK -> index % 4 == 3 ? SPLINTER : PAPER;
            case SNOW -> FLAKE;
            default -> null;
         };
      }

      static Family identify(String namespace, String path) {
         if (OreFragments.matches(namespace, path)) return ORE;
         Family exact = switch (namespace) {
            case "minecraft" -> FragmentMaterials.vanilla(path);
            case "create" -> dyed(path, "_sail") ? SAIL
               : dyed(path, "_valve_handle") ? HANDLE : FragmentMaterials.create(path);
            case "simulated" -> dyed(path, "_symmetric_sail") ? SAIL : FragmentMaterials.simulated(path);
            case "aeronautics" -> {
               if (dyed(path, "_envelope")) yield ENVELOPE;
               if (dyed(path, "_envelope_encased_shaft")) yield ENVELOPE_SHAFT;
               yield FragmentMaterials.aeronautics(path);
            }
            default -> DEFAULT;
         };
         if (exact != DEFAULT) return exact;
         if (SimulatedFragments.matches(namespace, path)) return SIMULATED;
         if (RedstoneFragments.matches(namespace, path)) return REDSTONE_DEVICE;
         if (UtilityFragments.matches(namespace, path)) return WORKSTATION;
         var hardware = HardwareFragments.identify(namespace, path);
         if (hardware != null) return hardware;
         var natural = NaturalFragments.identify(namespace, path);
         if (natural != null) return natural;
         var masonry = MasonryFragments.identify(namespace, path);
         if (masonry != null) return masonry;
         if (namespace.equals("minecraft")) {
            switch (path) {
               case "fire", "soul_fire": return FLAME;
               case "air", "cave_air", "void_air", "structure_void", "light", "barrier", "bubble_column",
                  "nether_portal", "end_gateway", "end_portal", "bedrock", "command_block", "chain_command_block",
                  "repeating_command_block", "structure_block", "jigsaw": return NO_DEBRIS;
            }
         }
         if (namespace.equals("create") && (path.equals("crushing_wheel_controller") || path.equals("fake_track"))) return NO_DEBRIS;
         if (namespace.equals("aeronautics") && path.equals("levitite_blend")) return BLEND;
         return identify(path);
      }

      private static boolean dyed(String path, String suffix) {
         if (!path.endsWith(suffix)) return false;
         return switch (path.substring(0, path.length() - suffix.length())) {
            case "white", "light_gray", "gray", "black", "brown", "red", "orange", "yellow",
               "lime", "green", "cyan", "light_blue", "blue", "purple", "magenta", "pink" -> true;
            default -> false;
         };
      }

      static Family identify(String path) {
         if (path.equals("sculk") || path.startsWith("sculk_") || path.equals("calibrated_sculk_sensor")) return SCULK;
         if (path.equals("diamond_block") || path.equals("emerald_block")) return GEM;
         if (path.equals("amethyst_block") || path.equals("budding_amethyst") || path.equals("amethyst_cluster")
            || path.endsWith("_amethyst_bud") || path.equals("quartz_block") || path.equals("quartz_pillar")
            || path.equals("smooth_quartz") || path.equals("chiseled_quartz_block")
            || path.endsWith("_crystal") || path.endsWith("_crystal_block") || path.endsWith("_crystal_cluster")) return GEM;
         if (path.startsWith("deepslate_") && path.endsWith("_ore")) return LAYERED;
         if (path.equals("cobblestone") || path.equals("mossy_cobblestone") || path.startsWith("cobblestone_")
            || path.startsWith("mossy_cobblestone_")) return COBBLE;
         if (path.endsWith("_leaves")) return FOLIAGE;
         if (path.endsWith("_wool") || path.endsWith("_carpet") && !path.contains("moss")) return CLOTH;
         if (path.startsWith("stripped_") || path.endsWith("_planks")) return BOARD;
         if (path.endsWith("_log") || path.endsWith("_wood") || path.equals("crimson_stem")
            || path.equals("warped_stem") || path.endsWith("_hyphae")) return LOG;
         if (path.equals("glass") || path.equals("glass_pane") || path.endsWith("_glass")
            || path.endsWith("_glass_pane") || path.equals("ice") || path.endsWith("_ice")) return GLASS;
         if (path.equals("bricks") || path.endsWith("_bricks") || path.startsWith("brick_") || path.contains("_brick_")) return BRICKWORK;
         if (path.equals("terracotta") || path.endsWith("_terracotta") || path.equals("decorated_pot")
            || path.equals("flower_pot")) return POTTERY;
         return switch (path) {
            case "hay_block", "dried_kelp_block" -> HAY;
            case "bookshelf", "chiseled_bookshelf", "lectern" -> BOOK;
            case "snow", "snow_block", "powder_snow" -> SNOW;
            case "deepslate", "cobbled_deepslate", "polished_deepslate", "reinforced_deepslate",
               "cobbled_deepslate_stairs", "cobbled_deepslate_slab", "cobbled_deepslate_wall",
               "deepslate_tiles", "cracked_deepslate_tiles", "chiseled_deepslate" -> LAYERED;
            case "gravel", "suspicious_gravel", "stone",
               "granite", "diorite", "andesite", "tuff", "basalt", "blackstone" -> ROCK;
            default -> DEFAULT;
         };
      }
   }
}
