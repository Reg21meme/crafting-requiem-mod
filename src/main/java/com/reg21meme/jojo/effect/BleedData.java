package com.reg21meme.jojo.effect;

import com.reg21meme.jojo.registry.ModDamageTypes;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.damagesource.DamageType;

/** One mob's or player's Bleeding (server side): see {@link Bleeding}. */
public final class BleedData {
    /** The game time each stack runs out, one entry per stack. */
    final List<Long> stackEnds = new ArrayList<>();
    /** Who caused the latest stack (gets the kill), if anyone. */
    @Nullable
    UUID attacker;
    /** What caused the latest stack, as the damage type the bleeds are dealt as (so the death message names it). */
    ResourceKey<DamageType> cause = ModDamageTypes.BLEEDING;
    /** The game time of the next bleed. */
    long nextBleedAt;
}
