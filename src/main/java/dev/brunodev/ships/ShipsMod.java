package dev.brunodev.ships;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import dev.brunodev.ships.dev.AutoTest;
import dev.brunodev.ships.net.DeckMove;
import dev.brunodev.ships.net.OpenShop;
import dev.brunodev.ships.net.ShipUse;
import dev.brunodev.ships.net.ShopBuy;
import dev.brunodev.ships.net.OpenChart;
import dev.brunodev.ships.net.SetCourse;
import dev.brunodev.ships.net.ShipSync;
import dev.brunodev.ships.net.Steer;
import dev.brunodev.ships.net.SwitchLight;
import dev.brunodev.ships.world.Port;
import dev.brunodev.ships.world.PortBlocks;
import dev.brunodev.ships.world.SeaGenerator;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.component.Consumable;
import net.minecraft.world.item.component.Consumables;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.consume_effects.ApplyStatusEffectsConsumeEffect;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.storage.LevelData;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

@Mod(ShipsMod.MODID)
public class ShipsMod {
    public static final String MODID = "ships";

    public static final DeferredRegister.Entities ENTITIES = DeferredRegister.createEntities(MODID);
    // noUpdateInterval: ShipSync carries the position, at full precision
    public static final DeferredHolder<EntityType<?>, EntityType<ShipEntity>> SHIP = ENTITIES.registerEntityType(
        "ship", ShipEntity::new, MobCategory.MISC, b -> b.sized(1, 1).clientTrackingRange(12).noUpdateInterval().fireImmune());

    public static final DeferredHolder<EntityType<?>, EntityType<Shopkeeper>> SHOPKEEPER = ENTITIES.registerEntityType(
        "shopkeeper", Shopkeeper::new, MobCategory.MISC, b -> b.sized(0.95f, 2.1f).eyeHeight(1.8f).clientTrackingRange(8));

    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(MODID);
    public static final DeferredItem<Item> OIL_CAN = ITEMS.registerSimpleItem("oil_can"), WATER_FILTER = ITEMS.registerSimpleItem("water_filter"),
        MOP = ITEMS.registerSimpleItem("mop", p -> p.stacksTo(1)), RAKE = ITEMS.registerSimpleItem("fish_rake", p -> p.stacksTo(1));
    /** What is left in it is its durability, see Fogo; empty, it does not break. */
    public static final DeferredItem<Item> EXTINGUISHER = ITEMS.registerSimpleItem("fire_extinguisher", p -> p.durability(Fogo.PUFFS));
    public static final DeferredItem<Flashlight> FLASHLIGHT = ITEMS.registerItem("flashlight", Flashlight::new, p -> p.stacksTo(1));
    /** What the crate gives at the pier; how many kilos are in it is in {@link #KILOS}. Nobody runs with it. */
    public static final DeferredItem<Item> FISH_BOX = ITEMS.registerSimpleItem("fish_box", p -> p.stacksTo(1).attributes(ItemAttributeModifiers.builder()
        .add(Attributes.MOVEMENT_SPEED, new AttributeModifier(id("fish_box"), -0.3, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL), EquipmentSlotGroup.HAND).build()));
    /** From the galley: one gives strength, the other comes back up. */
    public static final DeferredItem<Item> STEW = ITEMS.registerSimpleItem("stew", p -> p.food(new FoodProperties.Builder().nutrition(8).saturationModifier(0.8f).alwaysEdible().build(), eaten(MobEffects.STRENGTH, 2400))),
        BURNT_STEW = ITEMS.registerSimpleItem("burnt_stew", p -> p.food(new FoodProperties.Builder().nutrition(3).saturationModifier(0.1f).alwaysEdible().build(), eaten(MobEffects.NAUSEA, 800)));

