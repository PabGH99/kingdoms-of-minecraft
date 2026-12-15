package net.kingdomsmod.net;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.kingdomsmod.court.Captive;
import net.kingdomsmod.court.Court;
import net.kingdomsmod.court.CourtBook;
import net.kingdomsmod.court.Faith;
import net.kingdomsmod.court.Kin;
import net.kingdomsmod.court.Match;
import net.kingdomsmod.court.Mission;
import net.kingdomsmod.court.Noble;
import net.kingdomsmod.court.Plot;
import net.kingdomsmod.court.Title;
import net.kingdomsmod.realm.KingdomsState;
import net.kingdomsmod.realm.Realm;
import net.kingdomsmod.realm.Settlement;
import net.kingdomsmod.rule.Resource;
import net.kingdomsmod.work.Courts;
import net.kingdomsmod.work.Diplomacy;
import net.kingdomsmod.work.Spies;
import net.kingdomsmod.work.Statesman;
import net.kingdomsmod.work.Wars;
import net.kingdomsmod.work.Weddings;

/**
 * What a ruler knows about the people around his throne, and about those around others.
 *
 * @param heir   the one who would follow him today, 0 if nobody knows
 * @param named  the one he has named himself, 0 if none
 * @param focus  somebody the player has talked to, 0 if he just opened the page himself, -1 if he is not asking for this page
 */
