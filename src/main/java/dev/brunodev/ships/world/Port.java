package dev.brunodev.ships.world;

import dev.brunodev.ships.Quay;
import dev.brunodev.ships.ShipEntity;
import dev.brunodev.ships.ShipShape;
import dev.brunodev.ships.Shopkeeper;
import dev.brunodev.ships.ShipsMod;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CrossCollisionBlock;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.WallSignBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;
import org.jspecify.annotations.Nullable;

/**
 * The old port: a cracked quay with the shop under its fish, the harbour master, the cannery, a crane and containers; wooden piers with boats at
 * both ends, the fishermen's houses, and the lighthouse on its hill. In the quay's own coordinates:
 * a along the quay (south), k from the middle of the berth towards the land (west), dy above the floor.
 */
public final class Port {
    /** One above the quay's floor, in the middle of the berth. */
    public static final BlockPos BERTH = new BlockPos(0, SeaMap.WATER + 3, 0);
    public static final Direction OUT = Direction.EAST;
    /** Half its length, where it begins and where it ends. */
    private static final int HALF = 38, FROM = 8, TO = 23;
    /** The lighthouse. */
    private static final int LIGHT = 84;
    /** Where the shopkeeper stands. */
    private static final int KEEPER_A = -15, KEEPER_K = 15;

    private final Map<BlockPos, BlockState> plan = new LinkedHashMap<>();
    private final BlockPos berth;
    private final Random random = new Random(1897);
    private static @Nullable Map<Long, List<Map.Entry<BlockPos, BlockState>>> byChunk;

    private Port(BlockPos berth, @Nullable SeaMap sea) {
        this.berth = berth;
        quay();
        shop();
        office();
        cannery();
        crane();
        containers();
        slipway();
        clutter();
        pier(1);
        pier(-1);
        if (sea != null) {
            house(sea, -26, 33, PortBlocks.RED_BOARDS.get(), PortBlocks.CORRUGATED_RUST_SLAB.get());
            house(sea, 16, 36, PortBlocks.WHITE_BOARDS.get(), PortBlocks.RED_ROOF_SLAB.get());
            house(sea, -42, 38, PortBlocks.BLUE_BOARDS.get(), PortBlocks.CORRUGATED_RUST_SLAB.get());
            house(sea, 31, 40, null, PortBlocks.CORRUGATED_RUST_SLAB.get());
            lighthouse(sea);
            path(sea);
            plants(sea);
        }
        join();
    }

    // ---- where and when ----

    static void generate(WorldGenLevel level, ChunkPos chunk, SeaMap sea) {
        if (Math.abs(chunk.x()) > 8 || Math.abs(chunk.z()) > 4) return;
        for (Map.Entry<BlockPos, BlockState> e : byChunk(sea).getOrDefault(chunk.pack(), List.of())) level.setBlock(e.getKey(), e.getValue(), Block.UPDATE_CLIENTS);
    }

    private static synchronized Map<Long, List<Map.Entry<BlockPos, BlockState>>> byChunk(SeaMap sea) {
        // Heights of the hill depend on the seed: do not keep the plan of another world
        if (byChunk != null && planned == sea) return byChunk;
        Map<Long, List<Map.Entry<BlockPos, BlockState>>> all = new HashMap<>();
        new Port(BERTH, sea).plan.entrySet().forEach(e -> all.computeIfAbsent(ChunkPos.containing(e.getKey()).pack(), c -> new ArrayList<>()).add(e));
        planned = sea;
        return byChunk = all;
    }

    private static @Nullable SeaMap planned;

    static void populate(ServerLevelAccessor level, ChunkPos chunk) {
        if (chunk.equals(ChunkPos.containing(BERTH))) level.addFreshEntity(ship(level.getLevel(), BERTH));
        BlockPos keeper = keeper(BERTH);
        if (chunk.equals(ChunkPos.containing(keeper))) level.addFreshEntity(Shopkeeper.at(level.getLevel(), keeper, OUT));
    }

    /** A ship at its berth, with a contract. */
    public static ShipEntity ship(ServerLevel level, BlockPos berth) {
        ShipEntity ship = new ShipEntity(ShipsMod.SHIP.get(), level);
        ship.snapTo(berth.getX() + 0.5, berth.getY() - 3 + 8 / 9.0 - ShipShape.DRAFT, berth.getZ() + 0.5, Quay.yaw(OUT), 0);
        ship.contract().sign(new Quay(berth, OUT));
        return ship;
    }

    public static BlockPos keeper(BlockPos berth) {
        return new Quay(berth, OUT).at(KEEPER_A, KEEPER_K, 0);
    }

