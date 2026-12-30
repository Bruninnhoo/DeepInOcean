package dev.brunodev.ships.client;

import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.buffers.Std140SizeCalculator;
import dev.brunodev.ships.Grande;
import dev.brunodev.ships.Leviathan;
import dev.brunodev.ships.Lamps;
import dev.brunodev.ships.ShipEntity;
import dev.brunodev.ships.ShipModel.P;
import dev.brunodev.ships.ShipPose;
import dev.brunodev.ships.Sea;
import dev.brunodev.ships.Ships;
import dev.brunodev.ships.ShipsMod;
import dev.brunodev.ships.Waves;
import dev.brunodev.ships.mixin.AtlasSize;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.data.AtlasIds;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;
import org.jspecify.annotations.Nullable;

/** What the water shader has to know: how rough the sea is, and the big wave. Follows the nearest ship. */
public final class ClientSea {
    /** What we add to the game's own globals (globals.glsl). */
    public static final int SIZE = new Std140SizeCalculator().putVec4().putVec4().putVec4().putVec4().putVec4().putVec4().putVec4().putVec4().putVec4().get() + Torches.SIZE;
    private static float sea = Waves.CALM, oldSea = Waves.CALM;

    /** Where the waves go, see {@link dev.brunodev.ships.Tide}; it stays when the ship is out of sight. */
    private static float tide, oldTide;
    /** The shadow below the sea: how dark, and where it was last: x, where it heads in radians, z. */
    private static float shade, oldShade;
    private static Vec3 under = Vec3.ZERO;
    private static double height;

    private static final Identifier WATER = ShipsMod.id("block/sea"), FOAM = ShipsMod.id("block/sea_foam");

    /** Sodium draws the water by itself, without our shader. */
    private static final boolean FLAT = ModList.get().isLoaded("sodium");

    private ClientSea() {}

    private static @Nullable ShipEntity nearest(ClientLevel level, Vec3 to) {
        ShipEntity best = null;
        for (ShipEntity ship : Ships.in(level)) {
            if (ship.latest() != null && (best == null || ship.distanceToSqr(to) < best.distanceToSqr(to))) best = ship;
        }
        return best;
    }

    static void tick(ClientLevel level, Vec3 camera) {
        ShipEntity ship = nearest(level, camera);
        oldShade = shade;
        float dark = ship == null ? 0 : ship.haunt(1).huge().shade();
        shade = ship == null ? 0 : shade + Math.clamp(dark - shade, -0.02f, 0.04f);
        oldSea = sea;
        sea += ((ship == null ? Waves.CALM : ship.sea()) - sea) * 0.05f;
        oldTide = tide;
        if (ship != null) tide = Mth.rotLerp(0.1f, tide, ship.tide());
        Spray.tick(level, camera, sea);
        ShipNoise.tick(level, camera, sea);
    }

