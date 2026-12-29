package io.github.astraljaeger.raureif.kern.platform;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.commands.CommandSource;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** {@code /raureif water}, to which other mods add their lines. */
@GameTestHolder(KernMod.ID)
@PrefixGameTestTemplate(false)
public final class WaterCommandGameTests {
    private static final String TEMPLATE = "empty";

    private WaterCommandGameTests() {}

    @GameTest(template = TEMPLATE)
    public static void linesOfAllModsInTheirOrder(GameTestHelper helper) throws CommandSyntaxException {
        WaterCommand water = new WaterCommand();
        helper.assertTrue(water.isEmpty(), "without a mod, there is no command");
        BlockPos pos = helper.absolutePos(BlockPos.ZERO);
        List<BlockPos> asked = new ArrayList<>();
        water.register(id("raureif_wetter"), (level, place) -> List.of(Component.literal("ice"), Component.literal("tip")));
        water.register(id("raureif_wasser"), (level, place) -> {
            asked.add(place);
            return List.of(Component.literal("reserve"));
        });
        water.register(id("silent"), (level, place) -> List.of());
        helper.assertFalse(water.isEmpty(), "with mods");
        boolean rejected = false;
        try {
            water.register(id("raureif_wetter"), (level, place) -> List.of());
        } catch (IllegalArgumentException e) {
            rejected = true;
        }
        helper.assertTrue(rejected, "an ID can only be used once");

        CommandDispatcher<CommandSourceStack> commands = new CommandDispatcher<>();
        commands.getRoot().addChild(water.create().build());
        List<String> lines = new ArrayList<>();
        CommandSourceStack player = helper.getLevel()
                .getServer()
                .createCommandSourceStack()
                .withLevel(helper.getLevel())
                .withPermission(0)
                .withPosition(Vec3.atBottomCenterOf(pos))
                .withSource(chat(lines));
        helper.assertValueEqual(commands.execute("water", player), 3, "result");
        helper.assertValueEqual(lines, List.of("reserve", "ice", "tip"), "lines");
        helper.assertValueEqual(asked, List.of(pos), "place");
        helper.succeed();
    }

    private static ResourceLocation id(String mod) {
        return ResourceLocation.fromNamespaceAndPath(mod, "water");
    }

    private static CommandSource chat(List<String> lines) {
        return new CommandSource() {
            @Override
            public void sendSystemMessage(Component message) {
                lines.add(message.getString());
            }

            @Override
            public boolean acceptsSuccess() {
                return true;
            }

            @Override
            public boolean acceptsFailure() {
                return true;
            }

            @Override
            public boolean shouldInformAdmins() {
                return false;
            }
        };
    }
}
