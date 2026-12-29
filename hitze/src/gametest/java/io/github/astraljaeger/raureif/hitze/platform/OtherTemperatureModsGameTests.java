package io.github.astraljaeger.raureif.hitze.platform;

import io.github.astraljaeger.raureif.hitze.api.ComfortRange;
import io.github.astraljaeger.raureif.hitze.api.ComfortRangeEvent;
import io.github.astraljaeger.raureif.hitze.api.ExposureApi;
import io.github.astraljaeger.raureif.hitze.api.ExposureDamageEvent;
import io.github.astraljaeger.raureif.hitze.api.ExposureStage;
import io.github.astraljaeger.raureif.hitze.api.ExposureStageChangedEvent;
import io.github.astraljaeger.raureif.hitze.domain.PlayerExposure;
import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.SmithingMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.Logger;
import org.apache.logging.log4j.core.appender.AbstractAppender;
import org.apache.logging.log4j.core.config.Property;

/** The other mods are not installed here, so the tests only pretend that they are. */
@GameTestHolder(HitzeMod.ID)
@PrefixGameTestTemplate(false)
public final class OtherTemperatureModsGameTests {
    private static final String TEMPLATE = "empty";
    private static final String BATCH = "other_temperature_mods";
    private static final String PREFIX = "commands.raureif_hitze.warmth.";

    private OtherTemperatureModsGameTests() {}

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void onlyListedModsAreRecognised(GameTestHelper helper) {
        List<String> listed = List.of(
                "cold_sweat", "toughasnails", "homeostatic", "legendarysurvivaloverhaul", "survive", "frostiful",
                "scorchful", "frozify", "tfcambiental", "thermia");
        for (String id : listed) {
            helper.assertValueEqual(OtherTemperatureMods.find(id::equals), List.of(id), "only " + id);
        }
        helper.assertValueEqual(OtherTemperatureMods.find(id -> true), listed, "all of them");
        // Thirst, a library, addons, seasons and weather. None of them has a body temperature of its own.
        List<String> others = List.of(
                "thirst", "thirstwastaken2", "thermoo", "thermoo_patches", "pmtemperature", "homeostaticseasons", "tfc",
                "pmweather", "sereneseasons", "minecraft", "neoforge", "raureif_kern", "raureif_wetter", HitzeMod.ID);
        helper.assertValueEqual(OtherTemperatureMods.find(others::contains), List.of(), "similar mods");
        helper.assertFalse(OtherTemperatureMods.isAnyInstalled(), "none is installed for the tests");
        helper.succeed();
    }

