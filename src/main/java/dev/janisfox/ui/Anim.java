package dev.janisfox.ui;

/**
 * A float that eases towards a target based on real time, independent of frame rate.
 * Call {@link #get()} every frame.
 */
public final class Anim {
	private float value;
	private float target;
	private final float speed;
	private long last = System.nanoTime();

	/** @param speed roughly "how many times per second the remaining distance shrinks by e"; 10–20 feels snappy. */
	public Anim(float initial, float speed) {
		this.value = initial;
		this.target = initial;
		this.speed = speed;
	}

	public Anim(float initial) {
		this(initial, 14f);
	}

	public Anim target(float target) {
		this.target = target;
		return this;
	}

	public Anim snap(float v) {
		this.value = v;
		this.target = v;
		return this;
	}

	public float get() {
		long now = System.nanoTime();
		float dt = Math.min((now - last) / 1_000_000_000f, 0.1f);
		last = now;
		value += (target - value) * (1f - (float) Math.exp(-speed * dt));
		if (Math.abs(target - value) < 0.001f) value = target;
		return value;
	}
}
