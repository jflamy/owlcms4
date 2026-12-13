/*******************************************************************************
 * Copyright © 2009-present Jean-François Lamy
 *
 * Licensed under the Non-Profit Open Software License version 3.0  ("NPOSL-3.0")
 * License text at https://opensource.org/licenses/NPOSL-3.0
 *******************************************************************************/
package app.owlcms.data.athlete;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

import app.owlcms.data.group.Group;
import app.owlcms.fieldofplay.LiftOrderInfo;
import app.owlcms.fieldofplay.LiftOrderReconstruction;

/**
 * Estimates the time of lifts that have a result but no time, such as results typed on the athlete card, in a
 * session that is over. Existing times are never changed.
 *
 * <p>
 * Within a session, an attempt certainly took place between the athlete's previous and next attempts, and (with the
 * standard lifting order) after every lighter lift and before every heavier lift, since the bar only goes up. This
 * gives the worst-case window. Assuming the athletes were called in the right order, the window is further narrowed
 * by the lifts at the same weight just before and after in the reconstructed lifting order.
 */
public final class LiftTimeEstimator {

	/**
	 * @param athlete  the athlete
	 * @param liftNo   1..6
	 * @param time     the estimate, assuming the athletes lifted in the expected order
	 * @param earliest worst case: the lift took place after this time
	 * @param latest   worst case: the lift took place before this time
	 * @param basis    how the window was obtained, for the log
	 */
	public record Estimate(Athlete athlete, int liftNo, LocalDateTime time, LocalDateTime earliest,
	        LocalDateTime latest, String basis) {
	}

	private record Lift(Athlete athlete, int liftNo, int weight, LocalDateTime time) {
	}

	private record Window(Lift lift, LocalDateTime lo, LocalDateTime hi, LocalDateTime worstLo,
	        LocalDateTime worstHi, String basis) {
	}

	private static final Duration DEFAULT_GAP = Duration.ofMinutes(1);

	private LiftTimeEstimator() {
	}

	/**
	 * @param group         the session, which is over
	 * @param athletes      the athletes of the session
	 * @param genderOrder   true if each gender lifts separately
	 * @param standardOrder false for round-robin or fixed lifting orders, where the bar may go down
	 * @return the estimates for the lifts with a result and no time
	 */
	public static List<Estimate> estimate(Group group, List<Athlete> athletes, boolean genderOrder,
	        boolean standardOrder) {
		List<Estimate> estimates = new ArrayList<>();
		if (genderOrder) {
			Set<Gender> genders = new LinkedHashSet<>();
			for (Athlete a : athletes) {
				if (a.getGender() != null) {
					genders.add(a.getGender());
				}
			}
			for (Gender gender : genders) {
				List<Athlete> block = athletes.stream().filter(a -> a.getGender() == gender).toList();
				estimates.addAll(estimateBlock(group, block, gender, true, standardOrder));
				estimates.addAll(estimateBlock(group, block, gender, false, standardOrder));
			}
		} else {
			estimates.addAll(estimateBlock(group, athletes, null, true, standardOrder));
			estimates.addAll(estimateBlock(group, athletes, null, false, standardOrder));
		}
		return estimates;
	}