public record CourtView(int heir, int named, String spouse, List<Person> family, List<Peer> nobles, Optional<Secret> plot, List<Post> army, int watch, Faith faith, boolean tolerant, List<Parish> parishes,
		List<Rival> rivals, List<Prisoner> prisoners, List<Proposal> proposals, List<Trip> trips, int focus) {
	static final Codec<CourtView> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.INT.fieldOf("heir").forGetter(CourtView::heir),
			Codec.INT.fieldOf("named").forGetter(CourtView::named),
			Codec.STRING.fieldOf("spouse").forGetter(CourtView::spouse),
			Person.CODEC.listOf().fieldOf("family").forGetter(CourtView::family),
			Peer.CODEC.listOf().fieldOf("nobles").forGetter(CourtView::nobles),
			Secret.CODEC.optionalFieldOf("plot").forGetter(CourtView::plot),
			Post.CODEC.listOf().fieldOf("army").forGetter(CourtView::army),
			Codec.INT.fieldOf("watch").forGetter(CourtView::watch),
			Faith.CODEC.fieldOf("faith").forGetter(CourtView::faith),
			Codec.BOOL.fieldOf("tolerant").forGetter(CourtView::tolerant),
			Parish.CODEC.listOf().fieldOf("parishes").forGetter(CourtView::parishes),
			Rival.CODEC.listOf().fieldOf("rivals").forGetter(CourtView::rivals),
			Prisoner.CODEC.listOf().fieldOf("prisoners").forGetter(CourtView::prisoners),
			Proposal.CODEC.listOf().fieldOf("proposals").forGetter(CourtView::proposals),
			Trip.CODEC.listOf().fieldOf("trips").forGetter(CourtView::trips),
			Codec.INT.fieldOf("focus").forGetter(CourtView::focus)
	).apply(i, CourtView::new));

	/** @param free whether a wedding can be arranged */
	public record Person(int id, String name, String nature, int age, boolean child, boolean adult, boolean free, boolean absent, String spouse) {
		static final Codec<Person> CODEC = RecordCodecBuilder.create(i -> i.group(
				Codec.INT.fieldOf("id").forGetter(Person::id),
				Codec.STRING.fieldOf("name").forGetter(Person::name),
				Codec.STRING.fieldOf("nature").forGetter(Person::nature),
				Codec.INT.fieldOf("age").forGetter(Person::age),
				Codec.BOOL.fieldOf("child").forGetter(Person::child),
				Codec.BOOL.fieldOf("adult").forGetter(Person::adult),
				Codec.BOOL.fieldOf("free").forGetter(Person::free),
				Codec.BOOL.fieldOf("absent").forGetter(Person::absent),
				Codec.STRING.fieldOf("spouse").forGetter(Person::spouse)
		).apply(i, Person::new));
	}

	public record Motive(String key, int weight) {
		static final Codec<Motive> CODEC = RecordCodecBuilder.create(i -> i.group(
				Codec.STRING.fieldOf("key").forGetter(Motive::key),
				Codec.INT.fieldOf("weight").forGetter(Motive::weight)
		).apply(i, Motive::new));
	}

	/** A noble. @param free whether he can marry into the ruler's house */
	public record Peer(int id, String name, Title title, String town, String nature, int loyalty, List<Motive> motives, boolean free, boolean absent) {
		static final Codec<Peer> CODEC = RecordCodecBuilder.create(i -> i.group(
				Codec.INT.fieldOf("id").forGetter(Peer::id),
				Codec.STRING.fieldOf("name").forGetter(Peer::name),
				Title.CODEC.fieldOf("title").forGetter(Peer::title),
				Codec.STRING.fieldOf("town").forGetter(Peer::town),
				Codec.STRING.fieldOf("nature").forGetter(Peer::nature),
				Codec.INT.fieldOf("loyalty").forGetter(Peer::loyalty),
				Motive.CODEC.listOf().fieldOf("motives").forGetter(Peer::motives),
				Codec.BOOL.fieldOf("free").forGetter(Peer::free),
				Codec.BOOL.fieldOf("absent").forGetter(Peer::absent)
		).apply(i, Peer::new));
	}

	/** What the ruler has heard about a plot. @param name who is behind it, empty if nobody knows */
	public record Secret(boolean soldiers, String name) {
		static final Codec<Secret> CODEC = RecordCodecBuilder.create(i -> i.group(
				Codec.BOOL.fieldOf("soldiers").forGetter(Secret::soldiers),
				Codec.STRING.fieldOf("name").forGetter(Secret::name)
		).apply(i, Secret::new));
	}

	/** How the soldiers of a town feel about their ruler. */
	public record Post(String town, int fidelity) {
		static final Codec<Post> CODEC = RecordCodecBuilder.create(i -> i.group(
				Codec.STRING.fieldOf("town").forGetter(Post::town),
				Codec.INT.fieldOf("fidelity").forGetter(Post::fidelity)
		).apply(i, Post::new));
	}

	/** What a town believes in. @param conversion from 0 to 1, how far it is from the faith of its ruler */
	public record Parish(String town, Faith faith, double conversion) {
		static final Codec<Parish> CODEC = RecordCodecBuilder.create(i -> i.group(
				Codec.STRING.fieldOf("town").forGetter(Parish::town),
				Faith.CODEC.fieldOf("faith").forGetter(Parish::faith),
				Codec.DOUBLE.fieldOf("conversion").forGetter(Parish::conversion)
		).apply(i, Parish::new));
	}

	/** Somebody abroad who could be married. @param scores what their ruler thinks of each of those the player can offer, without a dowry: yes from 0 on */
	public record Single(int id, String name, List<Integer> scores) {
		static final Codec<Single> CODEC = RecordCodecBuilder.create(i -> i.group(
				Codec.INT.fieldOf("id").forGetter(Single::id),
				Codec.STRING.fieldOf("name").forGetter(Single::name),
				Codec.INT.listOf().fieldOf("scores").forGetter(Single::scores)
		).apply(i, Single::new));
	}

	/** Figures a spy has brought home. */
	public record Figures(int soldiers, int treasury, String aim, List<Integer> stock, int discontent) {
		static final Codec<Figures> CODEC = RecordCodecBuilder.create(i -> i.group(
				Codec.INT.fieldOf("soldiers").forGetter(Figures::soldiers),
				Codec.INT.fieldOf("treasury").forGetter(Figures::treasury),
				Codec.STRING.fieldOf("aim").forGetter(Figures::aim),
				Codec.INT.listOf().fieldOf("stock").forGetter(Figures::stock),
				Codec.INT.fieldOf("discontent").forGetter(Figures::discontent)
		).apply(i, Figures::new));
	}

	/**
	 * Another realm, seen from the palace windows.
	 *
	 * @param income  coins a day, to judge what a dowry is worth
	 * @param chances of success for each {@link Mission}, in percent
	 */
	public record Rival(int id, Faith faith, boolean related, double income, List<Single> singles, List<Integer> chances, Optional<Figures> figures) {
		static final Codec<Rival> CODEC = RecordCodecBuilder.create(i -> i.group(
				Codec.INT.fieldOf("id").forGetter(Rival::id),
				Faith.CODEC.fieldOf("faith").forGetter(Rival::faith),
				Codec.BOOL.fieldOf("related").forGetter(Rival::related),
				Codec.DOUBLE.fieldOf("income").forGetter(Rival::income),
				Single.CODEC.listOf().fieldOf("singles").forGetter(Rival::singles),
				Codec.INT.listOf().fieldOf("chances").forGetter(Rival::chances),
				Figures.CODEC.optionalFieldOf("figures").forGetter(Rival::figures)
		).apply(i, Rival::new));
	}

	/** @param held whether the player is the one with the key */
	public record Prisoner(int id, String kind, String name, int realm, boolean held, int days, int asked, int fair) {
		static final Codec<Prisoner> CODEC = RecordCodecBuilder.create(i -> i.group(
				Codec.INT.fieldOf("id").forGetter(Prisoner::id),
				Codec.STRING.fieldOf("kind").forGetter(Prisoner::kind),
				Codec.STRING.fieldOf("name").forGetter(Prisoner::name),
				Codec.INT.fieldOf("realm").forGetter(Prisoner::realm),
				Codec.BOOL.fieldOf("held").forGetter(Prisoner::held),
				Codec.INT.fieldOf("days").forGetter(Prisoner::days),
				Codec.INT.fieldOf("asked").forGetter(Prisoner::asked),
				Codec.INT.fieldOf("fair").forGetter(Prisoner::fair)
		).apply(i, Prisoner::new));
	}

	/** A hand asked for. @param own the one of the player's house, @param other the one of the other */
	public record Proposal(int id, int realm, boolean incoming, String own, String other, int dowry, int days) {
		static final Codec<Proposal> CODEC = RecordCodecBuilder.create(i -> i.group(
				Codec.INT.fieldOf("id").forGetter(Proposal::id),
				Codec.INT.fieldOf("realm").forGetter(Proposal::realm),
				Codec.BOOL.fieldOf("incoming").forGetter(Proposal::incoming),
				Codec.STRING.fieldOf("own").forGetter(Proposal::own),
				Codec.STRING.fieldOf("other").forGetter(Proposal::other),
				Codec.INT.fieldOf("dowry").forGetter(Proposal::dowry),
				Codec.INT.fieldOf("days").forGetter(Proposal::days)
		).apply(i, Proposal::new));
	}

	/** A spy on the road. */
	public record Trip(int realm, Mission mission, String name, int days) {
		static final Codec<Trip> CODEC = RecordCodecBuilder.create(i -> i.group(
				Codec.INT.fieldOf("realm").forGetter(Trip::realm),
				Mission.CODEC.fieldOf("mission").forGetter(Trip::mission),
				Codec.STRING.fieldOf("name").forGetter(Trip::name),
				Codec.INT.fieldOf("days").forGetter(Trip::days)
		).apply(i, Trip::new));
	}

	private static String spouse(CourtBook book, Realm realm, int person) {
		Match match = book.match(realm.id, person);
		return match == null ? "" : match.partner(realm.id, person);
	}

	static CourtView of(KingdomsState state, Realm realm, int focus) {
		CourtBook book = state.court();
		Court court = Courts.of(state, realm);
		List<Integer> singles = Weddings.singles(state, realm);
		List<Person> family = court.family().stream()
				.map(kin -> new Person(kin.id, kin.fullName(), kin.nature.id(), kin.age(), kin.tie() == Kin.Tie.CHILD, kin.isAdult(), Weddings.isFree(state, realm, kin.id), Courts.isAbsent(state, kin.id), spouse(book, realm, kin.id)))
				.toList();
		List<Peer> nobles = court.nobles().stream().sorted(java.util.Comparator.comparingInt((Noble noble) -> -noble.title().ordinal()).thenComparingInt(noble -> noble.id)).map(noble -> {
			Settlement town = state.settlement(noble.town);
			return new Peer(noble.id, noble.fullName(), noble.title(), town == null ? "" : town.name, noble.nature.id(), (int) Math.round(noble.loyalty()),
					Courts.reasons(state, realm, noble).stream().map(reason -> new Motive(reason.motive().translationKey(), (int) Math.round(reason.weight()))).filter(motive -> motive.weight != 0).toList(),
					Weddings.isFree(state, realm, noble.id), Courts.isAbsent(state, noble.id));
		}).toList();
		Plot plot = court.plot;
		List<Rival> rivals = new ArrayList<>();

		for (Realm other : Diplomacy.neighbours(state, realm)) {
			List<Single> theirs = other.ruler == null || Wars.areAtWar(state, realm, other) ? List.of() : Weddings.singles(state, other).stream()
					.map(person -> new Single(person, Courts.name(state, other, person), singles.stream().map(own -> (int) Math.floor(Weddings.consent(state, other, person, realm, own, 0))).toList())).toList();
			List<Settlement> towns = state.settlementsOf(other);
			Optional<Figures> figures = !book.knows(realm.id, other.id) ? Optional.empty()
					: Optional.of(new Figures(towns.stream().mapToInt(Settlement::soldiers).sum(), (int) other.treasury, Statesman.aim(state, other).translationKey(),
							java.util.Arrays.stream(Resource.values()).map(resource -> (int) towns.stream().mapToDouble(town -> town.stock.getOrDefault(resource, 0.0)).sum()).toList(),
							(int) Courts.seated(state, Courts.of(state, other)).stream().filter(noble -> noble.loyalty() < net.kingdomsmod.court.Intrigue.DISLOYAL).count()));
			rivals.add(new Rival(other.id, Courts.of(state, other).faith, book.areRelated(realm.id, other.id), Math.max(4, Wars.income(state, other)), theirs,
					java.util.Arrays.stream(Mission.values()).map(mission -> (int) Math.round(Spies.chance(state, other, mission) * 100)).toList(), figures));
		}

		List<Prisoner> prisoners = book.captives().stream().filter(captive -> captive.holder() == realm.id || captive.from() == realm.id)
				// Those in the own cells come first.
				.sorted(java.util.Comparator.comparing(captive -> captive.holder() != realm.id))
				.map(captive -> new Prisoner(captive.id(), captive.kind().id(), captive.name(), captive.holder() == realm.id ? captive.from() : captive.holder(), captive.holder() == realm.id, captive.days(),
						(int) captive.asked(), captive.kind().ransom()))
				.toList();
		List<Proposal> proposals = book.suits().stream().filter(suit -> suit.from() == realm.id || suit.to() == realm.id).flatMap(suit -> {
			boolean incoming = suit.to() == realm.id;
			Realm other = state.realm(incoming ? suit.from() : suit.to());
			return other == null ? java.util.stream.Stream.empty() : java.util.stream.Stream.of(new Proposal(suit.id(), other.id, incoming, Courts.name(state, realm, incoming ? suit.otherKin() : suit.kin()),
					Courts.name(state, other, incoming ? suit.kin() : suit.otherKin()), (int) suit.dowry(), suit.days()));
		}).toList();
		return new CourtView(Courts.heir(state, realm).map(heir -> heir.id()).orElse(0), court.heir(), singles.contains(Match.RULER) ? "" : spouse(book, realm, Match.RULER), family, nobles,
				plot == null || !plot.rumoured() ? Optional.empty() : Optional.of(new Secret(plot.soldiers(), plot.exposed() ? plot.name() : "")),
				state.settlementsOf(realm).stream().map(town -> new Post(town.name, (int) Math.round(Courts.fidelity(realm, town)))).toList(), court.watch(), court.faith, court.tolerant,
				state.settlementsOf(realm).stream().map(town -> new Parish(town.name, Courts.faith(state, town), book.conversion(town.id))).toList(), rivals, prisoners, proposals,
				book.errands().stream().filter(errand -> errand.from() == realm.id).map(errand -> new Trip(errand.to(), errand.mission(), errand.name(), Math.max(1, (int) Math.ceil(errand.days())))).toList(), focus);
	}

	/** Whether a prisoner is one of the player's own people, caught plotting. */
	public static boolean isTraitor(Prisoner prisoner) {
		return prisoner.kind.equals(Captive.Kind.TRAITOR.id());
	}
}
