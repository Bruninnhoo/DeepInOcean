package dev.brunodev.ships.client;

import dev.brunodev.ships.Antics;
import dev.brunodev.ships.Burden;
import dev.brunodev.ships.Leaks;
import dev.brunodev.ships.Machinery;
import dev.brunodev.ships.Tilt;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public class ShipRenderState extends EntityRenderState {
    public float yaw;
    public Tilt tilt = Tilt.NONE;
    public float line;
    public float wheel, lever;
    public float chain;
    public int fish;
    public int cargo;
    public float time;
    public int light;
    /** How bright the lamps burn, and how much of the searchlights shows: not by day. */
    public float lamps, beam;
    /** Block light indoors away from the lamps. */
    public int gloom;
    /** From what is being drawn back to ship space, to find out which lamps shine there. */
    public final org.joml.Matrix4f back = new org.joml.Matrix4f();
    public Leaks.Status pipes = Leaks.Status.DRY;
    public @Nullable Burden plate, tuna;
    public boolean stunned;
    public float lid;
    public Antics antics = Antics.NONE;
    public Vec3 pan = Vec3.ZERO;
    public @Nullable Vec3 bird, idol;
    public float idolYaw;
    /** The wrong fish; without a place when it is nowhere to be seen. */
    public dev.brunodev.ships.Intruso.Status wrong = dev.brunodev.ships.Intruso.Status.NONE;
    public dev.brunodev.ships.Caranguejos.Status crabs = dev.brunodev.ships.Caranguejos.Status.NONE;
    public dev.brunodev.ships.Carga.Status freight = dev.brunodev.ships.Carga.Status.NONE;
    /** What each of the crabs carries off. */
    public final java.util.List<ItemStackRenderState> prey = new java.util.ArrayList<>();
    public dev.brunodev.ships.ShipEntity.Stance stance;
    public dev.brunodev.ships.Haunting.Status haunt = dev.brunodev.ships.Haunting.Status.NONE;
    /** What is not there, except for this player: see Visions. */
    public dev.brunodev.ships.Coisa.@Nullable Status falseThing;
    public dev.brunodev.ships.ShipEntity.Stance falseStance;
    public dev.brunodev.ships.Afogado.@Nullable Status falseMan;
    public DrownedFigure.@Nullable State falseFigure;
    /** Whose likeness the drowned man has. */
    public DrownedFigure.@Nullable State figure;
    /** The lifebuoys that are not at the rail, in ship space, and how whoever has one in their hands is turned. */
    public final @Nullable Vec3[] rings = new Vec3[2];
    /** The shark, in ship space; null when there is none. */
    public @Nullable Vec3 shark;
    public float sharkYaw, sharkGape;
    public final float[] ringYaw = new float[2];
    public float birdYaw, door;
    /** The rocks of the fog, in ship space, and how they are turned there. */
    public record Stone(Vec3 at, int seed) {}
    public final java.util.List<Stone> stones = new java.util.ArrayList<>();
    public float stoneYaw;
    /** How far the wheel or lever of each door is turned. */
    public final float[] grips = new float[dev.brunodev.ships.ShipModel.DOORS.size()];
    /** How far each door is open; last the hatch. */
    public final float[] leaves = new float[dev.brunodev.ships.ShipModel.DOORS.size() + 1];
    /** What the gull took. */
    public final ItemStackRenderState loot = new ItemStackRenderState();
    /** Water thrown up along the hull. */
    public java.util.List<dev.brunodev.ships.SheetBody.Sheet> sheets = java.util.List.of();
    public Machinery.Status machines = Machinery.Status.NEW;
}
