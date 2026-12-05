/*******************************************************************************
 * Copyright © 2009-present Jean-François Lamy
 *
 * Licensed under the Non-Profit Open Software License version 3.0  ("NPOSL-3.0")
 * License text at https://opensource.org/licenses/NPOSL-3.0
 *******************************************************************************/
package app.owlcms.data.agegroup;

import java.io.FileNotFoundException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.stream.Collectors;

import javax.persistence.EntityManager;
import javax.persistence.Query;
import javax.persistence.TypedQuery;

import org.slf4j.LoggerFactory;

import app.owlcms.audit.AgeGroupAudit;
import app.owlcms.audit.AthleteAudit;
import app.owlcms.audit.AthleteDiff;
import app.owlcms.audit.AuditOrigin;
import app.owlcms.access.ImportGate;
import app.owlcms.access.ImportLatch;
import app.owlcms.data.athlete.Athlete;
import app.owlcms.data.athlete.AthleteRepository;
import app.owlcms.data.athlete.Gender;
import app.owlcms.data.athleteSort.RankingConfig;
import app.owlcms.data.category.Category;
import app.owlcms.data.category.Participation;
import app.owlcms.data.category.RegistrationPreferenceComparator;
import app.owlcms.data.competition.Competition;
import app.owlcms.data.group.Group;
import app.owlcms.data.jpa.JPAService;
import app.owlcms.data.jpa.JpaTransactions;
import app.owlcms.data.jpa.SingletonSaves;
import app.owlcms.data.jpa.StaleSingletonException;
import app.owlcms.data.jpa.StaleSingletonException.Kind;
import app.owlcms.spreadsheet.PAthlete;
import app.owlcms.utils.LoggerUtils;
import app.owlcms.utils.ResourceWalker;
import ch.qos.logback.classic.Logger;

/**
 * AgeGroupRepository.
 *
 */
public class AgeGroupRepository {

	static Logger logger = (Logger) LoggerFactory.getLogger(AgeGroupRepository.class);

	public static final String DEFAULT_AGE_GROUP_RESOURCE_NAME = "/agegroups/AgeGroups_2026-08.xlsx";

	/**
	 * Save.
	 *
	 * @param AgeGroup the group
	 * @return the group
	 */
	public static AgeGroup add(AgeGroup ageGroup) {
		return add(ageGroup, AuditOrigin.system("agegroup-add"));
	}

	public static AgeGroup add(AgeGroup ageGroup, AuditOrigin origin) {
		List<Map<String, Object>> added = new ArrayList<>();
		// runInTransaction swallows commit errors and returns null, so require an explicit success marker
		Boolean committed = JPAService.runInTransaction(em -> {
			added.clear();
			try {
				if (hasDuplicateCodeGender(ageGroup, em)) {
					logger.error("duplicate age group code+gender: {} {}", ageGroup.getCode(), ageGroup.getGender());
					return Boolean.FALSE;
				}
				ageGroup.stamp(origin, null);
				em.persist(ageGroup);
				em.flush();
				added.add(AgeGroupAudit.snapshot(ageGroup));
			} catch (Exception e) {
				LoggerUtils.logError(logger, e);
			}
			return Boolean.TRUE;
		});
		if (Boolean.TRUE.equals(committed) && !added.isEmpty()) {
			AgeGroupAudit.added(origin, added.get(0));
		}
		return null;
	}

	public static List<String> allActiveChampionshipsNames(boolean activeOnly) {
		List<AgeGroup> ageGroups = JPAService.runInTransaction((em) -> {
			TypedQuery<AgeGroup> q = em.createQuery(
			        "select ag from AgeGroup ag",
			        AgeGroup.class);
			List<AgeGroup> resultSet = q.getResultList();
			return resultSet;
		});
		TreeSet<String> ts = new TreeSet<>();
		for (AgeGroup ag : ageGroups) {
			if (!activeOnly || ag.isActive()) {
				ts.add(ag.computeChampionshipName());
			}
		}
		return new ArrayList<>(ts);
	}

	public static List<String> allChampionshipsForAllAgeGroups() {
		List<AgeGroup> ageGroups = JPAService.runInTransaction((em) -> {
			TypedQuery<AgeGroup> q = em.createQuery(
			        // "select ag from Participation p join p.category c join c.ageGroup ag",
			        "select ag from AgeGroup ag",
			        AgeGroup.class);
			List<AgeGroup> resultSet = q.getResultList();
			return resultSet;
		});
		TreeSet<String> ts = new TreeSet<>();
		for (AgeGroup ag : ageGroups) {
			ts.add(ag.computeChampionshipName() + "¤" + ag.getChampionshipType().name());
		}
		return new ArrayList<>(ts);
	}

