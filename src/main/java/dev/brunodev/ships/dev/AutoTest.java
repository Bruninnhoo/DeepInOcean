package dev.brunodev.ships.dev;

import com.mojang.logging.LogUtils;
import dev.brunodev.ships.ShipEntity;
import dev.brunodev.ships.ShipShape;
import dev.brunodev.ships.ShipPose;
import dev.brunodev.ships.ShipsMod;
import dev.brunodev.ships.Slick;
import java.util.List;
import java.util.Set;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.slf4j.Logger;

/**
 * Multiplayer test that plays by itself (see tools/autotest.py): the "captain" client hosts and steers, the "crew" client joins
 * through a lagged proxy and walks around the deck, and both measure how still things look. Only active with -Dships.autotest.
 */
public final class AutoTest {
    static final Logger LOG = LogUtils.getLogger();
    public static final String ROLE = System.getProperty("ships.autotest", "");

    // Timeline, in ticks after the ship appears
    static final int STAND = 120, WALK = 300, JUMP = 460, SNEAK = 560, WAVE = 640, STOP = 780, SWIM = 960, SLIDE = 1100, COOK = 1260, DOOR = 1320, END = 1440;

    private static ShipEntity ship;
    private static int time, slid;
    private static boolean crashed;

    private AutoTest() {}

    public static void initServer() {
        if (ROLE.equals("captain")) NeoForge.EVENT_BUS.addListener(AutoTest::tick);
    }

    private static void tick(ServerTickEvent.Post event) {
        event.getServer().setUsesAuthentication(false);   // offline dev names
        ServerLevel level = event.getServer().overworld();
        List<ServerPlayer> players = event.getServer().getPlayerList().getPlayers();
        ServerPlayer captain = find(players, "Capitao"), crew = find(players, "Tripulante");
        if (captain == null || crew == null) return;
        if (ship == null) {
            if (++time < 60) return;   // let both finish loading
            time = 0;
            ship = new ShipEntity(ShipsMod.SHIP.get(), level);
            ship.snapTo(0, level.getSeaLevel(), 40, 0, 0);
            for (int y = level.getMaxY(); y > level.getMinY(); y--) {
                if (!level.getFluidState(new net.minecraft.core.BlockPos(0, y, 40)).isEmpty()) {
                    ship.snapTo(0, y + 1 - ShipShape.DRAFT, 40, 0, 0);
                    break;
                }
            }
            ship.gull().calm = ship.toilet().calm = ship.galley().calm = true;   // they come when called
            level.addFreshEntity(ship);
        }
        time++;
        if (time == 40) {
            put(captain, new Vec3(0, 11.1, -15), 0);
            put(crew, new Vec3(1.5, 6.1, 0), 0);
            Vec3 at = ship.pose().toWorld(new Vec3(-1, 6.5, 1.5));
            level.addFreshEntity(new ItemEntity(level, at.x, at.y, at.z, new ItemStack(Items.COD), 0, 0, 0));
        }
        if (time == WAVE) ship.bigWave();
        if (time == SWIM) put(crew, new Vec3(8, 1.2, -8.6), 90);
        if (time == SLIDE - 5) LOG.info("[AUTOTEST] server: crew back aboard after swimming = {}", ship.riders().containsKey(crew.getId()));
        if (time == SLIDE) {
            put(crew, new Vec3(-2, 6.1, -4.5), 0);
            ship.slick().spill(new Vec3(-2, 6.4, -1.5), 1.9, Slick.WATER);
            ship.slick().spill(new Vec3(0.5, 6.4, 2), 1.5, Slick.VOMIT);
            Vec3 at = ship.pose().toWorld(new Vec3(1.5, 6.5, 4));
            level.addFreshEntity(new ItemEntity(level, at.x, at.y, at.z, new ItemStack(Items.COD), 0, 0, 0));
            ship.gull().come(level, ship);
        }
        if (time > SLIDE && time < COOK) {
            if (ship.slick().isSliding(crew.getId())) slid++;
            if (ship.isDown(crew.getId())) crashed = true;
        }
        if (time == COOK) {
            LOG.info("[AUTOTEST] server: crew slid for {} ticks, then crashed = {}, gull {}", slid, crashed, ship.gull().status());
            put(crew, new Vec3(-1.7, 6.1, -13.6), 90);
            ship.galley().setCook(99);
        }
        if (time == COOK + 5) {
            crew.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(Items.COD));
            ship.use(crew, ShipShape.get().part("stove"), true);
            ship.galley().setCook(99);
        }
        if (time == DOOR) {
            LOG.info("[AUTOTEST] server: pan {}", ship.galley().status());
            put(crew, new Vec3(0.1, 6.1, -20.9), 0);
            ship.toilet().close(level, ship, true);
        }
        if (time == END) LOG.info("[AUTOTEST] server: jammed door pulled open = {}, crew on their back = {}", ship.toilet().isOpen(), ship.isDown(crew.getId()));
        if (time % 100 == 0) {
            LOG.info("[AUTOTEST] t={} ship={} speed={} aboard={} crew={}", time, ship.position(), ship.speed(), ship.riders().size(),
                ship.pose().toLocal(crew.position()));
        }
    }

    private static ServerPlayer find(List<ServerPlayer> players, String name) {
        for (ServerPlayer p : players) if (p.getPlainTextName().equals(name)) return p;
        return null;
    }

    private static void put(ServerPlayer player, Vec3 local, float yaw) {
        ShipPose pose = ship.pose();
        Vec3 w = pose.toWorld(local);
        player.teleportTo(player.level(), w.x, w.y, w.z, Set.of(), pose.yaw() + yaw, 0, true);
    }
}
