package com.reg21meme.jojo.stand;

import com.reg21meme.jojo.CraftingRequiem;
import com.reg21meme.jojo.entity.StandEntity;
import com.reg21meme.jojo.registry.ModStands;
import java.util.List;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * Turns Stand passives on while their Stand is out and off otherwise. Checked every tick for every player, so a
 * passive also goes away however the Stand does: put away (as soon as it starts going back in), cleared, swapped for
 * another Stand, its user dying or changing dimension.
 */
@EventBusSubscriber(modid = CraftingRequiem.MODID)
public final class StandPassives {
    /** Every passive of every Stand (filled on first use, once the registry is complete). */
    private static List<StandPassive> all;

    private StandPassives() {}

    /** Whether the player's Stand is out now: summoned, not going back in, and they're alive. */
    public static boolean isOut(ServerPlayer player) {
        StandEntity stand = StandManager.getSummoned(player);
        return stand != null && !stand.isRetracting() && player.isAlive();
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
            boolean out = type != null && isOut(player);
            for (StandPassive passive : all) {
                passive.update(player, out && type.passives().contains(passive));
            }
        }
    }
}
