package dev.brunodev.ships.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.brunodev.ships.Afogado;
import dev.brunodev.ships.Anchor;
import dev.brunodev.ships.Coisa;
import dev.brunodev.ships.CoisaBody;
import dev.brunodev.ships.Cooler;
import dev.brunodev.ships.Burden;
import dev.brunodev.ships.FishingNet;
import dev.brunodev.ships.Fogo;
import dev.brunodev.ships.FogoBody;
import dev.brunodev.ships.Galley;
import dev.brunodev.ships.Grande;
import dev.brunodev.ships.Lamps;
import dev.brunodev.ships.Leaks;
import dev.brunodev.ships.Leviathan;
import dev.brunodev.ships.Lifebuoy;
import dev.brunodev.ships.Olho;
import dev.brunodev.ships.CaranguejoBody;
import dev.brunodev.ships.Caranguejos;
import dev.brunodev.ships.Carga;
import dev.brunodev.ships.Imitador;
import dev.brunodev.ships.ImitadorBody;
import dev.brunodev.ships.Intruso;
import dev.brunodev.ships.IntrusoBody;
import dev.brunodev.ships.OlhoBody;
import dev.brunodev.ships.Machinery;
import dev.brunodev.ships.Nevoeiro;
import dev.brunodev.ships.PedraBody;
import dev.brunodev.ships.Shade;
import dev.brunodev.ships.Shark;
import dev.brunodev.ships.SharkBody;
import dev.brunodev.ships.Mergulhador;
import dev.brunodev.ships.MergulhadorBody;
import dev.brunodev.ships.Pescador;
import dev.brunodev.ships.PescadorBody;
import dev.brunodev.ships.SheetBody;
import dev.brunodev.ships.ShipEntity;
import dev.brunodev.ships.ShipModel;
import dev.brunodev.ships.ShipPose;
import dev.brunodev.ships.ShipShape;
import dev.brunodev.ships.ShipsMod;
import dev.brunodev.ships.Slick;
import dev.brunodev.ships.Snare;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Unit;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

/** Draws {@link ShipModel}: one big still mesh plus the parts that move. */
public class ShipRenderer extends EntityRenderer<ShipEntity, ShipRenderState> {
    private static final Identifier TEXTURE = ShipsMod.id("textures/entity/ship.png");
    private static final RenderType TYPE = RenderTypes.entityCutoutCull(TEXTURE), LEVIATHAN = RenderTypes.entityCutoutCull(ShipsMod.id("textures/entity/leviathan.png")), SHARK = RenderTypes.entityCutoutCull(ShipsMod.id("textures/entity/shark.png")), COISA = RenderTypes.entityCutoutCull(ShipsMod.id("textures/entity/coisa.png")), OLHO = RenderTypes.entityCutoutCull(ShipsMod.id("textures/entity/olho.png")), INTRUSO = RenderTypes.entityCutoutCull(ShipsMod.id("textures/entity/intruso.png")), PEDRA = RenderTypes.entityCutoutCull(ShipsMod.id("textures/entity/pedra.png")), IMITADOR = RenderTypes.entityCutoutCull(ShipsMod.id("textures/entity/imitador.png")), PESCADOR = RenderTypes.entityCutoutCull(ShipsMod.id("textures/entity/pescador.png")), MERGULHADOR = RenderTypes.entityCutoutCull(ShipsMod.id("textures/entity/mergulhador.png")), FOGO = RenderTypes.entityCutoutCull(ShipsMod.id("textures/entity/fogo.png")), CARANGUEJO = RenderTypes.entityCutoutCull(ShipsMod.id("textures/entity/caranguejo.png"));
    /** Seen from both sides. */
    private static final RenderType LAMINA = RenderTypes.entityCutout(ShipsMod.id("textures/entity/lamina.png"));
    /** Vanilla's trick for boats: water behind these is not drawn. */
    private final Model.Simple aroundCamera = waterMask(new ModelPart.Cube(0, 0, -3, -3, -3, 6, 6, 6, 0, 0, 0, false, 64, 64, EnumSet.allOf(Direction.class)));
    private final Model.Simple openings = waterMask(lid(ShipModel.TO_ENGINES), lid(ShipModel.TO_FACTORY)), shaft = waterMask(new ModelPart.Cube(0, 0, (float) -ShipModel.HATCH_X * 16, (float) ShipModel.DECK * 16 - 1, (float) ShipModel.HATCH_FROM * 16, (float) ShipModel.HATCH_X * 32, 1, (float) (ShipModel.HATCH_TO - ShipModel.HATCH_FROM) * 16,
        0, 0, 0, false, 64, 64, Set.of(Direction.UP)));
    /** From the point the net hangs around to the top of the bag. */
    private static final double BAG_TOP = 1.2;

    /** Mesh flattened to what the vertex buffer wants: 5 floats per corner, a normal per face. */
    static final class Baked {
        private final float[] corners;
        private final float[] normals;
        private final boolean[] glows;
        /** Color per corner: darker where little light gets to. */
        private final int[] colors;
        /** For the ship itself: what every corner gets from the lamps and the searchlights, 0 to 240. */
        private int @Nullable [] lamps, beams;
        /** For the ship itself: in which room below every face is, see Lamps. */
        private byte @Nullable [] rooms;

        Baked(ShipModel.Mesh mesh) {
            this(mesh, null);
        }

        Baked(ShipModel.Mesh mesh, Shade shade, Lamps light) {
            this(mesh, shade);
            lamps = smooth(light.of(mesh.quads, false));
            beams = smooth(light.of(mesh.quads, true));
            rooms = new byte[mesh.quads.size()];
            for (int i = 0; i < rooms.length; i++) {
                ShipModel.Quad q = mesh.quads.get(i);
                rooms[i] = (byte) Lamps.room((q.a().x() + q.c().x()) / 2, (q.a().y() + q.c().y()) / 2, (q.a().z() + q.c().z()) / 2);
            }
        }

        private static int[] smooth(float[] levels) {
            int[] light = new int[levels.length];
            for (int i = 0; i < light.length; i++) light[i] = Math.round(Math.min(levels[i], 15) * 16);
            return light;
        }

        Baked(ShipModel.Mesh mesh, @Nullable Shade shade) {
            int n = mesh.quads.size();
            corners = new float[n * 20];
            normals = new float[n * 3];
            glows = new boolean[n];
            colors = new int[n * 4];
            Arrays.fill(colors, -1);
            float[] open = shade == null ? new float[0] : shade.of(mesh.quads);
            for (int i = 0; i < open.length; i++) colors[i] = 0xFF000000 | Math.round(open[i] * 255) * 0x10101;
            for (int i = 0; i < n; i++) {
                ShipModel.Quad q = mesh.quads.get(i);
                ShipModel.P[] ps = {q.a(), q.b(), q.c(), q.d()};
                for (int k = 0; k < 4; k++) {
                    int o = i * 20 + k * 5;
                    corners[o] = (float) ps[k].x();
                    corners[o + 1] = (float) ps[k].y();
                    corners[o + 2] = (float) ps[k].z();
                    corners[o + 3] = q.uv()[k * 2];
                    corners[o + 4] = q.uv()[k * 2 + 1];
                }
                normals[i * 3] = (float) q.normal().x();
                normals[i * 3 + 1] = (float) q.normal().y();
                normals[i * 3 + 2] = (float) q.normal().z();
                glows[i] = q.glows();
            }
        }

        /** @param eye camera in the mesh's space, to skip what faces away from it; null to draw everything */
        void render(PoseStack.Pose pose, VertexConsumer buffer, int light, boolean lit, @Nullable Vec3 eye, float power, float beam) {
            render(pose, buffer, light, lit, eye, power, beam, 0);
        }

