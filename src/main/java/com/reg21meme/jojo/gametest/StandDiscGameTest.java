package com.reg21meme.jojo.gametest;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.reg21meme.jojo.CraftingRequiem;
import com.reg21meme.jojo.config.ModCommonConfig;
import com.reg21meme.jojo.item.StandDiscItem;
import com.reg21meme.jojo.registry.ModItems;
import com.reg21meme.jojo.registry.ModStands;
import com.reg21meme.jojo.stand.AbilityInput;
import com.reg21meme.jojo.stand.AbilitySlot;
import com.reg21meme.jojo.stand.StandAbilities;
import com.reg21meme.jojo.stand.StandData;
import com.reg21meme.jojo.stand.StandDiscs;
import com.reg21meme.jojo.stand.StandManager;
import com.reg21meme.jojo.stand.StandTier;
import com.reg21meme.jojo.stand.StandType;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.npc.WanderingTrader;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.level.GameType;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Stand Discs: taking a Stand in, swapping, storing one in an Empty Disc, and the Wandering Trader selling them. */
@GameTestHolder(CraftingRequiem.MODID)
@PrefixGameTestTemplate(false)
public class StandDiscGameTest {

    @SuppressWarnings("removal") // still the way to get a mock ServerPlayer in 1.21.1
    private static ServerPlayer survivalPlayer(GameTestHelper helper) {
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        Vec3 pos = helper.absoluteVec(new Vec3(1.5, 1, 1.5));
        player.moveTo(pos.x, pos.y, pos.z, 0f, 0f);
        player.setGameMode(GameType.SURVIVAL); // mock players start in creative
        return player;
    }

    private static void removePlayer(GameTestHelper helper, ServerPlayer player) {
        helper.getLevel().getServer().getPlayerList().remove(player);
    }

    /** Right click with what's in the main hand, as the game does it (the result goes back in the hand). */
    private static InteractionResult use(ServerPlayer player, ItemStack stack) {
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        return player.gameMode.useItem(player, player.level(), stack, InteractionHand.MAIN_HAND);
    }

    private static int count(ServerPlayer player, StandType type) {
        return player.getInventory().countItem(StandDiscs.disc(type).getItem());
    }

    @GameTest(template = "empty_3x3x3")
    public static void aDiscGivesItsStand(GameTestHelper helper) {
        ServerPlayer player = survivalPlayer(helper);
        StandType kingCrimson = ModStands.KING_CRIMSON.get();
        helper.assertTrue(use(player, StandDiscs.disc(kingCrimson)).consumesAction(), "the disc should be used");
        helper.assertTrue(StandManager.getStand(player).orElse(null) == kingCrimson, "they should have King Crimson");
        helper.assertTrue(player.getMainHandItem().isEmpty(), "the disc should be used up");
        removePlayer(helper, player);
        helper.succeed();
    }

    @GameTest(template = "empty_3x3x3")
    public static void aDiscSwapsStands(GameTestHelper helper) {
        ServerPlayer player = survivalPlayer(helper);
        StandType kingCrimson = ModStands.KING_CRIMSON.get();
        StandType madeInHeaven = ModStands.MADE_IN_HEAVEN.get();
        StandManager.giveStand(player, madeInHeaven);
        use(player, StandDiscs.disc(kingCrimson));
        helper.assertTrue(StandManager.getStand(player).orElse(null) == kingCrimson, "they should have King Crimson now");
        helper.assertTrue(player.getMainHandItem().getItem() == StandDiscs.disc(madeInHeaven).getItem(),
                "Made in Heaven should be back in its disc, in their hand: " + player.getMainHandItem());
        helper.assertTrue(count(player, kingCrimson) == 0, "the King Crimson disc should be used up");
        removePlayer(helper, player);
        helper.succeed();
    }

