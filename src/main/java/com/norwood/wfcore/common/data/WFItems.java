package com.norwood.wfcore.common.data;

import com.gregtechceu.gtceu.api.GTValues;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;

import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.powerline.ACConductor;
import com.norwood.wfcore.powerline.ACConductorItem;
import com.norwood.wfcore.common.item.BoltToolItem;
import com.norwood.wfcore.common.item.DetonatorItem;
import com.norwood.wfcore.common.item.PackagedVehicleItem;
import com.norwood.wfcore.common.item.SiegeDefenseTesterItem;
import com.norwood.wfcore.gunworks.MillCutterItem;
import com.norwood.wfcore.gunworks.StampDieItem;
import com.norwood.wfcore.lifesupport.LifeSupportPack;
import com.norwood.wfcore.pressuretank.PressureTank;
import com.norwood.wfcore.rack.RackCard;
import com.norwood.wfcore.rack.RackCardItem;
import com.tterrag.registrate.util.entry.ItemEntry;
import com.tterrag.registrate.util.nullness.NonNullBiConsumer;

import java.util.LinkedHashMap;
import java.util.Map;

import static com.norwood.wfcore.WFCore.WF_MACHINES;

public class WFItems {

    public static ItemEntry<BoltToolItem> BOLT_TOOL;
    public static ItemEntry<DetonatorItem> DETONATOR;
    public static ItemEntry<PackagedVehicleItem> PACKAGED_VEHICLE;
    public static ItemEntry<SiegeDefenseTesterItem> SIEGE_DEFENSE_TESTER;

    @SuppressWarnings("unchecked")
    public static final ItemEntry<ACConductorItem>[] AC_CONDUCTORS = new ItemEntry[ACConductor.VALUES.length];
    public static ItemEntry<Item> INSULATOR_PORCELAIN;
    public static ItemEntry<Item> INSULATOR_GLASS;
    public static ItemEntry<Item> INSULATOR_COMPOSITE;
    public static ItemEntry<Item> SHIELD_WIRE;
    public static ItemEntry<Item> SURGE_ARRESTER;

    public static ItemEntry<Item> VEHICLE_ENGINE_TRUCK;
    public static ItemEntry<Item> VEHICLE_ENGINE_TANK;
    public static ItemEntry<Item> AUTOMATION_UPGRADE;
    public static ItemEntry<MillCutterItem> TOOL_STEEL_CUTTER;
    public static ItemEntry<MillCutterItem> HIGH_SPEED_STEEL_CUTTER;
    public static ItemEntry<MillCutterItem> TUNGSTEN_CARBIDE_CUTTER;
    public static ItemEntry<StampDieItem> STAMPING_DIE;
    public static final Map<RackCard, ItemEntry<RackCardItem>> RACK_CARDS = new LinkedHashMap<>();

    public static void init() {
        BOLT_TOOL = WF_MACHINES.item("bolt_tool", BoltToolItem::new)
                .lang("Bolt Tool")
                .model((ctx, prov) -> prov.generated(ctx, WFCore.id("item/bolt_tool")))
                .register();

        DETONATOR = WF_MACHINES.item("detonator", DetonatorItem::new)
                .lang("Detonator")
                .properties(p -> p.stacksTo(1))
                .model((ctx, prov) -> prov.generated(ctx, WFCore.id("item/detonator")))
                .register();

        AUTOMATION_UPGRADE = WF_MACHINES.item("automation_upgrade", Item::new)
                .lang("Automation Upgrade")
                .properties(p -> p.stacksTo(1))
                .model((ctx, prov) -> prov.generated(ctx, WFCore.id("item/automation_upgrade")))
                .register();

        TOOL_STEEL_CUTTER = cutter("tool_steel", "Tool Steel", 0.6F, 48);
        HIGH_SPEED_STEEL_CUTTER = cutter("high_speed_steel", "High-Speed Steel", 0.68F, 128);
        TUNGSTEN_CARBIDE_CUTTER = cutter("tungsten_carbide", "Tungsten Carbide", 0.75F, 320);

        STAMPING_DIE = WF_MACHINES.item("stamping_die", StampDieItem::new)
                .properties(p -> p.stacksTo(1))
                .model(NonNullBiConsumer.noop())
                .register();

        for (RackCard card : RackCard.ALL) {
            RACK_CARDS.put(card, WF_MACHINES.item("rack_" + card.id(), p -> new RackCardItem(p, card))
                    .lang(GTValues.VN[card.tier()] + " " + card.kind().label)
                    .model((ctx, prov) -> prov.generated(ctx, WFCore.id("item/rack_" + card.id())))
                    .register());
        }

        PACKAGED_VEHICLE = WF_MACHINES.item("packaged_vehicle", PackagedVehicleItem::new)
                .lang("Packaged Vehicle")
                .model((ctx, prov) -> prov.generated(ctx, ResourceLocation.fromNamespaceAndPath("minecraft", "item/minecart")))
                .register();

        SIEGE_DEFENSE_TESTER = WF_MACHINES.item("siege_defense_tester", SiegeDefenseTesterItem::new)
                .lang("Siege Difficulty Probe")
                .model(NonNullBiConsumer.noop())
                .register();

        for (ACConductor c : ACConductor.VALUES) {
            AC_CONDUCTORS[c.ordinal()] = WF_MACHINES.item("ac_conductor_" + c.id, p -> new ACConductorItem(p, c))
                    .model(NonNullBiConsumer.noop())
                    .register();
        }
        INSULATOR_PORCELAIN = WF_MACHINES.item("insulator_porcelain", Item::new)
                .model(NonNullBiConsumer.noop()).register();
        INSULATOR_GLASS = WF_MACHINES.item("insulator_glass", Item::new)
                .model(NonNullBiConsumer.noop()).register();
        INSULATOR_COMPOSITE = WF_MACHINES.item("insulator_composite", Item::new)
                .model(NonNullBiConsumer.noop()).register();
        SHIELD_WIRE = WF_MACHINES.item("shield_wire", Item::new)
                .model(NonNullBiConsumer.noop()).register();
        SURGE_ARRESTER = WF_MACHINES.item("surge_arrester", Item::new)
                .model(NonNullBiConsumer.noop()).register();

        VEHICLE_ENGINE_TRUCK = WF_MACHINES.item("vehicle_engine_truck", Item::new)
                .lang("Truck Engine")
                .model(NonNullBiConsumer.noop()).register();
        VEHICLE_ENGINE_TANK = WF_MACHINES.item("vehicle_engine_tank", Item::new)
                .lang("Tank Power Pack")
                .model(NonNullBiConsumer.noop()).register();
        PressureTank.init();
        LifeSupportPack.init();
    }

    private static ItemEntry<MillCutterItem> cutter(String metal, String lang, float limit, int parts) {
        String name = "cutter_" + metal;
        return WF_MACHINES.item(name, p -> new MillCutterItem(p, limit))
                .lang(lang + " End Mill")
                .properties(p -> p.durability(parts))
                .model((ctx, prov) -> prov.generated(ctx, WFCore.id("item/" + name)))
                .register();
    }
}
