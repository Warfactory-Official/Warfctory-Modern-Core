package com.norwood.wfcore.bombcore;

import static com.norwood.wfcore.WFCore.WF_MACHINES;

import java.util.List;

import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.common.data.WFDataComponents;
import com.tterrag.registrate.util.entry.BlockEntityEntry;
import com.tterrag.registrate.util.entry.BlockEntry;
import com.tterrag.registrate.util.entry.ItemEntry;
import com.tterrag.registrate.util.nullness.NonNullBiConsumer;
import com.mojang.serialization.Codec;
import com.wf.wflib.carry.api.Carry;
import com.wf.wflib.recon.api.Signature;
import com.wf.wflib.recon.api.SignatureProviders;

import net.minecraft.commands.Commands;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SoundType;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.registries.DeferredHolder;

@EventBusSubscriber(modid = WFCore.MOD_ID)
public final class BombContent {

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<CoreTraits>> CORE =
            WFDataComponents.DATA_COMPONENTS.registerComponentType("bomb_core",
                    b -> b.persistent(CoreTraits.CODEC).networkSynchronized(CoreTraits.STREAM_CODEC));
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Float>> QUALITY =
            WFDataComponents.DATA_COMPONENTS.registerComponentType("bomb_quality",
                    b -> b.persistent(Codec.FLOAT).networkSynchronized(ByteBufCodecs.FLOAT));

    /** Player = 0.5-ish, light aircraft = single digits. */
    private static final float RADAR = 8;
    private static final double CORE_SPEED = -0.2;
    private static final double BOMB_SPEED = -0.5;

    public static BlockEntry<FallenCoreBlock> FALLEN_CORE;
    public static BlockEntry<BombBlock> BOMB;
    public static BlockEntityEntry<BombBlockEntity> BOMB_BE;
    public static ItemEntry<BombCoreItem> BOMB_CORE;
    public static ItemEntry<NuclearBombItem> NUCLEAR_BOMB;

    private BombContent() {}

    public static void init() {
        FALLEN_CORE = WF_MACHINES.block("fallen_core", FallenCoreBlock::new)
                .initialProperties(() -> Blocks.BEDROCK)
                .properties(p -> p.noLootTable().noOcclusion().lightLevel(s -> 9).sound(SoundType.METAL))
                .lang("Fallen Bomb Core")
                .blockstate(NonNullBiConsumer.noop())
                .register();
        BOMB = WF_MACHINES.block("bomb_casing", BombBlock::new)
                .initialProperties(() -> Blocks.IRON_BLOCK)
                .properties(p -> p.strength(5, 3_600_000).noOcclusion()
                        .lightLevel(s -> s.getValue(BombBlock.STAGE) == BombBlock.Stage.ARMED ? 7 : 0))
                .lang("Bomb Casing")
                .blockstate(NonNullBiConsumer.noop())
                .tag(BlockTags.MINEABLE_WITH_PICKAXE)
                .item(BlockItem::new)
                .model(NonNullBiConsumer.noop())
                .build()
                .register();
        BOMB_BE = WF_MACHINES.blockEntity("bomb_casing", BombBlockEntity::new).validBlock(BOMB).register();
        BOMB_CORE = WF_MACHINES.item("bomb_core", BombCoreItem::new)
                .lang("Bomb Core")
                .properties(p -> p.stacksTo(1).fireResistant())
                .tag(Carry.CARRY_ONLY)
                .model(NonNullBiConsumer.noop())
                .register();
        NUCLEAR_BOMB = WF_MACHINES.item("nuclear_bomb", p -> new NuclearBombItem(BOMB.get(), p))
                .lang("Nuclear Bomb")
                .properties(p -> p.stacksTo(1).fireResistant())
                .tag(Carry.CARRY_ONLY)
                .model(NonNullBiConsumer.noop())
                .register();
        SignatureProviders.PROVIDERS.register(WFCore.id("bomb_core"), 10,
                e -> loud(e) ? Signature.radar(RADAR) : null);
    }

    private static boolean loud(Entity entity) {
        return entity instanceof Player p ? hot(held(p)) : entity instanceof ItemEntity i && hot(i.getItem());
    }

