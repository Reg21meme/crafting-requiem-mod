package com.reg21meme.jojo.gametest;

import com.reg21meme.jojo.CraftingRequiem;
import com.reg21meme.jojo.entity.TrainingDummy;
import com.reg21meme.jojo.registry.ModEntities;
import com.reg21meme.jojo.registry.ModStands;
import com.reg21meme.jojo.stand.AbilityInput;
import com.reg21meme.jojo.stand.StandAbilities;
import com.reg21meme.jojo.stand.StandCombat;
import com.reg21meme.jojo.stand.StandManager;
import com.reg21meme.jojo.stand.wonderofu.AkefuStep;
import com.reg21meme.jojo.stand.wonderofu.Calamity;
import com.reg21meme.jojo.stand.wonderofu.Disaster;
import com.reg21meme.jojo.stand.wonderofu.FlowOfCalamity;
import com.reg21meme.jojo.stand.wonderofu.ObjectStrike;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * A Training Dummy whose menu's Chase is on chases a Wonder of U user, so the whole kit works on it: Object Strike's
 * dirt hits it for dirt's damage, Akefu Step goes behind it, Flow of Calamity makes it a victim, brings it bad luck and,
 * on V again, a disaster of 5 hearts plus half its max health; it never dies, and its total counts every hit. With Chase
 * off it chases no one. Its own batch: Flow of Calamity reaches 32 blocks.
 */
@GameTestHolder(CraftingRequiem.MODID)
@PrefixGameTestTemplate(false)
public class TrainingDummyChaseGameTest {
    private static final String BATCH = "dummy_chase";
    private static final String ROOM = "empty_9x3x12";

    @SuppressWarnings("removal") // still the way to get a mock ServerPlayer in 1.21.1
    private static ServerPlayer standUser(GameTestHelper helper, Vec3 pos) {
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        Vec3 at = helper.absoluteVec(pos);
        player.moveTo(at.x, at.y, at.z, 0f, 0f); // facing +z
        player.setYHeadRot(0f);
        StandManager.giveStand(player, ModStands.WONDER_OF_U.get());
        helper.assertTrue(StandManager.toggleSummon(player), "summon failed");
        return player;
    }

    /** The player's look (and the target their client reports) on {@code dummy}'s middle. */
    private static void aimAt(ServerPlayer player, TrainingDummy dummy) {
        Vec3 to = dummy.getBoundingBox().getCenter().subtract(player.getEyePosition());
        float yaw = (float) Math.toDegrees(Math.atan2(-to.x, to.z));
        float pitch = (float) -Math.toDegrees(Math.atan2(to.y, Math.sqrt(to.x * to.x + to.z * to.z)));
        player.setYRot(yaw);
        player.setYHeadRot(yaw);
        player.setXRot(pitch);
        StandCombat.setInput(player, false, false, false, dummy.getId(), false);
    }

    private static void assertNear(GameTestHelper helper, double actual, double expected, String what) {
        helper.assertTrue(Math.abs(actual - expected) < 0.01, what + ": expected " + expected + ", got " + actual);
    }

    @GameTest(template = ROOM, batch = BATCH, skyAccess = true, timeoutTicks = 180)
    public static void aChasingDummyMeetsWonderOfUsKit(GameTestHelper helper) {
        ServerPlayer player = standUser(helper, new Vec3(4.5, 0, 1.5));
        BlockPos dirt = new BlockPos(4, 1, 3); // at the user's eyes, two blocks ahead
        helper.setBlock(dirt, Blocks.DIRT);
        TrainingDummy dummy = helper.spawn(ModEntities.TRAINING_DUMMY.get(), new Vec3(4.5, 0, 8.5));
        dummy.setYRot(180f); // facing the user
        dummy.setYHeadRot(180f);
        float[] total = new float[1];
        helper.runAfterDelay(2, () -> {
            helper.assertFalse(Calamity.isChasing(player, dummy), "the dummy chases the user with Chase off");
            dummy.setChases(true);
        });
        helper.runAfterDelay(4, () -> {
            helper.assertTrue(Calamity.isChasing(player, dummy), "the dummy doesn't chase the user with Chase on");
            helper.assertTrue(StandAbilities.use(player, ObjectStrike.SLOT, AbilityInput.NONE) == StandAbilities.Result.USED,
                    "Object Strike didn't tear out the dirt");
        });
        helper.runAfterDelay(13, () -> {
            aimAt(player, dummy);
            total[0] = dummy.getTotal();
            helper.assertTrue(StandAbilities.use(player, ObjectStrike.SLOT, AbilityInput.NONE) == StandAbilities.Result.STOPPED,
                    "the dirt wasn't flung at the dummy");
        });
        helper.runAfterDelay(46, () -> {
            assertNear(helper, dummy.getTotal() - total[0], ObjectStrike.damage(0.5, 1), "the dirt on the dummy");
            aimAt(player, dummy);
            helper.assertTrue(StandAbilities.use(player, AkefuStep.SLOT, AbilityInput.NONE) == StandAbilities.Result.USED,
                    "Akefu Step didn't step behind the dummy");
            helper.assertTrue(player.getZ() > dummy.getZ(), "the user isn't behind the dummy: " + player.position()
                    + ", the dummy at " + dummy.position());
        });
        helper.runAfterDelay(48, () -> {
            helper.assertTrue(StandAbilities.use(player, FlowOfCalamity.SLOT, AbilityInput.NONE) == StandAbilities.Result.USED,
                    "Flow of Calamity wasn't used on the dummy");
            helper.assertTrue(FlowOfCalamity.isVictim(player, dummy), "the dummy isn't a victim");
        });
        helper.runAfterDelay(48 + 35, () -> {
            helper.assertTrue(!FlowOfCalamity.strikes(player, dummy).isEmpty(), "no bad luck came to the dummy");
            total[0] = dummy.getTotal();
            helper.assertTrue(StandAbilities.use(player, FlowOfCalamity.SLOT, AbilityInput.NONE) == StandAbilities.Result.STOPPED,
                    "V again didn't end it");
            helper.assertTrue(FlowOfCalamity.lastDisaster(dummy) != null, "the dummy met no disaster");
        });
        helper.runAfterDelay(48 + 35 + 40, () -> {
            double disaster = Disaster.damage(dummy);
            assertNear(helper, disaster, 10 + 0.5 * dummy.getMaxHealth(), "a disaster on the dummy");
            helper.assertTrue(dummy.getTotal() - total[0] >= disaster - 0.01, "the disaster (" + FlowOfCalamity.lastDisaster(dummy)
                    + ") added " + (dummy.getTotal() - total[0]) + " to the dummy's total, not " + disaster);
            helper.assertTrue(dummy.isAlive() && dummy.getHealth() == dummy.getMaxHealth(), "the dummy was hurt for real");
            dummy.setChases(false);
        });
        helper.runAfterDelay(48 + 35 + 43, () -> {
            helper.assertFalse(Calamity.isChasing(player, dummy), "the dummy still chases with Chase off again");
            helper.getLevel().getServer().getPlayerList().remove(player);
            helper.succeed();
        });
    }
}
