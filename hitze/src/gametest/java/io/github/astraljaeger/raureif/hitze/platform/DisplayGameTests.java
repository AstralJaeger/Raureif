package io.github.astraljaeger.raureif.hitze.platform;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.github.astraljaeger.raureif.hitze.api.ExposureApi;
import io.github.astraljaeger.raureif.hitze.domain.PlayerExposure;
import io.netty.buffer.Unpooled;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.imageio.ImageIO;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The command, the texts, and everything of the display that works without a client. */
@GameTestHolder(HitzeMod.ID)
@PrefixGameTestTemplate(false)
public final class DisplayGameTests {
    private static final String TEMPLATE = "empty";
    private static final String BATCH = "exposure_display";
    private static final String PREFIX = "commands.raureif_hitze.warmth.";
    private static final List<String> LANGUAGES = List.of("en_us", "de_de");
    private static final BlockState AIR = Blocks.AIR.defaultBlockState();
    private static final BlockState GLASS = Blocks.GLASS.defaultBlockState();
    private static final BlockState CAMPFIRE = Blocks.CAMPFIRE.defaultBlockState();

    /** In a class file, a name ends with something that is not a letter. */
    private static final Pattern CLIENT_CLASS = Pattern.compile("net/minecraft/client/|net/neoforged/neoforge/client/"
            + "|platform/(HitzeClient|ExposureHud|InventoryRange|ScreenEdge)(?![A-Za-z])");

    private DisplayGameTests() {}

    private static Component text(String key, Object... arguments) {
        return Component.translatable(PREFIX + key, arguments);
    }

    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void commandSaysWhatHelpsFirst(GameTestHelper helper) {
        try (PlayerSession session = new PlayerSession(helper)) {
            ServerPlayer player = session.join();
            helper.assertFalse(player.hasPermissions(1), "the test needs a usual player");
            // Outside | open sky: feels like, advice | roof: feels like, advice
            Object[][] places = {
                {15f, 15, "good", 15, "good"},
                {0f, 0, "good", 8, "good"},
                {-0.4f, -1, "roof", 7, "good"},
                {-8f, -8, "roof", 4, "good"},
                {-20f, -20, "heat", -3, "heat"},
                {32f, 32, "good", 24, "good"},
                {32.2f, 33, "shade", 24, "good"},
                {60f, 60, "water", 38, "water"},
            };
            BlockPos roof = session.at(8, 20, 8);
            for (Object[] place : places) {
                float outside = (float) place[0];
                TestClimate.fix(outside);
                for (int i = 0; i < 2; i++) {
                    session.set(roof, i == 0 ? AIR : GLASS);
                    String name = outside + (i == 0 ? " open" : " below a roof");
                    List<Component> answer = session.run(player, "raureif warmth");
                    helper.assertValueEqual(answer.size(), 3, "lines at " + name + ": " + answer);
                    helper.assertValueEqual(
                            answer.get(0), text("here", place[1 + 2 * i], place[1], 0, 32), "first line at " + name);
                    helper.assertValueEqual(
                            answer.get(1),
                            text("options", place[1], place[3], Math.max(15, (int) place[1])),
                            "second line at " + name);
                    helper.assertValueEqual(
                            answer.get(2), text("advice." + place[2 + 2 * i]), "advice at " + name);
                }
            }
            session.set(roof, AIR);
            TestClimate.fix(-20f);
            session.set(session.at(4, 0, 8), CAMPFIRE);
            helper.assertValueEqual(
                    session.run(player, "raureif warmth"),
                    List.of(text("here", 15, -20, 0, 32), text("options", -20, -3, 15), text("advice.heated")),
                    "next to a campfire");
            session.set(session.at(4, 0, 8), AIR);

            session.expose(player, -47);
            helper.assertValueEqual(
                    session.run(player, "raureif warmth").get(2),
                    text("exposure", Component.translatable("exposure.raureif_hitze.cold", 45)),
                    "exposure");
            TestClimate.fix(60f);
            session.expose(player, 0);
            player.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 100));
            helper.assertValueEqual(
                    session.run(player, "raureif warmth").getLast(), text("advice.fire_resistance"), "Fire Resistance");
            player.removeAllEffects();
            session.set(session.at(8, 0, 8), Blocks.WATER.defaultBlockState());
            player.baseTick();
            helper.assertValueEqual(
                    session.run(player, "raureif warmth").getLast(), text("advice.in_water"), "in water");
            player.setData(ExposureData.TYPE, new PlayerExposure(0, 61 * 20));
            helper.assertValueEqual(
                    session.run(player, "raureif warmth").get(2), text("protected"), "in the first minutes");

