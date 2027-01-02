package com.reg21meme.jojo.stand;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;
import javax.annotation.Nullable;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.game.ClientboundSoundEntityPacket;
import net.minecraft.network.protocol.game.ClientboundStopSoundPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/**
 * Who hears which sound. Like seeing Stands, hearing them is only for Stand users:
 * <ul>
 *   <li>{@link #playVoice}: the user's own voice (calling the Stand out). Everyone nearby hears it.</li>
 *   <li>{@link #playStandSound}: a sound the Stand itself makes (e.g. its summon sound). Only players
 *       who have a Stand hear it; everyone else hears nothing.</li>
 * </ul>
 * Both follow the entity that makes them. When a sound has several takes, the server picks one
 * ({@link SoundTakes}: never the same one twice in a row), so every listener hears the same take.
 */
public final class StandSounds {
    /** What each player last said ({@link #playVoice}, {@link #playWithTheFloor}), by UUID. */
    private static final Map<UUID, Said> SAID = new HashMap<>();
    /** How long after a line it may still be playing, so saying one with the floor cuts it (past any line's length). */
    private static final int LINE_MAX_TICKS = 200;
    /** How far from the speaker a line that is cut off is stopped (past any line's range). */
    private static final double CUT_RANGE = 48;

    /** Sounds a player said at a game time, and until when they have the floor (the time they said them for none). */
    private record Said(List<SoundEvent> sounds, long at, long floorUntil) {}

    private StandSounds() {}

    /**
     * The player's own voice: everyone in range hears it, Stand user or not. Does nothing for null, or while a line of
     * theirs has the floor ({@link #isHeldOff}). Returns the take played, or null.
     */
    @Nullable
    public static SoundEvent playVoice(ServerPlayer speaker, @Nullable SoundTakes voice) {
        if (voice == null || isHeldOff(speaker)) {
            return null;
        }
        SoundEvent take = voice.next(speaker.getRandom());
        playForEveryone(speaker, take);
        long now = speaker.serverLevel().getGameTime();
        SAID.put(speaker.getUUID(), new Said(List.of(take), now, now));
        return take;
    }

    /**
     * The player's own voice, following them, for only the players in range that {@code hears} lets hear it (Stand user
     * or not): a line that mustn't give them away to someone they are hidden from. Skipped like {@link #playVoice}.
     */
    public static void playVoice(ServerPlayer speaker, SoundTakes voice, Predicate<ServerPlayer> hears) {
        if (isHeldOff(speaker)) {
            return;
        }
        SoundEvent take = voice.next(speaker.getRandom());
        Holder<SoundEvent> holder = BuiltInRegistries.SOUND_EVENT.wrapAsHolder(take);
        ClientboundSoundEntityPacket packet = new ClientboundSoundEntityPacket(
                holder, SoundSource.PLAYERS, speaker, 1f, 1f, speaker.getRandom().nextLong());
        double range = take.getRange(1f);
        for (ServerPlayer listener : speaker.serverLevel().players()) {
            if (listener.distanceToSqr(speaker) <= range * range && hears.test(listener)) {
                listener.connection.send(packet);
            }
        }
        long now = speaker.serverLevel().getGameTime();
        SAID.put(speaker.getUUID(), new Said(List.of(take), now, now));
    }

    /**
     * Sounds that have the floor (Universe Reset's lines, the user's ask: nothing of theirs plays over them): everyone in
     * range hears them, and for {@code ticks} (as long as they play) the speaker's other lines are skipped. A line they
     * are still saying is cut off first, for everyone near.
     */
    public static void playWithTheFloor(ServerPlayer speaker, int ticks, SoundTakes... sounds) {
        cutLastLine(speaker);
        List<SoundEvent> takes = new ArrayList<>();
        for (SoundTakes sound : sounds) {
            SoundEvent take = sound.next(speaker.getRandom());
            playForEveryone(speaker, take);
            takes.add(take);
        }
        long now = speaker.serverLevel().getGameTime();
        SAID.put(speaker.getUUID(), new Said(List.copyOf(takes), now, now + ticks));
    }

    /**
     * Whether a line of the speaker's has the floor ({@link #playWithTheFloor}) and is still playing: their other lines
     * (and the sounds that go with one) wait it out, skipped.
     */
    public static boolean isHeldOff(ServerPlayer speaker) {
        Said said = SAID.get(speaker.getUUID());
        return said != null && said.floorUntil() > speaker.serverLevel().getGameTime();
    }

