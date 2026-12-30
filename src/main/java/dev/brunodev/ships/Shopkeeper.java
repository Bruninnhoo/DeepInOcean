package dev.brunodev.ships;

import dev.brunodev.ships.net.OpenShop;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.SwingAnimation;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jspecify.annotations.Nullable;

/** Seu Anchova, who came out of the sea one day, liked it here and opened a shop. Nobody has ever asked what he is (see {@link AnchovaBody}): he is too nice. */
public final class Shopkeeper extends PathfinderMob {
    private static final double COUNTER = 7;
    private static final String[] GREETINGS = {"Vocês voltaram! Todos? Que alegria!", "Entrem, entrem! Não reparem no cheiro, sou eu.", "Meus humanos preferidos!", "Cuidado lá fora. Tenho parentes que não são tão simpáticos.",
        "Filtro novo, água limpinha. Eu mesmo provei a velha.", "Que atum bonito! Não era meu primo, era?", "Se virem uma sombra grande embaixo do navio, não é comigo.", "A luzinha? Nasci com ela. É ótima para ler.",
        "Peixe daqui só sobe no escuro. De dia? Que dia?", "Sol? Já ouvi falar. Dizem que faz mal para a pele.", "Porão cheio cheira longe, meus queridos. E eles têm fome. Não demorem."};
    private static final String[] AWAY = {"Cadê o navio, meus queridos? Só entrego no cais.", "Tragam o navio até o cais, que eu separo tudo com carinho."};
    private static final String[] HIT = {"Opa! Abraço mais devagar, por favor.", "Ui! Faz cócega na guelra.", "Calma, calma. Vai tomar um ar."};
    private static final String[] FED = {"Para mim? Glup! Que delícia!", "Nhac! Você tem um coração enorme. Dá para ouvir daqui.", "Hmm! Esse eu conhecia. Gente boa."};
    private static final byte JOY = 70, TALK = 71;
    /** How long each of these goes on, in ticks. */
    private static final int WAVES = 50, REJOICES = 60, TALKS = 45;

    /** Only where he is seen: how much of it is left. */
    private int wave, joy, talk, wavedAt = -1000;
    private boolean near;

    public Shopkeeper(EntityType<? extends Shopkeeper> type, Level level) {
        super(type, level);
        setPersistenceRequired();
        setPermanentlyInvulnerable(true);
    }

