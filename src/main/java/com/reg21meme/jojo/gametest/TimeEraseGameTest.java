package com.reg21meme.jojo.gametest;

import com.reg21meme.jojo.CraftingRequiem;
import com.reg21meme.jojo.config.ModCommonConfig;
import com.reg21meme.jojo.registry.ModStands;
import com.reg21meme.jojo.stand.AbilityInput;
import com.reg21meme.jojo.stand.AbilitySlot;
import com.reg21meme.jojo.stand.StandAbilities;
import com.reg21meme.jojo.stand.StandCombat;
import com.reg21meme.jojo.stand.MovementBoosts;
import com.reg21meme.jojo.stand.StandManager;
import com.reg21meme.jojo.stand.kingcrimson.ErasedPlayers;
import com.reg21meme.jojo.stand.kingcrimson.TimeErase;
import java.util.List;
import java.util.UUID;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.targeting.TargetingConditions;
import net.minecraft.world.entity.animal.Cat;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.entity.projectile.ThrownTrident;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * King Crimson's Time Erase (V). These tests run in their own batch, and each one starts Time Erase with a
 * small radius (only for the tick it starts in), so it never captures another test's players or mobs.
 */
@GameTestHolder(CraftingRequiem.MODID)
@PrefixGameTestTemplate(false)
public class TimeEraseGameTest {
    private static final String BATCH = "time_erase";
    private static final double RADIUS = 4.0;
    /** A newly joined player ignores damage for this many ticks (vanilla's ServerPlayer.spawnInvulnerableTime). */
    private static final int SPAWN_INVULNERABLE_TICKS = 60;

    @SuppressWarnings("removal") // still the way to get a mock ServerPlayer in 1.21.1
    private static ServerPlayer mockPlayer(GameTestHelper helper, Vec3 pos, float yaw) {
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        Vec3 at = helper.absoluteVec(pos);
        player.moveTo(at.x, at.y, at.z, yaw, 0f);
        player.setYHeadRot(yaw);
        return player;
    }

    /** A mock player with King Crimson out, in the middle of the test. */
    private static ServerPlayer kingCrimsonUser(GameTestHelper helper) {
        ServerPlayer player = mockPlayer(helper, new Vec3(1.5, 1, 1.5), 0f);
        StandManager.giveStand(player, ModStands.KING_CRIMSON.get());
        helper.assertTrue(StandManager.toggleSummon(player), "summon failed");
        return player;
    }

    /** Presses V with this test's small radius (and a duration, or 0 for the config's). */
    private static StandAbilities.Result pressV(ServerPlayer player, int durationTicks) {
        double radius = ModCommonConfig.TIME_ERASE_RADIUS.get();
        int duration = ModCommonConfig.TIME_ERASE_DURATION.get();
        ModCommonConfig.TIME_ERASE_RADIUS.set(RADIUS);
        if (durationTicks > 0) {
            ModCommonConfig.TIME_ERASE_DURATION.set(durationTicks);
        }
        try {
            return StandAbilities.use(player, AbilitySlot.ULTIMATE, AbilityInput.NONE);
        } finally {
            ModCommonConfig.TIME_ERASE_RADIUS.set(radius);
            ModCommonConfig.TIME_ERASE_DURATION.set(duration);
        }
    }

    private static void removePlayer(GameTestHelper helper, ServerPlayer player) {
        helper.getLevel().getServer().getPlayerList().remove(player);
    }

    /** Health lost to one hit of {@code amount} from {@code source}; the player is healed afterwards. */
    private static float damageTaken(ServerPlayer player, DamageSource source, float amount) {
        player.invulnerableTime = 0;
        player.setHealth(player.getMaxHealth());
        player.hurt(source, amount);
        float lost = player.getMaxHealth() - player.getHealth();
        player.setHealth(player.getMaxHealth());
        return lost;
    }

