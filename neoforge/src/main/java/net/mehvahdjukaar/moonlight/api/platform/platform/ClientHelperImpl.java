package net.mehvahdjukaar.moonlight.api.platform.platform;

import net.mehvahdjukaar.moonlight.core.misc.IExtendedItem;
import net.mehvahdjukaar.moonlight.api.client.ExtraEntityRenderDataKey;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.world.entity.Entity;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;
import net.neoforged.neoforge.client.renderstate.RegisterRenderStateModifiersEvent;
import net.mehvahdjukaar.moonlight.api.client.model.platform.CustomUnbakedModelWrapper;
import net.mehvahdjukaar.moonlight.api.platform.ClientHelper;
import net.mehvahdjukaar.moonlight.api.platform.RegHelper;
import net.mehvahdjukaar.moonlight.api.platform.configs.platform.NeoforgeConfigBridge;
import net.mehvahdjukaar.moonlight.core.Moonlight;
import net.mehvahdjukaar.moonlight.platform.MoonlightForgeClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.color.block.BlockTintSource;
import net.minecraft.client.gui.render.pip.PictureInPictureRenderer;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.FluidModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.state.gui.pip.PictureInPictureRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.packs.*;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.resources.PreparableReloadListener;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.ModList;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.IItemDecorator;
import net.neoforged.neoforge.client.event.*;
import net.minecraft.client.renderer.item.properties.conditional.ConditionalItemModelProperty;
import net.minecraft.client.renderer.item.properties.numeric.RangeSelectItemModelProperty;
import net.minecraft.client.renderer.item.properties.select.SelectItemModelProperty;
import com.mojang.serialization.MapCodec;
import com.google.common.base.Suppliers;
import net.neoforged.bus.api.IEventBus;
import java.util.HashMap;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.client.model.standalone.SimpleUnbakedStandaloneModel;
import net.neoforged.neoforge.client.model.standalone.StandaloneModelKey;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.data.loading.DatagenModLoader;
import org.jetbrains.annotations.Nullable;

import java.nio.file.Path;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;

import static net.mehvahdjukaar.moonlight.platform.MoonlightForge.getCurrentBus;

public class ClientHelperImpl {

    public static void addParticleRegistration(Consumer<ClientHelper.ParticleEvent> eventListener) {
        Moonlight.assertInitPhase();

        Consumer<RegisterParticleProvidersEvent> eventConsumer = event -> {
            eventListener.accept(new ParticleEventImpl(event));
        };
        getCurrentBus().addListener(eventConsumer);
    }

    private record ParticleEventImpl(RegisterParticleProvidersEvent event) implements ClientHelper.ParticleEvent {

        @Override
        public <P extends ParticleType<T>, T extends ParticleOptions> void register(P type, ClientHelper.ParticleFactory<T> provider) {
            this.event.registerSpriteSet(type, provider::create);

        }
    }

    public static void addEntityRenderersRegistration(Consumer<ClientHelper.EntityRendererEvent> eventListener) {
        Moonlight.assertInitPhase();

        Consumer<EntityRenderersEvent.RegisterRenderers> eventConsumer = event ->
                eventListener.accept(event::registerEntityRenderer);
        getCurrentBus().addListener(eventConsumer);
    }

    @SuppressWarnings("unchecked")
    public static void addEntityLayersRegistration(ClientHelper.EntityLayerEvent listener) {
        Moonlight.assertInitPhase();

        Consumer<EntityRenderersEvent.AddLayers> eventConsumer = event -> {
            var context = event.getContext();
            for (var skin : event.getSkins()) {
                if (event.getPlayerRenderer(skin) instanceof LivingEntityRenderer<?, ?, ?> le) {
                    listener.onRendererCreated(EntityType.PLAYER, le, new LayerAdderImpl(le), context);
                }
            }
            for (var type : event.getEntityTypes()) {
                if (event.getRenderer(type) instanceof LivingEntityRenderer<?, ?, ?> le) {
                    listener.onRendererCreated((EntityType<? extends LivingEntity>) type, le, new LayerAdderImpl(le), context);
                }
            }
        };
        getCurrentBus().addListener(eventConsumer);
    }

