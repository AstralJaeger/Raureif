package io.github.astraljaeger.raureif.wetter.platform;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.JsonOps;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.CompletableFuture;
import net.minecraft.advancements.Advancement;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.advancements.AdvancementRequirements;
import net.minecraft.advancements.AdvancementRewards;
import net.minecraft.advancements.AdvancementTree;
import net.minecraft.advancements.Criterion;
import net.minecraft.advancements.CriterionTrigger;
import net.minecraft.advancements.CriterionTriggerInstance;
import net.minecraft.advancements.DisplayInfo;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.ServerAdvancementManager;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.MultiPackResourceManager;
import net.minecraft.util.profiling.InactiveProfiler;
import net.neoforged.neoforge.common.conditions.ICondition;
import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.Logger;
import org.apache.logging.log4j.core.appender.AbstractAppender;
import org.apache.logging.log4j.core.config.Property;

/** Advancements in tests: those of Raureif, and single criteria as a pack could write them. */
final class TestAdvancements {
    /** The folder that the README tells packs to filter. */
    private static final String FOLDER = "raureif/";

    /** The game compares advancements by their ID only. */
    private static int count;

    private TestAdvancements() {}

    /** Those of Raureif that a player has, such as "kern spring". */
    static Set<String> done(ServerPlayer player) {
        Set<String> done = new TreeSet<>();
        for (AdvancementHolder advancement : player.server.getAdvancements().getAllAdvancements()) {
            if (isOurs(advancement.id()) && isDone(player, advancement)) {
                done.add(shortName(advancement.id()));
            }
        }
        return done;
    }

    static boolean isDone(ServerPlayer player, AdvancementHolder advancement) {
        return player.getAdvancements().getOrStartProgress(advancement).isDone();
    }

    private static boolean isOurs(ResourceLocation id) {
        return id.getNamespace().startsWith("raureif_") && id.getPath().startsWith(FOLDER);
    }

    private static String shortName(ResourceLocation id) {
        return id.getNamespace().substring("raureif_".length()) + " " + id.getPath().substring(FOLDER.length());
    }

    static DataResult<Criterion<?>> parse(MinecraftServer server, String trigger, String conditions) {
        return Criterion.CODEC.parse(
                server.registryAccess().createSerializationContext(JsonOps.INSTANCE),
                JsonParser.parseString("{\"trigger\": \"" + trigger + "\", \"conditions\": " + conditions + "}"));
    }

    /** Lets a player earn something that no datapack of this server knows. */
    static AdvancementHolder listen(ServerPlayer player, String trigger, String conditions) {
        Criterion<?> criterion = parse(player.server, trigger, conditions).getOrThrow();
        AdvancementHolder advancement = new AdvancementHolder(
                ResourceLocation.fromNamespaceAndPath("gametest", "unknown_" + count++),
                new Advancement(
                        Optional.empty(),
                        Optional.empty(),
                        AdvancementRewards.EMPTY,
                        Map.of(conditions, criterion),
                        AdvancementRequirements.allOf(Set.of(conditions)),
                        false));
        listen(player, advancement, conditions, criterion);
        return advancement;
    }

    private static <T extends CriterionTriggerInstance> void listen(
            ServerPlayer player, AdvancementHolder advancement, String name, Criterion<T> criterion) {
        criterion.trigger()
                .addPlayerListener(
                        player.getAdvancements(),
                        new CriterionTrigger.Listener<>(criterion.triggerInstance(), advancement, name));
    }

    /** Each entry must be rejected with a message that contains the text. */
    static void assertRejected(GameTestHelper helper, String trigger, Map<String, String> conditions) {
        conditions.forEach((json, message) -> {
            String error = parse(helper.getLevel().getServer(), trigger, json)
                    .error()
                    .map(DataResult.Error::message)
                    .orElse("accepted");
            helper.assertTrue(error.contains(message), json + ": " + error);
        });
    }

