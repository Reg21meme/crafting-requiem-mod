package com.reg21meme.jojo.entity;

import com.reg21meme.jojo.menu.TrainingDummyMenu;
import com.reg21meme.jojo.network.TrainingDummyHitPayload;
import com.reg21meme.jojo.registry.ModItems;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * A hay sparring dummy to try attacks on (the user's ask). Player sized, with a player's hitbox, and it wears armor
 * like an armor stand: right click with a piece of armor puts it on (swapping out what it wore), crouch + right click
 * opens its menu (four armor slots, and its settings). It never moves, never takes knockback and never dies: every hit
 * it takes is recorded after armor, Protection and Resistance ({@link TrainingDummyEvents}) and then does nothing to
 * its health. Clients get each hit ({@link TrainingDummyHitPayload}) and show it to the dummy's right for the replay
 * time; the total since it was placed (or reset) floats over its head. Only /kill and the void get rid of it (it drops
 * itself and its armor); its menu's "Pick up" gives them back.
 */
public class TrainingDummy extends LivingEntity {
    public static final int MIN_REPLAY_SECONDS = 1;
    public static final int MAX_REPLAY_SECONDS = 60;
    public static final int DEFAULT_REPLAY_SECONDS = 10;
    /** Players within this many blocks are sent its hits (others don't have it loaded, or can't read the numbers). */
    private static final double HIT_RANGE = 128;

    private static final byte SHOW_REPLAY = 1;
    private static final byte SHOW_TOTAL = 2;

    private static final EntityDataAccessor<Integer> DATA_REPLAY_SECONDS =
            SynchedEntityData.defineId(TrainingDummy.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Byte> DATA_SHOWN = SynchedEntityData.defineId(TrainingDummy.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Float> DATA_TOTAL = SynchedEntityData.defineId(TrainingDummy.class, EntityDataSerializers.FLOAT);
    /** Counts resets, so clients drop the hits they kept from before one. */
    private static final EntityDataAccessor<Integer> DATA_RESETS = SynchedEntityData.defineId(TrainingDummy.class, EntityDataSerializers.INT);
    /** Whether it counts as chasing the Stand users near it (Wonder of U's Calamity), so their bad luck and moves work on it. */
    private static final EntityDataAccessor<Boolean> DATA_CHASES = SynchedEntityData.defineId(TrainingDummy.class, EntityDataSerializers.BOOLEAN);

    private final NonNullList<ItemStack> armorItems = NonNullList.withSize(4, ItemStack.EMPTY);
    private final NonNullList<ItemStack> handItems = NonNullList.withSize(2, ItemStack.EMPTY);

    public TrainingDummy(EntityType<? extends TrainingDummy> type, Level level) {
        super(type, level);
    }

    /** A player's health, and nothing pushes it. */
    public static AttributeSupplier.Builder createAttributes() {
        return LivingEntity.createLivingAttributes()
                .add(Attributes.MAX_HEALTH, 20)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1)
                .add(Attributes.EXPLOSION_KNOCKBACK_RESISTANCE, 1);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_REPLAY_SECONDS, DEFAULT_REPLAY_SECONDS);
        builder.define(DATA_SHOWN, (byte) (SHOW_REPLAY | SHOW_TOTAL));
        builder.define(DATA_TOTAL, 0f);
        builder.define(DATA_RESETS, 0);
        builder.define(DATA_CHASES, false);
    }

    // ---------------------------------------------------------------- chasing

    /**
     * Whether it chases the players near it, like a mob after them: Wonder of U's Calamity counts it as chasing its user
     * within range, so bad luck, Akefu Step, Object Strike and Flow of Calamity can be tried on it. Off until its menu
     * turns it on.
     */
    public boolean chases() {
        return entityData.get(DATA_CHASES);
    }

    public void setChases(boolean chases) {
        entityData.set(DATA_CHASES, chases);
    }

    // ---------------------------------------------------------------- the readouts

    /** How long each hit stays on show to its right, in seconds. */
    public int getReplaySeconds() {
        return entityData.get(DATA_REPLAY_SECONDS);
    }

    public void setReplaySeconds(int seconds) {
        entityData.set(DATA_REPLAY_SECONDS, Mth.clamp(seconds, MIN_REPLAY_SECONDS, MAX_REPLAY_SECONDS));
    }

    /** The replay time one step up (direction 1) or down (-1): a second at a time up to 10, then 5 at a time. */
    public static int stepReplaySeconds(int seconds, int direction) {
        int next = direction > 0 ? seconds + (seconds >= 10 ? 5 : 1) : seconds - (seconds > 10 ? 5 : 1);
        return Mth.clamp(next, MIN_REPLAY_SECONDS, MAX_REPLAY_SECONDS);
    }

    public boolean showsReplay() {
        return (entityData.get(DATA_SHOWN) & SHOW_REPLAY) != 0;
    }

    public boolean showsTotal() {
        return (entityData.get(DATA_SHOWN) & SHOW_TOTAL) != 0;
    }

    public void setShowsReplay(boolean shown) {
        setShown(SHOW_REPLAY, shown);
    }

    public void setShowsTotal(boolean shown) {
        setShown(SHOW_TOTAL, shown);
    }

    private void setShown(byte bit, boolean shown) {
        byte flags = entityData.get(DATA_SHOWN);
        entityData.set(DATA_SHOWN, (byte) (shown ? flags | bit : flags & ~bit));
    }

    /** All the damage it has taken since it was placed or reset, after armor. */
    public float getTotal() {
        return entityData.get(DATA_TOTAL);
    }

    public int getResets() {
        return entityData.get(DATA_RESETS);
    }

    /** Clears the total and every hit on show. */
    public void resetDamage() {
        entityData.set(DATA_TOTAL, 0f);
        entityData.set(DATA_RESETS, getResets() + 1);
    }

    /**
     * Server: a hit landed for {@code damage} (after armor, Protection and Resistance; {@code beforeArmor} without
     * them). Adds it to the total and tells the players near it, with the way it came from so the dummy rocks away.
     */
    public void recordHit(DamageSource source, float damage, float beforeArmor) {
        entityData.set(DATA_TOTAL, getTotal() + damage);
        float awayX = 0;
        float awayZ = 0;
        Vec3 from = source.getSourcePosition();
        if (from != null) {
            double dx = getX() - from.x;
            double dz = getZ() - from.z;
            double length = Math.sqrt(dx * dx + dz * dz);
            if (length > 1.0e-4) {
                awayX = (float) (dx / length);
                awayZ = (float) (dz / length);
            }
        }
        String type = source.typeHolder().unwrapKey().map(key -> key.location().toString()).orElse("");
        TrainingDummyHitPayload payload = new TrainingDummyHitPayload(getId(), damage, beforeArmor, type, awayX, awayZ);
        if (level() instanceof ServerLevel level) {
            for (ServerPlayer viewer : level.players()) {
                if (viewer.distanceToSqr(this) <= HIT_RANGE * HIT_RANGE
                        && viewer.connection != null && viewer.connection.hasChannel(payload)) { // not GameTest mock players
                    PacketDistributor.sendToPlayer(viewer, payload);
                }
            }
        }
    }

    // ---------------------------------------------------------------- armor

    @Override
    public Iterable<ItemStack> getHandSlots() {
        return handItems;
    }

    @Override
    public Iterable<ItemStack> getArmorSlots() {
        return armorItems;
    }

    @Override
    public ItemStack getItemBySlot(EquipmentSlot slot) {
        return switch (slot.getType()) {
            case HAND -> handItems.get(slot.getIndex());
            case HUMANOID_ARMOR -> armorItems.get(slot.getIndex());
            default -> ItemStack.EMPTY;
        };
    }

    @Override
    public void setItemSlot(EquipmentSlot slot, ItemStack stack) {
        verifyEquippedItem(stack);
        switch (slot.getType()) {
            case HAND -> onEquipItem(slot, handItems.set(slot.getIndex(), stack), stack);
            case HUMANOID_ARMOR -> onEquipItem(slot, armorItems.set(slot.getIndex(), stack), stack);
            default -> {
            }
        }
    }

    @Override
    public HumanoidArm getMainArm() {
        return HumanoidArm.RIGHT;
    }

    /**
     * Crouch + right click: its menu. Right click with armor (or anything worn on the head or chest, like a pumpkin or
     * an elytra): puts it on, handing back what it wore there.
     */
    @Override
    public InteractionResult interact(Player player, InteractionHand hand) {
        if (player.isSpectator()) {
            return InteractionResult.PASS;
        }
        if (player.isSecondaryUseActive()) {
            if (hand != InteractionHand.MAIN_HAND) {
                return InteractionResult.PASS;
            }
            if (player instanceof ServerPlayer serverPlayer) {
                openMenu(serverPlayer);
            }
            return InteractionResult.sidedSuccess(level().isClientSide);
        }
        ItemStack held = player.getItemInHand(hand);
        if (held.isEmpty() || held.is(Items.NAME_TAG)) {
            return InteractionResult.PASS;
        }
        EquipmentSlot slot = getEquipmentSlotForItem(held);
        if (slot.getType() != EquipmentSlot.Type.HUMANOID_ARMOR) {
            return InteractionResult.PASS;
        }
        if (level().isClientSide) {
            return InteractionResult.CONSUME;
        }
        ItemStack worn = getItemBySlot(slot);
        if (player.hasInfiniteMaterials() && worn.isEmpty()) {
            setItemSlot(slot, held.copyWithCount(1));
        } else if (held.getCount() <= 1) {
            setItemSlot(slot, held);
            player.setItemInHand(hand, worn);
        } else if (worn.isEmpty()) {
            setItemSlot(slot, held.split(1));
        } else {
            return InteractionResult.FAIL; // a stack of pumpkins over a helmet: nowhere to put the helmet
        }
        return InteractionResult.SUCCESS;
    }

    public void openMenu(ServerPlayer player) {
        player.openMenu(new SimpleMenuProvider((id, inventory, p) -> new TrainingDummyMenu(id, inventory, this), getDisplayName()),
                buf -> buf.writeVarInt(getId()));
    }

    /** From its menu: gives the player the dummy (keeping its name) and everything it wore, and takes it away. */
    public void pickUp(ServerPlayer player) {
        if (isRemoved()) {
            return;
        }
        player.getInventory().placeItemBackInInventory(asItem());
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            ItemStack stack = getItemBySlot(slot);
            if (!stack.isEmpty()) {
                setItemSlot(slot, ItemStack.EMPTY);
                player.getInventory().placeItemBackInInventory(stack);
            }
        }
        playBreakSound();
        gameEvent(GameEvent.ENTITY_DIE, player);
        discard();
    }

    /** The dummy as an item, with its name if it has one. */
    private ItemStack asItem() {
        ItemStack stack = new ItemStack(ModItems.TRAINING_DUMMY.get());
        stack.set(DataComponents.CUSTOM_NAME, getCustomName());
        return stack;
    }

    @Override
    public ItemStack getPickResult() {
        return new ItemStack(ModItems.TRAINING_DUMMY.get());
    }

    // ---------------------------------------------------------------- hits

    /** /kill and the void: it drops itself and its armor and goes (as an armor stand does). Other hits land as usual. */
    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (isRemoved()) {
            return false;
        }
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            kill();
            return false;
        }
        return super.hurt(source, amount);
    }

    @Override
    public void kill() {
        if (level() instanceof ServerLevel && !isRemoved()) {
            Block.popResource(level(), blockPosition(), asItem());
            for (EquipmentSlot slot : EquipmentSlot.values()) {
                ItemStack stack = getItemBySlot(slot);
                if (!stack.isEmpty()) {
                    setItemSlot(slot, ItemStack.EMPTY);
                    Block.popResource(level(), blockPosition().above(), stack);
                }
            }
            playBreakSound();
        }
        remove(RemovalReason.KILLED);
        gameEvent(GameEvent.ENTITY_DIE);
    }

    private void playBreakSound() {
        level().playSound(null, getX(), getY(), getZ(), SoundEvents.ARMOR_STAND_BREAK, getSoundSource(), 1.0f, 1.0f);
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.ARMOR_STAND_HIT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.ARMOR_STAND_BREAK;
    }

    @Override
    public LivingEntity.Fallsounds getFallSounds() {
        return new LivingEntity.Fallsounds(SoundEvents.ARMOR_STAND_FALL, SoundEvents.ARMOR_STAND_FALL);
    }

    /** No drowning: a dummy dropped in water would only fill its replay with drowning hits. */
    @Override
    public boolean canDrownInFluidType(net.neoforged.neoforge.fluids.FluidType type) {
        return false;
    }

    @Override
    public boolean shouldDropExperience() {
        return false;
    }

    // ---------------------------------------------------------------- it stays put

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    protected void doPush(Entity entity) {
    }

    @Override
    protected void pushEntities() {
    }

    @Override
    public void push(double x, double y, double z) {
    }

    @Override
    public void push(Entity entity) {
    }

    @Override
    public void knockback(double strength, double x, double z) {
    }

    @Override
    public boolean isPushedByFluid() {
        return false;
    }

    /** It still falls, but nothing slides it along the ground (bad luck's trips and tumbles set the motion directly). */
    @Override
    public void setDeltaMovement(Vec3 motion) {
        super.setDeltaMovement(new Vec3(0, motion.y, 0));
    }

    /** It faces where it was placed: the body never turns after the head, nor the head after the body. */
    @Override
    protected float tickHeadTurn(float yRot, float animStep) {
        yBodyRotO = yRotO;
        yBodyRot = getYRot();
        return 0;
    }

    @Override
    public void setYBodyRot(float rotation) {
        yBodyRotO = yRotO = rotation;
        yHeadRotO = yHeadRot = rotation;
    }

    @Override
    public void setYHeadRot(float rotation) {
        yBodyRotO = yRotO = rotation;
        yHeadRotO = yHeadRot = rotation;
    }

    /** Its readouts float beside it and over it, and its arms reach past its hitbox: drawn while any of that shows. */
    @Override
    public AABB getBoundingBoxForCulling() {
        return getBoundingBox().inflate(2.0, 0.6, 2.0);
    }

    // ---------------------------------------------------------------- saving

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        ListTag armor = new ListTag();
        for (ItemStack stack : armorItems) {
            armor.add(stack.saveOptional(registryAccess()));
        }
        tag.put("ArmorItems", armor);
        ListTag hands = new ListTag();
        for (ItemStack stack : handItems) {
            hands.add(stack.saveOptional(registryAccess()));
        }
        tag.put("HandItems", hands);
        tag.putInt("ReplaySeconds", getReplaySeconds());
        tag.putBoolean("ShowReplay", showsReplay());
        tag.putBoolean("ShowTotal", showsTotal());
        tag.putFloat("TotalDamage", getTotal());
        tag.putBoolean("Chases", chases());
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains("ArmorItems", 9)) {
            ListTag armor = tag.getList("ArmorItems", 10);
            for (int i = 0; i < armorItems.size() && i < armor.size(); i++) {
                armorItems.set(i, ItemStack.parseOptional(registryAccess(), armor.getCompound(i)));
            }
        }
        if (tag.contains("HandItems", 9)) {
            ListTag hands = tag.getList("HandItems", 10);
            for (int i = 0; i < handItems.size() && i < hands.size(); i++) {
                handItems.set(i, ItemStack.parseOptional(registryAccess(), hands.getCompound(i)));
            }
        }
        if (tag.contains("ReplaySeconds")) {
            setReplaySeconds(tag.getInt("ReplaySeconds"));
        }
        if (tag.contains("ShowReplay")) {
            setShowsReplay(tag.getBoolean("ShowReplay"));
        }
        if (tag.contains("ShowTotal")) {
            setShowsTotal(tag.getBoolean("ShowTotal"));
        }
        entityData.set(DATA_TOTAL, tag.getFloat("TotalDamage"));
        setChases(tag.getBoolean("Chases"));
    }
}
