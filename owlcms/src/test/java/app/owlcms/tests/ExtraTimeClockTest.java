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
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import org.junit.AfterClass;
import org.junit.Before;
import org.junit.BeforeClass;
import org.junit.Test;

import com.google.common.eventbus.EventBus;
import com.google.common.eventbus.Subscribe;

import app.owlcms.audit.AuditActor;
import app.owlcms.audit.AuditContext;
import app.owlcms.audit.AuditLog;
import app.owlcms.audit.AuditOrigin;
import app.owlcms.audit.AthleteAudit;
import app.owlcms.audit.FopAudit;
import app.owlcms.data.athlete.Athlete;
import app.owlcms.data.athlete.AthleteMetadata;
import app.owlcms.data.athlete.AthleteRepository;
import app.owlcms.data.athleteSort.AthleteSorter;
import app.owlcms.data.competition.Competition;
import app.owlcms.data.config.Config;
import app.owlcms.data.group.Group;
import app.owlcms.data.group.GroupRepository;
import app.owlcms.data.jpa.JPAService;
import app.owlcms.fieldofplay.ClockAllocation;
import app.owlcms.fieldofplay.FOPEvent;
import app.owlcms.fieldofplay.FOPState;
import app.owlcms.fieldofplay.FieldOfPlay;
import app.owlcms.fieldofplay.MockFieldOfPlay;
import app.owlcms.fieldofplay.ProxyAthleteTimer;
import app.owlcms.init.OwlcmsSession;
import app.owlcms.uievents.UIEvent;
import ch.qos.logback.classic.Level;

/**
 * Clocks of athletes who are allocated an extra minute: normal short (1:00), extra short (2:00), normal long (2:00) and
 * extra long (3:00). The clock rules without extra time are in {@link TwoMinutesRuleTest}.
 */
public class ExtraTimeClockTest {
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

    @Before
    public void setupTest() {
        TestData.insertInitialData(5, true);
        JPAService.runInTransaction((em) -> {
            gA = GroupRepository.doFindByName("A", em);
            gB = GroupRepository.doFindByName("B", em);
            gC = GroupRepository.doFindByName("C", em);
            TestData.deleteAllLifters(em);
            TestData.insertSampleLifters(em, 5, gA, gB, gC);
            return null;
        });
        AthleteRepository.resetParticipations(false, true);
        FieldOfPlay fopState = MockFieldOfPlay.create(AthleteRepository.findAll(), new MockCountdownTimer(),
                new MockCountdownTimer());
        OwlcmsSession.setFop(fopState);
        fopState.getLogger().setLevel(Level.INFO);
    }

    @Test
    public void extraTimeAppliesFromTheNextResetAndToTheNextClocks() {
        FieldOfPlay fopState = OwlcmsSession.getFop();
        EventBus fopBus = fopState.getFopEventBus();
        prepareTwoAthletes(fopState);
        fopBus.post(new FOPEvent.SwitchGroup(fopState.getGroup(), this));
        fopBus.post(new FOPEvent.StartLifting(this));
        int oneMinute = Competition.athleteTimerOneMinute;
        int twoMinutes = Competition.athleteTimerTwoMinutes;

        Athlete athlete = fopState.getCurAthlete();
        assertEquals(oneMinute, fopState.getAthleteTimer().getTimeRemaining());

        // ticked during the session: the platform's own athlete changes at once, the clock already set does not
        setExtraTime(fopState, athlete, true);
        assertSame(athlete, fopState.getCurAthlete());
        assertTrue(fopState.getCurAthlete().isExtraTime());
        assertEquals(oneMinute, fopState.getAthleteTimer().getTimeRemaining());

        // the reset buttons give the official clock plus the extra minute; the extra short clock has no initial warning
        fopBus.post(new FOPEvent.ForceTime(oneMinute, this));
        assertEquals(2 * oneMinute, fopState.getAthleteTimer().getTimeRemaining());
        assertEquals(-1, fopState.getAthleteInitialWarningMillis());
        fopBus.post(new FOPEvent.ForceTime(twoMinutes, this));
        assertEquals(twoMinutes + oneMinute, fopState.getAthleteTimer().getTimeRemaining());
        assertEquals(twoMinutes + oneMinute, fopState.getClockOwnerInitialTimeAllowed());
        assertEquals(Competition.athleteTimerInitialWarning + oneMinute, fopState.getAthleteInitialWarningMillis());

        // the same athlete's next attempt: the two-minute clock plus the extra minute
        successfulLift(fopBus, athlete, fopState);
        assertEquals(athlete, fopState.getCurAthlete());
        assertEquals(new ClockAllocation(true, true), fopState.getClockAllocation());
        assertEquals(twoMinutes + oneMinute, fopState.getAthleteTimer().getTimeRemaining());
        fopBus.post(new FOPEvent.TimeStarted(this));
        assertEquals(FOPState.TIME_RUNNING, fopState.getState());
        // the reference for late declarations is the clock as given
        assertEquals(twoMinutes + oneMinute, fopState.getClockOwnerInitialTimeAllowed());

        // unticked while the clock runs: the running clock keeps its time, the next clock is the official one
        setExtraTime(fopState, fopState.getCurAthlete(), false);
        assertEquals(twoMinutes + oneMinute, fopState.getAthleteTimer().getTimeRemaining());
        fopBus.post(new FOPEvent.DownSignal(null));
        fopBus.post(new FOPEvent.DecisionFullUpdate(this, fopState.getCurAthlete(), true, true, true, 0L, 0L, 0L,
                false));
        fopBus.post(new FOPEvent.DecisionReset(null));
        assertEquals(new ClockAllocation(true, false), fopState.getClockAllocation());
        assertEquals(twoMinutes, fopState.getAthleteTimer().getTimeRemaining());
        assertEquals(Competition.athleteTimerInitialWarning, fopState.getAthleteInitialWarningMillis());
    }

