package com.norwood.wfcore.power.storage;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;

import com.gregtechceu.gtceu.api.machine.MetaMachine;
import com.gregtechceu.gtceu.common.machine.multiblock.electric.PowerSubstationMachine;

import java.util.List;

/** Crafted with a worn battery, or used on a Power Substation controller. */
public class RefurbishKitItem extends Item {

    public RefurbishKitItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult onItemUseFirst(ItemStack stack, UseOnContext context) {
        if (!(MetaMachine.getMachine(context.getLevel(), context.getClickedPos()) instanceof PowerSubstationMachine substation)) {
            return InteractionResult.PASS;
        }
        Player player = context.getPlayer();
        if (player == null) return InteractionResult.PASS;
        if (context.getLevel().isClientSide) return InteractionResult.SUCCESS;
        refurbish(substation, player);
        return InteractionResult.CONSUME;
    }

    /** Takes the kits from {@code player} and refurbishes every capacitor, or tells them why not. */
    public boolean refurbish(PowerSubstationMachine substation, Player player) {
        SubstationBank bank = (SubstationBank) substation.getEnergyBank();
        if (!substation.isFormed()) return refuse(player, "unformed", 0);
        bank.wfcore$settle();
        if (bank.wfcore$wear().values().stream().noneMatch(wear -> wear.wear() > 0)) return refuse(player, "unworn", 0);
        int needed = bank.wfcore$blocks() * StorageTuning.KITS_PER_BLOCK.asInt();
        if (!player.hasInfiniteMaterials()) {
            Inventory inventory = player.getInventory();
            if (inventory.countItem(this) < needed) return refuse(player, "kits", needed);
            int left = needed;
            for (int i = 0; i < inventory.getContainerSize() && left > 0; i++) {
                ItemStack slot = inventory.getItem(i);
                if (!slot.is(this)) continue;
                int taken = Math.min(left, slot.getCount());
                slot.shrink(taken);
                left -= taken;
            }
        }
        bank.wfcore$refurbish();
        player.displayClientMessage(Component.translatable("wfcore.power.storage.refurbished"), true);
        return true;
    }

    private static boolean refuse(Player player, String why, int count) {
        player.displayClientMessage(Component.translatable("wfcore.power.storage.refurbish." + why, count), true);
        return false;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("wfcore.power.storage.kit.tooltip0").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("wfcore.power.storage.kit.tooltip1",
                Math.round(StorageTuning.REFURBISH_LOSS.get() * 100)).withStyle(ChatFormatting.GRAY));
    }
}