	private static List<Estimate> estimateBlock(Group group, List<Athlete> athletes, Gender gender, boolean snatch,
	        boolean standardOrder) {
		List<Lift> lifts = lifts(athletes, snatch);
		List<Lift> untimed = lifts.stream().filter(l -> l.time() == null).toList();
		if (untimed.isEmpty()) {
			return List.of();
		}
		List<Lift> timed = lifts.stream().filter(l -> l.time() != null).toList();
		List<Lift> ruleOrder = ruleOrder(athletes, gender, snatch, lifts);
		LocalDateTime lowerStart = lowerStart(group, athletes, snatch);
		LocalDateTime upperEnd = snatch ? group.getFirstCJTime() : null;
		Duration gap = medianGap(timed);

		// untimed lifts in rule order; any missing from the reconstruction come last
		List<Lift> ordered = new ArrayList<>(ruleOrder.stream().filter(l -> l.time() == null).toList());
		for (Lift l : untimed) {
			if (!ordered.contains(l)) {
				ordered.add(l);
			}
		}

		List<Window> windows = new ArrayList<>();
		for (Lift u : ordered) {
			windows.add(window(u, timed, ruleOrder, standardOrder, upperEnd));
		}

		List<Estimate> estimates = new ArrayList<>();
		int i = 0;
		while (i < windows.size()) {
			// lifts sharing the same window are spaced evenly, in rule order
			int j = i + 1;
			while (j < windows.size() && Objects.equals(windows.get(j).lo(), windows.get(i).lo())
			        && Objects.equals(windows.get(j).hi(), windows.get(i).hi())) {
				j++;
			}
			estimates.addAll(place(windows.subList(i, j), lowerStart, gap));
			i = j;
		}
		return estimates;
	}

	private static List<Lift> lifts(List<Athlete> athletes, boolean snatch) {
		List<Lift> lifts = new ArrayList<>();
		int first = snatch ? 1 : 4;
		for (Athlete a : athletes) {
			for (int liftNo = first; liftNo < first + 3; liftNo++) {
				Integer result = a.getActualLiftOrNull(liftNo);
				if (result != null && result != 0) {
					lifts.add(new Lift(a, liftNo, Math.abs(result), a.getLiftTime(liftNo)));
				}
			}
		}
		return lifts;
	}

	private static List<Lift> ruleOrder(List<Athlete> athletes, Gender gender, boolean snatch, List<Lift> lifts) {
		List<Lift> ordered = new ArrayList<>();
		for (LiftOrderInfo info : new LiftOrderReconstruction(athletes, gender).getPastOrder()) {
			if ((info.getAttemptNo() <= 3) != snatch) {
				continue;
			}
			for (Lift l : lifts) {
				if (l.liftNo() == info.getAttemptNo() && sameAthlete(l.athlete(), info.getAthlete())) {
					ordered.add(l);
					break;
				}
			}
		}
		return ordered;
	}

	private static Window window(Lift u, List<Lift> timed, List<Lift> ruleOrder, boolean standardOrder,
	        LocalDateTime upperEnd) {
		// the athlete's own attempts
		LocalDateTime lo = null;
		LocalDateTime hi = null;
		for (Lift l : timed) {
			if (sameAthlete(l.athlete(), u.athlete())) {
				if (l.liftNo() < u.liftNo()) {
					lo = later(lo, l.time());
				} else if (l.liftNo() > u.liftNo()) {
					hi = earlier(hi, l.time());
				}
			}
		}
		String basis = "own attempts";

		// the bar only goes up
		if (standardOrder) {
			LocalDateTime barLo = lo;
			LocalDateTime barHi = hi;
			for (Lift l : timed) {
				if (l.weight() < u.weight()) {
					barLo = later(barLo, l.time());
				} else if (l.weight() > u.weight()) {
					barHi = earlier(barHi, l.time());
				}
			}
			if (barLo != null && barHi != null && barLo.isAfter(barHi)) {
				basis = "own attempts (bar weight decreased)";
			} else {
				lo = barLo;
				hi = barHi;
				basis = "own attempts, bar weight";
			}
		}
		if (upperEnd != null && (lo == null || lo.isBefore(upperEnd))) {
			// all snatches take place before the first clean and jerk
			hi = earlier(hi, upperEnd);
		}
		LocalDateTime worstLo = lo;
		LocalDateTime worstHi = hi;

		// assuming the athletes were called in the right order
		int position = ruleOrder.indexOf(u);
		if (standardOrder && position >= 0) {
			LocalDateTime before = null;
			for (int k = position - 1; k >= 0 && before == null; k--) {
				Lift l = ruleOrder.get(k);
				if (l.weight() == u.weight() && l.time() != null) {
					before = l.time();
				}
			}
			LocalDateTime after = null;
			for (int k = position + 1; k < ruleOrder.size() && after == null; k++) {
				Lift l = ruleOrder.get(k);
				if (l.weight() == u.weight() && l.time() != null) {
					after = l.time();
				}
			}
			LocalDateTime orderLo = later(lo, before);
			LocalDateTime orderHi = earlier(hi, after);
			if (orderLo != null && orderHi != null && orderLo.isAfter(orderHi)) {
				basis = basis + " (out of order)";
			} else if (before != null || after != null) {
				lo = orderLo;
				hi = orderHi;
				basis = basis + ", lifting order";
			}
		}
		return new Window(u, lo, hi, worstLo, worstHi, basis);
	}

