package com.norwood.wfcore.gunworks;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.fml.loading.LoadingModList;

import com.norwood.wfcore.gunworks.MagazineLane.Mag;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class MagazineLaneTest {

    private static final int SWAP = 10;
    private static ItemStack empty, full;

    @BeforeAll
    static void items() {
        LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        empty = new ItemStack(Items.STICK);
        full = new ItemStack(Items.BLAZE_ROD);
    }

    /** Supply from none to plenty, with pauses: nothing comes or goes in sight, nothing jumps, nothing overlaps. */
    @ParameterizedTest
    @ValueSource(ints = { 1, 2, 3, 4, 5, 6 })
    void magazinesComeAndGoInTheFeeders(int seed) {
        Random random = new Random(seed);
        MagazineLane lane = new MagazineLane(SWAP);
        int left = 0, waiting = 0, seats = 0;
        ItemStack loading = ItemStack.EMPTY;
        List<Mag> before = List.of();
        for (int tick = 0; tick < 20000; tick++) {
            boolean finished = false;
            if (random.nextInt(40) == 0) {
                waiting = random.nextInt(3) == 0 ? 0 : random.nextInt(12);
            }
            if (left > 0 && --left == 0) {
                finished = true;
                loading = ItemStack.EMPTY;
            }
            if (loading.isEmpty() && waiting > 0 && random.nextInt(tick / 5000 % 2 == 0 ? 1 : 30) == 0) {
                waiting--;
                loading = empty;
                left = SWAP + 2 + random.nextInt(25);
            }
            lane.tick(loading, false, full, finished, empty, waiting, true, true);
            Set<Mag> was = new HashSet<>(before), is = new HashSet<>(lane.line());
            for (Mag mag : lane.line()) {
                if (!was.contains(mag)) {
                    assertTrue(mag.at(0) <= 1 - MagazineLane.IN, "came in sight at " + mag.at(0) + ", tick " + tick);
                }
                assertTrue(Math.abs(mag.at(1) - mag.at(0)) < 0.95F, "jumped " + (mag.at(1) - mag.at(0)));
                float off = mag.at(1) - lane.phase(1);
                assertEquals(Math.round(off), off, 0.01F, "off the chain, tick " + tick);
            }
            for (Mag mag : before) {
                assertTrue(is.contains(mag) || mag.at(1) > MagazineLane.OUT - 1 || mag.at(1) <= 1 - MagazineLane.IN, "went in sight at " + mag.at(1));
            }
            for (int k = 1; k < lane.line().size(); k++) {
                assertTrue(lane.line().get(k - 1).at(1) - lane.line().get(k).at(1) > 0.99F, "two in one place");
            }
            if (left == 1) {
                seats++;
                assertTrue(lane.line().stream().anyMatch(mag -> Math.abs(mag.at(1)) < 0.01F && mag.stack() == empty), "none under the head");
            }
            before = List.copyOf(lane.line());
        }
        assertTrue(seats > 100);
    }

    /** Magazines, belt boxes and pauses in turn: cans and boxes move steadily, come and go hidden, never share the bench. */
    @ParameterizedTest
    @ValueSource(ints = { 1, 2, 3, 4, 5, 6 })
    void cansAndBoxesTakeTurns(int seed) {
        Random random = new Random(seed);
        MagazineLane lane = new MagazineLane(SWAP);
        ItemStack loading = ItemStack.EMPTY;
        ItemStack box = ItemStack.EMPTY;
        boolean isBox = false, rounds = true;
        int left = 0, cans = 0, boxes = 0;
        float can = 0, in = 0, out = 1;
        for (int tick = 0; tick < 40000; tick++) {
            boolean finished = false;
            if (left > 0 && --left == 0) {
                finished = true;
                loading = ItemStack.EMPTY;
            }
            if (random.nextInt(300) == 0) {
                rounds = random.nextInt(4) != 0;
            }
            if (loading.isEmpty() && random.nextInt(tick / 500 % 2 == 0 ? 1 : 60) == 0) {
                isBox = tick / 2500 % 2 == 1;
                loading = empty.copy();
                left = SWAP + 1 + random.nextInt(200);
            }
            lane.tick(loading, isBox, full, finished, empty, 0, rounds, !loading.isEmpty());
            if (tick > 0) {
                assertEquals(lane.can(0) % 2, can % 2, 0.01F, "can jumped, tick " + tick);
                assertTrue(Math.abs(lane.can(1) - lane.can(0)) < 0.2F, "can too fast, tick " + tick);
                if (!lane.box().isEmpty() && !box.isEmpty()) {
                    assertEquals(in, lane.boxIn(0), 0.01F, "box jumped, tick " + tick);
                }
                assertTrue(box.isEmpty() || !lane.box().isEmpty() || in > 0.99F && lane.boxOut(0) < 0.01F, "box went in sight, tick " + tick);
                assertTrue(box.isEmpty() == false || lane.box().isEmpty() || lane.boxIn(0) < 0.01F, "box came in sight, tick " + tick);
                assertTrue(out > 0.99F || Math.abs(lane.boxOut(0) - out) < 0.01F, "finished box jumped, tick " + tick);
            }
            assertTrue(lane.can(1) % 2 < 0.01F || lane.box().isEmpty() || lane.boxIn(1) < 0.01F, "can and box on the bench, tick " + tick);
            cans += can > 1.9F && lane.can(1) < 0.1F ? 1 : 0;
            boxes += in < 0.99F && lane.boxIn(1) > 0.99F ? 1 : 0;
            box = lane.box();
            can = lane.can(1);
            in = lane.boxIn(1);
            out = lane.boxOut(1);
        }
        assertTrue(cans > 20 && boxes > 20, cans + " cans, " + boxes + " boxes");
    }
}
