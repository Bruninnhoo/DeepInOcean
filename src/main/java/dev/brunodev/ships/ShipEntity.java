package dev.brunodev.ships;

import dev.brunodev.ships.net.ShipSync;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.util.Prediction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jspecify.annotations.Nullable;

/**
 * A ship. It moves after every other entity has ticked (see {@link ShipTicker}) and then carries whoever is aboard,
 * so ship and riders always move in the same step.
 */
public class ShipEntity extends Entity {
    public static final int MAX_THROTTLE = 3;
    public static final String CHART = "chart";
    private static final double TOP_SPEED = 0.35;   // blocks per tick
    /** Faster than the first step of the throttle: whoever comes in slowly may touch the quay. */
    private static final double CRASH = 0.14;
    private static final float TOP_TURN = 0.5f;     // degrees per tick
    public static final int WARNING = Waves.WARNING;
    /** Weaker than this, a big wave throws nobody down anymore. */
    private static final float STEADY = 0.4f;

    // Same on both sides
    private double speed;
    private float turn;
    /** Time of day by the level's clock, which the sea around the ship follows too. */
    private float waveTime;
    private float sea = 0.3f;
    /** Where the water goes (see {@link Tide}), and how fast it carries the ship along, in blocks per tick. */
    private float tide, drift;
    /** How the last big wave rocks the ship, see {@link Tilt.Swell}. */
    private double beam = 1;
    private float kick;
    private Tilt tilt = Tilt.NONE;
    private Tilt oldTilt = Tilt.NONE;
    private final Slam slam = new Slam();
    private final Map<Integer, Rider> riders = new HashMap<>();

    // Server
    private int throttle;
    private int rudder;
    private int helmsman = -1;
    /** Ticks until a big wave hits; 0: none in sight. */
    private int waveIn;
    /** Who lost their footing. */
    private final Map<Integer, Down> fallen = new HashMap<>();
    /** Who this wave already threw down once. */
    private final java.util.Set<Integer> thrown = new java.util.HashSet<>();
    /** Who was already knocked over by someone else since this wave: once is funny, being kept down is not. */
    private final java.util.Set<Integer> bowled = new java.util.HashSet<>();

    private static final class Down {
        private final ShipSync.Fall fall;
        private int ticks;
        /** Where they were a tick ago, in ship space. */
        private Vec3 last;

        Down(ShipSync.Fall fall, int ticks, Vec3 last) {
            this.fall = fall;
            this.ticks = ticks;
            this.last = last;
        }
    }

    private final Tide tides = new Tide();
    private final FishingNet net = new FishingNet();
    private final Machinery machinery = new Machinery(random);
    private final Leaks leaks = new Leaks();
    private final Catch fish = new Catch();
    private final Slick slick = new Slick();
    private final Galley galley = new Galley();
    private final Toilet toilet = new Toilet();
    private final Gull gull = new Gull();
    private final Contract contract = new Contract();
    private final Anchor anchor = new Anchor();
    private final Snare snare = new Snare();
    private final Cooler cooler = new Cooler();
    private final Carranca carranca = new Carranca();
    private final Intruso intruso = new Intruso();
    private final Nevoeiro nevoeiro = new Nevoeiro();
    private final Caranguejos caranguejos = new Caranguejos();
    private final Carga carga = new Carga();
    private final Fogo fogo = new Fogo();
    private final Lifebuoy lifebuoy = new Lifebuoy();
    private final Haunting haunting = new Haunting();
    private final Shark shark = new Shark();
    private final Trouble trouble = new Trouble();
    private final Doors doors = new Doors();
    /** What a click may name besides the fixed parts of the ship. */
    private static final java.util.Set<BlockPos> LOOSE = java.util.Set.of(Leaks.PLATE, Catch.TUNA, Catch.HIT, Slick.SPOT, Toilet.DOOR, Carranca.IT, Lifebuoy.THROW, Intruso.IT, Imitador.IT, Pescador.LINE, Mergulhador.HOSE, Carga.IT, Fogo.IT, Nevoeiro.SHOUT);
    /** Fish in the tank. */
    private int cargo;
    /** What a fish aboard brings beyond the usual price, on average: those from far out are worth more. */
    private float worth;
    /** The fishing ground they are bound for, see SeaMap; -1: the port. */
    private int course = -1;
    private int age;
    /** Ticks until another crash counts. */
    private int bruised;
    /** Where the plants were last cleared. */
    private @Nullable Vec3 mowed;
    private float mowedYaw;

    /** Ticks since the big wave hit, negative while it comes; and from where, in the world. Zero: there is none. */
    private float swellAge;
    private Vec3 swellFrom = Vec3.ZERO;

    // Client
    private float line;
    private float oldLine;
    /** Of the anchor, as drawn. */
    private float chain, oldChain;
    /** Notch of the engine lever, as drawn. */
    private float lever, oldLever;
    private float oldTurn;
    private @Nullable ShipSync latest;
    private @Nullable Burden plate, oldPlate, tuna, oldTuna;
    /** How far the lid of the crate is open. */
    private float lid, oldLid;
    private Galley.Status pan = Galley.Status.EMPTY, oldPan = pan;
    private Gull.Status bird = Gull.Status.AWAY, oldBird = bird;
    private Carranca.Status idol = Carranca.Status.NONE, oldIdol = idol;
    private Intruso.Status wrong = Intruso.Status.NONE, oldWrong = wrong;
    private Caranguejos.Status crabs = Caranguejos.Status.NONE, oldCrabs = crabs;
    private Carga.Status freight = Carga.Status.NONE, oldFreight = freight;
    private Haunting.Status haunt = Haunting.Status.NONE, oldHaunt = haunt;
    private Stance stance = Stance.LOW, oldStance = stance;
    private Shark.Status jaws = Shark.Status.NONE, oldJaws = jaws;
    private Lifebuoy.Status rings = Lifebuoy.Status.NONE, oldRings = rings;
    /** How far the toilet's door is open. */
    private float door = 1, oldDoor = 1;
    /** The same for all the others, and last the hatch. */
    private final float[] leaves = new float[ShipModel.DOORS.size() + 1], oldLeaves = new float[leaves.length], grips = new float[ShipModel.DOORS.size()], oldGrips = new float[grips.length];
    private ShipPose drawnFrom = new ShipPose(0, 0, 0, 0);

    public ShipEntity(EntityType<? extends ShipEntity> type, Level level) {
        super(type, level);
        this.noPhysics = true;
        this.blocksBuilding = false;
    }

    public ShipPose pose() {
        return new ShipPose(getX(), getY(), getZ(), getYRot());
    }

    /** Where the ship is drawn between two ticks. */
    public ShipPose pose(float partial) {
        return drawnFrom.lerp(pose(), partial);
    }

    /** The clock of the waves; on the client, as drawn. */
    public double waveClock(float partial) {
        return waveTime - 1 + partial;
    }

    public float swellAge(float partial) {
        return swellAge - 1 + partial;
    }

    /** From the middle of the ship to where the hull meets the big wave. */
    public double swellReach() {
        Vec3 from = pose().unrotate(swellFrom);
        return swellFrom == Vec3.ZERO ? 6 : Tilt.reach(from.x, from.z);
    }

    private Tilt.Swell swell() {
        Vec3 from = pose().unrotate(swellFrom);
        return new Tilt.Swell(from.x, from.z, swellAge, beam);
    }

    /** Where the water goes, in degrees from +X towards +Z. */
    public float tide() {
        return tide;
    }

    public Tide tides() {
        return tides;
    }

    public Vec3 swellFrom() {
        return swellFrom;
    }

    /** The sea hitting the hull. */
    public Slam slam() {
        return slam;
    }

    public Tilt tilt(float partial) {
        return oldTilt.lerp(tilt, partial);
    }

    public Map<Integer, Rider> riders() {
        return riders;
    }

    public int helmsman() {
        return helmsman;
    }

    public int throttle() {
        return throttle;
    }

    public double speed() {
        return speed;
    }

    /** How much its course bends: change of direction per block, in radians. */
    public float bend() {
        return Math.abs(speed) < 0.02 ? 0 : (float) Math.clamp(Math.toRadians(turn) / speed, -0.05, 0.05);
    }

    public FishingNet net() {
        return net;
    }

    public Machinery machinery() {
        return machinery;
    }

    public Leaks leaks() {
        return leaks;
    }

