package com.reg21meme.jojo.gametest;

import com.reg21meme.jojo.CraftingRequiem;
import com.reg21meme.jojo.config.ModCommonConfig;
import com.reg21meme.jojo.registry.ModStands;
import com.reg21meme.jojo.stand.AbilityInput;
import com.reg21meme.jojo.stand.AbilityTier;
import com.reg21meme.jojo.stand.StandAbilities;
import com.reg21meme.jojo.stand.StandAbility;
import com.reg21meme.jojo.stand.StandManager;
import com.reg21meme.jojo.stand.wonderofu.BadLuck;
import com.reg21meme.jojo.stand.wonderofu.Calamity;
import com.reg21meme.jojo.stand.wonderofu.Rainfall;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Wonder of U's Rainfall (C): it rains round its user only (isRainingAt inside, not outside or under a roof, the real
 * weather untouched), a burning pig in it is put out, C again ends it with the cooldown; its user's chasers' meters fill
 * twice as fast and the one out in the open meets the raindrops, the one under a roof something else; G ends it; no rain
 * in the Nether or the End. Its own batch, each test starting its rain with a small radius: it changes what
 * {@code isRainingAt} says round its user.
 */
@GameTestHolder(CraftingRequiem.MODID)
@PrefixGameTestTemplate(false)
public class RainfallGameTest {
    private static final String BATCH = "rainfall";
    private static final String ROOM = "empty_9x3x12";
    /** The rain's radius in these tests (set for the tick it starts in). */
    private static final double RADIUS = 3.0;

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

    private static StandAbilities.Result c(ServerPlayer player) {
        return StandAbilities.use(player, Rainfall.SLOT, AbilityInput.NONE);
    }

    /** C with the rain's radius set small for the tick it starts in. */
    private static StandAbilities.Result startRain(ServerPlayer player) {
        double radius = ModCommonConfig.RAINFALL_RADIUS.get();
        ModCommonConfig.RAINFALL_RADIUS.set(RADIUS);
        try {
            return c(player);
        } finally {
            ModCommonConfig.RAINFALL_RADIUS.set(radius);
        }
    }

    private static boolean onCooldown(ServerPlayer player) {
        return StandManager.data(player).cooldownReadyAt(Rainfall.SLOT) > player.level().getGameTime();
    }

    private static void removePlayer(GameTestHelper helper, ServerPlayer player) {
        helper.getLevel().getServer().getPlayerList().remove(player);
    }

    @GameTest(template = "empty_3x3x3", batch = BATCH)
    public static void wonderOfUHasRainfall(GameTestHelper helper) {
        StandAbility ability = ModStands.WONDER_OF_U.get().ability(Rainfall.SLOT).orElse(null);
        helper.assertTrue(ability != null && ability.name().equals("rainfall"), "Wonder of U's C isn't Rainfall");
        helper.assertTrue(ability.tier() == AbilityTier.B, "Rainfall isn't tier B");
        helper.assertTrue(ability.toggle() != null && !ability.toggle().blocksOthers() && !ability.toggle().attackStopsIt()
                && ability.toggle().keyStopsIt(), "Rainfall isn't a toggle that blocks nothing and C ends");
        ServerLevel level = helper.getLevel();
        helper.assertTrue(Rainfall.canRainIn(level), "it can't rain in the overworld");
        helper.assertFalse(Rainfall.canRainIn(level.getServer().getLevel(Level.NETHER)), "it rains in the Nether");
        helper.assertFalse(Rainfall.canRainIn(level.getServer().getLevel(Level.END)), "it rains in the End");
        helper.succeed();
    }

