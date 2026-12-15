package app.owlcms.tests;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;

import org.junit.Test;
import org.junit.experimental.categories.Category;

import app.owlcms.audit.AuditActor;
import app.owlcms.audit.AuditLog;
import app.owlcms.components.elements.DecisionElementState;
import app.owlcms.data.athlete.Athlete;
import app.owlcms.data.config.FeatureSwitch;
import app.owlcms.fieldofplay.CountdownType;
import app.owlcms.fieldofplay.FOPEvent;
import app.owlcms.fieldofplay.FOPState;
import app.owlcms.uievents.BreakType;
import app.owlcms.uievents.JuryDeliberationEventType;
import app.owlcms.uievents.ReviewLabels;
import app.owlcms.uievents.UIEvent;

/**
 * Seven-person Adjudication Panel (IWF TCRR 2026, 7.5.7): a four-member jury with Video Playback, the
 * referees and the jury vote together on a review.
 *
 * See compliance/SEVEN_PERSON_ADJUDICATION.md (design and remaining work).
 */
@Category(SlowCategory.class)
public class SevenPersonAdjudicationTest extends JuryReviewFixture {

	// ---------------------------------------------------------------- configuration

	@Test
	public void challengeIsOnWhenTheRefereesGiveNoLiftAndOffOnceTheLiftIsReviewed() {
		assertFalse("no lift yet", this.fop.isChallengeAllowed());
		lift(R, R, W);
		assertTrue("the referees' majority is red", this.fop.isChallengeAllowed());
		juryVotes(W, W, R, R);
		assertTrue("the panel keeps the No Lift: no review", this.fop.isChallengeAllowed());

		post(new FOPEvent.BreakStarted(BreakType.CHALLENGE, CountdownType.INDEFINITE, 0, null, true, new Object()));
		assertFalse("not during the review", this.fop.isChallengeAllowed());
		callForVotes();
		reviewVotes(R, R, W);
		juryVotes(W, R, W, W);
		post(new FOPEvent.JuryDecision(this.fop.getAthleteUnderReview(), new Object(), R, true, 1, true));
		assertFalse("the panel's result cannot be challenged", this.fop.isChallengeAllowed());
	}

	@Test
	public void reviewRecordsNameTheAttemptUnderReview() throws Exception {
		this.fop.setName("review-audit-" + UUID.randomUUID());
		lift(R, R, W);
		juryVotes(W, W, R, R);
		post(new FOPEvent.BreakStarted(BreakType.CHALLENGE, CountdownType.INDEFINITE, 0, null, true, new Object()));
		callForVotes();
		reviewVotes(R, R, W);
		juryVotes(W, R, W, W);
		// the Chair cancels the result and the panel votes again
		post(new FOPEvent.PanelVoteCancelled(new Object()));
		callForVotes();
		reviewVotes(R, R, W);
		juryVotes(R, R, W, W);
		this.fop.fopEventPost(new FOPEvent.JuryDecision(this.fop.getAthleteUnderReview(), new Object(), R, true, null, true),
		        AuditActor.device("JURY_BOX", null, "jurybox"));
		post(new FOPEvent.JuryResume(new Object()));

		Path log = AuditLog.openFiles().stream()
		        .filter(path -> path.getFileName().toString().startsWith(this.fop.getName() + "_"))
		        .findFirst().orElseThrow();
		List<String[]> lines = Files.readAllLines(log).stream()
		        .map(line -> line.split(" \\| "))
		        .filter(columns -> columns.length > 6)
		        .toList();
		List<String[]> review = lines.stream()
		        .filter(columns -> columns[3].trim().startsWith("jury.") || columns[3].trim().equals("break.start")
		                || columns[3].trim().equals("referee.vote"))
		        .toList();
		List<String[]> results = review.stream().filter(columns -> columns[3].trim().equals("jury.result")).toList();
		assertTrue("the jury decision is recorded with the station that entered it", review.stream()
		        .anyMatch(columns -> columns[3].trim().equals("jury.decision") && columns[2].trim().equals("JURY_BOX")));
		assertTrue("the Resume is recorded",
		        review.stream().anyMatch(columns -> columns[3].trim().equals("jury.resume")));
		assertEquals("the decision, then two review votes", 9,
		        review.stream().filter(columns -> columns[3].trim().equals("referee.vote")).count());
		assertEquals("one result per vote", 2, results.size());
		assertTrue(results.get(0)[7], results.get(0)[7].contains("decision=\"GOOD LIFT\""));
		assertTrue(results.get(0)[7], results.get(0)[7].contains("vote=1"));
		assertTrue(results.get(1)[7], results.get(1)[7].contains("decision=\"NO LIFT\""));
		assertTrue(results.get(1)[7], results.get(1)[7].contains("vote=2"));
		for (String[] columns : review) {
			assertEquals(String.join(" | ", columns), this.athlete.getFullName(), columns[4].trim());
			assertEquals(String.join(" | ", columns), groupA.getName(), columns[5].trim());
			assertEquals(String.join(" | ", columns), "SN1", columns[6].trim());
		}
	}

	@Test
	public void aGoodLiftCannotBeChallenged() {
		lift(W, W, R);
		assertFalse(this.fop.isChallengeAllowed());
	}

	@Test
	public void theAutomaticReviewTurnsChallengeOff() {
		lift(R, R, W);
		assertTrue(this.fop.isChallengeAllowed());
		juryVotes(W, W, W, W);
		assertPanelReviewBreak();
		assertFalse("the automatic review deals with the lift", this.fop.isChallengeAllowed());
	}

