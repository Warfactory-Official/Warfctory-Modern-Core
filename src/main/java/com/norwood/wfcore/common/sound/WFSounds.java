package com.norwood.wfcore.common.sound;

import net.minecraft.core.registries.Registries;
import net.minecraft.sounds.SoundEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

import com.norwood.wfcore.WFCore;

public final class WFSounds {

    public static final DeferredRegister<SoundEvent> SOUNDS = DeferredRegister.create(Registries.SOUND_EVENT,
            WFCore.MOD_ID);

    public static final DeferredHolder<SoundEvent, SoundEvent> MINING_CHARGE_BLAST = register("mining_charge_blast");
    public static final DeferredHolder<SoundEvent, SoundEvent> MINING_CHARGE_BLAST_DISTANT = register(
            "mining_charge_blast_distant");
    public static final DeferredHolder<SoundEvent, SoundEvent> DETONATOR_ARM = register("detonator_arm");
    public static final DeferredHolder<SoundEvent, SoundEvent> DETONATOR_DETONATE = register("detonator_detonate");
    /** The NTM CE boltgun report, played when the bolt gun bolts a casing. */
    public static final DeferredHolder<SoundEvent, SoundEvent> BOLT_TOOL_FIRE = register("bolt_tool_fire");
    /** Looping flight sound for the Gas Drone (Shahed-Jarty airframe). */
    public static final DeferredHolder<SoundEvent, SoundEvent> MISSILE_DRONE = register("missile_gas_drone");
    public static final DeferredHolder<SoundEvent, SoundEvent> MISSILE_JARTY = register("missile_jartydrone");
    public static final DeferredHolder<SoundEvent, SoundEvent> MISSILE_EMP = register("missile_emp");

    public static final DeferredHolder<SoundEvent, SoundEvent> TITLE_MUSIC = register("title_music");
    public static final DeferredHolder<SoundEvent, SoundEvent> TITLE_HOVER = register("title_hover");
    public static final DeferredHolder<SoundEvent, SoundEvent> TITLE_INTRO = register("title_intro");
    public static final DeferredHolder<SoundEvent, SoundEvent> TITLE_THUNDER = register("title_thunder");

    public static final DeferredHolder<SoundEvent, SoundEvent> DRONE_ARMS_CLOSE = register("drone_arms_close");
    public static final DeferredHolder<SoundEvent, SoundEvent> DRONE_ARMS_OPEN = register("drone_arms_open");
    public static final DeferredHolder<SoundEvent, SoundEvent> DRONE_CHARGE = register("drone_charge");
    public static final DeferredHolder<SoundEvent, SoundEvent> DRONE_LAUNCH_WARNING = register("drone_launch_warning");
    public static final DeferredHolder<SoundEvent, SoundEvent> DRONE_CARGO_LIFT = register("drone_cargo_lift");
    public static final DeferredHolder<SoundEvent, SoundEvent> DEPOT_HOIST = register("depot_hoist");
    public static final DeferredHolder<SoundEvent, SoundEvent> DEPOT_CRATE = register("depot_crate");
    public static final DeferredHolder<SoundEvent, SoundEvent> DEPOT_PLOTTER = register("depot_plotter");
    public static final DeferredHolder<SoundEvent, SoundEvent> DRONE_REFUSED = register("drone_refused");

    public static final DeferredHolder<SoundEvent, SoundEvent> RACK_SHELF_OUT = register("rack_shelf_out");
    public static final DeferredHolder<SoundEvent, SoundEvent> RACK_SHELF_IN = register("rack_shelf_in");
    public static final DeferredHolder<SoundEvent, SoundEvent> RACK_CARD_IN = register("rack_card_in");
    public static final DeferredHolder<SoundEvent, SoundEvent> RACK_CARD_OUT = register("rack_card_out");
    public static final DeferredHolder<SoundEvent, SoundEvent> RACK_RUN = register("rack_run");
    public static final DeferredHolder<SoundEvent, SoundEvent> RACK_START = register("rack_start");
    public static final DeferredHolder<SoundEvent, SoundEvent> RACK_STOP = register("rack_stop");
    public static final DeferredHolder<SoundEvent, SoundEvent> RACK_OVERHEAT = register("rack_overheat");

    private WFSounds() {}

    private static DeferredHolder<SoundEvent, SoundEvent> register(String name) {
        return SOUNDS.register(name, () -> SoundEvent.createVariableRangeEvent(WFCore.id(name)));
    }
}
