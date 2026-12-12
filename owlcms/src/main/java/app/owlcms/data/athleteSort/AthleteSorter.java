/*******************************************************************************
 * Copyright © 2009-present Jean-François Lamy
 *
 * Licensed under the Non-Profit Open Software License version 3.0  ("NPOSL-3.0")
 * License text at https://opensource.org/licenses/NPOSL-3.0
 *******************************************************************************/
package app.owlcms.data.athleteSort;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.ListIterator;
import java.util.Objects;
import java.util.Random;
import java.util.stream.Collectors;

import javax.persistence.EntityManager;

import org.slf4j.LoggerFactory;

import app.owlcms.data.agegroup.Championship;
import app.owlcms.data.agegroup.ChampionshipType;
import app.owlcms.data.agegroup.DefaultChampionship;
import app.owlcms.data.athlete.Athlete;
import app.owlcms.data.athlete.AthleteRepository;
import app.owlcms.data.athlete.EligibleForIndividualRankingStatus;
import app.owlcms.data.category.Category;
import app.owlcms.data.category.Participation;
import app.owlcms.data.competition.Competition;
import app.owlcms.data.group.Group;
import app.owlcms.data.jpa.JPAService;
import app.owlcms.spreadsheet.PAthlete;
import ch.qos.logback.classic.Logger;

/**
 * The Class AthleteSorter.
 *
 * @author jflamy
 * @since
 */

@SuppressWarnings("serial")
public class AthleteSorter implements Serializable {

	public static class TopScore {
		public double best;
		public List<Athlete> topAthletes;

		TopScore(double best, List<Athlete> topAthletes) {
			this.best = best;
			this.topAthletes = topAthletes;
		}
	}

	private static final Logger logger = (Logger) LoggerFactory.getLogger(AthleteSorter.class);

	/**
	 * Sorts and ranks one championship (or an explicitly selected report population).
	 * Only the supplied PAthletes' participations are changed; duplicates receive the same rank.
	 */
	public static void assignBestAthleteRanks(List<PAthlete> athletes, Ranking rankingType) {
		if (rankingType == null || !RankingConfig.getAllScoringRankings().contains(rankingType)) {
			throw new IllegalArgumentException("Best-athlete ranking requires a scoring system: " + rankingType);
		}
		for (PAthlete athlete : athletes) {
			Objects.requireNonNull(athlete.getId(), "Best-athlete ranking requires an athlete ID");
			Objects.requireNonNull(athlete.getGender(), "Best-athlete ranking requires a gender");
			Objects.requireNonNull(athlete.getMainRankings(), "Best-athlete ranking requires a participation");
		}
		WinningOrderComparator scoreOrder = new WinningOrderComparator(rankingType, true);
		Comparator<PAthlete> order = Comparator.comparing(PAthlete::getGender)
		        .thenComparing((left, right) -> scoreOrder.compare(left._getAthlete(), right._getAthlete()))
		        .thenComparing(PAthlete::getId);
		athletes.sort(order);

		BestAthleteRankSetter rankSetter = new BestAthleteRankSetter();
		for (PAthlete athlete : athletes) {
			rankSetter.assign(athlete,
			        getEffectiveIndividualEligibilityStatus(athlete, athlete.getCategory()),
			        Ranking.getRankingValue(athlete._getAthlete(), rankingType));
		}
	}

	/**
	 * Builds independent reporting PAthletes, ranked once with the selected scoring system.
	 * The caller supplies the filtered population; the result contains each athlete once.
	 */
	public static List<PAthlete> bestAthleteOrderCopy(List<? extends Athlete> athletes, Ranking rankingType) {
		List<PAthlete> reportingAthletes = athletes.stream()
		        .map(PAthlete::copyForReporting)
		        .collect(Collectors.toCollection(ArrayList::new));
		assignBestAthleteRanks(reportingAthletes, rankingType);

		List<PAthlete> distinctAthletes = new ArrayList<>();
		Long previousAthleteId = null;
		for (PAthlete athlete : reportingAthletes) {
			if (!athlete.getId().equals(previousAthleteId)) {
				distinctAthletes.add(athlete);
			}
			previousAthleteId = athlete.getId();
		}
		return distinctAthletes;
	}

	public static List<Athlete> assignCategoryRanks(EntityManager em, Group g) {
		List<Athlete> impactedAthletes;
		if (g != null) {
			impactedAthletes = AthleteRepository.findAthletesForGlobalRanking(em, g);
			// logger.debug"all athletes in group's categories {}", impactedAthletes);
		} else {
			impactedAthletes = AthleteRepository.doFindAllByGroupAndWeighIn(em, null, true, null);
			// logger.debug("all athletes in all groups {}", impactedAthletes);
		}

		// List<Athlete> sortedAthletes;
		// sortedAthletes = AthleteSorter.resultsOrderCopy(impactedAthletes, Ranking.SNATCH, true);
		// AthleteSorter.assignEligibleCategoryRanks(sortedAthletes, Ranking.SNATCH);
		// sortedAthletes = AthleteSorter.resultsOrderCopy(impactedAthletes, Ranking.CLEANJERK, true);
		// AthleteSorter.assignEligibleCategoryRanks(sortedAthletes, Ranking.CLEANJERK);
		// sortedAthletes = AthleteSorter.resultsOrderCopy(impactedAthletes, Ranking.TOTAL, true);
		// AthleteSorter.assignEligibleCategoryRanks(sortedAthletes, Ranking.TOTAL);
		// sortedAthletes = AthleteSorter.resultsOrderCopy(impactedAthletes, Ranking.CUSTOM, true);
		// AthleteSorter.assignEligibleCategoryRanks(sortedAthletes, Ranking.CUSTOM);
		// sortedAthletes = AthleteSorter.resultsOrderCopy(impactedAthletes, Ranking.CATEGORY_SCORE, false);
		// AthleteSorter.assignEligibleCategoryRanks(sortedAthletes, Ranking.CATEGORY_SCORE);

		// TreeMap<String, TreeSet<Athlete>> medals =
		Competition.getCurrent().computeMedals(g);
		// TreeSet<Athlete> athletes = medals.get("Open_M81");
		//
		// for (Athlete a : athletes) {
		// logger.debug("---{} {} {} {}",a.getAbbreviatedName(), a.getCategory(), a.getCategoryScore(), a.getCategoryScoreRank());
		// }
		return impactedAthletes;
	}

