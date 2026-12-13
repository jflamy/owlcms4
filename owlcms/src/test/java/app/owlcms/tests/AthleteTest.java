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
import static org.junit.Assert.fail;

import java.lang.reflect.Field;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import org.junit.AfterClass;
import org.junit.Before;
import org.junit.BeforeClass;
import org.junit.Test;

import app.owlcms.data.agegroup.AgeGroup;
import app.owlcms.data.agegroup.ChampionshipType;
import app.owlcms.data.athlete.Athlete;
import app.owlcms.data.athlete.Gender;
import app.owlcms.data.athlete.RuleViolationException;
import app.owlcms.data.athleteSort.Ranking;
import app.owlcms.data.category.Category;
import app.owlcms.data.category.Participation;
import app.owlcms.data.category.CategoryRepository;
import app.owlcms.data.competition.Competition;
import app.owlcms.data.config.Config;
import app.owlcms.data.jpa.JPAService;
import app.owlcms.fieldofplay.FieldOfPlay;
import app.owlcms.fieldofplay.MockFieldOfPlay;
import app.owlcms.init.OwlcmsSession;
import ch.qos.logback.classic.Level;

public class AthleteTest {

    private static Athlete athlete;
    private static final Level LOGGER_LEVEL = Level.OFF;

    @BeforeClass
    public static void setupTests() {
        TestStartup.init();
        JPAService.init(true, true);
        Config.initConfig();
        Gender.initPublicGenderCodeMapString(Locale.ENGLISH);
        TestData.insertInitialData(5, true);
    }

    @AfterClass
    public static void tearDownTests() {
        JPAService.close();
    }

    @Before
    public void setupTest() {
        FieldOfPlay fopState = MockFieldOfPlay.create(new ArrayList<Athlete>(), new MockCountdownTimer(),
                new MockCountdownTimer());
        OwlcmsSession.setFop(fopState);
        fopState.getLogger().setLevel(LOGGER_LEVEL);
        // EventBus fopBus = fopState.getFopEventBus();

        athlete = new Athlete();
        athlete.setLastName("Strong");
        athlete.setFirstName("Paul");
        athlete.setGender(Gender.M);
        athlete.setBodyWeight(68.5);
        athlete.setSnatch1Declaration("60");
        athlete.setCleanJerk1Declaration("80");
        athlete.setYearOfBirth(1900);
        Category registrationCategory = CategoryRepository.findByCode("Open_M73");
        athlete.setEligibleCategories(new LinkedHashSet<>(Arrays.asList(registrationCategory)));
        athlete.computeCategory(registrationCategory);
    }

    @Test
    public void testFixedFirstNameCasing() {
        assertEquals("JF", athlete.computeFixedFirstName(Locale.ENGLISH, "JF"));
        assertEquals("CJ", athlete.computeFixedFirstName(Locale.ENGLISH, "CJ"));
        assertEquals("Jf", athlete.computeFixedFirstName(Locale.ENGLISH, "jf"));
        assertEquals("Jf", athlete.computeFixedFirstName(Locale.ENGLISH, "Jf"));
        assertEquals("Carlos", athlete.computeFixedFirstName(Locale.ENGLISH, "carlos"));
        assertEquals("Carlos", athlete.computeFixedFirstName(Locale.ENGLISH, "CARLOS"));
        assertEquals("MaryAnne", athlete.computeFixedFirstName(Locale.ENGLISH, "maryAnne"));
        assertEquals("Anne-Marie", athlete.computeFixedFirstName(Locale.ENGLISH, "ANNE-MARIE"));
        assertEquals("Paul II", athlete.computeFixedFirstName(Locale.ENGLISH, "PAUL II"));
        assertEquals("Paul III", athlete.computeFixedFirstName(Locale.ENGLISH, "PAUL III"));
        assertEquals("Paul IV", athlete.computeFixedFirstName(Locale.ENGLISH, "PAUL IV"));
        assertEquals("Paul Vi", athlete.computeFixedFirstName(Locale.ENGLISH, "PAUL VI"));
        assertEquals("Liv", athlete.computeFixedFirstName(Locale.ENGLISH, "LIV"));
        assertEquals("Александр", athlete.computeFixedFirstName(Locale.forLanguageTag("ru"), "АЛЕКСАНДР"));
        assertEquals("דוד", athlete.computeFixedFirstName(Locale.forLanguageTag("he"), "דוד"));
    }

