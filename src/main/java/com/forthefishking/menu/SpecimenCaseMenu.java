package com.forthefishking.menu;

import com.forthefishking.item.FishSpecimenItem;
import com.forthefishking.item.SpecimenCaseItem;
import com.forthefishking.registry.ModMenus;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * 18-slot portable container menu for {@link SpecimenCaseItem} (1.19.2 Forge NBT-backed).
 */
public class SpecimenCaseMenu extends AbstractContainerMenu {
    public static final int CASE_ROWS = 2;
    public static final int CASE_COLS = 9;
    public static final int CASE_SLOTS = CASE_ROWS * CASE_COLS;
    private static final String TAG_ITEMS = "SpecimenItems";

    private final ItemStack caseStack;
    private final int lockedPlayerSlot;
    private final SimpleContainer caseContainer;
    private boolean loadingContents;

    public SpecimenCaseMenu(int containerId, Inventory playerInventory, FriendlyByteBuf extraData) {
        this(containerId, playerInventory, extraData.readVarInt());
    }

    public SpecimenCaseMenu(int containerId, Inventory playerInventory, int lockedPlayerSlot) {
        super(ModMenus.SPECIMEN_CASE.get(), containerId);
        this.lockedPlayerSlot = lockedPlayerSlot;
        this.caseStack = resolveCaseStack(playerInventory, lockedPlayerSlot);
        this.caseContainer = new SimpleContainer(CASE_SLOTS) {
            @Override
            public void setChanged() {
                super.setChanged();
                if (!loadingContents) {
                    saveToCaseStack();
                }
            }
        };

        loadFromCaseStack();

        for (int row = 0; row < CASE_ROWS; row++) {
            for (int col = 0; col < CASE_COLS; col++) {
                int index = col + row * CASE_COLS;
                int x = 8 + col * 18;
                int y = 18 + row * 18;
                this.addSlot(new SpecimenOnlySlot(this.caseContainer, index, x, y));
            }
        }

        int invY = 68;
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                int slotIndex = col + row * 9 + 9;
                int x = 8 + col * 18;
                int y = invY + row * 18;
                this.addSlot(new LockablePlayerSlot(playerInventory, slotIndex, x, y, slotIndex == lockedPlayerSlot));
            }
        }

        int hotbarY = 126;
        for (int col = 0; col < 9; col++) {
            int x = 8 + col * 18;
            this.addSlot(new LockablePlayerSlot(playerInventory, col, x, hotbarY, col == lockedPlayerSlot));
        }
    }

    public static List<ItemStack> readNonEmptyItems(ItemStack caseStack) {
        List<ItemStack> result = new ArrayList<>();
        if (caseStack == null || caseStack.isEmpty() || !caseStack.hasTag()) {
            return result;
        }
        CompoundTag tag = caseStack.getTag();
        if (tag == null || !tag.contains(TAG_ITEMS, Tag.TAG_LIST)) {
            return result;
        }
        ListTag list = tag.getList(TAG_ITEMS, Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            ItemStack item = ItemStack.of(list.getCompound(i));
            if (!item.isEmpty()) {
                result.add(item);
            }
        }
        return result;
    }

    private static ItemStack resolveCaseStack(Inventory inv, int slot) {
        if (slot == Inventory.SLOT_OFFHAND) {
            return inv.offhand.get(0);
        }
        if (slot >= 0 && slot < inv.items.size()) {
            return inv.items.get(slot);
        }
        return ItemStack.EMPTY;
    }

    private void loadFromCaseStack() {
        if (caseStack.isEmpty() || !caseStack.hasTag()) {
            return;
        }
        CompoundTag tag = caseStack.getTag();
        if (tag == null || !tag.contains(TAG_ITEMS, Tag.TAG_LIST)) {
            return;
        }
        loadingContents = true;
        try {
            ListTag list = tag.getList(TAG_ITEMS, Tag.TAG_COMPOUND);
            for (int i = 0; i < list.size(); i++) {
                CompoundTag slotTag = list.getCompound(i);
                int slotIdx = slotTag.getByte("Slot") & 255;
                if (slotIdx < CASE_SLOTS) {
                    caseContainer.setItem(slotIdx, ItemStack.of(slotTag));
                }
            }
        } finally {
            loadingContents = false;
        }
    }

    private void saveToCaseStack() {
        if (caseStack.isEmpty()) {
            return;
        }
        ListTag list = new ListTag();
        for (int i = 0; i < CASE_SLOTS; i++) {
            ItemStack item = caseContainer.getItem(i);
            if (!item.isEmpty()) {
                CompoundTag slotTag = new CompoundTag();
                slotTag.putByte("Slot", (byte) i);
                item.save(slotTag);
                list.add(slotTag);
            }
        }
        caseStack.getOrCreateTag().put(TAG_ITEMS, list);
    }

    @Override
    public void clicked(int slotId, int button, ClickType clickType, Player player) {
        if (clickType == ClickType.SWAP) {
            if (button == lockedPlayerSlot || (lockedPlayerSlot == Inventory.SLOT_OFFHAND && button == 40)) {
                return;
            }
        }
        if (slotId >= 0 && slotId < this.slots.size()) {
            Slot slot = this.slots.get(slotId);
            if (slot instanceof LockablePlayerSlot lockable && lockable.locked) {
                return;
            }
        }
        super.clicked(slotId, button, clickType, player);
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = this.slots.get(index);
        if (!slot.hasItem()) {
            return ItemStack.EMPTY;
        }
        if (slot instanceof LockablePlayerSlot lockable && lockable.locked) {
            return ItemStack.EMPTY;
        }

        ItemStack stack = slot.getItem();
        ItemStack copy = stack.copy();

        if (index < CASE_SLOTS) {
            if (!this.moveItemStackTo(stack, CASE_SLOTS, this.slots.size(), true)) {
                return ItemStack.EMPTY;
            }
        } else {
            if (!(stack.getItem() instanceof FishSpecimenItem)) {
                return ItemStack.EMPTY;
            }
            if (!this.moveItemStackTo(stack, 0, CASE_SLOTS, false)) {
                return ItemStack.EMPTY;
            }
        }

        if (stack.isEmpty()) {
            slot.set(ItemStack.EMPTY);
        } else {
            slot.setChanged();
        }
        saveToCaseStack();
        return copy;
    }

    @Override
    public boolean stillValid(Player player) {
        ItemStack liveStack = resolveCaseStack(player.getInventory(), lockedPlayerSlot);
        return !caseStack.isEmpty()
                && liveStack == caseStack
                && caseStack.getItem() instanceof SpecimenCaseItem;
    }

    @Override
    public void removed(Player player) {
        super.removed(player);
        saveToCaseStack();
    }

    private static final class SpecimenOnlySlot extends Slot {
        SpecimenOnlySlot(Container container, int slot, int x, int y) {
            super(container, slot, x, y);
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            return stack.getItem() instanceof FishSpecimenItem;
        }

        @Override
        public int getMaxStackSize() {
            return 1;
        }
    }

    private static final class LockablePlayerSlot extends Slot {
        final boolean locked;

        LockablePlayerSlot(Container container, int slot, int x, int y, boolean locked) {
            super(container, slot, x, y);
            this.locked = locked;
        }

        @Override
        public boolean mayPickup(Player player) {
            return !locked;
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            return !locked;
        }
    }
}
