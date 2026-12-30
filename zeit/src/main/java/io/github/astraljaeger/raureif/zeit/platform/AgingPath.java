package io.github.astraljaeger.raureif.zeit.platform;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.registries.datamaps.DataMapType;

/**
 * What a datapack says about the aging of a block.
 *
 * @param mossy the ID of the block that it turns into where it is damp
 * @param cracked the same for frost and great heat
 */
record AgingPath(Optional<ResourceLocation> mossy, Optional<ResourceLocation> cracked) {
    static final Codec<AgingPath> CODEC = StrictCodec.of(
            RecordCodecBuilder.create(instance -> instance.group(
                            ResourceLocation.CODEC.optionalFieldOf("mossy").forGetter(AgingPath::mossy),
                            ResourceLocation.CODEC.optionalFieldOf("cracked").forGetter(AgingPath::cracked))
                    .apply(instance, AgingPath::new)),
            List.of("mossy", "cracked"));

    /**
     * Clients know it too, so that the hand moves at once when a player uses an axe or honeycomb. It is mandatory, so client and
     * server must both have Zeit, as with the other mods. NeoForge says so when somebody joins.
     */
    static final DataMapType<Block, AgingPath> DATA_MAP = DataMapType.builder(
                    ResourceLocation.fromNamespaceAndPath(ZeitMod.ID, "aging"), Registries.BLOCK, CODEC)
            .synced(CODEC, true)
            .build();
}
