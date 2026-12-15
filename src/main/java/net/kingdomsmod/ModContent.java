package net.kingdomsmod;

import java.util.function.Function;

import com.mojang.serialization.MapCodec;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.kingdomsmod.block.GoodsBlock;
import net.kingdomsmod.block.ThroneBlock;
import net.kingdomsmod.block.WarehouseBlock;
import net.kingdomsmod.entity.CourtierEntity;
import net.kingdomsmod.entity.GuideEntity;
import net.kingdomsmod.entity.KingEntity;
import net.kingdomsmod.entity.SeatEntity;
import net.kingdomsmod.entity.SoldierEntity;
import net.kingdomsmod.entity.WorkerEntity;
import net.kingdomsmod.item.CrownData;
import net.kingdomsmod.item.CrownItem;
import net.kingdomsmod.work.BuildingType;
import net.kingdomsmod.work.Profession;
import net.kingdomsmod.work.EventType;
import net.kingdomsmod.work.TechnologyType;
import net.kingdomsmod.work.UnitType;
import net.kingdomsmod.work.Ways;
import net.kingdomsmod.world.BuildingPiece;
import net.kingdomsmod.world.CastlePiece;
import net.kingdomsmod.world.CottagePiece;
import net.kingdomsmod.world.GatePiece;
import net.kingdomsmod.world.KingdomVillageStructure;
import net.kingdomsmod.world.OrnamentPiece;
import net.kingdomsmod.world.RampartPiece;
import net.kingdomsmod.world.RoadPiece;
import net.kingdomsmod.world.StorehousePiece;
import net.kingdomsmod.world.TowerPiece;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.equipment.Equippable;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;
import net.minecraft.world.level.material.MapColor;

/** Everything the mod adds to the game's registries. */
public final class ModContent {
	public static final StructureType<KingdomVillageStructure> VILLAGE_STRUCTURE = structure("village", KingdomVillageStructure.CODEC);
	public static final StructurePieceType CASTLE_PIECE = piece("castle", CastlePiece::new);
	public static final StructurePieceType TOWER_PIECE = piece("tower", TowerPiece::new);
	public static final StructurePieceType RAMPART_PIECE = piece("rampart", RampartPiece::new);
	public static final StructurePieceType GATE_PIECE = piece("gate", GatePiece::new);
	public static final StructurePieceType ROAD_PIECE = piece("road", RoadPiece::new);
	public static final StructurePieceType STOREHOUSE_PIECE = piece("storehouse", StorehousePiece::new);

	public static final StructurePieceType COTTAGE_PIECE = piece("cottage", CottagePiece::new);
	public static final StructurePieceType ORNAMENT_PIECE = piece("ornament", OrnamentPiece::new);
	public static final StructurePieceType BUILDING_PIECE = piece("building", BuildingPiece::new);

	public static final Block THRONE = block("throne", ThroneBlock::new,
			BlockBehaviour.Properties.of().mapColor(MapColor.GOLD).strength(3.0F, 6.0F).sound(SoundType.WOOD).noOcclusion());

	public static final Block WAREHOUSE = block("warehouse", WarehouseBlock::new, BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(2.5F).sound(SoundType.WOOD).noOcclusion());
	/** Never in anybody's hands: it stands for goods that belong to a settlement. */
	public static final Block GOODS = Registry.register(BuiltInRegistries.BLOCK, Kingdoms.id("goods"), new GoodsBlock(BlockBehaviour.Properties.of()
			.mapColor(MapColor.WOOD).strength(2.0F).sound(SoundType.WOOD).noLootTable().setId(ResourceKey.create(Registries.BLOCK, Kingdoms.id("goods")))));

	public static final DataComponentType<CrownData> CROWN_DATA = Registry.register(BuiltInRegistries.DATA_COMPONENT_TYPE, Kingdoms.id("crown"),
			DataComponentType.<CrownData>builder().persistent(CrownData.CODEC).networkSynchronized(CrownData.STREAM_CODEC).build());
	public static final Item CROWN = item("crown", CrownItem::new, new Item.Properties().stacksTo(1).rarity(Rarity.EPIC).fireResistant()
			.component(net.minecraft.core.component.DataComponents.EQUIPPABLE,
					Equippable.builder(EquipmentSlot.HEAD).setEquipSound(SoundEvents.ARMOR_EQUIP_GOLD).setDamageOnHurt(false).build()));

