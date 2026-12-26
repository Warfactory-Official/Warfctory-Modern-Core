package com.norwood.wfcore.rack;

import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.CommonHooks;

import org.jetbrains.annotations.Nullable;

import com.gregtechceu.gtceu.api.mui.factory.MachineUIFactory;
import com.gregtechceu.gtceu.utils.FormattingUtil;
import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.common.data.WFItems;
import com.wf.wflib.probe.api.ProbeAction;
import com.wf.wflib.probe.api.ProbeActions;
import com.wf.wflib.probe.api.ProbeContext;
import com.wf.wflib.probe.api.ProbeElement;
import com.wf.wflib.probe.api.ProbeInfo;
import com.wf.wflib.probe.api.ProbeInventory;
import com.wf.wflib.probe.api.ProbeNode;
import com.wf.wflib.probe.api.ProbeProviders;

/** Nodes on the display, each shelf and the cards of the open one. */
public final class RackProbe {

    private static final ResourceLocation SHELF = WFCore.id("rack_shelf"), CARD = WFCore.id("rack_card"),
            POWER = WFCore.id("rack_power"), SCREEN = WFCore.id("rack_screen"),
            SAFETY = WFCore.id("rack_safety");
    /** {@link #POWER} arg bits. */
    private static final int ON = 1, ROW = 2;
    /** {@link #CARD} arg: slot, then the {@link RackCard} to put in from {@link RackCard#ALL} + 1, 0 = take out. */
    private static final int SLOT_BITS = 4;
    private static final String KEY = "wfcore.rack.probe.", GUI = "wfcore.rack.gui.";
    private static final double EDGE = 0.05, RADIUS = 0.12;
    private static final int WARN = 0xFFE9A94F, DIM = 0xFFB8AEA3;

    private RackProbe() {}

    //////////////////// server ////////////////////

    /** Both sides, mod construction. */
    public static void registerCommon() {
        ProbeActions.registerBlock(SHELF, (player, level, pos, state, arg) -> {
            ServerRackMachine rack = rack(player, level, pos);
            if (rack == null || arg < 0 || arg >= RackAim.SHELVES) {
                return false;
            }
            rack.slide(player, arg);
            return true;
        });
        ProbeActions.registerBlock(CARD, (player, level, pos, state, arg) -> {
            ServerRackMachine rack = rack(player, level, pos);
            int slot = arg & (1 << SLOT_BITS) - 1, card = arg >> SLOT_BITS;
            return rack != null && slot < RackAim.SHELVES * RackAim.SLOTS && card >= 0 && card <= RackCard.ALL.size() &&
                    rack.swap(player, slot, card == 0 ? null : RackCard.ALL.get(card - 1));
        });
        ProbeActions.registerBlock(POWER, (player, level, pos, state, arg) -> {
            ServerRackMachine rack = rack(player, level, pos);
            if (rack == null) {
                return false;
            }
            for (ServerRackMachine member : (arg & ROW) == 0 ? List.of(rack) : rack.getRow()) {
                if (member == rack || rack(player, level, member.getBlockPos()) != null) {
                    member.setWorkingEnabled((arg & ON) != 0);
                }
            }
            return true;
        });
        ProbeActions.registerBlock(SAFETY, (player, level, pos, state, arg) -> {
            ServerRackMachine rack = rack(player, level, pos);
            if (rack == null) {
                return false;
            }
            rack.setSafe(arg == ON);
            return true;
        });
        ProbeActions.registerBlock(SCREEN, (player, level, pos, state, arg) -> {
            ServerRackMachine rack = rack(player, level, pos);
            if (rack == null) {
                return false;
            }
            MachineUIFactory.INSTANCE.open(player, rack);
            return true;
        });
    }

    /** Null also where {@code player} may not use blocks: probe actions fire no interaction event. */
    @Nullable
    private static ServerRackMachine rack(ServerPlayer player, Level level, BlockPos pos) {
        if (player.isSpectator() || !level.mayInteract(player, pos) ||
                !(level.getBlockEntity(pos) instanceof ServerRackMachine rack) || !rack.isFormed()) {
            return null;
        }
        var hit = new BlockHitResult(Vec3.atCenterOf(pos), rack.getFrontFacing(), pos, false);
        return CommonHooks.onRightClickBlock(player, InteractionHand.MAIN_HAND, pos, hit).isCanceled() ? null : rack;
    }

    //////////////////// client ////////////////////