	/**
	 * Assign ranks within each category, for all athletes in categories present in group. Returns the list of these athletes (i.e. not only these in group g)
	 *
	 * @param g
	 * @return
	 */
	public static List<Athlete> assignCategoryRanks(Group g) {
		List<Athlete> impactedAthletes;
		if (g != null) {
			impactedAthletes = AthleteRepository.findAthletesForGlobalRanking(g, true);
			// logger.debug("all athletes in group's categories {}", impactedAthletes);
		} else {
			impactedAthletes = AthleteRepository.findAllByGroupAndWeighIn(null, true);
			// logger.debug("all athletes in all groups {}", impactedAthletes);
		}

		// List<Athlete> sortedAthletes;
		// sortedAthletes = AthleteSorter.resultsOrderCopy(impactedAthletes, Ranking.SNATCH, true);
		// AthleteSorter.assignEligibleCategoryRanks(sortedAthletes, Ranking.SNATCH);
		// sortedAthletes = AthleteSorter.resultsOrderCopy(impactedAthletes, Ranking.CLEANJERK, true);
		// AthleteSorter.assignEligibleCategoryRanks(sortedAthletes, Ranking.CLEANJERK);
		// sortedAthletes = AthleteSorter.resultsOrderCopy(impactedAthletes, Ranking.TOTAL, true);
		// AthleteSorter.assignEligibleCategoryRanks(sortedAthletes, Ranking.TOTAL);
		// sortedAthletes = AthleteSorter.resultsOrderCopy(impactedAthletes, Ranking.CUSTOM, true);
		// AthleteSorter.assignEligibleCategoryRanks(sortedAthletes, Ranking.CUSTOM);
		// sortedAthletes = AthleteSorter.resultsOrderCopy(impactedAthletes, Ranking.CATEGORY_SCORE, false);
		// AthleteSorter.assignEligibleCategoryRanks(sortedAthletes, Ranking.CATEGORY_SCORE);

		Competition.getCurrent().computeMedals(g);
		return impactedAthletes;
	}

	/**
	 * Assign ranks, sequentially.
	 *
	 * @param sortedList  the sorted list
	 * @param rankingType the ranking type
	 */
	public static void assignCategoryRanks(List<Athlete> sortedList, Ranking rankingType) {
		AthleteSorter.resultsOrder(sortedList, rankingType, true);
		AthleteSorter.assignEligibleCategoryRanks(sortedList, rankingType);
		AthleteSorter.resultsOrder(sortedList, rankingType, false);
	}

	/**
	 * Assign lot numbers, sequentially. Normally called by {@link #drawLots(List)}.
	 *
	 * @param shuffledList the shuffled list
	 */
	static public void assignLotNumbers(List<Athlete> shuffledList) {
		int lotNumber = 1;
		for (Athlete curLifter : shuffledList) {
			curLifter.setLotNumber(lotNumber++);
			curLifter.setStartNumber(0);
		}
	}

	/**
	 * Compute the number of lifts already done. During snatch, exclude cj
	 *
	 * @param lifters the athletes in the group
	 * @return number of lifts
	 */
	static public int countLiftsDone(List<Athlete> lifters) {
		if (lifters != null && !lifters.isEmpty()) {
			int totalSnatch = 0;
			int totalCJ = 0;
			boolean cJHasStarted = false;
			for (Athlete Athlete : lifters) {
				totalSnatch += Athlete.getSnatchAttemptsDone();
				totalCJ += Athlete.getCleanJerkAttemptsDone();
				if (Athlete.getCleanJerkTotal() > 0) {
					cJHasStarted = true;
				}
			}
			if (cJHasStarted || totalSnatch >= lifters.size() * 3) {
				return totalCJ;
			} else {
				return totalSnatch;
			}
		} else {
			return 0;
		}
	}

	static public int countAllLiftsDone(List<Athlete> lifters) {
		if (lifters != null && !lifters.isEmpty()) {
			int totalSnatch = 0;
			int totalCJ = 0;
			for (Athlete Athlete : lifters) {
				totalSnatch += Athlete.getSnatchAttemptsDone();
				totalCJ += Athlete.getCleanJerkAttemptsDone();
			}
			return totalSnatch + totalCJ;
		} else {
			return 0;
		}
	}

