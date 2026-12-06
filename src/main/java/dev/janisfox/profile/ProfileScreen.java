package dev.janisfox.profile;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;

import dev.janisfox.Kumoe;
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
import dev.janisfox.ui.widget.RailItem;
import dev.janisfox.ui.widget.Spacer;
import dev.janisfox.net.Http;
import dev.janisfox.util.TextUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Profile viewer screen: left rail with tabs, profile switcher in the header, content on the right. */
public class ProfileScreen extends UIScreen {
	private enum Tab {
		OVERVIEW("Overview", Items.PLAYER_HEAD), INVENTORY("Inventory", Items.CHEST), ARMOR("Armor", Items.DIAMOND_CHESTPLATE),
		WARDROBE("Wardrobe", Items.LEATHER_CHESTPLATE), ENDER("Ender Chest", Items.ENDER_CHEST),
		ACCESSORIES("Accessories", Items.NETHER_STAR), BACKPACKS("Backpacks", Items.BUNDLE), PETS("Pets", Items.BONE),
		NETWORTH("Networth", Items.GOLD_INGOT),
		COLLECTIONS("Collections", Items.WRITABLE_BOOK), MINING("Mining", Items.DIAMOND_PICKAXE), FORAGING("Foraging", Items.JUNGLE_SAPLING),
		BESTIARY("Bestiary", Items.ROTTEN_FLESH), DUNGEONS("Dungeons", Items.WITHER_SKELETON_SKULL),
		KUUDRA("Kuudra", Items.MAGMA_CREAM), RIFT("Rift", Items.ENDER_EYE), GARDEN("Garden", Items.WHEAT),
		MUSEUM("Museum", Items.ITEM_FRAME);

		final String label;
		final net.minecraft.world.item.Item icon;

		Tab(String label, net.minecraft.world.item.Item icon) {
			this.label = label;
			this.icon = icon;
		}
	}

	private final String requested;
	private boolean started;
	private String error;
	private ProfileApi.Result result;
	private int profileIndex;
	private ProfileView view;
	private boolean computing;
	private Tab tab = Tab.OVERVIEW;
	private int serial;
	/** Lazily fetched pages (garden, museum) of the selected profile: tab name to groups, or an error message. */
	private final java.util.Map<Tab, List<ProfilePages.Group>> remote = new java.util.EnumMap<>(Tab.class);
	private final java.util.Map<Tab, String> remoteError = new java.util.EnumMap<>(Tab.class);
	private final java.util.Set<Tab> remoteLoading = java.util.EnumSet.noneOf(Tab.class);

