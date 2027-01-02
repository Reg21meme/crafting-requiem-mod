package com.reg21meme.jojo.gametest;

import static com.reg21meme.jojo.stand.wonderofu.BadLuck.*;

import com.reg21meme.jojo.CraftingRequiem;
import com.reg21meme.jojo.config.ModCommonConfig;
import com.reg21meme.jojo.effect.Bleeding;
import com.reg21meme.jojo.entity.CalamityObject;
import com.reg21meme.jojo.item.Omamori;
import com.reg21meme.jojo.registry.ModDamageTypes;
import com.reg21meme.jojo.registry.ModEffects;
import com.reg21meme.jojo.registry.ModStands;
import com.reg21meme.jojo.stand.AbilityInput;
import com.reg21meme.jojo.stand.AbilitySlot;
import com.reg21meme.jojo.stand.StandAbilities;
import com.reg21meme.jojo.stand.StandCombat;
import com.reg21meme.jojo.stand.StandManager;
import com.reg21meme.jojo.stand.Stun;
import com.reg21meme.jojo.stand.kingcrimson.Epitaph;
import com.reg21meme.jojo.stand.wonderofu.BadLuck;
import com.reg21meme.jojo.stand.wonderofu.Calamity;
import com.reg21meme.jojo.stand.wonderofu.Surroundings;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Bee;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.entity.animal.horse.Horse;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.EnderMan;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.entity.monster.Phantom;
import net.minecraft.world.entity.monster.Skeleton;
import net.minecraft.world.entity.monster.Spider;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.AnvilBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FlowerPotBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.LightningRodBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Wonder of U's passive, Calamity: who chases its user (a mob after them, a player looking at them, whoever hit them),
 * who never does (pets, friends, anyone their Omamori protects, creative players), the misfortune meter, where each of
 * the 38 bad lucks can happen, and what each one does, with nothing left behind in the world.
 */
@GameTestHolder(CraftingRequiem.MODID)
@PrefixGameTestTemplate(false)
public class CalamityGameTest {
    private static final String BATCH = "calamity";
    private static final int SPAWN_INVULNERABLE_TICKS = 60;
    private static final List<ResourceKey<DamageType>> TYPES = List.of(ModDamageTypes.CALAMITY_RAINDROPS,
            ModDamageTypes.CALAMITY_LIGHTNING, ModDamageTypes.CALAMITY_TRIP, ModDamageTypes.CALAMITY_SNOW,
            ModDamageTypes.CALAMITY_ANVIL, ModDamageTypes.CALAMITY_FLOWERPOT, ModDamageTypes.CALAMITY_DRIPSTONE,
            ModDamageTypes.CALAMITY_CAVE_IN, ModDamageTypes.CALAMITY_BRANCH, ModDamageTypes.CALAMITY_FALLING_ROCK,
            ModDamageTypes.CALAMITY_TUMBLE, ModDamageTypes.CALAMITY_PRICKLES, ModDamageTypes.CALAMITY_CUT,
            ModDamageTypes.CALAMITY_GLASS, ModDamageTypes.CALAMITY_MINECART, ModDamageTypes.CALAMITY_DOOR,
            ModDamageTypes.CALAMITY_KICK, ModDamageTypes.CALAMITY_BACKFIRE, ModDamageTypes.CALAMITY_GUST,
            ModDamageTypes.CALAMITY_WATER, ModDamageTypes.CALAMITY_GROUND);

    // ---------------------------------------------------------------- helpers

    /** A Wonder of U user (creative, floating where put), facing +z. Calamity is on whether the Stand is out or not. */
    @SuppressWarnings("removal") // still the way to get a mock ServerPlayer in 1.21.1
    private static ServerPlayer user(GameTestHelper helper, Vec3 at) {
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        Vec3 abs = helper.absoluteVec(at);
        player.moveTo(abs.x, abs.y, abs.z, 0f, 0f);
        player.setYHeadRot(0f);
        StandManager.giveStand(player, ModStands.WONDER_OF_U.get());
        return player;
    }

    /** A survival player with no Stand, looking the given way. */
    @SuppressWarnings("removal")
    private static ServerPlayer survivor(GameTestHelper helper, Vec3 at, float yaw, float pitch) {
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setGameMode(GameType.SURVIVAL);
        Vec3 abs = helper.absoluteVec(at);
        player.moveTo(abs.x, abs.y, abs.z, yaw, pitch);
        player.setYHeadRot(yaw);
        return player;
    }

    private static void remove(GameTestHelper helper, ServerPlayer... players) {
        for (ServerPlayer player : players) {
            helper.getLevel().getServer().getPlayerList().remove(player);
        }
    }

    private static double light() {
        return ModCommonConfig.CALAMITY_LIGHT_DAMAGE.get();
    }

    private static double medium() {
        return ModCommonConfig.CALAMITY_DAMAGE.get();
    }

    private static double heavy() {
        return ModCommonConfig.CALAMITY_HEAVY_DAMAGE.get();
    }

    private static void assertHealth(GameTestHelper helper, String what, LivingEntity entity, double expected) {
        helper.assertTrue(Math.abs(entity.getHealth() - expected) < 1.0e-3,
                what + " left " + entity.getHealth() + " health, not " + expected);
    }

    /** A stone floor at y = 0 of a 5x10x5. */
    private static void floor(GameTestHelper helper) {
        for (BlockPos pos : BlockPos.betweenClosed(0, 0, 0, 4, 0, 4)) {
            helper.setBlock(pos, Blocks.STONE);
        }
    }

    /** The 5x10x5 back to a stone floor and air, and every entity in it but the players gone. */
    private static void reset(GameTestHelper helper) {
        for (BlockPos pos : BlockPos.betweenClosed(0, 0, 0, 4, 9, 4)) {
            helper.setBlock(pos, pos.getY() == 0 ? Blocks.STONE : Blocks.AIR);
        }
        helper.getLevel().getEntitiesOfClass(Entity.class, helper.getBounds().inflate(2), e -> !(e instanceof Player))
                .forEach(Entity::discard);
    }