    /** Only the quay with its buildings, somewhere else. For tests. */
    public static void place(ServerLevel level, BlockPos berth, int width) {
        new Port(berth, null).plan.forEach((pos, state) -> {
            if (Math.abs(pos.getX() - berth.getX()) <= width && pos.getY() > berth.getY() - 12) level.setBlock(pos, state, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        });
        level.addFreshEntity(Shopkeeper.at(level, keeper(berth), OUT));
    }

    /** In a world that was made with an older port: takes that one away and builds this one. What somebody keeps in a barrel stays where it is. */
    public static void rebuild(ServerLevel level, SeaMap sea) {
        Map<BlockPos, BlockState> plan = new Port(BERTH, sea).plan;
        java.util.Set<Block> old = java.util.Set.of(Blocks.BARREL, Blocks.LADDER, Blocks.IRON_BARS, Blocks.COBWEB, Blocks.IRON_CHAIN, Blocks.GRINDSTONE, Blocks.SPRUCE_WALL_SIGN, Blocks.SPRUCE_FENCE);
        for (BlockPos p : BlockPos.betweenClosed(BERTH.offset(-96, -4, -62), BERTH.offset(-1, 60, 62))) {
            BlockState state = level.getBlockState(p);
            if (state.isAir() || plan.containsKey(p) || inUse(level, p)) continue;
            Block block = state.getBlock();
            if (!old.contains(block) && !PortBlocks.isOurs(block)) continue;
            // Under the surface there was water around the old piles
            level.setBlock(p, p.getY() <= SeaMap.WATER && sea.ground(p.getX(), p.getZ()) < p.getY() ? Blocks.WATER.defaultBlockState() : Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        }
        plan.forEach((p, state) -> {
            if (!inUse(level, p)) level.setBlock(p, state, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        });
    }

    private static boolean inUse(ServerLevel level, BlockPos p) {
        return level.getBlockEntity(p) instanceof net.minecraft.world.Container box && !box.isEmpty();
    }

    // ---- brushes ----

    private void set(int a, int k, int dy, BlockState state) {
        plan.put(berth.relative(OUT, -k).relative(OUT.getClockWise(), a).above(dy), state);
    }

    private void set(int a, int k, int dy, Block block) {
        set(a, k, dy, block.defaultBlockState());
    }

    private void prop(int a, int k, int dy, Block prop, Direction facing) {
        set(a, k, dy, prop.defaultBlockState().setValue(PortBlocks.Prop.FACING, facing));
    }

    private static BlockState slab(Block slab, boolean top) {
        return slab.defaultBlockState().setValue(SlabBlock.TYPE, top ? SlabType.TOP : SlabType.BOTTOM);
    }

    private static BlockState beam(Direction along) {
        return PortBlocks.RUSTY_BEAM.get().defaultBlockState().setValue(RotatedPillarBlock.AXIS, along.getAxis());
    }

    private Block concrete() {
        return random.nextInt(4) == 0 ? PortBlocks.MOSSY_CONCRETE.get() : PortBlocks.CRACKED_CONCRETE.get();
    }

    // ---- what is there ----

    private void quay() {
        for (int a = -HALF; a <= HALF; a++) for (int k = FROM; k <= TO; k++) {
            boolean edge = k == FROM || Math.abs(a) == HALF;
            // Here and there somebody mended it with what was at hand
            boolean mended = !edge && Math.floorMod(a * 7 + (k / 3) * 13, 29) < 3 && k % 3 != 0;
            set(a, k, -1, k == FROM ? beam(OUT.getClockWise()) : mended ? PortBlocks.OLD_PLANKS.get().defaultBlockState() : concrete().defaultBlockState());
            if (edge) for (int dy = -2; dy > -22; dy--) set(a, k, dy, dy < -2 && dy > -6 && random.nextInt(3) > 0 ? PortBlocks.MOSSY_CONCRETE.get() : concrete());
        }
        for (int a = -36; a <= 36; a += 4) if (!isOpen(a)) prop(a, FROM - 1, -2, PortBlocks.TIRE.get(), OUT);
        for (int a = -34; a <= 34; a += 4) if (!isOpen(a)) for (int dy = -1; dy > -12; dy--) prop(a, FROM - 1, dy, PortBlocks.PILING.get(), OUT);
        for (int side = -1; side <= 1; side += 2) {
            // Gangplanks, for a ship lying either way: one side has the opening for the net there, the other the ladder
            for (int a : new int[] {2, 3, 4, 8, 9}) set(side * a, FROM - 1, -1, slab(PortBlocks.OLD_PLANKS_SLAB.get(), true));
            for (int a : new int[] {13, 30}) for (int dy = -1; dy > -7; dy--) {
                set(side * a, FROM - 1, dy, Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, OUT).setValue(LadderBlock.WATERLOGGED, dy <= -3));
            }
            for (int a : new int[] {6, 17, 27, 35}) prop(side * a, FROM + 1, 0, PortBlocks.BOLLARD.get(), OUT);
        }
        int[] posts = {-37, -24, -11, 11, 24, 37};
        for (int a : posts) lamp(a, 11);
        for (int side = -1; side <= 1; side += 2) lamp(side * 37, 21);
        // Lights from post to post, only not above the way to the ship
        for (int i = 0; i + 1 < posts.length; i++) if (posts[i] != -11) for (int a = posts[i] + 1; a < posts[i + 1]; a++) prop(a, 11, 3, PortBlocks.STRING_LIGHTS.get(), OUT);
    }

    private static boolean isOpen(int a) {
        int b = Math.abs(a);
        return b >= 2 && b <= 4 || b == 8 || b == 9 || b == 13 || b == 30;
    }

    private void lamp(int a, int k) {
        for (int dy = 0; dy < 4; dy++) prop(a, k, dy, PortBlocks.PILING.get(), OUT);
        prop(a, k, 4, PortBlocks.PORT_LAMP.get(), OUT);
    }

    /** Walls with posts at the corners, and a roof that rises towards the middle, along a. low: how high its floor is. */
    private void house(int a0, int a1, int k0, int k1, int low, int high, Block wall, Block post, Block roof) {
        for (int a = a0; a <= a1; a++) for (int k = k0; k <= k1; k++) {
            boolean ka = a == a0 || a == a1, kk = k == k0 || k == k1;
            set(a, k, low - 1, PortBlocks.OLD_PLANKS.get());
            for (int dy = low; dy < low + high; dy++) set(a, k, dy, !ka && !kk ? Blocks.AIR : ka && kk ? post : wall);
        }
        double middle = (k0 + k1) / 2.0;
        for (int a = a0 - 1; a <= a1 + 1; a++) for (int k = k0 - 1; k <= k1 + 1; k++) {
            // In halves of a block
            int up = (int) ((k1 - k0) / 2.0 + 1 - Math.abs(k - middle));
            set(a, k, low + high + up / 2, slab(roof, up % 2 == 1));
            if ((a == a0 || a == a1) && k >= k0 && k <= k1) for (int dy = low + high; dy < low + high + up / 2; dy++) set(a, k, dy, wall);
        }
    }

    private void windows(int k, int dy, int... as) {
        for (int a : as) set(a, k, dy, PortBlocks.LIT_WINDOW.get());
    }

    private void hole(int a, int k, int dy) {
        set(a, k, dy, Blocks.AIR);
    }

    private void sign(int a, int k, int dy) {
        set(a, k, dy, Blocks.SPRUCE_WALL_SIGN.defaultBlockState().setValue(WallSignBlock.FACING, OUT));
    }

    private void shop() {
        house(-22, -8, 14, 21, 0, 4, PortBlocks.BLUE_BOARDS.get(), PortBlocks.WHITE_BOARDS.get(), PortBlocks.RED_ROOF_SLAB.get());
        // The counter, open to the quay, under an awning
        for (int a = -18; a <= -12; a++) {
            set(a, 14, 0, PortBlocks.WHITE_BOARDS.get());
            for (int dy = 1; dy <= 2; dy++) hole(a, 14, dy);
        }
        for (int a = -19; a <= -11; a++) {
            set(a, 13, 3, slab(PortBlocks.AWNING_SLAB.get(), true));
            set(a, 12, 3, slab(PortBlocks.AWNING_SLAB.get(), false));
        }
        for (int dy = 0; dy < 2; dy++) hole(-9, 14, dy);
        prop(-18, 14, 1, PortBlocks.PORT_LAMP.get(), OUT);
        prop(-12, 14, 1, PortBlocks.CRAB_TRAP.get(), OUT);
        for (int k : new int[] {16, 19}) for (int a : new int[] {-22, -8}) set(a, k, 1, PortBlocks.LIT_WINDOW.get());
        windows(21, 1, -19, -15, -11);
        // Shelves behind him
        for (int a = -21; a <= -11; a++) {
            for (int dy : new int[] {0, 2}) set(a, 20, dy, slab(PortBlocks.OLD_PLANKS_SLAB.get(), true));
            Block on = new Block[] {null, Blocks.BARREL, PortBlocks.ROPE_COIL.get(), PortBlocks.FISH_CRATE.get()}[Math.floorMod(a * 5, 4)];
            if (on == Blocks.BARREL) set(a, 20, 1, on);
            else if (on != null) prop(a, 20, 1, on, OUT);
            if (a % 3 == 0) prop(a, 20, 3, a % 2 == 0 ? PortBlocks.CRAB_TRAP.get() : PortBlocks.FISH_CRATE.get(), OUT);
        }
        for (int[] p : new int[][] {{-21, 15}, {-21, 16}, {-10, 20}}) set(p[0], p[1], 0, Blocks.BARREL);
        prop(-21, 18, 0, PortBlocks.NET_PILE.get(), Direction.NORTH);
        for (int a = -20; a <= -10; a++) prop(a, 17, 3, PortBlocks.STRING_LIGHTS.get(), OUT);
        for (int a : new int[] {-21, -10}) prop(a, 13, 1, PortBlocks.FLOATS.get(), OUT);
        for (int dy = 5; dy < 8; dy++) set(-20, 19, dy, PortBlocks.STOVEPIPE.get());
        sign(-20, 13, 2);
        fish();
        for (int[] p : new int[][] {{-20, 13}, {-19, 13}}) prop(p[0], p[1], 0, PortBlocks.FISH_CRATE.get(), OUT);
        prop(-11, 13, 0, PortBlocks.CRAB_TRAP.get(), OUT);
        prop(-8, 13, 0, PortBlocks.ROPE_COIL.get(), OUT);
        // The scale outside, and the board that says how much is missing
        prop(Quay.SCALE_A, Quay.SCALE_K, 0, PortBlocks.SCALE.get(), OUT);
        for (int a = Quay.BOARD_A - 1; a <= Quay.BOARD_A + 1; a++) {
            for (int dy = 0; dy < 3; dy++) set(a, Quay.BOARD_K + 1, dy, Math.abs(a - Quay.BOARD_A) == 1 ? PortBlocks.RUSTY_BEAM.get() : PortBlocks.WHITE_BOARDS.get());
            set(a, Quay.BOARD_K + 1, 3, slab(PortBlocks.BLUE_ROOF_SLAB.get(), false));
        }
        for (int dy = 1; dy <= 2; dy++) sign(Quay.BOARD_A, Quay.BOARD_K, dy);
        // Between the two, or nobody could read either of them at night
        for (int dy = 0; dy < 2; dy++) prop(Quay.SCALE_A - 1, Quay.BOARD_K + 1, dy, PortBlocks.PILING.get(), OUT);
        prop(Quay.SCALE_A - 1, Quay.BOARD_K + 1, 2, PortBlocks.PORT_LAMP.get(), OUT);
    }

    /** What the shop has on its roof. One can see it from far out. */
    private void fish() {
        String[] rows = {
            ".........YY.....",
            "BB......BBBB....",
            "BBB...BBBBBBBB..",
            ".BBB.BBBBBBBKBB.",
            "..BBBWWWBBBBBBBB",
            ".BBB.WWWWWWWRRR.",
            "BBB....WWWWWWW..",
            "BB.......WW....."};
        for (int r = 0; r < rows.length; r++) for (int c = 0; c < 16; c++) {
            Block block = switch (rows[r].charAt(c)) {
                case 'B' -> PortBlocks.CONTAINER_BLUE.get();
                case 'W' -> PortBlocks.WHITE_PAINT.get();
                case 'R' -> PortBlocks.RED_PAINT.get();
                case 'K' -> PortBlocks.LIT_WINDOW.get();
                case 'Y' -> PortBlocks.CONTAINER_BLUE.get();
                default -> null;
            };
            if (block != null) set(-23 + c, 17, 14 - r, block);
        }
        for (int a : new int[] {-17, -12}) for (int dy = 6; dy < 9; dy++) if (!plan.containsKey(at(a, 17, dy))) set(a, 17, dy, PortBlocks.RUSTY_BEAM.get());
    }

    private BlockPos at(int a, int k, int dy) {
        return berth.relative(OUT, -k).relative(OUT.getClockWise(), a).above(dy);
    }

    /** The harbour master: downstairs nobody is ever in, upstairs somebody watches the sea. */
    private void office() {
        house(5, 15, 15, 21, 0, 4, PortBlocks.WHITE_BOARDS.get(), PortBlocks.RUSTY_BEAM.get(), PortBlocks.BLUE_ROOF_SLAB.get());
        for (int dy = 0; dy < 2; dy++) hole(7, 15, dy);
        windows(15, 1, 10, 12, 14);
        for (int k : new int[] {17, 19}) for (int a : new int[] {5, 15}) set(a, k, 1, PortBlocks.LIT_WINDOW.get());
        for (int a = 11; a <= 13; a++) set(a, 18, 0, slab(PortBlocks.OLD_PLANKS_SLAB.get(), true));
        prop(12, 18, 1, PortBlocks.PORT_LAMP.get(), OUT);
        set(14, 20, 0, Blocks.BARREL);
        set(6, 20, 3, Blocks.COBWEB);
        set(14, 16, 3, Blocks.COBWEB);
        sign(8, 14, 2);
        // The lookout on top
        for (int a = 9; a <= 14; a++) for (int k = 16; k <= 20; k++) for (int dy = 4; dy < 7; dy++) set(a, k, dy, PortBlocks.WHITE_BOARDS.get());
        house(9, 14, 16, 20, 7, 3, PortBlocks.WHITE_BOARDS.get(), PortBlocks.WHITE_BOARDS.get(), PortBlocks.BLUE_ROOF_SLAB.get());
        for (int a = 10; a <= 13; a++) for (int k : new int[] {16, 20}) set(a, k, 8, PortBlocks.LIT_WINDOW.get());
        for (int k = 17; k <= 19; k++) for (int a : new int[] {9, 14}) set(a, k, 8, PortBlocks.LIT_WINDOW.get());
        for (int dy = 12; dy < 16; dy++) set(12, 18, dy, Blocks.SPRUCE_FENCE);
        prop(12, 18, 16, PortBlocks.PORT_LAMP.get(), OUT);
        for (int dy = 6; dy < 9; dy++) set(7, 19, dy, PortBlocks.STOVEPIPE.get());
        prop(5, 14, 0, PortBlocks.ROPE_COIL.get(), OUT);
        set(15, 14, 0, Blocks.BARREL);
        prop(13, 14, 0, PortBlocks.CRAB_TRAP.get(), OUT);
    }

    /** Where they used to put the fish into cans. */
    private void cannery() {
        house(-37, -26, 14, 22, 0, 6, PortBlocks.CORRUGATED_RUST.get(), PortBlocks.RUSTY_BEAM.get(), PortBlocks.CORRUGATED_RUST_SLAB.get());
        for (int a = -34; a <= -30; a++) {
            for (int dy = 0; dy < 4; dy++) hole(a, 14, dy);
            set(a, 14, 4, beam(OUT.getClockWise()));
        }
        windows(14, 4, -36, -28);
        windows(14, 1, -28);
        for (int k : new int[] {16, 18, 20}) for (int a : new int[] {-37, -26}) set(a, k, 3, PortBlocks.LIT_WINDOW.get());
        for (int a = -36; a <= -27; a++) prop(a, 18, 5, PortBlocks.STRING_LIGHTS.get(), OUT);
        // The belt that brought the fish in
        for (int a = -35; a <= -28; a++) set(a, 20, 0, a % 7 == 0 ? PortBlocks.RUSTY_BEAM.get().defaultBlockState() : slab(PortBlocks.OLD_PLANKS_SLAB.get(), true));
        for (int a : new int[] {-34, -32, -29}) prop(a, 20, 1, PortBlocks.FISH_CRATE.get(), OUT);
        for (int[] p : new int[][] {{-36, 16, 0}, {-36, 17, 0}, {-36, 16, 1}, {-27, 21, 0}, {-27, 20, 0}}) set(p[0], p[1], p[2], Blocks.BARREL);
        // A stack of the old kind
        for (int dy = 0; dy < 17; dy++) for (int a = -29; a <= -28; a++) for (int k = 23; k <= 24; k++) set(a, k, dy - 1, dy > 12 && dy < 15 ? PortBlocks.WHITE_PAINT.get() : dy % 6 == 5 ? PortBlocks.MOSSY_CONCRETE.get() : PortBlocks.RED_PAINT.get());
        for (int dy = -2; dy > -6; dy--) for (int a = -29; a <= -28; a++) set(a, 24, dy, concrete());
        set(-29, 23, 16, PortBlocks.STOVEPIPE.get());
    }

    /** On four legs, with a boom out over the water. It has not moved for years. */
    private void crane() {
        int a0 = 22, a1 = 27, k0 = 12, k1 = 17;
        BlockState along = beam(OUT.getClockWise()), across = beam(OUT);
        for (int a : new int[] {a0, a1}) for (int k : new int[] {k0, k1}) {
            for (int dy = 0; dy < 8; dy++) set(a, k, dy, PortBlocks.RUSTY_BEAM.get());
            set(a, k, 0, concrete());
        }
        for (int dy : new int[] {4, 8}) {
            for (int a = a0; a <= a1; a++) for (int k : new int[] {k0, k1}) if (dy == 8 || a == a0 || a == a1) set(a, k, dy, along);
            for (int k = k0; k <= k1; k++) for (int a : new int[] {a0, a1}) set(a, k, dy, across);
        }
        for (int a = a0 + 1; a < a1; a++) for (int k = k0 + 1; k < k1; k++) set(a, k, 8, PortBlocks.OLD_PLANKS.get());
        // The cabin
        for (int a = 23; a <= 26; a++) for (int k = 13; k <= 16; k++) for (int dy = 9; dy < 12; dy++) {
            boolean wall = a == 23 || a == 26 || k == 13 || k == 16, corner = (a == 23 || a == 26) && (k == 13 || k == 16);
            set(a, k, dy, !wall ? Blocks.AIR : dy == 10 && !corner && k != 16 ? PortBlocks.LIT_WINDOW.get() : PortBlocks.CONTAINER_RED.get());
        }
        for (int a = 22; a <= 27; a++) for (int k = 12; k <= 17; k++) set(a, k, 12, slab(PortBlocks.CORRUGATED_RUST_SLAB.get(), false));
        // The boom: two beams with bars between them, and what keeps it from tipping over
        for (int k = 20; k >= 1; k--) {
            for (int a : new int[] {24, 25}) set(a, k, 13, across);
            if (k % 3 == 1) for (int a : new int[] {24, 25}) set(a, k, 14, PortBlocks.RUSTY_BEAM.get());
            else for (int a : new int[] {24, 25}) set(a, k, 14, Blocks.IRON_BARS);
            for (int a : new int[] {24, 25}) if (k < 19 && k > 3) set(a, k, 15, across);
        }
        for (int a = 24; a <= 25; a++) for (int k = 18; k <= 20; k++) for (int dy = 11; dy < 13; dy++) set(a, k, dy, concrete());
        for (int dy = 12; dy > 9; dy--) set(24, 2, dy, Blocks.IRON_CHAIN);
        set(24, 2, 9, Blocks.GRINDSTONE.defaultBlockState());
        for (int dy = 0; dy < 9; dy++) set(a0 + 1, k1, dy, Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, OUT.getOpposite()));
        for (int dy = 0; dy < 8; dy++) set(a0 + 1, k1 - 1, dy, PortBlocks.RUSTY_BEAM.get());
        prop(a0, k0 - 1, 7, PortBlocks.FLOATS.get(), OUT);
    }

    private void container(int a0, int k0, int dy0, Block steel) {
        for (int a = a0; a < a0 + 7; a++) for (int k = k0; k < k0 + 3; k++) for (int dy = dy0; dy < dy0 + 3; dy++) {
            boolean inside = a > a0 && a < a0 + 6 && k == k0 + 1 && dy < dy0 + 2;
            set(a, k, dy, inside ? Blocks.AIR : steel);
        }
    }

    private void containers() {
        container(29, 13, 0, PortBlocks.CONTAINER_BLUE.get());
        container(29, 18, 0, PortBlocks.CONTAINER_GREEN.get());
        container(30, 13, 3, PortBlocks.CONTAINER_RED.get());
        // One of them is open. There is fish in it, or there was
        for (int dy = 0; dy < 2; dy++) hole(29, 19, dy);
        for (int[] p : new int[][] {{34, 19, 0}, {33, 19, 0}, {34, 19, 1}}) prop(p[0], p[1], p[2], PortBlocks.FISH_CRATE.get(), Direction.NORTH);
        prop(31, 19, 0, PortBlocks.PORT_LAMP.get(), OUT);
    }

    /** A boat, bow towards +a. dy: of its bottom; on water it lies one deep. */
    private void boat(int a0, int k, int dy, int length, Block hull, Block trim, boolean cabin) {
        for (int i = 0; i < length; i++) {
            int half = i == length - 1 ? 0 : i == length - 2 || i == 0 ? 1 : 2;
            for (int side = -half; side <= half; side++) {
                boolean rim = Math.abs(side) == half || i == 0;
                set(a0 + i, k + side, dy, rim ? hull.defaultBlockState() : PortBlocks.OLD_PLANKS.get().defaultBlockState());
                set(a0 + i, k + side, dy + 1, rim ? hull : Blocks.AIR);
                if (rim) set(a0 + i, k + side, dy + 2, slab(trim, false));
            }
        }
        set(a0 + length - 1, k, dy + 2, hull);
        if (!cabin) {
            set(a0 + length / 2, k - 1, dy + 1, slab(PortBlocks.OLD_PLANKS_SLAB.get(), false));
            set(a0 + length / 2, k, dy + 1, slab(PortBlocks.OLD_PLANKS_SLAB.get(), false));
            set(a0 + length / 2, k + 1, dy + 1, slab(PortBlocks.OLD_PLANKS_SLAB.get(), false));
            prop(a0 + 1, k, dy + 1, PortBlocks.NET_PILE.get(), OUT);
            return;
        }
        for (int i = 2; i < 5; i++) for (int side = -1; side <= 1; side++) {
            for (int up = 1; up < 4; up++) set(a0 + i, k + side, dy + up, up == 2 && (i == 4 || side != 0) ? PortBlocks.LIT_WINDOW.get() : i == 3 && side == 0 ? Blocks.AIR : PortBlocks.WHITE_BOARDS.get());
            set(a0 + i, k + side, dy + 4, slab(trim, false));
        }
        for (int up = 1; up < 3; up++) hole(a0 + 2, k, dy + up);
        for (int up = 4; up < 8; up++) set(a0 + 3, k, dy + up, Blocks.SPRUCE_FENCE);
        prop(a0 + 3, k, dy + 8, PortBlocks.PORT_LAMP.get(), OUT);
        prop(a0 + length - 4, k, dy + 1, PortBlocks.FISH_CRATE.get(), OUT);
    }

    /** A boat that somebody is always going to finish next week. */
    private void slipway() {
        for (int a : new int[] {19, 24}) for (int k = 20; k <= 22; k++) set(a, k, 0, beam(OUT));
        boat(18, 21, 1, 9, PortBlocks.RED_BOARDS.get(), PortBlocks.OLD_PLANKS_SLAB.get(), false);
        for (int a = 21; a <= 22; a++) for (int dy = 1; dy <= 3; dy++) set(a, 23, dy, Blocks.AIR);
        for (int[] p : new int[][] {{17, 23}, {17, 20}}) set(p[0], p[1], 0, Blocks.BARREL);
    }

    private void clutter() {
        Block crate = PortBlocks.FISH_CRATE.get(), nets = PortBlocks.NET_PILE.get(), trap = PortBlocks.CRAB_TRAP.get(), rope = PortBlocks.ROPE_COIL.get();
        int[][] crates = {{-26, 12, 0}, {-27, 12, 0}, {-27, 13, 0}, {-27, 12, 1}, {17, 13, 0}, {18, 13, 0}, {18, 13, 1}, {-7, 14, 0}, {29, 11, 0}, {30, 11, 0}, {29, 11, 1}};
        for (int[] p : crates) prop(p[0], p[1], p[2], crate, Direction.from2DDataValue(random.nextInt(4)));
        for (int[] p : new int[][] {{-29, 11}, {-30, 11}, {-22, 10}, {20, 10}, {19, 10}, {33, 10}, {-16, 10}}) prop(p[0], p[1], 0, nets, Direction.from2DDataValue(random.nextInt(4)));
        for (int[] p : new int[][] {{-34, 11, 0}, {-34, 12, 0}, {-34, 11, 1}, {-35, 11, 0}, {15, 10, 0}, {14, 10, 0}, {15, 10, 1}, {34, 11, 0}}) prop(p[0], p[1], p[2], trap, Direction.from2DDataValue(random.nextInt(4)));
        for (int[] p : new int[][] {{-19, 10}, {-7, 10}, {7, 10}, {26, 10}, {36, 10}, {-36, 10}}) prop(p[0], p[1], 0, rope, Direction.from2DDataValue(random.nextInt(4)));
        for (int[] p : new int[][] {{-24, 15, 0}, {-24, 16, 0}, {-24, 15, 1}, {17, 16, 0}, {17, 17, 0}, {4, 21, 0}}) set(p[0], p[1], p[2], Blocks.BARREL);
        for (int dy = 0; dy < 2; dy++) prop(-23, 18, dy, PortBlocks.TIRE.get(), Direction.WEST);
        for (int a : new int[] {-7, -6}) prop(a, 19, 0, PortBlocks.FISH_RACK.get(), OUT);
        for (int a = -7; a <= -5; a++) prop(a, 21, 0, PortBlocks.FISH_RACK.get(), OUT);
    }

    /** Out over the water at the end of the quay, on piles, with boats alongside. side: which end. */
    private void pier(int side) {
        for (int i = HALF + 1; i <= 58; i++) for (int k = 13; k <= 15; k++) walk(side * i, k, i % 4 == 2 && k != 14);
        for (int i = 55; i <= 58; i++) for (int k = 9; k <= 22; k++) walk(side * i, k, (i == 55 || i == 58) && k % 4 == 1);
        for (int k : new int[] {9, 22}) lamp(side * 58, k);
        lamp(side * 46, 15);
        for (int i : new int[] {50, 42}) prop(side * i, 13, 0, PortBlocks.BOLLARD.get(), OUT);
        for (int dy = -1; dy > -7; dy--) set(side * 59, 14, dy, Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, OUT.getClockWise().getAxisDirection().getStep() * side > 0 ? OUT.getClockWise() : OUT.getCounterClockWise()).setValue(LadderBlock.WATERLOGGED, dy <= -3));
        prop(side * 57, 21, 0, PortBlocks.CRAB_TRAP.get(), OUT);
        prop(side * 56, 21, 0, PortBlocks.CRAB_TRAP.get(), OUT);
        prop(side * 57, 21, 1, PortBlocks.CRAB_TRAP.get(), OUT);
        prop(side * 56, 10, 0, PortBlocks.NET_PILE.get(), OUT);
        prop(side * 57, 10, 0, PortBlocks.ROPE_COIL.get(), OUT);
        if (side > 0) {
            boat(42, 10, -3, 11, PortBlocks.WHITE_BOARDS.get(), PortBlocks.BLUE_ROOF_SLAB.get(), true);
            // A house on stilts: nobody asked for a permit
            for (int a = 43; a <= 51; a++) for (int k = 16; k <= 22; k++) walk(a, k, (a % 4 == 3) && (k == 16 || k == 22));
            house(44, 50, 17, 21, 0, 3, PortBlocks.RED_BOARDS.get(), PortBlocks.WHITE_BOARDS.get(), PortBlocks.BLUE_ROOF_SLAB.get());
            for (int dy = 0; dy < 2; dy++) hole(47, 17, dy);
            windows(17, 1, 45, 49);
            windows(21, 1, 46, 48);
            for (int a : new int[] {44, 50}) set(a, 19, 1, PortBlocks.LIT_WINDOW.get());
            prop(46, 16, 1, PortBlocks.FLOATS.get(), OUT);
            prop(48, 16, 1, PortBlocks.FLOATS.get(), OUT);
            prop(50, 16, 0, PortBlocks.CRAB_TRAP.get(), OUT);
            for (int dy = 4; dy < 7; dy++) set(49, 20, dy, PortBlocks.STOVEPIPE.get());
            prop(45, 20, 0, PortBlocks.PORT_LAMP.get(), OUT);
        } else {
            boat(-52, 18, -3, 8, PortBlocks.BLUE_BOARDS.get(), PortBlocks.OLD_PLANKS_SLAB.get(), false);
            boat(-52, 10, -3, 8, PortBlocks.RED_BOARDS.get(), PortBlocks.OLD_PLANKS_SLAB.get(), false);
            for (int k = 17; k <= 19; k++) prop(-57, k, 0, PortBlocks.FISH_RACK.get(), OUT.getClockWise());
        }
    }

