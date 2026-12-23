package com.reg21meme.jojo.client;

import com.reg21meme.jojo.CraftingRequiem;
import com.reg21meme.jojo.network.AcceleratedSkyPayload;
import com.reg21meme.jojo.stand.madeinheaven.UniverseReset;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameRules;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/**
 * Accelerated World's racing sky, for a player near its user (the server says when, {@link AcceleratedSkyPayload}):
 * the sun and moon race round, the stars, the sky's colour and the daylight with them (a day every 2 s by default), and
 * the clouds drift with the drawn time (601x by default: the same multiplier, the user's ask; they cross the sky about
 * as fast as the sun does). Only what this client draws: {@code client/mixin/ClientLevelMixin} adds {@link #offset} to
 * the client level's {@code dayTime()}, {@code client/mixin/LevelRendererMixin} {@link #cloudOffset} to where the
 * clouds are drawn from; the real time (and the server's) never changes. The clouds are this client's own anyway (each
 * draws them from its own tick count), so they never go back: they slow down with the sky and stay where they got to.
 *
 * <p>When it stops, the sky doesn't jump back: it keeps going, slowing down, on to the next whole day past where it was,
 * so it lands on the real time of day; then the offset is dropped (the moon's phase is back to the real one).
 *
 * <p>Its sky has a weather of its own (the user's ask: during Accelerated World the weather comes and goes): the server
 * races a copy of the real weather at the sky's speed and says when it rains and thunders; {@code ClientLevelMixin}
 * draws this client's rain and thunder from {@link #rainLevel}/{@link #thunderLevel}, which fade in and out over half a
 * second ({@link #WEATHER_FADE}), with distant thunder flashing and rumbling in a storm. When it is over they fade back
 * to the real weather. The real weather (the server's, everyone else's) never changes.
 *
 * <p>Universe Reset races the real time instead (NeoForge's day speed, which the client follows). Vanilla draws the
 * sky from whole ticks, so at hundreds of day ticks per tick the sun would jump; {@link #raceLead} carries it on
 * between ticks. The clouds drift with that real race too, the same way as with Accelerated World's.
 */
@EventBusSubscriber(modid = CraftingRequiem.MODID, value = Dist.CLIENT)
public final class AcceleratedSkyClient {
    private static final double DAY = 24000;
    /** Once stopped, the sky slows down toward the real time: it covers this share of what is left each tick... */
    private static final double SETTLE = 0.12;
    /** ...plus this much, so it gets there. Day ticks per tick. */
    private static final double SETTLE_MIN = 4;
    /** How far the clouds drift for each tick of time (blocks: {@code LevelRenderer.renderClouds}). */
    private static final double CLOUD_DRIFT = 0.03;
    /** The clouds' pattern repeats every 2048 cells of 12 blocks, so their offset is kept under that. */
    private static final double CLOUD_WRAP = 2048 * 12;
    /** How fast the sky's own rain and thunder fade in and out: a share a tick (half a second; vanilla's takes 5 s). */
    private static final float WEATHER_FADE = 0.1f;
    /** In its storm, one tick in this many a distant lightning flash and thunder (about every 1.5 s). */
    private static final int THUNDER_EVERY = 30;

    /** Day ticks per tick while it races; 0 when it doesn't (it may still be settling). */
    private static double speed;
    /** The fastest the sky went this time, so it doesn't speed up as it settles. */
    private static double lastSpeed;
    /** How far the drawn sky is ahead of the real time, in day ticks, this tick and the last. */
    private static double offset;
    private static double offsetO;
    /** How far (blocks) the clouds have been pushed on, this tick and the last. */
    private static double cloudOffset;
    private static double cloudOffsetO;
    /** Whether this client draws the sky's own weather (it races, or is fading back to the real one). */
    private static boolean ownWeather;
    /** What the sky's own weather is heading for while it races. */
    private static boolean wantRain;
    private static boolean wantThunder;
    /** Its rain and thunder levels (0..1), this tick and the last. */
    private static float rain;
    private static float rainO;
    private static float thunder;
    private static float thunderO;

    private AcceleratedSkyClient() {}

    public static void onPayload(AcceleratedSkyPayload payload) {
        speed = Math.max(0, payload.dayTicksPerTick());
        if (speed > 0) {
            lastSpeed = speed;
            ClientLevel level = Minecraft.getInstance().level;
            if (!ownWeather && level != null) { // from the real weather as it is, so nothing jumps
                rain = rainO = level.rainLevel;
                thunder = thunderO = level.thunderLevel;
                ownWeather = true;
            }
            wantRain = payload.raining();
            wantThunder = payload.thundering();
        }
    }

    /** The rain level this client draws ({@code real}: the level's own); the sky's own while it has one. */
    public static float rainLevel(float partialTick, float real) {
        return ownWeather ? Mth.lerp(partialTick, rainO, rain) : real;
    }

    /** The thunder level this client draws, before the rain's share ({@code real}: the level's own). */
    public static float thunderLevel(float partialTick, float real) {
        return ownWeather ? Mth.lerp(partialTick, thunderO, thunder) : real;
    }