    /** Forgets a player who left. */
    public static void forget(ServerPlayer player) {
        SAID.remove(player.getUUID());
    }

    /**
     * Stops what the speaker last said, if it may still be playing, for everyone who could hear it. A stop goes by the
     * sound (the take), so the very same take said by someone else nearby is cut too.
     */
    private static void cutLastLine(ServerPlayer speaker) {
        Said said = SAID.remove(speaker.getUUID());
        ServerLevel level = speaker.serverLevel();
        if (said == null || level.getGameTime() - said.at() > LINE_MAX_TICKS) {
            return; // long over
        }
        for (ServerPlayer listener : level.players()) {
            if (listener.distanceToSqr(speaker) <= CUT_RANGE * CUT_RANGE) {
                said.sounds().forEach(sound -> stopFor(listener, sound));
            }
        }
    }

    /**
     * A sound everyone in range hears, Stand user or not, following {@code source}: voices, and combat
     * sounds such as a chop landing or a hit on a guard. Does nothing for null.
     */
    public static void playForEveryone(Entity source, @Nullable SoundTakes sound) {
        if (sound != null) {
            playForEveryone(source, sound.next(source.getRandom()));
        }
    }

    /** One particular sound (a take chosen by the caller), following {@code source}: everyone nearby hears it. */
    public static void playForEveryone(Entity source, SoundEvent sound) {
        if (!source.level().isClientSide) {
            source.level().playSound(null, source, sound, SoundSource.PLAYERS, 1f, 1f);
        }
    }

    /** A sound made by a Stand, following {@code source}: only Stand users hear it. Does nothing for null. */
    public static void playStandSound(Entity source, @Nullable SoundTakes sound) {
        if (sound != null) {
            playStandSound(source, sound.next(source.getRandom()), 1f, 1f);
        }
    }

    /** A sound made by a Stand: only Stand users in range hear it. */
    public static void playStandSound(Entity source, SoundEvent sound, float volume, float pitch) {
        if (!(source.level() instanceof ServerLevel level)) {
            return;
        }
        Holder<SoundEvent> holder = BuiltInRegistries.SOUND_EVENT.wrapAsHolder(sound);
        ClientboundSoundEntityPacket packet = new ClientboundSoundEntityPacket(
                holder, SoundSource.PLAYERS, source, volume, pitch, level.getRandom().nextLong());
        for (ServerPlayer listener : standUsersInRange(level, source.position(), sound.getRange(volume))) {
            listener.connection.send(packet);
        }
    }

    /** A sound made by a Stand, following {@code source}: only the Stand users in range that {@code hears} lets hear it. */
    public static void playStandSound(Entity source, SoundTakes sound, Predicate<ServerPlayer> hears) {
        if (!(source.level() instanceof ServerLevel level)) {
            return;
        }
        SoundEvent take = sound.next(source.getRandom());
        Holder<SoundEvent> holder = BuiltInRegistries.SOUND_EVENT.wrapAsHolder(take);
        ClientboundSoundEntityPacket packet = new ClientboundSoundEntityPacket(
                holder, SoundSource.PLAYERS, source, 1f, 1f, level.getRandom().nextLong());
        for (ServerPlayer listener : standUsersInRange(level, source.position(), take.getRange(1f))) {
            if (hears.test(listener)) {
                listener.connection.send(packet);
            }
        }
    }

    /** A sound only {@code listener} hears, following them: one that goes with something on their own screen. */
    public static void playTo(ServerPlayer listener, SoundEvent sound) {
        Holder<SoundEvent> holder = BuiltInRegistries.SOUND_EVENT.wrapAsHolder(sound);
        listener.connection.send(new ClientboundSoundEntityPacket(
                holder, SoundSource.PLAYERS, listener, 1f, 1f, listener.getRandom().nextLong()));
    }

    /** Stops {@code sound} for {@code listener} (every playing copy of it in the players' sound category). */
    public static void stopFor(ServerPlayer listener, SoundEvent sound) {
        listener.connection.send(new ClientboundStopSoundPacket(sound.getLocation(), SoundSource.PLAYERS));
    }

    /** The players within {@code range} of {@code pos} who have a Stand. */
    public static List<ServerPlayer> standUsersInRange(ServerLevel level, Vec3 pos, double range) {
        return level.players().stream()
                .filter(player -> player.distanceToSqr(pos) <= range * range)
                .filter(player -> StandManager.getStand(player).isPresent())
                .toList();
    }
}
