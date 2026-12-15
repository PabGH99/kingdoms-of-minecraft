package net.kingdomsmod.army;

import java.util.Locale;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * A company: a few soldiers under a captain, who go where they are told. Its place on the map is kept
 * here, so it marches on even where nobody is looking.
 */
public final class Squad {
	public enum Order {
		/** Share the posts of the town with everybody else; also the way to call people home. */
		GARRISON,
		/** Walk the rounds outside the town. */
		PATROL,
		/** Go with the sovereign. */
		FOLLOW,
		/** Stand at a given place. */
		HOLD,
		/** Go to another settlement and stay there. */
		MARCH;

		static final Codec<Order> CODEC = Codec.STRING.xmap(Order::byId, Order::id);

		public String id() {
			return name().toLowerCase(Locale.ROOT);
		}

		public static Order byId(String id) {
			for (Order order : values()) {
				if (order.id().equals(id)) {
					return order;
				}
			}

			return GARRISON;
		}

		public String translationKey() {
			return "order.kingdoms." + id();
		}
	}

	static final Codec<Squad> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.INT.fieldOf("id").forGetter(squad -> squad.id),
			Codec.INT.optionalFieldOf("captain", 0).forGetter(squad -> squad.captain),
			Codec.INT.optionalFieldOf("contract", 0).forGetter(squad -> squad.contract),
			Formation.CODEC.optionalFieldOf("formation", Formation.LINE).forGetter(squad -> squad.formation),
			Order.CODEC.optionalFieldOf("order", Order.GARRISON).forGetter(squad -> squad.order),
			Codec.INT.optionalFieldOf("target", 0).forGetter(squad -> squad.target),
			Codec.DOUBLE.optionalFieldOf("goal_x", 0.0).forGetter(squad -> squad.goalX),
			Codec.DOUBLE.optionalFieldOf("goal_z", 0.0).forGetter(squad -> squad.goalZ),
			Codec.BOOL.optionalFieldOf("away", false).forGetter(squad -> squad.away),
			Codec.DOUBLE.optionalFieldOf("x", 0.0).forGetter(squad -> squad.x),
			Codec.DOUBLE.optionalFieldOf("z", 0.0).forGetter(squad -> squad.z),
			Codec.FLOAT.optionalFieldOf("yaw", 0F).forGetter(squad -> squad.yaw),
			Codec.INT.optionalFieldOf("leg", 0).forGetter(squad -> squad.leg),
			Codec.DOUBLE.optionalFieldOf("provisions", 0.0).forGetter(squad -> squad.provisions),
			Codec.INT.optionalFieldOf("hungry", 0).forGetter(squad -> squad.hungry),
			Codec.FLOAT.optionalFieldOf("goal_yaw", 0F).forGetter(squad -> squad.goalYaw)
	).apply(i, Squad::new));

	public final int id;
	int captain;
	/** Contract of a hired band, 0 for the realm's own people. */
	final int contract;
	public Formation formation;
	Order order;
	/** Settlement to march to. */
	int target;
	double goalX;
	double goalZ;
	/** Which way to look once there. */
	float goalYaw;
	/** Whether it has left the posts at home. It stays so until it is back inside the town. */
	boolean away;
	/** Where the company is, or rather its banner: people stand around it in formation. */
	public double x;
	public double z;
	/** The way it faces, in degrees as Minecraft counts them. */
	public float yaw;
	/** Part of the rounds it is walking. */
	public int leg;
	/** Days it can go on without a warehouse at hand. */
	double provisions;
	/** Days without anything to eat. */
	int hungry;

	Squad(int id, int contract) {
		this(id, 0, contract, Formation.LINE, Order.GARRISON, 0, 0, 0, false, 0, 0, 0, 0, 0, 0, 0);
	}

	private Squad(int id, int captain, int contract, Formation formation, Order order, int target, double goalX, double goalZ, boolean away, double x, double z, float yaw, int leg,
			double provisions, int hungry, float goalYaw) {
		this.id = id;
		this.captain = captain;
		this.contract = contract;
		this.formation = formation;
		this.order = order;
		this.target = target;
		this.goalX = goalX;
		this.goalZ = goalZ;
		this.away = away;
		this.x = x;
		this.z = z;
		this.yaw = yaw;
		this.leg = leg;
		this.provisions = provisions;
		this.hungry = hungry;
		this.goalYaw = goalYaw;
	}

	public int captain() {
		return captain;
	}

	public int contract() {
		return contract;
	}

	public Order order() {
		return order;
	}

	public int target() {
		return target;
	}

	public double goalX() {
		return goalX;
	}

	public double goalZ() {
		return goalZ;
	}

	public float goalYaw() {
		return goalYaw;
	}

	public int hungryDays() {
		return hungry;
	}

	public boolean isAway() {
		return away;
	}

	public double provisions() {
		return provisions;
	}

	public boolean isHungry() {
		return hungry > 0;
	}

	public double distanceTo(double x, double z) {
		return Math.hypot(this.x - x, this.z - z);
	}

	/**
	 * Takes new orders. Anything but garrison duty makes the company leave its posts.
	 *
	 * @param target settlement to go to, for {@link Order#MARCH}
	 * @param x      place to go to or to hold; not used by the other orders
	 */
	public void obey(Order order, int target, double x, double z, float yaw) {
		this.order = order;
		this.target = target;
		this.goalX = x;
		this.goalZ = z;
		this.goalYaw = yaw;
		this.leg = 0;
	}

	/** Falls in at a given place, ready to leave. */
	public void depart(double x, double z) {
		if (!away) {
			away = true;
			this.x = x;
			this.z = z;
			hungry = 0;
		}
	}

	public void arriveHome() {
		away = false;
		provisions = 0;
		hungry = 0;
	}

	/** Fills the packs, out of somebody's warehouse. Returns the food taken. */
	public double load(int people, double days, double food) {
		double wanted = Math.max(0, days - provisions) * people;
		double taken = Math.min(wanted, Math.max(0, food));
		provisions += people == 0 ? 0 : taken / people;

		if (provisions >= 1) {
			hungry = 0;
		}

		return taken;
	}

	/** A day on the road. */
	void eat(double thrift) {
		if (provisions > 0) {
			provisions = Math.max(0, provisions - 1 / (1 + thrift));
			hungry = 0;
		} else {
			hungry++;
		}
	}

	/**
	 * Moves the company on, no further than its goal.
	 *
	 * @return whether it has got there
	 */
	public boolean advance(double toX, double toZ, double step) {
		double distance = distanceTo(toX, toZ);

		if (distance > 0.5) {
			yaw = (float) Math.toDegrees(Math.atan2(x - toX, toZ - z));
		}

		if (distance <= step) {
			x = toX;
			z = toZ;
			return true;
		}

		x += (toX - x) / distance * step;
		z += (toZ - z) / distance * step;
		return false;
	}
}
