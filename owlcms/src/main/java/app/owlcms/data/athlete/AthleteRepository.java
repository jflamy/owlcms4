/*******************************************************************************
 * Copyright © 2009-present Jean-François Lamy
 *
 * Licensed under the Non-Profit Open Software License version 3.0  ("NPOSL-3.0")
 * License text at https://opensource.org/licenses/NPOSL-3.0
 *******************************************************************************/
package app.owlcms.data.athlete;

import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.UnaryOperator;
import java.util.stream.Collectors;

import javax.persistence.EntityManager;
import javax.persistence.Query;
import javax.persistence.TypedQuery;

import org.slf4j.LoggerFactory;

import app.owlcms.data.agegroup.AgeGroup;
import app.owlcms.data.agegroup.Championship;
import app.owlcms.data.athleteSort.AthleteSorter;
import app.owlcms.data.athleteSort.BestAthleteRankingService;
import app.owlcms.data.category.Category;
import app.owlcms.data.category.Participation;
import app.owlcms.data.category.UnfinishedCategories;
import app.owlcms.data.competition.Competition;
import app.owlcms.data.group.Group;
import app.owlcms.data.jpa.JPAService;
import app.owlcms.data.jpa.JpaTransactions;
import app.owlcms.data.jpa.SingletonSaves;
import app.owlcms.spreadsheet.PAthlete;
import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import app.owlcms.audit.AthleteAudit;
import app.owlcms.audit.AthleteDiff;
import app.owlcms.audit.AthleteDiff.Change;
import app.owlcms.audit.AuditOrigin;
import app.owlcms.audit.FopAudit.ClockSnapshot;

/**
 * The Class AthleteRepository.
 */
public class AthleteRepository {

	final private static Logger logger = (Logger) LoggerFactory.getLogger(AthleteRepository.class);
	static {
		logger.setLevel(Level.INFO);
	}
	public static UnfinishedCategories allUnfinishedCategories;
	private static final ThreadLocal<Map<String, Integer>> categoryAthleteCount = ThreadLocal.withInitial(HashMap::new);

	public static UnfinishedCategories allUnfinishedCategories() {
		UnfinishedCategories result = new UnfinishedCategories();
		JPAService.runInTransaction(em -> {
			List<Object[]> rows = em.createQuery(
			        "select distinct c.id, a.cleanJerk3ActualLift "
			                + "from Participation p "
			                + "join p.athlete a "
			                + "join a.group g "
			                + "join p.category c "
			                + "where (a.individualEligibilityStatus = :eligible "
			                + "or (a.individualEligibilityStatus is null and a.eligibleForIndividualRanking = true)) "
			                + "and (a.startNumber is null or a.startNumber <> :notLiftingStartNumber "
			                + "or (a.bodyWeight is not null and a.bodyWeight >= 0.01)) "
			                + "and (g.done = false or (a.bodyWeight is not null and a.bodyWeight >= 0.1))",
			        Object[].class)
			        .setParameter("eligible", EligibleForIndividualRankingStatus.ELIGIBLE)
			        .setParameter("notLiftingStartNumber", Athlete.NOT_LIFTING_START_NUMBER)
			        .getResultList();
			Set<Long> unfinishedCategoryIds = new HashSet<>();
			for (Object[] row : rows) {
				if (isUnfinishedLiftValue((String) row[1])) {
					unfinishedCategoryIds.add((Long) row[0]);
				}
			}
			if (!unfinishedCategoryIds.isEmpty()) {
				List<Long> idList = new LinkedList<>(unfinishedCategoryIds);
				int chunkSize = 500;
				for (int i = 0; i < idList.size(); i += chunkSize) {
					List<Long> chunk = idList.subList(i, Math.min(i + chunkSize, idList.size()));
					List<Category> categories = em.createQuery(
					        "select c from Category c left join fetch c.ageGroup where c.id in :ids",
					        Category.class)
					        .setParameter("ids", chunk)
					        .getResultList();
					for (Category category : categories) {
						result.add(category);
					}
				}
			}
			return null;
		});
		logger.debug("unfinishedCategories2 {}", result);
		setAllUnfinishedCategories(result);
		return result;
	}

	private static boolean isUnfinishedLiftValue(String value) {
		if (value == null || value.isBlank()) {
			return true;
		}
		try {
			Integer.parseInt(value);
			return false;
		} catch (NumberFormatException e) {
			return true;
		}
	}

