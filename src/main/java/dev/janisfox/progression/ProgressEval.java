package dev.janisfox.progression;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.ToDoubleFunction;

import dev.janisfox.progression.ProgressionData.Goal;
import dev.janisfox.progression.ProgressionData.Path;
import dev.janisfox.progression.ProgressionData.Stage;

/** Checks a {@link Path} against a {@link PlayerState}. No Minecraft classes. */
public final class ProgressEval {
	public enum Status {
		/** Reached. */
		DONE,
		/** Not reached, but a later stage's goal for the same slot is (e.g. a better weapon). Counts as done. */
		OUTGROWN,
		/** Ticked off by the player. Counts as done. */
		TICKED,
		/** Part of it (some set pieces, a lower pet rarity). */
		PARTIAL,
		MISSING,
		/** No data for it (no API key, menu never opened). */
		UNKNOWN;

		public boolean done() {
			return this == DONE || this == OUTGROWN || this == TICKED;
		}
	}

	/**
	 * @param have     current value (stat value, owned pieces, pet level), NaN if unknown
	 * @param progress 0..1
	 * @param detail   short state text, e.g. {@code 18 / 20}, {@code 2 / 4 owned}, {@code in Wardrobe}
	 * @param missing  item ids still missing ({@link ProgressionData.GoalType#ITEMS} only)
	 */
	public record GoalResult(Goal goal, Status status, double have, float progress, String detail, List<String> missing) {}

	public record StageResult(Stage stage, List<GoalResult> goals, int done) {
		public int total() { return goals.size(); }
		public boolean complete() { return done >= goals.size(); }
	}

	/**
	 * @param current the stage to work on: the first with a goal that is known to be missing (unknown goals, e.g. levels
	 *                without any level data, do not hold it back); else the first incomplete one; else the last
	 */
	public record PathResult(Path path, List<StageResult> stages, int current, int done, int total) {}

	private ProgressEval() {}

	public static PathResult evaluate(Path path, PlayerState state, Set<String> ticked) {
		List<List<GoalResult>> raw = new ArrayList<>();
		for (Stage s : path.stages()) {
			List<GoalResult> list = new ArrayList<>();
			for (Goal g : s.goals()) list.add(check(g, state, ticked));
			raw.add(list);
		}
		// outgrown: a later stage already has a done (or ticked) goal for the same slot
		Map<String, Integer> lastDoneStage = new HashMap<>();
		for (int si = 0; si < raw.size(); si++) {
			for (GoalResult r : raw.get(si)) {
				String slot = r.goal().slot();
				if (!slot.isEmpty() && (r.status() == Status.DONE || r.status() == Status.TICKED)) lastDoneStage.put(slot, si);
			}
		}
		List<StageResult> stages = new ArrayList<>();
		int done = 0, total = 0, current = -1, firstIncomplete = -1;
		for (int si = 0; si < raw.size(); si++) {
			List<GoalResult> list = raw.get(si);
			int stageDone = 0;
			for (int gi = 0; gi < list.size(); gi++) {
				GoalResult r = list.get(gi);
				String slot = r.goal().slot();
				if (!r.status().done() && !slot.isEmpty() && lastDoneStage.getOrDefault(slot, -1) > si) {
					r = new GoalResult(r.goal(), Status.OUTGROWN, r.have(), 1, "replaced by a later upgrade", r.missing());
					list.set(gi, r);
				}
				if (r.status().done()) stageDone++;
			}
			StageResult sr = new StageResult(path.stages().get(si), List.copyOf(list), stageDone);
			stages.add(sr);
			done += stageDone;
			total += list.size();
			if (firstIncomplete < 0 && !sr.complete()) firstIncomplete = si;
			if (current < 0 && sr.goals().stream().anyMatch(r -> r.status() == Status.MISSING || r.status() == Status.PARTIAL)) current = si;
		}
		if (current < 0) current = firstIncomplete >= 0 ? firstIncomplete : stages.size() - 1;
		return new PathResult(path, List.copyOf(stages), current, done, total);
	}