	/**
	 * Sort athletes according to official rules (in place) <tableToolbar>
	 * <li>by category</li>
	 * <li>by lot number</li> </tableToolbar>.
	 *
	 * @param athletes the to be sorted
	 */
	static public void displayOrder(List<? extends Athlete> athletes) {
		if (Competition.getCurrent().isManualStartNumbers()) {
			Collections.sort(athletes, new StartNumberOrderComparator());
		} else {
			Collections.sort(athletes, new RegistrationOrderComparator());
		}	
	}

	/**
	 * Sort athletes according to official rules, creating a new list.
	 *
	 * @param toBeSorted the to be sorted
	 * @return athletes, ordered according to their standard order
	 * @see #liftingOrder(List)
	 */
	static public List<Athlete> displayOrderCopy(List<Athlete> toBeSorted) {
		List<Athlete> sorted = new ArrayList<>(toBeSorted);
		displayOrder(sorted);
		return sorted;
	}

	/**
	 * Assign start numbers to the athletes of a session, in list order.
	 * <p>
	 * This is the shared start number rule. Weighed-in athletes get 1..n. Once someone in the session has weighed in,
	 * athletes who did not weigh in get {@link Athlete#NOT_LIFTING_START_NUMBER} so they are ignored when deciding
	 * whether a category is finished. Before anyone weighs in, they get 0 so a future session still counts.
	 *
	 * @param sortedList the sorted list
	 */
	public static void doAssignStartNumbers(List<Athlete> sortedList) {
		boolean weighInStarted = sortedList.stream().anyMatch(AthleteSorter::isWeighedIn);
		int rank = 1;
		for (Athlete curLifter : sortedList) {
			if (isWeighedIn(curLifter)) {
				curLifter.setStartNumber(rank);
				rank++;
			} else {
				curLifter.setStartNumber(weighInStarted ? Athlete.NOT_LIFTING_START_NUMBER : 0);
			}
		}
	}

	/**
	 * Same rule as {@link #doAssignStartNumbers(List)} for manual start numbers: only athletes who did not weigh in
	 * are changed.
	 */
	public static void doMarkNotLifting(List<Athlete> sessionAthletes) {
		boolean weighInStarted = sessionAthletes.stream().anyMatch(AthleteSorter::isWeighedIn);
		for (Athlete a : sessionAthletes) {
			if (!isWeighedIn(a)) {
				a.setStartNumber(weighInStarted ? Athlete.NOT_LIFTING_START_NUMBER : 0);
			}
		}
	}

	/**
	 * @return true if the session athletes do not follow the start number rule of {@link #doAssignStartNumbers(List)}
	 */
	public static boolean needsStartNumbers(List<Athlete> sessionAthletes, boolean manualStartNumbers) {
		boolean weighInStarted = sessionAthletes.stream().anyMatch(AthleteSorter::isWeighedIn);
		return sessionAthletes.stream()
		        .anyMatch(a -> isWeighedIn(a)
		                ? (!manualStartNumbers && a.getStartNumber() <= 0)
		                : (weighInStarted && a.getStartNumber() != Athlete.NOT_LIFTING_START_NUMBER));
	}

	public static boolean isWeighedIn(Athlete a) {
		Double bodyWeight = a.getBodyWeight();
		return bodyWeight != null && bodyWeight > 0.0D;
	}

	/**
	 * Assign start numbers to athletes.
	 *
	 * @param sortedList the sorted list
	 */
	public static void testAssignStartNumbers(List<Athlete> sortedList) {
		doAssignStartNumbers(sortedList);
	}

	/**
	 * Assign lot numbers at random.
	 *
	 * @param toBeShuffled the to be shuffled
	 * @return the list
	 */
	static public List<Athlete> drawLots(List<Athlete> toBeShuffled) {
		List<Athlete> shuffled = new ArrayList<>(toBeShuffled);
		Collections.shuffle(shuffled, new Random());
		assignLotNumbers(shuffled);
		return shuffled;
	}

	/** Draws all competition lots, serialized with session allocations through commit. */
	public static void drawLots() {
		synchronized (Competition.getCurrent()) {
			Objects.requireNonNull(JPAService.runInTransaction(em -> {
				drawLots(AthleteRepository.doFindAll(em));
				return Boolean.TRUE;
			}), "Lot draw transaction failed");
		}
	}

	/**
	 * Randomizes the session's missing lots and appends them after the competition-wide maximum.
	 * Existing lots and all start numbers are preserved; the missing list is re-read under the lock.
	 */
	public static int allocateMissingLotNumbers(Group group) {
		Objects.requireNonNull(group, "Session");
		Objects.requireNonNull(group.getId(), "Persisted session");
		synchronized (Competition.getCurrent()) {
			return JPAService.runInTransaction(em -> {
				List<Athlete> missing = em.createQuery(
				        "select a from Athlete a where a.group.id = :groupId "
				                + "and (a.lotNumber is null or a.lotNumber <= 0)", Athlete.class)
				        .setParameter("groupId", group.getId())
				        .getResultList();
				Integer maximum = em.createQuery("select max(a.lotNumber) from Athlete a", Integer.class)
				        .getSingleResult();
				int lotNumber = maximum == null ? 0 : Math.max(0, maximum);
				Math.addExact(lotNumber, missing.size());
				Collections.shuffle(missing);
				for (Athlete athlete : missing) {
					athlete.setLotNumber(++lotNumber);
				}
				return missing.size();
			});
		}
	}

