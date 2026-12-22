package com.reg21meme.jojo.client.mixin;

import com.reg21meme.jojo.client.AcceleratedSkyClient;
import net.minecraft.client.multiplayer.ClientLevel;
import org.spongepowered.asm.mixin.Mixin;

/**
 * Accelerated World's racing sky: the client level's {@code dayTime()} (what the sky, the stars, the moon's phase and the
 * daylight are drawn from, through {@code getTimeOfDay}) is the real day time plus {@link AcceleratedSkyClient#offset}
 * (and, while a Universe Reset races the real day, {@link AcceleratedSkyClient#raceLead}, so the sun moves smoothly
 * between ticks).
 *
 * <p>An override added to {@code ClientLevel} (it only inherits {@code LevelAccessor}'s default), so the real day time
 * itself is untouched: {@code ClientLevel.tickTime} reads and advances its level data's own, which this doesn't change.
 */
@Mixin(ClientLevel.class)
abstract class ClientLevelMixin {
    public long dayTime() {
        ClientLevel level = (ClientLevel) (Object) this;
        return level.getLevelData().getDayTime() + AcceleratedSkyClient.offset() + AcceleratedSkyClient.raceLead(level);
    }
}