    /** In creative too, a disc changes: it is used up or turns into the old Stand's disc, never handing out a copy. */
    @GameTest(template = "empty_3x3x3")
    public static void discsChangeInCreativeToo(GameTestHelper helper) {
        ServerPlayer player = survivalPlayer(helper);
        player.setGameMode(GameType.CREATIVE);
        StandType kingCrimson = ModStands.KING_CRIMSON.get();
        StandType madeInHeaven = ModStands.MADE_IN_HEAVEN.get();
        use(player, StandDiscs.disc(kingCrimson));
        helper.assertTrue(StandManager.getStand(player).orElse(null) == kingCrimson, "they should have King Crimson");
        helper.assertTrue(count(player, kingCrimson) == 0, "the disc should be used up: " + player.getMainHandItem());
        use(player, StandDiscs.disc(madeInHeaven));
        helper.assertTrue(StandManager.getStand(player).orElse(null) == madeInHeaven, "they should have Made in Heaven");
        helper.assertTrue(player.getMainHandItem().getItem() == StandDiscs.disc(kingCrimson).getItem(),
                "the disc used should now be King Crimson's: " + player.getMainHandItem());
        helper.assertTrue(count(player, madeInHeaven) == 0 && count(player, kingCrimson) == 1, "no copies");
        use(player, new ItemStack(ModItems.EMPTY_STAND_DISC.get()));
        helper.assertTrue(StandManager.getStand(player).isEmpty(), "they should have no Stand now");
        helper.assertTrue(player.getMainHandItem().getItem() == StandDiscs.disc(madeInHeaven).getItem(),
                "the Empty Disc should now be Made in Heaven's: " + player.getMainHandItem());
        helper.assertTrue(player.getInventory().countItem(ModItems.EMPTY_STAND_DISC.get()) == 0, "the Empty Disc is used");
        removePlayer(helper, player);
        helper.succeed();
    }

    /**
     * Each Stand keeps its own cooldowns (the user's ask): a V used on Made in Heaven leaves King Crimson's V free, and
     * switching back (a disc, or the Empty Disc and a disc) finds Made in Heaven's V still cooling down.
     */
    @GameTest(template = "empty_3x3x3")
    public static void eachStandKeepsItsOwnCooldowns(GameTestHelper helper) {
        ServerPlayer player = survivalPlayer(helper);
        StandType kingCrimson = ModStands.KING_CRIMSON.get();
        StandType madeInHeaven = ModStands.MADE_IN_HEAVEN.get();
        long now = helper.getLevel().getGameTime();
        StandManager.giveStand(player, madeInHeaven);
        StandAbilities.startCooldown(player, AbilitySlot.ULTIMATE); // Universe Reset, 60 s
        long ready = StandManager.data(player).cooldownReadyAt(AbilitySlot.ULTIMATE);
        helper.assertTrue(ready > now, "Universe Reset should be cooling down");
        use(player, StandDiscs.disc(kingCrimson));
        helper.assertTrue(StandManager.getStand(player).orElse(null) == kingCrimson, "they should have King Crimson");
        helper.assertTrue(StandManager.data(player).cooldownReadyAt(AbilitySlot.ULTIMATE) <= now,
                "King Crimson's V should be free: Made in Heaven used its own");
        StandAbilities.startCooldown(player, AbilitySlot.ABILITY_1); // Donut Punch, 12 s
        long kingCrimsonReady = StandManager.data(player).cooldownReadyAt(AbilitySlot.ABILITY_1);
        // back to Made in Heaven: its V still cooling down, its Z free
        use(player, StandDiscs.disc(madeInHeaven));
        helper.assertTrue(StandManager.data(player).cooldownReadyAt(AbilitySlot.ULTIMATE) == ready,
                "Made in Heaven's V should still be cooling down from its first use");
        helper.assertTrue(StandManager.data(player).cooldownReadyAt(AbilitySlot.ABILITY_1) <= now,
                "Made in Heaven's Z should be free: King Crimson used its own");
        StandManager.toggleSummon(player);
        helper.assertTrue(StandAbilities.use(player, AbilitySlot.ULTIMATE, AbilityInput.NONE) == StandAbilities.Result.ON_COOLDOWN,
                "Universe Reset should be refused");
        // stored in the Empty Disc and back to King Crimson: its Z still cooling down
        use(player, new ItemStack(ModItems.EMPTY_STAND_DISC.get()));
        use(player, StandDiscs.disc(kingCrimson));
        helper.assertTrue(StandManager.data(player).cooldownReadyAt(AbilitySlot.ABILITY_1) == kingCrimsonReady,
                "King Crimson's Z should still be cooling down");
        // a player saved before each Stand had its own: those were the Stand they had then
        StandData old = StandData.CODEC.parse(NbtOps.INSTANCE, oldSave(kingCrimson, 12345L)).getOrThrow();
        helper.assertTrue(old.cooldownReadyAt(AbilitySlot.ABILITY_1) == 12345L, "an old save's cooldown should load");
        StandData again = StandData.CODEC.parse(NbtOps.INSTANCE, StandData.CODEC.encodeStart(NbtOps.INSTANCE, old).getOrThrow())
                .getOrThrow();
        helper.assertTrue(again.cooldownReadyAt(AbilitySlot.ABILITY_1) == 12345L, "and be saved the new way");
        removePlayer(helper, player);
        helper.succeed();
    }

