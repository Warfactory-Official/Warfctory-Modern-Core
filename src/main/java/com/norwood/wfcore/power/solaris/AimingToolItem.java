package com.norwood.wfcore.power.solaris;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.LodestoneTracker;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Optional;

/** Remembers a tower, then links every mirror it is used on. */
public class AimingToolItem extends Item {

    public AimingToolItem(Properties properties) {
        super(properties);
    }

    @Nullable
    private static BlockPos tower(ItemStack tool, Level level) {
        LodestoneTracker held = tool.get(DataComponents.LODESTONE_TRACKER);
        return held == null ? null : held.target().filter(at -> at.dimension() == level.dimension()).map(GlobalPos::pos).orElse(null);
    }

    /** Before the block, whose window would open instead. */
    @Override
    public InteractionResult onItemUseFirst(ItemStack tool, UseOnContext context) {
        Level level = context.getLevel();
        BlockPos pos = context.getClickedPos();
        Player player = context.getPlayer();
        var clicked = level.getBlockEntity(pos);
        if (!(clicked instanceof SolarisMachine) && !(clicked instanceof MirrorBlockEntity)) return InteractionResult.PASS;
        if (level.isClientSide) return InteractionResult.SUCCESS;
        if (clicked instanceof SolarisMachine tower) {
            tool.set(DataComponents.LODESTONE_TRACKER, new LodestoneTracker(Optional.of(GlobalPos.of(level.dimension(), pos)), false));
            say(player, "held", ChatFormatting.GREEN, tower.linked(), SolarisMachine.MOST_MIRRORS);
        } else {
            MirrorBlockEntity mirror = (MirrorBlockEntity) clicked;
            BlockPos at = tower(tool, level);
            if (player != null && player.isSecondaryUseActive()) {
                mirror.aim(null);
                say(player, "free", ChatFormatting.GRAY);
            } else if (at == null || !level.isLoaded(at) || !(level.getBlockEntity(at) instanceof SolarisMachine tower)) {
                say(player, "no_tower", ChatFormatting.RED);
                return InteractionResult.CONSUME;
            } else {
                mirror.aim(at);
                SolarisMachine.Link link = tower.link(pos);
                if (link != SolarisMachine.Link.LINKED) mirror.aim(null);
                say(player, link.name().toLowerCase(java.util.Locale.ROOT), link == SolarisMachine.Link.LINKED ? ChatFormatting.GREEN : ChatFormatting.RED, tower.linked());
                if (link != SolarisMachine.Link.LINKED) return InteractionResult.CONSUME;
            }
        }
        level.playSound(null, pos, SoundEvents.SPYGLASS_USE, SoundSource.PLAYERS, 0.6F, 1.2F);
        return InteractionResult.CONSUME;
    }

    private static void say(@Nullable Player player, String key, ChatFormatting colour, Object... args) {
        if (player != null) player.displayClientMessage(Component.translatable("wfcore.power.solaris.tool." + key, args).withStyle(colour), true);
    }

    @Override
    public void appendHoverText(ItemStack tool, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        for (int i = 0; i < 2; i++) lines.add(Component.translatable("wfcore.power.solaris.tool.tooltip" + i).withStyle(ChatFormatting.GRAY));
        LodestoneTracker held = tool.get(DataComponents.LODESTONE_TRACKER);
        if (held != null) held.target().ifPresent(at -> lines.add(Component.translatable("wfcore.power.solaris.tool.at", at.pos().toShortString()).withStyle(ChatFormatting.GOLD)));
    }
}
