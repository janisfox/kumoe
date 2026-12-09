package dev.janisfox.progression;

import java.util.List;
import java.util.Map;

import dev.janisfox.economy.Museum;
import dev.janisfox.economy.MuseumData;
import dev.janisfox.economy.MuseumScreen;
import dev.janisfox.ui.Box;
import dev.janisfox.ui.Panel;
import dev.janisfox.ui.Theme;
import dev.janisfox.ui.UIComponent;
import dev.janisfox.ui.UIScreen;
import dev.janisfox.ui.widget.Button;
import dev.janisfox.ui.widget.Label;
import dev.janisfox.ui.widget.ProgressBar;
import dev.janisfox.util.TextUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * {@code /kumoe sblevel}: SkyBlock level, XP to the next level, and the cheapest SkyBlock XP Kumoe can see: the next
 * skill and Catacombs levels ({@link SbLevel}) and the cheapest missing museum donations ({@link Museum}).
 */
public final class SbLevelScreen extends UIScreen {
	private static final int W = 420, STEPS = 8, DONATIONS = 5;
	private String builtKey = "";

	public SbLevelScreen(Screen parent) {
		super(Component.literal("SkyBlock level"), parent);
		if (Progression.hasApiKey() && System.currentTimeMillis() - Progression.apiTime() > 120_000) Progression.refresh();
		Museum.load();
	}

	private String key() {
		return Progression.version() + "|" + Museum.version();
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
		if (!key().equals(builtKey)) root = build();
		super.extractRenderState(g, mouseX, mouseY, delta);
	}

	@Override
	protected UIComponent<?> build() {
		builtKey = key();
		Map<String, Double> stats = Progression.state().stats;
		Panel panel = new Panel("SkyBlock level").padding(8).gap(5);

		Double total = stats.get("sb_xp");
		Double level = stats.get("sb_level");
		if (total != null && !total.isNaN()) {
			int into = SbLevel.xpIntoLevel(total);
			panel.add(new ProgressBar(() -> into / 100f)
				.text(() -> Component.literal("Level " + SbLevel.level(total) + " · " + into + " / 100 XP · " + (100 - into) + " to level " + (SbLevel.level(total) + 1)))
				.size(W, 14));
		} else if (level != null && !level.isNaN()) {
			panel.add(new Label("Level " + level.intValue() + "§7 (set a Hypixel API key to see the XP into it)"));
		} else {
			panel.add(new Label(Progression.loading() ? "Loading your profile..." : Progression.apiError() != null
				? Progression.apiError() : "Set a Hypixel API key in Kumoe settings > Profile to see your SkyBlock level.")
				.color(() -> Theme.current.textMuted()).wrap(W));
		}

		panel.add(new Label("Cheapest levels").color(() -> Theme.current.accent()));
		List<SbLevel.Step> steps = SbLevel.steps(stats);
		if (steps.isEmpty()) panel.add(muted("No skill levels known yet: open your Skills menu or set an API key."));
		Box col = Box.column().gap(1);
		for (SbLevel.Step s : steps.subList(0, Math.min(STEPS, steps.size()))) {
			col.add(new Label("§f" + s.name() + " " + s.from() + " → " + (s.from() + 1) + "  §7" + TextUtil.formatCoinsShort(s.xp())
				+ " XP for §a+" + s.sbXp() + " SkyBlock XP §8(" + TextUtil.formatCoinsShort(s.xpPerSbXp()) + " per point)"));
		}
		panel.add(col);

		panel.add(new Label("Cheapest museum donations").color(() -> Theme.current.accent()));
		if (!Museum.ready()) {
			panel.add(muted(Museum.error() != null ? Museum.error() : "Loading the item list..."));
		} else {
			Museum.Result r = Museum.compute();
			Box museum = Box.column().gap(1);
			int shown = 0;
			for (MuseumData.Missing m : r.missing()) {
				if (m.cost() <= 0) continue;
				museum.add(new Label("§f" + MuseumScreen.name(m.donation()) + "  §6" + TextUtil.formatCoinsShort(m.cost())
					+ " §7for §a+" + m.donation().xp() + " SkyBlock XP"));
				if (++shown >= DONATIONS) break;
			}
			if (shown == 0) museum.add(muted("Nothing priced to donate, or your museum is not known yet."));
			panel.add(museum);
		}

		panel.add(Box.row().gap(6).add(
			new Button("All museum donations", b -> Minecraft.getInstance().gui.setScreen(new MuseumScreen(this))).size(130, 18),
			new Button("Progression helper", b -> Minecraft.getInstance().gui.setScreen(new ProgressionScreen(this))).size(120, 18)));
		panel.add(muted("Skill and Catacombs XP per level and the SkyBlock XP they give follow the SkyBlock wiki. Other XP "
			+ "sources (collections, slayers, essence shops, bestiary, accessories) are not counted here."));
		return panel;
	}

	private static Label muted(String text) {
		return new Label(text).color(() -> Theme.current.textMuted()).wrap(W);
	}
}
