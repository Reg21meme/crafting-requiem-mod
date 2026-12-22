package com.reg21meme.jojo.stand.madeinheaven;

import net.minecraft.network.protocol.game.ClientboundGameEventPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.players.PlayerList;
import net.minecraft.util.RandomSource;
import net.minecraft.util.valueproviders.IntProvider;
import net.minecraft.util.valueproviders.UniformInt;
import net.minecraft.world.level.storage.ServerLevelData;

/**
 * The weather racing with time (the user's ask: during Accelerated World and Universe Reset rain, snow and thunder come
 * and go; Universe Reset's reset always leaves clear skies).
 *
 * <p>An instance is a copy of the weather's timers, run exactly like vanilla's ({@code ServerLevel.advanceWeatherCycle}:
 * a clear spell, then rain and thunder each switching on and off after random lengths), but {@link #advance} can run
 * many ticks of it at once. Accelerated World runs its own copy for its local sky (the real weather never changes);
 * Universe Reset runs the real one, then {@link #applyTo} puts it back.
 */
public final class RacingWeather {
    /** Vanilla's thunder delay ({@code ServerLevel.THUNDER_DELAY}, private; the same as its rain delay). */
    private static final IntProvider THUNDER_DELAY = UniformInt.of(12000, 180000);
    /** How fast rain and thunder fade in and out at most while the real weather races: a share a tick (half a second). */
    private static final float FAST_FADE = 0.1f;
    /** Vanilla's own fade, a share a tick (5 s). */
    private static final float FADE = 0.01f;

    private int clearTime;
    private int rainTime;
    private int thunderTime;
    private boolean raining;
    private boolean thundering;

    private RacingWeather() {}

    /** A copy of a level's weather timers. */
    public static RacingWeather of(ServerLevelData data) {
        RacingWeather weather = new RacingWeather();
        weather.clearTime = data.getClearWeatherTime();
        weather.rainTime = data.getRainTime();
        weather.thunderTime = data.getThunderTime();
        weather.raining = data.isRaining();
        weather.thundering = data.isThundering();
        return weather;
    }

    /** Whether a level has weather at all (vanilla's test: the Nether and the End have none). */
    public static boolean hasWeather(ServerLevel level) {
        return level.dimensionType().hasSkyLight();
    }

    public boolean raining() {
        return raining;
    }

    public boolean thundering() {
        return thundering;
    }

    /** Runs the timers on by this many ticks, as vanilla would one tick at a time (long stretches in one go). */
    public void advance(RandomSource random, long ticks) {
        while (ticks > 0) {
            if (clearTime > 0 && !raining && !thundering) {
                // a clear spell (/weather clear): it holds both off and leaves both timers at 1, as vanilla does
                long run = Math.min(ticks, clearTime);
                clearTime -= (int) run;
                rainTime = 1;
                thunderTime = 1;
                ticks -= run;
            } else if (clearTime == 0 && rainTime > 1 && thunderTime > 1) {
                // both counting down, nothing switching until the nearer one ends
                long run = Math.min(ticks, Math.min(rainTime, thunderTime) - 1);
                rainTime -= (int) run;
                thunderTime -= (int) run;
                ticks -= run;
            } else {
                step(random);
                ticks--;
            }
        }
    }

    /** One tick of vanilla's weather timers ({@code ServerLevel.advanceWeatherCycle}). */
    private void step(RandomSource random) {
        if (clearTime > 0) {
            clearTime--;
            thunderTime = thundering ? 0 : 1;
            rainTime = raining ? 0 : 1;
            thundering = false;
            raining = false;
            return;
        }
        if (thunderTime > 0) {
            if (--thunderTime == 0) {
                thundering = !thundering;
            }
        } else {
            thunderTime = thundering ? ServerLevel.THUNDER_DURATION.sample(random) : THUNDER_DELAY.sample(random);
        }
        if (rainTime > 0) {
            if (--rainTime == 0) {
                raining = !raining;
            }
        } else {
            rainTime = raining ? ServerLevel.RAIN_DURATION.sample(random) : ServerLevel.RAIN_DELAY.sample(random);
        }
    }

    /** Puts these timers back into the level's weather. */
    public void applyTo(ServerLevelData data) {
        data.setClearWeatherTime(clearTime);
        data.setRainTime(rainTime);
        data.setThunderTime(thunderTime);
        data.setRaining(raining);
        data.setThundering(thundering);
    }

    /**
     * While the real weather races at {@code dayTicksPerTick}, its rain and thunder fade in and out faster too
     * ({@code FADE} times that, at most {@link #FAST_FADE}), or a shower would be over before it showed. On top of
     * vanilla's own fade, which already ran this tick; synced to the players in that level, as vanilla does.
     */
    public static void hurryFade(ServerLevel level, float dayTicksPerTick) {
        float extra = Math.min(FAST_FADE, FADE * dayTicksPerTick) - FADE;
        if (extra <= 0f || !hasWeather(level)) {
            return;
        }
        boolean wasRaining = level.isRaining();
        float rain = toward(level.rainLevel, level.getLevelData().isRaining(), extra);
        float thunder = toward(level.thunderLevel, level.getLevelData().isThundering(), extra);
        boolean rainChanged = rain != level.rainLevel;
        boolean thunderChanged = thunder != level.thunderLevel;
        level.rainLevel = rain;
        level.thunderLevel = thunder;
        sync(level, wasRaining, rainChanged, thunderChanged);
    }

    /**
     * Clear skies at once, everywhere (Universe Reset's reset: no rain, snow or thunder), with a fresh clear spell ahead
     * of vanilla's own random length, as after any rain.
     */
    public static void clearSkies(MinecraftServer server) {
        ServerLevelData data = server.getWorldData().overworldData();
        RandomSource random = server.overworld().getRandom();
        data.setClearWeatherTime(0);
        data.setRaining(false);
        data.setThundering(false);
        data.setRainTime(ServerLevel.RAIN_DELAY.sample(random));
        data.setThunderTime(THUNDER_DELAY.sample(random));
        for (ServerLevel level : server.getAllLevels()) {
            if (hasWeather(level)) {
                boolean wasRaining = level.isRaining();
                level.setRainLevel(0f);
                level.setThunderLevel(0f);
                sync(level, wasRaining, true, true);
            }
        }
    }

    private static float toward(float level, boolean on, float step) {
        return on ? Math.min(1f, level + step) : Math.max(0f, level - step);
    }

    /** Tells the players in the level, the way vanilla does: rain starting or stopping, then the levels. */
    private static void sync(ServerLevel level, boolean wasRaining, boolean rainChanged, boolean thunderChanged) {
        PlayerList players = level.getServer().getPlayerList();
        boolean flipped = wasRaining != level.isRaining();
        if (flipped) {
            players.broadcastAll(new ClientboundGameEventPacket(
                    wasRaining ? ClientboundGameEventPacket.STOP_RAINING : ClientboundGameEventPacket.START_RAINING, 0f), level.dimension());
        }
        if (flipped || rainChanged) {
            players.broadcastAll(new ClientboundGameEventPacket(ClientboundGameEventPacket.RAIN_LEVEL_CHANGE, level.rainLevel), level.dimension());
        }
        if (flipped || thunderChanged) {
            players.broadcastAll(new ClientboundGameEventPacket(ClientboundGameEventPacket.THUNDER_LEVEL_CHANGE, level.thunderLevel), level.dimension());
        }
    }
}
