package com.norwood.wfcore.mixin;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.entity.HopperBlockEntity;

import com.norwood.wfcore.integration.combinedassault.rail.CarAccess;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

import java.util.function.Predicate;

@Mixin(HopperBlockEntity.class)
public class HopperRailCarMixin {

    @ModifyArg(method = "getEntityContainer", index = 2,
               at = @At(value = "INVOKE",
                        target = "Lnet/minecraft/world/level/Level;getEntities(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/AABB;Ljava/util/function/Predicate;)Ljava/util/List;"))
    private static Predicate<? super Entity> wfcore$notRailCars(Predicate<? super Entity> containers) {
        return entity -> containers.test(entity) && !CarAccess.closed(entity);
    }
}
