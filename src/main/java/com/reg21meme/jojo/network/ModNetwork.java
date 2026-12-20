package com.reg21meme.jojo.network;

import com.reg21meme.jojo.stand.StandManager;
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
                StandManager.toggleSummon(player);
            }
        });
        // context.player() is the local player here, so no client-only classes are touched
        registrar.playToClient(SyncStandDataPayload.TYPE, SyncStandDataPayload.STREAM_CODEC, (payload, context) ->
                StandManager.data(context.player()).setStandId(payload.standId().orElse(null)));
    }
}
