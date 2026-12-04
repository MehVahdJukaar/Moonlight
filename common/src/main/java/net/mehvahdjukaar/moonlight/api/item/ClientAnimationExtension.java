package net.mehvahdjukaar.moonlight.api.item;

import com.mojang.blaze3d.vertex.PoseStack;
import net.mehvahdjukaar.moonlight.api.client.ItemRenderExtension;
import net.mehvahdjukaar.moonlight.api.platform.PlatHelper;
import net.mehvahdjukaar.moonlight.core.Moonlight;
import net.mehvahdjukaar.moonlight.core.misc.IExtendedItem;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.function.Supplier;

/**
 * Use ItemRenderExtension
 */
@Deprecated(forRemoval = true)
public final class ClientAnimationExtension implements ItemRenderExtension {

    @Nullable
    private IFirstPersonAnimationProvider firstPersonAnimation;
    @Nullable
    private IThirdPersonAnimationProvider thirdPersonAnimation;
    @Nullable
    private IFirstPersonSpecialItemRenderer firstPersonRenderer;
    @Nullable
    private IThirdPersonSpecialItemRenderer thirdPersonRenderer;

    /**
     * The supplied object fills every slot whose interface it implements. Does nothing on a dedicated server, where
     * the supplier is never called - pass a lambda so the extension class is only loaded on a physical client.
     */
    public static void attach(Item item, Supplier<Object> extensionSupplier) {
        if (!PlatHelper.getPhysicalSide().isClient()) return;
        Object extension = extensionSupplier.get();
        IExtendedItem extendedItem = (IExtendedItem) item;
        ClientAnimationExtension ext = extendedItem.moonlight$getRenderExtension() instanceof ClientAnimationExtension c ? c : null;
        if (ext == null) {
            ClientAnimationExtension adapter = new ClientAnimationExtension();
            extendedItem.moonlight$setRenderExtension(adapter);
            ext = adapter;
        }
        boolean claimedAnything = false;
        if (extension instanceof IFirstPersonAnimationProvider p) {
            ext.firstPersonAnimation = claimSlot(ext.firstPersonAnimation, p, item, "first person animation");
            claimedAnything = true;
        }
        if (extension instanceof IThirdPersonAnimationProvider p) {
            ext.thirdPersonAnimation = claimSlot(ext.thirdPersonAnimation, p, item, "third person animation");
            claimedAnything = true;
        }
        if (extension instanceof IFirstPersonSpecialItemRenderer p) {
            ext.firstPersonRenderer = claimSlot(ext.firstPersonRenderer, p, item, "first person renderer");
            claimedAnything = true;
        }
        if (extension instanceof IThirdPersonSpecialItemRenderer p) {
            ext.thirdPersonRenderer = claimSlot(ext.thirdPersonRenderer, p, item, "third person renderer");
            claimedAnything = true;
        }
        if (!claimedAnything) {
            throw new IllegalArgumentException("Object " + extension.getClass() +
                    " does not implement any client animation extension interface");
        }
    }

    private static <T> T claimSlot(@Nullable T existing, T incoming, Item item, String slotName) {
        if (existing != null && existing != incoming) {
            String msg = "A " + slotName + " extension (" + existing.getClass() + ") was already attached to item " +
                    item + ". It will be replaced by " + incoming.getClass();
            if (PlatHelper.isDev()) throw new AssertionError(msg);
            Moonlight.LOGGER.warn(msg);
        }
        return incoming;
    }

    @Nullable
    public static ClientAnimationExtension get(Item item) {
        return ((IExtendedItem) item).moonlight$getRenderExtension() instanceof ClientAnimationExtension c ? c : null;
    }

    @Nullable
    public IFirstPersonAnimationProvider firstPersonAnimation() {
        return firstPersonAnimation;
    }

    @Nullable
    public IThirdPersonAnimationProvider thirdPersonAnimation() {
        return thirdPersonAnimation;
    }

    @Nullable
    public IFirstPersonSpecialItemRenderer firstPersonRenderer() {
        return firstPersonRenderer;
    }

    @Nullable
    public IThirdPersonSpecialItemRenderer thirdPersonRenderer() {
        return thirdPersonRenderer;
    }

    @Override
    public void animateItemFirstPerson(Player entity, ItemStack stack, InteractionHand hand, HumanoidArm arm, PoseStack poseStack,
                                       float partialTicks, float pitch, float attackAnim, float handHeight) {
        if (firstPersonAnimation != null) {
            firstPersonAnimation.animateItemFirstPerson(entity, stack, hand, arm, poseStack, partialTicks,pitch, attackAnim, handHeight);
        }
    }

    @Override
    public boolean renderFirstPersonItem(AbstractClientPlayer player, ItemStack stack, InteractionHand hand, HumanoidArm arm, PoseStack poseStack,
                                         float partialTicks, float pitch, float attackAnim, float equipAnim,
                                         SubmitNodeCollector submitNodeCollector, int light, ItemInHandRenderer renderer) {
        return firstPersonRenderer != null && firstPersonRenderer.renderFirstPersonItem(player, stack, hand, arm, poseStack,
                partialTicks, pitch, attackAnim, equipAnim, submitNodeCollector, light, renderer);
    }

    @Override
    public ArmPoseResult poseArm(ItemStack stack, HumanoidModel<?> model, HumanoidRenderState state, HumanoidArm arm) {
        if (thirdPersonAnimation == null) {
            return ArmPoseResult.PASS;
        }
        return switch (thirdPersonAnimation.poseArm(stack, model, state, arm)) {
            case PASS -> ArmPoseResult.PASS;
            case HANDLED -> ArmPoseResult.HANDLED;
            case HANDLED_BOTH_ARMS -> ArmPoseResult.HANDLED_BOTH_ARMS;
        };
    }

    @Override
    public boolean renderThirdPersonItem(HumanoidModel<AvatarRenderState> parentModel, AvatarRenderState state, ItemStack stack,
                                         HumanoidArm arm, PoseStack poseStack, SubmitNodeCollector submitNodeCollector, int light) {
        if (thirdPersonRenderer == null) {
            return false;
        }
        thirdPersonRenderer.renderThirdPersonItem(parentModel, state, stack, arm, poseStack, submitNodeCollector, light);
        return true;
    }
}
