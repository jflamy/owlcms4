package app.owlcms.tests;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import java.util.List;
import java.util.Map;

import org.junit.Test;
import org.junit.experimental.categories.Category;

import app.owlcms.data.athlete.Athlete;
import app.owlcms.data.athlete.AthleteRepository;
import app.owlcms.data.athlete.LiftVotes;
import app.owlcms.data.competition.Competition;
import app.owlcms.data.export.v2.V2Json;
import app.owlcms.data.jpa.JPAService;
import app.owlcms.fieldofplay.CountdownType;
import app.owlcms.fieldofplay.FOPEvent;
import app.owlcms.uievents.BreakType;
import tools.jackson.databind.JsonNode;

/** The votes and jury decision recorded on the athlete, as read back from the database. */
@Category(SlowCategory.class)
public class LiftVotesRecordingTest extends JuryReviewFixture {

	@Test
	public void aJuryThatAgreesIsRecordedWithoutReview() {
		lift(W, W, R);
		juryVotes(W, W, W);
		assertEquals("an incomplete jury vote is not recorded", null, stored().initial().jury());
		juryVote(3, R);

		assertEquals(List.of(W, W, R), stored().initial().referees());
		assertEquals(List.of(W, W, W, R), stored().initial().jury());
		assertNull(stored().review());
		assertNull(stored().decision());
	}

	@Test
	public void startingTheClockVoidsAnIncompleteJuryVote() {
		lift(W, W, R);
		juryVotes(W, W);
		post(new FOPEvent.TimeStarted(new Object(), true));
		juryVote(2, W);
		juryVote(3, W);

		assertEquals(List.of(W, W, R), stored().initial().referees());
		assertNull(stored().initial().jury());
	}

	@Test
	public void aPanelChallengeThatKeepsTheDecision() {
		lift(R, R, W);
		juryVotes(R, R, W, R);
		challenge();
		callForVotes();
		reviewVotes(R, R, W);
		juryVotes(R, W, R, R);
		decide(R, 2);

		assertEquals(List.of(R, R, W, R), stored().initial().jury());
		assertEquals(new LiftVotes.Review(LiftVotes.CHALLENGE, 7, 1, List.of(R, R, W), List.of(R, W, R, R)),
		        stored().review());
		assertEquals(new LiftVotes.Decision(R, 2, LiftVotes.VOTE), stored().decision());
	}

	@Test
	public void onlyTheLastVoteIsKept() {
		lift(R, R, W);
		juryVotes(R, R, W, R);
		challenge();
		callForVotes();
		reviewVotes(R, R, R);
		juryVotes(R, R, R, R);
		post(new FOPEvent.PanelVoteCancelled(new Object()));
		callForVotes();
		reviewVotes(W, W, W);
		juryVotes(W, W, W, W);
		confirmGoodLift();
		awaitVerdict();

		assertEquals(List.of(R, R, W, R), stored().initial().jury());
		assertEquals(new LiftVotes.Review(LiftVotes.CHALLENGE, 7, 2, List.of(W, W, W), List.of(W, W, W, W)),
		        stored().review());
		assertEquals(new LiftVotes.Decision(W, null, LiftVotes.VOTE), stored().decision());
	}

	@Test
	public void theChairReplacingAnIncompleteVoteKeepsNoVotes() {
		lift(R, R, W);
		juryVotes(R, R, W, R);
		challenge();
		callForVotes();
		reviewVotes(W, W);
		juryVote(0, W);
		decide(W, null);

		assertEquals(new LiftVotes.Review(LiftVotes.CHALLENGE, 7, null, null, null), stored().review());
		assertEquals(new LiftVotes.Decision(W, null, LiftVotes.CHAIR), stored().decision());
	}

	@Test
	public void aDeliberationWithoutVideoHasNoRefereeVotes() {
		Competition.getCurrent().setVideoPlaybackTechnology(false);
		lift(R, R, W);
		juryVotes(W, W, R, W);
		deliberation();
		juryVotes(W, W, W, W);
		confirmGoodLift();
		awaitVerdict();

		assertEquals(List.of(W, W, R, W), stored().initial().jury());
		assertEquals(new LiftVotes.Review(LiftVotes.DELIBERATION, 4, 1, null, List.of(W, W, W, W)),
		        stored().review());
		assertEquals(new LiftVotes.Decision(W, null, LiftVotes.VOTE), stored().decision());
	}

	@Test
	public void aDecisionThatStandsAsCalledHasReasonZero() {
		this.fop.setJurySize(3);
		lift(R, R, W);
		juryVotes(R, W, R);
		deliberation();
		juryVotes(R, W, R);
		decide(R, null);

		assertEquals(new LiftVotes.Review(LiftVotes.DELIBERATION, 3, 1, null, List.of(R, W, R)), stored().review());
		assertEquals(new LiftVotes.Decision(R, 0, LiftVotes.VOTE), stored().decision());
	}

	@Test
	public void theV2ExportCarriesTheVotesAndTheImportRestoresThem() throws Exception {
		lift(W, W, R);
		juryVotes(W, W, W, R);
		Long id = this.fop.getAthleteUnderReview().getId();
		Athlete athlete = AthleteRepository.findById(id);

		JsonNode json = V2Json.toJson(athlete);

		assertEquals("[true,true,false]", json.get("liftVotes").get("1").get("initial").get("referees").toString());
		// as in an import of a competition, the lifting rules are not checked while the athlete is loaded
		Athlete.setSkipValidationsDuringImport(true);
		try {
			Athlete restored = JPAService.runInTransaction(em -> V2Json.toAthlete(json, em, Map.of()));
			assertEquals(athlete.getLiftVotes(), restored.getLiftVotes());
		} finally {
			Athlete.setSkipValidationsDuringImport(false);
		}
	}

	private void challenge() {
		post(new FOPEvent.BreakStarted(BreakType.CHALLENGE, CountdownType.INDEFINITE, 0, null, true, new Object()));
	}

	private void deliberation() {
		post(new FOPEvent.BreakStarted(BreakType.JURY, CountdownType.INDEFINITE, 0, null, true, new Object()));
	}

	private void decide(boolean good, Integer reason) {
		post(new FOPEvent.JuryDecision(this.fop.getAthleteUnderReview(), new Object(), good, true, reason, true));
		awaitVerdict();
	}

	private LiftVotes.LiftVote stored() {
		Long id = this.fop.getAthleteUnderReview().getId();
		return AthleteRepository.findById(id).getLiftVotes().lift(1);
	}
}
