package com.norwood.wfcore.power.turbine;

import java.util.HashSet;
import java.util.Set;

import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import com.norwood.wfcore.power.turbine.client.ThrownRotorRenderer;
import com.tterrag.registrate.util.entry.EntityEntry;

import static com.norwood.wfcore.WFCore.WF_MACHINES;

/** A rotor that left its shaft: bowls along on its rim, through walls and people, until it falls over. */
public class ThrownRotorEntity extends Entity {

    private static EntityEntry<ThrownRotorEntity> type;

    private static final EntityDataAccessor<ItemStack> ROTOR = SynchedEntityData.defineId(ThrownRotorEntity.class, EntityDataSerializers.ITEM_STACK);
    private static final EntityDataAccessor<Boolean> SPENT = SynchedEntityData.defineId(ThrownRotorEntity.class, EntityDataSerializers.BOOLEAN);

    private static final double GRAVITY = 0.06, TERMINAL = 1.6, DRAG = 0.99, ROLL_DRAG = 0.965, FLAT_DRAG = 0.6, BOUNCE = 0.35;
    private static final double SMASHES = 0.45, AFTER_WALL = 0.6, HARMLESS = 0.25, TOPPLES = 0.1;
    private static final int LIES = 2_400, SCRAP_LIES = 400;

    private final Set<Entity> struck = new HashSet<>();
    private int rest;

    /** Client only: radians round its axle, and 0 upright .. 1 flat. */
    private float roll, lastRoll, lay, lastLay;

    public ThrownRotorEntity(EntityType<? extends ThrownRotorEntity> type, Level level) {
        super(type, level);
    }

    static void register() {
        type = WF_MACHINES.<ThrownRotorEntity>entity("thrown_turbine_rotor", ThrownRotorEntity::new, MobCategory.MISC)
                .properties(p -> p.sized(1.8F, 1.8F).clientTrackingRange(10).updateInterval(2).fireImmune())
                .renderer(() -> ThrownRotorRenderer::new)
                .register();
    }

    /** @param shaft level unit vector; it leaves at a right angle to it, on either side */
    static void launch(ServerLevel level, Vec3 from, Vec3 shaft, ItemStack rotor, boolean small, boolean spent) {
        RandomSource random = level.random;
        double speed = TurbineRotors.THROW_SPEED.get() * (small ? 0.75 : 1) * (0.85 + 0.3 * random.nextDouble()), side = random.nextBoolean() ? 1 : -1;
        ThrownRotorEntity made = new ThrownRotorEntity(type.get(), level);
        made.entityData.set(ROTOR, rotor.copy());
        made.entityData.set(SPENT, spent);
        made.refreshDimensions();
        made.moveTo(from.x, from.y + (small ? 0.6 : 1.6), from.z);
        made.setDeltaMovement(new Vec3(-shaft.z * side, 0.55, shaft.x * side).scale(speed).add(shaft.scale(random.nextGaussian() * 0.12)));
        made.face();
        level.addFreshEntity(made);
    }

    /** Pieces instead of a flying rotor. */
    static void shatter(ServerLevel level, Vec3 at, ItemStack rotor, boolean small) {
        level.sendParticles(new ItemParticleOption(ParticleTypes.ITEM, rotor), at.x, at.y + 0.5, at.z, small ? 40 : 90, 0.4, 0.4, 0.4, 0.35);
        level.sendParticles(ParticleTypes.CRIT, at.x, at.y + 0.5, at.z, 40, 0.5, 0.5, 0.5, 0.8);
        level.playSound(null, at.x, at.y, at.z, SoundEvents.ITEM_BREAK, SoundSource.BLOCKS, 2, 0.6F);
    }

    public ItemStack rotor() {
        return entityData.get(ROTOR);
    }

    public boolean isSmall() {
        return TurbineRotors.isSmall(rotor());
    }

    public float roll(float partialTick) {
        return Mth.lerp(partialTick, lastRoll, roll);
    }

    public float lay(float partialTick) {
        return Mth.lerp(partialTick, lastLay, lay);
    }

    @Override
    public EntityDimensions getDimensions(Pose pose) {
        EntityDimensions full = super.getDimensions(pose);
        return isSmall() ? full.scale(0.55F) : full;
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (ROTOR.equals(key)) refreshDimensions();
    }

    private void face() {
        Vec3 way = getDeltaMovement();
        setYRot((float) (Mth.atan2(-way.x, way.z) * Mth.RAD_TO_DEG));
    }

    private boolean isLying() {
        return onGround() && getDeltaMovement().horizontalDistance() < TOPPLES;
    }

