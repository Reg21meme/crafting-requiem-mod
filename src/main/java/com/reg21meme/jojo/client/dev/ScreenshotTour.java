package com.reg21meme.jojo.client.dev;

import com.mojang.logging.LogUtils;
import com.reg21meme.jojo.CraftingRequiem;
import com.reg21meme.jojo.config.ModCommonConfig;
import com.reg21meme.jojo.effect.Bleeding;
import com.reg21meme.jojo.entity.TrainingDummy;
import com.reg21meme.jojo.item.StandDiscItem;
import com.reg21meme.jojo.item.Omamori;
import com.reg21meme.jojo.item.StandCompendium;
import com.reg21meme.jojo.registry.ModItems;
import com.reg21meme.jojo.stand.StandDiscs;
import com.reg21meme.jojo.stand.StandType;
import com.reg21meme.jojo.registry.ModDamageTypes;
import com.reg21meme.jojo.registry.ModEntities;
import com.reg21meme.jojo.registry.ModStands;
import com.reg21meme.jojo.stand.AbilityInput;
import com.reg21meme.jojo.stand.AbilitySlot;
import com.reg21meme.jojo.stand.StandAbilities;
import com.reg21meme.jojo.stand.StandAbility;
import com.reg21meme.jojo.stand.StandCombat;
import com.reg21meme.jojo.stand.Stun;
import com.reg21meme.jojo.stand.StandManager;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import com.reg21meme.jojo.client.AcceleratedSkyClient;
import com.reg21meme.jojo.client.ModKeyMappings;
import com.reg21meme.jojo.client.OmamoriClient;
import com.reg21meme.jojo.client.book.StandGalleryComponent;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.npc.WanderingTrader;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import org.slf4j.Logger;
import vazkii.patchouli.api.PatchouliAPI;
import vazkii.patchouli.client.book.BookCategory;
import vazkii.patchouli.client.book.gui.GuiBook;
import vazkii.patchouli.client.book.gui.GuiBookCategory;
import vazkii.patchouli.client.book.gui.GuiBookEntry;
import vazkii.patchouli.client.book.gui.button.GuiButtonCategory;
import vazkii.patchouli.common.book.Book;
import vazkii.patchouli.common.book.BookRegistry;

/**
 * Dev only (not in the jar): with {@code -Dcraftingrequiem.screenshotTour=true} (the {@code runScreenshotClient}
 * Gradle task), gives Made in Heaven and plays its Accelerated Rush three times (from the user's eyes, from behind
 * them looking down onto the area, and from in front), then Knife Throw at a plank wall three times (from the user's
 * eyes, from in front, from behind), then a Rapid Strikes combo on the husk three times (from behind, from the user's
 * eyes, from in front; the Basic Attack key held down like a player would), then Accelerated World's racing sky and
 * Universe Reset's racing day (with a Rapid Strikes combo on the husk to show its cracks, runs to show the light blue
 * trail, and its racing weather: rain coming and going, a storm the reset clears), flash and sunrise, then the Training
 * Dummy, the Stand Discs, the omamori (in hand, a tooltip, and a pig outlined red, then green once a right click protects it)
 * and the Stand Compendium's pages (a Stand's profile, stats, moves and facts, and a "???" page), in a copy of a saved world, saves screenshots of each stage
 * to {@code run/screenshots/tour_*.png}, then quits. For checking the visuals without playing.
 */
@EventBusSubscriber(modid = CraftingRequiem.MODID, value = Dist.CLIENT)
final class ScreenshotTour {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final boolean ENABLED = Boolean.getBoolean("craftingrequiem.screenshotTour");
    /** Ticks in the world before anything happens, so the chunks around are loaded and drawn. */
    private static final int SETTLE = 160;

    /**
     * The tour's stages, in order, by tick from the end of the settling. {@code -Ptour=reset,world} (the system property
     * {@code craftingrequiem.tourStages}) runs only those (the user's ask: only tour what a change touches); without
     * it, all of them. Each stage sets itself up (camera, cooldowns, the husk), so the others' ticks are just skipped.
     */
    private record Stage(String name, int from, int to) {}

    /** The book stage's text spreads ({@link #BOOK_SPREADS}, 18 of them, 8 ticks each) from here. */
    private static final int BOOK_PAGES_AT = 1150;
    /** Then Made in Heaven's profile, shot every 30 ticks as its model turns all the way round: it stays in its frame. */
    private static final int BOOK_SPIN_AT = BOOK_PAGES_AT + 8 * 18;
    private static final int BOOK_SPIN_SHOTS = 11;
    private static final int BOOK_DONE = BOOK_SPIN_AT + 2 + 30 * BOOK_SPIN_SHOTS;
    /** Joseph's Glove after the book: in first person, King Crimson chopping with it on, then in third person. */
    private static final int GLOVE_AT = BOOK_DONE + 2;
    private static final int GLOVE_DONE = GLOVE_AT + 44;

    private static final List<Stage> STAGES = List.of(
            new Stage("rush", 0, 106),
            new Stage("knives", 106, 192),
            new Stage("strikes", 192, 356),
            new Stage("world", 356, 448),
            new Stage("reset", 448, 742),
            new Stage("dummy", 742, 820),
            new Stage("discs", 820, 880),
            new Stage("omamori", 880, 972),
            new Stage("book", 972, BOOK_DONE + 2),
            new Stage("glove", GLOVE_AT, GLOVE_DONE));
    private static final Set<String> CHOSEN = chosenStages();

    private static int tick = -1;
    /** Facing the plank wall, for Knife Throw. */
    private static float knifeYaw;
    /** Where the user started and which way they faced; the husk (in the middle of the rush's area). */
    private static float startYaw;
    private static Vec3 start = Vec3.ZERO;
    private static UUID husk;
    private static final List<UUID> mobs = new ArrayList<>();
    /** Rapid Strikes looks down at this pitch, at the husk 2 blocks ahead. */
    private static final float STRIKE_PITCH = 14f;
    /**
     * While a Rapid Strikes combo runs, the view is held at {@link #startYaw} and {@link #STRIKE_PITCH} every frame:
     * a mouse moved over the game window turned it away from the husk mid-combo, so the later strikes missed.
     */
    private static boolean holdView;
    /** The pitch {@link #holdView} holds (Rapid Strikes' unless a stage says otherwise). */
    private static float heldPitch = STRIKE_PITCH;

    private ScreenshotTour() {}

    /** Before each frame is drawn (and the crosshair target picked), after the mouse has turned the player. */
    @SubscribeEvent
    static void onRenderFrame(RenderFrameEvent.Pre event) {
        Minecraft mc = Minecraft.getInstance();
        if (ENABLED && holdView && mc.player != null) {
            mc.player.setYRot(startYaw);
            mc.player.setXRot(heldPitch);
        }
    }