    public Catch fish() {
        return fish;
    }

    public Slick slick() {
        return slick;
    }

    public Galley galley() {
        return galley;
    }

    public Toilet toilet() {
        return toilet;
    }

    public Gull gull() {
        return gull;
    }

    public Contract contract() {
        return contract;
    }

    public Doors doors() {
        return doors;
    }

    /** Which doors are shut, on either side. */
    public int doorBits() {
        return level().isClientSide() ? antics().doors() : doors.bits();
    }

    /** Client: a door as drawn, 0 shut to 1 open; the one after the last is the hatch. */
    public float leaf(int i, float partial) {
        return Mth.lerp(partial, oldLeaves[i], leaves[i]);
    }

    /** Client: how far the wheel or lever of a door is turned, as drawn, 0 to 1. */
    public float grip(int i, float partial) {
        return Mth.lerp(partial, oldGrips[i], grips[i]);
    }

    /** Client: what we know of wet floors, pan, toilet and gull. */
    public Antics antics() {
        return latest == null ? Antics.NONE : latest.antics();
    }

    /** Is the toilet's door in the way? */
    boolean isDoorShut() {
        return level().isClientSide() ? !antics().toilet().open() : !toilet.isOpen();
    }

    /** Client: how this player slides over the deck; null when they don't. */
    public Slick.@Nullable Slide slide(int id) {
        for (Slick.Slide s : antics().slick().slides()) if (s.entity() == id) return s;
        return null;
    }

    /** Client: the pan as drawn. */
    public Vec3 pan(float partial) {
        return oldPan.fallen() != pan.fallen() ? pan.pan() : oldPan.pan().lerp(pan.pan(), partial);
    }

    /** Client: the gull's feet as drawn; null when there is none. */
    public @Nullable Vec3 bird(float partial) {
        return bird.at() == null || oldBird.at() == null ? bird.at() : oldBird.at().lerp(bird.at(), partial);
    }

    /** Client: the figurehead as drawn. */
    public @Nullable Vec3 idol(float partial) {
        return idol.at() == null || oldIdol.at() == null ? idol.at() : oldIdol.at().lerp(idol.at(), partial);
    }

    /** Client: the freight on deck as drawn. */
    public Carga.Status freight(float partial) {
        return freight.since(oldFreight, partial);
    }

    /** The freight where it is now, on either side. */
    Carga.Status freight() {
        return level().isClientSide() ? freight : carga.status();
    }

    /** Client: the crabs as drawn. */
    public Caranguejos.Status crabs(float partial) {
        return crabs.since(oldCrabs, partial);
    }

    /** Client: the wrong fish as drawn. */
    public Intruso.Status wrong(float partial) {
        if (wrong.at() == null || oldWrong.at() == null || wrong.place() != oldWrong.place()) return wrong;
        return new Intruso.Status(wrong.kind(), wrong.place(), oldWrong.at().lerp(wrong.at(), partial), Mth.rotLerp(partial, oldWrong.yaw(), wrong.yaw()), Mth.lerp(partial, oldWrong.swell(), wrong.swell()), wrong.who(), wrong.work());
    }

    public float idolYaw(float partial) {
        return Mth.rotLerp(partial, oldIdol.at() == null ? idol.yaw() : oldIdol.yaw(), idol.yaw());
    }

    /** Client: whoever came over the rail, what is in the hold and what is under the ship, as drawn: where, and which way it looks. */
    public Haunting.Status haunt(float partial) {
        Afogado.Status d = haunt.drowned(), d0 = oldHaunt.drowned();
        Coisa.Status c = haunt.cellar(), c0 = oldHaunt.cellar();
        Grande.Status g = haunt.huge(), g0 = oldHaunt.huge();
        return new Haunting.Status(d.at() == null || d0.at() == null ? d : new Afogado.Status(d0.at().lerp(d.at(), partial), Mth.rotLerp(partial, d0.yaw(), d.yaw()), d.state(), d.mimic(), d.victim(), d.grip(), d.held()),
            c.at() == null || c0.at() == null ? c : new Coisa.Status(c0.at().lerp(c.at(), partial), Mth.rotLerp(partial, c0.yaw(), c.yaw()), Mth.lerp(partial, c0.up(), c.up()), c.act(), Mth.lerp(partial, c0.size(), c.size()), c.victim(), c.grip(), c.held()),
            g.at() == null || g0.at() == null || g0.at().distanceTo(g.at()) > 5 ? g : new Grande.Status(g.state(), g0.at().lerp(g.at(), partial), Mth.rotLerp(partial, g0.yaw(), g.yaw()), g.anger(), g.quiet(), g.prey(), g.act()), haunt.dark(), haunt.smashed(), oldHaunt.olho().lerp(haunt.olho(), partial), haunt.imitador().since(oldHaunt.imitador(), partial), haunt.pescador().since(oldHaunt.pescador(), partial), haunt.mergulhador().since(oldHaunt.mergulhador(), partial));
    }

    /** Client: how the thing in the hold carries itself, see CoisaBody: it does not get up from one moment to the next. */
    public record Stance(float gape, float rise, float reach, float holds) {
        static final Stance LOW = new Stance(0, 0, 0, 0);

        Stance to(Stance o, float t) {
            return new Stance(Mth.lerp(t, gape, o.gape), Mth.lerp(t, rise, o.rise), Mth.lerp(t, reach, o.reach), Mth.lerp(t, holds, o.holds));
        }

        static Stance of(Coisa.Status it) {
            float stands = 1 - it.up();
            return switch (it.act()) {
                case Coisa.HUNTS -> new Stance(0.15f, 0, 0, 0);
                case Coisa.LUNGES -> new Stance(1, stands, 0.85f * stands, 0);
                case Coisa.HOLDS -> new Stance(0.3f, 0.55f, 0, 1);
                case Coisa.RECOILS -> new Stance(0.6f, 0.2f, 0, 0);
                default -> LOW;
            };
        }
    }

    public Stance stance(float partial) {
        return oldStance.to(stance, partial);
    }

    public float birdYaw(float partial) {
        return Mth.rotLerp(partial, oldBird.at() == null ? bird.yaw() : oldBird.yaw(), bird.yaw());
    }

    /** Client: the toilet's door as drawn, 0 shut to 1 open. */
    public float door(float partial) {
        return Mth.lerp(partial, oldDoor, door);
    }

    /** Client: what we know of the living fish. */
    public Catch.Status alive() {
        return latest == null ? Catch.Status.NONE : latest.fish();
    }

    /** Client: the heavy thing that this player has in their hands. */
    public @Nullable Burden burden(int id) {
        return pipes().carries(id) ? pipes().plate() : alive().carries(id) ? alive().tuna() : null;
    }

    /** Client: the tuna as drawn. */
    public @Nullable Burden tuna(float partial) {
        return tuna == null || oldTuna == null ? tuna : oldTuna.lerp(tuna, partial);
    }

    /** Client: the lid of the crate as drawn, 0 closed to 1 open. */
    public float lid(float partial) {
        return Mth.lerp(partial, oldLid, lid);
    }

    /** Is a big wave rolling the ship right now? */
    boolean isShaken() {
        return kick > STEADY;
    }

    /** Client: what we know of the pipes. */
    public Leaks.Status pipes() {
        return latest == null ? Leaks.Status.DRY : latest.pipes();
    }

    /** Client: the loose plate as drawn. */
    public @Nullable Burden plate(float partial) {
        return plate == null || oldPlate == null ? plate : oldPlate.lerp(plate, partial);
    }

    /** Client: what we know of the machines. */
    public Machinery.Status machines() {
        return latest == null ? Machinery.Status.NEW : latest.machines();
    }

    /** Client: how bright the lamps aboard burn, 0 to 1. Worn cables flicker. */
    public float lampPower() {
        Machinery.Status m = machines();
        if (!m.powered() || antics().haunting().dark()) return 0;
        return latest != null && m.condition()[Machinery.ELECTRICITY] < 25 && Math.floorMod((int) (waveTime / 3) * 0x9E3779B1, 9) == 0 ? 0.3f : 1;
    }

    /** Client: block light indoors where no lamp gets to. Without power there is next to nothing left. */
    public int gloom() {
        return machines().powered() && !antics().haunting().dark() ? 3 : 2;
    }

