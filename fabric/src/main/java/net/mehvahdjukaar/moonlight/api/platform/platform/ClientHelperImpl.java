package net.mehvahdjukaar.moonlight.api.platform.platform;

import net.mehvahdjukaar.moonlight.core.misc.IExtendedItem;
import net.mehvahdjukaar.moonlight.api.client.ExtraEntityRenderDataKey;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.world.entity.Entity;
import com.google.common.base.Suppliers;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.model.loading.v1.CustomUnbakedBlockStateModel;
import net.fabricmc.fabric.api.client.model.loading.v1.ExtraModelKey;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;
import net.fabricmc.fabric.api.client.model.loading.v1.SimpleUnbakedExtraModel;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.particle.v1.ParticleProviderRegistry;
import net.fabricmc.fabric.api.client.render.fluid.v1.FluidRenderHandler;
import net.fabricmc.fabric.api.client.render.fluid.v1.FluidRenderingRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.*;
import net.fabricmc.fabric.api.resource.IdentifiableResourceReloadListener;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.fabricmc.fabric.api.resource.ResourcePackActivationType;
import net.fabricmc.loader.api.FabricLoader;
import net.mehvahdjukaar.moonlight.api.client.gui.IItemDecoratorRenderer;
import net.mehvahdjukaar.moonlight.api.client.model.platform.CustomUnbakedModelWrapper;
import net.mehvahdjukaar.moonlight.api.integration.mod_menu.ModMenuCompat;
import net.mehvahdjukaar.moonlight.api.platform.ClientHelper;
import net.mehvahdjukaar.moonlight.api.platform.PlatHelper;
import net.mehvahdjukaar.moonlight.core.Moonlight;
import net.mehvahdjukaar.moonlight.core.mixins.platform.RenderPipelinesAccessor;
import net.mehvahdjukaar.moonlight.platform.MoonlightFabricClient;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.client.particle.ParticleGroup;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.color.block.BlockTintSource;
import net.minecraft.client.color.item.ItemTintSources;
import net.minecraft.client.gui.render.pip.PictureInPictureRenderer;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.FluidRenderer;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;
import com.mojang.serialization.MapCodec;
import net.minecraft.client.renderer.item.ItemModels;
import net.minecraft.client.renderer.item.properties.conditional.ConditionalItemModelProperties;
import net.minecraft.client.renderer.item.properties.conditional.ConditionalItemModelProperty;
import net.minecraft.client.renderer.item.properties.numeric.RangeSelectItemModelProperties;
import net.minecraft.client.renderer.item.properties.numeric.RangeSelectItemModelProperty;
import net.minecraft.client.renderer.item.properties.select.SelectItemModelProperties;
import net.minecraft.client.renderer.item.properties.select.SelectItemModelProperty;
import net.minecraft.client.renderer.special.SpecialModelRenderers;
import net.minecraft.client.renderer.state.gui.pip.PictureInPictureRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.PreparableReloadListener;
import net.minecraft.util.RandomSource;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluid;
import org.jetbrains.annotations.Nullable;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;

public class ClientHelperImpl {

    public static void addParticleRegistration(Consumer<ClientHelper.ParticleEvent> eventListener) {
        Moonlight.assertInitPhase();
        MoonlightFabricClient.addClientTask(() -> {
            eventListener.accept(ClientHelperImpl::registerParticle);
        });
    }

    private static <P extends ParticleType<T>, T extends ParticleOptions> void registerParticle(P type, ClientHelper.ParticleFactory<T> registration) {
        ParticleProviderRegistry.getInstance().register(type, registration::create);
    }

    public static void addEntityRenderersRegistration(Consumer<ClientHelper.EntityRendererEvent> eventListener) {
        Moonlight.assertInitPhase();

        MoonlightFabricClient.addClientTask(() -> {
            eventListener.accept(EntityRendererRegistry::register);
        });
    }

    public static void addEntityLayersRegistration(ClientHelper.EntityLayerEvent listener) {
        Moonlight.assertInitPhase();

        LivingEntityRenderLayerRegistrationCallback.EVENT.register((type, renderer, helper, context) ->
                listener.onRendererCreated(type, renderer, helper::register, context));
    }

    private static final List<RenderDataEntry<?, ?, ?>> RENDER_DATA_EXTRACTORS = new ArrayList<>();

