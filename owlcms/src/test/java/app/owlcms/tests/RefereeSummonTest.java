package app.owlcms.tests;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;
import org.junit.experimental.categories.Category;

import app.owlcms.data.competition.Competition;
import app.owlcms.data.config.FeatureSwitch;
import app.owlcms.fieldofplay.CountdownType;
import app.owlcms.fieldofplay.FOPEvent;
import app.owlcms.fieldofplay.FOPState;
import app.owlcms.uievents.BreakType;
import app.owlcms.uievents.JuryDeliberationEventType;
import app.owlcms.uievents.ReviewLabels;
import app.owlcms.uievents.UIEvent;

/**
 * Summoning the referees: the JURY.Summon break (Jury - Referee Discussion), Summon All as Call for Votes, and
 * summons during reviews and other breaks.
 */
@Category(SlowCategory.class)
public class RefereeSummonTest extends JuryReviewFixture {

	// ---------------------------------------------------------------- clock start in each phase of the review

	@Test
	public void resumeAfterASummonDoesNotLeaveTheJuryVotesAwaited() {
		reviewAfterLift(W, W, W);
		callForVotes();
		reviewVotes(W, W, W);
		juryVotes(W, W, W, W);
		confirmGoodLift();
		awaitVerdict();
		assertEquals("the break ends by itself", FOPState.CURRENT_ATHLETE_DISPLAYED, this.fop.getState());
		assertFalse("the review is over", this.fop.isPanelReview());
		// the attempt boards show the jury decision card for 5 s; the Chair's Resume ends the cycle
		post(new FOPEvent.JuryResume(new Object()));

		// next lift, the jury does not vote; the Chair summons the referees, deliberates, then resumes
		lift(W, W, W);
		post(new FOPEvent.SummonReferee(new Object(), 0));
		assertTrue("the referees are summoned", this.recorder.await(this.recorder.summons, r -> r.ref == 0));
		assertEquals("the summon stops lifting", FOPState.BREAK, this.fop.getState());
		assertEquals(BreakType.JURY, this.fop.getBreakType());
		assertFalse("a deliberation is not a panel review", this.fop.isPanelReview());
		post(new FOPEvent.StartLifting(new Object()));
		assertFalse(this.fop.isJuryVotesAwaited());
		post(new FOPEvent.TimeStarted(new Object()));
		assertEquals("the clock starts after the resume", FOPState.TIME_RUNNING, this.fop.getState());
	}

	@Test
	public void summonAllMeansSummonInAReviewStartedByTheChairWithoutVideo() {
		fourMemberDeliberationWithoutVideo(W, W, W);
		assertFalse(this.fop.isSummonAllVote());
		juryVotes(R, R);
		post(new FOPEvent.SummonReferee(new Object(), 0));
		assertTrue("the referees are summoned", this.recorder.await(this.recorder.summons, r -> r.ref == 0));
		assertEquals("the votes are not cleared", Boolean.FALSE, this.fop.getJuryMemberDecision()[0]);
	}

	@Test
	public void summonAllCallsTheVoteAfterAnAutomaticStopWithoutVideo() {
		Competition.getCurrent().setVideoPlaybackTechnology(false);
		setSwitch(FeatureSwitch.AUTOMATIC_BREAK_NO_VPT, true);
		lift(W, W, W);
		juryVotes(R, R, R, R);
		assertTrue(this.fop.isJuryReview());
		assertTrue("Summon All is a vote", this.fop.isSummonAllVote());
		post(new FOPEvent.SummonReferee(new Object(), 0));
		assertTrue("the vote is called", awaitCondition(() -> this.fop.isPanelVoteOpen()));
		assertNull("the jury votes are cleared", this.fop.getJuryMemberDecision()[0]);
		assertTrue("the referees are not summoned", this.recorder.summons.isEmpty());
	}