    private record LayerAdderImpl(
            LivingEntityRenderer<?, ?, ?> renderer) implements ClientHelper.EntityLayerEvent.LayerAdder {
        @SuppressWarnings({"unchecked", "rawtypes"})
        @Override
        public <S extends LivingEntityRenderState> void add(RenderLayer<S, ? extends EntityModel<S>> layer) {
            ((LivingEntityRenderer) renderer).addLayer(layer);
        }
    }

    public static void addEntityRenderDataRegistration(Consumer<ClientHelper.EntityRenderDataEvent> eventListener) {
        Moonlight.assertInitPhase();

        Consumer<RegisterRenderStateModifiersEvent> eventConsumer = event ->
                eventListener.accept(new ClientHelper.EntityRenderDataEvent() {
                    @Override
                    public <E extends Entity, S extends EntityRenderState, T> void register(
                            Class<E> entityClass, Class<S> stateClass, ExtraEntityRenderDataKey<T> key,
                            ExtraEntityRenderDataKey.Extractor<E, S, T> extractor) {

                        event.registerEntityModifier(ANY_ENTITY_RENDERER, (entity, state) -> {
                            if (entityClass.isInstance(entity) && stateClass.isInstance(state)) {
                                key.set(state, extractor.extract(entityClass.cast(entity), stateClass.cast(state), state.partialTick));
                            }
                        });
                    }
                });
        getCurrentBus().addListener(eventConsumer);
    }

    @SuppressWarnings("unchecked")
    private static final Class<EntityRenderer<Entity, EntityRenderState>> ANY_ENTITY_RENDERER =
            (Class<EntityRenderer<Entity, EntityRenderState>>) (Class<?>) EntityRenderer.class;

    public static void addBlockEntityRenderersRegistration(Consumer<ClientHelper.BlockEntityRendererEvent> eventListener) {
        Moonlight.assertInitPhase();

        Consumer<EntityRenderersEvent.RegisterRenderers> eventConsumer = event ->
                eventListener.accept(event::registerBlockEntityRenderer);
        getCurrentBus().addListener(eventConsumer);
    }

    public static void addBlockColorsRegistration(Consumer<ClientHelper.BlockColorEvent> eventListener) {
        Moonlight.assertInitPhase();

        Consumer<RegisterColorHandlersEvent.BlockTintSources> eventConsumer = event -> {
            eventListener.accept(new ClientHelper.BlockColorEvent() {
                @Override
                public void register(List<BlockTintSource> tintSources, Block... blocks) {
                    event.register(tintSources, blocks);
                }

                @Override
                public int getColor(BlockState block, BlockAndTintGetter level, BlockPos pos, int tint) {
                    var source = event.getBlockColors().getTintSource(block, tint);
                    return source == null ? -1 : source.colorInWorld(block, level, pos);
                }

            });
        };
        getCurrentBus().addListener(eventConsumer);
    }

    public static void addItemTintSourceRegistration(Consumer<ClientHelper.ItemTintSourceEvent> eventListener) {
        Moonlight.assertInitPhase();

        Consumer<RegisterColorHandlersEvent.ItemTintSources> eventConsumer = event ->
                eventListener.accept(event::register);
        getCurrentBus().addListener(eventConsumer);
    }

    public static void addItemModelRegistration(Consumer<ClientHelper.ItemModelEvent> eventListener) {
        Moonlight.assertInitPhase();

        Consumer<RegisterItemModelsEvent> eventConsumer = event -> eventListener.accept(event::register);
        getCurrentBus().addListener(eventConsumer);
    }

