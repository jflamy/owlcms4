package app.owlcms.simulation;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import org.junit.AfterClass;
import org.junit.BeforeClass;
import org.junit.Test;

import app.owlcms.data.athlete.Athlete;
import app.owlcms.data.config.Config;
import app.owlcms.data.group.Group;
import app.owlcms.data.jpa.JPAService;
import app.owlcms.fieldofplay.FOPState;
import app.owlcms.tests.TestStartup;

public class CompetitionSimulatorTest {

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

	@Test
	public void announcerStartsClockOnlyForAnAnnouncedOrStoppedAttempt() {
		for (FOPState state : FOPState.values()) {
			boolean allowed = state == FOPState.CURRENT_ATHLETE_DISPLAYED || state == FOPState.TIME_STOPPED;
			assertEquals(state.name(), allowed, FOPSimulator.canStartClock(state));
		}
		assertFalse(FOPSimulator.canStartClock(null));
	}

	@Test
	public void marshalChangesExcludeAttemptedAthleteOnlyDuringDecision() {
		assertTrue(FOPSimulator.allowsAttemptedAthleteChange(FOPSimulator.MarshalChangePhase.BEFORE_CLOCK));
		assertTrue(FOPSimulator.allowsAttemptedAthleteChange(FOPSimulator.MarshalChangePhase.CLOCK_RUNNING));
		assertFalse(FOPSimulator.allowsAttemptedAthleteChange(FOPSimulator.MarshalChangePhase.DURING_DECISION));
	}

	@Test
	public void skipBeforeUsesTheRequestedGroupPositionInComputedOrder() {
		List<String> computedOrder = List.of("M1", "M2", "F1", "Y1");

		assertEquals(2, CompetitionSimulator.findSkipBoundaryIndex(computedOrder, "F1"));
		assertEquals(2, CompetitionSimulator.findSkipBoundaryIndex(computedOrder, "f1"));
		assertEquals(0, CompetitionSimulator.findSkipBoundaryIndex(computedOrder, "M1"));
		assertEquals(3, CompetitionSimulator.findSkipBoundaryIndex(computedOrder, "Y1"));
	}

	@Test
	public void skipBeforeStartsAtTheRequestedSessionOrSessionBlock() {
		List<String> computedOrder = List.of("1", "3", "2", "47A", "47B", "4", "48");

		int sessionIndex = CompetitionSimulator.findSkipBoundaryIndex(computedOrder, "3");
		int sessionBlockIndex = CompetitionSimulator.findSkipBoundaryIndex(computedOrder, "47");

		assertEquals(List.of("3", "2", "47A", "47B", "4", "48"), computedOrder.subList(sessionIndex, computedOrder.size()));
		assertEquals(List.of("47A", "47B", "4", "48"), computedOrder.subList(sessionBlockIndex, computedOrder.size()));
	}

	@Test
	public void skipBeforeNumericSessionBlockDoesNotMatchAnotherNumericGroup() {
		List<String> computedOrder = List.of("3", "30", "31A");

		assertEquals(0, CompetitionSimulator.findSkipBoundaryIndex(computedOrder, "3"));
		assertEquals(1, CompetitionSimulator.findSkipBoundaryIndex(computedOrder, "30"));
	}

	@Test
	public void missingSkipBeforeBoundaryHasNoPosition() {
		List<String> computedOrder = List.of("M1", "M2", "F1", "Y1");

		assertEquals(-1, CompetitionSimulator.findSkipBoundaryIndex(computedOrder, "X1"));
		assertEquals(-1, CompetitionSimulator.findSkipBoundaryIndex(computedOrder, null));
		assertEquals(-1, CompetitionSimulator.findSkipBoundaryIndex(computedOrder, ""));
		assertEquals(-1, CompetitionSimulator.findSkipBoundaryIndex(computedOrder, "   "));
	}

	@Test
	public void platformFilterParsesCommaDelimitedNamesCaseInsensitively() {
		Set<String> platforms = CompetitionSimulator.parsePlatformFilter(" blue, RED ,, White ");

		assertEquals(3, platforms.size());
		assertTrue(platforms.contains("blue"));
		assertTrue(platforms.contains("red"));
		assertTrue(platforms.contains("white"));
	}

