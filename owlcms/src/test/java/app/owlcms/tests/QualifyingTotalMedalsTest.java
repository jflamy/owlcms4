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

import java.io.InputStream;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.junit.AfterClass;
import org.junit.BeforeClass;
import org.junit.Test;
import org.slf4j.LoggerFactory;

import app.owlcms.data.agegroup.Championship;
import app.owlcms.data.agegroup.ChampionshipType;
import app.owlcms.data.agegroup.MedalPolicy;
import app.owlcms.data.agegroup.TeamPointsPolicy;
import app.owlcms.data.athlete.Athlete;
import app.owlcms.data.athlete.AthleteRepository;
import app.owlcms.data.athlete.EligibleForIndividualRankingStatus;
import app.owlcms.data.athlete.Gender;
import app.owlcms.data.athleteSort.AthleteSorter;
import app.owlcms.data.athleteSort.Ranking;
import app.owlcms.data.athleteSort.ScoreboardRankData;
import app.owlcms.data.category.Category;
import app.owlcms.data.category.UnfinishedCategories;
import app.owlcms.data.config.Config;
import app.owlcms.data.competition.Competition;
import app.owlcms.data.export.v2.V2Json;
import app.owlcms.data.jpa.JPAService;
import app.owlcms.spreadsheet.JXLSResultSheet;
import app.owlcms.spreadsheet.JXLSWorkbookStreamSource;
import app.owlcms.spreadsheet.PAthlete;
import ch.qos.logback.classic.Logger;
import tools.jackson.databind.JsonNode;

public class QualifyingTotalMedalsTest {
	private static final Logger logger = (Logger) LoggerFactory.getLogger(QualifyingTotalMedalsTest.class);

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

