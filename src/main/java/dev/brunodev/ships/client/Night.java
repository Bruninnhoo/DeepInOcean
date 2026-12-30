package dev.brunodev.ships.client;

import dev.brunodev.ships.world.SeaGenerator;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.state.LightmapRenderState;
import net.minecraft.client.renderer.state.level.SkyRenderState;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.FogType;
import net.neoforged.neoforge.client.event.ViewportEvent;
import org.joml.Vector3f;

/** Nights at sea are really dark: next to nothing from the sky, less help from the brightness setting, and a black haze not far from the ship. */
public final class Night {
    /** Sky light the game leaves for the night, of 1 by day. */
    private static final float GAME = 0.24f;
    /** What is left of it here, at new moon and at full moon. */
    private static final float NEW_MOON = 0.035f, FULL_MOON = 0.085f;
    /** Blocks one sees, in clear weather and in rain. */
    private static final float SIGHT = 76, SIGHT_IN_RAIN = 48;

    private Night() {}

    /** 0 by day, 1 at night, and in between at dusk or under a thunderstorm. Lightning is day for a moment. */
    public static float depth(float partial) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.level.dimension() != Level.OVERWORLD && mc.level.dimension() != SeaGenerator.DIMENSION || mc.player != null && mc.player.hasEffect(MobEffects.NIGHT_VISION)) return 0;
        float light = mc.gameRenderer.mainCamera().attributeProbe().getValue(EnvironmentAttributes.SKY_LIGHT_FACTOR, partial);
        float d = Math.clamp((1 - light) / (1 - GAME), 0, 1);
        return d * d;
    }

    private static float mix(float from, float to, float t) {
        return from + (to - from) * t;
    }

    /** Only right after the game worked it out anew: it keeps the last one in between. */
    public static void darken(LightmapRenderState state, float partial) {
        float d = depth(partial);
        if (d <= 0) return;
        Camera camera = Minecraft.getInstance().gameRenderer.mainCamera();
        int phase = camera.attributeProbe().getValue(EnvironmentAttributes.MOON_PHASE, partial).index();
        float moon = Math.abs(phase - 4) / 4f;
        state.skyFactor = mix(state.skyFactor, mix(NEW_MOON, FULL_MOON, moon), d);
        // Colder and grayer than the game's blue
        state.skyLightColor = new Vector3f(state.skyLightColor).lerp(new Vector3f(0.62f, 0.72f, 0.95f), d);
        state.ambientColor = new Vector3f(state.ambientColor).mul(mix(1, 0.3f, d));
        state.brightness *= mix(1, 0.4f, d);
    }

    public static void darken(SkyRenderState state, float partial) {
        float d = depth(partial), fog = Mist.thick(partial);
        if (fog > 0) {
            state.starBrightness *= 1 - fog;
            state.rainBrightness *= 1 - fog;   // sun and moon
            if (state.skyColor != null) state.skyColor = new Vector3f(state.skyColor).mul(mix(1, 0.4f, d)).lerp(Mist.color(partial, Minecraft.getInstance().gameRenderer.mainCamera().position(), d), fog);
        }
        if (d <= 0) return;
        state.starBrightness *= mix(1, 0.45f, d);
        if (fog <= 0 && state.skyColor != null) state.skyColor = new Vector3f(state.skyColor).mul(mix(1, 0.4f, d));
    }

    static void onFogColor(ViewportEvent.ComputeFogColor event) {
        float partial = (float) event.getPartialTick(), d = depth(partial), fog = Mist.thick(partial);
        FogType type = event.getCamera().getFogType();
        if (d <= 0 && fog <= 0 || type == FogType.LAVA || type == FogType.POWDER_SNOW) return;
        boolean water = type == FogType.WATER;
        float keep = mix(1, water ? 0.2f : 0.5f, d), r = event.getRed() * keep, g = event.getGreen() * keep, b = event.getBlue() * keep;
        float gray = (r + g + b) / 3, less = water ? 0 : 0.5f * d;
        Vector3f mist = Mist.color(partial, event.getCamera().position(), d);
        if (water) fog = 0;
        event.setRed(mix(mix(r, gray, less), mist.x, fog));
        event.setGreen(mix(mix(g, gray, less), mist.y, fog));
        event.setBlue(mix(mix(b, gray, less), mist.z, fog));
    }

    static void onFog(ViewportEvent.RenderFog event) {
        float partial = (float) event.getPartialTick(), d = depth(partial), fog = Mist.thick(partial);
        ClientLevel level = Minecraft.getInstance().level;
        if (d <= 0 && fog <= 0 || level == null || event.getType() != FogType.ATMOSPHERIC) return;
        float sight = mix(SIGHT, SIGHT_IN_RAIN, level.getRainLevel(partial)), end = event.getFarPlaneDistance();
        if (fog > 0) {
            float open = end > sight ? (float) Math.exp(mix((float) Math.log(end), (float) Math.log(sight), d)) : end, far = Mist.sight(partial, event.getCamera().position());
            if (open > far) open = (float) Math.exp(mix((float) Math.log(open), (float) Math.log(far), fog));
            event.setFarPlaneDistance(open);
            event.setNearPlaneDistance(Math.min(event.getNearPlaneDistance(), Mist.near(partial)));
            return;
        }
        if (end <= sight) return;
        // By dusk it closes in step by step: distances count by how many times farther they are
        event.setFarPlaneDistance((float) Math.exp(mix((float) Math.log(end), (float) Math.log(sight), d)));
        event.setNearPlaneDistance(mix(event.getNearPlaneDistance(), Math.min(event.getNearPlaneDistance(), 4), d));
    }
}
