package dev.janisfox.ui;

/**
 * Color palette used by every built-in widget. Swap {@link #current} to restyle the whole UI.
 */
public record Theme(
	int background,
	int panel,
	int panelHeader,
	int border,
	int widget,
	int widgetHover,
	int widgetDisabled,
	int accent,
	int text,
	int textMuted,
	int textDisabled,
	int success,
	int danger
) {
	/**
	 * nyxyl design system: violet-tinted near-black neutrals with a single violet accent.
	 * Success/danger stay soft so the accent remains the only strong hue.
	 */
	public static final Theme NYXYL = new Theme(
		0xA0040307, // pit
		0xE8100E16, // surface
		0xF018151F, // raised
		0xFF3A3448, // line-bright
		0xFF18151F, // raised
		0xFF241F30,
		0xFF100E16,
		0xFFA78BFA, // accent
		0xFFECEAF2, // bone
		0xFF8D879B, // ash
		0xFF4F4A5C,
		0xFF8FD6A8,
		0xFFF28BA8
	);

	public static final Theme DARK = new Theme(
		0xA0000000,
		0xE01A1B26,
		0xF0232533,
		0xFF3B3F55,
		0xFF2A2D3E,
		0xFF363A50,
		0xFF1F212C,
		0xFF7AA2F7,
		0xFFE6E8F0,
		0xFF9AA0B8,
		0xFF5C6077,
		0xFF9ECE6A,
		0xFFF7768E
	);

	/** Gold-on-dark palette that fits SkyBlock's colors. */
	public static final Theme SKYBLOCK = new Theme(
		0xA0000000,
		0xE0141019,
		0xF0201828,
		0xFF4A3A60,
		0xFF261E30,
		0xFF33283F,
		0xFF1A1520,
		0xFFFFAA00,
		0xFFF0F0F0,
		0xFFAAAAAA,
		0xFF555555,
		0xFF55FF55,
		0xFFFF5555
	);

	/** Nyxyl neutrals with a cool blue accent. */
	public static final Theme MIDNIGHT = NYXYL.withAccent(0xFF8AB4F8);
	/** Nyxyl neutrals with a warm amber accent. */
	public static final Theme EMBER = NYXYL.withAccent(0xFFF0A070);
	/** Nyxyl neutrals with a soft green accent. */
	public static final Theme MOSS = NYXYL.withAccent(0xFF86C9A0);
	/** Nyxyl neutrals with an orchid accent. */
	public static final Theme ORCHID = NYXYL.withAccent(0xFFE8A0D0);

	/** Dark overlay used to dim a slot or area (argb). */
	public int dim() { return 0xB0000000; }

	/** Warning amber (argb) for highlights that are neither success nor danger. */
	public int warning() { return 0xFFFACC15; }

	/** Pale frost tint (rgb, no alpha) for cold vignettes. */
	public int frost() { return 0xBFE3FF; }

	/** Wither door fill on the dungeon map: near-black. */
	public int doorWither() { return 0xFF111015; }

	/** Dungeon map room tints, muted so the accent stays the strongest hue. */
	public int roomUnexplored() { return 0xFF2A2634; }
	public int roomEntrance() { return success; }
	public int roomNormal() { return 0xFF7A6652; }
	public int roomPuzzle() { return accent; }
	public int roomTrap() { return 0xFFC48A4A; }
	public int roomFairy() { return 0xFFC47FA8; }
	public int roomMiniboss() { return 0xFFC4B04A; }
	public int roomBlood() { return danger; }

	/** Theme of menus and screens (always at full opacity). */
	public static Theme current = NYXYL;
	/** Same palette as {@link #current}, for surfaces that apply their own opacity. */
	public static Theme base = NYXYL;
	/** {@link #current} with the General HUD background / border opacity, used by HUD overlays only. */
	public static Theme hud = NYXYL;

	/**
	 * Makes {@link #current} the {@link #hud HUD theme} while overlays are drawn, so every widget picks up the HUD
	 * opacity without menus being affected. Returns the previous theme for {@link #endHud}.
	 */
	public static Theme beginHud() {
		Theme prev = current;
		current = hud;
		return prev;
	}

	public static void endHud(Theme previous) {
		current = previous;
	}

	/**
	 * Same palette with the alpha of the backgrounds ({@code background}, {@code panel}, {@code panelHeader}) scaled by
	 * {@code fill} and of {@code border} scaled by {@code stroke}, both 0..1.
	 */
	public Theme withOpacity(float fill, float stroke) {
		if (fill >= 1f && stroke >= 1f) return this;
		return new Theme(scaleAlpha(background, fill), scaleAlpha(panel, fill), scaleAlpha(panelHeader, fill),
			scaleAlpha(border, stroke), widget, widgetHover, widgetDisabled, accent, text, textMuted, textDisabled, success, danger);
	}

	private static int scaleAlpha(int argb, float factor) {
		return Colors.withAlpha(argb, Math.round((argb >>> 24) * Math.clamp(factor, 0f, 1f)));
	}

	/** Same palette with a different accent color (alpha is forced opaque). */
	public Theme withAccent(int argb) {
		return new Theme(background, panel, panelHeader, border, widget, widgetHover, widgetDisabled,
			argb | 0xFF000000, text, textMuted, textDisabled, success, danger);
	}
}
