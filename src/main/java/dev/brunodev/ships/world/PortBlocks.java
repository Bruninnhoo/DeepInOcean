package dev.brunodev.ships.world;

import dev.brunodev.ships.ShipsMod;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.sounds.BlockSoundSets;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** What the old port is made of. */
public final class PortBlocks {
    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(ShipsMod.MODID);
    private static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, ShipsMod.MODID);

    public static final DeferredBlock<Block> OLD_PLANKS = BLOCKS.registerSimpleBlock("old_planks", p -> wood(p)), CRACKED_CONCRETE = BLOCKS.registerSimpleBlock("cracked_concrete", p -> stone(p)),
        MOSSY_CONCRETE = BLOCKS.registerSimpleBlock("mossy_concrete", p -> stone(p)), CORRUGATED_RUST = BLOCKS.registerSimpleBlock("corrugated_rust", p -> metal(p)),
        WHITE_BOARDS = BLOCKS.registerSimpleBlock("white_boards", p -> wood(p)), BLUE_BOARDS = BLOCKS.registerSimpleBlock("blue_boards", p -> wood(p)), RED_BOARDS = BLOCKS.registerSimpleBlock("red_boards", p -> wood(p)),
        WHITE_PAINT = BLOCKS.registerSimpleBlock("white_paint", p -> stone(p)), RED_PAINT = BLOCKS.registerSimpleBlock("red_paint", p -> stone(p)),
        CONTAINER_RED = BLOCKS.registerSimpleBlock("container_red", p -> metal(p)), CONTAINER_BLUE = BLOCKS.registerSimpleBlock("container_blue", p -> metal(p)), CONTAINER_GREEN = BLOCKS.registerSimpleBlock("container_green", p -> metal(p)),
        LIT_WINDOW = BLOCKS.registerSimpleBlock("lit_window", p -> wood(p).lightLevel(s -> 9));
    public static final DeferredBlock<SlabBlock> OLD_PLANKS_SLAB = BLOCKS.registerBlock("old_planks_slab", SlabBlock::new, p -> wood(p)), CORRUGATED_RUST_SLAB = BLOCKS.registerBlock("corrugated_rust_slab", SlabBlock::new, p -> metal(p)),
        RED_ROOF_SLAB = BLOCKS.registerBlock("red_roof_slab", SlabBlock::new, p -> metal(p)), BLUE_ROOF_SLAB = BLOCKS.registerBlock("blue_roof_slab", SlabBlock::new, p -> metal(p)),
        AWNING_SLAB = BLOCKS.registerBlock("awning_slab", SlabBlock::new, p -> wood(p).sound(BlockSoundSets.WOOL));
    public static final DeferredBlock<RotatedPillarBlock> RUSTY_BEAM = BLOCKS.registerBlock("rusty_beam", RotatedPillarBlock::new, p -> metal(p));
    public static final DeferredBlock<Prop> BOLLARD = prop("bollard", p -> metal(p), true, Shapes.or(Block.box(2, 0, 2, 14, 1.5, 14), Block.box(4, 1.5, 4, 12, 9.2, 12), Block.box(1.5, 9.2, 1.5, 14.5, 12.5, 14.5), Block.box(3.5, 12.5, 3.5, 12.5, 13.6, 12.5))),
        TIRE = prop("tire", p -> wood(p).sound(BlockSoundSets.WOOL), false, Block.box(1, 1, 11, 15, 15, 16)),
        FISH_CRATE = prop("fish_crate", p -> wood(p), true, Block.box(1, 0, 1, 15, 16, 15)),
        NET_PILE = prop("net_pile", p -> wood(p).sound(BlockSoundSets.WOOL), true, Shapes.or(Block.box(1, 0, 1, 15, 2.6, 15), Block.box(3, 2.6, 3, 13, 4.8, 13), Block.box(5, 4.8, 5, 11, 6.6, 11))),
        PORT_LAMP = prop("port_lamp", p -> metal(p).lightLevel(s -> 15), true, Block.box(4, 0, 4, 12, 13, 12)),
        SCALE = prop("scale", p -> metal(p), true, Shapes.or(Block.box(0, 0, 0, 16, 3, 16), Block.box(1, 3, 1, 15, 5, 12), Block.box(6, 3, 13, 10, 7, 15), Block.box(3, 7, 12.5, 13, 16, 15.5))),
        PILING = prop("piling", p -> wood(p), true, Block.box(4, 0, 4, 12, 16, 12)),
        FISH_RACK = prop("fish_rack", p -> wood(p), false, Block.box(0, 0, 6, 16, 16, 10)),
        CRAB_TRAP = prop("crab_trap", p -> wood(p), true, Block.box(1, 0, 1, 15, 16, 15)),
        ROPE_COIL = prop("rope_coil", p -> wood(p).sound(BlockSoundSets.WOOL), true, Block.box(1.5, 0, 1.5, 14.5, 4.6, 14.5)),
        FLOATS = prop("floats", p -> wood(p), false, Block.box(1, 1, 12, 15, 15, 16)),
        STRING_LIGHTS = prop("string_lights", p -> metal(p).lightLevel(s -> 9), false, Block.box(0, 10, 7, 16, 15, 9));
    public static final DeferredBlock<Stovepipe> STOVEPIPE = BLOCKS.registerBlock("stovepipe", Stovepipe::new, p -> metal(p).noOcclusion());

    static {
        for (var block : BLOCKS.getEntries()) ShipsMod.ITEMS.registerSimpleBlockItem(block);
        TABS.register("ships", () -> CreativeModeTab.builder().title(Component.translatable("itemGroup.ships")).icon(() -> new ItemStack(PortBlocks.BOLLARD.get()))
            .displayItems((parameters, output) -> ShipsMod.ITEMS.getEntries().forEach(i -> { if (i.get() != ShipsMod.FISH_BOX.get()) output.accept(i.get()); })).build());
    }

    private PortBlocks() {}

    static boolean isOurs(Block block) {
        return BLOCKS.getEntries().stream().anyMatch(b -> b.get() == block);
    }

    public static void register(IEventBus modBus) {
        BLOCKS.register(modBus);
        TABS.register(modBus);
    }

    private static BlockBehaviour.Properties wood(BlockBehaviour.Properties p) {
        return p.mapColor(MapColor.WOOD).strength(2, 3).sound(BlockSoundSets.WOOD).noLootTable();
    }

    private static BlockBehaviour.Properties metal(BlockBehaviour.Properties p) {
        return p.mapColor(MapColor.TERRACOTTA_ORANGE).strength(3, 6).sound(BlockSoundSets.METAL).noLootTable();
    }

    private static BlockBehaviour.Properties stone(BlockBehaviour.Properties p) {
        return p.mapColor(MapColor.STONE).strength(3, 6).sound(BlockSoundSets.STONE).noLootTable();
    }

    private static DeferredBlock<Prop> prop(String name, java.util.function.UnaryOperator<BlockBehaviour.Properties> kind, boolean solid, VoxelShape north) {
        return BLOCKS.registerBlock(name, p -> new Prop(p, north), p -> solid ? kind.apply(p).noOcclusion() : kind.apply(p).noOcclusion().noCollision());
    }

    /** Something that stands around, and looks to one side. */
    public static class Prop extends HorizontalDirectionalBlock {
        private final java.util.Map<Direction, VoxelShape> shapes;

        Prop(BlockBehaviour.Properties properties, VoxelShape north) {
            super(properties);
            shapes = Shapes.rotateHorizontal(north);
            registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(FACING);
        }

        @Override
        public BlockState getStateForPlacement(BlockPlaceContext context) {
            return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
        }

        @Override
        protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
            return shapes.get(state.getValue(FACING));
        }
    }

    /** Somebody is home, and cooking. */
    public static final class Stovepipe extends Prop {
        Stovepipe(BlockBehaviour.Properties properties) {
            super(properties, Block.box(4, 0, 4, 12, 16, 12));
        }

        @Override
        public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
            if (level.getBlockState(pos.above()).isAir() && random.nextInt(3) == 0) {
                level.addAlwaysVisibleParticle(ParticleTypes.CAMPFIRE_COSY_SMOKE, true, pos.getX() + 0.5, pos.getY() + 1.05, pos.getZ() + 0.5, 0.01, 0.05, 0);
            }
        }
    }
}
