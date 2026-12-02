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

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.AfterClass;
import org.junit.Before;
import org.junit.BeforeClass;
import org.junit.Test;
import org.slf4j.LoggerFactory;

import com.google.common.eventbus.EventBus;

import app.owlcms.data.athlete.Athlete;
import app.owlcms.data.athlete.AthleteRepository;
import app.owlcms.data.athleteSort.AthleteSorter;
import app.owlcms.data.config.Config;
import app.owlcms.data.competition.Competition;
import app.owlcms.data.group.Group;
import app.owlcms.data.group.GroupRepository;
import app.owlcms.data.jpa.JPAService;
import app.owlcms.data.athlete.Gender;
import app.owlcms.data.athleteSort.Ranking;
import app.owlcms.data.records.RecordConfig;
import app.owlcms.data.records.RecordEvent;
import app.owlcms.data.records.RecordDefinitionReader;
import app.owlcms.data.records.RecordFilter;
import app.owlcms.data.records.RecordRepository;
import app.owlcms.data.records.PersonalRecords;
import app.owlcms.fieldofplay.FOPEvent;
import app.owlcms.fieldofplay.FieldOfPlay;
import app.owlcms.fieldofplay.MockFieldOfPlay;
import app.owlcms.init.OwlcmsSession;
import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;

public class RecordsTest {
    private static Group gA;
    private static Group gB;
    private static Group gC;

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

    final Logger logger = (Logger) LoggerFactory.getLogger(RecordsTest.class);

    private List<Athlete> athletes;

    @Test
    public void personalFederationRecognitionIsExact() {
        assertTrue(PersonalRecords.isPersonalFederation("Personal"));
        assertTrue(PersonalRecords.isPersonalFederation("Personal:CAN"));
        assertFalse(PersonalRecords.isPersonalFederation("Personal:"));
        assertFalse(PersonalRecords.isPersonalFederation("Personalized"));
        assertFalse(PersonalRecords.isPersonalFederation(null));
    }

    @Test
    public void personalIdentityPreservesMembershipAndCanonicalNameFallback() {
        Athlete athlete = new Athlete();
        athlete.setMembership(" 00123 ");
        assertEquals("00123", PersonalRecords.identityFor(athlete));

        Athlete fallback = new Athlete();
        fallback.setFirstName("José");
        fallback.setLastName("Da Silva");
        fallback.setTeam("Team A");
        fallback.setYearOfBirth(2000);
        String identity = PersonalRecords.identityFor(fallback);
        assertTrue(identity.startsWith("GEN_"));
        assertEquals(16, identity.length());
        assertEquals(identity, PersonalRecords.identityFor(fallback));

        Athlete legacyFallback = new Athlete();
        legacyFallback.setMembership("GEN:" + identity.substring("GEN_".length()));
        assertEquals(identity, PersonalRecords.identityFor(legacyFallback));
    }

    @Test
    public void personalBaselineUsesFixedBoundsAndAgeGroup() {
        Athlete athlete = new Athlete();
        athlete.setMembership("CA001");
        athlete.setGender(Gender.M);

        RecordEvent baseline = PersonalRecords.newBaseline(athlete, Ranking.SNATCH, 100);

        assertEquals("Personal", baseline.getRecordFederation());
        assertEquals("CA001", baseline.getRecordName());
        assertEquals(Ranking.SNATCH, baseline.getRecordLift());
        assertEquals(100.0D, baseline.getRecordValue(), 0.0D);
        assertEquals("PB", baseline.getAgeGrp());
        assertEquals(0, baseline.getAgeGrpLower());
        assertEquals(999, baseline.getAgeGrpUpper());
        assertEquals(0, baseline.getBwCatLower());
        assertEquals(Integer.valueOf(999), baseline.getBwCatUpper());
        assertNotNull(baseline.getRecordDate());
    }

    @Test
    public void loadPersonalBestsUsesMaximumOfRegistrationAndAchievedLift() {
        assertEquals(Integer.valueOf(110),
                RecordRepository.effectivePersonalBest(100, 110));
        assertEquals(Integer.valueOf(100),
                RecordRepository.effectivePersonalBest(100, 90));
        assertEquals(Integer.valueOf(110),
                RecordRepository.effectivePersonalBest(null, 110));
        assertNull(RecordRepository.effectivePersonalBest(0, 0));
    }

