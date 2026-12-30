package dev.brunodev.ships.client;

import dev.brunodev.ships.DeckCollision;
import dev.brunodev.ships.FishingNet;
import dev.brunodev.ships.Flight;
import dev.brunodev.ships.Lifebuoy;
import dev.brunodev.ships.Rider;
import dev.brunodev.ships.ShipEntity;
import dev.brunodev.ships.ShipPose;
import dev.brunodev.ships.Ships;
import dev.brunodev.ships.Slick;
import dev.brunodev.ships.Snare;
import dev.brunodev.ships.net.DeckMove;
import dev.brunodev.ships.net.ShipSync;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import org.jspecify.annotations.Nullable;

/** Moves the ships on the client and keeps everyone aboard in their place on the deck. */
public final class ClientDeck {
    private static @Nullable ShipEntity yawShip;
    private static float lastYaw;
    private static boolean wasCaught, wasHeld;
    private static @Nullable Flight flight;

    private ClientDeck() {}

    /** The server's world positions would fight with the deck positions: drop them for what is aboard. The living still have to turn, see Rider.turn. */
    static void beforeEntityTick(EntityTickEvent.Pre event) {
        Entity e = event.getEntity();
        if (!e.level().isClientSide() || e.isLocalInstanceAuthoritative()) return;
        if (e instanceof ShipEntity || !(e instanceof LivingEntity) && Ships.of(e) != null) e.getInterpolation().cancel();
    }