    /** Every mode, with and without such a mod. All or nothing: exposure, effects, damage, protection, events, display. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void modeDecides(GameTestHelper helper) {
        for (HitzeConfig.Mode mode : HitzeConfig.Mode.values()) {
            for (String[] mods : new String[][] {{}, {"toughasnails"}, {"survive", "frostiful"}}) {
                boolean isOn = mode == HitzeConfig.Mode.ON || mode == HitzeConfig.Mode.AUTO && mods.length == 0;
                String name = " with " + mode + " next to " + List.of(mods);
                List<String> events = new ArrayList<>();
                try (PlayerSession session = new PlayerSession(helper)) {
                    session.installOtherMods(mods);
                    session.override(HitzeConfig.MODE, mode);
                    session.listen(ComfortRangeEvent.class, event -> events.add("range"));
                    session.listen(ExposureStageChangedEvent.class, event -> events.add("stage"));
                    session.listen(ExposureDamageEvent.class, event -> events.add("damage"));
                    TestClimate.fix(-40f);
                    session.setDanger(-10);
                    ServerPlayer player = session.join();
                    double speed = player.getAttributeValue(Attributes.MOVEMENT_SPEED);
                    session.wear(player, TestGear.set(TestGear.IRON, "wwww"));
                    session.seconds(player, 100); // long enough for some damage, but not to die
                    ExposureApi api = ExposureApi.get();
                    session.assertExposure(player, isOn ? -100 : 0, name);
                    session.assertStage(player, isOn ? ExposureStage.HARMFUL : ExposureStage.COMFORTABLE, name);
                    helper.assertValueEqual(player.getHealth() < 20, isOn, "loses health" + name);
                    helper.assertValueEqual(
                            player.getAttributeValue(Attributes.MOVEMENT_SPEED) < speed, isOn, "slower" + name);
                    helper.assertValueEqual(
                            api.comfortRange(player),
                            isOn ? new ComfortRange(-12, 28) : new ComfortRange(0, 32),
                            "range" + name);
                    helper.assertValueEqual(events.isEmpty(), !isOn, "no events" + name + ": " + events.size());
                    List<Component> answer = session.run(player, "raureif warmth");
                    if (!isOn) {
                        helper.assertValueEqual(
                                answer,
                                List.of(
                                        mode == HitzeConfig.Mode.OFF
                                                ? Component.translatable(PREFIX + "switched_off")
                                                : Component.translatable(
                                                        PREFIX + "other_mods", String.join(" + ", mods))),
                                "command" + name);
                    } else {
                        helper.assertValueEqual(answer.size(), 4, "command" + name);
                    }
                    helper.assertTrue(ClimateApi.get().isActive(), "Raureif goes on" + name);
                    session.override(HitzeConfig.ANIMALS, true);
                    helper.assertTrue(Animals.INSTANCE.isOn(), "animals go on" + name);
                    helper.assertValueEqual(
                            session.run(player, "raureif warmth").size(), answer.size() + 1, "animals too" + name);
                }
            }
        }
        helper.succeed();
    }

    /** At once, both ways, and nobody pays for it. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void switchingWhilePlaying(GameTestHelper helper) {
        try (PlayerSession session = new PlayerSession(helper)) {
            session.installOtherMods("cold_sweat");
            session.override(HitzeConfig.MODE, HitzeConfig.Mode.ON);
            TestClimate.fix(-40f);
            session.setDanger(-10);
            ServerPlayer player = session.join();
            double speed = player.getAttributeValue(Attributes.MOVEMENT_SPEED);
            session.wear(player, TestGear.set(TestGear.IRON, "wwww"));
            session.expose(player, -100);
            session.seconds(player, 7);
            helper.assertValueEqual(player.getHealth(), 19f, "health before");
            session.sentComfort(player);
            for (int round = 0; round < 3; round++) {
                session.override(HitzeConfig.MODE, HitzeConfig.Mode.AUTO);
                // The API and the damage follow the setting, and the rest follows with the next tick.
                session.assertExposure(player, 0, "before the next tick");
                session.ticks(player, 1);
                helper.assertValueEqual(session.sentComfort(player), List.of("off"), "sent when switched off");
                helper.assertValueEqual(
                        player.getAttributeValue(Attributes.MOVEMENT_SPEED), speed, "speed when switched off");
                helper.assertTrue(player.getData(ExposureData.TYPE).isClear(), "nothing is left in the saved data");
                session.seconds(player, 60);
                session.override(HitzeConfig.MODE, HitzeConfig.Mode.ON);
                session.ticks(player, 1);
                helper.assertValueEqual(session.sentComfort(player), List.of("-12 to 28"), "sent when switched on");
                session.assertExposure(player, 0, "when switched on");
                session.seconds(player, 1);
                session.assertExposure(player, -1.4f, "a second later");
                helper.assertValueEqual(player.getHealth(), 19f, "health after round " + round);
                for (EquipmentSlot slot : List.of(EquipmentSlot.HEAD, EquipmentSlot.FEET)) {
                    helper.assertTrue(player.getItemBySlot(slot).has(Linings.COMPONENT), "lining in " + slot);
                }
            }
        }
        // Somebody with exposure in the saved data comes back after such a mod was installed, and after it is gone again.
        try (PlayerSession session = new PlayerSession(helper)) {
            TestClimate.fix(-40f);
            session.setDanger(-10);
            ServerPlayer player = session.join();
            player.setData(ExposureData.TYPE, new PlayerExposure(-100, 0));
            CompoundTag saved = player.saveWithoutId(new CompoundTag());
            session.installOtherMods("cold_sweat");
            player.load(saved);
            session.assertExposure(player, 0, "after loading");
            session.seconds(player, 60);
            helper.assertValueEqual(player.getHealth(), 20f, "health next to the other mod");
            session.installOtherMods();
            session.assertExposure(player, 0, "when the other mod is gone");
            session.seconds(player, 30);
            helper.assertValueEqual(player.getHealth(), 20f, "health when the other mod is gone");
        }
        helper.succeed();
    }

    /** A table that is open follows, and nothing can be taken in between that would use up a lining for nothing. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void openSmithingTableFollows(GameTestHelper helper) {
        try (PlayerSession session = new PlayerSession(helper)) {
            ServerPlayer player = session.join();
            BlockPos table = session.at(8, 0, 10);
            session.set(table, Blocks.SMITHING_TABLE.defaultBlockState());
            player.openMenu(new SimpleMenuProvider(
                    (id, inventory, who) ->
                            new SmithingMenu(id, inventory, ContainerLevelAccess.create(session.level, table)),
                    Component.empty()));
            SmithingMenu menu = (SmithingMenu) player.containerMenu;
            session.later(() -> {
                player.closeContainer();
                session.removeItems();
            });
            menu.getSlot(SmithingMenu.BASE_SLOT).set(new ItemStack(Items.IRON_BOOTS));
            menu.getSlot(SmithingMenu.ADDITIONAL_SLOT).set(new ItemStack(Linings.WARM.get(), 2));
            ItemStack lined = TestGear.lined(new ItemStack(Items.IRON_BOOTS), Linings.WARM.get());
            session.seconds(player, 1);
            for (int round = 0; round < 3; round++) {
                menu.broadcastChanges();
                session.packets(player);
                assertOffer(helper, menu, lined, "while on");

                session.installOtherMods("cold_sweat");
                menu.clicked(SmithingMenu.RESULT_SLOT, 0, ClickType.PICKUP, player);
                helper.assertTrue(menu.getCarried().isEmpty(), "taken before the next tick");
                helper.assertValueEqual(
                        menu.getSlot(SmithingMenu.ADDITIONAL_SLOT).getItem().getCount(), 2, "linings in the table");
                session.ticks(player, 1);
                assertOffer(helper, menu, ItemStack.EMPTY, "while off");
                helper.assertValueEqual(sentResults(session, player, menu), List.of("nothing"), "sent when off");

                session.installOtherMods();
                session.ticks(player, 1);
                assertOffer(helper, menu, lined, "on again");
                helper.assertValueEqual(sentResults(session, player, menu), List.of("lined"), "sent when on");
            }
            menu.clicked(SmithingMenu.RESULT_SLOT, 0, ClickType.PICKUP, player);
            helper.assertTrue(ItemStack.matches(menu.getCarried(), lined), "taken in the end");
            helper.assertValueEqual(
                    menu.getSlot(SmithingMenu.ADDITIONAL_SLOT).getItem().getCount(), 1, "linings left");
        }
        helper.succeed();
    }

    private static void assertOffer(GameTestHelper helper, SmithingMenu menu, ItemStack expected, String when) {
        ItemStack offer = menu.getSlot(SmithingMenu.RESULT_SLOT).getItem();
        helper.assertTrue(ItemStack.matches(offer, expected), "offer " + when + ": " + offer);
    }

    /** What the game tells the client about the result, as it does in every tick. */
    private static List<String> sentResults(PlayerSession session, ServerPlayer player, SmithingMenu menu) {
        menu.broadcastChanges();
        return session.packets(player).stream()
                .filter(ClientboundContainerSetSlotPacket.class::isInstance)
                .map(ClientboundContainerSetSlotPacket.class::cast)
                .filter(packet -> packet.getSlot() == SmithingMenu.RESULT_SLOT)
                .map(packet -> packet.getItem().isEmpty()
                        ? "nothing"
                        : packet.getItem().has(Linings.COMPONENT) ? "lined" : "something else")
                .toList();
    }

