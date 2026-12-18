/*******************************************************************************
 * Copyright © 2009-present Jean-François Lamy
 *
 * Licensed under the Non-Profit Open Software License version 3.0  ("NPOSL-3.0")
 * License text at https://opensource.org/licenses/NPOSL-3.0
 *******************************************************************************/
package app.owlcms.displays.scoreboard;

import java.util.List;
import java.util.Objects;

import com.google.common.eventbus.Subscribe;
import com.vaadin.flow.component.UI;

import tools.jackson.databind.node.ArrayNode;

import app.owlcms.data.athlete.Athlete;
import app.owlcms.data.athlete.LiftVotes;
import app.owlcms.data.competition.Competition;
import app.owlcms.data.config.FeatureSwitch;
import app.owlcms.fieldofplay.FieldOfPlay;
import app.owlcms.fieldofplay.InputKind;
import app.owlcms.i18n.Translator;
import app.owlcms.nui.lifting.UIEventProcessor;
import app.owlcms.uievents.JuryDeliberationEventType;
import app.owlcms.uievents.UIEvent;
import app.owlcms.utils.JsonUtils;

/**
 * A lower third (video current athlete display) whose decisions follow the scoreboard decision section.
 *
 * <p>
 * The decision section state machine ({@link DecisionBlockState}, owned by {@link Results}) decides what is shown
 * after a lift and during a jury review: the athlete under review, the referee lights, the jury circles and the
 * review label or verdict. This class keeps what it last painted, and the subclass shows the athlete under review
 * with those lights instead of the current athlete for as long as the state machine is not ready.
 * </p>
 *
 * <p>
 * The timing is the attempt board's, not the scoreboard's: a decision goes away when the platform ends the decision
 * display (without a jury) or the review display it holds for the jury; a verdict stays as long as the attempt board's
 * verdict card. A clock start, a break and the other state machine transitions apply as on the scoreboard.
 * </p>
 *
 * <p>
 * There is one decision area, handled like the attempt board's. Until a vote is called, a deliberation or challenge
 * shows the original call on the reviewed lift, as recorded with the athlete, when the votes are kept for the review
 * (a jury with a call for votes: the seven-person panel, or the automatic stop option); without a call for votes the
 * review vote opens at once, and without a jury there are no lights. Once a vote is called the lights are cleared and
 * show the review vote; they are cleared when the Jury Chair's decision replaces the votes. A verdict with no review
 * shown (a card on the attempt board) shows the original call.
 * </p>
 */
@SuppressWarnings("serial")
public abstract class LowerThird extends Results {

	private boolean reviewShown;
	private Athlete reviewedAthlete;
	private ArrayNode refereeLights = JsonUtils.array();
	private Boolean refereeGood;
	private ArrayNode juryLights = JsonUtils.array();
	private String juryLabel = "";
	private Boolean juryVerdict;
	private String verdictRule;
	private String verdictStatusKey;
	private boolean verdictNewRecord;
	private boolean publishPending;
	/** a deliberation or challenge is shown; a verdict alone does not set it */
	private boolean reviewStarted;

	/** The decision section state machine drives the lower third, whatever the URL parameter says. */
	@Override
	public boolean isDecisionSection() {
		return true;
	}

	/** Publish the board from the current platform state; called once per response after the decisions changed. */
	protected abstract void republish();

	/** @return true while the athlete under review is shown with the decisions */
	protected boolean isReviewShown() {
		return this.reviewShown && this.reviewedAthlete != null;
	}

	protected Athlete getReviewedAthlete() {
		return this.reviewedAthlete;
	}

