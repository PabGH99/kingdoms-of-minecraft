package net.kingdomsmod.work;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import net.kingdomsmod.Kingdoms;
import net.kingdomsmod.realm.Garrison;
import net.kingdomsmod.realm.KingdomsState;
import net.kingdomsmod.realm.Realm;
import net.kingdomsmod.realm.Settlement;
import net.kingdomsmod.rule.Resource;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.level.block.Block;
import net.minecraft.core.BlockPos;

/** Turns items into warehouse goods and back. The numbers in the warehouse are the truth; items are how players touch them. */
public final class Goods {
	/** Nutrition of the loaf of bread that counts as one ration. */
	private static final double RATION = 5;
	/** Goods needed for one tool: as much as the iron in it. */
	private static final int TOOL_WORTH = 3;
	private static final double REACH = 10;
	/** Units a thief tears out of a pile. */
	private static final int LOOT = 16;

	private Goods() {
	}

	private static TagKey<Item> tag(Resource resource) {
		return TagKey.create(Registries.ITEM, Kingdoms.id("goods/" + resource.id()));
	}

	/** Units one item is worth, 0 if it is not that kind of goods. */
	public static double worth(Resource resource, ItemStack stack) {
		if (stack.isEmpty() || !stack.is(tag(resource))) {
			return 0;
		}

		return switch (resource) {
			case FOOD -> {
				FoodProperties food = stack.get(DataComponents.FOOD);
				yield food == null ? 1 / 3.0 : food.nutrition() / RATION;
			}
			case TOOLS -> stack.isDamaged() ? 0 : TOOL_WORTH;
			default -> 1;
		};
	}

	private static ItemStack item(Resource resource) {
		return new ItemStack(switch (resource) {
			case FOOD -> Items.BREAD;
			case WOOD -> Items.OAK_LOG;
			case STONE -> Items.COBBLESTONE;
			case IRON -> Items.IRON_INGOT;
			case TOOLS -> Items.IRON_PICKAXE;
		});
	}

	private static int unitsPerItem(Resource resource) {
		return resource == Resource.TOOLS ? TOOL_WORTH : 1;
	}

	public static boolean atWarehouse(ServerPlayer player, Settlement settlement) {
		return settlement.storehouse != null && player.level().dimension() == net.minecraft.world.level.Level.OVERWORLD
				&& settlement.storehouse.desk().closerToCenterThan(player.position(), REACH);
	}

	/** Empties the pockets of a player of everything but what he fights, works and stays alive with. */
	public static void depositAll(ServerPlayer player, Settlement settlement) {
		if (!atWarehouse(player, settlement)) {
			return;
		}

		int items = 0;

		for (Resource resource : Resource.values()) {
			// Tools and weapons are handed in one kind at a time, on purpose.
			if (resource != Resource.TOOLS) {
				items += take(player, settlement, resource, Integer.MAX_VALUE, 9);
			}
		}

		player.sendSystemMessage(Component.translatable(items == 0 ? "message.kingdoms.warehouse.nothing_at_all" : "message.kingdoms.warehouse.all", items));
	}

	/** Hands in up to {@code limit} items. What does not fit stays with the player. */
	public static void deposit(ServerPlayer player, Settlement settlement, Resource resource, int limit) {
		if (limit <= 0 || !atWarehouse(player, settlement)) {
			return;
		}

		if (take(player, settlement, resource, limit, 0) == 0) {
			double room = Labour.capacity(settlement, resource) - settlement.stock.getOrDefault(resource, 0.0);
			player.sendSystemMessage(Component.translatable(room < 1 ? "message.kingdoms.warehouse.full" : "message.kingdoms.warehouse.nothing", name(resource)));
		}
	}