    /** What a reload does, with everything that the game says about it. */
    record Loaded(ServerAdvancementManager manager, List<String> problems) {
        Set<String> ours() {
            Set<String> ours = new TreeSet<>();
            for (AdvancementHolder advancement : manager.getAllAdvancements()) {
                if (isOurs(advancement.id())) {
                    ours.add(shortName(advancement.id()));
                }
            }
            return ours;
        }
    }

    /** @param more packs that a player has added */
    static Loaded load(MinecraftServer server, PackResources... more) {
        List<PackResources> packs = new ArrayList<>(server.getPackRepository().openAllSelected());
        packs.addAll(List.of(more));
        ServerAdvancementManager manager = new ServerAdvancementManager(server.registryAccess());
        manager.injectContext(ICondition.IContext.EMPTY, server.registryAccess());
        try (MultiPackResourceManager resources = new MultiPackResourceManager(PackType.SERVER_DATA, packs);
                Log log = new Log()) {
            manager.reload(
                            CompletableFuture::completedFuture,
                            resources,
                            InactiveProfiler.INSTANCE,
                            InactiveProfiler.INSTANCE,
                            Runnable::run,
                            Runnable::run)
                    .join();
            return new Loaded(manager, List.copyOf(log.lines));
        }
    }

    /** All have a place in the tab of Kern, and texts in both languages. None is announced unless it is personal. */
    static void assertShown(GameTestHelper helper, String modId, Set<String> names, Set<String> announced) {
        Loaded loaded = load(helper.getLevel().getServer());
        helper.assertValueEqual(loaded.problems, List.of(), "problems while loading");
        Set<String> found = new TreeSet<>(loaded.ours());
        found.removeIf(name -> !modId.equals("raureif_" + name.substring(0, name.indexOf(' '))));
        helper.assertValueEqual(found, names, "advancements of " + modId);
        for (String name : names) {
            ResourceLocation id = ResourceLocation.fromNamespaceAndPath(
                    modId, FOLDER + name.substring(name.indexOf(' ') + 1));
            helper.assertValueEqual(
                    loaded.manager.tree().get(id).root().holder().id().toString(),
                    "raureif_kern:raureif/root",
                    "root of " + id);
            DisplayInfo display = loaded.manager.get(id).value().display().orElseThrow();
            helper.assertValueEqual(display.shouldAnnounceChat(), announced.contains(name), "chat message of " + id);
            helper.assertValueEqual(display.shouldShowToast(), !name.equals("kern root"), "toast of " + id);
            for (Component text : List.of(display.getTitle(), display.getDescription())) {
                String key = ((TranslatableContents) text.getContents()).getKey();
                for (String language : List.of("en_us", "de_de")) {
                    helper.assertTrue(texts(modId, language).has(key), key + " in " + language);
                }
            }
        }
    }

    private static JsonObject texts(String modId, String language) {
        try (InputStreamReader reader = new InputStreamReader(
                TestAdvancements.class.getResourceAsStream("/assets/" + modId + "/lang/" + language + ".json"),
                StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(reader).getAsJsonObject();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Warnings and errors of the game about advancements. */
    private static final class Log extends AbstractAppender implements AutoCloseable {
        private final List<Logger> loggers = List.of(
                (Logger) LogManager.getLogger(ServerAdvancementManager.class),
                (Logger) LogManager.getLogger(AdvancementTree.class));
        private final List<String> lines = new ArrayList<>();

        private Log() {
            super("raureif-advancements-test", null, null, true, Property.EMPTY_ARRAY);
            start();
            loggers.forEach(logger -> logger.addAppender(this));
        }

        @Override
        public void append(LogEvent event) {
            if (event.getLevel().isMoreSpecificThan(Level.WARN)) {
                lines.add(event.getMessage().getFormattedMessage());
            }
        }

        @Override
        public void close() {
            loggers.forEach(logger -> logger.removeAppender(this));
            stop();
        }
    }
}
