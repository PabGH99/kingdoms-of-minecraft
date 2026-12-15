package net.kingdomsmod.client.render;

import net.kingdomsmod.entity.KingEntity;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.layers.CustomHeadLayer;
import net.minecraft.world.entity.monster.illager.AbstractIllager.IllagerArmPose;

public final class KingRenderer extends SubjectRenderer<KingEntity> {
	/** A villager's head is two pixels taller than the player's head the crown was modelled on. */
	private static final CustomHeadLayer.Transforms TALL_HEAD = new CustomHeadLayer.Transforms(-0.125F, -0.07F, 1.0F);

	public KingRenderer(EntityRendererProvider.Context context) {
		super(context, "king");
		addLayer(new CustomHeadLayer<>(this, context.getModelSet(), context.getPlayerSkinRenderCache(), TALL_HEAD));
	}

	@Override
	public void extractRenderState(KingEntity entity, SubjectRenderState state, float partialTicks) {
		super.extractRenderState(entity, state, partialTicks);
		state.armPose = state.isAggressive ? IllagerArmPose.ATTACKING : IllagerArmPose.NEUTRAL;
	}
}
