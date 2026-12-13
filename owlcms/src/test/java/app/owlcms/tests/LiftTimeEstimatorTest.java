/*******************************************************************************
 * Copyright © 2009-present Jean-François Lamy
 *
 * Licensed under the Non-Profit Open Software License version 3.0  ("NPOSL-3.0")
 * License text at https://opensource.org/licenses/NPOSL-3.0
 *******************************************************************************/
package app.owlcms.tests;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.time.LocalDateTime;
import java.util.List;

import org.junit.AfterClass;
import org.junit.BeforeClass;
import org.junit.Test;

import app.owlcms.data.athlete.Athlete;
import app.owlcms.data.athlete.Gender;
import app.owlcms.data.athlete.LiftTimeEstimator;
import app.owlcms.data.athlete.LiftTimeEstimator.Estimate;
import app.owlcms.data.config.Config;
import app.owlcms.data.group.Group;
import app.owlcms.data.jpa.JPAService;

public class LiftTimeEstimatorTest {
	private static final LocalDateTime T = LocalDateTime.of(2026, 12, 3, 10, 0);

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
	public void inOrderBetweenSameWeightNeighbours() {
		Athlete a = athlete(1, Gender.F);
		Athlete b = athlete(2, Gender.F);
		Athlete c = athlete(3, Gender.F);
		lift(a, 1, "80", T.plusMinutes(1));
		lift(b, 1, "80", null);
		lift(c, 1, "80", T.plusMinutes(3));

		Estimate e = single(LiftTimeEstimator.estimate(group(), List.of(a, b, c), false, true));
		assertEquals(b, e.athlete());
		assertEquals(T.plusMinutes(2), e.time());
		assertTrue(e.basis(), e.basis().contains("lifting order"));
	}

	@Test
	public void barWeightLimitsTheWindow() {
		Athlete a = athlete(1, Gender.F);
		Athlete b = athlete(2, Gender.F);
		lift(a, 1, "80", T);
		lift(a, 2, "85", null);
		lift(b, 1, "90", T.plusMinutes(6));

		Estimate e = single(LiftTimeEstimator.estimate(group(), List.of(a, b), false, true));
		assertEquals(2, e.liftNo());
		assertEquals(T.plusMinutes(3), e.time());
		assertEquals(T, e.earliest());
		assertEquals(T.plusMinutes(6), e.latest());
	}

	@Test
	public void outOfOrderNeighboursKeepTheWorstCaseWindow() {
		Athlete a = athlete(1, Gender.F);
		Athlete b = athlete(2, Gender.F);
		Athlete c = athlete(3, Gender.F);
		Athlete d = athlete(4, Gender.F);
		lift(d, 1, "75", T);
		lift(a, 1, "80", T.plusMinutes(5));
		lift(b, 1, "80", null);
		lift(c, 1, "80", T.plusMinutes(2));
		lift(d, 2, "85", T.plusMinutes(8));

		Estimate e = single(LiftTimeEstimator.estimate(group(), List.of(a, b, c, d), false, true));
		assertEquals(b, e.athlete());
		assertTrue(e.basis(), e.basis().contains("out of order"));
		assertEquals(T.plusMinutes(4), e.time());
		assertEquals(T, e.earliest());
		assertEquals(T.plusMinutes(8), e.latest());
	}

	@Test
	public void liftsSharingAGapAreSpacedEvenly() {
		Athlete a = athlete(1, Gender.F);
		Athlete b = athlete(2, Gender.F);
		Athlete c = athlete(3, Gender.F);
		Athlete d = athlete(4, Gender.F);
		lift(a, 1, "80", T);
		lift(b, 1, "80", null);
		lift(c, 1, "80", null);
		lift(d, 1, "80", T.plusMinutes(3));

		List<Estimate> estimates = LiftTimeEstimator.estimate(group(), List.of(a, b, c, d), false, true);
		assertEquals(2, estimates.size());
		assertEquals(b, estimates.get(0).athlete());
		assertEquals(T.plusMinutes(1), estimates.get(0).time());
		assertEquals(c, estimates.get(1).athlete());
		assertEquals(T.plusMinutes(2), estimates.get(1).time());
	}

	@Test
	public void lastLiftUsesTheUsualGap() {
		Athlete a = athlete(1, Gender.M);
		Athlete b = athlete(2, Gender.M);
		lift(a, 4, "100", T.plusMinutes(60));
		lift(a, 5, "105", T.plusMinutes(62));
		lift(b, 5, "110", T.plusMinutes(64));
		lift(b, 6, "120", null);

		Estimate e = single(LiftTimeEstimator.estimate(group(), List.of(a, b), false, true));
		assertEquals(6, e.liftNo());
		assertEquals(T.plusMinutes(66), e.time());
		assertEquals(T.plusMinutes(64), e.earliest());
	}

	@Test
	public void existingTimesAndZeroResultsAreLeftAlone() {
		Athlete a = athlete(1, Gender.F);
		lift(a, 1, "80", T);
		lift(a, 2, "-85", null);
		lift(a, 3, "0", null);

		Estimate e = single(LiftTimeEstimator.estimate(group(), List.of(a), false, true));
		assertEquals(2, e.liftNo());
		assertEquals(T, a.getLiftTime(1));
	}

	@Test
	public void genderOrderKeepsBlocksSeparate() {
		Athlete woman = athlete(1, Gender.F);
		Athlete man = athlete(2, Gender.M);
		Athlete otherMan = athlete(3, Gender.M);
		lift(woman, 1, "80", T);
		lift(man, 1, "60", null);
		lift(otherMan, 1, "70", T.plusMinutes(20));
		Group group = group();

		Estimate mixed = single(LiftTimeEstimator.estimate(group, List.of(woman, man, otherMan), false, true));
		assertTrue(mixed.time().isBefore(T));
		Estimate separate = single(LiftTimeEstimator.estimate(group, List.of(woman, man, otherMan), true, true));
		assertTrue(separate.time().isAfter(T));
		assertTrue(separate.time().isBefore(T.plusMinutes(20)));
	}

	private static Group group() {
		Group group = new Group("Test");
		group.setFirstSnatchTime(T.minusMinutes(5));
		group.setFirstCJTime(T.plusMinutes(55));
		return group;
	}

	private static Athlete athlete(int startNumber, Gender gender) {
		Athlete athlete = new Athlete();
		athlete.setValidation(false);
		athlete.setStartNumber(startNumber);
		athlete.setLotNumber(startNumber);
		athlete.setGender(gender);
		return athlete;
	}

	private static void lift(Athlete athlete, int liftNo, String result, LocalDateTime time) {
		athlete.setActualLift(liftNo, result);
		athlete.setLiftTime(liftNo, time);
	}

	private static Estimate single(List<Estimate> estimates) {
		assertEquals(1, estimates.size());
		return estimates.get(0);
	}
}
