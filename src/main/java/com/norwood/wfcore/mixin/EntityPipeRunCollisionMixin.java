package com.norwood.wfcore.mixin;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.norwood.wfcore.pipeline.PipeRunBody;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.ArrayList;
import java.util.List;

@Mixin(Entity.class)
abstract class EntityPipeRunCollisionMixin {

    @WrapOperation(method = "collide", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;getEntityCollisions(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/AABB;)Ljava/util/List;"))
    private List<VoxelShape> wfcore$pipeRuns(Level level, Entity self, AABB box, Operation<List<VoxelShape>> op) {
        List<VoxelShape> shapes = op.call(level, self, box);
        List<VoxelShape> runs = PipeRunBody.shapes(level, box);
        if (runs.isEmpty()) return shapes;
        List<VoxelShape> out = new ArrayList<>(shapes.size() + runs.size());
        out.addAll(shapes);
        out.addAll(runs);
        return out;
    }
}
