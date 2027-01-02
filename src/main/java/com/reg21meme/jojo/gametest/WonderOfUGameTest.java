package com.reg21meme.jojo.gametest;

import com.reg21meme.jojo.CraftingRequiem;
import com.reg21meme.jojo.config.ModCommonConfig;
import com.reg21meme.jojo.registry.ModDamageTypes;
import com.reg21meme.jojo.registry.ModStands;
import com.reg21meme.jojo.stand.StandCombat;
import com.reg21meme.jojo.stand.StandManager;
import com.reg21meme.jojo.stand.StandType;
import com.reg21meme.jojo.stand.wonderofu.CaneStrikes;
import java.util.List;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Wonder of U: Cane Strikes (left click) and its greeting after the summon. */
@GameTestHolder(CraftingRequiem.MODID)
@PrefixGameTestTemplate(false)
public class WonderOfUGameTest {

    @SuppressWarnings("removal") // still the way to get a mock ServerPlayer in 1.21.1
    private static ServerPlayer standUser(GameTestHelper helper) {
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        Vec3 at = helper.absoluteVec(new Vec3(1.5, 1, 0.5));
        player.moveTo(at.x, at.y, at.z, 0f, 0f); // facing +z
        player.setYHeadRot(0f);
        StandManager.giveStand(player, ModStands.WONDER_OF_U.get());
        helper.assertTrue(StandManager.toggleSummon(player), "summon failed");
        return player;
    }

    private static void removePlayer(GameTestHelper helper, ServerPlayer player) {
        helper.getLevel().getServer().getPlayerList().remove(player);
    }

    /** Wonder of U's basic attack is Cane Strikes: three blows, the last a finisher, reaching half a block past any Stand's (the cane). */
    @GameTest(template = "empty_3x3x3")
    public static void wonderOfUHasCaneStrikes(GameTestHelper helper) {
        StandType type = ModStands.WONDER_OF_U.get();
        StandType.BasicAttack attack = type.basicAttack().orElse(null);
        helper.assertTrue(attack != null, "Wonder of U has no basic attack");
        helper.assertTrue(attack.comboAnimations().equals(CaneStrikes.ANIMATIONS), "wrong blows " + attack.comboAnimations());
        helper.assertTrue(attack.isFinisher(2) && !attack.isFinisher(1), "the third blow isn't the finisher");
        helper.assertTrue(attack.damageType(0) == ModDamageTypes.WONDER_OF_U_CANE
                && attack.damageType(2) == ModDamageTypes.WONDER_OF_U_CANE, "the blows aren't wonder_of_u_cane");
        helper.assertTrue(type.greeting().orElse("").equals("greet"), "Wonder of U doesn't greet after its summon");
        ServerPlayer player = standUser(helper);
        double reach = attack.reach().applyAsDouble(player);
        double expected = StandCombat.standReach(player) + ModCommonConfig.WONDER_OF_U_CANE_EXTRA_REACH.get();
        helper.assertTrue(Math.abs(reach - expected) < 1.0e-6,
                "the cane reaches " + reach + ", not " + expected + " (a Stand's " + StandCombat.standReach(player) + " + its extra)");
        helper.assertTrue(Math.abs(ModCommonConfig.WONDER_OF_U_CANE_EXTRA_REACH.getDefault() - 0.5) < 1.0e-6,
                "the cane's extra reach isn't half a block by default (4.5 in all)");
        removePlayer(helper, player);
        helper.succeed();
    }

    /**
     * Holding left click: blows 0, 1 and 2, wonderOfUCaneCooldownTicks apart, the third (the finisher) dealing its own
     * damage; the next combo starts at blow 0 wonderOfUCaneRestTicks after the finisher's hit lands.
     */
    @GameTest(template = "empty_3x3x3", timeoutTicks = 100)
    public static void caneStrikesComboEndsInAFinisher(GameTestHelper helper) {
        ServerPlayer player = standUser(helper);
        Villager target = helper.spawnWithNoFreeWill(EntityType.VILLAGER, new Vec3(1.5, 1, 1.9));
        int cooldown = ModCommonConfig.WONDER_OF_U_CANE_COOLDOWN.get();
        int rest = CaneStrikes.FINISHER_HIT_DELAY_TICKS + ModCommonConfig.WONDER_OF_U_CANE_REST.get();
        double blow = ModCommonConfig.WONDER_OF_U_CANE_DAMAGE.get();
        double finisher = ModCommonConfig.WONDER_OF_U_CANE_FINISHER_DAMAGE.get();
        List<long[]> swings = new java.util.ArrayList<>(); // {game time, combo step}
        // held down, aimed at the villager (as the client reports it)
        StandCombat.setInput(player, true, true, false, target.getId());
        helper.onEachTick(() -> {
            StandCombat.State state = StandCombat.state(player);
            if (state.lastAttackAt() != Long.MIN_VALUE
                    && (swings.isEmpty() || swings.get(swings.size() - 1)[0] != state.lastAttackAt())) {
                swings.add(new long[] {state.lastAttackAt(), state.comboStep()});
            }
            if (swings.size() == 4) {
                List<Long> steps = swings.stream().map(s -> s[1]).toList();
                helper.assertTrue(steps.equals(List.of(0L, 1L, 2L, 0L)), "wrong combo steps " + steps);
                for (int i = 1; i < 3; i++) {
                    long gap = swings.get(i)[0] - swings.get(i - 1)[0];
                    helper.assertTrue(gap == cooldown, "blows " + gap + " ticks apart, not every " + cooldown);
                }
                long gap = swings.get(3)[0] - swings.get(2)[0];
                helper.assertTrue(gap == rest, "the next combo came " + gap + " ticks after the finisher, not " + rest);
                float expected = (float) (target.getMaxHealth() - 2 * blow - finisher);
                helper.assertTrue(Math.abs(target.getHealth() - expected) < 1.0e-3,
                        "the combo left " + target.getHealth() + " health, not " + expected);
                removePlayer(helper, player);
                helper.succeed();
            }
        });
    }
}
