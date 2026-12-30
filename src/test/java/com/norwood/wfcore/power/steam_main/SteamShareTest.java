package com.norwood.wfcore.power.steam_main;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;

class SteamShareTest {

    @Test
    void smallTakerLeavesTheRestToOthers() {
        assertArrayEquals(new long[] { 10, 45, 45 }, SteamShare.split(new long[] { 10, 100, 100 }, 100));
    }

    @Test
    void neverMoreThanAskedOrThanThereIs() {
        assertArrayEquals(new long[] { 5, 0, 7 }, SteamShare.split(new long[] { 5, 0, 7 }, 100));
        assertArrayEquals(new long[] { 1, 1, 0 }, SteamShare.split(new long[] { 9, 9, 9 }, 2));
        assertArrayEquals(new long[0], SteamShare.split(new long[0], 100));
    }
}
