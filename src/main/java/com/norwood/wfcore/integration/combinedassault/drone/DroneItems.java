package com.norwood.wfcore.integration.combinedassault.drone;

import java.util.Map;

import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

import com.wf.combinedassault.vehicle.entity.ICustomVehicle;
import com.wf.combinedassault.vehicle.item.VehicleSpawnItem;
import com.wf.wflib.drone.api.DroneModels;
import org.jetbrains.annotations.Nullable;

/** Vehicle items an autonomous airframe is flown from. */
final class DroneItems {

    private static final Map<String, ResourceLocation> MODELS = Map.of(
            "combinedassault:amazog", DroneModels.parse("wflib:amazog"),
            "combinedassault:mavic", DroneModels.parse("wflib:mavic"));

    private DroneItems() {}

    @Nullable
    static ResourceLocation model(ItemStack stack) {
        if (!(stack.getItem() instanceof VehicleSpawnItem)) {
            return null;
        }
        CompoundTag tag = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        return MODELS.get(tag.getString(ICustomVehicle.TAG_VEHICLE_ID));
    }

    static boolean is(ItemStack stack) {
        return model(stack) != null;
    }
}
