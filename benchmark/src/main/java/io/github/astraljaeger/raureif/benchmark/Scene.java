package io.github.astraljaeger.raureif.benchmark;

import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.player.ChatVisiblity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.FarmBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.network.registration.NetworkRegistry;

/** Ten players far apart, each with a farm of 100 animals and 320 crops, a pond and a workshop. Always the same. */
final class Scene {
    static final int PLAYERS = 10;

    private static final int VIEW_DISTANCE = 10;

    private static final String OURS = "benchmark";
    private static final String EVENING = "benchmark_evening";
    private static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
    private static final int DISTANCE = 3_000;

    private static final List<ResourceKey<Biome>> WANTED = List.of(
            Biomes.PLAINS, Biomes.PLAINS, Biomes.PLAINS, Biomes.PLAINS, Biomes.FOREST, Biomes.FOREST, Biomes.TAIGA,
            Biomes.TAIGA, Biomes.RIVER, Biomes.RIVER);

    /** Blocks per tick of a player who travels, about as fast as with an elytra. */
    private static final double SPEED = 1.25;

    /** Machines of other mods for the factory, if they are there. Some of them only show in their saved data that they burn. */
    private static final List<String> MACHINES = List.of(
            "ironfurnaces:iron_furnace", "powah:furnator_nitro", "ironfurnaces:million_furnace",
            "mekanismgenerators:gas_burning_generator");

    final ServerLevel level;
    final MinecraftServer server;
    final List<ServerPlayer> players = new ArrayList<>();

    private final List<EmbeddedChannel> channels = new ArrayList<>();
    private final List<BlockPos> sites = new ArrayList<>();
    private final List<BlockPos> workshops = new ArrayList<>();
    private final List<BlockPos> factory = new ArrayList<>();
    private final List<BlockPos> ponds = new ArrayList<>();
    private final List<BlockPos> stream = new ArrayList<>();
    private final List<BlockPos> heaters = new ArrayList<>();
    private final List<BlockPos> huts = new ArrayList<>();

    Scene(ServerLevel level) {
        this.level = level;
        server = level.getServer();
    }

    void build() {
        level.getGameRules().getRule(GameRules.RULE_RANDOMTICKING).set(3, server);
        level.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(true, server);
        server.getPlayerList().setViewDistance(VIEW_DISTANCE);
        server.getPlayerList().setSimulationDistance(VIEW_DISTANCE);
        RandomSource random = RandomSource.create(7);
        for (int i = 0; i < PLAYERS; i++) {
            BlockPos site = findSite(i);
            sites.add(site);
            buildPen(site.offset(6, 0, 6), random);
            for (int field = 0; field < 4; field++) {
                buildField(site.offset(-30 + field % 2 * 11, 0, 6 + field / 2 * 11), random);
            }
            buildPond(site.offset(-20, 0, -20));
            buildWorkshop(site.offset(6, 0, -20));
            for (int hut = 0; hut < 300; hut++) {
                huts.add(site.offset(-57 + hut % 18 * 7, 12, -57 + hut / 18 * 7));
            }
            for (int heater = 0; heater < 8; heater++) {
                heaters.add(site.offset(-28 + heater % 4 * 5, 3, 10 + heater / 4 * 10));
                heaters.add(site.offset(9 + heater % 4 * 6, 3, 12 + heater / 4 * 12));
            }
            for (int heater = 0; heater < 4; heater++) {
                heaters.add(site.offset(-18 + heater % 2 * 4, 3, -18 + heater / 2 * 4));
            }
        }
        buildFactory(sites.get(0));
        buildLargePonds(sites.get(1));
        buildStream(sites.get(2).offset(-40, 30, -45));
        for (int i = 0; i < PLAYERS; i++) {
            join(i, sites.get(i));
        }
    }

