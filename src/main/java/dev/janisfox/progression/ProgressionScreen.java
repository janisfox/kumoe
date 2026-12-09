package dev.janisfox.progression;

import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import dev.janisfox.price.Prices;
import dev.janisfox.price.Recipes;
import dev.janisfox.progression.ProgressEval.GoalResult;
import dev.janisfox.progression.ProgressEval.PathResult;
import dev.janisfox.progression.ProgressEval.StageResult;
import dev.janisfox.progression.ProgressEval.Status;
import dev.janisfox.progression.ProgressionData.Area;
import dev.janisfox.progression.ProgressionData.Goal;
import dev.janisfox.progression.ProgressionData.GoalType;
import dev.janisfox.progression.ProgressionData.Path;
import dev.janisfox.recipes.RecipeItems;
import dev.janisfox.recipes.RecipeScreen;
import dev.janisfox.repo.Repo;
import dev.janisfox.repo.RepoItems;
import dev.janisfox.ui.Box;
import dev.janisfox.ui.Colors;
import dev.janisfox.ui.Draw;
import dev.janisfox.ui.Notify;
import dev.janisfox.ui.Panel;
import dev.janisfox.ui.Sounds;
import dev.janisfox.ui.Theme;
import dev.janisfox.ui.UIComponent;
import dev.janisfox.ui.UIContainer;
import dev.janisfox.ui.UIScreen;
import dev.janisfox.ui.widget.Button;
import dev.janisfox.ui.widget.Label;
import dev.janisfox.ui.widget.ProgressBar;
import dev.janisfox.ui.widget.RailItem;
import dev.janisfox.ui.widget.Spacer;
import dev.janisfox.ui.widget.TabBar;
import dev.janisfox.util.CommandSender;
import dev.janisfox.util.TextUtil;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * {@code /kumoe progress}: pick what you main on the left; the right side shows that path's stages, the goals of a
 * stage (levels, gear, pets) with what you already have, what is missing and what it costs, where to play, and tips.
 * Click an item goal for its recipe; right-click any goal to tick it off by hand.
 */
public final class ProgressionScreen extends UIScreen {
	private static final long API_MAX_AGE_MS = 120_000;

	/** Stage tab picked by the player, or -1 to follow the current stage. */
	private int stageTab = -1;
	private String builtKey = "";
	private Box body;
	private Path shownPath;

	public ProgressionScreen(Screen parent) {
		super(Component.literal("Progression"), parent);
		Prices.refresh(false);
		Repo.refresh(false);
		if (Progression.hasApiKey() && System.currentTimeMillis() - Progression.apiTime() > API_MAX_AGE_MS) Progression.refresh();
	}

	/** Opens with {@code pathId} chosen as the main (ignored if unknown). */
	public ProgressionScreen(Screen parent, String pathId) {
		this(parent);
		ProgressionData.Data data = Progression.data();
		if (pathId != null && data != null && data.path(pathId) != null) Progression.setMain(pathId);
	}

	private String dataKey() {
		return Progression.version() + "|" + Prices.stamp() + "|" + Repo.version() + "|" + stageTab + "|" + width + "x" + height;
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
		if (!dataKey().equals(builtKey)) {
			float scroll = body != null ? body.scrollOffset() : 0;
			Path before = shownPath;
			root = build();
			if (body != null && before == shownPath) body.restoreScroll(scroll);
		}
		super.extractRenderState(g, mouseX, mouseY, delta);
	}

	// ---------------------------------------------------------------- layout

	@Override
	protected UIComponent<?> build() {
		builtKey = dataKey();
		int panelW = Math.clamp(width - 12, Math.min(280, width), 600);
		int panelH = Math.clamp(height - 12, Math.min(170, height), 350);
		int innerH = panelH - 12;
		boolean wide = panelW >= 420;
		int railW = wide ? 112 : 26;
		int contentW = panelW - 12 - railW - 8 - 1 - 8;

		Panel panel = new Panel().layout(UIContainer.Layout.ROW).gap(8).size(panelW, panelH);
		ProgressionData.Data data = Progression.data();
		if (data == null) {
			body = null;
			shownPath = null;
			String err = Progression.dataError();
			return panel.add(new Label(err != null ? err : "Loading progression paths...").color(() -> Theme.current.danger()).wrap(panelW - 20));
		}
		Path main = Progression.main();
		panel.add(rail(data, main, railW, innerH, wide), Spacer.vertical(innerH));
		panel.add(main == null ? welcome(contentW, innerH) : content(main, contentW, innerH));
		shownPath = main;
		return panel;
	}

