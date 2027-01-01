package com.reg21meme.jojo.gametest;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.reg21meme.jojo.CraftingRequiem;
import com.reg21meme.jojo.config.ModCommonConfig;
import com.reg21meme.jojo.entity.StandEntity;
import com.reg21meme.jojo.registry.ModStands;
import com.reg21meme.jojo.stand.StandAbility;
import com.reg21meme.jojo.stand.StandManager;
import com.reg21meme.jojo.stand.StandType;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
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

    /**
     * Summoning plays "summon" then loops "idle"; putting away plays "unsummon"; blocking loops "block"
     * (see StandEntity). Every step of a basic attack combo has its own one-shot animation that fits in
     * {@link StandEntity#ATTACK_TICKS}.
     */
    @GameTest(template = "empty_3x3x3")
    public static void everyStandHasItsAnimations(GameTestHelper helper) {
        for (StandType type : ModStands.REGISTRY) {
            String name = BuiltInRegistries.ENTITY_TYPE.getKey(type.entityType()).getPath();
            String file = "/assets/" + CraftingRequiem.MODID + "/animations/entity/" + name + ".animation.json";
            try (InputStream in = CraftingRequiem.class.getResourceAsStream(file)) {
                helper.assertTrue(in != null, "missing animation file " + file);
                JsonObject animations = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8))
                        .getAsJsonObject().getAsJsonObject("animations");
                for (String animation : new String[] {"summon", "idle", "unsummon", "block"}) {
                    String key = "animation." + name + "." + animation;
                    helper.assertTrue(animations.has(key), file + " has no " + key);
                }
                type.greeting().ifPresent(greeting -> helper.assertTrue(animations.has("animation." + name + "." + greeting),
                        file + " has no animation." + name + "." + greeting + " (its greeting after the summon)"));
                for (String animation : type.basicAttack().map(StandType.BasicAttack::comboAnimations).orElse(List.of())) {
                    String key = "animation." + name + "." + animation;
                    helper.assertTrue(animations.has(key), file + " has no " + key);
                    double length = animations.getAsJsonObject(key).get("animation_length").getAsDouble();
                    helper.assertTrue(length <= StandEntity.ATTACK_TICKS / 20.0,
                            key + " is " + length + "s, longer than the attack (" + StandEntity.ATTACK_TICKS + " ticks)");
                }
                for (StandAbility ability : type.abilities().values()) {
                    if (ability.animation() == null) {
                        continue;
                    }
                    String key = "animation." + name + "." + ability.animation();
                    helper.assertTrue(animations.has(key), file + " has no " + key + " (for " + ability.name() + ")");
                    double length = animations.getAsJsonObject(key).get("animation_length").getAsDouble();
                    helper.assertTrue(length <= StandEntity.ATTACK_HOLD_TICKS / 20.0,
                            key + " is " + length + "s, longer than the Stand stays out (" + StandEntity.ATTACK_HOLD_TICKS + " ticks)");
                }
            } catch (IOException e) {
                helper.fail("could not read " + file + ": " + e);
            }
        }
        helper.succeed();
    }

    /** S-tier Stands glow (StandGlowLayer), so each needs a glow map beside its texture; others don't. */
    @GameTest(template = "empty_3x3x3")
    public static void everyGlowingStandHasAGlowMap(GameTestHelper helper) {
        for (StandType type : ModStands.REGISTRY) {
            String name = BuiltInRegistries.ENTITY_TYPE.getKey(type.entityType()).getPath();
            String file = "/assets/" + CraftingRequiem.MODID + "/textures/entity/" + name + "_glowmask.png";
            try (InputStream in = CraftingRequiem.class.getResourceAsStream(file)) {
                helper.assertTrue((in != null) == type.tier().glows(), type.tier().glows()
                        ? name + " is " + type.tier() + "-tier, so it glows, but has no " + file
                        : name + " is " + type.tier() + "-tier and doesn't glow, but has " + file);
            } catch (IOException e) {
                helper.fail("could not read " + file + ": " + e);
            }
        }
        helper.succeed();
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

    /** G does nothing for a moment after it summons or puts away the Stand, so it can't be spammed. */
    @GameTest(template = "empty_3x3x3", timeoutTicks = 100)
    public static void theSummonKeyCantBeSpammed(GameTestHelper helper) {
        ServerPlayer player = playerInTest(helper);
        StandManager.giveStand(player, ModStands.MADE_IN_HEAVEN.get());
        int wait = ModCommonConfig.STAND_SUMMON_KEY_COOLDOWN_TICKS.get();
        helper.assertTrue(wait > 0, "the summon key has no cooldown");

        helper.assertTrue(StandManager.pressSummonKey(player), "G didn't summon");
        StandEntity stand = StandManager.getSummoned(player);
        helper.assertTrue(stand != null, "no Stand entity after summoning");
        helper.assertFalse(StandManager.pressSummonKey(player), "G worked again straight away");
        helper.assertFalse(stand.isRetracting(), "a refused G put the Stand away");

        helper.runAfterDelay(wait - 1, () -> {
            helper.assertFalse(StandManager.pressSummonKey(player), "G worked again a tick early");
            helper.assertFalse(stand.isRetracting(), "a refused G put the Stand away");
            helper.runAfterDelay(1, () -> {
                helper.assertTrue(StandManager.pressSummonKey(player), "G didn't work after its cooldown");
                helper.assertTrue(stand.isRetracting(), "G didn't put the Stand away");
                helper.assertFalse(StandManager.pressSummonKey(player), "G worked again straight after putting it away");
                helper.assertTrue(StandManager.getSummoned(player) == stand, "a refused G brought a new Stand out");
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
