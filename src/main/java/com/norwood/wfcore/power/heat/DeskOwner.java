package com.norwood.wfcore.power.heat;

import com.gregtechceu.gtceu.api.capability.IControllable;

/** Has a desk with one switch. */
public interface DeskOwner extends IControllable {

    DeskControl control();
}
