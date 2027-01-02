package com.reg21meme.jojo.client;

import com.reg21meme.jojo.CraftingRequiem;
import com.reg21meme.jojo.ModColors;
import com.reg21meme.jojo.network.CalamityChasersPayload;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import org.joml.Vector3f;

/**
 * Wonder of U's Calamity, on its user's client: a faint dark stream trails behind everyone chasing them (only they see
 * it), from a dark violet haze as a meter starts to a deeper red as it is about to strike, thicker as it fills
 * ({@link CalamityChasersPayload}). The dust lingers a moment where they were, so it streams out behind them as they
 * move.
 */
@EventBusSubscriber(modid = CraftingRequiem.MODID, value = Dist.CLIENT)
public final class CalamityClient {
    /** Chasers' entity ids and their meters (0..1). */
    private static final Map<Integer, Float> CHASERS = new HashMap<>();

    private CalamityClient() {}

    public static void onPayload(CalamityChasersPayload payload) {
        CHASERS.clear();
        for (int i = 0; i < payload.ids().size(); i++) {
            CHASERS.put(payload.ids().get(i), payload.meters().get(i) / 255f);
        }
    }

    /** The meter of the chaser with this id, or -1 (not chasing). For the tour's logs. */
    public static float meter(int id) {
        return CHASERS.getOrDefault(id, -1f);
    }

    @SubscribeEvent
    static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || CHASERS.isEmpty() || mc.isPaused()) {
            return;
        }
        RandomSource random = mc.level.random;
        for (Map.Entry<Integer, Float> entry : CHASERS.entrySet()) {
            Entity chaser = mc.level.getEntity(entry.getKey());
            if (chaser == null || !chaser.isAlive() || chaser == mc.player) {
                continue;
            }
            float meter = Math.min(entry.getValue(), 1f);
            float surge = Math.max(0f, entry.getValue() - 1f); // past full: a victim of Flow of Calamity, thicker
            int count = 1 + (int) (meter * 2.5f + surge * 4f);
            Vector3f colour = mix(ModColors.CALAMITY_STREAM, ModColors.CALAMITY_STREAM_FULL, meter);
            DustParticleOptions dust = new DustParticleOptions(colour, 0.7f + 0.6f * meter + 0.4f * surge);
            for (int i = 0; i < count; i++) {
                double x = chaser.getX() + (random.nextDouble() - 0.5) * chaser.getBbWidth();
                double y = chaser.getY() + random.nextDouble() * chaser.getBbHeight() * 0.9;
                double z = chaser.getZ() + (random.nextDouble() - 0.5) * chaser.getBbWidth();
                mc.level.addParticle(dust, x, y, z, 0, 0.01, 0);
            }
        }
    }

    private static Vector3f mix(int from, int to, float t) {
        return new Vector3f(Mth.lerp(t, ((from >> 16) & 0xFF) / 255f, ((to >> 16) & 0xFF) / 255f),
                Mth.lerp(t, ((from >> 8) & 0xFF) / 255f, ((to >> 8) & 0xFF) / 255f),
                Mth.lerp(t, (from & 0xFF) / 255f, (to & 0xFF) / 255f));
    }

    @SubscribeEvent
    static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        CHASERS.clear();
    }
}
