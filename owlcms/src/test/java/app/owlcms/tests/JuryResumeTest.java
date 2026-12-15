package app.owlcms.tests;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;

import org.junit.Test;
import org.junit.experimental.categories.Category;

import app.owlcms.fieldofplay.CountdownType;
import app.owlcms.fieldofplay.FOPEvent;
import app.owlcms.fieldofplay.FOPState;
import app.owlcms.init.OwlcmsSession;
import app.owlcms.uievents.BreakType;
import app.owlcms.uievents.JuryDeliberationEventType;

/**
 * Resume on Jury Control and the jury box: it ends interruptions and reviews, clears the lights when nothing
 * is under way, and leaves countdowns to the announcer.
 */
@Category(SlowCategory.class)
public class JuryResumeTest extends JuryReviewFixture {

	// ---------------------------------------------------------------- phase A: the lift

	@Test
	public void juryResumeEndsANormalBreakLikeBreakManagement() {
		post(new FOPEvent.BreakStarted(BreakType.TECHNICAL, CountdownType.INDEFINITE, 0, null, true, new Object()));
		assertEquals(FOPState.BREAK, this.fop.getState());

		post(new FOPEvent.JuryResume(new Object()));

		assertEquals(FOPState.CURRENT_ATHLETE_DISPLAYED, this.fop.getState());
		assertTrue("an ordinary break does not add a jury reset", this.recorder.displayResets.isEmpty());
	}

	@Test
	public void juryResumeDuringAnActiveLiftIsANoOp() {
		post(new FOPEvent.TimeStarted(new Object()));
		assertEquals(FOPState.TIME_RUNNING, this.fop.getState());

		post(new FOPEvent.JuryResume(new Object()));

		assertEquals(FOPState.TIME_RUNNING, this.fop.getState());
		assertTrue(this.recorder.displayResets.isEmpty());
	}

	@Test
	public void juryResumeEndsADeliberation() {
		this.fop.setJurySize(3);
		lift(W, W, R);
		juryVotes(W, W, W);
		post(new FOPEvent.BreakStarted(BreakType.JURY, CountdownType.INDEFINITE, 0, null, true, new Object()));
		assertEquals(BreakType.JURY, this.fop.getBreakType());
		assertTrue("the vote opens at once", this.fop.isPanelVoteOpen());

		post(new FOPEvent.JuryResume(new Object()));

		assertTrue("lifting resumes", awaitCondition(() -> this.fop.getState() != FOPState.BREAK));
		assertFalse("the unfinished vote is abandoned", this.fop.isPanelVoteOpen());
		assertTrue(this.recorder.await(this.recorder.notifications,
		        n -> n.getDeliberationEventType() == JuryDeliberationEventType.END_JURY_BREAK));
	}

	@Test
	public void juryResumeWithNothingUnderWayClearsTheJuryLights() {
		this.fop.setJurySize(3);
		lift(R, R, W);
		juryVotes(W, W, W);
		assertEquals(FOPState.CURRENT_ATHLETE_DISPLAYED, this.fop.getState());
		assertFalse(this.fop.isJuryVotesAwaited());
		boolean challengeAllowed = this.fop.isChallengeAllowed();
		long clockResets = clockResets();

		post(new FOPEvent.JuryResume(new Object()));

		assertTrue("the jury box and the jury displays are told",
		        this.recorder.await(this.recorder.displayResets, r -> true));
		assertEquals("lifting is unchanged", FOPState.CURRENT_ATHLETE_DISPLAYED, this.fop.getState());
		assertEquals("referee lights cleared", Arrays.asList(null, null, null),
		        Arrays.asList(this.fop.getRefereeDecision()));
		assertNull("jury lights cleared", this.fop.getJuryMemberDecision()[0]);
		assertFalse(this.fop.isJuryTopLineDecisionActive());
		assertEquals("the lift keeps its decision", Arrays.asList(R, R, W),
		        Arrays.asList(this.fop.getReviewedLiftRefereeDecision()));
		assertEquals("a challenge is still possible", challengeAllowed, this.fop.isChallengeAllowed());
		assertEquals("no clock reset: the scoreboards keep their own clearing", clockResets, clockResets());
	}

	@Test
	public void juryResumeDuringACountdownClearsTheLightsAndKeepsTheCountdown() {
		this.fop.setJurySize(3);
		lift(W, W, W);
		juryVotes(W, W, W);
		post(new FOPEvent.BreakStarted(BreakType.FIRST_CJ, CountdownType.DURATION, 600_000, null, true,
		        new Object()));
		assertEquals(BreakType.FIRST_CJ, this.fop.getBreakType());

		post(new FOPEvent.JuryResume(new Object()));

		assertTrue(this.recorder.await(this.recorder.displayResets, r -> true));
		assertEquals("the countdown belongs to the announcer", FOPState.BREAK, this.fop.getState());
		assertEquals(BreakType.FIRST_CJ, this.fop.getBreakType());
		assertTrue("the countdown still runs", this.fop.getBreakTimer().isRunning());
		assertEquals(Arrays.asList(null, null, null), Arrays.asList(this.fop.getRefereeDecision()));
		assertNull(this.fop.getJuryMemberDecision()[0]);
	}

	@Test
	public void juryResumeAbandonsPendingJuryVotesButKeepsTheDisplaysUntilTheNextClock() {
		lift(W, W, W);
		assertTrue(this.fop.isJuryVotesAwaited());
		juryVote(0, R);

		post(new FOPEvent.JuryResume(new Object()));

		assertEquals(FOPState.CURRENT_ATHLETE_DISPLAYED, this.fop.getState());
		assertFalse(this.fop.isJuryVotesAwaited());
		assertEquals("Resume leaves the vote displayed", Boolean.FALSE, this.fop.getJuryMemberDecision()[0]);
		assertTrue("Resume does not reset a display", this.recorder.displayResets.isEmpty());

		post(new FOPEvent.TimeStarted(new Object()));
		assertNull("the next clock clears the vote", this.fop.getJuryMemberDecision()[0]);
	}

	// ---------------------------------------------------------------- phase B: the review vote

	@Test
	public void juryBoxResumeEndsAReviewWaitingForTheRule() {
		reviewAfterLift(W, W, R);
		callForVotes();
		reviewVotes(W, R, R);
		juryVotes(W, R, R, R);
		assertTrue("the No Lift result waits for the rule", this.fop.getPanelVoteUpdate(this).isComplete());

		// the jury box (MQTT) has no session: the StartLifting that follows Resume must still reach this platform
		OwlcmsSession.setFop(null);
		post(new FOPEvent.JuryResume(new Object()));
		assertEquals("the review ends", FOPState.CURRENT_ATHLETE_DISPLAYED, this.fop.getState());
		assertFalse("the review vote is closed", this.fop.isPanelVoteOpen());
		assertFalse("the result is cleared", this.fop.getPanelVoteUpdate(this).isComplete());
	}
}
