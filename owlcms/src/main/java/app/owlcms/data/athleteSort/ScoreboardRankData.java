package app.owlcms.data.athleteSort;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import app.owlcms.data.agegroup.Championship;
import app.owlcms.data.athlete.Athlete;
import app.owlcms.data.athlete.EligibleForIndividualRankingStatus;
import app.owlcms.data.category.Category;
import app.owlcms.data.category.Participation;
import app.owlcms.i18n.Translator;

/** Shared medal and best-athlete values for displays and exported displayInfo. */
public final class ScoreboardRankData {
	public enum DeltaMode {
		NONE,
		PREVIOUS_RANK,
		LEADER
	}

	public record Columns(boolean medalScore, boolean liftRanks, boolean legacyTotalRank,
	        boolean bestScore, boolean bestRank, Set<Ranking> medalSystems, Set<Ranking> bestSystems) {}

	private ScoreboardRankData() {}

	public static DeltaMode deltaMode(boolean showKgDelta, boolean showKgLeader) {
		if (showKgLeader) {
			return DeltaMode.LEADER;
		}
		return showKgDelta ? DeltaMode.PREVIOUS_RANK : DeltaMode.NONE;
	}

	public static Double leaderScore(List<Athlete> categoryAthletes) {
		if (categoryAthletes == null || categoryAthletes.isEmpty()) {
			return null;
		}
		for (Athlete candidate : categoryAthletes) {
			if (candidate == null) {
				continue;
			}
			Participation participation = candidate.getMainRankings();
			if (participation != null && participation.getCategoryScoreRank() == 1) {
				Double score = participation.getCategoryScore();
				if (score != null && score > 0.001) {
					return score;
				}
			}
		}
		return null;
	}

	public static Double leaderScore(Athlete athlete, Map<String, List<Athlete>> medalsByCategory,
	        List<Athlete> fallbackAthletes) {
		Category category = athlete != null ? athlete.getCategory() : null;
		if (category == null) {
			return null;
		}
		if (medalsByCategory != null) {
			List<Athlete> categoryAthletes = medalsByCategory.get(category.getCode());
			if (categoryAthletes == null) {
				categoryAthletes = medalsByCategory.get(category.getComputedCode());
			}
			Double score = leaderScore(categoryAthletes);
			if (score != null) {
				return score;
			}
		}
		if (fallbackAthletes != null) {
			for (Athlete candidate : fallbackAthletes) {
				if (candidate == null || candidate.getCategory() == null
				        || !candidate.getCategory().sameAs(category)) {
					continue;
				}
				Participation participation = candidate.getMainRankings();
				if (participation != null && participation.getCategoryScoreRank() == 1) {
					Double score = participation.getCategoryScore();
					if (score != null && score > 0.001) {
						return score;
					}
				}
			}
		}
		return null;
	}

	public static Columns columns(Collection<Championship> championships, boolean bestScore,
	        boolean bestRank, boolean hideBestRank) {
		Set<Ranking> medals = championships.stream().filter(Objects::nonNull)
		        .map(Championship::getScoringSystem).filter(s -> s != Ranking.TOTAL).collect(Collectors.toSet());
		Set<Ranking> best = championships.stream().filter(Objects::nonNull)
		        .map(Championship::getBestAthleteScoringSystem).collect(Collectors.toSet());
		boolean total = championships.stream().filter(Objects::nonNull)
		        .anyMatch(c -> c.getScoringSystem() == Ranking.TOTAL);
		// Snatch/C&J rank columns follow the medal policy of the displayed championships: shown only when at
		// least one of them awards lift medals. A score medal system forces a Total-only policy, so
		// score-medal championships never show them.
		boolean liftRanks = championships.stream().filter(Objects::nonNull)
		        .anyMatch(Championship::isSnatchCJTotalMedals);
		return new Columns(!medals.isEmpty(), liftRanks, medals.isEmpty() || total,
		        bestScore, bestRank && !hideBestRank, medals, best);
	}

	public static String title(Set<Ranking> systems, Locale locale) {
		return systems.size() == 1 ? Translator.translate("Ranking." + systems.iterator().next().name(), locale)
		        : Translator.translate("Score", locale);
	}

