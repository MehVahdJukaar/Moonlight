package net.mehvahdjukaar.moonlight.api.platform.platform;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.authlib.GameProfile;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.MapCodec;
import net.mehvahdjukaar.moonlight.api.platform.PlatHelper;
import net.mehvahdjukaar.moonlight.api.resources.recipe.platform.ResourceConditionsBridge;
import net.mehvahdjukaar.moonlight.api.util.TextHelper;
import net.mehvahdjukaar.moonlight.core.Moonlight;
import net.mehvahdjukaar.moonlight.core.misc.LoaderCondition;
import net.mehvahdjukaar.moonlight.platform.MoonlightForge;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponentHolder;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerEntity;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.packs.resources.PreparableReloadListener;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.common.DataMapHooks;
import net.minecraft.world.level.block.FlowerPotBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.ModList;
import net.neoforged.fml.ModLoader;
import net.neoforged.fml.ModLoadingContext;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.fml.jarcontents.JarContents;
import net.neoforged.fml.loading.FMLLoader;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.fml.util.ObfuscationReflectionHelper;
import net.neoforged.neoforge.common.ItemAbilities;
import net.neoforged.neoforge.common.ItemAbility;
import net.neoforged.neoforge.common.MutableDataComponentHolder;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.conditions.ConditionalOps;
import net.neoforged.neoforge.common.conditions.ICondition;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.AddServerReloadListenersEvent;
import net.neoforged.neoforge.event.DefaultDataComponentsBoundEvent;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.event.TagsUpdatedEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.server.ServerLifecycleHooks;
import net.neoforged.neoforgespi.language.IModFileInfo;
import net.neoforged.neoforgespi.language.IModInfo;
import net.neoforged.neoforgespi.language.ModFileScanData;
import net.neoforged.neoforgespi.locating.IModFile;
import org.jetbrains.annotations.Nullable;

import java.lang.annotation.Annotation;
import java.lang.annotation.ElementType;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.net.URI;
import java.net.URL;
import java.nio.file.FileSystemNotFoundException;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;

public class PlatHelperImpl {


    public static boolean isDev() {
        return !FMLLoader.getCurrent().isProduction();
    }

    public static PlatHelper.Side getPhysicalSide() {
        return FMLLoader.getCurrent().getDist() == Dist.CLIENT ? PlatHelper.Side.CLIENT : PlatHelper.Side.SERVER;
    }

    public static PlatHelper.Platform getPlatform() {
        return PlatHelper.Platform.FORGE;
    }

    public static boolean isModLoaded(String name) {
        return ModList.get().isLoaded(name);
    }

    public static <T> List<T> loadPlugins(Class<T> pluginType, String fabricEntrypoint, Class<? extends Annotation> neoforgeAnnotation) {
        List<T> plugins = new ArrayList<>();
        for (ModFileScanData scanData : ModList.get().getAllScanData()) {
            for (var annotation : scanData.getAnnotatedBy(neoforgeAnnotation, ElementType.TYPE).toList()) {
                String className = annotation.clazz().getClassName();
                try {
                    String modId = scanData.getIModInfoData().getFirst().getMods().getFirst().getModId();
                    plugins.add(createPlugin(Class.forName(className).asSubclass(pluginType), modId));
                } catch (ReflectiveOperationException e) {
                    throw new RuntimeException("Failed to create plugin " + className, e);
                }
            }
        }
        return plugins;
    }

    private static <T> T createPlugin(Class<? extends T> c, String modId) throws ReflectiveOperationException {
        try {
            return c.getDeclaredConstructor(String.class).newInstance(modId);
        } catch (NoSuchMethodException e) {
            return c.getDeclaredConstructor().newInstance();
        }
    }

    @Nullable
    public static <T> Field findField(Class<? super T> clazz, String fieldName) {
        try {
            return ObfuscationReflectionHelper.findField(clazz, fieldName);
        } catch (Exception e) {
            return null;
        }
    }

    @Nullable
    public static Method findMethod(Class<?> clazz, String methodName, Class<?>... parameterTypes) {
        try {
            return ObfuscationReflectionHelper.findMethod(clazz, methodName, parameterTypes);
        } catch (Exception e) {
            return null;
        }
    }

    public static boolean isMobGriefingOn(Level level, Entity entity) {
        if (level instanceof ServerLevel serverLevel) {
            return EventHooks.canEntityGrief(serverLevel, entity);
        }
        return true;
    }

    public static boolean isAreaLoaded(LevelReader level, BlockPos pos, int maxRange) {
        return level.isAreaLoaded(pos, maxRange);
    }

    @Nullable
    public static FoodProperties getFoodProperties(ItemStack stack, Player player) {
        return stack.get(DataComponents.FOOD);
    }

