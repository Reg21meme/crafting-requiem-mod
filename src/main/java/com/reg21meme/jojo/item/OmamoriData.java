package com.reg21meme.jojo.item;

import com.mojang.serialization.Codec;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;

/**
 * Whom a player has protected with an Omamori (a NeoForge data attachment on the player who marked them, see
 * ModAttachments.OMAMORI): the mobs' and players' UUIDs, so a mark lasts through the friend's relogs and deaths.
 * Saved with the player and kept through their own death. The server sends it to the player's client, which
 * outlines whoever they look at green (protected) or red (not).
 */
public final class OmamoriData {
    public static final Codec<OmamoriData> CODEC = UUIDUtil.CODEC.listOf().xmap(OmamoriData::new, OmamoriData::ids);

    private final Set<UUID> protectedIds = new LinkedHashSet<>();

    public OmamoriData() {}

    public OmamoriData(Collection<UUID> ids) {
        protectedIds.addAll(ids);
    }

    public boolean protects(UUID id) {
        return protectedIds.contains(id);
    }

    /** Protects {@code id} if it wasn't, else stops protecting it; returns whether it is protected now. */
    public boolean toggle(UUID id) {
        if (protectedIds.remove(id)) {
            return false;
        }
        protectedIds.add(id);
        return true;
    }

    public List<UUID> ids() {
        return List.copyOf(protectedIds);
    }

    /** The client's copy: everything the server sent. */
    public void set(Collection<UUID> ids) {
        protectedIds.clear();
        protectedIds.addAll(ids);
    }
}
