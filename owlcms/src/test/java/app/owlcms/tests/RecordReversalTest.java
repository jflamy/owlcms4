/*******************************************************************************
 * Copyright © 2009-present Jean-François Lamy
 *
 * Licensed under the Non-Profit Open Software License version 3.0  ("NPOSL-3.0")
 * License text at https://opensource.org/licenses/NPOSL-3.0
 *******************************************************************************/
package app.owlcms.tests;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.io.IOException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.After;
import org.junit.AfterClass;
import org.junit.Before;
import org.junit.BeforeClass;
import org.junit.Test;

import app.owlcms.audit.AuditOrigin;
import app.owlcms.data.athlete.Athlete;
import app.owlcms.data.athlete.AthleteRepository;
import app.owlcms.data.athlete.Gender;
import app.owlcms.data.athleteSort.AthleteSorter;
import app.owlcms.data.athleteSort.Ranking;
import app.owlcms.data.competition.Competition;
import app.owlcms.data.config.Config;
import app.owlcms.data.config.FeatureSwitch;
import app.owlcms.data.group.Group;
import app.owlcms.data.group.GroupRepository;
import app.owlcms.data.jpa.JPAService;
import app.owlcms.data.platform.Platform;
import app.owlcms.data.records.PersonalRecords;
import app.owlcms.data.records.RecordConfig;
import app.owlcms.data.records.RecordEvent;
import app.owlcms.data.records.RecordRepository;
import app.owlcms.fieldofplay.FOPEvent;
import app.owlcms.fieldofplay.FieldOfPlay;
import app.owlcms.fieldofplay.MockFieldOfPlay;
import app.owlcms.fieldofplay.RecordsRebuild;
import app.owlcms.init.OwlcmsSession;

/**
 * A lift that was good and is no longer good (jury reversal, announcer or athlete card correction) must not keep the
 * records it set, and a lift that remains good may now hold them.
 */
public class RecordReversalTest {

	private static Group groupA;
	private List<Athlete> athletes;
	private final MockCountdownTimer athleteTimer = new MockCountdownTimer();

	@BeforeClass
	public static void setupTests() {
		TestStartup.init();
		JPAService.init(true, true);
		Config.initConfig();
	}

	@AfterClass
	public static void tearDownTests() {
		JPAService.close();
	}

	@Before
	public void setupTest() throws IOException {
		TestData.insertInitialData(5, true);
		RecordRepository.clearLoadedRecords();
		RecordRepository.clearNewRecords();
		RecordConfig.apply(config -> {
			config.setRecordOrder(List.of("World"));
			config.setShowAllFederations(false);
			config.setShowAllCategoryRecords(false);
		}, AuditOrigin.system("record reversal test setup"));
		JPAService.runInTransaction((em) -> {
			groupA = GroupRepository.doFindByName("A", em);
			Group groupB = GroupRepository.doFindByName("B", em);
			Group groupC = GroupRepository.doFindByName("C", em);
			TestData.deleteAllLifters(em);
			TestData.insertSampleLifters(em, 5, groupA, groupB, groupC);
			return null;
		});
		AthleteRepository.resetParticipations(false, true);
		this.athletes = AthleteRepository.findAll();
		for (Athlete athlete : this.athletes) {
			athlete.setFederationCodes("IWF");
			AthleteRepository.save(athlete);
		}
		this.athletes = AthleteRepository.findAll();
		Competition.getCurrent().setJurySize(5);
		createRecord(50.0D);
	}

	@After
	public void restoreJurySize() {
		Competition.getCurrent().setJurySize(0);
	}

	@Test
	public void rebuildWhenAGoodLiftChanges() {
		Integer[] before = { 60, -62, null, null, null, null };
		assertFalse("unchanged", RecordsRebuild.goodLiftChanged(before, new Integer[] { 60, -62, null, null, null, null }));
		assertFalse("a new no lift", RecordsRebuild.goodLiftChanged(before, new Integer[] { 60, -62, -63, null, null, null }));
		assertFalse("a no lift cleared", RecordsRebuild.goodLiftChanged(before, new Integer[] { 60, null, null, null, null, null }));
		assertTrue("a no lift made good", RecordsRebuild.goodLiftChanged(before, new Integer[] { 60, 62, null, null, null, null }));
		assertTrue("a new good lift", RecordsRebuild.goodLiftChanged(before, new Integer[] { 60, -62, 63, null, null, null }));
		assertTrue("made a no lift", RecordsRebuild.goodLiftChanged(before, new Integer[] { -60, -62, null, null, null, null }));
		assertTrue("lowered", RecordsRebuild.goodLiftChanged(before, new Integer[] { 59, -62, null, null, null, null }));
		assertTrue("cleared", RecordsRebuild.goodLiftChanged(before, new Integer[] { null, -62, null, null, null, null }));
	}

