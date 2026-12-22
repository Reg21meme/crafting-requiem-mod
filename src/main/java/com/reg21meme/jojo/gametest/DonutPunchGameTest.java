package com.reg21meme.jojo.gametest;

import com.reg21meme.jojo.CraftingRequiem;
import com.reg21meme.jojo.config.ModCommonConfig;
import com.reg21meme.jojo.effect.Bleeding;
import com.reg21meme.jojo.mixin.LivingEntityAccessor;
import com.reg21meme.jojo.registry.ModEffects;
import com.reg21meme.jojo.registry.ModStands;
import com.reg21meme.jojo.stand.AbilityInput;
import com.reg21meme.jojo.stand.AbilitySlot;
import com.reg21meme.jojo.stand.StandAbilities;
import com.reg21meme.jojo.stand.StandCombat;
import com.reg21meme.jojo.stand.StandManager;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.EffectCures;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** King Crimson's Donut Punch (Z) and the Bleeding it leaves. See DonutPunch and Bleeding. */
@GameTestHolder(CraftingRequiem.MODID)
@PrefixGameTestTemplate(false)
public class DonutPunchGameTest {
    /** A newly joined player ignores damage for this many ticks (vanilla's ServerPlayer.spawnInvulnerableTime). */
    private static final int SPAWN_INVULNERABLE_TICKS = 60;

    /** A mock player with King Crimson out, at {@code pos} in the test, facing {@code yaw}. */
    @SuppressWarnings("removal") // still the way to get a mock ServerPlayer in 1.21.1
    private static ServerPlayer standUser(GameTestHelper helper, Vec3 pos, float yaw) {
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        Vec3 at = helper.absoluteVec(pos);
        player.moveTo(at.x, at.y, at.z, yaw, 0f);
        player.setYHeadRot(yaw);
        StandManager.giveStand(player, ModStands.KING_CRIMSON.get());
        helper.assertTrue(StandManager.toggleSummon(player), "summon failed");
        return player;
    }

    private static void removePlayer(GameTestHelper helper, ServerPlayer player) {
        helper.getLevel().getServer().getPlayerList().remove(player);
    }

    private static AbilitySlot slot() {
        return AbilitySlot.ABILITY_1;
    }

