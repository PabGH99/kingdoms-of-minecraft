package net.kingdomsmod.test;

import java.util.Locale;

import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.kingdomsmod.Kingdoms;
import net.minecraft.client.Minecraft;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.status.ChunkStatus;

/** Moves the player and waits for the surroundings to be drawn, without insisting on the last corner. */
final class Camera {
	private static final int RADIUS = 7;
	private static final int PATIENCE = 20 * 90;

	private Camera() {
	}

	static void moveTo(ClientGameTestContext context, TestSingleplayerContext game, double x, double y, double z, float yaw, float pitch) {
		game.getServer().runCommand(String.format(Locale.ROOT, "tp @a %.2f %.2f %.2f %.1f %.1f", x, y, z, yaw, pitch));
		context.waitTicks(10);

		for (int waited = 0; waited < PATIENCE; waited += 10) {
			if (context.computeOnClient(Camera::isReady)) {
				context.waitTicks(10);
				return;
			}

			context.waitTicks(10);
		}

		Kingdoms.LOGGER.warn("Gave up waiting for the view at {} {} {}", x, y, z);
	}

	private static boolean isReady(Minecraft client) {
		ChunkPos center = client.player.chunkPosition();

		for (int dx = -RADIUS; dx <= RADIUS; dx++) {
			for (int dz = -RADIUS; dz <= RADIUS; dz++) {
				if (dx * dx + dz * dz <= RADIUS * RADIUS && client.level.getChunk(center.x() + dx, center.z() + dz, ChunkStatus.FULL, false) == null) {
					return false;
				}
			}
		}

		return client.levelRenderer.hasRenderedAllSections();
	}
}
