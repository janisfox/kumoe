package dev.janisfox.rift;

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
 * Entry point of the The Rift (W25) workstream: Rift timer, motes, enigma souls, blood effigies, area highlights,
 * vermin tracker, Crux and Living Metal progress. Display, highlight and warn only.
 */
public final class RiftModule implements Module {
	public static final Feature TIMER = Features.register(new Feature("rift.timer", Category.RIFT, "Rift timer")
		.description("Time left in the Rift with warnings when it runs low."));
	public static final IntSetting TIMER_WARN = Settings.register(
		new IntSetting("rift.timer.warn", Category.RIFT, "Warn at (seconds left)", 60, 0, 600).step(10).parent(TIMER)
			.description("Shows a title when this little time is left. 0 turns the warning off."));

	public static final Feature MOTES_PRICE = Features.register(new Feature("rift.motes_price", Category.RIFT, "Motes sell value")
		.description("Adds the stack total to the motes sell price in item tooltips."));
	public static final Feature MOTES_SESSION = Features.register(new Feature("rift.motes_session", Category.RIFT, "Motes per session")
		.description("Motes gained this session and per hour."));
	public static final Feature MOTES_ORBS = Features.register(new Feature("rift.motes_orbs", Category.RIFT, "Motes orb highlight")
		.description("Marks motes orbs, found from their particle trail, so they are easy to spot."));
	public static final ColorSetting ORB_COLOR = Settings.register(
		new ColorSetting("rift.motes_orbs.color", Category.RIFT, "Orb color", 0xFFE879F9).parent(MOTES_ORBS));

	public static final Feature ENIGMA = Features.register(new Feature("rift.enigma", Category.RIFT, "Enigma soul waypoints")
		.description("Waypoints at the enigma souls you have not found yet (positions from the item repo)."));
	public static final ColorSetting ENIGMA_COLOR = Settings.register(
		new ColorSetting("rift.enigma.color", Category.RIFT, "Soul color", 0xFFA78BFA).parent(ENIGMA));
	public static final Feature EFFIGIES = Features.register(new Feature("rift.effigies", Category.RIFT, "Blood effigies")
		.description("Marks effigies that are ready to break and shows when the others respawn."));

	public static final Feature LARVA = Features.register(new Feature("rift.larva", Category.RIFT, "Larva and Odonata highlight")
		.description("Outlines larvae while holding a larva hook and odonatas while holding an empty odonata bottle."));
	public static final ColorSetting LARVA_COLOR = Settings.register(
		new ColorSetting("rift.larva.color", Category.RIFT, "Highlight color", 0xFF55FF55).parent(LARVA));
	public static final Feature BERBERIS = Features.register(new Feature("rift.berberis", Category.RIFT, "Wilted Berberis highlight")
		.description("Marks wilted berberis (dead bushes) near you in the Dreadfarm."));
	public static final Feature MOBS = Features.register(new Feature("rift.mobs", Category.RIFT, "Rift mob highlight")
		.description("Outlines the listed mobs while in the Rift.").defaultEnabled(false));
	public static final StringListSetting MOB_NAMES = Settings.register(
		new StringListSetting("rift.mobs.names", Category.RIFT, "Mobs to highlight", List.of("Volt", "Shy", "Shadow"))
			.placeholder("mob name...").parent(MOBS));
	public static final ColorSetting MOB_COLOR = Settings.register(
		new ColorSetting("rift.mobs.color", Category.RIFT, "Mob color", 0xFFFF5555).parent(MOBS));

	public static final Feature VERMIN = Features.register(new Feature("rift.vermin", Category.RIFT, "Vermin tracker")
		.description("Counts the vermin you vacuum in the Rift."));
	public static final Feature CRUX = Features.register(new Feature("rift.crux", Category.RIFT, "Crux talisman progress")
		.description("Kill progress of your Crux talisman, read from its tooltip."));
	public static final Feature LIVING_METAL = Features.register(new Feature("rift.living_metal", Category.RIFT, "Living Metal suit progress")
		.description("Evolution progress of the Living Metal pieces you wear."));
	public static final BoolSetting SHOW_ALWAYS = Settings.register(
		new BoolSetting("rift.progress.everywhere", Category.RIFT, "Progress HUDs outside the Rift", false)
			.description("Show the Crux and Living Metal HUDs on every island."));

	@Override
	public void init() {
		RiftTimer.init();
		Motes.init();
		EnigmaSouls.init();
		Effigies.init();
		AreaHelpers.init();
		RiftTrackers.init();
	}
}
