package dev.janisfox.slayer;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import dev.janisfox.chat.ChatHooks;
import dev.janisfox.render.WorldRender;
import dev.janisfox.skyblock.SkyBlock;
import dev.janisfox.ui.Notify;
import dev.janisfox.util.Patterns;
import dev.janisfox.util.Safe;
import dev.janisfox.util.TextUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;

/**
 * Per-slayer helpers, read from the name stands around the own boss and from the world: Voidgloom hit count, beacons
 * and Nukekubi heads, Blaze attunement with dagger advice ({@link DaggerHelper}) and fire pillars, Vampire phase alerts,
 * Tarantula egg sacs and cocoons. All of it is highlight and alert only. The wording of the stands is from memory; fix
 * the patterns in game if needed.
 */
public final class BossHelpers {
	// "☠ Voidgloom Seraph IV 5 Hits", "5 Hits"
	private static final Pattern HITS = Patterns.compile("slayer.BossHelpers.HITS", "(\\d+)\\s+Hits?\\b");
	// "ASHEN ♨ ...", "SPIRIT", "CRYSTAL", "AURIC": attunement of the Inferno Demonlord (stand text, case-insensitive)
	private static final Pattern ATTUNE = Patterns.compile("slayer.BossHelpers.ATTUNE", "(?i)\\b(ASHEN|SPIRIT|CRYSTAL|AURIC)\\b");
	// "Fire Pillar 5s", "FIRE PILLAR 5.0s"
	private static final Pattern PILLAR = Patterns.compile("slayer.BossHelpers.PILLAR", "(?i)fire pillar\\D{0,10}(\\d+(?:\\.\\d+)?)s");
	// Vampire phase words on the boss stands.
	private static final Map<String, String> VAMPIRE = Map.of(
		"TWINCLAWS", "Twinclaws",
		"ICHOR", "Ichor",
		"KILLER SPRING", "Killer Spring",
		"STEAK STAKE", "Steak Stake");
	// "Egg Sac"
	private static final Pattern EGG_SAC = Patterns.compile("slayer.BossHelpers.EGG_SAC", "(?i)egg sac");
	// "You have been cocooned!", "cocooned"
	private static final Pattern COCOON = Patterns.compile("slayer.BossHelpers.COCOON", "(?i).*cocoon.*");

	private static final int SCAN_TICKS = 10;
	private static final int BEACON_RADIUS = 12;

	private static volatile String phase;
	private static volatile int attuneColor = -1;
	private static String lastAttune;
	private static final Map<String, Long> ALERTED = new HashMap<>();
	private static volatile List<AABB> nukekubi = List.of();
	private static volatile List<AABB> eggSacs = List.of();
	private static volatile List<BlockPos> beacons = List.of();
	private static int ticks;

	private BossHelpers() {}

	public static void init() {
		ChatHooks.onChat(COCOON, m -> {
			if (active() && BossSettings.HELPER_ALERTS.get()) alert("cocoon", "COCOONED", "Break out of the cocoon");
		});
		Safe.endTick(mc -> {
			if (++ticks < SCAN_TICKS) return;
			ticks = 0;
			scan(mc);
		});
		WorldRender.onRender(BossHelpers::render);
	}

	private static boolean active() {
		return BossSettings.HELPERS.isEnabled() && SkyBlock.inSkyBlock();
	}

	/** Current phase text of the own boss for the HUD, or null. */
	public static String phase() { return phase; }

	/** Replaces {@code base} with the attunement color of the boss when known and enabled. */
	public static int tint(int base) {
		int c = attuneColor;
		return c >= 0 && BossSettings.ATTUNE_COLOR.get() ? c : base;
	}

	// ---------------------------------------------------------------- scan