    public static int getBurnTime(ItemStack stack, Level level) {
        return stack.getBurnTime(RecipeType.SMELTING, level.fuelValues());
    }

    @Nullable
    public static Block getUnwaxed(Block block) {
        return DataMapHooks.getBlockUnwaxed(block);
    }

    private static final ItemAbility TINKERS_LIGHT_FIRE = ItemAbility.get("light_fire");

    public static boolean canLightFire(ItemStack stack) {
        return stack.canPerformAction(ItemAbilities.FIRESTARTER_LIGHT) ||
                stack.canPerformAction(TINKERS_LIGHT_FIRE);
    }

    public static int getFireSpreadSpeed(BlockState state, BlockGetter level, BlockPos pos, Direction direction) {
        return state.getFireSpreadSpeed(level, pos, direction);
    }

    public static int getFlammability(BlockState state, BlockGetter level, BlockPos pos, Direction direction) {
        return state.getFlammability(level, pos, direction);
    }


    public static boolean isFlammable(BlockState state, BlockGetter level, BlockPos pos, Direction direction) {
        return state.isFlammable(level, pos, direction);
    }

    public static void onCaughtFire(BlockState state, Level level, BlockPos pos, Direction direction, @Nullable LivingEntity igniter) {
        state.onCaughtFire(level, pos, direction, igniter);
    }

    public static boolean isFireSource(BlockState blockState, Level level, BlockPos pos, Direction up) {
        return blockState.isFireSource(level, pos, up);
    }

    @Nullable
    public static MinecraftServer getCurrentServer() {
        return ServerLifecycleHooks.getCurrentServer();
    }

    public static Path getGamePath() {
        return FMLPaths.GAMEDIR.get();
    }

    public static String getModPageUrl(String modId) {
        return ModList.get().getModContainerById(modId).get().getModInfo().getModURL().map(URL::toString).orElse(null);
    }

    public static String getModCurseforgeUrl(String modId) {
        String custom = readModString(modId, "curseforge");
        if (custom != null) return custom;
        // fall back to standard modUrl (modders typically point it at CurseForge)
        return getModPageUrl(modId);
    }

    public static String getModModrinthUrl(String modId) {
        return readModString(modId, "modrinth");
    }

    public static String getModSourcesUrl(String modId) {
        String custom = readModString(modId, "sources");
        if (custom != null) return custom;
        // fall back
        String issues = ModList.get().getModContainerById(modId)
                .map(c -> c.getModInfo().getOwningFile().getConfig())
                .flatMap(cfg -> cfg.<String>getConfigElement("issueTrackerURL"))
                .orElse(null);
        if (issues != null && issues.endsWith("/issues")) {
            return issues.substring(0, issues.length() - "/issues".length());
        }
        return issues;
    }

    private static final List<String> LINK_KEYS = List.of("displayURL", "curseforge", "modrinth", "sources", "discord");

    public static List<String> getModLinks(String modId) {
        var container = ModList.get().getModContainerById(modId).orElse(null);
        if (container == null) return List.of();
        IModInfo info = container.getModInfo();
        List<String> out = new ArrayList<>();
        info.getModURL().map(URL::toString).ifPresent(out::add);
        for (String key : LINK_KEYS) {
            String url = readModString(modId, key);
            if (url != null) out.add(url);
        }
        info.getOwningFile().getConfig().<String>getConfigElement("issueTrackerURL").ifPresent(out::add);
        return out.stream().map(String::trim).filter(u -> u.startsWith("http")).distinct().toList();
    }

    @Nullable
    private static String readModString(String modId, String key) {
        return ModList.get().getModContainerById(modId)
                .flatMap(c -> c.getModInfo().getConfig().<String>getConfigElement(key))
                .orElse(null);
    }

    public static String getModName(String modId) {
        return ModList.get().getModContainerById(modId)
                .map(c -> c.getModInfo().getDisplayName())
                .orElseGet(() -> TextHelper.getReadableName(modId));
    }

    @Nullable
    public static Path getModIcon(String modId) {
        var container = ModList.get().getModContainerById(modId).orElse(null);
        if (container == null) return null;
        IModInfo info = container.getModInfo();
        String icon = modImageFile(info, "iconFile");
        if (icon == null) icon = info.getLogoFile().filter(s -> !s.isBlank()).orElse(null);
        if (icon == null) icon = modImageFile(info, "logoFile");
        if (icon == null) icon = modImageFile(info, "bannerFile");
        if (icon == null) return null;
        return findResourcePath(info.getOwningFile().getFile(), icon);
    }

    @Nullable
    private static String modImageFile(IModInfo info, String key) {
        return info.getConfig().<String>getConfigElement(key)
                .or(() -> info.getOwningFile().getConfig().getConfigElement(key))
                .filter(s -> !s.isBlank())
                .orElse(null);
    }

