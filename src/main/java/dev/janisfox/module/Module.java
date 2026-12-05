package dev.janisfox.module;

/**
 * Entry point of a roadmap workstream. Implementations are listed in {@link Modules}; {@link #init()} is called once
 * from {@code KumoeClient}, after the config, {@code SkyBlock}, {@code ChatHooks} and {@code HudManager} are ready.
 *
 * <p>Register everything the module owns from {@code init()} (or from {@code static final} fields of classes it
 * touches): {@code Features.register}, {@code Settings.register}, {@code HudManager.register}, event callbacks,
 * {@code KumoeCommands.sub}, {@code ContainerHooks.*}, {@code ChatHooks.*}.
 *
 * <pre>{@code
 * public final class MiningModule implements Module {
 *     public static final Feature COMMISSIONS = Features.register(
 *         new Feature("mining.commissions", Category.MINING, "Commission tracker"));
 *
 *     @Override
 *     public void init() {
 *         HudManager.register(...);
 *         KumoeCommands.sub(() -> ClientCommands.literal("mining").executes(...));
 *     }
 * }
 * }</pre>
 *
 * An exception thrown from {@code init()} is logged and does not stop the other modules.
 */
public interface Module {
	void init();
}
