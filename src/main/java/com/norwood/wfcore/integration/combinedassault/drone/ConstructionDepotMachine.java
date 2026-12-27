package com.norwood.wfcore.integration.combinedassault.drone;

import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

import org.apache.commons.lang3.StringUtils;
import org.jetbrains.annotations.Nullable;

import brachy.modularui.factory.PosGuiData;
import brachy.modularui.screen.ModularPanel;
import brachy.modularui.screen.UISettings;
import brachy.modularui.value.sync.PanelSyncManager;
import com.gregtechceu.gtceu.api.blockentity.BlockEntityCreationInfo;
import com.gregtechceu.gtceu.api.capability.recipe.IO;
import com.gregtechceu.gtceu.api.machine.trait.notifiable.NotifiableItemStackHandler;
import com.gregtechceu.gtceu.api.sync_system.annotations.SaveField;
import com.norwood.wfcore.client.render.gltf.AnimTransition;
import com.norwood.wfcore.common.data.WFItems;
import com.norwood.wfcore.common.sound.WFSounds;
import com.norwood.wfcore.integration.combinedassault.drone.automation.AutomationFitting;
import com.wf.wflib.build.api.BlueprintLibrary;
import com.wf.wflib.build.api.BuildContent;
import com.wf.wflib.build.api.ConstructionPlan;
import com.wf.wflib.build.api.Placement;
import com.wf.wflib.build.api.SalvagePlan;
import com.wf.wflib.build.api.SiteRules;
import com.wf.wflib.build.api.Blueprint;
import com.wf.wflib.build.api.BlueprintFormat;
import com.wf.wflib.build.api.BuildJobs;
import com.wf.wflib.build.api.WorkBase;
import com.wf.wflib.build.api.WorkBases;
import com.wf.wflib.build.api.WorkPlan;
import com.wf.wflib.build.api.BlueprintRef;
import com.wf.wflib.build.api.BlueprintSpot;
import com.wf.wflib.compat.api.TerritoryVerdict;
import com.wf.wflib.drone.api.DroneEntity;
import com.wf.wflib.drone.api.DroneMission;
import com.wf.wflib.work.api.WorkData;
import com.wf.wflib.work.api.WorkJob;
import com.wf.wflib.work.api.WorkQueue;
import com.wf.wflib.work.api.WorkStatus;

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
    static final int RANGE = 128;
    private static final double CRUISE = 12;
    private static final int LAUNCH = 30;
    /** Trolley one way and load down, tools/drone_base_models.py. */
    private static final int HOIST_HALF = 80;
    private static final int PADS = 4;
    private static final String KEY = "wfcore.gui.construction_depot.";
    private static final int COUNTED_PER_TICK = 2000;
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
    private boolean salvage;
    private Map<Item, Integer> returning = Map.of();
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
        BoundingBox box = box();
        if (!near(box)) {
            refuse("site is out of range");
            return;
        }
        try {
            WorkPlan plan = SalvagePlan.of(level, box);
            if (order(level, plan, box, BuildJobs.salvage(level, plan, null, owner()))) {
                returning = plan.bill();
            }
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

    void cancel() {
        ServerLevel level = (ServerLevel) getLevel();
        WorkBases.jobs(level, id()).stream().filter(job -> id().equals(BuildJobs.baseOf(job)))
                .forEach(job -> WorkData.get(level).cancel(job.id()));
        unfit();
        note = "";
    }

    //////////////////// screen ////////////////////

    /** Of the chosen blueprint, or of the box to clear. */
    private BlueprintSketch sketch = BlueprintSketch.EMPTY;
    private String sketched = "";
    private Vec3i size = Vec3i.ZERO;
    private int blocks;
    private Map<Item, Integer> bill = Map.of();
    /** Of the running job, recounted every so often. */
    private Map<Item, Integer> left = Map.of();
    private UUID counted;
    private long countAt;

    BlueprintSketch sketch() {
        return sketch;
    }

    private BoundingBox box() {
        return BoundingBox.fromCorners(BlockPos.of(from), BlockPos.of(to));
    }

    private void draw(ServerLevel level) {
        BoundingBox box = box();
        String wanted = salvage ? box.getLength().toShortString() : blueprint;
        if (wanted.equals(sketched)) {
            return;
        }
        sketched = wanted;
        bill = Map.of();
        blocks = 0;
        size = Vec3i.ZERO;
        sketch = BlueprintSketch.EMPTY;
        if (salvage) {
            size = box.getLength().offset(1, 1, 1);
            sketch = BlueprintSketch.box(size);
            return;
        }
        if (blueprint.isEmpty()) {
            return;
        }
        try {
            Blueprint site = BlueprintLibrary.load(level.getServer(), blueprint);
            size = site.size();
            blocks = site.blocks();
            sketch = BlueprintSketch.of(site);
            int[] counts = new int[site.palette().size()];
            for (int cell : site.cells()) {
                counts[cell]++;
            }
            bill = bill(site.palette(), counts);
        } catch (BlueprintFormat.BlueprintException e) {
            refuse(e.getMessage());
        }
    }

    private static Map<Item, Integer> bill(List<BlockState> palette, int[] counts) {
        Map<Item, Integer> bill = new HashMap<>();
        for (int i = 1; i < counts.length; i++) {
            BlockState state = palette.get(i);
            Item item = counts[i] == 0 || Placement.derived(state) ? null : WorkPlan.itemFor(state);
            if (item != null) {
                bill.merge(item, counts[i] * WorkPlan.costOf(state), Integer::sum);
            }
        }
        return bill;
    }

    private Map<Item, Integer> left(ServerLevel level, WorkJob job) {
        WorkQueue queue = job.queue();
        if (job.id().equals(counted) && getOffsetTimer() < countAt) {
            return left;
        }
        counted = job.id();
        countAt = getOffsetTimer() + Math.max(RETRY, queue.size() / COUNTED_PER_TICK);
        try {
            List<BlockState> palette = BlueprintLibrary.palette(level.getServer(), BuildJobs.blueprintOf(job));
            int[] counts = new int[palette.size()];
            for (int id = queue.first(); id < queue.size(); id++) {
                if (queue.statusOf(id) != WorkStatus.DONE) {
                    counts[queue.order(id).data()]++;
                }
            }
            left = bill(palette, counts);
        } catch (BlueprintFormat.BlueprintException e) {
            left = Map.of();
        }
        return left;
    }

    DepotView view() {
        ServerLevel level = (ServerLevel) getLevel();
        if (!isFormed()) {
            return DepotView.EMPTY;
        }
        draw(level);
        WorkJob job = current(level);
        boolean clearing = job != null && BuildJobs.blueprintOf(job) == null;
        boolean busy = job != null || !fitJob.isEmpty();
        Map<Item, Integer> goods = salvage ? clearing || out > 0 ? returning : Map.of() : job != null && !clearing ? left(level, job) : busy ? Map.of() : bill;
        List<DepotView.Material> materials = goods.entrySet().stream().map(entry -> new DepotView.Material(
                new PortView.Goods(new ItemStack(entry.getKey())), salvage ? -1
                        : inputs.stream().mapToInt(bus -> bus.countItem(entry.getKey())).sum(), entry.getValue()))
                .sorted(Comparator.comparing((DepotView.Material material) -> material.have() >= material.count())
                        .thenComparing(DepotView.Material::count, Comparator.reverseOrder())
                        .thenComparing(material -> material.item().stack().getDescriptionId()))
                .limit(DepotView.MATERIALS).toList();
        int tone = DroneScreen.PLAIN;
        Component head = Component.translatable(KEY + (salvage ? "ready.salvage" : blueprint.isEmpty() ? "no_blueprint" : "ready.build"));
        Component help = Component.translatable(KEY + (salvage ? "ready.salvage.help" : blueprint.isEmpty() ? "choose" : "ready.build.help"));
        if (!note.isEmpty()) {
            tone = note.endsWith(AGAIN) || busy ? DroneScreen.WAITING : DroneScreen.BAD;
            head = Component.translatable(KEY + (busy ? "careful" : tone == DroneScreen.WAITING ? "check" : "refused"));
            help = Component.literal(StringUtils.capitalize(note));
        } else if (busy && out == 0 && flyable() == 0) {
            tone = DroneScreen.WAITING;
            head = Component.translatable("wfcore.gui.drone_port.note." + (drones() == 0 ? "no_drones" : "no_charge"));
            help = Component.translatable("wfcore.gui.drone_port.note." + (drones() == 0 ? "no_drones" : "no_charge") + ".help");
        } else if (job != null && job.suspended() != null) {
            tone = DroneScreen.WAITING;
            head = Component.translatable(KEY + "paused");
            help = Component.literal(job.suspended());
        } else if (job != null && !clearing && job.queue().pending() > 0 && !supplied(level, job)) {
            Item wanted = WorkBases.needs(level, job).iterator().next();
            tone = DroneScreen.WAITING;
            head = Component.translatable(KEY + "needs", wanted.getDescription());
            help = Component.translatable(KEY + "needs.help", Math.max(1, left(level, job).getOrDefault(wanted, 1)));
        } else if (job != null) {
            tone = DroneScreen.GOOD;
            head = Component.translatable(KEY + (clearing ? "clearing" : "building"));
            help = Component.translatable(KEY + (clearing ? "clearing.help" : "building.help"), out);
        } else if (busy) {
            tone = fitting != null && fitting.waiting() != null ? DroneScreen.WAITING : DroneScreen.GOOD;
            head = Component.translatable(KEY + "joining");
            help = tone == DroneScreen.WAITING ? Component.literal(fitting.waiting()) : Component.translatable(KEY + "joining.help");
        }
        BlockPos middle = salvage ? box().getCenter() : BlockPos.of(from);
        Vec3i shown = salvage || turn % 2 == 0 ? size : new Vec3i(size.getZ(), size.getY(), size.getX());
        return new DepotView(stored(), drones(), flyable(), out, title(), blocks, shown, turn, salvage,
                Math.max(Math.abs(middle.getX() - getBlockPos().getX()), Math.abs(middle.getZ() - getBlockPos().getZ())), busy, clearing,
                job != null ? job.queue().done() : busy ? 1 : 0, job != null ? job.queue().size() : busy ? 1 : 0,
                fitting != null ? fitting.done() : 0, fitting != null ? fitting.size() : 0, goods.size(), materials, tone, head, help);
    }

    void next(int step) {
        List<String> names = BlueprintLibrary.names(((ServerLevel) getLevel()).getServer());
        if (names.isEmpty()) {
            refuse("no blueprints on this server");
            return;
        }
        int at = names.indexOf(blueprint);
        blueprint = names.get(at < 0 ? 0 : Math.floorMod(at + step, names.size()));
        note = "";
        setChanged();
    }

    void salvage(boolean on) {
        salvage = on;
        note = "";
        setChanged();
    }

    void insert(Player player) {
        ItemStack sheet = player.getMainHandItem().has(BuildContent.BLUEPRINT) ? player.getMainHandItem() : player.getOffhandItem();
        BlueprintRef ref = sheet.get(BuildContent.BLUEPRINT);
        if (ref == null) {
            refuse("no written blueprint in your hands");
            return;
        }
        BlueprintSpot spot = sheet.get(BuildContent.SPOT);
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

    void turn() {
        turn = (turn + 1) % 4;
        setChanged();
    }

    private String title() {
        return getLevel() instanceof ServerLevel level && !blueprint.isEmpty() ? BlueprintLibrary.title(level.getServer(), blueprint) : "";
    }

    @Override
    public ModularPanel<?> buildUI(PosGuiData data, PanelSyncManager sync, UISettings settings) {
        return isFormed() ? ConstructionDepotGui.build(this, data, sync) : super.buildUI(data, sync, settings);
    }
}
