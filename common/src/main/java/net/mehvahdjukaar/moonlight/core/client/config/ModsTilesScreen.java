package net.mehvahdjukaar.moonlight.core.client.config;

import com.mojang.blaze3d.platform.InputConstants;
import net.mehvahdjukaar.moonlight.api.client.gui.Icon;
import net.mehvahdjukaar.moonlight.api.client.gui.misc.ConfigGuiColors;
import net.mehvahdjukaar.moonlight.api.client.gui.GuiHelper;
import net.mehvahdjukaar.moonlight.api.client.gui.ModIconCache;
import net.mehvahdjukaar.moonlight.api.client.gui.MoonlightIcons;
import net.mehvahdjukaar.moonlight.api.client.gui.widget.SearchBoxWidget;
import net.mehvahdjukaar.moonlight.api.client.gui.widget.IconButton;
import net.mehvahdjukaar.moonlight.api.platform.ClientHelper;
import net.mehvahdjukaar.moonlight.api.platform.PlatHelper;
import net.mehvahdjukaar.moonlight.api.platform.configs.ModConfigHolder;
import net.mehvahdjukaar.moonlight.core.ClientConfigs;
import net.minecraft.util.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.client.input.MouseButtonEvent;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import static net.mehvahdjukaar.moonlight.core.client.config.ConfigScreenLayout.*;

public class ModsTilesScreen extends Screen {

    private static final List<String> EXTRA_MODS = List.of("polytone", "nautilus_studio");

    private static final int CARD_W = 88;
    private static final int CARD_PAD = 9;        // equal padding above the icon and below the last text line
    private static final int ICON_TEXT_GAP = 6;
    private static final int NAME_VER_GAP = 2;
    private static final int ICON_SIDE_PAD = 8;
    private static final int CARD_H = CARD_PAD + MOD_ICON_SIZE + ICON_TEXT_GAP + FONT_LINE_HEIGHT + NAME_VER_GAP + FONT_LINE_HEIGHT + CARD_PAD;
    private static final int CARD_GAP = 6;
    private static final int STAR_SIZE = 12;
    private static final int STAR_INSET = 3;
    private static final int CONNECTOR_SIZE = 8;

    private final Screen parent;
    @Nullable
    private final Identifier background;
    private final List<Entry> allEntries = new ArrayList<>();
    private final List<Entry> entries = new ArrayList<>(); // allEntries minus whatever the search filters out
    @Nullable
    private SearchBoxWidget searchBox;
    private String searchQuery = "";

    private double scroll;
    private int maxScroll;
    private int cols, contentTop, contentBottom;

    public ModsTilesScreen(Screen parent, @Nullable Identifier background) {
        super(Component.translatable("gui.moonlight.config.mods_title"));
        this.parent = parent;
        this.background = background;
    }

    private record Entry(String modId, Component name, @Nullable Component version, boolean ours, boolean viaConnector) {
    }

    private static boolean isFavourite(String modId) {
        return ClientConfigs.FAVOURITE_MODS.get().contains(modId);
    }

    private static void toggleFavourite(String modId) {
        List<String> favourites = new ArrayList<>(ClientConfigs.FAVOURITE_MODS.get());
        if (!favourites.remove(modId)) favourites.add(modId);
        ClientConfigs.CONFIG.manuallySetValue(ClientConfigs.FAVOURITE_MODS, favourites);
    }

    private static boolean isOurs(String modId) {
        if (EXTRA_MODS.contains(modId) || asksForNativeScreen(modId)) return true;
        for (ModConfigHolder h : ModConfigHolder.getTrackedHolders()) {
            if (h.getModId().equals(modId)) return true;
        }
        return false;
    }

    public static Set<String> collectConfigurableMods() {
        Set<String> modIds = new LinkedHashSet<>();
        for (ModConfigHolder h : ModConfigHolder.getTrackedHolders()) modIds.add(h.getModId());
        for (String modId : EXTRA_MODS) {
            if (ClientHelper.hasModConfigScreen(modId)) modIds.add(modId);
        }
        boolean convert = ClientConfigs.CONVERT_FOREIGN_CONFIGS.get().isOn();
        boolean showAll = ClientConfigs.SHOW_ALL_MOD_CONFIGS.get();
        for (String modId : PlatHelper.getInstalledMods()) {
            if (asksForNativeScreen(modId)) {
                if (ClientHelper.hasNativeForeignConfig(modId)) modIds.add(modId);
            } else if (showAll && (ClientHelper.hasModConfigScreen(modId) || (convert && ClientHelper.hasNativeForeignConfig(modId)))) {
                modIds.add(modId);
            }
        }
        return modIds;
    }