	private UIComponent<?> rail(ProgressionData.Data data, Path main, int w, int h, boolean wide) {
		Box col = Box.column().gap(1).size(w, h).scrollable();
		if (wide) col.add(new Label("I main...").color(() -> Theme.current.textMuted()).fill());
		Map<String, List<Path>> groups = new LinkedHashMap<>();
		for (Path p : data.paths()) groups.computeIfAbsent(p.group(), k -> new ArrayList<>()).add(p);
		boolean first = true;
		for (Map.Entry<String, List<Path>> e : groups.entrySet()) {
			if (!first) col.add(new Spacer(1, 3));
			first = false;
			if (wide) col.add(new Label(e.getKey()).color(() -> Theme.current.accent()).fill());
			for (Path p : e.getValue()) {
				RailItem item = new RailItem(icon(p), p.name(), p == main, () -> {
					stageTab = -1;
					Progression.setMain(p.id());
				});
				col.add(wide ? item.fill() : item.iconOnly().fill());
			}
		}
		return col;
	}

	private UIComponent<?> welcome(int w, int h) {
		Box col = Box.column().gap(6).size(w, h);
		body = null;
		col.add(new Label("Progression helper").color(() -> Theme.current.accent()));
		col.add(muted("Pick what you main on the left. Kumoe shows a step-by-step path for it: levels to reach, gear and pets "
			+ "to get, where to play and tips, and checks what you already have.").wrap(w));
		col.add(muted("Levels come from the tab list and your Skills menu, or from the Hypixel API if you set a key in Kumoe "
			+ "settings > Profile (needed for clears and slayers). Items come from the API and from your inventory and every "
			+ "storage menu you open in game.").wrap(w));
		return col;
	}

	private UIComponent<?> content(Path path, int w, int h) {
		PlayerState state = Progression.state();
		PathResult result = ProgressEval.evaluate(path, state, Progression.ticked());
		int stageIndex = stageTab >= 0 && stageTab < result.stages().size() ? stageTab : result.current();
		StageResult stage = result.stages().get(stageIndex);

		Box col = Box.column().gap(4).size(w, h);
		col.add(new Label(path.name() + (path.group().equals("Dungeons") ? " · Dungeons" : "")).color(() -> Theme.current.accent()).fill());
		if (!path.blurb().isEmpty()) col.add(muted(path.blurb()).wrap(w).fill());

		StageResult cur = result.stages().get(result.current());
		boolean allDone = result.done() >= result.total();
		String barText = allDone ? "Path complete · " + result.done() + " / " + result.total() + " goals"
			: "Stage " + (result.current() + 1) + " of " + result.stages().size() + ": " + cur.stage().name()
				+ " · " + result.done() + " / " + result.total() + " goals";
		float overall = result.total() == 0 ? 0 : result.done() / (float) result.total();
		col.add(new ProgressBar(() -> overall).text(() -> Component.literal(barText)).fill());
		if (!allDone) {
			GoalResult next = ProgressEval.next(cur, ProgressionScreen::cost);
			if (next != null) {
				double c = cost(next);
				String text = "Next: " + label(next.goal())
					+ (next.status() == Status.UNKNOWN || next.detail().isEmpty() ? "" : " (" + next.detail() + ")")
					+ (c > 0 && !Double.isNaN(c) ? " · ~" + TextUtil.formatCoinsShort(c) : "");
				col.add(new Label(text).color(() -> Theme.current.text()).wrap(w).fill());
			}
		}

		Button refresh = new Button("Refresh", b -> Progression.refresh()).size(52, 14)
			.tooltip("Load your profile from the Hypixel API again.");
		refresh.enabled(Progression.hasApiKey() && Progression.profileKnown() && !Progression.loading());
		boolean hide = Progression.hideDone();
		Button hideDone = new Button(hide ? "Show done" : "Hide done", b -> Progression.toggleHideDone()).size(58, 14)
			.tooltip(hide ? "Show finished goals again." : "Hide goals you already finished.");
		Label source = new Label(sourceText()).color(sourceColor()).wrap(w - 58 - 64);
		source.tooltip("Paths: " + Progression.dataSource(),
			"Levels: Hypixel API, the tab list and your Skills menu. Magical power: also your accessory bag.",
			"Items: Hypixel API plus your inventory and every storage menu you opened.");
		col.add(Box.row().gap(6).add(source, hideDone, refresh));

		List<String> labels = new ArrayList<>();
		for (int i = 0; i < result.stages().size(); i++) {
			StageResult s = result.stages().get(i);
			labels.add((s.complete() ? "✔ " : "") + (i + 1) + ". " + s.stage().name());
		}
		col.add(new TabBar(labels, stageIndex, i -> stageTab = i).small().fill());

		body = Box.column().gap(2).scrollable();
		fillStage(body, stage, w - 10);
		col.add(new BodyHolder(body).fill());
		return col;
	}

