package net.kingdomsmod.world;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoorHingeSide;

/**
 * Town walls, gates and watchtowers. This class keeps everything that soldiers and the portcullis rely on:
 * the walkway, the passages, the ladder, the door. What it looks like is up to the peoples in {@link WallStyles}.
 */
abstract class WallArt extends CastleKit {
	/** How far towers and gates may lean out of their own ground plan. */
	static final int OVERHANG = 2;

	private final int saltX;
	private final int saltZ;

	WallArt(KingdomPiece piece, KingdomPiece.Canvas canvas, Palette palette, int size) {
		super(piece, canvas, palette, new CastleDesign.Frame(size, size, 8, 0, 0, size - 1, 4, 0, 0), 0);
		this.saltX = piece.getBoundingBox().minX() * 7;
		this.saltZ = piece.getBoundingBox().minZ() * 13;
	}

	static WallArt of(CastleDesign design, KingdomPiece piece, KingdomPiece.Canvas canvas, Palette palette, int size) {
		return switch (design) {
			case ROYAL -> new WallStyles.Royal(piece, canvas, palette, size);
			case NORDIC -> new WallStyles.Nordic(piece, canvas, palette, size);
			case DESERT -> new WallStyles.Desert(piece, canvas, palette, size);
			case MARITIME -> new WallStyles.Maritime(piece, canvas, palette, size);
			case SWAMP -> new WallStyles.Swamp(piece, canvas, palette, size);
			case TROPICAL -> new WallStyles.Tropical(piece, canvas, palette, size);
			case SYLVAN -> new WallStyles.Sylvan(piece, canvas, palette, size);
			case TRIBAL -> new WallStyles.Tribal(piece, canvas, palette, size);
			case MINING -> new WallStyles.Mining(piece, canvas, palette, size);
		};
	}

	@Override
	final void draw() {
		throw new UnsupportedOperationException("walls are drawn in parts");
	}

	/** Like {@link #roll}, but different for every piece: all stretches of wall share the same local coordinates. */
	final int luck(int x, int y, int z) {
		return roll(x + saltX, y, z + saltZ);
	}

	// --- what the peoples decide ----------------------------------------------------------------

	/** The mass of the wall. */
	void body(int x, int y, int z) {
		c.set(x, y, z, y <= 1 ? p.plinth : p.rampart);
	}

	/** The mass of towers and turrets. */
	void towerSkin(int x, int y, int z) {
		body(x, y, z);
	}

	BlockState pier() {
		return p.pillar(Direction.Axis.Y);
	}

	BlockState band(int x, int z) {
		return p.trim;
	}

	BlockState deck() {
		return p.floor;
	}

	boolean round() {
		return true;
	}

	/** Outer face of a wall, x by x. {@code step} counts from 0 to 3; 0 and 3 are the pillars of an arcade. */
	void outside(int x, int h, int step, boolean pillar) {
		if (pillar) {
			c.fill(x, 1, 0, x, h - 2, 0, pier());
		} else {
			c.set(x, 1, 0, p.stairs(Direction.NORTH, false));
			c.clear(x, 2, 0, x, h - 2, 0);
			c.set(x, h - 2, 0, p.stairs(step == 1 ? Direction.WEST : Direction.EAST, true));
		}

		c.set(x, h - 1, 0, band(x, 0));
	}

	/** Parapet on the outer side of the walkway. */
	void parapet(int x, int h, int z, int step) {
		body(x, h + 1, z);

		if (step == 0 || step == 3) {
			body(x, h + 2, z);
			c.set(x, h + 3, z, p.slab());
		}
	}

	/** Pillars lean against the wall with a slope of their own, one block in front of it. */
	void buttress(int x, int h) {
		int top = h / 2;
		c.footing(x, -1, -1, p.plinth);

		for (int y = 0; y < top; y++) {
			body(x, y, -1);
		}

		c.set(x, top, -1, p.stairs(Direction.NORTH, false));
	}

	/** Face toward the town. */
	void inside(int x, int h, int z, int step) {
		if (step == 0) {
			c.fill(x, 2, z, x, h - 1, z, pier());
		}

		c.set(x, h, z, band(x, z));
		c.set(x, h + 1, z, p.post);
	}

