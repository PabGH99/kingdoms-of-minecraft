package net.kingdomsmod.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import net.kingdomsmod.Kingdoms;
import net.kingdomsmod.entity.Subject;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.monster.illager.IllagerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.ArmedEntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;

/** Draws a villager in service, with two white cloth layers dyed in the colours of the realm. */
abstract class SubjectRenderer<T extends Subject> extends MobRenderer<T, SubjectRenderState, IllagerModel<SubjectRenderState>> {
	private final Identifier texture;

	SubjectRenderer(EntityRendererProvider.Context context, String name) {
		super(context, new IllagerModel<>(context.bakeLayer(ModelLayers.VINDICATOR)), 0.5F);
		this.texture = Kingdoms.id("textures/entity/" + name + ".png");
		model.getHat().visible = true;
		addLayer(new ClothLayer(this, Kingdoms.id("textures/entity/" + name + "_cloth.png"), false));
		addLayer(new ClothLayer(this, Kingdoms.id("textures/entity/" + name + "_trim.png"), true));
		addLayer(new ItemInHandLayer<>(this));
	}

	@Override
	public SubjectRenderState createRenderState() {
		return new SubjectRenderState();
	}

	@Override
	public void extractRenderState(T entity, SubjectRenderState state, float partialTicks) {
		super.extractRenderState(entity, state, partialTicks);
		ArmedEntityRenderState.extractArmedEntityRenderState(entity, state, itemModelResolver, partialTicks);
		state.isRiding = entity.isPassenger();
		state.mainArm = entity.getMainArm();
		state.attackAnim = entity.getAttackAnim(partialTicks);
		state.isAggressive = entity.isAggressive();
		state.ticksUsingItem = entity.getTicksUsingItem(partialTicks);
		state.fieldColor = entity.fieldColor().getTextureDiffuseColor();
		state.chargeColor = entity.chargeColor().getTextureDiffuseColor();
	}

	@Override
	public Identifier getTextureLocation(SubjectRenderState state) {
		return state.skin == null ? texture : state.skin;
	}

	private static final class ClothLayer extends RenderLayer<SubjectRenderState, IllagerModel<SubjectRenderState>> {
		private final Identifier texture;
		private final boolean charge;

		private ClothLayer(RenderLayerParent<SubjectRenderState, IllagerModel<SubjectRenderState>> parent, Identifier texture, boolean charge) {
			super(parent);
			this.texture = texture;
			this.charge = charge;
		}

		@Override
		public void submit(PoseStack pose, SubmitNodeCollector collector, int light, SubjectRenderState state, float yRot, float xRot) {
			if (!state.isInvisible && state.livery) {
				collector.order(charge ? 2 : 1).submitModel(getParentModel(), state, pose, RenderTypes.entityCutout(texture), light,
						LivingEntityRenderer.getOverlayCoords(state, 0), charge ? state.chargeColor : state.fieldColor, null,
						state.outlineColor, null);
			}
		}
	}
}
