package dev.brunodev.ships.dev;

import dev.brunodev.ships.Rider;
import dev.brunodev.ships.ShipEntity;
import dev.brunodev.ships.Ships;
import dev.brunodev.ships.ShipShape;
import dev.brunodev.ships.net.ShipUse;
import dev.brunodev.ships.net.Steer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.Screenshot;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.common.NeoForge;

/** Client half of {@link AutoTest}: plays its role and measures what is drawn. */
public final class AutoTestClient {
    private static final boolean CAPTAIN = AutoTest.ROLE.equals("captain");
    private static int time;
    /** The waves' clock when the ship appeared; -1: it has not yet. */
    private static float start = -1;
    private static int seen;
    private static int lost;
    private static boolean aboard;
    private static Vec3 still;
    private static double selfDrift, otherDrift, lowest = 99, shipJerk, headingJerk;
    private static Vec3 lastStep, lastShip;
    private static double walkMin = 99, walkMax;
    private static Vec3 otherStill, slideFrom, slideTo;
    private static long frames;

    private AutoTestClient() {}

    public static void init() {
        if (!CAPTAIN && !AutoTest.ROLE.equals("crew")) return;
        NeoForge.EVENT_BUS.addListener(AutoTestClient::tick);
        NeoForge.EVENT_BUS.addListener(AutoTestClient::frame);
    }

    private static ShipEntity ship(LocalPlayer me) {
        for (ShipEntity s : Ships.in(me.level())) if (s.latest() != null) return s;
        return null;
    }

    private static Player other(LocalPlayer me) {
        for (Player p : me.level().players()) if (p != me) return p;
        return null;
    }

    private static boolean between(int a, int b) {
        return time >= a && time < b;
    }

    private static void tick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer me = mc.player;
        if (me == null) {
            AutoTestWorld.enter(mc, CAPTAIN);
            return;
        }
        if (CAPTAIN) AutoTestWorld.publish(mc);
        mc.options.pauseOnLostFocus = false;
        ShipEntity ship = ship(me);
        if (ship == null) return;
        // The wave clock starts with the ship: both clients and the server share it
        if (start < 0) start = ship.latest().waveTime();
        time = Math.round(ship.latest().waveTime() - start);
        Rider mine = ship.riders().get(me.getId());
        if (aboard && mine == null && time < AutoTest.STOP) {
            lost++;
            AutoTest.LOG.info("[AUTOTEST] {} fell off at t={} local={}", AutoTest.ROLE, time, ship.pose().toLocal(me.position()));
        }
        aboard = mine != null;
        if (mine != null && time > 60 && time < AutoTest.STOP) lowest = Math.min(lowest, mine.local.y);

        if (time > 60) {
            Vec3 at = ship.position();
            if (lastShip != null) {
                Vec3 step = at.subtract(lastShip).multiply(1, 0, 1);
                if (lastStep != null) shipJerk = Math.max(shipJerk, step.subtract(lastStep).length());
                lastStep = step;
            }
            lastShip = at;
        }
        if (CAPTAIN) captain(ship);
        else crew(mc, me, ship);

