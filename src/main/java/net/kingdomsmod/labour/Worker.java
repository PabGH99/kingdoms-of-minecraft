package net.kingdomsmod.labour;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/** One member of the workforce, known by name whether or not anybody is around to see him. */
public final class Worker {
	/** Trade of those who have none. */
	public static final String IDLE = "";

	/** What somebody knows about a trade. It is kept when he moves on, so coming back is easy. */
	public record Skill(double practice, String specialty) {
		static final Codec<Skill> CODEC = RecordCodecBuilder.create(i -> i.group(
				Codec.DOUBLE.fieldOf("practice").forGetter(Skill::practice),
				Codec.STRING.optionalFieldOf("specialty", "").forGetter(Skill::specialty)
		).apply(i, Skill::new));
		static final Skill NONE = new Skill(0, "");
	}

	static final Codec<Worker> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.INT.fieldOf("id").forGetter(worker -> worker.id),
			Codec.STRING.fieldOf("name").forGetter(worker -> worker.name),
			Codec.STRING.optionalFieldOf("trade", IDLE).forGetter(worker -> worker.trade),
			Codec.unboundedMap(Codec.STRING, Skill.CODEC).optionalFieldOf("skills", Map.of()).forGetter(worker -> worker.skills),
			Codec.INT.optionalFieldOf("tenure", 0).forGetter(worker -> worker.tenure),
			Codec.INT.optionalFieldOf("party", 0).forGetter(worker -> worker.party),
			Codec.STRING.xmap(UUID::fromString, UUID::toString).optionalFieldOf("body").forGetter(worker -> Optional.ofNullable(worker.body))
	).apply(i, Worker::new));

	public final int id;
	public final String name;
	String trade;
	final Map<String, Skill> skills;
	/** Days spent in the present trade since the last change. */
	int tenure;
	/** Expedition he is away with, 0 when at home. */
	int party;
	/** The entity that plays him while players are nearby. */
	public UUID body;

	Worker(int id, String name) {
		this(id, name, IDLE, Map.of(), 0, 0, Optional.empty());
	}

	private Worker(int id, String name, String trade, Map<String, Skill> skills, int tenure, int party, Optional<UUID> body) {
		this.id = id;
		this.name = name;
		this.trade = trade;
		this.skills = new HashMap<>(skills);
		this.tenure = tenure;
		this.party = party;
		this.body = body.orElse(null);
	}

	public String trade() {
		return trade;
	}

	public boolean isAway() {
		return party != 0;
	}

	public Skill skill(String trade) {
		return skills.getOrDefault(trade, Skill.NONE);
	}

	public Grade grade() {
		return Grade.of(skill(trade).practice);
	}

	public String specialty() {
		return skill(trade).specialty;
	}
}
