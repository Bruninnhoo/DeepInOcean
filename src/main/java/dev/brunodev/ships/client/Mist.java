package dev.brunodev.ships.client;

import dev.brunodev.ships.Nevoeiro;
import dev.brunodev.ships.PedraBody;
import dev.brunodev.ships.Sea;
import dev.brunodev.ships.ShipEntity;
import dev.brunodev.ships.ShipModel;
import dev.brunodev.ships.ShipSounds;
import dev.brunodev.ships.Ships;
import dev.brunodev.ships.ShipsMod;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

/** The fog as one sees and hears it, see {@link Nevoeiro}: how far, what color, the sea against the rocks, and what the lookout shouts. */
final class Mist {
    /** Blocks one sees: from the bow; elsewhere aboard with the lamps burning, whose light the fog throws back, and without them; and from below the bridge, indoors. */
    private static final float BOW = 56, LIT = 15, UNLIT = 24, INDOORS = 34;
    private static float thick, oldThick, bow, oldBow;

    private Mist() {}

    private static @Nullable ShipEntity ship(@Nullable ClientLevel level, Vec3 camera) {
        ShipEntity best = null;
        if (level != null) for (ShipEntity ship : Ships.in(level)) {
            if (ship.latest() != null && ship.distanceToSqr(camera) < 130 * 130 && (best == null || ship.distanceToSqr(camera) < best.distanceToSqr(camera))) best = ship;
        }
        return best;
    }

    /** 0 to 1. */
    static float thick(float partial) {
        return Mth.lerp(partial, oldThick, thick);
    }

    static float sight(float partial, Vec3 camera) {
        ShipEntity ship = ship(Minecraft.getInstance().level, camera);
        if (ship == null) return UNLIT;
        Vec3 l = ship.drawnAt(camera, partial);
        if (ShipModel.inside(l.x, l.y, l.z)) return 200;
        if (l.y < ShipModel.BRIDGE && ShipModel.indoors(l.x, l.y, l.z)) return INDOORS;
        return Mth.lerp(Mth.lerp(partial, oldBow, bow), Mth.lerp(ship.lampPower(), UNLIT, LIT), BOW);
    }

    /** Where it begins: from the bow the nearest rocks stand out. */
    static float near(float partial) {
        return Mth.lerp(Mth.lerp(partial, oldBow, bow), 4, 14);
    }

    /** @param night see Night.depth */
    static Vector3f color(float partial, Vec3 camera, float night) {
        ShipEntity ship = ship(Minecraft.getInstance().level, camera);
        float lamps = ship == null ? 0 : ship.lampPower() * (1 - 0.6f * Mth.lerp(partial, oldBow, bow));
        return new Vector3f(0.62f, 0.66f, 0.68f).lerp(new Vector3f(0.1f, 0.112f, 0.122f).lerp(new Vector3f(0.18f, 0.185f, 0.175f), lamps), night);
    }

    static void tick() {
        Minecraft mc = Minecraft.getInstance();
        oldThick = thick;
        oldBow = bow;
        LocalPlayer player = mc.player;
        if (mc.level == null || player == null) {
            thick = 0;
            return;
        }
        Vec3 camera = mc.gameRenderer.mainCamera().position();
        ShipEntity ship = ship(mc.level, camera);
        Nevoeiro.Status it = ship == null ? Nevoeiro.Status.CLEAR : ship.antics().nevoeiro();
        thick += Math.clamp(it.thick() - thick, -0.03f, 0.03f);
        if (ship == null || it.thick() <= 0) return;
        // Clearer step by step on the way to the bow
        Vec3 l = ship.drawnAt(camera, 1);
        float ahead = l.y < ShipModel.FORE_DECK ? 0 : (float) Math.clamp((l.z - 15) / 8, 0, 1);
        bow += (ahead * ahead * (3 - 2 * ahead) - bow) * 0.15f;
        if (!mc.isPaused()) for (Nevoeiro.Rock rock : it.rocks()) surf(mc.level, player, rock, camera, it);
    }

    /** The sea breaks against it: that is what the helm hears of a rock before anybody sees it. */
    private static void surf(ClientLevel level, LocalPlayer player, Nevoeiro.Rock rock, Vec3 camera, Nevoeiro.Status it) {
        double far = Math.hypot(rock.x() - camera.x, rock.z() - camera.z);
        if (far > 64 || !it.isThick()) return;
        RandomSource random = level.getRandom();
        if (random.nextInt(45) == 0) level.playLocalSound(rock.x(), it.water() + 1, rock.z(), ShipSounds.SLAP.get(), SoundSource.WEATHER, 3.2f, 0.6f + 0.2f * random.nextFloat(), false);
        for (int i = 0; i < 3; i++) {
            double a = random.nextDouble() * 2 * Math.PI, r = PedraBody.edge(rock.seed(), a) + 0.2;
            Vec3 at = new Vec3(rock.x() + Math.cos(a) * r, it.water(), rock.z() + Math.sin(a) * r);
            Sea.Wave wave = Sea.at(level, at, 1);
            if (wave != null) level.addParticle(ShipsMod.SPRAY.get(), at.x, wave.flat() + wave.rise() + 0.1, at.z, Math.cos(a) * 0.06, 0.1 + random.nextDouble() * 0.16, Math.sin(a) * 0.06);
        }
        // Swimmers do not get into it
        double dx = player.getX() - rock.x(), dz = player.getZ() - rock.z(), d = Math.hypot(dx, dz), in = PedraBody.edge(rock.seed(), Math.atan2(dz, dx)) + 0.4 - d;
        if (in > 0 && d > 0.01 && player.getY() < it.water() + 2 && Ships.of(player) == null) player.setDeltaMovement(player.getDeltaMovement().add(dx / d * Math.min(in, 1) * 0.25, 0, dz / d * Math.min(in, 1) * 0.25));
    }

    /** What the lookout shouts, for everybody aboard, as big as it was loud. */
    static void draw(GuiGraphicsExtractor g) {
        Minecraft mc = Minecraft.getInstance();
        ShipEntity ship = mc.player == null ? null : Ships.of(mc.player);
        if (ship == null) return;
        Nevoeiro.Status it = ship.antics().nevoeiro();
        if (it.call() == 0) return;
        String text = switch (it.call()) {
            case Nevoeiro.LEFT -> "<<<  PEDRA À ESQUERDA!";
            case Nevoeiro.RIGHT -> "PEDRA À DIREITA!  >>>";
            case Nevoeiro.AHEAD -> "PEDRA BEM À FRENTE!";
            default -> "PEDRA ATRÁS!";
        };
        Font font = mc.font;
        var by = mc.level.getEntity(it.who());
        int y = g.guiHeight() / 5;
        g.pose().pushMatrix();
        g.pose().translate(g.guiWidth() / 2f, y);
        g.pose().scale(2, 2);
        g.centeredText(font, text, 0, 0, it.call() == Nevoeiro.AHEAD ? 0xFFFF5030 : 0xFFFFC040);
        g.pose().popMatrix();
        if (by != null) g.centeredText(font, by.getName().getString() + ", na proa", g.guiWidth() / 2, y + 21, 0xFFC8D0CC);
    }
}
