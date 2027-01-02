package com.reg21meme.jojo.gametest;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.reg21meme.jojo.CraftingRequiem;
import com.reg21meme.jojo.config.ModCommonConfig;
import com.reg21meme.jojo.item.StandCompendium;
import com.reg21meme.jojo.registry.ModAttachments;
import com.reg21meme.jojo.registry.ModItems;
import com.reg21meme.jojo.registry.ModStands;
import com.reg21meme.jojo.stand.StandData;
import com.reg21meme.jojo.stand.StandDiscs;
import com.reg21meme.jojo.stand.StandManager;
import com.reg21meme.jojo.stand.StandType;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileSystem;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * The Stand Compendium: every Stand has its pages and its "???" page, the numbers in the text are real settings, the
 * recipe, the Stands a player has had (kept and saved), and the book given once on joining.
 */
@GameTestHolder(CraftingRequiem.MODID)
@PrefixGameTestTemplate(false)
public class StandCompendiumGameTest {
    private static final String BOOK = "/assets/" + CraftingRequiem.MODID + "/patchouli_books/stand_compendium/en_us/";
    /**
     * $(jojo:<format>:<config name>) in the book's text (client/book/CompendiumClient.configText); the name can be a
     * sum ("reach+standExtraReach").
     */
    private static final Pattern CONFIG_TEXT = Pattern.compile("\\$\\(jojo:([a-z]+):([A-Za-z0-9+.]+)\\)");
    private static final Set<String> FORMATS = Set.of("value", "hearts", "seconds", "blocks", "width", "percent", "times", "x", "strike");

    @SuppressWarnings("removal") // still the way to get a mock ServerPlayer in 1.21.1
    private static ServerPlayer survivalPlayer(GameTestHelper helper) {
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        Vec3 pos = helper.absoluteVec(new Vec3(1.5, 1, 1.5));
        player.moveTo(pos.x, pos.y, pos.z, 0f, 0f);
        player.setGameMode(GameType.SURVIVAL);
        return player;
    }

    private static void removePlayer(GameTestHelper helper, ServerPlayer player) {
        helper.getLevel().getServer().getPlayerList().remove(player);
    }

    @GameTest(template = "empty_3x3x3")
    public static void everyStandHasItsPagesInTheCompendium(GameTestHelper helper) {
        JsonObject lang = readJson(helper, "/assets/" + CraftingRequiem.MODID + "/lang/en_us.json");
        helper.assertTrue(exists("/data/" + CraftingRequiem.MODID + "/patchouli_books/stand_compendium/book.json"), "no book.json");
        for (StandType type : ModStands.REGISTRY) {
            String stand = type.id().getPath();
            String hint = " (add it to STANDS in tools/stand_compendium/make_stand_compendium.py and run it)";
            JsonObject entry = readJson(helper, BOOK + "entries/stands/" + stand + ".json");
            JsonObject unknown = readJson(helper, BOOK + "entries/stands/" + stand + "_unknown.json");
            int number = StandDiscs.number(type);
            helper.assertTrue(entry.get("sortnum").getAsInt() == number && unknown.get("sortnum").getAsInt() == number,
                    stand + "'s pages should be No. " + number + hint);
            helper.assertTrue(entry.get("flag").getAsString().equals(CraftingRequiem.MODID + ":had_" + stand)
                    && unknown.get("flag").getAsString().equals("!" + CraftingRequiem.MODID + ":had_" + stand),
                    stand + "'s pages should show as the player has had it or not" + hint);
            // its moves page names its basic attack, which the game has no name for
            var pages = entry.getAsJsonArray("pages");
            boolean hasMoves = false;
            for (var page : pages) {
                if (page.isJsonObject() && page.getAsJsonObject().get("type").getAsString().equals(CraftingRequiem.MODID + ":stand_moves")) {
                    hasMoves = true;
                    String basicAttack = page.getAsJsonObject().get("basic_attack").getAsString();
                    helper.assertTrue(type.basicAttack().isEmpty() || lang.has("ability." + CraftingRequiem.MODID + "." + basicAttack),
                            "en_us.json has no name for " + stand + "'s basic attack, " + basicAttack);
                }
            }
            helper.assertTrue(hasMoves, stand + " has no moves page" + hint);
        }
        // the gallery: a tab for all and for every tier, each with enough pages of cards for its Stands, and every Stand
        // framed for its card
        for (String tab : List.of("all", "s", "a", "b", "c", "d", "f")) {
            JsonObject gallery = readJson(helper, BOOK + "entries/gallery/" + tab + ".json");
            long stands = ModStands.REGISTRY.stream().filter(type -> tab.equals("all")
                    || type.tier().name().equalsIgnoreCase(tab)).count();
            var pages = gallery.getAsJsonArray("pages");
            int cardPages = pages.size() - 1;
            helper.assertTrue(cardPages >= Math.max(1, (stands + 5) / 6), "the " + tab + " tab has " + cardPages
                    + " pages of cards for " + stands + " Stands (a Stand's tier in STANDS, tools/stand_compendium/make_stand_compendium.py, is wrong?)");
            String busts = pages.get(0).getAsJsonObject().get("busts").getAsString();
            for (StandType type : ModStands.REGISTRY) {
                helper.assertTrue(busts.contains(type.id() + "="), type.id() + " has no card framing (bust) in the gallery");
            }
        }
        helper.assertTrue(lang.has("item." + CraftingRequiem.MODID + ".stand_compendium") && lang.has("book." + CraftingRequiem.MODID + ".landing"),
                "en_us.json has no name or landing text for the Stand Compendium");
        helper.assertTrue(exists("/assets/" + CraftingRequiem.MODID + "/models/item/stand_compendium.json")
                && exists("/assets/" + CraftingRequiem.MODID + "/textures/item/stand_compendium.png"), "the Stand Compendium's model or texture is missing");
        helper.succeed();
    }

