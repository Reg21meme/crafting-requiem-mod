package com.reg21meme.jojo.stand.madeinheaven;

import com.reg21meme.jojo.CraftingRequiem;
import com.reg21meme.jojo.ModColors;
import com.reg21meme.jojo.config.ModCommonConfig;
import com.reg21meme.jojo.effect.Bleeding;
import com.reg21meme.jojo.entity.StandEntity;
import com.reg21meme.jojo.entity.ThrownKnife;
import com.reg21meme.jojo.network.RacingClockPayload;
import com.reg21meme.jojo.network.UniverseResetCracksPayload;
import com.reg21meme.jojo.network.UniverseResetFieldPayload;
import com.reg21meme.jojo.network.UniverseResetFlashPayload;
import com.reg21meme.jojo.registry.ModDamageTypes;
import com.reg21meme.jojo.registry.ModSounds;
import com.reg21meme.jojo.stand.AbilityInput;
import com.reg21meme.jojo.stand.AbilitySlot;
import com.reg21meme.jojo.stand.StandAbilities;
import com.reg21meme.jojo.stand.StandAbility;
import com.reg21meme.jojo.stand.StandManager;
import com.reg21meme.jojo.stand.StandSounds;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.CombatRules;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.storage.ServerLevelData;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.NeoForgeMod;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.joml.Vector3f;

/**
 * Made in Heaven's Universe Reset (V, its ultimate), the draft agreed with the user ("Zero Hour"):
 *
 * <ul>
 *   <li><b>Time races for the whole world.</b> For {@code universeResetDurationTicks} (12 s) the real time of day speeds
 *       up from normal to {@code universeResetTimeSpeed} (a day every half second by the end; NeoForge's day speed,
 *       which every client follows; with the daylight cycle off it moves the clock itself), so about 12 days go by. At the reset it is sunrise of a new day, and every player
 *       sees a white flash. The time race itself hurts no one.</li>
 *   <li><b>Everyone else nearly freezes</b> within {@code universeResetRadius} of the user, wherever the user goes (so
 *       they can bring it to someone): mobs and players run at {@code universeResetSlowRate} (10%: walking, flying,
 *       swimming, jumping, falling, attack speed and mining as attribute modifiers, {@link #SLOW_ID}; a mob thinks
 *       every 10th tick, {@code MobMixin}), projectiles crawl (on the clients too, which are told where,
 *       {@link UniverseResetFieldPayload}), and players there can't use Stand abilities or their Stand's basic attack.
 *       <b>None of them can attack</b> (the user's ask): their swings, their Stands, their mobs' bites and the projectiles
 *       they shot do nothing while they are slowed.</li>
 *   <li><b>The user</b> runs at {@code universeResetSpeedBonus} (7.5x, like Accelerated World), their whole kit
 *       working.</li>
 *   <li><b>Stored hits:</b> whatever the user hits (with their Stand, its knives, the rush, their own fist) takes
 *       nothing yet: the damage (and the knives' bleed stacks) is stored per target, and at the reset it all lands at
 *       once as one hit with a burst. Armor counts (the user's pick, for now). <b>Only players have a cap</b> (the
 *       user's ask): on what is left after armor, at most {@code universeResetMaxDamage} (10 hearts) taken per player,
 *       absorption hearts included; a mob takes all of it. Block, Epitaph and a hurt cooldown don't count. The user
 *       sees cracks spread over each target ({@link UniverseResetCracksPayload}), fully cracked at a player's cap, or
 *       when it will kill a mob.</li>
 *   <li>At the reset every other Stand user within the radius gets all their abilities on full cooldown.</li>
 * </ul>
 * A toggle that blocks nothing. V again resets at once (everything above happens then); G (or the Stand given or
 * cleared), death, a dimension change or a respawn cancel it: no reset, the stored hits are lost, and the day stays
 * where the race left it. Logout drops it. The cooldown ({@code universeResetCooldownTicks}) starts when it ends.
 */
