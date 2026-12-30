package dev.brunodev.ships;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignText;
import net.minecraft.world.level.block.entity.SignTextSlot;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import org.jspecify.annotations.Nullable;

/**
 * Where a ship belongs: the berth, the scale and the board of its port (see {@link dev.brunodev.ships.world.Port} for how that looks).
 * Its own coordinates: a along the quay, k away from the middle of the berth towards the land, dy above the floor.
 */
public final class Quay {
    public static final int SCALE_A = -2, SCALE_K = 12, BOARD_A = -5, BOARD_K = 13;
    /** From here on the ropes pull a ship that lies still alongside. */
    private static final double ROPES = 16;

    /** The middle of the berth, one above the quay's floor. */
    private final BlockPos berth;
    /** From the land to the ship. */
    private final Direction out;
    private String written = "";

    public Quay(BlockPos berth, Direction out) {
        this.berth = berth;
        this.out = out;
    }

    /** Which way a ship lies there with its opening in the rail towards the land. */
    public static float yaw(Direction out) {
        return out.toYRot() + 90;
    }

    public BlockPos at(int a, int k, int dy) {
        return berth.relative(out, -k).relative(out.getClockWise(), a).above(dy);
    }

    public BlockPos berth() {
        return berth;
    }

    public BlockPos scale() {
        return at(SCALE_A, SCALE_K, 0);
    }

    /** In front of the shop, where whoever lost their job turns up again. */
    public Vec3 middle() {
        return Vec3.atBottomCenterOf(at(1, 11, 0));
    }

    /** The ship at its berth. */
    ShipPose home(double y) {
        return new ShipPose(berth.getX() + 0.5, y, berth.getZ() + 0.5, yaw(out));
    }

    // ---- the ship ----

    /** The berth, for a ship that lies more or less the way this one does; null when it is not close to that. */
    private @Nullable ShipPose berthFor(ShipPose ship, double reach, float askew) {
        ShipPose home = home(ship.y());
        if (Math.hypot(home.x() - ship.x(), home.z() - ship.z()) > reach) return null;
        for (float yaw : new float[] {home.yaw(), home.yaw() + 180}) if (Math.abs(Mth.wrapDegrees(yaw - ship.yaw())) < askew) return new ShipPose(home.x(), ship.y(), home.z(), yaw);
        return null;
    }

    public boolean isDocked(ShipPose ship) {
        return berthFor(ship, 4, 10) != null;
    }

    /** Where the ropes pull a ship that lies still. */
    ShipPose pull(ShipPose ship) {
        ShipPose to = berthFor(ship, ROPES, 35);
        if (to == null) return ship;
        double dx = to.x() - ship.x(), dz = to.z() - ship.z(), d = Math.hypot(dx, dz), step = d < 1e-3 ? 0 : Math.min(1, 0.05 / d);
        return new ShipPose(ship.x() + dx * step, ship.y(), ship.z() + dz * step, ship.yaw() + Math.clamp(Mth.wrapDegrees(to.yaw() - ship.yaw()), -0.25f, 0.25f));
    }

    // ---- on land ----

    /** Fresh paint on the signs, and a new shopkeeper if the old one is gone. */
    void refresh(ServerLevel level, String title, List<String> board) {
        BlockPos keeper = dev.brunodev.ships.world.Port.keeper(berth);
        if (!level.isPositionEntityTicking(scale()) || !level.isPositionEntityTicking(keeper)) return;
        List<Shopkeeper> there = level.getEntitiesOfClass(Shopkeeper.class, new AABB(keeper).inflate(24));
        if (there.isEmpty()) level.addFreshEntity(Shopkeeper.at(level, keeper, out));
        // In older worlds he stands a step too far back
        else if (!there.getFirst().blockPosition().equals(keeper)) there.getFirst().snapTo(keeper.getX() + 0.5, keeper.getY(), keeper.getZ() + 0.5, out.toYRot(), 0);
        String all = title + board;
        if (all.equals(written)) return;
        written = all;
        write(level, at(BOARD_A, BOARD_K, 2), "COMPANHIA", List.of("Quem não pesca", "não volta", "para casa"));
        write(level, at(BOARD_A, BOARD_K, 1), title, board);
        write(level, at(-20, 13, 2), "LOJA", List.of("do Seu Anchova", "Entre! Eu não", "mordo (muito)"));
        write(level, at(8, 14, 2), "ESCRITÓRIO", List.of("Volte amanhã", "", "(desde 1987)"));
    }

    private static void write(ServerLevel level, BlockPos pos, String title, List<String> lines) {
        if (!(level.getBlockEntity(pos) instanceof SignBlockEntity sign)) return;
        SignText.Mutable text = SignText.EMPTY.asMutable().setColor(net.minecraft.world.item.DyeColor.WHITE).setLine(0, Component.literal(title).withStyle(net.minecraft.ChatFormatting.BOLD));
        for (int i = 0; i < lines.size() && i < 3; i++) text.setLine(i + 1, Component.literal(lines.get(i)));
        sign.setText(text.asImmutable(), SignTextSlot.FRONT);
        sign.setWaxed(true);
    }

    static void onClick(PlayerInteractEvent.RightClickBlock event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        ShipEntity ship = nearest(player, event.getPos());
        if (ship == null) return;
        if (event.getHand() == InteractionHand.MAIN_HAND) ship.contract().deliver(player.level(), ship, player);
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);
    }

    /** The ship that somebody at this scale works for: the closest, if there are more. */
    private static @Nullable ShipEntity nearest(ServerPlayer player, BlockPos scale) {
        ShipEntity best = null;
        for (ShipEntity ship : Ships.in(player.level())) {
            Quay quay = ship.contract().quay();
            if (quay != null && quay.scale().equals(scale) && (best == null || ship.distanceToSqr(player) < best.distanceToSqr(player))) best = ship;
        }
        return best;
    }

    // ---- saving ----

    void save(ValueOutput out) {
        out.putLong("berth", berth.asLong());
        out.putInt("out", this.out.get2DDataValue());
    }

    static Quay load(ValueInput in) {
        return new Quay(BlockPos.of(in.getLongOr("berth", 0)), Direction.from2DDataValue(in.getIntOr("out", 0)));
    }
}