	/**
	 * List all participations for the categories present in the age group
	 *
	 * @param agPrefix age range (no gender) ex: JR, SR, YTH, U15, M55
	 * @param g        gender
	 * @return
	 */
	public static List<Participation> allParticipationsForAgeGroup(String agPrefix, Gender g) {
		return JPAService.runInTransaction((em) -> {
			String categoriesFromAgegroup = "(select distinct c2 from Athlete b join b.group g join b.participations p join p.category c2 join c2.ageGroup ag where ag.code = :ageGroupCode and c2.id = c.id)";
			TypedQuery<Participation> q = em.createQuery(
			        "select distinct p from Participation p join p.athlete a join p.category c where a.gender = :gender and exists "
			                + categoriesFromAgegroup,
			        Participation.class);
			q.setParameter("ageGroupCode", agPrefix);
			q.setParameter("gender", g);
			List<Participation> resultSet = q.getResultList();
			return resultSet;
		});
	}
	// allParticipationsForAgeDivision

	public static List<Participation> allParticipationsForAgeGroupAgeDivision(String ageGroupPrefix,
	        Championship championship) {
		return allParticipationsForAgeGroupAgeDivision(ageGroupPrefix, championship, false);
	}

	public static List<Participation> allParticipationsForAgeGroupAgeDivision(String ageGroupPrefix,
	        Championship championship, boolean weighedInOnly) {
		List<Participation> participations = JPAService.runInTransaction(em -> {

			List<String> whereList = new ArrayList<>();
			if (ageGroupPrefix != null && !ageGroupPrefix.isBlank()) {
				whereList.add("ag.code = :ageGroupPrefix");
			}
			if (championship != null) {
				whereList.add("lower(ag.championshipName) = lower(:championshipName)");
			}
			if (weighedInOnly) {
				whereList.add("a.bodyWeight is not null and a.bodyWeight > 0.1");
			}
			String whereClause = "";
			if (whereList.size() > 0) {
				whereClause = " where " + whereList.stream().collect(Collectors.joining(" and "));
			}

			TypedQuery<Participation> q = em.createQuery(
			        "select distinct p from Participation p join fetch p.athlete a left join fetch a.group g join fetch p.category c join fetch c.ageGroup ag "
			                + whereClause,
			        Participation.class);
			if (ageGroupPrefix != null && !ageGroupPrefix.isBlank()) {
				q.setParameter("ageGroupPrefix", ageGroupPrefix);
			}
			if (championship != null) {
				q.setParameter("championshipName", championship.getName());
			}

			List<Participation> resultSet = q.getResultList();
			return resultSet;
		});
		return participations;
	}

	/**
	 * List all participations for the categories present in the age group
	 *
	 * @param agPrefix age range (no gender) ex: JR, SR, YTH, U15, M55
	 * @param g        gender
	 * @return
	 */
	public static List<Athlete> allPAthletesForAgeGroup(String agPrefix) {
		if (agPrefix == null || agPrefix.isBlank()) {
			List<Athlete> athletes = AthleteRepository.findAll();
			return athletes.stream().map(a -> new PAthlete(a.getMainRankings())).collect(Collectors.toList());
		} else {
			List<Participation> parts = JPAService.runInTransaction((em) -> {
				String categoriesFromAgegroup = "(select distinct c2 from Athlete b join b.group g join b.participations p join p.category c2 join c2.ageGroup ag where ag.code = :ageGroupCode and c2.id = c.id)";
				TypedQuery<Participation> q = em.createQuery(
				        "select distinct p from Participation p join fetch p.athlete a left join fetch a.group g join fetch p.category c join fetch c.ageGroup ag where exists "
				                + categoriesFromAgegroup,
				        Participation.class);
				q.setParameter("ageGroupCode", agPrefix);
				List<Participation> resultSet = q.getResultList();
				return resultSet;
			});
			return parts.stream().map(p -> new PAthlete(p)).collect(Collectors.toList());
		}
	}

