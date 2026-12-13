/*******************************************************************************
 * Copyright © 2009-present Jean-François Lamy
 *
 * Licensed under the Non-Profit Open Software License version 3.0  ("NPOSL-3.0")
 * License text at https://opensource.org/licenses/NPOSL-3.0
 *******************************************************************************/
package app.owlcms.data.agegroup;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;

import javax.persistence.EntityManager;
import javax.persistence.TypedQuery;

import org.slf4j.LoggerFactory;

import app.owlcms.audit.AgeGroupAudit;
import app.owlcms.audit.AuditOrigin;
import app.owlcms.data.athleteSort.BestAthleteRankingService;
import app.owlcms.data.athleteSort.Ranking;
import app.owlcms.data.competition.Competition;
import app.owlcms.data.config.Config;
import app.owlcms.data.config.FeatureSwitch;
import app.owlcms.data.jpa.JPAService;
import app.owlcms.data.jpa.JpaTransactions;
import app.owlcms.data.jpa.SingletonSaves;
import app.owlcms.utils.LoggerUtils;
import ch.qos.logback.classic.Logger;

/**
 * Repository for persisted Championship entities.
 */
public class ChampionshipRepository {

	private static final Logger logger = (Logger) LoggerFactory.getLogger(ChampionshipRepository.class);

	/**
	 * Guards against re-entrant reconciliation: Competition.getCurrent() and
	 * Championship.findAll() can lazily trigger bootstrapFromAgeGroups() while a
	 * reconcile is already running, which would create a duplicate template.
	 */
	private static final ThreadLocal<Boolean> RECONCILING = ThreadLocal.withInitial(() -> Boolean.FALSE);

	/**
	 * Find all real stored championships, excluding the competition template.
	 */
	public static List<Championship> findAll() {
		return JPAService.runInTransaction(em -> {
			List<Championship> championships = em.createQuery(
			        "select c from Championship c where c.competitionTemplate = false order by c.id", Championship.class)
			        .getResultList();
			Championship.assignMissingOrder(championships);
			return championships;
		});
	}

	/**
	 * Find all stored championships, including the competition template.
	 */
	public static List<Championship> findAllIncludingTemplate() {
		return JPAService.runInTransaction(em -> {
			List<Championship> championships = em.createQuery("select c from Championship c order by c.id", Championship.class)
			        .getResultList();
			Championship.assignMissingOrder(championships);
			return championships;
		});
	}

	public static List<Object[]> findActiveChampionshipAthleteIds() {
		return JPAService.runInTransaction(em -> em.createQuery(
		        "select ag.championshipName, ag.code, p.athlete.id "
		                + "from Participation p join p.category c join c.ageGroup ag where ag.active = true",
		        Object[].class).getResultList());
	}

	/**
	 * Find a championship by its canonical name (exact match).
	 */
	public static Championship findByName(String name) {
		if (name == null) {
			return null;
		}
		String canonical = Championship.canonicalizeChampionshipName(name);
		return JPAService.runInTransaction(em -> {
			TypedQuery<Championship> q = em.createQuery(
			        "select c from Championship c where c.name = :name", Championship.class);
			q.setParameter("name", canonical);
			List<Championship> results = q.getResultList();
			return results.isEmpty() ? null : results.get(0);
		});
	}

	/**
	 * Save (create or update) a championship.
	 */
	public static Championship save(Championship c) {
		return JPAService.runInTransaction(em -> {
			Championship previous = c.getId() != null ? em.find(Championship.class, c.getId()) : null;
			Ranking previousBest = previous != null ? previous.getBestAthleteScoringSystem() : null;
			if (!c.isCompetitionTemplate() && c.getOrder() == null) {
				int nextOrder = em.createQuery(
				        "select c from Championship c where c.competitionTemplate = false", Championship.class)
				        .getResultList().stream()
				        .map(Championship::getOrder)
				        .filter(Objects::nonNull)
				        .mapToInt(Integer::intValue)
				        .max()
				        .orElse(-1) + 1;
				c.setOrder(nextOrder);
			}
			Championship saved = em.merge(c);
			normalizeDefaultTypes(em);
			normalizeCompetitionDefaultFlags(em);
			if (previousBest != saved.getBestAthleteScoringSystem()) {
				em.flush();
				BestAthleteRankingService.recomputeAll(em);
			}
			return saved;
		});
	}

