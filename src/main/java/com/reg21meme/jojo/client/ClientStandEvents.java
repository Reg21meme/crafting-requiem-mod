package com.reg21meme.jojo.client;

import com.reg21meme.jojo.CraftingRequiem;
import com.reg21meme.jojo.entity.StandEntity;
import com.reg21meme.jojo.entity.TrainingDummy;
import com.reg21meme.jojo.item.JosephGlove;
import com.reg21meme.jojo.network.StandAbilityPayload;
import com.reg21meme.jojo.network.StandInputPayload;
import com.reg21meme.jojo.stand.AbilityInput;
import com.reg21meme.jojo.stand.AbilitySlot;
import com.reg21meme.jojo.stand.StandCombat;
import com.reg21meme.jojo.stand.StandType;
import com.reg21meme.jojo.network.SummonStandPayload;
import com.reg21meme.jojo.stand.StandManager;
import javax.annotation.Nullable;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Turns key presses into requests to the server.
 *
 * <p>Stand Attack and Stand Block only act while the player's Stand is out and their main hand is
 * empty; then the click goes to the Stand and the normal click (mining, hitting, using items) is
 * cancelled. With something in the hand, the mouse works as usual.
 *
 * <p>The ability keys (Z/X/C/V) send the slot and the movement keys held at that moment; they work
 * whatever is in the hand. A slot the player's Stand has no ability on does nothing.
 */
@EventBusSubscriber(modid = CraftingRequiem.MODID, value = Dist.CLIENT)
public final class ClientStandEvents {
    private static boolean sentAttackHeld;
    private static boolean sentBlockHeld;
    private static int sentAimedAt = StandCombat.NO_TARGET;
    private static boolean sentAimedClose;

    private ClientStandEvents() {}

