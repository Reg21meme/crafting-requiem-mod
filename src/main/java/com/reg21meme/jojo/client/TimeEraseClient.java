package com.reg21meme.jojo.client;

import com.reg21meme.jojo.CraftingRequiem;
import com.reg21meme.jojo.network.TimeEraseFlashPayload;
import com.reg21meme.jojo.network.TimeEraseViewPayload;
import com.reg21meme.jojo.stand.kingcrimson.ErasedPlayers;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.ints.IntSet;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ComputeFovModifierEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;

/**
 * What this client knows about King Crimson's Time Erase, and how its effects move over time.
 *
 * <ul>
 *   <li><b>The user's own Time Erase</b> ({@link TimeEraseViewPayload}): a jagged pink band sweeps across
 *       the screen ({@link #sweep}); while it covers the whole screen, the world turns into an island in
 *       starry space behind it ({@link #voidAmount}, {@link #dissolveDistance}), the ground around them
 *       starts breaking into floating pieces ({@link TimeEraseGround}), every captured mob and player is
 *       outlined in red through walls ({@link #isCaptured}) with a ghost where it will be snapped back to,
 *       and a thin flickering pink border stays on the screen edges ({@link #borderCoverage}). When it
 *       ends, another sweep goes across and the world is back behind it.</li>
 *   <li><b>Another player's Time Erase</b>, if this player has a Stand ({@link TimeEraseFlashPayload}): only
 *       the ending sweep. Nobody notices the start (they only hear the shout).</li>
 *   <li>Erased players ({@link ErasedPlayers}) are not drawn, nor are their Stands.</li>
 * </ul>
 */
@EventBusSubscriber(modid = CraftingRequiem.MODID, value = Dist.CLIENT)
public final class TimeEraseClient {
    /** Ticks the pink sweep takes to cross the screen. It covers all of it around the middle. */
    public static final int SWEEP_TICKS = 10; // 0.5 s, the user's pick
    /** The sweep's band, in screen widths: wider than the screen, so for a moment it covers everything. */
    public static final float SWEEP_WIDTH = 2.0f;
    /** Ticks the world takes to switch, hidden behind the sweep at its middle. */
    private static final int SWITCH_TICKS = 1;
    /** Ticks for the space to close in from far away to {@link #ISLAND_RADIUS}, once the world has switched. */
    private static final int CLOSE_IN_TICKS = 30;
    /** Blocks: where the world crumbles into space while it lasts, and where that starts from. */
    public static final float ISLAND_RADIUS = 36f;
    private static final float FAR = 220f;
    /** The thin border left on the screen edges while it lasts (a share of the screen height), and its fade-in. */
    private static final float BORDER = 0.055f;
    private static final int BORDER_IN_TICKS = 10;
    /** Ticks before the sweep's middle that the floating pieces start slamming back at the end. */
    private static final int GROUND_RETURN_LEAD = 5;

    private static final ResourceLocation SPEED_MODIFIER = CraftingRequiem.id("time_erase_speed");

    // the local player's own Time Erase
    private static boolean active;
    private static long startedAt = Long.MIN_VALUE;
    private static long endedAt = Long.MIN_VALUE;
    private static List<TimeEraseViewPayload.Ghost> ghosts = List.of();
    private static final IntSet CAPTURED = new IntOpenHashSet();
    // someone else's Time Erase, seen by a Stand user
    private static long flashAt = Long.MIN_VALUE;

    private TimeEraseClient() {}

    // ------------------------------------------------------------------ from the server