    /** Every $(jojo:...) in the book names a format and a setting that exist, so no page shows "[name?]". */
    @GameTest(template = "empty_3x3x3")
    public static void theCompendiumsNumbersAreRealSettings(GameTestHelper helper) {
        Map<String, Object> settings = ModCommonConfig.SPEC.getValues().valueMap();
        int found = 0;
        for (String text : bookFiles(helper)) {
            Matcher matcher = CONFIG_TEXT.matcher(text);
            while (matcher.find()) {
                found++;
                helper.assertTrue(FORMATS.contains(matcher.group(1)), "no format " + matcher.group(1) + " in " + matcher.group());
                for (String term : matcher.group(2).split("\\+")) {
                    helper.assertTrue(term.equals("reach") || term.matches("[0-9.]+")
                            || settings.get(term) instanceof ModConfigSpec.ConfigValue<?> value && value.get() instanceof Number,
                            "no number setting " + term + " (" + matcher.group() + ")");
                }
            }
        }
        helper.assertTrue(found > 20, "the book should take its numbers from the config (found " + found + ")");
        helper.succeed();
    }

    @GameTest(template = "empty_3x3x3")
    public static void aBookAndAnEmptyDiscMakeACompendium(GameTestHelper helper) {
        var recipe = helper.getLevel().getRecipeManager().byKey(CraftingRequiem.id("stand_compendium"));
        helper.assertTrue(recipe.isPresent() && recipe.get().value() instanceof CraftingRecipe, "no Stand Compendium recipe");
        @SuppressWarnings("unchecked")
        CraftingRecipe crafting = ((RecipeHolder<CraftingRecipe>) recipe.get()).value();
        CraftingInput input = CraftingInput.of(2, 1, List.of(new ItemStack(Items.BOOK), new ItemStack(ModItems.EMPTY_STAND_DISC.get())));
        helper.assertTrue(crafting.matches(input, helper.getLevel()), "a book and an Empty Disc should match");
        ItemStack made = crafting.assemble(input, helper.getLevel().registryAccess());
        helper.assertTrue(made.is(ModItems.STAND_COMPENDIUM.get()), "it should make a Stand Compendium, not " + made);
        CraftingInput discOnly = CraftingInput.of(1, 1, List.of(new ItemStack(ModItems.EMPTY_STAND_DISC.get())));
        helper.assertFalse(crafting.matches(discOnly, helper.getLevel()), "an Empty Disc alone makes nothing");
        helper.succeed();
    }

