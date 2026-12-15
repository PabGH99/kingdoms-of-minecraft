package net.kingdomsmod.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import net.kingdomsmod.Kingdoms;
import net.kingdomsmod.entity.WorkerEntity;
import net.kingdomsmod.work.Profession;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.model.monster.illager.IllagerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.monster.illager.AbstractIllager.IllagerArmPose;

/** A villager with free arms, dressed in the outfit of his profession. */
public final class WorkerRenderer extends SubjectRenderer<WorkerEntity> {
	public static final ModelLayerLocation OUTFIT = new ModelLayerLocation(Kingdoms.id("worker"), "outfit");

	public WorkerRenderer(EntityRendererProvider.Context context) {
		super(context, "worker");
		addLayer(new OutfitLayer(this, new IllagerModel<>(context.bakeLayer(OUTFIT))));
	}

	/**
	 * Same body as the illager, with the hat brim of the villager and without the parts whose place on
	 * the texture the villager uses for something else.
	 */
	public static LayerDefinition createOutfit() {
		MeshDefinition mesh = new MeshDefinition();
		PartDefinition root = mesh.getRoot();
		PartDefinition head = root.addOrReplaceChild("head", CubeListBuilder.create().texOffs(0, 0).addBox(-4, -10, -4, 8, 10, 8, new CubeDeformation(0.02F)), PartPose.ZERO);
		PartDefinition hat = head.addOrReplaceChild("hat", CubeListBuilder.create().texOffs(32, 0).addBox(-4, -10, -4, 8, 10, 8, new CubeDeformation(0.51F)), PartPose.ZERO);
		hat.addOrReplaceChild("hat_rim", CubeListBuilder.create().texOffs(30, 47).addBox(-8, -8, -6, 16, 16, 1), PartPose.rotation((float) (-Math.PI / 2), 0, 0));
		root.addOrReplaceChild("body", CubeListBuilder.create().texOffs(0, 38).addBox(-4, 0, -3, 8, 20, 6, new CubeDeformation(0.6F)), PartPose.ZERO);
		root.addOrReplaceChild("right_leg", CubeListBuilder.create().texOffs(0, 22).addBox(-2, 0, -2, 4, 12, 4, new CubeDeformation(0.02F)), PartPose.offset(-2, 12, 0));
		root.addOrReplaceChild("left_leg", CubeListBuilder.create().texOffs(0, 22).mirror().addBox(-2, 0, -2, 4, 12, 4, new CubeDeformation(0.02F)), PartPose.offset(2, 12, 0));

		for (String missing : new String[] {"arms", "right_arm", "left_arm"}) {
			root.addOrReplaceChild(missing, CubeListBuilder.create(), PartPose.ZERO);
		}

		return LayerDefinition.create(mesh, 64, 64);
	}

	@Override
	public void extractRenderState(WorkerEntity entity, SubjectRenderState state, float partialTicks) {
		super.extractRenderState(entity, state, partialTicks);
		state.armPose = state.isAggressive ? IllagerArmPose.ATTACKING : IllagerArmPose.NEUTRAL;
		Identifier trade = Identifier.tryParse(entity.trade());
		Profession profession = trade == null ? null : entity.level().registryAccess().lookupOrThrow(Profession.REGISTRY).getValue(trade);
		state.outfit = profession == null ? null : profession.outfit();
	}

	private static final class OutfitLayer extends RenderLayer<SubjectRenderState, IllagerModel<SubjectRenderState>> {
		private final IllagerModel<SubjectRenderState> model;

		private OutfitLayer(RenderLayerParent<SubjectRenderState, IllagerModel<SubjectRenderState>> parent, IllagerModel<SubjectRenderState> model) {
			super(parent);
			this.model = model;
			model.getHat().visible = true;
		}

		@Override
		public void submit(PoseStack pose, SubmitNodeCollector collector, int light, SubjectRenderState state, float yRot, float xRot) {
			if (!state.isInvisible && state.outfit != null) {
				collector.order(3).submitModel(model, state, pose, RenderTypes.entityCutout(state.outfit), light, LivingEntityRenderer.getOverlayCoords(state, 0), -1, null,
						state.outlineColor, null);
			}
		}
	}
}
