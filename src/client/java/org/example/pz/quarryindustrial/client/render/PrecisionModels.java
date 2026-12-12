package org.example.pz.quarryindustrial.client.render;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;

/**
 * Piezas 3D de las cámaras de precisión (epitaxia e irradiación), en píxeles con Y hacia arriba como las de la
 * cigüeña. Todas usan la misma textura (textures/entity/precision.png, 128×320): ocho franjas de material de 32
 * filas y, abajo, ocho cuadros de espejo de 16×16 (un reflejo del cielo con el destello en otro lugar cada uno).
 */
public final class PrecisionModels {
    public static final int WIDTH = 128;
    public static final int HEIGHT = 320;
    public static final int MIRROR_FRAMES = 8;

    // Franjas de material
    public static final int STEEL = 0;
    public static final int DARK = 32;
    public static final int CRYSTAL = 64;
    public static final int GLASS = 96;
    public static final int GOLD = 128;
    public static final int CELL = 160;
    public static final int TEAL = 192;
    public static final int PLASMA = 224;
    private static final int MIRROR_ROW = 256;

    /** Radio de la oblea, y largo (grosor) de cada una. */
    public static final float RADIUS = 3f;
    public static final float DISC_THICKNESS = 2f;

    private PrecisionModels() {
    }

    private static CubeListBuilder cubes(int v) {
        return CubeListBuilder.create().texOffs(0, v);
    }

    private static ModelPart bake(MeshDefinition mesh) {
        return LayerDefinition.create(mesh, WIDTH, HEIGHT).bakeRoot();
    }

    /** Un octógono (disco) con eje en X: dos cajas cuadradas, una girada 45°. {@code u}/{@code v} es el texOffs. */
    private static void disc(PartDefinition parent, String name, int u, int v, float x, float thickness, float radius) {
        float size = radius * 2;
        parent.addOrReplaceChild(name, CubeListBuilder.create().texOffs(u, v)
                .addBox(x, -radius, -radius, thickness, size, size), PartPose.ZERO);
        parent.addOrReplaceChild(name + "_45", CubeListBuilder.create().texOffs(u, v)
                .addBox(x, -radius, -radius, thickness, size, size), PartPose.rotation((float) (Math.PI / 4), 0, 0));
    }

    /** Un disco de cristal centrado en el origen. */
    public static ModelPart crystalDisc() {
        MeshDefinition mesh = new MeshDefinition();
        disc(mesh.getRoot(), "disc", 0, CRYSTAL, -DISC_THICKNESS / 2, DISC_THICKNESS, RADIUS);
        return bake(mesh);
    }

    /** Placa de espejo (muy fina) del cuadro {@code frame}, centrada en el origen. */
    public static ModelPart mirrorPlate(int frame) {
        MeshDefinition mesh = new MeshDefinition();
        disc(mesh.getRoot(), "plate", frame * 16, MIRROR_ROW, -0.05f, 0.1f, RADIUS - 0.05f);
        return bake(mesh);
    }

    /** Capa depositada sobre la cara de una oblea: se dibuja con su origen pegado a la cara. */
    public static ModelPart layer(int band) {
        MeshDefinition mesh = new MeshDefinition();
        disc(mesh.getRoot(), "layer", 0, band, 0, 0.3f, RADIUS - 0.25f);
        return bake(mesh);
    }

