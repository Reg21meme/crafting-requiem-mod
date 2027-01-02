package com.reg21meme.jojo.client;

import com.reg21meme.jojo.CraftingRequiem;
import com.reg21meme.jojo.entity.StandEntity;
import com.reg21meme.jojo.stand.madeinheaven.WaterRunning;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/**
 * The client's part of Made in Heaven's water running ({@link WaterRunning}), during C and V:
 * <ul>
 *   <li>tells {@link WaterRunning} every tick whether this client's own player runs on water now (their Stand's speed
 *       trail, which the server sets while C or V is on), since their own client moves them;</li>
 *   <li>someone in the water holding jump with their head out jumps as from the ground, so they come up out of it and
 *       land on its surface (crouching lets them sink in);</li>
 *   <li>splashes and a wake under the feet of everyone running on it, spread along the ground they covered that tick
 *       (at 7.5x that is over a block).</li>
 * </ul>
 */
@EventBusSubscriber(modid = CraftingRequiem.MODID, value = Dist.CLIENT)
final class WaterRunningClient {
    /** Slower than this (blocks a tick) and they're standing, not running: no splashes. */
    private static final double MOVING = 0.05;
    /** Splash spots along the ground they covered in a tick: one per this many blocks, at most {@link #MAX_SPOTS}. */
    private static final double SPOT_EVERY = 0.6;
    private static final int MAX_SPOTS = 8;

    private WaterRunningClient() {}

    @SubscribeEvent
    static void onClientTick(ClientTickEvent.Pre event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            WaterRunning.setLocalPlayerRuns(false);
            return;
        }
        if (mc.isPaused()) {
            return;
        }
        boolean localRuns = false;
        for (Entity entity : mc.level.entitiesForRendering()) {
            if (entity instanceof StandEntity stand && stand.hasSpeedTrail() && stand.getOwner() instanceof Player runner) {
                localRuns |= runner == mc.player;
                splash(mc.level, runner);
            }
        }
        WaterRunning.setLocalPlayerRuns(localRuns);
        if (localRuns) {
            jumpOut(mc.player);
        }
    }

    @SubscribeEvent
    static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        WaterRunning.setLocalPlayerRuns(false);
    }

    /** Holding jump in the water with their head out: up as from the ground, so they land on the surface. */
    private static void jumpOut(LocalPlayer player) {
        if (player.input.jumping && !player.isShiftKeyDown() && player.isInWater() && !player.isUnderWater()
                && !player.getAbilities().flying) {
            Vec3 motion = player.getDeltaMovement();
            double up = player.getAttributeValue(Attributes.JUMP_STRENGTH);
            if (motion.y < up) {
                player.setDeltaMovement(motion.x, up, motion.z);
            }
        }
    }

    /** Splashes and a wake where a runner's feet hit the water this tick. */
    private static void splash(ClientLevel level, Player runner) {
        if (runner.isInWater() || runner.isInvisible() || !WaterRunning.onWater(runner)) {
            return;
        }
        double dx = runner.getX() - runner.xo;
        double dz = runner.getZ() - runner.zo;
        double moved = Math.sqrt(dx * dx + dz * dz);
        if (moved < MOVING) {
            return;
        }
        RandomSource random = runner.getRandom();
        int spots = Mth.clamp((int) Math.ceil(moved / SPOT_EVERY), 1, MAX_SPOTS);
        double sideX = -dz / moved;
        double sideZ = dx / moved;
        for (int i = 0; i < spots; i++) {
            double along = (i + random.nextDouble()) / spots;
            double x = runner.xo + dx * along;
            double z = runner.zo + dz * along;
            double y = runner.getY() + 0.05;
            double side = (random.nextDouble() - 0.5) * 0.6;
            // drops thrown out to the sides, and a wake left on the water behind
            level.addParticle(ParticleTypes.SPLASH, x + sideX * side, y, z + sideZ * side,
                    sideX * side * 0.6, 0, sideZ * side * 0.6);
            level.addParticle(ParticleTypes.FISHING, x, runner.getY() + 0.02, z, 0, 0, 0);
        }
    }
}
