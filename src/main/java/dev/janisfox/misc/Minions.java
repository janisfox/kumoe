package dev.janisfox.misc;

import java.lang.reflect.Type;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import com.google.gson.reflect.TypeToken;

import dev.janisfox.render.WorldRender;
import dev.janisfox.screen.ContainerHooks;
import dev.janisfox.skyblock.Island;
import dev.janisfox.skyblock.SkyBlock;
import dev.janisfox.util.DataStore;
import dev.janisfox.util.Patterns;
import dev.janisfox.util.Safe;
import dev.janisfox.util.TextUtil;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.phys.Vec3;

/**
 * Minion helpers: remembers when you last collected from each minion on your island (taken from the minion you
 * opened and the click inside its menu) and draws the age above it. Display only.
 */
final class Minions {
	/** Menu title: {@code "Cobblestone Minion XI"}. */
	private static final Pattern TITLE = Patterns.compile("misc.Minions.TITLE", "^.+ Minion [IVXLC]+$");
	private static final Type MAP = new TypeToken<Map<String, Long>>() {}.getType();
	private static final DataStore<Map<String, Long>> STORE = DataStore.ofProfile("minion_collected", MAP, HashMap::new);
	private static final long CLICK_WINDOW_MS = 15_000;

	private record Label(Vec3 pos, String text) {}

	private static int[] opened;
	private static long openedAt;
	private static List<Label> labels = List.of();
	private static int ticks;

	private Minions() {}

	/** Key ({@code "x,y,z"}) of the minion you opened in the last 15 seconds on your island, or null. */
	static String openedKey() {
		int[] p = opened;
		if (p == null || System.currentTimeMillis() - openedAt > CLICK_WINDOW_MS) return null;
		return p[0] + "," + p[1] + "," + p[2];
	}

	/** Whether {@code title} is a minion menu title. */
	static boolean isMinionMenu(String title) {
		return TITLE.matcher(title).matches();
	}

	static void init() {
		UseEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
			if (level.isClientSide() && entity instanceof ArmorStand && SkyBlock.isOn(Island.PRIVATE_ISLAND)) {
				opened = new int[] {entity.getBlockX(), entity.getBlockY(), entity.getBlockZ()};
				openedAt = System.currentTimeMillis();
			}
			return InteractionResult.PASS;
		});
		ContainerHooks.onSlotClick((screen, slot, button, input) -> {
			if (slot == null || opened == null || !ContainerHooks.isContainerSlot(slot) || !slot.hasItem()) return false;
			if (!MiscModule.MINION_COLLECTED.isEnabled() || System.currentTimeMillis() - openedAt > CLICK_WINDOW_MS) return false;
			if (!TITLE.matcher(MiscUtil.title(screen)).matches()) return false;
			String name = MiscUtil.name(slot.getItem());
			if (name.isEmpty() || MiscUtil.isPane(slot.getItem())) return false;
			int[] p = opened;
			STORE.edit(m -> m.put(p[0] + "," + p[1] + "," + p[2], System.currentTimeMillis()));
			return false;
		});
		Safe.endTick(Minions::tick);
		WorldRender.onRender(Minions::render);
	}

	private static void tick(Minecraft mc) {
		if (++ticks < 40) return;
		ticks = 0;
		if (!MiscModule.MINION_COLLECTED.isEnabled() || !SkyBlock.isOn(Island.PRIVATE_ISLAND)) {
			labels = List.of();
			return;
		}
		long now = System.currentTimeMillis();
		List<Label> out = new ArrayList<>();
		for (Map.Entry<String, Long> e : STORE.get().entrySet()) {
			String[] p = e.getKey().split(",");
			if (p.length != 3) continue;
			try {
				Vec3 pos = new Vec3(Integer.parseInt(p[0]) + 0.5, Integer.parseInt(p[1]) + 1.6, Integer.parseInt(p[2]) + 0.5);
				out.add(new Label(pos, "Collected " + TextUtil.formatAge(Duration.ofMillis(now - e.getValue())) + " ago"));
			} catch (NumberFormatException ignored) {}
		}
		labels = out;
	}

	private static void render(WorldRender.Ctx ctx) {
		if (!MiscModule.MINION_COLLECTED.isEnabled()) return;
		for (Label l : labels) {
			if (ctx.distanceTo(l.pos()) > 20) continue;
			ctx.label(l.pos(), l.text(), dev.janisfox.ui.Theme.current.text(), 0.8f, true, false);
		}
	}
}