	@Test
	public void platformFilterMatchesPlatformNamesCaseInsensitively() {
		Set<String> platforms = CompetitionSimulator.parsePlatformFilter("blue, red");

		assertTrue(CompetitionSimulator.platformMatchesFilter("BLUE", platforms));
		assertTrue(CompetitionSimulator.platformMatchesFilter("Red", platforms));
		assertFalse(CompetitionSimulator.platformMatchesFilter("WHITE", platforms));
		assertFalse(CompetitionSimulator.platformMatchesFilter(null, platforms));
	}

	@Test
	public void blankPlatformFilterAllowsAnyPlatform() {
		Set<String> platforms = CompetitionSimulator.parsePlatformFilter("   ");

		assertTrue(CompetitionSimulator.platformMatchesFilter("BLUE", platforms));
	}

	@Test
	public void simulationUsesNoJuryForResetPlatforms() {
		assertEquals(0, CompetitionSimulator.effectiveJurySize(4, 0, true));
		assertEquals(4, CompetitionSimulator.effectiveJurySize(4, 0, false));
		assertEquals(4, CompetitionSimulator.effectiveJurySize(4, 3, true));
		assertEquals(4, CompetitionSimulator.effectiveJurySize(4, null, true));
	}

	@Test
	public void simulationGroupsUseExpectedTimeThenNaturalName() {
		LocalDateTime later = LocalDateTime.of(2026, 12, 7, 12, 0);
		LocalDateTime earlier = LocalDateTime.of(2026, 12, 7, 10, 0);
		Group group12 = new Group("12", null, later);
		Group group1 = new Group("1", null, earlier);
		Group group3 = new Group("3", null, later);
		Group unscheduled2 = new Group("2", null, null);
		Group unscheduled10 = new Group("10", null, null);

		List<Group> groups = new ArrayList<>(List.of(unscheduled10, group12, unscheduled2, group3, group1));
		groups.sort(CompetitionSimulator.simulationGroupComparator());

		assertEquals(List.of("1", "3", "12", "2", "10"), groups.stream().map(Group::getName).toList());
	}

	@Test
	public void simulationGroupsUseNaturalNameWhenExpectedTimesAreMissing() {
		Group group12 = new Group("12", null, null);
		Group group1 = new Group("1", null, null);
		Group group2 = new Group("2", null, null);

		List<Group> groups = new ArrayList<>(List.of(group12, group2, group1));
		groups.sort(CompetitionSimulator.simulationGroupComparator());

		assertEquals(List.of("1", "2", "12"), groups.stream().map(Group::getName).toList());
	}

	@Test
	public void resettingSimulationClearsRuntimeState() {
		LocalDateTime previousRun = LocalDateTime.of(2026, 12, 6, 19, 30);
		Group group = new Group("5 WHITE", null, null);
		group.setDone(true);
		group.setFirstSnatchTime(previousRun.minusMinutes(40));
		group.setLastSnatchDecisionTime(previousRun.minusMinutes(25));
		group.setFirstCJTime(previousRun.minusMinutes(15));
		group.setLastCJDecisionTime(previousRun);

		CompetitionSimulator.resetRuntimeStateForSimulation(group);

		assertFalse(group.isDone());
		assertNull(group.getFirstSnatchTime());
		assertNull(group.getLastSnatchDecisionTime());
		assertNull(group.getFirstCJTime());
		assertNull(group.getLastCJDecisionTime());
	}

	@Test
	public void missingStartingWeightUsesEntryTotalWithoutReplacingEnteredOpener() {
		CompetitionSimulator simulator = new CompetitionSimulator();
		Athlete athlete = new Athlete();
		athlete.setValidation(false);
		athlete.setSnatch1Declaration("43");

		simulator.setMissingStartingWeights(athlete, 80, 100);

		assertEquals("43", athlete.getSnatch1Declaration());
		assertEquals("56", athlete.getCleanJerk1Declaration());
	}

	@Test
	public void zeroStartingWeightsAreDerivedFromEntryTotal() {
		CompetitionSimulator simulator = new CompetitionSimulator();
		Athlete athlete = new Athlete();
		athlete.setValidation(false);
		athlete.setSnatch1Declaration("0");
		athlete.setCleanJerk1Declaration("0");

		simulator.setMissingStartingWeights(athlete, 80, 100);

		assertEquals("44", athlete.getSnatch1Declaration());
		assertEquals("56", athlete.getCleanJerk1Declaration());
	}

}