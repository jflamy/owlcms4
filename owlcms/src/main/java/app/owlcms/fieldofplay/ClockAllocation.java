/*******************************************************************************
 * Copyright © 2009-present Jean-François Lamy
 *
 * Licensed under the Non-Profit Open Software License version 3.0  ("NPOSL-3.0")
 * License text at https://opensource.org/licenses/NPOSL-3.0
 *******************************************************************************/
package app.owlcms.fieldofplay;

import app.owlcms.data.competition.Competition;

/**
 * An athlete clock as given by the official rules, and whether the athlete's extra minute was added to it.
 * <p>
 * The four allocations are normal short (1:00), extra short (2:00), normal long (2:00) and extra long (3:00). The
 * official rules choose the short or the long clock; extra refers to the extra time allocated to the athlete, which
 * only changes the time shown and counted down.
 * <p>
 * A normal clock is counted down and warned about exactly as before extra time existed, whether short or long: only
 * its time matters. The extra clocks are the new cases. The extra short clock has no initial warning, although it
 * lasts as long as the normal long clock; the extra long clock gives it as soon after the start as the normal long
 * clock does. The final warning is unchanged.
 *
 * @param longClock true for the two-minute clock, false for the one-minute clock
 * @param extraTime true when the athlete's extra minute was added
 */
public record ClockAllocation(boolean longClock, boolean extraTime) {

	/**
	 * No extra time, the default: what a platform has until an athlete with extra time gets a clock, and what is
	 * recorded for a clock set to a value that is not an official clock.
	 */
	public static final ClockAllocation NORMAL = new ClockAllocation(false, false);

	/** @return the extra time given to an athlete who has it */
	public static int extraMillis() {
		return Competition.athleteTimerOneMinute;
	}

	public static int shortClockMillis(boolean extraTime) {
		return Competition.athleteTimerOneMinute + (extraTime ? extraMillis() : 0);
	}

	public static int longClockMillis(boolean extraTime) {
		return Competition.athleteTimerTwoMinutes + (extraTime ? extraMillis() : 0);
	}

	/** @return the time counted down */
	public int millis() {
		return this.longClock ? longClockMillis(this.extraTime) : shortClockMillis(this.extraTime);
	}

	/**
	 * @return the remaining time at which the initial warning is given. For a normal clock, the fixed time used before
	 *         extra time existed: a clock that starts below it never reaches it. For an extra long clock, one minute
	 *         more, so that it comes as soon after the start; -1 for an extra short clock, which has none.
	 */
	public int initialWarningMillis() {
		if (!this.extraTime) {
			return Competition.athleteTimerInitialWarning;
		}
		return this.longClock ? Competition.athleteTimerInitialWarning + extraMillis() : -1;
	}

	/**
	 * The initial warning sent to external displays.
	 * <p>
	 * For a normal clock the warning is inferred from the time allowed, exactly as before extra time existed. The time
	 * allowed cannot tell an extra short clock from a normal long one, and the forwarder does not refresh it when the
	 * clock is reset: an extra clock sends its own warning.
	 *
	 * @param allocation  the clock as set, null when the forwarder has no platform
	 * @param timeAllowed the time allowed as known to the forwarder
	 * @return null when the time allowed is unknown, -1 when there is no initial warning
	 */
	public static Integer initialWarningMillis(ClockAllocation allocation, Integer timeAllowed) {
		if (timeAllowed == null || timeAllowed < 1) {
			return null;
		}
		if (allocation != null && allocation.extraTime()) {
			return allocation.initialWarningMillis();
		}
		if (timeAllowed == Competition.athleteTimerOneMinute) {
			return -1;
		}
		return Competition.athleteTimerInitialWarning <= timeAllowed ? Competition.athleteTimerInitialWarning : -1;
	}
}