    /** Client: block light the ship's lamps give at this point of the ship. */
    public float lampLight(Vec3 l, float night) {
        Lamps lamps = ShipShape.get().lamps();
        float power = Lamps.isSmashed(antics().haunting().smashed(), l.x, l.y, l.z) ? 0 : lampPower();
        return (float) Math.max(ShipModel.indoors(l.x, l.y, l.z) ? gloom() : 0, power <= 0 ? 0 : power * Math.max(lamps.at(l.x, l.y, l.z), night <= 0 ? 0 : night * lamps.beam(l.x, l.y, l.z)));
    }

    public float sea() {
        return sea;
    }

    /** Server: players aboard; who hangs on to a lifebuoy is not. */
    public int crew() {
        int n = 0;
        for (int id : riders.keySet()) if (!lifebuoy.has(id) && level().getEntity(id) instanceof ServerPlayer) n++;
        return n;
    }

    public int cargo() {
        return cargo;
    }

    /** Client: the net's line as drawn. */
    public float line(float partial) {
        return Mth.lerp(partial, oldLine, line);
    }

    /** Client: angle of the helm wheel, in degrees. */
    public float wheel(float partial) {
        return Mth.lerp(partial, oldTurn, turn) / TOP_TURN * 200;
    }

    /** Client: notch of the engine lever, on its way to the one it was put in. */
    public float lever(float partial) {
        return Mth.lerp(partial, oldLever, lever);
    }

    /** Is this entity hanging in the net? */
    public boolean isCaught(int id) {
        return level().isClientSide() ? latest != null && latest.caught().contains(id) || tied(id) != null || clings(id) != null || held(id) != null : net.caught.contains(id) || snare.has(id) || lifebuoy.has(id) || haunting.drowned().holds(id) || haunting.cellar().holds(id) || haunting.imitador().holds(id) || haunting.pescador().holds(id) || haunting.mergulhador().holds(id);
    }

    /** Client: where the drowned man has this player in his arms, or the thing in the hold by the leg; null when nobody does. */
    public @Nullable Vec3 held(int id) {
        Afogado.Status it = antics().haunting().drowned();
        if (it.at() != null && it.victim() == id) return it.held();
        Coisa.Status thing = antics().haunting().cellar();
        if (thing.at() != null && thing.victim() == id) return thing.held();
        Imitador.Status wall = antics().haunting().imitador();
        if (wall.isHere() && wall.victim() == id) return wall.held();
        Pescador.Status rod = antics().haunting().pescador();
        if (rod.isHere() && rod.victim() == id) return rod.at();
        Mergulhador.Status diver = antics().haunting().mergulhador();
        return diver.isHere() && diver.victim() == id ? diver.held() : null;
    }

    /** Client: how this player hangs on to a lifebuoy; null when they don't. */
    public Lifebuoy.@Nullable Clinger clings(int id) {
        return antics().lifebuoy().of(id);
    }

    /** Client: that lifebuoy as drawn, in the world; null unless it is out. */
    public @Nullable Vec3 ring(int i, float partial) {
        Lifebuoy.Ring now = rings.rings().get(i), old = oldRings.rings().get(i);
        return now.state() != Lifebuoy.OUT ? null : old.state() != Lifebuoy.OUT ? now.at() : old.at().lerp(now.at(), partial);
    }

    /** Client: how the anchor's chain or the net's rope has this player by the foot. */
    public Snare.@Nullable Tied tied(int id) {
        return antics().snare().of(id);
    }

    public Trouble trouble() {
        return trouble;
    }

    /** Everything whole again. */
    public void repairAll() {
        machinery.renew();
        haunting.mend();
        leaks.renew();
        cooler.renew();
        fogo.renew();
    }

    public Haunting haunting() {
        return haunting;
    }

    public Shark shark() {
        return shark;
    }

    /** Client: the shark as drawn, in the world. */
    public Shark.Status shark(float partial) {
        Shark.Status now = jaws, old = oldJaws;
        return !now.isHere() || !old.isHere() || old.at().distanceTo(now.at()) > 4 ? now : new Shark.Status(now.state(), old.at().lerp(now.at(), partial), Mth.rotLerp(partial, old.yaw(), now.yaw()), now.act(), now.prey());
    }

    public Lifebuoy lifebuoy() {
        return lifebuoy;
    }

    public Intruso intruso() {
        return intruso;
    }

    public Carga carga() {
        return carga;
    }

    public Fogo fogo() {
        return fogo;
    }

    public Caranguejos caranguejos() {
        return caranguejos;
    }

    public Nevoeiro nevoeiro() {
        return nevoeiro;
    }

    public Carranca carranca() {
        return carranca;
    }

    public Cooler cooler() {
        return cooler;
    }

    public Snare snare() {
        return snare;
    }

    /** Off their feet, for as long as it has them. */
    void trip(ServerLevel level, ServerPlayer player, Vec3 way) {
        fall(level, player, way.horizontalDistanceSqr() < 1e-4 ? new Vec3(0, 0, 1) : way, -1, 0.1, 0);
    }

    /** Thrown a good way, and dazed for longer than usual. */
    void hurl(ServerLevel level, ServerPlayer player, Vec3 way) {
        if (riders.containsKey(player.getId()) && !isDown(player.getId())) fall(level, player, way, -1, 0.6, 30);
    }

    void standUp(int id) {
        fallen.remove(id);
    }

    /** Did this player lose their footing? */
    public boolean isDown(int id) {
        return level().isClientSide() ? fall(id) != null : fallen.containsKey(id);
    }

    /** How this player lost their footing; null while they stand. */
    public ShipSync.@Nullable Fall fall(int id) {
        if (!level().isClientSide()) return fallen.containsKey(id) ? fallen.get(id).fall : null;
        if (latest != null) for (ShipSync.Fall f : latest.fallen()) if (f.entity() == id) return f;
        return null;
    }

    /** Is this point, in world coordinates, in the dry rooms below the deck? */
    public boolean isInside(Vec3 world) {
        return isNear(world) && ShipShape.isInside(pose().toLocal(world));
    }

    /** Client: ship-space point that is drawn at this place of the world. */
    public Vec3 drawnAt(Vec3 world, float partial) {
        return tilt(partial).undo(pose(partial).toLocal(world));
    }

    boolean tickCount(int every) {
        return age % every == 0;
    }

    public boolean isNear(Vec3 pos) {
        double dx = pos.x - getX(), dy = pos.y - getY(), dz = pos.z - getZ();
        double r = ShipShape.RADIUS + 3;
        return dx * dx + dz * dz < r * r && dy > -6 && dy < 32;
    }

    /** Space where someone already aboard stays aboard, even in the middle of a jump. */
    private static boolean inZone(Vec3 l) {
        return Math.abs(l.x) < ShipShape.HALF_WIDTH + 1.4 && Math.abs(l.z) < ShipShape.HALF_LENGTH + 1.2 && l.y > -0.5 && l.y < 30;
    }

    /** Whoever was thrown overboard belongs to the ship until they hit the water: they go on flying the way they were. */
    private boolean flies(int id, Vec3 l) {
        return isDown(id) && Math.abs(l.x) < ShipShape.HALF_WIDTH + 24 && Math.abs(l.z) < ShipShape.HALF_LENGTH + 24 && l.y > -0.5 && l.y < 30;
    }

    /** Should this entity move along with the ship? */
    public boolean carries(Entity e, Vec3 local, boolean already) {
        if (isCaught(e.getId())) return true;
        if (!inZone(local) && (!flies(e.getId(), local) || local.y < ShipShape.DRAFT + Sea.rise(level(), e.position(), 1)) || e.isPassenger() || e.isSpectator() || !e.isAlive()) return false;
        if (e instanceof net.minecraft.world.entity.player.Player p && p.getAbilities().flying) return false;
        if (ShipShape.get().isLadder(local)) return true;
        if (DeckCollision.supported(this, e, local, already ? 0.3 : 0.06)) return already || e.onGround();
        return already && !e.isInWater();
    }

    /** World velocity of a point on the deck, for whoever leaves the ship to keep. */
    public Vec3 velocityAt(Vec3 local) {
        ShipPose now = pose();
        ShipPose next = advance(now);
        return next.toWorld(local).subtract(now.toWorld(local)).multiply(1, 0, 1);
    }

