/*******************************************************************************
 * Copyright (rec) 2009-2023 Jean-François Lamy
 *
 * Licensed under the Non-Profit Open Software License version 3.0  ("NPOSL-3.0")
 * License text at https://opensource.org/licenses/NPOSL-3.0
 *******************************************************************************/
package app.owlcms.data.records;

import java.io.IOException;
import java.io.InputStream;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import javax.persistence.EntityManager;
import javax.persistence.Query;

import org.apache.commons.lang3.ObjectUtils;
import org.slf4j.LoggerFactory;

import app.owlcms.audit.AuditOrigin;
import app.owlcms.audit.RecordAudit;
import app.owlcms.data.athlete.Athlete;
import app.owlcms.data.athlete.AthleteRepository;
import app.owlcms.data.athlete.Gender;
import app.owlcms.data.athlete.LiftTimeEstimator.Estimate;
import app.owlcms.data.athlete.MissingLiftTimes;
import app.owlcms.data.athlete.MissingLiftTimes.OpenSessionException;
import app.owlcms.data.athleteSort.Ranking;
import app.owlcms.data.category.Category;
import app.owlcms.data.competition.Competition;
import app.owlcms.data.jpa.JPAService;
import app.owlcms.utils.LoggerUtils;
import app.owlcms.utils.ResourceWalker;
import ch.qos.logback.classic.Logger;

/**
 * RecordRepository.
 *
 */
public class RecordRepository {

	static Logger logger = (Logger) LoggerFactory.getLogger(RecordRepository.class);
	private static final int ID_UPDATE_BATCH_SIZE = 200;

	public record PersonalBestsLoadResult(int athletes, int created, int removed) {
	}

	/**
	 * @param estimates lift times that were missing and had to be estimated
	 * @param conflicts lifts whose order is uncertain because a time was estimated
	 */
	public record RecomputeResult(List<Estimate> estimates, List<OrderConflict> conflicts) {
	}

	/**
	 * A record improvement by another athlete whose time falls inside the window where an estimated lift took place.
	 * The two lifts may have happened in either order; the record goes to the athlete who completed the lift first
	 * (TCRR section 8), so this needs a manual check.
	 *
	 * @param estimate    the estimated lift
	 * @param other       the athlete who improved the record
	 * @param otherLiftNo 1..6
	 * @param otherTime   the time of the other lift
	 * @param records     the records involved
	 */
	public record OrderConflict(Estimate estimate, Athlete other, int otherLiftNo, LocalDateTime otherTime,
	        List<RecordEvent> records) {
	}

	private record LiftKey(Long athleteId, int liftNo) {
	}

	private record Improvement(RecordEvent previous, RecordEvent record, ActualLiftInfo lift) {
	}

	/**
	 * @param origin who asked for the load, for the audit of estimated lift times
	 * @throws OpenSessionException if a result without a lift time is in an open session; nothing is changed
	 */
	public static PersonalBestsLoadResult loadPersonalBests(AuditOrigin origin) {
		MissingLiftTimes.repair(origin);
		List<Athlete> athletes = AthleteRepository.findAll();
		PersonalBestsLoadResult result = JPAService.runInTransaction(em -> {
			Query delete = em.createQuery(
			        "DELETE FROM RecordEvent rec WHERE rec.recordFederation = :federation "
			        + "AND (rec.groupNameString IS NULL OR TRIM(BOTH ' ' FROM rec.groupNameString) = '')");
			delete.setParameter("federation", PersonalRecords.FEDERATION);
			int removed = delete.executeUpdate();

			int created = 0;
			for (Athlete athlete : athletes) {
				Integer snatch = effectivePersonalBest(
				        athlete.getPersonalBestSnatch(),
				        athlete.getBestSnatch());
				Integer cleanJerk = effectivePersonalBest(
				        athlete.getPersonalBestCleanJerk(),
				        athlete.getBestCleanJerk());
				Integer total = effectivePersonalBest(
				        athlete.getPersonalBestTotal(),
				        athlete.getTotal());
				if (snatch != null && snatch > 0) {
					em.persist(PersonalRecords.newBaseline(athlete, Ranking.SNATCH, snatch));
					created++;
				}
				if (cleanJerk != null && cleanJerk > 0) {
					em.persist(PersonalRecords.newBaseline(athlete, Ranking.CLEANJERK, cleanJerk));
					created++;
				}
				if (total != null && total > 0) {
					em.persist(PersonalRecords.newBaseline(athlete, Ranking.TOTAL, total));
					created++;
				}
			}
			return new PersonalBestsLoadResult(athletes.size(), created, removed);
		});
		recomputePersonalRecords(origin);
		return result;
	}

	public static Integer effectivePersonalBest(Integer registrationBest, Integer achievedBest) {
		if (registrationBest == null || registrationBest <= 0) {
			return achievedBest != null && achievedBest > 0 ? achievedBest : null;
		}
		if (achievedBest == null || achievedBest <= 0) {
			return registrationBest;
		}
		return Math.max(registrationBest, achievedBest);
	}

	public static List<RecordEvent> findPersonalRecords(String identity) {
		if (identity == null || identity.isBlank()) {
			return List.of();
		}
		return JPAService.runInTransaction(em -> {
			Query query = em.createQuery(
			        "SELECT rec FROM RecordEvent rec "
			        + "WHERE rec.recordName IN (:identity, :legacyIdentity) "
			        + "AND (rec.recordFederation = :personal OR rec.recordFederation LIKE 'Personal:%') "
			        + "AND (rec.active IS NULL OR rec.active = true)");
			query.setParameter("identity", identity);
			query.setParameter("legacyIdentity", identity.startsWith("GEN_")
			        ? "GEN:" + identity.substring("GEN_".length())
			        : identity);
			query.setParameter("personal", PersonalRecords.FEDERATION);
			@SuppressWarnings("unchecked")
			List<RecordEvent> records = query.getResultList();
			return records;
		});
	}

	public static void clearByExample(RecordEvent re) {
		JPAService.runInTransaction(em -> {
			Query q = em.createQuery("DELETE FROM RecordEvent a WHERE "
			        + "a.recordFederation = :rf "
			        + "AND a.recordName = :rn "
			        + "AND a.ageGrp = :ag ");
			q.setParameter("rf", re.getRecordFederation());
			q.setParameter("rn", re.getRecordName());
			q.setParameter("ag", re.getAgeGrp());
			q.executeUpdate();
			return null;
		});
	}

	/**
	 * @throws IOException
	 */
	public static void clearLoadedRecords() throws IOException {
		JPAService.runInTransaction(em -> {
			try {
				// do not delete records set in the current competition.
				int deletedCount = em.createQuery("DELETE FROM RecordEvent rec WHERE rec.groupNameString IS NULL")
				        .executeUpdate();
				if (deletedCount > 0) {
					logger.info("deleted {} record entries", deletedCount);
				}
			} catch (Exception e) {
				LoggerUtils.logError(logger, e);
			}
			return null;
		});
	}

	/**
	 * @throws IOException
	 */
	public static void clearNewRecords() throws IOException {
		JPAService.runInTransaction(em -> {
			try {
				// do not delete records set in the current competition.
				int deletedCount = em.createQuery("DELETE FROM RecordEvent rec WHERE rec.groupNameString IS NOT NULL AND TRIM(BOTH ' ' FROM rec.groupNameString) <> ''")
				        .executeUpdate();
				if (deletedCount >= 0) {
					logger.info("deleted {} provisional record entries", deletedCount);
				}
			} catch (Exception e) {
				LoggerUtils.logError(logger, e);
			}
			return null;
		});
	}

	/**
	 * Accept provisional records only for rows matching the specified filters.
	 * 
	 * @param federation           Federation filter
	 * @param recordName           Record name filter
	 * @param ageGroup             Age group filter
	 * @param gender               Gender filter
	 * @param nameFilter           Name filter
	 * @param provisionalFilter    Provisional filter
	 * @param currentHistoryFilter Current/History filter
	 * @throws IOException
	 */
	public static void acceptProvisionalRecordsWithFilters(
	        String federation,
	        String recordName,
	        String ageGroup,
	        Gender gender,
	        String nameFilter,
	        String provisionalFilter,
	        String currentHistoryFilter) throws IOException {

		JPAService.runInTransaction(em -> {
			try {
				// Accept provisional rows by clearing the session/group marker.
				StringBuilder queryBuilder = new StringBuilder("UPDATE RecordEvent rec SET rec.groupNameString = NULL WHERE rec.groupNameString IS NOT NULL");
				List<String> parameters = new ArrayList<>();

				// Federation filter
				if (federation != null && !federation.isEmpty()) {
					queryBuilder.append(" AND rec.recordFederation = :federation");
					parameters.add("federation");
				}

				// Record name filter
				if (recordName != null && !recordName.isEmpty()) {
					queryBuilder.append(" AND rec.recordName = :recordName");
					parameters.add("recordName");
				}

				// Age group filter
				if (ageGroup != null && !ageGroup.isEmpty()) {
					queryBuilder.append(" AND rec.ageGrp = :ageGroup");
					parameters.add("ageGroup");
				}

				// Gender filter
				if (gender != null) {
					queryBuilder.append(" AND rec.gender = :gender");
					parameters.add("gender");
				}

				// Name filter (search in both record name and athlete name)
				if (nameFilter != null && !nameFilter.trim().isEmpty()) {
					queryBuilder.append(" AND (LOWER(rec.recordName) LIKE :nameFilter OR LOWER(rec.athleteName) LIKE :nameFilter)");
					parameters.add("nameFilter");
				}

				// Status filter - only provisional rows can be accepted here.
				if (provisionalFilter != null && !"ALL".equals(provisionalFilter)) {
					if ("PROVISIONAL".equals(provisionalFilter)) {
						// Already included in base WHERE clause
					} else if ("OFFICIAL".equals(provisionalFilter)) {
						// Do not modify official rows in the acceptance action.
						queryBuilder.append(" AND 1=0");
					}
				}

				Query query = em.createQuery(queryBuilder.toString());

				// Set parameters
				if (parameters.contains("federation")) {
					query.setParameter("federation", federation);
				}
				if (parameters.contains("recordName")) {
					query.setParameter("recordName", recordName);
				}
				if (parameters.contains("ageGroup")) {
					query.setParameter("ageGroup", ageGroup);
				}
				if (parameters.contains("gender")) {
					query.setParameter("gender", gender);
				}
				if (parameters.contains("nameFilter")) {
					query.setParameter("nameFilter", "%" + nameFilter.toLowerCase() + "%");
				}

				int updatedCount = query.executeUpdate();
				if (updatedCount >= 0) {
					logger.info("accepted {} provisional record entries", updatedCount);
				}
			} catch (Exception e) {
				LoggerUtils.logError(logger, e);
			}
			return null;
		});
	}

