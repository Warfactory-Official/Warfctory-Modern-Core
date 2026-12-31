package com.norwood.wfcore.mixin;

import net.minecraft.world.phys.AABB;

import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.gregtechceu.gtceu.utils.GTUtil;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;

/** FIXME GregTech: takes the lower corner for both => zero size, block cannot be hit. */
@Mixin(GTUtil.class)
public class GTBoxRotationMixin {

    @ModifyReturnValue(method = "rotateAABB(Lnet/minecraft/world/phys/AABB;Lorg/joml/Vector3f;D)Lnet/minecraft/world/phys/AABB;", at = @At("RETURN"))
    private static AABB wfcore$bothCorners(AABB turned, AABB box, Vector3f axis, double degree) {
        Vector3f high = new Vector3f((float) box.maxX, (float) box.maxY, (float) box.maxZ).sub(0.5F, 0.5F, 0.5F)
                .rotateAxis((float) Math.toRadians(degree), axis.x, axis.y, axis.z).add(0.5F, 0.5F, 0.5F);
        return new AABB(turned.minX, turned.minY, turned.minZ, high.x, high.y, high.z);
    }
}