	public static List<Athlete> fetchForCategoryRanks(EntityManager em, Group g) {
		List<Athlete> impactedAthletes;
		if (g != null) {
			impactedAthletes = AthleteRepository.findAthletesForGlobalRanking(em, g);
			logger.debug("all athletes in group's categories {}", impactedAthletes);
		} else {
			impactedAthletes = AthleteRepository.doFindAllByGroupAndWeighIn(em, null, true, null);
			// logger.debug("all athletes in all groups {}", impactedAthletes);
		}
		return impactedAthletes;
	}

	/**
	 * Gets the rank.
	 *
	 * @param curLifter   the cur lifter
	 * @param rankingType the ranking type
	 * @return the rank
	 */
	public static Integer getRank(Athlete athlete, Ranking rankingType) {
		return switch (rankingType) {
			case SNATCH -> athlete.getMainRankings().getSnatchRank();
			case CLEANJERK -> athlete.getMainRankings().getCleanJerkRank();
			case TOTAL -> athlete.getMainRankings().getTotalRank();
			case CUSTOM -> athlete.getMainRankings().getCustomRank();
			case CATEGORY_SCORE -> athlete.getCategoryScoreRank();
			case SNATCH_CJ_TOTAL -> 0;
			default -> athlete.getBestAthleteRank();
		};
	}

	/**
	 * Effective eligibility status of an athlete <em>for a specific category</em>.
	 * <p>
	 * Two independent concepts are combined here:
	 * <ol>
	 * <li><b>Base eligibility</b> ({@link Athlete#getEffectiveIndividualEligibilityStatus()}): whether the athlete is in
	 * competition at all (ELIGIBLE) or out of competition / disqualified for an administrative, weight, age, invitation
	 * or disciplinary reason. This is category-independent.</li>
	 * <li><b>Loss of total rank</b>: an athlete who had been eligible but can no longer produce a valid total is
	 * reported as {@link EligibleForIndividualRankingStatus#DNF_NO_TOTAL}; an athlete who finishes above zero but
	 * below a required qualifying total is reported as
	 * {@link EligibleForIndividualRankingStatus#DNF_INSUFFICIENT_TOTAL}.</li>
	 * </ol>
	 * The championship's medal and ranking policies are independent (see
	 * {@link Championship#isQualifyingTotalRequiredForMedals()} and
	 * {@link Championship#isQualifyingTotalRequiredForRanking()}).
	 * <p>
	 * Note that DNF only suppresses the <em>total</em> (and total-derived score) ranking. The individual snatch and
	 * clean&amp;jerk lift medals are still awarded; see {@link #isEligibleForLiftRanking(Athlete)}.
	 *
	 * @param athlete  the athlete
	 * @param category the category in which eligibility is being evaluated
	 * @return the effective participation status
	 */
	public static EligibleForIndividualRankingStatus getEffectiveIndividualEligibilityStatus(Athlete athlete, Category category) {
		if (athlete instanceof PAthlete) {
			athlete = ((PAthlete) athlete)._getAthlete();
		}
		EligibleForIndividualRankingStatus status = athlete.getEffectiveIndividualEligibilityStatus();
		if (status != EligibleForIndividualRankingStatus.ELIGIBLE) {
			return status;
		}
		if (hasNoTotal(athlete)) {
			return EligibleForIndividualRankingStatus.DNF_NO_TOTAL;
		}
		if (isQualifyingTotalRequiredForRanking(category)
		        && hasInsufficientQualifyingTotal(athlete, category)) {
			return EligibleForIndividualRankingStatus.DNF_INSUFFICIENT_TOTAL;
		}
		return status;
	}

	/**
	 * Whether the athlete receives a medal (rank 1-3) for the given ranking.
	 *
	 * @param athlete the athlete (for a {@code PAthlete}, ranks and category are those of the participation)
	 * @param ranking the ranking for which the medal is considered
	 * @return {@code true} if a medal is awarded
	 */
	public static boolean isMedalist(Athlete athlete, Ranking ranking) {
		if (athlete == null || ranking == null) {
			return false;
		}
		Integer rank = getRank(athlete, ranking);
		if (rank == null || rank < 1 || rank > 3) {
			return false;
		}
		if ((ranking == Ranking.TOTAL || ranking == Ranking.CATEGORY_SCORE)
		        && isMedalWithheldByQualifyingTotal(athlete)) {
			return false;
		}
		return true;
	}

	private static boolean isMedalWithheldByQualifyingTotal(Athlete athlete) {
		Category category = athlete.getCategory();
		Championship championship = category != null && category.getAgeGroup() != null
		        ? category.getAgeGroup().getChampionship() : Championship.of(null);
		if (!championship.isQualifyingTotalRequiredForMedals()) {
			return false;
		}
		if (category == null || category.getQualifyingTotal() <= 0) {
			return false;
		}
		Integer total = athlete.getTotal();
		return total == null || total < category.getQualifyingTotal();
	}

	private static boolean isQualifyingTotalRequiredForRanking(Category category) {
		Championship championship = category != null && category.getAgeGroup() != null
		        ? category.getAgeGroup().getChampionship() : Championship.of(null);
		return championship.isQualifyingTotalRequiredForRanking();
	}