	@Test
	public void qualifyingTotalMedalAndRankingPoliciesAreIndependent() {
		Competition competition = Competition.getCurrent();
		competition.setMigrated(false);
		competition.setImwa(false);
		competition.setSnatchCJTotalMedals(true);
		List<Athlete> athletes = AthleteRepository.findAll();
		assertEquals(4, athletes.size());
		athletes.stream().map(Athlete::getGroup).distinct().forEach(group -> group.setMasters(true));

		athletes.sort(Comparator.comparing(Athlete::getLotNumber));
		athletes.forEach(Athlete::getCategory);
		setResult(athletes.get(0), 90, 110);
		setResult(athletes.get(1), 85, 105);
		setResult(athletes.get(2), 80, 100);
		setResult(athletes.get(3), 75, 95);

		Category category = athletes.get(0).getCategory();
		Championship championship = category.getAgeGroup().getChampionship();
		championship.setMedalPolicy(MedalPolicy.TOTAL_ONLY);
		championship.setTeamPointsPolicy(TeamPointsPolicy.TOTAL_ONLY);
		championship.setQualifyingTotalRequiredForMedals(true);
		championship.setQualifyingTotalRequiredForRanking(true);
		category.setQualifyingTotal(160);
		competition.computeMedalsByCategory(athletes);
		printMedalTable("All above QT", athletes, category);
		assertRanks(athletes, 1, 2, 3, 4);
		assertTotalMedals(athletes, true, true, true, false);
		assertTeamPoints(athletes, 28, 25, 23, 22);

		category.setQualifyingTotal(185);
		championship.setQualifyingTotalRequiredForRanking(false);
		competition.computeMedalsByCategory(athletes);
		printMedalTable("QT required for medals only", athletes, category);
		assertRanks(athletes, 1, 2, 3, 4);
		assertTotalMedals(athletes, true, true, false, false);
		assertTeamPoints(athletes, 28, 25, 23, 22);

		championship.setQualifyingTotalRequiredForMedals(false);
		championship.setQualifyingTotalRequiredForRanking(true);
		competition.computeMedalsByCategory(athletes);
		printMedalTable("QT required for ranking only", athletes, category);
		assertRanks(athletes, 1, 2, -1, -1);
		assertTotalMedals(athletes, true, true, false, false);
		assertTeamPoints(athletes, 28, 25, 0, 0);
		assertEquals("athlete below qualifying total gets DNF_INSUFFICIENT_TOTAL dynamically",
		        EligibleForIndividualRankingStatus.DNF_INSUFFICIENT_TOTAL,
		        AthleteSorter.getEffectiveIndividualEligibilityStatus(athletes.get(2), category));
		assertEquals("base persisted eligibility status on athlete remains ELIGIBLE",
		        EligibleForIndividualRankingStatus.ELIGIBLE,
		        athletes.get(2).getEffectiveIndividualEligibilityStatus());
		Map<String, String> scoreboardFields = ScoreboardRankData.fields(athletes.get(2), Locale.ENGLISH, false);
		assertEquals("scoreboard uses DNQ for total rank when below qualifying total",
		        "DNQ", scoreboardFields.get("totalRank"));
		assertEquals("scoreboard uses DNQ for medal rank when below qualifying total",
		        "DNQ", scoreboardFields.get("medalRank"));
		assertFalse("qualifying total failure does not mark lift rank as DNQ",
		        "DNQ".equals(scoreboardFields.get("snatchRank")));
		PAthlete belowQtPAthlete = new PAthlete(athletes.get(2).getMainRankings());
		assertEquals("Athlete Excel total rank getter returns Integer for ranked lifter",
		        Integer.valueOf(1), athletes.get(0).getTotalRankDisplay());
		assertEquals("PAthlete formatted total rank getter returns DNQ",
		        "DNQ", belowQtPAthlete.getTotalRankDisplay());
		assertEquals("PAthlete formatted category score rank getter returns DNQ",
		        "DNQ", belowQtPAthlete.getCategoryScoreRankDisplay());
		assertEquals("PAthlete formatted snatch rank getter stays numeric Integer",
		        Integer.valueOf(3), belowQtPAthlete.getSnatchRankDisplay());
		assertEquals("in-progress athlete with rank 0 renders empty string in Excel",
		        "", ScoreboardRankData.formatExcelRank(null, 0, Ranking.TOTAL, category, Locale.ENGLISH));
		assertEquals("invited athletes are guests",
		        "Guest", ScoreboardRankData.ineligibleRankLabel(
		                EligibleForIndividualRankingStatus.OOC_INVITED, true, Locale.ENGLISH));
		for (EligibleForIndividualRankingStatus extra : List.of(EligibleForIndividualRankingStatus.OOC_ADMINISTRATIVE,
		        EligibleForIndividualRankingStatus.OOC_DID_NOT_MAKE_WEIGHT,
		        EligibleForIndividualRankingStatus.OOC_OUT_OF_AGE_RANGE, EligibleForIndividualRankingStatus.OOC_OTHER)) {
			assertEquals(extra + " is an extra", "NC",
			        ScoreboardRankData.ineligibleRankLabel(extra, true, Locale.ENGLISH));
		}
		assertEquals("explicit DSQ statuses use DSQ on all rankings",
		        "DSQ", ScoreboardRankData.ineligibleRankLabel(
		                EligibleForIndividualRankingStatus.DSQ_DOPING, false, Locale.ENGLISH));

		// Re-evaluating after a final total update restores rank when QT is met, and bomb-outs show DNF
		setResult(athletes.get(2), 85, 100);
		setBombOut(athletes.get(3), 75);
		competition.computeMedalsByCategory(athletes);
		assertRanks(athletes, 1, 2, 3, 0);
		assertEquals("re-evaluated athlete meeting QT regains numeric total rank",
		        "3", ScoreboardRankData.fields(athletes.get(2), Locale.ENGLISH, false).get("totalRank"));
		assertEquals("bombed-out athlete below QT displays DNF rather than DNQ/DSQ",
		        "DNF", ScoreboardRankData.fields(athletes.get(3), Locale.ENGLISH, false).get("totalRank"));
		assertEquals("Excel getter returns DNF for finished bomb-out",
		        "DNF", athletes.get(3).getTotalRankDisplay());
		assertEquals("French uses NQ for DNQ",
		        "NQ", ScoreboardRankData.ineligibleRankLabel(
		                EligibleForIndividualRankingStatus.DNF_INSUFFICIENT_TOTAL, true, Locale.FRENCH));
		assertEquals("Russian uses Cyrillic abbreviation for DNQ",
		        "НКВ", ScoreboardRankData.ineligibleRankLabel(
		                EligibleForIndividualRankingStatus.DNF_INSUFFICIENT_TOTAL, true, Locale.forLanguageTag("ru")));
		assertEquals("Japanese uses 未達 for DNQ",
		        "未達", ScoreboardRankData.ineligibleRankLabel(
		                EligibleForIndividualRankingStatus.DNF_INSUFFICIENT_TOTAL, true, Locale.JAPANESE));
		assertEquals("stored OOC qualification uses the pre-start extra code",
		        "NC", ScoreboardRankData.ineligibleRankLabel(
		                EligibleForIndividualRankingStatus.OOC_QUALIFICATION, true, Locale.ENGLISH));
		assertEquals("bomb-out has a computed DNF_NO_TOTAL status",
		        EligibleForIndividualRankingStatus.DNF_NO_TOTAL,
		        AthleteSorter.getEffectiveIndividualEligibilityStatus(athletes.get(3), category));

		setSnatchOut(athletes.get(3), 75);
		assertEquals("snatch bomb-out loses the total before the clean&jerk",
		        EligibleForIndividualRankingStatus.DNF_NO_TOTAL,
		        AthleteSorter.getEffectiveIndividualEligibilityStatus(athletes.get(3), category));
		assertTrue("snatch bomb-out still competes, so its category is not finished",
		        AthleteSorter.isEligibleForIndividualRanking(athletes.get(3), category));

		Athlete guest = new Athlete();
		guest.setIndividualEligibilityStatus(EligibleForIndividualRankingStatus.OOC_INVITED);
		assertEquals("never-ranked guest shows the code before any attempts",
		        "Guest", ScoreboardRankData.formatExcelRank(guest, 0, Ranking.SNATCH, null, Locale.ENGLISH));

		championship.setQualifyingTotalRequiredForMedals(false);
		championship.setQualifyingTotalRequiredForRanking(false);
		setResult(athletes.get(2), 80, 100);
		setResult(athletes.get(3), 75, 95);
		competition.computeMedalsByCategory(athletes);
		assertRanks(athletes, 1, 2, 3, 4);
		assertTotalMedals(athletes, true, true, true, false);
		assertTeamPoints(athletes, 28, 25, 23, 22);

		championship.setQualifyingTotalRequiredForMedals(true);
		championship.setQualifyingTotalRequiredForRanking(true);
		category.setQualifyingTotal(0);
		competition.computeMedalsByCategory(athletes);
		printMedalTable("No QT, both requirements on", athletes, category);
		assertRanks(athletes, 1, 2, 3, 4);
		assertTotalMedals(athletes, true, true, true, false);
		assertTeamPoints(athletes, 28, 25, 23, 22);
		assertEquals("without a qualifying total there is no ranking check",
		        EligibleForIndividualRankingStatus.ELIGIBLE,
		        AthleteSorter.getEffectiveIndividualEligibilityStatus(athletes.get(3), category));
	}

