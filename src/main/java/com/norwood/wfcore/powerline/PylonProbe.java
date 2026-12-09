package com.norwood.wfcore.powerline;

import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.utils.FormattingUtil;
import com.gregtechceu.gtceu.utils.GTUtil;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.powerline.client.PylonWiringPreview;
import com.wf.wflib.probe.api.ProbeAction;
import com.wf.wflib.probe.api.ProbeActions;
import com.wf.wflib.probe.api.ProbeContext;
import com.wf.wflib.probe.api.ProbeElement;
import com.wf.wflib.probe.api.ProbeInfo;
import com.wf.wflib.probe.api.ProbeInventory;
import com.wf.wflib.probe.api.ProbeNode;
import com.wf.wflib.probe.api.ProbeProviders;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Probe: pylon panel (per node: wire, GT stats, strands) + actions on the aimed node; aimed strand = world node.
 * Strand action arg = {@link PylonWiring#key} of the owner end; target = aimed cell.
 */
public final class PylonProbe {

    static final ResourceLocation STRING = WFCore.id("wire_string");
    static final ResourceLocation CUT_NODE = WFCore.id("wire_cut_node");
    static final ResourceLocation CUT_STRAND = WFCore.id("wire_cut_strand");

    private PylonProbe() {}

    @Nullable
    private static PylonBlockEntity pylon(Level level, BlockPos pos) {
        BlockPos core = PylonWiring.core(level, pos);
        return core != null && level.getBlockEntity(core) instanceof PylonBlockEntity p ? p : null;
    }

    /** Both sides, mod construction. */
    static void registerCommon() {
        ProbeActions.registerBlock(CUT_NODE, (player, level, pos, state, arg) -> {
            PylonBlockEntity p = pylon(level, pos);
            if (p == null || arg < 0 || arg > p.kind().nodes() || !ProbeInventory.has(player, PylonWiring::cutter)) {
                return false;
            }
            PylonWiring.cutNode(p, arg, player);
            return true;
        });
        ProbeActions.registerBlock(STRING, (player, level, pos, state, arg) -> {
            PylonBlockEntity p = pylon(level, pos);
            if (p == null || arg < 0 || arg > p.kind().nodes()) return false;
            Wire wire = PylonWiring.wire(ProbeInventory.find(player, s -> fits(s, p, arg, player, level)));
            if (wire == null) return false;
            PylonWiring.string(p, arg, wire, player);
            return true;
        });
        ProbeActions.registerBlock(CUT_STRAND, (player, level, pos, state, arg) -> {
            if (!ProbeInventory.has(player, PylonWiring::cutter)) return false;
            PylonWiring.Aim aim = PylonWiring.atCell(level, pos, arg);
            if (aim == null) return false;
            PylonWiring.cutSpan(level, aim, player);
            return true;
        });
    }

    /** Client setup. */
    public static void registerClient() {
        ProbeProviders.addBlocks(WFCore.id("pylon"), PowerLines::isPowerline, (info, ctx, state, pos, be) -> {
            PylonBlockEntity p = pylon(ctx.level(), pos);
            if (p != null) pylonPanel(info, ctx, p);
        }, ProbeProviders.CAPABILITY_PRIORITY);
        ProbeProviders.addWorldNodes(WFCore.id("wire_strands"), PylonProbe::strandNode, ProbeProviders.CAPABILITY_PRIORITY);
    }

    /** Wire a strand from {@code node} may use: the node's, else the pending span's, else any cable. */
    private static boolean fits(ItemStack stack, PylonBlockEntity p, int node, Player player, Level level) {
        Wire wire = PylonWiring.wire(stack);
        if (wire == null || (wire instanceof ShieldWire) != (node == p.kind().nodes())) return false;
        Wire run = p.nodeWire(node);
        if (run != null) return wire.equals(run);
        PylonWiring.Pending pending = level.isClientSide ? null : PylonWiring.pending(player, level);
        return pending == null || pending.wire() == wire.item();
    }

    static void stats(ProbeInfo info, Wire wire) {
        info.text(Component.translatable("wfcore.powerline.probe.sag_rating", (int) wire.strength()));
        if (wire instanceof ACConductor ac) {
            info.text(Component.translatable("wfcore.powerline.probe.ac_throughput",
                    FormattingUtil.formatNumbers(ac.throughput)));
            return;
        }
        if (!(wire instanceof Wire.Dc dc)) return;
        var p = dc.props();
        int tier = GTUtil.getTierByVoltage(p.getVoltage());
        if (p.isSuperconductor()) info.text(Component.translatable("gtceu.cable.superconductor", GTValues.VN[tier]));
        info.text(Component.translatable("gtceu.cable.voltage", FormattingUtil.formatNumbers(p.getVoltage()),
                GTValues.VNF[tier]));
        info.text(Component.translatable("gtceu.cable.amperage", FormattingUtil.formatNumbers(p.getAmperage())));
        info.text(Component.translatable("gtceu.cable.loss_per_block", FormattingUtil.formatNumbers(p.getLossPerBlock())));
    }

    private static Component xyz(BlockPos p) {
        return Component.translatable("wfcore.probe.xyz", p.getX(), p.getY(), p.getZ());
    }

    @Nullable
    private static ProbeElement cutterIcon(ProbeContext ctx) {
        ItemStack s = ctx.find(PylonWiring::cutter);
        return s.isEmpty() ? null : ProbeElement.Icon.of(s.copyWithCount(1));
    }

    private static Component needsCutter() {
        return Component.translatable("wfcore.probe.needs", Component.translatable("wfcore.probe.wire_cutter"));
    }

    private static void pylonPanel(ProbeInfo info, ProbeContext ctx, PylonBlockEntity p) {
        PylonKind kind = p.kind();
        info.text(Component.translatable("wfcore.powerline.tooltip.height", (int) kind.height()), 0xFFAAAAAA);
        int aimed = p.aimedNode(ctx.player().getEyePosition(ctx.partialTick()), ctx.player().getViewVector(ctx.partialTick()));
        List<Span> spans = p.spans();
        ProbeElement cutter = cutterIcon(ctx);
        if (p.arrester() > 0) info.text(Component.translatable("wfcore.powerline.probe.arrester", p.arrester()));
        if (!p.shielded()) info.text(Component.translatable("wfcore.powerline.probe.unshielded"));
        for (int node = 0; node <= kind.nodes(); node++) {
            boolean shield = node == kind.nodes();
            Wire wire = p.nodeWire(node);
            info.space(2);
            Component head = shield ? Component.translatable("wfcore.powerline.probe.node_shield")
                    : Component.translatable("wfcore.powerline.probe.node", node + 1);
            int colour = node == aimed ? 0xFFFFD44A : 0xFFDDDDDD;
            if (wire == null) {
                info.text(shield ? Component.translatable("wfcore.powerline.probe.node_shield_free")
                        : Component.translatable("wfcore.powerline.probe.node_free", node + 1), colour);
                continue;
            }
            info.add(ProbeElement.Row.of(ProbeElement.Icon.of(new ItemStack(wire.item())), ProbeElement.Text.of(
                    Component.translatable("wfcore.powerline.probe.node_wire", head, wire.label()), colour)));
            stats(info, wire);
            int strands = 0, metres = 0;
            for (Span s : spans) {
                if (s.node != node) continue;
                strands++;
                metres += s.length;
                info.entry(Component.translatable("wfcore.powerline.probe.strand", xyz(s.other), s.otherNode + 1),
                        Component.translatable("wfcore.probe.metres", s.length));
            }
            ProbeAction cut = ProbeAction.of(CUT_NODE, node, Component.translatable("wfcore.powerline.probe.cut_node",
                    node + 1, strands));
            info.action(cutter != null ? cut.withIcon(cutter).noted(Component.translatable("wfcore.probe.returns", metres))
                    : cut.unavailable(needsCutter()));
        }
        stringAction(info, ctx, p, aimed);
    }

    private static void stringAction(ProbeInfo info, ProbeContext ctx, PylonBlockEntity p, int node) {
        PendingWire pw = PylonWiringPreview.pending();
        BlockPos pos = p.getBlockPos();
        BlockPos pending = pw == null ? null : pw.core();
        if (pending != null && pending.equals(pos)) {
            info.action(ProbeAction.of(STRING, node, Component.translatable("wfcore.powerline.probe.cancel")));
            return;
        }
        Wire run = p.nodeWire(node);
        if (pending != null) {
            Wire w = Wire.load(pw.wire());
            if (w == null) return;
            int pendingNode = pw.node();
            ProbeAction finish = ProbeAction.of(STRING, node, Component.translatable("wfcore.powerline.probe.finish",
                    node + 1, xyz(pending), pendingNode + 1)).withIcon(ProbeElement.Icon.of(new ItemStack(w.item())));
            if (run != null && !run.equals(w)) {
                finish = finish.unavailable(Component.translatable("wfcore.powerline.node_wire", node + 1, run.label()));
            } else {
                finish = finish.noted(Component.translatable("wfcore.powerline.probe.from_pending"));
            }
            info.action(finish);
            return;
        }
        ItemStack carried = ctx.find(s -> fits(s, p, node, ctx.player(), ctx.level()));
        ProbeAction start = ProbeAction.of(STRING, node, Component.translatable("wfcore.powerline.probe.start", node + 1));
        info.action(carried.isEmpty()
                ? start.unavailable(Component.translatable("wfcore.probe.needs", run != null ? run.label()
                        : Component.translatable("wfcore.powerline.probe.any_wire")))
                : start.withIcon(ProbeElement.Icon.of(carried.copyWithCount(1))).noted(carried.getHoverName()));
    }

    /** Strand under the crosshair, nearer than the block hit. */
    private static void strandNode(List<ProbeNode> out, ProbeContext ctx) {
        Player player = ctx.player();
        Vec3 eye = player.getEyePosition(ctx.partialTick()), look = player.getViewVector(ctx.partialTick());
        double reach = player.blockInteractionRange();
        HitResult hit = ctx.hit();
        if (hit.getType() != HitResult.Type.MISS) reach = Math.min(reach, hit.getLocation().distanceTo(eye));
        PylonWiring.Aim aim = PylonWiring.aim(ctx.level(), eye, look, reach);
        if (aim == null) return;
        Span s = aim.span();
        int key = PylonWiring.key(aim.holder(), s);
        BlockPos cell = BlockPos.containing(aim.point());
        out.add(new ProbeNode("wire_strand:" + key, aim.point(), info -> strandPanel(info, ctx, aim, key))
                .target(cell)
                .claimed(true)
                .radius(0.25)
                .colour(s.wire.rgb()));
    }

    private static void strandPanel(ProbeInfo info, ProbeContext ctx, PylonWiring.Aim aim, int key) {
        Span s = aim.span();
        info.title(Component.translatable("wfcore.powerline.probe.span", s.wire.label()));
        info.titleIcon(ProbeElement.Icon.of(new ItemStack(s.wire.item())));
        stats(info, s.wire);
        info.entry(Component.translatable("wfcore.powerline.probe.sag"),
                Component.translatable("wfcore.probe.metres", String.format("%.1f", s.sag)));
        info.entry(Component.translatable("wfcore.probe.length"), Component.translatable("wfcore.probe.metres", s.length));
        info.entry(Component.translatable("wfcore.powerline.probe.loss"), Component.translatable("wfcore.powerline.probe.eu_t", s.loss));
        if (s.temperature() > SpanState.DEFAULT_TEMP) {
            info.entry(Component.translatable("wfcore.powerline.probe.temperature"),
                    Component.literal(FormattingUtil.formatTemperature(s.temperature())));
        }
        info.entry(Component.translatable("wfcore.probe.from"),
                Component.translatable("wfcore.powerline.probe.end", xyz(aim.holder()), s.node + 1));
        info.entry(Component.translatable("wfcore.probe.to_label"),
                Component.translatable("wfcore.powerline.probe.end", xyz(s.other), s.otherNode + 1));
        ProbeElement cutter = cutterIcon(ctx);
        ProbeAction cut = ProbeAction.of(CUT_STRAND, key, Component.translatable("wfcore.powerline.probe.cut_strand"));
        info.action(cutter != null ? cut.withIcon(cutter).noted(Component.translatable("wfcore.probe.returns", s.length))
                : cut.unavailable(needsCutter()));
    }
}
