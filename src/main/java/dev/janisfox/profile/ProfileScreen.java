package dev.janisfox.profile;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;

import dev.janisfox.Kumoe;
import dev.janisfox.net.Http;
import dev.janisfox.profile.ProfileWidgets.KeyValue;
import dev.janisfox.profile.ProfileWidgets.PetSlot;
import dev.janisfox.profile.ProfileWidgets.StatTile;
import dev.janisfox.ui.Box;
import dev.janisfox.ui.Panel;
import dev.janisfox.ui.Theme;
import dev.janisfox.ui.UIComponent;
import dev.janisfox.ui.UIContainer;
import dev.janisfox.ui.UIScreen;
import dev.janisfox.ui.widget.Button;
import dev.janisfox.ui.widget.ItemSlot;
import dev.janisfox.ui.widget.Label;
import dev.janisfox.ui.widget.ProgressBar;
import dev.janisfox.ui.widget.Spacer;
import dev.janisfox.ui.widget.TabBar;
import dev.janisfox.util.TextUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Profile viewer. Left: a 3D model of the player wearing their armor (drag to turn it), name, profile switcher and the
 * headline numbers. Right: tabs (with sub-tabs for the bigger sections) and the content of the selected one.
 *
 * <p>Hovering a wardrobe set previews it on the model; clicking pins it. The pets tab shows every pet with its
 * level-accurate stats and abilities (from the NEU repo, see {@link PetInfo}).
 */
public class ProfileScreen extends UIScreen {
	public enum Tab {
		OVERVIEW("Overview"), GEAR("Gear", "Armor", "Wardrobe", "Inventory", "Accessories"),
		STORAGE("Storage", "Ender Chest", "Backpacks", "Vault"), PETS("Pets"),
		SKILLS("Skills", "Collections", "Mining", "Foraging", "Bestiary", "Garden"), DUNGEONS("Dungeons"),
		CRIMSON("Crimson"), RIFT("Rift"), MUSEUM("Museum"), NETWORTH("Networth");

		final String label;
		final List<String> subs;

		Tab(String label, String... subs) {
			this.label = label;
			this.subs = List.of(subs);
		}
	}

	private enum Remote { GARDEN, MUSEUM }

	private static final String[] SKILL_ICONS_KEYS = {"Farming", "Mining", "Combat", "Foraging", "Fishing", "Enchanting",
		"Alchemy", "Taming", "Carpentry", "Runecrafting", "Social"};
	private static final Item[] SKILL_ICONS = {Items.GOLDEN_HOE, Items.STONE_PICKAXE, Items.STONE_SWORD, Items.JUNGLE_SAPLING,
		Items.FISHING_ROD, Items.ENCHANTING_TABLE, Items.BREWING_STAND, Items.LEAD, Items.CRAFTING_TABLE, Items.MAGMA_CREAM,
		Items.EMERALD};
	private static final Item[] SLAYER_ICONS = {Items.ROTTEN_FLESH, Items.COBWEB, Items.MUTTON, Items.ENDER_PEARL,
		Items.BLAZE_ROD, Items.REDSTONE};
	private static final Item[] CLASS_ICONS = {Items.SPLASH_POTION, Items.BLAZE_ROD, Items.IRON_SWORD, Items.BOW, Items.LEATHER_CHESTPLATE};

	private final String requested;
	private boolean started;
	private String error;
	private ProfileApi.Result result;
	private int profileIndex;
	private ProfileView view;
	private boolean computing;
	private Tab tab;
	private final Map<Tab, Integer> sub = new EnumMap<>(Tab.class);
	private int serial;
	private final Map<Remote, List<ProfilePages.Group>> remote = new EnumMap<>(Remote.class);
	private final Map<Remote, String> remoteError = new EnumMap<>(Remote.class);
	private final Set<Remote> remoteLoading = EnumSet.noneOf(Remote.class);

	private PlayerModel model;
	private ProfileView.Pet selectedPet;
	/** Wardrobe columns on screen and their armor (top-down), for the hover preview. */
	private final List<UIComponent<?>> wardrobeCols = new ArrayList<>();
	private final List<List<ItemStack>> wardrobeSets = new ArrayList<>();
	private List<ItemStack> pinnedSet;