    /**
     * V captures the mobs and players within the radius (not the ones beyond it) and erases the user:
     * invisible, can't be hit, faster, jumps a block higher. V again ends it: whatever was captured is
     * snapped back to where it was, facing the same way, the user is back, and the cooldown starts.
     */
    @GameTest(template = "empty_3x3x3", batch = BATCH)
    public static void capturesThenSnapsBack(GameTestHelper helper) {
        ServerPlayer user = kingCrimsonUser(helper);
        Pig pig = helper.spawnWithNoFreeWill(EntityType.PIG, new Vec3(0.5, 1, 0.5));
        ServerPlayer other = mockPlayer(helper, new Vec3(2.5, 1, 2.5), 90f);
        Pig farPig = helper.spawnWithNoFreeWill(EntityType.PIG, new Vec3(1.5, 1, 1.5 + RADIUS + 2));
        Vec3 pigAt = pig.position();
        Vec3 otherAt = other.position();
        AttributeInstance speed = user.getAttribute(Attributes.MOVEMENT_SPEED);
        AttributeInstance jump = user.getAttribute(Attributes.JUMP_STRENGTH);
        double gravity = user.getAttributeValue(Attributes.GRAVITY);
        double jumpBefore = MovementBoosts.jumpHeight(jump.getValue(), gravity);

        helper.assertTrue(pressV(user, 0) == StandAbilities.Result.USED, "V did not start Time Erase");
        helper.assertTrue(TimeErase.isActive(user), "Time Erase is not on");
        List<UUID> captured = TimeErase.captured(user);
        helper.assertTrue(captured.contains(pig.getUUID()) && captured.contains(other.getUUID()),
                "the pig and the player in range were not both captured: " + captured);
        helper.assertFalse(captured.contains(farPig.getUUID()), "a pig beyond the radius was captured");
        helper.assertFalse(captured.contains(user.getUUID()), "the user captured themselves");
        helper.assertTrue(ErasedPlayers.isErased(user) && user.isInvisible(), "the user is not erased and invisible");
        helper.assertFalse(user.isPickable(), "the user can still be aimed at");
        helper.assertTrue(speed.getModifier(TimeErase.SPEED_ID) != null, "no speed bonus");
        double jumpDuring = MovementBoosts.jumpHeight(jump.getValue(), gravity);
        double expected = jumpBefore + ModCommonConfig.TIME_ERASE_JUMP_BONUS.get();
        helper.assertTrue(Math.abs(jumpDuring - expected) < 0.01, "jumps " + jumpDuring + " high, not " + expected);

        pig.teleportTo(pigAt.x + 1.0, pigAt.y, pigAt.z + 0.5);
        pig.setYRot(123f);
        other.teleportTo(otherAt.x - 2.0, otherAt.y, otherAt.z);
        other.setYRot(-45f);
        Vec3 farMoved = farPig.position().add(0.5, 0, 0);
        farPig.teleportTo(farMoved.x, farMoved.y, farMoved.z);

        helper.assertTrue(pressV(user, 0) == StandAbilities.Result.STOPPED, "V again did not end Time Erase");
        helper.assertFalse(TimeErase.isActive(user), "Time Erase is still on");
        helper.assertTrue(pig.position().distanceTo(pigAt) < 1.0e-6, "the pig was not snapped back: " + pig.position());
        helper.assertTrue(other.position().distanceTo(otherAt) < 1.0e-6, "the player was not snapped back: " + other.position());
        helper.assertTrue(Math.abs(other.getYRot() - 90f) < 1.0e-3, "the player faces " + other.getYRot() + ", not 90");
        helper.assertTrue(farPig.position().distanceTo(farMoved) < 1.0e-6, "the pig beyond the radius was moved back");
        helper.assertFalse(ErasedPlayers.isErased(user) || user.isInvisible(), "the user is still erased or invisible");
        helper.assertTrue(speed.getModifier(TimeErase.SPEED_ID) == null && jump.getModifier(TimeErase.JUMP_ID) == null,
                "the speed or jump bonus stayed");
        long now = helper.getLevel().getGameTime();
        helper.assertTrue(StandManager.data(user).cooldownReadyAt(AbilitySlot.ULTIMATE) > now, "no cooldown after it ended");
        helper.assertTrue(pressV(user, 0) == StandAbilities.Result.ON_COOLDOWN, "Time Erase is not on cooldown");

        farPig.discard();
        removePlayer(helper, other);
        removePlayer(helper, user);
        helper.succeed();
    }