	@Test
	public void imwaForcesMedalsOnlyQualificationPolicy() {
		Championship championship = Championship.of(null);
		Championship copy = new Championship("Imwa Copy", ChampionshipType.U);
		Competition competition = Competition.getCurrent();
		boolean previousImwa = competition.isImwa();
		championship.setQualifyingTotalRequiredForMedals(false);
		championship.setQualifyingTotalRequiredForRanking(true);
		try {
			competition.setImwa(true);
			assertTrue(championship.isQualifyingTotalRequiredForMedals());
			assertFalse(championship.isQualifyingTotalRequiredForRanking());
			copy.copyCompetitionSettingsFrom(championship);
			competition.setImwa(false);
			assertFalse(copy.isQualifyingTotalRequiredForMedals());
			assertTrue(copy.isQualifyingTotalRequiredForRanking());
		} finally {
			competition.setImwa(previousImwa);
		}
	}

	@Test
	public void v2ExportCarriesTheQualificationPoliciesInForce() {
		Championship championship = new Championship("Export", ChampionshipType.U);
		Competition competition = Competition.getCurrent();
		boolean previousImwa = competition.isImwa();
		championship.setQualifyingTotalRequiredForMedals(false);
		championship.setQualifyingTotalRequiredForRanking(true);
		try {
			competition.setImwa(true);
			JsonNode imwa = V2Json.toJson(championship);
			assertTrue(imwa.get("qualifyingTotalRequiredForMedals").asBoolean());
			assertFalse(imwa.get("qualifyingTotalRequiredForRanking").asBoolean());
			competition.setImwa(false);
			JsonNode stored = V2Json.toJson(championship);
			assertFalse(stored.get("qualifyingTotalRequiredForMedals").asBoolean());
			assertTrue(stored.get("qualifyingTotalRequiredForRanking").asBoolean());
		} finally {
			competition.setImwa(previousImwa);
		}
	}

