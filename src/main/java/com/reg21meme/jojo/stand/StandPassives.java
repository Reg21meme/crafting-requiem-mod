package com.reg21meme.jojo.stand;

import com.reg21meme.jojo.CraftingRequiem;
import com.reg21meme.jojo.registry.ModStands;
import java.util.List;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * Turns Stand passives on while their user has the Stand, out or put away (the user's ask), and is alive, and off
 * otherwise. Checked every tick for every player, so a passive also goes away when the Stand is cleared or swapped
 * for another, and while its user is dead or a spectator.
 */
@EventBusSubscriber(modid = CraftingRequiem.MODID)
public final class StandPassives {
    /** Every passive of every Stand (filled on first use, once the registry is complete). */
    private static List<StandPassive> all;

    private StandPassives() {}

    /** Whether the player's passives can be on now: they're alive and not a spectator. */
    public static boolean canHavePassives(ServerPlayer player) {
        return player.isAlive() && !player.isSpectator();
    }

    /** From the server tick, not each player's own: GameTest mock players don't run their own tick. */
    @SubscribeEvent
    static void onServerTick(ServerTickEvent.Post event) {
        if (all == null) {
            all = ModStands.REGISTRY.stream().flatMap(type -> type.passives().stream()).distinct().toList();
        }
        if (all.isEmpty()) {
            return;
        }
        for (ServerPlayer player : event.getServer().getPlayerList().getPlayers()) {
            StandType type = StandManager.getStand(player).orElse(null);
            boolean has = type != null && canHavePassives(player);
            for (StandPassive passive : all) {
                passive.update(player, has && type.passives().contains(passive));
            }
        }
    }
}
