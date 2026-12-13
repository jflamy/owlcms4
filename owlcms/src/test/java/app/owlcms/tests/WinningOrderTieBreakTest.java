/*******************************************************************************
 * Copyright © 2009-present Jean-François Lamy
 *
 * Licensed under the Non-Profit Open Software License version 3.0  ("NPOSL-3.0")
 * License text at https://opensource.org/licenses/NPOSL-3.0
 *******************************************************************************/
package app.owlcms.tests;

import static org.junit.Assert.assertTrue;

import java.time.LocalDateTime;
import java.util.List;

import org.junit.AfterClass;
import org.junit.BeforeClass;
import org.junit.Test;

import app.owlcms.data.athlete.Athlete;
import app.owlcms.data.athlete.AthleteRepository;
import app.owlcms.data.athleteSort.Ranking;
import app.owlcms.data.athleteSort.WinningOrderComparator;
import app.owlcms.data.category.Category;
import app.owlcms.data.category.CategoryRepository;
import app.owlcms.data.config.Config;
import app.owlcms.data.config.FeatureSwitch;
import app.owlcms.data.group.Group;
import app.owlcms.data.jpa.JPAService;

/**
 * Ties between athletes of the same category in different sessions are decided by the schedule: the earlier scheduled
 * session wins, and sessions scheduled to start together rank as if they had lifted on a single platform. The actual
 * lift times never matter. Score ties between different categories go to the smallest lot number.
 */
public class WinningOrderTieBreakTest {
	private static final LocalDateTime START = LocalDateTime.of(2026, 8, 26, 12, 0);
	private static final LocalDateTime SCHEDULED = LocalDateTime.of(2026, 8, 26, 10, 0);

	@BeforeClass
	public static void setup() {
		TestStartup.init();
		JPAService.init(true, true);
		Config.initConfig();
		TestData.insertInitialData(5, true);
	}

	@AfterClass
	public static void tearDown() {
		JPAService.close();
	}

	@Test
	public void sequentialSessionsRankByScheduledStartNotLiftTimes() {
		Athlete earlier = recordedAthlete(START.plusHours(3)); // scheduled first, actually lifted last
		Athlete later = recordedAthlete(START);
		Category category = anyCategory();
		earlier.setCategory(category);
		later.setCategory(category);
		earlier.setGroup(session("Earlier", SCHEDULED));
		later.setGroup(session("Later", SCHEDULED.plusHours(2)));

		withLiftingOrderTieBreaks(false, () -> {
			for (Ranking ranking : List.of(Ranking.SNATCH, Ranking.CLEANJERK, Ranking.TOTAL)) {
				WinningOrderComparator comparator = new WinningOrderComparator(ranking, true);
				assertTrue(ranking.toString(), comparator.compare(earlier, later) < 0);
				assertTrue(ranking.toString(), comparator.compare(later, earlier) > 0);
			}
			// rewriting results (jury corrections) does not change the outcome
			for (int attempt = 1; attempt <= 6; attempt++) {
				earlier.setActualLift(attempt, "-100");
				earlier.setActualLift(attempt, "100");
			}
			assertTrue(new WinningOrderComparator(Ranking.SNATCH, true).compare(earlier, later) < 0);
		});
	}

	@Test
	public void concurrentSessionsUseLotNumberAcrossSessions() {
		Athlete bigLot = recordedAthlete(START); // lifted first, but larger lot number
		Athlete smallLot = recordedAthlete(START.plusHours(1));
		Category category = anyCategory();
		bigLot.setCategory(category);
		smallLot.setCategory(category);
		// same scheduled minute, 30 seconds apart: intended to run concurrently
		bigLot.setGroup(session("Red", SCHEDULED));
		smallLot.setGroup(session("Blue", SCHEDULED.plusSeconds(30)));
		bigLot.setLotNumber(90);
		smallLot.setLotNumber(10);

		withLiftingOrderTieBreaks(false, () -> {
			for (Ranking ranking : List.of(Ranking.SNATCH, Ranking.CLEANJERK, Ranking.TOTAL)) {
				WinningOrderComparator comparator = new WinningOrderComparator(ranking, true);
				assertTrue(ranking.toString(), comparator.compare(smallLot, bigLot) < 0);
				assertTrue(ranking.toString(), comparator.compare(bigLot, smallLot) > 0);
			}
		});
	}