    //neo splits these in 3 events that fire back to back
    public static void addItemModelPropertyRegistration(Consumer<ClientHelper.ItemModelPropertyEvent> eventListener) {
        Moonlight.assertInitPhase();

        Map<Identifier, MapCodec<? extends ConditionalItemModelProperty>> conditionals = new HashMap<>();
        Map<Identifier, SelectItemModelProperty.Type<?, ?>> selects = new HashMap<>();
        Map<Identifier, MapCodec<? extends RangeSelectItemModelProperty>> ranges = new HashMap<>();
        Supplier<Boolean> collect = Suppliers.memoize(() -> {
            eventListener.accept(new ClientHelper.ItemModelPropertyEvent() {
                @Override
                public void registerConditional(Identifier id, MapCodec<? extends ConditionalItemModelProperty> codec) {
                    conditionals.put(id, codec);
                }

                @Override
                public void registerSelect(Identifier id, SelectItemModelProperty.Type<?, ?> type) {
                    selects.put(id, type);
                }

                @Override
                public void registerRangeSelect(Identifier id, MapCodec<? extends RangeSelectItemModelProperty> codec) {
                    ranges.put(id, codec);
                }
            });
            return true;
        });
        IEventBus bus = getCurrentBus();
        bus.addListener((RegisterConditionalItemModelPropertyEvent e) -> {
            collect.get();
            conditionals.forEach(e::register);
        });
        bus.addListener((RegisterSelectItemModelPropertyEvent e) -> {
            collect.get();

            selects.forEach(e::register);
        });
        bus.addListener((RegisterRangeSelectItemModelPropertyEvent e) -> {
            collect.get();
            ranges.forEach(e::register);
        });
    }

    @SuppressWarnings("ConstantConditions")
    public static void addClientReloadListener(Supplier<PreparableReloadListener> listener, Identifier location) {
        Moonlight.assertInitPhase();

        Consumer<AddClientReloadListenersEvent> eventConsumer = event -> event.addListener(location, listener.get());
        getCurrentBus().addListener(eventConsumer);
    }

    public static void addModelLayerRegistration(Consumer<ClientHelper.ModelLayerEvent> eventListener) {
        Moonlight.assertInitPhase();

        Consumer<EntityRenderersEvent.RegisterLayerDefinitions> eventConsumer = event -> {
            eventListener.accept(event::registerLayerDefinition);
        };
        getCurrentBus().addListener(eventConsumer);
    }

    public static void addTooltipComponentRegistration(Consumer<ClientHelper.TooltipComponentEvent> eventListener) {
        Moonlight.assertInitPhase();

        Consumer<RegisterClientTooltipComponentFactoriesEvent> eventConsumer = event -> {
            eventListener.accept(event::register);
        };
        getCurrentBus().addListener(eventConsumer);
    }

    public static void addFluidModelRegistration(Consumer<ClientHelper.FluidModelEvent> eventListener) {
        Moonlight.assertInitPhase();

        Consumer<RegisterFluidModelsEvent> eventConsumer = event -> {
            eventListener.accept((model, renderer, fluids) -> {
                if (renderer != null) {
                    model = new FluidModel.Unbaked(model.stillMaterial(), model.flowingMaterial(),
                            model.overlayMaterial(), model.fluidTintSource(), renderer::render);
                }
                for (Fluid f : fluids) {
                    event.register(model, f);
                }
            });
        };
        getCurrentBus().addListener(eventConsumer);
    }

    public static void addBlockModelRegistration(Consumer<ClientHelper.BlockModelEvent> eventListener) {
        Moonlight.assertInitPhase();

        Consumer<RegisterBlockStateModels> eventConsumer = event -> {
            eventListener.accept((id, codec) -> event.registerModel(id, CustomUnbakedModelWrapper.wrap(codec)));
        };
        getCurrentBus().addListener(eventConsumer);
    }

    private static final Map<Identifier, StandaloneModelKey<BlockStateModel>> STANDALONE_KEYS = new ConcurrentHashMap<>();

    public static void addStandaloneModelRegistration(Consumer<ClientHelper.StandaloneModelEvent> eventListener) {
        Moonlight.assertInitPhase();

        Consumer<ModelEvent.RegisterStandalone> eventConsumer = event -> {
            eventListener.accept(id -> event.register(standaloneKey(id),
                    SimpleUnbakedStandaloneModel.blockStateModel(id)));
        };
        getCurrentBus().addListener(eventConsumer);
    }