    //from a gear button: reuses the hub we came from instead of stacking another one on top
    public static Screen openHubFrom(Screen current, @Nullable Identifier background) {
        for (Screen s = current; s != null; s = parentOf(s)) {
            if (s instanceof ModsTilesScreen hub) return hub;
        }
        return new ModsTilesScreen(current, background);
    }

    @Nullable
    private static Screen parentOf(Screen s) {
        if (s instanceof MoonlightConfigScreen c) return c.returnScreen();
        if (s instanceof MoonlightConfigSelectScreen c) return c.parentScreen();
        return null;
    }

    public static boolean openModScreenOrModsScreen(String modId) {
        Screen screen;
        if (modId.isEmpty()) screen = ClientHelper.getModsListScreen(null, null);
        else screen = ModsTilesScreen.configScreenFor(modId, null, null);
        if (screen == null) return false;
        Minecraft mc = Minecraft.getInstance();
        mc.schedule(() -> mc.setScreen(screen));
        return true;
    }

    @Nullable
    public static Screen configScreenFor(String modId, @Nullable Screen parent, @Nullable Identifier background) {
        if (!ClientConfigs.CUSTOM_CONFIG_SCREEN.get()) return ClientHelper.getModConfigScreen(modId, parent);
        Screen s = MoonlightConfigSelectScreen.create(modId, parent, background);
        if (s == null && (asksForNativeScreen(modId) || shouldConvert(modId))) {
            s = ClientHelper.getNativeForeignConfigScreen(modId, parent, background);
        }
        if (s == null) s = ClientHelper.getModConfigScreen(modId, parent);
        return s;
    }

    private static boolean shouldConvert(String modId) {
        return switch (ClientConfigs.CONVERT_FOREIGN_CONFIGS.get()) {
            case NEVER -> false;
            case ALWAYS -> true;
            case GENERIC_ONLY -> ClientHelper.hasOnlyGenericConfigScreen(modId);
        };
    }


    //lets mods opt in without depending on us
    public static boolean asksForNativeScreen(String modId) {
        return Boolean.parseBoolean(PlatHelper.getModProperty(modId, "moonlight_config_screen"));
    }


    @Override
    protected void init() {
        this.allEntries.clear();
        for (String modId : collectConfigurableMods()) {
            String name = PlatHelper.getModName(modId);
            String version = PlatHelper.getModVersion(modId);
            this.allEntries.add(new Entry(modId, Component.literal(name),
                    version == null ? null : Component.literal("v" + version), isOurs(modId), PlatHelper.isLoadedByConnector(modId)));
        }
        sortEntries();

        this.entries.clear();
        this.entries.addAll(this.allEntries);
        computeLayout();
        this.searchBox = this.maxScroll > 0 ? makeSearchBox() : null;
        if (this.searchBox != null) {
            this.addRenderableWidget(this.searchBox);
            this.addRenderableWidget(makeSortButton());
        }
        applyFilter();

        this.addRenderableWidget(new IconButton(this.width / 2 - 154, this.height - 28, 140, 20,
                Component.translatable("gui.moonlight.config.discover_mods"), MoonlightIcons.DISCOVER_MODS,
                b -> this.minecraft.setScreen(new DiscoverModsScreen(this))));
        IconButton openFolder = new IconButton(this.width / 2 - 10, this.height - 28, 20, 20,
                CommonComponents.EMPTY, MoonlightIcons.FOLDER, b -> openConfigFolder());
        openFolder.setTooltip(Tooltip.create(Component.translatable("gui.moonlight.config.open_folder")));
        this.addRenderableWidget(openFolder);
        this.addRenderableWidget(Button.builder(CommonComponents.GUI_BACK, b -> onClose())
                .bounds(this.width / 2 + 14, this.height - 28, 140, 20).build());
    }

    private static void openConfigFolder() {
        Util.getPlatform().openPath(PlatHelper.getGamePath().resolve("config"));
    }

    private SearchBoxWidget makeSearchBox() {
        return new SearchBoxWidget(this.font, (this.width - SearchBoxWidget.WIDTH) / 2, SEARCH_Y, this.searchQuery, query -> {
            this.searchQuery = query;
            this.scroll = 0;
            applyFilter();
        });
    }

