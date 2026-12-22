/*******************************************************************************
 * Copyright © 2009-present Jean-François Lamy
 *
 * Licensed under the Non-Profit Open Software License version 3.0  ("NPOSL-3.0")
 * License text at https://opensource.org/licenses/NPOSL-3.0
 *******************************************************************************/
package app.owlcms.data.athlete;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.slf4j.LoggerFactory;

import app.owlcms.audit.AthleteAudit;
import app.owlcms.audit.AthleteDiff.Change;
import app.owlcms.audit.AuditOrigin;
import app.owlcms.data.athlete.LiftTimeEstimator.Estimate;
import app.owlcms.data.group.Group;
import app.owlcms.init.OwlcmsFactory;
import ch.qos.logback.classic.Logger;

/**
 * Results typed on the athlete card have no lift time. Before records are recomputed, such times are estimated from
 * the session's lifting order, saved, and audited. Sessions must be over. The rebuild of the records during a session
 * uses estimates that are not saved.
 */
public final class MissingLiftTimes {

	public record Missing(Athlete athlete, int liftNo) {
	}

	/**
	 * Lift times cannot be estimated while their session is still open.
	 */
	public static class OpenSessionException extends RuntimeException {
		private static final long serialVersionUID = 1L;
		private final transient List<Missing> missing;

		public OpenSessionException(List<Missing> missing) {
			super("results without a lift time in open sessions: " + missing.size());
			this.missing = missing;
		}

		public List<Missing> getMissing() {
			return this.missing;
		}
	}

	private static final String[] FIELD_PREFIXES = {
	        "snatch1", "snatch2", "snatch3", "cleanJerk1", "cleanJerk2", "cleanJerk3" };
	private static final Logger logger = (Logger) LoggerFactory.getLogger(MissingLiftTimes.class);

	private MissingLiftTimes() {
	}

	/**
	 * @return the nonzero results that have no lift time
	 */
	public static List<Missing> find(Collection<Athlete> athletes) {
		List<Missing> missing = new ArrayList<>();
		for (Athlete a : athletes) {
			for (int liftNo = 1; liftNo <= 6; liftNo++) {
				Integer result = a.getActualLiftOrNull(liftNo);
				if (result != null && result != 0 && a.getLiftTime(liftNo) == null) {
					missing.add(new Missing(a, liftNo));
				}
			}
		}
		return missing;
	}

	/**
	 * A session is open until it is done and no platform has it loaded.
	 */
	public static boolean isOpen(Group group) {
		return !group.isDone() || OwlcmsFactory.getFOPWithGroup(group) != null;
	}

	/**
	 * Estimate, save and audit the missing lift times.
	 *
	 * @param origin who asked for the records recompute
	 * @return the estimates that were saved
	 * @throws OpenSessionException if a missing time is in an open session; nothing is changed
	 */
	public static List<Estimate> repair(AuditOrigin origin) {
		List<Athlete> athletes = AthleteRepository.findAll();
		List<Missing> missing = find(athletes);
		if (missing.isEmpty()) {
			return List.of();
		}
		List<Missing> open = missing.stream()
		        .filter(m -> m.athlete().getGroup() != null && isOpen(m.athlete().getGroup()))
		        .toList();
		if (!open.isEmpty()) {
			for (Missing m : open) {
				logger./**/warn("missing lift time cannot be estimated, session is open: session={} athlete={} attempt={} result={}",
				        m.athlete().getGroup().getName(), m.athlete().getShortName(), attemptName(m.liftNo()),
				        m.athlete().getActualLiftOrNull(m.liftNo()));
			}
			throw new OpenSessionException(open);
		}

		List<Estimate> estimates = estimate(athletes, missing);
		save(estimates, origin);
		return estimates;
	}

	/**
	 * Estimate the missing lift times without saving them, open sessions included. Used to replay the records while
	 * a session is under way: the lifting order is not over, so the estimate only places the lift for the replay.
	 *
	 * @param athletes all the athletes
	 * @return the estimates, in memory only
	 */
	public static List<Estimate> estimateWithoutSaving(List<Athlete> athletes) {
		List<Missing> missing = find(athletes);
		if (missing.isEmpty()) {
			return List.of();
		}
		return estimate(athletes, missing);
	}

	private static List<Estimate> estimate(List<Athlete> athletes, List<Missing> missing) {
		Map<Long, Group> groups = new LinkedHashMap<>();
		for (Missing m : missing) {
			Group group = m.athlete().getGroup();
			if (group == null) {
				logger./**/warn("missing lift time cannot be estimated, athlete has no session: athlete={} attempt={}",
				        m.athlete().getShortName(), attemptName(m.liftNo()));
			} else {
				groups.putIfAbsent(group.getId(), group);
			}
		}

		List<Estimate> estimates = new ArrayList<>();
		for (Group group : groups.values()) {
			List<Athlete> sessionAthletes = athletes.stream()
			        .filter(a -> a.getGroup() != null && group.getId().equals(a.getGroup().getId()))
			        .toList();
			boolean standardOrder = !group.isEffectiveRoundRobinOrder() && !group.isEffectiveFixedOrder();
			estimates.addAll(LiftTimeEstimator.estimate(group, sessionAthletes, group.isEffectiveGenderOrder(),
			        standardOrder));
		}
		return estimates;
	}

	private static void save(List<Estimate> estimates, AuditOrigin origin) {
		Map<Long, List<Estimate>> byAthlete = new LinkedHashMap<>();
		for (Estimate e : estimates) {
			byAthlete.computeIfAbsent(e.athlete().getId(), id -> new ArrayList<>()).add(e);
		}
		// same lock as athlete card saves for sessions that are not on a platform
		synchronized (ConcurrentEditCheck.class) {
			for (Map.Entry<Long, List<Estimate>> entry : byAthlete.entrySet()) {
				Athlete current = AthleteRepository.findById(entry.getKey());
				List<Change> changes = new ArrayList<>();
				for (Estimate e : entry.getValue()) {
					if (current.getLiftTime(e.liftNo()) != null) {
						continue;
					}
					current.setLiftTime(e.liftNo(), e.time());
					changes.add(new Change(FIELD_PREFIXES[e.liftNo() - 1] + ".liftTime", null, e.time(),
					        attemptName(e.liftNo())));
					logger./**/warn(
					        "estimated lift time session={} athlete={} attempt={} result={} time={} window={}..{} basis={}",
					        current.getGroup().getName(), current.getShortName(), attemptName(e.liftNo()),
					        current.getActualLiftOrNull(e.liftNo()), e.time(), e.earliest(), e.latest(), e.basis());
				}
				if (!changes.isEmpty()) {
					Athlete saved = AthleteRepository.saveNoMetadata(current);
					AthleteAudit.write(saved, changes, origin);
				}
			}
		}
	}

	/**
	 * @return SN1..SN3, CJ1..CJ3 as used in audit entries
	 */
	public static String attemptName(int liftNo) {
		return liftNo <= 3 ? "SN" + liftNo : "CJ" + (liftNo - 3);
	}
}
