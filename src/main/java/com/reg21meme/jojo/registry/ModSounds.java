package com.reg21meme.jojo.registry;

import com.reg21meme.jojo.CraftingRequiem;
import com.reg21meme.jojo.stand.SoundTakes;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.registries.Registries;
import net.minecraft.sounds.SoundEvent;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModSounds {
    public static final DeferredRegister<SoundEvent> SOUND_EVENTS =
            DeferredRegister.create(Registries.SOUND_EVENT, CraftingRequiem.MODID);

    // Each take is its own event ("<name>1", "<name>2", ...); SoundTakes picks one, never the same one
    // twice in a row. Synthesized ones come from tools/sounds/make_stand_sounds.py, recorded ones from
    // tools/sounds/import_user_sounds.py (both write the files and the sounds.json entries).

    // Block: shared by every Stand. Everyone nearby hears these.
    /** The guard going up. */
    public static final SoundTakes STAND_BLOCK = takes("stand.block", 1);
    /** A hit absorbed by the guard. */
    public static final SoundTakes STAND_BLOCK_HIT = takes("stand.block_hit", 2);
    /** A block breaker smashing through the guard. */
    public static final SoundTakes STAND_GUARD_BREAK = takes("stand.guard_break", 1);

    // King Crimson
    /** King Crimson's basic attack swinging: a fast swipe, not a punch. Everyone nearby hears it. */
    public static final SoundTakes KING_CRIMSON_CHOP = takes("king_crimson.chop", 3);
    /** King Crimson's chop landing. Everyone nearby hears it. */
    public static final SoundTakes KING_CRIMSON_CHOP_HIT = takes("king_crimson.chop_hit", 2);
    /** King Crimson's user calling it out. Everyone nearby hears it. */
    public static final SoundTakes KING_CRIMSON_SUMMON_VOICE = takes("king_crimson.summon_voice", 3);
    /** King Crimson coming out, at the same moment as the voice. Only Stand users hear it. */
    public static final SoundTakes KING_CRIMSON_SUMMON_EFFECT = takes("king_crimson.summon_effect", 4);
    /** King Crimson going back in (the recording, plus deeper, higher and echo versions). Only Stand users hear it. */
    public static final SoundTakes KING_CRIMSON_UNSUMMON_EFFECT = takes("king_crimson.unsummon_effect", 4);
    /**
     * King Crimson's Time Skip (X), following the user to where they land. Only Stand users hear it.
     * The same take plays again 25% of the time (the user's choice), the other one 75%.
     */
    public static final SoundTakes KING_CRIMSON_TIME_SKIP_EFFECT = takes("king_crimson.time_skip_effect", 2).repeating(0.25);
    /**
     * King Crimson's Time Erase (V): the long effect under the shout, heard only by the user (9.5 s, ending as
     * the time runs out). If they end Time Erase early it stops and they hear the ending effect instead.
     */
    public static final SoundTakes KING_CRIMSON_TIME_ERASE_USER_EFFECT = takes("king_crimson.time_erase_user_effect", 1);
    /** King Crimson's Time Erase ending, with the pink sweep: the other Stand users near it, and the user only if they end it early. */
    public static final SoundTakes KING_CRIMSON_TIME_ERASE_END_EFFECT = takes("king_crimson.time_erase_end_effect", 1);
    /** King Crimson's user as Epitaph (C) opens. Everyone nearby hears it. */
    public static final SoundTakes KING_CRIMSON_EPITAPH_VOICE = takes("king_crimson.epitaph_voice", 1);
    /**
     * King Crimson's Epitaph (C) opening, under the voice: heard only by the user, all of it (4-5 s, shorter than
     * the window). If the window closes early (C again, a dodge, G, ...) it stops there.
     */
    public static final SoundTakes KING_CRIMSON_EPITAPH_EFFECT = takes("king_crimson.epitaph_effect", 3);
    /** King Crimson's user as Donut Punch (Z) is pressed, hit or miss. Everyone nearby hears it. */
    public static final SoundTakes KING_CRIMSON_DONUT_PUNCH_VOICE = takes("king_crimson.donut_punch_voice", 3);
    /** Donut Punch (Z) going through its target, only when it hits (nothing on a miss). Everyone nearby hears it. */
    public static final SoundTakes KING_CRIMSON_DONUT_PUNCH_EFFECT = takes("king_crimson.donut_punch_effect", 3);
    /**
     * Made in Heaven's Knife Throw (X): the knives leaving the user's hand, a quick wrist flick (two takes, so they
     * alternate). Everyone nearby hears it.
     */
    public static final SoundTakes MADE_IN_HEAVEN_KNIFE_THROW = takes("made_in_heaven.knife_throw", 2);
    /**
     * A thrown knife going into a mob or player: a stab, a slice and a squelch, never the same twice in a row.
     * Everyone nearby hears it. (Sticking in a block makes the block's own hit sound.)
     */
    public static final SoundTakes MADE_IN_HEAVEN_KNIFE_HIT = takes("made_in_heaven.knife_hit", 3);
    /** Made in Heaven's user calling it out. Everyone nearby hears it. */
    public static final SoundTakes MADE_IN_HEAVEN_SUMMON_VOICE = takes("made_in_heaven.summon_voice", 2);
    /** Made in Heaven coming out, at the same moment as the voice. Only Stand users hear it. */
    public static final SoundTakes MADE_IN_HEAVEN_SUMMON_EFFECT = takes("made_in_heaven.summon_effect", 3);
    /** Made in Heaven going back in (G again). Only Stand users hear it. */
    public static final SoundTakes MADE_IN_HEAVEN_UNSUMMON_EFFECT = takes("made_in_heaven.unsummon_effect", 2);
    /** The racing clock on the Universe Reset user's screen shattering at the reset. Only they hear it. */
    public static final SoundTakes MADE_IN_HEAVEN_CLOCK_SHATTER = takes("made_in_heaven.clock_shatter", 1);
    /** The racing clock's glass cracking, at each stage of cracks during Universe Reset. Only its user hears it. */
    public static final SoundTakes MADE_IN_HEAVEN_CLOCK_CRACK = takes("made_in_heaven.clock_crack", 2);
    /**
     * Rapid Strikes' hits: take N for strike N (RapidStrikes.hitSound), not picked at random. Everyone nearby hears
     * them.
     */
    public static final SoundTakes MADE_IN_HEAVEN_STRIKE_HIT = takes("made_in_heaven.strike_hit", 4);
    /** Rapid Strikes' fifth, the slam, as it lands. Everyone nearby hears it. */
    public static final SoundTakes MADE_IN_HEAVEN_STRIKE_FINISHER = takes("made_in_heaven.strike_finisher", 1);
    /** A Rapid Strike that hits nothing: a small, quiet whoosh. Everyone nearby hears it. */
    public static final SoundTakes MADE_IN_HEAVEN_STRIKE_MISS = takes("made_in_heaven.strike_miss", 1);
    /** Accelerated Rush: one swish per dash, the three taking turns (AcceleratedRush). Everyone nearby hears them. */
    public static final SoundTakes MADE_IN_HEAVEN_RUSH_SWISH = takes("made_in_heaven.rush_swish", 3);
    /** A hit going through an Afterimages user, with the mirage. Everyone nearby hears it. */
    public static final SoundTakes MADE_IN_HEAVEN_AFTERIMAGE = takes("made_in_heaven.afterimage", 2);
    /** Accelerated World starting. Everyone nearby hears it. */
    public static final SoundTakes MADE_IN_HEAVEN_WORLD_START = takes("made_in_heaven.world_start", 1);
    /**
     * Under Accelerated World, round and round (client/AbilityLoopSounds). Whoever sees its local racing sky hears it:
     * its user and the players near them.
     */
    public static final SoundTakes MADE_IN_HEAVEN_WORLD_LOOP = takes("made_in_heaven.world_loop", 1);
    /** Accelerated World ending. Everyone nearby hears it. */
    public static final SoundTakes MADE_IN_HEAVEN_WORLD_END = takes("made_in_heaven.world_end", 1);
    /** Universe Reset starting. Everyone nearby hears it. */
    public static final SoundTakes MADE_IN_HEAVEN_RESET_START = takes("made_in_heaven.reset_start", 1);
    /**
     * Under Universe Reset, once a day of the racing sky (client/AbilityLoopSounds). It races the real day, so every
     * player on the server hears it (not in the Nether or the End, where the sky doesn't move).
     */
    public static final SoundTakes MADE_IN_HEAVEN_RESET_LOOP = takes("made_in_heaven.reset_loop", 1);
    /** Universe Reset's reset, with the white flash. Every player on the server hears it. */
    public static final SoundTakes MADE_IN_HEAVEN_RESET = takes("made_in_heaven.reset", 1);
    /** The user's line as Accelerated Rush (Z) starts, two taking turns. Everyone nearby hears it. */
    public static final SoundTakes MADE_IN_HEAVEN_RUSH_VOICE = takes("made_in_heaven.rush_voice", 2);
    /** The user's line as Accelerated World (C) starts, two taking turns. Everyone nearby hears it. */
    public static final SoundTakes MADE_IN_HEAVEN_WORLD_VOICE = takes("made_in_heaven.world_voice", 2);
    /** The user's line as Universe Reset (V) starts. Everyone nearby hears it. */
    public static final SoundTakes MADE_IN_HEAVEN_RESET_VOICE = takes("made_in_heaven.reset_voice", 1);
    /** The user's line right after Universe Reset's white flash. Everyone nearby hears it. */
    public static final SoundTakes MADE_IN_HEAVEN_RESET_END_VOICE = takes("made_in_heaven.reset_end_voice", 1);
    /** Wonder of U's cane whipping through the air, each blow of Cane Strikes. Everyone nearby hears it. */
    public static final SoundTakes WONDER_OF_U_CANE_SWING = takes("wonder_of_u.cane_swing", 3);
    /** Wonder of U's cane landing, the first two blows. Everyone nearby hears it. */
    public static final SoundTakes WONDER_OF_U_CANE_HIT = takes("wonder_of_u.cane_hit", 3);
    /** The finisher's swing landing: a heavier crack. Everyone nearby hears it. */
    public static final SoundTakes WONDER_OF_U_CANE_FINISHER = takes("wonder_of_u.cane_finisher", 2);
    /** Wonder of U's user calling it out (the user's recordings). Everyone nearby hears it. */
    public static final SoundTakes WONDER_OF_U_SUMMON_VOICE = takes("wonder_of_u.summon_voice", 2);
    /** The user's line as Rainfall (C) starts. Everyone nearby hears it. */
    public static final SoundTakes WONDER_OF_U_RAINFALL_VOICE = takes("wonder_of_u.rainfall_voice", 1);
    /** The user's line as Flow of Calamity (V) starts. Everyone nearby hears it. */
    public static final SoundTakes WONDER_OF_U_FLOW_VOICE = takes("wonder_of_u.flow_voice", 1);
    /** The user's line as Flow of Calamity's disasters strike. Everyone nearby hears it. */
    public static final SoundTakes WONDER_OF_U_FLOW_END_VOICE = takes("wonder_of_u.flow_end_voice", 2);
    /** The user's line as Akefu Step (Z) lands them behind the chaser. Everyone who can still see them hears it. */
    public static final SoundTakes WONDER_OF_U_AKEFU_STEP_VOICE = takes("wonder_of_u.akefu_step_voice", 2);
    /** Wonder of U coming out, with the summon voice. Only Stand users hear it. */
    public static final SoundTakes WONDER_OF_U_SUMMON_EFFECT = takes("wonder_of_u.summon_effect", 1);
    /** Wonder of U going back in. Only Stand users hear it. */
    public static final SoundTakes WONDER_OF_U_UNSUMMON_EFFECT = takes("wonder_of_u.unsummon_effect", 1);
    /** Akefu Step (Z) as its user lands behind the chaser. Only Stand users who can still see them hear it. */
    public static final SoundTakes WONDER_OF_U_AKEFU_STEP_EFFECT = takes("wonder_of_u.akefu_step_effect", 2);
    /** Flow of Calamity (V) starting, with its line. Only Stand users hear it. */
    public static final SoundTakes WONDER_OF_U_FLOW_START_EFFECT = takes("wonder_of_u.flow_start_effect", 1);
    /** Flow of Calamity's disasters, with their line. Only Stand users hear it. */
    public static final SoundTakes WONDER_OF_U_FLOW_END_EFFECT = takes("wonder_of_u.flow_end_effect", 1);

    private static SoundTakes takes(String name, int count) {
        List<DeferredHolder<SoundEvent, SoundEvent>> takes = new ArrayList<>();
        for (int take = 1; take <= count; take++) {
            takes.add(register(name + take));
        }
        return new SoundTakes(takes);
    }

    private static DeferredHolder<SoundEvent, SoundEvent> register(String name) {
        return SOUND_EVENTS.register(name, () -> SoundEvent.createVariableRangeEvent(CraftingRequiem.id(name)));
    }

    public static void register(IEventBus modEventBus) {
        SOUND_EVENTS.register(modEventBus);
    }

    private ModSounds() {}
}