	public static void assignCategoryRanks() {
		JPAService.runInTransaction(em -> {
			// assign ranks to all groups.
			List<Athlete> l = AthleteSorter.assignCategoryRanks(null);
			for (Athlete a : l) {
				em.merge(a);
			}
			em.flush();
			return null;
		});
	}

	/**
	 * Assign start numbers to all the athletes of the session, using {@link AthleteSorter#doAssignStartNumbers(List)}.
	 * Used by the weigh-in page and when lifting starts.
	 */
	public static void assignStartNumbers(Group group) {
		JPAService.runInTransaction((em) -> {
			List<Athlete> sessionAthletes = AthleteRepository.doFindAllByGroupAndWeighIn(em, group, null,
			        (Gender) null);
			AthleteSorter.registrationOrder(sessionAthletes);
			AthleteSorter.doAssignStartNumbers(sessionAthletes);
			return sessionAthletes;
		});
	}

	/**
	 * With manual start numbers, only athletes who did not weigh in are updated.
	 */
	public static void assignStartNumbersUnlessManual(Group group) {
		if (!Competition.getCurrent().isManualStartNumbers()) {
			assignStartNumbers(group);
		} else {
			JPAService.runInTransaction((em) -> {
				List<Athlete> sessionAthletes = AthleteRepository.doFindAllByGroupAndWeighIn(em, group, null,
				        (Gender) null);
				AthleteSorter.doMarkNotLifting(sessionAthletes);
				return sessionAthletes;
			});
		}
	}

	/**
	 * @return true if the start numbers of the session must be (re)assigned before lifting
	 */
	public static boolean needsStartNumbers(Group group) {
		return AthleteSorter.needsStartNumbers(findAllByGroupAndWeighIn(group, (Boolean) null),
		        Competition.getCurrent().isManualStartNumbers());
	}

	/**
	 * Assign start numbers to the list of Athletes.
	 * <p>
	 * Ordering of the initial list is preserved.
	 * <p>
	 * Assumption: Athletes should come from a single session.
	 *
	 * @param athletes
	 */
	public static void assignStartNumbers(List<Athlete> athletes) {
		JPAService.runInTransaction((em) -> {
			List<Athlete> nList = AthleteSorter.registrationOrderCopy(athletes);
			AthleteSorter.doAssignStartNumbers(nList);
			for (Athlete a : athletes) {
				if (a instanceof PAthlete) {
					// defensive, not expected to happen.
					Athlete realAthlete = ((PAthlete) a)._getAthlete();
					em.merge(realAthlete);
				} else {
					em.merge(a);
				}
			}
			return null;
		});
	}

	public static void assignStartNumbersUnlessManual(List<Athlete> athletes) {
		if (!Competition.getCurrent().isManualStartNumbers()) {
			assignStartNumbers(athletes);
		}
	}

	/**
	 * Count filtered.
	 *
	 * @param lastName    the last name
	 * @param group       the group
	 * @param ageDivision the age division
	 * @param weighedIn   the weighed in
	 * @return the int
	 */
	public static int countFiltered(String lastName, Group group, Category category, AgeGroup ageGroup,
	        Championship ageDivision, Gender gender, Boolean weighedIn, String team) {
		return JPAService.runInTransaction(em -> {
			return doCountFiltered(lastName, group, category, ageGroup, ageDivision, gender, weighedIn, team, em);
		});
	}

	/** @return true once lot numbers have been drawn: any athlete has a positive lot number */
	public static boolean anyLotNumberDrawn() {
		return JPAService.runInTransaction(em -> {
			Long count = (Long) em.createQuery("select count(a.id) from Athlete a where a.lotNumber > 0")
			        .getSingleResult();
			return count > 0;
		});
	}

	public static long countTeamMembers(String curTeamName, Gender gender) {
		return JPAService.runInTransaction(em -> {
			Query query = em.createQuery(
			        "select count(distinct a.id) from Athlete a where a.team=:team and a.gender=:gender and a.eligibleForTeamRanking=true");
			query.setParameter("team", curTeamName);
			query.setParameter("gender", gender);
			return (long) query.getFirstResult();
		});
	}

	/**
	 * Delete an athlete
	 *
	 * @param Athlete the athlete
	 */
	public static void delete(Athlete Athlete) {
		JPAService.runInTransaction(em -> {
			Athlete current = getById(Athlete.getId(), em);
			var scopes = BestAthleteRankingService.scopes(current);
			em.remove(current);
			em.flush();
			BestAthleteRankingService.recompute(em, scopes);
			Competition.getCurrent().setRankingsInvalid(true);
			return null;
		});
		AthleteAudit.deleted(Athlete);
	}