	/**
	 * List all participations for the categories present in the age group
	 *
	 * @param agPrefix age range (no gender) ex: JR, SR, YTH, U15, M55
	 * @param g        gender
	 * @return
	 */
	public static List<PAthlete> allPAthletesForAgeGroup(String agPrefix, Gender g) {
		List<Participation> parts = JPAService.runInTransaction((em) -> {
			String categoriesFromAgegroup = "(select distinct c2 from Athlete b join b.group g join b.participations p join p.category c2 join c2.ageGroup ag where ag.code = :ageGroupCode and c2.id = c.id)";
			TypedQuery<Participation> q = em.createQuery(
			        "select distinct p from Participation p join fetch p.athlete a left join fetch a.group g join fetch p.category c join fetch c.ageGroup ag where a.gender = :gender and exists "
			                + categoriesFromAgegroup,
			        Participation.class);
			q.setParameter("ageGroupCode", agPrefix);
			q.setParameter("gender", g);
			List<Participation> resultSet = q.getResultList();
			return resultSet;
		});
		return parts.stream().map(p -> new PAthlete(p)).collect(Collectors.toList());
	}

	public static List<Athlete> allPAthletesForAgeGroupAgeDivision(String ageGroupPrefix, Championship championship) {
		// if (championship == null) {
		// return AthleteRepository.findAll().stream().map(a -> new PAthlete(a)).collect(Collectors.toList());
		// }
		List<Participation> participations = allParticipationsForAgeGroupAgeDivision(ageGroupPrefix, championship);
		List<Athlete> collect = participations.stream().map(p -> new PAthlete(p)).collect(Collectors.toList());
		return collect;
	}

	/**
	 * List all participations for the categories present in the age group
	 *
	 * @param agPrefix age range (no gender) ex: JR, SR, YTH, U15, M55
	 * @param g        gender
	 * @return
	 */
	public static List<PAthlete> allPAthletesForGroup(Group gr) {
		List<Participation> parts = JPAService.runInTransaction((em) -> {
			TypedQuery<Participation> q = em.createQuery(
			        "select distinct p from Participation p join p.athlete a where a.group = :competitionGroup",
			        Participation.class);
			q.setParameter("competitionGroup", gr);
			List<Participation> resultSet = q.getResultList();
			return resultSet;
		});
		return parts.stream().map(p -> new PAthlete(p)).collect(Collectors.toList());
	}

	public static List<Athlete> allWeighedInPAthletesForAgeGroupAgeDivision(String ageGroupPrefix,
	        Championship ageDivision) {
		List<Participation> participations = allParticipationsForAgeGroupAgeDivision(ageGroupPrefix, ageDivision, true);
		List<Athlete> collect = participations.stream().map(p -> new PAthlete(p))
		        .filter(a -> a.getBodyWeight() != null && a.getBodyWeight() > 0.1).collect(Collectors.toList());
		return collect;
	}

	/**
	 * Delete.
	 *
	 * @param AgeGroup the group
	 */

	public static void delete(AgeGroup ageGroup) {
		if (ageGroup.getId() == null) {
			return;
		}
		JPAService.runInTransaction(em -> {
			try {
				AgeGroup mAgeGroup = em.contains(ageGroup) ? ageGroup : em.merge(ageGroup);
				delete(em, mAgeGroup);
			} catch (Exception e) {
				// must not commit: a partial cascade leaves categories detached from their age group
				LoggerUtils.logError(logger, e);
				throw new RuntimeException(e);
			}
			return null;
		});
		// a failed cascade leaves categories with a null age group; they become invisible to every
		// runtime query (which all inner-join to ageGroup) but their participations still export.
		AthleteRepository.removeBrokenParticipationsAndCategories();
	}

	static void delete(EntityManager em, AgeGroup ageGroup) {
		for (Category category : new ArrayList<>(ageGroup.getCategories())) {
			Category managedCategory = em.contains(category) ? category : em.merge(category);
			promoteRemainingRegistrationCategory(em, ageGroup, managedCategory);
			cascadeCategoryRemoval(em, ageGroup, managedCategory);
		}
		em.remove(ageGroup);
		em.flush();
	}

	@SuppressWarnings("unchecked")
	public static AgeGroup doFindByName(String name, EntityManager em) {
		TypedQuery<AgeGroup> query = em.createQuery("select u from AgeGroup u where u.code=:name", AgeGroup.class);
		query.setParameter("name", name);
		AgeGroup ag = query.getResultList().stream().findFirst().orElse(null);
		fixAg(ag);
		return ag;
	}

