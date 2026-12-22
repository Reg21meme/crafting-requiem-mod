package com.reg21meme.jojo.gametest;

import com.reg21meme.jojo.CraftingRequiem;
import com.reg21meme.jojo.config.ModCommonConfig;
import com.reg21meme.jojo.entity.StandEntity;
import com.reg21meme.jojo.registry.ModStands;
import com.reg21meme.jojo.stand.AbilityInput;
import com.reg21meme.jojo.stand.AbilitySlot;
import com.reg21meme.jojo.stand.StandAbilities;
import com.reg21meme.jojo.stand.StandManager;
import com.reg21meme.jojo.stand.kingcrimson.Epitaph;
import com.reg21meme.jojo.stand.kingcrimson.EpitaphGaze;
import com.reg21meme.jojo.stand.kingcrimson.EpitaphGaze.Look;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.AreaEffectCloud;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * King Crimson's Epitaph (C). In a batch of its own: the dodges move players and arrows fly on past them, so
 * nothing from the other tests should be nearby.
 */
@GameTestHolder(CraftingRequiem.MODID)
@PrefixGameTestTemplate(false)
public class EpitaphGameTest {
    private static final String BATCH = "epitaph";
    /** A newly joined player ignores damage for this many ticks (vanilla's ServerPlayer.spawnInvulnerableTime). */
    private static final int SPAWN_INVULNERABLE_TICKS = 60;
    private static final AbilitySlot SLOT = AbilitySlot.ABILITY_3;

    /** A mock survival player with King Crimson out, at {@code pos} in the test, facing {@code yaw}. */
    @SuppressWarnings("removal") // still the way to get a mock ServerPlayer in 1.21.1
    private static ServerPlayer standUser(GameTestHelper helper, Vec3 pos, float yaw) {
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        Vec3 at = helper.absoluteVec(pos);
        player.moveTo(at.x, at.y, at.z, yaw, 0f);
        player.setYHeadRot(yaw);
        player.setGameMode(GameType.SURVIVAL); // mock players start in creative, which takes no damage
        StandManager.giveStand(player, ModStands.KING_CRIMSON.get());
        helper.assertTrue(StandManager.toggleSummon(player), "summon failed");
        return player;
    }

    private static void removePlayer(GameTestHelper helper, ServerPlayer player) {
        helper.getLevel().getServer().getPlayerList().remove(player);
    }

    private static void open(GameTestHelper helper, ServerPlayer player) {
        helper.assertTrue(StandAbilities.use(player, SLOT, AbilityInput.NONE) == StandAbilities.Result.USED, "Epitaph was not used");
        helper.assertTrue(Epitaph.isOpen(player), "Epitaph did not open");
        StandEntity stand = StandManager.getSummoned(player);
        helper.assertTrue(stand != null && stand.isEpitaphOpen(), "the Stand does not show Epitaph open");
        helper.assertFalse(stand.isAttacking(), "Epitaph's move sent the Stand out in front (it plays where it floats)");
    }

    /** Health lost to one hit; the hurt cooldown is cleared first and the player healed afterwards. */
    private static float damageTaken(ServerPlayer player, DamageSource source, float amount) {
        player.invulnerableTime = 0;
        player.setHealth(player.getMaxHealth());
        player.hurt(source, amount);
        float lost = player.getMaxHealth() - player.getHealth();
        player.setHealth(player.getMaxHealth());
        return lost;
    }

    /** Whoever was dodged has the configured Slowness. */
    private static void assertSlowed(GameTestHelper helper, LivingEntity attacker) {
        MobEffectInstance slow = attacker.getEffect(MobEffects.MOVEMENT_SLOWDOWN);
        helper.assertTrue(slow != null, "the dodged attacker was not slowed");
        int level = ModCommonConfig.EPITAPH_SLOWNESS_LEVEL.get();
        int ticks = ModCommonConfig.EPITAPH_SLOWNESS_TICKS.get();
        helper.assertTrue(slow.getAmplifier() == level - 1 && Math.abs(slow.getDuration() - ticks) <= 1,
                "the attacker has Slowness " + (slow.getAmplifier() + 1) + " for " + slow.getDuration()
                        + " ticks, not " + level + " for " + ticks);
    }