    public static void addEntityRenderDataRegistration(Consumer<ClientHelper.EntityRenderDataEvent> eventListener) {
        Moonlight.assertInitPhase();
        MoonlightFabricClient.addClientTask(() -> eventListener.accept(new ClientHelper.EntityRenderDataEvent() {
            @Override
            public <E extends Entity, S extends EntityRenderState, T> void register(
                    Class<E> entityClass, Class<S> stateClass, ExtraEntityRenderDataKey<T> key, ExtraEntityRenderDataKey.Extractor<E, S, T> extractor) {
                RENDER_DATA_EXTRACTORS.add(new RenderDataEntry<>(entityClass, stateClass, key, extractor));
            }
        }));
    }

    public static void extractRenderData(Entity entity, EntityRenderState state, float partialTicks) {
        for (var entry : RENDER_DATA_EXTRACTORS) {
            entry.extract(entity, state, partialTicks);
        }
    }

    private record RenderDataEntry<E extends Entity, S extends EntityRenderState,T>(
            Class<E> entityClass, Class<S> stateClass, ExtraEntityRenderDataKey<T> key, ExtraEntityRenderDataKey.Extractor<E, S, T> extractor) {

        private void extract(Entity entity, EntityRenderState state, float partialTicks) {
            if (entityClass.isInstance(entity) && stateClass.isInstance(state)) {
                key.set(state, extractor.extract(entityClass.cast(entity), stateClass.cast(state), partialTicks));
            }
        }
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
                public void register(List<BlockTintSource> tintSources, Block... blocks) {
                    BlockColorRegistry.register(tintSources, blocks);
                }

                @Override
                public int getColor(BlockState block, BlockAndTintGetter level, BlockPos pos, int tint) {
                    var source = Minecraft.getInstance().getBlockColors().getTintSource(block, tint);
                    return source == null ? -1 : source.colorInWorld(block, level, pos);
                }
            });
        });
    }

    public static void addItemTintSourceRegistration(Consumer<ClientHelper.ItemTintSourceEvent> eventListener) {
        Moonlight.assertInitPhase();

        MoonlightFabricClient.addClientTask(() -> eventListener.accept(ItemTintSources.ID_MAPPER::put));
    }

    public static void addItemModelRegistration(Consumer<ClientHelper.ItemModelEvent> eventListener) {
        Moonlight.assertInitPhase();
        MoonlightFabricClient.addClientTask(() -> eventListener.accept(ItemModels.ID_MAPPER::put));
    }

    public static void addItemModelPropertyRegistration(Consumer<ClientHelper.ItemModelPropertyEvent> eventListener) {
        Moonlight.assertInitPhase();

        MoonlightFabricClient.addClientTask(() -> eventListener.accept(new ClientHelper.ItemModelPropertyEvent() {
            @Override
            public void registerConditional(Identifier id, MapCodec<? extends ConditionalItemModelProperty> codec) {
                ConditionalItemModelProperties.ID_MAPPER.put(id, codec);
            }

            @Override
            public void registerSelect(Identifier id, SelectItemModelProperty.Type<?, ?> type) {
                SelectItemModelProperties.ID_MAPPER.put(id, type);
            }

            @Override
            public void registerRangeSelect(Identifier id, MapCodec<? extends RangeSelectItemModelProperty> codec) {
                RangeSelectItemModelProperties.ID_MAPPER.put(id, codec);
            }
        }));
    }

    public static void addClientReloadListener(Supplier<PreparableReloadListener> listener, Identifier name) {
        ResourceManagerHelper.get(PackType.CLIENT_RESOURCES).registerReloadListener(
                new ReloadWrapper(listener, name));
    }

    private record ReloadWrapper(Supplier<PreparableReloadListener> inner,
                                 Identifier getFabricId) implements IdentifiableResourceReloadListener, PreparableReloadListener {
        private ReloadWrapper(Supplier<PreparableReloadListener> inner,
                              Identifier getFabricId) {
            this.inner = Suppliers.memoize(inner::get);
            this.getFabricId = getFabricId;
        }

        @Override
        public CompletableFuture<Void> reload(SharedState currentReload, Executor taskExecutor,
                                              PreparationBarrier preparationBarrier, Executor reloadExecutor) {
            return inner.get().reload(currentReload, taskExecutor, preparationBarrier, reloadExecutor);
        }
    }

    public static final Map<ItemLike, IItemDecoratorRenderer> ITEM_DECORATORS = new IdentityHashMap<>();

    public static void addItemRenderersRegistration(Consumer<ClientHelper.ItemRendererEvent> eventListener) {
        Moonlight.assertInitPhase();
        MoonlightFabricClient.addClientTask(() -> {
            eventListener.accept((item, ext) -> ((IExtendedItem) item.asItem()).moonlight$setRenderExtension(ext));
        });
    }

    public static void addItemDecoratorsRegistration(Consumer<ClientHelper.ItemDecoratorEvent> eventListener) {
        Moonlight.assertInitPhase();

        MoonlightFabricClient.addClientTask(() -> {
            eventListener.accept(ITEM_DECORATORS::put);
        });
    }


    public static void addModelLayerRegistration(Consumer<ClientHelper.ModelLayerEvent> eventListener) {
        Moonlight.assertInitPhase();

        MoonlightFabricClient.addClientTask(() -> {
            eventListener.accept((a, b) -> ModelLayerRegistry.registerModelLayer(a, b::get));
        });
    }

    public static void addTooltipComponentRegistration(Consumer<ClientHelper.TooltipComponentEvent> eventListener) {
        Moonlight.assertInitPhase();

        MoonlightFabricClient.addClientTask(() -> {
            eventListener.accept(ClientHelperImpl::tooltipReg);
        });
    }

    private static <T extends TooltipComponent> void tooltipReg(Class<T> tClass, Function<? super T, ? extends ClientTooltipComponent> factory) {
        ClientTooltipComponentCallback.EVENT.register(data -> tClass.isAssignableFrom(data.getClass()) ? factory.apply((T) data) : null);
    }


    public static void addFluidModelRegistration(Consumer<ClientHelper.FluidModelEvent> eventListener) {
        Moonlight.assertInitPhase();

        MoonlightFabricClient.addClientTask(() -> {
            eventListener.accept((model, renderer, fluids) -> {
                for (Fluid f : fluids) {
                    if (renderer == null) FluidRenderingRegistry.register(f, model);
                    else FluidRenderingRegistry.register(f, model, wrapFluidRenderer(renderer));
                }
            });
        });
    }

    private static FluidRenderHandler wrapFluidRenderer(ClientHelper.CustomFluidRenderer renderer) {
        return new FluidRenderHandler() {
            @Override
            public void renderFluid(FluidRenderer fluidRenderer, BlockPos pos, BlockAndTintGetter level,
                                    FluidRenderer.Output output, BlockState blockState, FluidState fluidState) {
                if (!renderer.render(fluidRenderer, fluidState, level, pos, output, blockState)) {
                    FluidRenderHandler.super.renderFluid(fluidRenderer, pos, level, output, blockState, fluidState);
                }
            }
        };
    }

    public static void addBlockModelRegistration(Consumer<ClientHelper.BlockModelEvent> eventListener) {
        Moonlight.assertInitPhase();

        MoonlightFabricClient.addClientTask(() -> {
            eventListener.accept((id, codec) ->
                    CustomUnbakedBlockStateModel.register(id, CustomUnbakedModelWrapper.wrap(codec)));
        });
    }

    private static final Map<Identifier, ExtraModelKey<BlockStateModel>> STANDALONE_KEYS = new ConcurrentHashMap<>();

    public static void addStandaloneModelRegistration(Consumer<ClientHelper.StandaloneModelEvent> eventListener) {
        Moonlight.assertInitPhase();

        ModelLoadingPlugin.register(pluginContext -> {
            eventListener.accept(id -> pluginContext.addModel(standaloneKey(id),
                    SimpleUnbakedExtraModel.blockStateModel(id)));
        });
    }

    public static @Nullable BlockStateModel getStandaloneModel(Identifier modelId) {
        ExtraModelKey<BlockStateModel> key = STANDALONE_KEYS.get(modelId);
        if (key == null) return null;
        return Minecraft.getInstance().getModelManager().getModel(key);
    }

    private static ExtraModelKey<BlockStateModel> standaloneKey(Identifier id) {
        return STANDALONE_KEYS.computeIfAbsent(id, i -> ExtraModelKey.create(i::toString));
    }

    // fabric has no level aware collectParts, this is only the fallback for plain quad access
    public static void collectModelParts(BlockStateModel model, @Nullable BlockAndTintGetter level,
                                         @Nullable BlockPos pos, @Nullable BlockState state,
                                         RandomSource random, List<BlockStateModelPart> parts) {
        model.collectParts(random, parts);
    }

    public static void addKeyBindRegistration(Consumer<ClientHelper.KeyBindEvent> eventListener) {
        Moonlight.assertInitPhase();

        MoonlightFabricClient.addClientTask(() -> {
            eventListener.accept(KeyMappingHelper::registerKeyMapping);
        });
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
    public static Screen getNativeForeignConfigScreen(String modId, Screen parent, @Nullable Identifier background) {
        return null;
    }

    public static boolean hasNativeForeignConfig(String modId) {
        return false;
    }

    public static boolean hasOnlyGenericConfigScreen(String modId) {
        return false;
    }

    public static @Nullable RecipeHolder<?> getSyncedRecipe(ResourceKey<Recipe<?>> key) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) return null;
        return level.recipeAccess().getSynchronizedRecipes().get(key);
    }

    public static <I extends RecipeInput, T extends Recipe<I>> Collection<RecipeHolder<T>> getSyncedRecipes(RecipeType<T> type) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) return List.of();
        return level.recipeAccess().getSynchronizedRecipes().getAllOfType(type);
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


    public static void registerOptionalTexturePack(Identifier folderName, Component displayName, boolean defaultEnabled) {
        Moonlight.assertInitPhase();
        if (!PlatHelper.isDev()) {
            FabricLoader.getInstance().getModContainer(folderName.getNamespace()).ifPresent(c -> {
                ResourceManagerHelper.registerBuiltinResourcePack(folderName, c, displayName,
                        defaultEnabled ? ResourcePackActivationType.DEFAULT_ENABLED : ResourcePackActivationType.NORMAL);
            });
        }
    }

    public static void addRenderPipelineRegistration(Consumer<ClientHelper.RenderPipelineEvent> eventListener) {
        Moonlight.assertInitPhase();
        //no fabric event for this. registering just precompiles the pipeline on reload
        MoonlightFabricClient.addClientTask(() -> eventListener.accept(pipeline ->
                RenderPipelinesAccessor.getPIPELINES_BY_LOCATION().putIfAbsent(pipeline.getLocation(), pipeline)));
    }

    public static final Map<ParticleRenderType, Function<ParticleEngine, ParticleGroup<?>>> PARTICLE_GROUPS = new IdentityHashMap<>();
    public static final List<ParticleRenderType> PARTICLE_GROUPS_ORDER = new ArrayList<>();

    public static void addParticleGroupRegistration(Consumer<ClientHelper.ParticleGroupEvent> eventListener) {
        Moonlight.assertInitPhase();
        //no fabric event for this. great
        MoonlightFabricClient.addClientTask(() -> eventListener.accept((type, factory) -> {
            if (PARTICLE_GROUPS.putIfAbsent(type, factory) != null) {
                throw new IllegalArgumentException("Particle group already registered for " + type.name());
            }
            PARTICLE_GROUPS_ORDER.add(type);
        }));
    }

    public static void addPictureInPictureRendererRegistration(Consumer<ClientHelper.PictureInPictureEvent> eventListener) {
        Moonlight.assertInitPhase();
        //fabric keys the renderer off getRenderStateClass, the class here is redundant
        MoonlightFabricClient.addClientTask(() -> eventListener.accept(new ClientHelper.PictureInPictureEvent() {
            @Override
            public <T extends PictureInPictureRenderState> void register(
                    Class<T> stateClass, Function<MultiBufferSource.BufferSource, PictureInPictureRenderer<T>> factory) {
                PictureInPictureRendererRegistry.register(context -> factory.apply(context.bufferSource()));
            }
        }));
    }

    public static void addSpecialModelRegistration(Consumer<ClientHelper.SpecialModelEvent> eventListener) {
        MoonlightFabricClient.addClientTask(() -> eventListener.accept(SpecialModelRenderers.ID_MAPPER::put));
    }

    public static void addMenuScreensRegistration(Consumer<ClientHelper.MenuScreenEvent> eventListener) {
        MoonlightFabricClient.addClientTask(() -> {
            eventListener.accept(MenuScreens::register);
        });
    }

}
