package com.reg21meme.jojo.gametest;

import com.reg21meme.jojo.CraftingRequiem;
import com.reg21meme.jojo.config.ModCommonConfig;
import com.reg21meme.jojo.registry.ModStands;
import com.reg21meme.jojo.stand.AbilityInput;
import com.reg21meme.jojo.stand.StandAbilities;
import com.reg21meme.jojo.stand.StandCombat;
import com.reg21meme.jojo.stand.StandManager;
import com.reg21meme.jojo.stand.wonderofu.AkefuStep;
import com.reg21meme.jojo.stand.wonderofu.Calamity;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Wonder of U's Akefu Step (Z): refused at anyone who isn't chasing the user, with no cooldown; a step behind a chasing
 * husk, facing its back; the chaser nearest the crosshair when none is right under it; then hidden from everyone who
 * wasn't chasing, until whoever the user hits sees them again and the time runs out. Its own batch: the step looks for
 * chasers 16 blocks around.
 */
@GameTestHolder(CraftingRequiem.MODID)
@PrefixGameTestTemplate(false)
public class AkefuStepGameTest {
    private static final String BATCH = "akefu_step";

    /** A Wonder of U user (creative, so no mob goes after them on its own), Stand out, facing {@code yaw}. */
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

    /** A survival player (they can chase; creative ones never do) at {@code pos}, looking at {@code at}'s middle. */
    @SuppressWarnings("removal")
    private static ServerPlayer survivorLookingAt(GameTestHelper helper, Vec3 pos, LivingEntity at) {
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setGameMode(GameType.SURVIVAL);
        Vec3 abs = helper.absoluteVec(pos);
        player.moveTo(abs.x, abs.y, abs.z, 0f, 0f);
        lookAt(player, at, 0f);
        return player;
    }

    /** Turns {@code player} to look at {@code target}'s middle, then {@code offYaw} degrees to the side. */
    private static void lookAt(ServerPlayer player, LivingEntity target, float offYaw) {
        Vec3 to = target.getBoundingBox().getCenter().subtract(player.getEyePosition());
        float yaw = (float) (Mth.atan2(to.z, to.x) * Mth.RAD_TO_DEG) - 90f + offYaw;
        float pitch = (float) -(Mth.atan2(to.y, Math.sqrt(to.x * to.x + to.z * to.z)) * Mth.RAD_TO_DEG);
        player.setYRot(yaw);
        player.setXRot(pitch);
        player.setYHeadRot(yaw);
    }

    private static void removePlayers(GameTestHelper helper, ServerPlayer... players) {
        for (ServerPlayer player : players) {
            helper.getLevel().getServer().getPlayerList().remove(player);
        }
    }

    private static StandAbilities.Result step(ServerPlayer player) {
        return StandAbilities.use(player, AkefuStep.SLOT, AbilityInput.NONE);
    }

    private static void assertNoCooldown(GameTestHelper helper, ServerPlayer player, String when) {
        long ready = StandManager.data(player).cooldownReadyAt(AkefuStep.SLOT);
        helper.assertTrue(ready <= player.level().getGameTime(), when + " started the cooldown");
    }

    /** Facing a husk (yaw 180, the user's way) and after them, so the spot behind it is further along +z. */
    private static Husk chasingHusk(GameTestHelper helper, Vec3 at, ServerPlayer player) {
        Husk husk = helper.spawnWithNoFreeWill(EntityType.HUSK, at); // husks don't burn
        // spawnWithNoFreeWill leaves its targeting goals: now and then it went after a villager beside it instead
        husk.targetSelector.removeAllGoals(goal -> true);
        husk.setTarget(player);
        return husk;
    }

    private static void faceTheUser(Husk husk) {
        husk.setYRot(180f);
        husk.setYHeadRot(180f);
    }

    /** Wonder of U has Akefu Step on Z, and the client reports crosshair targets as far out as it reaches. */
    @GameTest(template = "empty_3x3x3", batch = BATCH)
    public static void wonderOfUHasAkefuStep(GameTestHelper helper) {
        var ability = ModStands.WONDER_OF_U.get().ability(AkefuStep.SLOT).orElse(null);
        helper.assertTrue(ability != null && ability.name().equals("akefu_step") && !ability.isToggle(),
                "Wonder of U has no Akefu Step on Z (or it is a toggle)");
        ServerPlayer player = standUser(helper, new Vec3(1.5, 1, 0.5), 0f);
        double reach = ModCommonConfig.AKEFU_STEP_REACH.get();
        helper.assertTrue(ModStands.WONDER_OF_U.get().aimReach(player) >= reach,
                "the client only reports crosshair targets to " + ModStands.WONDER_OF_U.get().aimReach(player));
        removePlayers(helper, player);
        helper.succeed();
    }

