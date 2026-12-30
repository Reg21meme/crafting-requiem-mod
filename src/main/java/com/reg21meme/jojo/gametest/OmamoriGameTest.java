package com.reg21meme.jojo.gametest;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.reg21meme.jojo.CraftingRequiem;
import com.reg21meme.jojo.item.OmamoriItem;
import com.reg21meme.jojo.registry.ModItems;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.registries.DeferredItem;

/** The omamori items: each has its two-sided model, both textures, a name and its tooltip's two lines. */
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
