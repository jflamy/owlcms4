/*******************************************************************************
 * Copyright © 2009-present Jean-François Lamy
 *
 * Licensed under the Non-Profit Open Software License version 3.0  ("NPOSL-3.0")
 * License text at https://opensource.org/licenses/NPOSL-3.0
 *******************************************************************************/
package app.owlcms.displays.scoreboard;

import java.util.Arrays;

import app.owlcms.data.athlete.Athlete;
import app.owlcms.displays.DecisionDisplayRules;
import app.owlcms.uievents.JuryDeliberationEventType;

/**
 * Single source of truth for what the bottom decision section of the results scoreboard shows.
 *
 * <p>
 * This is plain Java (no Vaadin) so it can be unit-tested against FOP event scenarios. It owns the
 * display state and drives a {@link DecisionSectionRenderer}; {@link Results} implements that
 * renderer and simply paints whatever the state machine asks for. See
 * {@code DecisionBlock_SPEC.md} in this package for the behavioral specification.
 * </p>
 *
 * <p>
 * The three states, their visibility, and the event transitions are documented in the spec. In
 * short:
 * </p>
 * <ul>
 * <li>{@code READY} — clock and current athlete visible (the break description during a break),
 * referee lights empty, no jury circles, no label.</li>
 * <li>{@code DECISION} — athlete-under-review name, referee lights, jury circles (voted then
 * disclosed). A review timeout bounds the display once the outcome is known: from the decision when
 * there is no jury, from the last jury vote when there is one; while jury votes are missing the
 * section waits. An athlete clock start or a break wins in either case and returns to ready.
 * Exception: when the lift ends the snatches or the session, no clock will start; the decision
 * stays through the break before clean and jerk or the end of the session. The running review
 * timeout returns the section to ready; when jury votes are missing the section waits for them
 * like the attempt board, and the last vote starts the review timeout. A session reload returns
 * it to ready.</li>
 * <li>{@code DELIBERATION} — athlete-under-review name, referee lights, jury circles only when the
 * second-vote-public toggle is on, deliberation/challenge label (replaced by the verdict label
 * once the jury delivers a good/no-lift verdict). A verdict is an outcome: it starts the review timeout,
 * a second verdict on the same lift replaces the label and restarts it, and a verdict that arrives when
 * the section is back on the current athlete (or shows a referee decision) is shown with the athlete of
 * the notification, the reviewed referee lights and no jury circles.</li>
 * </ul>
 */
public class DecisionBlockState {

	public enum State {
		READY,
		DECISION,
		DELIBERATION
	}

	/**
	 * What the lights stand for during a deliberation (attempt board handling, one decision area): the original call
	 * until a vote is called, then the review vote; cleared when the Jury Chair's decision replaces the votes.
	 */
	public enum ReviewStage {
		ORIGINAL_CALL,
		VOTE,
		CLEARED
	}

	/**
	 * Referee lights already resolved for single-referee and timing rules. {@code good} is the
	 * overall decision; {@code ref1/ref2/ref3} are the individual lights (null when not shown).
	 */
	public record RefLights(Boolean good, Boolean ref1, Boolean ref2, Boolean ref3, boolean singleRef,
	        boolean announcerForced) {
	}

	/**
	 * Rendering contract for the decision section only. Implemented by {@link Results}, which owns
	 * the {@code @Id} handles to the decision-section elements. This interface does not govern the
	 * rest of the scoreboard (grid, group info, ranks).
	 */
	public interface DecisionSectionRenderer {
		/** Ready state: decision-section clock visible, athlete-under-review name hidden. */
		void renderReadyClock();

		/** Show the athlete under review; the name replaces the clock. */
		void renderAthleteUnderReview(Athlete athlete);

		/** Draw the referee decision lights. */
		void renderRefereeLights(RefLights lights);

		/** Render the referee slot as empty (blank slots, no colors). */
		void renderEmptyRefereeLights();

		/** Jury circles: empty then voted (gray) then disclosed (white/red) once all have voted. */
		void renderJuryCircles(Boolean[] votes, int jurySize);

		/** Remove the jury circles entirely (not even empty placeholders). */
		void renderNoJuryCircles();

		/**
		 * Review vote in progress: the three referee cells show who has voted (gray), never the value.
		 *
		 * @param voted one flag per referee
		 */
		void renderVotedRefereeLights(boolean[] voted);

