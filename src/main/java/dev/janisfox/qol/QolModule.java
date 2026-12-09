package dev.janisfox.qol;

import dev.janisfox.chatqol.ChatFilters;
import dev.janisfox.module.Module;

/**
 * Entry point of the Quality of life and chat (W3) workstream:
 * <ul>
 * <li>{@link ItemLocks}: item protection (lock key, drop / sell blocking, lock icon)</li>
 * <li>{@link ItemSearch}: highlight search field on container screens</li>
 * <li>{@link WikiLookup}: wiki key</li>
 * <li>{@link Reminders}: reminders API, {@code /kumoe remind}, cake reminder</li>
 * <li>{@link TooltipTweaks}: scaled / scrollable tooltips</li>
 * <li>{@code chatqol}: chat filters, repeat compacting ({@code ChatCompactor}), copy on click ({@code ChatCopy})</li>
 * </ul>
 * Features of the chat classes register themselves when the classes load, which {@link #init()} forces.
 */
public final class QolModule implements Module {
	@Override
	public void init() {
		ItemLocks.init();
		ItemSearch.init();
		WikiLookup.init();
		Reminders.init();
		Warnings.init();
		RemindCommand.register();
		TooltipTweaks.init();
		ChatFilters.init();
		// Load the other chat classes so their features show up in the settings.
		dev.janisfox.chatqol.ChatCompactor.COMPACT_ALL.id();
		dev.janisfox.chatqol.ChatCopy.COPY.id();
	}
}