	@Test
	public void excelTemplatesRenderNumericRanksAndStatusLabels() throws Exception {
		Competition competition = Competition.getCurrent();
		competition.setMigrated(false);
		competition.setImwa(false);
		List<Athlete> athletes = AthleteRepository.findAll();
		athletes.sort(Comparator.comparing(Athlete::getLotNumber));
		athletes.forEach(Athlete::getCategory);
		setResult(athletes.get(0), 90, 110);
		setResult(athletes.get(1), 85, 105);
		setResult(athletes.get(2), 80, 100);
		setBombOut(athletes.get(3), 75);

		Category category = athletes.get(0).getCategory();
		Championship championship = category.getAgeGroup().getChampionship();
		championship.setQualifyingTotalRequiredForMedals(true);
		championship.setQualifyingTotalRequiredForRanking(true);
		category.setQualifyingTotal(185);
		competition.computeMedalsByCategory(athletes);

		List<Athlete> pAthletes = athletes.stream()
		        .map(a -> (Athlete) new PAthlete(a.getMainRankings()))
		        .toList();

		for (String template : List.of("/templates/protocol/Protocol-A4.xlsx",
		        "/templates/competitionResults/SnCJTot-A4.xlsx")) {
			JXLSResultSheet sheetSource = new JXLSResultSheet(true);
			sheetSource.setTemplateFileName(template);
			sheetSource.setGroup(athletes.get(0).getGroup());
			sheetSource.setSortedAthletes(pAthletes);
			try (InputStream is = sheetSource.createInputStream(); Workbook wb = WorkbookFactory.create(is)) {
				Sheet sheet = wb.getSheetAt(0);
				boolean sawNumericOne = false;
				boolean sawDnq = false;
				boolean sawDnf = false;
				for (Row row : sheet) {
					if (row.getRowNum() < 9) {
						continue;
					}
					Cell rankCell = row.getCell(19); // column T (total rank)
					if (rankCell == null) {
						continue;
					}
					if (rankCell.getCellType() == CellType.NUMERIC && (int) rankCell.getNumericCellValue() == 1) {
						sawNumericOne = true;
					} else if (rankCell.getCellType() == CellType.STRING) {
						if ("DNQ".equals(rankCell.getStringCellValue())) {
							sawDnq = true;
						} else if ("DNF".equals(rankCell.getStringCellValue())) {
							sawDnf = true;
						}
					}
				}
				assertTrue(template + " should write numeric rank 1", sawNumericOne);
				assertTrue(template + " should write DNQ for total below QT", sawDnq);
				assertTrue(template + " should write DNF for finished bomb-out", sawDnf);
			}
		}

		// Best-athlete ranking: below-QT gets DNQ without leaving a rank gap, bomb-out gets DNF (not ext.)
		athletes.get(0).setBodyWeight(75.0);
		athletes.get(1).setBodyWeight(75.0);
		athletes.get(2).setBodyWeight(75.0);
		athletes.get(3).setBodyWeight(75.0);
		// Give athlete 2 a lower body weight so their Sinclair sits between athlete 0 and athlete 1,
		// ensuring a DNQ athlete in the middle does not leave a gap between rank 1 and rank 2.
		athletes.get(2).setBodyWeight(55.0);
		List<PAthlete> bestReport = AthleteSorter.bestAthleteOrderCopy(athletes, Ranking.BW_SINCLAIR);
		Map<Long, PAthlete> byId = new HashMap<>();
		for (PAthlete row : bestReport) {
			byId.put(row.getId(), row);
		}
		assertEquals("top eligible athlete gets best-lifter rank 1",
		        Integer.valueOf(1), byId.get(athletes.get(0).getId()).getBestLifterRankDisplay());
		assertEquals("next eligible athlete gets rank 2 with no gap skipped by DNQ lifter",
		        Integer.valueOf(2), byId.get(athletes.get(1).getId()).getBestLifterRankDisplay());
		assertEquals("below-QT athlete gets DNQ on best-lifter rank, not ext.",
		        "DNQ", byId.get(athletes.get(2).getId()).getBestLifterRankDisplay());
		assertEquals("bombed-out athlete gets DNF on best-lifter rank, not ext.",
		        "DNF", byId.get(athletes.get(3).getId()).getBestLifterRankDisplay());
	}