    /** At a villager that isn't chasing the user (or at nobody), Akefu Step is refused: no step, no cooldown. */
    @GameTest(template = "empty_3x3x3", batch = BATCH)
    public static void akefuStepIsRefusedAtANonChaser(GameTestHelper helper) {
        ServerPlayer player = standUser(helper, new Vec3(1.5, 1, 0.3), 0f);
        Villager villager = helper.spawnWithNoFreeWill(EntityType.VILLAGER, new Vec3(1.5, 0, 1.5));
        helper.runAfterDelay(3, () -> {
            Vec3 from = player.position();
            StandCombat.setInput(player, false, false, false, villager.getId(), false); // under the crosshair
            StandAbilities.Result result = step(player);
            helper.assertTrue(result == StandAbilities.Result.FAILED, "at a villager that isn't chasing: " + result);
            assertNoCooldown(helper, player, "a refused step at a non-chaser");
            StandCombat.setInput(player, false, false, false, StandCombat.NO_TARGET, false); // looking over its head
            result = step(player);
            helper.assertTrue(result == StandAbilities.Result.FAILED, "at nobody: " + result);
            assertNoCooldown(helper, player, "a refused step at nobody");
            helper.assertTrue(player.position().distanceTo(from) < 1.0e-6, "a refused step moved the user");
            helper.assertFalse(AkefuStep.isHidden(player), "a refused step hid the user");
            removePlayers(helper, player);
            helper.succeed();
        });
    }

    /** At a chasing husk: the user ends up behind it, facing its back, hidden, and the cooldown starts. */
    @GameTest(template = "empty_3x3x3", batch = BATCH)
    public static void akefuStepGoesBehindAChasingHusk(GameTestHelper helper) {
        ServerPlayer player = standUser(helper, new Vec3(1.5, 1, 0.3), 0f);
        // the spot behind it (1.2 further on) must fit inside the test's barrier walls
        Husk husk = chasingHusk(helper, new Vec3(1.5, 0, 1.2), player);
        helper.runAfterDelay(3, () -> {
            helper.assertTrue(Calamity.isChasing(player, husk), "the husk after the user isn't chasing them");
            faceTheUser(husk);
            StandCombat.setInput(player, false, false, false, husk.getId(), false);
            long now = player.level().getGameTime();
            StandAbilities.Result result = step(player);
            helper.assertTrue(result == StandAbilities.Result.USED, "the step at a chasing husk: " + result);
            double gap = husk.getBbWidth() / 2 + player.getBbWidth() / 2 + ModCommonConfig.AKEFU_STEP_BEHIND_GAP.get();
            Vec3 behind = husk.position().add(0, 0, gap);
            helper.assertTrue(player.position().distanceTo(behind) < 1.0e-3,
                    "the user is at " + player.position() + ", not behind the husk at " + behind);
            helper.assertTrue(Math.abs(Mth.wrapDegrees(player.getYRot() - 180f)) < 1f,
                    "the user is not facing the husk's back: yaw " + player.getYRot());
            long ready = StandManager.data(player).cooldownReadyAt(AkefuStep.SLOT);
            int cooldown = ModCommonConfig.AKEFU_STEP_COOLDOWN.get();
            helper.assertTrue(ready == now + cooldown, "the cooldown is ready at " + ready + ", not " + (now + cooldown));
            helper.assertTrue(AkefuStep.isHidden(player), "the user isn't hidden after the step");
            helper.assertFalse(AkefuStep.isHiddenFrom(player, husk), "the user is hidden from the husk they stepped behind");
            removePlayers(helper, player);
            helper.succeed();
        });
    }

    /**
     * With no chaser right under the crosshair, the one nearest it within akefuStepAimDegrees is taken: 12 degrees off a
     * husk 8 blocks away (past its edge) steps behind it, 25 degrees off is refused.
     */
    @GameTest(template = "empty_9x3x12", batch = BATCH)
    public static void akefuStepTakesTheChaserNearTheCrosshair(GameTestHelper helper) {
        ServerPlayer player = standUser(helper, new Vec3(4.5, 1, 1.5), 0f);
        Husk husk = chasingHusk(helper, new Vec3(4.5, 0, 9.5), player);
        helper.runAfterDelay(3, () -> {
            faceTheUser(husk);
            StandCombat.setInput(player, false, false, false, StandCombat.NO_TARGET, false);
            lookAt(player, husk, 25f);
            StandAbilities.Result result = step(player);
            helper.assertTrue(result == StandAbilities.Result.FAILED, "25 degrees off the husk: " + result);
            assertNoCooldown(helper, player, "a refused step 25 degrees off");
            lookAt(player, husk, 12f);
            helper.assertTrue(StandCombat.findTarget(player, ModCommonConfig.AKEFU_STEP_REACH.get()) == null,
                    "12 degrees off, the husk is still right under the crosshair");
            result = step(player);
            helper.assertTrue(result == StandAbilities.Result.USED, "12 degrees off the husk: " + result);
            double gap = husk.getBbWidth() / 2 + player.getBbWidth() / 2 + ModCommonConfig.AKEFU_STEP_BEHIND_GAP.get();
            Vec3 behind = husk.position().add(0, 0, gap);
            helper.assertTrue(player.position().distanceTo(behind) < 1.0e-3,
                    "the user is at " + player.position() + ", not behind the husk at " + behind);
            removePlayers(helper, player);
            helper.succeed();
        });
    }