    /**
     * While erased nothing hurts the user, mobs drop them and can't pick them again, and arrows fired
     * meanwhile vanish when it ends; afterwards hits land again.
     */
    @GameTest(template = "empty_3x3x3", batch = BATCH, timeoutTicks = SPAWN_INVULNERABLE_TICKS + 40)
    public static void userIsImmuneAndForgotten(GameTestHelper helper) {
        ServerPlayer user = kingCrimsonUser(helper);
        user.setGameMode(GameType.SURVIVAL); // mock players start in creative, which takes no damage
        Husk husk = helper.spawnWithNoFreeWill(EntityType.HUSK, new Vec3(0.5, 1, 0.5));
        husk.setTarget(user);
        helper.runAfterDelay(SPAWN_INVULNERABLE_TICKS + 2, () -> {
            DamageSource hit = user.damageSources().mobAttack(husk);
            helper.assertTrue(damageTaken(user, hit, 6f) == 6f, "before Time Erase the hit did not land");

            helper.assertTrue(pressV(user, 0) == StandAbilities.Result.USED, "V did not start Time Erase");
            helper.assertTrue(husk.getTarget() == null, "the husk still targets the erased user");
            husk.setTarget(user);
            helper.assertTrue(husk.getTarget() == null, "the husk picked the erased user as a target");
            helper.assertTrue(damageTaken(user, hit, 6f) == 0f, "a mob's hit hurt the erased user");
            helper.assertTrue(damageTaken(user, user.damageSources().generic(), 6f) == 0f, "damage hurt the erased user");

            Arrow arrow = EntityType.ARROW.create(helper.getLevel());
            Vec3 at = helper.absoluteVec(new Vec3(2.5, 2, 2.5));
            arrow.moveTo(at.x, at.y, at.z);
            arrow.setNoGravity(true);
            helper.getLevel().addFreshEntity(arrow);

            helper.assertTrue(pressV(user, 0) == StandAbilities.Result.STOPPED, "V again did not end Time Erase");
            helper.assertTrue(arrow.isRemoved(), "an arrow fired during Time Erase is still there");
            helper.assertTrue(damageTaken(user, hit, 6f) == 6f, "after Time Erase the hit did not land");
            removePlayer(helper, user);
            helper.succeed();
        });
    }

    /**
     * Nothing notices an erased user: no mob sees them (a cat's looking, fleeing and being tempted, every mob's
     * targeting), their vibrations (steps, ...) go nowhere, so no warden or sculk sensor hears them, and their own
     * cat doesn't follow them. All of it comes back when it ends. (A warden's own sense, WardenMixin, can't be
     * checked here: mock players always count as creative, and wardens ignore creative players.)
     */
    @GameTest(template = "empty_3x3x3", batch = BATCH)
    public static void nothingNoticesTheErasedUser(GameTestHelper helper) {
        ServerPlayer user = kingCrimsonUser(helper);
        Cat stray = helper.spawnWithNoFreeWill(EntityType.CAT, new Vec3(0.5, 1, 0.5));
        Cat pet = helper.spawnWithNoFreeWill(EntityType.CAT, new Vec3(2.5, 1, 0.5));
        pet.tame(user);
        TargetingConditions looking = TargetingConditions.forNonCombat().range(16);
        Runnable noticed = () -> {
            helper.assertTrue(looking.test(stray, user), "the cat does not see the user before Time Erase");
            helper.assertTrue(CommonHooks.onVanillaGameEvent(helper.getLevel(), GameEvent.STEP, user.position(),
                    GameEvent.Context.of(user)), "the user's steps make no vibration before Time Erase");
            helper.assertFalse(pet.unableToMoveToOwner(), "the user's cat won't follow them before Time Erase");
        };
        noticed.run();

        helper.assertTrue(pressV(user, 0) == StandAbilities.Result.USED, "V did not start Time Erase");
        helper.assertFalse(looking.test(stray, user), "a cat sees the erased user");
        helper.assertFalse(CommonHooks.onVanillaGameEvent(helper.getLevel(), GameEvent.STEP, user.position(),
                GameEvent.Context.of(user)), "the erased user's steps make a vibration");
        helper.assertTrue(pet.unableToMoveToOwner(), "the erased user's cat follows them");

        helper.assertTrue(pressV(user, 0) == StandAbilities.Result.STOPPED, "V again did not end Time Erase");
        noticed.run();
        removePlayer(helper, user);
        helper.succeed();
    }

    /** During it the Stand's other abilities and Block don't work; it ends by itself when the time is up. */
    @GameTest(template = "empty_3x3x3", batch = BATCH, timeoutTicks = 60)
    public static void blocksOtherAbilitiesAndRunsOut(GameTestHelper helper) {
        ServerPlayer user = kingCrimsonUser(helper);
        int duration = 20;
        helper.assertTrue(pressV(user, duration) == StandAbilities.Result.USED, "V did not start Time Erase");
        long started = helper.getLevel().getGameTime();
        helper.assertTrue(StandAbilities.use(user, AbilitySlot.ABILITY_2, AbilityInput.NONE) == StandAbilities.Result.BLOCKED,
                "Time Skip worked during Time Erase");
        StandCombat.setInput(user, false, false, true);
        helper.runAfterDelay(2, () -> helper.assertFalse(StandCombat.isBlocking(user), "blocked during Time Erase"));
        helper.runAfterDelay(duration + 2, () -> {
            helper.assertFalse(TimeErase.isActive(user), "Time Erase did not run out");
            helper.assertTrue(StandManager.data(user).cooldownReadyAt(AbilitySlot.ULTIMATE) > started + duration,
                    "no cooldown after it ran out");
            StandCombat.setInput(user, false, false, false);
            removePlayer(helper, user);
            helper.succeed();
        });
    }