    public static void onView(TimeEraseViewPayload payload) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            return;
        }
        long now = mc.level.getGameTime();
        CAPTURED.clear();
        if (payload.active()) {
            active = true;
            startedAt = now;
            endedAt = Long.MIN_VALUE;
            ghosts = List.copyOf(payload.ghosts());
            payload.ghosts().forEach(ghost -> CAPTURED.add(ghost.entityId()));
            TimeEraseGround.start(mc.level, mc.player.position(), now + SWEEP_TICKS / 2);
        } else if (active) {
            active = false;
            endedAt = now;
            ghosts = List.of();
            TimeEraseGround.end(now + SWEEP_TICKS / 2 - GROUND_RETURN_LEAD);
        }
    }

    public static void onFlash(TimeEraseFlashPayload payload) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }
        flashAt = mc.level.getGameTime();
    }

    // ------------------------------------------------------------------ queries

    /** Whether the local player's own Time Erase is on. */
    public static boolean isActive() {
        return active;
    }

    /** Whether the erased world is on screen (from the start sweep's middle to the end sweep's). */
    public static boolean isVisible(float partialTick) {
        return voidAmount(partialTick) > 0f;
    }

    /** Whether this entity was captured by the local player's Time Erase (it gets a red outline once the world has switched). */
    public static boolean isCaptured(Entity entity) {
        return active && !CAPTURED.isEmpty() && since(startedAt, 0f) >= SWEEP_TICKS / 2f && CAPTURED.contains(entity.getId());
    }

    public static List<TimeEraseViewPayload.Ghost> ghosts() {
        return active ? ghosts : List.of();
    }

    /** 0..1: how far the world has turned into the void. It switches behind the sweep, at its middle. */
    public static float voidAmount(float partialTick) {
        if (active) {
            return switched(since(startedAt, partialTick));
        }
        if (endedAt != Long.MIN_VALUE) {
            return 1f - switched(since(endedAt, partialTick));
        }
        return 0f;
    }

    /** 0 before the sweep's middle, 1 after, switching over {@link #SWITCH_TICKS} while the screen is covered. */
    private static float switched(float ticks) {
        return ease((ticks - SWEEP_TICKS / 2f + SWITCH_TICKS / 2f) / SWITCH_TICKS);
    }

    /** Blocks from the camera where the world starts crumbling into space (it closes in once switched). */
    public static float dissolveDistance(float partialTick) {
        if (active) {
            return Mth.lerp(ease((since(startedAt, partialTick) - SWEEP_TICKS / 2f) / CLOSE_IN_TICKS), FAR, ISLAND_RADIUS);
        }
        return ISLAND_RADIUS; // until the world switches back behind the ending sweep
    }

    /** An animation clock for the shaders, in seconds (the world's time of day, so it never jumps mid-effect). */
    public static float seconds(float partialTick) {
        Minecraft mc = Minecraft.getInstance();
        return mc.level == null ? 0f : (float) ((mc.level.getGameTime() % 24000L) + partialTick) / 20f;
    }

    /** How far the thin pink border reaches in from the screen edges (a share of the screen height), 0 if none. */
    public static float borderCoverage(float partialTick) {
        if (!active) {
            return 0f;
        }
        return BORDER * ease((since(startedAt, partialTick) - SWEEP_TICKS / 2f) / BORDER_IN_TICKS);
    }

    /**
     * How far the pink sweep across the screen has got, 0..1, or -1 if there is none: the user's own at the
     * start and the end, or someone else's ending seen by a Stand user. The latest one wins.
     */
    public static float sweep(float partialTick) {
        float latest = -1f;
        for (long at : new long[] {startedAt, endedAt, flashAt}) {
            float progress = since(at, partialTick) / SWEEP_TICKS;
            if (progress >= 0f && progress < 1f && (latest < 0f || progress < latest)) {
                latest = progress;
            }
        }
        return latest;
    }

    private static float since(long tick, float partialTick) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || tick == Long.MIN_VALUE) {
            return Float.MAX_VALUE;
        }
        return (mc.level.getGameTime() - tick) + partialTick;
    }

    /** Smoothstep on 0..1 (clamped). */
    static float ease(float t) {
        t = Mth.clamp(t, 0f, 1f);
        return t * t * (3f - 2f * t);
    }

    // ------------------------------------------------------------------ events

    /** Nobody sees an erased player (they still see themselves, in third person). */
    @SubscribeEvent
    static void onRenderPlayer(RenderPlayerEvent.Pre event) {
        if (event.getEntity() != Minecraft.getInstance().player && ErasedPlayers.isErased(event.getEntity())) {
            event.setCanceled(true);
        }
    }

    /** Twice the speed would also widen the view a lot: keep the field of view as it would be without it. */
    @SubscribeEvent
    static void onComputeFov(ComputeFovModifierEvent event) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (event.getPlayer() != player || player == null) {
            return;
        }
        AttributeInstance speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
        AttributeModifier bonus = speed == null ? null : speed.getModifier(SPEED_MODIFIER);
        float walking = player.getAbilities().getWalkingSpeed();
        if (bonus == null || walking == 0f) {
            return;
        }
        // vanilla multiplies the view by (speed / walking speed + 1) / 2
        float with = (float) speed.getValue() / walking;
        float without = with / (float) (1.0 + bonus.amount());
        event.setNewFovModifier(event.getNewFovModifier() * (without + 1f) / (with + 1f));
    }

    @SubscribeEvent
    static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        active = false;
        startedAt = endedAt = flashAt = Long.MIN_VALUE;
        ghosts = List.of();
        CAPTURED.clear();
        TimeEraseGround.clear();
        ErasedPlayers.clearOnClient();
    }
}
