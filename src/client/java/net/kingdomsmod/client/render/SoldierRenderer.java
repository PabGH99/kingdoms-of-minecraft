package net.kingdomsmod.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import net.kingdomsmod.Kingdoms;
import net.kingdomsmod.entity.SoldierEntity;
import net.kingdomsmod.work.UnitType;
import net.minecraft.client.model.monster.illager.IllagerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.monster.illager.AbstractIllager.IllagerArmPose;
import net.minecraft.world.item.Items;

/** A soldier in the gear of his kind, as the data packs describe it, with the marks of his rank. */
public final class SoldierRenderer extends SubjectRenderer<SoldierEntity> {
	public SoldierRenderer(EntityRendererProvider.Context context) {
		super(context, "soldier");
		addLayer(new RankLayer(this));
	}

	@Override
	public void extractRenderState(SoldierEntity entity, SubjectRenderState state, float partialTicks) {
		super.extractRenderState(entity, state, partialTicks);
		Identifier unit = entity.unit().isEmpty() ? null : Identifier.tryParse(entity.unit());
		UnitType type = unit == null ? null : entity.level().registryAccess().lookupOrThrow(UnitType.REGISTRY).getValue(unit);
		state.skin = type == null ? null : type.texture();
		state.livery = type == null || type.livery();
		state.rank = entity.rank();
		state.armPose = entity.isUsingItem() ? entity.getMainHandItem().is(Items.CROSSBOW) ? IllagerArmPose.CROSSBOW_HOLD : IllagerArmPose.BOW_AND_ARROW
				: state.isAggressive && !entity.isArcher() ? IllagerArmPose.ATTACKING : IllagerArmPose.NEUTRAL;
	}

	/** A crest for captains, crest and sash for generals, in the second colour of the realm. */
	private static final class RankLayer extends RenderLayer<SubjectRenderState, IllagerModel<SubjectRenderState>> {
		private static final Identifier CAPTAIN = Kingdoms.id("textures/entity/soldier_captain.png");
		private static final Identifier GENERAL = Kingdoms.id("textures/entity/soldier_general.png");

		private RankLayer(RenderLayerParent<SubjectRenderState, IllagerModel<SubjectRenderState>> parent) {
			super(parent);
		}

		@Override
		public void submit(PoseStack pose, SubmitNodeCollector collector, int light, SubjectRenderState state, float yRot, float xRot) {
			if (!state.isInvisible && state.rank != SoldierEntity.SOLDIER) {
				collector.order(3).submitModel(getParentModel(), state, pose, RenderTypes.entityCutout(state.rank == SoldierEntity.GENERAL ? GENERAL : CAPTAIN), light,
						LivingEntityRenderer.getOverlayCoords(state, 0), state.livery ? state.chargeColor : 0xFFB3262F, null, state.outlineColor, null);
			}
		}
	}
}
