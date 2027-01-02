package com.reg21meme.jojo.gametest;

import com.reg21meme.jojo.CraftingRequiem;
import com.reg21meme.jojo.config.ModCommonConfig;
import com.reg21meme.jojo.registry.ModStands;
import com.reg21meme.jojo.stand.AbilityInput;
import com.reg21meme.jojo.stand.AbilityTier;
import com.reg21meme.jojo.stand.StandAbilities;
import com.reg21meme.jojo.stand.StandAbility;
import com.reg21meme.jojo.stand.StandManager;
import com.reg21meme.jojo.stand.wonderofu.Calamity;
import com.reg21meme.jojo.stand.wonderofu.Disaster;
import com.reg21meme.jojo.stand.wonderofu.FlowOfCalamity;
import java.util.List;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Wonder of U's Flow of Calamity (V): refused with no one chasing; with a chaser, the mob drops its user as its target
 * and can't pick them again, a mob that tries becomes a victim, bad luck comes to them faster and faster, and at the end
 * each meets a disaster, with the cooldown; V again brings the disasters at once; G cancels it with none. Its own batch,
 * each test starting it with a small radius for the tick it starts in (the session keeps its settings).
 */
@GameTestHolder(CraftingRequiem.MODID)
@PrefixGameTestTemplate(false)
public class FlowOfCalamityGameTest {
    private static final String BATCH = "flow_of_calamity";
    private static final String ROOM = "empty_9x3x12";
    /** The settings in these tests (set for the tick it starts in). */
    private static final double RADIUS = 8.0; // inside the room (bad luck can push the golem a little)
    private static final int DURATION = 80;
    private static final int START_GAP = 20;
    private static final int END_GAP = 6;

    /** A Wonder of U user, Stand out, at {@code pos}, facing along +z. */
    @SuppressWarnings("removal") // still the way to get a mock ServerPlayer in 1.21.1
    private static ServerPlayer standUser(GameTestHelper helper, Vec3 pos) {
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        Vec3 at = helper.absoluteVec(pos);
        player.moveTo(at.x, at.y, at.z, 0f, 0f);
        player.setYHeadRot(0f);
        StandManager.giveStand(player, ModStands.WONDER_OF_U.get());
        helper.assertTrue(StandManager.toggleSummon(player), "summon failed");
        return player;
    }

    private static StandAbilities.Result v(ServerPlayer player) {
        return StandAbilities.use(player, FlowOfCalamity.SLOT, AbilityInput.NONE);
    }

    /** V with the test's settings for the tick it starts in. */
    private static StandAbilities.Result start(ServerPlayer player) {
        double radius = ModCommonConfig.FLOW_OF_CALAMITY_RADIUS.get();
        int duration = ModCommonConfig.FLOW_OF_CALAMITY_DURATION.get();
        int startGap = ModCommonConfig.FLOW_OF_CALAMITY_START_TICKS.get();
        int endGap = ModCommonConfig.FLOW_OF_CALAMITY_END_TICKS.get();
        ModCommonConfig.FLOW_OF_CALAMITY_RADIUS.set(RADIUS);
        ModCommonConfig.FLOW_OF_CALAMITY_DURATION.set(DURATION);
        ModCommonConfig.FLOW_OF_CALAMITY_START_TICKS.set(START_GAP);
        ModCommonConfig.FLOW_OF_CALAMITY_END_TICKS.set(END_GAP);
        try {
            return v(player);
        } finally {
            ModCommonConfig.FLOW_OF_CALAMITY_RADIUS.set(radius);
            ModCommonConfig.FLOW_OF_CALAMITY_DURATION.set(duration);
            ModCommonConfig.FLOW_OF_CALAMITY_START_TICKS.set(startGap);
            ModCommonConfig.FLOW_OF_CALAMITY_END_TICKS.set(endGap);
        }
    }

    /**
     * A mob that picks no target of its own: {@code spawnWithNoFreeWill} leaves its targeting goals, so a golem went
     * after the husk beside it instead of the user.
     */
    private static <T extends Mob> T still(GameTestHelper helper, EntityType<T> type, Vec3 at) {
        T mob = helper.spawnWithNoFreeWill(type, at);
        mob.targetSelector.removeAllGoals(goal -> true);
        return mob;
    }