	public static void updateDisplayOrder(List<String> championshipNames) {
		JPAService.runInTransaction(em -> {
			List<Championship> championships = em.createQuery(
			        "select c from Championship c where c.competitionTemplate = false order by c.id", Championship.class)
			        .getResultList();
			int order = 0;
			for (String championshipName : championshipNames) {
				Championship championship = findChampionship(championshipName, championships);
				if (championship != null) {
					championship.setOrder(order++);
					championships.remove(championship);
				}
			}
			championships.sort(Championship::compareTo);
			for (Championship championship : championships) {
				championship.setOrder(order++);
			}
			return null;
		});
		Championship.reset();
	}

	public static Championship ensureCompetitionTemplate() {
		Championship template = JPAService.runInTransaction(em -> ensureCompetitionTemplate(em));
		Championship.reset();
		return template;
	}

	public static Championship findCompetitionTemplate() {
		return JPAService.runInTransaction(em -> findCompetitionTemplate(em));
	}

	public static Championship findCompetitionTemplate(EntityManager em) {
		TypedQuery<Championship> query = em.createQuery(
		        "select c from Championship c where c.competitionTemplate = true order by c.id", Championship.class);
		return query.getResultList().stream().findFirst().orElse(null);
	}

	public static Championship ensureCompetitionTemplate(EntityManager em) {
		TypedQuery<Championship> query = em.createQuery(
		        "select c from Championship c where c.competitionTemplate = true order by c.id", Championship.class);
		List<Championship> templates = query.getResultList();
		if (!templates.isEmpty()) {
			Championship template = templates.get(0);
			template.setCompetitionTemplate(true);
			for (int i = 1; i < templates.size(); i++) {
				Championship duplicate = templates.get(i);
				duplicate.setCompetitionTemplate(false);
				em.merge(duplicate);
				logger.warn("Removed duplicate competition template marker from championship '{}'", duplicate.getName());
			}
			Championship merged = em.merge(template);
			migrateCompetitionIfNeeded(em, merged);
			return merged;
		}

		// Template creation is the only place that needs the legacy competition-level
		// defaults. Read the competition row directly from this EntityManager:
		// Competition.getCurrent() must NOT be used here because its first-load
		// initialization (ranking config) walks age groups and lazily re-enters
		// Championship bootstrap, which would create the template a second time.
		Competition competition = em
		        .createQuery("select c from Competition c", Competition.class)
		        .getResultList().stream().findFirst().orElse(null);
		Championship template = new Championship(Championship.COMPETITION_TEMPLATE_NAME, ChampionshipType.U);
		template.populateCompetitionTemplateDefaults(competition);
		applyLegacyTemplateTeamSizeDefaults(em, template);
		em.persist(template);
		migrateCompetitionIfNeeded(em, template);
		logger.info("Created competition championship template: name='{}'", template.getName());
		return template;
	}

	/**
	 * One-time migration of legacy Competition-level championship defaults into the template.
	 * The template (default championship) must already be populated. Validates the values via
	 * {@link Competition#migrateToChampionship(Championship)}; on success the Competition flips
	 * its {@code migrated} flag and wipes the legacy columns, after which the template is the
	 * single source of truth. Idempotent: skips once the Competition is already migrated.
	 */
	private static void migrateCompetitionIfNeeded(EntityManager em, Championship template) {
		if (template == null) {
			return;
		}
		Competition competition = em
		        .createQuery("select c from Competition c", Competition.class)
		        .getResultList().stream().findFirst().orElse(null);
		if (competition == null || competition.isMigrated()) {
			return;
		}
		if (competition.migrateToChampionship(template)) {
			// a Competition form opened before the migration must not write the legacy values back
			competition.stamp(AuditOrigin.system("championship migration"), competition.getLastSavedAt());
			em.merge(competition);
			Competition.syncCurrentAfterMigration(competition);
			logger.info("Migrated legacy Competition championship defaults into template '{}'", template.getName());
		}
	}