    @Test
    public void testCategoryComputation() {
        // Test the category computation logic
        assertEquals("Category", "M 73", athlete.getCategory().toString());
    }

    @Test
    public void testEntryTotalDoesNotFilterEligibleCategories() {
        Category registrationCategory = CategoryRepository.findByCode("Open_M73");
        int originalQualifyingTotal = registrationCategory.getQualifyingTotal();

        try {
            registrationCategory.setQualifyingTotal(999);
            CategoryRepository.save(registrationCategory);

            List<Category> eligibleCategories = CategoryRepository.doFindEligibleCategories(athlete, athlete.getGender(),
                    athlete.getAge(), athlete.getBodyWeight(), 1);

            assertTrue("entry total below category qualifying total should not remove category eligibility",
                    eligibleCategories.stream().anyMatch(c -> c.sameAs(registrationCategory)));
        } finally {
            registrationCategory.setQualifyingTotal(originalQualifyingTotal);
            CategoryRepository.save(registrationCategory);
        }
    }

    @Test
    public void testEligibleChampionshipsMigrateUsingNewAgeAndWeight() {
        AgeGroup masters40 = ageGroup("M40", "Masters", 40, 44);
        AgeGroup wso40 = ageGroup("WSO M40", "WSO", 40, 44);
        AgeGroup masters45 = ageGroup("M45", "Masters", 45, 49);
        AgeGroup wso45 = ageGroup("WSO M45", "WSO", 45, 49);
        AgeGroup other45 = ageGroup("Other M45", "Other", 45, 49);

        Category oldMasters = category("M40_F75", masters40, 70, 75);
        Category oldWso = category("WSO M40_F75", wso40, 70, 75);
        Category newMasters = category("M45_F85", masters45, 75, 85);
        Category newWso = category("WSO M45_F85", wso45, 75, 85);
        Category newOther = category("Other M45_F85", other45, 75, 85);

        Set<Category> migrated = CategoryRepository.migrateEligibleCategories(
            List.of(newMasters, newWso, newOther), Set.of(oldMasters, oldWso), oldMasters, 100);

        assertEquals(new LinkedHashSet<>(List.of(newMasters, newWso)), migrated);
    }

    @Test
    public void testMigrationAcceptsValidRegistrationCategoryWithoutPriorChampionships() {
        AgeGroup senior = ageGroup("SR", "Senior", 15, 99);
        Category selected = category("SR_F71", senior, 64, 71);

        Set<Category> migrated = CategoryRepository.migrateEligibleCategories(
                List.of(selected), Set.of(), selected, 100);

        assertEquals(Set.of(selected), migrated);
    }

    @Test
    public void testMigrationRejectsCategoriesBelowQualifyingTotal() {
        AgeGroup masters40 = ageGroup("M40", "Masters", 40, 44);
        AgeGroup wso40 = ageGroup("WSO M40", "WSO", 40, 44);
        AgeGroup masters45 = ageGroup("M45", "Masters", 45, 49);
        AgeGroup wso45 = ageGroup("WSO M45", "WSO", 45, 49);
        Category oldMasters = category("M40_F75", masters40, 70, 75);
        Category oldWso = category("WSO M40_F75", wso40, 70, 75);
        Category selectedMasters = category("M45_F85", masters45, 75, 85);
        Category newWso = category("WSO M45_F85", wso45, 75, 85);
        selectedMasters.setQualifyingTotal(110);
        newWso.setQualifyingTotal(110);

        Set<Category> migrated = CategoryRepository.migrateEligibleCategories(
            List.of(selectedMasters, newWso), Set.of(oldMasters, oldWso), oldMasters, 100);

        assertTrue(migrated.isEmpty());
    }

