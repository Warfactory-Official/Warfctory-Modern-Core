package com.norwood.wfcore.reactor.screens;

import java.util.List;

import com.norwood.wfcore.reactor.pile.PileMachine;
import com.norwood.wfcore.reactor.pwr.PwrMachine;
import com.norwood.wfcore.reactor.rbmk.RbmkMachine;
import com.norwood.wfcore.reactor.research.ResearchReactorMachine;
import com.norwood.wfcore.reactor.watz.WatzMachine;

public final class ReactorPages {

    static final RbmkPage RBMK = new RbmkPage();
    static final WatzPage WATZ = new WatzPage();
    static final PwrPage PWR = new PwrPage();
    static final PilePage PILE = new PilePage();
    static final ResearchPage RESEARCH = new ResearchPage();
    public static final List<ReactorPage<?>> ALL = List.of(RBMK, WATZ, PWR, PILE, RESEARCH);

    private ReactorPages() {}

    public static void init() {
        RBMK.register(RbmkMachine.class);
        WATZ.register(WatzMachine.class);
        PWR.register(PwrMachine.class);
        PILE.register(PileMachine.class);
        RESEARCH.register(ResearchReactorMachine.class);
    }
}
