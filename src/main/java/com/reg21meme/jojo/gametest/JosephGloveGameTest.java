package com.reg21meme.jojo.gametest;

import com.reg21meme.jojo.CraftingRequiem;
import com.reg21meme.jojo.registry.ModItems;
import com.reg21meme.jojo.registry.ModStands;
import com.reg21meme.jojo.stand.StandCombat;
import com.reg21meme.jojo.stand.StandManager;
import java.util.List;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Joseph's Glove: the Stand fights with it in the hand, and it is crafted from leather or rabbit hide. */
@GameTestHolder(CraftingRequiem.MODID)
@PrefixGameTestTemplate(false)
public class JosephGloveGameTest {

    /** A mock player with King Crimson out and the glove in the main hand, facing +z. */
    @SuppressWarnings("removal") // still the way to get a mock ServerPlayer in 1.21.1
    private static ServerPlayer gloved(GameTestHelper helper) {
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        Vec3 at = helper.absoluteVec(new Vec3(1.5, 1, 0.5));
        player.moveTo(at.x, at.y, at.z, 0f, 0f);
        player.setYHeadRot(0f);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.JOSEPH_GLOVE.get()));
        StandManager.giveStand(player, ModStands.KING_CRIMSON.get());
        helper.assertTrue(StandManager.toggleSummon(player), "summon failed");
        return player;
    }

    private static void removePlayer(GameTestHelper helper, ServerPlayer player) {
        helper.getLevel().getServer().getPlayerList().remove(player);
    }

    /** The glove counts as an empty hand: the Stand chops (a stick in hand stops it, CombatGameTest). */
    @GameTest(template = "empty_3x3x3", timeoutTicks = 40)
    public static void theStandChopsWithTheGloveOn(GameTestHelper helper) {
        ServerPlayer player = gloved(helper);
        Villager target = helper.spawnWithNoFreeWill(EntityType.VILLAGER, new Vec3(1.5, 1, 2.5));
        StandCombat.setInput(player, false, true, false);
        helper.succeedWhen(() -> {
            helper.assertTrue(target.getHealth() < target.getMaxHealth(), "the Stand did not chop with the glove on");
            removePlayer(helper, player);
        });
    }

    /** ... and blocks. */
    @GameTest(template = "empty_3x3x3", timeoutTicks = 20)
    public static void theStandBlocksWithTheGloveOn(GameTestHelper helper) {
        ServerPlayer player = gloved(helper);
        StandCombat.setInput(player, false, false, true);
        helper.succeedWhen(() -> {
            helper.assertTrue(StandCombat.isBlocking(player), "the Stand did not block with the glove on");
            removePlayer(helper, player);
        });
    }

    /** Three leather or rabbit hide in an L (either way round), mixed or not, make the glove. */
    @GameTest(template = "empty_3x3x3")
    public static void theGloveIsMadeOfLeatherOrRabbitHide(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ItemStack leather = new ItemStack(Items.LEATHER);
        ItemStack hide = new ItemStack(Items.RABBIT_HIDE);
        ItemStack none = ItemStack.EMPTY;
        List<List<ItemStack>> grids = List.of(
                List.of(leather, none, leather, leather),
                List.of(hide, none, hide, hide),
                List.of(hide, none, leather, hide),
                List.of(none, leather, hide, leather)); // the L mirrored
        for (List<ItemStack> grid : grids) {
            CraftingInput input = CraftingInput.of(2, 2, grid);
            ItemStack result = level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, level)
                    .map(recipe -> recipe.value().assemble(input, level.registryAccess()))
                    .orElse(ItemStack.EMPTY);
            helper.assertTrue(result.is(ModItems.JOSEPH_GLOVE.get()), "no glove from " + grid + ": " + result);
        }
        helper.succeed();
    }
}
