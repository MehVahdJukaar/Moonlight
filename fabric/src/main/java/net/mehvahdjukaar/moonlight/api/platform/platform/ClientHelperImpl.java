package net.mehvahdjukaar.moonlight.api.platform.platform;

import com.google.common.base.Suppliers;
import com.google.gson.JsonElement;
import net.fabricmc.fabric.api.blockrenderlayer.v1.BlockRenderLayerMap;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.particle.v1.ParticleFactoryRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.*;
import net.fabricmc.fabric.api.resource.IdentifiableResourceReloadListener;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.fabricmc.fabric.api.resource.ResourcePackActivationType;
import net.fabricmc.loader.api.FabricLoader;
import net.mehvahdjukaar.moonlight.api.client.ItemRenderExtension;
import net.mehvahdjukaar.moonlight.api.client.model.platform.MLFabricModelLoaderRegistry;
import net.mehvahdjukaar.moonlight.api.integration.mod_menu.ModMenuCompat;
import net.mehvahdjukaar.moonlight.api.item.IItemDecoratorRenderer;
import net.mehvahdjukaar.moonlight.api.platform.ClientHelper;
import net.mehvahdjukaar.moonlight.api.platform.PlatHelper;
import net.mehvahdjukaar.moonlight.core.Moonlight;
import net.mehvahdjukaar.moonlight.core.misc.platform.ITextureAtlasSpriteExtension;
import net.mehvahdjukaar.moonlight.platform.MoonlightFabricClient;
import net.minecraft.client.color.block.BlockColor;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.color.item.ItemColor;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.MenuAccess;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BlockModel;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelManager;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.PreparableReloadListener;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.nio.file.Path;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;

public class ClientHelperImpl {

    public static void registerRenderType(Block block, RenderType... type) {
        BlockRenderLayerMap.INSTANCE.putBlock(block, type[0]);
    }

    public static void addParticleRegistration(Consumer<ClientHelper.ParticleEvent> eventListener) {
        Moonlight.assertInitPhase();
        MoonlightFabricClient.addClientTask(() -> {
            eventListener.accept(ClientHelperImpl::registerParticle);
        });
    }

    private static <P extends ParticleType<T>, T extends ParticleOptions> void registerParticle(P type, ClientHelper.ParticleFactory<T> registration) {
        ParticleFactoryRegistry.getInstance().register(type, registration::create);
    }

    public static void addEntityRenderersRegistration(Consumer<ClientHelper.EntityRendererEvent> eventListener) {
        Moonlight.assertInitPhase();

        MoonlightFabricClient.addClientTask(() -> {
            eventListener.accept(EntityRendererRegistry::register);
        });
    }

    public static void addEntityLayersRegistration(ClientHelper.EntityLayerEvent listener) {
        Moonlight.assertInitPhase();

        LivingEntityFeatureRendererRegistrationCallback.EVENT.register((type, renderer, helper, context) ->
                listener.onRendererCreated(type, renderer, helper::register, context));
    }

    public static void addBlockEntityRenderersRegistration(Consumer<ClientHelper.BlockEntityRendererEvent> eventListener) {
        Moonlight.assertInitPhase();

        MoonlightFabricClient.addClientTask(() -> {
            eventListener.accept(BlockEntityRenderers::register);
        });
    }

    public static void addBlockColorsRegistration(Consumer<ClientHelper.BlockColorEvent> eventListener) {
        Moonlight.assertInitPhase();

        MoonlightFabricClient.addClientTask(() -> {
            eventListener.accept(new ClientHelper.BlockColorEvent() {
                @Override
                public void register(BlockColor color, Block... block) {
                    ColorProviderRegistry.BLOCK.register(color, block);
                }

                @Override
                public int getColor(BlockState block, BlockAndTintGetter level, BlockPos pos, int tint) {
                    var c = ColorProviderRegistry.BLOCK.get(block.getBlock());
                    return c == null ? -1 : c.getColor(block, level, pos, tint);
                }
            });
        });
    }