		/**
		 * Review vote in progress: the jury circles show who has voted (gray), never the value, even once all have
		 * voted.
		 *
		 * @param voted one flag per jury member
		 */
		void renderVotedJuryCircles(boolean[] voted);

		/** Deliberation / challenge label. */
		void renderJuryMessage(JuryDeliberationEventType type);

		/**
		 * Jury verdict label (good / no lift), matching the attempt board wording.
		 *
		 * @param rule the technical rule relied upon for a No Lift, or null
		 */
		void renderJuryVerdict(boolean good, String rule);

		/** Clear the deliberation / challenge / verdict label. */
		void renderNoJuryMessage();

		/** Start the review timeout that returns the block to ready when the jury takes no action. */
		void scheduleReviewTimeout();

		/** Cancel the review timeout. */
		void cancelReviewTimeout();

		/** The review stage changed without anything to paint on the decision section. */
		default void reviewStageChanged() {
		}
	}

	private final DecisionSectionRenderer renderer;
	private State state = State.READY;
	private ReviewStage reviewStage = ReviewStage.ORIGINAL_CALL;
	/**
	 * the jury votes are shown, on the lift and in the review (switch {@code juryDecisionsOnScoreboard}); when false,
	 * nothing of the review vote is shown, only the decision
	 */
	private boolean showJuryVotes = true;
	private int jurySize;
	private Athlete reviewedAthlete;
	private RefLights refLights;
	private Boolean[] juryVotes;
	private JuryDeliberationEventType deliberationType;
	private Boolean juryVerdictGood;
	private String juryVerdictRule;
	/** seven-person panel review vote in progress: votes stay hidden until all seven are in */
	private boolean panelVoting;
	/** review vote in progress: who has voted (3 referees then the jury members), null when unknown */
	private boolean[] panelVoted;
	/** Jury-only vote: referee cells are cleared or show the original decision, never "who has voted". */
	private boolean keptReferees;
	/** the referees' decision under review, as shown when the deliberation started */
	private RefLights reviewedRefLights;
	/** all the jurors have voted on the lift: the outcome is known, and the review timeout was started for it */
	private boolean juryVoteComplete;
	/** a verdict shown without a deliberation: the jury circles are not drawn */
	private boolean juryCirclesHidden;

	public DecisionBlockState(DecisionSectionRenderer renderer) {
		this.renderer = renderer;
	}

	public State getState() {
		return this.state;
	}

	/** @return what the lights stand for during a deliberation; ORIGINAL_CALL outside one */
	public ReviewStage getReviewStage() {
		return this.state == State.DELIBERATION ? this.reviewStage : ReviewStage.ORIGINAL_CALL;
	}

	public void setShowJuryVotes(boolean showJuryVotes) {
		this.showJuryVotes = showJuryVotes;
	}

	public void setJurySize(int jurySize) {
		this.jurySize = jurySize;
	}

	// ------------------------------------------------------------------------
	// Events (called by Results' @Subscribe handlers, or directly by tests)
	// ------------------------------------------------------------------------

	/**
	 * The referee decision has become visible for the current athlete (all referees voted and the
	 * down signal has been shown per the immediate/delayed rules). Ignored during a deliberation:
	 * the reviewed decision is controlled by the deliberation itself.
	 */
	public void onRefereeDecision(Athlete athlete, RefLights lights) {
		if (this.state == State.DELIBERATION && !verdictShown()) {
			return;
		}
		if (verdictShown()) {
			// a new lift replaces the verdict
			cancelReviewTimeout();
			this.deliberationType = null;
			this.juryVerdictGood = null;
			this.juryVerdictRule = null;
			this.juryVotes = null;
			this.panelVoting = false;
			this.panelVoted = null;
			this.keptReferees = false;
		}
		this.juryCirclesHidden = false;
		this.reviewedAthlete = athlete;
		this.refLights = lights;
		this.state = State.DECISION;
		render();
	}