	public static Integer doCountFiltered(String lastName, Group group, Category category, AgeGroup ageGroup,
	        Championship ageDivision, Gender gender, Boolean weighedIn, String team, EntityManager em) {
		if (group != null && group.getName() == "*") {
			group = null;
		}
		String selection = filteringSelection(lastName, group, category, ageGroup, ageDivision, gender, weighedIn,
		        team);
		String qlString = "select count(a.id) from Athlete a " + selection;
		logger.trace("count query = {}", qlString);
		Query query = em.createQuery(qlString);
		setFilteringParameters(lastName, group, category, ageGroup, ageDivision, gender, team, query);
		int i = ((Long) query.getSingleResult()).intValue();
		return i;
	}

	@SuppressWarnings("unchecked")
	public static List<Athlete> doFindAll(EntityManager em) {
		return em.createQuery("select distinct a from Athlete a").getResultList();
	}

	public static List<Athlete> doFindAllByAgeroupGroupAndWeighIn(EntityManager em, AgeGroup ageGroup, Group group,
	        Boolean weighedIn,
	        Gender gender, String team) {
		if (group != null && group.getName() == "*") {
			group = null;
		}
		return doFindFiltered(em, (String) null, group, (Category) null, ageGroup, (Championship) null, gender,
		        weighedIn, team,
		        -1, -1);
	}

	public static List<Athlete> doFindAllByGroupAndWeighIn(EntityManager em, Group group, Boolean weighedIn,
	        Gender gender) {
		if (group != null && group.getName() == "*") {
			group = null;
		}
		return doFindFiltered(em, (String) null, group, (Category) null, (AgeGroup) null, (Championship) null, gender,
		        weighedIn, (String) null,
		        -1, -1);
	}

	public static List<Athlete> doFindFiltered(EntityManager em, String lastName, Group group, Category category,
	        AgeGroup ageGroup,
	        Championship ageDivision, Gender gender, Boolean weighedIn, String team, int offset, int limit) {
		if (group != null && group.getName() == "*") {
			group = null;
		}
		// CODEREVIEW this does not appear to work with ageDivision/Championship
		String qlString = "select a from Athlete a"
		        + filteringSelection(lastName, group, category, ageGroup, ageDivision, gender, weighedIn, team)
		        + " order by a.category";
		// logger.trace("find query = {}", qlString);
		Query query = em.createQuery(qlString);
		setFilteringParameters(lastName, group, category, ageGroup, ageDivision, gender, team, query);
		if (offset >= 0) {
			query.setFirstResult(offset);
		}
		if (limit > 0) {
			query.setMaxResults(limit);
		}
		@SuppressWarnings("unchecked")
		List<Athlete> resultList = query.getResultList();
		return resultList;
	}

	/**
	 * @return the list of all athletes
	 */

	public static List<Athlete> findAll() {
		return JPAService.runInTransaction(em -> doFindAll(em));
	}

	public static List<Athlete> findWeighedInWithParticipations(EntityManager em) {
		return em.createQuery(
		        "select distinct a from Athlete a left join fetch a.group g left join fetch a.participations p left join fetch p.category c left join fetch c.ageGroup where a.bodyWeight > 0.1",
		        Athlete.class).getResultList();
	}

	public static List<Athlete> findWeighedInWithParticipations() {
		return JPAService.runInTransaction(AthleteRepository::findWeighedInWithParticipations);
	}

	/**
	 * Find all by group and weigh in.
	 *
	 * @param group     the group
	 * @param weighedIn the weighed in
	 * @return the list
	 */
	public static List<Athlete> findAllByGroupAndWeighIn(Group group, Boolean weighedIn) {
		List<Athlete> findFiltered = findFiltered((String) null, group, (Category) null, (AgeGroup) null,
		        (Championship) null, (Gender) null, weighedIn, (String) null,
		        -1, -1);
		logger.debug("findFiltered found {}", findFiltered.size());
		return findFiltered;
	}

	public static List<Athlete> findAllByGroupAndWeighIn(Group group, Gender gender, boolean weighedIn) {
		return JPAService.runInTransaction(em -> {
			return doFindAllByGroupAndWeighIn(em, group, weighedIn, gender);
		});
	}

