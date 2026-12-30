package dev.brunodev.ships.dev;

import dev.brunodev.ships.FishingNet;
import dev.brunodev.ships.Machinery;
import dev.brunodev.ships.Sea;
import dev.brunodev.ships.Catch;
import dev.brunodev.ships.Galley;
import dev.brunodev.ships.Gull;
import dev.brunodev.ships.Slick;
import dev.brunodev.ships.Toilet;
import dev.brunodev.ships.Flashlight;
import dev.brunodev.ships.ShipEntity;
import dev.brunodev.ships.ShipModel;
import dev.brunodev.ships.ShipPose;
import dev.brunodev.ships.ShipShape;
import dev.brunodev.ships.Ships;
import dev.brunodev.ships.ShipsMod;
import dev.brunodev.ships.Tilt;
import dev.brunodev.ships.Waves;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestData;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.util.Prediction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Tests that run without a window: gradlew runGameTestServer. */
public final class NetTests {
    private static final DeferredRegister<Consumer<GameTestHelper>> FUNCTIONS = DeferredRegister.create(Registries.TEST_FUNCTION, ShipsMod.MODID);
    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> FISHING = FUNCTIONS.register("fishing", () -> NetTests::fishing);

    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> UNDERWAY = FUNCTIONS.register("dump_underway", () -> NetTests::dumpUnderway);

    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> WALK = FUNCTIONS.register("walk_aboard", () -> NetTests::walk);

    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> MACHINES = FUNCTIONS.register("machines", () -> NetTests::machines);

    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> WAVE = FUNCTIONS.register("big_wave", () -> NetTests::bigWave);

    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> BOWLING = FUNCTIONS.register("bowling", () -> NetTests::bowling);

    /** With -Dships.tests=a,b only those are run; so the tests can be spread over several servers. */
    private static void add(RegisterGameTestsEvent event, Identifier name, FunctionGameTestInstance test) {
        String only = System.getProperty("ships.tests");
        if (only == null || java.util.List.of(only.split(",")).contains(name.getPath())) event.registerTest(name, test);
    }

    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> SLAM = FUNCTIONS.register("slam", () -> NetTests::slam);
    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> SEA = FUNCTIONS.register("sea", () -> NetTests::sea);

    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> LEAK = FUNCTIONS.register("leak", () -> NetTests::leak);
    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> SLIPPERY = FUNCTIONS.register("slippery", () -> NetTests::slippery);
    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> GALLEY = FUNCTIONS.register("galley", () -> NetTests::galley);
    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> TOILET = FUNCTIONS.register("toilet", () -> NetTests::toilet);
    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> GULL = FUNCTIONS.register("gull", () -> NetTests::gull);
    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> PORT = FUNCTIONS.register("port", () -> NetTests::port);
    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> CRASH = FUNCTIONS.register("crash", () -> NetTests::crash);
    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> OPEN_SEA = FUNCTIONS.register("open_sea", () -> NetTests::openSea);
    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> TIDE = FUNCTIONS.register("tide", () -> NetTests::tide);
    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> ANCHOR = FUNCTIONS.register("anchor", () -> NetTests::anchor);
    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> SNARE = FUNCTIONS.register("snare", () -> NetTests::snare);
    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> COOLER = FUNCTIONS.register("cooler", () -> NetTests::cooler);
    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> PEN = FUNCTIONS.register("pen", () -> NetTests::pen);
    private static final dev.brunodev.ships.Haunting.Status HAUNTED = new dev.brunodev.ships.Haunting.Status(new dev.brunodev.ships.Afogado.Status(new Vec3(1, 6, 2), 40, 4, 7, 8, 55, new Vec3(1, 6.25, 3)),
        new dev.brunodev.ships.Coisa.Status(new Vec3(0, 1, -5), 90, 0.5f, 3, 1.25f, 77, 42, new Vec3(1, 1.5, -6)), new dev.brunodev.ships.Grande.Status(4, new Vec3(11.5, 1, -30), 180, 77, 3, 12, 9), true, 37, new dev.brunodev.ships.Olho.Status(new Vec3(9, 4.5, 60), 0.75f), new dev.brunodev.ships.Imitador.Status(2, 0.5f, 0.25f, 9, 40, 0.75f), new dev.brunodev.ships.Pescador.Status(1, new Vec3(-3, 6, 2), 1, 12, 30, 20), new dev.brunodev.ships.Mergulhador.Status(3, new Vec3(1, 1, -12), 45, 60, 7, 30, 80, new Vec3(1.5, 1, -11.5), 9, false, java.util.List.of(new Vec3(0, 1, -12), new Vec3(-1, 1, -14))));
    private static final dev.brunodev.ships.Fogo.Status BURNING = new dev.brunodev.ships.Fogo.Status(java.util.List.of(new dev.brunodev.ships.Fogo.Flame(new Vec3(-2.75, 6, -14.75), 0.5f)), java.util.List.of(1, 2, 3, 4, 5, 6, 77, 8, 100), java.util.List.of(-1, 17));
    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> FOGO = FUNCTIONS.register("fogo", () -> NetTests::fogo);
    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> EXTINTOR = FUNCTIONS.register("extintor", () -> NetTests::extintor);
    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> FOGO_BREAKS = FUNCTIONS.register("fogo_breaks", () -> NetTests::fogoBreaks);
    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> AFOGADO_MIND = FUNCTIONS.register("afogado_mind", () -> NetTests::afogadoMind);
    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> AFOGADO = FUNCTIONS.register("afogado", () -> NetTests::afogado);
    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> COISA = FUNCTIONS.register("coisa", () -> NetTests::coisa);
    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> GRANDE = FUNCTIONS.register("grande", () -> NetTests::grande);
    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> COISA_MIND = FUNCTIONS.register("coisa_mind", () -> NetTests::coisaMind);
    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> COISA_RISES = FUNCTIONS.register("coisa_rises", () -> NetTests::coisaRises);
    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> ETERNAL_NIGHT = FUNCTIONS.register("eternal_night", () -> NetTests::eternalNight);
    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> NIGHT_TURN = FUNCTIONS.register("night_turn", () -> NetTests::nightTurn);
    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> SANITY = FUNCTIONS.register("sanity", () -> NetTests::sanity);
    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> OLHO = FUNCTIONS.register("olho", () -> NetTests::olho);
    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> SHARK = FUNCTIONS.register("shark", () -> NetTests::shark);
    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> SWIMMING = FUNCTIONS.register("swimming", () -> NetTests::swimming);
    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> SWALLOW = FUNCTIONS.register("swallow", () -> NetTests::swallow);
    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> CARRANCA = FUNCTIONS.register("carranca", () -> NetTests::carranca);
    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> DOORS = FUNCTIONS.register("doors", () -> NetTests::doors);
    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> LIFEBUOY = FUNCTIONS.register("lifebuoy", () -> NetTests::lifebuoy);
    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> FIRST_DAY = FUNCTIONS.register("first_day", () -> NetTests::firstDay);
    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> SOUNDS = FUNCTIONS.register("sounds", () -> NetTests::sounds);
    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> THROTTLE = FUNCTIONS.register("throttle", () -> NetTests::throttle);
    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> FLASHLIGHT = FUNCTIONS.register("flashlight", () -> NetTests::flashlight);
    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> PICK_UP = FUNCTIONS.register("pick_up", () -> NetTests::pickUp);
    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> LAMPS = FUNCTIONS.register("lamps", () -> NetTests::lamps);
    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> TROUBLE = FUNCTIONS.register("trouble", () -> NetTests::trouble);
    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> BOATS = FUNCTIONS.register("boats", () -> NetTests::boats);
    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> AFLOAT = FUNCTIONS.register("afloat", () -> NetTests::afloat);

    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> LIVE = FUNCTIONS.register("live_fish", () -> NetTests::liveFish);

    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> IMITADOR = FUNCTIONS.register("imitador", () -> NetTests::imitador);
    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> MERGULHADOR = FUNCTIONS.register("mergulhador", () -> NetTests::mergulhador);
    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> MERGULHADOR_KILLS = FUNCTIONS.register("mergulhador_kills", () -> NetTests::mergulhadorKills);
    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> PESCADOR = FUNCTIONS.register("pescador", () -> NetTests::pescador);
    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> CARGA = FUNCTIONS.register("carga", () -> NetTests::carga);
    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> CARANGUEJOS = FUNCTIONS.register("caranguejos", () -> NetTests::caranguejos);
    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> NEVOEIRO = FUNCTIONS.register("nevoeiro", () -> NetTests::nevoeiro);
    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> INTRUSO = FUNCTIONS.register("intruso", () -> NetTests::intruso);

    private NetTests() {}

    public static void init(IEventBus modBus) {
        if (FMLEnvironment.isProduction()) return;
        FUNCTIONS.register(modBus);
        modBus.addListener((RegisterGameTestsEvent event) -> {
            var environment = event.registerEnvironment(ShipsMod.id("default"));
            add(event, ShipsMod.id("fishing"), new FunctionGameTestInstance(FISHING.unwrapKey().orElseThrow(),
                new TestData<>(environment, Identifier.withDefaultNamespace("empty"), 900, 0, true)));
            add(event, ShipsMod.id("walk_aboard"), new FunctionGameTestInstance(WALK.unwrapKey().orElseThrow(),
                new TestData<>(event.registerEnvironment(ShipsMod.id("walking")), Identifier.withDefaultNamespace("empty"), 100, 0, true)));
            add(event, ShipsMod.id("machines"), new FunctionGameTestInstance(MACHINES.unwrapKey().orElseThrow(),
                new TestData<>(event.registerEnvironment(ShipsMod.id("machines")), Identifier.withDefaultNamespace("empty"), 900, 0, true)));
            add(event, ShipsMod.id("big_wave"), new FunctionGameTestInstance(WAVE.unwrapKey().orElseThrow(),
                new TestData<>(event.registerEnvironment(ShipsMod.id("wave")), Identifier.withDefaultNamespace("empty"), 400, 0, true)));
            add(event, ShipsMod.id("slam"), new FunctionGameTestInstance(SLAM.unwrapKey().orElseThrow(),
                new TestData<>(event.registerEnvironment(ShipsMod.id("slam")), Identifier.withDefaultNamespace("empty"), 100, 0, true)));
            add(event, ShipsMod.id("sea"), new FunctionGameTestInstance(SEA.unwrapKey().orElseThrow(),
                new TestData<>(event.registerEnvironment(ShipsMod.id("sea")), Identifier.withDefaultNamespace("empty"), 100, 0, true)));
            add(event, ShipsMod.id("leak"), new FunctionGameTestInstance(LEAK.unwrapKey().orElseThrow(),
                new TestData<>(event.registerEnvironment(ShipsMod.id("leak")), Identifier.withDefaultNamespace("empty"), 1000, 0, true)));
            add(event, ShipsMod.id("live_fish"), new FunctionGameTestInstance(LIVE.unwrapKey().orElseThrow(),
                new TestData<>(event.registerEnvironment(ShipsMod.id("live_fish")), Identifier.withDefaultNamespace("empty"), 1000, 0, true)));
            add(event, ShipsMod.id("slippery"), new FunctionGameTestInstance(SLIPPERY.unwrapKey().orElseThrow(),
                new TestData<>(event.registerEnvironment(ShipsMod.id("slippery")), Identifier.withDefaultNamespace("empty"), 500, 0, true)));
            add(event, ShipsMod.id("galley"), new FunctionGameTestInstance(GALLEY.unwrapKey().orElseThrow(),
                new TestData<>(event.registerEnvironment(ShipsMod.id("galley")), Identifier.withDefaultNamespace("empty"), 1200, 0, true)));
            add(event, ShipsMod.id("toilet"), new FunctionGameTestInstance(TOILET.unwrapKey().orElseThrow(),
                new TestData<>(event.registerEnvironment(ShipsMod.id("toilet")), Identifier.withDefaultNamespace("empty"), 600, 0, true)));
            add(event, ShipsMod.id("gull"), new FunctionGameTestInstance(GULL.unwrapKey().orElseThrow(),
                new TestData<>(event.registerEnvironment(ShipsMod.id("gull")), Identifier.withDefaultNamespace("empty"), 3000, 0, true)));
            add(event, ShipsMod.id("port"), new FunctionGameTestInstance(PORT.unwrapKey().orElseThrow(),
                new TestData<>(event.registerEnvironment(ShipsMod.id("port")), Identifier.withDefaultNamespace("empty"), 2000, 0, true)));
            add(event, ShipsMod.id("crash"), new FunctionGameTestInstance(CRASH.unwrapKey().orElseThrow(),
                new TestData<>(event.registerEnvironment(ShipsMod.id("crash")), Identifier.withDefaultNamespace("empty"), 500, 0, true)));
            add(event, ShipsMod.id("open_sea"), new FunctionGameTestInstance(OPEN_SEA.unwrapKey().orElseThrow(),
                new TestData<>(event.registerEnvironment(ShipsMod.id("open_sea")), Identifier.withDefaultNamespace("empty"), 200, 0, true)));
            add(event, ShipsMod.id("tide"), new FunctionGameTestInstance(TIDE.unwrapKey().orElseThrow(),
                new TestData<>(event.registerEnvironment(ShipsMod.id("tide")), Identifier.withDefaultNamespace("empty"), 1100, 0, true)));
            add(event, ShipsMod.id("anchor"), new FunctionGameTestInstance(ANCHOR.unwrapKey().orElseThrow(),
                new TestData<>(event.registerEnvironment(ShipsMod.id("anchor")), Identifier.withDefaultNamespace("empty"), 3000, 0, true)));
            add(event, ShipsMod.id("snare"), new FunctionGameTestInstance(SNARE.unwrapKey().orElseThrow(),
                new TestData<>(event.registerEnvironment(ShipsMod.id("snare")), Identifier.withDefaultNamespace("empty"), 1500, 0, true)));
            add(event, ShipsMod.id("cooler"), new FunctionGameTestInstance(COOLER.unwrapKey().orElseThrow(),
                new TestData<>(event.registerEnvironment(ShipsMod.id("cooler")), Identifier.withDefaultNamespace("empty"), 1500, 0, true)));
            add(event, ShipsMod.id("pen"), new FunctionGameTestInstance(PEN.unwrapKey().orElseThrow(),
                new TestData<>(event.registerEnvironment(ShipsMod.id("pen")), Identifier.withDefaultNamespace("empty"), 1500, 0, true)));
            add(event, ShipsMod.id("doors"), new FunctionGameTestInstance(DOORS.unwrapKey().orElseThrow(),
                new TestData<>(event.registerEnvironment(ShipsMod.id("doors")), Identifier.withDefaultNamespace("empty"), 600, 0, true)));
            add(event, ShipsMod.id("afogado_mind"), new FunctionGameTestInstance(AFOGADO_MIND.unwrapKey().orElseThrow(),
                new TestData<>(event.registerEnvironment(ShipsMod.id("afogado_mind")), Identifier.withDefaultNamespace("empty"), 3400, 0, true)));
            add(event, ShipsMod.id("afogado"), new FunctionGameTestInstance(AFOGADO.unwrapKey().orElseThrow(),
                new TestData<>(event.registerEnvironment(ShipsMod.id("afogado")), Identifier.withDefaultNamespace("empty"), 2400, 0, true)));
            add(event, ShipsMod.id("coisa"), new FunctionGameTestInstance(COISA.unwrapKey().orElseThrow(),
                new TestData<>(event.registerEnvironment(ShipsMod.id("coisa")), Identifier.withDefaultNamespace("empty"), 3100, 0, true)));
            add(event, ShipsMod.id("grande"), new FunctionGameTestInstance(GRANDE.unwrapKey().orElseThrow(),
                new TestData<>(event.registerEnvironment(ShipsMod.id("grande")), Identifier.withDefaultNamespace("empty"), 2300, 0, true)));
            add(event, ShipsMod.id("coisa_mind"), new FunctionGameTestInstance(COISA_MIND.unwrapKey().orElseThrow(),
                new TestData<>(event.registerEnvironment(ShipsMod.id("coisa_mind")), Identifier.withDefaultNamespace("empty"), 1700, 0, true)));
            add(event, ShipsMod.id("coisa_rises"), new FunctionGameTestInstance(COISA_RISES.unwrapKey().orElseThrow(),
                new TestData<>(event.registerEnvironment(ShipsMod.id("coisa_rises")), Identifier.withDefaultNamespace("empty"), 1500, 0, true)));
            add(event, ShipsMod.id("eternal_night"), new FunctionGameTestInstance(ETERNAL_NIGHT.unwrapKey().orElseThrow(),
                new TestData<>(event.registerEnvironment(ShipsMod.id("eternal_night")), Identifier.withDefaultNamespace("empty"), 60, 0, true)));
            add(event, ShipsMod.id("night_turn"), new FunctionGameTestInstance(NIGHT_TURN.unwrapKey().orElseThrow(),
                new TestData<>(event.registerEnvironment(ShipsMod.id("night_turn")), Identifier.withDefaultNamespace("empty"), 400, 0, true)));
            add(event, ShipsMod.id("sanity"), new FunctionGameTestInstance(SANITY.unwrapKey().orElseThrow(),
                new TestData<>(event.registerEnvironment(ShipsMod.id("sanity")), Identifier.withDefaultNamespace("empty"), 900, 0, true)));
            add(event, ShipsMod.id("olho"), new FunctionGameTestInstance(OLHO.unwrapKey().orElseThrow(),
                new TestData<>(event.registerEnvironment(ShipsMod.id("olho")), Identifier.withDefaultNamespace("empty"), 1100, 0, true)));
            add(event, ShipsMod.id("shark"), new FunctionGameTestInstance(SHARK.unwrapKey().orElseThrow(),
                new TestData<>(event.registerEnvironment(ShipsMod.id("shark")), Identifier.withDefaultNamespace("empty"), 3500, 0, true)));
            add(event, ShipsMod.id("swimming"), new FunctionGameTestInstance(SWIMMING.unwrapKey().orElseThrow(),
                new TestData<>(event.registerEnvironment(ShipsMod.id("swimming")), Identifier.withDefaultNamespace("empty"), 700, 0, true)));
            add(event, ShipsMod.id("swallow"), new FunctionGameTestInstance(SWALLOW.unwrapKey().orElseThrow(),
                new TestData<>(event.registerEnvironment(ShipsMod.id("swallow")), Identifier.withDefaultNamespace("empty"), 800, 0, true)));
            add(event, ShipsMod.id("carranca"), new FunctionGameTestInstance(CARRANCA.unwrapKey().orElseThrow(),
                new TestData<>(event.registerEnvironment(ShipsMod.id("carranca")), Identifier.withDefaultNamespace("empty"), 1500, 0, true)));
            add(event, ShipsMod.id("imitador"), new FunctionGameTestInstance(IMITADOR.unwrapKey().orElseThrow(),
                new TestData<>(event.registerEnvironment(ShipsMod.id("imitador")), Identifier.withDefaultNamespace("empty"), 1300, 0, true)));
            add(event, ShipsMod.id("mergulhador"), new FunctionGameTestInstance(MERGULHADOR.unwrapKey().orElseThrow(),
                new TestData<>(event.registerEnvironment(ShipsMod.id("mergulhador")), Identifier.withDefaultNamespace("empty"), 4000, 0, true)));
            add(event, ShipsMod.id("mergulhador_kills"), new FunctionGameTestInstance(MERGULHADOR_KILLS.unwrapKey().orElseThrow(),
                new TestData<>(event.registerEnvironment(ShipsMod.id("mergulhador_kills")), Identifier.withDefaultNamespace("empty"), 3500, 0, true)));
            add(event, ShipsMod.id("pescador"), new FunctionGameTestInstance(PESCADOR.unwrapKey().orElseThrow(),
                new TestData<>(event.registerEnvironment(ShipsMod.id("pescador")), Identifier.withDefaultNamespace("empty"), 1300, 0, true)));
            add(event, ShipsMod.id("fogo"), new FunctionGameTestInstance(FOGO.unwrapKey().orElseThrow(),
                new TestData<>(event.registerEnvironment(ShipsMod.id("fogo")), Identifier.withDefaultNamespace("empty"), 7000, 0, true)));
            add(event, ShipsMod.id("extintor"), new FunctionGameTestInstance(EXTINTOR.unwrapKey().orElseThrow(),
                new TestData<>(event.registerEnvironment(ShipsMod.id("extintor")), Identifier.withDefaultNamespace("empty"), 1500, 0, true)));
            add(event, ShipsMod.id("fogo_breaks"), new FunctionGameTestInstance(FOGO_BREAKS.unwrapKey().orElseThrow(),
                new TestData<>(event.registerEnvironment(ShipsMod.id("fogo_breaks")), Identifier.withDefaultNamespace("empty"), 1500, 0, true)));
            add(event, ShipsMod.id("carga"), new FunctionGameTestInstance(CARGA.unwrapKey().orElseThrow(),
                new TestData<>(event.registerEnvironment(ShipsMod.id("carga")), Identifier.withDefaultNamespace("empty"), 1300, 0, true)));
            add(event, ShipsMod.id("caranguejos"), new FunctionGameTestInstance(CARANGUEJOS.unwrapKey().orElseThrow(),
                new TestData<>(event.registerEnvironment(ShipsMod.id("caranguejos")), Identifier.withDefaultNamespace("empty"), 1700, 0, true)));
            add(event, ShipsMod.id("nevoeiro"), new FunctionGameTestInstance(NEVOEIRO.unwrapKey().orElseThrow(),
                new TestData<>(event.registerEnvironment(ShipsMod.id("nevoeiro")), Identifier.withDefaultNamespace("empty"), 1700, 0, true)));
            add(event, ShipsMod.id("intruso"), new FunctionGameTestInstance(INTRUSO.unwrapKey().orElseThrow(),
                new TestData<>(event.registerEnvironment(ShipsMod.id("intruso")), Identifier.withDefaultNamespace("empty"), 1700, 0, true)));
            add(event, ShipsMod.id("lifebuoy"), new FunctionGameTestInstance(LIFEBUOY.unwrapKey().orElseThrow(),
                new TestData<>(event.registerEnvironment(ShipsMod.id("lifebuoy")), Identifier.withDefaultNamespace("empty"), 1500, 0, true)));
            add(event, ShipsMod.id("first_day"), new FunctionGameTestInstance(FIRST_DAY.unwrapKey().orElseThrow(),
                new TestData<>(event.registerEnvironment(ShipsMod.id("first_day")), Identifier.withDefaultNamespace("empty"), 600, 0, true)));
            add(event, ShipsMod.id("sounds"), new FunctionGameTestInstance(SOUNDS.unwrapKey().orElseThrow(),
                new TestData<>(event.registerEnvironment(ShipsMod.id("sounds")), Identifier.withDefaultNamespace("empty"), 100, 0, true)));
            add(event, ShipsMod.id("throttle"), new FunctionGameTestInstance(THROTTLE.unwrapKey().orElseThrow(),
                new TestData<>(event.registerEnvironment(ShipsMod.id("throttle")), Identifier.withDefaultNamespace("empty"), 300, 0, true)));
            add(event, ShipsMod.id("flashlight"), new FunctionGameTestInstance(FLASHLIGHT.unwrapKey().orElseThrow(),
                new TestData<>(event.registerEnvironment(ShipsMod.id("flashlight")), Identifier.withDefaultNamespace("empty"), 300, 0, true)));
            add(event, ShipsMod.id("pick_up"), new FunctionGameTestInstance(PICK_UP.unwrapKey().orElseThrow(),
                new TestData<>(event.registerEnvironment(ShipsMod.id("pick_up")), Identifier.withDefaultNamespace("empty"), 500, 0, true)));
            add(event, ShipsMod.id("lamps"), new FunctionGameTestInstance(LAMPS.unwrapKey().orElseThrow(),
                new TestData<>(event.registerEnvironment(ShipsMod.id("lamps")), Identifier.withDefaultNamespace("empty"), 300, 0, true)));
            add(event, ShipsMod.id("trouble"), new FunctionGameTestInstance(TROUBLE.unwrapKey().orElseThrow(),
                new TestData<>(event.registerEnvironment(ShipsMod.id("trouble")), Identifier.withDefaultNamespace("empty"), 200, 0, true)));
            add(event, ShipsMod.id("boats"), new FunctionGameTestInstance(BOATS.unwrapKey().orElseThrow(),
                new TestData<>(event.registerEnvironment(ShipsMod.id("boats")), Identifier.withDefaultNamespace("empty"), 1000, 0, true)));
            add(event, ShipsMod.id("afloat"), new FunctionGameTestInstance(AFLOAT.unwrapKey().orElseThrow(),
                new TestData<>(event.registerEnvironment(ShipsMod.id("afloat")), Identifier.withDefaultNamespace("empty"), 1000, 0, true)));
            add(event, ShipsMod.id("bowling"), new FunctionGameTestInstance(BOWLING.unwrapKey().orElseThrow(),
                new TestData<>(event.registerEnvironment(ShipsMod.id("bowling")), Identifier.withDefaultNamespace("empty"), 400, 0, true)));
            add(event, ShipsMod.id("dump_underway"), new FunctionGameTestInstance(UNDERWAY.unwrapKey().orElseThrow(),
                new TestData<>(event.registerEnvironment(ShipsMod.id("underway")), Identifier.withDefaultNamespace("empty"), 900, 0, true)));
        });
    }

    private static java.util.List<ItemEntity> lively(ShipEntity ship, ServerLevel level) {
        return level.getEntitiesOfClass(ItemEntity.class, ship.getBoundingBox(), i -> i.getItem().has(ShipsMod.LIVELY.get()));
    }

    /** How many living fish those are: while they are calm, equal ones that lie together may end up in one stack, as items do. */
    private static int count(java.util.List<ItemEntity> fish) {
        return fish.stream().mapToInt(i -> i.getItem().getCount()).sum();
    }

