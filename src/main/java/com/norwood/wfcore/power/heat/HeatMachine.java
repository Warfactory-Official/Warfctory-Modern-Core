package com.norwood.wfcore.power.heat;

import com.gregtechceu.gtceu.api.blockentity.BlockEntityCreationInfo;

import brachy.modularui.api.drawable.Text;
import brachy.modularui.api.widget.IWidget;
import brachy.modularui.value.sync.InteractionSyncHandler;
import brachy.modularui.value.sync.PanelSyncManager;
import brachy.modularui.widget.ParentWidget;
import brachy.modularui.widgets.ButtonWidget;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;

import com.norwood.wfcore.reactor.ReactorMachine;


/** Stands on, or is, a heating bed. */
public abstract class HeatMachine extends ReactorMachine implements DeskOwner {

    protected static final int SYNC_PERIOD = 10;

    private final int middle;
    /** Blocks above the ground. */
    public final int height;
    protected int age;

    @Override
    public DeskControl control() {
        return DeskControl.LEVER;
    }

    protected HeatMachine(BlockEntityCreationInfo info, String[][] slices, String hidden) {
        super(info, slices, hidden);
        middle = slices.length / 2;
        height = slices[0].length;
    }

    /** Ground centre of the footprint. */
    public BlockPos base() {
        return cell(middle, 0, middle);
    }

    @Override
    protected boolean isReacting() {
        return false;
    }

    @Override
    protected boolean inDanger() {
        return false;
    }

    @Override
    protected void melt(ServerLevel level) {}

    protected final void sync(String... fields) {
        for (String field : fields) {
            syncDataHolder.markClientSyncFieldDirty(field);
        }
    }

    protected static MutableComponent line(String key, Object... args) {
        return Component.translatable("wfcore.power.heat." + key, args);
    }

    protected static IWidget buttons(PanelSyncManager sync, String[] labels, Runnable... actions) {
        var row = new ParentWidget<>().size(164, 14);
        for (int i = 0; i < actions.length; i++) {
            Runnable action = actions[i];
            String label = labels[i];
            InteractionSyncHandler handler = new InteractionSyncHandler().setOnMousePressed(mouse -> {
                if (!sync.isClient()) action.run();
            });
            sync.syncValue("heat_button" + i, 0, handler);
            ButtonWidget<?> button = new ButtonWidget<>();
            button.pos(i * 44, 0).size(42, 14).syncHandler("heat_button" + i, 0);
            button.overlay(Text.str(label));
            row.child(button);
        }
        return row;
    }
}
