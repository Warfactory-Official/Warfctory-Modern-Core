package com.norwood.wfcore.screen;

import java.util.List;

import com.gregtechceu.gtceu.api.machine.MetaMachine;
import com.gregtechceu.gtceu.api.machine.multiblock.MultiblockControllerMachine;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;

import org.jetbrains.annotations.Nullable;

/** Copies a machine's link; {@link ControlScreenBlock} reads it. */
public class UsbStickItem extends Item {

    public UsbStickItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult onItemUseFirst(ItemStack stack, UseOnContext context) {
        Player player = context.getPlayer();
        BlockPos pos = context.getClickedPos();
        if (player != null && context.getLevel().getBlockState(pos).getBlock() instanceof ControlScreenBlock) {
            if (!context.getLevel().isClientSide) plug(stack, player, ControlScreenBlock.leader(context.getLevel(), pos));
            return InteractionResult.sidedSuccess(context.getLevel().isClientSide);
        }
        MetaMachine machine = MetaMachine.getMachine(context.getLevel(), pos);
        if (player == null || !MachineScreens.has(machine)) {
            return InteractionResult.PASS;
        }
        if (context.getLevel().isClientSide) return InteractionResult.SUCCESS;
        if (machine instanceof MultiblockControllerMachine controller && !controller.isFormed()) {
            player.displayClientMessage(Component.translatable("wfcore.screen.stick.unformed"), true);
            return InteractionResult.CONSUME;
        }
        String name = context.getLevel().getBlockState(pos).getBlock().getDescriptionId();
        stack.set(ScreenContent.LINK.get(), new ScreenLink(GlobalPos.of(context.getLevel().dimension(), pos.immutable()), name));
        player.displayClientMessage(Component.translatable("wfcore.screen.stick.copied", Component.translatable(name)), true);
        return InteractionResult.CONSUME;
    }

    private static void plug(ItemStack stack, Player player, @Nullable ControlScreenBlockEntity screen) {
        ScreenLink link = stack.get(ScreenContent.LINK.get());
        if (screen == null) {
            ControlScreenBlock.say(player, "shape", ControlScreenBlock.MAX_WIDTH, ControlScreenBlock.MAX_HEIGHT);
        } else if (player.isShiftKeyDown()) {
            ScreenLink gone = screen.unlink();
            if (gone != null) ControlScreenBlock.say(player, "removed", Component.translatable(gone.name()));
        } else if (link == null) {
            ControlScreenBlock.say(player, "stick.empty");
        } else if (screen.link(link)) {
            ControlScreenBlock.say(player, "linked", Component.translatable(link.name()));
        } else if (!screen.links().contains(link)) {
            ControlScreenBlock.say(player, "full", ControlScreenBlockEntity.MOST_LINKS);
        }
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return stack.has(ScreenContent.LINK.get());
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        ScreenLink link = stack.get(ScreenContent.LINK.get());
        if (link != null) {
            tooltip.add(Component.translatable("wfcore.screen.stick.link", Component.translatable(link.name()),
                    link.at().pos().toShortString()).withStyle(ChatFormatting.GREEN));
        }
        tooltip.add(Component.translatable("wfcore.screen.stick.tooltip0").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("wfcore.screen.stick.tooltip1").withStyle(ChatFormatting.GRAY));
    }
}