	public static List<String> findActiveAndUsedAgeGroupNames(Championship championship) {
		return JPAService.runInTransaction((em) -> {
			if (championship == null) {
				TypedQuery<String> q = em.createQuery(
				        "select distinct ag.code from Participation p join p.category c join c.ageGroup ag",
				        String.class);
				List<String> resultSet = q.getResultList();
				return resultSet;
			} else {
				TypedQuery<String> q = em.createQuery(
				        "select distinct ag.code from Participation p join p.category c join c.ageGroup ag where lower(ag.championshipName) = lower(:championshipName)",
				        String.class);
				q.setParameter("championshipName", championship.getName());
				List<String> resultSet = q.getResultList();
				return resultSet;
			}
		});
	}

	// /**
	// * @return active categories
	// */
	// private static List<AgeGroup> findActive() {
	// List<AgeGroup> findFiltered = findFiltered((String) null, (Gender) null, (Championship) null, (Integer) null,
	// true, -1, -1);
	// return findFiltered.stream().map(ag -> fixAg(ag)).collect(Collectors.toList());
	// }

	/**
	 * Fetch all age groups present in the current group
	 *
	 * @param g
	 * @return
	 */
	public static List<String> findAgeGroupPrefixes(Group g) {
		List<AgeGroup> l = findAgeGroups(g);
		LinkedHashSet<String> lhss = new LinkedHashSet<>();
		for (AgeGroup ag : l) {
			lhss.add(ag.getCode());
		}
		return new ArrayList<>(lhss);
	}

	/**
	 * Fetch all age groups present in the current group
	 *
	 * @param g
	 * @return
	 */
	public static List<AgeGroup> findAgeGroups(Group g) {
		if (g == null) {
			return JPAService.runInTransaction((em) -> {
				TypedQuery<AgeGroup> q = em.createQuery(
				        "select distinct ag from Athlete a join a.group g join a.participations p join p.category c join c.ageGroup ag order by ag.minAge, ag.maxAge",
				        AgeGroup.class);
				return q.getResultList();
			});
		} else {
			return JPAService.runInTransaction((em) -> {
				TypedQuery<AgeGroup> q = em.createQuery(
				        "select distinct ag from Athlete a join a.group g join a.participations p join p.category c join c.ageGroup ag where g.id = :groupId order by ag.maxAge, ag.minAge",
				        AgeGroup.class);
				q.setParameter("groupId", g.getId());
				return q.getResultList();
			});
		}
	}

	/**
	 * Find all.
	 *
	 * @return the list
	 */
	public static List<AgeGroup> findAll() {
		return JPAService.runInTransaction(em -> doFindAll(em));
	}

	public static AgeGroup findByName(String name) {
		return JPAService.runInTransaction(em -> {
			return doFindByName(name, em);
		});
	}

	public static List<AgeGroup> findFiltered(String name, Gender gender, Championship championship, Integer age,
	        boolean active, int offset, int limit) {

		List<AgeGroup> findFiltered = JPAService.runInTransaction(em -> {
			String qlString = "select ag from AgeGroup ag"
			        + filteringSelection(name, gender, championship, age, active)
			        + " order by ag.ageDivision, ag.gender, ag.minAge, ag.maxAge";
			logger.debug("query = {}", qlString);

			Query query = em.createQuery(qlString);
			setFilteringParameters(name, gender, championship, age, active, query);
			if (offset >= 0) {
				query.setFirstResult(offset);
			}
			if (limit > 0) {
				query.setMaxResults(limit);
			}
			@SuppressWarnings("unchecked")
			List<AgeGroup> resultList = query.getResultList();
			return resultList;
		});
		findFiltered.sort((ag1, ag2) -> {
			//int compare = 0;
			//*** this is missing an assignment to compare; current behavior might rely on this bug, so we comment out for now
			// ObjectUtils.compare(ag1.getAgeDivision(), ag2.getAgeDivision());
			// if (compare != 0) {
			// 	return -compare; // most generic first
			// }
			return ag1.compareTo(ag2);
		});
		return findFiltered;
	}

	/**
	 * Gets group by id
	 *
	 * @param id the id
	 * @param em entity manager
	 * @return the group, null if not found
	 */
	@SuppressWarnings("unchecked")
	public static AgeGroup getById(Long id, EntityManager em) {
		Query query = em.createQuery("select u from CompetitionAgeGroup u where u.id=:id");
		query.setParameter("id", id);
		return (AgeGroup) query.getResultList().stream().findFirst().orElse(null);
	}

	public static void insertAgeGroups(EntityManager em, EnumSet<ChampionshipType> forcedInsertion) {
		insertAgeGroups(em, forcedInsertion, AuditOrigin.system("definitions-load"));
	}

