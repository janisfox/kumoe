package dev.janisfox.mining;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import dev.janisfox.feature.Category;
import dev.janisfox.feature.Feature;
import dev.janisfox.feature.Features;
import dev.janisfox.repo.KumoeData;
import dev.janisfox.skyblock.Island;
import dev.janisfox.skyblock.SkyBlock;
import dev.janisfox.ui.Theme;
import dev.janisfox.ui.hud.TextHud;
import dev.janisfox.util.Safe;
import dev.janisfox.util.TextUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

/**
 * Block strength guide: for the mining block you look at, its strength, how long it takes at your mining speed and
 * the speeds for the 4-tick softcap and an instant break ({@code data/mining/block_strength.json}). Mining speed comes
 * from the tab list's stats ({@code "Mining Speed: ⸕1,234"}, turn it on in Hypixel's tab list settings).
 */
final class BlockStrength {
	static final Feature FEATURE = Features.register(new Feature("mining.block_strength", Category.MINING, "Block strength guide")
		.description("Shows the strength of the mining block you look at, the time to break it at your mining speed and the "
			+ "speed needed for the softcap and instant breaks. Needs Mining Speed in the tab list for the time.")
		.defaultEnabled(false));

	/** Tab list stat row: {@code " Mining Speed: ⸕1,234"}. */
	private static final Pattern TAB_SPEED = Pattern.compile("^\\s*Mining Speed:\\s*\\W*(\\d[\\d,]*)");

	private static List<MiningData.Block> blocks = List.of();
	private static List<Component> cached = List.of();

	private BlockStrength() {}

	static void init() {
		KumoeData.json("mining/block_strength.json", json -> blocks = MiningData.parseBlocks(json));
		TextHud.of("mining.block_strength", "Block strength", BlockStrength::lines)
			.title("Block")
			.refreshTicks(2)
			.minWidth(120)
			.at(0.5f, 0.62f)
			.showWhen(() -> FEATURE.isEnabled() && !cached.isEmpty())
			.register();
		Safe.endTick(mc -> {
			if (mc.level == null || mc.level.getGameTime() % 2 != 0) return;
			cached = FEATURE.isEnabled() && SkyBlock.isOn(Island.DWARVEN_MINES, Island.CRYSTAL_HOLLOWS, Island.MINESHAFT) ? build() : List.of();
		});
	}

	private static List<Component> lines() {
		return cached;
	}

	static double miningSpeed() {
		for (String line : SkyBlock.tabLines()) {
			Matcher m = TAB_SPEED.matcher(line);
			if (m.find()) return TextUtil.parseNumber(m.group(1));
		}
		return Double.NaN;
	}

	private static List<Component> build() {
		Minecraft mc = Minecraft.getInstance();
		if (blocks.isEmpty() || mc.level == null || !(mc.hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) {
			return List.of();
		}
		String id = BuiltInRegistries.BLOCK.getKey(mc.level.getBlockState(hit.getBlockPos()).getBlock()).toString();
		List<MiningData.Block> found = MiningData.lookup(blocks, id, SkyBlock.island().name());
		if (found.isEmpty()) return List.of();
		Theme t = Theme.current;
		double speed = miningSpeed();
		List<Component> out = new ArrayList<>();
		for (MiningData.Block b : found) {
			out.add(Component.literal(b.name() + " ").withColor(t.text() & 0xFFFFFF)
				.append(Component.literal(TextUtil.formatCoins(b.strength()) + (b.unconfirmed() ? " (unconfirmed)" : "")).withColor(t.textMuted() & 0xFFFFFF)));
			if (!Double.isNaN(speed)) {
				int ticks = b.ticks(speed);
				out.add(Component.literal(ticks == 1 ? "Instant at " + TextUtil.formatCoins(speed) + " ⸕"
					: ticks + " ticks (" + String.format(Locale.ROOT, "%.2f", ticks / 20.0) + "s) at " + TextUtil.formatCoins(speed) + " ⸕")
					.withColor(t.textMuted() & 0xFFFFFF));
			}
			out.add(Component.literal("Softcap " + TextUtil.formatCoins(b.softcapSpeed()) + " ⸕, instant " + TextUtil.formatCoins(b.instantSpeed()) + " ⸕")
				.withColor(t.textMuted() & 0xFFFFFF));
		}
		return out;
	}
}
