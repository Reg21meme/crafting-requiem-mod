package com.reg21meme.jojo.client.dev;

import com.mojang.logging.LogUtils;
import com.reg21meme.jojo.CraftingRequiem;
import com.reg21meme.jojo.client.TimeEraseClient;
import com.reg21meme.jojo.effect.Bleeding;
import com.reg21meme.jojo.network.TimeEraseFlashPayload;
import com.reg21meme.jojo.registry.ModSounds;
import com.reg21meme.jojo.registry.ModStands;
import com.reg21meme.jojo.stand.AbilityInput;
import com.reg21meme.jojo.stand.AbilitySlot;
import com.reg21meme.jojo.stand.StandAbilities;
import com.reg21meme.jojo.stand.StandManager;
import com.reg21meme.jojo.stand.kingcrimson.Epitaph;
import com.reg21meme.jojo.stand.kingcrimson.EpitaphGaze;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import org.slf4j.Logger;

/**
 * Dev only (not in the jar): with {@code -Dcraftingrequiem.screenshotTour=true} (the {@code runScreenshotClient}
 * Gradle task), plays King Crimson's Time Erase, then Epitaph (with a dodge) and Donut Punch (with its
 * bleeding), in a copy of a saved world and saves screenshots of each stage to {@code run/screenshots/tour_*.png},
 * then quits. For checking the visuals without playing.
 */
@EventBusSubscriber(modid = CraftingRequiem.MODID, value = Dist.CLIENT)
final class ScreenshotTour {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final boolean ENABLED = Boolean.getBoolean("craftingrequiem.screenshotTour");
    /** Ticks in the world before anything happens, so the chunks around are loaded and drawn. */
    private static final int SETTLE = 160;

    private static int tick = -1;
    private static boolean wasActive;
    private static final List<UUID> mobs = new ArrayList<>();