	public static String deltaTitle(DeltaMode deltaMode, Locale locale) {
		if (deltaMode == null || deltaMode == DeltaMode.NONE) {
			return "";
		}
		return Translator.translate(deltaMode == DeltaMode.LEADER ? "Scoreboard.DeltaTop" : "Scoreboard.DeltaUp",
		        locale);
	}

	/** Body weight for the optional scoreboard column (feature switch displayBodyWeight). */
	public static String bodyWeight(Athlete athlete, Locale locale) {
		Double bodyWeight = athlete.getBodyWeight();
		return bodyWeight != null ? String.format(locale, "%.2f", bodyWeight) : "";
	}

	public static Map<String, String> fields(Athlete athlete, Locale locale, boolean highlightMedals) {
		athlete.getCategory();
		Participation participation = Objects.requireNonNull(athlete.getMainRankings(),
		        "Scoreboard ranks require a participation");
		Map<String, String> fields = new LinkedHashMap<>();
		int medalRank = participation.getCategoryScoreRank();
		Ranking medalSystem = participation.getCategory() != null
		        && participation.getCategory().getAgeGroup() != null
		        ? participation.getCategory().getAgeGroup().getComputedScoringSystem()
		        : athlete.getComputedScoringSystem();
		boolean weightMedals = medalSystem == Ranking.TOTAL;
		fields.put("snatchRank", formatRank(athlete, participation.getSnatchRank(), Ranking.SNATCH,
		        participation.getCategory(), locale));
		fields.put("cleanJerkRank", formatRank(athlete, participation.getCleanJerkRank(), Ranking.CLEANJERK,
		        participation.getCategory(), locale));
		fields.put("totalRank", formatRank(athlete, participation.getTotalRank(), Ranking.TOTAL,
		        participation.getCategory(), locale));
		fields.put("medalRank", formatRank(athlete, medalRank, Ranking.CATEGORY_SCORE,
		        participation.getCategory(), locale));
		fields.put("age", athlete.getAge() != null ? athlete.getAge().toString() : "");
		Double rawMedalScore = participation.getCategoryScore();
		double medalScoreValue = rawMedalScore != null ? rawMedalScore : 0.0D;
		String medalScore = weightMedals ? "" : score(medalScoreValue, locale);
		boolean showDeltas = !weightMedals && medalRank > 1 && medalScoreValue > 0.001;
		String medalKgTop = showDeltas ? kgDelta(participation.getCategoryScoreKgTop()) : "";
		String medalKgUp = showDeltas ? kgDelta(participation.getCategoryScoreKgDelta()) : "";
		fields.put("medalScore", medalScore);
		fields.put("medalKgTop", medalKgTop);
		fields.put("medalKgUp", medalKgUp);
		fields.put("medalKgDelta", medalKgTop);
		fields.put("medalHighlight", highlightMedals && athlete.getMedalPolicy().includesTotal()
		        && AthleteSorter.isMedalist(athlete, Ranking.CATEGORY_SCORE) ? "medal" + medalRank : "");
		Ranking bestSystem = participation.getCategory().getAgeGroup().getChampionship()
		        .getEffectiveBestAthleteScoringSystem();
		fields.put("sinclair", score(Ranking.getRankingValue(athlete, bestSystem), locale));
		fields.put("sinclairRank", formatRank(athlete, athlete.getBestLifterRank(), bestSystem,
		        participation.getCategory(), locale));
		return fields;
	}

	public static Map<String, String> fields(Athlete athlete, Locale locale, boolean highlightMedals,
	        boolean showKgDelta) {
		Map<String, String> fields = fields(athlete, locale, highlightMedals);
		fields.put("medalKgDelta", showKgDelta ? fields.get("medalKgUp") : "");
		return fields;
	}

	public static Map<String, String> fields(Athlete athlete, Locale locale, boolean highlightMedals,
	        DeltaMode deltaMode, Double leaderScore) {
		Map<String, String> fields = fields(athlete, locale, highlightMedals);
		fields.put("medalKgDelta", deltaMode == DeltaMode.PREVIOUS_RANK
		        ? fields.get("medalKgUp")
		        : deltaMode == DeltaMode.LEADER ? fields.get("medalKgTop") : "");
		return fields;
	}