        /** @param smashed rooms without a whole lamp */
        void render(PoseStack.Pose pose, VertexConsumer buffer, int light, boolean lit, @Nullable Vec3 eye, float power, float beam, int smashed) {
            int block = LightCoordsUtil.smoothBlock(light), sky = LightCoordsUtil.smoothSky(light);
            Matrix4f matrix = pose.pose();
            Vector3f p = new Vector3f(), n = new Vector3f();
            for (int i = 0; i < glows.length; i++) {
                if (eye != null) {
                    int c = i * 20;
                    double seen = normals[i * 3] * (eye.x - corners[c]) + normals[i * 3 + 1] * (eye.y - corners[c + 1]) + normals[i * 3 + 2] * (eye.z - corners[c + 2]);
                    if (seen < -0.1) continue;   // a little slack: some faces are slightly bent
                }
                pose.transformNormal(normals[i * 3], normals[i * 3 + 1], normals[i * 3 + 2], n);
                boolean out = smashed != 0 && rooms != null && rooms[i] >= 0 && (smashed >> rooms[i] & 1) != 0;
                float bright = out ? 0 : power;
                int l = lit && glows[i] && !out ? LightCoordsUtil.FULL_BRIGHT : light;
                for (int o = i * 20; o < i * 20 + 20; o += 5) {
                    matrix.transformPosition(corners[o], corners[o + 1], corners[o + 2], p);
                    buffer.addVertex(p.x, p.y, p.z, colors[o / 5], corners[o + 3], corners[o + 4], OverlayTexture.NO_OVERLAY,
                        lamps == null || l != light ? l : LightCoordsUtil.smoothPack(Math.max(block, (int) Math.max(lamps[o / 5] * bright, beams[o / 5] * beam)), sky), n.x, n.y, n.z);
                }
            }
        }
    }

    private final Baked barrel, box, barrelTies, boxTies;
    private final Baked doorWheel, doorLever, hull, house, below, wheel, card, lever, drum, radar, rope, net, catchBall, binFish, redLamp, alarmLamp, greenLamp, plate, jet, tuna, lid, pan, raw, stew, burnt, door, gull, wing, carranca, stare, gaze, ring, hatch, boxFish, minnow, anchor, chain, windlass;
    private final List<Baked> stowed, leaves, piles;
    private final List<Baked> stains;
    private final Leviathan leviathan = new Leviathan();
    private final SharkBody shark = new SharkBody();
    private final CoisaBody coisa = new CoisaBody();
    private final OlhoBody olho = new OlhoBody();
    private final IntrusoBody intruso = new IntrusoBody();
    private final CaranguejoBody caranguejo = new CaranguejoBody();
    private final ImitadorBody imitador = new ImitadorBody();
    private final PescadorBody pescador = new PescadorBody();
    private final MergulhadorBody mergulhador = new MergulhadorBody();
    private final FogoBody fogo = new FogoBody();
    private final Baked thread, hose, coupling, extinguisher;
    private final List<Baked> mimic, jaws;
    private final Baked mimicFrame;
    private final Map<Integer, Baked> rocks = new java.util.HashMap<>();
    private final DrownedFigure wide, slim;
    private final ItemModelResolver items;

    public ShipRenderer(EntityRendererProvider.Context context) {
        super(context);
        ShipModel model = ShipShape.get().model();
        Shade shade = new Shade(model.solids);
        Lamps lamps = ShipShape.get().lamps();
        hull = new Baked(model.hull, shade, lamps);
        house = new Baked(model.house, shade, lamps);
        below = new Baked(model.below, shade, lamps);
        wheel = new Baked(model.wheel);
        card = new Baked(model.card);
        lever = new Baked(model.lever);
        drum = new Baked(model.drum);
        radar = new Baked(model.radar);
        rope = new Baked(model.rope);
        net = new Baked(model.net);
        catchBall = new Baked(model.catchBall);
        binFish = new Baked(model.binFish);
        redLamp = new Baked(model.redLamp);
        alarmLamp = new Baked(model.alarmLamp);
        greenLamp = new Baked(model.greenLamp);
        plate = new Baked(model.plate);
        barrel = new Baked(model.barrel);
        mimic = model.mimic.stream().map(Baked::new).toList();
        jaws = List.of(new Baked(imitador.jaw(1)), new Baked(imitador.jaw(-1)));
        mimicFrame = new Baked(model.mimicFrame);
        thread = new Baked(model.thread);
        hose = new Baked(model.hose);
        extinguisher = new Baked(model.extinguisher);
        coupling = new Baked(mergulhador.coupling());
        box = new Baked(model.box);
        barrelTies = new Baked(model.barrelTies);
        boxTies = new Baked(model.boxTies);
        jet = new Baked(model.jet);
        tuna = new Baked(model.tuna);
        lid = new Baked(model.lid);
        pan = new Baked(model.pan);
        raw = new Baked(model.raw);
        stew = new Baked(model.stew);
        burnt = new Baked(model.burnt);
        door = new Baked(model.door);
        gull = new Baked(model.gull);
        carranca = new Baked(model.carranca);
        stare = new Baked(model.stare);
        gaze = new Baked(model.gaze);
        wide = new DrownedFigure(context, false);
        slim = new DrownedFigure(context, true);
        ring = new Baked(model.ring);
        wing = new Baked(model.wing);
        hatch = new Baked(model.hatch);
        boxFish = new Baked(model.boxFish);
        minnow = new Baked(model.minnow);
        piles = model.piles.stream().map(Baked::new).toList();
        doorWheel = new Baked(model.doorWheel);
        doorLever = new Baked(model.doorLever);
        leaves = model.leaves.stream().map(Baked::new).toList();
        anchor = new Baked(model.anchor);
        chain = new Baked(model.chain);
        windlass = new Baked(model.windlass);
        stowed = model.stowed.stream().map(m -> new Baked(m, shade)).toList();
        stains = model.stains.stream().map(Baked::new).toList();
        items = context.getItemModelResolver();
    }

    @Override
    public ShipRenderState createRenderState() {
        return new ShipRenderState();
    }

    @Override
    public void extractRenderState(ShipEntity ship, ShipRenderState state, float partial) {
        super.extractRenderState(ship, state, partial);
        ShipPose pose = ship.pose(partial);
        state.x = pose.x();
        state.y = pose.y();
        state.z = pose.z();
        state.yaw = pose.yaw();
        state.tilt = ship.tilt(partial);
        state.sheets = ship.slam().sheets(partial, ship.speed(), ship.sea());
        state.line = ship.line(partial);
        state.wheel = ship.wheel(partial);
        state.lever = ship.lever(partial);
        state.chain = ship.chain(partial);
        state.fish = ship.latest() == null ? 0 : ship.latest().netFish();
        state.cargo = ship.latest() == null ? 0 : ship.latest().cargo();
        state.machines = ship.machines();
        state.pipes = ship.pipes();
        state.plate = ship.plate(partial);
        state.tuna = ship.tuna(partial);
        state.stunned = ship.alive().stunned();
        state.lid = ship.lid(partial);
        state.antics = ship.antics();
        state.pan = ship.pan(partial);
        state.door = ship.door(partial);
        for (int i = 0; i < state.leaves.length; i++) state.leaves[i] = ship.leaf(i, partial);
        for (int i = 0; i < state.grips.length; i++) state.grips[i] = ship.grip(i, partial);
        state.bird = ship.bird(partial);
        state.idol = ship.idol(partial);
        state.idolYaw = ship.idolYaw(partial);
        state.birdYaw = ship.birdYaw(partial);
        state.wrong = wrong(ship, pose, partial);
        state.haunt = ship.haunt(partial);
        stones(state, pose);
        state.stance = ship.stance(partial);
        state.figure = state.haunt.drowned().at() == null ? null : DrownedFigure.of(ship.level(), state.haunt.drowned(), (ship.level().getGameTime() % 24000) + partial);
        Shark.Status jaws = ship.shark(partial);
        state.shark = jaws.isHere() ? state.tilt.undo(pose.toLocal(jaws.at())) : null;
        if (state.shark != null) {
            double yaw = Math.toRadians(jaws.yaw());
            Vec3 heads = pose.unrotate(new Vec3(Math.sin(yaw), 0, Math.cos(yaw)));
            state.sharkYaw = (float) Math.toDegrees(Math.atan2(heads.x, heads.z));
            state.sharkGape = jaws.gape();
        }
        for (int i = 0; i < 2; i++) {
            Lifebuoy.Ring it = state.antics.lifebuoy().rings().get(i);
            Vec3 out = ship.ring(i, partial);
            state.rings[i] = out == null ? null : state.tilt.undo(pose.toLocal(out));
            if (it.state() != Lifebuoy.HELD || !(ship.level().getEntity(it.holder()) instanceof net.minecraft.world.entity.Entity holder)) continue;
            Vec3 ahead = pose.unrotate(Vec3.directionFromRotation(0, holder.getViewYRot(partial)));
            state.ringYaw[i] = (float) Math.toDegrees(Math.atan2(ahead.x, ahead.z));
            state.rings[i] = pose.toLocal(holder.getPosition(partial)).add(ahead.scale(0.5)).add(0, 0.95, 0);
        }
        items.updateForNonLiving(state.loot, state.antics.gull().held(), ItemDisplayContext.GROUND, ship);
        state.crabs = ship.crabs(partial);
        state.freight = ship.freight(partial);
        while (state.prey.size() < state.crabs.crabs().size()) state.prey.add(new net.minecraft.client.renderer.item.ItemStackRenderState());
        for (int i = 0; i < state.crabs.crabs().size(); i++) items.updateForNonLiving(state.prey.get(i), state.crabs.crabs().get(i).held(), ItemDisplayContext.GROUND, ship);
        state.lamps = ship.lampPower();
        state.beam = state.lamps * Night.depth(partial);
        state.gloom = ship.gloom();
        state.time = (ship.level().getGameTime() % 24000) + partial;
        Visions.extract(ship, state, partial);
        // One light for the whole ship, from above everything
        BlockPos sky = BlockPos.containing(pose.x(), pose.y() + 30, pose.z());
        state.light = LightCoordsUtil.pack(ship.level().getBrightness(LightLayer.BLOCK, sky), ship.level().getBrightness(LightLayer.SKY, sky));
    }

