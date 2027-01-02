package com.reg21meme.jojo.stand.wonderofu;

import com.reg21meme.jojo.ModColors;
import com.reg21meme.jojo.config.ModCommonConfig;
import com.reg21meme.jojo.effect.Bleeding;
import com.reg21meme.jojo.entity.CalamityObject;
import com.reg21meme.jojo.mixin.EnderManInvoker;
import com.reg21meme.jojo.registry.ModDamageTypes;
import com.reg21meme.jojo.registry.ModEffects;
import com.reg21meme.jojo.stand.Stun;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Predicate;
import javax.annotation.Nullable;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.FlyingMob;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ambient.Bat;
import net.minecraft.world.entity.animal.Bee;
import net.minecraft.world.entity.animal.allay.Allay;
import net.minecraft.world.entity.animal.goat.Goat;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.entity.monster.Blaze;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.EnderMan;
import net.minecraft.world.entity.monster.Spider;
import net.minecraft.world.entity.monster.Vex;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.PotionItem;
import net.minecraft.world.item.ProjectileWeaponItem;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.AnvilBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.PointedDripstoneBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DripstoneThickness;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.Tags;
import org.joml.Vector3f;

/**
 * Every kind of bad luck Wonder of U's {@link Calamity} can bring on a chaser, with where it can happen and what it does
 * (the user's list of 38, all kept). When a chaser's meter fills, {@link #pick} takes one that fits their
 * {@link Surroundings}, the more specific the likelier: {@link #SPECIFIC} ones (dripstone in a cave) come
 * {@value #SPECIFIC} times as often as the ones that can happen anywhere (a trip), {@link #BROAD} ones (an anvil under
 * open sky, an item slipping from the hand) twice as often. Never the same one twice in a row on the same chaser.
 *
 * <p>Nothing in the world changes (the user's ask): what falls breaks into particles ({@link CalamityObject}), a door
 * that slams swings back, no fire is left, no block is taken. Damage comes in three sizes, {@code calamityLightDamage}
 * (a trip, a door), {@code calamityDamage} (a flowerpot, a branch, a kick) and {@code calamityHeavyDamage} (an anvil,
 * dripstone, a minecart, raindrops, lightning), each with its own damage type and death message.
 */
public enum BadLuck {
    // the weather
    RAINDROPS(BadLuck.SPECIFIC, s -> s.raining, BadLuck::raindrops),
    WET_SLIP(BadLuck.BROAD, s -> s.raining && s.chaser.onGround(), BadLuck::wetSlip),
    LIGHTNING(BadLuck.SPECIFIC, s -> s.thundering, BadLuck::lightning),
    SNOW(BadLuck.SPECIFIC, s -> s.snowy && snowFrom(s) != null, BadLuck::snow),
    ICE_SLIP(BadLuck.SPECIFIC, s -> s.chaser.onGround() && s.ground.is(BlockTags.ICE), BadLuck::iceSlip),
    // from above
    ANVIL(BadLuck.BROAD, s -> s.openSky && dropFrom(s, 4, 8) != null, BadLuck::anvil),
    FLOWERPOT(BadLuck.SPECIFIC, s -> s.building && dropFrom(s, 3, 6) != null, BadLuck::flowerpot),
    DRIPSTONE(BadLuck.SPECIFIC, BadLuck::underCaveCeiling, BadLuck::dripstone),
    CAVE_IN(BadLuck.SPECIFIC, BadLuck::underCaveCeiling, BadLuck::caveIn),
    BRANCH(BadLuck.SPECIFIC, s -> s.treeAbove != null, BadLuck::branch),
    BEES(BadLuck.SPECIFIC, s -> !s.bees.isEmpty(), BadLuck::bees),
    FALLING_ROCK(BadLuck.SPECIFIC, s -> s.ceiling != null && !s.openSky && s.ceilingState.is(Surroundings.NETHER_CEILING),
            BadLuck::fallingRock),
    // the ground
    TRIP(BadLuck.ANYWHERE, s -> s.chaser.onGround(), BadLuck::trip),
    CUT(BadLuck.ANYWHERE, s -> true, BadLuck::cut),
    TWISTED_ANKLE(BadLuck.ANYWHERE, s -> s.chaser.onGround() && !s.chaser.hasEffect(ModEffects.TWISTED_ANKLE),
            BadLuck::twistedAnkle),
    LEDGE(BadLuck.SPECIFIC, s -> s.ledge != null && !(s.ledgeIsVoid && s.inTheEnd()), BadLuck::ledge),
    TUMBLE(BadLuck.SPECIFIC, s -> s.downhill != null, BadLuck::tumble),
    SINKING(BadLuck.SPECIFIC, s -> s.chaser.onGround() && (s.ground.is(BlockTags.SAND) || s.ground.is(Tags.Blocks.GRAVELS)),
            BadLuck::sinking),
    PRICKLY(BadLuck.SPECIFIC, s -> s.prickly != null, BadLuck::prickly),
    // water, lava and fire
    WATER_TRIP(BadLuck.SPECIFIC, s -> s.water != null, BadLuck::waterTrip),
    CRAMP(BadLuck.SPECIFIC, s -> s.chaser.isInWater(), BadLuck::cramp),
    LAVA_TRIP(BadLuck.SPECIFIC, s -> s.lava != null, BadLuck::lavaTrip),
    SPARK(BadLuck.SPECIFIC, s -> s.fire != null && !s.chaser.fireImmune(), BadLuck::spark),
    // things around them
    MINECART(BadLuck.SPECIFIC, s -> s.rail != null, BadLuck::minecart),
    DOOR(BadLuck.SPECIFIC, s -> s.door != null, BadLuck::door),
    GLASS(BadLuck.SPECIFIC, s -> s.glass != null, BadLuck::glass),
    KICK(BadLuck.SPECIFIC, s -> s.animal != null, BadLuck::kick),
    // what they carry (players)
    DROP_ITEM(BadLuck.BROAD, s -> s.chaser instanceof Player player && !player.getMainHandItem().isEmpty(), BadLuck::dropItem),
    CHOKE(BadLuck.SPECIFIC, s -> isEating(s.chaser), BadLuck::choke),
    ARMOR_STRAP(BadLuck.BROAD, s -> s.chaser instanceof Player && !wornArmor(s.chaser).isEmpty(), BadLuck::armorStrap),
    WING_TEAR(BadLuck.SPECIFIC, s -> s.chaser instanceof Player && s.chaser.isFallFlying(), BadLuck::wingTear),
    THROWN_OFF(BadLuck.SPECIFIC, s -> s.chaser.isPassenger(), BadLuck::thrownOff),
    // who they are (mobs)
    BACKFIRE(BadLuck.SPECIFIC, s -> s.chaser instanceof Mob mob && mob.getMainHandItem().getItem() instanceof ProjectileWeaponItem,
            BadLuck::backfire),
    CREEPER(BadLuck.SPECIFIC, s -> s.chaser instanceof Creeper creeper && !creeper.isIgnited(), BadLuck::creeper),
    LOST_GRIP(BadLuck.SPECIFIC, s -> s.chaser instanceof Spider spider && spider.isClimbing(), BadLuck::lostGrip),
    GUST(BadLuck.SPECIFIC, s -> flies(s.chaser) && !s.chaser.onGround(), BadLuck::gust),
    DROP_OF_WATER(BadLuck.SPECIFIC, s -> s.chaser instanceof EnderMan, BadLuck::dropOfWater),
    // the End
    VOID_EDGE(BadLuck.SPECIFIC, s -> s.ledge != null && s.ledgeIsVoid && s.inTheEnd(), BadLuck::voidEdge);

