package io.github.astraljaeger.raureif.bruecke.create.platform;

import com.simibubi.create.content.contraptions.AbstractContraptionEntity;
import com.simibubi.create.content.contraptions.Contraption;
import io.github.astraljaeger.raureif.hitze.api.SurroundingsEvent;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate.StructureBlockInfo;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/** The only class that names classes of Create. Must only be touched inside of the guard. Only on the server thread. */
final class Contraptions {
    /**
     * All that are loaded, and some that are gone. The game finds an entity only close to its position, which can be far away
     * from the other end of a contraption.
     */
    private static final Map<Level, Set<AbstractContraptionEntity>> LOADED = new WeakHashMap<>();

    private static final Map<Contraption, HotBlocks> HOT = new WeakHashMap<>();

    /** Blocks from the feet of somebody who sits up to the seat, as for Hitze. */
    private static final double SITTING = 0.5;

    private Contraptions() {}

    static void onJoin(Entity entity) {
        if (entity instanceof AbstractContraptionEntity contraption) {
            LOADED.computeIfAbsent(entity.level(), level -> Collections.newSetFromMap(new WeakHashMap<>()))
                    .add(contraption);
        }
    }

    static void addTo(SurroundingsEvent event) {
        LivingEntity entity = event.getEntity();
        Set<AbstractContraptionEntity> loaded = LOADED.get(entity.level());
        if (loaded == null || loaded.isEmpty()) {
            return;
        }
        List<MovingBlocks> all = new ArrayList<>();
        for (Iterator<AbstractContraptionEntity> each = loaded.iterator(); each.hasNext(); ) {
            AbstractContraptionEntity contraption = each.next();
            if (contraption.isRemoved()) {
                each.remove();
            } else if (contraption.getContraption() != null && contraption.getContraption().bounds != null) {
                all.add(new Moving(contraption, contraption.getContraption()));
            }
        }
        // The feet of somebody who sits are in the block below, and the seat is no roof.
        Vec3 feet = entity.isPassenger() ? entity.position().add(0, SITTING, 0) : entity.position();
        Level level = entity.level();
        Aboard aboard = Aboard.look(
                all,
                feet,
                isSeated(entity),
                lag(entity),
                pos -> level.isLoaded(pos) && Heightmap.Types.OCEAN_FLOOR.isOpaque().test(level.getBlockState(pos)),
                level.getGameTime());
        if (aboard.roof()) {
            event.addRoof();
        }
        if (aboard.heat()) {
            event.addHeatSource();
        }
    }

    static AABB box(AbstractContraptionEntity contraption) {
        return MovingBlocks.boxAround(contraption.getAnchorVec().add(0.5, 0.5, 0.5), contraption.getContraption().bounds);
    }

    private static boolean isSeated(Entity entity) {
        for (Entity vehicle = entity.getVehicle(); vehicle != null; vehicle = vehicle.getVehicle()) {
            if (vehicle instanceof AbstractContraptionEntity) {
                return true;
            }
        }
        return false;
    }

    /**
     * Ticks by which the server may know a place too late. The client of a standing player moves together with the contraption
     * that it sees, and tells the server afterwards. The server itself moves everybody else.
     */
    private static int lag(LivingEntity entity) {
        return entity instanceof ServerPlayer player && player.connection != null
                ? Aboard.lag(player.connection.latency())
                : 0;
    }

    private record Moving(AbstractContraptionEntity entity, Contraption contraption) implements MovingBlocks {
        @Override
        @Nullable
        public BlockState at(BlockPos local) {
            StructureBlockInfo block = contraption.getBlocks().get(local);
            return block == null ? null : block.state();
        }

        @Override
        public Set<BlockPos> positions() {
            return contraption.getBlocks().keySet();
        }

        @Override
        public boolean isHidden(BlockPos local) {
            return contraption.isHiddenInPortal(local);
        }

        @Override
        public Vec3 toLocal(Vec3 world) {
            return entity.toLocalVector(world, 1);
        }

        @Override
        public Vec3 motionAt(Vec3 world) {
            return entity.getContactPointMotion(world);
        }

        @Override
        public AABB box() {
            return Contraptions.box(entity);
        }

        @Override
        public HotBlocks hot() {
            return HOT.computeIfAbsent(contraption, key -> new HotBlocks());
        }
    }
}