    private static void stones(ShipRenderState state, ShipPose pose) {
        Nevoeiro.Status fog = state.antics.nevoeiro();
        state.stones.clear();
        float up = fog.thick() * fog.thick() * (3 - 2 * fog.thick());
        for (Nevoeiro.Rock r : fog.rocks()) state.stones.add(new ShipRenderState.Stone(state.tilt.undo(pose.toLocal(new Vec3(r.x(), fog.water() - (1 - up) * (PedraBody.height(r.seed()) + 3), r.z()))), r.seed()));
        Vec3 heads = pose.unrotate(new Vec3(0, 0, 1));
        state.stoneYaw = (float) Math.toDegrees(Math.atan2(heads.x, heads.z));
    }

    /** The wrong fish where it is drawn: in the hands of whoever has it, or on their face. */
    private static Intruso.Status wrong(ShipEntity ship, ShipPose pose, float partial) {
        Intruso.Status it = ship.wrong(partial);
        if (it.place() != Intruso.HELD && it.place() != Intruso.FACE) return it;
        if (!(ship.level().getEntity(it.who()) instanceof net.minecraft.world.entity.LivingEntity who)) return Intruso.Status.NONE;
        Minecraft mc = Minecraft.getInstance();
        boolean worn = it.place() == Intruso.FACE;
        // From within one sees something else, see Visions
        if (worn && who == mc.player && mc.options.getCameraType().isFirstPerson()) return Intruso.Status.NONE;
        Vec3 ahead = pose.unrotate(Vec3.directionFromRotation(0, who.getViewYRot(partial))), feet = pose.toLocal(who.getPosition(partial));
        Vec3 at = worn ? feet.add(0, who.getEyeHeight() + 0.06, 0) : feet.add(ahead.scale(0.62)).add(0, who.getEyeHeight() - 0.55, 0);
        // The eel is held across
        float yaw = (float) Math.toDegrees(Math.atan2(ahead.x, ahead.z)) + (it.kind() == Intruso.EEL ? 80 : 0);
        return new Intruso.Status(it.kind(), it.place(), at, yaw, it.swell(), it.who(), it.work());
    }