	@Test
	public void noInterimRanksBlanksCategoryRanksUntilCategoryFinished() {
		Competition competition = Competition.getCurrent();
		competition.setMigrated(false);
		competition.setImwa(false);
		List<Athlete> athletes = AthleteRepository.findAll();
		athletes.sort(Comparator.comparing(Athlete::getLotNumber));
		athletes.forEach(Athlete::getCategory);
		athletes.forEach(a -> a.setBodyWeight(75.0));

		Athlete finished = athletes.get(0);
		Athlete inProgress = athletes.get(1);
		Athlete guest = athletes.get(2);
		Athlete disqualified = athletes.get(3);
		setResult(finished, 90, 110);
		inProgress.setValidation(false);
		inProgress.setSnatch1ActualLift("85");
		inProgress.setSnatch2ActualLift("-85");
		inProgress.setSnatch3ActualLift("-85");
		inProgress.setCleanJerk1ActualLift("105");
		inProgress.setCleanJerk2ActualLift(null);
		inProgress.setCleanJerk3ActualLift(null);
		inProgress.setValidation(true);
		setResult(guest, 80, 100);
		setResult(disqualified, 75, 95);

		EligibleForIndividualRankingStatus guestStatus = guest.getIndividualEligibilityStatus();
		boolean guestEligible = guest.isEligibleForIndividualRanking();
		EligibleForIndividualRankingStatus disqualifiedStatus = disqualified.getIndividualEligibilityStatus();
		boolean disqualifiedEligible = disqualified.isEligibleForIndividualRanking();
		UnfinishedCategories previousUnfinished = AthleteRepository.allUnfinishedCategories;
		boolean previousNoInterim = JXLSWorkbookStreamSource.isNoInterimScoresInResults();
		try {
			guest.setIndividualEligibilityStatus(EligibleForIndividualRankingStatus.OOC_INVITED);
			disqualified.setIndividualEligibilityStatus(EligibleForIndividualRankingStatus.DSQ_DOPING);
			Category category = finished.getCategory();
			category.setQualifyingTotal(0);
			competition.computeMedalsByCategory(athletes);
			finished.setBestAthleteRank(1);
			inProgress.setBestAthleteRank(2);
			PAthlete finishedP = new PAthlete(finished.getMainRankings());

			UnfinishedCategories unfinished = new UnfinishedCategories();
			unfinished.add(category);
			AthleteRepository.setAllUnfinishedCategories(unfinished);
			JXLSWorkbookStreamSource.setNoInterimScoresInResults(true);

			assertEquals("category rank of a finished athlete waits for the category", "",
			        finished.getTotalRankDisplay());
			assertEquals("", finishedP.getTotalRankDisplay());
			assertEquals("", finished.getSnatchRankDisplay());
			assertEquals("", finished.getCleanJerkRankDisplay());
			assertEquals("", finished.getCategoryScoreRankDisplay());
			assertEquals("", inProgress.getTotalRankDisplay());
			assertEquals("guest code is known before the category is finished", "Guest",
			        guest.getTotalRankDisplay());
			assertEquals("Guest", guest.getSnatchRankDisplay());
			assertEquals("disqualification waits for the category", "", disqualified.getTotalRankDisplay());
			assertEquals("best-athlete rank is not tied to a category", Integer.valueOf(1),
			        finished.getBestLifterRankDisplay());
			assertEquals(Integer.valueOf(1), finishedP.getBestLifterRankDisplay());
			assertEquals(Integer.valueOf(2), inProgress.getBestLifterRankDisplay());
			assertTrue("scores are shown while the category is unfinished", inProgress.getCategoryScore() > 0);

			AthleteRepository.setAllUnfinishedCategories(new UnfinishedCategories());
			assertEquals(Integer.valueOf(1), finished.getTotalRankDisplay());
			assertEquals(Integer.valueOf(1), finishedP.getTotalRankDisplay());
			assertEquals("DSQ", disqualified.getTotalRankDisplay());

			AthleteRepository.setAllUnfinishedCategories(unfinished);
			JXLSWorkbookStreamSource.setNoInterimScoresInResults(false);
			assertEquals("ranks are shown when the switch is off", Integer.valueOf(1),
			        finished.getTotalRankDisplay());
		} finally {
			JXLSWorkbookStreamSource.setNoInterimScoresInResults(previousNoInterim);
			AthleteRepository.setAllUnfinishedCategories(previousUnfinished);
			guest.setEligibleForIndividualRanking(guestEligible);
			guest.setIndividualEligibilityStatus(guestStatus);
			disqualified.setEligibleForIndividualRanking(disqualifiedEligible);
			disqualified.setIndividualEligibilityStatus(disqualifiedStatus);
		}
	}

