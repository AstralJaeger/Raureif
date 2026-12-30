package io.github.astraljaeger.raureif.hitze.platform;

import io.github.astraljaeger.raureif.hitze.api.ComfortRange;
import io.github.astraljaeger.raureif.hitze.api.ExposureApi;
import io.github.astraljaeger.raureif.hitze.api.ExposureDamageEvent;
import io.github.astraljaeger.raureif.hitze.api.ExposureStage;
import io.github.astraljaeger.raureif.hitze.api.ExposureStageChangedEvent;
import io.github.astraljaeger.raureif.hitze.example.ExposureExample;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** What exposure does to a player, and that nothing of it stays behind. {@link PlayerSession} undoes everything. */
@GameTestHolder(HitzeMod.ID)
@PrefixGameTestTemplate(false)
public final class EffectsGameTests {
    private static final String TEMPLATE = "empty";
    private static final String BATCH = "exposure_effects";

    private EffectsGameTests() {}

    /** Everything by the table: walking, mining and hunger. */
    private static void assertEffects(PlayerSession session, ServerPlayer player, double[] expected, String when) {
        double speed = player.getAttributeValue(Attributes.MOVEMENT_SPEED) / 0.1;
        double mining = player.getAttributeValue(Attributes.BLOCK_BREAK_SPEED);
        player.getFoodData().setExhaustion(0);
        player.causeFoodExhaustion(1);
        double hunger = player.getFoodData().getExhaustionLevel();
        String actual = speed + ", " + mining + ", " + hunger;
        session.helper.assertTrue(
                Math.abs(speed - expected[0]) < 1e-6
                        && Math.abs(mining - expected[1]) < 1e-6
                        && Math.abs(hunger - expected[2]) < 1e-6,
                when + ": speed, mining and hunger are " + actual + ", not " + expected[0] + ", " + expected[1] + ", "
                        + expected[2]);
    }

    private static final double[] NONE = {1, 1, 1};

    /** At a temperature that keeps the exposure as it is, or brings it a little further. */
    private static ServerPlayer exposed(PlayerSession session, float value) {
        ServerPlayer player = session.join();
        TestClimate.fix(value < 0 ? -0.001f : 32.001f);
        session.setDanger(Math.signum(value));
        session.expose(player, value);
        session.seconds(player, 1);
        return player;
    }

    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void eachStageHasItsEffects(GameTestHelper helper) {
        try (PlayerSession session = new PlayerSession(helper)) {
            helper.assertTrue(HungerMixinPlugin.isApplied(), "the mixin for hunger must be in place");
            ServerPlayer player = session.join();
            Map<Float, double[]> effects = Map.ofEntries(
                    Map.entry(0f, NONE),
                    Map.entry(-25f, NONE),
                    Map.entry(25f, NONE),
                    Map.entry(-49f, NONE),
                    Map.entry(49f, NONE),
                    Map.entry(-50f, new double[] {0.9, 1, 1}),
                    Map.entry(50f, new double[] {1, 1, 1.5}),
                    Map.entry(-75f, new double[] {0.9, 0.8, 1}),
                    Map.entry(75f, new double[] {1, 0.8, 1.5}),
                    Map.entry(-100f, new double[] {0.9, 0.8, 1}),
                    Map.entry(100f, new double[] {1, 0.8, 1.5}));
            effects.forEach((value, expected) -> {
                TestClimate.fix(value < 0 ? -0.001f : 32.001f);
                session.setDanger(Math.signum(value));
                session.expose(player, value);
                session.seconds(player, 1);
                assertEffects(session, player, expected, "at " + value);
            });
            helper.assertTrue(player.getActiveEffects().isEmpty(), "potion effects");
        }
        helper.succeed();
    }