	@SuppressWarnings("unchecked")
	public static List<String> findAllTeams() {
		return JPAService.runInTransaction((em) -> {
			Query query = em.createQuery("select distinct a.team from Athlete a");
			List<String> resultList = query.getResultList();
			return resultList.stream().filter(s -> {
				return s != null;
			}).collect(Collectors.toList());
		});
	}

	public static List<Athlete> findAthletesForAgeGroup(AgeGroup ag) {
		return JPAService.runInTransaction((em) -> {
			TypedQuery<Athlete> q = em.createQuery(
			        "select distinct a from Athlete a join a.participations p join p.category c join c.ageGroup ag where ag.id = :agId",
			        Athlete.class);
			q.setParameter("agId", ag.getId());
			return q.getResultList();
		});
	}

	/**
	 * Fetch all athletes needed for leader board
	 *
	 * @param g
	 * @return
	 */
	public static List<Athlete> findAthletesForCategory(Category c) {
		return JPAService.runInTransaction((em) -> {
			TypedQuery<Athlete> q = em.createQuery(
			        "select distinct a from Athlete a join a.participations p join p.category c where c.id = :catId",
			        Athlete.class);
			q.setParameter("catId", c.getId());
			return q.getResultList();
		});
	}

	public static List<Athlete> findAthletesForGlobalRanking(EntityManager emgr, Group g) {
		return doFindAthletesForGlobalRanking(g, emgr, true);
	}

	/**
	 * Fetch all athletes and participations for the categories present in the group. If group is null, all athletes and their participations.
	 *
	 * @param g
	 * @param onlyWeighedIn
	 * @return
	 */

	public static List<Athlete> findAthletesForGlobalRanking(Group g, boolean onlyWeighedIn) {
		return JPAService.runInTransaction((em) -> {
			return doFindAthletesForGlobalRanking(g, em, onlyWeighedIn);
		});
	}

	public static List<Athlete> findAthletesNoParticipations() {
		return JPAService.runInTransaction((em) -> {
			TypedQuery<Athlete> q = em.createQuery(
			        "select distinct a from Athlete a left outer join a.participations p where p is null",
			        Athlete.class);
			return q.getResultList();
		});
	}

	public static List<Athlete> findAthletesNoCategory() {
		return JPAService.runInTransaction((em) -> {
			TypedQuery<Athlete> q = em.createQuery(
			        // Find athletes with no category
			        "select distinct a from Athlete a where a.category is null",
			        Athlete.class);
			return q.getResultList();
		});
	}

	public static Athlete findById(long id) {
		return JPAService.runInTransaction(em -> {
			return getById(id, em);
		});
	}

	/**
	 * Find filtered.
	 *
	 * @param lastName    the last name
	 * @param group       the group
	 * @param ageDivision the age division
	 * @param weighedIn   if weighed (bodyweight > 0)
	 * @param offset      the offset
	 * @param limit       the limit
	 * @return the list
	 */
	public static List<Athlete> findFiltered(String lastName, Group group, Category category, AgeGroup ageGroup,
	        Championship ageDivision, Gender gender, Boolean weighedIn, String team, int offset, int limit) {
		return JPAService.runInTransaction(em -> {
			return doFindFiltered(em, lastName, group, category, ageGroup, ageDivision, gender, weighedIn, team, offset,
			        limit);
		});
	}

	public static UnfinishedCategories getAllUnfinishedCategories() {
		if (allUnfinishedCategories == null) {
			allUnfinishedCategories();
		}
		return allUnfinishedCategories;
	}

	/**
	 * Gets the by id.
	 *
	 * @param id the id
	 * @param em the em
	 * @return the by id
	 */
	@SuppressWarnings("unchecked")
	public static Athlete getById(Long id, EntityManager em) {
		Query query = em.createQuery("select a from Athlete a where a.id=:id");
		query.setParameter("id", id);

		return (Athlete) query.getResultList().stream().findFirst().orElse(null);
	}

	public static int retrieveMastersAthleteCountForCategory(Category category) {
		Map<String, Integer> map = categoryAthleteCount.get();
		if (map.isEmpty()) {
			populateCategoryMastersAthleteCountMap();
		}
		return map.getOrDefault(category.getCode(), 0);
	}

	public static void resetMastersAthleteCountForCategory() {
		categoryAthleteCount.get().clear();
	}

