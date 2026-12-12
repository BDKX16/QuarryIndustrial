package org.example.pz.quarryindustrial.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.UvMapping;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.phys.Vec3;
import org.example.pz.quarryindustrial.Quarryindustrial;
import org.example.pz.quarryindustrial.block.precision.EpitaxyChamberBlockEntity;
import org.example.pz.quarryindustrial.block.precision.PrecisionBlock;
import org.jetbrains.annotations.Nullable;

import static org.example.pz.quarryindustrial.client.render.PrecisionModels.DISC_THICKNESS;
import static org.example.pz.quarryindustrial.client.render.PrecisionModels.MIRROR_FRAMES;

/**
 * La cámara de epitaxia por dentro. Un lingote de cristal (cuatro obleas pegadas) descansa en la bancada; un aro de
 * corte lo recorre y, a su paso, cada oblea se despega y se separa de la siguiente. Las caras del corte quedan como
 * espejos: la placa de espejo elige entre ocho reflejos del cielo según desde dónde se mire (el destello se corre
 * al mover la cámara) y se aclara de frente, como un espejo de verdad. Después una boquilla va depositando las tres
 * capas del semiconductor sobre cada oblea dentro de una nube de plasma.
 *
 * <p>El marco local tiene el frente hacia -Z y el eje del lingote en X; está en píxeles con Y hacia arriba.
 */
public class EpitaxyRenderer implements BlockEntityRenderer<EpitaxyChamberBlockEntity, EpitaxyRenderer.State> {
    public static final Identifier TEXTURE = Quarryindustrial.id("textures/entity/precision.png");
    private static final float PX = 1 / 16f;
    private static final UvMapping DIRECT_UV = new UvMapping() {
        @Override
        public float getU(float u) {
            return u;
        }

        @Override
        public float getV(float v) {
            return v;
        }
    };

    private static final int DISCS = 4;
    /** Altura del eje del lingote sobre la base del bloque, en píxeles. */
    private static final float AXIS_Y = 7.5f;
    /** Separación entre obleas una vez cortadas, centro a centro. */
    private static final float SPREAD = 3.4f;
    /** Colores de la nube de plasma de cada capa: paladio, oro y la capa superior azul. */
    private static final int[] LAYER_COLORS = {0x2E8A96, 0xE8BC3E, 0x4A78FF};

    private final ModelPart bench = PrecisionModels.bench();
    private final ModelPart disc = PrecisionModels.crystalDisc();
    private final ModelPart ring = PrecisionModels.ring();
    private final ModelPart kerf = PrecisionModels.kerf();
    private final ModelPart nozzle = PrecisionModels.nozzle();
    private final ModelPart beam = PrecisionModels.glowCube(1.1f, 1.1f, 1.1f);
    private final ModelPart cloud = PrecisionModels.glowCube(14, 8, 8);
    private final ModelPart glass = PrecisionModels.glassPane(15.6f, 11);
    private final ModelPart[] mirrors = new ModelPart[MIRROR_FRAMES];
    private final ModelPart[] layers = {PrecisionModels.layer(PrecisionModels.TEAL),
            PrecisionModels.layer(PrecisionModels.GOLD), PrecisionModels.layer(PrecisionModels.CELL)};

    public static class State extends BlockEntityRenderState {
        public Direction facing = Direction.NORTH;
        public boolean running;
        public boolean stalled;
        public boolean showDiscs;
        /** 0 a 1: el aro ya recorrió esa parte del lingote. */
        public float cut;
        /** 0 a 3: capas depositadas, con la que está en curso. */
        public float growth;
        public float age;
        /** Cámara en el marco local de la máquina, en píxeles. */
        public Vec3 camera = Vec3.ZERO;
    }