	private static void applyLegacyTemplateTeamSizeDefaults(EntityManager em, Championship template) {
		Integer inferredTeamSize = inferLegacyTemplateTeamSize(em, template.getMaxTeamSize());
		if (inferredTeamSize == null) {
			return;
		}
		template.setMaxTeamSize(inferredTeamSize);
		template.setMensBestN(capTemplateBestN(template.getMensBestN(), inferredTeamSize));
		template.setWomensBestN(capTemplateBestN(template.getWomensBestN(), inferredTeamSize));
	}

	private static Integer inferLegacyTemplateTeamSize(EntityManager em, Integer templateMaxTeamSize) {
		if (templateMaxTeamSize == null || templateMaxTeamSize != 8) {
			return null;
		}
		TypedQuery<Championship> query = em.createQuery(
		        "select c from Championship c where c.competitionTemplate = false order by c.id", Championship.class);
		List<Integer> candidateCaps = new ArrayList<>();
		for (Championship championship : query.getResultList()) {
			addLegacyTeamSizeCandidate(candidateCaps, championship.getMaxTeamSize(), templateMaxTeamSize);
			addLegacyTeamSizeCandidate(candidateCaps, championship.getMensBestN(), templateMaxTeamSize);
			addLegacyTeamSizeCandidate(candidateCaps, championship.getWomensBestN(), templateMaxTeamSize);
			addLegacyTeamSizeCandidate(candidateCaps, championship.getMixedBestN(), templateMaxTeamSize);
		}
		return candidateCaps.stream().min(Integer::compareTo).orElse(null);
	}

	private static void addLegacyTeamSizeCandidate(List<Integer> candidateCaps, Integer value, Integer templateMaxTeamSize) {
		if (value != null && value > 0 && value < templateMaxTeamSize) {
			candidateCaps.add(value);
		}
	}

	private static Integer capTemplateBestN(Integer bestN, Integer teamSize) {
		return bestN != null && bestN > teamSize ? teamSize : bestN;
	}

	public static void updateCompetitionTemplate(Consumer<Championship> updater) {
		if (updater == null) {
			return;
		}
		Boolean updated = JPAService.runInTransaction(em -> {
			Championship template = findCompetitionTemplate(em);
			if (template != null) {
				updater.accept(template);
				em.merge(template);
				normalizeCompetitionDefaultFlags(em);
				return Boolean.TRUE;
			}
			return Boolean.FALSE;
		});
		if (Boolean.TRUE.equals(updated)) {
			Championship.reset();
		}
	}

	public static Championship rename(Championship championship, String newName) {
		return rename(championship, newName, AuditOrigin.system("championship-rename"));
	}

	/**
	 * Renames a championship and every associated age group under the shared save lock. The renamed age groups are
	 * writers of age-group rows: each is stamped, so open age-group drafts of them become stale.
	 */
	public static Championship rename(Championship championship, String newName, AuditOrigin origin) {
		if (championship == null || newName == null) {
			return championship;
		}
		String canonicalNewName = Championship.canonicalizeChampionshipName(newName.trim());
		String[] oldNameHolder = new String[1];
		boolean[] changed = new boolean[1];
		List<String> renamedAgeGroups = new ArrayList<>();
		Championship renamed;
		synchronized (SingletonSaves.LOCK) {
			renamed = JpaTransactions.inTransaction(em -> {
				changed[0] = false;
				renamedAgeGroups.clear();
				Championship managed = championship.getId() != null ? em.find(Championship.class, championship.getId()) : championship;
				if (managed == null) {
					return null;
				}
				String oldName = managed.getName();
				if (oldName != null && oldName.equals(canonicalNewName)) {
					return managed;
				}
				TypedQuery<Championship> duplicateQuery = em.createQuery(
				        "select c from Championship c where lower(trim(c.name)) = :name", Championship.class);
				duplicateQuery.setParameter("name", canonicalNewName.trim().toLowerCase());
				for (Championship duplicate : duplicateQuery.getResultList()) {
					if (!duplicate.getId().equals(managed.getId())) {
						logger.warn("Rejected championship rename from '{}' to '{}': duplicate championship '{}' already exists",
						        oldName, canonicalNewName, duplicate.getName());
						throw new IllegalArgumentException("Championship " + canonicalNewName + " already exists");
					}
				}

				TypedQuery<AgeGroup> query = em.createQuery(
				        "select ag from AgeGroup ag where lower(trim(ag.championshipName)) = :championshipName",
				        AgeGroup.class);
				query.setParameter("championshipName", oldName != null ? oldName.trim().toLowerCase() : null);
				for (AgeGroup ageGroup : query.getResultList()) {
					ageGroup.setChampionshipName(canonicalNewName);
					ageGroup.stamp(origin, ageGroup.getLastSavedAt());
					renamedAgeGroups.add(ageGroup.getCode() + "/" + ageGroup.getGender());
				}

				managed.setName(canonicalNewName);
				oldNameHolder[0] = oldName;
				changed[0] = true;
				return em.merge(managed);
			});
		}
		if (changed[0]) {
			AgeGroupAudit.championshipRenamed(origin, oldNameHolder[0], canonicalNewName, renamedAgeGroups);
		}
		return renamed;
	}