	private static void populateCategoryMastersAthleteCountMap() {
		JPAService.runInTransaction(em -> {
			Query query = em.createQuery(
			        "select p.category.code, count(a.id) from Athlete a join a.participations p join p.category c join c.ageGroup ag where ag.minAge >= 30 and a.bodyWeight > 0.1 group by p.category.code");
			@SuppressWarnings("unchecked")
			List<Object[]> results = query.getResultList();
			Map<String, Integer> map = categoryAthleteCount.get();
			map.putAll(results.stream()
			        // .peek(result -> {
			        // Category cat = (Category) result[0];
			        // int count = ((Long) result[1]).intValue();
			        // logger.debug("cat {} count {}", cat.getCode(), count);
			        // })
			        .collect(Collectors.toMap(result -> ((String) result[0]), result -> ((Long) result[1]).intValue())));
			return null;
		});
	}

	public static Set<Athlete> keepOnlyFinishedCategoryAthletes(Collection<Athlete> athletes) {
		UnfinishedCategories unfinishedCategories = new UnfinishedCategories();
		Set<Athlete> finishedCategoryAthletes = new HashSet<>();
		for (Athlete a : athletes) {
			if (a.getSnatch3AsInteger() == null || a.getSnatch3ActualLift().isBlank()
			        || a.getCleanJerk3AsInteger() == null || a.getCleanJerk3ActualLift().isBlank()) {
				for (Participation p : a.getParticipations()) {
					Category category = p.getCategory();
					unfinishedCategories.add(category);
				}
			}
		}
		// logger.debug("unfinishedCategories1 {}",unfinishedCategories);
		for (Athlete a : athletes) {
			Category athleteCategory = a.getCategory();
			if (athleteCategory != null && !unfinishedCategories.contains(athleteCategory)) {
				finishedCategoryAthletes.add(a);
			}
		}
		return finishedCategoryAthletes;
	}

	/**
	 * Use the athlete bodyweight (or presumed body weight if weigh-in has not taken place) to determine category.
	 * 
	 * @param clearParticipations     if true, clear the partications (normally always done)
	 * @param recomputeParticipations if true, reassign the categories.
	 */
	public static void resetParticipations(boolean clearParticipations, boolean recomputeParticipations) {
		if (recomputeParticipations || clearParticipations) {
			JPAService.runInTransaction(em -> {
				List<Athlete> athletes = AthleteRepository.doFindAll(em);
				for (Athlete a : athletes) {
					// do not clear category, required if no body weight
					// a.setCategory(null);
					a.setEligibleCategories(null);
					em.merge(a);
				}
				em.flush();
				Competition.getCurrent().setRankingsInvalid(true);
				return null;
			});
		}

		if (recomputeParticipations) {
			JPAService.runInTransaction(em -> {
				List<Athlete> athletes = AthleteRepository.doFindAll(em);
				for (Athlete a : athletes) {
					a.computeMainAndEligibleCategories();
					a.getParticipations().stream().forEach(p -> p.setTeamMember(true));
					em.merge(a);
				}

				em.flush();
				Competition.getCurrent().setRankingsInvalid(true);
				return null;
			});
		}
		Championship.recomputeParticipantCounts();
		BestAthleteRankingService.recomputeAll();
	}

	/**
	 * Full registration/create save. Callers retain their registration stale/session checks.
	 * Metadata changes advance their own timestamp; lifting writers must use {@link #saveNoMetadata(Athlete)}.
	 */
	public static Athlete save(Athlete athlete) {
		if (athlete == null) {
			return athlete;
		}
		return save(athlete, false, null);
	}

	/** New registration athlete: a plain merge as before, with the metadata timestamp initialized. */
	public static Athlete create(Athlete athlete) {
		athlete.setMetadataUpdatedAt(SingletonSaves.nextStamp(null));
		return JpaTransactions.inTransaction(em -> em.merge(athlete));
	}

	/**
	 * Preserve the current metadata and its timestamp before saving lifting/adjudication changes.
	 * Live callers hold their platform's FOP monitor from conflict checking through commit.
	 */
	public static Athlete saveNoMetadata(Athlete athleteToSave) {
		return saveNoMetadata(athleteToSave, null);
	}

	/** The clock value and allocation are captured under the platform monitor immediately before the save. */
	public static Athlete saveNoMetadata(Athlete athleteToSave, ClockSnapshot clock) {
		return save(Objects.requireNonNull(athleteToSave), true, clock);
	}