    private static void assertCooldownFromNow(GameTestHelper helper, ServerPlayer player) {
        long readyAt = StandManager.data(player).cooldownReadyAt(SLOT);
        long expected = helper.getLevel().getGameTime() + ModCommonConfig.EPITAPH_COOLDOWN.get();
        helper.assertTrue(readyAt == expected, "the cooldown is ready at " + readyAt + ", not " + expected + " (from the close)");
    }

    /**
     * The first hit from a mob is cancelled and the user lands behind it, facing its back; that uses the window up,
     * so the next hit from someone else lands (the dodged mob is dazed: {@link #theDodgedAttackerIsDazed}).
     */
    @GameTest(template = "empty_3x3x3", batch = BATCH, timeoutTicks = SPAWN_INVULNERABLE_TICKS + 20)
    public static void dodgesAHitToBehindTheAttacker(GameTestHelper helper) {
        ServerPlayer player = standUser(helper, new Vec3(1.5, 1, 0.3), 0f);
        // the spot behind it (1.2 further on) must fit inside the test's barrier walls
        Villager attacker = helper.spawnWithNoFreeWill(EntityType.VILLAGER, new Vec3(1.5, 1, 1.2));
        Villager other = helper.spawnWithNoFreeWill(EntityType.VILLAGER, new Vec3(0.5, 0, 0.5));
        attacker.setYRot(180f); // facing the player (-z)
        attacker.setYHeadRot(180f);
        helper.runAfterDelay(SPAWN_INVULNERABLE_TICKS + 2, () -> {
            attacker.setYRot(180f);
            attacker.setYHeadRot(180f);
            open(helper, player);
            float lost = damageTaken(player, player.damageSources().mobAttack(attacker), 4f);
            helper.assertTrue(lost == 0f, "the dodged hit took " + lost);
            helper.assertFalse(Epitaph.isOpen(player), "the window stayed open after a dodge");
            assertCooldownFromNow(helper, player);

            double gap = attacker.getBbWidth() / 2 + player.getBbWidth() / 2 + ModCommonConfig.EPITAPH_BEHIND_GAP.get();
            Vec3 behind = attacker.position().add(0, 0, gap);
            helper.assertTrue(player.position().distanceTo(behind) < 1.0e-3,
                    "the player is at " + player.position() + ", not behind the attacker at " + behind);
            helper.assertTrue(Math.abs(Mth.wrapDegrees(player.getYRot() - 180f)) < 1f,
                    "the player is not facing the attacker's back: yaw " + player.getYRot());
            assertSlowed(helper, attacker);

            lost = damageTaken(player, player.damageSources().mobAttack(other), 4f);
            helper.assertTrue(lost == 4f, "the next hit took " + lost + ", not 4: one dodge per press");
            removePlayer(helper, player);
            helper.succeed();
        });
    }