    private ShipPose advance(ShipPose p) {
        float yaw = p.yaw() + turn;
        double a = Math.toRadians(yaw);
        double t = Math.toRadians(tide);
        return new ShipPose(p.x() - Math.sin(a) * speed + Math.cos(t) * drift, p.y(), p.z() + Math.cos(a) * speed + Math.sin(t) * drift, yaw);
    }

    private void place(ShipPose p) {
        setYRot(p.yaw());
        setPos(p.x(), p.y(), p.z());
    }

    private void advanceWaves() {
        waveTime = level() instanceof ServerLevel level ? level.getGameTime() % Waves.DAY : (waveTime + 1) % Waves.DAY;
        kick *= 0.985f;
        if (kick < 0.02f) kick = 0;
        oldTilt = tilt;
        Tilt still = Tilt.at(pose(), waveTime, sea, tide, kick, swell());
        float hit = slam.tick(at -> Sea.open(level(), at) > 0.6, pose(), still, waveTime, sea, tide, speed);
        tilt = slam.jolted(still);
        if (hit < Slam.HARD || !(level() instanceof ServerLevel)) return;
        // Like running into something soft; and some of it comes down on deck
        speed *= 1 - 0.12 * hit;
        if (adrift()) slick.spray(random);
    }

    // ---- server ----

    public void setSea(float sea) {
        tides.set(sea);
        this.sea = tides.strength();
    }

    /** A big wave hits. */
    public void bigWave() {
        this.kick = 1;
        if (swellFrom == Vec3.ZERO) beam = 1;
        thrown.clear();
        bowled.clear();
        if (level() instanceof ServerLevel level) {
            machinery.shake(level, this);
            leaks.shake(level, this);
            slick.soak(random, sea);
            fogo.soak(level, this);
            if (!fish.calm && !trouble.isPeaceful()) cooler.wash(level, this, sea);
            anchor.jolt(level, this);
            if (net.line > FishingNet.LAUNCH) snare.surge(Snare.ROPE);
            if (adrift()) drift += 0.18f * sea;   // and the whole ship is shoved aside, some 9 blocks at the worst
        }
    }

    /** Something big brushes past below: it leans, and nobody falls. */
    void sway(float much) {
        kick = Math.max(kick, much);
    }

    /** Something big hits it from that side: worse than a big wave, but dry. Whoever does not hold on is thrown off the deck, a pipe gives, and with
     *  every further blow more: the power, then the engine. */
    void ram(ServerLevel level, int side, int before) {
        kick = 1;
        beam = side;
        speed *= 0.3;
        thrown.clear();
        bowled.clear();
        FishingNet.sound(level, this, new BlockPos(side * 5, 3, 0), ShipSounds.WAVE_HIT.get(), 4);
        FishingNet.sound(level, this, new BlockPos(side * 5, 3, 0), SoundEvents.IRON_GOLEM_DAMAGE, 3);
        leaks.burstAny(level, this);
        machinery.shake(level, this);
        if (before > 0) machinery.breakDown(level, this, before == 1 ? Machinery.ELECTRICITY : Machinery.ENGINES);
        for (int id : List.copyOf(riders.keySet())) {
            Vec3 l = riders.get(id).local;
            if (!(level.getEntity(id) instanceof ServerPlayer player) || isCaught(id) || isDown(id) || ShipModel.indoors(l.x, l.y + 1, l.z) || ShipShape.isInside(l)) continue;
            if (player.isShiftKeyDown() && !leaks.carries(id) && !fish.carries(id) || helmsman == id || !thrown.add(id)) continue;
            fall(level, player, new Vec3(-side, 0, 0), -1, 1.3, 20);
        }
    }

    /** A big wave is on its way: there is still time to hold on. */
    public void callWave() {
        if (waveIn > 0) return;
        waveIn = WARNING;
        if (level() instanceof ServerLevel level) FishingNet.sound(level, this, ShipShape.HELM, ShipSounds.WAVE_COMING.get(), 3);
    }

    /** The rougher the sea, the more often: every 10 minutes or so as it is normally, every three minutes at the worst. */
    private void tickWaves(ServerLevel level) {
        if (waveIn > 0 && --waveIn == 0) {
            bigWave();
            FishingNet.sound(level, this, ShipShape.HELM, ShipSounds.WAVE_HIT.get(), 4);
        } else if (waveIn == 0 && kick == 0 && sea > 0.15f && crew() > 0 && trouble.isOn() && random.nextFloat() < sea / 3600) callWave();

        fallen.entrySet().removeIf(e -> !riders.containsKey(e.getKey()) || net.caught.contains(e.getKey()) || !snare.has(e.getKey()) && --e.getValue().ticks <= 0);
        bowl(level);
        if (kick < STEADY || tilt.slope() < 7) return;
        for (int id : List.copyOf(riders.keySet())) {
            if (!(level.getEntity(id) instanceof ServerPlayer player) || isCaught(id) || ShipShape.get().isLadder(riders.get(id).local)) continue;
            // Holding on: crouched, or with both hands on the helm. Nobody can with something heavy in their hands
            if (player.isShiftKeyDown() && !leaks.carries(id) && !fish.carries(id) || helmsman == id || !thrown.add(id)) continue;
            fall(level, player, tilt.down(), -1, 0.35 + 0.75 * sea, Math.round(sea * 30));   // the rougher the sea, the farther they fly
        }
    }

    public void knock(ServerLevel level, ServerPlayer player, Vec3 way) {
        knock(level, player, way, -1);
    }

    /** Throws someone down, unless they already are. */
    void knock(ServerLevel level, ServerPlayer player, Vec3 way, int by) {
        if (riders.containsKey(player.getId()) && !isDown(player.getId())) fall(level, player, way, by);
    }

    /** Throws someone down, and with them everybody who stands close behind, all along the queue. */
    public void topple(ServerLevel level, ServerPlayer player, Vec3 way) {
        knock(level, player, way);
        Vec3 dir = way.multiply(1, 0, 1).normalize(), at = riders.get(player.getId()).local;
        int last = player.getId();
        for (boolean more = true; more; ) {
            more = false;
            for (int id : List.copyOf(riders.keySet())) {
                if (isDown(id) || isCaught(id) || !(level.getEntity(id) instanceof ServerPlayer next)) continue;
                Vec3 l = riders.get(id).local, off = l.subtract(at).multiply(1, 0, 1);
                if (Math.abs(l.y - at.y) > 1.2 || off.length() > 1.6 || off.normalize().dot(dir) < 0.6 || ShipShape.get().clear(at.add(0, 0.6, 0), l.add(0, 0.6, 0)) < 1) continue;
                knock(level, next, way, last);
                at = l;
                last = id;
                more = true;
                break;
            }
        }
    }

    /** Down they go, that way, and so does whatever they had in their hands. */
    private void fall(ServerLevel level, ServerPlayer player, Vec3 way, int by) {
        fall(level, player, way, by, 0.35, 0);
    }

    /** @param force blocks per tick @param dazed ticks more than usual until they are up again */
    void fall(ServerLevel level, ServerPlayer player, Vec3 way, int by, double force, int dazed) {
        Vec3 shove = way.multiply(1, 0, 1).normalize().scale(force);
        int id = player.getId();
        fallen.put(id, new Down(new ShipSync.Fall(id, (float) shove.x, (float) shove.z, by), 60 + random.nextInt(40) + dazed, riders.get(id).local));
        releaseHelm(id);
        leaks.stumble(level, this, id, way);
        fish.stumble(level, this, player, way);
        player.stopUsingItem();
        level.playSound(null, player, SoundEvents.PLAYER_BIG_FALL, SoundSource.PLAYERS, 1, 0.8f + random.nextFloat() * 0.3f);
        for (InteractionHand hand : InteractionHand.values()) {
            ItemStack held = player.getItemInHand(hand);
            if (held.isEmpty() || !held.onDroppedByPlayer(player)) continue;
            player.setItemInHand(hand, ItemStack.EMPTY);
            ItemEntity item = player.drop(held, true, Prediction.SERVER_ONLY);
            // Not far: it should be a scramble over the deck, not a loss
            if (item != null) item.setDeltaMovement(pose().rotate(shove.scale(0.5 + random.nextDouble() * 0.3)).add(0, 0.2, 0));
        }
    }