	/** Anything above a stretch of wall. */
	void over(int length, int thickness, int h) {
	}

	BlockState roofPost() {
		return pier();
	}

	/** Roof of a tower or turret around a centre; its underside is at {@code y}. */
	abstract void cap(int cx, int cz, int radius, int y);

	/** Whether the turrets of the gate have a roof instead of a parapet. */
	boolean roofedTurrets() {
		return true;
	}

	/** The middle of the gatehouse, above the passage: x from 4 to 8, front at z = 1. */
	abstract void crest(int h, int back);

	// --- wall -----------------------------------------------------------------------------------

	final void rampart(int length, int thickness, int h, int before, int after) {
		int inner = thickness - 1;

		for (int x = 0; x < length; x++) {
			for (int z = 0; z < thickness; z++) {
				if (!c.covers(x, z)) {
					continue;
				}

				c.footing(x, -1, z, p.plinth);

				for (int y = 0; y <= h; y++) {
					body(x, y, z);
				}

				if (z > 0 && z < inner) {
					c.set(x, h, z, deck());
				}

				c.clear(x, h + 1, z, x, h + 3, z);
			}

			int step = x % 4;
			// Both ends are pillars, so that the next piece finds something to lean on.
			boolean pillar = step == 0 || step == 3 || x == length - 1;
			outside(x, h, step, pillar);

			if (step == 0 && x > 0 && x < length - 1) {
				buttress(x, h);
			}

			parapet(x, h, 0, step);
			inside(x, h, inner, step);
		}

		over(length, thickness, h);

		if (length > 4) {
			c.set(length / 2, h + 1, inner, p.post);
			c.set(length / 2, h + 2, inner, p.light);
		}

		for (int z = 1; z < inner; z++) {
			if (before > 0) {
				c.set(0, h + 1, z, p.stairs(Direction.WEST, false));
			}

			if (after > 0) {
				c.set(length - 1, h + 1, z, p.stairs(Direction.EAST, false));
			}
		}
	}

	// --- tower ----------------------------------------------------------------------------------

	private boolean within(int dx, int dz, int radius) {
		if (round()) {
			// A bit more generous for wide towers, or they end up with four flat noses.
			return dx * dx + dz * dz <= (radius > 3 ? radius * radius + 5 : (radius + 0.4) * (radius + 0.4));
		}

		// Eight corners instead of four.
		return Math.abs(dx) <= radius && Math.abs(dz) <= radius && Math.abs(dx) + Math.abs(dz) < 2 * radius - (radius > 3 ? 1 : 0);
	}

	private boolean rim(int dx, int dz, int radius) {
		return within(dx, dz, radius)
				&& !(within(dx + 1, dz, radius) && within(dx - 1, dz, radius) && within(dx, dz + 1, radius) && within(dx, dz - 1, radius));
	}

	/** Cells right around the shaft. */
	private boolean around(int dx, int dz, int radius) {
		return !within(dx, dz, radius) && within(dx, dz, radius + 1);
	}