	/**
	 * A jury member vote arrived. Circles update in place; they are not drawn when the jury votes are hidden.
	 * The last vote on the lift makes the outcome known: the review timeout starts from that moment, whatever the
	 * jury size. A review that follows (automatic for the seven-person panel, or started by hand) takes over.
	 * Ignored in READY.
	 */
	public void onJuryUpdate(Boolean[] votes, int jurySize) {
		if (this.panelVoting) {
			// review vote: the jury votes are revealed with the referees' (onPanelVote)
			return;
		}
		this.juryVotes = copyOf(votes);
		this.jurySize = jurySize;
		if (this.state == State.DECISION && !this.juryVoteComplete && allJurorsVoted()) {
			this.juryVoteComplete = true;
			scheduleReviewTimeout();
		}
		if (!this.showJuryVotes || this.juryCirclesHidden) {
			return;
		}
		switch (this.state) {
			case DECISION:
			case DELIBERATION:
				this.renderer.renderJuryCircles(this.juryVotes, this.jurySize);
				break;
			case READY:
			default:
				break;
		}
	}

	/**
	 * The review timeout expired: keeping the previous athlete visible would confuse the audience. A decision, or a
	 * jury verdict that is shown, returns to ready; the verdict does not depend on lifting having resumed.
	 */
	public void onReviewTimeout() {
		if (this.state == State.DECISION || verdictShown()) {
			toReady();
		}
	}

	/**
	 * The platform no longer shows the referee decision (attempt board timing: the decision display ended without
	 * a jury, or the review display held for the jury ended). A decision returns to ready; a deliberation or a verdict
	 * is not affected.
	 */
	public void onDecisionDisplayDone() {
		if (this.state == State.DECISION) {
			toReady();
		}
	}

	/** A jury deliberation or challenge started. Shows the athlete under review and clears circles. */
	public void onDeliberationStart(JuryDeliberationEventType type, Athlete athleteUnderReview, RefLights reviewedLights) {
		onDeliberationStart(type, athleteUnderReview, reviewedLights, null);
	}

	/**
	 * A jury deliberation or challenge started.
	 *
	 * @param initialJuryVotes four-member jury: the jury votes that led to the review, shown with the referees'
	 *                         decision until the vote is called; null to clear the circles
	 */
	public void onDeliberationStart(JuryDeliberationEventType type, Athlete athleteUnderReview, RefLights reviewedLights,
	        Boolean[] initialJuryVotes) {
		this.deliberationType = type;
		this.reviewedAthlete = athleteUnderReview;
		this.refLights = reviewedLights;
		this.reviewedRefLights = reviewedLights;
		if (!this.showJuryVotes) {
			initialJuryVotes = null;
		}
		this.juryVotes = copyOf(initialJuryVotes);
		if (initialJuryVotes != null) {
			this.jurySize = initialJuryVotes.length;
		}
		this.juryVerdictGood = null;
		this.juryVerdictRule = null;
		this.panelVoting = false;
		this.panelVoted = null;
		this.keptReferees = false;
		this.juryCirclesHidden = false;
		this.reviewStage = ReviewStage.ORIGINAL_CALL;
		this.state = State.DELIBERATION;
		render();
	}

	/**
	 * Review vote (during a deliberation or challenge): the seven-person panel, or the jury alone (the referee cells
	 * then stay empty when HIDE_REFEREES_DISPLAYS is true).
	 *
	 * @param reviewLights the referees' review votes and the majority, null while the vote is in progress
	 * @param juryVotes    the jury votes, null while the vote is in progress
	 */
	public void onPanelVote(RefLights reviewLights, Boolean[] juryVotes) {
		onPanelVote(reviewLights, juryVotes, null);
	}

	/**
	 * Review vote (during a deliberation or challenge): the seven-person panel, or the jury alone (the referee cells
	 * then stay empty when HIDE_REFEREES_DISPLAYS is true).
	 *
	 * @param reviewLights the referees' review votes and the majority, null while the vote is in progress
	 * @param juryVotes    the jury votes, null while the vote is in progress
	 * @param voted        while the vote is in progress, who has voted (3 referees then the jury members): shown as
	 *                     gray cells; null to show nothing
	 */
	public void onPanelVote(RefLights reviewLights, Boolean[] juryVotes, boolean[] voted) {
		onPanelVote(reviewLights, juryVotes, voted, null);
	}