    /** Stage by stage, also on the way down, each in the tick in which the stage ends. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void effectsEndWithTheirStage(GameTestHelper helper) {
        for (int sign : new int[] {-1, 1}) {
            try (PlayerSession session = new PlayerSession(helper)) {
                ServerPlayer player = exposed(session, sign * 75);
                TestClimate.fix(15f);
                for (int tick = 0; tick < 1_000; tick++) {
                    ExposureStage stage = ExposureApi.get().stage(player);
                    boolean strong = stage.compareTo(ExposureStage.STRONG) >= 0;
                    boolean severe = stage.compareTo(ExposureStage.SEVERE) >= 0;
                    assertEffects(
                            session,
                            player,
                            new double[] {strong && sign < 0 ? 0.9 : 1, severe ? 0.8 : 1, strong && sign > 0 ? 1.5 : 1},
                            "in stage " + stage);
                    session.ticks(player, 1);
                }
                assertEffects(session, player, NONE, "at the end");
            }
        }
        helper.succeed();
    }

    /** Everything that ends exposure at once also ends its effects, before anything else happens. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void nothingStaysBehind(GameTestHelper helper) {
        for (int sign : new int[] {-1, 1}) {
            for (GameType mode : List.of(GameType.CREATIVE, GameType.SPECTATOR)) {
                try (PlayerSession session = new PlayerSession(helper)) {
                    ServerPlayer player = exposed(session, sign * 100);
                    player.setGameMode(mode);
                    session.assertExposure(player, 0, "at once in " + mode);
                    player.getAbilities().invulnerable = false; // to measure the hunger
                    assertEffects(session, player, NONE, "at once in " + mode);
                    player.setGameMode(GameType.SURVIVAL);
                    assertEffects(session, player, NONE, "back in Survival");
                    session.assertExposure(player, 0, "back in Survival");
                }
            }
            try (PlayerSession session = new PlayerSession(helper)) {
                ServerPlayer player = exposed(session, sign * 100);
                session.override(HitzeConfig.MODE, HitzeConfig.Mode.OFF);
                session.ticks(player, 1);
                assertEffects(session, player, NONE, "in the next tick after switching it off");
                session.override(HitzeConfig.MODE, HitzeConfig.Mode.AUTO);
                session.assertExposure(player, 0, "when switched on again");
            }
            try (PlayerSession session = new PlayerSession(helper)) {
                ServerPlayer player = exposed(session, sign * 100);
                player.hurt(player.damageSources().genericKill(), Float.MAX_VALUE);
                helper.assertTrue(player.isDeadOrDying(), "the test needs a dead player");
                assertEffects(session, player, NONE, "dead");
                session.seconds(player, 20);
                assertEffects(session, player, NONE, "on the death screen");
                player = session.respawn(player, false);
                assertEffects(session, player, NONE, "after a respawn");
                session.removeItems();
            }
            // Two changes that another mod prevents.
            try (PlayerSession session = new PlayerSession(helper)) {
                ServerPlayer player = exposed(session, sign * 80);
                session.listen(PlayerEvent.PlayerChangeGameModeEvent.class, event -> event.setCanceled(true));
                player.setGameMode(GameType.CREATIVE);
                session.listen(LivingDeathEvent.class, event -> event.setCanceled(true));
                player.hurt(player.damageSources().genericKill(), Float.MAX_VALUE);
                player.setHealth(20);
                session.assertExposure(player, sign * 80, "after two changes that did not happen");
            }
        }
        helper.succeed();
    }

    /** PLT-5: the file of a player has nothing that would still work without Hitze. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void effectsAreNeverSaved(GameTestHelper helper) {
        try (PlayerSession session = new PlayerSession(helper)) {
            for (float value : new float[] {-100, 100}) {
                ServerPlayer player = exposed(session, value);
                CompoundTag saved = player.saveWithoutId(new CompoundTag());
                CompoundTag attachments = saved.getCompound("neoforge:attachments");
                helper.assertTrue(attachments.contains("raureif_hitze:exposure"), "the test needs saved data");
                attachments.remove("raureif_hitze:exposure");
                helper.assertFalse(saved.toString().contains("raureif_hitze"), "left in the file: " + saved);
                // The effects are back within a second after joining, and in a new body after the End.
                ServerPlayer next = session.respawn(player, true);
                session.seconds(next, 1);
                assertEffects(
                        session,
                        next,
                        value < 0 ? new double[] {0.9, 0.8, 1} : new double[] {1, 0.8, 1.5},
                        "after the End");
            }
        }
        helper.succeed();
    }

    /** With changes of other mods to the same values, before and after. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void effectsAddUpWithOtherMods(GameTestHelper helper) {
        try (PlayerSession session = new PlayerSession(helper)) {
            ServerPlayer player = session.join();
            change(player, Attributes.MOVEMENT_SPEED, "before", 0.5);
            change(player, Attributes.BLOCK_BREAK_SPEED, "before", 1);
            TestClimate.fix(-0.001f);
            session.expose(player, -75);
            session.seconds(player, 1);
            assertEffects(session, player, new double[] {1.5 * 0.9, 2 * 0.8, 1}, "with changes from before");
            change(player, Attributes.MOVEMENT_SPEED, "after", -0.2);
            change(player, Attributes.BLOCK_BREAK_SPEED, "after", -0.5);
            session.seconds(player, 5);
            assertEffects(session, player, new double[] {1.5 * 0.9 * 0.8, 2 * 0.8 * 0.5, 1}, "with changes from after");
            TestClimate.fix(15f);
            session.seconds(player, 100);
            assertEffects(session, player, new double[] {1.5 * 0.8, 2 * 0.5, 1}, "what the others have done stays");
            player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 100));
            player.addEffect(new MobEffectInstance(MobEffects.DIG_SLOWDOWN, 100));
            session.expose(player, -75);
            TestClimate.fix(-0.001f);
            session.seconds(player, 1);
            player.removeAllEffects();
            assertEffects(
                    session, player, new double[] {1.5 * 0.9 * 0.8, 2 * 0.8 * 0.5, 1}, "after potion effects have ended");
        }
        helper.succeed();
    }

    private static void change(ServerPlayer player, Holder<Attribute> attribute, String name, double part) {
        player.getAttribute(attribute)
                .addPermanentModifier(new AttributeModifier(
                        ResourceLocation.fromNamespaceAndPath("other_mod", name),
                        part,
                        AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
    }

    /** TMP-2: the limits of hunger, also with more hearts. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void damageFollowsTheDifficulty(GameTestHelper helper) {
        for (float sign : new float[] {-1, 1}) {
            for (double hearts : new double[] {20, 60, 6}) {
                Map<Difficulty, Float> left = Map.of(
                        Difficulty.PEACEFUL, (float) hearts,
                        Difficulty.EASY, (float) Math.min(10, hearts),
                        Difficulty.NORMAL, 1f,
                        Difficulty.HARD, 0f);
                left.forEach((difficulty, expected) -> {
                    try (PlayerSession session = new PlayerSession(helper)) {
                        ServerPlayer player = exposed(session, sign * 100);
                        player.getAttribute(Attributes.MAX_HEALTH).setBaseValue(hearts);
                        player.setHealth((float) hearts);
                        session.server.setDifficulty(difficulty, true);
                        session.seconds(player, 300);
                        helper.assertValueEqual(
                                player.getHealth(), expected, "health of " + hearts + " on " + difficulty);
                        helper.assertValueEqual(player.isDeadOrDying(), expected == 0, "dead on " + difficulty);
                        session.removeItems();
                    }
                });
            }
        }
        helper.succeed();
    }

    /** Half a heart every 4 seconds, with nothing else that a hit would do. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void damageDoesNothingElse(GameTestHelper helper) {
        for (float sign : new float[] {-1, 1}) {
            try (PlayerSession session = new PlayerSession(helper)) {
                ServerPlayer player = exposed(session, sign * 100);
                for (EquipmentSlot slot : EquipmentSlot.values()) {
                    if (slot.isArmor() && slot != EquipmentSlot.BODY) {
                        ItemStack armour = new ItemStack(
                                switch (slot) {
                                    case HEAD -> Items.NETHERITE_HELMET;
                                    case CHEST -> Items.NETHERITE_CHESTPLATE;
                                    case LEGS -> Items.NETHERITE_LEGGINGS;
                                    default -> Items.NETHERITE_BOOTS;
                                });
                        armour.enchant(
                                session.level
                                        .registryAccess()
                                        .registryOrThrow(Registries.ENCHANTMENT)
                                        .getHolderOrThrow(Enchantments.PROTECTION),
                                4);
                        player.setItemSlot(slot, armour);
                    }
                }
                player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 10_000, 3));
                player.setDeltaMovement(Vec3.ZERO);
                player.getFoodData().setExhaustion(0);
                float health = player.getHealth();
                session.seconds(player, 40);
                helper.assertValueEqual(player.getHealth(), health - 10, "health after 40 seconds");
                helper.assertValueEqual(player.getDeltaMovement(), Vec3.ZERO, "knockback");
                helper.assertValueEqual(player.getFoodData().getExhaustionLevel(), 0f, "hunger from the damage");
                for (ItemStack armour : player.getArmorSlots()) {
                    helper.assertValueEqual(armour.getDamageValue(), 0, "damage of " + armour);
                }
            }
        }
        helper.succeed();
    }

    /** No hit of somebody else becomes weaker or is lost, whenever it comes. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void damageIsNoProtection(GameTestHelper helper) {
        try (PlayerSession session = new PlayerSession(helper)) {
            for (int delay = 0; delay < 20; delay++) {
                ServerPlayer player = exposed(session, -100);
                float before = player.getHealth();
                int ticks = 0;
                while (player.getHealth() == before && ticks++ < 200) {
                    session.ticks(player, 1);
                }
                helper.assertValueEqual(player.getHealth(), before - 1, "health after the cold");
                session.ticks(player, delay);
                player.hurt(player.damageSources().generic(), 0.5f);
                helper.assertValueEqual(player.getHealth(), before - 1.5f, "a weak hit " + delay + " ticks later");
                player.setHealth(20);
                player.invulnerableTime = 0;
                session.expose(player, -100);
                session.seconds(player, 4);
                helper.assertValueEqual(player.getHealth(), 19f, "health after the next cold");
                player.hurt(player.damageSources().generic(), 5);
                helper.assertValueEqual(player.getHealth(), 14f, "a strong hit in the same tick");
                player.discard();
            }
        }
        helper.succeed();
    }

    /** In every tag of the game and of NeoForge, so other mods treat both alike too. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void damageTypesFollowHunger(GameTestHelper helper) {
        try (PlayerSession session = new PlayerSession(helper)) {
            ServerPlayer player = session.join();
            DamageSource hunger = player.damageSources().starve();
            for (var type : List.of(ExposureDamage.HEAT, ExposureDamage.COLD)) {
                DamageSource source = player.damageSources().source(type);
                var tags = session.level
                        .registryAccess()
                        .registryOrThrow(Registries.DAMAGE_TYPE)
                        .getTagNames()
                        .toList();
                helper.assertTrue(tags.size() > 20, "tags of damage types");
                for (var tag : tags) {
                    helper.assertValueEqual(source.is(tag), hunger.is(tag), type.location() + " in " + tag.location());
                }
                helper.assertValueEqual(source.getFoodExhaustion(), 0f, "exhaustion");
                helper.assertValueEqual(source.type().scaling(), hunger.type().scaling(), "scaling");
            }
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void totemsWorkAndDeathHasAMessage(GameTestHelper helper) {
        for (float sign : new float[] {-1, 1}) {
            try (PlayerSession session = new PlayerSession(helper)) {
                ServerPlayer player = exposed(session, sign * 100);
                player.setHealth(1);
                player.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.TOTEM_OF_UNDYING));
                session.seconds(player, 4);
                helper.assertFalse(player.isDeadOrDying(), "dead in spite of a totem");
                helper.assertTrue(player.getOffhandItem().isEmpty(), "the totem must be used up");
                player.removeAllEffects();
                player.setAbsorptionAmount(0);
                player.setHealth(1);
                session.expose(player, sign * 100);
                List<Component> messages = new ArrayList<>();
                session.listen(
                        LivingDeathEvent.class,
                        event -> messages.add(event.getSource().getLocalizedDeathMessage(event.getEntity())));
                session.seconds(player, 4);
                helper.assertTrue(player.isDeadOrDying(), "must be dead without a totem");
                helper.assertValueEqual(
                        messages,
                        List.of(Component.translatable(
                                "death.attack.raureif_hitze." + (sign > 0 ? "heat" : "cold"), player.getDisplayName())),
                        "message");
                session.removeItems();
            }
        }
        helper.succeed();
    }

    /** API-4, the setting, and powder snow. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void damageCanBePrevented(GameTestHelper helper) {
        try (PlayerSession session = new PlayerSession(helper)) {
            ServerPlayer player = exposed(session, -100);
            List<Boolean> asked = new ArrayList<>();
            boolean[] cancel = {true};
            session.listen(ExposureDamageEvent.class, event -> {
                helper.assertTrue(event.getPlayer() == player, "player of the event");
                asked.add(event.isHot());
                event.setCanceled(cancel[0]);
            });
            session.seconds(player, 20);
            helper.assertValueEqual(player.getHealth(), 20f, "health if cancelled");
            helper.assertValueEqual(asked, List.of(false, false, false, false, false), "asked, and whether it was heat");
            session.assertStage(player, ExposureStage.HARMFUL, "if cancelled");
            asked.clear();
            cancel[0] = false;
            session.override(HitzeConfig.DAMAGE, false);
            session.seconds(player, 20);
            helper.assertValueEqual(player.getHealth(), 20f, "health with the setting");
            helper.assertValueEqual(asked, List.of(), "asked with the setting");
            session.override(HitzeConfig.DAMAGE, true);
            player.setTicksFrozen(1_000);
            session.seconds(player, 20);
            helper.assertValueEqual(player.getHealth(), 20f, "health while the game freezes the player");
            // The boots also protect from 1 degree of cold.
            TestClimate.fix(-1.001f);
            player.setItemSlot(EquipmentSlot.FEET, new ItemStack(Items.LEATHER_BOOTS));
            session.seconds(player, 4);
            helper.assertValueEqual(player.getHealth(), 19f, "health with leather boots, which stop the game only");
        }
        helper.succeed();
    }

    /** The items of a player who has left are saved. If the body still died, they would be there twice. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void playersWhoLeaveInAListenerDoNotDie(GameTestHelper helper) {
        try (PlayerSession session = new PlayerSession(helper)) {
            ServerPlayer player = exposed(session, -100); // on Hard
            player.setHealth(1f);
            player.getInventory().add(new ItemStack(Items.DIAMOND));
            session.listen(ExposureDamageEvent.class, event -> session.server.getPlayerList().remove(event.getPlayer()));
            for (int i = 0; i < 400 && !player.isRemoved(); i++) {
                session.ticks(player, 1);
            }
            helper.assertTrue(player.isRemoved(), "the listener must have removed the player");
            helper.assertValueEqual(player.getHealth(), 1f, "health of a player who has left");
        }
        helper.succeed();
    }

    /** One event for each change, with the effects already in place. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void eventsOfTheStages(GameTestHelper helper) {
        try (PlayerSession session = new PlayerSession(helper)) {
            ServerPlayer player = session.join();
            List<String> heard = new ArrayList<>();
            session.listen(ExposureStageChangedEvent.class, event -> {
                helper.assertTrue(event.getPlayer() == player, "player of the event");
                helper.assertValueEqual(ExposureApi.get().stage(player), event.getCurrent(), "stage in the event");
                boolean slow = player.getAttributeValue(Attributes.BLOCK_BREAK_SPEED) < 1;
                heard.add((event.isHot() ? "hot " : "cold ") + event.getPrevious() + " " + event.getCurrent()
                        + (slow ? " slow" : ""));
            });
            TestClimate.fix(-30f);
            session.setDanger(-10f);
            session.seconds(player, 100);
            TestClimate.fix(15f);
            session.setDanger(0);
            session.seconds(player, 100);
            helper.assertValueEqual(
                    heard,
                    List.of(
                            "cold COMFORTABLE NOTICEABLE",
                            "cold NOTICEABLE STRONG",
                            "cold STRONG SEVERE slow",
                            "cold SEVERE HARMFUL slow",
                            "cold HARMFUL SEVERE slow",
                            "cold SEVERE STRONG",
                            "cold STRONG NOTICEABLE",
                            "cold NOTICEABLE COMFORTABLE"),
                    "heard");
            for (Runnable end : List.<Runnable>of(
                    () -> player.setGameMode(GameType.CREATIVE),
                    () -> session.override(HitzeConfig.MODE, HitzeConfig.Mode.OFF),
                    () -> player.hurt(player.damageSources().genericKill(), Float.MAX_VALUE))) {
                player.setGameMode(GameType.SURVIVAL);
                session.override(HitzeConfig.MODE, HitzeConfig.Mode.AUTO);
                TestClimate.fix(60f);
                session.expose(player, 75);
                session.seconds(player, 1);
                heard.clear();
                end.run();
                session.ticks(player, 100);
                helper.assertValueEqual(heard, List.of("hot SEVERE COMFORTABLE"), "heard at the end");
            }
            session.removeItems();
        }
        helper.succeed();
    }

    /** A listener may end it all itself. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void listenersCanChangeThePlayer(GameTestHelper helper) {
        List<Consumer<ServerPlayer>> actions = List.of(
                player -> player.setGameMode(GameType.CREATIVE),
                player -> player.hurt(player.damageSources().genericKill(), Float.MAX_VALUE));
        for (Consumer<ServerPlayer> action : actions) {
            for (boolean inDamage : new boolean[] {false, true}) {
                try (PlayerSession session = new PlayerSession(helper)) {
                    ServerPlayer player = session.join();
                    TestClimate.fix(-60f);
                    session.setDanger(-10f);
                    boolean[] done = {false};
                    if (inDamage) {
                        session.listen(ExposureDamageEvent.class, event -> {
                            done[0] = true;
                            action.accept(player);
                        });
                    } else {
                        session.listen(ExposureStageChangedEvent.class, event -> {
                            if (event.getCurrent() == ExposureStage.HARMFUL) {
                                done[0] = true;
                                action.accept(player);
                            }
                        });
                    }
                    session.seconds(player, 60);
                    helper.assertTrue(done[0], "the listener must have been called");
                    player.getAbilities().invulnerable = false;
                    assertEffects(session, player, NONE, "afterwards");
                    session.assertExposure(player, 0, "afterwards");
                    if (!player.isDeadOrDying()) {
                        helper.assertValueEqual(player.getHealth(), 20f, "health in Creative");
                    }
                    session.removeItems();
                }
            }
        }
        helper.succeed();
    }

    /** API-9: the example in the wiki works. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void exampleWorks(GameTestHelper helper) {
        try (PlayerSession session = new PlayerSession(helper)) {
            NeoForge.EVENT_BUS.register(ExposureExample.class);
            session.later(() -> NeoForge.EVENT_BUS.unregister(ExposureExample.class));
            ServerPlayer player = session.join();
            session.expose(player, -49);
            TestClimate.fix(-100f);
            session.setDanger(-50f);
            session.packets(player);
            session.seconds(player, 1);
            long hints = session.packets(player).stream()
                    .filter(packet -> packet instanceof ClientboundSystemChatPacket chat && chat.overlay())
                    .count();
            helper.assertValueEqual(hints, 1L, "hints");
            helper.assertValueEqual(ExposureExample.needle(player), 8, "needle at -54");
            player.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.BLAZE_ROD));
            session.seconds(player, 40);
            helper.assertValueEqual(ExposureExample.needle(player), 15, "needle at -100");
            helper.assertValueEqual(player.getHealth(), 20f, "health with a blaze rod");
            player.setItemSlot(EquipmentSlot.OFFHAND, ItemStack.EMPTY);
            session.seconds(player, 4);
            helper.assertValueEqual(player.getHealth(), 19f, "health without one");

            ItemStack suit = new ItemStack(TestGear.SUIT.get());
            player.setItemSlot(EquipmentSlot.CHEST, suit);
            helper.assertValueEqual(
                    ExposureApi.get().comfortRange(player), new ComfortRange(-17, 46), "with a suit that is half full");
            suit.set(DataComponents.CUSTOM_NAME, Component.literal("Empty"));
            helper.assertValueEqual(
                    ExposureApi.get().comfortRange(player), new ComfortRange(0, 32), "with an empty suit");

            helper.assertFalse(Exposures.INSTANCE.surroundings().at(player).hasRoof(), "a roof under the open sky");
            player.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.BIG_DRIPLEAF));
            helper.assertTrue(Exposures.INSTANCE.surroundings().at(player).hasRoof(), "below an umbrella");
        }
        helper.succeed();
    }

    /** PRF-5: nothing while nothing changes, and in steps otherwise. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void clientsHearOfChangesOnly(GameTestHelper helper) {
        try (PlayerSession session = new PlayerSession(helper)) {
            ServerPlayer player = session.join();
            session.seconds(player, 60);
            helper.assertValueEqual(session.sent(player), List.of(), "sent in comfort");
            TestClimate.fix(-20f);
            session.seconds(player, 20);
            helper.assertValueEqual(
                    session.sent(player), List.of("-5 worse", "-10 worse", "-15 worse", "-20 worse"), "sent in the cold");
            session.seconds(player, 55);
            List<String> more = session.sent(player);
            helper.assertValueEqual(more.getLast(), "-75 worse", "last one");
            helper.assertValueEqual(more.size(), 11, "number of messages");
            session.seconds(player, 100);
            helper.assertValueEqual(session.sent(player), List.of("-75"), "sent at the limit");
            TestClimate.fix(15f);
            session.seconds(player, 1);
            helper.assertValueEqual(session.sent(player), List.of("-70 better"), "sent in comfort");
            player.setGameMode(GameType.CREATIVE);
            session.ticks(player, 1);
            helper.assertValueEqual(session.sent(player), List.of("0"), "sent in Creative");
            player.setGameMode(GameType.SURVIVAL);

            session.expose(player, 60);
            TestClimate.fix(60f);
            session.ticks(player, 1);
            session.sent(player);
            player.hurt(player.damageSources().genericKill(), Float.MAX_VALUE);
            session.ticks(player, 1);
            helper.assertValueEqual(session.sent(player), List.of("0"), "sent to a dead player");
            session.removeItems();
            player = session.respawn(player, false);
            session.seconds(player, 20);
            helper.assertValueEqual(session.sent(player), List.of(), "sent after a respawn");
            session.expose(player, 60);
            session.ticks(player, 1);
            session.sent(player);
            session.override(HitzeConfig.MODE, HitzeConfig.Mode.OFF);
            session.ticks(player, 1);
            helper.assertValueEqual(session.sent(player), List.of("0"), "sent when it is switched off");
        }
        helper.succeed();
    }

    /** The decision of the last other mod counts. */
    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void listenersOfTheGameComeLast(GameTestHelper helper) {
        try (PlayerSession session = new PlayerSession(helper)) {
            ServerPlayer player = exposed(session, -80);
            Consumer<PlayerEvent.PlayerChangeGameModeEvent> other = event -> event.setNewGameMode(GameType.ADVENTURE);
            NeoForge.EVENT_BUS.addListener(EventPriority.LOW, PlayerEvent.PlayerChangeGameModeEvent.class, other);
            session.later(() -> NeoForge.EVENT_BUS.unregister(other));
            player.setGameMode(GameType.CREATIVE);
            session.assertExposure(player, -80, "if another mod changes it to Adventure");
        }
        helper.succeed();
    }
}