    /**
     * After the dodge the attacker is dazed for {@code epitaphDazeTicks}: its hits do nothing, and as a mob it drops
     * the user as its target and can't pick them again. Afterwards both work again.
     */
    @GameTest(template = "empty_3x3x3", batch = BATCH, timeoutTicks = SPAWN_INVULNERABLE_TICKS + 80)
    public static void theDodgedAttackerIsDazed(GameTestHelper helper) {
        ServerPlayer player = standUser(helper, new Vec3(1.5, 1, 0.3), 0f);
        Husk attacker = helper.spawnWithNoFreeWill(EntityType.HUSK, new Vec3(1.5, 1, 1.2)); // husks don't burn
        int dodgeAt = SPAWN_INVULNERABLE_TICKS + 2;
        int daze = ModCommonConfig.EPITAPH_DAZE_TICKS.get();
        helper.assertTrue(daze > 4, "the test needs a daze of more than 4 ticks");
        helper.runAfterDelay(dodgeAt, () -> {
            attacker.setYRot(180f);
            attacker.setYHeadRot(180f);
            attacker.setTarget(player);
            helper.assertTrue(attacker.getTarget() == player, "the husk did not target the player");
            open(helper, player);
            float lost = damageTaken(player, player.damageSources().mobAttack(attacker), 4f);
            helper.assertTrue(lost == 0f, "the hit was not dodged: took " + lost);
            helper.assertTrue(Epitaph.isDazed(attacker, player), "the dodged husk is not dazed");
            helper.assertTrue(attacker.getTarget() == null, "the dodged husk still targets the player");
            attacker.setTarget(player);
            helper.assertTrue(attacker.getTarget() == null, "the dazed husk picked the player as its target again");
            lost = damageTaken(player, player.damageSources().mobAttack(attacker), 4f);
            helper.assertTrue(lost == 0f, "the dazed husk's hit took " + lost);
        });
        helper.runAfterDelay(dodgeAt + daze - 2, () -> {
            float lost = damageTaken(player, player.damageSources().mobAttack(attacker), 4f);
            helper.assertTrue(lost == 0f, "the husk's hit took " + lost + " before the daze was over");
        });
        helper.runAfterDelay(dodgeAt + daze + 2, () -> {
            helper.assertFalse(Epitaph.isDazed(attacker, player), "the husk is still dazed");
            float lost = damageTaken(player, player.damageSources().mobAttack(attacker), 4f);
            helper.assertTrue(lost == 4f, "the husk's hit took " + lost + ", not 4, after the daze");
            attacker.setTarget(player);
            helper.assertTrue(attacker.getTarget() == player, "the husk can't target the player after the daze");
            removePlayer(helper, player);
            helper.succeed();
        });
    }

    /**
     * An arrow: the user sidesteps it, untouched, and it flies on past them; whoever shot it is slowed. The test's
     * barrier walls leave room for a 1-block step either way, so the step stops there (the full distance is checked
     * by the Time Skip tests, whose path check the sidestep uses).
     */
    @GameTest(template = "empty_3x3x3", batch = BATCH, timeoutTicks = SPAWN_INVULNERABLE_TICKS + 40)
    public static void sidestepsAnArrow(GameTestHelper helper) {
        ServerPlayer player = standUser(helper, new Vec3(1.5, 1, 2.2), 180f);
        Villager shooter = helper.spawnWithNoFreeWill(EntityType.VILLAGER, new Vec3(0.5, 0, 0.5)); // out of the arrow's way
        helper.runAfterDelay(SPAWN_INVULNERABLE_TICKS + 2, () -> {
            open(helper, player);
            Vec3 start = player.position();
            Arrow arrow = new Arrow(EntityType.ARROW, helper.getLevel());
            arrow.setPos(start.x, start.y + 1.2, start.z - 1.8); // inside the walls, flying at the player
            arrow.shoot(0, 0, 1, 1.0f, 0f);
            arrow.setBaseDamage(4);
            arrow.setOwner(shooter);
            arrow.pickup = Arrow.Pickup.DISALLOWED;
            helper.getLevel().addFreshEntity(arrow);
            helper.succeedWhen(() -> {
                helper.assertFalse(Epitaph.isOpen(player), "the arrow was not dodged yet");
                helper.assertTrue(player.getHealth() == player.getMaxHealth(), "the arrow hurt the player: " + player.getHealth());
                Vec3 moved = player.position().subtract(start);
                helper.assertTrue(Math.abs(moved.x) >= 0.75 && Math.abs(moved.z) < 1.0e-3 && moved.y == 0,
                        "the sidestep was " + moved + ", not sideways across the arrow's path");
                helper.assertTrue(arrow.getZ() > start.z + 0.3, "the arrow did not fly on past the player");
                MobEffectInstance slow = shooter.getEffect(MobEffects.MOVEMENT_SLOWDOWN);
                helper.assertTrue(slow != null && slow.getAmplifier() == ModCommonConfig.EPITAPH_SLOWNESS_LEVEL.get() - 1,
                        "whoever shot the arrow was not slowed");
                arrow.discard();
                removePlayer(helper, player);
            });
        });
    }

