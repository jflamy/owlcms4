/*******************************************************************************
 * Copyright © 2009-present Jean-François Lamy
 *
 * Licensed under the Non-Profit Open Software License version 3.0  ("NPOSL-3.0")
 * License text at https://opensource.org/licenses/NPOSL-3.0
 *******************************************************************************/
package app.owlcms.tests;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.After;
import org.junit.AfterClass;
import org.junit.Before;
import org.junit.BeforeClass;
import org.junit.Test;

import app.owlcms.data.competition.Competition;
import app.owlcms.data.config.Config;
import app.owlcms.data.group.Group;
import app.owlcms.data.group.GroupRepository;
import app.owlcms.data.jpa.JPAService;
import app.owlcms.data.platform.Platform;
import app.owlcms.data.platform.PlatformRepository;
import app.owlcms.fieldofplay.FieldOfPlay;
import app.owlcms.fieldofplay.MockFieldOfPlay;
import app.owlcms.init.OwlcmsFactory;
import app.owlcms.init.TestFopRegistry;
import tools.jackson.databind.ObjectMapper;

/**
 * The jury size and the number of referees are chosen for each session, and are the starting values when the session
 * is loaded on a platform. The competition jury size is the upper bound.
 */
public class SessionPresetsTest {

	private Platform platform;
	private Map<String, FieldOfPlay> previousFops;

	@BeforeClass
	public static void setupTests() {
		TestStartup.init();
		JPAService.init(true, true);
		Config.initConfig();
		TestData.insertInitialData(5, true);
	}

	@AfterClass
	public static void tearDownTests() {
		Competition.setCurrent(null);
		JPAService.close();
	}

	@Before
	public void setup() {
		this.previousFops = TestFopRegistry.replace(new LinkedHashMap<>());
		Competition.getCurrent().setJurySize(4);
		this.platform = PlatformRepository.findAll().get(0);
		this.platform.setJurySize(null);
		PlatformRepository.saveJurySize(this.platform);
	}

	@After
	public void restoreRegistry() {
		TestFopRegistry.replace(this.previousFops);
	}

	@Test
	public void unsetSessionFollowsTheCompetitionJurySizeAndHasThreeReferees() {
		Group session = new Group("unset");
		assertEquals(Integer.valueOf(4), session.getJurySize());
		assertNull(session.getJurySizeSetting());
		assertEquals(Integer.valueOf(3), session.getRefereeCount());
		assertFalse(session.isSingleReferee());
	}

	@Test
	public void competitionJurySizeIsTheUpperBound() {
		Group session = new Group("capped");
		session.setJurySize(3);
		assertEquals(Integer.valueOf(3), session.getJurySize());
		session.setJurySize(0);
		assertEquals(Integer.valueOf(0), session.getJurySize());
		session.setJurySize(5);
		assertEquals("the competition size caps the session", Integer.valueOf(4), session.getJurySize());
	}

	@Test
	public void copyKeepsTheSessionsOwnChoicesNotTheDefaults() {
		Group unset = new Group("source");
		Group copy = new Group("copy");
		copy.setJurySize(3);
		copy.setRefereeCount(1);
		copy.copyFrom(unset);
		assertNull(copy.getJurySizeSetting());
		assertEquals(Integer.valueOf(3), copy.getRefereeCount());

		unset.setJurySize(3);
		unset.setRefereeCount(1);
		copy.copyFrom(unset);
		assertEquals(Integer.valueOf(3), copy.getJurySizeSetting());
		assertTrue(copy.isSingleReferee());
	}

	@Test
	public void choicesAreSavedWithTheSession() {
		Group session = persist("saved", 3, 1);
		Group reloaded = GroupRepository.getById(session.getId());
		assertEquals(Integer.valueOf(3), reloaded.getJurySizeSetting());
		assertEquals(Integer.valueOf(1), reloaded.getRefereeCount());
	}

