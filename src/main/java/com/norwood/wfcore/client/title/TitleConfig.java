package com.norwood.wfcore.client.title;

import net.neoforged.neoforge.common.ModConfigSpec;

/** {@code wfcore/title-client.toml}. */
public final class TitleConfig {
    public static final ModConfigSpec SPEC;
    private static final ModConfigSpec.ConfigValue<String> THEME;
    private static final ModConfigSpec.BooleanValue INTRO;

    static {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();
        THEME = b.comment("PDA theme id of the title screen (wflib pda_themes/<id>.json). Unknown id => wf2.")
                .define("theme", "wf2");
        INTRO = b.comment("Logo intro on the first title screen of a game start. Any key or click skips it.")
                .define("intro", true);
        SPEC = b.build();
    }

    private TitleConfig() {
    }

    /** Fresh on every call: config reloads apply on the next frame. */
    public static String theme() {
        return THEME.get();
    }

    static boolean intro() {
        return INTRO.get();
    }
}
