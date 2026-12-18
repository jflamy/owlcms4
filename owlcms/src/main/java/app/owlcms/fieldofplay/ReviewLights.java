/*******************************************************************************
 * Copyright © 2009-present Jean-François Lamy
 *
 * Licensed under the Non-Profit Open Software License version 3.0  ("NPOSL-3.0")
 * License text at https://opensource.org/licenses/NPOSL-3.0
 *******************************************************************************/
package app.owlcms.fieldofplay;

import java.util.ArrayList;
import java.util.List;

import app.owlcms.data.athlete.Athlete;
import app.owlcms.data.athlete.LiftVotes;
import app.owlcms.displays.DecisionDisplayRules;

/**
 * The referee and jury lights on the lift under review, as the platform stands. A light is "empty", "voted" (hidden
 * until all have voted), "white" or "red"; an empty list means no lights at all.
 *
 * <p>
 * Once a review vote is open or complete, the lights are the review vote. Before that they are the original call, when
 * the platform keeps it for the review (as on the attempt board). Otherwise there are none.
 * </p>
 */
public record ReviewLights(List<String> referees, List<String> jury, boolean reviewVote) {

	public static final ReviewLights NONE = new ReviewLights(List.of(), List.of(), false);

	public static ReviewLights of(FieldOfPlay fop) {
		UIVote vote = reviewVote(fop);
		if (vote != null) {
			// without the seven-person panel the referees do not vote again
			List<String> referees = fop.isPanelProcedure() ? slice(vote, 0, AdjudicationPanel.NB_REFEREES)
			        : DecisionDisplayRules.HIDE_REFEREES_DISPLAYS ? List.of() : reviewedReferees(fop);
			return new ReviewLights(referees, slice(vote, AdjudicationPanel.NB_REFEREES, vote.voted().length), true);
		}
		Boolean[] initial = fop.getPanelReviewInitialVotes();
		if (initial == null) {
			return NONE;
		}
		return new ReviewLights(reviewedReferees(fop), originalJury(fop, initial), false);
	}

	/** @return the referees' decision on the reviewed lift: one light for a single referee or an announcer entry */
	public static List<String> reviewedReferees(FieldOfPlay fop) {
		return refereeLights(fop.getReviewedLiftRefereeDecision(), fop.getReviewedLiftInputKind());
	}

	/** @return the referees' lights: one light for a single referee or an announcer entry, none without a decision */
	public static List<String> refereeLights(Boolean[] decisions, InputKind inputKind) {
		if (decisions == null || decisions.length < 3
		        || (decisions[0] == null && decisions[1] == null && decisions[2] == null)) {
			return List.of();
		}
		if (inputKind == InputKind.ANNOUNCER_ENTRY || inputKind == InputKind.SOLO_INPUT) {
			return List.of(light(decisions[1]));
		}
		return List.of(light(decisions[0]), light(decisions[1]), light(decisions[2]));
	}

	/** @return the jury circles: who has voted until all have, then the votes */
	public static List<String> juryCircles(Boolean[] votes, int size) {
		boolean complete = votes != null && votes.length >= size;
		for (int i = 0; complete && i < size; i++) {
			complete = votes[i] != null;
		}
		List<String> circles = new ArrayList<>(size);
		for (int i = 0; i < size; i++) {
			Boolean vote = votes != null && i < votes.length ? votes[i] : null;
			circles.add(complete ? light(vote) : vote == null ? "empty" : "voted");
		}
		return List.copyOf(circles);
	}

	private static String light(Boolean decision) {
		return decision == null ? "empty" : decision ? "white" : "red";
	}

	/**
	 * The jury call that led to the review. When the board has moved on and the platform no longer has the jury votes,
	 * they are the ones recorded on the lift.
	 */
	private static List<String> originalJury(FieldOfPlay fop, Boolean[] initial) {
		int size = fop.getJurySize();
		Boolean[] jury = new Boolean[size];
		boolean any = false;
		for (int i = 0; i < size; i++) {
			int index = AdjudicationPanel.NB_REFEREES + i;
			jury[i] = index < initial.length ? initial[index] : null;
			any = any || jury[i] != null;
		}
		if (any) {
			return juryCircles(jury, size);
		}
		Athlete athlete = fop.getAthleteUnderReview();
		if (athlete == null) {
			return juryCircles(jury, size);
		}
		LiftVotes.LiftVote lift = LiftVotes.orEmpty(athlete.getLiftVotes()).lift(athlete.getAttemptsDone());
		List<Boolean> recorded = lift != null && lift.initial() != null ? lift.initial().jury() : null;
		return juryCircles(recorded != null ? recorded.toArray(new Boolean[0]) : jury, size);
	}

	/** who has voted, and the votes once all are in */
	private record UIVote(boolean[] voted, Boolean[] votes) {
	}

	private static UIVote reviewVote(FieldOfPlay fop) {
		var update = fop.getPanelVoteUpdate(fop);
		// a completed vote waits for the Jury Chair; its majority goes away when the decision is applied
		if (!update.isOpen() && (update.getVotes() == null || update.getMajority() == null)) {
			return null;
		}
		return new UIVote(update.getVoted(), update.getVotes());
	}

	private static List<String> slice(UIVote vote, int from, int to) {
		List<String> states = new ArrayList<>();
		for (int i = from; i < to; i++) {
			states.add(vote.votes() != null ? light(vote.votes()[i])
			        : vote.voted()[i] ? "voted" : "empty");
		}
		return List.copyOf(states);
	}
}
