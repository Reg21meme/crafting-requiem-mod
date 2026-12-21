package com.reg21meme.jojo.stand;

import net.minecraft.server.level.ServerPlayer;

/**
 * Something a Stand gives its user all the time while it is out (summoned, not going back in), with no key: e.g.
 * Made in Heaven's Accelerated Time. Listed in {@link StandType#passives()}; {@link StandPassives} turns each one on
 * and off. Server side.
 */
public interface StandPassive {
    /** Its name: "ability.craftingrequiem.&lt;name&gt;" in the lang file. */
    String name();

    /**
     * Called every tick for every player, with whether this passive should be on for them now (their Stand has it
     * and is out). It must only change something when the player's state differs from {@code on}, since it runs
     * every tick; and it must work for players who never had it.
     */
    void update(ServerPlayer player, boolean on);
}
