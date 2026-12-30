package com.norwood.wfcore.power;

/** A machine whose top gives heat to whatever stands on it. Heat is in EU. */
public interface HeatSource {

    /** Heat ready to be drawn this tick. */
    double heat();

    /** Takes up to {@code wanted}; returns what was given. */
    double drawHeat(double wanted);
}