	private static void printMedalTable(String title, List<Athlete> athletes, Category category) {
		StringBuilder table = new StringBuilder("\n").append(title).append('\n');
		boolean showLiftMedals = category.getAgeGroup().getChampionship().getMedalPolicy().includesSnatchAndCleanJerk();
		if (showLiftMedals) {
			table.append(String.format(Locale.ROOT,
			        "%-22s %7s %7s %7s %6s %8s %8s %8s %7s %6s %6s %6s %8s %-18s %-28s%n",
			        "Athlete", "Snatch", "C&J", "Total", "QT", "S Medal", "CJ Medal", "T Medal", "T Rank",
			        "S Pts", "CJ Pts", "T Pts", "Team Pts", "Eligibility", "No Total medal reason"));
		} else {
			table.append(String.format(Locale.ROOT,
			        "%-22s %7s %7s %7s %6s %8s %7s %8s %-18s %-28s%n",
			        "Athlete", "Snatch", "C&J", "Total", "QT", "T Medal", "T Rank", "Team Pts", "Eligibility",
			        "No Total medal reason"));
		}
		for (Athlete athlete : athletes) {
			if (showLiftMedals) {
				table.append(String.format(Locale.ROOT,
				        "%-22s %7d %7d %7d %6d %8s %8s %8s %7d %6d %6d %6d %8d %-18s %-28s%n",
				        athlete.getAbbreviatedName(), athlete.getSnatchTotal(), athlete.getCleanJerkTotal(),
				        athlete.getTotal(), category.getQualifyingTotal(), medal(athlete, Ranking.SNATCH),
				        medal(athlete, Ranking.CLEANJERK), medal(athlete, Ranking.TOTAL), athlete.getTotalRank(),
				        athlete.getSnatchPoints(), athlete.getCleanJerkPoints(), athlete.getTotalPoints(),
				        athlete.getCombinedPoints(),
				        AthleteSorter.getEffectiveIndividualEligibilityStatus(athlete, category),
				        noTotalMedalReason(athlete, category)));
			} else {
				table.append(String.format(Locale.ROOT,
				        "%-22s %7d %7d %7d %6d %8s %7d %8d %-18s %-28s%n",
				        athlete.getAbbreviatedName(), athlete.getSnatchTotal(), athlete.getCleanJerkTotal(),
				        athlete.getTotal(), category.getQualifyingTotal(), medal(athlete, Ranking.TOTAL),
				        athlete.getTotalRank(), athlete.getCombinedPoints(),
				        AthleteSorter.getEffectiveIndividualEligibilityStatus(athlete, category),
				        noTotalMedalReason(athlete, category)));
			}
		}
		logger.info("{}", table);
	}