    @GameTest(template = "empty_3x3x3")
    public static void aPlayerKnowsEveryStandTheyHaveHad(GameTestHelper helper) {
        ServerPlayer player = survivalPlayer(helper);
        StandType kingCrimson = ModStands.KING_CRIMSON.get();
        StandType madeInHeaven = ModStands.MADE_IN_HEAVEN.get();
        StandData data = StandManager.data(player);
        helper.assertTrue(data.knownStands().isEmpty(), "a new player knows no Stand");
        // a disc, then a swap, then storing it away: both stay known
        player.setItemInHand(InteractionHand.MAIN_HAND, StandDiscs.disc(kingCrimson));
        player.gameMode.useItem(player, player.level(), player.getMainHandItem(), InteractionHand.MAIN_HAND);
        helper.assertTrue(data.knowsStand(kingCrimson.id()), "a disc's Stand should be known");
        StandManager.giveStand(player, madeInHeaven);
        StandManager.clearStand(player);
        helper.assertTrue(data.knowsStand(kingCrimson.id()) && data.knowsStand(madeInHeaven.id()),
                "Stands given away should stay known, not " + data.knownStands());

        // saved and loaded
        Tag saved = StandData.CODEC.encodeStart(NbtOps.INSTANCE, data).getOrThrow();
        StandData loaded = StandData.CODEC.parse(NbtOps.INSTANCE, saved).getOrThrow();
        helper.assertTrue(loaded.knownStands().equals(data.knownStands()), "the known Stands should be saved, not " + loaded.knownStands());
        // a save from before they were kept knows its current Stand
        CompoundTag oldSave = new CompoundTag();
        oldSave.putString("stand", madeInHeaven.id().toString());
        StandData old = StandData.CODEC.parse(NbtOps.INSTANCE, oldSave).getOrThrow();
        helper.assertTrue(old.knownStands().equals(Set.of(madeInHeaven.id())), "a player's Stand should be known");
        removePlayer(helper, player);
        helper.succeed();
    }

    /** The test server turns giving it off (GameTestSettings: mock players join like real ones), so this turns it on. */
    @GameTest(template = "empty_3x3x3")
    public static void theCompendiumIsGivenOnceOnJoining(GameTestHelper helper) {
        ServerPlayer player = survivalPlayer(helper);
        ServerPlayer other = survivalPlayer(helper);
        ModCommonConfig.GIVE_STAND_COMPENDIUM.set(true);
        boolean first = StandCompendium.giveOnFirstJoin(player);
        boolean second = StandCompendium.giveOnFirstJoin(player);
        ModCommonConfig.GIVE_STAND_COMPENDIUM.set(false); // back before anything else runs
        boolean whenOff = StandCompendium.giveOnFirstJoin(other);
        helper.assertTrue(first, "a new player should be given one");
        helper.assertFalse(second, "only once");
        helper.assertTrue(player.getInventory().countItem(ModItems.STAND_COMPENDIUM.get()) == 1, "it should be in their inventory, once");
        helper.assertTrue(player.getMainHandItem().isEmpty(), "it goes in the backpack, not the hand (the Stand takes clicks with an empty hand)");
        helper.assertFalse(whenOff || other.getData(ModAttachments.GOT_STAND_COMPENDIUM), "none when the config says not to");
        removePlayer(helper, player);
        removePlayer(helper, other);
        helper.succeed();
    }

    /** Every JSON file of the book's pages, as text. */
    private static List<String> bookFiles(GameTestHelper helper) {
        URL root = CraftingRequiem.class.getResource(BOOK);
        helper.assertTrue(root != null, "no book pages at " + BOOK);
        try {
            URI uri = root.toURI();
            if ("jar".equals(uri.getScheme())) {
                try (FileSystem jar = FileSystems.newFileSystem(uri, Map.of())) {
                    return readAll(jar.provider().getPath(uri));
                }
            }
            return readAll(Path.of(uri));
        } catch (IOException | URISyntaxException e) {
            throw new IllegalStateException("could not read the book's pages", e);
        }
    }

    private static List<String> readAll(Path dir) throws IOException {
        try (Stream<Path> files = Files.walk(dir)) {
            return files.filter(file -> file.toString().endsWith(".json")).map(file -> {
                try {
                    return Files.readString(file, StandardCharsets.UTF_8);
                } catch (IOException e) {
                    throw new IllegalStateException("could not read " + file, e);
                }
            }).toList();
        }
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