    public EpitaxyRenderer(BlockEntityRendererProvider.Context context) {
        for (int i = 0; i < MIRROR_FRAMES; i++) {
            mirrors[i] = PrecisionModels.mirrorPlate(i);
        }
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(EpitaxyChamberBlockEntity chamber, State state, float partialTick, Vec3 cameraPos,
                                   @Nullable ModelFeatureRenderer.CrumblingOverlay crumbling) {
        BlockEntityRenderer.super.extractRenderState(chamber, state, partialTick, cameraPos, crumbling);
        state.facing = chamber.getBlockState().getValue(PrecisionBlock.FACING);
        state.running = chamber.running();
        state.stalled = chamber.stalled();
        state.showDiscs = chamber.running() || !chamber.slot(EpitaxyChamberBlockEntity.BOULE).isEmpty();
        state.cut = chamber.cutFraction(partialTick);
        state.growth = chamber.growth(partialTick);
        state.age = chamber.getLevel() != null ? chamber.getLevel().getGameTime() + partialTick : 0;

        // Cámara respecto del centro de la base, pasada al marco local (se deshace el giro que aplica submit)
        BlockPosHelper pos = new BlockPosHelper(chamber);
        double rx = cameraPos.x - pos.x;
        double ry = cameraPos.y - pos.y;
        double rz = cameraPos.z - pos.z;
        double theta = Math.toRadians(180 - state.facing.toYRot());
        double lx = rx * Math.cos(theta) - rz * Math.sin(theta);
        double lz = rx * Math.sin(theta) + rz * Math.cos(theta);
        state.camera = new Vec3(lx * 16, ry * 16, lz * 16);
    }

    /** Centro de la base del bloque, en el mundo. */
    private record BlockPosHelper(double x, double y, double z) {
        BlockPosHelper(EpitaxyChamberBlockEntity be) {
            this(be.getBlockPos().getX() + 0.5, be.getBlockPos().getY(), be.getBlockPos().getZ() + 0.5);
        }
    }

    @Override
    public void submit(State state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
        RenderType solid = RenderTypes.entityCutout(TEXTURE);
        RenderType translucent = RenderTypes.entityTranslucent(TEXTURE);
        RenderType glow = RenderTypes.entityTranslucentEmissive(TEXTURE);
        int light = state.lightCoords;

        poseStack.pushPose();
        poseStack.translate(0.5f, 0, 0.5f);
        poseStack.rotate(Axis.YP, (float) Math.toRadians(180 - state.facing.toYRot()));

        part(collector, bench, poseStack, solid, light, 0, 0, 0, 0xFFFFFFFF);

        // Posiciones de las obleas
        float bladeX = EpitaxyChamberBlockEntity.BLADE_START
                + (EpitaxyChamberBlockEntity.BLADE_END - EpitaxyChamberBlockEntity.BLADE_START) * state.cut;
        float[] x = new float[DISCS];
        float[] detached = new float[DISCS];
        for (int i = 0; i < DISCS; i++) {
            float home = -3f + i * DISC_THICKNESS;
            float spread = (i - 1.5f) * SPREAD;
            // La oblea se despega cuando el aro pasa su cara derecha
            float boundary = home + DISC_THICKNESS / 2;
            detached[i] = state.running ? smooth((bladeX - boundary) / 2.5f) : 0;
            x[i] = home + (spread - home) * detached[i];
        }

        if (state.showDiscs) {
            for (int i = 0; i < DISCS; i++) {
                part(collector, disc, poseStack, solid, light, x[i], AXIS_Y, 0, 0xFFFFFFFF);
            }
            // Caras de espejo: las del corte (y los extremos pulidos del lingote entero)
            for (int i = 0; i < DISCS; i++) {
                boolean left = detached[i] > 0.02f || i == 0;
                boolean right = detached[i] > 0.02f || i == DISCS - 1;
                if (left) {
                    mirror(collector, poseStack, solid, light, state, i * 2, x[i] - DISC_THICKNESS / 2 - 0.06f, -1);
                }
                if (right) {
                    mirror(collector, poseStack, solid, light, state, i * 2 + 1, x[i] + DISC_THICKNESS / 2 + 0.06f, 1);
                }
            }
        }

        // Aro de corte: recorre el lingote; queda al principio si está parado y al final si ya cortó
        if (state.running || state.showDiscs) {
            float shake = state.running && state.cut < 1 && !state.stalled
                    ? (float) Math.sin(state.age * 2.7f) * 0.12f : 0;
            part(collector, ring, poseStack, solid, light, bladeX, AXIS_Y + shake, shake, 0xFFFFFFFF);
        }
        if (state.running && state.cut > 0 && state.cut < 1 && !state.stalled) {
            float pulse = 0.65f + 0.35f * (float) Math.sin(state.age * 1.3f);
            part(collector, kerf, poseStack, glow, LightCoordsUtil.FULL_BRIGHT, bladeX, AXIS_Y, 0,
                    argb((int) (255 * pulse), 0xFF9040));
        }

        // Crecimiento de capas: placas que van apareciendo sobre la cara derecha de cada oblea
        if (state.running && state.growth > 0) {
            for (int layer = 0; layer < 3; layer++) {
                float alpha = clamp01(state.growth - layer);
                if (alpha <= 0) {
                    continue;
                }
                for (int i = 0; i < DISCS; i++) {
                    part(collector, layers[layer], poseStack, translucent, light,
                            x[i] + DISC_THICKNESS / 2 + 0.1f + layer * 0.32f, AXIS_Y, 0, argb((int) (255 * alpha), 0xFFFFFF));
                }
            }
            int current = Math.min(2, (int) state.growth);
            float pulse = 0.5f + 0.5f * (float) Math.sin(state.age * 0.35f);
            part(collector, cloud, poseStack, glow, LightCoordsUtil.FULL_BRIGHT, 0, AXIS_Y, 0,
                    argb((int) (28 + 40 * pulse), LAYER_COLORS[current]));
            // Boquilla que barre sobre las obleas, con su haz
            float nozzleX = 5.5f * (float) Math.sin(state.age * 0.09f);
            part(collector, nozzle, poseStack, solid, light, nozzleX, 13f, 0, 0xFFFFFFFF);
            part(collector, beam, poseStack, glow, LightCoordsUtil.FULL_BRIGHT, nozzleX, 10.7f, 0,
                    argb(230, LAYER_COLORS[current]));
        }

        // Vidrio de la cámara, al final para que se vea lo de adentro a través
        part(collector, glass, poseStack, translucent, light, 0, 3, -7.8f, 0xFFFFFFFF);
        part(collector, glass, poseStack, translucent, light, 0, 3, 7.8f, 0xFFFFFFFF);
        poseStack.pushPose();
        poseStack.rotate(Axis.YP, (float) (Math.PI / 2));
        part(collector, glass, poseStack, translucent, light, 0, 3, -7.8f, 0xFFFFFFFF);
        part(collector, glass, poseStack, translucent, light, 0, 3, 7.8f, 0xFFFFFFFF);
        poseStack.popPose();

        poseStack.popPose();
    }

    /**
     * Placa de espejo en la cara de una oblea. Se elige el cuadro de reflejo según desde dónde se mira, y se la
     * ilumina más cuanto más de frente se la ve: el efecto espejo, hecho en el cliente sin tocar el pipeline.
     */
    private void mirror(SubmitNodeCollector collector, PoseStack poseStack, RenderType type, int light, State state,
                        int seed, float x, int side) {
        double vx = state.camera.x - x;
        double vy = state.camera.y - AXIS_Y;
        double vz = state.camera.z;
        double length = Math.max(1e-4, Math.sqrt(vx * vx + vy * vy + vz * vz));
        double facing = side * vx / length;
        // Una cara solo se ve desde su lado; del otro lado se oculta detrás de la oblea de todos modos
        double phase = facing * 2.6 + vz / length * 3.4 + vy / length * 1.8 + seed * 0.55;
        int frame = Math.floorMod((int) Math.floor(phase * 3), MIRROR_FRAMES);
        int gray = (int) (150 + 105 * Math.pow(Math.abs(facing), 0.6));
        part(collector, mirrors[frame], poseStack, type, light, x, AXIS_Y, 0, 0xFF000000 | gray << 16 | gray << 8 | gray);
    }

    private static void part(SubmitNodeCollector collector, ModelPart part, PoseStack poseStack, RenderType type,
                             int light, float x, float y, float z, int tint) {
        poseStack.pushPose();
        poseStack.translate(x * PX, y * PX, z * PX);
        collector.submitModelPart(part, poseStack, type, light, OverlayTexture.NO_OVERLAY, DIRECT_UV, tint);
        poseStack.popPose();
    }

    private static float smooth(float t) {
        t = clamp01(t);
        return t * t * (3 - 2 * t);
    }

    private static float clamp01(float v) {
        return Math.max(0, Math.min(1, v));
    }

    private static int argb(int alpha, int rgb) {
        return (Math.max(0, Math.min(255, alpha)) << 24) | (rgb & 0xFFFFFF);
    }
}