	/**
	 * Keep only the latest official record within the filtered subset, deleting older official history.
	 * 
	 * @param federation        Federation filter
	 * @param recordName        Record name filter
	 * @param ageGroup          Age group filter
	 * @param gender            Gender filter
	 * @param nameFilter        Name filter
	 * @throws IOException
	 */
	public static void keepLatestOfficialRecordsWithFilters(
	        String federation,
	        String recordName,
	        String ageGroup,
	        Gender gender,
	        String nameFilter) throws IOException {

		JPAService.runInTransaction(em -> {
			try {
				// This cleanup only applies to official history.
				StringBuilder queryBuilder = new StringBuilder("SELECT rec FROM RecordEvent rec WHERE (rec.groupNameString IS NULL OR rec.groupNameString = '')");
				List<String> parameters = new ArrayList<>();

				// Federation filter
				if (federation != null && !federation.isEmpty()) {
					queryBuilder.append(" AND rec.recordFederation = :federation");
					parameters.add("federation");
				}

				// Record name filter
				if (recordName != null && !recordName.isEmpty()) {
					queryBuilder.append(" AND rec.recordName = :recordName");
					parameters.add("recordName");
				}

				// Age group filter
				if (ageGroup != null && !ageGroup.isEmpty()) {
					queryBuilder.append(" AND rec.ageGrp = :ageGroup");
					parameters.add("ageGroup");
				}

				// Gender filter
				if (gender != null) {
					queryBuilder.append(" AND rec.gender = :gender");
					parameters.add("gender");
				}

				// Name filter (search in both record name and athlete name)
				if (nameFilter != null && !nameFilter.trim().isEmpty()) {
					queryBuilder.append(" AND (LOWER(rec.recordName) LIKE :nameFilter OR LOWER(rec.athleteName) LIKE :nameFilter)");
					parameters.add("nameFilter");
				}

				Query query = em.createQuery(queryBuilder.toString());

				// Set parameters
				if (parameters.contains("federation")) {
					query.setParameter("federation", federation);
				}
				if (parameters.contains("recordName")) {
					query.setParameter("recordName", recordName);
				}
				if (parameters.contains("ageGroup")) {
					query.setParameter("ageGroup", ageGroup);
				}
				if (parameters.contains("gender")) {
					query.setParameter("gender", gender);
				}
				if (parameters.contains("nameFilter")) {
					query.setParameter("nameFilter", "%" + nameFilter.toLowerCase() + "%");
				}

				@SuppressWarnings("unchecked")
				List<RecordEvent> allRecords = query.getResultList();

				// Group by logical key and keep the highest-valued official row for each key.
				Map<String, RecordEvent> bestRecords = allRecords.stream()
				        .collect(Collectors.groupingBy(
				                RecordEvent::getKey,
				                Collectors.collectingAndThen(
				                        Collectors.maxBy((r1, r2) -> Double.compare(r1.getRecordValue(), r2.getRecordValue())),
				                        record -> record.orElseThrow(() -> new IllegalStateException("No record found")))));

				// Get IDs of records to keep
				Set<Long> idsToKeep = bestRecords.values().stream()
				        .map(RecordEvent::getId)
				        .collect(Collectors.toSet());

				// Delete all records in the filtered set that are not the best for their key
				List<Long> idsToDelete = allRecords.stream()
				        .map(RecordEvent::getId)
				        .filter(id -> !idsToKeep.contains(id))
				        .collect(Collectors.toList());

				if (!idsToDelete.isEmpty()) {
					int deletedCount = em.createQuery("DELETE FROM RecordEvent rec WHERE rec.id IN :idsToDelete")
					        .setParameter("idsToDelete", idsToDelete)
					        .executeUpdate();
					logger.info("deleted {} official historical record entries, keeping only the latest official records", deletedCount);
				}

			} catch (Exception e) {
				LoggerUtils.logError(logger, e);
			}
			return null;
		});
	}

	/**
	 * Delete all records matching the specified filters
	 * 
	 * @param federation           Federation filter
	 * @param recordName           Record name filter
	 * @param ageGroup             Age group filter
	 * @param gender               Gender filter
	 * @param nameFilter           Name filter
	 * @param provisionalFilter    Provisional filter
	 * @param currentHistoryFilter Current/History filter
	 * @throws IOException
	 */
	public static void deleteRecordsWithFilters(
	        String federation,
	        String recordName,
	        String ageGroup,
	        Gender gender,
	        String nameFilter,
	        String provisionalFilter,
	        String currentHistoryFilter) throws IOException {

		JPAService.runInTransaction(em -> {
			try {
				// Build the same WHERE clause as findWithFilters but for DELETE
				StringBuilder queryBuilder = new StringBuilder("DELETE FROM RecordEvent rec WHERE 1=1");
				List<String> parameters = new ArrayList<>();

				// Federation filter
				if (federation != null && !federation.isEmpty()) {
					queryBuilder.append(" AND rec.recordFederation = :federation");
					parameters.add("federation");
				}

				// Record name filter
				if (recordName != null && !recordName.isEmpty()) {
					queryBuilder.append(" AND rec.recordName = :recordName");
					parameters.add("recordName");
				}

				// Age group filter
				if (ageGroup != null && !ageGroup.isEmpty()) {
					queryBuilder.append(" AND rec.ageGrp = :ageGroup");
					parameters.add("ageGroup");
				}

				// Gender filter
				if (gender != null) {
					queryBuilder.append(" AND rec.gender = :gender");
					parameters.add("gender");
				}

				// Name filter (search in both record name and athlete name)
				if (nameFilter != null && !nameFilter.trim().isEmpty()) {
					queryBuilder.append(" AND (LOWER(rec.recordName) LIKE :nameFilter OR LOWER(rec.athleteName) LIKE :nameFilter)");
					parameters.add("nameFilter");
				}

				// Provisional filter
				if (provisionalFilter != null && !"ALL".equals(provisionalFilter)) {
					if ("PROVISIONAL".equals(provisionalFilter)) {
						queryBuilder.append(" AND (rec.groupNameString IS NOT NULL AND rec.groupNameString != '')");
					} else if ("OFFICIAL".equals(provisionalFilter)) {
						queryBuilder.append(" AND (rec.groupNameString IS NULL OR rec.groupNameString = '')");
					}
				}

				Query query = em.createQuery(queryBuilder.toString());

				// Set parameters
				if (parameters.contains("federation")) {
					query.setParameter("federation", federation);
				}
				if (parameters.contains("recordName")) {
					query.setParameter("recordName", recordName);
				}
				if (parameters.contains("ageGroup")) {
					query.setParameter("ageGroup", ageGroup);
				}
				if (parameters.contains("gender")) {
					query.setParameter("gender", gender);
				}
				if (parameters.contains("nameFilter")) {
					query.setParameter("nameFilter", "%" + nameFilter.toLowerCase() + "%");
				}

				int deletedCount = query.executeUpdate();
				if (deletedCount >= 0) {
					logger.info("deleted {} record entries matching the specified filters", deletedCount);
				}
			} catch (Exception e) {
				LoggerUtils.logError(logger, e);
			}
			return null;
		});
	}

	/**
	 * Set the active status of all records matching the supplied scope filters. Any null/blank filter
	 * is treated as a wildcard, so a federation-only call affects every record under that federation.
	 *
	 * @param federation filter by federation (null/blank for no filter)
	 * @param recordName filter by record name (null/blank for no filter)
	 * @param ageGroup   filter by age group (null/blank for no filter)
	 * @param gender     filter by gender (null for no filter)
	 * @param active     true to activate, false to deactivate
	 */
	public static void setActiveWithFilters(
	        String federation,
	        String recordName,
	        String ageGroup,
	        Gender gender,
	        boolean active) {

		JPAService.runInTransaction(em -> {
			try {
				StringBuilder queryBuilder = new StringBuilder("UPDATE RecordEvent rec SET rec.active = :active WHERE 1=1");

				if (federation != null && !federation.isBlank()) {
					queryBuilder.append(" AND rec.recordFederation = :federation");
				}
				if (recordName != null && !recordName.isBlank()) {
					queryBuilder.append(" AND rec.recordName = :recordName");
				}
				if (ageGroup != null && !ageGroup.isBlank()) {
					queryBuilder.append(" AND rec.ageGrp = :ageGroup");
				}
				if (gender != null) {
					queryBuilder.append(" AND rec.gender = :gender");
				}

				Query query = em.createQuery(queryBuilder.toString());
				query.setParameter("active", active);
				if (federation != null && !federation.isBlank()) {
					query.setParameter("federation", federation);
				}
				if (recordName != null && !recordName.isBlank()) {
					query.setParameter("recordName", recordName);
				}
				if (ageGroup != null && !ageGroup.isBlank()) {
					query.setParameter("ageGroup", ageGroup);
				}
				if (gender != null) {
					query.setParameter("gender", gender);
				}

				int updated = query.executeUpdate();
				logger.info("{} {} record entries matching the specified filters", active ? "activated" : "deactivated", updated);
			} catch (Exception e) {
				LoggerUtils.logError(logger, e);
			}
			return null;
		});
	}

	// Integer cjRequest, Integer totalRequest) {
	// List<RecordEvent> records = findFiltered(gender, age, bw, null, null);
	// return buildRecordJson(records, snatchRequest, cjRequest, totalRequest);
	// }

