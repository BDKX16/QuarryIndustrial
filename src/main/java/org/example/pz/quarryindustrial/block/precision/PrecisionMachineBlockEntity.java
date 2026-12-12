package org.example.pz.quarryindustrial.block.precision;

import net.fabricmc.fabric.api.transfer.v1.item.ContainerStorage;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.Storage;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.ProblemReporter;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jetbrains.annotations.Nullable;
import team.reborn.energy.api.base.SimpleEnergyStorage;

import java.util.List;

/**
 * Base de las máquinas de precisión: un buffer de energía que solo recibe, unos slots (entradas y una salida) y un
 * ciclo que avanza {@link #progress} un tick por vez mientras haya energía. El servidor manda a los clientes el
 * estado del ciclo cada tanto y entre medio el cliente avanza solo, así el modelo 3D se anima fluido.
 */
public abstract class PrecisionMachineBlockEntity extends BlockEntity {
    /** Cada cuántos ticks el servidor vuelve a mandar el avance del ciclo al cliente. */
    private static final int SYNC_INTERVAL = 10;

    public final SimpleEnergyStorage energy;
    protected final Inventory container;
    private final Storage<ItemVariant> itemStorage;
    private final int outputSlot;

    protected int progress;
    protected boolean running;
    /** El ciclo está frenado porque falta energía. */
    protected boolean stalled;

