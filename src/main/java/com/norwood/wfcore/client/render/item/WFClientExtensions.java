package com.norwood.wfcore.client.render.item;

import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;

import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.client.WFClientEvents;
import com.norwood.wfcore.client.render.gltf.MachineModel;
import com.norwood.wfcore.common.data.WFItems;
import com.norwood.wfcore.integration.combinedassault.VehicleGate;
import com.norwood.wfcore.integration.combinedassault.client.PackagedVehicleRenderer;
import com.norwood.wfcore.lifesupport.LifeSupportPack;
import com.norwood.wfcore.pressuretank.PressureTank;
import com.norwood.wfcore.pressuretank.client.PressureTankRenderer;
import com.wf.gemrender.direct.GemRenderItemRenderer;
import com.wf.gemrender.direct.ItemAppearance;
import com.wf.gemrender.gltf.GemRenderGltfModel;

import java.util.function.Consumer;

/** Per-item client extensions. {@code Item#initializeClient} is deprecated on NeoForge in favour of this. */
@EventBusSubscriber(modid = WFCore.MOD_ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class WFClientExtensions {

    private static final MachineModel LIFE_SUPPORT_PACK = new MachineModel(LifeSupportPack.MODEL);

    private WFClientExtensions() {}

    @SubscribeEvent
    public static void registerClientExtensions(RegisterClientExtensionsEvent event) {
        event.registerItem(engine(WFClientEvents.ENGINE_MODEL, 1.42F), WFItems.VEHICLE_ENGINE_TRUCK.get());
        event.registerItem(engine(WFClientEvents.ENGINE_TANK_MODEL, 1.87F), WFItems.VEHICLE_ENGINE_TANK.get());
        event.registerItem(item(LIFE_SUPPORT_PACK, pose -> pose.translate(0, 5 / 16F, -5.5F / 16)), LifeSupportPack.ITEM.get());
        PressureTankRenderer.init();
        event.registerItem(new IClientItemExtensions() {

            private PressureTankRenderer renderer;

            @Override
            public BlockEntityWithoutLevelRenderer getCustomRenderer() {
                if (renderer == null) {
                    renderer = new PressureTankRenderer();
                }
                return renderer;
            }
        }, PressureTank.ITEM.get());
        if (!VehicleGate.isLoaded()) {
            return;
        }
        event.registerItem(new IClientItemExtensions() {

            private PackagedVehicleRenderer renderer;

            @Override
            public BlockEntityWithoutLevelRenderer getCustomRenderer() {
                if (renderer == null) {
                    Minecraft mc = Minecraft.getInstance();
                    renderer = new PackagedVehicleRenderer(mc.getBlockEntityRenderDispatcher(), mc.getEntityModels());
                }
                return renderer;
            }
        }, WFItems.PACKAGED_VEHICLE.get());
    }

    /** @param length of the model, blocks: drawn one block long */
    private static IClientItemExtensions engine(MachineModel engine, float length) {
        return item(engine, pose -> pose.scale(1 / length, 1 / length, 1 / length));
    }

    private static IClientItemExtensions item(MachineModel model, Consumer<PoseStack> placement) {
        return new IClientItemExtensions() {

            private GemRenderItemRenderer renderer;

            @Override
            public BlockEntityWithoutLevelRenderer getCustomRenderer() {
                if (renderer == null) {
                    renderer = new GemRenderItemRenderer(new ItemAppearance() {

                        @Override
                        public GemRenderGltfModel model(ItemStack stack, ItemDisplayContext context) {
                            return model.model();
                        }

                        @Override
                        public void transform(ItemStack stack, ItemDisplayContext context, PoseStack pose) {
                            placement.accept(pose);
                        }
                    });
                }
                return renderer;
            }
        };
    }
}