    private BlockPos findSite(int number) {
        ResourceKey<Biome> biome = WANTED.get(number);
        BlockPos from = new BlockPos(number % 5 * DISTANCE, 70, number / 5 * DISTANCE);
        var found = level.findClosestBiome3d(holder -> holder.is(biome), from, 6_400, 32, 64);
        BlockPos pos = found == null ? from : found.getFirst();
        ChunkPos.rangeClosed(new ChunkPos(pos), 5).forEach(chunk -> level.getChunk(chunk.x, chunk.z));
        int height = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, pos.getX(), pos.getZ());
        return pos.atY(Math.max(level.getSeaLevel(), height));
    }

    private void set(BlockPos pos, Block block) {
        level.setBlock(pos, block.defaultBlockState(), FLAGS);
    }

    private void flatten(BlockPos corner, int size, BlockState ground) {
        for (BlockPos pos : BlockPos.betweenClosed(corner.offset(0, -5, 0), corner.offset(size - 1, 23, size - 1))) {
            BlockState state = pos.getY() >= corner.getY()
                    ? Blocks.AIR.defaultBlockState()
                    : pos.getY() == corner.getY() - 1 ? ground : Blocks.DIRT.defaultBlockState();
            level.setBlock(pos, state, FLAGS);
        }
    }

    private void buildPen(BlockPos corner, RandomSource random) {
        int size = 24;
        flatten(corner, size, Blocks.GRASS_BLOCK.defaultBlockState());
        for (int i = 0; i < size; i++) {
            for (BlockPos pos : List.of(
                    corner.offset(i, 0, 0), corner.offset(i, 0, size - 1), corner.offset(0, 0, i), corner.offset(size - 1, 0, i))) {
                level.setBlock(pos, Blocks.OAK_FENCE.defaultBlockState(), Block.UPDATE_ALL);
            }
        }
        List<EntityType<? extends Mob>> kinds =
                List.of(EntityType.COW, EntityType.SHEEP, EntityType.PIG, EntityType.CHICKEN);
        for (int i = 0; i < 100; i++) {
            Mob animal = kinds.get(i % kinds.size()).create(level);
            animal.moveTo(
                    corner.getX() + 2.5 + random.nextInt(size - 4), corner.getY(), corner.getZ() + 2.5 + random.nextInt(size - 4));
            animal.setPersistenceRequired();
            animal.addTag(OURS);
            level.addFreshEntity(animal);
        }
    }

    private void buildField(BlockPos corner, RandomSource random) {
        int size = 9;
        flatten(corner, size, Blocks.FARMLAND.defaultBlockState().setValue(FarmBlock.MOISTURE, FarmBlock.MAX_MOISTURE));
        BlockPos middle = corner.offset(4, 0, 4);
        for (BlockPos pos : BlockPos.betweenClosed(corner, corner.offset(size - 1, 0, size - 1))) {
            if (!pos.equals(middle)) {
                level.setBlock(pos, Blocks.WHEAT.defaultBlockState().setValue(CropBlock.AGE, random.nextInt(6)), FLAGS);
            }
        }
        set(middle.below(), Blocks.WATER);
    }

    private void buildPond(BlockPos corner) {
        flatten(corner, 9, Blocks.STONE.defaultBlockState());
        for (BlockPos pos : BlockPos.betweenClosed(corner.offset(1, -1, 1), corner.offset(7, -1, 7))) {
            set(pos, Blocks.WATER);
        }
    }

    private void buildWorkshop(BlockPos corner) {
        flatten(corner, 10, Blocks.STONE_BRICKS.defaultBlockState());
        for (BlockPos pos : BlockPos.betweenClosed(corner, corner.offset(9, 4, 0))) {
            set(pos, Blocks.STONE_BRICKS);
        }
        for (int i = 0; i < 20; i++) {
            BlockPos pos = corner.offset(i % 10, 0, 3 + i / 10 * 3);
            set(pos, i % 5 == 0 ? Blocks.BLAST_FURNACE : Blocks.FURNACE);
            workshops.add(pos);
        }
    }

    /** All in one chunk with machines of other mods, and otherwise half of them. */
    private void buildFactory(BlockPos site) {
        boolean others = ModList.get().isLoaded("ironfurnaces");
        ChunkPos chunk = new ChunkPos(site.offset(-60, 0, 0));
        for (int i = 0; i < 500; i++) {
            int place = others || i < 250 ? i : i - 250;
            int west = others || i < 250 ? 0 : 16 * (1 + i % 4);
            BlockPos pos = new BlockPos(
                    chunk.getMinBlockX() - west + place % 8 * 2,
                    site.getY() + 2 + place / 64 * 3,
                    chunk.getMinBlockZ() + place / 8 % 8 * 2);
            set(pos.below(), Blocks.STONE);
            set(pos, others
                    ? BuiltInRegistries.BLOCK.get(ResourceLocation.parse(MACHINES.get(i % MACHINES.size())))
                    : i % 5 == 0 ? Blocks.BLAST_FURNACE : Blocks.FURNACE);
            factory.add(pos);
        }
    }

    /** Of 504 sources each, high above the ground. From 512 on, water is endless. */
    private void buildLargePonds(BlockPos site) {
        List<ChunkPos> chunks = ChunkPos.rangeClosed(new ChunkPos(site), 3).toList();
        for (int i = 0; i < 50; i++) {
            BlockPos corner = chunks.get(i % chunks.size()).getBlockAt(0, 180 + i / chunks.size() * 10, 0);
            for (BlockPos pos : BlockPos.betweenClosed(corner.offset(0, -3, 0), corner.offset(15, 0, 15))) {
                set(pos, Blocks.STONE);
            }
            for (BlockPos pos : BlockPos.betweenClosed(corner.offset(1, -2, 1), corner.offset(14, 0, 12))) {
                set(pos, Blocks.WATER);
            }
            ponds.add(corner);
        }
    }

    /** Four blocks wide, 120 long, and one down after seven. */
    private void buildStream(BlockPos from) {
        for (int z = -1; z < 120; z++) {
            for (int x = -1; x <= 4; x++) {
                BlockPos pos = from.offset(x, z < 0 ? 0 : -(z / 7), z);
                set(pos.below(), Blocks.STONE);
                set(pos.below(2), Blocks.STONE);
                if (x < 0 || x > 3 || z < 0) {
                    set(pos, Blocks.STONE);
                } else {
                    stream.add(pos);
                }
            }
        }
        for (int x = 0; x < 4; x++) {
            level.setBlock(from.offset(x, 0, 0), Blocks.WATER.defaultBlockState(), Block.UPDATE_ALL);
        }
    }

    // Players

    private void join(int number, BlockPos pos) {
        GameProfile profile = new GameProfile(new UUID(5, number), OURS + number);
        Connection network = new Connection(PacketFlow.SERVERBOUND);
        channels.add(new EmbeddedChannel(network));
        NetworkRegistry.configureMockConnection(network);
        // Without a word from a client, the game would only send it the chunks that are right beside it.
        ClientInformation client = new ClientInformation(
                "en_us", VIEW_DISTANCE, ChatVisiblity.FULL, true, 0, HumanoidArm.RIGHT, false, false);
        CommonListenerCookie cookie = new CommonListenerCookie(profile, 0, client, false);
        ServerPlayer player = new ServerPlayer(server, level, profile, client) {
            @Override
            public void sendSystemMessage(Component message, boolean overlay) {}
        };
        player.setPos(pos.getBottomCenter());
        server.getPlayerList().placeNewPlayer(network, player, cookie);
        player.setGameMode(GameType.SURVIVAL);
        player.setInvulnerable(true);
        player.connection.teleport(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, 0, 0);
        players.add(player);
    }

    /** What a client would do. */
    void tickPlayers() {
        for (ServerPlayer player : players) {
            player.connection.chunkSender.onChunkBatchReceivedByClient(64f);
            player.doTick();
        }
    }

    /** Nobody reads the messages, and nobody dies or starves. */
    void afterTick() {
        channels.forEach(EmbeddedChannel::releaseOutbound);
        for (ServerPlayer player : players) {
            player.setHealth(player.getMaxHealth());
            player.getFoodData().setFoodLevel(20);
        }
    }

    /** Every second player flies to the east, high above everything. The others stay at home. */
    void travel(int tick) {
        for (int i = 0; i < PLAYERS; i += 2) {
            BlockPos site = sites.get(i);
            ServerPlayer player = players.get(i);
            player.setNoGravity(true);
            player.absMoveTo(site.getX() + SPEED * tick, 220, site.getZ() + 0.5, -90, 0);
            // As when a client says that it has moved. Otherwise the chunks around the old place would stay loaded.
            level.getChunkSource().move(player);
        }
    }

    /** Whether everything is there that the players can see. The game only needs the chunks at the edge for light. */
    boolean seesEverything() {
        boolean[] all = {true};
        for (ServerPlayer player : players) {
            player.getChunkTrackingView()
                    .forEach(pos -> all[0] &= level.getChunkSource().getChunkNow(pos.x, pos.z) != null);
        }
        return all[0];
    }

    void goHome() {
        for (int i = 0; i < PLAYERS; i++) {
            BlockPos site = sites.get(i);
            players.get(i).setNoGravity(false);
            players.get(i).teleportTo(level, site.getX() + 0.5, site.getY(), site.getZ() + 0.5, Set.of(), 0, 0);
            level.getChunkSource().move(players.get(i));
        }
    }

    // What happens

    void run(String command) {
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), command);
    }

    /** Animals that the world has made itself are never the same twice. */
    void keepOnlyOurAnimals() {
        List<Entity> others = new ArrayList<>();
        level.getAllEntities().forEach(entity -> {
            if (!(entity instanceof ServerPlayer) && !entity.getTags().contains(OURS)) {
                others.add(entity);
            }
        });
        others.forEach(Entity::discard);
    }

    void lightWorkshops() {
        light(workshops);
    }

    void lightFactory() {
        light(factory);
    }

    private void light(List<BlockPos> machines) {
        for (BlockPos pos : machines) {
            if (level.getBlockEntity(pos) instanceof Container furnace && furnace.getContainerSize() >= 3) {
                furnace.setItem(0, new ItemStack(Items.RAW_IRON, 64));
                furnace.setItem(1, new ItemStack(Items.COAL_BLOCK, 64));
                furnace.setItem(2, ItemStack.EMPTY);
                continue;
            }
            var items = level.getCapability(Capabilities.ItemHandler.BLOCK, pos, null);
            for (int slot = 0; items != null && slot < items.getSlots(); slot++) {
                items.insertItem(slot, new ItemStack(Items.COAL_BLOCK, 64), false);
            }
        }
    }

    void emptyFactory() {
        for (BlockPos pos : factory) {
            if (level.getBlockEntity(pos) instanceof Container container) {
                container.clearContent();
            }
        }
    }

    /** Roofs above the fields and the pen, and below them 20 heaters for each player. Without both again if they are air. */
    List<BlockPos> setGreenhouses(Block roof, Block heater) {
        for (BlockPos site : sites) {
            BlockPos.betweenClosed(site.offset(-30, 4, 6), site.offset(-11, 4, 25)).forEach(pos -> set(pos, roof));
            BlockPos.betweenClosed(site.offset(6, 4, 6), site.offset(29, 4, 29)).forEach(pos -> set(pos, roof));
        }
        heaters.forEach(pos -> set(pos, heater));
        return heaters;
    }

    /** Above everything else, 300 for each player, with 5 x 5 x 3 blocks of air. The heater is in the middle of the floor. */
    List<BlockPos> setHuts(boolean there) {
        for (BlockPos hut : huts) {
            for (BlockPos pos : BlockPos.betweenClosed(hut.offset(-3, -1, -3), hut.offset(3, 3, 3))) {
                boolean air = Math.abs(pos.getX() - hut.getX()) < 3
                        && Math.abs(pos.getZ() - hut.getZ()) < 3
                        && pos.getY() >= hut.getY()
                        && pos.getY() < hut.getY() + 3;
                set(pos, there && !air ? Blocks.STONE_BRICKS : Blocks.AIR);
            }
            set(hut, there ? Blocks.IRON_BLOCK : Blocks.AIR);
        }
        return huts;
    }

    /** High above each player a square with snow, a bell, a fire, 10 dogs and 20 villagers. */
    void setEvening(boolean there) {
        List<Entity> old = new ArrayList<>();
        level.getAllEntities().forEach(entity -> {
            if (entity.getTags().contains(EVENING)) {
                old.add(entity);
            }
        });
        old.forEach(Entity::discard);
        for (BlockPos site : sites) {
            BlockPos corner = site.offset(-9, 50, -9);
            BlockPos.betweenClosed(corner.offset(0, -1, 0), corner.offset(17, -1, 17)).forEach(pos -> set(pos, there ? Blocks.SNOW_BLOCK : Blocks.AIR));
            BlockPos bell = corner.offset(3, 0, 3);
            set(bell, there ? Blocks.BELL : Blocks.AIR);
            set(corner.offset(10, 0, 10), there ? Blocks.CAMPFIRE : Blocks.AIR);
            for (int i = 0; there && i < 30; i++) {
                Mob mob = (i < 10 ? EntityType.WOLF : EntityType.VILLAGER).create(level);
                mob.moveTo(corner.offset(2 + i % 6 * 2, 0, 5 + i / 6 * 2).getBottomCenter());
                mob.setPersistenceRequired();
                mob.addTag(OURS);
                mob.addTag(EVENING);
                if (mob instanceof Villager villager) {
                    villager.getBrain().setMemory(MemoryModuleType.MEETING_POINT, GlobalPos.of(level.dimension(), bell));
                }
                level.addFreshEntity(mob);
            }
        }
    }

    /** From when they meet at the bell until shortly before they go to bed, and then again. */
    void keepEvening() {
        long time = level.getDayTime() % 24_000;
        if (time < 10_000 || time > 11_900) {
            level.setDayTime(level.getDayTime() - time + 10_000);
        }
    }

    /** In the places of the huts, but without them, so that they see the sky. */
    void setStations(Block station) {
        CompoundTag old = new CompoundTag();
        old.putLong("watching_since", level.getGameTime() - 100 * 24_000);
        for (BlockPos hut : huts) {
            set(hut, station);
            if (station.getStateDefinition().getProperty("barometer") instanceof BooleanProperty barometer) {
                level.setBlock(hut, station.defaultBlockState().setValue(barometer, true), FLAGS);
                level.getBlockEntity(hut).loadWithComponents(old, level.registryAccess());
            }
        }
    }

    /** Each player opens or closes a wall once per second. */
    void changeHuts(int tick) {
        if (tick % 2 == 0) {
            BlockPos wall = huts.get(tick / 2 * 7 % huts.size()).offset(3, 1, 0);
            boolean open = level.getBlockState(wall).isAir();
            level.setBlockAndUpdate(wall, (open ? Blocks.STONE_BRICKS : Blocks.AIR).defaultBlockState());
        }
    }

    /** Four buckets per second from each pond, and somebody who asks for its water in every tick. */
    void useLargePonds(int tick) {
        for (BlockPos corner : ponds) {
            int place = tick / 5;
            BlockPos pos = corner.offset(1 + place % 7 * 2, 0, 1 + place / 7 % 6 * 2);
            if (tick % 5 == 0 && level.getFluidState(pos).isSource()) {
                level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
            } else {
                EventHooks.canCreateFluidSource(level, pos, level.getBlockState(pos));
            }
        }
    }

    private static long count(ServerLevel level, List<BlockPos> places, Predicate<BlockState> wanted) {
        return places.stream().filter(pos -> wanted.test(level.getBlockState(pos))).count();
    }

    /** To see that a situation is what it says. */
    String describe() {
        int columns = 0;
        int snow = 0;
        int ice = 0;
        for (BlockPos site : sites) {
            for (int x = -60; x <= 60; x += 3) {
                for (int z = -60; z <= 60; z += 3) {
                    BlockState top = level.getBlockState(
                            level.getHeightmapPos(Heightmap.Types.WORLD_SURFACE, site.offset(x, 0, z)).below());
                    columns++;
                    snow += top.is(Blocks.SNOW) ? 1 : 0;
                    ice += top.is(Blocks.ICE) ? 1 : 0;
                }
            }
        }
        Predicate<BlockState> isLit = state ->
                state.hasProperty(BlockStateProperties.LIT) && state.getValue(BlockStateProperties.LIT);
        return "rain " + level.getRainLevel(1) + ", snow on " + snow * 100 / columns + "% and ice on " + ice * 100 / columns
                + "% of the ground, " + count(level, workshops, isLit) + " furnaces and " + count(level, factory, isLit)
                + " of the factory burn, stream: " + count(level, stream, state -> !state.getFluidState().isEmpty())
                + " water and " + count(level, stream, state -> state.is(Blocks.PACKED_ICE)) + " ice, "
                + level.getChunkSource().getLoadedChunksCount() + " chunks";
    }
}
