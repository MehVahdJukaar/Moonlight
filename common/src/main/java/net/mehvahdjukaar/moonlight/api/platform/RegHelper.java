package net.mehvahdjukaar.moonlight.api.platform;

import com.google.common.collect.ImmutableSet;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import net.mehvahdjukaar.candlelight.api.PlatformImpl;
import net.mehvahdjukaar.moonlight.api.MoonlightRegistry;
import net.mehvahdjukaar.moonlight.api.block.ModStairBlock;
import net.mehvahdjukaar.moonlight.api.misc.*;
import net.mehvahdjukaar.moonlight.api.resources.pack.DynamicResourcesProvider;
import net.mehvahdjukaar.moonlight.api.resources.pack.SimplePackProvider;
import net.mehvahdjukaar.moonlight.api.trades.ItemListingManager;
import net.mehvahdjukaar.moonlight.api.trades.ModItemListing;
import net.mehvahdjukaar.moonlight.api.util.DispenserHelper;
import net.mehvahdjukaar.moonlight.core.MoonlightClient;
import net.mehvahdjukaar.moonlight.core.misc.AttachmentBuilderImpl;
import net.mehvahdjukaar.moonlight.core.pack.DynamicResourcesInternals;
import net.minecraft.advancements.critereon.SimpleCriterionTrigger;
import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.syncher.EntityDataSerializer;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.RepositorySource;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.sensing.Sensor;
import net.minecraft.world.entity.ai.sensing.SensorType;
import net.minecraft.world.entity.ai.village.poi.PoiType;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.entity.npc.VillagerTrades;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.schedule.Activity;
import net.minecraft.world.entity.schedule.Schedule;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.FireworkExplosion;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ComposterBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.WeatheringCopper;
import net.minecraft.world.level.block.WallBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.placement.PlacementModifier;
import net.minecraft.world.level.levelgen.placement.PlacementModifierType;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacementType;
import net.minecraft.world.level.levelgen.structure.pools.StructurePoolElement;
import net.minecraft.world.level.levelgen.structure.pools.StructurePoolElementType;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorType;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.storage.loot.entries.LootPoolEntryContainer;
import net.minecraft.world.level.storage.loot.entries.LootPoolEntryType;
import net.minecraft.world.level.storage.loot.functions.LootItemFunction;
import net.minecraft.world.level.storage.loot.functions.LootItemFunctionType;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.minecraft.world.level.storage.loot.predicates.LootItemConditionType;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

import java.util.*;
import java.util.function.*;

/**
 * Helper class dedicated to platform independent registration methods
 */
public class RegHelper {

    @PlatformImpl
    public static <T, E extends T> RegSupplier<E> register(
            ResourceLocation name, Supplier<E> supplier, ResourceKey<? extends Registry<T>> regKey) {
        throw new AssertionError();
    }

    @PlatformImpl
    public static <T> void registerInBatch(Registry<T> reg, Consumer<Registrator<T>> eventListener) {
        throw new AssertionError();
    }

    /**
     * Registers stuff immediately on fabric. Normal behavior for forge
     */
    @PlatformImpl
    public static <T, E extends T> RegSupplier<E> registerAsync(ResourceLocation name, Supplier<E> supplier, ResourceKey<? extends Registry<T>> regKey) {
        throw new AssertionError();
    }

    public static <T extends Block> RegSupplier<T> registerBlock(ResourceLocation name, Supplier<T> block) {
        return register(name, block, Registries.BLOCK);
    }

    //helpers
    public static <T extends Block> RegSupplier<T> registerBlockWithItem(ResourceLocation name, Supplier<T> blockFactory) {
        return registerBlockWithItem(name, blockFactory, new Item.Properties());
    }

    public static <T extends Block> RegSupplier<T> registerBlockWithItem(ResourceLocation name, Supplier<T> blockFactory, Item.Properties properties) {
        RegSupplier<T> block = registerBlock(name, blockFactory);
        registerItem(name, () -> new BlockItem(block.get(), properties));
        return block;
    }

    public static <T extends SimpleCriterionTrigger<?>> RegSupplier<T> registerTriggerType(ResourceLocation name, Supplier<T> instance) {
        return register(name, instance, Registries.TRIGGER_TYPE);
    }

    @Deprecated(forRemoval = true)
    public static <T extends PlacementModifierType<?>> RegSupplier<T> registerPlacementModifier(ResourceLocation name, Supplier<T> instance) {
        return register(name, instance, Registries.PLACEMENT_MODIFIER_TYPE);
    }

    public static <T extends PlacementModifier> RegSupplier<PlacementModifierType<T>> registerPlacementModifier(ResourceLocation name, MapCodec<T> codec) {
        return register(name, () -> () -> codec, Registries.PLACEMENT_MODIFIER_TYPE);
    }

    public static <T extends LootPoolEntryContainer> RegSupplier<LootPoolEntryType> registerLootPoolEntry(ResourceLocation name,
                                                                                                          Supplier<MapCodec<T>> instance) {
        return register(name, () -> new LootPoolEntryType(instance.get()), Registries.LOOT_POOL_ENTRY_TYPE);
    }

    public static <T extends LootItemCondition> RegSupplier<LootItemConditionType> registerLootCondition(ResourceLocation name,
                                                                                                         Supplier<MapCodec<T>> instance) {
        return register(name, () -> new LootItemConditionType(instance.get()), Registries.LOOT_CONDITION_TYPE);
    }

