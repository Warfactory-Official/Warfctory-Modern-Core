package com.norwood.wfcore.integration.combinedassault.drone;

import java.util.Collections;
import java.util.List;
import java.util.UUID;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

import org.jetbrains.annotations.Nullable;

import brachy.modularui.api.drawable.Text;
import brachy.modularui.factory.PosGuiData;
import brachy.modularui.value.sync.PanelSyncManager;
import brachy.modularui.value.sync.StringSyncValue;
import brachy.modularui.widgets.layout.Flow;
import brachy.modularui.widgets.slot.ItemSlot;
import brachy.modularui.widgets.slot.ModularSlot;
import com.gregtechceu.gtceu.api.blockentity.BlockEntityCreationInfo;
import com.gregtechceu.gtceu.api.capability.recipe.IO;
import com.gregtechceu.gtceu.api.machine.trait.notifiable.NotifiableItemStackHandler;
import com.gregtechceu.gtceu.api.sync_system.annotations.SaveField;
import com.gregtechceu.gtceu.common.mui.GTGuiTextures;
import com.norwood.wfcore.client.render.gltf.AnimTransition;
import com.norwood.wfcore.common.data.WFItems;
import com.norwood.wfcore.common.sound.WFSounds;
import com.norwood.wfcore.integration.combinedassault.drone.automation.AutomationFitting;
import com.wf.wflib.build.BlueprintLibrary;
import com.wf.wflib.build.BuildSystem;
import com.wf.wflib.build.ConstructionPlan;
import com.wf.wflib.build.SalvagePlan;
import com.wf.wflib.build.SiteRules;
import com.wf.wflib.build.api.Blueprint;
import com.wf.wflib.build.api.BlueprintFormat;
import com.wf.wflib.build.api.BuildJobs;
import com.wf.wflib.build.api.WorkBase;
import com.wf.wflib.build.api.WorkBases;
import com.wf.wflib.build.api.WorkPlan;
import com.wf.wflib.build.plan.BlueprintRef;
import com.wf.wflib.build.plan.BlueprintSpot;
import com.wf.wflib.compat.api.TerritoryVerdict;
import com.wf.wflib.drone.api.DroneEntity;
import com.wf.wflib.drone.api.DroneMission;
import com.wf.wflib.work.api.WorkData;
import com.wf.wflib.work.api.WorkJob;

/** Builds blueprints and takes buildings down; materials and rubble over its buses. */
public class ConstructionDepotMachine extends DroneBaseMachine implements WorkBase {

    static final String[][] SLICES = {
            {"SSSSSSSSSSS", "        PP ", "        PP ", "        PP ", "        FF "},
            {"VVVTVVVTTTS", "        PP ", "        PP ", "        PP ", "        FF "},
            {"VVVTVVVTTTS", "           ", "           ", "           ", "        FF "},
            {"VVVTVVVTTTS", "         G ", "           ", "           ", "        FF "},
            {"STTTTTTTTTS", "         GC", "           ", "           ", "        FF "},
            {"VVVTVVVTTTS", "         G ", "           ", "           ", "        FF "},
            {"VVVTVVVTTTS", "           ", "           ", "           ", "        FF "},
            {"VVVTVVVTTTS", "        PP ", "        PP ", "        PP ", "        FF "},
            {"SSSSSSSSSSS", "        PP ", "        PP ", "        PP ", "        FF "}
    };
    /** Corners of the site from here, m. */
    private static final double RANGE = 128;
    private static final double CRUISE = 12;
    private static final int LAUNCH = 30;
    /** Trolley one way and load down, tools/drone_base_models.py. */
    private static final int HOIST_HALF = 80;
    private static final int PADS = 4;
    private static final int COORD = 30_000_000;
    private static final int RETRY = 20;
    private static final String AGAIN = ". Build again to go ahead";

    @SaveField
    private String base = UUID.randomUUID().toString();
    @SaveField
    private String blueprint = "";
    /** {@link Rotation} ordinal. */
    @SaveField
    int turn;
    @SaveField
    long from;
    @SaveField
    long to;
    @SaveField
    final NotifiableItemStackHandler upgrade;
    /** Job whose blueprint is still to be fitted, "" = none; the rest as it was ordered. */
    @SaveField
    private String fitJob = "";
    @SaveField
    private String fitBlueprint = "";
    @SaveField
    private long fitFrom;
    @SaveField
    private int fitTurn;
    @Nullable
    private AutomationFitting fitting;
    private int out;
    /** Client: ticks into the hoist clip, 0 = at rest. */
    private int hoist;