	@Test
	public void votesFromAFifthJuryStationAreIgnored() {
		post(new FOPEvent.JuryMemberDecisionUpdate(new Object(), 4, R));
		assertNull(this.fop.getJuryMemberDecision()[4]);
		post(new FOPEvent.JuryMemberDecisionUpdate(new Object(), 3, R));
		assertEquals(Boolean.FALSE, this.fop.getJuryMemberDecision()[3]);
	}

	// ---------------------------------------------------------------- phase A: the lift

	@Test
	public void panelAgreesWithTheReferees() {
		lift(W, W, W);
		assertTrue("jury votes are awaited", this.fop.isPanelVotePending());
		juryVotes(W, W, R, R); // 2-2 jury split: the referees' decision stands
		assertFalse(this.fop.isPanelVotePending());
		assertEquals(FOPState.CURRENT_ATHLETE_DISPLAYED, this.fop.getState());
		assertGoodLift(true);
	}

	@Test
	public void panelMajorityOppositeStopsTheCompetition() {
		lift(W, W, W);
		juryVotes(R, R, R, R);
		assertPanelReviewBreak();
		assertTrue("Adjudication Panel Review notification",
		        this.recorder.await(this.recorder.notifications, n -> n.isPanelReview()));
		assertEquals("the jury votes that caused the review are kept", Boolean.FALSE,
		        this.fop.getJuryMemberDecision()[3]);
		post(new FOPEvent.SummonReferee(new Object(), 0));
		assertTrue("Summon All on the jury device calls the vote",
		        this.recorder.await(this.recorder.voteCalls, c -> c.getRef() == 0));
		assertTrue("the referees are summoned only by the vote call", this.recorder.summons.isEmpty());
		assertFalse("no referee call is announced",
		        this.recorder.notifications.stream()
		                .anyMatch(n -> n.getDeliberationEventType() == JuryDeliberationEventType.CALL_REFEREES));
	}

	@Test
	public void competitionFlowDoesNotWaitForTheJury() {
		lift(W, W, W);
		assertEquals("the announcer moves to the next athlete", FOPState.CURRENT_ATHLETE_DISPLAYED,
		        this.fop.getState());
		assertTrue("the next clock waits for the jury", this.fop.isJuryVotesAwaited());
		juryVotes(W, W, W, W);
		assertFalse(this.fop.isJuryVotesAwaited());
		assertEquals(FOPState.CURRENT_ATHLETE_DISPLAYED, this.fop.getState());
	}

	@Test
	public void attemptBoardsStayOnTheAthleteUnderReviewUntilTheNextClock() {
		lift(W, W, W);
		assertTrue("the boards wait for the jury", this.fop.isReviewDisplayHeld());
		juryVotes(W, W, W, W);
		assertTrue("the complete votes stay visible", this.fop.isReviewDisplayHeld());
		assertFalse(reviewDisplayDone());

		post(new FOPEvent.TimeStarted(new Object()));
		assertEquals(FOPState.TIME_RUNNING, this.fop.getState());
		assertFalse(this.fop.isReviewDisplayHeld());
		assertTrue("the boards are told", awaitCondition(this::reviewDisplayDone));
	}

	@Test
	public void refusedClockStartKeepsTheReviewDisplayAndTheOverrideEndsIt() {
		lift(W, W, W);
		post(new FOPEvent.TimeStarted(new Object()));
		assertEquals("the next clock is refused", FOPState.CURRENT_ATHLETE_DISPLAYED, this.fop.getState());
		assertTrue(this.fop.isReviewDisplayHeld());

		post(new FOPEvent.TimeStarted(new Object(), true));
		assertEquals(FOPState.TIME_RUNNING, this.fop.getState());
		assertFalse(this.fop.isReviewDisplayHeld());
		assertTrue("the boards are told", awaitCondition(this::reviewDisplayDone));
	}

	@Test
	public void deliberationTakesOverTheReviewDisplay() {
		lift(W, W, R);
		assertTrue(this.fop.isReviewDisplayHeld());
		post(new FOPEvent.BreakStarted(BreakType.JURY, CountdownType.INDEFINITE, 0, null, true, new Object()));
		assertEquals(FOPState.BREAK, this.fop.getState());
		assertFalse(this.fop.isReviewDisplayHeld());
		settledEvents();
		assertFalse("no reset that could wipe the review display", reviewDisplayDone());
	}

	@Test
	public void otherBreaksEndTheReviewDisplay() {
		lift(W, W, R);
		assertTrue(this.fop.isReviewDisplayHeld());
		post(new FOPEvent.BreakStarted(BreakType.TECHNICAL, CountdownType.INDEFINITE, 0, null, true, new Object()));
		assertEquals(FOPState.BREAK, this.fop.getState());
		assertFalse(this.fop.isReviewDisplayHeld());
		assertTrue("the boards are told", awaitCondition(this::reviewDisplayDone));
	}

	@Test
	public void reviewStartsWhenTheLastJuryVoteArrives() {
		lift(W, W, W);
		juryVotes(R, R, R, R);
		assertPanelReviewBreak();
	}

