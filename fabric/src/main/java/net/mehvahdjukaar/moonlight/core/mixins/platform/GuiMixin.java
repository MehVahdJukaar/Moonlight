package net.mehvahdjukaar.moonlight.core.mixins.platform;


import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import net.mehvahdjukaar.moonlight.api.client.ItemRenderExtension;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.equipment.Equippable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Gui.class)
public abstract class GuiMixin {
    @Shadow
    @Final
    private Minecraft minecraft;


    @ModifyExpressionValue(method = "extractCameraOverlays", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/player/LocalPlayer;getItemBySlot(Lnet/minecraft/world/entity/EquipmentSlot;)Lnet/minecraft/world/item/ItemStack;"))
    private ItemStack moonlight$renderHelmetOverlay(ItemStack stack, @Local EquipmentSlot slot,
                                                   @Local(argsOnly = true) GuiGraphicsExtractor graphics,
                                                   @Local(argsOnly = true) DeltaTracker deltaTracker) {
        if (slot != EquipmentSlot.HEAD) {
            return stack;
        }
        ItemRenderExtension ext = ItemRenderExtension.get(stack.getItem());
        if (ext != null) {
            Equippable equippable = stack.get(DataComponents.EQUIPPABLE);
            if (equippable != null && equippable.slot() == slot) {
                ext.renderHelmetOverlay(stack, this.minecraft.player, graphics, deltaTracker);
            }
        }
        return stack;
    }
}
