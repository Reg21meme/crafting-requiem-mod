package com.reg21meme.jojo.stand;

import com.reg21meme.jojo.entity.StandEntity;
import com.reg21meme.jojo.registry.ModStands;
import java.util.function.Supplier;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;

/** One kind of Stand (King Crimson, ...). Registered in {@link ModStands}. */
public final class StandType {
    private final StandTier tier;
    private final Supplier<? extends EntityType<? extends StandEntity>> entityType;

    public StandType(StandTier tier, Supplier<? extends EntityType<? extends StandEntity>> entityType) {
        this.tier = tier;
        this.entityType = entityType;
    }

    public StandTier tier() {
        return tier;
    }

    /** The entity that appears when this Stand is summoned. */
    public EntityType<? extends StandEntity> entityType() {
        return entityType.get();
    }

    public ResourceLocation id() {
        return ModStands.REGISTRY.getKey(this);
    }

    public Component displayName() {
        ResourceLocation id = id();
        return Component.translatable("stand." + id.getNamespace() + "." + id.getPath());
    }
}
