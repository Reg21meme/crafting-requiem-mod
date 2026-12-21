package com.reg21meme.jojo.stand;

/**
 * Which movement keys the player held when they pressed an ability key, relative to where they face:
 * {@code forward} is 1 (W), -1 (S) or 0; {@code strafe} is 1 (A, left), -1 (D, right) or 0.
 */
public record AbilityInput(int forward, int strafe) {
    public static final AbilityInput NONE = new AbilityInput(0, 0);

    public AbilityInput {
        forward = Integer.signum(forward);
        strafe = Integer.signum(strafe);
    }
}
