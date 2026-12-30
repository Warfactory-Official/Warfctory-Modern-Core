package com.norwood.wfcore.power.turbine.client;

import com.gregtechceu.gtceu.common.data.GTItems;

import net.minecraft.ChatFormatting;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.power.gas_turbine.GasTurbineSize;
import com.norwood.wfcore.power.steam_turbine.SteamTurbineSize;
import com.norwood.wfcore.power.turbine.TurbineRotors;
import com.norwood.wfcore.reactor.SteamGrade;

import java.util.List;

/** Look and numbers of the rotor items, GregTech's large one included. */
@EventBusSubscriber(modid = WFCore.MOD_ID, value = Dist.CLIENT)
public final class RotorItems {

    private static final ModelResourceLocation LARGE = ModelResourceLocation.standalone(WFCore.id("item/turbine_rotor"));
    private static final String KEY = "wfcore.power.rotor.";

    private RotorItems() {}

    @EventBusSubscriber(modid = WFCore.MOD_ID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
    static final class Models {

        @SubscribeEvent
        static void onRegister(ModelEvent.RegisterAdditional event) {
            event.register(LARGE);
        }

        @SubscribeEvent
        static void onBaked(ModelEvent.ModifyBakingResult event) {
            event.getModels().put(ModelResourceLocation.inventory(GTItems.TURBINE_ROTOR.getId()), event.getModels().get(LARGE));
        }
    }

    public static void registerModels() {
        for (var item : List.of(GTItems.TURBINE_ROTOR.get(), TurbineRotors.SMALL.get())) {
            ItemProperties.register(item, WFCore.id("rotor"), (stack, level, entity, seed) -> TurbineRotors.model(stack));
        }
    }

    @SubscribeEvent
    static void onTooltip(ItemTooltipEvent event) {
        ItemStack stack = event.getItemStack();
        TurbineRotors.Metal metal = TurbineRotors.metal(stack);
        if (metal == null) return;
        List<Component> tip = event.getToolTip();
        boolean small = TurbineRotors.isSmall(stack);
        int power = metal.stats().getPower(), efficiency = metal.stats().getEfficiency();
        SteamTurbineSize steam = small ? SteamTurbineSize.SMALL : SteamTurbineSize.LARGE;
        tip.add(Component.translatable(KEY + "optimal").withStyle(ChatFormatting.GRAY));
        for (int stage = steam.stages - 1; stage >= 0; stage--) {
            SteamGrade grade = steam.grade(stage);
            double flow = steam.optimal(stage, power, metal.flow());
            tip.add(Component.translatable(KEY + "optimal.steam", grade.fluid().getFluidType().getDescription(), Math.round(flow),
                    Math.round(flow * SteamTurbineSize.work(grade, efficiency))).withStyle(ChatFormatting.AQUA));
        }
        GasTurbineSize gas = small ? GasTurbineSize.SMALL : GasTurbineSize.LARGE;
        tip.add(Component.translatable(KEY + "optimal.gas", Math.round(gas.power(power, metal.flow())),
                Math.round(GasTurbineSize.flameLimit(metal.material().getBlastTemperature(), metal.extraHeat()))).withStyle(ChatFormatting.GOLD));
        tip.add(Component.translatable(KEY + "optimal.air", Math.round(gas.air(power, metal.flow()))).withStyle(ChatFormatting.GOLD));
        tip.addAll(metal.traits());
    }
}
