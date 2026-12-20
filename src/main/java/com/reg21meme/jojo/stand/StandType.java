package com.reg21meme.jojo.stand;

import com.reg21meme.jojo.entity.StandEntity;
import com.reg21meme.jojo.registry.ModStands;
import java.util.function.Supplier;
import javax.annotation.Nullable;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;

/** One kind of Stand (King Crimson, ...). Registered in {@link ModStands}. */
public final class StandType {
    private final StandTier tier;
    private final Supplier<? extends EntityType<? extends StandEntity>> entityType;
    private final Sounds sounds;

    /**
     * What plays when the Stand comes out and goes back in (see {@link StandSounds} for who hears what).
     * Any of them may be null.
     *
     * @param summonVoice    the user calling the Stand out; everyone nearby hears it
     * @param summonEffect   the Stand coming out, at the same moment as the voice; only Stand users hear it
     * @param unsummonEffect the Stand going back in; only Stand users hear it
     */
    public record Sounds(@Nullable SoundTakes summonVoice, @Nullable SoundTakes summonEffect,
                         @Nullable SoundTakes unsummonEffect) {
        public static final Sounds NONE = new Sounds(null, null, null);
    }

    public StandType(StandTier tier, Supplier<? extends EntityType<? extends StandEntity>> entityType) {
        this(tier, entityType, Sounds.NONE);
    }

    public StandType(StandTier tier, Supplier<? extends EntityType<? extends StandEntity>> entityType, Sounds sounds) {
        this.tier = tier;
        this.entityType = entityType;
        this.sounds = sounds;
    }

    public StandTier tier() {
        return tier;
    }

    /** The entity that appears when this Stand is summoned. */
    public EntityType<? extends StandEntity> entityType() {
        return entityType.get();
    }

    public Sounds sounds() {
        return sounds;
    }

    public ResourceLocation id() {
        return ModStands.REGISTRY.getKey(this);
    }

    public Component displayName() {
        ResourceLocation id = id();
        return Component.translatable("stand." + id.getNamespace() + "." + id.getPath());
    }
}
