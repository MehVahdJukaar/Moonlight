package net.mehvahdjukaar.moonlight.platform;


import net.mehvahdjukaar.moonlight.core.client.config.MoonlightConfigSelectScreen;
import net.mehvahdjukaar.moonlight.api.client.ItemRenderExtension;
import net.mehvahdjukaar.moonlight.api.client.texture_renderer.DynamicTextureRenderer;
import net.mehvahdjukaar.moonlight.api.map.client.MapDecorationClientManager;
import net.mehvahdjukaar.moonlight.api.entity.IControllableVehicle;
import net.mehvahdjukaar.moonlight.api.misc.SidedInstance;
import net.mehvahdjukaar.moonlight.api.misc.fake_level.FakeLevelManager;
import net.mehvahdjukaar.moonlight.api.platform.PlatHelper;
import net.mehvahdjukaar.moonlight.api.platform.configs.ModConfigHolder;
import net.mehvahdjukaar.moonlight.api.platform.configs.platform.NeoforgeConfigBridge;
import net.mehvahdjukaar.moonlight.core.client.config.ModsTilesScreen;
import net.mehvahdjukaar.moonlight.core.ClientConfigs;
import net.mehvahdjukaar.moonlight.core.MoonlightClient;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.model.Model;
import net.minecraft.client.resources.model.EquipmentClientInfo;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.crafting.RecipeMap;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModList;
import net.neoforged.fml.event.lifecycle.FMLLoadCompleteEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.RecipesReceivedEvent;
import net.neoforged.neoforge.client.event.TextureAtlasStitchedEvent;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

import java.util.HashSet;
import java.util.Set;

public class MoonlightForgeClient {

    private static RecipeMap syncedRecipes = RecipeMap.EMPTY;

    public static void init(IEventBus modEventBus) {
        modEventBus.addListener(MoonlightForgeClient::afterLoad);
        //after other mods registered theirs
        modEventBus.addListener(EventPriority.LOWEST, MoonlightForgeClient::registerItemExtensions);
        modEventBus.addListener(EventPriority.LOWEST, MoonlightForgeClient::onTextureStitch);
        NeoForge.EVENT_BUS.addListener(MoonlightForgeClient::onPlayerLoggedOut);
        //before jei starts
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, MoonlightForgeClient::onRecipesReceived);
        NeoForge.EVENT_BUS.addListener(MoonlightForgeClient::onInputUpdate);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, MoonlightForgeClient::itemTooltipEvent);
    }

    public static void registerItemExtensions(RegisterClientExtensionsEvent event) {
        for (Item item : BuiltInRegistries.ITEM) {
            ItemRenderExtension renderer = ItemRenderExtension.get(item);
            if (renderer == null) continue;
            event.registerItem(new IClientItemExtensions() {
                @Override
                public void renderFirstPersonOverlay(ItemStack stack, EquipmentSlot equipmentSlot, Player player, GuiGraphicsExtractor guiGraphics, DeltaTracker deltaTracker) {
                    if (equipmentSlot == EquipmentSlot.HEAD) {
                        renderer.renderHelmetOverlay(stack, player, guiGraphics, deltaTracker);
                    }
                }

                @Override
                public Model getHumanoidArmorModel(ItemStack itemStack, EquipmentClientInfo.LayerType layerType, Model original) {
                    return renderer.getHumanoidArmorModel(itemStack, layerType, original);
                }
            }, item);
        }
    }

    public static void onPlayerLoggedOut(ClientPlayerNetworkEvent.LoggingOut event) {
        FakeLevelManager.invalidateAll(true);
        syncedRecipes = RecipeMap.EMPTY;
        DynamicTextureRenderer.clearCache();
        MapDecorationClientManager.clearCache();
        var player = event.getPlayer();
        if (player != null) SidedInstance.clearAll(player.registryAccess());
    }

    public static RecipeMap getSyncedRecipes(){
        return syncedRecipes;
    }

    public static void onRecipesReceived(RecipesReceivedEvent event) {
        RecipeMap received = event.getRecipeMap();
        if (!received.values().isEmpty()) syncedRecipes = received;
    }

    public static void itemTooltipEvent(ItemTooltipEvent event) {
        MoonlightClient.onItemTooltip(event.getItemStack(), event.getContext(), event.getFlags(), event.getToolTip());
    }

    public static void afterLoad(FMLLoadCompleteEvent event) {
        Set<String> registered = new HashSet<>();
        ModList modList = ModList.get();
        for (var config : ModConfigHolder.getTrackedHolders()) {
            String modId = config.getModId();
            if (!registered.add(modId)) continue;
            modList.getModContainerById(modId).ifPresent(c ->
                    c.registerExtensionPoint(IConfigScreenFactory.class, (container, parent) -> {
                        //list every config registered for this mod (common, client, ...); opens the single one directly
                        //the toggle can flip after startup, and holder.makeScreen would call back into this factory
                        var screen = ClientConfigs.CUSTOM_CONFIG_SCREEN.get() ? MoonlightConfigSelectScreen.create(modId, parent, null) : null;
                        return screen != null ? screen : new ConfigurationScreen(container, parent);
                    }));
        }

        if (!ClientConfigs.CUSTOM_CONFIG_SCREEN.get()) return;

        //add one that request it
        for (String modId : PlatHelper.getInstalledMods()) {
            if (registered.contains(modId) || !ModsTilesScreen.asksForNativeScreen(modId)) continue;
            modList.getModContainerById(modId).ifPresent(c -> {
                IConfigScreenFactory old = c.getCustomExtension(IConfigScreenFactory.class).orElse(null);
                c.registerExtensionPoint(IConfigScreenFactory.class, (container, parent) -> {
                    var screen = NeoforgeConfigBridge.createScreen(modId, parent, null);
                    if (screen != null) return screen;
                    return old != null ? old.createScreen(container, parent) : new ConfigurationScreen(container, parent);
                });
            });
        }
    }

    public static void onTextureStitch(TextureAtlasStitchedEvent event) {
        MoonlightClient.afterTextureReload();
    }

    public static void onInputUpdate(MovementInputUpdateEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) {
            Entity riddenEntity = mc.player.getVehicle();
            if (riddenEntity instanceof IControllableVehicle listener) {
                Input keyPresses = event.getInput().keyPresses;
                listener.onInputUpdate(keyPresses.left(), keyPresses.right(),
                        keyPresses.forward(), keyPresses.backward(),
                        mc.options.keySprint.isDown(), keyPresses.jump());
            }
        }
    }


}