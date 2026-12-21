package com.reg21meme.jojo.stand;

import com.reg21meme.jojo.config.ModCommonConfig;
import com.reg21meme.jojo.entity.StandEntity;
import com.reg21meme.jojo.network.SyncStandDataPayload;
import com.reg21meme.jojo.registry.ModAttachments;
import java.util.Optional;
import javax.annotation.Nullable;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.network.PacketDistributor;

/** Server-side rules for owning and summoning Stands. */
public final class StandManager {
    private StandManager() {}

    public static StandData data(Player player) {
        return player.getData(ModAttachments.STAND_DATA);
    }

    public static Optional<StandType> getStand(Player player) {
        return data(player).standType();
    }

    /** Gives the player a Stand, replacing any Stand they had. */
    public static void giveStand(ServerPlayer player, StandType type) {
        StandAbilities.stopToggles(player);
        removeSummoned(player);
        data(player).setStandId(type.id());
        data(player).clearCooldowns();
        sync(player);
    }

    /** Takes the player's Stand away. */
    public static void clearStand(ServerPlayer player) {
        StandAbilities.stopToggles(player);
        removeSummoned(player);
        data(player).setStandId(null);
        data(player).clearCooldowns();
        sync(player);
    }

    /** Summons the player's Stand, or puts it away if it is out. Returns false if they have no Stand, spectate or are dead. */
    public static boolean toggleSummon(ServerPlayer player) {
        Optional<StandType> type = getStand(player);
        if (type.isEmpty() || player.isSpectator() || !player.isAlive()) {
            // a spectator's Stand would vanish at once (after its summon sounds), and the dead can't call one
            return false;
        }
        StandEntity current = getSummoned(player);
        if (current != null && !current.isRetracting()) {
            StandAbilities.stopToggles(player); // e.g. putting King Crimson away ends Time Erase
            current.retract();
            if (ModCommonConfig.STAND_UNSUMMON_EFFECT.get()) {
                // follows the player: the Stand is gone before the sound ends
                StandSounds.playStandSound(player, type.get().sounds().unsummonEffect());
            }
            return true;
        }
        if (current != null) {
            current.discard(); // pressed again while it was going back in: bring a new one straight out
        }
        StandEntity stand = StandEntity.summon(player, type.get());
        data(player).setSummonedEntityId(stand.getId());
        // voice and effect start together, on the tick the Stand appears
        if (ModCommonConfig.STAND_SUMMON_VOICE.get()) {
            StandSounds.playVoice(player, type.get().sounds().summonVoice());
        }
        if (ModCommonConfig.STAND_SUMMON_EFFECT.get()) {
            // follows the Stand, so it stops if the Stand is put away before it ends
            StandSounds.playStandSound(stand, type.get().sounds().summonEffect());
        }
        return true;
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

    /** Sends the player's Stand data to their own client (which uses it to decide who can see Stands). */
    public static void sync(ServerPlayer player) {
        SyncStandDataPayload payload = new SyncStandDataPayload(Optional.ofNullable(data(player).standId()));
        if (player.connection != null && player.connection.hasChannel(payload)) {
            PacketDistributor.sendToPlayer(player, payload);
        }
    }
}
