package com.reg21meme.jojo.menu;

import com.reg21meme.jojo.entity.TrainingDummy;
import com.reg21meme.jojo.registry.ModMenus;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/**
 * A Training Dummy's menu (crouch + right click on it): its four armor slots over the player's inventory, and its
 * settings, changed by the screen's buttons through {@link #clickMenuButton} (vanilla's menu button packet), so the
 * server makes every change. Slot positions match tools/training_dummy/make_training_dummy.py's menu background.
 */
public class TrainingDummyMenu extends AbstractContainerMenu {
    /** The buttons' ids. */
    public static final int REPLAY_SHORTER = 0;
    public static final int REPLAY_LONGER = 1;
    public static final int TOGGLE_REPLAY = 2;
    public static final int TOGGLE_TOTAL = 3;
    public static final int RESET = 4;
    public static final int PICK_UP = 5;
    public static final int TOGGLE_CHASE = 6;

    public static final int ARMOR_X = 8;
    public static final int ARMOR_Y = 8;
    public static final int INVENTORY_Y = 102;
    public static final int HOTBAR_Y = INVENTORY_Y + 58;

    private static final EquipmentSlot[] SLOTS = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
    private static final ResourceLocation[] EMPTY_ICONS = {InventoryMenu.EMPTY_ARMOR_SLOT_HELMET,
            InventoryMenu.EMPTY_ARMOR_SLOT_CHESTPLATE, InventoryMenu.EMPTY_ARMOR_SLOT_LEGGINGS, InventoryMenu.EMPTY_ARMOR_SLOT_BOOTS};
    private static final int ARMOR_SLOTS = 4;
    private static final int INVENTORY_END = ARMOR_SLOTS + 27;
    private static final int HOTBAR_END = INVENTORY_END + 9;

    @Nullable
    private final TrainingDummy dummy;

    /** The client's side: the dummy comes by its entity id. */
    public static TrainingDummyMenu fromNetwork(int id, Inventory inventory, RegistryFriendlyByteBuf buf) {
        Entity entity = inventory.player.level().getEntity(buf.readVarInt());
        return new TrainingDummyMenu(id, inventory, entity instanceof TrainingDummy dummy ? dummy : null);
    }

    public TrainingDummyMenu(int id, Inventory inventory, @Nullable TrainingDummy dummy) {
        super(ModMenus.TRAINING_DUMMY.get(), id);
        this.dummy = dummy;
        Container armor = dummy != null ? new Worn(dummy) : new SimpleContainer(ARMOR_SLOTS);
        for (int i = 0; i < ARMOR_SLOTS; i++) {
            addSlot(new ArmorSlot(armor, i, ARMOR_Y + 18 * i, SLOTS[i], dummy).setBackground(InventoryMenu.BLOCK_ATLAS, EMPTY_ICONS[i]));
        }
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(inventory, 9 + row * 9 + col, 8 + col * 18, INVENTORY_Y + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlot(new Slot(inventory, col, 8 + col * 18, HOTBAR_Y));
        }
    }

    @Nullable
    public TrainingDummy dummy() {
        return dummy;
    }

    @Override
    public boolean stillValid(Player player) {
        return dummy != null && dummy.isAlive() && player.distanceToSqr(dummy) <= 8 * 8;
    }

    @Override
    public boolean clickMenuButton(Player player, int id) {
        if (dummy == null || !dummy.isAlive()) {
            return false;
        }
        switch (id) {
            case REPLAY_SHORTER -> dummy.setReplaySeconds(TrainingDummy.stepReplaySeconds(dummy.getReplaySeconds(), -1));
            case REPLAY_LONGER -> dummy.setReplaySeconds(TrainingDummy.stepReplaySeconds(dummy.getReplaySeconds(), 1));
            case TOGGLE_REPLAY -> dummy.setShowsReplay(!dummy.showsReplay());
            case TOGGLE_TOTAL -> dummy.setShowsTotal(!dummy.showsTotal());
            case TOGGLE_CHASE -> dummy.setChases(!dummy.chases());
            case RESET -> dummy.resetDamage();
            case PICK_UP -> {
                if (player instanceof ServerPlayer serverPlayer) {
                    dummy.pickUp(serverPlayer);
                    serverPlayer.closeContainer();
                }
            }
            default -> {
                return false;
            }
        }
        return true;
    }

