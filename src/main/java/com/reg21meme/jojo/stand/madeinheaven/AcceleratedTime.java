package com.reg21meme.jojo.stand.madeinheaven;

import com.reg21meme.jojo.CraftingRequiem;
import com.reg21meme.jojo.config.ModCommonConfig;
import com.reg21meme.jojo.entity.StandEntity;
import com.reg21meme.jojo.stand.MovementBoosts;
import com.reg21meme.jojo.stand.StandManager;
import com.reg21meme.jojo.stand.StandPassive;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

/**
 * Made in Heaven's passive: while they have it (out or put away), its user moves {@code madeInHeavenSpeedBonus} faster (1.5 = 2.5x the
 * speed; {@code acceleratedWorldSpeedBonus}, 7.5x, during {@link AcceleratedWorld}, and
 * {@code universeResetSpeedBonus}, 7.5x, during {@link UniverseReset}) and jumps {@code madeInHeavenJumpBonus}
 * blocks higher. While C or V is on, its Stand also has its user leave a light blue trail ({@link StandEntity#setSpeedTrail}).
 * Attribute modifiers, so there are no particles; the
 * field of view ignores the extra speed (client {@code StandSpeedFov}).
 */
public final class AcceleratedTime implements StandPassive {
    public static final AcceleratedTime PASSIVE = new AcceleratedTime();
    public static final ResourceLocation SPEED_ID = CraftingRequiem.id("accelerated_time_speed");
    public static final ResourceLocation JUMP_ID = CraftingRequiem.id("accelerated_time_jump");

    private AcceleratedTime() {}

    @Override
    public String name() {
        return "accelerated_time";
    }

    @Override
    public void update(ServerPlayer player, boolean on) {
        double has = MovementBoosts.speedBonus(player, SPEED_ID);
        if (on) {
            double wanted = ModCommonConfig.MADE_IN_HEAVEN_SPEED_BONUS.get(); // 2.5x
            if (AcceleratedWorld.isActive(player)) { // 7.5x during Accelerated World
                wanted = Math.max(wanted, ModCommonConfig.ACCELERATED_WORLD_SPEED_BONUS.get());
            }
            if (UniverseReset.isActive(player)) { // and during Universe Reset
                wanted = Math.max(wanted, ModCommonConfig.UNIVERSE_RESET_SPEED_BONUS.get());
            }
            if (has != wanted) { // just summoned, Accelerated World started or ended, or the speed setting changed
                MovementBoosts.add(player, SPEED_ID, wanted, JUMP_ID, ModCommonConfig.MADE_IN_HEAVEN_JUMP_BONUS.get());
            }
            StandEntity stand = StandManager.getSummoned(player);
            if (stand != null) { // a light blue trail behind them while C or V speeds them up (the user's ask)
                stand.setSpeedTrail(AcceleratedWorld.isActive(player) || UniverseReset.isActive(player));
            }
        } else if (has >= 0) {
            MovementBoosts.remove(player, SPEED_ID, JUMP_ID);
        }
    }
}
