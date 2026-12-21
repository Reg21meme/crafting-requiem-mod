package com.reg21meme.jojo.stand.kingcrimson;

import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.world.entity.Entity;

/**
 * Who is inside erased time right now (using King Crimson's Time Erase), kept separately for each side:
 * the server's list comes from {@link TimeErase}, a client's from the server's
 * {@link com.reg21meme.jojo.network.TimeEraseStatePayload}. In single player both live in one game, so
 * the side is taken from the entity's level.
 *
 * <p>An erased player can't be seen, heard, touched, pushed or hit by anything (see the mixins in
 * {@code com.reg21meme.jojo.mixin} and the client renderers).
 */
public final class ErasedPlayers {
    private static final Set<UUID> SERVER = ConcurrentHashMap.newKeySet();
    private static final Set<UUID> CLIENT = ConcurrentHashMap.newKeySet();

    private ErasedPlayers() {}

    public static boolean isErased(Entity entity) {
        Set<UUID> erased = entity.level().isClientSide() ? CLIENT : SERVER;
        return !erased.isEmpty() && erased.contains(entity.getUUID());
    }

    static void setOnServer(UUID player, boolean erased) {
        set(SERVER, player, erased);
    }

    static void clearOnServer() {
        SERVER.clear();
    }

    /** From the server's packet, on the client. */
    public static void setOnClient(UUID player, boolean erased) {
        set(CLIENT, player, erased);
    }

    /** The client left the world. */
    public static void clearOnClient() {
        CLIENT.clear();
    }

    private static void set(Set<UUID> set, UUID player, boolean erased) {
        if (erased) {
            set.add(player);
        } else {
            set.remove(player);
        }
    }
}
