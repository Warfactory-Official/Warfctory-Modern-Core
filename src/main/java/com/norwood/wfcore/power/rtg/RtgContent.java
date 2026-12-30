package com.norwood.wfcore.power.rtg;

import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.api.data.RotationState;
import com.gregtechceu.gtceu.api.data.tag.TagPrefix;
import com.gregtechceu.gtceu.api.machine.MachineDefinition;
import com.gregtechceu.gtceu.api.machine.multiblock.PartAbility;
import com.gregtechceu.gtceu.api.registry.registrate.entry.MachineEntry;
import com.gregtechceu.gtceu.common.data.GTMachines;
import com.gregtechceu.gtceu.common.data.GTMaterials;
import com.gregtechceu.gtceu.common.data.GTRecipeTypes;
import com.gregtechceu.gtceu.data.recipe.CustomTags;

import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.recipes.RecipeOutput;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.world.item.Item;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.registries.RegisterEvent;

import com.mojang.serialization.Codec;
import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.reactor.ReactorContent;
import com.norwood.wfcore.reactor.ReactorTuning;
import com.tterrag.registrate.util.entry.ItemEntry;
import com.tterrag.registrate.util.nullness.NonNullFunction;
import com.wf.wflib.recon.api.ReconTargets;

import static com.norwood.wfcore.WFCore.WF_MACHINES;

/** Radioisotope energy hatches and their pellets. */
@EventBusSubscriber(modid = WFCore.MOD_ID, bus = EventBusSubscriber.Bus.MOD)
public final class RtgContent {

    /** Energy hatch of its own kind: only machines of {@link RtgWhitelist} take it. */
    public static final PartAbility RTG_ENERGY = new PartAbility("rtg_energy");

    public static final ReactorTuning TUNING = ReactorTuning.create("rtg");
    static final ReactorTuning.Setting DECAY_STEP = TUNING.setting("decay_step_ticks", 100);
    static final ReactorTuning.Setting BUFFER_TICKS = TUNING.setting("buffer_ticks", 16);
    /** Thermal signature of a hatch per EU/t its pellets make. */
    static final ReactorTuning.Setting HEAT_PER_EU = TUNING.setting("thermal_signature_per_eu_t", 0.004);
    /** EU/t of one fresh pellet. */
    static final ReactorTuning.Column POWER = TUNING.column("power", 32);
    /** Real days of loaded time until the pellet is spent. */
    static final ReactorTuning.Column LIFE_DAYS = TUNING.column("life_days", 14);
    /** Share of its power a pellet still makes just before it is spent. */
    static final ReactorTuning.Column END_SHARE = TUNING.column("end_share", 0.94);

    public static final int MV_SLOTS = 4, HV_SLOTS = 16;

    public static final DataComponentType<Integer> USED_TICKS = DataComponentType.<Integer>builder()
            .persistent(Codec.INT).networkSynchronized(ByteBufCodecs.VAR_INT).build();

    public static MachineEntry<MachineDefinition> MV_HATCH, HV_HATCH;
    public static ItemEntry<RtgPelletItem> STRONTIUM_PELLET, PLUTONIUM_PELLET, POLONIUM_PELLET;
    public static ItemEntry<Item> SPENT_PELLET, STRONTIUM;

    private RtgContent() {}

    @SubscribeEvent
    static void register(RegisterEvent event) {
        event.register(Registries.DATA_COMPONENT_TYPE, WFCore.id("rtg_used_ticks"), () -> USED_TICKS);
    }

    public static void init() {
        STRONTIUM = item("rtg_strontium_90", "Strontium-90 Capsule", Item::new);
        STRONTIUM_PELLET = pellet("strontium_90", "Strontium-90 RTG Pellet", 12, 21, 0.9);
        PLUTONIUM_PELLET = pellet("plutonium_238", "Plutonium-238 RTG Pellet", 32, 14, 0.94);
        POLONIUM_PELLET = pellet("polonium_210", "Polonium-210 RTG Pellet", 64, 3, 0.35);
        SPENT_PELLET = item("rtg_pellet_spent", "Spent RTG Pellet", Item::new);
        MV_HATCH = hatch("mv_rtg_hatch", "MV RTG Hatch", GTValues.MV, MV_SLOTS);
        HV_HATCH = hatch("hv_rtg_hatch", "HV RTG Hatch", GTValues.HV, HV_SLOTS);
    }

