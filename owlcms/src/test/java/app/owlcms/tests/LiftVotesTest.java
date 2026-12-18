package app.owlcms.tests;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;

import java.util.Arrays;
import java.util.List;

import org.junit.Test;

import app.owlcms.data.athlete.LiftVotes;
import app.owlcms.data.athlete.LiftVotesConverter;

public class LiftVotesTest {

	private final LiftVotesConverter converter = new LiftVotesConverter();

	@Test
	public void jsonKeepsTheVotesOfThoseWhoDidNotVoteAndOmitsWhatIsAbsent() {
		LiftVotes votes = LiftVotes.orEmpty(null).withInitialReferees(1, Arrays.asList(true, null, false));

		String json = this.converter.convertToDatabaseColumn(votes);

		assertEquals("{\"1\":{\"initial\":{\"referees\":[true,null,false]}}}", json);
		assertEquals(votes, this.converter.convertToEntityAttribute(json));
	}

	@Test
	public void aFullRecordSurvivesTheRoundTrip() {
		LiftVotes votes = LiftVotes.orEmpty(null)
		        .withInitialJury(4, List.of(true, false, true))
		        .withDecision(4,
		                new LiftVotes.Review(LiftVotes.CHALLENGE, 0, null, null, null),
		                new LiftVotes.Decision(false, 2, "VAR"));

		assertEquals(votes, this.converter.convertToEntityAttribute(this.converter.convertToDatabaseColumn(votes)));
	}

	@Test
	public void unknownPropertiesAreIgnored() {
		LiftVotes votes = this.converter.convertToEntityAttribute(
		        "{\"2\":{\"decision\":{\"good\":true,\"source\":\"VOTE\",\"later\":1},\"later\":{}}}");

		assertEquals(new LiftVotes.Decision(true, null, LiftVotes.VOTE), votes.lift(2).decision());
	}

	@Test
	public void nothingRecordedIsStoredAsNull() {
		LiftVotes votes = LiftVotes.orEmpty(null).withInitialReferees(1, List.of(true, true, true)).without(1);

		assertNull(this.converter.convertToDatabaseColumn(votes));
		assertNull(this.converter.convertToEntityAttribute(null));
		assertFalse(votes.lifts().containsKey(1));
	}
}
