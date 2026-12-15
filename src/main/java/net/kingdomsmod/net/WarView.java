package net.kingdomsmod.net;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.kingdomsmod.realm.KingdomsState;
import net.kingdomsmod.realm.Realm;
import net.kingdomsmod.realm.Settlement;
import net.kingdomsmod.war.Cause;
import net.kingdomsmod.war.Occupation;
import net.kingdomsmod.war.Siege;
import net.kingdomsmod.war.Terms;
import net.kingdomsmod.war.War;
import net.kingdomsmod.war.Warlord;
import net.kingdomsmod.work.Campaign;
import net.kingdomsmod.work.Diplomacy;
import net.kingdomsmod.work.Wars;

/**
 * What a ruler knows about wars, his own and those he could begin.
 *
 * @param strength  worth of his soldiers
 * @param weariness how tired of war his people are, in percent
 * @param cost      coins a declaration takes
 * @param campaign  coins a day his armies in the field cost besides their pay
 */
public record WarView(int strength, int weariness, int cost, double campaign, List<Fight> fights, List<Rival> rivals, List<Front> fronts) {
	static final Codec<WarView> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.INT.fieldOf("strength").forGetter(WarView::strength),
			Codec.INT.fieldOf("weariness").forGetter(WarView::weariness),
			Codec.INT.fieldOf("cost").forGetter(WarView::cost),
			Codec.DOUBLE.fieldOf("campaign").forGetter(WarView::campaign),
			Fight.CODEC.listOf().fieldOf("fights").forGetter(WarView::fights),
			Rival.CODEC.listOf().fieldOf("rivals").forGetter(WarView::rivals),
			Front.CODEC.listOf().fieldOf("fronts").forGetter(WarView::fronts)
	).apply(i, WarView::new));

	/** Somebody who may have to pay for peace. */
	public record Purse(double treasury, double income) {
		static final Codec<Purse> CODEC = RecordCodecBuilder.create(i -> i.group(
				Codec.DOUBLE.fieldOf("treasury").forGetter(Purse::treasury),
				Codec.DOUBLE.fieldOf("income").forGetter(Purse::income)
		).apply(i, Purse::new));
	}

	/** A town that could change hands, and how much that would hurt. */
	public record Stake(int town, String name, int realm, double price) {
		static final Codec<Stake> CODEC = RecordCodecBuilder.create(i -> i.group(
				Codec.INT.fieldOf("town").forGetter(Stake::town),
				Codec.STRING.fieldOf("name").forGetter(Stake::name),
				Codec.INT.fieldOf("realm").forGetter(Stake::realm),
				Codec.DOUBLE.fieldOf("price").forGetter(Stake::price)
		).apply(i, Stake::new));
	}

	/**
	 * A war the player is in, or has been called to.
	 *
	 * @param leader   who leads his side
	 * @param enemy    who leads the other
	 * @param called   whether he still has to say if he comes
	 * @param score    how well it goes for his side, -100 to 100
	 * @param pressure how much the enemy would put up with to see the end of it
	 * @param purses   his own and the enemy's, only for those who decide about peace
	 */
	public record Fight(int id, String cause, boolean attacking, int leader, int enemy, boolean called, List<Integer> friends, List<Integer> foes, int score, int days, int lost, int killed, double pressure,
			List<Purse> purses, List<Stake> stakes, Optional<Offer> offer) {
		static final Codec<Fight> CODEC = RecordCodecBuilder.create(i -> i.group(
				Codec.INT.fieldOf("id").forGetter(Fight::id),
				Codec.STRING.fieldOf("cause").forGetter(Fight::cause),
				Codec.BOOL.fieldOf("attacking").forGetter(Fight::attacking),
				Codec.INT.fieldOf("leader").forGetter(Fight::leader),
				Codec.INT.fieldOf("enemy").forGetter(Fight::enemy),
				Codec.BOOL.fieldOf("called").forGetter(Fight::called),
				Codec.INT.listOf().fieldOf("friends").forGetter(Fight::friends),
				Codec.INT.listOf().fieldOf("foes").forGetter(Fight::foes),
				Codec.INT.fieldOf("score").forGetter(Fight::score),
				Codec.INT.fieldOf("days").forGetter(Fight::days),
				Codec.INT.fieldOf("lost").forGetter(Fight::lost),
				Codec.INT.fieldOf("killed").forGetter(Fight::killed),
				Codec.DOUBLE.fieldOf("pressure").forGetter(Fight::pressure),
				Purse.CODEC.listOf().fieldOf("purses").forGetter(Fight::purses),
				Stake.CODEC.listOf().fieldOf("stakes").forGetter(Fight::stakes),
				Offer.CODEC.optionalFieldOf("offer").forGetter(Fight::offer)
		).apply(i, Fight::new));
	}

	/** Peace on the table. */
	public record Offer(int by, Terms terms, int days) {
		static final Codec<Offer> CODEC = RecordCodecBuilder.create(i -> i.group(
				Codec.INT.fieldOf("by").forGetter(Offer::by),
				Terms.CODEC.fieldOf("terms").forGetter(Offer::terms),
				Codec.INT.fieldOf("days").forGetter(Offer::days)
		).apply(i, Offer::new));
	}

	/**
	 * A neighbour as a possible enemy.
	 *
	 * @param causes  reasons to attack him, the best first
	 * @param truce   days until it can be done, 0 if there is no truce
	 * @param friends realms that would be called to help him
	 */
	public record Rival(int id, int strength, List<String> causes, int truce, boolean possible, List<Integer> friends) {
		static final Codec<Rival> CODEC = RecordCodecBuilder.create(i -> i.group(
				Codec.INT.fieldOf("id").forGetter(Rival::id),
				Codec.INT.fieldOf("strength").forGetter(Rival::strength),
				Codec.STRING.listOf().fieldOf("causes").forGetter(Rival::causes),
				Codec.INT.fieldOf("truce").forGetter(Rival::truce),
				Codec.BOOL.fieldOf("possible").forGetter(Rival::possible),
				Codec.INT.listOf().fieldOf("friends").forGetter(Rival::friends)
		).apply(i, Rival::new));
	}

	/**
	 * A town that is fought for.
	 *
	 * @param holder whose soldiers are in it
	 * @param gate   what is left of the gate in percent, -1 without one
	 */
	public record Front(int town, String name, int realm, int holder, boolean threatened, int gate) {
		static final Codec<Front> CODEC = RecordCodecBuilder.create(i -> i.group(
				Codec.INT.fieldOf("town").forGetter(Front::town),
				Codec.STRING.fieldOf("name").forGetter(Front::name),
				Codec.INT.fieldOf("realm").forGetter(Front::realm),
				Codec.INT.fieldOf("holder").forGetter(Front::holder),
				Codec.BOOL.fieldOf("threatened").forGetter(Front::threatened),
				Codec.INT.fieldOf("gate").forGetter(Front::gate)
		).apply(i, Front::new));
	}

	/** Whether the player's soldiers are fighting those of another realm. */
	public boolean isEnemy(int realm) {
		return fights.stream().anyMatch(fight -> !fight.called && fight.foes.contains(realm));
	}

	/** Questions that wait for his answer. */
	public int waiting(int realm) {
		return (int) fights.stream().filter(fight -> fight.called || fight.leader == realm && fight.offer.filter(offer -> offer.by != realm).isPresent()).count();
	}

	static WarView of(KingdomsState state, Realm me) {
		List<Fight> fights = new ArrayList<>();

		for (War war : state.wars().wars()) {
			boolean called = war.called().contains(me.id);

			if (called || war.side(me.id) != 0) {
				fights.add(fight(state, war, me, called));
			}
		}

		List<Rival> rivals = new ArrayList<>();

		for (Realm other : Diplomacy.neighbours(state, me)) {
			rivals.add(new Rival(other.id, (int) Math.round(Wars.strength(state, other)), Wars.causes(state, me, other).stream().map(Cause::id).toList(),
					state.wars().hasTruce(me.id, other.id, state.lastDay()) ? Math.max(1, state.wars().truce(me.id, other.id) - state.lastDay()) : 0, Wars.mayDeclare(state, me, other),
					Wars.friends(state, other).stream().filter(id -> id != me.id).toList()));
		}

		List<Front> fronts = new ArrayList<>();

		for (Settlement town : state.settlements()) {
			Occupation occupation = state.wars().occupation(town.id);
			Siege siege = state.wars().siege(town.id);
			Realm owner = state.realmOf(town);

			if ((occupation != null || siege != null) && (owner == me || state.wars().areAtWar(owner.id, me.id) || state.wars().areComrades(owner.id, me.id))) {
				fronts.add(new Front(town.id, town.name, owner.id, state.holder(town).id, Campaign.isThreatened(town.id),
						town.site.gates().isEmpty() ? -1 : siege == null ? 100 : siege.isBreached() ? 0 : (int) Math.ceil(siege.gate())));
			}
		}

		return new WarView((int) Math.round(Wars.strength(state, me)), (int) Math.round(state.wars().weariness(me.id)), Wars.mobilisation(state, me), Wars.campaign(state, me), fights, rivals, fronts);
	}

	private static Fight fight(KingdomsState state, War war, Realm me, boolean called) {
		int side = called ? Wars.caller(state, war, me) : war.side(me.id);
		int leader = war.leader(side);
		int enemy = war.leader(-side);
		List<Purse> purses = new ArrayList<>();
		List<Stake> stakes = new ArrayList<>();
		Realm foe = state.realm(enemy);

		if (leader == me.id && foe != null) {
			for (Realm realm : List.of(me, foe)) {
				purses.add(new Purse(Math.floor(realm.treasury), Wars.income(state, realm)));
				// What is easiest to get comes first.
				Wars.claims(state, war, realm).stream().sorted(Comparator.comparingDouble(Warlord::price)).forEach(claim -> stakes.add(new Stake(claim.settlement(), state.settlement(claim.settlement()).name, realm.id, Warlord.price(claim))));
			}
		}

		return new Fight(war.id, war.cause.id(), side > 0, leader, enemy, called, List.copyOf(war.people(side)), List.copyOf(war.people(-side)), (int) Math.round(war.score(leader)),
				state.lastDay() - war.started(), war.lost(side), war.lost(-side), foe == null ? 0 : Wars.patience(state, war, foe, Terms.WHITE), purses, stakes,
				Optional.ofNullable(war.proposal).map(proposal -> new Offer(proposal.by(), proposal.terms(), Math.max(0, proposal.expires() - state.lastDay()))));
	}
}