@EventBusSubscriber(modid = CraftingRequiem.MODID)
public final class UniverseReset {
    public static final AbilitySlot SLOT = AbilitySlot.ULTIMATE;
    /** The modifier (on each of {@link #SLOWED_ATTRIBUTES}) that slows everyone else near the user. */
    public static final ResourceLocation SLOW_ID = CraftingRequiem.id("universe_reset_slow");
    private static final List<Holder<Attribute>> SLOWED_ATTRIBUTES = List.of(Attributes.MOVEMENT_SPEED,
            Attributes.FLYING_SPEED, Attributes.JUMP_STRENGTH, Attributes.GRAVITY, Attributes.ATTACK_SPEED,
            Attributes.BLOCK_BREAK_SPEED, NeoForgeMod.SWIM_SPEED);
    private static final long DAY = Level.TICKS_PER_DAY;
    /**
     * How long the sounds as it starts play (the line, 6.83 s, over reset_start's 2.5 s): the user's other lines wait
     * that out (the user's ask: no Z line over V's). {@code SoundGameTest} checks it against the files.
     */
    public static final int START_LINE_TICKS = 137;
    /** How long the sounds at the reset play (the line, 2.48 s; the reset's 2.31 s and the shatter's 1.92 s under it). */
    public static final int END_LINE_TICKS = 50;

    private static final DustParticleOptions MARK = new DustParticleOptions(rgb(ModColors.UNIVERSE_RESET_MARK), 0.7f);
    private static final DustParticleOptions BURST = new DustParticleOptions(rgb(ModColors.UNIVERSE_RESET_BURST), 1.6f);

    /** The users with it on, by UUID. Server thread only. */
    private static final Map<UUID, Session> ACTIVE = new LinkedHashMap<>();
    /** Everyone it slows now, and how fast their time runs (the slowest, if two users' reach them). Server thread only. */
    private static final Map<LivingEntity, Double> SLOWED = new IdentityHashMap<>();
    /** The world's day speed before the first reset raced it; NaN while nothing races. */
    private static float dayTimePerTickBefore = Float.NaN;

    /** Where projectiles crawl, by the user's entity id: the server's own, and what the server told this client. */
    private static final Map<Integer, Field> SERVER_FIELDS = new HashMap<>();
    private static final Map<Integer, Field> CLIENT_FIELDS = new HashMap<>();
    /** The projectiles crawling through this tick (from {@link EntityTickEvent.Pre} to its Post), per side. */
    private static final Map<Entity, Crawl> SERVER_CRAWLING = new IdentityHashMap<>();
    private static final Map<Entity, Crawl> CLIENT_CRAWLING = new IdentityHashMap<>();

    private static final class Session {
        final int userId;
        final long startedAt;
        final int duration;
        final double radius;
        final double rate;
        /** What each target has coming at the reset, by UUID, in the order they were first hit. */
        final Map<UUID, Stored> stored = new LinkedHashMap<>();

        Session(int userId, long startedAt, int duration, double radius, double rate) {
            this.userId = userId;
            this.startedAt = startedAt;
            this.duration = duration;
            this.radius = radius;
            this.rate = rate;
        }
    }

    private static final class Stored {
        final int entityId;
        float damage;
        int knifeStacks;
        /** The share of the cap last sent to the user's cracks (-1: none yet). */
        float shownShare = -1f;

        Stored(int entityId) {
            this.entityId = entityId;
        }
    }

    /** How often the cracks are worked out again (armor put on or taken off changes them). */
    private static final int CRACK_REFRESH_TICKS = 10;

    private record Field(double radius, double rate) {}

    private record Crawl(Vec3 velocity, Vec3 position, double rate) {}

    /** On until it runs out; V again resets at once, G cancels; blocks nothing and attacks don't end it. */
    public static final StandAbility.Toggle TOGGLE = new StandAbility.Toggle() {
        @Override
        public boolean isActive(ServerPlayer player) {
            return UniverseReset.isActive(player);
        }

        @Override
        public void stop(ServerPlayer player) {
            cancel(player);
        }

        @Override
        public void stopWithKey(ServerPlayer player) {
            Session session = ACTIVE.get(player.getUUID());
            if (session != null) {
                reset(player, session);
            }
        }

        @Override
        public boolean refuses(AbilitySlot slot) {
            return slot == AcceleratedWorld.SLOT; // the two never run together
        }

        @Override
        public boolean blocksOthers() {
            return false;
        }

        @Override
        public boolean attackStopsIt() {
            return false;
        }
    };