    public static void addItemColorsRegistration(Consumer<ClientHelper.ItemColorEvent> eventListener) {
        Moonlight.assertInitPhase();

        MoonlightFabricClient.addClientTask(() -> {
            eventListener.accept(new ClientHelper.ItemColorEvent() {
                @Override
                public void register(ItemColor color, ItemLike... items) {
                    ColorProviderRegistry.ITEM.register(color, items);
                }

                @Override
                public int getColor(ItemStack stack, int tint) {
                    var c = ColorProviderRegistry.ITEM.get(stack.getItem());
                    return c == null ? -1 : c.getColor(stack, tint);
                }
            });
        });
    }

    public static void addClientReloadListener(Supplier<PreparableReloadListener> listener, ResourceLocation name) {
        ResourceManagerHelper.get(PackType.CLIENT_RESOURCES).registerReloadListener(
                new ReloadWrapper(listener, name));
    }

    private record ReloadWrapper(Supplier<PreparableReloadListener> inner,
                                 ResourceLocation getFabricId) implements IdentifiableResourceReloadListener, PreparableReloadListener {
        private ReloadWrapper(Supplier<PreparableReloadListener> inner,
                              ResourceLocation getFabricId) {
            this.inner = Suppliers.memoize(inner::get);
            this.getFabricId = getFabricId;
        }

        @Override
        public CompletableFuture<Void> reload(PreparationBarrier preparationBarrier, ResourceManager resourceManager,
                                              ProfilerFiller preparationsProfiler, ProfilerFiller reloadProfiler,
                                              Executor backgroundExecutor, Executor gameExecutor) {
            return inner.get().reload(preparationBarrier, resourceManager, preparationsProfiler, reloadProfiler, backgroundExecutor, gameExecutor);
        }
    }

    public static final Map<ItemLike, IItemDecoratorRenderer> ITEM_DECORATORS = new IdentityHashMap<>();

    public static void addItemDecoratorsRegistration(Consumer<ClientHelper.ItemDecoratorEvent> eventListener) {
        Moonlight.assertInitPhase();

        MoonlightFabricClient.addClientTask(() -> {
            eventListener.accept(ITEM_DECORATORS::put);
        });
    }


    public static void addModelLayerRegistration(Consumer<ClientHelper.ModelLayerEvent> eventListener) {
        Moonlight.assertInitPhase();

        MoonlightFabricClient.addClientTask(() -> {
            eventListener.accept((a, b) -> EntityModelLayerRegistry.registerModelLayer(a, b::get));
        });
    }

    public static void addSpecialModelRegistration(Consumer<ClientHelper.SpecialModelEvent> eventListener) {
        Moonlight.assertInitPhase();
        ModelLoadingPlugin.register(pluginContext -> {
            eventListener.accept(new ClientHelper.SpecialModelEvent() {
                @Override
                public void register(ModelResourceLocation modelLocation) {
                    pluginContext.addModels(modelLocation.id());
                }

                @Override
                public void register(ResourceLocation id) {
                    pluginContext.addModels(id);
                }
            });
        });
    }

    public static void addTooltipComponentRegistration(Consumer<ClientHelper.TooltipComponentEvent> eventListener) {
        Moonlight.assertInitPhase();

        MoonlightFabricClient.addClientTask(() -> {
            eventListener.accept(ClientHelperImpl::tooltipReg);
        });
    }

    private static <T extends TooltipComponent> void tooltipReg(Class<T> tClass, Function<? super T, ? extends ClientTooltipComponent> factory) {
        TooltipComponentCallback.EVENT.register(data -> tClass.isAssignableFrom(data.getClass()) ? factory.apply((T) data) : null);
    }


    public static void addModelLoaderRegistration(Consumer<ClientHelper.ModelLoaderEvent> eventListener) {
        Moonlight.assertInitPhase();

        MoonlightFabricClient.addClientTask(() -> {
            eventListener.accept(MLFabricModelLoaderRegistry::registerLoader);
        });
    }

    public static void addKeyBindRegistration(Consumer<ClientHelper.KeyBindEvent> eventListener) {
        Moonlight.assertInitPhase();

        MoonlightFabricClient.addClientTask(() -> {
            eventListener.accept(KeyBindingHelper::registerKeyBinding);
        });
    }


    public static int getPixelRGBA(TextureAtlasSprite sprite, int frameIndex, int x, int y) {
        return ((ITextureAtlasSpriteExtension) sprite).getPixelRGBA(frameIndex, x, y);
    }

    public static BakedModel getModel(ModelManager modelManager, ModelResourceLocation modelLocation) {
        return modelManager.getModel(modelLocation.id());
    }