    private static boolean hot(ItemStack stack) {
        return stack.is(BOMB_CORE.get()) || stack.is(NUCLEAR_BOMB.get());
    }

    // ------------------------------------------------------------------ carrying

    static ItemStack held(Player player) {
        ItemStack carried = Carry.carried(player);
        return carried.isEmpty() ? player.getMainHandItem() : carried;
    }

    static void takeHeld(Player player) {
        if (Carry.carried(player).isEmpty()) {
            player.getMainHandItem().shrink(1);
        } else {
            Carry.set((ServerPlayer) player, ItemStack.EMPTY);
        }
    }

    static boolean handsFree(Player player) {
        return Carry.carried(player).isEmpty() && Carry.body(player) < 0;
    }

    static void give(Player player, ItemStack stack) {
        if (Carry.exempt(player)) {
            player.getInventory().placeItemBackInInventory(stack);
        } else {
            Carry.set((ServerPlayer) player, stack);
        }
    }

    public static ItemStack core(CoreTraits core) {
        ItemStack stack = BOMB_CORE.asStack();
        stack.set(CORE, core);
        return stack;
    }

    public static ItemStack bomb(CoreTraits core, float quality) {
        ItemStack stack = NUCLEAR_BOMB.asStack();
        stack.set(CORE, core);
        stack.set(QUALITY, quality);
        return stack;
    }

    /** Runs after the carry system's own storage deposit: a cancelled click never arrives here. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    static void onUseBlock(PlayerInteractEvent.RightClickBlock event) {
        Player player = event.getEntity();
        ItemStack carried = Carry.carried(player);
        if (!carried.is(NUCLEAR_BOMB.get()) || !Carry.carrying(player) || event.getHand() != InteractionHand.MAIN_HAND) {
            return;
        }
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);
        if (player instanceof ServerPlayer server) {
            ItemStack placing = carried.copy();
            placing.useOn(new UseOnContext(event.getLevel(), player, event.getHand(), placing, event.getHitVec()));
            if (placing.isEmpty()) {
                Carry.set(server, ItemStack.EMPTY);
            }
        }
    }

    @SubscribeEvent
    static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.tickCount % 10 != 0) {
            return;
        }
        ItemStack carried = Carry.carried(player);
        if (hot(carried) && !BombLedger.get(player.serverLevel()).alive(carried.get(CORE))) {
            Carry.set(player, ItemStack.EMPTY);
            player.displayClientMessage(Component.translatable("wfcore.bomb.decayed"), true);
            carried = ItemStack.EMPTY;
        }
        AttributeInstance speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
        double slow = carried.is(NUCLEAR_BOMB.get()) ? BOMB_SPEED : carried.is(BOMB_CORE.get()) ? CORE_SPEED : 0;
        AttributeModifier now = speed.getModifier(WFCore.id("bomb_load"));
        if ((now == null ? 0 : now.amount()) != slow) {
            speed.removeModifier(WFCore.id("bomb_load"));
            if (slow != 0) {
                speed.addTransientModifier(new AttributeModifier(WFCore.id("bomb_load"), slow,
                        AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
            }
        }
    }

    @SubscribeEvent
    static void onServerTick(ServerTickEvent.Post event) {
        if (event.getServer().getTickCount() % 100 == 0) {
            BombLedger.get(event.getServer().overworld()).tick(event.getServer());
        }
    }

    /** {@code /wfbomb list}, {@code /wfbomb drop}: operators only; a drop ignores the cap and the schedule. */
    @SubscribeEvent
    static void onCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("wfbomb").requires(s -> s.hasPermission(2))
                .then(Commands.literal("list").executes(c -> {
                    List<Component> lines = BombLedger.get(c.getSource().getLevel()).describe();
                    lines.forEach(line -> c.getSource().sendSuccess(() -> line, false));
                    return lines.size();
                }))
                .then(Commands.literal("drop").executes(c -> {
                    if (BombLedger.get(c.getSource().getLevel()).drop(c.getSource().getServer())) {
                        return 1;
                    }
                    c.getSource().sendFailure(Component.translatable("wfcore.bomb.no_site"));
                    return 0;
                })));
    }

    @SubscribeEvent
    static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        Holds.forget(event.getEntity());
    }
}
