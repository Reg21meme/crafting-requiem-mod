package com.reg21meme.jojo.effect;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import javax.annotation.Nullable;

/** One mob's or player's Bleeding (server side): see {@link Bleeding}. */
public final class BleedData {
    /** The game time each stack runs out, one entry per stack. */
    final List<Long> stackEnds = new ArrayList<>();
    /** Who caused the latest stack (gets the kill), if anyone. */
    @Nullable
    UUID attacker;
    /** The game time of the next bleed. */
    long nextBleedAt;
}