    @Test
    public void excessiveImportedRecordNamesCollapseToFederations() {
        List<RecordEvent> records = List.of(
                createImportedRecord("Federation A", longRecordName(1)),
                createImportedRecord("Federation A", longRecordName(2)),
                createImportedRecord("Federation A", longRecordName(3)),
                createImportedRecord("Federation A", longRecordName(4)),
                createImportedRecord("Federation A", longRecordName(5)));
        RecordConfig config = new RecordConfig();

        assertTrue(RecordConfig.normalizeImportedRecordNames(records, config));
        assertEquals(List.of("Federation A"), config.getRecordOrder());
        assertTrue(records.stream().allMatch(record -> "Federation A".equals(record.getRecordName())));
    }

    @Test
    public void fiveShortImportedRecordNamesRemainUnchanged() {
        List<RecordEvent> records = List.of(
                createImportedRecord("Federation A", "Record 1"),
                createImportedRecord("Federation A", "Record 2"),
                createImportedRecord("Federation A", "Record 3"),
                createImportedRecord("Federation A", "Record 4"),
                createImportedRecord("Federation A", "Record 5"));
        RecordConfig config = new RecordConfig();

        assertFalse(RecordConfig.normalizeImportedRecordNames(records, config));
        assertTrue(config.getRecordOrder().isEmpty());
        assertEquals("Record 1", records.get(0).getRecordName());
    }

    private RecordEvent createImportedRecord(String federation, String recordName) {
        RecordEvent record = new RecordEvent();
        record.setRecordFederation(federation);
        record.setRecordName(recordName);
        return record;
    }

    private String longRecordName(int index) {
        return "Record name long enough to exceed the safe persisted order length " + "x".repeat(60) + index;
    }

    @Test
    public void blankImportedRecordNameDefaultsToFederation() throws Exception {
        RecordEvent record = createImportedRecord("IWF", " ");
        record.setAgeGrp("SR");

        record.fillDefaults();

        assertEquals("IWF", record.getRecordName());
    }

    @Test
    public void recordDefinitionRejectsMoreThanFiveNamesForOneFederation() {
        List<RecordEvent> records = List.of(
                createImportedRecord("Federation A", "Record 1"),
                createImportedRecord("Federation A", "Record 2"),
                createImportedRecord("Federation A", "Record 3"),
                createImportedRecord("Federation A", "Record 4"),
                createImportedRecord("Federation A", "Record 5"),
                createImportedRecord("Federation A", "Record 6"));

        assertEquals("Federation A", RecordDefinitionReader.findFederationWithTooManyRecordNames(records));
    }

    @Test
    public void recordDefinitionAllowsFiveNamesPerFederation() {
        List<RecordEvent> records = List.of(
                createImportedRecord("Federation A", "Record 1"),
                createImportedRecord("Federation A", "Record 2"),
                createImportedRecord("Federation A", "Record 3"),
                createImportedRecord("Federation A", "Record 4"),
                createImportedRecord("Federation A", "Record 5"),
                createImportedRecord("Federation B", "Record 1"),
                createImportedRecord("Federation B", "Record 2"),
                createImportedRecord("Federation B", "Record 3"),
                createImportedRecord("Federation B", "Record 4"),
                createImportedRecord("Federation B", "Record 5"));

        assertNull(RecordDefinitionReader.findFederationWithTooManyRecordNames(records));
    }

    public List<Athlete> getAthletes() {
        return athletes;
    }

//    @Test
//    public void initialCheck() {
//        final String resName = "/initialCheck.txt";
//        AthleteSorter.displayOrder(athletes);
//        AthleteSorter.testAssignStartNumbers(athletes);
//
//        Collections.shuffle(athletes);
//
//        List<Athlete> sorted = AthleteSorter.liftingOrderCopy(athletes);
//        final String actual = DebugUtils.shortDump(sorted);
//        assertEqualsToReferenceFile(resName, actual);
//    }

    @Test
    public void liftSequence4() throws InterruptedException {
        FieldOfPlay fopState = OwlcmsSession.getFop();
        EventBus fopBus = fopState.getFopEventBus();

        doLiftSequence4(fopState, fopBus, logger);
    }

    @Test
    public void provisionalCurrentFilterKeepsHighestProvisionalOnly() {
        RecordRepository.save(createRecord(100.0D, "A"));
        RecordRepository.save(createRecord(101.0D, "A"));

        List<RecordEvent> currentProvisionals = RecordRepository.findWithFilters(
                null,
                null,
                null,
                null,
                null,
                "PROVISIONAL",
                "CURRENT",
                null);

        assertEquals(1, currentProvisionals.size());
        assertEquals(101.0D, currentProvisionals.get(0).getRecordValue(), 0.001D);

        List<RecordEvent> provisionalHistory = RecordRepository.findWithFilters(
                null,
                null,
                null,
                null,
                null,
                "PROVISIONAL",
                "HISTORY",
                null);

        assertEquals(2, provisionalHistory.size());
    }

