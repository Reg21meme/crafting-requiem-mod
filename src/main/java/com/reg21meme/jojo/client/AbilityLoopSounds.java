package com.reg21meme.jojo.client;

import com.reg21meme.jojo.CraftingRequiem;
import com.reg21meme.jojo.registry.ModSounds;
import com.reg21meme.jojo.stand.madeinheaven.UniverseReset;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/**
 * The sounds under Made in Heaven's Accelerated World and Universe Reset, played by this client (the server only says
 * when they run). Both are the user's picks, made to loop by {@code tools/sounds/make_loop_sounds.py}, and heard where
 * the listener is (not from a spot). <b>Each is heard by whoever sees its racing sky</b> (the user's ask):
 * <ul>
 *   <li><b>C:</b> its sky is local, so its loop goes round and round for its user and the players near enough to see
 *       that sky ({@link AcceleratedSkyClient#racing}), fading in and out as it comes and goes.</li>
 *   <li><b>V:</b> it races the real day, so its loop is for every player on the server whose world has a sky that
 *       moves (not the Nether or the End). It goes round <b>once a day of the racing sky</b> (the user's ask: "1 day is
 *       one swoosh"): once from V's start to the first sunrise, then from each sunrise to the next, each time sped up
 *       (the game's pitch, 0.5 to 2) to last until the next sunrise, as the sky's speed and how fast it is rising say.
 *       When the days are shorter than it can go, the next sunrise cuts it off.</li>
 * </ul>
 */
@EventBusSubscriber(modid = CraftingRequiem.MODID, value = Dist.CLIENT)
public final class AbilityLoopSounds {
    /** How long one time round of V's loop is at its own pitch, in ticks (1.65 s; make_loop_sounds.py prints it). */
    static final double RESET_LOOP_TICKS = 33;
    private static final int DAY = 24000;
    private static final float MIN_PITCH = 0.5f;
    private static final float MAX_PITCH = 2.0f;
    /** Ticks a loop fades in over as its ability starts (its start sound covers it). */
    private static final int FADE_IN_TICKS = 10;
    /** Ticks a loop fades out over as its ability ends. */
    private static final int FADE_OUT_TICKS = 6;
    /** Ticks a time round of V's loop fades out over when the next sunrise cuts it off. */
    private static final int CUT_TICKS = 1;

    @Nullable
    private static Fading worldLoop;
    @Nullable
    private static Fading resetRound;
    private static boolean hearsReset;
    private static double lastTime;
    private static double lastSpeed = Double.NaN;

    private AbilityLoopSounds() {}

    @SubscribeEvent
    static void onClientTick(ClientTickEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        ClientLevel level = minecraft.level;
        if (player == null || level == null || minecraft.isPaused()) {
            return;
        }
        boolean seesWorld = AcceleratedSkyClient.racing(); // C's local sky races here
        if (seesWorld && worldLoop == null) {
            worldLoop = play(ModSounds.MADE_IN_HEAVEN_WORLD_LOOP.take(0), true, 1f, FADE_IN_TICKS);
        } else if (!seesWorld && worldLoop != null) {
            fadeOut(worldLoop, FADE_OUT_TICKS);
            worldLoop = null;
        }
        if (!UniverseReset.runsOnClient() || level.dimensionType().hasFixedTime()) { // no racing sky here
            if (hearsReset) {
                fadeOut(resetRound, FADE_OUT_TICKS);
                resetRound = null;
                hearsReset = false;
                lastSpeed = Double.NaN;
            }
            return;
        }
        double time = AcceleratedSkyClient.clockTime(level, 0f);
        double speed = AcceleratedSkyClient.clockSpeed(level);
        double rise = Double.isNaN(lastSpeed) ? 0 : Math.max(0, speed - lastSpeed);
        if (!hearsReset) {
            hearsReset = true;
            startRound(time, speed, rise, FADE_IN_TICKS);
        } else if (Math.floor(time / DAY) > Math.floor(lastTime / DAY)) { // a sunrise
            startRound(time, speed, rise, 0);
        }
        lastTime = time;
        lastSpeed = speed;
    }

    /**
     * One time round of V's loop, sped up to last until the next sunrise: {@code time} is the time of day now,
     * {@code speed} the sky's day ticks a tick and {@code rise} how much that grows a tick.
     */
    private static void startRound(double time, double speed, double rise, int fadeInTicks) {
        fadeOut(resetRound, CUT_TICKS);
        double left = DAY - Math.floorMod((long) Math.floor(time), DAY); // day ticks to the next sunrise
        double ticks = rise > 1.0e-6
                ? (-speed + Math.sqrt(speed * speed + 2 * rise * left)) / rise
                : left / Math.max(speed, 1.0e-6);
        float pitch = (float) Mth.clamp(RESET_LOOP_TICKS / Math.max(ticks, 1.0e-6), MIN_PITCH, MAX_PITCH);
        resetRound = play(ModSounds.MADE_IN_HEAVEN_RESET_LOOP.take(0), false, pitch, fadeInTicks);
    }

    private static Fading play(SoundEvent sound, boolean looping, float pitch, int fadeInTicks) {
        Fading instance = new Fading(sound, looping, pitch, fadeInTicks);
        Minecraft.getInstance().getSoundManager().play(instance);
        return instance;
    }

    private static void fadeOut(@Nullable Fading sound, int ticks) {
        if (sound != null) {
            sound.fadeOut(ticks);
        }
    }

    @SubscribeEvent
    static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        worldLoop = null; // leaving the world stops every sound
        resetRound = null;
        hearsReset = false;
        lastSpeed = Double.NaN;
    }

    /** A sound heard where the listener is, fading in as it starts and out when told. */
    static final class Fading extends AbstractTickableSoundInstance {
        private final int fadeInTicks;
        private int age;
        private int fadeOutTicks = -1;
        private int fadingFor;

        Fading(SoundEvent sound, boolean looping, float pitch, int fadeInTicks) {
            super(sound, SoundSource.PLAYERS, SoundInstance.createUnseededRandom());
            this.looping = looping;
            this.delay = 0;
            this.pitch = pitch;
            this.relative = true; // at the listener
            this.attenuation = Attenuation.NONE;
            this.x = 0;
            this.y = 0;
            this.z = 0;
            this.fadeInTicks = fadeInTicks;
            this.volume = fadeInTicks > 0 ? 0f : 1f;
        }

        void fadeOut(int ticks) {
            if (fadeOutTicks < 0) {
                fadeOutTicks = Math.max(1, ticks);
            }
        }

        @Override
        public void tick() {
            age++;
            float level = fadeInTicks > 0 ? Math.min(1f, age / (float) fadeInTicks) : 1f;
            if (fadeOutTicks >= 0) {
                fadingFor++;
                level *= Math.max(0f, 1f - fadingFor / (float) fadeOutTicks);
                if (fadingFor >= fadeOutTicks) {
                    stop();
                }
            }
            volume = level;
        }

        @Override
        public boolean canStartSilent() {
            return true; // it fades in from nothing
        }
    }
}