	public ProfileScreen(String player) {
		super(Component.literal("Profile"), null);
		this.requested = player;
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
					select(0);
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
			}
			refresh();
		}, Http.CLIENT_THREAD);
	}

	// ---------------------------------------------------------------- layout

	@Override
	protected UIComponent<?> build() {
		boolean compact = width < 340;
		int railW = compact ? 26 : 100;
		int panelW = Math.clamp(width - 16, Math.min(220, width), 440);
		int panelH = Math.clamp(height - 16, Math.min(130, height), 300);
		int innerH = panelH - 12;

		Box rail = Box.column().gap(2).size(railW, innerH);
		Box items = Box.column().gap(2).height(innerH - 24).scrollable();
		for (Tab t : Tab.values()) {
			RailItem r = new RailItem(new ItemStack(t.icon), t.label, t == tab, () -> {
				tab = t;
				refresh();
			});
			if (compact) r.iconOnly();
			items.add(r.fill());
		}
		rail.add(items.fill());
		if (!compact) rail.add(new Button("Close", b -> onClose()).accent().fill());

		return new Panel().layout(UIContainer.Layout.ROW).gap(6).size(panelW, panelH).add(
			rail, Spacer.vertical(innerH), content(innerH).fill());
	}

	private UIComponent<?> content(int innerH) {
		String who = result != null ? result.name() : requested == null ? "you" : requested;
		Box header = Box.row().gap(6).add(new Label("Profile ›").color(() -> Theme.current.textMuted()),
			new Label(who).color(() -> Theme.current.accent()));
		if (result != null && result.profiles().size() > 1) {
			header.add(new Button(Component.literal(result.profiles().get(profileIndex).name() + " ↻"), b -> {
				select((profileIndex + 1) % result.profiles().size());
				refresh();
			}).height(16).tooltip("Switch profile"));
		} else if (result != null) {
			header.add(new Label(result.profiles().get(0).name()).color(() -> Theme.current.textMuted()));
		}

		Box body = Box.column().gap(4).height(innerH - 16 - 4 - 8).scrollable();
		if (error != null) {
			body.add(new Label(error).color(() -> Theme.current.danger()).wrap(280).fill());
		} else if (view == null) {
			body.add(new Label(computing || result != null ? "Reading profile data..." : "Loading profile...")
				.color(() -> Theme.current.textMuted()));
		} else {
			fill(body, view);
		}
		return Box.column().gap(4).height(innerH).add(header.fill(), Spacer.divider(), body.fill());
	}

	private void fill(Box body, ProfileView v) {
		switch (tab) {
			case OVERVIEW -> overview(body, v);
			case INVENTORY -> {
				if (noInv(body, v)) return;
				List<ItemStack> inv = v.items.getOrDefault("Inventory", List.of());
				// main inventory is slots 9..35, hotbar 0..8
				List<ItemStack> ordered = new ArrayList<>();
				if (inv.size() >= 36) {
					ordered.addAll(inv.subList(9, 36));
					ordered.addAll(inv.subList(0, 9));
				} else ordered.addAll(inv);
				grid(body, ordered, 9);
			}
			case ARMOR -> {
				if (noInv(body, v)) return;
				List<ItemStack> armor = new ArrayList<>(v.items.getOrDefault("Armor", List.of()));
				java.util.Collections.reverse(armor); // API order is boots first
				body.add(heading("Armor"));
				grid(body, armor, 4);
				body.add(heading("Equipment"));
				grid(body, v.items.getOrDefault("Equipment", List.of()), 4);
			}
			case WARDROBE -> {
				if (noInv(body, v)) return;
				grid(body, v.items.getOrDefault("Wardrobe", List.of()), 9);
			}
			case ENDER -> {
				if (noInv(body, v)) return;
				grid(body, v.items.getOrDefault("Ender Chest", List.of()), 9);
				if (v.items.containsKey("Vault")) {
					body.add(heading("Personal vault"));
					grid(body, v.items.get("Vault"), 9);
				}
			}
			case ACCESSORIES -> {
				if (noInv(body, v)) return;
				groups(body, v.pages.getOrDefault("power", List.of()));
				grid(body, v.items.getOrDefault("Accessories", List.of()), 9);
			}
			case BACKPACKS -> {
				if (noInv(body, v)) return;
				if (v.backpacks.isEmpty()) body.add(muted("No backpacks."));
				v.backpacks.forEach((n, list) -> {
					body.add(heading(n));
					grid(body, list, 9);
				});
			}
			case COLLECTIONS -> page(body, v, "collections", "No collection data (the Collections API may be off).");
			case MINING -> page(body, v, "mining", "No mining data.");
			case FORAGING -> page(body, v, "foraging", "No Heart of the Forest data.");
			case BESTIARY -> page(body, v, "bestiary", "No bestiary data.");
			case DUNGEONS -> page(body, v, "dungeons", "No dungeon runs.");
			case KUUDRA -> page(body, v, "kuudra", "No Kuudra data.");
			case RIFT -> page(body, v, "rift", "No Rift data.");
			case GARDEN, MUSEUM -> remotePage(body, v);
			case PETS -> pets(body, v);
			case NETWORTH -> networth(body, v);
		}
	}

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
					body.add(line(r.label(), r.value()));
				}
			}
		}
	}

	/** Garden and museum come from their own endpoints, fetched when the tab is first opened. */
	private void remotePage(Box body, ProfileView v) {
		Tab t = tab;
		if (remote.containsKey(t)) {
			if (remote.get(t).isEmpty()) body.add(muted("Nothing to show (this player may have the API for it disabled)."));
			else groups(body, remote.get(t));
			return;
		}
		if (remoteError.containsKey(t)) {
			body.add(new Label(remoteError.get(t)).color(() -> Theme.current.danger()).wrap(280).fill());
			return;
		}
		body.add(muted("Loading..."));
		if (!remoteLoading.add(t) || result == null) return;
		int mine = serial;
		String undashed = result.uuid().toString().replace("-", "");
		String path = (t == Tab.GARDEN ? "skyblock/garden?profile=" : "skyblock/museum?profile=") + v.profileId;
		ProfileApi.fetch(path).whenCompleteAsync((root, e) -> {
			if (mine != serial) return;
			if (e != null) {
				Throwable c = e instanceof CompletionException && e.getCause() != null ? e.getCause() : e;
				remoteError.put(t, c instanceof ProfileApi.ProfileException ? c.getMessage() : "Could not load this page.");
			} else {
				remote.put(t, t == Tab.GARDEN ? ProfilePages.garden(root) : ProfilePages.museum(root, undashed));
			}
			remoteLoading.remove(t);
			refresh();
		}, Http.CLIENT_THREAD);
	}

	private boolean noInv(Box body, ProfileView v) {
		if (v.inventoryApi && !v.items.isEmpty()) return false;
		body.add(new Label("This player has the Inventory API disabled (or the data is empty).")
			.color(() -> Theme.current.textMuted()).wrap(280).fill());
		return true;
	}

	// ---------------------------------------------------------------- tabs

	private void overview(Box body, ProfileView v) {
		body.add(heading(String.format(Locale.ROOT, "Skills (average %.2f)", v.skillAverage)));
		for (ProfileView.Skill s : v.skills) body.add(bar(s.name() + " " + s.level().level(), s.level(), s.xp()).fill());

		body.add(heading(String.format(Locale.ROOT, "Catacombs %d", v.catacombs.level())));
		body.add(bar("Catacombs " + v.catacombs.level(), v.catacombs, v.catacombsXp).fill());
		for (ProfileView.Named c : v.classes) {
			String mark = c.name().equalsIgnoreCase(v.selectedClass) ? " *" : "";
			body.add(bar(c.name() + " " + c.level().level() + mark, c.level(), c.xp()).fill());
		}

		body.add(heading("Slayers"));
		for (ProfileView.Named s : v.slayers) body.add(bar(s.name() + " " + s.level().level(), s.level(), s.xp()).fill());

		body.add(heading("Wealth"));
		body.add(line("Purse", TextUtil.formatCoins(v.purse)));
		body.add(line("Bank", TextUtil.formatCoins(v.bank)));
		body.add(line("SkyBlock level", String.format(Locale.ROOT, "%.1f", v.sbLevel)));
		body.add(line("Networth", TextUtil.formatCoinsShort(v.networth)));
	}

	private void pets(Box body, ProfileView v) {
		if (v.pets.isEmpty()) {
			body.add(muted("No pets (or the API for them is off)."));
			return;
		}
		for (ProfileView.Pet p : v.pets) {
			String text = (p.active() ? "[Active] " : "") + "Lvl " + p.level() + " " + p.displayName()
				+ (p.held().isEmpty() ? "" : " - " + ProfileView.pretty(p.held().replace("PET_ITEM_", "")));
			ItemStack icon = new ItemStack(Items.BONE);
			icon.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME, Component.literal(p.displayName()).withStyle(tierColor(p.tier())));
			Box row = Box.row().gap(4).add(new ItemSlot(icon).background(false),
				new Label(Component.literal(text).withStyle(tierColor(p.tier()))).fill());
			row.tooltip(() -> List.of(Component.literal(p.displayName() + " (" + ProfileView.pretty(p.tier()) + ")").withStyle(tierColor(p.tier())),
				Component.literal(String.format(Locale.ROOT, "%,.0f XP", p.exp())),
				Component.literal(p.value() > 0 ? "Worth ~" + TextUtil.formatCoinsShort(p.value()) : "No price data")));
			body.add(row.fill());
		}
	}

	private void networth(Box body, ProfileView v) {
		body.add(heading("Total " + TextUtil.formatCoinsShort(v.networth)));
		for (ProfileView.Section s : v.networthSections) {
			double frac = v.networth <= 0 ? 0 : s.value() / v.networth;
			body.add(new ProgressBar(() -> (float) frac).text(() -> Component.literal(s.name() + "  " + TextUtil.formatCoinsShort(s.value()))).fill());
		}
		if (!v.topItems.isEmpty()) {
			body.add(heading("Most valuable items"));
			for (ProfileView.Top t : v.topItems) body.add(line(t.name(), TextUtil.formatCoinsShort(t.value())));
		}
		body.add(muted("Estimates from current market prices; pet levels are not valued."));
	}

	// ---------------------------------------------------------------- helpers

	private static net.minecraft.ChatFormatting tierColor(String tier) {
		return switch (tier == null ? "" : tier.toUpperCase(Locale.ROOT)) {
			case "UNCOMMON" -> net.minecraft.ChatFormatting.GREEN;
			case "RARE" -> net.minecraft.ChatFormatting.BLUE;
			case "EPIC" -> net.minecraft.ChatFormatting.DARK_PURPLE;
			case "LEGENDARY" -> net.minecraft.ChatFormatting.GOLD;
			case "MYTHIC" -> net.minecraft.ChatFormatting.LIGHT_PURPLE;
			default -> net.minecraft.ChatFormatting.WHITE;
		};
	}

	private static ProgressBar bar(String name, Levels.Level lv, double xp) {
		return new ProgressBar(() -> (float) lv.progress()).text(() -> Component.literal(name + (lv.need() > 0
			? "  " + TextUtil.formatCoinsShort(lv.into()) + " / " + TextUtil.formatCoinsShort(lv.need())
			: "  " + TextUtil.formatCoinsShort(xp))));
	}

	private static Label heading(String text) {
		return new Label(text).color(() -> Theme.current.accent());
	}

	private static Label muted(String text) {
		return new Label(text).color(() -> Theme.current.textMuted());
	}

	private static Label line(String key, String value) {
		return new Label(Component.literal(key + ": ").append(Component.literal(value).withStyle(net.minecraft.ChatFormatting.WHITE)))
			.color(() -> Theme.current.textMuted());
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
	public boolean keyPressed(KeyEvent event) {
		if (event.isEscape() && getFocus() == null) {
			onClose();
			return true;
		}
		return super.keyPressed(event);
	}
}
