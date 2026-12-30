package com.norwood.wfcore.power.cable;

import com.gregtechceu.gtceu.api.data.chemical.material.properties.WireProperties;
import com.gregtechceu.gtceu.common.pipelike.cable.Insulation;
import com.gregtechceu.gtceu.utils.GTUtil;

import com.norwood.wfcore.reactor.ReactorTuning;

/**
 * Loss per block of insulated GregTech cables up to tier {@code max_tier}: {@code loss_<size>x} x the material's base
 * loss. Scripts: {@code WFReactors.reactor('cable')}. Read on every property computation; GregTech caches the result
 * per placed cable.
 */
public final class CableLoss {

    public static final ReactorTuning TUNING = ReactorTuning.create("cable");
    static final ReactorTuning.Setting MAX_TIER = TUNING.setting("max_tier", 2);
    static final ReactorTuning.Setting LOSS_1X = TUNING.setting("loss_1x", 0);
    static final ReactorTuning.Setting LOSS_2X = TUNING.setting("loss_2x", 0);
    static final ReactorTuning.Setting LOSS_4X = TUNING.setting("loss_4x", 1);
    static final ReactorTuning.Setting LOSS_8X = TUNING.setting("loss_8x", 2);
    static final ReactorTuning.Setting LOSS_16X = TUNING.setting("loss_16x", 3);

    private CableLoss() {}

    /** Declares the settings; before scripts' changes are applied. */
    public static void init() {}

    /** {@code gt} with the loss replaced, or {@code gt} itself where GregTech's loss stands. */
    public static WireProperties adjust(Insulation insulation, WireProperties base, WireProperties gt) {
        if (!insulation.isCable() || base.isSuperconductor()
                || GTUtil.getTierByVoltage(base.getVoltage()) > MAX_TIER.asInt()) {
            return gt;
        }
        int loss = (int) Math.round(base.getLossPerBlock() * multiplier(insulation).get());
        return new WireProperties(gt.getVoltage(), gt.getAmperage(), loss);
    }

    private static ReactorTuning.Setting multiplier(Insulation insulation) {
        return switch (insulation) {
            case CABLE_SINGLE -> LOSS_1X;
            case CABLE_DOUBLE -> LOSS_2X;
            case CABLE_QUADRUPLE -> LOSS_4X;
            case CABLE_OCTAL -> LOSS_8X;
            case CABLE_HEX -> LOSS_16X;
            default -> throw new IllegalStateException("Not a cable: " + insulation);
        };
    }
}