    public static @Nullable BlockStateModel getStandaloneModel(Identifier modelId) {
        StandaloneModelKey<BlockStateModel> key = STANDALONE_KEYS.get(modelId);
        return key == null ? null : Minecraft.getInstance().getModelManager().getStandaloneModel(key);
    }

    private static StandaloneModelKey<BlockStateModel> standaloneKey(Identifier id) {
        return STANDALONE_KEYS.computeIfAbsent(id, i -> new StandaloneModelKey<>(i::toString));
    }

    public static void collectModelParts(BlockStateModel model, @Nullable BlockAndTintGetter level,
                                         @Nullable BlockPos pos, @Nullable BlockState state,
                                         RandomSource random, List<BlockStateModelPart> parts) {
        if (level == null || pos == null || state == null) model.collectParts(random, parts);
        else model.collectParts(level, pos, state, random, parts);
    }

    public static void addItemRenderersRegistration(Consumer<ClientHelper.ItemRendererEvent> eventListener) {
        Moonlight.assertInitPhase();
        Consumer<RegisterClientExtensionsEvent> eventConsumer = event ->
                eventListener.accept((item, ext) -> ((IExtendedItem) item.asItem()).moonlight$setRenderExtension(ext));
        getCurrentBus().addListener(eventConsumer);
    }

    public static void addItemDecoratorsRegistration(Consumer<ClientHelper.ItemDecoratorEvent> eventListener) {
        Moonlight.assertInitPhase();

        Consumer<RegisterItemDecorationsEvent> eventConsumer = event -> {
            eventListener.accept((i, l) -> {
                IItemDecorator deco = l::render;
                event.register(i, deco);
            });
        };
        getCurrentBus().addListener(eventConsumer);
    }

    public static void addKeyBindRegistration(Consumer<ClientHelper.KeyBindEvent> eventListener) {
        Moonlight.assertInitPhase();

        Consumer<RegisterKeyMappingsEvent> eventConsumer = event -> {
            eventListener.accept(event::register);
        };
        getCurrentBus().addListener(eventConsumer);
    }


    @Nullable
    public static Path getModIcon(String modId) {
        return PlatHelperImpl.getModIcon(modId);
    }

    @Nullable
    public static Screen getModConfigScreen(String modId, Screen parent) {
        return ModList.get().getModContainerById(modId)
                .flatMap(container -> container.getCustomExtension(IConfigScreenFactory.class)
                        .map(factory -> createScreenSafe(factory, container, parent)))
                .orElse(null);
    }

    @Nullable
    private static Screen createScreenSafe(IConfigScreenFactory factory, ModContainer container, Screen parent) {
        try {
            return factory.createScreen(container, parent);
        } catch (LinkageError e) {
            Moonlight.LOGGER.error("Failed to create config screen for mod {}", container.getModId(), e);
            return null;
        }
    }

    public static boolean hasModConfigScreen(String modId) {
        return ModList.get().getModContainerById(modId)
                .map(container -> container.getCustomExtension(IConfigScreenFactory.class).isPresent())
                .orElse(false);
    }

    @Nullable
    public static Screen getNativeForeignConfigScreen(String modId, Screen parent, @Nullable Identifier background) {
        return NeoforgeConfigBridge.createScreen(modId, parent, background);
    }

    public static boolean hasNativeForeignConfig(String modId) {
        return NeoforgeConfigBridge.hasCustomConfigScreen(modId);
    }

    public static boolean hasOnlyGenericConfigScreen(String modId) {
        return NeoforgeConfigBridge.hasOnlyGenericScreen(modId);
    }

    public static @Nullable RecipeHolder<?> getSyncedRecipe(ResourceKey<Recipe<?>> key) {
        return MoonlightForgeClient.getSyncedRecipes().byKey(key);
    }

    public static <I extends RecipeInput, T extends Recipe<I>> Collection<RecipeHolder<T>> getSyncedRecipes(RecipeType<T> type) {
        return MoonlightForgeClient.getSyncedRecipes().byType(type);
    }

    public static void addClientSetup(Runnable clientSetup) {
        Moonlight.assertInitPhase();

        Consumer<FMLClientSetupEvent> eventConsumer = event -> event.enqueueWork(clientSetup);
        getCurrentBus().addListener(eventConsumer);
    }

