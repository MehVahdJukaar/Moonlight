package net.mehvahdjukaar.moonlight.core.mixins.platform;

import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import net.mehvahdjukaar.moonlight.api.platform.platform.ClientHelperImpl;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;


@Mixin(HumanoidArmorLayer.class)
public abstract class HumanoidArmorLayerMixin<T extends LivingEntity, M extends HumanoidModel<T>, A extends HumanoidModel<T>> extends RenderLayer<T, M> {

    @Shadow
    protected abstract void setPartVisibility(A model, EquipmentSlot slot);

    protected HumanoidArmorLayerMixin(RenderLayerParent<T, M> renderer) {
        super(renderer);
    }

    @ModifyVariable(method = "renderArmorPiece", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/entity/layers/HumanoidArmorLayer;usesInnerModel(Lnet/minecraft/world/entity/EquipmentSlot;)Z"),
            argsOnly = true)
    private A ml$whyNoFabricApi(A model, PoseStack poseStack, MultiBufferSource bufferSource, T entity,
                                  EquipmentSlot slot, int packedLight, A original, @Local ItemStack stack) {
        var extension = ClientHelperImpl.ARMOR_MODEL_EXTENSIONS.get(stack.getItem());
        if (extension == null) {
            return model;
        }
        A custom = (A) extension.getHumanoidArmorModel(entity, stack, slot, model);
        if (custom != model) {
            this.getParentModel().copyPropertiesTo(custom);
            this.setPartVisibility(custom, slot);
        }

        return custom;
    }


}