    public static <T> Supplier<DataComponentType<T>> registerDataComponent(ResourceLocation name,
                                                                           Supplier<DataComponentType<T>> component) {
        return register(name, component, Registries.DATA_COMPONENT_TYPE);
    }

    @PlatformImpl
    public static <T> Supplier<EntityDataSerializer<T>> registerEntityDataSerializer(ResourceLocation name, Supplier<EntityDataSerializer<T>> serializer) {
        throw new AssertionError();
    }

    public static RegSupplier<VillagerProfession> registerVillagerProfession(
            ResourceLocation name,
            Predicate<Holder<PoiType>> heldJobSite, Predicate<Holder<PoiType>> acquirableJobSite,
            ImmutableSet<Item> requestedItems, ImmutableSet<Block> secondaryWorkSite,
            @Nullable Supplier<SoundEvent> workSound) {
        Supplier<VillagerProfession> factory = () -> new VillagerProfession(name.getPath(),
                heldJobSite, acquirableJobSite,
                requestedItems, secondaryWorkSite,
                workSound == null ? null : workSound.get());
        return register(name, factory, Registries.VILLAGER_PROFESSION);
    }

    public static RegSupplier<VillagerProfession> registerVillagerProfession(ResourceLocation name,
                                                                             Supplier<PoiType> heldJobSite,
                                                                             Supplier<PoiType> acquirableJobSite,
                                                                             ImmutableSet<Item> requestedItems,
                                                                             ImmutableSet<Block> secondaryPoi,
                                                                             @Nullable Supplier<SoundEvent> workSound) {
        return registerVillagerProfession(name,
                holder -> holder.value() == heldJobSite.get(),
                holder -> holder.value() == acquirableJobSite.get(),
                requestedItems,
                secondaryPoi,
                workSound);
    }

    public static <T extends StructurePoolElement> Supplier<StructurePoolElementType<T>> registerStructurePoolElement(ResourceLocation id, MapCodec<T> codec) {
        return register(id, () -> () -> codec, Registries.STRUCTURE_POOL_ELEMENT);
    }

    public static RegSupplier<StructurePieceType> registerStructurePiece(ResourceLocation name, StructurePieceType pieceType) {
        return register(name, () -> pieceType, Registries.STRUCTURE_PIECE);
    }

    public static <T extends StructureProcessor> RegSupplier<StructureProcessorType<T>> registerStructureProcessor(ResourceLocation name, MapCodec<T> codec) {
        return register(name, () -> () -> codec, Registries.STRUCTURE_PROCESSOR);
    }

    @Deprecated(forRemoval = true)
    public static <T extends StructureProcessor> RegSupplier<StructureProcessorType<T>> registerStructurePiece(ResourceLocation name, MapCodec<T> codec) {
        return register(name, () -> () -> codec, Registries.STRUCTURE_PROCESSOR);
    }

    public static <T extends StructurePlacement> RegSupplier<StructurePlacementType<T>> registerStructurePlacementType(ResourceLocation name, MapCodec<T> codec) {
        return register(name, () -> () -> codec, Registries.STRUCTURE_PLACEMENT);
    }

    @Deprecated(forRemoval = true)
    public static RegSupplier<StructurePieceType> register(ResourceLocation name, StructurePieceType pieceType) {
        return register(name, () -> pieceType, Registries.STRUCTURE_PIECE);
    }

    public static RegSupplier<PoiType> registerPOI(ResourceLocation name, Supplier<PoiType> poi) {
        return register(name, poi, Registries.POINT_OF_INTEREST_TYPE);
    }

    public static RegSupplier<PoiType> registerPOI(ResourceLocation name, int searchDistance, int maxTickets, Block... blocks) {
        return registerPOI(name, () -> {
            ImmutableSet.Builder<BlockState> builder = ImmutableSet.builder();
            for (Block block : blocks) {
                builder.addAll(block.getStateDefinition().getPossibleStates());
            }
            return new PoiType(builder.build(), searchDistance, maxTickets);
        });
    }

    @SafeVarargs
    public static RegSupplier<PoiType> registerPOI(ResourceLocation name, int searchDistance, int maxTickets, Supplier<Block>... blocks) {
        return registerPOI(name, () -> {
            ImmutableSet.Builder<BlockState> builder = ImmutableSet.builder();
            for (var block : blocks) {
                builder.addAll(block.get().getStateDefinition().getPossibleStates());
            }
            return new PoiType(builder.build(), searchDistance, maxTickets);
        });
    }

    //call in init when you have blocks
    @Deprecated(forRemoval = true)
    @PlatformImpl
    /// USE {@link RegHelper#addExtraPOIStatesRegistration(Consumer)} and it must be called in Init, not Setup
    public static void addBlocksToPOI(ResourceKey<PoiType> poi, Iterable<? extends Block> blocks) {
        throw new AssertionError();
    }


    public interface ExtraPOIStatesEvent {

        @Deprecated(forRemoval = true)
        default void addStatesToPoi(ResourceKey<PoiType> typeKey, Set<BlockState> states) {
            addStates(typeKey, states);
        }

        @Deprecated(forRemoval = true)
        default void addBlockToPoi(ResourceKey<PoiType> typeKey, Block block) {
            addBlock(typeKey, block);
        }

        void addBlock(ResourceKey<PoiType> typeKey, Block block);

        void addStates(ResourceKey<PoiType> typeKey, Set<BlockState> states);

