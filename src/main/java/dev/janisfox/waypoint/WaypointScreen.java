package dev.janisfox.waypoint;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import dev.janisfox.KumoeClient;
import dev.janisfox.ui.Box;
import dev.janisfox.ui.Draw;
import dev.janisfox.ui.Panel;
import dev.janisfox.ui.Sounds;
import dev.janisfox.ui.Theme;
import dev.janisfox.ui.UIComponent;
import dev.janisfox.ui.UIContainer;
import dev.janisfox.ui.UIScreen;
import dev.janisfox.ui.widget.Button;
import dev.janisfox.ui.widget.ColorPicker;
import dev.janisfox.ui.widget.Label;
import dev.janisfox.ui.widget.Spacer;
import dev.janisfox.ui.widget.TextField;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;

/**
 * Waypoint manager: pick an island, then rename, recolor, hide, pin or delete its waypoints, add one at your position,
 * and import / export through the clipboard. Opened with {@code /kumoe wp} or from the settings.
 */
public class WaypointScreen extends UIScreen {
	private final Screen parent;
	private String key;
	private boolean confirmClear;
	private final Set<Waypoint> colorOpen = new HashSet<>();

	public WaypointScreen(Screen parent) {
		super(Component.literal("Kumoe Waypoints"), parent);
		this.parent = parent;
		this.key = Waypoints.currentKey();
		if (key == null) {
			List<String> keys = Waypoints.keys();
			key = keys.isEmpty() ? null : keys.getFirst();
		}
	}

	/** Opens the manager (next frame, safe from a settings button). */
	public static void open(Screen parent) {
		KumoeClient.openScreen(new WaypointScreen(parent));
	}

	@Override
	protected UIComponent<?> build() {
		int panelW = Math.clamp(width - 16, Math.min(240, width), 360);
		int panelH = Math.clamp(height - 16, Math.min(150, height), 300);
		int listH = Math.max(40, panelH - 12 - 16 - 18 - 20 - 5 - 4 * 4);

		Box list = Box.column().gap(3).height(listH).scrollable();
		List<Waypoint> waypoints = key == null ? List.of() : Waypoints.list(key);
		if (waypoints.isEmpty()) {
			list.add(new Label(key == null
				? "Join a SkyBlock island to add waypoints."
				: "No waypoints here. Use \"Add here\" or /kumoe wp add <name>.").color(() -> Theme.current.textMuted()).wrap(panelW - 40));
		}
		for (Waypoint w : List.copyOf(waypoints)) list.add(row(w, panelW).fill());

		Box footer = Box.row().gap(4).add(
			new Button("Add here", b -> addHere()).accent().height(18).fill(),
			new Button("Import", b -> {
				WaypointActions.importFromClipboard(key);
				init();
			}).height(18).fill(),
			new Button("Export", b -> WaypointActions.exportToClipboard(key)).height(18).fill(),
			new Button("", b -> clear()).text(() -> Component.literal(confirmClear ? "Sure?" : "Clear")).height(18).fill(),
			new Button("Done", b -> onClose()).height(18).fill());

		return new Panel("Waypoints").size(panelW, panelH).add(
			selector(),
			Spacer.divider(),
			list.fill(),
			footer.fill());
	}

	// ---------------------------------------------------------------- pieces

	private UIComponent<?> selector() {
		List<String> keys = Waypoints.keys();
		String current = Waypoints.currentKey();
		Label name = new Label(() -> Component.literal(key == null ? "No island" : Waypoints.displayName(key)
			+ (key != null && key.equals(current) ? " (here)" : ""))).color(() -> Theme.current.accent());
		Box row = Box.row().gap(4).add(
			new Button("<", b -> cycle(keys, -1)).width(18).height(18),
			name,
			new Button(">", b -> cycle(keys, 1)).width(18).height(18));
		return row;
	}

	private void cycle(List<String> keys, int dir) {
		if (keys.isEmpty()) return;
		int i = key == null ? -1 : keys.indexOf(key);
		key = keys.get(Math.floorMod(i + dir, keys.size()));
		colorOpen.clear();
		confirmClear = false;
		init();
	}

	private UIComponent<?> row(Waypoint w, int panelW) {
		boolean here = key != null && key.equals(Waypoints.currentKey());
		TextField name = new TextField().maxLength(40).onChange(s -> {
			w.name = s;
			w.invalidate();
			Waypoints.changed();
		}).width(Math.max(60, panelW - 200));
		name.setText(w.name);

		Label info = Label.of(() -> {
			String s = w.x + " " + w.y + " " + w.z;
			Minecraft mc = Minecraft.getInstance();
			if (here && mc.player != null) s += "  " + (int) Math.round(mc.player.position().distanceTo(new Vec3(w.x + 0.5, w.y + 0.5, w.z + 0.5))) + "m";
			if (w.expiresAt != 0) s += "  " + Math.max(0, (w.expiresAt - System.currentTimeMillis()) / 1000) + "s";
			return s;
		}).color(() -> Theme.current.textMuted());

		Box top = Box.row().gap(4).add(
			new Chip(w),
			name.fill(),
			new Button("", b -> {
				w.visible = !w.visible;
				Waypoints.changed();
			}).text(() -> Component.literal(w.visible ? "Hide" : "Show")).width(34).height(18));
		if (w.lobby || w.expiresAt != 0) {
			top.add(new Button("", b -> {
				w.pinned = !w.pinned;
				if (w.pinned) w.expiresAt = 0; // pinning a shared waypoint keeps it
				Waypoints.changed();
			}).text(() -> Component.literal(w.pinned ? "Pinned" : "Pin")).width(38).height(18).tooltip("Keep this waypoint when the lobby changes or the timer ends."));
		}
		top.add(new Button("X", b -> {
			Waypoints.remove(key, w);
			colorOpen.remove(w);
			init();
		}).width(18).height(18));

		Box block = Box.column().gap(2).add(top.fill(), info);
		if (colorOpen.contains(w)) {
			block.add(new ColorPicker(w.color, false, argb -> {
				w.color = argb | 0xFF000000;
				Waypoints.changed();
			}).fill());
		}
		return block;
	}

	private void addHere() {
		String current = Waypoints.currentKey();
		if (current == null) {
			WaypointActions.add(null, "", 0, 0, 0); // prints the "join an island" hint
			return;
		}
		WaypointActions.addHere("");
		key = current;
		init();
	}

	private void clear() {
		if (key == null) return;
		if (!confirmClear) {
			confirmClear = true;
			return;
		}
		confirmClear = false;
		Waypoints.clear(key);
		colorOpen.clear();
		init();
	}

	// ---------------------------------------------------------------- lifecycle

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (event.isEscape() && getFocus() == null) {
			onClose();
			return true;
		}
		return super.keyPressed(event);
	}

	@Override
	public void onClose() {
		Waypoints.changed();
		Minecraft.getInstance().gui.setScreen(parent);
	}

	/** Color swatch of a waypoint; click to show or hide its picker. */
	private final class Chip extends UIComponent<Chip> {
		private final Waypoint w;

		Chip(Waypoint w) {
			this.w = w;
			this.width = 16;
			this.height = 16;
			tooltip("Change color");
		}

		@Override
		protected boolean onClick(double mx, double my, int button) {
			if (button != 0) return false;
			Sounds.click();
			if (!colorOpen.remove(w)) colorOpen.add(w);
			init();
			return true;
		}

		@Override
		protected void draw(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
			Draw.box(g, x, y, width, height, w.color | 0xFF000000, hovered ? theme().accent() : theme().border());
		}
	}
}
