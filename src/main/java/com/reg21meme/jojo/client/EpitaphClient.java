package com.reg21meme.jojo.client;

import com.reg21meme.jojo.CraftingRequiem;
import com.reg21meme.jojo.network.EpitaphPayload;
import com.reg21meme.jojo.stand.kingcrimson.EpitaphGaze;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;

/**
 * What this client knows about its own Epitaph window ({@link EpitaphPayload}), for {@link EpitaphOverlay}:
 * how much of it shows (fading in and out), how much time is left, where its eyes look, and the flash when it
 * dodges.
 */
@EventBusSubscriber(modid = CraftingRequiem.MODID, value = Dist.CLIENT)
public final class EpitaphClient {
    private static final float FADE_IN_TICKS = 5f;
    private static final float FADE_OUT_TICKS = 6f;
    private static final float FLASH_TICKS = 9f;

    private static long openedAt = Long.MIN_VALUE;
    /** When it runs out (while open), or when it closed. */
    private static long endsAt = Long.MIN_VALUE;
    private static boolean open;
    private static int window = 1;
    /** Where the eyes look ({@link EpitaphGaze}); kept after it closes, so they go back to the centre from there. */
    private static int seed = 1;
    private static long dodgedAt = Long.MIN_VALUE;

    private EpitaphClient() {}

    public static void onPayload(EpitaphPayload payload) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }
        long now = mc.level.getGameTime();
        if (payload.ticksLeft() > 0) {
            open = true;
            openedAt = now;
            window = payload.ticksLeft();
            endsAt = now + window;
            seed = payload.seed();
        } else {
            open = false;
            endsAt = Math.min(endsAt, now); // already fading if this client ran out first: don't start over
            if (payload.dodged()) {
                dodgedAt = now;
            }
        }
    }

    /** Game time in ticks, with the partial tick. */
    static double ticks(float partialTick) {
        Minecraft mc = Minecraft.getInstance();
        return mc.level == null ? 0 : mc.level.getGameTime() + partialTick;
    }

    /** How much of the overlay shows: 0..1, fading in when it opens and out when it closes. */
    static float shown(float partialTick) {
        if (openedAt == Long.MIN_VALUE) {
            return 0f;
        }
        double now = ticks(partialTick);
        float in = Mth.clamp((float) (now - openedAt) / FADE_IN_TICKS, 0f, 1f);
        if (open && now < endsAt) {
            return in;
        }
        return in * Mth.clamp(1f - (float) (now - endsAt) / FADE_OUT_TICKS, 0f, 1f);
    }

    /** The share of the window left: 1 when it opens, 0 when it runs out or closes. */
    static float timeLeft(float partialTick) {
        return open ? Mth.clamp((float) ((endsAt - ticks(partialTick)) / window), 0f, 1f) : 0f;
    }

    /**
     * Where the eyes look now (on their way, while they move). After it closes they go back to the centre from where
     * they were (they are already there if it ran out), while the face fades out.
     */
    static EpitaphGaze.Gaze gaze(float partialTick) {
        double now = ticks(partialTick);
        if (open || now < endsAt) {
            return EpitaphGaze.gaze(seed, now - openedAt, window);
        }
        return EpitaphGaze.gaze(seed, endsAt - openedAt, window).goingBack((now - endsAt) / EpitaphGaze.RETURN_TICKS);
    }

    /** The dodge's flash: 1 the moment it dodges, fading to 0. */
    static float flash(float partialTick) {
        if (dodgedAt == Long.MIN_VALUE) {
            return 0f;
        }
        float age = (float) (ticks(partialTick) - dodgedAt);
        if (age < 0f || age > FLASH_TICKS) {
            return 0f;
        }
        float f = 1f - age / FLASH_TICKS;
        return f * f;
    }

    @SubscribeEvent
    static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        open = false;
        openedAt = endsAt = dodgedAt = Long.MIN_VALUE;
    }
}
