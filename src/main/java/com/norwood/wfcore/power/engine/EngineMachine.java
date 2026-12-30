package com.norwood.wfcore.power.engine;

import net.minecraft.world.phys.Vec3;
import com.gregtechceu.gtceu.api.blockentity.BlockEntityCreationInfo;
import com.gregtechceu.gtceu.api.capability.recipe.IO;
import com.gregtechceu.gtceu.api.machine.trait.notifiable.NotifiableItemStackHandler;
import com.gregtechceu.gtceu.api.sync_system.annotations.SaveField;
import com.gregtechceu.gtceu.api.sync_system.annotations.SyncToClient;

import brachy.modularui.api.widget.IWidget;
import brachy.modularui.factory.PosGuiData;
import brachy.modularui.screen.UISettings;
import brachy.modularui.value.sync.PanelSyncManager;
import brachy.modularui.widget.ParentWidget;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

import com.norwood.wfcore.common.mui.WFMuiWidgets;
import com.norwood.wfcore.common.sound.WFSounds;
import com.norwood.wfcore.power.PlacementQuirk;
import com.norwood.wfcore.power.climate.ClimateMath;
import com.norwood.wfcore.power.climate.ClimateSettings;
import com.norwood.wfcore.power.climate.Site;
import com.norwood.wfcore.power.desk.MotorDesk;
import com.norwood.wfcore.power.engine.client.EngineExhaust;
import com.norwood.wfcore.reactor.ReactorMachine;
import com.norwood.wfcore.sensor.client.MotorLoop;

import java.util.Arrays;
import java.util.List;
import java.util.function.BooleanSupplier;

/** Cylinders in a V on one crankshaft, two per slice. Sets come from the input bus, lost slots take a casing to repair. */
public class EngineMachine extends ReactorMachine implements EngineRunner.Supply, EnginePanel.Engine {

    private static final double STILL_RPM = 50;
    private static final int UNSET = -1, FIRST_TIMING = 16;

    private final EngineSize size;
    @SaveField
    private final NotifiableItemStackHandler cylinders;
    private final EngineRunner runner;

    @SaveField
    @SyncToClient
    private int rows = 4;
    private int shaped = rows;
    @SaveField
    @SyncToClient
    private int timing = UNSET;
    /** Fuel per stroke, hundredths of a mB. */
    @SaveField
    @SyncToClient
    private int charge;
    @SaveField
    @SyncToClient
    private int blown;
    @SaveField
    private double savedRpm, savedTemperature = 20;

    @SyncToClient
    private int[] gauges = EngineReadout.empty();
    @SyncToClient
    private int site;
    /** What the site does: tenths of a degree knock starts later, thousandths of the output it adds. */
    @SyncToClient
    int[] climate = new int[2];

    private long age;
    private double euCarry;
    private float crank, crankSpeed;

    public EngineMachine(BlockEntityCreationInfo info, EngineSize size) {
        super(info, size.slices(4), "E");
        this.size = size;
        charge = size.firstCharge;
        runner = new EngineRunner(size.cylinders());
        cylinders = attachTrait(new NotifiableItemStackHandler(size.cylinders(), IO.NONE, IO.NONE));
    }

    public EngineSize size() {
        return size;
    }

    public int rows() {
        return rows;
    }

    public int cylinders() {
        return rows * 2;
    }

    private void follow() {
        if (shaped == rows) return;
        shaped = rows;
        reshape(size.slices(rows));
    }

    @Override
    public void onLoad() {
        super.onLoad();
        follow();
    }

    /** Pairs of cylinders between the front and the generator of the structure that just formed. */
    private int count() {
        int bays = 0;
        while (!getLevel().getBlockState(cell(size.middle, 2, bays + 1)).is(size.casing.get())) bays++;
        return bays - 1;
    }

    /** What sat in slots a shorter engine no longer has falls out at the front. */
    private void resize(int next) {
        if (rows == next) return;
        rows = next;
        follow();
        syncDataHolder.markClientSyncFieldDirty("rows");
        setBlown(blown & (1 << cylinders()) - 1);
        for (int i = cylinders(); i < size.cylinders(); i++) {
            Block.popResource(getLevel(), getBlockPos().relative(getFrontFacing()), cylinders.getStackInSlot(i));
            cylinders.setStackInSlot(i, ItemStack.EMPTY);
        }
    }

