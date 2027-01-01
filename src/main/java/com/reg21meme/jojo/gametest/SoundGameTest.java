package com.reg21meme.jojo.gametest;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.reg21meme.jojo.CraftingRequiem;
import com.reg21meme.jojo.registry.ModSounds;
import com.reg21meme.jojo.registry.ModStands;
import com.reg21meme.jojo.stand.SoundTakes;
import com.reg21meme.jojo.stand.StandManager;
import com.reg21meme.jojo.stand.StandSounds;
import com.reg21meme.jojo.stand.StandType;
import com.reg21meme.jojo.stand.madeinheaven.UniverseReset;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.registries.DeferredHolder;

/** Sound files are all there, and each sound reaches the right listeners. */
@GameTestHolder(CraftingRequiem.MODID)
@PrefixGameTestTemplate(false)
public class SoundGameTest {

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

    @GameTest(template = "empty_3x3x3")
    public static void everySoundHasItsFilesAndSubtitle(GameTestHelper helper) {
        String assets = "/assets/" + CraftingRequiem.MODID + "/";
        JsonObject sounds = readJson(helper, assets + "sounds.json");
        JsonObject lang = readJson(helper, assets + "lang/en_us.json");

        for (DeferredHolder<SoundEvent, ? extends SoundEvent> holder : ModSounds.SOUND_EVENTS.getEntries()) {
            String event = holder.getId().getPath();
            helper.assertTrue(sounds.has(event), "sounds.json has no entry for " + event);
            JsonObject entry = sounds.getAsJsonObject(event);

            String subtitle = entry.has("subtitle") ? entry.get("subtitle").getAsString() : null;
            helper.assertTrue(subtitle != null && lang.has(subtitle), event + " has no subtitle in en_us.json");

            helper.assertTrue(!entry.getAsJsonArray("sounds").isEmpty(), event + " lists no sounds");
            for (JsonElement sound : entry.getAsJsonArray("sounds")) {
                String name = sound.isJsonObject() ? sound.getAsJsonObject().get("name").getAsString() : sound.getAsString();
                ResourceLocation id = ResourceLocation.parse(name);
                String file = "/assets/" + id.getNamespace() + "/sounds/" + id.getPath() + ".ogg";
                helper.assertTrue(exists(file), event + " is missing " + file);
            }
        }
        helper.succeed();
    }

    /**
     * Universe Reset's lines hold the floor as long as they play: from V, as long as the longest of its start's sounds;
     * from the reset, the longest of the reset's. Not much longer either (a tick's rounding), or the user's other lines
     * would wait for nothing. Re-cut a line, and this says what to set.
     */
    @GameTest(template = "empty_3x3x3")
    public static void universeResetsLinesHoldTheFloorAsLongAsTheyPlay(GameTestHelper helper) {
        JsonObject sounds = readJson(helper, "/assets/" + CraftingRequiem.MODID + "/sounds.json");
        checkLasts(helper, sounds, "the start", UniverseReset.START_LINE_TICKS,
                ModSounds.MADE_IN_HEAVEN_RESET_START, ModSounds.MADE_IN_HEAVEN_RESET_VOICE);
        checkLasts(helper, sounds, "the reset", UniverseReset.END_LINE_TICKS, ModSounds.MADE_IN_HEAVEN_RESET_END_VOICE,
                ModSounds.MADE_IN_HEAVEN_RESET, ModSounds.MADE_IN_HEAVEN_CLOCK_SHATTER);
        helper.succeed();
    }

    private static void checkLasts(GameTestHelper helper, JsonObject sounds, String what, int ticks, SoundTakes... groups) {
        double longest = 0;
        for (SoundTakes group : groups) {
            for (int i = 0; i < group.size(); i++) {
                JsonObject entry = sounds.getAsJsonObject(group.take(i).getLocation().getPath());
                for (JsonElement sound : entry.getAsJsonArray("sounds")) {
                    String name = sound.isJsonObject() ? sound.getAsJsonObject().get("name").getAsString() : sound.getAsString();
                    ResourceLocation id = ResourceLocation.parse(name);
                    longest = Math.max(longest, oggSeconds(helper, "/assets/" + id.getNamespace() + "/sounds/" + id.getPath() + ".ogg"));
                }
            }
        }
        int wanted = (int) Math.ceil(longest * 20);
        helper.assertTrue(ticks == wanted, "Universe Reset's sounds at " + what + " play " + longest + " s: hold the floor "
                + wanted + " ticks, not " + ticks);
    }

