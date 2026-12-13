package app.owlcms.data.athleteSort;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import javax.persistence.EntityManager;
import javax.persistence.LockModeType;
import javax.persistence.NoResultException;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import app.owlcms.data.agegroup.Championship;
import app.owlcms.data.athlete.Athlete;
import app.owlcms.data.athlete.EligibleForIndividualRankingStatus;
import app.owlcms.data.athlete.Gender;
import app.owlcms.data.category.Participation;
import app.owlcms.data.jpa.JPAService;
import app.owlcms.spreadsheet.JXLSWorkbookStreamSource;
import app.owlcms.spreadsheet.PAthlete;

/**
 * Writes official championship ranks. Report builders only rank private PAthletes.
 */
public final class BestAthleteRankingService {
	private static final Logger logger = LoggerFactory.getLogger(BestAthleteRankingService.class);

	public record Scope(String championship, Gender gender) {}

	public record Inputs(Set<Scope> scopes, List<Long> categories, List<String> lifts, Double bodyWeight,
	        String birthDate, Long groupId, boolean done, EligibleForIndividualRankingStatus eligibility) {}

	private BestAthleteRankingService() {}

	public static Set<Scope> scopes(Athlete athlete) {
		Set<Scope> scopes = new HashSet<>();
		if (athlete != null && athlete.getGender() != null) {
			for (Participation participation : athlete.getParticipations()) {
				Championship championship = participation.getCategory().getAgeGroup().getChampionship();
				if (!championship.isCompetitionTemplate()) {
					scopes.add(new Scope(championship.getName(), athlete.getGender()));
				}
			}
		}
		return scopes;
	}

	public static Inputs inputs(Athlete athlete) {
		if (athlete == null) {
			return null;
		}
		List<String> lifts = new ArrayList<>();
		lifts.add(athlete.getSnatch1ActualLift());
		lifts.add(athlete.getSnatch2ActualLift());
		lifts.add(athlete.getSnatch3ActualLift());
		lifts.add(athlete.getCleanJerk1ActualLift());
		lifts.add(athlete.getCleanJerk2ActualLift());
		lifts.add(athlete.getCleanJerk3ActualLift());
		return new Inputs(scopes(athlete),
		        athlete.getParticipations().stream().map(p -> p.getCategory().getId()).sorted().toList(),
		        lifts, athlete.getBodyWeight(), athlete.getIsoBirthDate(),
		        athlete.getGroup() != null ? athlete.getGroup().getId() : null,
		        athlete.isDone(), athlete.getEffectiveIndividualEligibilityStatus());
	}

	/** Do not let a detached athlete save restore an older cached rank. */
	public static void preserveRanks(Athlete current, Athlete incoming) {
		for (Participation target : incoming.getParticipations()) {
			int rank = 0;
			if (current != null) {
				for (Participation source : current.getParticipations()) {
					if (Objects.equals(source.getCategory().getId(), target.getCategory().getId())) {
						rank = source.getBestAthleteRank();
						break;
					}
				}
			}
			target.setBestAthleteRank(rank);
		}
	}

	public static void recomputeAll() {
		JPAService.runInTransaction(em -> {
			recomputeAll(em);
			return null;
		});
	}

	public static void recomputeAll(EntityManager em) {
		List<Object[]> rows = em.createQuery(
		        "select distinct ag.championshipName, a.gender from Participation p"
		                + " join p.athlete a join p.category c join c.ageGroup ag"
		                + " where a.gender is not null",
		        Object[].class).getResultList();
		Set<Scope> scopes = new HashSet<>();
		for (Object[] row : rows) {
			String championshipName = (String) row[0];
			Gender gender = (Gender) row[1];
			Championship championship = Championship.of(championshipName);
			if (!championship.isCompetitionTemplate()) {
				scopes.add(new Scope(championship.getName(), gender));
			}
		}
		recompute(em, scopes);
	}