	/**
	 * @throws IOException
	 */
	public static void clearOfficialRecords() throws IOException {
		JPAService.runInTransaction(em -> {
			try {
				// do not delete records set in the current competition.
				int deletedCount = em.createQuery("DELETE FROM RecordEvent rec WHERE (rec.groupNameString IS NULL or rec.groupNameString = '')")
				        .executeUpdate();
				if (deletedCount >= 0) {
					logger.info("deleted {} official record entries", deletedCount);
				}
			} catch (Exception e) {
				LoggerUtils.logError(logger, e);
			}
			return null;
		});
	}

	static void clearOfficialRecordsMatchingLogicalKey(EntityManager em, RecordEvent record) {
		StringBuilder queryBuilder = new StringBuilder(
		        "DELETE FROM RecordEvent rec WHERE (rec.groupNameString IS NULL OR rec.groupNameString = '')");
		Map<String, Object> parameters = new LinkedHashMap<>();
		appendLogicalKeyConditions(queryBuilder, parameters, record);

		Query query = em.createQuery(queryBuilder.toString());
		parameters.forEach(query::setParameter);
		int deletedCount = query.executeUpdate();
		if (deletedCount > 0) {
			logger.info("deleted {} official record entries for {}", deletedCount, record.getKey());
		}
	}

	static void clearMatchingProvisionalRecordsForImportedOfficial(EntityManager em, RecordEvent record) {
		StringBuilder queryBuilder = new StringBuilder(
		        "DELETE FROM RecordEvent rec WHERE rec.groupNameString IS NOT NULL AND TRIM(BOTH ' ' FROM rec.groupNameString) <> ''");
		Map<String, Object> parameters = new LinkedHashMap<>();
		appendLogicalKeyConditions(queryBuilder, parameters, record);
		appendEqualityCondition(queryBuilder, parameters, "rec.recordValue", "recordValue", record.getRecordValue());
		appendEqualityCondition(queryBuilder, parameters, "rec.athleteName", "athleteName", record.getAthleteName());
		appendEqualityCondition(queryBuilder, parameters, "rec.recordDate", "recordDate", record.getRecordDate());
		appendEqualityCondition(queryBuilder, parameters, "rec.event", "event", record.getEvent());
		appendEqualityCondition(queryBuilder, parameters, "rec.eventLocation", "eventLocation", record.getEventLocation());

		Query query = em.createQuery(queryBuilder.toString());
		parameters.forEach(query::setParameter);
		int deletedCount = query.executeUpdate();
		if (deletedCount > 0) {
			logger.info("deleted {} provisional record entries replaced by imported official {} {}", deletedCount, record.getKey(), record.getRecordValue());
		}
	}

	// ---- Counting helpers used for import preview (read-only, no side-effects) ----

	static int countOfficialRecordsMatchingLogicalKey(EntityManager em, RecordEvent record) {
		StringBuilder queryBuilder = new StringBuilder(
		        "SELECT COUNT(rec) FROM RecordEvent rec WHERE (rec.groupNameString IS NULL OR rec.groupNameString = '')");
		Map<String, Object> parameters = new LinkedHashMap<>();
		appendLogicalKeyConditions(queryBuilder, parameters, record);
		Query query = em.createQuery(queryBuilder.toString());
		parameters.forEach(query::setParameter);
		return ((Number) query.getSingleResult()).intValue();
	}

	static int countMatchingProvisionalRecordsForImportedOfficial(EntityManager em, RecordEvent record) {
		StringBuilder queryBuilder = new StringBuilder(
		        "SELECT COUNT(rec) FROM RecordEvent rec WHERE rec.groupNameString IS NOT NULL AND TRIM(BOTH ' ' FROM rec.groupNameString) <> ''");
		Map<String, Object> parameters = new LinkedHashMap<>();
		appendLogicalKeyConditions(queryBuilder, parameters, record);
		appendEqualityCondition(queryBuilder, parameters, "rec.recordValue", "recordValue", record.getRecordValue());
		appendEqualityCondition(queryBuilder, parameters, "rec.athleteName", "athleteName", record.getAthleteName());
		appendEqualityCondition(queryBuilder, parameters, "rec.recordDate", "recordDate", record.getRecordDate());
		appendEqualityCondition(queryBuilder, parameters, "rec.event", "event", record.getEvent());
		appendEqualityCondition(queryBuilder, parameters, "rec.eventLocation", "eventLocation", record.getEventLocation());
		Query query = em.createQuery(queryBuilder.toString());
		parameters.forEach(query::setParameter);
		return ((Number) query.getSingleResult()).intValue();
	}

	// ---- Bulk helpers for selected-row operations ----

	/**
	 * Set active/inactive state for specific record IDs.
	 *
	 * @param ids    record IDs to update
	 * @param active desired state
	 */
	public static void setActiveForRecordIds(Collection<Long> ids, boolean active) {
		if (ids == null || ids.isEmpty()) {
			return;
		}
		JPAService.runInTransaction(em -> {
			int updated = em.createQuery("UPDATE RecordEvent rec SET rec.active = :active WHERE rec.id IN :ids")
			        .setParameter("active", active)
			        .setParameter("ids", ids)
			        .executeUpdate();
			logger.info("{} {} record entries by id list", active ? "activated" : "deactivated", updated);
			return null;
		});
	}

	/**
	 * Accept provisional records for specific visible record IDs only.
	 *
	 * @param ids visible record IDs to update
	 */
	public static void acceptProvisionalRecordsByIds(Collection<Long> ids) {
		if (ids == null || ids.isEmpty()) {
			return;
		}
		JPAService.runInTransaction(em -> {
			List<Long> idList = new ArrayList<>(ids);
			int updated = 0;
			for (int start = 0; start < idList.size(); start += ID_UPDATE_BATCH_SIZE) {
				List<Long> batch = idList.subList(start, Math.min(start + ID_UPDATE_BATCH_SIZE, idList.size()));
				updated += em.createQuery(
				        "UPDATE RecordEvent rec SET rec.groupNameString = NULL WHERE rec.id IN :ids AND rec.groupNameString IS NOT NULL AND TRIM(BOTH ' ' FROM rec.groupNameString) <> ''")
				        .setParameter("ids", batch)
				        .executeUpdate();
			}
			logger.info("accepted {} provisional record entries by id list", updated);
			return null;
		});
	}

	/**
	 * Delete specific records by id, regardless of filter state.
	 *
	 * @param ids record IDs to delete
	 */
	public static void deleteRecordsByIds(Collection<Long> ids) {
		if (ids == null || ids.isEmpty()) {
			return;
		}
		JPAService.runInTransaction(em -> {
			int deleted = em.createQuery("DELETE FROM RecordEvent rec WHERE rec.id IN :ids")
			        .setParameter("ids", ids)
			        .executeUpdate();
			logger.info("deleted {} record entries by id list", deleted);
			return null;
		});
	}

	/**
	 * Delete.
	 *
	 * @param RecordEvent the group
	 */

	public static void delete(RecordEvent Record) {
		if (Record.getId() == null) {
			return;
		}
		JPAService.runInTransaction(em -> {
			try {
				RecordEvent mRecord = em.contains(Record) ? Record : em.merge(Record);
				em.remove(mRecord);
				em.flush();
			} catch (Exception e) {
				LoggerUtils.logError(logger, e);
			}
			return null;
		});
	}

	@SuppressWarnings("unchecked")
	public static RecordEvent doFindByName(String name, EntityManager em) {
		Query query = em.createQuery("select rec from RecordEvent rec where rec.name=:name");
		query.setParameter("name", name);
		return (RecordEvent) query.getResultList().stream().findFirst().orElse(null);
	}

	/**
	 * Find all.
	 *
	 * @return the list
	 */
	public static List<RecordEvent> findAll() {
		return JPAService.runInTransaction(em -> doFindAll(em));
	}

	public static List<RecordEvent> findAllLoadedRecords() {
		ArrayList<RecordEvent> recordEventStubs = new ArrayList<>();
		JPAService.runInTransaction(em -> {
			// temporary diagnostic: track unexpected records without fileName
			Query missing = em.createQuery(
			        "SELECT rec.id FROM RecordEvent rec WHERE rec.fileName IS NULL OR TRIM(BOTH ' ' FROM rec.fileName) = ''");
			if (!missing.getResultList().isEmpty()) {
				logger.error("findAllLoadedRecords detected {} records missing fileName {}", missing.getResultList().size(), LoggerUtils.whereFrom());
			}

			Query q = em.createNativeQuery(
			        "SELECT DISTINCT a.fileName, a.recordFederation, a.recordName, a.ageGrp, a.gender, a.active FROM RecordEvent a");
			@SuppressWarnings("unchecked")
			List<Object[]> records = q.getResultList();

			for (Object[] a : records) {
				RecordEvent e = new RecordEvent();
				e.setFileName((String) a[0]);
				e.setRecordFederation((String) a[1]);
				e.setRecordName((String) a[2]);
				e.setAgeGrp((String) a[3]);
				Object genderVal = a[4];
				if (genderVal != null) {
					try {
						if (genderVal instanceof Number) {
							int ord = ((Number) genderVal).intValue();
							Gender[] values = Gender.values();
							if (ord >= 0 && ord < values.length) {
								e.setGender(values[ord]);
							}
						} else {
							e.setGender(Gender.valueOf(genderVal.toString()));
						}
					} catch (IllegalArgumentException iae) {
						// ignore unrecognized gender values
					}
				}
				Object activeVal = a[5];
				e.setActive(activeVal == null ? true : (Boolean) activeVal);
				recordEventStubs.add(e);
			}
			return null;
		});
		return recordEventStubs;
	}

	public static List<String> findAllRecordNames() {
		ArrayList<String> names = new ArrayList<>();
		JPAService.runInTransaction(em -> {
			Query q = em.createNativeQuery(
			        "SELECT DISTINCT a.recordName FROM RecordEvent a "
			        + "WHERE (a.active IS NULL OR a.active = true) "
			        + "AND a.recordFederation IS NOT NULL "
			        + "AND a.recordFederation <> 'Personal' "
			        + "AND NOT (a.recordFederation LIKE 'Personal:%')");
			@SuppressWarnings("unchecked")
			List<Object> records = q.getResultList();

			for (Object a : records) {
				names.add((String) a);
			}
			return null;
		});
		return names;
	}

