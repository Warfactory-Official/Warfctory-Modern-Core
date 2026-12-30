package com.norwood.wfcore.power.turbine;

import com.gregtechceu.gtceu.api.data.chemical.ChemicalHelper;
import com.gregtechceu.gtceu.api.data.chemical.material.Material;
import com.gregtechceu.gtceu.api.data.chemical.material.properties.PropertyKey;
import com.gregtechceu.gtceu.api.data.chemical.material.properties.RotorProperty;
import com.gregtechceu.gtceu.api.data.chemical.material.stack.MaterialEntry;
import com.gregtechceu.gtceu.api.data.tag.TagPrefix;
import com.gregtechceu.gtceu.api.item.ComponentItem;
import com.gregtechceu.gtceu.api.registry.GTRegistries;
import com.gregtechceu.gtceu.common.data.GTItems;
import com.gregtechceu.gtceu.common.item.behavior.TurbineRotorBehaviour;
import com.gregtechceu.gtceu.data.recipe.VanillaRecipeHelper;

import net.minecraft.ChatFormatting;
import net.minecraft.data.recipes.RecipeOutput;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.reactor.ReactorTuning;
import com.tterrag.registrate.util.entry.ItemEntry;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static com.norwood.wfcore.WFCore.WF_MACHINES;

/** What turbine rotors of each metal do, and the rotor of the small turbines. Large ones use GregTech's. */
public final class TurbineRotors {

    /** Rotor metals, each keyed by its plate. */
    public static final ReactorTuning TUNING = ReactorTuning.create("turbine_rotors");

    static final ReactorTuning.Setting SMALL_DURABILITY = TUNING.setting("small_rotor_durability", 200);
    static final ReactorTuning.Setting WORN_WARNING = TUNING.setting("worn_warning_share", 0.9);
    static final ReactorTuning.Setting SPENT_BLAST = TUNING.setting("worn_out_blast_power", 1.5);
    static final ReactorTuning.Setting THROW_SPEED = TUNING.setting("thrown_blocks_per_tick", 1.3);
    static final ReactorTuning.Setting THROW_DAMAGE = TUNING.setting("thrown_damage_at_1_block_per_tick", 24);
    static final ReactorTuning.Setting SMASH_BLAST = TUNING.setting("thrown_wall_blast_power", 1.8);

    static final ReactorTuning.Column FLOW = TUNING.column("flow_factor", 1);
    static final ReactorTuning.Column TOLERANCE = TUNING.column("flow_tolerance", 0);
    static final ReactorTuning.Column INERTIA = TUNING.column("inertia_factor", 1);
    static final ReactorTuning.Column THROW_LIMIT = TUNING.column("throw_limit_factor", 1);
    static final ReactorTuning.Column WEAR = TUNING.column("wear_factor", 1);
    static final ReactorTuning.Column HEAT = TUNING.column("extra_flame_celsius", 0);
    static final ReactorTuning.Column SHATTERS = TUNING.column("shatters", 0);

    /** Specialists in the order of their item models. */
    private static final List<String> SPECIALISTS = new ArrayList<>();

    static {
        metal("aluminium").with(INERTIA, 0.4).with(THROW_LIMIT, 0.9);
        metal("invar").with(TOLERANCE, 0.2).with(FLOW, 0.85);
        metal("magnalium").with(FLOW, 1.4).with(WEAR, 3);
        metal("ultimet").with(WEAR, 0.4).with(FLOW, 0.9);
        metal("tungsten").with(INERTIA, 3).with(HEAT, 250).with(FLOW, 0.9);
        metal("tungsten_carbide").with(WEAR, 0.5).with(THROW_LIMIT, 0.9).with(SHATTERS, 1);
    }

    private static Map<Material, Metal> metals = Map.of();
    /** In the same order on both sides. */
    private static List<Metal> known = List.of();

    public static ItemEntry<ComponentItem> SMALL;

    private TurbineRotors() {}

    private static ReactorTuning.Fuel metal(String name) {
        SPECIALISTS.add(name);
        return TUNING.addFuel(ResourceLocation.fromNamespaceAndPath("gtceu", name + "_plate"));
    }

    /** A rotor metal. {@code index} counts from 1. */
    public record Metal(int index, Material material, RotorProperty stats, ReactorTuning.Fuel row) {

        /** Flow factor on top of GregTech's rotor power. */
        public double flow() {
            return row.get(FLOW);
        }

        /** Share of the optimal flow it may be off without loss. */
        public double tolerance() {
            return row.get(TOLERANCE);
        }

        public double inertia() {
            return row.get(INERTIA);
        }

        /** On the speed or strain that throws it. */
        public double throwLimit() {
            return row.get(THROW_LIMIT);
        }

        public double wear() {
            return row.get(WEAR);
        }