    @Override
    public void formStructure(String substructureName) {
        super.formStructure(substructureName);
        runner.sim.rpm = savedRpm;
        runner.sim.temperature = savedTemperature;
        if (isRemote()) return;
        resize(count());
        Site at = Site.at(getLevel(), cell(size.middle, 1, 1));
        runner.site(at.celsius());
        runner.quirk(EngineContent.TIMING_QUIRK.get() * PlacementQuirk.share((ServerLevel) getLevel(), getBlockPos()));
        double knock = at.frost() * EngineContent.COLD_KNOCK.get() - at.heat() * EngineContent.HOT_KNOCK.get() + (at.humid() ? EngineContent.HUMID_KNOCK.get() : 0);
        double wet = at.humid() ? 1 - EngineContent.HUMID_LOSS.get() : 1;
        double power = wet * ClimateMath.engineOutput(at.celsius(), ClimateSettings.COLD_BELOW.get(), EngineContent.COLD_LOSS.get());
        runner.climate(knock, wet, Math.max(20, at.celsius()));
        site = (int) Math.round(at.celsius());
        climate = new int[] { (int) Math.round(10 * knock), (int) Math.round(1000 * (power - 1)) };
        syncDataHolder.markClientSyncFieldDirty("climate");
        if (timing == UNSET) setTiming(Mth.floor(FIRST_TIMING + Math.min(0, knock) + 1e-6));
        runner.quirk(EngineContent.TIMING_QUIRK.get() * PlacementQuirk.share((ServerLevel) getLevel(), getBlockPos()));
        syncDataHolder.markClientSyncFieldDirty("site");
    }

    @Override
    public int site() {
        return site;
    }

    @Override
    public Component climate() {
        return Site.lines(climate, "knock", "power");
    }

    public NotifiableItemStackHandler cylinderSlots() {
        return cylinders;
    }

    @Override
    public EngineReadout readout() {
        return new EngineReadout(gauges);
    }

    @Override
    public int timing() {
        return timing;
    }

    @Override
    public int charge() {
        return charge;
    }

    @Override
    public void setTiming(int degrees) {
        timing = Mth.clamp(degrees, 0, 45);
        syncDataHolder.markClientSyncFieldDirty("timing");
    }

    @Override
    public void setCharge(int hundredths) {
        charge = Mth.clamp(hundredths, 5, (int) (400 * size.bore()));
        syncDataHolder.markClientSyncFieldDirty("charge");
    }

    public int blownSlots() {
        return blown;
    }

    EngineSim sim() {
        return runner.sim;
    }

    @Override
    public void repair() {
        if (!isFormed()) return;
        for (int i = 0; i < cylinders(); i++) {
            if ((blown & 1 << i) != 0 && !hatches.take(s -> s.is(size.casing.asItem())).isEmpty()) {
                setBlown(blown & ~(1 << i));
            }
        }
    }

    @Override
    public void unload() {
        if (isWorkingEnabled() || !isFormed()) return;
        for (int i = 0; i < cylinders(); i++) {
            ItemStack stack = cylinders.getStackInSlot(i);
            if (!stack.isEmpty()) cylinders.setStackInSlot(i, hatches.give(stack));
        }
    }

    private void setBlown(int mask) {
        blown = mask;
        syncDataHolder.markClientSyncFieldDirty("blown");
    }

    /** Head of the cylinder in {@code slot}: even ones left, odd ones right, seen from the front. */
    public BlockPos cylinderCell(int slot) {
        return cell(slot % 2 == 0 ? size.middle * 2 - size.inset : size.inset, size.top, 1 + slot / 2);
    }

    /** Outermost block of the bank at {@code slot}; hands reach the cylinder through it. */
    public BlockPos headBlock(int slot) {
        return cell(slot % 2 == 0 ? size.middle * 2 : 0, size.top, 1 + slot / 2);
    }

    /** From the crankshaft towards the bank of {@code slot}, level. */
    public Vec3 outward(int slot) {
        return Vec3.atLowerCornerOf(headBlock(slot).subtract(cell(size.middle, size.top, 1 + slot / 2))).normalize();
    }

    /** Middle of the cover over the cylinder in {@code slot}. */
    public Vec3 head(int slot) {
        double share = Math.sqrt(0.5) * size.cover;
        return Vec3.atBottomCenterOf(cell(size.middle, 0, 1 + slot / 2)).add(outward(slot).scale(share)).add(0, size.axis + share, 0);
    }

    /** Switched off and all but standing still. */
    public boolean stopped() {
        return !isWorkingEnabled() && runner.sim.rpm < STILL_RPM;
    }

    /** Puts {@code set} into {@code slot}; returns what was there. */
    ItemStack swap(int slot, ItemStack set) {
        ItemStack old = cylinders.getStackInSlot(slot);
        cylinders.setStackInSlot(slot, set);
        setChanged();
        sendReadout();
        return old;
    }

    void patch(int slot) {
        setBlown(blown & ~(1 << slot));
        setChanged();
        sendReadout();
    }

    @Override
    protected boolean isReacting() {
        return runner.sim.eu > 0;
    }

    @Override
    public int available(Fluid fluid) {
        return hatches.available(fluid);
    }

    @Override
    public int drain(Fluid fluid, int amount) {
        return hatches.drain(fluid, amount);
    }

