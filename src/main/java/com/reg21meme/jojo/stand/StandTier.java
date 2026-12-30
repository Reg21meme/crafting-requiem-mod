package com.reg21meme.jojo.stand;

/**
 * How strong a Stand is overall. A Stand must be {@link #A} or higher to have an S-tier ability.
 * {@link #INFINITY} is for Requiem-level Stands.
 */
public enum StandTier {
    F, E, D, C, B, A, S, INFINITY;

    public boolean canHaveSTierAbilities() {
        return this.compareTo(A) >= 0;
    }

    /**
     * S-tier (and ∞) Stands glow: their glow map ({@code textures/entity/<name>_glowmask.png}) is drawn over them
     * full-bright (the client's {@code StandGlowLayer}).
     */
    public boolean glows() {
        return this.compareTo(S) >= 0;
    }

    /** How the tier is written: its letter, or ∞. */
    public String label() {
        return this == INFINITY ? "\u221E" : name();
    }
}
