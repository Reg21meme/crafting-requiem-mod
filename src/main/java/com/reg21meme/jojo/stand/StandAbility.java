package com.reg21meme.jojo.stand;

import com.reg21meme.jojo.CraftingRequiem;
import com.reg21meme.jojo.entity.StandEntity;
import java.util.function.IntSupplier;
import java.util.function.ToDoubleFunction;
import javax.annotation.Nullable;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

/**
 * One of a Stand's Z/X/C/V abilities. The server runs it ({@link StandAbilities}); the cooldown starts
 * only if it was actually used.
 *
 * <p>A <b>toggle</b> ability stays on for a while after it is used, and starts its own cooldown (the
 * cooldown is not started when it is used). What else it does is up to its {@link Toggle}: by default
 * (Time Erase) pressing its key again turns it off, the Stand's other abilities and Block can't be used
 * while it is on, and a basic attack turns it off. Epitaph lets everything else go on; Donut Punch's
 * wind-up refuses its own key and the basic attack instead of ending.
 *
 * @param name          its id, e.g. "time_skip"; its name in game is "ability.craftingrequiem.&lt;name&gt;"
 * @param tier          how strong it is
 * @param cooldownTicks ticks before it can be used again (a supplier, so it can come from the config)
 * @param blockBreaker  whether its hits go through Block (see {@link StandCombat})
 * @param action        what it does
 * @param toggle        for a toggle ability: whether it is on, and how to turn it off; null otherwise
 * @param animation     the Stand's animation for it ("animation.&lt;stand&gt;.&lt;animation&gt;", played once
 *                      through {@link com.reg21meme.jojo.entity.StandEntity#playAbility}); null if none
 * @param reach         for an ability that strikes what the user aims at (Donut Punch): how far it reaches, so the
 *                      client reports what is under its crosshair that far out ({@link StandType#aimReach}); null if none
 */
public record StandAbility(String name, AbilityTier tier, IntSupplier cooldownTicks, boolean blockBreaker, Action action,
                           @Nullable Toggle toggle, @Nullable String animation, @Nullable ToDoubleFunction<Player> reach) {

    public StandAbility(String name, AbilityTier tier, IntSupplier cooldownTicks, boolean blockBreaker, Action action) {
        this(name, tier, cooldownTicks, blockBreaker, action, null, null, null);
    }

    public StandAbility(String name, AbilityTier tier, IntSupplier cooldownTicks, boolean blockBreaker, Action action,
                        @Nullable Toggle toggle) {
        this(name, tier, cooldownTicks, blockBreaker, action, toggle, null);
    }

    public StandAbility(String name, AbilityTier tier, IntSupplier cooldownTicks, boolean blockBreaker, Action action,
                        @Nullable Toggle toggle, @Nullable String animation) {
        this(name, tier, cooldownTicks, blockBreaker, action, toggle, animation, null);
    }

    @FunctionalInterface
    public interface Action {
        /** Does the ability. Returns false if it could not be used (then there is no cooldown). */
        boolean use(ServerPlayer player, StandEntity stand, AbilityInput input);
    }

    /**
     * A toggle ability's state. It starts its own cooldown ({@link StandAbilities#startCooldown}): when it
     * ends (Time Erase, Epitaph) or when it is used (Donut Punch).
     */
    public interface Toggle {
        boolean isActive(ServerPlayer player);

        /** Turns it off (the key pressed again, the Stand put away, or something else that ends it). */
        void stop(ServerPlayer player);

        /** Whether pressing its key while it is on turns it off; if not, the press is refused. */
        default boolean keyStopsIt() {
            return true;
        }

        /**
         * Its key pressed again while it is on (if {@link #keyStopsIt}). Turns it off like anything else, unless the
         * key ends it its own way (Universe Reset: V again resets at once; G cancels it).
         */
        default void stopWithKey(ServerPlayer player) {
            stop(player);
        }

        /**
         * Whether, while it is on, the Stand's ability in {@code slot} is refused even though it {@linkplain #blocksOthers
         * blocks nothing else} (Accelerated World and Universe Reset refuse each other).
         */
        default boolean refuses(AbilitySlot slot) {
            return false;
        }

        /** Whether the Stand's other abilities and Block are refused while it is on. */
        default boolean blocksOthers() {
            return true;
        }

        /**
         * Whether a basic attack turns it off (and then goes ahead). If not, and it {@link #blocksOthers},
         * the basic attack is refused while it is on; otherwise the two go on together.
         */
        default boolean attackStopsIt() {
            return true;
        }
    }

    public boolean isToggle() {
        return toggle != null;
    }

    public Component displayName() {
        return Component.translatable("ability." + CraftingRequiem.MODID + "." + name);
    }
}