    /** Whoever rolls over the deck takes along everybody in the way, and holding on is no help against that. */
    private void bowl(ServerLevel level) {
        for (Map.Entry<Integer, Down> e : List.copyOf(fallen.entrySet())) {
            Down roller = e.getValue();
            Vec3 from = roller.last, to = riders.get(e.getKey()).local;
            roller.last = to;
            Vec3 way = to.subtract(from).multiply(1, 0, 1);
            double length = way.length();
            if (length < 0.08 || length > 3) continue;   // lying still, or put somewhere else
            for (int id : List.copyOf(riders.keySet())) {
                if (fallen.containsKey(id) || bowled.contains(id) || isCaught(id) || !(level.getEntity(id) instanceof ServerPlayer player)) continue;
                Vec3 at = riders.get(id).local;
                if (ShipShape.get().isLadder(at)) continue;
                // Closest they came on the way
                Vec3 near = from.lerp(to, Math.clamp(at.subtract(from).dot(way) / (length * length), 0, 1));
                if (Math.abs(near.y - at.y) > 1.2 || near.subtract(at).horizontalDistance() > 0.9) continue;
                if (ShipShape.get().clear(near.add(0, 0.6, 0), at.add(0, 0.6, 0)) < 1) continue;   // a wall between them
                bowled.add(id);
                level.playSound(null, player, SoundEvents.PLAYER_ATTACK_KNOCKBACK, SoundSource.PLAYERS, 1, 0.7f);
                fall(level, player, way, e.getKey());
            }
        }
    }

    public void steer(int throttle, int rudder) {
        this.throttle = Math.clamp(throttle, -1, MAX_THROTTLE);
        this.rudder = Math.clamp(rudder, -1, 1);
    }

    public void steer(ServerPlayer player, int notches, int rudder) {
        push(player, notches);
        steer(throttle, rudder);
    }

    /** The engine lever, that many notches ahead or back. It stays where it is left, whoever left it there. */
    private void push(ServerPlayer player, int notches) {
        int to = Math.clamp((long) throttle + notches, -1, MAX_THROTTLE);
        if (to == throttle) return;
        throttle = to;
        ServerLevel level = (ServerLevel) level();
        FishingNet.sound(level, this, ShipShape.THROTTLE, SoundEvents.LEVER_CLICK, 0.8f);
        // The engine room hears it too, on the old telegraph
        Vec3 bridge = pose().toWorld(Vec3.atCenterOf(ShipShape.THROTTLE)), engines = pose().toWorld(new Vec3(0, ShipModel.LOWER + 1, -16));
        for (Vec3 at : List.of(bridge, engines)) level.playSound(null, at.x, at.y, at.z, SoundEvents.NOTE_BLOCK_BELL.value(), SoundSource.BLOCKS, 0.5f, throttle == 0 ? 0.7f : 1 + 0.15f * throttle);
        if (helmsman != player.getId()) Catch.tell(player, notch(throttle));
    }

    /** What the engine lever says at this notch. */
    public static String notch(int throttle) {
        return switch (throttle) {
            case -1 -> "RÉ";
            case 0 -> "PARADO";
            case 1 -> "DEVAGAR";
            case 2 -> "MEIA FORÇA";
            default -> "TODA FORÇA";
        };
    }

    /** Right click on a part of the ship. While the button is held it comes again and again, with first false. */
    public void use(ServerPlayer player, BlockPos block, boolean first) {
        String name = ShipShape.get().partName(block);
        int leaf = Doors.index(block), pile = Cooler.pile(block);
        if (name == null && leaf < 0 && pile < 0 && !LOOSE.contains(block) || isDown(player.getId()) || lifebuoy.has(player.getId())) return;
        ServerLevel level = (ServerLevel) level();
        // With that in their hands there is nothing else to click on but a door on the way
        if (intruso.holds(player.getId()) && leaf < 0) {
            if (first) intruso.toss(level, this, player);
            return;
        }
        if (block.equals(Nevoeiro.SHOUT)) {
            nevoeiro.shout(level, this, player);
            return;
        }
        if (block.equals(Catch.HIT) && first && (caranguejos.struck(level, this, player) || carga.struck(level, this, player) || intruso.struck(level, this, player) || gull.struck(level, this, player) || haunting.drowned().struck(level, this, player) || haunting.cellar().struck(level, this, player) || haunting.mergulhador().struck(level, this, player) || carranca.struck(level, this, player))) return;
        // A blow at a fish does not take a hand off the lever
        if (!block.equals(Catch.HIT) && !leaks.carries(player.getId()) && !fish.carries(player.getId())) machinery.hold(player, block);
        if (!leaks.carries(player.getId()) && fish.use(level, this, player, block, first)) return;
        if (leaks.use(level, this, player, block, name, first)) return;
        if (lifebuoy.use(level, this, player, block, name, first)) return;
        if (block.equals(Slick.SPOT)) slick.mop(level, this, player);
        if (block.equals(Pescador.LINE)) {
            haunting.pescador().cut(level, this, player);
            return;
        }
        if (block.equals(Mergulhador.HOSE)) {
            if (first && !leaks.carries(player.getId()) && !fish.carries(player.getId())) haunting.mergulhador().take(level, this, player);
            return;
        }
        if (block.equals(Imitador.IT)) {
            haunting.imitador().click(level, this, player);
            return;
        }
        if (block.equals(Fogo.IT)) {
            if (!leaks.carries(player.getId()) && !fish.carries(player.getId())) fogo.use(level, this, player);
            return;
        }
        if (block.equals(Carga.IT)) {
            carga.hold(level, this, player, first);
            return;
        }
        if (pile >= 0) cooler.push(level, this, player, pile, first);
        if (!first || pile >= 0 || block.equals(Slick.SPOT)) return;
        if (block.equals(Intruso.IT)) {
            if (!leaks.carries(player.getId()) && !fish.carries(player.getId())) intruso.click(level, this, player);
        } else if (block.equals(Carranca.IT)) carranca.click(level, this, player);
        else if (leaf >= 0) doors.click(level, this, player, leaf);
        else if (Doors.HATCH.equals(name)) doors.clickHatch(level, this, player);
        else if (block.equals(Toilet.DOOR)) toilet.clickDoor(level, this, player);
        else if ("toilet".equals(name)) toilet.use(level, this, player);
        else if ("stove".equals(name)) galley.click(level, this, player);
        else if (block.equals(ShipShape.HELM)) toggleHelm(player);
        else if (block.equals(ShipShape.THROTTLE)) push(player, player.isShiftKeyDown() ? -1 : 1);
        else if (block.equals(ShipShape.WINCH)) net.lever(level, this);
        else if (name.equals(Anchor.PART)) anchor.click(level, this, player);
        else if (name.equals(Haunting.SWITCH)) haunting.flip(level, this, player);
        else if (name.equals(Mergulhador.VALVE)) haunting.mergulhador().screw(level, this, player);
        else if (Fogo.hook(name) >= 0) fogo.take(level, this, player, Fogo.hook(name));
        else if (name.equals(CHART)) openChart(player);
        else if (name.equals("latch")) net.open(level, this);
        else if (Cooler.box(name) >= 0) cooler.click(level, this, player, Cooler.box(name));
        else machinery.click(level, this, player, name);
    }

    /** 0 close to the port, 1 as far out as any chart goes. In a sea without a port, somewhere between. */
    public float far() {
        if (contract.quay() == null) return 1 / 3f;
        return (float) Math.clamp((position().subtract(contract.quay().middle()).horizontalDistance() - 150) / 1700, 0, 1);
    }

    /** How often strange things happen here, compared to the usual: half as often near the port, twice as often far out. */
    public float omen() {
        return 0.5f + 1.5f * far();
    }

    public float worth() {
        return worth;
    }

    /** So many fish come aboard that are worth that much more each. Call it before they are counted. */
    void mix(int n, float more) {
        Cooler.Status pen = cooler.status();
        int aboard = cargo + pen.onDeck() + pen.head();
        if (n > 0) worth = (worth * aboard + more * n) / (aboard + n);
    }

    public int course() {
        return course;
    }

    /** Somebody at the chart table chooses where to fish. */
    public void setCourse(ServerPlayer player, int region) {
        Rider rider = riders.get(player.getId());
        dev.brunodev.ships.world.SeaMap sea = dev.brunodev.ships.world.SeaGenerator.map((ServerLevel) level());
        if (sea == null || rider == null || rider.local.distanceToSqr(Vec3.atLowerCornerOf(ShipShape.get().part(CHART))) > 36 || region < -1 || region >= sea.regions().size()) return;
        course = region;
        openChart(player);
    }

