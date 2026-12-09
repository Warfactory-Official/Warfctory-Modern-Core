package com.norwood.wfcore.pipeline;

import com.gregtechceu.gtceu.api.data.chemical.material.properties.FluidPipeProperties;
import com.gregtechceu.gtceu.api.transfer.fluid.CustomFluidTank;
import com.gregtechceu.gtceu.common.block.FluidPipeBlock;
import com.gregtechceu.gtceu.common.blockentity.FluidPipeBlockEntity;
import com.gregtechceu.gtceu.utils.FormattingUtil;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;
import net.neoforged.neoforge.fluids.FluidStack;

import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.pipeline.client.PipeRunPreview;
import com.wf.wflib.probe.api.ProbeAction;
import com.wf.wflib.probe.api.ProbeActions;
import com.wf.wflib.probe.api.ProbeContext;
import com.wf.wflib.probe.api.ProbeElement;
import com.wf.wflib.probe.api.ProbeInfo;
import com.wf.wflib.probe.api.ProbeInventory;
import com.wf.wflib.probe.api.ProbeNode;
import com.wf.wflib.probe.api.ProbeProviders;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Probe: end panel (anchor or GT fluid pipe: pipe, GT stats, contents, connections) + actions; aimed run = world
 * node at the crosshair. Span action arg = {@link PipeLinking#key}; target = end, or the aimed cell for a run node.
 */
public final class PipeProbe {

    static final ResourceLocation SHUT = WFCore.id("pipe_shut");
    static final ResourceLocation LAY = WFCore.id("pipe_lay");
    static final ResourceLocation TAKE_DOWN = WFCore.id("pipe_take_down");
    static final ResourceLocation INSERT = WFCore.id("pipe_insert");

    private static final int ICON = 9;

    private PipeProbe() {}

    /** Both sides, mod construction. */
    static void registerCommon() {
        ProbeActions.registerBlock(SHUT, (player, level, pos, state, arg) -> {
            if (!(level.getBlockEntity(pos) instanceof PipeAnchorBlockEntity a)) return false;
            if (!ProbeInventory.has(player, PipeLinking::mallet)) return false;
            PipeLinking.toggleShut(a, player);
            return true;
        });
        ProbeActions.registerBlock(LAY, (player, level, pos, state, arg) -> {
            if (!PipeEnd.endable(level, pos)) return false;
            FluidPipeBlock pipe = PipeLinking.pipe(ProbeInventory.find(player, s -> fits(s, level, pos, player)));
            if (pipe == null) return false;
            PipeLinking.lay(level, pos, pipe, player);
            return true;
        });
        ProbeActions.registerBlock(TAKE_DOWN, (player, level, pos, state, arg) -> {
            if (!ProbeInventory.has(player, PipeLinking::wrench)) return false;
            PipeLinking.Aim aim = aim(level, pos, arg);
            if (aim == null) return false;
            PipeLinking.takeDown(level, aim, player);
            return true;
        });
        ProbeActions.registerBlock(INSERT, (player, level, pos, state, arg) -> {
            ItemStack anchors = ProbeInventory.find(player, PipeLinking::anchorItem);
            PipeLinking.Aim aim = PipeLinking.atCell(level, pos, arg);
            if (aim == null || anchors.isEmpty() && !player.getAbilities().instabuild) return false;
            PipeLinking.insertAnchor(level, aim, player, anchors);
            return true;
        });
        ProbeProviders.addBlockData(WFCore.id("pipe_end"), PipeProbe::isEnd, PipeProbe::data,
                ProbeProviders.CAPABILITY_PRIORITY);
    }

    private static boolean isEnd(BlockState state) {
        return state.is(Pipelines.ANCHOR.get()) || state.getBlock() instanceof FluidPipeBlock;
    }

    /** Client setup. */
    public static void registerClient() {
        ProbeProviders.addBlocks(WFCore.id("pipe_end"), PipeProbe::isEnd, (info, ctx, state, pos, be) -> {
            if (PipeEnd.endable(ctx.level(), pos)) endPanel(info, ctx, pos, be);
        }, ProbeProviders.CAPABILITY_PRIORITY);
        ProbeProviders.addWorldNodes(WFCore.id("pipe_runs"), PipeProbe::runNode, ProbeProviders.CAPABILITY_PRIORITY);
    }

    /** End target: span {@code key} of that end; else run through cell {@code pos}. */
    @Nullable
    private static PipeLinking.Aim aim(Level level, BlockPos pos, int key) {
        PipeEnd a = PipeEnd.of(level.getBlockEntity(pos));
        if (a == null) return PipeLinking.atCell(level, pos, key);
        for (PipeSpan s : a.spans()) {
            boolean own = PipeSpan.owner(pos, s.other);
            BlockPos owner = own ? pos : s.other, other = own ? s.other : pos;
            if (PipeLinking.key(owner, other) == key) {
                return new PipeLinking.Aim(owner, other, PipeSpan.mount(pos).lerp(PipeSpan.mount(s.other), 0.5), 0);
            }
        }
        return null;
    }

    /** Pipe a run here may use: the end's, else the pending run's, else any. */
    private static boolean fits(ItemStack stack, Level level, BlockPos pos, Player player) {
        FluidPipeBlock pipe = PipeLinking.pipe(stack);
        if (pipe == null) return false;
        FluidPipeBlock required = PipeEnd.requiredAt(level, pos);
        if (required != null) return pipe == required;
        FluidPipeBlock pending = level.isClientSide ? null : PipeLinking.pendingPipe(player, level);
        return pending == null || pending == pipe;
    }

    /** {@code channels}: host tanks by channel, empties kept; {@code runs}: owned runs, fluids summed by kind. */
    private static void data(CompoundTag data, ServerPlayer player, Level level, BlockPos pos,
                             BlockState state, @Nullable BlockEntity be) {
        PipeEnd a = PipeEnd.of(be);
        ListTag channels = new ListTag();
        int capacity = 0;
        if (be instanceof FluidPipeBlockEntity gt) {
            for (CustomFluidTank t : gt.getFluidTanks()) channels.add(t.getFluid().saveOptional(level.registryAccess()));
            capacity = gt.getFluidTanks()[0].getCapacity();
        } else if (a != null && a.hubNode() != null) {
            PipeNode hub = a.hubNode();
            for (FluidStack t : hub.tanks) channels.add(t.saveOptional(level.registryAccess()));
            capacity = hub.capacity();
        }
        data.put("channels", channels);
        data.putInt("capacity", capacity);
        if (a == null) return;
        ListTag runs = new ListTag();
        for (PipeSpan s : a.spans()) {
            if (s.segments == null) continue;
            List<FluidStack> sum = new ArrayList<>();
            for (PipeNode n : s.segments) for (FluidStack t : n.tanks) add(sum, t);
            if (s.face != null) for (FluidStack t : s.face.tanks) add(sum, t);
            CompoundTag run = new CompoundTag();
            run.putLong("to", s.other.asLong());
            ListTag fluids = new ListTag();
            for (FluidStack f : sum) fluids.add(f.save(level.registryAccess()));
            run.put("fluids", fluids);
            runs.add(run);
        }
        data.put("runs", runs);
    }

    private static void add(List<FluidStack> sum, FluidStack t) {
        if (t.isEmpty()) return;
        for (int i = 0; i < sum.size(); i++) {
            FluidStack f = sum.get(i);
            if (FluidStack.isSameFluidSameComponents(f, t)) {
                sum.set(i, f.copyWithAmount(f.getAmount() + t.getAmount()));
                return;
            }
        }
        sum.add(t.copy());
    }

    static void stats(ProbeInfo info, FluidPipeBlock pipe) {
        FluidPipeProperties p = PipeEnd.properties(pipe);
        info.text(Component.translatable("gtceu.universal.tooltip.fluid_transfer_rate", p.getThroughput()));
        info.text(Component.translatable("gtceu.fluid_pipe.max_temperature",
                FormattingUtil.formatTemperature(p.getMaxFluidTemperature())));
        if (p.getChannels() > 1) info.text(Component.translatable("gtceu.fluid_pipe.channels", p.getChannels()));
        info.text(Component.translatable(p.isGasProof() ? "gtceu.fluid_pipe.gas_proof" : "gtceu.fluid_pipe.not_gas_proof"));
        if (p.isAcidProof()) info.text(Component.translatable("gtceu.fluid_pipe.acid_proof"));
        if (p.isCryoProof()) info.text(Component.translatable("gtceu.fluid_pipe.cryo_proof"));
        if (p.isPlasmaProof()) info.text(Component.translatable("gtceu.fluid_pipe.plasma_proof"));
    }

    private static Component xyz(BlockPos p) {
        return Component.translatable("wfcore.probe.xyz", p.getX(), p.getY(), p.getZ());
    }

    private static void endPanel(ProbeInfo info, ProbeContext ctx, BlockPos pos, @Nullable BlockEntity be) {
        PipeAnchorBlockEntity anchor = be instanceof PipeAnchorBlockEntity x ? x : null;
        PipeEnd a = PipeEnd.of(be);
        List<PipeSpan> spans = a == null ? List.of() : a.spans();
        CompoundTag data = ctx.data();
        if (anchor != null) {
            FluidPipeBlock pipe = anchor.pipe();
            if (pipe == null) {
                info.text(Component.translatable("wfcore.pipeline.probe.unbound"), 0xFFAAAAAA);
            } else {
                info.iconRow(new ItemStack(pipe), pipe.getName());
                stats(info, pipe);
            }
            info.entry(Component.translatable("wfcore.pipeline.probe.state"),
                    Component.translatable(anchor.shut() ? "wfcore.pipeline.probe.shut" : "wfcore.pipeline.probe.open"));
        }
        if (ctx.hasData()) channels(info, ctx, data);
        ListTag runData = ctx.hasData() ? data.getList("runs", Tag.TAG_COMPOUND) : new ListTag();
        if (!spans.isEmpty()) {
            info.space(2);
            info.text(Component.translatable("wfcore.pipeline.probe.runs", spans.size()), 0xFFFFD44A);
        }
        for (PipeSpan s : spans) {
            info.entry(Component.translatable("wfcore.probe.to", xyz(s.other)),
                    Component.translatable("wfcore.probe.metres", s.length));
            for (int i = 0; i < runData.size(); i++) {
                CompoundTag run = runData.getCompound(i);
                if (run.getLong("to") != s.other.asLong()) continue;
                ListTag fluids = run.getList("fluids", Tag.TAG_COMPOUND);
                for (int j = 0; j < fluids.size(); j++) {
                    FluidStack f = FluidStack.parseOptional(ctx.level().registryAccess(), fluids.getCompound(j));
                    info.entry(Component.literal("  ").append(f.getHoverName()),
                            Component.translatable("wfcore.probe.mb", f.getAmount()));
                }
            }
        }

        if (anchor != null) {
            ProbeElement mallet = icon(ctx, PipeLinking::mallet);
            ProbeAction shut = ProbeAction.of(SHUT, Component.translatable(anchor.shut() ? "wfcore.pipeline.probe.do_open"
                    : "wfcore.pipeline.probe.do_shut"));
            info.action(mallet != null ? shut.withIcon(mallet)
                    : shut.unavailable(Component.translatable("wfcore.probe.needs", Component.translatable("wfcore.probe.soft_mallet"))));
        }

        layAction(info, ctx, pos);

        ProbeElement wrench = icon(ctx, PipeLinking::wrench);
        for (PipeSpan s : spans) {
            boolean own = PipeSpan.owner(pos, s.other);
            int key = PipeLinking.key(own ? pos : s.other, own ? s.other : pos);
            ProbeAction take = ProbeAction.of(TAKE_DOWN, key, Component.translatable("wfcore.pipeline.probe.take_down_to",
                    xyz(s.other)));
            info.action(wrench != null ? take.withIcon(wrench).noted(Component.translatable("wfcore.probe.returns", s.length))
                    : take.unavailable(Component.translatable("wfcore.probe.needs", Component.translatable("wfcore.probe.wrench"))));
        }
    }

    private static void layAction(ProbeInfo info, ProbeContext ctx, BlockPos pos) {
        PendingRun run = PipeRunPreview.pending();
        BlockPos pending = run == null ? null : run.at();
        if (pending != null && pending.equals(pos)) {
            info.action(ProbeAction.of(LAY, Component.translatable("wfcore.pipeline.probe.cancel")));
            return;
        }
        FluidPipeBlock want = PipeEnd.requiredAt(ctx.level(), pos);
        if (pending != null) {
            FluidPipeBlock p = BuiltInRegistries.BLOCK.get(run.pipe()) instanceof FluidPipeBlock f ? f : null;
            if (p == null) return;
            int length = PipeLinking.length(pending, pos);
            ProbeAction finish = ProbeAction.of(LAY, Component.translatable("wfcore.pipeline.probe.finish", xyz(pending)))
                    .withIcon(ProbeElement.Icon.of(new ItemStack(p)));
            int carried = ProbeInventory.count(ctx.player(), s -> s.is(p.asItem()));
            if (want != null && want != p) {
                finish = finish.unavailable(Component.translatable("wfcore.pipeline.pipe_mismatch", want.getName()));
            } else if (!ctx.player().getAbilities().instabuild && carried < length) {
                finish = finish.unavailable(Component.translatable("wfcore.pipeline.need", length, p.getName()));
            } else {
                finish = finish.noted(Component.translatable("wfcore.probe.costs", length));
            }
            info.action(finish);
            return;
        }
        ItemStack carried = ctx.find(s -> fits(s, ctx.level(), pos, ctx.player()));
        ProbeAction start = ProbeAction.of(LAY, Component.translatable("wfcore.pipeline.probe.start"));
        if (!carried.isEmpty()) {
            info.action(start.withIcon(ProbeElement.Icon.of(carried.copyWithCount(1))).noted(carried.getHoverName()));
        } else {
            info.action(start.unavailable(Component.translatable("wfcore.probe.needs", want != null ? want.getName()
                    : Component.translatable("wfcore.pipeline.probe.any_pipe"))));
        }
    }

    /** Row per channel: fluid still sprite + fill; multi-channel => header used/total + index, empties hidden. */
    private static void channels(ProbeInfo info, ProbeContext ctx, CompoundTag data) {
        ListTag channels = data.getList("channels", Tag.TAG_COMPOUND);
        int capacity = data.getInt("capacity");
        if (channels.isEmpty() || capacity <= 0) return;
        List<FluidStack> fluids = new ArrayList<>();
        int used = 0;
        for (int i = 0; i < channels.size(); i++) {
            FluidStack f = FluidStack.parseOptional(ctx.level().registryAccess(), channels.getCompound(i));
            fluids.add(f);
            if (!f.isEmpty()) used++;
        }
        boolean multi = fluids.size() > 1;
        if (multi) {
            info.entry(Component.translatable("wfcore.pipeline.probe.channels"),
                    Component.translatable("wfcore.pipeline.probe.channels_used", used, fluids.size()));
        }
        for (int i = 0; i < fluids.size(); i++) {
            FluidStack f = fluids.get(i);
            if (multi && f.isEmpty()) continue;
            Component name = f.isEmpty() ? Component.translatable("wfcore.pipeline.probe.empty") : f.getHoverName();
            Component line = Component.translatable("wfcore.pipeline.probe.channel_fill", name, f.getAmount(), capacity);
            if (multi) line = Component.translatable("wfcore.pipeline.probe.channel", i + 1, line);
            if (f.isEmpty()) {
                info.text(line, 0xFFAAAAAA);
                continue;
            }
            IClientFluidTypeExtensions ext = IClientFluidTypeExtensions.of(f.getFluid());
            info.row(new ProbeElement.AtlasSprite(InventoryMenu.BLOCK_ATLAS, ext.getStillTexture(f), ICON, ICON,
                    0xFF000000 | ext.getTintColor(f)), ProbeElement.Text.of(line));
        }
    }

    @Nullable
    private static ProbeElement icon(ProbeContext ctx, java.util.function.Predicate<ItemStack> tool) {
        ItemStack s = ctx.find(tool);
        return s.isEmpty() ? null : ProbeElement.Icon.of(s.copyWithCount(1));
    }

    /** Run under the crosshair, nearer than the block hit. */
    private static void runNode(List<ProbeNode> out, ProbeContext ctx) {
        Player player = ctx.player();
        Level level = ctx.level();
        Vec3 eye = player.getEyePosition(ctx.partialTick()), look = player.getViewVector(ctx.partialTick());
        double reach = player.blockInteractionRange();
        HitResult hit = ctx.hit();
        if (hit.getType() != HitResult.Type.MISS) reach = Math.min(reach, hit.getLocation().distanceTo(eye));
        PipeLinking.Aim aim = PipeLinking.aim(level, eye, look, reach);
        if (aim == null) return;
        PipeEnd owner = PipeEnd.loaded(level, aim.owner());
        PipeSpan span = owner == null ? null : owner.spanTo(aim.other());
        FluidPipeBlock pipe = owner == null ? null : owner.pipe();
        if (span == null || pipe == null) return;
        BlockPos cell = PipeLinking.insertCell(aim);
        int key = PipeLinking.key(aim.owner(), aim.other());
        out.add(new ProbeNode("pipe_run:" + key, aim.point(), info -> runPanel(info, ctx, aim, span, pipe, cell, key))
                .target(cell)
                .claimed(true)
                .radius(owner.radius() + 0.15)
                .colour(0xFF000000 | pipe.material.getMaterialRGB()));
    }

    private static void runPanel(ProbeInfo info, ProbeContext ctx, PipeLinking.Aim aim, PipeSpan span,
                                 FluidPipeBlock pipe, BlockPos cell, int key) {
        info.title(Component.translatable("wfcore.pipeline.probe.run", pipe.getName()));
        info.titleIcon(ProbeElement.Icon.of(new ItemStack(pipe)));
        stats(info, pipe);
        info.entry(Component.translatable("wfcore.probe.length"), Component.translatable("wfcore.probe.metres", span.length));
        info.entry(Component.translatable("wfcore.probe.from"), xyz(aim.owner()));
        info.entry(Component.translatable("wfcore.probe.to_label"), xyz(aim.other()));

        ProbeElement wrench = icon(ctx, PipeLinking::wrench);
        ProbeAction take = ProbeAction.of(TAKE_DOWN, key, Component.translatable("wfcore.pipeline.probe.take_down"));
        info.action(wrench != null ? take.withIcon(wrench).noted(Component.translatable("wfcore.probe.returns", span.length))
                : take.unavailable(Component.translatable("wfcore.probe.needs", Component.translatable("wfcore.probe.wrench"))));

        ItemStack anchors = ctx.find(PipeLinking::anchorItem);
        int extra = PipeLinking.insertCost(aim, span.length);
        ProbeAction insert = ProbeAction.of(INSERT, key, Component.translatable("wfcore.pipeline.probe.insert"));
        Player player = ctx.player();
        boolean free = player.getAbilities().instabuild;
        if (anchors.isEmpty() && !free) {
            insert = insert.unavailable(Component.translatable("wfcore.probe.needs", Pipelines.ANCHOR.get().getName()));
        } else if (!ctx.level().getBlockState(cell).canBeReplaced() || cell.equals(aim.owner()) || cell.equals(aim.other())) {
            insert = insert.unavailable(Component.translatable("wfcore.pipeline.obstructed", cell.getX(), cell.getY(), cell.getZ()));
        } else if (!free && ProbeInventory.count(player, s -> s.is(pipe.asItem())) < extra) {
            insert = insert.unavailable(Component.translatable("wfcore.pipeline.need", extra, pipe.getName()));
        } else {
            insert = insert.withIcon(ProbeElement.Icon.of(new ItemStack(Pipelines.ANCHOR.get())))
                    .noted(Component.translatable("wfcore.probe.costs", extra));
        }
        info.action(insert);
    }
}