	public static RecordEvent findByName(String name) {
		return JPAService.runInTransaction(em -> {
			return doFindByName(name, em);
		});
	}

	public static List<RecordEvent> findFiltered(Gender gender, Integer age, Double bw, String groupName,
	        Boolean newRecords) {
		List<RecordEvent> findFiltered = JPAService.runInTransaction(em -> {
			String qlString = "select rec from RecordEvent rec "
			        + filteringSelection(gender, age, bw, groupName, newRecords)
			        + " order by rec.gender, rec.ageGrpLower, rec.ageGrpUpper, rec.bwCatUpper, rec.recordValue asc";
			// logger.debug("query = {}", qlString);

			Query query = em.createQuery(qlString);
			setFilteringParameters(gender, age, bw, groupName, newRecords, query);
			@SuppressWarnings("unchecked")
			List<RecordEvent> resultList = query.getResultList();
			return resultList;
		});
		return findFiltered;
	}

	public static List<RecordEvent> findProvisionalRecordsForCategory(Category category) {
		if (category == null || category.getGender() == null || category.getAgeGroup() == null) {
			return List.of();
		}

		Integer minAge = category.getAgeGroup().getMinAge();
		Integer maxAge = category.getAgeGroup().getMaxAge();
		Double minWeight = category.getMinimumWeight();
		Double maxWeight = category.getMaximumWeight();

		if (minAge == null || maxAge == null || minWeight == null || maxWeight == null) {
			return List.of();
		}

		return JPAService.runInTransaction(em -> {
			String qlString = "SELECT rec FROM RecordEvent rec "
			        + "WHERE (rec.active IS NULL OR rec.active = true) "
			        + "AND rec.gender = :gender "
			        + "AND rec.athleteAge IS NOT NULL "
			        + "AND rec.athleteBW IS NOT NULL "
			        + "AND rec.athleteAge >= :minAge "
			        + "AND rec.athleteAge <= :maxAge "
			        + "AND rec.athleteBW > :minWeight "
			        + "AND rec.athleteBW <= :maxWeight "
			        + "AND rec.groupNameString IS NOT NULL "
			        + "AND TRIM(BOTH ' ' FROM rec.groupNameString) <> '' "
			        + "ORDER BY rec.recordFederation, rec.recordName, rec.gender, rec.ageGrpUpper, rec.ageGrpLower, rec.bwCatUpper, rec.recordLift, rec.recordValue";

			Query query = em.createQuery(qlString);
			query.setParameter("gender", category.getGender());
			query.setParameter("minAge", minAge);
			query.setParameter("maxAge", maxAge);
			query.setParameter("minWeight", minWeight);
			query.setParameter("maxWeight", maxWeight);

			@SuppressWarnings("unchecked")
			List<RecordEvent> resultList = query.getResultList();
			return resultList;
		});
	}

	/**
	 * Gets record by id
	 *
	 * @param id the id
	 * @param em entity manager
	 * @return the group, null if not found
	 */
	@SuppressWarnings("unchecked")
	public static RecordEvent getById(Long id, EntityManager em) {
		Query query = em.createQuery("select rec from RecordEvent rec where rec.id=:id");
		query.setParameter("id", id);
		return (RecordEvent) query.getResultList().stream().findFirst().orElse(null);
	}

	public static void reloadDefinitions(String localizedFileName) throws IOException {
		clearLoadedRecords();
		InputStream is = ResourceWalker.getResourceAsStream(localizedFileName);
		new RecordDefinitionReader().readZip(is);
	}

	/**
	 * Save.
	 *
	 * @param RecordEvent the group
	 * @return the group
	 */
	public static RecordEvent save(RecordEvent Record) {
		return save(Record, null);
	}

	public static boolean isCurrentOfficialRecord(RecordEvent record) {
		if (record == null || isProvisional(record)) {
			return false;
		}
		return JPAService.runInTransaction(em -> {
			StringBuilder queryBuilder = new StringBuilder(
			        "SELECT rec FROM RecordEvent rec WHERE (rec.groupNameString IS NULL OR TRIM(BOTH ' ' FROM rec.groupNameString) = '')");
			Map<String, Object> parameters = new LinkedHashMap<>();
			appendLogicalKeyConditions(queryBuilder, parameters, record);
			queryBuilder.append(" ORDER BY rec.recordValue DESC, rec.id DESC");

			Query query = em.createQuery(queryBuilder.toString());
			parameters.forEach(query::setParameter);

			@SuppressWarnings("unchecked")
			List<RecordEvent> matches = query.getResultList();
			return !matches.isEmpty() && Objects.equals(matches.get(0).getId(), record.getId());
		});
	}

	public static boolean wouldRedefineCurrentOfficialRecord(RecordEvent originalRecord, RecordEvent updatedRecord) {
		if (!shouldPropagateOfficialLogicalKeyUpdate(originalRecord, updatedRecord)) {
			return false;
		}
		return isCurrentOfficialRecord(originalRecord);
	}

	public static RecordEvent save(RecordEvent Record, RecordEvent originalRecord) {
		Record.syncBodyWeightCategoryString();
		RecordEvent nRecord = JPAService.runInTransaction(em -> {
			// the category objects that have a null age group must be removed.
			try {
				if (shouldPropagateOfficialLogicalKeyUpdate(originalRecord, Record)) {
					propagateOfficialLogicalKeyUpdate(em, originalRecord, Record);
				}
				if (isProvisional(Record)) {
					RecordEvent duplicate = findExactDuplicate(em, Record);
					if (duplicate != null) {
						logger.info("skipping duplicate provisional record {} {}", duplicate.getKey(), duplicate.getRecordValue());
						return duplicate;
					}
				}
				RecordEvent mRecord = em.merge(Record);
				em.flush();
				return mRecord;
			} catch (Exception e) {
				LoggerUtils.logError(logger, e);
			}
			return null;
		});

		return nRecord;
	}

	private static boolean shouldPropagateOfficialLogicalKeyUpdate(RecordEvent originalRecord, RecordEvent updatedRecord) {
		if (originalRecord == null || updatedRecord == null) {
			return false;
		}
		if (isProvisional(originalRecord) || isProvisional(updatedRecord)) {
			return false;
		}
		return !sameOfficialRecordDefinition(originalRecord, updatedRecord);
	}

	private static boolean sameOfficialRecordDefinition(RecordEvent left, RecordEvent right) {
		return Objects.equals(left.getRecordFederation(), right.getRecordFederation())
		        && Objects.equals(left.getRecordName(), right.getRecordName())
		        && Objects.equals(left.getAgeGrp(), right.getAgeGrp())
		        && Objects.equals(left.getGender(), right.getGender())
		        && Objects.equals(left.getRecordLift(), right.getRecordLift())
		        && Objects.equals(left.getAgeGrpLower(), right.getAgeGrpLower())
		        && Objects.equals(left.getAgeGrpUpper(), right.getAgeGrpUpper())
		        && Objects.equals(left.getBwCatLower(), right.getBwCatLower())
		        && Objects.equals(left.getBwCatUpper(), right.getBwCatUpper());
	}

	private static void propagateOfficialLogicalKeyUpdate(EntityManager em, RecordEvent originalRecord, RecordEvent updatedRecord) {
		StringBuilder queryBuilder = new StringBuilder(
		        "UPDATE RecordEvent rec SET rec.recordFederation = :newRecordFederation, rec.recordName = :newRecordName, rec.ageGrp = :newAgeGrp, rec.gender = :newGender, rec.recordLift = :newRecordLift, rec.ageGrpLower = :newAgeGrpLower, rec.ageGrpUpper = :newAgeGrpUpper, rec.bwCatLower = :newBwCatLower, rec.bwCatUpper = :newBwCatUpper, rec.bwCatString = :newBwCatString WHERE (rec.groupNameString IS NULL OR TRIM(BOTH ' ' FROM rec.groupNameString) = '')");
		Map<String, Object> parameters = new LinkedHashMap<>();

		appendLogicalKeyConditions(queryBuilder, parameters, originalRecord);

		Query query = em.createQuery(queryBuilder.toString());
		parameters.forEach(query::setParameter);
		query.setParameter("newRecordFederation", updatedRecord.getRecordFederation());
		query.setParameter("newRecordName", updatedRecord.getRecordName());
		query.setParameter("newAgeGrp", updatedRecord.getAgeGrp());
		query.setParameter("newGender", updatedRecord.getGender());
		query.setParameter("newRecordLift", updatedRecord.getRecordLift());
		query.setParameter("newAgeGrpLower", updatedRecord.getAgeGrpLower());
		query.setParameter("newAgeGrpUpper", updatedRecord.getAgeGrpUpper());
		query.setParameter("newBwCatLower", updatedRecord.getBwCatLower());
		query.setParameter("newBwCatUpper", updatedRecord.getBwCatUpper());
		query.setParameter("newBwCatString", RecordEvent.computeBodyWeightCategoryCode(updatedRecord.getBwCatLower(), updatedRecord.getBwCatUpper()));

		int updatedCount = query.executeUpdate();
		if (updatedCount > 0) {
			logger.info("updated {} official record entries from {} to {}", updatedCount, originalRecord.getKey(), updatedRecord.getKey());
		}
	}