    private void openChart(ServerPlayer player) {
        dev.brunodev.ships.world.SeaMap sea = dev.brunodev.ships.world.SeaGenerator.map((ServerLevel) level());
        if (sea == null) Catch.tell(player, "Esta carta é de outro mar");
        else if (player.connection.hasChannel(dev.brunodev.ships.net.OpenChart.TYPE)) PacketDistributor.sendToPlayer(player, dev.brunodev.ships.net.OpenChart.of(this, sea));
    }

    void forgetCourse() {
        course = -1;
    }

    /** So many more fish in the crate. */
    public void stow(int n) {
        cargo = Math.max(0, cargo + n);
    }

    /** How fast the water runs along the hull: at anchor it is the tide that does. */
    public double flow() {
        return Math.abs(speed) + (anchor.isTaut() && adrift() ? 0.1 * sea : 0);
    }

    public double drift() {
        return drift;
    }

    public Anchor anchor() {
        return anchor;
    }

    /** Client: blocks of anchor chain let out, as drawn. */
    public float chain(float partial) {
        return Mth.lerp(partial, oldChain, chain);
    }

    public void toggleHelm(ServerPlayer player) {
        if (helmsman == player.getId()) helmsman = -1;
        else if (helmsman == -1) helmsman = player.getId();
        rudder = 0;
    }

    public void releaseHelm(int playerId) {
        if (helmsman == playerId) {
            helmsman = -1;
            rudder = 0;
        }
    }

    void serverTick(ServerLevel level) {
        if (contract.comesHome(level, this)) {
            ShipPose home = contract.quay().home(getY());
            lifebuoy.renew(this);
            shark.renew();
            haunting.drowned().renew(this);
            haunting.cellar().renew();
            haunting.mergulhador().renew();
            riders.clear();
            speed = turn = 0;
            steer(0, 0);
            helmsman = -1;
            net.rig(0, 0);
            net.stop();
            anchor.renew();
            snapTo(home.x(), home.y(), home.z(), home.yaw(), 0);
        }
        ShipPose old = pose();
        if (helmsman != -1 && !riders.containsKey(helmsman)) releaseHelm(helmsman);
        double wanted = throttle * TOP_SPEED / MAX_THROTTLE * machinery.power() * leaks.lightness();
        speed += (wanted - speed) * 0.025;
        float grip = (float) Math.clamp(Math.abs(speed) / TOP_SPEED * 1.3, 0, 1) * (speed < 0 ? -1 : 1);
        turn += (rudder * TOP_TURN * grip - turn) * 0.06f;
        tideTurns(level);
        if (anchor.strains(old, speed)) {
            // End of the chain
            if (Math.abs(speed) > Anchor.JERK) jerk(level);
            speed *= 0.85;
        }
        advanceWaves();
        tickWaves(level);
        moveSwell(waveIn);

        ShipPose next = anchor.hold(advance(old));
        if (bruised > 0) bruised--;
        if (drift != 0 && isBlocked(level, old, next)) {   // pressed against something: it may still get away by its own power
            drift = 0;
            next = advance(old);
        }
        if (isBlocked(level, old, next)) {
            // Rock is worse than ice: it takes less to be cut open by one
            if (Math.abs(speed) > (nevoeiro.blocks(old, next) ? Nevoeiro.SCRAPE : CRASH) && bruised == 0 && !leaks.calm) crash(level);
            speed *= -0.3;
            turn = 0;
            next = old;
        }
        double water = waterHeight(level, next);
        double y = next.y();
        if (!Double.isNaN(water)) {
            y += (water - ShipShape.DRAFT + Tilt.heave(next, waveTime, sea, tide, swell()) - leaks.level() * 0.2 - y) * 0.15;
        } else if (!hitsLand(level, new ShipPose(next.x(), y - 1.6, next.z(), next.yaw()))) {
            y -= 0.3;
        }
        next = new ShipPose(next.x(), y, next.z(), next.yaw());
        if (throttle == 0 && Math.abs(speed) < 0.05 && !anchor.holds()) {
            ShipPose moored = contract.moor(next);
            if (moored != next && !isBlocked(level, old, moored)) next = moored;
        }
        place(next);

        age++;
        if (tickCount(10)) clearPlants(level, next);
        machinery.tick(level, this);
        leaks.tick(level, this);
        fish.tick(level, this);
        cooler.tick(level, this);
        doors.tick(level, this);
        slick.tick(level, this);
        galley.tick(level, this);
        toilet.tick(level, this);
        gull.tick(level, this);
        contract.tick(level, this);
        anchor.tick(level, this);
        lookOut(level);
        net.tick(level, this);
        snare.tick(level, this, net);
        carranca.tick(level, this, net);
        intruso.tick(level, this);
        nevoeiro.tick(level, this);
        caranguejos.tick(level, this);
        carga.tick(level, this);
        fogo.tick(level, this);
        haunting.tick(level, this);
        lifebuoy.tick(level, this);
        shark.tick(level, this);
        trouble.tick(this);
        carryServer(level, old, next);
        List<ShipSync.Entry> aboard = new ArrayList<>(riders.size());
        riders.forEach((id, r) -> aboard.add(new ShipSync.Entry(id, r.local)));
        ShipSync sync = new ShipSync(getId(), next.x(), next.y(), next.z(), next.yaw(),
            (float) speed, turn, waveTime, sea, kick, tide, drift, throttle, helmsman,
            net.line, net.direction, (int) net.fish, cargo, machinery.status(crew()), leaks.status(), fish.status(), new Antics(slick.status(), galley.status(), toilet.status(), gull.status(), contract.status(), anchor.status(), snare.status(), cooler.status(), carranca.status(), lifebuoy.status(), haunting.status(), shark.status(), intruso.status(), nevoeiro.status(), caranguejos.status(), carga.status(), fogo.status(), doors.bits(), doors.moves()), waveIn, fallen.values().stream().map(d -> d.fall).toList(), List.copyOf(net.caught), aboard);
        for (ServerPlayer player : level.players()) {
            if (player.distanceToSqr(this) < 200 * 200 && player.connection.hasChannel(ShipSync.TYPE)) PacketDistributor.sendToPlayer(player, sync);
        }
    }

    /** Out at sea with somebody aboard: the water may take the ship along. */
    boolean adrift() {
        return !tides.calm && crew() > 0 && !isMoored();
    }

    /** At the quay, or right next to it? */
    boolean isMoored() {
        return contract.quay() != null && contract.quay().home(getY()).toLocal(position()).horizontalDistance() < 40;
    }

    /** The tide carries the ship along, turns it side on, and comes over the bow when it is against it. Not at the quay, nor without a crew. */
    private void tideTurns(ServerLevel level) {
        boolean free = adrift();
        if (crew() > 0) tides.tick(random);
        tide = tides.angle();
        sea = tides.strength();
        drift += ((free ? (float) (Tide.DRIFT * sea * anchor.loose(pose(), tide)) : 0) - drift) * (anchor.isTaut() ? 0.1f : 0.02f);
        if (drift < 1e-4f) drift = 0;
        if (!free) return;
        double off = Math.toRadians(getYRot() + 90 - tide);   // 0: the ship goes with it
        turn += anchor.isTaut() ? anchor.turn(pose()) * 0.06f : (float) (Tide.TWIST * sea * Math.sin(2 * off) * 0.06);
        double against = -Math.cos(off);
        if (tickCount(20) && against > 0.5 && random.nextFloat() < against * (sea - 0.25f) * (0.5 + Math.max(0, speed) / TOP_SPEED)) {
            slick.spray(random);
            FishingNet.sound(level, this, new BlockPos(0, 8, 28), SoundEvents.PLAYER_SPLASH, 1.5f);
        }
    }

    /** Running out the chain with way on: everybody forward, and at full speed it breaks. */
    private void jerk(ServerLevel level) {
        double way = Math.signum(speed);
        boolean breaks = Math.abs(speed) > Anchor.SNAP;
        FishingNet.sound(level, this, ShipShape.get().part(Anchor.PART), SoundEvents.ANVIL_LAND, 2);
        Anchor.tell(level, this, "A ÂNCORA SEGUROU O NAVIO!");
        for (int id : List.copyOf(riders.keySet())) {
            if (level.getEntity(id) instanceof ServerPlayer player && !player.isShiftKeyDown() && helmsman != id) knock(level, player, new Vec3(0, 0, way));
        }
        speed = Anchor.JERK * 0.5 * way;
        if (breaks) anchor.snap(level, this);
    }

