package net.kingdomsmod.net;

import java.util.ArrayList;
import java.util.List;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.kingdomsmod.build.Project;
import net.kingdomsmod.progress.Event;
import net.kingdomsmod.progress.Happening;
import net.kingdomsmod.progress.Research;
import net.kingdomsmod.realm.KingdomsState;
import net.kingdomsmod.realm.Realm;
import net.kingdomsmod.realm.Settlement;
import net.kingdomsmod.rule.Resource;
import net.kingdomsmod.work.Construction;
import net.kingdomsmod.work.Events;
import net.kingdomsmod.work.Scholars;
import net.kingdomsmod.work.Wonders;

/**
 * What the ruler of a realm is told about knowledge, wonders and the days' events.
 *
 * @param insight knowledge his realm comes by in a day
 * @param current what the scholars are working on, or nothing
 */
public record ProgressView(double insight, String current, List<TechnologyView> technologies, List<WonderView> wonders, List<HappeningView> happenings) {
	/**
	 * @param cost     what it costs this realm, with the help of its friends
	 * @param teachers friends who know it
	 * @param hurdle   place in {@link Research.Hurdle}
	 */
	public record TechnologyView(String id, double cost, double progress, boolean begun, int teachers, int hurdle) {
		static final Codec<TechnologyView> CODEC = RecordCodecBuilder.create(i -> i.group(
				Codec.STRING.fieldOf("id").forGetter(TechnologyView::id),
				Codec.DOUBLE.fieldOf("cost").forGetter(TechnologyView::cost),
				Codec.DOUBLE.fieldOf("progress").forGetter(TechnologyView::progress),
				Codec.BOOL.fieldOf("begun").forGetter(TechnologyView::begun),
				Codec.INT.fieldOf("teachers").forGetter(TechnologyView::teachers),
				Codec.INT.fieldOf("hurdle").forGetter(TechnologyView::hurdle)
		).apply(i, TechnologyView::new));
	}

	/**
	 * @param town      where it stands, or nothing
	 * @param realm     who holds it
	 * @param progress  of the ruler's own site, or -1
	 * @param rivals    other realms working on it
	 * @param obstacles what keeps it from being built, for each of the ruler's towns in the order of the register
	 */
	public record WonderView(String id, String town, String realm, double progress, List<String> rivals, List<Integer> obstacles) {
		static final Codec<WonderView> CODEC = RecordCodecBuilder.create(i -> i.group(
				Codec.STRING.fieldOf("id").forGetter(WonderView::id),
				Codec.STRING.fieldOf("town").forGetter(WonderView::town),
				Codec.STRING.fieldOf("realm").forGetter(WonderView::realm),
				Codec.DOUBLE.fieldOf("progress").forGetter(WonderView::progress),
				Codec.STRING.listOf().fieldOf("rivals").forGetter(WonderView::rivals),
				Codec.INT.listOf().fieldOf("obstacles").forGetter(WonderView::obstacles)
		).apply(i, WonderView::new));
	}

	/**
	 * @param size      robbers on their way, if it is about them
	 * @param coins     what it takes to be rid of it, or -1 if nothing helps
	 * @param materials the same, in the order of {@link Resource}
	 */
	public record HappeningView(int id, String event, String town, int days, double severity, int size, double coins, List<Double> materials, boolean affordable) {
		static final Codec<HappeningView> CODEC = RecordCodecBuilder.create(i -> i.group(
				Codec.INT.fieldOf("id").forGetter(HappeningView::id),
				Codec.STRING.fieldOf("event").forGetter(HappeningView::event),
				Codec.STRING.fieldOf("town").forGetter(HappeningView::town),
				Codec.INT.fieldOf("days").forGetter(HappeningView::days),
				Codec.DOUBLE.fieldOf("severity").forGetter(HappeningView::severity),
				Codec.INT.fieldOf("size").forGetter(HappeningView::size),
				Codec.DOUBLE.fieldOf("coins").forGetter(HappeningView::coins),
				Codec.DOUBLE.listOf().fieldOf("materials").forGetter(HappeningView::materials),
				Codec.BOOL.fieldOf("affordable").forGetter(HappeningView::affordable)
		).apply(i, HappeningView::new));
	}

	static final Codec<ProgressView> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.DOUBLE.fieldOf("insight").forGetter(ProgressView::insight),
			Codec.STRING.fieldOf("current").forGetter(ProgressView::current),
			TechnologyView.CODEC.listOf().fieldOf("technologies").forGetter(ProgressView::technologies),
			WonderView.CODEC.listOf().fieldOf("wonders").forGetter(ProgressView::wonders),
			HappeningView.CODEC.listOf().fieldOf("happenings").forGetter(ProgressView::happenings)
	).apply(i, ProgressView::new));

	static ProgressView of(KingdomsState state, Realm realm) {
		Research research = Scholars.of(state, realm);
		List<Settlement> towns = state.settlementsOf(realm);
		List<TechnologyView> technologies = Scholars.catalogue().keySet().stream().map(id -> new TechnologyView(id, Scholars.cost(state, realm, id), research.progress(id), research.isBegun(id),
				Scholars.teachers(state, realm, id), Scholars.hurdle(state, realm, id).ordinal())).toList();
		List<WonderView> wonders = new ArrayList<>();
		Construction.catalogue().forEach((id, blueprint) -> {
			if (blueprint.wonder()) {
				Settlement home = Wonders.home(state, id);
				double progress = towns.stream().map(town -> Wonders.site(town, id)).filter(java.util.Objects::nonNull).mapToDouble(Project::progress).max().orElse(-1);
				wonders.add(new WonderView(id, home == null ? "" : home.name, home == null ? "" : state.realmOf(home).name, progress,
						Wonders.sites(state, id).stream().filter(town -> town.realmId != realm.id).map(town -> state.realmOf(town).name).toList(),
						towns.stream().map(town -> Construction.obstacle(state, realm, town, id, 0).ordinal()).toList()));
			}
		});
		List<HappeningView> happenings = towns.stream().flatMap(town -> state.progress().in(town.id).stream().map(happening -> view(realm, town, happening))).toList();
		return new ProgressView(Scholars.insight(state, realm), research.current(), technologies, wonders, happenings);
	}

	private static HappeningView view(Realm realm, Settlement town, Happening happening) {
		Event.Remedy remedy = Events.remedy(town, happening);
		List<Double> materials = new ArrayList<>();

		for (Resource resource : Resource.values()) {
			materials.add(remedy == null ? 0 : remedy.materials().getOrDefault(resource, 0.0));
		}

		return new HappeningView(happening.id(), happening.event(), town.name, happening.days(), happening.severity(), happening.size(), remedy == null ? -1 : remedy.coins(), materials,
				remedy != null && remedy.isAffordable(realm.treasury, town.stock));
	}
}
