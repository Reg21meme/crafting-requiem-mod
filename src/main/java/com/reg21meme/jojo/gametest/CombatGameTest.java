package com.reg21meme.jojo.gametest;

import com.reg21meme.jojo.CraftingRequiem;
import com.reg21meme.jojo.config.ModCommonConfig;
import com.reg21meme.jojo.entity.StandEntity;
import com.reg21meme.jojo.registry.ModDamageTypes;
import com.reg21meme.jojo.registry.ModStands;
import com.reg21meme.jojo.stand.StandCombat;
import com.reg21meme.jojo.stand.StandManager;
import com.reg21meme.jojo.stand.StandType;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.boss.EnderDragonPart;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The basic attack (left click) and Block (right click), with King Crimson. See StandCombat. */
@GameTestHolder(CraftingRequiem.MODID)
@PrefixGameTestTemplate(false)
public class CombatGameTest {

    /** A mock player with King Crimson out, at {@code pos} in the test, facing +z (yaw 0). */
    @SuppressWarnings("removal") // still the way to get a mock ServerPlayer in 1.21.1
    private static ServerPlayer standUser(GameTestHelper helper, Vec3 pos) {
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        Vec3 at = helper.absoluteVec(pos);
        player.moveTo(at.x, at.y, at.z, 0f, 0f);
        player.setYHeadRot(0f);
        StandManager.giveStand(player, ModStands.KING_CRIMSON.get());
        helper.assertTrue(StandManager.toggleSummon(player), "summon failed");
        return player;
    }

    private static void removePlayer(GameTestHelper helper, ServerPlayer player) {
        helper.getLevel().getServer().getPlayerList().remove(player);
    }

    private static double chopDamage() {
        return ModCommonConfig.KING_CRIMSON_CHOP_DAMAGE.get();
    }

    @GameTest(template = "empty_3x3x3", timeoutTicks = 40)
    public static void chopHitsWhatThePlayerAimsAt(GameTestHelper helper) {
        ServerPlayer player = standUser(helper, new Vec3(1.5, 1, 0.5));
        Villager target = helper.spawnWithNoFreeWill(EntityType.VILLAGER, new Vec3(1.5, 1, 2.5));
        StandCombat.setInput(player, false, true, false);
        helper.succeedWhen(() -> {
            helper.assertTrue(target.getHealth() == (float) (target.getMaxHealth() - chopDamage()),
                    "the chop did not deal " + chopDamage() + ": health " + target.getHealth());
            helper.assertTrue(StandCombat.state(player).comboStep() == 0, "a single click is not chop 1");
            removePlayer(helper, player);
        });
    }

    /**
     * King Crimson's chop reaches a block further than its owner's own melee attacks (a Stand fights a block in front of
     * its user; plus the config's extra).
     */
    @GameTest(template = "empty_3x3x3", timeoutTicks = 20)
    public static void chopReachIsABlockPastTheOwners(GameTestHelper helper) {
        ServerPlayer player = standUser(helper, new Vec3(1.5, 1, 0.5));
        // after a tick, so the game has applied its reach modifiers (mock players count as creative)
        helper.runAfterDelay(2, () -> {
            double reach = ModStands.KING_CRIMSON.get().basicAttack().orElseThrow().reach().applyAsDouble(player);
            double expected = player.entityInteractionRange() + ModCommonConfig.STAND_EXTRA_REACH.get()
                    + ModCommonConfig.KING_CRIMSON_CHOP_EXTRA_REACH.get();
            helper.assertTrue(reach == expected, "King Crimson reaches " + reach + ", its owner " + expected);
            removePlayer(helper, player);
            helper.succeed();
        });
    }

    /** The aimed target must be within the reach, measured from the eyes to its hitbox, like a player's attack. */
    @GameTest(template = "empty_3x3x3", timeoutTicks = 20)
    public static void targetMustBeWithinReach(GameTestHelper helper) {
        ServerPlayer player = standUser(helper, new Vec3(1.5, 1, 0.3));
        // its front (half its width before its centre) is 2.25 blocks in front of the player's eyes
        Villager target = helper.spawnWithNoFreeWill(EntityType.VILLAGER,
                new Vec3(1.5, 1, 0.3 + 2.25 + EntityType.VILLAGER.getWidth() / 2));
        helper.assertTrue(StandCombat.findTarget(player, 2.5) == target, "a target 2.25 blocks away is out of 2.5 reach");
        helper.assertTrue(StandCombat.findTarget(player, 2.0) == null, "a target 2.25 blocks away is within 2.0 reach");
        removePlayer(helper, player);
        helper.succeed();
    }