    public static Path getModIcon(String modId) {
        var container = FabricLoader.getInstance().getModContainer(modId).orElseThrow();
        return container.getMetadata().getIconPath(512).flatMap(container::findPath).orElse(null);
    }

    public static Screen getModConfigScreen(String modId, Screen parent) {
        // Mod Menu is optional: only touch its classes when it is loaded
        if (PlatHelper.isModLoaded("modmenu")) {
            return ModMenuCompat.getModConfigScreen(modId, parent);
        }
        return null;
    }

    public static boolean hasModConfigScreen(String modId) {
        return PlatHelper.isModLoaded("modmenu") && ModMenuCompat.hasModConfigScreen(modId);
    }

    @Nullable
    public static Screen getNativeForeignConfigScreen(String modId, Screen parent, @Nullable ResourceLocation background) {
        return null;
    }

    public static boolean hasNativeForeignConfig(String modId) {
        return false;
    }

    public static boolean hasOnlyGenericConfigScreen(String modId) {
        return false;
    }

    public static BlockModel parseBlockModel(JsonElement json) {
        return BlockModel.fromString(json.toString()); //sub optimal... too bad
    }

    public static void addClientSetup(Runnable clientSetup) {
        Moonlight.assertInitPhase();

        MoonlightFabricClient.addClientTaskLate(clientSetup);
    }


    public static void addClientSetupAsync(Runnable clientSetup) {
        addClientSetup(clientSetup);
    }

    public static void addClientLoginCallback(Runnable callback) {
        Moonlight.assertInitPhase();

        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> callback.run());
    }


    public static void registerFluidRenderType(Fluid fluid, RenderType type) {
        BlockRenderLayerMap.INSTANCE.putFluid(fluid, type);
    }

    public static void registerOptionalTexturePack(ResourceLocation folderName, Component displayName, boolean defaultEnabled) {
        Moonlight.assertInitPhase();
        if (!PlatHelper.isDev()) {
            FabricLoader.getInstance().getModContainer(folderName.getNamespace()).ifPresent(c -> {
                ResourceManagerHelper.registerBuiltinResourcePack(folderName, c, displayName,
                        defaultEnabled ? ResourcePackActivationType.DEFAULT_ENABLED : ResourcePackActivationType.NORMAL);
            });
        }
    }

    public static void addShaderRegistration(Consumer<ClientHelper.ShaderEvent> eventListener) {
        Moonlight.assertInitPhase();
        CoreShaderRegistrationCallback.EVENT.register(ev -> {
            eventListener.accept((id, vertexFormat, setter) -> {
                try {
                    ev.register(id, vertexFormat, setter);
                } catch (IOException e) {
                    throw new RuntimeException("Failed to register shader: " + id, e);
                }
            });
        });
    }

    public static final Map<Item, ItemRenderExtension> ARMOR_MODEL_EXTENSIONS = new IdentityHashMap<>();

    private static boolean overridesArmorModel(ItemRenderExtension extension) {
        try {
            return extension.getClass().getMethod("getHumanoidArmorModel", LivingEntity.class, ItemStack.class,
                    EquipmentSlot.class, HumanoidModel.class).getDeclaringClass() != ItemRenderExtension.class;
        } catch (NoSuchMethodException e) {
            return false;
        }
    }

    public static void addItemRenderersRegistration(Consumer<ClientHelper.ItemRendererEvent> eventListener) {
        MoonlightFabricClient.addClientTask(() -> {
            eventListener.accept((item, renderer) -> {
                var rend = renderer.getItemRenderer();
                if (rend instanceof BuiltinItemRendererRegistry.DynamicItemRenderer br) {
                    BuiltinItemRendererRegistry.INSTANCE.register(item, br);
                }
                if ((item.asItem() instanceof ArmorItem) && overridesArmorModel(renderer)) {
                //Moonlight.LOGGER.info("custom armor model for {}", item.asItem());
                    ARMOR_MODEL_EXTENSIONS.put(item.asItem(), renderer);
                }
            });
        });
    }

    public static void addMenuScreensRegistration(Consumer<ClientHelper.MenuScreenEvent> eventListener) {
        MoonlightFabricClient.addClientTask(() -> {
            eventListener.accept(MenuScreens::register);
        });
    }

}