	/** @return the referee lights: the original call during a review, the review vote once it is called */
	protected ArrayNode getRefereeLights(FieldOfPlay fop) {
		if (!isInReview() || getReviewStage() == DecisionBlockState.ReviewStage.VOTE) {
			return this.refereeLights.deepCopy();
		}
		if (getReviewStage() == DecisionBlockState.ReviewStage.CLEARED) {
			return JsonUtils.array();
		}
		if (this.reviewStarted && !votesKeptForReview(fop)) {
			return JsonUtils.array();
		}
		LiftVotes.Votes initial = originalCall(fop);
		if (initial != null && initial.referees() != null && !initial.referees().isEmpty()) {
			ArrayNode states = JsonUtils.array();
			initial.referees().forEach(v -> states.add(lightState(v)));
			return states;
		}
		// announcer entry or single referee: the votes are not recorded, the reviewed decision is the call
		return reviewedDecisionLights(fop);
	}

	/** @return the jury lights: the original jury call during a review, the review vote once it is called */
	protected ArrayNode getJuryLights(FieldOfPlay fop) {
		if (!isInReview() || getReviewStage() == DecisionBlockState.ReviewStage.VOTE) {
			return this.juryLights.deepCopy();
		}
		if (getReviewStage() == DecisionBlockState.ReviewStage.CLEARED
		        || !FeatureSwitch.JURY_DECISIONS_ON_SCOREBOARD.isEffective()) {
			return JsonUtils.array();
		}
		if (this.reviewStarted && !votesKeptForReview(fop)) {
			return JsonUtils.array();
		}
		LiftVotes.Votes initial = originalCall(fop);
		List<Boolean> jury = initial != null ? initial.jury() : null;
		if (jury == null || jury.isEmpty() || jury.contains(null)) {
			// incomplete votes are never recorded
			return JsonUtils.array();
		}
		ArrayNode states = JsonUtils.array();
		jury.forEach(v -> states.add(lightState(v)));
		return states;
	}

	/** @return true from a deliberation or challenge, or a verdict, until the state machine returns to ready */
	protected boolean isInReview() {
		return isReviewShown() && !this.juryLabel.isEmpty();
	}

	protected String getJuryLabel() {
		return this.juryLabel;
	}

	/** @return the review status as on the attempt board: the review or vote, then confirmation or reversal */
	protected String getReviewStatus() {
		if (this.juryVerdict == null) {
			return this.juryLabel;
		}
		return this.verdictStatusKey != null ? Translator.translate(this.verdictStatusKey) : "";
	}

	/** @return the jury verdict, null until it is given */
	protected Boolean getJuryVerdict() {
		return this.juryVerdict;
	}

	/** @return the verdict as worded on the attempt board card, empty until it is given */
	protected String getVerdictText() {
		if (this.juryVerdict == null) {
			return "";
		}
		if (this.juryVerdict && this.verdictNewRecord) {
			return Translator.translate("Scoreboard.NewRecord");
		}
		return Translator.translate(this.juryVerdict ? "JuryDialog.GoodLiftLabel" : "JuryDialog.BadLiftLabel");
	}

	/** @return the reason for the verdict, empty when none is shown */
	protected String getVerdictRule() {
		return this.juryVerdict != null && this.verdictRule != null ? this.verdictRule : "";
	}

	/** Keep the confirmation or reversal status, which the decision section does not carry. */
	@Override
	protected void afterSlaveJuryNotification(UIEvent.JuryNotification e) {
		JuryDeliberationEventType type = e.getDeliberationEventType();
		if (!e.isWaitForAnnouncer()
		        && (type == JuryDeliberationEventType.GOOD_LIFT || type == JuryDeliberationEventType.BAD_LIFT)) {
			this.verdictStatusKey = e.getReversalStatusKey();
			this.verdictNewRecord = e.getNewRecord();
			requestPublish();
		}
		super.afterSlaveJuryNotification(e);
	}

	/** @return the outcome of the reviewed lift: the jury verdict when given, else the referees' decision */
	protected Boolean getReviewOutcome() {
		return this.juryVerdict != null ? this.juryVerdict : this.refereeGood;
	}