    private UniverseReset() {}

    /** The ability's action: time races, everyone near the user nearly freezes, and their hits are stored. */
    public static boolean use(ServerPlayer player, StandEntity stand, AbilityInput input) {
        Session session = new Session(player.getId(), player.level().getGameTime(),
                ModCommonConfig.UNIVERSE_RESET_DURATION.get(), ModCommonConfig.UNIVERSE_RESET_RADIUS.get(),
                ModCommonConfig.UNIVERSE_RESET_SLOW_RATE.get());
        ACTIVE.put(player.getUUID(), session);
        SERVER_FIELDS.put(session.userId, new Field(session.radius, session.rate));
        sendToAll(player.server, new UniverseResetFieldPayload(session.userId, (float) session.radius, (float) session.rate));
        send(player, RacingClockPayload.starting(session.duration, true)); // the racing clock, its glass cracking
        // the user's line over the effect; nothing else of theirs plays over them (a line still going is cut)
        StandSounds.playWithTheFloor(player, START_LINE_TICKS, ModSounds.MADE_IN_HEAVEN_RESET_START,
                ModSounds.MADE_IN_HEAVEN_RESET_VOICE);
        return true;
    }

    public static boolean isActive(ServerPlayer player) {
        return ACTIVE.containsKey(player.getUUID());
    }

    /** Whether someone's Universe Reset has this mob or player nearly frozen (server side). */
    public static boolean isSlowed(LivingEntity entity) {
        return !SLOWED.isEmpty() && SLOWED.containsKey(entity);
    }

    /** The damage stored for {@code target} so far by the user's Universe Reset (0 for none). */
    public static float storedDamage(ServerPlayer user, Entity target) {
        Session session = ACTIVE.get(user.getUUID());
        Stored stored = session == null ? null : session.stored.get(target.getUUID());
        return stored == null ? 0f : stored.damage;
    }

    /**
     * How cracked {@code target} is for the user (0..1; 0 for none): what its stored hits will take at the reset, after
     * its armor, as a share of a player's cap, or of a mob's health (absorption too), so a fully cracked mob dies.
     */
    public static float crackShare(ServerPlayer user, LivingEntity target) {
        return crackShare(user, target, storedDamage(user, target));
    }

    private static float crackShare(ServerPlayer user, LivingEntity target, float stored) {
        if (stored <= 0f) {
            return 0f;
        }
        float most = target instanceof Player ? ModCommonConfig.UNIVERSE_RESET_MAX_DAMAGE.get().floatValue()
                : target.getHealth() + target.getAbsorptionAmount();
        return most <= 0f ? 1f : Math.min(1f, afterArmor(user, target, stored) / most);
    }

    /**
     * What {@code damage} of the reset's type would come to on {@code target} now, after its armor, Resistance and
     * Protection, the way {@code LivingEntity.actuallyHurt} works it out (without wearing the armor down).
     */
    private static float afterArmor(ServerPlayer user, LivingEntity target, float damage) {
        DamageSource source = resetDamage(user);
        float left = CombatRules.getDamageAfterAbsorb(target, damage, source, target.getArmorValue(),
                (float) target.getAttributeValue(Attributes.ARMOR_TOUGHNESS));
        MobEffectInstance resistance = target.getEffect(MobEffects.DAMAGE_RESISTANCE);
        if (resistance != null) {
            left = Math.max(left * (25 - (resistance.getAmplifier() + 1) * 5) / 25f, 0f);
        }
        if (target.level() instanceof ServerLevel level) {
            float protection = EnchantmentHelper.getDamageProtection(level, target, source);
            if (protection > 0f) {
                left = CombatRules.getDamageAfterMagicAbsorb(left, protection);
            }
        }
        return left;
    }

    private static DamageSource resetDamage(ServerPlayer user) {
        return user.damageSources().source(ModDamageTypes.MADE_IN_HEAVEN_UNIVERSE_RESET, user);
    }