    @Test
    public void exactDuplicateProvisionalsAreSuppressed() {
        RecordEvent duplicate = createRecord(102.0D, "A");
        RecordRepository.save(duplicate);
        RecordRepository.save(createRecord(102.0D, "A"));

        List<RecordEvent> provisionalRecords = RecordRepository.findWithFilters(
                null,
                null,
                null,
                null,
                null,
                "PROVISIONAL",
                "HISTORY",
                null);

        assertEquals(1, provisionalRecords.size());
        assertNotNull(provisionalRecords.get(0));
    }

    @Test
    public void currentCompetitionProvisionalFilterUsesCompetitionDates() {
        RecordEvent current = createRecord(102.0D, "A");
        current.setEvent("Current Event");
        current.setRecordDate(LocalDate.of(2026, 8, 25));
        RecordEvent blank = createRecord(103.0D, "A");
        blank.setEvent("");
        RecordEvent stale = createRecord(104.0D, "A");
        stale.setEvent("Old Event");
        stale.setRecordDate(LocalDate.of(2026, 8, 25));
        RecordEvent renamedCurrent = createRecord(106.0D, "A");
        renamedCurrent.setEvent("Current Event With Different Spacing");
        renamedCurrent.setRecordDate(LocalDate.of(2026, 8, 26));
        RecordEvent official = createRecord(105.0D, null);
        official.setEvent("Current Event");
        official.setRecordDate(LocalDate.of(2026, 8, 26));

        List<RecordEvent> provisionalRecords = RecordFilter.keepCurrentCompetitionProvisionalRecords(
            Arrays.asList(current, blank, stale, renamedCurrent, official),
            "Current Event",
            LocalDate.of(2026, 8, 26),
            LocalDate.of(2026, 8, 30));

        assertEquals(1, provisionalRecords.size());
        assertEquals(106.0D, provisionalRecords.get(0).getRecordValue(), 0.001D);
    }

    @Test
    public void thisCompetitionRecordsMatchCompetitionDates() {
        Competition competition = Competition.getCurrent();
        competition.setCompetitionName("Current Event");
        competition.setCompetitionDate(LocalDate.of(2026, 8, 26));
        competition.setCompetitionEndDate(LocalDate.of(2026, 8, 30));

        RecordEvent matchingEvent = createRecord(102.0D, null);
        matchingEvent.setEvent("Current Event");
        matchingEvent.setRecordDate(LocalDate.of(2026, 8, 25));
        RecordRepository.save(matchingEvent);

        RecordEvent matchingDate = createRecord(103.0D, null);
        matchingDate.setEvent("Renamed Event");
        matchingDate.setRecordDate(LocalDate.of(2026, 8, 27));
        RecordRepository.save(matchingDate);

        RecordEvent staleRecord = createRecord(104.0D, null);
        staleRecord.setEvent("Old Event");
        staleRecord.setRecordDate(LocalDate.of(2026, 8, 31));
        RecordRepository.save(staleRecord);

        List<RecordEvent> currentRecords = RecordRepository.findWithFilters(
                null,
                null,
                null,
                null,
                null,
                "ALL",
                "HISTORY",
                null,
                "ACTIVE",
                true);

        assertEquals(1, currentRecords.size());
        assertEquals(103.0D, currentRecords.get(0).getRecordValue(), 0.001D);
    }

    @Test
    public void currentCompetitionFilterFallsBackToDatesForOfficialRecords() {
        RecordEvent renamedCurrent = createRecord(105.0D, null);
        renamedCurrent.setEvent("Original Event Name");
        renamedCurrent.setRecordDate(LocalDate.of(2026, 8, 27));

        assertEquals(true, RecordFilter.isCurrentCompetitionRecord(
                renamedCurrent, "Renamed Event", LocalDate.of(2026, 8, 26), LocalDate.of(2026, 8, 30)));

        renamedCurrent.setRecordDate(LocalDate.of(2026, 8, 31));
        assertEquals(false, RecordFilter.isCurrentCompetitionRecord(
                renamedCurrent, "Renamed Event", LocalDate.of(2026, 8, 26), LocalDate.of(2026, 8, 30)));
    }