    private static Villager villager(GameTestHelper helper, Vec3 at) {
        Villager villager = helper.spawnWithNoFreeWill(EntityType.VILLAGER, at);
        villager.setOnGround(true);
        return villager;
    }

    /** Checks which bad lucks fit {@code chaser} where it is: all of {@code yes}, none of {@code no}. */
    private static void fits(GameTestHelper helper, String place, LivingEntity chaser, List<BadLuck> yes, List<BadLuck> no) {
        List<BadLuck> fitting = BadLuck.fitting(Surroundings.of(chaser));
        for (BadLuck luck : yes) {
            helper.assertTrue(fitting.contains(luck), place + ": " + luck + " doesn't fit (only " + fitting + ")");
        }
        for (BadLuck luck : no) {
            helper.assertFalse(fitting.contains(luck), place + ": " + luck + " fits (" + fitting + ")");
        }
    }

    private static List<CalamityObject> objects(GameTestHelper helper) {
        return helper.getLevel().getEntitiesOfClass(CalamityObject.class, helper.getBounds().inflate(2));
    }

    /** The one thing a bad luck dropped, then gone (so the next check starts clean). */
    private static CalamityObject dropped(GameTestHelper helper, String what) {
        List<CalamityObject> objects = objects(helper);
        helper.assertTrue(!objects.isEmpty(), what + " dropped nothing");
        CalamityObject object = objects.get(0);
        objects.forEach(Entity::discard);
        return object;
    }

    private static double across(Vec3 motion) {
        return Math.sqrt(motion.x * motion.x + motion.z * motion.z);
    }

    // ---------------------------------------------------------------- who chases

    /** Wonder of U has Calamity; its damage types are registered, push nobody and aren't Stand attacks (Block can't stop them). */
    @GameTest(template = "empty_3x3x3", batch = BATCH)
    public static void wonderOfUHasCalamity(GameTestHelper helper) {
        helper.assertTrue(ModStands.WONDER_OF_U.get().passives().contains(Calamity.PASSIVE), "Wonder of U has no Calamity");
        Registry<DamageType> types = helper.getLevel().registryAccess().registryOrThrow(Registries.DAMAGE_TYPE);
        for (ResourceKey<DamageType> key : TYPES) {
            Holder<DamageType> type = types.getHolder(key).orElse(null);
            helper.assertTrue(type != null, key.location() + " isn't registered");
            helper.assertTrue(type.is(DamageTypeTags.NO_KNOCKBACK) && type.is(DamageTypeTags.BYPASSES_COOLDOWN),
                    key.location() + " isn't in no_knockback and bypasses_cooldown");
            helper.assertFalse(type.is(ModDamageTypes.STAND_ATTACK), key.location() + " is a Stand attack");
        }
        double range = ModCommonConfig.CALAMITY_RANGE.get();
        double near = ModCommonConfig.CALAMITY_NEAR_TICKS.get();
        double far = ModCommonConfig.CALAMITY_FAR_TICKS.get();
        helper.assertTrue(Math.abs(Calamity.fillTicks(0, range) - near) < 1.0e-6, "right next to the user it takes "
                + Calamity.fillTicks(0, range) + " ticks, not " + near);
        helper.assertTrue(Math.abs(Calamity.fillTicks(range, range) - far) < 1.0e-6, "at the edge it takes "
                + Calamity.fillTicks(range, range) + " ticks, not " + far);
        double middle = Calamity.fillTicks(range / 2, range);
        helper.assertTrue(middle > near && middle < far, "half way it takes " + middle + " ticks");
        ServerPlayer player = user(helper, new Vec3(1.5, 1, 0.5));
        helper.runAfterDelay(2, () -> {
            helper.assertTrue(Calamity.isOn(player), "Calamity isn't on for a Wonder of U user with the Stand put away");
            StandManager.clearStand(player);
        });
        helper.runAfterDelay(4, () -> {
            helper.assertFalse(Calamity.isOn(player), "Calamity stayed on after the Stand was cleared");
            remove(helper, player);
            helper.succeed();
        });
    }

    /** A mob after the user fills its meter in about calamityNearTicks right next to them, then bad luck strikes it. */
    @GameTest(template = "empty_3x3x3", batch = BATCH, timeoutTicks = 140)
    public static void aMobAfterTheUserMeetsBadLuck(GameTestHelper helper) {
        ServerPlayer player = user(helper, new Vec3(1.5, 1, 0.5));
        Husk husk = helper.spawnWithNoFreeWill(EntityType.HUSK, new Vec3(1.5, 1, 2.5));
        husk.setTarget(player);
        int near = ModCommonConfig.CALAMITY_NEAR_TICKS.get();
        helper.runAfterDelay(near / 2, () -> {
            Calamity.Chase chase = Calamity.chase(player, husk);
            helper.assertTrue(chase != null && chase.chasing, "a husk after the user doesn't chase them");
            helper.assertTrue(chase.meter > 0.3 && chase.meter < 0.7, "half way the meter is at " + chase.meter);
            helper.assertTrue(chase.last == null, "bad luck came early");
        });
        helper.runAfterDelay(near + 10, () -> {
            Calamity.Chase chase = Calamity.chase(player, husk);
            helper.assertTrue(chase != null && chase.last != null, "no bad luck came to the husk");
            helper.assertTrue(chase.meter < 0.3, "the meter didn't start over: " + chase.meter);
            remove(helper, player);
            helper.succeed();
        });
    }

