package com.norwood.wfcore.integration.combinedassault.drone;

import java.util.List;
import net.minecraft.core.Vec3i;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.world.item.ItemStack;

/** What the Construction Depot screen shows. */
record DepotView(long stored, int drones, int ready, int out, String title, int blocks, Vec3i size, int turn, boolean salvage,
                 int distance, boolean busy, boolean clearing, int done, int total, int fitted, int fittings, int kinds,
                 List<Material> materials, int tone, Component head, Component help) {

    static final int MATERIALS = 8;
    static final DepotView EMPTY = new DepotView(0, 0, 0, 0, "", 0, Vec3i.ZERO, 0, false, 0, false, false, 0, 0, 0, 0, 0,
            List.of(), 0, Component.empty(), Component.empty());

    /** @param have on the input bus, -1 = these come back */
    record Material(PortView.Goods item, int have, int count) {}

    double progress() {
        return total + fittings == 0 ? 0 : (double) (done + fitted) / (total + fittings);
    }

    void write(RegistryFriendlyByteBuf buf) {
        buf.writeVarLong(stored);
        buf.writeVarInt(drones);
        buf.writeVarInt(ready);
        buf.writeVarInt(out);
        buf.writeUtf(title);
        buf.writeVarInt(blocks);
        buf.writeVarInt(size.getX());
        buf.writeVarInt(size.getY());
        buf.writeVarInt(size.getZ());
        buf.writeVarInt(turn);
        buf.writeBoolean(salvage);
        buf.writeVarInt(distance);
        buf.writeBoolean(busy);
        buf.writeBoolean(clearing);
        buf.writeVarInt(done);
        buf.writeVarInt(total);
        buf.writeVarInt(fitted);
        buf.writeVarInt(fittings);
        buf.writeVarInt(kinds);
        buf.writeVarInt(materials.size());
        for (Material material : materials) {
            ItemStack.STREAM_CODEC.encode(buf, material.item.stack());
            buf.writeVarInt(material.have + 1);
            buf.writeVarInt(material.count);
        }
        buf.writeVarInt(tone);
        ComponentSerialization.TRUSTED_STREAM_CODEC.encode(buf, head);
        ComponentSerialization.TRUSTED_STREAM_CODEC.encode(buf, help);
    }

    static DepotView read(RegistryFriendlyByteBuf buf) {
        return new DepotView(buf.readVarLong(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readUtf(), buf.readVarInt(),
                new Vec3i(buf.readVarInt(), buf.readVarInt(), buf.readVarInt()), buf.readVarInt(), buf.readBoolean(), buf.readVarInt(),
                buf.readBoolean(), buf.readBoolean(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(),
                PortView.list(buf, buf.readVarInt(), in -> new Material(new PortView.Goods(ItemStack.STREAM_CODEC.decode(in)),
                        in.readVarInt() - 1, in.readVarInt())),
                buf.readVarInt(), ComponentSerialization.TRUSTED_STREAM_CODEC.decode(buf), ComponentSerialization.TRUSTED_STREAM_CODEC.decode(buf));
    }
}
