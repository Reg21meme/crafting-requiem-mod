package com.reg21meme.jojo.gametest;

import com.reg21meme.jojo.CraftingRequiem;
import com.reg21meme.jojo.config.ModCommonConfig;
import com.reg21meme.jojo.entity.LiftedBlock;
import com.reg21meme.jojo.registry.ModStands;
import com.reg21meme.jojo.stand.AbilityInput;
import com.reg21meme.jojo.stand.StandAbilities;
import com.reg21meme.jojo.stand.StandManager;
import com.reg21meme.jojo.stand.wonderofu.Calamity;
import com.reg21meme.jojo.stand.wonderofu.ObjectStrike;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Wonder of U's Object Strike (Z): its damage from the block's TNT resistance (the user's equation); a block torn out,
 * floating, flung at a chasing pig (its damage, the hole, the drop); what it can't take; one beside the user with nothing
 * in reach; refused at a pig that isn't chasing; dropped unflung, and on G. Its own batch: a throw looks for chasers 24
 * blocks around.
 */
@GameTestHolder(CraftingRequiem.MODID)
@PrefixGameTestTemplate(false)
public class ObjectStrikeGameTest {
    private static final String BATCH = "object_strike";
    private static final String ROOM = "empty_9x3x12";
    /** The user's equation, in half-hearts: 2 + 0.8 x log2(4 + resistance) hearts, filling {@code share} of a block. */
    private static double expected(double resistance, double share) {
        return 4 + share * 1.6 * Math.log(4 + resistance) / Math.log(2);
    }

    /** A Wonder of U user, Stand out, at {@code pos} facing {@code yaw} (0: along +z), looking level. */
    @SuppressWarnings("removal") // still the way to get a mock ServerPlayer in 1.21.1
    private static ServerPlayer standUser(GameTestHelper helper, Vec3 pos, float yaw) {
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        Vec3 at = helper.absoluteVec(pos);
        player.moveTo(at.x, at.y, at.z, yaw, 0f);
        player.setYHeadRot(yaw);
        StandManager.giveStand(player, ModStands.WONDER_OF_U.get());
        helper.assertTrue(StandManager.toggleSummon(player), "summon failed");
        return player;
    }

    private static void lookAt(ServerPlayer player, LivingEntity target) {
        Vec3 to = target.getBoundingBox().getCenter().subtract(player.getEyePosition());
        float yaw = (float) (Mth.atan2(to.z, to.x) * Mth.RAD_TO_DEG) - 90f;
        float pitch = (float) -(Mth.atan2(to.y, Math.sqrt(to.x * to.x + to.z * to.z)) * Mth.RAD_TO_DEG);
        player.setYRot(yaw);
        player.setXRot(pitch);
        player.setYHeadRot(yaw);
    }

    private static StandAbilities.Result x(ServerPlayer player) {
        return StandAbilities.use(player, ObjectStrike.SLOT, AbilityInput.NONE);
    }

    private static boolean onCooldown(ServerPlayer player) {
        return StandManager.data(player).cooldownReadyAt(ObjectStrike.SLOT) > player.level().getGameTime();
    }

    private static void removePlayer(GameTestHelper helper, ServerPlayer player) {
        helper.getLevel().getServer().getPlayerList().remove(player);
    }

    private static void assertNear(GameTestHelper helper, double actual, double wanted, String what) {
        helper.assertTrue(Math.abs(actual - wanted) < 1.0e-3, what + " does " + actual + ", not " + wanted);
    }

    /** The damage follows the user's equation: dirt, stone, obsidian, a slab (half a block), a flower (none). */
    @GameTest(template = "empty_3x3x3")
    public static void objectStrikesDamageComesFromTheBlock(GameTestHelper helper) {
        assertNear(helper, ObjectStrike.damage(0.5, 1), expected(0.5, 1), "dirt");
        assertNear(helper, ObjectStrike.damage(6, 1), expected(6, 1), "stone");
        assertNear(helper, ObjectStrike.damage(1200, 1), expected(1200, 1), "obsidian");
        assertNear(helper, ObjectStrike.damage(6, 0.5), expected(6, 0.5), "a stone slab");
        assertNear(helper, ObjectStrike.damage(0, 0), 4, "a flower");
        assertNear(helper, ObjectStrike.damage(1200, 1) / 2, 10.187, "obsidian in hearts");
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(new BlockPos(1, 1, 1));
        assertNear(helper, ObjectStrike.share(Blocks.STONE.defaultBlockState(), level, pos), 1, "stone's share");
        assertNear(helper, ObjectStrike.share(Blocks.STONE_SLAB.defaultBlockState(), level, pos), 0.5, "a slab's share");
        assertNear(helper, ObjectStrike.share(Blocks.DANDELION.defaultBlockState(), level, pos), 0, "a flower's share");
        assertNear(helper, ObjectStrike.damage(Blocks.OBSIDIAN.defaultBlockState(), level, pos), expected(1200, 1), "an obsidian block");
        assertNear(helper, ObjectStrike.damage(Blocks.STONE.defaultBlockState(), level, pos), expected(6, 1), "a stone block");
        helper.succeed();
    }

    /** X tears out the dirt the user looks at; X again flings it at a pig chasing them: its damage, then its drop. */
    @GameTest(template = ROOM, batch = BATCH, timeoutTicks = 120)
    public static void objectStrikeTearsOutTheBlockAndFlingsItAtAChaser(GameTestHelper helper) {
        ServerPlayer player = standUser(helper, new Vec3(4.5, 0, 1.5), 0f);
        BlockPos dirt = new BlockPos(4, 1, 3); // at their eyes, two blocks ahead
        helper.setBlock(dirt, Blocks.DIRT);
        Pig pig = helper.spawnWithNoFreeWill(EntityType.PIG, new Vec3(4.5, 0, 9.5));
        pig.setTarget(player);
        float health = pig.getHealth();
        float damage = (float) expected(0.5, 1);
        helper.runAfterDelay(3, () -> {
            StandAbilities.Result torn = x(player);
            helper.assertTrue(torn == StandAbilities.Result.USED, "the tear: " + torn);
            helper.assertBlockPresent(Blocks.AIR, dirt);
            LiftedBlock block = ObjectStrike.lifted(player);
            helper.assertTrue(block != null && block.getState().is(Blocks.DIRT), "no dirt floats beside the user");
            assertNear(helper, block.getDamage(), damage, "the lifted dirt");
            helper.assertFalse(onCooldown(player), "the tear started the cooldown");
        });
        helper.runAfterDelay(12, () -> {
            LiftedBlock block = ObjectStrike.lifted(player);
            helper.assertTrue(block != null, "the dirt stopped floating");
            Vec3 spot = block.spot(player, block.tickCount);
            helper.assertTrue(block.position().distanceTo(spot) < 0.5, "the dirt isn't beside the user: "
                    + block.position() + ", not " + spot);
            helper.assertTrue(Calamity.isChasing(player, pig), "the pig after the user isn't chasing them");
            lookAt(player, pig);
            x(player);
            helper.assertTrue(ObjectStrike.lifted(player) == null, "X again didn't fling it");
            helper.assertTrue(onCooldown(player), "the throw didn't start the cooldown");
        });
        helper.runAfterDelay(45, () -> {
            assertNear(helper, health - pig.getHealth(), damage, "the dirt on the pig");
            helper.assertItemEntityPresent(Items.DIRT, new BlockPos(4, 0, 9), 3.0);
            helper.assertTrue(helper.getLevel().getEntitiesOfClass(LiftedBlock.class, new AABB(helper.absolutePos(BlockPos.ZERO))
                    .inflate(16)).isEmpty(), "the dirt didn't smash");
            removePlayer(helper, player);
            helper.succeed();
        });
    }

    /**
     * Bedrock and a chest can't be moved (no cooldown); with nothing in reach, the block standing in front of the user's
     * feet is taken; putting the Stand away drops it (and starts the cooldown), and it smashes into its drop.
     */
    @GameTest(template = ROOM, batch = BATCH, timeoutTicks = 80)
    public static void objectStrikeRefusesWhatItCantMoveAndTakesOneBeside(GameTestHelper helper) {
        ServerPlayer player = standUser(helper, new Vec3(4.5, 0, 1.5), 0f);
        BlockPos ahead = new BlockPos(4, 1, 3);
        helper.setBlock(ahead, Blocks.BEDROCK);
        helper.runAfterDelay(3, () -> {
            helper.assertTrue(x(player) == StandAbilities.Result.FAILED, "bedrock was taken");
            helper.assertBlockPresent(Blocks.BEDROCK, ahead);
            helper.setBlock(ahead, Blocks.CHEST);
            helper.assertTrue(x(player) == StandAbilities.Result.FAILED, "a chest was taken");
            helper.assertBlockPresent(Blocks.CHEST, ahead);
            helper.assertTrue(ObjectStrike.lifted(player) == null, "something was lifted");
            helper.assertFalse(onCooldown(player), "a refused tear started the cooldown");

            helper.setBlock(ahead, Blocks.AIR);
            BlockPos beside = new BlockPos(4, 0, 2); // in front of their feet
            helper.setBlock(beside, Blocks.COBBLESTONE);
            double reach = ModCommonConfig.OBJECT_STRIKE_REACH.get();
            ModCommonConfig.OBJECT_STRIKE_REACH.set(1.0); // nothing within reach of their eyes
            StandAbilities.Result torn = x(player);
            ModCommonConfig.OBJECT_STRIKE_REACH.set(reach);
            helper.assertTrue(torn == StandAbilities.Result.USED, "with nothing in reach: " + torn);
            helper.assertBlockPresent(Blocks.AIR, beside);
            LiftedBlock block = ObjectStrike.lifted(player);
            helper.assertTrue(block != null && block.getState().is(Blocks.COBBLESTONE), "the cobblestone beside them isn't lifted");
        });
        helper.runAfterDelay(8, () -> {
            helper.assertTrue(StandManager.toggleSummon(player), "putting the Stand away failed");
            helper.assertTrue(ObjectStrike.lifted(player) == null, "putting the Stand away didn't drop it");
            helper.assertTrue(onCooldown(player), "dropping it didn't start the cooldown");
        });
        helper.runAfterDelay(40, () -> {
            helper.assertItemEntityPresent(Items.COBBLESTONE, new BlockPos(5, 0, 3), 3.0);
            removePlayer(helper, player);
            helper.succeed();
        });
    }

    /** At a pig that isn't chasing the user the throw is refused (it floats on, no cooldown); left unflung it drops. */
    @GameTest(template = ROOM, batch = BATCH, timeoutTicks = 100)
    public static void objectStrikeOnlyFliesAtChasersAndDropsUnflung(GameTestHelper helper) {
        ServerPlayer player = standUser(helper, new Vec3(4.5, 0, 1.5), 0f);
        BlockPos dirt = new BlockPos(4, 1, 3);
        helper.setBlock(dirt, Blocks.DIRT);
        Pig pig = helper.spawnWithNoFreeWill(EntityType.PIG, new Vec3(4.5, 0, 9.5)); // not after the user
        float health = pig.getHealth();
        helper.runAfterDelay(3, () -> {
            int hold = ModCommonConfig.OBJECT_STRIKE_HOLD_TICKS.get();
            ModCommonConfig.OBJECT_STRIKE_HOLD_TICKS.set(20);
            StandAbilities.Result torn = x(player);
            ModCommonConfig.OBJECT_STRIKE_HOLD_TICKS.set(hold);
            helper.assertTrue(torn == StandAbilities.Result.USED, "the tear: " + torn);
        });
        helper.runAfterDelay(10, () -> {
            helper.assertFalse(Calamity.isChasing(player, pig), "the pig chases the user");
            lookAt(player, pig);
            x(player);
            helper.assertTrue(ObjectStrike.lifted(player) != null, "it was flung at a pig that isn't chasing the user");
            helper.assertFalse(onCooldown(player), "a refused throw started the cooldown");
        });
        helper.runAfterDelay(30, () -> {
            helper.assertTrue(ObjectStrike.lifted(player) == null, "it still floats after its time");
            helper.assertTrue(onCooldown(player), "dropping unflung didn't start the cooldown");
            helper.assertTrue(pig.getHealth() == health, "the pig was hurt");
        });
        helper.runAfterDelay(60, () -> {
            helper.assertItemEntityPresent(Items.DIRT, new BlockPos(5, 0, 3), 3.0);
            removePlayer(helper, player);
            helper.succeed();
        });
    }
}