	public static Championship resetToCompetitionDefaults(Championship championship) {
		if (championship == null || championship.isCompetitionTemplate()) {
			return championship;
		}
		Championship saved = JPAService.runInTransaction(em -> {
			Championship managed = championship.getId() != null
			        ? em.find(Championship.class, championship.getId())
			        : em.merge(championship);
			if (managed == null) {
				return null;
			}
			Championship template = ensureCompetitionTemplate(em);
			managed.copyCompetitionSettingsFrom(template);
			managed.setUseCompetitionDefaults(true);
			Championship merged = em.merge(managed);
			normalizeCompetitionDefaultFlags(em);
			em.flush();
			BestAthleteRankingService.recomputeAll(em);
			return merged;
		});
		Championship.reset();
		return saved;
	}

	/**
	 * Delete a championship.
	 */
	public static void delete(Championship c) {
		JPAService.runInTransaction(em -> {
			Championship managed = em.find(Championship.class, c.getId());
			if (managed != null) {
				em.remove(managed);
			}
			return null;
		});
	}

	/**
	 * Delete a championship and its associated age groups in one transaction.
	 */
	public static void deleteWithAssociatedAgeGroups(Championship championship, List<AgeGroup> associatedAgeGroups) {
		JPAService.runInTransaction(em -> {
			for (AgeGroup ageGroup : associatedAgeGroups) {
				if (ageGroup.getId() == null) {
					continue;
				}
				AgeGroup managedAgeGroup = em.find(AgeGroup.class, ageGroup.getId());
				if (managedAgeGroup != null) {
					AgeGroupRepository.delete(em, managedAgeGroup);
				}
			}
			Championship managedChampionship = em.find(Championship.class, championship.getId());
			if (managedChampionship != null) {
				em.remove(managedChampionship);
			}
			return null;
		});
	}

	/**
	 * Bootstrap stored championships from persisted age groups when the Championship
	 * table is empty. Called once on first startup after upgrade.
	 */
	public static void bootstrapFromAgeGroups() {
		long count = JPAService.runInTransaction(em -> {
			return (Long) em.createQuery("select count(c) from Championship c").getSingleResult();
		});
		if (count > 0) {
			reconcileFromAgeGroups();
			logger.debug("Championship table already has {} rows, reconciled from age groups", count);
			return;
		}
		logger.info("Creating championships for legacy age groups");
		reconcileFromAgeGroups();
	}

	/**
	 * Reconcile stored championships with the current state of persisted age groups.
	 * Legacy age groups use the competition template unless an explicit championship
	 * row already exists.
	 */
	public static void reconcileFromAgeGroups() {
		reconcileFromAgeGroups(null);
	}

	public static void reconcileImportedAgeGroups() {
		reconcileFromAgeGroups(TeamPointsPolicy.ALL_THREE);
	}