    /** It rains in the circle only (not under a roof), the real weather doesn't change, fire goes out, C again ends it. */
    @GameTest(template = ROOM, batch = BATCH, skyAccess = true, timeoutTicks = 60)
    public static void rainfallRainsRoundItsUserOnly(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        float rain = level.getRainLevel(1f);
        float thunder = level.getThunderLevel(1f);
        level.setRainLevel(0f);
        level.setThunderLevel(0f);
        ServerPlayer player = standUser(helper, new Vec3(4.5, 0, 1.5));
        helper.setBlock(new BlockPos(5, 2, 1), Blocks.STONE); // a roof over one spot in the circle
        BlockPos open = helper.absolutePos(new BlockPos(4, 0, 2));
        BlockPos roofed = helper.absolutePos(new BlockPos(5, 0, 1));
        BlockPos far = helper.absolutePos(new BlockPos(4, 0, 9));
        helper.assertFalse(level.isRainingAt(open), "it rained before Rainfall");
        Pig inside = helper.spawnWithNoFreeWill(EntityType.PIG, new Vec3(3.5, 0, 2.5));
        Pig outside = helper.spawnWithNoFreeWill(EntityType.PIG, new Vec3(4.5, 0, 10.5));

        helper.assertTrue(startRain(player) == StandAbilities.Result.USED, "Rainfall wasn't used");
        helper.assertTrue(Rainfall.isActive(player), "Rainfall isn't on");
        helper.assertFalse(onCooldown(player), "the cooldown started as it began");
        helper.assertTrue(level.isRainingAt(open), "it doesn't rain in the open by the user");
        helper.assertFalse(level.isRainingAt(roofed), "it rains under a roof");
        helper.assertFalse(level.isRainingAt(far), "it rains outside the circle");
        helper.assertFalse(level.isRaining(), "the real weather changed");
        inside.setRemainingFireTicks(200);
        outside.setRemainingFireTicks(200);
        helper.runAfterDelay(5, () -> {
            helper.assertFalse(inside.isOnFire(), "the rain didn't put out the pig in it");
            helper.assertTrue(outside.isOnFire(), "the pig out of the rain was put out");
            helper.assertTrue(c(player) == StandAbilities.Result.STOPPED, "C again didn't end Rainfall");
            helper.assertFalse(Rainfall.isActive(player), "Rainfall is still on");
            helper.assertFalse(level.isRainingAt(open), "it still rains after Rainfall");
            helper.assertTrue(onCooldown(player), "no cooldown after Rainfall ended");
            level.setRainLevel(rain);
            level.setThunderLevel(thunder);
            removePlayer(helper, player);
            helper.succeed();
        });
    }

    /**
     * The meters fill twice as fast; the chaser out in the open meets the raindrops, the one under a roof something else.
     * G ends it, with the cooldown.
     */
    @GameTest(template = ROOM, batch = BATCH, skyAccess = true, timeoutTicks = 120)
    public static void rainfallFillsMetersFasterAndRainsDownOnChasers(GameTestHelper helper) {
        ServerPlayer player = standUser(helper, new Vec3(4.5, 0, 4.5));
        Husk open = helper.spawnWithNoFreeWill(EntityType.HUSK, new Vec3(3.5, 0, 5.5));
        Husk roofed = helper.spawnWithNoFreeWill(EntityType.HUSK, new Vec3(5.5, 0, 5.5));
        helper.setBlock(new BlockPos(5, 2, 5), Blocks.STONE); // over the second husk's head
        open.setTarget(player);
        roofed.setTarget(player);
        helper.assertTrue(startRain(player) == StandAbilities.Result.USED, "Rainfall wasn't used");
        helper.assertTrue(Rainfall.rainsOn(player, open), "the rain doesn't fall on the husk in the open");
        helper.assertFalse(Rainfall.rainsOn(player, roofed), "the rain falls on the husk under a roof");
        int near = ModCommonConfig.CALAMITY_NEAR_TICKS.get();
        double rate = ModCommonConfig.RAINFALL_METER_RATE.get();
        int half = (int) Math.round(near / rate / 2);
        helper.runAfterDelay(half, () -> {
            Calamity.Chase chase = Calamity.chase(player, open);
            helper.assertTrue(chase != null && chase.chasing, "the husk doesn't chase the user");
            helper.assertTrue(chase.meter > 0.35 && chase.meter < 0.65,
                    "half way to bad luck at " + rate + "x the meter is at " + chase.meter);
        });
        helper.runAfterDelay(2 * half + 10, () -> {
            Calamity.Chase chase = Calamity.chase(player, open);
            helper.assertTrue(chase != null && chase.last == BadLuck.RAINDROPS,
                    "the husk in the open met " + (chase == null ? null : chase.last) + ", not the raindrops");
            Calamity.Chase other = Calamity.chase(player, roofed);
            helper.assertTrue(other != null && other.last != null && other.last != BadLuck.RAINDROPS,
                    "the husk under a roof met " + (other == null ? null : other.last));
            helper.assertTrue(StandManager.toggleSummon(player), "putting the Stand away failed");
            helper.assertFalse(Rainfall.isActive(player), "G didn't end Rainfall");
            helper.assertTrue(onCooldown(player), "no cooldown after G ended Rainfall");
            removePlayer(helper, player);
            helper.succeed();
        });
    }
}
