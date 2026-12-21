package com.reg21meme.jojo.stand;

import java.util.List;
import java.util.function.Supplier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.RandomSource;

/**
 * Several recorded takes of one sound (e.g. three takes of the summon voice), each its own sound event.
 * The server picks the take, so the same take never plays twice in a row: after take 1, takes 2 and 3
 * are equally likely; 1, 2, 1 is fine. A sound can instead allow a repeat now and then
 * ({@link #repeating}): Time Skip plays the same take again 25% of the time and the other one 75%.
 *
 * <p>The last take is remembered per sound (server thread only), so a listener never hears the same
 * take twice in a row, whoever plays it.
 */
public final class SoundTakes {
    private final List<? extends Supplier<SoundEvent>> takes;
    private final double repeatChance;
    private int last = -1;

    public SoundTakes(List<? extends Supplier<SoundEvent>> takes) {
        this(takes, 0.0);
    }

    private SoundTakes(List<? extends Supplier<SoundEvent>> takes, double repeatChance) {
        if (takes.isEmpty()) {
            throw new IllegalArgumentException("a sound needs at least one take");
        }
        this.takes = List.copyOf(takes);
        this.repeatChance = repeatChance;
    }

    /** These takes, but the last one plays again with {@code chance} (0..1); otherwise one of the others. */
    public SoundTakes repeating(double chance) {
        return new SoundTakes(takes, chance);
    }

    public double repeatChance() {
        return repeatChance;
    }

    public int size() {
        return takes.size();
    }

    public SoundEvent take(int index) {
        return takes.get(index).get();
    }

    /** The take to play now: random, but not the one played last time (unless it repeats, see {@link #repeating}). */
    public SoundEvent next(RandomSource random) {
        last = pick(random, takes.size(), last, repeatChance);
        return take(last);
    }

    /** A take index in [0, count), never {@code previous}; the others are equally likely. */
    public static int pick(RandomSource random, int count, int previous) {
        return pick(random, count, previous, 0.0);
    }

    /** A take index in [0, count): {@code previous} again with {@code repeatChance}, else one of the others. */
    public static int pick(RandomSource random, int count, int previous, double repeatChance) {
        if (count == 1) {
            return 0;
        }
        if (previous < 0 || previous >= count) {
            return random.nextInt(count);
        }
        if (repeatChance > 0 && random.nextDouble() < repeatChance) {
            return previous;
        }
        int index = random.nextInt(count - 1); // one of the other takes...
        return index >= previous ? index + 1 : index; // ...skipping over the last one
    }
}