    /**
     * After the step, a villager that wasn't chasing can't make the user its target, and a survival player looking at
     * them doesn't start chasing; the villager the user hits can go after them at once; once akefuStepHiddenTicks run
     * out, the first villager can too and the player's look counts again.
     */
    @GameTest(template = "empty_3x3x3", batch = BATCH, timeoutTicks = 140)
    public static void hiddenFromWhoeverWasntChasing(GameTestHelper helper) {
        ServerPlayer player = standUser(helper, new Vec3(1.5, 1, 0.3), 0f);
        Husk husk = chasingHusk(helper, new Vec3(1.5, 0, 1.2), player);
        Villager bystander = helper.spawnWithNoFreeWill(EntityType.VILLAGER, new Vec3(0.5, 0, 0.5));
        Villager struck = helper.spawnWithNoFreeWill(EntityType.VILLAGER, new Vec3(2.5, 0, 0.5));
        int hidden = ModCommonConfig.AKEFU_STEP_HIDDEN_TICKS.get();
        helper.assertTrue(hidden >= 10 && hidden <= 100, "the test needs a hidden time of 10 to 100 ticks, not " + hidden);
        ServerPlayer[] watcher = new ServerPlayer[1];
        helper.runAfterDelay(3, () -> {
            faceTheUser(husk);
            StandCombat.setInput(player, false, false, false, husk.getId(), false);
            boolean chasing = Calamity.isChasing(player, husk);
            StandAbilities.Result result = step(player);
            helper.assertTrue(result == StandAbilities.Result.USED, "the step at the chasing husk failed: " + result
                    + ", chasing " + chasing + ", husk at " + husk.position() + " facing " + husk.getYHeadRot()
                    + ", its target " + husk.getTarget() + ", alive " + husk.isAlive() + ", calamity on " + Calamity.isOn(player)
                    + ", chase " + Calamity.chase(player, husk) + ", user at " + player.position());
            husk.discard(); // its part is done (and no bad luck comes to it meanwhile)
            helper.assertTrue(AkefuStep.isHiddenFrom(player, bystander), "the user isn't hidden from the bystander");
            bystander.setTarget(player);
            helper.assertTrue(bystander.getTarget() == null, "a villager that wasn't chasing made the hidden user its target");
            struck.setTarget(player);
            helper.assertTrue(struck.getTarget() == null, "the other villager made the hidden user its target");
            watcher[0] = survivorLookingAt(helper, new Vec3(2.5, 1, 1.5), player);
        });
        helper.runAfterDelay(6, () -> {
            helper.assertTrue(AkefuStep.isHiddenFrom(player, watcher[0]), "the user isn't hidden from the player");
            helper.assertFalse(Calamity.isChasing(player, watcher[0]), "a player looking at the hidden user chases them");
            helper.assertTrue(struck.hurt(player.damageSources().playerAttack(player), 1f), "the user's hit didn't land");
            helper.assertFalse(AkefuStep.isHiddenFrom(player, struck), "the villager the user hit still can't see them");
            struck.setTarget(player);
            helper.assertTrue(struck.getTarget() == player, "the villager the user hit can't go after them");
            struck.setTarget(null); // no chase, so no bad luck for it meanwhile
            bystander.setTarget(player);
            helper.assertTrue(bystander.getTarget() == null, "the bystander made the hidden user its target");
        });
        helper.runAfterDelay(3 + hidden + 4, () -> {
            helper.assertFalse(AkefuStep.isHidden(player), "the user is still hidden after akefuStepHiddenTicks");
            bystander.setTarget(player);
            helper.assertTrue(bystander.getTarget() == player, "the bystander can't go after the user once it's over");
            helper.assertTrue(Calamity.isChasing(player, watcher[0]), "the player's look doesn't count once it's over");
            bystander.setTarget(null);
            removePlayers(helper, player, watcher[0]);
            helper.succeed();
        });
    }
}
