package com.reg21meme.jojo.network;

import com.reg21meme.jojo.item.Omamori;
import com.reg21meme.jojo.stand.StandAbilities;
import com.reg21meme.jojo.stand.StandCombat;
import com.reg21meme.jojo.stand.StandData;
import com.reg21meme.jojo.stand.StandManager;
import com.reg21meme.jojo.stand.kingcrimson.ErasedPlayers;
import com.reg21meme.jojo.stand.madeinheaven.UniverseReset;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/** Registers the mod's packets. Handlers run on the main thread (NeoForge's default). */
public final class ModNetwork {
    private static final String VERSION = "1";

    private ModNetwork() {}

    public static void register(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar(VERSION);
        registrar.playToServer(SummonStandPayload.TYPE, SummonStandPayload.STREAM_CODEC, (payload, context) -> {
            if (context.player() instanceof ServerPlayer player) {
                StandManager.pressSummonKey(player); // G: not again for a moment
            }
        });
        registrar.playToServer(StandInputPayload.TYPE, StandInputPayload.STREAM_CODEC, (payload, context) -> {
            if (context.player() instanceof ServerPlayer player) {
                StandCombat.setInput(player, payload.attackHeld(), payload.attackPressed(), payload.blockHeld(), payload.aimedAt(),
                        payload.aimedClose());
            }
        });
        registrar.playToServer(StandAbilityPayload.TYPE, StandAbilityPayload.STREAM_CODEC, (payload, context) -> {
            if (context.player() instanceof ServerPlayer player) {
                StandAbilities.use(player, payload.slot(), payload.input());
            }
        });
        registrar.playToServer(OmamoriTogglePayload.TYPE, OmamoriTogglePayload.STREAM_CODEC, (payload, context) -> {
            if (context.player() instanceof ServerPlayer player) {
                Omamori.handleToggle(player, payload.entityId());
            }
        });
        // context.player() is the local player here, so no client-only classes are touched
        registrar.playToClient(SyncOmamoriPayload.TYPE, SyncOmamoriPayload.STREAM_CODEC, (payload, context) ->
                Omamori.setOnClient(context.player(), payload.ids()));
        registrar.playToClient(SyncStandDataPayload.TYPE, SyncStandDataPayload.STREAM_CODEC, (payload, context) -> {
            StandData data = StandManager.data(context.player());
            data.setStandId(payload.standId().orElse(null));
            data.setKnownStands(payload.knownStands());
            // client-only, loaded the first time this arrives: the Stand Compendium unlocks the Stands they have had
            com.reg21meme.jojo.client.book.CompendiumClient.onKnownStands(data.knownStands());
        });
        registrar.playToClient(TimeEraseStatePayload.TYPE, TimeEraseStatePayload.STREAM_CODEC, (payload, context) ->
                ErasedPlayers.setOnClient(payload.player(), payload.erased()));
        // these only run on a client; their handler class is client-only and is loaded the first time one arrives
        registrar.playToClient(TimeEraseViewPayload.TYPE, TimeEraseViewPayload.STREAM_CODEC, (payload, context) ->
                com.reg21meme.jojo.client.TimeEraseClient.onView(payload));
        registrar.playToClient(TimeEraseFlashPayload.TYPE, TimeEraseFlashPayload.STREAM_CODEC, (payload, context) ->
                com.reg21meme.jojo.client.TimeEraseClient.onFlash(payload));
        registrar.playToClient(EpitaphPayload.TYPE, EpitaphPayload.STREAM_CODEC, (payload, context) ->
                com.reg21meme.jojo.client.EpitaphClient.onPayload(payload));
        registrar.playToClient(AcceleratedRushPayload.TYPE, AcceleratedRushPayload.STREAM_CODEC, (payload, context) ->
                com.reg21meme.jojo.client.AcceleratedRushClient.onPayload(payload));
        registrar.playToClient(KnifeThrowPayload.TYPE, KnifeThrowPayload.STREAM_CODEC, (payload, context) ->
                com.reg21meme.jojo.client.KnifeThrowClient.onPayload(payload));
        // common code: it only keeps where projectiles crawl, for this client's own ticks
        registrar.playToClient(UniverseResetFieldPayload.TYPE, UniverseResetFieldPayload.STREAM_CODEC, (payload, context) ->
                UniverseReset.onFieldPayload(payload));
        registrar.playToClient(UniverseResetFlashPayload.TYPE, UniverseResetFlashPayload.STREAM_CODEC, (payload, context) ->
                com.reg21meme.jojo.client.UniverseResetClient.onFlash());
        registrar.playToClient(UniverseResetCracksPayload.TYPE, UniverseResetCracksPayload.STREAM_CODEC, (payload, context) ->
                com.reg21meme.jojo.client.UniverseResetCracks.onPayload(payload));
        registrar.playToClient(AcceleratedSkyPayload.TYPE, AcceleratedSkyPayload.STREAM_CODEC, (payload, context) ->
                com.reg21meme.jojo.client.AcceleratedSkyClient.onPayload(payload));
        registrar.playToClient(RacingClockPayload.TYPE, RacingClockPayload.STREAM_CODEC, (payload, context) ->
                com.reg21meme.jojo.client.RacingClock.onPayload(payload));
        registrar.playToClient(TrainingDummyHitPayload.TYPE, TrainingDummyHitPayload.STREAM_CODEC, (payload, context) ->
                com.reg21meme.jojo.client.TrainingDummyClient.onHit(payload));
        registrar.playToClient(AfterimagePayload.TYPE, AfterimagePayload.STREAM_CODEC, (payload, context) ->
                com.reg21meme.jojo.client.AfterimageClient.onPayload(payload));
        registrar.playToClient(CalamityChasersPayload.TYPE, CalamityChasersPayload.STREAM_CODEC, (payload, context) ->
                com.reg21meme.jojo.client.CalamityClient.onPayload(payload));
        registrar.playToClient(AkefuStepPayload.TYPE, AkefuStepPayload.STREAM_CODEC, (payload, context) ->
                com.reg21meme.jojo.client.AkefuStepClient.onPayload(payload));
        registrar.playToClient(RainfallPayload.TYPE, RainfallPayload.STREAM_CODEC, (payload, context) ->
                com.reg21meme.jojo.client.RainfallClient.onPayload(payload));
        registrar.playToClient(FlowOfCalamityPayload.TYPE, FlowOfCalamityPayload.STREAM_CODEC, (payload, context) ->
                com.reg21meme.jojo.client.FlowOfCalamityClient.onPayload(payload));
    }
}