    /** A player looking at the user chases them, and still does for calamityLookMemoryTicks after looking away. */
    @GameTest(template = "empty_3x3x3", batch = BATCH, timeoutTicks = 100)
    public static void aPlayerLookingAtTheUserChasesThem(GameTestHelper helper) {
        ServerPlayer player = user(helper, new Vec3(1.5, 1, 0.5));
        ServerPlayer watcher = survivor(helper, new Vec3(1.5, 1, 2.5), 180f, 15f); // facing the user
        int memory = ModCommonConfig.CALAMITY_LOOK_MEMORY_TICKS.get();
        helper.runAfterDelay(2, () -> {
            Calamity.Chase chase = Calamity.chase(player, watcher);
            helper.assertTrue(chase != null && chase.chasing, "a player looking at the user doesn't chase them");
            watcher.setYRot(0f); // looks away
            watcher.setYHeadRot(0f);
        });
        helper.runAfterDelay(2 + memory - 8, () -> {
            Calamity.Chase chase = Calamity.chase(player, watcher);
            helper.assertTrue(chase != null && chase.chasing, "the look was forgotten too soon");
        });
        helper.runAfterDelay(2 + memory + 8, () -> {
            Calamity.Chase chase = Calamity.chase(player, watcher);
            helper.assertTrue(chase == null || !chase.chasing, "a player who looked away still chases the user");
            remove(helper, player, watcher);
            helper.succeed();
        });
    }

    /** Whoever hits the user chases them for a while, looking or not. */
    @GameTest(template = "empty_3x3x3", batch = BATCH, timeoutTicks = SPAWN_INVULNERABLE_TICKS + 30)
    public static void hittingTheUserMakesAChaser(GameTestHelper helper) {
        ServerPlayer player = user(helper, new Vec3(1.5, 1, 0.5));
        player.setGameMode(GameType.SURVIVAL);
        // a villager never goes after anyone on its own (a husk would: its targeting outlives spawnWithNoFreeWill)
        Villager hitter = helper.spawnWithNoFreeWill(EntityType.VILLAGER, new Vec3(1.5, 1, 2.5));
        helper.runAfterDelay(SPAWN_INVULNERABLE_TICKS + 2, () -> {
            helper.assertTrue(Calamity.chase(player, hitter) == null, "the villager chased the user before hitting them: "
                    + Calamity.chase(player, hitter));
            helper.assertTrue(player.hurt(player.damageSources().mobAttack(hitter), 1f), "the hit didn't land");
        });
        helper.runAfterDelay(SPAWN_INVULNERABLE_TICKS + 4, () -> {
            Calamity.Chase chase = Calamity.chase(player, hitter);
            helper.assertTrue(chase != null && chase.chasing, "hitting the user didn't make the villager a chaser");
            remove(helper, player);
            helper.succeed();
        });
    }

    /** Never a chaser: their own pet, a teammate, one their Omamori protects, a creative or spectator player, an armor stand. */
    @GameTest(template = "empty_3x3x3", batch = BATCH)
    public static void friendsNeverChase(GameTestHelper helper) {
        ServerPlayer player = user(helper, new Vec3(1.5, 1, 0.5));
        Wolf pet = helper.spawnWithNoFreeWill(EntityType.WOLF, new Vec3(0.5, 1, 2.5));
        pet.tame(player);
        helper.assertFalse(Calamity.canChase(player, pet), "their own wolf can chase them");
        Wolf stray = helper.spawnWithNoFreeWill(EntityType.WOLF, new Vec3(2.5, 1, 2.5));
        helper.assertTrue(Calamity.canChase(player, stray), "a stray wolf can't chase them");
        Villager friend = helper.spawnWithNoFreeWill(EntityType.VILLAGER, new Vec3(1.5, 1, 2.5));
        helper.assertTrue(Calamity.canChase(player, friend), "a villager can't chase them");
        helper.assertTrue(Omamori.toggle(player, friend), "the Omamori didn't mark the villager");
        helper.assertFalse(Calamity.canChase(player, friend), "a villager their Omamori protects can chase them");
        Omamori.toggle(player, friend);
        ArmorStand stand = helper.spawn(EntityType.ARMOR_STAND, new Vec3(0.5, 1, 1.5));
        helper.assertFalse(Calamity.canChase(player, stand), "an armor stand can chase them");
        ServerPlayer survivor = survivor(helper, new Vec3(2.5, 1, 1.5), 0f, 0f);
        helper.assertTrue(Calamity.canChase(player, survivor), "a survival player can't chase them");
        // mock players all have one name, so a team of it holds both; taken away in the same tick
        Scoreboard scoreboard = helper.getLevel().getScoreboard();
        PlayerTeam team = scoreboard.addPlayerTeam("calamity_test");
        scoreboard.addPlayerToTeam(player.getScoreboardName(), team);
        boolean teammate = Calamity.canChase(player, survivor);
        scoreboard.removePlayerTeam(team);
        helper.assertFalse(teammate, "a teammate can chase them");
        survivor.setGameMode(GameType.CREATIVE);
        helper.assertFalse(Calamity.canChase(player, survivor), "a creative player can chase them");
        survivor.setGameMode(GameType.SPECTATOR);
        helper.assertFalse(Calamity.canChase(player, survivor), "a spectator can chase them");
        remove(helper, player, survivor);
        helper.succeed();
    }

    /** Bad luck has no attacker: a King Crimson user's Block doesn't soften it and their Epitaph doesn't dodge it. */
    @GameTest(template = "empty_3x3x3", batch = BATCH, timeoutTicks = SPAWN_INVULNERABLE_TICKS + 30)
    public static void blockAndEpitaphCantStopBadLuck(GameTestHelper helper) {
        ServerPlayer player = user(helper, new Vec3(1.5, 1, 0.5));
        ServerPlayer chaser = survivor(helper, new Vec3(1.5, 1, 2.5), 180f, 0f);
        StandManager.giveStand(chaser, ModStands.KING_CRIMSON.get());
        helper.assertTrue(StandManager.toggleSummon(chaser), "summon failed");
        StandCombat.setInput(chaser, false, false, true);
        helper.runAfterDelay(SPAWN_INVULNERABLE_TICKS + 2, () -> {
            helper.assertTrue(StandCombat.isBlocking(chaser), "the chaser isn't blocking");
            helper.assertTrue(StandAbilities.use(chaser, AbilitySlot.ABILITY_3, AbilityInput.NONE) == StandAbilities.Result.USED,
                    "Epitaph was not used");
            Calamity.strike(player, chaser, TRIP);
            assertHealth(helper, "a trip through Block and Epitaph", chaser, chaser.getMaxHealth() - light());
            helper.assertTrue(Epitaph.isOpen(chaser), "Epitaph dodged bad luck");
            StandCombat.setInput(chaser, false, false, false);
            remove(helper, player, chaser);
            helper.succeed();
        });
    }