    private static AgeGroup ageGroup(String code, String championshipName, int minimumAge, int maximumAge) {
        AgeGroup ageGroup = new AgeGroup(code, true, minimumAge, maximumAge, Gender.F, "MASTERS", 0);
        ageGroup.setChampionshipName(championshipName);
        return ageGroup;
    }

    private static Category category(String code, AgeGroup ageGroup, double minimumWeight, double maximumWeight) {
        Category category = new Category();
        category.setCode(code);
        category.setAgeGroup(ageGroup);
        category.setGender(Gender.F);
        category.setMinimumWeight(minimumWeight);
        category.setMaximumWeight(maximumWeight);
        return category;
    }

    @Test
    public void testEntryTotalBelowCategoryQualifyingTotalRequiresConfirmation() {
        Category category = new Category();
        category.setQualifyingTotal(100);

        assertTrue("entry total below category qualifying total should require confirmation",
                category.requiresEntryTotalConfirmation(99));
        assertFalse("entry total equal to category qualifying total should not require confirmation",
                category.requiresEntryTotalConfirmation(100));
        assertFalse("entry total above category qualifying total should not require confirmation",
                category.requiresEntryTotalConfirmation(101));
        assertTrue("blank entry total should require confirmation when category has a qualifying total",
                category.requiresEntryTotalConfirmation(null));
        assertTrue("zero entry total should require confirmation when category has a qualifying total",
                category.requiresEntryTotalConfirmation(0));

        category.setQualifyingTotal(0);
        assertFalse("category without qualifying total should not require confirmation",
                category.requiresEntryTotalConfirmation(0));
    }

    /**
     * Test method for {@link org.concordiainternational.competition.data.Athlete#getTotal()}.
     */
    @Test
    public void testGetTotalBombOut() {
        athlete.setSnatch1ActualLift("-60");
        athlete.setSnatch2ActualLift("-60");
        athlete.setSnatch3ActualLift("-60");
        athlete.setCleanJerk1ActualLift("-80");
        athlete.setCleanJerk2ActualLift("-80");
        athlete.setCleanJerk3ActualLift("-80");
        assertEquals("total with full bomb out", 0, (long) athlete.getTotal());
    }

    /**
     * Test method for {@link org.concordiainternational.competition.data.Athlete#getTotal()}.
     */
    @Test
    public void testGetTotalHappyPath() {
        athlete.setSnatch1ActualLift("60");
        athlete.setSnatch2ActualLift("61");
        athlete.setSnatch3ActualLift("62");
        athlete.setCleanJerk1ActualLift("80");
        athlete.setCleanJerk2ActualLift("81");
        athlete.setCleanJerk3ActualLift("82");
        assertEquals("total with all values", 144, (long) athlete.getTotal());
        //assertEquals("robi score", 53.33D, athlete.getRobi(), 0.005);
    }

    /**
     * Test method for {@link org.concordiainternational.competition.data.Athlete#getTotal()}.
     */
    @Test
    public void testGetTotalNoCleanJerkData() {
        athlete.setSnatch1ActualLift("60");
        athlete.setSnatch2ActualLift("61");
        athlete.setSnatch3ActualLift("62");
        athlete.setCleanJerk1ActualLift(null);
        athlete.setCleanJerk2ActualLift(null);
        athlete.setCleanJerk3ActualLift(null);
        assertEquals("total with no clean and jerk results", 0, (long) athlete.getTotal());
    }

    /**
     * Test method for {@link org.concordiainternational.competition.data.Athlete#getTotal()}.
     */
    @Test
    public void testGetTotalNoData() {
        assertEquals("total without any results", 0, (long) athlete.getTotal());
    }

    /**
     * Test method for {@link org.concordiainternational.competition.data.Athlete#getTotal()}.
     */
    @Test
    public void testGetTotalNoSnatchData() {
        athlete.setSnatch1ActualLift(null);
        athlete.setSnatch2ActualLift(null);
        athlete.setSnatch3ActualLift(null);
        athlete.setCleanJerk1ActualLift("80");
        athlete.setCleanJerk2ActualLift("81");
        athlete.setCleanJerk3ActualLift("82");
        assertEquals("total with no snatch results", 0L, (long) athlete.getTotal());
    }

