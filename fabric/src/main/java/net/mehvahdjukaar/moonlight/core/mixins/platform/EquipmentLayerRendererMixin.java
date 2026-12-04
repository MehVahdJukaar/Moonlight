package net.mehvahdjukaar.moonlight.core.mixins.platform;

import com.llamalad7.mixinextras.sugar.Local;
import net.mehvahdjukaar.moonlight.api.client.ItemRenderExtension;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.layers.EquipmentLayerRenderer;
import net.minecraft.client.resources.model.EquipmentClientInfo;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(EquipmentLayerRenderer.class)
public abstract class EquipmentLayerRendererMixin {

    @ModifyVariable(method = "renderLayers(Lnet/minecraft/client/resources/model/EquipmentClientInfo$LayerType;Lnet/minecraft/resources/ResourceKey;Lnet/minecraft/client/model/Model;Ljava/lang/Object;Lnet/minecraft/world/item/ItemStack;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;ILnet/minecraft/resources/Identifier;II)V",
            at = @At("HEAD"), argsOnly = true)
    private Model<?> ml$customArmorModel(Model<?> model, @Local(argsOnly = true) EquipmentClientInfo.LayerType layerType,
                                        @Local(argsOnly = true) ItemStack stack) {
        ItemRenderExtension ext = ItemRenderExtension.get(stack.getItem());
        if (ext == null) return model;
        Model<?> custom = ext.getHumanoidArmorModel(stack, layerType, model);
        if (custom != model && model instanceof HumanoidModel<?> original && custom instanceof HumanoidModel<?> replacement) {
            copyModelPartProperties(original.head, replacement.head);
            copyModelPartProperties(original.hat, replacement.hat);
            copyModelPartProperties(original.body, replacement.body);
            copyModelPartProperties(original.rightArm, replacement.rightArm);
            copyModelPartProperties(original.leftArm, replacement.leftArm);
            copyModelPartProperties(original.rightLeg, replacement.rightLeg);
            copyModelPartProperties(original.leftLeg, replacement.leftLeg);
        }
        return custom;
    }

    //same as neoforge ClientHooks
    @Unique
    private static void copyModelPartProperties(ModelPart original, ModelPart replacement) {
        replacement.visible = original.visible;
        replacement.x = original.x;
        replacement.y = original.y;
        replacement.z = original.z;
        replacement.xRot = original.xRot;
        replacement.yRot = original.yRot;
        replacement.zRot = original.zRot;
        replacement.xScale = original.xScale;
        replacement.yScale = original.yScale;
        replacement.zScale = original.zScale;
    }
}
