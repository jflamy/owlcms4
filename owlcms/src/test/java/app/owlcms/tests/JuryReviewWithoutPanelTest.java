package app.owlcms.tests;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.List;

import org.junit.Test;
import org.junit.experimental.categories.Category;

import app.owlcms.audit.AuditActor;
import app.owlcms.components.elements.DecisionElementState;
import app.owlcms.data.competition.Competition;
import app.owlcms.data.config.FeatureSwitch;
import app.owlcms.fieldofplay.CountdownType;
import app.owlcms.fieldofplay.FOPEvent;
import app.owlcms.fieldofplay.FOPState;
import app.owlcms.uievents.BreakType;
import app.owlcms.uievents.CeremonyType;
import app.owlcms.uievents.JuryDeliberationEventType;
import app.owlcms.uievents.JuryRejectionReasons;
import app.owlcms.uievents.ReviewLabels;
import app.owlcms.uievents.UIEvent;

/**
 * Jury reviews without the seven-person panel (TCRR 7.5.8): no jury, a 3- or 5-member jury, or a 4-member jury
 * without Video Playback, with or without the automatic stop option.
 */
@Category(SlowCategory.class)
public class JuryReviewWithoutPanelTest extends JuryReviewFixture {

	// ---------------------------------------------------------------- configuration

	@Test
	public void aChallengeDuringADeliberationRenamesIt() {
		this.fop.setJurySize(3);
		lift(R, R, W);
		juryVotes(W, W, W);
		post(new FOPEvent.BreakStarted(BreakType.JURY, CountdownType.INDEFINITE, 0, null, true, new Object()));
		assertTrue("the vote opens at once", this.fop.isPanelVoteOpen());
		assertTrue("a Deliberation does not deal with the lift: it can become a Challenge",
		        this.fop.isChallengeAllowed());
		juryVote(0, W);
		int voteCalls = this.recorder.voteCalls.size();

		post(new FOPEvent.BreakStarted(BreakType.CHALLENGE, CountdownType.INDEFINITE, 0, null, true, new Object()));
		assertEquals(BreakType.CHALLENGE, this.fop.getBreakType());
		assertTrue("renamed", this.recorder.await(this.recorder.notifications,
		        n -> n.isRelabel() && n.getDeliberationEventType() == JuryDeliberationEventType.CHALLENGE));
		assertTrue("the vote goes on", this.fop.isPanelVoteOpen());
		assertEquals("the vote in progress is kept", Boolean.TRUE, this.fop.getJuryMemberDecision()[0]);
		assertEquals("no new vote", voteCalls, this.recorder.voteCalls.size());
		assertFalse("not during the Challenge", this.fop.isChallengeAllowed());

		post(new FOPEvent.BreakStarted(BreakType.JURY, CountdownType.INDEFINITE, 0, null, true, new Object()));
		assertEquals("renamed back", BreakType.JURY, this.fop.getBreakType());
		assertEquals("the vote in progress is kept", Boolean.TRUE, this.fop.getJuryMemberDecision()[0]);
		assertEquals("no new vote", voteCalls, this.recorder.voteCalls.size());

		post(new FOPEvent.JuryDecision(this.fop.getAthleteUnderReview(), new Object(), W, true, null, true));
		awaitVerdict();
		assertFalse("the jury has decided the lift", this.fop.isChallengeAllowed());
	}

	@Test
	public void theSameButtonPressedAgainChangesNothing() {
		this.fop.setJurySize(3);
		lift(R, R, W);
		post(new FOPEvent.BreakStarted(BreakType.CHALLENGE, CountdownType.INDEFINITE, 0, null, true, new Object()));
		juryVote(0, W);
		int notifications = this.recorder.notifications.size();
		int voteCalls = this.recorder.voteCalls.size();
		post(new FOPEvent.BreakStarted(BreakType.CHALLENGE, CountdownType.INDEFINITE, 0, null, true, new Object()));
		assertEquals(BreakType.CHALLENGE, this.fop.getBreakType());
		assertEquals("the vote in progress is kept", Boolean.TRUE, this.fop.getJuryMemberDecision()[0]);
		assertEquals("no notification", notifications, this.recorder.notifications.size());
		assertEquals("no new vote", voteCalls, this.recorder.voteCalls.size());
	}

	@Test
	public void anInvalidChallengeIsIgnored() {
		this.fop.setJurySize(3);
		lift(W, W, R);
		post(new FOPEvent.BreakStarted(BreakType.CHALLENGE, CountdownType.INDEFINITE, 0, null, true, new Object()));
		assertNotEquals("a Good Lift cannot be challenged", FOPState.BREAK, this.fop.getState());

		post(new FOPEvent.BreakStarted(BreakType.JURY, CountdownType.INDEFINITE, 0, null, true, new Object()));
		post(new FOPEvent.BreakStarted(BreakType.CHALLENGE, CountdownType.INDEFINITE, 0, null, true, new Object()));
		assertEquals("the Deliberation goes on", BreakType.JURY, this.fop.getBreakType());
		assertFalse("not renamed", this.recorder.notifications.stream().anyMatch(UIEvent.JuryNotification::isRelabel));
	}

	@Test
	public void aChallengeIsValidAfterTheNextAthleteIsCalled() {
		this.fop.setJurySize(3);
		lift(R, R, W);
		juryVotes(W, W, R);
		// the next athlete (here the same one, for the next attempt) is called and the clock runs
		post(new FOPEvent.TimeStarted(new Object()));
		assertEquals(FOPState.TIME_RUNNING, this.fop.getState());
		assertNull("the lights are cleared", this.fop.getRefereeDecision()[0]);
		assertTrue("the lift under review can still be challenged", this.fop.isChallengeAllowed());

		post(new FOPEvent.BreakStarted(BreakType.CHALLENGE, CountdownType.INDEFINITE, 0, null, true, new Object()));
		assertEquals("the clock stops", FOPState.BREAK, this.fop.getState());
		assertEquals(BreakType.CHALLENGE, this.fop.getBreakType());
		assertTrue(this.fop.isPanelVoteOpen());
		juryVotes(W, W, R);
		assertResultWaitsForTheChair();
		assertEquals("not unanimous: the referees' No Lift on the lift under review stands", Boolean.FALSE,
		        this.fop.getPanelVoteMajority());
		assertEquals("the referees' decision on the lift under review", Boolean.FALSE,
		        this.fop.getReviewRefereeDecision()[0]);
	}