            player.setGameMode(GameType.CREATIVE);
            helper.assertValueEqual(session.run(player, "raureif warmth"), List.of(text("game_mode")), "in Creative");
            session.override(HitzeConfig.MODE, HitzeConfig.Mode.OFF);
            helper.assertValueEqual(session.run(player, "raureif warmth"), List.of(text("switched_off")), "when off");
            helper.assertValueEqual(session.run(null, "raureif warmth").size(), 1, "an error without a player");
        }
        helper.succeed();
    }

    /** Every text that the code can ask for, with the same arguments in both languages. */
    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void textsAreComplete(GameTestHelper helper) throws IOException {
        Set<String> needed = new TreeSet<>();
        for (String direction : List.of("", ".rising", ".falling")) {
            needed.add("exposure.raureif_hitze.heat" + direction);
            needed.add("exposure.raureif_hitze.cold" + direction);
        }
        for (String type : List.of("heat", "cold")) {
            needed.add("death.attack.raureif_hitze." + type);
            needed.add("death.attack.raureif_hitze." + type + ".player");
            helper.assertValueEqual(
                    json("/data/raureif_hitze/damage_type/" + type + ".json").get("message_id").getAsString(),
                    "raureif_hitze." + type,
                    "message of the damage type");
        }
        for (String key : List.of(
                "here", "options", "no_energy", "exposure", "protected", "game_mode", "switched_off", "other_mods", "advice.good", "advice.heated", "advice.cooled",
                "advice.roof", "advice.heat", "advice.shade", "advice.water", "advice.drink", "advice.in_water",
                "advice.fire_resistance")) {
            needed.add(PREFIX + key);
        }
        for (AnimalPlace place : AnimalPlace.values()) {
            needed.add(PREFIX + "animals." + place.key());
        }
        for (String setting : List.of("exposure", "display", "animals", "linings", "linings.enabled", "mode", "rate", "damage", "ignoredMods", "hud", "screenEdge", "protectionTooltip",
                "inventoryRange", "animals.enabled", "speed")) {
            needed.add("raureif_hitze.configuration." + setting);
            if (!Set.of("exposure", "display", "animals", "linings").contains(setting)) {
                needed.add("raureif_hitze.configuration." + setting + ".tooltip");
            }
        }
        for (String advancement : List.of("animals", "linings", "campfire")) {
            needed.add("advancements.raureif_hitze." + advancement + ".title");
            needed.add("advancements.raureif_hitze." + advancement + ".description");
        }
        for (HitzeConfig.Mode mode : HitzeConfig.Mode.values()) {
            needed.add(((TranslatableContents) mode.getTranslatedName().getContents()).getKey());
        }
        needed.addAll(Set.of(
                "item.raureif_hitze.warm_lining",
                "item.raureif_hitze.cool_lining",
                "item.raureif_hitze.lining.hint",
                "item.raureif_hitze.lining.no_effect",
                "item.raureif_hitze.lining.switched_off",
                "commands.raureif.help.warmth",
                "fml.menu.mods.info.description.raureif_hitze",
                "protection.raureif_hitze.cold",
                "protection.raureif_hitze.heat",
                "protection.raureif_hitze.needs_energy",
                "protection.raureif_hitze.no_energy",
                "comfort.raureif_hitze.coldest",
                "comfort.raureif_hitze.hottest",
                "comfort.raureif_hitze.range"));
        JsonObject english = json("/assets/raureif_hitze/lang/en_us.json");
        Pattern argument = Pattern.compile("%\\d\\$s|%s|%%|%");
        for (String language : LANGUAGES) {
            JsonObject texts = json("/assets/raureif_hitze/lang/" + language + ".json");
            helper.assertValueEqual(new TreeSet<>(texts.keySet()), needed, "texts in " + language);
            for (Map.Entry<String, JsonElement> text : texts.entrySet()) {
                Set<String> arguments = arguments(argument, text.getValue().getAsString());
                helper.assertValueEqual(
                        arguments,
                        arguments(argument, english.get(text.getKey()).getAsString()),
                        "arguments of " + text.getKey() + " in " + language);
                // The game does not fill in tooltips of settings, and would fail at a single percent sign elsewhere.
                helper.assertTrue(
                        text.getKey().contains(".configuration.") || !arguments.contains("%"),
                        "single percent sign in " + text.getKey());
                // Kern draws these lines without wrapping, and a small window has 320 pixels.
                helper.assertTrue(
                        !text.getKey().startsWith("exposure.") || text.getValue().getAsString().length() <= 30,
                        "too long for the HUD: " + text.getKey());
            }
        }
        helper.succeed();
    }

    private static Set<String> arguments(Pattern pattern, String text) {
        Set<String> found = new HashSet<>();
        Matcher matcher = pattern.matcher(text);
        while (matcher.find()) {
            found.add(matcher.group());
        }
        return found;
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void iconsExist(GameTestHelper helper) throws IOException {
        List<String> paths = new ArrayList<>();
        for (int value : new int[] {-50, 50}) {
            paths.add("/assets/raureif_hitze/textures/gui/sprites/exposure/" + WarmthTexts.name(value) + ".png");
        }
        for (var lining : List.of(Linings.WARM, Linings.COOL)) {
            ResourceLocation id = BuiltInRegistries.ITEM.getKey(lining.get());
            String texture = json("/assets/raureif_hitze/models/item/" + id.getPath() + ".json")
                    .getAsJsonObject("textures")
                    .get("layer0")
                    .getAsString();
            helper.assertValueEqual(texture, "raureif_hitze:item/" + id.getPath(), "texture of " + id);
            paths.add("/assets/raureif_hitze/textures/item/" + id.getPath() + ".png");
        }
        for (String path : paths) {
            try (InputStream file = HitzeMod.class.getResourceAsStream(path)) {
                BufferedImage icon = ImageIO.read(file);
                helper.assertValueEqual(icon.getWidth() + " x " + icon.getHeight(), "16 x 16", "size of " + path);
            }
        }
        helper.succeed();
    }

    /** The part of the client that does not need one. */
    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void clientFollowsTheServer(GameTestHelper helper) {
        for (int value = -100; value <= 100; value += 5) {
            for (int trend = -1; trend <= 1; trend++) {
                ExposurePayload payload = new ExposurePayload((byte) value, (byte) trend);
                FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
                ExposurePayload.STREAM_CODEC.encode(buffer, payload);
                helper.assertValueEqual(buffer.readableBytes(), 2, "bytes");
                helper.assertValueEqual(ExposurePayload.STREAM_CODEC.decode(buffer), payload, "decoded");
            }
        }
        try {
            helper.assertValueEqual(ExposureApi.get().clientExposure(), 0, "before anything has arrived");
            ClientExposure.accept(new ExposurePayload((byte) -50, (byte) 1));
            helper.assertValueEqual(ExposureApi.get().clientExposure(), -50, "after the first message");
            float last = 0;
            for (int tick = 0; tick < 50; tick++) {
                ClientExposure.tick();
                helper.assertValueEqual(ClientExposure.eased(), last - 1, "eased without a jump");
                last = ClientExposure.eased();
            }
            ClientExposure.tick();
            helper.assertValueEqual(ClientExposure.eased(), -50f, "arrived");
            ClientExposure.clear();
            helper.assertValueEqual(ExposureApi.get().clientExposure(), 0, "after leaving");
            helper.assertValueEqual(ClientExposure.eased(), 0f, "nothing old is drawn in the next world");
        } finally {
            ClientExposure.clear();
        }
        helper.succeed();
    }

    /** A dedicated server crashes as soon as it loads a client class. */
    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void onlyTheClientPartUsesClientClasses(GameTestHelper helper) throws IOException {
        Set<String> found = new TreeSet<>();
        for (var data : ModList.get().getModFileById(HitzeMod.ID).getFile().getScanResult().getClasses()) {
            String name = data.clazz().getInternalName();
            if (name.contains("GameTest")) {
                continue;
            }
            try (InputStream file = HitzeMod.class.getResourceAsStream("/" + name + ".class")) {
                if (CLIENT_CLASS.matcher(new String(file.readAllBytes(), StandardCharsets.ISO_8859_1)).find()) {
                    found.add(name.substring(name.lastIndexOf('/') + 1));
                }
            }
        }
        helper.assertValueEqual(found, Set.of("ExposureHud", "HitzeClient", "InventoryRange", "ScreenEdge"), "classes that use the client");
        helper.succeed();
    }

    private static JsonObject json(String path) throws IOException {
        try (InputStreamReader reader =
                new InputStreamReader(HitzeMod.class.getResourceAsStream(path), StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(reader).getAsJsonObject();
        }
    }
}