    protected PrecisionMachineBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state, int slots,
                                          int outputSlot, long capacity, long maxInsert) {
        super(type, pos, state);
        this.outputSlot = outputSlot;
        this.container = new Inventory(slots);
        this.energy = new SimpleEnergyStorage(capacity, maxInsert, 0) {
            @Override
            protected void onFinalCommit() {
                setChanged();
            }
        };
        this.itemStorage = ContainerStorage.of(container, Direction.UP);
    }

    // ── Lo que define cada máquina ──

    /** ¿Entra este ítem en este slot de entrada? */
    protected abstract boolean canInsert(int slot, ItemStack stack);

    /** ¿Hay todo lo necesario (y lugar en la salida) para arrancar un ciclo? */
    protected abstract boolean canStart();

    /** Arranca el ciclo: gasta las entradas. */
    protected abstract void start();

    /** Termina el ciclo: pone lo producido en la salida. Devuelve false si todavía no hay lugar. */
    protected abstract boolean finish();

    /** Duración total del ciclo, en ticks. */
    public abstract int totalTicks();

    protected abstract long euPerTick();

    public abstract Component statusMessage();

    /** Partículas del ciclo, solo en el cliente. */
    public void animateParticles(Level level, BlockPos pos, BlockState state, RandomSource random) {
    }

    // ── Ciclo ──

    protected void serverTick(Level level, BlockPos pos, BlockState state) {
        if (!(level instanceof ServerLevel serverLevel)) {
            return;
        }
        boolean wasRunning = running;
        boolean wasStalled = stalled;
        if (!running && canStart()) {
            start();
            running = true;
            progress = 0;
            setChanged();
        }
        if (running) {
            long cost = euPerTick();
            if (progress >= totalTicks()) {
                // Listo: espera acá si la salida está llena
                if (finish()) {
                    running = false;
                    progress = 0;
                    setChanged();
                }
            } else if (energy.amount >= cost) {
                energy.amount -= cost;
                progress++;
                stalled = false;
                setChanged();
            } else {
                stalled = true;
            }
        } else {
            stalled = false;
        }
        if (running != wasRunning || stalled != wasStalled || (running && progress % SYNC_INTERVAL == 0)) {
            if (running != wasRunning) {
                level.setBlock(pos, state.setValue(PrecisionBlock.LIT, running), Block.UPDATE_ALL);
            }
            serverLevel.sendBlockUpdated(pos, state, state, Block.UPDATE_CLIENTS);
        }
    }

    /** Avance propio del cliente entre mensajes del servidor. */
    protected void clientTick() {
        if (running && !stalled && progress < totalTicks()) {
            progress++;
        }
    }

    // ── Interacción ──

    public boolean accepts(ItemStack stack) {
        for (int slot = 0; slot < outputSlot; slot++) {
            if (canInsert(slot, stack)) {
                return true;
            }
        }
        return false;
    }

    /** Mete el ítem de la mano en el slot de entrada que le toca. */
    public boolean insert(Player player, InteractionHand hand, ItemStack stack) {
        boolean moved = false;
        for (int slot = 0; slot < outputSlot && !stack.isEmpty(); slot++) {
            if (!canInsert(slot, stack)) {
                continue;
            }
            ItemStack current = container.getItem(slot);
            if (current.isEmpty()) {
                int amount = Math.min(stack.getCount(), stack.getMaxStackSize());
                container.setItem(slot, stack.copyWithCount(amount));
                stack.shrink(amount);
                moved = true;
            } else if (ItemStack.isSameItemSameComponents(current, stack)) {
                int amount = Math.min(stack.getCount(), current.getMaxStackSize() - current.getCount());
                if (amount > 0) {
                    current.grow(amount);
                    stack.shrink(amount);
                    moved = true;
                    container.setChanged();
                }
            }
        }
        if (moved) {
            if (player.hasInfiniteMaterials()) {
                // En creativo la mano no se vacía
                return true;
            }
            if (stack.isEmpty()) {
                player.setItemInHand(hand, ItemStack.EMPTY);
            }
        }
        return moved;
    }

    /** Mano vacía: saca lo producido, y si no hay nada muestra el estado. */
    public void interact(Player player) {
        ItemStack out = container.getItem(outputSlot);
        if (!out.isEmpty()) {
            container.setItem(outputSlot, ItemStack.EMPTY);
            if (!player.getInventory().add(out)) {
                Block.popResource(player.level(), player.blockPosition(), out);
            }
            return;
        }
        player.sendOverlayMessage(statusMessage());
    }

    // ── Acceso para el render y los cables ──

    public boolean running() {
        return running;
    }

    public boolean stalled() {
        return stalled;
    }

    public int progress() {
        return progress;
    }

    public Storage<ItemVariant> itemStorage() {
        return itemStorage;
    }

    public ItemStack slot(int index) {
        return container.getItem(index);
    }

    protected ItemStack outputStack() {
        return container.getItem(outputSlot);
    }

    /** ¿Entran {@code count} unidades de {@code item} en la salida? */
    protected boolean outputHasRoom(ItemStack produced) {
        ItemStack out = container.getItem(outputSlot);
        return out.isEmpty() || (ItemStack.isSameItemSameComponents(out, produced)
                && out.getCount() + produced.getCount() <= out.getMaxStackSize());
    }

    protected void produce(ItemStack produced) {
        ItemStack out = container.getItem(outputSlot);
        if (out.isEmpty()) {
            container.setItem(outputSlot, produced);
        } else {
            out.grow(produced.getCount());
            container.setChanged();
        }
    }

    // ── Persistencia y sincronización ──

    @Override
    public void preRemoveSideEffects(BlockPos pos, BlockState state) {
        if (level != null && !level.isClientSide()) {
            for (ItemStack stack : container.removeAllItems()) {
                Block.popResource(level, pos, stack);
            }
        }
        super.preRemoveSideEffects(pos, state);
    }

    protected void saveExtra(ValueOutput output) {
    }

    protected void loadExtra(ValueInput input) {
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        output.putLong("Energy", energy.amount);
        output.putInt("Progress", progress);
        output.putBoolean("Running", running);
        output.store("Items", ItemStack.OPTIONAL_CODEC.listOf(), container.getItems());
        saveExtra(output);
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        energy.amount = Math.min(input.getLongOr("Energy", 0L), energy.getCapacity());
        progress = input.getIntOr("Progress", 0);
        running = input.getBooleanOr("Running", false);
        stalled = input.getBooleanOr("Stalled", false);
        List<ItemStack> items = input.read("Items", ItemStack.OPTIONAL_CODEC.listOf()).orElse(List.of());
        container.clearContent();
        for (int i = 0; i < Math.min(items.size(), container.getContainerSize()); i++) {
            container.getItems().set(i, items.get(i));
        }
        loadExtra(input);
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        TagValueOutput output = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, registries);
        output.putInt("Progress", progress);
        output.putBoolean("Running", running);
        output.putBoolean("Stalled", stalled);
        output.store("Items", ItemStack.OPTIONAL_CODEC.listOf(), container.getItems());
        saveExtra(output);
        return output.buildResult();
    }

    @Override
    public @Nullable Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    /** El inventario de la máquina: los slots de entrada se llenan, solo la salida se vacía (también por caño). */
    protected final class Inventory extends SimpleContainer implements WorldlyContainer {
        Inventory(int size) {
            super(size);
        }

        @Override
        public void setChanged() {
            super.setChanged();
            PrecisionMachineBlockEntity.this.setChanged();
        }

        @Override
        public int[] getSlotsForFace(Direction side) {
            int[] all = new int[getContainerSize()];
            for (int i = 0; i < all.length; i++) {
                all[i] = i;
            }
            return all;
        }

        @Override
        public boolean canPlaceItemThroughFace(int slot, ItemStack stack, @Nullable Direction side) {
            return slot < outputSlot && canInsert(slot, stack);
        }

        @Override
        public boolean canTakeItemThroughFace(int slot, ItemStack stack, Direction side) {
            return slot == outputSlot;
        }

        @Override
        public boolean canPlaceItem(int slot, ItemStack stack) {
            return slot < outputSlot && canInsert(slot, stack);
        }
    }
}
