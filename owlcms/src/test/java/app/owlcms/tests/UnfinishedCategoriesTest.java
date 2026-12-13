/*******************************************************************************
 * Copyright © 2009-present Jean-François Lamy
 *
 * Licensed under the Non-Profit Open Software License version 3.0  ("NPOSL-3.0")
 * License text at https://opensource.org/licenses/NPOSL-3.0
 *******************************************************************************/
package app.owlcms.tests;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.List;
import java.util.Locale;

import org.junit.AfterClass;
import org.junit.Before;
import org.junit.BeforeClass;
import org.junit.Test;

import app.owlcms.data.athlete.Athlete;
import app.owlcms.data.athlete.AthleteRepository;
import app.owlcms.data.athlete.EligibleForIndividualRankingStatus;
import app.owlcms.data.athlete.Gender;
import app.owlcms.data.category.Category;
import app.owlcms.data.category.UnfinishedCategories;
import app.owlcms.data.config.Config;
import app.owlcms.data.group.Group;
import app.owlcms.data.jpa.JPAService;

public class UnfinishedCategoriesTest {

	@BeforeClass
	public static void setupTests() {
		TestStartup.init();
		JPAService.init(true, true);
		Config.initConfig();
		Gender.initPublicGenderCodeMapString(Locale.ENGLISH);
		TestData.insertInitialData(2, true);
	}

	@AfterClass
	public static void tearDownTests() {
		JPAService.close();
	}

	@Before
	public void resetAthletesToFinished() {
		JPAService.runInTransaction(em -> {
			List<Athlete> athletes = em.createQuery("select a from Athlete a", Athlete.class).getResultList();
			for (Athlete a : athletes) {
				a.setValidation(false);
				a.setCleanJerk3ActualLift("100");
				a.setValidation(true);
				a.setBodyWeight(60.0);
				a.setStartNumber(1);
				a.setIndividualEligibilityStatus(EligibleForIndividualRankingStatus.ELIGIBLE);
				if (a.getGroup() != null) {
					a.getGroup().setDone(false);
					em.merge(a.getGroup());
				}
				em.merge(a);
			}
			return null;
		});
	}

	@Test
	public void matchesAthleteIsDoneAndEligibilitySemantics() {
		List<Athlete> athletes = AthleteRepository.findAll();
		Athlete athlete = athletes.get(0);
		Category category = athlete.getCategory();
		Group group = athlete.getGroup();

		// All finished -> category is finished
		UnfinishedCategories unfinished = AthleteRepository.allUnfinishedCategories();
		assertFalse("all finished athletes should leave category finished", unfinished.contains(category));

		// Eligible athlete with null startNumber and blank C&J3 -> unfinished
		updateAthlete(athlete.getId(), null, null, 60.0, EligibleForIndividualRankingStatus.ELIGIBLE, false);
		assertTrue("eligible athlete with null startNumber and no C&J3 makes category unfinished",
		        AthleteRepository.allUnfinishedCategories().contains(category));

		// Non-numeric C&J3 (e.g. "-") -> still unfinished, matching Athlete.isDone()
		updateAthlete(athlete.getId(), "-", 1, 60.0, EligibleForIndividualRankingStatus.ELIGIBLE, false);
		assertTrue("non-numeric C&J3 makes category unfinished",
		        AthleteRepository.allUnfinishedCategories().contains(category));

		// Ineligible athlete (OOC_INVITED) without C&J3 -> ignored (category finished)
		updateAthlete(athlete.getId(), null, 1, 60.0, EligibleForIndividualRankingStatus.OOC_INVITED, false);
		assertFalse("ineligible athlete does not keep category unfinished",
		        AthleteRepository.allUnfinishedCategories().contains(category));

		// NOT_LIFTING_START_NUMBER with no body weight -> ignored (category finished)
		updateAthlete(athlete.getId(), null, Athlete.NOT_LIFTING_START_NUMBER, null,
		        EligibleForIndividualRankingStatus.ELIGIBLE, false);
		assertFalse("NOT_LIFTING athlete without bodyWeight does not keep category unfinished",
		        AthleteRepository.allUnfinishedCategories().contains(category));

		// Done session with no-show (null bodyWeight) -> ignored (category finished)
		updateAthlete(athlete.getId(), null, 1, null, EligibleForIndividualRankingStatus.ELIGIBLE, true);
		assertFalse("no-show in done session does not keep category unfinished",
		        AthleteRepository.allUnfinishedCategories().contains(category));

		// Done session with weighed-in athlete still missing C&J3 -> unfinished
		updateAthlete(athlete.getId(), null, 1, 60.0, EligibleForIndividualRankingStatus.ELIGIBLE, true);
		assertTrue("weighed-in athlete missing C&J3 in done session keeps category unfinished",
		        AthleteRepository.allUnfinishedCategories().contains(category));

		// Restore group done flag
		JPAService.runInTransaction(em -> {
			Group g = em.find(Group.class, group.getId());
			if (g != null) {
				g.setDone(false);
				em.merge(g);
			}
			return null;
		});
	}

	private void updateAthlete(Long athleteId, String cj3, Integer startNumber, Double bodyWeight,
	        EligibleForIndividualRankingStatus status, boolean groupDone) {
		JPAService.runInTransaction(em -> {
			Athlete a = em.find(Athlete.class, athleteId);
			a.setValidation(false);
			a.setCleanJerk3ActualLift(cj3);
			a.setValidation(true);
			a.setStartNumber(startNumber);
			a.setBodyWeight(bodyWeight);
			a.setIndividualEligibilityStatus(status);
			if (a.getGroup() != null) {
				a.getGroup().setDone(groupDone);
				em.merge(a.getGroup());
			}
			em.merge(a);
			return null;
		});
	}
}
