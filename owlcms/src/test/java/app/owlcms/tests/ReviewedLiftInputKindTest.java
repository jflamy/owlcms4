package app.owlcms.tests;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

import java.util.Arrays;

import org.junit.Test;
import org.junit.experimental.categories.Category;

import app.owlcms.fieldofplay.FOPEvent;
import app.owlcms.fieldofplay.FOPState;
import app.owlcms.fieldofplay.InputKind;

/**
 * How the decision on the lift under review was entered (announcer, single referee, three referees) is kept
 * after the next clock.
 */
@Category(SlowCategory.class)
public class ReviewedLiftInputKindTest extends JuryReviewFixture {

	// ---------------------------------------------------------------- phase A: the lift

	@Test
	public void announcerDecisionStaysASingleDecisionAfterTheNextClock() {
		post(new FOPEvent.TimeStarted(new Object()));
		post(new FOPEvent.TimeStopped(new Object()));
		post(new FOPEvent.DecisionUpdate(new Object(), -1, W));
		assertNotNull("the lift was recorded", this.fop.getAthleteUnderReview());
		assertEquals(InputKind.ANNOUNCER_ENTRY, this.fop.getReviewedLiftInputKind());

		// the lift of the athlete under review can still be challenged once the next clock has started
		post(new FOPEvent.TimeStarted(new Object(), true));
		assertEquals(FOPState.TIME_RUNNING, this.fop.getState());
		assertNull("the live lights are cleared", this.fop.getCurrentInputKind());
		assertEquals(Arrays.asList(W, W, W), Arrays.asList(this.fop.getReviewedLiftRefereeDecision()));
		assertEquals("still an announcer decision", InputKind.ANNOUNCER_ENTRY, this.fop.getReviewedLiftInputKind());
	}

	@Test
	public void threeRefereeDecisionKeepsItsInputKindAfterTheNextClock() {
		lift(W, W, R);
		juryVotes(W, W, W, W);
		post(new FOPEvent.TimeStarted(new Object()));
		assertEquals(FOPState.TIME_RUNNING, this.fop.getState());
		assertEquals(InputKind.THREE_REFEREE_INPUT, this.fop.getReviewedLiftInputKind());
	}
}