    private void walk(int a, int k, boolean pile) {
        set(a, k, -1, pile ? PortBlocks.OLD_PLANKS.get().defaultBlockState() : slab(PortBlocks.OLD_PLANKS_SLAB.get(), true));
        if (pile) for (int dy = -2; dy > -26; dy--) prop(a, k, dy, PortBlocks.PILING.get(), OUT);
    }

    private int height(SeaMap sea, int a, int k) {
        BlockPos p = berth.relative(OUT, -k).relative(OUT.getClockWise(), a);
        return sea.ground(p.getX(), p.getZ()) + 1 - berth.getY();
    }

    /** Where the fishermen live; without walls to paint, where one of them used to. */
    private void house(SeaMap sea, int a0, int k0, @Nullable Block paint, Block roof) {
        boolean ruin = paint == null;
        int floor = height(sea, a0 + 3, k0 + 2);
        Map<BlockPos, BlockState> keep = new LinkedHashMap<>(plan);
        plan.clear();
        house(a0, a0 + 7, k0, k0 + 5, 0, 3, ruin ? PortBlocks.OLD_PLANKS.get() : paint, ruin ? PortBlocks.RUSTY_BEAM.get() : PortBlocks.WHITE_BOARDS.get(), roof);
        for (int dy = 0; dy < 2; dy++) hole(a0 + 3, k0, dy);
        prop(a0 + 1, k0 + 4, 0, PortBlocks.NET_PILE.get(), OUT);
        for (int a = a0; a <= a0 + 7; a++) for (int k = k0; k <= k0 + 5; k++) for (int dy = -2; dy > -6; dy--) set(a, k, dy, concrete());
        if (!ruin) {
            windows(k0, 1, a0 + 1, a0 + 5);
            windows(k0 + 5, 1, a0 + 2, a0 + 5);
            for (int a : new int[] {a0, a0 + 7}) set(a, k0 + 2, 1, PortBlocks.LIT_WINDOW.get());
            prop(a0 + 6, k0 + 4, 0, PortBlocks.PORT_LAMP.get(), OUT);
            for (int dy = 4; dy < 7; dy++) set(a0 + 6, k0 + 4, dy, PortBlocks.STOVEPIPE.get());
            // A porch towards the sea
            for (int a = a0; a <= a0 + 7; a++) for (int k = k0 - 2; k < k0; k++) {
                set(a, k, -1, PortBlocks.OLD_PLANKS.get());
                for (int dy = -2; dy > -6; dy--) if (k == k0 - 2 && (a == a0 || a == a0 + 7)) prop(a, k, dy, PortBlocks.PILING.get(), OUT);
                for (int dy = 0; dy < 3; dy++) hole(a, k, dy);
                if (k == k0 - 2 && (a < a0 + 2 || a > a0 + 4)) set(a, k, 0, Blocks.SPRUCE_FENCE);
            }
            prop(a0 + 6, k0 - 1, 0, PortBlocks.FISH_RACK.get(), OUT);
            prop(a0 + 7, k0 - 1, 0, PortBlocks.FISH_RACK.get(), OUT);
            prop(a0, k0 - 1, 0, PortBlocks.CRAB_TRAP.get(), OUT);
            prop(a0 + 2, k0 - 1, 1, PortBlocks.FLOATS.get(), OUT);
        }
        Map<BlockPos, BlockState> shack = new LinkedHashMap<>(plan);
        plan.clear();
        plan.putAll(keep);
        Map<BlockPos, Integer> left = new HashMap<>();
        shack.forEach((p, state) -> {
            int dy = p.getY() - berth.getY();
            // The wind took one half of it, down to stumps of the walls
            if (ruin && p.getZ() - berth.getZ() > a0 + 3 && dy >= left.computeIfAbsent(p.atY(0), c -> random.nextInt(3)) && !state.isAir()) return;
            plan.put(p.above(floor), state);
        });
    }