    /** El aro de corte: un marco cuadrado en el plano YZ que rodea al lingote, con el filo luminoso adentro. */
    public static ModelPart ring() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        float o = 4.6f;
        float t = 0.9f;
        root.addOrReplaceChild("top", cubes(STEEL).addBox(-0.5f, o - t, -o, 1, t, o * 2), PartPose.ZERO);
        root.addOrReplaceChild("bottom", cubes(STEEL).addBox(-0.5f, -o, -o, 1, t, o * 2), PartPose.ZERO);
        root.addOrReplaceChild("left", cubes(STEEL).addBox(-0.5f, -o + t, -o, 1, (o - t) * 2, t), PartPose.ZERO);
        root.addOrReplaceChild("right", cubes(STEEL).addBox(-0.5f, -o + t, o - t, 1, (o - t) * 2, t), PartPose.ZERO);
        // Dientes del aro: cuatro bloques oscuros en el medio de cada lado
        for (int i = 0; i < 4; i++) {
            float a = (float) (i * Math.PI / 2);
            root.addOrReplaceChild("tooth" + i, cubes(DARK).addBox(-0.7f, o - t - 1.2f, -1.2f, 1.4f, 1.2f, 2.4f),
                    PartPose.rotation(a, 0, 0));
        }
        return bake(mesh);
    }

    /** El filo del corte: un octógono finísimo y luminoso. */
    public static ModelPart kerf() {
        MeshDefinition mesh = new MeshDefinition();
        disc(mesh.getRoot(), "kerf", 0, PLASMA, -0.1f, 0.2f, RADIUS + 0.6f);
        return bake(mesh);
    }

    /** Un cuadrado vertical de la cámara de vidrio (se dibuja translúcido). Ancho en {@code w}, alto en {@code h}. */
    public static ModelPart glassPane(float w, float h) {
        MeshDefinition mesh = new MeshDefinition();
        mesh.getRoot().addOrReplaceChild("pane", cubes(GLASS).addBox(-w / 2, 0, -0.2f, w, h, 0.4f), PartPose.ZERO);
        return bake(mesh);
    }

    /** Bancada de la cámara: dos rieles y dos soportes donde apoya el lingote, más el cabezal de depósito. */
    public static ModelPart bench() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        root.addOrReplaceChild("rail_a", cubes(STEEL).addBox(-7, 3, -3.2f, 14, 1, 1), PartPose.ZERO);
        root.addOrReplaceChild("rail_b", cubes(STEEL).addBox(-7, 3, 2.2f, 14, 1, 1), PartPose.ZERO);
        root.addOrReplaceChild("cradle_l", cubes(DARK).addBox(-6.5f, 3, -3.2f, 1.2f, 2.4f, 6.4f), PartPose.ZERO);
        root.addOrReplaceChild("cradle_r", cubes(DARK).addBox(5.3f, 3, -3.2f, 1.2f, 2.4f, 6.4f), PartPose.ZERO);
        // Techo con la guía del cabezal
        root.addOrReplaceChild("gantry", cubes(DARK).addBox(-6.5f, 13, -1, 13, 1, 2), PartPose.ZERO);
        return bake(mesh);
    }

    /** Cabezal de depósito: boquilla que cuelga de la guía y emite el haz. */
    public static ModelPart nozzle() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        root.addOrReplaceChild("body", cubes(STEEL).addBox(-1.2f, -1.5f, -1.2f, 2.4f, 1.5f, 2.4f), PartPose.ZERO);
        root.addOrReplaceChild("tip", cubes(DARK).addBox(-0.6f, -2.3f, -0.6f, 1.2f, 0.8f, 1.2f), PartPose.ZERO);
        return bake(mesh);
    }

    /** Un cubo luminoso de {@code size} píxeles centrado en el origen (haz, plasma, núcleo). */
    public static ModelPart glowCube(float sx, float sy, float sz) {
        MeshDefinition mesh = new MeshDefinition();
        mesh.getRoot().addOrReplaceChild("glow", cubes(PLASMA).addBox(-sx / 2, -sy / 2, -sz / 2, sx, sy, sz),
                PartPose.ZERO);
        return bake(mesh);
    }

    /** Una celda solar chica (plano de 4×4) para el carrusel de irradiación. */
    public static ModelPart cellPlate() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        root.addOrReplaceChild("cell", cubes(CELL).addBox(-2, -2, -0.3f, 4, 4, 0.6f), PartPose.ZERO);
        root.addOrReplaceChild("frame", cubes(STEEL).addBox(-2.3f, -2.3f, -0.45f, 4.6f, 4.6f, 0.3f), PartPose.ZERO);
        return bake(mesh);
    }

    /** Carrusel de irradiación: eje central y un marco con cuatro brazos. */
    public static ModelPart carousel() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        root.addOrReplaceChild("axle", cubes(STEEL).addBox(-0.8f, -5, -0.8f, 1.6f, 10, 1.6f), PartPose.ZERO);
        for (int i = 0; i < 4; i++) {
            float a = (float) (i * Math.PI / 2);
            root.addOrReplaceChild("arm" + i, cubes(DARK).addBox(-0.4f, -0.4f, 0.8f, 0.8f, 0.8f, 3.6f),
                    PartPose.rotation(0, a, 0));
        }
        return bake(mesh);
    }

    /** Pedestal de la cámara de irradiación. */
    public static ModelPart pedestal() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        root.addOrReplaceChild("foot", cubes(DARK).addBox(-5, 4, -5, 10, 1.5f, 10), PartPose.ZERO);
        root.addOrReplaceChild("stem", cubes(STEEL).addBox(-1.5f, 5.5f, -1.5f, 3, 2, 3), PartPose.ZERO);
        return bake(mesh);
    }
}
