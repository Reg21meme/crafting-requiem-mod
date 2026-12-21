package com.reg21meme.jojo.gametest;

import com.reg21meme.jojo.CraftingRequiem;
import com.reg21meme.jojo.config.ModCommonConfig;
import com.reg21meme.jojo.registry.ModStands;
import com.reg21meme.jojo.stand.MovementBoosts;
import com.reg21meme.jojo.stand.StandManager;
import com.reg21meme.jojo.stand.madeinheaven.AcceleratedTime;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Made in Heaven: for now its passive, Accelerated Time. */
@GameTestHolder(CraftingRequiem.MODID)
@PrefixGameTestTemplate(false)
public class MadeInHeavenGameTest {

    @SuppressWarnings("removal") // still the way to get a mock ServerPlayer in 1.21.1
    private static ServerPlayer playerInTest(GameTestHelper helper) {
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        Vec3 pos = helper.absoluteVec(new Vec3(1.5, 1, 1.5));
        player.moveTo(pos.x, pos.y, pos.z, 0f, 0f);
        return player;
    }

    private static void removePlayer(GameTestHelper helper, ServerPlayer player) {
        helper.getLevel().getServer().getPlayerList().remove(player);
    }

    private static double speed(ServerPlayer player) {
        return player.getAttributeValue(Attributes.MOVEMENT_SPEED);
    }

    /** How high the player jumps now, in blocks. */
    private static double jump(ServerPlayer player) {
        return MovementBoosts.jumpHeight(player.getAttributeValue(Attributes.JUMP_STRENGTH),
                player.getAttributeValue(Attributes.GRAVITY));
    }

    private static boolean boosted(ServerPlayer player) {
        AttributeInstance speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
        AttributeInstance jump = player.getAttribute(Attributes.JUMP_STRENGTH);
        return speed.hasModifier(AcceleratedTime.SPEED_ID) || jump.hasModifier(AcceleratedTime.JUMP_ID);
    }

    /**
     * While Made in Heaven is out its user is madeInHeavenSpeedBonus faster and jumps madeInHeavenJumpBonus higher;
     * it goes as soon as the Stand starts going back in, when it is cleared, and when it is swapped for another Stand.
     */
    @GameTest(template = "empty_3x3x3", timeoutTicks = 60)
    public static void acceleratedTimeWhileItIsOut(GameTestHelper helper) {
        ServerPlayer player = playerInTest(helper);
        double baseSpeed = speed(player);
        double baseJump = jump(player);
        StandManager.giveStand(player, ModStands.MADE_IN_HEAVEN.get());
        helper.runAfterDelay(2, () -> {
            helper.assertFalse(boosted(player), "boosted before Made in Heaven came out");
            helper.assertTrue(StandManager.toggleSummon(player), "summon failed");
        });
        helper.runAfterDelay(4, () -> {
            double wanted = baseSpeed * (1 + ModCommonConfig.MADE_IN_HEAVEN_SPEED_BONUS.get());
            helper.assertTrue(Math.abs(speed(player) - wanted) < 1.0e-6,
                    "the speed is " + speed(player) + ", not " + wanted + " while Made in Heaven is out");
            double higher = jump(player) - baseJump;
            helper.assertTrue(Math.abs(higher - ModCommonConfig.MADE_IN_HEAVEN_JUMP_BONUS.get()) < 0.01,
                    "the jump is " + higher + " blocks higher, not " + ModCommonConfig.MADE_IN_HEAVEN_JUMP_BONUS.get());
            StandManager.toggleSummon(player); // put it away: off as soon as it starts going back in
        });
        helper.runAfterDelay(6, () -> {
            helper.assertFalse(boosted(player), "still boosted after putting Made in Heaven away");
            helper.assertTrue(Math.abs(speed(player) - baseSpeed) < 1.0e-6, "the speed did not go back: " + speed(player));
        });
        helper.runAfterDelay(20, () -> helper.assertTrue(StandManager.toggleSummon(player), "second summon failed"));
        helper.runAfterDelay(22, () -> {
            helper.assertTrue(boosted(player), "not boosted after summoning again");
            StandManager.giveStand(player, ModStands.KING_CRIMSON.get()); // swapped for a Stand without it
        });
        helper.runAfterDelay(24, () -> {
            helper.assertFalse(boosted(player), "still boosted after Made in Heaven was swapped for King Crimson");
            StandManager.giveStand(player, ModStands.MADE_IN_HEAVEN.get());
            helper.assertTrue(StandManager.toggleSummon(player), "third summon failed");
        });
        helper.runAfterDelay(26, () -> {
            helper.assertTrue(boosted(player), "not boosted after summoning a third time");
            StandManager.clearStand(player);
        });
        helper.runAfterDelay(28, () -> {
            helper.assertFalse(boosted(player), "still boosted after the Stand was cleared");
            removePlayer(helper, player);
            helper.succeed();
        });
    }
}