	private static void reconcileFromAgeGroups(TeamPointsPolicy importedThreeMedalDefault) {
		if (Boolean.TRUE.equals(RECONCILING.get())) {
			// Re-entrant call: Competition.getCurrent() or Championship.findAll() invoked
			// from within an ongoing reconcile triggered the lazy bootstrap again.
			logger.debug("reconcileFromAgeGroups reentrant call skipped {}", LoggerUtils.whereFrom());
			return;
		}
		RECONCILING.set(Boolean.TRUE);
		try {
			JPAService.runInTransaction(em -> {
			Championship template = ensureCompetitionTemplate(em);
			template.initializeTeamPointsPolicy(importedThreeMedalDefault != null
			        ? importedThreeMedalDefault : legacyTeamPointsPolicy(em));
			TypedQuery<AgeGroup> q = em.createQuery("select ag from AgeGroup ag", AgeGroup.class);
			List<AgeGroup> ageGroups = q.getResultList();
			normalizeAgeGroupChampionshipNames(em, ageGroups);
			TypedQuery<Championship> cq = em.createQuery(
			        "select c from Championship c where c.competitionTemplate = false order by c.id", Championship.class);
			List<Championship> championships = cq.getResultList();
			materializeRequiredChampionships(em, ageGroups, championships);
			for (AgeGroup ag : ageGroups) {
				String champName = ag.getChampionshipName();
				if (champName == null || champName.isBlank()) {
					throw new IllegalStateException("AgeGroup " + ag.getCode() + " is missing championshipName");
				}
				String canonical = Championship.canonicalizeChampionshipName(champName);
				ChampionshipType agType = ag.getConfiguredChampionshipType();
				TypedQuery<Championship> findQ = em.createQuery(
				        "select c from Championship c where lower(c.name) = :name and c.competitionTemplate = false", Championship.class);
				findQ.setParameter("name", canonical.toLowerCase());
				List<Championship> existing = findQ.getResultList();
				if (!existing.isEmpty()) {
					Championship c = existing.get(0);
					ChampionshipType type = canonicalizeType(canonical, agType);
					if (c.getType() != type) {
						logger.info("Updated championship type: name='{}', {} -> {}", canonical, c.getType(), type);
						c.setType(type);
					}
					if (c.getScoringSystem() == null) {
						c.populateScoringDefaults();
					}
					em.merge(c);
				}
			}

				em.flush();
				normalizeDefaultTypes(em);
				normalizeCompetitionDefaultFlags(em);
				return null;
			});
		} finally {
			RECONCILING.remove();
		}
		Championship.reset();
	}

	public static Championship materializeForAgeGroup(AgeGroup ageGroup) {
		if (ageGroup == null) {
			return null;
		}
		Championship championship = JPAService.runInTransaction(em -> materializeForAgeGroupIn(em, ageGroup));
		Championship.reset();
		return championship;
	}

	/**
	 * Same as {@link #materializeForAgeGroup(AgeGroup)} but inside the caller's transaction, with no cache reset.
	 * The caller resets the championship cache after its own commit.
	 */
	static Championship materializeForAgeGroupIn(EntityManager em, AgeGroup ageGroup) {
		if (ageGroup == null) {
			return null;
		}
		TypedQuery<AgeGroup> aq = em.createQuery("select ag from AgeGroup ag order by ag.id", AgeGroup.class);
		List<AgeGroup> ageGroups = aq.getResultList();
		TypedQuery<Championship> cq = em.createQuery(
		        "select c from Championship c where c.competitionTemplate = false order by c.id", Championship.class);
		List<Championship> championships = cq.getResultList();
		Championship template = ensureCompetitionTemplate(em);
		return materializeChampionship(em, template, effectiveChampionshipName(ageGroup),
		        ageGroup.getConfiguredChampionshipType(), ageGroups, championships);
	}

	public static void materializeIfRequired(AgeGroup ageGroup) {
		if (requiresMaterializedChampionship(ageGroup)) {
			materializeForAgeGroup(ageGroup);
		}
	}

	/**
	 * Single canonical entry point for creating a new championship row.
	 * Both the manual "Add championship" action and the auto-materialization
	 * triggered by saving an AgeGroup go through this method, so the resulting
	 * row always inherits the competition template (and any per-age-group
	 * scoring overrides) the same way.
	 */
	public static Championship createChampionship(String championshipName, ChampionshipType type) {
		if (championshipName == null || championshipName.isBlank()) {
			return null;
		}
		String canonical = Championship.canonicalizeChampionshipName(championshipName);
		Championship created = JPAService.runInTransaction(em -> {
			TypedQuery<AgeGroup> aq = em.createQuery("select ag from AgeGroup ag order by ag.id", AgeGroup.class);
			List<AgeGroup> ageGroups = aq.getResultList();
			TypedQuery<Championship> cq = em.createQuery(
			        "select c from Championship c where c.competitionTemplate = false order by c.id", Championship.class);
			List<Championship> championships = cq.getResultList();
			Championship template = ensureCompetitionTemplate(em);
			Championship result = materializeChampionship(em, template, canonical, type, ageGroups, championships);
			normalizeDefaultTypes(em);
			normalizeCompetitionDefaultFlags(em);
			return result;
		});
		Championship.reset();
		return created;
	}

