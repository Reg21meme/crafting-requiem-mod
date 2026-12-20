package com.reg21meme.jojo.gametest;

import com.reg21meme.jojo.CraftingRequiem;
import com.reg21meme.jojo.entity.StandEntity;
import com.reg21meme.jojo.registry.ModStands;
import com.reg21meme.jojo.stand.StandManager;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Giving, summoning and putting away a Stand. */
@GameTestHolder(CraftingRequiem.MODID)
@PrefixGameTestTemplate(false)
public class StandGameTest {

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

    @GameTest(template = "empty_3x3x3", timeoutTicks = 100)
    public static void giveSummonAndPutAwayKingCrimson(GameTestHelper helper) {
        ServerPlayer player = playerInTest(helper);
        helper.assertFalse(StandManager.toggleSummon(player), "a player without a Stand could summon");

        StandManager.giveStand(player, ModStands.KING_CRIMSON.get());
        helper.assertTrue(StandManager.getStand(player).orElse(null) == ModStands.KING_CRIMSON.get(), "King Crimson was not given");

        helper.assertTrue(StandManager.toggleSummon(player), "summon failed");
        StandEntity stand = StandManager.getSummoned(player);
        helper.assertTrue(stand != null, "no Stand entity after summoning");
        helper.assertTrue(stand.getType() == ModStands.KING_CRIMSON.get().entityType(), "wrong Stand entity");

        helper.runAfterDelay(StandEntity.EMERGE_TICKS + 2, () -> {
            helper.assertTrue(stand.isAlive(), "Stand vanished while out");
            helper.assertTrue(stand.getEmergeProgress(1f) >= 1f, "Stand did not finish coming out");
            double distance = stand.position().distanceTo(player.position());
            helper.assertTrue(distance > 0.5 && distance < 1.5, "Stand is not floating behind its owner: " + distance);

            StandManager.toggleSummon(player);
            helper.assertTrue(stand.isRetracting(), "Stand did not start going back in");
            helper.runAfterDelay(StandEntity.RETRACT_TICKS + 2, () -> {
                helper.assertTrue(stand.isRemoved(), "Stand was not put away");
                helper.assertTrue(StandManager.getSummoned(player) == null, "player still has a summoned Stand");
                removePlayer(helper, player);
                helper.succeed();
            });
        });
    }

    @GameTest(template = "empty_3x3x3", timeoutTicks = 60)
    public static void standDisappearsWhenOwnerLeaves(GameTestHelper helper) {
        ServerPlayer player = playerInTest(helper);
        StandManager.giveStand(player, ModStands.KING_CRIMSON.get());
        StandManager.toggleSummon(player);
        StandEntity stand = StandManager.getSummoned(player);
        helper.assertTrue(stand != null, "no Stand entity after summoning");

        removePlayer(helper, player);
        helper.runAfterDelay(3, () -> {
            helper.assertTrue(stand.isRemoved(), "Stand stayed after its owner left");
            helper.succeed();
        });
    }

    @GameTest(template = "empty_3x3x3", timeoutTicks = 40)
    public static void clearingTheStandRemovesIt(GameTestHelper helper) {
        ServerPlayer player = playerInTest(helper);
        StandManager.giveStand(player, ModStands.KING_CRIMSON.get());
        StandManager.toggleSummon(player);
        StandEntity stand = StandManager.getSummoned(player);
        StandManager.clearStand(player);
        helper.assertTrue(stand != null && stand.isRemoved(), "clearing did not remove the summoned Stand");
        helper.assertTrue(StandManager.getStand(player).isEmpty(), "player still has a Stand");
        removePlayer(helper, player);
        helper.succeed();
    }
}