    /** How far the clouds are pushed on past where they would be (blocks along their drift, between ticks too). */
    public static double cloudOffset() {
        if (cloudOffset == 0 && cloudOffsetO == 0) {
            return 0;
        }
        float partialTick = Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false);
        return cloudOffsetO + (cloudOffset - cloudOffsetO) * partialTick;
    }

    /**
     * While the real day runs faster than one day tick per tick (a Universe Reset; NeoForge's day speed), how far it has
     * got since the last tick, so the sun moves smoothly between ticks; else 0.
     */
    public static long raceLead(ClientLevel level) {
        float perTick = racingDayTimePerTick(level);
        if (perTick <= 0f) {
            return 0;
        }
        return (long) Math.floor(perTick * Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false));
    }

    /**
     * The level's day speed if its real day races (more than 1 day tick per tick, with the daylight cycle on, or during
     * a Universe Reset, which moves the clock on itself when the cycle is off), else 0.
     */
    private static float racingDayTimePerTick(ClientLevel level) {
        float perTick = level.getDayTimePerTick();
        boolean moving = level.getLevelData().getGameRules().getBoolean(GameRules.RULE_DAYLIGHT) || UniverseReset.runsOnClient();
        return perTick > 1f && moving ? perTick : 0f;
    }

    /**
     * The time of day this client's sky shows (day ticks, smooth between ticks): the real time, carried on between ticks
     * at its own speed, plus how far Accelerated World's sky is ahead of it. The racing clock's hands read it.
     */
    public static double clockTime(ClientLevel level, float partialTick) {
        return level.getLevelData().getDayTime() + realSpeed(level) * partialTick + Mth.lerp(partialTick, offsetO, offset);
    }

    /** How many day ticks a tick the sky this client draws moves now (the racing clock's hands blur with it). */
    public static double clockSpeed(ClientLevel level) {
        return realSpeed(level) + (offset - offsetO);
    }

    /** Whether this client's sky is ahead of the real time: racing, or gliding back after Accelerated World. */
    public static boolean skyAhead() {
        return speed > 0 || offset != 0;
    }

    /**
     * Day ticks a tick the real day moves on this client: its day speed (NeoForge's; below 0 it is vanilla's 1) while the
     * daylight cycle runs or a Universe Reset races it, else 0.
     */
    private static double realSpeed(ClientLevel level) {
        if (!level.getLevelData().getGameRules().getBoolean(GameRules.RULE_DAYLIGHT) && !UniverseReset.runsOnClient()) {
            return 0;
        }
        float perTick = level.getDayTimePerTick();
        return perTick < 0f ? 1 : perTick;
    }

    /** How far the drawn sky is ahead of the real time right now (day ticks, between ticks too). */
    public static long offset() {
        if (offset == 0 && offsetO == 0) {
            return 0;
        }
        float partialTick = Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false);
        return (long) Math.floor(offsetO + (offset - offsetO) * partialTick);
    }

    @SubscribeEvent
    static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.isPaused()) {
            return;
        }
        offsetO = offset;
        cloudOffsetO = cloudOffset;
        double step = 0; // how many day ticks the drawn sky runs ahead this tick
        boolean landed = false;
        if (speed > 0) {
            step = speed;
        } else if (offset != 0) {
            double left = Math.ceil(offset / DAY) * DAY - offset;
            step = Math.min(lastSpeed, left * SETTLE + SETTLE_MIN);
            if (step >= left) {
                step = left;
                landed = true;
            }
        }
        offset += step;
        cloudOffset += step * CLOUD_DRIFT; // the clouds drift with the drawn time, as they do with the real
        float racing = racingDayTimePerTick(mc.level); // the real day racing (a Universe Reset): them too
        if (racing > 0f) {
            cloudOffset += (racing - 1) * CLOUD_DRIFT;
        }
        if (landed) {
            offset = 0; // back on the real time: whole days on, so drop them
            offsetO = 0;
        } else if (offset >= DAY * 64) { // keep it small (the same sky, a few moon phases on)
            offset -= DAY * 64;
            offsetO -= DAY * 64;
        }
        if (cloudOffset >= CLOUD_WRAP) { // the same clouds, a whole pattern on
            cloudOffset -= CLOUD_WRAP;
            cloudOffsetO -= CLOUD_WRAP;
        }
        tickWeather(mc);
    }

    /** The sky's own rain and thunder fade toward what it wants, or once it is over back toward the real weather. */
    private static void tickWeather(Minecraft mc) {
        if (!ownWeather) {
            return;
        }
        rainO = rain;
        thunderO = thunder;
        boolean racing = speed > 0;
        float rainTarget = racing ? (wantRain ? 1f : 0f) : mc.level.rainLevel;
        float thunderTarget = racing ? (wantThunder ? 1f : 0f) : mc.level.thunderLevel;
        rain = toward(rain, rainTarget);
        thunder = toward(thunder, thunderTarget);
        if (!racing && rain == rainTarget && thunder == thunderTarget) {
            ownWeather = false; // back on the real weather
            return;
        }
        if (racing && thunder * rain > 0.9f && mc.player != null && mc.level.random.nextInt(THUNDER_EVERY) == 0) {
            distantThunder(mc, mc.player);
        }
    }

    private static float toward(float level, float target) {
        return level < target ? Math.min(target, level + WEATHER_FADE) : Math.max(target, level - WEATHER_FADE);
    }

    /** A lightning flash on the sky and thunder from somewhere off (this client's own; nothing strikes). */
    private static void distantThunder(Minecraft mc, Player player) {
        ClientLevel level = mc.level;
        level.setSkyFlashTime(2);
        double angle = level.random.nextDouble() * Math.PI * 2;
        double distance = 48 + level.random.nextDouble() * 64;
        level.playLocalSound(player.getX() + Math.cos(angle) * distance, player.getY(), player.getZ() + Math.sin(angle) * distance,
                SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.WEATHER, 10000f, 0.8f + level.random.nextFloat() * 0.2f, false);
    }

    @SubscribeEvent
    static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        speed = 0;
        offset = 0;
        offsetO = 0;
        ownWeather = false;
    }
}
