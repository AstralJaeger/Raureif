package io.github.astraljaeger.raureif.pictures;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;

/**
 * The machines of our Brücke for Create, which only the game with Create has. Names no class of either, because the project is also built
 * without them.
 */
final class CreateScenes {
    private static final BlockPos WORKSHOP = new BlockPos(600, 0, 2_000);
    private static final String MOD = "raureif_bruecke_create";
    private static final String HEATER = MOD + ":friction_heater";
    private static final String COOLER = MOD + ":mechanical_cooler";
    private static final String GOGGLES = "goggles." + MOD + ".";

    /** Of the heater. The water wheels turn at 8, and the cogwheels make four times as much of it. */
    private static final int SPEED = 32;

    private static final View WHOLE_ROOM = View.at(point(-1.5, 2.1, 1.9), point(1.2, 1.4, -2), View.USUAL_FIELD);

    private CreateScenes() {}

    private static Vec3 point(double x, double y, double z) {
        return MeadowScenes.point(WORKSHOP, x, y, z);
    }

    /** In winter, the heater glows. In summer, it is off, and the coolers in the wall are cold. The shaft turns all year. */
    static void workshop(Stage stage) {
        List<Shot> winter = new ArrayList<>();
        Shot[] summer = new Shot[1];
        begin(stage);
        stage.camera(() -> WHOLE_ROOM);
        stage.take("create-workshop", winter::add);
        // Several more, because a shaft that has turned by a quarter looks almost as before.
        for (int i = 1; i <= 4; i++) {
            stage.pause("let it turn", 4 + 3 * i);
            stage.takeToCompare("create-workshop-" + i, winter::add);
        }
        stage.check("the heater", () -> Checks.burning(winter.getFirst(), HEATER, 60, 0.03));
        stage.check("the shaft in it", () -> Checks.turning(winter, HEATER));
        stage.check("the cogwheels", () -> Checks.turning(winter, "create:large_cogwheel"));

        stage.date("summer", 18, MeadowScenes.FORENOON);
        stage.waitFor("the coolers", 60, level ->
                coolers(new Site(level, WORKSHOP)).stream().allMatch(cooler -> isLit(level, cooler)));
        stage.drawn();
        stage.take("create-workshop-summer", shot -> summer[0] = shot);
        stage.check("the coolers", () -> Checks.cold(winter.getFirst(), summer[0], COOLER));
        stage.check("the heater in summer", () -> new Findings()
                .atMost("places of it that burn", summer[0].count(place -> place.block().equals(HEATER) && place.detail() == 1), 0));
    }

    /** What somebody with goggles sees who looks at the edge of its top. In the middle, the value box would be larger and hide the text. */
    static void goggles(Stage stage) {
        begin(stage);
        stage.camera(() -> View.at(point(0.6, 2.3, 0.6), point(0.95, 1, -1.2), View.USUAL_FIELD));
        wearGoggles(stage);
        stage.showHud();
        stage.waitForTooltip();
        stage.sayTooltip();
        stage.takeTooltip("create-goggles", 0x55FFFF);
        stage.checkTooltip(List.of(
                "create.gui.goggles.kinetic_stats",
                "create.tooltip.stressImpact",
                GOGGLES + "room",
                GOGGLES + "outside",
                GOGGLES + "heat",
                GOGGLES + "room.closed",
                GOGGLES + "verdict.enough"));
        stage.check("the value box", () -> stage.label(point(0.5, 1, -1.5)));
    }

    /** In a barrel. With goggles on, Create shows the stress as a number. */
    static void tooltip(Stage stage) {
        begin(stage);
        stage.camera(() -> WHOLE_ROOM);
        wearGoggles(stage);
        stage.server("put them into the barrel", 30, level -> {
            Container barrel = (Container) level.getBlockEntity(barrel(level));
            barrel.setItem(0, stack(HEATER));
            barrel.setItem(1, stack(COOLER));
        });
        stage.open("the barrel", CreateScenes::barrel);
        tooltip(stage, 0, HEATER, "create-tooltip-heater", "16x ");
        tooltip(stage, 1, COOLER, "create-tooltip-cooler", "4x ");
        stage.closeScreen();
    }

    private static void tooltip(Stage stage, int slot, String block, String name, String stress) {
        stage.pointAt(slot);
        stage.sayTooltip();
        stage.takeTooltip(name, 0xAAAAAA);
        stage.checkTooltip(List.of("block." + block.replace(':', '.'), "create.tooltip.stressImpact", stress));
    }

    // What they have in common

    /** All three are in the same place, each on a day in winter. */
    private static void begin(Stage stage) {
        stage.world(World.MEADOW);
        stage.place("the workshop", level -> WORKSHOP);
        stage.server("build a workshop", 60, level -> {
            Site site = new Site(level, WORKSHOP);
            if (!level.getBlockState(heater(site)).is(Site.block(HEATER))) {
                build(site);
            }
        });
        stage.date("winter", 18, MeadowScenes.FORENOON);
        stage.waitFor("the heater", 60, level -> {
            BlockPos heater = heater(new Site(level, WORKSHOP));
            return isLit(level, heater) && Math.abs(speed(level, heater)) == SPEED;
        });
    }

