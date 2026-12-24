package net.createhotsprings.compat;

import java.util.List;
import java.util.Set;

import net.neoforged.fml.loading.LoadingModList;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

/** Leaves the mixins for Sodium out where it is not installed. */
public final class SodiumMixins implements IMixinConfigPlugin {
    @Override
    public void onLoad(String mixinPackage) { }

    @Override
    public String getRefMapperConfig() {
        return null;
    }

    @Override
    public boolean shouldApplyMixin(String target, String mixin) {
        return LoadingModList.get().getModFileById("sodium") != null;
    }

    @Override
    public void acceptTargets(Set<String> mine, Set<String> others) { }

    @Override
    public List<String> getMixins() {
        return null;
    }

    @Override
    public void preApply(String target, ClassNode node, String mixin, IMixinInfo info) { }

    @Override
    public void postApply(String target, ClassNode node, String mixin, IMixinInfo info) { }
}
