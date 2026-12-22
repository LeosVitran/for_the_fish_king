package com.forthefishking.menu;

import com.forthefishking.item.FishSpecimenItem;
import com.forthefishking.item.SpecimenCaseItem;
import com.forthefishking.registry.ModMenus;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;

/**
 * 18-slot portable container menu for {@link SpecimenCaseItem}.
 * Strictly accepts only {@link FishSpecimenItem} and locks the held case slot to prevent duplication or self-nesting.
 */
public class SpecimenCaseMenu extends AbstractContainerMenu {
    public static final int CASE_ROWS = 2;
    public static final int CASE_COLS = 9;
    public static final int CASE_SLOTS = CASE_ROWS * CASE_COLS; // 18 slots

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

        // 18 Specimen Case slots (2 rows x 9 cols)
        for (int row = 0; row < CASE_ROWS; row++) {
            for (int col = 0; col < CASE_COLS; col++) {
                int index = col + row * CASE_COLS;
                int x = 8 + col * 18;
                int y = 18 + row * 18;
                this.addSlot(new SpecimenOnlySlot(this.caseContainer, index, x, y));
            }
        }

        // Player inventory (3 rows x 9 cols)
        int invY = 68;
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                int slotIndex = col + row * 9 + 9;
                int x = 8 + col * 18;
                int y = invY + row * 18;
                this.addSlot(new LockablePlayerSlot(playerInventory, slotIndex, x, y, slotIndex == lockedPlayerSlot));
            }
        }

        // Player hotbar (9 slots)
        int hotbarY = 126;
        for (int col = 0; col < 9; col++) {
            int x = 8 + col * 18;
            this.addSlot(new LockablePlayerSlot(playerInventory, col, x, hotbarY, col == lockedPlayerSlot));
        }
    }

    private static ItemStack resolveCaseStack(Inventory inv, int slot) {
        if (slot == Inventory.SLOT_OFFHAND) {
            return inv.offhand.getFirst();
        }
        if (slot >= 0 && slot < inv.items.size()) {
            return inv.items.get(slot);
        }
        return ItemStack.EMPTY;
    }

    private void loadFromCaseStack() {
        if (caseStack.isEmpty()) {
            return;
        }
        loadingContents = true;
        try {
            ItemContainerContents contents = caseStack.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY);
            NonNullList<ItemStack> loaded = NonNullList.withSize(CASE_SLOTS, ItemStack.EMPTY);
            contents.copyInto(loaded);
            for (int i = 0; i < CASE_SLOTS; i++) {
                caseContainer.setItem(i, loaded.get(i));
            }
        } finally {
            loadingContents = false;
        }
    }

    private void saveToCaseStack() {
        if (caseStack.isEmpty()) {
            return;
        }
        NonNullList<ItemStack> items = NonNullList.withSize(CASE_SLOTS, ItemStack.EMPTY);
        for (int i = 0; i < CASE_SLOTS; i++) {
            items.set(i, caseContainer.getItem(i).copy());
        }
        caseStack.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(items));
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
            slot.setByPlayer(ItemStack.EMPTY);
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
