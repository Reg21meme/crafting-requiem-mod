package com.reg21meme.jojo.stand.kingcrimson;

import com.reg21meme.jojo.config.ModCommonConfig;
import com.reg21meme.jojo.entity.StandEntity;
import com.reg21meme.jojo.registry.ModSounds;
import com.reg21meme.jojo.stand.AbilityInput;
import com.reg21meme.jojo.stand.StandSounds;
import javax.annotation.Nullable;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * King Crimson's Time Skip (X, B tier): the user blinks a few blocks ({@code timeSkipDistance}) in the
 * direction of the movement keys they hold, relative to where they face: W forward, A left, S back,
 * D right, diagonals too; no key = forward. Only sideways: looking up or down doesn't change it.
 *
 * <p>It can't go through walls: it follows the path in small steps and stops at the last spot where
 * the user fits. Along the way it climbs ledges up to {@link #STEP_UP} high (so going uphill works);
 * it doesn't follow the ground down: past a drop the user arrives in the air and falls. If there is no
 * room to move at all, nothing happens and there is no cooldown. A rider gets off first and blinks from there.
 *
 * <p>Its sound plays where the user lands, and only Stand users hear it.
 */
public final class TimeSkip {
    /** Path check step, in blocks. */
    private static final double STEP = 0.25;
    /** The highest ledge the path climbs, in blocks. */
    private static final double STEP_UP = 1.0;
    /** Less movement than this counts as no room. */
    private static final double MIN_DISTANCE = 0.5;
    /** King Crimson's move for it: streaking after the user, stretched out, where it floats. */
    public static final String ANIMATION = "time_skip";

    private TimeSkip() {}

    public static boolean use(ServerPlayer player, StandEntity stand, AbilityInput input) {
        if (player.isPassenger()) {
            // off the horse (boat, ...) first: a rider who is moved is put straight back on, and the path must
            // start from where they stand, not the saddle
            player.stopRiding();
        }
        Vec3 from = player.position();
        Vec3 to = destination(player, direction(player.getYRot(), input), ModCommonConfig.TIME_SKIP_DISTANCE.get());
        if (to.distanceTo(from) < MIN_DISTANCE) {
            player.displayClientMessage(Component.translatable("message.craftingrequiem.time_skip_no_room"), true);
            return false;
        }
        player.teleportTo(to.x, to.y, to.z);
        StandSounds.playStandSound(player, ModSounds.KING_CRIMSON_TIME_SKIP_EFFECT); // after the jump, so it follows the user there
        stand.playAbility(ANIMATION, false);
        return true;
    }

    /**
     * The horizontal unit direction for the held movement keys, for a player facing {@code yaw}
     * (worked out the same way Minecraft turns those keys into walking).
     */
    public static Vec3 direction(float yaw, AbilityInput input) {
        double forward = input.forward();
        double strafe = input.strafe();
        if (forward == 0 && strafe == 0) {
            forward = 1;
        }
        double length = Math.sqrt(forward * forward + strafe * strafe);
        forward /= length;
        strafe /= length;
        double sin = Math.sin(Math.toRadians(yaw));
        double cos = Math.cos(Math.toRadians(yaw));
        return new Vec3(strafe * cos - forward * sin, 0, forward * cos + strafe * sin);
    }

    /** Where the user ends up going up to {@code distance} blocks along {@code direction}. */
    public static Vec3 destination(Entity user, Vec3 direction, double distance) {
        Vec3 start = user.position();
        Vec3 last = start;
        int steps = (int) Math.ceil(distance / STEP - 1.0e-6);
        for (int i = 1; i <= steps; i++) {
            double travelled = Math.min(i * STEP, distance);
            Vec3 next = fit(user, last, new Vec3(start.x + direction.x * travelled, last.y, start.z + direction.z * travelled));
            if (next == null) {
                break;
            }
            last = next;
        }
        return last;
    }

    /** {@code target} if the user fits there, or a little higher (a ledge they can climb from {@code from}); else null. */
    @Nullable
    private static Vec3 fit(Entity user, Vec3 from, Vec3 target) {
        for (double up = 0; up <= STEP_UP + 1.0e-6; up += 0.5) {
            Vec3 spot = target.add(0, up, 0);
            if (fits(user, spot) && (up == 0 || fits(user, from.add(0, up, 0)))) {
                return spot;
            }
        }
        return null;
    }

    private static boolean fits(Entity user, Vec3 spot) {
        AABB box = user.getBoundingBox().move(spot.subtract(user.position()));
        return user.level().noCollision(user, box);
    }
}