    /** Lamps and a fence along the way up to the lighthouse. */
    private void path(SeaMap sea) {
        for (int k = 26; k < 78; k++) {
            int way = (int) Math.round(4 * Math.sin(-k / 9.0));
            int a = way + 3, dy = height(sea, a, k);
            if (k % 10 == 0) {
                set(a, k, dy, Blocks.SPRUCE_FENCE);
                set(a, k, dy + 1, Blocks.SPRUCE_FENCE);
                prop(a, k, dy + 2, PortBlocks.PORT_LAMP.get(), OUT);
            } else if (k % 10 != 5) set(a, k, dy, Blocks.SPRUCE_FENCE);
        }
    }

    /** Grass, ferns, and spruces that the wind has left standing. */
    private void plants(SeaMap sea) {
        java.util.Set<BlockPos> built = new java.util.HashSet<>();
        for (BlockPos p : plan.keySet()) for (int da = -3; da <= 3; da++) for (int dk = -3; dk <= 3; dk++) built.add(new BlockPos(p.getX() + dk, 0, p.getZ() + da));
        List<BlockPos> trees = new ArrayList<>();
        for (int k = 26; k < 132; k++) for (int a = -62; a <= 62; a++) {
            BlockPos p = at(a, k, 0);
            int ground = sea.ground(p.getX(), p.getZ());
            BlockState soil = SeaGenerator.soil(p.getX(), ground, p.getZ(), ground);
            boolean grass = soil.is(Blocks.GRASS_BLOCK), podzol = soil.is(Blocks.PODZOL);
            BlockPos on = p.atY(ground + 1);
            int luck = random.nextInt(1000);
            if (ground < SeaMap.WATER + 2 || plan.containsKey(on) || plan.containsKey(on.below())) continue;
            if ((grass || podzol) && luck < 14 && !built.contains(p.atY(0)) && Math.abs(a - 4 * Math.sin(-k / 9.0)) > 5 && trees.stream().noneMatch(t -> Math.abs(t.getX() - p.getX()) + Math.abs(t.getZ() - p.getZ()) < 7)) {
                trees.add(p);
                spruce(on, 5 + random.nextInt(4));
            } else if (grass && luck < 330) plan.put(on, (luck < 250 ? Blocks.SHORT_GRASS : Blocks.FERN).defaultBlockState());
            else if (podzol && luck < 260) plan.put(on, Blocks.FERN.defaultBlockState());
            else if (soil.is(Blocks.COARSE_DIRT) && luck < 60) plan.put(on, Blocks.DEAD_BUSH.defaultBlockState());
        }
    }

