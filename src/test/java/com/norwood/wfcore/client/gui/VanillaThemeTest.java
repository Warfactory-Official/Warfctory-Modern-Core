package com.norwood.wfcore.client.gui;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class VanillaThemeTest {
    @Test
    void alphaReplacesTopByteOnly() {
        assertEquals(0x59E03040, VanillaTheme.withAlpha(0x12E03040, VanillaTheme.HIGHLIGHT_ALPHA));
        assertEquals(0xFFE0E0E0, VanillaTheme.opaque(0x00E0E0E0));
    }

    @Test
    void nonVanillaColoursPassThrough() {
        assertEquals(0xFF123456, VanillaTheme.label(0xFF123456));
        assertEquals(0x40FF0000, VanillaTheme.slotHighlight(0x40FF0000));
    }

    @Test
    void vanillaSlotHighlightIsTheShippedConstant() {
        assertEquals(-2130706433, VanillaTheme.SLOT_HIGHLIGHT);
    }
}
