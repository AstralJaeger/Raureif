package io.github.astraljaeger.raureif.kern.platform;

import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The entries for machines, next to the real mods. Dunst checks their heat together with their smoke. */
@GameTestHolder("raureif_packtest_machines")
@PrefixGameTestTemplate(false)
public final class PackGameTests {
    private PackGameTests() {}

    /** Each entry has a block, and all of its states exist. A new version of a mod can change that. */
    @GameTest(template = "empty")
    public static void allHeatSourcesFit(GameTestHelper helper) throws IOException {
        Set<String> written;
        try (InputStreamReader file = new InputStreamReader(
                KernMod.class.getResourceAsStream("/data/raureif_kern/data_maps/block/heat_sources.json"), StandardCharsets.UTF_8)) {
            written = JsonParser.parseReader(file).getAsJsonObject().getAsJsonObject("values").keySet();
        }
        Map<Block, HeatSource> loaded = new LinkedHashMap<>();
        Set<String> names = new TreeSet<>();
        BuiltInRegistries.BLOCK.getDataMap(HeatSource.DATA_MAP).forEach((block, source) -> {
            loaded.put(BuiltInRegistries.BLOCK.getOrThrow(block), source);
            names.add(block.location().toString());
        });
        helper.assertValueEqual(names, new TreeSet<>(written), "entries");
        HeatSources.Entries entries = HeatSources.compile(loaded);
        helper.assertValueEqual(entries.blocks(), loaded.keySet(), "blocks");
        loaded.keySet().forEach(block -> helper.assertTrue(
                block.getStateDefinition().getPossibleStates().stream().anyMatch(entries.hot()::contains),
                block + " is never hot, so a state is wrong"));
        helper.succeed();
    }
}