    /** Into an iceberg, a rock or the quay, with way on: a pipe gives, and unless it was a slow one, everybody goes forward. */
    private void crash(ServerLevel level) {
        bruised = 100;
        FishingNet.sound(level, this, new BlockPos(0, 6, speed > 0 ? 28 : -26), SoundEvents.GENERIC_EXPLODE.value(), 2);
        FishingNet.sound(level, this, ShipShape.HELM, SoundEvents.IRON_GOLEM_DAMAGE, 2);
        leaks.burstAny(level, this);
        for (int id : List.copyOf(riders.keySet())) {
            if (!(level.getEntity(id) instanceof ServerPlayer player)) continue;
            Catch.tell(player, "BATEMOS!");
            if (Math.abs(speed) > CRASH && !player.isShiftKeyDown() && helmsman != id) knock(level, player, new Vec3(0, 0, Math.signum(speed)));
        }
    }

    /** Water that boils with fish over a fishing ground. */
    private void lookOut(ServerLevel level) {
        dev.brunodev.ships.world.SeaMap sea = dev.brunodev.ships.world.SeaGenerator.map(level);
        if (sea == null || !tickCount(3) || crew() == 0) return;
        for (var school : sea.schools(getX(), getZ(), 120, level.getGameTime())) for (int i = 0; i < 3; i++) {
            double a = random.nextDouble() * 2 * Math.PI, r = school.r() * Math.sqrt(random.nextDouble()), x = school.x() + Math.cos(a) * r, z = school.z() + Math.sin(a) * r;
            for (ServerPlayer player : level.players()) level.sendParticles(player, ShipsMod.SPRAY.get(), true, false, x, dev.brunodev.ships.world.SeaMap.WATER + 1.1, z, 5, 0.3, 0.1, 0.3, 0.15);
            if (random.nextInt(24) == 0) level.playSound(null, x, dev.brunodev.ships.world.SeaMap.WATER + 1, z, SoundEvents.SALMON_FLOP, SoundSource.NEUTRAL, 3, 0.7f);
        }
    }

    /** Kelp and the like would show up inside the rooms: the hull mows them down. */
    private void clearPlants(ServerLevel level, ShipPose at) {
        if (mowed != null && mowed.distanceToSqr(position()) < 1 && Math.abs(Mth.wrapDegrees(mowedYaw - at.yaw())) < 1) return;
        mowed = position();
        mowedYaw = at.yaw();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (double z = ShipModel.STERN; z < ShipModel.BOW; z += 0.7) {
            double w = ShipModel.halfWidth(z, ShipShape.DRAFT);
            for (double x = -w; x <= w; x += 0.7) {
                Vec3 p = at.toWorld(new Vec3(x, 0, z));
                for (int y = Mth.floor(at.y()); y <= at.y() + ShipShape.DRAFT; y++) {
                    pos.set(p.x, y, p.z);
                    if (!level.hasChunkAt(pos)) break;
                    BlockState state = level.getBlockState(pos);
                    if (state.is(Blocks.WATER) || !state.getFluidState().isSourceOfType(Fluids.WATER) || !state.getCollisionShape(level, pos).isEmpty()) continue;
                    level.setBlock(pos, Blocks.WATER.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS);
                }
            }
        }
    }

    private void carryServer(ServerLevel level, ShipPose old, ShipPose next) {
        riders.entrySet().removeIf(e -> {
            Entity entity = level.getEntity(e.getKey());
            if (entity == null || !entity.isAlive() || entity.isPassenger()) return true;
            // Moved by something other than us (teleport): let go
            return entity instanceof ServerPlayer && !lifebuoy.has(e.getKey()) && entity.position().distanceToSqr(e.getValue().placed) > 0.01;
        });
        for (Entity e : level.getEntities(this, getBoundingBox().inflate(1), e -> !(e instanceof ShipEntity) && !e.isPassenger())) {
            if (fish.isEscaping(e)) continue;
            if (e instanceof ServerPlayer) continue;   // players tell us where they are, see seat()
            ShipEntity owner = Ships.of(e);
            if (owner != null && owner != this) continue;   // two ships side by side must not fight over it
            Vec3 local = old.toLocal(e.position());
            Rider rider = riders.get(e.getId());
            // Things just dropped or thrown over the deck go with the ship while still in the air, or it would sail away under them
            boolean dropped = e instanceof ItemEntity && e.tickCount < 40
                && (ShipShape.isInside(local) || local.y > ShipShape.DECK - 0.1 && Math.abs(local.x) < ShipModel.halfWidth(local.z, ShipShape.DECK) + 0.5);
            if (!e.noPhysics && carries(e, local, rider != null || dropped)) {
                if (rider == null) riders.put(e.getId(), rider = new Rider(local, e.position()));
                Vec3 pull = tilt.slide();
                if (e.onGround() && pull != Vec3.ZERO) e.addDeltaMovement(next.rotate(e instanceof ItemEntity ? pull.scale(0.3) : pull));
                // Fish lying on the deck may slide around, but not out through the gaps in the rail
                double floor = ShipModel.deckAt(local.z), edge = ShipModel.halfWidth(local.z, floor) - 0.45;
                if (e instanceof ItemEntity && edge > 0 && local.y > floor - 0.1 && local.y < floor + 1.4 && Math.abs(local.x) > edge) {
                    // Little by little: a jump would be impossible to follow
                    local = new Vec3(Math.copySign(Math.max(edge, Math.abs(local.x) - 0.08), local.x), local.y, local.z);
                }
                rider.local = local;
            } else if (rider != null) {
                riders.remove(e.getId());
                e.addDeltaMovement(velocityAt(local));
            } else if (!e.noPhysics) {
                Vec3 at = next.toLocal(e.position());
                Vec3 free = DeckCollision.pushOut(this, e, at);
                if (free != at) e.setPos(next.toWorld(free));
            }
        }
        riders.forEach((id, rider) -> {
            Entity e = level.getEntity(id);
            rider.placed = next.toWorld(rider.local);
            e.setPos(rider.placed);
            e.resetFallDistance();
            if (e instanceof ServerPlayer player) level.getChunkSource().move(player);
            else if (!(e instanceof ItemEntity)) e.setYRot(e.getYRot() + next.yaw() - old.yaw());
        });
    }

    /** A player reported a position on this deck. */
    public void seat(ServerPlayer player, Vec3 local, boolean onGround) {
        if (snare.has(player.getId()) || lifebuoy.has(player.getId()) || haunting.drowned().holds(player.getId()) || haunting.cellar().holds(player.getId()) || haunting.imitador().holds(player.getId()) || haunting.pescador().holds(player.getId()) || haunting.mergulhador().holds(player.getId())) return;   // it is not they who decide
        if (!inZone(local) && !flies(player.getId(), local) && !isCaught(player.getId()) || !player.isAlive() || player.isPassenger()) return;
        Rider rider = riders.get(player.getId());
        Vec3 world = pose().toWorld(local);
        // Generous limits: this only stops nonsense, the client decides its own movement as in vanilla
        if (rider == null ? player.position().distanceToSqr(world) > 64 : rider.local.distanceToSqr(local) > 36) return;
        if (rider == null) riders.put(player.getId(), rider = new Rider(local, world));
        rider.local = local;
        rider.placed = world;
        player.setPos(world);
        player.setOnGround(onGround);
        player.resetFallDistance();
    }

    public void unseat(ServerPlayer player) {
        riders.remove(player.getId());
        releaseHelm(player.getId());
    }

    /** For a new ship: moves it to the surface if it fits there. */
    boolean launch(Level level, ShipPose at) {
        double water = waterHeight(level, at);
        if (Double.isNaN(water)) return false;
        ShipPose afloat = new ShipPose(at.x(), water - ShipShape.DRAFT, at.z(), at.yaw());
        if (hitsLand(level, afloat)) return false;
        snapTo(afloat.x(), afloat.y(), afloat.z(), afloat.yaw(), 0);
        return true;
    }

    private boolean isBlocked(Level level, ShipPose from, ShipPose to) {
        return hitsLand(level, to) || nevoeiro.blocks(from, to);
    }

