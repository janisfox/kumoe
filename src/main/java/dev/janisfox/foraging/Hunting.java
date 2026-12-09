package dev.janisfox.foraging;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import dev.janisfox.chat.ChatHooks;
import dev.janisfox.entity.MobDetector;
import dev.janisfox.entity.SkyBlockMob;
import dev.janisfox.feature.Category;
import dev.janisfox.item.SkyBlockItem;
import dev.janisfox.price.Prices;
import dev.janisfox.render.Glow;
import dev.janisfox.screen.ContainerHooks;
import dev.janisfox.tracker.ProfitTracker;
import dev.janisfox.tracker.TrackerHud;
import dev.janisfox.ui.Theme;
import dev.janisfox.ui.hud.TextHud;
import dev.janisfox.util.DataStore;
import dev.janisfox.util.Patterns;
import dev.janisfox.util.TextUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

/**
 * Hunting helpers: shard tracker, lasso display, shard levels and box value in the hunting menus, mob highlighters and
 * the Safari checklist. Menu titles and chat lines are written from memory, see the comments. Display only.
 */
final class Hunting {
	/** Chat: {@code "You caught a Hideonleaf Shard!"} / {@code "You caught 3x Invisibug Shard."} (unverified). */
	private static final Pattern CATCH = Patterns.compile("foraging.Hunting.CATCH", "^You caught (?:an? |(\\d+)x )?(.+?) Shard[!.]?$");
	/** Menu titles (unverified): the shard box and the attribute menu. */
	private static final String BOX = "Hunting Box", ATTRIBUTE_MENU = "Attribute Menu";
	/** Lore: {@code "Level 3/10"} or {@code "Attribute Level: 3"}. */
	private static final Pattern LEVEL = Patterns.compile("foraging.Hunting.LEVEL", "^(?:Attribute )?Level:? (\\d+)(?:/(\\d+))?$");
	/** Lore of a lasso: {@code "Cooldown: 3s"}, {@code "Charges: 2/3"}. */
	private static final Pattern LASSO_LINE = Patterns.compile("foraging.Hunting.LASSO_LINE", "^(Cooldown|Charges?|Uses|Range).*$");

	static final class Seen {
		Set<String> names = new HashSet<>();
	}

	private static ProfitTracker tracker;
	private static DataStore<Seen> seen;
	private static String boxValue = "";
	private static List<Component> lassoLines = List.of();
	private static List<Component> safariLines = List.of();
	private static int ticks;

	private Hunting() {}

	static void init() {
		tracker = new ProfitTracker("hunting", "Hunting", Category.FORAGING);
		TrackerHud.register(tracker, ForagingModule.SHARDS::isEnabled, 0.01f, 0.6f);
		seen = DataStore.ofProfile("hunting_seen", Seen.class, Seen::new);

		ChatHooks.onChat(CATCH, Hunting::caught);
		ContainerHooks.slotOverlay((screen, slot, g) -> {
			if (!ForagingModule.ATTRIBUTES.isEnabled() || !isShardMenu(screen) || !ContainerHooks.isContainerSlot(slot) || !slot.hasItem()) return;
			int lv = level(slot.getItem());
			if (lv <= 0) return;
			String s = Integer.toString(lv);
			var font = Minecraft.getInstance().font;
			g.text(font, s, slot.x + 17 - font.width(s), slot.y + 9, 0xFFFFFFFF, true);
		});
		ContainerHooks.onRender((screen, g, mx, my) -> {
			if (!ForagingModule.BOX_VALUE.isEnabled() || !ContainerHooks.title(screen).equals(BOX) || boxValue.isEmpty()) return;
			g.text(Minecraft.getInstance().font, boxValue, ContainerHooks.left(screen), ContainerHooks.top(screen) - 11, Theme.current.textMuted(), true);
		});
		dev.janisfox.util.Safe.endTick(Hunting::tick);

		Glow.register(Hunting::highlighted, () -> ForagingModule.HIGHLIGHT_COLOR.argb());
		TextHud.of("foraging.lasso", "Lasso", () -> lassoLines)
			.refreshTicks(10)
			.minWidth(80)
			.at(0.5f, 0.78f)
			.showWhen(() -> ForagingModule.LASSO.isEnabled() && !lassoLines.isEmpty())
			.register();
		TextHud.of("foraging.safari", "Safari checklist", () -> safariLines)
			.title("Safari")
			.refreshTicks(20)
			.minWidth(100)
			.at(0.85f, 0.4f)
			.showWhen(() -> ForagingModule.SAFARI.isEnabled() && !safariLines.isEmpty())
			.register();
	}

