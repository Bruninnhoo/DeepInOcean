package dev.brunodev.ships.client;

import dev.brunodev.ships.Fogo;
import dev.brunodev.ships.ShipEntity;
import dev.brunodev.ships.ShipModel;
import dev.brunodev.ships.Ships;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.material.FogType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ViewportEvent;

/** Fire aboard as one sees and hears it, see {@link Fogo}: its light, sparks and crackling, and the smoke in the rooms, thick for whoever stands and thin for whoever crouches. */
final class Smoke {
    /** Blocks one sees in the worst of it, and how much of it there is near the floor. */
    private static final float SIGHT = 2.2f, LOW = 0.3f;
    private static float thick, oldThick;

    /** Flames close together, as one light in the world. */
    record Fire(Vec3 at, double range, double power) {}

    private Smoke() {}

    static void tick() {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        oldThick = thick;
        if (mc.level == null || player == null) {
            thick = 0;
            return;
        }
        if (mc.isPaused()) return;
        ShipEntity own = Ships.of(player);
        float now = 0;
        if (own != null && !player.isSpectator()) now = own.antics().fogo().smokeAt(own.pose().toLocal(player.getEyePosition())) * (player.isShiftKeyDown() ? LOW : 1);
        thick += (now - thick) * 0.12f;
        if (thick < 0.003f) thick = 0;
        RandomSource random = mc.level.getRandom();
        for (ShipEntity ship : Ships.in(mc.level)) {
            if (ship.latest() == null || ship.distanceToSqr(player) > 80 * 80) continue;
            for (Fogo.Flame flame : ship.antics().fogo().flames()) {
                if (random.nextInt(5) != 0) continue;
                Vec3 at = world(ship, flame.at().add((random.nextDouble() - 0.5) * 0.5, 0.3 + 0.7 * flame.size(), (random.nextDouble() - 0.5) * 0.5), 1);
                mc.level.addParticle(flame.size() > 0.5f ? ParticleTypes.LARGE_SMOKE : ParticleTypes.SMOKE, at.x, at.y, at.z, 0, 0.03, 0);
                if (random.nextInt(4) == 0) mc.level.addParticle(ParticleTypes.SMALL_FLAME, at.x, at.y - 0.3, at.z, (random.nextDouble() - 0.5) * 0.04, 0.05, (random.nextDouble() - 0.5) * 0.04);
                if (random.nextInt(7) == 0) mc.level.playLocalSound(at.x, at.y, at.z, random.nextBoolean() ? SoundEvents.FIRE_AMBIENT : SoundEvents.CAMPFIRE_CRACKLE, SoundSource.BLOCKS, 0.4f + 0.7f * flame.size(), 0.7f + 0.4f * random.nextFloat(), false);
            }
        }
    }

    private static Vec3 world(ShipEntity ship, Vec3 local, float partial) {
        return ship.pose(partial).toWorld(ship.tilt(partial).apply(local));
    }

    /** At most two, and only those on the floor of the camera, or both in the open: their light knows nothing of walls. */
    static List<Fire> fires(ClientLevel level, float partial) {
        List<Fire> found = new ArrayList<>();
        Vec3 camera = Minecraft.getInstance().gameRenderer.mainCamera().position();
        for (ShipEntity ship : Ships.in(level)) {
            List<Fogo.Flame> flames = ship.antics().fogo().flames();
            if (flames.isEmpty() || !ship.isNear(camera)) continue;
            Vec3 l = ship.drawnAt(camera, partial);
            boolean open = !ShipModel.indoors(l.x, l.y, l.z);
            List<List<Fogo.Flame>> groups = new ArrayList<>();
            for (Fogo.Flame f : flames) {
                double up = l.y - f.at().y;
                if ((up < -0.5 || up > 2.6) && !(open && !ShipModel.indoors(f.at().x, f.at().y + 0.5, f.at().z))) continue;
                List<Fogo.Flame> group = null;
                for (List<Fogo.Flame> g : groups) if (g.getFirst().at().distanceTo(f.at()) < 3) group = g;
                if (group == null) groups.add(group = new ArrayList<>());
                group.add(f);
            }
            groups.sort(java.util.Comparator.comparingDouble(g -> -g.stream().mapToDouble(Fogo.Flame::size).sum()));
            float time = level.getGameTime() % 24000 + partial;
            for (List<Fogo.Flame> g : groups) {
                if (found.size() >= 2) return found;
                Vec3 sum = Vec3.ZERO;
                double much = 0;
                for (Fogo.Flame f : g) {
                    sum = sum.add(f.at().scale(f.size()));
                    much += f.size();
                }
                double k = found.size() * 2.1, flicker = 1 + 0.07 * Mth.sin((float) (time * 0.9 + k)) + 0.05 * Mth.sin((float) (time * 2.3 + k));
                found.add(new Fire(world(ship, sum.scale(1 / much).add(0, 0.7, 0), partial), (5 + Math.min(much, 6) * 0.9) * flicker, Math.min(1.4, 0.55 + 0.25 * much) * flicker));
            }
        }
        return found;
    }

    private static boolean isBlind(FogType type) {
        return type == FogType.WATER || type == FogType.LAVA || type == FogType.POWDER_SNOW;
    }

    static void onFogColor(ViewportEvent.ComputeFogColor event) {
        float t = Mth.lerp((float) event.getPartialTick(), oldThick, thick);
        if (t <= 0 || isBlind(event.getCamera().getFogType())) return;
        t = Math.min(1, t * 1.6f);
        event.setRed(Mth.lerp(t, event.getRed(), 0.075f));
        event.setGreen(Mth.lerp(t, event.getGreen(), 0.06f));
        event.setBlue(Mth.lerp(t, event.getBlue(), 0.05f));
    }

    static void onFog(ViewportEvent.RenderFog event) {
        float t = Mth.lerp((float) event.getPartialTick(), oldThick, thick);
        if (t <= 0 || isBlind(event.getCamera().getFogType())) return;
        // As with the fog at sea: distances count by how many times farther they are
        float from = Math.min(event.getFarPlaneDistance(), 60), end = (float) Math.exp(Mth.lerp(t, (float) Math.log(from), (float) Math.log(SIGHT)));
        event.setFarPlaneDistance(end);
        event.setNearPlaneDistance(Math.min(event.getNearPlaneDistance(), end * 0.1f));
    }
}