    /** The same sea for whatever floats in it; null when another mod draws the water, and draws it flat. */
    public static Sea.@Nullable Now now(float partial) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null || FLAT) return null;
        ShipEntity ship = nearest(level, Minecraft.getInstance().gameRenderer.mainCamera().position());
        float rough = oldSea + (sea - oldSea) * Math.min(partial, 1);
        return ship == null ? new Sea.Now(level.getGameTime() % Waves.DAY + Math.min(partial, 1), rough, tide(partial), null, null, 0)
            : new Sea.Now(ship.waveClock(partial), rough, tide(partial), ship, ship.pose(Math.min(partial, 1)), ship.swellAge(partial));
    }

    private static float tide(float partial) {
        return Mth.rotLerp(Math.min(partial, 1), oldTide, tide);
    }

    public static void write(Std140Builder data, Vec3 camera, float partial) {
        ship(data, camera, partial);
        Torches.write(data, camera, partial);
    }

    private static void ship(Std140Builder data, Vec3 camera, float partial) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) {
            for (int i = 0; i < 9; i++) data.putVec4(0, 0, 0, 0);
            return;
        }
        ShipEntity ship = nearest(level, camera);
        double time = ship == null ? level.getGameTime() % Waves.DAY + partial : ship.waveClock(partial);
        data.putVec4((float) (time / Waves.DAY), oldSea + (sea - oldSea) * partial, ship == null ? 0 : (float) ship.speed(), ship == null ? 0 : ship.bend());
        if (ship == null) {
            data.putVec4(0, 0, 0, 0).putVec4(0, 0, 0, 0);   // no direction: no ship, no wake
            textures(data, partial);
            data.putVec4(0, 0, 0, 0).putVec4(0, 0, 0, 0).putVec4(0, 0, 0, 0).putVec4(0, 0, 0, 0);
            return;
        }
        ShipPose pose = ship.pose(partial);
        double yaw = Math.toRadians(pose.yaw());
        data.putVec4((float) (pose.x() - camera.x), (float) (pose.z() - camera.z), (float) Math.sin(yaw), (float) Math.cos(yaw));
        float age = ship.swellAge(partial);
        Vec3 from = ship.swellFrom();
        data.putVec4((float) Waves.crest(age, ship.swellReach()), (float) from.x, (float) from.z, from == Vec3.ZERO ? 0 : (float) Waves.swellHeight(age, ship.sea(), ship.swellReach()));
        textures(data, partial);
        lamps(data, ship, camera, partial);
        shadow(data, ship, camera, partial);
    }

    /** What swims below the ship. It comes and goes slowly, whatever the server says. */
    private static void shadow(Std140Builder data, ShipEntity ship, Vec3 camera, float partial) {
        Grande.Status it = ship.haunt(partial).huge();
        if (it.at() != null) {
            Vec3 at = ship.pose(partial).toWorld(it.at());
            double yaw = Math.toRadians(it.yaw());
            Vec3 heads = ship.pose(partial).rotate(new Vec3(Math.sin(yaw), 0, Math.cos(yaw)));
            height = at.y;
            under = new Vec3(at.x, Math.atan2(heads.x, heads.z), at.z);
        }
        float shade = Mth.lerp(partial, oldShade, ClientSea.shade);
        data.putVec4((float) (under.x - camera.x), (float) (under.z - camera.z), (float) under.y, shade);
        double beat = (ship.level().getGameTime() % 24000 + partial) * Leviathan.BEAT;
        data.putVec4((float) (height - camera.y), (float) (beat % (2 * Math.PI)), 0, 0);
    }

    /** The searchlights lean with the ship. Both together are one light here. */
    private static void lamps(Std140Builder data, ShipEntity ship, Vec3 camera, float partial) {
        float power = ship.lampPower() * Night.depth(partial);
        P aim = Lamps.AIM, lamp = Lamps.SEARCHLIGHTS.get(0);
        ShipPose pose = ship.pose(partial);
        Vec3 at = pose.toWorld(ship.tilt(partial).apply(new Vec3(0, lamp.y(), lamp.z()))).subtract(camera);
        Vec3 to = pose.toWorld(ship.tilt(partial).apply(new Vec3(aim.x(), lamp.y() + aim.y(), lamp.z() + aim.z()))).subtract(camera).subtract(at);
        // In fog the beam ends right there: it must not show the water around a rock
        data.putVec4((float) at.x, (float) at.y, (float) at.z, power * (1 - Mist.thick(partial))).putVec4((float) to.x, (float) to.y, (float) to.z, power);
    }

    /** They are bigger than a block, so the shader looks them up in the atlas by itself. */
    private static void textures(Std140Builder data, float partial) {
        TextureAtlas atlas = Minecraft.getInstance().getAtlasManager().getAtlasOrThrow(AtlasIds.BLOCKS);
        AtlasSize size = (AtlasSize) atlas;
        TextureAtlasSprite water = atlas.getSprite(WATER), foam = atlas.getSprite(FOAM);
        data.putVec4(Math.round(water.getU0() * size.ships$width()), Math.round(water.getV0() * size.ships$height()),
            Math.round(foam.getU0() * size.ships$width()), Math.round(foam.getV0() * size.ships$height()));
        data.putVec4(size.ships$smallest(), (float) Waves.eighths(tide(partial)), 0, 0);
    }
}