	final void tower(int size, int top, int walkway, int thickness, int side) {
		int half = size / 2;
		int end = size - 1;

		for (int x = -2; x <= size + 1; x++) {
			for (int z = -2; z <= size; z++) {
				if (!c.covers(x, z)) {
					continue;
				}

				int dx = x - half;
				int dz = z - half;
				int out = side > 0 ? x : end - x;

				if (within(dx, dz, half)) {
					shaft(x, z, rim(dx, dz, half), top, walkway);
				} else if (x >= 0 && z >= 0 && x < size && z < size) {
					shoulder(x, z, out, half, walkway, thickness);
				} else if (around(dx, dz, half) && dz <= 1 && out <= half + 1) {
					// The foot spreads out.
					c.footing(x, -1, z, p.plinth);
					c.fill(x, 0, z, x, 2, z, p.plinth);
					c.set(x, 3, z, p.stairs(inward(dx, dz), false));
				} else if (around(dx, dz, half + 1) && dz <= 0 && out <= half) {
					c.footing(x, 0, z, p.plinth);
					c.set(x, 1, z, p.stairs(inward(dx, dz), false));
				}
			}
		}

		for (int y = 4; y < top - 3; y += 4) {
			if (walkway == 0 || Math.abs(y - walkway - 1) > 2) {
				c.fill(0, y, half, 0, y + 1, half, p.glass);
				c.fill(end, y, half, end, y + 1, half, p.glass);
				c.fill(half, y, end, half, y + 1, end, p.glass);
			}
		}

		// Passages onto the walls. Three high, because neighbouring stretches can be a step apart.
		for (int offset = 2; offset < thickness; offset++) {
			int x = side > 0 ? offset : end - offset;
			c.clear(x, walkway + 1, half + 1, x, walkway + 3, end);

			for (int k = half + 1; k <= end; k++) {
				int at = side > 0 ? k : end - k;
				c.clear(at, walkway + 1, offset, at, walkway + 3, offset);
			}
		}

		door(side > 0 ? size - 2 : 1, size);

		// The ladder leans on the outer wall and leads all the way up.
		for (int y = 1; y < top; y++) {
			towerSkin(half, y, 0);
		}

		ladder(half, 1, top, 1, Direction.NORTH);
		c.set(side > 0 ? 2 : size - 3, 1, 2, p.light);

		if (walkway > 0) {
			c.set(side > 0 ? size - 3 : 2, walkway + 1, size - 3, p.light);
		}

		battlement(half, half, half, top, true);
		c.set(side > 0 ? 2 : size - 3, top + 1, 2, p.light);
		c.banner(half, top - 3, -1, Direction.SOUTH);
		c.banner(side > 0 ? -1 : size, top - 3, half, side > 0 ? Direction.WEST : Direction.EAST);
		int corner = half - 1;

		for (int dx = -corner; dx <= corner; dx += 2 * corner) {
			for (int dz = -corner; dz <= corner; dz += 2 * corner) {
				c.fill(half + dx, top + 1, half + dz, half + dx, top + 3, half + dz, roofPost());
			}
		}

		cap(half, half, half, top + 4);
	}

	private void shaft(int x, int z, boolean wall, int top, int walkway) {
		c.footing(x, -1, z, p.plinth);

		if (wall) {
			c.set(x, 0, z, p.plinth);

			for (int y = 1; y < top; y++) {
				towerSkin(x, y, z);
			}
		} else {
			c.set(x, 0, z, p.floor);
			c.clear(x, 1, z, x, top - 1, z);

			if (walkway > 0) {
				c.set(x, walkway, z, p.floor);
			}
		}

		c.set(x, top, z, p.floor);
		c.clear(x, top + 1, z, x, top + 4, z);
	}

	/** What a round tower leaves open between itself and the walls that end at it. */
	private void shoulder(int x, int z, int out, int half, int walkway, int thickness) {
		boolean onward = z > half && out >= 1 && out <= thickness;
		boolean sideways = out > half && z >= 1 && z <= thickness;

		if (!onward && !sideways) {
			return;
		}

		c.footing(x, -1, z, p.plinth);

		for (int y = 0; y <= walkway; y++) {
			body(x, y, z);
		}

		c.clear(x, walkway + 1, z, x, walkway + 3, z);

		if (onward && out == 1 || sideways && z == 1) {
			body(x, walkway + 1, z);
			body(x, walkway + 2, z);
		} else if (onward && out == thickness || sideways && z == thickness) {
			c.set(x, walkway + 1, z, p.post);
		}
	}

	private void door(int x, int size) {
		int z = size - 1;

		// Where the wall is cut off at the corner the door stands one step further in.
		if (round() || size > 7) {
			z--;
			c.clear(x, 1, size - 3, x, 2, size - 3);
			c.set(x, 0, size - 1, p.road);
			c.footing(x, -1, size - 1, p.plinth);
			c.clear(x, 1, size - 1, x, 3, size - 1);
		}

		c.door(x, 1, z, p.door(), Direction.SOUTH, DoorHingeSide.LEFT);
		c.steps(x, size, 1, p);
	}

