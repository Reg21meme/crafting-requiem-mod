package com.reg21meme.jojo.stand.madeinheaven;

import com.reg21meme.jojo.CraftingRequiem;
import com.reg21meme.jojo.config.ModCommonConfig;
import com.reg21meme.jojo.entity.StandEntity;
import com.reg21meme.jojo.entity.ThrownKnife;
import com.reg21meme.jojo.network.KnifeThrowPayload;
import com.reg21meme.jojo.registry.ModSounds;
import com.reg21meme.jojo.stand.AbilityInput;
import com.reg21meme.jojo.stand.AbilitySlot;
import com.reg21meme.jojo.stand.StandAbilities;
import com.reg21meme.jojo.stand.StandAbility;
import com.reg21meme.jojo.stand.StandManager;
import com.reg21meme.jojo.stand.StandSounds;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Made in Heaven's Knife Throw (X): the user (not the Stand) reaches across to the pocket on their other side, pulls
 * out {@code knifeThrowKnives} knives and flings them in one swipe across the body and up; Made in Heaven speeds them
 * up as they leave the hand, {@link #RELEASE_TICKS} after the press, where the swipe passes in front.
 *
 * <ul>
 *   <li>They fly where the user looks at that moment, in a fan {@code knifeThrowSpreadDegrees} apart along the swipe
 *       (rising toward the throwing arm's side), at {@code knifeThrowSpeed}: {@link ThrownKnife}.</li>
 *   <li>Each hit deals {@code knifeThrowDamage} and a {@code knifeBleedDurationTicks} stack of Bleeding. Real knives,
 *       not a Stand's blow: Block halves them like arrows.</li>
 *   <li>Everyone sees the throw (the arm, {@code KnifeThrowClient}), the knives and the white trail behind each
 *       ({@code KnifeTrails}; nothing at the hand, the user's ask).</li>
 * </ul>
 * Until the knives leave, the user can move but can't block or use another ability, and X again does nothing; putting
 * the Stand away cancels the throw. The cooldown runs from the press either way. Made in Heaven is held back behind the
 * user meanwhile ({@link StandEntity#setHeldBack}): out in front after a strike it was in the throw's way, so it goes
 * straight back (the user's ask).
 */
@EventBusSubscriber(modid = CraftingRequiem.MODID)
public final class KnifeThrow {
    public static final AbilitySlot SLOT = AbilitySlot.ABILITY_2;
    /** Ticks from the press to the knives leaving the hand: the arm animation's release ({@code KnifeThrowClient}). */
    public static final int RELEASE_TICKS = 7;
    /** How far the fan leans from level, rising toward the throwing arm's side: along the swipe. */
    private static final double FAN_TILT_DEGREES = 25;
    /** Players this close see the throw's arm. */
    private static final double VIEW_RANGE = 96;
    /** Where the hand is as the knives leave it, from the eyes in the view's frame (blocks): ahead, aside, down. */
    private static final double HAND_AHEAD = 0.7;
    private static final double HAND_SIDE = 0.35;
    private static final double HAND_DOWN = 0.3;
    /** How far along the look the crosshair's target is looked for. */
    private static final double AIM_RANGE = 64;
    /** A target nearer the eyes than this is thrown at from the eyes, not the hand. */
    private static final double MIN_HAND_AIM = 1.5;

    /** Game time each throwing user's knives leave their hand, by user. Server thread only. */
    private static final Map<UUID, Long> THROWING = new HashMap<>();

    /** The throw until the knives leave: blocks everything else, refuses its own key, ignores attacks. */
    public static final StandAbility.Toggle TOGGLE = new StandAbility.Toggle() {
        @Override
        public boolean isActive(ServerPlayer player) {
            return THROWING.containsKey(player.getUUID());
        }

        @Override
        public void stop(ServerPlayer player) {
            if (THROWING.remove(player.getUUID()) != null) {
                letStandGo(player);
                sendAround(player, new KnifeThrowPayload(player.getUUID(), false)); // the arm stops
            }
        }

        @Override
        public boolean keyStopsIt() {
            return false;
        }

        @Override
        public boolean attackStopsIt() {
            return false;
        }
    };

    private KnifeThrow() {}

    /** The ability's action: the user reaches for their pocket. */
    public static boolean use(ServerPlayer player, StandEntity stand, AbilityInput input) {
        THROWING.put(player.getUUID(), player.level().getGameTime() + RELEASE_TICKS);
        stand.setHeldBack(true); // back behind the user, out of the throw's way
        StandAbilities.startCooldown(player, SLOT); // a toggle starts its own cooldown
        sendAround(player, new KnifeThrowPayload(player.getUUID(), true));
        return true;
    }

    @SubscribeEvent
    static void onServerTick(ServerTickEvent.Post event) {
        if (THROWING.isEmpty()) {
            return;
        }
        for (UUID id : List.copyOf(THROWING.keySet())) {
            ServerPlayer player = event.getServer().getPlayerList().getPlayer(id);
            if (player == null) {
                THROWING.remove(id); // left mid throw
            } else if (player.level().getGameTime() >= THROWING.get(id)) {
                THROWING.remove(id);
                letStandGo(player);
                StandEntity stand = StandManager.getSummoned(player);
                if (stand != null && !stand.isRetracting() && player.isAlive()) {
                    throwKnives(player);
                }
            }
        }
    }

    @SubscribeEvent
    static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        THROWING.remove(event.getEntity().getUUID());
    }

    /** The throw is over (the knives left, or it was cancelled): the Stand may come out again. */
    private static void letStandGo(ServerPlayer player) {
        StandEntity stand = StandManager.getSummoned(player);
        if (stand != null) {
            stand.setHeldBack(false);
        }
    }

    /** The knives leave the user's hand, where they look now, and Made in Heaven speeds them off. */
    public static List<ThrownKnife> throwKnives(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        boolean rightHanded = player.getMainArm() == HumanoidArm.RIGHT;
        float damage = ModCommonConfig.KNIFE_THROW_DAMAGE.get().floatValue();
        int bleed = ModCommonConfig.KNIFE_BLEED_DURATION.get();
        float speed = ModCommonConfig.KNIFE_THROW_SPEED.get().floatValue();
        // from the hand at what the crosshair is on, so the trails are seen leaving the hand; from the eyes when the
        // hand is in a wall or the target is too near to aim at from there
        Vec3 eye = player.getEyePosition();
        Vec3 aim = aimPoint(player);
        Vec3 from = hand(player, rightHanded);
        if (aim.distanceTo(eye) < MIN_HAND_AIM || level.clip(new ClipContext(eye, from, ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, player)).getType() != HitResult.Type.MISS) {
            from = eye.subtract(0, 0.1, 0); // where an arrow starts
        }
        List<ThrownKnife> knives = new ArrayList<>();
        for (Vec3 dir : directions(aim.subtract(from), player.getYRot(), rightHanded,
                ModCommonConfig.KNIFE_THROW_KNIVES.get(), ModCommonConfig.KNIFE_THROW_SPREAD.get())) {
            ThrownKnife knife = new ThrownKnife(level, player, damage, bleed);
            knife.setPos(from);
            knife.shoot(dir.x, dir.y, dir.z, speed, 0f);
            level.addFreshEntity(knife);
            knives.add(knife);
        }
        StandSounds.playForEveryone(player, ModSounds.MADE_IN_HEAVEN_KNIFE_THROW); // the flick, once for them all
        return knives;
    }

    /**
     * Where the throwing hand is as the knives leave it (where the arm animations have it): ahead of the eyes, to the
     * throwing side and a little down, in the view's own frame.
     */
    public static Vec3 hand(ServerPlayer player, boolean rightHanded) {
        Vec3 look = player.getLookAngle();
        Vec3 right = look.cross(new Vec3(0, 1, 0));
        right = right.lengthSqr() < 1.0e-6 ? Vec3.directionFromRotation(0, player.getYRot() + 90) : right.normalize();
        Vec3 up = right.cross(look).normalize();
        return player.getEyePosition().add(look.scale(HAND_AHEAD)).add(right.scale((rightHanded ? 1 : -1) * HAND_SIDE))
                .add(up.scale(-HAND_DOWN));
    }

    /** What the user's crosshair is on: the first block or entity along their look, out to {@link #AIM_RANGE}. */
    public static Vec3 aimPoint(ServerPlayer player) {
        Vec3 eye = player.getEyePosition();
        Vec3 end = eye.add(player.getLookAngle().scale(AIM_RANGE));
        HitResult block = player.level().clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        if (block.getType() != HitResult.Type.MISS) {
            end = block.getLocation();
        }
        EntityHitResult entity = ProjectileUtil.getEntityHitResult(player, eye, end,
                player.getBoundingBox().expandTowards(end.subtract(eye)).inflate(1.0),
                e -> !e.isSpectator() && e.isPickable() && !(e instanceof StandEntity), eye.distanceToSqr(end));
        return entity != null ? entity.getLocation() : end;
    }

    /**
     * Where each of {@code count} knives flies: around {@code look}, {@code spreadDegrees} apart, along a line through
     * it that leans {@link #FAN_TILT_DEGREES} from level, rising toward the throwing arm's side (the swipe's way).
     * Ordered from the low end to the high end.
     */
    public static List<Vec3> directions(Vec3 look, float yRot, boolean rightHanded, int count, double spreadDegrees) {
        Vec3 forward = look.normalize();
        Vec3 right = forward.cross(new Vec3(0, 1, 0));
        right = right.lengthSqr() < 1.0e-6 ? Vec3.directionFromRotation(0, yRot + 90) : right.normalize(); // straight up or down
        Vec3 up = right.cross(forward).normalize();
        double tilt = Math.toRadians(FAN_TILT_DEGREES);
        Vec3 fan = right.scale((rightHanded ? 1 : -1) * Math.cos(tilt)).add(up.scale(Math.sin(tilt)));
        List<Vec3> dirs = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            double angle = Math.toRadians((i - (count - 1) / 2.0) * spreadDegrees);
            dirs.add(forward.scale(Math.cos(angle)).add(fan.scale(Math.sin(angle))).normalize());
        }
        return dirs;
    }

    /** The user and the players around them, over connections that have the channel (GameTest mock players don't). */
    private static void sendAround(ServerPlayer player, KnifeThrowPayload payload) {
        for (ServerPlayer viewer : player.serverLevel().players()) {
            if ((viewer == player || viewer.distanceToSqr(player) < VIEW_RANGE * VIEW_RANGE)
                    && viewer.connection != null && viewer.connection.hasChannel(payload)) {
                PacketDistributor.sendToPlayer(viewer, payload);
            }
        }
    }
}
