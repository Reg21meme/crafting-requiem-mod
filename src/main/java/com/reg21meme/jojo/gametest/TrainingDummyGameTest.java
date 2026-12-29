package com.reg21meme.jojo.gametest;

import com.reg21meme.jojo.CraftingRequiem;
import com.reg21meme.jojo.entity.TrainingDummy;
import com.reg21meme.jojo.menu.TrainingDummyMenu;
import com.reg21meme.jojo.registry.ModEntities;
import com.reg21meme.jojo.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.CombatRules;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The Training Dummy: what it records, that it never dies or moves, its menu, and getting rid of it. See TrainingDummy. */
@GameTestHolder(CraftingRequiem.MODID)
@PrefixGameTestTemplate(false)
public class TrainingDummyGameTest {
    private static TrainingDummy dummy(GameTestHelper helper) {
        return helper.spawn(ModEntities.TRAINING_DUMMY.get(), new Vec3(1.5, 1, 1.5));
    }

    private static void assertClose(GameTestHelper helper, float actual, float expected, String what) {
        helper.assertTrue(Math.abs(actual - expected) < 0.01f, what + ": expected " + expected + ", got " + actual);
    }

    /**
     * A hit is added to the total and takes nothing off its health, even one far past its health; with an iron
     * chestplate on, a hit counts what gets through the armor; nothing pushes it.
     */
    @GameTest(template = "empty_3x3x3")
    public static void recordsHitsAfterArmorAndNeverDies(GameTestHelper helper) {
        TrainingDummy dummy = dummy(helper);
        DamageSource generic = helper.getLevel().damageSources().generic();
        helper.assertTrue(dummy.hurt(generic, 5), "the hit didn't land");
        assertClose(helper, dummy.getTotal(), 5, "the total after a 5 damage hit");
        helper.assertTrue(dummy.getHealth() == dummy.getMaxHealth(), "it lost health");
        dummy.invulnerableTime = 0;
        dummy.hurt(generic, 1000);
        helper.assertTrue(dummy.isAlive() && dummy.getHealth() == dummy.getMaxHealth(), "a huge hit hurt it");
        assertClose(helper, dummy.getTotal(), 1005, "the total after a 1000 damage hit");
        dummy.knockback(2, 1, 0);
        dummy.push(1, 0.5, 1);
        helper.assertTrue(dummy.getDeltaMovement().lengthSqr() < 1.0e-6, "it was pushed: " + dummy.getDeltaMovement());

        dummy.resetDamage();
        dummy.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.IRON_CHESTPLATE));
        helper.runAfterDelay(2, () -> { // the chestplate's armor applies on the dummy's next tick
            float armor = dummy.getArmorValue();
            helper.assertTrue(armor == 6, "an iron chestplate gives 6 armor, it has " + armor);
            dummy.invulnerableTime = 0;
            DamageSource bite = helper.getLevel().damageSources().source(DamageTypes.MOB_ATTACK); // generic ignores armor
            dummy.hurt(bite, 10);
            float through = CombatRules.getDamageAfterAbsorb(dummy, 10, bite, armor,
                    (float) dummy.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.ARMOR_TOUGHNESS));
            helper.assertTrue(through < 10, "armor took nothing off");
            assertClose(helper, dummy.getTotal(), through, "the total after a 10 damage hit through an iron chestplate");
            helper.succeed();
        });
    }

    /** The menu's buttons: the replay time in steps (1 to 10 by 1, then by 5), the readouts on and off, reset, pick up. */
    @GameTest(template = "empty_3x3x3")
    @SuppressWarnings("removal") // still the way to get a mock ServerPlayer in 1.21.1
    public static void menuButtonsChangeItsSettings(GameTestHelper helper) {
        TrainingDummy dummy = dummy(helper);
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        Vec3 at = helper.absoluteVec(new Vec3(0.5, 1, 0.5));
        player.moveTo(at.x, at.y, at.z, 0, 0);
        TrainingDummyMenu menu = new TrainingDummyMenu(0, player.getInventory(), dummy);

        helper.assertTrue(dummy.getReplaySeconds() == TrainingDummy.DEFAULT_REPLAY_SECONDS, "replay time isn't 10 s at first");
        menu.clickMenuButton(player, TrainingDummyMenu.REPLAY_LONGER);
        helper.assertTrue(dummy.getReplaySeconds() == 15, "10 s + should be 15, got " + dummy.getReplaySeconds());
        menu.clickMenuButton(player, TrainingDummyMenu.REPLAY_SHORTER);
        menu.clickMenuButton(player, TrainingDummyMenu.REPLAY_SHORTER);
        helper.assertTrue(dummy.getReplaySeconds() == 9, "15 s - - should be 9, got " + dummy.getReplaySeconds());
        for (int i = 0; i < 20; i++) {
            menu.clickMenuButton(player, TrainingDummyMenu.REPLAY_SHORTER);
        }
        helper.assertTrue(dummy.getReplaySeconds() == TrainingDummy.MIN_REPLAY_SECONDS, "replay time went under its least");
        for (int i = 0; i < 40; i++) {
            menu.clickMenuButton(player, TrainingDummyMenu.REPLAY_LONGER);
        }
        helper.assertTrue(dummy.getReplaySeconds() == TrainingDummy.MAX_REPLAY_SECONDS, "replay time went over its most");

        helper.assertTrue(dummy.showsReplay() && dummy.showsTotal(), "the readouts should start on");
        menu.clickMenuButton(player, TrainingDummyMenu.TOGGLE_REPLAY);
        menu.clickMenuButton(player, TrainingDummyMenu.TOGGLE_TOTAL);
        helper.assertTrue(!dummy.showsReplay() && !dummy.showsTotal(), "the readouts didn't turn off");

        dummy.hurt(helper.getLevel().damageSources().generic(), 3);
        menu.clickMenuButton(player, TrainingDummyMenu.RESET);
        helper.assertTrue(dummy.getTotal() == 0 && dummy.getResets() == 1, "reset didn't clear the total");

        dummy.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.DIAMOND_HELMET));
        menu.clickMenuButton(player, TrainingDummyMenu.PICK_UP);
        helper.assertTrue(dummy.isRemoved(), "picked up, it's still there");
        helper.assertTrue(player.getInventory().contains(new ItemStack(ModItems.TRAINING_DUMMY.get())), "the dummy wasn't given back");
        helper.assertTrue(player.getInventory().contains(new ItemStack(Items.DIAMOND_HELMET)), "its helmet wasn't given back");
        helper.getLevel().getServer().getPlayerList().remove(player);
        helper.succeed();
    }

    /** /kill takes it away, dropping itself and what it wore (an armor stand drops nothing; this keeps the armor). */
    @GameTest(template = "empty_3x3x3")
    public static void killDropsItAndItsArmor(GameTestHelper helper) {
        TrainingDummy dummy = dummy(helper);
        dummy.setItemSlot(EquipmentSlot.FEET, new ItemStack(Items.GOLDEN_BOOTS));
        dummy.kill();
        helper.assertTrue(dummy.isRemoved(), "/kill left it");
        BlockPos at = new BlockPos(1, 1, 1);
        helper.assertItemEntityPresent(ModItems.TRAINING_DUMMY.get(), at, 2);
        helper.assertItemEntityPresent(Items.GOLDEN_BOOTS, at, 2);
        helper.succeed();
    }
}