    public ConstructionDepotMachine(BlockEntityCreationInfo info) {
        super(info, SLICES, "GP");
        upgrade = attachTrait(new NotifiableItemStackHandler(1, IO.NONE).setFilter(stack -> stack.is(WFItems.AUTOMATION_UPGRADE.get())));
    }

    //////////////////// base ////////////////////

    @Override
    public UUID id() {
        return UUID.fromString(base);
    }

    @Override
    public Vec3 pad() {
        return pad(1);
    }

    @Override
    public Vec3 pad(int lane) {
        int k = Math.floorMod(lane - 1, PADS);
        return Vec3.atBottomCenterOf(cell(k % 2 == 0 ? 5 : 1, 1, k < 2 ? 2 : 6));
    }

    @Override
    public List<? extends Container> stores() {
        return containers();
    }

    @Override
    public void home(UUID drone) {}

    @Override
    public void home(DroneEntity drone) {
        dock(drone);
    }

    @Override
    protected void tickBase(ServerLevel level) {
        WorkBases.put(this);
        out = WorkBases.drones(level, id()).size();
        if (!fitJob.isEmpty()) {
            fit(level);
        }
        if (getOffsetTimer() % LAUNCH != 0 || out >= PADS || flyable() == 0) {
            return;
        }
        for (WorkJob job : WorkBases.jobs(level, id())) {
            if (job.workable() && job.queue().pending() > 0 && supplied(level, job)) {
                DroneMission mission = new DroneMission();
                crew(mission, 1);
                WorkBases.launch(level, this, job, CRUISE, mission);
                pay(mission);
                return;
            }
        }
    }

    private void fit(ServerLevel level) {
        WorkJob job = WorkData.get(level).byId(UUID.fromString(fitJob));
        if (job != null && !job.over() || fitting != null && fitting.waiting() != null && getOffsetTimer() % RETRY != 0) {
            return;
        }
        try {
            if (fitting == null) {
                Rotation way = Rotation.values()[fitTurn];
                fitting = AutomationFitting.of(BlueprintLibrary.load(level.getServer(), fitBlueprint).turned(way), way, BlockPos.of(fitFrom));
            }
            if (job != null && job.cancelled() || fitting.step(level, getOwnerUUID(), this::take)) {
                unfit();
            }
        } catch (BlueprintFormat.BlueprintException e) {
            unfit();
            refuse(e.getMessage());
        }
    }

    private void unfit() {
        fitJob = "";
        fitting = null;
        setChanged();
    }

    /** One of each, or none. */
    private boolean take(List<Item> cost) {
        for (Item item : cost) {
            if (inputs.stream().mapToInt(bus -> bus.countItem(item)).sum() < Collections.frequency(cost, item)) {
                return false;
            }
        }
        for (Item item : cost) {
            for (BusContainer bus : inputs) {
                if (ContainerHelper.clearOrCountMatchingItems(bus, stack -> stack.is(item), 1, false) > 0) {
                    break;
                }
            }
        }
        return true;
    }

    private boolean supplied(ServerLevel level, WorkJob job) {
        return BuildJobs.blueprintOf(job) == null || WorkBases.supplied(level, job, containers());
    }

    @Override
    protected boolean working(ServerLevel level) {
        return out > 0;
    }

    @Override
    protected void stop(ServerLevel level) {
        WorkBases.remove(id());
        out = 0;
    }

    /** {@code idle} = first pose of {@code work}. */
    @Override
    public AnimTransition getAnimTransition(String from, String to) {
        return from.equals("idle") ? AnimTransition.SNAP : AnimTransition.FINISH_LOOP;
    }

    @Override
    @OnlyIn(Dist.CLIENT)
    public void clientTick() {
        super.clientTick();
        if (hoist == 0 && !busy()) {
            return;
        }
        int half = hoist % HOIST_HALF;
        if (half == 0) {
            local(WFSounds.DEPOT_HOIST.get(), rail());
        } else if (half == HOIST_HALF - 1) {
            local(WFSounds.DEPOT_CRATE.get(), rail());
        }
        hoist = (hoist + 1) % (2 * HOIST_HALF);
    }

    private Vec3 rail() {
        return Vec3.atCenterOf(cell(8, 3, 4));
    }

    //////////////////// orders ////////////////////

    @Nullable
    private WorkJob current(ServerLevel level) {
        return WorkBases.jobs(level, id()).stream().filter(job -> !job.over()).findFirst().orElse(null);
    }