    private static boolean onCooldown(ServerPlayer player) {
        return StandManager.data(player).cooldownReadyAt(FlowOfCalamity.SLOT) > player.level().getGameTime();
    }

    private static void removePlayer(GameTestHelper helper, ServerPlayer player) {
        helper.getLevel().getServer().getPlayerList().remove(player);
    }

    @GameTest(template = "empty_3x3x3", batch = BATCH)
    public static void wonderOfUHasFlowOfCalamity(GameTestHelper helper) {
        StandAbility ability = ModStands.WONDER_OF_U.get().ability(FlowOfCalamity.SLOT).orElse(null);
        helper.assertTrue(ability != null && ability.name().equals("flow_of_calamity"), "Wonder of U's V isn't Flow of Calamity");
        helper.assertTrue(ability.tier() == AbilityTier.S, "Flow of Calamity isn't tier S");
        helper.assertTrue(ability.toggle() != null && !ability.toggle().blocksOthers() && !ability.toggle().attackStopsIt()
                && ability.toggle().keyStopsIt(), "Flow of Calamity isn't a toggle that blocks nothing and V ends");
        helper.succeed();
    }

    /** With no one chasing, it is refused with no cooldown. */
    @GameTest(template = ROOM, batch = BATCH, skyAccess = true)
    public static void flowOfCalamityNeedsAChaser(GameTestHelper helper) {
        ServerPlayer player = standUser(helper, new Vec3(4.5, 0, 1.5));
        still(helper, EntityType.HUSK, new Vec3(4.5, 0, 4.5)); // not chasing
        helper.runAfterDelay(2, () -> {
            helper.assertTrue(start(player) == StandAbilities.Result.FAILED, "Flow of Calamity wasn't refused");
            helper.assertFalse(FlowOfCalamity.isActive(player), "Flow of Calamity is on");
            helper.assertFalse(onCooldown(player), "a cooldown after it was refused");
            removePlayer(helper, player);
            helper.succeed();
        });
    }

    /**
     * The chasing golem drops its user and can't pick them again, a husk that tries becomes a victim, bad luck comes
     * faster and faster, then each meets a disaster that hurts, with the cooldown; afterwards the golem can target them.
     */
    @GameTest(template = ROOM, batch = BATCH, skyAccess = true, timeoutTicks = 200)
    public static void flowOfCalamityQuickensThenEndsInDisaster(GameTestHelper helper) {
        ServerPlayer player = standUser(helper, new Vec3(4.5, 0, 1.5));
        IronGolem golem = still(helper, EntityType.IRON_GOLEM, new Vec3(4.5, 0, 4.5));
        Husk husk = still(helper, EntityType.HUSK, new Vec3(2.5, 0, 4.5));
        golem.setTarget(player);
        float[] before = new float[1];
        helper.runAfterDelay(2, () -> { // Calamity has counted the golem as a chaser
            helper.assertTrue(Calamity.isChasing(player, golem), "the golem doesn't chase the user");
            helper.assertFalse(Calamity.isChasing(player, husk), "the husk chases the user before it tried");
            helper.assertTrue(start(player) == StandAbilities.Result.USED, "Flow of Calamity wasn't used");
            helper.assertTrue(FlowOfCalamity.isActive(player), "Flow of Calamity isn't on");
            helper.assertFalse(onCooldown(player), "the cooldown started as it began");
            helper.assertTrue(golem.getTarget() == null, "the golem still has the user as its target");
            helper.assertTrue(FlowOfCalamity.isVictim(player, golem), "the golem isn't a victim");
            golem.setTarget(player);
            helper.assertTrue(golem.getTarget() == null, "the golem made the user its target again");
            husk.setTarget(player);
            helper.assertTrue(husk.getTarget() == null, "the husk made the user its target");
            helper.assertTrue(FlowOfCalamity.isVictim(player, husk), "the husk that tried isn't a victim");
            helper.assertTrue(Calamity.isChasing(player, husk), "the husk that tried doesn't count as chasing");
        });
        helper.runAfterDelay(2 + DURATION - 1, () -> {
            List<Long> strikes = FlowOfCalamity.strikes(player, golem);
            helper.assertTrue(strikes.size() >= 3, "the golem met bad luck " + strikes.size() + " times: " + strikes
                    + ", " + golem.distanceTo(player) + " blocks from the user");
            long first = strikes.get(1) - strikes.get(0);
            long last = strikes.get(strikes.size() - 1) - strikes.get(strikes.size() - 2);
            helper.assertTrue(last < first, "the bad luck didn't quicken: " + strikes);
            helper.assertTrue(FlowOfCalamity.lastDisaster(golem) == null, "a disaster before the end");
            before[0] = golem.getHealth();
        });
        helper.runAfterDelay(2 + DURATION + 2, () -> {
            helper.assertFalse(FlowOfCalamity.isActive(player), "Flow of Calamity is still on");
            helper.assertTrue(onCooldown(player), "no cooldown after it ended");
            helper.assertTrue(FlowOfCalamity.lastDisaster(golem) != null, "the golem met no disaster");
            helper.assertTrue(FlowOfCalamity.lastDisaster(husk) != null || !husk.isAlive(), "the husk met no disaster");
            golem.setTarget(player);
            helper.assertTrue(golem.getTarget() == player, "the golem can't target the user afterwards");
            golem.setTarget(null);
        });
        helper.runAfterDelay(2 + DURATION + 40, () -> {
            double expected = ModCommonConfig.FLOW_OF_CALAMITY_DISASTER_DAMAGE.get()
                    + ModCommonConfig.FLOW_OF_CALAMITY_DISASTER_HEALTH_SHARE.get() * golem.getMaxHealth();
            helper.assertTrue(Math.abs(Disaster.damage(golem) - expected) < 1.0e-6,
                    "a disaster deals the golem " + Disaster.damage(golem) + ", not " + expected);
            helper.assertTrue(golem.getHealth() <= before[0] - expected + 0.01, // bad luck still falling only adds to it
                    "the disaster (" + FlowOfCalamity.lastDisaster(golem) + ") took the golem from " + before[0]
                            + " to " + golem.getHealth() + ", not by " + expected);
            removePlayer(helper, player);
            helper.succeed();
        });
    }

