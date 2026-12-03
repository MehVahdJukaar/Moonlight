package net.mehvahdjukaar.moonlight.api.platform.configs;

import com.google.gson.JsonElement;
import com.mojang.serialization.Codec;
import net.mehvahdjukaar.candlelight.api.PlatformImpl;
import net.mehvahdjukaar.moonlight.api.events.AfterLanguageLoadEvent;
import net.mehvahdjukaar.moonlight.api.events.MoonlightEventsHelper;
import net.mehvahdjukaar.moonlight.api.platform.PlatHelper;
import net.mehvahdjukaar.moonlight.api.platform.configs.options.ConfigCategory;
import net.mehvahdjukaar.moonlight.api.platform.configs.options.ConfigNode;
import net.mehvahdjukaar.moonlight.api.platform.configs.options.ConfigOption;
import net.mehvahdjukaar.moonlight.api.platform.configs.options.ConfigReloadType;
import net.mehvahdjukaar.moonlight.api.util.TextHelper;
import net.mehvahdjukaar.moonlight.api.util.math.Range;
import net.mehvahdjukaar.moonlight.api.util.math.Vec2i;
import net.mehvahdjukaar.moonlight.core.Moonlight;
import net.mehvahdjukaar.moonlight.core.misc.ConfigLangExporter;
import net.minecraft.core.Registry;
import net.minecraft.core.Vec3i;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.time.LocalTime;
import java.time.MonthDay;
import java.util.*;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.regex.Pattern;

public abstract class ConfigBuilder {

    protected final Map<String, String> translations = new LinkedHashMap<>();
    //keys whose name Moonlight made up rather than the mod, mapped to that name. Moonlight translates those itself, so no mod has to
    private final Map<String, String> moonlightNames = new LinkedHashMap<>();
    protected Runnable changeCallback;
    protected boolean pendingDynamicPacks;

    // comment(...) may come before or after its define(...).
    @Nullable
    private String pendingComment;
    // handed out once only, so a grouped define like defineRange doesn't repeat it for each hidden value it makes
    private boolean pendingCommentForwarded;
    @Nullable
    private CommentTarget lastCommentTarget;
    @Nullable
    private String lastCommentKey;

    private final ConfigCategory uiRoot = new ConfigCategory(Component.empty());
    private final Deque<ConfigCategory> uiStack = new ArrayDeque<>();
    private final Deque<Supplier<Boolean>> gateStack = new ArrayDeque<>();
    protected boolean suppressUi = false;

    private final Map<String, Supplier<Boolean>> featureToggles = new LinkedHashMap<>();
    private static final Map<Supplier<?>, ConfigOption.BooleanOption> BOOLEAN_ROWS =
            Collections.synchronizedMap(new IdentityHashMap<>());
    private final List<PendingDependency> pendingDependencies = new ArrayList<>();
    private final Deque<String> categoryPath = new ArrayDeque<>();

    public static final String FEATURE_TOGGLE_NAME = "enabled";

    protected boolean writeObjectsAsJson = false;
    private boolean descriptionPanel = false;

    protected ConfigReloadType pendingReload = ConfigReloadType.NONE;

    @Nullable
    private ResourceLocation pendingIcon;
    @Nullable
    private ResourceLocation pendingImage;

    @FunctionalInterface
    protected interface CommentTarget {
        void applyComment(String rawComment);
    }

    @PlatformImpl
    public static ConfigBuilder create(ResourceLocation name, ConfigType type) {
        throw new AssertionError();
    }

    public static ConfigBuilder create(String modId, ConfigType type) {
        return create(ResourceLocation.fromNamespaceAndPath(modId, type.getDefaultName()), type);
    }

    private final ResourceLocation name;
    protected final ConfigType type;

    protected ConfigBuilder(ResourceLocation name, ConfigType type) {
        this.name = name;
        this.type = type;
        this.uiStack.push(this.uiRoot);
        this.gateStack.push(() -> true);
        Consumer<AfterLanguageLoadEvent> consumer = e -> {
            ConfigLangExporter.pruneInDev(name.getNamespace());
            moonlightNames.forEach((key, rawName) -> {
                String shared = e.getEntry(moonlightNamedKey(rawName));
                if (shared != null) e.addEntry(key, shared);
            });
            if (e.isDefault()) translations.forEach(e::addEntry);
        };
        MoonlightEventsHelper.addListener(consumer, AfterLanguageLoadEvent.class);
        Moonlight.addDependent(name.getNamespace());
    }

