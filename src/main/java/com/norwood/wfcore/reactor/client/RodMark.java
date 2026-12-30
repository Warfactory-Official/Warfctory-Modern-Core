package com.norwood.wfcore.reactor.client;

import com.norwood.wfcore.WFCore;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.IItemDecorator;
import net.neoforged.neoforge.client.event.RegisterItemDecorationsEvent;

/** Letter in a slot's corner. */
record RodMark(ResourceLocation texture) implements IItemDecorator {

    /** Items with a letter of their own. */
    private static final String[] OWN = { "plate_fuel_mox", "plate_fuel_pu239", "plate_fuel_source", "plate_fuel_spent", "plate_fuel_u233", "plate_fuel_u235",
            "isotope_cobalt_60", "isotope_plutonium_238", "isotope_plutonium_239", "isotope_polonium_210", "isotope_target_bismuth", "isotope_target_molybdenum",
            "isotope_target_thorium", "isotope_target_uranium", "isotope_technetium_99m", "isotope_uranium_233" };

    static void register(RegisterItemDecorationsEvent event) {
        register(event, "zirnox_mark_fuel", "zirnox_rod_uranium", "zirnox_rod_thorium", "zirnox_rod_plutonium", "zirnox_rod_mox");
        register(event, "zirnox_mark_enriched", "zirnox_rod_u235");
        register(event, "zirnox_mark_bred", "zirnox_rod_u233");
        register(event, "rbmk_mark_fuel", "rbmk_fuel_leu", "rbmk_fuel_mox", "rbmk_fuel_thorium");
        register(event, "rbmk_mark_medium", "rbmk_fuel_plutonium");
        register(event, "rbmk_mark_source", "rbmk_fuel_source");
        register(event, "pwr_mark_fuel", "pwr_rod_meu", "pwr_rod_mox", "pwr_rod_thorium");
        register(event, "pwr_mark_enriched", "pwr_rod_heu235");
        register(event, "pwr_mark_plutonium", "pwr_rod_mep");
        for (String item : OWN) register(event, "mark_" + item, item);
    }

    private static void register(RegisterItemDecorationsEvent event, String mark, String... rods) {
        RodMark drawn = new RodMark(WFCore.id("textures/gui/reactor/" + mark + ".png"));
        for (String rod : rods) event.register(BuiltInRegistries.ITEM.get(WFCore.id(rod)), drawn);
    }

    @Override
    public boolean render(GuiGraphics graphics, Font font, ItemStack stack, int x, int y) {
        graphics.blit(texture, x, y, 200, 0, 0, 16, 16, 16, 16);
        return false;
    }
}