    /** Shift click: armor onto the dummy where it fits (if that slot is free), else between inventory and hotbar. */
    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = slots.get(index);
        if (!slot.hasItem()) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = slot.getItem();
        ItemStack before = stack.copy();
        if (index < ARMOR_SLOTS) {
            if (!moveItemStackTo(stack, ARMOR_SLOTS, HOTBAR_END, true)) {
                return ItemStack.EMPTY;
            }
        } else {
            int armor = armorSlotFor(stack);
            if (armor >= 0 && !slots.get(armor).hasItem()) {
                if (!moveItemStackTo(stack, armor, armor + 1, false)) {
                    return ItemStack.EMPTY;
                }
            } else if (index < INVENTORY_END) {
                if (!moveItemStackTo(stack, INVENTORY_END, HOTBAR_END, false)) {
                    return ItemStack.EMPTY;
                }
            } else if (!moveItemStackTo(stack, ARMOR_SLOTS, INVENTORY_END, false)) {
                return ItemStack.EMPTY;
            }
        }
        if (stack.isEmpty()) {
            slot.setByPlayer(ItemStack.EMPTY);
        } else {
            slot.setChanged();
        }
        if (stack.getCount() == before.getCount()) {
            return ItemStack.EMPTY;
        }
        slot.onTake(player, stack);
        return before;
    }

    private int armorSlotFor(ItemStack stack) {
        for (int i = 0; i < ARMOR_SLOTS; i++) {
            if (slots.get(i).mayPlace(stack)) {
                return i;
            }
        }
        return -1;
    }

    /** One of the dummy's armor slots: one piece, only what goes there (as for a player; no Curse of Binding lock). */
    private static final class ArmorSlot extends Slot {
        private final EquipmentSlot slot;
        @Nullable
        private final TrainingDummy dummy;

        ArmorSlot(Container container, int index, int y, EquipmentSlot slot, @Nullable TrainingDummy dummy) {
            super(container, index, ARMOR_X, y);
            this.slot = slot;
            this.dummy = dummy;
        }

        @Override
        public int getMaxStackSize() {
            return 1;
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            return dummy != null && stack.canEquip(slot, dummy);
        }
    }

    /** What the dummy wears, as a container: head, chest, legs, feet. */
    private record Worn(TrainingDummy dummy) implements Container {
        @Override
        public int getContainerSize() {
            return ARMOR_SLOTS;
        }

        @Override
        public boolean isEmpty() {
            for (EquipmentSlot slot : SLOTS) {
                if (!dummy.getItemBySlot(slot).isEmpty()) {
                    return false;
                }
            }
            return true;
        }

        @Override
        public ItemStack getItem(int index) {
            return dummy.getItemBySlot(SLOTS[index]);
        }

        @Override
        public ItemStack removeItem(int index, int count) {
            ItemStack worn = getItem(index);
            if (worn.isEmpty() || count <= 0) {
                return ItemStack.EMPTY;
            }
            ItemStack taken = worn.copyWithCount(Math.min(count, worn.getCount()));
            setItem(index, worn.copyWithCount(worn.getCount() - taken.getCount()));
            return taken;
        }

        @Override
        public ItemStack removeItemNoUpdate(int index) {
            ItemStack worn = getItem(index);
            setItem(index, ItemStack.EMPTY);
            return worn;
        }

        @Override
        public void setItem(int index, ItemStack stack) {
            dummy.setItemSlot(SLOTS[index], stack);
        }

        @Override
        public void setChanged() {
        }

        @Override
        public boolean stillValid(Player player) {
            return true;
        }

        @Override
        public void clearContent() {
            for (EquipmentSlot slot : SLOTS) {
                dummy.setItemSlot(slot, ItemStack.EMPTY);
            }
        }
    }
}
