package com.reg21meme.jojo.item;

import com.reg21meme.jojo.CraftingRequiem;
import com.reg21meme.jojo.config.ModCommonConfig;
import com.reg21meme.jojo.network.SyncOmamoriPayload;
import com.reg21meme.jojo.registry.ModAttachments;
import com.reg21meme.jojo.stand.StandCombat;
import java.util.List;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * The Omamori's job (the anti-Wonder of U charm in FUTURE_STAND_IDEAS.md): while a player holds one in the main hand,
 * the mob or player they look at (within {@code omamoriReach}, not through walls) is outlined green if they protect it,
 * red if not (client: {@code client/OmamoriClient}), and right click switches it, said on the action bar.
 *
 * <p>Each player keeps their own list ({@link OmamoriData}), so a mark only counts against the Wonder of U of whoever
 * made it: a friend mark, not a counter item. It isn't used up, and it's kept by UUID, through relogs and deaths on
 * both sides. Every omamori does it. Nothing reads it yet: Wonder of U, which will skip whoever its user protects
 * ({@link #protects}), isn't built.
 */
@EventBusSubscriber(modid = CraftingRequiem.MODID)
public final class Omamori {
    /** How much further than {@code omamoriReach} the server takes a mark the client asked for (the target moves on). */
    public static final double SLACK = 2.0;

    private Omamori() {}

    /** Whether {@code marker} protects {@code target} with an Omamori. Works on both sides (a client knows its own). */
    public static boolean protects(Player marker, Entity target) {
        return marker.getData(ModAttachments.OMAMORI).protects(target.getUUID());
    }

    /** Whether the player holds an omamori in their main hand (the hand it works in). */
    public static boolean isHeld(Player player) {
        return player.getMainHandItem().getItem() instanceof OmamoriItem;
    }

    /** Whom an Omamori can mark: a living mob or player the marker can see, not themselves, an armor stand or a Stand. */
    public static boolean canMark(Player marker, Entity entity) {
        return entity instanceof LivingEntity && !(entity instanceof ArmorStand) && entity != marker && entity.isAlive()
                && !entity.isSpectator() && entity.isPickable() && !entity.isInvisibleTo(marker);
    }

    public static double reach() {
        return ModCommonConfig.OMAMORI_REACH.get();
    }

    /** The mob or player the player looks at, the first along their line of sight within reach, or null. Both sides. */
    @Nullable
    public static LivingEntity findTarget(Player player) {
        return StandCombat.findTarget(player, reach(), entity -> canMark(player, entity)) instanceof LivingEntity living
                ? living : null;
    }

    /** The client's right click: switches the mark on the entity it outlined, if the player still can. */
    public static void handleToggle(ServerPlayer player, int entityId) {
        if (!player.isAlive() || player.isSpectator() || !isHeld(player)) {
            return;
        }
        Entity entity = player.level().getEntity(entityId);
        if (!(entity instanceof LivingEntity target) || !canMark(player, target)) {
            return;
        }
        double range = reach() + SLACK;
        if (target.getBoundingBox().inflate(target.getPickRadius()).distanceToSqr(player.getEyePosition()) > range * range) {
            return;
        }
        toggle(player, target);
    }

    /** Protects {@code target} if the player didn't, else stops; tells them on the action bar. Returns the new state. */
    public static boolean toggle(ServerPlayer player, LivingEntity target) {
        boolean protectedNow = player.getData(ModAttachments.OMAMORI).toggle(target.getUUID());
        sync(player);
        player.displayClientMessage(protectedNow
                ? Component.translatable("message.craftingrequiem.omamori.protected", target.getDisplayName())
                        .withStyle(ChatFormatting.GREEN)
                : Component.translatable("message.craftingrequiem.omamori.not_protected", target.getDisplayName())
                        .withStyle(ChatFormatting.RED), true);
        return protectedNow;
    }

    /** Sends the player's list to their own client (GameTest mock players have no channel). */
    public static void sync(ServerPlayer player) {
        SyncOmamoriPayload payload = new SyncOmamoriPayload(player.getData(ModAttachments.OMAMORI).ids());
        if (player.connection != null && player.connection.hasChannel(payload)) {
            PacketDistributor.sendToPlayer(player, payload);
        }
    }

    /** The client: what the server sent, kept on the local player like the server keeps it. */
    public static void setOnClient(Player player, List<UUID> ids) {
        player.getData(ModAttachments.OMAMORI).set(ids);
    }

    // a new client player (login, respawn, another dimension) starts with an empty copy
    @SubscribeEvent
    static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            sync(player);
        }
    }

    @SubscribeEvent
    static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            sync(player);
        }
    }

    @SubscribeEvent
    static void onChangeDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            sync(player);
        }
    }
}