    /** An Ogg Vorbis file's length: its last page's sample position over its sample rate. */
    private static double oggSeconds(GameTestHelper helper, String file) {
        byte[] bytes;
        try (InputStream in = CraftingRequiem.class.getResourceAsStream(file)) {
            helper.assertTrue(in != null, "missing " + file);
            bytes = in.readAllBytes();
        } catch (IOException e) {
            throw new IllegalStateException("could not read " + file, e);
        }
        ByteBuffer buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);
        // the identification header, in the first page: 0x01, "vorbis", version (4), channels (1), sample rate (4)
        int rate = buffer.getInt(27 + (bytes[26] & 0xff) + 12);
        for (int at = bytes.length - 27; at >= 0; at--) {
            boolean page = bytes[at] == 'O' && bytes[at + 1] == 'g' && bytes[at + 2] == 'g' && bytes[at + 3] == 'S';
            if (page && (bytes[at + 5] & 0x04) != 0) { // the end of the stream
                return buffer.getLong(at + 6) / (double) rate;
            }
        }
        throw new IllegalStateException(file + " has no last page");
    }

    /** Takes never play twice in a row (1, 1 can't happen; 1, 2, 1 can), and over time each is equally likely. */
    @GameTest(template = "empty_3x3x3")
    public static void takesNeverRepeatAndAreEquallyLikely(GameTestHelper helper) {
        StandType.Sounds sounds = ModStands.KING_CRIMSON.get().sounds();
        helper.assertTrue(sounds.summonVoice() != null && sounds.summonEffect() != null && sounds.unsummonEffect() != null,
                "King Crimson is missing a summon voice, summon effect or unsummon effect");

        RandomSource random = RandomSource.create(21);
        for (SoundTakes takes : List.of(sounds.summonVoice(), sounds.summonEffect(), sounds.unsummonEffect())) {
            int plays = 6000;
            Map<SoundEvent, Integer> counts = new HashMap<>();
            SoundEvent previous = null;
            for (int i = 0; i < plays; i++) {
                SoundEvent take = takes.next(random);
                helper.assertTrue(take != previous, "the same take played twice in a row: " + take.getLocation());
                counts.merge(take, 1, Integer::sum);
                previous = take;
            }
            helper.assertTrue(counts.size() == takes.size(), "not every take was played");
            double expected = (double) plays / takes.size();
            for (Map.Entry<SoundEvent, Integer> count : counts.entrySet()) {
                helper.assertTrue(Math.abs(count.getValue() - expected) < expected * 0.1,
                        count.getKey().getLocation() + " played " + count.getValue() + " times, expected about " + (int) expected);
            }
        }
        helper.assertTrue(SoundTakes.pick(random, 1, 0) == 0, "a sound with one take must still play it every time");
        helper.succeed();
    }

    /** Time Skip's two takes: the same one again 25% of the time, the other one 75%; both equally often overall. */
    @GameTest(template = "empty_3x3x3")
    public static void timeSkipTakesRepeatAQuarterOfTheTime(GameTestHelper helper) {
        SoundTakes takes = ModSounds.KING_CRIMSON_TIME_SKIP_EFFECT;
        helper.assertTrue(takes.size() == 2 && takes.repeatChance() == 0.25, "Time Skip should have 2 takes repeating 25% of the time");
        RandomSource random = RandomSource.create(7);
        int plays = 8000;
        int repeats = 0;
        int first = 0;
        SoundEvent previous = null;
        for (int i = 0; i < plays; i++) {
            SoundEvent take = takes.next(random);
            if (take == previous) {
                repeats++;
            }
            if (take == takes.take(0)) {
                first++;
            }
            previous = take;
        }
        double repeatRate = repeats / (double) (plays - 1);
        helper.assertTrue(Math.abs(repeatRate - 0.25) < 0.02, "Time Skip repeated " + repeatRate + " of the time, expected 0.25");
        helper.assertTrue(Math.abs(first - plays / 2.0) < plays * 0.05, "take 1 played " + first + " of " + plays + " times");
        helper.succeed();
    }

    @SuppressWarnings("removal") // still the way to get a mock ServerPlayer in 1.21.1
    private static ServerPlayer playerAt(GameTestHelper helper, Vec3 relative) {
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        Vec3 pos = helper.absoluteVec(relative);
        player.moveTo(pos.x, pos.y, pos.z, 0f, 0f);
        return player;
    }

    /** Stand sounds go only to Stand users in range; voices go to everyone (vanilla broadcast). */
    @GameTest(template = "empty_3x3x3")
    public static void onlyStandUsersInRangeHearStandSounds(GameTestHelper helper) {
        ServerPlayer user = playerAt(helper, new Vec3(1.5, 1, 1.5));
        ServerPlayer bystander = playerAt(helper, new Vec3(0.5, 1, 0.5));
        ServerPlayer farUser = playerAt(helper, new Vec3(1.5, 1, 60.5));
        StandManager.giveStand(user, ModStands.KING_CRIMSON.get());
        StandManager.giveStand(farUser, ModStands.KING_CRIMSON.get());

        List<ServerPlayer> listeners = StandSounds.standUsersInRange(helper.getLevel(), user.position(), 16);
        helper.assertTrue(listeners.contains(user), "the Stand user can't hear Stand sounds");
        helper.assertFalse(listeners.contains(bystander), "a player without a Stand hears Stand sounds");
        helper.assertFalse(listeners.contains(farUser), "a Stand user 59 blocks away hears Stand sounds");

        StandSounds.playStandSound(user, ModSounds.STAND_BLOCK.take(0), 1f, 1f); // must not throw with mock players
        for (ServerPlayer player : List.of(user, bystander, farUser)) {
            helper.getLevel().getServer().getPlayerList().remove(player);
        }
        helper.succeed();
    }
}
