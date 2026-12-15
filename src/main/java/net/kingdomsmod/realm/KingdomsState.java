package net.kingdomsmod.realm;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.kingdomsmod.Kingdoms;
import net.kingdomsmod.court.CourtBook;
import net.kingdomsmod.diplomacy.Ledger;
import net.kingdomsmod.land.LandBook;
import net.kingdomsmod.progress.ProgressBook;
import net.kingdomsmod.war.Occupation;
import net.kingdomsmod.war.WarBook;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import org.jspecify.annotations.Nullable;

/** Everything the mod remembers about the world, saved with it. Entities only mirror what is here. */
public final class KingdomsState extends SavedData {
	private static final int CHRONICLE_LIMIT = 400;

	private static final Codec<KingdomsState> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.INT.fieldOf("next_id").forGetter(s -> s.nextId),
			Codec.INT.fieldOf("last_day").forGetter(s -> s.lastDay),
			Settlement.CODEC.listOf().fieldOf("settlements").forGetter(s -> List.copyOf(s.settlements.values())),
			Realm.CODEC.listOf().fieldOf("realms").forGetter(s -> List.copyOf(s.realms.values())),
			ChronicleEntry.CODEC.listOf().fieldOf("chronicle").forGetter(s -> List.copyOf(s.chronicle)),
			Ledger.CODEC.optionalFieldOf("diplomacy").forGetter(s -> Optional.of(s.diplomacy)),
			WarBook.CODEC.optionalFieldOf("wars").forGetter(s -> Optional.of(s.wars)),
			LandBook.CODEC.optionalFieldOf("land").forGetter(s -> Optional.of(s.lands)),
			CourtBook.CODEC.optionalFieldOf("court").forGetter(s -> Optional.of(s.court)),
			ProgressBook.CODEC.optionalFieldOf("progress").forGetter(s -> Optional.of(s.progress))
	).apply(i, KingdomsState::new));

	// Fabric API accepts a null data fixer type for modded data.
	private static final SavedDataType<KingdomsState> TYPE = new SavedDataType<>(Kingdoms.id("world"), KingdomsState::new, CODEC, null);

	private int nextId;
	private int lastDay;
	/** Written down since anybody last asked. Not saved. */
	private final List<ChronicleEntry> news = new ArrayList<>();
	private final Map<Integer, Settlement> settlements = new TreeMap<>();
	private final Map<Integer, Realm> realms = new TreeMap<>();
	private final List<ChronicleEntry> chronicle;
	private final Ledger diplomacy;
	private final WarBook wars;
	private final LandBook lands;
	private final CourtBook court;
	private final ProgressBook progress;

	public KingdomsState() {
		this(1, -1, List.of(), List.of(), List.of(), Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty());
	}

	private KingdomsState(int nextId, int lastDay, List<Settlement> settlements, List<Realm> realms, List<ChronicleEntry> chronicle, Optional<Ledger> diplomacy, Optional<WarBook> wars,
			Optional<LandBook> lands, Optional<CourtBook> court, Optional<ProgressBook> progress) {
		this.nextId = nextId;
		this.lastDay = lastDay;
		settlements.forEach(settlement -> this.settlements.put(settlement.id, settlement));
		realms.forEach(realm -> this.realms.put(realm.id, realm));
		this.chronicle = new ArrayList<>(chronicle);
		this.diplomacy = diplomacy.orElseGet(Ledger::new);
		this.wars = wars.orElseGet(WarBook::new);
		this.lands = lands.orElseGet(LandBook::new);
		this.court = court.orElseGet(CourtBook::new);
		this.progress = progress.orElseGet(ProgressBook::new);
	}

	public static KingdomsState get(MinecraftServer server) {
		return server.overworld().getDataStorage().computeIfAbsent(TYPE);
	}

	int takeId() {
		setDirty();
		return nextId++;
	}

	public List<ChronicleEntry> takeNews() {
		List<ChronicleEntry> taken = List.copyOf(news);
		news.clear();
		return taken;
	}

	public int lastDay() {
		return lastDay;
	}

	void setLastDay(int day) {
		lastDay = day;
		setDirty();
	}

	public Collection<Settlement> settlements() {
		return settlements.values();
	}

	public Collection<Realm> realms() {
		return realms.values();
	}

	public @Nullable Settlement settlement(int id) {
		return settlements.get(id);
	}

	public @Nullable Realm realm(int id) {
		return realms.get(id);
	}

	public Realm realmOf(Settlement settlement) {
		return realms.get(settlement.realmId);
	}

	public List<Settlement> settlementsOf(Realm realm) {
		return settlements.values().stream().filter(settlement -> settlement.realmId == realm.id).toList();
	}

	public @Nullable Realm realmRuledBy(UUID player) {
		for (Realm realm : realms.values()) {
			if (realm.isRuledBy(player)) {
				return realm;
			}
		}

		return null;
	}

	public @Nullable Settlement settlementAt(BlockPos pos) {
		for (Settlement settlement : settlements.values()) {
			if (settlement.covers(pos)) {
				return settlement;
			}
		}

		return null;
	}

	public @Nullable Settlement nearest(BlockPos pos) {
		return settlements.values().stream().min(Comparator.comparingDouble(s -> s.site.center().distSqr(pos))).orElse(null);
	}

	public boolean knowsVillage(long startChunk) {
		for (Settlement settlement : settlements.values()) {
			if (settlement.startChunk == startChunk) {
				return true;
			}
		}

		return false;
	}

	public Set<String> settlementNames() {
		Set<String> names = new HashSet<>();
		settlements.values().forEach(settlement -> names.add(settlement.name));
		return names;
	}

	void add(Settlement settlement, Realm realm) {
		settlements.put(settlement.id, settlement);
		realms.put(realm.id, realm);
		setDirty();
	}

	void removeRealm(Realm realm) {
		realms.remove(realm.id);
		diplomacy.forget(realm.id);
		lands.forget(realm.id);
		court.forget(realm.id);
		progress.forget(realm.id);
		List<Settlement> held = settlements.values().stream().filter(settlement -> wars.occupation(settlement.id) != null).toList();
		wars.forget(realm.id);
		held.stream().filter(settlement -> wars.occupation(settlement.id) == null).forEach(this::repaint);
		setDirty();
	}

	/** What realms have promised each other. */
	public Ledger diplomacy() {
		return diplomacy;
	}

	/** Who is fighting whom, and about what. */
	public WarBook wars() {
		return wars;
	}

	/** Outposts, and what every crown is up to. */
	public LandBook lands() {
		return lands;
	}

	/** Families, nobles, spies and prisoners. */
	public CourtBook court() {
		return court;
	}

	/** What realms know, and what is going on in their towns. */
	public ProgressBook progress() {
		return progress;
	}

	/** The realm whose soldiers are the masters of a settlement: the one it belongs to, unless an enemy has taken it. */
	public Realm holder(Settlement settlement) {
		Occupation occupation = wars.occupation(settlement.id);
		Realm holder = occupation == null ? null : realms.get(occupation.holder());
		return holder == null ? realmOf(settlement) : holder;
	}

	public boolean isOccupied(Settlement settlement) {
		return holder(settlement).id != settlement.realmId;
	}

	/** Raises the colours of whoever is the master of a settlement now. */
	public void repaint(Settlement settlement) {
		Realm holder = holder(settlement);

		if (holder != null && !holder.heraldry.equals(settlement.heraldry)) {
			settlement.heraldry = holder.heraldry;
			settlement.bannersOutdated = true;
			setDirty();
		}
	}

	public List<ChronicleEntry> chronicle() {
		return chronicle;
	}

	void record(ChronicleEntry entry) {
		chronicle.add(entry);
		news.add(entry);

		if (chronicle.size() > CHRONICLE_LIMIT) {
			chronicle.subList(0, chronicle.size() - CHRONICLE_LIMIT).clear();
		}

		setDirty();
	}
}