	static RecordEvent findExactDuplicate(EntityManager em, RecordEvent candidate) {
		StringBuilder queryBuilder = new StringBuilder("SELECT rec FROM RecordEvent rec WHERE 1=1");
		Map<String, Object> parameters = new LinkedHashMap<>();

		appendLogicalKeyConditions(queryBuilder, parameters, candidate);
		appendEqualityCondition(queryBuilder, parameters, "rec.recordValue", "recordValue", candidate.getRecordValue());
		appendEqualityCondition(queryBuilder, parameters, "rec.groupNameString", "groupNameString", candidate.getGroupNameString());
		appendEqualityCondition(queryBuilder, parameters, "rec.athleteName", "athleteName", candidate.getAthleteName());
		appendEqualityCondition(queryBuilder, parameters, "rec.recordDate", "recordDate", candidate.getRecordDate());
		appendEqualityCondition(queryBuilder, parameters, "rec.event", "event", candidate.getEvent());
		appendEqualityCondition(queryBuilder, parameters, "rec.eventLocation", "eventLocation", candidate.getEventLocation());

		Query query = em.createQuery(queryBuilder.toString());
		parameters.forEach(query::setParameter);

		@SuppressWarnings("unchecked")
		List<RecordEvent> matches = query.getResultList();
		return matches.stream().filter(match -> isSameDuplicateProvisional(candidate, match)).findFirst().orElse(null);
	}

	static boolean isProvisional(RecordEvent record) {
		return record.getGroupNameString() != null && !record.getGroupNameString().isBlank();
	}

	private static boolean isSameDuplicateProvisional(RecordEvent left, RecordEvent right) {
		return Objects.equals(left.getRecordFederation(), right.getRecordFederation())
		        && Objects.equals(left.getRecordName(), right.getRecordName())
		        && Objects.equals(left.getGender(), right.getGender())
		        && Objects.equals(left.getRecordLift(), right.getRecordLift())
		        && Objects.equals(left.getAgeGrpLower(), right.getAgeGrpLower())
		        && Objects.equals(left.getAgeGrpUpper(), right.getAgeGrpUpper())
		        && Objects.equals(left.getBwCatLower(), right.getBwCatLower())
		        && Objects.equals(left.getBwCatUpper(), right.getBwCatUpper())
		        && Objects.equals(left.getRecordValue(), right.getRecordValue())
		        && Objects.equals(left.getAthleteName(), right.getAthleteName())
		        && Objects.equals(left.getRecordDate(), right.getRecordDate())
		        && Objects.equals(left.getEvent(), right.getEvent())
		        && Objects.equals(left.getEventLocation(), right.getEventLocation())
		        && Objects.equals(left.getGroupNameString(), right.getGroupNameString());
	}

	@SuppressWarnings("unchecked")
	private static List<RecordEvent> doFindAll(EntityManager em) {
		return em.createQuery(
		        "select rec from RecordEvent rec order by rec.recordFederation,rec.gender,rec.ageGrpLower,rec.ageGrpUpper,rec.bwCatUpper")
		        .getResultList();
	}

	private static String filteringSelection(Gender gender, Integer age, Double bw, String groupName,
	        Boolean newRecords) {
		String joins = null;
		String where = filteringWhere(gender, age, bw, groupName, newRecords);
		String selection = (joins != null ? " " + joins : "") + (where != null ? " where " + where : "");
		return selection;
	}

	private static String filteringWhere(Gender gender, Integer age, Double bw, String groupName, Boolean newRecords) {
		List<String> whereList = new LinkedList<>();
		// only return active records (treat null as active for backward compatibility)
		whereList.add("(rec.active IS NULL OR rec.active = true)");
		if (gender != null) {
			whereList.add("rec.gender = :gender");
		}
		if (age != null) {
			whereList.add("(rec.ageGrpLower <= :age) and (rec.ageGrpUpper >= :age)");
		}
		if (bw != null) {
			whereList.add("(rec.bwCatLower*1.0 < :bw) and (rec.bwCatUpper*1.0 >= :bw)");
		}
		if (groupName != null) {
			whereList.add("(groupNameString = :groupName)");
		}
		if (newRecords != null && newRecords) {
			whereList.add("((groupNameString is not null) or (groupNameString != ''))");
		}
		if (whereList.size() == 0) {
			// logger.debug("where = {}", "");
			return null;
		} else {
			String join = String.join(" and ", whereList);
			// logger.debug("where = {}", join);
			return join;
		}
	}

	private static void setFilteringParameters(Gender gender, Integer age, Double bw, String groupName,
	        Boolean newRecords, Query query) {
		if (age != null) {
			query.setParameter("age", age);
		}
		if (bw != null) {
			query.setParameter("bw", bw);
		}
		if (gender != null) {
			query.setParameter("gender", gender);
		}
		if (groupName != null) {
			query.setParameter("groupName", groupName);
		}
	}

	/**
	 * @param origin who asked for the recompute, for the audit of estimated lift times
	 * @throws OpenSessionException if a result without a lift time is in an open session; nothing is changed
	 */
	public static void recomputePersonalRecords(AuditOrigin origin) {
		MissingLiftTimes.repair(origin);
		replayPersonalRecords(AthleteRepository.findAll(), Map.of());
	}

	/**
	 * Rebuild the provisional records while a session may be under way, after a lift that was good is no longer good:
	 * the records it set no longer stand, and a later lift may now hold them. A result typed without a lift time is
	 * placed by an estimate that is not saved, so nothing is refused and only the records change.
	 */
	public static void recomputeNewRecordsDuringSession() {
		// deleted before the results are read: a record saved after the deletion is kept, and the lift that set it,
		// saved before its record, is read if the record was deleted
		deleteNewRecords();
		List<Athlete> athletes = AthleteRepository.findAll();
		Map<LiftKey, LocalDateTime> estimatedTimes = new HashMap<>();
		for (Estimate e : MissingLiftTimes.estimateWithoutSaving(athletes)) {
			if (e.time() != null) {
				estimatedTimes.put(new LiftKey(e.athlete().getId(), e.liftNo()), e.time());
			}
		}
		replayNewRecords(athletes, estimatedTimes);
		// the replay above only rebuilds the personal records of athletes without federation codes
		replayPersonalRecords(athletes, estimatedTimes);
	}

	/**
	 * A record set during the competition carries the name of the session, which marks it as provisional: the results
	 * of an athlete without a session cannot set one.
	 */
	private static boolean inSession(Athlete a, String where) {
		if (a.getGroup() != null) {
			return true;
		}
		for (int liftNo = 1; liftNo <= 6; liftNo++) {
			Integer lift = a.getActualLiftOrNull(liftNo);
			if (lift != null && lift > 0) {
				logger./**/warn("{} skipping athlete={} with results and no session", where, a.getShortName());
				break;
			}
		}
		return false;
	}

	private static void deleteNewRecords() {
		try {
			clearNewRecords();
		} catch (IOException e) {
		}
	}

	/** the time of a lift, or its estimate when the result was typed without one; null when neither is known */
	private static LocalDateTime liftTime(Athlete a, int liftNo, Map<LiftKey, LocalDateTime> estimatedTimes) {
		LocalDateTime liftTime = a.getLiftTime(liftNo);
		return liftTime != null ? liftTime : estimatedTimes.get(new LiftKey(a.getId(), liftNo));
	}

	/**
	 * @return the highest of each kind of record: a lift beats the current record, not one it already replaced
	 */
	private static List<RecordEvent> currentValues(List<RecordEvent> records) {
		Map<String, RecordEvent> highest = new LinkedHashMap<>();
		for (RecordEvent r : records) {
			RecordEvent cur = highest.get(r.getKey());
			if (cur == null || (r.getRecordValue() != null
			        && (cur.getRecordValue() == null || r.getRecordValue() > cur.getRecordValue()))) {
				highest.put(r.getKey(), r);
			}
		}
		return new ArrayList<>(highest.values());
	}

	private static void replayPersonalRecords(List<Athlete> athletes, Map<LiftKey, LocalDateTime> estimatedTimes) {
		JPAService.runInTransaction(em -> {
			Query delete = em.createQuery(
			        "DELETE FROM RecordEvent rec "
			        + "WHERE (rec.recordFederation = :personal OR rec.recordFederation LIKE 'Personal:%') "
			        + "AND rec.groupNameString IS NOT NULL "
			        + "AND TRIM(BOTH ' ' FROM rec.groupNameString) <> ''");
			delete.setParameter("personal", PersonalRecords.FEDERATION);
			delete.executeUpdate();
			return null;
		});

		LinkedList<ActualLiftInfo> lifts = new LinkedList<>();
		for (Athlete athlete : athletes) {
			if (!inSession(athlete, "recomputePersonalRecords")) {
				continue;
			}
			for (int liftNumber = 1; liftNumber <= 6; liftNumber++) {
				Integer lift = athlete.getActualLiftOrNull(liftNumber);
				// only a good lift sets a record: a failed clean and jerk must not make a total
				if (lift != null && lift > 0) {
					LocalDateTime liftTime = liftTime(athlete, liftNumber, estimatedTimes);
					if (liftTime == null) {
						warnMissingLiftTime("recomputePersonalRecords", athlete, liftNumber, lift);
						continue;
					}
					ActualLiftInfo info = new ActualLiftInfo();
					info.setA(athlete);
					info.setLift(lift);
					info.setLiftNo(liftNumber);
					info.setT(liftTime);
					lifts.add(info);
				}
			}
		}
		lifts.sort((left, right) -> ObjectUtils.compare(left.getT(), right.getT()));

		for (ActualLiftInfo lift : lifts) {
			Athlete athlete = lift.getA();
			List<RecordEvent> matchingRecords = currentValues(findPersonalRecords(PersonalRecords.identityFor(athlete)));
			List<RecordEvent> improvedRecords = new ArrayList<>();
			for (RecordEvent record : matchingRecords) {
				if (lift.getLiftNo() <= 3 && record.getRecordLift() == Ranking.SNATCH
				        && lift.getLift() > record.getRecordValue()) {
					RecordEvent improved = improveRecord(lift, record, lift.getLift());
					if (improved != null) {
						improvedRecords.add(improved);
					}
				} else if (lift.getLiftNo() > 3 && record.getRecordLift() == Ranking.CLEANJERK
				        && lift.getLift() > record.getRecordValue()) {
					RecordEvent improved = improveRecord(lift, record, lift.getLift());
					if (improved != null) {
						improvedRecords.add(improved);
					}
				} else if (lift.getLiftNo() > 3 && record.getRecordLift() == Ranking.TOTAL
				        && athlete.getBestSnatch() > 0) {
					int total = athlete.getBestSnatch() + lift.getLift();
					if (total > record.getRecordValue()) {
						RecordEvent improved = improveRecord(lift, record, total);
						if (improved != null) {
							improvedRecords.add(improved);
						}
					}
				}
			}
			for (RecordEvent improved : improvedRecords) {
				save(improved);
			}
		}
	}