    /** V again brings the disasters at once, with the cooldown. */
    @GameTest(template = ROOM, batch = BATCH, skyAccess = true, timeoutTicks = 60)
    public static void vAgainBringsTheDisastersAtOnce(GameTestHelper helper) {
        ServerPlayer player = standUser(helper, new Vec3(4.5, 0, 1.5));
        IronGolem golem = still(helper, EntityType.IRON_GOLEM, new Vec3(4.5, 0, 4.5));
        golem.setTarget(player);
        helper.runAfterDelay(2, () -> {
            helper.assertTrue(start(player) == StandAbilities.Result.USED, "Flow of Calamity wasn't used");
            helper.assertTrue(v(player) == StandAbilities.Result.STOPPED, "V again didn't end it");
            helper.assertFalse(FlowOfCalamity.isActive(player), "Flow of Calamity is still on");
            helper.assertTrue(FlowOfCalamity.lastDisaster(golem) != null, "V again brought no disaster");
            helper.assertTrue(onCooldown(player), "no cooldown after V again");
            removePlayer(helper, player);
            helper.succeed();
        });
    }

    /** G cancels it with no disaster, with the cooldown. */
    @GameTest(template = ROOM, batch = BATCH, skyAccess = true, timeoutTicks = 60)
    public static void gCancelsTheFlowOfCalamity(GameTestHelper helper) {
        ServerPlayer player = standUser(helper, new Vec3(4.5, 0, 1.5));
        IronGolem golem = still(helper, EntityType.IRON_GOLEM, new Vec3(4.5, 0, 4.5));
        golem.setTarget(player);
        helper.runAfterDelay(2, () -> {
            helper.assertTrue(start(player) == StandAbilities.Result.USED, "Flow of Calamity wasn't used");
            helper.assertTrue(StandManager.toggleSummon(player), "putting the Stand away failed");
            helper.assertFalse(FlowOfCalamity.isActive(player), "G didn't end it");
            helper.assertTrue(FlowOfCalamity.lastDisaster(golem) == null, "G brought a disaster");
            helper.assertTrue(onCooldown(player), "no cooldown after G");
            removePlayer(helper, player);
            helper.succeed();
        });
    }
}
