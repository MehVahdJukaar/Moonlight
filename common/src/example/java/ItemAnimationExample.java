import net.mehvahdjukaar.moonlight.api.platform.ClientHelper;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.consume_effects.UseAnim;
import net.minecraft.world.entity.LivingEntity;

// The item itself stays common code. The hooks live in a separate class because their signatures mention client
// classes, which don't exist on a dedicated server.
public class ItemAnimationExample extends Item {

    public ItemAnimationExample(Properties properties) {
        super(properties);
    }

    // call from your client init
    public static void registerRenderers(Item item) {
        ClientHelper.addItemRenderersRegistration(event -> event.register(item, new ItemAnimationExampleRenderer(item)));
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        // NONE so we don't get another animation on top of this one.
        // SPYGLASS works too, it has no arm bob
        return UseAnim.NONE;
    }

    @Override
    public int getUseDuration(ItemStack itemStack, LivingEntity livingEntity) {
        return 72000;
    }
}
