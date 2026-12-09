package com.norwood.wfcore.powerline;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.BlockSnapshot;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.common.data.WFItems;
import com.norwood.wfcore.common.machine.ACHatchPartMachine;
import com.norwood.wfcore.common.machine.TransformerHeat;
import com.norwood.wfcore.common.machine.TransformerRig;

@GameTestHolder(WFCore.MOD_ID)
@PrefixGameTestTemplate(false)
public class AcHazardGameTest {

    private static final String ARENA = AcPowerGameTest.ARENA;

    private record Line(ACHatchPartMachine out, ACHatchPartMachine in, PylonBlockEntity a, PylonBlockEntity b) {

        Span span() {
            return a.span(0, b.getBlockPos(), 0);
        }

        Vec3 mid() {
            boolean aOwns = Span.owner(a.getBlockPos(), b.getBlockPos());
            return (aOwns ? span() : b.span(0, a.getBlockPos(), 0)).point(aOwns ? a.getBlockPos() : b.getBlockPos(), 0.5f);
        }
    }

    private static Line line(GameTestHelper h, int z) {
        PylonBlockEntity a = PowerLineGameTest.pylon(h, 3, 1, z, PylonKind.PYLON_WOOD);
        PylonBlockEntity b = PowerLineGameTest.pylon(h, 17, 1, z, PylonKind.PYLON_WOOD);
        ACHatchPartMachine out = AcPowerGameTest.hatch(h, 2, 1, z, true, Direction.EAST);
        ACHatchPartMachine in = AcPowerGameTest.hatch(h, 18, 1, z, false, Direction.WEST);
        AcPowerGameTest.linkAc(a, 0, b, 0, ACConductor.ACSR);
        return new Line(out, in, a, b);
    }

    private static void shield(PylonBlockEntity a, PylonBlockEntity b) {
        int na = a.kind().nodes(), nb = b.kind().nodes();
        PylonWiring.link(a, na, b, nb, ShieldWire.INSTANCE, PylonWiring.length(a, na, b, nb));
    }

    private static Pig pigAt(GameTestHelper h, Vec3 at) {
        Pig pig = EntityType.PIG.create(h.getLevel());
        pig.moveTo(at.x, at.y, at.z);
        pig.setNoAi(true);
        pig.setNoGravity(true);
        h.getLevel().addFreshEntity(pig);
        return pig;
    }

    /** Places stone at {@code rel} and posts the placement event as {@code BlockItem} does. */
    private static void place(GameTestHelper h, BlockPos rel) {
        BlockPos abs = h.absolutePos(rel);
        BlockState against = h.getLevel().getBlockState(abs);
        h.setBlock(rel, Blocks.STONE);
        NeoForge.EVENT_BUS.post(new BlockEvent.EntityPlaceEvent(
                BlockSnapshot.create(h.getLevel().dimension(), h.getLevel(), abs), against, null));
    }