	/**
	 * @param keptRefLights for a jury-only vote, the original referee decision to keep visible during and after voting
	 *                      only when HIDE_REFEREES_DISPLAYS is false. Null for the
	 *                      seven-person panel, whose referees vote again.
	 */
	public void onPanelVote(RefLights reviewLights, Boolean[] juryVotes, boolean[] voted, RefLights keptRefLights) {
		if (this.state != State.DELIBERATION || (!this.showJuryVotes && keptRefLights == null)) {
			// jury votes hidden: nothing of the review vote is shown, only the decision
			if (this.state == State.DELIBERATION && this.reviewStage != ReviewStage.CLEARED) {
				this.reviewStage = ReviewStage.CLEARED;
				this.renderer.reviewStageChanged();
			}
			return;
		}
		this.reviewStage = ReviewStage.VOTE;
		if (reviewLights == null) {
			// vote called or in progress: who has voted is shown, the values are revealed together at the end
			this.panelVoting = true;
			this.panelVoted = voted == null ? null : Arrays.copyOf(voted, voted.length);
			this.keptReferees = keptRefLights != null;
			this.refLights = DecisionDisplayRules.HIDE_REFEREES_DISPLAYS ? null : keptRefLights;
			this.juryVotes = null;
		} else {
			this.panelVoting = false;
			this.panelVoted = null;
			this.keptReferees = false;
			this.refLights = keptRefLights != null
			        ? (DecisionDisplayRules.HIDE_REFEREES_DISPLAYS ? null : keptRefLights) : reviewLights;
			this.juryVotes = copyOf(juryVotes);
			this.jurySize = juryVotes != null ? juryVotes.length : this.jurySize;
		}
		render();
	}

	/**
	 * A jury verdict (good/bad lift) was posted. The block stays in deliberation but now shows the
	 * verdict label (matching the attempt board wording) instead of the deliberation label.
	 * <p>
	 * To stay in step with the attempt board, we only paint the verdict once it is actually shown
	 * there: the first notification (a jury button press awaiting the announcer,
	 * {@code waitForAnnouncer == true}) is ignored, exactly as the attempt board ignores it; we paint
	 * the verdict on the confirming notification ({@code waitForAnnouncer == false}), which the
	 * announcer's button press — or the automatic outcome — produces.
	 * <p>
	 * The review timeout starts when the verdict is painted: the verdict stays for that duration counted from the
	 * outcome, until the review timeout or an earlier clock start, explicit Resume, break or referee decision. The
	 * start-lifting that the FOP posts on its own 3.5 s after the decision keeps the verdict but does not restart the
	 * timeout ({@link #onStartLifting(boolean)}).
	 */
	public void onJuryVerdict(boolean good, boolean waitForAnnouncer) {
		onJuryVerdict(good, waitForAnnouncer, null);
	}

	/**
	 * @param rule the technical rule relied upon for a No Lift (TCRR 7.5.7, shown on the scoreboard), or null
	 * @see #onJuryVerdict(boolean, boolean)
	 */
	public void onJuryVerdict(boolean good, boolean waitForAnnouncer, String rule) {
		onJuryVerdict(good, waitForAnnouncer, rule, null, null);
	}

	/**
	 * A verdict that is shown is an outcome. When another verdict follows on the same lift (a correction), it replaces
	 * the label and the review timeout starts again. A verdict that arrives when the section is back on the current
	 * athlete (READY), or shows a referee decision (DECISION), is shown as well: the section goes to deliberation
	 * with the athlete of the notification, the reviewed referee lights, no jury circles, and the verdict.
	 *
	 * @param athlete        the athlete of the lift, shown when the section was not showing a deliberation; null keeps
	 *                       the athlete already shown, if any
	 * @param reviewedLights the referee lights of the reviewed decision, shown when the section was not showing a
	 *                       deliberation; null keeps the lights already shown, if any
	 * @see #onJuryVerdict(boolean, boolean, String)
	 */
	public void onJuryVerdict(boolean good, boolean waitForAnnouncer, String rule, Athlete athlete,
	        RefLights reviewedLights) {
		if (waitForAnnouncer) {
			// The attempt board has not shown the verdict yet (it is waiting for the announcer);
			// keep showing what is shown until the confirming notification arrives.
			return;
		}
		if (this.state != State.DELIBERATION) {
			if (athlete != null) {
				this.reviewedAthlete = athlete;
			}
			if (reviewedLights != null) {
				this.refLights = reviewedLights;
			}
			this.reviewedRefLights = this.refLights;
			this.juryVotes = null;
			this.juryVoteComplete = false;
			this.deliberationType = null;
			this.panelVoting = false;
			this.panelVoted = null;
			this.keptReferees = false;
			this.juryCirclesHidden = true;
			this.reviewStage = ReviewStage.ORIGINAL_CALL;
			this.state = State.DELIBERATION;
		}
		this.juryVerdictGood = good;
		// a No Lift rule, or the referees' decision standing as called (Good Lift or No Lift)
		this.juryVerdictRule = rule;
		render();
		scheduleReviewTimeout();
	}

