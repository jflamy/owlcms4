package app.owlcms.tests;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.List;

import org.junit.Test;
import org.junit.experimental.categories.Category;

import app.owlcms.data.config.FeatureSwitch;
import app.owlcms.displays.scoreboard.LowerThirdReview;
import app.owlcms.fieldofplay.CountdownType;
import app.owlcms.fieldofplay.FOPEvent;
import app.owlcms.fieldofplay.FOPState;
import app.owlcms.uievents.BreakType;
import app.owlcms.uievents.ReviewLabels;

/**
 * What the lower thirds show instead of the current athlete, derived from the platform alone: a display that attaches
 * at any moment, or misses an event, shows the same thing.
 */
@Category(SlowCategory.class)
public class LowerThirdReviewTest extends JuryReviewFixture {

	private static final String E = "empty";
	private static final String V = "voted";
	private static final String WH = "white";
	private static final String RD = "red";

	@Test
	public void theDecisionShowsTheAthleteWhoLifted() {
		lift(R, R, W);
		LowerThirdReview review = review(true);
		assertNotNull("the decision is shown", review);
		assertEquals(this.athlete.getId(), review.athlete().getId());
		assertEquals("first snatch", 0, review.liftIndex());
		assertEquals(List.of(RD, RD, WH), review.referees());
		assertEquals("the jury has not voted", List.of(E, E, E, E), review.jury());
		assertNull("no review", review.statusKey());
		assertEquals(Boolean.FALSE, review.outcome());
	}

	@Test
	public void panelReviewShowsTheOriginalCallThenTheVoteThenTheVerdict() {
		lift(R, R, W);
		juryVotes(W, W, W, W);
		assertPanelReviewBreak();
		LowerThirdReview review = review(true);
		assertEquals(ReviewLabels.PANEL_REVIEW, review.statusKey());
		assertEquals("the call under review", List.of(RD, RD, WH), review.referees());
		assertEquals(List.of(WH, WH, WH, WH), review.jury());

		callForVotes();
		review = review(true);
		assertEquals(ReviewLabels.PANEL_VOTE, review.statusKey());
		assertEquals("waiting for the votes", List.of(E, E, E), review.referees());
		assertEquals(List.of(E, E, E, E), review.jury());

		reviewVotes(W, W, R);
		juryVote(0, W);
		review = review(true);
		assertEquals("hidden until all have voted", List.of(V, V, V), review.referees());
		assertEquals(List.of(V, E, E, E), review.jury());

		juryVote(1, W);
		juryVote(2, W);
		juryVote(3, R);
		review = review(true);
		assertEquals("revealed together", List.of(WH, WH, RD), review.referees());
		assertEquals(List.of(WH, WH, WH, RD), review.jury());

		confirmGoodLift();
		awaitVerdict();
		review = review(true);
		assertNull("no status with the verdict", review.statusKey());
		assertEquals(Boolean.TRUE, review.verdict());
		assertEquals("the votes stay on with the verdict", List.of(WH, WH, RD), review.referees());
		assertEquals(List.of(WH, WH, WH, RD), review.jury());
		assertTrue("the verdict goes away by itself", review.refreshIn() > 0);
	}

	@Test
	public void theChairDecidingAgainstTheVoteClearsTheLights() {
		lift(R, R, W);
		juryVotes(W, W, W, W);
		callForVotes();
		reviewVotes(W, W, R);
		juryVotes(W, W, W, R);
		post(new FOPEvent.JuryDecision(this.fop.getAthleteUnderReview(), new Object(), R, true, 1, true));
		awaitVerdict();
		LowerThirdReview review = review(true);
		assertEquals(Boolean.FALSE, review.verdict());
		assertEquals(Integer.valueOf(1), review.reasonCode());
		assertEquals(List.of(), review.referees());
		assertEquals(List.of(), review.jury());
	}

	@Test
	public void juryOnlyWithoutCallForVotesShowsTheJuryWaiting() {
		this.fop.setJurySize(3);
		lift(R, R, W);
		post(new FOPEvent.BreakStarted(BreakType.JURY, CountdownType.INDEFINITE, 0, null, true, new Object()));
		LowerThirdReview review = review(true);
		assertEquals(ReviewLabels.JURY_DELIBERATION, review.statusKey());
		assertEquals("the referees do not vote again", List.of(), review.referees());
		assertEquals(List.of(E, E, E), review.jury());
		juryVote(0, W);
		assertEquals(List.of(V, E, E), review(true).jury());
	}

	@Test
	public void juryOnlyWithCallForVotesKeepsTheOriginalCallUntilTheCall() {
		setSwitch(FeatureSwitch.AUTOMATIC_BREAK_NO_VPT, true);
		this.fop.setJurySize(3);
		lift(W, W, W);
		juryVotes(R, R, R);
		LowerThirdReview review = review(true);
		assertNotNull(review.statusKey());
		assertEquals(List.of(WH, WH, WH), review.referees());
		assertEquals(List.of(RD, RD, RD), review.jury());

		callForVotes();
		review = review(true);
		assertEquals(List.of(), review.referees());
		assertEquals(List.of(E, E, E), review.jury());
	}

	@Test
	public void withoutAJuryADeliberationHasNoLights() {
		this.fop.setJurySize(0);
		lift(R, R, W);
		post(new FOPEvent.BreakStarted(BreakType.JURY, CountdownType.INDEFINITE, 0, null, true, new Object()));
		LowerThirdReview review = review(true);
		assertEquals(ReviewLabels.JURY_DELIBERATION, review.statusKey());
		assertEquals(List.of(), review.referees());
		assertEquals(List.of(), review.jury());
	}

	@Test
	public void hiddenJuryVotesShowNothingOfTheReviewVote() {
		lift(R, R, W);
		juryVotes(W, W, W, W);
		assertEquals("the call under review", List.of(RD, RD, WH), review(false).referees());
		assertEquals(List.of(), review(false).jury());
		callForVotes();
		reviewVotes(W, W, R);
		LowerThirdReview review = review(false);
		assertEquals(ReviewLabels.PANEL_VOTE, review.statusKey());
		assertEquals(List.of(), review.referees());
		assertEquals(List.of(), review.jury());
	}

	@Test
	public void theVerdictGoesAwayWhenTheNextClockStarts() {
		lift(R, R, W);
		juryVotes(W, W, W, W);
		post(new FOPEvent.JuryDecision(this.fop.getAthleteUnderReview(), new Object(), W, true, null, true));
		awaitVerdict();
		post(new FOPEvent.JuryResume(new Object()));
		assertEquals(FOPState.CURRENT_ATHLETE_DISPLAYED, this.fop.getState());
		assertEquals("the verdict stays after lifting resumes", Boolean.TRUE, review(true).verdict());
		post(new FOPEvent.TimeStarted(new Object()));
		assertNull("back to the current athlete", review(true));
		assertNull("the next clock ends the verdict", this.fop.getJuryVerdict());
	}

	@Test
	public void hiddenJuryVotesShowNothingOfTheReviewVoteWithTheVerdict() {
		lift(R, R, W);
		juryVotes(W, W, W, W);
		callForVotes();
		reviewVotes(W, W, R);
		juryVotes(W, W, W, R);
		confirmGoodLift();
		awaitVerdict();
		LowerThirdReview review = review(false);
		assertEquals(Boolean.TRUE, review.verdict());
		assertEquals(List.of(), review.referees());
		assertEquals(List.of(), review.jury());
	}

	private LowerThirdReview review(boolean showJury) {
		return LowerThirdReview.from(this.fop, showJury);
	}
}
