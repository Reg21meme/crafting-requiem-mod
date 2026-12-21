package com.reg21meme.jojo.registry;

import com.reg21meme.jojo.CraftingRequiem;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagKey;
import net.minecraft.world.damagesource.DamageType;

/**
 * The mod's damage types and damage type tags. Damage types are data, not code: each key here has a
 * file in data/craftingrequiem/damage_type/, and each tag a file in data/craftingrequiem/tags/damage_type/.
 */
public final class ModDamageTypes {
    /** King Crimson's chop (its basic attack). */
    public static final ResourceKey<DamageType> KING_CRIMSON_CHOP = key("king_crimson_chop");
    /** King Crimson's Donut Punch: true damage (no armor, Protection, Resistance or shield), and a block breaker. */
    public static final ResourceKey<DamageType> KING_CRIMSON_DONUT_PUNCH = key("king_crimson_donut_punch");
    /** Bleeding (from the Donut Punch): no armor or shield, no knockback, and it lands even right after another hit. */
    public static final ResourceKey<DamageType> BLEEDING = key("bleeding");

    /** Attacks made by a Stand: Block stops them completely (from the front). */
    public static final TagKey<DamageType> STAND_ATTACK = tag("stand_attack");
    /** Attacks that go straight through Block and slow the blocker (guard break), e.g. Donut Punch. */
    public static final TagKey<DamageType> BLOCK_BREAKER = tag("block_breaker");

    private static ResourceKey<DamageType> key(String name) {
        return ResourceKey.create(Registries.DAMAGE_TYPE, CraftingRequiem.id(name));
    }

    private static TagKey<DamageType> tag(String name) {
        return TagKey.create(Registries.DAMAGE_TYPE, CraftingRequiem.id(name));
    }

    private ModDamageTypes() {}
}