        default void addBlocks(ResourceKey<PoiType> typeKey, Collection<Block> blocks) {
            for (Block b : blocks) {
                addBlock(typeKey, b);
            }
        }
    }

    @PlatformImpl
    public static void addExtraPOIStatesRegistration(Consumer<RegHelper.ExtraPOIStatesEvent> eventListener) {
        throw new AssertionError();
    }

    public interface ExtraBEStatesEvent {

        void addBlocks(BlockEntityType<?> typeKey, Block... block);
    }

    @PlatformImpl
    public static void addExtraBEBlockStatesRegistration(Consumer<RegHelper.ExtraBEStatesEvent> eventListener) {
        throw new AssertionError();
    }

    @PlatformImpl
    public static <T extends Fluid> RegSupplier<T> registerFluid(ResourceLocation name, Supplier<T> fluid) {
        throw new AssertionError();
    }

    public static <T extends Item> RegSupplier<T> registerItem(ResourceLocation name, Supplier<T> item) {
        return register(name, item, Registries.ITEM);
    }

    public static <T extends Feature<?>> RegSupplier<T> registerFeature(ResourceLocation name, Supplier<T> feature) {
        return register(name, feature, Registries.FEATURE);
    }

    public static <T extends StructureType<?>> RegSupplier<T> registerStructure(ResourceLocation name, Supplier<T> feature) {
        //TODO: this causes issues on fabric and its very random as might be on only with some random unrelated mods. best to lave it like this
        // return register(name, feature, Registry.STRUCTURE_TYPES);
        return registerAsync(name, feature, Registries.STRUCTURE_TYPE);
    }


    public static <T extends SoundEvent> RegSupplier<T> registerSound(ResourceLocation name, Supplier<T> sound) {
        return register(name, sound, Registries.SOUND_EVENT);
    }

    public static RegSupplier<SoundEvent> registerSound(ResourceLocation name) {
        return registerSound(name, () -> SoundEvent.createVariableRangeEvent(name));
    }

    public static RegSupplier<SoundEvent> registerSound(ResourceLocation name, float fixedRange) {
        return registerSound(name, () -> SoundEvent.createFixedRangeEvent(name, fixedRange));
    }

    @PlatformImpl
    public static <C extends AbstractContainerMenu> RegSupplier<MenuType<C>> registerMenuType(
            ResourceLocation name,
            TriFunction<Integer, Inventory, FriendlyByteBuf, C> containerFactory) {
        throw new AssertionError();
    }

    /**
     * Registers a menu type that doesn't need any extra data synced when opened. This registers a
     * plain vanilla {@link MenuType} instead of a platform extended/networked menu type, so menus
     * can simply be opened with {@code player.openMenu(provider)}. Use the
     * {@link #registerMenuType(ResourceLocation, TriFunction)} overload when you need to send extra
     * data to the client (open these with {@link PlatHelper#openCustomMenu}).
     */
    @PlatformImpl
    public static <C extends AbstractContainerMenu> RegSupplier<MenuType<C>> registerSimpleMenuType(
            ResourceLocation name,
            MenuType.MenuSupplier<C> containerFactory) {
        throw new AssertionError();
    }

    public static <T extends MobEffect> RegSupplier<T> registerEffect(ResourceLocation name, Supplier<T> effect) {
        return register(name, effect, Registries.MOB_EFFECT);
    }

    public static <T extends Enchantment> RegSupplier<T> registerEnchantment(ResourceLocation name, Supplier<T> enchantment) {
        return register(name, enchantment, Registries.ENCHANTMENT);
    }

    public static <T extends SensorType<? extends Sensor<?>>> RegSupplier<T> registerSensor(ResourceLocation name, Supplier<T> sensorType) {
        return register(name, sensorType, Registries.SENSOR_TYPE);
    }

    public static <T extends Sensor<?>> RegSupplier<SensorType<T>> registerSensorI(ResourceLocation name, Supplier<T> sensor) {
        return register(name, () -> new SensorType<>(sensor), Registries.SENSOR_TYPE);
    }

    public static <T extends Activity> RegSupplier<T> registerActivity(ResourceLocation name, Supplier<T> activity) {
        return register(name, activity, Registries.ACTIVITY);
    }

    public static RegSupplier<Activity> registerActivity(ResourceLocation name) {
        return registerActivity(name, () -> new Activity(name.getPath()));
    }

    public static <T extends Schedule> RegSupplier<T> registerSchedule(ResourceLocation name, Supplier<T> schedule) {
        return register(name, schedule, Registries.SCHEDULE);
    }

    public static <T extends MemoryModuleType<?>> RegSupplier<T> registerMemoryModule(ResourceLocation name, Supplier<T> memory) {
        return register(name, memory, Registries.MEMORY_MODULE_TYPE);
    }

    public static <U> RegSupplier<MemoryModuleType<U>> registerMemoryModule(ResourceLocation name, @Nullable Codec<U> codec) {
        return register(name, () -> new MemoryModuleType<>(Optional.ofNullable(codec)), Registries.MEMORY_MODULE_TYPE);
    }

    public static <T extends RecipeSerializer<?>> RegSupplier<T> registerRecipeSerializer(ResourceLocation name, Supplier<T> recipe) {
        return register(name, recipe, Registries.RECIPE_SERIALIZER);
    }