	/**
	 * Replay all the lifts of the competition in chronological order and create the provisional records they set.
	 * Missing lift times are estimated first.
	 *
	 * @param origin who asked for the recompute, for the audit of estimated lift times
	 * @return the estimated lift times and the lifts whose order is uncertain
	 * @throws OpenSessionException if a result without a lift time is in an open session; nothing is changed
	 */
	public static RecomputeResult recomputeNewRecords(AuditOrigin origin) {
		List<Estimate> estimates = MissingLiftTimes.repair(origin);
		deleteNewRecords();
		List<Improvement> improvements = replayNewRecords(AthleteRepository.findAll(), Map.of());
		reportEstimatedImprovements(estimates, improvements, origin);
		List<OrderConflict> conflicts = findOrderConflicts(estimates, improvements);
		for (OrderConflict c : conflicts) {
			Estimate e = c.estimate();
			for (RecordEvent r : c.records()) {
				logger./**/warn(
				        "recomputeNewRecords lift order uncertain: athlete={} attempt={} estimated={} window={}..{} other={} attempt={} time={} record={} {} {} {} {}",
				        e.athlete().getShortName(), MissingLiftTimes.attemptName(e.liftNo()), e.time(), e.earliest(),
				        e.latest(), c.other().getShortName(), MissingLiftTimes.attemptName(c.otherLiftNo()),
				        c.otherTime(), r.getRecordFederation(), r.getRecordName(), r.getAgeGrp(), r.getBwCatString(),
				        r.getRecordLift());
				RecordAudit.orderUncertain(origin, e.athlete(), e.liftNo(), e.earliest(), e.latest(), c.other(),
				        c.otherLiftNo(), c.otherTime(), r);
			}
		}
		return new RecomputeResult(estimates, conflicts);
	}

	/**
	 * Create the provisional records set by the good lifts, replayed in chronological order. The caller deletes the
	 * provisional records first.
	 *
	 * @param athletes       all the athletes
	 * @param estimatedTimes times for results typed without one; lifts with no time at all are skipped
	 * @return the records set, with the lift that set them
	 */
	private static List<Improvement> replayNewRecords(List<Athlete> athletes,
	        Map<LiftKey, LocalDateTime> estimatedTimes) {
		int identifiedCount = 0;
		int addedCount = 0;
		LinkedList<ActualLiftInfo> lifts = new LinkedList<>();
		for (Athlete a : athletes) {
			if (!inSession(a, "recomputeNewRecords")) {
				continue;
			}
			for (int i = 1; i <= 6; i++) {
				Integer lift = a.getActualLiftOrNull(i);
				// logger.debug("a {} i {}",a.getAbbreviatedName(), i);
				// only a good lift sets a record
				if (lift != null && lift > 0) {
					var ali = new ActualLiftInfo();
					ali.setA(a);
					ali.setLift(lift);
					ali.setLiftNo(i);
					LocalDateTime liftTime = liftTime(a, i, estimatedTimes);
					if (liftTime == null) {
						warnMissingLiftTime("recomputeNewRecords", a, i, lift);
						continue;
					}
					ali.setT(liftTime);
					lifts.add(ali);
				}
			}
		}

		lifts.sort((ali1, ali2) -> ObjectUtils.compare(ali1.getT(), ali2.getT()));

		List<RecordEvent> matchingRecords = new ArrayList<>();
		List<Improvement> improvements = new ArrayList<>();
		for (ActualLiftInfo ali : lifts) {
			Athlete a = ali.getA();
			// matchingRecords = findFiltered(a.getGender(), a.getAge(), a.getBodyWeight(), null, null);
			matchingRecords = RecordFilter.computeDisplayableRecordsForAthlete(a);

			List<RecordEvent> improvedRecords = new ArrayList<>();
			RecordEvent improvedRecord;
			for (RecordEvent mr : matchingRecords) {
				if (!eligibleFederation(a, mr)) {
					continue;
				}

				if (ali.getLiftNo() <= 3 && mr.getRecordLift() == Ranking.SNATCH && ali.getLift() > mr.getRecordValue()) {
					improvedRecord = improveRecord(ali, mr, ali.getLift());
					if (improvedRecord != null) {
						improvedRecords.add(improvedRecord);
						improvements.add(new Improvement(mr, improvedRecord, ali));
						identifiedCount++;
					}
				} else {
					// cj lift may improve CJ and may improve Total
					var bestSnatch = ali.getA().getBestSnatch();
					var total = 0;
					if (bestSnatch > 0 && ali.getLift() > 0) {
						total = bestSnatch + ali.getLift();
					}
					if (ali.getLiftNo() > 3 && mr.getRecordLift() == Ranking.CLEANJERK && ali.getLift() > mr.getRecordValue()) {
						improvedRecord = improveRecord(ali, mr, ali.getLift());
						if (improvedRecord != null) {
							improvedRecords.add(improvedRecord);
							improvements.add(new Improvement(mr, improvedRecord, ali));
							identifiedCount++;
						}
					}
					if (ali.getLiftNo() > 3 && mr.getRecordLift() == Ranking.TOTAL && total > mr.getRecordValue()) {
						// logger.debug("checking total for {} {} --- {} ",ali.getA(),ali.getLiftNo(), mr.getRecordValue());
						improvedRecord = improveRecord(ali, mr, total);
						if (improvedRecord != null) {
							improvedRecords.add(improvedRecord);
							improvements.add(new Improvement(mr, improvedRecord, ali));
							identifiedCount++;
						}
					}
				}
			}

			for (RecordEvent r : improvedRecords) {
				if (save(r) != null) {
					addedCount++;
				}
			}
		}
		logger.info("recomputeNewRecords summary: identified {} improved records, added {} provisional record entries", identifiedCount, addedCount);
		return improvements;
	}

	/**
	 * Records set by a lift whose time had to be estimated.
	 */
	private static void reportEstimatedImprovements(List<Estimate> estimates, List<Improvement> improvements,
	        AuditOrigin origin) {
		Map<String, Estimate> estimated = new LinkedHashMap<>();
		for (Estimate e : estimates) {
			estimated.put(e.athlete().getId() + ":" + e.liftNo(), e);
		}
		for (Improvement imp : improvements) {
			ActualLiftInfo ali = imp.lift();
			Estimate e = estimated.get(ali.getA().getId() + ":" + ali.getLiftNo());
			if (e == null) {
				continue;
			}
			RecordEvent r = imp.record();
			logger./**/warn(
			        "recomputeNewRecords record set by a lift with an estimated time: athlete={} attempt={} estimated={} window={}..{} record={} {} {} {} {} previous={} new={}",
			        ali.getA().getShortName(), MissingLiftTimes.attemptName(ali.getLiftNo()), e.time(), e.earliest(),
			        e.latest(), r.getRecordFederation(), r.getRecordName(), r.getAgeGrp(), r.getBwCatString(),
			        r.getRecordLift(), imp.previous().getRecordValue(), r.getRecordValue());
			RecordAudit.improvedByEstimatedLift(origin, ali.getA(), ali.getLiftNo(), imp.previous(), r, e.time());
		}
	}

	/**
	 * For each estimated good lift, the record improvements by other athletes, for a record the lift could also
	 * improve, that took place inside the window where the estimated lift took place.
	 */
	private static List<OrderConflict> findOrderConflicts(List<Estimate> estimates, List<Improvement> improvements) {
		List<OrderConflict> conflicts = new ArrayList<>();
		for (Estimate e : estimates) {
			Athlete a = e.athlete();
			Integer result = a.getActualLiftOrNull(e.liftNo());
			if (result == null || result <= 0) {
				continue;
			}
			Set<String> eligible = new HashSet<>();
			for (RecordEvent mr : RecordFilter.computeDisplayableRecordsForAthlete(a)) {
				boolean sameLift = e.liftNo() <= 3 ? mr.getRecordLift() == Ranking.SNATCH
				        : mr.getRecordLift() == Ranking.CLEANJERK || mr.getRecordLift() == Ranking.TOTAL;
				if (sameLift && eligibleFederation(a, mr)) {
					eligible.add(recordKey(mr));
				}
			}
			Map<String, List<Improvement>> byOtherLift = new LinkedHashMap<>();
			for (Improvement imp : improvements) {
				ActualLiftInfo other = imp.lift();
				if (Objects.equals(other.getA().getId(), a.getId())
				        || other.getT().isBefore(e.earliest()) || other.getT().isAfter(e.latest())
				        || !eligible.contains(recordKey(imp.record()))) {
					continue;
				}
				byOtherLift.computeIfAbsent(other.getA().getId() + ":" + other.getLiftNo(), k -> new ArrayList<>())
				        .add(imp);
			}
			for (List<Improvement> imps : byOtherLift.values()) {
				ActualLiftInfo other = imps.get(0).lift();
				List<RecordEvent> records = imps.stream().map(Improvement::record).toList();
				conflicts.add(new OrderConflict(e, other.getA(), other.getLiftNo(), other.getT(), records));
			}
		}
		return conflicts;
	}

	private static String recordKey(RecordEvent r) {
		return r.getRecordFederation() + "|" + r.getRecordName() + "|" + r.getAgeGrp() + "|" + r.getGender() + "|"
		        + r.getBwCatString() + "|" + r.getRecordLift();
	}

	/**
	 * An athlete is eligible for the records of the federations listed in their federation codes, or for all records
	 * when there are none.
	 */
	private static boolean eligibleFederation(Athlete a, RecordEvent mr) {
		String federationCodes = a.getFederationCodes();
		return federationCodes == null || federationCodes.isBlank()
		        || federationCodes.contains(mr.getRecordFederation());
	}