	/** @param from first slot to look in: the bar at hand comes before the bag */
	private static int take(ServerPlayer player, Settlement settlement, Resource resource, int limit, int from) {

		double room = Labour.capacity(settlement, resource) - settlement.stock.getOrDefault(resource, 0.0);
		double given = 0;
		int items = 0;

		for (int slot = from; slot < player.getInventory().getContainerSize() && items < limit; slot++) {
			ItemStack stack = player.getInventory().getItem(slot);
			double each = worth(resource, stack);

			// Worn armour and the held crown are not merchandise: only the main slots count.
			if (each <= 0 || slot >= 36 || from > 0 && (stack.getRarity() != Rarity.COMMON || stack.has(DataComponents.CUSTOM_NAME))) {
				continue;
			}

			int count = Math.min(Math.min(stack.getCount(), limit - items), (int) Math.floor((room - given) / each));

			if (count > 0) {
				stack.shrink(count);
				given += count * each;
				items += count;
			}
		}

		if (items > 0) {
			settlement.stock.merge(resource, given, Double::sum);
			KingdomsState.get(player.level().getServer()).setDirty();
		}

		return items;
	}

	public static void withdraw(ServerPlayer player, Settlement settlement, Resource resource, int limit) {
		if (limit <= 0 || !atWarehouse(player, settlement)) {
			return;
		}

		int units = unitsPerItem(resource);
		int items = (int) Math.min(limit, Math.floor(settlement.stock.getOrDefault(resource, 0.0) / units));

		if (items > 0) {
			settlement.stock.merge(resource, (double) -items * units, Double::sum);
			KingdomsState.get(player.level().getServer()).setDirty();

			for (ItemStack stack : stacks(resource, items)) {
				if (!player.getInventory().add(stack)) {
					player.drop(stack, false);
				}
			}
		}
	}

	private static List<ItemStack> stacks(Resource resource, int items) {
		List<ItemStack> stacks = new ArrayList<>();

		while (items > 0) {
			ItemStack stack = item(resource);
			stack.setCount(Math.min(items, stack.getMaxStackSize()));
			items -= stack.getCount();
			stacks.add(stack);
		}

		return stacks;
	}

	/** Somebody breaks into a pile: he gets what he can grab, and the garrison notices. */
	public static void plunder(ServerLevel level, BlockPos pos, ServerPlayer culprit, Resource resource) {
		KingdomsState state = KingdomsState.get(level.getServer());
		Settlement settlement = state.settlementAt(pos);

		if (settlement == null || settlement.storehouse == null || !settlement.storehouse.holds(pos)) {
			return;
		}

		int units = unitsPerItem(resource);
		int items = (int) Math.floor(Math.min(LOOT, settlement.stock.getOrDefault(resource, 0.0)) / units);
		settlement.stock.merge(resource, (double) -items * units, Double::sum);
		state.setDirty();
		stacks(resource, items).forEach(stack -> Block.popResource(level, pos, stack));
		Realm realm = state.realmOf(settlement);

		if (!realm.isRuledBy(culprit.getUUID()) && !culprit.isCreative()) {
			Garrison.alarm(settlement, culprit);
			culprit.sendOverlayMessage(Component.translatable("message.kingdoms.warehouse.thief", settlement.name));
		}
	}

	/** Goods from a broken load, for whoever picks them up. */
	public static void scatter(ServerLevel level, BlockPos pos, Resource resource, double units) {
		stacks(resource, (int) Math.floor(Math.min(units, LOOT * 4) / unitsPerItem(resource))).forEach(stack -> Block.popResource(level, pos, stack));
	}

	public static Component name(Resource resource) {
		return Component.translatable(resource.translationKey());
	}

	/** "24 Wood, 6 Iron". */
	public static Component list(Map<Resource, Double> goods) {
		MutableComponent text = Component.empty();
		boolean first = true;

		for (Resource resource : Resource.values()) {
			long amount = Math.round(goods.getOrDefault(resource, 0.0));

			if (amount > 0) {
				text.append(first ? "" : ", ").append(amount + " ").append(name(resource));
				first = false;
			}
		}

		return text;
	}
}