    @Test
    public void currentCompetitionRecordMatchesBrokenProvisionalStatusByDateRange() {
        RecordEvent renamed = createRecord(102.0D, "A");
        renamed.setEvent("Original Event Name");
        renamed.setRecordDate(LocalDate.of(2026, 9, 5));
		renamed.setGroupNameString(null);
		RecordEvent matchingEventOutsideDates = createRecord(103.0D, "A");
		matchingEventOutsideDates.setEvent("Renamed Event");
		matchingEventOutsideDates.setRecordDate(LocalDate.of(2026, 8, 31));

        List<RecordEvent> currentRecords = RecordFilter.keepCurrentCompetitionRecords(
                Arrays.asList(renamed, matchingEventOutsideDates),
                "Renamed Event",
                LocalDate.of(2026, 9, 1),
                LocalDate.of(2026, 9, 8));

        assertEquals(List.of(renamed), currentRecords);
    }

    @Test
    public void genericProvisionalQueriesKeepStaleEventsForCleanup() {
        RecordEvent current = createRecord(102.0D, "A");
        current.setEvent("Current Event");
        RecordRepository.save(current);
        RecordEvent blank = createRecord(103.0D, "A");
        blank.setEvent("");
        RecordRepository.save(blank);
        RecordEvent stale = createRecord(104.0D, "A");
        stale.setEvent("Old Event");
        RecordRepository.save(stale);

        List<RecordEvent> provisionalRecords = RecordRepository.findWithFilters(
                null,
                null,
                null,
                null,
                null,
                "PROVISIONAL",
                "HISTORY",
                null);

        assertEquals(3, provisionalRecords.size());
    }

    @Test
    public void duplicateProvisionalsIgnoreFilename() {
        RecordEvent first = createRecord(103.0D, "A");
        first.setFileName("meet_a");
        RecordEvent second = createRecord(103.0D, "A");
        second.setFileName("meet_b");

        RecordRepository.save(first);
        RecordRepository.save(second);

        List<RecordEvent> provisionalRecords = RecordRepository.findWithFilters(
                null,
                null,
                null,
                null,
                null,
                "PROVISIONAL",
                "HISTORY",
                null);

        assertEquals(1, provisionalRecords.size());
    }

    @Test
    public void keepLatestOfficialRecordsPrunesOnlyOfficialHistory() throws Exception {
        RecordEvent lowerOfficial = createRecord(100.0D, null);
        RecordEvent bestOfficial = createRecord(105.0D, null);
        RecordEvent provisional = createRecord(104.0D, "A");

        RecordRepository.save(lowerOfficial);
        RecordRepository.save(bestOfficial);
        RecordRepository.save(provisional);

        RecordRepository.keepLatestOfficialRecordsWithFilters(null, null, null, null, null);

        List<RecordEvent> history = RecordRepository.findWithFilters(null, null, null, null, null, "ALL", "HISTORY", null);
        assertEquals(2, history.size());
        assertEquals(1, history.stream().filter(rec -> rec.getGroupNameString() == null || rec.getGroupNameString().isBlank()).count());
        assertEquals(1, history.stream().filter(rec -> rec.getGroupNameString() != null && !rec.getGroupNameString().isBlank()).count());
        assertEquals(105.0D,
                history.stream()
                        .filter(rec -> rec.getGroupNameString() == null || rec.getGroupNameString().isBlank())
                        .findFirst()
                        .orElseThrow(() -> new IllegalStateException("missing official record"))
                        .getRecordValue(),
                0.001D);
    }

    @Test
    public void bodyWeightCategoryCodeTracksUpdatedBounds() {
        RecordEvent record = createRecord(100.0D, null);

        assertEquals("76", RecordEvent.computeBodyWeightCategoryCode(record.getBwCatLower(), record.getBwCatUpper()));

        record.setBwCatUpper(81);
        assertEquals("81", RecordEvent.computeBodyWeightCategoryCode(record.getBwCatLower(), record.getBwCatUpper()));
        assertEquals("81", record.getBwCatString());
    }

