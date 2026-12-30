package com.reg21meme.jojo.gametest;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.reg21meme.jojo.CraftingRequiem;
import com.reg21meme.jojo.item.Omamori;
import com.reg21meme.jojo.item.OmamoriData;
import com.reg21meme.jojo.item.OmamoriItem;
import com.reg21meme.jojo.registry.ModAttachments;
import com.reg21meme.jojo.registry.ModItems;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.registries.DeferredItem;

/**
 * The omamori items: each has its two-sided model, both textures, a name and its tooltip's lines; held, it picks out
 * whoever its holder looks at and right click protects them or stops, for that holder only.
 */
@GameTestHolder(CraftingRequiem.MODID)
@PrefixGameTestTemplate(false)
public final class OmamoriGameTest {
    private OmamoriGameTest() {}

    @GameTest(template = "empty_3x3x3")
    public static void everyOmamoriHasItsArtAndName(GameTestHelper helper) {
        String assets = "/assets/" + CraftingRequiem.MODID + "/";
        JsonObject lang = readJson(helper, assets + "lang/en_us.json");
        helper.assertTrue(ModItems.OMAMORI.size() == 4, "there should be 4 omamori, not " + ModItems.OMAMORI.size());
        for (DeferredItem<OmamoriItem> omamori : ModItems.OMAMORI) {
            String name = omamori.getId().getPath();
            String stand = name.substring(0, name.length() - "_omamori".length());
            helper.assertTrue(BuiltInRegistries.ITEM.containsKey(omamori.getId()), name + " isn't registered");
            JsonObject model = readJson(helper, assets + "models/item/" + name + ".json");
            helper.assertTrue(model.has("elements") && model.has("display"), name + "'s model should be two-sided"
                    + " (run tools/omamori/make_omamori.py, with " + stand + " in its IN_GAME)");
            for (String side : new String[] {"front", "back"}) {
                helper.assertTrue(exists(assets + "textures/item/omamori/" + stand + "_" + side + ".png"),
                        "no " + side + " texture for " + name);
            }
            String key = "item." + CraftingRequiem.MODID + "." + name;
            for (String entry : new String[] {key, key + ".blessing", key + ".meaning"}) {
                helper.assertTrue(lang.has(entry), "en_us.json has no " + entry);
            }
            helper.assertTrue(omamori.get().getDefaultMaxStackSize() == 16, name + " should stack to 16");
        }
        helper.succeed();
    }

    @GameTest(template = "empty_3x3x3")
    @SuppressWarnings("removal") // still the way to get a mock ServerPlayer in 1.21.1
    public static void omamoriProtectsWhomItsHolderMarks(GameTestHelper helper) {
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        Vec3 at = helper.absoluteVec(new Vec3(1.5, 1, 0.5));
        player.moveTo(at.x, at.y, at.z, 0f, 0f); // facing +z, at the pig
        player.setYHeadRot(0f);
        ServerPlayer friend = helper.makeMockServerPlayerInLevel();
        Vec3 friendAt = helper.absoluteVec(new Vec3(0.5, 1, 0.5));
        friend.moveTo(friendAt.x, friendAt.y, friendAt.z, 0f, 0f);
        Pig pig = helper.spawnWithNoFreeWill(EntityType.PIG, new Vec3(1.5, 1, 2.5));
        Vec3 toPig = pig.getBoundingBox().getCenter().subtract(player.getEyePosition());
        player.setXRot((float) Math.toDegrees(-Math.atan2(toPig.y, Math.hypot(toPig.x, toPig.z)))); // down at it

        helper.assertTrue(Omamori.findTarget(player) == pig, "the omamori should pick out the pig the player looks at");
        Omamori.handleToggle(player, pig.getId());
        helper.assertTrue(!Omamori.protects(player, pig), "an empty hand protected the pig");

        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.KING_CRIMSON_OMAMORI.get()));
        Omamori.handleToggle(player, pig.getId());
        helper.assertTrue(Omamori.protects(player, pig), "right click didn't protect the pig");
        helper.assertTrue(!Omamori.protects(friend, pig), "the pig is only protected by whoever marked it");
        Omamori.handleToggle(player, friend.getId());
        helper.assertTrue(Omamori.protects(player, friend) && !Omamori.protects(friend, player),
                "the friend is protected by the player, not the other way round");
        Omamori.handleToggle(player, player.getId());
        helper.assertTrue(!Omamori.protects(player, player), "a player can't mark themselves");

        // saved with the player
        Tag saved = OmamoriData.CODEC.encodeStart(NbtOps.INSTANCE, player.getData(ModAttachments.OMAMORI)).getOrThrow();
        OmamoriData loaded = OmamoriData.CODEC.parse(NbtOps.INSTANCE, saved).getOrThrow();
        helper.assertTrue(loaded.protects(pig.getUUID()) && loaded.protects(friend.getUUID()), "the marks weren't saved");

        Omamori.handleToggle(player, pig.getId());
        helper.assertTrue(!Omamori.protects(player, pig), "right click again didn't stop protecting the pig");
        helper.getLevel().getServer().getPlayerList().remove(player);
        helper.getLevel().getServer().getPlayerList().remove(friend);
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