    @SubscribeEvent
    static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        while (ModKeyMappings.SUMMON_STAND.consumeClick()) {
            if (mc.player == null || mc.screen != null || mc.player.isSpectator() || !mc.player.isAlive()) {
                continue;
            }
            if (StandManager.data(mc.player).hasStand()) {
                PacketDistributor.sendToServer(SummonStandPayload.INSTANCE);
            } else {
                mc.player.displayClientMessage(Component.translatable("message.craftingrequiem.no_stand"), true);
            }
        }
        sendStandInput(mc);
        sendAbilityKeys(mc);
    }

    private static void sendAbilityKeys(Minecraft mc) {
        for (AbilitySlot slot : AbilitySlot.values()) {
            KeyMapping key = ModKeyMappings.ability(slot);
            while (key.consumeClick()) {
                LocalPlayer player = mc.player;
                if (player == null || mc.screen != null || player.isSpectator()) {
                    continue;
                }
                StandType type = StandManager.getStand(player).orElse(null);
                if (type == null || type.ability(slot).isEmpty()) {
                    continue;
                }
                if (ownStand(mc) == null) {
                    player.displayClientMessage(Component.translatable("message.craftingrequiem.stand_not_out"), true);
                    continue;
                }
                AbilityInput input = new AbilityInput((int) Math.signum(player.input.forwardImpulse),
                        (int) Math.signum(player.input.leftImpulse));
                PacketDistributor.sendToServer(new StandAbilityPayload(slot, input));
            }
        }
    }

    /** Reports the Stand buttons to the server whenever what they do changes. */
    private static void sendStandInput(Minecraft mc) {
        boolean pressed = false;
        while (ModKeyMappings.BASIC_ATTACK.consumeClick()) {
            pressed = true;
        }
        while (ModKeyMappings.BLOCK.consumeClick()) {
            // Block only cares whether the button is held
        }
        if (mc.player == null || mc.getConnection() == null) {
            sentAttackHeld = sentBlockHeld = sentAimedClose = false;
            sentAimedAt = StandCombat.NO_TARGET;
            return;
        }
        boolean active = standTakesClicks(mc);
        boolean attacks = active && hasBasicAttack(mc);
        boolean attackHeld = attacks && ModKeyMappings.BASIC_ATTACK.isDown();
        boolean blockHeld = active && ModKeyMappings.BLOCK.isDown() && !opensDummyMenu(mc);
        pressed &= attacks;
        StandEntity stand = ownStand(mc);
        if (stand != null) {
            stand.predictInput(pressed || attackHeld, blockHeld);
        }
        // whatever is in the hand: the Donut Punch (Z) needs it too
        Aim aim = stand != null && mc.screen == null && !mc.player.isSpectator() ? aim(mc) : Aim.NONE;
        if (pressed || attackHeld != sentAttackHeld || blockHeld != sentBlockHeld || aim.id() != sentAimedAt
                || aim.close() != sentAimedClose) {
            PacketDistributor.sendToServer(new StandInputPayload(attackHeld, pressed, blockHeld, aim.id(), aim.close()));
            sentAttackHeld = attackHeld;
            sentBlockHeld = blockHeld;
            sentAimedAt = aim.id();
            sentAimedClose = aim.close();
        }
        if (blockHeld) {
            mc.player.setSprinting(false);
        }
    }

    /** What the client aims at: an entity id (or {@code NO_TARGET}) and whether it is within the basic attack's reach. */
    private record Aim(int id, boolean close) {
        static final Aim NONE = new Aim(StandCombat.NO_TARGET, false);
    }

    /**
     * The living thing the Stand's strikes should hit: the one under the crosshair as drawn on the last frame
     * (vanilla's own pick, the one its attack indicator shows), else the first along the line of sight (e.g.
     * through tall grass, which stops vanilla's pick), out to the Stand's longest strike (the Donut Punch reaches
     * past the chop), and whether it is within the basic attack's reach. The server checks each strike's reach.
     */
    private static Aim aim(Minecraft mc) {
        LocalPlayer player = mc.player;
        StandType type = StandManager.getStand(player).orElse(null);
        StandType.BasicAttack attack = type == null ? null : type.basicAttack().orElse(null);
        if (attack == null) {
            return Aim.NONE;
        }
        double reach = attack.reach().applyAsDouble(player);
        Vec3 eye = player.getEyePosition();
        if (mc.hitResult instanceof EntityHitResult hit && StandCombat.canBeHit(hit.getEntity())
                && hit.getLocation().distanceToSqr(eye) <= reach * reach) {
            return new Aim(hit.getEntity().getId(), true);
        }
        Entity target = StandCombat.findTarget(player, Math.max(reach, type.aimReach(player)));
        if (target == null) {
            return Aim.NONE;
        }
        boolean close = target.getBoundingBox().inflate(target.getPickRadius()).distanceToSqr(eye) <= reach * reach;
        return new Aim(target.getId(), close);
    }

    /** Cancels the normal attack / use when the same button is the Stand's right now. */
    @SubscribeEvent
    static void onInteraction(InputEvent.InteractionKeyMappingTriggered event) {
        Minecraft mc = Minecraft.getInstance();
        KeyMapping standKey = event.isAttack() ? ModKeyMappings.BASIC_ATTACK
                : event.isUseItem() ? ModKeyMappings.BLOCK : null;
        if (event.isUseItem() && opensDummyMenu(mc)) {
            return; // crouch + right click on a Training Dummy opens its menu, Stand out or not
        }
        if (standKey != null && standKey.getKey().equals(event.getKeyMapping().getKey()) && standTakesClicks(mc)
                && (!event.isAttack() || hasBasicAttack(mc))) { // a Stand with no basic attack leaves left click alone
            event.setCanceled(true);
            event.setSwingHand(false);
        }
    }

    /** Crouching with a Training Dummy under the crosshair: right click is for its menu, not Block. */
    private static boolean opensDummyMenu(Minecraft mc) {
        return mc.player != null && mc.player.isShiftKeyDown() && mc.hitResult instanceof EntityHitResult hit
                && hit.getEntity() instanceof TrainingDummy;
    }

    /** Whether the local player's Stand has a basic attack (left click); Block (right click) every Stand has. */
    private static boolean hasBasicAttack(Minecraft mc) {
        return mc.player != null && StandManager.getStand(mc.player).flatMap(StandType::basicAttack).isPresent();
    }

    /**
     * The Stand gets the mouse: it is out (not going back in), the hand is empty (or wears Joseph's Glove), and no
     * screen is open.
     */
    private static boolean standTakesClicks(Minecraft mc) {
        LocalPlayer player = mc.player;
        return player != null && mc.screen == null && !player.isSpectator()
                && JosephGlove.handFree(player) && ownStand(mc) != null;
    }

    @Nullable
    private static StandEntity ownStand(Minecraft mc) {
        if (mc.level == null || mc.player == null) {
            return null;
        }
        for (Entity entity : mc.level.entitiesForRendering()) {
            if (entity instanceof StandEntity stand && stand.isOwnedBy(mc.player) && !stand.isRetracting()) {
                return stand;
            }
        }
        return null;
    }
}