	public ProfileScreen(String player) {
		this(player, Tab.OVERVIEW);
	}

	public ProfileScreen(String player, Tab initial) {
		super(Component.literal("Profile"), null);
		this.requested = player;
		this.tab = initial;
	}

	@Override
	protected void init() {
		super.init();
		if (!started) {
			started = true;
			ProfileApi.load(requested).whenCompleteAsync((r, e) -> {
				if (e != null) {
					Throwable c = e instanceof CompletionException && e.getCause() != null ? e.getCause() : e;
					error = c instanceof ProfileApi.ProfileException ? c.getMessage() : "Could not load the profile: " + c;
					if (!(c instanceof ProfileApi.ProfileException)) Kumoe.LOGGER.warn("Profile load failed", c);
				} else {
					result = r;
					model = new PlayerModel(r.uuid(), r.name());
					int sel = 0;
					for (int i = 0; i < r.profiles().size(); i++) if (r.profiles().get(i).selected()) sel = i;
					select(sel);
				}
				refresh();
			}, Http.CLIENT_THREAD);
		}
	}

	private void refresh() {
		if (Minecraft.getInstance().gui.screen() == this) root = build();
	}

	private void select(int index) {
		profileIndex = index;
		remote.clear();
		remoteError.clear();
		remoteLoading.clear();
		view = null;
		selectedPet = null;
		pinnedSet = null;
		computing = true;
		int mine = ++serial;
		ProfileApi.Entry entry = result.profiles().get(index);
		CompletableFuture.supplyAsync(() -> new ProfileView(entry)).whenCompleteAsync((v, e) -> {
			if (mine != serial) return;
			computing = false;
			if (e != null) {
				Kumoe.LOGGER.warn("Profile processing failed", e);
				error = "Could not process this profile's data.";
			} else {
				view = v;
				if (model != null) model.equip(currentArmor(v), handItem(v));
			}
			refresh();
		}, Http.CLIENT_THREAD);
	}

	private static List<ItemStack> currentArmor(ProfileView v) {
		List<ItemStack> armor = new ArrayList<>(v.items.getOrDefault("Armor", List.of()));
		Collections.reverse(armor); // API order is boots first
		return armor;
	}

	private static ItemStack handItem(ProfileView v) {
		List<ItemStack> inv = v.items.getOrDefault("Inventory", List.of());
		return inv.isEmpty() ? ItemStack.EMPTY : inv.getFirst();
	}

	// ---------------------------------------------------------------- layout

	@Override
	protected UIComponent<?> build() {
		wardrobeCols.clear();
		wardrobeSets.clear();
		int panelW = Math.clamp(width - 12, Math.min(260, width), 580);
		int panelH = Math.clamp(height - 12, Math.min(160, height), 340);
		int innerH = panelH - 12;
		boolean hero = panelW >= 400;

		Panel panel = new Panel().layout(UIContainer.Layout.ROW).gap(8).size(panelW, panelH);
		if (hero) panel.add(hero(innerH), Spacer.vertical(innerH));
		panel.add(content(innerH, hero).fill());
		return panel;
	}

	private UIComponent<?> hero(int innerH) {
		int w = 118;
		Box col = Box.column().gap(3).size(w, innerH);
		String who = result != null ? result.name() : requested == null ? "you" : requested;
		col.add(new Label(who).color(() -> Theme.current.accent()).centered().fill());
		if (result != null && result.profiles().size() > 1) {
			ProfileApi.Entry e = result.profiles().get(profileIndex);
			col.add(new Button(Component.literal(e.name() + "  ↻"), b -> {
				select((profileIndex + 1) % result.profiles().size());
				refresh();
			}).height(14).tooltip("Switch profile (" + (profileIndex + 1) + " / " + result.profiles().size() + ")").fill());
		} else if (result != null) {
			col.add(new Label(result.profiles().getFirst().name()).color(() -> Theme.current.textMuted()).centered().fill());
		}
		int statsH = view == null ? 0 : 6 * 11 + 6;
		int modelH = innerH - statsH - (result != null ? 34 : 16);
		if (model != null) col.add(model.size(w, Math.max(40, modelH)));
		else col.add(new Label(error != null ? "" : "Loading...").color(() -> Theme.current.textMuted()).centered().fill().height(Math.max(40, modelH)));
		if (view != null) {
			col.add(Spacer.divider());
			col.add(new KeyValue("Level", String.format(Locale.ROOT, "%.0f", Math.floor(view.sbLevel))).fill());
			col.add(new KeyValue("Networth", TextUtil.formatCoinsShort(view.networth)).fill());
			col.add(new KeyValue("Skill avg", String.format(Locale.ROOT, "%.1f", view.skillAverage)).fill());
			col.add(new KeyValue("Catacombs", Integer.toString(view.catacombs.level())).fill());
			col.add(new KeyValue("Purse", TextUtil.formatCoinsShort(view.purse)).fill());
			col.add(new KeyValue("Bank", TextUtil.formatCoinsShort(view.bank)).fill());
		}
		return col;
	}

