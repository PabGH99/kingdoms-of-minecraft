package net.kingdomsmod.test;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;

/** Entry point: {@code -Pscenario=tour|castles|reign|long|all}. */
public class KingdomsClientTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		String scenario = System.getProperty("kingdoms.scenario", "all");

		if (scenario.equals("tour") || scenario.equals("all")) {
			new TourScenario(context).run();
		}

		if (scenario.equals("castles")) {
			new CastleScenario(context).run();
		}

		if (scenario.equals("walls")) {
			new WallScenario(context).run();
		}

		if (scenario.equals("houses")) {
			new HouseScenario(context).run();
		}

		if (scenario.equals("showcase")) {
			new ShowcaseScenario(context).run();
		}

		if (scenario.equals("menu")) {
			new MenuScenario(context).run();
		}

		if (scenario.equals("wonders")) {
			new WonderScenario(context).run();
		}

		if (scenario.equals("reign") || scenario.equals("all")) {
			new ReignScenario(context).run();
		}

		if (scenario.equals("long") || scenario.equals("all")) {
			new LongScenario(context).run();
		}
	}
}