	private static String noTotalMedalReason(Athlete athlete, Category category) {
		if (AthleteSorter.isMedalist(athlete, Ranking.TOTAL)) {
			return "";
		}
		if (athlete.getTotalRank() < 1) {
			return "DNQ: below QT";
		}
		boolean belowQualifyingTotal = athlete.getTotal() < category.getQualifyingTotal();
		if (athlete.getTotalRank() > 3) {
			return belowQualifyingTotal ? "Outside top 3; below QT" : "Outside top 3";
		}
		return belowQualifyingTotal ? "Below QT (no medal)" : "Not awarded";
	}

	private static String medal(Athlete athlete, Ranking ranking) {
		if (!AthleteSorter.isMedalist(athlete, ranking)) {
			return "-";
		}
		return switch (AthleteSorter.getRank(athlete, ranking)) {
			case 1 -> "Gold";
			case 2 -> "Silver";
			case 3 -> "Bronze";
			default -> "-";
		};
	}

	private static void assertRanks(List<Athlete> athletes, int... expectedRanks) {
		for (int index = 0; index < athletes.size(); index++) {
			assertEquals(expectedRanks[index], athletes.get(index).getTotalRank());
		}
	}

	private static void assertTotalMedals(List<Athlete> athletes, boolean... expectedMedals) {
		for (int index = 0; index < athletes.size(); index++) {
			if (expectedMedals[index]) {
				assertTrue(AthleteSorter.isMedalist(athletes.get(index), Ranking.TOTAL));
				assertTrue(AthleteSorter.isMedalist(athletes.get(index), Ranking.CATEGORY_SCORE));
			} else {
				assertFalse(AthleteSorter.isMedalist(athletes.get(index), Ranking.TOTAL));
				assertFalse(AthleteSorter.isMedalist(athletes.get(index), Ranking.CATEGORY_SCORE));
			}
		}
	}

	private static void assertTeamPoints(List<Athlete> athletes, int... expectedPoints) {
		for (int index = 0; index < athletes.size(); index++) {
			assertEquals(expectedPoints[index], athletes.get(index).getCombinedPoints().intValue());
		}
	}

	private static void setResult(Athlete athlete, int snatch, int cleanJerk) {
		athlete.setValidation(false);
		athlete.setSnatch1ActualLift(Integer.toString(snatch));
		athlete.setSnatch2ActualLift(Integer.toString(-snatch));
		athlete.setSnatch3ActualLift(Integer.toString(-snatch));
		athlete.setCleanJerk1ActualLift(Integer.toString(cleanJerk));
		athlete.setCleanJerk2ActualLift(Integer.toString(-cleanJerk));
		athlete.setCleanJerk3ActualLift(Integer.toString(-cleanJerk));
		athlete.setValidation(true);
	}

	private static void setBombOut(Athlete athlete, int snatch) {
		athlete.setValidation(false);
		athlete.setSnatch1ActualLift(Integer.toString(snatch));
		athlete.setSnatch2ActualLift(Integer.toString(-snatch));
		athlete.setSnatch3ActualLift(Integer.toString(-snatch));
		athlete.setCleanJerk1ActualLift("-95");
		athlete.setCleanJerk2ActualLift("-95");
		athlete.setCleanJerk3ActualLift("-95");
		athlete.setValidation(true);
	}

	private static void setSnatchOut(Athlete athlete, int snatch) {
		athlete.setValidation(false);
		athlete.setSnatch1ActualLift(Integer.toString(-snatch));
		athlete.setSnatch2ActualLift(Integer.toString(-snatch));
		athlete.setSnatch3ActualLift(Integer.toString(-snatch));
		athlete.setCleanJerk1ActualLift(null);
		athlete.setCleanJerk2ActualLift(null);
		athlete.setCleanJerk3ActualLift(null);
		athlete.setValidation(true);
	}
}