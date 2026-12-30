package com.reg21meme.jojo.gametest;

import com.reg21meme.jojo.CraftingRequiem;
import com.reg21meme.jojo.config.ModCommonConfig;
import com.reg21meme.jojo.registry.ModStands;
import com.reg21meme.jojo.stand.AbilityInput;
import com.reg21meme.jojo.stand.AbilitySlot;
import com.reg21meme.jojo.stand.StandAbilities;
import com.reg21meme.jojo.stand.StandData;
import com.reg21meme.jojo.stand.StandManager;
import com.reg21meme.jojo.stand.kingcrimson.TimeSkip;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** King Crimson's Time Skip (X) and the ability rules it goes through (StandAbilities). */
@GameTestHolder(CraftingRequiem.MODID)
@PrefixGameTestTemplate(false)
public class TimeSkipGameTest {
    private static final float FACING_SOUTH = 0f; // +z
    private static final float FACING_EAST = -90f; // +x

    @SuppressWarnings("removal") // still the way to get a mock ServerPlayer in 1.21.1
    private static ServerPlayer kingCrimsonUser(GameTestHelper helper, Vec3 pos, float yaw) {
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        Vec3 at = helper.absoluteVec(pos);
        player.moveTo(at.x, at.y, at.z, yaw, 0f);
        StandManager.giveStand(player, ModStands.KING_CRIMSON.get());
        return player;
    }

    private static void removePlayer(GameTestHelper helper, ServerPlayer player) {
        helper.getLevel().getServer().getPlayerList().remove(player);
    }

    private static void assertDirection(GameTestHelper helper, float yaw, AbilityInput input, double x, double z, String keys) {
        Vec3 direction = TimeSkip.direction(yaw, input);
        helper.assertTrue(Math.abs(direction.x - x) < 1.0e-4 && direction.y == 0 && Math.abs(direction.z - z) < 1.0e-4,
                keys + " facing " + yaw + " goes " + direction + ", not (" + x + ", 0, " + z + ")");
    }

    /** W forward, A left, S back, D right, diagonals; no key = forward. */
    @GameTest(template = "empty_3x3x3")
    public static void directionFollowsTheMovementKeys(GameTestHelper helper) {
        double d = Math.sqrt(0.5);
        assertDirection(helper, FACING_SOUTH, AbilityInput.NONE, 0, 1, "no key");
        assertDirection(helper, FACING_SOUTH, new AbilityInput(1, 0), 0, 1, "W");
        assertDirection(helper, FACING_SOUTH, new AbilityInput(-1, 0), 0, -1, "S");
        assertDirection(helper, FACING_SOUTH, new AbilityInput(0, 1), 1, 0, "A"); // facing south, left is east
        assertDirection(helper, FACING_SOUTH, new AbilityInput(0, -1), -1, 0, "D");
        assertDirection(helper, FACING_SOUTH, new AbilityInput(1, -1), -d, d, "W+D");
        assertDirection(helper, FACING_SOUTH, new AbilityInput(-1, 1), d, -d, "S+A");
        assertDirection(helper, FACING_EAST, new AbilityInput(1, 0), 1, 0, "W");
        assertDirection(helper, FACING_EAST, new AbilityInput(0, 1), 0, -1, "A"); // facing east, left is north
        helper.succeed();
    }

    /** In the open it goes the whole distance; a one-block ledge on the way is climbed. */
    @GameTest(template = "empty_3x3x3")
    public static void pathClimbsALedge(GameTestHelper helper) {
        ServerPlayer player = kingCrimsonUser(helper, new Vec3(0.5, 1, 1.5), FACING_EAST);
        Vec3 open = TimeSkip.destination(player, TimeSkip.direction(FACING_EAST, AbilityInput.NONE), 2.0);
        helper.assertTrue(open.distanceTo(player.position().add(2, 0, 0)) < 1.0e-6, "in the open it went to " + open);

        helper.setBlock(new BlockPos(1, 1, 1), Blocks.STONE);
        Vec3 over = TimeSkip.destination(player, TimeSkip.direction(FACING_EAST, AbilityInput.NONE), 2.0);
        helper.assertTrue(over.distanceTo(player.position().add(2, 1, 0)) < 1.0e-6, "it did not climb the ledge: " + over);
        removePlayer(helper, player);
        helper.succeed();
    }