	public static void normalizeDefaultTypes() {
		Boolean changed = JPAService.runInTransaction(em -> normalizeDefaultTypes(em));
		if (Boolean.TRUE.equals(changed)) {
			Championship.reset();
		}
	}

	public static void normalizeCompetitionDefaultFlags() {
		Boolean changed = JPAService.runInTransaction(em -> normalizeCompetitionDefaultFlags(em));
		if (Boolean.TRUE.equals(changed)) {
			Championship.reset();
		}
	}

	static boolean normalizeCompetitionDefaultFlags(EntityManager em) {
		Championship template = findCompetitionTemplate(em);
		boolean changed = template == null;
		template = ensureCompetitionTemplate(em);
		Competition competition = em.createQuery("select c from Competition c", Competition.class)
		        .getResultList().stream().findFirst().orElse(null);
		changed |= template.initializeQualificationTotalPolicies(true,
		        competition == null || !competition.isEffectiveImwa());
		changed |= template.initializeTeamPointsPolicy(legacyTeamPointsPolicy(em));
		changed |= template.normalizeInheritedScoringFields(null);
		TypedQuery<Championship> query = em.createQuery(
		        "select c from Championship c where c.competitionTemplate = false order by c.id", Championship.class);
		for (Championship championship : query.getResultList()) {
			changed |= championship.initializeQualificationTotalPolicies(
			        template.getConfiguredQualifyingTotalRequiredForMedals(),
			        template.getConfiguredQualifyingTotalRequiredForRanking());
			changed |= championship.initializeTeamPointsPolicy(template.getTeamPointsPolicy());
			changed |= championship.normalizeInheritedScoringFields(template);
			championship.computeCompetitionDefaultDifferences(template, true);
		}
		if (changed) {
			em.flush();
		}
		return changed;
	}

	private static TeamPointsPolicy legacyTeamPointsPolicy(EntityManager em) {
		Config config = em.createQuery("select c from Config c", Config.class)
		        .getResultList().stream().findFirst().orElse(null);
		return config != null && FeatureSwitch.TEAM_POINTS_TOTAL_ONLY.isEffective(config)
		        ? TeamPointsPolicy.TOTAL_ONLY : TeamPointsPolicy.ALL_THREE;
	}

	static boolean normalizeDefaultTypes(EntityManager em) {
		boolean changed = false;

		// One-shot migration of any legacy IWF rows (championships + age groups).
		// IWF is no longer used as a championship type; treat as U. Bulk JPQL runs
		// before loading entities so the persistence context stays in sync.
		changed |= migrateLegacyIwfRows(em);

		TypedQuery<Championship> championshipQuery = em.createQuery(
		        "select c from Championship c where c.competitionTemplate = false order by c.id", Championship.class);
		List<Championship> championships = championshipQuery.getResultList();
		TypedQuery<AgeGroup> ageGroupQuery = em.createQuery("select ag from AgeGroup ag order by ag.id", AgeGroup.class);
		List<AgeGroup> ageGroups = ageGroupQuery.getResultList();
		changed |= normalizeAgeGroupChampionshipNames(em, ageGroups);
		changed |= materializeRequiredChampionships(em, ageGroups, championships);

		String defaultChampionshipName = findDefaultChampionshipName(ageGroups, championships);

		for (Championship championship : championships) {
			if (championship.getType() != ChampionshipType.DEFAULT) {
				continue;
			}
			String canonical = Championship.canonicalizeChampionshipName(championship.getName());
			if (defaultChampionshipName != null && !defaultChampionshipName.equalsIgnoreCase(canonical)) {
				logger.info("Reverted extra DEFAULT championship '{}' to U; DEFAULT already belongs to '{}'",
				        championship.getName(), defaultChampionshipName);
				championship.setType(ChampionshipType.U);
				em.merge(championship);
				changed = true;
			}
		}

		for (AgeGroup ageGroup : ageGroups) {
			if (ageGroup.getConfiguredChampionshipType() != ChampionshipType.DEFAULT) {
				continue;
			}
			String canonical = Championship.canonicalizeChampionshipName(ageGroup.computeChampionshipName());
			if (defaultChampionshipName != null && !defaultChampionshipName.equalsIgnoreCase(canonical)) {
				logger.info("Reverted extra DEFAULT age group '{}' championship '{}' to U; DEFAULT already belongs to '{}'",
				        ageGroup.getCode(), canonical, defaultChampionshipName);
				ageGroup.setChampionshipType(ChampionshipType.U);
				if (ageGroup.getAgeDivision() == null || ageGroup.getAgeDivision().isBlank()
				        || ageGroup.getAgeDivision().equalsIgnoreCase(ChampionshipType.DEFAULT.name())) {
					ageGroup.setAgeDivision(ChampionshipType.U.name());
				}
				em.merge(ageGroup);
				changed = true;
			}
		}

		if (changed) {
			em.flush();
		}
		return changed;
	}