	private UIComponent<?> content(int innerH, boolean hero) {
		Box col = Box.column().gap(4).height(innerH);
		if (!hero) {
			String who = result != null ? result.name() : requested == null ? "you" : requested;
			col.add(new Label(who + (result != null ? " · " + result.profiles().get(profileIndex).name() : ""))
				.color(() -> Theme.current.accent()).fill());
		}
		List<String> labels = new ArrayList<>();
		for (Tab t : Tab.values()) labels.add(t.label);
		TabBar tabs = new TabBar(labels, tab.ordinal(), i -> {
			tab = Tab.values()[i];
			refresh();
		});
		col.add(tabs.fill());
		if (!tab.subs.isEmpty()) {
			col.add(new TabBar(tab.subs, sub.getOrDefault(tab, 0), i -> {
				sub.put(tab, i);
				refresh();
			}).small().fill());
		}
		Box body = Box.column().gap(4).scrollable();
		if (error != null) {
			body.add(new Label(error).color(() -> Theme.current.danger()).wrap(300).fill());
		} else if (view == null) {
			body.add(new Label(computing || result != null ? "Reading profile data..." : "Loading profile...")
				.color(() -> Theme.current.textMuted()));
		} else {
			fill(body, view);
		}
		// body height: what's left after the tab bars (their height depends on the width; estimate generously)
		col.add(new BodyHolder(body).fill());
		return col;
	}

	/** Gives the scrollable body whatever height is left in the column. */
	private static final class BodyHolder extends Box {
		private final Box body;

