package io.github.astraljaeger.raureif.glut.platform;

import java.util.List;
import net.minecraft.client.renderer.BiomeColors;
import net.minecraft.client.renderer.block.BlockModelShaper;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.registries.DeferredBlock;

/** Entry point on the client. Nothing outside of it may lead to client classes, or a dedicated server crashes. */
@Mod(value = GlutMod.ID, dist = Dist.CLIENT)
public final class GlutClient {
    /** Of water in plains, for a block that is in no world. */
    private static final int USUAL_WATER = 0x3F76E4;

    public GlutClient(IEventBus modBus, ModContainer container) {
        container.registerExtensionPoint(IConfigScreenFactory.class, ConfigurationScreen::new);
        modBus.addListener((RegisterMenuScreensEvent event) -> event.register(GlutMod.MENU.get(), FuelScreen::new));
        modBus.addListener(GlutClient::onColors);
        modBus.addListener(GlutClient::onModels);
    }

    private static void onModels(ModelEvent.ModifyBakingResult event) {
        for (DeferredBlock<?> block : List.of(GlutMod.PIPE_IN_WALL, GlutMod.PIPE_IN_GLASS, GlutMod.PIPE_IN_GREENHOUSE_GLASS)) {
            for (BlockState state : block.get().getStateDefinition().getPossibleStates()) {
                event.getModels()
                        .computeIfPresent(BlockModelShaper.stateToModelLocation(state), (id, model) -> new PipeInWallModel(model));
            }
        }
    }

    /** The water has the colour of its biome. */
    private static void onColors(RegisterColorHandlersEvent.Block event) {
        event.register(
                (state, level, pos, tint) ->
                        level == null || pos == null ? USUAL_WATER : BiomeColors.getAverageWaterColor(level, pos),
                GlutMod.RESERVOIR.get());
        // Such as leaves, which have the colour of their biome too.
        event.register(
                (state, level, pos, tint) -> level == null || pos == null
                        ? -1
                        : event.getBlockColors().getColor(PipeInWallBlock.wall(level, pos), level, pos, tint),
                GlutMod.PIPE_IN_WALL.get(),
                GlutMod.PIPE_IN_GLASS.get(),
                GlutMod.PIPE_IN_GREENHOUSE_GLASS.get());
    }
}
