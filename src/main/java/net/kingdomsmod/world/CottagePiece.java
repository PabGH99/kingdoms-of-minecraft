package net.kingdomsmod.world;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import net.kingdomsmod.ModContent;
import net.kingdomsmod.heraldry.Heraldry;
import net.kingdomsmod.rule.Culture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.JigsawBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.levelgen.structure.pools.SinglePoolElement;
import net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;

/** A villager's house or workshop. Takes the place of the one vanilla planned there, with as many beds and the same trade. */
public final class CottagePiece extends KingdomPiece {
	private static final int LARGEST = 15;

	/** What vanilla calls a workshop, the block its owner works at, and what else is in there. */
	private static final Map<String, List<Block>> WORKSHOPS = Map.ofEntries(
			Map.entry("armorer", List.of(Blocks.BLAST_FURNACE, Blocks.CHEST, Blocks.ANVIL)),
			Map.entry("butcher", List.of(Blocks.SMOKER, Blocks.CHEST, Blocks.FURNACE)),
			Map.entry("cartographer", List.of(Blocks.CARTOGRAPHY_TABLE, Blocks.CHEST, Blocks.BOOKSHELF)),
			Map.entry("fisher", List.of(Blocks.BARREL, Blocks.CHEST, Blocks.CRAFTING_TABLE)),
			Map.entry("fletcher", List.of(Blocks.FLETCHING_TABLE, Blocks.CHEST, Blocks.TARGET)),
			Map.entry("library", List.of(Blocks.LECTERN, Blocks.BOOKSHELF, Blocks.BOOKSHELF, Blocks.BOOKSHELF, Blocks.BOOKSHELF, Blocks.BOOKSHELF)),
			Map.entry("mason", List.of(Blocks.STONECUTTER, Blocks.CHEST, Blocks.CRAFTING_TABLE)),
			Map.entry("shepherd", List.of(Blocks.LOOM, Blocks.CHEST, Blocks.DYED_TERRACOTTA.pick(net.minecraft.world.item.DyeColor.WHITE))),
			Map.entry("tannery", List.of(Blocks.CAULDRON, Blocks.CHEST, Blocks.CRAFTING_TABLE)),
			Map.entry("temple", List.of(Blocks.BREWING_STAND, Blocks.CHEST, Blocks.BOOKSHELF)),
			Map.entry("tool_smith", List.of(Blocks.SMITHING_TABLE, Blocks.CHEST, Blocks.ANVIL)),
			Map.entry("weapon", List.of(Blocks.GRINDSTONE, Blocks.CHEST, Blocks.ANVIL)));

	private static final Map<String, String> LOOT = Map.ofEntries(
			Map.entry("armorer", "armorer"), Map.entry("butcher", "butcher"), Map.entry("cartographer", "cartographer"), Map.entry("fisher", "fisher"),
			Map.entry("fletcher", "fletcher"), Map.entry("mason", "mason"), Map.entry("shepherd", "shepherd"), Map.entry("tannery", "tannery"),
			Map.entry("temple", "temple"), Map.entry("tool_smith", "toolsmith"), Map.entry("weapon", "weaponsmith"));

	private final CastleDesign design;
	private final int width;
	private final int depth;
	private final int storeys;
	private final int door;
	/** A key of {@link #WORKSHOPS}, or nothing for a house where people only live. */
	private final String trade;
	private final int beds;

	public CottagePiece(int minX, int minY, int minZ, Direction inward, int width, int depth, int storeys, int door, String trade, int beds,
			Culture culture, Heraldry heraldry) {
		super(ModContent.COTTAGE_PIECE, box(minX, minY, minZ, width, storeys * HouseArt.STOREY + HouseArt.ROOF, depth, inward), inward, culture, heraldry);
		this.design = Objects.requireNonNullElse(CastleDesign.of(culture), CastleDesign.ROYAL);
		this.width = width;
		this.depth = depth;
		this.storeys = storeys;
		this.door = door;
		this.trade = trade;
		this.beds = beds;
	}

	public CottagePiece(CompoundTag tag) {
		super(ModContent.COTTAGE_PIECE, tag);
		CastleDesign known = CastleDesign.byId(tag.getStringOr("design", ""));
		this.design = known == null ? CastleDesign.ROYAL : known;
		this.width = tag.getIntOr("width", 9);
		this.depth = tag.getIntOr("depth", 9);
		this.storeys = tag.getIntOr("storeys", 1);
		this.door = tag.getIntOr("door", 4);
		this.trade = tag.getStringOr("trade", "");
		this.beds = tag.getIntOr("beds", 0);
	}