	@Test
	public void chairDeliberationDealsWithABrokenJuryBox() {
		lift(W, W, R);
		// jury box 1 does not work
		juryVote(1, R);
		juryVote(2, R);
		juryVote(3, R);
		assertEquals(FOPState.CURRENT_ATHLETE_DISPLAYED, this.fop.getState());
		assertTrue("the missing jury vote is awaited", this.fop.isJuryVotesAwaited());
		post(new FOPEvent.BreakStarted(BreakType.JURY, CountdownType.INDEFINITE, 0, null, true, new Object()));
		assertTrue("the Chair's deliberation starts", this.recorder.await(this.recorder.notifications,
		        n -> n.getDeliberationEventType() == JuryDeliberationEventType.START_DELIBERATION));
		assertEquals(FOPState.BREAK, this.fop.getState());
		assertEquals(BreakType.JURY, this.fop.getBreakType());
		assertEquals("the votes on the lift are kept", Boolean.FALSE, this.fop.getJuryMemberDecision()[1]);

		// the vote never completes without jury box 1: the Chair gives the decision
		callForVotes();
		reviewVotes(R, R, R);
		juryVote(1, R);
		juryVote(2, R);
		juryVote(3, R);
		assertNull("no result: the vote is incomplete", this.fop.getPanelVoteMajority());
		post(new FOPEvent.JuryRuleRequest(new Object(), false));
		assertTrue(this.recorder.await(this.recorder.ruleRequests, r -> !r.isCancelled() && !r.isForVote()));
		post(new FOPEvent.JuryDecision(this.fop.getAthleteUnderReview(), new Object(), R, true, 1, true));
		UIEvent.JuryNotification verdict = awaitVerdict();
		assertEquals(JuryDeliberationEventType.BAD_LIFT, verdict.getDeliberationEventType());
		assertTrue("not the result of a vote", verdict.isChairEntered());
		assertGoodLift(false);
	}

	@Test
	public void clockStartIsRefusedUntilTheSupervisorOverrides() {
		lift(W, W, W);
		juryVotes(W, W, W);
		post(new FOPEvent.TimeStarted(new Object()));
		assertEquals(FOPState.CURRENT_ATHLETE_DISPLAYED, this.fop.getState());
		assertTrue("the deciding console is asked",
		        this.recorder.await(this.recorder.pending, p -> p.isPending()));

		post(new FOPEvent.TimeStarted(new Object(), true));
		assertEquals(FOPState.TIME_RUNNING, this.fop.getState());
		assertFalse(this.fop.isPanelVotePending());
		assertNull("incomplete jury votes are discarded", this.fop.getJuryMemberDecision()[0]);
		assertTrue("the consoles are told", this.recorder.await(this.recorder.pending, p -> !p.isPending()));
	}

	@Test
	public void clockStartOverrideWorksWhenNoJurorHasVoted() {
		lift(W, W, W);
		post(new FOPEvent.TimeStarted(new Object()));
		assertEquals("the next clock is refused", FOPState.CURRENT_ATHLETE_DISPLAYED, this.fop.getState());
		post(new FOPEvent.TimeStarted(new Object(), true));
		assertEquals(FOPState.TIME_RUNNING, this.fop.getState());
	}

	@Test
	public void startPressedAgainWithinTheReflexDelayIsRefused() {
		this.fop.setClockStartRepeatDelayForTests(60_000);
		lift(W, W, W);
		juryVotes(W, W, W);
		post(new FOPEvent.TimeStarted(new Object()));
		post(new FOPEvent.TimeStarted(new Object()));
		assertEquals("a reflex press does not start the clock", FOPState.CURRENT_ATHLETE_DISPLAYED,
		        this.fop.getState());
		assertTrue(this.fop.isJuryVotesAwaited());
		assertTrue(this.recorder.await(this.recorder.pending, UIEvent.JuryVotesPending::isPending));
		assertEquals("the consoles are told once", 1,
		        this.recorder.pending.stream().filter(UIEvent.JuryVotesPending::isPending).count());
	}

	// ---------------------------------------------------------------- phase B: the review vote

	@Test
	public void reviewVoteConfirmsTheGoodLift() {
		reviewAfterLift(W, W, W);
		callForVotes();
		assertTrue(this.fop.isPanelVoteOpen());
		assertTrue("referee devices re-arm and buzz", this.recorder.await(this.recorder.voteCalls, c -> c.getRef() == 0));
		assertNull("jury votes are cleared for the review vote", this.fop.getJuryMemberDecision()[0]);

		reviewVotes(W, W, W);
		juryVotes(W, W, W);
		assertEquals(FOPState.BREAK, this.fop.getState());
		assertTrue(this.recorder.await(this.recorder.updates, u -> u.getVoted()[5]));
		assertFalse("votes stay hidden until all seven are in",
		        this.recorder.updates.stream().anyMatch(UIEvent.PanelVoteUpdate::isComplete));

		juryVote(3, R);
		assertTrue("jury displays reveal when the seventh vote arrives",
		        this.recorder.await(this.recorder.updates,
		                u -> u.isComplete() && !u.isPublicReveal()));
		assertResultWaitsForTheChair();
		confirmGoodLift();
		UIEvent.JuryNotification verdict = awaitVerdict();
		assertTrue("the decision is flagged as revealed when applied",
		        this.recorder.await(this.recorder.updates, UIEvent.PanelVoteUpdate::isPublicReveal));
		assertEquals(JuryDeliberationEventType.GOOD_LIFT, verdict.getDeliberationEventType());
		assertFalse("decided by the panel", verdict.isChairEntered());
		assertFalse("shown without waiting for the Speaker", verdict.isWaitForAnnouncer());
		assertEquals("the break ends by itself", FOPState.CURRENT_ATHLETE_DISPLAYED, this.fop.getState());
		assertGoodLift(true);
	}

