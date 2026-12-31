package com.norwood.wfcore.bombcore;

import org.jetbrains.annotations.Nullable;

import com.norwood.wfcore.bombcore.BombBlock.Stage;
import com.wf.wflib.explosion.api.RadiationSink;
import com.wf.wflib.explosion.api.MiniNuke;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;

public class BombBlockEntity extends BlockEntity {

    static final int FUSE_TICKS = 12_000;
    static final int DEFUSE_TICKS = 1200;
    static final int ARM_TICKS = 200;
    static final int LIFT_TICKS = 100;
    static final int RADIUS = 150;
    private static final int STEP = 5;
    private static final double REACH = 5;

    @Nullable
    private CoreTraits core;
    private CoreTuning tuning = new CoreTuning();
    private float quality;
    private int fuse;

    public BombBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    @Nullable
    public CoreTraits core() {
        return core;
    }

    public CoreTuning tuning() {
        return tuning;
    }

    public int blastRadius() {
        return (int) Math.round(RADIUS * core.purity() * (0.6 + 0.4 * quality));
    }

    private void stage(Stage stage) {
        level.setBlockAndUpdate(worldPosition, getBlockState().setValue(BombBlock.STAGE, stage));
        setChanged();
    }

    void load(CoreTraits loaded) {
        core = loaded;
        tuning = new CoreTuning();
        stage(Stage.TUNING);
    }

    void ready(CoreTraits loaded, float tuned) {
        core = loaded;
        quality = tuned;
        stage(Stage.READY);
    }

    // ------------------------------------------------------------------ hands

    void use(Player player, BlockHitResult hit) {
        switch (getBlockState().getValue(BombBlock.STAGE)) {
            case EMPTY -> insert(player);
            case TUNING -> {
                if (!gaugeSide(player)) {
                    tuning.turn(hit.getLocation().y - worldPosition.getY() > 0.7 ? 1 : -1);
                    setChanged();
                }
            }
            case READY -> {
                if (gaugeSide(player)) {
                    if (BombContent.handsFree(player) && Holds.held(player, worldPosition, "lift", LIFT_TICKS)) {
                        lift(player);
                    }
                } else if (Holds.held(player, worldPosition, "arm", ARM_TICKS)) {
                    arm();
                }
            }
            case ARMED -> {
                if (Holds.held(player, worldPosition, "defuse", DEFUSE_TICKS)) {
                    defuse(player);
                }
            }
        }
    }

    private void insert(Player player) {
        ItemStack held = BombContent.held(player);
        if (!held.is(BombContent.BOMB_CORE.get())) {
            player.displayClientMessage(Component.translatable("wfcore.bomb.needs_core"), true);
            return;
        }
        BombLedger ledger = BombLedger.get((ServerLevel) level);
        CoreTraits carried = held.get(BombContent.CORE);
        if (carried == null && player.isCreative()) {
            carried = ledger.mint((ServerLevel) level, null);
        }
        BombContent.takeHeld(player);
        if (ledger.alive(carried)) {
            load(carried);
        } else {
            player.displayClientMessage(Component.translatable("wfcore.bomb.decayed"), true);
        }
    }

    private void lift(Player player) {
        ItemStack bomb = BombContent.bomb(core, quality);
        core = null;
        level.removeBlock(worldPosition, false);
        BombContent.give(player, bomb);
    }

    void arm() {
        fuse = FUSE_TICKS;
        keepLoaded(true);
        stage(Stage.ARMED);
        announce(Component.translatable("wfcore.bomb.armed", worldPosition.getX(), worldPosition.getY(),
                worldPosition.getZ(), FUSE_TICKS / 1200).withStyle(ChatFormatting.RED));
    }

    void defuse(Player player) {
        fuse = 0;
        keepLoaded(false);
        stage(Stage.READY);
        announce(Component.translatable("wfcore.bomb.defused", player.getDisplayName()).withStyle(ChatFormatting.GREEN));
    }

    private void keepLoaded(boolean on) {
        ChunkPos chunk = new ChunkPos(worldPosition);
        ((ServerLevel) level).setChunkForced(chunk.x, chunk.z, on);
    }

    private void announce(Component text) {
        level.getServer().getPlayerList().broadcastSystemMessage(text, false);
    }

    // ------------------------------------------------------------------ time

    void tick() {
        Stage stage = getBlockState().getValue(BombBlock.STAGE);
        if (level.getGameTime() % 100 == 0 && !BombLedger.get((ServerLevel) level).alive(core)) {
            decayed(stage);
        } else if (stage == Stage.TUNING && level.getGameTime() % STEP == 0) {
            tune();
        } else if (stage == Stage.ARMED) {
            countDown();
        }
    }

    private void decayed(Stage stage) {
        if (stage == Stage.ARMED) {
            keepLoaded(false);
        }
        core = null;
        stage(Stage.EMPTY);
    }