	/**
	 * @return the reviewed lift, counted from 0 like the attempts done: the lift is not recorded yet while a decision
	 *         shown immediately waits for its commit
	 */
	protected int getReviewedLiftIndex(FieldOfPlay fop) {
		Athlete athlete = this.reviewedAthlete;
		int done = athlete.getAttemptsDone();
		Athlete current = fop != null ? fop.getCurAthlete() : null;
		boolean pending = fop != null && fop.isDecisionCommitPending() && current != null
		        && Objects.equals(current.getId(), athlete.getId());
		return Math.max(0, pending ? done : done - 1);
	}

	/**
	 * @return true when the votes on the lift stay shown until the Chair calls for votes: a jury with the seven-person
	 *         panel or the automatic stop option. The review then starts once all the jurors have voted.
	 */
	private static boolean votesKeptForReview(FieldOfPlay fop) {
		return fop != null && fop.getJurySize() > 0 && fop.isVoteCallExplicit();
	}

	/** The votes recorded on the reviewed lift before any review, null when none were. */
	private LiftVotes.Votes originalCall(FieldOfPlay fop) {
		LiftVotes.LiftVote lift = LiftVotes.orEmpty(this.reviewedAthlete.getLiftVotes())
		        .lift(getReviewedLiftIndex(fop) + 1);
		return lift != null ? lift.initial() : null;
	}

	/** The reviewed decision as the platform keeps it, for a decision whose votes are not recorded. */
	private ArrayNode reviewedDecisionLights(FieldOfPlay fop) {
		ArrayNode states = JsonUtils.array();
		Athlete underReview = fop != null ? fop.getAthleteUnderReview() : null;
		if (underReview == null || !Objects.equals(underReview.getId(), this.reviewedAthlete.getId())) {
			return states;
		}
		Boolean[] decisions = fop.getReviewedLiftRefereeDecision();
		if (decisions == null || decisions.length < 3) {
			return states;
		}
		InputKind inputKind = fop.getReviewedLiftInputKind();
		if (inputKind == InputKind.ANNOUNCER_ENTRY || inputKind == InputKind.SOLO_INPUT) {
			states.add(lightState(decisions[1]));
		} else {
			states.add(lightState(decisions[0]));
			states.add(lightState(decisions[1]));
			states.add(lightState(decisions[2]));
		}
		return states;
	}

	/** @return the weight of the reviewed lift */
	protected Integer getReviewedWeight(int liftIndex) {
		Integer actual = this.reviewedAthlete.getActualLiftOrNull(liftIndex + 1);
		if (actual != null && actual != 0) {
			return Math.abs(actual);
		}
		return this.reviewedAthlete.getNextAttemptRequestedWeight();
	}

	/** The state machine is fed only with real decisions; a cleared decision carries none. */
	protected void forwardDecision(UIEvent.Decision e) {
		if (e.decision != null) {
			afterSlaveDecision(e);
		}
	}

	// ------------------------------------------------------------------------
	// Attempt board timing
	// ------------------------------------------------------------------------

	/** The decision display ended: without a jury the attempt board goes to the current athlete. */
	@Subscribe
	public void lowerThirdDecisionReset(UIEvent.DecisionReset e) {
		UIEventProcessor.uiAccess(this, this.uiEventBus, e, () -> {
			FieldOfPlay fop = getFop();
			if (fop == null || !fop.isReviewDisplayHeld()) {
				decisionDisplayDone();
			}
		});
	}

	/** The review display held for the jury ended: the attempt board goes back to the competition flow. */
	@Subscribe
	public void lowerThirdReviewDisplayDone(UIEvent.ReviewDisplayDone e) {
		UIEventProcessor.uiAccess(this, this.uiEventBus, e, () -> decisionDisplayDone());
	}

	/**
	 * A verdict stays as long as the attempt board's verdict card; a decision has no time limit of its own, the
	 * platform events above end it.
	 */
	@Override
	public void scheduleReviewTimeout() {
		if (this.juryVerdict != null) {
			scheduleReviewTimeout(Competition.juryOutcomeCardDuration);
		} else {
			cancelReviewTimeout();
		}
	}

