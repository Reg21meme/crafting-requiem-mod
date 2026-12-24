package com.reg21meme.jojo.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.reg21meme.jojo.CraftingRequiem;
import com.reg21meme.jojo.ModColors;
import com.reg21meme.jojo.network.AfterimagePayload;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Vector3f;

/**
 * Made in Heaven's mirage (its Afterimages passive let a hit through): a light blue see-through copy of the user,
 * frozen in the pose they had as the hit came, flickers a block toward where the hit came from for
 * {@link #LIFE_TICKS}, shedding dust over its last ticks, then breaks into light blue dust. Everyone near sees it,
 * Stand user or not; the user sees their own in front of them when hit from the front.
 *
 * <p>Drawn like the see-through Stands ({@link StandGhostPass}): once the world is on screen, so walls hide it, in the
 * shape of the user's own model ({@link FlatGhosts}, shaded so the limbs read). The user's own is placed from where
 * the server had them; anyone else's from where this client draws them as it arrives, so it never shows up ahead of a
 * runner. Only a copy right on the camera fades out ({@link #NEAR_HIDDEN}..{@link #NEAR_VISIBLE}).
 */
@EventBusSubscriber(modid = CraftingRequiem.MODID, value = Dist.CLIENT)
public final class AfterimageClient {
    /** Ticks a mirage flickers before it breaks into dust (0.7 s). */
    static final int LIFE_TICKS = 14;
    /** How solid it is in each tick of its life: steady at first, then a flicker that dies down. */
    private static final float[] FLICKER = {1.0f, 1.0f, 0.95f, 0.6f, 0.95f, 0.45f, 0.9f, 0.4f, 0.8f, 0.35f, 0.65f, 0.25f,
            0.5f, 0.2f};
    /** Over its last ticks it sheds this much dust a tick; then the rest bursts out as it breaks. */
    private static final int SHED_TICKS = 4;
    private static final int SHED_DUST = 5;
    private static final int BURST_DUST = 45;
    /** Within this of the camera (blocks, from its hitbox) it isn't drawn; from {@link #NEAR_VISIBLE} it is whole. */
    private static final double NEAR_HIDDEN = 0.1;
    private static final double NEAR_VISIBLE = 0.45;
    private static final DustParticleOptions DUST = new DustParticleOptions(new Vector3f(
            (ModColors.AFTERIMAGE_DUST >> 16 & 0xFF) / 255f, (ModColors.AFTERIMAGE_DUST >> 8 & 0xFF) / 255f,
            (ModColors.AFTERIMAGE_DUST & 0xFF) / 255f), 1.0f);

    /** Each afterimage on screen: whose, where, the pose it froze in, and how many ticks old. */
    private static final class Afterimage {
        final int entityId;
        final double x;
        final double y;
        final double z;
        final float width;
        final float height;
        final float yRot;
        final float bodyRot;
        final float headRot;
        final float xRot;
        final float walkPosition;
        final float walkSpeed;
        final float attackAnim;
        int age;

        Afterimage(LivingEntity user, Vec3 at) {
            entityId = user.getId();
            x = at.x;
            y = at.y;
            z = at.z;
            width = user.getBbWidth();
            height = user.getBbHeight();
            yRot = user.getYRot();
            bodyRot = user.yBodyRot;
            headRot = user.yHeadRot;
            xRot = user.getXRot();
            walkPosition = user.walkAnimation.position();
            walkSpeed = user.walkAnimation.speed();
            attackAnim = user.attackAnim;
        }

        AABB box() {
            return new AABB(x - width / 2, y, z - width / 2, x + width / 2, y + height, z + width / 2);
        }
    }

    private static final List<Afterimage> IMAGES = new ArrayList<>();

    private AfterimageClient() {}

    public static void onPayload(AfterimagePayload payload) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || !(mc.level.getEntity(payload.user()) instanceof LivingEntity user)) {
            return; // not loaded here
        }
        Vec3 at = user == mc.player ? new Vec3(payload.x(), payload.y(), payload.z()) : user.position();
        IMAGES.add(new Afterimage(user, at.add(payload.offsetX(), 0, payload.offsetZ())));
    }

    @SubscribeEvent
    static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            IMAGES.clear();
            return;
        }
        if (mc.isPaused() || IMAGES.isEmpty()) {
            return;
        }
        RandomSource random = mc.level.getRandom();
        for (Iterator<Afterimage> it = IMAGES.iterator(); it.hasNext(); ) {
            Afterimage image = it.next();
            image.age++;
            if (image.age >= LIFE_TICKS) {
                dust(image, BURST_DUST, random); // it breaks
                it.remove();
            } else if (image.age >= LIFE_TICKS - SHED_TICKS) {
                dust(image, SHED_DUST, random);
            }
        }
    }

    /** Light blue dust all over the copy's body. */
    private static void dust(Afterimage image, int count, RandomSource random) {
        Minecraft mc = Minecraft.getInstance();
        for (int i = 0; i < count; i++) {
            double dx = (random.nextDouble() - 0.5) * image.width * 1.3;
            double dz = (random.nextDouble() - 0.5) * image.width * 1.3;
            double dy = random.nextDouble() * image.height;
            mc.level.addParticle(DUST, image.x + dx, image.y + dy, image.z + dz, dx * 0.3, 0.02, dz * 0.3);
        }
    }

    @SubscribeEvent
    static void onRenderLevelStage(RenderLevelStageEvent event) {
        boolean fabulous = Minecraft.useShaderTransparency();
        RenderLevelStageEvent.Stage last = fabulous
                ? RenderLevelStageEvent.Stage.AFTER_PARTICLES
                : RenderLevelStageEvent.Stage.AFTER_WEATHER;
        Minecraft mc = Minecraft.getInstance();
        if (event.getStage() != last || IMAGES.isEmpty() || mc.level == null) {
            return;
        }
        Vec3 camera = event.getCamera().getPosition();
        List<FlatGhosts.Ghost> ghosts = new ArrayList<>();
        for (Afterimage image : IMAGES) {
            Entity entity = mc.level.getEntity(image.entityId);
            double near = Math.sqrt(image.box().distanceToSqr(camera));
            float alpha = FLICKER[Math.min(image.age, FLICKER.length - 1)]
                    * (float) Mth.clamp((near - NEAR_HIDDEN) / (NEAR_VISIBLE - NEAR_HIDDEN), 0, 1)
                    * ((ModColors.AFTERIMAGE >>> 24) / 255f);
            if (entity instanceof LivingEntity && alpha > 0.01f) {
                int colour = Math.round(alpha * 255) << 24 | (ModColors.AFTERIMAGE & 0xFFFFFF);
                ghosts.add(new FlatGhosts.Ghost(entity, image.x, image.y, image.z, image.yRot, image.bodyRot,
                        image.headRot, image.xRot, image.walkPosition, image.walkSpeed, image.attackAnim, colour, true));
            }
        }
        if (ghosts.isEmpty()) {
            return;
        }
        FlatGhosts.render(ghosts, event.getPoseStack(), camera, mc.renderBuffers().bufferSource(),
                event.getPartialTick().getGameTimeDeltaPartialTick(false));
        if (!fabulous) {
            RenderSystem.depthMask(false); // the weather stage runs with depth writes off: leave it as it was
        }
    }

    @SubscribeEvent
    static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        IMAGES.clear();
    }
}