    @PlatformImpl
    public static <T extends CraftingRecipe> RegSupplier<RecipeSerializer<T>> registerSpecialRecipe(ResourceLocation name, SimpleCraftingRecipeSerializer.Factory<T> factory) {
        throw new AssertionError();
    }

    public static <T extends Recipe<?>> Supplier<RecipeType<T>> registerRecipeType(ResourceLocation name) {
        return RegHelper.register(name, () -> {
            String id = name.toString();
            return new RecipeType<>() {
                @Override
                public String toString() {
                    return id;
                }
            };
        }, Registries.RECIPE_TYPE);
    }


    public static <T extends BlockEntityType<E>, E extends BlockEntity> RegSupplier<T> registerBlockEntityType(ResourceLocation name,
                                                                                                               Supplier<T> blockEntity) {
        return register(name, blockEntity, Registries.BLOCK_ENTITY_TYPE);
    }

    public static <E extends BlockEntity> RegSupplier<BlockEntityType<E>> registerBlockEntityType(
            ResourceLocation name, BiFunction<BlockPos, BlockState, E> blockEntitySupplier, Block... blocks) {
        return registerBlockEntityType(name, () -> PlatHelper.newBlockEntityType(blockEntitySupplier::apply, blocks));
    }

    @SafeVarargs
    public static <E extends BlockEntity> RegSupplier<BlockEntityType<E>> registerBlockEntityType(
            ResourceLocation name, BiFunction<BlockPos, BlockState, E> blockEntitySupplier, Supplier<? extends Block>... blocks) {
        return registerBlockEntityType(name, () -> PlatHelper.newBlockEntityType(blockEntitySupplier::apply,
                Arrays.stream(blocks).map(Supplier::get).toArray(Block[]::new)));
    }

    public static <A> Registry<A> registerRegistry(ResourceLocation key, boolean synced) {
        return registerRegistry(ResourceKey.createRegistryKey(key), synced);
    }

    @PlatformImpl
    public static <A> Registry<A> registerRegistry(ResourceKey<Registry<A>> key, boolean synced) {
        throw new AssertionError();
    }

    //give null network codec for no syncing
    @Deprecated(forRemoval = true)
    public static <A extends WorldSavedData> WorldSavedDataType<A> registerWorldSavedData(
            ResourceLocation key, Function<ServerLevel, A> constructor,
            Codec<A> codec, @Nullable StreamCodec<? super RegistryFriendlyByteBuf, A> networkCodec) {
        return registerWorldSavedData(key, constructor, codec, networkCodec, false);
    }

    @Deprecated(forRemoval = true)
    public static <A extends WorldSavedData> WorldSavedDataType<A> registerWorldSavedData(
            ResourceLocation key, Function<ServerLevel, A> constructor,
            Codec<A> codec, @Nullable StreamCodec<? super RegistryFriendlyByteBuf, A> networkCodec, boolean perLevel) {
        return  registerWorldSavedData(key, constructor, () -> codec, networkCodec == null ? null : () -> networkCodec, perLevel);
    }

    public static <A extends WorldSavedData> WorldSavedDataType<A> registerWorldSavedData(
            ResourceLocation key, Function<ServerLevel, A> constructor,
            Supplier<Codec<A>> codec, @Nullable Supplier<StreamCodec<? super RegistryFriendlyByteBuf, A>> networkCodec) {
        return registerWorldSavedData(key, constructor, codec, networkCodec, false);
    }

    public static <A extends WorldSavedData> WorldSavedDataType<A> registerWorldSavedData(
            ResourceLocation key, Function<ServerLevel, A> constructor,
            Supplier<Codec<A>> codec, @Nullable Supplier<StreamCodec<? super RegistryFriendlyByteBuf, A>> networkCodec, boolean perLevel) {
        WorldSavedDataType<A> instance = new WorldSavedDataType<>(key, constructor,codec,networkCodec,
                perLevel ? WorldSavedDataType.Scope.PER_LEVEL : WorldSavedDataType.Scope.SINGLE_OVERWORLD);
        register(key, () -> instance, MoonlightRegistry.WORLD_SAVED_DATA_TYPE_REGISTRY.key());
        return instance;
    }


    public static RegSupplier<SimpleParticleType> registerParticle(ResourceLocation name) {
        return register(name, PlatHelper::newSimpleParticle, Registries.PARTICLE_TYPE);
    }

    public static <T extends ParticleOptions> RegSupplier<ParticleType<T>> registerParticle(
            ResourceLocation name, MapCodec<T> codec, StreamCodec<RegistryFriendlyByteBuf, T> streamCodec) {
        return register(name, () -> PlatHelper.newParticle(codec, streamCodec, false), Registries.PARTICLE_TYPE);
    }

    public static <T extends ParticleOptions> RegSupplier<ParticleType<T>> registerParticle(
            ResourceLocation name,
            boolean overrideLimiter,
            Function<ParticleType<T>, MapCodec<T>> codecGetter,
            Function<ParticleType<T>, StreamCodec<? super RegistryFriendlyByteBuf, T>> streamCodecGetter
    ) {
        return register(name, () -> PlatHelper.newParticle(codecGetter, streamCodecGetter, overrideLimiter),
                Registries.PARTICLE_TYPE);
    }

    public static <T extends LootItemFunction> RegSupplier<LootItemFunctionType<T>> registerLootFunction(
            ResourceLocation name, MapCodec<T> codec) {
        return register(name, () -> new LootItemFunctionType<>(codec), Registries.LOOT_FUNCTION_TYPE);
    }