	/** End of the jury break / challenge. We still wait for start-lifting before returning to ready. */
	public void onEndBreak() {
		// Intentionally no state change: wait for start-lifting.
	}

	/** Return to ready at once, also when a jury verdict is shown. */
	public void onStartLifting() {
		onStartLifting(false);
	}

	/**
	 * Lifting resumed (by itself after a jury decision, or by the announcer).
	 *
	 * @param keepVerdict if a jury verdict is shown, keep it visible instead of returning to ready at once; the
	 *                    review timeout started with the verdict is neither started nor restarted
	 */
	public void onStartLifting(boolean keepVerdict) {
		if (keepVerdict && verdictShown()) {
			return;
		}
		toReady();
	}

	/**
	 * The lift ended the snatches or the session: the break before clean and jerk started, or the session is done.
	 * No clock will start to close the section, so the last decision, or the jury verdict, stays. A review timeout
	 * that is already running (no jury, a jury that has voted, or a jury verdict, which started it when it was
	 * shown) goes on. When a jury has not finished voting no timer is started: the section waits for the missing
	 * votes, like the attempt board, and the last jury vote starts the review timeout ({@link #onJuryUpdate}).
	 * A session reload returns the section to ready.
	 */
	public void onLiftsDone() {
		if (this.state == State.DECISION) {
			return;
		}
		// a jury verdict stays until the review timeout; anything else returns to ready
		onStartLifting(true);
	}

	/** An explicit Resume cleared the jury cycle: return to ready at once. */
	public void onJuryDisplayReset() {
		if (this.state == State.DELIBERATION && !verdictShown()) {
			// a decision entered by the Jury Chair, or Cancel vote result: the votes go away but the review goes on,
			// so that the verdict that follows is shown (Resume returns to ready through start-lifting)
			this.juryVotes = null;
			this.panelVoting = false;
			this.panelVoted = null;
			this.keptReferees = false;
			this.refLights = this.reviewedRefLights;
			this.reviewStage = ReviewStage.CLEARED;
			render();
			return;
		}
		toReady();
	}

	/**
	 * The athlete clock started (the announcer announced the next athlete and started time). This
	 * wins over the review window: the decision section returns to ready-for-next-athlete. (A break
	 * timer starting has the same effect through {@link #onBreakStarted(boolean)}.)
	 */
	public void onStartTime() {
		if (this.state != State.READY) {
			toReady();
		} else {
			// votes that arrived after the section closed belong to the previous lift
			this.juryVotes = null;
		}
	}

	/** A new clock was declared for the next athlete/attempt. Ignored: only a clock <em>start</em> wins. */
	public void onResetOnNewClock() {
		// Intentionally no state change: announcing the next athlete does not close the section;
		// only starting the clock (onStartTime) or a break does.
	}

	/**
	 * The FOP cleared its (short) referee-decision display window. Ignored: the decision section
	 * lingers longer than the FOP flash so the jury has time to review and vote, and the public has time to read
	 * the outcome. The section returns to ready via the review timeout, a clock start, a new referee decision, a
	 * jury deliberation, a non-jury break, or the announcer resuming from a break.
	 */
	public void onDecisionReset() {
		// Intentionally no state change: the review window owns when we return to ready.
	}

	/**
	 * A break started. Jury/challenge breaks are driven by {@link #onDeliberationStart} and ignored
	 * here; any other break returns the decision section to its ready (clock) presentation. The break
	 * before clean and jerk and the end of the session are not reported here: see {@link #onLiftsDone()}.
	 */
	public void onBreakStarted(boolean juryOrChallenge) {
		if (juryOrChallenge) {
			return;
		}
		toReady();
	}

	// ------------------------------------------------------------------------
	// Rendering
	// ------------------------------------------------------------------------

