package com.reg21meme.jojo.client;

import com.reg21meme.jojo.CraftingRequiem;
import com.reg21meme.jojo.network.RainfallPayload;
import com.reg21meme.jojo.stand.wonderofu.Rainfall;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/**
 * Wonder of U's Rainfall, on the clients near it ({@link RainfallPayload}): a circle of rain round its user, moving with
 * them, while the real weather stays as it is.
 * <ul>
 *   <li>The rain level this client draws ({@code mixin.ClientLevelMixin}'s {@code getRainLevel}) rises to it over a
 *   second as it starts and falls over a second as it ends, and fades out over {@link #EDGE} blocks past the circle's
 *   edge, so the sky darkens as you walk in.</li>
 *   <li>Rain (or snow, where it's cold) is drawn and heard only in the circle's columns, in deserts too
 *   ({@link #precipitationAt}, through {@code mixin.LevelRendererMixin}): outside it, columns only rain if the real
 *   weather does.</li>
 *   <li>{@code isRainingAt} answers as the server does ({@link #rainingAt}, {@link Rainfall#clientRain}), so Riptide and
 *   the rest agree with it; outside the circle the raised rain level doesn't count.</li>
 * </ul>
 */
@EventBusSubscriber(modid = CraftingRequiem.MODID, value = Dist.CLIENT)
public final class RainfallClient {
    /** Ticks the rain takes to come and to go. */
    static final int FADE_TICKS = 20;
    /** How far past the circle's edge (blocks) the sky still darkens with it, less and less. */
    static final double EDGE = 16;
    /** Ticks past the end the server gave before the rain stops anyway (in case the end never comes). */
    private static final int SLACK_TICKS = 40;

    /** The circles of rain this client knows, by their user's entity id. Client thread only. */
    private static final Map<Integer, Zone> ZONES = new HashMap<>();
    /** The level those ids are in. */
    @Nullable
    private static Level zonesLevel;
    /** The rain level this client would draw without any Rainfall (the last asked for). */
    private static float baseRain;

    private static final class Zone {
        double radius;
        /** The game time to stop by at the latest. */
        long endsBy;
        /** Ticks since it started (for the fade in). */
        int age;
        /** Ticks since it ended (for the fade out); -1 while it rains. */
        int fading = -1;

        float level(float partialTick) {
            float in = Math.min(1f, (age + partialTick) / FADE_TICKS);
            float out = fading < 0 ? 1f : Math.max(0f, 1f - (fading + partialTick) / FADE_TICKS);
            return in * out;
        }
    }

    private RainfallClient() {}

    /** Hands {@link Rainfall} this client's answer to {@code isRainingAt}. */
    public static void init() {
        Rainfall.clientRain = RainfallClient::rainingAt;
    }

    public static void onPayload(RainfallPayload payload) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }
        checkLevel(mc.level);
        Zone zone = ZONES.get(payload.user());
        if (payload.ticks() <= 0) {
            if (zone != null && zone.fading < 0) {
                zone.fading = 0;
            }
            return;
        }
        if (zone == null) {
            zone = new Zone();
            ZONES.put(payload.user(), zone);
        } else if (zone.fading >= 0) { // back before it had faded out: it comes back from where it was
            zone.age = Math.round(FADE_TICKS * zone.level(0f));
            zone.fading = -1;
        }
        zone.radius = payload.radius();
        zone.endsBy = mc.level.getGameTime() + payload.ticks() + SLACK_TICKS;
    }

    /** Whether any Rainfall is near this client (it may draw rain in columns whose biome never has any). */
    public static boolean any() {
        return !ZONES.isEmpty();
    }

    /** The rain level to draw ({@code base}: as it would be without any Rainfall). */
    public static float rainLevel(float partialTick, float base) {
        baseRain = base;
        if (ZONES.isEmpty()) {
            return base;
        }
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null || level != zonesLevel) {
            return base;
        }
        Vec3 camera = mc.gameRenderer.getMainCamera().getPosition();
        float most = base;
        for (Map.Entry<Integer, Zone> entry : ZONES.entrySet()) {
            Entity user = level.getEntity(entry.getKey());
            if (user == null) {
                continue;
            }
            Zone zone = entry.getValue();
            Vec3 middle = user.getPosition(partialTick);
            double distance = Math.sqrt(Mth.square(camera.x - middle.x) + Mth.square(camera.z - middle.z));
            float near = (float) Mth.clamp(1.0 - (distance - zone.radius) / EDGE, 0.0, 1.0);
            most = Math.max(most, zone.level(partialTick) * near);
        }
        return most;
    }

    /**
     * What falls at {@code pos} (a column's top, as vanilla's rain drawing and sounds ask): in a circle, rain, or snow
     * where it's cold enough, whatever the biome; outside, as vanilla says if the real weather has any rain, else nothing.
     */
    public static Biome.Precipitation precipitationAt(Biome biome, BlockPos pos) {
        if (ZONES.isEmpty()) {
            return biome.getPrecipitationAt(pos);
        }
        if (inside(pos, false)) {
            return biome.coldEnoughToSnow(pos) ? Biome.Precipitation.SNOW : Biome.Precipitation.RAIN;
        }
        return baseRain > 0f ? biome.getPrecipitationAt(pos) : Biome.Precipitation.NONE;
    }

    /** This client's answer to {@code level.isRainingAt(pos)}: null for vanilla's. */
    @Nullable
    private static Boolean rainingAt(Level level, BlockPos pos) {
        if (ZONES.isEmpty() || level != zonesLevel) {
            return null;
        }
        if (inside(pos, true)) {
            return Rainfall.rainsAt(level, pos);
        }
        return baseRain > 0.2f ? null : false; // the raised rain level mustn't make it rain out here
    }

    /** Whether {@code pos} is in a circle ({@code raining}: only one that hasn't ended). */
    private static boolean inside(BlockPos pos, boolean raining) {
        Level level = zonesLevel;
        if (level == null) {
            return false;
        }
        double x = pos.getX() + 0.5;
        double z = pos.getZ() + 0.5;
        for (Map.Entry<Integer, Zone> entry : ZONES.entrySet()) {
            Zone zone = entry.getValue();
            if (raining && zone.fading >= 0) {
                continue;
            }
            Entity user = level.getEntity(entry.getKey());
            if (user != null && Mth.square(x - user.getX()) + Mth.square(z - user.getZ()) <= zone.radius * zone.radius) {
                return true;
            }
        }
        return false;
    }

    /** Forgets every circle once this client is in another level (the ids were that level's). */
    private static void checkLevel(Level level) {
        if (level != zonesLevel) {
            ZONES.clear();
            zonesLevel = level;
        }
    }

    @SubscribeEvent
    static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (ZONES.isEmpty()) {
            return;
        }
        if (mc.level == null || mc.level != zonesLevel) {
            ZONES.clear();
            return;
        }
        if (mc.isPaused()) {
            return;
        }
        long now = mc.level.getGameTime();
        for (Iterator<Zone> it = ZONES.values().iterator(); it.hasNext(); ) {
            Zone zone = it.next();
            zone.age++;
            if (zone.fading >= 0) {
                if (++zone.fading > FADE_TICKS) {
                    it.remove();
                }
            } else if (now > zone.endsBy) {
                zone.fading = 0;
            }
        }
    }

    @SubscribeEvent
    static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        ZONES.clear();
        zonesLevel = null;
    }
}
