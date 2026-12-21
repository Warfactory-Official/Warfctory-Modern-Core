package com.norwood.wfcore.client.gui;

import com.wf.wflib.pda.api.client.PdaThemeState.Token;

public final class VanillaTheme {
    public static final int LABEL = 0x404040;
    public static final int SLOT_HIGHLIGHT = 0x80FFFFFF;
    public static final int HIGHLIGHT_ALPHA = 0x59;
    public static final int TOOLTIP_ALPHA = 0xF0;

    private VanillaTheme() {}

    public static int label(int color) {
        return color == LABEL ? opaque(Token.TEXT.argb()) : color;
    }

    public static int slotHighlight(int color) {
        return color == SLOT_HIGHLIGHT ? withAlpha(Token.ACCENT.argb(), HIGHLIGHT_ALPHA) : color;
    }

    public static int tooltipBackground() {
        return withAlpha(Token.PANEL.argb(), TOOLTIP_ALPHA);
    }

    public static int tooltipBorder() {
        return opaque(Token.EDGE.argb());
    }

    public static int opaque(int argb) {
        return withAlpha(argb, 0xFF);
    }

    public static int withAlpha(int argb, int alpha) {
        return alpha << 24 | argb & 0xFFFFFF;
    }
}