	public static void insertAgeGroups(EntityManager em, EnumSet<ChampionshipType> forcedInsertion,
	        AuditOrigin origin) {
		try {
			String localizedName = ResourceWalker.getLocalizedResourceName(DEFAULT_AGE_GROUP_RESOURCE_NAME);
			AgeGroupDefinitionReader.doInsertAgeGroups(forcedInsertion, localizedName, origin);
			RankingConfig.updateMustCompute();
		} catch (FileNotFoundException e1) {
			// ignore
		}
	}

	public static void insertAgeGroups(EntityManager em, EnumSet<ChampionshipType> forcedInsertion, String resourceName) {
		insertAgeGroups(em, forcedInsertion, resourceName, AuditOrigin.system("definitions-load"));
	}

	public static void insertAgeGroups(EntityManager em, EnumSet<ChampionshipType> forcedInsertion, String resourceName,
	        AuditOrigin origin) {
		try {
			String localizedName = ResourceWalker.getLocalizedResourceName(resourceName);
			AgeGroupDefinitionReader.doInsertAgeGroups(forcedInsertion, localizedName, origin);
			RankingConfig.updateMustCompute();
		} catch (FileNotFoundException e1) {
			throw new RuntimeException(e1);
		}
	}

	public static void reloadDefinitions(InputStream inputStream) {
		reloadDefinitions(inputStream, AuditOrigin.system("definitions-load"));
	}

	public static void reloadDefinitions(InputStream inputStream, AuditOrigin origin) {
		reload(origin, null, () -> {
			cleanUpExisting();
			AgeGroupDefinitionReader.doInsertAgeGroups(inputStream, origin);
		});
	}

	public static void reloadDefinitions(InputStream inputStream, Consumer<String> errorCollector) {
		reloadDefinitions(inputStream, errorCollector, AuditOrigin.system("definitions-load"), null);
	}

	/** @param source the uploaded file name, for the audit log */
	public static void reloadDefinitions(InputStream inputStream, Consumer<String> errorCollector,
	        AuditOrigin origin, String source) {
		reload(origin, source, () -> {
			cleanUpExisting();
			try {
				AgeGroupDefinitionReader.setErrorCollector(errorCollector);
				AgeGroupDefinitionReader.doInsertAgeGroups(inputStream, origin);
			} finally {
				AgeGroupDefinitionReader.setErrorCollector(null);
			}
		});
	}

	public static void reloadDefinitions(String localizedFileName) {
		reloadDefinitions(localizedFileName, AuditOrigin.system("definitions-load"));
	}

	public static void reloadDefinitions(String localizedFileName, AuditOrigin origin) {
		reload(origin, localizedFileName, () -> {
			cleanUpExisting();
			AgeGroupDefinitionReader.doInsertAgeGroups(null, "/agegroups/" + localizedFileName, origin);
		});
	}

	/** Replaces every age group, reassigns every athlete, and audits the athletes whose categories changed. */
	private static void reload(AuditOrigin origin, String source, Runnable replaceDefinitions) {
		Map<Long, AthleteDiff.Snapshot> before = JpaTransactions.inTransaction(em -> AgeGroupDefinitionService
		        .athletesBefore(em, em.createQuery("select a.id from Athlete a", Long.class).getResultList()));
		ImportLatch.requireNoActiveSession(ImportGate.Kind.AGE_GROUPS, origin);
		replaceDefinitions.run();
		AthleteRepository.resetParticipations(false, true);
		List<AthleteAudit.Changed> changed = JpaTransactions
		        .inTransaction(em -> AgeGroupDefinitionService.athletesChanged(em, before));
		Long ageGroups = JpaTransactions.inTransaction(
		        em -> em.createQuery("select count(ag) from AgeGroup ag", Long.class).getSingleResult());
		AgeGroupAudit.definitionsLoaded(origin, source, ageGroups, changed);
		RankingConfig.updateMustCompute();
	}

	/** A detached copy of the stored row for an editor: fresh from the database, categories initialized. */
	public static AgeGroup loadForEdit(Long id) {
		return JpaTransactions.inTransaction(em -> {
			AgeGroup row = SingletonSaves.findFresh(em, AgeGroup.class, id);
			if (row != null) {
				// touching the lazy collection loads it before the EntityManager closes
				row.getAllCategories();
			}
			return row;
		});
	}