    @Test
    public void updatingOfficialLogicalKeyMovesOfficialHistory() {
        RecordRepository.save(createRecord(100.0D, null));
        RecordEvent current = RecordRepository.save(createRecord(105.0D, null));

        RecordEvent originalDefinition = copyRecordDefinition(current);
        current.setBwCatUpper(81);

        RecordRepository.save(current, originalDefinition);

        List<RecordEvent> currentRecords = RecordRepository.findWithFilters(null, null, null, null, null, "ALL", "CURRENT", null);
        assertEquals(1, currentRecords.size());
        assertEquals(Integer.valueOf(81), currentRecords.get(0).getBwCatUpper());
        assertEquals(105.0D, currentRecords.get(0).getRecordValue(), 0.001D);

        List<RecordEvent> historyRecords = RecordRepository.findWithFilters(null, null, null, null, null, "ALL", "HISTORY", null);
        assertEquals(2, historyRecords.size());
        assertEquals(0, historyRecords.stream().filter(rec -> Integer.valueOf(76).equals(rec.getBwCatUpper())).count());
        assertEquals(2, historyRecords.stream().filter(rec -> Integer.valueOf(81).equals(rec.getBwCatUpper())).count());
    }

    @Test
    public void currentRecordsStaySequentiallyOrderedAfterCategoryEdit() {
        RecordRepository.save(createRecord(51.0D, null, Ranking.SNATCH, 45));
        RecordRepository.save(createRecord(61.0D, null, Ranking.CLEANJERK, 45));
        RecordRepository.save(createRecord(112.0D, null, Ranking.TOTAL, 45));
        RecordEvent edited = RecordRepository.save(createRecord(63.0D, null, Ranking.SNATCH, 48));
        RecordRepository.save(createRecord(76.0D, null, Ranking.CLEANJERK, 49));
        RecordRepository.save(createRecord(139.0D, null, Ranking.TOTAL, 49));

        RecordEvent originalDefinition = copyRecordDefinition(edited);
        edited.setBwCatLower(44);
        edited.setBwCatUpper(49);

        RecordRepository.save(edited, originalDefinition);

        List<RecordEvent> currentRecords = RecordRepository.findWithFilters(null, null, null, null, null, "ALL", "CURRENT", null);
        assertEquals(Arrays.asList(45, 45, 45, 49, 49, 49),
                currentRecords.stream().map(RecordEvent::getBwCatUpper).toList());
        assertEquals(Arrays.asList(Ranking.SNATCH, Ranking.CLEANJERK, Ranking.TOTAL, Ranking.SNATCH, Ranking.CLEANJERK, Ranking.TOTAL),
                currentRecords.stream().map(RecordEvent::getRecordLift).toList());
    }

    @Test
    public void historyRecordsSortByNormalizedBodyweightCategory() {
        RecordRepository.save(createLegacyCategoryRecord(51.0D, 45));
        RecordRepository.save(createLegacyCategoryRecord(58.0D, 48));
        RecordRepository.save(createLegacyCategoryRecord(63.0D, 49));

        List<RecordEvent> historyRecords = RecordRepository.findWithFilters(null, null, null, null, null, "ALL", "HISTORY", null);

        assertEquals(Arrays.asList("45", "48", "49"),
                historyRecords.stream().map(RecordEvent::getBwCatString).toList());
    }

    @Test
    public void visibleAgeGroupSortTakesPrecedenceOverHiddenAgeBounds() {
        RecordEvent category49 = createRecord(63.0D, null, Ranking.SNATCH, 49);
        category49.setAgeGrp("LC");
        category49.setAgeGrpLower(9);
        category49.setAgeGrpUpper(12);
        RecordRepository.save(category49);

        RecordEvent category45Snatch = createRecord(51.0D, null, Ranking.SNATCH, 45);
        category45Snatch.setAgeGrp("LC");
        category45Snatch.setAgeGrpLower(15);
        category45Snatch.setAgeGrpUpper(999);
        RecordRepository.save(category45Snatch);

        RecordEvent category45Cj = createRecord(61.0D, null, Ranking.CLEANJERK, 45);
        category45Cj.setAgeGrp("LC");
        category45Cj.setAgeGrpLower(15);
        category45Cj.setAgeGrpUpper(999);
        RecordRepository.save(category45Cj);

        List<RecordEvent> historyRecords = RecordRepository.findWithFilters(null, null, null, null, null, "ALL", "HISTORY", null);

        assertEquals(Arrays.asList(45, 45, 49),
                historyRecords.stream().map(RecordEvent::getBwCatUpperForSort).toList());
        assertEquals(Arrays.asList(Ranking.SNATCH, Ranking.CLEANJERK, Ranking.SNATCH),
                historyRecords.stream().map(RecordEvent::getRecordLift).toList());
    }

