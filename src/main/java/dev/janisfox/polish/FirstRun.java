package dev.janisfox.polish;

import java.util.EnumSet;
import java.util.Set;

import dev.janisfox.config.ConfigMigration;
import dev.janisfox.config.CoreSettings;
import dev.janisfox.config.KumoeConfig;
import dev.janisfox.feature.Category;
import dev.janisfox.feature.Feature;
import dev.janisfox.feature.Features;
import net.minecraft.client.Minecraft;

/** First launch handling: decides when to show the setup screen and applies its presets. */
final class FirstRun {
	/** Which features the setup keeps on. */
	enum Preset {
		DEFAULT("Default", "Every feature as the mod author set it."),
		INFO("Info only", "Prices, HUD, events, scoreboard and profile. Everything else off."),
		MINIMAL("Minimal", "Only prices and quality of life. Everything else off.");

		final String label;
		final String blurb;

		Preset(String label, String blurb) {
			this.label = label;
			this.blurb = blurb;
		}
	}

	private static final Set<Category> INFO_KEEP = EnumSet.of(Category.GENERAL, Category.PRICES, Category.HUD,
		Category.EVENTS, Category.SCOREBOARD, Category.PROFILE, Category.KEYBINDS);
	private static final Set<Category> MINIMAL_KEEP = EnumSet.of(Category.GENERAL, Category.PRICES, Category.QOL,
		Category.KEYBINDS);

	/** Activities picked in the setup; each turns on the HUD widgets of its group. */
	enum Interest {
		DUNGEONS("Dungeons", "Map, score, secrets, splits", "dungeons", net.minecraft.world.item.Items.WITHER_SKELETON_SKULL),
		SLAYER("Slayer & Combat", "Quest, boss health, profit", "slayer", net.minecraft.world.item.Items.DIAMOND_SWORD),
		MINING("Mining", "Commissions, powder, forge", "mining", net.minecraft.world.item.Items.DIAMOND_PICKAXE),
		FARMING("Farming", "Garden, visitors, pests", "farming", net.minecraft.world.item.Items.GOLDEN_HOE),
		FISHING("Fishing", "Bobber, sea creatures, trophies", "fishing", net.minecraft.world.item.Items.FISHING_ROD),
		FORAGING("Foraging & Hunting", "Trees, lasso, shards", "foraging", net.minecraft.world.item.Items.OAK_SAPLING),
		CRIMSON("Kuudra & Crimson", "Kuudra, reputation, bosses", "crimson", net.minecraft.world.item.Items.MAGMA_CREAM),
		DIANA("Diana", "Burrows and drop stats", "diana", net.minecraft.world.item.Items.GOLDEN_SHOVEL),
		RIFT("The Rift", "Rift timer, motes, trackers", "rift", net.minecraft.world.item.Items.ENDER_EYE),
		TRADING("Money & Trading", "Purse, orders, networth", "economy", net.minecraft.world.item.Items.EMERALD);

		final String label;
		final String blurb;
		final String hudGroup;
		final net.minecraft.world.item.Item icon;

		Interest(String label, String blurb, String hudGroup, net.minecraft.world.item.Item icon) {
			this.label = label;
			this.blurb = blurb;
			this.hudGroup = hudGroup;
			this.icon = icon;
		}

		/** Interest that matches the island the player is on, to preselect it. */
		static Interest forIsland(dev.janisfox.skyblock.Island island) {
			for (dev.janisfox.skyblock.IslandGroup g : dev.janisfox.skyblock.IslandGroup.values()) {
				if (!g.islands().contains(island) || g == dev.janisfox.skyblock.IslandGroup.HUBS) continue;
				return switch (g) {
					case FARMING -> FARMING;
					case MINING -> MINING;
					case FORAGING -> FORAGING;
					case DUNGEONS -> DUNGEONS;
					case COMBAT -> island == dev.janisfox.skyblock.Island.CRIMSON_ISLE || island == dev.janisfox.skyblock.Island.KUUDRA ? CRIMSON : SLAYER;
					case OTHER -> island == dev.janisfox.skyblock.Island.THE_RIFT ? RIFT : null;
					default -> null;
				};
			}
			return null;
		}
	}

	private static boolean checked;

	private FirstRun() {}

	/** True once, on the first tick in a world of a fresh install that hasn't done the setup yet. */
	static boolean shouldOpen(Minecraft mc) {
		if (mc.player == null || mc.gui.screen() != null) return false;
		// wait until SkyBlock has loaded (the setup preselects from the island), unless this isn't Hypixel at all
		if (dev.janisfox.skyblock.SkyBlock.onHypixel() && !dev.janisfox.skyblock.SkyBlock.inSkyBlock()) return false;
		PolishState st = PolishState.get();
		if (st.setupDone) return false;
		if (!checked) {
			checked = true;
			if (!ConfigMigration.wasFresh()) {
				// An existing install that just got the Polish module: nothing to set up.
				st.setupDone = true;
				PolishState.save();
				return false;
			}
		}
		return true;
	}

	static void finish() {
		PolishState.get().setupDone = true;
		PolishState.save();
	}

	/** Applies the preset to every feature except {@code chosen} (set by hand in the setup's essentials step). */
	static void apply(Preset preset, Set<Feature> chosen) {
		for (Feature f : Features.all()) {
			if (chosen.contains(f)) continue;
			boolean keep = switch (preset) {
				case DEFAULT -> true;
				case INFO -> INFO_KEEP.contains(f.category());
				case MINIMAL -> MINIMAL_KEEP.contains(f.category());
			};
			if (preset == Preset.DEFAULT) f.setEnabled(f.defaultEnabled());
			else if (!keep) f.setEnabled(false);
			else f.setEnabled(f.defaultEnabled());
		}
		KumoeConfig.save();
	}

	/** Shows the HUD widgets of the picked activities (and the everyday ones for the density) in the default layout. */
	static void applyHud(Set<Interest> interests, dev.janisfox.ui.hud.HudManager.Density density) {
		Set<String> groups = new java.util.HashSet<>();
		for (Interest i : interests) groups.add(i.hudGroup);
		dev.janisfox.ui.hud.HudManager.applyPreset(groups, density);
	}

	static void applyTheme(dev.janisfox.config.KumoeConfig.ThemeChoice choice) {
		CoreSettings.THEME.set(choice);
		ThemeManager.apply();
	}
}