    private void spruce(BlockPos foot, int high) {
        BlockState leaves = Blocks.SPRUCE_LEAVES.defaultBlockState().setValue(net.minecraft.world.level.block.LeavesBlock.PERSISTENT, true);
        for (int dy = 2; dy <= high + 1; dy++) {
            double r = dy > high - 1 ? 0.5 : (high - dy) * 0.45 + (dy % 2 == 0 ? 0.3 : 1);
            for (int x = -3; x <= 3; x++) for (int z = -3; z <= 3; z++) if (Math.hypot(x, z) <= r) plan.put(foot.offset(x, dy, z), leaves);
        }
        for (int dy = 0; dy < high; dy++) plan.put(foot.above(dy), Blocks.SPRUCE_LOG.defaultBlockState());
    }

    /** Fences and bars hold on to what is next to them. */
    private void join() {
        plan.replaceAll((p, state) -> {
            if (!(state.getBlock() instanceof CrossCollisionBlock)) return state;
            for (Direction d : Direction.Plane.HORIZONTAL) {
                BlockState next = plan.get(p.relative(d));
                state = state.setValue(CrossCollisionBlock.PROPERTY_BY_DIRECTION.get(d), next != null && (next.is(state.getBlock()) || next.canOcclude() && !(next.getBlock() instanceof SlabBlock)));
            }
            return state;
        });
    }