	private static void caught(Matcher m) {
		if (!ForagingModule.SHARDS.isEnabled()) return;
		int n = m.group(1) == null ? 1 : Integer.parseInt(m.group(1));
		String name = m.group(2).trim();
		// Item id guess: "SHARD_HIDEONLEAF"; falls back to a plain counter when there is no price.
		String id = "SHARD_" + name.toUpperCase(Locale.ROOT).replace(' ', '_');
		if (Prices.bazaar(id) != null || Prices.lowestBin(id) != null) tracker.addItem(id, n);
		else tracker.addCount(name + " Shard", n);
	}

	private static boolean isShardMenu(AbstractContainerScreen<?> screen) {
		String t = ContainerHooks.title(screen);
		return t.equals(BOX) || t.equals(ATTRIBUTE_MENU);
	}

	private static List<String> lore(ItemStack stack) {
		ItemLore lore = stack.get(DataComponents.LORE);
		if (lore == null) return List.of();
		return lore.lines().stream().map(c -> TextUtil.strip(c.getString()).trim()).toList();
	}

	private static int level(ItemStack stack) {
		for (String line : lore(stack)) {
			Matcher m = LEVEL.matcher(line);
			if (m.matches()) return Integer.parseInt(m.group(1));
		}
		return 0;
	}

	private static boolean highlighted(Entity e) {
		if (!ForagingModule.HIGHLIGHT.isEnabled() || !SkyBlock_in()) return false;
		SkyBlockMob mob = MobDetector.of(e);
		String name = mob != null ? mob.name() : (e instanceof net.minecraft.world.entity.decoration.ArmorStand || !e.hasCustomName() ? null
			: TextUtil.strip(e.getCustomName().getString()));
		if (name == null) return false;
		for (String n : ForagingModule.HIGHLIGHT_NAMES.get()) if (!n.isBlank() && name.toLowerCase(Locale.ROOT).contains(n.toLowerCase(Locale.ROOT))) return true;
		return false;
	}

	private static boolean SkyBlock_in() {
		return dev.janisfox.skyblock.SkyBlock.inSkyBlock();
	}

	private static void tick(Minecraft mc) {
		if (++ticks < 10 || mc.player == null) return;
		ticks = 0;
		// Lasso: held item whose name has "Lasso".
		ItemStack held = mc.player.getMainHandItem();
		lassoLines = List.of();
		if (ForagingModule.LASSO.isEnabled() && !held.isEmpty() && TextUtil.strip(held.getHoverName().getString()).contains("Lasso")) {
			List<Component> out = new ArrayList<>(3);
			out.add(Component.literal(TextUtil.strip(held.getHoverName().getString())).withColor(Theme.current.accent()));
			for (String line : lore(held)) if (LASSO_LINE.matcher(line).matches() && out.size() < 4) out.add(Component.literal(line).withColor(Theme.current.text()));
			lassoLines = out;
		}
		// Box value and Safari "seen" set while the hunting box is open.
		if (mc.gui.screen() instanceof AbstractContainerScreen<?> screen && ContainerHooks.title(screen).equals(BOX)) {
			double total = 0;
			for (Slot slot : ContainerHooks.containerSlots(screen)) {
				if (!slot.hasItem()) continue;
				ItemStack stack = slot.getItem();
				seen.get().names.add(TextUtil.strip(stack.getHoverName().getString()).trim().toLowerCase(Locale.ROOT));
				String id = SkyBlockItem.idOf(stack);
				if (id.isEmpty()) continue;
				Prices.BazaarPrice bz = Prices.bazaar(id);
				Double bin = bz == null ? Prices.lowestBin(id) : null;
				double unit = bz != null ? bz.instantSell() : bin == null ? 0 : bin;
				total += unit * stack.getCount();
			}
			seen.markDirty();
			boxValue = "Box value: " + TextUtil.formatCoinsShort(total);
		}
		safariLines = safari();
	}

	private static List<Component> safari() {
		List<String> targets = ForagingModule.SAFARI_TARGETS.get();
		if (!ForagingModule.SAFARI.isEnabled() || targets.isEmpty()) return List.of();
		Theme t = Theme.current;
		List<Component> out = new ArrayList<>(targets.size());
		int have = 0;
		for (String target : targets) {
			String key = target.toLowerCase(Locale.ROOT);
			boolean owned = false;
			for (String n : seen.get().names) if (n.contains(key)) owned = true;
			if (owned) have++;
			else if (out.size() < 8) out.add(Component.literal("[ ] " + target).withColor(t.textMuted()));
		}
		out.add(0, Component.literal(have + "/" + targets.size() + " found").withColor(t.accent()));
		return out;
	}
}