    void build() {
        ServerLevel level = (ServerLevel) getLevel();
        try {
            Rotation way = Rotation.values()[turn];
            Blueprint site = BlueprintLibrary.load(level.getServer(), blueprint).turned(way);
            WorkPlan plan = ConstructionPlan.of(site, BlockPos.of(from));
            boolean fits = !site.settings().isEmpty() && !upgrade.getStackInSlot(0).isEmpty();
            if (fits) {
                AutomationFitting wanted = AutomationFitting.of(site, way, BlockPos.of(from));
                String danger = wanted.danger(level);
                String warning = danger == null ? wanted.warning(level) : null;
                if (danger != null) {
                    refuse(danger);
                    return;
                }
                if (warning != null && !(warning + AGAIN).equals(note)) {
                    refuse(warning + AGAIN);
                    return;
                }
            }
            WorkJob job = BuildJobs.construct(level, plan, blueprint, way, null, owner());
            if (order(level, plan, plan.bounds(), job)) {
                if (fits) {
                    fitJob = job.id().toString();
                    fitBlueprint = blueprint;
                    fitFrom = from;
                    fitTurn = turn;
                    fitting = null;
                } else if (!site.settings().isEmpty()) {
                    note = "no Automation Upgrade: pipes stay apart, machines unset";
                }
            }
        } catch (BlueprintFormat.BlueprintException e) {
            refuse(e.getMessage());
        }
    }

    void salvage() {
        ServerLevel level = (ServerLevel) getLevel();
        BoundingBox box = BoundingBox.fromCorners(BlockPos.of(from), BlockPos.of(to));
        if (!near(box)) {
            refuse("site is out of range");
            return;
        }
        try {
            WorkPlan plan = SalvagePlan.of(level, box);
            order(level, plan, box, BuildJobs.salvage(level, plan, null, owner()));
        } catch (IllegalArgumentException e) {
            refuse(e.getMessage());
        }
    }

    private boolean near(BoundingBox box) {
        BlockPos here = getBlockPos();
        return Math.max(Math.abs(box.minX() - here.getX()), Math.abs(box.maxX() - here.getX())) <= RANGE &&
                Math.max(Math.abs(box.minZ() - here.getZ()), Math.abs(box.maxZ() - here.getZ())) <= RANGE;
    }

    private boolean order(ServerLevel level, WorkPlan plan, BoundingBox box, WorkJob job) {
        BlockPos.MutableBlockPos where = new BlockPos.MutableBlockPos();
        TerritoryVerdict verdict = SiteRules.survey(level, owner(), box, where);
        if (!isFormed()) {
            refuse("structure incomplete");
        } else if (current(level) != null || !fitJob.isEmpty()) {
            refuse("still busy with the last job");
        } else if (plan.orders().isEmpty()) {
            refuse("nothing to do there");
        } else if (!near(box)) {
            refuse("site is out of range");
        } else if (!verdict.allowed()) {
            refuse(verdict.reason() + " at " + where.toShortString());
        } else {
            WorkData.get(level).add(BuildJobs.reserve(job, id()));
            sound(WFSounds.DEPOT_PLOTTER.get(), rail().add(0, -2, 0));
            note = "";
            return true;
        }
        return false;
    }

    private void cancel() {
        ServerLevel level = (ServerLevel) getLevel();
        WorkBases.jobs(level, id()).stream().filter(job -> id().equals(BuildJobs.baseOf(job)))
                .forEach(job -> WorkData.get(level).cancel(job.id()));
        unfit();
        note = "";
    }

    //////////////////// screen ////////////////////

    @Override
    protected void status(List<Component> lines, ServerLevel level) {
        WorkJob job = current(level);
        if (job == null && fitting != null) {
            lines.add(Component.translatable("wfcore.gui.construction_depot.fitting", fitting.done(), fitting.size()));
            if (fitting.waiting() != null) {
                lines.add(Component.literal(fitting.waiting()).withStyle(ChatFormatting.GOLD));
            }
            return;
        }
        if (job == null) {
            lines.add(Component.translatable("wfcore.gui.construction_depot.idle"));
            return;
        }
        lines.add(Component.translatable("wfcore.gui.construction_depot.job", job.label(), job.queue().done(), job.queue().size(), out));
        if (job.suspended() != null) {
            lines.add(Component.literal(job.suspended()));
        } else if (job.queue().pending() > 0 && !supplied(level, job)) {
            Component wanted = WorkBases.needs(level, job).iterator().next().getDescription();
            lines.add(Component.translatable("wfcore.gui.construction_depot.needs", wanted));
        }
    }