	/**
	 * The jury confirms a good lift that set a record, then reverses it: the confirmation must not create the record a
	 * second time, which the reversal would leave behind.
	 */
	@Test
	public void juryConfirmationThenReversalToNoLiftLeavesNoRecord() {
		FieldOfPlay fop = startFop();
		fop.setJurySize(3);
		Athlete lifter = fop.getCurAthlete();
		fop.fopEventPost(new FOPEvent.ExplicitDecision(lifter, this, true, true, true, true));
		assertEquals("the good lift sets the record", List.of(60.0D), provisionalValues());

		fop.fopEventPost(new FOPEvent.JuryDecision(fop.getAthleteUnderReview(), this, true, true));
		assertEquals("the confirmation keeps the one record", List.of(60.0D), provisionalValues());

		fop.fopEventPost(new FOPEvent.JuryDecision(fop.getAthleteUnderReview(), this, false, true));
		assertEquals(Integer.valueOf(-60), AthleteRepository.findById(lifter.getId()).getActualLift(1));
		assertEquals("the reversal leaves no record", List.of(), provisionalValues());
	}

	@Test
	public void juryReversalToNoLiftThenGoodLiftSetsTheRecordOnce() {
		FieldOfPlay fop = startFop();
		fop.setJurySize(3);
		Athlete lifter = fop.getCurAthlete();
		fop.fopEventPost(new FOPEvent.ExplicitDecision(lifter, this, true, true, true, true));
		fop.fopEventPost(new FOPEvent.JuryDecision(fop.getAthleteUnderReview(), this, false, true));
		assertEquals(List.of(), provisionalValues());

		fop.fopEventPost(new FOPEvent.JuryDecision(fop.getAthleteUnderReview(), this, true, true));
		assertEquals("the reversal to good sets the record again", List.of(60.0D), provisionalValues());
		fop.fopEventPost(new FOPEvent.JuryDecision(fop.getAthleteUnderReview(), this, false, true));
		assertEquals(List.of(), provisionalValues());
	}

	/**
	 * Both athletes lift 60: the first sets the record, the second only equals it. When the first lift is made a no
	 * lift, the record goes to the second athlete.
	 */
	@Test
	public void correctedLiftGivesTheRecordToTheNextAthlete() {
		FieldOfPlay fop = startFop();
		Athlete first = fop.getCurAthlete();
		fop.fopEventPost(new FOPEvent.ExplicitDecision(first, this, true, true, true, true));
		Athlete second = fop.getCurAthlete();
		assertFalse(first.getId().equals(second.getId()));
		fop.fopEventPost(new FOPEvent.ExplicitDecision(second, this, true, true, true, true));
		List<RecordEvent> records = provisionalRecords();
		assertEquals("only the first lift sets the record", 1, records.size());
		assertEquals(first.getFullName(), records.get(0).getAthleteName());

		correctFirstSnatch(fop, first, "-60");

		records = provisionalRecords();
		assertEquals(1, records.size());
		assertEquals("the record goes to the second athlete", second.getFullName(), records.get(0).getAthleteName());
		assertEquals(60.0D, records.get(0).getRecordValue(), 0.0D);
	}

	/**
	 * The first athlete's 60 is a no lift, so the second athlete's 60 is a record attempt. The announcer reverses the
	 * first lift to good, as a manual edit that keeps its time: the first athlete now holds the record at 60, and the
	 * second athlete's 60 is no longer a record attempt.
	 */
	@Test
	public void reversalToGoodSetsTheRecordForTheNextLift() {
		FieldOfPlay fop = startFop();
		Athlete first = fop.getCurAthlete();
		fop.fopEventPost(new FOPEvent.ExplicitDecision(first, this, false, false, false, false));
		Athlete second = fop.getCurAthlete();
		assertFalse(first.getId().equals(second.getId()));
		assertEquals(List.of(), provisionalValues());
		assertEquals("the next lift challenges the record", List.of(50.0D),
		        fop.getChallengedRecords().stream().map(RecordEvent::getRecordValue).toList());
		LocalDateTime decisionTime = AthleteRepository.findById(first.getId()).getLiftTime(1);
		assertNotNull(decisionTime);

		correctFirstSnatch(fop, first, "60");

		List<RecordEvent> records = provisionalRecords();
		assertEquals(1, records.size());
		assertEquals(first.getFullName(), records.get(0).getAthleteName());
		assertEquals(60.0D, records.get(0).getRecordValue(), 0.0D);
		assertEquals("the reversal keeps the time of the decision", decisionTime,
		        AthleteRepository.findById(first.getId()).getLiftTime(1));
		assertEquals(second.getId(), fop.getCurAthlete().getId());
		assertEquals("60 no longer beats the record", List.of(),
		        fop.getChallengedRecords().stream().map(RecordEvent::getRecordValue).toList());
	}

