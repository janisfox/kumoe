package dev.janisfox.fishing;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import dev.janisfox.ui.Box;
import dev.janisfox.ui.Panel;
import dev.janisfox.ui.Theme;
import dev.janisfox.ui.UIComponent;
import dev.janisfox.ui.UIScreen;
import dev.janisfox.ui.widget.Button;
import dev.janisfox.ui.widget.Label;
import dev.janisfox.ui.widget.Spacer;
import net.minecraft.network.chat.Component;

/** {@code /kumoe trophy}: every trophy fish with its caught count per tier; missing tiers are muted. */
public final class TrophyScreen extends UIScreen {
	private static final int NAME_W = 118, TIER_W = 40;

	public TrophyScreen() {
		super("Trophy Fish");
	}

	@Override
	protected UIComponent<?> build() {
		Map<String, int[]> counts = TrophyFish.counts();
		List<String> names = new ArrayList<>(TrophyFish.KNOWN);
		for (String n : counts.keySet()) if (!names.contains(n)) names.add(n);

		Box header = Box.row().gap(2).add(new Label("Fish").width(NAME_W).color(() -> Theme.current.textMuted()));
		for (int i = 0; i < 4; i++) {
			String tier = TrophyFish.TIERS[i];
			String shown = tier.charAt(0) + tier.substring(1).toLowerCase();
			header.add(new Label(Component.literal(TrophyFish.TIER_COLORS[i] + shown)).width(TIER_W));
		}

		Box rows = Box.column().gap(2).size(NAME_W + TIER_W * 4 + 14, 190).scrollable();
		int caught = 0;
		for (String name : names) {
			int[] c = counts.get(name);
			boolean any = c != null && (c[0] + c[1] + c[2] + c[3]) > 0;
			if (any) caught++;
			Label nameLabel = new Label(name).width(NAME_W);
			if (!any) nameLabel.color(() -> Theme.current.textMuted());
			Box row = Box.row().gap(2).add(nameLabel);
			for (int i = 0; i < 4; i++) {
				int n = c == null ? 0 : c[i];
				Label cell = n > 0
					? new Label(Component.literal(TrophyFish.TIER_COLORS[i] + n)).width(TIER_W)
					: new Label("-").width(TIER_W).color(() -> Theme.current.textDisabled());
				row.add(cell);
			}
			rows.add(row);
		}

		return new Panel("Trophy Fish").width(NAME_W + TIER_W * 4 + 36).add(
			new Label("Caught " + caught + " of " + names.size() + " fish").color(() -> Theme.current.textMuted()).fill(),
			header.fill(),
			Spacer.divider(),
			rows.fill(),
			Spacer.divider(),
			new Button("Done", b -> onClose()).accent().fill()
		);
	}
}
