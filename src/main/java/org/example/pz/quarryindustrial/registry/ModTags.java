package org.example.pz.quarryindustrial.registry;

import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import org.example.pz.quarryindustrial.Quarryindustrial;

public final class ModTags {
    /** Bloques que la quarry nunca rompe (las propias quarries, portales...). Ampliable por datapack. */
    public static final TagKey<Block> QUARRY_BLACKLIST =
            TagKey.create(Registries.BLOCK, Quarryindustrial.id("quarry_blacklist"));
    /** Items que el upgrade de void destruye en vez de guardarlos (piedra, tierra, grava...). */
    public static final TagKey<Item> VOID_FILTER =
            TagKey.create(Registries.ITEM, Quarryindustrial.id("void_filter"));

    /** Materiales de las tres capas de la cámara de epitaxia, y la fuente de radiación de la de irradiación. */
    public static final TagKey<Item> EPITAXY_BASE = TagKey.create(Registries.ITEM, Quarryindustrial.id("epitaxy_base"));
    public static final TagKey<Item> EPITAXY_MIDDLE =
            TagKey.create(Registries.ITEM, Quarryindustrial.id("epitaxy_middle"));
    public static final TagKey<Item> EPITAXY_TOP = TagKey.create(Registries.ITEM, Quarryindustrial.id("epitaxy_top"));
    public static final TagKey<Item> RADIATION_SOURCE =
            TagKey.create(Registries.ITEM, Quarryindustrial.id("radiation_source"));

    private ModTags() {
    }
}