	/**
	 * A result typed on the athlete card has no lift time. While the session is open its time is estimated in memory
	 * for the rebuild, never saved.
	 */
	@Test
	public void typedResultWithoutTimeHoldsTheRecordAfterACorrection() {
		FieldOfPlay fop = startFop();
		Athlete first = fop.getCurAthlete();
		fop.fopEventPost(new FOPEvent.ExplicitDecision(first, this, true, true, true, true));
		Athlete second = fop.getCurAthlete();
		synchronized (fop) {
			Athlete stored = AthleteRepository.findById(second.getId());
			stored.setSnatch1ActualLift("60");
			Athlete saved = AthleteRepository.saveNoMetadata(stored);
			assertNull(saved.getLiftTime(1));
			fop.fopEventPost(new FOPEvent.WeightChange(this, saved, true));
		}
		assertEquals("the typed result, equal to the record, does not set one", List.of(60.0D), provisionalValues());
		assertEquals(first.getFullName(), provisionalRecords().get(0).getAthleteName());

		correctFirstSnatch(fop, first, "-60");

		List<RecordEvent> records = provisionalRecords();
		assertEquals(1, records.size());
		assertEquals(second.getFullName(), records.get(0).getAthleteName());
		assertEquals(60.0D, records.get(0).getRecordValue(), 0.0D);
		assertNull("the estimated time is not saved", AthleteRepository.findById(second.getId()).getLiftTime(1));
	}

	@Test
	public void rebuildRunsAgainWhileGoodLiftsAreCommitted() {
		assertEquals("no lift meanwhile", 1, RecordsRebuild.runPasses(null, () -> {
		}));
		AtomicInteger passes = new AtomicInteger();
		assertEquals("a lift during the first pass", 2, RecordsRebuild.runPasses(null, () -> {
			if (passes.incrementAndGet() == 1) {
				RecordsRebuild.goodLiftCommitted();
			}
		}));
		AtomicInteger busy = new AtomicInteger();
		int interrupted = RecordsRebuild.WARN_AFTER_PASSES + 2;
		assertEquals("past the warning, until a pass completes without a lift", interrupted + 1,
		        RecordsRebuild.runPasses(null, () -> {
			        if (busy.incrementAndGet() <= interrupted) {
				        RecordsRebuild.goodLiftCommitted();
			        }
		        }));
	}

	/**
	 * The records recompute and personal bests load run in sequence with the rebuilds. A good lift committed while
	 * such a task runs may have been judged against records the task changed: a rebuild follows.
	 */
	@Test
	public void goodLiftDuringARecordsTaskIsRebuilt() throws Exception {
		Athlete athlete = athleteInGroupA();
		String result = RecordsRebuild.inSequence("test task", () -> {
			// a lift on a platform, judged against records being replaced: no record was created for it
			setResult(athlete, 1, "60", LocalDateTime.now());
			AthleteRepository.save(athlete);
			RecordsRebuild.goodLiftCommitted();
			return "done";
		}).get(30, TimeUnit.SECONDS);

		assertEquals("done", result);
		assertEquals("the rebuild that follows creates the record", List.of(60.0D), provisionalValues());
	}

	@Test
	public void failedRecordsTaskReportsItsError() {
		try {
			RecordsRebuild.inSequence("test task", () -> {
				throw new IllegalStateException("refused");
			}).get(30, TimeUnit.SECONDS);
			throw new AssertionError("the error is reported");
		} catch (ExecutionException e) {
			assertTrue(e.getCause() instanceof IllegalStateException);
		} catch (Exception e) {
			throw new AssertionError(e);
		}
	}

	/** a failed clean and jerk added to the best snatch is no total */
	@Test
	public void failedCleanAndJerkSetsNoPersonalTotal() {
		Athlete athlete = athleteInGroupA();
		assertNotNull(RecordRepository.save(PersonalRecords.newBaseline(athlete, Ranking.TOTAL, 50)));
		LocalDateTime start = LocalDateTime.now().minusMinutes(30);
		setResult(athlete, 1, "100", start);
		setResult(athlete, 4, "-40", start.plusMinutes(10));
		AthleteRepository.save(athlete);

		RecordRepository.recomputeNewRecordsDuringSession();

		assertEquals(List.of(), personalProvisionalValues(Ranking.TOTAL));

		setResult(athlete, 4, "40", start.plusMinutes(10));
		AthleteRepository.save(athlete);
		RecordRepository.recomputeNewRecordsDuringSession();
		assertEquals("a good clean and jerk makes the total", List.of(140.0D), personalProvisionalValues(Ranking.TOTAL));
	}

