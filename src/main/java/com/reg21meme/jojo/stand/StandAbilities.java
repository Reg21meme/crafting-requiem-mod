package com.reg21meme.jojo.stand;

import com.reg21meme.jojo.config.ModCommonConfig;
import com.reg21meme.jojo.entity.StandEntity;
import com.reg21meme.jojo.stand.madeinheaven.UniverseReset;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/**
 * Runs a Stand's Z/X/C/V abilities on the server. The client only says which key was pressed (and
 * which movement keys were held); everything is checked here.
 *
 * <p>An ability works only while the player's Stand is out (not going back in) and off cooldown.
 * Unlike the mouse, it doesn't matter what is in the player's hand. With the {@code abilityCooldowns}
 * config off, cooldowns are neither checked nor started.
 *
 * <p>A toggle ability ({@link StandAbility#toggle}) stays on for a while. Its {@link StandAbility.Toggle}
 * says whether its own key turns it off, whether the Stand's other abilities are refused meanwhile and
 * whether attacking turns it off ({@link #stopTogglesOnAttack}). Putting the Stand away turns every one
 * off ({@link #stopToggles}).
 */
public final class StandAbilities {
    private StandAbilities() {}

    public enum Result {
        USED,
        /** A toggle ability that was on was turned off by its key. */
        STOPPED,
        /** The player has no Stand, their Stand has nothing in that slot, or they are dead or spectating. */
        NO_ABILITY,
        /** The Stand is not out. */
        NOT_SUMMONED,
        ON_COOLDOWN,
        /** Another ability (a toggle) is on and doesn't allow it. */
        BLOCKED,
        /** The ability could not be used right now (e.g. no room); no cooldown. */
        FAILED
    }

    public static Result use(ServerPlayer player, AbilitySlot slot, AbilityInput input) {
        StandType type = StandManager.getStand(player).orElse(null);
        StandAbility ability = type == null ? null : type.ability(slot).orElse(null);
        if (ability == null || player.isSpectator() || !player.isAlive()) {
            return Result.NO_ABILITY;
        }
        if (Stun.isStunned(player)) {
            player.displayClientMessage(Component.translatable("message.craftingrequiem.stunned"), true);
            return Result.BLOCKED;
        }
        if (UniverseReset.isSlowed(player)) { // nearly frozen by someone else's Universe Reset
            player.displayClientMessage(Component.translatable("message.craftingrequiem.universe_reset_slowed"), true);
            return Result.BLOCKED;
        }
        if (ability.isToggle() && ability.toggle().isActive(player)) {
            if (ability.toggle().keyStopsIt()) {
                ability.toggle().stopWithKey(player);
                return Result.STOPPED;
            }
            showBlocked(player, ability);
            return Result.BLOCKED;
        }
        Optional<StandAbility> active = activeToggle(player);
        if (active.isPresent()) {
            showBlocked(player, active.get());
            return Result.BLOCKED;
        }
        for (StandAbility other : type.abilities().values()) { // e.g. no Accelerated World during Universe Reset
            if (other != ability && other.isToggle() && other.toggle().refuses(slot) && other.toggle().isActive(player)) {
                showBlocked(player, other);
                return Result.BLOCKED;
            }
        }
        StandEntity stand = StandManager.getSummoned(player);
        if (stand == null || stand.isRetracting()) {
            player.displayClientMessage(Component.translatable("message.craftingrequiem.stand_not_out"), true);
            return Result.NOT_SUMMONED;
        }
        StandData data = StandManager.data(player);
        long now = player.level().getGameTime();
        long left = data.cooldownReadyAt(slot) - now;
        if (ModCommonConfig.ABILITY_COOLDOWNS.get() && left > 0) {
            showCooldown(player, ability.displayName(), left);
            return Result.ON_COOLDOWN;
        }
        if (!ability.action().use(player, stand, input)) {
            return Result.FAILED;
        }
        if (!ability.isToggle()) { // a toggle starts its own cooldown
            startCooldown(player, slot);
        } else if (ability.toggle().attackStopsIt()) {
            StandCombat.forgetEarlierAttacks(player); // only a click made from now on ends it (Time Erase)
        }
        return Result.USED;
    }

    private static void showBlocked(ServerPlayer player, StandAbility during) {
        player.displayClientMessage(Component.translatable("message.craftingrequiem.ability_blocked", during.displayName()), true);
    }

    /** Starts the cooldown of the player's ability in {@code slot} (unless cooldowns are off in the config). */
    public static void startCooldown(ServerPlayer player, AbilitySlot slot) {
        if (!ModCommonConfig.ABILITY_COOLDOWNS.get()) {
            return;
        }
        StandManager.getStand(player).flatMap(type -> type.ability(slot)).ifPresent(ability ->
                StandManager.data(player).setCooldownReadyAt(slot,
                        player.level().getGameTime() + ability.cooldownTicks().getAsInt()));
    }

    /** Sets the cooldown of the player's ability in {@code slot} to {@code ticks} from now (unless cooldowns are off). */
    public static void setCooldown(ServerPlayer player, AbilitySlot slot, int ticks) {
        if (ModCommonConfig.ABILITY_COOLDOWNS.get()) {
            StandManager.data(player).setCooldownReadyAt(slot, player.level().getGameTime() + ticks);
        }
    }

    /** "&lt;name&gt; is ready in N.Ns" on the action bar (one line, which replaces whatever was there). */
    public static void showCooldown(ServerPlayer player, Component name, long ticksLeft) {
        player.displayClientMessage(Component.translatable("message.craftingrequiem.ability_cooldown",
                name, String.format(Locale.ROOT, "%.1f", ticksLeft / 20.0)), true);
    }

    /** The player's toggle ability that is on and refuses everything else (Time Erase, a Donut Punch wind-up), if any. */
    public static Optional<StandAbility> activeToggle(ServerPlayer player) {
        return StandManager.getStand(player).flatMap(type -> type.abilities().values().stream()
                .filter(ability -> ability.isToggle() && ability.toggle().blocksOthers() && ability.toggle().isActive(player))
                .findFirst());
    }

    /** Turns off the toggle abilities that a basic attack ends (Time Erase). */
    public static void stopTogglesOnAttack(ServerPlayer player) {
        StandManager.getStand(player).ifPresent(type -> {
            for (StandAbility ability : type.abilities().values()) {
                if (ability.isToggle() && ability.toggle().attackStopsIt() && ability.toggle().isActive(player)) {
                    ability.toggle().stop(player);
                }
            }
        });
    }

    /** Turns off every toggle ability the player has on (they attacked, put their Stand away, ...). */
    public static void stopToggles(ServerPlayer player) {
        StandManager.getStand(player).ifPresent(type -> {
            for (Map.Entry<AbilitySlot, StandAbility> entry : type.abilities().entrySet()) {
                StandAbility ability = entry.getValue();
                if (ability.isToggle() && ability.toggle().isActive(player)) {
                    ability.toggle().stop(player);
                }
            }
        });
    }

    /** Makes every ability of the player usable again at once. */
    public static void resetCooldowns(ServerPlayer player) {
        StandManager.data(player).clearCooldowns();
    }
}