	private void fillStage(Box b, StageResult stage, int w) {
		if (!stage.stage().summary().isEmpty()) b.add(muted(stage.stage().summary()).wrap(w).fill());
		double left = 0;
		boolean unknownCost = false;
		for (GoalResult r : stage.goals()) {
			if (r.status().done()) continue;
			double c = cost(r);
			if (Double.isNaN(c)) unknownCost |= r.goal().type() == GoalType.ITEMS || r.goal().type() == GoalType.PET;
			else left += c;
		}
		String headline = "Goals · " + stage.done() + " / " + stage.total() + " done";
		if (left > 0) headline += " · about " + TextUtil.formatCoinsShort(left) + (unknownCost ? "+" : "") + " left to buy";
		b.add(heading(headline).fill());
		boolean hide = Progression.hideDone();
		for (GoalResult r : stage.goals()) {
			if (!hide || !r.status().done()) b.add(new GoalRow(r, cost(r)).fill());
		}
		if (hide && stage.done() > 0) {
			b.add(muted(stage.done() + (stage.done() == 1 ? " finished goal" : " finished goals") + " hidden.").wrap(w).fill());
		}

		if (!stage.stage().areas().isEmpty()) {
			b.add(new Spacer(1, 4));
			b.add(heading("Where to play").fill());
			for (Area a : stage.stage().areas()) b.add(new AreaRow(a, w).fill());
		}
		if (!stage.stage().tips().isEmpty()) {
			b.add(new Spacer(1, 4));
			b.add(heading("Tips").fill());
			for (String tip : stage.stage().tips()) b.add(new Label("• " + tip).color(() -> Theme.current.text()).wrap(w).fill());
		}
		b.add(new Spacer(1, 4));
		b.add(muted("Click a gear goal for its recipe. Right-click any goal to tick it off by hand.").wrap(w).fill());
	}

	private static String sourceText() {
		if (!Progression.profileKnown()) {
			return "Join SkyBlock to load your profile. Until then nothing you tick off here is saved.";
		}
		if (!Progression.hasApiKey()) {
			return "No Hypixel API key (Kumoe settings > Profile): levels come from the tab list and your Skills menu, "
				+ "items from your inventory and opened menus. Clears and slayers stay unknown.";
		}
		if (Progression.loading()) return "Loading your profile from the Hypixel API...";
		if (Progression.apiError() != null) return Progression.apiError();
		long t = Progression.apiTime();
		if (t == 0) return "Profile not loaded yet.";
		return "Profile from the Hypixel API, " + TextUtil.formatAge(Duration.ofMillis(System.currentTimeMillis() - t))
			+ " ago, plus what Kumoe saw in game.";
	}

	private static java.util.function.IntSupplier sourceColor() {
		if (!Progression.profileKnown() || !Progression.hasApiKey()) return () -> Theme.current.warning();
		if (Progression.apiError() != null) return () -> Theme.current.danger();
		return () -> Theme.current.textMuted();
	}

	// ---------------------------------------------------------------- data helpers

	private static ItemStack icon(Path p) {
		ItemStack s = p.icon().isEmpty() ? null : RecipeItems.stack(p.icon());
		return s != null && !s.isEmpty() ? s : new ItemStack(Items.BOOK);
	}

	private static ItemStack icon(Goal g) {
		ItemStack s = switch (g.type()) {
			case ITEMS -> RecipeItems.stack(g.items().getFirst());
			case PET -> RecipeItems.stack(g.items().getFirst() + ";" + g.tier());
			default -> null;
		};
		if (s != null && !s.isEmpty()) return s;
		if (g.type() == GoalType.STAT) {
			String stat = g.stat();
			if (stat.startsWith("skill.")) {
				return new ItemStack(switch (stat.substring(6)) {
					case "farming" -> Items.GOLDEN_HOE;
					case "mining" -> Items.STONE_PICKAXE;
					case "combat" -> Items.STONE_SWORD;
					case "foraging" -> Items.JUNGLE_SAPLING;
					case "fishing" -> Items.FISHING_ROD;
					case "enchanting" -> Items.ENCHANTING_TABLE;
					case "alchemy" -> Items.BREWING_STAND;
					default -> Items.EXPERIENCE_BOTTLE;
				});
			}
			if (stat.startsWith("slayer.")) return new ItemStack(Items.IRON_SWORD);
			if (stat.startsWith("class.") || stat.equals("catacombs") || stat.startsWith("floor.") || stat.startsWith("master.")) {
				return new ItemStack(Items.WITHER_SKELETON_SKULL);
			}
			if (stat.startsWith("kuudra.") || stat.equals("reputation")) return new ItemStack(Items.MAGMA_CREAM);
			if (stat.equals("hotm")) return new ItemStack(Items.DIAMOND_PICKAXE);
			if (stat.equals("magical_power")) return new ItemStack(Items.ENDER_EYE);
			if (stat.equals("garden")) return new ItemStack(Items.WHEAT);
			return new ItemStack(Items.EXPERIENCE_BOTTLE);
		}
		return new ItemStack(Items.PAPER);
	}

