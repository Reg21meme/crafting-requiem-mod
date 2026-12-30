package com.reg21meme.jojo.mixin;

import com.reg21meme.jojo.stand.StandDiscs;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.entity.npc.WanderingTrader;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Every Wandering Trader sells Stand Discs: added after his own offers, once, when they are made. */
@Mixin(WanderingTrader.class)
public abstract class WanderingTraderMixin extends AbstractVillager {
    private WanderingTraderMixin(EntityType<? extends AbstractVillager> type, Level level) {
        super(type, level);
    }

    @Inject(method = "updateTrades", at = @At("TAIL"))
    private void craftingrequiem$addStandDiscs(CallbackInfo ci) {
        StandDiscs.addTrades((WanderingTrader) (Object) this, this.getOffers());
    }
}
