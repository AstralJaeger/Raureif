package io.github.astraljaeger.raureif.hitze.platform;

import java.util.function.Supplier;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.Bee;
import net.minecraft.world.entity.animal.Cow;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.event.AddPackFindersEvent;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Animals as other mods could add them, and a datapack about some of them. They only exist in development. */
@Mod(HitzeMod.ID)
public final class TestAnimals {
    private static final DeferredRegister<EntityType<?>> TYPES =
            DeferredRegister.create(Registries.ENTITY_TYPE, HitzeMod.ID);

    /** Nobody knows it. */
    static final Supplier<EntityType<Cow>> UNKNOWN = register("gametest_unknown", Cow::new);

    /** The datapack lets it like 20 to 21 °C, through a tag. */
    static final Supplier<EntityType<Cow>> PICKY = register("gametest_picky", Cow::new);

    /** The datapack leaves it out. */
    static final Supplier<EntityType<Cow>> EXEMPT = register("gametest_exempt", Cow::new);

    static final Supplier<EntityType<Bee>> BEE = register("gametest_bee", Bee::new);

    public TestAnimals(IEventBus modBus) {
        TYPES.register(modBus);
        modBus.addListener((EntityAttributeCreationEvent event) -> {
            event.put(UNKNOWN.get(), Cow.createAttributes().build());
            event.put(PICKY.get(), Cow.createAttributes().build());
            event.put(EXEMPT.get(), Cow.createAttributes().build());
            event.put(BEE.get(), Bee.createAttributes().build());
        });
        modBus.addListener((AddPackFindersEvent event) -> event.addPackFinders(
                ResourceLocation.fromNamespaceAndPath(HitzeMod.ID, "gametest_pack"),
                PackType.SERVER_DATA,
                Component.literal("Raureif: Hitze, animals and armour of the game tests"),
                PackSource.BUILT_IN,
                true,
                Pack.Position.TOP));
    }

    private static <T extends Animal> Supplier<EntityType<T>> register(String name, EntityType.EntityFactory<T> factory) {
        return TYPES.register(
                name,
                () -> EntityType.Builder.of(factory, MobCategory.CREATURE)
                        .sized(0.9f, 1.4f)
                        .build(name));
    }
}
