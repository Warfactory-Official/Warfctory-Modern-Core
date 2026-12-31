package com.norwood.wfcore.bombcore;

import java.util.UUID;

import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.bombcore.BombBlock.Stage;
import com.norwood.wfcore.reactor.ReactorTestRig;
import com.wf.wflib.carry.api.Carry;
import com.wf.wflib.recon.api.SignatureProviders;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(WFCore.MOD_ID)
@PrefixGameTestTemplate(false)
public class BombGameTest {

    private static final BlockPos AT = new BlockPos(5, 3, 5);

    private static BombBlockEntity casing(GameTestHelper helper, CoreTraits core) {
        helper.setBlock(AT, BombContent.BOMB.getDefaultState());
        BombBlockEntity bomb = helper.getBlockEntity(AT);
        bomb.load(core);
        return bomb;
    }

    @GameTest(template = ReactorTestRig.ARENA)
    public static void steadyHandsFinishTheBomb(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BombLedger ledger = BombLedger.get(level);
        CoreTraits core = ledger.mint(level, null);
        BombBlockEntity bomb = casing(helper, core);
        int clicks = 0;
        int spent = 0;
        while (helper.getBlockState(AT).getValue(BombBlock.STAGE) == Stage.TUNING) {
            helper.assertTrue((spent += 5) < 3 * BombConfig.assemblyTicks(), "assembly never ends");
            if (spent % 20 == 0 && Math.abs(bomb.tuning().error(core)) > 4) {
                bomb.tuning().turn(bomb.tuning().error(core) > 0 ? 1 : -1);
                clicks++;
            }
            bomb.advance(5);
        }
        helper.assertBlockProperty(AT, BombBlock.STAGE, Stage.READY);
        helper.assertTrue(clicks > 100, "tuning needs no hands: " + clicks);
        helper.assertTrue(bomb.blastRadius() > 100 && bomb.blastRadius() < 180, "radius " + bomb.blastRadius());
        BlockPos pos = helper.absolutePos(AT);
        bomb.arm();
        helper.assertBlockProperty(AT, BombBlock.STAGE, Stage.ARMED);
        bomb.defuse(helper.makeMockPlayer(GameType.SURVIVAL));
        helper.assertBlockProperty(AT, BombBlock.STAGE, Stage.READY);
        helper.assertTrue(ledger.alive(core), "defusing spent the core");
        level.removeBlock(pos, false);
        helper.assertFalse(ledger.alive(core), "a destroyed bomb kept its core");
        helper.succeed();
    }

    @GameTest(template = ReactorTestRig.ARENA)
    public static void neglectEndsTheCore(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        CoreTraits core = BombLedger.get(level).mint(level, null);
        BombBlockEntity bomb = casing(helper, core);
        for (int i = 0; i < 40_000 && bomb.core() != null; i += 5) {
            bomb.tuning().dial = bomb.tuning().error(core) > 0 ? 0 : 100;
            bomb.advance(5);
        }
        helper.assertTrue(bomb.core() == null, "no accident");
        helper.assertFalse(BombLedger.get(level).alive(core), "core outlived its accident");
        helper.assertBlockNotPresent(BombContent.BOMB.get(), AT);
        helper.succeed();
    }

    @GameTest(template = ReactorTestRig.ARENA)
    public static void ledgerSurvivesASave(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BombLedger ledger = new BombLedger();
        BlockPos site = helper.absolutePos(AT);
        CoreTraits lying = ledger.mint(level, site);
        CoreTraits taken = ledger.mint(level, null);
        UUID holder = UUID.randomUUID();
        GlobalPos a = GlobalPos.of(level.dimension(), site);
        GlobalPos b = GlobalPos.of(level.dimension(), site.above());
        ledger.stock(a, holder, 3);
        ledger.stock(b, holder, 1);
        BombLedger read = BombLedger.load(ledger.save(new CompoundTag(), level.registryAccess()), level.registryAccess());
        helper.assertTrue(read.size() == 2 && read.alive(taken), "cores lost");
        helper.assertTrue(lying.equals(read.take(site)) && read.take(site) == null, "site lost or taken twice");
        helper.assertTrue(read.smallNukes(holder, b) == 3 && read.smallNukes(holder, a) == 1, "small nukes lost");
        helper.succeed();
    }

    @GameTest(template = ReactorTestRig.ARENA)
    public static void radarSeesACore(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ItemEntity item = new ItemEntity(level, 0, 0, 0, BombContent.core(BombLedger.get(level).mint(level, null)));
        helper.assertTrue(SignatureProviders.of(item).radarRcs() >= 8, "core invisible");
        helper.assertTrue(item.getItem().is(Carry.CARRY_ONLY) && BombContent.NUCLEAR_BOMB.asStack().is(Carry.CARRY_ONLY)
                && !BombContent.BOMB.asStack().is(Carry.CARRY_ONLY), "carry tag");
        helper.assertTrue(BombContent.NUCLEAR_BOMB.asStack().getDescriptionId().equals("item.wfcore.nuclear_bomb"), "name");
        helper.succeed();
    }

    @GameTest(template = ReactorTestRig.ARENA)
    public static void aBombIsOnePiece(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BombLedger ledger = BombLedger.get(level);
        for (BombBlock.Part broken : BombBlock.Part.values()) {
            CoreTraits core = ledger.mint(level, null);
            BlockPos pos = helper.absolutePos(AT);
            BlockState state = BombContent.BOMB.getDefaultState();
            level.setBlockAndUpdate(pos, state);
            BombContent.BOMB.get().setPlacedBy(level, pos, state, null, BombContent.bomb(core, 1));
            for (BombBlock.Part part : BombBlock.Part.values()) {
                helper.assertBlockProperty(AT.relative(Direction.NORTH, part.ahead), BombBlock.PART, part);
            }
            helper.assertBlockProperty(AT, BombBlock.STAGE, Stage.READY);
            level.removeBlock(pos.relative(Direction.NORTH, broken.ahead), false);
            for (BombBlock.Part part : BombBlock.Part.values()) {
                helper.assertBlockNotPresent(BombContent.BOMB.get(), AT.relative(Direction.NORTH, part.ahead));
            }
            helper.assertFalse(ledger.alive(core), "core outlived its bomb");
        }
        helper.succeed();
    }
}