    /**
     * Test method for {@link org.concordiainternational.competition.data.Athlete#getTotal()}.
     */
    @Test
    public void testGetTotalPartialData() {
        athlete.setSnatch1ActualLift("60");
        athlete.setSnatch2ActualLift("");
        athlete.setSnatch3ActualLift(null);
        athlete.setCleanJerk1ActualLift("-80");
        athlete.setCleanJerk2ActualLift("-");
        athlete.setCleanJerk3ActualLift(null);
        assertEquals("total with failed clean and jerk results", 0, (long) athlete.getTotal());
    }

    /**
     * Test method for {@link org.concordiainternational.competition.data.Athlete#getTotal()}.
     */
    @Test
    public void testGetTotalSnatchBombOut() {
        athlete.setSnatch1ActualLift("-60");
        athlete.setSnatch2ActualLift("-60");
        athlete.setSnatch3ActualLift("-60");
        athlete.setCleanJerk1ActualLift("80");
        athlete.setCleanJerk2ActualLift("81");
        athlete.setCleanJerk3ActualLift("-");
        assertEquals("total with snatch bomb out", 0, (long) athlete.getTotal());
    }
    
    @Test
    public void testMaleSMF() {
        athlete.setSnatch1ActualLift("60");
        athlete.setSnatch2ActualLift("61");
        athlete.setSnatch3ActualLift("62");
        athlete.setCleanJerk1ActualLift("80");
        athlete.setCleanJerk2ActualLift("81");
        athlete.setCleanJerk3ActualLift("82");
        athlete.setFullBirthDate(LocalDate.now().minusYears(60));
        assertEquals("SMF 144kg for 68.5kg 60 year old male athlete ", 291.093D ,athlete.getSmhf(), 0.0005D);
    }
    
    @Test
    public void testFemaleSMHF() {
        athlete.setSnatch1ActualLift("60");
        athlete.setSnatch2ActualLift("61");
        athlete.setSnatch3ActualLift("62");
        athlete.setCleanJerk1ActualLift("80");
        athlete.setCleanJerk2ActualLift("81");
        athlete.setCleanJerk3ActualLift("82");
        athlete.setFullBirthDate(LocalDate.now().minusYears(60));
        athlete.setGender(Gender.F);
        assertEquals("SMHF 144kg for 68.5kg 60 year old female athlete ", 306.574D ,athlete.getSmhf(), 0.0005D);
    }
    
    @Test
    public void testScoreWithoutTotalIsZeroOrBestLifts() {
        athlete.setSnatch1ActualLift("-60");
        athlete.setSnatch2ActualLift("-60");
        athlete.setSnatch3ActualLift("-60");
        athlete.setCleanJerk1ActualLift("80");
        athlete.setCleanJerk2ActualLift("81");
        athlete.setCleanJerk3ActualLift("82");
        assertTrue("finished athlete", athlete.isDone());
        assertEquals("bombed out in snatch, no total", 0, athlete.getTotal().intValue());
        assertTrue("best lifts score is not zero", athlete.getSinclairForDelta() > 0.0D);
        assertEquals("zero total implies zero score", 0.0D,
                Ranking.getRankingValue(athlete, Ranking.BW_SINCLAIR, false), 0.0005D);
        assertEquals("score from best snatch + best clean and jerk", athlete.getSinclairForDelta(),
                Ranking.getRankingValue(athlete, Ranking.BW_SINCLAIR, true), 0.0005D);
        assertEquals("total has no best lifts variant", 0.0D,
                Ranking.getRankingValue(athlete, Ranking.TOTAL, true), 0.0005D);
    }

    @Test
    public void testFemaleSinclair2024() {
        athlete.setSnatch1ActualLift("60");
        athlete.setSnatch2ActualLift("61");
        athlete.setSnatch3ActualLift("62");
        athlete.setCleanJerk1ActualLift("80");
        athlete.setCleanJerk2ActualLift("81");
        athlete.setCleanJerk3ActualLift("82");
        athlete.setFullBirthDate(LocalDate.now().minusYears(60));
        athlete.setGender(Gender.F);
        assertEquals("Sinclair2024 144kg for 68.5kg female athlete ", 180.0536D ,athlete.getSinclair(), 0.0005D);
    }
    