	/**
	 * Whether the athlete takes part in the <b>total</b> ranking in the given category. An athlete without a total
	 * ({@link EligibleForIndividualRankingStatus#DNF_NO_TOTAL}) still takes part and is ranked 0, so a bomb-out in
	 * the snatch is still counted as competing for the clean&amp;jerk.
	 */
	public static boolean isEligibleForIndividualRanking(Athlete athlete, Category category) {
		EligibleForIndividualRankingStatus status = getEffectiveIndividualEligibilityStatus(athlete, category);
		return status == EligibleForIndividualRankingStatus.ELIGIBLE
		        || status == EligibleForIndividualRankingStatus.DNF_NO_TOTAL;
	}

	/**
	 * Whether the athlete is eligible for the individual <b>lift</b> medals (snatch and clean&amp;jerk).
	 * <p>
	 * Lift medals depend only on the athlete's base eligibility and are <em>deliberately independent of the qualifying
	 * total</em>: failing to reach the category qualifying total may deny the total ranking or medal but not the
	 * snatch/clean&amp;jerk medals. This method therefore unwraps any {@link PAthlete} and consults the underlying
	 * athlete's base status, bypassing the category-aware qualifying-total adjustment performed by
	 * {@link #getEffectiveIndividualEligibilityStatus(Athlete, Category)}.
	 */
	public static boolean isEligibleForLiftRanking(Athlete athlete) {
		if (athlete instanceof PAthlete) {
			athlete = ((PAthlete) athlete)._getAthlete();
		}
		return athlete != null
		        && athlete.getEffectiveIndividualEligibilityStatus() == EligibleForIndividualRankingStatus.ELIGIBLE;
	}

	/**
	 * Whether the athlete has a positive total below the category qualifying total.
	 * <p>
	 * This applies whenever a qualifying total has been captured for the category
	 * ({@link Category#getQualifyingTotal()} &gt; 0) and the championship requires it for ranking.
	 * <p>
	 * The check is only meaningful once the athlete has finished competing ({@link Athlete#isDone(Integer)}); before
	 * that, a still-rising total below the qualifying total must not be treated as insufficient. A zero total is
	 * handled separately as {@link EligibleForIndividualRankingStatus#DNF_NO_TOTAL}.
	 *
	 * @param athlete  the athlete
	 * @param category the category whose qualifying total applies
	 * @return {@code true} when a qualifying total is captured and the athlete finished below it
	 */
	private static boolean hasInsufficientQualifyingTotal(Athlete athlete, Category category) {
		if (athlete == null || category == null || category.getQualifyingTotal() <= 0) {
			return false;
		}
		if (!athlete.isDone(null)) {
			return false;
		}
		Integer total = athlete.getTotal();
		return total != null && total > 0 && total < category.getQualifyingTotal();
	}

	private static boolean hasNoTotal(Athlete athlete) {
		if (athlete == null || athlete.getActuallyAttemptedLifts() <= 0) {
			return false;
		}
		boolean snatchedOut = athlete.getSnatchAttemptsDone() >= 3
		        && (athlete.getBestSnatch() == null || athlete.getBestSnatch() <= 0);
		Integer total = athlete.getTotal();
		return snatchedOut || (athlete.isDone(null) && (total == null || total <= 0));
	}

	/**
	 * Sort athletes according to official rules.
	 * <p>
	 * <li>Lowest weight goes first</li>
	 * <li>At same weight, lower attempt goes first</li>
	 * <li>At same weight and same attempt, whoever lifted first goes first</li>
	 * <li>At first attempt of each lift, lowest lot number goes first if same weight is requested</li>
	 * </p>
	 *
	 * @param toBeSorted the to be sorted
	 */
	static public void liftingOrder(List<Athlete> toBeSorted) {
		Collections.sort(toBeSorted, new LiftOrderComparator());
		int liftOrder = 1;
		for (Athlete curLifter : toBeSorted) {
			curLifter.setLiftOrderRank(liftOrder++);
		}
	}

	/**
	 * Sort athletes according to official rules, creating a new list.
	 *
	 * @param toBeSorted the to be sorted
	 * @return athletes, ordered according to their lifting order
	 * @see #liftingOrder(List)
	 */
	static public List<Athlete> liftingOrderCopy(List<Athlete> toBeSorted) {
		List<Athlete> sorted = new ArrayList<>(toBeSorted);

		liftingOrder(sorted);
		return sorted;
	}

	/**
	 * Sort athletes according to who lifted last.
	 *
	 * @param toBeSorted the to be sorted
	 * @deprecated unused; was meant to highlight athletes who lifted recently. Delete during cleanup, together with
	 *             {@link LiftTimeStampComparator}.
	 */
	@Deprecated
	static public void liftTimeOrder(List<Athlete> toBeSorted) {
		Collections.sort(toBeSorted, new LiftTimeStampComparator());
	}

	/**
	 * Sort athletes according to who lifted last, creating a new list.
	 *
	 * @param toBeSorted the to be sorted
	 * @return athletes, ordered according to their lifting order
	 * @see #liftTimeOrder(List)
	 * @deprecated unused; delete during cleanup, together with {@link LiftTimeStampComparator}.
	 */
	@Deprecated
	static public List<Athlete> LiftTimeOrderCopy(List<Athlete> toBeSorted) {
		List<Athlete> sorted = new ArrayList<>(toBeSorted);
		liftTimeOrder(sorted);
		return sorted;
	}

	public static int pointsFormula(Integer rank, Participation participation) {
		return pointsFormula(rank, championshipFrom(participation));
	}