    private static void wearGoggles(Stage stage) {
        stage.server("put the goggles on", 30, level -> level.getServer()
                .getPlayerList()
                .getPlayers()
                .getFirst()
                .setItemSlot(EquipmentSlot.HEAD, stack("create:goggles")));
    }

    private static ItemStack stack(String item) {
        return new ItemStack(BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse(item)).orElseThrow());
    }

    private static BlockPos heater(Site site) {
        return site.at(0, 0, -2);
    }

    private static List<BlockPos> coolers(Site site) {
        return List.of(site.at(-1, 2, -4), site.at(0, 2, -4));
    }

    private static BlockPos barrel(ServerLevel level) {
        return new Site(level, WORKSHOP).at(-3, 0, -3);
    }

    private static boolean isLit(ServerLevel level, BlockPos pos) {
        return level.getBlockState(pos).getValue(BlockStateProperties.LIT);
    }

    /** As Create tells it to the clients. */
    private static float speed(ServerLevel level, BlockPos pos) {
        return level.getBlockEntity(pos).getUpdateTag(level.registryAccess()).getFloat("Speed");
    }

    // The building

    private static void build(Site site) {
        site.clear(-20, -14, 26, 20);
        site.wood(-70, -70, 70, -16, 110);
        // 7 x 7 x 4 blocks of air, as the small house in the guide
        site.fill(-4, -1, -4, 4, 4, 4, Blocks.SPRUCE_PLANKS);
        site.fill(-3, 0, -3, 3, 3, 3, Blocks.AIR);
        for (int x : new int[] {-4, 4}) {
            for (int z : new int[] {-4, 4}) {
                site.fill(x, 0, z, x, 4, z, Blocks.STRIPPED_SPRUCE_LOG);
            }
        }
        site.fill(-3, 1, -4, -2, 2, -4, Blocks.GLASS);
        site.fill(4, 1, -3, 4, 3, 1, Blocks.GLASS);
        buildMill(site);
        buildGears(site);
        // 10 degrees would need about 40 RPM, because of the large window.
        placeMachine(site, heater(site), HEATER, 5);
        coolers(site).forEach(pos -> placeMachine(site, pos, COOLER, 15));
        site.set(-3, 0, -3, Blocks.BARREL);
        site.set(3, 0, -3, Blocks.CRAFTING_TABLE);
        site.set(0, 3, 0, Blocks.LANTERN.defaultBlockState().setValue(BlockStateProperties.HANGING, true));
    }

    /** With its front to the camera. @param target degrees in the value box */
    private static void placeMachine(Site site, BlockPos pos, String block, int target) {
        Stage.command(site.level, String.format(
                "setblock %d %d %d %s[facing=south]{ScrollValue:%d}", pos.getX(), pos.getY(), pos.getZ(), block, target));
    }

    /** Three water wheels in the east, one behind the other. The water falls from a trough down a wall, and into a basin. */
    private static void buildMill(Site site) {
        site.fill(5, -2, -4, 9, -1, 0, Blocks.STONE_BRICKS);
        site.fill(6, 0, -4, 8, 4, -4, Blocks.STONE_BRICKS);
        site.fill(5, 4, -4, 9, 4, -2, Blocks.STONE_BRICKS);
        site.fill(6, -1, -3, 8, -1, -1, Blocks.WATER);
        for (int x = 6; x <= 8; x++) {
            site.set(x, 2, -2, Site.with(Site.block("create:water_wheel").defaultBlockState(), "facing", "east"));
        }
        site.fill(6, 4, -3, 8, 4, -3, Blocks.AIR);
        site.fill(6, 4, -3, 8, 4, -3, Blocks.WATER);
        // Or the water in the trough would be ice. The guide says so too.
        site.set(10, 0, 0, Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.LIT, true));
    }

    /** From the wheels through the wall. In the room, two pairs of cogwheels each double the speed. Outside, three more lead to the coolers. */
    private static void buildGears(Site site) {
        site.set(4, 2, -2, turning("andesite_encased_shaft"));
        site.set(3, 2, -2, turning("large_cogwheel"));
        site.set(3, 1, -1, turning("cogwheel"));
        site.set(2, 1, -1, turning("large_cogwheel"));
        site.set(2, 0, -2, turning("cogwheel"));
        site.set(1, 0, -2, turning("shaft"));
        for (int z = -2; z >= -4; z--) {
            site.set(5, 2, z, turning("cogwheel"));
        }
        for (int x = 4; x >= 1; x--) {
            site.set(x, 2, -4, turning("andesite_encased_shaft"));
        }
    }

    private static BlockState turning(String block) {
        return Site.block("create:" + block).defaultBlockState().setValue(BlockStateProperties.AXIS, Direction.Axis.X);
    }
}