    /** Only the server decides. What the client has installed itself, or has in its settings, makes no difference. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void clientBelievesTheServer(GameTestHelper helper) {
        ComfortPayload before = ClientComfort.current();
        try (PlayerSession session = new PlayerSession(helper)) {
            session.later(() -> ClientComfort.accept(before));
            for (boolean hasClientOtherMod : new boolean[] {false, true}) {
                session.installOtherMods(hasClientOtherMod ? new String[] {"cold_sweat"} : new String[0]);
                helper.assertValueEqual(LiningRecipe.isOn(false), !hasClientOtherMod, "on the server");
                ClientComfort.clear();
                assertHint(helper, true, "before the server has said anything");
                ClientComfort.accept(ComfortPayload.NONE);
                assertHint(helper, true, "in Creative");
                ClientComfort.accept(ComfortPayload.of(new ComfortRange(0, 32)));
                assertHint(helper, true, "in Survival");
                ClientComfort.accept(ComfortPayload.OFF);
                assertHint(helper, false, "when off");
                ClientComfort.clear();
                assertHint(helper, true, "on the next server");
            }
        }
        // With the first tick of a player, so that nothing is wrong for a second after joining.
        for (GameType gameMode : List.of(GameType.SURVIVAL, GameType.CREATIVE)) {
            try (PlayerSession session = new PlayerSession(helper)) {
                session.installOtherMods("cold_sweat");
                ServerPlayer player = session.joinForTheFirstTime(true);
                player.setGameMode(gameMode);
                session.ticks(player, 1);
                helper.assertValueEqual(session.sentComfort(player), List.of("off"), "off in " + gameMode);
                session.seconds(player, 60);
                helper.assertValueEqual(session.sentComfort(player), List.of(), "only once in " + gameMode);
            }
            try (PlayerSession session = new PlayerSession(helper)) {
                ServerPlayer player = session.joinForTheFirstTime(true);
                player.setGameMode(gameMode);
                session.seconds(player, 60);
                List<String> sent = session.sentComfort(player);
                helper.assertFalse(sent.contains("off"), "never off in " + gameMode + ": " + sent);
            }
        }
        helper.succeed();
    }

    /** Machines of other mods act as players without a real connection. Some let them tick like a player. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void machinesAreLeftAlone(GameTestHelper helper) {
        List<Consumer<PlayerSession>> states = List.of(
                session -> {},
                session -> session.override(HitzeConfig.MODE, HitzeConfig.Mode.OFF),
                session -> session.installOtherMods("cold_sweat"),
                PlayerSession::switchRaureifOff);
        for (Consumer<PlayerSession> state : states) {
            try (PlayerSession session = new PlayerSession(helper)) {
                state.accept(session);
                TestClimate.fix(-40f);
                ServerPlayer machine = FakePlayerFactory.getMinecraft(session.level);
                session.seconds(machine, 10); // must not fail
                helper.assertTrue(machine.getExistingDataOrNull(ExposureData.TYPE) == null, "a machine feels nothing");
            }
        }
        helper.succeed();
    }

    private static void assertHint(GameTestHelper helper, boolean isUsual, String when) {
        helper.assertValueEqual(LiningRecipe.isOn(true), isUsual, "result in advance " + when);
        for (Item lining : List.of(Linings.WARM.get(), Linings.COOL.get())) {
            List<Component> lines = new ArrayList<>();
            lining.appendHoverText(new ItemStack(lining), Item.TooltipContext.EMPTY, lines, TooltipFlag.NORMAL);
            helper.assertValueEqual(
                    lines.stream().map(Component::getString).toList(),
                    List.of(Component.translatable("item.raureif_hitze.lining." + (isUsual ? "hint" : "no_effect"))
                            .getString()),
                    "hint " + when);
        }
    }

    /** Once per start, with the names from the list of mods. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void ownersAndPlayersSeeWhy(GameTestHelper helper) {
        // These two are really installed, so they have real names.
        String kern = ModList.get().getModContainerById("raureif_kern").orElseThrow().getModInfo().getDisplayName();
        String names = "Minecraft + " + kern;
        helper.assertFalse(kern.contains("_"), "the test needs a real name");
        try (PlayerSession session = new PlayerSession(helper);
                Log log = new Log()) {
            for (HitzeConfig.Mode mode : HitzeConfig.Mode.values()) {
                session.override(HitzeConfig.MODE, mode);
                OtherTemperatureMods.report();
                helper.assertValueEqual(log.read(), List.of(), "without another mod, with " + mode);
            }
            session.installOtherMods("minecraft", "raureif_kern");
            session.override(HitzeConfig.MODE, HitzeConfig.Mode.AUTO);
            OtherTemperatureMods.report();
            String sentence = "Players do not feel the heat and cold of Raureif, because their body temperature comes from "
                    + names + ".";
            helper.assertValueEqual(
                    log.read(),
                    List.of("INFO " + sentence
                            + " To change this, set exposure.mode to ON in raureif_hitze-server.toml."),
                    "with AUTO");
            helper.assertValueEqual(
                    session.run(session.join(), "raureif warmth").getFirst().getString(), sentence, "command");
            session.override(HitzeConfig.MODE, HitzeConfig.Mode.ON);
            OtherTemperatureMods.report();
            List<String> warning = log.read();
            helper.assertTrue(
                    warning.size() == 1 && warning.getFirst().startsWith("WARN ") && warning.getFirst().contains(names),
                    "with ON: " + warning);
            session.override(HitzeConfig.MODE, HitzeConfig.Mode.OFF);
            OtherTemperatureMods.report();
            helper.assertValueEqual(log.read(), List.of(), "with OFF, which somebody has chosen");
        }
        helper.succeed();
    }

    /** What the class writes to the log. */
    private static final class Log extends AbstractAppender implements AutoCloseable {
        private final Logger logger = (Logger) LogManager.getLogger(OtherTemperatureMods.class);
        private final List<String> lines = new ArrayList<>();

        Log() {
            super("other-temperature-mods-test", null, null, true, Property.EMPTY_ARRAY);
            start();
            logger.addAppender(this);
        }

        @Override
        public void append(LogEvent event) {
            lines.add(event.getLevel() + " " + event.getMessage().getFormattedMessage());
        }

        List<String> read() {
            List<String> read = List.copyOf(lines);
            lines.clear();
            return read;
        }

        @Override
        public void close() {
            logger.removeAppender(this);
            stop();
        }
    }
}