    @Override
    protected void tickReactor(ServerLevel level) {
        age++;
        if (age % 20 == 1 && isWorkingEnabled()) load();
        runner.size(size.bore(), size.pressureLimit());
        int lost = runner.tick(cylinders.storage, this, isWorkingEnabled(), timing, charge / 100.0,
                EngineContent.EFFICIENCY.get() * (0.5 + 0.5 * coolingFactor()), blown, age);
        if (lost != 0) {
            setBlown(blown | lost);
            for (int i = 0; i < cylinders(); i++) {
                if ((lost & 1 << i) != 0) EngineRunner.blowOut(level, cylinderCell(i));
            }
        }
        savedRpm = runner.sim.rpm;
        savedTemperature = runner.sim.temperature;
        if (runner.sim.temperature >= EngineContent.SEIZE_TEMPERATURE.get()) {
            lose(level);
            return;
        }
        euCarry += runner.sim.eu;
        long whole = (long) euCarry;
        euCarry -= whole;
        hatches.generate(whole);
        if (age % 5 == 0) runner.effects(level, cell(size.middle, size.top, rows + 3));
        if (age % 10 == 0) sendReadout();
    }

    private void load() {
        for (int i = 0; i < cylinders(); i++) {
            if ((blown & 1 << i) != 0 || !cylinders.getStackInSlot(i).isEmpty()) continue;
            ItemStack set = hatches.take(stack -> EngineCylinderItem.limits(stack) != null);
            if (set.isEmpty()) return;
            cylinders.setStackInSlot(i, set);
        }
    }

    private void sendReadout() {
        int[] next = EngineReadout.of(runner, cylinders.storage, blown, cylinders(), stopped());
        if (!Arrays.equals(next, gauges)) {
            gauges = next;
            syncDataHolder.markClientSyncFieldDirty("gauges");
        }
    }

    @Override
    protected boolean inDanger() {
        return runner.sim.temperature >= EngineContent.WARNING_TEMPERATURE.get();
    }

    @Override
    protected void melt(ServerLevel level) {
        BlockPos middle = cell(size.middle, 1, 1 + rows / 2);
        level.explode(null, middle.getX() + 0.5, middle.getY() + 1.5, middle.getZ() + 0.5,
                (float) EngineContent.SEIZE_BLAST.get(), true, Level.ExplosionInteraction.NONE);
        for (int i = 0; i < cylinders(); i++) {
            ItemEntity scrap = new ItemEntity(level, middle.getX() + 0.5, middle.getY() + 2, middle.getZ() + 0.5,
                    new ItemStack(Items.IRON_NUGGET, 2));
            scrap.setDeltaMovement(level.random.nextGaussian() * 0.3, 0.6, level.random.nextGaussian() * 0.3);
            level.addFreshEntity(scrap);
            cylinders.setStackInSlot(i, ItemStack.EMPTY);
        }
        level.sendParticles(ParticleTypes.LARGE_SMOKE, middle.getX() + 0.5, middle.getY() + 2, middle.getZ() + 0.5,
                80, 1.5, 0.5, 1.5, 0.05);
        level.playSound(null, middle, WFSounds.ENGINE_SEIZE.get(), SoundSource.BLOCKS, 4, 1);
    }

    @Override
    @OnlyIn(Dist.CLIENT)
    public void clientTick() {
        follow();
        super.clientTick();
        if (isFormed()) EngineControls.keep(this);
        MotorLoop.keep(this, (size == EngineSize.LARGE ? WFSounds.ENGINE_LARGE_RUN : WFSounds.ENGINE_SMALL_RUN).get(), 2, 1 + rows / 2,
                size == EngineSize.LARGE ? 2.5F : 1.5F, () -> readout().rpm() <= 0 ? 0 : Math.min(1, 0.35 + readout().rpm() / 900.0));
        if (isFormed()) {
            Vec3 back = Vec3.atLowerCornerOf(getFrontFacing().getOpposite().getNormal());
            EngineExhaust.keep(this, readout(), Vec3.atCenterOf(cell(size.middle, size.top, rows + 3)).add(back.scale(0.5)), back, 0.3F, 1.3F);
        }
        crankSpeed = isFormed() ? readout().rpm() * 0.09F : 0;
        crank += crankSpeed;
        if (crank >= 720) crank -= 720;
    }

    /** Client crank angle of the four-stroke cycle, degrees. */
    public float crank(float partialTick) {
        return crank + crankSpeed * partialTick;
    }

    @Override
    protected void addLines(List<IWidget> lines, PanelSyncManager sync, BooleanSupplier formed) {}

    @Override
    public void buildMainUI(ParentWidget<?> mainWidget, PosGuiData guiData, PanelSyncManager sync, UISettings settings) {
        MotorDesk desk = EnginePanel.desk(this, getDefinition().asStack().getHoverName(), sync)
                .button("unload", MotorDesk.MAIN + 121, MotorDesk.SECOND_ROW, 38, this::unload);
        EnginePanel.bank(desk, this, cylinders());
        mainWidget.child(new ParentWidget<>().size(MotorDesk.WIDTH, MotorDesk.HEIGHT).margin(4, 2)
                .child(desk.build().setEnabledIf(shown -> isFormed()))
                .child(WFMuiWidgets.displayBox(getWidgetsForDisplay(sync)).setEnabledIf(box -> !isFormed())));
    }
}
