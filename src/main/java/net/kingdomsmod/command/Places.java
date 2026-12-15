package net.kingdomsmod.command;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentUtils;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.levelgen.Heightmap;

/** Positions in chat, written the way the game's own commands write them. */
final class Places {
	private Places() {
	}

	/** Coordinates that fill in a teleport when clicked. The height is only known where the land already exists. */
	static Component link(BlockPos pos, ServerLevel level) {
		boolean loaded = level.hasChunk(pos.getX() >> 4, pos.getZ() >> 4);
		String height = loaded ? Integer.toString(level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, pos.getX(), pos.getZ())) : "~";
		return ComponentUtils.wrapInSquareBrackets(Component.translatable("chat.coordinates", pos.getX(), height, pos.getZ())).withStyle(style -> style.withColor(ChatFormatting.GREEN)
				.withClickEvent(new ClickEvent.SuggestCommand("/tp @s " + pos.getX() + " " + height + " " + pos.getZ()))
				.withHoverEvent(new HoverEvent.ShowText(Component.translatable("chat.coordinates.tooltip"))));
	}

	/** Text that runs or suggests a command when clicked. */
	static Component action(Component text, String command, Component hint) {
		return text.copy().withStyle(style -> style.withColor(ChatFormatting.AQUA).withClickEvent(new ClickEvent.SuggestCommand(command)).withHoverEvent(new HoverEvent.ShowText(hint)));
	}
}
