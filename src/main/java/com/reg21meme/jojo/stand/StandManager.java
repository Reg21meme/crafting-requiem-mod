package com.reg21meme.jojo.stand;

import com.reg21meme.jojo.config.ModCommonConfig;
import com.reg21meme.jojo.entity.StandEntity;
import com.reg21meme.jojo.network.SyncStandDataPayload;
import com.reg21meme.jojo.registry.ModAttachments;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.network.PacketDistributor;

/** Server-side rules for owning and summoning Stands. */
public final class StandManager {
    /** Longer than any summon or put-away sound (the longest, a summon voice, is 2.9 s): older ones are over. */
    private static final int SOUNDS_LAST_TICKS = 80;
    /** Past anyone who could hear a summon sound (16 blocks), in case they moved off a little. */
    private static final double STOP_RANGE = 48;

    /** When each player's summon key works again (game time, the same in every dimension). */
    private static final Map<UUID, Long> SUMMON_KEY_READY = new HashMap<>();
    /** The sounds each player's last summon or put-away played, and when: the next one cuts them off. */
    private static final Map<UUID, PlayedSounds> LAST_SOUNDS = new HashMap<>();

    private record PlayedSounds(long gameTime, List<SoundEvent> sounds) {}

    private StandManager() {}

    public static StandData data(Player player) {
        return player.getData(ModAttachments.STAND_DATA);
    }

    public static Optional<StandType> getStand(Player player) {
        return data(player).standType();
    }

    /**
     * Gives the player a Stand, replacing any Stand they had. Cooldowns are kept per Stand ({@link StandData}): the new
     * one has whatever it had left from the last time they had it, and the old one's keep running for when they
     * switch back. {@code /jojo stand cooldowns reset} clears them.
     */
    public static void giveStand(ServerPlayer player, StandType type) {
        StandAbilities.stopToggles(player);
        removeSummoned(player);
        data(player).setStandId(type.id());
        sync(player);
    }

    /** Takes the player's Stand away. Its cooldowns keep running, for if they take it in again. */
    public static void clearStand(ServerPlayer player) {
        StandAbilities.stopToggles(player);
        removeSummoned(player);
        data(player).setStandId(null);
        sync(player);
    }

    /**
     * The summon key (G): {@link #toggleSummon}, unless the key was used less than
     * {@code standSummonKeyCooldownTicks} ago (then "&lt;Stand&gt; is ready in Ns" and nothing happens), so it can't
     * be spammed. Only a press that summoned or put away the Stand starts that wait.
     */
    public static boolean pressSummonKey(ServerPlayer player) {
        long now = player.serverLevel().getGameTime();
        Long ready = SUMMON_KEY_READY.get(player.getUUID());
        if (ready != null && now < ready) {
            getStand(player).ifPresent(type -> StandAbilities.showCooldown(player, type.displayName(), ready - now));
            return false;
        }
        if (!toggleSummon(player)) {
            return false;
        }
        SUMMON_KEY_READY.put(player.getUUID(), now + ModCommonConfig.STAND_SUMMON_KEY_COOLDOWN_TICKS.get());
        return true;
    }

    /** Summons the player's Stand, or puts it away if it is out. Returns false if they have no Stand, spectate or are dead. */
    public static boolean toggleSummon(ServerPlayer player) {
        Optional<StandType> type = getStand(player);
        if (type.isEmpty() || player.isSpectator() || !player.isAlive()) {
            // a spectator's Stand would vanish at once (after its summon sounds), and the dead can't call one
            return false;
        }
        cutLastSounds(player); // the new sounds never play over the last summon's or put-away's
        StandType.Sounds sounds = type.get().sounds();
        List<SoundEvent> played = new ArrayList<>();
        StandEntity current = getSummoned(player);
        if (current != null && !current.isRetracting()) {
            StandAbilities.stopToggles(player); // e.g. putting King Crimson away ends Time Erase
            current.retract();
            if (ModCommonConfig.STAND_UNSUMMON_EFFECT.get() && sounds.unsummonEffect() != null) {
                // follows the player: the Stand is gone before the sound ends
                SoundEvent effect = sounds.unsummonEffect().next(player.getRandom());
                StandSounds.playStandSound(player, effect, 1f, 1f);
                played.add(effect);
            }
            rememberSounds(player, played);
            return true;
        }
        if (current != null) {
            current.discard(); // pressed again while it was going back in: bring a new one straight out
        }
        StandEntity stand = StandEntity.summon(player, type.get());
        data(player).setSummonedEntityId(stand.getId());
        // voice and effect start together, on the tick the Stand appears
        if (ModCommonConfig.STAND_SUMMON_VOICE.get() && sounds.summonVoice() != null) {
            SoundEvent voice = sounds.summonVoice().next(player.getRandom());
            StandSounds.playForEveryone(player, voice); // the user's voice: everyone nearby hears it
            played.add(voice);
        }
        if (ModCommonConfig.STAND_SUMMON_EFFECT.get() && sounds.summonEffect() != null) {
            // follows the Stand, so it stops if the Stand is put away before it ends
            SoundEvent effect = sounds.summonEffect().next(player.getRandom());
            StandSounds.playStandSound(stand, effect, 1f, 1f);
            played.add(effect);
        }
        rememberSounds(player, played);
        return true;
    }

    /** Forgets a player who left: when their summon key works again and the sounds it last played. */
    public static void forget(ServerPlayer player) {
        SUMMON_KEY_READY.remove(player.getUUID());
        LAST_SOUNDS.remove(player.getUUID());
    }

    private static void rememberSounds(ServerPlayer player, List<SoundEvent> sounds) {
        LAST_SOUNDS.put(player.getUUID(), new PlayedSounds(player.serverLevel().getGameTime(), List.copyOf(sounds)));
    }

    /**
     * Stops what the player's last summon or put-away still plays, for everyone who could hear it. A stop goes by the
     * sound (the take), so another player's summon nearby that played the very same take at the same time is cut too.
     */
    private static void cutLastSounds(ServerPlayer player) {
        PlayedSounds last = LAST_SOUNDS.remove(player.getUUID());
        if (last == null || player.serverLevel().getGameTime() - last.gameTime() > SOUNDS_LAST_TICKS) {
            return; // long over
        }
        for (ServerPlayer listener : player.serverLevel().players()) {
            if (listener.distanceToSqr(player) <= STOP_RANGE * STOP_RANGE) {
                for (SoundEvent sound : last.sounds()) {
                    StandSounds.stopFor(listener, sound);
                }
            }
        }
    }

    /** The player's summoned Stand in their current level, if any. */
    @Nullable
    public static StandEntity getSummoned(ServerPlayer player) {
        int id = data(player).summonedEntityId();
        if (id < 0) {
            return null;
        }
        if (player.serverLevel().getEntity(id) instanceof StandEntity stand && !stand.isRemoved() && stand.isOwnedBy(player)) {
            return stand;
        }
        return null;
    }

    private static void removeSummoned(ServerPlayer player) {
        StandEntity stand = getSummoned(player);
        if (stand != null) {
            stand.discard();
        }
        data(player).setSummonedEntityId(-1);
    }

    /**
     * Sends the player's Stand data to their own client (which uses it to decide who can see Stands, and the Stand
     * Compendium to show the Stands they have had).
     */
    public static void sync(ServerPlayer player) {
        StandData data = data(player);
        SyncStandDataPayload payload = new SyncStandDataPayload(Optional.ofNullable(data.standId()),
                List.copyOf(data.knownStands()));
        if (player.connection != null && player.connection.hasChannel(payload)) {
            PacketDistributor.sendToPlayer(player, payload);
        }
    }
}
