# Heat and cold

[Wiki](../README.md) | Applies to Raureif: Hitze 0.1.0-alpha.2 on Minecraft 1.21.1

Hitze has an API of its own, `raureif_hitze-api`. It tells you how cold or hot a player is. It is experimental and can still change. Check that `raureif_hitze` is loaded before you use it.

| You want to | Use |
| --- | --- |
| Know how cold or hot a player is | `ExposureApi.get().exposure(player)`, from -100 for cold to 100 for heat |
| Know which effects a player has | `ExposureApi.get().stage(player)` |
| Know what a player can stand | `ExposureApi.get().comfortRange(player)` |
| Hear when a stage begins or ends | `ExposureStageChangedEvent` |
| Prevent a loss of health | `ExposureDamageEvent`, which can be cancelled |
| Protect a player from cold and heat | `ComfortRangeEvent`, or the data map [`raureif_hitze:protection`](../packs/armour.md) |
| Shelter or warm somebody without a block, such as in a vehicle | `SurroundingsEvent` |
| Show it on a client | `ExposureApi.get().clientExposure()`, in steps of 5 |
| Make a place warmer or colder | `ClimateApi.get().registerModifier` of Kern, an entry for your block as a [heat source](../packs/heat-sources.md), or a [device](devices.md) that heats or cools |

```java
// In the constructor of your mod, if Hitze is loaded: NeoForge.EVENT_BUS.register(ExposureExample.class);
public final class ExposureExample {
    /** A hint above the hotbar when the cold begins to slow a player down. */
    @SubscribeEvent
    public static void onStageChanged(ExposureStageChangedEvent event) {
        if (!event.isHot()
                && event.getPrevious() == ExposureStage.NOTICEABLE
                && event.getCurrent() == ExposureStage.STRONG) {
            event.getPlayer().displayClientMessage(Component.literal("Find some warmth!"), true);
        }
    }

    /** Somebody who holds a blaze rod loses no health to the cold. */
    @SubscribeEvent
    public static void onDamage(ExposureDamageEvent event) {
        if (!event.isHot() && event.getPlayer().isHolding(Items.BLAZE_ROD)) {
            event.setCanceled(true);
        }
    }

    /** A suit that protects better the more energy it has. If it only needs some, the data map can do that without code. */
    @SubscribeEvent
    public static void onComfortRange(ComfortRangeEvent event) {
        ItemStack suit = event.getPlayer().getItemBySlot(EquipmentSlot.CHEST);
        IEnergyStorage energy = suit.getCapability(Capabilities.EnergyStorage.ITEM);
        if (energy != null && energy.getMaxEnergyStored() > 0) {
            float charge = (float) energy.getEnergyStored() / energy.getMaxEnergyStored();
            event.addColdProtection(34 * charge);
            event.addHeatProtection(28 * charge);
        }
    }

    /** An umbrella, here a large leaf. Whoever holds it has a roof above, also an animal that carries one. */
    @SubscribeEvent
    public static void onSurroundings(SurroundingsEvent event) {
        if (event.getEntity().isHolding(Items.BIG_DRIPLEAF)) {
            event.addRoof();
        }
    }

    /** For a thermometer: how far a player is from comfort, from 0 to 15. */
    public static int needle(ServerPlayer player) {
        return Math.round(Math.abs(ExposureApi.get().exposure(player)) / 100 * 15);
    }
}
```

- **All methods are fast** enough for every tick. The exposure changes once per second.
- **`ExposureStageChangedEvent`** also comes when a player dies, changes to Creative, or a server switches Hitze off. It does not come when a player joins, so ask `stage` then.
- **`ExposureDamageEvent`** comes before each half heart, every 4 seconds. NeoForge's events for damage follow as usual, with the damage types `raureif_hitze:heat` and `raureif_hitze:cold`.
- **`ComfortRangeEvent`** comes once per second for each player who feels heat and cold, so a listener must be fast. It only comes on the server. All parts add up: your degrees, armour and linings. With it, a mod can also count what is worn in slots of other mods, such as those of Curios. Hitze itself only looks at the four usual ones. Degrees that are infinite or not a number are ignored.
- **`SurroundingsEvent`** asks for a roof or a heat source that is no block of the world, for players and for animals. It comes at most once per second for a player, every 40 seconds for an animal, and for each `/raureif warmth`, and not if it could make no difference, such as below a roof in mild weather. It only comes on the server. What you add counts by the same rules as a block, so a roof does nothing in the Nether. Nothing is remembered. For blocks that move, `ClimateApi.get().isHeatSource(state)` of Kern says whether one is hot.
- **The effects are attribute modifiers** with the IDs `raureif_hitze:cold` for walking and `raureif_hitze:exposure` for mining. They multiply the value, so yours and theirs add up. They are never saved.
- Everything except `clientExposure` is on the server only. While Raureif is [switched off](../guide/other-season-mods.md), or Hitze leaves heat and cold to [another mod](../guide/other-temperature-mods.md), there are no events, and everybody is comfortable.