		BodyHolder(Box body) {
			super(Layout.COLUMN);
			this.body = body;
			add(body.fill());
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
				body.height(h);
			}
			super.layout();
		}
	}

	private int sub() {
		return sub.getOrDefault(tab, 0);
	}

	private void fill(Box body, ProfileView v) {
		switch (tab) {
			case OVERVIEW -> overview(body, v);
			case GEAR -> {
				switch (sub()) {
					case 0 -> armor(body, v);
					case 1 -> wardrobe(body, v);
					case 2 -> {
						if (noInv(body, v)) return;
						List<ItemStack> inv = v.items.getOrDefault("Inventory", List.of());
						List<ItemStack> ordered = new ArrayList<>();
						if (inv.size() >= 36) {
							ordered.addAll(inv.subList(9, 36));
							ordered.addAll(inv.subList(0, 9));
						} else ordered.addAll(inv);
						grid(body, ordered, 9);
					}
					default -> {
						if (noInv(body, v)) return;
						groups(body, v.pages.getOrDefault("power", List.of()));
						grid(body, v.items.getOrDefault("Accessories", List.of()), 9);
					}
				}
			}
			case STORAGE -> {
				if (noInv(body, v)) return;
				switch (sub()) {
					case 0 -> grid(body, v.items.getOrDefault("Ender Chest", List.of()), 9);
					case 1 -> {
						if (v.backpacks.isEmpty()) body.add(muted("No backpacks."));
						v.backpacks.forEach((n, list) -> {
							body.add(heading(n));
							grid(body, list, 9);
						});
					}
					default -> grid(body, v.items.getOrDefault("Vault", List.of()), 9);
				}
			}
			case PETS -> pets(body, v);
			case SKILLS -> {
				switch (sub()) {
					case 0 -> page(body, v, "collections", "No collection data (the Collections API may be off).");
					case 1 -> page(body, v, "mining", "No mining data.");
					case 2 -> page(body, v, "foraging", "No Heart of the Forest data.");
					case 3 -> page(body, v, "bestiary", "No bestiary data.");
					default -> remotePage(body, v, Remote.GARDEN);
				}
			}
			case DUNGEONS -> {
				dungeonTiles(body, v);
				page(body, v, "dungeons", "No dungeon runs.");
			}
			case CRIMSON -> page(body, v, "kuudra", "No Kuudra data.");
			case RIFT -> page(body, v, "rift", "No Rift data.");
			case MUSEUM -> remotePage(body, v, Remote.MUSEUM);
			case NETWORTH -> networth(body, v);
		}
	}

	// ---------------------------------------------------------------- overview

	private void overview(Box body, ProfileView v) {
		body.add(heading(String.format(Locale.ROOT, "Skills · average %.2f", v.skillAverage)));
		List<UIComponent<?>> tiles = new ArrayList<>();
		for (ProfileView.Skill s : v.skills) {
			tiles.add(tile(icon(s.name()), s.name(), s.level(), s.xp()));
		}
		tiles(body, tiles, 2);

		body.add(heading("Slayers"));
		tiles = new ArrayList<>();
		for (int i = 0; i < v.slayers.size(); i++) {
			ProfileView.Named s = v.slayers.get(i);
			tiles.add(tile(new ItemStack(SLAYER_ICONS[Math.min(i, SLAYER_ICONS.length - 1)]), s.name(), s.level(), s.xp()));
		}
		tiles(body, tiles, 2);

		dungeonTiles(body, v);
	}

	private void dungeonTiles(Box body, ProfileView v) {
		body.add(heading("Catacombs"));
		body.add(tile(new ItemStack(Items.WITHER_SKELETON_SKULL), "Catacombs", v.catacombs, v.catacombsXp).fill());
		List<UIComponent<?>> tiles = new ArrayList<>();
		for (int i = 0; i < v.classes.size(); i++) {
			ProfileView.Named c = v.classes.get(i);
			String name = c.name() + (c.name().equalsIgnoreCase(v.selectedClass) ? " ★" : "");
			tiles.add(tile(new ItemStack(CLASS_ICONS[Math.min(i, CLASS_ICONS.length - 1)]), name, c.level(), c.xp()));
		}
		tiles(body, tiles, 2);
	}

	private static ItemStack icon(String skill) {
		for (int i = 0; i < SKILL_ICONS_KEYS.length; i++) if (SKILL_ICONS_KEYS[i].equalsIgnoreCase(skill)) return new ItemStack(SKILL_ICONS[i]);
		return new ItemStack(Items.BOOK);
	}

	private static StatTile tile(ItemStack icon, String name, Levels.Level lv, double xp) {
		boolean maxed = lv.need() <= 0 && xp > 0;
		StatTile t = new StatTile(icon, name, Integer.toString(lv.level()), (float) lv.progress()).maxed(maxed);
		t.tooltip(() -> List.of(Component.literal(name + " " + lv.level()),
			Component.literal(maxed ? "§6Maxed" : String.format(Locale.ROOT, "§7%s / %s XP to next (%.1f%%)",
				TextUtil.formatCoinsShort(lv.into()), TextUtil.formatCoinsShort(lv.need()), lv.progress() * 100)),
			Component.literal("§8" + String.format(Locale.ROOT, "%,.0f total XP", xp))));
		return t;
	}

	private static void tiles(Box body, List<UIComponent<?>> tiles, int cols) {
		for (int i = 0; i < tiles.size(); i += cols) {
			Box row = Box.row().gap(3);
			for (int j = i; j < i + cols; j++) {
				if (j < tiles.size()) row.add(tiles.get(j).fill());
				else row.add(new Spacer(0, StatTile.HEIGHT).fill());
			}
			body.add(row.fill());
		}
	}

	// ---------------------------------------------------------------- gear

	private void armor(Box body, ProfileView v) {
		if (noInv(body, v)) return;
		body.add(new Label("§8The model wears this armor. Drag it to turn it.").fill());
		Box cols = Box.row().gap(10);
		cols.add(slotsWithNames("Armor", currentArmor(v)).fill());
		cols.add(slotsWithNames("Equipment", v.items.getOrDefault("Equipment", List.of())).fill());
		body.add(cols.fill());
		ItemStack hand = handItem(v);
		if (!hand.isEmpty()) {
			body.add(heading("Held item"));
			body.add(Box.row().gap(4).add(new ItemSlot(hand), nameLabel(hand).fill()).fill());
		}
	}

	private static Box slotsWithNames(String title, List<ItemStack> stacks) {
		Box col = Box.column().gap(2);
		col.add(heading(title));
		if (stacks.isEmpty()) col.add(muted("Empty."));
		for (ItemStack s : stacks) col.add(Box.row().gap(4).align(UIContainer.Align.CENTER).add(new ItemSlot(s), nameLabel(s).fill()).fill());
		return col;
	}

	private static Label nameLabel(ItemStack s) {
		return new Label(s.isEmpty() ? Component.literal("§8—") : s.getHoverName());
	}

	/**
	 * Wardrobe sets as columns of four slots. The API stores pages of 36 slots: row 0 helmets, row 1 chestplates, row 2
	 * leggings, row 3 boots, nine sets per page.
	 */
	private void wardrobe(Box body, ProfileView v) {
		if (noInv(body, v)) return;
		List<ItemStack> all = v.items.getOrDefault("Wardrobe", List.of());
		body.add(new Label("§8Hover a set to try it on the model, click to keep it on.").fill());
		Box row = null;
		int perRow = 9, inRow = 0, shown = 0;
		for (int page = 0; page * 36 < all.size(); page++) {
			for (int i = 0; i < 9; i++) {
				List<ItemStack> set = new ArrayList<>(4);
				boolean any = false;
				for (int r = 0; r < 4; r++) {
					int idx = page * 36 + r * 9 + i;
					ItemStack s = idx < all.size() ? all.get(idx) : ItemStack.EMPTY;
					set.add(s);
					any |= !s.isEmpty();
				}
				if (!any) continue;
				if (row == null || inRow == perRow) {
					row = Box.row().gap(3);
					body.add(row);
					inRow = 0;
				}
				Box col = new WardrobeColumn(set);
				for (ItemStack s : set) col.add(new ItemSlot(s));
				row.add(col);
				wardrobeCols.add(col);
				wardrobeSets.add(set);
				inRow++;
				shown++;
			}
		}
		if (shown == 0) body.add(muted("Empty wardrobe."));
	}

	/** Column of a wardrobe set; a click on its background pins the set on the model. */
	private final class WardrobeColumn extends Box {
		private final List<ItemStack> set;

		WardrobeColumn(List<ItemStack> set) {
			super(Layout.COLUMN);
			this.set = set;
			gap(1);
			padding(2);
		}

		@Override
		public UIComponent<?> mouseClicked(double mx, double my, int button) {
			if (!contains(mx, my) || button != 0) return null;
			pinnedSet = pinnedSet == set ? null : set;
			return this;
		}

		@Override
		protected void drawForeground(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
			Theme t = Theme.current;
			if (pinnedSet == set) dev.janisfox.ui.Draw.border(g, x, y, width, height, t.accent());
			else if (isHovered()) dev.janisfox.ui.Draw.border(g, x, y, width, height, t.border());
		}
	}

	// ---------------------------------------------------------------- pets

	private void pets(Box body, ProfileView v) {
		if (v.pets.isEmpty()) {
			body.add(muted("No pets (or the API for them is off)."));
			return;
		}
		if (selectedPet == null || !v.pets.contains(selectedPet)) selectedPet = v.pets.getFirst();
		body.add(petDetail(selectedPet).fill());
		body.add(heading(v.pets.size() + " pets · click one to inspect"));
		int cols = 12;
		for (int i = 0; i < v.pets.size(); i += cols) {
			Box row = Box.row().gap(1);
			for (int j = i; j < Math.min(v.pets.size(), i + cols); j++) {
				ProfileView.Pet p = v.pets.get(j);
				row.add(new PetSlot(p, () -> p == selectedPet, sel -> {
					selectedPet = sel;
					refresh();
				}));
			}
			body.add(row);
		}
	}

	private UIComponent<?> petDetail(ProfileView.Pet p) {
		PetInfo.Detail d = p.detail();
		Box card = Box.column().gap(3).padding(5).background(Theme.current.widget());
		Box head = Box.row().gap(6).align(UIContainer.Align.CENTER);
		head.add(new ItemSlot(d.icon()));
		Box names = Box.column().gap(1);
		names.add(new Label(ItemDecoder.legacy("§7[Lvl " + d.level() + "] " + d.name() + (p.active() ? " §a● active" : ""))));
		names.add(new Label(ItemDecoder.legacy(PetInfo.rarityColor(d.tier()) + ProfileView.pretty(d.tier())
			+ (p.candy() > 0 ? " §8· §c" + p.candy() + " candy" : "")
			+ (p.value() > 0 ? " §8· §6~" + TextUtil.formatCoinsShort(p.value()) : ""))));
		head.add(names.fill());
		card.add(head.fill());
		boolean maxed = d.level() >= d.maxLevel();
		card.add(new ProgressBar(() -> (float) (maxed ? 1 : d.progress())).text(() -> Component.literal(maxed
			? String.format(Locale.ROOT, "Max level · %s XP", TextUtil.formatCoinsShort(p.exp()))
			: String.format(Locale.ROOT, "%s / %s XP to %d", TextUtil.formatCoinsShort(d.xpInto()), TextUtil.formatCoinsShort(d.xpNeed()), d.level() + 1)))
			.fill());

		if (!d.stats().isEmpty()) {
			card.add(new Label("§7Stats"));
			List<UIComponent<?>> stats = new ArrayList<>();
			for (var e : d.stats().entrySet()) stats.add(new KeyValue(e.getKey(), statValue(e.getValue())));
			for (int i = 0; i < stats.size(); i += 2) {
				Box r = Box.row().gap(10).add(stats.get(i).fill());
				r.add(i + 1 < stats.size() ? stats.get(i + 1).fill() : new Spacer(0, 10).fill());
				card.add(r.fill());
			}
		}
		List<String> abilities = abilities(d.lore());
		if (!abilities.isEmpty()) {
			card.add(Spacer.divider());
			for (String line : abilities) {
				if (TextUtil.strip(line).isBlank()) card.add(new Spacer(0, 2));
				else card.add(new Label(ItemDecoder.legacy(line)).fill());
			}
		}
		if (!d.heldName().isEmpty()) {
			card.add(Spacer.divider());
			card.add(new Label(ItemDecoder.legacy("§7Held item: " + d.heldName())).fill());
			for (String line : d.heldLore()) card.add(new Label(ItemDecoder.legacy(line)).fill());
		}
		return card;
	}

	private static Component statValue(String v) {
		return Component.literal(v).withColor(v.startsWith("-") ? 0xFFFF5555 : 0xFF55FF55);
	}

	/** The lore after the stat block, without the type line at the top and the rarity footer. */
	private static List<String> abilities(List<String> lore) {
		List<String> out = new ArrayList<>();
		boolean started = false;
		for (int i = 0; i < lore.size(); i++) {
			String p = TextUtil.strip(lore.get(i));
			if (i == lore.size() - 1 && p.endsWith(" PET")) break;
			if (!started) {
				// skip "Combat Pet", blank and "Stat: +x" lines
				if (p.isBlank() || p.endsWith(" Pet") || p.matches("^[A-Za-z' ]+: [+-]?[\\d,.]+%?.*$")) continue;
				started = true;
			}
			out.add(lore.get(i));
		}
		while (!out.isEmpty() && TextUtil.strip(out.getLast()).isBlank()) out.removeLast();
		return out;
	}

	// ---------------------------------------------------------------- pages

	private void page(Box body, ProfileView v, String key, String empty) {
		List<ProfilePages.Group> groups = v.pages.getOrDefault(key, List.of());
		if (groups.isEmpty()) body.add(muted(empty));
		else groups(body, groups);
	}

	private static void groups(Box body, List<ProfilePages.Group> groups) {
		for (ProfilePages.Group g : groups) {
			body.add(heading(g.title()));
			for (ProfilePages.Row r : g.rows()) {
				if (r.fraction() >= 0) {
					float f = r.fraction();
					body.add(new ProgressBar(() -> f).text(() -> Component.literal(r.label() + "  " + r.value())).fill());
				} else {
					body.add(new KeyValue(r.label(), r.value()).fill());
				}
			}
		}
	}

	/** Garden and museum come from their own endpoints, fetched when first opened. */
	private void remotePage(Box body, ProfileView v, Remote r) {
		if (remote.containsKey(r)) {
			if (remote.get(r).isEmpty()) body.add(muted("Nothing to show (this player may have the API for it disabled)."));
			else groups(body, remote.get(r));
			return;
		}
		if (remoteError.containsKey(r)) {
			body.add(new Label(remoteError.get(r)).color(() -> Theme.current.danger()).wrap(300).fill());
			return;
		}
		body.add(muted("Loading..."));
		if (!remoteLoading.add(r) || result == null) return;
		int mine = serial;
		String undashed = result.uuid().toString().replace("-", "");
		String path = (r == Remote.GARDEN ? "skyblock/garden?profile=" : "skyblock/museum?profile=") + v.profileId;
		ProfileApi.fetch(path).whenCompleteAsync((json, e) -> {
			if (mine != serial) return;
			if (e != null) {
				Throwable c = e instanceof CompletionException && e.getCause() != null ? e.getCause() : e;
				remoteError.put(r, c instanceof ProfileApi.ProfileException ? c.getMessage() : "Could not load this page.");
			} else {
				remote.put(r, r == Remote.GARDEN ? ProfilePages.garden(json) : ProfilePages.museum(json, undashed));
			}
			remoteLoading.remove(r);
			refresh();
		}, Http.CLIENT_THREAD);
	}

	private boolean noInv(Box body, ProfileView v) {
		if (v.inventoryApi && !v.items.isEmpty()) return false;
		body.add(new Label("This player has the Inventory API disabled (or the data is empty).")
			.color(() -> Theme.current.textMuted()).wrap(280).fill());
		return true;
	}

	private void networth(Box body, ProfileView v) {
		body.add(heading("Total " + TextUtil.formatCoinsShort(v.networth)));
		for (ProfileView.Section s : v.networthSections) {
			double frac = v.networth <= 0 ? 0 : s.value() / v.networth;
			body.add(new ProgressBar(() -> (float) frac).text(() -> Component.literal(s.name() + "  " + TextUtil.formatCoinsShort(s.value()))).fill());
		}
		if (!v.topItems.isEmpty()) {
			body.add(heading("Most valuable items"));
			for (ProfileView.Top t : v.topItems) body.add(new KeyValue(t.name(), TextUtil.formatCoinsShort(t.value())).fill());
		}
		body.add(muted("Estimates from current market prices; pet levels are not valued."));
	}

	// ---------------------------------------------------------------- helpers

	private static Label heading(String text) {
		return new Label(text).color(() -> Theme.current.accent());
	}

	private static Label muted(String text) {
		return new Label(text).color(() -> Theme.current.textMuted());
	}

	private static void grid(Box body, List<ItemStack> stacks, int columns) {
		if (stacks.isEmpty()) {
			body.add(muted("Empty."));
			return;
		}
		Box col = Box.column().gap(0);
		for (int i = 0; i < stacks.size(); i += columns) {
			Box row = Box.row().gap(0);
			for (int j = i; j < Math.min(stacks.size(), i + columns); j++) row.add(new ItemSlot(stacks.get(j)));
			col.add(row);
		}
		body.add(col);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
		super.extractRenderState(g, mouseX, mouseY, delta);
		if (model == null || view == null) return;
		// wardrobe preview: hovered set, else the pinned one, else what the player wears
		List<ItemStack> preview = null;
		for (int i = 0; i < wardrobeCols.size(); i++) if (wardrobeCols.get(i).isHovered()) preview = wardrobeSets.get(i);
		if (preview == null) preview = pinnedSet;
		model.equip(preview != null ? preview : currentArmor(view), handItem(view));
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (event.isEscape() && getFocus() == null) {
			onClose();
			return true;
		}
		return super.keyPressed(event);
	}
}
