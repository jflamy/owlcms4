/*******************************************************************************
 * Copyright © 2009-present Jean-François Lamy
 *
 * Licensed under the Non-Profit Open Software License version 3.0  ("NPOSL-3.0")
 * License text at https://opensource.org/licenses/NPOSL-3.0
 *******************************************************************************/
package app.owlcms.tests;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import org.junit.After;
import org.junit.AfterClass;
import org.junit.BeforeClass;
import org.junit.Test;

import app.owlcms.audit.AuditOrigin;
import app.owlcms.data.athlete.Athlete;
import app.owlcms.data.athlete.AthleteRepository;
import app.owlcms.data.athlete.LiftTimeEstimator.Estimate;
import app.owlcms.data.athlete.MissingLiftTimes;
import app.owlcms.data.athlete.MissingLiftTimes.OpenSessionException;
import app.owlcms.data.config.Config;
import app.owlcms.data.group.Group;
import app.owlcms.data.group.GroupRepository;
import app.owlcms.data.jpa.JPAService;

public class MissingLiftTimesTest {
	private static final LocalDateTime T = LocalDateTime.of(2026, 12, 3, 10, 0);
	private static final AuditOrigin ORIGIN = AuditOrigin.system("missing lift times test");

	private final List<Long> modified = new ArrayList<>();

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

	@After
	public void clearResults() {
		for (Long id : this.modified) {
			Athlete athlete = AthleteRepository.findById(id);
			athlete.setValidation(false);
			athlete.clearLifts();
			AthleteRepository.save(athlete);
		}
	}

	@Test
	public void doneSessionGetsEstimatedTime() {
		Athlete athlete = athleteInSession();
		setDone(athlete.getGroup(), true);
		athlete.recordLift(1, "100", T);
		athlete.setActualLift(2, "105");
		athlete.recordLift(3, "110", T.plusMinutes(4));
		save(athlete);

		List<Estimate> estimates = MissingLiftTimes.repair(ORIGIN);
		assertEquals(1, estimates.size());
		Athlete saved = AthleteRepository.findById(athlete.getId());
		LocalDateTime estimated = saved.getLiftTime(2);
		assertTrue(estimated.isAfter(T) && estimated.isBefore(T.plusMinutes(4)));
		assertEquals(T, saved.getLiftTime(1));
		assertEquals(T.plusMinutes(4), saved.getLiftTime(3));

		assertTrue(MissingLiftTimes.repair(ORIGIN).isEmpty());
	}

	@Test
	public void openSessionIsRefusedAndNothingChanges() {
		Athlete athlete = athleteInSession();
		setDone(athlete.getGroup(), false);
		athlete.recordLift(1, "100", T);
		athlete.setActualLift(2, "-105");
		save(athlete);

		OpenSessionException e = assertThrows(OpenSessionException.class, () -> MissingLiftTimes.repair(ORIGIN));
		assertEquals(1, e.getMissing().size());
		assertNull(AthleteRepository.findById(athlete.getId()).getLiftTime(2));
	}

	@Test
	public void athleteWithoutSessionIsSkipped() {
		Athlete athlete = athleteInSession();
		athlete.setGroup(null);
		athlete.setActualLift(1, "100");
		save(athlete);

		assertTrue(MissingLiftTimes.repair(ORIGIN).isEmpty());
		assertNull(AthleteRepository.findById(athlete.getId()).getLiftTime(1));
	}

	private Athlete athleteInSession() {
		Athlete athlete = AthleteRepository.findAll().stream()
		        .filter(a -> a.getGroup() != null && !this.modified.contains(a.getId()))
		        .findFirst().orElseThrow();
		athlete.setValidation(false);
		return athlete;
	}

	private void save(Athlete athlete) {
		this.modified.add(athlete.getId());
		AthleteRepository.save(athlete);
	}

	private static void setDone(Group group, boolean done) {
		group.setDone(done);
		GroupRepository.saveRuntimeState(group);
	}
}
