package net.mehvahdjukaar.moonlight.api.resources.pack;

import net.mehvahdjukaar.moonlight.api.platform.PlatHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;

public abstract class DynamicServerResourceProvider extends DynamicResourcesProvider {

    protected DynamicServerResourceProvider(ResourceLocation name, PackGenerationStrategy generationPolicy) {
        super(name, PackType.SERVER_DATA, generationPolicy);
        //data maps
        if (PlatHelper.getPlatform().isForge())
            this.addSupportedNamespaces("neoforge");
    }
}
