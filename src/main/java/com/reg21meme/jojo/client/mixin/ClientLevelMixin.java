package com.reg21meme.jojo.client.mixin;

import com.reg21meme.jojo.client.AcceleratedSkyClient;
import com.reg21meme.jojo.client.RainfallClient;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import org.spongepowered.asm.mixin.Mixin;

/**
 * Accelerated World's racing sky: the client level's {@code dayTime()} (what the sky, the stars, the moon's phase and the
 * daylight are drawn from, through {@code getTimeOfDay}) is the real day time plus {@link AcceleratedSkyClient#offset}
 * (and, while a Universe Reset races the real day, {@link AcceleratedSkyClient#raceLead}, so the sun moves smoothly
 * between ticks).
 *
 * <p>An override added to {@code ClientLevel} (it only inherits {@code LevelAccessor}'s default), so the real day time
 * itself is untouched: {@code ClientLevel.tickTime} reads and advances its level data's own, which this doesn't change.
 *
 * <p>Its weather too: {@code getRainLevel} and {@code getThunderLevel} (overrides of {@code Level}'s; everything that
 * draws rain, snow, the sky's darkening and thunder asks them) give the racing sky's own weather while it has one
 * ({@link AcceleratedSkyClient#rainLevel}); the real levels, which the server's weather packets set, are left alone. Near
 * a Wonder of U's Rainfall the rain level rises to its rain ({@link RainfallClient#rainLevel}).
 */
@Mixin(ClientLevel.class)
abstract class ClientLevelMixin {
    public long dayTime() {
        ClientLevel level = (ClientLevel) (Object) this;
        return level.getLevelData().getDayTime() + AcceleratedSkyClient.offset() + AcceleratedSkyClient.raceLead(level);
    }

    public float getRainLevel(float delta) {
        ClientLevel level = (ClientLevel) (Object) this;
        return RainfallClient.rainLevel(delta,
                AcceleratedSkyClient.rainLevel(delta, Mth.lerp(delta, level.oRainLevel, level.rainLevel)));
    }

    public float getThunderLevel(float delta) {
        ClientLevel level = (ClientLevel) (Object) this;
        return AcceleratedSkyClient.thunderLevel(delta, Mth.lerp(delta, level.oThunderLevel, level.thunderLevel))
                * level.getRainLevel(delta);
    }
}