	/**
	 * Read-only preflight: refuses a missing row or a draft older than the stored row. Reserves nothing; the check
	 * inside {@link #write} remains authoritative.
	 *
	 * @throws StaleSingletonException when the row is gone or was saved since the draft was loaded
	 */
	public static void assertCurrent(Long id, Long draftStamp) {
		JpaTransactions.inTransaction(em -> {
			AgeGroup row = SingletonSaves.findFresh(em, AgeGroup.class, id);
			checkCurrent(row, draftStamp);
			return null;
		});
	}

	/**
	 * Runs the work on the stored row, unless it was saved after the draft was loaded, then stamps the row. The
	 * callback and its helpers must use the supplied EntityManager and must not open another transaction. A row
	 * removed by the callback is not stamped.
	 *
	 * @throws StaleSingletonException when the row is gone or was saved since the draft was loaded; nothing is written
	 */
	public static <T> T write(Long id, Long draftStamp, AuditOrigin origin,
	        BiFunction<EntityManager, AgeGroup, T> work) {
		synchronized (SingletonSaves.LOCK) {
			return JpaTransactions.inTransaction(em -> {
				AgeGroup row = SingletonSaves.findFresh(em, AgeGroup.class, id);
				checkCurrent(row, draftStamp);
				T result = work.apply(em, row);
				if (em.contains(row)) {
					row.stamp(origin, row.getLastSavedAt());
				}
				return result;
			});
		}
	}

	private static void checkCurrent(AgeGroup row, Long draftStamp) {
		// a missing row must not fall back to an insert
		if (row == null || !Objects.equals(row.getLastSavedAt(), draftStamp)) {
			throw new StaleSingletonException(Kind.AGE_GROUP, row != null ? row.getLastSavedBy() : null);
		}
	}

	static boolean hasDuplicateCodeGender(AgeGroup ageGroup, EntityManager em) {
		if (ageGroup == null || em == null) {
			return false;
		}
		String code = ageGroup.getCode();
		Gender gender = ageGroup.getGender();
		if (code == null || code.isBlank() || gender == null) {
			return false;
		}
		Long currentId = ageGroup.getId();
		if (currentId == null) {
			currentId = -1L;
		}
		TypedQuery<Long> q = em.createQuery(
		        "select count(ag) from AgeGroup ag where lower(ag.code) = :code and ag.gender = :gender and ag.id <> :id",
		        Long.class);
		q.setParameter("code", code.trim().toLowerCase());
		q.setParameter("gender", gender);
		q.setParameter("id", currentId);
		Long count = q.getSingleResult();
		return count != null && count > 0;
	}

	static void cascadeCategoryRemoval(EntityManager em, AgeGroup mAgeGroup, Category nc) {
		// so far we have not categories removed from the age group, time to do so
		logger.debug("removing category {} from age group", nc.getId());
		removeParticipations(em, nc);
		mAgeGroup.removeCategory(nc);
		em.remove(nc);
		em.flush();
	}

	private static void removeParticipations(EntityManager em, Category nc) {
		TypedQuery<Participation> q = em.createQuery(
		        "select p from Participation p where p.category = :category", Participation.class);
		q.setParameter("category", nc);
		for (Participation p : q.getResultList()) {
			// Athlete.participations is EAGER with cascade ALL: an athlete already in the persistence
			// context would re-insert the row and defeat orphanRemoval on Category.participations.
			Athlete a = p.getAthlete();
			if (a != null) {
				a.getParticipations().remove(p);
			}
			// the category-side collection also cascades; a removed entity left in it fails the flush
			nc.getParticipations().remove(p);
			em.remove(p);
		}
		em.flush();
	}

	/**
	 * Athletes registered in a category of an age group being deleted get, as registration category, the most
	 * specific of their remaining eligible categories (same rule as registration); none if nothing remains.
	 */
	@SuppressWarnings("unchecked")
	private static void promoteRemainingRegistrationCategory(EntityManager em, AgeGroup deleted, Category removed) {
		Set<Long> deletedIds = deleted.getAllCategories().stream().map(Category::getId).collect(Collectors.toSet());
		Query query = em.createQuery("select a from Athlete a where a.category = :category");
		query.setParameter("category", removed);
		for (Athlete a : (List<Athlete>) query.getResultList()) {
			Athlete na = em.contains(a) ? a : em.merge(a);
			Category replacement = remainingRegistrationCategory(na, deletedIds);
			logger.debug("athlete {} registration category {} -> {}", na, removed.getId(), replacement);
			// setCategory, not computeCategory: keep the presumed body weight used to reassign later
			na.setCategory(replacement);
			na.computeMainRankings();
		}
	}

