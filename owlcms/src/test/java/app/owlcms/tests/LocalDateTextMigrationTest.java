package app.owlcms.tests;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.sql.Date;
import java.time.LocalDate;
import java.util.TimeZone;

import org.junit.AfterClass;
import org.junit.Before;
import org.junit.BeforeClass;
import org.junit.Test;

import app.owlcms.data.athlete.Gender;
import app.owlcms.data.athleteSort.Ranking;
import app.owlcms.data.competition.Competition;
import app.owlcms.data.config.Config;
import app.owlcms.data.jpa.JPAService;
import app.owlcms.data.jpa.LocalDateTextMigration;
import app.owlcms.data.records.RecordEvent;
import app.owlcms.data.records.RecordRepository;

public class LocalDateTextMigrationTest {

	private static long nextId = 1000L;

	@BeforeClass
	public static void setUpDatabase() {
		TestStartup.init();
		JPAService.init(true, true);
		Config.initConfig();
	}

	@AfterClass
	public static void closeDatabase() {
		JPAService.close();
	}

	@Before
	public void resetTablesAndLegacyColumns() {
		JPAService.runInTransaction(em -> {
			em.createNativeQuery("DELETE FROM RecordEvent").executeUpdate();
			em.createNativeQuery("DELETE FROM Competition").executeUpdate();
			em.createNativeQuery("ALTER TABLE RecordEvent DROP COLUMN IF EXISTS birthDate").executeUpdate();
			em.createNativeQuery("ALTER TABLE RecordEvent DROP COLUMN IF EXISTS recordDate").executeUpdate();
			em.createNativeQuery("ALTER TABLE Competition DROP COLUMN IF EXISTS competitionDate").executeUpdate();
			em.createNativeQuery("ALTER TABLE Competition DROP COLUMN IF EXISTS competitionEndDate").executeUpdate();
			return null;
		});
	}

	@Test
	public void persistsLocalDatesAsIsoTextIndependentOfJvmTimeZone() {
		TimeZone original = TimeZone.getDefault();
		try {
			TimeZone.setDefault(TimeZone.getTimeZone("Pacific/Honolulu"));
			LocalDate recordDate = LocalDate.of(2026, 1, 1);
			LocalDate birthDate = LocalDate.of(2003, 12, 31);
			LocalDate compStart = LocalDate.of(2026, 8, 25);
			LocalDate compEnd = LocalDate.of(2026, 8, 30);

			Long recordId = JPAService.runInTransaction(em -> {
				RecordEvent rec = new RecordEvent();
				rec.setId(++nextId);
				rec.setRecordFederation("IWF");
				rec.setRecordName("World");
				rec.setAgeGrp("SR");
				rec.setGender(Gender.M);
				rec.setRecordLift(Ranking.SNATCH);
				rec.setRecordValue(150.0);
				rec.setRecordDate(recordDate);
				rec.setBirthDate(birthDate);
				em.persist(rec);
				return rec.getId();
			});

			Long compId = JPAService.runInTransaction(em -> {
				Competition comp = new Competition();
				comp.setCompetitionDate(compStart);
				comp.setCompetitionEndDate(compEnd);
				em.persist(comp);
				return comp.getId();
			});

			// Verify raw database storage is ISO-8601 text
			JPAService.runInTransaction(em -> {
				Object[] recRow = (Object[]) em.createNativeQuery(
				        "SELECT isoRecordDate, isoBirthDate FROM RecordEvent WHERE id = ?")
				        .setParameter(1, recordId)
				        .getSingleResult();
				assertEquals("2026-01-01", recRow[0]);
				assertEquals("2003-12-31", recRow[1]);

				Object[] compRow = (Object[]) em.createNativeQuery(
				        "SELECT isoCompetitionDate, isoCompetitionEndDate FROM Competition WHERE id = ?")
				        .setParameter(1, compId)
				        .getSingleResult();
				assertEquals("2026-08-25", compRow[0]);
				assertEquals("2026-08-30", compRow[1]);
				return null;
			});

			// Read back under a distant timezone and verify zero day shift
			TimeZone.setDefault(TimeZone.getTimeZone("Europe/Moscow"));
			JPAService.runInTransaction(em -> {
				em.getEntityManagerFactory().getCache().evictAll();
				em.clear();
				RecordEvent loadedRec = em.find(RecordEvent.class, recordId);
				assertEquals(recordDate, loadedRec.getRecordDate());
				assertEquals(birthDate, loadedRec.getBirthDate());

				Competition loadedComp = em.find(Competition.class, compId);
				assertEquals(compStart, loadedComp.getCompetitionDate());
				assertEquals(compEnd, loadedComp.getCompetitionEndDate());
				return null;
			});
		} finally {
			TimeZone.setDefault(original);
		}
	}

	@Test
	public void jpqlEqualityOnRecordDateWorksWithIsoStringConverter() {
		LocalDate targetDate = LocalDate.of(2026, 8, 25);
		RecordEvent rec = new RecordEvent();
		rec.setId(++nextId);
		rec.setRecordFederation("IWF");
		rec.setRecordName("World");
		rec.setAgeGrp("SR");
		rec.setAgeGrpLower(15);
		rec.setAgeGrpUpper(999);
		rec.setBwCatLower(73);
		rec.setBwCatUpper(81);
		rec.setGender(Gender.M);
		rec.setRecordLift(Ranking.SNATCH);
		rec.setRecordValue(165.0);
		rec.setAthleteName("DOE John");
		rec.setRecordDate(targetDate);
		rec.setEvent("Championships");
		rec.setEventLocation("Montreal");
		rec.setGroupNameString("A");

		JPAService.runInTransaction(em -> {
			em.persist(rec);
			return null;
		});

		Long count = JPAService.runInTransaction(em -> em.createQuery(
		        "SELECT COUNT(rec) FROM RecordEvent rec WHERE rec.recordDate = :d", Long.class)
		        .setParameter("d", targetDate)
		        .getSingleResult());
		assertEquals(Long.valueOf(1L), count);

		assertTrue(RecordRepository.findAll().stream()
		        .anyMatch(r -> targetDate.equals(r.getRecordDate())));
	}