	public static final EntityType<SeatEntity> SEAT = entity("seat",
			EntityType.Builder.<SeatEntity>of(SeatEntity::new, MobCategory.MISC).sized(0.01F, 0.01F).clientTrackingRange(8).updateInterval(Integer.MAX_VALUE));
	public static final EntityType<KingEntity> KING = entity("king",
			EntityType.Builder.of(KingEntity::new, MobCategory.MISC).sized(0.6F, 1.95F).ridingOffset(-0.6F).clientTrackingRange(10));
	public static final EntityType<SoldierEntity> SOLDIER = entity("soldier",
			EntityType.Builder.of(SoldierEntity::new, MobCategory.MISC).sized(0.6F, 1.95F).ridingOffset(-0.6F).clientTrackingRange(10));

	public static final EntityType<WorkerEntity> WORKER = entity("worker",
			EntityType.Builder.of(WorkerEntity::new, MobCategory.MISC).sized(0.6F, 1.95F).ridingOffset(-0.6F).clientTrackingRange(8));

	/** Merchants on the road. They are made from the books and never saved. */
	public static final EntityType<CourtierEntity> COURTIER = entity("courtier",
			EntityType.Builder.<CourtierEntity>of(CourtierEntity::new, MobCategory.MISC).sized(0.6F, 1.95F).ridingOffset(-0.6F).clientTrackingRange(8).noSave());
	public static final EntityType<GuideEntity> GUIDE = entity("guide",
			EntityType.Builder.<GuideEntity>of(GuideEntity::new, MobCategory.MISC).sized(0.6F, 1.95F).ridingOffset(-0.6F).clientTrackingRange(8).noSave());

	private ModContent() {
	}

	public static void register() {
		FabricDefaultAttributeRegistry.register(KING, KingEntity.createAttributes());
		FabricDefaultAttributeRegistry.register(SOLDIER, SoldierEntity.createAttributes());
		FabricDefaultAttributeRegistry.register(WORKER, WorkerEntity.createAttributes());
		FabricDefaultAttributeRegistry.register(GUIDE, WorkerEntity.createAttributes());
		FabricDefaultAttributeRegistry.register(COURTIER, CourtierEntity.createAttributes());
		Profession.register();
		Ways.register();
		BuildingType.register();
		UnitType.register();
		TechnologyType.register();
		EventType.register();
		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.COMBAT).register(output -> output.accept(CROWN));
		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.FUNCTIONAL_BLOCKS).register(output -> output.accept(THRONE));
	}

	private static StructureType<KingdomVillageStructure> structure(String name, MapCodec<KingdomVillageStructure> codec) {
		return Registry.register(BuiltInRegistries.STRUCTURE_TYPE, Kingdoms.id(name), () -> codec);
	}

	private static StructurePieceType piece(String name, StructurePieceType.ContextlessType factory) {
		return Registry.register(BuiltInRegistries.STRUCTURE_PIECE, Kingdoms.id(name), factory);
	}

	private static Block block(String name, Function<BlockBehaviour.Properties, Block> factory, BlockBehaviour.Properties properties) {
		Block block = Registry.register(BuiltInRegistries.BLOCK, Kingdoms.id(name), factory.apply(properties.setId(ResourceKey.create(Registries.BLOCK, Kingdoms.id(name)))));
		item(name, itemProperties -> new BlockItem(block, itemProperties), new Item.Properties().useBlockDescriptionPrefix());
		return block;
	}

	private static Item item(String name, Function<Item.Properties, Item> factory, Item.Properties properties) {
		return Registry.register(BuiltInRegistries.ITEM, Kingdoms.id(name), factory.apply(properties.setId(ResourceKey.create(Registries.ITEM, Kingdoms.id(name)))));
	}

	private static <T extends Entity> EntityType<T> entity(String name, EntityType.Builder<T> builder) {
		ResourceKey<EntityType<?>> key = ResourceKey.create(Registries.ENTITY_TYPE, Kingdoms.id(name));
		return Registry.register(BuiltInRegistries.ENTITY_TYPE, key, builder.build(key));
	}
}