        Player other = other(me);
        Rider theirs = other == null ? null : ship.riders().get(other.getId());
        if (CAPTAIN && theirs != null && between(AutoTest.WALK + 40, AutoTest.JUMP - 20)) {
            walkMin = Math.min(walkMin, theirs.walked);
            walkMax = Math.max(walkMax, theirs.walked);
        }
        if (time >= AutoTest.END && seen == 0) {
            seen = 1;
            AutoTest.LOG.info("[AUTOTEST] {}: selfDrift={}mm otherDrift={}mm lowestY={} lost={} shipJerk={}mm/t2 otherWalk={}..{} mm/t frames={}", AutoTest.ROLE,
                mm(selfDrift), mm(otherDrift), lowest, lost, mm(shipJerk), mm(walkMin), mm(walkMax), frames);
        }
        if (time >= AutoTest.END + (CAPTAIN ? 40 : 10)) mc.stop();
        if (time == 250 || time == AutoTest.WALK + 60 || time == AutoTest.WAVE + 12 || time == AutoTest.WAVE + 30 || time == AutoTest.SWIM + 130
            || time == AutoTest.SLIDE + 30 || time == AutoTest.SLIDE + 150 || time == AutoTest.COOK + 40 || time == AutoTest.DOOR + 25 || time == AutoTest.DOOR + 80) {
            Screenshot.grab(mc.gameDirectory, "auto_" + AutoTest.ROLE + "_" + time + ".png", mc.gameRenderer.mainRenderTarget(), 1, c -> {});
        }
    }

    private static String mm(double d) {
        return String.format(java.util.Locale.ROOT, "%.1f", d * 1000);
    }

    private static void captain(ShipEntity ship) {
        if (time == 80) ClientPacketDistributor.sendToServer(new ShipUse(ship.getId(), ShipShape.HELM, true));
        // Always turning hard, changing sides: the worst case for the deck
        if (time == 100) steer(ship, 3, 1);
        if (time == 220) steer(ship, 3, -1);
        if (time == 380) steer(ship, 3, 1);
        if (time == AutoTest.STOP) steer(ship, 0, 0);
        LocalPlayer me = Minecraft.getInstance().player;
        // Look back at the deck through the wheelhouse door side
        if (time == 240) me.setYRot(ship.getYRot());
    }

    private static void steer(ShipEntity ship, int throttle, int rudder) {
        ClientPacketDistributor.sendToServer(new Steer(ship.getId(), throttle - ship.throttle(), rudder));
    }

    private static void crew(Minecraft mc, LocalPlayer me, ShipEntity ship) {
        Options o = mc.options;
        boolean swim = between(AutoTest.SWIM + 11, AutoTest.SLIDE - 1), run = between(AutoTest.SLIDE + 12, AutoTest.SLIDE + 80), pull = between(AutoTest.DOOR + 20, AutoTest.END - 45);
        o.keyUp.setDown(between(AutoTest.WALK, AutoTest.JUMP) || between(AutoTest.SNEAK, AutoTest.WAVE) || swim || run);
        o.keySprint.setDown(run);
        o.keyUse.setDown(pull);
        if (time > AutoTest.SLIDE && ship.slide(me.getId()) != null) {
            if (slideFrom == null) slideFrom = ship.pose().toLocal(me.position());
            slideTo = ship.pose().toLocal(me.position());
        }
        if (time == AutoTest.COOK - 5) AutoTest.LOG.info("[AUTOTEST] crew: slid from {} to {}", slideFrom, slideTo);
        if (time > AutoTest.DOOR + 5 && !ship.isDown(me.getId())) me.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, ship.pose().toWorld(new Vec3(-0.7, 7.1, -22.2)));
        if (between(AutoTest.COOK + 10, AutoTest.DOOR)) me.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, ship.pose().toWorld(new Vec3(-3.8, 6.9, -14.7)));
        if (between(AutoTest.SLIDE + 5, AutoTest.SLIDE + 80)) {
            me.setYRot(ship.getYRot());
            me.setXRot(20);
        }
        o.keyJump.setDown(between(AutoTest.JUMP, AutoTest.SNEAK));
        o.keyShift.setDown(between(AutoTest.SNEAK, AutoTest.WAVE));
        if (between(AutoTest.WALK, AutoTest.JUMP) || between(AutoTest.SNEAK, AutoTest.WAVE)) {
            me.setYRot(me.getYRot() + 14);   // small circles
        } else if (swim) {
            me.setYRot(ship.getYRot() + 90);   // towards the ladder
            me.setXRot(0);
        } else if (time > AutoTest.WAVE - 5 && time < AutoTest.WAVE + 40) {
            me.setYRot(ship.getYRot());
        }
    }

    private static void frame(RenderFrameEvent.Post event) {
        LocalPlayer me = Minecraft.getInstance().player;
        ShipEntity ship = me == null ? null : ship(me);
        if (ship == null) return;
        if (!between(AutoTest.STAND, AutoTest.WALK - 5)) return;
        frames++;
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(true);
        Vec3 mine = drawnLocal(ship, me, partial);
        if (still == null) still = mine;
        selfDrift = Math.max(selfDrift, mine.distanceTo(still));
        Player other = other(me);
        if (other != null) {
            Vec3 theirs = drawnLocal(ship, other, partial);
            if (otherStill == null) otherStill = theirs;
            otherDrift = Math.max(otherDrift, theirs.distanceTo(otherStill));
        }
    }

    /** Where an entity is drawn, seen from the deck. */
    private static Vec3 drawnLocal(ShipEntity ship, Entity e, float partial) {
        return ship.pose(partial).toLocal(new Vec3(Mth.lerp(partial, e.xo, e.getX()), Mth.lerp(partial, e.yo, e.getY()), Mth.lerp(partial, e.zo, e.getZ())));
    }
}