	// ---------------------------------------------------------------- phase A: the lift

	@Test
	public void noReviewDisplayWithoutJury() {
		this.fop.setJurySize(0);
		lift(W, W, W);
		assertFalse(this.fop.isJuryVotesAwaited());
		assertFalse(this.fop.isReviewDisplayHeld());
		assertEquals(FOPState.CURRENT_ATHLETE_DISPLAYED, this.fop.getState());
	}

	@Test
	public void attemptBoardsWaitForTheJuryThroughTheBreakBeforeCleanAndJerkAndTheEndOfTheSession() {
		this.fop.setJurySize(3);
		lift(W, W, W);
		juryVotes(W, W, W);
		lift(W, W, W);
		juryVotes(W, W, W);

		// last snatch of the session: the platform starts the break before clean and jerk
		lift(W, W, W);
		assertEquals(FOPState.BREAK, this.fop.getState());
		assertEquals(BreakType.FIRST_CJ, this.fop.getBreakType());
		assertTrue("the jury is still voting on the last snatch", this.fop.isReviewDisplayHeld());
		juryVotes(W, W, W);
		assertTrue("the complete votes stay visible", this.fop.isReviewDisplayHeld());
		long before = reviewDisplayDoneCount();
		post(new FOPEvent.StartLifting(new Object()));
		assertFalse("lifting resumes: the boards follow", this.fop.isReviewDisplayHeld());
		assertTrue("the boards are told", awaitCondition(() -> reviewDisplayDoneCount() > before));

		lift(W, W, W);
		juryVotes(W, W, W);
		lift(W, W, W);
		juryVotes(W, W, W);

		// last lift of the session
		lift(W, W, W);
		assertEquals(FOPState.BREAK, this.fop.getState());
		assertEquals(BreakType.GROUP_DONE, this.fop.getBreakType());
		assertTrue("the jury is still voting on the last lift", this.fop.isReviewDisplayHeld());
		long beforeReload = reviewDisplayDoneCount();
		// a jury device that never votes: reloading the session releases the boards
		post(new FOPEvent.SwitchGroup(groupA, new Object()));
		assertFalse(this.fop.isReviewDisplayHeld());
		assertTrue("the boards are told", awaitCondition(() -> reviewDisplayDoneCount() > beforeReload));
	}

	@Test
	public void aCeremonyReleasesTheBoardsHeldDuringABreak() {
		this.fop.setJurySize(3);
		lift(W, W, W);
		juryVotes(W, W, W);
		lift(W, W, W);
		juryVotes(W, W, W);
		// last snatch: the break before clean and jerk starts while the jury is still voting; a ceremony can only
		// start during a break or between sessions
		lift(W, W, W);
		assertEquals(FOPState.BREAK, this.fop.getState());
		assertTrue(this.fop.isReviewDisplayHeld());
		post(new FOPEvent.CeremonyStarted(CeremonyType.MEDALS, groupA, null, new Object()));
		assertFalse("the session has moved on", this.fop.isReviewDisplayHeld());
	}

	@Test
	public void threeMemberJuryWithVideoBlocksTheNextClockUntilAllHaveVoted() {
		this.fop.setJurySize(3);
		assertTrue(Competition.getCurrent().isVideoPlaybackTechnology());
		lift(W, W, R);
		juryVotes(W, W);
		assertTrue(this.fop.isJuryVotesAwaited());

		post(new FOPEvent.TimeStarted(new Object()));
		assertEquals("the next clock is refused", FOPState.CURRENT_ATHLETE_DISPLAYED, this.fop.getState());
		assertTrue(this.recorder.await(this.recorder.pending, UIEvent.JuryVotesPending::isPending));

		juryVote(2, W);
		assertFalse(this.fop.isJuryVotesAwaited());
		post(new FOPEvent.TimeStarted(new Object()));
		assertEquals(FOPState.TIME_RUNNING, this.fop.getState());
	}

	@Test
	public void fiveMemberJuryStartClockAnywayLeavesTheRefereesDecision() {
		Competition.getCurrent().setVideoPlaybackTechnology(false);
		this.fop.setJurySize(5);
		lift(W, W, R);
		juryVotes(R, R, R, R);
		assertTrue(this.fop.isJuryVotesAwaited());

		post(new FOPEvent.TimeStarted(new Object()));
		assertEquals(FOPState.CURRENT_ATHLETE_DISPLAYED, this.fop.getState());
		post(new FOPEvent.TimeStarted(new Object(), true));

		assertEquals(FOPState.TIME_RUNNING, this.fop.getState());
		assertFalse(this.fop.isJuryVotesAwaited());
		assertNull("incomplete jury votes are discarded", this.fop.getJuryMemberDecision()[0]);
		assertGoodLift(true);
	}

	@Test
	public void startPressedAgainAfterTheReflexDelayStartsTheClockWithoutTheMissingVote() {
		Competition.getCurrent().setVideoPlaybackTechnology(false);
		this.fop.setJurySize(3);
		this.fop.setClockStartRepeatDelayForTests(0);
		lift(R, R, R);
		juryVotes(R, R);
		post(new FOPEvent.TimeStarted(new Object()));
		assertEquals("the first start is refused", FOPState.CURRENT_ATHLETE_DISPLAYED, this.fop.getState());

		FOPEvent.TimeStarted again = new FOPEvent.TimeStarted(new Object());
		this.fop.fopEventPost(again, AuditActor.device("TIMEKEEPER", null, "clock"));

		assertEquals(FOPState.TIME_RUNNING, this.fop.getState());
		assertTrue("accepted as the override", again.isOverride() && again.isRepeatedStart());
		assertFalse(this.fop.isJuryVotesAwaited());
		assertNull("incomplete jury votes are discarded", this.fop.getJuryMemberDecision()[0]);
		assertGoodLift(false);
		assertTrue("the consoles are told who started the clock", this.recorder.await(this.recorder.pending,
		        p -> !p.isPending() && "TIMEKEEPER".equals(p.getClockStartedBy())));
	}