    /**
     * Through StandAbilities: needs the Stand out; stops at a two-block wall; then is on cooldown until
     * the cooldowns are reset; with no room to move nothing happens and no cooldown starts.
     */
    @GameTest(template = "empty_3x3x3")
    @SuppressWarnings("removal") // makeMockServerPlayerInLevel: still the way to get a mock ServerPlayer in 1.21.1
    public static void timeSkipStopsAtWallsAndHasACooldown(GameTestHelper helper) {
        helper.setBlock(new BlockPos(2, 1, 1), Blocks.STONE);
        helper.setBlock(new BlockPos(2, 2, 1), Blocks.STONE);
        ServerPlayer player = kingCrimsonUser(helper, new Vec3(0.5, 1, 1.5), FACING_EAST);
        Vec3 start = player.position();

        helper.assertTrue(StandAbilities.use(player, AbilitySlot.ABILITY_2, AbilityInput.NONE) == StandAbilities.Result.NOT_SUMMONED,
                "Time Skip worked without the Stand out");
        StandManager.toggleSummon(player);
        ServerPlayer noStand = helper.makeMockServerPlayerInLevel(); // King Crimson has all four slots filled
        helper.assertTrue(StandAbilities.use(noStand, AbilitySlot.ABILITY_1, AbilityInput.NONE) == StandAbilities.Result.NO_ABILITY,
                "a player without a Stand used an ability");
        removePlayer(helper, noStand);

        helper.assertTrue(StandAbilities.use(player, AbilitySlot.ABILITY_2, AbilityInput.NONE) == StandAbilities.Result.USED,
                "Time Skip was not used");
        double moved = player.getX() - start.x;
        // the wall's face is 1.5 blocks ahead; the player is 0.3 wide on each side of their centre
        helper.assertTrue(moved > 0.9 && moved <= 1.2 + 1.0e-6 && Math.abs(player.getZ() - start.z) < 1.0e-6 && player.getY() == start.y,
                "it should stop just before the wall, but moved " + player.position().subtract(start));

        helper.assertTrue(StandAbilities.use(player, AbilitySlot.ABILITY_2, AbilityInput.NONE) == StandAbilities.Result.ON_COOLDOWN,
                "Time Skip was not on cooldown");
        StandAbilities.resetCooldowns(player);
        helper.assertTrue(StandAbilities.use(player, AbilitySlot.ABILITY_2, AbilityInput.NONE) == StandAbilities.Result.FAILED,
                "Time Skip into a wall did something");
        helper.assertTrue(StandManager.data(player).cooldownReadyAt(AbilitySlot.ABILITY_2) == 0,
                "a Time Skip that went nowhere started the cooldown");
        removePlayer(helper, player);
        helper.succeed();
    }

    @GameTest(template = "empty_3x3x3")
    public static void abilityCooldownsCanBeTurnedOff(GameTestHelper helper) {
        ServerPlayer player = kingCrimsonUser(helper, new Vec3(1.5, 1, 1.5), FACING_SOUTH);
        StandManager.toggleSummon(player);
        // all in one tick and put back at once, so no other test ever sees the config off
        ModCommonConfig.ABILITY_COOLDOWNS.set(false);
        try {
            for (int use = 1; use <= 2; use++) {
                player.moveTo(helper.absoluteVec(new Vec3(1.5, 1, 1.5)));
                helper.assertTrue(StandAbilities.use(player, AbilitySlot.ABILITY_2, AbilityInput.NONE) == StandAbilities.Result.USED,
                        "with cooldowns off, Time Skip use " + use + " did not work");
            }
            helper.assertTrue(StandManager.data(player).cooldownReadyAt(AbilitySlot.ABILITY_2) == 0,
                    "with cooldowns off, a cooldown was started");
        } finally {
            ModCommonConfig.ABILITY_COOLDOWNS.set(true);
        }
        removePlayer(helper, player);
        helper.succeed();
    }

