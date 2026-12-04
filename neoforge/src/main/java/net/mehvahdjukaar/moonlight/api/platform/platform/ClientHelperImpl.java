package net.mehvahdjukaar.moonlight.api.platform.platform;

import com.google.gson.JsonElement;
import net.mehvahdjukaar.moonlight.api.platform.ClientHelper;
import net.mehvahdjukaar.moonlight.api.platform.RegHelper;
import net.mehvahdjukaar.moonlight.api.platform.configs.platform.NeoforgeConfigBridge;
import net.mehvahdjukaar.moonlight.core.Moonlight;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.color.block.BlockColor;
import net.minecraft.client.color.item.ItemColor;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.block.model.BlockModel;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelManager;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.*;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.resources.PreparableReloadListener;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.ModList;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.IItemDecorator;
import net.neoforged.neoforge.client.event.*;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.client.model.ExtendedBlockModelDeserializer;
import net.neoforged.neoforge.client.model.geometry.IGeometryLoader;
import net.neoforged.neoforge.data.loading.DatagenModLoader;
import net.neoforged.neoforgespi.language.IModInfo;
import net.neoforged.neoforgespi.locating.IModFile;
import org.jetbrains.annotations.Nullable;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Supplier;

import static net.mehvahdjukaar.moonlight.platform.MoonlightForge.getCurrentBus;

public class ClientHelperImpl {

    public static void registerRenderType(Block block, RenderType... types) {
        //from 0.64 we should register render types in out model json
        if (types.length == 1) {
            ItemBlockRenderTypes.setRenderLayer(block, types[0]);
        } else {
            var l = List.of(types);
            ItemBlockRenderTypes.setRenderLayer(block, l::contains);
        }
    }