    //TODO: change to supplier
    public static <T extends Entity> RegSupplier<EntityType<T>> registerEntityType(ResourceLocation name, EntityType.Builder<T> builder) {
        return register(name, () -> builder.build(name.getPath()), Registries.ENTITY_TYPE);
    }

    @Deprecated(forRemoval = true)
    public static <T extends Entity> RegSupplier<EntityType<T>> registerEntityType(ResourceLocation name, Supplier<EntityType<T>> type) {
        return register(name, type, Registries.ENTITY_TYPE);
    }


    @Deprecated(forRemoval = true)
    public static <T extends Entity> RegSupplier<EntityType<T>> registerEntityType(ResourceLocation name, EntityType.EntityFactory<T> factory,
                                                                                   MobCategory category, float width, float height) {
        return registerEntityType(name, factory, category, width, height, 5);
    }

    //not needed?
    @Deprecated(forRemoval = true)
    public static <T extends Entity> RegSupplier<EntityType<T>> registerEntityType(ResourceLocation name, EntityType.EntityFactory<T> factory,
                                                                                   MobCategory category, float width,
                                                                                   float height, int clientTrackingRange) {
        return registerEntityType(name, factory, category, width, height, clientTrackingRange, 3);
    }


    @Deprecated(forRemoval = true)
    @PlatformImpl
    public static <T extends Entity> RegSupplier<EntityType<T>> registerEntityType(ResourceLocation name, EntityType.EntityFactory<T> factory,
                                                                                   MobCategory category, float width, float height,
                                                                                   int clientTrackingRange, int updateInterval) {
        throw new AssertionError();
    }

    public static RegSupplier<ArmorMaterial> registerArmorMaterial(ResourceLocation name, int totalDefense, Supplier<Ingredient> ingredient,
                                                                   int enchValue, Supplier<Holder<SoundEvent>> sound,
                                                                   float toughness, float knockbackResistance) {
        return register(name, () -> new ArmorMaterial(calculateStandardDefence(totalDefense), enchValue, sound.get(), ingredient,
                List.of(new ArmorMaterial.Layer(name)), toughness, knockbackResistance), Registries.ARMOR_MATERIAL);
    }

    private static EnumMap<ArmorItem.Type, Integer> calculateStandardDefence(int totalDefense) {
        EnumMap<ArmorItem.Type, Integer> defenseMap = new EnumMap<>(ArmorItem.Type.class);

        // Proportions for each armor piece using a Map
        Map<ArmorItem.Type, Double> proportions = new LinkedHashMap<>();
        proportions.put(ArmorItem.Type.CHESTPLATE, 0.41);
        proportions.put(ArmorItem.Type.LEGGINGS, 0.32);
        proportions.put(ArmorItem.Type.HELMET, 0.14);
        proportions.put(ArmorItem.Type.BOOTS, 0.13);

        // Calculate initial (rounded down) values for each piece
        for (Map.Entry<ArmorItem.Type, Double> entry : proportions.entrySet()) {
            ArmorItem.Type type = entry.getKey();
            int defenseValue = (int) (entry.getValue() * totalDefense);
            defenseMap.put(type, defenseValue);
        }

        // Calculate the remainder to distribute
        int remainder = totalDefense - defenseMap.values().stream().mapToInt(Integer::intValue).sum();

        // Distribute the remainder to pieces with room to grow
        while (remainder > 0) {
            for (Map.Entry<ArmorItem.Type, Double> entry : proportions.entrySet()) {
                ArmorItem.Type type = entry.getKey();
                int maxDefense = (int) Math.ceil(entry.getValue() * totalDefense);
                int currentDefense = defenseMap.get(type);
                if (currentDefense < maxDefense) {
                    defenseMap.put(type, currentDefense + 1);
                    remainder--;
                    if (remainder <= 0) break; // Exit if no remainder left
                }
            }
        }
        defenseMap.put(ArmorItem.Type.BODY,
                defenseMap.get(ArmorItem.Type.CHESTPLATE) + defenseMap.get(ArmorItem.Type.BOOTS));
        return defenseMap;
    }


    @Deprecated(forRemoval = true)
    public static void registerCompostable(ItemLike itemLike, float chance) {
        ComposterBlock.COMPOSTABLES.put(itemLike.asItem(), chance);
    }

    @Deprecated(forRemoval = true)
    @PlatformImpl //fabric
    public static void registerItemBurnTime(Item item, int burnTime) {
        throw new AssertionError();
    }

    @PlatformImpl
    public static void registerBlockFlammability(Block item, int igniteOdds, int burnOdds) {
        throw new AssertionError();
    }

    @PlatformImpl
    public static void registerSimpleRecipeCondition(ResourceLocation id, Predicate<String> predicate) {
        throw new AssertionError();
    }

    @PlatformImpl
    public static <T> void registerDataPackRegistry(ResourceKey<Registry<T>> registryKey, Codec<T> codec, @Nullable Codec<T> networkCodec) {
        throw new AssertionError();
    }

    public static <T> ResourceKey<Registry<T>> registerDataPackRegistry(ResourceLocation id, Codec<T> codec, @Nullable Codec<T> networkCodec) {
        ResourceKey<Registry<T>> key = ResourceKey.createRegistryKey(id);
        registerDataPackRegistry(key, codec, networkCodec);
        return key;
    }