	private static List<Estimate> place(List<Window> windows, LocalDateTime lowerStart, Duration gap) {
		Window w = windows.get(0);
		int n = windows.size();
		LocalDateTime lo = w.lo();
		LocalDateTime hi = w.hi();
		if (lo == null) {
			lo = lowerStart;
		}
		if (lo != null && hi != null && !lo.isBefore(hi)) {
			lo = null;
		}
		if (lo == null && hi != null) {
			lo = hi.minus(gap.multipliedBy(n + 1));
		}
		if (lo == null) {
			return List.of();
		}
		Duration step = hi != null ? Duration.between(lo, hi).dividedBy(n + 1) : gap;

		List<Estimate> estimates = new ArrayList<>();
		for (int k = 0; k < n; k++) {
			Window cur = windows.get(k);
			LocalDateTime time = lo.plus(step.multipliedBy(k + 1));
			LocalDateTime earliest = cur.worstLo() != null ? cur.worstLo()
			        : earlier(lowerStart != null ? lowerStart : lo, time);
			LocalDateTime latest = cur.worstHi() != null ? cur.worstHi() : time.plus(gap);
			estimates.add(new Estimate(cur.lift().athlete(), cur.lift().liftNo(), time, earliest, latest,
			        cur.basis()));
		}
		return estimates;
	}

	/**
	 * Where a lift type starts when nothing earlier is known.
	 */
	private static LocalDateTime lowerStart(Group group, List<Athlete> athletes, boolean snatch) {
		if (snatch) {
			return group.getFirstSnatchTime() != null ? group.getFirstSnatchTime() : group.getCompetitionTime();
		}
		if (group.getFirstCJTime() != null) {
			return group.getFirstCJTime();
		}
		LocalDateTime lastSnatch = null;
		for (Lift l : lifts(athletes, true)) {
			lastSnatch = later(lastSnatch, l.time());
		}
		return lastSnatch != null ? lastSnatch : group.getCompetitionTime();
	}

	private static Duration medianGap(List<Lift> timed) {
		List<LocalDateTime> times = new ArrayList<>(timed.stream().map(Lift::time).toList());
		Collections.sort(times);
		List<Duration> gaps = new ArrayList<>();
		for (int k = 1; k < times.size(); k++) {
			Duration d = Duration.between(times.get(k - 1), times.get(k));
			if (!d.isZero()) {
				gaps.add(d);
			}
		}
		if (gaps.isEmpty()) {
			return DEFAULT_GAP;
		}
		Collections.sort(gaps);
		return gaps.get(gaps.size() / 2);
	}

	private static boolean sameAthlete(Athlete a, Athlete b) {
		return a == b || (a.getId() != null && a.getId().equals(b.getId()));
	}

	private static LocalDateTime later(LocalDateTime a, LocalDateTime b) {
		if (a == null) {
			return b;
		}
		return b == null || a.isAfter(b) ? a : b;
	}

	private static LocalDateTime earlier(LocalDateTime a, LocalDateTime b) {
		if (a == null) {
			return b;
		}
		return b == null || a.isBefore(b) ? a : b;
	}
}