    public static void registerFluidRenderType(Fluid fluid, RenderType type) {
        ItemBlockRenderTypes.setRenderLayer(fluid, type);
    }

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
                if (event.getSkin(skin) instanceof LivingEntityRenderer<?, ?> le) {
                    listener.onRendererCreated(EntityType.PLAYER, le, new LayerAdderImpl(le), context);
                }
            }
            for (var type : event.getEntityTypes()) {
                if (event.getRenderer(type) instanceof LivingEntityRenderer<?, ?> le) {
                    listener.onRendererCreated((EntityType<? extends LivingEntity>) type, le, new LayerAdderImpl(le), context);
                }
            }
        };
        getCurrentBus().addListener(eventConsumer);
    }

    private record LayerAdderImpl(LivingEntityRenderer<?, ?> renderer) implements ClientHelper.EntityLayerEvent.LayerAdder {
        @SuppressWarnings({"unchecked", "rawtypes"})
        @Override
        public <T extends LivingEntity> void add(RenderLayer<T, ? extends EntityModel<T>> layer) {
            ((LivingEntityRenderer) renderer).addLayer(layer);
        }
    }

    public static void addBlockEntityRenderersRegistration(Consumer<ClientHelper.BlockEntityRendererEvent> eventListener) {
        Moonlight.assertInitPhase();

        Consumer<EntityRenderersEvent.RegisterRenderers> eventConsumer = event ->
                eventListener.accept(event::registerBlockEntityRenderer);
        getCurrentBus().addListener(eventConsumer);
    }

    public static void addBlockColorsRegistration(Consumer<ClientHelper.BlockColorEvent> eventListener) {
        Moonlight.assertInitPhase();

        Consumer<RegisterColorHandlersEvent.Block> eventConsumer = event -> {
            eventListener.accept(new ClientHelper.BlockColorEvent() {
                @Override
                public void register(BlockColor color, Block... block) {
                    event.register(color, block);
                }

                @Override
                public int getColor(BlockState block, BlockAndTintGetter level, BlockPos pos, int tint) {
                    return event.getBlockColors().getColor(block, level, pos, tint);
                }

            });
        };
        getCurrentBus().addListener(eventConsumer);
    }

    public static void addItemColorsRegistration(Consumer<ClientHelper.ItemColorEvent> eventListener) {
        Moonlight.assertInitPhase();

        Consumer<RegisterColorHandlersEvent.Item> eventConsumer = event -> {
            eventListener.accept(new ClientHelper.ItemColorEvent() {
                @Override
                public void register(ItemColor color, ItemLike... items) {
                    event.register(color, items);
                }

                @Override
                public int getColor(ItemStack stack, int tint) {
                    return event.getItemColors().getColor(stack, tint);
                }
            });
        };
        getCurrentBus().addListener(eventConsumer);
    }

    @SuppressWarnings("ConstantConditions")
    public static void addClientReloadListener(Supplier<PreparableReloadListener> listener, ResourceLocation location) {
        Moonlight.assertInitPhase();

        Consumer<RegisterClientReloadListenersEvent> eventConsumer = event -> event.registerReloadListener(listener.get());
        getCurrentBus().addListener(eventConsumer);
    }

    public static void addModelLayerRegistration(Consumer<ClientHelper.ModelLayerEvent> eventListener) {
        Moonlight.assertInitPhase();

        Consumer<EntityRenderersEvent.RegisterLayerDefinitions> eventConsumer = event -> {
            eventListener.accept(event::registerLayerDefinition);
        };
        getCurrentBus().addListener(eventConsumer);
    }

    public static void addSpecialModelRegistration(Consumer<ClientHelper.SpecialModelEvent> eventListener) {
        Moonlight.assertInitPhase();

        Consumer<ModelEvent.RegisterAdditional> eventConsumer = event -> {
            eventListener.accept(new ClientHelper.SpecialModelEvent() {
                @Override
                public void register(ModelResourceLocation modelLocation) {
                    event.register(modelLocation);
                }

                @Override
                public void register(ResourceLocation id) {
                    event.register(ModelResourceLocation.standalone(id));
                }
            });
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

    public static void addModelLoaderRegistration(Consumer<ClientHelper.ModelLoaderEvent> eventListener) {
        Moonlight.assertInitPhase();

        Consumer<ModelEvent.RegisterGeometryLoaders> eventConsumer = event -> {
            eventListener.accept((i, l) -> event.register(i, (IGeometryLoader<?>) l));
        };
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


    public static int getPixelRGBA(TextureAtlasSprite sprite, int frameIndex, int x, int y) {
        return sprite.getPixelRGBA(frameIndex, x, y);
    }

    public static BakedModel getModel(ModelManager modelManager, ModelResourceLocation modelLocation) {
        BakedModel model = modelManager.getModel(modelLocation);
        //sort of not correct but matches fabric
        //fabric ignores the variant. mods written there ask for #inventory on models registered as standalone
        if (model == modelManager.getMissingModel() && !ModelResourceLocation.STANDALONE_VARIANT.equals(modelLocation.variant())) {
            return modelManager.getModel(ModelResourceLocation.standalone(modelLocation.id()));
        }
        return model;
    }

    @Nullable
    public static Path getModIcon(String modId) {
        var m = ModList.get().getModContainerById(modId);
        if (m.isEmpty()) return null;
        IModInfo mod = m.get().getModInfo();
        IModFile file = mod.getOwningFile().getFile();
        String logo = mod.getLogoFile().orElse(null);
        if (logo == null || file == null) return null;
        // split the way NeoForge's own mod list does, so a declaration with backslashes or a leading slash still lands
        String[] parts = Arrays.stream(logo.split("[/\\\\]")).filter(p -> !p.isBlank()).toArray(String[]::new);
        if (parts.length == 0) return null;
        Path logoPath = file.findResource(parts);
        return logoPath != null && Files.exists(logoPath) ? logoPath : null;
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
    public static Screen getNativeForeignConfigScreen(String modId, Screen parent, @Nullable ResourceLocation background) {
        return NeoforgeConfigBridge.createScreen(modId, parent, background);
    }

    public static boolean hasNativeForeignConfig(String modId) {
        return NeoforgeConfigBridge.hasCustomConfigScreen(modId);
    }

    public static boolean hasOnlyGenericConfigScreen(String modId) {
        return NeoforgeConfigBridge.hasOnlyGenericScreen(modId);
    }

    public static BlockModel parseBlockModel(JsonElement json) {
        return ExtendedBlockModelDeserializer.INSTANCE.getAdapter(BlockModel.class).fromJsonTree(json);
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

    public static void registerOptionalTexturePack(ResourceLocation folderName, Component displayName, boolean defaultEnabled) {
        Moonlight.assertInitPhase();

        RegHelper.registerResourcePack(PackType.CLIENT_RESOURCES,
                () -> {
                    IModFile file = ModList.get().getModFileById(folderName.getNamespace()).getFile();
                    PackLocationInfo locationInfo = new PackLocationInfo(
                            folderName.toString(),
                            displayName,
                            defaultEnabled ? PackSource.BUILT_IN : PackSource.FEATURE,
                            Optional.empty()
                    );
                    try (PathPackResources pack = new PathPackResources(
                            locationInfo,
                            file.findResource("resourcepacks/" + folderName.getPath()))) {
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

    public static void addShaderRegistration(Consumer<ClientHelper.ShaderEvent> eventListener) {
        Moonlight.assertInitPhase();

        Consumer<RegisterShadersEvent> eventConsumer = event -> {
            eventListener.accept((id, vertexFormat, setter) -> {
                try {
                    ShaderInstance shader = new ShaderInstance(event.getResourceProvider(), id, vertexFormat);
                    event.registerShader(shader, setter);
                } catch (Exception e) {
                    throw new RuntimeException("Failed to parse shader: " + id, e);
                }
            });
        };
        getCurrentBus().addListener(eventConsumer);
    }

    public static void addItemRenderersRegistration(Consumer<ClientHelper.ItemRendererEvent> eventListener) {
        Moonlight.assertInitPhase();

        Consumer<RegisterClientExtensionsEvent> eventConsumer = event -> {
            eventListener.accept((item, renderer) -> {
                var rend = renderer.getItemRenderer();
                event.registerItem(new IClientItemExtensions() {
                    @Override
                    public BlockEntityWithoutLevelRenderer getCustomRenderer() {
                        if (rend != null) return rend;
                        return IClientItemExtensions.super.getCustomRenderer();
                    }

                    @Override
                    public void renderHelmetOverlay(ItemStack stack, Player player, GuiGraphics guiGraphics, DeltaTracker deltaTracker) {
                        renderer.renderHelmetOverlay(stack, player, guiGraphics, deltaTracker);
                    }

                    @Override
                    public HumanoidModel<?> getHumanoidArmorModel(LivingEntity entity, ItemStack stack, EquipmentSlot slot, HumanoidModel<?> original) {
                        return renderer.getHumanoidArmorModel(entity, stack, slot, original);
                    }

                }, item.asItem());
            });
        };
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