    @PlatformImpl
    public static RegSupplier<CreativeModeTab> registerCreativeModeTab(
            ResourceLocation name,
            boolean searchBar,
            List<ResourceLocation> afterTabs, List<ResourceLocation> beforeTabs, Consumer<CreativeModeTab.Builder> configurator
    ) {
        throw new AssertionError();
    }

    private static final List<ResourceLocation> DEFAULT_AFTER_ENTRIES = List.of(CreativeModeTabs.SPAWN_EGGS.location());

    public static RegSupplier<CreativeModeTab> registerCreativeModeTab(ResourceLocation name, Consumer<CreativeModeTab.Builder> configurator) {
        return registerCreativeModeTab(name, false, configurator);
    }

    public static RegSupplier<CreativeModeTab> registerCreativeModeTab(ResourceLocation name, boolean searchBar, Consumer<CreativeModeTab.Builder> configurator) {
        return registerCreativeModeTab(name, searchBar, DEFAULT_AFTER_ENTRIES, List.of(), configurator);
    }

    @PlatformImpl
    public static void addItemsToTabsRegistration(Consumer<ItemToTabEvent> event) {
        throw new AssertionError();
    }


    public interface ItemToTabEvent {

        CreativeModeTab.ItemDisplayParameters getParameters();

        CreativeModeTab getTab();

        void addItems(ResourceKey<CreativeModeTab> tab, @Nullable Predicate<ItemStack> target, boolean after, List<ItemStack> items);

        default void add(ResourceKey<CreativeModeTab> tab, ItemLike... items) {
            addAfter(tab, null, items);
        }

        default void add(ResourceKey<CreativeModeTab> tab, ItemStack... items) {
            addAfter(tab, null, items);
        }

        default void addAfter(ResourceKey<CreativeModeTab> tab, Predicate<ItemStack> target, ItemLike... items) {
            List<ItemStack> stacks = new ArrayList<>();

            for (var i : items) {
                if (i.asItem().getDefaultInstance().isEmpty()) {
                    throw new IllegalStateException("Attempted to add empty item " + i + " to item tabs. It's likely that some mod tried to call asItem before items were registered\");");
                } else stacks.add(i.asItem().getDefaultInstance());
            }
            addItems(tab, target, true, stacks);
        }

        default void addAfter(ResourceKey<CreativeModeTab> tab, Predicate<ItemStack> target, ItemStack... items) {
            addItems(tab, target, true, List.of(items));
        }

        default void addBefore(ResourceKey<CreativeModeTab> tab, Predicate<ItemStack> target, ItemLike... items) {
            List<ItemStack> stacks = new ArrayList<>();
            for (var i : items) {
                if (i.asItem().getDefaultInstance().isEmpty()) {
                    throw new IllegalStateException("Attempted to add empty item " + i + " to item tabs. It's likely that some mod tried to call asItem before items were registered");
                } else stacks.add(i.asItem().getDefaultInstance());
            }
            addItems(tab, target, false, stacks);
        }

        default void addBefore(ResourceKey<CreativeModeTab> tab, Predicate<ItemStack> target, ItemStack... items) {
            addItems(tab, target, false, List.of(items));
        }

        default void remove(ResourceKey<CreativeModeTab> tab, ItemLike... items) {
            remove(tab, stack -> {
                for (ItemLike i : items) {
                    if (stack.is(i.asItem())) {
                        return true;
                    }
                }
                return false;
            });
        }

        default void remove(ResourceKey<CreativeModeTab> tab, ItemStack... items) {
            remove(tab, stack -> {
                for (ItemStack i : items) {
                    if (ItemStack.isSameItemSameComponents(stack, i)) {
                        return true;
                    }
                }
                return false;
            });
        }

        void remove(ResourceKey<CreativeModeTab> tab, Predicate<ItemStack> condition);
    }

    @FunctionalInterface
    public interface AttributeEvent {
        void register(EntityType<? extends LivingEntity> type, AttributeSupplier.Builder builder);
    }

    @PlatformImpl
    public static void addAttributeRegistration(Consumer<AttributeEvent> eventListener) {
        throw new AssertionError();
    }

    @FunctionalInterface
    public interface SpawnPlacementEvent {
        <T extends Mob> void register(EntityType<T> entityType, SpawnPlacementType decoratorType,
                                      Heightmap.Types heightMapType, SpawnPlacements.SpawnPredicate<T> decoratorPredicate);
    }

    @PlatformImpl
    public static void addSpawnPlacementsRegistration(Consumer<SpawnPlacementEvent> eventListener) {
        throw new AssertionError();
    }

    @FunctionalInterface
    public interface CommandRegistration {
        void accept(CommandDispatcher<CommandSourceStack> dispatcher, CommandBuildContext context, Commands.CommandSelection selection);
    }

    @PlatformImpl
    public static void addCommandRegistration(CommandRegistration eventListener) {
        throw new AssertionError();
    }

    public enum VariantType {
        BLOCK(Block::new),
        STAIRS(ModStairBlock::new),
        SLAB(SlabBlock::new),
        WALL(WallBlock::new);
        private final BiFunction<Supplier<Block>, BlockBehaviour.Properties, Block> constructor;

        VariantType(BiFunction<Supplier<Block>, BlockBehaviour.Properties, Block> constructor) {
            this.constructor = constructor;
        }

        VariantType(Function<BlockBehaviour.Properties, Block> constructor) {
            this.constructor = (b, p) -> constructor.apply(p);
        }