    @Nullable
    public static Path findModResource(String modId, String path) {
        IModFileInfo file = ModList.get().getModFileById(modId);
        if (file == null) return null;
        return findResourcePath(file.getFile(), path);
    }

    @Nullable
    private static Path findResourcePath(IModFile modFile, String path) {
        JarContents contents = modFile.getContents();
        URI uri = contents.findFile(path).orElse(null);
        if (uri != null) return pathFromUri(uri);
        // findFile only matches files; fall back to the content roots so directories resolve too
        for (Path root : contents.getContentRoots()) {
            Path resolved = Files.isDirectory(root) ? root.resolve(path)
                    : pathFromUri(URI.create("jar:" + root.toUri() + "!/" + path));
            if (resolved != null && Files.exists(resolved)) return resolved;
        }
        return null;
    }

    @Nullable
    private static Path pathFromUri(URI uri) {
        try {
            return Path.of(uri);
        } catch (FileSystemNotFoundException e) {
            try {
                FileSystems.newFileSystem(uri, Map.of());
                return Path.of(uri);
            } catch (Exception ex) {
                return null;
            }
        } catch (Exception e) {
            return null;
        }
    }

    public static List<String> getModAuthors(String modId) {
        // one free-form string on this loader, comma separated by convention, so it's split back into names
        String authors = readModString(modId, "authors");
        if (authors == null || authors.isBlank()) return List.of();
        return Arrays.stream(authors.split(","))
                .map(String::trim)
                .filter(s -> !s.isBlank())
                .toList();
    }

    @Nullable
    public static String getModLicense(String modId) {
        // declared per mod FILE, not per mod
        return ModList.get().getModContainerById(modId)
                .map(c -> c.getModInfo().getOwningFile().getLicense())
                .filter(l -> !l.isBlank())
                .orElse(null);
    }

    @Nullable
    public static String getModProperty(String modId, String key) {
        return ModList.get().getModContainerById(modId)
                .map(c -> c.getModInfo().getModProperties().get(key))
                .map(Object::toString)
                .orElse(null);
    }

    public static SpawnEggItem newSpawnEgg(Supplier<? extends EntityType<? extends Mob>> entityType, int color, int outerColor, Item.Properties properties) {
        return new SpawnEggItem(properties.spawnEgg(entityType.get()));
    }

    public static Path getModFilePath(String modId) {
        return ModList.get().getModFileById(modId).getFile().getFilePath();
    }

    public static FlowerPotBlock newFlowerPot(@Nullable Supplier<FlowerPotBlock> emptyPot, Supplier<? extends Block> supplier, BlockBehaviour.Properties properties) {
        return new FlowerPotBlock(emptyPot, supplier, properties);
    }

    public static SimpleParticleType newSimpleParticle() {
        return new SimpleParticleType(true);
    }

    public static  <T extends ParticleOptions> ParticleType<T> newParticle(Function<ParticleType<T>, MapCodec<T>> codec, Function<ParticleType<T>, StreamCodec<? super RegistryFriendlyByteBuf, T>> streamCodec, boolean overrideLimiter) {
        return new ParticleType<>(overrideLimiter) {
            @Override
            public MapCodec<T> codec() {
                return codec.apply(this);
            }

            @Override
            public StreamCodec<? super RegistryFriendlyByteBuf, T> streamCodec() {
                return streamCodec.apply(this);
            }
        };
    }

    public static <T extends BlockEntity> BlockEntityType<T> newBlockEntityType(PlatHelper.BlockEntitySupplier<T> blockEntitySupplier, Block... validBlocks) {
        return new BlockEntityType<>(blockEntitySupplier::create, validBlocks);
    }

    public static <E extends Entity> EntityType<E> newEntityType(Identifier id,
                                                                 EntityType.EntityFactory<E> factory, MobCategory category, float width, float height,
                                                                 int clientTrackingRange, boolean velocityUpdates, int updateInterval) {
        return EntityType.Builder.of(factory, category)
                .sized(width, height).clientTrackingRange(clientTrackingRange)
                .setShouldReceiveVelocityUpdates(velocityUpdates).updateInterval(updateInterval)
                .build(ResourceKey.create(Registries.ENTITY_TYPE, id));
    }


    public static boolean isModLoadingValid() {
        return !ModLoader.hasErrors();
    }

    public static void openCustomMenu(ServerPlayer player, MenuProvider menuProvider, Consumer<RegistryFriendlyByteBuf> extraDataProvider) {
        player.openMenu(menuProvider, extraDataProvider);
    }