	public static int pointsFormula(Integer rank, Championship championship) {
		if (rank == null || rank <= 0) {
			return 0;
		}
		if (championship == null) {
			championship = DefaultChampionship.getInstance();
		}
		return pointsFormula(rank,
		        firstPlacePoints(championship),
		        secondPlacePoints(championship),
		        thirdPlacePoints(championship));
	}

	public static int pointsFormula(Integer rank, int firstPlacePoints, int secondPlacePoints, int thirdPlacePoints) {
		if (rank == null || rank <= 0) {
			return 0;
		}
		switch (rank) {
			case 1:
				return firstPlacePoints;
			case 2:
				return secondPlacePoints;
			case 3:
				return thirdPlacePoints;
			default:
				return Math.max(0, thirdPlacePoints - (rank - 3));
		}
	}

	/**
	 * @param a
	 * @return normal points, unless in a Masters championship or a Masters session and IMWA team scoring is enabled
	 */
	public static int imwaPointsFormula(Athlete a) {
		Participation mr = a.getMainRankings();
		int totalPoints = 0;
		Championship championship = championshipFrom(mr);
		if (isImwaMastersTeamPoints(mr)) {
			// IMWA lowers points for 1-person and two-person categories
			Category category = a.getCategory();
			int athleteCount = AthleteRepository.retrieveMastersAthleteCountForCategory(category);
			int rank = mr.getCategoryScoreRank();
			if (rank <= 0) {
				return 0;
			}
			// logger.debug("athlete {} category {} rank={} count={}", a.getAbbreviatedName(), category, rank, athleteCount);
			if (athleteCount == 1) {
				totalPoints = thirdPlacePoints(championship);
			} else if (athleteCount == 2) {
				totalPoints = (rank == 1) ? secondPlacePoints(championship) : ((rank == 2) ? thirdPlacePoints(championship) : 0);
			} else {
				totalPoints = AthleteSorter.pointsFormula(rank, championship);
			}
		} else {
			//
			totalPoints = (mr != null ? mr.getTotalPoints() : 0);
		}
		return totalPoints;
	}

	public static boolean includesLiftTeamPoints(Participation participation) {
		Championship championship = championshipFrom(participation);
		return championship != null
		        && championship.getTeamPointsPolicy().includesSnatchAndCleanJerk()
		        && !isImwaMastersTeamPoints(participation);
	}

	public static boolean includesTotalTeamPoints(Participation participation) {
		Championship championship = championshipFrom(participation);
		return championship == null
		        || championship.getTeamPointsPolicy().includesTotal()
		        || isImwaMastersTeamPoints(participation);
	}

	private static boolean isImwaMastersTeamPoints(Participation p) {
		Competition competition = Competition.getCurrent();
		if (p == null || !competition.isEffectiveImwa()) {
			return false;
		}
		ChampionshipType championshipType = p.getChampionshipType();
		Athlete athlete = p.getAthlete();
		Group session = athlete != null ? athlete.getGroup() : null;
		return (championshipType != null && championshipType.isMasters()) || (session != null && session.isMasters());
	}

	/**
	 * @param rank
	 * @param curLifter
	 * @return
	 */
	public static float pointsFormula(Integer rank, Athlete curLifter) {
		if (rank == null || rank <= 0) {
			return 0;
		}
		Participation mainRankings = curLifter != null ? curLifter.getMainRankings() : null;
		return pointsFormula(rank, mainRankings);
	}

	private static Championship championshipFrom(Participation participation) {
		if (participation == null || participation.getCategory() == null
		        || participation.getCategory().getAgeGroup() == null) {
			return null;
		}
		return participation.getCategory().getAgeGroup().getChampionship();
	}

	private static int firstPlacePoints(Championship championship) {
		return championship.getEffectiveTeamPoints1st();
	}

	private static int secondPlacePoints(Championship championship) {
		return championship.getEffectiveTeamPoints2nd();
	}

	private static int thirdPlacePoints(Championship championship) {
		return championship.getEffectiveTeamPoints3rd();
	}

	static public List<Athlete> registrationBWCopy(List<Athlete> toBeSorted) {
		List<Athlete> sorted = new ArrayList<>(toBeSorted);
		registrationBWOrder(sorted);
		return sorted;
	}

	/**
	 * Sort athletes according to official rules (in place) for the technical meeting <tableToolbar>
	 * <li>by registration category</li>
	 * <li>by lot number</li> </tableToolbar>.
	 *
	 * @param toBeSorted the to be sorted
	 */
	static public void registrationBWOrder(List<Athlete> toBeSorted) {
		Collections.sort(toBeSorted, new RegistrationBWComparator());
	}

	/**
	 * Sort athletes according to official rules (in place) for the technical meeting <tableToolbar>
	 * <li>by registration category</li>
	 * <li>by lot number</li> </tableToolbar>.
	 *
	 * @param toBeSorted the to be sorted
	 */
	static public void registrationExport(List<Athlete> toBeSorted) {
		Collections.sort(toBeSorted, new RegistrationExportComparator());
	}

	/**
	 * Sort athletes according to official rules, creating a new list.
	 *
	 * @param toBeSorted the to be sorted
	 * @return athletes, ordered according to their standard order for the technical meeting
	 * @see #liftingExport(List)
	 */
	static public List<Athlete> registrationExportCopy(List<Athlete> toBeSorted) {
		List<Athlete> sorted = new ArrayList<>(toBeSorted);
		registrationExport(sorted);
		return sorted;
	}