    public final ModConfigHolder build(boolean collectTranslations) {
        flushPendingComment(); // a trailing after-comment has no define to claim it
        ModConfigHolder holder = buildHolder();
        holder.setFeatureToggles(getFeatureToggles());
        holder.setDescriptionPanel(this.descriptionPanel);
        if (collectTranslations) {
            holder.setTranslationMap(translations, moonlightNames);
        }
        ConfigLangExporter.exportInDev(name.getNamespace(), translations, moonlightNames);
        return holder;
    }

    public final ModConfigHolder build() {
        return build(false);
    }

    private static String moonlightNamedKey(String name) {
        return "moonlight.config.common." + name;
    }

    protected abstract ModConfigHolder buildHolder();

    public ResourceLocation getName() {
        return name;
    }

    public abstract ConfigBuilder push(String category);

    public abstract ConfigBuilder pop();

    /** Stops moonlight from editing the config lang keys in your en_us.json when running in dev. */
    public <T extends ConfigBuilder> T disableLangExport() {
        ConfigLangExporter.disableFor(name.getNamespace());
        return (T) this;
    }

    /** Stores defineObject values as a json string rather than a native toml object. NeoForge only. */
    public <T extends ConfigBuilder> T writeObjectsAsJson() {
        this.writeObjectsAsJson = true;
        return (T) this;
    }

    @Deprecated(forRemoval = true)
    public <T extends ConfigBuilder> T setWriteJsons() {
        return writeObjectsAsJson();
    }

    /** Marks the next defined value as one that affects dynamic resource/data packs. Sticky until then, like worldReload(). */
    public <T extends ConfigBuilder> T affectsDynamicPacks() {
        this.pendingDynamicPacks = true;
        return (T) this;
    }

    public abstract Supplier<Boolean> define(String name, boolean defaultValue);

    public abstract Supplier<Double> define(String name, double defaultValue, double min, double max);

    public abstract Supplier<Float> define(String name, float defaultValue, float min, float max);

    public abstract Supplier<Integer> define(String name, int defaultValue, int min, int max);

    public Supplier<Integer> defineColor(String name, int defaultValue) {
        return defineColor(name, defaultValue, true);
    }

    /**
     * An int color, edited as a hex field. With hasAlpha it's an ARGB color (#AARRGGBB), without it the alpha is
     * dropped and it's a plain RGB color (#2A77EA).
     */
    public abstract Supplier<Integer> defineColor(String name, int defaultValue, boolean hasAlpha);

    public abstract Supplier<Integer> defineSlider(String name, int defaultValue, int min, int max);

    public abstract Supplier<Double> defineSlider(String name, double defaultValue, double min, double max);

    public abstract Supplier<Float> defineSlider(String name, float defaultValue, float min, float max);

    public abstract Supplier<Double> definePercentage(String name, double defaultValue);

    public abstract Supplier<String> define(String name, String defaultValue, Predicate<Object> validator);

    public Supplier<String> define(String name, String defaultValue) {
        return define(name, defaultValue, STRING_CHECK);
    }

    public Supplier<Pattern> defineRegex(String name, String defaultValue) {
        return new CachedPattern(defineRegexInternal(name, defaultValue));
    }

    protected abstract Supplier<String> defineRegexInternal(String name, String defaultValue);

    protected abstract Supplier<String> defineChoiceInternal(String name, String defaultValue, Predicate<Object> validator,
                                                             Supplier<List<String>> options, @Nullable Function<String, ItemStack> icon);

    public Supplier<String> defineDropdown(String name, String defaultValue, List<String> options) {
        List<String> copy = List.copyOf(options);
        return defineChoiceInternal(name, defaultValue, o -> o instanceof String s && copy.contains(s), () -> copy, null);
    }

