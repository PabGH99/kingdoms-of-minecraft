package net.kingdomsmod.client.render;

import net.kingdomsmod.Kingdoms;
import net.kingdomsmod.entity.CourtierEntity;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.monster.illager.AbstractIllager.IllagerArmPose;

/** Relatives of the ruler wear a coat in his colours; nobles dress more soberly. */
public final class CourtierRenderer extends SubjectRenderer<CourtierEntity> {
	private static final Identifier NOBLE = Kingdoms.id("textures/entity/courtier_noble.png");

	public CourtierRenderer(EntityRendererProvider.Context context) {
		super(context, "courtier");
	}

	@Override
	public void extractRenderState(CourtierEntity entity, SubjectRenderState state, float partialTicks) {
		super.extractRenderState(entity, state, partialTicks);
		state.armPose = IllagerArmPose.CROSSED;
		state.skin = entity.isNoble() ? NOBLE : null;
	}
}