    @Override
    public void submit(ShipRenderState state, PoseStack stack, SubmitNodeCollector collector, CameraRenderState camera) {
        Vec3 eye = state.tilt.undo(new ShipPose(state.x, state.y, state.z, state.yaw).toLocal(camera.pos));
        boolean inside = ShipShape.isInside(eye);
        if (inside) {
            // The sea is still there for the game. A box around the camera hides all of it.
            stack.pushPose();
            stack.translate(camera.pos.x - state.x, camera.pos.y - state.y, camera.pos.z - state.z);
            stack.scale(-1, 1, 1);   // seen from within
            mask(aroundCamera, state, stack, collector);
            stack.popPose();
        }
        stack.pushPose();
        stack.rotate(Axis.YP.rotationDegrees(-state.yaw));
        stack.translate(0, ShipShape.DRAFT, 0);
        stack.rotate(state.tilt.rotation());
        stack.translate(0, -ShipShape.DRAFT, 0);
        int indoors = LightCoordsUtil.pack(Math.max(state.gloom, LightCoordsUtil.block(state.light)), LightCoordsUtil.sky(state.light));
        boolean lit = state.lamps > 0.5f;
        state.back.set(stack.last().pose()).invert();
        room(hull, state.light, lit, state, stack, collector, eye);
        room(house, indoors, lit, state, stack, collector, eye);
        float open = state.leaves[state.leaves.length - 1];
        boolean down = open > 0 && eye.y > ShipModel.DECK - 0.5 && eye.y < 30;
        if (inside || down || eye.y > ShipModel.DECK - 0.5 && (near(eye, ShipModel.TO_ENGINES) || near(eye, ShipModel.TO_FACTORY))) {
            int dark = LightCoordsUtil.pack(state.gloom, 0);
            room(below, dark, lit, state, stack, collector, eye);
            leaks(state, dark, stack, collector);
        }
        carried(plate, state.plate, 0, state, indoors, lit, stack, collector);
        // It never keeps still, unless someone hit it
        carried(tuna, state.tuna, state.stunned ? 0 : 11 * (float) Math.sin(state.time * 1.3), state, indoors, lit, stack, collector);
        antics(state, indoors, lit, stack, collector);
        haunting(state, inside || near(eye, ShipModel.TO_FACTORY), eye, stack, collector);
        fire(state, inside || down || near(eye, ShipModel.TO_ENGINES) || near(eye, ShipModel.TO_FACTORY), indoors, lit, stack, collector);
        boolean seen = inside || down || near(eye, ShipModel.TO_FACTORY);
        int cellar = LightCoordsUtil.pack(state.gloom, 0);
        if (seen) {
            push(stack, ShipModel.LID_AT);
            stack.rotate(Axis.ZP.rotationDegrees(-75 * state.lid));
            draw(lid, cellar, lit, state, stack, collector);
            stack.popPose();
        }
        doors(state, indoors, cellar, lit, inside, stack, collector);
        for (int side = -1; side <= 1; side += 2) {
            stack.pushPose();
            stack.translate(0, ShipModel.DECK + 0.4, side < 0 ? ShipModel.HATCH_FROM : ShipModel.HATCH_TO);
            stack.rotate(Axis.YP.rotationDegrees(-90 * side));
            stack.rotate(Axis.ZP.rotationDegrees(-192 * open));
            draw(hatch, state, stack, collector);
            stack.popPose();
        }
        if (!inside && down) mask(shaft, state, stack, collector);
        if (!inside) mask(openings, state, stack, collector);   // looking down the stairs must not show water either

        push(stack, ShipModel.WHEEL_AT);
        stack.rotate(Axis.ZP.rotationDegrees(state.wheel));
        draw(wheel, indoors, lit, state, stack, collector);
        stack.popPose();
        push(stack, ShipModel.CARD_AT);
        stack.rotate(Axis.XP.rotationDegrees(ShipModel.CARD_TILT));
        stack.rotate(Axis.YP.rotationDegrees(180 + state.yaw));   // its north stays where north is
        draw(card, indoors, lit, state, stack, collector);
        stack.popPose();
        push(stack, ShipModel.LEVER_AT);
        stack.rotate(Axis.XP.rotationDegrees(ShipModel.leverAngle(state.lever)));
        draw(lever, indoors, lit, state, stack, collector);
        stack.popPose();
        push(stack, ShipModel.DRUM_AT);
        stack.rotate(Axis.ZP.rotationDegrees(state.line * 57.3f / 0.42f));
        draw(drum, state, stack, collector);
        stack.popPose();
        push(stack, ShipModel.WINDLASS_AT);
        stack.rotate(Axis.XP.rotationDegrees(state.chain * 57.3f / 0.45f % 360));
        draw(windlass, state, stack, collector);
        stack.popPose();
        anchor(state, stack, collector);
        lifebuoys(state, stack, collector);
        sheets(state, stack, collector);
        shark(state, stack, collector);
        rocks(state, stack, collector);
        push(stack, ShipModel.RADAR_AT);
        stack.rotate(Axis.YP.rotationDegrees(state.time * 6 % 360));
        draw(radar, state, stack, collector);
        stack.popPose();

        // Status lights have their own battery. The alarm on the bridge and on the control desk blinks
        for (int i = 0; i <= Machinery.COUNT; i++) {
            boolean alarm = i == Machinery.COUNT;
            if (alarm && (state.machines.broken() == 0 && state.pipes.open() == 0 && !state.antics.cooler().frozen() || state.time % 20 < 10)) continue;
            for (ShipModel.P at : alarm ? ShipModel.ALARMS : List.of(ShipModel.LIGHTS.get(i))) {
                push(stack, at);
                draw(alarm && at.y() > ShipModel.BRIDGE ? alarmLamp : alarm || state.machines.isBroken(i) ? redLamp : greenLamp, state, stack, collector);
                stack.popPose();
            }
        }

        push(stack, ShipModel.FREEZER_LIGHT);
        draw(state.antics.cooler().frozen() || !state.machines.powered() ? redLamp : greenLamp, state, stack, collector);
        stack.popPose();

        if (state.cargo > 0 && seen) {
            push(stack, ShipModel.BIN_AT);
            stack.translate(0, Math.min(1, state.cargo / 100f) * 0.72f, 0);
            draw(binFish, cellar, lit, state, stack, collector);
            stack.popPose();
        }
        if (seen && Cooler.runs(state.antics.cooler(), state.machines.powered())) {
            // From one end of the conveyor to the other
            double from = ShipModel.boxAt(Cooler.HEAD).z() + 0.7, way = ShipModel.BELT_END - from;
            for (int k = 0; k < 7; k++) {
                stack.pushPose();
                stack.translate(1.3 + (k * 37 % 5 - 2) * 0.1, ShipModel.TWEEN + 0.97, from + (state.time * 0.05 + k * way / 7) % way);
                stack.rotate(Axis.YP.rotationDegrees(k * 73));
                stack.rotate(Axis.ZP.rotationDegrees(90));
                draw(minnow, cellar, lit, state, stack, collector);
                stack.popPose();
            }
        }

        for (int i = 0; i < (seen ? Cooler.PLACES : Cooler.PILES); i++) {
            int n = state.antics.cooler().box(i);
            if (n == 0) continue;
            ShipModel.P at = ShipModel.boxAt(i);
            stack.pushPose();
            boolean pen = i < Cooler.PILES;
            stack.translate(at.x(), pen ? at.y() : at.y() + 0.12 + 0.2 * n / Cooler.room(i), at.z());
            // The same heap three times would look odd
            if (!pen) stack.rotate(Axis.YP.rotationDegrees(90));
            else if (i == 1) stack.rotate(Axis.YP.rotationDegrees(180));
            draw(pen ? piles.get(Math.min(3, (n - 1) * 4 / Cooler.ROOM)) : boxFish, pen ? state.light : cellar, lit, state, stack, collector);
            stack.popPose();
        }

        // Rope and net below the tip of the boom
        ShipModel.P tip = ShipModel.BOOM_TIP;
        double top = FishingNet.position(state.line).y + BAG_TOP, length = tip.y() - top;
        for (double y = 0; y < length; y++) {
            stack.pushPose();
            stack.translate(tip.x(), tip.y() - y, tip.z());
            stack.scale(1, (float) Math.min(1, length - y), 1);
            draw(rope, state, stack, collector);
            stack.popPose();
        }
        stack.pushPose();
        stack.translate(tip.x(), top, tip.z());
        draw(net, state, stack, collector);
        if (state.fish > 0) {
            float size = 0.4f + 0.6f * Math.min(1, state.fish / (float) FishingNet.CAPACITY);
            stack.translate(0, -2.3 + 1.3 * size, 0);
            stack.scale(size, size, size);
            draw(catchBall, state, stack, collector);
        }
        stack.popPose();
        stack.popPose();
        super.submit(state, stack, collector, camera);
    }

    private void doors(ShipRenderState state, int indoors, int cellar, boolean lit, boolean inside, PoseStack stack, SubmitNodeCollector collector) {
        for (int i = 0; i < leaves.size(); i++) {
            ShipModel.Door door = ShipModel.DOORS.get(i);
            boolean below = door.hinge().y() < ShipModel.DECK;
            if (below && !inside) continue;
            push(stack, door.hinge());
            stack.rotate(Axis.YP.rotationDegrees((float) (door.shut() + (door.open() - door.shut()) * state.leaves[i])));
            // Those on the outer walls are lit by the sky
            int light = below ? cellar : i < 5 ? state.light : indoors;
            draw(leaves.get(i), light, lit, state, stack, collector);
            push(stack, door.grip());
            stack.rotate(Axis.XP.rotationDegrees(state.grips[i] * (door.steel() ? 480 : -50)));
            draw(door.steel() ? doorWheel : doorLever, light, lit, state, stack, collector);
            stack.popPose();
            stack.popPose();
        }
    }

    private void shark(ShipRenderState state, PoseStack stack, SubmitNodeCollector collector) {
        if (state.shark == null) return;
        stack.pushPose();
        stack.translate(state.shark.x, state.shark.y, state.shark.z);
        // The ship leans, it does not
        stack.rotate(state.tilt.rotation().conjugate());
        stack.rotate(Axis.YP.rotationDegrees(state.sharkYaw));
        int light = lamplight(state.light, state, stack);
        Baked body = new Baked(shark.pose(state.sharkGape, state.time * 2 * Math.PI * 1200 / 24000 * (state.sharkGape > 0 ? 2 : 1)));
        collector.submitCustomGeometry(stack, SHARK, (pose, buffer) -> body.render(pose, buffer, light, true, null, 0, 0));
        stack.popPose();
    }

    private void rocks(ShipRenderState state, PoseStack stack, SubmitNodeCollector collector) {
        if (state.stones.isEmpty()) {
            rocks.clear();
            return;
        }
        for (ShipRenderState.Stone stone : state.stones) {
            stack.pushPose();
            stack.translate(stone.at().x, stone.at().y, stone.at().z);
            // The ship leans, they do not
            stack.rotate(state.tilt.rotation().conjugate());
            stack.rotate(Axis.YP.rotationDegrees(state.stoneYaw));
            Baked body = rocks.computeIfAbsent(stone.seed(), seed -> new Baked(PedraBody.mesh(seed)));
            // No lamp gets to them: they are black against the fog
            int light = state.light;
            collector.submitCustomGeometry(stack, PEDRA, (pose, buffer) -> body.render(pose, buffer, light, false, null, 0, 0));
            stack.popPose();
        }
    }