	/**
	 * The most specific active category the athlete is eligible for, ignoring the categories being deleted.
	 *
	 * @return null if no eligible category remains
	 */
	private static Category remainingRegistrationCategory(Athlete athlete, Set<Long> deletedCategoryIds) {
		return athlete.getParticipations().stream()
		        .map(Participation::getCategory)
		        .filter(c -> c != null && !deletedCategoryIds.contains(c.getId()) && Boolean.TRUE.equals(c.isActive()))
		        .sorted(Category.specificityComparator.thenComparing(new RegistrationPreferenceComparator()))
		        .findFirst()
		        .orElse(null);
	}

	@SuppressWarnings("unused")
	private static void cleanUpExisting() {
		JPAService.runInTransaction(em -> {
			List<Athlete> athletes = AthleteRepository.doFindAll(em);
			for (Athlete a : athletes) {
				a.computeCategory(null);
				a.setEligibleCategories(null);
				em.merge(a);
			}
			em.flush();
			Competition.getCurrent().setRankingsInvalid(true);
			return null;
		});
		JPAService.runInTransaction(em -> {
			try {
				Query upd = em.createQuery("delete from Category");
				upd.executeUpdate();
				upd = em.createQuery("delete from AgeGroup");
				upd.executeUpdate();
			} catch (Exception e) {
				LoggerUtils.logError(logger, e);
			}
			return null;
		});
	}

	@SuppressWarnings("unchecked")
	private static List<AgeGroup> doFindAll(EntityManager em) {
		return em.createQuery("select c from AgeGroup c order by c.ageDivision,c.minAge,c.maxAge").getResultList();
	}

	private static String filteringSelection(String name, Gender gender, Championship championship, Integer age,
	        Boolean active) {
		String joins = null;
		String where = filteringWhere(name, championship, age, gender, active);
		String selection = (joins != null ? " " + joins : "") + (where != null ? " where " + where : "");
		return selection;
	}

	private static String filteringWhere(String name, Championship championship, Integer age, Gender gender,
	        Boolean active) {
		List<String> whereList = new LinkedList<>();
		if (championship != null) {
			whereList.add("LOWER(TRIM(ag.championshipName)) = :canonicalChampionshipName");
		}
		if (name != null && name.trim().length() > 0) {
			whereList.add("lower(ag.code) like :code");
		}
		if (active != null && active) {
			whereList.add("ag.active = :active");
		}
		if (gender != null) {
			whereList.add("ag.gender = :gender");
		}

		if (age != null) {
			whereList.add("(ag.minAge <= :age) and (ag.maxAge >= :age)");
		}
		if (whereList.size() == 0) {
			return null;
		} else {
			return String.join(" and ", whereList);
		}
	}

	private static AgeGroup fixAg(AgeGroup ag) {
		if (ag.getChampionshipType().isMasters()) {
			ag.setAlreadyGendered(true);
		}
		if (ag.getCode().startsWith("!")) {
			ag.setCode(ag.getCode().substring(1));
			ag.setAlreadyGendered(true);
		}
		return ag;
	}

	private static void setFilteringParameters(String name, Gender gender, Championship championship, Integer age,
	        Boolean active, Query query) {
		if (name != null && name.trim().length() > 0) {
			// starts with
			query.setParameter("code", "%" + name.toLowerCase() + "%");
		}
		if (active != null && active) {
			query.setParameter("active", active);
		}
		if (age != null) {
			query.setParameter("age", age);
		}
		if (championship != null) {
			// Canonicalize for parameter as well
			String canonical = app.owlcms.data.agegroup.Championship.canonicalizeChampionshipName(championship.getName());
			query.setParameter("canonicalChampionshipName", canonical != null ? canonical.trim().toLowerCase() : null);
		}
		if (gender != null) {
			query.setParameter("gender", gender);
		}
	}