    private static CompoundTag oldSave(StandType stand, long readyAt) {
        CompoundTag cooldowns = new CompoundTag();
        cooldowns.putLong(AbilitySlot.ABILITY_1.getSerializedName(), readyAt);
        CompoundTag tag = new CompoundTag();
        tag.putString("stand", stand.id().toString());
        tag.put("cooldowns", cooldowns);
        return tag;
    }

    @GameTest(template = "empty_3x3x3")
    public static void aDiscOfYourOwnStandDoesNothing(GameTestHelper helper) {
        ServerPlayer player = survivalPlayer(helper);
        StandType kingCrimson = ModStands.KING_CRIMSON.get();
        StandManager.giveStand(player, kingCrimson);
        helper.assertFalse(use(player, StandDiscs.disc(kingCrimson)).consumesAction(), "it should be refused");
        helper.assertTrue(StandManager.getStand(player).orElse(null) == kingCrimson, "they should still have King Crimson");
        helper.assertTrue(count(player, kingCrimson) == 1, "the disc should be kept");
        removePlayer(helper, player);
        helper.succeed();
    }

    @GameTest(template = "empty_3x3x3")
    public static void anEmptyDiscStoresYourStand(GameTestHelper helper) {
        ServerPlayer player = survivalPlayer(helper);
        StandType madeInHeaven = ModStands.MADE_IN_HEAVEN.get();
        StandManager.giveStand(player, madeInHeaven);
        use(player, new ItemStack(ModItems.EMPTY_STAND_DISC.get(), 2));
        helper.assertTrue(StandManager.getStand(player).isEmpty(), "they should have no Stand now");
        helper.assertTrue(player.getMainHandItem().is(ModItems.EMPTY_STAND_DISC.get()) && player.getMainHandItem().getCount() == 1,
                "one Empty Disc should be left in the hand: " + player.getMainHandItem());
        helper.assertTrue(count(player, madeInHeaven) == 1, "Made in Heaven's disc should be in the inventory");
        // with no Stand there is nothing to store
        helper.assertFalse(use(player, player.getMainHandItem()).consumesAction(), "it should be refused");
        helper.assertTrue(player.getMainHandItem().getCount() == 1, "the Empty Disc should be kept");
        // and the stored disc gives it back
        player.getInventory().clearOrCountMatchingItems(stack -> stack.getItem() instanceof StandDiscItem, -1,
                player.inventoryMenu.getCraftSlots());
        use(player, StandDiscs.disc(madeInHeaven));
        helper.assertTrue(StandManager.getStand(player).orElse(null) == madeInHeaven, "the disc should give it back");
        removePlayer(helper, player);
        helper.succeed();
    }

    @GameTest(template = "empty_3x3x3")
    public static void wanderingTradersSellDiscs(GameTestHelper helper) {
        WanderingTrader trader = helper.spawnWithNoFreeWill(EntityType.WANDERING_TRADER, new Vec3(1.5, 1, 1.5));
        List<MerchantOffer> offers = trader.getOffers();
        List<MerchantOffer> discs = offers.stream().filter(offer -> offer.getResult().getItem() instanceof StandDiscItem).toList();
        List<StandType> stands = ModStands.STANDS.getEntries().stream().map(holder -> (StandType) holder.get()).toList();
        helper.assertTrue(discs.size() == stands.size(), "every Stand's disc should be for sale, not " + discs.size());
        for (int i = 0; i < stands.size(); i++) {
            MerchantOffer disc = discs.get(i);
            StandType stand = ((StandDiscItem) disc.getResult().getItem()).stand();
            helper.assertTrue(stand == stands.get(i), "the discs should be in the order of their numbers");
            helper.assertTrue(disc.getBaseCostA().is(Items.EMERALD_BLOCK) && disc.getBaseCostA().getCount() == StandDiscs.price(stand.tier()),
                    "the disc should cost " + StandDiscs.price(stand.tier()) + " emerald blocks: " + disc.getBaseCostA());
            helper.assertTrue(disc.getMaxUses() == StandDiscs.STAND_DISC_USES, "the disc should sell once");
        }
        List<MerchantOffer> empty = offers.stream().filter(offer -> offer.getResult().is(ModItems.EMPTY_STAND_DISC.get())).toList();
        helper.assertTrue(empty.size() == 1 && empty.get(0).getBaseCostA().is(Items.EMERALD_BLOCK)
                        && empty.get(0).getBaseCostA().getCount() == ModCommonConfig.EMPTY_STAND_DISC_PRICE.get(),
                "Empty Discs should be for sale for " + ModCommonConfig.EMPTY_STAND_DISC_PRICE.get() + " emerald blocks");
        helper.assertTrue(offers.size() > 2, "his own offers should still be there");
        // the user's prices: 32 emerald blocks for S, 16 for A, halving down to 2 for D, and 1 for F
        helper.assertTrue(ModCommonConfig.STAND_DISC_PRICE_S.getDefault() == 32 && ModCommonConfig.STAND_DISC_PRICE_A.getDefault() == 16
                        && ModCommonConfig.STAND_DISC_PRICE_B.getDefault() == 8 && ModCommonConfig.STAND_DISC_PRICE_C.getDefault() == 4
                        && ModCommonConfig.STAND_DISC_PRICE_D.getDefault() == 2 && ModCommonConfig.STAND_DISC_PRICE_F.getDefault() == 1
                        && ModCommonConfig.EMPTY_STAND_DISC_PRICE.getDefault() == 4,
                "the default prices changed");
        helper.succeed();
    }