    public Supplier<ResourceLocation> defineRegistry(String name, ResourceLocation defaultValue, Registry<?> registry) {
        Supplier<String> handle = defineChoiceInternal(name, defaultValue.toString(), REGISTRY_ID_CHECK,
                () -> registryIds(registry), null);
        return () -> ResourceLocation.parse(handle.get());
    }

    public Supplier<Item> defineItem(String name, ResourceLocation defaultValue) {
        Supplier<String> handle = defineChoiceInternal(name, defaultValue.toString(), REGISTRY_ID_CHECK,
                () -> registryIds(BuiltInRegistries.ITEM),
                id -> new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse(id))));
        return () -> BuiltInRegistries.ITEM.get(ResourceLocation.parse(handle.get()));
    }

    public Supplier<Block> defineBlock(String name, ResourceLocation defaultValue) {
        Supplier<String> handle = defineChoiceInternal(name, defaultValue.toString(), REGISTRY_ID_CHECK,
                () -> registryIds(BuiltInRegistries.BLOCK),
                id -> new ItemStack(BuiltInRegistries.BLOCK.get(ResourceLocation.parse(id)).asItem()));
        return () -> BuiltInRegistries.BLOCK.get(ResourceLocation.parse(handle.get()));
    }

    private static List<String> registryIds(Registry<?> registry) {
        return registry.keySet().stream().map(ResourceLocation::toString).sorted().toList();
    }

    private static List<String> idStrings(List<ResourceLocation> ids) {
        return ids.stream().map(ResourceLocation::toString).toList();
    }

    public static final Predicate<Object> REGISTRY_ID_CHECK = o -> o instanceof String s && ResourceLocation.tryParse(s) != null;

    protected abstract Supplier<List<String>> defineListInternal(String name, List<String> defaultValue,
                                                                 Predicate<Object> entryValidator,
                                                                 Supplier<List<String>> options,
                                                                 @Nullable Function<String, ItemStack> icon);

    public Supplier<List<String>> defineList(String name, List<String> defaultValue, List<String> options) {
        List<String> copy = List.copyOf(options);
        return defineListInternal(name, defaultValue, o -> o instanceof String s && copy.contains(s), () -> copy, null);
    }

    /**
     * Like defineList, but the suggestions are read lazily, so options that only exist later (after registration for
     * instance) still show up. Entries aren't limited to them: anything entryValidator accepts is kept, so regex
     * patterns or ids that aren't loaded yet don't get dropped.
     */
    public Supplier<List<String>> defineSuggestionList(String name, List<String> defaultValue,
                                                       Supplier<List<String>> suggestions,
                                                       Predicate<Object> entryValidator,
                                                       @Nullable Function<String, ItemStack> icon) {
        return defineListInternal(name, defaultValue, entryValidator, suggestions, icon);
    }

    public Supplier<List<ResourceLocation>> defineRegistryList(String name, List<ResourceLocation> defaultValue, Registry<?> registry) {
        Supplier<List<String>> handle = defineListInternal(name, idStrings(defaultValue), REGISTRY_ID_CHECK,
                () -> registryIds(registry), null);
        return () -> handle.get().stream().map(ResourceLocation::parse).toList();
    }

    public Supplier<List<Item>> defineItemList(String name, List<ResourceLocation> defaultValue) {
        Supplier<List<String>> handle = defineListInternal(name, idStrings(defaultValue), REGISTRY_ID_CHECK,
                () -> registryIds(BuiltInRegistries.ITEM),
                id -> new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse(id))));
        return () -> handle.get().stream().map(id -> BuiltInRegistries.ITEM.get(ResourceLocation.parse(id))).toList();
    }

    public Supplier<List<Block>> defineBlockList(String name, List<ResourceLocation> defaultValue) {
        Supplier<List<String>> handle = defineListInternal(name, idStrings(defaultValue), REGISTRY_ID_CHECK,
                () -> registryIds(BuiltInRegistries.BLOCK),
                id -> new ItemStack(BuiltInRegistries.BLOCK.get(ResourceLocation.parse(id)).asItem()));
        return () -> handle.get().stream().map(id -> BuiltInRegistries.BLOCK.get(ResourceLocation.parse(id))).toList();
    }

    private static class CachedPattern implements Supplier<Pattern> {
        private final Supplier<String> source;
        private String cachedSource;
        private Pattern cached;

        private CachedPattern(Supplier<String> source) {
            this.source = source;
        }

        @Override
        public Pattern get() {
            String s = source.get();
            if (cached == null || !s.equals(cachedSource)) {
                cachedSource = s;
                // validated on write, but a hand-edited file could still be invalid: fall back to a literal match
                try {
                    cached = Pattern.compile(s);
                } catch (Exception e) {
                    cached = Pattern.compile(Pattern.quote(s));
                }
            }
            return cached;
        }
    }

    public <T extends String> Supplier<List<String>> define(String name, List<? extends T> defaultValue) {
        return define(name, defaultValue, s -> true);
    }

    @Nullable
    public String currentCategory() {
        return this.categoryPath.peekLast();
    }

    @Nullable
    public String parentCategory() {
        if (this.categoryPath.size() < 2) return null;
        var it = this.categoryPath.descendingIterator();
        it.next();
        return it.next();
    }

    public abstract <T extends String> Supplier<List<String>> define(String name, List<? extends T> defaultValue, Predicate<Object> predicate);

    public abstract <V extends Enum<V>> Supplier<V> define(String name, V defaultValue);

    public abstract <T> Supplier<T> defineObject(String name, Supplier<T> defaultSupplier, Codec<T> codec);

    public <T> Supplier<List<T>> defineObjectList(String name, Supplier<List<T>> defaultSupplier, Codec<T> codec) {
        return defineObject(name, defaultSupplier, codec.listOf());
    }

    //TODO: remove
    //binary compat, released mods call these with a guava supplier
    public <T> Supplier<T> defineObject(String name, com.google.common.base.Supplier<T> defaultSupplier, Codec<T> codec) {
        return defineObject(name, (Supplier<T>) defaultSupplier, codec);
    }

    //TODO: remove
    public <T> Supplier<List<T>> defineObjectList(String name, com.google.common.base.Supplier<List<T>> defaultSupplier, Codec<T> codec) {
        return defineObjectList(name, (Supplier<List<T>>) defaultSupplier, codec);
    }

    public Supplier<Map<String, String>> defineMap(String name, Map<String, String> def) {
        return defineObject(name, () -> def, Codec.unboundedMap(Codec.STRING, Codec.STRING));
    }

    public Supplier<Map<ResourceLocation, ResourceLocation>> defineIDMap(String name, Map<ResourceLocation, ResourceLocation> def) {
        return defineObject(name, () -> def, Codec.unboundedMap(ResourceLocation.CODEC, ResourceLocation.CODEC));
    }

    public abstract Supplier<JsonElement> defineJson(String name, JsonElement defaultValue);

    public abstract Supplier<JsonElement> defineJson(String name, Supplier<JsonElement> defaultValue);

    public <T> Supplier<T> defineBean(String name, T defaultValue) {
        @SuppressWarnings("unchecked")
        Class<T> type = (Class<T>) defaultValue.getClass();
        this.push(name);
        try {
            return ConfigBeans.define(this, type, defaultValue);
        } finally {
            this.pop();
        }
    }


    public Supplier<ResourceLocation> define(String name, ResourceLocation defaultValue) {
        Supplier<String> handle = define(name, defaultValue.toString(), REGISTRY_ID_CHECK);
        return () -> ResourceLocation.parse(handle.get());
    }

    public Component description(String name) {
        return Component.translatable(translationKey(name));
    }

    public Component tooltip(String name) {
        return Component.translatable(tooltipKey(name));
    }

    public String tooltipKey(String name) {
        return translationKey(name) + ".description";
    }

    public String translationKey(String name) {
        String key = this.name.getNamespace() + ".configuration";
        String category = currentCategory();
        if (category != null) key += "." + category;
        return name.isEmpty() ? key : key + "." + name;
    }

    public ConfigBuilder comment(String comment) {
        // a new comment means the previous one had no define of its own, so it was an "after" comment: flush it first
        if (this.pendingComment != null) applyComment(this.pendingComment);
        this.pendingComment = comment;
        this.pendingCommentForwarded = false;
        return this;
    }

    public ConfigBuilder comment(String... comment) {
        return comment(String.join("\n", comment));
    }

    /**
     * Shows option comments in a side panel. Alternative look for the config screen
     */
    public ConfigBuilder enableSidePanel() {
        this.descriptionPanel = true;

        return this;
    }

    public ConfigBuilder icon(ResourceLocation id) {
        this.pendingIcon = id;
        return this;
    }

    public ConfigBuilder icon(String id) {
        return icon(id.indexOf(':') >= 0
                ? ResourceLocation.parse(id)
                : ResourceLocation.fromNamespaceAndPath(this.name.getNamespace(), id));
    }

    /**
     * Picture shown above the next option or category description. Full texture path, not an atlas sprite.
     * Only visible with enableDescriptionPanel()
     */
    public ConfigBuilder image(ResourceLocation texture) {
        this.pendingImage = texture;

        return this;
    }

    public ConfigBuilder image(String texture) {
        return image(texture.indexOf(':') >= 0
                ? ResourceLocation.parse(texture)
                : ResourceLocation.fromNamespaceAndPath(this.name.getNamespace(), texture));
    }


    private record PendingDependency(Supplier<Boolean> value, ConfigOption.BooleanOption row) {
    }

    /**
     * Makes the next feature() or mainFeature() depend on other config values
     */
    @SafeVarargs
    public final ConfigBuilder dependsOn(Supplier<Boolean>... others) {
        for (Supplier<Boolean> other : others) {
            ConfigOption.BooleanOption row = BOOLEAN_ROWS.get(other);
            if (row == null) {
                if (PlatHelper.isDev()) {
                    throw new IllegalArgumentException("dependsOn() takes a boolean config value that was already " +
                            "defined in this config or in one built before it");
                }
                continue;
            }
            this.pendingDependencies.add(new PendingDependency(other, row));
        }
        return this;
    }

    private List<PendingDependency> pollDependencies() {
        if (this.pendingDependencies.isEmpty()) return List.of();
        List<PendingDependency> deps = List.copyOf(this.pendingDependencies);
        this.pendingDependencies.clear();
        return deps;
    }

    private static Supplier<Boolean> effectiveToggle(Supplier<Boolean> raw, Supplier<Boolean> ancestor,
                                                     List<PendingDependency> dependencies) {
        if (dependencies.isEmpty()) return () -> raw.get() && ancestor.get();
        List<Supplier<Boolean>> required = dependencies.stream().map(PendingDependency::value).toList();
        return () -> raw.get() && ancestor.get() && required.stream().allMatch(s -> Boolean.TRUE.equals(s.get()));
    }

    protected void flushPendingComment() {
        if (this.suppressUi) return;
        if (this.pendingComment != null) {
            applyComment(this.pendingComment);
            this.pendingComment = null;
        }
    }

    @Nullable
    protected String pollCommentToForward() {
        if (this.pendingComment != null && !this.pendingCommentForwarded) {
            this.pendingCommentForwarded = true;
            return this.pendingComment;
        }
        return null;
    }

    public ConfigBuilder pop(int count) {
        for (int i = 0; i < count; i++) pop();
        return this;
    }

    @Deprecated(forRemoval = true)
    public ConfigBuilder translation(String translationKey) {
        return this;
    }

    private void applyComment(String rawComment) {
        if (this.lastCommentKey != null) this.translations.put(this.lastCommentKey, rawComment);
        if (this.lastCommentTarget != null) this.lastCommentTarget.applyComment(rawComment);
        this.lastCommentTarget = null;
        this.lastCommentKey = null;
    }

    protected void noteDefined(String name, @Nullable ConfigNode uiNode, @Nullable Consumer<String> rawCommentSink) {
        if (this.suppressUi) return;
        String key = this.tooltipKey(name);
        Component description = Component.translatable(key);
        this.lastCommentKey = key;
        this.lastCommentTarget = raw -> {
            if (uiNode != null) uiNode.setDescription(description);
            if (rawCommentSink != null) rawCommentSink.accept(raw);
        };
        if (this.pendingComment != null) {
            applyComment(this.pendingComment);
            this.pendingComment = null;
        }
        if (this.pendingIcon != null && uiNode != null) {
            uiNode.setIcon(this.pendingIcon);
            this.pendingIcon = null;
        }
        if (this.pendingImage != null && uiNode != null) {
            uiNode.setImage(this.pendingImage);
            pendingImage = null;
        }
    }

    protected void enterCategory(String category) {
        this.categoryPath.addLast(category);
        putName(this.translationKey(""), category);
        this.pendingComment = null;
        this.pendingCommentForwarded = false;
        if (this.suppressUi) return;
        ConfigCategory cat = new ConfigCategory(Component.translatable(translationKey("")));
        if (this.pendingIcon != null) {
            cat.setIcon(this.pendingIcon);
            this.pendingIcon = null;
        }
        if (this.pendingImage != null) {
            cat.setImage(this.pendingImage);
            this.pendingImage = null;
        }
        this.uiStack.peek().add(cat);
        this.uiStack.push(cat);
        this.gateStack.push(this.gateStack.peek()); // inherited until a feature() narrows it
    }

    protected void exitCategory() {
        this.categoryPath.pollLast();
        if (this.suppressUi) return;
        this.uiStack.pop();
        this.gateStack.pop();
    }

    protected String currentCategoryPath() {
        return String.join(".", this.categoryPath);
    }

    /**
     * Adds the current category's on/off toggle. The returned supplier is true only when this toggle and every parent
     * one are on. Nothing is rewritten on disk: turning a parent off just makes the children read false.
     */
    public Supplier<Boolean> mainFeature(boolean defaultEnabled) {
        ConfigCategory cat = this.uiStack.peek();
        if (cat == this.uiRoot) {
            throw new IllegalStateException("mainFeature() must be called inside a category (use push/pushFeature first), not at the config root");
        }
        if (cat.gate() != null) {
            throw new IllegalStateException("category '" + currentCategory() + "' already has a mainFeature() toggle");
        }
        List<PendingDependency> dependencies = pollDependencies();
        Supplier<Boolean> raw = define(FEATURE_TOGGLE_NAME, defaultEnabled);
        // define() just recorded the matching BooleanOption as this category's last entry: adopt it as the gate row
        List<ConfigNode> entries = cat.entries();
        Supplier<Boolean> ancestor = this.gateStack.peek();
        Supplier<Boolean> effective = effectiveToggle(raw, ancestor, dependencies);
        if (!entries.isEmpty() && entries.getLast() instanceof ConfigOption.BooleanOption bv) {
            cat.setGate(bv);
            // explicit icon(...) wins, else infer from the category name. Mirrored so the category button and the gate row share one icon
            if (bv.icon() == null) bv.setIcon(cat.icon() != null ? cat.icon() : inferFeatureIcon(currentCategory()));
            if (cat.icon() == null) cat.setIcon(bv.icon());
            bindFeature(bv, effective, dependencies);
        }
        this.gateStack.pop(); // replace the inherited gate with this category's own
        this.gateStack.push(effective);
        registerFeature(currentCategory(), currentCategoryPath(), effective);
        return effective;
    }

    public Supplier<Boolean> mainFeature() {
        return this.mainFeature(true);
    }


    /**
     * A named on/off feature. Draws as a check/cross switch instead of an ON/OFF button, and the supplier reads false if this
     * one or any parent feature is off. Pair it with icon(), like builder.icon("lever").feature("test_bool", true).
     */
    public Supplier<Boolean> feature(String name, boolean defaultEnabled) {
        List<PendingDependency> dependencies = pollDependencies();
        Supplier<Boolean> raw = define(name, defaultEnabled);
        Supplier<Boolean> ancestor = this.gateStack.peek();
        Supplier<Boolean> effective = effectiveToggle(raw, ancestor, dependencies);
        List<ConfigNode> entries = this.uiStack.peek().entries();
        if (!entries.isEmpty() && entries.getLast() instanceof ConfigOption.BooleanOption bv) {
            bv.setFeature(true);
            if (bv.icon() == null) bv.setIcon(inferFeatureIcon(name));
            bindFeature(bv, effective, dependencies);
        }
        String path = this.categoryPath.isEmpty() ? name : currentCategoryPath() + "." + name;
        registerFeature(name, path, effective);
        return effective;
    }

    public Supplier<Boolean> feature(String name) {
        return feature(name, true);
    }

    public Supplier<Boolean> pushFeature(String name, boolean defaultEnabled) {
        push(name);
        return mainFeature(defaultEnabled);
    }


    @Nullable
    private ResourceLocation inferFeatureIcon(String name) {
        return ResourceLocation.tryBuild(this.name.getNamespace(), name);
    }

    private static void bindFeature(ConfigOption.BooleanOption row, Supplier<Boolean> effective,
                                    List<PendingDependency> dependencies) {
        for (PendingDependency dependency : dependencies) {
            row.addDependency(dependency.row());
        }
        BOOLEAN_ROWS.put(effective, row);
    }

    // keyed by both short name and full dotted path, so a feature can be queried either way
    private void registerFeature(String name, String path, Supplier<Boolean> effective) {
        this.featureToggles.put(name, effective);
        this.featureToggles.put(path, effective);
    }

    protected Map<String, Supplier<Boolean>> getFeatureToggles() {
        return this.featureToggles;
    }

    public Supplier<Boolean> pushFeature(String name) {
        return pushFeature(name, true);
    }

    protected void recordOption(ConfigOption<?> option) {
        if (this.suppressUi) return;
        if (!this.pendingDependencies.isEmpty()) {
            this.pendingDependencies.clear();
            if (PlatHelper.isDev()) {
                throw new IllegalStateException("dependsOn() only applies to feature() and mainFeature()");
            }
        }
        if (option instanceof ConfigOption.BooleanOption bv) BOOLEAN_ROWS.put(bv.handle(), bv);
        this.pendingReload = ConfigReloadType.NONE;
        this.pendingDynamicPacks = false;
        this.uiStack.peek().add(option);
    }

    /** Root of the screen tree. Ready once build() has run. */
    public ConfigCategory getUiRoot() {
        return this.uiRoot;
    }

    public Supplier<Range> defineRange(String name, Range defaultValue, double min, double max) {
        return defineRange(name, defaultValue.min(), defaultValue.max(), min, max);
    }

    public Supplier<Range> defineRange(String name, double defaultMin, double defaultMax, double min, double max) {
        // two doubles nested under `name`, their rows suppressed so the range shows as one combined row
        this.suppressUi = true;
        push(name);
        Supplier<Double> minHandle = define("min", defaultMin, min, max);
        Supplier<Double> maxHandle = define("max", defaultMax, min, max);
        pop();
        this.suppressUi = false;

        putName(this.translationKey(name), name);
        var node = new ConfigOption.RangeOption(
                description(name), null, minHandle, maxHandle,
                new Range(defaultMin, defaultMax), min, max);
        recordOption(node);
        noteDefined(name, node, null);
        return () -> new Range(minHandle.get(), maxHandle.get());
    }

    /** A Vec2 shown as one row of x/y fields, each clamped between min and max. */
    public Supplier<Vec2> defineVec2(String name, Vec2 defaultValue, float min, float max) {
        this.suppressUi = true;
        push(name);
        Supplier<Float> xHandle = define("x", defaultValue.x, min, max);
        Supplier<Float> yHandle = define("y", defaultValue.y, min, max);
        pop();
        this.suppressUi = false;

        putName(this.translationKey(name), name);
        var node = new ConfigOption.Vec2Option(
                description(name), null, xHandle, yHandle, defaultValue, min, max);
        recordOption(node);
        noteDefined(name, node, null);
        return () -> new Vec2(xHandle.get(), yHandle.get());
    }

    /** Integer version of defineVec2. */
    public Supplier<Vec2i> defineVec2i(String name, Vec2i defaultValue, int min, int max) {
        this.suppressUi = true;
        push(name);
        Supplier<Integer> xHandle = define("x", defaultValue.x(), min, max);
        Supplier<Integer> yHandle = define("y", defaultValue.y(), min, max);
        pop();
        this.suppressUi = false;

        putName(this.translationKey(name), name);
        var node = new ConfigOption.Vec2iOption(
                description(name), null, xHandle, yHandle, defaultValue, min, max);
        recordOption(node);
        noteDefined(name, node, null);
        return () -> new Vec2i(xHandle.get(), yHandle.get());
    }

    /** A Vec3 shown as one row of x/y/z fields, each clamped between min and max. */
    public Supplier<Vec3> defineVec3(String name, Vec3 defaultValue, double min, double max) {
        this.suppressUi = true;
        push(name);
        Supplier<Double> xHandle = define("x", defaultValue.x, min, max);
        Supplier<Double> yHandle = define("y", defaultValue.y, min, max);
        Supplier<Double> zHandle = define("z", defaultValue.z, min, max);
        pop();
        this.suppressUi = false;

        putName(this.translationKey(name), name);
        var node = new ConfigOption.Vec3Option(
                description(name), null, xHandle, yHandle, zHandle, defaultValue, min, max);
        recordOption(node);
        noteDefined(name, node, null);
        return () -> new Vec3(xHandle.get(), yHandle.get(), zHandle.get());
    }

    /** A Vec3i shown as one row of x/y/z fields, each clamped between min and max. */
    public Supplier<Vec3i> defineVec3i(String name, Vec3i defaultValue, int min, int max) {
        this.suppressUi = true;
        push(name);
        Supplier<Integer> xHandle = define("x", defaultValue.getX(), min, max);
        Supplier<Integer> yHandle = define("y", defaultValue.getY(), min, max);
        Supplier<Integer> zHandle = define("z", defaultValue.getZ(), min, max);
        pop();
        this.suppressUi = false;

        putName(this.translationKey(name), name);
        var node = new ConfigOption.Vec3iOption(
                description(name), null, xHandle, yHandle, zHandle, defaultValue, min, max);
        recordOption(node);
        noteDefined(name, node, null);
        return () -> new Vec3i(xHandle.get(), yHandle.get(), zHandle.get());
    }

    public Supplier<MonthDay> defineDate(String name, MonthDay defaultValue) {
        this.suppressUi = true;
        push(name);
        Supplier<Integer> monthHandle = define("month", defaultValue.getMonthValue(), 1, 12);
        Supplier<Integer> dayHandle = define("day", defaultValue.getDayOfMonth(), 1, 31);
        pop();
        this.suppressUi = false;

        putName(this.translationKey(name), name);
        var node = new ConfigOption.DateOption(
                description(name), null, monthHandle, dayHandle, defaultValue);
        recordOption(node);
        noteDefined(name, node, null);
        return () -> ConfigOption.DateOption.of(monthHandle.get(), dayHandle.get());
    }

    public Supplier<LocalTime> defineTime(String name, LocalTime defaultValue) {
        this.suppressUi = true;
        push(name);
        Supplier<Integer> hourHandle = define("hour", defaultValue.getHour(), 0, 23);
        Supplier<Integer> minuteHandle = define("minute", defaultValue.getMinute(), 0, 59);
        pop();
        this.suppressUi = false;

        putName(this.translationKey(name), name);
        var node = new ConfigOption.TimeOption(
                description(name), null, hourHandle, minuteHandle, defaultValue);
        recordOption(node);
        noteDefined(name, node, null);
        return () -> ConfigOption.TimeOption.of(hourHandle.get(), minuteHandle.get());
    }

    public ConfigBuilder onChange(Runnable callback) {
        this.changeCallback = callback;
        return this;
    }

    protected Runnable buildChangeCallback() {
        return this.changeCallback;
    }

    public ConfigBuilder worldReload() {
        this.pendingReload = ConfigReloadType.WORLD_RELOAD;
        return this;
    }

    public ConfigBuilder gameRestart() {
        this.pendingReload = ConfigReloadType.GAME_RESTART;
        return this;
    }

    protected void addTranslationsAndComments(String name) {
        putName(this.translationKey(name), name);
    }

    private void putName(String key, String rawName) {
        this.translations.put(key, TextHelper.getReadableName(rawName));
        if (ConfigLangExporter.BUILTIN_NAMES.contains(rawName)){
            this.moonlightNames.put(key, rawName);
        }
    }

    public static final Predicate<Object> STRING_CHECK = o -> o instanceof String;

    public static final Predicate<Object> REGEX_CHECK = o -> o instanceof String s && ConfigOption.RegexOption.isValidRegex(s);

    public static final Predicate<Object> LIST_STRING_CHECK = o ->
            o instanceof List<?> l && l.stream().allMatch(e -> e instanceof String);

}
