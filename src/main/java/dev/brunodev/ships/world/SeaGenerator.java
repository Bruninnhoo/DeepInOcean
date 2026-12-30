package dev.brunodev.ships.world;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.brunodev.ships.ShipsMod;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.function.BiConsumer;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.levelgen.NoiseColumn;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.FixedBiomeSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.blending.Blender;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import org.jspecify.annotations.Nullable;

/** A sea without end, with an old port in the middle of it: see {@link SeaMap} for what is where, and {@link Port}. */
public final class SeaGenerator extends ChunkGenerator {
    public static final MapCodec<SeaGenerator> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(Biome.CODEC.fieldOf("biome").forGetter(g -> g.biome)).apply(i, i.stable(SeaGenerator::new)));
    /** The sea next to worlds that are something else. */
    public static final ResourceKey<Level> DIMENSION = ResourceKey.create(Registries.DIMENSION, ShipsMod.id("sea"));
    private static final int LOWEST = -64;

    private final Holder<Biome> biome;
    private volatile @Nullable SeaMap map;

    public SeaGenerator(Holder<Biome> biome) {
        super(new FixedBiomeSource(biome));
        this.biome = biome;
    }

    /** The sea of this level; null when it is just some world. */
    public static @Nullable SeaMap map(ServerLevel level) {
        return level.getChunkSource().getGenerator() instanceof SeaGenerator sea ? sea.map(level.getChunkSource().randomState()) : null;
    }

    private SeaMap map(RandomState random) {
        SeaMap known = map;
        if (known != null) return known;
        synchronized (this) {
            if (map == null) map = new SeaMap(random.seed());
            return map;
        }
    }

    @Override
    protected MapCodec<? extends ChunkGenerator> codec() {
        return CODEC;
    }

    @Override
    public ChunkGeneratorStructureState createState(HolderLookup<StructureSet> structureSets, RandomState randomState, long seed) {
        return ChunkGeneratorStructureState.createForFlat(randomState, seed, getOrigin(randomState), biomeSource, Stream.empty());
    }

    @Override
    public CompletableFuture<ChunkAccess> buildTerrain(ChunkAccess chunk, Blender blender, RandomState random, StructureManager structures, WorldGenRegion region, Set<Holder<Biome>> biomes) {
        SeaMap sea = map(random);
        int x0 = chunk.getPos().getMinBlockX(), z0 = chunk.getPos().getMinBlockZ();
        List<SeaMap.Obstacle> obstacles = sea.obstacles(x0, z0, x0 + 15, z0 + 15);
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        BlockState water = Blocks.WATER.defaultBlockState();
        for (int x = x0; x < x0 + 16; x++) for (int z = z0; z < z0 + 16; z++) {
            int ground = sea.ground(x, z);
            for (int y = LOWEST; y <= Math.max(ground, SeaMap.WATER); y++) chunk.setBlockState(pos.set(x, y, z), y > ground ? water : soil(x, y, z, ground));
            for (SeaMap.Obstacle o : obstacles) {
                double top = o.top(x + 0.5, z + 0.5), deep = o.depth(x + 0.5, z + 0.5);
                if (deep <= 0) continue;
                int from = Math.max(ground + 1, (int) Math.ceil(SeaMap.WATER - deep)), to = SeaMap.WATER + (int) Math.floor(top);
                for (int y = from; y <= to; y++) chunk.setBlockState(pos.set(x, y, z), o.rock() ? rock(x, y, z) : ice(x, y, z, to));
            }
        }
        return CompletableFuture.completedFuture(chunk);
    }

    private static double grain(int x, int y, int z) {
        return SeaMap.smoothNoise(y * 31L, x / 3.0, z / 3.0);
    }

    static BlockState soil(int x, int y, int z, int ground) {
        if (y == LOWEST) return Blocks.BEDROCK.defaultBlockState();
        if (y < ground - 2) return Blocks.STONE.defaultBlockState();
        double g = SeaMap.smoothNoise(7, x / 6.0, z / 6.0);
        if (ground < SeaMap.WATER - 1) return (g < 0.35 ? Blocks.GRAVEL : g < 0.75 ? Blocks.SAND : Blocks.STONE).defaultBlockState();
        // The path up to the lighthouse
        if (y == ground && x < -22 && x > -80 && Math.abs(z - 4 * Math.sin(x / 9.0)) < 1.6) return Blocks.GRAVEL.defaultBlockState();
        if (ground < SeaMap.WATER + 2) return (g < 0.5 ? Blocks.GRAVEL : Blocks.STONE).defaultBlockState();
        return y < ground ? Blocks.DIRT.defaultBlockState() : (g < 0.16 ? Blocks.COARSE_DIRT : g < 0.24 ? Blocks.STONE : g < 0.34 ? Blocks.PODZOL : Blocks.GRASS_BLOCK).defaultBlockState();
    }

    private static BlockState rock(int x, int y, int z) {
        double g = grain(x, y, z);
        return (g < 0.35 ? Blocks.COBBLESTONE : g < 0.55 ? Blocks.ANDESITE : g < 0.65 && y > SeaMap.WATER ? Blocks.MOSSY_COBBLESTONE : Blocks.STONE).defaultBlockState();
    }

    private static BlockState ice(int x, int y, int z, int top) {
        if (y == top && y > SeaMap.WATER + 1) return Blocks.SNOW_BLOCK.defaultBlockState();
        return (grain(x, y / 2, z) < 0.22 ? Blocks.BLUE_ICE : Blocks.PACKED_ICE).defaultBlockState();
    }

    @Override
    public void applyBiomeDecoration(WorldGenLevel level, ChunkAccess chunk, StructureManager structures) {
        Port.generate(level, chunk.getPos(), map(level.getLevel().getChunkSource().randomState()));
    }

    /** The ship and the shopkeeper are there from the start. */
    @Override
    public void spawnOriginalMobs(WorldGenRegion region) {
        Port.populate(region, region.getCenter());
    }

    @Override
    public NoiseColumn getBaseColumn(int x, int z, LevelHeightAccessor heights, RandomState random) {
        int ground = map(random).ground(x, z);
        NoiseColumn column = new NoiseColumn(LOWEST, Math.max(ground, SeaMap.WATER) - LOWEST + 1);
        for (int y = LOWEST; y <= ground; y++) column.setSolid(y);
        for (int y = ground + 1; y <= SeaMap.WATER; y++) column.setFluid(y, Blocks.WATER.defaultBlockState());
        return column;
    }

    @Override
    public void addDebugScreenInfo(BiConsumer<String, String> addFact, RandomState random, BlockPos feet, SamplerContext context) {}

    @Override
    public int getMinY() {
        return LOWEST;
    }

    @Override
    public int getGenDepth() {
        return 384;
    }

    @Override
    public int getSeaLevel() {
        return SeaMap.WATER + 1;
    }

    @Override
    public int getSpawnHeight(LevelHeightAccessor heights) {
        return SeaMap.WATER + 3;
    }
}
