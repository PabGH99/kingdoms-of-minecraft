package net.kingdomsmod.item;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/** Ties a crown to the realm it rules. A crown without this is only jewellery. */
public record CrownData(int realm, int serial, String realmName) {
	public static final Codec<CrownData> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.INT.fieldOf("realm").forGetter(CrownData::realm),
			Codec.INT.fieldOf("serial").forGetter(CrownData::serial),
			Codec.STRING.fieldOf("realm_name").forGetter(CrownData::realmName)
	).apply(i, CrownData::new));

	public static final StreamCodec<ByteBuf, CrownData> STREAM_CODEC = StreamCodec.composite(
			ByteBufCodecs.VAR_INT, CrownData::realm,
			ByteBufCodecs.VAR_INT, CrownData::serial,
			ByteBufCodecs.STRING_UTF8, CrownData::realmName,
			CrownData::new);
}