    @Test
    public void firstSnatchTimeIsRecordedWhenTheFirstAthleteHasExtraTime() {
        FieldOfPlay fopState = OwlcmsSession.getFop();
        EventBus fopBus = fopState.getFopEventBus();
        prepareTwoAthletes(fopState);
        setExtraTime(fopState, fopState.getCurAthlete(), true);
        fopBus.post(new FOPEvent.SwitchGroup(fopState.getGroup(), this));
        fopBus.post(new FOPEvent.StartLifting(this));

        assertEquals(2 * Competition.athleteTimerOneMinute, fopState.getAthleteTimer().getTimeRemaining());
        // the session may keep the time from an earlier test
        fopState.getGroup().setFirstSnatchTime(null);
        fopBus.post(new FOPEvent.TimeStarted(this));
        assertNotNull("the extended one-minute clock is the first clock of the snatch",
                fopState.getGroup().getFirstSnatchTime());
    }

    @Test
    public void clockOwnerCalledAgainKeepsItsNormalLongClock() {
        // the athlete displayed in between has an extra short clock, which also lasts two minutes
        assertClockOwnerKeepsItsAllocation(false, true);
    }

    @Test
    public void clockOwnerCalledAgainKeepsItsExtraLongClock() {
        assertClockOwnerKeepsItsAllocation(true, false);
    }

    /**
     * The owner's long clock was started and stopped, another athlete was displayed, and the owner is called again: the
     * time left comes back with the owner's allocation, not that of the athlete displayed in between.
     */
    private void assertClockOwnerKeepsItsAllocation(boolean ownerExtraTime, boolean otherExtraTime) {
        FieldOfPlay fopState = OwlcmsSession.getFop();
        EventBus fopBus = fopState.getFopEventBus();
        prepareTwoAthletes(fopState);
        fopBus.post(new FOPEvent.SwitchGroup(fopState.getGroup(), this));
        fopBus.post(new FOPEvent.StartLifting(this));
        Athlete owner = fopState.getCurAthlete();
        Athlete other = fopState.getLiftingOrder().get(1);
        setExtraTime(fopState, owner, ownerExtraTime);
        setExtraTime(fopState, other, otherExtraTime);

        // the owner follows himself and starts his long clock
        successfulLift(fopBus, owner, fopState);
        ClockAllocation ownerAllocation = new ClockAllocation(true, ownerExtraTime);
        assertEquals(owner, fopState.getCurAthlete());
        assertEquals(ownerAllocation, fopState.getClockAllocation());
        fopBus.post(new FOPEvent.TimeStarted(this));

        // the owner asks for more: his clock stops and the other athlete is displayed with a short clock
        declaration(owner, "70", fopBus);
        int timeLeft = fopState.getAthleteTimer().getTimeRemainingAtLastStop();
        assertEquals(other, fopState.getCurAthlete());
        assertEquals(new ClockAllocation(false, otherExtraTime), fopState.getClockAllocation());

        // the other athlete asks for even more before being called: the owner is called again
        declaration(other, "75", fopBus);
        assertEquals(owner, fopState.getCurAthlete());
        assertEquals(FOPState.TIME_STOPPED, fopState.getState());
        assertEquals(timeLeft, fopState.getAthleteTimer().getTimeRemaining());
        assertEquals(ownerAllocation, fopState.getClockAllocation());
        assertEquals(ownerAllocation.initialWarningMillis(), fopState.getAthleteInitialWarningMillis());

        // and the clock restarts with it
        fopBus.post(new FOPEvent.TimeStarted(this));
        assertEquals(FOPState.TIME_RUNNING, fopState.getState());
        assertEquals(ownerAllocation, fopState.getClockAllocation());
    }

