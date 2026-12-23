package com.reg21meme.jojo.stand;

import com.reg21meme.jojo.CraftingRequiem;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;

/**
 * Extra speed and jump height for a Stand's user (Time Erase, Made in Heaven's Accelerated Time). Done with attribute
 * modifiers rather than potion effects, so there are no particles. The modifiers are transient: never saved.
 */
public final class MovementBoosts {
    private MovementBoosts() {}

    /**
     * Makes the player {@code speedBonus} faster (1.0 = +100%, on top of everything else) and jump {@code jumpBlocks}
     * blocks higher, under the given modifier ids (replacing whatever was there under them).
     */
    public static void add(ServerPlayer player, ResourceLocation speedId, double speedBonus,
                           ResourceLocation jumpId, double jumpBlocks) {
        AttributeInstance speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed != null) {
            speed.removeModifier(speedId);
            speed.addTransientModifier(new AttributeModifier(speedId, speedBonus, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        }
        AttributeInstance jump = player.getAttribute(Attributes.JUMP_STRENGTH);
        if (jump != null) {
            jump.removeModifier(jumpId);
            double gravity = player.getAttributeValue(Attributes.GRAVITY);
            double strength = jump.getValue();
            double higher = strengthForHeight(jumpHeight(strength, gravity) + jumpBlocks, gravity);
            jump.addTransientModifier(new AttributeModifier(jumpId, higher - strength, AttributeModifier.Operation.ADD_VALUE));
        }
    }

    /**
     * Holds {@code entity} in place: no walking, no jumping (on top of everything else, so no speed boost gets
     * round it), under the given modifier ids. Accelerated Rush's user and whatever it stuns. {@link #remove} lets go.
     */
    public static void hold(LivingEntity entity, ResourceLocation speedId, ResourceLocation jumpId) {
        AttributeInstance speed = entity.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed != null && !speed.hasModifier(speedId)) {
            speed.addTransientModifier(new AttributeModifier(speedId, -1.0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        }
        AttributeInstance jump = entity.getAttribute(Attributes.JUMP_STRENGTH);
        if (jump != null && !jump.hasModifier(jumpId)) {
            jump.addTransientModifier(new AttributeModifier(jumpId, -1.0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        }
    }

    /** Takes away what {@link #add} or {@link #hold} gave under these ids. */
    public static void remove(LivingEntity player, ResourceLocation speedId, ResourceLocation jumpId) {
        AttributeInstance speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed != null) {
            speed.removeModifier(speedId);
        }
        AttributeInstance jump = player.getAttribute(Attributes.JUMP_STRENGTH);
        if (jump != null) {
            jump.removeModifier(jumpId);
        }
    }

    /**
     * How many times faster this mod's speed boosts make the entity (Accelerated Time, Accelerated World, Universe
     * Reset, Time Erase; not sprinting or a Speed potion): 1 with none. Sprinting's hunger is divided by it
     * ({@code mixin/ServerPlayerMixin}).
     */
    public static double speedMultiplier(LivingEntity entity) {
        AttributeInstance speed = entity.getAttribute(Attributes.MOVEMENT_SPEED);
        double multiplier = 1;
        if (speed != null) {
            for (AttributeModifier modifier : speed.getModifiers()) {
                if (modifier.operation() == AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL && modifier.amount() > 0
                        && modifier.id().getNamespace().equals(CraftingRequiem.MODID)) {
                    multiplier *= 1 + modifier.amount();
                }
            }
        }
        return multiplier;
    }

    /** The speed bonus the player has under {@code speedId}, or -1 for none. */
    public static double speedBonus(ServerPlayer player, ResourceLocation speedId) {
        AttributeInstance speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
        AttributeModifier modifier = speed == null ? null : speed.getModifier(speedId);
        return modifier == null ? -1 : modifier.amount();
    }

    /** How many blocks high a jump of this strength goes (Minecraft's jump: drag 0.98 every tick). */
    public static double jumpHeight(double strength, double gravity) {
        double y = 0;
        double best = 0;
        double velocity = strength;
        for (int tick = 0; tick < 200 && velocity > 0; tick++) {
            y += velocity;
            best = Math.max(best, y);
            velocity = (velocity - gravity) * 0.98;
        }
        return best;
    }

    /** The jump strength that jumps {@code height} blocks high. */
    public static double strengthForHeight(double height, double gravity) {
        double low = 0;
        double high = 4;
        for (int step = 0; step < 50; step++) {
            double middle = (low + high) / 2;
            if (jumpHeight(middle, gravity) < height) {
                low = middle;
            } else {
                high = middle;
            }
        }
        return (low + high) / 2;
    }
}