    /** A chaser killed by bad luck counts as the user's kill, with the death message naming them. */
    @GameTest(template = "empty_3x3x3", batch = BATCH)
    public static void aBadLuckKillIsTheUsers(GameTestHelper helper) {
        ServerPlayer player = user(helper, new Vec3(1.5, 1, 0.5));
        Villager villager = helper.spawnWithNoFreeWill(EntityType.VILLAGER, new Vec3(1.5, 1, 2.5));
        helper.runAfterDelay(2, () -> {
            villager.setHealth(1f);
            Calamity.strike(player, villager, TRIP);
            helper.assertTrue(villager.isDeadOrDying(), "the trip didn't kill the villager");
            helper.assertTrue(villager.getKillCredit() == player, "the kill isn't the Wonder of U user's");
            // a dead mob's combat log is emptied as it dies: the message its death had, from the damage type
            Component message = new DamageSource(helper.getLevel().registryAccess().registryOrThrow(Registries.DAMAGE_TYPE)
                    .getHolderOrThrow(ModDamageTypes.CALAMITY_TRIP)).getLocalizedDeathMessage(villager);
            String key = message.getContents() instanceof TranslatableContents translatable ? translatable.getKey() : "";
            helper.assertTrue(key.equals("death.attack.craftingrequiem.calamity_trip.player"), "the death message is " + key);
            remove(helper, player);
            helper.succeed();
        });
    }

    // ---------------------------------------------------------------- where it happens, and what it does

    /** Never the same bad luck twice in a row (unless it's the only one), and common ones come more often. */
    @GameTest(template = "empty_5x10x5", batch = "calamity_pick", skyAccess = true)
    public static void badLuckNeverComesTwiceInARow(GameTestHelper helper) {
        reset(helper);
        Villager villager = villager(helper, new Vec3(2.5, 1, 2.5));
        Surroundings open = Surroundings.of(villager);
        RandomSource random = RandomSource.create(21);
        Map<BadLuck, Integer> counts = new EnumMap<>(BadLuck.class);
        BadLuck last = null;
        for (int i = 0; i < 2000; i++) {
            BadLuck luck = BadLuck.pick(open, last, random);
            helper.assertTrue(luck != null && luck != last, "bad luck " + luck + " came twice in a row");
            counts.merge(luck, 1, Integer::sum);
            last = luck;
        }
        int anvils = counts.getOrDefault(ANVIL, 0);
        int trips = counts.getOrDefault(TRIP, 0);
        helper.assertTrue(anvils > trips * 1.2, anvils + " anvils to " + trips + " trips: a common one isn't likelier");
        villager.discard();
        // floating in a box, nothing over them but a roof: only a cut fits, and it can come again
        ServerPlayer floating = survivor(helper, new Vec3(2.5, 4, 2.5), 0f, 0f);
        for (BlockPos pos : BlockPos.betweenClosed(0, 8, 0, 4, 8, 4)) {
            helper.setBlock(pos, Blocks.BARRIER); // a roof that is no cave, house or Nether
        }
        Surroundings air = Surroundings.of(floating);
        helper.assertTrue(BadLuck.fitting(air).equals(List.of(CUT)), "in the air " + BadLuck.fitting(air) + " fit");
        helper.assertTrue(BadLuck.pick(air, CUT, random) == CUT, "the only bad luck that fits didn't come again");
        remove(helper, floating);
        helper.succeed();
    }

