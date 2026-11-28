package net.mehvahdjukaar.moonlight.api.block;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.state.BlockState;

/**
 * A pick block callback that also gets the player. same signature as the neo one so it overrides that too.
 * Shared interface so it easily works on both. fabric picks it up by its pick event.
 * Pro tip: use Utils.pickBlock to get hitResult like in 1.21.1
 */
public interface IPlayerPickBlock {

    ItemStack getCloneItemStack(LevelReader level, BlockPos pos, BlockState state, boolean includeData, Player player);
}