    private IconButton makeSortButton() {
        boolean descending = ClientConfigs.MOD_LIST_DESCENDING.get();
        int size = SearchBoxWidget.HEIGHT;
        IconButton sort = new IconButton((this.width + SearchBoxWidget.WIDTH) / 2 + 1, SEARCH_Y, size, size,
                CommonComponents.EMPTY, descending ? MoonlightIcons.SORT_DESCENDING : MoonlightIcons.SORT_ASCENDING, b -> {
            ClientConfigs.CONFIG.manuallySetValue(ClientConfigs.MOD_LIST_DESCENDING, !descending);
            this.rebuildWidgets();
        }).borderless();
        sort.setTooltip(Tooltip.create(Component.translatable(descending
                ? "gui.moonlight.config.sort_descending" : "gui.moonlight.config.sort_ascending")));
        return sort;
    }

    private void sortEntries() {
        Comparator<Entry> byName = Comparator.comparing(e -> e.name().getString(), String.CASE_INSENSITIVE_ORDER);
        if (ClientConfigs.MOD_LIST_DESCENDING.get()) byName = byName.reversed();
        this.allEntries.sort(Comparator.comparing((Entry e) -> isFavourite(e.modId()) ? 0 : 1)
                .thenComparing(byName));
    }

    private void applyFilter() {
        String query = this.searchQuery.trim().toLowerCase(Locale.ROOT);
        this.entries.clear();
        for (Entry e : this.allEntries) {
            if (query.isEmpty() || e.modId().contains(query)
                    || e.name().getString().toLowerCase(Locale.ROOT).contains(query)) {
                this.entries.add(e);
            }
        }
    }

    private void computeLayout() {
        int availWidth = this.width - 2 * GRID_SIDE_MARGIN;
        int maxCols = Math.max(1, (availWidth + CARD_GAP) / (CARD_W + CARD_GAP));
        int count = this.entries.size();
        int rows = (count + maxCols - 1) / maxCols;
        this.cols = rows == 0 ? maxCols : Math.min(maxCols, (count + rows - 1) / rows);
        this.contentTop = HEADER;
        this.contentBottom = this.height - FOOTER;

        int totalHeight = Math.max(0, rows * (CARD_H + CARD_GAP) - CARD_GAP) + 2 * GRID_PAD;
        this.maxScroll = Math.max(0, totalHeight - (this.contentBottom - this.contentTop));
        this.scroll = Mth.clamp(this.scroll, 0, this.maxScroll);
    }

    private int cardX(int i) {
        int cardsInRow = Math.min(this.cols, this.entries.size() - (i / this.cols) * this.cols);
        int rowWidth = cardsInRow * (CARD_W + CARD_GAP) - CARD_GAP;
        return (this.width - rowWidth) / 2 + (i % this.cols) * (CARD_W + CARD_GAP);
    }

    private int cardY(int i) {
        return this.contentTop + GRID_PAD + (i / this.cols) * (CARD_H + CARD_GAP) - (int) this.scroll;
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractBackground(graphics, mouseX, mouseY, partialTick);
        if (this.searchBox == null) {
            GuiHelper.renderHeaderBar(graphics, this.font, this.title, this.width, HEADER);
        } else {
            GuiHelper.renderHeaderBar(graphics, this.width, HEADER);
            graphics.centeredText(this.font, this.title, this.width / 2, TITLE_Y_WITH_SEARCH, ConfigGuiColors.TITLE);
        }
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
        computeLayout();

        GuiHelper.renderListBackground(graphics, contentTop, contentBottom, this.width, this.scroll);

        boolean inViewport = mouseY >= contentTop && mouseY < contentBottom;
        graphics.enableScissor(0, contentTop, this.width, contentBottom);
        for (int i = 0; i < entries.size(); i++) {
            int x = cardX(i), y = cardY(i);
            if (y + CARD_H < contentTop || y > contentBottom) continue;
            boolean hover = inViewport && GuiHelper.isMouseOver(mouseX, mouseY, x, y, CARD_W, CARD_H);
            boolean starHover = hover && isOverStar(mouseX, mouseY, x, y);
            renderCard(graphics, entries.get(i), x, y, hover, starHover);
            if (starHover) {
                graphics.setTooltipForNextFrame(this.font, Component.translatable(isFavourite(entries.get(i).modId())
                        ? "gui.moonlight.config.unfavourite" : "gui.moonlight.config.favourite"), mouseX, mouseY);
            }
        }
        graphics.disableScissor();

        GuiHelper.renderFooterSeparator(graphics, 0, contentBottom, this.width);
        GuiHelper.renderScrollbar(graphics, contentTop, contentBottom, this.width, this.scroll, this.maxScroll);
    }