    static void onLevelTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ClientLevel level) || !level.tickRateManager().runsNormally()) return;
        LocalPlayer player = Minecraft.getInstance().player;
        boolean wasAboard = player != null && Ships.of(player) != null;
        for (ShipEntity ship : Ships.in(level)) {
            ShipPose old = ship.clientMove();
            if (player != null) carrySelf(ship, player, old);
            carryOthers(ship, level, player, old);
        }
        Swimming.tick(player);
        Ragdolls.tick(level, player);
        ClientSea.tick(level, Minecraft.getInstance().gameRenderer.mainCamera().position());
        if (wasAboard && Ships.of(player) == null) ClientPacketDistributor.sendToServer(DeckMove.LEFT);
    }

    private static void carrySelf(ShipEntity ship, LocalPlayer player, ShipPose old) {
        ShipPose now = ship.pose();
        Vec3 local = old.toLocal(player.position());
        Rider rider = ship.riders().get(player.getId());
        boolean caught = ship.isCaught(player.getId());
        Snare.Tied tied = ship.tied(player.getId());
        Lifebuoy.Clinger clings = ship.clings(player.getId());
        Vec3 held = ship.held(player.getId());
        if (tied != null || clings != null || held != null) {
            Vec3 hangs = tied != null ? tied.at() : clings != null ? clings.at() : held;
            local = rider == null || rider.local.distanceToSqr(hangs) > 9 ? hangs : rider.local.lerp(hangs, 0.4);
            player.setDeltaMovement(Vec3.ZERO);
            flight = null;
        } else if (caught) {
            // Hanging in the net: feet a little below it
            local = FishingNet.position(ship.line(1)).add(0, -0.9, 0);
            player.setDeltaMovement(Vec3.ZERO);
        } else if (wasHeld && rider != null) {
            // Let go: on their feet, unless they were thrown
            if (ship.fall(player.getId()) == null) for (ShipSync.Entry e : ship.latest().riders()) if (e.entity() == player.getId()) local = e.local();
        } else if (wasCaught && rider != null) {
            local = ship.latest().line() < 0.5f ? FishingNet.DROP : local;
        }
        if (caught || rider != null) {
            wasCaught = caught && tied == null && clings == null && held == null;
            wasHeld = held != null;
        }
        if (ship.carries(player, local, rider != null)) {
            if (rider == null) {
                if (Ships.of(player) != null) return;
                ship.riders().put(player.getId(), rider = new Rider(local, player.position()));
            }
            rider.local = local;
            player.setPos(now.toWorld(local));
            player.resetFallDistance();
            // Sneaking is holding on
            Vec3 pull = ship.tilt(1).slide();
            ShipSync.Fall fall = ship.fall(player.getId());
            if (fall != null && tied == null) {
                // Nothing to hold on to: down the deck they go
                boolean first = Ragdolls.justFell(player.getId());
                if (first) flight = new Flight(fall.x(), fall.z());
                if (flight != null && !flight.over()) {
                    Vec3 way = now.rotate(flight.step(player.onGround()));
                    player.setDeltaMovement(way.x, first ? fall.lift() : player.getDeltaMovement().y, way.z);
                } else if (player.onGround()) player.addDeltaMovement(now.rotate(pull.scale(1.4)));
            } else if (player.onGround() && !player.isShiftKeyDown() && ship.helmsman() != player.getId()) player.addDeltaMovement(now.rotate(pull));
            if (fall == null && !caught) {
                Vec3 way = now.unrotate(player.getDeltaMovement()), dragged = Hauling.drag(ship, player, local, way);
                if (dragged != way) player.setDeltaMovement(now.rotate(dragged));
            }
            Slick.Slide slide = ship.slide(player.getId());
            if (slide != null && fall == null && !caught) {
                Vec3 way = now.rotate(new Vec3(slide.x(), 0, slide.z()).scale(Slick.SPEED));
                player.setDeltaMovement(way.x, player.getDeltaMovement().y, way.z);
            }
            ClientPacketDistributor.sendToServer(new DeckMove(ship.getId(), local, player.onGround()));
        } else if (rider != null) {
            ship.riders().remove(player.getId());
            player.addDeltaMovement(ship.velocityAt(local));
        } else if (!player.noPhysics && ship.isNear(player.position())) {
            Vec3 at = now.toLocal(player.position());
            Vec3 free = DeckCollision.pushOut(ship, player, at);
            if (free != at) player.setPos(now.toWorld(free));
        }
    }

    private static void carryOthers(ShipEntity ship, ClientLevel level, @Nullable LocalPlayer self, ShipPose old) {
        ShipSync sync = ship.latest();
        if (sync == null) return;
        int selfId = self == null ? -1 : self.getId();
        Set<Integer> aboard = new HashSet<>();
        for (ShipSync.Entry entry : sync.riders()) {
            if (entry.entity() == selfId) continue;
            Entity e = level.getEntity(entry.entity());
            if (e == null) continue;
            aboard.add(entry.entity());
            Rider rider = ship.riders().computeIfAbsent(entry.entity(), id -> new Rider(old.toLocal(e.position()), e.position()));
            rider.target = entry.local();
            Vec3 before = rider.local;
            rider.local = before.distanceToSqr(rider.target) > 16 ? rider.target : before.lerp(rider.target, 0.4);
            rider.step = rider.local.subtract(before);
            rider.walked = (float) rider.step.horizontalDistance();
            if (e instanceof LivingEntity body) body.yBodyRot += Mth.wrapDegrees(ship.pose().yaw() - old.yaw());
            e.setPos(ship.pose().toWorld(rider.local));
            e.setDeltaMovement(Vec3.ZERO);
        }
        ship.riders().keySet().removeIf(id -> {
            if (id == selfId || aboard.contains(id)) return false;
            // What it heard aboard about where they are is of no use ashore
            if (level.getEntity(id) instanceof LivingEntity e) e.getInterpolation().cancel();
            return true;
        });
    }

    /** Turns our view with the ship every frame; once per tick would shake the whole screen. */
    static void onFrame(RenderFrameEvent.Pre event) {
        LocalPlayer player = Minecraft.getInstance().player;
        ShipEntity ship = player == null ? null : Ships.of(player);
        if (ship != null) {
            float yaw = ship.pose(event.getPartialTick().getGameTimeDeltaPartialTick(true)).yaw();
            if (ship == yawShip) {
                float d = Mth.wrapDegrees(yaw - lastYaw);
                player.setYRot(player.getYRot() + d);
                player.yRotO += d;
                player.yBodyRot += d;
                player.yBodyRotO += d;
                player.yHeadRot += d;
                player.yHeadRotO += d;
            }
            lastYaw = yaw;
        }
        yawShip = ship;
    }

    /** Draws whoever is aboard following the deck's tilt. */
    static void tiltWithShip(Entity entity, EntityRenderState state) {
        if (entity instanceof ShipEntity) return;
        ShipEntity ship = Ships.of(entity);
        if (ship == null || ship.clings(entity.getId()) != null) return;   // whoever hangs in the water does not sway with the deck
        ShipPose pose = ship.pose(state.partialTick);
        Vec3 p = pose.toWorld(ship.tilt(state.partialTick).apply(pose.toLocal(new Vec3(state.x, state.y, state.z))));
        state.x = p.x;
        state.y = p.y;
        state.z = p.z;
        state.shadowPieces.clear();
        if (entity instanceof net.minecraft.world.entity.item.ItemEntity item) Flopping.extract(item, state);
        if (state instanceof net.minecraft.client.renderer.entity.state.HumanoidRenderState human) Hauling.extract(entity.getId(), ship, human);
        Ragdolls.extract(entity, state, ship);
    }
}