    private static <T extends Item> ItemEntry<T> item(String id, String lang, NonNullFunction<Item.Properties, T> factory) {
        return WF_MACHINES.item(id, factory)
                .lang(lang)
                .model((ctx, prov) -> prov.generated(ctx, WFCore.id("item/rtg/" + id)))
                .register();
    }

    private static ItemEntry<RtgPelletItem> pellet(String isotope, String lang, double power, double days, double endShare) {
        String id = "rtg_pellet_" + isotope;
        TUNING.addFuel(WFCore.id(id)).with(POWER, power).with(LIFE_DAYS, days).with(END_SHARE, endShare);
        return item(id, lang, RtgPelletItem::new);
    }

    private static MachineEntry<MachineDefinition> hatch(String id, String lang, int tier, int slots) {
        return WF_MACHINES.machine(id, info -> new RtgHatchMachine(info, tier, slots))
                .langValue(lang)
                .rotationState(RotationState.ALL)
                .abilities(RTG_ENERGY)
                .tier(tier)
                .overlayTieredHullModel("rtg_hatch")
                .tooltips(Component.translatable("wfcore.rtg.hatch.tooltip0", GTValues.VNF[tier], slots),
                        Component.translatable("wfcore.rtg.hatch.tooltip1"),
                        Component.translatable("wfcore.rtg.hatch.tooltip2"))
                .register();
    }

    /** Runs at common setup, after the scripts' numbers are in. */
    public static void commonSetup() {
        ReactorContent.radioactive(STRONTIUM.get(), 8);
        ReactorContent.radioactive(STRONTIUM_PELLET.get(), 6);
        ReactorContent.radioactive(PLUTONIUM_PELLET.get(), 15);
        ReactorContent.radioactive(POLONIUM_PELLET.get(), 25);
        ReactorContent.radioactive(SPENT_PELLET.get(), 1);
        ReconTargets.SOURCES.register(WFCore.id("rtg"), 0, new RtgSignatures());
    }

    public static void addRecipes(RecipeOutput provider) {
        pelletRecipe(provider, STRONTIUM.get(), STRONTIUM_PELLET.get(), "strontium_90");
        pelletRecipe(provider, BuiltInRegistries.ITEM.get(WFCore.id("isotope_plutonium_238")), PLUTONIUM_PELLET.get(), "plutonium_238");
        pelletRecipe(provider, BuiltInRegistries.ITEM.get(WFCore.id("isotope_polonium_210")), POLONIUM_PELLET.get(), "polonium_210");
        GTRecipeTypes.CENTRIFUGE_RECIPES.recipeBuilder(WFCore.id("rtg/spent_pellet"))
                .inputItems(SPENT_PELLET.get())
                .outputItems(TagPrefix.dust, GTMaterials.Iron, 1)
                .outputItems(TagPrefix.dustSmall, GTMaterials.Lead, 1)
                .duration(200).EUt(GTValues.VA[GTValues.MV]).save(provider);
        GTRecipeTypes.ASSEMBLER_RECIPES.recipeBuilder(WFCore.id("rtg/mv_rtg_hatch"))
                .inputItems(GTMachines.HULL[GTValues.MV].asStack())
                .inputItems(TagPrefix.plate, GTMaterials.Lead, 8)
                .inputItems(CustomTags.MV_CIRCUITS, 2)
                .outputItems(MV_HATCH.asStack())
                .duration(200).EUt(GTValues.VA[GTValues.MV]).save(provider);
        GTRecipeTypes.ASSEMBLER_RECIPES.recipeBuilder(WFCore.id("rtg/hv_rtg_hatch"))
                .inputItems(GTMachines.HULL[GTValues.HV].asStack())
                .inputItems(TagPrefix.plate, GTMaterials.Lead, 24)
                .inputItems(CustomTags.HV_CIRCUITS, 2)
                .outputItems(HV_HATCH.asStack())
                .duration(400).EUt(GTValues.VA[GTValues.HV]).save(provider);
    }

    private static void pelletRecipe(RecipeOutput provider, Item isotope, Item pellet, String key) {
        GTRecipeTypes.ASSEMBLER_RECIPES.recipeBuilder(WFCore.id("rtg/pellet_" + key))
                .inputItems(isotope)
                .inputItems(TagPrefix.plate, GTMaterials.Iron, 2)
                .outputItems(pellet)
                .duration(200).EUt(GTValues.VA[GTValues.MV]).save(provider);
    }
}
