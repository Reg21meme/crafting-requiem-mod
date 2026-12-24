package com.reg21meme.jojo.stand;

import java.util.List;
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
    private StandSounds() {}

    /** The player's own voice: everyone in range hears it, Stand user or not. Does nothing for null. */
    public static void playVoice(ServerPlayer speaker, @Nullable SoundTakes voice) {
        playForEveryone(speaker, voice);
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
