package net.kingdomsmod.client.render;

import net.minecraft.client.renderer.entity.state.IllagerRenderState;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;

public class SubjectRenderState extends IllagerRenderState {
	public int fieldColor;
	public int chargeColor;
	/** Whether the colours of the realm are worn at all. */
	public boolean livery = true;
	/** Skin of a kind of soldier, instead of the renderer's own. */
	public @Nullable Identifier skin;
	/** Rank of a soldier, see {@link net.kingdomsmod.entity.SoldierEntity#CAPTAIN}. */
	public int rank;
	/** Clothes of a profession, worn by workers only. */
	public @Nullable Identifier outfit;
}