    @GameTest(template = "empty_3x3x3")
    public static void cooldownsAreSaved(GameTestHelper helper) {
        StandData data = new StandData(ModStands.KING_CRIMSON.getId());
        data.setCooldownReadyAt(AbilitySlot.ABILITY_2, 12345L);
        Tag saved = StandData.CODEC.encodeStart(NbtOps.INSTANCE, data).getOrThrow();
        StandData loaded = StandData.CODEC.parse(NbtOps.INSTANCE, saved).getOrThrow();
        helper.assertTrue(loaded.cooldownReadyAt(AbilitySlot.ABILITY_2) == 12345L, "the cooldown was not saved: " + saved);
        helper.assertTrue(loaded.cooldownReadyAt(AbilitySlot.ABILITY_1) == 0L, "an unused slot has a cooldown");
        helper.assertTrue(ModStands.KING_CRIMSON.getId().equals(loaded.standId()), "the Stand was not saved");
        helper.succeed();
    }

    /** Players saved before the slots were renamed (attack_1, attack_2, utility, s_tier) still load. */
    @GameTest(template = "empty_3x3x3")
    public static void oldSlotNamesStillLoad(GameTestHelper helper) {
        CompoundTag cooldowns = new CompoundTag();
        cooldowns.putLong("attack_1", 1L);
        cooldowns.putLong("attack_2", 2L);
        cooldowns.putLong("utility", 3L);
        cooldowns.putLong("s_tier", 4L);
        CompoundTag saved = new CompoundTag();
        saved.putString("stand", ModStands.KING_CRIMSON.getId().toString());
        saved.put("cooldowns", cooldowns);
        StandData loaded = StandData.CODEC.parse(NbtOps.INSTANCE, saved).getOrThrow();
        helper.assertTrue(loaded.cooldownReadyAt(AbilitySlot.ABILITY_1) == 1L
                && loaded.cooldownReadyAt(AbilitySlot.ABILITY_2) == 2L
                && loaded.cooldownReadyAt(AbilitySlot.ABILITY_3) == 3L
                && loaded.cooldownReadyAt(AbilitySlot.ULTIMATE) == 4L, "old slot names were not read");
        helper.assertTrue(ModStands.KING_CRIMSON.getId().equals(loaded.standId()), "the Stand was lost");
        Tag resaved = StandData.CODEC.encodeStart(NbtOps.INSTANCE, loaded).getOrThrow();
        // now saved per Stand (StandData: each Stand keeps its own cooldowns)
        helper.assertTrue(resaved instanceof CompoundTag tag
                        && tag.getCompound("stand_cooldowns").getCompound(ModStands.KING_CRIMSON.getId().toString()).contains("ultimate"),
                "not saved under the new names: " + resaved);
        helper.succeed();
    }

    /** A rider gets off first, then blinks from where they got off (a moved rider would be put straight back on). */
    @GameTest(template = "empty_3x3x3")
    public static void ridersGetOffFirst(GameTestHelper helper) {
        Boat boat = helper.spawn(EntityType.BOAT, new Vec3(0.8, 0, 1.5)); // clear of the west wall (it is 1.375 wide)
        boat.setYRot(FACING_EAST);
        ServerPlayer player = kingCrimsonUser(helper, new Vec3(0.8, 1, 1.5), FACING_EAST);
        StandManager.toggleSummon(player);
        helper.assertTrue(player.startRiding(boat, true), "the player could not get in the boat");

        helper.assertTrue(StandAbilities.use(player, AbilitySlot.ABILITY_2, AbilityInput.NONE) == StandAbilities.Result.USED,
                "Time Skip was not used from a boat");
        helper.assertFalse(player.isPassenger(), "the player is still in the boat");
        helper.assertTrue(player.getX() > boat.getX() + 1.0, "the player did not blink east, away from the boat: "
                + player.position().subtract(boat.position()));
        boat.discard();
        removePlayer(helper, player);
        helper.succeed();
    }
}
