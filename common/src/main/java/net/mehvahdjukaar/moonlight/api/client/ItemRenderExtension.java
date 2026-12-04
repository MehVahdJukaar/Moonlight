package net.mehvahdjukaar.moonlight.api.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.mehvahdjukaar.moonlight.core.misc.IExtendedItem;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.Model;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.client.resources.model.EquipmentClientInfo;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

public interface ItemRenderExtension {

    @Nullable
    static ItemRenderExtension get(Item item) {
        return ((IExtendedItem) item).moonlight$getRenderExtension();
    }

    default void renderHelmetOverlay(ItemStack stack, Player player, GuiGraphicsExtractor guiGraphics, DeltaTracker deltaTracker) {
    }

    /**
     * Custom model for a worn item. Called every frame so cache it!
     *
     * @param original original vanilla armor model
     */
    default Model<?> getHumanoidArmorModel(ItemStack stack, EquipmentClientInfo.LayerType layerType, Model<?> original) {
        return original;
    }

    /**
     * Implement in an item to allow it to be displayed with a custom animation using provided method callback
     * Will be called before the item actually gets rendered
     * You probably want to return UseAnim.NONE in item::getUseAnimation to not have two animations at the same time
     */
    default void animateItemFirstPerson(Player entity, ItemStack stack,InteractionHand hand, HumanoidArm arm, PoseStack poseStack,
                                        float partialTicks,float pitch, float attackAnim, float handHeight) {
    }

    /**
     * Implement if you want to also override the item renderer code, arm included, like vanilla maps do
     *
     * @return true to cancel original item renderer
     */
    default boolean renderFirstPersonItem(AbstractClientPlayer player, ItemStack stack, InteractionHand hand, HumanoidArm arm, PoseStack poseStack,
                                          float partialTicks, float pitch, float attackAnim, float equipAnim,
                                          SubmitNodeCollector submitNodeCollector, int light, ItemInHandRenderer renderer) {
        return false;
    }

    /**
     * Poses the holder arms before the item renders in third person. Called once per arm holding the item, main arm is in state.mainArm.
     * Return ArmPose.SPYGLASS from getUseAnimation to skip the arm bob, or unbob with AnimationUtils.bobModelPart(arm, entity.tickCount, -1.0F)
     */
    default ArmPoseResult poseArm(ItemStack stack, HumanoidModel<?> model, HumanoidRenderState state, HumanoidArm arm) {
        return ArmPoseResult.PASS;
    }

    /**
     * Use this to have more control of how your item is rendered in third person.
     * This is useful for items that should render relative to a body part that is not the hand like spyglass.
     * See ItemInHandLayer or PlayerItemInHandLayer classes for its vanilla default implementations
     * See this as a sort of enhanced third person only ISTER
     * Note that this only works for players (at least for now)
     *
     * @return true to cancel the vanilla item rendering
     */
    default boolean renderThirdPersonItem(HumanoidModel<AvatarRenderState> parentModel, AvatarRenderState state, ItemStack stack,
                                          HumanoidArm arm, PoseStack poseStack, SubmitNodeCollector submitNodeCollector, int light) {
        return false;
    }

    enum ArmPoseResult {

        /** Not handled, vanilla poses this arm. */
        PASS,
        HANDLED,
        /** This call posed both arms; the other arm is not posed at all, not even by vanilla. */
        HANDLED_BOTH_ARMS
    }
}
