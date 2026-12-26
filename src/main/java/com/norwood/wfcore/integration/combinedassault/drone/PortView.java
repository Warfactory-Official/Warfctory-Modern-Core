package com.norwood.wfcore.integration.combinedassault.drone;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.world.item.ItemStack;

/** What the Drone Port screen shows. */
record PortView(String code, long stored, int drones, int ready, List<Flight> flights, List<Integer> jobs, int stacks,
                List<Goods> goods, boolean swap, int flight, int altitude, String accepts, int accepted,
                List<Contact> contacts, int tone,
                Component title, Component help) {

    static final int FLIGHTS = 16, GOODS = 5, CONTACTS = 32;
    static final int READY = 0, NO_DRONES = 1, NO_CHARGE = 2, NO_LOAD = 3;
    static final PortView EMPTY = new PortView("", 0, 0, 0, List.of(), List.of(1, 1, 1, 1), 0, List.of(), false, 1, 40, "",
            0, List.of(), 0, Component.empty(), Component.empty());

    /** @param distance blocks, -1 = not tracked; @param percent -1 = no bar */
    record Flight(Component name, int distance, int percent) {}

    record Contact(String faction, String code, int color, boolean own) {}

    /** {@link ItemStack} has no value equality. */
    record Goods(ItemStack stack) {

        @Override
        public boolean equals(Object other) {
            return other instanceof Goods(ItemStack its) && ItemStack.matches(stack, its);
        }

        @Override
        public int hashCode() {
            return ItemStack.hashItemAndComponents(stack);
        }
    }

    void write(RegistryFriendlyByteBuf buf) {
        buf.writeUtf(code);
        buf.writeVarLong(stored);
        buf.writeVarInt(drones);
        buf.writeVarInt(ready);
        buf.writeVarInt(flights.size());
        for (Flight flight : flights) {
            ComponentSerialization.TRUSTED_STREAM_CODEC.encode(buf, flight.name);
            buf.writeVarInt(flight.distance + 1);
            buf.writeVarInt(flight.percent + 1);
        }
        jobs.forEach(buf::writeVarInt);
        buf.writeVarInt(stacks);
        buf.writeVarInt(goods.size());
        goods.forEach(item -> ItemStack.STREAM_CODEC.encode(buf, item.stack));
        buf.writeBoolean(swap);
        buf.writeVarInt(flight);
        buf.writeVarInt(altitude);
        buf.writeUtf(accepts);
        buf.writeVarInt(accepted);
        buf.writeVarInt(contacts.size());
        for (Contact contact : contacts) {
            buf.writeUtf(contact.faction);
            buf.writeUtf(contact.code);
            buf.writeInt(contact.color);
            buf.writeBoolean(contact.own);
        }
        buf.writeVarInt(tone);
        ComponentSerialization.TRUSTED_STREAM_CODEC.encode(buf, title);
        ComponentSerialization.TRUSTED_STREAM_CODEC.encode(buf, help);
    }

    static PortView read(RegistryFriendlyByteBuf buf) {
        return new PortView(buf.readUtf(), buf.readVarLong(), buf.readVarInt(), buf.readVarInt(),
                list(buf, buf.readVarInt(), in -> new Flight(ComponentSerialization.TRUSTED_STREAM_CODEC.decode(in),
                        in.readVarInt() - 1, in.readVarInt() - 1)),
                list(buf, 4, RegistryFriendlyByteBuf::readVarInt), buf.readVarInt(),
                list(buf, buf.readVarInt(), in -> new Goods(ItemStack.STREAM_CODEC.decode(in))), buf.readBoolean(),
                buf.readVarInt(), buf.readVarInt(), buf.readUtf(), buf.readVarInt(),
                list(buf, buf.readVarInt(), in -> new Contact(in.readUtf(), in.readUtf(), in.readInt(), in.readBoolean())),
                buf.readVarInt(), ComponentSerialization.TRUSTED_STREAM_CODEC.decode(buf), ComponentSerialization.TRUSTED_STREAM_CODEC.decode(buf));
    }

    static <T> List<T> list(RegistryFriendlyByteBuf buf, int size, Function<RegistryFriendlyByteBuf, T> read) {
        List<T> out = new ArrayList<>(size);
        for (int i = 0; i < size; i++) {
            out.add(read.apply(buf));
        }
        return out;
    }
}
