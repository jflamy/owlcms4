package app.owlcms.data.athlete;

import java.util.Objects;

/**
 * The columns owned by metadata editing, which remains possible while the athlete's session is in progress. Lifting
 * saves preserve these values without normalizing legacy rows.
 */
public record AthleteMetadata(String firstName, String lastName, String preferredFirstName,
        String preferredLastName, String speakerNotes, String team, String federationCodes,
        boolean eligibleForIndividualRanking, EligibleForIndividualRankingStatus individualEligibilityStatus,
        boolean extraTime) {

	/** No preferred name and no notes is always null, so that a form left empty equals the stored athlete. */
	public AthleteMetadata {
		preferredFirstName = blankToNull(preferredFirstName);
		preferredLastName = blankToNull(preferredLastName);
		speakerNotes = blankToNull(speakerNotes);
	}

	private static String blankToNull(String value) {
		return value == null || value.isBlank() ? null : value.trim();
	}

	public static AthleteMetadata from(Athlete athlete) {
		return Objects.requireNonNull(athlete).metadata();
	}

	/** @return true if the names or the speaker notes are not the same */
	public boolean namesDiffer(AthleteMetadata other) {
		return !Objects.equals(this.firstName, other.firstName) || !Objects.equals(this.lastName, other.lastName)
		        || !Objects.equals(this.preferredFirstName, other.preferredFirstName)
		        || !Objects.equals(this.preferredLastName, other.preferredLastName)
		        || !Objects.equals(this.speakerNotes, other.speakerNotes);
	}

	public void copyTo(Athlete athlete) {
		Objects.requireNonNull(athlete).applyMetadata(this);
	}
}
