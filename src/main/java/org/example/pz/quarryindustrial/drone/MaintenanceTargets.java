package org.example.pz.quarryindustrial.drone;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerBlockEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.example.pz.quarryindustrial.block.offshore.OffshoreRigBlockEntity;
import org.example.pz.quarryindustrial.block.quarry.QuarryBlockEntity;
import org.example.pz.quarryindustrial.compat.AlaDistillery;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Las máquinas que un dron de mantenimiento puede atender (quarrys, plataformas y columnas de destilación) que están
 * cargadas ahora mismo, por dimensión. Se llena y se vacía con la carga y descarga de block entities, así que el pad
 * no tiene que recorrer los block entities de cada chunk cada vez que busca.
 */
public final class MaintenanceTargets {
    private static final Map<ResourceKey<Level>, Set<BlockPos>> LOADED = new ConcurrentHashMap<>();

    private MaintenanceTargets() {
    }

    public static void init() {
        ServerBlockEntityEvents.BLOCK_ENTITY_LOAD.register((be, level) -> {
            if (isTarget(be)) {
                LOADED.computeIfAbsent(level.dimension(), k -> ConcurrentHashMap.newKeySet()).add(be.getBlockPos().immutable());
            }
        });
        ServerBlockEntityEvents.BLOCK_ENTITY_UNLOAD.register((be, level) -> {
            Set<BlockPos> set = LOADED.get(level.dimension());
            if (set != null) {
                set.remove(be.getBlockPos());
            }
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> LOADED.clear());
    }

    private static boolean isTarget(BlockEntity be) {
        return be instanceof QuarryBlockEntity || be instanceof OffshoreRigBlockEntity || AlaDistillery.isColumn(be);
    }

    /** Posiciones de las máquinas cargadas de la dimensión (una vista viva: se copia si se va a modificar). */
    public static Collection<BlockPos> loaded(ServerLevel level) {
        Set<BlockPos> set = LOADED.get(level.dimension());
        return set == null ? List.of() : set;
    }
}
