package com.reg21meme.jojo.client;

import com.reg21meme.jojo.CraftingRequiem;
import com.reg21meme.jojo.network.AcceleratedSkyPayload;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/**
 * Accelerated World's racing sky, for a player near its user (the server says when, {@link AcceleratedSkyPayload}):
 * the sun and moon race round, the stars, the sky's colour and the daylight with them (a day every 2 s by default), and
 * the clouds rush past (60x by default). Only what this client draws: {@code client/mixin/ClientLevelMixin} adds
 * {@link #offset} to the client level's {@code dayTime()}, {@code client/mixin/LevelRendererMixin} {@link #cloudOffset}
 * to where the clouds are drawn from; the real time (and the server's) never changes. The clouds are this client's own
 * anyway (each draws them from its own tick count), so they never go back: they just ease back to their own speed.
 *
 * <p>When it stops, the sky doesn't jump back: it keeps going, slowing down, on to the next whole day past where it was,
 * so it lands on the real time of day; then the offset is dropped (the moon's phase is back to the real one).
 */
@EventBusSubscriber(modid = CraftingRequiem.MODID, value = Dist.CLIENT)
public final class AcceleratedSkyClient {
    private static final double DAY = 24000;
    /** Once stopped, the sky slows down toward the real time: it covers this share of what is left each tick... */
    private static final double SETTLE = 0.12;
    /** ...plus this much, so it gets there. Day ticks per tick. */
    private static final double SETTLE_MIN = 4;
    /** How far the clouds drift each tick on their own (blocks: {@code LevelRenderer.renderClouds}). */
    private static final double CLOUD_DRIFT = 0.03;
    /** Once stopped, the clouds' extra speed is multiplied by this every tick. */
    private static final double CLOUD_EASE = 0.85;
    /** The clouds' pattern repeats every 2048 cells of 12 blocks, so their offset is kept under that. */
    private static final double CLOUD_WRAP = 2048 * 12;

    /** Day ticks per tick while it races; 0 when it doesn't (it may still be settling). */
    private static double speed;
    /** The fastest the sky went this time, so it doesn't speed up as it settles. */
    private static double lastSpeed;
    /** How far the drawn sky is ahead of the real time, in day ticks, this tick and the last. */
    private static double offset;
    private static double offsetO;
    /** How fast the clouds should rush now (extra blocks per tick; 0 when not racing), and how fast they do. */
    private static double cloudTarget;
    private static double cloudSpeed;
    /** How far (blocks) the clouds have been pushed on, this tick and the last. */
    private static double cloudOffset;
    private static double cloudOffsetO;

    private AcceleratedSkyClient() {}

    public static void onPayload(AcceleratedSkyPayload payload) {
        speed = Math.max(0, payload.dayTicksPerTick());
        if (speed > 0) {
            lastSpeed = speed;
        }
        cloudTarget = Math.max(0, payload.cloudSpeed() - 1) * CLOUD_DRIFT;
    }

    /** How far the clouds are pushed on past where they would be (blocks along their drift, between ticks too). */
    public static double cloudOffset() {
        if (cloudOffset == 0 && cloudOffsetO == 0) {
            return 0;
        }
        float partialTick = Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false);
        return cloudOffsetO + (cloudOffset - cloudOffsetO) * partialTick;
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
        cloudSpeed = cloudTarget > 0 ? cloudTarget : cloudSpeed * CLOUD_EASE;
        if (cloudSpeed < 1.0e-3) {
            cloudSpeed = 0;
        }
        cloudOffset += cloudSpeed;
        if (cloudOffset >= CLOUD_WRAP) { // the same clouds, a whole pattern on
            cloudOffset -= CLOUD_WRAP;
            cloudOffsetO -= CLOUD_WRAP;
        }
        if (speed > 0) {
            offset += speed;
            if (offset >= DAY * 64) { // keep it small (the same sky, a few moon phases on)
                offset -= DAY * 64;
                offsetO -= DAY * 64;
            }
        } else if (offset != 0) {
            double target = Math.ceil(offset / DAY) * DAY;
            double left = target - offset;
            double step = Math.min(lastSpeed, left * SETTLE + SETTLE_MIN);
            if (step >= left) {
                offset = 0; // back on the real time: whole days on, so drop them
                offsetO = 0;
            } else {
                offset += step;
            }
        }
    }

    @SubscribeEvent
    static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        cloudTarget = 0;
        cloudSpeed = 0;
        speed = 0;
        offset = 0;
        offsetO = 0;
    }
}