	private static boolean materializeRequiredChampionships(EntityManager em, List<AgeGroup> ageGroups,
	        List<Championship> championships) {
		boolean changed = false;
		Championship template = ensureCompetitionTemplate(em);
		for (AgeGroup ageGroup : ageGroups) {
			if (!requiresMaterializedChampionship(ageGroup)) {
				continue;
			}
			String championshipName = effectiveChampionshipName(ageGroup);
			Championship existing = findChampionship(championshipName, championships);
			boolean usedDefaults = existing != null && !existing.computeDifferentFromCompetitionDefaults(template);
			Championship championship = materializeChampionship(em, template, championshipName,
			        ageGroup.getConfiguredChampionshipType(), ageGroups, championships);
			changed |= championship != null && (existing == null || usedDefaults);
		}
		return changed;
	}

	private static Championship materializeChampionship(EntityManager em, Championship template, String championshipName,
	        ChampionshipType type, List<AgeGroup> ageGroups, List<Championship> championships) {
		if (championshipName == null || championshipName.isBlank()) {
			return null;
		}
		Championship championship = findChampionship(championshipName, championships);
		if (championship == null) {
			championship = new Championship(championshipName, canonicalizeType(championshipName, type));
			championship.copyCompetitionSettingsFrom(template);
			applyAgeGroupScoringOverrides(championship, championshipName, ageGroups);
			em.persist(championship);
			championships.add(championship);
			Championship.assignMissingOrder(championships);
			logger.info("Materialized championship '{}' from age groups", championshipName);
		} else {
			ChampionshipType canonicalType = canonicalizeType(championshipName, type);
			if (championship.getType() != canonicalType) {
				championship.setType(canonicalType);
			}
			if (!championship.computeDifferentFromCompetitionDefaults(template)) {
				championship.copyCompetitionSettingsFrom(template);
				applyAgeGroupScoringOverrides(championship, championshipName, ageGroups);
			}
			em.merge(championship);
		}
		return championship;
	}

	private static Championship findChampionship(String championshipName, List<Championship> championships) {
		for (Championship championship : championships) {
			String name = Championship.canonicalizeChampionshipName(championship.getName());
			if (name != null && name.equalsIgnoreCase(championshipName)) {
				return championship;
			}
		}
		return null;
	}

	private static boolean requiresMaterializedChampionship(AgeGroup ageGroup) {
		String championshipName = effectiveChampionshipName(ageGroup);
		return championshipName != null && !championshipName.isBlank()
		        && !championshipName.equalsIgnoreCase(Championship.COMPETITION_TEMPLATE_NAME);
	}

	private static String effectiveChampionshipName(AgeGroup ageGroup) {
		String name = ageGroup.getChampionshipName();
		if (name == null || name.isBlank() || name.trim().equalsIgnoreCase(Championship.COMPETITION_TEMPLATE_NAME)) {
			name = ageGroup.getCode();
		}
		return Championship.canonicalizeChampionshipName(name != null ? name.trim() : null);
	}