    @SubscribeEvent
    static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (!ENABLED || mc.player == null || mc.level == null || mc.getSingleplayerServer() == null) {
            return;
        }
        mc.options.pauseOnLostFocus = false;
        if (tick < SETTLE - 100) {
            if (mc.screen instanceof DeathScreen || mc.player.isDeadOrDying()) {
                mc.player.respawn(); // the saved world was left on the death screen: what its Respawn button does
                mc.setScreen(null);
                tick = -1; // start over once alive
                return;
            }
            if (mc.screen != null) {
                mc.setScreen(null);
            }
        } else if (mc.screen instanceof PauseScreen) {
            mc.setScreen(null); // a game menu would pause the server, and everything with it
        }
        tick = skipUnchosen(tick + 1);
        switch (tick - SETTLE) {
            case -100 -> onServer(mc, ScreenshotTour::setUp);
            case 0 -> shot(mc, "01_before");
            // from the user's eyes
            case 2 -> rush(mc);
            case 4 -> shot(mc, "02_sets_off");
            case 7 -> shot(mc, "03_first_dash");
            case 13 -> shot(mc, "04_third_dash");
            case 20 -> shot(mc, "05_last_dash");
            case 24 -> shot(mc, "06_back");
            case 26 -> again(mc, CameraType.THIRD_PERSON_BACK, 40f); // from behind, looking down onto the area
            case 40 -> rush(mc);
            case 43 -> shot(mc, "07_behind_first_dash");
            case 48 -> shot(mc, "08_behind_third_dash");
            case 54 -> shot(mc, "09_behind_last_dash");
            case 66 -> shot(mc, "10_behind_back");
            case 68 -> again(mc, CameraType.THIRD_PERSON_FRONT, 20f); // from in front, as the mobs see it
            case 80 -> rush(mc);
            case 85 -> shot(mc, "11_front_second_dash");
            case 92 -> shot(mc, "12_front_fourth_dash");
            case 104 -> shot(mc, "13_front_back");
            // Knife Throw at a plank wall to the left (over the pig): from the user's eyes, then from in front, as
            // their arm comes round, then from behind
            case 106 -> knivesAgain(mc, CameraType.FIRST_PERSON, -6f);
            case 112 -> knives(mc);
            case 114 -> shot(mc, "14_knife_reach");
            case 117 -> shot(mc, "15_knife_pull");
            case 119 -> shot(mc, "16_knife_release");
            case 120 -> shot(mc, "17_knife_flying");
            case 121 -> shot(mc, "17b_knife_trail");
            case 122 -> shot(mc, "18_knife_follow_through");
            case 126 -> shot(mc, "19_knife_lowering");
            case 135 -> shot(mc, "20_knives_stuck");
            case 138 -> knivesAgain(mc, CameraType.THIRD_PERSON_FRONT, -6f);
            case 142 -> knives(mc);
            case 144 -> shot(mc, "21_front_reach");
            case 146 -> shot(mc, "22_front_pocket");
            case 148 -> shot(mc, "23_front_pull");
            case 149 -> shot(mc, "24_front_release");
            case 151 -> shot(mc, "25_front_swing");
            case 153 -> shot(mc, "26_front_top");
            case 158 -> shot(mc, "27_front_lowering");
            case 162 -> knivesAgain(mc, CameraType.THIRD_PERSON_BACK, -6f);
            case 166 -> knives(mc);
            case 172 -> shot(mc, "28_behind_pull");
            case 174 -> shot(mc, "29_behind_flying");
            case 190 -> shot(mc, "30_behind_stuck");
            // Rapid Strikes on the husk, 2 blocks in front: from behind, from the user's eyes, from in front
            case 192 -> strikesAgain(mc, CameraType.THIRD_PERSON_BACK);
            case 200 -> holdAttack(true);
            case 203 -> shot(mc, "31_strike1");
            case 207 -> shot(mc, "32_strike2");
            case 211 -> shot(mc, "33_strike3");
            case 215 -> shot(mc, "34_strike4");
            case 220 -> shot(mc, "35_finisher_rear");
            case 223 -> shot(mc, "36_finisher_slam");
            case 225 -> holdAttack(false);
            // each combo starts after the last one's 1 s rest (its finisher swings ~18 ticks after the press, the rest
            // ends 25 after that), so the shots land on the moves they are named for
            case 238 -> strikesAgain(mc, CameraType.FIRST_PERSON);
            case 246 -> holdAttack(true);
            case 249 -> shot(mc, "37_eyes_strike1");
            case 257 -> shot(mc, "38_eyes_strike3");
            case 266 -> shot(mc, "39_eyes_finisher_rear");
            case 269 -> shot(mc, "40_eyes_finisher_slam");
            case 271 -> holdAttack(false);
            case 284 -> strikesAgain(mc, CameraType.THIRD_PERSON_FRONT);
            case 292 -> holdAttack(true);
            case 295 -> shot(mc, "41_front_strike1");
            case 299 -> shot(mc, "42_front_strike2");
            case 303 -> shot(mc, "43_front_strike3");
            case 307 -> shot(mc, "44_front_strike4");
            case 312 -> shot(mc, "45_front_finisher_rear");
            case 315 -> shot(mc, "46_front_finisher_slam");
            case 317 -> holdAttack(false);
            // a strike, then Knife Throw at once, the button still held (from the user's eyes): Made in Heaven goes
            // straight back behind them until the knives leave (7 ticks), then strikes again
            case 330 -> strikesAgain(mc, CameraType.FIRST_PERSON);
            case 338 -> holdAttack(true);
            case 341 -> shot(mc, "47_strike_then_knives");
            case 342 -> knives(mc);
            case 343 -> shot(mc, "48_knives_stand_going_back");
            case 345 -> shot(mc, "49_knives_stand_back");
            case 351 -> shot(mc, "50_knives_left_striking_again");
            case 353 -> holdAttack(false);
            // Accelerated World (C): the sky races (noon, a day every 2 s), then runs out (cut to 3 s for the tour): it
            // slows down over its last 1.5 s and lands on the real time (noon) as it ends
            case 356 -> skyAgain(mc);
            case 358 -> worldFor(mc, 60);
            case 360 -> shot(mc, "51_world_noon");
            case 367 -> shot(mc, "52_world_sunset");
            case 374 -> shot(mc, "53_world_night");
            case 384 -> shot(mc, "54_world_dawn");
            // its sky's own weather: the tour's clear spell (12000 ticks) runs out ~20 ticks in at 600 a tick, then rain
            case 391 -> {
                shot(mc, "54a_world_own_rain");
                logWeather(mc, "C's sky");
            }
            case 400 -> skyShot(mc, "55_world_slowing");
            case 408 -> skyShot(mc, "55a_world_slowing_more");
            case 414 -> skyShot(mc, "55b_world_nearly_there");
            case 421 -> {
                skyShot(mc, "55c_world_landed");
                logWeather(mc, "after C");
            }
            case 445 -> shot(mc, "56_world_settled");
            // Universe Reset (V): the real day races faster and faster for 12 s, then the white flash and sunrise
            case 448 -> skyAgain(mc);
            // rain due in 60000 ticks: about 108 ticks into the race (as it speeds up), then it stops again
            case 449 -> onServer(mc, player -> player.serverLevel().setWeatherParameters(0, 60000, false, false));
            case 450 -> reset(mc);
            case 456 -> shot(mc, "57_reset_racing_early");
            // a Rapid Strikes combo on the husk meanwhile (from the user's eyes): its hits are stored, and it cracks
            case 458 -> strikesAgain(mc, CameraType.FIRST_PERSON);
            case 466 -> holdAttack(true);
            case 471 -> shot(mc, "57a_cracks_two_strikes");
            case 480 -> shot(mc, "57b_cracks_four_strikes");
            case 490 -> holdAttack(false);
            case 514 -> {
                mc.player.setYRot(startYaw); // Made in Heaven is back behind the user: the husk in full view
                mc.player.setXRot(STRIKE_PITCH);
            }
            case 516 -> shot(mc, "57c_cracks_after_finisher");
            // the light blue trail while V speeds the user up: running sideways, seen from behind, then a sprint from
            // the user's eyes (nothing of it ahead of them)
            case 518 -> run(mc, CameraType.THIRD_PERSON_BACK, true);
            case 524 -> shot(mc, "57d_trail_running");
            case 527 -> shot(mc, "57e_trail_running_on");
            case 529 -> stopRunning(mc);
            case 533 -> shot(mc, "57f_trail_fading");
            case 535 -> run(mc, CameraType.FIRST_PERSON, false);
            case 540 -> shot(mc, "57g_trail_from_the_eyes");
            case 542 -> stopRunning(mc);
            case 548 -> skyAgain(mc);
            case 554 -> weatherShot(mc, "58_reset_racing_mid");
            case 562 -> weatherShot(mc, "58a_reset_rain");
            case 568 -> weatherShot(mc, "58b_reset_rain_on");
            case 580 -> weatherShot(mc, "58c_reset_rain_gone");
            case 620 -> weatherShot(mc, "59_reset_racing_late");
            // a storm right before the reset (forced, to show it clearing; the race's own rain is random)
            case 674 -> onServer(mc, player -> player.serverLevel().setWeatherParameters(0, 999999, true, true));
            case 686 -> weatherShot(mc, "60_reset_storm_before_it");
            case 692 -> shot(mc, "61_reset_flash"); // the racing clock shatters over it
            case 695 -> shot(mc, "61a_reset_clock_shattering");
            case 699 -> shot(mc, "61b_reset_clock_falling");
            case 704 -> shot(mc, "62_reset_flash_fading");
            case 740 -> weatherShot(mc, "63_reset_sunrise");
            // the Training Dummy: two on a flat floor ahead (one bare, one in armor), hit, its menu, the replay fading
            case 742 -> dummies(mc);
            case 748 -> shot(mc, "62_dummies");
            case 750 -> hitDummies(mc);
            case 752 -> shot(mc, "63_dummies_hit");
            case 758 -> hitDummies(mc);
            case 760 -> shot(mc, "64_dummies_hit_again");
            case 762 -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            case 764 -> shot(mc, "65_dummies_from_behind_the_user");
            case 766 -> {
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                onServer(mc, player -> {
                    if (player.serverLevel().getEntity(dummies.get(1)) instanceof TrainingDummy dummy) {
                        dummy.openMenu(player);
                    }
                });
            }
            case 772 -> shot(mc, "66_dummy_menu");
            case 774 -> {
                mc.player.closeContainer();
                onServer(mc, player -> forEachDummy(player, dummy -> dummy.setReplaySeconds(2)));
            }
            case 776 -> hitDummies(mc);
            case 784 -> shot(mc, "67_replay_2s_fresh");
            case 808 -> shot(mc, "68_replay_2s_fading");
            // Stand Discs: one in hand, a Wandering Trader's offers, a disc trade and his line, a swap, an Empty Disc
            // storing the Stand, and each disc's tooltip in the inventory
            case 820 -> discs(mc);
            case 826 -> shot(mc, "69_disc_in_hand");
            case 828 -> mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
            case 832 -> shot(mc, "70_disc_held_from_front");
            case 834 -> {
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                onServer(mc, player -> withTrader(player, trader -> {
                    trader.setTradingPlayer(player);
                    trader.openTradingScreen(player, trader.getDisplayName(), 1);
                }));
            }
            case 840 -> shot(mc, "71_trader_offers");
            case 842 -> {
                mc.player.closeContainer();
                onServer(mc, player -> withTrader(player, trader -> {
                    trader.getOffers().stream().filter(offer -> offer.getResult().getItem() instanceof StandDiscItem)
                            .findFirst().ifPresent(offer -> {
                                trader.setTradingPlayer(player);
                                trader.notifyTrade(offer); // as a trade does: he says his line
                                trader.setTradingPlayer(null);
                                log("trade", offer.getResult() + " for " + offer.getBaseCostA());
                            });
                }));
            }
            case 846 -> shot(mc, "72_trader_line");
            case 848 -> mc.gameMode.useItem(mc.player, InteractionHand.MAIN_HAND); // the King Crimson disc: a swap
            case 852 -> shot(mc, "73_disc_swapped");
            case 854 -> mc.player.getInventory().selected = 2;
            case 856 -> mc.gameMode.useItem(mc.player, InteractionHand.MAIN_HAND); // an Empty Disc: stores it
            case 860 -> {
                shot(mc, "74_stand_stored");
                onServer(mc, player -> log("stand after storing", StandManager.getStand(player).map(StandType::id)));
                mc.setScreen(new InventoryScreen(mc.player));
                tooltipSlot = 0;
            }
            case 864 -> shot(mc, "75_tooltip_slot0");
            case 866 -> tooltipSlot = 1;
            case 868 -> shot(mc, "76_tooltip_slot1");
            case 870 -> tooltipSlot = 2;
            case 872 -> shot(mc, "77_tooltip_slot2");
            case 874 -> {
                tooltipSlot = -1;
                mc.setScreen(null);
            }
            // Omamori: the four in the hotbar; King Crimson's in hand from the user's eyes and from in front, each of
            // the others in hand, and one's tooltip. Each shot waits 8 ticks after the item changes: it rises into
            // view first (in 4 ticks the shots caught nothing in hand)
            case 880 -> omamori(mc);
            case 890 -> shot(mc, "78_omamori_in_hand");
            case 892 -> mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
            case 896 -> shot(mc, "79_omamori_from_front");
            case 898 -> {
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                mc.player.getInventory().selected = 1;
            }
            case 906 -> shot(mc, "80_the_hand_omamori");
            case 908 -> mc.player.getInventory().selected = 2;
            case 916 -> shot(mc, "81_sticky_fingers_omamori");
            case 918 -> mc.player.getInventory().selected = 3;
            case 926 -> shot(mc, "82_star_platinum_omamori");
            case 928 -> {
                mc.setScreen(new InventoryScreen(mc.player));
                tooltipSlot = 0;
            }
            case 932 -> shot(mc, "83_omamori_tooltip");
            case 934 -> {
                tooltipSlot = -1;
                mc.setScreen(null);
            }
            // its job: a pig ahead outlined red (not protected), a real right click (the use key) turns it green, and
            // another turns it back red
            case 936 -> omamoriTarget(mc);
            case 946 -> shot(mc, "84_omamori_not_protected");
            case 948, 958 -> KeyMapping.click(mc.options.keyUse.getKey());
            case 956 -> {
                shot(mc, "85_omamori_protected");
                logOmamoriPig(mc);
            }
            case 966 -> {
                shot(mc, "86_omamori_not_protected_again");
                logOmamoriPig(mc);
                holdView = false;
                heldPitch = STRIKE_PITCH;
            }
            case 970 -> {
                onServer(mc, ScreenshotTour::logMobs);
                onServer(mc, player -> forEachDummy(player, dummy -> log("dummy", dummy.getTotal() + " total, health "
                        + dummy.getHealth() + ", armor " + dummy.getArmorValue())));
            }
            // the Stand Compendium: King Crimson and Made in Heaven had, Wonder of U not yet (a "???" silhouette),
            // then had too; the gallery's tabs (all, S, and C with no Stands yet) before and after
            case 972 -> bookSetUp(mc, false);
            case 980 -> PatchouliAPI.get().openBookGUI(StandCompendium.BOOK_ID);
            case 990 -> shot(mc, "87_book_landing");
            case 992 -> openBookCategory("stands");
            case 1000 -> shot(mc, "88_book_stands");
            case 1002 -> openBookEntry("gallery/all", 0);
            case 1003 -> shot(mc, "89a_book_gallery_all_opening"); // the first frames: already idling, no summon
            case 1014 -> shot(mc, "89_book_gallery_all");
            // from here on the tabs and cards are really clicked (through the book's own click handling)
            case 1016 -> clickBook(mc, false, StandGalleryComponent.tabCentre(1)); // S
            case 1028 -> shot(mc, "90_book_gallery_s");
            case 1030 -> clickBook(mc, false, StandGalleryComponent.tabCentre(4)); // C
            case 1036 -> shot(mc, "91_book_gallery_c");
            case 1037 -> clickBook(mc, false, StandGalleryComponent.tabCentre(2)); // A
            case 1038 -> clickBook(mc, true, StandGalleryComponent.cardCentre(0)); // King Crimson's card
            case 1039 -> shot(mc, "92a_book_king_crimson_opening");
            case 1046 -> clickBook(mc, false, new int[] {58, 80}); // its model: starts dragging it round
            case 1048 -> shot(mc, "92_book_king_crimson_profile");
            case 1050 -> openBookEntry("stands/king_crimson", 2);
            case 1056 -> shot(mc, "93_book_king_crimson_moves");
            case 1058 -> openBookEntry("stands/made_in_heaven", 0);
            case 1059 -> shot(mc, "94a_book_made_in_heaven_opening");
            case 1068 -> shot(mc, "94_book_made_in_heaven_profile");
            case 1070 -> openBookEntry("stands/wonder_of_u_unknown", 0);
            case 1080 -> shot(mc, "95_book_wonder_of_u_unknown");
            case 1082 -> bookSetUp(mc, true);
            case 1090 -> openBookEntry("gallery/s", 0);
            case 1102 -> shot(mc, "96_book_gallery_s_all_had");
            case 1104 -> openBookEntry("stands/wonder_of_u", 0);
            case 1114 -> shot(mc, "97_book_wonder_of_u_profile");
            case 1116 -> openBookCategory("basics"); // what a Stand is, on its own page
            case 1122 -> shot(mc, "98_book_stand_basics");
            case 1124 -> openBookCategory("items"); // the Items tab: discs, the glove, omamori, the dummy
            case 1130 -> shot(mc, "99_book_items");
            case 1132 -> openBookCategory("stands_by_number");
            case 1138 -> shot(mc, "99a_book_every_stand");
            // the Stands page again, a letter typed in its search bar: Patchouli builds its buttons again, and the Every
            // Stand one must stay hidden
            case 1140 -> openBookCategory("stands");
            case 1142 -> typeInBook(mc, 'a');
            case 1148 -> {
                shot(mc, "99b_book_stands_searched");
                logCategoryButtons(mc);
            }
            case BOOK_DONE -> mc.setScreen(null);
            // Joseph's Glove: worn on the hand in first person (8 ticks for the hand to rise), King Crimson chopping
            // the husk with it on (the Basic Attack key held), then from in front and from behind
            case GLOVE_AT -> glove(mc);
            case GLOVE_AT + 10 -> shot(mc, "99e_glove_first_person");
            case GLOVE_AT + 12 -> holdAttack(true);
            case GLOVE_AT + 16 -> shot(mc, "99f_glove_chop");
            case GLOVE_AT + 22 -> {
                holdAttack(false);
                holdView = false;
                mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
                // the husk out of the camera's way, and the Stand put away (it hid the arm from behind)
                onServer(mc, player -> {
                    logMobs(player);
                    if (player.serverLevel().getEntity(husk) instanceof Mob mob) {
                        Vec3 right = Vec3.directionFromRotation(0f, startYaw + 90f);
                        mob.teleportTo(mob.getX() + right.x * 8, mob.getY(), mob.getZ() + right.z * 8);
                    }
                    if (StandManager.getSummoned(player) != null) {
                        StandManager.toggleSummon(player);
                    }
                    player.connection.teleport(player.getX(), player.getY(), player.getZ(), startYaw, 0f);
                });
            }
            case GLOVE_AT + 30 -> shot(mc, "99g_glove_front");
            case GLOVE_AT + 32 -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            case GLOVE_AT + 40 -> {
                shot(mc, "99h_glove_back");
                mc.options.setCameraType(CameraType.FIRST_PERSON);
            }
            case GLOVE_DONE -> LOGGER.info("Screenshot tour: done");
            case GLOVE_DONE + 2 -> mc.stop();
            default -> bookPages(mc, tick - SETTLE);
        }
    }

    private static Set<String> chosenStages() {
        String list = System.getProperty("craftingrequiem.tourStages", "").trim();
        Set<String> names = STAGES.stream().map(Stage::name).collect(Collectors.toSet());
        if (list.isEmpty()) {
            return names;
        }
        Set<String> chosen = Arrays.stream(list.split(",")).map(String::trim).filter(name -> !name.isEmpty())
                .collect(Collectors.toSet());
        chosen.stream().filter(name -> !names.contains(name))
                .forEach(name -> LOGGER.warn("Screenshot tour: no stage {} (there are {})", name, names));
        LOGGER.info("Screenshot tour: only {}", chosen);
        return chosen;
    }

    /** Past the stages not chosen (they are in order, so one pass skips a run of them). */
    private static int skipUnchosen(int tick) {
        int t = tick - SETTLE;
        for (Stage stage : STAGES) {
            if (t >= stage.from() && t < stage.to() && !CHOSEN.contains(stage.name())) {
                t = stage.to();
            }
        }
        return t + SETTLE;
    }

    /**
     * Daytime, clear, Made in Heaven given and out, and mobs that stay put: a husk in the middle of the rush's area
     * (it takes every dash), a villager further in, a pig beside the user (outside the area) and an iron golem
     * further off.
     */
    private static void setUp(ServerPlayer player) {
        MinecraftServer server = player.getServer();
        ServerLevel level = player.serverLevel();
        level.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, server);
        level.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false, server);
        level.setDayTime(6000);
        level.setWeatherParameters(12000, 0, false, false);
        // hostile mobs already in the saved world (a slime killed the user while the tour settled, so nothing worked)
        level.getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(128), mob -> mob instanceof Enemy)
                .forEach(Entity::discard);
        StandManager.giveStand(player, ModStands.MADE_IN_HEAVEN.get());
        StandManager.toggleSummon(player);
        player.connection.teleport(player.getX(), player.getY(), player.getZ(), player.getYRot(), 8f);

        Vec3 forward = Vec3.directionFromRotation(0f, player.getYRot());
        Vec3 left = new Vec3(forward.z, 0, -forward.x);
        double middle = ModCommonConfig.ACCELERATED_RUSH_LENGTH.get() / 2;
        spawn(level, EntityType.HUSK, player.position().add(forward.scale(middle)));
        spawn(level, EntityType.VILLAGER, player.position().add(forward.scale(middle + 2)).add(left.scale(-1.2)));
        spawn(level, EntityType.PIG, player.position().add(left.scale(4)));
        spawn(level, EntityType.IRON_GOLEM, player.position().add(forward.scale(middle * 2 + 4)).add(left.scale(1.5)));
        // a plank wall for Knife Throw, to the left past the pig
        for (int across = -2; across <= 2; across++) {
            Vec3 column = player.position().add(left.scale(7)).add(forward.scale(across));
            int ground = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, (int) Math.floor(column.x), (int) Math.floor(column.z));
            for (int up = 0; up < 4; up++) {
                level.setBlockAndUpdate(BlockPos.containing(column.x, ground + up, column.z), Blocks.OAK_PLANKS.defaultBlockState());
            }
        }
        knifeYaw = player.getYRot() - 90f;
        startYaw = player.getYRot();
        start = player.position();
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY); // the Stand only takes clicks with it empty
        LOGGER.info("Screenshot tour: set up at {}", player.position());
    }

    private static void spawn(ServerLevel level, EntityType<? extends Mob> type, Vec3 at) {
        int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, (int) Math.floor(at.x), (int) Math.floor(at.z));
        Mob mob = type.spawn(level, BlockPos.containing(at.x, y, at.z), MobSpawnType.COMMAND);
        if (mob != null && type == EntityType.HUSK) {
            husk = mob.getUUID();
        }
        if (mob instanceof Zombie zombie) {
            zombie.setBaby(false); // a baby husk (spawned now and then) is under the strikes' line of sight
        }
        if (mob != null) {
            mob.setNoAi(true);
            mob.setYRot(level.random.nextFloat() * 360f);
            mob.setYHeadRot(mob.getYRot());
            mob.setYBodyRot(mob.getYRot());
            mobs.add(mob.getUUID());
        }
    }

    /**
     * Ready for the next Rapid Strikes combo: the user stands where they started, facing the way they did, with the husk
     * 2 blocks in front of them on a flat floor (put back: the last combo knocked it away), with another camera; the mobs are healed. The main hand
     * is emptied and dropped items cleared away (a mob killed earlier dropped rotten flesh, which the user picked up: with
     * anything in the hand, left click is an ordinary punch).
     */
    private static void strikesAgain(Minecraft mc, CameraType camera) {
        mc.options.setCameraType(camera);
        holdView = true;
        onServer(mc, player -> {
            logMobs(player);
            forEachMob(player, mob -> mob.setHealth(mob.getMaxHealth()));
            ServerLevel level = player.serverLevel();
            player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            level.getEntitiesOfClass(ItemEntity.class, player.getBoundingBox().inflate(32)).forEach(Entity::discard);
            // a flat floor, the user on it where they started and the husk 2 blocks ahead, level with them: the saved
            // world may have pits and steps here, and a husk a block lower is under the crosshair's line
            Vec3 forward = Vec3.directionFromRotation(0f, startYaw);
            Vec3 right = new Vec3(-forward.z, 0, forward.x);
            int floor = BlockPos.containing(start).getY();
            for (int ahead = -2; ahead <= 5; ahead++) {
                for (int side = -2; side <= 2; side++) {
                    Vec3 column = start.add(forward.scale(ahead)).add(right.scale(side));
                    BlockPos ground = BlockPos.containing(column.x, floor - 1, column.z);
                    level.setBlockAndUpdate(ground, Blocks.GRASS_BLOCK.defaultBlockState());
                    for (int up = 1; up <= 4; up++) {
                        level.setBlockAndUpdate(ground.above(up), Blocks.AIR.defaultBlockState());
                    }
                }
            }
            Vec3 strikeAt = new Vec3(start.x, floor, start.z).add(forward.scale(2.0));
            if (level.getEntity(husk) instanceof Mob mob) {
                mob.teleportTo(strikeAt.x, strikeAt.y, strikeAt.z);
                mob.setDeltaMovement(Vec3.ZERO);
            }
            player.connection.teleport(start.x, floor, start.z, startYaw, STRIKE_PITCH);
        });
    }

    /** Holds the Stand Attack key down (or lets it go), as the player would: the client sends it like a real press. */
    private static void holdAttack(boolean down) {
        Minecraft mc = Minecraft.getInstance();
        onServer(mc, player -> log("strikes " + (down ? "press" : "release"), "busy "
                + StandAbilities.activeToggle(player).map(StandAbility::name).orElse("-")
                + ", hand " + player.getMainHandItem() + ", stand " + (StandManager.getSummoned(player) != null)
                + ", stunned " + Stun.isStunned(player) + ", blocking " + StandCombat.isBlocking(player)
                + ", step " + StandCombat.state(player).comboStep() + " at " + StandCombat.state(player).lastAttackAt()
                + ", now " + player.level().getGameTime() + ", client hand " + mc.player.getMainHandItem()
                + ", husk " + (player.serverLevel().getEntity(husk) instanceof Mob mob ? mob.position() : null)
                + ", user " + player.position() + " yaw " + player.getYRot() + " pitch " + player.getXRot()));
        if (down) {
            KeyMapping.click(ModKeyMappings.BASIC_ATTACK.getKey());
        }
        ModKeyMappings.BASIC_ATTACK.setDown(down);
        holdView = down;
    }

    private static void rush(Minecraft mc) {
        onServer(mc, player -> log("Z", StandAbilities.use(player, AbilitySlot.ABILITY_1, AbilityInput.NONE)));
    }

    /** C, lasting {@code ticks} (the setting changed for the press only, in memory, so it runs out within the stage). */
    private static void worldFor(Minecraft mc, int ticks) {
        onServer(mc, player -> {
            int was = ModCommonConfig.ACCELERATED_WORLD_DURATION.get();
            ModCommonConfig.ACCELERATED_WORLD_DURATION.set(ticks);
            log("C", StandAbilities.use(player, AbilitySlot.ABILITY_3, AbilityInput.NONE));
            ModCommonConfig.ACCELERATED_WORLD_DURATION.set(was);
        });
    }

    /** A shot, with the time of day the sky shows and how fast it moves (day ticks a tick). */
    private static void skyShot(Minecraft mc, String name) {
        shot(mc, name);
        LOGGER.info("Screenshot tour: {}: sky at {} day ticks, moving {} a tick", name,
                Math.round(AcceleratedSkyClient.clockTime(mc.level, 0f) % 24000), Math.round(AcceleratedSkyClient.clockSpeed(mc.level)));
    }

    /** Running away from the mobs: sideways (to the left, so the trail goes across the view) or sprinting forward. */
    private static void run(Minecraft mc, CameraType camera, boolean sideways) {
        mc.options.setCameraType(camera);
        mc.player.setYRot(startYaw + 180f);
        mc.player.setYHeadRot(startYaw + 180f);
        mc.player.setXRot(sideways ? 12f : 0f);
        (sideways ? mc.options.keyLeft : mc.options.keyUp).setDown(true);
        mc.options.keySprint.setDown(!sideways);
    }

    private static void stopRunning(Minecraft mc) {
        mc.options.keyLeft.setDown(false);
        mc.options.keyUp.setDown(false);
        mc.options.keySprint.setDown(false);
    }

    private static void weatherShot(Minecraft mc, String name) {
        shot(mc, name);
        logWeather(mc, name);
    }

    /** The weather as this client draws it and as the server has it. */
    private static void logWeather(Minecraft mc, String when) {
        float rain = mc.level.getRainLevel(1f);
        float thunder = mc.level.getThunderLevel(1f);
        onServer(mc, player -> {
            ServerLevel level = player.serverLevel();
            log("weather " + when, String.format("drawn rain %.2f thunder %.2f; real rain %.2f thunder %.2f, timers rain %s %d thunder %s %d clear %d",
                    rain, thunder, level.rainLevel, level.thunderLevel, level.getLevelData().isRaining(),
                    player.server.getWorldData().overworldData().getRainTime(), level.getLevelData().isThundering(),
                    player.server.getWorldData().overworldData().getThunderTime(),
                    player.server.getWorldData().overworldData().getClearWeatherTime()));
        });
    }

    private static void reset(Minecraft mc) {
        onServer(mc, player -> log("V", StandAbilities.use(player, AbilitySlot.ULTIMATE, AbilityInput.NONE)));
    }

    /** First person, looking up at the western sky (where the sun sets), for Accelerated World and Universe Reset. */
    private static void skyAgain(Minecraft mc) {
        mc.options.setCameraType(CameraType.FIRST_PERSON);
        mc.player.setYRot(90f);
        mc.player.setYHeadRot(90f);
        mc.player.setXRot(-25f);
        onServer(mc, StandAbilities::resetCooldowns);
    }

    private static void knives(Minecraft mc) {
        onServer(mc, player -> log("X", StandAbilities.use(player, AbilitySlot.ABILITY_2, AbilityInput.NONE)));
    }

    /** Facing the plank wall with another camera for the next Knife Throw; the mobs are healed, the cooldowns cleared. */
    private static void knivesAgain(Minecraft mc, CameraType camera, float pitch) {
        mc.player.setYRot(knifeYaw);
        mc.player.setYHeadRot(knifeYaw);
        again(mc, camera, pitch);
    }

    /** Another camera for the next rush: the mobs' health is logged and put back, and the cooldown cleared. */
    private static void again(Minecraft mc, CameraType camera, float pitch) {
        mc.options.setCameraType(camera);
        mc.player.setXRot(pitch);
        onServer(mc, player -> {
            logMobs(player);
            forEachMob(player, mob -> mob.setHealth(mob.getMaxHealth()));
            StandAbilities.resetCooldowns(player);
        });
    }

    private static final List<UUID> dummies = new ArrayList<>();

    /**
     * Two Training Dummies 5 blocks ahead on a flat floor, facing the user: a bare one on the left, one in an iron
     * helmet, a diamond chestplate, golden leggings and leather boots on the right. The mobs are sent away.
     */
    private static void dummies(Minecraft mc) {
        mc.options.setCameraType(CameraType.FIRST_PERSON);
        holdView = false;
        onServer(mc, player -> {
            ServerLevel level = player.serverLevel();
            forEachMob(player, Entity::discard);
            Vec3 forward = Vec3.directionFromRotation(0f, startYaw);
            Vec3 right = new Vec3(-forward.z, 0, forward.x);
            int floor = flatFloor(player);
            player.connection.teleport(start.x, floor, start.z, startYaw, 10f);
            for (int k = 0; k < 2; k++) {
                Vec3 at = new Vec3(start.x, floor, start.z).add(forward.scale(5)).add(right.scale(k == 0 ? -1.6 : 1.6));
                TrainingDummy dummy = ModEntities.TRAINING_DUMMY.get().create(level);
                if (dummy == null) {
                    continue;
                }
                dummy.moveTo(at.x, at.y, at.z, startYaw + 180f, 0f);
                dummy.setYBodyRot(startYaw + 180f);
                if (k == 1) {
                    dummy.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
                    dummy.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.DIAMOND_CHESTPLATE));
                    dummy.setItemSlot(EquipmentSlot.LEGS, new ItemStack(Items.GOLDEN_LEGGINGS));
                    dummy.setItemSlot(EquipmentSlot.FEET, new ItemStack(Items.LEATHER_BOOTS));
                }
                level.addFreshEntity(dummy);
                dummies.add(dummy.getUUID());
            }
        });
    }

    /** The Wandering Trader of the discs stage. */
    private static UUID trader;
    /** The hotbar slot whose item's tooltip is drawn over the inventory screen (the mouse isn't moved), or -1. */
    private static int tooltipSlot = -1;

    /**
     * On the flat floor, Made in Heaven put away, a King Crimson disc in the hand (hotbar slot 0) and four Empty
     * Discs in slot 2, and a Wandering Trader standing still ahead, facing the user.
     */
    private static void discs(Minecraft mc) {
        mc.options.setCameraType(CameraType.FIRST_PERSON);
        holdView = false;
        onServer(mc, player -> {
            ServerLevel level = player.serverLevel();
            forEachMob(player, Entity::discard);
            forEachDummy(player, Entity::discard);
            int floor = flatFloor(player);
            player.connection.teleport(start.x, floor, start.z, startYaw, 12f);
            if (StandManager.getSummoned(player) != null) {
                StandManager.toggleSummon(player);
            }
            player.getInventory().clearContent();
            player.getInventory().setItem(0, StandDiscs.disc(ModStands.KING_CRIMSON.get()));
            player.getInventory().setItem(2, new ItemStack(ModItems.EMPTY_STAND_DISC.get(), 4));
            player.getInventory().selected = 0;
            Vec3 forward = Vec3.directionFromRotation(0f, startYaw);
            Vec3 at = new Vec3(start.x, floor, start.z).add(forward.scale(3.2));
            WanderingTrader wanderer = EntityType.WANDERING_TRADER.create(level);
            if (wanderer != null) {
                wanderer.moveTo(at.x, at.y, at.z, startYaw + 180f, 0f);
                wanderer.setYHeadRot(startYaw + 180f);
                wanderer.setYBodyRot(startYaw + 180f);
                wanderer.setNoAi(true);
                level.addFreshEntity(wanderer);
                trader = wanderer.getUUID();
            }
        });
        mc.player.getInventory().selected = 0;
    }

    /** On the flat floor, the Stand put away, the four omamori in hotbar slots 0 to 3, King Crimson's in hand. */
    private static void omamori(Minecraft mc) {
        mc.options.setCameraType(CameraType.FIRST_PERSON);
        holdView = false;
        onServer(mc, player -> {
            forEachMob(player, Entity::discard);
            forEachDummy(player, Entity::discard);
            withTrader(player, Entity::discard);
            int floor = flatFloor(player);
            player.connection.teleport(start.x, floor, start.z, startYaw, 12f);
            if (StandManager.getSummoned(player) != null) {
                StandManager.toggleSummon(player);
            }
            player.getInventory().clearContent();
            for (int slot = 0; slot < ModItems.OMAMORI.size(); slot++) {
                player.getInventory().setItem(slot, new ItemStack(ModItems.OMAMORI.get(slot).get()));
            }
            player.getInventory().selected = 0;
        });
        mc.player.getInventory().selected = 0;
    }

    /**
     * Joseph's Glove in the hand and King Crimson out, the husk 2 blocks ahead on a flat floor (spawned again if an
     * earlier stage cleared the mobs away), healed.
     */
    private static void glove(Minecraft mc) {
        strikesAgain(mc, CameraType.FIRST_PERSON);
        onServer(mc, player -> {
            ServerLevel level = player.serverLevel();
            if (!(level.getEntity(husk) instanceof Mob)) {
                Vec3 forward = Vec3.directionFromRotation(0f, startYaw);
                spawn(level, EntityType.HUSK, new Vec3(start.x, BlockPos.containing(start).getY(), start.z).add(forward.scale(2.0)));
            }
            StandManager.giveStand(player, ModStands.KING_CRIMSON.get());
            StandManager.toggleSummon(player);
            player.getInventory().clearContent();
            player.getInventory().setItem(0, new ItemStack(ModItems.JOSEPH_GLOVE.get()));
            player.getInventory().selected = 0;
        });
        mc.player.getInventory().selected = 0;
    }

    /** The pig the omamori picks out. */
    private static UUID omamoriPig;
    /** Looking down at the pig 3 blocks ahead: its middle, from the user's eyes. */
    private static final float OMAMORI_PITCH = (float) Math.toDegrees(Math.atan2(1.62 - 0.45, 3.0));

    /** A still pig 3 blocks ahead on the flat floor, the view held down at it, King Crimson's omamori in hand. */
    private static void omamoriTarget(Minecraft mc) {
        mc.options.setCameraType(CameraType.FIRST_PERSON);
        mc.player.getInventory().selected = 0;
        heldPitch = OMAMORI_PITCH;
        holdView = true;
        onServer(mc, player -> {
            ServerLevel level = player.serverLevel();
            player.getInventory().selected = 0;
            int floor = flatFloor(player);
            player.connection.teleport(start.x, floor, start.z, startYaw, OMAMORI_PITCH);
            Vec3 at = new Vec3(start.x, floor, start.z).add(Vec3.directionFromRotation(0f, startYaw).scale(3.0));
            Pig pig = EntityType.PIG.create(level);
            if (pig != null) {
                pig.moveTo(at.x, at.y, at.z, startYaw + 90f, 0f);
                pig.setYHeadRot(startYaw + 90f);
                pig.setYBodyRot(startYaw + 90f);
                pig.setNoAi(true);
                level.addFreshEntity(pig);
                omamoriPig = pig.getUUID();
            }
        });
    }

    /** Whether the server has the pig protected, and whether this client outlines it and protects it. */
    private static void logOmamoriPig(Minecraft mc) {
        Entity seen = null;
        if (mc.level != null) {
            for (Entity entity : mc.level.entitiesForRendering()) {
                if (entity.getUUID().equals(omamoriPig)) {
                    seen = entity;
                }
            }
        }
        String client = seen == null ? "client: no pig" : "client: outlined " + OmamoriClient.isOutlined(seen)
                + ", protected " + Omamori.protects(mc.player, seen);
        onServer(mc, player -> log("omamori", "server: pig protected " + (omamoriPig != null
                && player.serverLevel().getEntity(omamoriPig) instanceof Pig pig && Omamori.protects(player, pig))
                + "; " + client));
    }

    /**
     * The book closed, and the Stands the user has had: King Crimson and Made in Heaven (given in turn, Made in Heaven
     * last, so it is theirs), and Wonder of U too when {@code wonderOfU}. Giving one syncs the list, which rebuilds the
     * book's pages.
     */
    private static void bookSetUp(Minecraft mc, boolean wonderOfU) {
        mc.setScreen(null);
        onServer(mc, player -> {
            if (wonderOfU) {
                StandManager.giveStand(player, ModStands.WONDER_OF_U.get());
            }
            StandManager.giveStand(player, ModStands.KING_CRIMSON.get());
            StandManager.giveStand(player, ModStands.MADE_IN_HEAVEN.get());
            log("book", "known " + StandManager.data(player).knownStands());
        });
    }

    /** The book's text spreads (entry, page), opened one after another from {@link #BOOK_PAGES_AT}, each shot 6 ticks in. */
    private static final String[][] BOOK_SPREADS = {
            {"stands/king_crimson", "2"}, {"stands/king_crimson", "4"}, {"stands/king_crimson", "6"},
            {"stands/king_crimson", "8"},
            {"stands/made_in_heaven", "2"}, {"stands/made_in_heaven", "4"}, {"stands/made_in_heaven", "6"},
            {"stands/made_in_heaven", "8"}, {"stands/made_in_heaven", "10"}, {"stands/made_in_heaven", "12"},
            {"stands/wonder_of_u", "2"}, {"stands/wonder_of_u", "4"}, {"stands/wonder_of_u", "6"},
            {"basics/blocking", "0"}, {"items/stand_discs", "0"}, {"items/joseph_glove", "0"},
            {"items/omamori", "0"}, {"items/training_dummy", "0"}};

    /** The book stage's later ticks: its text spreads, then Made in Heaven turning. */
    private static void bookPages(Minecraft mc, int t) {
        if (t >= BOOK_PAGES_AT && t < BOOK_PAGES_AT + 8 * BOOK_SPREADS.length) {
            String[] spread = BOOK_SPREADS[(t - BOOK_PAGES_AT) / 8];
            switch ((t - BOOK_PAGES_AT) % 8) {
                case 0 -> openBookEntry(spread[0], Integer.parseInt(spread[1]));
                case 6 -> shot(mc, "99c_book_" + spread[0].substring(spread[0].indexOf('/') + 1) + "_" + spread[1]);
                default -> {}
            }
        } else if (t == BOOK_SPIN_AT) {
            openBookEntry("stands/made_in_heaven", 0);
        } else if (t > BOOK_SPIN_AT && t < BOOK_DONE && (t - BOOK_SPIN_AT - 2) % 30 == 0) {
            shot(mc, "99d_book_made_in_heaven_turning_" + (t - BOOK_SPIN_AT - 2) / 30);
        }
    }

    /** A letter typed into the open book (a category's search bar takes it). */
    private static void typeInBook(Minecraft mc, char letter) {
        if (mc.screen != null) {
            LOGGER.info("Screenshot tour: typed '{}' in the book, taken {}", letter, mc.screen.charTyped(letter, 0));
        }
    }

    /** Which category buttons the open book has, and whether each is shown. */
    private static void logCategoryButtons(Minecraft mc) {
        if (mc.screen instanceof GuiBook book) {
            for (var child : book.children()) {
                if (child instanceof GuiButtonCategory button) {
                    LOGGER.info("Screenshot tour: category button {} shown {}",
                            button.getCategory() == null ? "(index)" : button.getCategory().getId(), button.visible);
                }
            }
        }
    }

    /** The Stand Compendium open at an entry ("stands/king_crimson") on a page (its spread: page / 2). */
    private static void openBookEntry(String entry, int page) {
        PatchouliAPI.get().openBookEntry(StandCompendium.BOOK_ID, CraftingRequiem.id(entry), page);
    }

    /**
     * A left click on the open book, at a point on its left or right page (the page's own coordinates), through the
     * book's real click handling (after the GUI scale, which is 1 at this size); logs where it went.
     */
    private static void clickBook(Minecraft mc, boolean rightPage, int[] at) {
        if (!(mc.screen instanceof GuiBook book)) {
            LOGGER.info("Screenshot tour: book click, but no book is open");
            return;
        }
        double x = book.bookLeft + (rightPage ? GuiBook.RIGHT_PAGE_X : GuiBook.LEFT_PAGE_X) + at[0] + 0.5;
        double y = book.bookTop + GuiBook.TOP_PADDING + at[1] + 0.5;
        boolean handled = book.mouseClickedScaled(x, y, 0);
        mc.tell(() -> LOGGER.info("Screenshot tour: book click at {} {} ({} page) handled {}, now at {}", at[0], at[1],
                rightPage ? "right" : "left", handled,
                mc.screen instanceof GuiBookEntry entry ? entry.getEntry().getId() : mc.screen));
    }

    /** The Stand Compendium open at a category's list. */
    private static void openBookCategory(String category) {
        Book book = BookRegistry.INSTANCE.books.get(StandCompendium.BOOK_ID);
        BookCategory opened = book.getContents().categories.get(CraftingRequiem.id(category));
        book.getContents().openLexiconGui(new GuiBookCategory(book, opened), false);
    }

    private static void withTrader(ServerPlayer player, Consumer<WanderingTrader> action) {
        if (trader != null && player.serverLevel().getEntity(trader) instanceof WanderingTrader wanderer) {
            action.accept(wanderer);
        }
    }

    /** The real tooltip of a hotbar slot's item, drawn over the inventory screen where the mouse would be. */
    @SubscribeEvent
    static void onScreenRender(ScreenEvent.Render.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (!ENABLED || tooltipSlot < 0 || mc.player == null || !(event.getScreen() instanceof InventoryScreen screen)) {
            return;
        }
        ItemStack stack = mc.player.getInventory().getItem(tooltipSlot);
        if (stack.isEmpty()) {
            return;
        }
        int x = screen.getGuiLeft() + 8 + 18 * tooltipSlot + 8;
        int y = screen.getGuiTop() + 142 + 8;
        event.getGuiGraphics().renderTooltip(mc.font, stack, x, y);
    }

    /** A punch, a bite and a Rapid Strike on each dummy, and a knife's bleed (it bleeds on its own after). */
    private static void hitDummies(Minecraft mc) {
        onServer(mc, player -> forEachDummy(player, dummy -> {
            var sources = player.serverLevel().damageSources();
            dummy.invulnerableTime = 0;
            dummy.hurt(sources.playerAttack(player), 6);
            dummy.invulnerableTime = 0;
            dummy.hurt(sources.source(DamageTypes.MOB_ATTACK), 4);
            dummy.invulnerableTime = 0;
            dummy.hurt(sources.source(ModDamageTypes.MADE_IN_HEAVEN_STRIKE, player), 2);
            Bleeding.addStack(dummy, player, 40, ModDamageTypes.KNIFE_BLEEDING);
        }));
    }

    /** A flat grass floor round where the user started, clear above (the saved world has pits and steps). */
    private static int flatFloor(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        Vec3 forward = Vec3.directionFromRotation(0f, startYaw);
        Vec3 right = new Vec3(-forward.z, 0, forward.x);
        int floor = BlockPos.containing(start).getY();
        for (int ahead = -2; ahead <= 8; ahead++) {
            for (int side = -4; side <= 7; side++) {
                Vec3 column = start.add(forward.scale(ahead)).add(right.scale(side));
                BlockPos ground = BlockPos.containing(column.x, floor - 1, column.z);
                level.setBlockAndUpdate(ground, Blocks.GRASS_BLOCK.defaultBlockState());
                for (int up = 1; up <= 5; up++) {
                    level.setBlockAndUpdate(ground.above(up), Blocks.AIR.defaultBlockState());
                }
            }
        }
        return floor;
    }

    private static void forEachDummy(ServerPlayer player, Consumer<TrainingDummy> action) {
        for (UUID id : dummies) {
            if (player.serverLevel().getEntity(id) instanceof TrainingDummy dummy) {
                action.accept(dummy);
            }
        }
    }

    private static void logMobs(ServerPlayer player) {
        forEachMob(player, mob -> log(mob.getType().getDescription().getString(), mob.getHealth() + " health"));
    }

    private static void forEachMob(ServerPlayer player, Consumer<Mob> action) {
        for (UUID id : mobs) {
            if (player.serverLevel().getEntity(id) instanceof Mob mob) {
                action.accept(mob);
            }
        }
    }

    private static void onServer(Minecraft mc, Consumer<ServerPlayer> action) {
        MinecraftServer server = mc.getSingleplayerServer();
        UUID id = mc.player.getUUID();
        server.execute(() -> {
            ServerPlayer player = server.getPlayerList().getPlayer(id);
            if (player != null) {
                action.accept(player);
            }
        });
    }

    private static void log(String what, Object result) {
        LOGGER.info("Screenshot tour: {} -> {}", what, result);
    }

    private static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, "tour_" + name + ".png", mc.getMainRenderTarget(), message -> {});
        LOGGER.info("Screenshot tour: {}", name);
    }
}