    @Test
    public void resetExtraLongClockGivenToAnotherAthleteBecomesNormalLong() {
        assertResetClockFollowsTheAthleteWhoGetsIt(true, false, Competition.athleteTimerTwoMinutes);
    }

    @Test
    public void resetNormalShortClockGivenToAnotherAthleteBecomesExtraShort() {
        assertResetClockFollowsTheAthleteWhoGetsIt(false, true, Competition.athleteTimerOneMinute);
    }

    /**
     * The clock is reset for the current athlete and not started; a weight change then makes the other athlete current.
     * The clock stays short or long as reset, and is normal or extra for the athlete who gets it.
     */
    private void assertResetClockFollowsTheAthleteWhoGetsIt(boolean firstExtraTime, boolean otherExtraTime, int reset) {
        FieldOfPlay fopState = OwlcmsSession.getFop();
        EventBus fopBus = fopState.getFopEventBus();
        prepareTwoAthletes(fopState);
        fopBus.post(new FOPEvent.SwitchGroup(fopState.getGroup(), this));
        fopBus.post(new FOPEvent.StartLifting(this));
        Athlete first = fopState.getCurAthlete();
        Athlete other = fopState.getLiftingOrder().get(1);
        setExtraTime(fopState, first, firstExtraTime);
        setExtraTime(fopState, other, otherExtraTime);
        boolean longClock = reset == Competition.athleteTimerTwoMinutes;

        fopBus.post(new FOPEvent.ForceTime(reset, this));
        assertEquals(new ClockAllocation(longClock, firstExtraTime), fopState.getClockAllocation());

        declaration(first, "70", fopBus);
        ClockAllocation expected = new ClockAllocation(longClock, otherExtraTime);
        assertEquals(other, fopState.getCurAthlete());
        assertEquals(expected, fopState.getClockAllocation());
        assertEquals(expected.millis(), fopState.getAthleteTimer().getTimeRemaining());
        assertEquals(expected.millis(), fopState.getClockOwnerInitialTimeAllowed());
    }

    @Test
    public void initialWarningOfExtraLongClockIsSignalledAsTheInitialWarning() throws InterruptedException {
        FieldOfPlay fopState = OwlcmsSession.getFop();
        EventBus fopBus = fopState.getFopEventBus();
        TimeRemainingRecorder recorder = new TimeRemainingRecorder();
        fopState.getUiEventBus().register(recorder);
        try {
            prepareTwoAthletes(fopState);
            fopBus.post(new FOPEvent.SwitchGroup(fopState.getGroup(), this));
            fopBus.post(new FOPEvent.StartLifting(this));
            setExtraTime(fopState, fopState.getCurAthlete(), true);
            fopBus.post(new FOPEvent.ForceTime(Competition.athleteTimerTwoMinutes, this));
            assertEquals(new ClockAllocation(true, true), fopState.getClockAllocation());
            fopBus.post(new FOPEvent.TimeStarted(this));

            new ProxyAthleteTimer(fopState).initialWarning(this);

            assertTrue("initial warning event was not delivered", recorder.await());
            // the announcer sounds and the devices recognize the initial warning by this value, whatever the clock
            assertEquals(Competition.athleteTimerInitialWarning / 1000, recorder.secondsRemaining);
        } finally {
            fopState.getUiEventBus().unregister(recorder);
        }
    }

    private static class TimeRemainingRecorder {
        private volatile int secondsRemaining = -1;
        private final CountDownLatch received = new CountDownLatch(1);

        public boolean await() throws InterruptedException {
            return received.await(1, TimeUnit.SECONDS);
        }

        @Subscribe
        public void onTimeRemaining(UIEvent.TimeRemainingSeconds event) {
            if (received.getCount() > 0) {
                secondsRemaining = event.getSecondsRemaining();
                received.countDown();
            }
        }
    }