    /** At the rail, in somebody's hands, or out at the end of its rope. */
    private void lifebuoys(ShipRenderState state, PoseStack stack, SubmitNodeCollector collector) {
        for (int i = 0; i < 2; i++) {
            ShipModel.P home = ShipModel.buoyAt(i);
            Vec3 at = state.rings[i];
            boolean held = state.antics.lifebuoy().rings().get(i).state() == Lifebuoy.HELD;
            stack.pushPose();
            if (at == null) {
                stack.translate(home.x(), home.y(), home.z());
                stack.rotate(Axis.ZP.rotationDegrees(90));
            } else {
                stack.translate(at.x, at.y, at.z);
                if (held) {
                    stack.rotate(Axis.YP.rotationDegrees(state.ringYaw[i]));
                    stack.rotate(Axis.XP.rotationDegrees(90));
                }
            }
            draw(ring, state, stack, collector);
            stack.popPose();
            if (at == null) continue;
            Vec3 last = new Vec3(home.x(), ShipModel.DECK + 0.25, home.z());
            if (!held && Math.abs(at.x) > ShipModel.WIDTH) {
                // Over the rail
                Vec3 rail = new Vec3(Math.signum(home.x()) * (ShipModel.halfWidth(home.z(), ShipModel.DECK) + 0.05), ShipModel.DECK + 1.08, home.z());
                line(rope, last, rail, state, stack, collector);
                last = rail;
            }
            Vec3 from = last, bend = from.lerp(at, 0.5).add(0, -Math.min(1.6, from.distanceTo(at) * 0.12), 0);
            int n = Math.clamp((int) Math.ceil(from.distanceTo(at)), 1, 40);
            for (int k = 1; k <= n; k++) {
                double t = k / (double) n;
                Vec3 next = from.lerp(bend, t).lerp(bend.lerp(at, t), t);
                piece(rope, last, next, state, stack, collector);
                last = next;
            }
        }
    }

    /** Those that are up, and the one that is not: its chain sags as long as it is slack. */
    private void anchor(ShipRenderState state, PoseStack stack, SubmitNodeCollector collector) {
        Anchor.Status it = state.antics.anchor();
        boolean out = state.chain > 0.3f;
        for (int i = 0; i < 2; i++) {
            int side = i == 0 ? -1 : 1;
            boolean lost = side < 0 ? it.left() < 2 : it.left() < 1;
            if (!lost && !(out && it.side() == side)) draw(stowed.get(i), state, stack, collector);
        }
        // From where it goes over the side to the foot it has
        for (Snare.Tied t : state.antics.snare().tied()) {
            if (!t.aboard()) continue;
            Vec3 edge = t.kind() == Snare.ROPE ? new Vec3(-6, ShipModel.DECK + 0.1, 3.6) : new Vec3(it.side() * (ShipModel.halfWidth(26, ShipModel.FORE_DECK) - 0.3), ShipModel.FORE_DECK + 0.1, 26);
            line(t.kind() == Snare.ROPE ? rope : chain, t.at().add(0, 0.12, 0), edge, state, stack, collector);
        }
        if (!out) return;
        ShipModel.P eye = ShipModel.HAWSE;
        Vec3 from = new Vec3(it.side() * (eye.x() + 0.12), eye.y(), eye.z()), to = from.add(0, -state.chain, 0), bend = from.lerp(to, 0.5);
        if (it.at() != null) {
            to = state.tilt.undo(new ShipPose(state.x, state.y, state.z, state.yaw).toLocal(it.at())).add(0, 0.3, 0);
            double sag = Math.sqrt(Math.max(0, state.chain * state.chain - from.distanceToSqr(to)));
            bend = from.lerp(to, 0.5);
            bend = new Vec3(bend.x, Math.max(Math.min(to.y, bend.y), bend.y - sag), bend.z);
        }
        int links = Math.clamp((int) Math.ceil(from.distanceTo(bend) + bend.distanceTo(to)), 1, 80);
        Vec3 last = from;
        for (int i = 1; i <= links; i++) {
            double t = i / (double) links;
            Vec3 next = from.lerp(bend, t).lerp(bend.lerp(to, t), t);
            piece(chain, last, next, state, stack, collector);
            last = next;
        }
        stack.pushPose();
        stack.translate(to.x, to.y, to.z);
        if (it.at() != null) stack.rotate(Axis.XP.rotationDegrees(-80));   // lying on the bottom, its foot ahead
        draw(anchor, state, stack, collector);
        stack.popPose();
    }

    private static void line(Baked mesh, Vec3 from, Vec3 to, ShipRenderState state, PoseStack stack, SubmitNodeCollector collector) {
        int n = Math.max(1, (int) Math.ceil(from.distanceTo(to)));
        for (int i = 0; i < n; i++) piece(mesh, from.lerp(to, i / (double) n), from.lerp(to, (i + 1.0) / n), state, stack, collector);
    }

    /** A mesh one block long, downwards, stretched between two points. */
    private static void piece(Baked mesh, Vec3 from, Vec3 to, ShipRenderState state, PoseStack stack, SubmitNodeCollector collector) {
        Vec3 way = to.subtract(from);
        stack.pushPose();
        stack.translate(from.x, from.y, from.z);
        stack.rotate(new org.joml.Quaternionf().rotationTo(0, -1, 0, (float) way.x, (float) way.y, (float) way.z));
        stack.scale(1, (float) way.length(), 1);
        draw(mesh, state, stack, collector);
        stack.popPose();
    }

    private static void carried(Baked mesh, @Nullable Burden it, float wriggle, ShipRenderState state, int indoors, boolean lit, PoseStack stack, SubmitNodeCollector collector) {
        if (it == null) return;
        stack.pushPose();
        stack.translate(it.at().x, it.at().y, it.at().z);
        stack.rotate(Axis.YP.rotationDegrees(it.yaw() + wriggle));
        stack.rotate(Axis.XP.rotationDegrees(-it.pitch() + wriggle * 0.4f));
        if (it.flat()) stack.rotate(Axis.ZP.rotationDegrees(90));
        draw(mesh, ShipModel.indoors(it.at().x, it.at().y, it.at().z) ? indoors : state.light, lit, state, stack, collector);
        stack.popPose();
    }