    @GameTest(template = "empty_3x3x3")
    public static void theTraderTellsWhereEachDiscCameFrom(GameTestHelper helper) {
        RandomSource random = RandomSource.create(1);
        for (StandType type : ModStands.REGISTRY) {
            String key = StandDiscs.lineKey(StandDiscs.disc(type), random, null);
            helper.assertTrue(key != null && key.startsWith("trader." + CraftingRequiem.MODID + "."), "no line for " + type.id());
            for (int i = 0; i < 20; i++) {
                String next = StandDiscs.lineKey(StandDiscs.disc(type), random, key);
                helper.assertTrue(!key.equals(next), "the same line twice in a row: " + key);
                key = next;
            }
        }
        String empty = StandDiscs.lineKey(new ItemStack(ModItems.EMPTY_STAND_DISC.get()), random, null);
        helper.assertTrue(empty != null && empty.contains(".empty_stand_disc."), "no line for the Empty Disc: " + empty);
        helper.assertTrue(StandDiscs.lineKey(new ItemStack(Items.EMERALD), random, null) == null, "no line for other trades");
        helper.succeed();
    }

    /** Every Stand has a disc (an item, its model, texture and name), numbered in order, and the trader's lines exist. */
    @GameTest(template = "empty_3x3x3")
    public static void everyStandHasADisc(GameTestHelper helper) {
        String assets = "/assets/" + CraftingRequiem.MODID + "/";
        JsonObject lang = readJson(helper, assets + "lang/en_us.json");
        for (StandType type : ModStands.REGISTRY) {
            helper.assertTrue(ModItems.STAND_DISCS.containsKey(type.id()), "no disc item for " + type.id());
            String name = type.id().getPath() + "_disc";
            helper.assertTrue(exists(assets + "models/item/" + name + ".json"), "no item model for " + name
                    + " (run tools/stand_disc/make_stand_disc.py, after adding the Stand to its STANDS)");
            helper.assertTrue(exists(assets + "textures/item/" + name + ".png"), "no texture for " + name);
            helper.assertTrue(lang.has("item." + CraftingRequiem.MODID + "." + name), "no name in en_us.json for " + name);
        }
        helper.assertTrue(exists(assets + "models/item/empty_stand_disc.json") && exists(assets + "textures/item/empty_stand_disc.png"),
                "the Empty Disc's model or texture is missing");
        for (String key : StandDiscs.allLineKeys()) {
            helper.assertTrue(lang.has(key), "en_us.json has no " + key);
        }
        helper.assertTrue(StandDiscs.number(ModStands.KING_CRIMSON.get()) == 1 && StandDiscs.number(ModStands.MADE_IN_HEAVEN.get()) == 2
                        && StandDiscs.number(ModStands.WONDER_OF_U.get()) == 3,
                "King Crimson should be No. 1, Made in Heaven No. 2 and Wonder of U No. 3");
        helper.assertTrue(StandDiscs.price(StandTier.S) > 0, "a price should be set");
        helper.succeed();
    }

    private static JsonObject readJson(GameTestHelper helper, String file) {
        try (InputStream in = CraftingRequiem.class.getResourceAsStream(file)) {
            helper.assertTrue(in != null, "missing " + file);
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (IOException e) {
            throw new IllegalStateException("could not read " + file, e);
        }
    }

    private static boolean exists(String file) {
        try (InputStream in = CraftingRequiem.class.getResourceAsStream(file)) {
            return in != null;
        } catch (IOException e) {
            return false;
        }
    }
}