    @Test
    public void redefiningCurrentOfficialRecordTriggersWarningRule() {
        RecordRepository.save(createRecord(100.0D, null));
        RecordEvent current = RecordRepository.save(createRecord(105.0D, null));

        RecordEvent updated = copyRecordDefinition(current);
        updated.setBwCatUpper(81);

        assertEquals(true, RecordRepository.wouldRedefineCurrentOfficialRecord(current, updated));
    }

    @Test
    public void missingBirthDatePreventsChallengeableRecordLookupInFieldOfPlay() {
        Athlete athlete = createAthleteForChallengeableRecordLookup();
        athlete.setFullBirthDate(null);

        assertNoChallengeableRecordsForIncompleteAthlete(athlete);
    }

    @Test
    public void missingGenderPreventsChallengeableRecordLookupInFieldOfPlay() {
        Athlete athlete = createAthleteForChallengeableRecordLookup();
        athlete.setGender(null);

        assertNoChallengeableRecordsForIncompleteAthlete(athlete);
    }

    @Test
    public void missingBodyWeightPreventsChallengeableRecordLookupInFieldOfPlay() {
        Athlete athlete = createAthleteForChallengeableRecordLookup();
        athlete.setBodyWeight(null);

        assertNoChallengeableRecordsForIncompleteAthlete(athlete);
    }

    @Test
    public void redefiningHistoricalOfficialRecordDoesNotTriggerWarningRule() {
        RecordEvent historical = RecordRepository.save(createRecord(100.0D, null));
        RecordRepository.save(createRecord(105.0D, null));

        RecordEvent updated = copyRecordDefinition(historical);
        updated.setBwCatUpper(81);

        assertEquals(false, RecordRepository.wouldRedefineCurrentOfficialRecord(historical, updated));
    }

    /**
     * Regression test for HHH000174 ("Function template anticipated 4 arguments, but 1 arguments encountered").
     * Hibernate's TRIM function template is positional and 4-arg; calling TRIM(x) with a single argument
     * triggers the warning. The fixed JPQL uses the standards-compliant TRIM(BOTH FROM x) form.
     * This test exercises the public repository methods whose JPQL contains TRIM and asserts that
     * Hibernate did not emit HHH000174.
     */
    @Test
    public void trimJpqlDoesNotTriggerHibernateFunctionTemplateWarning() throws Exception {
        Logger root = (Logger) LoggerFactory.getLogger(org.slf4j.Logger.ROOT_LOGGER_NAME);
        ListAppender<ILoggingEvent> appender = new ListAppender<>();
        appender.setContext(root.getLoggerContext());
        appender.start();
        root.addAppender(appender);
        try {
            // Seed both official and provisional rows so each query path actually runs.
            RecordEvent provisional = createRecord(100.0D, "A");
            RecordRepository.save(provisional);
            RecordEvent official = RecordRepository.save(createRecord(105.0D, null));
            RecordEvent updatedDefinition = copyRecordDefinition(official);
            updatedDefinition.setBwCatUpper(81);

            // Exercise every public method whose JPQL was changed to TRIM(BOTH FROM ...).
            RecordRepository.findAllLoadedRecords();
            RecordRepository.isCurrentOfficialRecord(official);
            RecordRepository.save(official, copyRecordDefinition(official)); // no-op propagate path
            // Force propagate path with a real definition change.
            RecordRepository.save(updatedDefinition, copyRecordDefinition(official));
            RecordRepository.clearNewRecords();
        } finally {
            root.detachAppender(appender);
            appender.stop();
        }

        List<String> offending = appender.list.stream()
                .filter(e -> e.getLevel().isGreaterOrEqual(Level.WARN))
                .map(ILoggingEvent::getFormattedMessage)
                .filter(msg -> msg != null && msg.contains("HHH000174"))
                .toList();

        assertEquals("Hibernate emitted HHH000174 (TRIM template arg mismatch): " + offending,
                List.of(), offending);
    }

    @Test
    public void heavyweightNumericCategoriesNormalizeTo999ForSort() {
        assertEquals(Integer.valueOf(999), RecordEvent.computeBodyWeightCategorySortValue(999, null));
        assertEquals(Integer.valueOf(999), RecordEvent.computeBodyWeightCategorySortValue(199, null));
    }

