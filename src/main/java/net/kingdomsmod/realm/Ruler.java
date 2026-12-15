package net.kingdomsmod.realm;

import java.util.Optional;
import java.util.UUID;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.UUIDUtil;

/**
 * Whoever holds the crown. A player ruler has {@code player} set; a villager king has
 * {@code entity} set once he has appeared in the world.
 */
public record Ruler(String name, String dynasty, Optional<UUID> player, Optional<UUID> entity, int crownedOnDay) {
	public static final Codec<Ruler> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.STRING.fieldOf("name").forGetter(Ruler::name),
			Codec.STRING.optionalFieldOf("dynasty", "").forGetter(Ruler::dynasty),
			UUIDUtil.CODEC.optionalFieldOf("player").forGetter(Ruler::player),
			UUIDUtil.CODEC.optionalFieldOf("entity").forGetter(Ruler::entity),
			Codec.INT.fieldOf("crowned_on_day").forGetter(Ruler::crownedOnDay)
	).apply(i, Ruler::new));

	public static Ruler villager(String name, String dynasty, int day) {
		return new Ruler(name, dynasty, Optional.empty(), Optional.empty(), day);
	}

	public static Ruler player(String name, UUID id, int day) {
		return new Ruler(name, "", Optional.of(id), Optional.empty(), day);
	}

	public Ruler withEntity(UUID id) {
		return new Ruler(name, dynasty, player, Optional.of(id), crownedOnDay);
	}

	public boolean isPlayer() {
		return player.isPresent();
	}

	public boolean isPlayer(UUID id) {
		return player.filter(id::equals).isPresent();
	}

	public String fullName() {
		return dynasty.isEmpty() ? name : name + " " + dynasty;
	}
}
