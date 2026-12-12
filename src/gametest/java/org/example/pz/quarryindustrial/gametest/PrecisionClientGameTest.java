package org.example.pz.quarryindustrial.gametest;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;
import org.example.pz.quarryindustrial.Quarryindustrial;
import org.example.pz.quarryindustrial.block.precision.PrecisionBlock;
import org.example.pz.quarryindustrial.block.precision.PrecisionMachineBlockEntity;
import org.example.pz.quarryindustrial.config.QuarryConfig;
import org.example.pz.quarryindustrial.registry.ModBlocks;

import java.lang.reflect.Field;

/**
 * Capturas de la cámara de epitaxia y la de irradiación en pleno ciclo (el corte del lingote con sus espejos, el
 * crecimiento de las capas, el carrusel de irradiación). Solo corre con {@code QUARRY_PRECISION=1}.
 */
public class PrecisionClientGameTest implements FabricClientGameTest {
    private static final BlockPos EPITAXY = new BlockPos(0, 1, 0);
    private static final BlockPos IRRADIATION = new BlockPos(6, 1, 0);

    @Override
    public void runTest(ClientGameTestContext context) {
        if (System.getenv("QUARRY_PRECISION") == null) {
            return;
        }
        // Ciclos larguísimos: el avance que se fija a mano casi no se mueve mientras se saca la captura
        QuarryConfig.get().precision.epitaxyCutTicks = 40_000;
        QuarryConfig.get().precision.epitaxyLayerTicks = 20_000;
        QuarryConfig.get().precision.irradiationTicks = 40_000;
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            world.getServer().runCommand("time set noon");
            world.getServer().runCommand("weather clear");
            world.getServer().runCommand("gamemode spectator @a");
            world.getServer().runOnServer(server -> {
                var level = server.overworld();
                BlockState lit = ModBlocks.EPITAXY_CHAMBER.defaultBlockState().setValue(PrecisionBlock.FACING, Direction.SOUTH)
                        .setValue(PrecisionBlock.LIT, true);
                level.setBlockAndUpdate(EPITAXY, lit);
                level.setBlockAndUpdate(IRRADIATION, ModBlocks.IRRADIATION_CHAMBER.defaultBlockState()
                        .setValue(PrecisionBlock.FACING, Direction.SOUTH).setValue(PrecisionBlock.LIT, true));
            });
            world.getConnection().waitForChunksRender();

            // Corte: el aro a un cuarto, a la mitad y terminando
            for (float cut : new float[]{0.3f, 0.6f, 0.95f}) {
                set(world, EPITAXY, (int) (cut * 40_000));
                look(world, context, 0.5, 1.75, 1.75, 180, 22);
                shot(context, "epitaxy_cut_" + (int) (cut * 100));
            }
            // El mismo instante del corte visto desde otro lado: el reflejo de los espejos cambia
            look(world, context, 1.7, 1.8, 1.5, 140, 24);
            shot(context, "epitaxy_cut_95_angle2");
            look(world, context, -0.9, 1.8, 1.5, 218, 24);
            shot(context, "epitaxy_cut_95_angle3");

            // Crecimiento: primera capa a la mitad, segunda a la mitad, las tres
            for (float layers : new float[]{0.5f, 1.5f, 2.6f}) {
                set(world, EPITAXY, 40_000 + (int) (layers * 20_000));
                look(world, context, 0.5, 1.75, 1.75, 180, 22);
                shot(context, "epitaxy_grow_" + (int) (layers * 10));
            }

            // Irradiación
            set(world, IRRADIATION, 14_000);
            look(world, context, 6.5, 2.3, 1.7, 180, 50);
            shot(context, "irradiation_early");
            set(world, IRRADIATION, 34_000);
            shot(context, "irradiation_late");
        }
    }

    private static void look(TestSingleplayerContext world, ClientGameTestContext context, double x, double y,
                             double z, float yaw, float pitch) {
        world.getServer().runCommand(String.format(java.util.Locale.ROOT, "tp @a %.2f %.2f %.2f %.1f %.1f", x, y - 1.62,
                z, yaw, pitch));
        context.waitTicks(6);
    }

    private static void shot(ClientGameTestContext context, String name) {
        Quarryindustrial.LOGGER.info("Captura: {}", context.takeScreenshot(name));
    }

    /** Pone la máquina en medio de un ciclo (con energía de sobra) y manda el estado a los clientes. */
    private static void set(TestSingleplayerContext world, BlockPos pos, int progress) {
        world.getServer().runOnServer(server -> {
            var level = server.overworld();
            PrecisionMachineBlockEntity be = (PrecisionMachineBlockEntity) level.getBlockEntity(pos);
            try {
                Field p = PrecisionMachineBlockEntity.class.getDeclaredField("progress");
                p.setAccessible(true);
                p.setInt(be, progress);
                Field r = PrecisionMachineBlockEntity.class.getDeclaredField("running");
                r.setAccessible(true);
                r.setBoolean(be, true);
                if (be instanceof org.example.pz.quarryindustrial.block.precision.IrradiationChamberBlockEntity) {
                    Field b = be.getClass().getDeclaredField("batch");
                    b.setAccessible(true);
                    b.setInt(be, 4);
                }
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
            be.energy.amount = be.energy.getCapacity();
            BlockState state = level.getBlockState(pos);
            level.sendBlockUpdated(pos, state, state, 3);
        });
    }
}