	private static void warnMissingLiftTime(String where, Athlete a, int liftNo, int lift) {
		if (lift != 0) {
			logger./**/warn("{} skipping athlete={} liftNo={} lift={} with missing liftTime", where,
			        a.getAbbreviatedName(), liftNo, lift);
		}
	}

	public static RecordEvent improveRecord(ActualLiftInfo ali, RecordEvent mr, int newValue) {
		RecordEvent nmr = new RecordEvent();

		nmr.setAthleteName(ali.getA().getFullName());
		nmr.setBirthDate(ali.getA().getFullBirthDate());
		nmr.setBirthYear(ali.getA().getYearOfBirth());
		nmr.setAthleteAge(ali.getA().getAge());
		nmr.setAthleteBW(ali.getA().getBodyWeight());
		nmr.setGender(ali.getA().getGender());
		nmr.setNation(ali.getA().getTeamName());

		nmr.setAgeGrp(mr.getAgeGrp());
		nmr.setAgeGrpLower(mr.getAgeGrpLower());
		nmr.setAgeGrpUpper(mr.getAgeGrpUpper());
		nmr.setBwCatLower(mr.getBwCatLower());
		nmr.setBwCatUpper(mr.getBwCatUpper());
		nmr.setBwCatString(mr.getBwCatString());
		nmr.setCategoryString(mr.getCategoryString());

		nmr.setRecordLift(mr.getRecordLift());
		nmr.setRecordName(mr.getRecordName());
		nmr.setRecordValue(newValue);
		nmr.setRecordDate(ali.getT().toLocalDate());
		nmr.setRecordYear(ali.getT().getYear());
		nmr.setRecordFederation(mr.getRecordFederation());
		nmr.setEvent(Competition.getCurrent().getCompetitionName());
		nmr.setEventLocation(Competition.getCurrent().getCompetitionCity());

		// this marks the record as provisional
		nmr.setGroupNameString(ali.getA().getGroup().getName());
		logger.info(
		        "recomputeNewRecords identified athlete={} liftNo={} recordFederation={} ageGrp={} recordLift={} recordValue={}",
		        nmr.getAthleteName(), ali.getLiftNo(), nmr.getRecordFederation(), nmr.getAgeGrp(), nmr.getRecordLift(), nmr.getRecordValue());
		return nmr;
	}

	/**
	 * Find all distinct federations
	 *
	 * @return the list of federations
	 */
	private static String buildActiveFilterClause(String activeFilter) {
		if ("ALL".equals(activeFilter)) {
			return "1=1";
		} else if ("INACTIVE".equals(activeFilter)) {
			return "rec.active = false";
		} else {
			return "(rec.active IS NULL OR rec.active = true)";
		}
	}

	public static List<String> findDistinctFederations() {
		return findDistinctFederations("ACTIVE");
	}

	public static List<String> findDistinctFederations(String activeFilter) {
		String clause = buildActiveFilterClause(activeFilter);
		return JPAService.runInTransaction(em -> {
			return em.createQuery(
			        "SELECT DISTINCT rec.recordFederation FROM RecordEvent rec WHERE rec.recordFederation IS NOT NULL AND " + clause + " ORDER BY rec.recordFederation",
			        String.class)
			        .getResultList();
		});
	}

	/**
	 * Find all distinct record names
	 *
	 * @return the list of record names
	 */
	public static List<String> findDistinctRecordNames() {
		return JPAService.runInTransaction(em -> {
			return em.createQuery(
			        "SELECT DISTINCT rec.recordName FROM RecordEvent rec "
			        + "WHERE rec.recordName IS NOT NULL "
			        + "AND rec.recordFederation IS NOT NULL "
			        + "AND rec.recordFederation <> 'Personal' "
			        + "AND NOT (rec.recordFederation LIKE 'Personal:%') "
			        + "AND (rec.active IS NULL OR rec.active = true) ORDER BY rec.recordName",
			        String.class)
			        .getResultList();
		});
	}

	public static List<String> findDistinctRecordNames(String federation, String ageGroup) {
		return findDistinctRecordNames(federation, ageGroup, "ACTIVE");
	}

	public static List<String> findDistinctRecordNames(String federation, String ageGroup, String activeFilter) {
		if (federation == null || federation.isBlank()) {
			return List.of();
		}
		String clause = buildActiveFilterClause(activeFilter);
		return JPAService.runInTransaction(em -> {
			StringBuilder queryBuilder = new StringBuilder(
			        "SELECT DISTINCT rec.recordName FROM RecordEvent rec WHERE rec.recordName IS NOT NULL AND rec.recordFederation = :federation AND " + clause);
			if (ageGroup != null && !ageGroup.isBlank()) {
				queryBuilder.append(" AND rec.ageGrp = :ageGroup");
			}
			queryBuilder.append(" ORDER BY rec.recordName");

			Query query = em.createQuery(queryBuilder.toString(), String.class);
			query.setParameter("federation", federation);
			if (ageGroup != null && !ageGroup.isBlank()) {
				query.setParameter("ageGroup", ageGroup);
			}

			@SuppressWarnings("unchecked")
			List<String> resultList = query.getResultList();
			return resultList;
		});
	}

	/**
	 * Find all distinct age groups
	 *
	 * @return the list of age groups
	 */
	public static List<String> findDistinctAgeGroups() {
		return JPAService.runInTransaction(em -> {
			return em.createQuery(
			        "SELECT DISTINCT rec.ageGrp FROM RecordEvent rec WHERE rec.ageGrp IS NOT NULL AND (rec.active IS NULL OR rec.active = true) ORDER BY rec.ageGrp",
			        String.class)
			        .getResultList();
		});
	}

	public static List<String> findDistinctAgeGroups(String federation, String recordName) {
		return findDistinctAgeGroups(federation, recordName, "ACTIVE");
	}

	public static List<String> findDistinctAgeGroups(String federation, String recordName, String activeFilter) {
		if (federation == null || federation.isBlank()) {
			return List.of();
		}
		String clause = buildActiveFilterClause(activeFilter);
		return JPAService.runInTransaction(em -> {
			StringBuilder queryBuilder = new StringBuilder(
			        "SELECT DISTINCT rec.ageGrp FROM RecordEvent rec WHERE rec.ageGrp IS NOT NULL AND rec.recordFederation = :federation AND " + clause);
			if (recordName != null && !recordName.isBlank()) {
				queryBuilder.append(" AND rec.recordName = :recordName");
			}
			queryBuilder.append(" ORDER BY rec.ageGrp");

			Query query = em.createQuery(queryBuilder.toString(), String.class);
			query.setParameter("federation", federation);
			if (recordName != null && !recordName.isBlank()) {
				query.setParameter("recordName", recordName);
			}

			@SuppressWarnings("unchecked")
			List<String> resultList = query.getResultList();
			return resultList;
		});
	}

	/**
	 * Set active status for all records matching the given record set (federation + recordName + ageGrp).
	 * This is used to activate or deactivate entire record sets.
	 * Inactive records behave as if they had never been loaded.
	 *
	 * @param recordFederation the federation
	 * @param recordName       the record name
	 * @param ageGrp           the age group
	 * @param active           true to activate, false to deactivate
	 */
	public static void setActiveForRecordSet(String recordFederation, String recordName, String ageGrp, boolean active) {
		JPAService.runInTransaction(em -> {
			Query q = em.createQuery("UPDATE RecordEvent a SET a.active = :active WHERE "
			        + "a.recordFederation = :rf "
			        + "AND a.recordName = :rn "
			        + "AND a.ageGrp = :ag ");
			q.setParameter("active", active);
			q.setParameter("rf", recordFederation);
			q.setParameter("rn", recordName);
			q.setParameter("ag", ageGrp);
			int updated = q.executeUpdate();
			logger.info("{} {} record entries for {} {} {}", active ? "activated" : "deactivated", updated, recordFederation, recordName, ageGrp);
			return null;
		});
	}

	/**
	 * Set active status for ALL record events.
	 *
	 * @param active true to activate all, false to deactivate all
	 */
	public static void setActiveForAll(boolean active) {
		JPAService.runInTransaction(em -> {
			Query q = em.createQuery("UPDATE RecordEvent a SET a.active = :active");
			q.setParameter("active", active);
			int updated = q.executeUpdate();
			logger.info("{} all {} record entries", active ? "activated" : "deactivated", updated);
			return null;
		});
	}

	/**
	 * Comprehensive filtering method that supports all filters from RecordContent. This ensures consistency between grid display and export functionality.
	 * 
	 * @param federation           Filter by federation (null for no filter)
	 * @param ageGroup             Filter by age group (null for no filter)
	 * @param gender               Filter by gender (null for no filter)
	 * @param nameFilter           Filter by record name or athlete name (null for no filter)
	 * @param provisionalFilter    Filter by provisional status (null for ALL)
	 * @param currentHistoryFilter Filter by current/history (null for ALL)
	 * @param session              Filter to current session
	 * @return Filtered and sorted list of records
	 */
	public static List<RecordEvent> findWithFilters(
	        String federation,
	        String recordName,
	        String ageGroup,
	        Gender gender,
	        String nameFilter,
	        String provisionalFilter, // "ALL", "PROVISIONAL", "OFFICIAL"
	        String currentHistoryFilter, // "CURRENT", "HISTORY"
	        String session) {
		return findWithFilters(federation, recordName, ageGroup, gender, nameFilter, provisionalFilter, currentHistoryFilter, session, "ACTIVE");
	}

	/**
	 * Find records with the full set of filters including active/inactive state.
	 *
	 * @param activeFilter "ACTIVE" (default) — only active records, "INACTIVE" — only inactive, "ALL" — no active filter
	 */
	public static List<RecordEvent> findWithFilters(
	        String federation,
	        String recordName,
	        String ageGroup,
	        Gender gender,
	        String nameFilter,
	        String provisionalFilter, // "ALL", "PROVISIONAL", "OFFICIAL"
	        String currentHistoryFilter, // "CURRENT", "HISTORY"
	        String session,
	        String activeFilter) {
		return findWithFilters(federation, recordName, ageGroup, gender, nameFilter, provisionalFilter,
		        currentHistoryFilter, session, activeFilter, false);
	}