    /** Every bad luck fits where it should (and not where it shouldn't), and does what it does. */
    @GameTest(template = "empty_5x10x5", batch = "calamity_places", skyAccess = true, timeoutTicks = 40)
    public static void badLuckFitsWhereTheChaserIs(GameTestHelper helper) {
        ServerPlayer user = user(helper, new Vec3(0.5, 8, 0.5));
        Vec3 middle = new Vec3(2.5, 1, 2.5);
        BlockPos side = new BlockPos(4, 1, 2);

        // open ground under the sky
        reset(helper);
        Villager v = villager(helper, middle);
        fits(helper, "open ground", v, List.of(TRIP, CUT, TWISTED_ANKLE, ANVIL),
                // not what would need something nearby: earlier tests leave blocks (glass, rails) beside this one
                List.of(DRIPSTONE, CAVE_IN, FALLING_ROCK, BRANCH, FLOWERPOT, ICE_SLIP, SINKING, LEDGE, TUMBLE, CRAMP,
                        THROWN_OFF, DROP_ITEM, BACKFIRE, CREEPER, GUST, LOST_GRIP, DROP_OF_WATER, VOID_EDGE));
        Calamity.strike(user, v, TRIP);
        assertHealth(helper, "a trip", v, v.getMaxHealth() - light());
        helper.assertTrue(Stun.isStunned(v) && v.hasEffect(MobEffects.MOVEMENT_SLOWDOWN), "a trip didn't keep them down");
        Calamity.strike(user, v, CUT);
        helper.assertTrue(Bleeding.stacks(v) == 1, "a cut didn't bleed");
        Calamity.strike(user, v, TWISTED_ANKLE);
        helper.assertTrue(v.hasEffect(ModEffects.TWISTED_ANKLE) && v.getAttributeValue(Attributes.JUMP_STRENGTH) < 1.0e-6,
                "a twisted ankle didn't stop them jumping");
        helper.assertFalse(TWISTED_ANKLE.fits(Surroundings.of(v)), "an ankle can twist twice at once");
        Calamity.strike(user, v, ANVIL);
        helper.assertTrue(dropped(helper, "an anvil").getState().getBlock() instanceof AnvilBlock, "what fell isn't an anvil");

        // a storm
        ServerLevel level = helper.getLevel();
        float rain = level.getRainLevel(1f);
        float thunder = level.getThunderLevel(1f);
        level.setRainLevel(1f);
        level.setThunderLevel(1f);
        try {
            fits(helper, "in a storm", v, List.of(RAINDROPS, WET_SLIP, LIGHTNING), List.of());
        } finally {
            level.setRainLevel(rain);
            level.setThunderLevel(thunder);
        }
        float health = v.getHealth();
        Calamity.strike(user, v, RAINDROPS);
        assertHealth(helper, "raindrops", v, health - heavy());
        Calamity.strike(user, v, LIGHTNING);
        assertHealth(helper, "lightning", v, health - 2 * heavy());
        helper.assertTrue(v.getRemainingFireTicks() > 0, "lightning didn't set them alight");
        Calamity.strike(user, v, WET_SLIP);
        assertHealth(helper, "a slip in the rain", v, health - 2 * heavy() - light());

        // ice, sand
        reset(helper);
        helper.setBlock(new BlockPos(2, 0, 2), Blocks.ICE);
        v = villager(helper, middle);
        fits(helper, "on ice", v, List.of(ICE_SLIP), List.of(SINKING));
        Calamity.strike(user, v, ICE_SLIP);
        helper.assertTrue(across(v.getDeltaMovement()) > 0.9, "an ice slip didn't send them sliding");
        reset(helper);
        helper.setBlock(new BlockPos(2, 0, 2), Blocks.SAND);
        v = villager(helper, middle);
        fits(helper, "on sand", v, List.of(SINKING), List.of(ICE_SLIP));
        Calamity.strike(user, v, SINKING);
        helper.assertTrue(Stun.isStunned(v), "sinking sand didn't hold them");

        // a cave's ceiling, the Nether's
        reset(helper);
        for (BlockPos pos : BlockPos.betweenClosed(0, 5, 0, 4, 5, 4)) {
            helper.setBlock(pos, Blocks.STONE);
        }
        v = villager(helper, middle);
        fits(helper, "in a cave", v, List.of(DRIPSTONE, CAVE_IN), List.of(ANVIL, FALLING_ROCK, BRANCH));
        Calamity.strike(user, v, DRIPSTONE);
        helper.assertTrue(dropped(helper, "dripstone").getState().is(Blocks.POINTED_DRIPSTONE), "what fell isn't dripstone");
        Calamity.strike(user, v, CAVE_IN);
        helper.assertTrue(dropped(helper, "a cave-in").getState().is(Blocks.GRAVEL), "what fell isn't gravel");
        reset(helper);
        for (BlockPos pos : BlockPos.betweenClosed(0, 5, 0, 4, 5, 4)) {
            helper.setBlock(pos, Blocks.NETHERRACK);
        }
        v = villager(helper, middle);
        fits(helper, "under the Nether's ceiling", v, List.of(FALLING_ROCK), List.of(DRIPSTONE, CAVE_IN, ANVIL));
        Calamity.strike(user, v, FALLING_ROCK);
        BlockState rock = dropped(helper, "a falling rock").getState();
        helper.assertTrue(rock.is(Blocks.NETHERRACK) || rock.is(Blocks.GLOWSTONE), "what fell is " + rock);

        // a tree, a house
        reset(helper);
        helper.setBlock(new BlockPos(2, 6, 2), Blocks.BIRCH_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true));
        v = villager(helper, middle);
        fits(helper, "under a tree", v, List.of(BRANCH), List.of(FLOWERPOT, DRIPSTONE));
        Calamity.strike(user, v, BRANCH);
        CalamityObject branch = dropped(helper, "a branch");
        helper.assertTrue(branch.getState().is(Blocks.BIRCH_LOG) && branch.tumbles(), "what fell is " + branch.getState());
        reset(helper);
        for (BlockPos pos : List.of(new BlockPos(0, 2, 0), new BlockPos(4, 2, 0), new BlockPos(0, 2, 4), new BlockPos(4, 2, 4))) {
            helper.setBlock(pos, Blocks.OAK_PLANKS);
        }
        v = villager(helper, middle);
        fits(helper, "by a house", v, List.of(FLOWERPOT), List.of(BRANCH));
        Calamity.strike(user, v, FLOWERPOT);
        helper.assertTrue(dropped(helper, "a flowerpot").getState().getBlock() instanceof FlowerPotBlock, "what fell isn't a pot");

        // stairs, a ledge
        reset(helper);
        helper.setBlock(new BlockPos(2, 0, 2), Blocks.STONE_STAIRS.defaultBlockState()
                .setValue(StairBlock.FACING, Direction.NORTH).setValue(StairBlock.HALF, Half.BOTTOM));
        v = villager(helper, middle);
        fits(helper, "on stairs", v, List.of(TUMBLE), List.of(LEDGE));
        health = v.getHealth();
        Calamity.strike(user, v, TUMBLE);
        assertHealth(helper, "a tumble", v, health - light());
        helper.assertTrue(v.getDeltaMovement().z > 0.5, "a tumble didn't send them down the stairs: " + v.getDeltaMovement());
        reset(helper);
        for (int y = 1; y <= 4; y++) {
            helper.setBlock(new BlockPos(2, y, 2), Blocks.STONE);
        }
        v = villager(helper, new Vec3(2.5, 5, 2.5));
        fits(helper, "on a pillar", v, List.of(LEDGE), List.of(VOID_EDGE, TUMBLE));
        Calamity.strike(user, v, LEDGE);
        helper.assertTrue(Stun.isStunned(v) && across(v.getDeltaMovement()) > 0.3, "they didn't stumble off the ledge");