	/**
	 * Sort athletes according to official rules (in place) for the technical meeting <tableToolbar>
	 * <li>by registration category</li>
	 * <li>by lot number</li> </tableToolbar>.
	 *
	 * @param toBeSorted the to be sorted
	 */
	static public void registrationOrder(List<Athlete> toBeSorted) {
		Collections.sort(toBeSorted, new RegistrationOrderComparator());
	}

	/**
	 * Sort athletes according to official rules, creating a new list.
	 *
	 * @param toBeSorted the to be sorted
	 * @return athletes, ordered according to their standard order for the technical meeting
	 * @see #liftingOrder(List)
	 */
	static public List<Athlete> registrationOrderCopy(List<Athlete> toBeSorted) {
		List<Athlete> sorted = new ArrayList<>(toBeSorted);
		registrationOrder(sorted);
		return sorted;
	}

	/**
	 * Sort athletes according to winning order.
	 *
	 * @param toBeSorted  the to be sorted
	 * @param rankingType the ranking type
	 */
	static public void resultsOrder(List<Athlete> toBeSorted, Ranking rankingType, boolean absoluteOrder) {
		Collections.sort(toBeSorted, new WinningOrderComparator(rankingType, absoluteOrder));
	}

	/**
	 * Sort athletes according to winning order, creating a new list.
	 *
	 * @param athletes    the to be sorted
	 * @param rankingType the ranking type
	 * @return athletes, ordered according to their category and totalRank order
	 * @see #liftingOrder(List)
	 */
	static public List<Athlete> resultsOrderCopy(List<? extends Athlete> athletes, Ranking rankingType) {
		List<Athlete> sorted = new ArrayList<>(athletes);
		switch (rankingType) {
			case BW_SINCLAIR:
			case CAT_SINCLAIR:
			case CAT_QPOINTS:
			case CAT_GAMX:
			case SNATCH_CJ_TOTAL:
			case ROBI:
			case SMM:
			case QPOINTS:
			case GAMX:
			case GAMX_M:
			case GAMX_MS:
			case GAMX_MC:
			case GAMX_U:
			case GAMX_A:
			case GAMX_S:
			case GAMX_C:
			case AGEFACTORS:
			case QAGE:
				// logger.debug("ranking type {}",rankingType);
				resultsOrder(sorted, rankingType, true);
				break;
			case SNATCH:
			case TOTAL:
			case CUSTOM:
			case CLEANJERK:
			case CATEGORY_SCORE:
				resultsOrder(sorted, rankingType, false);
				break;
		}
		return sorted;
	}

	/**
	 * Sort athletes according to winning order, creating a new list.
	 *
	 * @param toBeSorted  the to be sorted
	 * @param rankingType the ranking type
	 * @return athletes, ordered according to their category and totalRank order
	 * @see #liftingOrder(List)
	 */
	static public List<Athlete> resultsOrderCopy(List<? extends Athlete> toBeSorted, Ranking rankingType,
	        boolean absoluteOrder) {
		List<Athlete> sorted = new ArrayList<>(toBeSorted);
		switch (rankingType) {
			case BW_SINCLAIR:
			case CAT_SINCLAIR:
			case CAT_QPOINTS:
			case CAT_GAMX:
			case SNATCH_CJ_TOTAL:
			case ROBI:
			case SMM:
			case QPOINTS:
			case GAMX:
			case GAMX_M:
			case GAMX_MS:
			case GAMX_MC:
			case GAMX_U:
			case GAMX_A:
			case GAMX_S:
			case GAMX_C:
			case AGEFACTORS:
			case QAGE:
				resultsOrder(sorted, rankingType, true);
				break;
			case SNATCH:
			case TOTAL:
			case CUSTOM:
			case CLEANJERK:
			case CATEGORY_SCORE:
				resultsOrder(sorted, rankingType, absoluteOrder);
				break;
		}

		return sorted;
	}

	/**
	 * Sort athletes according to official rules (in place) for the start number <tableToolbar>
	 * <li>by registration category</li>
	 * <li>by lot number</li> </tableToolbar>.
	 *
	 * @param toBeSorted the to be sorted
	 */
	static public void startNumberOrder(List<Athlete> toBeSorted) {
		Collections.sort(toBeSorted, new StartNumberOrderComparator());
	}

	/**
	 * Sort athletes according to official rules, creating a new list.
	 *
	 * @param toBeSorted the to be sorted
	 * @return athletes, ordered according to their start number
	 * @see #liftingOrder(List)
	 */
	static public List<Athlete> startNumberOrderCopy(List<Athlete> toBeSorted) {
		List<Athlete> sorted = new ArrayList<>(toBeSorted);
		startNumberOrder(sorted);
		return sorted;
	}

	/**
	 * Sort athletes by team, gender and totalRank so team totals can be assigned.
	 *
	 * @param toBeSorted  the to be sorted
	 * @param rankingType the ranking type
	 * @return
	 */
	public static void teamPointsOrder(List<Athlete> toBeSorted, Ranking rankingType) {
		Collections.sort(toBeSorted, new TeamPointsComparator(rankingType));
	}

	/**
	 * Sort athletes by team and points, without splitting men/women inside each team.
	 *
	 * @param toBeSorted  the list to sort
	 * @param rankingType the ranking type
	 */
	public static void teamPointsOrderMixed(List<Athlete> toBeSorted, Ranking rankingType) {
		Collections.sort(toBeSorted, new TeamPointsComparator(rankingType, false));
	}