        public double extraHeat() {
            return row.get(HEAT);
        }

        /** Breaks up in the casing instead of leaving it. */
        public boolean shatters() {
            return row.get(SHATTERS) != 0;
        }

        public int color() {
            return 0xFF000000 | material.getMaterialRGB();
        }

        public List<Component> traits() {
            List<Component> out = new ArrayList<>();
            if (flow() != 1) out.add(trait("flow", flow() > 1, percent(flow() - 1)));
            if (tolerance() > 0) out.add(trait("tolerance", true, "%d%%".formatted(Math.round(tolerance() * 100))));
            if (wear() != 1) out.add(trait("wear", wear() < 1, percent(wear() - 1)));
            if (inertia() != 1) out.add(trait(inertia() < 1 ? "light" : "heavy", true, percent(inertia() - 1)));
            if (extraHeat() > 0) out.add(trait("heat", true, (int) extraHeat()));
            if (throwLimit() != 1) out.add(trait("throw", throwLimit() > 1, percent(throwLimit() - 1)));
            if (shatters()) out.add(trait("shatters", true));
            return out;
        }
    }

    private static Component trait(String key, boolean good, Object... args) {
        return Component.translatable("wfcore.power.rotor." + key, args).withStyle(good ? ChatFormatting.GREEN : ChatFormatting.RED);
    }

    private static String percent(double share) {
        return "%+d%%".formatted(Math.round(share * 100));
    }

    public static boolean isLarge(ItemStack stack) {
        return stack.is(GTItems.TURBINE_ROTOR.get());
    }

    public static boolean isSmall(ItemStack stack) {
        return stack.is(SMALL.get());
    }

    /** What {@code stack} is made of, null when it is no usable rotor. */
    @Nullable
    public static Metal metal(ItemStack stack) {
        if (isSmall(stack)) return metals.get(SmallRotorItem.INSTANCE.getPartMaterial(stack));
        return isLarge(stack) ? metals.get(TurbineRotorBehaviour.getBehaviour(stack).getPartMaterial(stack)) : null;
    }

    @Nullable
    static Metal metal(int index) {
        return index == 0 ? null : known.get(index - 1);
    }

    public static List<Metal> metals() {
        return known;
    }

    /** A new rotor for the small turbines, or GregTech's large one. */
    public static ItemStack rotor(Material material, boolean small) {
        ItemStack stack = small ? SMALL.asStack() : GTItems.TURBINE_ROTOR.asStack();
        if (small) SmallRotorItem.INSTANCE.setPartMaterial(stack, material);
        else TurbineRotorBehaviour.getBehaviour(stack).setPartMaterial(stack, material);
        return stack;
    }

    /** Number of the item model of {@code stack}, 0 = the plain one. */
    public static int model(ItemStack stack) {
        Metal metal = metal(stack);
        return metal == null ? 0 : SPECIALISTS.indexOf(metal.material.getName()) + 1;
    }

    public static void init() {
        SMALL = WF_MACHINES.item("small_turbine_rotor", ComponentItem::new)
                .lang("Small %s Turbine Rotor")
                .properties(p -> p.stacksTo(1))
                .model((ctx, prov) -> {})
                .color(() -> SmallRotorItem::color)
                .onRegister(GTItems.attach(SmallRotorItem.INSTANCE))
                .register();
        ThrownRotorEntity.register();
    }

    /** After the scripts' numbers are in. */
    public static void commonSetup() {
        List<Material> materials = new ArrayList<>();
        for (Material material : GTRegistries.MATERIALS) {
            if (material.hasProperty(PropertyKey.ROTOR) && material.hasProperty(PropertyKey.INGOT)) materials.add(material);
        }
        materials.sort(Comparator.comparing(material -> material.getResourceLocation().toString()));
        Map<Material, Metal> next = new LinkedHashMap<>();
        for (Material material : materials) {
            next.put(material, new Metal(next.size() + 1, material, material.getProperty(PropertyKey.ROTOR),
                    TUNING.addFuel(material.getResourceLocation().withSuffix("_plate"))));
        }
        metals = next;
        known = List.copyOf(next.values());
    }

    public static void addRecipes(RecipeOutput provider) {
        for (Metal metal : known) {
            Material material = metal.material;
            if (ChemicalHelper.get(TagPrefix.plate, material).isEmpty() || ChemicalHelper.get(TagPrefix.rod, material).isEmpty()) continue;
            VanillaRecipeHelper.addShapedRecipe(provider, WFCore.id("reactor/turbine/small_rotor_" + material.getName()),
                    rotor(material, true),
                    "hPf", "PRP", " P ",
                    'P', new MaterialEntry(TagPrefix.plate, material),
                    'R', new MaterialEntry(TagPrefix.rod, material));
        }
    }
}
