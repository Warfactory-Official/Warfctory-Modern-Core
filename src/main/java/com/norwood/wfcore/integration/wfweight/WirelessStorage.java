package com.norwood.wfcore.integration.wfweight;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.AbstractContainerMenu;

import appeng.api.config.Actionable;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.KeyCounter;
import appeng.api.storage.MEStorage;
import appeng.helpers.WirelessTerminalMenuHost;
import appeng.menu.me.common.MEStorageMenu;

/** Network storage as a wireless terminal reaches it: weighted items listed, never moved. */
public record WirelessStorage(MEStorage network) implements MEStorage {

    public static boolean isWireless(AbstractContainerMenu menu) {
        return menu instanceof MEStorageMenu terminal && terminal.getHost() instanceof WirelessTerminalMenuHost;
    }

    private static boolean refused(AEKey what, IActionSource source) {
        if (!(what instanceof AEItemKey item) || !WeightGate.isWeighted(item.toStack())) {
            return false;
        }
        source.player().ifPresent(player -> player.displayClientMessage(
                Component.literal("Too heavy for a wireless terminal, haul it.").withStyle(ChatFormatting.RED), true));
        return true;
    }

    @Override
    public boolean isPreferredStorageFor(AEKey what, IActionSource source) {
        return network.isPreferredStorageFor(what, source);
    }

    @Override
    public long insert(AEKey what, long amount, Actionable mode, IActionSource source) {
        return refused(what, source) ? 0 : network.insert(what, amount, mode, source);
    }

    @Override
    public long extract(AEKey what, long amount, Actionable mode, IActionSource source) {
        return refused(what, source) ? 0 : network.extract(what, amount, mode, source);
    }

    @Override
    public void getAvailableStacks(KeyCounter out) {
        network.getAvailableStacks(out);
    }

    @Override
    public Component getDescription() {
        return network.getDescription();
    }
}
