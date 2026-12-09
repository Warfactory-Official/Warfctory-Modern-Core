package com.norwood.wfcore.powerline;

import com.gregtechceu.gtceu.api.data.chemical.material.properties.WireProperties;
import com.gregtechceu.gtceu.common.block.CableBlock;
import com.gregtechceu.gtceu.common.pipelike.cable.Insulation;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import com.norwood.wfcore.common.data.WFItems;
import org.jetbrains.annotations.Nullable;

/** What a strand is made of; one per pylon node. */
public sealed interface Wire permits Wire.Dc, ACConductor, ShieldWire {

    Item item();

    boolean ac();

    boolean insulated();

    float radius();

    int rgb();

    /** Sag numerator {@code w}. */
    float weight();

    /** Tension rating {@code H}: {@code sag = w*L^2 / (8*H)}. */
    float strength();

    /** Minimum gap to any block, from the curve. */
    float clearance();

    Component label();

    default ResourceLocation id() {
        return BuiltInRegistries.ITEM.getKey(item());
    }

    @Nullable
    static Wire of(ItemStack stack) {
        Item item = stack.getItem();
        if (item instanceof ACConductorItem c) return c.tier;
        if (item == WFItems.SHIELD_WIRE.get()) return ShieldWire.INSTANCE;
        return item instanceof BlockItem b && b.getBlock() instanceof CableBlock cable ? new Dc(cable) : null;
    }

    @Nullable
    static Wire load(ResourceLocation id) {
        return of(new ItemStack(BuiltInRegistries.ITEM.get(id)));
    }

    /** {@code H} from the cable material's atomic mass, clamped. */
    record Dc(CableBlock cable) implements Wire {

        static final float STRENGTH_MIN = 30f, STRENGTH_MAX = 120f;
        static final float CLEARANCE = 0.5f;

        public WireProperties props() {
            return cable.createProperties(cable.defaultBlockState(), null);
        }

        @Override
        public Item item() {
            return cable.asItem();
        }

        @Override
        public boolean ac() {
            return false;
        }

        @Override
        public boolean insulated() {
            return cable.pipeType.isCable();
        }

        @Override
        public float radius() {
            float r = 0.035f + cable.pipeType.getThickness() * 0.06f;
            return cable.pipeType.getUninsulated() == Insulation.WIRE_HEX ? r * 1.5f : r;
        }

        @Override
        public int rgb() {
            return 0xFF000000 | cable.material.getMaterialRGB();
        }

        @Override
        public float weight() {
            return 0.5f + 4f * cable.pipeType.getThickness();
        }

        @Override
        public float strength() {
            return Mth.clamp(20f + (float) cable.material.getMass() * 0.5f, STRENGTH_MIN, STRENGTH_MAX);
        }

        @Override
        public float clearance() {
            return CLEARANCE;
        }

        @Override
        public Component label() {
            return cable.getName();
        }
    }
}