    /**
     * Nothing happens during the wind-up; then exactly the punch's damage, through diamond armor and Resistance,
     * one stack of Bleeding, and a second later exactly one more from the bleed. The cooldown counts from the press.
     */
    @GameTest(template = "empty_3x3x3", timeoutTicks = 100)
    public static void punchWindsUpThenDealsTrueDamageAndBleeds(GameTestHelper helper) {
        // on the floor: the villager would fall there during the wind-up (mock players don't fall)
        ServerPlayer player = standUser(helper, new Vec3(1.5, 0, 0.5), 0f);
        Villager target = helper.spawnWithNoFreeWill(EntityType.VILLAGER, new Vec3(1.5, 0, 2.5));
        target.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.DIAMOND_HELMET));
        target.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.DIAMOND_CHESTPLATE));
        target.setItemSlot(EquipmentSlot.LEGS, new ItemStack(Items.DIAMOND_LEGGINGS));
        target.setItemSlot(EquipmentSlot.FEET, new ItemStack(Items.DIAMOND_BOOTS));
        target.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 400, 2));
        float max = target.getMaxHealth();
        float punch = ModCommonConfig.DONUT_PUNCH_DAMAGE.get().floatValue();
        float bleed = ModCommonConfig.BLEED_DAMAGE.get().floatValue();
        int windup = ModCommonConfig.DONUT_PUNCH_WINDUP.get();
        long start = helper.getLevel().getGameTime();

        helper.assertTrue(StandAbilities.use(player, slot(), AbilityInput.NONE) == StandAbilities.Result.USED, "Donut Punch was not used");
        helper.assertTrue(StandManager.data(player).cooldownReadyAt(slot()) == start + ModCommonConfig.DONUT_PUNCH_COOLDOWN.get(),
                "the cooldown did not start at the press");
        long[] hitAt = {-1};
        helper.onEachTick(() -> {
            long now = helper.getLevel().getGameTime();
            float lost = max - target.getHealth();
            if (hitAt[0] < 0) {
                if (lost == 0f) {
                    helper.assertTrue(now - start <= windup + 2, "the punch never landed");
                    return;
                }
                helper.assertTrue(now - start >= windup, "the punch landed " + (now - start) + " ticks after the press, before the wind-up ended");
                helper.assertTrue(target.getArmorValue() >= 20, "the target's armor did not count: " + target.getArmorValue());
                helper.assertTrue(lost == punch, "the punch took " + lost + " through armor and Resistance, not " + punch);
                helper.assertTrue(Bleeding.stacks(target) == 1, "the punch left " + Bleeding.stacks(target) + " stacks of Bleeding");
                MobEffectInstance effect = target.getEffect(ModEffects.BLEEDING);
                helper.assertTrue(effect != null && effect.getAmplifier() == 0, "no Bleeding I effect: " + effect);
                hitAt[0] = now;
            } else if (now == hitAt[0] + Bleeding.INTERVAL + 2) {
                helper.assertTrue(lost == punch + bleed, "after a second of bleeding it lost " + lost + ", not " + (punch + bleed));
                removePlayer(helper, player);
                helper.succeed();
            }
        });
    }

    /**
     * During the wind-up the other abilities, Z itself and the chop are refused; a punch that hits nothing gets the
     * short cooldown, counted from when it would have landed.
     */
    @GameTest(template = "empty_3x3x3", timeoutTicks = 60)
    public static void windUpRefusesTheRestAndAMissHasTheShortCooldown(GameTestHelper helper) {
        ServerPlayer player = standUser(helper, new Vec3(1.5, 1, 0.5), 0f);
        player.setXRot(-90f); // looking straight up, so it can't reach anything in the tests next to this one
        int windup = ModCommonConfig.DONUT_PUNCH_WINDUP.get();
        long start = helper.getLevel().getGameTime();
        helper.assertTrue(StandAbilities.use(player, slot(), AbilityInput.NONE) == StandAbilities.Result.USED, "Donut Punch was not used");
        helper.assertTrue(StandAbilities.use(player, slot(), AbilityInput.NONE) == StandAbilities.Result.BLOCKED,
                "Z during the wind-up was not refused");
        helper.assertTrue(StandAbilities.use(player, AbilitySlot.ABILITY_2, AbilityInput.NONE) == StandAbilities.Result.BLOCKED,
                "Time Skip during the wind-up was not refused");
        StandCombat.setInput(player, false, true, false);
        helper.runAfterDelay(windup + 3, () -> {
            helper.assertTrue(StandCombat.state(player).lastAttackAt() == Long.MIN_VALUE, "the Stand chopped during the wind-up");
            long readyAt = StandManager.data(player).cooldownReadyAt(slot());
            long expected = start + windup + ModCommonConfig.DONUT_PUNCH_MISS_COOLDOWN.get();
            helper.assertTrue(readyAt == expected, "a miss is ready at " + readyAt + ", not " + expected);
            removePlayer(helper, player);
            helper.succeed();
        });
    }

    /** Block doesn't stop it: the full damage lands, the guard drops and can't go up again for a while, and the victim is slowed. */
    @GameTest(template = "empty_3x3x3", timeoutTicks = SPAWN_INVULNERABLE_TICKS + 60)
    public static void punchBreaksTheGuard(GameTestHelper helper) {
        ServerPlayer attacker = standUser(helper, new Vec3(1.5, 1, 0.3), 0f);
        ServerPlayer victim = standUser(helper, new Vec3(1.5, 1, 2.7), 180f); // facing the attacker
        victim.setGameMode(GameType.SURVIVAL); // mock players start in creative, which takes no damage
        StandCombat.setInput(victim, false, false, true);
        int windup = ModCommonConfig.DONUT_PUNCH_WINDUP.get();
        helper.runAfterDelay(SPAWN_INVULNERABLE_TICKS + 2, () -> {
            helper.assertTrue(StandCombat.isBlocking(victim), "the victim is not blocking");
            helper.assertTrue(StandAbilities.use(attacker, slot(), AbilityInput.NONE) == StandAbilities.Result.USED, "Donut Punch was not used");
            helper.runAfterDelay(windup + 2, () -> {
                float lost = victim.getMaxHealth() - victim.getHealth();
                float punch = ModCommonConfig.DONUT_PUNCH_DAMAGE.get().floatValue();
                helper.assertTrue(lost == punch, "a blocking victim took " + lost + ", not the full " + punch);
                helper.assertFalse(StandCombat.isBlocking(victim), "the guard did not drop");
                helper.assertTrue(StandCombat.blockReadyAt(victim) > helper.getLevel().getGameTime(), "the victim can block again at once");
                helper.assertTrue(victim.hasEffect(MobEffects.MOVEMENT_SLOWDOWN), "the guard break did not slow the victim");
                helper.assertTrue(Bleeding.stacks(victim) == 1, "the victim is not bleeding");
                removePlayer(helper, attacker);
                removePlayer(helper, victim);
                helper.succeed();
            });
        });
    }

    /**
     * Stacks add up: two stacks bleed twice as fast, each lasting its own time. Milk and clearing the effects
     * don't stop it (the effect comes back); it ends when the last stack runs out.
     */
    @GameTest(template = "empty_3x3x3", timeoutTicks = 200)
    public static void bleedingStacksAndCantBeCured(GameTestHelper helper) {
        Villager target = helper.spawnWithNoFreeWill(EntityType.VILLAGER, new Vec3(1.5, 1, 1.5));
        float max = target.getMaxHealth();
        float bleed = ModCommonConfig.BLEED_DAMAGE.get().floatValue();
        int duration = ModCommonConfig.BLEED_DURATION.get();
        int bleedsPerStack = duration / Bleeding.INTERVAL;
        long start = helper.getLevel().getGameTime();
        Bleeding.addStack(target, null);
        helper.onEachTick(() -> {
            long t = helper.getLevel().getGameTime() - start;
            float lost = max - target.getHealth();
            if (t == 10) {
                Bleeding.addStack(target, null);
                helper.assertTrue(Bleeding.stacks(target) == 2, "the second stack did not add up: " + Bleeding.stacks(target));
                MobEffectInstance effect = target.getEffect(ModEffects.BLEEDING);
                helper.assertTrue(effect != null && effect.getAmplifier() == 1, "two stacks don't show Bleeding II: " + effect);
                target.removeEffectsCuredBy(EffectCures.MILK);
                helper.assertTrue(target.hasEffect(ModEffects.BLEEDING), "milk cured Bleeding");
                target.removeAllEffects(); // like /effect clear
            } else if (t == 12) {
                helper.assertTrue(target.hasEffect(ModEffects.BLEEDING), "the effect did not come back after clearing it");
                helper.assertTrue(Bleeding.stacks(target) == 2, "clearing the effects took the stacks away");
            } else if (t == Bleeding.INTERVAL + 10) {
                helper.assertTrue(lost == 2 * bleed, "two stacks took " + lost + " in the first bleed, not " + 2 * bleed);
            } else if (t == 2 * Bleeding.INTERVAL + 10) {
                helper.assertTrue(lost == 4 * bleed, "two stacks took " + lost + " in two bleeds, not " + 4 * bleed);
            } else if (t == duration + 20) {
                helper.assertTrue(Bleeding.stacks(target) == 0, "stacks are left after they ran out");
                helper.assertFalse(target.hasEffect(ModEffects.BLEEDING), "the effect stayed after the bleeding ended");
                float total = 2 * bleedsPerStack * bleed;
                helper.assertTrue(lost == total, "two stacks took " + lost + " in all, not " + total);
            } else if (t == duration + 40) {
                float total = 2 * bleedsPerStack * bleed;
                helper.assertTrue(lost == total, "it kept bleeding after it ended: " + lost);
                helper.succeed();
            }
        });
    }

    /**
     * A bleed doesn't change what the hurt cooldown lets through: a hit just before it, then the same hit again just
     * after it (still within the cooldown), does nothing the second time, as without the bleed. And the kill credit a
     * bleed gives lasts as long as a real hit's, not as long as the target has existed.
     */
    @GameTest(template = "empty_3x3x3", timeoutTicks = 60)
    @SuppressWarnings("removal") // makeMockServerPlayerInLevel: still the way to get a mock ServerPlayer in 1.21.1
    public static void bleedingLeavesTheNextHitAlone(GameTestHelper helper) {
        Pig pig = helper.spawnWithNoFreeWill(EntityType.PIG, new Vec3(1.5, 0, 1.5));
        pig.tickCount = 1_000_000; // an old pig
        ServerPlayer puncher = helper.makeMockServerPlayerInLevel();
        Bleeding.addStack(pig, puncher); // its first bleed comes Bleeding.INTERVAL ticks from now
        float hit = 3f;
        float bleed = ModCommonConfig.BLEED_DAMAGE.get().floatValue();
        float[] health = new float[1];
        helper.runAfterDelay(Bleeding.INTERVAL - 5, () -> {
            pig.hurt(pig.damageSources().generic(), hit);
            health[0] = pig.getHealth();
        });
        helper.runAfterDelay(Bleeding.INTERVAL + 3, () -> {
            helper.assertTrue(pig.getHealth() == health[0] - bleed, "the pig did not bleed: health " + pig.getHealth());
            int credit = ((LivingEntityAccessor) pig).craftingrequiem$getLastHurtByPlayerTime();
            helper.assertTrue(credit > 0 && credit <= Bleeding.KILL_CREDIT_TICKS,
                    "the bleed's kill credit lasts " + credit + " ticks, not at most " + Bleeding.KILL_CREDIT_TICKS);
            float before = pig.getHealth();
            pig.hurt(pig.damageSources().generic(), hit); // still within the first hit's cooldown
            helper.assertTrue(pig.getHealth() == before,
                    "a hit no bigger than the last one got through the cooldown after a bleed: took " + (before - pig.getHealth()));
            pig.discard();
            removePlayer(helper, puncher);
            helper.succeed();
        });
    }

    /** The Bleeding icon is saved with a mob but its stacks aren't: an icon with no stacks behind it goes away. */
    @GameTest(template = "empty_3x3x3", timeoutTicks = 20)
    public static void aBleedingIconWithoutStacksGoesAway(GameTestHelper helper) {
        Pig pig = helper.spawnWithNoFreeWill(EntityType.PIG, new Vec3(1.5, 0, 1.5));
        pig.addEffect(new MobEffectInstance(ModEffects.BLEEDING, 200, 1)); // as if loaded from a save
        helper.succeedWhen(() -> {
            helper.assertFalse(pig.hasEffect(ModEffects.BLEEDING), "the Bleeding icon stayed with no stacks");
            helper.assertTrue(pig.getHealth() == pig.getMaxHealth(), "an icon with no stacks hurt the pig");
            pig.discard();
        });
    }
}
