package net.createhotsprings.mixin.iris;

import com.google.common.collect.ImmutableList;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;

import net.createhotsprings.client.RayWater;
import net.irisshaders.iris.shaderpack.include.AbsolutePackPath;
import net.irisshaders.iris.shaderpack.include.IncludeGraph;
import net.irisshaders.iris.shaderpack.include.IncludeProcessor;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/** Match the whole set once per pack, before Iris caches the expanded includes. */
@Mixin(value = IncludeProcessor.class, remap = false)
abstract class RayWaterMixin {
    @Shadow
    @Final
    private IncludeGraph graph;

    @Unique
    private Boolean hotSprings$ray;

    @ModifyReturnValue(method = "process", at = @At("RETURN"), require = 0)
    private ImmutableList<String> hotSprings$water(ImmutableList<String> lines, AbsolutePackPath path) {
        if (hotSprings$ray == null) {
            hotSprings$ray = RayWater.matches(name -> {
                var file = graph.getNodes().get(AbsolutePackPath.fromAbsolutePath(name));
                return file == null ? null : file.getLines();
            });
            RayWater.loaded(hotSprings$ray);
        }
        return hotSprings$ray && lines != null ? RayWater.adapt(path.getPathString(), lines) : lines;
    }
}