    /**
     * Whether a slowed mob skips this tick's thinking ({@code MobMixin}, at the head of {@code Mob.serverAiStep}): at
     * a rate of 0.1 it thinks every 10th tick (goals, targets, path, looking, attack timers).
     */
    public static boolean skipsAiStep(Mob mob) {
        if (SLOWED.isEmpty()) {
            return false;
        }
        Double rate = SLOWED.get(mob);
        if (rate == null) {
            return false;
        }
        int every = Math.max(1, (int) Math.round(1 / rate));
        return Math.floorMod(mob.tickCount + mob.getId(), every) != 0;
    }

    // ------------------------------------------------------------------ the end

    /** The reset (its time ran out, or V again): the stored hits land, a new day dawns, everyone sees the flash. */
    private static void reset(ServerPlayer user, Session session) {
        end(user, RacingClockPayload.SHATTER); // the racing clock shatters
        StandSounds.playTo(user, ModSounds.MADE_IN_HEAVEN_CLOCK_SHATTER.next(user.getRandom())); // its user only
        MinecraftServer server = user.server;
        session.stored.forEach((id, stored) -> {
            if (find(server, id) instanceof LivingEntity target && target.isAlive()) {
                land(user, target, stored);
            }
        });

        ServerLevel overworld = server.overworld(); // every dimension keeps the overworld's time
        overworld.setDayTime((Math.floorDiv(overworld.getDayTime(), DAY) + 1) * DAY); // sunrise of a new day
        server.forceTimeSynchronization();
        RacingWeather.clearSkies(server); // always a clear one (the user's ask): no rain, snow or thunder
        sendToAll(server, UniverseResetFlashPayload.INSTANCE);
        SoundEvent resetSound = ModSounds.MADE_IN_HEAVEN_RESET.next(user.getRandom());
        server.getPlayerList().getPlayers().forEach(player -> StandSounds.playTo(player, resetSound)); // like the flash
        // the user's line as the white comes: it cuts the start's if that's still going (V again), and nothing else of
        // theirs plays over it
        StandSounds.playWithTheFloor(user, END_LINE_TICKS, ModSounds.MADE_IN_HEAVEN_RESET_END_VOICE);

        double radius = session.radius;
        for (ServerPlayer other : user.serverLevel().players()) {
            if (other != user && other.distanceToSqr(user) <= radius * radius && StandManager.getStand(other).isPresent()) {
                putEverythingOnCooldown(other);
            }
        }
    }

    /** Cancelled (G, death, a dimension change, a respawn): no reset, the stored hits are lost. */
    private static void cancel(ServerPlayer user) {
        end(user, RacingClockPayload.OVER); // the cracked clock just fades
    }

    private static void end(ServerPlayer user, RacingClockPayload clock) {
        Session session = ACTIVE.remove(user.getUUID());
        if (session == null) {
            return;
        }
        SERVER_FIELDS.remove(session.userId);
        sendToAll(user.server, UniverseResetFieldPayload.over(session.userId));
        send(user, UniverseResetCracksPayload.CLEAR);
        send(user, clock);
        StandAbilities.startCooldown(user, SLOT);
    }

    /**
     * One hit for everything stored (armor counts; {@link #capAfterArmor} keeps what a player takes to the cap), the knives'
     * bleed stacks, and a burst.
     */
    private static void land(ServerPlayer user, LivingEntity target, Stored stored) {
        if (stored.damage > 0f) {
            target.hurt(resetDamage(user), stored.damage);
        }
        int bleedTicks = ModCommonConfig.KNIFE_BLEED_DURATION.get();
        if (target.isAlive() && bleedTicks > 0) {
            for (int i = 0; i < stored.knifeStacks; i++) {
                Bleeding.addStack(target, user, bleedTicks, ModDamageTypes.KNIFE_BLEEDING);
            }
        }
        if (target.level() instanceof ServerLevel level) {
            Vec3 at = target.getBoundingBox().getCenter();
            double spread = target.getBbWidth() * 0.5;
            level.sendParticles(BURST, at.x, at.y, at.z, 40, spread, target.getBbHeight() * 0.4, spread, 0.0);
            level.sendParticles(ParticleTypes.END_ROD, at.x, at.y, at.z, 24, 0.1, 0.1, 0.1, 0.3);
            level.sendParticles(ParticleTypes.CRIT, at.x, at.y, at.z, 24, 0.2, 0.2, 0.2, 0.9);
            level.sendParticles(ParticleTypes.FLASH, at.x, at.y, at.z, 1, 0.0, 0.0, 0.0, 0.0);
        }
    }

