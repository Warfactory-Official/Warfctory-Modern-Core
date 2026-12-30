package com.norwood.wfcore.reactor;

import java.util.List;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/** A reactor whose rods the crane can reach from above. */
public interface RodHost {

    /** Values of {@link #rodShare}: fuel left in {@code [0, FULL]}, breeders from {@code BREEDER} on. */
    byte FULL = 50, BREEDER = 64, NO_ROD = -1, SPENT = -2;

    int UNCOVERED = 40;

    /** @param top middle of the upper end of a seated rod */
    record Channel(int slot, Vec3 top) {}

    List<Channel> rodChannels();

    /** Channel positions along one side of the square they lie in. */
    int rodGrid();

    /** Middle of that square. */
    Vec3 rodCentre();

    /** Blocks from one position of the square to the next. */
    double rodPitch();

    ItemStack rodIn(int slot);

    byte rodShare(int slot);

    /** Registry id of the item in {@code slot}, as pages send it; 0 = nothing. */
    default int rodKind(int slot) {
        return Item.getId(rodIn(slot).getItem());
    }

    /** What the empty {@code slot} held before it burned out, air = nothing. */
    Item wanted(int slot);

    /** True if {@code rod} works in here. Reads only the reactor type's tuning: called from any thread. */
    boolean burns(ItemStack rod);

    /** Taking out a rod with fuel left also makes the reactor forget it. */
    ItemStack pullRod(int slot);

    void seatRod(int slot, ItemStack rod);

    /** Something shuts the rods in until {@link #uncoverRods}. */
    default boolean coversRods() {
        return false;
    }

    /**
     * Asks for a clear way to the rods; it lasts {@link #UNCOVERED} ticks. True once clear.
     *
     * @param slot channel to be reached, -1 = none
     */
    default boolean uncoverRods(int slot) {
        return true;
    }

    /** Whether a hand reaches the rod in {@code slot} now. */
    default boolean rodsOpen(int slot) {
        return true;
    }

    /** Whether each channel has a lid of its own, worked by {@link #turnLid}. */
    default boolean hasLids() {
        return false;
    }

    /** Whether the lid of {@code slot} is open or on its way there. */
    default boolean lidOpening(int slot) {
        return false;
    }

    /** Starts the lid of {@code slot} the other way. */
    default void turnLid(int slot) {}

    /** Sends {@link #shownRod} and {@link #shownShare} at once. */
    void showRods();

    /** Client: what stands in {@code slot}, air = nothing. */
    Item shownRod(int slot);

    /** Client: {@link #rodShare}. */
    byte shownShare(int slot);

    /** Fuel left in a {@link #rodShare}, 0 to 1. */
    static float left(byte share) {
        return (share >= BREEDER ? share - BREEDER : share) / (float) FULL;
    }
}