	@Test
	public void clockStartIsRefusedWhileTheJuryDecisionCardIsShown() {
		reviewAfterLift(W, W, W);
		callForVotes();
		reviewVotes(W, W, W);
		juryVotes(W, W, W, W);
		confirmGoodLift();
		awaitVerdict();
		// the test timers fire at once: the FOP has already resumed lifting, but the attempt boards still show
		// the jury decision card for 5 s
		assertEquals(FOPState.CURRENT_ATHLETE_DISPLAYED, this.fop.getState());
		this.recorder.errors.clear();
		post(new FOPEvent.TimeStarted(new Object()));
		assertEquals("the clock does not start while the card is shown", FOPState.CURRENT_ATHLETE_DISPLAYED,
		        this.fop.getState());
		assertTrue("the timekeeper is told", this.recorder.await(this.recorder.errors, n -> true));

		// an explicit Resume ends the decision cycle
		post(new FOPEvent.JuryResume(new Object()));
		post(new FOPEvent.TimeStarted(new Object()));
		assertEquals("the clock starts after the Resume", FOPState.TIME_RUNNING, this.fop.getState());
	}

	// ---------------------------------------------------------------- clock start in each phase of the review

	@Test
	public void clockStartIsRefusedDuringTheReviewBreakBeforeTheVote() {
		reviewAfterLift(W, W, W);
		assertClockStartRefused("Phase B, video review in progress", FOPState.BREAK);
		assertTrue("the vote can still be called", this.fop.isPanelVoteCallable());
	}

	@Test
	public void clockStartIsRefusedWhileTheReviewVoteIsOpen() {
		reviewAfterLift(W, W, W);
		callForVotes();
		reviewVotes(R, R);
		juryVotes(R, R);
		assertClockStartRefused("Phase B, vote open", FOPState.BREAK);
		assertTrue("the vote stays open", this.fop.isPanelVoteOpen());
		assertEquals("the votes received are kept", Boolean.FALSE, this.fop.getReviewRefereeDecision()[0]);
	}

	@Test
	public void clockStartIsRefusedWhileTheNoLiftRuleIsAwaited() {
		reviewAfterLift(W, W, W);
		callForVotes();
		reviewVotes(R, R, R);
		juryVotes(R, R, R, R);
		assertTrue(this.recorder.await(this.recorder.updates, u -> Boolean.FALSE.equals(u.getMajority())));
		assertClockStartRefused("Phase B, No Lift waiting for the rule", FOPState.BREAK);
		assertTrue("the vote is still open for the Chair's rule", this.fop.isPanelVoteOpen());
	}

	@Test
	public void clockStartIsRefusedWhileTheNoLiftCardIsShown() {
		reviewAfterLift(W, W, W);
		callForVotes();
		reviewVotes(R, R, R);
		juryVotes(R, R, R, R);
		post(new FOPEvent.JuryDecision(this.fop.getAthleteUnderReview(), new Object(), R, true, 5));
		awaitVerdict();
		assertEquals(FOPState.CURRENT_ATHLETE_DISPLAYED, this.fop.getState());
		assertTrue(this.fop.isJuryDecisionCardShown());
		assertClockStartRefused("Phase C, No Lift card shown", FOPState.CURRENT_ATHLETE_DISPLAYED);

		post(new FOPEvent.JuryResume(new Object()));
		assertFalse("Resume ends the cycle", this.fop.isJuryDecisionCardShown());
		post(new FOPEvent.TimeStarted(new Object()));
		assertEquals(FOPState.TIME_RUNNING, this.fop.getState());
	}

	@Test
	public void clockStartIsAcceptedOnceTheCardHasExpired() {
		reviewAfterLift(W, W, W);
		callForVotes();
		reviewVotes(W, W, W);
		juryVotes(W, W, W, W);
		confirmGoodLift();
		awaitVerdict();
		assertTrue(this.fop.isJuryDecisionCardShown());
		this.fop.expireJuryDecisionCardForTests();
		this.recorder.errors.clear();
		post(new FOPEvent.TimeStarted(new Object()));
		assertEquals("the clock starts once the card is gone", FOPState.TIME_RUNNING, this.fop.getState());
		assertTrue("no refusal", this.recorder.errors.isEmpty());
	}

	@Test
	public void reviewVoteReversesToNoLiftWithTheChairsRule() {
		reviewAfterLift(W, W, R);
		// the Referee call button of the jury box requests the new decision
		post(new FOPEvent.SummonReferee(new Object(), 0));
		assertTrue(this.fop.isPanelVoteOpen());
		reviewVotes(R, R, R);
		juryVotes(R, R, R, R);
		assertEquals("a No Lift waits for the technical rule", FOPState.BREAK, this.fop.getState());
		assertTrue("jury displays reveal when the last vote arrives",
		        this.recorder.await(this.recorder.updates,
		                u -> u.isComplete() && !u.isPublicReveal()));
		assertFalse("the decision is not flagged as revealed before the rule is given",
		        this.recorder.updates.stream().anyMatch(UIEvent.PanelVoteUpdate::isPublicReveal));

		post(new FOPEvent.JuryDecision(this.fop.getAthleteUnderReview(), new Object(), R, true, 3));
		assertTrue("the decision is flagged as revealed with the rule",
		        this.recorder.await(this.recorder.updates, UIEvent.PanelVoteUpdate::isPublicReveal));
		UIEvent.JuryNotification verdict = awaitVerdict();
		assertEquals(JuryDeliberationEventType.BAD_LIFT, verdict.getDeliberationEventType());
		assertEquals(Integer.valueOf(3), verdict.getReasonCode());
		assertFalse(verdict.isChairEntered());
		assertFalse(verdict.isWaitForAnnouncer());
		assertEquals(FOPState.CURRENT_ATHLETE_DISPLAYED, this.fop.getState());
		assertGoodLift(false);
	}