        public Block create(BlockBehaviour.Properties properties, @Nullable Supplier<Block> parent) {
            return this.constructor.apply(parent, properties);
        }

        public static void addToTab(ItemToTabEvent event, Map<VariantType, Supplier<Block>> blocks) {
            Map<VariantType, Supplier<Block>> m = new EnumMap<>(blocks);
            event.add(CreativeModeTabs.BUILDING_BLOCKS, m.values().stream().map(Supplier::get).toArray(Block[]::new));
        }

    }

    public static EnumMap<VariantType, Supplier<Block>> registerBaseBlockSet(ResourceLocation baseName, Block parentBlock) {
        return registerBaseBlockSet(baseName, BlockBehaviour.Properties.ofFullCopy(parentBlock));
    }

    /**
     * Registers block, slab and vertical slab
     */
    public static EnumMap<VariantType, Supplier<Block>> registerBaseBlockSet(
            ResourceLocation baseName, BlockBehaviour.Properties properties) {
        return registerBlockSet(new VariantType[]{VariantType.BLOCK, VariantType.SLAB}, baseName, properties);
    }

    public static EnumMap<VariantType, Supplier<Block>> registerReducedBlockSet(ResourceLocation baseName, Block parentBlock) {
        return registerReducedBlockSet(baseName, BlockBehaviour.Properties.ofFullCopy(parentBlock));
    }

    /**
     * Registers block, slab stairs and vertical slab
     */
    public static EnumMap<VariantType, Supplier<Block>> registerReducedBlockSet(
            ResourceLocation baseName, BlockBehaviour.Properties properties) {
        return registerBlockSet(new VariantType[]{VariantType.BLOCK, VariantType.STAIRS, VariantType.SLAB}, baseName, properties);
    }

    public static EnumMap<VariantType, Supplier<Block>> registerFullBlockSet(ResourceLocation baseName,
                                                                             Block parentBlock) {
        return registerFullBlockSet(baseName, BlockBehaviour.Properties.ofFullCopy(parentBlock));
    }

    /**
     * Utility to register a full block set
     *
     * @return registry object map
     */
    public static EnumMap<VariantType, Supplier<Block>> registerFullBlockSet(
            ResourceLocation baseName, BlockBehaviour.Properties properties) {
        return registerBlockSet(VariantType.values(), baseName, properties);
    }

    public static EnumMap<VariantType, Supplier<Block>> registerBlockSet(
            VariantType[] types, ResourceLocation baseName, BlockBehaviour.Properties properties) {

        if (!new ArrayList<>(List.of(types)).contains(VariantType.BLOCK))
            throw new IllegalStateException("Must contain base variant type");

        var block = registerBlock(baseName, () -> VariantType.BLOCK.create(properties, null));
        registerItem(baseName, () -> new BlockItem(block.get(), (new Item.Properties())));

        var m = registerBlockSet(types, block, baseName.getNamespace());
        m.put(VariantType.BLOCK, block);
        return m;
    }

    public static EnumMap<VariantType, Supplier<Block>> registerBlockSet(
            VariantType[] types, RegSupplier<? extends Block> baseBlock, String modId) {

        ResourceLocation baseName = baseBlock.getId();
        EnumMap<VariantType, Supplier<Block>> map = new EnumMap<>(VariantType.class);
        for (VariantType type : types) {
            if (type.equals(VariantType.BLOCK)) continue;
            String name = baseName.getPath();
            name += "_" + type.name().toLowerCase(Locale.ROOT);
            ResourceLocation blockId = ResourceLocation.fromNamespaceAndPath(modId, name);
            var block = registerBlock(blockId, () ->
                    type.create(BlockBehaviour.Properties.ofFullCopy(baseBlock.get()), baseBlock::get));
            registerItem(blockId, () -> new BlockItem(block.get(), new Item.Properties()));
            map.put(type, block);
        }
        return map;
    }

    //same order vanilla puts them in tabs
    private static final List<String> COPPER_PREFIXES = List.of("", "exposed_", "weathered_", "oxidized_",
            "waxed_", "waxed_exposed_", "waxed_weathered_", "waxed_oxidized_");

    /**
     * Registers the 4 weathering stages, then their 4 waxed versions.
     * You still need the oxidizables and waxables data maps for them to actually age and wax
     */
    public static List<RegSupplier<Block>> registerWeatheringCopperBlocks(
            ResourceLocation baseName, Function<BlockBehaviour.Properties, ? extends Block> waxedFactory,
            BiFunction<WeatheringCopper.WeatherState, BlockBehaviour.Properties, ? extends Block> weatheringFactory,
            Function<WeatheringCopper.WeatherState, BlockBehaviour.Properties> propertiesByState) {
        List<RegSupplier<Block>> blocks = new ArrayList<>();
        for (var state : WeatheringCopper.WeatherState.values()) {
            blocks.add(registerBlock(baseName.withPrefix(COPPER_PREFIXES.get(state.ordinal())),
                    () -> weatheringFactory.apply(state, propertiesByState.apply(state))));
        }
        for (var state : WeatheringCopper.WeatherState.values()) {
            blocks.add(registerBlock(baseName.withPrefix(COPPER_PREFIXES.get(state.ordinal() + 4)),
                    () -> waxedFactory.apply(propertiesByState.apply(state))));
        }
        return blocks;
    }

