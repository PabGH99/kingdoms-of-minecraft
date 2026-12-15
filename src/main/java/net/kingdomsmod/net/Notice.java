package net.kingdomsmod.net;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import net.kingdomsmod.progress.Research;
import net.kingdomsmod.realm.DayReport;
import net.kingdomsmod.rule.Resource;
import net.kingdomsmod.rule.Throne;
import net.minecraft.network.chat.Component;

/**
 * Something in a realm that waits for its ruler. Made from the same books the ruler reads, on either side.
 *
 * @param tab        page of the register where it is dealt with
 * @param part       section of that page, empty if it has none
 * @param settlement the town it is about, 0 if it concerns the whole realm
 * @param urgent     whether things get worse by waiting
 */
public record Notice(String icon, Component text, String tab, String part, int settlement, boolean urgent) {
	/** With less food than this put by, and less coming in than is eaten, a town should worry. */
	private static final double FOOD_DAYS = 6;

	public static List<Notice> of(Views.Register data) {
		List<Notice> notices = new ArrayList<>();

		if (data.books().isEmpty()) {
			return notices;
		}

		data.settlements().forEach(town -> town(notices, town));
		data.war().ifPresent(war -> {
			war.fronts().stream().filter(front -> front.realm() == data.realm().id()).forEach(front -> {
				if (front.holder() != front.realm()) {
					notices.add(new Notice("enemy", text("occupied", front.name()), "DIPLOMACY", "WAR", 0, true));
				} else if (front.threatened()) {
					notices.add(new Notice("enemy", text("threatened", front.name()), "ARMY", "COMPANIES", front.town(), true));
				}
			});
			count(notices, "sword", "war", war.waiting(data.realm().id()), "DIPLOMACY", "WAR", true);
		});
		data.diplomacy().ifPresent(view -> count(notices, "scales", "offers", (int) view.offers().stream().filter(DiplomacyView.OfferView::incoming).count(), "DIPLOMACY", "OFFERS", false));
		data.court().ifPresent(court -> {
			count(notices, "ring", "wedding", (int) court.proposals().stream().filter(CourtView.Proposal::incoming).count(), "COURT", "FAMILY", false);
			count(notices, "enemy", "plot", court.plot().isPresent() ? 1 : 0, "COURT", "NOBLES", true);
			count(notices, "bars", "prisoners", (int) court.prisoners().stream().filter(prisoner -> !prisoner.held() && prisoner.asked() > 0).count(), "COURT", "PRISONERS", false);
		});
		data.progress().ifPresent(progress -> {
			boolean idle = progress.current().isEmpty() && progress.technologies().stream().anyMatch(each -> each.hurdle() == Research.Hurdle.NONE.ordinal());
			count(notices, "book", "research", idle ? 1 : 0, "PROGRESS", "RESEARCH", false);
			count(notices, "bell", "events", (int) progress.happenings().stream().filter(each -> each.coins() >= 0).count(), "PROGRESS", "EVENTS", true);
		});
		notices.sort(Comparator.comparing(notice -> !notice.urgent()));
		return notices;
	}

	private static void town(List<Notice> notices, Views.SettlementView town) {
		if (town.report().isPresent()) {
			DayReport report = town.report().get();
			double days = report.foodEaten() <= report.foodProduced() ? Double.MAX_VALUE : town.stock().get(Resource.FOOD.ordinal()) / (report.foodEaten() - report.foodProduced());

			if (report.foodMissing() > 0.05) {
				notices.add(new Notice("food", text("hunger", town.name()), "WORK", "", town.id(), true));
			} else if (days < FOOD_DAYS) {
				notices.add(new Notice("food", text("food", town.name(), Math.max(1, Math.round(days))), "WORK", "", town.id(), true));
			}

			if (report.wagesPaid() + 0.05 < report.wagesDue()) {
				notices.add(new Notice("coin", text("wages", town.name()), "ECONOMY", "", town.id(), true));
			}
		}

		if (town.unrest() != Throne.Unrest.CALM.ordinal()) {
			notices.add(new Notice("mood", text("unrest", town.name(), Math.round(town.satisfaction())), "ECONOMY", "", town.id(), town.unrest() > Throne.Unrest.GRUMBLING.ordinal()));
		}

		town.build().ifPresent(build -> {
			if (build.proposals().size() == 1) {
				notices.add(new Notice("plan", text("proposal", town.name()), "BUILD", "SITES", town.id(), false));
			} else if (!build.proposals().isEmpty()) {
				notices.add(new Notice("plan", text("proposals", town.name(), build.proposals().size()), "BUILD", "SITES", town.id(), false));
			}

			if (build.projects().stream().anyMatch(Views.ProjectView::stuck)) {
				notices.add(new Notice("site", text("stuck", town.name()), "BUILD", "SITES", town.id(), false));
			}
		});

		if (town.work().flatMap(Views.WorkView::request).isPresent()) {
			notices.add(new Notice("tools", text("work", town.name()), "WORK", "", town.id(), false));
		}
	}

	private static void count(List<Notice> notices, String icon, String key, int count, String tab, String part, boolean urgent) {
		if (count > 0) {
			notices.add(new Notice(icon, count == 1 ? text(key) : text(key + ".many", count), tab, part, 0, urgent));
		}
	}

	private static Component text(String key, Object... args) {
		return Component.translatable("gui.kingdoms.notice." + key, args);
	}
}