	@Test
	public void noLiftButtonAfterANoLiftVoteIsTheVotesDecision() {
		reviewAfterLift(W, W, R);
		callForVotes();
		reviewVotes(R, R, R);
		juryVotes(R, R, R, R);
		assertEquals("a No Lift waits for the technical rule", FOPState.BREAK, this.fop.getState());
		int resetsBefore = this.recorder.displayResets.size();

		// the Chair closed the rule dialog, then used the No Lift button to give the rule
		post(new FOPEvent.JuryDecision(this.fop.getAthleteUnderReview(), new Object(), R, true, 3, true));
		UIEvent.JuryNotification verdict = awaitVerdict();
		assertFalse("the decision of the vote is not marked as entered by the Chair", verdict.isChairEntered());
		assertEquals("the votes are not cleared", resetsBefore, this.recorder.displayResets.size());
		assertTrue("the vote is revealed with the decision",
		        this.recorder.await(this.recorder.updates, UIEvent.PanelVoteUpdate::isPublicReveal));
		assertGoodLift(false);
	}

	@Test
	public void goodLiftButtonAgainstANoLiftVoteIsFlagged() {
		reviewAfterLift(W, W, R);
		callForVotes();
		reviewVotes(R, R, R);
		juryVotes(R, R, R, R);
		post(new FOPEvent.JuryDecision(this.fop.getAthleteUnderReview(), new Object(), W, true, null, true));
		UIEvent.JuryNotification verdict = awaitVerdict();
		assertTrue("Jury Chair Decision Against the Vote", verdict.isAgainstVote());
		assertFalse("not the informational trace", verdict.isChairEntered());
		assertFalse("the votes are cleared", this.recorder.displayResets.isEmpty());
		assertGoodLift(true);
	}

	@Test
	public void chairOverrideIsMarkedAndAppliedWithoutTheSpeaker() {
		reviewAfterLift(W, W, W);
		callForVotes();
		reviewVotes(R);
		Athlete underReview = this.fop.getAthleteUnderReview();
		// the Chair uses the No Lift button while the review vote is in progress
		post(new FOPEvent.JuryDecision(underReview, new Object(), R, true, 2, true));
		assertFalse("the vote is closed", this.fop.isPanelVoteOpen());
		assertTrue("the review vote is abandoned", this.recorder.updates.stream()
		        .anyMatch(u -> !u.isOpen() && !u.isComplete()));
		assertFalse("the jury displays are cleared", this.recorder.displayResets.isEmpty());
		for (Boolean vote : this.fop.getJuryMemberDecision()) {
			assertNull("the jury votes are cleared", vote);
		}
		UIEvent.JuryNotification verdict = awaitVerdict();
		assertTrue("Jury Chair Entered Decision", verdict.isChairEntered());
		assertFalse("the vote was incomplete", verdict.isAgainstVote());
		assertFalse("the Speaker is only informed", verdict.isWaitForAnnouncer());
		assertEquals(Integer.valueOf(2), verdict.getReasonCode());
		assertEquals(FOPState.CURRENT_ATHLETE_DISPLAYED, this.fop.getState());
		assertGoodLift(false);
	}

	@Test
	public void recallBuzzesOneRefereeWithoutClearingVotes() {
		reviewAfterLift(W, W, W);
		callForVotes();
		reviewVotes(R);
		post(new FOPEvent.SummonReferee(new Object(), 2));
		assertTrue(this.recorder.await(this.recorder.voteCalls, c -> c.getRef() == 2));
		assertEquals(Boolean.FALSE, this.fop.getReviewRefereeDecision()[0]);
		assertTrue(this.fop.isPanelVoteOpen());
	}

	@Test
	public void cancelledVoteKeepsTheBreak() {
		reviewAfterLift(W, W, W);
		callForVotes();
		reviewVotes(R, R);
		juryVotes(R);
		post(new FOPEvent.PanelVoteCancelled(new Object()));
		assertFalse(this.fop.isPanelVoteOpen());
		assertEquals(FOPState.BREAK, this.fop.getState());
		assertNull(this.fop.getReviewRefereeDecision()[0]);
		assertNull(this.fop.getJuryMemberDecision()[0]);
		callForVotes();
		assertTrue("the vote can be called again", this.fop.isPanelVoteOpen());
	}

	@Test
	public void completedVoteIsLocked() {
		reviewAfterLift(W, W, W);
		callForVotes();
		reviewVotes(W, W, W);
		juryVotes(W, W, W, W);
		assertResultWaitsForTheChair();
		juryVote(0, R);
		reviewVotes(R);
		assertEquals("a changed jury vote is ignored", Boolean.TRUE, this.fop.getJuryMemberDecision()[0]);
		assertEquals("a changed referee vote is ignored", Boolean.TRUE, this.fop.getReviewRefereeDecision()[0]);
		assertEquals(Boolean.TRUE, this.fop.getPanelVoteMajority());
	}

	@Test
	public void cancelVoteResultClearsEverythingAndAllowsANewVote() {
		reviewAfterLift(W, W, W);
		callForVotes();
		reviewVotes(R, R, R);
		juryVotes(R, R, R, R);
		assertTrue(this.recorder.await(this.recorder.ruleRequests, r -> r.isForVote() && !r.isCancelled()));
		int resetsBefore = this.recorder.displayResets.size();

		// the jury says a vote was entered by mistake
		post(new FOPEvent.PanelVoteCancelled(new Object()));
		assertFalse(this.fop.isPanelVoteOpen());
		assertNull(this.fop.getPanelVoteMajority());
		assertEquals(FOPState.BREAK, this.fop.getState());
		assertTrue("the rule dialog is withdrawn", this.recorder.await(this.recorder.ruleRequests,
		        UIEvent.JuryRuleRequired::isCancelled));
		assertTrue("the displays and devices are cleared",
		        this.recorder.await(this.recorder.displayResets, r -> this.recorder.displayResets.size() > resetsBefore));
		assertNoDecision();

		// the new vote gives the other result
		callForVotes();
		reviewVotes(W, W, W);
		juryVotes(W, W, W, W);
		assertResultWaitsForTheChair();
		confirmGoodLift();
		assertFalse(awaitVerdict().isChairEntered());
		assertGoodLift(true);
	}

