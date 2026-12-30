package com.norwood.wfcore.power;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.core.BlockPos;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

class PlacementQuirkTest {

    @Test
    void neighboursAndSavesDiffer() {
        Set<Long> seen = new HashSet<>();
        int high = 0;
        for (int x = 0; x < 32; x++) for (int z = 0; z < 32; z++) for (long key = 1; key <= 4; key++) {
            long bits = PlacementQuirk.at(key, new BlockPos(x, 64, z));
            assertEquals(bits, PlacementQuirk.at(key, new BlockPos(x, 64, z)));
            seen.add(bits & 0xFFFFFFFFL);
            if (bits < 0) high++;
        }
        assertTrue(seen.size() > 4090, "distinct " + seen.size());
        assertTrue(Math.abs(high - 2048) < 200, "upper half " + high);
    }
}