	@Test
	public void migratesLegacyDateColumnsVerbatimAndIsIdempotent() {
		addLegacyDateColumns();
		Long recordId = insertRecordWithLegacyDates(
		        LocalDate.of(2026, 1, 1), LocalDate.of(2003, 12, 2), null, null);
		Long compId = insertCompetitionWithLegacyDates(
		        LocalDate.of(2026, 5, 10), LocalDate.of(2026, 5, 12), null, null);

		runMigration();
		assertRecordDates(recordId, LocalDate.of(2026, 1, 1), LocalDate.of(2003, 12, 2));
		assertCompetitionDates(compId, LocalDate.of(2026, 5, 10), LocalDate.of(2026, 5, 12));

		runMigration();
		assertRecordDates(recordId, LocalDate.of(2026, 1, 1), LocalDate.of(2003, 12, 2));
		assertCompetitionDates(compId, LocalDate.of(2026, 5, 10), LocalDate.of(2026, 5, 12));
	}

	@Test
	public void doesNotOverwriteExistingIsoDates() {
		addLegacyDateColumns();
		Long recordId = insertRecordWithLegacyDates(
		        LocalDate.of(2020, 1, 1), LocalDate.of(1999, 1, 1),
		        LocalDate.of(2026, 8, 25), LocalDate.of(2004, 6, 15));
		Long compId = insertCompetitionWithLegacyDates(
		        LocalDate.of(2020, 1, 1), LocalDate.of(2020, 1, 2),
		        LocalDate.of(2026, 9, 1), LocalDate.of(2026, 9, 5));

		runMigration();

		assertRecordDates(recordId, LocalDate.of(2026, 8, 25), LocalDate.of(2004, 6, 15));
		assertCompetitionDates(compId, LocalDate.of(2026, 9, 1), LocalDate.of(2026, 9, 5));
	}

	@Test
	public void acceptsNewDatabaseWithoutLegacyColumns() {
		runMigration();
	}

	private static void addLegacyDateColumns() {
		JPAService.runInTransaction(em -> {
			em.createNativeQuery("ALTER TABLE RecordEvent ADD birthDate DATE").executeUpdate();
			em.createNativeQuery("ALTER TABLE RecordEvent ADD recordDate DATE").executeUpdate();
			em.createNativeQuery("ALTER TABLE Competition ADD competitionDate DATE").executeUpdate();
			em.createNativeQuery("ALTER TABLE Competition ADD competitionEndDate DATE").executeUpdate();
			return null;
		});
	}

	private static Long insertRecordWithLegacyDates(LocalDate legacyRecordDate, LocalDate legacyBirthDate,
	        LocalDate isoRecordDate, LocalDate isoBirthDate) {
		return JPAService.runInTransaction(em -> {
			RecordEvent rec = new RecordEvent();
			rec.setId(++nextId);
			rec.setRecordDate(isoRecordDate);
			rec.setBirthDate(isoBirthDate);
			em.persist(rec);
			em.flush();
			em.createNativeQuery("UPDATE RecordEvent SET recordDate = ?, birthDate = ? WHERE id = ?")
			        .setParameter(1, Date.valueOf(legacyRecordDate))
			        .setParameter(2, Date.valueOf(legacyBirthDate))
			        .setParameter(3, rec.getId())
			        .executeUpdate();
			return rec.getId();
		});
	}

	private static Long insertCompetitionWithLegacyDates(LocalDate legacyStart, LocalDate legacyEnd,
	        LocalDate isoStart, LocalDate isoEnd) {
		return JPAService.runInTransaction(em -> {
			Competition comp = new Competition();
			comp.setCompetitionDate(isoStart);
			comp.setCompetitionEndDate(isoEnd);
			em.persist(comp);
			em.flush();
			em.createNativeQuery("UPDATE Competition SET competitionDate = ?, competitionEndDate = ? WHERE id = ?")
			        .setParameter(1, Date.valueOf(legacyStart))
			        .setParameter(2, Date.valueOf(legacyEnd))
			        .setParameter(3, comp.getId())
			        .executeUpdate();
			return comp.getId();
		});
	}

	private static void runMigration() {
		JPAService.runInTransaction(em -> {
			LocalDateTextMigration.migrate(em);
			em.getEntityManagerFactory().getCache().evictAll();
			return null;
		});
	}

	private static void assertRecordDates(Long id, LocalDate expectedRecordDate, LocalDate expectedBirthDate) {
		JPAService.runInTransaction(em -> {
			em.clear();
			RecordEvent rec = em.find(RecordEvent.class, id);
			assertEquals(expectedRecordDate, rec.getRecordDate());
			assertEquals(expectedBirthDate, rec.getBirthDate());
			return null;
		});
	}

	private static void assertCompetitionDates(Long id, LocalDate expectedStart, LocalDate expectedEnd) {
		JPAService.runInTransaction(em -> {
			em.clear();
			Competition comp = em.find(Competition.class, id);
			assertEquals(expectedStart, comp.getCompetitionDate());
			assertEquals(expectedEnd, comp.getCompetitionEndDate());
			return null;
		});
	}
}
