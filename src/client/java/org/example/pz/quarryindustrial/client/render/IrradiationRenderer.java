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
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.phys.Vec3;
import org.example.pz.quarryindustrial.block.precision.IrradiationChamberBlockEntity;
import org.example.pz.quarryindustrial.block.precision.PrecisionBlock;
import org.jetbrains.annotations.Nullable;

/**
 * La cámara de irradiación por dentro: un carrusel con las celdas gira alrededor de una fuente que late. Mientras
 * dura la tanda las celdas pasan de azules a doradas (endurecidas) y el vidrio se llena de un resplandor.
 */
public class IrradiationRenderer implements BlockEntityRenderer<IrradiationChamberBlockEntity, IrradiationRenderer.State> {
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

    private final ModelPart pedestal = PrecisionModels.pedestal();
    private final ModelPart carousel = PrecisionModels.carousel();
    private final ModelPart cell = PrecisionModels.cellPlate();
    private final ModelPart core = PrecisionModels.glowCube(3.2f, 3.2f, 3.2f);
    private final ModelPart halo = PrecisionModels.glowCube(9, 6, 9);
    private final ModelPart glass = PrecisionModels.glassPane(15.6f, 8);

    public static class State extends BlockEntityRenderState {
        public Direction facing = Direction.NORTH;
        public boolean running;
        public boolean stalled;
        public int cells;
        /** 0 a 1: avance de la tanda. */
        public float progress;
        public float age;
        public float spin;
    }

    public IrradiationRenderer(BlockEntityRendererProvider.Context context) {
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(IrradiationChamberBlockEntity chamber, State state, float partialTick,
                                   Vec3 cameraPos, @Nullable ModelFeatureRenderer.CrumblingOverlay crumbling) {
        BlockEntityRenderer.super.extractRenderState(chamber, state, partialTick, cameraPos, crumbling);
        state.facing = chamber.getBlockState().getValue(PrecisionBlock.FACING);
        state.running = chamber.running();
        state.stalled = chamber.stalled();
        int shown = state.running ? chamber.batch() : chamber.slot(IrradiationChamberBlockEntity.CELLS).getCount();
        state.cells = Math.min(4, shown);
        state.progress = state.running
                ? Math.min(1f, (chamber.progress() + (state.stalled ? 0 : partialTick)) / Math.max(1, chamber.totalTicks()))
                : 0;
        state.age = chamber.getLevel() != null ? chamber.getLevel().getGameTime() + partialTick : 0;
        // El carrusel gira más rápido a mitad de la tanda
        state.spin = state.running ? state.age * 0.06f : 0;
    }

    @Override
    public void submit(State state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
        RenderType solid = RenderTypes.entityCutout(EpitaxyRenderer.TEXTURE);
        RenderType translucent = RenderTypes.entityTranslucent(EpitaxyRenderer.TEXTURE);
        RenderType glow = RenderTypes.entityTranslucentEmissive(EpitaxyRenderer.TEXTURE);
        int light = state.lightCoords;

        poseStack.pushPose();
        poseStack.translate(0.5f, 0, 0.5f);
        poseStack.rotate(Axis.YP, (float) Math.toRadians(180 - state.facing.toYRot()));

        part(collector, pedestal, poseStack, solid, light, 0, 0, 0, 0xFFFFFFFF);

        // Carrusel con sus celdas
        poseStack.pushPose();
        poseStack.translate(0, 8.5f * PX, 0);
        poseStack.rotate(Axis.YP, state.spin);
        collector.submitModelPart(carousel, poseStack, solid, light, OverlayTexture.NO_OVERLAY, DIRECT_UV);
        // De azul a dorado a medida que se endurecen
        int blend = (int) (255 * Math.min(1f, state.progress * 1.2f));
        int tint = 0xFF000000 | 0xFF << 16 | (255 - (int) (blend * 0.25f)) << 8 | (255 - (int) (blend * 0.65f));
        for (int i = 0; i < state.cells; i++) {
            poseStack.pushPose();
            poseStack.rotate(Axis.YP, (float) (i * Math.PI / 2));
            poseStack.translate(0, 0, 4.4f * PX);
            collector.submitModelPart(cell, poseStack, solid, light, OverlayTexture.NO_OVERLAY, DIRECT_UV, tint);
            poseStack.popPose();
        }
        poseStack.popPose();

        // La fuente: late más fuerte mientras irradia
        float pulse = 0.5f + 0.5f * (float) Math.sin(state.age * (state.running ? 0.5f : 0.1f));
        if (state.running && !state.stalled) {
            part(collector, core, poseStack, glow, LightCoordsUtil.FULL_BRIGHT, 0, 8.5f, 0,
                    0xFF66FF99);
            part(collector, halo, poseStack, glow, LightCoordsUtil.FULL_BRIGHT, 0, 8.5f, 0,
                    (int) (40 + 50 * pulse) << 24 | 0x44FF88);
        } else {
            part(collector, core, poseStack, glow, LightCoordsUtil.FULL_BRIGHT, 0, 8.5f, 0,
                    (int) (60 + 40 * pulse) << 24 | 0x338855);
        }

        // Vidrio
        part(collector, glass, poseStack, translucent, light, 0, 4, -7.6f, 0xFFFFFFFF);
        part(collector, glass, poseStack, translucent, light, 0, 4, 7.6f, 0xFFFFFFFF);
        poseStack.pushPose();
        poseStack.rotate(Axis.YP, (float) (Math.PI / 2));
        part(collector, glass, poseStack, translucent, light, 0, 4, -7.6f, 0xFFFFFFFF);
        part(collector, glass, poseStack, translucent, light, 0, 4, 7.6f, 0xFFFFFFFF);
        poseStack.popPose();

        poseStack.popPose();
    }

    private static void part(SubmitNodeCollector collector, ModelPart part, PoseStack poseStack, RenderType type,
                             int light, float x, float y, float z, int tint) {
        poseStack.pushPose();
        poseStack.translate(x * PX, y * PX, z * PX);
        collector.submitModelPart(part, poseStack, type, light, OverlayTexture.NO_OVERLAY, DIRECT_UV, tint);
        poseStack.popPose();
    }
}