	@Override
	protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
		super.addAdditionalSaveData(context, tag);
		tag.putString("design", design.id());
		tag.putInt("width", width);
		tag.putInt("depth", depth);
		tag.putInt("storeys", storeys);
		tag.putInt("door", door);
		tag.putString("trade", trade);
		tag.putInt("beds", beds);
	}

	@Override
	protected void draw(Canvas c, Palette p) {
		HouseArt.of(design, this, c, p, plan()).draw();
	}

	private HouseArt.Plan plan() {
		List<BlockState> furnishing = new ArrayList<>();
		String loot = "minecraft:chests/village/village_" + LOOT.getOrDefault(trade, "plains_house");

		if (trade.isEmpty()) {
			for (int i = 0; i < beds; i++) {
				furnishing.add(Blocks.BED.pick(i % 2 == 0 ? heraldry.field() : heraldry.charge()).defaultBlockState());
			}

			for (Block block : new Block[] {Blocks.CRAFTING_TABLE, Blocks.CHEST, Blocks.FURNACE, Blocks.BOOKSHELF, Blocks.DECORATED_POT}) {
				furnishing.add(block.defaultBlockState());
			}
		} else {
			WORKSHOPS.get(trade).forEach(block -> furnishing.add(block.defaultBlockState()));
		}

		HouseArt.Trade kind = switch (trade) {
			case "armorer", "tool_smith", "weapon" -> HouseArt.Trade.FORGE;
			case "library", "cartographer" -> HouseArt.Trade.LEARN;
			case "temple" -> HouseArt.Trade.HEAL;
			case "butcher", "fisher", "mason", "shepherd", "tannery" -> HouseArt.Trade.STORE;
			case "fletcher" -> HouseArt.Trade.GUARD;
			default -> HouseArt.Trade.HOME;
		};
		return new HouseArt.Plan(width, depth, storeys, door, false, false, kind, furnishing, loot);
	}

	/** Free cell right behind the door. */
	private BlockPos hallway() {
		return worldPos(door, 1, width > 8 ? 3 : 2);
	}

	// --- taking the place of vanilla houses -----------------------------------------------------

	/** Exchanges the houses of a vanilla village for those of a people. Fields, pens and streets stay. */
	static List<StructurePiece> settle(List<StructurePiece> pieces, StructureTemplateManager templates, Culture culture, Heraldry heraldry) {
		// Nobody has repaired an abandoned village.
		if (CastleDesign.of(culture) == null || pieces.stream().anyMatch(piece -> path(piece).contains("/zombie/"))) {
			return pieces;
		}

		List<StructurePiece> result = new ArrayList<>(pieces);
		List<BoundingBox> vacated = new ArrayList<>();
		List<CottagePiece> cottages = new ArrayList<>();

		for (int i = 0; i < result.size(); i++) {
			if (result.get(i) instanceof PoolElementStructurePiece house && path(house).contains("/houses/")) {
				CottagePiece cottage = replace(house, pieces, templates, culture, heraldry);

				if (cottage != null) {
					vacated.add(house.getBoundingBox());
					cottages.add(cottage);
					result.set(i, cottage);
				}
			}
		}

		for (int i = 0; i < result.size(); i++) {
			StructurePiece piece = result.get(i);

			if (path(piece).contains("lamp")) {
				BoundingBox box = piece.getBoundingBox();
				BlockPos ground = new BlockPos(box.getCenter().getX(), box.minY(), box.getCenter().getZ());
				result.set(i, new OrnamentPiece(OrnamentPiece.Kind.LAMP, ground, street(ground, pieces), culture, heraldry));
			}
		}

		// The people inside move with their house; sheep and pigs had a yard that is no longer there.
		result.removeIf(piece -> isYardAnimal(path(piece)) && home(piece, vacated) >= 0);

		for (StructurePiece piece : result) {
			String path = path(piece);

			if (path.contains("/villagers/") || path.contains("/cat")) {
				int home = home(piece, vacated);

				if (home >= 0) {
					BlockPos to = cottages.get(home).hallway();
					BoundingBox box = piece.getBoundingBox();
					piece.move(to.getX() - box.minX(), to.getY() - box.minY(), to.getZ() - box.minZ());
				}
			}
		}

		return result;
	}

	/** On which side of a lamp the nearest street runs. */
	private static Direction street(BlockPos lamp, List<StructurePiece> village) {
		Direction best = Direction.SOUTH;
		double nearest = Double.MAX_VALUE;

		for (StructurePiece piece : village) {
			if (isStreet(piece)) {
				BlockPos middle = piece.getBoundingBox().getCenter();
				int dx = middle.getX() - lamp.getX();
				int dz = middle.getZ() - lamp.getZ();

				if (dx * dx + dz * dz < nearest) {
					nearest = dx * dx + dz * dz;
					// Streets are long and narrow: the short way leads onto them.
					boolean alongX = piece.getBoundingBox().getXSpan() > piece.getBoundingBox().getZSpan();
					best = alongX ? dz > 0 ? Direction.SOUTH : Direction.NORTH : dx > 0 ? Direction.EAST : Direction.WEST;
				}
			}
		}

		return best;
	}

	private static String path(StructurePiece piece) {
		return piece instanceof PoolElementStructurePiece pool && pool.getElement() instanceof SinglePoolElement single ? single.getTemplateLocation().getPath() : "";
	}

	private static boolean isYardAnimal(String path) {
		return path.contains("/common/animals/") && !path.contains("cat");
	}

	private static int home(StructurePiece piece, List<BoundingBox> houses) {
		BlockPos middle = piece.getBoundingBox().getCenter();

		for (int i = 0; i < houses.size(); i++) {
			BoundingBox house = houses.get(i);

			if (middle.getX() >= house.minX() && middle.getX() <= house.maxX() && middle.getZ() >= house.minZ() && middle.getZ() <= house.maxZ()) {
				return i;
			}
		}

		return -1;
	}

	private static CottagePiece replace(PoolElementStructurePiece house, List<StructurePiece> village, StructureTemplateManager templates, Culture culture, Heraldry heraldry) {
		String path = path(house);
		String name = path.substring(path.lastIndexOf('/') + 1);
		String trade = WORKSHOPS.keySet().stream().filter(name::contains).findFirst().orElse("");
		int beds = !trade.isEmpty() ? 0 : name.contains("big_house") ? 4 : name.contains("medium_house") ? 2 : name.contains("small_house") ? 1 : -1;

		if (beds < 0) {
			return null;
		}

		// The jigsaw at the door tells where the street is and how high.
		StructureTemplate.JigsawBlockInfo entrance = house.getElement().getShuffledJigsawBlocks(templates, house.getPosition(), house.getRotation(), RandomSource.create(0)).stream()
				.filter(jigsaw -> jigsaw.name().getPath().endsWith("ding_entrance") || jigsaw.name().getPath().endsWith("ling_entrance")).findFirst().orElse(null);

		if (entrance == null) {
			return null;
		}

		BlockPos doorstep = entrance.info().pos();
		Direction out = JigsawBlock.getFrontFacing(entrance.info().state());

		if (out.getAxis() == Direction.Axis.Y) {
			return null;
		}

		Direction inward = out.getOpposite();
		boolean alongX = inward.getAxis() == Direction.Axis.Z;
		BoundingBox box = house.getBoundingBox();
		BoundingBox around = box.inflatedBy(1);
		boolean tight = village.stream().anyMatch(piece -> piece != house && !isStreet(piece) && piece.getBoundingBox().getXSpan() * piece.getBoundingBox().getZSpan() > 9
				&& piece.getBoundingBox().intersects(around.minX(), around.minZ(), around.maxX(), around.maxZ()));
		int front = alongX ? box.getXSpan() : box.getZSpan();
		int deep = alongX ? box.getZSpan() : box.getXSpan();
		int width = size(front, tight);
		int depth = size(deep, tight);
		int along = alongX ? doorstep.getX() : doorstep.getZ();
		int from = alongX ? box.minX() : box.minZ();
		// Grown houses stick out by one on either side, shrunken ones stay close to the street.
		int start = width > front ? from - 1 : Math.clamp(along - width / 2, from, from + front - width);
		int spill = depth > deep ? 1 : 0;
		int minX;
		int minZ;

		if (alongX) {
			minX = start;
			minZ = inward == Direction.SOUTH ? box.minZ() - spill : box.maxZ() + spill - depth + 1;
		} else {
			minX = inward == Direction.EAST ? box.minX() - spill : box.maxX() + spill - depth + 1;
			minZ = start;
		}

		int chance = CastleArt.roll(box.minX(), 3, box.minZ());
		int storeys = beds > 2 || "library".equals(trade) || width >= 9 && depth >= 9 && chance < 45 ? 2 : 1;
		return new CottagePiece(minX, doorstep.getY() - 1, minZ, inward, width, depth, storeys, doorway(along - start, width), trade, beds, culture, heraldry);
	}

	/** Not in a corner, which many peoples cut off. */
	private static int doorway(int along, int width) {
		int corner = width > 8 ? 3 : 2;
		return Math.clamp(along, corner, width - 1 - corner);
	}

	private static int size(int span, boolean tight) {
		return span > LARGEST ? LARGEST : span >= 9 || tight && span >= 7 ? span : span + 2;
	}

	private static boolean isStreet(StructurePiece piece) {
		return piece instanceof PoolElementStructurePiece pool && pool.getElement().getProjection() == StructureTemplatePool.Projection.TERRAIN_MATCHING;
	}
}
