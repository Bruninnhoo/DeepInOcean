package dev.brunodev.ships.dev;

import com.mojang.serialization.Lifecycle;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.FlatLevelSource;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.flat.FlatLevelGeneratorPresets;
import net.minecraft.world.level.levelgen.presets.WorldPresets;

/** Gets both test games into the same ocean world. */
final class AutoTestWorld {
    // Same ports as tools/autotest.py
    private static final int HOST_PORT = 25598, PROXY_PORT = 25599;
    private static final long STARTED = System.currentTimeMillis();
    private static boolean creating;
    private static long nextTry;

    private AutoTestWorld() {}

    static void enter(Minecraft mc, boolean host) {
        if (System.currentTimeMillis() - STARTED > 200_000) mc.stop();   // something went wrong: don't stay open forever
        if (host) {
            if (creating || !(mc.gui.screen() instanceof TitleScreen)) return;
            creating = true;
            LevelSettings settings = new LevelSettings("Autotest", GameType.SURVIVAL, LevelSettings.DifficultySettings.DEFAULT, true,
                WorldDataConfiguration.DEFAULT, Lifecycle.stable());
            mc.createWorldOpenFlows().createFreshLevel("autotest-" + STARTED, settings, new WorldOptions(1, false, false),
                registries -> WorldPresets.createNormalWorldDimensions(registries).replaceOverworldGenerator(registries, new FlatLevelSource(
                    registries.lookupOrThrow(Registries.FLAT_LEVEL_GENERATOR_PRESET).getOrThrow(FlatLevelGeneratorPresets.WATER_WORLD).value().settings())),
                mc.gui.screen());
        } else if (!(mc.gui.screen() instanceof ConnectScreen) && mc.getConnection() == null && System.currentTimeMillis() > nextTry && mc.gui.screen() != null) {
            nextTry = System.currentTimeMillis() + 3000;
            String address = "127.0.0.1:" + PROXY_PORT;
            ConnectScreen.startConnecting(new TitleScreen(), mc, ServerAddress.parseString(address),
                new ServerData("autotest", address, ServerData.Type.OTHER), false, null);
        }
    }

    static void publish(Minecraft mc) {
        var server = mc.getSingleplayerServer();
        if (server != null && !server.isPublished()) {
            server.setUsesAuthentication(false);
            server.publishServer(MinecraftServer.MultiplayerScope.LAN, HOST_PORT);
        }
    }
}