    /** How often each comes, against the others that fit: one that needs a particular place, a common one, any place. */
    static final int SPECIFIC = 4;
    static final int BROAD = 2;
    static final int ANYWHERE = 1;

    /** Ticks a trip keeps them down (can't walk, jump or attack), then slowed for {@link #SLOWED_TICKS}. */
    static final int TRIP_STUN_TICKS = 20;
    static final int SLOWED_TICKS = 40;
    /** A stumble into something (water, lava, a cactus, a ledge): a moment they can't catch themselves. */
    static final int STUMBLE_TICKS = 10;
    /** Buried by gravel, stuck in sand. */
    static final int BURIED_TICKS = 30;
    static final int SINKING_TICKS = 40;
    static final int TWISTED_ANKLE_TICKS = 80;
    static final int CRAMP_TICKS = 120;
    static final int SPARK_SECONDS = 4;
    static final int LIGHTNING_FIRE_SECONDS = 4;
    /** The tag on a bolt Calamity calls down, which changes nothing in the world ({@link #isCalamityBolt}). */
    static final String CALAMITY_BOLT = "craftingrequiem.calamity_bolt";
    /** Ticks past fully frozen that snow leaves them. */
    static final int SNOW_FREEZE_TICKS = 80;
    /** A slammed door swings back after this. */
    static final int DOOR_BACK_TICKS = 12;
    /** A spooked animal rears (or lowers its head), then kicks this much later. */
    static final int KICK_DELAY_TICKS = 8;
    /** A creeper goes off this much after it trips. */
    static final int CREEPER_FUSE_TICKS = 10;

    private final int weight;
    private final Predicate<Surroundings> fits;
    private final Action action;

    @FunctionalInterface
    interface Action {
        void strike(ServerPlayer user, Surroundings s);
    }

    BadLuck(int weight, Predicate<Surroundings> fits, Action action) {
        this.weight = weight;
        this.fits = fits;
        this.action = action;
    }

    public int weight() {
        return weight;
    }

    /** Whether this bad luck can happen to the chaser where they are. */
    public boolean fits(Surroundings s) {
        return fits.test(s);
    }

    void strike(ServerPlayer user, Surroundings s) {
        action.strike(user, s);
    }

    /** Every bad luck that fits the chaser where they are. */
    public static List<BadLuck> fitting(Surroundings s) {
        List<BadLuck> out = new ArrayList<>();
        for (BadLuck luck : values()) {
            if (luck.fits(s)) {
                out.add(luck);
            }
        }
        return out;
    }

    /** One that fits, by weight, not {@code last} (unless nothing else does). */
    @Nullable
    public static BadLuck pick(Surroundings s, @Nullable BadLuck last, RandomSource random) {
        List<BadLuck> fitting = fitting(s);
        if (fitting.size() > 1) {
            fitting.remove(last);
        }
        int total = fitting.stream().mapToInt(BadLuck::weight).sum();
        if (total <= 0) {
            return null;
        }
        int roll = random.nextInt(total);
        for (BadLuck luck : fitting) {
            roll -= luck.weight;
            if (roll < 0) {
                return luck;
            }
        }
        return fitting.get(fitting.size() - 1);
    }

    // ---------------------------------------------------------------- where it can happen

    /** Where to drop something from over their head: the highest free spot {@code min}..{@code max} blocks up. */
    @Nullable
    static Vec3 dropFrom(Surroundings s, int min, int max) {
        int free = 0;
        while (free < max && !s.blocks(s.head.above(free + 1))) {
            free++;
        }
        return free < min ? null : new Vec3(s.chaser.getX(), s.head.getY() + free + 0.01, s.chaser.getZ());
    }

    /** Where snow slides off from: whatever is over them within 8 blocks (a roof, a tree), else the sky. */
    @Nullable
    static Vec3 snowFrom(Surroundings s) {
        if (s.ceiling != null && s.ceiling.getY() - s.head.getY() <= 8) {
            return underCeiling(s);
        }
        return s.openSky ? dropFrom(s, 3, 5) : null;
    }