	@Test
	public void fiveMemberJuryReleasesTheNextClockWhenTheLastJurorVotes() {
		Competition.getCurrent().setVideoPlaybackTechnology(false);
		this.fop.setJurySize(5);
		lift(W, W, R);
		juryVotes(W, W, W, W);
		assertTrue(this.fop.isJuryVotesAwaited());

		juryVote(4, W);

		assertFalse(this.fop.isJuryVotesAwaited());
		assertEquals("a 5-member jury does not trigger an automatic review", FOPState.CURRENT_ATHLETE_DISPLAYED,
		        this.fop.getState());
		post(new FOPEvent.TimeStarted(new Object()));
		assertEquals(FOPState.TIME_RUNNING, this.fop.getState());
	}

	@Test
	public void chairDecisionReleasesAnIncompleteThreeMemberJuryVote() {
		Competition.getCurrent().setVideoPlaybackTechnology(false);
		this.fop.setJurySize(3);
		lift(W, W, R);
		juryVotes(R, R);
		assertTrue(this.fop.isJuryVotesAwaited());

		post(new FOPEvent.JuryDecision(this.fop.getAthleteUnderReview(), new Object(), R, true, 1, true));

		assertFalse(this.fop.isJuryVotesAwaited());
		assertEquals(JuryDeliberationEventType.BAD_LIFT, awaitVerdict().getDeliberationEventType());
		assertGoodLift(false);
	}

	@Test
	public void threeMemberJuryVotesAreAwaitedWhileTheCompetitionMovesOn() {
		this.fop.setJurySize(3);
		lift(W, W, R);
		assertEquals(FOPState.CURRENT_ATHLETE_DISPLAYED, this.fop.getState());
		assertTrue(this.fop.isJuryVotesAwaited());

		juryVotes(W, W, W);

		assertFalse(this.fop.isJuryVotesAwaited());
		assertEquals(FOPState.CURRENT_ATHLETE_DISPLAYED, this.fop.getState());
	}

	@Test
	public void withoutVideoPlaybackASplitJuryDoesNotStopTheCompetition() {
		Competition.getCurrent().setVideoPlaybackTechnology(false);
		lift(W, W, W);
		juryVotes(R, R, R, W);
		assertEquals("unanimity is needed without VPT", FOPState.CURRENT_ATHLETE_DISPLAYED, this.fop.getState());
		assertFalse(this.fop.isJuryReview());
		post(new FOPEvent.TimeStarted(new Object()));
		assertEquals(FOPState.TIME_RUNNING, this.fop.getState());
	}

	@Test
	public void threeMemberJuryUnanimousAgainstTheRefereesStopsWhenTheSwitchIsOn() {
		setSwitch(FeatureSwitch.AUTOMATIC_BREAK_NO_VPT, true);
		this.fop.setJurySize(3);
		lift(W, W, W);
		juryVotes(R, R, R);
		assertTrue(this.fop.isJuryReview());
		assertEquals(FOPState.BREAK, this.fop.getState());
		assertEquals(BreakType.JURY, this.fop.getBreakType());
		assertEquals("the jury votes are kept", Boolean.FALSE, this.fop.getJuryMemberDecision()[0]);
	}

	@Test
	public void threeMemberJurySplitAgainstTheRefereesDoesNotStop() {
		setSwitch(FeatureSwitch.AUTOMATIC_BREAK_NO_VPT, true);
		this.fop.setJurySize(3);
		lift(W, W, W);
		juryVotes(R, R, W);
		assertFalse(this.fop.isJuryReview());
		assertEquals(FOPState.CURRENT_ATHLETE_DISPLAYED, this.fop.getState());
	}

	@Test
	public void threeMemberJuryUnanimousAgainstTheRefereesDoesNotStopWhenTheSwitchIsOff() {
		setSwitch(FeatureSwitch.AUTOMATIC_BREAK_NO_VPT, false);
		this.fop.setJurySize(3);
		lift(W, W, W);
		juryVotes(R, R, R);
		assertFalse(this.fop.isJuryReview());
		assertEquals(FOPState.CURRENT_ATHLETE_DISPLAYED, this.fop.getState());
	}

	@Test
	public void fiveMemberJuryWithoutVideoNeedsUnanimityToStop() {
		Competition.getCurrent().setVideoPlaybackTechnology(false);
		setSwitch(FeatureSwitch.AUTOMATIC_BREAK_NO_VPT, true);
		this.fop.setJurySize(5);
		lift(W, W, W);
		juryVotes(R, R, R, R, W);
		assertFalse("4 to 1 is not unanimous", this.fop.isJuryReview());
		assertEquals(FOPState.CURRENT_ATHLETE_DISPLAYED, this.fop.getState());
	}

	@Test
	public void fiveMemberJuryWithoutVideoStopsWhenUnanimousAgainstTheReferees() {
		Competition.getCurrent().setVideoPlaybackTechnology(false);
		setSwitch(FeatureSwitch.AUTOMATIC_BREAK_NO_VPT, true);
		this.fop.setJurySize(5);
		lift(W, W, W);
		juryVotes(R, R, R, R, R);
		assertTrue("5 to 0 stops", this.fop.isJuryReview());
		assertEquals(FOPState.BREAK, this.fop.getState());
	}

	@Test
	public void fiveMemberJuryWithVideoStopsOnAMajorityAgainstTheReferees() {
		setSwitch(FeatureSwitch.AUTOMATIC_BREAK_NO_VPT, true);
		this.fop.setJurySize(5);
		lift(W, W, W);
		juryVotes(R, R, R, W, W);
		assertTrue(this.fop.isJuryReview());
		assertEquals(FOPState.BREAK, this.fop.getState());
		assertEquals(BreakType.JURY, this.fop.getBreakType());
	}

	@Test
	public void withoutVideoPlaybackTheClockWaitsForTheJury() {
		Competition.getCurrent().setVideoPlaybackTechnology(false);
		lift(W, W, W);
		assertEquals(FOPState.CURRENT_ATHLETE_DISPLAYED, this.fop.getState());
		assertTrue(this.fop.isJuryVotesAwaited());
		juryVotes(W, W, W);
		post(new FOPEvent.TimeStarted(new Object()));
		assertEquals("the clock waits for the jury", FOPState.CURRENT_ATHLETE_DISPLAYED, this.fop.getState());
		assertTrue("the deciding console is asked",
		        this.recorder.await(this.recorder.pending, p -> p.isPending()));

		juryVote(3, R);
		assertFalse(this.fop.isJuryVotesAwaited());
		assertEquals("no automatic review without VPT", FOPState.CURRENT_ATHLETE_DISPLAYED, this.fop.getState());
	}