    /** Every ability of the player's Stand on its whole cooldown, from now (unless cooldowns are off). */
    private static void putEverythingOnCooldown(ServerPlayer player) {
        StandManager.getStand(player).ifPresent(type -> {
            type.abilities().forEach((slot, ability) ->
                    StandAbilities.setCooldown(player, slot, ability.cooldownTicks().getAsInt()));
            if (ModCommonConfig.ABILITY_COOLDOWNS.get() && !type.abilities().isEmpty()) {
                player.displayClientMessage(Component.translatable("message.craftingrequiem.universe_reset_cooldowns"), true);
            }
        });
    }

    @Nullable
    private static Entity find(MinecraftServer server, UUID id) {
        for (ServerLevel level : server.getAllLevels()) {
            Entity entity = level.getEntity(id);
            if (entity != null) {
                return entity;
            }
        }
        return null;
    }

    // ------------------------------------------------------------------ every tick

    @SubscribeEvent
    static void onServerTick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        SERVER_CRAWLING.clear(); // every Pre has had its Post by now
        float dayTimePerTick = 0f;
        Map<LivingEntity, Double> slowedNow = new IdentityHashMap<>();
        double topSpeed = ModCommonConfig.UNIVERSE_RESET_TIME_SPEED.get();
        for (UUID id : List.copyOf(ACTIVE.keySet())) {
            ServerPlayer user = server.getPlayerList().getPlayer(id);
            Session session = ACTIVE.get(id);
            if (user == null) {
                ACTIVE.remove(id); // left (logout drops it without a cooldown, like Accelerated World)
                SERVER_FIELDS.remove(session.userId);
                continue;
            }
            long ran = user.level().getGameTime() - session.startedAt;
            if (ran >= session.duration) {
                reset(user, session);
                continue;
            }
            // the racing clock on the user's screen cracks a stage further (RacingClock): the glass cracking, them only
            if (RacingClockPayload.crackStage((float) ran / session.duration)
                    > RacingClockPayload.crackStage((float) (ran - 1) / session.duration)) {
                StandSounds.playTo(user, ModSounds.MADE_IN_HEAVEN_CLOCK_CRACK.next(user.getRandom()));
            }
            if (ran % CRACK_REFRESH_TICKS == 0) {
                session.stored.forEach((targetId, stored) -> showCracks(user, server, targetId, stored));
            }
            // from normal to the top speed over the whole of it, so time keeps speeding up to the reset
            double share = Math.min(1.0, (ran + 1.0) / session.duration);
            dayTimePerTick = Math.max(dayTimePerTick, (float) Math.round(1 + (topSpeed - 1) * share));
            double radiusSqr = session.radius * session.radius;
            for (LivingEntity entity : user.serverLevel().getEntitiesOfClass(LivingEntity.class,
                    user.getBoundingBox().inflate(session.radius),
                    entity -> entity.distanceToSqr(user) <= radiusSqr && slows(user, entity))) {
                slowedNow.merge(entity, session.rate, Math::min);
            }
        }
        updateSlowed(slowedNow);
        race(server, dayTimePerTick);
    }

    /** Mobs and players other than the user (and other users), and not what the user rides or carries. */
    private static boolean slows(ServerPlayer user, LivingEntity entity) {
        return (entity instanceof Mob || entity instanceof Player) && entity != user && entity.isAlive()
                && !entity.isSpectator() && !ACTIVE.containsKey(entity.getUUID())
                && entity.getRootVehicle() != user.getRootVehicle();
    }

    private static void updateSlowed(Map<LivingEntity, Double> slowedNow) {
        for (Iterator<Map.Entry<LivingEntity, Double>> it = SLOWED.entrySet().iterator(); it.hasNext(); ) {
            LivingEntity entity = it.next().getKey();
            if (!slowedNow.containsKey(entity)) {
                setSlow(entity, 1.0); // out of reach, or it ended
                it.remove();
            }
        }
        slowedNow.forEach((entity, rate) -> {
            Double had = SLOWED.put(entity, rate);
            if (had == null || had.doubleValue() != rate) {
                setSlow(entity, rate);
            }
        });
    }

    /** Everything in {@link #SLOWED_ATTRIBUTES} at {@code rate} of itself (1 = back to normal). */
    private static void setSlow(LivingEntity entity, double rate) {
        for (Holder<Attribute> attribute : SLOWED_ATTRIBUTES) {
            AttributeInstance instance = entity.getAttribute(attribute);
            if (instance == null) {
                continue;
            }
            instance.removeModifier(SLOW_ID);
            if (rate < 1.0) {
                instance.addTransientModifier(new AttributeModifier(SLOW_ID, rate - 1.0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
            }
        }
    }

    /**
     * The world's day speed: {@code dayTimePerTick} while a reset runs (0 = none does), then back to what it was. With
     * the daylight cycle off the world's clock doesn't move at all, so the reset moves it on itself (the game rule is
     * left alone) and tells every client each tick. The weather races with it ({@link #raceWeather}).
     */
    private static void race(MinecraftServer server, float dayTimePerTick) {
        ServerLevel overworld = server.overworld();
        if (dayTimePerTick > 0f) {
            if (Float.isNaN(dayTimePerTickBefore)) {
                dayTimePerTickBefore = overworld.getDayTimePerTick();
            }
            overworld.setDayTimePerTick(dayTimePerTick); // synced to every client when it changes
            if (!overworld.getGameRules().getBoolean(GameRules.RULE_DAYLIGHT)) {
                overworld.setDayTime(overworld.getDayTime() + Math.round(dayTimePerTick));
                server.forceTimeSynchronization();
            }
            raceWeather(server, dayTimePerTick);
        } else if (!Float.isNaN(dayTimePerTickBefore)) {
            overworld.setDayTimePerTick(dayTimePerTickBefore); // -1: vanilla's one day tick per tick
            dayTimePerTickBefore = Float.NaN;
        }
    }

    /**
     * The weather races with the day (the user's ask: it comes and goes): its timers run {@code dayTimePerTick} ticks on
     * each tick (one of them vanilla's own, with the weather cycle on; with it off the reset runs them all, as it moves
     * a stopped clock), so rain, snow and thunder come and go as they would over those days, fading in and out faster
     * to keep up ({@link RacingWeather#hurryFade}).
     */
    private static void raceWeather(MinecraftServer server, float dayTimePerTick) {
        ServerLevel overworld = server.overworld(); // every dimension keeps the overworld's weather timers
        long ticks = Math.round(dayTimePerTick) - (overworld.getGameRules().getBoolean(GameRules.RULE_WEATHER_CYCLE) ? 1 : 0);
        if (ticks > 0) {
            ServerLevelData data = server.getWorldData().overworldData();
            RacingWeather weather = RacingWeather.of(data);
            weather.advance(overworld.getRandom(), ticks);
            weather.applyTo(data);
        }
        for (ServerLevel level : server.getAllLevels()) {
            RacingWeather.hurryFade(level, dayTimePerTick);
        }
    }

    // ------------------------------------------------------------------ stored hits

    /**
     * Before everything else (Epitaph, Block, Time Erase): whoever it slows can't hurt anything (their own hits, their
     * Stand's, their projectiles, a mob's bite), and the user's hits are stored, not dealt.
     */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    static void onIncomingDamage(LivingIncomingDamageEvent event) {
        if (ACTIVE.isEmpty()) {
            return;
        }
        DamageSource source = event.getSource();
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            return; // /kill, the void
        }
        if (source.getEntity() instanceof LivingEntity attacker && isSlowed(attacker)) {
            event.setCanceled(true);
            return;
        }
        if (!(source.getEntity() instanceof ServerPlayer user)) {
            return;
        }
        Session session = ACTIVE.get(user.getUUID());
        LivingEntity target = event.getEntity();
        if (session == null || target == user || event.getAmount() <= 0f) {
            return;
        }
        event.setCanceled(true);
        Stored stored = session.stored.computeIfAbsent(target.getUUID(), id -> new Stored(target.getId()));
        stored.damage += event.getAmount();
        if (source.is(ModDamageTypes.MADE_IN_HEAVEN_KNIFE)) {
            stored.knifeStacks++;
        }
        showCracks(user, target, stored);
        if (target.level() instanceof ServerLevel level) { // a small mark, so the user sees it counted
            Vec3 at = target.getBoundingBox().getCenter();
            level.sendParticles(MARK, at.x, at.y, at.z, 5, 0.2, 0.2, 0.2, 0.0);
            level.sendParticles(ParticleTypes.ENCHANTED_HIT, at.x, at.y, at.z, 4, 0.1, 0.1, 0.1, 0.3);
        }
    }

    /** A player it slows can't even swing at anything (no hit, push, sweep or worn-down weapon). */
    @SubscribeEvent
    static void onAttack(AttackEntityEvent event) {
        if (!SLOWED.isEmpty() && isSlowed(event.getEntity())) {
            event.setCanceled(true);
        }
    }

    /**
     * The stored hits' landing takes at most {@code universeResetMaxDamage} (10 hearts) from a player once armor,
     * Resistance and Protection have had their say: here, before absorption, so the cap counts every heart taken, gold
     * ones too. Mobs have no cap (the user's ask): they take all of it.
     */
    @SubscribeEvent
    static void capAfterArmor(LivingDamageEvent.Pre event) {
        if (event.getEntity() instanceof Player && event.getSource().is(ModDamageTypes.MADE_IN_HEAVEN_UNIVERSE_RESET)) {
            event.setNewDamage(Math.min(event.getNewDamage(), ModCommonConfig.UNIVERSE_RESET_MAX_DAMAGE.get().floatValue()));
        }
    }

    private static void showCracks(ServerPlayer user, MinecraftServer server, UUID targetId, Stored stored) {
        if (find(server, targetId) instanceof LivingEntity target && target.isAlive()) {
            showCracks(user, target, stored);
        }
    }

    /** Tells the user how cracked {@code target} is now, if that changed. */
    private static void showCracks(ServerPlayer user, LivingEntity target, Stored stored) {
        float share = crackShare(user, target, stored.damage);
        if (Math.abs(share - stored.shownShare) > 1.0e-3f) {
            stored.shownShare = share;
            send(user, new UniverseResetCracksPayload(stored.entityId, share));
        }
    }

    // ------------------------------------------------------------------ crawling projectiles (both sides)

    /** Called on the client by the payload's handler. */
    public static void onFieldPayload(UniverseResetFieldPayload payload) {
        if (payload.isOver()) {
            CLIENT_FIELDS.remove(payload.user());
        } else {
            CLIENT_FIELDS.put(payload.user(), new Field(payload.radius(), payload.rate()));
        }
    }

    /** Whether this client has been told a Universe Reset is on (in any dimension). */
    public static boolean runsOnClient() {
        return !CLIENT_FIELDS.isEmpty();
    }

    /** Whether {@code player} (on the client) runs a Universe Reset this client was told of or is within its reach. */
    public static boolean nearFieldOnClient(Entity player) {
        for (Map.Entry<Integer, Field> field : CLIENT_FIELDS.entrySet()) {
            if (field.getKey() == player.getId()) {
                return true;
            }
            Entity user = player.level().getEntity(field.getKey());
            double radius = field.getValue().radius();
            if (user != null && player.distanceToSqr(user) <= radius * radius) {
                return true;
            }
        }
        return false;
    }

    /** The client left its world: whatever it was told is over. */
    public static void clearClientFields() {
        CLIENT_FIELDS.clear();
        CLIENT_CRAWLING.clear();
    }

    /**
     * A projectile within reach (not the user's own) flies this tick at the field's rate: its velocity is scaled down
     * for its tick and put back after it ({@link #afterTick}), so between ticks, in packets and once it leaves, it
     * has its real speed. The client does the same with what the server told it, so the two agree.
     */
    @SubscribeEvent
    static void beforeTick(EntityTickEvent.Pre event) {
        if (!(event.getEntity() instanceof Projectile projectile) || projectile instanceof ThrownKnife
                || projectile instanceof FishingHook) {
            return;
        }
        boolean client = projectile.level().isClientSide;
        Map<Integer, Field> fields = client ? CLIENT_FIELDS : SERVER_FIELDS;
        if (fields.isEmpty()) {
            return;
        }
        double rate = 1.0;
        for (Map.Entry<Integer, Field> entry : fields.entrySet()) {
            Field field = entry.getValue();
            Entity user = projectile.level().getEntity(entry.getKey());
            if (user != null && projectile.getOwner() != user
                    && projectile.distanceToSqr(user) <= field.radius() * field.radius()) {
                rate = Math.min(rate, field.rate());
            }
        }
        if (rate >= 1.0) {
            return;
        }
        Vec3 velocity = projectile.getDeltaMovement();
        (client ? CLIENT_CRAWLING : SERVER_CRAWLING).put(projectile, new Crawl(velocity, projectile.position(), rate));
        projectile.setDeltaMovement(velocity.scale(rate));
    }

    @SubscribeEvent
    static void afterTick(EntityTickEvent.Post event) {
        if (!(event.getEntity() instanceof Projectile projectile)) {
            return;
        }
        Map<Entity, Crawl> crawling = projectile.level().isClientSide ? CLIENT_CRAWLING : SERVER_CRAWLING;
        Crawl crawl = crawling.isEmpty() ? null : crawling.remove(projectile);
        if (crawl == null || projectile.isRemoved()) {
            return;
        }
        Vec3 expected = crawl.position().add(crawl.velocity().scale(crawl.rate()));
        if (projectile.position().distanceToSqr(expected) > 1.0e-6) {
            return; // it hit something, stuck in a block or bounced off: leave what that did
        }
        // Its real velocity after a share (the rate) of a whole tick's drag and gravity. This tick it flew at
        // rate x v and then got (rate x v) x drag - g; a share of a whole tick is v + rate x (v x drag - g - v),
        // which comes to v + (what it has now - rate x v) + (1 - rate) x g.
        Vec3 now = projectile.getDeltaMovement();
        projectile.setDeltaMovement(crawl.velocity().add(now.subtract(crawl.velocity().scale(crawl.rate())))
                .add(0, (1.0 - crawl.rate()) * projectile.getGravity(), 0));
    }

    // ------------------------------------------------------------------ helpers and the rest

    private static void send(ServerPlayer player, CustomPacketPayload payload) {
        if (player.connection != null && player.connection.hasChannel(payload)) { // not GameTest mock players
            player.connection.send(payload);
        }
    }

    private static void sendToAll(MinecraftServer server, CustomPacketPayload payload) {
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (player.connection != null && player.connection.hasChannel(payload)) { // not GameTest mock players
                player.connection.send(payload);
            }
        }
    }

    private static Vector3f rgb(int colour) {
        return new Vector3f((colour >> 16 & 0xFF) / 255f, (colour >> 8 & 0xFF) / 255f, (colour & 0xFF) / 255f);
    }

    @SubscribeEvent
    static void onDeath(LivingDeathEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            cancel(player);
        }
    }

    @SubscribeEvent
    static void onChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            cancel(player);
        }
    }

    @SubscribeEvent
    static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            cancel(player);
        }
    }

    @SubscribeEvent
    static void onLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        Session session = ACTIVE.remove(event.getEntity().getUUID());
        if (session != null && event.getEntity() instanceof ServerPlayer player) {
            SERVER_FIELDS.remove(session.userId);
            sendToAll(player.server, UniverseResetFieldPayload.over(session.userId));
        }
    }

    /** Don't leave the world's day racing in its save. */
    @SubscribeEvent
    static void onServerStopping(ServerStoppingEvent event) {
        ACTIVE.clear();
        SERVER_FIELDS.clear();
        SERVER_CRAWLING.clear();
        SLOWED.clear();
        if (!Float.isNaN(dayTimePerTickBefore)) {
            event.getServer().overworld().setDayTimePerTick(dayTimePerTickBefore);
            dayTimePerTickBefore = Float.NaN;
        }
    }
}