	/** Projecting top, {@code top} being the height of its floor. */
	private void battlement(int cx, int cz, int radius, int top, boolean open) {
		for (int dx = -radius - 1; dx <= radius + 1; dx++) {
			for (int dz = -radius - 1; dz <= radius + 1; dz++) {
				if (around(dx, dz, radius)) {
					c.set(cx + dx, top - 1, cz + dz, p.stairs(inward(dx, dz), true));
					c.set(cx + dx, top, cz + dz, band(dx, dz));

					if (open) {
						parapet(cx + dx, top, cz + dz, (dx + dz & 1) == 0 ? 0 : 1);
					}
				}
			}
		}
	}

	// --- gate -----------------------------------------------------------------------------------

	/** Height of the turret tops above the walkway. */
	private static final int TURRET = 5;

	final void gate(int thickness, int h) {
		int back = thickness;
		int end = GatePiece.WIDTH - 1;

		for (int x = 0; x <= end; x++) {
			for (int z = 0; z <= back + 1; z++) {
				if (!c.covers(x, z)) {
					continue;
				}

				c.set(x, 0, z, p.road);
				c.footing(x, -1, z, p.plinth);
				c.clear(x, 1, z, x, h + 7, z);

				if (z >= 1 && z <= back) {
					for (int y = 1; y <= h; y++) {
						body(x, y, z);
					}

					if (z > 1 && z < back) {
						c.set(x, h, z, deck());
					}
				}
			}

			inside(x, h, back, x == 3 || x == 9 ? 0 : 1);
		}

		for (int cx : new int[] {1, end - 1}) {
			turret(cx, h, end);
			battlement(cx, 1, 2, h + TURRET, !roofedTurrets());
			cap(cx, 1, 2, h + TURRET + 1);
			c.banner(cx, h - 1, -2, Direction.SOUTH);
		}

		for (int x = 4; x <= 8; x++) {
			c.set(x, h, 1, band(x, 1));
			parapet(x, h, 1, x % 2 == 0 ? 0 : 1);
		}

		crest(h, back);

		// Nothing may stand on the walkway or in the passage, whatever was drawn before.
		c.clear(0, h + 1, 2, end, h + 3, back - 1);
		c.clear(4, 1, 1, 8, h - 1, back);

		for (int z = 1; z <= back; z++) {
			if (z != 2) {
				c.set(4, h - 1, z, p.stairs(Direction.WEST, true));
				c.set(8, h - 1, z, p.stairs(Direction.EAST, true));
			}
		}

		c.set(6, h - 1, back - 1, p.hangingLight());

		for (int x : new int[] {4, 8}) {
			c.set(x, h - 1, 0, p.trim);
			c.set(x, h - 2, 0, p.hangingLight());
		}

		// Postern: a narrow way through for anyone who can open a door.
		c.clear(2, 1, -1, 2, 2, back);
		c.set(2, 0, -1, p.road);
		c.door(2, 1, 2, p.door(), Direction.NORTH, DoorHingeSide.LEFT);
	}

	private void turret(int cx, int h, int end) {
		for (int dx = -2; dx <= 2; dx++) {
			for (int dz = -2; dz <= 2; dz++) {
				int x = cx + dx;
				int z = 1 + dz;
				boolean beside = x < 0 || x > end;

				// Beyond the gate only the front: the walkway of the neighbour begins there.
				if (!within(dx, dz, 2) || beside && z > 1 || !c.covers(x, z)) {
					continue;
				}

				if (z <= 0 || beside) {
					c.footing(x, -1, z, p.plinth);

					for (int y = 0; y <= h; y++) {
						towerSkin(x, y, z);
					}
				}

				if (rim(dx, dz, 2)) {
					for (int y = h + 1; y < h + TURRET; y++) {
						towerSkin(x, y, z);
					}

					if (dx == 0 && dz == -2) {
						c.fill(x, h + 2, z, x, h + 3, z, p.glass);
					}
				}

				c.set(x, h + TURRET, z, p.floor);
			}
		}
	}

	/** Stepped gable over the passage with a window in it. */
	final void gable(int h, BlockState frame) {
		for (int dx = -2; dx <= 2; dx++) {
			int top = h + 5 - Math.abs(dx);

			for (int y = h + 1; y < top; y++) {
				body(6 + dx, y, 1);
			}

			c.set(6 + dx, top, 1, frame);
		}

		c.fill(6, h + 2, 1, 6, h + 3, 1, p.glass);
	}
}
