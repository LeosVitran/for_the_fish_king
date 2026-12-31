package com.forthefishking.menu;

import com.forthefishking.aquarium.AquariumBlockEntity;
import com.forthefishking.registry.ModBlocks;
import com.forthefishking.registry.ModMenus;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.jetbrains.annotations.Nullable;

/**
 * Lightweight management menu for {@link AquariumBlockEntity}.
 * Displays live aquarium geometry, habitat, aquascaping decor score, and fish roster with one-click extraction.
 */
public class AquariumMenu extends AbstractContainerMenu {
    private final BlockPos controllerPos;
    private final Level level;

    public AquariumMenu(int containerId, Inventory playerInventory, FriendlyByteBuf extraData) {
        this(containerId, playerInventory, extraData.readBlockPos());
    }

    public AquariumMenu(int containerId, Inventory playerInventory, BlockPos controllerPos) {
        super(ModMenus.AQUARIUM.get(), containerId);
        this.controllerPos = controllerPos.immutable();
        this.level = playerInventory.player.level();
    }

    public BlockPos getControllerPos() {
        return controllerPos;
    }

    @Nullable
    public AquariumBlockEntity getBlockEntity() {
        if (level == null || !level.isLoaded(controllerPos)) {
            return null;
        }
        BlockEntity be = level.getBlockEntity(controllerPos);
        return be instanceof AquariumBlockEntity aquarium ? aquarium : null;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        return ItemStack.EMPTY;
    }

    @Override
    public boolean stillValid(Player player) {
        if (level == null || !level.getBlockState(controllerPos).is(ModBlocks.AQUARIUM_CONTROLLER.get())) {
            return false;
        }
        return player.distanceToSqr(
                controllerPos.getX() + 0.5,
                controllerPos.getY() + 0.5,
                controllerPos.getZ() + 0.5
        ) <= 144.0; // Allow viewing from anywhere around a large 11x11 aquarium
    }
}