	@Test
	public void deliberationIsIgnoredInAnAdjudicationPanelReview() {
		reviewAfterLift(W, W, W);
		post(new FOPEvent.BreakStarted(BreakType.JURY, CountdownType.INDEFINITE, 0, null, true, new Object()));
		post(new FOPEvent.BreakStarted(BreakType.CHALLENGE, CountdownType.INDEFINITE, 0, null, true, new Object()));
		assertEquals(BreakType.JURY, this.fop.getBreakType());
		assertTrue("still the Adjudication Panel Review", this.fop.isPanelReview());
		assertFalse("no vote is called", this.fop.isPanelVoteOpen());
		assertTrue("no vote call", this.recorder.voteCalls.isEmpty());
		assertEquals("the jury votes are kept", Boolean.FALSE, this.fop.getJuryMemberDecision()[0]);
		assertFalse("not renamed", this.recorder.notifications.stream().anyMatch(UIEvent.JuryNotification::isRelabel));
	}

	@Test
	public void deliberationRenamesAChallengeWithVideo() {
		lift(R, R, W);
		juryVotes(R, R, R, R);
		post(new FOPEvent.BreakStarted(BreakType.CHALLENGE, CountdownType.INDEFINITE, 0, null, true, new Object()));
		assertEquals(BreakType.CHALLENGE, this.fop.getBreakType());
		post(new FOPEvent.BreakStarted(BreakType.JURY, CountdownType.INDEFINITE, 0, null, true, new Object()));
		assertEquals("renamed", BreakType.JURY, this.fop.getBreakType());
		assertTrue(this.recorder.await(this.recorder.notifications,
		        n -> n.isRelabel() && n.getDeliberationEventType() == JuryDeliberationEventType.START_DELIBERATION));
		assertFalse("no vote until it is called", this.fop.isPanelVoteOpen());
		assertTrue("no vote call", this.recorder.voteCalls.isEmpty());
		assertEquals("the lift's votes stay", Boolean.FALSE, this.fop.getJuryMemberDecision()[0]);
		assertNotNull("the lift's votes are shown", this.fop.getPanelReviewInitialVotes());
	}

	@Test
	public void chairDeliberationOnThePanelKeepsTheLightsUntilTheVote() {
		lift(W, W, W);
		juryVotes(W, W, W, W);
		assertEquals("the panel agrees: lifting goes on", FOPState.CURRENT_ATHLETE_DISPLAYED, this.fop.getState());
		post(new FOPEvent.BreakStarted(BreakType.JURY, CountdownType.INDEFINITE, 0, null, true, new Object()));
		assertEquals(BreakType.JURY, this.fop.getBreakType());
		assertFalse("no vote until it is called", this.fop.isPanelVoteOpen());
		assertTrue("no vote call", this.recorder.voteCalls.isEmpty());
		assertEquals("the votes on the lift stay", Boolean.TRUE, this.fop.getJuryMemberDecision()[0]);
		assertNotNull("the votes on the lift are shown", this.fop.getPanelReviewInitialVotes());
		assertEquals("the referees' lights stay", Boolean.TRUE, this.fop.getRefereeDecision()[0]);

		// pressed again, Deliberation does nothing
		int notifications = this.recorder.notifications.size();
		post(new FOPEvent.BreakStarted(BreakType.JURY, CountdownType.INDEFINITE, 0, null, true, new Object()));
		assertFalse(this.fop.isPanelVoteOpen());
		assertEquals(notifications, this.recorder.notifications.size());

		// Summon All on the jury device: let's vote
		post(new FOPEvent.SummonReferee(new Object(), 0));
		assertTrue("the vote is called", this.recorder.await(this.recorder.voteCalls, c -> c.getRef() == 0));
		assertTrue(this.fop.isPanelVoteOpen());
		assertNull("the votes are cleared for the vote", this.fop.getJuryMemberDecision()[0]);
	}

	@Test
	public void endingTheBreakDiscardsAnUnfinishedVote() {
		reviewAfterLift(W, W, W);
		callForVotes();
		reviewVotes(R, R, R);
		post(new FOPEvent.StartLifting(new Object()));
		assertFalse(this.fop.isPanelVoteOpen());
		assertEquals(FOPState.CURRENT_ATHLETE_DISPLAYED, this.fop.getState());
		assertGoodLift(true);
	}

	@Test
	public void refereeVotesInABreakAreRefusedWithoutAReviewVote() {
		reviewAfterLift(W, W, W);
		reviewVotes(R);
		assertNull(this.fop.getReviewRefereeDecision()[0]);
		assertEquals(FOPState.BREAK, this.fop.getState());
	}

	@Test
	public void challengeAllowsTheVoteWithoutSummoningTheReferees() {
		lift(R, R, R);
		juryVotes(R, R, R, R);
		post(new FOPEvent.BreakStarted(BreakType.CHALLENGE, CountdownType.INDEFINITE, 0, null, true, new Object()));
		assertEquals(BreakType.CHALLENGE, this.fop.getBreakType());
		assertTrue(this.fop.isPanelVoteCallable());
		callForVotes();
		assertTrue(this.fop.isPanelVoteOpen());
		assertTrue("the vote call summons the referees",
		        this.recorder.await(this.recorder.voteCalls, c -> c.getRef() == 0));
		assertTrue("no summon at break start", this.recorder.summons.isEmpty());
	}