    public static void registerClient() {
        ProbeProviders.addBlockNodes(WFCore.id("server_rack"), be -> be instanceof ServerRackMachine rack && rack.isFormed(),
                RackProbe::nodes, ProbeProviders.CAPABILITY_PRIORITY);
    }

    private static void nodes(List<ProbeNode> out, ProbeContext ctx, BlockEntity be) {
        ServerRackMachine rack = (ServerRackMachine) be;
        Player player = ctx.player();
        Vec3 eye = player.getEyePosition(ctx.partialTick());
        double reach = player.blockInteractionRange();
        if (ctx.hit().getType() != HitResult.Type.MISS) {
            reach = Math.min(reach, ctx.hit().getLocation().distanceTo(eye) + EDGE);
        }
        RackAim aim = aim(rack, eye, player.getViewVector(ctx.partialTick()), reach);
        BlockPos pos = rack.getBlockPos();
        var front = rack.getFrontFacing();
        node(out, rack, eye, aim, RackAim.DISPLAY, -1, RackAim.point(pos, front, third(aim, RackAim.DISPLAY), 6.5, 0.2),
                ServerRackGui.tone(rack.getStatus()), info -> display(info, rack));
        for (int k = 0; k < RackAim.SHELVES; k++) {
            int shelf = k, top = RackAim.SHELF_TOP + RackAim.SHELF_PITCH * k;
            float slide = rack.motion.slide[k], tilt = rack.motion.tilt[k];
            boolean open = rack.getOpenShelf() == k;
            node(out, rack, eye, aim, k, -1, RackAim.point(pos, front, k, tilt, third(aim, k), top + 3.5, slide + 0.2),
                    open ? WARN : ProbeNode.COLOUR, info -> shelf(info, rack, shelf));
            if (open && slide == RackAim.TRAVEL) {
                for (int i = 0; i < RackAim.SLOTS; i++) {
                    int slot = k * RackAim.SLOTS + i;
                    RackCard card = rack.getCard(slot);
                    node(out, rack, eye, aim, k, i, RackAim.point(pos, front, k, tilt, 8 + 15 * i, top + 0.5, slide / 2),
                            card == null ? DIM : ServerRackGui.colour(card.kind()), info -> card(info, ctx, rack, slot));
                }
            }
        }
    }

    /** Middle of the third looked at: a block before the rack may hide the others. */
    private static double third(@Nullable RackAim aim, int shelf) {
        return aim == null || aim.shelf() != shelf || aim.slot() >= 0 ? 24 : 8 + 16 * Math.clamp((int) (aim.x() / 16), 0, 2);
    }

    @Nullable
    private static RackAim aim(ServerRackMachine rack, Vec3 eye, Vec3 look, double reach) {
        return RackAim.at(rack.getBlockPos(), rack.getFrontFacing(), rack.motion.slide, rack.motion.tilt, eye, look, reach);
    }

    /** None where another piece of the rack stands before it. */
    private static void node(List<ProbeNode> out, ServerRackMachine rack, Vec3 eye, @Nullable RackAim aim, int shelf, int slot, Vec3 at,
                             int colour, Consumer<ProbeInfo> panel) {
        Vec3 to = at.subtract(eye);
        RackAim seen = aim(rack, eye, to.normalize(), to.length() + EDGE);
        if (seen != null && seen.shelf() == shelf) {
            out.add(new ProbeNode(shelf + ":" + slot, at, panel).colour(colour).radius(RADIUS)
                    .claimed(aim != null && aim.shelf() == shelf && aim.slot() == slot));
        }
    }

