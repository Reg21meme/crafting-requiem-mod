package com.reg21meme.jojo.gametest;

import com.reg21meme.jojo.CraftingRequiem;
import com.reg21meme.jojo.registry.ModCreativeTabs;
import com.reg21meme.jojo.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Setup smoke tests. Templates resolve to data/craftingrequiem/structure/&lt;name&gt;.nbt
 * (made by tools/structures/make_structures.py).
 */
@GameTestHolder(CraftingRequiem.MODID)
@PrefixGameTestTemplate(false)
public class SetupGameTest {

    @GameTest(template = "empty_3x3x3")
    public static void testItemAndTabAreRegistered(GameTestHelper helper) {
        helper.assertTrue(ModItems.TEST_ITEM.isBound(), "test_item is not registered");
        helper.assertTrue(
                BuiltInRegistries.ITEM.getKey(ModItems.TEST_ITEM.get()).equals(CraftingRequiem.id("test_item")),
                "test_item has the wrong id");
        helper.assertTrue(ModCreativeTabs.MAIN_TAB.isBound(), "creative tab is not registered");
        helper.succeed();
    }

    @GameTest(template = "empty_3x3x3")
    public static void worldIsUsable(GameTestHelper helper) {
        BlockPos pos = new BlockPos(1, 1, 1);
        helper.setBlock(pos, Blocks.STONE);
        helper.assertBlockPresent(Blocks.STONE, pos);
        helper.succeed();
    }
}
