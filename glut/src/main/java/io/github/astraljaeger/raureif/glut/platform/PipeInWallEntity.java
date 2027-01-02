package io.github.astraljaeger.raureif.glut.platform;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.client.model.data.ModelProperty;

/** Only remembers what the pipe is hidden in. It never ticks. */
final class PipeInWallEntity extends BlockEntity {
    /** NeoForge has this class on servers too, where nobody asks for it. */
    static final ModelProperty<BlockState> WALL = new ModelProperty<>();

    private BlockState wall = Blocks.AIR.defaultBlockState();

    PipeInWallEntity(BlockPos pos, BlockState state) {
        super(GlutMod.PIPE_IN_WALL_ENTITY.get(), pos, state);
    }

    BlockState wall() {
        return wall;
    }

    void setWall(BlockState next) {
        wall = next;
        setChanged();
        getLevel().sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.put("wall", NbtUtils.writeBlockState(wall));
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        wall = NbtUtils.readBlockState(registries.lookupOrThrow(Registries.BLOCK), tag.getCompound("wall"));
    }

    // For clients, which draw it

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return saveCustomOnly(registries);
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public void onDataPacket(Connection connection, ClientboundBlockEntityDataPacket packet, HolderLookup.Provider registries) {
        super.onDataPacket(connection, packet, registries);
        requestModelDataUpdate();
        getLevel().sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
    }

    @Override
    public ModelData getModelData() {
        return ModelData.of(WALL, wall);
    }
}