	@Test
	public void summonAllCallsTheVoteOfAThreeMemberJuryWhenTheAutomaticStopIsOn() {
		setSwitch(FeatureSwitch.AUTOMATIC_BREAK_NO_VPT, true);
		juryDeliberation(3, W, W, W);
		assertFalse("the vote is not open", this.fop.isPanelVoteOpen());
		assertTrue("Summon All is a vote", this.fop.isSummonAllVote());
		post(new FOPEvent.SummonReferee(new Object(), 0));
		assertTrue("the vote is open", awaitCondition(() -> this.fop.isPanelVoteOpen()));
		assertTrue("the referees are not summoned", this.recorder.summons.isEmpty());
	}

	@Test
	public void summonAllSummonsForAThreeMemberJuryWhenTheAutomaticStopIsOff() {
		setSwitch(FeatureSwitch.AUTOMATIC_BREAK_NO_VPT, false);
		juryDeliberation(3, W, W, W);
		assertFalse("Summon All is not a vote", this.fop.isSummonAllVote());
		post(new FOPEvent.SummonReferee(new Object(), 0));
		assertTrue("the referees are summoned", this.recorder.await(this.recorder.summons, r -> r.ref == 0));
	}

	@Test
	public void individualSummonSummonsOneRefereeWhenTheAutomaticStopIsOn() {
		setSwitch(FeatureSwitch.AUTOMATIC_BREAK_NO_VPT, true);
		juryDeliberation(3, W, W, W);
		post(new FOPEvent.SummonReferee(new Object(), 1));
		assertTrue("the referee is summoned", this.recorder.await(this.recorder.summons, r -> r.ref == 1));
		assertFalse("the vote is not opened", this.fop.isPanelVoteOpen());
	}

	@Test
	public void summonAllOutsideABreakStopsLifting() {
		lift(W, W, W);
		juryVotes(W, W, W, W);
		assertEquals(FOPState.CURRENT_ATHLETE_DISPLAYED, this.fop.getState());
		post(new FOPEvent.SummonReferee(new Object(), 0));
		assertTrue("the referees are summoned", this.recorder.await(this.recorder.summons, r -> r.ref == 0));
		assertEquals("lifting stops", FOPState.BREAK, this.fop.getState());
		assertEquals("as for summoning one referee", BreakType.JURY, this.fop.getBreakType());
		assertFalse("no vote", this.fop.isPanelVoteOpen());
		assertTrue("no vote call", this.recorder.voteCalls.isEmpty());
	}

	@Test
	public void summonDuringLiftingStartsAJurySummonBreak() {
		lift(W, W, W);
		juryVotes(W, W, W, W);
		post(new FOPEvent.SummonReferee(new Object(), 2));
		assertTrue("the referee is summoned", this.recorder.await(this.recorder.summons, r -> r.ref == 2));
		assertEquals("a jury break", BreakType.JURY, this.fop.getBreakType());
		assertTrue("JURY.Summon", this.fop.isSummonBreak());
		assertReviewLabel(ReviewLabels.JURY_DISCUSSION);
		UIEvent.JuryNotification started = awaitDeliberationStarted();
		assertTrue(started.isSummonBreak());
		assertEquals(ReviewLabels.JURY_DISCUSSION, started.getDeliberationStartedKey());
	}

	@Test
	public void summonAllDuringLiftingStartsAJurySummonBreak() {
		lift(W, W, W);
		juryVotes(W, W, W, W);
		post(new FOPEvent.SummonReferee(new Object(), 0));
		assertTrue("the referees are summoned", this.recorder.await(this.recorder.summons, r -> r.ref == 0));
		assertTrue("JURY.Summon", this.fop.isSummonBreak());
		assertReviewLabel(ReviewLabels.JURY_DISCUSSION);
		assertTrue("no vote call", this.recorder.voteCalls.isEmpty());

		// a summon is not a review: Summon All summons the referees again, it does not call for votes
		assertFalse(this.fop.isSummonAllVote());
		post(new FOPEvent.SummonReferee(new Object(), 0));
		assertTrue("summoned again", awaitCondition(
		        () -> this.recorder.summons.stream().filter(r -> r.ref == 0).count() == 2));
		assertFalse("no vote", this.fop.isPanelVoteOpen());
		assertTrue("no vote call", this.recorder.voteCalls.isEmpty());
		assertTrue("still JURY.Summon", this.fop.isSummonBreak());
	}