	/**
	 * Sort athletes by team, gender and totalRank so team totals can be computed.
	 *
	 * @param athletes    the to be sorted
	 * @param rankingType what type of lift or total is being ranked
	 * @return the list
	 */
	public static List<Athlete> teamPointsOrderCopy(List<? extends Athlete> athletes, Ranking rankingType) {
		List<Athlete> sorted = new ArrayList<>(athletes);
		teamPointsOrder(sorted, rankingType);
		return sorted;
	}

	/**
	 * Sort athletes by team and points, without splitting men/women inside each team, creating a copy.
	 *
	 * @param athletes    the list to copy and sort
	 * @param rankingType what type of lift or total is being ranked
	 * @return the sorted list
	 */
	public static List<Athlete> teamPointsOrderCopyMixed(List<? extends Athlete> athletes, Ranking rankingType) {
		List<Athlete> sorted = new ArrayList<>(athletes);
		teamPointsOrderMixed(sorted, rankingType);
		return sorted;
	}

	public static List<PAthlete> teamPointsOrderedPAthletes(List<Participation> mwAgeGroupParticipations,
	        Ranking rankingType) {
		mwAgeGroupParticipations.sort(new TeamPointsPComparator(rankingType));
		List<PAthlete> res = mwAgeGroupParticipations.stream().map(p -> new PAthlete(p)).collect(Collectors.toList());
		return res;
	}

	public static TopScore topScore(List<Athlete> sortedAthletes, int nbAthletes) {
		return topScore(sortedAthletes, nbAthletes, Championship.of(null).getScoringSystem());
	}

	public static TopScore topScore(List<Athlete> sortedAthletes, int nbAthletes, Ranking scoringSystem) {
		double topScore = 0.0D;
		if (sortedAthletes != null && !sortedAthletes.isEmpty()) {
			ListIterator<Athlete> iterAthletes = sortedAthletes.listIterator();
			while (iterAthletes.hasNext()) {
				Athlete curAthlete = iterAthletes.next();
				Double curScore = Ranking.getRankingValue(curAthlete, scoringSystem);
				if (curScore <= 0) {
					iterAthletes.remove();
				} else {
					if (curScore > topScore) {
						topScore = curScore;
					}
				}
			}
			int minAthletes = java.lang.Math.min(nbAthletes, sortedAthletes.size());
			return new TopScore(topScore, sortedAthletes.subList(0, minAthletes));
		} else {
			sortedAthletes = (new ArrayList<>());
			return new TopScore(0.0D, List.of());
		}
	}

	public static List<Athlete> updateEligibleCategoryRanks(List<Athlete> absoluteOrderList, Ranking rankingType, Category category) {
		List<Athlete> newList = new ArrayList<>();
		MultiCategoryRankSetter rt = new MultiCategoryRankSetter();
		for (Athlete curLifter : absoluteOrderList) {
			final double rankingValue = Ranking.getRankingValue(curLifter, rankingType);
			// we must update the original participations attached to the original athlete, on all updates.
			Athlete realAthlete = ((PAthlete) curLifter)._getAthlete();
			Participation participation = rt.increment(realAthlete, rankingType, rankingValue, category);
			PAthlete e = new PAthlete(participation);
			// logger.debug("new PAthlete realAthlete={} _getAthlete={}", System.identityHashCode(realAthlete), System.identityHashCode(e._getAthlete()));
			// Competition.dumpAthlete("realAthlete", realAthlete);
			newList.add(e);
		}
		return newList;
	}

	/**
	 * Assign ranks, sequentially.
	 *
	 * @param absoluteOrderList list sorted without taking categories into account
	 *
	 * @param rankingType       the ranking type
	 */
	private static void assignEligibleCategoryRanks(List<Athlete> absoluteOrderList, Ranking rankingType) {
		MultiCategoryRankSetter rt = new MultiCategoryRankSetter();
		for (Athlete curLifter : absoluteOrderList) {
			// if (curLifter.isEligibleForIndividualRanking()) {
			final double rankingValue = Ranking.getRankingValue(curLifter, rankingType);
			rt.increment(curLifter, rankingType, rankingValue, null);
			// }
		}
	}

	/**
	 * @param curLifter
	 * @param rankingType
	 * @return
	 */
	@SuppressWarnings("unused")
	private static float computePoints(Athlete curLifter, Ranking rankingType) {
		if (!curLifter.isEligibleForTeamRanking()) {
			return 0;
		}
		switch (rankingType) {
			case SNATCH:
				return pointsFormula(curLifter.getMainRankings().getSnatchRank(), curLifter);
			case CLEANJERK:
				return pointsFormula(curLifter.getMainRankings().getCleanJerkRank(), curLifter);
			case TOTAL:
				return pointsFormula(curLifter.getMainRankings().getTotalRank(), curLifter);
			case CUSTOM:
				return pointsFormula(curLifter.getMainRankings().getCustomRank(), curLifter);
			case SNATCH_CJ_TOTAL:
				return pointsFormula(curLifter.getMainRankings().getSnatchRank(), curLifter)
				        + pointsFormula(curLifter.getMainRankings().getCleanJerkRank(), curLifter)
				        + pointsFormula(curLifter.getMainRankings().getTotalRank(), curLifter);
			default:
				break;
		}
		return 0;
	}

}
