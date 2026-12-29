package com.reg21meme.jojo.client;

import com.reg21meme.jojo.CraftingRequiem;
import com.reg21meme.jojo.entity.TrainingDummy;
import com.reg21meme.jojo.network.TrainingDummyHitPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import org.joml.Quaternionf;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Keeps each Training Dummy's recent hits on this client (the server sends each one, {@link TrainingDummyHitPayload}),
 * for its renderer to show to its right while they are younger than its replay time, and rocks it after each.
 */
@EventBusSubscriber(modid = CraftingRequiem.MODID, value = Dist.CLIENT)
public final class TrainingDummyClient {
    /** At most this many hits are kept per dummy (more come in a second only from very fast attacks). */
    private static final int MAX_KEPT = 64;
    /** How long a hit rocks the dummy, in ticks; how far, in degrees, at the most; how fast it swings back and forth. */
    private static final float ROCK_TICKS = 24;
    private static final float ROCK_DEGREES = 9;
    private static final float ROCK_DECAY_TICKS = 6;
    private static final float ROCK_SPEED = 0.75f;

    /** A hit: when it came (this client's game time), its damage after and before armor, and what did it. */
    public record Hit(long time, float damage, float beforeArmor, String label) {}

    private static final class Log {
        final ArrayDeque<Hit> hits = new ArrayDeque<>();
        int resets;
        long rockedAt = Long.MIN_VALUE;
        float awayX;
        float awayZ;
    }

    private static final Map<Integer, Log> LOGS = new HashMap<>();

    private TrainingDummyClient() {}

    public static void onHit(TrainingDummyHitPayload payload) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || !(mc.level.getEntity(payload.dummy()) instanceof TrainingDummy dummy)) {
            return;
        }
        Log log = log(dummy);
        long now = mc.level.getGameTime();
        log.hits.addFirst(new Hit(now, payload.damage(), payload.beforeArmor(), label(payload.damageType())));
        while (log.hits.size() > MAX_KEPT) {
            log.hits.removeLast();
        }
        log.rockedAt = now;
        log.awayX = payload.awayX();
        log.awayZ = payload.awayZ();
    }

    /** The dummy's hits younger than its replay time, newest first. */
    public static List<Hit> recentHits(TrainingDummy dummy) {
        Log log = LOGS.get(dummy.getId());
        if (log == null) {
            return List.of();
        }
        log = log(dummy); // drops them all after a reset
        long oldest = dummy.level().getGameTime() - dummy.getReplaySeconds() * 20L;
        while (!log.hits.isEmpty() && log.hits.peekLast().time() < oldest) {
            log.hits.removeLast();
        }
        return new ArrayList<>(log.hits);
    }

    /**
     * How the dummy leans right now after its latest hit: away from where the hit came from, swinging back and forth
     * and settling, round its feet (a little twist instead when the hit came from nowhere, like an armor stand's).
     */
    @Nullable
    public static Quaternionf rock(TrainingDummy dummy, float partialTick) {
        Log log = LOGS.get(dummy.getId());
        if (log == null || log.rockedAt == Long.MIN_VALUE) {
            return null;
        }
        float age = dummy.level().getGameTime() - log.rockedAt + partialTick;
        if (age < 0 || age >= ROCK_TICKS) {
            return null;
        }
        float swing = Mth.sin(age * ROCK_SPEED) * (float) Math.exp(-age / ROCK_DECAY_TICKS);
        float angle = (float) Math.toRadians(ROCK_DEGREES) * swing;
        if (log.awayX == 0 && log.awayZ == 0) {
            return new Quaternionf().rotationY(angle * 0.4f);
        }
        // turning round (awayZ, 0, -awayX) tips its top toward (awayX, awayZ)
        return new Quaternionf().rotationAxis(angle, log.awayZ, 0, -log.awayX);
    }

    private static Log log(TrainingDummy dummy) {
        Log log = LOGS.computeIfAbsent(dummy.getId(), id -> new Log());
        if (log.resets != dummy.getResets()) {
            log.hits.clear();
            log.resets = dummy.getResets();
        }
        return log;
    }

    /** "craftingrequiem:made_in_heaven_strike" reads "Made in Heaven Strike"; "minecraft:player" reads "Player". */
    static String label(String type) {
        String path = type.substring(type.indexOf(':') + 1);
        if (path.isEmpty()) {
            return "?";
        }
        StringBuilder out = new StringBuilder();
        for (String word : path.split("[_./]")) {
            if (word.isEmpty()) {
                continue;
            }
            if (!out.isEmpty()) {
                out.append(' ');
            }
            boolean small = !out.isEmpty() && (word.equals("in") || word.equals("of") || word.equals("the") || word.equals("by")
                    || word.equals("on") || word.equals("and"));
            out.append(small ? word : word.substring(0, 1).toUpperCase(Locale.ROOT) + word.substring(1));
        }
        return out.toString();
    }

    /** A damage number: at most two decimals, no trailing zeros ("4.52", "4.5", "5"). */
    public static String number(float value) {
        String text = String.format(Locale.ROOT, "%.2f", value);
        if (text.indexOf('.') >= 0) {
            text = text.replaceAll("0+$", "");
            if (text.endsWith(".")) {
                text = text.substring(0, text.length() - 1);
            }
        }
        return text.equals("-0") ? "0" : text;
    }

    /** Forgets dummies that are gone. */
    @SubscribeEvent
    static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            LOGS.clear();
        } else if (mc.level.getGameTime() % 100 == 0) {
            LOGS.keySet().removeIf(id -> !(mc.level.getEntity(id) instanceof TrainingDummy));
        }
    }

    @SubscribeEvent
    static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        LOGS.clear();
    }
}