        // a cactus, water, lava, a campfire
        reset(helper);
        helper.setBlock(side.below(), Blocks.SAND);
        helper.setBlock(side, Blocks.CACTUS);
        v = villager(helper, middle);
        fits(helper, "by a cactus", v, List.of(PRICKLY), List.of());
        Calamity.strike(user, v, PRICKLY);
        helper.assertTrue(Stun.isStunned(v) && v.getDeltaMovement().x > 0.2, "they didn't stumble into the cactus");
        reset(helper);
        helper.setBlock(side.below(), Blocks.WATER);
        v = villager(helper, middle);
        fits(helper, "by water", v, List.of(WATER_TRIP), List.of(CRAMP));
        Calamity.strike(user, v, WATER_TRIP);
        helper.assertTrue(v.hasEffect(ModEffects.CRAMP) && v.getDeltaMovement().x > 0.2, "they didn't trip into the water");
        reset(helper);
        helper.setBlock(side.below(), Blocks.LAVA);
        v = villager(helper, middle);
        fits(helper, "by lava", v, List.of(LAVA_TRIP), List.of());
        Calamity.strike(user, v, LAVA_TRIP);
        helper.assertTrue(Stun.isStunned(v) && v.getDeltaMovement().x > 0.2, "they didn't stumble toward the lava");
        reset(helper);
        helper.setBlock(side, Blocks.CAMPFIRE);
        v = villager(helper, middle);
        fits(helper, "by a campfire", v, List.of(SPARK), List.of());
        Calamity.strike(user, v, SPARK);
        helper.assertTrue(v.getRemainingFireTicks() > 0, "the spark didn't set them alight");