	@Test
	public void summonDuringATechnicalBreakSwitchesToAJurySummonBreak() {
		lift(W, W, W);
		juryVotes(W, W, W, W);
		post(new FOPEvent.BreakStarted(BreakType.TECHNICAL, CountdownType.INDEFINITE, 0, null, true, new Object()));
		assertEquals(BreakType.TECHNICAL, this.fop.getBreakType());
		post(new FOPEvent.SummonReferee(new Object(), 1));
		assertTrue("the referee is summoned", this.recorder.await(this.recorder.summons, r -> r.ref == 1));
		assertEquals("a jury break", BreakType.JURY, this.fop.getBreakType());
		assertTrue("JURY.Summon", this.fop.isSummonBreak());
		assertReviewLabel(ReviewLabels.JURY_DISCUSSION);
	}

	@Test
	public void summonDuringAMarshalBreakSwitchesToAJurySummonBreak() {
		lift(W, W, W);
		juryVotes(W, W, W, W);
		post(new FOPEvent.BreakStarted(BreakType.MARSHAL, CountdownType.INDEFINITE, 0, null, true, new Object()));
		post(new FOPEvent.SummonReferee(new Object(), 0));
		assertTrue("the referees are summoned", this.recorder.await(this.recorder.summons, r -> r.ref == 0));
		assertEquals(BreakType.JURY, this.fop.getBreakType());
		assertTrue("JURY.Summon", this.fop.isSummonBreak());
	}

	@Test
	public void summonDuringACountdownKeepsTheCountdown() {
		lift(W, W, W);
		juryVotes(W, W, W, W);
		post(new FOPEvent.BreakStarted(BreakType.FIRST_CJ, CountdownType.DURATION, 600_000, null, true,
		        new Object()));
		assertEquals(BreakType.FIRST_CJ, this.fop.getBreakType());
		assertTrue("the countdown runs", this.fop.getBreakTimer().isRunning());
		post(new FOPEvent.SummonReferee(new Object(), 1));
		assertTrue("the referee is summoned", this.recorder.await(this.recorder.summons, r -> r.ref == 1));
		assertEquals("the countdown goes on", BreakType.FIRST_CJ, this.fop.getBreakType());
		assertTrue("the countdown still runs", this.fop.getBreakTimer().isRunning());
		assertFalse("not JURY.Summon", this.fop.isSummonBreak());
	}

	@Test
	public void deliberationDuringAJurySummonBreakRelabelsIt() {
		lift(W, W, W);
		juryVotes(W, W, W, W);
		post(new FOPEvent.SummonReferee(new Object(), 1));
		assertReviewLabel(ReviewLabels.JURY_DISCUSSION);
		post(new FOPEvent.BreakStarted(BreakType.JURY, CountdownType.INDEFINITE, 0, null, true, new Object()));
		assertTrue("renamed", this.recorder.await(this.recorder.notifications,
		        n -> n.isRelabel() && n.getDeliberationEventType() == JuryDeliberationEventType.START_DELIBERATION));
		assertEquals("still a jury break", BreakType.JURY, this.fop.getBreakType());
		assertFalse("no longer JURY.Summon", this.fop.isSummonBreak());
		assertReviewLabel(ReviewLabels.PANEL_REVIEW);
		UIEvent.JuryNotification relabel = this.recorder.notifications.stream()
		        .filter(UIEvent.JuryNotification::isRelabel).findFirst().orElseThrow();
		assertEquals("JuryNotification.PanelDeliberationStarted", relabel.getDeliberationStartedKey());
	}