	@Test
	public void challengeWithVideoIsTheAdjudicationPanelReview() {
		lift(R, R, W);
		juryVotes(R, R, R, R);
		assertFalse("the panel agrees with the referees", this.fop.isPanelReview());
		post(new FOPEvent.BreakStarted(BreakType.CHALLENGE, CountdownType.INDEFINITE, 0, null, true, new Object()));
		assertEquals(BreakType.CHALLENGE, this.fop.getBreakType());
		assertTrue("labelled Challenge", this.recorder.await(this.recorder.notifications,
		        n -> n.getDeliberationEventType() == JuryDeliberationEventType.CHALLENGE));
		assertEquals("the lift's jury votes are kept until the vote is called", Boolean.FALSE,
		        this.fop.getJuryMemberDecision()[0]);
		assertNotNull("the lift's votes are shown", this.fop.getPanelReviewInitialVotes());

		callForVotes();
		assertNull("jury votes cleared", this.fop.getJuryMemberDecision()[0]);
		reviewVotes(W, W, R);
		juryVotes(W, W, R, R);
		assertResultWaitsForTheChair();
		assertEquals("4 white, 3 red: the 7-person majority reverses", Boolean.TRUE,
		        this.fop.getPanelVoteMajority());
		confirmGoodLift();
		UIEvent.JuryNotification verdict = awaitVerdict();
		assertEquals(JuryDeliberationEventType.GOOD_LIFT, verdict.getDeliberationEventType());
		assertFalse("the result of the vote", verdict.isChairEntered());
		assertGoodLift(true);
	}

	@Test
	public void boardsShowTheSevenVotesTogether() {
		PanelRenderer boards = new PanelRenderer();
		DecisionElementState boardState = new DecisionElementState(boards);
		boardState.setShowJuryDecisions(true);
		boardState.setFop(this.fop);
		this.fop.getUiEventBus().register(boardState);

		reviewAfterLift(W, W, W);
		callForVotes();
		assertTrue("cells cleared when the vote is called", boards.await(
		        p -> p.referees().equals(List.of("empty", "empty", "empty"))
		                && p.jury().equals(List.of("empty", "empty", "empty", "empty"))));
		reviewVotes(R, R, R);
		juryVotes(R, R, R);
		assertTrue("who has voted, values hidden", boards.await(
		        p -> p.referees().equals(List.of("voted", "voted", "voted"))
		                && p.jury().equals(List.of("voted", "voted", "voted", "empty"))));
		assertFalse(boards.panels.stream().anyMatch(p -> p.referees().contains("red")));

		juryVote(3, W);
		assertTrue("the result is known", this.recorder.await(this.recorder.updates,
		        u -> Boolean.FALSE.equals(u.getMajority())));
		assertTrue("the boards reveal the seven votes as soon as the last one is in, before the rule",
		        boards.await(p -> p.referees().equals(List.of("red", "red", "red"))
		                && p.jury().equals(List.of("red", "red", "red", "white"))));

		int shown = boards.panels.size();
		post(new FOPEvent.JuryDecision(this.fop.getAthleteUnderReview(), new Object(), R, true, 17));
		awaitVerdict();
		settledEvents();
		assertTrue("the votes stay revealed under the decision", boards.panels.subList(shown, boards.panels.size())
		        .stream().allMatch(p -> p.referees().equals(List.of("red", "red", "red"))));
	}

	@Test
	public void boardsClearTheVotesWhenTheChairEntersTheDecision() {
		PanelRenderer boards = new PanelRenderer();
		DecisionElementState boardState = new DecisionElementState(boards);
		boardState.setShowJuryDecisions(true);
		boardState.setFop(this.fop);
		this.fop.getUiEventBus().register(boardState);

		reviewAfterLift(W, W, W);
		callForVotes();
		reviewVotes(R, R, R);
		juryVotes(W, W);
		assertTrue("who has voted", boards.await(
		        p -> p.referees().equals(List.of("voted", "voted", "voted"))
		                && p.jury().equals(List.of("voted", "voted", "empty", "empty"))));
		int shownBefore = boards.panels.size();
		int resetsBefore = boards.resets.get();

		// the Chair uses the No Lift button without waiting for the end of the vote
		post(new FOPEvent.JuryDecision(this.fop.getAthleteUnderReview(), new Object(), R, true, 2, true));
		UIEvent.JuryNotification verdict = awaitVerdict();
		assertTrue(verdict.isChairEntered());
		assertTrue("the board is cleared", boards.resets.get() > resetsBefore);
		assertFalse("no vote is revealed",
		        boards.panels.subList(shownBefore, boards.panels.size()).stream()
		                .anyMatch(p -> p.referees().contains("red") || p.referees().contains("white")));
	}

	@Test
	public void boardsShowTheVotesThatLedToTheReview() {
		PanelRenderer boards = new PanelRenderer();
		DecisionElementState boardState = new DecisionElementState(boards);
		boardState.setShowJuryDecisions(true);
		boardState.setFop(this.fop);
		this.fop.getUiEventBus().register(boardState);

		reviewAfterLift(W, R, W);
		assertTrue("the lift votes are shown during the review", boards.await(
		        p -> p.referees().equals(List.of("white", "red", "white"))
		                && p.jury().equals(List.of("red", "red", "red", "red"))));
		assertNotNull(this.fop.getPanelReviewInitialVotes());

		callForVotes();
		assertNull("the lift votes are no longer shown once the vote is called",
		        this.fop.getPanelReviewInitialVotes());
		assertTrue("cells cleared when the vote is called", boards.await(
		        p -> p.referees().equals(List.of("empty", "empty", "empty"))
		                && p.jury().equals(List.of("empty", "empty", "empty", "empty"))));
	}