        // rails, a door, glass
        reset(helper);
        helper.setBlock(new BlockPos(4, 1, 4), Blocks.RAIL);
        v = villager(helper, middle);
        fits(helper, "by rails", v, List.of(MINECART), List.of());
        Calamity.strike(user, v, MINECART);
        helper.assertTrue(dropped(helper, "a minecart").getKind() == CalamityObject.MINECART, "what came isn't a minecart");
        reset(helper);
        helper.setBlock(side, Blocks.OAK_DOOR.defaultBlockState().setValue(DoorBlock.HALF, DoubleBlockHalf.LOWER));
        helper.setBlock(side.above(), Blocks.OAK_DOOR.defaultBlockState().setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER));
        v = villager(helper, middle);
        fits(helper, "by a door", v, List.of(DOOR), List.of());
        health = v.getHealth();
        Calamity.strike(user, v, DOOR);
        helper.assertTrue(helper.getBlockState(side).getValue(DoorBlock.OPEN), "the door didn't swing");
        assertHealth(helper, "a door", v, health - light());
        reset(helper);
        helper.setBlock(side, Blocks.GLASS);
        v = villager(helper, middle);
        fits(helper, "by glass", v, List.of(GLASS), List.of());
        Calamity.strike(user, v, GLASS);
        helper.assertTrue(Bleeding.stacks(v) == 1, "the glass didn't cut them");

        // a horse, bees, a boat
        reset(helper);
        helper.spawnWithNoFreeWill(EntityType.HORSE, new Vec3(0.8, 1, 0.8));
        Bee bee = helper.spawnWithNoFreeWill(EntityType.BEE, new Vec3(4.5, 3, 4.5));
        Boat boat = helper.spawn(EntityType.BOAT, middle);
        v = villager(helper, middle);
        helper.assertTrue(v.startRiding(boat, true), "the villager didn't get in the boat");
        fits(helper, "by a horse and bees, in a boat", v, List.of(KICK, BEES, THROWN_OFF), List.of());
        Calamity.strike(user, v, BEES);
        helper.assertTrue(bee.getTarget() == v, "the bee didn't turn on them");
        Calamity.strike(user, v, THROWN_OFF);
        helper.assertFalse(v.isPassenger(), "they weren't thrown out of the boat");

        // who they are
        reset(helper);
        Skeleton skeleton = helper.spawnWithNoFreeWill(EntityType.SKELETON, middle);
        skeleton.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.BOW));
        skeleton.setOnGround(true);
        fits(helper, "a skeleton with a bow", skeleton, List.of(BACKFIRE), List.of(CREEPER, DROP_ITEM));
        Calamity.strike(user, skeleton, BACKFIRE);
        assertHealth(helper, "a backfire", skeleton, skeleton.getMaxHealth() - medium());
        reset(helper);
        Creeper creeper = helper.spawnWithNoFreeWill(EntityType.CREEPER, middle);
        fits(helper, "a creeper", creeper, List.of(CREEPER), List.of(BACKFIRE));
        Calamity.strike(user, creeper, CREEPER);
        helper.assertTrue(Stun.isStunned(creeper), "the creeper didn't trip");
        reset(helper);
        EnderMan enderman = helper.spawnWithNoFreeWill(EntityType.ENDERMAN, middle);
        try {
            fits(helper, "an enderman", enderman, List.of(DROP_OF_WATER), List.of());
            Calamity.strike(user, enderman, DROP_OF_WATER);
            assertHealth(helper, "a drop of water", enderman, enderman.getMaxHealth() - medium());
        } finally {
            enderman.discard(); // it may have teleported away
        }
        reset(helper);
        Phantom phantom = helper.spawnWithNoFreeWill(EntityType.PHANTOM, new Vec3(2.5, 5, 2.5));
        phantom.setOnGround(false);
        fits(helper, "a phantom in the air", phantom, List.of(GUST), List.of(TRIP));
        Calamity.strike(user, phantom, GUST);
        assertHealth(helper, "a gust", phantom, phantom.getMaxHealth() - heavy());
        helper.assertTrue(phantom.getDeltaMovement().y < -1, "the gust didn't dash it down");
        reset(helper);
        Spider spider = helper.spawnWithNoFreeWill(EntityType.SPIDER, middle);
        spider.setClimbing(true);
        fits(helper, "a climbing spider", spider, List.of(LOST_GRIP), List.of());
        Calamity.strike(user, spider, LOST_GRIP);
        helper.assertTrue(Stun.isStunned(spider), "the spider didn't lose its grip");

        // what a player carries
        reset(helper);
        ServerPlayer chaser = survivor(helper, middle, 0f, 0f);
        chaser.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.BREAD, 3));
        chaser.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
        chaser.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.ELYTRA));
        chaser.startFallFlying();
        chaser.startUsingItem(InteractionHand.MAIN_HAND);
        fits(helper, "a player eating, gliding, in a helmet", chaser, List.of(DROP_ITEM, ARMOR_STRAP, WING_TEAR, CHOKE),
                List.of(BACKFIRE, CREEPER));
        Calamity.strike(user, chaser, CHOKE);
        helper.assertTrue(!chaser.isUsingItem() && chaser.getMainHandItem().getCount() == 2, "choking didn't waste a bite");
        Calamity.strike(user, chaser, ARMOR_STRAP);
        ItemStack helmet = chaser.getItemBySlot(EquipmentSlot.HEAD);
        helper.assertTrue(helmet.getDamageValue() == helmet.getMaxDamage() / 4, "the helmet wore down to " + helmet.getDamageValue());
        Calamity.strike(user, chaser, WING_TEAR);
        ItemStack wings = chaser.getItemBySlot(EquipmentSlot.CHEST);
        helper.assertTrue(!chaser.isFallFlying() && wings.getDamageValue() == wings.getMaxDamage() / 5, "the wings didn't tear");
        Calamity.strike(user, chaser, DROP_ITEM);
        helper.assertTrue(chaser.getMainHandItem().isEmpty(), "they didn't drop what they held");
        helper.assertTrue(!helper.getLevel().getEntitiesOfClass(ItemEntity.class, helper.getBounds().inflate(3),
                item -> item.getItem().is(Items.BREAD)).isEmpty(), "what they dropped isn't on the ground");
        remove(helper, chaser);

        // the End's edge, over the void (between the main island and the outer ones)
        ServerLevel end = helper.getLevel().getServer().getLevel(Level.END);
        if (end != null) {
            BlockPos stone = new BlockPos(500, 100, 500);
            end.setBlockAndUpdate(stone, Blocks.END_STONE.defaultBlockState());
            Villager far = EntityType.VILLAGER.create(end);
            far.setNoAi(true);
            far.moveTo(500.5, 101, 500.5, 0f, 0f);
            far.setOnGround(true);
            end.addFreshEntity(far);
            try {
                fits(helper, "at the End's edge", far, List.of(VOID_EDGE), List.of(LEDGE));
                Calamity.strike(user, far, VOID_EDGE);
                helper.assertTrue(Stun.isStunned(far), "they didn't stumble at the void's edge");
            } finally {
                far.discard();
                end.setBlockAndUpdate(stone, Blocks.AIR.defaultBlockState());
            }
        }
        reset(helper);
        remove(helper, user);
        helper.succeed();
    }

    /** An anvil falls on the chaser out of the open sky, hurts them, and leaves nothing: no block, no entity. */
    @GameTest(template = "empty_5x10x5", batch = BATCH, skyAccess = true, timeoutTicks = 60)
    public static void anAnvilFallsAndLeavesNothing(GameTestHelper helper) {
        floor(helper);
        ServerPlayer user = user(helper, new Vec3(0.5, 1, 0.5));
        Villager villager = helper.spawnWithNoFreeWill(EntityType.VILLAGER, new Vec3(2.5, 1, 2.5));
        helper.runAfterDelay(2, () -> {
            helper.assertTrue(ANVIL.fits(Surroundings.of(villager)), "no anvil can fall under the open sky");
            Calamity.strike(user, villager, ANVIL);
            helper.assertTrue(objects(helper).size() == 1, "no anvil fell");
        });
        helper.runAfterDelay(40, () -> {
            assertHealth(helper, "the anvil", villager, villager.getMaxHealth() - heavy());
            helper.assertTrue(objects(helper).isEmpty(), "the anvil is still there");
            for (BlockPos pos : BlockPos.betweenClosed(0, 0, 0, 4, 9, 4)) {
                helper.assertFalse(helper.getBlockState(pos).getBlock() instanceof AnvilBlock, "an anvil was left at " + pos);
            }
            remove(helper, user);
            helper.succeed();
        });
    }

    /** Snow slides onto the chaser: a little hurt, frozen through. */
    @GameTest(template = "empty_5x10x5", batch = BATCH, skyAccess = true, timeoutTicks = 60)
    public static void snowFreezesTheChaser(GameTestHelper helper) {
        floor(helper);
        ServerPlayer user = user(helper, new Vec3(0.5, 1, 0.5));
        Villager villager = helper.spawnWithNoFreeWill(EntityType.VILLAGER, new Vec3(2.5, 1, 2.5));
        helper.runAfterDelay(2, () -> Calamity.strike(user, villager, SNOW));
        helper.runAfterDelay(30, () -> {
            assertHealth(helper, "the snow", villager, villager.getMaxHealth() - light());
            helper.assertTrue(villager.isFullyFrozen(), "the snow didn't freeze them: " + villager.getTicksFrozen());
            helper.assertTrue(objects(helper).isEmpty(), "the snow is still there");
            remove(helper, user);
            helper.succeed();
        });
    }

    /** A runaway minecart comes off the rails into the chaser and breaks apart. */
    @GameTest(template = "empty_5x10x5", batch = BATCH, timeoutTicks = 60)
    public static void aMinecartRunsIntoTheChaser(GameTestHelper helper) {
        floor(helper);
        helper.setBlock(new BlockPos(0, 1, 0), Blocks.RAIL);
        ServerPlayer user = user(helper, new Vec3(4.5, 1, 0.5));
        Villager villager = helper.spawnWithNoFreeWill(EntityType.VILLAGER, new Vec3(3.5, 1, 3.5));
        helper.runAfterDelay(2, () -> {
            helper.assertTrue(MINECART.fits(Surroundings.of(villager)), "no minecart by the rails");
            Calamity.strike(user, villager, MINECART);
        });
        helper.runAfterDelay(25, () -> {
            assertHealth(helper, "the minecart", villager, villager.getMaxHealth() - heavy());
            helper.assertTrue(objects(helper).isEmpty(), "the minecart is still there");
            helper.assertBlockPresent(Blocks.RAIL, new BlockPos(0, 1, 0));
            remove(helper, user);
            helper.succeed();
        });
    }

    /**
     * A bolt of bad luck only looks like lightning: it still hurts the chaser, but the lightning rod it strikes isn't
     * powered and the oxidized copper under the rod isn't scraped back to bare copper.
     */
    @GameTest(template = "empty_5x10x5", batch = BATCH, timeoutTicks = 40)
    public static void lightningChangesNothing(GameTestHelper helper) {
        floor(helper);
        BlockPos copper = new BlockPos(2, 1, 2);
        BlockPos rod = copper.above();
        helper.setBlock(copper, Blocks.OXIDIZED_COPPER);
        helper.setBlock(rod, Blocks.LIGHTNING_ROD);
        ServerPlayer user = user(helper, new Vec3(0.5, 1, 0.5));
        Villager villager = helper.spawnWithNoFreeWill(EntityType.VILLAGER, new Vec3(2.5, 3, 2.5));
        villager.setNoGravity(true); // on the rod's tip, so the bolt strikes the rod
        helper.runAfterDelay(2, () -> {
            Calamity.strike(user, villager, LIGHTNING);
            assertHealth(helper, "the lightning", villager, villager.getMaxHealth() - heavy()); // before its fire burns
        });
        helper.runAfterDelay(6, () -> { // a rod stays powered 8 ticks after a strike
            helper.assertFalse(helper.getBlockState(rod).getValue(LightningRodBlock.POWERED), "the bolt powered the rod");
            helper.assertBlockPresent(Blocks.OXIDIZED_COPPER, copper);
        });
        helper.runAfterDelay(20, () -> {
            helper.assertBlockPresent(Blocks.OXIDIZED_COPPER, copper);
            remove(helper, user);
            helper.succeed();
        });
    }

    /** A door slams into the chaser, then swings back the way it was. */
    @GameTest(template = "empty_5x10x5", batch = BATCH, timeoutTicks = 60)
    public static void aDoorSlamsAndSwingsBack(GameTestHelper helper) {
        floor(helper);
        BlockPos door = new BlockPos(3, 1, 2);
        helper.setBlock(door, Blocks.OAK_DOOR.defaultBlockState().setValue(DoorBlock.HALF, DoubleBlockHalf.LOWER));
        helper.setBlock(door.above(), Blocks.OAK_DOOR.defaultBlockState().setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER));
        ServerPlayer user = user(helper, new Vec3(0.5, 1, 0.5));
        Villager villager = helper.spawnWithNoFreeWill(EntityType.VILLAGER, new Vec3(2.0, 1, 2.5));
        helper.runAfterDelay(2, () -> {
            helper.assertTrue(DOOR.fits(Surroundings.of(villager)), "no door by the door");
            Calamity.strike(user, villager, DOOR);
            helper.assertTrue(helper.getBlockState(door).getValue(DoorBlock.OPEN), "the door didn't slam open");
            assertHealth(helper, "the door", villager, villager.getMaxHealth() - light());
        });
        helper.runAfterDelay(25, () -> {
            helper.assertFalse(helper.getBlockState(door).getValue(DoorBlock.OPEN), "the door didn't swing back");
            remove(helper, user);
            helper.succeed();
        });
    }

    /** A spooked horse lunges and kicks the chaser a moment later. */
    @GameTest(template = "empty_5x10x5", batch = BATCH, timeoutTicks = 60)
    public static void aHorseKicksTheChaser(GameTestHelper helper) {
        floor(helper);
        ServerPlayer user = user(helper, new Vec3(4.5, 1, 0.5));
        Horse horse = helper.spawnWithNoFreeWill(EntityType.HORSE, new Vec3(1.0, 1, 1.0));
        Villager villager = helper.spawnWithNoFreeWill(EntityType.VILLAGER, new Vec3(3.5, 1, 3.5));
        helper.runAfterDelay(2, () -> {
            helper.assertTrue(KICK.fits(Surroundings.of(villager)), "no kick by a horse");
            Calamity.strike(user, villager, KICK);
            assertHealth(helper, "a kick before it landed", villager, villager.getMaxHealth());
        });
        helper.runAfterDelay(20, () -> {
            assertHealth(helper, "the kick", villager, villager.getMaxHealth() - medium());
            helper.assertTrue(horse.isAlive(), "the horse is gone");
            remove(helper, user);
            helper.succeed();
        });
    }

    /** A creeper trips on its own fuse: it goes off (and is gone) and no block breaks. */
    @GameTest(template = "empty_3x3x3", batch = BATCH, timeoutTicks = 40)
    public static void aCreeperGoesOffAndBreaksNothing(GameTestHelper helper) {
        BlockPos glass = new BlockPos(0, 0, 0);
        helper.setBlock(glass, Blocks.GLASS);
        ServerPlayer user = user(helper, new Vec3(1.5, 1, 0.5));
        Creeper creeper = helper.spawnWithNoFreeWill(EntityType.CREEPER, new Vec3(1.5, 1, 2.5));
        helper.runAfterDelay(2, () -> Calamity.strike(user, creeper, CREEPER));
        helper.runAfterDelay(20, () -> {
            helper.assertTrue(creeper.isRemoved(), "the creeper didn't go off");
            helper.assertBlockPresent(Blocks.GLASS, glass);
            remove(helper, user);
            helper.succeed();
        });
    }

    /** A cramp in the water: the air runs out several times as fast. */
    @GameTest(template = "empty_3x3x3", batch = BATCH, timeoutTicks = 60)
    public static void aCrampDrownsFaster(GameTestHelper helper) {
        for (BlockPos pos : BlockPos.betweenClosed(0, 0, 0, 2, 2, 2)) {
            helper.setBlock(pos, Blocks.WATER);
        }
        ServerPlayer user = user(helper, new Vec3(1.5, 2.5, 0.5));
        Villager villager = helper.spawnWithNoFreeWill(EntityType.VILLAGER, new Vec3(1.5, 0, 1.5));
        int[] air = {0};
        helper.runAfterDelay(3, () -> {
            helper.assertTrue(CRAMP.fits(Surroundings.of(villager)), "no cramp in the water");
            Calamity.strike(user, villager, CRAMP);
            helper.assertTrue(villager.hasEffect(ModEffects.CRAMP), "no cramp");
            air[0] = villager.getAirSupply();
        });
        helper.runAfterDelay(23, () -> {
            int lost = air[0] - villager.getAirSupply();
            helper.assertTrue(lost >= 20 * 3, "cramped, it lost " + lost + " air in 20 ticks (20 without)");
            remove(helper, user);
            helper.succeed();
        });
    }
}