    /** Explosions and damage with no attacker (falling) aren't dodged and don't use the window up; C closes it. */
    @GameTest(template = "empty_3x3x3", batch = BATCH, timeoutTicks = SPAWN_INVULNERABLE_TICKS + 20)
    public static void explosionsAndFallsAreNotDodgedAndCClosesIt(GameTestHelper helper) {
        ServerPlayer player = standUser(helper, new Vec3(1.5, 1, 1.5), 0f);
        helper.runAfterDelay(SPAWN_INVULNERABLE_TICKS + 2, () -> {
            open(helper, player);
            Vec3 start = player.position();
            float lost = damageTaken(player, player.damageSources().fall(), 3f);
            helper.assertTrue(lost == 3f, "fall damage was dodged: took " + lost);
            lost = damageTaken(player, player.damageSources().explosion(null, null), 4f);
            helper.assertTrue(lost > 0f, "an explosion was dodged");
            helper.assertTrue(player.position().equals(start), "the player moved without a dodge");
            helper.assertTrue(Epitaph.isOpen(player), "the window closed without a dodge");
            helper.assertTrue(StandAbilities.activeToggle(player).isEmpty(), "Epitaph refuses the other abilities while open");

            helper.assertTrue(StandAbilities.use(player, SLOT, AbilityInput.NONE) == StandAbilities.Result.STOPPED,
                    "pressing C again did not close Epitaph");
            helper.assertFalse(Epitaph.isOpen(player), "Epitaph is still open after C");
            helper.assertFalse(StandManager.getSummoned(player).isEpitaphOpen(), "the Stand still shows Epitaph open");
            assertCooldownFromNow(helper, player);
            removePlayer(helper, player);
            helper.succeed();
        });
    }