	@Test
	public void liftingOrderToggleOverridesTheSchedule() {
		Athlete earlier = recordedAthlete(START);
		Athlete later = recordedAthlete(START.plusHours(1));
		Category category = anyCategory();
		earlier.setCategory(category);
		later.setCategory(category);
		earlier.setGroup(session("Earlier", SCHEDULED));
		later.setGroup(session("Later", SCHEDULED.plusHours(2)));
		earlier.setLotNumber(90);
		later.setLotNumber(10);

		withLiftingOrderTieBreaks(false,
		        () -> assertTrue(new WinningOrderComparator(Ranking.TOTAL, true).compare(earlier, later) < 0));
		withLiftingOrderTieBreaks(true,
		        () -> assertTrue(new WinningOrderComparator(Ranking.TOTAL, true).compare(earlier, later) > 0));
	}

	@Test
	public void sameSessionTieUsesLotWhenStartNumbersMissing() {
		Athlete smallLot = recordedAthlete(START);
		Athlete largeLot = recordedAthlete(START);
		Category category = anyCategory();
		Group session = session("Session", SCHEDULED);
		for (Athlete athlete : List.of(smallLot, largeLot)) {
			athlete.setCategory(category);
			athlete.setGroup(session);
			athlete.setStartNumber(0);
		}
		smallLot.setLotNumber(10);
		largeLot.setLotNumber(90);

		withLiftingOrderTieBreaks(false, () -> {
			for (Ranking ranking : List.of(Ranking.SNATCH, Ranking.CLEANJERK, Ranking.TOTAL)) {
				WinningOrderComparator comparator = new WinningOrderComparator(ranking, true);
				assertTrue(ranking.toString(), comparator.compare(smallLot, largeLot) < 0);
				assertTrue(ranking.toString(), comparator.compare(largeLot, smallLot) > 0);
			}
			// assigned start numbers prevail over lot numbers within a session
			largeLot.setStartNumber(1);
			smallLot.setStartNumber(2);
			assertTrue(new WinningOrderComparator(Ranking.SNATCH, true).compare(largeLot, smallLot) < 0);
		});
	}

	@Test
	public void crossCategoryScoreTieUsesLotNumber() {
		Athlete smallLot = recordedAthlete(START.plusHours(1)); // lifted later, smaller lot
		Athlete largeLot = recordedAthlete(START);
		List<Category> categories = twoCategories();
		smallLot.setCategory(categories.get(0));
		largeLot.setCategory(categories.get(1));
		smallLot.setGroup(session("Later", SCHEDULED.plusHours(2)));
		largeLot.setGroup(session("Earlier", SCHEDULED));
		smallLot.setLotNumber(10);
		largeLot.setLotNumber(90);

		withLiftingOrderTieBreaks(false, () -> {
			WinningOrderComparator comparator = new WinningOrderComparator(Ranking.TOTAL, true);
			assertTrue(comparator.compareTotalResultOrder(smallLot, largeLot, true) < 0);
			assertTrue(comparator.compareTotalResultOrder(largeLot, smallLot, true) > 0);
			assertTrue(comparator.compareSnatchResultOrder(smallLot, largeLot, true) < 0);
		});
	}

	private static Athlete recordedAthlete(LocalDateTime firstLift) {
		Athlete athlete = new Athlete();
		athlete.setValidation(false);
		for (int attempt = 1; attempt <= 6; attempt++) {
			athlete.recordLift(attempt, "100", firstLift.plusMinutes(attempt));
		}
		return athlete;
	}

	private static Group session(String name, LocalDateTime scheduledStart) {
		Group group = new Group(name);
		group.setCompetitionTime(scheduledStart);
		return group;
	}

	private static Category anyCategory() {
		return AthleteRepository.findAll().stream()
		        .map(Athlete::getCategory)
		        .filter(candidate -> candidate != null && candidate.getAgeGroup() != null)
		        .findFirst().orElseThrow();
	}

	private static List<Category> twoCategories() {
		List<Category> distinct = CategoryRepository.findActive().stream()
		        .filter(candidate -> candidate.getAgeGroup() != null)
		        .distinct().limit(2).toList();
		assertTrue("test data must provide two categories", distinct.size() >= 2);
		return distinct;
	}

	private static void withLiftingOrderTieBreaks(boolean enabled, Runnable test) {
		Config config = Config.getCurrent();
		boolean previous = config.getFeatureSwitchValue(FeatureSwitch.ALWAYS_USE_LIFTING_ORDER_TIE_BREAKS);
		try {
			config.setFeatureSwitchValue(FeatureSwitch.ALWAYS_USE_LIFTING_ORDER_TIE_BREAKS, enabled);
			test.run();
		} finally {
			config.setFeatureSwitchValue(FeatureSwitch.ALWAYS_USE_LIFTING_ORDER_TIE_BREAKS, previous);
		}
	}
}