    public static final DeferredRegister.DataComponents COMPONENTS = DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, MODID);
    /** On fish that are not dead: whether they are lively right now, or stunned for a while. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Boolean>> LIVELY = COMPONENTS.registerComponentType(
        "lively", b -> b.persistent(Codec.BOOL).networkSynchronized(ByteBufCodecs.BOOL));

    /** On a flashlight that is on; one that is off does not have it at all, which is what its model looks at. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Boolean>> LIT = COMPONENTS.registerComponentType(
        "lit", b -> b.persistent(Codec.BOOL).networkSynchronized(ByteBufCodecs.BOOL));

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> KILOS = COMPONENTS.registerComponentType(
        "kilos", b -> b.persistent(Codec.INT).networkSynchronized(ByteBufCodecs.VAR_INT));

    /** What each kilo in a box brings beyond the usual price. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Float>> WORTH = COMPONENTS.registerComponentType(
        "worth", b -> b.persistent(Codec.FLOAT).networkSynchronized(ByteBufCodecs.FLOAT));

    public static final DeferredRegister<ParticleType<?>> PARTICLES = DeferredRegister.create(Registries.PARTICLE_TYPE, MODID);
    /** Water thrown into the air. Seen from further away than the game's particles: the bow is 40 blocks from the bridge. */
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> SPRAY = PARTICLES.register("spray", () -> new SimpleParticleType(true));
    /** The patch that something leaves where it fell into the water. Its speed along X is its size. */
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> FOAM = PARTICLES.register("foam", () -> new SimpleParticleType(true));

    private static final DeferredRegister<MapCodec<? extends ChunkGenerator>> GENERATORS = DeferredRegister.create(Registries.CHUNK_GENERATOR, MODID);
    static {
        GENERATORS.register("sea", () -> SeaGenerator.CODEC);
    }

    private static Consumable eaten(Holder<MobEffect> effect, int ticks) {
        return Consumables.defaultFood().onConsume(new ApplyStatusEffectsConsumeEffect(new MobEffectInstance(effect, ticks))).build();
    }

    public ShipsMod(IEventBus modBus) {
        PortBlocks.register(modBus);
        GENERATORS.register(modBus);
        COMPONENTS.register(modBus);
        ITEMS.register(modBus);
        ENTITIES.register(modBus);
        PARTICLES.register(modBus);
        ShipSounds.ALL.register(modBus);
        modBus.addListener(ShipsMod::registerPayloads);
        modBus.addListener((EntityAttributeCreationEvent event) -> event.put(SHOPKEEPER.get(), Shopkeeper.attributes().build()));
        NeoForge.EVENT_BUS.addListener(ShipsMod::spawnInPort);
        NeoForge.EVENT_BUS.addListener(ShipTicker::onLevelTick);
        NeoForge.EVENT_BUS.addListener(ShipCommand::register);
        NeoForge.EVENT_BUS.addListener(Catch::onPickup);
        NeoForge.EVENT_BUS.addListener(Quay::onClick);
        AutoTest.initServer();
        dev.brunodev.ships.dev.NetTests.init(modBus);
    }

    /** A new world with our sea begins on the quay. */
    private static void spawnInPort(LevelEvent.CreateSpawnPosition event) {
        if (!(event.getLevel() instanceof ServerLevel level) || SeaGenerator.map(level) == null) return;
        BlockPos quay = BlockPos.containing(new Quay(Port.BERTH, Port.OUT).middle());
        event.getSettings().setSpawn(LevelData.RespawnData.of(level.dimension(), quay, Port.OUT.toYRot(), 0));
        level.getGameRules().set(GameRules.RESPAWN_RADIUS, 2, level.getServer());
        event.setCanceled(true);
    }

    public static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(MODID, path);
    }

    private static void registerPayloads(RegisterPayloadHandlersEvent event) {
        event.registrar("1")
            .playToClient(ShipSync.TYPE, ShipSync.CODEC)
            .playToClient(OpenShop.TYPE, OpenShop.CODEC)
            .playToClient(OpenChart.TYPE, OpenChart.CODEC)
            .playToServer(SetCourse.TYPE, SetCourse.CODEC, (p, c) -> p.handle((ServerPlayer) c.player()))
            .playToClient(dev.brunodev.ships.net.Mind.TYPE, dev.brunodev.ships.net.Mind.CODEC)
            .playToServer(ShopBuy.TYPE, ShopBuy.CODEC, (p, c) -> p.handle((ServerPlayer) c.player()))
            .playToServer(SwitchLight.TYPE, SwitchLight.CODEC, (p, c) -> Flashlight.toggle((ServerPlayer) c.player()))
            .playToServer(DeckMove.TYPE, DeckMove.CODEC, (p, c) -> p.handle((ServerPlayer) c.player()))
            .playToServer(ShipUse.TYPE, ShipUse.CODEC, (p, c) -> p.handle((ServerPlayer) c.player()))
            .playToServer(Steer.TYPE, Steer.CODEC, (p, c) -> p.handle((ServerPlayer) c.player()));
    }
}
