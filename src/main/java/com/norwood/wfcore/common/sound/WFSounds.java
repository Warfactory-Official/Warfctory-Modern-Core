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

    public static final DeferredHolder<SoundEvent, SoundEvent> SENSOR_WINCH = register("sensor_winch");
    public static final DeferredHolder<SoundEvent, SoundEvent> SENSOR_HEAD_MOTOR = register("sensor_head_motor");
    public static final DeferredHolder<SoundEvent, SoundEvent> SENSOR_RADAR_MOTOR = register("sensor_radar_motor");
    public static final DeferredHolder<SoundEvent, SoundEvent> SENSOR_PING = register("sensor_ping");

    public static final DeferredHolder<SoundEvent, SoundEvent> ZIRNOX_KLAXON = register("zirnox_klaxon");
    public static final DeferredHolder<SoundEvent, SoundEvent> ZIRNOX_VALVE = register("zirnox_valve");
    public static final DeferredHolder<SoundEvent, SoundEvent> ZIRNOX_RUN = register("zirnox_run");
    public static final DeferredHolder<SoundEvent, SoundEvent> ZIRNOX_HISS = register("zirnox_hiss");
    public static final DeferredHolder<SoundEvent, SoundEvent> ZIRNOX_GROAN = register("zirnox_groan");

    public static final DeferredHolder<SoundEvent, SoundEvent> ENGINE_SMALL_RUN = register("engine_small_run");
    public static final DeferredHolder<SoundEvent, SoundEvent> ENGINE_LARGE_RUN = register("engine_large_run");
    public static final DeferredHolder<SoundEvent, SoundEvent> STEAM_TURBINE_RUN = register("steam_turbine_run");
    public static final DeferredHolder<SoundEvent, SoundEvent> BOILER_GROAN = register("boiler_groan");
    public static final DeferredHolder<SoundEvent, SoundEvent> BOILER_VALVE = register("boiler_valve");
    public static final DeferredHolder<SoundEvent, SoundEvent> BOILER_BURST = register("boiler_burst");
    public static final DeferredHolder<SoundEvent, SoundEvent> BOILER_WARM_UP = register("boiler_warm_up");
    public static final DeferredHolder<SoundEvent, SoundEvent> METAL_COOL_DOWN = register("metal_cool_down");
    public static final DeferredHolder<SoundEvent, SoundEvent> FIRE_PIT_RUN = register("fire_pit_run");
    public static final DeferredHolder<SoundEvent, SoundEvent> FIREBOX_RUN = register("firebox_run");
    public static final DeferredHolder<SoundEvent, SoundEvent> OIL_BURNER_RUN = register("oil_burner_run");
    public static final DeferredHolder<SoundEvent, SoundEvent> OIL_BURNER_LIGHT = register("oil_burner_light");
    public static final DeferredHolder<SoundEvent, SoundEvent> HEATING_COIL_RUN = register("heating_coil_run");
    public static final DeferredHolder<SoundEvent, SoundEvent> PIT_COVER_SLIDE = register("pit_cover_slide");
    public static final DeferredHolder<SoundEvent, SoundEvent> DESK_WHEEL = register("desk_wheel");
    public static final DeferredHolder<SoundEvent, SoundEvent> DESK_LEVER = register("desk_lever");
    public static final DeferredHolder<SoundEvent, SoundEvent> DESK_BUTTON = register("desk_button");
    public static final DeferredHolder<SoundEvent, SoundEvent> DESK_KNOB = register("desk_knob");
    public static final DeferredHolder<SoundEvent, SoundEvent> BOILER_RUN = register("boiler_run");
    public static final DeferredHolder<SoundEvent, SoundEvent> SUPERHEAT_RUN = register("superheat_run");
    public static final DeferredHolder<SoundEvent, SoundEvent> STIRLING_RUN = register("stirling_run");
    public static final DeferredHolder<SoundEvent, SoundEvent> RBMK_RUN = register("rbmk_run");
    public static final DeferredHolder<SoundEvent, SoundEvent> ENGINE_START = register("engine_start");
    public static final DeferredHolder<SoundEvent, SoundEvent> ENGINE_STOP = register("engine_stop");
    public static final DeferredHolder<SoundEvent, SoundEvent> ENGINE_CRANK = register("engine_crank");
    public static final DeferredHolder<SoundEvent, SoundEvent> ENGINE_KNOCK = register("engine_knock");
    public static final DeferredHolder<SoundEvent, SoundEvent> ENGINE_BLOWOUT = register("engine_blowout");
    public static final DeferredHolder<SoundEvent, SoundEvent> ENGINE_SEIZE = register("engine_seize");
    public static final DeferredHolder<SoundEvent, SoundEvent> GAS_TURBINE_START = register("gas_turbine_start");
    public static final DeferredHolder<SoundEvent, SoundEvent> GAS_TURBINE_STOP = register("gas_turbine_stop");
    public static final DeferredHolder<SoundEvent, SoundEvent> OVERSPEED = register("overspeed");
    public static final DeferredHolder<SoundEvent, SoundEvent> STEAM_RELEASE = register("steam_release");
    public static final DeferredHolder<SoundEvent, SoundEvent> PLANT_ALARM = register("plant_alarm");
    public static final DeferredHolder<SoundEvent, SoundEvent> SCRAM = register("scram");
    public static final DeferredHolder<SoundEvent, SoundEvent> ROD_INSERT = register("rod_insert");
    public static final DeferredHolder<SoundEvent, SoundEvent> ROD_REMOVE = register("rod_remove");
    public static final DeferredHolder<SoundEvent, SoundEvent> CRANE_GRAB = register("crane_grab");
    public static final DeferredHolder<SoundEvent, SoundEvent> GAS_TURBINE_RUN = register("gas_turbine_run");
    public static final DeferredHolder<SoundEvent, SoundEvent> TURBINE_BURST = register("turbine_burst");
    public static final DeferredHolder<SoundEvent, SoundEvent> AIR_FAN_RUN = register("air_fan_run");
    public static final DeferredHolder<SoundEvent, SoundEvent> AIR_FAN_BREAK = register("air_fan_break");
    public static final DeferredHolder<SoundEvent, SoundEvent> COVER_SLIDE = register("cover_slide");

    public static final DeferredHolder<SoundEvent, SoundEvent> ASSEMBLY_WELD = register("assembly_weld");
    public static final DeferredHolder<SoundEvent, SoundEvent> ASSEMBLY_SPRAY = register("assembly_spray");
    public static final DeferredHolder<SoundEvent, SoundEvent> ASSEMBLY_BOLT = register("assembly_bolt");
    public static final DeferredHolder<SoundEvent, SoundEvent> ASSEMBLY_SERVO = register("assembly_servo");
    public static final DeferredHolder<SoundEvent, SoundEvent> ASSEMBLY_SERVO_STOP = register("assembly_servo_stop");

    public static final DeferredHolder<SoundEvent, SoundEvent> MILL_RUN = register("mill_run");
    public static final DeferredHolder<SoundEvent, SoundEvent> MILL_CUT = register("mill_cut");
    public static final DeferredHolder<SoundEvent, SoundEvent> MILL_START = register("mill_start");
    public static final DeferredHolder<SoundEvent, SoundEvent> MILL_STOP = register("mill_stop");
    public static final DeferredHolder<SoundEvent, SoundEvent> MILL_VICE = register("mill_vice");
    public static final DeferredHolder<SoundEvent, SoundEvent> MILL_CUTTER_BREAKS = register("mill_cutter_breaks");
    public static final DeferredHolder<SoundEvent, SoundEvent> PRESS_STAMP = register("press_stamp");
    public static final DeferredHolder<SoundEvent, SoundEvent> PRESS_FLYWHEEL = register("press_flywheel");
    public static final DeferredHolder<SoundEvent, SoundEvent> MILL_DOOR = register("mill_door");
    public static final DeferredHolder<SoundEvent, SoundEvent> GUN_TABLE_ARM = register("gun_table_arm");
    public static final DeferredHolder<SoundEvent, SoundEvent> GUN_TABLE_FIT = register("gun_table_fit");
    public static final DeferredHolder<SoundEvent, SoundEvent> AMMO_PRESS_FORM = register("ammo_press_form");
    public static final DeferredHolder<SoundEvent, SoundEvent> AMMO_PRESS_FILL = register("ammo_press_fill");
    public static final DeferredHolder<SoundEvent, SoundEvent> PACKER_RUN = register("packer_run");

    private WFSounds() {}

    private static DeferredHolder<SoundEvent, SoundEvent> register(String name) {
        return SOUNDS.register(name, () -> SoundEvent.createVariableRangeEvent(WFCore.id(name)));
    }
}