    @Test
    public void extraClocksAreNamedInTheAuditLogAndNormalClocksAreNot() throws IOException {
        FieldOfPlay fopState = OwlcmsSession.getFop();
        String platform = "extra-time-audit-" + UUID.randomUUID();
        fopState.setName(platform);
        EventBus fopBus = fopState.getFopEventBus();
        prepareTwoAthletes(fopState);
        fopBus.post(new FOPEvent.SwitchGroup(fopState.getGroup(), this));
        fopBus.post(new FOPEvent.StartLifting(this));

        // normal short clock
        fopBus.post(new FOPEvent.TimeStarted(this));
        fopBus.post(new FOPEvent.TimeStopped(this));
        // reset to an extra long clock, then to an extra short one
        setExtraTime(fopState, fopState.getCurAthlete(), true);
        fopBus.post(new FOPEvent.ForceTime(Competition.athleteTimerTwoMinutes, this));
        fopBus.post(new FOPEvent.TimeStarted(this));
        fopBus.post(new FOPEvent.TimeStopped(this));
        fopBus.post(new FOPEvent.ForceTime(Competition.athleteTimerOneMinute, this));
        fopBus.post(new FOPEvent.TimeStarted(this));

        Path log = AuditLog.openFiles().stream()
                .filter(path -> path.getFileName().toString().startsWith(platform + "_")).findFirst().orElseThrow();
        List<String> lines = Files.readAllLines(log);
        List<String> starts = lines.stream().filter(line -> line.contains("clock.start ")).toList();
        List<String> stops = lines.stream().filter(line -> line.contains("clock.stop ")).toList();
        List<String> sets = lines.stream().filter(line -> line.contains("clock.set ")).toList();

        // every start, stop and reset sent to the platform is recorded
        assertEquals(lines.toString(), 3, starts.size());
        assertEquals(lines.toString(), 2, stops.size());
        assertEquals(lines.toString(), 2, sets.size());

        assertFalse(starts.get(0), starts.get(0).contains("allocation"));
        assertFalse(stops.get(0), stops.get(0).contains("allocation"));

        assertTrue(sets.get(0), sets.get(0).contains("allocation=EXTRA_LONG"));
        assertTrue(sets.get(0), sets.get(0).contains("requestedMillis=" + Competition.athleteTimerTwoMinutes));
        assertTrue(starts.get(1), starts.get(1).contains("allocation=EXTRA_LONG"));
        assertTrue(stops.get(1), stops.get(1).contains("allocation=EXTRA_LONG"));

        assertTrue(sets.get(1), sets.get(1).contains("allocation=EXTRA_SHORT"));
        assertTrue(starts.get(2), starts.get(2).contains("allocation=EXTRA_SHORT"));
    }

    @Test
    public void weightRequestsRecordAllocationWhenExtraClockIsActive() throws IOException {
        FieldOfPlay fopState = OwlcmsSession.getFop();
        EventBus fopBus = fopState.getFopEventBus();
        prepareTwoAthletes(fopState);
        fopBus.post(new FOPEvent.SwitchGroup(fopState.getGroup(), this));
        fopBus.post(new FOPEvent.StartLifting(this));

        Athlete athlete = fopState.getCurAthlete();
        String auditPlatform = AthleteAudit.platformOf(athlete);
        AuditActor marshal = AuditActor.device("MARSHAL", null, "test");

        // save a weight change under a normal short clock: no allocation field
        List<String> normalLines = captureNewAuditLines(auditPlatform, () -> {
            athlete.setSnatch1Change1("61");
            AuditContext.run(marshal, "weight request test",
                    () -> AthleteRepository.saveNoMetadata(athlete, FopAudit.clockSnapshot(fopState)));
        });
        String normalChange = normalLines.stream().filter(line -> line.contains("athlete.change")).findFirst()
                .orElseThrow();
        assertTrue(normalChange, normalChange.contains("clock="));
        assertFalse(normalChange, normalChange.contains("allocation"));

        // enable extra time, reset to extra long (3:00), and save a weight change
        setExtraTime(fopState, athlete, true);
        fopBus.post(new FOPEvent.ForceTime(Competition.athleteTimerTwoMinutes, this));
        List<String> extraLongLines = captureNewAuditLines(auditPlatform, () -> {
            athlete.setSnatch1Change2("62");
            AuditContext.run(marshal, "weight request test",
                    () -> AthleteRepository.saveNoMetadata(athlete, FopAudit.clockSnapshot(fopState)));
        });
        String extraLongChange = extraLongLines.stream().filter(line -> line.contains("athlete.change")).findFirst()
                .orElseThrow();
        assertTrue(extraLongChange, extraLongChange.contains("clock="));
        assertTrue(extraLongChange, extraLongChange.contains("allocation=EXTRA_LONG"));
        assertTrue(extraLongChange, extraLongChange.contains("\"allocation\":\"EXTRA_LONG\""));

        // reset to extra short (2:00) and record an attempt declaration on the second athlete
        fopBus.post(new FOPEvent.ForceTime(Competition.athleteTimerOneMinute, this));
        Athlete other = fopState.getLiftingOrder().get(1);
        List<String> extraShortLines = captureNewAuditLines(auditPlatform, () -> {
            other.setSnatch1Change1("66");
            AuditContext.run(marshal, "weight request test",
                    () -> AthleteRepository.saveNoMetadata(other, FopAudit.clockSnapshot(fopState)));
        });
        String extraShortChange = extraShortLines.stream().filter(line -> line.contains("athlete.change")).findFirst()
                .orElseThrow();
        assertTrue(extraShortChange, extraShortChange.contains("clock="));
        assertTrue(extraShortChange, extraShortChange.contains("allocation=EXTRA_SHORT"));
        assertTrue(extraShortChange, extraShortChange.contains("\"allocation\":\"EXTRA_SHORT\""));
    }