	/**
	 * Changes only the lift votes of the stored athlete, so that a late jury vote cannot overwrite a change made to the
	 * athlete in the meantime. The caller holds the owning FOP monitor.
	 *
	 * @return the new value
	 */
	public static LiftVotes updateLiftVotes(Long athleteId, UnaryOperator<LiftVotes> change) {
		Objects.requireNonNull(athleteId, "Athlete id");
		return JpaTransactions.inTransaction(em -> {
			Athlete stored = requireStored(athleteId, em);
			stored.setLiftVotes(change.apply(LiftVotes.orEmpty(stored.getLiftVotes())));
			return stored.getLiftVotes();
		});
	}

	/** Also used by bulk no-metadata merges inside their existing transaction. */
	public static void copyMetadata(Athlete storedAthlete, Athlete athleteToSave) {
		AthleteMetadata.from(storedAthlete).copyTo(athleteToSave);
		athleteToSave.setExtraJson(storedAthlete.getExtraJson());
		athleteToSave.setMetadataUpdatedAt(storedAthlete.getMetadataUpdatedAt());
	}

	private static Athlete save(Athlete athleteToSave, boolean noMetadata, ClockSnapshot clock) {
		Objects.requireNonNull(athleteToSave.getId(), "Athlete id");
		SaveResult result = JpaTransactions.inTransaction(em -> {
			Athlete storedAthlete = noMetadata ? requireStored(athleteToSave.getId(), em)
			        : getById(athleteToSave.getId(), em);
			AthleteDiff.Snapshot beforeSnapshot = AthleteDiff.snapshot(storedAthlete);
			var before = BestAthleteRankingService.inputs(storedAthlete);
			if (noMetadata) {
				copyMetadata(storedAthlete, athleteToSave);
			} else {
				Long previous = storedAthlete != null ? storedAthlete.getMetadataUpdatedAt() : null;
				boolean changed = storedAthlete == null
				        || !AthleteMetadata.from(storedAthlete).equals(AthleteMetadata.from(athleteToSave));
				athleteToSave.setMetadataUpdatedAt(changed ? Long.valueOf(SingletonSaves.nextStamp(previous)) : previous);
			}
			BestAthleteRankingService.preserveRanks(storedAthlete, athleteToSave);
			Athlete merged = em.merge(athleteToSave);
			return finishSave(em, merged, beforeSnapshot, before);
		});
		AthleteAudit.writeWithClock(result.athlete(), result.changes(), clock);
		return result.athlete();
	}

	/** The caller serializes this timestamp check and commit under the owning FOP monitor. No SQL locks are added. */
	public static MetadataSaveResult saveMetadata(Long athleteId, AthleteMetadata metadata, Long expectedUpdatedAt,
	        AuditOrigin origin) {
		Objects.requireNonNull(athleteId, "Athlete id");
		Objects.requireNonNull(metadata, "Athlete metadata");
		Objects.requireNonNull(origin, "Audit origin");
		if (metadata.individualEligibilityStatus() != null
		        && metadata.eligibleForIndividualRanking() != metadata.individualEligibilityStatus().isInclusion()) {
			throw new IllegalArgumentException("Individual eligibility boolean does not match its status");
		}
		MetadataTransactionResult result = JpaTransactions.inTransaction(em -> {
			Athlete storedAthlete = requireStored(athleteId, em);
			if (!Objects.equals(expectedUpdatedAt, storedAthlete.getMetadataUpdatedAt())) {
				return new MetadataTransactionResult(new MetadataSaveResult(storedAthlete, true), List.of());
			}
			AthleteDiff.Snapshot beforeSnapshot = AthleteDiff.snapshot(storedAthlete);
			var before = BestAthleteRankingService.inputs(storedAthlete);
			metadata.copyTo(storedAthlete);
			storedAthlete.setMetadataUpdatedAt(SingletonSaves.nextStamp(expectedUpdatedAt));
			SaveResult saved = finishSave(em, storedAthlete, beforeSnapshot, before);
			return new MetadataTransactionResult(new MetadataSaveResult(saved.athlete(), false), saved.changes());
		});
		if (result.outcome().saved()) {
			AthleteAudit.write(result.outcome().athlete(), result.changes(), origin);
		}
		return result.outcome();
	}

	private static Athlete requireStored(Long id, EntityManager em) {
		Athlete storedAthlete = getById(id, em);
		if (storedAthlete == null) {
			throw new IllegalStateException("Athlete no longer exists: " + id);
		}
		return storedAthlete;
	}

