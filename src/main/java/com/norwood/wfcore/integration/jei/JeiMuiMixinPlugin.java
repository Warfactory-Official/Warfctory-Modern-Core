package com.norwood.wfcore.integration.jei;

import java.nio.file.Files;
import java.util.List;
import java.util.Set;

import net.neoforged.fml.loading.LoadingModList;
import net.neoforged.fml.loading.moddiscovery.ModFileInfo;

import org.apache.maven.artifact.versioning.DefaultArtifactVersion;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

/** Gate: ModularUI still ships {@code RecipeSlotAccessor} (pre-19.51 fields) && JEI >= 19.51. */
public final class JeiMuiMixinPlugin implements IMixinConfigPlugin {

    private static final String ACCESSOR = "brachy/modularui/core/mixins/jei/RecipeSlotAccessor.class";

    private boolean enabled;

    @Override
    public void onLoad(String mixinPackage) {
        ModFileInfo jei = LoadingModList.get().getModFileById("jei");
        ModFileInfo mui = LoadingModList.get().getModFileById("modularui");
        enabled = jei != null && mui != null
                && jei.getMods().getFirst().getVersion().compareTo(new DefaultArtifactVersion("19.51")) >= 0
                && Files.exists(mui.getFile().findResource(ACCESSOR));
    }

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        return enabled;
    }

    @Override
    public String getRefMapperConfig() {
        return null;
    }

    @Override
    public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {}

    @Override
    public List<String> getMixins() {
        return null;
    }

    @Override
    public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {}

    @Override
    public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {}
}
