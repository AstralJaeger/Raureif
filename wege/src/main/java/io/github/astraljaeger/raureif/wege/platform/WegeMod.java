package io.github.astraljaeger.raureif.wege.platform;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.TagsUpdatedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Entry point of Raureif: Wege. It only adds structures made of blocks of the game, so a client does not need it. It needs no other
 * mod of the suite, and like Weite, it does not switch itself off next to another season mod, because it has nothing to do with one.
 */
@Mod(WegeMod.ID)
public final class WegeMod {
    public static final String ID = "raureif_wege";

    public WegeMod(IEventBus modBus, ModContainer container) {
        container.registerConfig(ModConfig.Type.COMMON, WegeConfig.SPEC);
        DeferredRegister<StructureType<?>> structures = DeferredRegister.create(Registries.STRUCTURE_TYPE, ID);
        structures.register("remain", () -> RemainStructure.TYPE);
        structures.register(modBus);
        DeferredRegister<StructurePieceType> pieces = DeferredRegister.create(Registries.STRUCTURE_PIECE, ID);
        pieces.register("bridge", () -> BridgePiece.TYPE);
        pieces.register("path", () -> PathPiece.TYPE);
        pieces.register(modBus);
        NeoForge.EVENT_BUS.addListener((ServerStoppedEvent event) -> Villages.forget());
        NeoForge.EVENT_BUS.addListener((TagsUpdatedEvent event) -> Villages.forget());
    }
}