    /** The mob the client clicked gets the hit, even if the player has turned away by the time it lands. */
    @GameTest(template = "empty_3x3x3", timeoutTicks = 40)
    public static void chopHitsTheClickedTargetAfterLookingAway(GameTestHelper helper) {
        ServerPlayer player = standUser(helper, new Vec3(1.5, 1, 0.5));
        Villager target = helper.spawnWithNoFreeWill(EntityType.VILLAGER, new Vec3(1.5, 1, 2.5));
        StandCombat.setInput(player, false, true, false, target.getId());
        // the swing goes this tick or the next; the hit lands HIT_DELAY_TICKS later, with the player facing away
        helper.runAfterDelay(1, () -> {
            player.setYRot(180f);
            player.setYHeadRot(180f);
        });
        helper.succeedWhen(() -> {
            helper.assertTrue(target.getHealth() == (float) (target.getMaxHealth() - chopDamage()),
                    "the clicked target was not hit after looking away: health " + target.getHealth());
            removePlayer(helper, player);
        });
    }

    /** A clicked target may be a little beyond the reach (the client sees mobs slightly behind), but not more. */
    @GameTest(template = "empty_3x3x3", timeoutTicks = 20)
    public static void clickedTargetMustBeNearTheReach(GameTestHelper helper) {
        ServerPlayer player = standUser(helper, new Vec3(1.5, 1, 0.3));
        // its front is 2.25 blocks in front of the player's eyes
        Villager target = helper.spawnWithNoFreeWill(EntityType.VILLAGER,
                new Vec3(1.5, 1, 0.3 + 2.25 + EntityType.VILLAGER.getWidth() / 2));
        double justEnough = 2.25 - StandCombat.CLICK_SLACK + 0.1;
        helper.assertTrue(StandCombat.clickedTarget(player, target.getId(), justEnough) == target,
                "a clicked target 2.25 blocks away is not allowed with a reach of " + justEnough);
        helper.assertTrue(StandCombat.clickedTarget(player, target.getId(), justEnough - 0.2) == null,
                "a clicked target 2.25 blocks away is allowed with a reach of " + (justEnough - 0.2));
        helper.assertTrue(StandCombat.clickedTarget(player, player.getId(), 5) == null, "the player can be their own target");
        helper.assertTrue(StandCombat.clickedTarget(player, StandCombat.NO_TARGET, 5) == null, "no target gave a target");
        removePlayer(helper, player);
        helper.succeed();
    }