    private List<String> captureNewAuditLines(String platform, Runnable action) throws IOException {
        String prefix = platform.replaceAll("[^A-Za-z0-9_-]", "_") + "_";
        Path existing = AuditLog.openFiles().stream()
                .filter(path -> path.getFileName().toString().startsWith(prefix)).findFirst().orElse(null);
        int before = existing != null ? Files.readAllLines(existing).size() : 0;
        action.run();
        Path log = AuditLog.openFiles().stream()
                .filter(path -> path.getFileName().toString().startsWith(prefix)).findFirst().orElseThrow();
        List<String> all = Files.readAllLines(log);
        return all.subList(before, all.size());
    }

    /** Through the platform, as the athlete form does while the session is in progress. */
    private void setExtraTime(FieldOfPlay fopState, Athlete athlete, boolean extraTime) {
        Athlete stored = AthleteRepository.findById(athlete.getId());
        AthleteMetadata m = AthleteMetadata.from(stored);
        AthleteMetadata changed = new AthleteMetadata(m.firstName(), m.lastName(), m.preferredFirstName(), m.preferredLastName(), m.speakerNotes(), m.team(), m.federationCodes(),
                m.eligibleForIndividualRanking(), m.individualEligibilityStatus(), extraTime);
        assertTrue(fopState.updateAthlete(athlete.getId(), changed, stored.getMetadataUpdatedAt(),
                AuditOrigin.system("extra time test")).saved());
        assertEquals(extraTime, AthleteRepository.findById(athlete.getId()).isExtraTime());
    }

    /** Two athletes in the session: the first declares 60 for the snatch, the other 65. */
    private void prepareTwoAthletes(FieldOfPlay fopState) {
        fopState.testBefore();
        fopState.loadGroup(gA, this, true);
        fopState.testStartLifting(gA, fopState);
        List<Athlete> athletes = fopState.getDisplayOrder();
        final Athlete first = athletes.get(0);
        final Athlete other = athletes.get(1);

        JPAService.runInTransaction(em -> {
            AthleteSorter.testAssignStartNumbers(athletes);
            // simulate initial declaration at weigh-in
            first.setSnatch1Declaration(Integer.toString(60));
            other.setSnatch1Declaration(Integer.toString(65));
            first.setCleanJerk1Declaration(Integer.toString(80));
            other.setCleanJerk1Declaration(Integer.toString(85));
            em.merge(first);
            em.merge(other);

            // hide non-athletes from Group
            AthleteSorter.liftingOrder(athletes);
            final int size = athletes.size();
            for (int i = 2; i < size; i++) {
                Athlete athlete = athletes.get(i);
                athlete.setGroup(null);
                em.merge(athlete);
            }
            em.flush();
            return null;
        });
        fopState.loadGroup(gA, this, true);
    }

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

    private void successfulLift(EventBus fopBus, Athlete curLifter, FieldOfPlay fopState) {
        fopBus.post(new FOPEvent.TimeStarted(null));
        fopBus.post(new FOPEvent.DownSignal(null));
        fopBus.post(new FOPEvent.DecisionFullUpdate(this, curLifter, true, true, true, 0L, 0L, 0L, false));
        fopBus.post(new FOPEvent.DecisionReset(null));
    }

}