	@Test
	public void challengeDuringAJurySummonBreakEndsIt() {
		lift(R, R, W);
		juryVotes(R, R, R, R);
		post(new FOPEvent.SummonReferee(new Object(), 1));
		assertTrue("JURY.Summon", this.fop.isSummonBreak());
		post(new FOPEvent.BreakStarted(BreakType.CHALLENGE, CountdownType.INDEFINITE, 0, null, true, new Object()));
		assertEquals(BreakType.CHALLENGE, this.fop.getBreakType());
		assertFalse(this.fop.isSummonBreak());
		assertReviewLabel(ReviewLabels.CHALLENGE);
	}

	@Test
	public void callForVotesIsRefusedDuringAJurySummonBreak() {
		lift(W, W, W);
		juryVotes(W, W, W, W);
		post(new FOPEvent.SummonReferee(new Object(), 3));
		assertReviewLabel(ReviewLabels.JURY_DISCUSSION);
		assertFalse("no review: nothing to vote on", this.fop.isPanelVoteCallable());
		callForVotes();
		assertTrue(this.recorder.await(this.recorder.errors, n -> "PanelVoteCalled".equals(n.getFopEventString())));
		assertFalse(this.fop.isPanelVoteOpen());
		assertReviewLabel(ReviewLabels.JURY_DISCUSSION);

		// Deliberation turns the summon into a review: the vote can then be called
		post(new FOPEvent.BreakStarted(BreakType.JURY, CountdownType.INDEFINITE, 0, null, true, new Object()));
		assertTrue(this.fop.isPanelVoteCallable());
		callForVotes();
		assertTrue(awaitCondition(() -> this.fop.isPanelVoteOpen()));
		assertReviewLabel(ReviewLabels.PANEL_VOTE);
	}

	@Test
	public void resumeEndsTheJurySummonBreak() {
		lift(W, W, W);
		juryVotes(W, W, W, W);
		post(new FOPEvent.SummonReferee(new Object(), 1));
		post(new FOPEvent.JuryResume(new Object()));
		assertTrue("lifting resumes", awaitCondition(() -> this.fop.getState() != FOPState.BREAK));
		assertFalse(this.fop.isSummonBreak());
		assertTrue("a jury break ends as usual", this.recorder.await(this.recorder.notifications,
		        n -> n.getDeliberationEventType() == JuryDeliberationEventType.END_JURY_BREAK));
	}

	@Test
	public void jurySummonBreakOpensNoVoteForAThreeMemberJury() {
		this.fop.setJurySize(3);
		lift(W, W, W);
		juryVotes(W, R);
		post(new FOPEvent.SummonReferee(new Object(), 1));
		assertTrue("the referee is summoned", this.recorder.await(this.recorder.summons, r -> r.ref == 1));
		assertTrue("JURY.Summon", this.fop.isSummonBreak());
		assertFalse("a pause, not a vote", this.fop.isPanelVoteOpen());
		assertTrue("no vote call", this.recorder.voteCalls.isEmpty());
		assertEquals("the jury votes are kept", Boolean.FALSE, this.fop.getJuryMemberDecision()[1]);
		assertNotNull("and shown", this.fop.getPanelReviewInitialVotes());

		// no unfinished vote for the announcer to confirm
		post(new FOPEvent.JuryResume(new Object()));
		assertTrue("lifting resumes", awaitCondition(() -> this.fop.getState() != FOPState.BREAK));
		assertFalse(this.fop.isPanelVoteOpen());
	}