    /**
     * Epitaph's eyes (on the screen and on the forehead): a glare, then up-left, up-right, down-right and
     * down-left, each exactly twice, never the same way twice in a row, spread evenly over the window, gliding from
     * each to the next, then the glare again at the end (they start and end looking at the centre); the same seed
     * always gives the same order, and different seeds different ones. After an early close they go back to the
     * centre from wherever they were.
     */
    @GameTest(template = "empty_3x3x3", batch = BATCH)
    public static void eyesLookEachWayTwiceWithoutRepeats(GameTestHelper helper) {
        int window = ModCommonConfig.EPITAPH_WINDOW.get();
        Set<List<Look>> orders = new HashSet<>();
        for (int seed = 1; seed <= 500; seed++) {
            List<Look> order = EpitaphGaze.order(seed);
            orders.add(order);
            helper.assertTrue(order.equals(EpitaphGaze.order(seed)), "seed " + seed + " gave two orders");
            for (Look way : new Look[] {Look.UP_LEFT, Look.UP_RIGHT, Look.DOWN_RIGHT, Look.DOWN_LEFT}) {
                long times = order.stream().filter(look -> look == way).count();
                helper.assertTrue(times == 2, "seed " + seed + " looks " + way + " " + times + " times: " + order);
            }
            for (int i = 1; i < order.size(); i++) {
                helper.assertTrue(order.get(i) != order.get(i - 1), "seed " + seed + " looks the same way twice in a row: " + order);
            }
            // tick by tick through the window: the glare, then each look in turn, each for the same time (give or take a tick)
            List<Look> seen = new ArrayList<>();
            List<Integer> lasted = new ArrayList<>();
            for (int tick = 0; tick < window; tick++) {
                Look look = EpitaphGaze.at(seed, tick, window);
                if (seen.isEmpty() || seen.get(seen.size() - 1) != look) {
                    seen.add(look);
                    lasted.add(0);
                }
                lasted.set(lasted.size() - 1, lasted.get(lasted.size() - 1) + 1);
            }
            List<Look> expected = new ArrayList<>(order);
            expected.add(0, Look.GLARE);
            expected.add(Look.GLARE);
            helper.assertTrue(seen.equals(expected), "seed " + seed + " looked " + seen + ", not " + expected);
            helper.assertTrue(lasted.get(0) == EpitaphGaze.GLARE_TICKS, "the glare lasted " + lasted.get(0) + " ticks");
            int last = lasted.get(lasted.size() - 1);
            helper.assertTrue(Math.abs(last - EpitaphGaze.GLARE_TICKS) <= 1, "the closing glare lasted " + last + " ticks");
            double each = EpitaphGaze.lookTicks(window);
            helper.assertTrue(Math.abs(each - (window - 2 * EpitaphGaze.GLARE_TICKS) / (double) order.size()) < 1.0e-9,
                    "the looks don't share the time between the two glares: " + each);
            for (int i = 1; i < lasted.size() - 1; i++) {
                helper.assertTrue(Math.abs(lasted.get(i) - each) <= 1, "seed " + seed + "'s looks last " + lasted + " ticks");
            }
            // the end: from the last look back to the centre, gliding like the other moves, and still there after
            double closing = EpitaphGaze.GLARE_TICKS + order.size() * each;
            EpitaphGaze.Gaze going = EpitaphGaze.gaze(seed, closing + 0.001, window);
            helper.assertTrue(going.from() == order.get(order.size() - 1) && going.to() == Look.GLARE && going.progress() < 0.01f,
                    "the closing glare does not start from the last look: " + going);
            EpitaphGaze.Gaze ended = EpitaphGaze.gaze(seed, window + 50, window);
            helper.assertTrue(ended.to() == Look.GLARE && ended.progress() == 1f, "after the window the eyes are not centred: " + ended);
            // closed early halfway through a move: from there, back to the centre
            EpitaphGaze.Gaze moving = EpitaphGaze.gaze(seed, EpitaphGaze.GLARE_TICKS + each + EpitaphGaze.MOVE_TICKS / 2.0, window);
            float glareX = 0f;
            float midX = moving.lerp(look -> look.x);
            helper.assertTrue(Math.abs(moving.goingBack(0).lerp(look -> look.x) - midX) < 1.0e-6,
                    "going back did not start from where the eyes were");
            helper.assertTrue(Math.abs(moving.goingBack(1).lerp(look -> look.x) - glareX) < 1.0e-6
                            && moving.goingBack(1).lerp(look -> look.y) == 0f,
                    "going back did not end at the centre");
            // each look starts with the eyes gliding over from the one before (eased), then holding still
            for (int i = 0; i < order.size(); i++) {
                double start = EpitaphGaze.GLARE_TICKS + i * each;
                Look before = i == 0 ? Look.GLARE : order.get(i - 1);
                EpitaphGaze.Gaze leaving = EpitaphGaze.gaze(seed, start + 0.001, window);
                EpitaphGaze.Gaze halfway = EpitaphGaze.gaze(seed, start + EpitaphGaze.MOVE_TICKS / 2.0, window);
                EpitaphGaze.Gaze arrived = EpitaphGaze.gaze(seed, start + EpitaphGaze.MOVE_TICKS, window);
                helper.assertTrue(leaving.from() == before && leaving.to() == order.get(i) && leaving.progress() < 0.01f,
                        "look " + i + " of seed " + seed + " does not start from " + before + ": " + leaving);
                helper.assertTrue(Math.abs(halfway.progress() - 0.5f) < 0.01f, "halfway through a move: " + halfway);
                helper.assertTrue(arrived.progress() == 1f && arrived.to() == order.get(i), "a move did not end: " + arrived);
            }
        }
        helper.assertTrue(orders.size() > 100, "only " + orders.size() + " different orders from 500 seeds");
        helper.succeed();
    }

