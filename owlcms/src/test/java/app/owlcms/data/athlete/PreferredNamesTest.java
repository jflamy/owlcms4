/*******************************************************************************
 * Copyright © 2009-present Jean-François Lamy
 *
 * Licensed under the Non-Profit Open Software License version 3.0  ("NPOSL-3.0")
 * License text at https://opensource.org/licenses/NPOSL-3.0
 *******************************************************************************/
package app.owlcms.data.athlete;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.AfterClass;
import org.junit.BeforeClass;
import org.junit.Test;

import app.owlcms.audit.AuditOrigin;
import app.owlcms.data.athleteSort.Ranking;
import app.owlcms.data.category.Category;
import app.owlcms.data.category.Participation;
import app.owlcms.data.competition.Competition;
import app.owlcms.data.competition.CompetitionRepository;
import app.owlcms.data.config.Config;
import app.owlcms.data.jpa.JPAService;
import app.owlcms.data.records.RecordEvent;
import app.owlcms.spreadsheet.MAthlete;
import app.owlcms.spreadsheet.PAthlete;
import app.owlcms.tests.TestStartup;

/** Displays and the speaker use the preferred names, results keep the registration names. */
public class PreferredNamesTest {

	@BeforeClass
	public static void setupTests() {
		TestStartup.init();
		JPAService.init(true, true);
		Config.initConfig();
		CompetitionRepository.saveTesting(new Competition());
	}

	@AfterClass
	public static void tearDownTests() {
		JPAService.close();
	}

	private static Athlete athlete(String preferredLastName, String preferredFirstName, String speakerNotes) {
		Athlete athlete = new Athlete();
		athlete.setLastName("Registered");
		athlete.setFirstName("Anne-Marie");
		athlete.setPreferredLastName(preferredLastName);
		athlete.setPreferredFirstName(preferredFirstName);
		athlete.setSpeakerNotes(speakerNotes);
		return athlete;
	}

	@Test
	public void withoutPreferredNamesTheRegistrationNamesAreShown() {
		Athlete athlete = athlete(" ", "", null);
		assertNull(athlete.getPreferredLastName());
		assertNull(athlete.getPreferredFirstName());
		assertEquals(athlete.getFullName(), athlete.getDisplayFullName());
		assertEquals(athlete.getAbbreviatedName(), athlete.getDisplayAbbreviatedName());
		assertEquals(athlete.getFullId(), athlete.getDisplayFullId());
		assertEquals(athlete.getFullName(), athlete.getSpeakerFullName());
	}

	@Test
	public void eachPreferredNameReplacesOnlyItsRegistrationName() {
		assertEquals("REGISTERED, Sam", athlete(null, "Sam", null).getDisplayFullName());
		assertEquals("PREFERRED, Anne-Marie", athlete("Preferred", null, null).getDisplayFullName());
		assertEquals("PREFERRED, A.-M.", athlete("Preferred", null, null).getDisplayAbbreviatedName());

		Athlete both = athlete("Preferred", "Sam", null);
		assertEquals("PREFERRED, Sam", both.getDisplayFullName());
		assertEquals("results keep the registration name", "REGISTERED, Anne-Marie", both.getFullName());
		assertEquals("Registered", both.getLastName());
	}

	@Test
	public void speakerNotesFollowTheNameInParenthesesForTheSpeakerOnly() {
		Athlete athlete = athlete("Preferred", "Sam", "PREF-erd");
		assertEquals("PREFERRED, Sam (PREF-erd)", athlete.getSpeakerFullName());
		assertFalse(athlete.getDisplayFullName().contains("PREF-erd"));
		assertFalse(athlete.getDisplayAbbreviatedName().contains("PREF-erd"));
	}

	@Test
	public void theLastNameFilterFindsBothNames() {
		Athlete athlete = athlete("Preferred", null, null);
		assertTrue(athlete.lastNameStartsWith("regis"));
		assertTrue(athlete.lastNameStartsWith("PREF"));
		assertTrue(athlete.lastNameStartsWith(""));
		assertFalse(athlete.lastNameStartsWith("other"));
	}

	@Test
	public void medalSheetsUseThePreferredNameAndResultsDoNot() {
		Participation participation = new Participation(athlete("Preferred", "Sam", null), new Category());
		PAthlete result = new PAthlete(participation);
		assertEquals("REGISTERED, Anne-Marie", result.getFullName());
		assertEquals("Registered", result.getLastName());
		assertEquals("PREFERRED, Sam", result.getDisplayFullName());

		MAthlete medalist = new MAthlete(result, Ranking.TOTAL, 1, 200.0D);
		assertEquals("Preferred", medalist.getLastName());
		assertEquals("Sam", medalist.getFirstName());
		assertEquals("PREFERRED, Sam", medalist.getFullName());
		assertEquals("PREFERRED, Sam", medalist.getDisplayFullName());
		assertEquals("PREFERRED, S.", medalist.getAbbreviatedName());
	}

	@Test
	public void recordsKeepTheRegistrationNameAndAddThePreferredName() {
		RecordEvent record = new RecordEvent();
		record.copyNamesFrom(athlete("Preferred", "Sam", null));
		assertEquals("REGISTERED, Anne-Marie", record.getAthleteName());
		assertEquals("PREFERRED, Sam", record.getPreferredAthleteName());

		record.copyNamesFrom(athlete(null, null, "notes only"));
		assertNull(record.getPreferredAthleteName());
	}

	@Test
	public void aCardSaveDoesNotOverwriteThePreferredNames() {
		Athlete created = AthleteRepository.save(athlete(null, null, null));
		Athlete openedBefore = AthleteRepository.findById(created.getId());
		AthleteMetadata original = AthleteMetadata.from(created);
		assertTrue(AthleteRepository.saveMetadata(created.getId(),
		        new AthleteMetadata(original.firstName(), original.lastName(), "Sam", "Preferred", "PREF-erd",
		                original.team(), original.federationCodes(), original.eligibleForIndividualRanking(),
		                original.individualEligibilityStatus(), original.extraTime()),
		        created.getMetadataUpdatedAt(), AuditOrigin.system("preferred names test")).saved());

		openedBefore.setSnatch1Declaration("80");
		AthleteRepository.saveNoMetadata(openedBefore);

		Athlete reloaded = AthleteRepository.findById(created.getId());
		assertEquals("80", reloaded.getSnatch1Declaration());
		assertEquals("PREFERRED, Sam (PREF-erd)", reloaded.getSpeakerFullName());
	}
}
