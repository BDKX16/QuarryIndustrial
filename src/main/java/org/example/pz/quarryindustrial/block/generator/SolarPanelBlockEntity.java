package org.example.pz.quarryindustrial.block.generator;

import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.Storage;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import org.example.pz.quarryindustrial.config.QuarryConfig;
import org.example.pz.quarryindustrial.menu.InfoKind;
import org.example.pz.quarryindustrial.registry.ModBlockEntities;
import org.jetbrains.annotations.Nullable;

/**
 * Panel solar orbital: celdas de grado satelital. Necesita cielo despejado encima. En el End las estrellas no
 * se ponen ni hay clima, así que rinde siempre el máximo; en una dimensión con sol rinde de día (menos con
 * lluvia); en el Nether o bajo techo no produce.
 */
public class SolarPanelBlockEntity extends GeneratorBlockEntity {
    /** Cada cuántos ticks se vuelve a mirar el cielo (el resultado se recuerda entre medio). */
    private static final int CHECK_INTERVAL = 20;

    private long cachedRate;

    public SolarPanelBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.SOLAR_PANEL, pos, state, QuarryConfig.get().generators.solarCapacity,
                QuarryConfig.get().generators.solarMaxOutputPerTick);
    }

    @Override
    protected long generate(ServerLevel level, BlockPos pos) {
        if (level.getGameTime() % CHECK_INTERVAL == 0) {
            cachedRate = rate(level, pos);
        }
        long produced = Math.min(cachedRate, space());
        if (produced <= 0) {
            return 0;
        }
        energy.amount += produced;
        return produced;
    }

    /** EU/t que daría ahora mismo, sin mirar el espacio del buffer. */
    private static long rate(ServerLevel level, BlockPos pos) {
        if (level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, pos).getY() > pos.getY() + 1) {
            return 0;
        }
        QuarryConfig.Generators config = QuarryConfig.get().generators;
        if (level.dimension() == Level.END) {
            return config.solarEndEuPerTick;
        }
        if (!level.dimensionType().hasSkyLight() || !level.isBrightOutside()) {
            return 0;
        }
        double factor = level.isRaining() ? config.solarRainFactor : 1.0;
        return Math.round(config.solarDayEuPerTick * factor);
    }

    @Override
    public @Nullable Storage<FluidVariant> fluidInput() {
        return null;
    }

    @Override
    protected long tankMb() {
        return 0;
    }

    @Override
    protected long tankCapacityMb() {
        return 0;
    }

    @Override
    public void fillInfo(long[] values) {
        values[0] = running() ? 1 : 0;
        values[1] = averageOutput();
        values[2] = energy.amount;
        values[3] = energy.getCapacity();
    }

    @Override
    public InfoKind infoKind() {
        return InfoKind.SOLAR_PANEL;
    }

    @Override
    public Component statusMessage() {
        return Component.translatable("message.quarryindustrial.solar_panel.status",
                Component.translatable(running() ? "status.quarryindustrial.generator.running"
                        : "status.quarryindustrial.generator.idle"),
                averageOutput(), energy.amount, energy.getCapacity());
    }
}