    @Override
    public void tick() {
        super.tick();
        Vec3 before = getDeltaMovement();
        double drag = !onGround() ? DRAG : isLying() ? FLAT_DRAG : ROLL_DRAG;
        before = new Vec3(before.x * drag, Math.max(-TERMINAL, before.y - GRAVITY), before.z * drag);
        setDeltaMovement(before);
        double speed = before.horizontalDistance();
        if (speed > TOPPLES) face();
        if (!level().isClientSide && before.length() > HARMLESS) strike(before);
        move(MoverType.SELF, before);
        Vec3 after = getDeltaMovement();
        if (horizontalCollision) {
            if (speed > SMASHES) {
                if (!level().isClientSide) smash(before);
                after = new Vec3(before.x * AFTER_WALL, Math.max(before.y, 0.12), before.z * AFTER_WALL);
            } else {
                after = new Vec3(after.x == 0 ? -before.x * BOUNCE : after.x, after.y, after.z == 0 ? -before.z * BOUNCE : after.z);
            }
        } else if (onGround() && before.y < -0.3) {
            after = new Vec3(after.x, -before.y * BOUNCE, after.z);
            level().playSound(null, blockPosition(), SoundEvents.ANVIL_LAND, SoundSource.BLOCKS, isSmall() ? 0.5F : 1, 0.6F);
        }
        setDeltaMovement(after);
        if (level().isClientSide) {
            turn(speed);
        } else if (isLying()) {
            rest();
        }
    }

    private void rest() {
        if (++rest < (entityData.get(SPENT) ? SCRAP_LIES : LIES)) return;
        if (!entityData.get(SPENT)) spawnAtLocation(battered());
        discard();
    }

    private ItemStack battered() {
        ItemStack stack = rotor().copy();
        stack.setDamageValue(Math.max(stack.getDamageValue(), stack.getMaxDamage() * 3 / 4));
        return stack;
    }

    private void turn(double speed) {
        lastRoll = roll;
        lastLay = lay;
        boolean lying = isLying();
        lay = Mth.approach(lay, lying ? 1 : 0, lying ? 0.09F : 0.3F);
        if (lying) return;
        roll += (float) Math.min(0.9, Math.max(speed, onGround() ? 0 : 0.5) / (getBbHeight() / 2));
        if (roll > Mth.TWO_PI) {
            roll -= Mth.TWO_PI;
            lastRoll -= Mth.TWO_PI;
        }
        if (speed < HARMLESS) return;
        if (onGround()) {
            for (int i = 0; i < 3; i++) level().addParticle(ParticleTypes.LAVA, getX(), getY() + 0.1, getZ(), 0, 0, 0);
        }
        level().addParticle(ParticleTypes.LARGE_SMOKE, getRandomX(0.4), getRandomY(), getRandomZ(0.4), 0, 0.02, 0);
    }

    private void strike(Vec3 velocity) {
        TurbineRotors.Metal metal = TurbineRotors.metal(rotor());
        double damage = TurbineRotors.THROW_DAMAGE.get() * (isSmall() ? 0.5 : 1) * velocity.length() * (metal == null ? 1 : metal.stats().getDamage() / 3);
        AABB path = getBoundingBox().inflate(0.2).expandTowards(velocity);
        for (LivingEntity victim : level().getEntitiesOfClass(LivingEntity.class, path)) {
            if (struck.add(victim) && victim.hurt(damageSources().thrown(this, null), (float) damage)) {
                victim.push(velocity.x * 0.8, 0.3, velocity.z * 0.8);
            }
        }
    }

    private void smash(Vec3 velocity) {
        Vec3 at = getBoundingBox().getCenter().add(new Vec3(velocity.x, 0, velocity.z).normalize().scale(getBbWidth() / 2 + 0.4));
        level().explode(this, at.x, at.y, at.z, (float) (TurbineRotors.SMASH_BLAST.get() * (isSmall() ? 0.55 : 1)), Level.ExplosionInteraction.BLOCK);
    }

    @Override
    public boolean isPickable() {
        return !isRemoved();
    }

    @Override
    public InteractionResult interact(Player player, InteractionHand hand) {
        if (!isLying()) return InteractionResult.PASS;
        if (!level().isClientSide) {
            if (!entityData.get(SPENT)) player.getInventory().placeItemBackInInventory(battered());
            discard();
        }
        return InteractionResult.sidedSuccess(level().isClientSide);
    }

    @Override
    public ItemStack getPickResult() {
        return rotor().copy();
    }

    /** The blast that threw it would push it on again. */
    @Override
    public boolean ignoreExplosion(Explosion explosion) {
        return true;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(ROTOR, ItemStack.EMPTY).define(SPENT, false);
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        entityData.set(ROTOR, ItemStack.parseOptional(registryAccess(), tag.getCompound("Rotor")));
        entityData.set(SPENT, tag.getBoolean("Spent"));
        rest = tag.getInt("Rest");
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        tag.put("Rotor", rotor().saveOptional(registryAccess()));
        tag.putBoolean("Spent", entityData.get(SPENT));
        tag.putInt("Rest", rest);
    }
}
