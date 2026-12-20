package com.reg21meme.jojo.stand;

import java.util.List;
import java.util.function.Supplier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.RandomSource;

/**
 * Several recorded takes of one sound (e.g. three takes of the summon voice), each its own sound event.
 * The server picks the take, so the same take never plays twice in a row: after take 1, takes 2 and 3
 * are equally likely; 1, 2, 1 is fine.
 *
 * <p>The last take is remembered per sound (server thread only), so a listener never hears the same
 * take twice in a row, whoever plays it.
 */
public final class SoundTakes {
    private final List<? extends Supplier<SoundEvent>> takes;
    private int last = -1;

    public SoundTakes(List<? extends Supplier<SoundEvent>> takes) {
        if (takes.isEmpty()) {
            throw new IllegalArgumentException("a sound needs at least one take");
        }
        this.takes = List.copyOf(takes);
    }

    public int size() {
        return takes.size();
    }

    public SoundEvent take(int index) {
        return takes.get(index).get();
    }

    /** The take to play now: random, but never the one played last time (when there is more than one). */
    public SoundEvent next(RandomSource random) {
        last = pick(random, takes.size(), last);
        return take(last);
    }

    /** A take index in [0, count), never {@code previous}; the others are equally likely. */
    public static int pick(RandomSource random, int count, int previous) {
        if (count == 1) {
            return 0;
        }
        if (previous < 0 || previous >= count) {
            return random.nextInt(count);
        }
        int index = random.nextInt(count - 1); // one of the other takes...
        return index >= previous ? index + 1 : index; // ...skipping over the last one
    }
}