	public static void recompute(EntityManager em, Set<Scope> scopes) {
		if (scopes == null || scopes.isEmpty()) {
			return;
		}
		long t0 = System.currentTimeMillis();
		List<Scope> sortedScopes = scopes.stream()
		        .sorted(Comparator.comparing(Scope::championship).thenComparing(Scope::gender))
		        .toList();
		List<String> championshipNames = sortedScopes.stream()
		        .map(Scope::championship)
		        .distinct()
		        .toList();
		Set<Gender> genders = sortedScopes.stream()
		        .map(Scope::gender)
		        .collect(Collectors.toSet());

		// Lock and load all needed championships in deterministic name order in a single query.
		List<Championship> lockedChampionships = em.createQuery(
		        "select c from Championship c where c.name in :names order by c.name", Championship.class)
		        .setParameter("names", championshipNames)
		        .setLockMode(LockModeType.PESSIMISTIC_WRITE)
		        .getResultList();
		Map<String, Championship> championshipsByName = new HashMap<>(lockedChampionships.size() * 2);
		for (Championship championship : lockedChampionships) {
			championshipsByName.put(championship.getName(), championship);
		}
		for (String name : championshipNames) {
			if (!championshipsByName.containsKey(name)) {
				throw new NoResultException("No Championship found for name: " + name);
			}
		}

		// Load all participations for the requested championships and genders in a single query.
		List<Participation> allParticipations = em.createQuery(
		        "select p from Participation p join fetch p.athlete a left join fetch a.group g join fetch p.category c"
		                + " join fetch c.ageGroup ag where ag.championshipName in :names and a.gender in :genders",
		        Participation.class)
		        .setParameter("names", championshipNames)
		        .setParameter("genders", genders)
		        .getResultList();
		Map<Scope, List<Participation>> participationsByScope = new HashMap<>(sortedScopes.size() * 2);
		for (Participation participation : allParticipations) {
			Scope key = new Scope(participation.getCategory().getAgeGroup().getChampionshipName(),
			        participation.getAthlete().getGender());
			if (scopes.contains(key)) {
				participationsByScope.computeIfAbsent(key, k -> new ArrayList<>()).add(participation);
			}
		}
		long t1 = System.currentTimeMillis();

		// Presentation flags belong to reporting, not the stored live ranking.
		boolean hideInterim = JXLSWorkbookStreamSource.isNoInterimScoresInResults();
		JXLSWorkbookStreamSource.setNoInterimScoresInResults(false);
		int updatedCount = 0;
		try {
			for (Scope scope : sortedScopes) {
				Championship championship = championshipsByName.get(scope.championship());
				List<Participation> participations = participationsByScope.getOrDefault(scope, List.of());
				List<PAthlete> candidates = new ArrayList<>();
				Map<Participation, Integer> targetRanks = new IdentityHashMap<>(participations.size() * 2);
				for (Participation participation : participations) {
					targetRanks.put(participation, 0);
					Athlete athlete = participation.getAthlete();
					if (athlete.getGroup() != null && athlete.getBodyWeight() != null && athlete.getBodyWeight() > 0.1) {
						candidates.add(new PAthlete(participation));
					}
				}
				AthleteSorter.assignBestAthleteRanks(candidates, championship.getEffectiveBestAthleteScoringSystem());
				for (PAthlete candidate : candidates) {
					targetRanks.put(candidate._getOriginalParticipation(), candidate.getBestAthleteRank());
				}
				for (Participation participation : participations) {
					int newRank = targetRanks.getOrDefault(participation, 0);
					if (participation.getBestAthleteRank() != newRank) {
						participation.setBestAthleteRank(newRank);
						updatedCount++;
					}
				}
			}
		} finally {
			JXLSWorkbookStreamSource.setNoInterimScoresInResults(hideInterim);
		}
		long t2 = System.currentTimeMillis();
		if (sortedScopes.size() > 2) {
			logger.info("BestAthleteRankingService.recompute scopes={} participations={} updated={} query={}ms sort={}ms total={}ms",
			        sortedScopes.size(), allParticipations.size(), updatedCount, t1 - t0, t2 - t1, t2 - t0);
		}
	}
}