    /** The window runs out on its own (shortened here), and the cooldown starts then. */
    @GameTest(template = "empty_3x3x3", batch = BATCH, timeoutTicks = 40)
    public static void theWindowRunsOut(GameTestHelper helper) {
        ServerPlayer player = standUser(helper, new Vec3(1.5, 1, 1.5), 0f);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.STICK)); // abilities work whatever is in the hand
        int window = ModCommonConfig.EPITAPH_WINDOW.get();
        ModCommonConfig.EPITAPH_WINDOW.set(10);
        try {
            open(helper, player);
        } finally {
            ModCommonConfig.EPITAPH_WINDOW.set(window);
        }
        long openedAt = helper.getLevel().getGameTime();
        helper.runAfterDelay(8, () -> helper.assertTrue(Epitaph.isOpen(player), "the window closed early"));
        helper.runAfterDelay(13, () -> {
            helper.assertFalse(Epitaph.isOpen(player), "the window did not run out");
            long readyAt = StandManager.data(player).cooldownReadyAt(SLOT);
            long expected = openedAt + 10 + ModCommonConfig.EPITAPH_COOLDOWN.get();
            helper.assertTrue(readyAt == expected, "the cooldown is ready at " + readyAt + ", not " + expected);
            removePlayer(helper, player);
            helper.succeed();
        });
    }

    /**
     * The user's own arrow isn't dodged (and doesn't use the window up). A hit that comes through something else (a
     * lingering potion's cloud: its thrower is the attacker) is sidestepped, not dodged to behind whoever threw it;
     * the thrower is still slowed.
     */
    @GameTest(template = "empty_3x3x3", batch = BATCH, timeoutTicks = SPAWN_INVULNERABLE_TICKS + 20)
    public static void ownArrowsAreNotDodgedAndCloudsAreSidestepped(GameTestHelper helper) {
        ServerPlayer player = standUser(helper, new Vec3(1.5, 1, 1.5), 0f);
        Villager thrower = helper.spawnWithNoFreeWill(EntityType.VILLAGER, new Vec3(0.5, 0, 0.5));
        helper.runAfterDelay(SPAWN_INVULNERABLE_TICKS + 2, () -> {
            open(helper, player);
            Vec3 start = player.position();
            Arrow own = new Arrow(EntityType.ARROW, helper.getLevel());
            own.setOwner(player);
            float lost = damageTaken(player, player.damageSources().arrow(own, player), 3f);
            helper.assertTrue(lost == 3f, "the user's own arrow was dodged: took " + lost);
            helper.assertTrue(Epitaph.isOpen(player) && player.position().equals(start), "the user's own arrow used the window up");

            // a cloud just north of the user (-z); its thrower stands in the corner
            AreaEffectCloud cloud = new AreaEffectCloud(helper.getLevel(), start.x, start.y, start.z - 1.0);
            lost = damageTaken(player, player.damageSources().indirectMagic(cloud, thrower), 4f);
            helper.assertTrue(lost == 0f, "the cloud's hit was not dodged: took " + lost);
            helper.assertFalse(Epitaph.isOpen(player), "the window stayed open after a dodge");
            Vec3 moved = player.position().subtract(start);
            helper.assertTrue(Math.abs(moved.x) >= 0.75 && Math.abs(moved.z) < 1.0e-3,
                    "the dodge was " + moved + ", not a step sideways out of the cloud's way");
            assertSlowed(helper, thrower);
            removePlayer(helper, player);
            helper.succeed();
        });
    }
}
