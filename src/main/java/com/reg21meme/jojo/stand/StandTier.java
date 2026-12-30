package com.reg21meme.jojo.stand;

/**
 * How strong a Stand is overall. A Stand must be {@link #A} or higher to have an S-tier ability.
 * {@link #S} is the top.
 */
public enum StandTier {
    F, D, C, B, A, S;

    public boolean canHaveSTierAbilities() {
        return this.compareTo(A) >= 0;
    }

    /**
     * S-tier Stands glow: their glow map ({@code textures/entity/<name>_glowmask.png}) is drawn over them
     * full-bright (the client's {@code StandGlowLayer}).
     */
    public boolean glows() {
        return this == S;
    }

    /** How the tier is written: its letter. */
    public String label() {
        return name();
    }
}
