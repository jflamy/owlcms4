/*******************************************************************************
 * Copyright © 2009-present Jean-François Lamy
 *
 * Licensed under the Non-Profit Open Software License version 3.0  ("NPOSL-3.0")
 * License text at https://opensource.org/licenses/NPOSL-3.0
 *******************************************************************************/
package app.owlcms.tests;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import org.junit.AfterClass;
import org.junit.BeforeClass;
import org.junit.Test;

import app.owlcms.data.athlete.Athlete;
import app.owlcms.data.athlete.Gender;
import app.owlcms.data.athleteSort.AthleteSorter;
import app.owlcms.data.competition.Competition;
import app.owlcms.data.config.Config;
import app.owlcms.data.group.Group;
import app.owlcms.data.jpa.JPAService;

/**
 * Calling women first in mixed sessions is a setting of each session. The competition setting is the default for sessions that have none.
 */
public class SessionGenderOrderTest {

	@BeforeClass
	public static void setupTests() {
		TestStartup.init();
		JPAService.init(true, true);
		Config.initConfig();
		Gender.initPublicGenderCodeMapString(Locale.ENGLISH);
		Competition.setCurrent(new Competition());
	}

	@AfterClass
	public static void tearDownTests() {
		Competition.setCurrent(null);
		JPAService.close();
	}

	@Test
	public void unsetSessionFollowsTheCompetitionSetting() {
		Group session = new Group("unset");
		assertFalse("competition default is not mixed", session.isGenderOrder());
		assertFalse(session.isEffectiveGenderOrder());
		Competition.getCurrent().setGenderOrder(true);
		try {
			assertTrue(session.isGenderOrder());
			assertTrue(session.isEffectiveGenderOrder());
		} finally {
			Competition.getCurrent().setGenderOrder(false);
		}
	}

	@Test
	public void womenFirstSessionCallsWomenBeforeLighterMen() {
		List<Athlete> athletes = mixedAthletes(sessionWithGenderOrder("women first", true));
		AthleteSorter.liftingOrder(athletes);
		assertEquals("Woman", athletes.get(0).getFirstName());
		assertEquals("Man", athletes.get(1).getFirstName());
	}

	@Test
	public void ordinarySessionKeepsOneOrderByWeight() {
		List<Athlete> athletes = mixedAthletes(sessionWithGenderOrder("ordinary", false));
		AthleteSorter.liftingOrder(athletes);
		assertEquals("Man", athletes.get(0).getFirstName());
		assertEquals("Woman", athletes.get(1).getFirstName());
	}

	@Test
	public void sessionSettingOverridesTheCompetitionSetting() {
		Competition.getCurrent().setGenderOrder(true);
		try {
			List<Athlete> athletes = mixedAthletes(sessionWithGenderOrder("explicitly ordinary", false));
			AthleteSorter.liftingOrder(athletes);
			assertEquals("Man", athletes.get(0).getFirstName());

			List<Athlete> followers = mixedAthletes(new Group("unset"));
			AthleteSorter.liftingOrder(followers);
			assertEquals("Woman", followers.get(0).getFirstName());
		} finally {
			Competition.getCurrent().setGenderOrder(false);
		}
	}

	@Test
	public void fixedOrderIsASessionSetting() {
		Group session = new Group("fixed");
		session.setFixedOrder(true);
		List<Athlete> athletes = mixedAthletes(session);
		athletes.get(0).setLotNumber(2);
		athletes.get(1).setLotNumber(1);
		AthleteSorter.liftingOrder(athletes);
		assertEquals("lot number order", "Woman", athletes.get(0).getFirstName());
	}

	@Test
	public void roundRobinIsASessionSettingThatDefaultsToTheCompetition() {
		Group session = new Group("rounds");
		List<Athlete> athletes = mixedAthletes(session);
		// the man has done a first attempt, and still asks for less than the woman
		athletes.get(0).setSnatch1ActualLift("60");
		athletes.get(0).setSnatch2Declaration("62");
		AthleteSorter.liftingOrder(athletes);
		assertEquals("Man", athletes.get(0).getFirstName());

		Competition.getCurrent().setRoundRobinOrder(true);
		try {
			AthleteSorter.liftingOrder(athletes);
			assertEquals("first attempts come first", "Woman", athletes.get(0).getFirstName());

			session.setRoundRobinOrder(false);
			AthleteSorter.liftingOrder(athletes);
			assertEquals("Man", athletes.get(0).getFirstName());
		} finally {
			Competition.getCurrent().setRoundRobinOrder(false);
		}
	}

	private static Group sessionWithGenderOrder(String name, boolean genderOrder) {
		Group session = new Group(name);
		session.setGenderOrder(genderOrder);
		return session;
	}

	/** a woman requesting 80 and a man requesting 60, in the same session */
	private static List<Athlete> mixedAthletes(Group session) {
		List<Athlete> athletes = new ArrayList<>();
		athletes.add(athlete("man", Gender.M, 60, 1, session));
		athletes.add(athlete("woman", Gender.F, 80, 2, session));
		return athletes;
	}

	private static Athlete athlete(String firstName, Gender gender, int snatch1, int startNumber, Group session) {
		Athlete a = new Athlete();
		a.setFirstName(firstName);
		a.setLastName("test");
		a.setGender(gender);
		a.setGroup(session);
		a.setStartNumber(startNumber);
		a.setSnatch1Declaration(Integer.toString(snatch1));
		assertTrue(a.getNextAttemptRequestedWeight() == snatch1);
		return a;
	}
}