	private void toReady() {
		this.state = State.READY;
		this.reviewStage = ReviewStage.ORIGINAL_CALL;
		this.reviewedAthlete = null;
		this.refLights = null;
		this.juryVotes = null;
		this.deliberationType = null;
		this.juryVerdictGood = null;
		this.juryVerdictRule = null;
		this.panelVoting = false;
		this.panelVoted = null;
		this.keptReferees = false;
		this.juryVoteComplete = false;
		this.juryCirclesHidden = false;
		render();
	}

	/** Fully paint the decision section from the current state. Single rendering authority. */
	private void render() {
		switch (this.state) {
			case READY:
				cancelReviewTimeout();
				this.renderer.renderReadyClock();
				this.renderer.renderEmptyRefereeLights();
				this.renderer.renderNoJuryCircles();
				this.renderer.renderNoJuryMessage();
				break;
			case DECISION:
				this.renderer.renderAthleteUnderReview(this.reviewedAthlete);
				renderRefereeLightsOrEmpty();
				if (DecisionDisplayRules.showJuryDecisionsOnScoreboard(this.jurySize)) {
					// The outcome is known once all the jurors have voted: the review timeout starts then
					// (here if they voted before the decision was shown, else in onJuryUpdate). Until then
					// we wait, and the section is closed by the announcer starting the next clock, a break,
					// a deliberation, or start-lifting.
					this.juryVoteComplete = allJurorsVoted();
					if (this.juryVoteComplete) {
						scheduleReviewTimeout();
					} else {
						cancelReviewTimeout();
					}
					if (this.showJuryVotes) {
						this.renderer.renderJuryCircles(this.juryVotes, this.jurySize);
					} else {
						this.renderer.renderNoJuryCircles();
					}
				} else {
					// No jury: nobody has to vote, so bound the display with the review timeout.
					this.renderer.renderNoJuryCircles();
					scheduleReviewTimeout();
				}
				this.renderer.renderNoJuryMessage();
				break;
			case DELIBERATION:
				if (!verdictShown()) {
					cancelReviewTimeout();
				}
				this.renderer.renderAthleteUnderReview(this.reviewedAthlete);
				if (this.panelVoting && this.panelVoted != null) {
					int nbRefs = Math.min(3, this.panelVoted.length);
					if (this.keptReferees) {
						renderRefereeLightsOrEmpty();
					} else {
						this.renderer.renderVotedRefereeLights(Arrays.copyOfRange(this.panelVoted, 0, nbRefs));
					}
					if (this.showJuryVotes) {
						this.renderer.renderVotedJuryCircles(
						        Arrays.copyOfRange(this.panelVoted, nbRefs, this.panelVoted.length));
					} else {
						this.renderer.renderNoJuryCircles();
					}
				} else {
					renderRefereeLightsOrEmpty();
				}
				if (this.panelVoting && this.panelVoted != null) {
					// already drawn above
				} else if (this.showJuryVotes && !this.panelVoting && !this.juryCirclesHidden) {
					this.renderer.renderJuryCircles(this.juryVotes, this.jurySize);
				} else {
					this.renderer.renderNoJuryCircles();
				}
				if (this.juryVerdictGood != null) {
					this.renderer.renderJuryVerdict(this.juryVerdictGood, this.juryVerdictRule);
				} else {
					this.renderer.renderJuryMessage(this.deliberationType);
				}
				break;
			default:
				break;
		}
	}

	private void scheduleReviewTimeout() {
		this.renderer.scheduleReviewTimeout();
	}

	private void cancelReviewTimeout() {
		this.renderer.cancelReviewTimeout();
	}

	/** a jury verdict is painted; its review timeout was started when it was painted */
	private boolean verdictShown() {
		return this.state == State.DELIBERATION && this.juryVerdictGood != null;
	}

	private boolean allJurorsVoted() {
		if (this.jurySize <= 0 || this.juryVotes == null || this.juryVotes.length < this.jurySize) {
			return false;
		}
		for (int i = 0; i < this.jurySize; i++) {
			if (this.juryVotes[i] == null) {
				return false;
			}
		}
		return true;
	}

	private void renderRefereeLightsOrEmpty() {
		if (this.refLights != null) {
			this.renderer.renderRefereeLights(this.refLights);
		} else {
			this.renderer.renderEmptyRefereeLights();
		}
	}

	private static Boolean[] copyOf(Boolean[] votes) {
		return votes == null ? null : Arrays.copyOf(votes, votes.length);
	}
}