	@Test
	public void withoutVideoPlaybackTheOverrideStartsTheClock() {
		Competition.getCurrent().setVideoPlaybackTechnology(false);
		lift(W, W, W);
		post(new FOPEvent.TimeStarted(new Object(), true));
		assertEquals(FOPState.TIME_RUNNING, this.fop.getState());
		assertFalse(this.fop.isJuryVotesAwaited());
	}

	@Test
	public void withoutVideoPlaybackTheClockWaitsWhenTheDecisionIsNotHeld() {
		Competition.getCurrent().setVideoPlaybackTechnology(false);
		lift(W, W, W);
		juryVotes(W, W, W);
		post(new FOPEvent.TimeStarted(new Object()));
		assertEquals(FOPState.CURRENT_ATHLETE_DISPLAYED, this.fop.getState());
		assertTrue(this.recorder.await(this.recorder.pending, UIEvent.JuryVotesPending::isPending));

		post(new FOPEvent.TimeStarted(new Object(), true));
		assertEquals(FOPState.TIME_RUNNING, this.fop.getState());
		assertFalse(this.fop.isJuryVotesAwaited());
		assertGoodLift(true);
	}

	// ---------------------------------------------------------------- clock start in each phase of the review

	@Test
	public void deliberationIsIgnoredAfterAnAutomaticStopWithoutVideo() {
		Competition.getCurrent().setVideoPlaybackTechnology(false);
		setSwitch(FeatureSwitch.AUTOMATIC_BREAK_NO_VPT, true);
		lift(W, W, W);
		juryVotes(R, R, R, R);
		assertTrue(this.fop.isJuryReview());
		post(new FOPEvent.BreakStarted(BreakType.JURY, CountdownType.INDEFINITE, 0, null, true, new Object()));
		post(new FOPEvent.BreakStarted(BreakType.CHALLENGE, CountdownType.INDEFINITE, 0, null, true, new Object()));
		assertEquals(BreakType.JURY, this.fop.getBreakType());
		assertTrue("still the automatic deliberation", this.fop.isJuryReview());
		assertFalse("no vote is called", this.fop.isPanelVoteOpen());
		assertEquals("the jury votes are kept", Boolean.FALSE, this.fop.getJuryMemberDecision()[0]);
		assertTrue("the referees are not summoned", this.recorder.summons.isEmpty());
		assertFalse("not renamed", this.recorder.notifications.stream().anyMatch(UIEvent.JuryNotification::isRelabel));
	}

	@Test
	public void challengeWithoutVideoIsAJuryDeliberation() {
		Competition.getCurrent().setVideoPlaybackTechnology(false);
		lift(R, R, W);
		juryVotes(W, W, W, R);
		post(new FOPEvent.BreakStarted(BreakType.CHALLENGE, CountdownType.INDEFINITE, 0, null, true, new Object()));
		assertEquals(BreakType.CHALLENGE, this.fop.getBreakType());
		assertTrue("labelled Challenge", this.recorder.await(this.recorder.notifications,
		        n -> n.getDeliberationEventType() == JuryDeliberationEventType.CHALLENGE));
		assertFalse("summoning the referees is the Chair's decision",
		        this.recorder.summons.stream().anyMatch(s -> s.ref == 0));

		callForVotes();
		reviewVotes(R);
		assertNull("the referees do not vote again", this.fop.getReviewRefereeDecision()[0]);
		juryVotes(W, W, W, R);
		// not unanimous: the referees' decision stands, once the Chair confirms it
		assertResultWaitsForTheChair();
		assertEquals(Boolean.FALSE, this.fop.getPanelVoteMajority());
		post(new FOPEvent.JuryDecision(this.fop.getAthleteUnderReview(), new Object(), R, true, 1, true));
		UIEvent.JuryNotification verdict = awaitVerdict();
		assertEquals(JuryDeliberationEventType.BAD_LIFT, verdict.getDeliberationEventType());
		assertFalse(verdict.isChairEntered());
		assertFalse(verdict.isAgainstVote());
		assertGoodLift(false);
	}

	@Test
	public void threeMemberDeliberationResultsShowOnlyTheJuryVotes() {
		assertJuryOnlyResultLights(3, BreakType.JURY);
	}

	@Test
	public void threeMemberChallengeResultsShowOnlyTheJuryVotes() {
		assertJuryOnlyResultLights(3, BreakType.CHALLENGE);
	}

	@Test
	public void fourMemberDeliberationResultsShowOnlyTheJuryVotes() {
		assertJuryOnlyResultLights(4, BreakType.JURY);
	}

	@Test
	public void fourMemberChallengeResultsShowOnlyTheJuryVotes() {
		assertJuryOnlyResultLights(4, BreakType.CHALLENGE);
	}

	@Test
	public void fiveMemberDeliberationResultsShowOnlyTheJuryVotes() {
		assertJuryOnlyResultLights(5, BreakType.JURY);
	}

	@Test
	public void fiveMemberChallengeResultsShowOnlyTheJuryVotes() {
		assertJuryOnlyResultLights(5, BreakType.CHALLENGE);
	}

	// ---------------------------------------------------------------- traditional 3 or 5 member jury

	@Test
	public void threeOrFiveMemberJuryVotesDoNotDecide() {
		juryDeliberation(3, W, W, W);
		juryVotes(R, R, R);
		assertResultWaitsForTheChair();
		assertTrue("the No Lift waits for the Chair's rule", this.recorder.await(this.recorder.ruleRequests,
		        r -> r.isForVote() && !r.isCancelled()));
	}

	@Test
	public void fiveMemberJuryVotesDoNotDecide() {
		Competition.getCurrent().setVideoPlaybackTechnology(false);
		juryDeliberation(5, W, W, R);
		juryVotes(R, R, R, R, R);
		assertNoDecision();
	}

