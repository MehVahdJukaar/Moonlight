package net.mehvahdjukaar.moonlight.api.item;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;

/**
 * Use ItemRenderExtension
 */
@Deprecated(forRemoval = true)
public interface IThirdPersonSpecialItemRenderer {

    void renderThirdPersonItem(HumanoidModel<AvatarRenderState> parentModel, AvatarRenderState state, ItemStack stack,
                               HumanoidArm arm, PoseStack poseStack, SubmitNodeCollector submitNodeCollector, int light);
}
