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

    // Shared by every Stand. Made by tools/sounds/make_stand_sounds.py (files + sounds.json entries).
    /** The basic attack swinging: a fast swipe, not a punch. */
    public static final DeferredHolder<SoundEvent, SoundEvent> STAND_CHOP = register("stand.chop");
    /** The basic attack landing. */
    public static final DeferredHolder<SoundEvent, SoundEvent> STAND_CHOP_HIT = register("stand.chop_hit");
    /** The guard going up. */
    public static final DeferredHolder<SoundEvent, SoundEvent> STAND_BLOCK = register("stand.block");
    /** A hit absorbed by the guard. */
    public static final DeferredHolder<SoundEvent, SoundEvent> STAND_BLOCK_HIT = register("stand.block_hit");
    /** A block breaker smashing through the guard. */
    public static final DeferredHolder<SoundEvent, SoundEvent> STAND_GUARD_BREAK = register("stand.guard_break");

    // One Stand each, from the user's recordings (tools/sounds/import_user_sounds.py). Each take is its
    // own event ("<name>1", "<name>2", ...); SoundTakes picks one and never the same one twice in a row.
    /** King Crimson's user calling it out. Everyone nearby hears it. */
    public static final SoundTakes KING_CRIMSON_SUMMON_VOICE = takes("king_crimson.summon_voice", 3);
    /** King Crimson coming out, at the same moment as the voice. Only Stand users hear it. */
    public static final SoundTakes KING_CRIMSON_SUMMON_EFFECT = takes("king_crimson.summon_effect", 4);
    /** King Crimson going back in (the recording, plus deeper, higher and echo versions). Only Stand users hear it. */
    public static final SoundTakes KING_CRIMSON_UNSUMMON_EFFECT = takes("king_crimson.unsummon_effect", 4);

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