	@Test
	public void chairNoLiftAsksForTheRuleThenApplies() {
		juryDeliberation(3, W, W, W);
		// the jury vote is optional: No Lift on Jury Control or on the jury box, the same request
		post(new FOPEvent.JuryRuleRequest(new Object(), false));
		assertTrue("the Jury Control pages are asked for the rule", this.recorder.await(this.recorder.ruleRequests,
		        r -> !r.isCancelled() && !r.isForVote()));
		assertTrue(this.fop.isJuryRuleRequested());
		assertNoDecision();

		post(new FOPEvent.JuryDecision(this.fop.getAthleteUnderReview(), new Object(), R, true, 1, true));
		UIEvent.JuryNotification verdict = awaitVerdict();
		assertEquals(JuryDeliberationEventType.BAD_LIFT, verdict.getDeliberationEventType());
		assertEquals(Integer.valueOf(1), verdict.getReasonCode());
		assertTrue("no vote: Jury Chair Entered Decision, without VPT too", verdict.isChairEntered());
		assertFalse(verdict.isAgainstVote());
		assertFalse(verdict.isWaitForAnnouncer());
		assertFalse(this.fop.isJuryRuleRequested());
		assertEquals(FOPState.CURRENT_ATHLETE_DISPLAYED, this.fop.getState());
		assertGoodLift(false);
	}

	@Test
	public void cancelledRuleRequestIsWithdrawnEverywhere() {
		juryDeliberation(3, W, W, W);
		post(new FOPEvent.JuryRuleRequest(new Object(), false));
		post(new FOPEvent.JuryRuleRequest(new Object(), true));
		assertTrue(this.recorder.await(this.recorder.ruleRequests, UIEvent.JuryRuleRequired::isCancelled));
		assertFalse(this.fop.isJuryRuleRequested());
		assertEquals(FOPState.BREAK, this.fop.getState());
	}

	@Test
	public void speakerEnteredDecisionIsFlagged() {
		juryDeliberation(3, W, W, W);
		// relayed by the Technical Controller and entered in the Speaker's dialog
		post(new FOPEvent.JuryDecision(this.fop.getAthleteUnderReview(), new Object(), R, false));
		UIEvent.JuryNotification verdict = awaitVerdict();
		assertTrue(verdict.isSpeakerEntered());
		assertFalse(verdict.isChairEntered());
		assertGoodLift(false);
	}

	@Test
	public void threeMemberJuryWithVideoVotesAsWithout() {
		// VPT in use: a 3-member jury has no automatic trigger, the Chair starts the review as without VPT
		assertTrue(Competition.getCurrent().isVideoPlaybackTechnology());
		juryDeliberation(3, W, W, W);
		assertNull("the votes on the lift are not kept", this.fop.getPanelReviewInitialVotes());
		assertTrue("the jury vote is open at once", this.fop.isPanelVoteOpen());
		assertNull("the jury votes are cleared", this.fop.getJuryMemberDecision()[0]);
		assertEquals("the referees' decision stays", Boolean.TRUE, this.fop.getRefereeDecision()[0]);
		assertFalse("Summon All is not a vote", this.fop.isSummonAllVote());
		post(new FOPEvent.SummonReferee(new Object(), 0));
		assertTrue("Summon All summons the referees", this.recorder.await(this.recorder.summons, r -> r.ref == 0));
		reviewVotes(R);
		assertNull("the referees do not vote again", this.fop.getReviewRefereeDecision()[0]);
		juryVotes(R, R, R);
		assertTrue(this.recorder.await(this.recorder.updates,
		        u -> u.isComplete() && u.getVotes() != null && u.getVotes().length == 6));
		assertTrue("unanimous: the No Lift waits for the rule", this.recorder.await(this.recorder.ruleRequests,
		        r -> r.isForVote() && !r.isCancelled()));
		post(new FOPEvent.JuryDecision(this.fop.getAthleteUnderReview(), new Object(), R, true, 4, true));
		UIEvent.JuryNotification verdict = awaitVerdict();
		assertEquals(Integer.valueOf(4), verdict.getReasonCode());
		assertFalse("the result of the vote", verdict.isChairEntered());
		assertGoodLift(false);
	}

	@Test
	public void threeMemberJurySplitVoteLeavesTheRefereesDecision() {
		juryDeliberation(3, W, W, W);
		juryVotes(R, R, W);
		assertResultWaitsForTheChair();
		assertEquals("not unanimous: the referees' decision", Boolean.TRUE, this.fop.getPanelVoteMajority());
		assertTrue("the referees' Good Lift stands as called", this.fop.isRefereeDecisionStanding());
		confirmGoodLift();
		UIEvent.JuryNotification verdict = awaitVerdict();
		assertEquals(JuryDeliberationEventType.GOOD_LIFT, verdict.getDeliberationEventType());
		assertEquals("the Good Lift is given with the reason", Integer.valueOf(JuryRejectionReasons.STANDS_AS_CALLED),
		        verdict.getReasonCode());
	}

	@Test
	public void challengeNotReachingTheJuryRuleLeavesTheNoLiftStandingWithoutRule() {
		Competition.getCurrent().setVideoPlaybackTechnology(false);
		this.fop.setJurySize(3);
		lift(R, R, W);
		post(new FOPEvent.BreakStarted(BreakType.CHALLENGE, CountdownType.INDEFINITE, 0, null, true, new Object()));
		juryVotes(W, W, R);
		assertResultWaitsForTheChair();
		assertEquals("not unanimous: the referees' No Lift", Boolean.FALSE, this.fop.getPanelVoteMajority());
		assertTrue("the referees' No Lift stands as called", this.fop.isRefereeDecisionStanding());
		assertFalse("no technical rule is asked for", this.fop.isJuryRuleRequested());
		assertTrue("no rule dialog is opened", this.recorder.ruleRequests.isEmpty());

		post(new FOPEvent.JuryDecision(this.fop.getAthleteUnderReview(), new Object(), R, true,
		        JuryRejectionReasons.STANDS_AS_CALLED, true));
		UIEvent.JuryNotification verdict = awaitVerdict();
		assertEquals(JuryDeliberationEventType.BAD_LIFT, verdict.getDeliberationEventType());
		assertEquals(Integer.valueOf(JuryRejectionReasons.STANDS_AS_CALLED), verdict.getReasonCode());
		assertFalse("the vote's decision, not the Chair's", verdict.isChairEntered() || verdict.isAgainstVote());
		assertGoodLift(false);
	}

	@Test
	public void juryBoxNoLiftAfterAVoteNotReachingTheRuleGetsTheStandingReason() {
		Competition.getCurrent().setVideoPlaybackTechnology(false);
		this.fop.setJurySize(4);
		lift(R, R, W);
		post(new FOPEvent.BreakStarted(BreakType.CHALLENGE, CountdownType.INDEFINITE, 0, null, true, new Object()));
		juryVotes(W, W, W, R);
		assertResultWaitsForTheChair();
		assertTrue(this.fop.isRefereeDecisionStanding());
		// the jury box gives no reason
		post(new FOPEvent.JuryDecision(this.fop.getAthleteUnderReview(), new Object(), R, true, null, true));
		UIEvent.JuryNotification verdict = awaitVerdict();
		assertEquals(Integer.valueOf(JuryRejectionReasons.STANDS_AS_CALLED), verdict.getReasonCode());
		assertFalse(verdict.isChairEntered() || verdict.isAgainstVote());
	}

