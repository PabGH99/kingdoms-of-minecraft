package net.kingdomsmod.realm;

import java.util.List;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.network.chat.Component;

/** One line of world history. Stored as a translation key so every player reads it in their language; so are arguments that start with an @. */
public record ChronicleEntry(int day, String event, List<String> args) {
	public static final Codec<ChronicleEntry> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.INT.fieldOf("day").forGetter(ChronicleEntry::day),
			Codec.STRING.fieldOf("event").forGetter(ChronicleEntry::event),
			Codec.STRING.listOf().optionalFieldOf("args", List.of()).forGetter(ChronicleEntry::args)
	).apply(i, ChronicleEntry::new));

	public Component text() {
		return Component.translatable("chronicle.kingdoms." + event, args.stream().map(arg -> arg.startsWith("@") ? Component.translatable(arg.substring(1)) : arg).toArray());
	}
}
