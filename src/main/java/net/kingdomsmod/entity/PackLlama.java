package net.kingdomsmod.entity;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.animal.equine.TraderLlama;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

/** A llama that carries goods of a settlement. Players see an ordinary trader's llama; it goes when its caravan goes. */
public final class PackLlama extends TraderLlama {
	public PackLlama(Level level) {
		super(EntityTypes.TRADER_LLAMA, level);
	}

	public void pack(ServerLevel level) {
		finalizeSpawn(level, level.getCurrentDifficultyAt(blockPosition()), EntitySpawnReason.EVENT, null);
		setAge(0);
		setChest(true);
		setPersistenceRequired();
	}

	@Override
	public boolean shouldBeSaved() {
		return false;
	}

	/** What is in the packs is not there for the taking: it is on the books. */
	@Override
	protected boolean shouldDropLoot(ServerLevel level) {
		return false;
	}

	@Override
	protected void dropEquipment(ServerLevel level) {
	}

	@Override
	public InteractionResult mobInteract(Player player, InteractionHand hand) {
		return InteractionResult.PASS;
	}
}
