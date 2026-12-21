package com.forthefishking.item;

import com.forthefishking.core.MountMaterial;
import com.forthefishking.entity.SpecimenMountEntity;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.gameevent.GameEvent;

import java.util.List;

/**
 * Wall-mountable wooden/stone/gilded plaque item for displaying 3D scaled fish specimens.
 */
public class SpecimenMountItem extends Item {
    private final MountMaterial material;

    public SpecimenMountItem(MountMaterial material, Properties properties) {
        super(properties);
        this.material = material;
    }

    public MountMaterial material() {
        return material;
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Direction clickedFace = context.getClickedFace();
        if (clickedFace.getAxis().isVertical()) {
            return InteractionResult.FAIL;
        }

        Player player = context.getPlayer();
        BlockPos targetPos = context.getClickedPos().relative(clickedFace);
        ItemStack stack = context.getItemInHand();

        if (player != null && !player.mayUseItemAt(targetPos, clickedFace, stack)) {
            return InteractionResult.FAIL;
        }

        Level level = context.getLevel();
        if (!canPlaceAt(level, targetPos, clickedFace)) {
            return InteractionResult.FAIL;
        }

        return placeMountEntity(level, targetPos, clickedFace, player, stack);
    }

    protected boolean canPlaceAt(Level level, BlockPos pos, Direction facing) {
        BlockPos supportPos = pos.relative(facing.getOpposite());
        return level.getBlockState(supportPos).isFaceSturdy(level, supportPos, facing)
                && level.getBlockState(pos).canBeReplaced();
    }

    protected InteractionResult placeMountEntity(Level level, BlockPos pos, Direction facing, Player player, ItemStack stack) {
        SpecimenMountEntity mount = new SpecimenMountEntity(level, pos, facing, this.material);
        if (!mount.survives()) {
            return InteractionResult.FAIL;
        }

        if (!level.isClientSide()) {
            mount.playPlacementSound();
            level.gameEvent(player, GameEvent.ENTITY_PLACE, mount.position());
            level.addFreshEntity(mount);
            if (player == null || !player.getAbilities().instabuild) {
                stack.shrink(1);
            }
        }
        return InteractionResult.sidedSuccess(level.isClientSide());
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.forthefishking.mount.usage")
                .withStyle(ChatFormatting.GRAY));
    }
}