    @Test
    public void testFemaleSinclair2020() {
        athlete.setSnatch1ActualLift("60");
        athlete.setSnatch2ActualLift("61");
        athlete.setSnatch3ActualLift("62");
        athlete.setCleanJerk1ActualLift("80");
        athlete.setCleanJerk2ActualLift("81");
        athlete.setCleanJerk3ActualLift("82");
        athlete.setFullBirthDate(LocalDate.now().minusYears(30));
        athlete.setGender(Gender.F);
        assertEquals("Sinclair2020 144kg for 68.5kg female athlete ", 179.8088D ,athlete.getSmhf(), 0.0005D);
    }

    @Test
    public void testCategorySinclairFactorMatchesCategorySinclair() {
        athlete.setSnatch1ActualLift("60");
        athlete.setCleanJerk1ActualLift("80");
        // registered in 73, scored at the senior reference category limit
        assertEquals(73.0, athlete.getCategory().getMaximumWeight(), 0.0);
        assertEquals("category Sinclair and its factor use the same category weight",
                athlete.getCategorySinclair() / athlete.getTotal(), athlete.getCatSinclairFactor(), 1e-9);
    }

    @Test
    public void testStartingTotalViolationClearsWhenCorrected() throws Exception {
        Competition.getCurrent().setEnforce20kgRule(true);
        athlete.setValidation(true);
        athlete.setQualifyingTotal(185);

        try {
            athlete.validateStartingTotalsRule(60, 80, 185);
            fail("Expected 20kg rule violation for insufficient starting total");
        } catch (RuleViolationException.StartingWeightDeclarationViolation expected) {
            // expected
        }

        assertTrue("violation flag should be set after a failed validation", getStartingTotalViolation(athlete));

        athlete.validateStartingTotalsRule(60, 125, 185);

        assertFalse("violation flag should clear after the starting total is corrected", getStartingTotalViolation(athlete));
    }

    @Test
    public void testRequiredInitialAttemptsUsesMastersAgeGroupStart() {
        Competition.getCurrent().setEnforce20kgRule(true);
        Competition.getCurrent().setImwa(true);

        assertEquals("M80 starts at a masters age: 80% rule", "200", requiredInitialAttempts(80, 84, ChampionshipType.U));
        assertTrue(athlete.isStartingTotal80PercentRule());

        assertEquals("championship type is a display option, not the masters criterion",
                "230", requiredInitialAttempts(15, 40, ChampionshipType.MASTERS));
        assertFalse(athlete.isStartingTotal80PercentRule());

        assertEquals("masters age groups start on a multiple of 5", "230", requiredInitialAttempts(31, 34, ChampionshipType.MASTERS));

        Competition.getCurrent().setImwa(false);
        assertEquals("20kg rule for masters without IMWA rules", "230", requiredInitialAttempts(80, 84, ChampionshipType.MASTERS));
        assertFalse(athlete.isStartingTotal80PercentRule());
    }

    private String requiredInitialAttempts(int minAge, int maxAge, ChampionshipType championshipType) {
        AgeGroup ageGroup = new AgeGroup();
        ageGroup.setCode("M" + minAge);
        ageGroup.setGender(Gender.M);
        ageGroup.setMinAge(minAge);
        ageGroup.setMaxAge(maxAge);
        ageGroup.setChampionshipType(championshipType);

        Category category = new Category(60.0, 65.0, Gender.M, true, 0, 0, 0, ageGroup, 0);
        athlete.setParticipations(new ArrayList<>());
        athlete.getParticipations().add(new Participation(athlete, category));
        athlete.computeCategory(category);
        athlete.setEntryTotal(250);
        return athlete.getRequiredInitialAttempts();
    }

    private boolean getStartingTotalViolation(Athlete athlete) throws Exception {
        Field field = Athlete.class.getDeclaredField("startingTotalViolation");
        field.setAccessible(true);
        return field.getBoolean(athlete);
    }

}
