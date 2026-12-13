package app.owlcms.audit;

import java.time.LocalDateTime;
import java.util.Map;

import app.owlcms.data.athlete.Athlete;
import app.owlcms.data.records.RecordEvent;

public final class RecordAudit {
	private RecordAudit() {
	}

	public static void challenge(String platform, Athlete athlete, int attempt, Integer requested,
			RecordEvent record) {
		write(platform, "record.challenge", athlete, attempt, record, record.getRecordValue(), requested);
	}

	public static void improved(String platform, Athlete athlete, int attempt, RecordEvent previous,
			RecordEvent improved) {
		write(platform, "record.new", athlete, attempt, previous, previous.getRecordValue(), improved.getRecordValue());
	}

	public static void cancelled(String platform, Athlete athlete, int attempt, RecordEvent record) {
		write(platform, "record.cancelled", athlete, attempt, record, record.getRecordValue(), null);
	}

	private static void write(String platform, String action, Athlete athlete, int attempt, RecordEvent record,
			Object oldValue, Object newValue) {
		AuditActor actor = AuditContext.actor() != null ? AuditContext.actor() : AuditActor.system();
		AuditLog.write(AuditEntry.builder(platform, action)
				.actor(actor)
				.athlete(athlete)
				.attempt(attempt(attempt))
				.field("record")
				.oldValue(oldValue)
				.newValue(newValue)
				.cause(AuditContext.cause())
				.details(details(record))
				.build());
	}

	/**
	 * A records recompute found a new record set by a lift whose time had to be estimated.
	 */
	public static void improvedByEstimatedLift(AuditOrigin origin, Athlete athlete, int attempt,
			RecordEvent previous, RecordEvent improved, LocalDateTime estimatedTime) {
		Map<String, Object> details = details(previous);
		details.put("estimatedTime", estimatedTime);
		AuditLog.write(AuditEntry.builder(AthleteAudit.platformOf(athlete), "record.newEstimatedTime")
				.actor(origin.actor())
				.athlete(athlete)
				.attempt(attempt(attempt))
				.field("record")
				.oldValue(previous.getRecordValue())
				.newValue(improved.getRecordValue())
				.cause(origin.cause())
				.details(details)
				.build());
	}

	/**
	 * A records recompute cannot tell whether a lift with an estimated time came before or after another athlete's
	 * lift that improved the same record; the record goes to whoever completed the lift first.
	 */
	public static void orderUncertain(AuditOrigin origin, Athlete athlete, int attempt, LocalDateTime earliest,
			LocalDateTime latest, Athlete other, int otherAttempt, LocalDateTime otherTime, RecordEvent record) {
		Map<String, Object> details = details(record);
		details.put("earliest", earliest);
		details.put("latest", latest);
		details.put("otherAthlete", other.getShortName());
		details.put("otherAttempt", attempt(otherAttempt));
		details.put("otherTime", otherTime);
		AuditLog.write(AuditEntry.builder(AthleteAudit.platformOf(athlete), "record.orderUncertain")
				.actor(origin.actor())
				.athlete(athlete)
				.attempt(attempt(attempt))
				.field("record")
				.newValue(record.getRecordValue())
				.cause(origin.cause())
				.details(details)
				.build());
	}

	private static Map<String, Object> details(RecordEvent record) {
		return AuditFormat.fields("lift", record.getRecordLift(), "ageGroup", record.getAgeGrp(), "federation",
				record.getRecordFederation(), "name", record.getRecordName(), "gender", record.getGender(),
				"bodyWeightCategory", record.getBwCatString());
	}

	private static String attempt(int attempt) {
		return attempt <= 3 ? "SN" + attempt : "CJ" + (attempt - 3);
	}
}