    public static List<RegSupplier<Block>> registerWeatheringCopperBlocksWithItems(
            ResourceLocation baseName, Function<BlockBehaviour.Properties, ? extends Block> waxedFactory,
            BiFunction<WeatheringCopper.WeatherState, BlockBehaviour.Properties, ? extends Block> weatheringFactory,
            Function<WeatheringCopper.WeatherState, BlockBehaviour.Properties> propertiesByState) {
        var blocks = registerWeatheringCopperBlocks(baseName, waxedFactory, weatheringFactory, propertiesByState);
        for (var b : blocks) {
            registerItem(b.getId(), () -> new BlockItem(b.get(), new Item.Properties()));
        }
        return blocks;
    }

    public interface LootInjectEvent {
        ResourceLocation getTable();

        void addTableReference(ResourceLocation targetId);
    }

    /**
     * This uses fabric loot modify event and something equivalent to the old forge loot modift event.
     * It simply adds a loot table reference pool to the target table
     *
     * @param eventListener function that takes in the original table id and spits out the table reference id. Return null for no op
     */
    @PlatformImpl
    public static void addLootTableInjects(Consumer<LootInjectEvent> eventListener) {
        throw new AssertionError();
    }

    // Only relevant on forge
    @PlatformImpl
    public static void registerFireworkRecipe(FireworkExplosion.Shape shape, Item ingredient) {
        throw new AssertionError();
    }

    /**
     * Very hack solution for forge. Call this as soon as your mod is created in its constructor, offering your mod bus
     */
    @Deprecated(forRemoval = true)
    @PlatformImpl
    public static void startRegisteringFor(Object bus) {
        throw new AssertionError();
    }

    public static void addDynamicDispenserBehaviorRegistration(Consumer<DispenserHelper.Event> eventListener) {
        DispenserHelper.addListener(eventListener, DispenserHelper.Priority.NORMAL);
    }

    public static void addDynamicDispenserBehaviorRegistration(Consumer<DispenserHelper.Event> eventListener, DispenserHelper.Priority priority) {
        DispenserHelper.addListener(eventListener, priority);
    }

    /**
     * Call on mod setup. Register a new serializer for your trade
     */
    public static void registerDynamicItemListingSerializer(ResourceLocation id, MapCodec<? extends ModItemListing> trade) {
        ItemListingManager.registerSerializer(id, trade);
    }

    /**
     * Registers a simple special trade
     */
    public static void registerDynamicItemListingSerializer(ResourceLocation id, VillagerTrades.ItemListing instance, int level) {
        ItemListingManager.registerSimple(id, instance, level);
    }

    @PlatformImpl
    public static void registerResourcePackSource(PackType packType, RepositorySource packSource) {
        throw new AssertionError();
    }

    public static void registerResourcePack(PackType packType, Supplier<Pack> packSupplier) {
        if (packSupplier == null) return;
        registerResourcePackSource(packType, loader -> {
            Pack t = packSupplier.get();
            if (t != null) loader.accept(t);
        });
    }

    public static void registerDynamicResourceProvider(DynamicResourcesProvider provider) {
        DynamicResourcesInternals.registerProvider(provider);
        SimplePackProvider packSupplier = provider;

        PackType packType = provider.getPackType();
        if (packType == PackType.CLIENT_RESOURCES) {
            SimplePackProvider maybeMerged = MoonlightClient.mergePackSupplier(provider);
            if (maybeMerged == null) return; //merged, no need to register
            else packSupplier = maybeMerged;
        }
        registerResourcePack(packType, packSupplier::createPack);
    }


    @ApiStatus.NonExtendable
    public interface AttachmentBuilder<A> {

        static <A> AttachmentBuilder<A> create(Supplier<A> initializer) {
            return new AttachmentBuilderImpl<>(initializer);
        }

        /**
         * Declares that attachments should persist between server restarts, using the provided {@link Codec} for
         * (de)serialization.
         *
         * @param codec the codec used for (de)serialization
         * @return the builder
         */
        AttachmentBuilder<A> persistent(Codec<A> codec);

        /**
         * Declares that when a player dies and respawns, the attachments of this type should remain.
         *
         * @return the builder
         */
        AttachmentBuilder<A> copyOnDeath();

        /**
         * Declares that this attachment type may be automatically synchronized with some clients, as determined by {@code syncPredicate}.
         *
         * @param packetCodec   the codec used to serialize the attachment data over the network
         * @param syncPredicate an {@link BiPredicate} determining with which clients to synchronize data
         * @return the builder
         */
        AttachmentBuilder<A> syncWith(StreamCodec<? super RegistryFriendlyByteBuf, A> packetCodec, BiPredicate<Object, ServerPlayer> syncPredicate);

        default AttachmentBuilder<A> syncWith(StreamCodec<? super RegistryFriendlyByteBuf, A> packetCodec) {
            return syncWith(packetCodec, (provider, player) -> true);
        }
    }

    @PlatformImpl
    public static <A, T> IAttachmentType<A, T> registerDataAttachment(ResourceLocation id,
                                                                      Supplier<AttachmentBuilder<A>> config,
                                                                      Class<T> targetClass) {
        throw new AssertionError();
    }

    @Deprecated(forRemoval = true)
    public static <A> IAttachmentType<A, Object> regDataAttachment(ResourceLocation id, Supplier<AttachmentBuilder<A>> config) {
        return registerDataAttachment(id, config, Object.class);
    }

}