	private static SaveResult finishSave(EntityManager em, Athlete savedAthlete, AthleteDiff.Snapshot beforeSnapshot,
	        BestAthleteRankingService.Inputs before) {
		Competition.getCurrent().setRankingsInvalid(true);
		var after = BestAthleteRankingService.inputs(savedAthlete);
		Set<BestAthleteRankingService.Scope> scopes = new HashSet<>(after.scopes());
		if (before != null) {
			scopes.addAll(before.scopes());
		}
		em.flush();
		if (!Objects.equals(before, after)) {
			BestAthleteRankingService.recompute(em, scopes);
		}
		return new SaveResult(savedAthlete, AthleteDiff.diff(beforeSnapshot, AthleteDiff.snapshot(savedAthlete)));
	}

	public record MetadataSaveResult(Athlete athlete, boolean stale) {
		public boolean saved() {
			return !this.stale;
		}
	}

	private record MetadataTransactionResult(MetadataSaveResult outcome, List<Change> changes) {
	}

	private record SaveResult(Athlete athlete, List<Change> changes) {
	}

	public static void setAllUnfinishedCategories(UnfinishedCategories allUnfinishedCategories) {
		AthleteRepository.allUnfinishedCategories = allUnfinishedCategories;
	}

	public static UnfinishedCategories unfinishedCategories(List<Athlete> ranked) {
		UnfinishedCategories result = new UnfinishedCategories();
		if (ranked == null || ranked.isEmpty()) {
			return result;
		}
		for (Athlete a : ranked) {
			// logger.debug("unfinishedCategories *** athlete {}",a);
			if (!a.isDone()) {
				// logger.debug("{}", a, a.getCleanJerk3ActualLift());
				for (Participation p : a.getParticipations()) {
					Category category = p.getCategory();
					result.add(category);
				}
			}
		}
		// logger.debug("unfinishedCategories2 {}",result);
		return result;
	}

	private static List<Athlete> doFindAthletesForGlobalRanking(Group g, EntityManager em, boolean onlyWeighedIn) {
		String onlyCategoriesFromCurrentGroup = "";

		// only consider weighed-in athletes from the current session.
		// once we have the categories from that query, we will find other athetes in other sessions, and
		// we will use the onlyWeighedIn flag on that second result.
		if (g != null) {
			String categoriesFromCurrentGroup = "select distinct c2 from Athlete b join b.group g join b.participations p join p.category c2 where g.id = :groupId";
			onlyCategoriesFromCurrentGroup = " join p.category c where exists (" + categoriesFromCurrentGroup
			        + " and c2.code = c.code and b.bodyWeight > 0.01)";

			// // following 4 lines are a trace, disable when confirmed.
			// TypedQuery<Category> q2 = em.createQuery(categoriesFromCurrentGroup, Category.class);
			// q2.setParameter("groupId", g.getId());
			// List<Category> q2Results = q2.getResultList();
			// logger.info("categories for currentGroup {}",q2Results);
		}
		Query q = em.createQuery(
		        "select distinct a, p from Athlete a join fetch a.participations p"
		                + onlyCategoriesFromCurrentGroup);
		if (g != null) {
			q.setParameter("groupId", g.getId());
		}

		List<Athlete> resultList;
		if (onlyWeighedIn) {
			@SuppressWarnings("unchecked")
			List<Athlete> r = (List<Athlete>) q.getResultList().stream().filter(a -> {
				Double bw = ((Athlete) a).getBodyWeight();
				return bw != null && bw >= 0.01;
			}).collect(Collectors.toList());
			resultList = r;
		} else {
			@SuppressWarnings("unchecked")
			List<Athlete> r = q.getResultList();
			resultList = r;
		}
		logger.debug("athletes in categories from group {} {}", g, resultList.size());
		return resultList;
	}

	private static String filteringJoins(Group group, Category category, AgeGroup ageGroup, Championship ageDivision) {
		List<String> fromList = new LinkedList<>();
		if (group != null) {
			fromList.add("join a.group g"); // group is via a relationship, join on id
		}
		if (category != null || ageGroup != null || ageDivision != null) {
			fromList.add("join a.category c"); // group is via a relationship, join on id
		}
		if (fromList.size() == 0) {
			return "";
		} else {
			return String.join(" ", fromList);
		}
	}

