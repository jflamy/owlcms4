package app.owlcms.data.records;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.text.Normalizer;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Collection;
import java.util.List;

import app.owlcms.data.athlete.Athlete;
import app.owlcms.data.athleteSort.Ranking;
import app.owlcms.data.competition.Competition;
import java.time.LocalDate;

public final class PersonalRecords {

	public static final String FEDERATION = "Personal";

	private PersonalRecords() {
	}

	public static boolean isPersonalFederation(String federation) {
		return FEDERATION.equals(federation)
		        || federation != null && federation.startsWith(FEDERATION + ":") && federation.length() > FEDERATION.length() + 1;
	}

	public static boolean isPersonal(RecordEvent record) {
		return record != null && isPersonalFederation(record.getRecordFederation());
	}

	public static List<RecordEvent> ordinaryOnly(Collection<RecordEvent> records) {
		if (records == null) {
			return List.of();
		}
		return records.stream().filter(record -> !isPersonal(record)).toList();
	}

	public static String identityFor(Athlete athlete) {
		if (athlete == null) {
			return null;
		}
		if (athlete.getMembership() != null && !athlete.getMembership().trim().isEmpty()) {
			String membership = athlete.getMembership().trim();
			if (membership.startsWith("GEN:")) {
				return "GEN_" + membership.substring("GEN:".length());
			}
			return membership;
		}

		String discriminator = athlete.getFullBirthDate() != null
		        ? athlete.getFullBirthDate().toString()
		        : athlete.getYearOfBirth() != null
		                ? athlete.getYearOfBirth().toString()
		                : "";
		if (discriminator.isEmpty() && athlete.getCategory() != null
		        && athlete.getCategory().getAgeGroup() != null) {
			discriminator = athlete.getCategory().getAgeGroup().getCode();
		}
		if (discriminator.isEmpty() && athlete.getLotNumber() != null) {
			discriminator = athlete.getLotNumber().toString();
		}

		String canonical = canonicalize(athlete.getFullName())
		        + "|" + canonicalize(athlete.getTeam())
		        + "|" + discriminator;
		String hash = sha256(canonical);
		return "GEN_" + hash.substring(0, 12);
	}

	public static String canonicalize(String value) {
		if (value == null) {
			return "";
		}
		String normalized = Normalizer.normalize(value, Normalizer.Form.NFKD);
		String withoutMarks = normalized.replaceAll("\\p{M}+", "");
		return withoutMarks.toUpperCase(Locale.ROOT).trim().replaceAll("\\s+", " ");
	}

	public static RecordEvent newBaseline(Athlete athlete, Ranking lift, int value) {
		RecordEvent record = new RecordEvent();
		record.setRecordFederation(FEDERATION);
		record.setRecordName(identityFor(athlete));
		record.setRecordLift(lift);
		record.setRecordValue((double) value);
		record.setAthleteName(athlete.getFullName());
		record.setNation(athlete.getTeam());
		record.setAgeGrp("PB");
		record.setAgeGrpLower(0);
		record.setAgeGrpUpper(999);
		record.setBwCatLower(0);
		record.setBwCatUpper(999);
		record.setBwCatString(">0");
		record.setGender(athlete.getGender());
		record.setGroupNameString("");
		record.setFileName("registration");
		record.setEvent(Competition.getCurrent().getCompetitionName());
		record.setEventLocation(Competition.getCurrent().getCompetitionCity());
		record.setRecordDate(LocalDate.now());
		record.setRecordYear(LocalDate.now().getYear());
		record.syncBodyWeightCategoryString();
		return record;
	}

	private static String sha256(String value) {
		try {
			MessageDigest digest = MessageDigest.getInstance("SHA-256");
			return HexFormat.of().formatHex(digest.digest(value.getBytes(StandardCharsets.UTF_8)));
		} catch (NoSuchAlgorithmException e) {
			throw new IllegalStateException("SHA-256 is unavailable", e);
		}
	}
}