    @Test
    public void heavyweightImportMarkersNormalizeTo999() {
        assertEquals(Integer.valueOf(999), RecordEvent.normalizeImportedBodyWeightCategoryUpper(">87"));
        assertEquals(Integer.valueOf(999), RecordEvent.normalizeImportedBodyWeightCategoryUpper("+87"));
        assertEquals(Integer.valueOf(999), RecordEvent.normalizeImportedBodyWeightCategoryUpper("87+"));
    }

    @Before
    public void setupTest() {
        TestData.insertInitialData(1, true);
		try {
			RecordRepository.clearLoadedRecords();
			RecordRepository.clearNewRecords();
		} catch (Exception e) {
			throw new RuntimeException(e);
		}
        JPAService.runInTransaction((em) -> {
            gA = GroupRepository.doFindByName("A", em);
            gB = GroupRepository.doFindByName("B", em);
            gC = GroupRepository.doFindByName("C", em);
            TestData.deleteAllLifters(em);
            TestData.insertSampleLifters(em, 1, gA, gB, gC);
            return null;
        });
        AthleteRepository.resetParticipations(false, true);
        athletes = AthleteRepository.findAll();
        FieldOfPlay fopState = MockFieldOfPlay.create(athletes, new MockCountdownTimer(),
                new MockCountdownTimer());
        OwlcmsSession.setFop(fopState);
        fopState.getLogger().setLevel(Level.INFO);
    }

    public void testPrepState4(FieldOfPlay fopState, EventBus fopBus, Logger logger2) {
        var streamURI = this.getClass().getResourceAsStream("/records/20_CA_QC_Provincial_Records_2022-11-24.xlsx");
        new RecordDefinitionReader().readInputStream(streamURI, "test");
        
        fopState.testBefore();
        fopState.loadGroup(gA, this, true);
        fopState.testStartLifting(gA, fopState);
        athletes = fopState.getDisplayOrder();
        final Athlete schneiderF = athletes.get(0);

        JPAService.runInTransaction(em -> {
            AthleteSorter.testAssignStartNumbers(athletes);
            // simulate initial declaration at weigh-in
            schneiderF.setSnatch1Declaration(Integer.toString(60));
            schneiderF.setCleanJerk1Declaration(Integer.toString(80));
            em.merge(schneiderF);

            // hide non-athletes from Group
            AthleteSorter.liftingOrder(athletes);
            final int size = athletes.size();
            for (int i = 2; i < size; i++) {
                Athlete athlete = athletes.get(i);
                athlete.setGroup(null);
                logger.info("athlete {}, group {}", athlete, athlete.getGroup());
                em.merge(athlete);
            }
            em.flush();
            return null;
        });
        

    }

    void doLiftSequence4(FieldOfPlay fopState, EventBus fopBus, Logger logger) {
        testPrepState4(fopState, fopBus, logger);
        Group group = fopState.getGroup();
        fopBus.post(new FOPEvent.SwitchGroup(group, this));
        fopBus.post(new FOPEvent.StartLifting(this));

        athletes = fopState.getDisplayOrder();
        final Athlete schneiderF = athletes.get(0);

        // competition start
        assertEquals(60000, fopState.getTimeAllowed());

        // schneiderF snatch1
        Athlete curLifter = fopState.getCurAthlete();
        assertEquals(schneiderF, curLifter);
        successfulLift(fopBus, curLifter, fopState);
        
        // Check that record has been set and assigned

        // schneiderF snatch2
        curLifter = fopState.getCurAthlete();
        assertEquals(schneiderF, curLifter);
        assertEquals(120000, fopState.getTimeAllowed());
        successfulLift(fopBus, curLifter, fopState);
        
        // Check that record has been improved
    }

    /**
     * @param lifter
     * @param weight
     * @param eventBus
     */
    @SuppressWarnings("unused")
	private void declaration(final Athlete lifter, final String weight, EventBus eventBus) {
        JPAService.runInTransaction(em -> {
            switch (lifter.getAttemptsDone() + 1) {
            case 1:
                lifter.setSnatch1Declaration(weight);
                break;
            case 2:
                lifter.setSnatch2Declaration(weight);
                break;
            case 3:
                lifter.setSnatch3Declaration(weight);
                break;
            case 4:
                lifter.setCleanJerk1Declaration(weight);
                break;
            case 5:
                lifter.setCleanJerk2Declaration(weight);
                break;
            case 6:
                lifter.setCleanJerk3Declaration(weight);
                break;
            }
            em.merge(lifter);
            return null;
        });
        eventBus.post(new FOPEvent.WeightChange(this, lifter, false));
    }

