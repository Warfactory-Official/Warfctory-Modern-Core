package com.norwood.wfcore.screen;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import com.mojang.serialization.Codec;

import org.jetbrains.annotations.Nullable;

/** Every panel keeps the links; the bottom left one of a whole rectangle runs the screen. */
public class ControlScreenBlockEntity extends BlockEntity {

    public static final float BEZEL = 1 / 16F;
    static final int MOST_LINKS = 8;
    private static final int INTERVAL = 5;
    private static final Codec<List<ScreenLink>> LINKS = ScreenLink.CODEC.listOf();

    @Nullable
    private BlockPos corner;
    private int width = 1, height = 1;
    private List<ScreenLink> links = List.of();
    private int tab;
    private int wait;
    @Nullable
    private CompoundTag data;

    public ControlScreenBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    @Nullable
    BlockPos corner() {
        return corner;
    }

    public boolean leads() {
        return worldPosition.equals(corner);
    }

    public int width() {
        return width;
    }

    public int height() {
        return height;
    }

    public List<ScreenLink> links() {
        return links;
    }

    public int tab() {
        return tab;
    }

    /** Null = the shown machine does not answer. */
    @Nullable
    public CompoundTag data() {
        return data;
    }

    /** Units across the glass. */
    public float unitsWide() {
        return (width - 2 * BEZEL) * ScreenPages.density(width, height);
    }

    public float unitsHigh() {
        return (height - 2 * BEZEL) * ScreenPages.density(width, height);
    }

    /** Where on the glass {@code point} is, in units from the top left. Leader only. */
    public float[] glass(Vec3 point) {
        Direction right = ControlScreenBlock.right(getBlockState());
        Vec3 off = point.subtract(Vec3.atCenterOf(worldPosition));
        double along = off.x * right.getStepX() + off.z * right.getStepZ() + 0.5 - BEZEL;
        double down = height - BEZEL - (off.y + 0.5);
        float density = ScreenPages.density(width, height);
        return new float[] { (float) along * density, (float) down * density };
    }

    /** @param corner null = the panels fill no rectangle */
    void join(@Nullable BlockPos corner, int width, int height, List<ScreenLink> links, int tab) {
        this.corner = corner;
        this.width = width;
        this.height = height;
        this.links = links;
        this.tab = tab;
        data = null;
        wait = 0;
        changed();
    }

    /** False if {@code link} is on the screen already or does not fit; it is shown if it is there. */
    boolean link(ScreenLink link) {
        int at = links.indexOf(link);
        boolean fits = at < 0 && links.size() < MOST_LINKS;
        if (fits) {
            List<ScreenLink> more = new ArrayList<>(links);
            more.add(link);
            spread(List.copyOf(more), more.size() - 1);
        } else if (at >= 0) {
            spread(links, at);
        }
        return fits;
    }

    /** Takes the shown machine off the screen; null = there was none. */
    @Nullable
    ScreenLink unlink() {
        if (links.isEmpty()) return null;
        List<ScreenLink> fewer = new ArrayList<>(links);
        ScreenLink gone = fewer.remove(tab);
        spread(List.copyOf(fewer), Math.max(0, Math.min(tab, fewer.size() - 1)));
        return gone;
    }

    private void spread(List<ScreenLink> to, int shown) {
        Direction right = ControlScreenBlock.right(getBlockState());
        for (int x = 0; x < width; x++) {
            for (int y = 0; y < height; y++) {
                if (level.getBlockEntity(worldPosition.relative(right, x).above(y)) instanceof ControlScreenBlockEntity panel) {
                    panel.links = to;
                    panel.tab = shown;
                    panel.setChanged();
                }
            }
        }
        data = null;
        refresh((ServerLevel) level);
        changed();
    }

    void press(ServerLevel level, Vec3 point) {
        float[] at = glass(point);
        float wide = unitsWide(), top = ScreenPages.top(links.size());
        int button = ScreenPages.at(ScreenPages.tabs(links.size(), wide), at[0], at[1]);
        if (button >= 0) {
            spread(links, button);
        } else {
            button = ScreenPages.at(ScreenPages.buttons(data, wide, unitsHigh() - top), at[0], at[1] - top);
            if (button < 0) return;
            ScreenFeed.open(level, links.get(tab).at()).press(button);
            wait = 2;
        }
        level.playSound(null, point.x, point.y, point.z, SoundEvents.UI_BUTTON_CLICK.value(), SoundSource.BLOCKS, 0.3F, 1.4F);
    }

    void tick(ServerLevel level) {
        if (leads() && !links.isEmpty() && --wait <= 0) refresh(level);
    }

    private void refresh(ServerLevel level) {
        wait = INTERVAL;
        CompoundTag next = links.isEmpty() ? null : ScreenFeed.open(level, links.get(tab).at()).data(level);
        if (Objects.equals(next, data)) return;
        data = next;
        level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
    }

    private void changed() {
        setChanged();
        level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (corner != null) tag.put("Corner", NbtUtils.writeBlockPos(corner));
        tag.putInt("Width", width);
        tag.putInt("Height", height);
        if (!links.isEmpty()) tag.put("Links", LINKS.encodeStart(NbtOps.INSTANCE, links).getOrThrow());
        tag.putInt("Tab", tab);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        corner = NbtUtils.readBlockPos(tag, "Corner").orElse(null);
        width = Math.max(1, tag.getInt("Width"));
        height = Math.max(1, tag.getInt("Height"));
        links = tag.contains("Links") ? List.copyOf(LINKS.parse(NbtOps.INSTANCE, tag.get("Links")).result().orElse(List.of())) : List.of();
        tab = Math.clamp(tag.getInt("Tab"), 0, Math.max(0, links.size() - 1));
        data = tag.contains("Data") ? tag.getCompound("Data") : null;
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        saveAdditional(tag, registries);
        if (leads() && data != null) tag.put("Data", data);
        return tag;
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