	/**
	 * Find records with the full set of filters, including the independent "this competition only"
	 * time-range axis.
	 *
	 * <p>
	 * The three filtering axes are independent of each other:
	 * <ul>
	 * <li>approval status (via {@code provisionalFilter}: ALL / PROVISIONAL / OFFICIAL)</li>
	 * <li>time range (via {@code thisCompetitionOnly}: restrict to records set in the current
	 * competition)</li>
	 * <li>historical data (via {@code currentHistoryFilter}: CURRENT keeps only the best record per
	 * key, HISTORY keeps superseded records as well)</li>
	 * </ul>
	 *
	 * @param thisCompetitionOnly when {@code true}, keep only records whose date falls within the
	 *                            current competition; the event name is used only when no competition
	 *                            date is configured; applied before the current/history grouping
	 */
	public static List<RecordEvent> findWithFilters(
	        String federation,
	        String recordName,
	        String ageGroup,
	        Gender gender,
	        String nameFilter,
	        String provisionalFilter, // "ALL", "PROVISIONAL", "OFFICIAL"
	        String currentHistoryFilter, // "CURRENT", "HISTORY"
	        String session,
	        String activeFilter,
	        boolean thisCompetitionOnly) {
		String effectiveCurrentHistoryFilter = normalizeCurrentHistoryFilter(provisionalFilter, currentHistoryFilter);
		@SuppressWarnings("unchecked")
		List<RecordEvent> allResults = JPAService.runInTransaction(em -> {
			// Base query — active filter applied immediately
			String activeClause;
			if ("INACTIVE".equals(activeFilter)) {
				activeClause = "rec.active = false";
			} else if ("ALL".equals(activeFilter)) {
				activeClause = "1=1";
			} else {
				// Default: ACTIVE (treat null as active for backward compatibility)
				activeClause = "(rec.active IS NULL OR rec.active = true)";
			}
			StringBuilder queryBuilder = new StringBuilder("SELECT rec FROM RecordEvent rec WHERE " + activeClause);
			List<String> parameters = new ArrayList<>();

			// Federation filter
			if (federation != null && !federation.isEmpty()) {
				queryBuilder.append(" AND rec.recordFederation = :federation");
				parameters.add("federation");
			}

			// Record name filter
			if (recordName != null && !recordName.isEmpty()) {
				queryBuilder.append(" AND rec.recordName = :recordName");
				parameters.add("recordName");
			}

			// Age group filter
			if (ageGroup != null && !ageGroup.isEmpty()) {
				queryBuilder.append(" AND rec.ageGrp = :ageGroup");
				parameters.add("ageGroup");
			}

			// Gender filter
			if (gender != null) {
				queryBuilder.append(" AND rec.gender = :gender");
				parameters.add("gender");
			}

			// Name filter (search in both record name and athlete name)
			if (nameFilter != null && !nameFilter.trim().isEmpty()) {
				queryBuilder.append(" AND (LOWER(rec.recordName) LIKE :nameFilter OR LOWER(rec.athleteName) LIKE :nameFilter)");
				parameters.add("nameFilter");
			}

			// Provisional filter
			if (provisionalFilter != null && !"ALL".equals(provisionalFilter)) {
				if ("PROVISIONAL".equals(provisionalFilter)) {
					if (session == null) {
						queryBuilder.append(" AND (rec.groupNameString IS NOT NULL AND rec.groupNameString != '')");
					} else {
						queryBuilder.append(" AND (rec.groupNameString IS NOT NULL AND rec.groupNameString LIKE :session)");
						parameters.add("session");
					}
				} else if ("OFFICIAL".equals(provisionalFilter)) {
					queryBuilder.append(" AND (rec.groupNameString IS NULL OR rec.groupNameString = '')");
				}
			}

			// Add ordering - category information before lift type
			queryBuilder.append(
			        " ORDER BY rec.recordFederation, rec.recordName, rec.gender, rec.ageGrpUpper, rec.ageGrpLower, rec.bwCatUpper ASC NULLS LAST, rec.recordLift, rec.recordValue");

			Query query = em.createQuery(queryBuilder.toString());

			// Set parameters
			if (parameters.contains("federation")) {
				query.setParameter("federation", federation);
			}
			if (parameters.contains("recordName")) {
				query.setParameter("recordName", recordName);
			}
			if (parameters.contains("ageGroup")) {
				query.setParameter("ageGroup", ageGroup);
			}
			if (parameters.contains("gender")) {
				query.setParameter("gender", gender);
			}
			if (parameters.contains("nameFilter")) {
				query.setParameter("nameFilter", "%" + nameFilter.toLowerCase() + "%");
			}
			if (parameters.contains("session")) {
				query.setParameter("session", session);
			}

			List<RecordEvent> queryResults;
			queryResults = query.getResultList();
			return queryResults;
		});

		allResults.sort(RecordRepository::compareGridOrder);

		// logger.debug("findWithFilters fetched {} records (federation={}, ageGroup={}, gender={}, nameFilter={}, provisional={}, currentHistory={})", //$NON-NLS-1$
		//         allResults.size(), federation, ageGroup, gender, nameFilter, provisionalFilter, currentHistoryFilter);
		// logger.debug(LoggerUtils.whereFrom());

		// Time-range axis: restrict to the current competition before the current/history grouping.
		// This is independent of approval status and of current/history.
		List<RecordEvent> scopedResults = allResults;
		if (thisCompetitionOnly) {
			Competition competition = Competition.getCurrent();
			String currentCompetitionName = competition != null ? competition.getCompetitionName() : null;
			LocalDate competitionDate = competition != null ? competition.getCompetitionDate() : null;
			LocalDate competitionEndDate = competition != null ? competition.getCompetitionEndDate() : null;
			scopedResults = allResults.stream()
			        .filter(r -> RecordFilter.isCurrentCompetitionRecord(r, currentCompetitionName,
			                competitionDate, competitionEndDate))
			        .collect(Collectors.toList());
		}

		// Historical-data axis: CURRENT keeps only the best (highest recordValue) record per key,
		// HISTORY (or null) keeps superseded records as well.
		if ("CURRENT".equals(effectiveCurrentHistoryFilter)) {
			return scopedResults.stream()
			        .collect(Collectors.groupingBy(
			                RecordEvent::getKey,
			                Collectors.collectingAndThen(
			                        Collectors.maxBy((r1, r2) -> Double.compare(r1.getRecordValue(), r2.getRecordValue())),
			                        record -> record.orElseThrow(() -> new IllegalStateException("No record found")))))
			        .values()
			        .stream()
			        .sorted(RecordRepository::compareGridOrder)
			        .collect(Collectors.toList());
		}

		// For HISTORY or null, return the (possibly competition-scoped) results as-is
		return scopedResults;
	}

	private static int compareGridOrder(RecordEvent left, RecordEvent right) {
		int fedComp = ObjectUtils.compare(left.getRecordFederation(), right.getRecordFederation());
		if (fedComp != 0) {
			return fedComp;
		}

		int nameComp = ObjectUtils.compare(left.getRecordName(), right.getRecordName());
		if (nameComp != 0) {
			return nameComp;
		}

		int genderComp = ObjectUtils.compare(left.getGender(), right.getGender());
		if (genderComp != 0) {
			return genderComp;
		}

		int ageGroupComp = ObjectUtils.compare(left.getAgeGrp(), right.getAgeGrp());
		if (ageGroupComp != 0) {
			return ageGroupComp;
		}

		int bwComp = ObjectUtils.compare(left.getBwCatUpperForSort(), right.getBwCatUpperForSort(), true);
		if (bwComp != 0) {
			return bwComp;
		}

		int liftComp = ObjectUtils.compare(left.getRecordLift(), right.getRecordLift());
		if (liftComp != 0) {
			return liftComp;
		}

		int ageUpperComp = ObjectUtils.compare(left.getAgeGrpUpper(), right.getAgeGrpUpper());
		if (ageUpperComp != 0) {
			return ageUpperComp;
		}

		int ageLowerComp = ObjectUtils.compare(left.getAgeGrpLower(), right.getAgeGrpLower());
		if (ageLowerComp != 0) {
			return ageLowerComp;
		}

		return ObjectUtils.compare(left.getRecordValue(), right.getRecordValue());
	}

	public static String normalizeCurrentHistoryFilter(String provisionalFilter, String currentHistoryFilter) {
		return currentHistoryFilter;
	}

	private static void appendLogicalKeyConditions(StringBuilder queryBuilder, Map<String, Object> parameters, RecordEvent record) {
		appendEqualityCondition(queryBuilder, parameters, "rec.recordFederation", "recordFederation", record.getRecordFederation());
		appendEqualityCondition(queryBuilder, parameters, "rec.recordName", "recordName", record.getRecordName());
		appendEqualityCondition(queryBuilder, parameters, "rec.gender", "gender", record.getGender());
		appendEqualityCondition(queryBuilder, parameters, "rec.recordLift", "recordLift", record.getRecordLift());
		appendEqualityCondition(queryBuilder, parameters, "rec.ageGrpLower", "ageGrpLower", record.getAgeGrpLower());
		appendEqualityCondition(queryBuilder, parameters, "rec.ageGrpUpper", "ageGrpUpper", record.getAgeGrpUpper());
		appendEqualityCondition(queryBuilder, parameters, "rec.bwCatLower", "bwCatLower", record.getBwCatLower());
		appendEqualityCondition(queryBuilder, parameters, "rec.bwCatUpper", "bwCatUpper", record.getBwCatUpper());
	}

	private static void appendEqualityCondition(
	        StringBuilder queryBuilder,
	        Map<String, Object> parameters,
	        String fieldName,
	        String parameterName,
	        Object value) {
		if (value == null) {
			queryBuilder.append(" AND ").append(fieldName).append(" IS NULL");
		} else {
			queryBuilder.append(" AND ").append(fieldName).append(" = :").append(parameterName);
			parameters.put(parameterName, value);
		}
	}

}