    @SuppressWarnings("unused")
	private void failedLift(EventBus fopBus, Athlete curLifter, FieldOfPlay fopState) {
        logger.debug("calling lifter: {}", curLifter);
        fopBus.post(new FOPEvent.TimeStarted(null));
        fopBus.post(new FOPEvent.DownSignal(null));
        fopBus.post(new FOPEvent.DecisionFullUpdate(this, curLifter, false, false, false, 0L, 0L, 0L, false));
        logger.debug("failed lift for {}", curLifter);
//        fopState.finalDecision(null);
        fopBus.post(new FOPEvent.DecisionReset(null));

    }

    private void successfulLift(EventBus fopBus, Athlete curLifter, FieldOfPlay fopState) {
        logger.debug("calling lifter: {}", curLifter);
        fopBus.post(new FOPEvent.TimeStarted(null));
        fopBus.post(new FOPEvent.DownSignal(null));
        fopBus.post(new FOPEvent.DecisionFullUpdate(this, curLifter, true, true, true, 0L, 0L, 0L, false));
        logger.debug("successful lift for {}", curLifter);
//        fopState.finalDecision(null);
        fopBus.post(new FOPEvent.DecisionReset(null));
    }

    private RecordEvent createRecord(double value, String groupName) {
        RecordEvent record = new RecordEvent();
        record.setRecordFederation("QC");
        record.setRecordName("Provincial");
        record.setGender(Gender.F);
        record.setAgeGrp("SR");
        record.setAgeGrpLower(15);
        record.setAgeGrpUpper(999);
        record.setBwCatLower(71);
        record.setBwCatUpper(76);
        record.setRecordLift(Ranking.SNATCH);
        record.setRecordValue(value);
        record.setAthleteName("Athlete One");
        record.setEvent("Test Event");
        record.setEventLocation("Test City");
        record.setGroupNameString(groupName);
        record.setFileName("generated");
        return record;
    }

    private RecordEvent copyRecordDefinition(RecordEvent source) {
        RecordEvent copy = new RecordEvent();
        copy.setId(source.getId());
        copy.setRecordFederation(source.getRecordFederation());
        copy.setRecordName(source.getRecordName());
        copy.setAgeGrp(source.getAgeGrp());
        copy.setGender(source.getGender());
        copy.setRecordLift(source.getRecordLift());
        copy.setAgeGrpLower(source.getAgeGrpLower());
        copy.setAgeGrpUpper(source.getAgeGrpUpper());
        copy.setBwCatLower(source.getBwCatLower());
        copy.setBwCatUpper(source.getBwCatUpper());
        copy.setGroupNameString(source.getGroupNameString());
        return copy;
    }

    private RecordEvent createRecord(double recordValue, String groupNameString, Ranking recordLift, int bwCatUpper) {
        RecordEvent record = createRecord(recordValue, groupNameString);
        record.setRecordLift(recordLift);
        record.setBwCatUpper(bwCatUpper);
        record.setBwCatLower(Math.max(0, bwCatUpper - 5));
        record.syncBodyWeightCategoryString();
        return record;
    }

	private RecordEvent createLegacyCategoryRecord(double recordValue, int bwCatUpper) {
		RecordEvent record = createRecord(recordValue, null);
		record.setBwCatLower(Math.max(0, bwCatUpper - 5));
		record.setBwCatUpper(null);
		record.setBwCatString(Integer.toString(bwCatUpper));
		return record;
	}

    private void assertNoChallengeableRecordsForIncompleteAthlete(Athlete athlete) {
        RecordRepository.save(createRecord(100.0D, null));

        // Empty lifting order: the test exercises recomputeRecords(athlete) directly,
        // it does not need the athlete to be in the FOP's lifting order.
        FieldOfPlay fopState = MockFieldOfPlay.create(new ArrayList<Athlete>(), new MockCountdownTimer(),
                new MockCountdownTimer());
        fopState.recomputeRecords(athlete);

        assertNotNull(fopState.getChallengedRecords());
        assertEquals(0, fopState.getChallengedRecords().size());
    }

    private Athlete createAthleteForChallengeableRecordLookup() {
        Athlete athlete = new Athlete();
        athlete.setFirstName("Test");
        athlete.setLastName("Lifter");
        athlete.setFullBirthDate(LocalDate.now().minusYears(30));
        athlete.setGender(Gender.F);
        athlete.setBodyWeight(75.0D);
        athlete.setSnatch1Declaration("101");
        return athlete;
    }

}
