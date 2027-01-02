package com.reg21meme.jojo.client.dev;

import com.mojang.logging.LogUtils;
import com.reg21meme.jojo.CraftingRequiem;
import com.reg21meme.jojo.config.ModCommonConfig;
import com.reg21meme.jojo.effect.Bleeding;
import com.reg21meme.jojo.entity.LiftedBlock;
import com.reg21meme.jojo.entity.StandEntity;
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
import net.minecraft.client.multiplayer.ClientLevel;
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
import com.reg21meme.jojo.registry.ModEffects;
import com.reg21meme.jojo.stand.wonderofu.AkefuStep;
import com.reg21meme.jojo.stand.wonderofu.BadLuck;
import com.reg21meme.jojo.stand.wonderofu.Calamity;
import com.reg21meme.jojo.stand.wonderofu.Disaster;
import com.reg21meme.jojo.stand.wonderofu.FlowOfCalamity;
import com.reg21meme.jojo.stand.wonderofu.ObjectStrike;
import com.reg21meme.jojo.stand.wonderofu.Rainfall;
import com.reg21meme.jojo.stand.wonderofu.Surroundings;
import com.reg21meme.jojo.stand.madeinheaven.AcceleratedWorld;
import com.reg21meme.jojo.stand.madeinheaven.WaterRunning;
import java.util.function.BiConsumer;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ClientboundGameEventPacket;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Bee;
import net.minecraft.world.entity.animal.horse.Horse;
import net.minecraft.world.entity.monster.Spider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.RailBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.RailShape;
import net.minecraft.world.phys.AABB;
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
    /**
     * Wonder of U's Calamity after the glove: a real chase first (a husk after the user: the dark stream, its meter
     * filling, then bad luck), then each bad luck that can befall a mob in a scene of its own, struck on purpose.
     */
    private static final int CALAMITY_AT = GLOVE_DONE;
    private static final int CALAMITY_CHASE_TICKS = 70;
    private static final int SCENE_TICKS = 24;
    /** Ticks into a scene the bad luck strikes (the scene built and the view still by then). */
    private static final int SCENE_STRIKE = 5;
    private static final int MAX_SCENES = 36;
    private static final int CALAMITY_SCENES_AT = CALAMITY_AT + 10 + CALAMITY_CHASE_TICKS;
    private static final int CALAMITY_DONE = CALAMITY_SCENES_AT + SCENE_TICKS * MAX_SCENES + 12;
    /**
     * Wonder of U's Akefu Step after Calamity, on Calamity's platform: a husk made to chase the user 10 blocks ahead, X
     * pressed (the real key, so the client reports the husk under the crosshair), before, as and after the step; first
     * from the user's eyes, then from behind them, then from in front.
     */
    private static final int AKEFU_AT = CALAMITY_DONE;
    private static final int AKEFU_DONE = AKEFU_AT + 72;
    /**
     * Wonder of U's Object Strike after Akefu Step, on the same platform: a husk made to chase the user 10 blocks ahead
     * and a stone block at their feet two blocks ahead; Z (the real key) tears the stone out (shots as it rises and
     * floats at their left), the view turns to the husk, Z again flings it (shots as it flies and hits); first from the
     * user's eyes, then from behind them.
     */
    private static final int OBJECT_STRIKE_AT = AKEFU_DONE;
    private static final int OBJECT_STRIKE_DONE = OBJECT_STRIKE_AT + 100;
    /**
     * Wonder of U's Rainfall after Object Strike, on the same platform: a husk made to chase the user 10 blocks ahead, C
     * (the real key) starts the rain (shots as it comes, falling, the sky, the raindrops striking the husk, as it ends);
     * then a small circle of it seen from in front of the user, outside it; then in a desert and in the snow (the
     * platform's biome changed round it).
     */
    private static final int RAINFALL_AT = OBJECT_STRIKE_DONE;
    private static final int RAINFALL_DONE = RAINFALL_AT + 184;
    /**
     * Wonder of U's Flow of Calamity after Rainfall, on the same platform, cut to 5 s for the tour (in memory): three husks
     * made to chase the user, V (the real key): the red edge, the bad luck quickening, the disasters at the end; then from
     * behind the user, V again for the disasters at once; then each of the four disasters on its own, close up.
     */
    private static final int FLOW_AT = RAINFALL_DONE;
    private static final int FLOW_DONE = FLOW_AT + 316;
    private static final int FLOW_TOUR_DURATION = 100;
    private static final int FLOW_TOUR_START_GAP = 25;
    private static final int FLOW_TOUR_END_GAP = 6;
    /**
     * Made in Heaven running over water during C: a pool on a platform high over the start, walked onto, stood on, sprinted
     * across (splashes), crouched into, jumped back out of, then C ended (they sink in).
     */
    private static final int WATER_AT = FLOW_DONE;
    private static final int WATER_DONE = WATER_AT + 96;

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
            new Stage("glove", GLOVE_AT, GLOVE_DONE),
            new Stage("calamity", CALAMITY_AT, CALAMITY_DONE),
            new Stage("akefu", AKEFU_AT, AKEFU_DONE),
            new Stage("objectstrike", OBJECT_STRIKE_AT, OBJECT_STRIKE_DONE),
            new Stage("rainfall", RAINFALL_AT, RAINFALL_DONE),
            new Stage("flowofcalamity", FLOW_AT, FLOW_DONE),
            new Stage("water", WATER_AT, WATER_DONE));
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
            case WATER_DONE -> LOGGER.info("Screenshot tour: done");
            case WATER_DONE + 2 -> mc.stop();
            default -> {
                bookPages(mc, tick - SETTLE);
                calamity(mc, tick - SETTLE);
                akefu(mc, tick - SETTLE);
                objectStrike(mc, tick - SETTLE);
                rainfall(mc, tick - SETTLE);
                flowOfCalamity(mc, tick - SETTLE);
                water(mc, tick - SETTLE);
            }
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

    // ---------------------------------------------------------------- Wonder of U's Calamity

    /** One bad luck's scene: what strikes, whom, what is built round them, and where the user watches from. */
    private static final class CalamityScene {
        final String name;
        final BadLuck luck;
        final EntityType<? extends Mob> type;
        /** The user stands this far south of the chaser, looking at a point this high over the chaser's feet. */
        double distance = 5;
        double lookUp = 1.2;
        /** The chaser's feet over the platform (on a pillar, in a pool). */
        double up;
        /** Which way the chaser faces (its trips go that way): west, across the view, by default. */
        float yaw = 90f;
        /** 0 clear, 1 rain, 2 a thunderstorm. */
        int weather;
        int[] shots = {2, 7};
        BiConsumer<ServerLevel, BlockPos> build = (level, at) -> {};
        BiConsumer<Mob, BlockPos> dress = (mob, at) -> {};

        CalamityScene(String name, BadLuck luck, EntityType<? extends Mob> type) {
            this.name = name;
            this.luck = luck;
            this.type = type;
        }

        CalamityScene view(double distance, double lookUp) {
            this.distance = distance;
            this.lookUp = lookUp;
            return this;
        }

        CalamityScene up(double up) {
            this.up = up;
            return this;
        }

        CalamityScene facing(float yaw) {
            this.yaw = yaw;
            return this;
        }

        CalamityScene weather(int weather) {
            this.weather = weather;
            return this;
        }

        CalamityScene shots(int... shots) {
            this.shots = shots;
            return this;
        }

        CalamityScene build(BiConsumer<ServerLevel, BlockPos> build) {
            this.build = build;
            return this;
        }

        CalamityScene dress(BiConsumer<Mob, BlockPos> dress) {
            this.dress = dress;
            return this;
        }

        /** The user's pitch, from their eyes to the point they look at. */
        float pitch() {
            return (float) Math.toDegrees(Math.atan2(1.62 - (up + lookUp), distance));
        }
    }

    /** Every bad luck that can befall a mob (the four that need a player, and the End's void, are in CalamityGameTest). */
    private static final List<CalamityScene> SCENES = List.of(
            new CalamityScene("raindrops", BadLuck.RAINDROPS, EntityType.VILLAGER).weather(1).shots(1, 4),
            new CalamityScene("lightning", BadLuck.LIGHTNING, EntityType.VILLAGER).weather(2).shots(1, 3, 8),
            new CalamityScene("wet_slip", BadLuck.WET_SLIP, EntityType.VILLAGER).weather(1).shots(2, 6),
            new CalamityScene("snow", BadLuck.SNOW, EntityType.VILLAGER).view(8, 2.5).shots(4, 8, 13),
            new CalamityScene("ice_slip", BadLuck.ICE_SLIP, EntityType.VILLAGER).shots(2, 6, 10)
                    .build((level, at) -> floor(level, at, 3, 1, Blocks.PACKED_ICE)),
            new CalamityScene("anvil", BadLuck.ANVIL, EntityType.VILLAGER).view(9, 3.5).shots(5, 10, 15),
            new CalamityScene("flowerpot", BadLuck.FLOWERPOT, EntityType.VILLAGER).view(8, 2.5).shots(3, 7, 11)
                    .build((level, at) -> {
                        for (int x = -3; x <= 3; x++) {
                            for (int y = 0; y < 5; y++) {
                                boolean window = y == 2 && Math.abs(x) == 2;
                                place(level, at.offset(x, y, -2), window ? Blocks.GLASS_PANE : Blocks.SPRUCE_PLANKS);
                            }
                        }
                    }),
            new CalamityScene("dripstone", BadLuck.DRIPSTONE, EntityType.VILLAGER).view(7, 1.8).shots(1, 3, 8)
                    .build((level, at) -> ceiling(level, at, Blocks.STONE, Blocks.DRIPSTONE_BLOCK)),
            new CalamityScene("cave_in", BadLuck.CAVE_IN, EntityType.VILLAGER).view(7, 1.8).shots(1, 3, 8)
                    .build((level, at) -> ceiling(level, at, Blocks.STONE, Blocks.GRAVEL)),
            new CalamityScene("falling_rock", BadLuck.FALLING_ROCK, EntityType.VILLAGER).view(7, 1.8).shots(1, 3, 8)
                    .build((level, at) -> ceiling(level, at, Blocks.NETHERRACK, Blocks.GLOWSTONE)),
            new CalamityScene("branch", BadLuck.BRANCH, EntityType.VILLAGER).view(8, 2.5).shots(3, 6, 10)
                    .build((level, at) -> {
                        BlockPos trunk = at.offset(2, 0, -1);
                        for (int y = 0; y < 6; y++) {
                            place(level, trunk.above(y), Blocks.OAK_LOG);
                        }
                        BlockState leaves = Blocks.OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
                        for (BlockPos pos : BlockPos.betweenClosed(trunk.offset(-2, 4, -2), trunk.offset(2, 5, 2))) {
                            if (level.getBlockState(pos).isAir()) {
                                level.setBlock(pos, leaves, Block.UPDATE_CLIENTS);
                            }
                        }
                    }),
            new CalamityScene("bees", BadLuck.BEES, EntityType.VILLAGER).view(7, 1.8).shots(3, 10, 18)
                    .dress((mob, at) -> {
                        for (int i = 0; i < 3; i++) { // bees of their own mind, nearby
                            Bee bee = EntityType.BEE.create(mob.level());
                            if (bee != null) {
                                bee.moveTo(at.getX() - 2.5 + i, at.getY() + 2.5, at.getZ() - 2.5, 0f, 0f);
                                mob.level().addFreshEntity(bee);
                            }
                        }
                    }),
            new CalamityScene("trip", BadLuck.TRIP, EntityType.VILLAGER).shots(2, 6),
            new CalamityScene("cut", BadLuck.CUT, EntityType.VILLAGER).shots(1, 4),
            new CalamityScene("twisted_ankle", BadLuck.TWISTED_ANKLE, EntityType.VILLAGER).shots(1, 4),
            new CalamityScene("ledge", BadLuck.LEDGE, EntityType.VILLAGER).up(4).view(8, 1.0).shots(3, 8, 14)
                    .build((level, at) -> {
                        for (int y = 0; y < 4; y++) {
                            place(level, at.above(y), Blocks.STONE_BRICKS);
                        }
                    }),
            new CalamityScene("tumble", BadLuck.TUMBLE, EntityType.VILLAGER).up(0.5).shots(2, 6)
                    .build((level, at) -> {
                        level.setBlock(at, Blocks.STONE_BRICK_STAIRS.defaultBlockState()
                                .setValue(StairBlock.FACING, Direction.EAST).setValue(StairBlock.HALF, Half.BOTTOM), Block.UPDATE_CLIENTS);
                        place(level, at.east(), Blocks.STONE_BRICKS);
                    }),
            new CalamityScene("sinking", BadLuck.SINKING, EntityType.VILLAGER).shots(2, 10, 18)
                    .build((level, at) -> floor(level, at, 1, 1, Blocks.SAND)),
            new CalamityScene("prickly", BadLuck.PRICKLY, EntityType.VILLAGER).shots(3, 8, 12)
                    .build((level, at) -> {
                        place(level, at.east(2).below(), Blocks.SAND);
                        place(level, at.east(2), Blocks.CACTUS);
                        place(level, at.east(2).above(), Blocks.CACTUS);
                    }),
            new CalamityScene("water_trip", BadLuck.WATER_TRIP, EntityType.VILLAGER).shots(3, 8, 14)
                    .build((level, at) -> pool(level, at.east(2), Blocks.WATER)),
            new CalamityScene("cramp", BadLuck.CRAMP, EntityType.VILLAGER).up(-2).view(5, 0.5).shots(2, 8, 16)
                    .build((level, at) -> {
                        for (BlockPos pos : BlockPos.betweenClosed(at.offset(-1, -3, -1), at.offset(1, -1, 1))) {
                            level.setBlock(pos, pos.getY() == at.getY() - 3 ? Blocks.STONE.defaultBlockState()
                                    : Blocks.WATER.defaultBlockState(), Block.UPDATE_CLIENTS);
                        }
                    }),
            new CalamityScene("lava_trip", BadLuck.LAVA_TRIP, EntityType.VILLAGER).shots(3, 8, 14)
                    .build((level, at) -> pool(level, at.east(2), Blocks.LAVA)),
            new CalamityScene("spark", BadLuck.SPARK, EntityType.VILLAGER).shots(2, 5, 10)
                    .build((level, at) -> place(level, at.east(2), Blocks.CAMPFIRE)),
            new CalamityScene("minecart", BadLuck.MINECART, EntityType.VILLAGER).facing(-90f).view(7, 1.2).shots(1, 2, 3, 4, 8)
                    .build((level, at) -> {
                        for (int x = 4; x <= 10; x++) {
                            level.setBlock(at.west(x), Blocks.RAIL.defaultBlockState()
                                    .setValue(RailBlock.SHAPE, RailShape.EAST_WEST), Block.UPDATE_CLIENTS);
                        }
                    }),
            new CalamityScene("door", BadLuck.DOOR, EntityType.VILLAGER).shots(1, 3, 8, 16)
                    .build((level, at) -> {
                        BlockPos door = at.east();
                        for (int y = 0; y < 3; y++) {
                            place(level, door.north().above(y), Blocks.OAK_PLANKS);
                            place(level, door.south().above(y), Blocks.OAK_PLANKS);
                        }
                        place(level, door.above(2), Blocks.OAK_PLANKS);
                        BlockState state = Blocks.OAK_DOOR.defaultBlockState().setValue(DoorBlock.FACING, Direction.WEST);
                        level.setBlock(door, state.setValue(DoorBlock.HALF, DoubleBlockHalf.LOWER), Block.UPDATE_CLIENTS);
                        level.setBlock(door.above(), state.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER), Block.UPDATE_CLIENTS);
                    }),
            new CalamityScene("glass", BadLuck.GLASS, EntityType.VILLAGER).shots(1, 3, 6)
                    .build((level, at) -> {
                        BlockPos window = at.east(2);
                        for (int y = 0; y < 3; y++) {
                            place(level, window.north().above(y), Blocks.OAK_PLANKS);
                            place(level, window.south().above(y), Blocks.OAK_PLANKS);
                        }
                        place(level, window, Blocks.GLASS);
                        place(level, window.above(), Blocks.GLASS);
                        place(level, window.above(2), Blocks.OAK_PLANKS);
                    }),
            new CalamityScene("kick", BadLuck.KICK, EntityType.VILLAGER).view(7, 1.2).shots(2, 6, 10, 14)
                    .dress((mob, at) -> {
                        Horse horse = EntityType.HORSE.create(mob.level());
                        if (horse != null) {
                            horse.moveTo(at.getX() + 3.5, at.getY(), at.getZ() + 0.5, 90f, 0f);
                            horse.setYBodyRot(90f);
                            horse.setYHeadRot(90f);
                            horse.removeFreeWill();
                            mob.level().addFreshEntity(horse);
                        }
                    }),
            new CalamityScene("thrown_off", BadLuck.THROWN_OFF, EntityType.VILLAGER).shots(1, 4, 8)
                    .dress((mob, at) -> {
                        Boat boat = EntityType.BOAT.create(mob.level());
                        if (boat != null) {
                            boat.moveTo(mob.getX(), mob.getY(), mob.getZ(), 90f, 0f);
                            mob.level().addFreshEntity(boat);
                            mob.startRiding(boat, true);
                        }
                    }),
            new CalamityScene("backfire", BadLuck.BACKFIRE, EntityType.SKELETON).shots(1, 3, 6)
                    .dress((mob, at) -> {
                        mob.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.BOW));
                        mob.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.LEATHER_HELMET)); // no burning in the sun
                    }),
            new CalamityScene("creeper", BadLuck.CREEPER, EntityType.CREEPER).view(7, 1.2).shots(3, 9, 11, 14),
            new CalamityScene("lost_grip", BadLuck.LOST_GRIP, EntityType.SPIDER).up(1.5).shots(1, 4, 8)
                    .build((level, at) -> {
                        for (int x = -2; x <= 2; x++) {
                            for (int y = 0; y < 4; y++) {
                                place(level, at.offset(x, y, -1), Blocks.COBBLESTONE);
                            }
                        }
                    })
                    .dress((mob, at) -> {
                        mob.moveTo(mob.getX(), mob.getY(), at.getZ() + 0.71, mob.getYRot(), 0f); // its back to the wall, not in it
                        ((Spider) mob).setClimbing(true);
                        mob.setNoGravity(true); // held on the wall until the strike
                    }),
            new CalamityScene("drop_of_water", BadLuck.DROP_OF_WATER, EntityType.ENDERMAN).view(6, 1.8).shots(1, 3, 6),
            new CalamityScene("gust", BadLuck.GUST, EntityType.BLAZE).up(3).view(7, 1.2).shots(1, 3, 6)
                    .dress((mob, at) -> mob.setNoGravity(true))); // last: a blaze's smoke hangs in the air a while

    static {
        if (SCENES.size() > MAX_SCENES) {
            throw new IllegalStateException("more Calamity scenes than MAX_SCENES");
        }
    }

    /** The chaser's feet in the middle of the platform the scenes are built on, high over the start; the chaser. */
    private static BlockPos platform = BlockPos.ZERO;
    private static UUID sceneChaser;

    private static void calamity(Minecraft mc, int t) {
        int s = t - CALAMITY_AT;
        if (s < 0 || t >= CALAMITY_DONE) {
            return;
        }
        if (s == 0) {
            holdView = false;
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            onServer(mc, ScreenshotTour::calamitySetUp);
            return;
        }
        int chase = t - (CALAMITY_AT + 10);
        if (chase >= 0 && chase < CALAMITY_CHASE_TICKS) {
            calamityChase(mc, chase);
            return;
        }
        int k = t - CALAMITY_SCENES_AT;
        if (k < 0) {
            return;
        }
        int index = k / SCENE_TICKS;
        if (index < SCENES.size()) {
            scene(mc, index, k % SCENE_TICKS);
        } else if (k == SCENES.size() * SCENE_TICKS) {
            // the two effects on the user, for their icons in the corner
            startYaw = 0f; // away from the platform's middle, where the last scenes' smoke still hangs
            heldPitch = 10f;
            onServer(mc, player -> {
                clearScene(player.serverLevel());
                player.connection.teleport(player.getX(), player.getY(), player.getZ(), 0f, 10f);
                player.addEffect(new MobEffectInstance(ModEffects.TWISTED_ANKLE, 200, 0, false, false, true));
                player.addEffect(new MobEffectInstance(ModEffects.CRAMP, 200, 0, false, false, true));
            });
        } else if (k == SCENES.size() * SCENE_TICKS + 4) {
            shot(mc, "c99_effect_icons");
        }
    }

    /** Wonder of U given (put away: Calamity is on either way), creative, empty hands, a platform high over the start. */
    private static void calamitySetUp(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        player.setGameMode(GameType.CREATIVE); // no mob goes after the user, but for the husk made to
        StandManager.giveStand(player, ModStands.WONDER_OF_U.get());
        player.getInventory().clearContent();
        player.removeAllEffects();
        level.setDayTime(6000);
        weather(level, 0);
        int top = 0;
        for (int x = -12; x <= 12; x += 4) {
            for (int z = -12; z <= 12; z += 4) {
                top = Math.max(top, level.getHeight(Heightmap.Types.MOTION_BLOCKING, (int) Math.floor(start.x) + x,
                        (int) Math.floor(start.z) + z));
            }
        }
        platform = BlockPos.containing(start.x, Math.min(Math.max(top + 24, 150), level.getMaxBuildHeight() - 20), start.z);
        for (BlockPos pos : BlockPos.betweenClosed(platform.offset(-10, -2, -10), platform.offset(10, -1, 10))) {
            level.setBlock(pos, (pos.getY() == platform.getY() - 1 ? Blocks.SMOOTH_STONE : Blocks.STONE).defaultBlockState(),
                    Block.UPDATE_CLIENTS);
        }
        clearScene(level);
        LOGGER.info("Screenshot tour: Calamity's platform at {}", platform);
    }

    /** A husk after the user (made to be: no mob goes after a creative player on its own): its dark stream, then bad luck. */
    private static void calamityChase(Minecraft mc, int t) {
        double distance = 7;
        if (t == 0) {
            startYaw = 180f;
            heldPitch = (float) Math.toDegrees(Math.atan2(1.62 - 1.0, distance));
            holdView = true;
            onServer(mc, player -> {
                ServerLevel level = player.serverLevel();
                clearScene(level);
                player.connection.teleport(platform.getX() + 0.5, platform.getY(), platform.getZ() + 0.5 + distance, 180f, heldPitch);
                Mob husk = EntityType.HUSK.create(level);
                if (husk != null) {
                    husk.moveTo(platform.getX() + 0.5, platform.getY(), platform.getZ() + 0.5, 0f, 0f);
                    husk.setYHeadRot(0f);
                    husk.setYBodyRot(0f);
                    husk.setNoAi(true); // stays after the user, standing still
                    level.addFreshEntity(husk);
                    husk.setTarget(player);
                    sceneChaser = husk.getUUID();
                }
                // a quick meter for the tour (in memory; put back at the end of the chase)
                ModCommonConfig.CALAMITY_NEAR_TICKS.set(40);
                ModCommonConfig.CALAMITY_FAR_TICKS.set(60);
            });
        } else if (t == 6) {
            shot(mc, "c00_chase_stream");
        } else if (t == 30) {
            shot(mc, "c00_chase_stream_filling");
            logChase(mc);
        } else if (t == 48) {
            shot(mc, "c00_chase_struck");
            logChase(mc);
        } else if (t == 60) {
            shot(mc, "c00_chase_after");
        } else if (t == CALAMITY_CHASE_TICKS - 1) {
            onServer(mc, player -> {
                ModCommonConfig.CALAMITY_NEAR_TICKS.set(80);
                ModCommonConfig.CALAMITY_FAR_TICKS.set(200);
            });
        }
    }

    private static void logChase(Minecraft mc) {
        onServer(mc, player -> {
            Entity chaser = player.serverLevel().getEntity(sceneChaser);
            Calamity.Chase chase = chaser == null ? null : Calamity.chase(player, chaser);
            log("calamity chase", chase + (chaser instanceof LivingEntity living ? ", health " + living.getHealth() : ""));
        });
    }

    private static void scene(Minecraft mc, int index, int t) {
        CalamityScene scene = SCENES.get(index);
        String prefix = String.format("c%02d_%s", index + 1, scene.name);
        if (t == 0) {
            startYaw = 180f;
            heldPitch = scene.pitch();
            holdView = true;
            onServer(mc, player -> {
                ServerLevel level = player.serverLevel();
                clearScene(level);
                weather(level, scene.weather);
                scene.build.accept(level, platform);
                player.connection.teleport(platform.getX() + 0.5, platform.getY(), platform.getZ() + 0.5 + scene.distance,
                        180f, scene.pitch());
                Mob mob = scene.type.create(level);
                if (mob != null) {
                    mob.moveTo(platform.getX() + 0.5, platform.getY() + scene.up, platform.getZ() + 0.5, scene.yaw, 0f);
                    mob.setYHeadRot(scene.yaw);
                    mob.setYBodyRot(scene.yaw);
                    mob.removeFreeWill();
                    mob.setPersistenceRequired();
                    level.addFreshEntity(mob);
                    scene.dress.accept(mob, platform);
                    sceneChaser = mob.getUUID();
                }
            });
        } else if (t == SCENE_STRIKE) {
            onServer(mc, player -> {
                if (player.serverLevel().getEntity(sceneChaser) instanceof LivingEntity chaser) {
                    chaser.setNoGravity(false);
                    if (chaser instanceof Spider spider) {
                        spider.setClimbing(true); // its own tick sets it from bumping into the wall, which a still one doesn't
                    }
                    boolean fits = scene.luck.fits(Surroundings.of(chaser));
                    Calamity.strike(player, chaser, scene.luck);
                    log("calamity " + scene.name, "fits there " + fits + ", health " + chaser.getHealth());
                }
            });
        } else if (t == SCENE_TICKS - 1) {
            onServer(mc, player -> {
                Entity chaser = player.serverLevel().getEntity(sceneChaser);
                log("calamity " + scene.name + " after", chaser instanceof LivingEntity living
                        ? "health " + living.getHealth() + "/" + living.getMaxHealth() + (living.isAlive() ? "" : " dead")
                        : "gone");
            });
        }
        for (int shot : scene.shots) {
            if (t == SCENE_STRIKE + shot) {
                shot(mc, prefix + "_" + shot);
            }
        }
    }

    /** The scene area back to air over the platform, nothing in it but the user. */
    private static void clearScene(ServerLevel level) {
        for (BlockPos pos : BlockPos.betweenClosed(platform.offset(-8, -3, -8), platform.offset(8, 8, 8))) {
            BlockState state = pos.getY() == platform.getY() - 1 ? Blocks.SMOOTH_STONE.defaultBlockState()
                    : pos.getY() == platform.getY() - 2 ? Blocks.STONE.defaultBlockState() : Blocks.AIR.defaultBlockState();
            if (!level.getBlockState(pos).equals(state)) {
                level.setBlock(pos, state, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
            }
        }
        // an enderman teleports far; the user's Stand stays (Akefu Step's second scene needs it out)
        level.getEntities((Entity) null, new AABB(platform).inflate(40),
                entity -> !(entity instanceof Player) && !(entity instanceof StandEntity)).forEach(Entity::discard);
    }

    private static void place(ServerLevel level, BlockPos pos, Block block) {
        level.setBlock(pos, block.defaultBlockState(), Block.UPDATE_CLIENTS);
    }

    /** The platform's top under and round {@code at}, {@code rx} by {@code rz} out, made of {@code block}. */
    private static void floor(ServerLevel level, BlockPos at, int rx, int rz, Block block) {
        for (BlockPos pos : BlockPos.betweenClosed(at.offset(-rx, -1, -rz), at.offset(rx, -1, rz))) {
            place(level, pos, block);
        }
    }

    /** A cave's ceiling 4 over the platform, 7 by 7, a few blocks of {@code spots} in it. */
    private static void ceiling(ServerLevel level, BlockPos at, Block block, Block spots) {
        for (BlockPos pos : BlockPos.betweenClosed(at.offset(-3, 4, -3), at.offset(3, 5, 3))) {
            boolean spot = (pos.getX() + 2 * pos.getZ()) % 5 == 0 && !(pos.getX() == at.getX() && pos.getZ() == at.getZ());
            place(level, pos, spot ? spots : block);
        }
    }

    /** A 2 by 2 pool of {@code liquid} in the platform's top, from {@code at} east and north. */
    private static void pool(ServerLevel level, BlockPos at, Block liquid) {
        for (BlockPos pos : BlockPos.betweenClosed(at.below(), at.offset(1, -1, -1))) {
            place(level, pos, liquid);
        }
    }

    /** Sets the weather at once, for every client too: 0 clear, 1 rain, 2 a thunderstorm. */
    private static void weather(ServerLevel level, int kind) {
        boolean rain = kind > 0;
        boolean thunder = kind > 1;
        level.setWeatherParameters(rain ? 0 : 12000, rain ? 12000 : 0, rain, thunder);
        level.setRainLevel(rain ? 1f : 0f);
        level.setThunderLevel(thunder ? 1f : 0f);
        var players = level.getServer().getPlayerList();
        players.broadcastAll(new ClientboundGameEventPacket(rain ? ClientboundGameEventPacket.START_RAINING
                : ClientboundGameEventPacket.STOP_RAINING, 0f), level.dimension());
        players.broadcastAll(new ClientboundGameEventPacket(ClientboundGameEventPacket.RAIN_LEVEL_CHANGE, rain ? 1f : 0f),
                level.dimension());
        players.broadcastAll(new ClientboundGameEventPacket(ClientboundGameEventPacket.THUNDER_LEVEL_CHANGE, thunder ? 1f : 0f),
                level.dimension());
    }

    // ---------------------------------------------------------------- Akefu Step

    /** Blocks between the user and the husk that chases them, for Akefu Step. */
    private static final double AKEFU_DISTANCE = 10;

    private static void akefu(Minecraft mc, int t) {
        int s = t - AKEFU_AT;
        if (s < 0 || t >= AKEFU_DONE) {
            return;
        }
        switch (s) {
            case 0 -> {
                holdView = false;
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                onServer(mc, player -> {
                    calamitySetUp(player); // Wonder of U, creative, the platform high over the start
                    if (StandManager.getSummoned(player) == null) {
                        StandManager.toggleSummon(player);
                    }
                });
            }
            case 8 -> akefuScene(mc, CameraType.FIRST_PERSON);
            case 16 -> shot(mc, "a00_akefu_before");
            case 18, 50 -> {
                holdView = false; // the step turns the user round to face the husk's back
                KeyMapping.click(ModKeyMappings.ability(AkefuStep.SLOT).getKey());
            }
            case 19 -> shot(mc, "a01_akefu_stepping");
            case 21 -> shot(mc, "a02_akefu_behind");
            case 25 -> shot(mc, "a03_akefu_after");
            case 30, 60 -> logAkefu(mc);
            case 40 -> akefuScene(mc, CameraType.THIRD_PERSON_BACK);
            case 48 -> shot(mc, "a04_akefu_behind_before");
            case 51 -> shot(mc, "a05_akefu_behind_stepping");
            case 53 -> shot(mc, "a06_akefu_behind_behind");
            case 58 -> shot(mc, "a07_akefu_behind_after");
            case 62 -> mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
            case 66 -> shot(mc, "a08_akefu_front_after");
            case 70 -> mc.options.setCameraType(CameraType.FIRST_PERSON);
            default -> {}
        }
    }

    /**
     * The platform cleared, the user on it facing -z, no longer hidden, with its cooldowns reset, and a husk (no AI, so
     * it stands still) {@link #AKEFU_DISTANCE} ahead facing them, made to chase them.
     */
    private static void akefuScene(Minecraft mc, CameraType camera) {
        mc.options.setCameraType(camera);
        startYaw = 180f;
        heldPitch = (float) Math.toDegrees(Math.atan2(1.62 - 1.0, AKEFU_DISTANCE));
        holdView = true;
        onServer(mc, player -> {
            ServerLevel level = player.serverLevel();
            clearScene(level);
            StandAbilities.resetCooldowns(player);
            AkefuStep.end(player); // still hidden from the last step, the new husk couldn't make them its target
            double half = AKEFU_DISTANCE / 2;
            player.connection.teleport(platform.getX() + 0.5, platform.getY(), platform.getZ() + 0.5 + half, 180f, heldPitch);
            Mob husk = EntityType.HUSK.create(level);
            if (husk != null) {
                husk.moveTo(platform.getX() + 0.5, platform.getY(), platform.getZ() + 0.5 - half, 0f, 0f);
                husk.setYHeadRot(0f);
                husk.setYBodyRot(0f);
                husk.setNoAi(true);
                level.addFreshEntity(husk);
                husk.setTarget(player);
                sceneChaser = husk.getUUID();
            }
        });
    }

    private static void logAkefu(Minecraft mc) {
        onServer(mc, player -> {
            Entity husk = player.serverLevel().getEntity(sceneChaser);
            log("akefu step", "user at " + player.position() + " yaw " + player.getYRot() + ", husk at "
                    + (husk == null ? "gone" : husk.position()) + ", chasing " + (husk != null && Calamity.isChasing(player, husk))
                    + ", hidden " + AkefuStep.isHidden(player) + ", ready in "
                    + (StandManager.data(player).cooldownReadyAt(AkefuStep.SLOT) - player.level().getGameTime()) + " ticks");
        });
    }

    // ---------------------------------------------------------------- Object Strike

    private static void objectStrike(Minecraft mc, int t) {
        int s = t - OBJECT_STRIKE_AT;
        if (s < 0 || t >= OBJECT_STRIKE_DONE) {
            return;
        }
        switch (s) {
            case 0 -> {
                holdView = false;
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                onServer(mc, player -> {
                    calamitySetUp(player); // Wonder of U, creative, the platform high over the start
                    if (StandManager.getSummoned(player) == null) {
                        StandManager.toggleSummon(player);
                    }
                });
            }
            case 8, 56 -> objectStrikeScene(mc, s == 8 ? CameraType.FIRST_PERSON : CameraType.THIRD_PERSON_BACK);
            case 16 -> shot(mc, "b00_strike_before");
            case 18, 64 -> KeyMapping.click(ModKeyMappings.ability(ObjectStrike.SLOT).getKey()); // tear it out
            case 19 -> shot(mc, "b01_strike_torn");
            case 22 -> shot(mc, "b02_strike_rising");
            case 27, 70 -> {
                shot(mc, s == 27 ? "b03_strike_floating" : "b10_strike_back_floating");
                logObjectStrike(mc);
            }
            case 29, 72 -> heldPitch = (float) Math.toDegrees(Math.atan2(1.62 - 1.0, AKEFU_DISTANCE)); // at the husk
            case 33 -> shot(mc, "b04_strike_aiming");
            case 35, 76 -> KeyMapping.click(ModKeyMappings.ability(ObjectStrike.SLOT).getKey()); // fling it
            case 36 -> shot(mc, "b05_strike_flung");
            case 38, 79 -> shot(mc, s == 38 ? "b06_strike_flying" : "b11_strike_back_flying");
            case 40, 81 -> shot(mc, s == 40 ? "b07_strike_flying_2" : "b12_strike_back_flying_2");
            case 43, 84 -> shot(mc, s == 43 ? "b08_strike_hit" : "b13_strike_back_hit");
            case 48, 92 -> {
                shot(mc, s == 48 ? "b09_strike_after" : "b14_strike_back_after");
                logObjectStrike(mc);
            }
            case 96 -> mc.options.setCameraType(CameraType.FIRST_PERSON);
            default -> {}
        }
    }

    /**
     * Akefu Step's scene (a husk chasing the user {@link #AKEFU_DISTANCE} ahead), with a stone block at the user's feet two
     * blocks ahead and the view on it.
     */
    private static void objectStrikeScene(Minecraft mc, CameraType camera) {
        akefuScene(mc, camera);
        heldPitch = (float) Math.toDegrees(Math.atan2(1.62 - 0.5, 2.0));
        onServer(mc, player -> {
            ServerLevel level = player.serverLevel();
            ObjectStrike.drop(player);
            BlockPos stone = BlockPos.containing(platform.getX() + 0.5, platform.getY(), platform.getZ() + 0.5 + AKEFU_DISTANCE / 2 - 2);
            level.setBlock(stone, Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
        });
    }

    private static void logObjectStrike(Minecraft mc) {
        onServer(mc, player -> {
            Entity husk = player.serverLevel().getEntity(sceneChaser);
            LiftedBlock lifted = ObjectStrike.lifted(player);
            long items = player.serverLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                    new AABB(platform).inflate(16)).size();
            log("object strike", "user at " + player.position() + ", floating " + (lifted == null ? "none"
                    : lifted.getState() + " at " + lifted.position() + " (" + lifted.getDamage() + " damage)")
                    + ", husk health " + (husk instanceof LivingEntity living ? living.getHealth() : -1f)
                    + ", items " + items + ", ready in "
                    + (StandManager.data(player).cooldownReadyAt(ObjectStrike.SLOT) - player.level().getGameTime()) + " ticks");
        });
    }

    // ---------------------------------------------------------------- Rainfall

    private static void rainfall(Minecraft mc, int t) {
        int s = t - RAINFALL_AT;
        if (s < 0 || t >= RAINFALL_DONE) {
            return;
        }
        switch (s) {
            case 0 -> {
                holdView = false;
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                onServer(mc, player -> {
                    calamitySetUp(player); // Wonder of U, creative, the platform high over the start, clear skies
                    if (StandManager.getSummoned(player) == null) {
                        StandManager.toggleSummon(player);
                    }
                });
            }
            case 8 -> akefuScene(mc, CameraType.FIRST_PERSON); // a husk chasing the user 10 blocks ahead
            case 14 -> {
                shot(mc, "c00_rain_before");
                logRainfall(mc);
            }
            case 16, 80 -> KeyMapping.click(ModKeyMappings.ability(AbilitySlot.ABILITY_3).getKey()); // on, then off
            case 20 -> shot(mc, "c01_rain_starting");
            case 36 -> {
                shot(mc, "c02_rain_falling");
                logRainfall(mc);
            }
            case 40 -> heldPitch = -55f; // up at the sky
            case 44 -> shot(mc, "c03_rain_sky");
            case 46 -> heldPitch = (float) Math.toDegrees(Math.atan2(1.62 - 1.0, AKEFU_DISTANCE)); // back at the husk
            case 64, 66, 68, 70, 72, 74 -> shot(mc, "c" + String.format("%02d", 4 + (s - 64) / 2) + "_rain_raindrops");
            case 78 -> logRainfall(mc);
            case 84 -> shot(mc, "c10_rain_ending");
            case 104 -> shot(mc, "c11_rain_over");
            case 106 -> {
                akefuScene(mc, CameraType.THIRD_PERSON_FRONT);
                startRain(mc, 2.5); // a small circle, so the camera in front of the user is outside it
            }
            case 130 -> {
                shot(mc, "c12_rain_edge_front");
                logRainfall(mc);
            }
            case 132 -> {
                akefuScene(mc, CameraType.THIRD_PERSON_BACK);
                biome(mc, "desert");
            }
            case 136 -> startRain(mc, -1);
            case 158 -> {
                shot(mc, "c13_rain_desert");
                logRainfall(mc);
            }
            case 160 -> biome(mc, "snowy_plains");
            case 172 -> {
                shot(mc, "c14_rain_snow");
                logRainfall(mc);
            }
            case 174 -> onServer(mc, player -> StandAbilities.stopToggles(player));
            case 180 -> mc.options.setCameraType(CameraType.FIRST_PERSON);
            default -> {}
        }
    }

    /** Ends the last rain and starts one ({@code radius} blocks, or the setting's for -1), its cooldown reset first. */
    private static void startRain(Minecraft mc, double radius) {
        onServer(mc, player -> {
            StandAbilities.stopToggles(player);
            StandAbilities.resetCooldowns(player);
            double setting = ModCommonConfig.RAINFALL_RADIUS.get();
            if (radius > 0) {
                ModCommonConfig.RAINFALL_RADIUS.set(radius);
            }
            try {
                log("rainfall", StandAbilities.use(player, Rainfall.SLOT, AbilityInput.NONE));
            } finally {
                ModCommonConfig.RAINFALL_RADIUS.set(setting);
            }
        });
    }

    /** The platform's biome, 20 blocks round it, becomes {@code biome}. */
    private static void biome(Minecraft mc, String biome) {
        onServer(mc, player -> {
            MinecraftServer server = player.getServer();
            server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withLevel(player.serverLevel())
                    .withPosition(Vec3.atCenterOf(platform)).withPermission(4).withSuppressedOutput(),
                    "fillbiome ~-20 ~-8 ~-20 ~20 ~8 ~20 minecraft:" + biome);
        });
    }

    private static void logRainfall(Minecraft mc) {
        ClientLevel client = mc.level;
        BlockPos feet = mc.player.blockPosition();
        String seen = "client rain " + client.getRainLevel(1f) + ", raining at the feet " + client.isRainingAt(feet.above());
        onServer(mc, player -> {
            Entity husk = player.serverLevel().getEntity(sceneChaser);
            Calamity.Chase chase = husk == null ? null : Calamity.chase(player, husk);
            log("rainfall", "on " + Rainfall.isActive(player) + ", real rain " + player.serverLevel().getRainLevel(1f)
                    + ", raining at the feet " + player.serverLevel().isRainingAt(player.blockPosition().above())
                    + ", husk health " + (husk instanceof LivingEntity living ? living.getHealth() : -1f)
                    + ", its meter " + (chase == null ? "none" : chase.meter + " last " + chase.last)
                    + ", biome " + player.serverLevel().getBiome(player.blockPosition()).getRegisteredName()
                    + ", " + seen + ", ready in "
                    + (StandManager.data(player).cooldownReadyAt(Rainfall.SLOT) - player.level().getGameTime()) + " ticks");
        });
    }

    // ---------------------------------------------------------------- Flow of Calamity

    /** The husks chasing the user in Flow of Calamity's scenes, and the settings the tour cut short (put back at the end). */
    private static final List<UUID> flowChasers = new ArrayList<>();
    private static int[] flowSettings;

    private static void flowOfCalamity(Minecraft mc, int t) {
        int s = t - FLOW_AT;
        if (s < 0 || t >= FLOW_DONE) {
            return;
        }
        if (s >= 186 && s < 186 + 4 * 30) { // each disaster on its own
            int i = (s - 186) / 30;
            int k = (s - 186) % 30;
            Disaster disaster = Disaster.values()[i];
            String name = "e" + i + "_" + disaster.name().toLowerCase(java.util.Locale.ROOT);
            switch (k) {
                case 0 -> {
                    flowScene(mc, CameraType.FIRST_PERSON); // from behind, the Stand hid the husk
                    heldPitch = -10f; // the sky over the husk too
                    onServer(mc, player -> player.connection.teleport(platform.getX() + 0.5, platform.getY(),
                            platform.getZ() + 0.5 - AKEFU_DISTANCE / 2 + 5, 180f, heldPitch)); // 5 blocks from the husk
                }
                case 6 -> onServer(mc, player -> {
                    if (player.serverLevel().getEntity(sceneChaser) instanceof LivingEntity husk) {
                        husk.setOnGround(true); // with no AI it never moves, so it never finds out it stands on the ground
                        Surroundings where = Surroundings.of(husk);
                        log("flow of calamity", disaster + " fits " + disaster.fits(where));
                        disaster.strike(player, where);
                    }
                });
                case 7 -> shot(mc, name + "_1");
                case 11 -> shot(mc, name + "_2");
                case 16 -> shot(mc, name + "_3");
                case 22 -> shot(mc, name + "_4");
                case 28 -> logFlow(mc);
                default -> {}
            }
            return;
        }
        switch (s) {
            case 0 -> {
                holdView = false;
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                onServer(mc, player -> {
                    calamitySetUp(player); // Wonder of U, creative, the platform high over the start, clear skies
                    if (StandManager.getSummoned(player) == null) {
                        StandManager.toggleSummon(player);
                    }
                    flowSettings = new int[] {ModCommonConfig.FLOW_OF_CALAMITY_DURATION.get(),
                            ModCommonConfig.FLOW_OF_CALAMITY_START_TICKS.get(), ModCommonConfig.FLOW_OF_CALAMITY_END_TICKS.get()};
                    ModCommonConfig.FLOW_OF_CALAMITY_DURATION.set(FLOW_TOUR_DURATION);
                    ModCommonConfig.FLOW_OF_CALAMITY_START_TICKS.set(FLOW_TOUR_START_GAP);
                    ModCommonConfig.FLOW_OF_CALAMITY_END_TICKS.set(FLOW_TOUR_END_GAP);
                });
            }
            case 8 -> flowScene(mc, CameraType.FIRST_PERSON);
            case 14 -> {
                shot(mc, "d00_flow_before");
                logFlow(mc);
            }
            case 16, 152, 166 -> KeyMapping.click(ModKeyMappings.ability(AbilitySlot.ULTIMATE).getKey());
            case 18 -> shot(mc, "d01_flow_start");
            case 26 -> {
                shot(mc, "d02_flow_edge");
                logFlow(mc);
            }
            case 40, 52, 64, 76, 88, 100, 108 -> {
                shot(mc, "d" + String.format("%02d", 3 + (s == 108 ? 6 : (s - 40) / 12)) + "_flow_bad_luck");
                if (s == 64 || s == 108) {
                    logFlow(mc);
                }
            }
            case 117 -> shot(mc, "d10_flow_disaster");
            case 118, 140, 160, 180 -> logFlow(mc);
            case 119 -> shot(mc, "d11_flow_disaster");
            case 122 -> shot(mc, "d12_flow_disaster");
            case 126 -> shot(mc, "d13_flow_disaster");
            case 132 -> shot(mc, "d14_flow_after");
            case 146 -> flowScene(mc, CameraType.THIRD_PERSON_BACK);
            case 158 -> shot(mc, "d15_flow_back_edge");
            case 167 -> shot(mc, "d16_flow_back_disaster");
            case 169 -> shot(mc, "d17_flow_back_disaster");
            case 172 -> shot(mc, "d18_flow_back_disaster");
            case 176 -> shot(mc, "d19_flow_back_after");
            case 310 -> {
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                onServer(mc, player -> {
                    StandAbilities.stopToggles(player);
                    if (flowSettings != null) {
                        ModCommonConfig.FLOW_OF_CALAMITY_DURATION.set(flowSettings[0]);
                        ModCommonConfig.FLOW_OF_CALAMITY_START_TICKS.set(flowSettings[1]);
                        ModCommonConfig.FLOW_OF_CALAMITY_END_TICKS.set(flowSettings[2]);
                    }
                });
            }
            default -> {}
        }
    }

    /**
     * Akefu Step's scene with two more husks chasing, 3 blocks to each side and 2 nearer, all sturdy (100 health, so the
     * bad luck leaves them standing for the disasters). The last Flow of Calamity ends first (no husk could target the
     * user while it ran).
     */
    private static void flowScene(Minecraft mc, CameraType camera) {
        onServer(mc, StandAbilities::stopToggles);
        akefuScene(mc, camera);
        onServer(mc, player -> {
            ServerLevel level = player.serverLevel();
            flowChasers.clear();
            if (level.getEntity(sceneChaser) instanceof Mob husk) {
                sturdy(husk);
                flowChasers.add(husk.getUUID());
            }
            for (int side = -1; side <= 1; side += 2) {
                Mob husk = EntityType.HUSK.create(level);
                if (husk != null) {
                    husk.moveTo(platform.getX() + 0.5 + 3 * side, platform.getY(), platform.getZ() + 0.5 - AKEFU_DISTANCE / 2 + 2, 0f, 0f);
                    husk.setYHeadRot(0f);
                    husk.setYBodyRot(0f);
                    husk.setNoAi(true);
                    level.addFreshEntity(husk);
                    sturdy(husk);
                    husk.setTarget(player);
                    flowChasers.add(husk.getUUID());
                }
            }
        });
    }

    private static void sturdy(Mob mob) {
        mob.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(100);
        mob.setHealth(100f);
    }

    private static void logFlow(Minecraft mc) {
        onServer(mc, player -> {
            StringBuilder chasers = new StringBuilder();
            for (UUID id : flowChasers) {
                Entity entity = player.serverLevel().getEntity(id);
                chasers.append(entity instanceof LivingEntity living ? living.getHealth() + " health" : "gone")
                        .append(", victim ").append(entity != null && FlowOfCalamity.isVictim(player, entity))
                        .append(", bad luck at ").append(entity == null ? List.of() : FlowOfCalamity.strikes(player, entity))
                        .append(", disaster ").append(entity == null ? null : FlowOfCalamity.lastDisaster(entity)).append("; ");
            }
            log("flow of calamity", "on " + FlowOfCalamity.isActive(player) + ", now " + player.level().getGameTime()
                    + ", chasers: " + chasers + "ready in "
                    + (StandManager.data(player).cooldownReadyAt(FlowOfCalamity.SLOT) - player.level().getGameTime()) + " ticks");
        });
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

    // ---------------------------------------------------------------- running over water

    private static void water(Minecraft mc, int t) {
        int s = t - WATER_AT;
        if (s < 0 || t >= WATER_DONE) {
            return;
        }
        switch (s) {
            case 0 -> {
                holdView = false;
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                onServer(mc, ScreenshotTour::waterSetUp);
            }
            case 6 -> { // on the pool's south rim facing it, C on
                startYaw = 180f;
                heldPitch = 20f;
                holdView = true;
                onServer(mc, player -> {
                    player.connection.teleport(platform.getX() + 0.5, platform.getY(), platform.getZ() + 9.5, 180f, 20f);
                    log("water C", StandAbilities.use(player, AbilitySlot.ABILITY_3, AbilityInput.NONE));
                });
            }
            case 10 -> mc.options.keyUp.setDown(true); // walking onto it
            case 14 -> mc.options.keyUp.setDown(false);
            case 20 -> {
                logWater(mc, "standing");
                shot(mc, "w00_water_standing");
            }
            case 22 -> mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
            case 28 -> shot(mc, "w01_water_front");
            case 30 -> {
                mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                heldPitch = 12f;
            }
            case 36 -> { // sprinting across to the wall on the far rim
                mc.options.keyUp.setDown(true);
                mc.options.keySprint.setDown(true);
            }
            case 38 -> {
                shot(mc, "w02_water_sprinting");
                logWater(mc, "sprinting");
            }
            case 40 -> stopRunning(mc);
            case 46 -> { // back onto the middle of it
                heldPitch = 20f;
                onServer(mc, player -> player.connection.teleport(platform.getX() + 0.5, platform.getY() - 1 + 8 / 9.0 + 0.01,
                        platform.getZ() + 0.5, 180f, 20f));
            }
            case 52 -> logWater(mc, "back on it");
            case 54 -> mc.options.keyShift.setDown(true); // crouching lets them sink in
            case 58 -> mc.options.keyShift.setDown(false);
            case 62 -> {
                shot(mc, "w03_water_sunk");
                logWater(mc, "sunk");
            }
            case 64 -> mc.options.keyJump.setDown(true); // holding jump brings them back up onto it
            case 80 -> mc.options.keyJump.setDown(false);
            case 86 -> {
                shot(mc, "w04_water_jumped_out");
                logWater(mc, "jumped out");
            }
            case 88 -> onServer(mc, player -> log("water C again", StandAbilities.use(player, AbilitySlot.ABILITY_3,
                    AbilityInput.NONE)));
            case 94 -> {
                shot(mc, "w05_water_after_c");
                logWater(mc, "after C");
                holdView = false;
                mc.options.setCameraType(CameraType.FIRST_PERSON);
            }
            default -> {}
        }
    }

    /**
     * Calamity's platform high over the start, holding a pool 15 blocks across and 3 deep with a stone rim round it and a
     * wall on its far (north) edge, and the user with Made in Heaven out.
     */
    private static void waterSetUp(ServerPlayer player) {
        calamitySetUp(player);
        ServerLevel level = player.serverLevel();
        StandManager.giveStand(player, ModStands.MADE_IN_HEAVEN.get());
        if (StandManager.getSummoned(player) == null) {
            StandManager.toggleSummon(player);
        }
        StandAbilities.resetCooldowns(player);
        for (BlockPos pos : BlockPos.betweenClosed(platform.offset(-10, -4, -10), platform.offset(10, -1, 10))) {
            boolean pool = Math.abs(pos.getX() - platform.getX()) <= 7 && Math.abs(pos.getZ() - platform.getZ()) <= 7
                    && pos.getY() >= platform.getY() - 3;
            level.setBlock(pos, (pool ? Blocks.WATER : Blocks.STONE).defaultBlockState(), Block.UPDATE_CLIENTS);
        }
        for (int x = -10; x <= 10; x++) {
            for (int y = 0; y <= 2; y++) {
                level.setBlock(platform.offset(x, y, -10), Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS);
            }
        }
        log("water pool", platform);
    }

    private static void logWater(Minecraft mc, String what) {
        log("water " + what + " (client)", String.format(java.util.Locale.ROOT,
                "y %.3f (surface %.3f), on ground %s, in water %s, runs on water %s", mc.player.getY(),
                platform.getY() - 1 + 8 / 9.0, mc.player.onGround(), mc.player.isInWater(), WaterRunning.runsOnWater(mc.player)));
        onServer(mc, player -> log("water " + what + " (server)", String.format(java.util.Locale.ROOT,
                "y %.3f, C %s, runs on water %s", player.getY(), AcceleratedWorld.isActive(player),
                WaterRunning.runsOnWater(player))));
    }

    private static void log(String what, Object result) {
        LOGGER.info("Screenshot tour: {} -> {}", what, result);
    }

    private static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, "tour_" + name + ".png", mc.getMainRenderTarget(), message -> {});
        LOGGER.info("Screenshot tour: {}", name);
    }
}
