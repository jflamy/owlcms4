package app.owlcms.data.athlete;

import java.util.Objects;

/**
 * The columns owned by metadata editing, which remains possible while the athlete's session is in progress. Lifting
 * saves preserve these values without normalizing legacy rows.
 */
public record AthleteMetadata(String firstName, String lastName, String team, String federationCodes,
        boolean eligibleForIndividualRanking, EligibleForIndividualRankingStatus individualEligibilityStatus,
        boolean extraTime) {

	public static AthleteMetadata from(Athlete athlete) {
		return Objects.requireNonNull(athlete).metadata();
	}

	public void copyTo(Athlete athlete) {
		Objects.requireNonNull(athlete).applyMetadata(this);
	}
}