    private static boolean isOverStar(double mouseX, double mouseY, int cardX, int cardY) {
        return GuiHelper.isMouseOver(mouseX, mouseY, cardX + STAR_INSET, cardY + STAR_INSET, STAR_SIZE, STAR_SIZE);
    }

    private void renderCard(GuiGraphicsExtractor graphics, Entry entry, int x, int y, boolean hover, boolean starHover) {
        graphics.fill(x, y, x + CARD_W, y + CARD_H, hover ? ConfigGuiColors.TILE_BG_HOVER : ConfigGuiColors.TILE_BG);
        int outline = ConfigGuiColors.TILE_OUTLINE;
        if (hover) outline = entry.ours() ? ConfigGuiColors.TILE_OUTLINE_HOVER : ConfigGuiColors.TILE_OUTLINE_HOVER_FOREIGN;
        graphics.outline(x, y, CARD_W, CARD_H, outline);

        int iconX = x + (CARD_W - MOD_ICON_SIZE) / 2;
        int iconY = y + CARD_PAD;
        Icon icon = ModIconCache.get(entry.modId());
        if (icon != null) {
            GuiHelper.renderModIcon(graphics, icon, x + ICON_SIDE_PAD, iconY, CARD_W - 2 * ICON_SIDE_PAD, MOD_ICON_SIZE);
        } else {
            renderFallbackIcon(graphics, entry, iconX, iconY);
        }

        int nameY = iconY + MOD_ICON_SIZE + ICON_TEXT_GAP;
        GuiHelper.renderScrollingTextCentered(graphics, this.font, entry.name(), x + 4, x + CARD_W - 4, nameY, FONT_LINE_HEIGHT, ConfigGuiColors.TEXT);
        if (entry.version() != null) {
            GuiHelper.renderClippedTextCentered(graphics, this.font, entry.version(), x + 4, x + CARD_W - 4, nameY + FONT_LINE_HEIGHT + NAME_VER_GAP, ConfigGuiColors.DESCRIPTION);
        }

        boolean favourite = isFavourite(entry.modId());
        if (favourite || hover) {
            Identifier star = favourite || starHover ? MoonlightIcons.STAR : MoonlightIcons.STAR_EMPTY;
            graphics.blitSprite(RenderPipelines.GUI_TEXTURED, star, x + STAR_INSET, y + STAR_INSET, STAR_SIZE, STAR_SIZE);
        }
        if (entry.viaConnector()) {
            int connectorOffset = (STAR_SIZE - CONNECTOR_SIZE) / 2;
            graphics.blitSprite(RenderPipelines.GUI_TEXTURED, MoonlightIcons.CONNECTOR, x + CARD_W - STAR_SIZE - STAR_INSET + connectorOffset, y + STAR_INSET + connectorOffset, CONNECTOR_SIZE, CONNECTOR_SIZE);
        }
    }

    private void renderFallbackIcon(GuiGraphicsExtractor graphics, Entry entry, int iconX, int iconY) {
        GuiHelper.renderInitialTile(graphics, this.font, entry.name().getString(),
                iconX, iconY, MOD_ICON_SIZE, ConfigGuiColors.TILE_LETTER_ICON_BG,
                ConfigGuiColors.initialLetterColor(entry.modId()), MoonlightIcons.CONFIG);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (maxScroll > 0) {
            this.scroll = Mth.clamp(this.scroll - scrollY * (CARD_H / 2.0), 0, maxScroll);
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double mouseX = event.x(), mouseY = event.y();
        if (event.button() == InputConstants.MOUSE_BUTTON_LEFT && mouseY >= contentTop && mouseY < contentBottom) {
            for (int i = 0; i < entries.size(); i++) {
                int x = cardX(i), y = cardY(i);
                if (GuiHelper.isMouseOver(mouseX, mouseY, x, y, CARD_W, CARD_H)) {
                    String modId = entries.get(i).modId();
                    if (isOverStar(mouseX, mouseY, x, y)) {
                        GuiHelper.playClickSound();
                        toggleFavourite(modId);
                        sortEntries();
                        applyFilter();
                        return true;
                    }
                    Screen s = configScreenFor(modId, this, background);
                    if (s != null) {
                        GuiHelper.playClickSound();
                        this.minecraft.setScreen(s);
                        return true;
                    }
                }
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public void onClose() {
        this.minecraft.setScreen(parent);
    }

}
