package dev.janisfox.renderqol;

import java.util.List;

import dev.janisfox.config.BoolSetting;
import dev.janisfox.config.ColorSetting;
import dev.janisfox.config.IntSetting;
import dev.janisfox.config.Settings;
import dev.janisfox.config.StringListSetting;
import dev.janisfox.feature.Category;
import dev.janisfox.feature.Feature;
import dev.janisfox.feature.Features;
import dev.janisfox.module.Module;

/**
 * Entry point of the Rendering & performance workstream: hiding far entities, particles, armor, orbs and players,
 * a block overlay, glowing dropped items, player nametag tweaks and client-side item customization. Everything here
 * changes only what this client draws; nothing is sent to the server.
 */
public final class RenderModule implements Module {
	public static final StringListSetting ISLANDS = Settings.register(
		new StringListSetting("render.islands", Category.RENDER, "Only on these islands", List.of())
			.placeholder("island name, empty = every SkyBlock island"));

	public static final Feature HIDE_FAR = Features.register(new Feature("render.hide_far", Category.RENDER, "Hide far entities")
		.description("Stops drawing entities further away than the distance below.").defaultEnabled(false));
	public static final IntSetting HIDE_FAR_DISTANCE = Settings.register(
		new IntSetting("render.hide_far.distance", Category.RENDER, "Distance", 32, 8, 128)
			.format(v -> v + " blocks").parent(HIDE_FAR));
	public static final Feature HIDE_PARTICLES = Features.register(new Feature("render.hide_particles", Category.RENDER, "Hide particles")
		.description("Drops particles, all of them or only the ones further away than the distance below.").defaultEnabled(false));
	public static final IntSetting HIDE_PARTICLES_DISTANCE = Settings.register(
		new IntSetting("render.hide_particles.distance", Category.RENDER, "Only beyond", 0, 0, 64)
			.format(v -> v == 0 ? "all" : v + " blocks").parent(HIDE_PARTICLES));
	public static final Feature HIDE_ARMOR = Features.register(new Feature("render.hide_armor", Category.RENDER, "Hide other players' armor")
		.description("Other players are drawn without armor pieces.").defaultEnabled(false));
	public static final Feature HIDE_ORBS = Features.register(new Feature("render.hide_orbs", Category.RENDER, "Hide XP orbs")
		.description("Experience orbs are not drawn.").defaultEnabled(false));
	public static final Feature HIDE_PLAYERS = Features.register(new Feature("render.hide_players", Category.RENDER, "Hide other players")
		.description("Real players are not drawn; NPCs stay visible.").defaultEnabled(false));

	public static final Feature BLOCK_OVERLAY = Features.register(new Feature("render.block_overlay", Category.RENDER, "Block overlay")
		.description("Tints and outlines the block you look at.").defaultEnabled(false));
	public static final ColorSetting BLOCK_FILL = Settings.register(
		new ColorSetting("render.block_overlay.fill", Category.RENDER, "Fill color", 0x40A78BFA).withAlpha().parent(BLOCK_OVERLAY));
	public static final ColorSetting BLOCK_LINE = Settings.register(
		new ColorSetting("render.block_overlay.line", Category.RENDER, "Outline color", 0xFFA78BFA).withAlpha().parent(BLOCK_OVERLAY));

	public static final Feature ITEM_GLOW = Features.register(new Feature("render.item_glow", Category.RENDER, "Glowing dropped items")
		.description("Dropped items glow in their rarity color.").defaultEnabled(false));

	public static final Feature NAMETAGS = Features.register(new Feature("render.nametags", Category.RENDER, "Player nametag tweaks")
		.description("Client-side display names for players and optional hiding of other players' nametags.").defaultEnabled(false));
	public static final StringListSetting ALIASES = Settings.register(
		new StringListSetting("render.nametags.aliases", Category.RENDER, "Display names", List.of())
			.placeholder("PlayerName=Shown name").parent(NAMETAGS));
	public static final BoolSetting HIDE_NAMETAGS = Settings.register(
		new BoolSetting("render.nametags.hide", Category.RENDER, "Hide other players' nametags", false).parent(NAMETAGS));

	public static final Feature ITEM_CUSTOM = Features.register(new Feature("render.item_custom", Category.RENDER, "Item customization")
		.description("Client-side name, dye color, glint and armor trim for your own items. Use /kumoe customize while holding the item.")
		.defaultEnabled(false));

	@Override
	public void init() {
		RenderHide.init();
		BlockOverlay.init();
		ItemGlow.init();
		Nametags.init();
		ItemCustomizer.init();
	}
}
