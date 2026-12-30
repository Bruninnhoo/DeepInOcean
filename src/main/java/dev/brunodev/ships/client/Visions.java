package dev.brunodev.ships.client;

import dev.brunodev.ships.Afogado;
import dev.brunodev.ships.Apparition;
import dev.brunodev.ships.Coisa;
import dev.brunodev.ships.Imitador;
import dev.brunodev.ships.Mergulhador;
import dev.brunodev.ships.Olho;
import dev.brunodev.ships.Sanity;
import dev.brunodev.ships.ShipEntity;
import dev.brunodev.ships.ShipSounds;
import dev.brunodev.ships.Ships;
import dev.brunodev.ships.net.Mind;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * What this player sees and hears because they lose their mind, see {@link Sanity}. The server only says how sane they are; everything else is made up here, so nobody
 * else sees any of it, and no two of the crew see the same. None of it can hurt.
 */
public final class Visions {
    private static final net.minecraft.resources.Identifier OCTOPUS = dev.brunodev.ships.ShipsMod.id("textures/gui/polvo.png");
    private static final SoundEvent STEP = SoundEvents.METAL.stepSound().orElseThrow().value();
    /** What they think, going down past each of the marks. */
    private static final String[] THOUGHTS = {"Você ouviu isso?", "Nem tudo o que você vê está aqui.", "NÃO CONFIE NOS SEUS OLHOS."};
    private static final int NOTHING = 0, STANDS = 1, RUSHES = 2, GLIMPSE = 3, WAITS = 4;

    private static float mind = Sanity.FULL, stare, dread, swallowed;
    private static int depth, next = 400, time, beat;
    /** The one thing that is not there: what it does, for how long yet, and for how long it was looked at. */
    private static int kind, left, looked;
    private static @Nullable Vec3 at, oldAt;
    private static float yaw;
    /** Whose likeness the man has, the pipe that did not burst, the friend with the wrong face; and for how long. */
    private static int mimic, pipe = -1, gushes, faced = -1, faces;
    /** Steps right behind them: how many yet. */
    private static int steps;

    private Visions() {}

    static void receive(Mind it) {
        mind = it.sanity();
    }

    /** Does this one have the wrong face, for us? */
    static boolean isFaceless(int id) {
        return faced == id && faces > 0;
    }

    /** Is this one far enough gone to see a door where there is none? */
    static boolean seesDoor() {
        return mind < Imitador.SEES;
    }

    private static void clear() {
        kind = NOTHING;
        at = oldAt = null;
        pipe = faced = -1;
        steps = gushes = faces = 0;
    }

    static void reset() {
        clear();
        mind = Sanity.FULL;
        stare = dread = swallowed = 0;
        depth = 0;
    }