	private static String filteringSelection(String lastName, Group group, Category category, AgeGroup ageGroup,
	        Championship ageDivision, Gender gender,
	        Boolean weighedIn, String team) {
		String joins = filteringJoins(group, category, ageGroup, ageDivision);
		String where = filteringWhere(lastName, group, category, ageGroup, ageDivision, gender, weighedIn, team);
		String selection = (joins != null ? " " + joins : "") + (where != null ? " where " + where : "");
		return selection;
	}

	private static String filteringWhere(String lastName, Group group, Category category, AgeGroup ageGroup,
	        Championship ageDivision, Gender gender,
	        Boolean weighedIn, String team) {
		List<String> whereList = new LinkedList<>();
		if (ageGroup != null) {
			whereList.add("c.ageGroup = :ageGroup");
		}
		if (ageDivision != null) {
			whereList.add("c.ageGroup.ageDivision = :division");
		}
		if (group != null) {
			whereList.add("g.id = :groupId"); // group is via a relationship, select the joined id.
		}
		if (category != null) {
			whereList.add("c.id = :categoryId"); // category is via a relationship, select the joined id.
		}
		if (lastName != null && lastName.trim().length() > 0) {
			whereList.add("lower(a.lastName) like :lastName");
		}
		if (gender != null) {
			whereList.add("a.gender = :gender");
		}
		if (weighedIn != null) {
			whereList.add(weighedIn ? "a.bodyWeight > 0.1" : "(a.bodyWeight is null) OR (a.bodyWeight <= 0.1)");
		}
		if (team != null) {
			whereList.add("a.team like :team");
		}
		if (whereList.size() == 0) {
			return null;
		} else {
			String join = String.join(" and ", whereList);
			return join;
		}
	}

	private static void setFilteringParameters(String lastName, Group group, Category category, AgeGroup ageGroup,
	        Championship ageDivision, Gender gender, String team,
	        Query query) {
		if (lastName != null && lastName.trim().length() > 0) {
			// starts with
			query.setParameter("lastName", lastName.toLowerCase() + "%");
		}
		if (group != null) {
			query.setParameter("groupId", group.getId()); // group is via a relationship, we join and select on id.
		}
		if (category != null) {
			query.setParameter("categoryId", category.getId()); // category is via a relationship, we join and select on
			                                                    // id.
		}
		if (ageGroup != null) {
			query.setParameter("ageGroup", ageGroup);
		}
		if (ageDivision != null) {
			query.setParameter("division", ageDivision.getName());
		}
		if (gender != null) {
			query.setParameter("gender", gender);
		}
		if (team != null) {
			query.setParameter("team", team);
		}
	}

	public static void removeBrokenParticipationsAndCategories() {
		JPAService.runInTransaction(em -> {
			TypedQuery<Participation> q = em.createQuery(
			        "select p from Participation p where p.category is null or p.category.ageGroup is null",
			        Participation.class);
			List<Participation> results = q.getResultList();
			logger.info("removeBrokenParticipationsAndCategories found {} athletes with broken participations:\n{}",
				results.size(),
			    results.stream().map(p -> p.getAthlete().getAbbreviatedName()).collect(Collectors.joining(",\n")));
			for (Participation p : results) {
				Athlete a = p.getAthlete();
				a.getParticipations().remove(p);
				em.remove(p);
				em.merge(a);
			}

			// find athletes where a.category is without age group
			TypedQuery<Athlete> q2 = em.createQuery(
			        "select a from Athlete a where a.category is not null and a.category.ageGroup is null",
			        Athlete.class);
			List<Athlete> results2 = q2.getResultList();
			logger.info("removeBrokenParticipationsAndCategories found {} athletes with broken registration categories {}",
			        results2.size(),
			        results2.stream().map(a -> a.getAbbreviatedName()).collect(Collectors.joining(", ")));
			for (Athlete a : results2) {
				a.setCategory(null);
				em.merge(a);
			}

			// remove the broken categories without age group
			TypedQuery<Category> q3 = em.createQuery(
			        "select c from Category c where c.ageGroup is null",
			        Category.class);
			List<Category> results3 = q3.getResultList();
			logger.info("removeBrokenParticipationsAndCategories removed {} stray participation categories {}",
			        results3.size(),
			        results3.stream().map(c -> c.getCode()).collect(Collectors.joining(", ")));
			for (Category c : results3) {
				em.remove(c);
			}
			return null;
		});
	}

}