	@Test
	public void deliberationDuringAJurySummonBreakOpensTheVoteForAThreeMemberJury() {
		this.fop.setJurySize(3);
		lift(W, W, W);
		juryVotes(W, R, R);
		post(new FOPEvent.SummonReferee(new Object(), 1));
		assertFalse(this.fop.isPanelVoteOpen());

		post(new FOPEvent.BreakStarted(BreakType.JURY, CountdownType.INDEFINITE, 0, null, true, new Object()));
		assertFalse("no longer JURY.Summon", this.fop.isSummonBreak());
		assertTrue("the vote opens at once, as for a Deliberation", this.fop.isPanelVoteOpen());
		assertNull("the jury lights are cleared", this.fop.getJuryMemberDecision()[1]);
		assertNull(this.fop.getPanelReviewInitialVotes());
	}

	@Test
	public void challengeDuringAJurySummonBreakOpensTheVoteForAThreeMemberJury() {
		this.fop.setJurySize(3);
		lift(R, R, W);
		juryVotes(W, W, W);
		post(new FOPEvent.SummonReferee(new Object(), 1));
		assertFalse(this.fop.isPanelVoteOpen());

		post(new FOPEvent.BreakStarted(BreakType.CHALLENGE, CountdownType.INDEFINITE, 0, null, true, new Object()));
		assertEquals(BreakType.CHALLENGE, this.fop.getBreakType());
		assertTrue("the vote opens at once, as for a Challenge", this.fop.isPanelVoteOpen());
		assertNull("the jury lights are cleared", this.fop.getJuryMemberDecision()[0]);
	}

	@Test
	public void summonDuringADeliberationKeepsTheDeliberation() {
		lift(W, W, W);
		juryVotes(W, W, W, W);
		post(new FOPEvent.BreakStarted(BreakType.JURY, CountdownType.INDEFINITE, 0, null, true, new Object()));
		post(new FOPEvent.SummonReferee(new Object(), 1));
		assertTrue("the referee is summoned", this.recorder.await(this.recorder.summons, r -> r.ref == 1));
		assertFalse("not JURY.Summon", this.fop.isSummonBreak());
		assertReviewLabel(ReviewLabels.PANEL_REVIEW);
	}

	@Test
	public void summoningTheTechnicalControllerIsNotABreak() {
		lift(W, W, W);
		juryVotes(W, W, W, W);
		post(new FOPEvent.SummonReferee(new Object(), 4));
		assertTrue("the TC is summoned", this.recorder.await(this.recorder.summons, r -> r.ref == 4));
		assertEquals(FOPState.CURRENT_ATHLETE_DISPLAYED, this.fop.getState());
		assertFalse(this.fop.isSummonBreak());
	}

	// ---------------------------------------------------------------- traditional 3 or 5 member jury

	@Test
	public void summonCueEndsOnceTheJuryHasDecided() {
		Competition.getCurrent().setVideoPlaybackTechnology(false);
		this.fop.setJurySize(3);
		lift(W, W, R);
		juryVotes(R, R, R);
		assertTrue("unanimous jury against the referees: Jury Control prompts the Chair",
		        this.fop.isJuryVoteAgainstReferees());
		post(new FOPEvent.BreakStarted(BreakType.JURY, CountdownType.INDEFINITE, 0, null, true, new Object()));
		juryVotes(R, R, R);
		// the Speaker enters the decision relayed by the Technical Controller
		post(new FOPEvent.JuryDecision(this.fop.getAthleteUnderReview(), new Object(), R, false));
		awaitVerdict();
		assertFalse("the jury has decided: no more prompt", this.fop.isJuryVoteAgainstReferees());
	}

	@Test
	public void threeMemberJuryWithoutVideoSummonAllSummons() {
		Competition.getCurrent().setVideoPlaybackTechnology(false);
		juryDeliberation(3, W, W, W);
		juryVotes(R);
		post(new FOPEvent.SummonReferee(new Object(), 0));
		assertTrue("the referees are summoned", this.recorder.await(this.recorder.summons, r -> r.ref == 0));
		assertEquals("the vote goes on", Boolean.FALSE, this.fop.getJuryMemberDecision()[0]);
	}
}