    /** Fish hop, get away and slip out of pockets; the tuna slaps, is calmed with a blow, and two carry it to the hatch. */
    private static void liveFish(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ShipEntity ship = tank(helper, level, 18, 9);
        dev.brunodev.ships.Catch fish = ship.fish();
        BlockPos tuna = dev.brunodev.ships.Catch.TUNA;
        ServerPlayer ana = helper.makeMockServerPlayerInLevel(), bia = helper.makeMockServerPlayerInLevel();
        for (ServerPlayer p : java.util.List.of(ana, bia)) p.setGameMode(GameType.SURVIVAL);
        int[] gone = new int[1];
        helper.runAfterDelay(5, () -> {
            seat(ship, ana, new Vec3(3, 6, 8));
            seat(ship, bia, new Vec3(3, 6, 9));
            fish.calm = false;
            fish.land(level, ship, 8, true);
            fish.calm = true;
            helper.assertValueEqual(lively(ship, level).size(), 8, "living fish, each by itself");
        });
        helper.runAfterDelay(90, () -> {
            helper.assertValueEqual(count(lively(ship, level)), 8, "living fish");
            Vec3 at = fish.status().tuna().at();
            helper.assertTrue(Math.abs(at.y - 6.2) < 0.05, "the tuna should lie on the deck, is at " + at);
            // Over the side goes one
            ItemEntity one = lively(ship, level).stream().filter(i -> i.getItem().getCount() == 1).findFirst().orElseThrow();
            gone[0] = one.getId();
            fish.leave(ship, one, new Vec3(-5.4, 6, 3));
            // A slap
            for (int i = 0; i < 40 && !ship.isDown(ana.getId()); i++) {
                Vec3 t = fish.status().tuna().at();
                seat(ship, ana, new Vec3(t.x + 0.8, 6, t.z));
                fish.hop(level, ship, level.getRandom());
            }
            helper.assertTrue(ship.isDown(ana.getId()) && !ship.isDown(bia.getId()), "the tuna should knock over who stands next to it");
        });
        helper.runAfterDelay(200, () -> {
            helper.assertTrue(level.getEntity(gone[0]) == null, "the fish should be back in the sea");
            helper.assertValueEqual(count(lively(ship, level)), 7, "the others stay");
            // Or the carriers might pick up one that landed on their way
            for (ItemEntity one : lively(ship, level)) one.setPickUpDelay(20);
            Vec3 t = fish.status().tuna().at();
            // The boxes may be on one side of it
            Vec3 side = java.util.stream.Stream.of(new Vec3(1, 0, 0), new Vec3(-1, 0, 0), new Vec3(0, 0, 1), new Vec3(0, 0, -1)).filter(v -> free(ShipShape.get(), new Vec3(t.x, 6, t.z).add(v.scale(1.3)))).findFirst().orElseThrow();
            seat(ship, ana, new Vec3(t.x, 6, t.z).add(side.scale(1.3)));
            seat(ship, bia, new Vec3(3, 6, 9));
            ana.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, ship.pose().toWorld(t));
            ship.use(ana, dev.brunodev.ships.Catch.HIT, true);
            helper.assertTrue(fish.status().stunned(), "a blow should calm the tuna");
            // Together to the hatch
            seat(ship, ana, new Vec3(t.x + 0.8, 6, t.z));
            seat(ship, bia, new Vec3(t.x - 0.8, 6, t.z));
            ship.use(ana, tuna, true);
            ship.use(bia, tuna, true);
        });
        helper.runAfterDelay(203, () -> {
            helper.assertTrue(fish.carries(ana.getId()) && fish.carries(bia.getId()) && !fish.status().tuna().flat(), "two should lift the tuna");
            for (ServerPlayer p : java.util.List.of(ana, bia)) ship.riders().get(p.getId()).local = new Vec3(p == ana ? -0.8 : 0.8, 6, -4.9);
        });
        helper.runAfterDelay(206, () -> {
            ship.use(ana, ShipShape.get().part("hatch"), true);
            helper.assertTrue(ship.cooler().status().head() == 0 && fish.carries(ana.getId()), "the hatch is closed");
            ship.use(ana, tuna, true);
            helper.assertTrue(!fish.carries(ana.getId()) && fish.status().tuna().flat(), "a click lets go");
            ana.getInventory().clearContent();
            ship.use(ana, ShipShape.get().part("hatch"), true);
            ship.use(ana, tuna, true);
            ship.use(bia, tuna, true);
        });
        helper.runAfterDelay(209, () -> {
            ship.use(bia, ShipShape.get().part("hatch"), true);
            helper.assertTrue(ship.cooler().status().head() + ship.cargo() == dev.brunodev.ships.Catch.WORTH && fish.status().tuna() == null, "the tuna should be on the conveyor: " + ship.cooler().status());
            ship.doors().setHatch(level, ship, false);
            ship.cooler().empty();
            ship.stow(10 - ship.cargo());
            helper.assertTrue(bia.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED) > 0.09, "hands are free again");
            // Pockets
            ItemStack nine = new ItemStack(Items.COD, 9);   // with fewer, all may die in the crate before one jumps
            nine.set(ShipsMod.LIVELY.get(), true);
            seat(ship, ana, new Vec3(2.2, 6, -5));
            ana.getInventory().add(nine.copy());
            helper.assertTrue(fish.slip(level, ship, ana) && ana.getInventory().countItem(Items.COD) == 8, "one should slip away");
            AutoTest.LOG.info("[LIVE] {} fish in {} stacks", count(lively(ship, level)), lively(ship, level).size());
            helper.assertValueEqual(count(lively(ship, level)), 8, "living fish aboard");
            ship.use(ana, ShipShape.CRATE, true);
            ship.use(ana, ShipShape.CRATE, true);
            helper.assertValueEqual(ship.cargo(), 18, "fish in the crate");
            seat(ship, ana, new Vec3(0, 11, -15));
            seat(ship, bia, new Vec3(1, 11, -15));
            fish.calm = false;   // from here on they do as they like
        });
        helper.runAfterDelay(800, () -> {
            helper.assertTrue(ship.cargo() < 18 && ship.cargo() >= 10, "some should have jumped out of the open crate, but no more than were alive: " + ship.cargo());
            int left = lively(ship, level).size();
            AutoTest.LOG.info("[LIVE] {} lively of {} on deck, crate {}", left, fishOnDeck(ship, level), ship.cargo());
            helper.assertTrue(left > 0, "not all of them should get away within half a minute");
            helper.assertTrue(level.getEntitiesOfClass(ItemEntity.class, ship.getBoundingBox(), i -> ship.riders().containsKey(i.getId())).stream().allMatch(i -> i.getItem().getCount() == 1 && Math.abs(ship.pose().toLocal(i.position()).x) < ShipModel.halfWidth(ship.pose().toLocal(i.position()).z, 6) && ship.pose().toLocal(i.position()).y > 0.9), "every fish aboard, but for those on their way over the side, should be on the deck or next to the tank, by itself");
            ship.discard();
            helper.succeed();
        });
    }

    /** A pipe bursts, two carry the plate there, one falls, they try again, hold and hammer, and pump the water out. */
    private static void leak(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ShipEntity ship = tank(helper, level, 18, 9);
        dev.brunodev.ships.Leaks leaks = ship.leaks();
        ShipShape shape = ShipShape.get();
        for (int i = 0; i < Machinery.COUNT; i++) ship.machinery().setCondition(i, 1);
        ServerPlayer ana = helper.makeMockServerPlayerInLevel(), bia = helper.makeMockServerPlayerInLevel();
        for (ServerPlayer p : java.util.List.of(ana, bia)) p.setGameMode(GameType.SURVIVAL);
        BlockPos plate = dev.brunodev.ships.Leaks.PLATE, valve = shape.part("leak1");

        reach(helper, new Vec3(1.8, 6, -21.9), new Vec3(0.9, 6.8, -21.9), "plates");
        reach(helper, new Vec3(-3, 1, -11.4), new Vec3(-4, 1.8, -11.4), "pump");
        for (Vec3 feet : new Vec3[] {new Vec3(0.5, 1, -22.7), new Vec3(-0.5, 1, -22.7)}) reach(helper, feet, new Vec3(0, 2.2, -23.7), "leak0");
        for (Vec3 feet : new Vec3[] {new Vec3(0, 1, -7.7), new Vec3(0, 1, -8.9)}) reach(helper, feet, new Vec3(-0.75, 2.2, -8.3), "leak1");
        for (Vec3 feet : new Vec3[] {new Vec3(0.5, 1, 18.9), new Vec3(-0.5, 1, 18.9)}) reach(helper, feet, new Vec3(0, 2.2, 19.7), "leak2");
        float[] before = new float[1];
        helper.runAfterDelay(5, () -> {
            Villager legs = new Villager(EntityTypes.VILLAGER, level);
            legs.setNoAi(true);
            legs.setPos(ship.pose().toWorld(new Vec3(0, 1, -16)));
            path(helper, ship, legs, new double[][] {{0, 1, -22.3}, {0.5, 1, -22.7}, {-0.5, 1, -22.7}, {0, 1, -22.3}, {0, 1, -11.2}, {-3, 1, -11.4}, {0, 1, -11.2}, {0, 1, -7.7}, {0, 1, 15.3}, {0.5, 1, 18.9}, {-0.5, 1, 18.9}});
            // Whoever stands before the pipe is swept away
            seat(ship, ana, new Vec3(0.2, 1, -8.3));
            seat(ship, bia, new Vec3(1.9, 6, -22.2));
            leaks.burst(level, ship, 1);
            helper.assertTrue(ship.isDown(ana.getId()) && !ship.isDown(bia.getId()), "the gush should knock over who is there, and nobody else");
            // One alone gets nowhere with it
            ship.use(bia, shape.part("plates"), true);
            helper.assertTrue(leaks.carries(bia.getId()), "should have one end");
        });
        helper.runAfterDelay(30, () -> {
            before[0] = leaks.level();
            helper.assertTrue(before[0] > 0.005f, "water should rise, is " + before[0]);
            helper.assertTrue(leaks.status().plate().flat(), "one person should not lift the plate");
            ship.use(bia, shape.part("breaker1"), true);
            helper.assertTrue(!leaks.carries(bia.getId()), "a click lets go");
        });
        // By now Ana is up again: both carry it, along the passage and around a corner
        helper.runAfterDelay(120, () -> {
            helper.assertTrue(!ship.isDown(ana.getId()), "should be up again");
            seat(ship, ana, new Vec3(1.9, 6, -20.8));
            seat(ship, bia, new Vec3(1.9, 6, -22.4));
            ship.use(ana, shape.part("plates"), true);
            ship.use(bia, plate, true);
        });
        helper.runAfterDelay(122, () -> {
            helper.assertTrue(leaks.carries(ana.getId()) && leaks.carries(bia.getId()) && !leaks.status().plate().flat(), "two should lift the plate");
            helper.assertTrue(ana.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED) < 0.08, "it should be heavy");
        });
        for (int t = 123; t < 160; t++) {
            double z = -20.8 + (t - 123) * 0.1;
            helper.runAfterDelay(t, () -> {
                seat(ship, ana, new Vec3(1.9, 6, z));
                seat(ship, bia, new Vec3(1.9, 6, z - 1.6));
            });
        }
        helper.runAfterDelay(161, () -> {
            Vec3 at = leaks.status().plate().at();
            helper.assertTrue(at.distanceTo(new Vec3(1.9, 6.8, -18)) < 0.3, "the plate should come along, is at " + at);
            // One falls: down goes the plate, and the other one
            ship.knock(level, ana, new Vec3(0, 0, 1));
            helper.assertTrue(leaks.status().plate().flat() && ship.isDown(bia.getId()), "the other end should go down, too");
            helper.assertTrue(Math.abs(leaks.status().plate().at().y - 6.06) < 0.1, "should lie on the floor, is at " + leaks.status().plate().at());
            helper.assertTrue(ana.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED) > 0.09, "hands are free again");
        });
        // Carried down to the leak: put against it, held by one only, then hammered
        helper.runAfterDelay(270, () -> {
            Vec3 at = leaks.status().plate().at();
            seat(ship, ana, new Vec3(at.x, 6, at.z + 0.8));
            seat(ship, bia, new Vec3(at.x, 6, at.z - 0.8));
            ship.use(ana, plate, true);
            ship.use(bia, plate, true);
        });
        // Jumps to the engine room, both in the same tick, as nobody could walk there in time
        helper.runAfterDelay(275, () -> {
            for (ServerPlayer p : java.util.List.of(ana, bia)) ship.riders().get(p.getId()).local = new Vec3(0, 1, p == ana ? -7.6 : -9.2);
        });
        helper.runAfterDelay(280, () -> {
            ship.use(ana, valve, true);
            helper.assertValueEqual(leaks.status().fitted(), 1, "leak with the plate on it");
        });
        for (int t = 280; t < 560; t += 5) {
            int at = t;
            helper.runAfterDelay(t, () -> {
                if (at > 320 && at < 340 || at >= 440) return;
                ship.use(ana, valve, false);
                if (at >= 340) ship.use(bia, valve, false);
            });
        }
        helper.runAfterDelay(320, () -> {
            helper.assertTrue(leaks.status().work() == 0, "holding alone does not repair it");
            before[0] = leaks.level();
        });
        helper.runAfterDelay(460, () -> {
            helper.assertTrue(!leaks.any() && leaks.status().patched() == 2, "should be repaired: " + leaks.status());
            helper.assertTrue(leaks.status().plate() == null, "the plate is used up");
            leaks.setLevel(0.3f);
            seat(ship, ana, new Vec3(-3, 1, -11.4));
        });
        for (int t = 465; t < 560; t += 5) helper.runAfterDelay(t, () -> ship.use(ana, shape.part("pump"), false));
        helper.runAfterDelay(560, () -> {
            helper.assertTrue(leaks.level() < 0.25f, "pumping should help, still " + leaks.level());
            // Too much of it stops the engines
            leaks.setLevel(1.5f);
        });
        helper.runAfterDelay(775, () -> {
            helper.assertTrue(ship.machinery().isBroken(0) && ship.machinery().isBroken(1), "engines under water should stop");
            ship.discard();
            helper.succeed();
        });
    }

    /** From the land over the pier aboard, fish to the scale, parts to the shelves, out and back, and thrown out in the end. */
    private static void port(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ShipEntity ship = tank(helper, level, 34, 9);
        BlockPos o = helper.absolutePos(BlockPos.ZERO);
        ship.setPos(o.getX() + 0.5, ship.getY(), ship.getZ() + 0.5);
        int water = o.getY() + 9;
        dev.brunodev.ships.Contract contract = ship.contract();
        ShipShape shape = ShipShape.get();
        ServerPlayer ana = helper.makeMockServerPlayerInLevel();
        ana.setGameMode(GameType.SURVIVAL);
        helper.assertTrue(contract.spares(0) == -1, "without a port parts never run out");
        BlockPos berth = new BlockPos(o.getX(), water + 3, o.getZ() - 30);
        dev.brunodev.ships.world.Port.place(level, berth, 33);
        dev.brunodev.ships.Quay quay = new dev.brunodev.ships.Quay(berth, dev.brunodev.ships.world.Port.OUT);
        dev.brunodev.ships.Shopkeeper keeper = level.getEntitiesOfClass(dev.brunodev.ships.Shopkeeper.class, new net.minecraft.world.phys.AABB(berth).inflate(40)).getFirst();
        contract.sign(quay);
        for (int i = 0; i < Machinery.COUNT; i++) ship.machinery().setCondition(i, 1);
        helper.runAfterDelay(5, () -> {
            helper.assertTrue(contract.isDocked(), "a new ship lies at its pier");
            double floor = quay.middle().y - ship.getY();
            Villager legs = new Villager(EntityTypes.VILLAGER, level);
            legs.setNoAi(true);
            legs.setPos(ship.pose().toWorld(new Vec3(-20, floor, 0)));
            path(helper, ship, legs, new double[][] {{-10, floor, 0}, {-8, floor, 3}});
            for (int i = 0; i < 40; i++) legs.move(MoverType.SELF, new Vec3(0.1, -0.1, 0));
            Vec3 at = ship.pose().toLocal(legs.position());
            helper.assertTrue(at.x > -5.5 && Math.abs(at.y - 6) < 0.1, "should walk aboard, is at " + at);
            legs.discard();
            helper.assertTrue(level.getBlockEntity(quay.at(dev.brunodev.ships.Quay.BOARD_A, dev.brunodev.ships.Quay.BOARD_K, 1)) instanceof net.minecraft.world.level.block.entity.SignBlockEntity s && s.getText(net.minecraft.world.level.block.entity.SignTextSlot.FRONT).getMessages(false).get(1).getString().equals("0/150 kg"), "the board says how much");
            // Spares: counted, and put back with a second click
            seat(ship, ana, new Vec3(3, 6, -22.4));
            ship.use(ana, shape.part("oil"), true);
            helper.assertTrue(contract.spares(0) == 1 && ana.getInventory().countItem(ShipsMod.OIL_CAN.get()) == 1, "one oil can less on the shelf");
            ship.use(ana, shape.part("oil"), true);
            helper.assertTrue(contract.spares(0) == 2 && ana.getInventory().countItem(ShipsMod.OIL_CAN.get()) == 0, "and back");
            for (int i = 0; i < 3; i++) {
                ship.use(ana, shape.part("oil"), true);
                ana.getInventory().clearContent();
            }
            helper.assertTrue(contract.spares(0) == 0, "they run out");
            trade(ship, ana, keeper);
            helper.assertTrue(contract.spares(0) == 0, "nothing for nothing");
            // Fish: a box at a time from the crate to the scale
            ship.stow(170);
            seat(ship, ana, new Vec3(2.2, 6, -5));
            ship.use(ana, shape.part("hatch"), true);
            ship.use(ana, shape.part("hatch"), true);
            helper.assertTrue(ship.cargo() == 145 && ana.getMainHandItem().is(ShipsMod.FISH_BOX.get()), "a box in the hand, tank " + ship.cargo());
            ship.use(ana, shape.part("hatch"), true);
            helper.assertTrue(ship.cargo() == 145 && dev.brunodev.ships.Doors.isHatchOpen(ship.doors().bits()), "still open, and one box at a time");
        });
        helper.runAfterDelay(8, () -> {
            helper.assertTrue(!ana.getMainHandItem().getOrDefault(net.minecraft.core.component.DataComponents.ATTRIBUTE_MODIFIERS, net.minecraft.world.item.component.ItemAttributeModifiers.EMPTY).modifiers().isEmpty(), "it should be heavy");
            for (int i = 0; i < 6; i++) {
                helper.assertTrue(contract.delivered() == i * 25, "on the scale: " + contract.delivered());
                weigh(ana, quay.scale());
                if (i < 3) ship.use(ana, shape.part("hatch"), true);
                else if (i < 5) {
                    // Or from the tank itself
                    if (i == 3) ship.use(ana, ShipShape.CRATE, true);
                    ship.use(ana, ShipShape.CRATE, true);
                }
            }
            helper.assertTrue(contract.quota() == 210 && contract.delivered() == 0 && contract.money() == 200, "the next quota " + contract.quota() + ", money " + contract.money() + ", over " + contract.delivered());
            trade(ship, ana, keeper);
            helper.assertTrue(contract.spares(0) == 1, "bought");
            int money = contract.money();
            seat(ship, ana, new Vec3(2.2, 6, -5));
            ship.carranca().place(new Vec3(2.2, 6, -3.5));
            ship.use(ana, dev.brunodev.ships.Carranca.IT, true);
            helper.assertTrue(contract.money() == money + 80 && ship.carranca().status().at() == null, "the figurehead sells at the pier");
            contract.setMoney(money);
            // Saved and read again
            var out = net.minecraft.world.level.storage.TagValueOutput.createWithContext(net.minecraft.util.ProblemReporter.DISCARDING, level.registryAccess());
            ship.saveWithoutId(out);
            ShipEntity copy = new ShipEntity(ShipsMod.SHIP.get(), level);
            copy.load(net.minecraft.world.level.storage.TagValueInput.create(net.minecraft.util.ProblemReporter.DISCARDING, level.registryAccess(), out.buildResult()));
            helper.assertTrue(copy.contract().quota() == 210 && copy.contract().money() == contract.money() && copy.contract().spares(0) == 1 && copy.contract().quay().scale().equals(quay.scale()), "the contract should be saved");
            seat(ship, ana, new Vec3(0, 11, -15));
            ship.steer(3, 0);
        });
        helper.runAfterDelay(200, () -> {
            helper.assertTrue(!contract.isDocked() && ship.getZ() > o.getZ() - 20, "should sail away from the pier, is at " + (ship.getZ() - o.getZ()));
            trade(ship, ana, keeper);
            helper.assertTrue(contract.spares(0) == 1, "no parts for a ship at sea");
            // Back again, a little off and askew
            ship.steer(0, 0);
            ship.unseat(ana);
        });
        helper.runAfterDelay(420, () -> {
            ship.snapTo(o.getX() + 5, ship.getY(), o.getZ() - 24, 12, 0);
            seat(ship, ana, new Vec3(0, 11, -15));
        });
        helper.runAfterDelay(760, () -> {
            helper.assertTrue(contract.isDocked() && Math.abs(ship.getX() - o.getX() - 0.5) < 0.2 && Math.abs(ship.getYRot()) < 1, "the ropes should pull it to the pier, is at " + ship.position().subtract(Vec3.atLowerCornerOf(o)) + ", " + ship.getYRot());
            ship.stow(30);
            ship.machinery().breakDown(level, ship, 0);
            contract.setLeft(1);
        });
        helper.runAfterDelay(800, () -> helper.assertTrue(contract.money() > 0 && ship.riders().containsKey(ana.getId()), "a moment to say goodbye"));
        helper.runAfterDelay(880, () -> {
            helper.assertTrue(!ship.riders().containsKey(ana.getId()) && ship.pose().toLocal(ana.position()).x > 8, "over the side, away from the pier: " + ship.pose().toLocal(ana.position()));
            helper.assertTrue(contract.quota() == dev.brunodev.ships.Contract.FIRST && contract.money() == 0 && contract.spares(0) == 2 && ship.cargo() == 0 && !ship.machinery().isBroken(0), "everything from the start");
            helper.assertTrue(contract.left() > dev.brunodev.ships.Contract.TIME - 200, "a new time");
        });
        helper.runAfterDelay(1010, () -> {
            helper.assertTrue(contract.isDocked() && ana.position().distanceTo(quay.middle()) < 6, "ship and crew back at the port: " + ship.position().subtract(Vec3.atLowerCornerOf(berth)) + ", " + ana.position().subtract(quay.middle()));
            // He loves fish
            ana.getInventory().clearContent();
            ana.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(Items.COD, 2));
            ana.setPos(keeper.position().add(2, 0, 0));
            keeper.interact(ana, net.minecraft.world.InteractionHand.MAIN_HAND, Vec3.ZERO);
            helper.assertTrue(ana.getMainHandItem().getCount() == 1, "he should take one fish: " + ana.getMainHandItem());
            // Hands off the shopkeeper
            ana.setPos(keeper.position().add(1.5, 0, 0));
            float health = keeper.getHealth();
            keeper.hurtServer(level, level.damageSources().playerAttack(ana), 5);
            helper.assertTrue(keeper.getHealth() == health && ana.getDeltaMovement().x > 0.5, "he hits back: " + ana.getDeltaMovement());
            level.getServer().getCommands().performPrefixedCommand(level.getServer().createCommandSourceStack().withLevel(level).withPosition(ship.position()), "navio remover");
            helper.assertTrue(ship.isRemoved(), "gone");
            keeper.discard();
            // The port is longer and higher than what a tank clears
            for (BlockPos p : BlockPos.betweenClosed(o.offset(-33, 10, -92), o.offset(33, 36, 32))) if (!level.getBlockState(p).isAir()) level.setBlock(p, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
            helper.succeed();
        });
    }

    /** From the other side of the counter; the player is back where they were afterwards. */
    private static void trade(ShipEntity ship, ServerPlayer player, dev.brunodev.ships.Shopkeeper keeper) {
        Vec3 was = player.position();
        player.setPos(keeper.position().add(3, 0, 0));
        keeper.sell(player, 0);
        player.setPos(was);
    }

    private static void weigh(ServerPlayer player, BlockPos scale) {
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickBlock(player, net.minecraft.world.InteractionHand.MAIN_HAND, scale,
            new net.minecraft.world.phys.BlockHitResult(Vec3.atCenterOf(scale), net.minecraft.core.Direction.UP, scale, false)));
    }

    /** With way on into the ice: a pipe gives. Slowly: nothing. */
    private static void crash(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ShipEntity ship = tank(helper, level, 18, 9);
        BlockPos o = helper.absolutePos(BlockPos.ZERO);
        for (BlockPos p : BlockPos.betweenClosed(o.offset(-6, 4, 40), o.offset(6, 16, 46))) level.setBlock(p, Blocks.PACKED_ICE.defaultBlockState(), Block.UPDATE_CLIENTS);
        ServerPlayer ana = helper.makeMockServerPlayerInLevel(), bia = helper.makeMockServerPlayerInLevel();
        for (ServerPlayer p : new ServerPlayer[] {ana, bia}) p.setGameMode(GameType.SURVIVAL);
        for (int i = 0; i < Machinery.COUNT; i++) ship.machinery().setCondition(i, 1);
        helper.runAfterDelay(5, () -> {
            seat(ship, ana, new Vec3(0, 11, -15));
            seat(ship, bia, new Vec3(0, 6, 5));
            ship.leaks().calm = false;
            ship.steer(3, 0);
        });
        double[] most = new double[1];
        boolean[] hit = new boolean[1];
        for (int t = 6; t < 390; t++) helper.runAfterDelay(t, () -> {
            most[0] = Math.max(most[0], ship.speed());
            if (!hit[0] && ship.speed() < 0 && most[0] > 0.14) {
                hit[0] = true;
                helper.assertTrue(ship.leaks().status().open() != 0, "a pipe should burst");
                AutoTest.LOG.info("[CRASH] at {} with {}, bow at {}", ship.position().subtract(Vec3.atLowerCornerOf(o)), most[0], ship.getZ() + 32 - o.getZ());
            }
        });
        helper.runAfterDelay(395, () -> {
            helper.assertTrue(hit[0], "should have hit the ice, speed " + most[0] + ", bow at " + (ship.getZ() + 32 - o.getZ()));
            for (BlockPos p : BlockPos.betweenClosed(o.offset(-6, 4, 40), o.offset(6, 16, 46))) level.setBlock(p, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
            ship.discard();
            helper.succeed();
        });
    }

    /** A world of the type "open sea": port, ship and shopkeeper are there, ice where the map says so, fish only in their schools. */
    @SuppressWarnings("unchecked")
    private static void openSea(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        ServerLevel sea;
        try {
            var preset = server.registryAccess().lookupOrThrow(Registries.WORLD_PRESET).getOrThrow(net.minecraft.resources.ResourceKey.create(Registries.WORLD_PRESET, ShipsMod.id("open_sea"))).value();
            var type = net.minecraft.server.MinecraftServer.class;
            var executor = type.getDeclaredField("executor");
            var storage = type.getDeclaredField("storageSource");
            var levels = type.getDeclaredField("levels");
            for (var field : new java.lang.reflect.Field[] {executor, storage, levels}) field.setAccessible(true);
            var key = dev.brunodev.ships.world.SeaGenerator.DIMENSION;
            sea = new ServerLevel(server, (java.util.concurrent.Executor) executor.get(server), (net.minecraft.world.level.storage.LevelStorageSource.LevelStorageAccess) storage.get(server),
                new net.minecraft.world.level.storage.DerivedLevelData(server.getWorldData(), server.getWorldData().overworldData()), key, preset.overworld().orElseThrow(), java.util.List.of(), false);
            ((java.util.Map<net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level>, ServerLevel>) levels.get(server)).put(key, sea);
            net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.level.LevelEvent.Load(sea));
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
        var map = dev.brunodev.ships.world.SeaGenerator.map(sea);
        BlockPos berth = dev.brunodev.ships.world.Port.BERTH;
        long from = System.nanoTime();
        for (int cx = -9; cx <= 1; cx++) for (int cz = -5; cz <= 4; cz++) sea.setChunkForced(cx, cz, true);
        for (int cx = -9; cx <= 1; cx++) for (int cz = -5; cz <= 4; cz++) sea.getChunk(cx, cz);
        AutoTest.LOG.info("[OPEN SEA] 110 chunks in {} ms", (System.nanoTime() - from) / 1_000_000);
        helper.runAfterDelay(60, () -> {
            helper.assertTrue(Ships.in(sea).size() == 1, "one ship, there are " + Ships.in(sea).size());
            ShipEntity ship = Ships.in(sea).iterator().next();
            var keepers = sea.getEntitiesOfClass(dev.brunodev.ships.Shopkeeper.class, new net.minecraft.world.phys.AABB(berth).inflate(60));
            helper.assertTrue(keepers.size() == 1 && Math.abs(keepers.getFirst().getY() - berth.getY()) < 0.1, "one shopkeeper on his feet: " + keepers);
            helper.assertTrue(ship.contract().isDocked() && Math.abs(ship.getY() + ShipShape.DRAFT - berth.getY() + 3) < 2, "the ship lies at the quay: " + ship.position());
            helper.assertTrue(sea.getBlockState(ship.contract().quay().scale()).is(dev.brunodev.ships.world.PortBlocks.SCALE.get()), "the scale");
            Vec3 land = ship.contract().quay().middle();
            helper.assertTrue(sea.noCollision(new net.minecraft.world.phys.AABB(land.x - 2.3, land.y, land.z - 2.3, land.x + 0.3, land.y + 1.9, land.z + 2.3)) && !sea.getBlockState(BlockPos.containing(land).below()).isAir(), "room for the crew");
            // Ice where the map has it, and only there
            var ice = map.obstacles(-900, -900, 900, 900).stream().filter(b -> !b.rock()).findFirst().orElseThrow();
            BlockPos top = BlockPos.containing(ice.x(), dev.brunodev.ships.world.SeaMap.WATER + 1, ice.z());
            helper.assertTrue(sea.getBlockState(top).is(net.minecraft.tags.BlockTags.ICE), "an iceberg at " + top + ", but " + sea.getBlockState(top));
            helper.assertTrue(sea.getBlockState(new BlockPos(60, dev.brunodev.ships.world.SeaMap.WATER, 0)).is(Blocks.WATER) && sea.getBlockState(new BlockPos(60, dev.brunodev.ships.world.SeaMap.WATER + 1, 0)).isAir(), "open water off the port");
            // The net fills in a school and hardly anywhere else
            long now = sea.getGameTime();
            var school = map.schools(0, 0, 9000, now).getFirst();
            double full = map.density(school.x(), school.z(), now), kilos = map.left(school);
            helper.assertTrue(full > 1 && map.density(0, 0, now) < 0.05, "fish only in schools: " + full);
            map.take(school.x(), school.z(), now, (float) kilos - 5);
            helper.assertTrue(map.density(school.x(), school.z(), now) < full / 2 && Math.abs(map.left(school) - 5) < 0.1, "fished out");
            var buf = new net.minecraft.network.RegistryFriendlyByteBuf(io.netty.buffer.Unpooled.buffer(), sea.registryAccess());
            // The fishing grounds: in the open, apart from each other, richer the farther out
            var grounds = map.regions();
            for (int i = 0; i < grounds.size(); i++) {
                var g = grounds.get(i);
                helper.assertTrue(g.id() == i && Math.hypot(g.x(), g.z()) > g.r() + 200, "too close to the port: " + g);
                for (var o : grounds) helper.assertTrue(o == g || Math.hypot(o.x() - g.x(), o.z() - g.z()) > o.r() + g.r() + 40, g + " runs into " + o);
            }
            var all = map.schools(0, 0, 9000, now + 48000);
            helper.assertTrue(all.size() == grounds.size() && all.getLast().kilos() > 1.5 * all.getFirst().kilos(), "more fish farther out: " + all);
            // Somebody at the chart table sets the course, and the bar on top says where to
            ServerPlayer captain = helper.makeMockServerPlayerInLevel();
            captain.teleportTo(sea, ship.getX(), ship.getY() + 11, ship.getZ(), java.util.Set.of(), 0, 0, true);
            seat(ship, captain, new Vec3(0, 11, -15.8));
            new dev.brunodev.ships.net.SetCourse(ship.getId(), 6).handle(captain);
            helper.assertTrue(ship.course() == 6, "bound for " + ship.course());
            new dev.brunodev.ships.net.SetCourse(ship.getId(), 99).handle(captain);
            helper.assertTrue(ship.course() == 6, "no such place");
            seat(ship, captain, new Vec3(0, 6, 9));
            new dev.brunodev.ships.net.SetCourse(ship.getId(), 1).handle(captain);
            helper.assertTrue(ship.course() == 6, "only at the table");
            var chart = dev.brunodev.ships.net.OpenChart.of(ship, map);
            dev.brunodev.ships.net.OpenChart.CODEC.encode(buf, chart);
            helper.assertTrue(dev.brunodev.ships.net.OpenChart.CODEC.decode(buf).equals(chart) && buf.readableBytes() == 0 && chart.grounds().size() == 7, "chart changed on the way");
            new dev.brunodev.ships.net.SetCourse(ship.getId(), -1).handle(captain);
            ship.unseat(captain);
            captain.discard();
            var shop = new dev.brunodev.ships.net.OpenShop(7, "Não é não", true, 120, 1, 2, 3);
            dev.brunodev.ships.net.OpenShop.CODEC.encode(buf, shop);
            helper.assertTrue(dev.brunodev.ships.net.OpenShop.CODEC.decode(buf).equals(shop) && buf.readableBytes() == 0, "shop changed on the way");
            // By command to the port, and no second ship there
            ServerPlayer ana = helper.makeMockServerPlayerInLevel();
            var commands = server.getCommands();
            commands.performPrefixedCommand(ana.createCommandSourceStack().withPermission(net.minecraft.server.permissions.PermissionSet.ALL_PERMISSIONS), "navio porto");
            helper.assertTrue(ana.level() == sea && ana.position().distanceTo(land) < 1, "should be on the quay, is at " + ana.position());
            commands.performPrefixedCommand(server.createCommandSourceStack().withLevel(sea).withPosition(land), "navio criar");
            helper.assertTrue(Ships.in(sea).size() == 1, "no second ship");
            commands.performPrefixedCommand(server.createCommandSourceStack().withLevel(sea).withPosition(land), "navio remover");
            commands.performPrefixedCommand(server.createCommandSourceStack().withLevel(sea).withPosition(land), "navio criar");
            helper.assertTrue(Ships.in(sea).stream().filter(s -> !s.isRemoved()).count() == 1, "a new one instead of the old one");
            // An older port gives way to the new one, but not what somebody keeps in a barrel
            BlockPos junk = berth.offset(-16, 1, 1), stash = berth.offset(-16, 0, 3), beam = berth.offset(-14, 0, -18);
            sea.setBlock(junk, dev.brunodev.ships.world.PortBlocks.CORRUGATED_RUST.get().defaultBlockState(), Block.UPDATE_CLIENTS);
            sea.setBlock(beam, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
            sea.setBlock(stash, Blocks.BARREL.defaultBlockState(), Block.UPDATE_CLIENTS);
            ((net.minecraft.world.Container) sea.getBlockEntity(stash)).setItem(0, new ItemStack(Items.DIAMOND));
            long began = System.nanoTime();
            commands.performPrefixedCommand(server.createCommandSourceStack().withLevel(sea).withPosition(land), "navio porto reformar");
            AutoTest.LOG.info("[OPEN SEA] rebuilt in {} ms", (System.nanoTime() - began) / 1_000_000);
            helper.assertTrue(sea.getBlockState(junk).isAir() && sea.getBlockState(beam).is(dev.brunodev.ships.world.PortBlocks.WHITE_BOARDS.get()) && sea.getBlockState(stash).is(Blocks.BARREL), "rebuilt: " + sea.getBlockState(junk) + ", " + sea.getBlockState(beam) + ", " + sea.getBlockState(stash));
            sea.setBlock(stash, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
            dump(sea);
            ana.discard();
            for (int cx = -9; cx <= 1; cx++) for (int cz = -5; cz <= 4; cz++) sea.setChunkForced(cx, cz, false);
            helper.succeed();
        });
    }

    /** What was generated around the port, for tools/PortPreview.java. */
    private static void dump(ServerLevel sea) {
        java.util.Map<String, Integer> names = new java.util.LinkedHashMap<>();
        StringBuilder out = new StringBuilder();
        for (BlockPos p : BlockPos.betweenClosed(-140, 50, -76, 28, 122, 76)) {
            var state = sea.getBlockState(p);
            if (state.isAir()) continue;
            int n = names.computeIfAbsent(state.toString(), k -> names.size());
            out.append(p.getX()).append(' ').append(p.getY()).append(' ').append(p.getZ()).append(' ').append(n).append('\n');
        }
        try {
            java.nio.file.Files.writeString(java.nio.file.Path.of("port_dump.txt"), String.join("\n", names.keySet()) + "\n\n" + out);
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    /** Boats are put down on the flat blocks, often under a crest, and must not go down there. */
    private static void boats(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ShipEntity ship = tank(helper, level, 34, 19);
        ship.setSea(1);
        BlockPos o = helper.absolutePos(BlockPos.ZERO);
        double flat = o.getY() + 19 + 8 / 9.0;
        Entity[] boats = new Entity[24];
        double[] rise = new double[boats.length];
        java.util.List<String> sunk = new java.util.ArrayList<>();
        for (int n = 0; n < boats.length; n++) {
            int i = n;
            helper.runAfterDelay(60 + i * 12, () -> {
                // Under the highest crest there is, clear of the other boats
                Vec3 at = null;
                for (int x = -1; x <= 1; x += 2) for (int z = -24; z <= 24; z++) {
                    Vec3 p = new Vec3(o.getX() + x * 18.5, flat, o.getZ() + z);
                    if (java.util.Arrays.stream(boats).anyMatch(b -> b != null && b.isAlive() && Math.hypot(b.getX() - p.x, b.getZ() - p.z) < 3)) continue;
                    if (at == null || Sea.rise(level, p, 1) > Sea.rise(level, at, 1)) at = p;
                }
                boats[i] = EntityTypes.OAK_BOAT.create(level, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
                boats[i].setPos(at);
                rise[i] = Sea.rise(level, at, 1);
                level.addFreshEntity(boats[i]);
            });
            helper.runAfterDelay(140 + i * 12, () -> {
                double off = boats[i].getY() - flat - Sea.rise(level, boats[i].position(), 1);
                if (Math.abs(off) > 1) sunk.add(String.format("%.1f after a wave of %.2f", off, rise[i]));
                boats[i].discard();
            });
        }
        helper.runAfterDelay(430, () -> {
            com.mojang.logging.LogUtils.getLogger().info("boats: {} sunk {}, waves {}", sunk.size(), sunk, java.util.Arrays.toString(rise));
            ship.discard();
            helper.assertTrue(java.util.Arrays.stream(rise).max().getAsDouble() > 0.6, "too calm to tell");
            helper.assertTrue(sunk.isEmpty(), "sunk: " + sunk);
            helper.succeed();
        });
    }

    /** Fish pull the hook down whenever they like, which has nothing to do with the waves. */
    private static void noFish(net.minecraft.world.entity.projectile.FishingHook hook) {
        try {
            var wait = net.minecraft.world.entity.projectile.FishingHook.class.getDeclaredField("timeUntilLured");
            wait.setAccessible(true);
            if (wait.getInt(hook) > 0) wait.setInt(hook, 500);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Whatever floats goes up and down with the water that is drawn. */
    private static void afloat(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ShipEntity ship = tank(helper, level, 34, 19);
        ship.setSea(1);
        double flat = helper.absolutePos(BlockPos.ZERO).getY() + 19 + 8 / 9.0;
        BlockPos o = helper.absolutePos(BlockPos.ZERO);
        Vec3 spot = new Vec3(o.getX() + 18.5, flat, o.getZ());
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setGameMode(GameType.SURVIVAL);
        player.setPos(spot);
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(Items.FISHING_ROD));
        // Already in the water: an item that falls only 0.3 blocks dives 7 deep and needs 400 ticks to come back, waves or not
        ItemEntity item = new ItemEntity(level, spot.x, flat - 1, spot.z, new ItemStack(Items.COD), 0, 0, 0);
        var boat = EntityTypes.OAK_BOAT.create(level, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
        boat.setPos(spot.add(0, 0, 6));
        var cow = EntityTypes.COW.create(level, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
        cow.setPos(spot.add(0, -0.5, -6));
        var hook = new net.minecraft.world.entity.projectile.FishingHook(player, level, 0, 0);
        hook.setPos(spot.add(0, 0.2, 3));
        hook.setDeltaMovement(Vec3.ZERO);
        Entity[] all = {item, boat, cow, hook};
        for (Entity e : all) if (e != item) level.addFreshEntity(e);
        helper.runAfterDelay(20, () -> {   // by now the ship has stirred up the sea
            item.setPos(spot.x, flat + Sea.rise(level, spot, 1) - 0.4, spot.z);
            level.addFreshEntity(item);
        });
        double[] low = new double[4], high = new double[4], worst = new double[4], top = new double[1], bottom = new double[1];
        java.util.Arrays.fill(low, 99);
        java.util.Arrays.fill(high, -99);
        for (int t = 60; t < 860; t++) {
            int tick = t;
            helper.runAfterDelay(t, () -> {
                if (tick == 700) ship.callWave();
                if (tick >= 300) noFish(hook);
                player.setPos(new Vec3(spot.x, flat + Sea.rise(level, spot, 1) - 1, spot.z));
                for (int i = 0; i < 4; i++) {
                    Entity e = all[i];
                    helper.assertTrue(e.isAlive(), e + " is gone at " + tick);
                    double rise = Sea.rise(level, e.position(), 1);
                    if (tick < 420) continue;
                    if (tick < 700) {
                        low[i] = Math.min(low[i], e.getY() - flat - rise);
                        high[i] = Math.max(high[i], e.getY() - flat - rise);
                    } else worst[i] = Math.max(worst[i], Math.abs(e.getY() - flat - rise));
                    top[0] = Math.max(top[0], rise);
                    bottom[0] = Math.min(bottom[0], rise);
                }
                // The swimmer: wet just under the drawn surface, dry just above it
                double rise = Sea.rise(level, spot, 1);
                for (double d : new double[] {-0.3, 0.3}) {
                    player.setPos(spot.x, flat + rise + d, spot.z);
                    player.baseTick();
                    helper.assertTrue(player.isInWater() == d < 0, "player " + d + " from a wave of " + rise + ": wet " + player.isInWater());
                }
                player.setPos(spot.x, flat + rise - 1.8, spot.z);
                player.baseTick();
                helper.assertTrue(player.isUnderWater(), "eyes should be under a wave of " + rise);
            });
        }
        helper.runAfterDelay(870, () -> {
            String got = "waves " + bottom[0] + " to " + top[0] + ", off by (item, boat, cow, hook) " + java.util.Arrays.toString(low) + " to " + java.util.Arrays.toString(high) + ", in the big wave " + java.util.Arrays.toString(worst);
            com.mojang.logging.LogUtils.getLogger().info("afloat: {}", got);
            helper.assertTrue(top[0] > 2.5 && bottom[0] < -0.6, "too calm: " + got);
            for (int i = 0; i < 4; i++) helper.assertTrue(high[i] - low[i] < (all[i] == hook ? 1 : 0.6) && worst[i] < 1.8, got);   // of a wave of 9 blocks
            for (Entity e : all) e.discard();
            ship.discard();
            helper.succeed();
        });
    }

    /** A whole trip in a tank: lower, tow, get swept, haul in with a swimmer, dump, stow. */
    private static void fishing(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ShipEntity ship = tank(helper, level, 18, 19);
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setGameMode(GameType.SURVIVAL);

        helper.runAfterDelay(20, () -> {
            seat(ship, player, new Vec3(-5, 6, 3));
            helper.assertTrue(ship.riders().containsKey(player.getId()), "player should be aboard");
            ship.use(player, ShipShape.WINCH, true);
        });
        helper.runAfterDelay(22, () -> {
            helper.assertTrue(player.getDeltaMovement().horizontalDistance() > 0.5, "the rope should sweep whoever stands by the rail");
            seat(ship, player, new Vec3(0.5, 6, 0));
            ship.steer(2, 0);
        });
        helper.runAfterDelay(170, () -> {
            helper.assertTrue(ship.net().line() > 12, "net should be down, line=" + ship.net().line());
            helper.assertTrue(ship.net().fish() >= 1, "towing should catch fish, got " + ship.net().fish());
            helper.assertTrue(player.position().distanceTo(ship.pose().toWorld(new Vec3(0.5, 6, 0))) < 0.01, "player should ride along");
            // Overboard, next to the net
            ship.unseat(player);
            Vec3 net = ship.pose().toWorld(FishingNet.position(ship.net().line()));
            player.setPos(net.x + 0.5, net.y - 0.9, net.z);
            player.baseTick();
            ship.steer(0, 0);
            if (ship.net().direction() != 0) ship.net().stop();
            seat(ship, player, new Vec3(3.4, 6, 3));   // someone at the winch
            ship.use(player, ShipShape.WINCH, true);
            ship.unseat(player);
            player.setPos(ship.pose().toWorld(FishingNet.position(ship.net().line()).add(0.5, -0.9, 0)));
            player.baseTick();
        });
        helper.runAfterDelay(174, () -> helper.assertTrue(ship.isCaught(player.getId()), "the net should catch the swimmer; inWater=" + player.isInWater()));
        helper.runAfterDelay(345, () -> {
            helper.assertTrue(ship.net().fish() >= 1, "the fish stay in the net until someone opens it");
            seat(ship, player, new Vec3(-4.7, 6, 7));
            ship.use(player, ShipShape.get().part("latch"), true);
        });
        helper.runAfterDelay(360, () -> {
            helper.assertTrue(ship.net().line() == 0, "net should be up, line=" + ship.net().line());
            helper.assertTrue(!ship.isCaught(player.getId()), "swimmer should be released");
            int fish = 0;
            for (Entity e : level.getEntities(ship, ship.getBoundingBox())) {
                if (!(e instanceof ItemEntity item)) continue;
                fish += item.getItem().getCount();
                double y = ship.pose().toLocal(e.position()).y;
                helper.assertTrue(y > 5.9, "fish should lie on the deck, y=" + y);
            }
            var boxes = ship.cooler().status();
            helper.assertTrue(fish == 0 && boxes.first() > 0, "the fish should be in the pen, not all over the deck: " + fish + ", " + boxes);
            ship.fish().land(level, ship, 6, false);
            player.getInventory().clearContent();
            player.getInventory().add(new ItemStack(Items.COD, 5));
            ship.use(player, ShipShape.CRATE, true);
            helper.assertTrue(ship.cargo() == 0 && ship.fish().status().lid(), "the first click opens the crate");
            ship.use(player, ShipShape.CRATE, true);
            helper.assertTrue(ship.cargo() == 5, "crate should hold 5, has " + ship.cargo());
            player.getInventory().clearContent();
        });
        // Walk over the fish: they must end up in the inventory
        for (int t = 361; t < 440; t++) {
            helper.runAfterDelay(t, () -> {
                ItemEntity nearest = null;
                for (Entity e : level.getEntities(ship, ship.getBoundingBox())) {
                    if (e instanceof ItemEntity item && (nearest == null || item.tickCount > nearest.tickCount)) nearest = item;
                }
                if (nearest != null) seat(ship, player, ship.pose().toLocal(nearest.position()));
                player.doTick();
            });
        }
        helper.runAfterDelay(441, () -> {
            int left = level.getEntities(ship, ship.getBoundingBox(), e -> e instanceof ItemEntity).size();
            helper.assertTrue(left == 0, "every fish should be picked up, left " + left);
            ship.discard();
            helper.succeed();
        });
    }

    /** Every breakdown and its repair, and the winch that takes two. */
    private static void machines(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ShipEntity ship = tank(helper, level, 18, 9);
        Machinery m = ship.machinery();
        for (int i = 0; i < Machinery.COUNT; i++) m.setCondition(i, 1);   // nothing breaks by chance
        ServerPlayer ana = helper.makeMockServerPlayerInLevel(), bia = helper.makeMockServerPlayerInLevel();
        for (ServerPlayer p : java.util.List.of(ana, bia)) p.setGameMode(GameType.SURVIVAL);
        ShipShape shape = ShipShape.get();

        // Every part can be reached and clicked from where one would stand
        reach(helper, new Vec3(0, 1, -16), new Vec3(1.4, 1.9, -16), "engine0");
        reach(helper, new Vec3(0, 1, -16), new Vec3(-1.4, 1.9, -16), "engine1");
        reach(helper, new Vec3(2, 3.5, -14.4), new Vec3(3.6, 4.3, -14.4), "desk");
        reach(helper, new Vec3(-1.4, 3.5, -14.2), new Vec3(-3, 4.3, -14.2), "transformer");
        for (int i = 0; i < 10; i++) reach(helper, new Vec3(0, 3.5, -9.32 + i % 5 * 1.16), new Vec3(i < 5 ? 1 : -1, 4.6, -9.32 + i % 5 * 1.16), "breaker" + (i + 1));
        for (int i = 0; i < 4; i++) reach(helper, new Vec3(0, 1, -9.1 + i * 1.35), new Vec3(1.35, 2, -9.1 + i * 1.35), "filter" + i);
        reach(helper, new Vec3(1.8, 6, -22.4), new Vec3(1.7, 7.5, -23.4), "cartridges");
        reach(helper, new Vec3(3, 6, -22.4), new Vec3(3.2, 7.5, -23.4), "oil");
        reach(helper, new Vec3(-4.7, 6, 7), new Vec3(-5.4, 6.8, 6.5), "latch");

        // Engine: stops, two people start it again, then oil makes it new
        helper.runAfterDelay(10, () -> {
            m.breakDown(level, ship, 0);
            m.breakDown(level, ship, 1);
            helper.assertTrue(m.powered(), "engines do not cut the power");
            ship.steer(3, 0);
            m.setCondition(0, 0.2f);
        });
        for (int t = 40; t < 95; t += 5) {
            helper.runAfterDelay(t, () -> {
                seat(ship, ana, new Vec3(0, 1, -16));
                seat(ship, bia, new Vec3(0, 1, -15));
                ship.use(ana, shape.part("engine0"), false);
                ship.use(bia, shape.part("engine0"), false);
            });
        }
        helper.runAfterDelay(39, () -> helper.assertTrue(Math.abs(ship.speed()) < 0.01, "without engines the ship should not go, speed=" + ship.speed()));
        helper.runAfterDelay(100, () -> {
            helper.assertTrue(!m.isBroken(0), "two people should start the engine in 50 ticks");
            helper.assertTrue(m.condition(0) < 0.5f, "without oil it stays worn, is " + m.condition(0));
            helper.assertTrue(ship.speed() > 0.02, "one engine should move the ship, speed=" + ship.speed());
            ship.steer(0, 0);
            seat(ship, ana, new Vec3(3, 6, -22.4));
            ship.use(ana, shape.part("oil"), true);
            ship.use(ana, shape.part("oil"), true);
            helper.assertValueEqual(ana.getInventory().countItem(ShipsMod.OIL_CAN.get()), 1, "oil cans, one at a time");
        });
        for (int t = 105; t < 155; t += 5) {
            helper.runAfterDelay(t, () -> {
                seat(ship, ana, new Vec3(0, 1, -16));
                ship.use(ana, shape.part("engine0"), false);
            });
        }
        // Electricity: no winch, the wrong breaker hurts, the right ones bring the power back
        helper.runAfterDelay(160, () -> {
            helper.assertTrue(m.condition(0) > 0.95f, "oil should make the engine new, is " + m.condition(0));
            helper.assertValueEqual(ana.getInventory().countItem(ShipsMod.OIL_CAN.get()), 0, "oil cans left");
            m.breakDown(level, ship, Machinery.ELECTRICITY);
            helper.assertValueEqual(Integer.bitCount(m.tripped()), 3, "tripped breakers");
            ship.use(bia, ShipShape.WINCH, true);
            helper.assertTrue(ship.net().direction() == 0, "no power, no winch");
            int wrong = 0;
            while ((m.tripped() >> wrong & 1) != 0) wrong++;
            float health = bia.getHealth();
            bia.setInvulnerableTime(0);
            ship.use(bia, shape.part("breaker" + (wrong + 1)), true);
            helper.assertTrue(bia.getHealth() < health, "the wrong breaker should hurt");
            for (int b = 0; b < Machinery.BREAKERS; b++) if ((m.tripped() >> b & 1) != 0) ship.use(ana, shape.part("breaker" + (b + 1)), true);
            helper.assertTrue(m.powered() && !m.isBroken(Machinery.ELECTRICITY), "the power should be back");
            // Water
            m.breakDown(level, ship, Machinery.FILTERS + 2);
            ship.use(ana, shape.part("cartridges"), true);
        });
        for (int t = 165; t < 215; t += 5) {
            helper.runAfterDelay(t, () -> {
                seat(ship, ana, new Vec3(0, 1, -6.4));
                ship.use(ana, shape.part("filter2"), false);
            });
        }
        // The net takes two: one at the lever, one at the latch
        helper.runAfterDelay(220, () -> {
            helper.assertTrue(!m.isBroken(Machinery.FILTERS + 2), "the filter should be changed");
            helper.assertValueEqual(ana.getInventory().countItem(ShipsMod.WATER_FILTER.get()), 0, "filters left");
        });
        for (int t = 225; t < 345; t += 5) {
            int at = t;
            helper.runAfterDelay(t, () -> {
                seat(ship, ana, new Vec3(3.4, 6, 3));
                seat(ship, bia, new Vec3(-4.7, 6, 7));
                ship.use(ana, ShipShape.WINCH, at == 225);
                if (at >= 255) ship.use(bia, shape.part("latch"), at == 255);
            });
        }
        helper.runAfterDelay(250, () -> helper.assertTrue(ship.net().line() == 0, "one person alone at the lever should not launch the net"));
        float[] stopped = new float[1];
        helper.runAfterDelay(344, () -> helper.assertTrue(ship.net().line() > 5, "together they should, line=" + ship.net().line()));
        helper.runAfterDelay(360, () -> {
            helper.assertTrue(ship.net().direction() == 0, "the winch should stop when the lever is let go");
            stopped[0] = ship.net().line();
        });
        helper.runAfterDelay(375, () -> {
            helper.assertTrue(ship.net().line() == stopped[0], "the net should stay where it is");
            ship.discard();
            helper.succeed();
        });
    }

    private static void reach(GameTestHelper helper, Vec3 feet, Vec3 at, String part) {
        Vec3 eye = feet.add(0, 1.62, 0);
        BlockPos hit = ShipShape.get().partAt(eye, eye.add(at.subtract(eye).normalize().scale(4.5)));
        String name = hit == null ? "nothing" : ShipShape.get().partName(hit);
        helper.assertTrue(part.equals(name), "should reach " + part + ", got " + name);
        helper.assertTrue(feet.distanceToSqr(Vec3.atLowerCornerOf(hit)) < 36, "the server would refuse " + part + " from " + feet);
    }

    /** The catch must stay aboard even at full speed, turning. */
    private static void dumpUnderway(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ShipEntity ship = tank(helper, level, 42, 9);
        ship.steer(3, 0);
        ship.setSea(1);   // the worst sea
        helper.runAfterDelay(50, () -> {
            ship.steer(3, 1);
            ship.net().rig(0.2f, 20);
        });
        ServerPlayer hand = helper.makeMockServerPlayerInLevel();
        ship.cooler().pour(level, ship, 120, false);   // no room in the pen
        helper.runAfterDelay(60, () -> ship.use(hand, ShipShape.get().part("latch"), true));
        helper.runAfterDelay(90, () -> {
            helper.assertValueEqual(fishOnDeck(ship, level), 20, "fish on deck after dumping at full speed");
            ship.steer(0, 0);
            Vec3 at = ship.pose().toWorld(new Vec3(0, 7.5, 0));
            level.addFreshEntity(new ItemEntity(level, at.x, at.y, at.z, new ItemStack(Items.COD), 0, 0, 0));   // thrown by someone
        });
        helper.runAfterDelay(95, () -> {
            int full = ship.cooler().status().onDeck();
            helper.assertValueEqual(full, 120, "fish in the full pen");
            int gone = ship.cooler().wash(level, ship, 1);
            AutoTest.LOG.info("[UNDERWAY] a big wave takes {} of 120", gone);
            helper.assertTrue(gone > 20 && gone < 60 && ship.cooler().status().onDeck() == 120 - gone, "a wave takes some of it: " + gone);
            // What it leaves lying about is not counted below
            while (ship.cooler().steal(level.getRandom()));
            for (ItemEntity item : level.getEntitiesOfClass(ItemEntity.class, ship.getBoundingBox().inflate(20))) if (item.tickCount < 1) item.discard();
        });
        // Half a minute of the worst sea, with big waves
        double[] fastest = {0};
        java.util.Map<Integer, Vec3> before = new java.util.HashMap<>();
        for (int t = 130; t < 700; t++) {
            int at = t;
            helper.runAfterDelay(t, () -> {
                if (at % 200 == 0) ship.bigWave();
                ship.riders().forEach((id, r) -> {
                    Vec3 old = before.put(id, r.local);
                    if (old != null) fastest[0] = Math.max(fastest[0], r.local.subtract(old).horizontalDistance() * 20);
                });
            });
        }
        helper.runAfterDelay(700, () -> {
            AutoTest.LOG.info("[UNDERWAY] fastest fish: {} m/s", fastest[0]);
            helper.assertValueEqual(fishOnDeck(ship, level), 21, "fish on deck after half a minute of storm");
            helper.assertTrue(fastest[0] < 2, "fish slide too fast to catch: " + fastest[0] + " m/s");
            ship.discard();
            helper.succeed();
        });
    }

    /** A big wave throws down whoever stands around, but not who holds on; and everybody gets up again. */
    private static void bigWave(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ShipEntity ship = tank(helper, level, 18, 9);
        ServerPlayer loose = helper.makeMockServerPlayerInLevel(), crouched = helper.makeMockServerPlayerInLevel(), captain = helper.makeMockServerPlayerInLevel();
        for (ServerPlayer p : java.util.List.of(loose, crouched, captain)) p.setGameMode(GameType.SURVIVAL);
        crouched.setShiftKeyDown(true);
        int[] down = new int[1];
        helper.runAfterDelay(5, () -> {
            seat(ship, loose, new Vec3(-2, 6, 0));
            seat(ship, crouched, new Vec3(2.8, 6, -4));
            seat(ship, captain, new Vec3(0, 11, -15));
            ship.toggleHelm(captain);
            ship.callWave();
        });
        for (int t = 6; t < 330; t++) {
            int at = t;
            helper.runAfterDelay(t, () -> {
                helper.assertTrue(!ship.isDown(crouched.getId()), "who crouches holds on");
                helper.assertTrue(!ship.isDown(captain.getId()) && ship.helmsman() == captain.getId(), "the helm is something to hold on to");
                if (!ship.isDown(loose.getId())) return;
                helper.assertTrue(at > 5 + ShipEntity.WARNING, "there should be time to hold on, fell at " + at);
                if (down[0]++ == 0) {
                    ship.use(loose, ShipShape.WINCH, true);
                    helper.assertTrue(ship.net().direction() == 0, "nobody works the winch lying down");
                }
            });
        }
        helper.runAfterDelay(331, () -> {
            helper.assertTrue(down[0] >= 50 && down[0] <= 100, "should fall once, for 3 to 5 seconds, was down for " + down[0] + " ticks");
            helper.assertTrue(!ship.isDown(loose.getId()), "should be up again");
            // What the clients are told survives the trip
            var buf = new net.minecraft.network.RegistryFriendlyByteBuf(io.netty.buffer.Unpooled.buffer(), level.registryAccess());
            var sent = new dev.brunodev.ships.net.ShipSync(1, 2, 3, 4, 5, 0.1f, 0.2f, 6, 0.3f, 0.9f, 123, 0.04f, 2, 7, 1.5f, 1, 8, 9, dev.brunodev.ships.Machinery.Status.NEW,
                new dev.brunodev.ships.Leaks.Status(0.7f, 5, 2, 1, 33, new dev.brunodev.ships.Burden(21, -1, new Vec3(1, 2, 3), 45, -10, false)), new dev.brunodev.ships.Catch.Status(new dev.brunodev.ships.Burden(5, 6, new Vec3(3, 2, 1), 5, 0, true), true, false),
                new dev.brunodev.ships.Antics(new dev.brunodev.ships.Slick.Status(java.util.List.of(new dev.brunodev.ships.Slick.Spot(new Vec3(1, 6, 2), 1.5f, 2)), java.util.List.of(new dev.brunodev.ships.Slick.Slide(11, 0.6f, -0.8f))),
                    new dev.brunodev.ships.Galley.Status(new Vec3(3, 7, 2), 3, 230, true), new dev.brunodev.ships.Toilet.Status(false, true, 70, true), new dev.brunodev.ships.Gull.Status(new Vec3(1, 2, 3), 90, true, new ItemStack(Items.COD)), new dev.brunodev.ships.Contract.Status(true, 2, 0, -1), new dev.brunodev.ships.Anchor.Status(31.5f, 1, true, false, new Vec3(-3.25, 40, 12000000.5)), new dev.brunodev.ships.Snare.Status(java.util.List.of(new dev.brunodev.ships.Snare.Tied(9, 1, 40, true, new Vec3(1, 2, 3)))), new dev.brunodev.ships.Cooler.Status(3, 10, 0, 18, -7, 100, 40, 60), new dev.brunodev.ships.Carranca.Status(new Vec3(1, 2, 3), 45, true, false), new dev.brunodev.ships.Lifebuoy.Status(java.util.List.of(new dev.brunodev.ships.Lifebuoy.Ring(2, -1, new Vec3(1.5, 60, 12000000.25)), new dev.brunodev.ships.Lifebuoy.Ring(1, 300, Vec3.ZERO)), java.util.List.of(new dev.brunodev.ships.Lifebuoy.Clinger(200, 0, 77, new Vec3(-9, 2, 1))), java.util.List.of(new dev.brunodev.ships.Lifebuoy.Swimmer(200, 37, 90))), HAUNTED, new dev.brunodev.ships.Shark.Status(2, new Vec3(1.5, 60, 12000000.25), 45, 7, 200), new dev.brunodev.ships.Intruso.Status(2, 4, new Vec3(1, 2, 3), 45, 0.5f, 300, 66), new dev.brunodev.ships.Nevoeiro.Status(0.7f, 63.5, 2, 300, java.util.List.of(new dev.brunodev.ships.Nevoeiro.Rock(12000000.5, -7.25, 99))), new dev.brunodev.ships.Caranguejos.Status(java.util.List.of(new dev.brunodev.ships.Caranguejos.Seen(300, new Vec3(1, 6, 2), 45, 4, new ItemStack(Items.COD)))), new dev.brunodev.ships.Carga.Status(java.util.List.of(new dev.brunodev.ships.Carga.Piece(1, new Vec3(3, 6, 2), 45, 90, 0.5f, true))), BURNING, 1 << 30 | 5, java.util.List.of(new dev.brunodev.ships.Doors.Move(3, 40, 100), new dev.brunodev.ships.Doors.Move(18, 0, 7))), 42, java.util.List.of(new dev.brunodev.ships.net.ShipSync.Fall(11, 0.1f, -0.2f, -1), new dev.brunodev.ships.net.ShipSync.Fall(12, 0.3f, 0, 11)), java.util.List.of(13), java.util.List.of(new dev.brunodev.ships.net.ShipSync.Entry(14, new Vec3(1, 2, 3))));
            dev.brunodev.ships.net.ShipSync.CODEC.encode(buf, sent);
            var got = dev.brunodev.ships.net.ShipSync.CODEC.decode(buf);
            helper.assertTrue(buf.readableBytes() == 0 && got.waveIn() == 42 && got.tide() == 123 && got.drift() == 0.04f && got.fish().equals(sent.fish()) && got.antics().haunting().equals(HAUNTED) && got.antics().slick().equals(sent.antics().slick()) && got.antics().galley().equals(sent.antics().galley()) && got.antics().toilet().equals(sent.antics().toilet()) && got.antics().gull().at().equals(sent.antics().gull().at()) && got.antics().gull().held().is(Items.COD) && got.antics().contract().equals(sent.antics().contract()) && got.antics().anchor().equals(sent.antics().anchor()) && got.antics().snare().equals(sent.antics().snare()) && got.antics().cooler().equals(sent.antics().cooler()) && got.antics().carranca().equals(sent.antics().carranca()) && got.antics().lifebuoy().equals(sent.antics().lifebuoy()) && got.antics().shark().equals(sent.antics().shark()) && got.antics().intruso().equals(sent.antics().intruso()) && got.antics().nevoeiro().equals(sent.antics().nevoeiro()) && got.antics().caranguejos().crabs().getFirst().at().equals(new Vec3(1, 6, 2)) && got.antics().caranguejos().crabs().getFirst().mood() == 4 && got.antics().caranguejos().crabs().getFirst().held().is(Items.COD) && got.antics().carga().pieces().equals(java.util.List.of(new dev.brunodev.ships.Carga.Piece(1, new Vec3(3, 6, 2), 45, 90, 0.5f, true))) && got.antics().fogo().equals(BURNING) && got.antics().doors() == (1 << 30 | 5) && got.antics().swinging().equals(sent.antics().swinging()) && got.fallen().equals(sent.fallen()) && got.caught().equals(sent.caught()) && got.riders().equals(sent.riders()), "sync changed on the way: " + got);
            limp(helper);
            ship.discard();
            helper.succeed();
        });
    }

    /** The sea hits the hull: hardest running against a storm, not at all in a calm, and the water it throws up stays outside. */
    private static void slam(GameTestHelper helper) {
        StringBuilder found = new StringBuilder();
        int[][] hard = new int[3][4];
        for (int s = 0; s < 3; s++) for (int w = 0; w < 4; w++) {
            float sea = new float[] {0.1f, 0.5f, 1}[s], yaw = w == 1 ? 0 : w == 2 ? -90 : 90;   // against the waves, across, with them; and against them lying still
            double speed = w == 3 ? 0 : 0.35, a = Math.toRadians(yaw), x = 0, z = 0, worst = 0, slowed = 0;
            var it = new dev.brunodev.ships.Slam();
            int bow = 0, side = 0, before = -1;
            for (int i = 0; i < 6000; i++) {
                x -= Math.sin(a) * speed;
                z += Math.cos(a) * speed;
                ShipPose at = new ShipPose(x, 0, z, yaw);
                Tilt still = Tilt.at(at, i, sea, 0, 0, Tilt.Swell.NONE);
                float hit = it.tick(p -> true, at, still, i, sea, 0, speed);
                if (hit > 0) bow++;
                if (hit >= dev.brunodev.ships.Slam.HARD) {
                    hard[s][w]++;
                    slowed += 0.12 * hit;
                }
                for (var b : it.bursts()) if (b.side != 0 && b.age() == 0) side++;
                worst = Math.max(worst, Math.toDegrees(Math.abs(it.jolted(still).pitch() - still.pitch())));
                if (i % 100 == 0) for (var sheet : it.sheets(0.5f, speed, sea)) for (var q : dev.brunodev.ships.SheetBody.pose(sheet, i).quads) for (var p : java.util.List.of(q.a(), q.b(), q.c(), q.d())) {
                    helper.assertTrue(Math.abs(p.x()) > dev.brunodev.ships.ShipModel.halfWidth(p.z(), p.y()) - 0.05 && Double.isFinite(p.y()), "water inside the hull at " + p);
                }
            }
            helper.assertTrue(worst < 1.6, "the bow is thrown up by " + worst + " degrees");
            found.append(String.format(java.util.Locale.ROOT, "%n  sea %.1f %s: per minute %.1f at the bow, %.1f of them hard, %.1f along the side; jolt %.2f degrees, speed lost per minute %.0f%%", sea, java.util.List.of("against", "across", "with", "still").get(w), bow / 5f, hard[s][w] / 5f, side / 5f, worst, slowed * 20));
        }
        com.mojang.logging.LogUtils.getLogger().info("slam:{}", found);
        helper.assertTrue(hard[0][0] + hard[0][1] + hard[0][2] + hard[0][3] == 0, "a calm sea should not hit hard:" + found);
        helper.assertTrue(hard[2][0] > 10 && hard[2][0] > hard[1][0] && hard[2][0] > hard[2][3], "a storm should hit hardest, and more so under way:" + found);
        helper.succeed();
    }

    /** The water that is drawn is the water the ship rides on, and the ship rides on it. */
    private static void sea(GameTestHelper helper) {
        String shader;
        try (var in = NetTests.class.getResourceAsStream("/assets/ships/shaders/include/waves.glsl")) {
            shader = new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
        StringBuilder waves = new StringBuilder(), phases = new StringBuilder(), diagonal = new StringBuilder();
        for (double[] w : Waves.DIAGONAL) diagonal.append(diagonal.isEmpty() ? "" : ", ").append(String.format(java.util.Locale.ROOT, "vec4(%.0f, %.0f, %.0f, %s)", w[0], w[1], w[2], w[3]));
        helper.assertTrue(shader.contains("(" + diagonal + ")"), "the shader draws another diagonal sea: " + diagonal);
        for (double[] w : Waves.WAVES) {
            waves.append(waves.isEmpty() ? "" : ", ").append(String.format(java.util.Locale.ROOT, "vec4(%.0f, %.0f, %.0f, %s)", w[0], w[1], w[2], w[3]));
            phases.append(phases.isEmpty() ? "" : ", ").append(w[4] == 0 ? "0" : String.valueOf(w[4]));
        }
        helper.assertTrue(shader.contains("(" + waves + ")") && shader.contains("(" + phases + ")"), "the shader draws another sea: " + waves + " / " + phases);

        StringBuilder wake = new StringBuilder();
        for (double w : Waves.WAKE) wake.append(wake.isEmpty() ? "" : ", ").append(w);
        helper.assertTrue(shader.contains("(" + wake + ")"), "the shader draws another wake: " + wake);
        double top = 0, storm = 0, slow = 0, inside = 0, step = 0, deck = 0;
        for (double z = -140; z <= 45; z += 0.5) for (double x = -60; x <= 60; x += 0.5) {
            double h = Waves.wake(x, z, 0.35, 0, 0);
            top = Math.max(top, h);
            storm = Math.max(storm, Waves.wake(x, z, 0.35, 0, 1));
            slow = Math.max(slow, Waves.wake(x, z, 0.35 / 3, 0, 0));
            double half = dev.brunodev.ships.ShipModel.halfWidth(z, ShipShape.DRAFT);
            if (Math.abs(x) < half - 0.7 && z < 25 && z > -25) inside = Math.max(inside, Math.abs(h));
            if (Math.abs(x) < half && z < 20) deck = Math.max(deck, Waves.wake(x, z, 0.35, 0, 1));
            if (Math.abs(x) > half + 0.5) step = Math.max(step, Math.abs(Waves.wake(x + 0.5, z, 0.35, 0, 1) - Waves.wake(x, z, 0.35, 0, 1)));
            helper.assertTrue(Waves.wake(x, z, 0, 0, 1) == 0 && Waves.wake(x, z, -0.1, 0, 1) == 0, "a ship that lies still should make no wake");
            helper.assertTrue(Math.abs(h - Waves.wake(-x, z, 0.35, 0, 0)) < 1e-9, "the wake should be the same on both sides");
        }
        com.mojang.logging.LogUtils.getLogger().info("wake: up to {}, in a storm {}, slow {}, {} along the deck, {} per half block", top, storm, slow, deck, step);
        helper.assertTrue(top > 0.5 && top < 1.1 && Math.abs(storm - 2 * top) < 0.01 && slow > 0.04 && slow < 0.2, "wake " + top + ", in a storm " + storm + ", slow " + slow);
        helper.assertTrue(inside == 0, "the wake comes into the ship: " + inside);
        helper.assertTrue(step < 0.7, "the wake has a wall of " + step);

        double worstRoll = 0, worstGap = 0, jump = 0;
        for (int i = 0; i < 6000; i++) {
            ShipPose at = new ShipPose(i * 1.7, 0, -i * 0.9, i * 0.4f);
            float tide = i * 0.06f;
            Tilt tilt = Tilt.at(at, i, 1, tide, 0, Tilt.Swell.NONE);
            double heave = Tilt.heave(at, i, 1, tide, Tilt.Swell.NONE);
            worstRoll = Math.max(worstRoll, tilt.slope());
            jump = Math.max(jump, Math.abs(tilt.roll() - Tilt.at(at, i + 1, 1, tide + 0.06f, 0, Tilt.Swell.NONE).roll()));
            // Water along the hull never gets near the deck, nor below the keel
            for (int z = -24; z <= 28; z += 4) for (int x = -6; x <= 6; x += 6) {
                Vec3 w = at.toWorld(new Vec3(x, 0, z));
                double gap = Waves.height(w.x, w.z, i, 1, tide) - heave - (tilt.apply(new Vec3(x, ShipShape.DRAFT, z)).y - ShipShape.DRAFT);
                worstGap = Math.max(worstGap, Math.abs(gap));
            }
        }
        helper.assertTrue(worstRoll > 4 && worstRoll < 12, "the worst sea should tilt the deck, but not too much: " + worstRoll);
        helper.assertTrue(worstGap < ShipShape.DECK - ShipShape.DRAFT - 0.3, "water " + worstGap + " off along the hull");
        helper.assertTrue(worstGap + deck < ShipShape.DECK - ShipShape.DRAFT, "the wake, " + deck + " high on top of the worst waves, washes over the deck");
        helper.assertTrue(jump < Math.toRadians(1.2), "the deck jumps by " + Math.toDegrees(jump) + " degrees in a tick");
        helper.assertTrue(Math.abs(Waves.height(5, 9, 0, 1, 70) - Waves.height(5 + Waves.TILE, 9 - Waves.TILE, Waves.DAY, 1, 70)) < 1e-9, "the sea should repeat without a seam");
        com.mojang.logging.LogUtils.getLogger().info("sea: slope up to {}, water off the hull by up to {}, {} degrees per tick", worstRoll, worstGap, Math.toDegrees(jump));
        helper.succeed();
    }

    /** Against the tide the ship climbs the big wave and comes down behind it, gets wet and is carried off; the harder it runs, the farther people fly. */
    private static void tide(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ShipEntity ship = tank(helper, level, 34, 9);
        Vec3 start = ship.position();
        ServerPlayer loose = helper.makeMockServerPlayerInLevel(), captain = helper.makeMockServerPlayerInLevel();
        for (ServerPlayer p : java.util.List.of(loose, captain)) p.setGameMode(GameType.SURVIVAL);
        double[] shove = new double[2], bow = new double[2], roll = new double[1], drift = new double[1];
        helper.runAfterDelay(5, () -> {
            seat(ship, loose, new Vec3(-2, 6, 4));
            seat(ship, captain, new Vec3(0, 11, -15));
            ship.toggleHelm(captain);
            ship.tides().calm = false;
            ship.tides().turn(-90);   // towards the stern
            ship.setSea(0.2f);
            // Shove of the weak tide, on the way
        });
        helper.runAfterDelay(120, ship::callWave);
        helper.runAfterDelay(420, () -> {
            helper.assertTrue(shove[0] > 0, "even a weak tide throws people down, pitch was " + bow[0] + " to " + bow[1]);
            helper.assertTrue(ship.position().subtract(start).horizontalDistance() > 1 && ship.getZ() < start.z, "the tide should carry the ship aft, it went " + ship.position().subtract(start));
            helper.assertTrue(ship.tide() == -90, "the tide should have turned: " + ship.tide());
            drift[0] = ship.getZ();
            ship.slick().spots().clear();
            ship.setSea(1);
            bow[0] = bow[1] = 0;
        });
        helper.runAfterDelay(700, () -> {
            helper.assertTrue(ship.slick().spots().stream().anyMatch(s -> s.kind() == Slick.WATER), "water should come over the bow");
            ship.callWave();
        });
        for (int t = 121; t < 1000; t++) {
            int at = t;
            helper.runAfterDelay(t, () -> {
                var fall = ship.fall(loose.getId());
                if (fall != null) shove[at < 420 ? 0 : 1] = Math.hypot(fall.x(), fall.z());
                double pitch = Math.toDegrees(ship.tilt(1).pitch());
                bow[0] = Math.min(bow[0], pitch);
                bow[1] = Math.max(bow[1], pitch);
                if (at > 700) roll[0] = Math.max(roll[0], Math.abs(Math.toDegrees(ship.tilt(1).roll())));
                helper.assertTrue(!ship.isDown(captain.getId()), "the helm is something to hold on to");
            });
        }
        helper.runAfterDelay(1000, () -> {
            AutoTest.LOG.info("[TIDE] shoves {} and {}, bow up {} and down {}, roll {}, carried {} then {}, turned to {}", shove[0], shove[1], -bow[0], bow[1], roll[0], drift[0] - start.z, ship.getZ() - drift[0], ship.getYRot());
            helper.assertTrue(shove[1] > shove[0] * 1.5, "a strong tide should throw harder: " + shove[0] + " and " + shove[1]);
            helper.assertTrue(bow[0] < -9 && bow[1] > 9, "the bow should go up and then down: " + bow[0] + " to " + bow[1]);
            helper.assertTrue(drift[0] - ship.getZ() > 8, "a strong tide should carry the ship farther");
            ship.discard();
            helper.succeed();
        });
    }

    /** The clock waits until they have left the port once. Far out strange things happen more often, and the fish are worth more. */
    private static void firstDay(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ShipEntity ship = tank(helper, level, 18, 9);
        ServerPlayer ana = sailor(helper);
        Vec3 home = ship.position();
        BlockPos berth = BlockPos.containing(home.x, home.y + ShipShape.DRAFT + 2, home.z);
        var contract = ship.contract();
        helper.runAfterDelay(2, () -> {
            contract.sign(new dev.brunodev.ships.Quay(berth, dev.brunodev.ships.world.Port.OUT));
            seat(ship, ana, new Vec3(0, 11, -15.2));
        });
        helper.runAfterDelay(20, () -> {
            helper.assertTrue(contract.left() == dev.brunodev.ships.Contract.TIME, "the clock waits in the port");
            helper.assertTrue(ship.far() == 0 && ship.omen() == 0.5f, "nothing strange about the port: " + ship.omen());
            ship.setPos(home.add(0, 0, 66));
        });
        helper.runAfterDelay(50, () -> {
            helper.assertTrue(contract.left() < dev.brunodev.ships.Contract.TIME, "now the clock runs");
            ship.setPos(home);
            // As if it were that far away: the pier moves instead of the ship
            contract.sign(new dev.brunodev.ships.Quay(berth.offset(-2100, 0, 0), dev.brunodev.ships.world.Port.OUT));
            helper.assertTrue(ship.far() == 1 && ship.omen() == 2, "at the end of the chart: " + ship.far());
            contract.sign(new dev.brunodev.ships.Quay(berth, dev.brunodev.ships.world.Port.OUT));
        });
        helper.runAfterDelay(70, () -> {
            // A box from far out brings three times as much
            helper.assertTrue(contract.isDocked(), "back at the pier");
            ItemStack box = new ItemStack(ShipsMod.FISH_BOX.get());
            box.set(ShipsMod.KILOS.get(), 20);
            box.set(ShipsMod.WORTH.get(), dev.brunodev.ships.FishingNet.PRIME);
            ana.getInventory().add(box);
            contract.setMoney(0);
            contract.deliver(level, ship, ana);
            helper.assertTrue(contract.money() == 60 && contract.delivered() == 20, "paid $" + contract.money() + " for " + contract.delivered() + " kg");
            // What came up with the net sells with a click at the pier
            var cargo = ship.carga();
            helper.assertTrue(cargo.aboard() == 0, "nothing on the deck at first");
            for (int i = 0; i < 3; i++) helper.assertTrue(cargo.bring(level, ship, 1), "room for " + i);
            helper.assertTrue(!cargo.bring(level, ship, 1) && cargo.aboard() == 3 && cargo.loose() == 3, "loose on the deck: " + cargo.status());
            Vec3 at = cargo.status().pieces().getFirst().at();
            seat(ship, ana, at.add(0, 0, -1.6));
            look(ship, ana, at.add(0, 0.5, 0));
            ship.use(ana, dev.brunodev.ships.Carga.IT, true);
            helper.assertTrue(cargo.aboard() == 2 && (contract.money() == 60 + 45 || contract.money() == 60 + 75), "sold: " + contract.money());
            ship.discard();
            helper.succeed();
        });
    }

    /** Every sound has its files: the game only complains about it when it should be heard. */
    private static void sounds(GameTestHelper helper) {
        var assets = "/assets/ships/";
        try (var in = ShipsMod.class.getResourceAsStream(assets + "sounds.json")) {
            var all = com.google.gson.JsonParser.parseReader(new java.io.InputStreamReader(in, java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
            int events = dev.brunodev.ships.ShipSounds.ALL.getEntries().size();
            helper.assertTrue(all.size() == events, all.size() + " in the list, " + events + " in the game");
            for (var sound : dev.brunodev.ships.ShipSounds.ALL.getEntries()) {
                String name = sound.getId().getPath();
                helper.assertTrue(all.has(name), name + " is not in sounds.json");
                for (var file : all.getAsJsonObject(name).getAsJsonArray("sounds")) {
                    String path = file.getAsJsonObject().get("name").getAsString().substring("ships:".length());
                    helper.assertTrue(ShipsMod.class.getResource(assets + "sounds/" + path + ".ogg") != null, path + ".ogg is missing");
                }
            }
        } catch (java.io.IOException e) {
            helper.fail(e.toString());
        }
        helper.succeed();
    }

    /** Test mode keeps everything whole however worn it is; without it things break, but one at a time for one sailor. */
    /** The engine lever beside the wheel: anybody pushes it, it stays where it is, and it is what moves the ship. */
    private static void throttle(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ShipEntity ship = tank(helper, level, 18, 9);
        ServerPlayer ana = sailor(helper), rui = sailor(helper);
        Vec3 eye = new Vec3(0, 11 + 1.62, -15);
        helper.assertTrue(ShipShape.THROTTLE.equals(ShipShape.get().partAt(eye, eye.lerp(new Vec3(-1.02, 12.2, -13.88), 1.3))), "the lever should be within reach of whoever steers");
        helper.assertTrue(ShipShape.HELM.equals(ShipShape.get().partAt(eye, eye.add(0, -1, 1.5))), "and so should the helm");
        helper.runAfterDelay(2, () -> {
            seat(ship, ana, new Vec3(0, 11, -15));
            seat(ship, rui, new Vec3(-1.2, 11, -15));
            ship.use(ana, ShipShape.HELM, true);
            helper.assertTrue(ship.helmsman() == ana.getId() && ship.throttle() == 0, "she steers, the engine stands still");
            ship.steer(ana, 0, 1);
            helper.assertTrue(ship.throttle() == 0, "the wheel does not touch the lever");
            ship.steer(ana, 0, 0);
            // Somebody else has the lever
            ship.use(rui, ShipShape.THROTTLE, true);
            ship.use(rui, ShipShape.THROTTLE, false);
            helper.assertTrue(ship.throttle() == 1, "one click, one notch; holding the button adds nothing: " + ship.throttle());
            ship.steer(ana, 0, 1);
            helper.assertTrue(ship.throttle() == 1, "steering leaves the lever where he put it");
            ship.steer(ana, 0, 0);
            for (int i = 0; i < 5; i++) ship.use(rui, ShipShape.THROTTLE, true);
            helper.assertTrue(ship.throttle() == ShipEntity.MAX_THROTTLE, "full ahead is the end of it");
            rui.setShiftKeyDown(true);
            for (int i = 0; i < 9; i++) ship.use(rui, ShipShape.THROTTLE, true);
            helper.assertTrue(ship.throttle() == -1, "and astern at the other end");
            rui.setShiftKeyDown(false);
            ship.use(rui, ShipShape.THROTTLE, true);
            ship.steer(ana, 2, 0);
            helper.assertTrue(ship.throttle() == 2, "her keys move the same lever");
            ship.use(ana, ShipShape.HELM, true);
            helper.assertTrue(ship.helmsman() == -1 && ship.throttle() == 2, "it stays when she lets go of the wheel");
        });
        helper.runAfterDelay(30, () -> {
            helper.assertTrue(ship.speed() > 0.05, "nobody steers, and the ship still goes: " + ship.speed());
            ship.discard();
            helper.succeed();
        });
    }

    /** One for each from the board by the front door; on and off from either hand, and out when let go of. */
    /** What lies on the deck gets into the pockets of whoever walks there, also after minutes aboard; and the body of others turns with their view. */
    private static void pickUp(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ShipEntity ship = tank(helper, level, 18, 9);
        ServerPlayer ana = sailor(helper);
        net.minecraft.world.item.Item[] kinds = {Items.COD, Items.STICK, Items.APPLE, Items.BREAD};
        Vec3[] spots = {new Vec3(2.5, 6, 12), new Vec3(0, 6, -9), new Vec3(3.5, 6, 0), new Vec3(1, 11, -15.6)};
        ItemEntity[] items = new ItemEntity[4];
        helper.runAfterDelay(5, () -> {
            for (int i = 0; i < 4; i++) {
                Vec3 at = ship.pose().toWorld(spots[i].add(0, 0.5, 0));
                items[i] = new ItemEntity(level, at.x, at.y, at.z, new ItemStack(kinds[i], 2), 0, 0, 0);
                items[i].setDefaultPickUpDelay();
                level.addFreshEntity(items[i]);
            }
        });
        for (int i = 0; i < 4; i++) {
            int k = i;
            helper.runAfterDelay(80 + i * 10, () -> {
                Vec3 l = ship.pose().toLocal(items[k].position());
                seat(ship, ana, new Vec3(l.x + 0.8, spots[k].y, l.z));
            });
            helper.runAfterDelay(83 + i * 10, () -> ana.connection.tick());
        }
        helper.runAfterDelay(130, () -> {
            for (var kind : kinds) helper.assertTrue(ana.getInventory().countItem(kind) == 2, "should pick up what lies on the deck: " + kind);
            // The same under way, in a swell, with what someone throws away themselves
            ship.setSea(0.6f);
            ship.steer(3, 1);
        });
        Vec3[] stands = {new Vec3(2.5, 6, 12)};
        ItemEntity[] thrown = new ItemEntity[1];
        for (int t = 131; t < 420; t++) {
            int now = t;
            helper.runAfterDelay(t, () -> {
                if (now == 200) {
                    ana.getInventory().clearContent();
                    ana.setYRot(ship.pose().yaw());
                    thrown[0] = ana.drop(new ItemStack(Items.DIAMOND, 3), false, Prediction.SERVER_ONLY);
                }
                if (now > 260) {
                    Vec3 l = ship.pose().toLocal(thrown[0].position());
                    Vec3 way = l.subtract(stands[0]).multiply(1, 0, 1);
                    if (thrown[0].isAlive() && way.length() > 0.9) stands[0] = stands[0].add(way.normalize().scale(0.2));
                }
                seat(ship, ana, stands[0]);
                ana.connection.tick();
            });
        }
        helper.runAfterDelay(420, () -> {
            helper.assertTrue(ana.getInventory().countItem(Items.DIAMOND) == 3, "should pick up what was thrown on the deck under way");
            helper.assertTrue(ana.getDeltaMovement().length() < 0.1, "nobody falls through the deck on the server: " + ana.getDeltaMovement());
            // As a client hears about others: which way they turn counts, where they are does not
            net.minecraft.world.entity.InterpolationHandler news;
            try {
                var make = net.minecraft.world.entity.SteppedInterpolationHandler.class.getDeclaredConstructor(Entity.class, int.class);
                make.setAccessible(true);
                news = make.newInstance(ana, 3);
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(e);
            }
            Vec3 place = ana.position();
            ana.setYRot(10);
            news.interpolateTo(net.minecraft.world.entity.PositionPath.of(place.add(3, 0, 0)), 130, 20, true);
            for (int i = 0; i < 4; i++) dev.brunodev.ships.Rider.turn(ana, news);
            helper.assertTrue(Math.abs(ana.getYRot() - 130) < 1 && ana.position().distanceTo(place) < 1e-6, "should turn without leaving their place: " + ana.getYRot() + ", " + ana.position().subtract(place));
            helper.assertTrue(Math.abs(dev.brunodev.ships.Rider.heading(new Vec3(0, 0, 0.2), 20)) < 1 && Math.abs(net.minecraft.util.Mth.wrapDegrees(dev.brunodev.ships.Rider.heading(new Vec3(0, 0, -0.2), 20))) < 1,
                "the body points along the path, also walking backwards");
            helper.succeed();
        });
    }

    private static void flashlight(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ShipEntity ship = tank(helper, level, 18, 9);
        ServerPlayer ana = sailor(helper);
        reach(helper, new Vec3(0.2, 6, -11.8), new Vec3(-0.5, 7.45, -11.78), "flashlights");
        helper.runAfterDelay(2, () -> {
            seat(ship, ana, new Vec3(0.2, 6, -11.8));
            for (int i = 0; i < 2; i++) ship.use(ana, ShipShape.get().part("flashlights"), true);
            helper.assertTrue(ana.getInventory().countItem(ShipsMod.FLASHLIGHT.get()) == 1, "one flashlight each: " + ana.getInventory().countItem(ShipsMod.FLASHLIGHT.get()));
            ana.getInventory().clearContent();
            ItemStack torch = new ItemStack(ShipsMod.FLASHLIGHT.get());
            ana.setItemInHand(InteractionHand.MAIN_HAND, torch);
            helper.assertTrue(!Flashlight.isLit(ana), "it hangs there switched off");
            torch.use(level, ana, InteractionHand.MAIN_HAND);
            helper.assertTrue(Flashlight.isLit(ana), "a click switches it on");
            torch.use(level, ana, InteractionHand.MAIN_HAND);
            helper.assertTrue(!Flashlight.isLit(ana) && !torch.has(ShipsMod.LIT), "and off again");
            ana.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ShipsMod.MOP.get()));
            ana.setItemInHand(InteractionHand.OFF_HAND, torch);
            torch.use(level, ana, InteractionHand.OFF_HAND);
            helper.assertTrue(!Flashlight.isLit(ana), "work with the other hand does not switch it");
            Flashlight.toggle(ana);
            helper.assertTrue(Flashlight.isLit(ana), "but the key does");
            ItemEntity dropped = new ItemEntity(level, ana.getX(), ana.getY() + 1, ana.getZ(), torch.copy());
            level.addFreshEntity(dropped);
            helper.runAfterDelay(5, () -> {
                helper.assertTrue(dropped.isAlive() && dropped.getItem().is(ShipsMod.FLASHLIGHT) && !Flashlight.isLit(dropped.getItem()), "one that is dropped goes out");
                helper.assertTrue(Flashlight.isLit(ana), "the one in the hand stays on");
                dropped.discard();
                ship.discard();
                helper.succeed();
            });
        });
        // Their light stops at the walls
        dev.brunodev.ships.Lamps lamps = ShipShape.get().lamps();
        double down = lamps.reach(new ShipModel.P(0, 7.5, 5), new ShipModel.P(0, -1, 0), 48), out = lamps.reach(new ShipModel.P(0, 30, 5), new ShipModel.P(0, 1, 0), 48);
        helper.assertTrue(Math.abs(down - 1.5) < 0.3 && out == 48, "the deck is in the way, the sky is not: " + down + ", " + out);
    }

    /** Pools of light under the lamps, walls that stop them, and the searchlights along the bow. */
    private static void lamps(GameTestHelper helper) {
        dev.brunodev.ships.Lamps lamps = ShipShape.get().lamps();
        helper.assertTrue(lamps.all().size() > 20, "there are lamps aboard: " + lamps.all().size());
        double deck = lamps.at(0, 7, 5), stern = lamps.at(0, 7, -27), sea = lamps.at(0, 4, 60);
        helper.assertTrue(deck > 4 && deck < 12, "the work deck has some light, far from day: " + deck);
        helper.assertTrue(stern < deck && sea == 0, "less aft, none out at sea: " + stern + ", " + sea);
        for (dev.brunodev.ships.Lamps.Lamp lamp : lamps.all()) {
            double near = lamps.at(lamp.at().x(), lamp.at().y() - 0.6, lamp.at().z());
            helper.assertTrue(near > (lamp.range() < 4 ? 4 : 9), "bright right below the lamp at " + lamp.at() + ": " + near);
        }
        // The mast lights hang over the deck, and the hold is under it
        helper.assertTrue(lamps.at(3.5, ShipModel.DECK + 0.5, 3) > lamps.at(3.5, ShipModel.LOWER + 0.5, 3), "the deck keeps their light out of the hold");
        helper.assertTrue(lamps.beam(0, 8, 70) > 4 && lamps.beam(0, 8, -40) == 0 && lamps.beam(40, 8, 10) == 0, "the searchlights only point ahead: " + lamps.beam(0, 8, 70));
        helper.succeed();
    }

    private static void trouble(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ShipEntity ship = tank(helper, level, 18, 9);
        ServerPlayer ana = sailor(helper);
        ship.leaks().calm = false;
        java.util.function.IntSupplier broken = () -> {
            int n = Integer.bitCount(ship.leaks().status().open());
            for (int i = 0; i < Machinery.COUNT; i++) if (ship.machinery().isBroken(i)) n++;
            return n;
        };
        Runnable storm = () -> {
            for (int i = 0; i < Machinery.COUNT; i++) ship.machinery().setCondition(i, 0);
            for (int i = 0; i < 300; i++) ship.bigWave();
        };
        helper.runAfterDelay(2, () -> {
            seat(ship, ana, new Vec3(0, 11, -15.2));
            ship.trouble().setPeaceful(true);
        });
        helper.runAfterDelay(6, () -> {
            storm.run();
            helper.assertTrue(broken.getAsInt() == 0, "nothing breaks in test mode, but " + broken.getAsInt() + " did");
            ship.machinery().breakDown(level, ship, 0);
            helper.assertTrue(broken.getAsInt() == 1, "but on command it does");
            ship.repairAll();
            helper.assertTrue(broken.getAsInt() == 0 && ship.machinery().condition(3) == 1, "and is repaired on command");
            ship.trouble().setPeaceful(false);
            storm.run();
            helper.assertTrue(broken.getAsInt() == 1, "one thing at a time for one sailor, not " + broken.getAsInt());
            ship.discard();
            helper.succeed();
        });
    }

    /** Man overboard: thrown, held on to, hauled in and up; by oneself, slowly; torn away by a ship under way; and the cold. */
    private static void lifebuoy(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ShipEntity ship = tank(helper, level, 18, 9);
        ServerPlayer ana = sailor(helper), bia = sailor(helper);
        var buoy = ship.lifebuoy();
        BlockPos rack = ShipShape.get().part("buoy0"), toss = dev.brunodev.ships.Lifebuoy.THROW, pull = dev.brunodev.ships.Lifebuoy.PULL;
        Vec3 by = new Vec3(-4.5, 6, -1.2);
        int[] took = new int[2];
        Runnable swim = () -> {
            ship.unseat(bia);
            bia.setPos(buoy.status().rings().getFirst().at().add(-0.8, -1.2, 0));
            bia.baseTick();
        };
        Runnable cast = () -> {
            seat(ship, ana, by);
            look(ship, ana, new Vec3(-13, 6, -1.2));
            ship.use(ana, rack, true);
            helper.assertTrue(buoy.status().heldBy(ana.getId()) == 0, "she should have it in her hands: " + buoy.status());
            ship.use(ana, toss, true);
        };
        helper.runAfterDelay(5, () -> seat(ship, bia, new Vec3(-4.5, 6, 1)));
        helper.runAfterDelay(8, () -> {
            helper.assertTrue(buoy.status().lost().isEmpty(), "nobody is lost yet");
            ship.unseat(bia);
            bia.setPos(ship.pose().toWorld(new Vec3(-15.5, 2.3, 8)));
            bia.baseTick();
            cast.run();
        });
        helper.runAfterDelay(50, () -> {
            var it = buoy.status();
            Vec3 l = ship.pose().toLocal(it.rings().getFirst().at());
            AutoTest.LOG.info("[BUOY] thrown to {}", l);
            helper.assertTrue(it.lost().equals(java.util.List.of(bia.getId())), "somebody is overboard: " + it);
            helper.assertTrue(l.x < -11 && Math.abs(l.y - ShipShape.DRAFT) < 0.6 && it.clingers().isEmpty(), "it should float some way off: " + l);
            swim.run();
        });
        helper.runAfterDelay(53, () -> helper.assertTrue(buoy.has(bia.getId()) && ship.isCaught(bia.getId()) && ship.crew() == 1, "she should hold on: " + buoy.status()));
        for (int t = 60; t < 420; t++) {
            int tick = t;
            helper.runAfterDelay(t, () -> {
                if (took[0] == 0 && buoy.has(bia.getId()) && tick % 5 == 0) ship.use(ana, rack, false);
                if (took[0] == 0 && !buoy.has(bia.getId())) took[0] = tick - 60;
            });
        }
        helper.runAfterDelay(420, () -> {
            AutoTest.LOG.info("[BUOY] hauled in within {} ticks", took[0]);
            Vec3 l = ship.riders().containsKey(bia.getId()) ? ship.riders().get(bia.getId()).local : null;
            helper.assertTrue(l != null && Math.abs(l.y - 6) < 0.1 && l.x > -5 && free(ShipShape.get(), l), "she should stand on the deck, is at " + l + ", " + buoy.status());
            helper.assertTrue(buoy.status().rings().getFirst().state() == dev.brunodev.ships.Lifebuoy.STOWED && buoy.status().lost().isEmpty(), "all as before: " + buoy.status());
            // Onto the deck, and back
            look(ship, ana, new Vec3(3, 6, -1.2));
            ship.use(ana, rack, true);
            ship.use(ana, toss, true);
        });
        for (int t = 460; t < 520; t += 5) helper.runAfterDelay(t, () -> {
            if (buoy.status().rings().getFirst().state() == dev.brunodev.ships.Lifebuoy.OUT) ship.use(ana, rack, false);
        });
        helper.runAfterDelay(525, () -> {
            helper.assertTrue(buoy.status().rings().getFirst().state() == dev.brunodev.ships.Lifebuoy.STOWED, "back from the deck: " + buoy.status());
            cast.run();
        });
        helper.runAfterDelay(560, swim);
        // All by herself
        for (int t = 565; t < 1100; t++) {
            int tick = t;
            helper.runAfterDelay(t, () -> {
                if (took[1] == 0 && buoy.has(bia.getId()) && tick % 5 == 0) new dev.brunodev.ships.net.ShipUse(ship.getId(), pull, false).handle(bia);
                if (took[1] == 0 && !buoy.has(bia.getId())) took[1] = tick - 565;
            });
        }
        helper.runAfterDelay(1100, () -> {
            AutoTest.LOG.info("[BUOY] alone within {} ticks", took[1]);
            helper.assertTrue(took[1] > took[0] && ship.riders().containsKey(bia.getId()) && ship.riders().get(bia.getId()).local.y > 5.9, "she should get aboard by herself, slowly: " + took[1] + ", " + buoy.status());
            cast.run();
        });
        helper.runAfterDelay(1140, () -> {
            swim.run();
            ship.steer(3, 0);
        });
        helper.runAfterDelay(1145, () -> helper.assertTrue(buoy.has(bia.getId()), "she holds on again"));
        helper.runAfterDelay(1400, () -> {
            helper.assertTrue(!buoy.has(bia.getId()) && !ship.riders().containsKey(bia.getId()), "a ship under way should tear it from her hands: " + buoy.status());
            helper.assertTrue(buoy.status().lost().contains(bia.getId()) && bia.getTicksFrozen() == 0, "in the water, not cold yet: " + bia.getTicksFrozen());
            buoy.chill(bia.getId(), dev.brunodev.ships.Lifebuoy.COLD);
        });
        helper.runAfterDelay(1403, () -> {
            helper.assertTrue(bia.isFullyFrozen(), "she should be freezing: " + bia.getTicksFrozen());
            ship.discard();
            helper.succeed();
        });
    }

    /** The figurehead: still while watched and by day, after people or the catch otherwise, and over the side with a few blows. */
    /** Players that earlier tests in the same place left there might be looking, or be caught. */
    private static void alone(ServerLevel level, ShipEntity ship, ServerPlayer... crew) {
        for (ServerPlayer p : java.util.List.copyOf(level.players())) if (!java.util.List.of(crew).contains(p) && p.distanceTo(ship) < 400) level.getServer().getPlayerList().remove(p);
    }

    private static ItemStack lamp() {
        ItemStack lamp = new ItemStack(ShipsMod.FLASHLIGHT.get());
        lamp.set(ShipsMod.LIT.get(), true);
        return lamp;
    }

    /** He passes for one of the crew until light falls on his face; he throws people into the sea, unless they struggle or a friend hits him; blows send him back. */
    private static void afogado(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ShipEntity ship = tank(helper, level, 18, 9);
        ServerPlayer ana = sailor(helper), rui = sailor(helper);
        alone(level, ship, ana, rui);
        var it = ship.haunting().drowned();
        ship.carranca().night = true;
        BlockPos hit = dev.brunodev.ships.Catch.HIT;
        int[] seen = new int[2];
        helper.runAfterDelay(5, () -> {
            seat(ship, ana, new Vec3(0, 11, -15));
            seat(ship, rui, new Vec3(1.2, 11, -15));
            ship.haunting().summon(level, ship, dev.brunodev.ships.Haunting.DROWNED);
        });
        helper.runAfterDelay(60, () -> {
            var s = it.status();
            helper.assertTrue(s.at() != null && s.isHidden() && (s.mimic() == ana.getId() || s.mimic() == rui.getId()), "he should have come over the rail as one of them: " + s);
            // From behind there is nothing to see
            it.place(new Vec3(4.6, 6, 7), ana.getId());
            seat(ship, rui, new Vec3(1, 6, 7));
            rui.setItemInHand(InteractionHand.MAIN_HAND, lamp());
            look(ship, rui, new Vec3(4.6, 7.6, 7));
        });
        helper.runAfterDelay(90, () -> {
            helper.assertTrue(it.status().isHidden(), "his back tells nothing: " + it.status());
            it.place(new Vec3(4.6, 6, 7), ana.getId());
            seat(ship, rui, new Vec3(4.6, 6, 10.5));
            look(ship, rui, new Vec3(4.6, 7.6, 7));
        });
        // From the bow he is seen from the side at first; then he turns away
        helper.runAfterDelay(92, () -> {
            var s = it.status();
            it.place(new Vec3(4.6, 6, 7), ana.getId());
            seat(ship, rui, new Vec3(5, 6, 10));
            look(ship, rui, new Vec3(4.6, 7.6, 7));
            AutoTest.LOG.info("[AFOGADO] from the side: {}", s);
            // His face
            it.place(new Vec3(3, 6, 7), ana.getId());
            seat(ship, rui, new Vec3(5.2, 6, 9));
            look(ship, rui, new Vec3(3, 7.6, 7));
        });
        helper.runAfterDelay(97, () -> helper.assertTrue(it.status().state() == dev.brunodev.ships.Afogado.SHOWN, "light in his face shows what he is: " + it.status()));
        helper.runAfterDelay(100, () -> {
            rui.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            it.place(new Vec3(4.4, 6, 7), ana.getId());
            seat(ship, rui, new Vec3(3.4, 6, 7));
        });
        // Too close for too long: he takes them, and nobody helps
        for (int t = 101; t < 480; t++) {
            int at = t;
            helper.runAfterDelay(t, () -> {
                if (it.status().victim() == rui.getId() && seen[0]++ == 0) AutoTest.LOG.info("[AFOGADO] took them at {}", at);
                if (seen[0] > 0 && seen[1] == 0 && it.status().victim() == -1) {
                    seen[1] = at;
                    helper.assertTrue(ship.isDown(rui.getId()), "thrown, not put down");
                    helper.assertTrue(it.status().state() == dev.brunodev.ships.Afogado.LEAPS, "he goes after them: " + it.status());
                }
            });
        }
        helper.runAfterDelay(480, () -> {
            helper.assertTrue(seen[1] > 0, "he should have thrown them: " + it.status());
            Vec3 l = ship.pose().toLocal(rui.position());
            helper.assertTrue(l.x > ShipModel.halfWidth(l.z, 6) + 0.5 && l.y > 7, "over the rail, not at " + l);
            helper.assertTrue(it.status().at() == null, "and he is gone: " + it.status());
            // Struggling
            seat(ship, rui, new Vec3(2, 6, 6));
            it.place(new Vec3(1, 6, 6), ana.getId());
        });
        int[] clicks = new int[1];
        for (int t = 481; t < 700; t += 4) helper.runAfterDelay(t, () -> {
            // Once is enough: out of his way, or he has them again
            if (seen[1] == -1 && it.status().victim() == -1) seat(ship, rui, new Vec3(1.2, 11, -15));
            if (it.status().victim() != rui.getId()) return;
            clicks[0]++;
            it.struggle(ship, rui);
            if (it.status().grip() > 96) seen[1] = -1;
        });
        helper.runAfterDelay(700, () -> {
            helper.assertTrue(clicks[0] > 10 && seen[1] == -1, "clicks should free them, had " + clicks[0] + ": " + it.status());
            AutoTest.LOG.info("[AFOGADO] free after {} clicks, {}", clicks[0], it.status());
            // A friend's blow frees them; the third sends him back
            seat(ship, ana, new Vec3(-2, 6, 6));
            seat(ship, rui, new Vec3(1, 6, 6));
            it.place(new Vec3(0, 6, 6), ana.getId());
        });
        int[] freed = new int[1], blows = new int[1];
        for (int t = 701; t < 900; t += 5) helper.runAfterDelay(t, () -> {
            var s = it.status();
            if (s.at() == null || s.state() == dev.brunodev.ships.Afogado.LEAPS || s.isHidden() || ship.isDown(ana.getId())) return;
            if (s.victim() == ana.getId()) {
                it.struggle(ship, ana);
                return;
            }
            boolean held = s.victim() == rui.getId();
            seat(ship, ana, new Vec3(s.at().x - 1.3, 6, s.at().z));
            look(ship, ana, s.at().add(0, 1.2, 0));
            ship.use(ana, hit, true);
            blows[0]++;
            if (held && it.status().victim() == -1) freed[0]++;
        });
        helper.runAfterDelay(900, () -> {
            helper.assertTrue(freed[0] > 0 && blows[0] >= 3 && it.status().at() == null, "blows should free the friend and get rid of him: " + freed[0] + ", " + blows[0] + ", " + it.status());
            // Left alone, he comes closer by himself
            seat(ship, rui, new Vec3(0, 11, -15));
            seat(ship, ana, new Vec3(0.5, 6, 12));
            look(ship, ana, new Vec3(0.5, 7.6, 30));
            it.place(new Vec3(-4.4, 6, -4), rui.getId());
        });
        for (int t = 901; t < 2380; t++) helper.runAfterDelay(t, () -> {
            if (it.status().victim() == ana.getId()) seen[0] = -1;
        });
        helper.runAfterDelay(2380, () -> {
            helper.assertTrue(seen[0] == -1, "he should have come for her: " + it.status());
            ship.discard();
            helper.succeed();
        });
    }

    /** He stands still while watched, picks whoever is alone, opens doors, is driven off by light and comes back, and pulls people over the rail from outside. */
    private static void afogadoMind(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ShipEntity ship = tank(helper, level, 18, 9);
        ServerPlayer ana = sailor(helper), rui = sailor(helper), bia = sailor(helper);
        alone(level, ship, ana, rui, bia);
        var it = ship.haunting().drowned();
        ship.carranca().night = true;
        Vec3 bridge = new Vec3(0, 11, -15), work = new Vec3(-4.4, 6, 0);
        int[] t0 = new int[4];
        helper.runAfterDelay(5, () -> {
            seat(ship, ana, bridge);
            seat(ship, bia, bridge.add(1, 0, 0));
            seat(ship, rui, new Vec3(-4, 6, 11));
            it.place(work, ana.getId());
        });
        for (int t = 6; t < 75; t++) helper.runAfterDelay(t, () -> look(ship, rui, it.status().at().add(0, 1.3, 0)));
        helper.runAfterDelay(75, () -> {
            helper.assertTrue(it.status().at().distanceTo(work) < 0.01, "he moved while watched: " + it.status());
            look(ship, rui, new Vec3(-4, 7.6, 40));
        });
        helper.runAfterDelay(175, () -> {
            AutoTest.LOG.info("[AFOGADO] unseen: {}, aboard {}, rui {}", it.status(), ship.riders().keySet(), rui.getId());
            // Rui is alone and looks away: now and then he is there and has him by now
            helper.assertTrue((it.status().isHidden() || it.status().victim() == rui.getId()) && it.status().at().distanceTo(work) > 1, "he should have moved unseen: " + it.status());
            // Two together, close by, and one alone
            it.place(new Vec3(-4.4, 6, 8), -1);
            seat(ship, ana, new Vec3(3, 6, 11));
            seat(ship, rui, new Vec3(1.6, 6, 11));
            seat(ship, bia, new Vec3(3.4, 6, -6.5));
            for (ServerPlayer p : new ServerPlayer[] {ana, rui}) look(ship, p, new Vec3(3, 7.6, 40));
            look(ship, bia, new Vec3(3.4, 7.6, -40));
        });
        for (int t = 176; t < 1100; t++) {
            int at = t;
            helper.runAfterDelay(t, () -> {
                int victim = it.status().victim();
                if (victim == -1 || t0[0] != 0) return;
                t0[0] = at;
                AutoTest.LOG.info("[AFOGADO] took the lonely one after {}", at - 175);
                helper.assertTrue(victim == bia.getId(), "he should have picked the one alone");
            });
        }
        helper.runAfterDelay(1100, () -> {
            helper.assertTrue(t0[0] > 0, "he should have taken somebody: " + it.status());
            // Into the house, through a heavy door
            for (ServerPlayer p : new ServerPlayer[] {ana, bia}) seat(ship, p, bridge);
            ship.doors().set(level, ship, 0, false);
            seat(ship, rui, new Vec3(0, 6, -8));
            it.place(new Vec3(0, 6, -4), ana.getId());
            rui.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            seat(ship, ana, new Vec3(0, 6, -5.6));
            look(ship, ana, new Vec3(0, 7.2, -4));
            ship.use(ana, dev.brunodev.ships.Catch.HIT, true);
            helper.assertTrue(it.status().state() == dev.brunodev.ships.Afogado.SHOWN, "a blow shows him: " + it.status());
            seat(ship, ana, bridge);
        });
        helper.runAfterDelay(1165, () -> seat(ship, rui, new Vec3(0, 6, -13)));
        for (int t = 1166; t < 1500; t++) {
            int at = t;
            helper.runAfterDelay(t, () -> {
                if (t0[1] == 0 && !dev.brunodev.ships.Doors.isShut(ship.doors().bits(), 0)) t0[1] = at;
                if (t0[2] == 0 && it.status().victim() == rui.getId()) t0[2] = at;
            });
        }
        helper.runAfterDelay(1500, () -> {
            AutoTest.LOG.info("[AFOGADO] door open after {}, took him after {}: {}", t0[1] - 1165, t0[2] - 1165, it.status());
            helper.assertTrue(t0[1] - 1165 >= 90 && t0[2] >= t0[1], "a shut door holds him up, and no more than that: " + t0[1] + ", " + t0[2] + ", " + it.status());
            // Light drives him off
            it.place(new Vec3(4, 6, 2), rui.getId());
            seat(ship, ana, new Vec3(4, 6, 0.6));
            look(ship, ana, new Vec3(4, 7.2, 2));
            ship.use(ana, dev.brunodev.ships.Catch.HIT, true);
            seat(ship, ana, new Vec3(4, 6, 12));
            ana.setItemInHand(InteractionHand.MAIN_HAND, lamp());
        });
        for (int t = 1501; t < 1700; t++) helper.runAfterDelay(t, () -> {
            var s = it.status();
            if (s.at() != null) look(ship, ana, s.at().add(0, 1.6, 0));
            if (s.state() == dev.brunodev.ships.Afogado.BLINDED) t0[3]++;
        });
        helper.runAfterDelay(1700, () -> {
            AutoTest.LOG.info("[AFOGADO] blinded for {}: {}", t0[3], it.status());
            helper.assertTrue(it.status().at() == null && t0[3] > 30 && ship.haunting().isActive(), "light drives him off, but not for good: " + t0[3] + ", " + it.status());
            ana.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            seat(ship, ana, bridge.add(1, 0, 0));
            rui.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            seat(ship, rui, bridge);
        });
        int[] back = new int[1];
        for (int t = 1701; t < 2750; t++) helper.runAfterDelay(t, () -> {
            if (it.status().at() != null) back[0]++;
        });
        helper.runAfterDelay(2750, () -> {
            helper.assertTrue(back[0] > 0, "he should have come back: " + it.status());
            // From outside
            it.lurk(new Vec3(4, 6, 4), ana.getId());
            seat(ship, rui, new Vec3(ShipModel.halfWidth(7, 6) - 0.8, 6, 7));
            look(ship, rui, new Vec3(0, 7.6, 7));
        });
        int[] clicks = new int[2];
        for (int t = 2751; t < 3000; t += 4) helper.runAfterDelay(t, () -> {
            if (it.status().victim() != rui.getId()) return;
            clicks[0]++;
            it.struggle(ship, rui);
        });
        helper.runAfterDelay(3000, () -> {
            Vec3 l = ship.riders().containsKey(rui.getId()) ? ship.pose().toLocal(rui.position()) : null;
            AutoTest.LOG.info("[AFOGADO] from outside: {} clicks, {}, {}", clicks[0], l, it.status());
            helper.assertTrue(clicks[0] > 8 && it.status().victim() == -1 && !ship.isDown(rui.getId()) && l != null && Math.abs(l.x) < ShipModel.halfWidth(7, 6) && l.y > 5.9, "whoever struggles gets back on deck: " + clicks[0] + ", " + l + ", " + it.status());
            // Nobody helps, nobody struggles
            it.lurk(new Vec3(4, 6, 7), ana.getId());
            seat(ship, rui, new Vec3(ShipModel.halfWidth(7, 6) - 0.8, 6, 7));
        });
        for (int t = 3001; t < 3300; t++) helper.runAfterDelay(t, () -> {
            if (it.status().victim() == rui.getId()) clicks[1] |= 1;
            if (ship.isDown(rui.getId())) clicks[1] |= 2;
        });
        helper.runAfterDelay(3300, () -> {
            helper.assertTrue((clicks[1] & 2) != 0, "pulled over the rail: " + clicks[1] + ", " + it.status());
            ship.discard();
            helper.succeed();
        });
    }

    /** It comes in through a leak, eats and grows, cuts the power; a shut door holds it up; light only holds it off, and enough of it drives it out. */
    private static void coisa(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ShipEntity ship = tank(helper, level, 18, 9);
        ServerPlayer ana = sailor(helper);
        alone(level, ship, ana);
        var it = ship.haunting().cellar();
        ship.carranca().night = true;
        int[] was = new int[1];
        float[] size = new float[1];
        boolean[] got = new boolean[3];
        helper.runAfterDelay(5, () -> {
            seat(ship, ana, new Vec3(0, 11, -15));
            ship.stow(30);
            was[0] = ship.cargo();
            ship.haunting().summon(level, ship, dev.brunodev.ships.Haunting.CELLAR);
            size[0] = it.size();
            helper.assertTrue(it.status().at() != null && ship.leaks().status().open() != 0, "it should make a leak to come in: " + it.status());
        });
        for (int t = 6; t < 1600; t++) helper.runAfterDelay(t, () -> {
            if (ship.cargo() < was[0]) got[0] = true;
            if (!ship.machinery().powered()) got[1] = true;
            if (it.status().up() > 0.99f) got[2] = true;
        });
        int[] at = new int[1];
        helper.runAfterDelay(1600, () -> {
            helper.assertTrue(got[0] && it.size() > size[0], "it should eat and grow: " + it.size());
            helper.assertTrue(got[1], "it should cut the power: " + it.status());
            helper.assertTrue(got[2], "it should walk on the ceiling: " + it.status());
            // Two shut doors between them
            for (int door = 15; door <= 16; door++) ship.doors().set(level, ship, door, false);
            it.place(new Vec3(-2.6, 1, -11.6));
        });
        for (int t = 1601; t < 1950; t++) {
            int now = t;
            helper.runAfterDelay(t, () -> {
                // Up and down the hold
                if (at[0] == 0) run(ship, ana, new Vec3(0, 1, 6 + Math.abs(now % 40 - 20) * 0.15));
                if (at[0] == 0 && it.holds(ana.getId())) at[0] = now - 1600;
            });
        }
        helper.runAfterDelay(1950, () -> {
            helper.assertTrue(at[0] > 150, "it should get her, but only after the doors: " + at[0] + ", " + it.status());
            AutoTest.LOG.info("[COISA] grown {}, got her after {} ticks", it.size(), at[0]);
            ana.setHealth(20);
            ana.setSprinting(false);
            it.place(new Vec3(0, 1, 6.6));
            if (!Flashlight.isLit(ana)) ana.setItemInHand(InteractionHand.MAIN_HAND, lamp());
            seat(ship, ana, new Vec3(0, 1, 13));
        });
        boolean[] caught = new boolean[1];
        for (int t = 1951; t < 3000; t++) helper.runAfterDelay(t, () -> {
            caught[0] |= it.holds(ana.getId());
            Vec3 p = it.status().at();
            if (p == null) return;
            seat(ship, ana, p.z < 5 ? new Vec3(0, 1, Math.min(12, p.z + 7)) : new Vec3(0, 1, 13));
            look(ship, ana, it.status().middle());
        });
        helper.runAfterDelay(3000, () -> {
            helper.assertTrue(it.status().at() == null && !caught[0], "enough light should drive it out: " + it.status() + ", " + it.dazzled());
            ship.discard();
            helper.succeed();
        });
    }

    private static void run(ShipEntity ship, ServerPlayer player, Vec3 to) {
        player.setSprinting(true);
        seat(ship, player, to);
    }

    /** Lamps and company keep the mind whole, the dark and being alone wear it down, a death more so; it is saved, and heals by day. */
    private static void sanity(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ShipEntity ship = tank(helper, level, 18, 9);
        ServerPlayer ana = sailor(helper);
        alone(level, ship, ana);
        ServerPlayer rui = sailor(helper), bia = sailor(helper);
        var mind = ship.haunting().sanity();
        ship.carranca().night = true;
        Vec3 bridge = new Vec3(0, 11, -15), hold = new Vec3(0, 1, 14);
        float[] was = new float[3];
        helper.runAfterDelay(5, () -> {
            seat(ship, ana, bridge);
            seat(ship, rui, bridge.add(1, 0, 0));
            seat(ship, bia, hold);
            for (ServerPlayer p : new ServerPlayer[] {ana, rui, bia}) mind.set(p, 80);
        });
        helper.runAfterDelay(205, () -> {
            helper.assertTrue(mind.of(ana) > 81 && mind.of(rui) > 81, "light and company should help: " + mind.of(ana) + ", " + mind.of(rui));
            was[0] = 80 - mind.of(bia);
            helper.assertTrue(was[0] > 0.5, "being alone should not: " + mind.of(bia));
            seat(ship, rui, new Vec3(-2, 11, -14.4));
            ship.use(rui, ShipShape.get().part(dev.brunodev.ships.Haunting.SWITCH), true);
            helper.assertTrue(ship.haunting().isDark(), "the lights should be out");
            mind.set(bia, 80);
        });
        helper.runAfterDelay(405, () -> {
            was[1] = 80 - mind.of(bia);
            helper.assertTrue(was[1] > was[0] * 2, "the dark should be worse: " + was[1] + " after " + was[0]);
            bia.setItemInHand(InteractionHand.MAIN_HAND, lamp());
            mind.set(bia, 80);
        });
        helper.runAfterDelay(605, () -> {
            was[2] = 80 - mind.of(bia);
            helper.assertTrue(was[2] < was[1] * 0.75, "a flashlight should help: " + was[2] + " after " + was[1]);
            AutoTest.LOG.info("[SANITY] in 200 ticks alone {}, in the dark {}, with a light {}", was[0], was[1], was[2]);
            var out = net.minecraft.world.level.storage.TagValueOutput.createWithContext(net.minecraft.util.ProblemReporter.DISCARDING, level.registryAccess());
            mind.set(bia, 33);
            ship.saveWithoutId(out);
            ShipEntity copy = new ShipEntity(ShipsMod.SHIP.get(), level);
            copy.load(net.minecraft.world.level.storage.TagValueInput.create(net.minecraft.util.ProblemReporter.DISCARDING, level.registryAccess(), out.buildResult()));
            helper.assertTrue(Math.abs(copy.haunting().sanity().of(bia) - 33) < 0.01, "it should be saved: " + copy.haunting().sanity().of(bia));
            mind.set(ana, 60);
            mind.set(rui, 60);
            rui.kill(level);
        });
        helper.runAfterDelay(620, () -> {
            helper.assertTrue(mind.of(ana) < 45, "she saw him die: " + mind.of(ana));
            ship.carranca().night = false;
            mind.set(ana, 40);
        });
        helper.runAfterDelay(720, () -> {
            helper.assertTrue(mind.of(ana) > 48, "by day it heals: " + mind.of(ana));
            ship.discard();
            helper.succeed();
        });
    }

    /** It opens, takes the mind of who looks and comes nearer, leaves the others alone, and closes when nobody looks. */
    private static void olho(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ShipEntity ship = tank(helper, level, 18, 9);
        ServerPlayer ana = sailor(helper);
        alone(level, ship, ana);
        ServerPlayer rui = sailor(helper);
        var it = ship.haunting().olho();
        var mind = ship.haunting().sanity();
        ship.carranca().night = true;
        Vec3[] at = new Vec3[1];
        helper.runAfterDelay(5, () -> {
            seat(ship, ana, new Vec3(3, 6, 12));
            seat(ship, rui, new Vec3(2, 6, 12));
            // Straight ahead of the bow there is room for it in the tank
            it.open(Math.PI / 2);
        });
        for (int t = 6; t < 420; t++) helper.runAfterDelay(t, () -> {
            if (it.status().at() != null) at[0] = it.status().at();
            seat(ship, ana, new Vec3(3, 8, 26));
            seat(ship, rui, new Vec3(2, 8, 26));
            look(ship, ana, at[0].add(0, 1.5, 0));
            look(ship, rui, new Vec3(2, 9, 0));
        });
        double[] far = new double[1];
        helper.runAfterDelay(120, () -> {
            helper.assertTrue(it.isHere() && it.status().lids() > 0.9, "it should be open: " + it.status());
            helper.assertTrue(it.isWatchedBy(ship, ana) && !it.isWatchedBy(ship, rui), "only she looks at it");
            mind.set(ana, 100);
            mind.set(rui, 90);
            far[0] = it.far();
        });
        helper.runAfterDelay(320, () -> {
            helper.assertTrue(mind.of(ana) < 60 && mind.of(ana) > 30, "looking should cost her: " + mind.of(ana));
            helper.assertTrue(mind.of(rui) > 85, "but not him: " + mind.of(rui));
            helper.assertTrue(it.far() < far[0] - 3, "it should come nearer: " + far[0] + " to " + it.far());
        });
        helper.runAfterDelay(421, () -> look(ship, ana, new Vec3(3, 9, 0)));
        for (int t = 422; t < 1000; t++) helper.runAfterDelay(t, () -> look(ship, ana, new Vec3(3, 9, 0)));
        helper.runAfterDelay(1000, () -> {
            helper.assertTrue(!it.isHere(), "it should close when nobody looks: " + it.status());
            ship.discard();
            helper.succeed();
        });
    }

    /** Who keeps low and still is not found; who runs is, even under burning lamps, which it breaks; a friend pulls them back. */
    private static void coisaMind(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ShipEntity ship = tank(helper, level, 18, 9);
        ServerPlayer ana = sailor(helper);
        alone(level, ship, ana);
        ServerPlayer rui = sailor(helper);
        var it = ship.haunting().cellar();
        ship.carranca().night = true;
        int[] at = new int[2];
        helper.runAfterDelay(5, () -> {
            seat(ship, rui, new Vec3(0, 11, -15));
            seat(ship, ana, new Vec3(0, 1, 14));
            ana.setShiftKeyDown(true);
            it.place(new Vec3(0, 1, 6.6));
        });
        for (int t = 6; t < 500; t++) helper.runAfterDelay(t, () -> {
            ana.setShiftKeyDown(true);
            if (it.holds(ana.getId())) at[0]++;
        });
        helper.runAfterDelay(500, () -> {
            helper.assertTrue(at[0] == 0 && it.status().at() != null, "who keeps low should not be found: " + it.status());
            helper.assertTrue(ship.haunting().smashed() == 0 && ship.machinery().powered(), "the lamps should still burn");
            ana.setShiftKeyDown(false);
            it.place(new Vec3(0, 1, 2));
        });
        for (int t = 501; t < 900; t++) {
            int now = t;
            helper.runAfterDelay(t, () -> {
                if (at[1] == 0) run(ship, ana, new Vec3(0, 1, 11 + Math.abs(now % 20 - 10) * 0.15));
                if (at[1] == 0 && it.holds(ana.getId())) at[1] = now - 500;
            });
        }
        Vec3[] from = new Vec3[1];
        helper.runAfterDelay(900, () -> {
            helper.assertTrue(at[1] > 0 && (ship.haunting().smashed() & 4) != 0, "it should break the lamps and get her: " + at[1] + ", " + ship.haunting().smashed() + ", " + it.status());
            AutoTest.LOG.info("[COISA] heard her and got her after {} ticks", at[1]);
            ana.setHealth(20);
            it.place(new Vec3(0, 1, 9.6));
        });
        // She is caught anew, and he runs after them
        for (int t = 901; t < 1500; t++) {
            int now = t;
            helper.runAfterDelay(t, () -> {
                ana.setHealth(20);
                if (at[0] != 0) return;
                if (!it.holds(ana.getId()) && from[0] == null) {
                    run(ship, ana, new Vec3(0, 1, 11 + Math.abs(now % 20 - 10) * 0.15));
                    return;
                }
                Vec3 held = it.status().held();
                if (it.holds(ana.getId())) {
                    if (from[0] == null) from[0] = held;
                    if (held.distanceTo(from[0]) < 2.5 && at[1] < 5000) return;
                    at[1] = 5000;
                    rui.setShiftKeyDown(true);
                    seat(ship, rui, new Vec3(held.x, 1, held.z));
                    it.pull(level, ship, rui);
                } else if (at[1] == 5000) at[0] = now;
            });
        }
        helper.runAfterDelay(1500, () -> {
            helper.assertTrue(at[1] == 5000, "it should drag her away: " + it.status() + " from " + from[0]);
            helper.assertTrue(at[0] > 0, "a friend should get her free: " + it.grip() + ", " + it.status());
            AutoTest.LOG.info("[COISA] dragged from {}, free at {}", from[0], at[0]);
            ship.haunting().cellar().place(new Vec3(0, 1, 6));
            ship.discard();
            helper.succeed();
        });
    }

    /** When nobody goes down it comes up the stairs, but only to the deck when the ship is dark. */
    private static void coisaRises(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ShipEntity ship = tank(helper, level, 18, 9);
        ServerPlayer ana = sailor(helper);
        alone(level, ship, ana);
        var it = ship.haunting().cellar();
        ship.carranca().night = true;
        double[] top = new double[1];
        helper.runAfterDelay(5, () -> {
            seat(ship, ana, new Vec3(0, 11, -15));
            it.place(new Vec3(0, 1, 6.6));
            it.bore();
        });
        for (int t = 6; t < 1400; t++) helper.runAfterDelay(t, () -> {
            if (it.status().at() != null) top[0] = Math.max(top[0], it.status().at().y - 2.2 * it.status().up());
        });
        helper.runAfterDelay(650, () -> {
            helper.assertTrue(Math.abs(top[0] - 3.5) < 0.1, "it should be on the second floor: " + top[0] + ", " + it.status());
            ship.machinery().breakDown(level, ship, Machinery.ELECTRICITY);
        });
        helper.runAfterDelay(1400, () -> {
            helper.assertTrue(Math.abs(top[0] - 6) < 0.1, "in the dark it should come up on deck: " + top[0] + ", " + it.status());
            ship.discard();
            helper.succeed();
        });
    }

    /** The clock of the sea stands at midnight, whatever it said, and that of the world next to it goes on. The test server has no sea: only what it is made of. */
    private static void eternalNight(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        net.minecraft.world.level.dimension.LevelStem sea;
        try (var in = new java.io.InputStreamReader(java.util.Objects.requireNonNull(NetTests.class.getResourceAsStream("/data/ships/dimension/sea.json")), java.nio.charset.StandardCharsets.UTF_8)) {
            sea = net.minecraft.world.level.dimension.LevelStem.CODEC.parse(level.registryAccess().createSerializationContext(com.mojang.serialization.JsonOps.INSTANCE), com.google.gson.JsonParser.parseReader(in)).getOrThrow();
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);
        }
        helper.assertTrue(sea.generator() instanceof dev.brunodev.ships.world.SeaGenerator, "it should be a sea");
        var clock = sea.type().value().defaultClock().orElseThrow();
        helper.assertTrue(clock.is(ShipsMod.id("sea")), "it should have a clock of its own: " + clock);
        helper.assertTrue(sea.type().value().timelines().stream().filter(l -> l.value().clock().is(ShipsMod.id("sea"))).count() == 2, "sun and moon should go by it");
        level.clockManager().setTotalTicks(clock, 6000);
        dev.brunodev.ships.world.EternalNight.hold(level, clock);
        long here = level.getOverworldClockTime();
        helper.runAfterDelay(20, () -> {
            helper.assertTrue(level.clockManager().getInstance(clock).totalTicks() % 24000 == 18000, "it should still be midnight: " + level.clockManager().getInstance(clock).totalTicks());
            helper.assertTrue(level.getOverworldClockTime() % 24000 != 18000 || here % 24000 == 18000, "the other world should keep its days: " + here + " to " + level.getOverworldClockTime());
            helper.succeed();
        });
    }

    /** Its shadow passes below without a word; it rams a ship that makes noise, worse every time, and throws people off the deck; a dark and quiet one it leaves alone. */
    private static void grande(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ShipEntity ship = tank(helper, level, 18, 9);
        ServerPlayer ana = sailor(helper), rui = sailor(helper);
        alone(level, ship, ana, rui);
        var it = ship.haunting().huge();
        ship.carranca().night = true;
        double[] far = new double[1], close = {999};
        helper.runAfterDelay(5, () -> {
            seat(ship, ana, new Vec3(3, 6, 5));
            seat(ship, rui, new Vec3(-3, 6, 8));
            ship.haunting().summon(level, ship, dev.brunodev.ships.Haunting.HUGE);
            far[0] = it.blip(ship).distanceTo(ship.position());
        });
        helper.runAfterDelay(100, () -> {
            helper.assertTrue(it.status().state() == dev.brunodev.ships.Grande.NEARS && it.status().shade() == 0 && it.blip(ship).distanceTo(ship.position()) < far[0] - 20, "it should come closer on the sonar");
            it.pass(new Vec3(-60, 0, -90));
        });
        for (int t = 101; t < 480; t++) helper.runAfterDelay(t, () -> {
            if (it.status().state() != dev.brunodev.ships.Grande.PASSES) return;
            close[0] = Math.min(close[0], it.status().at().horizontalDistance());
            helper.assertTrue(it.status().at().y < -3 && it.status().anger() == 0 && !ship.isDown(ana.getId()), "only a shadow so far: " + it.status());
        });
        // Then twice: it swims away as a shadow, comes back out of the water, hits, and is a shadow again
        int[] hits = new int[1], since = {480};
        boolean[] fell = new boolean[2], seen = new boolean[1];
        double[] away = new double[1];
        Runnable ready = () -> {
            seat(ship, ana, new Vec3(3, 6, 5));
            seat(ship, rui, new Vec3(-3, 6, 8));
            rui.setShiftKeyDown(true);
            fell[0] = fell[1] = seen[0] = false;
            away[0] = 0;
            it.enrage();
        };
        helper.runAfterDelay(480, () -> {
            helper.assertTrue(close[0] < 5 && it.status().state() == dev.brunodev.ships.Grande.LISTENS, "it should have passed right below the ship: " + close[0] + ", " + it.status());
            ready.run();
        });
        int quiet = 1500;
        int[] state = {dev.brunodev.ships.Grande.LISTENS};
        for (int t = 481; t < quiet; t++) {
            int now = t;
            helper.runAfterDelay(t, () -> {
                if (hits[0] == 2) return;
                var s = it.status();
                boolean attacks = s.state() == dev.brunodev.ships.Grande.CHARGES || s.state() == dev.brunodev.ships.Grande.SINKS;
                helper.assertTrue(attacks || !s.isSeen() && s.at().y < -5, "nothing but a shadow before it charges: " + s);
                if (s.state() == dev.brunodev.ships.Grande.CHARGES) {
                    // Up again since the last time, and only the hit itself throws her down
                    if (state[0] != s.state()) {
                        seat(ship, ana, new Vec3(3, 6, 5));
                        fell[0] = fell[1] = false;
                    }
                    helper.assertTrue(!ship.isDown(ana.getId()), "it falls on nobody from afar: " + s);
                }
                if (attacks) seen[0] |= s.isSeen() && s.at().y > 3;
                away[0] = Math.max(away[0], s.at().horizontalDistance());
                fell[0] |= ship.isDown(ana.getId());
                fell[1] |= ship.isDown(rui.getId());
                if (state[0] == dev.brunodev.ships.Grande.SINKS && s.state() == dev.brunodev.ships.Grande.LISTENS) {
                    hits[0]++;
                    AutoTest.LOG.info("[GRANDE] hit {} after {} ticks, from {} blocks", hits[0], now - since[0], away[0]);
                    since[0] = now;
                    helper.assertTrue(seen[0] && away[0] > 90, "it should charge from afar, out of the water: " + seen[0] + ", " + away[0]);
                    helper.assertTrue(fell[0] && !fell[1], "it should throw down who stands, not who holds on: " + fell[0] + " " + fell[1]);
                    helper.assertTrue(Integer.bitCount(ship.leaks().status().open()) == hits[0] && ship.machinery().powered() == (hits[0] == 1), "a leak at first, then the power, too");
                    if (hits[0] == 1) ready.run();
                    else {
                        ship.repairAll();
                        BlockPos lights = ShipShape.get().part(dev.brunodev.ships.Haunting.SWITCH);
                        seat(ship, rui, new Vec3(-2, 11, -14.4));
                        ship.use(rui, lights, true);
                        helper.assertTrue(ship.haunting().isDark(), "the switch should put the lights out");
                        it.arrive(level, ship);
                    }
                }
                state[0] = s.state();
            });
        }
        // Its rounds: a shadow, and nothing else
        for (int t = 1100; t < quiet + 600; t++) helper.runAfterDelay(t, () -> {
            var s = it.status();
            if (hits[0] == 2 && s.at() != null) helper.assertTrue(!s.isSeen() && s.at().y < -3, "only a shadow: " + s);
        });
        helper.runAfterDelay(quiet, () -> helper.assertTrue(hits[0] == 2 && it.status().anger() == 0, "two attacks, then it should hear nothing: " + hits[0] + ", " + it.status()));
        helper.runAfterDelay(quiet + 600, () -> {
            helper.assertTrue(it.status().state() == dev.brunodev.ships.Grande.GONE, "it should have lost interest: " + it.status());
            ship.discard();
            helper.succeed();
        });
    }

    /** Its fin goes around whoever is in the water, then it bites; a blow on the nose, or fish, keeps it away, and in the end it has had enough. */
    private static void shark(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        // Wide enough for wherever it starts from
        ShipEntity ship = tank(helper, level, 45, 9);
        ServerPlayer ana = sailor(helper), bia = sailor(helper);
        alone(level, ship, ana, bia);
        ship.haunting().calm = true;
        var it = ship.shark();
        Vec3 spot = new Vec3(-17, 2.3, 8);
        helper.runAfterDelay(5, () -> {
            seat(ship, ana, new Vec3(0, 11, -15));
            seat(ship, bia, new Vec3(-4.5, 6, 1));
            it.summon();
        });
        int[] bites = new int[1], blows = new int[1], fish = new int[1], last = new int[2];
        float[] health = {20};
        helper.runAfterDelay(20, () -> {
            helper.assertTrue(!it.status().isHere(), "nobody is in the water: " + it.status());
            ship.unseat(bia);
        });
        for (int t = 20; t < 3400; t++) {
            int now = t;
            helper.runAfterDelay(t, () -> {
                if (last[1] < 0) return;
                bia.setPos(ship.pose().toWorld(spot));
                bia.baseTick();
                var s = it.status();
                if (last[0] == 0 && s.isHere()) last[0] = now;
                if (bia.getHealth() < health[0]) {
                    bites[0]++;
                    AutoTest.LOG.info("[SHARK] bite {} at {}, {} left", bites[0], now, bia.getHealth());
                    helper.assertTrue(bia.getLastDamageSource() != null && bia.getLastDamageSource().is(dev.brunodev.ships.Shark.BITTEN) && now - last[0] > 150, "first it goes around her: " + (now - last[0]) + ", " + bia.getLastDamageSource());
                    bia.setHealth(20);
                }
                health[0] = bia.getHealth();
                if (!s.isHere()) {
                    if (blows[0] < 3) return;
                    AutoTest.LOG.info("[SHARK] gone at {}", now);
                    helper.assertTrue(bites[0] == 1 && fish[0] == 1, "one bite, one fish: " + bites[0] + ", " + fish[0]);
                    last[1] = -1;
                    ship.discard();
                    helper.succeed();
                    return;
                }
                if (s.state() == dev.brunodev.ships.Shark.EATS && fish[0] == 0) fish[0] = -1;
                if (fish[0] == -1 && s.state() != dev.brunodev.ships.Shark.EATS) fish[0] = 1;
                // After the first bite somebody throws a fish, and then she hits back
                if (bites[0] == 1 && fish[0] == 0 && s.state() == dev.brunodev.ships.Shark.CIRCLES && s.act() == 60) {
                    Vec3 w = ship.pose().toWorld(new Vec3(-10, 3, 0));
                    var cod = new net.minecraft.world.entity.item.ItemEntity(level, w.x, w.y, w.z, new ItemStack(Items.COD));
                    cod.setPickUpDelay(1000);
                    level.addFreshEntity(cod);
                }
                if (fish[0] == 1 && s.state() == dev.brunodev.ships.Shark.STRIKES && s.at().distanceTo(bia.position()) < 4) {
                    bia.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, s.at());
                    new dev.brunodev.ships.net.ShipUse(ship.getId(), dev.brunodev.ships.Shark.HIT, true).handle(bia);
                    helper.assertTrue(it.status().state() == dev.brunodev.ships.Shark.FLEES, "a blow on the nose should drive it away: " + it.status());
                    blows[0]++;
                }
            });
        }
        helper.runAfterDelay(3400, () -> helper.assertTrue(last[1] < 0, "it should have given up: " + it.status() + ", " + bites[0] + " bites, " + blows[0] + " blows, fish " + fish[0] + ", ship at " + ship.position() + " yaw " + ship.getYRot() + ", she " + bia.getId() + " at " + bia.position() + (bia.isInWater() ? " swims" : " dry") + ", lost " + ship.lifebuoy().status().lost()));
    }

    /** The sea wears a swimmer down, faster the faster they swim, a buoy gives strength back, and the screws hurt while the engine runs. */
    private static void swimming(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ShipEntity ship = tank(helper, level, 18, 9);
        ServerPlayer ana = sailor(helper), bia = sailor(helper), rui = sailor(helper);
        alone(level, ship, ana, bia, rui);
        ship.haunting().calm = true;
        var buoy = ship.lifebuoy();
        helper.runAfterDelay(5, () -> {
            seat(ship, ana, new Vec3(-4.5, 6, -1.2));
            seat(ship, bia, new Vec3(-4.5, 6, 1));
            seat(ship, rui, new Vec3(-4.5, 6, 3));
        });
        helper.runAfterDelay(10, () -> {
            ship.unseat(bia);
            ship.unseat(rui);
            rui.setSprinting(true);
        });
        for (int t = 10; t < 210; t++) helper.runAfterDelay(t, () -> {
            bia.setPos(ship.pose().toWorld(new Vec3(-13, 2.3, 8)));
            rui.setPos(ship.pose().toWorld(new Vec3(13, 2.3, 8)));
            bia.baseTick();
            rui.baseTick();
        });
        helper.runAfterDelay(210, () -> {
            var b = buoy.status().swimmer(bia.getId());
            var r = buoy.status().swimmer(rui.getId());
            AutoTest.LOG.info("[SWIM] after 200 ticks {} and {}", b, r);
            helper.assertTrue(b != null && r != null && b.strength() < 95 && b.strength() > 75 && r.strength() < b.strength() - 10 && b.cold() > 10, "it should wear them down: " + b + ", " + r);
            helper.assertTrue(bia.getHealth() == 20 && rui.getHealth() == 20, "and nothing else yet");
            buoy.tire(bia.getId(), 1);
        });
        for (int t = 211; t < 250; t++) helper.runAfterDelay(t, () -> {
            bia.setPos(ship.pose().toWorld(new Vec3(-13, 2.3, 8)));
            bia.baseTick();
        });
        helper.runAfterDelay(250, () -> {
            helper.assertTrue(buoy.status().swimmer(bia.getId()).strength() == 0, "no strength left: " + buoy.status());
            look(ship, ana, new Vec3(-13, 6, -1.2));
            ship.use(ana, ShipShape.get().part("buoy0"), true);
            ship.use(ana, dev.brunodev.ships.Lifebuoy.THROW, true);
        });
        // Even from below the surface she gets hold of it
        helper.runAfterDelay(300, () -> {
            bia.setPos(buoy.status().rings().getFirst().at().add(-0.8, -3.2, 0));
            bia.baseTick();
        });
        helper.runAfterDelay(400, () -> {
            helper.assertTrue(buoy.has(bia.getId()) && buoy.status().swimmer(bia.getId()).strength() > 15, "the buoy should give her strength: " + buoy.status());
            helper.assertTrue(dev.brunodev.ships.Lifebuoy.suction(ship, ship.pose().toWorld(new Vec3(1.6, 0.3, -29))) == null, "the engine is off");
            rui.setSprinting(false);
            rui.setPos(ship.pose().toWorld(new Vec3(1.6, 0.3, -27)));
            rui.baseTick();
        });
        helper.runAfterDelay(405, () -> {
            helper.assertTrue(rui.getHealth() == 20, "screws that stand still do no harm: " + rui.getLastDamageSource());
            ship.steer(1, 0);
        });
        boolean[] cut = new boolean[1];
        for (int t = 406; t < 480; t++) helper.runAfterDelay(t, () -> {
            if (cut[0]) return;
            rui.setPos(ship.pose().toWorld(new Vec3(1.6, 0.3, -27)));
            rui.baseTick();
            if (rui.getHealth() == 20) return;
            cut[0] = rui.getLastDamageSource() != null && rui.getLastDamageSource().is(dev.brunodev.ships.Lifebuoy.CUT);
            Vec3 at = ship.pose().toWorld(new Vec3(1.6, 0.3, -31)), pull = dev.brunodev.ships.Lifebuoy.suction(ship, at);
            helper.assertTrue(pull != null && ship.pose().unrotate(pull).z > 0.02, "they should pull: " + pull);
        });
        helper.runAfterDelay(480, () -> {
            helper.assertTrue(cut[0], "the screws should hurt: " + rui.getLastDamageSource() + ", " + rui.getHealth());
            ship.discard();
            helper.succeed();
        });
    }

    /** Whoever is in the water it goes after, and swallows; whoever gets out in time it does not. */
    private static void swallow(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ShipEntity ship = tank(helper, level, 18, 9);
        ServerPlayer ana = sailor(helper), bia = sailor(helper);
        alone(level, ship, ana, bia);
        var it = ship.haunting().huge();
        ship.carranca().night = true;
        Runnable overboard = () -> {
            ship.unseat(bia);
            bia.setPos(ship.pose().toWorld(new Vec3(-13, 2.3, 8)));
            bia.baseTick();
        };
        helper.runAfterDelay(5, () -> {
            seat(ship, ana, new Vec3(0, 11, -15));
            seat(ship, bia, new Vec3(-4.5, 6, 1));
            ship.haunting().summon(level, ship, dev.brunodev.ships.Haunting.HUGE);
            it.arrive(level, ship);
        });
        helper.runAfterDelay(10, overboard);
        helper.runAfterDelay(120, () -> {
            helper.assertTrue(it.status().state() == dev.brunodev.ships.Grande.HUNTS && it.status().prey() == bia.getId() && bia.isAlive(), "it should be after her: " + it.status());
            seat(ship, bia, new Vec3(-3, 6, 1));
        });
        helper.runAfterDelay(140, () -> {
            helper.assertTrue(it.status().state() == dev.brunodev.ships.Grande.LISTENS && it.status().prey() == -1, "she is out of the water: " + it.status());
            overboard.run();
        });
        int[] dead = new int[1];
        for (int t = 141; t < 680; t++) {
            int at = t;
            helper.runAfterDelay(t, () -> {
                if (dead[0] == 0 && !bia.isAlive()) {
                    dead[0] = at - 140;
                    helper.assertTrue(bia.getLastDamageSource() != null && bia.getLastDamageSource().is(dev.brunodev.ships.Grande.SWALLOWED), "by what: " + bia.getLastDamageSource());
                    AutoTest.LOG.info("[GRANDE] {}", bia.getLastDamageSource().getLocalizedDeathMessage(bia).getString());
                }
                if (dead[0] == 0) bia.baseTick();
            });
        }
        helper.runAfterDelay(680, () -> {
            helper.assertTrue(dead[0] > 200 && dead[0] < 480, "it should swallow her, but not at once: " + dead[0] + ", " + it.status());
            helper.assertTrue(ana.isAlive() && it.status().prey() == -1, "and nobody else: " + it.status());
            AutoTest.LOG.info("[GRANDE] swallowed after {} ticks", dead[0]);
            ship.discard();
            helper.succeed();
        });
    }

    /** One of them each night, not by day, never with a figurehead aboard, and all are gone at dawn. */
    private static void nightTurn(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ShipEntity ship = tank(helper, level, 18, 9);
        ServerPlayer ana = sailor(helper);
        alone(level, ship, ana);
        var night = ship.haunting();
        ship.carranca().night = false;
        helper.runAfterDelay(5, () -> {
            seat(ship, ana, new Vec3(0, 11, -15));
            night.calm = false;
            night.hurry();
        });
        helper.runAfterDelay(20, () -> {
            helper.assertTrue(!night.isActive(), "nothing comes by day");
            ship.carranca().night = true;
            ship.carranca().place(new Vec3(-4.6, 6, 2));
        });
        helper.runAfterDelay(30, () -> {
            night.hurry();
        });
        helper.runAfterDelay(40, () -> {
            helper.assertTrue(!night.isActive(), "one horror at a time");
            ship.carranca().place(null);
            night.hurry();
        });
        helper.runAfterDelay(50, () -> {
            helper.assertTrue(night.isActive(), "something should have come");
            // The longer and the fuller, the worse
            int before = night.limit(ship);
            float calmer = night.danger(ship);
            night.stay(12000);
            ship.stow(40);
            helper.assertTrue(night.danger(ship) > calmer + 0.4f && night.limit(ship) < before, "it should get worse: " + calmer + " to " + night.danger(ship) + ", " + before + " to " + night.limit(ship));
        });
        helper.runAfterDelay(60, () -> ship.carranca().night = false);
        helper.runAfterDelay(380, () -> {
            helper.assertTrue(!night.isActive(), "gone with the night: " + night.status());
            helper.assertTrue(night.danger(ship) < 0.35f, "only the fish should still count: " + night.danger(ship));
            ship.discard();
            helper.succeed();
        });
    }

    /** Rocks come up out of sight and never close by; they stop the ship and cut it open, it gets away astern, the lookout warns the helm, and all of it goes away. */
    /** The door that is none: comes unseen to those who lose their mind, does nothing to the others, swallows whoever opens it, and a friend can pull them out. */
    private static void imitador(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ShipEntity ship = tank(helper, level, 18, 9);
        ServerPlayer ana = sailor(helper), bia = sailor(helper);
        ship.carranca().night = true;
        var door = ship.haunting().imitador();
        var mind = ship.haunting().sanity();
        BlockPos it = dev.brunodev.ships.Imitador.IT;
        Vec3 hall = new Vec3(0, 6, -18.4);
        int[] step = {0, 0};   // when: caught, free
        boolean[] seen = new boolean[1];
        for (var s : dev.brunodev.ships.Imitador.SPOTS) {
            helper.assertTrue(!ShipShape.get().overlaps(new net.minecraft.world.phys.AABB(s.out(0.4), s.out(0.4)).inflate(0.25, 0, 0.25).setMinY(s.at().y + 0.1).setMaxY(s.at().y + 1.7)), "one can stand before it: " + s);
            helper.assertTrue(ShipShape.get().clear(s.out(0.4).add(0, 1, 0), s.out(-0.2).add(0, 1, 0)) < 1, "there is a wall behind it: " + s);
        }
        helper.runAfterDelay(5, () -> {
            seat(ship, ana, new Vec3(0, 6, -16.6));
            seat(ship, bia, hall.add(0, 0, 1.6));
            mind.set(ana, 100);
            mind.set(bia, 100);
            ship.haunting().calm = false;
        });
        helper.runAfterDelay(350, () -> {
            helper.assertTrue(!door.isHere(), "nobody lost their mind");
            mind.set(ana, 30);
        });
        helper.onEachTick(() -> {
            long t = helper.getTick();
            if (t > 350 && t < 760 && step[0] == 0) {
                mind.set(ana, 30);
                look(ship, ana, new Vec3(0, 7.5, -11));
                if (door.isHere() && !seen[0]) {
                    seen[0] = true;
                    step[1] = (int) t;
                    helper.assertTrue(door.status().place().at().z < -18, "not before her eyes: " + door.status());
                }
            }
        });
        helper.runAfterDelay(770, () -> {
            helper.assertTrue(seen[0], "it should have come to her by now: " + ship.riders().get(ana.getId()).local);
            ship.haunting().calm = true;
            mind.set(ana, 100);
        });
        helper.runAfterDelay(774, () -> {
            helper.assertTrue(!door.isHere(), "gone with her madness");
            seat(ship, ana, hall);
            mind.set(ana, 30);
            helper.assertTrue(door.come(level, ship, ana, false) && door.status().spot() == 0, "the nearest one: " + door.status());
            ana.setHealth(20);
            ana.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(ShipsMod.OIL_CAN.get()));
        });
        helper.onEachTick(() -> {
            long t = helper.getTick();
            if (t > 775 && t < 800 && t % 4 == 0) {
                ship.use(bia, it, t == 776);
                helper.assertTrue(door.status().undone() == 0 && door.status().victim() == -1, "she is sane: there is nothing there for her");
            }
            if (t >= 800 && t < 830 && t % 4 == 0 && step[0] == 0) {
                ship.use(ana, it, t == 800);
                if (door.status().victim() == ana.getId()) step[0] = (int) t;
            }
            // Bia lets her sink for a while, then she pulls
            if (t > 870 && t < 960 && t % 4 == 0) door.pull(level, ship, bia);
        });
        helper.runAfterDelay(866, () -> {
            helper.assertTrue(step[0] >= 808 && step[0] <= 812, "like any other door it opens: " + step[0]);
            Vec3 l = ship.riders().get(ana.getId()).local;
            helper.assertTrue(ship.isCaught(ana.getId()) && l.x < -0.1 && door.status().sunk() > 0.35, "half in: " + l + " " + door.status());
        });
        helper.runAfterDelay(970, () -> {
            helper.assertTrue(!door.isHere() && !ship.isCaught(ana.getId()) && ana.isAlive() && Math.abs(ship.riders().get(ana.getId()).local.x) < 0.3, "pulled out: " + door.status() + " " + ship.riders().get(ana.getId()).local);
            // Nobody pulls this time
            mind.set(ana, 30);
            seat(ship, ana, hall);
            helper.assertTrue(door.come(level, ship, ana, false), "again");
        });
        helper.onEachTick(() -> {
            if (helper.getTick() > 971 && helper.getTick() < 990 && helper.getTick() % 4 == 0) ship.use(ana, it, false);
        });
        helper.runAfterDelay(1230, () -> {
            helper.assertTrue(!ana.isAlive() && !door.isHere(), "swallowed: " + ana.getHealth() + " " + door.status());
            var left = level.getEntitiesOfClass(ItemEntity.class, new net.minecraft.world.phys.AABB(ship.pose().toWorld(hall), ship.pose().toWorld(hall)).inflate(8), i -> i.getItem().is(ShipsMod.OIL_CAN.get()));
            Vec3 at = left.isEmpty() ? null : ship.pose().toLocal(left.getFirst().position());
            AutoTest.LOG.info("[IMITADOR] came after {}, caught at {}, left {}", step[1] - 350, step[0], at);
            helper.assertTrue(at != null && Math.abs(at.x) < 0.65, "what she carried lies in the passage: " + at);
            helper.assertTrue(bia.isAlive() && bia.getHealth() == 20, "the other one is fine");
            limp(helper);
            ship.discard();
            helper.succeed();
        });
    }

    /** From the stove through the galley, but not through its shut door; the smoke chokes who stands and spares who crouches; the extinguisher is fast and runs dry, the mop does the rest. */
    private static void fogo(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ShipEntity ship = tank(helper, level, 18, 9);
        ServerPlayer ana = sailor(helper), bia = sailor(helper);
        var it = ship.fogo();
        BlockPos spray = dev.brunodev.ships.Fogo.IT, hook = ShipShape.get().part("extinguisher1");
        int[] phase = {0}, since = {0}, puffs = {0}, strokes = {0}, before = {0};
        Consumer<String> next = what -> {
            AutoTest.LOG.info("[FOGO] {} after {}: {} flames, smoke {}, ana {} bia {}", what, since[0], it.flames().size(), it.status().smoke(), ana.getHealth(), bia.getHealth());
            phase[0]++;
            since[0] = 0;
        };
        helper.runAfterDelay(5, () -> {
            for (ServerPlayer p : java.util.List.of(ana, bia)) seat(ship, p, new Vec3(0, 6, p == ana ? -18 : -17));
            ana.setShiftKeyDown(true);
            ship.doors().set(level, ship, 7, false);
            helper.assertTrue(it.start(level, ship, new Vec3(-2.9, 6, -14.9)) && it.flames().size() == 1, "the stove burns");
            phase[0] = 1;
        });
        helper.onEachTick(() -> {
            if (phase[0] == 0) return;
            since[0]++;
            switch (phase[0]) {
                case 1 -> {
                    helper.assertTrue(it.flames().stream().allMatch(f -> f.at().x < -0.7 && f.at().z > -18), "not through a shut door: " + it.flames());
                    if (it.flames().size() < 8) return;
                    helper.assertTrue(since[0] > 200, "not at once: " + since[0]);
                    next.accept("eight");
                }
                case 2 -> {
                    helper.assertTrue(it.flames().stream().allMatch(f -> f.at().x < -0.7 && f.at().z > -18), "not through a shut door: " + it.flames());
                    if (it.status().smoke().get(6) < 60 || since[0] < 200) return;
                    helper.assertTrue(bia.getHealth() < 20 && ana.getHealth() == 20 && it.status().place().equals("NA COZINHA"), "smoke: " + ana.getHealth() + " " + bia.getHealth() + " " + it.status().place());
                    ship.doors().set(level, ship, 7, true);
                    seat(ship, bia, new Vec3(0, 6, 10));
                    next.accept("choked");
                }
                case 3 -> {
                    if (it.flames().stream().noneMatch(f -> f.at().x > -0.7) && since[0] < 2500) return;
                    helper.assertTrue(it.flames().size() >= 20 || it.flames().stream().anyMatch(f -> f.at().x > -0.7), "through the open one: " + it.flames());
                    before[0] = it.flames().size();
                    seat(ship, ana, new Vec3(0, 3.5, -22.6));
                    send(ship, ana, hook, true);
                    helper.assertTrue(ana.getMainHandItem().is(ShipsMod.EXTINGUISHER) && it.status().hooks().equals(java.util.List.of(40, -1)), "off the hook: " + it.status().hooks());
                    ana.getMainHandItem().setDamageValue(28);   // somebody used it before
                    next.accept("out of the door");
                }
                case 4, 5 -> {
                    if (!it.burns()) {
                        AutoTest.LOG.info("[FOGO] {} flames took {} puffs and {} strokes", before[0], puffs[0], strokes[0]);
                        helper.assertTrue(puffs[0] == 12 && strokes[0] > 0, "the extinguisher does not last for all of it: " + puffs[0]);
                        next.accept("out");
                        phase[0] = 6;
                        return;
                    }
                    if (since[0] % 4 != 0) return;
                    // From beside one of them, in the open
                    var flame = it.flames().getFirst();
                    Vec3 from = null;
                    for (int k = 0; k < 16 && from == null; k++) {
                        Vec3 p = flame.at().add(1.3 * Math.cos(k * Math.PI / 8), 0, 1.3 * Math.sin(k * Math.PI / 8));
                        if (free(ShipShape.get(), p) && ShipShape.get().clear(p.add(0, 1.2, 0), flame.at().add(0, 0.3, 0)) >= 1) from = p;
                    }
                    helper.assertTrue(from != null, "nowhere to stand at " + flame);
                    seat(ship, ana, from);
                    ana.setHealth(20);
                    look(ship, ana, flame.at().add(0, 0.3, 0));
                    if (phase[0] == 4) {
                        send(ship, ana, spray, puffs[0] == 0);
                        send(ship, ana, spray, false);   // twice at once is still one
                        if (++puffs[0] < 12) return;
                        helper.assertTrue(dev.brunodev.ships.Fogo.left(ana.getMainHandItem()) == 0 && ana.getMainHandItem().getCount() == 1, "dry, but whole: " + ana.getMainHandItem());
                        int n = it.flames().size();
                        next.accept("ran dry");
                        helper.assertTrue(n < before[0], "it helps: " + n + " of " + before[0]);
                        ana.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(ShipsMod.MOP.get()));
                    } else {
                        send(ship, ana, spray, false);
                        strokes[0]++;
                    }
                }
                default -> {
                    if (it.status().smoke().stream().anyMatch(s -> s > 0)) return;
                    next.accept("smoke gone");
                    ship.discard();
                    helper.succeed();
                }
            }
        });
    }

    /** The way a click really goes: aimed at the hook, sent as a packet, in creative too and with something in hand; then the jet from all over the galley, in a rough sea. */
    private static void extintor(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ShipEntity ship = tank(helper, level, 18, 9);
        ServerPlayer ana = sailor(helper);
        ana.setGameMode(GameType.CREATIVE);
        names(helper);
        var it = ship.fogo();
        ship.setSea(0.6f);
        Vec3[] feet = {new Vec3(-1.8, 11, -16), new Vec3(0, 3.5, -22.2)};
        for (int h = 0; h < 2; h++) {
            int hook = h;
            helper.runAfterDelay(20 + h * 20, () -> {
                ana.getInventory().clearContent();
                ana.getInventory().setSelectedSlot(0);
                ana.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(ShipsMod.FLASHLIGHT.get()));
                seat(ship, ana, feet[hook]);
                var at = dev.brunodev.ships.ShipModel.EXTINGUISHERS.get(hook);
                Vec3 mid = new Vec3(at.x(), at.y() + 0.3, at.z());
                look(ship, ana, mid);
                reach(helper, feet[hook], mid, "extinguisher" + hook);
                new dev.brunodev.ships.net.ShipUse(ship.getId(), ShipShape.get().part("extinguisher" + hook), true).handle(ana);
                AutoTest.LOG.info("[EXT] hook {}: hand {}, hooks {}", hook, ana.getMainHandItem(), it.status().hooks());
            });
            helper.runAfterDelay(30 + h * 20, () -> {
                helper.assertTrue(ana.getMainHandItem().is(ShipsMod.EXTINGUISHER), "in the hand, ready: " + ana.getMainHandItem());
                helper.assertTrue(ana.getInventory().countItem(ShipsMod.FLASHLIGHT.get()) == 1, "and the flashlight is not lost");
                // The first thing anybody does is to press again where they stand
                new dev.brunodev.ships.net.ShipUse(ship.getId(), ShipShape.get().part("extinguisher" + hook), true).handle(ana);
                AutoTest.LOG.info("[EXT] pressed again: hand {}, hooks {}", ana.getMainHandItem(), it.status().hooks());
                helper.assertTrue(ana.getMainHandItem().is(ShipsMod.EXTINGUISHER), "and it stays there");
            });
        }
        double[][] from = {{-1.2, -12.2}, {-1.6, -13}, {-2.4, -12}, {-2.75, -13.6}, {-1.3, -14.6}};
        int[] puffs = {0}, spot = {0};
        helper.onEachTick(() -> {
            if (helper.getTick() < 80) return;
                if (spot[0] == from.length) {
                    ship.discard();
                    helper.succeed();
                    spot[0]++;
                }
                if (spot[0] > from.length || helper.getTick() % 4 != 0) return;
                Vec3 p = new Vec3(from[spot[0]][0], 6, from[spot[0]][1]);
                if (puffs[0] == 0) {
                    ana.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(ShipsMod.EXTINGUISHER.get()));
                    it.start(level, ship, new Vec3(-2.9, 6, -14.9));
                    seat(ship, ana, p);
                }
                look(ship, ana, new Vec3(-2.75, 6.2, -14.75));
                new dev.brunodev.ships.net.ShipUse(ship.getId(), dev.brunodev.ships.Fogo.IT, puffs[0] == 0).handle(ana);
                puffs[0]++;
                if (!it.burns()) {
                    AutoTest.LOG.info("[EXT] from {}: out after {} puffs, left {}", p, puffs[0], ana.getMainHandItem().getDamageValue());
                    spot[0]++;
                    puffs[0] = 0;
                } else helper.assertTrue(puffs[0] < 12, "still burns from " + p + ": " + it.flames() + " hand " + ana.getMainHandItem() + ana.getMainHandItem().getDamageValue());
        });
    }

    /** What burns breaks, and whoever stands in it burns, too; water below and a big wave on deck put it out, and a forgotten pan starts it. */
    private static void fogoBreaks(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ShipEntity ship = tank(helper, level, 18, 9);
        ServerPlayer ana = sailor(helper), bia = sailor(helper);
        var it = ship.fogo();
        helper.runAfterDelay(5, () -> {
            seat(ship, bia, new Vec3(0, 11, -15));
            bia.setShiftKeyDown(true);   // under the smoke
            helper.assertTrue(it.start(level, ship, Vec3.atCenterOf(ShipShape.get().part("engine0"))), "the engine burns");
            var flame = it.flames().getFirst();
            AutoTest.LOG.info("[FOGO] engine {} burns at {}", ShipShape.get().part("engine0"), flame);
            seat(ship, ana, flame.at());
            ship.machinery().setCondition(0, 1);
        });
        helper.runAfterDelay(60, () -> {
            helper.assertTrue(ana.getHealth() < 19 && ana.isOnFire(), "it hurts: " + ana.getHealth());
            // A friend with an extinguisher
            Vec3 at = ship.riders().get(ana.getId()).local;
            for (int k = 0; k < 16; k++) {
                Vec3 p = at.add(2 * Math.cos(k * Math.PI / 8), 0, 2 * Math.sin(k * Math.PI / 8));
                if (free(ShipShape.get(), p) && ShipShape.get().clear(p.add(0, 1.6, 0), at.add(0, 1, 0)) >= 1) seat(ship, bia, p);
            }
            bia.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(ShipsMod.EXTINGUISHER.get()));
            look(ship, bia, at.add(0, 1, 0));
            send(ship, bia, dev.brunodev.ships.Fogo.IT, true);
            helper.assertTrue(!ana.isOnFire(), "put out by a friend");
            seat(ship, ana, new Vec3(0, 6, 10));
            seat(ship, bia, new Vec3(0, 11, -15));   // or the fire gets there, too
        });
        helper.runAfterDelay(590, () -> helper.assertTrue(!ship.machinery().isBroken(0) && ship.machinery().condition(0) < 0.7f, "it wears: " + ship.machinery().condition(0)));
        helper.runAfterDelay(680, () -> {
            helper.assertTrue(ship.machinery().isBroken(0) && it.burns(), "half a minute is too much for an engine");
            ship.leaks().setLevel(0.4f);
        });
        helper.runAfterDelay(683, () -> {
            helper.assertTrue(!it.burns(), "under water: " + it.flames());
            ship.leaks().setLevel(0);
            it.renew();
            seat(ship, ana, new Vec3(0, 6, -20));
            ana.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(Items.COD));
            seat(ship, ana, new Vec3(-2.6, 6, -14.2));
            ship.galley().calm = true;
            send(ship, ana, ShipShape.get().part("stove"), true);
            ship.galley().setCook(249);
        });
        // Held on the flame, or the waves would have the pan
        for (int t = 684; t < 740; t += 4) helper.runAfterDelay(t, () -> ship.use(ana, ShipShape.get().part("stove"), false));
        helper.runAfterDelay(740, () -> {
            helper.assertTrue(it.burns() && ship.galley().status().fish() == 0 && it.status().place().equals("NA COZINHA"), "nobody took it off the stove: " + ship.galley().status() + it.flames());
            // Back onto the hook, as it is
            seat(ship, bia, new Vec3(0, 3.5, -22.6));
            BlockPos hook = ShipShape.get().part("extinguisher1");
            send(ship, bia, hook, true);
            helper.assertTrue(it.status().hooks().get(1) == 40 && bia.getMainHandItem().is(ShipsMod.EXTINGUISHER), "that one is taken");
            bia.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            send(ship, bia, hook, true);
            bia.getMainHandItem().setDamageValue(23);
            send(ship, bia, hook, true);
            helper.assertTrue(it.status().hooks().get(1) == 17 && bia.getMainHandItem().isEmpty(), "17 left: " + it.status().hooks());
            ship.repairAll();
            helper.assertTrue(!it.burns() && it.status().hooks().get(1) == 40, "all in order");
            helper.assertTrue(it.start(level, ship, new Vec3(3, 6, 5)) && it.start(level, ship, new Vec3(0, 6, -16)), "on deck and in the house");
            ship.bigWave();
            helper.assertTrue(it.flames().size() == 1 && it.flames().getFirst().at().z < -11, "the wave gets the one on deck: " + it.flames());
            ship.discard();
            helper.succeed();
        });
    }

    /** He walks slowly to the nearest, blows make him let go, and he follows his hose down to the valve; there he stays as long as there is electricity, and then he leaves. */
    private static void mergulhador(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ShipEntity ship = tank(helper, level, 18, 9);
        ServerPlayer ana = sailor(helper), bia = sailor(helper);
        ship.carranca().night = true;
        var it = ship.haunting().mergulhador();
        BlockPos hose = dev.brunodev.ships.Mergulhador.HOSE, valve = ShipShape.get().part(dev.brunodev.ships.Mergulhador.VALVE);
        Vec3 bow = new Vec3(0, 6, 13.5);
        // Through the house and down both stairs, as a player would go
        Vec3[] way = {new Vec3(0, 6, 5.2), new Vec3(2.6, 6, 4), new Vec3(2.6, 6, -8), new Vec3(0, 6, -9.5), new Vec3(0, 6, -16.8), new Vec3(3.45, 6, -16.95), new Vec3(3.45, 3.5, -20.4), new Vec3(3.3, 3.5, -21.9), new Vec3(0, 3.5, -21.9),
            new Vec3(0, 3.5, -17.2), new Vec3(-3.35, 3.5, -17.15), new Vec3(-3.35, 1, -20.6), new Vec3(-4.25, 1, -20.5), new Vec3(-4.25, 1, -17.9), new Vec3(-3.2, 1, -17.7), new Vec3(-3, 1, -11.3), new Vec3(1.2, 1, -10.9)};
        int[] phase = {0}, since = {0}, leg = {0};
        double[] fastest = {0}, longest = {0};
        Vec3[] last = {null}, walker = {null};
        Consumer<String> next = what -> {
            AutoTest.LOG.info("[MERGULHADOR] {} after {}: {} on floor {}", what, since[0], it.status(), it.floor());
            phase[0]++;
            since[0] = 0;
        };
        helper.runAfterDelay(5, () -> {
            seat(ship, ana, bow);
            seat(ship, bia, bow.add(0, 0, 3));
            it.place(new Vec3(3.8, 6, 5.2));
            it.air(0);
            phase[0] = 1;
        });
        helper.onEachTick(() -> {
            if (phase[0] == 0) return;
            since[0]++;
            var s = it.status();
            if (last[0] != null && s.isHere() && s.state() != dev.brunodev.ships.Mergulhador.SINKS) fastest[0] = Math.max(fastest[0], s.at().distanceTo(last[0]));
            last[0] = s.isHere() ? s.at() : null;
            longest[0] = Math.max(longest[0], s.length());
            switch (phase[0]) {
                case 1 -> {
                    if (s.victim() == -1) return;
                    helper.assertTrue(s.victim() == ana.getId() && since[0] > 60 && ship.isCaught(ana.getId()), "slowly, and to the nearest: " + since[0] + " " + s);
                    next.accept("has her");
                    seat(ship, bia, s.at().add(1.3, 0, 0));
                }
                case 2 -> {
                    if (since[0] % 8 == 0 && s.victim() != -1) {
                        look(ship, bia, s.at().add(0, 1.4, 0));
                        ship.use(bia, dev.brunodev.ships.Catch.HIT, true);
                    }
                    if (s.victim() != -1) return;
                    helper.assertTrue(since[0] > 16 && since[0] < 40 && !ship.isCaught(ana.getId()) && ana.getHealth() == 20, "three blows: " + since[0]);
                    next.accept("let go");
                    seat(ship, bia, bow.add(0, 0, 3));
                }
                case 3 -> {
                    // She stays where she is; the second time she frees herself
                    if (s.victim() == -1) return;
                    next.accept("has her again");
                }
                case 4 -> {
                    if (since[0] % 4 == 0) it.struggle(ship, ana);
                    if (s.victim() != -1) return;
                    helper.assertTrue(since[0] > 90 && since[0] < 150 && ana.isAlive(), "with a mate aboard it takes long: " + since[0]);
                    next.accept("tore free, health " + ana.getHealth());
                    ana.setHealth(20);
                    seat(ship, ana, new Vec3(0, 8, 22));
                    seat(ship, bia, new Vec3(0, 8, 22));
                    it.place(new Vec3(0, 6, 11));
                    last[0] = null;
                }
                case 5 -> {
                    if (since[0] < 20) return;
                    // The end of the hose is where one can take it, and only there
                    seat(ship, bia, s.hose().getLast().add(3.9, 0, 0));
                    ship.use(bia, hose, true);
                    helper.assertTrue(it.status().holder() == -1, "too far away");
                    seat(ship, bia, s.hose().getLast().add(-1, 0, 0));
                    Vec3 eye = s.end().add(-0.9, 1.5, 0.2);
                    helper.assertTrue(s.isHit(eye, s.end()) && !s.isHit(eye, eye.add(0, 3, 0)), "it can be aimed at: " + s);
                    ship.use(bia, hose, true);
                    helper.assertTrue(it.status().holder() == bia.getId(), "in her hand: " + it.status());
                    walker[0] = way[0];
                    seat(ship, bia, walker[0]);
                    it.air(0);
                    next.accept("took the hose");
                }
                case 6 -> {
                    helper.assertTrue(s.holder() == bia.getId() && s.victim() == -1, "she leads him, at " + walker[0] + " leg " + leg[0] + ": " + s);
                    if (s.at().distanceTo(walker[0]) > 4 && Math.abs(s.at().y - walker[0].y) < 0.3 || s.length() > 7) return;
                    if (leg[0] + 1 < way.length) {
                        Vec3 to = way[leg[0] + 1], step = to.subtract(walker[0]);
                        walker[0] = step.length() < 0.2 ? to : walker[0].add(step.normalize().scale(0.2));
                        if (walker[0] == to) leg[0]++;
                        ship.riders().get(bia.getId()).local = walker[0];
                        return;
                    }
                    ship.use(bia, valve, true);
                    helper.assertTrue(it.status().plugged() && it.status().holder() == -1, "on the valve: " + it.status());
                    next.accept("led him down");
                }
                case 7 -> {
                    if (since[0] < 3) return;
                    helper.assertTrue(s.isCalm(), "he breathes: " + s);
                    if (since[0] < 60) return;
                    helper.assertTrue(s.air() > 8 && s.victim() == -1, "it fills him: " + s);
                    ship.machinery().breakDown(level, ship, Machinery.ELECTRICITY);
                    seat(ship, bia, new Vec3(0, 8, 22));
                    next.accept("breathed");
                }
                case 8 -> {
                    if (since[0] < 40) return;
                    helper.assertTrue(!s.isCalm() && s.plugged(), "no electricity, no air: " + s);
                    ship.repairAll();
                    next.accept("walked without power");
                }
                case 9 -> {
                    if (since[0] == 3) {
                        helper.assertTrue(s.isCalm(), "again: " + s);
                        it.air(95);
                    }
                    if (s.state() != dev.brunodev.ships.Mergulhador.LEAVES) return;
                    helper.assertTrue(!s.plugged(), "full");
                    next.accept("is full");
                }
                case 10 -> {
                    if (it.isHere()) return;
                    next.accept("went home");
                    AutoTest.LOG.info("[MERGULHADOR] fastest step {}, longest hose {}", fastest[0], longest[0]);
                    helper.assertTrue(fastest[0] < 0.17 && longest[0] <= dev.brunodev.ships.Mergulhador.LENGTH + 0.5, "anybody who walks is faster: " + fastest[0] + ", " + longest[0]);
                    helper.assertTrue(last[0] == null && ana.getHealth() == 20 && bia.getHealth() == 20, "nobody was hurt");
                    ship.discard();
                    helper.succeed();
                }
                default -> {}
            }
        });
        helper.runAfterDelay(3990, () -> helper.fail("stuck in phase " + phase[0] + ", " + it.status()));
    }

    /** Nobody is safe on the bridge: up two stairs, through shut doors, and with nobody to help it is the end. */
    private static void mergulhadorKills(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ShipEntity ship = tank(helper, level, 18, 9);
        ServerPlayer ana = sailor(helper);
        ship.carranca().night = true;
        var it = ship.haunting().mergulhador();
        Vec3 bridge = new Vec3(1.25, 11, -13);
        int[] got = {0}, died = {0}, gone = {0};
        boolean[] shut = {false};
        helper.runAfterDelay(5, () -> {
            for (int i = 0; i < ShipModel.DOORS.size(); i++) if (!dev.brunodev.ships.Doors.isShut(ship.doors().bits(), i)) ship.doors().set(level, ship, i, false);
            seat(ship, ana, bridge);
            ship.haunting().summon(level, ship, dev.brunodev.ships.Haunting.DIVER);
            helper.assertTrue(it.status().state() == dev.brunodev.ships.Mergulhador.CLIMBS && ship.haunting().isActive(), "up the hull: " + it.status());
        });
        helper.runAfterDelay(90, () -> {
            var s = it.status();
            helper.assertTrue(s.state() == dev.brunodev.ships.Mergulhador.WALKS && Math.abs(s.at().y - 6) < 0.1, "he stands on the deck: " + s);
            it.place(new Vec3(0, 6, -9.4));
            it.air(0);
        });
        helper.onEachTick(() -> {
            int t = (int) helper.getTick();
            if (t < 95) return;
            var s = it.status();
            if (t % 200 == 0) AutoTest.LOG.info("[MERGULHADOR] to the bridge, {}: {}", t, s);
            if (got[0] == 0 && s.victim() == ana.getId()) got[0] = t;
            if (got[0] != 0 && died[0] == 0 && !ana.isAlive()) died[0] = t;
            if (died[0] == 0 || t < died[0] + 5) return;
            if (!shut[0]) {
                shut[0] = true;
                AutoTest.LOG.info("[MERGULHADOR] got her after {}, dead after {} more", got[0], died[0] - got[0]);
                helper.assertTrue(died[0] - got[0] > 130 && died[0] - got[0] < 260, "it takes his time: " + (died[0] - got[0]));
                helper.assertTrue(s.isCalm() && s.air() > 90, "he has what he wanted: " + s);
            }
            if (it.isHere()) return;
            AutoTest.LOG.info("[MERGULHADOR] left after {}", t - died[0]);
            ship.discard();
            helper.succeed();
        });
        helper.runAfterDelay(3490, () -> helper.fail("got " + got[0] + ", died " + died[0] + ", " + it.status()));
    }

    /** His bait never tires, never goes far and hooks whoever takes it; over the side they go, unless they tear themselves off or a mate cuts the line, and down there they die. */
    private static void pescador(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ShipEntity ship = tank(helper, level, 18, 9);
        ServerPlayer ana = sailor(helper), bia = sailor(helper);
        ship.carranca().night = true;
        var it = ship.haunting().pescador();
        BlockPos line = dev.brunodev.ships.Pescador.LINE;
        Vec3 far = new Vec3(0, 6, 15.5);
        Vec3[] spot = new Vec3[1];
        int[] bait = {-1}, over = {0}, died = {0};
        double[] strayed = {0};
        Runnable bite = () -> {
            var fish = level.getEntity(it.status().prey());
            helper.assertTrue(fish instanceof ItemEntity, "there is a fish: " + it.status());
            Vec3 l = ship.riders().get(fish.getId()).local;
            seat(ship, ana, l);
            it.bite(level, ship, ana, (ItemEntity) fish);
            helper.assertTrue(it.status().victim() == ana.getId() && ship.isCaught(ana.getId()) && !fish.isAlive(), "hooked: " + it.status());
        };
        helper.runAfterDelay(5, () -> {
            seat(ship, ana, far);
            seat(ship, bia, far.add(1, 0, 0));
            helper.assertTrue(it.cast(level, ship), "he should have thrown his bait");
            bait[0] = it.status().prey();
            spot[0] = it.status().at();
            ship.fish().calm = false;
        });
        helper.onEachTick(() -> {
            long t = helper.getTick();
            if (t > 6 && t < 300 && it.isHere()) {
                strayed[0] = Math.max(strayed[0], it.status().at().subtract(spot[0]).horizontalDistance());
                if (t % 40 == 0) ship.fish().calmDown(level, ship, it.status().at());
            }
        });
        helper.runAfterDelay(300, () -> {
            ItemEntity fish = (ItemEntity) level.getEntity(bait[0]);
            helper.assertTrue(fish != null && it.isBait(bait[0]) && Catch.isLively(fish.getItem()), "no blow calms it: " + it.status());
            helper.assertTrue(strayed[0] > 0.05 && strayed[0] < 2, "it hops, but it is on a line: " + strayed[0]);
            var s = it.status();
            Vec3 mid = s.hook().lerp(s.edge(), 0.6), eye = mid.add(-s.out() * 0.8, 1.2, 0.4);
            helper.assertTrue(s.isHit(eye, eye.add(mid.subtract(eye).normalize().scale(3.5))), "the line can be aimed at: " + s);
            helper.assertTrue(!s.isHit(eye, eye.add(0, 3.5, 0)), "not from everywhere");
            // Cut before anybody was on it: a fish like any other
            seat(ship, bia, s.at().add(-s.out() * 0.8, 0, 0));
        });
        for (int t = 304; t < 350; t += 4) helper.runAfterDelay(t, () -> ship.use(bia, line, false));
        helper.runAfterDelay(352, () -> {
            helper.assertTrue(!it.isHere() && (level.getEntity(bait[0]) == null || !Catch.isLively(((ItemEntity) level.getEntity(bait[0])).getItem())), "cut: " + it.status());
            seat(ship, bia, far);
            // By the real way: she touches it
            helper.assertTrue(it.cast(level, ship), "another go");
        });
        helper.runAfterDelay(380, () -> {
            seat(ship, ana, ship.riders().get(it.status().prey()).local);
            ((ItemEntity) level.getEntity(it.status().prey())).playerTouch(ana);
        });
        helper.runAfterDelay(386, () -> {
            helper.assertTrue(it.status().victim() == ana.getId() && ana.getInventory().countItem(Items.COD) + ana.getInventory().countItem(Items.SALMON) == 0, "whoever picks it up is hooked: " + it.status());
            seat(ship, bia, it.status().at().add(0, 0, 1));
        });
        for (int t = 400; t < 445; t += 4) helper.runAfterDelay(t, () -> ship.use(bia, line, false));
        helper.runAfterDelay(446, () -> {
            var rider = ship.riders().get(ana.getId());
            helper.assertTrue(!it.isHere() && rider != null && !ship.isCaught(ana.getId()) && Math.abs(rider.local.y - 6) < 0.3 && Math.abs(rider.local.x) < 5.9, "cut in time she stays aboard: " + it.status() + " " + (rider == null ? null : rider.local));
            seat(ship, bia, far);
            helper.assertTrue(it.cast(level, ship), "again");
        });
        helper.runAfterDelay(470, () -> bite.run());   // each its own: the same one twice would count once
        // On her own: she tears it out
        helper.onEachTick(() -> {
            long t = helper.getTick();
            if (t > 471 && t < 700 && t % 3 == 0) it.struggle(ship, ana);
            if (t > 471 && t < 700 && !it.isHere() && over[0] == 0) over[0] = (int) t - 470;
        });
        helper.runAfterDelay(700, () -> {
            AutoTest.LOG.info("[PESCADOR] strayed {}, tore it out with a mate aboard after {}", strayed[0], over[0]);
            helper.assertTrue(over[0] > 90 && over[0] < 160, "it takes long, but she can do it: " + over[0]);
            it.release(level, ship);
            ana.setHealth(20);
            seat(ship, ana, far);
            ana.setPos(ship.pose().toWorld(far));
            seat(ship, ana, far);
            helper.assertTrue(it.cast(level, ship), "the last one");
        });
        helper.runAfterDelay(725, () -> bite.run());
        helper.onEachTick(() -> {
            long t = helper.getTick();
            if (t <= 726 || died[0] != 0) return;
            if (it.status().isOverboard() && over[0] >= 0) {
                AutoTest.LOG.info("[PESCADOR] over the side after {}", t - 725);
                over[0] = -1;
            }
            if (!ana.isAlive()) {
                died[0] = (int) t - 725;
                Vec3 l = ship.pose().toLocal(ana.position());
                AutoTest.LOG.info("[PESCADOR] died after {} at {}", died[0], l);
                helper.assertTrue(over[0] == -1 && l.y < ShipModel.DRAFT - 2, "down there: " + l);
            }
        });
        helper.runAfterDelay(1200, () -> {
            helper.assertTrue(died[0] > 160 && !it.isHere() && bia.getHealth() == 20, "nobody helped her: " + died[0] + " " + it.status());
            limp(helper);
            ship.discard();
            helper.succeed();
        });
    }

    /** In a heavy sea the freight gets loose, stays on the deck, runs people over, and can be tied down again; through the opening of the net it is lost. */
    private static void carga(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ShipEntity ship = tank(helper, level, 18, 9);
        ServerPlayer ana = sailor(helper), bia = sailor(helper);
        var cargo = ship.carga();
        BlockPos it = dev.brunodev.ships.Carga.IT;
        double[] seen = {0, 20, -20, 0};   // fastest; how far aft and forward; ticks one was held
        Vec3[] last = new Vec3[4];
        int[] state = new int[3];   // which one she ties; done; hits
        state[0] = -1;
        helper.onEachTick(() -> {
            for (var p : cargo.status().pieces()) {
                if (last[p.id()] != null) seen[0] = Math.max(seen[0], p.at().distanceTo(last[p.id()]));
                last[p.id()] = p.at();
                seen[1] = Math.min(seen[1], p.at().z);
                seen[2] = Math.max(seen[2], p.at().z);
                // Overboard only through the opening
                helper.assertTrue(Math.abs(p.at().x) < dev.brunodev.ships.ShipModel.halfWidth(p.at().z, 6) || p.at().x < 0 && p.at().z > -1 && p.at().z < 7, "through the rail: " + p);
            }
        });
        helper.runAfterDelay(5, () -> {
            seat(ship, ana, new Vec3(0, 11, -15));
            seat(ship, bia, new Vec3(-0.5, 6, 9));
            cargo.stock();
            helper.assertTrue(cargo.aboard() == 4 && cargo.loose() == 0, "all lashed at first");
            Vec3 on = new Vec3(4.8, 7.25, 8);
            helper.assertTrue(dev.brunodev.ships.DeckCollision.supported(ship, bia, on, 0.1) && !dev.brunodev.ships.DeckCollision.supported(ship, bia, on.add(-2, 0, 0), 0.1), "one can stand on a crate");
            // It leans, and nothing gives while calm; then all of it does
            ship.setSea(1);
            ship.bigWave();
        });
        helper.runAfterDelay(100, () -> {
            helper.assertTrue(cargo.loose() == 0, "calm: the lashings hold");
            cargo.calm = false;
            ship.bigWave();
        });
        helper.onEachTick(() -> {
            // Bigger than any: until something gives by itself
            if (helper.getTick() > 100 && helper.getTick() < 400 && helper.getTick() % 40 == 0 && cargo.loose() == 0) ship.bigWave();
            if (helper.getTick() == 400) {
                state[2] = cargo.loose();
                cargo.calm = true;
                cargo.loosen(level, ship, -1);
                ship.bigWave();
            }
        });
        helper.runAfterDelay(700, () -> {
            helper.assertTrue(state[2] > 0, "a heavy sea should have broken a lashing");
            helper.assertTrue(seen[0] > 0.15 && seen[0] < 0.75, "how fast they went: " + seen[0]);
            helper.assertTrue(seen[1] > -9.5 && seen[2] < 19.5, "they stay on the deck: " + seen[1] + " to " + seen[2]);
            AutoTest.LOG.info("[CARGA] gave {}, fastest {}, from {} to {}, aboard {}, bia {}", state[2], seen[0], seen[1], seen[2], cargo.aboard(), bia.getHealth());
            ship.setSea(0);
            cargo.stock();
            // One pushed at her: down she goes
            cargo.loosen(level, ship, 3);
            bia.setHealth(20);
        });
        helper.runAfterDelay(850, () -> {
            helper.assertTrue(!ship.isDown(bia.getId()), "on her feet again by now");
            Vec3 at = cargo.status().pieces().get(3).at();
            seat(ship, ana, at.add(0, 0, -1.6));
            seat(ship, bia, new Vec3(0, 11, -15));
            look(ship, ana, at.add(0, 0.5, 0));
            helper.assertTrue(ana.getMainHandItem().isEmpty(), "empty hands");
            ship.use(ana, it, true);
        });
        helper.onEachTick(() -> {
            long t = helper.getTick();
            if (t <= 850 || t > 900 || t % 4 != 0) return;
            ship.use(ana, it, false);
            if (cargo.loose() == 0 && seen[3] == 0) seen[3] = t - 850;
        });
        helper.runAfterDelay(905, () -> {
            helper.assertTrue(cargo.loose() == 0 && seen[3] >= 30 && seen[3] <= 50, "tied down again after two seconds: " + seen[3] + ", " + cargo.status().pieces().get(3));
            // Untied on purpose: only crouched. Then a drum comes at bia
            ship.use(ana, it, true);
            helper.assertTrue(cargo.loose() == 0, "not by mistake");
            cargo.loosen(level, ship, 0);
            Vec3 at = cargo.status().pieces().get(0).at();
            seat(ship, ana, at.add(1e-3, 0, -0.9).add(0, 1.25, -0.1));
            seat(ship, bia, at.add(-1.3, 0, 0.0));
            bia.setHealth(20);
            for (int i = 0; i < 3; i++) cargo.shove(0, new Vec3(-0.12, 0, 0));
        });
        helper.runAfterDelay(912, () -> {
            helper.assertTrue(ship.isDown(bia.getId()) && bia.getHealth() < 20 && bia.getHealth() > 10, "run over: " + bia.getHealth() + ", " + cargo.status().pieces().get(0));
            // And one goes out through the opening
            cargo.stock();
            cargo.put(1, new Vec3(-4.4, 6, 5));
            cargo.loosen(level, ship, 1);
            cargo.shove(1, new Vec3(-0.3, 0, 0));
        });
        helper.runAfterDelay(1000, () -> {
            helper.assertTrue(cargo.aboard() == 3 && cargo.status().pieces().size() == 3, "overboard: " + cargo.status());
            cargo.put(2, new Vec3(1, 6, 9));
            var out = net.minecraft.world.level.storage.TagValueOutput.createWithContext(net.minecraft.util.ProblemReporter.DISCARDING, level.registryAccess());
            ship.saveWithoutId(out);
            ShipEntity copy = new ShipEntity(ShipsMod.SHIP.get(), level);
            copy.load(net.minecraft.world.level.storage.TagValueInput.create(net.minecraft.util.ProblemReporter.DISCARDING, level.registryAccess(), out.buildResult()));
            helper.assertTrue(copy.carga().aboard() == 3 && copy.carga().status().pieces().get(1).at().equals(new Vec3(1, 6, 9)) && copy.carga().loose() == 0, "the freight should be saved: " + copy.carga().status());
            cargo.stock();
            helper.assertTrue(cargo.aboard() == 4, "all of them again");
            limp(helper);
            ship.discard();
            helper.succeed();
        });
    }

    private static void caranguejos(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ShipEntity ship = tank(helper, level, 18, 9);
        ServerPlayer ana = sailor(helper);
        var crabs = ship.caranguejos();
        int[] fish = new int[1];
        boolean[] done = new boolean[3];
        java.util.Set<Integer> moods = new java.util.TreeSet<>();
        helper.onEachTick(() -> {
            for (var c : crabs.status().crabs()) {
                moods.add(c.mood());
                helper.assertTrue(c.mood() == 0 || c.mood() >= 4 || Math.abs(c.at().x) < dev.brunodev.ships.ShipModel.halfWidth(c.at().z, 6) + 0.2, "on the deck: " + c);
                // The second visit: she stands by the pen with a mop, and kicks whoever has something
                if (!done[0] || c.mood() != 4 || c.held().isEmpty() || done[1] && done[2]) continue;
                if (c.held().is(ShipsMod.MOP.get())) done[1] = true;
                seat(ship, ana, new Vec3(c.at().x > 0 ? c.at().x - 1.4 : c.at().x + 1.4, 6, c.at().z));
                look(ship, ana, c.at().add(0, 0.2, 0));
                ship.use(ana, dev.brunodev.ships.Catch.HIT, true);
                done[2] = crabs.status().crabs().stream().anyMatch(o -> o.id() == c.id() && o.mood() == dev.brunodev.ships.Caranguejos.FLIES && o.held().isEmpty());
                helper.assertTrue(done[2], "kicked, it lets go: " + crabs.status() + " from " + ship.riders().get(ana.getId()).local);
            }
        });
        helper.runAfterDelay(5, () -> {
            seat(ship, ana, new Vec3(0, 11, -15));
            ship.cooler().pour(level, ship, 25, false);
            fish[0] = ship.cooler().status().onDeck();
            crabs.come(level, ship, 3);
        });
        helper.runAfterDelay(800, () -> {
            helper.assertTrue(!crabs.isHere(), "nobody stopped them, they should be gone by now: " + crabs.status());
            helper.assertTrue(ship.cooler().status().onDeck() == fish[0] - 3, "one fish each: " + fish[0] + " -> " + ship.cooler().status().onDeck());
            helper.assertTrue(moods.containsAll(java.util.List.of(0, 1, 2, 4, 5)), "up, over, after it, off, over: " + moods);
            // Nothing but her mop to be had
            ship.cooler().empty();
            seat(ship, ana, new Vec3(3, 6, 9));
            ana.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(ShipsMod.MOP.get()));
            ship.cooler().pour(level, ship, 2, false);
            crabs.come(level, ship, 2);
        });
        helper.onEachTick(() -> {
            if (done[0] || helper.getTick() < 810) return;
            for (var c : crabs.status().crabs()) if (c.mood() == dev.brunodev.ships.Caranguejos.SEEKS) {
                seat(ship, ana, c.at().add(0, 0.05, 0.9));
                return;
            } else if (c.mood() == dev.brunodev.ships.Caranguejos.THREATENS) return;
            if (ana.getMainHandItem().isEmpty()) done[0] = true;
        });
        helper.onEachTick(() -> {
            if (helper.getTick() > 810 && ana.getMainHandItem().isEmpty()) done[0] = true;
        });
        helper.runAfterDelay(1500, () -> {
            AutoTest.LOG.info("[CARANGUEJOS] pinched {}, mop taken {}, kicked {}, moods {}, left {}", done[0], done[1], done[2], moods, crabs.status());
            helper.assertTrue(done[0], "she should have been pinched and have let go of the mop: " + ana.getMainHandItem() + ", " + crabs.status());
            helper.assertTrue(done[2], "one of them should have been kicked");
            limp(helper);
            ship.discard();
            helper.succeed();
        });
    }

    private static void nevoeiro(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ShipEntity ship = tank(helper, level, 18, 9);
        ServerPlayer ana = sailor(helper), bia = sailor(helper);
        var fog = ship.nevoeiro();
        BlockPos shout = dev.brunodev.ships.Nevoeiro.SHOUT;
        double[] seen = {1e9, 0, 0};
        int[] most = new int[2];
        helper.onEachTick(() -> {
            for (var r : fog.status().rocks()) seen[0] = Math.min(seen[0], most[0] == 0 ? Math.hypot(r.x() - ship.getX(), r.z() - ship.getZ()) : 1e9);
        });
        helper.runAfterDelay(5, () -> {
            seat(ship, ana, new Vec3(0, 11, -15));
            seat(ship, bia, new Vec3(0, 8, 27));
            fog.begin(level, ship);
            helper.assertTrue(fog.isHere() && !fog.isThick() && ship.nevoeiro().status().rocks().isEmpty(), "it comes slowly");
            ship.use(bia, shout, true);
            helper.assertTrue(fog.status().call() == 0, "no fog yet, nothing to shout about");
        });
        helper.runAfterDelay(320, () -> {
            helper.assertTrue(fog.isThick() && fog.status().thick() == 1, "thick by now: " + fog.status());
            helper.assertTrue(seen[0] > 57, "a rock came up at " + seen[0]);
            // In a real sea there are plenty; here only where the tank has water
            AutoTest.LOG.info("[NEVOEIRO] {} rocks in the tank, nearest {}", fog.status().rocks().size(), seen[0]);
            most[0] = 1;
            look(ship, bia, new Vec3(8, 6, 45));
            ship.use(bia, shout, true);
            helper.assertTrue(fog.status().call() == dev.brunodev.ships.Nevoeiro.LEFT && fog.status().who() == bia.getId(), "+X is on the left: " + fog.status());
            look(ship, ana, new Vec3(-8, 6, 45));
            ship.use(ana, shout, true);
            helper.assertTrue(fog.status().who() == bia.getId(), "from the helm nobody sees a thing");
        });
        helper.runAfterDelay(345, () -> {
            look(ship, bia, new Vec3(-8, 6, 45));
            ship.use(bia, shout, true);
            helper.assertTrue(fog.status().call() == dev.brunodev.ships.Nevoeiro.RIGHT, "-X is on the right: " + fog.status());
            look(ship, bia, new Vec3(0, 6, 60));
        });
        helper.runAfterDelay(370, () -> {
            ship.use(bia, shout, true);
            helper.assertTrue(fog.status().call() == dev.brunodev.ships.Nevoeiro.AHEAD, "straight ahead: " + fog.status());
            fog.raise(ship.getX() + 1, ship.getZ() + 52, 11);
            ship.leaks().calm = false;
            ship.steer(3, 0);
            seen[1] = ship.getZ();
        });
        helper.runAfterDelay(700, () -> {
            seen[2] = ship.getZ();
            double gap = 52 + seen[1] - ship.getZ() - dev.brunodev.ships.ShipModel.BOW;
            AutoTest.LOG.info("[NEVOEIRO] went {}, open leaks {}, gap from the bow to its middle {}", ship.getZ() - seen[1], ship.leaks().status().open(), gap);
            helper.assertTrue(ship.leaks().status().open() != 0, "a pipe should burst, went " + (ship.getZ() - seen[1]));
            helper.assertTrue(gap > 1, "the bow should not be inside of it: " + gap);
            ship.repairAll();
            ship.leaks().calm = true;
            ship.steer(-1, 0);
        });
        helper.runAfterDelay(900, () -> {
            helper.assertTrue(ship.getZ() < seen[2] - 4, "astern it should get away: " + (ship.getZ() - seen[2]));
            ship.steer(0, 0);
            var out = net.minecraft.world.level.storage.TagValueOutput.createWithContext(net.minecraft.util.ProblemReporter.DISCARDING, level.registryAccess());
            ship.saveWithoutId(out);
            helper.assertTrue(out.buildResult().contains("fogLeft"), "it should be saved");
            fog.end();
        });
        helper.runAfterDelay(1180, () -> {
            helper.assertTrue(!fog.isHere() && fog.status().equals(dev.brunodev.ships.Nevoeiro.Status.CLEAR), "gone, and the rocks with it: " + fog.status());
            ship.discard();
            helper.succeed();
        });
    }

    /** The puffer throws people down and is kicked overboard; the eel hurts only who is wet; the octopus is pulled off and thrown away; and what gets into the tank spoils it. */
    private static void intruso(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ShipEntity ship = tank(helper, level, 18, 9);
        ServerPlayer ana = sailor(helper), bia = sailor(helper);
        var it = ship.intruso();
        BlockPos hit = dev.brunodev.ships.Catch.HIT, click = dev.brunodev.ships.Intruso.IT, pull = dev.brunodev.ships.Intruso.PULL;
        boolean[] seen = new boolean[4];
        float[] health = new float[2];
        int[] cargo = new int[1];
        helper.onEachTick(() -> {
            seen[0] |= ship.isDown(ana.getId());
            seen[1] |= it.status().place() == dev.brunodev.ships.Intruso.FACE;
        });
        helper.runAfterDelay(5, () -> {
            ship.cooler().pour(level, ship, 25, false);
            it.hide(level, ship, dev.brunodev.ships.Intruso.PUFFER);
            Vec3 at = it.status().at();
            helper.assertTrue(it.status().place() == dev.brunodev.ships.Intruso.PEN && dev.brunodev.ships.Cooler.under(at) >= 0, "among the fish: " + it.status());
            seat(ship, ana, new Vec3(-1.2, 6, at.z));
            seat(ship, bia, new Vec3(0, 11, -15));
            look(ship, ana, at.add(0, 0.15, 0));
            ship.use(ana, hit, true);
            helper.assertTrue(it.status().place() == dev.brunodev.ships.Intruso.LOOSE, "poked, it jumps out: " + it.status());
            it.place(dev.brunodev.ships.Intruso.PUFFER, new Vec3(3, 6.1, 8));
            seat(ship, ana, new Vec3(3, 6, 9.4));
        });
        helper.runAfterDelay(100, () -> {
            helper.assertTrue(seen[0] && it.status().swell() == 1, "it should have blown itself up and thrown her down: " + it.status() + ", " + ship.riders().get(ana.getId()).local);
            Vec3 at = it.status().at();
            seat(ship, bia, new Vec3(at.x - 1.8, 6, at.z));
            look(ship, bia, at.add(0, 0.5, 0));
            send(ship, bia, click, true);
            helper.assertTrue(!it.holds(bia.getId()), "full of air nobody can hold it");
            ship.use(bia, hit, true);
        });
        helper.runAfterDelay(160, () -> {
            helper.assertTrue(it.status().place() == dev.brunodev.ships.Intruso.GONE, "kicked, it should fly over the rail: " + it.status());
            // One of them in a puddle
            seat(ship, ana, new Vec3(3, 6, 9.4));
            seat(ship, bia, new Vec3(3, 7.2, 5));
            ship.slick().spill(new Vec3(3, 6.2, 9.4), 2, dev.brunodev.ships.Slick.WATER);
            health[0] = ana.getHealth();
            it.place(dev.brunodev.ships.Intruso.EEL, new Vec3(3, 6.1, 8));
        });
        helper.runAfterDelay(240, () -> {
            helper.assertTrue(ana.getHealth() < health[0], "wet, she should get a shock: " + it.status() + ", " + ship.slick().spots());
            // Dry, and in the hands, it does nothing
            while (!ship.slick().spots().isEmpty()) ship.slick().spots().removeFirst();
            health[1] = bia.getHealth();
            seat(ship, bia, it.status().at().add(-1, 0, 0));
            send(ship, bia, click, true);
            helper.assertTrue(it.holds(bia.getId()), "in her hands: " + it.status());
        });
        helper.runAfterDelay(300, () -> {
            helper.assertTrue(it.holds(bia.getId()) && bia.getHealth() == health[1], "dry hands, no shock: " + it.status() + ", " + bia.getHealth());
            seat(ship, bia, new Vec3(4.4, 6, 8));
            look(ship, bia, new Vec3(12, 8.4, 8));
            send(ship, bia, click, true);
        });
        helper.runAfterDelay(350, () -> {
            helper.assertTrue(it.status().place() == dev.brunodev.ships.Intruso.GONE, "thrown, it should be in the sea: " + it.status());
            seat(ship, ana, new Vec3(3, 6, 9.4));
            seat(ship, bia, new Vec3(0, 11, -15));
            it.place(dev.brunodev.ships.Intruso.OCTOPUS, new Vec3(3, 6.1, 7));
        });
        helper.runAfterDelay(480, () -> {
            helper.assertTrue(it.status().blinds(ana.getId()), "it should sit on her face: " + it.status());
            seat(ship, bia, ship.riders().get(ana.getId()).local.add(-1.2, 0, 0));
        });
        for (int t = 484; t < 540; t += 4) helper.runAfterDelay(t, () -> it.pull(ship, bia));
        helper.runAfterDelay(541, () -> {
            helper.assertTrue(it.status().place() == dev.brunodev.ships.Intruso.LOOSE, "two seconds of pulling should do: " + it.status());
            // Down the hatch, along the conveyor, into the tank
            if (!dev.brunodev.ships.Doors.isHatchOpen(ship.doors().bits())) ship.use(bia, ShipShape.get().part(dev.brunodev.ships.Doors.HATCH), true);
            helper.assertTrue(dev.brunodev.ships.Doors.isHatchOpen(ship.doors().bits()), "the hatch should be open");
            seat(ship, ana, new Vec3(0, 11, -15));
            seat(ship, bia, new Vec3(0.6, 1, 7));
            it.place(dev.brunodev.ships.Intruso.OCTOPUS, new Vec3(1.5, 6.4, -2.7).multiply(0, 1, 1));
            ship.stow(60 - ship.cargo());
        });
        helper.runAfterDelay(620, () -> helper.assertTrue(it.status().place() == dev.brunodev.ships.Intruso.BELT, "on the conveyor: " + it.status()));
        helper.runAfterDelay(850, () -> {
            helper.assertTrue(it.status().place() == dev.brunodev.ships.Intruso.TANK, "in the tank: " + it.status());
            cargo[0] = ship.cargo();
        });
        helper.runAfterDelay(1100, () -> {
            helper.assertTrue(ship.cargo() < cargo[0] && ship.cargo() > cargo[0] - 10, "it should spoil the cargo little by little: " + ship.cargo() + " of " + cargo[0]);
            for (int i = 0; i < 4; i++) ship.use(bia, ShipShape.CRATE, true);
            helper.assertTrue(it.status().place() == dev.brunodev.ships.Intruso.LOOSE, "an arm in the tank gets it out: " + it.status());
            it.place(dev.brunodev.ships.Intruso.PUFFER, new Vec3(0, 6.1, 15));
            ship.cooler().empty();
            ship.cooler().pour(level, ship, 24, false);
            it.hide(level, ship, dev.brunodev.ships.Intruso.PUFFER);
            seat(ship, bia, new Vec3(-1.2, 6, 0));
            bia.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(ShipsMod.RAKE.get()));
        });
        for (int t = 1104; t < 1500; t += 4) helper.runAfterDelay(t, () -> {
            for (int i = 0; i < 3; i++) if (ship.cooler().status().box(i) > 0) {
                ship.use(bia, dev.brunodev.ships.Cooler.pile(i), false);
                return;
            }
        });
        helper.runAfterDelay(1505, () -> {
            helper.assertTrue(it.status().place() != dev.brunodev.ships.Intruso.PEN, "pushed along with the fish, or out: " + it.status() + ", " + ship.cooler().status());
            AutoTest.LOG.info("[INTRUSO] at the end {}", it.status());
            limp(helper);
            ship.discard();
            helper.succeed();
        });
    }

    private static void carranca(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ShipEntity ship = tank(helper, level, 18, 9);
        ServerPlayer ana = sailor(helper);
        var it = ship.carranca();
        // Those of earlier tests in the same place might be looking
        for (ServerPlayer p : java.util.List.copyOf(level.players())) if (p != ana && p.distanceTo(ship) < 400) level.getServer().getPlayerList().remove(p);
        it.night = true;
        BlockPos hit = dev.brunodev.ships.Catch.HIT;
        Vec3[] was = new Vec3[1];
        helper.runAfterDelay(5, () -> {
            seat(ship, ana, new Vec3(-4.7, 6, 7));
            it.bite();
            ship.net().rig(0, 5);
            helper.assertTrue(it.status().inNet() && it.status().at() == null, "in the net");
            ship.use(ana, ShipShape.get().part("latch"), true);
            helper.assertTrue(it.status().at() != null && ship.cooler().status().onDeck() == 5, "it comes with the fish: " + it.status());
            was[0] = it.status().at();
            // Behind the mast and the winch, eyes on it
            seat(ship, ana, new Vec3(-1, 6, 7.5));
            look(ship, ana, was[0].add(0, 1.4, 0));
        });
        helper.runAfterDelay(120, () -> {
            helper.assertTrue(it.status().at().equals(was[0]), "watched, it should not move");
            it.night = false;
            seat(ship, ana, new Vec3(4.4, 6, 4));
            look(ship, ana, new Vec3(4.4, 7, 20));
        });
        helper.runAfterDelay(180, () -> {
            helper.assertTrue(it.status().at().equals(was[0]) && !it.status().awake(), "by day it should not move");
            it.night = true;
        });
        boolean[] got = new boolean[1];
        for (int t = 181; t < 420; t++) helper.runAfterDelay(t, () -> {
            if (!got[0] && ship.isDown(ana.getId())) {
                got[0] = true;
                AutoTest.LOG.info("[CARRANCA] got her from {}", it.status().at());
            }
        });
        helper.runAfterDelay(420, () -> {
            helper.assertTrue(got[0], "it should get around mast and winch to her: " + it.status());
            // Nobody on the deck
            seat(ship, ana, new Vec3(0, 11, -15));
            look(ship, ana, new Vec3(0, 12.6, -25));
        });
        helper.runAfterDelay(860, () -> {
            helper.assertTrue(ship.cooler().status().onDeck() < 5, "it should eat out of the pen: " + ship.cooler().status() + ", " + it.status());
            while (ship.cooler().steal(level.getRandom()));
            ship.machinery().breakDown(level, ship, Machinery.ELECTRICITY);
            ship.cooler().catchFalling(level, ship, new ItemStack(Items.COD, 20));
        });
        helper.runAfterDelay(1300, () -> {
            helper.assertTrue(dev.brunodev.ships.Doors.isHatchOpen(ship.doors().bits()) && ship.cooler().status().head() < 20, "it should open the hatch and eat from the conveyor: " + ship.cooler().status() + ", " + it.status());
            it.place(new Vec3(-4.6, 6, 2));
            seat(ship, ana, new Vec3(-3.2, 6, 2));
            look(ship, ana, new Vec3(-4.6, 7.2, 2));
        });
        for (int t = 1305; t < 1380; t += 8) helper.runAfterDelay(t, () -> {
            if (it.status().at() == null) return;
            seat(ship, ana, it.status().at().add(1.4, 0, 0));
            look(ship, ana, it.status().at().add(0, 1.2, 0));
            ship.use(ana, hit, true);
        });
        helper.runAfterDelay(1385, () -> {
            helper.assertTrue(it.status().at() == null, "blows should push it into the sea: " + it.status());
            // Or back with the net, before it is opened
            it.bite();
            ship.net().rig(0, 9);
        });
        helper.runAfterDelay(1390, () -> {
            helper.assertTrue(it.status().inNet(), "still there");
            ship.net().rig(9, 9);
        });
        helper.runAfterDelay(1392, () -> {
            helper.assertTrue(!it.status().inNet() && ship.net().fish() == 0, "gone, with the fish");
            ship.discard();
            helper.succeed();
        });
    }

    /** Hold on to a door for so many ticks, all of them now. */
    private static void push(ServerLevel level, ShipEntity ship, ServerPlayer player, int door, int ticks) {
        for (int k = 0; k < ticks; k++) {
            ship.use(player, dev.brunodev.ships.Doors.at(door), k == 0);
            ship.doors().tick(level, ship);
        }
    }

    /** Every door stops people when shut and lets them through when open, wherever they come from. The hatch opens, takes fish and people, and the conveyor runs. */
    private static void doors(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ShipEntity ship = tank(helper, level, 18, 9);
        ServerPlayer ana = sailor(helper), bia = sailor(helper);
        ShipShape shape = ShipShape.get();
        BlockPos hatch = shape.part("hatch");
        reach(helper, new Vec3(0, 6, -5.2), new Vec3(0, 6.4, -2.7), "hatch");
        reach(helper, new Vec3(0, 3.5, -2.6), new Vec3(1.3, 4.35, -2.6), "fishbox3");
        reach(helper, new Vec3(0, 1, 6.6), new Vec3(1.3, 1.9, 6.6), "crate");
        helper.runAfterDelay(5, () -> {
            Villager legs = new Villager(EntityTypes.VILLAGER, level);
            legs.setNoAi(true);
            seat(ship, bia, new Vec3(0, 11, -15));
            for (int i = 0; i < ShipModel.DOORS.size(); i++) {
                ShipModel.Door door = ShipModel.DOORS.get(i);
                Vec3 middle = new Vec3((door.hinge().x() + door.end(0).x()) / 2, door.hinge().y(), (door.hinge().z() + door.end(0).z()) / 2);
                Vec3 across = Math.abs(door.end(0).x() - door.hinge().x()) > 0.5 ? new Vec3(0, 0, 1) : new Vec3(1, 0, 0);
                BlockPos name = dev.brunodev.ships.Doors.at(i);
                for (int side = -1; side <= 1; side += 2) {
                    Vec3 from = middle.add(across.scale(side * 0.8));
                    helper.assertTrue(free(shape, from), "no room at door " + i + ", at " + from);
                    for (boolean shut : new boolean[] {false, true}) {
                        if (dev.brunodev.ships.Doors.isShut(ship.doors().bits(), i) != shut) {
                            seat(ship, ana, from.add(across.scale(side * 0.05)));
                            push(level, ship, ana, i, 90);
                            ship.unseat(ana);
                        }
                        helper.assertTrue(dev.brunodev.ships.Doors.isShut(ship.doors().bits(), i) == shut, "door " + i + " should be " + (shut ? "shut" : "open") + " from " + from);
                        legs.setPos(ship.pose().toWorld(from));
                        for (int k = 0; k < 16; k++) legs.move(MoverType.SELF, ship.pose().rotate(across.scale(-side * 0.1)).add(0, -0.1, 0));
                        double gone = ship.pose().toLocal(legs.position()).subtract(middle).dot(across) * side;
                        helper.assertTrue(shut ? gone > 0.2 : gone < -0.5, "door " + i + (shut ? " shut, but through: " : " open, but stuck: ") + gone + " from side " + side);
                    }
                    // Whoever looks at it can click on it
                    Vec3 eye = from.add(0, 1.62, 0);
                    helper.assertTrue(name.equals(dev.brunodev.ships.Doors.aim(ship.doors().bits(), eye, middle.add(0, 1.1, 0).subtract(across.scale(side)))), "door " + i + " cannot be clicked from side " + side);
                    ship.doors().set(level, ship, i, true);
                }
            }
            // Not into somebody's face, and not from afar
            seat(ship, ana, new Vec3(0, 6, -13));
            seat(ship, bia, new Vec3(0, 6, -11));
            push(level, ship, ana, 0, 90);
            helper.assertTrue(!dev.brunodev.ships.Doors.isShut(ship.doors().bits(), 0), "somebody stands in the door");
            seat(ship, bia, new Vec3(0, 6, -20));
            push(level, ship, bia, 0, 90);
            helper.assertTrue(!dev.brunodev.ships.Doors.isShut(ship.doors().bits(), 0), "too far away");
            push(level, ship, ana, 0, 90);
            helper.assertTrue(dev.brunodev.ships.Doors.isShut(ship.doors().bits(), 0), "now it shuts");
            // Undoing the wheel alone does not open it, and halfway it falls shut again; with two it takes half as long
            push(level, ship, ana, 0, 20);
            helper.assertTrue(ship.doors().moves().size() == 1 && ship.doors().moves().get(0).far() == 0, "still at the wheel: " + ship.doors().moves());
            push(level, ship, ana, 0, 20);
            helper.assertTrue(ship.doors().moves().size() == 1 && ship.doors().moves().get(0).far() > 5 && dev.brunodev.ships.Doors.isShut(ship.doors().bits(), 0), "a gap: " + ship.doors().moves());
            ship.unseat(ana);
            for (int k = 0; k < 90; k++) ship.doors().tick(level, ship);
            helper.assertTrue(ship.doors().moves().isEmpty() && dev.brunodev.ships.Doors.isShut(ship.doors().bits(), 0), "nobody holds it, it falls shut: " + ship.doors().moves());
            int[] took = new int[2];
            for (int crew = 1; crew <= 2; crew++) {
                ship.doors().set(level, ship, 0, false);
                seat(ship, ana, new Vec3(0, 6, -13));
                seat(ship, bia, new Vec3(0, 6, crew == 2 ? -14 : -20));
                if (crew == 2) ship.use(bia, dev.brunodev.ships.Doors.at(0), true);
                ship.use(ana, dev.brunodev.ships.Doors.at(0), true);
                while (took[crew - 1] < 200 && (dev.brunodev.ships.Doors.isShut(ship.doors().bits(), 0) || !ship.doors().moves().isEmpty())) {
                    ship.doors().tick(level, ship);
                    took[crew - 1]++;
                }
                if (crew == 1) ship.unseat(ana);
            }
            AutoTest.LOG.info("[DOORS] alone {} ticks, two {} ticks", took[0], took[1]);
            helper.assertTrue(took[0] > 60 && took[0] < 100 && took[1] < took[0] * 0.65, "alone " + took[0] + ", two " + took[1]);
            seat(ship, bia, new Vec3(0, 6, -20));
            // Closed, the hatch carries people; open, they fall in
            legs.setPos(ship.pose().toWorld(new Vec3(0, 6.6, -2.7)));
            for (int k = 0; k < 20; k++) legs.move(MoverType.SELF, new Vec3(0, -0.1, 0));
            helper.assertTrue(ship.pose().toLocal(legs.position()).y > 6.3, "should stand on the hatch");
            seat(ship, ana, new Vec3(0, 6, -5));
            ship.use(ana, hatch, true);
            for (int k = 0; k < 60; k++) legs.move(MoverType.SELF, new Vec3(0, -0.1, 0));
            helper.assertTrue(Math.abs(ship.pose().toLocal(legs.position()).y - 3.5) < 0.1, "should fall into the factory, is at " + ship.pose().toLocal(legs.position()));
            path(helper, ship, legs, new double[][] {{0, 3.5, 10}});
            legs.discard();
            // Fish: out of the pockets, out of a box, and thrown in
            ana.getInventory().add(new ItemStack(Items.COD, 12));
            ship.use(ana, hatch, true);
            helper.assertTrue(ship.cooler().status().head() == 12 && !ana.getInventory().contains(net.minecraft.tags.ItemTags.FISHES), "12 on the conveyor: " + ship.cooler().status());
            ana.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            dev.brunodev.ships.Contract.give(ana, 8);
            helper.assertTrue(ana.getMainHandItem().is(ShipsMod.FISH_BOX.get()), "a box of 8");
            ship.use(ana, hatch, true);
            helper.assertTrue(ship.cooler().status().head() == 20 && ana.getMainHandItem().isEmpty(), "the box went down as well: " + ship.cooler().status());
            Vec3 at = ship.pose().toWorld(new Vec3(1.2, 6.6, -2.7));
            ItemEntity thrown = new ItemEntity(level, at.x, at.y, at.z, new ItemStack(Items.COD, 3), 0, 0, 0);
            thrown.setPickUpDelay(200);
            level.addFreshEntity(thrown);
            var out = net.minecraft.world.level.storage.TagValueOutput.createWithContext(net.minecraft.util.ProblemReporter.DISCARDING, level.registryAccess());
            ship.saveWithoutId(out);
            ShipEntity copy = new ShipEntity(ShipsMod.SHIP.get(), level);
            copy.load(net.minecraft.world.level.storage.TagValueInput.create(net.minecraft.util.ProblemReporter.DISCARDING, level.registryAccess(), out.buildResult()));
            helper.assertTrue(copy.doors().bits() == ship.doors().bits() && copy.cooler().status().head() == 20, "doors and conveyor should be saved");
        });
        helper.runAfterDelay(330, () -> {
            helper.assertTrue(ship.cooler().status().head() == 0 && ship.cargo() == 23, "all 23 should be in the tank by themselves: " + ship.cooler().status() + ", " + ship.cargo());
            helper.assertTrue(!ship.fish().status().lid(), "without anybody opening it");
            seat(ship, ana, new Vec3(0, 6, -5));
            ship.use(ana, hatch, true);
            helper.assertTrue(!dev.brunodev.ships.Doors.isHatchOpen(ship.doors().bits()), "with empty hands it closes");
            // No electricity: they stay where they fell
            ship.machinery().breakDown(level, ship, Machinery.ELECTRICITY);
            ship.cooler().catchFalling(level, ship, new ItemStack(Items.COD, 4));
        });
        helper.runAfterDelay(380, () -> {
            helper.assertTrue(ship.cooler().status().head() == 4, "the conveyor needs electricity: " + ship.cooler().status());
            seat(ship, ana, new Vec3(0, 3.5, -2.6));
            ship.use(ana, shape.part("fishbox3"), true);
            helper.assertTrue(ship.cooler().status().head() == 0 && ana.getMainHandItem().is(ShipsMod.FISH_BOX.get()), "but they can be taken from there");
            seat(ship, ana, new Vec3(0, 1, 6.6));
            ship.use(ana, ShipShape.CRATE, true);
            ship.use(ana, ShipShape.CRATE, true);
            helper.assertTrue(ship.cargo() == 27 && ana.getMainHandItem().isEmpty(), "and carried to the tank: " + ship.cargo());
            ship.discard();
            helper.succeed();
        });
    }

    /** Fish go from one end of the pen to the other and down the hatch, faster with a rake and with more people; and it is hard to walk there. */
    private static void pen(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ShipEntity ship = tank(helper, level, 18, 9);
        ServerPlayer ana = sailor(helper), bia = sailor(helper);
        var cooler = ship.cooler();
        BlockPos[] pile = {dev.brunodev.ships.Cooler.pile(0), dev.brunodev.ships.Cooler.pile(1), dev.brunodev.ships.Cooler.pile(2)};
        var walk = net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED;
        double free = ana.getAttributeValue(walk);
        int[] by = new int[2];
        helper.runAfterDelay(2, () -> {
            // The machines stand still, so that what goes down can be counted
            ship.machinery().breakDown(level, ship, Machinery.ELECTRICITY);
            seat(ship, ana, new Vec3(-3.3, 6, 2.6));
            seat(ship, bia, new Vec3(-1, 6, 0.5));
            cooler.pour(level, ship, 60, false);
        });
        for (int t = 5; t < 45; t++) helper.runAfterDelay(t, () -> ship.use(ana, pile[0], false));
        helper.runAfterDelay(20, () -> {
            helper.assertTrue(ana.getAttributeValue(walk) < free * 0.8, "it should be hard to walk in 30 fish: " + ana.getAttributeValue(walk));
            helper.assertTrue(bia.getAttributeValue(walk) == free, "but not beside the pen");
        });
        helper.runAfterDelay(45, () -> {
            by[0] = 30 - cooler.status().box(0);
            helper.assertTrue(by[0] >= 8 && by[0] <= 11 && cooler.status().onDeck() == 60, "bare hands: " + by[0] + ", " + cooler.status());
            seat(ship, ana, new Vec3(-1, 6, 2.2));
            ship.use(ana, ShipShape.get().part("rake"), true);
            helper.assertTrue(ana.getInventory().contains((ItemStack i) -> i.is(ShipsMod.RAKE)), "she has a rake");
            ana.getInventory().clearContent();
            ana.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(ShipsMod.RAKE.get()));
            seat(ship, ana, new Vec3(-3.3, 6, -1));
            while (cooler.steal(level.getRandom()));
            cooler.pour(level, ship, 120, false);
            ship.use(ana, pile[2], false);
            helper.assertTrue(cooler.status().box(2) == 40 && cooler.status().head() == 0, "the hatch is closed: " + cooler.status());
            ship.doors().setHatch(level, ship, true);
        });
        for (int t = 50; t < 70; t++) helper.runAfterDelay(t, () -> ship.use(ana, pile[2], false));
        helper.runAfterDelay(70, () -> {
            by[1] = cooler.status().head();
            helper.assertTrue(by[1] >= 12 && by[1] <= 18, "in half the time, with the rake: " + by[1]);
            seat(ship, bia, new Vec3(-3.3, 6, -3));
        });
        for (int t = 71; t < 91; t++) helper.runAfterDelay(t, () -> {
            ship.use(ana, pile[2], false);
            ship.use(bia, pile[2], false);
        });
        helper.runAfterDelay(91, () -> {
            helper.assertTrue(cooler.status().head() - by[1] > by[1] + 2, "two do more than one: " + cooler.status().head() + " after " + by[1]);
            helper.assertValueEqual(cooler.status().onDeck() + cooler.status().head(), 120, "none got lost");
        });
        for (int t = 92; t < 200; t++) helper.runAfterDelay(t, () -> {
            for (BlockPos p : pile) ship.use(ana, p, false);
            ship.use(bia, pile[1], false);
        });
        helper.runAfterDelay(200, () -> {
            helper.assertTrue(cooler.status().head() <= 60 && cooler.status().onDeck() + cooler.status().head() == 120, "the conveyor is full without electricity: " + cooler.status());
            while (cooler.steal(level.getRandom()));
            cooler.pour(level, ship, 60, false);
            ana.getInventory().clearContent();
            seat(ship, ana, new Vec3(-3.3, 6, 2.6));
        });
        // Running through it
        boolean[] slid = new boolean[1];
        for (int t = 203; t < 215; t++) {
            double z = 2.6 - (t - 203) * 0.15;
            helper.runAfterDelay(t, () -> {
                ana.setSprinting(true);
                ana.setOnGround(true);
                if (!slid[0]) seat(ship, ana, new Vec3(-3.3, 6, z));
                slid[0] |= ship.slick().isSliding(ana.getId());
            });
        }
        helper.runAfterDelay(216, () -> {
            helper.assertTrue(slid[0], "whoever runs in fish slides");
            seat(ship, ana, new Vec3(0, 6, 7));
        });
        helper.runAfterDelay(222, () -> {
            ana.setSprinting(false);
            helper.assertTrue(Math.abs(ana.getAttributeValue(walk) - free) < 1e-6, "out of the pen she walks as before: " + ana.getAttributeValue(walk));
            ship.discard();
            helper.succeed();
        });
    }

    /** From the boxes to the tank by the boxful; without the freezer it gets warm and the fish rot, until the ice is off. */
    private static void cooler(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ShipEntity ship = tank(helper, level, 18, 9);
        ServerPlayer ana = sailor(helper);
        ShipShape shape = ShipShape.get();
        BlockPos freezer = shape.part("freezer");
        var cooler = ship.cooler();
        // Into every part of the pen, from inside and over the boards
        for (int i = 0; i < 3; i++) {
            var middle = ShipModel.boxAt(i);
            Vec3 at = new Vec3(middle.x(), 6, middle.z());
            for (Vec3 feet : new Vec3[] {at.add(0, 0, 0.8), at.add(-2.05, 0, 0)}) {
                Vec3 eye = feet.add(0, 1.62, 0);
                BlockPos hit = dev.brunodev.ships.Cooler.aim(eye, eye.add(at.subtract(eye).normalize().scale(4.5)));
                helper.assertTrue(dev.brunodev.ships.Cooler.pile(i).equals(hit), "should reach pile " + i + " from " + feet + ", got " + hit);
            }
        }
        reach(helper, new Vec3(-0.6, 6, 1.55), new Vec3(-1.4, 6.7, 1.55), "rake");
        reach(helper, new Vec3(0, 3.5, 9.3), new Vec3(-1.3, 4.6, 9.3), "freezer");
        int[] had = new int[1];
        helper.runAfterDelay(5, () -> {
            cooler.pour(level, ship, 24, false);
            helper.assertTrue(cooler.status().box(0) == 12 && cooler.status().box(1) == 7 && cooler.status().box(2) == 5 && fishOnDeck(ship, level) == 0, "it spreads over the pen: " + cooler.status());
            cooler.pour(level, ship, 100, false);
            helper.assertValueEqual(cooler.status().onDeck(), 120, "a full pen");
            helper.assertValueEqual(fishOnDeck(ship, level), 4, "fish that had no room");
            while (cooler.steal(level.getRandom()));
            cooler.pour(level, ship, 24, false);
            seat(ship, ana, new Vec3(-3.3, 6, 2));
            ana.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            dev.brunodev.ships.Contract.give(ana, 10);
            ship.use(ana, dev.brunodev.ships.Cooler.pile(0), true);
            helper.assertTrue(cooler.status().box(0) == 22 && ana.getMainHandItem().isEmpty(), "a box can be emptied there: " + cooler.status());
            dev.brunodev.ships.Contract.give(ana, 10);
            seat(ship, ana, new Vec3(0, 1, 6.6));
            ship.use(ana, ShipShape.CRATE, true);
            ship.use(ana, ShipShape.CRATE, true);
            helper.assertTrue(ship.cargo() == 10 && ana.getMainHandItem().isEmpty(), "in the tank, cargo " + ship.cargo());
            ship.use(ana, ShipShape.CRATE, true);
            helper.assertTrue(!ship.fish().status().lid(), "closed");
            ship.stow(90);
        });
        helper.runAfterDelay(300, () -> {
            helper.assertTrue(ship.cargo() == 100 && cooler.status().degrees() == -18, "frozen fish keep: " + ship.cargo() + ", " + cooler.status());
            cooler.freeze(level, ship);
        });
        helper.runAfterDelay(500, () -> {
            helper.assertTrue(cooler.status().degrees() > -18, "it should get warmer: " + cooler.status());
            cooler.setDegrees(14);
            cooler.setAge(3600);
        });
        helper.runAfterDelay(900, () -> {
            had[0] = ship.cargo();
            AutoTest.LOG.info("[COOLER] {} left of 100, {}", ship.cargo(), cooler.status());
            helper.assertTrue(ship.cargo() < 100 && ship.cargo() > 90, "some should rot, not all at once: " + ship.cargo());
            helper.assertTrue(cooler.status().onDeck() < 34 && cooler.status().isStale(0), "in the pen too: " + cooler.status());
            seat(ship, ana, new Vec3(0, 3.5, 9.3));
        });
        for (int t = 901; t < 1000; t += 5) helper.runAfterDelay(t, () -> ship.use(ana, freezer, false));
        helper.runAfterDelay(1000, () -> {
            helper.assertTrue(!cooler.isFrozen(), "the ice should be off: " + cooler.status());
            cooler.setDegrees(-1);
            had[0] = ship.cargo();
        });
        helper.runAfterDelay(1200, () -> {
            helper.assertValueEqual(ship.cargo(), had[0], "fish in the cold tank");
            helper.assertTrue(cooler.status().degrees() < -1, "it should cool again: " + cooler.status());
            // No electricity, no cold
            float before = cooler.status().degrees();
            ship.machinery().breakDown(level, ship, dev.brunodev.ships.Machinery.ELECTRICITY);
            had[0] = (int) before;
        });
        helper.runAfterDelay(1450, () -> {
            helper.assertTrue(cooler.status().degrees() > had[0], "without electricity it should get warmer: " + cooler.status());
            ship.discard();
            helper.succeed();
        });
    }

    /** Whoever stands in the coil goes down with the anchor until a diver frees them; the brake helps in time; the net brings its victim back up. */
    private static void snare(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ShipEntity ship = tank(helper, level, 18, 19);
        ServerPlayer ana = sailor(helper), bia = sailor(helper), caio = sailor(helper);
        BlockPos windlass = ShipShape.get().part("windlass"), latch = ShipShape.get().part("latch"), foot = dev.brunodev.ships.Snare.FOOT;
        Vec3 chain = new Vec3(-1.9, 8, 26), rope = dev.brunodev.ships.Snare.ROPE_COIL;
        var snare = ship.snare();
        for (Vec3 v : java.util.List.of(chain, rope)) helper.assertTrue(free(ShipShape.get(), v), "one should be able to stand in the coil at " + v);
        helper.runAfterDelay(5, () -> {
            seat(ship, ana, new Vec3(0, 8, 23.2));
            seat(ship, bia, chain);
            seat(ship, caio, new Vec3(2, 8, 26));   // the other coil: its anchor stays up
            bia.setShiftKeyDown(true);   // no use
            ship.use(ana, windlass, true);
        });
        helper.runAfterDelay(12, () -> {
            helper.assertTrue(snare.has(bia.getId()) && ship.isDown(bia.getId()) && !snare.has(ana.getId()) && !snare.has(caio.getId()), "only who stands in it: " + snare.status());
            ship.seat(bia, chain, true);
        });
        helper.runAfterDelay(110, () -> AutoTest.LOG.info("[SNARE] after the fall {}, chain {}", snare.status(), ship.anchor().status()));
        helper.runAfterDelay(200, () -> {
            helper.assertTrue(snare.has(bia.getId()) && ship.isDown(bia.getId()), "still caught");
            // It stopped running before it had her over the side
            Vec3 l = ship.riders().get(bia.getId()).local;
            AutoTest.LOG.info("[SNARE] {} at {}", snare.status(), l);
            helper.assertTrue(l.y < -3 && l.x < -3, "she should hang below the bow, is at " + l);
            bia.baseTick();
            helper.assertTrue(bia.isUnderWater(), "and need air");
            ship.unseat(caio);
            caio.setPos(ship.pose().toWorld(l.add(-2, 1, 0)));
        });
        for (int t = 205; t < 250; t += 5) helper.runAfterDelay(t, () -> {
            if (snare.has(bia.getId())) new dev.brunodev.ships.net.ShipUse(ship.getId(), foot, false).handle(caio);
        });
        helper.runAfterDelay(255, () -> {
            helper.assertTrue(!snare.has(bia.getId()) && !ship.isDown(bia.getId()) && !ship.riders().containsKey(bia.getId()), "a diver should free her: " + snare.status());
            ship.anchor().renew();
            seat(ship, bia, chain);
            ship.use(ana, windlass, true);
        });
        // The brake: she stays on the deck, and gets loose by herself, slowly
        helper.runAfterDelay(262, () -> ship.use(ana, windlass, true));
        for (int t = 265; t < 660; t += 5) helper.runAfterDelay(t, () -> {
            if (snare.has(bia.getId())) new dev.brunodev.ships.net.ShipUse(ship.getId(), foot, false).handle(bia);
        });
        helper.runAfterDelay(300, () -> helper.assertTrue(snare.has(bia.getId()) && ship.riders().get(bia.getId()).local.y > 7.9, "the brake should keep her aboard: " + snare.status()));
        helper.runAfterDelay(660, () -> {
            helper.assertTrue(!snare.has(bia.getId()) && ship.riders().containsKey(bia.getId()) && ship.riders().get(bia.getId()).local.y > 7.9, "she should be free on the deck: " + snare.status());
            ship.anchor().renew();
            seat(ship, ana, new Vec3(-4.7, 6, 7));
            seat(ship, caio, new Vec3(3.4, 6, 3));
            seat(ship, bia, rope);
            ship.use(caio, ShipShape.WINCH, true);
        });
        for (int t = 660; t < 1300; t += 5) {
            int tick = t;
            helper.runAfterDelay(t, () -> {
                ship.use(caio, ShipShape.WINCH, false);
                if (tick < 800) ship.use(ana, latch, false);
            });
        }
        helper.runAfterDelay(800, () -> {
            helper.assertTrue(snare.has(bia.getId()) && ship.riders().get(bia.getId()).local.y < 3 && ship.riders().get(bia.getId()).local.x < -7, "the rope should have her in the water: " + snare.status());
            ship.net().rig(ship.net().line(), 0);   // haul in
        });
        helper.runAfterDelay(1300, () -> {
            AutoTest.LOG.info("[SNARE] hauled in, line {}, {}", ship.net().line(), ship.riders().get(bia.getId()) == null ? null : ship.riders().get(bia.getId()).local);
            helper.assertTrue(!snare.has(bia.getId()) && ship.riders().containsKey(bia.getId()) && ship.riders().get(bia.getId()).local.y > 5.9, "the net should bring her back aboard: " + snare.status());
            ship.discard();
            helper.succeed();
        });
    }

    /** Let go it holds the ship, bow to the tide; hauled in, two are faster than one, the ship drifts again; at full speed the chain breaks. */
    private static void anchor(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ShipEntity ship = tank(helper, level, 34, 19);
        ServerPlayer ana = sailor(helper), bia = sailor(helper);
        BlockPos windlass = ShipShape.get().part("windlass");
        var anchor = ship.anchor();
        double[] was = new double[4];
        Vec3[] at = new Vec3[2];
        ship.setPos(ship.getX(), ship.getY(), ship.getZ() + 20);
        helper.runAfterDelay(5, () -> {
            seat(ship, ana, new Vec3(0, 8, 23.2));
            seat(ship, bia, new Vec3(1.4, 8, 23.3));
            ship.tides().calm = false;
            ship.tides().turn(-65);
            ship.setSea(0.6f);
            ship.use(ana, windlass, true);
        });
        // The button stays down a little longer: that must not pull it up again
        for (int t = 10; t < 60; t += 5) helper.runAfterDelay(t, () -> ship.use(ana, windlass, false));
        helper.runAfterDelay(100, () -> {
            helper.assertTrue(anchor.holds(), "it should lie on the bottom: " + anchor.status());
            at[0] = anchor.status().at();
            helper.assertTrue(Math.abs(at[0].y - helper.absolutePos(BlockPos.ZERO).getY() - 1) < 0.01, "on the bottom, not at " + at[0]);
            was[0] = anchor.status().chain();
        });
        helper.runAfterDelay(1300, () -> at[1] = ship.position());
        helper.runAfterDelay(1500, () -> {
            var now = anchor.status();
            Vec3 bow = ship.pose().toWorld(dev.brunodev.ships.Anchor.HAWSE);
            double far = bow.subtract(at[0]).horizontalDistance(), moved = ship.position().distanceTo(at[1]);
            AutoTest.LOG.info("[ANCHOR] {} the bow is {} away, moved {} in 200 ticks, yaw {}, drift {}, flow {}", now, far, moved, ship.getYRot(), ship.drift(), ship.flow());
            helper.assertTrue(now.at().equals(at[0]) && now.chain() == was[0] && now.taut(), "it should hold: " + now);
            helper.assertTrue(far < now.chain() && moved < 3, "the ship got away: " + far + ", moved " + moved);
            helper.assertTrue(ship.getYRot() > 10, "the bow should turn into the tide: " + ship.getYRot());
            helper.assertTrue(ship.flow() > 0.03, "the tide runs through the net");
            for (ServerPlayer p : java.util.List.of(ana, bia)) p.setShiftKeyDown(true);   // a wave would take their hands off it
            ship.use(ana, windlass, true);
        });
        for (int t = 1505; t < 1700; t += 5) {
            int tick = t;
            helper.runAfterDelay(t, () -> {
                ship.use(ana, windlass, false);
                if (tick >= 1600) ship.use(bia, windlass, false);
                if (tick == 1600) was[1] = anchor.status().chain();
            });
        }
        helper.runAfterDelay(1700, () -> {
            double one = was[0] - was[1], two = was[1] - anchor.status().chain();
            AutoTest.LOG.info("[ANCHOR] one hauls {} in 100 ticks, two {}", one, two);
            helper.assertTrue(one > 4 && two > one * 1.5, "two should be faster: " + one + " and " + two);
            anchor.renew();
            ship.tides().calm = true;
            ship.setPos(ship.getX(), ship.getY(), helper.absolutePos(BlockPos.ZERO).getZ() - 45);
            ship.setYRot(0);
            ship.setSea(0);
        });
        helper.runAfterDelay(1710, () -> {
            helper.assertTrue(anchor.status().chain() == 0 && !anchor.holds(), "up again");
            for (ServerPlayer p : java.util.List.of(ana, bia)) p.setShiftKeyDown(false);
            seat(ship, ana, new Vec3(0, 8, 23.2));
            seat(ship, bia, new Vec3(-2, 6, 4));
            ship.steer(3, 0);
        });
        helper.runAfterDelay(1800, () -> {
            helper.assertTrue(ship.speed() > 0.28, "too slow to break anything: " + ship.speed());
            ship.use(ana, windlass, true);
        });
        boolean[] down = new boolean[2];
        for (int t = 1801; t < 1920; t++) helper.runAfterDelay(t, () -> {
            down[0] |= ship.isDown(ana.getId());
            down[1] |= ship.isDown(bia.getId());
        });
        helper.runAfterDelay(1920, () -> {
            AutoTest.LOG.info("[ANCHOR] after the jerk {} at speed {}", anchor.status(), ship.speed());
            helper.assertTrue(anchor.status().chain() == 0 && down[0] && down[1], "the chain should break and throw everybody down: " + anchor.status() + java.util.Arrays.toString(down));
            // The other one, in a storm: it drags, or breaks
            ship.steer(0, 0);
            ship.tides().calm = false;
            ship.tides().turn(-90);
            ship.setSea(1);
            anchor.click(level, ship, null);
            at[0] = null;
        });
        boolean[] dragged = new boolean[1];
        for (int t = 1921; t < 2800; t++) helper.runAfterDelay(t, () -> {
            var now = anchor.status();
            if (at[0] == null) at[0] = now.at();
            dragged[0] |= now.dragging() && now.at().distanceTo(at[0]) > 3;
        });
        helper.runAfterDelay(2800, () -> {
            AutoTest.LOG.info("[ANCHOR] storm: dragged {}, from {} to {}", dragged[0], at[0], anchor.status());
            helper.assertTrue(at[0] != null && (dragged[0] || !anchor.holds()), "no anchor holds in a storm");
            ship.discard();
            helper.succeed();
        });
    }

    /** Whoever rolls knocks over who is in the way, even crouched or at the helm, but not through walls; and hands let go of what they hold. */
    private static void bowling(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ShipEntity ship = tank(helper, level, 18, 9);
        ServerPlayer roller = helper.makeMockServerPlayerInLevel(), pin = helper.makeMockServerPlayerInLevel(), aside = helper.makeMockServerPlayerInLevel(),
            captain = helper.makeMockServerPlayerInLevel(), hidden = helper.makeMockServerPlayerInLevel();
        for (ServerPlayer p : java.util.List.of(roller, pin, aside, captain, hidden)) {
            p.setGameMode(GameType.SURVIVAL);
            p.setShiftKeyDown(p != roller);
        }
        Vec3[] wall = thinWall();
        int[] pinned = new int[1];
        helper.runAfterDelay(5, () -> {
            seat(ship, roller, new Vec3(-2, 6, -2));
            seat(ship, pin, new Vec3(-1.6, 6, 1));
            seat(ship, aside, new Vec3(1, 6, 0));
            seat(ship, captain, new Vec3(0, 11, -15));
            seat(ship, hidden, wall[1]);
            ship.toggleHelm(captain);
            roller.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(Items.DIAMOND, 5));
            roller.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND, new ItemStack(Items.EMERALD, 3));
            pin.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(Items.GOLD_INGOT, 7));
            aside.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_INGOT, 2));
            ship.bigWave();
        });
        int[] since = new int[1];
        for (int t = 6; t < 120; t++) {
            helper.runAfterDelay(t, () -> {
                if (!ship.isDown(roller.getId())) return;
                int n = since[0]++;
                if (n == 0) {
                    helper.assertTrue(roller.getMainHandItem().isEmpty() && roller.getOffhandItem().isEmpty(), "hands should be empty");
                    helper.assertTrue(!ship.isDown(pin.getId()) && ship.helmsman() == captain.getId(), "nobody was hit yet");
                } else if (n <= 15) {
                    ship.seat(roller, new Vec3(-2, 6, -2 + n * 0.25), true);
                    if (pinned[0] == 0 && ship.isDown(pin.getId())) pinned[0] = n;
                } else if (n == 16) {
                    helper.assertTrue(pinned[0] > 0, "who crouches in the way should be knocked over");
                    helper.assertTrue(pin.getMainHandItem().isEmpty(), "and let go of what they hold");
                    seat(ship, roller, wall[0].add(wall[0].subtract(wall[1]).normalize().scale(0.1)));
                } else if (n == 18) {
                    ship.seat(roller, wall[0], true);
                } else if (n == 20) {
                    helper.assertTrue(!ship.isDown(hidden.getId()), "not through a wall");
                    seat(ship, roller, new Vec3(-1.6, 11, -15));
                } else if (n > 21 && n < 27) {
                    ship.seat(roller, new Vec3(-1.6 + (n - 21) * 0.2, 11, -15), true);
                } else if (n == 28) {
                    helper.assertTrue(ship.isDown(captain.getId()) && ship.helmsman() == -1, "the captain should be off the helm");
                }
            });
        }
        helper.runAfterDelay(300, () -> {
            helper.assertTrue(since[0] > 28, "the roller was down for too short: " + since[0]);
            helper.assertTrue(!ship.isDown(aside.getId()) && aside.getMainHandItem().getCount() == 2, "who is out of the way keeps standing");
            helper.assertTrue(!ship.isDown(pin.getId()) && !ship.isDown(captain.getId()), "everybody should be up again");
            // Nobody is left with less than before: it all lies on the deck, or was picked up again
            for (var what : java.util.Map.of(Items.DIAMOND, 5, Items.EMERALD, 3, Items.GOLD_INGOT, 7).entrySet()) {
                int n = 0;
                for (Entity e : level.getEntities(ship, ship.getBoundingBox())) if (e instanceof ItemEntity item && item.getItem().is(what.getKey()) && ship.pose().toLocal(e.position()).y > 5) n += item.getItem().getCount();
                for (ServerPlayer p : java.util.List.of(roller, pin, aside, captain, hidden)) n += p.getInventory().countItem(what.getKey());
                helper.assertTrue(n == what.getValue(), n + " of " + what.getValue() + " " + what.getKey() + " still aboard");
            }
            ship.discard();
            helper.succeed();
        });
    }

    /** Two places to stand, close enough to touch, with a wall in between. */
    private static Vec3[] thinWall() {
        ShipShape shape = ShipShape.get();
        for (double y : new double[] {6, 3.5, 1, 8.5}) for (double z = -24; z < 24; z += 0.1) for (double x = -5; x < 5; x += 0.1) for (int d = 0; d < 2; d++) {
            Vec3 a = new Vec3(x, y, z), b = a.add(d == 0 ? 0.88 : 0, 0, d == 0 ? 0 : 0.88);
            if (free(shape, a) && free(shape, b) && shape.clear(a.add(0, 0.6, 0), b.add(0, 0.6, 0)) < 1) return new Vec3[] {a, b};
        }
        throw new IllegalStateException("no thin wall aboard");
    }

    private static boolean free(ShipShape shape, Vec3 feet) {
        return !shape.overlaps(new net.minecraft.world.phys.AABB(feet.x - 0.3, feet.y, feet.z - 0.3, feet.x + 0.3, feet.y + 1.8, feet.z + 0.3));
    }

    /** Bodies thrown around in every corner of the ship stay whole, out of the walls, and end up lying down. */
    private static void limp(GameTestHelper helper) {
        var solids = ShipShape.get().model().solids;
        double[][] spots = {{-2, 6, 0}, {3, 6, 5}, {-5.5, 6, 3}, {0, 6, -13}, {1.1, 6, -14.5}, {0, 6, -20}, {-2, 11, -16.4}, {0, 8.5, -15}, {0, 1, -16}, {0, 3.5, -7}, {0, 1, 5}, {0, 8, 22}, {3.45, 5, -18.5}};
        for (int i = 0; i < spots.length * 8; i++) {
            double[] feet = spots[i % spots.length];
            double a = i * 0.7;
            var body = new dev.brunodev.ships.Ragdoll(solids, feet, i * 77, new double[] {Math.sin(a) * 0.35, 0.25, Math.cos(a) * 0.35}, i);
            for (int t = 0; t < 120; t++) {
                Vec3 down = dev.brunodev.ships.Tilt.at(new dev.brunodev.ships.ShipPose(0, 0, 0, 0), t, 1, 0, t < 60 ? 0.7f : 0, Tilt.Swell.NONE).down();
                body.tick(solids, feet, 0, new double[] {down.x, down.y, down.z});
                helper.assertTrue(!body.stuck(solids), "body inside a wall at " + java.util.Arrays.toString(feet) + ", tick " + t);
            }
            helper.assertTrue(body.stretch() < 1.35, "body torn apart at " + java.util.Arrays.toString(feet) + ": " + body.stretch());
            for (var part : body.parts(1)) helper.assertTrue(part.pivot().isFinite() && part.turn().isFinite(), "body without a place");
        }
    }

    /** Whoever the worst wave throws goes over the bulwark, from anywhere on the open deck, and the limp body goes with them. */
    private static void thrown(GameTestHelper helper, ShipEntity ship, Villager legs) {
        var solids = ShipShape.get().model().solids;
        for (double force : new double[] {0.5, 1.1}) for (double x : new double[] {-5, -3, 0, 2.5, 5}) for (int side = -1; side <= 1; side += 2) {
            Vec3 at = new Vec3(x, 6, 13);
            if (!free(ShipShape.get(), at)) continue;
            legs.setPos(ship.pose().toWorld(at));
            legs.setOnGround(true);
            var fall = new dev.brunodev.ships.net.ShipSync.Fall(0, (float) force * side, 0, -1);
            var flight = new dev.brunodev.ships.Flight(fall.x(), fall.z());
            var body = new dev.brunodev.ships.Ragdoll(solids, new double[] {at.x, at.y, at.z}, 0, new double[] {fall.x(), fall.lift(), fall.z()}, 1);
            double up = fall.lift(), apart = 0;
            Vec3 l = at;
            for (int t = 0; t < 60 && l.y > ShipShape.DRAFT; t++) {
                Vec3 way = flight.over() ? Vec3.ZERO : ship.pose().rotate(flight.step(legs.onGround() && t > 0));
                legs.move(net.minecraft.world.entity.MoverType.SELF, new Vec3(way.x, up, way.z));
                up = legs.onGround() ? -0.08 : (up - 0.08) * 0.98;
                l = ship.pose().toLocal(legs.position());
                body.tick(solids, new double[] {l.x, l.y, l.z}, 0, new double[] {0, -1, 0});
                var middle = body.center(1);
                apart = Math.max(apart, Math.hypot(middle.x - l.x, middle.z - l.z));
                helper.assertTrue(!body.stuck(solids), "body inside a wall at " + l);
            }
            AutoTest.LOG.info("[FLIGHT] force {} from {} to {}, body off by {}, torn {}", force * side, x, l, apart, body.stretch());
            // Right across the deck there are things in the way
            helper.assertTrue(force < 1 || side * x < -3.5 || Math.abs(l.x) > ShipModel.WIDTH + 1.4, "the bulwark stopped them: " + x + " to " + l);
            helper.assertTrue(apart < 1.5, "the body was left behind: " + apart);
        }
    }

    private static int fishOnDeck(ShipEntity ship, ServerLevel level) {
        int n = 0;
        for (Entity e : level.getEntities(ship, ship.getBoundingBox())) {
            if (!(e instanceof ItemEntity item)) continue;
            Vec3 l = ship.pose().toLocal(e.position());
            if (Math.abs(l.x) < ShipModel.halfWidth(l.z, 6) && l.y > 5.9) n += item.getItem().getCount();
        }
        return n;
    }

    /** Someone with vanilla legs walks all over the ship: ladders, every room, stairs, doors, helm, forecastle. And stays dry. */
    private static void walk(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ShipEntity ship = tank(helper, level, 18, 7);
        BlockPos weed = BlockPos.containing(ship.pose().toWorld(new Vec3(0, 2.5, -7)));
        level.setBlock(weed, Blocks.KELP.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setGameMode(GameType.SURVIVAL);
        ItemEntity[] dropped = new ItemEntity[1];
        helper.runAfterDelay(15, () -> {
            helper.assertTrue(level.getBlockState(weed).is(Blocks.WATER), "the hull should clear the kelp out of the rooms");
            Villager legs = new Villager(EntityTypes.VILLAGER, level);
            legs.setNoAi(true);
            thrown(helper, ship, legs);
            // Up both ladders
            for (int side = -1; side <= 1; side += 2) {
                Vec3 foot = new Vec3(side * (ShipModel.WIDTH + 0.45), 2, ShipModel.LADDER_Z);
                legs.setPos(ship.pose().toWorld(foot));
                for (int i = 0; i < 90 && ship.pose().toLocal(legs.position()).y < 6.05; i++) {
                    Vec3 l = ship.pose().toLocal(legs.position());
                    helper.assertTrue(ShipShape.get().isLadder(l), "should still be on the ladder at " + l);
                    legs.move(MoverType.SELF, ship.pose().rotate(new Vec3(-side * 0.1, 0.12, 0)));
                }
                go(helper, ship, legs, side * 5, 6, ShipModel.LADDER_Z);
            }
            // Through the house, out aft, and back in; every room off the passage
            path(helper, ship, legs, new double[][] {{5, 6, -9}, {1.4, 6, -8.8}, {0, 6, -9}, {0, 6, -25}, {0, 6, -13.8}, {-2.4, 6, -13.8}, {0, 6, -13.8}, {0, 6, -11.8}, {1.1, 6, -11.8}, {0, 6, -11.8}, {0, 6, -16.8}, {2.1, 6, -16.8}, {2.1, 6, -22.4}, {2.1, 6, -16.8},
                // Down to the passage over the engines, its rooms, then to the engines
                {3.45, 6, -16.8}, {3.45, 3.5, -21.9}, {0, 3.5, -21.9}, {0, 3.5, -13.5}, {2, 3.5, -14.3}, {0, 3.5, -13.5}, {0, 3.5, -11.6}, {-1.5, 3.5, -11.6}, {-1.5, 3.5, -14.3}, {-1.5, 3.5, -11.6}, {0, 3.5, -11.6},
                {0, 3.5, -17.2}, {-3.35, 3.5, -17.1}, {-3.35, 1, -22.3}, {0, 1, -22.3}, {0, 1, -11.2}, {3.1, 1, -11.2}, {3.1, 1, -19}, {3.1, 1, -11.2}, {0, 1, -11.2},
                // Water room, fish hold, up to the fish factory, between the switchboards
                {0, 1, -7}, {0, 1, 0}, {0, 1, 15.3}, {1.85, 1, 15.3}, {1.85, 3.5, 10.4}, {0, 3.5, 10.4}, {0, 3.5, -7}, {0, 3.5, -12}, {0, 3.5, 15.4}, {-1.85, 3.5, 15.4}, {-1.85, 6, 10.4},
                // Forecastle
                {0, 6, 10.4}, {0, 6, 16.8}, {1.95, 6, 17}, {1.95, 8, 20.8}, {0, 8, 21.4}, {0, 8, 23}});
            // Up through the cabins to the helm
            legs.setPos(ship.pose().toWorld(new Vec3(0, 6, -11.8)));
            path(helper, ship, legs, new double[][] {{0, 6, -16.7}, {-3.05, 6, -16.6}, {-3.05, 8.5, -21.6}, {0, 8.5, -21.8}, {0, 8.5, -20.3}, {1.5, 8.5, -20.3}, {0, 8.5, -20.3}, {0, 8.5, -15.2}, {-2, 8.5, -15.2}, {0, 8.5, -15.2}, {0, 8.5, -11.4}, {0, 8.5, -18.5},
                {2.45, 8.5, -18.5}, {2.45, 11, -14}, {1.2, 11, -14}, {1.2, 11, -15.4}, {-1.4, 11, -16.4}, {-3.85, 11, -16.4}, {-1.4, 11, -16.4}, {0, 11, -14.8}});
            Vec3 eye = ship.pose().toLocal(legs.position()).add(0, 1.62, 0);
            helper.assertTrue(ShipShape.HELM.equals(ShipShape.get().partAt(eye, eye.add(0, -1, 1.5))), "the helm should be within reach");
            // Outer stairs
            legs.setPos(ship.pose().toWorld(new Vec3(5.3, 6, -10)));
            path(helper, ship, legs, new double[][] {{2.2, 8.5, -10}, {2.2, 8.5, -11.2}, {0, 8.5, -11.2}, {0, 8.5, -14}});
            // From the bridge down to the cabin deck and up again, without going inside
            legs.setPos(ship.pose().toWorld(new Vec3(-3.85, 11, -16.4)));
            path(helper, ship, legs, new double[][] {{-3.85, 11, -12}, {-3.8, 11, -11.08}, {-0.4, 8.5, -11.08}, {2.2, 8.5, -11.2}, {-0.4, 8.5, -11.08}, {-3.8, 11, -11.08}, {-3.85, 11, -16.4}});
            eye = new Vec3(3.6, 7.62, 3);
            helper.assertTrue(ShipShape.WINCH.equals(ShipShape.get().partAt(eye, new Vec3(2, 6.8, 3))), "the winch should be within reach");
            eye = new Vec3(0, 2.62, 6.6);
            helper.assertTrue(ShipShape.CRATE.equals(ShipShape.get().partAt(eye, new Vec3(1.3, 1.9, 6.6))), "the tank should be within reach");
            // Bulwarks hold: nobody walks overboard, except through the opening of the net
            legs.setPos(ship.pose().toWorld(new Vec3(4, 6, 5)));
            for (int i = 0; i < 40; i++) legs.move(MoverType.SELF, ship.pose().rotate(new Vec3(0.15, -0.1, 0)));
            helper.assertTrue(ship.pose().toLocal(legs.position()).x < 5.8, "the bulwark should stop people");
            legs.setPos(ship.pose().toWorld(new Vec3(-4, 6, 3)));
            for (int i = 0; i < 40; i++) legs.move(MoverType.SELF, ship.pose().rotate(new Vec3(-0.15, -0.1, 0)));
            helper.assertTrue(ship.pose().toLocal(legs.position()).x < -6.3, "the net opening should be open");
            // Below the waterline, but dry; the same depth outside is wet
            for (Vec3 room : new Vec3[] {new Vec3(0, 1, -16), new Vec3(0, 1, -7), new Vec3(0, 1, 6)}) {
                seat(ship, player, room);
                player.baseTick();
                helper.assertTrue(!player.isInWater() && !player.isUnderWater(), "should be dry at " + room);
            }
            ship.unseat(player);
            player.setPos(ship.pose().toWorld(new Vec3(9, 1, -7)));
            player.baseTick();
            helper.assertTrue(player.isInWater(), "outside the hull it should be wet");
            Vec3 at = ship.pose().toWorld(new Vec3(0, 2, 6));
            level.addFreshEntity(dropped[0] = new ItemEntity(level, at.x, at.y, at.z, new ItemStack(Items.COD), 0, 0, 0));
            ship.steer(3, 0);
        });
        helper.runAfterDelay(80, () -> {
            Vec3 l = ship.pose().toLocal(dropped[0].position());
            helper.assertTrue(l.distanceTo(new Vec3(0, 1, 6)) < 1.5, "what is dropped in the hold should lie there and come along, is at " + l);
            ship.discard();
            helper.succeed();
        });
    }

    private static ServerPlayer sailor(GameTestHelper helper) {
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setGameMode(GameType.SURVIVAL);
        return player;
    }

    private static void look(ShipEntity ship, ServerPlayer player, Vec3 at) {
        player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, ship.pose().toWorld(at));
    }

    /** Who runs over a wet floor slides into something, who walks does not; the mop cleans it. A fish slaps, a queue falls like dominoes. */
    private static void slippery(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ShipEntity ship = tank(helper, level, 18, 9);
        ServerPlayer runner = sailor(helper), walker = sailor(helper), mate = sailor(helper), cleaner = sailor(helper);
        double[] z = {-4, -4};
        int[] seen = new int[2];
        helper.runAfterDelay(5, () -> {
            ship.slick().spill(new Vec3(-2, 6.4, -2), 1.6, Slick.WATER);
            helper.assertTrue(ship.slick().spots().size() == 1 && Math.abs(ship.slick().spots().getFirst().at().y - 6) < 0.05, "water should lie on the deck: " + ship.slick().spots());
            ship.slick().spill(new Vec3(-2, 6.4, -1.8), 0.5, Slick.WATER);
            helper.assertTrue(ship.slick().spots().size() == 1, "one puddle, not two");
            runner.setSprinting(true);
            seat(ship, runner, new Vec3(-2, 6, z[0]));
            seat(ship, walker, new Vec3(-1.7, 6, z[1]));
        });
        for (int t = 6; t < 70; t++) helper.runAfterDelay(t, () -> {
            boolean slides = ship.slick().isSliding(runner.getId());
            if (slides) seen[0]++;
            if (ship.isDown(runner.getId())) {
                seen[1]++;
                return;
            }
            // Something is in the way at 1
            z[0] = Math.min(1, z[0] + (slides ? Slick.SPEED : 0.25));
            ship.seat(runner, new Vec3(-2, 6, z[0]), true);
            // Well behind, or the runner would take them along
            if (z[0] < 1) return;
            z[1] = Math.min(0, z[1] + 0.2);
            ship.seat(walker, new Vec3(-1.7, 6, z[1]), true);
            helper.assertTrue(!ship.slick().isSliding(walker.getId()), "who walks does not slip");
        });
        helper.runAfterDelay(71, () -> {
            helper.assertTrue(seen[0] > 5 && seen[1] > 0, "should slide and then crash, slid " + seen[0] + ", down " + seen[1]);
            helper.assertTrue(!ship.isDown(walker.getId()), "the walker is fine");
        });
        // Again, into somebody
        helper.runAfterDelay(200, () -> {
            helper.assertTrue(!ship.isDown(runner.getId()), "should be up again");
            seat(ship, runner, new Vec3(-2, 6, z[0] = -4));
            ship.unseat(walker);
            seat(ship, mate, new Vec3(-2, 6, 0.6));
        });
        for (int t = 201; t < 230; t++) helper.runAfterDelay(t, () -> {
            if (!ship.isDown(runner.getId())) ship.seat(runner, new Vec3(-2, 6, z[0] += ship.slick().isSliding(runner.getId()) ? Slick.SPEED : 0.25), true);
        });
        helper.runAfterDelay(231, () -> {
            helper.assertTrue(ship.isDown(runner.getId()) && ship.isDown(mate.getId()), "both should be down");
            seat(ship, cleaner, new Vec3(-2, 6, -3.4));
            look(ship, cleaner, new Vec3(-2, 6, -2));
            ship.use(cleaner, Slick.SPOT, true);
            helper.assertTrue(ship.slick().spots().getFirst().size() > 1.4, "without a mop nothing happens");
            cleaner.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(ShipsMod.MOP.get()));
            int strokes = 0;
            while (!ship.slick().spots().isEmpty() && strokes < 50) {
                ship.use(cleaner, Slick.SPOT, false);
                strokes++;
            }
            helper.assertTrue(strokes > 5 && strokes < 15, "should take a while to mop up, took " + strokes);
        });
        helper.runAfterDelay(380, () -> {
            // The slap
            Vec3 at = ship.pose().toWorld(new Vec3(-2, 6.2, -3));
            ItemEntity cod = new ItemEntity(level, at.x, at.y, at.z, new ItemStack(Items.COD), 0, 0, 0);
            level.addFreshEntity(cod);
            cleaner.setDeltaMovement(Vec3.ZERO);
            Catch.slap(level, ship, cleaner, cod);
            helper.assertTrue(cod.isAlive() && cod.hasPickUpDelay() && cod.getDeltaMovement().y > 0.2 && cleaner.getDeltaMovement().horizontalDistance() > 0.2, "that should have hurt");
            cod.discard();
            // A queue, and somebody beside it
            seat(ship, runner, new Vec3(-2, 6, -4));
            seat(ship, walker, new Vec3(-2, 6, -2.8));
            seat(ship, mate, new Vec3(-2, 6, -1.6));
            seat(ship, cleaner, new Vec3(1, 6, -2.8));
            ship.topple(level, runner, new Vec3(0, 0, 1));
            helper.assertTrue(ship.isDown(runner.getId()) && ship.isDown(walker.getId()) && ship.isDown(mate.getId()), "the whole queue should fall");
            helper.assertTrue(!ship.isDown(cleaner.getId()), "but nobody else");
            ship.discard();
            helper.succeed();
        });
    }

    /** From fish to stew to charcoal; the pan slides unless held; bad food comes back up over whoever is in front. */
    private static void galley(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ShipEntity ship = tank(helper, level, 18, 9);
        ServerPlayer cook = sailor(helper), victim = sailor(helper);
        BlockPos stove = ShipShape.get().part("stove");
        Galley galley = ship.galley();
        double[] far = new double[1];
        helper.runAfterDelay(5, () -> {
            helper.assertTrue(stove != null, "there should be a stove");
            seat(ship, cook, new Vec3(-2.6, 6, -14.2));
            cook.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(Items.COD, 3));
            ship.use(cook, stove, true);
            ship.use(cook, stove, true);
            helper.assertTrue(galley.status().fish() == 2 && cook.getMainHandItem().getCount() == 1, "two fish in the pan: " + galley.status());
            cook.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        });
        helper.runAfterDelay(125, () -> {
            helper.assertTrue(galley.status().cook() >= 15 && galley.status().cook() <= 25, "20% after six seconds: " + galley.status());
            galley.setCook(99.9f);
        });
        helper.runAfterDelay(130, () -> {
            ship.use(cook, stove, true);
            helper.assertTrue(cook.getInventory().contains(new ItemStack(ShipsMod.STEW.get())) && galley.status().fish() == 1, "should serve a stew");
            galley.setCook(199.9f);
        });
        helper.runAfterDelay(135, () -> {
            ship.use(cook, stove, true);
            helper.assertTrue(cook.getInventory().contains(new ItemStack(ShipsMod.BURNT_STEW.get())) && galley.status().fish() == 0, "and a burnt one");
            new ItemStack(ShipsMod.STEW.get()).finishUsingItem(level, cook);
            helper.assertTrue(cook.hasEffect(net.minecraft.world.effect.MobEffects.STRENGTH), "good food gives strength");
            // Rough sea, somebody cooks; crouched, or a wave might throw them down later on
            cook.setShiftKeyDown(true);
            cook.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(Items.COD));
            ship.use(cook, stove, true);
            ship.setSea(1);
        });
        helper.runAfterDelay(200, ship::callWave);   // whether the waves alone are enough depends on where the tank stands
        for (int t = 160; t < 700; t++) helper.runAfterDelay(t, () -> {
            Vec3 pan = galley.status().pan();
            far[0] = Math.max(far[0], galley.status().fallen() ? 9 : Math.abs(pan.z + 14.9));
            helper.assertTrue(pan.z > -15.5 && pan.z < -12.8, "off the counter: " + pan);
        });
        for (int t = 700; t < 820; t += 4) helper.runAfterDelay(t, () -> {
            if (!galley.status().fallen()) ship.use(cook, stove, false);
        });
        helper.runAfterDelay(820, () -> {
            helper.assertTrue(far[0] > 0.45, "the pan should slide off the flame, moved only " + far[0]);
            helper.assertTrue(galley.status().fallen() || Math.abs(galley.status().pan().z + 14.9) < 0.1, "held, it should be on the flame: " + galley.status());
            com.mojang.logging.LogUtils.getLogger().info("galley: the pan went {} far, {}", far[0], galley.status());
            galley.fall(level, ship);
            helper.assertTrue(galley.status().fallen() && ship.slick().spots().stream().anyMatch(s -> s.kind() == Slick.SLIME), "dinner on the floor");
            ship.use(cook, stove, true);
            helper.assertTrue(!galley.status().fallen() && galley.status().fish() == 0, "and the pan back on the stove");
            new ItemStack(ShipsMod.BURNT_STEW.get()).finishUsingItem(level, cook);
            helper.assertTrue(cook.hasEffect(net.minecraft.world.effect.MobEffects.NAUSEA), "burnt food makes sick");
            seat(ship, victim, new Vec3(-2.6, 6, -12.6));
            victim.setDeltaMovement(Vec3.ZERO);
            look(ship, cook, new Vec3(-2.6, 7.4, -12.6));
        });
        helper.runAfterDelay(960, () -> {
            helper.assertTrue(ship.slick().spots().stream().anyMatch(s -> s.kind() == Slick.VOMIT), "it should have come up by now");
            victim.setDeltaMovement(Vec3.ZERO);
            galley.vomit(level, ship, cook);
            helper.assertTrue(victim.getDeltaMovement().horizontalDistance() > 0.2, "all over whoever is in front");
            victim.setDeltaMovement(Vec3.ZERO);
            look(ship, cook, new Vec3(-1, 7.6, -14.2));
            galley.vomit(level, ship, cook);
            helper.assertTrue(victim.getDeltaMovement().length() < 0.01, "but not who is beside");
            ship.discard();
            helper.succeed();
        });
    }

    /** The door jams and only opens from outside; the bowl cures, and with a clogged filter it strikes back. */
    private static void toilet(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ShipEntity ship = tank(helper, level, 18, 9);
        ServerPlayer user = sailor(helper), friend = sailor(helper);
        BlockPos bowl = ShipShape.get().part("toilet");
        Toilet toilet = ship.toilet();
        helper.runAfterDelay(15, () -> {
            Villager legs = new Villager(EntityTypes.VILLAGER, level);
            legs.setNoAi(true);
            legs.setPos(ship.pose().toWorld(new Vec3(0, 6, -20)));
            path(helper, ship, legs, new double[][] {{0, 6, -22.25}, {-2, 6, -22.25}, {0, 6, -22.25}});
            seat(ship, user, new Vec3(-2.2, 6, -22.4));
            seat(ship, friend, new Vec3(0, 6, -22.25));
            toilet.close(level, ship, true);
            for (int i = 0; i < 30; i++) legs.move(MoverType.SELF, ship.pose().rotate(new Vec3(-0.1, 0, 0)));
            helper.assertTrue(ship.pose().toLocal(legs.position()).x > -0.7, "a shut door is a wall");
        });
        for (int t = 20; t < 120; t += 4) helper.runAfterDelay(t, () -> {
            ship.use(user, Toilet.DOOR, false);
            helper.assertTrue(!toilet.isOpen(), "it does not open from inside, with somebody to call");
        });
        for (int t = 130; t < 190; t += 4) helper.runAfterDelay(t, () -> {
            if (!toilet.isOpen()) ship.use(friend, Toilet.DOOR, false);
        });
        helper.runAfterDelay(191, () -> {
            helper.assertTrue(toilet.isOpen() && ship.isDown(friend.getId()), "a good pull opens it, and down they go");
            user.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.NAUSEA, 800));
            ship.use(user, bowl, true);
            helper.assertTrue(!user.hasEffect(net.minecraft.world.effect.MobEffects.NAUSEA) && !toilet.status().jet() && !ship.isDown(user.getId()), "that should help");
        });
        helper.runAfterDelay(330, () -> {
            helper.assertTrue(!ship.isDown(friend.getId()), "up again");
            seat(ship, friend, new Vec3(0, 6, -22.25));
            toilet.close(level, ship, false);
            ship.machinery().breakDown(level, ship, dev.brunodev.ships.Machinery.FILTERS + 1);
            ship.use(user, bowl, true);
            helper.assertTrue(toilet.status().jet() && toilet.isOpen() && ship.isDown(user.getId()) && ship.isDown(friend.getId()), "it should all come back: " + toilet.status());
            helper.assertTrue(ship.slick().spots().size() >= 2, "and wet the floor");
            // Alone, with patience
            ship.unseat(friend);
        });
        helper.runAfterDelay(450, () -> {
            helper.assertTrue(!toilet.status().jet(), "the jet should be over");
            seat(ship, user, new Vec3(-2.2, 6, -22.4));
            toilet.close(level, ship, true);
        });
        for (int t = 452; t < 590; t += 4) helper.runAfterDelay(t, () -> {
            if (!toilet.isOpen()) ship.use(user, Toilet.DOOR, false);
        });
        helper.runAfterDelay(592, () -> {
            helper.assertTrue(toilet.isOpen(), "nobody stays locked in for good");
            ship.discard();
            helper.succeed();
        });
    }

    /** It takes a fish from the deck, a tool out of a hand and a fish from the boxes, and gives up when hit, run into, or left alone. */
    private static void gull(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ShipEntity ship = tank(helper, level, 18, 9);
        ServerPlayer player = sailor(helper);
        int[] act = new int[1], since = new int[1];
        helper.runAfterDelay(5, () -> {
            seat(ship, player, new Vec3(0, 11, -15));
            Vec3 at = ship.pose().toWorld(new Vec3(-2, 6.2, -2));
            level.addFreshEntity(new ItemEntity(level, at.x, at.y, at.z, new ItemStack(Items.COD, 2), 0, 0, 0));
            ship.gull().come(level, ship);
        });
        for (int t = 6; t < 2990; t++) helper.runAfterDelay(t, () -> {
            if (act[0] > 3) return;
            if (since[0] == 700) helper.fail("stuck in act " + act[0] + ": " + ship.gull().status() + ", " + ship.riders().size() + " aboard, pen " + ship.cooler().status());
            Gull.Status gull = ship.gull().status();
            since[0]++;
            if (act[0] == 0 && !gull.held().isEmpty()) {
                helper.assertTrue(gull.held().is(Items.COD) && gull.held().getCount() == 1 && since[0] > 90, "one fish, and not without warning: " + since[0]);
                seat(ship, player, gull.at().add(0, 0, -1.6));
                look(ship, player, gull.at().add(0, 0.35, 0));
                ship.use(player, Catch.HIT, true);
                helper.assertTrue(ship.gull().status().held().isEmpty() && loose(ship, level, Items.COD) == 2, "a good blow gets it back");
                act[0] = 1;
            } else if (act[0] == 1 && gull.at() == null) {
                for (ItemEntity item : level.getEntitiesOfClass(ItemEntity.class, ship.getBoundingBox().inflate(40))) item.discard();
                seat(ship, player, new Vec3(-2, 6, -3));
                player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(ShipsMod.OIL_CAN.get()));
                ship.gull().come(level, ship);
                act[0] = 2;
                since[0] = 0;
            } else if (act[0] == 2) {
                if (gull.held().isEmpty()) {
                    since[0] = 0;
                    return;
                }
                helper.assertTrue(gull.held().is(ShipsMod.OIL_CAN.get()) && player.getMainHandItem().isEmpty(), "out of the hand");
                helper.assertTrue(gull.at().y > 5.9 && gull.at().y < 9 && Math.abs(gull.at().x) < 6 && gull.at().z > -10 && gull.at().z < 19, "it stays within reach: " + gull.at());
                if (since[0] < 200) return;
                seat(ship, player, new Vec3(gull.at().x, 6, gull.at().z));
                act[0] = 3;
                since[0] = 0;
            } else if (act[0] == 3) {
                if (since[0] == 3) {
                    helper.assertTrue(gull.held().isEmpty() && loose(ship, level, ShipsMod.OIL_CAN.get()) + player.getInventory().countItem(ShipsMod.OIL_CAN.get()) == 1, "whoever runs into it gets it back");
                    ship.unseat(player);
                    ship.cooler().pour(level, ship, 5, false);
                    seat(ship, player, new Vec3(0, 11, -15));
                    for (ItemEntity item : level.getEntitiesOfClass(ItemEntity.class, ship.getBoundingBox().inflate(40))) item.discard();
                }
                if (since[0] > 3 && gull.at() == null) ship.gull().come(level, ship);
                if (since[0] <= 3 || gull.held().isEmpty()) return;
                helper.assertTrue(ship.cooler().status().onDeck() == 4, "one fish less in the pen: " + ship.cooler().status());
                act[0] = 4;
                ship.discard();
                helper.succeed();
            }
        });
    }

    private static int loose(ShipEntity ship, ServerLevel level, net.minecraft.world.item.Item kind) {
        return level.getEntitiesOfClass(ItemEntity.class, ship.getBoundingBox().inflate(40)).stream().filter(e -> e.getItem().is(kind)).mapToInt(e -> e.getItem().getCount()).sum();
    }

    private static void path(GameTestHelper helper, ShipEntity ship, Entity legs, double[][] points) {
        for (double[] p : points) go(helper, ship, legs, p[0], p[1], p[2]);
    }

    private static void go(GameTestHelper helper, ShipEntity ship, Entity legs, double x, double y, double z) {
        Vec3 to = new Vec3(x, y, z), at = ship.pose().toLocal(legs.position());
        for (int i = 0; i < 700 && to.subtract(at).horizontalDistance() > 0.12; i++) {
            Vec3 way = to.subtract(at).multiply(1, 0, 1).normalize().scale(0.1);
            legs.move(MoverType.SELF, ship.pose().rotate(way).add(0, -0.2, 0));
            at = ship.pose().toLocal(legs.position());
        }
        helper.assertTrue(to.distanceTo(at) < 0.3, "should walk to " + to + ", stuck at " + at);
    }

    /** A ship in a long glass tank, w blocks to each side. */
    private static ShipEntity tank(GameTestHelper helper, ServerLevel level, int w, int depth) {
        BlockPos o = helper.absolutePos(BlockPos.ZERO);
        int l = 82;
        // Otherwise items away from the test's own chunk never tick
        for (int cx = -(w >> 4) - 1; cx <= (w >> 4) + 1; cx++) for (int cz = -6; cz <= 6; cz++) level.setChunkForced((o.getX() >> 4) + cx, (o.getZ() >> 4) + cz, true);
        // On a busy computer that can take longer than a whole test, and nothing in the tank would move
        BlockPos[] far = {o.offset(-w, 0, -l), o.offset(w, 0, -l), o.offset(-w, 0, l), o.offset(w, 0, l), o};
        long from = System.nanoTime();
        java.util.function.BooleanSupplier ready = () -> java.util.Arrays.stream(far).allMatch(level::isPositionEntityTicking);
        if (!ready.getAsBoolean()) {
            level.getServer().managedBlock(() -> ready.getAsBoolean() || System.nanoTime() - from > 20_000_000_000L);
            com.mojang.logging.LogUtils.getLogger().info("tank: waited {} ms for its chunks, ready {}", (System.nanoTime() - from) / 1_000_000, ready.getAsBoolean());
        }
        // Up to 20: the tank of an earlier test may have stood here
        for (BlockPos p : BlockPos.betweenClosed(o.offset(-w, 0, -l), o.offset(w, 24, l))) {
            boolean wall = p.getY() <= o.getY() + depth + 1 && (Math.abs(p.getX() - o.getX()) == w || Math.abs(p.getZ() - o.getZ()) == l || p.getY() == o.getY());
            Block block = wall ? Blocks.GLASS : p.getY() <= o.getY() + depth ? Blocks.WATER : Blocks.AIR;
            if (!level.getBlockState(p).is(block)) level.setBlock(p, block.defaultBlockState(), Block.UPDATE_CLIENTS);
        }
        // A wider and deeper one would spill over the wall into this
        for (int side = -1; side <= 1; side += 2) for (BlockPos p : BlockPos.betweenClosed(o.offset(side * (w + 1), depth + 1, -l), o.offset(side * 47, 24, l))) {
            if (Math.abs(p.getX() - o.getX()) > w && level.hasChunkAt(p) && !level.getFluidState(p).isEmpty()) level.setBlock(p, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
        }
        for (var keeper : level.getEntitiesOfClass(dev.brunodev.ships.Shopkeeper.class, new net.minecraft.world.phys.AABB(o).inflate(200))) keeper.discard();
        for (ShipEntity old : java.util.List.copyOf(Ships.in(level))) old.discard();   // left by a test that failed
        // Fish spilled by an earlier test in the same place
        for (ItemEntity item : level.getEntitiesOfClass(ItemEntity.class, new net.minecraft.world.phys.AABB(o).inflate(200))) item.discard();
        ShipEntity ship = new ShipEntity(ShipsMod.SHIP.get(), level);
        ship.snapTo(o.getX(), o.getY() + depth + 1 - ShipShape.DRAFT, o.getZ() - 30, 0, 0);
        ship.setSea(0);
        ship.tides().calm = true;
        ship.trouble().skipGrace();
        ship.leaks().calm = true;
        ship.fish().calm = true;
        ship.galley().calm = ship.toilet().calm = ship.gull().calm = ship.carranca().calm = ship.intruso().calm = ship.nevoeiro().calm = ship.caranguejos().calm = ship.carga().calm = ship.haunting().calm = true;
        level.addFreshEntity(ship);
        return ship;
    }

    /** A click as it comes from a client: ship.use alone knows nothing of what the packet does with it before. */
    private static void send(ShipEntity ship, ServerPlayer player, BlockPos what, boolean first) {
        new dev.brunodev.ships.net.ShipUse(ship.getId(), what, first).handle(player);
    }

    /** What a click names must be one thing only, or the packet gives it to another. */
    private static void names(GameTestHelper helper) {
        java.util.Map<BlockPos, String> seen = new java.util.HashMap<>();
        for (Class<?> c : new Class<?>[] {dev.brunodev.ships.Leaks.class, dev.brunodev.ships.Catch.class, dev.brunodev.ships.Slick.class, dev.brunodev.ships.Snare.class, dev.brunodev.ships.Carranca.class, dev.brunodev.ships.Lifebuoy.class, dev.brunodev.ships.Shark.class, dev.brunodev.ships.Afogado.class, dev.brunodev.ships.Intruso.class,
            dev.brunodev.ships.Nevoeiro.class, dev.brunodev.ships.Caranguejos.class, dev.brunodev.ships.Carga.class, dev.brunodev.ships.Imitador.class, dev.brunodev.ships.Pescador.class, dev.brunodev.ships.Mergulhador.class, dev.brunodev.ships.Coisa.class, dev.brunodev.ships.Fogo.class, dev.brunodev.ships.Toilet.class}) {
            for (var field : c.getDeclaredFields()) {
                if (field.getType() != BlockPos.class || !java.lang.reflect.Modifier.isStatic(field.getModifiers())) continue;
                try {
                    field.setAccessible(true);
                    BlockPos at = (BlockPos) field.get(null);
                    String name = c.getSimpleName() + "." + field.getName(), other = at == null ? null : seen.put(at, name);
                    helper.assertTrue(other == null, name + " is also " + other + ": " + at);
                    helper.assertTrue(at == null || at.getY() != -110 && at.getY() != -111, name + " is a door or a pile of fish");
                } catch (IllegalAccessException e) {
                    throw new IllegalStateException(e);
                }
            }
        }
        AutoTest.LOG.info("[EXT] {} names, all different", seen.size());
    }

    private static void seat(ShipEntity ship, ServerPlayer player, Vec3 local) {
        player.setPos(ship.pose().toWorld(local));
        ship.unseat(player);
        ship.seat(player, local, true);
    }
}