	private static void applyAgeGroupScoringOverrides(Championship championship, String championshipName,
	        List<AgeGroup> ageGroups) {
		for (AgeGroup ageGroup : ageGroups) {
			String effectiveName = effectiveChampionshipName(ageGroup);
			if (effectiveName == null || !effectiveName.equalsIgnoreCase(championshipName)) {
				continue;
			}
			if (ageGroup.getScoringSystem() != null) {
				championship.setScoringSystem(ageGroup.getScoringSystem());
			} else if (ageGroup.getConfiguredChampionshipType() != ChampionshipType.U) {
				championship.setScoringSystem(ageGroup.getComputedScoringSystem());
			}
			if (ageGroup.getBestAthleteScoringSystem() != null) {
				championship.setBestAthleteScoringSystem(ageGroup.getBestAthleteScoringSystem());
			}
		}
	}

	private static boolean normalizeAgeGroupChampionshipNames(EntityManager em, List<AgeGroup> ageGroups) {
		boolean changed = false;
		for (AgeGroup ageGroup : ageGroups) {
			String name = ageGroup.getChampionshipName();
			if (name != null && !name.isBlank() && !name.trim().equalsIgnoreCase(Championship.COMPETITION_TEMPLATE_NAME)) {
				continue;
			}
			String code = ageGroup.getCode();
			if (code == null || code.isBlank()) {
				continue;
			}
			ageGroup.setChampionshipName(Championship.canonicalizeChampionshipName(code.trim()));
			em.merge(ageGroup);
			changed = true;
		}
		return changed;
	}

	/**
	 * Bulk-migrate any legacy IWF rows (Championship.type, AgeGroup.championshipType,
	 * AgeGroup.ageDivision) to U. Idempotent: a no-op when no IWF rows remain.
	 */
	private static boolean migrateLegacyIwfRows(EntityManager em) {
		int championships = em.createQuery(
		        "update Championship c set c.type = :u where c.type = :iwf")
		        .setParameter("u", ChampionshipType.U)
		        .setParameter("iwf", ChampionshipType.IWF)
		        .executeUpdate();
		int ageGroupTypes = em.createQuery(
		        "update AgeGroup ag set ag.championshipType = :u where ag.championshipType = :iwf")
		        .setParameter("u", ChampionshipType.U)
		        .setParameter("iwf", ChampionshipType.IWF)
		        .executeUpdate();
		int ageDivisions = em.createQuery(
		        "update AgeGroup ag set ag.ageDivision = :u where lower(ag.ageDivision) = :iwf")
		        .setParameter("u", ChampionshipType.U.name())
		        .setParameter("iwf", ChampionshipType.IWF.name().toLowerCase())
		        .executeUpdate();
		if (championships > 0 || ageGroupTypes > 0 || ageDivisions > 0) {
			logger.info("Migrated legacy IWF rows: championships={}, ageGroupTypes={}, ageDivisions={}",
			        championships, ageGroupTypes, ageDivisions);
			return true;
		}
		return false;
	}

	private static String findDefaultChampionshipName(List<AgeGroup> ageGroups, List<Championship> championships) {
		for (AgeGroup ageGroup : ageGroups) {
			String canonical = Championship.canonicalizeChampionshipName(ageGroup.computeChampionshipName());
			if (ageGroup.getConfiguredChampionshipType() == ChampionshipType.DEFAULT
			        || isStoredDefaultChampionship(canonical, championships)) {
				return canonical;
			}
		}
		for (Championship championship : championships) {
			if (championship.getType() == ChampionshipType.DEFAULT) {
				return Championship.canonicalizeChampionshipName(championship.getName());
			}
		}
		return null;
	}

	private static boolean isStoredDefaultChampionship(String canonicalName, List<Championship> championships) {
		for (Championship championship : championships) {
			String championshipName = Championship.canonicalizeChampionshipName(championship.getName());
			if (championship.getType() == ChampionshipType.DEFAULT
			        && championshipName != null
			        && championshipName.equalsIgnoreCase(canonicalName)) {
				return true;
			}
		}
		return false;
	}

	/**
	 * Same canonical type logic as Championship.canonicalizeChampionshipType.
	 */
	private static ChampionshipType canonicalizeType(String name, ChampionshipType type) {
		if (name != null && name.equals("Masters")) {
			return ChampionshipType.MASTERS;
		}
		return type != null ? type : ChampionshipType.U;
	}
}