    static boolean underCaveCeiling(Surroundings s) {
        return s.ceiling != null && !s.openSky && s.ceilingState.is(Surroundings.CAVE_CEILING);
    }

    /** Just under the ceiling over their head. */
    static Vec3 underCeiling(Surroundings s) {
        return new Vec3(s.chaser.getX(), s.ceiling.getY() - 0.99, s.chaser.getZ());
    }

    static boolean isEating(LivingEntity entity) {
        if (!(entity instanceof Player player) || !player.isUsingItem()) {
            return false;
        }
        UseAnim anim = player.getUseItem().getUseAnimation();
        return anim == UseAnim.EAT || anim == UseAnim.DRINK;
    }

    /** The armor they wear that can wear down (not an elytra: a wing tears on its own). */
    static List<EquipmentSlot> wornArmor(LivingEntity entity) {
        List<EquipmentSlot> out = new ArrayList<>();
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            ItemStack stack = entity.getItemBySlot(slot);
            if (slot.isArmor() && stack.isDamageableItem() && !stack.is(Items.ELYTRA)) {
                out.add(slot);
            }
        }
        return out;
    }

    static boolean flies(LivingEntity entity) {
        return entity instanceof FlyingMob || entity instanceof Vex || entity instanceof Blaze || entity instanceof Bee
                || entity instanceof Allay || entity instanceof Bat;
    }

    // ---------------------------------------------------------------- what it does

    private static double light() {
        return ModCommonConfig.CALAMITY_LIGHT_DAMAGE.get();
    }

    private static double medium() {
        return ModCommonConfig.CALAMITY_DAMAGE.get();
    }

    private static double heavy() {
        return ModCommonConfig.CALAMITY_HEAVY_DAMAGE.get();
    }

    private static void particles(ServerLevel level, ParticleOptions type, Vec3 at, int count, double spread, double speed) {
        level.sendParticles(type, at.x, at.y, at.z, count, spread, spread, spread, speed);
    }

    private static void sound(Entity at, SoundEvent sound, float volume, float pitch) {
        at.level().playSound(null, at.getX(), at.getY(), at.getZ(), sound, SoundSource.NEUTRAL, volume, pitch);
    }

    private static void sound(ServerLevel level, Vec3 at, SoundEvent sound, float volume, float pitch) {
        level.playSound(null, at.x, at.y, at.z, sound, SoundSource.NEUTRAL, volume, pitch);
    }

    private static Vec3 middle(LivingEntity entity) {
        return entity.position().add(0, entity.getBbHeight() * 0.5, 0);
    }

    /** Which way they are going (or facing, standing still). */
    private static Vec3 heading(LivingEntity entity) {
        Vec3 motion = entity.getDeltaMovement();
        if (motion.x * motion.x + motion.z * motion.z > 0.0004) {
            return motion;
        }
        float yaw = entity.getYRot() * ((float) Math.PI / 180f);
        return new Vec3(-Math.sin(yaw), 0, Math.cos(yaw));
    }

    private static DustParticleOptions blood() {
        int c = ModColors.CALAMITY_BLOOD;
        return new DustParticleOptions(new Vector3f(((c >> 16) & 0xFF) / 255f, ((c >> 8) & 0xFF) / 255f, (c & 0xFF) / 255f), 1.0f);
    }

    /** Down they go: pushed along {@code direction}, kept down for a second, slowed for two, and hurt. */
    private static void fall(ServerPlayer user, Surroundings s, Vec3 direction, double speed, ResourceKey<DamageType> type) {
        LivingEntity chaser = s.chaser;
        Calamity.hurt(user, chaser, type, light());
        Calamity.push(chaser, direction, speed, 0.15);
        Stun.apply(chaser, TRIP_STUN_TICKS);
        chaser.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, TRIP_STUN_TICKS + SLOWED_TICKS, 1, false, false, true));
        particles(s.level, new BlockParticleOption(ParticleTypes.BLOCK, s.ground), chaser.position().add(0, 0.1, 0), 20, 0.3, 0.1);
        sound(chaser, SoundEvents.GENERIC_SMALL_FALL, 1.0f, 0.8f);
    }

    /** They stumble toward {@code target}, unable to catch themselves for a moment. */
    private static void stumble(ServerPlayer user, LivingEntity chaser, Vec3 target) {
        Calamity.credit(user, chaser);
        Calamity.pushToward(chaser, target);
        Stun.apply(chaser, STUMBLE_TICKS);
        sound(chaser, SoundEvents.GENERIC_SMALL_FALL, 1.0f, 1.1f);
    }

    /** Drops {@code state} from {@code from} onto the chaser; on touching them, {@code type} of {@code damage}. */
    private static void drop(ServerPlayer user, Surroundings s, Vec3 from, BlockState state, boolean tumbles,
                             ResourceKey<DamageType> type, double damage, @Nullable SoundEvent hitSound) {
        CalamityObject.spawn(s.level, from, state, CalamityObject.FALLING, tumbles, s.chaser, target -> {
            Calamity.hurt(user, target, type, damage);
            if (hitSound != null) {
                sound(target, hitSound, 1.0f, 1.0f);
            }
        });
    }

    private static void raindrops(ServerPlayer user, Surroundings s) {
        LivingEntity chaser = s.chaser;
        ServerLevel level = s.level;
        RandomSource random = chaser.getRandom();
        double top = chaser.getY() + chaser.getBbHeight();
        for (int i = 0; i < 8; i++) { // drops streaking down through them
            double x = chaser.getX() + (random.nextDouble() - 0.5) * chaser.getBbWidth();
            double z = chaser.getZ() + (random.nextDouble() - 0.5) * chaser.getBbWidth();
            for (double y = top + 2.0; y > chaser.getY(); y -= 0.35) {
                level.sendParticles(ParticleTypes.FALLING_WATER, x, y, z, 1, 0, 0, 0, 0);
            }
            level.sendParticles(ParticleTypes.SPLASH, x, chaser.getY() + 0.1, z, 4, 0.05, 0, 0.05, 0.1);
        }
        particles(level, blood(), middle(chaser), 14, chaser.getBbWidth() * 0.4, 0);
        for (int i = 0; i < 3; i++) {
            sound(chaser, SoundEvents.ARROW_HIT, 0.6f, 1.6f + i * 0.15f);
        }
        Calamity.hurt(user, chaser, ModDamageTypes.CALAMITY_RAINDROPS, heavy());
    }

    private static void wetSlip(ServerPlayer user, Surroundings s) {
        fall(user, s, heading(s.chaser), 0.55, ModDamageTypes.CALAMITY_TRIP);
        particles(s.level, ParticleTypes.SPLASH, s.chaser.position(), 16, 0.3, 0.1);
        sound(s.chaser, SoundEvents.PLAYER_SPLASH, 0.4f, 1.4f);
    }

    /**
     * Whether {@code entity} is a bolt Calamity called down: it only looks like lightning, so it powers no lightning rod,
     * scrapes no copper, sets off no vibration and counts for no advancement.
     */
    public static boolean isCalamityBolt(@Nullable Entity entity) {
        return entity instanceof LightningBolt && entity.getTags().contains(CALAMITY_BOLT);
    }

    private static void lightning(ServerPlayer user, Surroundings s) {
        LightningBolt bolt = EntityType.LIGHTNING_BOLT.create(s.level);
        if (bolt != null) {
            bolt.moveTo(s.chaser.getX(), s.chaser.getY(), s.chaser.getZ());
            bolt.setVisualOnly(true); // no fire left on the ground, nothing else struck: only them
            bolt.addTag(CALAMITY_BOLT); // no rod powered, no copper scraped, no vibration, no advancement (LightningBoltMixin)
            s.level.addFreshEntity(bolt);
        }
        Calamity.hurt(user, s.chaser, ModDamageTypes.CALAMITY_LIGHTNING, heavy());
        s.chaser.igniteForSeconds(LIGHTNING_FIRE_SECONDS);
    }

    private static void snow(ServerPlayer user, Surroundings s) {
        Vec3 from = snowFrom(s);
        CalamityObject.spawn(s.level, from, Blocks.SNOW_BLOCK.defaultBlockState(), CalamityObject.FALLING, false, s.chaser, target -> {
            Calamity.hurt(user, target, ModDamageTypes.CALAMITY_SNOW, light());
            if (target.canFreeze()) {
                target.setTicksFrozen(Math.max(target.getTicksFrozen(), target.getTicksRequiredToFreeze() + SNOW_FREEZE_TICKS));
            }
            particles(s.level, ParticleTypes.SNOWFLAKE, middle(target), 30, 0.4, 0.05);
            sound(target, SoundEvents.POWDER_SNOW_BREAK, 1.0f, 0.8f);
        });
        particles(s.level, ParticleTypes.SNOWFLAKE, from.add(0, 0.5, 0), 12, 0.4, 0.02);
    }

    private static void iceSlip(ServerPlayer user, Surroundings s) {
        fall(user, s, heading(s.chaser), 1.1, ModDamageTypes.CALAMITY_TRIP);
    }

    private static void anvil(ServerPlayer user, Surroundings s) {
        Block[] anvils = {Blocks.ANVIL, Blocks.CHIPPED_ANVIL, Blocks.DAMAGED_ANVIL};
        BlockState state = anvils[s.chaser.getRandom().nextInt(anvils.length)].defaultBlockState()
                .setValue(AnvilBlock.FACING, Direction.Plane.HORIZONTAL.getRandomDirection(s.chaser.getRandom()));
        drop(user, s, dropFrom(s, 4, 8), state, false, ModDamageTypes.CALAMITY_ANVIL, heavy(), SoundEvents.ANVIL_LAND);
    }

    private static void flowerpot(ServerPlayer user, Surroundings s) {
        Block[] pots = {Blocks.POTTED_POPPY, Blocks.POTTED_DANDELION, Blocks.POTTED_BLUE_ORCHID, Blocks.POTTED_ALLIUM,
                Blocks.POTTED_RED_TULIP, Blocks.POTTED_CORNFLOWER, Blocks.POTTED_FERN, Blocks.POTTED_OXEYE_DAISY};
        BlockState state = pots[s.chaser.getRandom().nextInt(pots.length)].defaultBlockState();
        drop(user, s, dropFrom(s, 3, 6), state, false, ModDamageTypes.CALAMITY_FLOWERPOT, medium(), SoundEvents.DECORATED_POT_SHATTER);
    }

    private static void dripstone(ServerPlayer user, Surroundings s) {
        BlockState tip = Blocks.POINTED_DRIPSTONE.defaultBlockState()
                .setValue(PointedDripstoneBlock.TIP_DIRECTION, Direction.DOWN)
                .setValue(PointedDripstoneBlock.THICKNESS, DripstoneThickness.TIP);
        Vec3 from = underCeiling(s);
        particles(s.level, new BlockParticleOption(ParticleTypes.FALLING_DUST, s.ceilingState), from.add(0, 0.9, 0), 10, 0.3, 0);
        sound(s.level, from, SoundEvents.POINTED_DRIPSTONE_BREAK, 1.0f, 1.0f);
        drop(user, s, from, tip, false, ModDamageTypes.CALAMITY_DRIPSTONE, heavy(), SoundEvents.POINTED_DRIPSTONE_LAND);
    }

    private static void caveIn(ServerPlayer user, Surroundings s) {
        BlockState gravel = Blocks.GRAVEL.defaultBlockState();
        Vec3 from = underCeiling(s);
        CalamityObject.spawn(s.level, from, gravel, CalamityObject.FALLING, false, s.chaser, target -> {
            Calamity.hurt(user, target, ModDamageTypes.CALAMITY_CAVE_IN, medium());
            Stun.apply(target, BURIED_TICKS);
            particles(s.level, new BlockParticleOption(ParticleTypes.BLOCK, gravel), middle(target), 40, 0.4, 0.1);
        });
        RandomSource random = s.chaser.getRandom();
        for (int i = 0; i < 3; i++) { // more of it, around them
            Vec3 at = from.add((random.nextDouble() - 0.5) * 2.4, 0, (random.nextDouble() - 0.5) * 2.4);
            if (s.level.noCollision(new AABB(at.x - 0.49, at.y, at.z - 0.49, at.x + 0.49, at.y + 0.98, at.z + 0.49))) {
                CalamityObject.spawn(s.level, at, gravel, CalamityObject.FALLING, false, null, null);
            }
        }
        particles(s.level, new BlockParticleOption(ParticleTypes.FALLING_DUST, s.ceilingState), from.add(0, 0.9, 0), 20, 0.8, 0);
        sound(s.level, from, SoundEvents.GRAVEL_BREAK, 1.0f, 0.7f);
    }

    private static void branch(ServerPlayer user, Surroundings s) {
        BlockState tree = s.level.getBlockState(s.treeAbove);
        Vec3 from = new Vec3(s.treeAbove.getX() + 0.5, s.treeAbove.getY() - 0.99, s.treeAbove.getZ() + 0.5);
        particles(s.level, new BlockParticleOption(ParticleTypes.BLOCK, tree), from.add(0, 1, 0), 24, 0.5, 0.05);
        sound(s.level, from, SoundEvents.WOOD_BREAK, 1.0f, 1.3f);
        drop(user, s, from, logOf(tree), true, ModDamageTypes.CALAMITY_BRANCH, medium(), SoundEvents.WOOD_BREAK);
    }

    /** A log of the tree these leaves (or this log) belong to, lying across. */
    static BlockState logOf(BlockState tree) {
        Block log = tree.getBlock();
        if (!tree.is(BlockTags.LOGS)) {
            ResourceLocation id = BuiltInRegistries.BLOCK.getKey(tree.getBlock());
            String path = id.getPath().replace("_leaves", "_log");
            log = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath(id.getNamespace(), path));
        }
        BlockState state = log.defaultBlockState();
        if (!state.hasProperty(RotatedPillarBlock.AXIS)) {
            state = Blocks.OAK_LOG.defaultBlockState(); // azalea leaves, or a tree with no log of that name
        }
        return state.setValue(RotatedPillarBlock.AXIS, Direction.Axis.X);
    }

    private static void bees(ServerPlayer user, Surroundings s) {
        Calamity.credit(user, s.chaser);
        s.bees.stream().sorted(Comparator.comparingDouble(bee -> bee.distanceToSqr(s.chaser))).limit(3).forEach(bee -> {
            bee.setPersistentAngerTarget(s.chaser.getUUID());
            bee.startPersistentAngerTimer();
            bee.setTarget(s.chaser);
            particles(s.level, ParticleTypes.ANGRY_VILLAGER, bee.position().add(0, 0.6, 0), 2, 0.2, 0);
            sound(bee, SoundEvents.BEE_LOOP_AGGRESSIVE, 1.0f, 1.0f);
        });
    }

    private static void fallingRock(ServerPlayer user, Surroundings s) {
        BlockState rock = s.ceilingState.isCollisionShapeFullBlock(s.level, s.ceiling) ? s.ceilingState
                : Blocks.NETHERRACK.defaultBlockState();
        if (s.chaser.getRandom().nextFloat() < 0.3f) {
            rock = Blocks.GLOWSTONE.defaultBlockState();
        }
        Vec3 from = underCeiling(s);
        particles(s.level, new BlockParticleOption(ParticleTypes.FALLING_DUST, s.ceilingState), from.add(0, 0.9, 0), 12, 0.4, 0);
        drop(user, s, from, rock, false, ModDamageTypes.CALAMITY_FALLING_ROCK, heavy(), null);
    }

    private static void trip(ServerPlayer user, Surroundings s) {
        fall(user, s, heading(s.chaser), 0.4, ModDamageTypes.CALAMITY_TRIP);
    }

    private static void cut(ServerPlayer user, Surroundings s) {
        Bleeding.addStack(s.chaser, user, ModCommonConfig.CALAMITY_BLEED_TICKS.get(), ModDamageTypes.CALAMITY_CUT);
        particles(s.level, blood(), middle(s.chaser), 12, 0.3, 0);
        particles(s.level, ParticleTypes.CRIT, middle(s.chaser), 8, 0.3, 0.2);
        sound(s.chaser, SoundEvents.PLAYER_ATTACK_SWEEP, 0.6f, 1.7f);
    }

    private static void twistedAnkle(ServerPlayer user, Surroundings s) {
        Calamity.credit(user, s.chaser);
        s.chaser.addEffect(new MobEffectInstance(ModEffects.TWISTED_ANKLE, TWISTED_ANKLE_TICKS, 0, false, false, true));
        s.chaser.setSprinting(false);
        Calamity.push(s.chaser, heading(s.chaser), 0.15, 0);
        particles(s.level, new BlockParticleOption(ParticleTypes.BLOCK, s.ground), s.chaser.position().add(0, 0.1, 0), 10, 0.2, 0.05);
        sound(s.chaser, SoundEvents.BONE_BLOCK_BREAK, 1.0f, 1.6f);
    }

    private static void ledge(ServerPlayer user, Surroundings s) {
        stumble(user, s.chaser, s.ledge);
    }

    private static void tumble(ServerPlayer user, Surroundings s) {
        Calamity.hurt(user, s.chaser, ModDamageTypes.CALAMITY_TUMBLE, light());
        Calamity.push(s.chaser, s.downhill, 0.65, 0.3);
        Stun.apply(s.chaser, STUMBLE_TICKS + 5);
        particles(s.level, new BlockParticleOption(ParticleTypes.BLOCK, s.ground), s.chaser.position().add(0, 0.1, 0), 16, 0.3, 0.1);
        sound(s.chaser, SoundEvents.GENERIC_SMALL_FALL, 1.0f, 0.9f);
    }

    private static void sinking(ServerPlayer user, Surroundings s) {
        Calamity.credit(user, s.chaser);
        Stun.apply(s.chaser, SINKING_TICKS);
        BlockState sand = s.ground;
        SoundEvent breaks = sand.getSoundType().getBreakSound();
        for (int i = 0; i < SINKING_TICKS; i += 10) { // it keeps giving way while they are stuck
            Calamity.later(s.level, i, () -> {
                if (s.chaser.isAlive()) {
                    particles(s.level, new BlockParticleOption(ParticleTypes.BLOCK, sand), s.chaser.position().add(0, 0.2, 0), 24, 0.35, 0.05);
                    sound(s.chaser, breaks, 0.8f, 0.7f);
                }
            });
        }
    }

    private static void prickly(ServerPlayer user, Surroundings s) {
        BlockPos spike = s.prickly;
        stumble(user, s.chaser, Vec3.atBottomCenterOf(spike));
        AABB box = new AABB(spike).inflate(0.3);
        boolean[] done = {false};
        for (int t = 2; t <= 14; t += 2) { // the moment they land in it
            Calamity.later(s.level, t, () -> {
                if (!done[0] && s.chaser.isAlive() && s.chaser.getBoundingBox().intersects(box)) {
                    done[0] = true;
                    Calamity.hurt(user, s.chaser, ModDamageTypes.CALAMITY_PRICKLES, light());
                    particles(s.level, new BlockParticleOption(ParticleTypes.BLOCK, s.level.getBlockState(spike)),
                            middle(s.chaser), 12, 0.3, 0.05);
                }
            });
        }
    }

    private static void waterTrip(ServerPlayer user, Surroundings s) {
        stumble(user, s.chaser, Vec3.atBottomCenterOf(s.water));
        s.chaser.addEffect(new MobEffectInstance(ModEffects.CRAMP, CRAMP_TICKS, 0, false, false, true));
    }

    private static void cramp(ServerPlayer user, Surroundings s) {
        Calamity.credit(user, s.chaser);
        s.chaser.addEffect(new MobEffectInstance(ModEffects.CRAMP, CRAMP_TICKS, 0, false, false, true));
        Vec3 motion = s.chaser.getDeltaMovement();
        s.chaser.setDeltaMovement(motion.x * 0.3, -0.4, motion.z * 0.3); // pulled under
        s.chaser.hurtMarked = true;
        particles(s.level, ParticleTypes.BUBBLE, s.chaser.getEyePosition(), 20, 0.3, 0.05);
        sound(s.chaser, SoundEvents.PLAYER_HURT_DROWN, 1.0f, 1.0f);
    }

    private static void lavaTrip(ServerPlayer user, Surroundings s) {
        stumble(user, s.chaser, Vec3.atBottomCenterOf(s.lava));
        particles(s.level, ParticleTypes.LAVA, Vec3.atCenterOf(s.lava), 4, 0.2, 0);
    }

    private static void spark(ServerPlayer user, Surroundings s) {
        Calamity.credit(user, s.chaser);
        Vec3 from = Vec3.atCenterOf(s.fire);
        Vec3 to = middle(s.chaser);
        for (int i = 0; i <= 8; i++) { // the spark leaping across
            Vec3 at = from.lerp(to, i / 8.0).add(0, Math.sin(Math.PI * i / 8.0) * 0.6, 0);
            s.level.sendParticles(ParticleTypes.FLAME, at.x, at.y, at.z, 1, 0.02, 0.02, 0.02, 0);
        }
        particles(s.level, ParticleTypes.LAVA, from, 3, 0.1, 0);
        sound(s.level, from, SoundEvents.FIRECHARGE_USE, 0.5f, 1.6f);
        s.chaser.igniteForSeconds(SPARK_SECONDS);
    }

    private static void minecart(ServerPlayer user, Surroundings s) {
        LivingEntity chaser = s.chaser;
        Vec3 start = Vec3.atBottomCenterOf(s.rail).add(0, 0.0625, 0);
        Vec3 flat = new Vec3(start.x - chaser.getX(), 0, start.z - chaser.getZ());
        if (flat.length() < 3.0) { // right by the rail: it comes down the line from further off
            Vec3 along = heading(chaser).normalize();
            Vec3 behind = chaser.position().subtract(along.scale(6));
            if (s.level.noCollision(new AABB(behind.x - 0.49, behind.y + 0.2, behind.z - 0.49, behind.x + 0.49, behind.y + 1, behind.z + 0.49))
                    && s.clearPath(chaser.position(), BlockPos.containing(behind))) {
                start = behind;
            }
        }
        Vec3 from = start;
        CalamityObject.spawn(s.level, start, Blocks.RAIL.defaultBlockState(), CalamityObject.MINECART, false, chaser, target -> {
            Calamity.hurt(user, target, ModDamageTypes.CALAMITY_MINECART, heavy());
            Calamity.push(target, target.position().subtract(from), 1.0, 0.35);
            sound(target, SoundEvents.ZOMBIE_ATTACK_IRON_DOOR, 0.8f, 1.2f);
        });
        sound(s.level, start, SoundEvents.MINECART_RIDING, 1.0f, 1.2f);
    }

    private static void door(ServerPlayer user, Surroundings s) {
        BlockPos pos = s.door;
        BlockState state = s.level.getBlockState(pos);
        if (!(state.getBlock() instanceof DoorBlock door)) {
            return;
        }
        boolean open = state.getValue(DoorBlock.OPEN);
        door.setOpen(null, s.level, state, pos, !open); // it slams (its own sound)
        Calamity.later(s.level, DOOR_BACK_TICKS, () -> { // and swings back: nothing in the world changes
            BlockState now = s.level.getBlockState(pos);
            if (now.is(door) && now.getValue(DoorBlock.OPEN) != open) {
                door.setOpen(null, s.level, now, pos, open);
            }
        });
        Calamity.hurt(user, s.chaser, ModDamageTypes.CALAMITY_DOOR, light());
        Calamity.push(s.chaser, s.chaser.position().subtract(Vec3.atCenterOf(pos)), 0.6, 0.25);
        particles(s.level, ParticleTypes.POOF, Vec3.atCenterOf(pos).add(0, 0.5, 0), 6, 0.3, 0.02);
    }

    private static void glass(ServerPlayer user, Surroundings s) {
        BlockState pane = s.level.getBlockState(s.glass);
        Vec3 from = Vec3.atCenterOf(s.glass);
        Vec3 to = middle(s.chaser);
        BlockParticleOption shards = new BlockParticleOption(ParticleTypes.BLOCK, pane);
        particles(s.level, shards, from, 30, 0.4, 0.2);
        for (int i = 1; i <= 6; i++) { // shards flying at them
            Vec3 at = from.lerp(to, i / 6.0);
            s.level.sendParticles(shards, at.x, at.y, at.z, 3, 0.1, 0.1, 0.1, 0.05);
        }
        sound(s.level, from, SoundEvents.GLASS_BREAK, 1.0f, 1.0f);
        Bleeding.addStack(s.chaser, user, ModCommonConfig.CALAMITY_BLEED_TICKS.get(), ModDamageTypes.CALAMITY_GLASS);
        particles(s.level, blood(), to, 10, 0.3, 0);
    }

    private static void kick(ServerPlayer user, Surroundings s) {
        LivingEntity animal = s.animal;
        LivingEntity chaser = s.chaser;
        Calamity.credit(user, chaser);
        animal.lookAt(EntityAnchorArgument.Anchor.EYES, chaser.getEyePosition());
        if (animal instanceof AbstractHorse horse) {
            horse.makeMad(); // rears, with its angry sound
        }
        if (animal.distanceTo(chaser) > 1.5) { // it lunges at them
            Calamity.pushToward(animal, chaser.position());
        }
        Calamity.later(s.level, KICK_DELAY_TICKS, () -> {
            if (animal.isAlive() && chaser.isAlive() && animal.distanceTo(chaser) < 6) {
                Calamity.hurt(user, chaser, ModDamageTypes.CALAMITY_KICK, medium());
                Calamity.push(chaser, chaser.position().subtract(animal.position()), 0.9, 0.35);
                sound(chaser, animal instanceof Goat ? SoundEvents.GOAT_RAM_IMPACT : SoundEvents.PLAYER_ATTACK_KNOCKBACK, 1.0f, 1.0f);
                particles(s.level, ParticleTypes.CRIT, middle(chaser), 10, 0.3, 0.2);
            }
        });
    }

    private static void dropItem(ServerPlayer user, Surroundings s) {
        Player player = (Player) s.chaser;
        ItemStack stack = player.getInventory().removeFromSelected(true);
        if (!stack.isEmpty()) {
            player.drop(stack, false, true);
            player.containerMenu.broadcastChanges();
            sound(player, SoundEvents.ITEM_FRAME_REMOVE_ITEM, 1.0f, 0.8f);
        }
    }

    private static void choke(ServerPlayer user, Surroundings s) {
        Player player = (Player) s.chaser;
        ItemStack used = player.getUseItem();
        ItemStack leftover = used.getCraftingRemainingItem();
        if (leftover.isEmpty() && used.getItem() instanceof PotionItem) {
            leftover = new ItemStack(Items.GLASS_BOTTLE);
        }
        particles(s.level, new ItemParticleOption(ParticleTypes.ITEM, used.copyWithCount(1)), player.getEyePosition(), 12, 0.15, 0.08);
        player.stopUsingItem();
        used.shrink(1); // wasted
        if (!leftover.isEmpty() && !player.getInventory().add(leftover)) {
            player.drop(leftover, false);
        }
        sound(player, SoundEvents.GENERIC_EAT, 1.0f, 0.6f);
        sound(player, SoundEvents.PLAYER_HURT, 1.0f, 1.2f);
    }

    private static void armorStrap(ServerPlayer user, Surroundings s) {
        List<EquipmentSlot> worn = wornArmor(s.chaser);
        EquipmentSlot slot = worn.get(s.chaser.getRandom().nextInt(worn.size()));
        ItemStack piece = s.chaser.getItemBySlot(slot);
        particles(s.level, new ItemParticleOption(ParticleTypes.ITEM, piece.copyWithCount(1)), middle(s.chaser), 10, 0.3, 0.08);
        piece.hurtAndBreak(Math.max(1, piece.getMaxDamage() / 4), s.chaser, slot);
        sound(s.chaser, SoundEvents.ITEM_BREAK, 0.6f, 1.4f);
    }

    private static void wingTear(ServerPlayer user, Surroundings s) {
        Player player = (Player) s.chaser;
        Calamity.credit(user, player);
        player.stopFallFlying();
        ItemStack wings = player.getItemBySlot(EquipmentSlot.CHEST);
        if (wings.isDamageableItem()) {
            particles(s.level, new ItemParticleOption(ParticleTypes.ITEM, wings.copyWithCount(1)), middle(player), 12, 0.4, 0.08);
            wings.hurtAndBreak(Math.max(1, wings.getMaxDamage() / 5), player, EquipmentSlot.CHEST);
        }
        Vec3 motion = player.getDeltaMovement();
        player.setDeltaMovement(motion.x * 0.5, Math.min(motion.y, -0.3), motion.z * 0.5);
        player.hurtMarked = true;
        sound(player, SoundEvents.WOOL_BREAK, 1.0f, 0.7f);
    }

    private static void thrownOff(ServerPlayer user, Surroundings s) {
        LivingEntity chaser = s.chaser;
        Entity vehicle = chaser.getVehicle();
        Calamity.credit(user, chaser);
        chaser.stopRiding();
        Vec3 side = heading(chaser).cross(new Vec3(0, 1, 0));
        Calamity.push(chaser, chaser.getRandom().nextBoolean() ? side : side.reverse(), 0.5, 0.4);
        if (vehicle instanceof Boat) { // it springs a leak
            particles(s.level, ParticleTypes.SPLASH, vehicle.position().add(0, 0.5, 0), 30, 0.5, 0.2);
            sound(vehicle, SoundEvents.GENERIC_SPLASH, 1.0f, 1.0f);
        } else if (vehicle instanceof AbstractHorse horse) {
            horse.makeMad();
        } else if (vehicle != null) {
            sound(vehicle, SoundEvents.GENERIC_SMALL_FALL, 1.0f, 1.0f);
        }
    }

    private static void backfire(ServerPlayer user, Surroundings s) {
        Mob mob = (Mob) s.chaser;
        boolean crossbow = mob.getMainHandItem().getItem() instanceof CrossbowItem;
        sound(mob, crossbow ? SoundEvents.CROSSBOW_SHOOT : SoundEvents.SKELETON_SHOOT, 1.0f, 0.9f);
        sound(mob, SoundEvents.ARROW_HIT, 1.0f, 1.0f);
        particles(s.level, ParticleTypes.CRIT, middle(mob), 12, 0.3, 0.3);
        mob.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
        Calamity.hurt(user, mob, ModDamageTypes.CALAMITY_BACKFIRE, medium());
    }

    private static void creeper(ServerPlayer user, Surroundings s) {
        Creeper creeper = (Creeper) s.chaser;
        Calamity.credit(user, creeper);
        Stun.apply(creeper, CREEPER_FUSE_TICKS + 2); // it trips: no closer
        sound(creeper, SoundEvents.CREEPER_PRIMED, 1.0f, 0.5f);
        particles(s.level, ParticleTypes.SMOKE, creeper.position().add(0, 1, 0), 10, 0.3, 0.02);
        Calamity.later(s.level, CREEPER_FUSE_TICKS, () -> {
            if (creeper.isAlive()) {
                float power = creeper.isPowered() ? 6f : 3f;
                s.level.explode(creeper, creeper.getX(), creeper.getY(), creeper.getZ(), power, Level.ExplosionInteraction.NONE);
                creeper.discard(); // as its own blast does
            }
        });
    }

    private static void lostGrip(ServerPlayer user, Surroundings s) {
        LivingEntity spider = s.chaser;
        Calamity.hurt(user, spider, ModDamageTypes.CALAMITY_TRIP, light());
        Vec3 away = heading(spider).reverse();
        Calamity.push(spider, away, 0.35, 0);
        spider.setDeltaMovement(spider.getDeltaMovement().x, -0.4, spider.getDeltaMovement().z);
        Stun.apply(spider, BURIED_TICKS);
        sound(spider, SoundEvents.SPIDER_STEP, 1.0f, 0.6f);
    }

    private static void gust(ServerPlayer user, Surroundings s) {
        LivingEntity flyer = s.chaser;
        particles(s.level, ParticleTypes.GUST, flyer.position().add(0, flyer.getBbHeight() + 0.5, 0), 3, 0.3, 0);
        sound(s.level, flyer.position(), SoundEvents.WIND_CHARGE_BURST.value(), 1.0f, 0.8f);
        Calamity.hurt(user, flyer, ModDamageTypes.CALAMITY_GUST, heavy());
        Vec3 motion = flyer.getDeltaMovement();
        flyer.setDeltaMovement(motion.x * 0.3, -1.4, motion.z * 0.3); // dashed down into the ground
        flyer.hasImpulse = true;
        flyer.hurtMarked = true;
    }

    private static void dropOfWater(ServerPlayer user, Surroundings s) {
        LivingEntity enderman = s.chaser;
        Vec3 top = enderman.position().add(0, enderman.getBbHeight() + 1.5, 0);
        for (double y = top.y; y > enderman.getY() + enderman.getBbHeight() - 0.2; y -= 0.3) {
            s.level.sendParticles(ParticleTypes.FALLING_WATER, top.x, y, top.z, 1, 0, 0, 0, 0);
        }
        particles(s.level, ParticleTypes.SPLASH, top.add(0, -1.5, 0), 12, 0.2, 0.1);
        sound(enderman, SoundEvents.GENERIC_SPLASH, 0.6f, 1.6f);
        Vec3 before = enderman.position();
        Calamity.hurt(user, enderman, ModDamageTypes.CALAMITY_WATER, medium());
        if (enderman.isAlive() && enderman.position().equals(before)) { // its own hurt usually teleports it already
            ((EnderManInvoker) enderman).craftingrequiem$teleport();
        }
    }

    private static void voidEdge(ServerPlayer user, Surroundings s) {
        stumble(user, s.chaser, s.ledge);
        particles(s.level, ParticleTypes.PORTAL, s.chaser.position(), 20, 0.4, 0.3);
    }
}