    /** Putting King Crimson away (G) ends it. */
    @GameTest(template = "empty_3x3x3", batch = BATCH)
    public static void puttingTheStandAwayEndsIt(GameTestHelper helper) {
        ServerPlayer user = kingCrimsonUser(helper);
        helper.assertTrue(pressV(user, 0) == StandAbilities.Result.USED, "V did not start Time Erase");
        StandManager.toggleSummon(user);
        helper.assertFalse(TimeErase.isActive(user), "Time Erase went on after the Stand was put away");
        helper.assertFalse(ErasedPlayers.isErased(user), "the user is still erased");
        removePlayer(helper, user);
        helper.succeed();
    }

    /** King Crimson attacking (left click) ends it, and the swing goes on. */
    @GameTest(template = "empty_3x3x3", batch = BATCH, timeoutTicks = 20)
    public static void attackingEndsIt(GameTestHelper helper) {
        ServerPlayer user = kingCrimsonUser(helper);
        helper.assertTrue(pressV(user, 0) == StandAbilities.Result.USED, "V did not start Time Erase");
        StandCombat.setInput(user, false, true, false);
        helper.succeedWhen(() -> {
            helper.assertFalse(TimeErase.isActive(user), "Time Erase went on after an attack");
            helper.assertTrue(StandCombat.state(user).lastAttackAt() != Long.MIN_VALUE, "King Crimson did not swing");
            removePlayer(helper, user);
        });
    }

    /**
     * Clicks from before V (the button still held, a click waiting for the chop's cooldown) don't end Time Erase as
     * soon as the cooldown is over; a new click does.
     */
    @GameTest(template = "empty_3x3x3", batch = BATCH, timeoutTicks = 80)
    public static void earlierClicksDoNotEndIt(GameTestHelper helper) {
        ServerPlayer user = kingCrimsonUser(helper);
        StandCombat.setInput(user, true, true, false); // held down
        helper.runAfterDelay(3, () -> {
            helper.assertTrue(StandCombat.state(user).lastAttackAt() != Long.MIN_VALUE, "King Crimson did not swing");
            StandCombat.setInput(user, true, true, false); // clicked again within the cooldown: it waits
            helper.assertTrue(pressV(user, 0) == StandAbilities.Result.USED, "V did not start Time Erase");
            helper.runAfterDelay(ModCommonConfig.KING_CRIMSON_CHOP_COOLDOWN.get() + 5, () -> {
                helper.assertTrue(TimeErase.isActive(user), "a click from before V ended Time Erase");
                StandCombat.setInput(user, false, false, false); // let go
                StandCombat.setInput(user, false, true, false); // and click again
                helper.succeedWhen(() -> {
                    helper.assertFalse(TimeErase.isActive(user), "a new click did not end Time Erase");
                    removePlayer(helper, user);
                });
            });
        });
    }

    /** A trident (or arrow) thrown during Time Erase vanishes when it ends, but goes back to whoever threw it. */
    @GameTest(template = "empty_3x3x3", batch = BATCH)
    public static void thrownTridentsGoBackToTheirThrower(GameTestHelper helper) {
        ServerPlayer user = kingCrimsonUser(helper);
        ServerPlayer thrower = mockPlayer(helper, new Vec3(0.5, 1, 0.5), 0f);
        helper.assertTrue(pressV(user, 0) == StandAbilities.Result.USED, "V did not start Time Erase");
        ThrownTrident trident = new ThrownTrident(helper.getLevel(), thrower, new ItemStack(Items.TRIDENT));
        Vec3 at = helper.absoluteVec(new Vec3(2.5, 2, 2.5));
        trident.moveTo(at.x, at.y, at.z);
        trident.setNoGravity(true);
        trident.pickup = AbstractArrow.Pickup.ALLOWED;
        helper.getLevel().addFreshEntity(trident);

        helper.assertTrue(pressV(user, 0) == StandAbilities.Result.STOPPED, "V again did not end Time Erase");
        helper.assertTrue(trident.isRemoved(), "the trident thrown during Time Erase is still there");
        helper.assertTrue(thrower.getInventory().countItem(Items.TRIDENT) == 1, "the trident did not go back to its thrower");
        removePlayer(helper, thrower);
        removePlayer(helper, user);
        helper.succeed();
    }
}
