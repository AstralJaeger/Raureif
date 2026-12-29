package io.github.astraljaeger.raureif.hitze.platform;

import io.github.astraljaeger.raureif.hitze.domain.PlayerExposure;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.attachment.IAttachmentHolder;
import net.neoforged.neoforge.attachment.IAttachmentSerializer;

/**
 * Stores the exposure in the player. It follows a player through the End, but not over a death: who respawns has none, and
 * gets the first minutes without exposure again.
 */
final class ExposureData {
    static final AttachmentType<PlayerExposure> TYPE = AttachmentType.builder(() -> new PlayerExposure())
            .serialize(new Serializer())
            .copyHandler((exposure, holder, provider) -> exposure.copy())
            .build();
    static final String NAME = "exposure";

    private static final int VERSION = 1;
    private static final String VERSION_KEY = "version";
    private static final String VALUE_KEY = "value";
    private static final String PROTECTED_KEY = "protectedTicks";

    private ExposureData() {}

    private static final class Serializer implements IAttachmentSerializer<CompoundTag, PlayerExposure> {
        /** Data from a later version means nothing here, so the player starts again. */
        @Override
        public PlayerExposure read(IAttachmentHolder holder, CompoundTag tag, HolderLookup.Provider provider) {
            return tag.getInt(VERSION_KEY) == VERSION
                    ? new PlayerExposure(tag.getFloat(VALUE_KEY), tag.getInt(PROTECTED_KEY))
                    : new PlayerExposure();
        }

        @Override
        public CompoundTag write(PlayerExposure exposure, HolderLookup.Provider provider) {
            CompoundTag tag = new CompoundTag();
            tag.putInt(VERSION_KEY, VERSION);
            tag.putFloat(VALUE_KEY, exposure.value());
            tag.putInt(PROTECTED_KEY, exposure.protectedTicks());
            return tag;
        }
    }
}