    public static Shopkeeper at(ServerLevel level, BlockPos pos, Direction facing) {
        Shopkeeper keeper = new Shopkeeper(ShipsMod.SHOPKEEPER.get(), level);
        keeper.snapTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, facing.toYRot(), 0);
        keeper.setYHeadRot(facing.toYRot());
        keeper.setYBodyRot(facing.toYRot());
        return keeper;
    }

    public static AttributeSupplier.Builder attributes() {
        return createMobAttributes().add(Attributes.MOVEMENT_SPEED, 0).add(Attributes.KNOCKBACK_RESISTANCE, 1);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(1, new LookAtPlayerGoal(this, Player.class, 10, 1));
        goalSelector.addGoal(2, new RandomLookAroundGoal(this));
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        ItemStack gift = player.getItemInHand(hand);
        if (gift.is(ItemTags.FISHES)) {
            if (player instanceof ServerPlayer friend) feed(friend, gift);
            return InteractionResult.SUCCESS;
        }
        if (player instanceof ServerPlayer buyer && hand == InteractionHand.MAIN_HAND) {
            ShipEntity ship = customer(buyer);
            open(buyer, ship == null || !ship.contract().isDocked() ? pick(AWAY) : pick(GREETINGS));
            playSound(SoundEvents.VILLAGER_AMBIENT, 1, 0.7f);
            level().broadcastEntityEvent(this, TALK);
        }
        return InteractionResult.SUCCESS;
    }

    /** A fish makes his day. */
    private void feed(ServerPlayer friend, ItemStack fish) {
        fish.consume(1, friend);
        playSound(SoundEvents.PLAYER_BURP, 1, 0.8f);
        ((ServerLevel) level()).sendParticles(ParticleTypes.HEART, getX(), getY() + 2.4, getZ(), 6, 0.5, 0.3, 0.5, 0);
        level().broadcastEntityEvent(this, JOY);
        friend.sendOverlayMessage(Component.literal("Seu Anchova: " + pick(FED)));
    }

    @Override
    public void handleEntityEvent(byte event) {
        if (event == JOY) joy = REJOICES;
        else if (event == TALK) talk = TALKS;
        else super.handleEntityEvent(event);
    }

    @Override
    public void tick() {
        super.tick();
        if (!level().isClientSide()) return;
        if (wave > 0) wave--;
        if (joy > 0) joy--;
        if (talk > 0) talk--;
        // Whoever comes gets a wave, but not every time they turn around
        boolean here = level().getNearestPlayer(this, near ? 14 : 9) != null;
        if (here && !near && tickCount - wavedAt > 400) {
            wave = WAVES;
            wavedAt = tickCount;
        }
        near = here;
    }

    /** What he looks like now, facing ahead. */
    public AnchovaBody.Look look(float partial) {
        double time = tickCount + partial, beat = (time + getId() * 37) % 93;
        double yaw = Mth.wrapDegrees(getViewYRot(partial) - getYRot());
        return new AnchovaBody.Look(time, part(wave, WAVES, partial), part(joy, REJOICES, partial), part(talk, TALKS, partial), beat < 6 ? Math.sin(Math.PI * beat / 6) : 0,
            -Math.toRadians(Math.clamp(yaw, -55, 55)), Math.toRadians(Math.clamp(getViewXRot(partial), -25, 30)));
    }

    /** Comes and goes softly. */
    private static double part(int left, int all, float partial) {
        double t = left - partial, k = Math.clamp(Math.min(t, all - t) / 8, 0, 1);
        return k * k * (3 - 2 * k);
    }

    private String pick(String[] lines) {
        return lines[random.nextInt(lines.length)];
    }

    /** The ship of whoever stands at the counter: the closest one that belongs here. */
    private static @Nullable ShipEntity customer(ServerPlayer player) {
        ShipEntity best = null;
        for (ShipEntity ship : Ships.in(player.level())) {
            if (ship.contract().quay() == null || ship.contract().quay().middle().distanceTo(player.position()) > 60) continue;
            if (best == null || ship.distanceToSqr(player) < best.distanceToSqr(player)) best = ship;
        }
        return best;
    }

    private void open(ServerPlayer player, String line) {
        ShipEntity ship = customer(player);
        Contract c = ship == null ? null : ship.contract();
        if (!player.connection.hasChannel(OpenShop.TYPE)) return;
        PacketDistributor.sendToPlayer(player, new OpenShop(getId(), line, c != null && c.isDocked(), c == null ? 0 : c.money(),
            c == null ? 0 : c.spares(Contract.OIL), c == null ? 0 : c.spares(Contract.FILTER), c == null ? 0 : c.spares(Contract.PLATE)));
    }

    /** Somebody at the counter wants one of these. */
    public void sell(ServerPlayer player, int kind) {
        if (kind < 0 || kind >= Contract.PRICES.length || distanceTo(player) > COUNTER || !player.isAlive()) return;
        ShipEntity ship = customer(player);
        String no = ship == null ? pick(AWAY) : ship.contract().buy(kind);
        playSound(no == null ? SoundEvents.VILLAGER_YES : SoundEvents.VILLAGER_NO, 1, 0.7f);
        level().broadcastEntityEvent(this, no == null ? JOY : TALK);
        open(player, no == null ? "Prontinho, já está a bordo! Cuidem bem dele." : no);
    }

    /** He does not mind, but he hugs back. */
    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
        if (source.is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY)) return super.hurtServer(level, source, damage);
        if (!(source.getEntity() instanceof ServerPlayer player) || distanceTo(player) > 5) return false;
        Vec3 way = player.position().subtract(position()).multiply(1, 0, 1).normalize().scale(1.1);
        player.setDeltaMovement(way.x, 0.45, way.z);
        player.syncVelocity = true;
        swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT, true);
        playSound(SoundEvents.PLAYER_ATTACK_KNOCKBACK, 1, 0.8f);
        player.sendOverlayMessage(Component.literal("Seu Anchova: " + pick(HIT)));
        return false;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    protected @Nullable SoundEvent getAmbientSound() {
        return null;
    }

    @Override
    public boolean removeWhenFarAway(double distance) {
        return false;
    }
}