    public static void addClientSetupAsync(Runnable clientSetup) {
        Moonlight.assertInitPhase();

        Consumer<FMLClientSetupEvent> eventConsumer = event -> clientSetup.run();
        getCurrentBus().addListener(eventConsumer);
    }

    public static void registerOptionalTexturePack(Identifier folderName, Component displayName, boolean defaultEnabled) {
        Moonlight.assertInitPhase();

        RegHelper.registerResourcePack(PackType.CLIENT_RESOURCES,
                () -> {
                    PackLocationInfo locationInfo = new PackLocationInfo(
                            folderName.toString(),
                            displayName,
                            defaultEnabled ? PackSource.BUILT_IN : PackSource.FEATURE,
                            Optional.empty()
                    );
                    try (PathPackResources pack = new PathPackResources(
                            locationInfo,
                            PlatHelperImpl.findModResource(folderName.getNamespace(),
                                    "resourcepacks/" + folderName.getPath()))) {
                        return Pack.readMetaAndCreate(
                                locationInfo,
                                new Pack.ResourcesSupplier() {
                                    @Override
                                    public PackResources openPrimary(PackLocationInfo location) {
                                        return pack;
                                    }

                                    @Override
                                    public PackResources openFull(PackLocationInfo location, Pack.Metadata metadata) {
                                        return pack;
                                    }
                                },
                                PackType.CLIENT_RESOURCES,
                                new PackSelectionConfig(
                                        false,
                                        Pack.Position.TOP,
                                        false
                                ));
                    } catch (Exception ee) {
                        if (!DatagenModLoader.isRunningDataGen()) {
                            Moonlight.LOGGER.error("Failed to load optional texture pack: {}", folderName, ee);
                        }
                    }
                    return null;
                }
        );
    }

    public static void addRenderPipelineRegistration(Consumer<ClientHelper.RenderPipelineEvent> eventListener) {
        Moonlight.assertInitPhase();

        Consumer<RegisterRenderPipelinesEvent> eventConsumer = event ->
                eventListener.accept(event::registerPipeline);
        getCurrentBus().addListener(eventConsumer);
    }

    public static void addParticleGroupRegistration(Consumer<ClientHelper.ParticleGroupEvent> eventListener) {
        Moonlight.assertInitPhase();

        Consumer<RegisterParticleGroupsEvent> eventConsumer = event ->
                eventListener.accept(event::register);
        getCurrentBus().addListener(eventConsumer);
    }


    public static void addPictureInPictureRendererRegistration(Consumer<ClientHelper.PictureInPictureEvent> eventListener) {
        Moonlight.assertInitPhase();

        Consumer<RegisterPictureInPictureRenderersEvent> eventConsumer = event ->
                eventListener.accept(new ClientHelper.PictureInPictureEvent() {
                    @Override
                    public <T extends PictureInPictureRenderState> void register(
                            Class<T> stateClass, Function<MultiBufferSource.BufferSource, PictureInPictureRenderer<T>> factory) {
                        event.register(stateClass, factory);
                    }
                });
        getCurrentBus().addListener(eventConsumer);
    }

    public static void addSpecialModelRegistration(Consumer<ClientHelper.SpecialModelEvent> eventListener) {
        Moonlight.assertInitPhase();

        Consumer<RegisterSpecialModelRendererEvent> eventConsumer = event -> eventListener.accept(event::register);
        getCurrentBus().addListener(eventConsumer);
    }

    public static void addMenuScreensRegistration(Consumer<ClientHelper.MenuScreenEvent> eventListener) {
        Moonlight.assertInitPhase();
        Consumer<RegisterMenuScreensEvent> eventConsumer = event -> {
            eventListener.accept(event::register);
        };
        getCurrentBus().addListener(eventConsumer);
    }

    public static void addClientLoginCallback(Runnable callback) {
        Moonlight.assertInitPhase();
        // game bus, not the mod bus. LoggingIn is the client side counterpart of PlayerLoggedInEvent
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingIn event) -> callback.run());
    }

}
