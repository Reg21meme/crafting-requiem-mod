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
}