	@Test
	public void loadingASessionAppliesItsJurySizeAndNumberOfReferees() {
		FieldOfPlay fop = fop();
		Group small = persist("small", 3, 1);
		fop.loadGroup(small, this, true);
		assertEquals(3, fop.getJurySize());
		assertTrue(fop.isSingleReferee());

		// a session that makes no choice leaves the platform as it is
		Group plain = persist("plain", null, null);
		fop.loadGroup(plain, this, true);
		assertEquals(3, fop.getJurySize());
		assertTrue(fop.isSingleReferee());

		// a session that chooses the defaults applies them
		Group defaults = persist("defaults", 4, 3);
		fop.loadGroup(defaults, this, true);
		assertEquals(4, fop.getJurySize());
		assertFalse(fop.isSingleReferee());
	}

	@Test
	public void reloadingASessionTakesIntoAccountEditsSinceItWasLoaded() {
		FieldOfPlay fop = fop();
		Group session = persist("edited", 3, 1);
		fop.loadGroup(session, this, true);
		assertEquals(3, fop.getJurySize());

		Group edited = GroupRepository.getById(session.getId());
		edited.setJurySize(0);
		edited.setRefereeCount(3);
		GroupRepository.save(edited);

		// reloading hands the stale copy held by the platform
		fop.loadGroup(session, this, true);
		assertEquals(0, fop.getJurySize());
		assertFalse(fop.isSingleReferee());
	}

	@Test
	public void juryChangesOnThePlatformSurviveUntilTheNextLoad() {
		FieldOfPlay fop = fop();
		Group session = persist("runtime", 3, 3);
		fop.loadGroup(session, this, true);
		fop.setJurySize(0);
		assertEquals(0, fop.getJurySize());
	}

	@Test
	public void savingTheSessionBeingLiftedAppliesJurySizeAndRefereesLive() {
		FieldOfPlay fop = fop();
		Group session = persist("live", 3, 3);
		fop.loadGroup(session, this, true);
		OwlcmsFactory.getFopByName().put(fop.getName(), fop);

		Group edited = GroupRepository.getById(session.getId());
		edited.setJurySize(0);
		edited.setRefereeCount(1);
		GroupRepository.save(edited);
		assertEquals(0, fop.getJurySize());
		assertTrue(fop.isSingleReferee());
	}

	@Test
	public void anUnrelatedEditDoesNotUndoAJuryChangeMadeOnThePlatform() {
		FieldOfPlay fop = fop();
		Group session = persist("unrelated", 3, 3);
		fop.loadGroup(session, this, true);
		OwlcmsFactory.getFopByName().put(fop.getName(), fop);
		fop.setJurySize(0);

		Group edited = GroupRepository.getById(session.getId());
		edited.setAnnouncer("Someone");
		GroupRepository.save(edited);
		assertEquals(0, fop.getJurySize());
	}

	@Test
	public void jsonCarriesOnlyTheSessionsOwnChoices() throws Exception {
		ObjectMapper mapper = new ObjectMapper();

		Group unset = mapper.readValue(mapper.writeValueAsString(new Group("unset")), Group.class);
		assertNull(unset.getGenderOrderSetting());
		assertNull(unset.getJurySizeSetting());
		assertNull(unset.getRefereeCountSetting());

		Group chosen = new Group("chosen");
		chosen.setGenderOrder(true);
		chosen.setJurySize(3);
		chosen.setRefereeCount(1);
		Group read = mapper.readValue(mapper.writeValueAsString(chosen), Group.class);
		assertEquals(Boolean.TRUE, read.getGenderOrderSetting());
		assertEquals(Integer.valueOf(3), read.getJurySizeSetting());
		assertEquals(Integer.valueOf(1), read.getRefereeCountSetting());
	}

	private FieldOfPlay fop() {
		FieldOfPlay fop = MockFieldOfPlay.create(List.of(), new MockCountdownTimer(), new MockCountdownTimer());
		fop.setPlatform(this.platform);
		return fop;
	}

	private Group persist(String name, Integer jurySize, Integer referees) {
		return JPAService.runInTransaction(em -> {
			Group g = new Group(name);
			g.setPlatform(em.find(Platform.class, this.platform.getId()));
			g.setJurySize(jurySize);
			g.setRefereeCount(referees);
			em.persist(g);
			return g;
		});
	}
}
