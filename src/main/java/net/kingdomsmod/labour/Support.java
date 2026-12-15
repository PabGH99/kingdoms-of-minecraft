package net.kingdomsmod.labour;

import java.util.Map;

import net.kingdomsmod.rule.Resource;

/**
 * What buildings, building sites and the specialization of a settlement mean for its workers.
 *
 * @param places   extra workplaces, by trade
 * @param output   extra yield, by trade, 0.1 for a tenth more
 * @param pull     how much more attractive a trade is than usual, 1 if not listed
 * @param jobs     people needed in trades that only exist on request, such as builders
 * @param needs    goods promised to building sites, on top of what the warehouse should hold
 * @param learning extra speed at which people get better
 * @param renewal  extra speed at which the land gives back what is taken
 */
public record Support(Map<String, Integer> places, Map<String, Double> output, Map<String, Double> pull, Map<String, Integer> jobs, Map<Resource, Double> needs, double learning, double renewal) {
	public Support(Map<String, Integer> places, Map<String, Double> output, Map<String, Double> pull, Map<String, Integer> jobs, Map<Resource, Double> needs, double learning) {
		this(places, output, pull, jobs, needs, learning, 0);
	}

	public static final Support NONE = new Support(Map.of(), Map.of(), Map.of(), Map.of(), Map.of(), 0);
}