	// ------------------------------------------------------------------------
	// DecisionSectionRenderer: keep what is painted, then publish once
	// ------------------------------------------------------------------------

	@Override
	public void reviewStageChanged() {
		requestPublish();
	}

	@Override
	public void renderReadyClock() {
		super.renderReadyClock();
		this.reviewShown = false;
		this.reviewedAthlete = null;
		this.reviewStarted = false;
		requestPublish();
	}

	@Override
	public void renderAthleteUnderReview(Athlete athlete) {
		super.renderAthleteUnderReview(athlete);
		this.reviewShown = true;
		this.reviewedAthlete = athlete;
		requestPublish();
	}

	@Override
	public void renderRefereeLights(DecisionBlockState.RefLights lights) {
		super.renderRefereeLights(lights);
		ArrayNode states = JsonUtils.array();
		if (lights != null) {
			if (lights.singleRef()) {
				states.add(lightState(lights.ref2() != null ? lights.ref2() : lights.good()));
			} else {
				states.add(lightState(lights.ref1()));
				states.add(lightState(lights.ref2()));
				states.add(lightState(lights.ref3()));
			}
		}
		this.refereeLights = states;
		this.refereeGood = lights != null ? lights.good() : null;
		requestPublish();
	}

	@Override
	public void renderEmptyRefereeLights() {
		super.renderEmptyRefereeLights();
		this.refereeLights = JsonUtils.array();
		requestPublish();
	}

	@Override
	public void renderVotedRefereeLights(boolean[] voted) {
		super.renderVotedRefereeLights(voted);
		this.refereeLights = votedStates(voted);
		requestPublish();
	}

	@Override
	public void renderJuryCircles(Boolean[] votes, int jurySize) {
		super.renderJuryCircles(votes, jurySize);
		this.juryLights = juryCircleStates(votes, jurySize);
		requestPublish();
	}

	@Override
	public void renderVotedJuryCircles(boolean[] voted) {
		super.renderVotedJuryCircles(voted);
		this.juryLights = votedStates(voted);
		requestPublish();
	}

	@Override
	public void renderNoJuryCircles() {
		super.renderNoJuryCircles();
		this.juryLights = JsonUtils.array();
		requestPublish();
	}

	@Override
	public void renderJuryMessage(JuryDeliberationEventType type) {
		super.renderJuryMessage(type);
		this.juryLabel = juryMessageText(type);
		this.juryVerdict = null;
		this.reviewStarted = true;
		requestPublish();
	}

	@Override
	public void renderJuryVerdict(boolean good, String rule) {
		super.renderJuryVerdict(good, rule);
		this.juryLabel = juryVerdictText(good, rule);
		this.juryVerdict = good;
		this.verdictRule = rule;
		requestPublish();
	}

	@Override
	public void renderNoJuryMessage() {
		super.renderNoJuryMessage();
		this.juryLabel = "";
		this.juryVerdict = null;
		this.reviewStarted = false;
		requestPublish();
	}

	/**
	 * One state machine transition paints several pieces: publish once, before the response. Outside a UI access
	 * (page not attached yet) nothing is published; attaching publishes the board.
	 */
	private void requestPublish() {
		if (this.publishPending) {
			return;
		}
		UI ui = getUI().orElse(null);
		if (ui == null) {
			return;
		}
		this.publishPending = true;
		ui.beforeClientResponse(this, context -> {
			this.publishPending = false;
			republish();
		});
	}

	private static String lightState(Boolean decision) {
		return decision == null ? "empty" : decision ? "white" : "red";
	}

	private static ArrayNode votedStates(boolean[] voted) {
		ArrayNode states = JsonUtils.array();
		if (voted != null) {
			for (boolean v : voted) {
				states.add(v ? "voted" : "empty");
			}
		}
		return states;
	}
}