    private static void display(ProbeInfo info, ServerRackMachine rack) {
        ServerRackMachine.Status status = rack.getStatus();
        int tone = ServerRackGui.tone(status);
        info.title(rack.getDefinition().asStack().getHoverName());
        info.text(Component.translatable("wfcore.rack.status." + status.name().toLowerCase(Locale.ROOT)), tone);
        info.bar(rack.getLoad(), 110, tone, Component.translatable(GUI + "output", FormattingUtil.formatNumbers(rack.getOutput()),
                FormattingUtil.formatNumbers(rack.getCapacity())));
        info.entry(Component.translatable(KEY + "temperature"), Component.translatable(GUI + "temperature", rack.getTemperature()));
        info.text(Component.translatable(GUI + "full_load", Math.round(ServerRackGui.settles(rack))), DIM);
        if (!rack.isSafe()) {
            info.text(Component.translatable(KEY + "unsafe", (int) ServerRackMachine.EXPLODES), WARN);
        }
        String limit = ServerRackGui.limit(rack);
        if (!limit.equals("none") && !limit.equals("idle") && !limit.equals("critical")) {
            info.text(Component.translatable(GUI + "limit", Component.translatable(GUI + "limit." + limit)), limit.equals("hatch") ? WARN : tone);
            info.text(Component.translatable(GUI + "help." + limit), DIM);
        }
        List<ServerRackMachine> row = rack.getRow();
        if (row.size() > 1) {
            info.entry(Component.translatable(GUI + "row", row.size()), Component.translatable(GUI + "output",
                    FormattingUtil.formatNumbers(row.stream().mapToInt(ServerRackMachine::getOutput).sum()),
                    FormattingUtil.formatNumbers(row.stream().mapToInt(ServerRackMachine::getCapacity).sum())));
        }
        info.action(ProbeAction.of(SCREEN, Component.translatable(KEY + "details")));
        boolean off = status == ServerRackMachine.Status.OFF;
        info.action(ProbeAction.of(POWER, off ? ON : 0, Component.translatable(KEY + (off ? "turn_on" : "turn_off"))));
        if (row.size() > 1) {
            info.action(ProbeAction.of(POWER, ROW | (off ? ON : 0), Component.translatable(KEY + (off ? "row_on" : "row_off"))));
        }
        ProbeAction safety = ProbeAction.of(SAFETY, rack.isSafe() ? 0 : ON, Component.translatable(KEY + (rack.isSafe() ? "safety_off" : "safety_on")));
        info.action(rack.isSafe() ? safety.noted(Component.translatable(KEY + "safety_risk")) : safety);
    }

    private static void shelf(ProbeInfo info, ServerRackMachine rack, int shelf) {
        info.title(Component.translatable(KEY + "shelf", shelf + 1));
        for (int i = 0; i < RackAim.SLOTS; i++) {
            RackCard card = rack.getCard(shelf * RackAim.SLOTS + i);
            if (card == null) {
                info.text(Component.translatable(KEY + "socket"), DIM);
            } else {
                info.iconRow(WFItems.RACK_CARDS.get(card).asStack(), name(card));
            }
        }
        if (rack.getOpenShelf() == shelf) {
            info.text(Component.translatable(KEY + "paused"), WARN);
            info.action(ProbeAction.of(SHELF, shelf, Component.translatable(KEY + "in")));
        } else {
            ProbeAction out = ProbeAction.of(SHELF, shelf, Component.translatable(KEY + "out"));
            info.action(rack.blocked(shelf) ? out.unavailable(Component.translatable(KEY + "blocked")) : out);
        }
    }

    private static void card(ProbeInfo info, ProbeContext ctx, ServerRackMachine rack, int slot) {
        RackCard inside = rack.getCard(slot), held = RackCard.of(ctx.player().getMainHandItem());
        if (inside == null) {
            info.title(Component.translatable(KEY + "socket"));
        } else {
            info.title(name(inside)).titleIcon(ProbeElement.Icon.of(WFItems.RACK_CARDS.get(inside).asStack()));
            RackCardItem.stats(inside).forEach(info::text);
        }
        if (held != null && held != inside) {
            put(info, ctx, slot, inside, held);
        }
        if (inside != null) {
            info.action(ProbeAction.of(CARD, slot, Component.translatable(KEY + "take")));
        }
        for (RackCard card : RackCard.ALL) {
            if (card != held && card != inside && !ctx.find(stack -> RackCard.of(stack) == card).isEmpty()) {
                put(info, ctx, slot, inside, card);
            }
        }
        if (info.actions().isEmpty()) {
            info.action(ProbeAction.of(CARD, slot, Component.translatable(KEY + "put_any"))
                    .unavailable(Component.translatable(KEY + "none_carried")));
        }
    }

    private static void put(ProbeInfo info, ProbeContext ctx, int slot, @Nullable RackCard inside, RackCard card) {
        ItemStack stack = WFItems.RACK_CARDS.get(card).asStack();
        info.action(ProbeAction.of(CARD, slot | RackCard.ALL.indexOf(card) + 1 << SLOT_BITS,
                Component.translatable(KEY + (inside == null ? "put" : "swap"), name(card))).withIcon(ProbeElement.Icon.of(stack))
                .noted(Component.literal("x" + ProbeInventory.count(ctx.player(), carried -> RackCard.of(carried) == card))));
    }

    private static Component name(RackCard card) {
        return WFItems.RACK_CARDS.get(card).asStack().getHoverName();
    }
}