	/**
	 * Validate that all categories attached to age groups have consistent genders, codes and names.
	 * 
	 * Ensures:
	 * 1. Each category's gender matches its parent age group's gender
	 * 2. Each category's code complies with the naming rules:
	 *    - If age group has a name: code = AGEGROUP_CODE + "_" + GENDER + WEIGHT_LIMIT
	 *    - If age group has no name: code = GENDER + WEIGHT_LIMIT
	 * 3. Each category has a proper name/code (not blank)
	 * 
	 * Fixes are applied in order: gender first, then code (based on corrected gender)
	 * This is called at startup to detect and log any data inconsistencies.
	 */
	public static void validateCategoriesConsistency() {
		JPAService.runInTransaction(em -> {
			List<AgeGroup> ageGroups = doFindAll(em);
			boolean hasErrors = false;
			
			for (AgeGroup ageGroup : ageGroups) {
				List<Category> categories = ageGroup.getCategories();
				Gender ageGroupGender = ageGroup.getGender();
				String ageGroupCode = ageGroup.getCode();
				String ageGroupName = ageGroup.getName();
				
				for (Category category : categories) {
					// Check 1: Category gender must match age group gender
					// FIX GENDER FIRST
					Gender categoryGender = category.getGender();
					if (categoryGender == null) {
						logger.debug("Category {} (id={}) has null gender but is attached to age group {} with gender {}",
							category.getCode(), category.getId(), 
							ageGroup.getCode(), ageGroupGender);
						hasErrors = true;
						// Fix: Set category gender to match age group
						category.setGender(ageGroupGender);
						categoryGender = ageGroupGender;
						em.merge(category);
					} else if (!categoryGender.equals(ageGroupGender)) {
						logger.debug("Category (id={}) has gender {} but is attached to age group {} with gender {}",
							category.getId(), categoryGender,
							ageGroup.getCode(), ageGroupGender);
						hasErrors = true;
						// Fix: Correct the category gender
						category.setGender(ageGroupGender);
						categoryGender = ageGroupGender;
						em.merge(category);
					}
					
					// Check 2: Category code must comply with naming rules
					// USE THE CORRECTED GENDER FOR CODE COMPUTATION
					String expectedCode = computeExpectedCategoryCode(ageGroupCode, ageGroupName, categoryGender, category);
					String actualCode = category.getCode();
					
					if (actualCode == null || actualCode.isBlank()) {
						logger.debug("Category (id={}) attached to age group {} has blank code. Expected: {}",
							category.getId(), ageGroup.getCode(), expectedCode);
						hasErrors = true;
						// Fix: Set the computed code
						category.setCode(expectedCode);
						em.merge(category);
					} else if (!actualCode.equals(expectedCode)) {
						logger.debug("Category code mismatch. Age group: {} ({}), Category id: {}, Actual code: {}, Expected code: {}",
							ageGroup.getCode(), ageGroupName, category.getId(), actualCode, expectedCode);
						hasErrors = true;
						// Fix: Correct the category code
						category.setCode(expectedCode);
						em.merge(category);
					}
				}
			}
			
			if (hasErrors) {
				em.flush();
				logger.info("Fixed category consistency issues");
			} else {
				logger.debug("All categories are consistent with their age groups");
			}
			
			return null;
		});
	}

	/**
	 * Compute the expected category code based on age group and category properties.
	 * 
	 * Rules:
	 * - If age group has a name: AGEGROUP_CODE + "_" + GENDER + WEIGHT_LIMIT
	 * - If age group has no name: GENDER + WEIGHT_LIMIT
	 */
	private static String computeExpectedCategoryCode(String ageGroupCode, String ageGroupName, Gender gender, Category category) {
		String genderStr = gender != null ? gender.toString() : "?";
		String weightLimit = getWeightLimitString(category);
		
		if (ageGroupName == null || ageGroupName.isBlank()) {
			// No age group name: just GENDER + WEIGHT_LIMIT
			return genderStr + weightLimit;
		} else {
			// Has age group name: AGEGROUP_CODE + "_" + GENDER + WEIGHT_LIMIT
			return ageGroupCode + "_" + genderStr + weightLimit;
		}
	}

	/**
	 * Extract the weight limit string from a category.
	 * Rules:
	 * - If weight > 130: "999" (super heavyweight)
	 * - Otherwise: rounded maximum weight as string
	 * - If not saved or has decimals: "temp_MIN_MAX"
	 */
	private static String getWeightLimitString(Category category) {
		Long categoryId = category.getId();
		Double maxWeight = category.getMaximumWeight();
		Double minWeight = category.getMinimumWeight();
		
		if (categoryId == null || maxWeight == null || maxWeight - Math.round(maxWeight) > 0.1) {
			return "temp_" + minWeight + "_" + maxWeight;
		}
		if (maxWeight > 130) {
			return "999";
		} else {
			return String.valueOf((int) (Math.round(maxWeight)));
		}
	}
}