	private static String label(Goal g) {
		if (!g.label().isEmpty()) return g.label();
		if (g.type() == GoalType.ITEMS) return TextUtil.strip(RepoItems.displayName(g.items().getFirst()));
		return g.key();
	}

	/** Coins to finish a goal at current prices, see {@link ProgressEval#cost}. */
	static double cost(GoalResult r) {
		return ProgressEval.cost(r, ProgressionScreen::price);
	}

	private static double price(String id) {
		Double buy = Recipes.buyPrice(id);
		if (buy != null && buy > 0) return buy;
		Double craft = Recipes.craftCost(id);
		return craft != null && craft > 0 ? craft : Double.NaN;
	}

	private static Label heading(String text) {
		return new Label(text).color(() -> Theme.current.accent());
	}

	private static Label muted(String text) {
		return new Label(text).color(() -> Theme.current.textMuted());
	}

	// ---------------------------------------------------------------- rows

	/** Gives the scrollable body whatever height is left in the column. */
	private static final class BodyHolder extends Box {
		private final Box inner;

		BodyHolder(Box inner) {
			super(Layout.COLUMN);
			this.inner = inner;
			add(inner.fill());
		}

		@Override
		public void layout() {
			if (getParent() != null) {
				int used = 0;
				for (UIComponent<?> c : getParent().children()) {
					if (c != this && c.isVisible()) used += c.getHeight() + 4;
				}
				int h = Math.max(30, getParent().getHeight() - used);
				height(h);
				inner.height(h);
			}
			super.layout();
		}
	}

	private static final class GoalRow extends UIComponent<GoalRow> {
		private static final int H = 20;
		private final GoalResult result;
		private final ItemStack icon;
		private final String name, detail, price;

		GoalRow(GoalResult r, double cost) {
			this.result = r;
			this.height = H;
			this.icon = icon(r.goal());
			this.name = label(r.goal());
			this.detail = r.detail();
			this.price = !r.status().done() && cost > 0 ? "~" + TextUtil.formatCoinsShort(cost) : "";
			tooltip(this::lines);
		}

		private List<Component> lines() {
			Goal g = result.goal();
			List<Component> out = new ArrayList<>();
			out.add(Component.literal(name));
			out.add(Component.literal("§7" + statusText()));
			if (!g.why().isEmpty()) out.add(Component.literal("§f" + g.why()));
			if (!g.where().isEmpty()) out.add(Component.literal("§7Where: §f" + g.where()));
			if (g.type() == GoalType.ITEMS && g.items().size() > 1) {
				out.add(Component.literal(g.count() > 1 ? "§7Need " + g.count() + " of:" : "§7Any of:"));
				for (String id : g.items()) {
					boolean owned = !result.missing().contains(id);
					double p = owned ? Double.NaN : price(id);
					String pr = Double.isNaN(p) ? "" : " §8" + TextUtil.formatCoinsShort(p);
					out.add(Component.literal((owned ? " §a✔ " : " §8- ") + "§f" + TextUtil.strip(RepoItems.displayName(id)) + pr));
				}
			}
			if (g.type() == GoalType.ITEMS || g.type() == GoalType.PET) out.add(Component.literal("§8Click: recipe"));
			out.add(Component.literal(result.status() == Status.TICKED ? "§8Right-click: untick" : "§8Right-click: tick off by hand"));
			return out;
		}

		private String statusText() {
			return switch (result.status()) {
				case DONE -> "Done (" + detail + ")";
				case OUTGROWN -> "Done: replaced by a later upgrade";
				case TICKED -> "Ticked off by hand";
				case PARTIAL -> "In progress (" + detail + ")";
				case MISSING -> "Missing (" + detail + ")";
				case UNKNOWN -> "Unknown: open your Skills menu, set a Hypixel API key, or tick it off by hand";
			};
		}