    /** Wet floors, the pan, the toilet and the gull. */
    private void antics(ShipRenderState state, int indoors, boolean lit, PoseStack stack, SubmitNodeCollector collector) {
        List<Slick.Spot> spots = state.antics.slick().spots();
        for (int i = 0; i < spots.size(); i++) {
            Slick.Spot spot = spots.get(i);
            boolean in = ShipModel.indoors(spot.at().x, spot.at().y + 0.5, spot.at().z);
            stack.pushPose();
            // Over the tiles, and each a little higher than the last, or they flicker
            stack.translate(spot.at().x, spot.at().y + (in ? 0.055 : 0.02) + i * 0.0015, spot.at().z);
            stack.rotate(Axis.YP.rotationDegrees((float) (spot.at().x + spot.at().z) * 97 % 360));
            stack.scale(spot.size(), 1, spot.size());
            draw(stains.get(spot.kind()), in ? indoors : state.light, lit, state, stack, collector);
            stack.popPose();
        }
        Galley.Status dinner = state.antics.galley();
        stack.pushPose();
        stack.translate(state.pan.x, state.pan.y, state.pan.z);
        if (dinner.fallen()) stack.rotate(Axis.ZP.rotationDegrees(-97));
        draw(pan, indoors, lit, state, stack, collector);
        if (dinner.fish() > 0) draw(dinner.cook() >= Galley.BURNT ? burnt : dinner.cook() >= Galley.DONE ? stew : raw, indoors, lit, state, stack, collector);
        stack.popPose();

        push(stack, ShipModel.DOOR_AT);
        stack.rotate(Axis.YP.rotationDegrees(90 * state.door));
        draw(door, indoors, lit, state, stack, collector);
        stack.popPose();
        if (state.antics.toilet().jet()) {
            push(stack, ShipModel.BOWL);
            stack.rotate(Axis.XP.rotationDegrees(-90));
            for (int k = 0; k < 3; k++) {
                stack.pushPose();
                stack.rotate(Axis.ZP.rotationDegrees(state.time * 37 % 360 + k * 50));
                stack.scale(1.5f + k * 0.8f, 1.5f + k * 0.8f, 0.8f);
                draw(jet, indoors, lit, state, stack, collector);
                stack.popPose();
                stack.translate(0, 0, 0.58);
            }
            stack.popPose();
        }

        if (state.idol != null) {
            stack.pushPose();
            stack.translate(state.idol.x, state.idol.y, state.idol.z);
            stack.rotate(Axis.YP.rotationDegrees(state.idolYaw));
            draw(carranca, state, stack, collector);
            if (state.antics.carranca().awake()) draw(stare, state, stack, collector);
            stack.popPose();
        }

        if (state.wrong.at() != null) {
            stack.pushPose();
            stack.translate(state.wrong.at().x, state.wrong.at().y, state.wrong.at().z);
            stack.rotate(Axis.YP.rotationDegrees(state.wrong.yaw()));
            Baked body = new Baked(intruso.pose(state.wrong.kind(), state.wrong.swell(), state.wrong.place() == Intruso.FACE, state.time));
            int light = lamplight(ShipModel.indoors(state.wrong.at().x, state.wrong.at().y + 0.3, state.wrong.at().z) ? indoors : state.light, state, stack);
            collector.submitCustomGeometry(stack, INTRUSO, (pose, buffer) -> body.render(pose, buffer, light, true, null, 0, 0));
            stack.popPose();
        }

        for (Carga.Piece it : state.freight.pieces()) {
            stack.pushPose();
            stack.translate(it.at().x, it.at().y, it.at().z);
            stack.rotate(Axis.YP.rotationDegrees(it.yaw()));
            if (!it.isDrum()) stack.scale(it.size(), it.size(), it.size());
            if (it.isLashed()) draw(it.isDrum() ? barrelTies : boxTies, state, stack, collector);
            else if (it.isDrum()) {
                stack.translate(0, Carga.ROUND, 0);
                stack.rotate(Axis.XP.rotationDegrees(it.spin()));
                stack.rotate(Axis.ZP.rotationDegrees(90));
                stack.translate(0, -0.475, 0);
            }
            draw(it.isDrum() ? barrel : box, state, stack, collector);
            stack.popPose();
        }

        for (int i = 0; i < state.crabs.crabs().size(); i++) {
            Caranguejos.Seen crab = state.crabs.crabs().get(i);
            int mood = crab.mood();
            boolean over = mood == Caranguejos.LIES || mood == Caranguejos.FLIES;
            stack.pushPose();
            stack.translate(crab.at().x, crab.at().y, crab.at().z);
            stack.rotate(Axis.YP.rotationDegrees(crab.yaw()));
            // Up the hull, belly to it; or on its back
            if (mood == Caranguejos.CLIMBS) stack.rotate(Axis.XP.rotationDegrees(-90));
            if (over) {
                stack.translate(0, 0.36, 0);
                stack.rotate(Axis.ZP.rotationDegrees(180));
            }
            Baked body = new Baked(caranguejo.pose(state.time + crab.id() * 17, mood == Caranguejos.THREATENS ? 0.15 : over ? 0.4 : 1, mood == Caranguejos.THREATENS || !crab.held().isEmpty() ? 1 : over ? 0.4 : 0, over));
            int light = lamplight(state.light, state, stack);
            collector.submitCustomGeometry(stack, CARANGUEJO, (pose, buffer) -> body.render(pose, buffer, light, true, null, 0, 0));
            if (!crab.held().isEmpty()) {
                stack.translate(0.04, 0.62, 0.36);
                state.prey.get(i).submit(stack, collector, light, OverlayTexture.NO_OVERLAY, 0);
            }
            stack.popPose();
        }

        if (state.bird == null) return;
        boolean flying = state.antics.gull().flying();
        stack.pushPose();
        stack.translate(state.bird.x, state.bird.y, state.bird.z);
        stack.rotate(Axis.YP.rotationDegrees(state.birdYaw));
        draw(gull, state, stack, collector);
        for (int s = 1; s >= -1; s -= 2) {
            stack.pushPose();
            stack.translate(s * 0.11, 0.31, 0.02);
            stack.rotate(Axis.YP.rotationDegrees(flying ? s > 0 ? 0 : 180 : s > 0 ? 82 : 98));
            if (flying) stack.rotate(Axis.ZP.rotationDegrees(8 + 32 * (float) Math.sin(state.time * 0.9)));
            draw(wing, state, stack, collector);
            stack.popPose();
        }
        if (!state.loot.isEmpty()) {
            stack.translate(0, 0.22, 0.46);
            state.loot.submit(stack, collector, lamplight(state.light, state, stack), OverlayTexture.NO_OVERLAY, 0);
        }
        stack.popPose();
    }

    /** Him, upside down in the deep, and his line. */
    private void pescador(ShipRenderState state, PoseStack stack, SubmitNodeCollector collector) {
        Pescador.Status it = state.haunt.pescador();
        if (!it.isHere()) return;
        List<Vec3> line = it.line();
        for (int i = 0; i + 1 < line.size(); i++) {
            Vec3 way = line.get(i + 1).subtract(line.get(i));
            stack.pushPose();
            stack.translate(line.get(i).x, line.get(i).y, line.get(i).z);
            stack.rotate(new org.joml.Quaternionf().rotationTo(0, -1, 0, (float) way.x, (float) way.y, (float) way.z));
            stack.scale(1, (float) way.length(), 1);
            // Wet, so that it glints a little
            draw(thread, LightCoordsUtil.pack(Math.max(8, state.gloom), 0), false, state, stack, collector);
            stack.popPose();
        }
        double pull = it.victim() == -1 ? 0 : 1;
        Baked body = new Baked(pescador.pose(state.time, pull)), glow = new Baked(pescador.glow(state.time, pull));
        stack.pushPose();
        stack.translate(it.boat().x, it.boat().y + 0.06 * Math.sin(state.time * 0.05), it.boat().z);
        if (it.out() > 0) stack.rotate(Axis.YP.rotationDegrees(180));
        stack.rotate(Axis.XP.rotationDegrees(180));
        // As much as his lantern gives
        int light = LightCoordsUtil.pack(Math.max(8, state.gloom), 0), full = LightCoordsUtil.pack(15, 15);
        collector.submitCustomGeometry(stack, PESCADOR, (pose, buffer) -> body.render(pose, buffer, light, true, null, 0, 0));
        collector.submitCustomGeometry(stack, PESCADOR, (pose, buffer) -> glow.render(pose, buffer, full, true, null, 0, 0));
        stack.popPose();
    }

    /** Water that the hull throws up. */
    private static void sheets(ShipRenderState state, PoseStack stack, SubmitNodeCollector collector) {
        for (SheetBody.Sheet sheet : state.sheets) {
            stack.pushPose();
            stack.translate(sheet.side() * 7, sheet.base() + 1, (sheet.front() + sheet.back()) / 2);
            int light = lamplight(state.light, state, stack);
            stack.popPose();
            Baked body = new Baked(SheetBody.pose(sheet, state.time));
            collector.submitCustomGeometry(stack, LAMINA, (pose, buffer) -> body.render(pose, buffer, light, false, null, 0, 0));
        }
    }

    /** Flames, and the extinguishers that are on their hooks. */
    private void fire(ShipRenderState state, boolean below, int indoors, boolean lit, PoseStack stack, SubmitNodeCollector collector) {
        Fogo.Status it = state.antics.fogo();
        for (int i = 0; i < it.hooks().size(); i++) {
            ShipModel.P at = ShipModel.EXTINGUISHERS.get(i);
            if (it.hooks().get(i) < 0 || !below && at.y() < ShipModel.DECK) continue;
            push(stack, at);
            draw(extinguisher, at.y() < ShipModel.DECK ? LightCoordsUtil.pack(state.gloom, 0) : indoors, lit, state, stack, collector);
            stack.popPose();
        }
        int full = LightCoordsUtil.pack(15, 15);
        for (Fogo.Flame flame : it.flames()) {
            if (!below && flame.at().y < ShipModel.DECK - 0.5) continue;
            stack.pushPose();
            // Over the tiles
            stack.translate(flame.at().x, flame.at().y + 0.06, flame.at().z);
            Baked body = new Baked(fogo.pose((int) Math.round(flame.at().x * 2) * 31 + (int) Math.round(flame.at().z * 2), state.time, flame.size()));
            collector.submitCustomGeometry(stack, FOGO, (pose, buffer) -> body.render(pose, buffer, full, true, null, 0, 0));
            stack.popPose();
        }
    }

