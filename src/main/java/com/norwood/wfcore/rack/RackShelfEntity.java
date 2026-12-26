package com.norwood.wfcore.rack;

import java.util.HashSet;
import java.util.Set;

import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import org.jetbrains.annotations.Nullable;

import com.norwood.wfcore.common.data.WFItems;
import com.norwood.wfcore.common.sound.WFSounds;
import com.norwood.wfcore.rack.client.RackShelfRenderer;
import com.tterrag.registrate.util.entry.EntityEntry;

import static com.norwood.wfcore.WFCore.WF_MACHINES;

/** A shelf blown out of its rack: flies the same on both sides, hits what is before it, spills its cards where it strikes. */
public class RackShelfEntity extends Entity {

    private static EntityEntry<RackShelfEntity> type;

    /** {@link RackCard#code} of its cards, 4 bits each, then the shelf. */
    private static final EntityDataAccessor<Integer> LOAD = SynchedEntityData.defineId(RackShelfEntity.class, EntityDataSerializers.INT);
    private static final int CARD_BITS = 4, CARDS = (1 << CARD_BITS * RackAim.SLOTS) - 1;

    private static final double GRAVITY = 0.055, DRAG = 0.985, GROUND_DRAG = 0.6, BOUNCE = 0.3, TERMINAL = 1.4;
    private static final double HARMLESS = 0.35;
    private static final float DAMAGE = 9;
    private static final int LIFE = 400, SMOKES = 160;

    private final Set<Entity> struck = new HashSet<>();
    private int age;

    /** Client only, degrees. */
    private float pitch, lastPitch;

    public RackShelfEntity(EntityType<? extends RackShelfEntity> type, Level level) {
        super(type, level);
    }

    public static void register() {
        type = WF_MACHINES.<RackShelfEntity>entity("rack_shelf", RackShelfEntity::new, MobCategory.MISC)
                .properties(p -> p.sized(1.2F, 0.45F).clientTrackingRange(8).updateInterval(10).fireImmune())
                .renderer(() -> RackShelfRenderer::new)
                .register();
    }

    /** @param cards {@link RackCard#code}s, 4 bits each */
    static RackShelfEntity of(Level level, Vec3 at, Direction front, int shelf, int cards, Vec3 velocity) {
        RackShelfEntity made = new RackShelfEntity(type.get(), level);
        made.moveTo(at.x, at.y, at.z, front.toYRot(), 0);
        made.setDeltaMovement(velocity);
        made.entityData.set(LOAD, shelf << CARD_BITS * RackAim.SLOTS | cards);
        return made;
    }

    public int shelf() {
        return entityData.get(LOAD) >> CARD_BITS * RackAim.SLOTS;
    }

    @Nullable
    public RackCard card(int slot) {
        int code = entityData.get(LOAD) >> CARD_BITS * slot & (1 << CARD_BITS) - 1;
        return code == 0 ? null : RackCard.ALL.get(code - 1);
    }

    public float pitch(float partialTick) {
        return Mth.lerp(partialTick, lastPitch, pitch);
    }

    @Override
    public void tick() {
        super.tick();
        Vec3 before = getDeltaMovement();
        before = new Vec3(before.x * DRAG, Math.max(-TERMINAL, before.y - GRAVITY), before.z * DRAG);
        setDeltaMovement(before);
        if (!level().isClientSide && before.length() > HARMLESS) {
            strike(before);
        }
        move(MoverType.SELF, before);
        Vec3 after = getDeltaMovement();
        double x = horizontalCollision && after.x == 0 ? -before.x * BOUNCE : after.x;
        double z = horizontalCollision && after.z == 0 ? -before.z * BOUNCE : after.z;
        setDeltaMovement(onGround() ? new Vec3(x * GROUND_DRAG, 0, z * GROUND_DRAG) : new Vec3(x, after.y, z));
        age++;
        if (level().isClientSide) {
            tumble();
            if (age < SMOKES && (!onGround() || age % 3 == 0)) {
                level().addParticle(onGround() ? ParticleTypes.SMOKE : ParticleTypes.LARGE_SMOKE, getRandomX(0.8), getRandomY(), getRandomZ(0.8), 0, 0.03, 0);
            }
        } else if (age > LIFE) {
            spill();
            discard();
        } else if (onGround() || horizontalCollision) {
            spill();
        }
    }

    private void tumble() {
        lastPitch = pitch;
        if (onGround()) {
            pitch = Mth.approach(pitch, Math.round(pitch / 180) * 180, 30);
        } else {
            pitch += 14 + 4 * Math.floorMod(getId(), 5);
        }
    }

    private void strike(Vec3 velocity) {
        AABB path = getBoundingBox().inflate(0.7, 0.2, 0.7).expandTowards(velocity);
        for (LivingEntity victim : level().getEntitiesOfClass(LivingEntity.class, path)) {
            if (struck.add(victim) && victim.hurt(damageSources().thrown(this, null), DAMAGE * (float) velocity.length())) {
                victim.push(velocity.x * 0.6, 0.2, velocity.z * 0.6);
            }
        }
    }

    private void spill() {
        int load = entityData.get(LOAD);
        if ((load & CARDS) == 0) {
            return;
        }
        for (int slot = 0; slot < RackAim.SLOTS; slot++) {
            RackCard card = card(slot);
            if (card != null) {
                level().addFreshEntity(new ItemEntity(level(), getX(), getY() + 0.3, getZ(), WFItems.RACK_CARDS.get(card).asStack(),
                        random.triangle(0, 0.12), 0.2, random.triangle(0, 0.12)));
            }
        }
        entityData.set(LOAD, load & ~CARDS);
        level().playSound(null, blockPosition(), WFSounds.RACK_SHELF_IN.get(), SoundSource.BLOCKS, 1, 0.7F);
    }

    /** The blast that threw it would push it on again. */
    @Override
    public boolean ignoreExplosion(Explosion explosion) {
        return true;
    }

    @Override
    public AABB getBoundingBoxForCulling() {
        return getBoundingBox().inflate(1.5);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(LOAD, 0);
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        entityData.set(LOAD, tag.getInt("Load"));
        age = tag.getInt("Age");
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        tag.putInt("Load", entityData.get(LOAD));
        tag.putInt("Age", age);
    }
}