    @GameTest(template = ARENA, timeoutTicks = 100)
    public static void blockPlacedInClearanceFlashesOverAndTrips(GameTestHelper h) {
        Line line = line(h, 2);
        Pig pig = pigAt(h, line.mid().add(1.5, -1.1, 0));
        h.runAfterDelay(3, () -> {
            place(h, new BlockPos(10, 2, 8));
            h.assertTrue(!line.out.isTripped(), "far placement tripped the line");
            h.assertTrue(pig.getHealth() == pig.getMaxHealth(), "far placement hurt the pig");
            place(h, new BlockPos(10, 5, 2));
            h.assertTrue(h.getLevel().getBlockState(h.absolutePos(new BlockPos(10, 5, 2))).is(Blocks.STONE),
                    "stone not placed");
            h.assertTrue(line.out.isTripped() && line.in.isTripped(), "no trip after the intrusion");
            h.assertTrue(line.out.pushAC(100, false) == 0, "tripped line carried energy");
            h.assertTrue(pig.getHealth() < pig.getMaxHealth(), "no arc damage inside clearance");
            h.succeed();
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 100)
    public static void liveAcLineArcsEntitiesInsideClearance(GameTestHelper h) {
        Line line = line(h, 2);
        Pig safe = pigAt(h, line.mid().add(0, -3.5, 3));
        Pig pig = pigAt(h, line.mid().add(0, -1.2, 0));
        h.onEachTick(() -> {
            line.in.drainBuffer(line.in.getStored());
            line.out.pushAC(1000, false);
            h.assertTrue(safe.getHealth() == safe.getMaxHealth(), "arc reached beyond clearance");
            if (pig.getHealth() < pig.getMaxHealth()) h.succeed();
        });
    }

    @GameTest(template = ARENA)
    public static void idleAcLineDoesNotArc(GameTestHelper h) {
        Line line = line(h, 2);
        Pig pig = pigAt(h, line.mid().add(0, -1.2, 0));
        h.runAfterDelay(40, () -> {
            h.assertTrue(pig.getHealth() == pig.getMaxHealth(), "dead line arced");
            h.succeed();
        });
    }

    @GameTest(template = ARENA)
    public static void explosionCutsSpansInRange(GameTestHelper h) {
        Line near = line(h, 2);
        Line away = line(h, 9);
        h.runAfterDelay(3, () -> {
            Vec3 c = near.mid();
            h.getLevel().explode(null, c.x, c.y, c.z, 3f, Level.ExplosionInteraction.NONE);
            h.assertTrue(near.a.spans().isEmpty() && near.b.spans().isEmpty(), "span survived the blast");
            h.assertTrue(away.a.spans().size() == 1 && away.b.spans().size() == 1, "distant span cut");
            h.assertTrue(near.out.pushAC(100, false) == 0, "energy crossed a cut line");
            h.succeed();
        });
    }

    @GameTest(template = ARENA)
    public static void shieldWirePreventsALightningTrip(GameTestHelper h) {
        Line shielded = line(h, 2);
        Line bare = line(h, 8);
        shield(shielded.a, shielded.b);
        h.runAfterDelay(3, () -> {
            h.assertTrue(shielded.a.shielded() && !bare.a.shielded(), "shield state");
            shielded.a.strike();
            shielded.b.strike();
            h.assertTrue(!shielded.out.isTripped(), "shielded line tripped");
            bare.a.strike();
            h.assertTrue(bare.out.isTripped() && bare.in.isTripped(), "unshielded strike did not trip");
        });
        h.runAfterDelay(6, () -> {
            Span power = bare.span();
            boolean hot = bare.a.span(0, bare.b.getBlockPos(), 0).temperature() > SpanState.DEFAULT_TEMP
                    || bare.b.span(0, bare.a.getBlockPos(), 0).temperature() > SpanState.DEFAULT_TEMP;
            h.assertTrue(hot && power != null, "no span heat from the strike");
            h.succeed();
        });
    }

    @GameTest(template = ARENA)
    public static void cuttingTheShieldWireLeavesThatStretchUnprotected(GameTestHelper h) {
        Line line = line(h, 2);
        shield(line.a, line.b);
        h.runAfterDelay(3, () -> {
            line.a.strike();
            h.assertTrue(!line.out.isTripped(), "shield did not hold");
            int top = line.a.kind().nodes();
            PylonBlockEntity.sever(h.getLevel(), line.a.getBlockPos(), line.a.span(top, line.b.getBlockPos(), top));
            h.assertTrue(!line.a.shielded() && !line.b.shielded(), "shield survived the cut");
            h.assertTrue(line.a.spans().size() == 1, "power span cut with the shield");
            line.a.strike();
            h.assertTrue(line.out.isTripped(), "unprotected stretch held");
            h.succeed();
        });
    }

    @GameTest(template = ARENA)
    public static void surgeArresterTakesStrikesThenIsSpent(GameTestHelper h) {
        Line line = line(h, 2);
        Player player = h.makeMockPlayer(GameType.SURVIVAL);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(WFItems.SURGE_ARRESTER.get(), 2));
        PylonWiring.use(player.getMainHandItem(), h.getLevel(), line.a.getBlockPos(), player);
        h.assertTrue(line.a.arrester() == PylonBlockEntity.ARRESTER_STRIKES, "not fitted " + line.a.arrester());
        h.assertTrue(player.getMainHandItem().getCount() == 1, "item not consumed");
        PylonWiring.use(player.getMainHandItem(), h.getLevel(), line.a.getBlockPos(), player);
        h.assertTrue(player.getMainHandItem().getCount() == 1, "second arrester fitted over the first");
        h.runAfterDelay(3, () -> {
            for (int i = 0; i < PylonBlockEntity.ARRESTER_STRIKES; i++) {
                line.a.strike();
                h.assertTrue(!line.out.isTripped(), "arrester strike " + i + " tripped");
            }
            h.assertTrue(line.a.arrester() == 0, "charges left " + line.a.arrester());
            line.a.strike();
            h.assertTrue(line.out.isTripped(), "spent arrester still protects");
            h.succeed();
        });
    }

    @GameTest(template = ARENA)
    public static void strikeOnTheLineOpensTheBreakerAndSparesTheTransformer(GameTestHelper h) {
        Line line = line(h, 2);
        TransformerGameTest.Buf dc = new TransformerGameTest.Buf(0, 1_000_000);
        TransformerRig rig = new TransformerRig();
        rig.powerInput = dc;
        rig.acOut = line.out;
        h.runAfterDelay(3, () -> {
            line.a.strike();
            dc.stored = 10_000;
            rig.tick(true);
            h.assertTrue(rig.status == TransformerRig.STATUS_TRIPPED, "status " + rig.status);
            h.assertTrue(dc.stored == 10_000, "converted through a strike");
            h.assertTrue(rig.heat.temperature() == TransformerHeat.T_AMB, "transformer heated " + rig.heat.temperature());
            h.assertTrue(!line.out.breakerOpen(), "transformer breaker opened by the line");
            h.succeed();
        });
    }

    @GameTest(template = ARENA)
    public static void shieldWireStringsTopToTopPricedPerMetre(GameTestHelper h) {
        PylonBlockEntity a = PowerLineGameTest.pylon(h, 3, 1, 2, PylonKind.PYLON_WOOD);
        PylonBlockEntity b = PowerLineGameTest.pylon(h, 13, 1, 2, PylonKind.PYLON_WOOD);
        h.assertTrue(PylonWiring.validate(a, 0, b, 0, ShieldWire.INSTANCE) != null, "shield on a power node");
        h.assertTrue(PylonWiring.validate(a, 1, b, 1, ACConductor.ACSR) != null, "conductor on the shield node");
        Player player = h.makeMockPlayer(GameType.SURVIVAL);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(WFItems.SHIELD_WIRE.get(), 20));
        PylonWiring.use(player.getMainHandItem(), h.getLevel(), a.getBlockPos(), player);
        PylonWiring.use(player.getMainHandItem(), h.getLevel(), b.getBlockPos(), player);
        h.assertTrue(a.shielded() && b.shielded(), "not strung");
        h.assertTrue(player.getMainHandItem().getCount() == 10, "left " + player.getMainHandItem().getCount());
        Vec3 top = a.mount(1);
        h.assertTrue(top.y > a.mounts()[0].y, "shield mount below the power mount");
        h.succeed();
    }
}