    /** The diver, his face behind the glass, and his hose. */
    private void mergulhador(ShipRenderState state, boolean below, PoseStack stack, SubmitNodeCollector collector) {
        Mergulhador.Status it = state.haunt.mergulhador();
        if (!it.isHere()) return;
        int dark = LightCoordsUtil.pack(state.gloom, 0);
        List<Vec3> line = it.line();
        for (int i = 0; i + 1 < line.size(); i++) {
            Vec3 a = line.get(i), way = line.get(i + 1).subtract(a);
            if (!below && Math.max(a.y, a.y + way.y) < ShipModel.DECK - 0.5) continue;
            stack.pushPose();
            stack.translate(a.x, a.y, a.z);
            stack.rotate(new org.joml.Quaternionf().rotationTo(0, -1, 0, (float) way.x, (float) way.y, (float) way.z));
            boolean end = i + 2 == line.size();
            if (end) {
                stack.pushPose();
                stack.translate(0, -way.length(), 0);
                int light = lamplight(LightCoordsUtil.pack(Math.max(7, state.gloom), 0), state, stack);   // brass: it glints, or nobody would find it
                collector.submitCustomGeometry(stack, MERGULHADOR, (pose, buffer) -> coupling.render(pose, buffer, light, true, null, 0, 0));
                stack.popPose();
            }
            stack.scale(1, (float) way.length(), 1);
            draw(hose, dark, true, state, stack, collector);
            stack.popPose();
        }
        if (!below && it.at().y < ShipModel.DECK - 0.5 && it.state() != Mergulhador.CLIMBS && it.state() != Mergulhador.SINKS) return;
        boolean walks = it.state() == Mergulhador.WALKS || it.state() == Mergulhador.LEAVES || it.state() == Mergulhador.CLIMBS;
        var look = new MergulhadorBody.Look(state.time, walks ? 1 : 0, it.victim() != -1 ? 1 : 0, it.state() == Mergulhador.BREATHES ? 1 : 0, it.air() / 100.0);
        Baked body = new Baked(mergulhador.pose(look)), glow = new Baked(mergulhador.glow(look));
        stack.pushPose();
        stack.translate(it.at().x, it.at().y, it.at().z);
        stack.rotate(Axis.YP.rotationDegrees(it.yaw()));
        stack.pushPose();
        stack.translate(0, 1.2, 0);
        int light = lamplight(dark, state, stack), shine = LightCoordsUtil.pack(Math.max(9, state.gloom), 0);
        stack.popPose();
        collector.submitCustomGeometry(stack, MERGULHADOR, (pose, buffer) -> body.render(pose, buffer, light, true, null, 0, 0));
        collector.submitCustomGeometry(stack, MERGULHADOR, (pose, buffer) -> glow.render(pose, buffer, shine, true, null, 0, 0));
        stack.popPose();
    }

    /** The door that is none: only for those who see it. */
    private void mimic(ShipRenderState state, PoseStack stack, SubmitNodeCollector collector, boolean below) {
        Imitador.Status it = state.haunt.imitador();
        if (!it.isHere() || !Visions.seesDoor() || it.place().steel() != below) return;
        Imitador.Spot at = it.place();
        // A breath now and then, in the seam
        float breath = Math.max(0, (float) Math.sin(state.time * 0.075) - 0.35f) * 7;
        float turned = it.victim() == -1 ? breath : 118 * it.open() - 60 * it.sunk() * it.sunk();
        stack.pushPose();
        stack.translate(at.at().x, at.at().y, at.at().z);
        stack.rotate(Axis.YP.rotationDegrees(at.yaw()));
        int dark = LightCoordsUtil.pack(state.gloom, 0);
        boolean lit = state.lamps > 0.5f;
        draw(mimicFrame, dark, lit, state, stack, collector);
        stack.pushPose();
        stack.translate(0, 1, 0.3);
        int light = lamplight(dark, state, stack);
        stack.popPose();
        Baked gullet = new Baked(imitador.gullet(state.time, it.open(), it.sunk()));
        collector.submitCustomGeometry(stack, IMITADOR, (pose, buffer) -> gullet.render(pose, buffer, light, true, null, 0, 0));
        for (int i = 0; i < 2; i++) {
            int side = i == 0 ? 1 : -1;
            stack.pushPose();
            stack.translate(side * ImitadorBody.WIDE, 0, 0);
            stack.rotate(Axis.YP.rotationDegrees(side * turned));
            draw(mimic.get(i + (at.steel() ? 2 : 0)), dark, lit, state, stack, collector);
            Baked jaw = jaws.get(i);
            collector.submitCustomGeometry(stack, IMITADOR, (pose, buffer) -> jaw.render(pose, buffer, light, true, null, 0, 0));
            if (i == 1) {
                // Its wheel or lever, on the leaf to starboard
                stack.translate(at.steel() ? 0.5 : 0.36, 1.02, 0.09);
                stack.rotate(Axis.YP.rotationDegrees(-90));
                stack.rotate(Axis.XP.rotationDegrees(it.undone() * (at.steel() ? 480 : -50)));
                draw(at.steel() ? doorWheel : doorLever, dark, lit, state, stack, collector);
            }
            stack.popPose();
        }
        stack.popPose();
    }

    /** What the night brought. */
    private void haunting(ShipRenderState state, boolean below, Vec3 eye, PoseStack stack, SubmitNodeCollector collector) {
        if (state.figure != null) man(state.haunt.drowned(), state.figure, state, stack, collector);
        if (state.falseMan != null && state.falseFigure != null) man(state.falseMan, state.falseFigure, state, stack, collector);
        thing(state.haunt.cellar(), state.stance, state, below, stack, collector);
        if (state.falseThing != null) thing(state.falseThing, state.falseStance, state, below, stack, collector);
        pescador(state, stack, collector);
        mergulhador(state, below, stack, collector);
        mimic(state, stack, collector, false);
        if (below) mimic(state, stack, collector, true);
        if (below) return;
        Olho.Status open = state.haunt.olho();
        if (open.at() != null) {
            // It looks at whoever looks, at each of them
            Vec3 way = eye.subtract(open.at());
            stack.pushPose();
            stack.translate(open.at().x, open.at().y, open.at().z);
            stack.rotate(Axis.YP.rotationDegrees((float) Math.toDegrees(Math.atan2(way.x, way.z))));
            stack.scale((float) Olho.SIZE, (float) Olho.SIZE, (float) Olho.SIZE);
            // Now and then it blinks
            float blink = state.time % 190 < 7 ? Math.abs(state.time % 190 - 3.5f) / 3.5f : 1;
            int glow = LightCoordsUtil.smoothPack(Math.max(LightCoordsUtil.smoothBlock(state.light), 8 * 16), LightCoordsUtil.smoothSky(state.light));
            Baked body = new Baked(olho.pose(open.lids() * blink, Math.atan2(way.y, way.horizontalDistance()), state.time));
            collector.submitCustomGeometry(stack, OLHO, (pose, buffer) -> body.render(pose, buffer, glow, true, null, 0, 0));
            stack.popPose();
        }
        huge(state, stack, collector);
    }

    private void man(Afogado.Status man, DrownedFigure.State figure, ShipRenderState state, PoseStack stack, SubmitNodeCollector collector) {
        if (man.at() != null) {
            stack.pushPose();
            stack.translate(man.at().x, man.at().y, man.at().z);
            stack.rotate(Axis.YP.rotationDegrees(man.yaw()));
            // The game's figures hang upside down and look the other way
            stack.pushPose();
            stack.rotate(Axis.YP.rotationDegrees(180));
            stack.scale(-0.9375f, -0.9375f, 0.9375f);
            stack.translate(0, -1.501, 0);
            DrownedFigure model = figure.isSlim() ? slim : wide;
            collector.submitModel(model, figure, stack, model.renderType(figure.texture()), lamplight(state.light, state, stack), OverlayTexture.NO_OVERLAY, 0);
            stack.popPose();
            if (!figure.isHidden()) draw(gaze, state, stack, collector);
            stack.popPose();
        }
    }

