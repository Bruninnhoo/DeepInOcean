package dev.brunodev.ships.client;

import dev.brunodev.ships.Afogado;
import dev.brunodev.ships.Caranguejos;
import dev.brunodev.ships.Carga;
import dev.brunodev.ships.Carranca;
import dev.brunodev.ships.Catch;
import dev.brunodev.ships.Coisa;
import dev.brunodev.ships.Cooler;
import dev.brunodev.ships.Doors;
import dev.brunodev.ships.Fogo;
import dev.brunodev.ships.Gull;
import dev.brunodev.ships.Haunting;
import dev.brunodev.ships.Imitador;
import dev.brunodev.ships.Intruso;
import dev.brunodev.ships.Leaks;
import dev.brunodev.ships.Lifebuoy;
import dev.brunodev.ships.Mergulhador;
import dev.brunodev.ships.Nevoeiro;
import dev.brunodev.ships.Machinery;
import dev.brunodev.ships.Pescador;
import dev.brunodev.ships.Shark;
import dev.brunodev.ships.ShipEntity;
import dev.brunodev.ships.ShipPose;
import dev.brunodev.ships.ShipShape;
import dev.brunodev.ships.Ships;
import dev.brunodev.ships.ShipsMod;
import dev.brunodev.ships.Slick;
import dev.brunodev.ships.Snare;
import dev.brunodev.ships.Toilet;
import dev.brunodev.ships.net.ShipSync;
import dev.brunodev.ships.net.ShipUse;
import dev.brunodev.ships.net.Steer;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import org.jspecify.annotations.Nullable;

/** Right click on the helm, winch and crate, and W/A/S/D while holding it. */
public final class HelmControls {
    private static int rudder;
    private static boolean steering;
    private static boolean wasUp;
    private static boolean wasDown;
    /** Part the button went down on. */
    private static @Nullable BlockPos pressed;
    private static int lastBlow;

    private HelmControls() {}

    /** The ship block under the crosshair, if it does something. */
    private static @Nullable BlockPos target(LocalPlayer player, ShipEntity ship) {
        ShipPose pose = ship.pose();
        Vec3 eye = pose.toLocal(player.getEyePosition());
        Vec3 look = pose.unrotate(player.getViewVector(1));
        Vec3 end = eye.add(look.scale(player.blockInteractionRange()));
        // A door on its way moves out from under the crosshair: the hand stays on it
        if (pressed != null && Doors.index(pressed) >= 0 && Minecraft.getInstance().options.keyUse.isDown() && Doors.reaches(pose.toLocal(player.position()), Doors.index(pressed)) && ship.burden(player.getId()) == null) return pressed;
        BlockPos part = ShipShape.get().partAt(eye, end);
        Vec3 door = Toilet.door(ship.antics().toilet().open()).clip(eye, end).orElse(null);
        if (door != null && ShipShape.get().clear(eye, door) > 0.97 && ShipShape.get().partAt(eye, door) == null) part = Toilet.DOOR;
        if (part != null && Cooler.PEN.equals(ShipShape.get().partName(part))) part = null;
        if (part == null) part = Cooler.aim(eye, end);
        BlockPos leaf = Doors.aim(ship.doorBits(), eye, end);
        if (leaf != null) part = leaf;
        else if (Visions.seesDoor() && ship.burden(player.getId()) == null && ship.antics().haunting().imitador().isHit(eye, end)) part = Imitador.IT;
        Intruso.Status wrong = ship.antics().intruso();
        if (wrong.isHeldBy(player.getId())) return leaf != null ? leaf : Intruso.IT;
        int ring = ship.antics().lifebuoy().heldBy(player.getId());
        if (ring >= 0) return part != null && Lifebuoy.rack(ShipShape.get().partName(part)) == ring ? part : Lifebuoy.THROW;
        // With the plate in their hands they can put it against a leak, or let go
        if (ship.pipes().carries(player.getId())) return part != null && Leaks.leak(ShipShape.get().partName(part)) >= 0 ? part : Leaks.PLATE;
        if (ship.alive().carries(player.getId())) return part != null && Doors.HATCH.equals(ShipShape.get().partName(part)) ? part : Catch.TUNA;
        if (Hauling.aimsAt(ship.pipes().plate(), player.getId(), eye, end)) return Leaks.PLATE;
        boolean sprays = player.getMainHandItem().is(ShipsMod.EXTINGUISHER);
        if ((sprays || player.getMainHandItem().is(ShipsMod.MOP)) && Fogo.aim(ship.antics().fogo().flames(), eye, look, sprays ? Fogo.REACH : Fogo.MOP_REACH) >= 0) return Fogo.IT;
        // Only crouched it goes back onto its hook
        if (sprays && part != null && !player.isShiftKeyDown() && Fogo.hook(ShipShape.get().partName(part)) >= 0) part = null;
        Mergulhador.Status diver = ship.antics().haunting().mergulhador();
        // With the end of the hose in their hand they get on with everything else, and else let go of it
        if (diver.holder() == player.getId() && part == null || diver.isHit(eye, eye.add(look.scale(Catch.REACH)))) return Mergulhador.HOSE;
        if (ship.antics().haunting().pescador().isHit(eye, eye.add(look.scale(Catch.REACH)))) return Pescador.LINE;
        if (wrong.isHit(eye, eye.add(look.scale(Catch.REACH)))) return Intruso.IT;
        if (ship.antics().caranguejos().isHit(eye, eye.add(look.scale(Catch.REACH)))) return Caranguejos.IT;
        if (Carranca.isHit(ship.antics().carranca().at(), eye, eye.add(look.scale(Catch.REACH)))) return Carranca.IT;
        if (ship.antics().carga().aim(eye, eye.add(look.scale(Catch.REACH))) != null) return Carga.IT;
        return Hauling.aimsAt(ship.alive().tuna(), player.getId(), eye, end) ? Catch.TUNA : player.getMainHandItem().is(ShipsMod.MOP) && Slick.aim(ship.antics().slick().spots(), eye, look) >= 0 ? Slick.SPOT : part == null && sprays ? Fogo.IT : part;
    }

