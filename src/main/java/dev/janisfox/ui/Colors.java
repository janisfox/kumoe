package dev.janisfox.ui;

/** Small helpers for packed ARGB colors (0xAARRGGBB). */
public final class Colors {
	private Colors() {}

	public static int argb(int a, int r, int g, int b) {
		return (a & 0xFF) << 24 | (r & 0xFF) << 16 | (g & 0xFF) << 8 | (b & 0xFF);
	}

	public static int alpha(int c) { return c >>> 24; }
	public static int red(int c) { return c >> 16 & 0xFF; }
	public static int green(int c) { return c >> 8 & 0xFF; }
	public static int blue(int c) { return c & 0xFF; }

	public static int withAlpha(int c, int a) {
		return (a & 0xFF) << 24 | (c & 0xFFFFFF);
	}

	/** Linear interpolation between two colors, channel by channel. */
	public static int lerp(int from, int to, float t) {
		t = Math.clamp(t, 0f, 1f);
		return argb(
			Math.round(alpha(from) + (alpha(to) - alpha(from)) * t),
			Math.round(red(from) + (red(to) - red(from)) * t),
			Math.round(green(from) + (green(to) - green(from)) * t),
			Math.round(blue(from) + (blue(to) - blue(from)) * t));
	}

	/** Multiplies RGB by {@code factor} (&lt;1 darkens, &gt;1 brightens). */
	public static int shade(int c, float factor) {
		return argb(alpha(c),
			Math.min(255, Math.round(red(c) * factor)),
			Math.min(255, Math.round(green(c) * factor)),
			Math.min(255, Math.round(blue(c) * factor)));
	}

	/** Opaque color from HSV; hue, saturation and value are all in {@code [0, 1]}. */
	public static int hsv(float h, float s, float v) {
		h = (h - (float) Math.floor(h)) * 6f;
		int sector = (int) h;
		float f = h - sector;
		float p = v * (1 - s), q = v * (1 - s * f), t = v * (1 - s * (1 - f));
		float r, g, b;
		switch (sector) {
			case 0 -> { r = v; g = t; b = p; }
			case 1 -> { r = q; g = v; b = p; }
			case 2 -> { r = p; g = v; b = t; }
			case 3 -> { r = p; g = q; b = v; }
			case 4 -> { r = t; g = p; b = v; }
			default -> { r = v; g = p; b = q; }
		}
		return argb(255, Math.round(r * 255), Math.round(g * 255), Math.round(b * 255));
	}

	/** Writes hue, saturation and value of {@code c} (each in {@code [0, 1]}) into {@code out[0..2]}. */
	public static void toHsv(int c, float[] out) {
		float r = red(c) / 255f, g = green(c) / 255f, b = blue(c) / 255f;
		float max = Math.max(r, Math.max(g, b)), min = Math.min(r, Math.min(g, b)), d = max - min;
		float h = 0;
		if (d > 0) {
			if (max == r) h = ((g - b) / d) % 6;
			else if (max == g) h = (b - r) / d + 2;
			else h = (r - g) / d + 4;
			h /= 6;
			if (h < 0) h += 1;
		}
		out[0] = h;
		out[1] = max == 0 ? 0 : d / max;
		out[2] = max;
	}
}