	public static String ineligibleRankLabel(EligibleForIndividualRankingStatus eligibilityStatus,
	        boolean totalRanking, Locale locale) {
		if (eligibilityStatus == null) {
			return Translator.translate("Results.Extra/Invited", locale);
		}
		if (eligibilityStatus.isDisqualification()) {
			return translateOrDefault("Results.DSQ", "DSQ", locale);
		}
		return switch (eligibilityStatus) {
			case OOC_QUALIFICATION -> totalRanking
			        ? translateOrDefault("Results.DNQ", "DNQ", locale)
			        : Translator.translate("Results.Extra/Invited", locale);
			case OOC_INVITED -> translateOrDefault("Results.Guest", "Guest", locale);
			case OOC_ADMINISTRATIVE, OOC_DID_NOT_MAKE_WEIGHT, OOC_OUT_OF_AGE_RANGE, OOC_OTHER ->
			        translateOrDefault("Results.Extra", "NC", locale);
			default -> Translator.translate("Results.Extra/Invited", locale);
		};
	}

	public static Object formatExcelRank(Athlete athlete, Integer rank, Ranking ranking, Category category,
	        Locale locale) {
		if (rank == null) {
			return "";
		}
		if (rank > 0) {
			return rank;
		}
		return formatRank(athlete, rank, ranking, category, "", locale);
	}

	public static String formatRank(Athlete athlete, Integer rank, Ranking ranking, Category category,
	        Locale locale) {
		return formatRank(athlete, rank, ranking, category, "-", locale);
	}

	public static String formatRank(Athlete athlete, Integer rank, Ranking ranking, Category category,
	        String inProgressLabel, Locale locale) {
		if (rank == null) {
			return inProgressLabel;
		}
		if (rank == 0) {
			return isRankFinishedWithZero(athlete, ranking)
			        ? translateOrDefault("Results.DNF", inProgressLabel, locale)
			        : inProgressLabel;
		}
		if (rank < 0) {
			EligibleForIndividualRankingStatus eligibilityStatus = athlete != null
			        ? AthleteSorter.getEffectiveIndividualEligibilityStatus(athlete, category)
			        : null;
			return ineligibleRankLabel(eligibilityStatus, isTotalRanking(ranking), locale);
		}
		return rank.toString();
	}

	public static String formatRank(Integer rank, EligibleForIndividualRankingStatus eligibilityStatus,
	        boolean totalRanking, Locale locale) {
		if (rank == null || rank == 0) {
			return "-";
		}
		if (rank < 0) {
			return ineligibleRankLabel(eligibilityStatus, totalRanking, locale);
		}
		return rank.toString();
	}

	private static boolean isTotalRanking(Ranking ranking) {
		return ranking != null && ranking != Ranking.SNATCH && ranking != Ranking.CLEANJERK;
	}

	private static boolean isRankFinishedWithZero(Athlete athlete, Ranking ranking) {
		if (athlete == null || ranking == null || athlete.getActuallyAttemptedLifts() <= 0) {
			return false;
		}
		boolean snatchedOut = athlete.getSnatchAttemptsDone() >= 3
		        && (athlete.getBestSnatch() == null || athlete.getBestSnatch() <= 0);
		return switch (ranking) {
			case SNATCH -> athlete.getSnatchAttemptsDone() >= 3 || athlete.isDone(null);
			case CLEANJERK -> athlete.isDone(null);
			default -> athlete.isDone(null) || snatchedOut;
		};
	}

	private static String translateOrDefault(String key, String fallback, Locale locale) {
		String translated = Translator.translateOrElseNull(key, locale);
		return translated != null && !translated.isBlank() ? translated : fallback;
	}

	private static String score(double score, Locale locale) {
		return score > 0.001 ? String.format(locale, "%.3f", score) : "-";
	}

	private static String kgDelta(int kgDelta) {
		return kgDelta > 0 ? "+" + kgDelta : "";
	}
}