	/** out of order (round robin or an estimated time), a lower lift after a higher one is no personal record */
	@Test
	public void lowerLiftAfterAHigherOneSetsNoPersonalRecord() {
		Athlete athlete = athleteInGroupA();
		assertNotNull(RecordRepository.save(PersonalRecords.newBaseline(athlete, Ranking.SNATCH, 100)));
		LocalDateTime start = LocalDateTime.now().minusMinutes(30);
		setResult(athlete, 1, "105", start);
		setResult(athlete, 2, "103", start.plusMinutes(5));
		AthleteRepository.save(athlete);

		RecordRepository.recomputeNewRecordsDuringSession();

		assertEquals(List.of(105.0D), personalProvisionalValues(Ranking.SNATCH));
	}

	private Athlete athleteInGroupA() {
		Athlete athlete = this.athletes.stream()
		        .filter(a -> a.getGroup() != null && groupA.getId().equals(a.getGroup().getId()))
		        .findFirst().orElseThrow();
		athlete.setValidation(false);
		return athlete;
	}

	private static void setResult(Athlete athlete, int liftNo, String result, LocalDateTime time) {
		athlete.setActualLift(liftNo, result);
		athlete.setLiftTime(liftNo, time);
	}

	private List<Double> personalProvisionalValues(Ranking lift) {
		return provisionalRecords().stream()
		        .filter(r -> PersonalRecords.isPersonal(r) && r.getRecordLift() == lift)
		        .map(RecordEvent::getRecordValue).sorted().toList();
	}

	/** the announcer's or the athlete card's correction (the time is kept), followed by the rebuild it requests */
	private void correctFirstSnatch(FieldOfPlay fop, Athlete athlete, String result) {
		synchronized (fop) {
			Athlete stored = AthleteRepository.findById(athlete.getId());
			Integer[] before = RecordsRebuild.results(stored);
			stored.setSnatch1ActualLift(result);
			Athlete saved = AthleteRepository.saveNoMetadata(stored);
			fop.fopEventPost(new FOPEvent.WeightChange(this, saved, true));
			assertTrue(RecordsRebuild.goodLiftChanged(before, RecordsRebuild.results(saved)));
		}
		try {
			// the production path: the background rebuild, then every platform reloads its records
			RecordsRebuild.request(fop, "test correction").get(30, TimeUnit.SECONDS);
		} catch (Exception e) {
			throw new AssertionError("records rebuild", e);
		}
	}

	private List<RecordEvent> provisionalRecords() {
		return RecordRepository.findAll().stream()
		        .filter(record -> groupA.getName().equals(record.getGroupNameString())).toList();
	}

	private List<Double> provisionalValues() {
		return provisionalRecords().stream().map(RecordEvent::getRecordValue).toList();
	}

	private void createRecord(double value) {
		RecordEvent record = new RecordEvent();
		record.setRecordFederation("IWF");
		record.setRecordName("World");
		record.setGender(Gender.M);
		record.setAgeGrp("SR");
		record.setAgeGrpLower(0);
		record.setAgeGrpUpper(999);
		record.setBwCatLower(0);
		record.setBwCatUpper(500);
		record.setRecordLift(Ranking.SNATCH);
		record.setRecordValue(value);
		record.setAthleteName("Record Holder");
		record.setEvent("Test Event");
		record.setEventLocation("Test City");
		record.setFileName("generated");
		assertNotNull(RecordRepository.save(record));
	}

	/** Two athletes in group A, both opening at 60. */
	private FieldOfPlay startFop() {
		Config config = Config.getCurrent();
		config.setFeatureSwitchValue(FeatureSwitch.SHOW_DECISIONS_IMMEDIATELY, false);
		Config.setCurrentTesting(config);
		FieldOfPlay fop = MockFieldOfPlay.create(this.athletes, this.athleteTimer, new MockCountdownTimer());
		fop.setDecisionTimingForTests(0, 0, 0, 0, 0);
		OwlcmsSession.setFop(fop);
		fop.testBefore();
		fop.loadGroup(groupA, this, true);
		fop.testStartLifting(groupA, fop);
		this.athletes = fop.getDisplayOrder();
		Athlete first = this.athletes.get(0);
		Athlete second = this.athletes.get(1);
		JPAService.runInTransaction(em -> {
			AthleteSorter.testAssignStartNumbers(this.athletes);
			first.setSnatch1Declaration("60");
			second.setSnatch1Declaration("60");
			em.merge(first);
			em.merge(second);
			for (int i = 2; i < this.athletes.size(); i++) {
				Athlete athlete = this.athletes.get(i);
				athlete.setGroup(null);
				em.merge(athlete);
			}
			em.flush();
			return null;
		});
		fop.loadGroup(groupA, this, true);
		fop.fopEventPost(new FOPEvent.SwitchGroup(groupA, this));
		fop.fopEventPost(new FOPEvent.StartLifting(this));
		fop.setPlatform(new Platform());
		fop.setJurySize(0);
		fop.setTestingMode(true);
		return fop;
	}
}