    private void thing(Coisa.Status thing, ShipEntity.Stance s, ShipRenderState state, boolean below, PoseStack stack, SubmitNodeCollector collector) {
        if (thing.at() != null && (below || thing.at().y > ShipModel.DECK - 1)) {
            boolean eats = thing.act() == Coisa.EATS;
            float walks = thing.act() == Coisa.STILL || eats ? 0 : 1;
            // It cannot get up any higher than the ceiling
            double rise = s.rise() * Math.clamp((2.1 / thing.size() - CoisaBody.LOW) / (CoisaBody.HIGH - CoisaBody.LOW), 0, 1);
            Baked body = new Baked(coisa.pose(new CoisaBody.Look(state.time, walks, eats ? 0.35 + 0.35 * Math.sin(state.time * 0.5) : s.gape(), rise, s.reach(), s.holds(), thing.up())));
            stack.pushPose();
            Vec3 middle = thing.middle();
            stack.translate(middle.x, middle.y, middle.z);
            int light = lamplight(LightCoordsUtil.pack(state.gloom, 0), state, stack);
            stack.popPose();
            stack.pushPose();
            stack.translate(thing.at().x, thing.at().y, thing.at().z);
            stack.rotate(Axis.YP.rotationDegrees(thing.yaw()));
            // Over the wall to the ceiling
            stack.rotate(Axis.ZP.rotationDegrees(180 * thing.up()));
            stack.scale(thing.size(), thing.size(), thing.size());
            collector.submitCustomGeometry(stack, COISA, (pose, buffer) -> body.render(pose, buffer, light, true, null, 0, 0));
            stack.popPose();
        }
    }

    private void huge(ShipRenderState state, PoseStack stack, SubmitNodeCollector collector) {
        Grande.Status big = state.haunt.huge();
        if (!big.isSeen()) return;
        stack.pushPose();
        // The ship leans, it does not
        stack.translate(0, ShipShape.DRAFT, 0);
        stack.rotate(state.tilt.rotation().conjugate());
        stack.translate(0, -ShipShape.DRAFT, 0);
        float part = state.time % 1;
        if (big.state() == Grande.GULPS) {
            // Straight up from below, its jaws along the ship
            stack.translate(big.at().x, ShipShape.DRAFT + Leviathan.lunge(big.act() + part), big.at().z);
            stack.rotate(Axis.XP.rotationDegrees(-90));
            stack.translate(0, 0, -Leviathan.SNOUT);
        } else {
            stack.translate(big.at().x, big.at().y, big.at().z);
            stack.rotate(Axis.YP.rotationDegrees(big.yaw()));
            stack.rotate(Axis.XP.rotationDegrees(-7));
        }
        // The light at its head is what counts
        stack.pushPose();
        stack.translate(0, 0, Leviathan.SNOUT - 6);
        int lit = lamplight(state.light, state, stack), light = LightCoordsUtil.smoothPack(Math.max(LightCoordsUtil.smoothBlock(lit), 9 * 16), LightCoordsUtil.smoothSky(lit));   // never quite black: this is when it is seen
        stack.popPose();
        float size = (float) Leviathan.SIZE;
        stack.scale(size, size, size);
        Baked body = new Baked(leviathan.pose(big.gape(part), state.time * Leviathan.BEAT));
        collector.submitCustomGeometry(stack, LEVIATHAN, (pose, buffer) -> body.render(pose, buffer, light, true, null, 0, 0));
        stack.popPose();
    }

    private void leaks(ShipRenderState state, int light, PoseStack stack, SubmitNodeCollector collector) {
        Leaks.Status pipes = state.pipes;
        if (pipes.level() > 0.01f) draw(new Baked(ShipModel.flood(pipes.level(), state.time)), light, true, state, stack, collector);
        for (int i = 0; i < ShipModel.LEAKS.size(); i++) {
            Vec3 at = Leaks.at(i), out = Leaks.out(i);
            float yaw = (float) Math.toDegrees(Math.atan2(out.x, out.z));
            stack.pushPose();
            stack.translate(at.x, at.y, at.z);
            stack.rotate(Axis.YP.rotationDegrees(yaw));
            if (pipes.fitted() == i || (pipes.patched() >> i & 1) != 0) {
                stack.translate(0, 0, 0.05);
                // Never quite straight
                stack.rotate(Axis.ZP.rotationDegrees(i * 7 - 6));
                stack.rotate(Axis.YP.rotationDegrees(90));
                draw(plate, light, true, state, stack, collector);
            } else if (pipes.isOpen(i)) {
                // Three lengths of water that bend down and shiver
                for (int k = 0; k < 3; k++) {
                    stack.rotate(Axis.XP.rotationDegrees(k * 14 + 3 * (float) Math.sin(state.time * 1.7 + k)));
                    stack.rotate(Axis.ZP.rotationDegrees(state.time * 31 % 360));
                    stack.pushPose();
                    float wide = 1 + k * 0.7f;
                    stack.scale(wide, wide, 0.8f);
                    draw(jet, light, true, state, stack, collector);
                    stack.popPose();
                    stack.rotate(Axis.ZP.rotationDegrees(-state.time * 31 % 360));
                    stack.translate(0, 0, 0.76);
                }
            }
            stack.popPose();
        }
    }

    private static void push(PoseStack stack, ShipModel.P at) {
        stack.pushPose();
        stack.translate(at.x(), at.y(), at.z());
    }

    private static boolean near(Vec3 eye, ShipModel.Stairs stairs) {
        return Math.hypot(eye.x - stairs.x0(), eye.z - stairs.zTop()) < 16;
    }

    private static Model.Simple waterMask(ModelPart.Cube... cubes) {
        return new Model.Simple(new ModelPart(List.of(cubes), Map.of()), texture -> RenderTypes.waterMask());
    }

    /** Lid over a stairwell in the deck. */
    private static ModelPart.Cube lid(ShipModel.Stairs s) {
        return new ModelPart.Cube(0, 0, (float) s.x0() * 16, (float) ShipModel.DECK * 16 - 1, (float) s.z0() * 16, (float) (s.x1() - s.x0()) * 16, 1, (float) (s.z1() - s.z0()) * 16,
            0, 0, 0, false, 64, 64, Set.of(Direction.UP));
    }

    private static void mask(Model.Simple model, ShipRenderState state, PoseStack stack, SubmitNodeCollector collector) {
        collector.submitModel(model, Unit.INSTANCE, stack, TEXTURE, state.light, OverlayTexture.NO_OVERLAY, 0);
    }

    private static void draw(Baked mesh, ShipRenderState state, PoseStack stack, SubmitNodeCollector collector) {
        draw(mesh, state.light, true, state, stack, collector);
    }

    /** Something small: all of it as bright as it is where it hangs. */
    private static void draw(Baked mesh, int light, boolean lit, ShipRenderState state, PoseStack stack, SubmitNodeCollector collector) {
        int here = lamplight(light, state, stack);
        collector.submitCustomGeometry(stack, TYPE, (pose, buffer) -> mesh.render(pose, buffer, here, lit, null, 0, 0));
    }

    /** Part of the ship itself, with pools of light under its lamps. */
    private static void room(Baked mesh, int light, boolean lit, ShipRenderState state, PoseStack stack, SubmitNodeCollector collector, Vec3 eye) {
        float power = state.lamps, beam = state.beam;
        collector.submitCustomGeometry(stack, TYPE, (pose, buffer) -> mesh.render(pose, buffer, light, lit, eye, power, beam, state.haunt.smashed()));
    }

    private static int lamplight(int light, ShipRenderState state, PoseStack stack) {
        if (state.lamps <= 0) return light;
        Vector3f at = state.back.transformPosition(stack.last().pose().getTranslation(new Vector3f()));
        Lamps lamps = ShipShape.get().lamps();
        double level = Math.max(Lamps.isSmashed(state.haunt.smashed(), at.x, at.y + 0.15, at.z) ? 0 : state.lamps * lamps.at(at.x, at.y + 0.15, at.z), state.beam <= 0 ? 0 : state.beam * lamps.beam(at.x, at.y + 0.15, at.z));
        return LightCoordsUtil.smoothPack(Math.max(LightCoordsUtil.smoothBlock(light), (int) (level * 16)), LightCoordsUtil.smoothSky(light));
    }
}
