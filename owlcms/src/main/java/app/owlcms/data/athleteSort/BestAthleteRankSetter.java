package app.owlcms.data.athleteSort;

import app.owlcms.data.athlete.EligibleForIndividualRankingStatus;
import app.owlcms.data.athlete.Gender;
import app.owlcms.spreadsheet.PAthlete;

/** Assigns ranks to an already sorted population, counting each athlete once. */
final class BestAthleteRankSetter {
	private Gender previousGender;
	private Long previousAthleteId;
	private int nextRank;
	private int previousEligibleRank;

	void assign(PAthlete athlete, EligibleForIndividualRankingStatus status, double score) {
		if (athlete.getGender() != previousGender) {
			nextRank = 0;
			previousAthleteId = null;
			previousEligibleRank = 0;
		}
		if (!athlete.getId().equals(previousAthleteId)) {
			previousEligibleRank = 0;
		}
		int rank;
		if (status == EligibleForIndividualRankingStatus.DNF_NO_TOTAL) {
			rank = 0;
		} else if (status == EligibleForIndividualRankingStatus.DNF_INSUFFICIENT_TOTAL) {
			rank = -1;
		} else if (status != EligibleForIndividualRankingStatus.ELIGIBLE) {
			rank = -1;
		} else if (score <= 0) {
			rank = 0;
		} else if (previousEligibleRank > 0) {
			rank = previousEligibleRank;
		} else {
			rank = ++nextRank;
			previousEligibleRank = rank;
		}
		athlete.setBestAthleteRank(rank);
		previousGender = athlete.getGender();
		previousAthleteId = athlete.getId();
	}
}
