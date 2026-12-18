/*******************************************************************************
 * Copyright © 2009-present Jean-François Lamy
 *
 * Licensed under the Non-Profit Open Software License version 3.0  ("NPOSL-3.0")
 * License text at https://opensource.org/licenses/NPOSL-3.0
 *******************************************************************************/
package app.owlcms.displays.scoreboard;

import java.util.List;
import java.util.Objects;

import app.owlcms.data.athlete.Athlete;
import app.owlcms.fieldofplay.FOPState;
import app.owlcms.fieldofplay.FieldOfPlay;
import app.owlcms.fieldofplay.JuryVerdict;
import app.owlcms.fieldofplay.ReviewLights;
import app.owlcms.uievents.BreakType;
import app.owlcms.uievents.ReviewLabels;

/**
 * What a lower third shows instead of the current athlete: a jury review, its verdict, or a decision. It is derived
 * from the platform alone, so that a missed or late event cannot leave a display wrong.
 *
 * @param athlete     the athlete of the lift shown
 * @param liftIndex   the lift shown, counted from 0
 * @param statusKey   translation key of the review or vote under way, null outside a review
 * @param verdict     the jury decision, null when none is shown
 * @param outcome     the result of the lift as it stands, null if unknown
 * @param refreshIn   milliseconds after which the board changes without any event, 0 if it does not
 */
public record LowerThirdReview(Athlete athlete, int liftIndex, List<String> referees, List<String> jury, String statusKey,
        Boolean verdict, Integer reasonCode, boolean newRecord, Boolean outcome, long refreshIn) {

	/**
	 * @param showJury false when the jury votes are hidden from the public: no circles, and nothing of a review vote
	 * @return the board, or null when the current athlete is to be shown
	 */
	public static LowerThirdReview from(FieldOfPlay fop, boolean showJury) {
		if (fop == null) {
			return null;
		}
		FOPState state = fop.getState();
		BreakType breakType = fop.getBreakType();
		Athlete underReview = fop.getAthleteUnderReview();

		if (state == FOPState.BREAK && (breakType == BreakType.JURY || breakType == BreakType.CHALLENGE)) {
			if (underReview == null) {
				return null;
			}
			ReviewLights lights = ReviewLights.of(fop);
			boolean hidden = lights.reviewVote() && !showJury;
			return new LowerThirdReview(underReview, liftIndex(fop, underReview),
			        hidden ? List.of() : lights.referees(), showJury ? lights.jury() : List.of(),
			        ReviewLabels.key(breakType, fop), null, null, false, majority(ReviewLights.reviewedReferees(fop)), 0);
		}

		JuryVerdict verdict = fop.getJuryVerdict();
		// a clock start or a break other than the end of the snatches or of the session ends the verdict
		boolean verdictShown = state == FOPState.DECISION_VISIBLE || state == FOPState.CURRENT_ATHLETE_DISPLAYED
		        || (state == FOPState.BREAK && (breakType == BreakType.FIRST_CJ || breakType == BreakType.GROUP_DONE));
		long remaining = verdict != null ? verdict.shownUntil() - System.currentTimeMillis() : 0;
		if (remaining > 0 && verdictShown) {
			Athlete athlete = verdict.athlete();
			ReviewLights lights = verdict.lights();
			return new LowerThirdReview(athlete, liftIndex(fop, athlete),
			        lights.reviewVote() && !showJury ? List.of() : lights.referees(),
			        showJury ? lights.jury() : List.of(), null, verdict.good(), verdict.reasonCode(),
			        verdict.newRecord(), verdict.good(), remaining);
		}

		if (state == FOPState.DECISION_VISIBLE || (underReview != null && fop.isReviewDisplayHeld())) {
			// a decision shown at once belongs to the current athlete until it is committed
			boolean live = state == FOPState.DECISION_VISIBLE;
			Athlete athlete = live && fop.isDecisionCommitPending() ? fop.getCurAthlete() : underReview;
			List<String> referees = live
			        ? ReviewLights.refereeLights(fop.getRefereeDecision(), fop.getCurrentInputKind())
			        : ReviewLights.reviewedReferees(fop);
			if (athlete == null || referees.isEmpty()) {
				return null;
			}
			List<String> jury = showJury && fop.getJurySize() > 0
			        ? ReviewLights.juryCircles(fop.getJuryMemberDecision(), fop.getJurySize())
			        : List.of();
			return new LowerThirdReview(athlete, liftIndex(fop, athlete), referees, jury, null, null, null,
			        false, majority(referees), 0);
		}
		return null;
	}

	/** the lift is not recorded yet while a decision shown immediately waits for its commit */
	private static int liftIndex(FieldOfPlay fop, Athlete athlete) {
		int done = athlete.getAttemptsDone();
		Athlete current = fop.getCurAthlete();
		boolean pending = fop.isDecisionCommitPending() && current != null
		        && Objects.equals(current.getId(), athlete.getId());
		return Math.max(0, pending ? done : done - 1);
	}

	private static Boolean majority(List<String> referees) {
		if (referees.isEmpty()) {
			return null;
		}
		long white = referees.stream().filter("white"::equals).count();
		return referees.size() == 1 ? white == 1 : white >= 2;
	}
}