    private boolean hitsLand(Level level, ShipPose at) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (Vec3 point : ShipShape.get().outline()) {
            Vec3 w = at.toWorld(point);
            pos.set(w.x, w.y, w.z);
            if (level.hasChunkAt(pos) && !level.getBlockState(pos).getCollisionShape(level, pos).isEmpty()) return true;
        }
        return false;
    }

    /** Average water height under the ship; NaN when there is none. */
    private double waterHeight(Level level, ShipPose at) {
        double sum = 0;
        int n = 0;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        int top = Mth.floor(at.y() + ShipShape.DRAFT) + 3;
        for (int i = -1; i <= 1; i++) {
            Vec3 w = at.toWorld(new Vec3(0, 0, i * 30));
            for (int y = top; y > top - 10; y--) {
                pos.set(w.x, y, w.z);
                FluidState fluid = level.getFluidState(pos);
                if (fluid.is(FluidTags.WATER)) {
                    sum += y + fluid.getHeight(level, pos);
                    n++;
                    break;
                }
            }
        }
        return n == 0 ? Double.NaN : sum / n;
    }

    // ---- client ----

    public void receive(ShipSync sync) {
        boolean first = latest == null;
        latest = sync;
        throttle = sync.throttle();
        helmsman = sync.helmsman();
        sea = sync.sea();
        tide = sync.tide();
        drift = sync.drift();
        kick = Math.max(kick, sync.kick());
        if (first) {
            waveTime = sync.waveTime();
            line = oldLine = sync.line();
            place(new ShipPose(sync.x(), sync.y(), sync.z(), sync.yaw()));
            drawnFrom = pose();
        }
    }

    public @Nullable ShipSync latest() {
        return latest;
    }

    /**
     * Predicts with the last known speed and eases towards the server, so late or bunched packets don't show.
     * @return the pose before moving
     */
    public ShipPose clientMove() {
        ShipPose old = pose();
        drawnFrom = old;
        if (latest == null) return old;
        oldLine = line;
        line += (latest.line() - line) * 0.4f;
        oldChain = chain;
        float out = latest.antics().anchor().chain();
        chain = Math.abs(out - chain) > 5 ? out : chain + (out - chain) * 0.4f;
        if (chain < 0.02f) chain = 0;
        oldPlate = plate;
        plate = plate == null || latest.pipes().plate() == null ? latest.pipes().plate() : plate.lerp(latest.pipes().plate(), 0.5f);
        oldTuna = tuna;
        tuna = tuna == null || latest.fish().tuna() == null ? latest.fish().tuna() : tuna.lerp(latest.fish().tuna(), 0.5f);
        oldLid = lid;
        oldLever = lever;
        lever += (latest.throttle() - lever) * 0.4f;
        lid += ((latest.fish().lid() ? 1 : 0) - lid) * 0.3f;
        Antics antics = latest.antics();
        oldPan = pan;
        pan = antics.galley();
        oldBird = bird;
        bird = antics.gull();
        oldIdol = idol;
        idol = antics.carranca();
        oldFreight = freight;
        freight = antics.carga();
        oldCrabs = crabs;
        crabs = antics.caranguejos();
        oldWrong = wrong;
        wrong = antics.intruso();
        oldHaunt = haunt;
        haunt = antics.haunting();
        oldStance = stance;
        stance = stance.to(Stance.of(haunt.cellar()), 0.22f);
        oldRings = rings;
        rings = antics.lifebuoy();
        oldJaws = jaws;
        jaws = antics.shark();
        oldDoor = door;
        door += ((antics.toilet().open() ? 1 : 0) - door) * 0.2f;
        for (int i = 0; i < leaves.length; i++) {
            float to = i < leaves.length - 1 ? Doors.isShut(antics.doors(), i) ? 0 : 1 : Doors.isHatchOpen(antics.doors()) ? 1 : 0, turned = to;
            for (Doors.Move move : antics.swinging()) if (move.door() == i) {
                to = move.far() / 100f;
                turned = move.undone() / 100f;
            }
            oldLeaves[i] = leaves[i];
            leaves[i] = Math.abs(to - leaves[i]) < 0.01f ? to : leaves[i] + (to - leaves[i]) * 0.35f;
            if (i == grips.length) continue;
            oldGrips[i] = grips[i];
            grips[i] = Math.abs(turned - grips[i]) < 0.01f ? turned : grips[i] + (turned - grips[i]) * 0.35f;
        }
        speed += (latest.speed() - speed) * 0.2;
        oldTurn = turn;
        turn += (latest.turn() - turn) * 0.2f;
        advanceWaves();
        float late = (latest.waveTime() - waveTime) % Waves.DAY;   // around midnight, the short way
        if (Math.abs(late) > Waves.DAY / 2f) late -= Math.copySign(Waves.DAY, late);
        waveTime = Math.abs(late) > 40 ? latest.waveTime() : (waveTime + late * 0.05f + Waves.DAY) % Waves.DAY;
        moveSwell(latest.waveIn());
        ShipPose next = advance(old);
        ShipPose server = new ShipPose(latest.x(), latest.y(), latest.z(), latest.yaw());
        boolean far = new Vec3(next.x() - server.x(), next.y() - server.y(), next.z() - server.z()).lengthSqr() > 100;
        next = far ? server : next.lerp(server, 0.12f);
        place(next);
        if (far) drawnFrom = next;
        return old;
    }

    /** The big wave comes with the tide. */
    private void moveSwell(int waveIn) {
        if (swellFrom == Vec3.ZERO) {
            if (waveIn <= 0) return;
            swellAge = -waveIn;
            double t = Math.toRadians(tide);
            swellFrom = new Vec3(-Math.cos(t), 0, -Math.sin(t));
            // The side it hits is lifted first, whatever way the ship would swing just then
            beam = pose().unrotate(swellFrom).x * Math.signum(Tilt.rock(waveTime + waveIn + 8));
            return;
        }
        float before = swellAge++;
        if (waveIn > 0) swellAge += (-waveIn - swellAge) * 0.1f;
        if (before < 0 && swellAge >= 0) {
            slam.swell(pose().unrotate(swellFrom));
            if (level().isClientSide()) Splash.breaker(this, swellFrom);
        }
        if (swellAge > Waves.gone(swellReach())) swellFrom = Vec3.ZERO;
    }

    // ---- entity ----

    @Override
    public void onAddedToLevel() {
        super.onAddedToLevel();
        Ships.add(this);
    }

    @Override
    public void onRemovedFromLevel() {
        super.onRemovedFromLevel();
        Ships.remove(this);
        contract.hide();
    }

    @Override
    public void tick() {
        // Everything happens in ShipTicker, after all the other entities
    }

    @Override
    protected AABB makeBoundingBox(Vec3 p) {
        double r = ShipShape.RADIUS;
        return new AABB(p.x - r, p.y, p.z - r, p.x + r, p.y + 29, p.z + r);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder data) {}

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
        return false;
    }

    @Override
    public boolean isPickable() {
        return false;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double distance) {
        return distance < 200 * 200;
    }

    @Override
    protected void readAdditionalSaveData(ValueInput in) {
        tides.load(in);
        sea = tides.strength();
        tide = tides.angle();
        cargo = in.getIntOr("cargo", 0);
        worth = in.getFloatOr("worth", 0);
        course = in.getIntOr("course", -1);
        machinery.load(in);
        leaks.load(in);
        fish.load(in);
        galley.load(in);
        gull.load(in);
        contract.load(in);
        anchor.load(in);
        cooler.load(in);
        carranca.load(in);
        intruso.load(in);
        nevoeiro.load(in);
        caranguejos.load(in);
        carga.load(in);
        fogo.load(in);
        haunting.load(in);
        trouble.load(in);
        doors.load(in);
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput out) {
        tides.save(out);
        out.putInt("cargo", cargo);
        out.putFloat("worth", worth);
        out.putInt("course", course);
        machinery.save(out);
        leaks.save(out);
        fish.save(out);
        galley.save(out);
        gull.save(out);
        anchor.save(out);
        cooler.save(out);
        carranca.save(out);
        intruso.save(out);
        nevoeiro.save(out);
        caranguejos.save(out);
        carga.save(out);
        fogo.save(out);
        haunting.save(out);
        trouble.save(out);
        doors.save(out);
        contract.save(out, leaks.hasPlateOut());
    }
}
