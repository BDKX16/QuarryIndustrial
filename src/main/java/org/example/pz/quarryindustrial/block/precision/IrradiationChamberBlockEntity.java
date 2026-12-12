package org.example.pz.quarryindustrial.block.precision;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.example.pz.quarryindustrial.config.QuarryConfig;
import org.example.pz.quarryindustrial.registry.ModBlockEntities;
import org.example.pz.quarryindustrial.registry.ModItems;
import org.example.pz.quarryindustrial.registry.ModTags;

/**
 * Cámara de irradiación: las celdas solares se exponen a una fuente de radiación (un diamante irradiado) hasta
 * quedar endurecidas. Cada tanda procesa hasta {@code irradiationBatch} celdas y gasta una fuente.
 */
public class IrradiationChamberBlockEntity extends PrecisionMachineBlockEntity {
    public static final int CELLS = 0;
    public static final int SOURCE = 1;
    public static final int OUTPUT = 2;

    /** Celdas de la tanda en curso. */
    private int batch;

    public IrradiationChamberBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.IRRADIATION_CHAMBER, pos, state, 3, OUTPUT,
                QuarryConfig.get().precision.irradiationCapacity, QuarryConfig.get().precision.irradiationEuPerTick * 4);
    }

    @Override
    protected boolean canInsert(int slot, ItemStack stack) {
        return switch (slot) {
            case CELLS -> stack.is(ModItems.SOLAR_CELL);
            case SOURCE -> stack.is(ModTags.RADIATION_SOURCE);
            default -> false;
        };
    }

    private int nextBatch() {
        return Math.min(QuarryConfig.get().precision.irradiationBatch, container.getItem(CELLS).getCount());
    }

    @Override
    protected boolean canStart() {
        int count = nextBatch();
        return count > 0 && !container.getItem(SOURCE).isEmpty()
                && outputHasRoom(new ItemStack(ModItems.HARDENED_SOLAR_CELL, count));
    }

    @Override
    protected void start() {
        batch = nextBatch();
        container.getItem(CELLS).shrink(batch);
        container.getItem(SOURCE).shrink(1);
        container.setChanged();
    }

    @Override
    protected boolean finish() {
        ItemStack cells = new ItemStack(ModItems.HARDENED_SOLAR_CELL, batch);
        if (!outputHasRoom(cells)) {
            return false;
        }
        produce(cells);
        batch = 0;
        return true;
    }

    @Override
    public int totalTicks() {
        return QuarryConfig.get().precision.irradiationTicks;
    }

    @Override
    protected long euPerTick() {
        return QuarryConfig.get().precision.irradiationEuPerTick;
    }

    /** Celdas en la cámara ahora (para el carrusel del modelo). */
    public int batch() {
        return batch;
    }

    @Override
    public Component statusMessage() {
        String key;
        if (running) {
            key = stalled ? "no_power" : "irradiating";
        } else if (container.getItem(CELLS).isEmpty()) {
            key = "no_cells";
        } else if (container.getItem(SOURCE).isEmpty()) {
            key = "no_source";
        } else {
            key = "output_full";
        }
        int percent = running ? progress * 100 / Math.max(1, totalTicks()) : 0;
        return Component.translatable("message.quarryindustrial.irradiation_chamber." + key, percent, energy.amount,
                energy.getCapacity());
    }

    @Override
    public void animateParticles(Level level, BlockPos pos, BlockState state, RandomSource random) {
        if (random.nextInt(4) == 0) {
            level.addParticle(net.minecraft.core.particles.ParticleTypes.END_ROD,
                    pos.getX() + 0.5 + (random.nextDouble() - 0.5) * 0.4, pos.getY() + 0.5 + (random.nextDouble() - 0.5) * 0.3,
                    pos.getZ() + 0.5 + (random.nextDouble() - 0.5) * 0.4, 0, 0.01, 0);
        }
    }

    @Override
    protected void saveExtra(ValueOutput output) {
        output.putInt("Batch", batch);
    }

    @Override
    protected void loadExtra(ValueInput input) {
        batch = input.getIntOr("Batch", 0);
    }
}