	@Test
	public void challengeShowsTheVotesOfTheLift() {
		PanelRenderer boards = new PanelRenderer();
		DecisionElementState boardState = new DecisionElementState(boards);
		boardState.setShowJuryDecisions(true);
		boardState.setFop(this.fop);
		this.fop.getUiEventBus().register(boardState);

		lift(R, R, W);
		juryVotes(R, R, R, W);
		post(new FOPEvent.BreakStarted(BreakType.CHALLENGE, CountdownType.INDEFINITE, 0, null, true, new Object()));
		assertTrue("the lift votes are shown during the challenge", boards.await(
		        p -> p.referees().equals(List.of("red", "red", "white"))
		                && p.jury().equals(List.of("red", "red", "red", "white"))));

		post(new FOPEvent.StartLifting(new Object()));
		assertNull("nothing is shown after the break", this.fop.getPanelReviewInitialVotes());
	}

	// ---------------------------------------------------------------- referee input outside the review vote

	@Test
	public void refereeInputDuringAnOrdinaryBreakIsRefusedSilently() throws InterruptedException {
		post(new FOPEvent.BreakStarted(BreakType.TECHNICAL, CountdownType.INDEFINITE, 0, null, true, new Object()));
		assertEquals(FOPState.BREAK, this.fop.getState());
		post(new FOPEvent.DecisionUpdate(new Object(), 0, W));
		post(new FOPEvent.DownSignal(new Object()));
		assertNull(this.fop.getRefereeDecision()[0]);
		Thread.sleep(300);
		assertFalse(this.recorder.errors.stream().anyMatch(n -> "DecisionUpdate".equals(n.getFopEventString())
		        || "DownSignal".equals(n.getFopEventString())));
	}

	@Test
	public void refereeInputDuringAJuryBreakBeforeTheVoteIsSignaled() {
		reviewAfterLift(W, W, W);
		assertFalse(this.fop.isPanelVoteOpen());
		post(new FOPEvent.DecisionUpdate(new Object(), 0, R));
		assertTrue(this.recorder.await(this.recorder.errors, n -> "DecisionUpdate".equals(n.getFopEventString())));
	}

	// ---------------------------------------------------------------- review labels on the displays

	@Test
	public void automaticPanelReviewBecomesThePanelVoteOnceCalled() {
		reviewAfterLift(W, W, W);
		assertReviewLabel(ReviewLabels.PANEL_REVIEW);
		callForVotes();
		assertReviewLabel(ReviewLabels.PANEL_VOTE);
		reviewVotes(R, R, R);
		juryVotes(R, R, R, R);

		post(new FOPEvent.PanelVoteCancelled(new Object()));
		assertReviewLabel(ReviewLabels.PANEL_REVIEW);
		callForVotes();
		assertReviewLabel(ReviewLabels.PANEL_VOTE);

		post(new FOPEvent.StartLifting(new Object()));
		assertFalse("the next review starts with its own label", this.fop.isReviewVoteCalled());
	}

	@Test
	public void chairDeliberationOnThePanelIsAPanelReviewUntilTheVoteIsCalled() {
		lift(W, W, W);
		juryVotes(W, W, W, W);
		post(new FOPEvent.BreakStarted(BreakType.JURY, CountdownType.INDEFINITE, 0, null, true, new Object()));
		assertReviewLabel(ReviewLabels.PANEL_REVIEW);
		post(new FOPEvent.SummonReferee(new Object(), 0));
		assertTrue(awaitCondition(() -> this.fop.isPanelVoteOpen()));
		assertReviewLabel(ReviewLabels.PANEL_VOTE);
	}

	@Test
	public void challengeBecomesThePanelVoteOnceCalled() {
		lift(R, R, W);
		juryVotes(R, R, R, R);
		post(new FOPEvent.BreakStarted(BreakType.CHALLENGE, CountdownType.INDEFINITE, 0, null, true, new Object()));
		assertReviewLabel(ReviewLabels.CHALLENGE);
		callForVotes();
		assertReviewLabel(ReviewLabels.PANEL_VOTE);
	}

	@Test
	public void voteOpenedByTheDeliberationKeepsTheDeliberationLabel() {
		setSwitch(FeatureSwitch.AUTOMATIC_BREAK_NO_VPT, false);
		juryDeliberation(3, W, W, W);
		assertTrue("the vote is open at once", this.fop.isPanelVoteOpen());
		assertReviewLabel(ReviewLabels.JURY_DELIBERATION);
		callForVotes();
		assertReviewLabel(ReviewLabels.JURY_VOTE);
	}

	// ---------------------------------------------------------------- full review, UI events in order

	/**
	 * One athlete, one lift judged good by the referees, four red jury votes, automatic Adjudication Panel Review,
	 * Call for Votes, seven votes, decision, automatic resume, next clock. Checks every UI event the displays, consoles
	 * and devices rely on, in order.
	 */
	@Test
	public void fullReviewEndingInNoLiftSendsTheExpectedUiEvents() {
		fullReview(new boolean[] { R, R, W }, new boolean[] { R, R, R, W }, false);
	}

	@Test
	public void fullReviewEndingInGoodLiftSendsTheExpectedUiEvents() {
		fullReview(new boolean[] { W, W, W }, new boolean[] { W, W, W, R }, true);
	}
}
