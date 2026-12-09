package dev.janisfox.polish;

import dev.janisfox.Kumoe;
import dev.janisfox.compat.Compat;
import dev.janisfox.ui.Box;
import dev.janisfox.ui.OfflineBanner;
import dev.janisfox.ui.Panel;
import dev.janisfox.ui.Theme;
import dev.janisfox.ui.UIComponent;
import dev.janisfox.ui.UIScreen;
import dev.janisfox.ui.widget.Button;
import dev.janisfox.ui.widget.Label;
import dev.janisfox.ui.widget.Spacer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * Two-step bug report: (1) copy the report data (versions, config, recent log lines; personal data scrubbed) to the
 * clipboard, (2) open a new GitHub issue to paste it into. Opened from the settings screen or {@code /kumoe bugreport}.
 */
public class BugReportScreen extends UIScreen {
	private boolean copied;

	public BugReportScreen(Screen parent) {
		super(Component.literal("Report a bug"), parent);
	}

	@Override
	protected UIComponent<?> build() {
		int panelW = Math.clamp(width - 16, Math.min(220, width), 320);
		int wrap = panelW - 16;
		Panel panel = new Panel("Report a bug").padding(8).width(panelW);

		panel.add(new Label("§7Found something broken? Two steps, then describe what happened.").wrap(wrap).fill());

		String offline = OfflineBanner.text();
		if (offline != null) panel.add(new Label("⚠ " + offline).color(() -> Theme.current.warning()).wrap(wrap).fill());

		panel.add(Spacer.divider().fill());
		panel.add(step("1", "Copy report data"));
		panel.add(new Label("§7Kumoe and Minecraft versions, your Kumoe config and recent Kumoe log lines. "
			+ "Your name, UUIDs, IPs and API key are removed.").wrap(wrap).fill());
		panel.add(new Button(copied ? "✔ Copied to clipboard" : "Copy report data", b -> copy()).accent().fill());

		panel.add(Spacer.divider().fill());
		panel.add(step("2", "Open a GitHub issue"));
		panel.add(new Label("§7Opens the bug form on github.com/" + BugReport.REPO + ". Paste the data into the "
			+ "\"Report data\" field and say what you did and what went wrong.").wrap(wrap).fill());
		Button open = new Button("Open GitHub issue  ›", b -> Compat.confirmLink(this, BugReport.issueUrl(), true)).fill();
		if (!copied) open.tooltip("Copy the report data first, so you can paste it into the issue.");
		panel.add(open);

		panel.add(Spacer.divider().fill());
		panel.add(Box.row().gap(4).add(new Button("Close", b -> onClose()).fill()).fill());
		return panel;
	}

	private static UIComponent<?> step(String number, String title) {
		return new Label(Component.literal(number + "  ").withColor(Theme.current.accent())
			.append(Component.literal(title).withColor(Theme.current.text()))).fill();
	}

	private void copy() {
		String report;
		try {
			report = BugReport.collect();
		} catch (RuntimeException e) {
			Kumoe.LOGGER.warn("Building the bug report failed", e);
			report = "Kumoe " + BugReport.versionLine() + "\n(building the full report failed: " + e + ")";
		}
		Minecraft.getInstance().keyboardHandler.setClipboard(report);
		copied = true;
		if (Minecraft.getInstance().gui.screen() == this) {
			setFocus(null);
			root = build();
		}
	}
}