    public static boolean evaluateRecipeCondition(DynamicOps<JsonElement> ops, JsonElement jo) {
        return ICondition.conditionsMatched(ops, jo);
    }

    public static boolean matchesResourceConditions(JsonObject json, Identifier id) {
        if (json.has(ConditionalOps.DEFAULT_CONDITIONS_KEY)) return ICondition.conditionsMatched(JsonOps.INSTANCE, json);
        return ResourceConditionsBridge.matchesForgeConditions(json, ICondition.IContext.EMPTY, "fabric:load_conditions");
    }

    public static List<String> getInstalledMods() {
        return ModList.get().getMods().stream()
                .map(IModInfo::getModId)
                .filter(s->!s.startsWith("generated_"))
                .toList();
    }

    public static Player getFakeServerPlayer(GameProfile id, ServerLevel level) {
        return FakePlayerFactory.get(level, id);
    }

    public static boolean isInitializing() {
        return !ModLoadingContext.get().getActiveNamespace().equals("minecraft");
    }

    public static void addCommonSetup(Runnable commonSetup) {
        Moonlight.assertInitPhase();

        Consumer<FMLCommonSetupEvent> eventConsumer = event -> event.enqueueWork(commonSetup);
        MoonlightForge.getCurrentBus().addListener(eventConsumer);
    }


    public static void addCommonSetupAsync(Runnable commonSetup) {
        Moonlight.assertInitPhase();

        Consumer<FMLCommonSetupEvent> eventConsumer = event -> commonSetup.run();
        MoonlightForge.getCurrentBus().addListener(eventConsumer);
    }

    //tags event fires before item default components are bound, so building a stack in there crashes.
    //keep its registries and run once components are done, which is when fabric fires its tags event too
    //TODO:bad: rethink all of this and who uses this common setup thing
    private static @Nullable RegistryAccess registriesFromLastTagsUpdate;

    static {
        Consumer<TagsUpdatedEvent> captureRegistries = event -> registriesFromLastTagsUpdate = event.getRegistries();
        NeoForge.EVENT_BUS.addListener(captureRegistries);
    }

    public static void addReloadableCommonSetup(BiConsumer<RegistryAccess, Boolean> listener) {
        Moonlight.assertInitPhase();
        Consumer<DefaultDataComponentsBoundEvent> eventConsumer = event -> {
            RegistryAccess registries = registriesFromLastTagsUpdate;
            if (registries == null) return;
            boolean client = event.getUpdateCause() == DefaultDataComponentsBoundEvent.UpdateCause.CLIENT_PACKET_RECEIVED;
            listener.accept(registries, client);
        };
        NeoForge.EVENT_BUS.addListener(eventConsumer);
    }

    //maybe move these
    public static void addServerReloadListener(Function<HolderLookup.Provider, PreparableReloadListener> listener, Identifier location) {
        Moonlight.assertInitPhase();

        Consumer<AddServerReloadListenersEvent> eventConsumer = event -> event.addListener(location,
                listener.apply(event.getServerResources().getRegistryLookup()));
        NeoForge.EVENT_BUS.addListener(eventConsumer);
    }

    public static String getModVersion(String modId) {
        return ModList.get().getModContainerById(modId).map(v -> v.getModInfo().getVersion().toString()).orElse(null);
    }

    public static boolean isLoadedByConnector(String modId) {
        var file = ModList.get().getModFileById(modId);
        return file != null && file.getFile().getContents().containsFile("fabric.mod.json");
    }

    public static Packet<ClientGamePacketListener> getEntitySpawnPacket(Entity entity, ServerEntity serverEntity) {
        return new ClientboundAddEntityPacket(entity, serverEntity);
    }

    public static <A> void setComponent(DataComponentHolder to, DataComponentType<A> type, A componentValue) {
        if (to instanceof MutableDataComponentHolder mc) {
            mc.set(type, componentValue);
        }
    }

    public static void invokeLevelUnload(Level l) {
        NeoForge.EVENT_BUS.post(new LevelEvent.Unload(l)); //unload level with event shit
    }

    public static boolean isFakePlayer(ServerPlayer instance) {
        return instance instanceof FakePlayer;
    }


    private record ForgeCondition(ICondition condition) implements LoaderCondition {
        @Override
        public boolean test(HolderLookup.Provider ra) {
            return condition.test(ICondition.IContext.EMPTY); //not the best
        }
    }

    private static final MapCodec<ForgeCondition> CONDITION_CODEC =
            ResourceConditionsBridge.SINGLE_OR_LIST.xmap(ForgeCondition::new,
                    ForgeCondition::condition).fieldOf("neoforge:conditions");

    public static MapCodec<LoaderCondition> getConditionCodec() {
        return (MapCodec) CONDITION_CODEC;
    }



}
