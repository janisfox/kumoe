package dev.janisfox.config;

/**
 * Implemented by enums that want a nicer label than {@code toString()} in an {@link EnumSetting}.
 *
 * <pre>{@code
 * enum Mode implements Named {
 *     HIDE("Hide"), COMPACT("Compact");
 *     private final String label;
 *     Mode(String label) { this.label = label; }
 *     public String displayName() { return label; }
 * }
 * }</pre>
 */
public interface Named {
	String displayName();
}
