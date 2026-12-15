package net.kingdomsmod.diplomacy;

import java.util.Map;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.kingdomsmod.rule.Resource;
import net.kingdomsmod.travel.Route;

/** A caravan or a ship on its way with somebody's goods. Its place on the route is kept here, so it travels on where nobody is looking. */
public final class Shipment {
	static final Codec<Shipment> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.INT.fieldOf("id").forGetter(shipment -> shipment.id),
			Codec.INT.optionalFieldOf("contract", 0).forGetter(shipment -> shipment.contract),
			Codec.INT.fieldOf("home").forGetter(shipment -> shipment.home),
			Codec.INT.fieldOf("target").forGetter(shipment -> shipment.target),
			Codec.unboundedMap(Resource.CODEC, Codec.DOUBLE).optionalFieldOf("cargo", Map.of()).forGetter(shipment -> shipment.cargo),
			Codec.DOUBLE.optionalFieldOf("coins", 0.0).forGetter(shipment -> shipment.coins),
			Route.CODEC.fieldOf("route").forGetter(shipment -> shipment.route),
			Codec.DOUBLE.optionalFieldOf("travelled", 0.0).forGetter(shipment -> shipment.travelled),
			Codec.BOOL.optionalFieldOf("back", false).forGetter(shipment -> shipment.back)
	).apply(i, Shipment::new));

	public final int id;
	/** Contract it belongs to, 0 if it is help for a friend. */
	public final int contract;
	/** Settlement that sent it, where it goes back to. */
	public final int home;
	public final int target;
	public Map<Resource, Double> cargo;
	public double coins;
	public Route route;
	public double travelled;
	/** Whether it has delivered and is on its way home. */
	public boolean back;

	public Shipment(int id, int contract, int home, int target, Map<Resource, Double> cargo, double coins, Route route) {
		this(id, contract, home, target, cargo, coins, route, 0, false);
	}

	private Shipment(int id, int contract, int home, int target, Map<Resource, Double> cargo, double coins, Route route, double travelled, boolean back) {
		this.id = id;
		this.contract = contract;
		this.home = home;
		this.target = target;
		this.cargo = cargo;
		this.coins = coins;
		this.route = route;
		this.travelled = travelled;
		this.back = back;
	}

	public Route.Place place() {
		return route.after(travelled);
	}

	/** Moves on. Returns whether it has arrived. */
	public boolean advance(double blocks) {
		travelled = Math.min(route.length(), travelled + blocks);
		return travelled >= route.length() - 0.01;
	}

	public void turnBack(Map<Resource, Double> cargo, double coins) {
		this.cargo = cargo;
		this.coins = coins;
		route = route.reversed();
		travelled = 0;
		back = true;
	}
}
