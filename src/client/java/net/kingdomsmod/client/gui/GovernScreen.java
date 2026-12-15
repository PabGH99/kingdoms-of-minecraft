package net.kingdomsmod.client.gui;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.kingdomsmod.net.Payloads;
import net.kingdomsmod.net.Views;
import net.kingdomsmod.realm.Government;
import net.kingdomsmod.realm.Realm;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Names of the realm and its towns, and what the ruler leaves to his steward. */
public final class GovernScreen extends Screen {
	private static final int WIDTH = 300;
	private static final int HEIGHT = 186;
	private static final int REALM_ROW = 46;
	private static final int TOWN_ROW = 78;
	private static final int STEWARD = 110;

	private final RegisterScreen parent;
	private Views.Register data;
	private int town;

	public GovernScreen(RegisterScreen parent, Views.Register data) {
		super(Component.translatable("gui.kingdoms.govern"));
		this.parent = parent;
		this.data = data;
	}

	public void update(Views.Register fresh) {
		data = fresh;
		parent.renew(fresh);
		rebuildWidgets();
	}

	private int left() {
		return (width - WIDTH) / 2;
	}

	private int top() {
		return (height - HEIGHT) / 2;
	}

	private void name(int x, int y, int width, int settlement, String current) {
		EditBox box = new EditBox(font, x + 5, y + 4, width - 8, 10, Component.translatable("gui.kingdoms.govern.name"));
		box.setMaxLength(Government.LONGEST_NAME);
		box.setBordered(false);
		box.setTextShadow(false);
		box.setTextColor(Style.INK);
		box.setValue(current);
		addRenderableWidget(box);
		RoyalButton rename = addRenderableWidget(new RoyalButton(left() + WIDTH - 86, y, 70, 16, Component.translatable("gui.kingdoms.govern.rename"),
				() -> ClientPlayNetworking.send(new Payloads.RenameOrder(settlement, box.getValue()))));
		rename.active = false;
		box.setResponder(value -> rename.active = !value.isBlank() && !value.strip().equals(current));
	}

	private void steward(int i, int task, String key) {
		int duties = data.books().map(Views.Books::steward).orElse(0);
		boolean on = (duties & task) != 0;
		addRenderableWidget(new RoyalButton(left() + WIDTH - 86, top() + STEWARD + i * 19, 70, 16, Component.translatable(on ? "gui.kingdoms.options.on" : "gui.kingdoms.options.off"), () -> on,
				() -> ClientPlayNetworking.send(new Payloads.Decree(Payloads.Decree.Kind.STEWARD, task)))).hint(Component.translatable("gui.kingdoms.steward." + key + ".hint"));
	}

	@Override
	protected void init() {
		name(left() + 16, top() + REALM_ROW, WIDTH - 108, Payloads.RenameOrder.REALM, data.realm().name());
		int towns = data.settlements().size();

		if (towns > 0) {
			town = Math.floorMod(town, towns);
			int indent = towns > 1 ? 34 : 0;

			if (towns > 1) {
				addRenderableWidget(new RoyalButton(left() + 16, top() + TOWN_ROW, 14, 16, Component.literal("<"), () -> turn(-1)));
				addRenderableWidget(new RoyalButton(left() + 32, top() + TOWN_ROW, 14, 16, Component.literal(">"), () -> turn(1)));
			}

			name(left() + 16 + indent, top() + TOWN_ROW, WIDTH - 108 - indent, data.settlements().get(town).id(), data.settlements().get(town).name());
		}

		steward(0, Realm.STEWARD_BUILDS, "build");
		steward(1, Realm.STEWARD_STUDIES, "study");
		addRenderableWidget(new RoyalButton(left() + WIDTH - 86, top() + 10, 70, 16, Component.translatable("gui.kingdoms.options.back"), this::onClose));
	}

	private void turn(int by) {
		town += by;
		rebuildWidgets();
	}

	@Override
	public void onClose() {
		minecraft.gui.setScreen(parent);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		super.extractBackground(g, mouseX, mouseY, partialTick);
		int x = left() + 16;
		Style.sprite(g, "panel", left(), top(), WIDTH, HEIGHT);
		Style.icon(g, "crown", x, top() + 13);
		g.text(font, title, x + 12, top() + 14, Style.INK, false);
		g.text(font, Component.translatable("gui.kingdoms.govern.realm"), x, top() + REALM_ROW - 10, Style.INK_SOFT, false);
		Style.sprite(g, "card", x, top() + REALM_ROW, WIDTH - 108, 16);

		if (!data.settlements().isEmpty()) {
			int indent = data.settlements().size() > 1 ? 34 : 0;
			g.text(font, Component.translatable("gui.kingdoms.govern.town"), x, top() + TOWN_ROW - 10, Style.INK_SOFT, false);
			Style.sprite(g, "card", x + indent, top() + TOWN_ROW, WIDTH - 108 - indent, 16);
		}

		g.text(font, Component.translatable("gui.kingdoms.steward"), x, top() + STEWARD - 10, Style.INK_SOFT, false);
		Style.fitted(g, font, Component.translatable("gui.kingdoms.steward.build"), x, top() + STEWARD + 4, WIDTH - 108, Style.INK);
		Style.fitted(g, font, Component.translatable("gui.kingdoms.steward.study"), x, top() + STEWARD + 23, WIDTH - 108, Style.INK);
		Style.fitted(g, font, Component.translatable("gui.kingdoms.steward.note"), x, top() + HEIGHT - 26, WIDTH - 32, Style.INK_SOFT);
	}
}