	@Test
	public void unanimousConfirmationOfTheNoLiftStillAsksForTheRule() {
		Competition.getCurrent().setVideoPlaybackTechnology(false);
		this.fop.setJurySize(3);
		lift(R, R, W);
		post(new FOPEvent.BreakStarted(BreakType.CHALLENGE, CountdownType.INDEFINITE, 0, null, true, new Object()));
		juryVotes(R, R, R);
		assertResultWaitsForTheChair();
		assertFalse("the jury reached its rule", this.fop.isRefereeDecisionStanding());
		assertTrue("the rule is asked for", this.recorder.await(this.recorder.ruleRequests, r -> !r.isCancelled()));
	}

	@Test
	public void cancellingAStandingResultOpensNoRuleDialog() {
		Competition.getCurrent().setVideoPlaybackTechnology(false);
		this.fop.setJurySize(3);
		lift(R, R, W);
		post(new FOPEvent.BreakStarted(BreakType.CHALLENGE, CountdownType.INDEFINITE, 0, null, true, new Object()));
		juryVotes(W, W, R);
		assertResultWaitsForTheChair();
		post(new FOPEvent.PanelVoteCancelled(new Object()));
		assertFalse(this.fop.isRefereeDecisionStanding());
		assertTrue("no rule request, not even a cancelled one", this.recorder.ruleRequests.isEmpty());
	}

	@Test
	public void fiveMemberJuryWithVideoReversesByMajority() {
		juryDeliberation(5, W, W, R);
		juryVotes(R, R, R, W, W);
		assertResultWaitsForTheChair();
		assertEquals(Boolean.FALSE, this.fop.getPanelVoteMajority());
		assertFalse("five votes always give a majority", this.fop.isRefereeDecisionStanding());
	}

	@Test
	public void fiveMemberJuryWithoutVideoNeedsUnanimity() {
		Competition.getCurrent().setVideoPlaybackTechnology(false);
		juryDeliberation(5, W, W, R);
		assertTrue("without VPT the jurors may vote at once", this.fop.isPanelVoteOpen());
		assertFalse(this.fop.isSummonAllVote());
		juryVotes(R, R, R, R, W);
		assertResultWaitsForTheChair();
		assertEquals("not unanimous: the referees' decision", Boolean.TRUE, this.fop.getPanelVoteMajority());
	}

	@Test
	public void voteCallIsExplicitForThePanelAndForTheAutomaticStopOption() {
		assertTrue("seven-person panel", this.fop.isVoteCallExplicit());
		this.fop.setJurySize(3);
		assertFalse("3 jurors, automatic stop off", this.fop.isVoteCallExplicit());
		setSwitch(FeatureSwitch.AUTOMATIC_BREAK_NO_VPT, true);
		assertTrue("3 jurors, automatic stop on", this.fop.isVoteCallExplicit());
		this.fop.setJurySize(0);
		assertFalse("no jury", this.fop.isVoteCallExplicit());
	}

	@Test
	public void deliberationWaitsForTheCallForVotesWhenTheAutomaticStopIsOn() {
		setSwitch(FeatureSwitch.AUTOMATIC_BREAK_NO_VPT, true);
		this.fop.setJurySize(3);
		lift(W, W, W);
		juryVotes(W, W, W);
		assertEquals("the jury agrees: no automatic stop", FOPState.CURRENT_ATHLETE_DISPLAYED, this.fop.getState());
		post(new FOPEvent.BreakStarted(BreakType.JURY, CountdownType.INDEFINITE, 0, null, true, new Object()));
		assertEquals(FOPState.BREAK, this.fop.getState());
		assertFalse("the vote is not open", this.fop.isPanelVoteOpen());
		assertTrue("the Chair can call for votes", this.fop.isPanelVoteCallable());
		assertEquals("the first votes are kept", List.of(W, W, W, W, W, W),
		        Arrays.asList(this.fop.getPanelReviewInitialVotes()));
		assertEquals("the jury votes are not reset", Boolean.TRUE, this.fop.getJuryMemberDecision()[0]);

		callForVotes();
		assertTrue("the vote is open", this.fop.isPanelVoteOpen());
		assertNull("the first votes are no longer kept", this.fop.getPanelReviewInitialVotes());
		assertNull("the jury votes are cleared", this.fop.getJuryMemberDecision()[0]);
	}

	@Test
	public void challengeWaitsForTheCallForVotesWhenTheAutomaticStopIsOn() {
		setSwitch(FeatureSwitch.AUTOMATIC_BREAK_NO_VPT, true);
		this.fop.setJurySize(3);
		lift(R, R, W);
		juryVotes(R, R, R);
		assertEquals("the jury agrees: no automatic stop", FOPState.CURRENT_ATHLETE_DISPLAYED, this.fop.getState());
		assertTrue(this.fop.isChallengeAllowed());
		post(new FOPEvent.BreakStarted(BreakType.CHALLENGE, CountdownType.INDEFINITE, 0, null, true, new Object()));
		assertEquals(BreakType.CHALLENGE, this.fop.getBreakType());
		assertFalse("the vote is not open", this.fop.isPanelVoteOpen());
		assertEquals("the first votes are kept", List.of(R, R, W, R, R, R),
		        Arrays.asList(this.fop.getPanelReviewInitialVotes()));
		assertEquals("the jury votes are not reset", Boolean.FALSE, this.fop.getJuryMemberDecision()[0]);

		callForVotes();
		assertTrue("the vote is open", this.fop.isPanelVoteOpen());
		assertNull("the jury votes are cleared", this.fop.getJuryMemberDecision()[0]);
	}

	@Test
	public void cancelVoteResultWaitsForTheCallForVotesWhenTheAutomaticStopIsOn() {
		setSwitch(FeatureSwitch.AUTOMATIC_BREAK_NO_VPT, true);
		juryDeliberation(3, W, W, W);
		callForVotes();
		juryVotes(W, W, W);
		post(new FOPEvent.PanelVoteCancelled(new Object()));
		assertFalse("the Chair has to call again", this.fop.isPanelVoteOpen());
		assertTrue(this.fop.isPanelVoteCallable());
		callForVotes();
		assertTrue(this.fop.isPanelVoteOpen());
	}