    private void lighthouse(SeaMap sea) {
        int ground = height(sea, 0, LIGHT), high = 26;
        for (int dy = ground - 5; dy <= ground + high; dy++) {
            int up = dy - ground;
            double r = up < 0 ? 4.6 : 4.4 - up * 0.055;
            Block wall = up < 0 ? concrete() : up / 5 % 2 == 0 ? PortBlocks.RED_PAINT.get() : PortBlocks.WHITE_PAINT.get();
            for (int a = -5; a <= 5; a++) for (int k = -5; k <= 5; k++) {
                double d = Math.hypot(a, k);
                if (d > r) continue;
                if (up < 0 || up == high) set(a, LIGHT + k, dy, PortBlocks.OLD_PLANKS.get());
                else if (d > r - 1.1) set(a, LIGHT + k, dy, wall);
                else set(a, LIGHT + k, dy, Blocks.AIR);
            }
            // The ladder leans on the wall away from the sea
            if (up >= 0) {
                int back = 1;
                while (Math.hypot(0, back + 1) <= r - 1.1) back++;
                set(0, LIGHT + back, dy, Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, OUT));
                if (up % 5 == 2 && up > 4) set(0, LIGHT - back - 1, dy, PortBlocks.LIT_WINDOW.get());
            }
        }
        for (int dy = 0; dy < 2; dy++) for (int k = 3; k <= 5; k++) hole(0, LIGHT - k, ground + dy);
        int top = ground + high + 1;
        for (int a = -4; a <= 4; a++) for (int k = -4; k <= 4; k++) {
            double d = Math.hypot(a, k);
            if (d <= 4.4 && d > 3.4) set(a, LIGHT + k, top, Blocks.IRON_BARS);
            if (d <= 4.4) set(a, LIGHT + k, top - 1, a == 0 && k == 2 ? Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, OUT) : PortBlocks.OLD_PLANKS.get().defaultBlockState());
            if (d <= 3.2) set(a, LIGHT + k, top + 4, slab(PortBlocks.RED_ROOF_SLAB.get(), d < 2.3));
            if (d <= 1.5) set(a, LIGHT + k, top + 5, slab(PortBlocks.RED_ROOF_SLAB.get(), false));
            if (d <= 1.5) for (int dy = 0; dy < 3; dy++) set(a, LIGHT + k, top + dy, d < 0.5 ? PortBlocks.RUSTY_BEAM.get().defaultBlockState() : PortBlocks.PORT_LAMP.get().defaultBlockState());
        }
        for (int a = -2; a <= 2; a += 4) for (int k = -2; k <= 2; k += 4) for (int dy = 0; dy < 4; dy++) set(a, LIGHT + k, top + dy, PortBlocks.RUSTY_BEAM.get());
        set(0, LIGHT, top + 3, PortBlocks.RUSTY_BEAM.get());
    }
}