		@Override
		protected boolean onClick(double mx, double my, int button) {
			Goal g = result.goal();
			if (button == 1) {
				if (Progression.toggleTick(g.key())) Sounds.click();
				else Notify.chat("§cJoin SkyBlock first: ticks are saved per profile.");
				return true;
			}
			if (button != 0) return false;
			if (g.type() == GoalType.ITEMS) {
				String id = result.missing().isEmpty() ? g.items().getFirst() : result.missing().getFirst();
				RecipeScreen.open(id, false);
				return true;
			}
			if (g.type() == GoalType.PET) {
				RecipeScreen.open(g.items().getFirst() + ";" + g.tier(), false);
				return true;
			}
			return false;
		}

		@Override
		protected void draw(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
			Theme t = theme();
			if (hovered) Draw.rect(g, x, y, width, height, Colors.withAlpha(t.accent(), 0x24));
			Status s = result.status();
			int bx = x + 3, by = y + (H - 9) / 2;
			switch (s) {
				case DONE, OUTGROWN -> {
					Draw.rect(g, bx, by, 9, 9, s == Status.DONE ? t.success() : Colors.withAlpha(t.success(), 0x80));
					g.text(font(), "✔", bx + 1, by + 1, 0xFF101010, false);
				}
				case TICKED -> {
					Draw.rect(g, bx, by, 9, 9, t.accent());
					g.text(font(), "✔", bx + 1, by + 1, 0xFF101010, false);
				}
				case PARTIAL -> {
					Draw.border(g, bx, by, 9, 9, t.warning());
					int fill = Math.max(1, Math.round(7 * result.progress()));
					Draw.rect(g, bx + 1, by + 8 - fill, 7, fill, t.warning());
				}
				case MISSING -> Draw.border(g, bx, by, 9, 9, t.textMuted());
				case UNKNOWN -> {
					Draw.border(g, bx, by, 9, 9, t.textDisabled());
					g.text(font(), "?", bx + 2, by + 1, t.textDisabled(), false);
				}
			}
			g.item(icon, x + 16, y + 2);
			int textY = y + (H - font().lineHeight) / 2 + 1;
			int right = x + width - 4;
			if (!price.isEmpty()) {
				right -= font().width(price);
				g.text(font(), price, right, textY, t.accent(), false);
				right -= 8;
			}
			String d = s == Status.UNKNOWN ? "unknown" : s == Status.OUTGROWN ? "upgraded" : detail;
			int maxDetail = Math.max(0, (right - (x + 36)) / 2);
			String shownDetail = font().width(d) > maxDetail ? font().plainSubstrByWidth(d, Math.max(0, maxDetail - 6)) + "..." : d;
			right -= font().width(shownDetail);
			g.text(font(), shownDetail, right, textY, s.done() ? t.success() : t.textMuted(), false);
			int nameMax = right - 6 - (x + 36);
			String n = font().width(name) > nameMax ? font().plainSubstrByWidth(name, Math.max(0, nameMax - 6)) + "..." : name;
			g.text(font(), n, x + 36, textY, s.done() ? t.textMuted() : t.text(), false);
		}
	}

	private static final class AreaRow extends UIComponent<AreaRow> {
		private final Area area;
		private final List<net.minecraft.util.FormattedCharSequence> lines;

		AreaRow(Area a, int w) {
			this.area = a;
			this.lines = a.why().isEmpty() ? List.of() : font().split(Component.literal(a.why()), Math.max(40, w - 12));
			this.height = 12 + lines.size() * (font().lineHeight + 1) + 2;
			if (!a.warp().isEmpty()) tooltip("Click: /warp " + a.warp());
		}

		@Override
		protected boolean onClick(double mx, double my, int button) {
			if (button != 0 || area.warp().isEmpty()) return false;
			Sounds.click();
			CommandSender.send("/warp " + area.warp());
			return true;
		}

		@Override
		protected void draw(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
			Theme t = theme();
			boolean warp = !area.warp().isEmpty();
			if (hovered && warp) Draw.rect(g, x, y, width, height, Colors.withAlpha(t.accent(), 0x24));
			Draw.rect(g, x + 2, y + 2, 2, height - 4, Colors.withAlpha(t.accent(), 0x90));
			String title = area.name() + (warp ? "  §8/warp " + area.warp() : "");
			g.text(font(), title, x + 8, y + 3, t.text(), false);
			int ly = y + 13;
			for (var line : lines) {
				g.text(font(), line, x + 8, ly, t.textMuted(), false);
				ly += font().lineHeight + 1;
			}
		}
	}
}