    private static boolean aimsAtFish(LocalPlayer player, ShipEntity ship) {
        Vec3 eye = ship.pose().toLocal(player.getEyePosition());
        Vec3 look = ship.pose().unrotate(player.getViewVector(1));
        Carga.Piece load = ship.antics().carga().aim(eye, eye.add(look.scale(Catch.REACH)));
        return load != null && !load.isLashed() || ship.antics().caranguejos().isHit(eye, eye.add(look.scale(Catch.REACH))) || ship.antics().intruso().isHit(eye, eye.add(look.scale(Catch.REACH))) || Catch.aim(ship, player.level()::getEntity, ship.alive().tuna(), eye, eye.add(look.scale(Catch.REACH))) != null || Gull.isHit(ship.antics().gull().at(), eye, eye.add(look.scale(Catch.REACH + 0.5))) || Carranca.isHit(ship.antics().carranca().at(), eye, eye.add(look.scale(Catch.REACH)))
            || ship.antics().haunting().mergulhador().isHere() && Carranca.isHit(ship.antics().haunting().mergulhador().at(), eye, eye.add(look.scale(Catch.REACH)))
            || Carranca.isHit(ship.antics().haunting().drowned().at(), eye, eye.add(look.scale(Catch.REACH))) || Coisa.isHit(ship.antics().haunting().cellar(), eye, eye.add(look.scale(Catch.REACH)));
    }

    /** The caught foot under the crosshair, or one's own; and the ship it belongs to. Whoever dives after somebody is not aboard. */
    private static @Nullable ShipEntity foot(LocalPlayer player) {
        Vec3 eye = player.getEyePosition(), end = eye.add(player.getViewVector(1).scale(Snare.REACH));
        for (ShipEntity ship : Ships.in(player.level())) {
            if (ship.tied(player.getId()) != null) return ship;
            for (Snare.Tied t : ship.antics().snare().tied()) {
                Entity e = player.level().getEntity(t.entity());
                if (e != null && e.getBoundingBox().inflate(0.4).clip(eye, end).isPresent()) return ship;
            }
        }
        return null;
    }

    /** Is this the lookout, in the fog? */
    private static boolean watches(LocalPlayer player, ShipEntity ship) {
        return ship.antics().nevoeiro().isThick() && Nevoeiro.isLookout(ship.pose().toLocal(player.position()));
    }