    static void tick() {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || mc.level == null) {
            reset();
            return;
        }
        if (mc.isPaused()) return;
        time++;
        ShipEntity ship = Ships.of(player);
        boolean out = !player.isAlive() || player.isSpectator();
        if (ship == null || out) {
            clear();
            swallowed = 0;
            stare = Math.max(0, stare - 0.05f);
            dread += (0 - dread) * 0.05f;
            return;
        }
        Vec3 feet = ship.pose().toLocal(player.position()), eye = ship.pose().toLocal(player.getEyePosition()), look = ship.pose().unrotate(player.getViewVector(1));
        RandomSource random = player.getRandom();
        gaze(ship, player, eye, look);
        Imitador.Status wall = ship.antics().haunting().imitador();
        swallowed = wall.isHere() && wall.victim() == player.getId() ? wall.sunk() : 0;
        Mergulhador.Status diver = ship.antics().haunting().mergulhador();
        if (diver.victim() == player.getId()) swallowed = 0.1f + 0.5f * (1 - diver.breath() / 100f);
        if (swallowed > 0 || ship.antics().haunting().pescador().victim() == player.getId()) dread = 1;
        // Breath, from behind it
        if (wall.isHere() && wall.victim() == -1 && seesDoor() && time % 70 == 0 && wall.place().at().distanceTo(feet) < 3.2) play(ship, wall.place().at().add(0, 1.2, 0), SoundEvents.PLAYER_BREATH, 0.25f);
        think(player);
        dread += (Math.clamp((55 - mind) / 55, 0, 1) - dread) * 0.05f;
        if (mind < Sanity.SHAKEN && --beat <= 0) {
            beat = (int) (18 + mind);
            player.playSound(SoundEvents.WARDEN_HEARTBEAT, 0.25f + 0.6f * dread, 1);
        }
        follow(ship, player, feet, look);
        vision(ship, player, feet, eye, look);
        if (gushes > 0) {
            if (gushes % 30 == 0) play(ship, Apparition.pipe(pipe), SoundEvents.WATER_AMBIENT, 1.2f);
            // From near it was whole all the time
            if (--gushes == 0 || Apparition.pipe(pipe).distanceTo(eye) < 2.5) {
                gushes = 0;
                pipe = -1;
            }
        }
        if (faces > 0 && --faces == 0) {
            // It changes back only while nobody looks
            if (player.level().getEntity(faced) instanceof AbstractClientPlayer mate && mate.getEyePosition().subtract(player.getEyePosition()).normalize().dot(player.getViewVector(1)) > 0.4) faces = 5;
            else faced = -1;
        }
        // While something really has them, they need no more than that
        if (mind >= Sanity.UNEASY || ship.isCaught(player.getId()) || --next > 0) return;
        next = mind < Sanity.LOST ? 160 + random.nextInt(260) : mind < Sanity.SHAKEN ? 300 + random.nextInt(400) : 500 + random.nextInt(600);
        begin(ship, player, feet, eye, look, random);
    }

    /** The eye in the sea draws them in. */
    private static void gaze(ShipEntity ship, LocalPlayer player, Vec3 eye, Vec3 look) {
        Olho.Status it = ship.antics().haunting().olho();
        boolean looks = false;
        if (it.at() != null && it.lids() > 0.3f) {
            Vec3 way = it.at().add(0, 1.5, 0).subtract(eye);
            looks = way.dot(look) > way.length() * 0.94 && Apparition.isFree(eye.subtract(0, 0.7, 0), eye.add(way).subtract(0, 0.7, 0));
        }
        if (looks && stare < 0.05f || looks && time % 70 == 0) player.playSound(ShipSounds.WHISPER.get(), 0.4f + 0.6f * stare, 0.9f + 0.2f * player.getRandom().nextFloat());
        stare = Math.clamp(stare + (looks ? 0.012f : -0.03f), 0, 1);
    }

    private static void think(LocalPlayer player) {
        int now = mind < Sanity.LOST ? 3 : mind < Sanity.SHAKEN ? 2 : mind < Sanity.UNEASY ? 1 : 0;
        if (now > depth) {
            player.sendOverlayMessage(Component.literal(THOUGHTS[now - 1]));
            next = Math.min(next, 60);
            depth = now;
        } else if (mind > (now == 0 ? Sanity.UNEASY : now == 1 ? Sanity.SHAKEN : Sanity.LOST) + 6) depth = now;
    }

    private static void play(ShipEntity ship, Vec3 at, SoundEvent sound, float volume) {
        Vec3 w = ship.pose().toWorld(at);
        ship.level().playLocalSound(w.x, w.y, w.z, sound, SoundSource.HOSTILE, volume, 0.9f + 0.2f * ship.level().getRandom().nextFloat(), false);
    }

    /** Somebody walks behind them, and stops when they turn around. */
    private static void follow(ShipEntity ship, LocalPlayer player, Vec3 feet, Vec3 look) {
        if (steps <= 0 || time % 9 != 0) return;
        steps--;
        Vec3 behind = look.multiply(-1, 0, -1).normalize().scale(1.4 + 0.45 * steps);
        play(ship, feet.add(behind), STEP, 0.7f);
        if (steps == 0 && mind < Sanity.SHAKEN) play(ship, feet.add(look.multiply(-1, 0, -1).normalize().scale(0.6)).add(0, 1.5, 0), ShipSounds.WHISPER.get(), 0.8f);
    }

    private static List<AbstractClientPlayer> mates(ShipEntity ship, LocalPlayer player) {
        return Minecraft.getInstance().level.players().stream().filter(p -> p != player && p.isAlive() && !p.isSpectator() && Ships.of(p) == ship).toList();
    }

    private static void begin(ShipEntity ship, LocalPlayer player, Vec3 feet, Vec3 eye, Vec3 look, RandomSource random) {
        List<AbstractClientPlayer> mates = mates(ship, player);
        // Alone aboard it is themselves that they see
        int likeness = mates.isEmpty() ? player.getId() : mates.get(random.nextInt(mates.size())).getId();
        int most = mind < Sanity.LOST ? 10 : mind < Sanity.SHAKEN ? 7 : 4;
        // The worse it is, the less often it is only a noise
        int what = random.nextInt(most);
        if (mind < Sanity.LOST) what = Math.max(what, random.nextInt(most));
        else if (mind < Sanity.SHAKEN && random.nextBoolean()) what = Math.max(what, random.nextInt(most));
        switch (what) {
            case 3 -> {
                if (appear(GLIMPSE, Apparition.spot(feet, eye, look, 5, 14, 0.35, 0.8, random), 100, feet)) {
                    mimic = likeness;
                    return;
                }
            }
            case 4 -> {
                if (appear(STANDS, Apparition.spot(feet, eye, look, 7, 16, 0.3, 1, random), 160, feet)) {
                    play(ship, at, ShipSounds.CLICKS.get(), 1);
                    return;
                }
            }
            case 5 -> {
                int i = gushes > 0 ? -1 : Apparition.pipe(ship, eye);
                if (i >= 0) {
                    pipe = i;
                    gushes = 400;
                    play(ship, Apparition.pipe(i), SoundEvents.IRON_GOLEM_DAMAGE, 1.5f);
                    play(ship, Apparition.pipe(i), SoundEvents.PLAYER_SPLASH_HIGH_SPEED, 1);
                    return;
                }
            }
            case 6 -> {
                lie(ship, player, feet, mates, random);
                return;
            }
            case 7 -> {
                if (appear(RUSHES, Apparition.spot(feet, eye, look, 7, 15, 0.45, 1, random), 200, feet)) {
                    play(ship, at, ShipSounds.HISS.get(), 1.6f);
                    return;
                }
            }
            case 8 -> {
                if (!mates.isEmpty() && faces == 0) {
                    faced = likeness;
                    faces = 200 + random.nextInt(200);
                    return;
                }
            }
            case 9 -> {
                // Right behind them
                if (appear(WAITS, Apparition.spot(feet, eye, look, 1.6, 3.5, -1, -0.6, random), 300, feet)) {
                    mimic = likeness;
                    play(ship, at.add(0, 1.6, 0), ShipSounds.WHISPER.get(), 1);
                    return;
                }
            }
            default -> {}
        }
        noise(ship, feet, look, random);
    }

    private static void noise(ShipEntity ship, Vec3 feet, Vec3 look, RandomSource random) {
        Vec3 behind = feet.add(look.multiply(-1, 0, -1).normalize().scale(3)), about = feet.add(random.nextInt(13) - 6, 1.5, random.nextInt(13) - 6);
        switch (random.nextInt(6)) {
            case 0, 1 -> steps = 4 + random.nextInt(4);
            case 2 -> play(ship, about, ShipSounds.KNOCK.get(), 1.4f);
            case 3 -> play(ship, behind.add(0, 1.6, 0), ShipSounds.WHISPER.get(), 1);
            case 4 -> play(ship, about, SoundEvents.IRON_DOOR_CLOSE, 0.8f);
            default -> play(ship, behind, ShipSounds.CLICKS.get(), 0.7f);
        }
    }

    /** Bad news that nobody else got. */
    private static void lie(ShipEntity ship, LocalPlayer player, Vec3 feet, List<AbstractClientPlayer> mates, RandomSource random) {
        if (!mates.isEmpty() && random.nextBoolean()) {
            play(ship, new Vec3(random.nextBoolean() ? 9 : -9, 4, feet.z), SoundEvents.PLAYER_SPLASH_HIGH_SPEED, 1.5f);
            player.sendOverlayMessage(Component.literal(mates.get(random.nextInt(mates.size())).getName().getString().toUpperCase(Locale.ROOT) + " CAIU NO MAR!"));
            return;
        }
        play(ship, feet.add(0, 2, 2), ShipSounds.ALARM.get(), 0.6f);
        player.sendOverlayMessage(Component.literal(random.nextBoolean() ? "ALGUMA COISA ENTROU NO NAVIO!" : "O CASCO ESTÁ ABRINDO! SAIAM DO PORÃO!"));
    }

    private static boolean appear(int what, @Nullable Vec3 where, int ticks, Vec3 feet) {
        if (where == null || kind != NOTHING) return false;
        kind = what;
        at = oldAt = where;
        left = ticks;
        looked = 0;
        yaw = towards(feet.subtract(where));
        return true;
    }

    private static float towards(Vec3 way) {
        return (float) Math.toDegrees(Math.atan2(way.x, way.z));
    }

    private static void vision(ShipEntity ship, LocalPlayer player, Vec3 feet, Vec3 eye, Vec3 look) {
        if (kind == NOTHING) return;
        oldAt = at;
        Vec3 way = feet.subtract(at).multiply(1, 0, 1), sight = at.add(0, 1.4, 0).subtract(eye);
        double far = way.length(), seen = sight.dot(look) / Math.max(0.1, sight.length());
        boolean gone = --left <= 0 || Math.abs(feet.y - at.y) > 1.5;
        yaw += Mth.wrapDegrees(towards(way) - yaw) * 0.3f;
        switch (kind) {
            // Never there when one looks properly
            case GLIMPSE -> {
                if (seen > 0.9) looked++;
                gone |= looked > 6 || far < 4;
            }
            case STANDS -> {
                if (seen > 0.8) looked++;
                gone |= looked > 60 || far < 4.5;
            }
            // There until they turn around, and then for a moment too long
            case WAITS -> {
                if (seen > 0.6) looked++;
                gone |= looked > 12 || far > 5;
            }
            default -> {
                if (seen > 0.6) looked++;
                // It lets them see it first
                if (gone) break;
                if (looked < 14) return;
                Vec3 to = at.add(way.normalize().scale(Math.min(far, 0.34)));
                if (far < 1.1) {
                    play(ship, eye, ShipSounds.SHRIEK.get(), 1.6f);
                    dread = 1;
                    gone = true;
                } else if (Apparition.isFree(at, to)) at = to;
                else gone = true;
            }
        }
        if (!gone) return;
        kind = NOTHING;
        at = oldAt = null;
    }

    /** What the ship has to draw for us alone. */
    static void extract(ShipEntity ship, ShipRenderState state, float partial) {
        LocalPlayer player = Minecraft.getInstance().player;
        state.falseThing = null;
        state.falseMan = null;
        state.falseFigure = null;
        if (player == null || Ships.of(player) != ship) return;
        if (gushes > 0) state.pipes = Apparition.burst(state.pipes, pipe);
        if (kind == NOTHING || at == null) return;
        Vec3 where = oldAt == null ? at : oldAt.lerp(at, partial);
        if (kind == STANDS || kind == RUSHES) {
            boolean runs = kind == RUSHES && looked >= 14;
            state.falseThing = new Coisa.Status(where, yaw, 0, runs ? Coisa.LUNGES : Coisa.STILL, 1.1f, -1, 0, Vec3.ZERO);
            state.falseStance = runs ? new ShipEntity.Stance(1, 1, 0.85f, 0) : new ShipEntity.Stance(0.04f, 1, 0, 0);
        } else {
            state.falseMan = new Afogado.Status(where, yaw, kind == WAITS && looked > 5 ? Afogado.SHOWN : Afogado.WALKS, mimic, -1, 0, Vec3.ZERO);
            state.falseFigure = DrownedFigure.of(ship.level(), state.falseMan, state.time);
            state.falseFigure.walkAnimationSpeed = 0;
        }
    }

    /** The dark creeps in from the edges, in time with the heart. */
    static void draw(GuiGraphicsExtractor g) {
        octopus(g);
        if (swallowed > 0.25f) g.fill(0, 0, g.guiWidth(), g.guiHeight(), (int) (Math.min(1, (swallowed - 0.25f) * 2.2f) * 250) << 24 | 0x0A0203);
        float pulse = 0.85f + 0.15f * Mth.sin(time * 0.17f), much = Math.max(dread * pulse, stare);
        if (much < 0.02f) return;
        int w = g.guiWidth(), h = g.guiHeight(), n = 14;
        for (int i = 0; i < n; i++) {
            // Thin frames one inside the other
            float t = 1 - i / (float) n;
            int alpha = (int) (much * 215 * t * t), x = i * w / 5 / n, y = i * h / 4 / n, x1 = (i + 1) * w / 5 / n, y1 = (i + 1) * h / 4 / n, color = alpha << 24 | (stare > dread ? 0x0A0600 : 0x050005);
            g.fill(x, y, w - x, y1, color);
            g.fill(x, h - y1, w - x, h - y, color);
            g.fill(x, y1, x1, h - y1, color);
            g.fill(w - x1, y1, w - x, h - y1, color);
        }
    }

    /** An octopus on the face, from below. It never holds still. */
    private static void octopus(GuiGraphicsExtractor g) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || !mc.options.getCameraType().isFirstPerson()) return;
        dev.brunodev.ships.ShipEntity ship = dev.brunodev.ships.Ships.of(mc.player);
        if (ship == null || !ship.antics().intruso().blinds(mc.player.getId())) return;
        float t = mc.player.tickCount + g.deltaTracker().getGameTimeDeltaPartialTick(false), pulled = ship.antics().intruso().work() / 100f;
        // The further they are with it, the more it slides off
        int w = (int) (g.guiWidth() * (1.16f + 0.03f * Mth.sin(t * 0.11f))), h = (int) (g.guiHeight() * (1.16f + 0.03f * Mth.cos(t * 0.13f)));
        int x = (g.guiWidth() - w) / 2 + (int) (6 * Mth.sin(t * 0.07f) + 5 * pulled * Mth.sin(t * 1.9f)), y = (g.guiHeight() - h) / 2 - (int) (pulled * pulled * g.guiHeight() * 0.35f);
        g.blit(net.minecraft.client.gui.GuiPipeline.TEXTURED, OCTOPUS, x, y, 0, 0, w, h, w, h);
    }
}