    private void tune() {
        Player reader = null;
        Player tuner = null;
        Vec3 centre = Vec3.atCenterOf(worldPosition);
        for (Player p : level.players()) {
            if (p.isSpectator() || !p.isAlive() || p instanceof FakePlayer
                    || p.distanceToSqr(centre) > REACH * REACH) {
                continue;
            }
            if (gaugeSide(p)) {
                reader = p;
            } else {
                tuner = p;
            }
        }
        if (reader != null && tuner != null) {
            advance(STEP);
        }
        if (core == null || getBlockState().getValue(BombBlock.STAGE) != Stage.TUNING) {
            return;
        }
        if (reader != null) {
            reader.displayClientMessage(tuner == null ? Component.translatable("wfcore.bomb.needs_tuner") : gauge(), true);
        }
        if (tuner != null) {
            tuner.displayClientMessage(reader == null ? Component.translatable("wfcore.bomb.needs_reader")
                    : Component.translatable("wfcore.bomb.dial", tuning.dial), true);
        }
    }

    private Component gauge() {
        double error = tuning.error(core);
        String reading = Math.abs(error) <= CoreTuning.TOLERANCE ? "steady"
                : (error > 0 ? "raise" : "lower") + (Math.abs(error) > 3 * CoreTuning.TOLERANCE ? "_far" : "");
        return Component.translatable("wfcore.bomb.gauge", Component.translatable("wfcore.bomb.gauge." + reading),
                tuning.progress * 100 / BombConfig.assemblyTicks(),
                (int) (tuning.strain * 100 / CoreTuning.STRAIN_LIMIT))
                .withStyle(reading.equals("steady") ? ChatFormatting.GREEN : ChatFormatting.RED);
    }

    void advance(int ticks) {
        tuning.run(core, ticks);
        setChanged();
        if (tuning.failed()) {
            BombLedger.get((ServerLevel) level).end(core);
            core = null;
            level.removeBlock(worldPosition, false);
            level.explode(null, worldPosition.getX() + 0.5, worldPosition.getY() + 0.5, worldPosition.getZ() + 0.5, 6,
                    Level.ExplosionInteraction.BLOCK);
            RadiationSink.SINK.get().increment((ServerLevel) level, worldPosition, 50);
        } else if (tuning.progress >= BombConfig.assemblyTicks()) {
            ready(core, (float) tuning.quality());
            level.playSound(null, worldPosition, SoundEvents.BEACON_ACTIVATE, SoundSource.BLOCKS, 1, 0.6F);
        }
    }

    private void countDown() {
        if (--fuse <= 0) {
            detonate();
            return;
        }
        setChanged();
        if (fuse % (fuse < 1200 ? 20 : 100) == 0) {
            level.playSound(null, worldPosition, SoundEvents.NOTE_BLOCK_BIT.value(), SoundSource.BLOCKS, 6, 0.6F);
        }
        if (fuse % 6000 == 0 || fuse == 1200) {
            announce(Component.translatable("wfcore.bomb.countdown", worldPosition.getX(), worldPosition.getZ(),
                    fuse / 1200).withStyle(ChatFormatting.RED));
        }
    }

    void detonate() {
        int radius = blastRadius();
        BombLedger.get((ServerLevel) level).end(core);
        keepLoaded(false);
        core = null;
        level.removeBlock(worldPosition, false);
        MiniNuke.MukeParams blast = MiniNuke.fatman();
        blast.blastRadius = radius;
        MiniNuke.detonate(level, Vec3.atCenterOf(worldPosition), blast);
    }

    /** Block gone by any way that did not move the core on. */
    void lost() {
        if (core != null && level instanceof ServerLevel server) {
            BombLedger.get(server).end(core);
            if (fuse > 0) {
                keepLoaded(false);
            }
        }
    }

    private boolean gaugeSide(Player player) {
        Direction facing = getBlockState().getValue(BombBlock.FACING);
        return (player.getX() - worldPosition.getX() - 0.5) * facing.getStepX()
                + (player.getZ() - worldPosition.getZ() - 0.5) * facing.getStepZ() > 0;
    }

    // ------------------------------------------------------------------ save

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (core == null) {
            return;
        }
        tag.put("core", CoreTraits.CODEC.encodeStart(NbtOps.INSTANCE, core).getOrThrow());
        tag.putInt("clock", tuning.clock);
        tag.putInt("progress", tuning.progress);
        tag.putInt("dial", tuning.dial);
        tag.putDouble("strain", tuning.strain);
        tag.putFloat("quality", quality);
        tag.putInt("fuse", fuse);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        if (!tag.contains("core")) {
            return;
        }
        core = CoreTraits.CODEC.parse(NbtOps.INSTANCE, tag.get("core")).getOrThrow();
        tuning = new CoreTuning();
        tuning.clock = tag.getInt("clock");
        tuning.progress = tag.getInt("progress");
        tuning.dial = tag.getInt("dial");
        tuning.strain = tag.getDouble("strain");
        quality = tag.getFloat("quality");
        fuse = tag.getInt("fuse");
    }
}
