package com.reg21meme.jojo.client;

import com.reg21meme.jojo.CraftingRequiem;
import com.reg21meme.jojo.ModColors;
import com.reg21meme.jojo.entity.TrainingDummy;
import com.reg21meme.jojo.item.Omamori;
import com.reg21meme.jojo.network.OmamoriTogglePayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * The Omamori on the holder's screen: the mob or player they look at glows green if they protect it, red if not
 * (vanilla's glow outline, through {@code MinecraftMixin} and {@code EntityGlowColourMixin}), and right click on it
 * asks the server to switch it. One switch per press: holding the button down doesn't flick it on and off.
 */
@EventBusSubscriber(modid = CraftingRequiem.MODID, value = Dist.CLIENT)
public final class OmamoriClient {
    private static final int NONE = -1;

    /** The entity id outlined, or NONE. */
    private static int outlined = NONE;
    /** This press of the use button already switched a mark (or said there was no one): wait for it to be let go. */
    private static boolean pressUsed;

    private OmamoriClient() {}

    @SubscribeEvent
    static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        LivingEntity target = player != null && mc.level != null && player.isAlive() && !player.isSpectator()
                && Omamori.isHeld(player) ? Omamori.findTarget(player) : null;
        outlined = target == null ? NONE : target.getId();
        if (!mc.options.keyUse.isDown()) {
            pressUsed = false;
        }
    }

    /** Whether the Omamori outlines this entity on the local player's screen. */
    public static boolean isOutlined(Entity entity) {
        return outlined != NONE && entity.getId() == outlined && entity.level().isClientSide();
    }

    /** The outline's colour: green if the local player protects it, red if not. */
    public static int outlineColour(Entity entity) {
        Minecraft mc = Minecraft.getInstance();
        return mc.player != null && Omamori.protects(mc.player, entity)
                ? ModColors.OMAMORI_PROTECTED : ModColors.OMAMORI_NOT_PROTECTED;
    }

    /** Right click with an Omamori on whoever it outlines switches the mark instead of using the item or the entity. */
    @SubscribeEvent
    static void onInteraction(InputEvent.InteractionKeyMappingTriggered event) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (!event.isUseItem() || event.getHand() != InteractionHand.MAIN_HAND || player == null || mc.level == null
                || !Omamori.isHeld(player)) {
            return;
        }
        if (player.isShiftKeyDown() && mc.hitResult instanceof EntityHitResult hit && hit.getEntity() instanceof TrainingDummy) {
            return; // crouch + right click on a Training Dummy still opens its menu
        }
        Entity target = outlined == NONE ? null : mc.level.getEntity(outlined);
        if (target == null) {
            // no one outlined: right click works as usual (doors, chests); in the air, say how it works
            if (!pressUsed && (mc.hitResult == null || mc.hitResult.getType() == HitResult.Type.MISS)) {
                player.displayClientMessage(Component.translatable("message.craftingrequiem.omamori.no_target"), true);
                pressUsed = true;
            }
            return;
        }
        event.setCanceled(true);
        event.setSwingHand(!pressUsed);
        if (!pressUsed) {
            PacketDistributor.sendToServer(new OmamoriTogglePayload(target.getId()));
            pressUsed = true;
        }
    }
}
