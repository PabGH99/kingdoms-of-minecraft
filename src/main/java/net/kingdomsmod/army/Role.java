package net.kingdomsmod.army;

import java.util.Locale;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;

/** What a soldier is for. It decides his place in the ranks and how he fights (GDD ch. 11). */
public enum Role {
	/** Holds the front. */
	INFANTRY,
	/** Shoots from behind it. */
	ARCHER,
	/** Waits on the flanks, then charges. */
	CAVALRY,
	/** Stays by the sovereign. */
	GUARD;

	public static final Codec<Role> CODEC = Codec.STRING.comapFlatMap(Role::parse, Role::id);

	public String id() {
		return name().toLowerCase(Locale.ROOT);
	}

	private static DataResult<Role> parse(String id) {
		for (Role role : values()) {
			if (role.id().equals(id)) {
				return DataResult.success(role);
			}
		}

		return DataResult.error(() -> "Unknown role " + id);
	}
}