    /** Is the one whom the thing in the hold drags away under the crosshair, within reach? */
    private static boolean dragged(LocalPlayer player, ShipEntity ship) {
        int id = ship.antics().haunting().imitador().victim();
        if (id == -1) id = ship.antics().haunting().cellar().victim();
        Entity e = id == -1 || id == player.getId() ? null : player.level().getEntity(id);
        Vec3 eye = player.getEyePosition();
        return e != null && e.getBoundingBox().inflate(0.5).clip(eye, eye.add(player.getViewVector(1).scale(Snare.REACH))).isPresent();
    }

    /** Is the octopus on one's own face, or on the one under the crosshair? */
    private static boolean blinded(LocalPlayer player, ShipEntity ship) {
        Intruso.Status it = ship.antics().intruso();
        if (it.blinds(player.getId())) return true;
        Entity e = it.place() == Intruso.FACE ? player.level().getEntity(it.who()) : null;
        Vec3 eye = player.getEyePosition();
        return e != null && e.getBoundingBox().inflate(0.4).clip(eye, eye.add(player.getViewVector(1).scale(Snare.REACH))).isPresent();
    }

    static void onInteract(InputEvent.InteractionKeyMappingTriggered event) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null) return;
        ShipEntity caught = event.isUseItem() ? foot(player) : null;
        if (caught != null) {
            event.setCanceled(true);
            if (event.getHand() == InteractionHand.MAIN_HAND) ClientPacketDistributor.sendToServer(new ShipUse(caught.getId(), Snare.FOOT, false));
            return;
        }
        if (event.isAttack()) for (ShipEntity s : Ships.in(player.level())) {
            Vec3 eye = player.getEyePosition();
            if (!Shark.isHit(s.shark(1), eye, eye.add(player.getViewVector(1).scale(Catch.REACH)))) continue;
            event.setCanceled(true);
            if (player.tickCount - lastBlow < 6) return;
            lastBlow = player.tickCount;
            ClientPacketDistributor.sendToServer(new ShipUse(s.getId(), Shark.HIT, true));
            return;
        }
        ShipEntity ship = Ships.of(player);
        if (ship == null) return;
        if (ship.isDown(player.getId())) {
            event.setCanceled(true);
            return;
        }
        if (ship.held(player.getId()) != null) {
            event.setCanceled(true);
            if (event.getHand() == InteractionHand.MAIN_HAND) ClientPacketDistributor.sendToServer(new ShipUse(ship.getId(), Afogado.STRUGGLE, true));
            return;
        }
        if (event.isUseItem() && dragged(player, ship)) {
            event.setCanceled(true);
            if (event.getHand() == InteractionHand.MAIN_HAND) ClientPacketDistributor.sendToServer(new ShipUse(ship.getId(), Coisa.PULL, false));
            return;
        }
        if (event.isUseItem() && blinded(player, ship)) {
            event.setCanceled(true);
            if (event.getHand() == InteractionHand.MAIN_HAND) ClientPacketDistributor.sendToServer(new ShipUse(ship.getId(), Intruso.PULL, false));
            return;
        }
        if (ship.clings(player.getId()) != null) {
            event.setCanceled(true);
            if (event.isUseItem() && event.getHand() == InteractionHand.MAIN_HAND) ClientPacketDistributor.sendToServer(new ShipUse(ship.getId(), Lifebuoy.PULL, false));
            return;
        }
        boolean carrying = ship.burden(player.getId()) != null, tossing = ship.antics().intruso().isHeldBy(player.getId());
        HitResult world = Minecraft.getInstance().hitResult;
        if (!event.isUseItem()) {
            if (carrying) event.setCanceled(true);
            else if (event.isAttack() && (tossing || world == null || world.getType() != HitResult.Type.ENTITY) && (tossing || aimsAtFish(player, ship))) {
                event.setCanceled(true);
                if (player.tickCount - lastBlow < 6) return;
                lastBlow = player.tickCount;
                ClientPacketDistributor.sendToServer(new ShipUse(ship.getId(), Catch.HIT, true));
            }
            return;
        }
        if (!carrying && !tossing && world != null && world.getType() == HitResult.Type.ENTITY && !player.getMainHandItem().is(ShipsMod.EXTINGUISHER)) return;
        BlockPos target = target(player, ship);
        if (target == null && watches(player, ship)) target = Nevoeiro.SHOUT;
        if (target == null) return;
        event.setCanceled(true);
        if (event.getHand() != InteractionHand.MAIN_HAND) return;
        // The game repeats the click while the button is down
        ClientPacketDistributor.sendToServer(new ShipUse(ship.getId(), target, !target.equals(pressed)));
        pressed = target;
    }

    /** At the helm the keys go to the ship, not to the legs. Someone rolling over the deck has no use of them either. */
    static void onMovementInput(MovementInputUpdateEvent event) {
        ShipEntity ship = Ships.of(event.getEntity());
        if (ship == null || ship.helmsman() != event.getEntity().getId() && !ship.isDown(event.getEntity().getId()) && ship.slide(event.getEntity().getId()) == null) return;
        event.getInput().keyPresses = Input.EMPTY;
        ((StillInput) event.getInput()).ships$stop();
    }

    static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (!mc.options.keyUse.isDown()) pressed = null;
        LocalPlayer player = mc.player;
        ShipEntity ship = player == null ? null : Ships.of(player);
        if (ship == null || ship.helmsman() != player.getId() || isHeld(ship, player.getId())) steering = false;
        else steer(mc.options, ship);
        if (player == null) return;
        String line = line(ship, player, mc.options.keyUse.isDown());
        if (line != null) player.sendOverlayMessage(Component.literal(line));
    }

    /** Something has them, and it does not let them steer. */
    private static boolean isHeld(ShipEntity ship, int self) {
        Haunting.Status it = ship.antics().haunting();
        return ship.tied(self) != null || ship.clings(self) != null || ship.antics().intruso().blinds(self) || it.drowned().victim() != -1
            || it.cellar().victim() == self || it.imitador().victim() == self || it.pescador().victim() == self || it.mergulhador().victim() == self;
    }

    private static void steer(Options keys, ShipEntity ship) {
        if (!steering) {
            steering = true;
            rudder = 0;
        }
        boolean up = keys.keyUp.isDown(), down = keys.keyDown.isDown();
        int notches = 0, r = (keys.keyRight.isDown() ? 1 : 0) - (keys.keyLeft.isDown() ? 1 : 0);
        if (up && !wasUp) notches++;
        if (down && !wasDown) notches--;
        wasUp = up;
        wasDown = down;
        if (notches != 0 || r != rudder) {
            rudder = r;
            ClientPacketDistributor.sendToServer(new Steer(ship.getId(), notches, rudder));
        }
    }

    /** What the screen says: how far along they are with what their hands do, and what an instrument in front of them shows. Never what to do: that is theirs to find out. */
    private static @Nullable String line(@Nullable ShipEntity ship, LocalPlayer player, boolean using) {
        ShipEntity caught = foot(player);
        if (caught != null) {
            int work = caught.antics().snare().tied().stream().mapToInt(Snare.Tied::work).max().orElse(0);
            return work > 0 ? bar(work) : null;
        }
        if (ship == null) return null;
        int self = player.getId();
        Lifebuoy.Clinger clings = ship.clings(self);
        if (clings != null) return bar(clings.grip());
        Haunting.Status it = ship.antics().haunting();
        if (it.drowned().victim() == self) return bar(it.drowned().grip());
        if (it.cellar().victim() == self) return bar(it.cellar().grip());
        if (it.imitador().victim() == self) return bar(it.imitador().grip());
        if (it.pescador().victim() == self) return bar(it.pescador().grip());
        if (it.mergulhador().victim() == self) return bar(it.mergulhador().grip());
        if (blinded(player, ship)) return ship.antics().intruso().work() > 0 ? bar(ship.antics().intruso().work()) : null;
        if (ship.helmsman() == self) return ShipEntity.notch(ship.throttle()) + "  |  " + Math.round(Math.abs(ship.speed()) * 20 * 3.6) + " km/h";
        ShipSync.Fall fall = ship.fall(self);
        if (fall != null) {
            Entity by = fall.by() == -1 ? null : player.level().getEntity(fall.by());
            return by == null ? null : by.getName().getString() + " te derrubou!";
        }
        ShipSync s = ship.latest();
        if (s == null || ship.slide(self) != null) return null;
        BlockPos target = target(player, ship);
        if (target == null) return null;
        if ("desk".equals(ShipShape.get().partName(target))) return desk(s.machines(), s.pipes(), s.antics().cooler(), s.antics().fogo());
        int work = using ? work(ship, s, player, target) : 0;
        return work > 0 ? bar(work) : null;
    }

    private static String bar(int percent) {
        int n = Math.clamp(Math.round(percent / 10f), 0, 10);
        return "\u25ae".repeat(n) + "\u25af".repeat(10 - n);
    }

    /** How far along the work is that they hold the button for, to 100; 0 when there is nothing to show. */
    private static int work(ShipEntity ship, ShipSync s, LocalPlayer player, BlockPos target) {
        if (target.equals(Pescador.LINE)) return s.antics().haunting().pescador().work();
        if (target.equals(Carga.IT)) {
            Vec3 eye = ship.pose().toLocal(player.getEyePosition());
            Carga.Piece load = s.antics().carga().aim(eye, eye.add(ship.pose().unrotate(player.getViewVector(1)).scale(Catch.REACH)));
            return load == null || load.isLashed() ? 0 : Math.round(load.lash() * 100);
        }
        if (target.equals(Toilet.DOOR)) return s.antics().toilet().pull();
        String part = ShipShape.get().partName(target);
        if (part == null) return 0;
        if (Cooler.FREEZER.equals(part)) return s.antics().cooler().work();
        int leak = Leaks.leak(part), machine = Machinery.machine(part);
        if (leak >= 0) return s.pipes().fitted() == leak ? s.pipes().work() : 0;
        return machine >= 0 ? s.machines().work()[machine] : 0;
    }

    private static boolean isKnown(Fogo.Status fire) {
        return fire.flames().size() >= 3 || fire.burns() && fire.flames().getFirst().size() >= 1;
    }

    /** The control desk knows everything: someone reads it aloud, someone else runs. */
    private static String desk(Machinery.Status m, Leaks.Status pipes, Cooler.Status cooler, Fogo.Status fire) {
        List<String> bad = new ArrayList<>();
        if (isKnown(fire)) bad.add("FOGO " + fire.place());
        if (m.isBroken(0)) bad.add("motor de bombordo parado");
        if (m.isBroken(1)) bad.add("motor de boreste parado");
        if (!m.powered()) {
            List<String> numbers = new ArrayList<>();
            for (int b = 0; b < Machinery.BREAKERS; b++) if ((m.tripped() >> b & 1) != 0) numbers.add(String.valueOf(b + 1));
            bad.add("disjuntores " + String.join(", ", numbers) + " desarmados");
        }
        for (int f = 0; f < 4; f++) if (m.isBroken(Machinery.FILTERS + f)) bad.add("filtro " + (f + 1) + " entupido");
        String[] places = {"no fundo da casa de máquinas", "na sala dos filtros", "na ponta do porão"};
        for (int i = 0; i < places.length; i++) if (pipes.isOpen(i)) bad.add("vazamento " + places[i]);
        if (pipes.level() > 0.05f) bad.add("água no porão: " + Math.round(pipes.level() * 100) + " cm" + (pipes.level() > Leaks.ENGINES_WET ? ", motores afogando" : ""));
        if (cooler.frozen()) bad.add("freezer travado de gelo, na fábrica");
        if (cooler.degrees() > 0) bad.add("tanque de peixe a " + cooler.degrees() + " °C");
        if (!bad.isEmpty()) return "ALARME: " + String.join("  |  ", bad);
        int filters = 100;
        for (int f = 0; f < 4; f++) filters = Math.min(filters, m.condition()[Machinery.FILTERS + f]);
        return "Motores " + m.condition()[0] + "% e " + m.condition()[1] + "%  |  Elétrica " + m.condition()[Machinery.ELECTRICITY] + "%  |  Pior filtro " + filters + "%  |  Tanque " + cooler.degrees() + " °C";
    }

    /** Implemented by ClientInput through a mixin: its movement vector is protected. */
    public interface StillInput {
        void ships$stop();
    }
}
