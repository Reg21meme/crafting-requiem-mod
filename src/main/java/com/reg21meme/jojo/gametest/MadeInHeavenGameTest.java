package com.reg21meme.jojo.gametest;

import com.reg21meme.jojo.CraftingRequiem;
import com.reg21meme.jojo.config.ModCommonConfig;
import com.reg21meme.jojo.effect.Bleeding;
import com.reg21meme.jojo.entity.StandEntity;
import com.reg21meme.jojo.entity.ThrownKnife;
import com.reg21meme.jojo.network.RacingClockPayload;
import com.reg21meme.jojo.registry.ModDamageTypes;
import com.reg21meme.jojo.registry.ModSounds;
import com.reg21meme.jojo.registry.ModStands;
import com.reg21meme.jojo.stand.AbilityInput;
import com.reg21meme.jojo.stand.AbilitySlot;
import com.reg21meme.jojo.stand.MovementBoosts;
import com.reg21meme.jojo.stand.SoundTakes;
import com.reg21meme.jojo.stand.StandAbilities;
import com.reg21meme.jojo.stand.StandCombat;
import com.reg21meme.jojo.stand.StandManager;
import com.reg21meme.jojo.stand.StandSounds;
import com.reg21meme.jojo.stand.StandType;
import com.reg21meme.jojo.stand.Stun;
import com.reg21meme.jojo.stand.kingcrimson.Epitaph;
import com.reg21meme.jojo.stand.madeinheaven.AcceleratedRush;
import com.reg21meme.jojo.stand.madeinheaven.AcceleratedTime;
import com.reg21meme.jojo.stand.madeinheaven.AcceleratedWorld;
import com.reg21meme.jojo.stand.madeinheaven.Afterimages;
import com.reg21meme.jojo.stand.madeinheaven.KnifeThrow;
import com.reg21meme.jojo.stand.madeinheaven.RapidStrikes;
import com.reg21meme.jojo.stand.madeinheaven.UniverseReset;
import com.reg21meme.jojo.stand.madeinheaven.WaterRunning;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.FarmBlock;
import net.minecraft.world.level.block.NetherWartBlock;
import net.minecraft.world.level.block.SweetBerryBushBlock;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Made in Heaven: its passive, Accelerated Time, how it stands guard, Rapid Strikes (left click), Accelerated Rush (Z)
 * and Knife Throw (X).
 */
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
     * Sprinting with Made in Heaven out costs the hunger of ordinary running (the user's ask): 2.5x the distance for a
     * normal sprint's exhaustion; a player with no boost pays vanilla's 0.1 a block.
     */
    @GameTest(template = "empty_3x3x3", timeoutTicks = 20)
    public static void sprintingCostsNormalHunger(GameTestHelper helper) {
        ServerPlayer player = standUser(helper, new Vec3(1.5, 1, 1.5), 0f, ModStands.MADE_IN_HEAVEN.get());
        ServerPlayer plain = playerInTest(helper);
        helper.runAfterDelay(2, () -> {
            double boost = 1 + ModCommonConfig.MADE_IN_HEAVEN_SPEED_BONUS.get();
            helper.assertTrue(Math.abs(MovementBoosts.speedMultiplier(player) - boost) < 1.0e-6,
                    "the boost is " + MovementBoosts.speedMultiplier(player) + "x");
            float normal = sprintExhaustion(plain, 1.0);
            float boosted = sprintExhaustion(player, boost);
            helper.assertTrue(Math.abs(normal - 0.1f) < 1.0e-4, "a normal sprint block cost " + normal);
            helper.assertTrue(Math.abs(boosted - normal) < 1.0e-4,
                    boost + " blocks at " + boost + "x cost " + boosted + ", a normal block " + normal);
            removePlayer(helper, player);
            removePlayer(helper, plain);
            helper.succeed();
        });
    }

    /** The hunger a sprint along the ground of this many blocks costs. */
    private static float sprintExhaustion(ServerPlayer player, double blocks) {
        boolean invulnerable = player.getAbilities().invulnerable;
        player.getAbilities().invulnerable = false; // a creative player (mock players can be) gets no hunger at all
        player.setOnGround(true);
        player.setSprinting(true);
        player.getFoodData().setExhaustion(0f);
        player.checkMovementStatistics(blocks, 0, 0);
        player.setSprinting(false);
        player.getAbilities().invulnerable = invulnerable;
        return player.getFoodData().getExhaustionLevel();
    }

    /**
     * While its user has Made in Heaven, out or put away (the user's ask), they are madeInHeavenSpeedBonus faster and
     * jump madeInHeavenJumpBonus higher; it goes when the Stand is cleared or swapped for another Stand.
     */
    @GameTest(template = "empty_3x3x3", timeoutTicks = 60)
    public static void acceleratedTimeWhileTheyHaveIt(GameTestHelper helper) {
        ServerPlayer player = playerInTest(helper);
        double baseSpeed = speed(player);
        double baseJump = jump(player);
        helper.runAfterDelay(1, () -> {
            helper.assertFalse(boosted(player), "boosted with no Stand");
            StandManager.giveStand(player, ModStands.MADE_IN_HEAVEN.get());
        });
        helper.runAfterDelay(3, () -> {
            double wanted = baseSpeed * (1 + ModCommonConfig.MADE_IN_HEAVEN_SPEED_BONUS.get());
            helper.assertTrue(Math.abs(speed(player) - wanted) < 1.0e-6,
                    "the speed is " + speed(player) + ", not " + wanted + " with Made in Heaven (not summoned)");
            double higher = jump(player) - baseJump;
            helper.assertTrue(Math.abs(higher - ModCommonConfig.MADE_IN_HEAVEN_JUMP_BONUS.get()) < 0.01,
                    "the jump is " + higher + " blocks higher, not " + ModCommonConfig.MADE_IN_HEAVEN_JUMP_BONUS.get());
            helper.assertTrue(StandManager.toggleSummon(player), "summon failed");
        });
        helper.runAfterDelay(5, () -> {
            helper.assertTrue(boosted(player), "not boosted with Made in Heaven out");
            StandManager.toggleSummon(player); // put it away: it stays on
        });
        helper.runAfterDelay(7, () -> {
            helper.assertTrue(boosted(player), "the boost went with Made in Heaven put away");
            StandManager.giveStand(player, ModStands.KING_CRIMSON.get()); // swapped for a Stand without it
        });
        helper.runAfterDelay(9, () -> {
            helper.assertFalse(boosted(player), "still boosted after Made in Heaven was swapped for King Crimson");
            helper.assertTrue(Math.abs(speed(player) - baseSpeed) < 1.0e-6, "the speed did not go back: " + speed(player));
            StandManager.giveStand(player, ModStands.MADE_IN_HEAVEN.get());
        });
        helper.runAfterDelay(11, () -> {
            helper.assertTrue(boosted(player), "not boosted after Made in Heaven was given again");
            StandManager.clearStand(player);
        });
        helper.runAfterDelay(13, () -> {
            helper.assertFalse(boosted(player), "still boosted after the Stand was cleared");
            removePlayer(helper, player);
            helper.succeed();
        });
    }

    /**
     * Block works like every Stand's: it stands guard a block in front of its user (its own Guard spot, not King
     * Crimson's), turned across their front, and floats back behind them after they let go.
     */
    @GameTest(template = "empty_3x3x3", timeoutTicks = 80)
    public static void blocksInFrontWithItsBody(GameTestHelper helper) {
        ServerPlayer player = playerInTest(helper); // facing +Z: its right is -X
        StandManager.giveStand(player, ModStands.MADE_IN_HEAVEN.get());
        StandManager.toggleSummon(player);
        StandEntity stand = StandManager.getSummoned(player);
        helper.assertTrue(stand != null, "no Stand entity after summoning");
        StandType.Guard guard = stand.guardPlacement();
        helper.assertTrue(guard == ModStands.MADE_IN_HEAVEN_GUARD, "Made in Heaven does not guard its own way");
        helper.assertTrue(guard.turn() != 0f && guard.keepsLooking(), "Made in Heaven does not turn across its user");
        helper.runAfterDelay(StandEntity.EMERGE_TICKS + 2, () -> StandCombat.setInput(player, false, false, true));
        helper.runAfterDelay(StandEntity.EMERGE_TICKS + 4, () -> {
            helper.assertTrue(StandCombat.isBlocking(player), "holding right click did not block");
            helper.assertTrue(stand.isBlocking(), "Made in Heaven is not standing guard");
            // in front of where the user looks (a mock player's head isn't quite turned with its body)
            double rad = Math.toRadians(player.getYHeadRot());
            Vec3 forward = new Vec3(-Math.sin(rad), 0, Math.cos(rad));
            Vec3 right = new Vec3(-forward.z, 0, forward.x);
            Vec3 offset = stand.position().subtract(player.position());
            double ahead = offset.dot(forward);
            double aside = offset.dot(right);
            helper.assertTrue(Math.abs(ahead - guard.forward()) < 0.02 && Math.abs(aside - guard.side()) < 0.02,
                    "Made in Heaven guards " + ahead + " in front and " + aside + " right, not " + guard.forward()
                            + " and " + guard.side());
            StandCombat.setInput(player, false, false, false);
        });
        helper.runAfterDelay(StandEntity.EMERGE_TICKS + 6 + StandEntity.GUARD_LINGER_TICKS, () -> {
            helper.assertFalse(stand.isBlocking(), "still standing guard after letting go");
            helper.assertTrue(stand.position().z < player.position().z, "Made in Heaven did not go back behind its user");
            removePlayer(helper, player);
            helper.succeed();
        });
    }

    // ------------------------------------------------------------------ Rapid Strikes

    /**
     * Each of the first four strikes has its own hit sound (take N for strike N), the fifth the slam, and one that
     * misses a whoosh (King Crimson's chop has none); and Universe Reset's racing clock cracks (with its sound) exactly
     * once per stage.
     */
    @GameTest(template = "empty_3x3x3")
    public static void rapidStrikesSoundsAndClockCracks(GameTestHelper helper) {
        SoundTakes hits = ModSounds.MADE_IN_HEAVEN_STRIKE_HIT;
        helper.assertTrue(hits.size() == 4, "the strikes have " + hits.size() + " hits, not one each");
        for (int step = 0; step < 4; step++) {
            helper.assertTrue(RapidStrikes.hitSound(step) == hits.take(step), "strike " + (step + 1) + " plays the wrong hit");
        }
        helper.assertTrue(RapidStrikes.hitSound(4) == ModSounds.MADE_IN_HEAVEN_STRIKE_FINISHER.take(0),
                "the fifth strike doesn't slam");
        helper.assertTrue(ModStands.MADE_IN_HEAVEN.get().basicAttack().orElseThrow().miss() == ModSounds.MADE_IN_HEAVEN_STRIKE_MISS,
                "a strike that misses makes no whoosh");
        helper.assertTrue(ModStands.KING_CRIMSON.get().basicAttack().orElseThrow().miss() == null,
                "King Crimson's chop got a miss sound");
        int duration = 240;
        int cracks = 0;
        for (int ran = 1; ran < duration; ran++) {
            if (RacingClockPayload.crackStage((float) ran / duration) > RacingClockPayload.crackStage((float) (ran - 1) / duration)) {
                cracks++;
            }
        }
        helper.assertTrue(cracks == RacingClockPayload.CRACK_AT.length, "the clock cracked " + cracks + " times");
        helper.succeed();
    }

    /**
     * Rapid Strikes reaches as far as its user's own melee attacks (no block further, unlike other Stands), and its
     * first four strikes deal their damage even 4 ticks apart.
     */
    @GameTest(template = "empty_3x3x3", timeoutTicks = 20)
    public static void rapidStrikesReachIsTheUsersOwn(GameTestHelper helper) {
        ServerPlayer player = playerInTest(helper);
        StandManager.giveStand(player, ModStands.MADE_IN_HEAVEN.get());
        helper.runAfterDelay(2, () -> { // after a tick, so the game has applied its reach modifiers
            StandType.BasicAttack strikes = ModStands.MADE_IN_HEAVEN.get().basicAttack().orElseThrow();
            double reach = strikes.reach().applyAsDouble(player);
            double expected = player.entityInteractionRange() + ModCommonConfig.MADE_IN_HEAVEN_STRIKE_EXTRA_REACH.get();
            helper.assertTrue(reach == expected, "Made in Heaven reaches " + reach + ", its user " + expected);
            double kingCrimson = ModStands.KING_CRIMSON.get().basicAttack().orElseThrow().reach().applyAsDouble(player);
            helper.assertTrue(kingCrimson == player.entityInteractionRange() + ModCommonConfig.STAND_EXTRA_REACH.get()
                            + ModCommonConfig.KING_CRIMSON_CHOP_EXTRA_REACH.get(),
                    "King Crimson doesn't reach standExtraReach past its user: " + kingCrimson);
            helper.assertTrue(strikes.spot() == RapidStrikes.SPOT, "Made in Heaven doesn't dash to its own spot");
            removePlayer(helper, player);
            helper.succeed();
        });
    }

    /**
     * Holding left click: five strikes (steps 0..4), madeInHeavenStrikeCooldownTicks apart; the fifth (the finisher)
     * deals its own damage and knocks the target back (the first four push nothing), then the next combo starts at step
     * 0 madeInHeavenStrikeRestTicks after the finisher's hit lands.
     */
    @GameTest(template = "empty_3x3x3", timeoutTicks = 120)
    public static void rapidStrikesComboEndsInAFinisherAndARest(GameTestHelper helper) {
        ServerPlayer player = playerInTest(helper);
        Vec3 at = helper.absoluteVec(new Vec3(1.5, 1, 0.5));
        player.moveTo(at.x, at.y, at.z, 0f, 0f); // facing +z
        player.setYHeadRot(0f);
        StandManager.giveStand(player, ModStands.MADE_IN_HEAVEN.get());
        helper.assertTrue(StandManager.toggleSummon(player), "summon failed");
        // with room behind it to be knocked back into before the barrier wall
        Villager target = helper.spawnWithNoFreeWill(EntityType.VILLAGER, new Vec3(1.5, 1, 1.9));
        double startZ = target.getZ();
        int cooldown = ModCommonConfig.MADE_IN_HEAVEN_STRIKE_COOLDOWN.get();
        int rest = RapidStrikes.FINISHER_HIT_DELAY_TICKS + ModCommonConfig.MADE_IN_HEAVEN_STRIKE_REST.get();
        double strike = ModCommonConfig.MADE_IN_HEAVEN_STRIKE_DAMAGE.get();
        double finisher = ModCommonConfig.MADE_IN_HEAVEN_FINISHER_DAMAGE.get();
        List<long[]> swings = new java.util.ArrayList<>(); // {game time, combo step}
        double[] pushed = {0, 0}; // how far the target was pushed away (+z): before the finisher landed, after
        // held down, aimed at the villager (as the client reports it: the mock player floats over it once it has fallen
        // to the floor, so its line of sight would pass over its head)
        StandCombat.setInput(player, true, true, false, target.getId());
        helper.onEachTick(() -> {
            StandCombat.State state = StandCombat.state(player);
            if (state.lastAttackAt() != Long.MIN_VALUE
                    && (swings.isEmpty() || swings.get(swings.size() - 1)[0] != state.lastAttackAt())) {
                swings.add(new long[] {state.lastAttackAt(), state.comboStep()});
            }
            boolean finisherLanded = target.getHealth() <= target.getMaxHealth() - 4 * strike - finisher + 1.0e-3;
            int slot = finisherLanded ? 1 : 0;
            pushed[slot] = Math.max(pushed[slot], target.getZ() - startZ);
            if (swings.size() == 6) {
                List<Long> steps = swings.stream().map(s -> s[1]).toList();
                helper.assertTrue(steps.equals(List.of(0L, 1L, 2L, 3L, 4L, 0L)), "wrong combo steps " + steps);
                for (int i = 1; i < 5; i++) {
                    long gap = swings.get(i)[0] - swings.get(i - 1)[0];
                    helper.assertTrue(gap == cooldown, "strikes " + gap + " ticks apart, not every " + cooldown);
                }
                long gap = swings.get(5)[0] - swings.get(4)[0];
                helper.assertTrue(gap == rest, "the next combo came " + gap + " ticks after the finisher, not " + rest);
                float expected = (float) (target.getMaxHealth() - 4 * strike - finisher);
                helper.assertTrue(Math.abs(target.getHealth() - expected) < 1.0e-3,
                        "the combo left " + target.getHealth() + " health, not " + expected);
                helper.assertTrue(pushed[0] < 0.05, "a strike before the finisher pushed the target: " + pushed[0]);
                helper.assertTrue(pushed[1] > 0.3, "the finisher didn't knock the target back: " + pushed[1]);
                removePlayer(helper, player);
                helper.succeed();
            }
        });
    }

    /**
     * Rapid Strikes on a player blocking in front: Block stops the first four strikes (Stand attacks) completely; the
     * fifth, the finisher, is a block breaker: it goes through at full damage, drops the guard, keeps the player from
     * blocking for a while and slows them.
     */
    @GameTest(template = "empty_3x3x3", timeoutTicks = 140)
    public static void rapidStrikesFinisherBreaksTheGuard(GameTestHelper helper) {
        ServerPlayer user = standUser(helper, new Vec3(1.5, 1, 0.3), 0f, ModStands.MADE_IN_HEAVEN.get());
        ServerPlayer victim = standUser(helper, new Vec3(1.5, 1, 2.2), 180f, ModStands.KING_CRIMSON.get()); // facing the user
        StandCombat.setInput(victim, false, false, true);
        double finisher = ModCommonConfig.MADE_IN_HEAVEN_FINISHER_DAMAGE.get();
        long start = helper.getLevel().getGameTime();
        long[] blockedStrikes = {0};
        boolean[] attacking = {false};
        // one onEachTick from the start: scheduling it from inside runAfterDelay changes the test's task map while the
        // test runner walks it, which crashes the test server
        helper.onEachTick(() -> {
            if (helper.getLevel().getGameTime() - start < SPAWN_INVULNERABLE_TICKS + 2) {
                return; // the victim ignores damage until then
            }
            if (!attacking[0]) {
                helper.assertTrue(StandCombat.isBlocking(victim), "the victim is not blocking");
                StandCombat.setInput(user, true, true, false, victim.getId());
                attacking[0] = true;
                return;
            }
            StandCombat.State state = StandCombat.state(user);
            float lost = victim.getMaxHealth() - victim.getHealth();
            if (state.lastAttackAt() == Long.MIN_VALUE) {
                return;
            }
            if (state.comboStep() < RapidStrikes.ANIMATIONS.size() - 1) {
                helper.assertTrue(lost == 0f, "Block let " + lost + " of strike " + (state.comboStep() + 1) + " through");
                helper.assertTrue(StandCombat.isBlocking(victim), "strike " + (state.comboStep() + 1) + " broke the guard");
                blockedStrikes[0] = state.comboStep() + 1;
            } else if (lost > 0f) {
                helper.assertTrue(blockedStrikes[0] == RapidStrikes.ANIMATIONS.size() - 1,
                        "only " + blockedStrikes[0] + " strikes came before the finisher");
                helper.assertTrue(Math.abs(lost - finisher) < 1.0e-3,
                        "a blocking victim took " + lost + " from the finisher, not the full " + finisher);
                helper.assertFalse(StandCombat.isBlocking(victim), "the guard did not drop");
                helper.assertTrue(StandCombat.blockReadyAt(victim) > helper.getLevel().getGameTime(),
                        "the victim can block again at once");
                helper.assertTrue(victim.hasEffect(MobEffects.MOVEMENT_SLOWDOWN), "the guard break did not slow the victim");
                removePlayer(helper, user);
                removePlayer(helper, victim);
                helper.succeed();
            }
        });
    }

    /**
     * Knife Throw right after a strike (the user's ask): Made in Heaven, out in front for its strikes, goes straight back
     * behind its user as X is pressed and stays there until the knives leave, though the attack button is still held;
     * then the held button sends it out again.
     */
    @GameTest(template = "empty_3x3x3", timeoutTicks = 100)
    public static void knifeThrowSendsTheStandBack(GameTestHelper helper) {
        ServerPlayer user = standUser(helper, new Vec3(1.5, 1, 0.5), 0f, ModStands.MADE_IN_HEAVEN.get()); // facing +z
        Villager target = helper.spawnWithNoFreeWill(EntityType.VILLAGER, new Vec3(1.5, 1, 1.9));
        StandEntity stand = StandManager.getSummoned(user);
        helper.assertTrue(stand != null, "no Stand");
        StandCombat.setInput(user, true, true, false, target.getId());
        long[] thrownAt = {-1};
        helper.onEachTick(() -> {
            long now = helper.getLevel().getGameTime();
            double ahead = stand.getZ() - user.getZ(); // the user faces +z
            if (thrownAt[0] < 0) {
                if (stand.isAttacking() && ahead > 1.0) { // out in front for its strikes
                    helper.assertTrue(StandAbilities.use(user, KnifeThrow.SLOT, AbilityInput.NONE) == StandAbilities.Result.USED,
                            "Knife Throw was not used");
                    helper.assertTrue(stand.isHeldBack() && !stand.isAttacking(), "the Stand was not called back at once");
                    thrownAt[0] = now;
                }
            } else if (now < thrownAt[0] + KnifeThrow.RELEASE_TICKS) {
                if (now > thrownAt[0]) {
                    helper.assertTrue(ahead < 0, "the Stand is " + ahead + " ahead of its user during the throw, not behind");
                    helper.assertTrue(stand.isHeldBack() && !stand.isAttacking(), "the Stand came out during the throw");
                }
            } else if (now > thrownAt[0] + KnifeThrow.RELEASE_TICKS) {
                helper.assertFalse(stand.isHeldBack(), "the Stand is still held back after the knives left");
                if (stand.isAttacking() && ahead > 1.0) { // the held button: striking again
                    removePlayer(helper, user);
                    helper.succeed();
                }
            }
        });
    }

    // ------------------------------------------------------------------ Accelerated Rush

    /** The rush's arena: 9 wide, 12 long, so the area (9 ahead, 3.5 to each side) fits inside the barrier walls. */
    private static final String RUSH_ARENA = "empty_9x3x12";
    /** Where the user stands, facing +Z (down the arena's length), and the middle of their rush's area. */
    private static final Vec3 RUSH_START = new Vec3(4.5, 0, 1.5);
    /** A newly joined player ignores damage for this many ticks (vanilla's ServerPlayer.spawnInvulnerableTime). */
    private static final int SPAWN_INVULNERABLE_TICKS = 60;

    private static Vec3 rushMiddle() {
        return RUSH_START.add(0, 0, ModCommonConfig.ACCELERATED_RUSH_LENGTH.get() / 2);
    }

    private static int rushTicks() {
        return AcceleratedRush.dashes() * ModCommonConfig.ACCELERATED_RUSH_DASH_TICKS.get();
    }

    /** A mock survival player at {@code pos} in the test, facing {@code yaw}, with {@code stand} out. */
    @SuppressWarnings("removal") // still the way to get a mock ServerPlayer in 1.21.1
    private static ServerPlayer standUser(GameTestHelper helper, Vec3 pos, float yaw, StandType stand) {
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        Vec3 at = helper.absoluteVec(pos);
        player.moveTo(at.x, at.y, at.z, yaw, 0f);
        player.setYHeadRot(yaw);
        player.setGameMode(GameType.SURVIVAL); // mock players start in creative, which takes no damage
        StandManager.giveStand(player, stand);
        helper.assertTrue(StandManager.toggleSummon(player), "summon failed");
        return player;
    }

    private static void rush(GameTestHelper helper, ServerPlayer player) {
        helper.assertTrue(StandAbilities.use(player, AcceleratedRush.SLOT, AbilityInput.NONE) == StandAbilities.Result.USED,
                "Accelerated Rush was not used");
        helper.assertTrue(AcceleratedRush.isRushing(player), "the user is not rushing after Z");
    }

    /** The user is back: visible, free to move, and the cooldown runs from now. */
    private static void assertBack(GameTestHelper helper, ServerPlayer player, double speed) {
        helper.assertFalse(AcceleratedRush.isRushing(player), "the user is still rushing");
        helper.assertFalse(player.isInvisible(), "the user is still invisible after the rush");
        helper.assertTrue(Math.abs(speed(player) - speed) < 1.0e-6, "the user's speed is " + speed(player) + ", not " + speed);
        long left = StandManager.data(player).cooldownReadyAt(AcceleratedRush.SLOT) - helper.getLevel().getGameTime();
        int cooldown = ModCommonConfig.ACCELERATED_RUSH_COOLDOWN.get();
        helper.assertTrue(left > cooldown - 4 && left <= cooldown, "the cooldown has " + left + " ticks left, not " + cooldown);
    }

    /**
     * Every dash of the star goes close past the middle of the area, wherever its points land, and the star ends
     * where it began (the user's spot), so a target in the middle takes every dash.
     */
    @GameTest(template = "empty_3x3x3")
    public static void everyDashPassesTheMiddle(GameTestHelper helper) {
        RandomSource random = RandomSource.create(42);
        double halfLength = ModCommonConfig.ACCELERATED_RUSH_LENGTH.get() / 2;
        double halfWidth = ModCommonConfig.ACCELERATED_RUSH_HALF_WIDTH.get();
        int dashes = AcceleratedRush.dashes();
        for (int i = 0; i < 500; i++) {
            List<Vec3> corners = AcceleratedRush.star(random, dashes, halfLength, halfWidth);
            helper.assertTrue(corners.size() == dashes + 1, "the star has " + corners.size() + " points");
            helper.assertTrue(corners.getFirst().equals(corners.getLast()), "the star does not end where it began");
            double pass = AcceleratedRush.furthestPass(corners);
            helper.assertTrue(pass <= AcceleratedRush.PASS + 1.0e-9, "a dash passes " + pass + " from the middle");
            for (Vec3 corner : corners) {
                helper.assertTrue(Math.abs(corner.x) <= halfLength + 1.0e-9 && Math.abs(corner.z) <= halfWidth + 1.0e-9,
                        "a point of the star is outside the area: " + corner);
            }
        }
        helper.succeed();
    }

    /**
     * Something standing in the middle of the area takes every dash (acceleratedRushDamage each, one after the
     * other: no hurt cooldown in the way) and is stunned; something beside the user, outside the area, takes nothing.
     * Meanwhile the user is invisible and held where they stood; afterwards they are back, and the cooldown runs.
     */
    @GameTest(template = RUSH_ARENA, timeoutTicks = 80)
    public static void acceleratedRushHitsTheMiddleEveryDash(GameTestHelper helper) {
        ServerPlayer player = standUser(helper, RUSH_START, 0f, ModStands.MADE_IN_HEAVEN.get());
        Villager middle = helper.spawnWithNoFreeWill(EntityType.VILLAGER, rushMiddle());
        Villager aside = helper.spawnWithNoFreeWill(EntityType.VILLAGER, new Vec3(0.5, 0, 0.5));
        Vec3 start = helper.absoluteVec(RUSH_START);
        double[] speed = new double[1];
        float damage = ModCommonConfig.ACCELERATED_RUSH_DAMAGE.get().floatValue();
        // The rush ticks after the test's callbacks: from Z, the first dash is across this many ticks later, the next not yet.
        int crossed = ModCommonConfig.ACCELERATED_RUSH_TRAVEL_TICKS.get();
        helper.runAfterDelay(4, () -> {
            speed[0] = speed(player);
            rush(helper, player);
            helper.assertTrue(player.isInvisible(), "the user is not invisible while rushing");
            helper.assertTrue(speed(player) == 0, "the user is not held in place: speed " + speed(player));
        });
        helper.runAfterDelay(4 + crossed, () -> {
            helper.assertTrue(middle.getMaxHealth() - middle.getHealth() == damage,
                    "the first dash took " + (middle.getMaxHealth() - middle.getHealth()) + ", not " + damage);
            helper.assertTrue(Stun.isStunned(middle), "the first dash did not stun");
            helper.assertTrue(middle.getAttributeValue(Attributes.MOVEMENT_SPEED) == 0, "the stunned villager can still walk");
        });
        helper.runAfterDelay(4 + rushTicks() + 1, () -> {
            float lost = middle.getMaxHealth() - middle.getHealth();
            helper.assertTrue(Math.abs(lost - AcceleratedRush.dashes() * damage) < 1.0e-4,
                    "the villager in the middle lost " + lost + ", not " + AcceleratedRush.dashes() * damage);
            helper.assertTrue(aside.getHealth() == aside.getMaxHealth(), "the villager outside the area was hit");
            assertBack(helper, player, speed[0]);
            helper.assertTrue(player.position().distanceTo(start) < 1.0e-6, "the user is not back where they set off");
        });
        helper.runAfterDelay(4 + rushTicks() + 2 + ModCommonConfig.ACCELERATED_RUSH_STUN_TICKS.get(), () -> {
            helper.assertFalse(Stun.isStunned(middle), "the villager is still stunned");
            helper.assertTrue(middle.getAttributeValue(Attributes.MOVEMENT_SPEED) > 0, "the villager still can't walk");
            removePlayer(helper, player);
            helper.succeed();
        });
    }

    /**
     * Block does nothing against it: a blocking King Crimson user in the middle, facing the rush, takes every dash
     * and keeps their guard up (no guard break). A stunned player can't use their Stand's abilities.
     */
    @GameTest(template = RUSH_ARENA, timeoutTicks = SPAWN_INVULNERABLE_TICKS + 60)
    public static void acceleratedRushGoesThroughBlock(GameTestHelper helper) {
        ServerPlayer player = standUser(helper, RUSH_START, 0f, ModStands.MADE_IN_HEAVEN.get());
        ServerPlayer blocker = standUser(helper, rushMiddle(), 180f, ModStands.KING_CRIMSON.get());
        float damage = ModCommonConfig.ACCELERATED_RUSH_DAMAGE.get().floatValue();
        int crossed = ModCommonConfig.ACCELERATED_RUSH_TRAVEL_TICKS.get();
        int at = SPAWN_INVULNERABLE_TICKS + 2;
        helper.runAfterDelay(at - 4, () -> StandCombat.setInput(blocker, false, false, true));
        helper.runAfterDelay(at, () -> {
            helper.assertTrue(StandCombat.isBlocking(blocker), "the King Crimson user is not blocking");
            rush(helper, player);
        });
        helper.runAfterDelay(at + crossed, () -> {
            helper.assertTrue(Stun.isStunned(blocker), "the first dash did not stun the blocker");
            helper.assertTrue(StandAbilities.use(blocker, AbilitySlot.ABILITY_2, AbilityInput.NONE) == StandAbilities.Result.BLOCKED,
                    "a stunned player could use Time Skip");
        });
        helper.runAfterDelay(at + rushTicks() + 1, () -> {
            float lost = blocker.getMaxHealth() - blocker.getHealth();
            helper.assertTrue(Math.abs(lost - AcceleratedRush.dashes() * damage) < 1.0e-4,
                    "the blocker lost " + lost + ", not " + AcceleratedRush.dashes() * damage);
            helper.assertTrue(StandCombat.isBlocking(blocker), "the rush broke the guard");
            helper.assertTrue(blocker.getEffect(MobEffects.MOVEMENT_SLOWDOWN) == null, "the blocker got a guard break's slow");
            removePlayer(helper, player);
            removePlayer(helper, blocker);
            helper.succeed();
        });
    }

    /**
     * Mid-rush the user can't be hurt, Z again and the other moves are refused, and G ends it early: they are back
     * at once, and the cooldown starts then.
     */
    @GameTest(template = RUSH_ARENA, timeoutTicks = SPAWN_INVULNERABLE_TICKS + 40)
    public static void theRushingUserIsUntouchableAndGEndsIt(GameTestHelper helper) {
        ServerPlayer player = standUser(helper, RUSH_START, 0f, ModStands.MADE_IN_HEAVEN.get());
        Zombie zombie = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, new Vec3(0.5, 0, 0.5));
        double[] speed = new double[1];
        int at = SPAWN_INVULNERABLE_TICKS + 2;
        helper.runAfterDelay(at, () -> {
            speed[0] = speed(player);
            rush(helper, player);
        });
        helper.runAfterDelay(at + 2, () -> {
            player.invulnerableTime = 0;
            float health = player.getHealth();
            player.hurt(player.damageSources().mobAttack(zombie), 4f);
            helper.assertTrue(player.getHealth() == health, "the rushing user was hurt");
            helper.assertTrue(StandAbilities.use(player, AcceleratedRush.SLOT, AbilityInput.NONE) == StandAbilities.Result.BLOCKED,
                    "Z again was not refused mid-rush");
            helper.assertTrue(AcceleratedRush.isRushing(player), "Z again ended the rush");
            StandManager.toggleSummon(player); // G: put Made in Heaven away
            assertBack(helper, player, speed[0]);
        });
        helper.runAfterDelay(at + 4, () -> {
            player.invulnerableTime = 0;
            float health = player.getHealth();
            player.hurt(player.damageSources().mobAttack(zombie), 4f);
            helper.assertTrue(player.getHealth() == health - 4f, "after the rush the user took " + (health - player.getHealth()));
            removePlayer(helper, player);
            helper.succeed();
        });
    }

    /**
     * An Epitaph user dodges the rush like any hit: the first dash that reaches them is cancelled and puts them behind
     * the Made in Heaven user (where they set off from), and the rest can't hurt them (whoever got dodged is dazed).
     * In Epitaph's batch, since the dodge moves a player.
     */
    @GameTest(template = RUSH_ARENA, batch = "epitaph", timeoutTicks = SPAWN_INVULNERABLE_TICKS + 60)
    public static void epitaphDodgesTheRush(GameTestHelper helper) {
        ServerPlayer player = standUser(helper, RUSH_START, 0f, ModStands.MADE_IN_HEAVEN.get());
        ServerPlayer seer = standUser(helper, rushMiddle(), 180f, ModStands.KING_CRIMSON.get());
        int at = SPAWN_INVULNERABLE_TICKS + 2;
        helper.runAfterDelay(at, () -> {
            helper.assertTrue(StandAbilities.use(seer, Epitaph.SLOT, AbilityInput.NONE) == StandAbilities.Result.USED,
                    "Epitaph was not used");
            rush(helper, player);
        });
        helper.runAfterDelay(at + rushTicks() + 1, () -> {
            helper.assertTrue(seer.getHealth() == seer.getMaxHealth(), "the Epitaph user lost " + (seer.getMaxHealth() - seer.getHealth()));
            helper.assertFalse(Epitaph.isOpen(seer), "Epitaph did not dodge");
            helper.assertFalse(Stun.isStunned(seer), "the Epitaph user was stunned");
            helper.assertTrue(seer.position().z < player.position().z, "the Epitaph user is not behind the Made in Heaven user");
            helper.assertTrue(player.getEffect(MobEffects.MOVEMENT_SLOWDOWN) != null, "the Made in Heaven user was not slowed");
            removePlayer(helper, player);
            removePlayer(helper, seer);
            helper.succeed();
        });
    }

    // ------------------------------------------------------------------ Knife Throw

    /** The tick (from the start of a test) the knives leave the hand when X is pressed at {@code pressed}: its Post. */
    private static int released(int pressed) {
        return pressed + KnifeThrow.RELEASE_TICKS;
    }

    private static List<ThrownKnife> knives(GameTestHelper helper) {
        return helper.getLevel().getEntitiesOfClass(ThrownKnife.class, helper.getBounds().inflate(3));
    }

    /**
     * The knives fan out round the look, the spread apart, along the swipe: the high end toward the throwing arm's
     * side (a right-handed thrower's right), the low end the other way.
     */
    @GameTest(template = "empty_3x3x3")
    public static void knivesFanAlongTheSwipe(GameTestHelper helper) {
        Vec3 south = new Vec3(0, 0, 1); // facing yaw 0: the right hand is toward -x
        List<Vec3> right = KnifeThrow.directions(south, 0f, true, 3, 5.0);
        helper.assertTrue(right.size() == 3, "not three knives");
        helper.assertTrue(right.get(1).distanceTo(south) < 1.0e-9, "the middle knife doesn't fly where the user looks");
        for (int i = 0; i + 1 < right.size(); i++) {
            double degrees = Math.toDegrees(Math.acos(Math.min(1, right.get(i).dot(right.get(i + 1)))));
            helper.assertTrue(Math.abs(degrees - 5.0) < 1.0e-6, "neighbouring knives are " + degrees + " degrees apart");
        }
        helper.assertTrue(right.get(2).x < 0 && right.get(2).y > right.get(0).y, "the fan doesn't rise to the right: " + right);
        List<Vec3> left = KnifeThrow.directions(south, 0f, false, 3, 5.0);
        helper.assertTrue(left.get(2).x > 0 && left.get(2).y > left.get(0).y, "a left-handed fan doesn't rise to the left: " + left);
        List<Vec3> up = KnifeThrow.directions(new Vec3(0, 1, 0), 0f, true, 3, 5.0); // straight up: no NaN
        helper.assertTrue(up.stream().allMatch(d -> Math.abs(d.length() - 1) < 1.0e-9), "looking straight up breaks the fan");
        helper.succeed();
    }

    /**
     * X: nothing until the hand comes round (X again is refused meanwhile), then every knife hits a mob in front, for
     * its damage each (no hurt cooldown between them), each adding a short stack of Bleeding; the knives are gone.
     * Then the stacks bleed out: two bleeds each.
     */
    @GameTest(template = "empty_3x3x3", timeoutTicks = 120)
    public static void knifeThrowHitsAndBleeds(GameTestHelper helper) {
        ServerPlayer player = standUser(helper, new Vec3(1.5, 0, 0.5), 0f, ModStands.MADE_IN_HEAVEN.get());
        Villager target = helper.spawnWithNoFreeWill(EntityType.VILLAGER, new Vec3(1.5, 0, 2.5));
        float damage = ModCommonConfig.KNIFE_THROW_DAMAGE.get().floatValue();
        int count = ModCommonConfig.KNIFE_THROW_KNIVES.get();
        int bleedTicks = ModCommonConfig.KNIFE_BLEED_DURATION.get();
        double bleeds = count * (bleedTicks / Bleeding.INTERVAL) * ModCommonConfig.BLEED_DAMAGE.get();
        helper.runAfterDelay(4, () -> {
            helper.assertTrue(StandAbilities.use(player, KnifeThrow.SLOT, AbilityInput.NONE) == StandAbilities.Result.USED,
                    "Knife Throw was not used");
            helper.assertTrue(StandAbilities.use(player, KnifeThrow.SLOT, AbilityInput.NONE) == StandAbilities.Result.BLOCKED,
                    "X again was not refused mid-throw");
        });
        helper.runAfterDelay(released(4), () -> {
            helper.assertTrue(target.getHealth() == target.getMaxHealth(), "the knives hit before they left the hand");
            helper.assertTrue(knives(helper).isEmpty(), "knives were out before the hand came round");
        });
        helper.runAfterDelay(released(4) + 2, () -> {
            float lost = target.getMaxHealth() - target.getHealth();
            helper.assertTrue(Math.abs(lost - count * damage) < 1.0e-4, "the villager lost " + lost + ", not " + count * damage);
            helper.assertTrue(Bleeding.stacks(target) == count, "the villager has " + Bleeding.stacks(target) + " stacks of Bleeding");
            helper.assertTrue(knives(helper).isEmpty(), "knives that hit are still there");
        });
        helper.runAfterDelay(released(4) + 2 + bleedTicks + 5, () -> {
            float lost = target.getMaxHealth() - target.getHealth();
            helper.assertTrue(Math.abs(lost - (count * damage + bleeds)) < 1.0e-4,
                    "the villager lost " + lost + " in all, not " + (count * damage + bleeds));
            helper.assertTrue(Bleeding.stacks(target) == 0, "the knives' Bleeding didn't run out");
            removePlayer(helper, player);
            helper.succeed();
        });
    }

    /** Knives that hit nothing stick in the wall they reach, and walking into them doesn't pick them up. */
    @GameTest(template = "empty_3x3x3", timeoutTicks = 60)
    public static void knivesStickAndCantBePickedUp(GameTestHelper helper) {
        ServerPlayer player = standUser(helper, new Vec3(1.5, 0, 0.5), 0f, ModStands.MADE_IN_HEAVEN.get());
        int count = ModCommonConfig.KNIFE_THROW_KNIVES.get();
        helper.runAfterDelay(4, () -> StandAbilities.use(player, KnifeThrow.SLOT, AbilityInput.NONE));
        helper.runAfterDelay(released(4) + 12, () -> { // past the quiver of sticking, when an arrow could be picked up
            List<ThrownKnife> stuck = knives(helper);
            helper.assertTrue(stuck.size() == count, stuck.size() + " knives, not " + count);
            helper.assertTrue(stuck.stream().allMatch(ThrownKnife::isStuck), "a knife isn't stuck in the wall");
            for (ThrownKnife knife : stuck) {
                knife.playerTouch(player);
                helper.assertFalse(knife.isRemoved(), "a stuck knife was picked up");
            }
            removePlayer(helper, player);
            helper.succeed();
        });
    }

    /** Block halves the knives, like arrows (they're real knives, not a Stand's blow). */
    @GameTest(template = "empty_3x3x3", timeoutTicks = SPAWN_INVULNERABLE_TICKS + 40)
    public static void blockHalvesTheKnives(GameTestHelper helper) {
        ServerPlayer player = standUser(helper, new Vec3(1.5, 0, 0.5), 0f, ModStands.MADE_IN_HEAVEN.get());
        ServerPlayer blocker = standUser(helper, new Vec3(1.5, 0, 2.5), 180f, ModStands.KING_CRIMSON.get());
        float expected = (float) (ModCommonConfig.KNIFE_THROW_KNIVES.get() * ModCommonConfig.KNIFE_THROW_DAMAGE.get()
                * ModCommonConfig.BLOCK_DAMAGE_MULTIPLIER.get());
        int at = SPAWN_INVULNERABLE_TICKS + 2;
        helper.runAfterDelay(at - 4, () -> StandCombat.setInput(blocker, false, false, true));
        helper.runAfterDelay(at, () -> {
            helper.assertTrue(StandCombat.isBlocking(blocker), "the King Crimson user is not blocking");
            StandAbilities.use(player, KnifeThrow.SLOT, AbilityInput.NONE);
        });
        helper.runAfterDelay(released(at) + 2, () -> {
            float lost = blocker.getMaxHealth() - blocker.getHealth();
            helper.assertTrue(Math.abs(lost - expected) < 1.0e-4, "the blocker lost " + lost + ", not " + expected);
            removePlayer(helper, player);
            removePlayer(helper, blocker);
            helper.succeed();
        });
    }

    /** Putting the Stand away before the knives leave cancels the throw: no knives, and the cooldown still runs. */
    @GameTest(template = "empty_3x3x3", timeoutTicks = 40)
    public static void gCancelsTheKnifeThrow(GameTestHelper helper) {
        ServerPlayer player = standUser(helper, new Vec3(1.5, 0, 0.5), 0f, ModStands.MADE_IN_HEAVEN.get());
        helper.runAfterDelay(4, () -> StandAbilities.use(player, KnifeThrow.SLOT, AbilityInput.NONE));
        helper.runAfterDelay(6, () -> StandManager.toggleSummon(player)); // G
        helper.runAfterDelay(released(4) + 4, () -> {
            helper.assertTrue(knives(helper).isEmpty(), "knives were thrown after the Stand was put away");
            long left = StandManager.data(player).cooldownReadyAt(KnifeThrow.SLOT) - helper.getLevel().getGameTime();
            helper.assertTrue(left > 0, "Knife Throw has no cooldown after a cancelled throw");
            removePlayer(helper, player);
            helper.succeed();
        });
    }

    // ------------------------------------------------------------------ Accelerated World (C)

    private static StandAbilities.Result acceleratedWorld(ServerPlayer player) {
        return StandAbilities.use(player, AcceleratedWorld.SLOT, AbilityInput.NONE);
    }

    private static long cooldownLeft(GameTestHelper helper, ServerPlayer player, AbilitySlot slot) {
        return StandManager.data(player).cooldownReadyAt(slot) - helper.getLevel().getGameTime();
    }

    /**
     * Accelerated World puts its user at acceleratedWorldSpeedBonus (5x) instead of Accelerated Time's 2.5x, still a
     * block higher jump, with their sky racing; when it runs out they are back at 2.5x and the cooldown runs from then.
     */
    @GameTest(template = "empty_3x3x3", timeoutTicks = 60)
    public static void acceleratedWorldSpeedsUpItsUserThenRunsOut(GameTestHelper helper) {
        ServerPlayer player = standUser(helper, new Vec3(1.5, 1, 1.5), 0f, ModStands.MADE_IN_HEAVEN.get());
        double baseSpeed = player.getAttributeBaseValue(Attributes.MOVEMENT_SPEED);
        int length = 20;
        helper.runAfterDelay(2, () -> {
            int duration = ModCommonConfig.ACCELERATED_WORLD_DURATION.get();
            ModCommonConfig.ACCELERATED_WORLD_DURATION.set(length); // a short one, put back in the same tick
            StandAbilities.Result result = acceleratedWorld(player);
            ModCommonConfig.ACCELERATED_WORLD_DURATION.set(duration);
            helper.assertTrue(result == StandAbilities.Result.USED, "Accelerated World was not used: " + result);
            helper.assertTrue(AcceleratedWorld.isActive(player), "Accelerated World is not on after C");
        });
        helper.runAfterDelay(4, () -> {
            double wanted = baseSpeed * (1 + ModCommonConfig.ACCELERATED_WORLD_SPEED_BONUS.get());
            helper.assertTrue(Math.abs(speed(player) - wanted) < 1.0e-6,
                    "the speed is " + speed(player) + ", not " + wanted + " during Accelerated World");
            double higher = jump(player) - MovementBoosts.jumpHeight(player.getAttributeBaseValue(Attributes.JUMP_STRENGTH),
                    player.getAttributeValue(Attributes.GRAVITY));
            helper.assertTrue(Math.abs(higher - ModCommonConfig.MADE_IN_HEAVEN_JUMP_BONUS.get()) < 0.01,
                    "the jump is " + higher + " blocks higher during Accelerated World");
            helper.assertTrue(AcceleratedWorld.seesRacingSky(player), "the user's sky is not racing");
        });
        helper.runAfterDelay(2 + length + 3, () -> {
            helper.assertFalse(AcceleratedWorld.isActive(player), "Accelerated World did not run out");
            double wanted = baseSpeed * (1 + ModCommonConfig.MADE_IN_HEAVEN_SPEED_BONUS.get());
            helper.assertTrue(Math.abs(speed(player) - wanted) < 1.0e-6,
                    "the speed is " + speed(player) + ", not Accelerated Time's " + wanted + " after it ran out");
            long left = cooldownLeft(helper, player, AcceleratedWorld.SLOT);
            int cooldown = ModCommonConfig.ACCELERATED_WORLD_COOLDOWN.get();
            helper.assertTrue(left <= cooldown && left >= cooldown - 6,
                    "the cooldown left is " + left + ", not counted from the end (" + cooldown + ")");
            removePlayer(helper, player);
            helper.succeed();
        });
    }

    /** C again ends Accelerated World early: back to 2.5x, the cooldown from then, and C is on cooldown. */
    @GameTest(template = "empty_3x3x3", timeoutTicks = 30)
    public static void cAgainEndsAcceleratedWorld(GameTestHelper helper) {
        ServerPlayer player = standUser(helper, new Vec3(1.5, 1, 1.5), 0f, ModStands.MADE_IN_HEAVEN.get());
        double baseSpeed = player.getAttributeBaseValue(Attributes.MOVEMENT_SPEED);
        helper.runAfterDelay(2, () -> helper.assertTrue(acceleratedWorld(player) == StandAbilities.Result.USED,
                "Accelerated World was not used"));
        helper.runAfterDelay(6, () -> {
            helper.assertTrue(StandManager.getSummoned(player).hasSpeedTrail(), "no light blue trail during Accelerated World");
            StandAbilities.Result result = acceleratedWorld(player);
            helper.assertTrue(result == StandAbilities.Result.STOPPED, "C again did not end it: " + result);
            helper.assertFalse(AcceleratedWorld.isActive(player), "still on after C again");
            long left = cooldownLeft(helper, player, AcceleratedWorld.SLOT);
            helper.assertTrue(left == ModCommonConfig.ACCELERATED_WORLD_COOLDOWN.get(),
                    "the cooldown left is " + left + " right after C again");
        });
        helper.runAfterDelay(9, () -> {
            double wanted = baseSpeed * (1 + ModCommonConfig.MADE_IN_HEAVEN_SPEED_BONUS.get());
            helper.assertTrue(Math.abs(speed(player) - wanted) < 1.0e-6, "the speed did not go back to 2.5x: " + speed(player));
            helper.assertFalse(StandManager.getSummoned(player).hasSpeedTrail(), "the trail goes on after Accelerated World");
            StandAbilities.Result result = acceleratedWorld(player);
            helper.assertTrue(result == StandAbilities.Result.ON_COOLDOWN, "C right after it ended gave " + result);
            removePlayer(helper, player);
            helper.succeed();
        });
    }

    /** How high a block's collision shape reaches for this player, 0 for none. */
    private static double collisionTop(ServerPlayer player, BlockPos pos) {
        VoxelShape shape = player.level().getBlockState(pos).getCollisionShape(player.level(), pos, CollisionContext.of(player));
        return shape.isEmpty() ? 0 : shape.max(Direction.Axis.Y);
    }

    /**
     * During Accelerated World its user runs over water: a water source's surface (8/9 of a block) holds them, but not
     * before C, not while they crouch, not from under it, not someone without it, and not once C ends; landing on it
     * breaks a fall, as water does.
     */
    @GameTest(template = "empty_3x3x3", timeoutTicks = SPAWN_INVULNERABLE_TICKS + 20)
    public static void runsOnWaterDuringAcceleratedWorld(GameTestHelper helper) {
        BlockPos water = new BlockPos(1, 0, 1);
        helper.setBlock(water, Blocks.WATER);
        BlockPos pos = helper.absolutePos(water);
        ServerPlayer player = standUser(helper, new Vec3(1.5, 1, 1.5), 0f, ModStands.MADE_IN_HEAVEN.get());
        ServerPlayer other = helper.makeMockServerPlayerInLevel();
        Vec3 on = new Vec3(pos.getX() + 0.5, pos.getY() + 8 / 9.0, pos.getZ() + 0.5);
        other.moveTo(on.x, on.y + 0.2, on.z, 0f, 0f);
        other.setGameMode(GameType.SURVIVAL);
        helper.runAfterDelay(2, () -> {
            helper.assertTrue(collisionTop(player, pos) == 0, "water holds its user before C");
            helper.assertTrue(acceleratedWorld(player) == StandAbilities.Result.USED, "Accelerated World was not used");
            double top = collisionTop(player, pos);
            helper.assertTrue(Math.abs(top - 8 / 9.0) < 1.0e-6, "the water holds its user at " + top + ", not its surface");
            helper.assertTrue(collisionTop(other, pos) == 0, "water holds someone without Accelerated World");
            player.setShiftKeyDown(true);
            helper.assertTrue(collisionTop(player, pos) == 0, "water holds its user while they crouch");
            player.setShiftKeyDown(false);
            player.setPos(on.x, pos.getY() + 0.5, on.z);
            helper.assertTrue(collisionTop(player, pos) == 0, "water holds its user from under its surface");
            player.setPos(on.x, on.y, on.z);
            helper.assertTrue(WaterRunning.onWater(player), "standing on the water doesn't count as on it");
        });
        helper.runAfterDelay(SPAWN_INVULNERABLE_TICKS + 5, () -> {
            other.setPos(on.x, on.y, on.z);
            player.causeFallDamage(10, 1, player.damageSources().fall());
            helper.assertTrue(player.getHealth() == player.getMaxHealth(), "landing on the water hurt its user: "
                    + player.getHealth());
            other.causeFallDamage(10, 1, other.damageSources().fall());
            helper.assertTrue(other.getHealth() < other.getMaxHealth(), "the same fall didn't hurt someone without it");
            helper.assertTrue(acceleratedWorld(player) == StandAbilities.Result.STOPPED, "C again did not end it");
            helper.assertTrue(collisionTop(player, pos) == 0, "water still holds its user after C");
            removePlayer(helper, player);
            removePlayer(helper, other);
            helper.succeed();
        });
    }

    /**
     * Accelerated World's sky has a weather of its own: a copy of the real weather's timers run at the sky's speed (600
     * a tick), so rain due in 3000 ticks comes for it in 5, while the real weather stays dry. Its own batch: it sets the
     * real weather's timers (put back at the end).
     */
    @GameTest(template = "empty_3x3x3", batch = "accelerated_world_weather", timeoutTicks = 30)
    public static void acceleratedWorldsSkyHasItsOwnWeather(GameTestHelper helper) {
        ServerPlayer player = standUser(helper, new Vec3(1.5, 1, 1.5), 0f, ModStands.MADE_IN_HEAVEN.get());
        net.minecraft.server.level.ServerLevel overworld = helper.getLevel().getServer().overworld();
        net.minecraft.world.level.storage.ServerLevelData weather = overworld.getServer().getWorldData().overworldData();
        int[] timers = {weather.getClearWeatherTime(), weather.getRainTime(), weather.getThunderTime()};
        boolean[] flags = {weather.isRaining(), weather.isThundering()};
        helper.runAfterDelay(2, () -> {
            overworld.setWeatherParameters(0, 3000, false, false);
            helper.assertTrue(acceleratedWorld(player) == StandAbilities.Result.USED, "Accelerated World was not used");
            helper.assertFalse(AcceleratedWorld.skyRains(player), "its sky rains at once");
        });
        helper.runAfterDelay(10, () -> {
            helper.assertTrue(AcceleratedWorld.skyRains(player), "its sky's own weather did not race on to rain");
            helper.assertFalse(weather.isRaining() || overworld.isRaining(), "the real weather changed");
            helper.assertTrue(weather.getRainTime() == 3000, "the real weather's timer moved: " + weather.getRainTime());
            acceleratedWorld(player); // C again
            helper.assertFalse(AcceleratedWorld.skyRains(player), "its sky still rains after it ended");
            weather.setClearWeatherTime(timers[0]);
            weather.setRainTime(timers[1]);
            weather.setThunderTime(timers[2]);
            weather.setRaining(flags[0]);
            weather.setThundering(flags[1]);
            removePlayer(helper, player);
            helper.succeed();
        });
    }

    /**
     * During Accelerated World the user's other cooldowns run acceleratedWorldCooldownRate (2x) faster, never below
     * ready; it doesn't block the other abilities.
     */
    @GameTest(template = "empty_3x3x3", timeoutTicks = 40)
    public static void acceleratedWorldRunsOtherCooldownsFaster(GameTestHelper helper) {
        ServerPlayer player = standUser(helper, new Vec3(1.5, 1, 1.5), 0f, ModStands.MADE_IN_HEAVEN.get());
        int ticks = 20;
        helper.runAfterDelay(2, () -> {
            helper.assertTrue(acceleratedWorld(player) == StandAbilities.Result.USED, "Accelerated World was not used");
            StandAbilities.setCooldown(player, KnifeThrow.SLOT, 100);
            StandAbilities.setCooldown(player, AcceleratedRush.SLOT, 10);
        });
        helper.runAfterDelay(2 + ticks, () -> {
            double rate = ModCommonConfig.ACCELERATED_WORLD_COOLDOWN_RATE.get();
            long knife = cooldownLeft(helper, player, KnifeThrow.SLOT);
            long wanted = Math.round(100 - ticks * rate);
            helper.assertTrue(Math.abs(knife - wanted) <= 2,
                    "Knife Throw's cooldown has " + knife + " left after " + ticks + " ticks, not about " + wanted);
            helper.assertTrue(cooldownLeft(helper, player, AcceleratedRush.SLOT) <= 0, "Accelerated Rush is not ready");
            helper.assertTrue(StandAbilities.activeToggle(player).isEmpty(), "Accelerated World blocks other abilities");
        });
        helper.runAfterDelay(2 + ticks + 2, () -> {
            removePlayer(helper, player);
            helper.succeed();
        });
    }

    /**
     * A furnace near Accelerated World cooks acceleratedWorldFurnaceRate (7.5x) faster: raw iron, 200 ticks normally,
     * isn't done after 170 ticks' worth (22 ticks at 7.5x) but is after 230 (31).
     */
    @GameTest(template = "empty_3x3x3", timeoutTicks = 60)
    public static void acceleratedWorldCooksFaster(GameTestHelper helper) {
        BlockPos furnacePos = new BlockPos(0, 0, 0);
        helper.setBlock(furnacePos, Blocks.FURNACE);
        if (!(helper.getBlockEntity(furnacePos) instanceof AbstractFurnaceBlockEntity furnace)) {
            throw new IllegalStateException("no furnace block entity");
        }
        furnace.setItem(0, new ItemStack(Items.RAW_IRON));
        furnace.setItem(1, new ItemStack(Items.COAL));
        ServerPlayer player = standUser(helper, new Vec3(1.5, 1, 1.5), 0f, ModStands.MADE_IN_HEAVEN.get());
        helper.runAfterDelay(1, () -> helper.assertTrue(acceleratedWorld(player) == StandAbilities.Result.USED,
                "Accelerated World was not used"));
        double rate = ModCommonConfig.ACCELERATED_WORLD_FURNACE_RATE.get();
        int notDone = (int) (170 / rate);
        int done = (int) Math.ceil(230 / rate);
        helper.runAfterDelay(1 + notDone, () -> helper.assertTrue(furnace.getItem(2).isEmpty(),
                "the furnace was done after " + notDone + " ticks: faster than " + rate + "x"));
        helper.runAfterDelay(1 + done, () -> {
            helper.assertTrue(furnace.getItem(2).is(Items.IRON_INGOT), "the furnace was not done after " + done
                    + " ticks: " + furnace.getItem(2));
            removePlayer(helper, player);
            helper.succeed();
        });
    }

    /**
     * Its extra random ticks grow the plants in craftingrequiem:accelerated_growth (nether wart, which needs no light)
     * and leave everything else alone (dry farmland, which a random tick turns to dirt).
     */
    @GameTest(template = "empty_3x3x3")
    public static void acceleratedWorldGrowsPlantsOnly(GameTestHelper helper) {
        BlockPos wart = new BlockPos(2, 1, 2);
        BlockPos farmland = new BlockPos(0, 0, 2);
        helper.setBlock(wart.below(), Blocks.SOUL_SAND);
        helper.setBlock(wart, Blocks.NETHER_WART);
        helper.setBlock(farmland, Blocks.FARMLAND.defaultBlockState().setValue(FarmBlock.MOISTURE, 0));
        // enough picks that every spot in the section is ticked ~100 times (a wart grows on 1 in 10)
        AcceleratedWorld.growPlants(helper.getLevel(), List.of(helper.absoluteVec(new Vec3(1.5, 1, 1.5))), 3, 400_000);
        int age = helper.getBlockState(wart).getValue(NetherWartBlock.AGE);
        helper.assertTrue(age > 0, "the nether wart did not grow");
        helper.assertTrue(helper.getBlockState(farmland).is(Blocks.FARMLAND), "the dry farmland was random ticked: "
                + helper.getBlockState(farmland));
        helper.succeed();
    }

    /**
     * When Accelerated World runs out (not before), the crops round its user are fully grown, a melon stem with its
     * melon, and a sapling is a tree. Its own batch: another test's run-out would grow these early.
     */
    @GameTest(template = "empty_5x10x5", batch = "accelerated_world_growth", timeoutTicks = 60)
    public static void acceleratedWorldGrowsEverythingAsItRunsOut(GameTestHelper helper) {
        BlockPos wheat = new BlockPos(0, 1, 0);
        BlockPos carrots = new BlockPos(4, 1, 0);
        BlockPos beetroots = new BlockPos(0, 1, 4);
        BlockPos wart = new BlockPos(4, 1, 4);
        BlockPos berries = new BlockPos(0, 1, 2);
        BlockPos stem = new BlockPos(4, 1, 2);
        BlockPos melonSpot = new BlockPos(3, 1, 2); // its only side with soil under it
        BlockPos sapling = new BlockPos(2, 1, 2);
        for (BlockPos crop : List.of(wheat, carrots, beetroots, stem)) {
            helper.setBlock(crop.below(), Blocks.FARMLAND);
        }
        helper.setBlock(wheat, Blocks.WHEAT);
        helper.setBlock(carrots, Blocks.CARROTS);
        helper.setBlock(beetroots, Blocks.BEETROOTS);
        helper.setBlock(stem, Blocks.MELON_STEM);
        helper.setBlock(melonSpot.below(), Blocks.DIRT);
        helper.setBlock(wart.below(), Blocks.SOUL_SAND);
        helper.setBlock(wart, Blocks.NETHER_WART);
        helper.setBlock(berries.below(), Blocks.GRASS_BLOCK);
        helper.setBlock(berries, Blocks.SWEET_BERRY_BUSH);
        helper.setBlock(sapling.below(), Blocks.DIRT);
        helper.setBlock(sapling, Blocks.BIRCH_SAPLING);
        ServerPlayer player = standUser(helper, new Vec3(0.5, 2, 3.5), 0f, ModStands.MADE_IN_HEAVEN.get());
        int length = 20;
        helper.runAfterDelay(2, () -> {
            int duration = ModCommonConfig.ACCELERATED_WORLD_DURATION.get();
            ModCommonConfig.ACCELERATED_WORLD_DURATION.set(length); // a short one, put back in the same tick
            StandAbilities.Result result = acceleratedWorld(player);
            ModCommonConfig.ACCELERATED_WORLD_DURATION.set(duration);
            helper.assertTrue(result == StandAbilities.Result.USED, "Accelerated World was not used: " + result);
        });
        helper.runAfterDelay(2 + length / 2, () -> {
            helper.assertFalse(((CropBlock) Blocks.WHEAT).isMaxAge(helper.getBlockState(wheat)), "the wheat grew before the end");
            helper.assertBlockPresent(Blocks.BIRCH_SAPLING, sapling);
        });
        helper.runAfterDelay(2 + length + 3, () -> {
            for (BlockPos crop : List.of(wheat, carrots, beetroots)) {
                BlockState state = helper.getBlockState(crop);
                helper.assertTrue(state.getBlock() instanceof CropBlock block && block.isMaxAge(state),
                        "not fully grown at the end: " + state);
            }
            helper.assertTrue(helper.getBlockState(wart).getValue(NetherWartBlock.AGE) == NetherWartBlock.MAX_AGE,
                    "the nether wart is not fully grown");
            helper.assertTrue(helper.getBlockState(berries).getValue(SweetBerryBushBlock.AGE) == SweetBerryBushBlock.MAX_AGE,
                    "the berry bush is not fully grown");
            helper.assertBlockPresent(Blocks.ATTACHED_MELON_STEM, stem);
            helper.assertBlockPresent(Blocks.MELON, melonSpot);
            helper.assertBlockPresent(Blocks.BIRCH_LOG, sapling);
            removePlayer(helper, player);
            helper.succeed();
        });
    }

    /** Its racing sky is for the user and the players within acceleratedWorldRadius of them, not further. */
    @GameTest(template = "empty_3x3x3", timeoutTicks = 20)
    public static void acceleratedWorldSkyIsLocal(GameTestHelper helper) {
        ServerPlayer player = standUser(helper, new Vec3(1.5, 1, 1.5), 0f, ModStands.MADE_IN_HEAVEN.get());
        ServerPlayer near = playerInTest(helper);
        Vec3 at = helper.absoluteVec(new Vec3(1.5, 1, 0.3));
        near.moveTo(at.x, at.y, at.z);
        helper.runAfterDelay(2, () -> helper.assertTrue(acceleratedWorld(player) == StandAbilities.Result.USED,
                "Accelerated World was not used"));
        helper.runAfterDelay(4, () -> {
            helper.assertTrue(AcceleratedWorld.seesRacingSky(player) && AcceleratedWorld.seesRacingSky(near),
                    "the user's or a near player's sky is not racing");
            helper.assertTrue(AcceleratedWorld.skyViewers(player, 0.5).equals(java.util.Set.of(player)),
                    "a player 1.2 blocks off is in a 0.5 block radius");
            removePlayer(helper, player);
            removePlayer(helper, near);
            helper.succeed();
        });
    }

    // ------------------------------------------------------------------ Universe Reset (V)

    /** The reach the Universe Reset tests use: their whole structure, nothing of the tests beside them. */
    private static final double RESET_RADIUS = 1.6;

    /**
     * V with {@code length} ticks to run and {@link #RESET_RADIUS} (both put back in the same tick). Its tests have
     * their own batch: the field reaches round its user, and the day races for the whole level.
     */
    private static void universeReset(GameTestHelper helper, ServerPlayer player, int length) {
        int duration = ModCommonConfig.UNIVERSE_RESET_DURATION.get();
        double radius = ModCommonConfig.UNIVERSE_RESET_RADIUS.get();
        ModCommonConfig.UNIVERSE_RESET_DURATION.set(length);
        ModCommonConfig.UNIVERSE_RESET_RADIUS.set(RESET_RADIUS);
        StandAbilities.Result result = StandAbilities.use(player, UniverseReset.SLOT, AbilityInput.NONE);
        ModCommonConfig.UNIVERSE_RESET_DURATION.set(duration);
        ModCommonConfig.UNIVERSE_RESET_RADIUS.set(radius);
        helper.assertTrue(result == StandAbilities.Result.USED, "Universe Reset was not used: " + result);
        helper.assertTrue(UniverseReset.isActive(player), "Universe Reset is not on after V");
    }

    private static boolean slowedByReset(net.minecraft.world.entity.LivingEntity entity) {
        return entity.getAttribute(Attributes.MOVEMENT_SPEED).hasModifier(UniverseReset.SLOW_ID);
    }

    /**
     * During Universe Reset its user runs at universeResetSpeedBonus (7.5x); a player and a pig within the radius are
     * slowed (the pig thinks one tick in ten), and that player can't use their Stand's abilities or attack at all; a
     * player further off isn't touched. V again resets at once: they are free, the near Stand user has every ability on full cooldown,
     * the far one none, and V's own cooldown runs from then.
     */
    @GameTest(template = "empty_3x3x3", batch = "universe_reset", timeoutTicks = 40)
    public static void universeResetSlowsEveryoneNearAndVAgainResets(GameTestHelper helper) {
        ServerPlayer player = standUser(helper, new Vec3(1.5, 1, 1.5), 0f, ModStands.MADE_IN_HEAVEN.get());
        ServerPlayer near = standUser(helper, new Vec3(1.5, 1, 0.6), 0f, ModStands.KING_CRIMSON.get());
        ServerPlayer far = standUser(helper, new Vec3(0.2, 1, 0.2), 0f, ModStands.KING_CRIMSON.get());
        net.minecraft.world.entity.animal.Pig pig = helper.spawnWithNoFreeWill(EntityType.PIG, new Vec3(1.5, 1, 2.3));
        double baseSpeed = player.getAttributeBaseValue(Attributes.MOVEMENT_SPEED);
        int[] slowedTicks = {0};
        int[] thinkingTicks = {0};
        helper.onEachTick(() -> {
            if (UniverseReset.isSlowed(pig)) {
                slowedTicks[0]++;
                if (!UniverseReset.skipsAiStep(pig)) {
                    thinkingTicks[0]++;
                }
            }
        });
        helper.runAfterDelay(2, () -> universeReset(helper, player, 200));
        helper.runAfterDelay(4, () -> {
            double wanted = baseSpeed * (1 + ModCommonConfig.UNIVERSE_RESET_SPEED_BONUS.get());
            helper.assertTrue(Math.abs(speed(player) - wanted) < 1.0e-6, "the user's speed is " + speed(player) + ", not " + wanted);
            helper.assertFalse(slowedByReset(player), "the user is slowed by their own Universe Reset");
            helper.assertTrue(StandManager.getSummoned(player).hasSpeedTrail(), "no light blue trail during Universe Reset");
            helper.assertTrue(UniverseReset.isSlowed(near) && slowedByReset(near), "a player 0.9 blocks off isn't slowed");
            double rate = ModCommonConfig.UNIVERSE_RESET_SLOW_RATE.get();
            double nearBase = near.getAttributeBaseValue(Attributes.MOVEMENT_SPEED);
            helper.assertTrue(Math.abs(speed(near) - nearBase * rate) < 1.0e-6, "the near player's speed is " + speed(near));
            helper.assertTrue(slowedByReset(pig), "the pig isn't slowed");
            helper.assertFalse(UniverseReset.isSlowed(far) || slowedByReset(far), "a player 1.8 blocks off is slowed");
            StandAbilities.Result result = StandAbilities.use(near, AbilitySlot.ABILITY_2, AbilityInput.NONE);
            helper.assertTrue(result == StandAbilities.Result.BLOCKED, "a slowed player's Time Skip gave " + result);
            // nobody it slows can attack: no swing, no hit; a player out of its reach still can
            near.attack(pig);
            helper.assertTrue(pig.getHealth() == pig.getMaxHealth(), "a slowed player's swing hurt the pig");
            helper.assertFalse(pig.hurt(near.damageSources().playerAttack(near), 4f), "a slowed player's hit landed");
            helper.assertTrue(pig.hurt(far.damageSources().playerAttack(far), 1f), "a player out of reach couldn't hit");
            pig.setDeltaMovement(Vec3.ZERO); // its knockback would take the pig out of the test's small radius
        });
        helper.runAfterDelay(15, () -> {
            StandAbilities.Result result = StandAbilities.use(player, UniverseReset.SLOT, AbilityInput.NONE);
            helper.assertTrue(result == StandAbilities.Result.STOPPED, "V again gave " + result);
            helper.assertFalse(UniverseReset.isActive(player), "still on after V again");
            long left = cooldownLeft(helper, player, UniverseReset.SLOT);
            helper.assertTrue(left == ModCommonConfig.UNIVERSE_RESET_COOLDOWN.get(), "V's cooldown left is " + left);
        });
        helper.runAfterDelay(17, () -> {
            helper.assertFalse(slowedByReset(near) || slowedByReset(pig) || UniverseReset.isSlowed(near),
                    "still slowed after the reset");
            double wanted = baseSpeed * (1 + ModCommonConfig.MADE_IN_HEAVEN_SPEED_BONUS.get());
            helper.assertTrue(Math.abs(speed(player) - wanted) < 1.0e-6, "the user's speed is " + speed(player) + " after it");
            helper.assertFalse(StandManager.getSummoned(player).hasSpeedTrail(), "the trail goes on after Universe Reset");
            StandManager.getStand(near).orElseThrow().abilities().forEach((slot, ability) -> {
                long left = cooldownLeft(helper, near, slot);
                int cooldown = ability.cooldownTicks().getAsInt();
                helper.assertTrue(left > cooldown - 4 && left <= cooldown,
                        "the near Stand user's " + slot + " has " + left + " ticks left, not its whole " + cooldown);
            });
            for (AbilitySlot slot : AbilitySlot.values()) {
                helper.assertTrue(cooldownLeft(helper, far, slot) <= 0, "the far Stand user's " + slot + " is on cooldown");
            }
            // one tick in ten (rounding at the ends of the run)
            helper.assertTrue(slowedTicks[0] >= 10 && Math.abs(thinkingTicks[0] - slowedTicks[0] / 10.0) <= 1.0,
                    "the slowed pig thought on " + thinkingTicks[0] + " of " + slowedTicks[0] + " ticks");
            removePlayer(helper, player);
            removePlayer(helper, near);
            removePlayer(helper, far);
            helper.succeed();
        });
    }

    /**
     * What the user hits during it takes nothing: the damage (and a knife's bleed stack) waits, and lands at the reset
     * in one hit, all of it on a mob (universeResetMaxDamage is a player's cap). Damage from anyone else goes through as
     * usual.
     */
    @GameTest(template = "empty_3x3x3", batch = "universe_reset", timeoutTicks = 40)
    public static void universeResetStoresHitsUntilTheReset(GameTestHelper helper) {
        ServerPlayer player = standUser(helper, new Vec3(1.5, 1, 1.5), 0f, ModStands.MADE_IN_HEAVEN.get());
        Villager target = helper.spawnWithNoFreeWill(EntityType.VILLAGER, new Vec3(1.5, 1, 2.3));
        helper.runAfterDelay(2, () -> universeReset(helper, player, 200));
        helper.runAfterDelay(4, () -> {
            helper.assertTrue(target.hurt(target.damageSources().generic(), 1f), "damage from no one didn't land");
            for (int i = 0; i < 3; i++) {
                helper.assertFalse(target.hurt(player.damageSources().playerAttack(player), 4f), "the user's punch landed");
            }
            helper.assertFalse(target.hurt(player.damageSources().source(ModDamageTypes.MADE_IN_HEAVEN_KNIFE, player), 2f),
                    "the user's knife landed");
            helper.assertTrue(target.getHealth() == target.getMaxHealth() - 1f, "the villager's health is " + target.getHealth());
            helper.assertTrue(UniverseReset.storedDamage(player, target) == 14f,
                    "stored " + UniverseReset.storedDamage(player, target) + ", not 14");
            float cracked = UniverseReset.crackShare(player, target); // no armor: 14 of its 19 health
            helper.assertTrue(Math.abs(cracked - 14f / target.getHealth()) < 1.0e-4, "the villager is " + cracked + " cracked");
            helper.assertTrue(Bleeding.stacks(target) == 0, "the knife's bleed came before the reset");
        });
        helper.runAfterDelay(6, () -> {
            float max = ModCommonConfig.UNIVERSE_RESET_MAX_DAMAGE.get().floatValue();
            ModCommonConfig.UNIVERSE_RESET_MAX_DAMAGE.set(6.0); // under the 14 stored (a mob takes it all), put back
            StandAbilities.Result result = StandAbilities.use(player, UniverseReset.SLOT, AbilityInput.NONE);
            ModCommonConfig.UNIVERSE_RESET_MAX_DAMAGE.set((double) max);
            helper.assertTrue(result == StandAbilities.Result.STOPPED, "V again gave " + result);
            float wanted = target.getMaxHealth() - 1f - 14f;
            helper.assertTrue(Math.abs(target.getHealth() - wanted) < 1.0e-4,
                    "the villager's health is " + target.getHealth() + " after the reset, not " + wanted);
            helper.assertTrue(Bleeding.stacks(target) == 1, "the knife's bleed stack didn't come at the reset");
            removePlayer(helper, player);
            helper.succeed();
        });
    }

    /**
     * Only players have a cap (the user's ask), on what is left after armor: a player with 20 armor and 40 health is
     * a fifth cracked by 10 stored (4 after armor), fully by 50 (42 after armor), and takes exactly the 20 of the cap;
     * an iron golem with 20 armor takes all of its 60 stored (50.4 after armor, about half its health cracked).
     */
    @GameTest(template = "empty_3x3x3", batch = "universe_reset", timeoutTicks = SPAWN_INVULNERABLE_TICKS + 30)
    public static void theResetsCapIsOnlyForPlayers(GameTestHelper helper) {
        ServerPlayer player = standUser(helper, new Vec3(1.5, 1, 0.5), 0f, ModStands.MADE_IN_HEAVEN.get());
        ServerPlayer target = playerInTest(helper);
        target.setGameMode(GameType.SURVIVAL); // mock players start in creative, which takes no damage
        target.getAttribute(Attributes.MAX_HEALTH).addTransientModifier(new net.minecraft.world.entity.ai.attributes.AttributeModifier(
                CraftingRequiem.id("test_health"), 20.0, net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_VALUE));
        target.setHealth(40f);
        net.minecraft.world.entity.animal.IronGolem golem =
                helper.spawnWithNoFreeWill(EntityType.IRON_GOLEM, new Vec3(1.5, 0, 2.1));
        for (net.minecraft.world.entity.LivingEntity armored : List.of(target, golem)) {
            armored.getAttribute(Attributes.ARMOR).addTransientModifier(new net.minecraft.world.entity.ai.attributes.AttributeModifier(
                    CraftingRequiem.id("test_armor"), 20.0, net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_VALUE));
        }
        float health = golem.getMaxHealth();
        int at = SPAWN_INVULNERABLE_TICKS + 2; // the target player can be hurt
        helper.runAfterDelay(at, () -> universeReset(helper, player, 200));
        helper.runAfterDelay(at + 2, () -> {
            helper.assertFalse(target.hurt(player.damageSources().playerAttack(player), 10f), "the user's hit landed");
            helper.assertTrue(Math.abs(UniverseReset.crackShare(player, target) - 4f / 20f) < 1.0e-3,
                    "10 stored through 20 armor is " + UniverseReset.crackShare(player, target) + " cracked, not 0.2");
            for (int i = 0; i < 2; i++) {
                helper.assertFalse(target.hurt(player.damageSources().playerAttack(player), 20f), "the user's hit landed");
            }
            helper.assertTrue(UniverseReset.crackShare(player, target) == 1f, "50 stored on a player isn't fully cracked");
            for (int i = 0; i < 3; i++) {
                helper.assertFalse(golem.hurt(player.damageSources().playerAttack(player), 20f), "the user's hit landed");
            }
            helper.assertTrue(Math.abs(UniverseReset.crackShare(player, golem) - 50.4f / health) < 1.0e-3,
                    "60 stored through 20 armor is " + UniverseReset.crackShare(player, golem) + " of the golem cracked");
        });
        helper.runAfterDelay(at + 4, () -> {
            helper.assertTrue(StandAbilities.use(player, UniverseReset.SLOT, AbilityInput.NONE) == StandAbilities.Result.STOPPED,
                    "V again didn't reset");
            float cap = ModCommonConfig.UNIVERSE_RESET_MAX_DAMAGE.get().floatValue();
            helper.assertTrue(Math.abs(target.getHealth() - (40f - cap)) < 1.0e-3,
                    "the player has " + target.getHealth() + " health, not " + (40f - cap) + " (the cap after armor)");
            helper.assertTrue(Math.abs(golem.getHealth() - (health - 50.4f)) < 1.0e-3,
                    "the golem has " + golem.getHealth() + " health, not " + (health - 50.4f) + " (all of it after armor)");
            removePlayer(helper, player);
            removePlayer(helper, target);
            helper.succeed();
        });
    }

    /** Accelerated World (C) and Universe Reset (V) never run together: each refuses the other while it is on. */
    @GameTest(template = "empty_3x3x3", batch = "universe_reset", timeoutTicks = 30)
    public static void acceleratedWorldAndUniverseResetRefuseEachOther(GameTestHelper helper) {
        ServerPlayer player = standUser(helper, new Vec3(1.5, 1, 1.5), 0f, ModStands.MADE_IN_HEAVEN.get());
        helper.runAfterDelay(2, () -> helper.assertTrue(acceleratedWorld(player) == StandAbilities.Result.USED, "C was not used"));
        helper.runAfterDelay(3, () -> {
            StandAbilities.Result result = StandAbilities.use(player, UniverseReset.SLOT, AbilityInput.NONE);
            helper.assertTrue(result == StandAbilities.Result.BLOCKED, "V during C gave " + result);
            helper.assertFalse(UniverseReset.isActive(player), "Universe Reset started during Accelerated World");
            helper.assertTrue(acceleratedWorld(player) == StandAbilities.Result.STOPPED, "C again didn't end it");
        });
        helper.runAfterDelay(4, () -> universeReset(helper, player, 200));
        helper.runAfterDelay(5, () -> {
            StandAbilities.Result result = acceleratedWorld(player); // refused, not just on cooldown
            helper.assertTrue(result == StandAbilities.Result.BLOCKED, "C during V gave " + result);
            helper.assertFalse(AcceleratedWorld.isActive(player), "Accelerated World started during Universe Reset");
            helper.assertTrue(StandManager.toggleSummon(player), "G failed");
            removePlayer(helper, player);
            helper.succeed();
        });
    }

    /** G (putting the Stand away) cancels it: no reset, so the stored hits never land; the cooldown runs from then. */
    /**
     * Universe Reset's lines have the floor (the user's ask: no Z line over V's): from V until its start's sounds end,
     * and from the reset until the reset's end, its user's other lines are skipped; then they play again.
     */
    @GameTest(template = "empty_3x3x3", batch = "universe_reset", timeoutTicks = 220)
    public static void universeResetsLinesHoldOffTheUsersOthers(GameTestHelper helper) {
        ServerPlayer player = standUser(helper, new Vec3(1.5, 1, 1.5), 0f, ModStands.MADE_IN_HEAVEN.get());
        int start = UniverseReset.START_LINE_TICKS;
        int reset = 2 + start + 3;
        int end = UniverseReset.END_LINE_TICKS;
        helper.runAfterDelay(1, () -> helper.assertFalse(StandSounds.isHeldOff(player), "held off before V"));
        helper.runAfterDelay(2, () -> {
            universeReset(helper, player, 300);
            helper.assertTrue(StandSounds.isHeldOff(player), "V's line doesn't hold the user's others off");
        });
        helper.runAfterDelay(2 + start - 1, () -> helper.assertTrue(StandSounds.isHeldOff(player), "let go before V's line ends"));
        helper.runAfterDelay(2 + start, () -> helper.assertFalse(StandSounds.isHeldOff(player), "still held off after V's line"));
        helper.runAfterDelay(reset, () -> {
            StandAbilities.Result result = StandAbilities.use(player, UniverseReset.SLOT, AbilityInput.NONE);
            helper.assertTrue(result == StandAbilities.Result.STOPPED, "V again gave " + result);
            helper.assertTrue(StandSounds.isHeldOff(player), "the reset's line doesn't hold the user's others off");
        });
        helper.runAfterDelay(reset + end - 1, () -> helper.assertTrue(StandSounds.isHeldOff(player), "let go before the reset's line ends"));
        helper.runAfterDelay(reset + end, () -> {
            helper.assertFalse(StandSounds.isHeldOff(player), "still held off after the reset's line");
            removePlayer(helper, player);
            helper.succeed();
        });
    }

    @GameTest(template = "empty_3x3x3", batch = "universe_reset", timeoutTicks = 40)
    public static void gCancelsTheUniverseReset(GameTestHelper helper) {
        ServerPlayer player = standUser(helper, new Vec3(1.5, 1, 1.5), 0f, ModStands.MADE_IN_HEAVEN.get());
        Villager target = helper.spawnWithNoFreeWill(EntityType.VILLAGER, new Vec3(1.5, 1, 2.3));
        helper.runAfterDelay(2, () -> universeReset(helper, player, 200));
        helper.runAfterDelay(4, () -> {
            helper.assertFalse(target.hurt(player.damageSources().playerAttack(player), 4f), "the user's punch landed");
            helper.assertTrue(StandManager.toggleSummon(player), "G failed");
            helper.assertFalse(UniverseReset.isActive(player), "still on after G");
            long left = cooldownLeft(helper, player, UniverseReset.SLOT);
            helper.assertTrue(left == ModCommonConfig.UNIVERSE_RESET_COOLDOWN.get(), "V's cooldown left is " + left);
        });
        helper.runAfterDelay(10, () -> {
            helper.assertTrue(target.getHealth() == target.getMaxHealth(), "the stored punch landed after G: " + target.getHealth());
            helper.assertFalse(slowedByReset(target), "the villager is still slowed after G");
            removePlayer(helper, player);
            helper.succeed();
        });
    }

    /**
     * Within the radius a projectile crawls (here an arrow that would fall to the floor in 10 ticks hardly moves); the
     * user's own flies as usual.
     */
    @GameTest(template = "empty_3x3x3", batch = "universe_reset", timeoutTicks = 30)
    public static void projectilesCrawlNearTheUniverseReset(GameTestHelper helper) {
        ServerPlayer player = standUser(helper, new Vec3(1.5, 1, 1.5), 0f, ModStands.MADE_IN_HEAVEN.get());
        Arrow[] arrows = new Arrow[2];
        Vec3[] from = new Vec3[2];
        helper.runAfterDelay(2, () -> {
            universeReset(helper, player, 200);
            for (int i = 0; i < 2; i++) {
                Arrow arrow = new Arrow(EntityType.ARROW, helper.getLevel());
                from[i] = helper.absoluteVec(new Vec3(i == 0 ? 0.9 : 2.1, 2.0, 1.5));
                arrow.moveTo(from[i].x, from[i].y, from[i].z, 0f, 0f);
                arrow.setDeltaMovement(0.05, 0, 0);
                if (i == 1) {
                    arrow.setOwner(player); // the user's own
                }
                helper.getLevel().addFreshEntity(arrow);
                arrows[i] = arrow;
            }
        });
        helper.runAfterDelay(12, () -> {
            Vec3 moved = arrows[0].position().subtract(from[0]);
            helper.assertTrue(!arrows[0].isRemoved() && moved.length() < 0.15, "the arrow near the user moved " + moved);
            Vec3 own = arrows[1].position().subtract(from[1]);
            helper.assertTrue(own.y < -1.0, "the user's own arrow only fell " + -own.y + " blocks in 10 ticks");
            arrows[0].discard();
            arrows[1].discard();
            StandManager.toggleSummon(player);
            removePlayer(helper, player);
            helper.succeed();
        });
    }

    /**
     * The world's day races (NeoForge's day speed, rising through it), and when it runs out it is sunrise of a later
     * day, the day speed back to what it was. The weather races with it (rain due in 3000 ticks comes) and the reset
     * leaves clear skies. Its own batch: the other tests' resets would move the day too.
     */
    @GameTest(template = "empty_3x3x3", batch = "universe_reset_day", timeoutTicks = 60)
    public static void universeResetRacesTheDayToSunrise(GameTestHelper helper) {
        raceToSunrise(helper, true);
    }

    /**
     * The same with the daylight and weather cycles off: the reset moves the stopped clock and weather on itself (the
     * game rules stay off).
     */
    @GameTest(template = "empty_3x3x3", batch = "universe_reset_day_stopped", timeoutTicks = 60)
    public static void universeResetRacesAStoppedDayToo(GameTestHelper helper) {
        raceToSunrise(helper, false);
    }

    private static void raceToSunrise(GameTestHelper helper, boolean daylightCycle) {
        ServerPlayer player = standUser(helper, new Vec3(1.5, 1, 1.5), 0f, ModStands.MADE_IN_HEAVEN.get());
        net.minecraft.server.level.ServerLevel overworld = helper.getLevel().getServer().overworld();
        net.minecraft.world.level.GameRules.BooleanValue rule =
                overworld.getGameRules().getRule(net.minecraft.world.level.GameRules.RULE_DAYLIGHT);
        boolean ruleBefore = rule.get();
        rule.set(daylightCycle, overworld.getServer()); // alone in its batch, so nothing else sees it; put back at the end
        net.minecraft.world.level.GameRules.BooleanValue weatherRule =
                overworld.getGameRules().getRule(net.minecraft.world.level.GameRules.RULE_WEATHER_CYCLE);
        boolean weatherRuleBefore = weatherRule.get();
        weatherRule.set(daylightCycle, overworld.getServer());
        net.minecraft.world.level.storage.ServerLevelData weather = overworld.getServer().getWorldData().overworldData();
        int length = 20;
        long[] startDay = new long[1];
        float[] before = new float[1];
        boolean[] rained = new boolean[2]; // the timers said rain, the rain showed
        helper.onEachTick(() -> {
            if (UniverseReset.isActive(player)) {
                rained[0] |= weather.isRaining();
                rained[1] |= overworld.isRaining();
            }
        });
        helper.runAfterDelay(2, () -> {
            before[0] = overworld.getDayTimePerTick();
            startDay[0] = overworld.getDayTime();
            overworld.setWeatherParameters(0, 3000, false, false); // rain (and thunder) due in 3000 ticks
            overworld.setRainLevel(0f);
            overworld.setThunderLevel(0f);
            universeReset(helper, player, length);
        });
        helper.runAfterDelay(2 + length / 2, () -> {
            helper.assertTrue(overworld.getDayTimePerTick() > 100f, "the day speed is " + overworld.getDayTimePerTick());
            helper.assertTrue(overworld.getDayTime() - startDay[0] > 2000,
                    "only " + (overworld.getDayTime() - startDay[0]) + " day ticks went by in half of it");
        });
        helper.runAfterDelay(2 + length + 2, () -> {
            helper.assertFalse(UniverseReset.isActive(player), "Universe Reset did not run out");
            long day = overworld.getDayTime();
            helper.assertTrue(Math.floorMod(day, 24000L) < 10 && day / 24000 > startDay[0] / 24000,
                    "the day time is " + day + " after the reset (it was " + startDay[0] + ")");
            helper.assertTrue(overworld.getDayTimePerTick() == before[0],
                    "the day speed is " + overworld.getDayTimePerTick() + ", not " + before[0] + " again");
            helper.assertTrue(rule.get() == daylightCycle, "the daylight cycle rule changed");
            helper.assertTrue(rained[0] && rained[1], "the weather didn't race to rain (timers " + rained[0] + ", rain " + rained[1] + ")");
            helper.assertFalse(weather.isRaining() || weather.isThundering() || overworld.isRaining()
                    || overworld.rainLevel > 0f || overworld.thunderLevel > 0f, "the reset didn't clear the skies");
            helper.assertTrue(weather.getClearWeatherTime() == 0 && weather.getRainTime() > 11000,
                    "after the reset the next rain is due in " + weather.getRainTime() + " ticks");
            helper.assertTrue(weatherRule.get() == daylightCycle, "the weather cycle rule changed");
            rule.set(ruleBefore, overworld.getServer());
            weatherRule.set(weatherRuleBefore, overworld.getServer());
            removePlayer(helper, player);
            helper.succeed();
        });
    }

    // ------------------------------------------------------------------ Afterimages

    /** Health lost to one hit; the hurt cooldown is cleared first and the player healed afterwards. */
    private static float damageTaken(ServerPlayer player, DamageSource source, float amount) {
        player.invulnerableTime = 0;
        player.setHealth(player.getMaxHealth());
        player.hurt(source, amount);
        float lost = player.getMaxHealth() - player.getHealth();
        player.setHealth(player.getMaxHealth());
        return lost;
    }

    /**
     * Afterimages, Made in Heaven's second passive: a share of the hits that have an attacker go through its user
     * (25%, 75% during Accelerated World, 100% during Universe Reset by default), standing still or blocking (a zombie's
     * bite, a player's punch, an arrow), with Made in Heaven out or put away; with no Stand they land. The test server
     * sets every chance to 0 (GameTestSettings): this test sets them to 1 or 0 for each hit, in the same tick.
     */
    @GameTest(template = "empty_3x3x3", timeoutTicks = SPAWN_INVULNERABLE_TICKS + StandEntity.RETRACT_TICKS + 30)
    public static void afterimagesDodgeAShareOfHits(GameTestHelper helper) {
        ServerPlayer player = standUser(helper, new Vec3(1.5, 1, 1.0), 0f, ModStands.MADE_IN_HEAVEN.get()); // facing +z
        ServerPlayer other = playerInTest(helper);
        Zombie zombie = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, new Vec3(1.5, 1, 2.3)); // in front of them
        long start = helper.getLevel().getGameTime();
        long ready = SPAWN_INVULNERABLE_TICKS + 2; // the player ignores damage until then
        long away = ready + 4 + StandEntity.RETRACT_TICKS + 2; // Made in Heaven all the way back in
        helper.onEachTick(() -> {
            long tick = helper.getLevel().getGameTime() - start;
            var sources = player.damageSources();
            if (tick == ready) {
                helper.assertTrue(ModCommonConfig.AFTERIMAGES_CHANCE.getDefault() == 0.25
                                && ModCommonConfig.AFTERIMAGES_WORLD_CHANCE.getDefault() == 0.75
                                && ModCommonConfig.AFTERIMAGES_RESET_CHANCE.getDefault() == 1.0,
                        "the chances aren't 25%, 75% during C and 100% during V");
                ModCommonConfig.AFTERIMAGES_CHANCE.set(0.25);
                ModCommonConfig.AFTERIMAGES_WORLD_CHANCE.set(0.75);
                ModCommonConfig.AFTERIMAGES_RESET_CHANCE.set(1.0);
                double normal = Afterimages.chance(player);
                double world = Afterimages.chance(true, false);
                double reset = Afterimages.chance(false, true);
                GameTestSettings.setAfterimagesChance(1);
                Arrow arrow = new Arrow(EntityType.ARROW, helper.getLevel());
                arrow.setOwner(zombie);
                float bite = damageTaken(player, sources.mobAttack(zombie), 4f);
                float punch = damageTaken(player, sources.playerAttack(other), 4f);
                float shot = damageTaken(player, sources.arrow(arrow, zombie), 4f);
                GameTestSettings.setAfterimagesChance(0);
                float landed = damageTaken(player, sources.mobAttack(zombie), 4f);
                helper.assertTrue(normal == 0.25 && world == 0.75 && reset == 1.0,
                        "the chance is " + normal + ", " + world + " during C, " + reset + " during V");
                helper.assertTrue(bite == 0f && punch == 0f && shot == 0f, "at 100% a hit landed");
                helper.assertTrue(landed > 0f, "at 0% a bite went through");
                StandCombat.setInput(player, false, false, true);
            } else if (tick == ready + 4) {
                helper.assertTrue(StandCombat.isBlocking(player), "holding right click did not block");
                GameTestSettings.setAfterimagesChance(1);
                float bite = damageTaken(player, sources.mobAttack(zombie), 4f);
                GameTestSettings.setAfterimagesChance(0);
                helper.assertTrue(bite == 0f, "blocking, a bite landed");
                StandCombat.setInput(player, false, false, false);
                StandManager.toggleSummon(player); // G: put Made in Heaven away
            } else if (tick == away) {
                GameTestSettings.setAfterimagesChance(1);
                float bite = damageTaken(player, sources.mobAttack(zombie), 4f);
                GameTestSettings.setAfterimagesChance(0);
                helper.assertTrue(StandManager.getSummoned(player) == null, "Made in Heaven is still out");
                helper.assertTrue(bite == 0f, "with Made in Heaven put away, a bite landed");
                StandManager.clearStand(player);
            } else if (tick == away + 2) {
                GameTestSettings.setAfterimagesChance(1);
                float bite = damageTaken(player, sources.mobAttack(zombie), 4f);
                GameTestSettings.setAfterimagesChance(0);
                helper.assertTrue(bite > 0f, "with no Stand, a bite didn't land");
                removePlayer(helper, player);
                removePlayer(helper, other);
                helper.succeed();
            }
        });
    }

    /**
     * An arrow that goes through a Made in Heaven user flies on through them instead of bouncing off; they aren't hurt.
     * In its own batch: Afterimages' chance is 100% for its whole flight (GameTestSettings sets it to 0 for the rest).
     */
    @GameTest(template = "empty_3x3x3", timeoutTicks = 30, batch = "afterimages_arrows")
    public static void arrowsFlyThroughAfterimages(GameTestHelper helper) {
        ServerPlayer player = standUser(helper, new Vec3(1.5, 1, 1.0), 0f, ModStands.MADE_IN_HEAVEN.get());
        Zombie zombie = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, new Vec3(0.5, 1, 2.5));
        Arrow[] arrow = new Arrow[1];
        GameTestSettings.setAfterimagesChance(1);
        helper.runAfterDelay(2, () -> {
            arrow[0] = new Arrow(EntityType.ARROW, helper.getLevel());
            arrow[0].setOwner(zombie);
            Vec3 from = helper.absoluteVec(new Vec3(1.5, 1.9, 2.7));
            arrow[0].moveTo(from.x, from.y, from.z, 0f, 0f);
            arrow[0].setDeltaMovement(0, 0, -1.2); // straight at them
            helper.getLevel().addFreshEntity(arrow[0]);
        });
        helper.runAfterDelay(12, () -> {
            double past = player.getZ() - arrow[0].getZ();
            GameTestSettings.setAfterimagesChance(0);
            helper.assertTrue(past > 0.5, "the arrow is " + past + " past the user (it bounced off, or stuck in them)");
            helper.assertTrue(player.getHealth() == player.getMaxHealth(), "the arrow hurt the user");
            removePlayer(helper, player);
            helper.succeed();
        });
    }

    /**
     * What Afterimages can't dodge: an explosion (even one with an attacker), bleeding (Donut Punch's and the
     * knives'), a fall, fire, the void and another Made in Heaven's Universe Reset hit all land.
     */
    @GameTest(template = "empty_3x3x3", timeoutTicks = SPAWN_INVULNERABLE_TICKS + 20)
    public static void explosionsAndBleedingAlwaysLandThroughAfterimages(GameTestHelper helper) {
        ServerPlayer player = standUser(helper, new Vec3(1.5, 1, 1.0), 0f, ModStands.MADE_IN_HEAVEN.get());
        Zombie zombie = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, new Vec3(1.5, 1, 2.3));
        helper.runAfterDelay(SPAWN_INVULNERABLE_TICKS + 2, () -> {
            var sources = player.damageSources();
            var types = helper.getLevel().registryAccess().registryOrThrow(Registries.DAMAGE_TYPE);
            List<DamageSource> landing = List.of(
                    sources.explosion(zombie, zombie),
                    new DamageSource(types.getHolderOrThrow(ModDamageTypes.BLEEDING)),
                    new DamageSource(types.getHolderOrThrow(ModDamageTypes.KNIFE_BLEEDING)),
                    sources.fall(),
                    sources.onFire(),
                    sources.fellOutOfWorld(),
                    sources.source(ModDamageTypes.MADE_IN_HEAVEN_UNIVERSE_RESET, zombie));
            GameTestSettings.setAfterimagesChance(1); // even at 100% these land
            List<String> dodged = landing.stream().filter(source -> damageTaken(player, source, 4f) == 0f)
                    .map(DamageSource::getMsgId).toList();
            GameTestSettings.setAfterimagesChance(0);
            helper.assertTrue(dodged.isEmpty(), "dodged: " + dodged);
            removePlayer(helper, player);
            helper.succeed();
        });
    }
}