	@Test
	public void deliberationOpensTheVoteAtOnceWhenTheAutomaticStopIsOff() {
		setSwitch(FeatureSwitch.AUTOMATIC_BREAK_NO_VPT, false);
		juryDeliberation(3, W, W, W);
		assertTrue("the vote is open at once", this.fop.isPanelVoteOpen());
		assertNull("the votes on the lift are not kept", this.fop.getPanelReviewInitialVotes());
	}

	@Test
	public void publicBoardsWithHiddenJuryVotesShowNothingOfTheReviewVote() {
		PanelRenderer boards = new PanelRenderer();
		DecisionElementState boardState = new DecisionElementState(boards);
		boardState.setFop(this.fop);
		this.fop.getUiEventBus().register(boardState);
		reviewAfterLift(W, W, W);
		callForVotes();
		assertTrue("the board is cleared when the vote is called", awaitCondition(() -> boards.resets.get() > 0));
		reviewVotes(R, R, R);
		juryVotes(R, R, R, R);
		post(new FOPEvent.JuryDecision(this.fop.getAthleteUnderReview(), new Object(), R, true, 2));
		awaitVerdict();
		settledEvents();
		assertTrue("no jury circles, no review vote", boards.panels.stream()
		        .noneMatch(p -> !p.jury().isEmpty() || p.referees().contains("voted")
		                || p.referees().contains("red")));
	}

	@Test
	public void withoutVideoPlaybackAUnanimousJuryStopsAndRevotes() {
		Competition.getCurrent().setVideoPlaybackTechnology(false);
		setSwitch(FeatureSwitch.AUTOMATIC_BREAK_NO_VPT, true);
		lift(W, W, W);
		juryVotes(R, R, R, R);
		assertEquals(FOPState.BREAK, this.fop.getState());
		assertEquals(BreakType.JURY, this.fop.getBreakType());
		assertTrue("automatic jury deliberation", this.fop.isJuryReview());
		assertFalse("not an Adjudication Panel Review", this.fop.isPanelReview());
		assertFalse("summoning the referees is the Chair's decision (7.5.8)",
		        this.recorder.summons.stream().anyMatch(s -> s.ref == 0));
		assertEquals("the jury votes are kept until the vote is called", Boolean.FALSE,
		        this.fop.getJuryMemberDecision()[0]);

		callForVotes();
		assertTrue(this.fop.isPanelVoteOpen());
		assertNull("jury votes cleared", this.fop.getJuryMemberDecision()[0]);
		reviewVotes(R);
		assertNull("the referees do not vote again", this.fop.getReviewRefereeDecision()[0]);
		juryVotes(R, R, R, R);
		assertEquals("a No Lift waits for the technical rule", FOPState.BREAK, this.fop.getState());

		post(new FOPEvent.JuryDecision(this.fop.getAthleteUnderReview(), new Object(), R, true, 4));
		UIEvent.JuryNotification verdict = awaitVerdict();
		assertEquals(JuryDeliberationEventType.BAD_LIFT, verdict.getDeliberationEventType());
		assertEquals(Integer.valueOf(4), verdict.getReasonCode());
		assertFalse("the result of the vote", verdict.isChairEntered());
		assertFalse("the Speaker is only informed", verdict.isWaitForAnnouncer());
		assertEquals(FOPState.CURRENT_ATHLETE_DISPLAYED, this.fop.getState());
		assertGoodLift(false);
	}

	@Test
	public void withoutVideoPlaybackAUnanimousJuryDoesNotStopByDefault() {
		Competition.getCurrent().setVideoPlaybackTechnology(false);
		lift(W, W, W);
		juryVotes(R, R, R, R);
		assertEquals("TCRR 7.5.8: the jury deliberates by hand", FOPState.CURRENT_ATHLETE_DISPLAYED,
		        this.fop.getState());
		assertFalse(this.fop.isJuryReview());
		assertFalse("the jury votes are no longer awaited", this.fop.isJuryVotesAwaited());

		// the Chair starts the deliberation and calls the vote by hand
		post(new FOPEvent.BreakStarted(BreakType.JURY, CountdownType.INDEFINITE, 0, null, true, new Object()));
		assertTrue(this.fop.isPanelVoteCallable());
		callForVotes();
		juryVotes(R, R, R, R);
		assertEquals("a No Lift waits for the technical rule", FOPState.BREAK, this.fop.getState());
	}

	@Test
	public void withoutVideoPlaybackASplitSecondVoteLeavesTheRefereesDecision() {
		Competition.getCurrent().setVideoPlaybackTechnology(false);
		setSwitch(FeatureSwitch.AUTOMATIC_BREAK_NO_VPT, true);
		lift(W, W, W);
		juryVotes(R, R, R, R);
		callForVotes();
		juryVotes(R, R, R, W);
		assertResultWaitsForTheChair();
		confirmGoodLift();
		UIEvent.JuryNotification verdict = awaitVerdict();
		assertEquals("decision stands", JuryDeliberationEventType.GOOD_LIFT, verdict.getDeliberationEventType());
		assertFalse(verdict.isChairEntered());
		assertEquals(FOPState.CURRENT_ATHLETE_DISPLAYED, this.fop.getState());
		assertGoodLift(true);
	}

	@Test
	public void withoutVideoPlaybackAUnanimousSecondVoteReversesToGoodLift() {
		Competition.getCurrent().setVideoPlaybackTechnology(false);
		setSwitch(FeatureSwitch.AUTOMATIC_BREAK_NO_VPT, true);
		lift(R, R, R);
		juryVotes(W, W, W, W);
		assertTrue(this.fop.isJuryReview());
		callForVotes();
		juryVotes(W, W, W, W);
		confirmGoodLift();
		UIEvent.JuryNotification verdict = awaitVerdict();
		assertEquals(JuryDeliberationEventType.GOOD_LIFT, verdict.getDeliberationEventType());
		assertFalse(verdict.isWaitForAnnouncer());
		assertEquals(FOPState.CURRENT_ATHLETE_DISPLAYED, this.fop.getState());
		assertGoodLift(true);
	}