    private void next(int step) {
        List<String> names = BlueprintLibrary.names(((ServerLevel) getLevel()).getServer());
        if (names.isEmpty()) {
            refuse("no blueprints on this server");
            return;
        }
        int at = names.indexOf(blueprint);
        blueprint = names.get(at < 0 ? 0 : Math.floorMod(at + step, names.size()));
        setChanged();
    }

    void insert(Player player) {
        ItemStack sheet = player.getMainHandItem().has(BuildSystem.BLUEPRINT) ? player.getMainHandItem() : player.getOffhandItem();
        BlueprintRef ref = sheet.get(BuildSystem.BLUEPRINT);
        if (ref == null) {
            refuse("no written blueprint in your hands");
            return;
        }
        BlueprintSpot spot = sheet.get(BuildSystem.SPOT);
        if (spot != null && !spot.level().equals(getLevel().dimension())) {
            refuse("its site is in another dimension");
            return;
        }
        blueprint = ref.key();
        if (spot != null) {
            from = spot.corner().asLong();
            turn = spot.turn().ordinal();
        }
        note = "";
        setChanged();
    }

    private void turn() {
        turn = (turn + 1) % 4;
        setChanged();
    }

    private String title() {
        return getLevel() instanceof ServerLevel level && !blueprint.isEmpty() ? BlueprintLibrary.title(level.getServer(), blueprint) : "";
    }

    private Flow corner(PosGuiData data, String key, java.util.function.LongSupplier get, java.util.function.LongConsumer set) {
        java.util.function.LongConsumer store = v -> {
            set.accept(v);
            setChanged();
        };
        return row().child(button(key, 34, () -> store.accept(data.getPlayer().blockPosition().asLong())))
                .child(number(44, -COORD, COORD, () -> BlockPos.getX(get.getAsLong()),
                        v -> store.accept(BlockPos.asLong(v, BlockPos.getY(get.getAsLong()), BlockPos.getZ(get.getAsLong())))))
                .child(number(32, -2032, 2031, () -> BlockPos.getY(get.getAsLong()),
                        v -> store.accept(BlockPos.asLong(BlockPos.getX(get.getAsLong()), v, BlockPos.getZ(get.getAsLong())))))
                .child(number(44, -COORD, COORD, () -> BlockPos.getZ(get.getAsLong()),
                        v -> store.accept(BlockPos.asLong(BlockPos.getX(get.getAsLong()), BlockPos.getY(get.getAsLong()), v))));
    }

    @Override
    protected void controls(Flow column, PosGuiData data, PanelSyncManager sync) {
        StringSyncValue chosen = sync.getOrCreateSyncHandler("blueprint", StringSyncValue.class,
                () -> new StringSyncValue(this::title));
        StringSyncValue turned = sync.getOrCreateSyncHandler("turn", StringSyncValue.class,
                () -> new StringSyncValue(() -> Integer.toString(turn * 90)));
        column.child(row().child(button("wfcore.gui.construction_depot.previous", 16, () -> next(-1)))
                .child(Text.dynamic(() -> chosen.getStringValue().isEmpty() ? Component.translatable("wfcore.gui.construction_depot.no_blueprint")
                        : Component.literal(chosen.getStringValue())).asWidget().width(128))
                .child(button("wfcore.gui.construction_depot.next", 16, () -> next(1))));
        column.child(row().child(button("wfcore.gui.construction_depot.insert", 108, () -> insert(data.getPlayer())))
                .child(button("wfcore.gui.construction_depot.turn", 30, this::turn))
                .child(Text.dynamic(() -> Component.literal(turned.getStringValue() + "\u00b0")).asWidget().width(22)));
        sync.registerSlotGroup("upgrade", 1);
        column.child(corner(data, "wfcore.gui.construction_depot.from", () -> from, v -> from = v));
        column.child(corner(data, "wfcore.gui.construction_depot.to", () -> to, v -> to = v));
        column.child(row().child(new ItemSlot().slot(new ModularSlot(upgrade.storage, 0).slotGroup("upgrade")).background(GTGuiTextures.SLOT)
                .tooltip(tip -> tip.addLine(Text.lang("wfcore.gui.construction_depot.upgrade"))))
                .child(button("wfcore.gui.construction_depot.build", 43, this::build))
                .child(button("wfcore.gui.construction_depot.salvage", 43, this::salvage))
                .child(button("wfcore.gui.construction_depot.cancel", 43, this::cancel)));
    }
}
