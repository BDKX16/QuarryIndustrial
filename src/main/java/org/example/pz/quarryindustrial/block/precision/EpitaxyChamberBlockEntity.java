package org.example.pz.quarryindustrial.block.precision;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.example.pz.quarryindustrial.config.QuarryConfig;
import org.example.pz.quarryindustrial.registry.ModBlockEntities;
import org.example.pz.quarryindustrial.registry.ModItems;
import org.example.pz.quarryindustrial.registry.ModTags;

/**
 * Cámara de epitaxia: un lingote de cristal entra, un aro de corte lo rebana en obleas (fase de corte) y después
 * a cada oblea le crece una capa tras otra de semiconductor (tres capas, una por material: la celda de triple
 * unión). Sale el lote de celdas solares.
 *
 * <p>El lingote y los tres materiales se gastan al arrancar; el progreso es lo que se anima en el modelo.
 */
public class EpitaxyChamberBlockEntity extends PrecisionMachineBlockEntity {
    public static final int BOULE = 0;
    public static final int BASE = 1;
    public static final int MIDDLE = 2;
    public static final int TOP = 3;
    public static final int OUTPUT = 4;
    public static final int LAYERS = 3;

    public EpitaxyChamberBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.EPITAXY_CHAMBER, pos, state, 5, OUTPUT,
                QuarryConfig.get().precision.epitaxyCapacity, QuarryConfig.get().precision.epitaxyEuPerTick * 4);
    }

    @Override
    protected boolean canInsert(int slot, ItemStack stack) {
        return switch (slot) {
            case BOULE -> stack.is(ModItems.CRYSTAL_BOULE);
            case BASE -> stack.is(ModTags.EPITAXY_BASE);
            case MIDDLE -> stack.is(ModTags.EPITAXY_MIDDLE);
            case TOP -> stack.is(ModTags.EPITAXY_TOP);
            default -> false;
        };
    }

    private ItemStack batch() {
        return new ItemStack(ModItems.SOLAR_CELL, QuarryConfig.get().precision.epitaxyCellsPerBoule);
    }

    @Override
    protected boolean canStart() {
        return !container.getItem(BOULE).isEmpty() && !container.getItem(BASE).isEmpty()
                && !container.getItem(MIDDLE).isEmpty() && !container.getItem(TOP).isEmpty()
                && outputHasRoom(batch());
    }

    @Override
    protected void start() {
        for (int slot = BOULE; slot <= TOP; slot++) {
            container.getItem(slot).shrink(1);
        }
        container.setChanged();
    }

    @Override
    protected boolean finish() {
        ItemStack cells = batch();
        if (!outputHasRoom(cells)) {
            return false;
        }
        produce(cells);
        return true;
    }

    public static int cutTicks() {
        return QuarryConfig.get().precision.epitaxyCutTicks;
    }

    public static int layerTicks() {
        return QuarryConfig.get().precision.epitaxyLayerTicks;
    }

    @Override
    public int totalTicks() {
        return cutTicks() + LAYERS * layerTicks();
    }

    @Override
    protected long euPerTick() {
        return QuarryConfig.get().precision.epitaxyEuPerTick;
    }

    /** Avance del corte: 0 antes de empezar, 1 cuando el aro terminó (y durante todo el crecimiento). */
    public float cutFraction(float partial) {
        if (!running) {
            return 0;
        }
        return Math.min(1f, (progress + (stalled ? 0 : partial)) / Math.max(1, cutTicks()));
    }

    /** Capas ya crecidas, con la parte de la que está creciendo: 0 a {@value LAYERS}. */
    public float growth(float partial) {
        if (!running) {
            return 0;
        }
        float ticks = progress + (stalled ? 0 : partial) - cutTicks();
        return Math.max(0, Math.min(LAYERS, ticks / Math.max(1, layerTicks())));
    }

    public boolean cutting() {
        return running && progress < cutTicks();
    }

    @Override
    public Component statusMessage() {
        String key;
        if (running) {
            key = stalled ? "no_power" : (cutting() ? "cutting" : "growing");
        } else if (container.getItem(BOULE).isEmpty()) {
            key = "no_boule";
        } else if (container.getItem(BASE).isEmpty() || container.getItem(MIDDLE).isEmpty()
                || container.getItem(TOP).isEmpty()) {
            key = "no_material";
        } else {
            key = "output_full";
        }
        int percent = running ? progress * 100 / Math.max(1, totalTicks()) : 0;
        return Component.translatable("message.quarryindustrial.epitaxy_chamber." + key, percent, energy.amount,
                energy.getCapacity());
    }

    /** Chispas en el aro mientras corta: el aro está donde dice el avance del corte, en el marco local del bloque. */
    @Override
    public void animateParticles(Level level, BlockPos pos, BlockState state, RandomSource random) {
        if (!cutting() || random.nextInt(2) != 0) {
            return;
        }
        float localX = (float) (BLADE_START + (BLADE_END - BLADE_START) * cutFraction(0)) / 16f;
        float localZ = (random.nextFloat() - 0.5f) * 0.3f;
        // Del marco local (frente hacia -Z) al del mundo, según hacia dónde mira
        Direction facing = state.getValue(PrecisionBlock.FACING);
        double x;
        double z;
        switch (facing) {
            case SOUTH -> {
                x = -localX;
                z = -localZ;
            }
            case EAST -> {
                x = -localZ;
                z = localX;
            }
            case WEST -> {
                x = localZ;
                z = -localX;
            }
            default -> {
                x = localX;
                z = localZ;
            }
        }
        level.addParticle(net.minecraft.core.particles.ParticleTypes.ELECTRIC_SPARK, pos.getX() + 0.5 + x,
                pos.getY() + 0.47 + (random.nextDouble() - 0.5) * 0.3, pos.getZ() + 0.5 + z,
                (random.nextDouble() - 0.5) * 0.1, random.nextDouble() * 0.08, (random.nextDouble() - 0.5) * 0.1);
    }

    /** Recorrido del aro de corte en el eje del lingote, en píxeles desde el centro (lo comparte el render). */
    public static final float BLADE_START = -7f;
    public static final float BLADE_END = 7f;
}