	@Test
	public void fourMemberChairDecisionWithoutVideoIsAppliedWithoutTheSpeaker() {
		fourMemberDeliberationWithoutVideo(W, W, W);
		assertTrue("the jurors may vote at once", this.fop.isPanelVoteOpen());
		juryVotes(R, R);
		post(new FOPEvent.JuryDecision(this.fop.getAthleteUnderReview(), new Object(), R, true, 2, true));
		UIEvent.JuryNotification verdict = awaitVerdict();
		assertTrue("an incomplete vote: Jury Chair Entered Decision, without VPT too", verdict.isChairEntered());
		assertFalse(verdict.isAgainstVote());
		assertFalse("the Speaker is only informed", verdict.isWaitForAnnouncer());
		assertEquals(FOPState.CURRENT_ATHLETE_DISPLAYED, this.fop.getState());
		assertGoodLift(false);
	}

	@Test
	public void withoutVideoAUnanimousRedVoteAsksTheChairForTheRule() {
		fourMemberDeliberationWithoutVideo(W, W, W);
		juryVotes(R, R, R, R);
		assertTrue("Jury Control asks for the rule", this.recorder.await(this.recorder.ruleRequests,
		        r -> r.isForVote() && !r.isCancelled()));
		assertNoDecision();
		post(new FOPEvent.JuryDecision(this.fop.getAthleteUnderReview(), new Object(), R, true, 3, true));
		UIEvent.JuryNotification verdict = awaitVerdict();
		assertEquals(Integer.valueOf(3), verdict.getReasonCode());
		assertFalse("the result of the vote", verdict.isChairEntered());
		assertFalse("the result of the vote", verdict.isAgainstVote());
		assertGoodLift(false);
	}

	@Test
	public void withoutVideoNoLiftAgainstASplitVoteIsFlagged() {
		fourMemberDeliberationWithoutVideo(W, W, W);
		// not unanimous: the referees' Good Lift stands
		juryVotes(R, R, R, W);
		assertEquals(Boolean.TRUE, this.fop.getPanelVoteMajority());
		post(new FOPEvent.JuryDecision(this.fop.getAthleteUnderReview(), new Object(), R, true, 2, true));
		UIEvent.JuryNotification verdict = awaitVerdict();
		assertTrue("Jury Chair Decision Against the Vote", verdict.isAgainstVote());
		assertFalse(verdict.isChairEntered());
		assertGoodLift(false);
	}

	@Test
	public void juryBoxNoLiftAfterARedVoteIsTheVotesDecision() {
		fourMemberDeliberationWithoutVideo(W, W, W);
		juryVotes(R, R, R, R);
		assertTrue("Jury Control asks for the rule", this.recorder.await(this.recorder.ruleRequests,
		        r -> r.isForVote() && !r.isCancelled()));
		// the Chair presses No Lift on the jury box instead of giving the rule on Jury Control
		post(new FOPEvent.JuryDecision(this.fop.getAthleteUnderReview(), new Object(), R, true, null, true));
		UIEvent.JuryNotification verdict = awaitVerdict();
		assertNull("no rule", verdict.getReasonCode());
		assertFalse("the result of the vote", verdict.isChairEntered());
		assertFalse("the result of the vote", verdict.isAgainstVote());
		assertFalse(this.fop.isJuryRuleRequested());
		assertGoodLift(false);
	}

	@Test
	public void withoutVideoChairNoLiftAsksForTheRule() {
		fourMemberDeliberationWithoutVideo(W, W, W);
		// No Lift on Jury Control
		post(new FOPEvent.JuryRuleRequest(new Object(), false));
		assertTrue("Jury Control asks for the rule", this.recorder.await(this.recorder.ruleRequests,
		        r -> !r.isForVote() && !r.isCancelled()));
		assertTrue(this.fop.isJuryRuleRequested());
		assertNoDecision();
		post(new FOPEvent.JuryDecision(this.fop.getAthleteUnderReview(), new Object(), R, true, 2, true));
		UIEvent.JuryNotification verdict = awaitVerdict();
		assertEquals(Integer.valueOf(2), verdict.getReasonCode());
		assertFalse(this.fop.isJuryRuleRequested());
		assertGoodLift(false);
	}

	@Test
	public void juryBoxNoLiftIsAppliedAtOnceWithoutRule() {
		fourMemberDeliberationWithoutVideo(W, W, W);
		// the event posted by MQTTMonitor for the jury box's No Lift: no confirmation, no rule
		post(new FOPEvent.JuryDecision(this.fop.getAthleteUnderReview(), new Object(), R, true, null, true));
		UIEvent.JuryNotification verdict = awaitVerdict();
		assertEquals(JuryDeliberationEventType.BAD_LIFT, verdict.getDeliberationEventType());
		assertNull("no rule", verdict.getReasonCode());
		assertFalse(verdict.isSpeakerEntered());
		assertTrue("no vote: Jury Chair Entered Decision", verdict.isChairEntered());
		assertFalse(verdict.isAgainstVote());
		assertTrue("no rule is asked", this.recorder.ruleRequests.isEmpty());
		assertGoodLift(false);
	}

	@Test
	public void threeMemberChairDecisionIsAppliedWithoutTheSpeaker() {
		juryDeliberation(3, W, W, W);
		post(new FOPEvent.JuryDecision(this.fop.getAthleteUnderReview(), new Object(), R, true, 1));
		UIEvent.JuryNotification verdict = awaitVerdict();
		assertFalse("the Speaker announces after the decision is shown", verdict.isWaitForAnnouncer());
		assertEquals(FOPState.CURRENT_ATHLETE_DISPLAYED, this.fop.getState());
	}

	// ---------------------------------------------------------------- review labels on the displays

	@Test
	public void automaticJuryStopBecomesTheJuryVoteOnceCalled() {
		Competition.getCurrent().setVideoPlaybackTechnology(false);
		setSwitch(FeatureSwitch.AUTOMATIC_BREAK_NO_VPT, true);
		lift(W, W, W);
		juryVotes(R, R, R, R);
		assertTrue(this.fop.isJuryReview());
		assertReviewLabel(ReviewLabels.JURY_REVIEW);
		post(new FOPEvent.SummonReferee(new Object(), 0));
		assertTrue(awaitCondition(() -> this.fop.isPanelVoteOpen()));
		assertReviewLabel(ReviewLabels.JURY_VOTE);
	}
}