	private static void scan(Minecraft mc) {
		if (mc.level == null || mc.player == null || !active()) {
			phase = null;
			attuneColor = -1;
			nukekubi = List.of();
			eggSacs = List.of();
			beacons = List.of();
			return;
		}
		String boss = SlayerQuest.lastBoss() == null ? "" : SlayerQuest.lastBoss();
		boolean alerts = BossSettings.HELPER_ALERTS.get();
		String found = null;
		int color = -1;
		for (String text : OwnBoss.texts()) {
			Matcher h = HITS.matcher(text);
			if (h.find()) found = "Hits phase: " + h.group(1);
			Matcher a = ATTUNE.matcher(text);
			if (a.find()) {
				String att = a.group(1).toUpperCase(Locale.ROOT);
				color = switch (att) {
					case "ASHEN" -> 0x7F7F7F;
					case "SPIRIT" -> 0xFFFFFF;
					case "CRYSTAL" -> 0x55FFFF;
					default -> 0xFFAA00;
				};
				found = "Attunement: " + capitalize(att);
				if (BossSettings.DAGGER.get()) found = dagger(mc, att, found, alerts);
			}
			Matcher p = PILLAR.matcher(text);
			if (p.find()) {
				found = "Fire pillar: " + p.group(1) + "s";
				if (alerts) alert("pillar", "FIRE PILLAR", p.group(1) + "s");
			}
			String upper = text.toUpperCase(Locale.ROOT);
			for (Map.Entry<String, String> v : VAMPIRE.entrySet()) {
				if (upper.contains(v.getKey())) {
					found = v.getValue();
					if (alerts) alert("vamp" + v.getKey(), v.getValue().toUpperCase(Locale.ROOT), boss);
				}
			}
		}
		if (color < 0) lastAttune = null;
		phase = OwnBoss.entity() == null ? null : found;
		attuneColor = color;

		boolean voidgloom = boss.startsWith("Voidgloom");
		boolean tarantula = boss.startsWith("Tarantula");
		scanStands(mc, voidgloom, tarantula);
		beacons = voidgloom && OwnBoss.entity() != null ? scanBeacons(mc, alerts) : List.of();
	}

	private static void scanStands(Minecraft mc, boolean voidgloom, boolean tarantula) {
		if (!voidgloom && !tarantula) {
			nukekubi = List.of();
			eggSacs = List.of();
			return;
		}
		List<AABB> heads = new ArrayList<>();
		List<AABB> sacs = new ArrayList<>();
		for (Entity e : mc.level.entitiesForRendering()) {
			if (!(e instanceof ArmorStand stand) || e.distanceToSqr(mc.player) > 40 * 40) continue;
			if (tarantula && stand.hasCustomName() && EGG_SAC.matcher(TextUtil.strip(stand.getCustomName().getString())).find()) {
				sacs.add(box(stand, 0.8));
			} else if (voidgloom && !stand.hasCustomName() && stand.isInvisible()
				&& stand.getItemBySlot(EquipmentSlot.HEAD).is(net.minecraft.world.item.Items.PLAYER_HEAD)) {
				heads.add(box(stand, 0.6));
			}
		}
		nukekubi = heads;
		eggSacs = sacs;
	}

	private static AABB box(Entity e, double size) {
		return new AABB(e.getX() - size / 2, e.getY(), e.getZ() - size / 2, e.getX() + size / 2, e.getY() + size, e.getZ() + size / 2);
	}

	private static List<BlockPos> scanBeacons(Minecraft mc, boolean alerts) {
		List<BlockPos> out = new ArrayList<>(2);
		BlockPos c = mc.player.blockPosition();
		BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
		for (int dx = -BEACON_RADIUS; dx <= BEACON_RADIUS; dx++) {
			for (int dz = -BEACON_RADIUS; dz <= BEACON_RADIUS; dz++) {
				for (int dy = -4; dy <= 6; dy++) {
					p.set(c.getX() + dx, c.getY() + dy, c.getZ() + dz);
					if (mc.level.getBlockState(p).is(Blocks.BEACON)) out.add(p.immutable());
				}
			}
		}
		if (!out.isEmpty() && alerts) alert("beacon", "BEACON", "Voidgloom beacon nearby");
		return out;
	}

	/** Appends the dagger advice to the phase text and alerts once per attunement change when the dagger is wrong. */
	private static String dagger(Minecraft mc, String att, String found, boolean alerts) {
		boolean[] ok = new boolean[1];
		String advice = DaggerHelper.advice(att, mc.player.getMainHandItem(), ok);
		if (advice == null) return found;
		if (!att.equals(lastAttune)) {
			lastAttune = att;
			if (alerts && !ok[0] && advice.endsWith(")")) Notify.title(capitalize(att).toUpperCase(Locale.ROOT), advice, false);
		}
		return found + " · " + advice;
	}

	// ---------------------------------------------------------------- alert + render

	/** One alert per key every 4 seconds. */
	private static void alert(String key, String title, String sub) {
		long now = System.currentTimeMillis();
		Long last = ALERTED.get(key);
		if (last != null && now - last < 4000) return;
		ALERTED.put(key, now);
		Notify.title(title, sub, false);
	}

	private static void render(WorldRender.Ctx ctx) {
		if (!active()) return;
		for (BlockPos p : beacons) ctx.box(new AABB(p), 0x40F87171, 0xFFF87171, 2f, true);
		for (AABB b : nukekubi) ctx.box(b, 0x40A78BFA, 0xFFA78BFA, 2f, true);
		for (AABB b : eggSacs) ctx.box(b, 0x40E5C07B, 0xFFE5C07B, 2f, true);
	}

	private static String capitalize(String s) {
		return s.charAt(0) + s.substring(1).toLowerCase(Locale.ROOT);
	}
}