    private ScreenshotTour() {}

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
        }
        tick++;
        int t = tick - SETTLE;
        if (TimeEraseClient.isActive() != wasActive) {
            wasActive = TimeEraseClient.isActive();
            LOGGER.info("Screenshot tour: Time Erase {} on this client at tick {}", wasActive ? "started" : "ended", t);
        }
        switch (t) {
            case -100 -> onServer(mc, ScreenshotTour::setUp);
            case 0 -> shot(mc, "01_before");
            case 1 -> onServer(mc, player -> log("V", StandAbilities.use(player, AbilitySlot.S_TIER, AbilityInput.NONE)));
            case 4 -> shot(mc, "02_sweep_coming");
            case 7 -> shot(mc, "03_sweep_covering");
            case 10 -> shot(mc, "04_sweep_revealing");
            case 45 -> shot(mc, "05_settled");
            case 46 -> mc.player.setXRot(-30f);
            case 51 -> shot(mc, "06_sky");
            case 52 -> mc.player.setXRot(40f);
            case 57 -> shot(mc, "07_ground");
            case 58 -> {
                mc.player.setXRot(15f);
                mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            }
            case 63 -> shot(mc, "08_third_person");
            case 64 -> {
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                mc.player.setXRot(12f);
                onServer(mc, ScreenshotTour::moveAMob);
            }
            case 71 -> shot(mc, "09_ghost");
            // it runs out by itself, so the end lines up with the user's effect sound like in play
            case 172 -> shot(mc, "10_end_sweep_coming");
            case 175 -> shot(mc, "11_end_sweep_covering");
            case 178 -> shot(mc, "12_end_sweep_revealing");
            case 200 -> shot(mc, "13_after");
            // not part of the user's own Time Erase: a demo of what ANOTHER Stand user near it gets at its end
            // (the sweep and the ending sound, which the server only sends to other Stand users)
            case 210 -> {
                LOGGER.info("Screenshot tour: demo of what another Stand user sees and hears at the end");
                TimeEraseClient.onFlash(TimeEraseFlashPayload.INSTANCE);
                mc.getSoundManager().play(new SimpleSoundInstance(ModSounds.KING_CRIMSON_TIME_ERASE_END_EFFECT.take(0),
                        SoundSource.PLAYERS, 1f, 1f, RandomSource.create(), mc.player.blockPosition()));
            }
            case 214 -> shot(mc, "14_demo_another_stand_user_sees_the_end_sweep");
            // Epitaph (C): open, seen in first person and on King Crimson's forehead, then a dodge
            case 230 -> onServer(mc, player -> log("C", StandAbilities.use(player, AbilitySlot.UTILITY, AbilityInput.NONE)));
            case 232 -> onServer(mc, player -> log("Epitaph looks",
                    EpitaphGaze.order(StandManager.getSummoned(player).getEpitaphSeed())));
            case 236 -> shot(mc, "15_epitaph_open");
            case 238 -> mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
            case 244 -> shot(mc, "16_epitaph_on_king_crimsons_forehead");
            case 246 -> mc.options.setCameraType(CameraType.FIRST_PERSON);
            case 248 -> shot(mc, "16b_epitaph_looking");
            case 250 -> onServer(mc, player -> withHusk(player, husk -> {
                boolean hurt = player.hurt(player.damageSources().mobAttack(husk), 2f);
                log("the husk hits the player", (hurt ? "hurt" : "dodged") + ", Epitaph open: " + Epitaph.isOpen(player));
            }));
            case 252 -> shot(mc, "17_epitaph_dodge_behind_the_husk");
            // Donut Punch (Z) on the husk, from behind it, seen in third person
            case 262 -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            case 266 -> onServer(mc, player -> log("Z", StandAbilities.use(player, AbilitySlot.ATTACK_1, AbilityInput.NONE)));
            case 272 -> shot(mc, "18_donut_punch_wind_up");
            case 277 -> shot(mc, "19_donut_punch_lands");
            case 279 -> onServer(mc, player -> withHusk(player, husk ->
                    log("the husk after the punch", husk.getHealth() + " health, bleeding x" + Bleeding.stacks(husk))));
            case 290 -> shot(mc, "20_bleeding_drips");
            case 292 -> {
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                onServer(mc, player -> {
                    Bleeding.addStack(player, null);
                    Bleeding.addStack(player, null);
                });
            }
            case 300 -> shot(mc, "21_bleeding_icon");
            case 302 -> mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
            case 318 -> shot(mc, "22_bleeding_player_drips");
            case 322 -> {
                LOGGER.info("Screenshot tour: done");
                mc.stop();
            }
            default -> {}
        }
    }

    /** Daytime, clear, King Crimson given and out, and a few mobs in front of the player that stay put. */
    private static void setUp(ServerPlayer player) {
        MinecraftServer server = player.getServer();
        ServerLevel level = player.serverLevel();
        level.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, server);
        level.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false, server);
        level.setDayTime(6000);
        level.setWeatherParameters(12000, 0, false, false);
        StandManager.giveStand(player, ModStands.KING_CRIMSON.get());
        StandManager.toggleSummon(player);
        player.connection.teleport(player.getX(), player.getY(), player.getZ(), player.getYRot(), 12f);

        Vec3 forward = Vec3.directionFromRotation(0f, player.getYRot());
        Vec3 left = new Vec3(forward.z, 0, -forward.x);
        spawn(level, EntityType.HUSK, player.position().add(forward.scale(6)));
        spawn(level, EntityType.VILLAGER, player.position().add(forward.scale(5)).add(left.scale(3)));
        spawn(level, EntityType.PIG, player.position().add(forward.scale(8)).add(left.scale(-3)));
        spawn(level, EntityType.IRON_GOLEM, player.position().add(forward.scale(11)).add(left.scale(1.5)));
        LOGGER.info("Screenshot tour: set up at {}", player.position());
    }

    private static void spawn(ServerLevel level, EntityType<? extends Mob> type, Vec3 at) {
        int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, (int) Math.floor(at.x), (int) Math.floor(at.z));
        Mob mob = type.spawn(level, BlockPos.containing(at.x, y, at.z), MobSpawnType.COMMAND);
        if (mob != null) {
            mob.setNoAi(true);
            mob.setYRot(level.random.nextFloat() * 360f);
            mob.setYHeadRot(mob.getYRot());
            mob.setYBodyRot(mob.getYRot());
            mobs.add(mob.getUUID());
        }
    }

    /** Moves the husk aside, so its ghost (where it will snap back to) stands apart from it. */
    private static void moveAMob(ServerPlayer player) {
        if (!mobs.isEmpty() && player.serverLevel().getEntity(mobs.get(0)) instanceof Mob mob) {
            Vec3 forward = Vec3.directionFromRotation(0f, player.getYRot());
            Vec3 to = mob.position().add(forward.z * 3, 0, -forward.x * 3);
            int y = player.serverLevel().getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, (int) Math.floor(to.x), (int) Math.floor(to.z));
            mob.teleportTo(to.x, y, to.z);
        }
    }

    /** Runs {@code action} with the husk set up in front of the player, if it's still there. */
    private static void withHusk(ServerPlayer player, Consumer<Mob> action) {
        if (!mobs.isEmpty() && player.serverLevel().getEntity(mobs.get(0)) instanceof Mob husk) {
            action.accept(husk);
        } else {
            LOGGER.info("Screenshot tour: the husk is gone");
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