    @GameTest(template = "empty_3x3x3", timeoutTicks = 40)
    public static void noChopWithSomethingInTheHand(GameTestHelper helper) {
        ServerPlayer player = standUser(helper, new Vec3(1.5, 1, 0.5));
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.STICK));
        Villager target = helper.spawnWithNoFreeWill(EntityType.VILLAGER, new Vec3(1.5, 1, 2.5));
        StandCombat.setInput(player, true, true, false);
        helper.runAfterDelay(15, () -> {
            helper.assertTrue(target.getHealth() == target.getMaxHealth(), "the Stand attacked with a stick in hand");
            helper.assertTrue(StandCombat.state(player).lastAttackAt() == Long.MIN_VALUE, "the Stand swung with a stick in hand");
            removePlayer(helper, player);
            helper.succeed();
        });
    }

    /**
     * Holding left click chops every cooldown and goes through the combo (1, 2, 3, then 1 again). After
     * a pause longer than the combo window, the next click starts again at chop 1.
     */
    @GameTest(template = "empty_3x3x3", timeoutTicks = 200)
    public static void heldAttackChainsTheComboAndAPauseRestartsIt(GameTestHelper helper) {
        ServerPlayer player = standUser(helper, new Vec3(1.5, 1, 0.5));
        int cooldown = ModCommonConfig.KING_CRIMSON_CHOP_COOLDOWN.get();
        int pause = cooldown + ModCommonConfig.CHOP_COMBO_WINDOW.get() + 8;
        List<long[]> swings = new ArrayList<>(); // {game time, combo step}
        long[] releasedAt = {-1};
        StandCombat.setInput(player, true, true, false);
        helper.onEachTick(() -> {
            StandCombat.State state = StandCombat.state(player);
            long now = helper.getLevel().getGameTime();
            if (state.lastAttackAt() != Long.MIN_VALUE
                    && (swings.isEmpty() || swings.get(swings.size() - 1)[0] != state.lastAttackAt())) {
                swings.add(new long[] {state.lastAttackAt(), state.comboStep()});
                if (swings.size() == 5) {
                    StandCombat.setInput(player, false, false, false);
                    releasedAt[0] = now;
                }
            }
            if (releasedAt[0] >= 0 && now == releasedAt[0] + pause) {
                StandCombat.setInput(player, false, true, false);
            }
            if (swings.size() == 6) {
                List<Long> steps = swings.stream().map(s -> s[1]).toList();
                helper.assertTrue(steps.equals(List.of(0L, 1L, 2L, 0L, 1L, 0L)), "wrong combo steps " + steps);
                for (int i = 1; i < 5; i++) {
                    long gap = swings.get(i)[0] - swings.get(i - 1)[0];
                    helper.assertTrue(gap == cooldown, "held chops " + gap + " ticks apart, not every " + cooldown);
                }
                removePlayer(helper, player);
                helper.succeed();
            }
        });
    }

    /**
     * The third chop, the X-slash, is a finisher: kingCrimsonChopFinisherDamage on top of two chops (20, a full health
     * bar, by default), in the same rhythm as the rest (the next combo a cooldown after its swing).
     */
    @GameTest(template = "empty_3x3x3", timeoutTicks = 100)
    public static void chopComboEndsInAnXSlash(GameTestHelper helper) {
        ServerPlayer player = standUser(helper, new Vec3(1.5, 1, 0.5));
        Villager target = helper.spawnWithNoFreeWill(EntityType.VILLAGER, new Vec3(1.5, 1, 2.5));
        target.getAttribute(Attributes.MAX_HEALTH).setBaseValue(40); // a whole combo would kill a villager's 20
        target.setHealth(40f);
        StandType.BasicAttack attack = ModStands.KING_CRIMSON.get().basicAttack().orElseThrow();
        helper.assertTrue(attack.isFinisher(2) && !attack.isFinisher(1), "the X-slash isn't the finisher");
        int cooldown = ModCommonConfig.KING_CRIMSON_CHOP_COOLDOWN.get();
        double finisher = ModCommonConfig.KING_CRIMSON_CHOP_FINISHER_DAMAGE.get();
        List<long[]> swings = new ArrayList<>(); // {game time, combo step}
        StandCombat.setInput(player, true, true, false, target.getId());
        helper.onEachTick(() -> {
            StandCombat.State state = StandCombat.state(player);
            if (state.lastAttackAt() != Long.MIN_VALUE
                    && (swings.isEmpty() || swings.get(swings.size() - 1)[0] != state.lastAttackAt())) {
                swings.add(new long[] {state.lastAttackAt(), state.comboStep()});
            }
            if (swings.size() == 4) { // the X-slash has landed by the next combo's first swing
                List<Long> steps = swings.stream().map(s -> s[1]).toList();
                helper.assertTrue(steps.equals(List.of(0L, 1L, 2L, 0L)), "wrong combo steps " + steps);
                for (int i = 1; i < 4; i++) {
                    long gap = swings.get(i)[0] - swings.get(i - 1)[0];
                    helper.assertTrue(gap == cooldown, "chops " + gap + " ticks apart, not every " + cooldown);
                }
                float expected = (float) (40 - 2 * chopDamage() - finisher);
                helper.assertTrue(Math.abs(target.getHealth() - expected) < 1.0e-3,
                        "the combo left " + target.getHealth() + " health, not " + expected);
                removePlayer(helper, player);
                helper.succeed();
            }
        });
    }

    @GameTest(template = "empty_3x3x3")
    public static void blockOnlyCoversTheFrontHalf(GameTestHelper helper) {
        Villager facing = helper.spawnWithNoFreeWill(EntityType.VILLAGER, new Vec3(1.5, 1, 1.5));
        facing.setYRot(0f); // facing +z
        Vec3 at = facing.position();
        helper.assertTrue(StandCombat.isInFront(facing, at.add(0, 0, 2)), "straight ahead is not in front");
        helper.assertTrue(StandCombat.isInFront(facing, at.add(2, 5, 0.05)), "just in front of the side is not in front");
        helper.assertFalse(StandCombat.isInFront(facing, at.add(2, 0, -0.05)), "just behind the side is in front");
        helper.assertFalse(StandCombat.isInFront(facing, at.add(0, 0, -2)), "straight behind is in front");
        facing.setYRot(90f); // facing -x
        helper.assertTrue(StandCombat.isInFront(facing, at.add(-2, 0, 0)), "ahead after turning is not in front");
        helper.assertFalse(StandCombat.isInFront(facing, at.add(0, 0, 2)), "the old front is still in front after turning");
        helper.succeed();
    }

    /** Health lost to one hit of {@code amount} from {@code source}; the player is healed afterwards. */
    private static float damageTaken(ServerPlayer player, DamageSource source, float amount) {
        player.invulnerableTime = 0;
        player.setHealth(player.getMaxHealth());
        player.hurt(source, amount);
        float lost = player.getMaxHealth() - player.getHealth();
        player.setHealth(player.getMaxHealth());
        return lost;
    }

    private static DamageSource hitFrom(GameTestHelper helper, ResourceKey<DamageType> type, Vec3 position) {
        return new DamageSource(helper.getLevel().registryAccess().registryOrThrow(Registries.DAMAGE_TYPE)
                .getHolderOrThrow(type), position);
    }

    /** A newly joined player ignores damage for this many ticks (vanilla's ServerPlayer.spawnInvulnerableTime). */
    private static final int SPAWN_INVULNERABLE_TICKS = 60;

    @GameTest(template = "empty_3x3x3", timeoutTicks = SPAWN_INVULNERABLE_TICKS + 40)
    public static void blockReducesFrontHitsAndStopsStandHits(GameTestHelper helper) {
        ServerPlayer player = standUser(helper, new Vec3(1.5, 1, 1.5));
        player.setGameMode(GameType.SURVIVAL); // mock players start in creative, which takes no damage
        StandEntity stand = StandManager.getSummoned(player);
        AttributeInstance speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
        StandCombat.setInput(player, false, false, true);

        helper.runAfterDelay(SPAWN_INVULNERABLE_TICKS + 2, () -> {
            helper.assertTrue(StandCombat.isBlocking(player), "holding right click did not block");
            helper.assertTrue(stand.isBlocking(), "the Stand is not standing guard");
            double expected = speed.getBaseValue() * (1 - ModCommonConfig.BLOCK_SPEED_PENALTY.get());
            helper.assertTrue(Math.abs(speed.getValue() - expected) < 1.0e-6, "blocking speed is " + speed.getValue() + ", not " + expected);

            Vec3 front = player.position().add(0, 1, 2);
            Vec3 behind = player.position().add(0, 1, -2);
            float halved = (float) (8 * ModCommonConfig.BLOCK_DAMAGE_MULTIPLIER.get());
            float lost = damageTaken(player, hitFrom(helper, DamageTypes.MOB_ATTACK, front), 8f);
            helper.assertTrue(lost == halved, "a blocked hit from the front took " + lost + ", not " + halved);
            lost = damageTaken(player, hitFrom(helper, ModDamageTypes.KING_CRIMSON_CHOP, front), 8f);
            helper.assertTrue(lost == 0f, "a blocked Stand attack from the front took " + lost);
            lost = damageTaken(player, hitFrom(helper, DamageTypes.MOB_ATTACK, behind), 8f);
            helper.assertTrue(lost == 8f, "a hit from behind took " + lost + ", not the full 8");
            lost = damageTaken(player, hitFrom(helper, ModDamageTypes.KING_CRIMSON_CHOP, behind), 8f);
            helper.assertTrue(lost == 8f, "a Stand attack from behind took " + lost + ", not the full 8");
            lost = damageTaken(player, player.damageSources().fall(), 4f);
            helper.assertTrue(lost == 4f, "fall damage was blocked: took " + lost);

            StandCombat.setInput(player, false, false, false);
            helper.runAfterDelay(2, () -> {
                helper.assertFalse(StandCombat.isBlocking(player), "still blocking after letting go");
                helper.assertFalse(stand.isBlocking(), "the Stand still stands guard after letting go");
                helper.assertTrue(speed.getValue() == speed.getBaseValue(), "the block slow stayed: " + speed.getValue());
                removePlayer(helper, player);
                helper.succeed();
            });
        });
    }

    /**
     * A Stand's hit comes from where its user stands, not from the Stand: a blocker facing the user guards against it
     * even when the user is so close that their Stand is out past the blocker (the Stand's own spot is behind them).
     */
    @GameTest(template = "empty_3x3x3", timeoutTicks = SPAWN_INVULNERABLE_TICKS + 40)
    public static void standHitsComeFromTheirUser(GameTestHelper helper) {
        ServerPlayer attacker = standUser(helper, new Vec3(1.5, 1, 0.9)); // facing +z
        ServerPlayer blocker = standUser(helper, new Vec3(1.5, 1, 1.6));
        blocker.setYRot(180f); // facing the attacker (-z)
        blocker.setYHeadRot(180f);
        blocker.setGameMode(GameType.SURVIVAL); // mock players start in creative, which takes no damage
        StandCombat.setInput(blocker, false, false, true);

        helper.runAfterDelay(SPAWN_INVULNERABLE_TICKS + 2, () -> {
            helper.assertTrue(StandCombat.isBlocking(blocker), "holding right click did not block");
            StandEntity stand = StandManager.getSummoned(attacker);
            DamageSource source = StandCombat.standDamage(attacker, stand, ModDamageTypes.KING_CRIMSON_CHOP);
            helper.assertTrue(attacker.position().equals(source.getSourcePosition()),
                    "a Stand hit comes from " + source.getSourcePosition() + ", not its user at " + attacker.position());
            helper.assertTrue(source.getEntity() == attacker && source.getDirectEntity() == stand,
                    "the Stand should strike and its user be the attacker");
            stand.setPos(blocker.getX(), blocker.getY(), blocker.getZ() + 0.8); // out past the blocker
            float lost = damageTaken(blocker, source, 5f);
            helper.assertTrue(lost == 0f, "a Stand hit from a user right in front got past the guard: took " + lost);
            removePlayer(helper, attacker);
            removePlayer(helper, blocker);
            helper.succeed();
        });
    }

    /** The Ender Dragon can't be aimed at itself, but its parts can, and a hit on a part hurts the dragon. */
    @GameTest(template = "empty_3x3x3")
    public static void theDragonIsHitThroughItsParts(GameTestHelper helper) {
        ServerPlayer player = standUser(helper, new Vec3(1.5, 1, 1.5));
        // never added to the world: it would fly off and wreck the tests around this one
        EnderDragon dragon = EntityType.ENDER_DRAGON.create(helper.getLevel());
        helper.assertFalse(StandCombat.canBeHit(dragon), "the dragon itself can be aimed at (vanilla says it can't)");
        EnderDragonPart part = dragon.getSubEntities()[1]; // its neck: a part other than the head
        helper.assertTrue(StandCombat.canBeHit(part), "a part of the dragon can't be hit");
        helper.assertTrue(StandCombat.livingTarget(part) == dragon, "a hit on a part doesn't count as one on the dragon");
        float before = dragon.getHealth();
        part.hurt(StandCombat.standDamage(player, StandManager.getSummoned(player), ModDamageTypes.KING_CRIMSON_CHOP), 8f);
        helper.assertTrue(dragon.getHealth() < before, "hitting a part didn't hurt the dragon");
        dragon.discard();
        removePlayer(helper, player);
        helper.succeed();
    }
}