	/**
	 * Coins to finish an unfinished gear or pet goal: the cheapest missing items it still needs. NaN if a needed price
	 * is unknown, 0 for done goals and goals that are not bought.
	 *
	 * @param price coins for an item id (pets: {@code TYPE;tier}), NaN if unknown
	 */
	public static double cost(GoalResult r, ToDoubleFunction<String> price) {
		if (r.status().done()) return 0;
		Goal g = r.goal();
		if (g.type() == ProgressionData.GoalType.PET) return price.applyAsDouble(g.items().getFirst() + ";" + g.tier());
		if (g.type() != ProgressionData.GoalType.ITEMS) return 0;
		int need = g.count() - (g.items().size() - r.missing().size());
		if (need <= 0) return 0;
		List<Double> prices = new ArrayList<>();
		for (String id : r.missing()) {
			double p = price.applyAsDouble(id);
			if (!Double.isNaN(p)) prices.add(p);
		}
		if (prices.size() < need) return Double.NaN;
		prices.sort(Double::compare);
		double sum = 0;
		for (int i = 0; i < need; i++) sum += prices.get(i);
		return sum;
	}

	/**
	 * The goal to suggest next in {@code stage}: of the unfinished goals with known state, the one closest to done;
	 * ties go to the cheaper one. Null if nothing is left (or everything left is unknown).
	 */
	public static GoalResult next(StageResult stage, ToDoubleFunction<GoalResult> cost) {
		GoalResult best = null;
		double bestCost = 0;
		for (GoalResult r : stage.goals()) {
			if (r.status().done() || r.status() == Status.UNKNOWN) continue;
			double c = cost.applyAsDouble(r);
			if (Double.isNaN(c)) c = Double.MAX_VALUE;
			if (best == null || r.progress() > best.progress() || r.progress() == best.progress() && c < bestCost) {
				best = r;
				bestCost = c;
			}
		}
		return best;
	}

	static GoalResult check(Goal g, PlayerState state, Set<String> ticked) {
		if (ticked.contains(g.key())) return new GoalResult(g, Status.TICKED, Double.NaN, 1, "ticked off", List.of());
		return switch (g.type()) {
			case STAT -> {
				Double v = state.stats.get(g.stat());
				if (v == null) yield new GoalResult(g, Status.UNKNOWN, Double.NaN, 0, "no data", List.of());
				float p = g.min() <= 0 ? 1 : (float) Math.min(1, v / g.min());
				String detail = number(Math.floor(v)) + " / " + number(g.min());
				yield new GoalResult(g, v >= g.min() ? Status.DONE : Status.MISSING, v, p, detail, List.of());
			}
			case ITEMS -> {
				List<String> missing = new ArrayList<>();
				String firstWhere = null;
				for (String id : g.items()) {
					if (state.owns(id)) {
						if (firstWhere == null) firstWhere = state.where(id);
					} else missing.add(id);
				}
				int owned = g.items().size() - missing.size();
				float p = Math.min(1, owned / (float) g.count());
				if (owned >= g.count()) {
					yield new GoalResult(g, Status.DONE, owned, 1, firstWhere == null ? "owned" : "in " + firstWhere, List.copyOf(missing));
				}
				String detail = g.count() > 1 ? owned + " / " + g.count() + " owned" : "not owned";
				yield new GoalResult(g, owned > 0 ? Status.PARTIAL : Status.MISSING, owned, p, detail, List.copyOf(missing));
			}
			case PET -> {
				String type = g.items().getFirst();
				PlayerState.Pet best = null;
				for (PlayerState.Pet pet : state.pets) {
					if (!pet.type().equalsIgnoreCase(type)) continue;
					if (best == null || pet.tier() > best.tier() || pet.tier() == best.tier() && pet.level() > best.level()) best = pet;
				}
				if (best == null) yield new GoalResult(g, Status.MISSING, 0, 0, "not owned", List.of());
				String tierName = ProgressionData.pretty(ProgressionData.PET_TIERS.get(Math.clamp(best.tier(), 0, 5)));
				String detail = tierName + ", level " + best.level();
				if (best.tier() >= g.tier() && best.level() >= g.min()) yield new GoalResult(g, Status.DONE, best.level(), 1, detail, List.of());
				yield new GoalResult(g, Status.PARTIAL, best.level(), 0.5f, "have " + detail, List.of());
			}
			case MANUAL -> new GoalResult(g, Status.MISSING, Double.NaN, 0, "right-click when done", List.of());
		};
	}

	static String number(double v) {
		if (v == Math.rint(v)) return String.format(Locale.ROOT, "%,d", (long) v);
		return String.format(Locale.ROOT, "%,.1f", v);
	}
}
