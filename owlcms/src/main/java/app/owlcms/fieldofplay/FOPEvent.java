/*******************************************************************************
 * Copyright © 2009-present Jean-François Lamy
 *
 * Licensed under the Non-Profit Open Software License version 3.0  ("NPOSL-3.0")
 * License text at https://opensource.org/licenses/NPOSL-3.0
 *******************************************************************************/
package app.owlcms.fieldofplay;

import java.time.LocalDateTime;
import java.util.Objects;

import org.slf4j.LoggerFactory;

import app.owlcms.data.agegroup.AgeGroup;
import app.owlcms.data.agegroup.Championship;
import app.owlcms.data.athlete.Athlete;
import app.owlcms.data.category.Category;
import app.owlcms.data.group.Group;
import app.owlcms.data.jpa.JPAService;
import app.owlcms.init.OwlcmsSession;
import app.owlcms.uievents.BreakType;
import app.owlcms.uievents.CeremonyType;
import app.owlcms.uievents.UIEvent;
import app.owlcms.utils.LoggerUtils;
import ch.qos.logback.classic.Logger;
import app.owlcms.audit.AuditActor;

/**
 * The subclasses of FOPEvent are all the events that can take place on the field of play.
 *
 * @author owlcms
 */
public class FOPEvent {

	/**
	 * Class BarbellOrPlatesChanged
	 */
	static public class BarbellOrPlatesChanged extends FOPEvent {

		public BarbellOrPlatesChanged(Object origin) {
			super(origin);
		}
	}

	/**
	 * Class BreakDone.
	 */
	static public class BreakDone extends FOPEvent {

		private BreakType breakType;

		public BreakDone(BreakType bt, Object origin) {
			super(origin);
			this.setBreakType(bt);
		}

		public BreakType getBreakType() {
			return this.breakType;
		}

		public void setBreakType(BreakType breakType) {
			this.breakType = breakType;
		}
	}

	/**
	 * Class BreakPaused.
	 */
	static public class BreakPaused extends FOPEvent {

		private Integer timeRemaining;

		public BreakPaused(Integer timeRemaining, Object origin) {
			super(origin);
			this.timeRemaining = timeRemaining;
		}

		public Integer getTimeRemaining() {
			return this.timeRemaining;
		}

		public void setTimeRemaining(Integer timeRemaining) {
			this.timeRemaining = timeRemaining;
		}
	}

	/**
	 * Class BreakStarted.
	 */
	static public class BreakStarted extends FOPEvent {

		private BreakType breakType;
		private CountdownType countdownType;
		private LocalDateTime targetTime;
		private Integer timeRemaining;
		private Boolean wait;
		private boolean summon;

		public BreakStarted(BreakType bType, CountdownType cType, Integer timeRemaining, LocalDateTime targetTime,
		        Boolean wait,
		        Object origin) {
			super(origin);
			this.setBreakType(bType);
			this.setCountdownType(cType);
			this.timeRemaining = timeRemaining;
			this.targetTime = targetTime;
			this.setWait(true);
		}

		@Override
		public boolean equals(Object obj) {
			if (this == obj) {
				return true;
			}
			if (!super.equals(obj) || (getClass() != obj.getClass())) {
				return false;
			}
			BreakStarted other = (BreakStarted) obj;
			return getBreakType() == other.getBreakType() && this.countdownType == other.countdownType
			        && Objects.equals(this.targetTime, other.targetTime)
			        && Objects.equals(this.timeRemaining, other.timeRemaining) && Objects.equals(this.wait, other.wait)
			        && this.summon == other.summon;
		}

		public BreakType getBreakType() {
			return this.breakType;
		}

		public CountdownType getCountdownType() {
			return this.countdownType;
		}

		public LocalDateTime getTargetTime() {
			return this.targetTime;
		}

		public Integer getTimeRemaining() {
			return this.timeRemaining;
		}

		public Boolean getWait() {
			return this.wait;
		}

		@Override
		public int hashCode() {
			final int prime = 31;
			int result = super.hashCode();
			result = prime * result
			        + Objects.hash(getBreakType(), this.countdownType, this.targetTime, this.timeRemaining, this.wait,
			                this.summon);
			return result;
		}

		public boolean isIndefinite() {
			if (this.countdownType != null) {
				return this.countdownType == CountdownType.INDEFINITE;
			} else {
				return getBreakType() == BreakType.JURY
				        || getBreakType() == BreakType.CHALLENGE
				        || getBreakType() == BreakType.TECHNICAL
				        || getBreakType() == BreakType.GROUP_DONE;
			}
		}

		/** @return true for a JURY.Summon break: the jury break started by summoning the referees */
		public boolean isSummon() {
			return this.summon;
		}

		public void setBreakType(BreakType breakType) {
			this.breakType = breakType;
		}

		public void setCountdownType(CountdownType countdownType) {
			this.countdownType = countdownType;
		}

		public void setSummon(boolean summon) {
			this.summon = summon;
		}

		public void setTargetTime(LocalDateTime targetTime) {
			this.targetTime = targetTime;
		}

		public void setTimeRemaining(Integer timeRemaining) {
			this.timeRemaining = timeRemaining;
		}

		public void setWait(Boolean wait) {
			this.wait = wait;
		}

		@Override
		public String toString() {
			return "BreakStarted [breakType=" + getBreakType() + ", countdownType=" + this.countdownType
			        + ", timeRemaining="
			        + this.timeRemaining + ", targetTime=" + this.targetTime + ", wait=" + this.wait
			        + (this.summon ? ", summon" : "") + "]";
		}

	}

	/**
	 * Class BreakDone.
	 */
	static public class CeremonyDone extends FOPEvent {

		private CeremonyType ceremonyType;

		public CeremonyDone(CeremonyType ceremonyType, Object origin) {
			super(origin);
			setCeremonyType(ceremonyType);
		}

		public CeremonyType getCeremonyType() {
			return this.ceremonyType;
		}

		public void setCeremonyType(CeremonyType ceremonyType) {
			this.ceremonyType = ceremonyType;
		}

	}

	/**
	 * Class BreakStarted.
	 */
	static public class CeremonyStarted extends FOPEvent {

		private CeremonyType ceremony;
		private Category ceremonyCategory;
		private AgeGroup ceremonyAgeGroup;
		private Championship ceremonyChampionship;
		private Group ceremonyGroup;

		public CeremonyStarted(CeremonyType ceremony, Group ceremonyGroup,
		        Category ceremonyCategory, Object origin) {
			this(ceremony, ceremonyGroup, null, null, ceremonyCategory, origin);
		}

		public CeremonyStarted(CeremonyType ceremony, Group ceremonyGroup, Championship ceremonyChampionship,
		        AgeGroup ceremonyAgeGroup, Category ceremonyCategory, Object origin) {
			super(origin);
			this.setCeremony(ceremony);
			this.setCeremonyGroup(ceremonyGroup);
			this.setCategoryCeremony(ceremonyCategory);
			this.ceremonyAgeGroup = ceremonyAgeGroup != null ? ceremonyAgeGroup
			        : ceremonyCategory != null ? ceremonyCategory.getAgeGroup() : null;
			this.ceremonyChampionship = ceremonyChampionship != null ? ceremonyChampionship
			        : this.ceremonyAgeGroup != null ? this.ceremonyAgeGroup.getChampionship() : null;
			// logger.trace("FOPEvent ceremonyGroup = {} st={}", this.getCeremonyGroup(),
			// LoggerUtils.stackTrace());
		}

		@Override
		public boolean equals(Object obj) {
			if (this == obj) {
				return true;
			}
			if (!super.equals(obj) || (getClass() != obj.getClass())) {
				return false;
			}
			CeremonyStarted other = (CeremonyStarted) obj;
			return this.ceremony == other.ceremony && Objects.equals(this.ceremonyCategory, other.ceremonyCategory)
			        && Objects.equals(this.ceremonyGroup, other.ceremonyGroup);
		}

		public CeremonyType getCeremony() {
			return this.ceremony;
		}

		public Category getCeremonyCategory() {
			return this.ceremonyCategory;
		}

		public AgeGroup getCeremonyAgeGroup() {
			return this.ceremonyAgeGroup;
		}

		public Championship getCeremonyChampionship() {
			return this.ceremonyChampionship;
		}

		public Group getCeremonyGroup() {
			return this.ceremonyGroup;
		}

		@Override
		public int hashCode() {
			final int prime = 31;
			int result = super.hashCode();
			result = prime * result + Objects.hash(this.ceremony, this.ceremonyCategory, this.ceremonyGroup);
			return result;
		}

		public void setCeremony(CeremonyType ceremony) {
			this.ceremony = ceremony;
		}

		public void setCeremonyGroup(Group ceremonyGroup2) {
			this.ceremonyGroup = ceremonyGroup2;
		}

		@Override
		public String toString() {
			return "CeremonyStarted [ceremony=" + this.ceremony + ", ceremonyGroup=" + this.ceremonyGroup
			        + ", ceremonyCategory="
			        + this.ceremonyCategory + "]";
		}

		private void setCategoryCeremony(Category ceremonyCategory2) {
			this.setCeremonyCategory(ceremonyCategory2);
		}

		private void setCeremonyCategory(Category ceremonyCategory2) {
			this.ceremonyCategory = ceremonyCategory2;
		}
	}

	/**
	 * Report an individual decision.
	 *
	 * No subclassing relationship with {@link ExplicitDecision} because of different @Subscribe requirements
	 */
	static public class DecisionFullUpdate extends FOPEvent {
		public Boolean ref1;
		public Long ref1Time;
		public Boolean ref2;
		public Long ref2Time;
		public Boolean ref3;
		public Long ref3Time;
		private boolean immediate;

		public DecisionFullUpdate(Object origin, Athlete athlete, Boolean ref1, Boolean ref2, Boolean ref3,
		        Long long1, Long long2, Long long3, boolean immediate) {
			super(athlete, origin);
			this.ref1 = ref1;
			this.ref2 = ref2;
			this.ref3 = ref3;
			this.ref1Time = long1;
			this.ref2Time = long2;
			this.ref3Time = long3;
			this.immediate = immediate;
			// logger.debug("DecisionFullUpdate\n{}",LoggerUtils.stackTrace());
			trace();
		}

		@Override
		public boolean equals(Object obj) {
			if (this == obj) {
				return true;
			}
			if (!super.equals(obj) || (getClass() != obj.getClass())) {
				return false;
			}
			DecisionFullUpdate other = (DecisionFullUpdate) obj;
			return Objects.equals(this.ref1, other.ref1) && Objects.equals(this.ref1Time, other.ref1Time)
			        && Objects.equals(this.ref2, other.ref2) && Objects.equals(this.ref2Time, other.ref2Time)
			        && Objects.equals(this.ref3, other.ref3) && Objects.equals(this.ref3Time, other.ref3Time);
		}

		@Override
		public int hashCode() {
			final int prime = 31;
			int result = super.hashCode();
			result = prime * result
			        + Objects.hash(this.ref1, this.ref1Time, this.ref2, this.ref2Time, this.ref3, this.ref3Time);
			return result;
		}

		public boolean isImmediate() {
			return this.immediate;
		}

		public void trace() {
			trace(this.ref1, this.ref2, this.ref3, this.immediate);
		}

		private void trace(Boolean ref1, Boolean ref2, Boolean ref3, boolean immediate) {
			logger.trace("decision full update {} {} {} {}", ref1, ref2, ref3, LoggerUtils.whereFrom(2));
		}

	}

	/**
	 * The Class DecisionReset.
	 */
	static public class DecisionReset extends FOPEvent {

		public DecisionReset(Object object) {
			super(object);
		}

	}

	static public class DecisionUpdate extends FOPEvent {

		private boolean decision;
		private int refIndex;

		public DecisionUpdate(Object origin, int refIndex, boolean decision) {
			super(origin);
			this.setRefIndex(refIndex);
			this.setDecision(decision);
		}

		@Override
		public boolean equals(Object obj) {
			if (this == obj) {
				return true;
			}
			if (!super.equals(obj) || (getClass() != obj.getClass())) {
				return false;
			}
			DecisionUpdate other = (DecisionUpdate) obj;
			return this.isDecision() == other.isDecision() && this.getRefIndex() == other.getRefIndex();
		}

		public int getRefIndex() {
			return this.refIndex;
		}

		@Override
		public int hashCode() {
			final int prime = 31;
			int result = super.hashCode();
			result = prime * result + Objects.hash(this.isDecision(), this.getRefIndex());
			return result;
		}

		public boolean isDecision() {
			return this.decision;
		}

		public void setDecision(boolean decision) {
			this.decision = decision;
		}

		public void setRefIndex(int refIndex) {
			this.refIndex = refIndex;
		}

		@Override
		public String toString() {
			return "[decision=" + this.isDecision() + ", refIndex=" + this.getRefIndex() + "]";
		}

	}

	/**
	 * The Class DownSignal.
	 */
	static public class DownSignal extends FOPEvent {

		public DownSignal(Object origin) {
			super(origin);
		}

	}

	/**
	 * The Class ExplicitDecision.
	 */
	static public class ExplicitDecision extends FOPEvent {

		public Boolean ref1;
		public Boolean ref2;
		public Boolean ref3;
		/** The decision. */
		public Boolean success = null;

		/**
		 * Instantiates a new referee decision.
		 *
		 * @param decision the decision
		 * @param ref1
		 * @param ref2
		 * @param ref3
		 */
		public ExplicitDecision(Athlete athlete, Object origin, boolean decision, Boolean ref1, Boolean ref2,
		        Boolean ref3) {
			super(athlete, origin);
			// logger.debug("explicit decision for {}", athlete);
			this.success = decision;
			this.ref1 = ref1;
			this.ref2 = ref2;
			this.ref3 = ref3;
		}

		@Override
		public boolean equals(Object obj) {
			if (this == obj) {
				return true;
			}
			if (!super.equals(obj) || (getClass() != obj.getClass())) {
				return false;
			}
			ExplicitDecision other = (ExplicitDecision) obj;
			return Objects.equals(this.ref1, other.ref1) && Objects.equals(this.ref2, other.ref2)
			        && Objects.equals(this.ref3, other.ref3) && Objects.equals(this.success, other.success);
		}

		@Override
		public int hashCode() {
			final int prime = 31;
			int result = super.hashCode();
			result = prime * result + Objects.hash(this.ref1, this.ref2, this.ref3, this.success);
			return result;
		}
	}

	static public class ForceTime extends FOPEvent {

		/** the official clock requested (reset button, keyboard or device) */
		public int timeAllowed;
		/** the time actually set: the requested clock plus the current athlete's extra minute; null until handled */
		private Integer timeSet;

		public ForceTime(int timeAllowed, Object object) {
			super(object);
			this.timeAllowed = timeAllowed;
		}

		public Integer getTimeSet() {
			return this.timeSet;
		}

		void setTimeSet(int timeSet) {
			this.timeSet = timeSet;
		}

		@Override
		public boolean equals(Object obj) {
			if (this == obj) {
				return true;
			}
			if (!super.equals(obj) || (getClass() != obj.getClass())) {
				return false;
			}
			ForceTime other = (ForceTime) obj;
			return this.timeAllowed == other.timeAllowed;
		}

		@Override
		public int hashCode() {
			final int prime = 31;
			int result = super.hashCode();
			result = prime * result + Objects.hash(this.timeAllowed);
			return result;
		}
	}

	static public class JuryDecision extends FOPEvent {
		/** The decision. true = good lift */
		public Boolean success = null;
		/** if true, the decision comes from the jury box, not from the announcer having been told */
		private boolean juryButton;
		private Integer reasonCode;
		/** true when the Jury Chair used the Good Lift / No Lift buttons instead of the result of a jury vote */
		private boolean chairEntered;

		public JuryDecision(Athlete athlete, Object origin, boolean decision, boolean juryButton) {
			this(athlete, origin, decision, juryButton, null);
		}

		public JuryDecision(Athlete athlete, Object origin, boolean decision, boolean juryButton, Integer reasonCode) {
			this(athlete, origin, decision, juryButton, reasonCode, false);
		}

		public JuryDecision(Athlete athlete, Object origin, boolean decision, boolean juryButton, Integer reasonCode,
		        boolean chairEntered) {
			super(athlete, origin);
			logger.trace("jury decision for {}", athlete);
			this.success = decision;
			this.juryButton = juryButton;
			this.reasonCode = reasonCode;
			this.chairEntered = chairEntered;
		}

		@Override
		public boolean equals(Object obj) {
			if (this == obj) {
				return true;
			}
			if (!super.equals(obj) || (getClass() != obj.getClass())) {
				return false;
			}
			JuryDecision other = (JuryDecision) obj;
			return this.juryButton == other.juryButton && Objects.equals(this.success, other.success);
		}

		@Override
		public int hashCode() {
			final int prime = 31;
			int result = super.hashCode();
			result = prime * result + Objects.hash(this.juryButton, this.success);
			return result;
		}

		public boolean isJuryButton() {
			return this.juryButton;
		}

		/** @return the jury's reason code (a No Lift rule, or the referees' decision standing), null if none */
		public Integer getReasonCode() {
			return this.reasonCode;
		}

		/**
		 * The FOP attaches the reason when the decision is the referees' decision standing as called, also when the
		 * device gave none; the audit then records it.
		 */
		public void setReasonCode(Integer reasonCode) {
			this.reasonCode = reasonCode;
		}

		/** @return true when the Jury Chair entered the decision directly rather than through a jury vote */
		public boolean isChairEntered() {
			return this.chairEntered;
		}

	}

	public static class JuryMemberDecisionUpdate extends FOPEvent {

		public boolean decision;
		public int refIndex;

		public JuryMemberDecisionUpdate(Object origin, int refIndex, boolean decision) {
			super(origin);
			this.refIndex = refIndex;
			this.decision = decision;
		}

		// members vote at the same moment from the same origin: the member and the vote tell the events apart
		@Override
		public boolean equals(Object obj) {
			if (this == obj) {
				return true;
			}
			if (!super.equals(obj) || (getClass() != obj.getClass())) {
				return false;
			}
			JuryMemberDecisionUpdate other = (JuryMemberDecisionUpdate) obj;
			return this.decision == other.decision && this.refIndex == other.refIndex;
		}

		@Override
		public int hashCode() {
			final int prime = 31;
			int result = super.hashCode();
			result = prime * result + Objects.hash(this.decision, this.refIndex);
			return result;
		}

	}

	/**
	 * Seven-person Adjudication Panel: the Jury Chair calls the review vote of the seven officials after the video
	 * review (Call for Votes). Pressing "summon all referees" during a review break has the same effect.
	 */
	static public class PanelVoteCalled extends FOPEvent {

		public PanelVoteCalled(Object origin) {
			super(origin);
		}

	}

	/**
	 * Seven-person Adjudication Panel: the Jury Chair cancels the review vote; the votes are discarded and the break
	 * continues (Call for Votes can be pressed again).
	 */
	static public class PanelVoteCancelled extends FOPEvent {

		public PanelVoteCancelled(Object origin) {
			super(origin);
		}

	}

	/**
	 * The Jury Chair pressed No Lift (Jury Control or jury box): the Jury Control pages are asked for the technical
	 * rule, and the decision is posted when it is chosen. With {@code cancelled}, the request is withdrawn.
	 */
	static public class JuryRuleRequest extends FOPEvent {

		private final boolean cancelled;

		public JuryRuleRequest(Object origin, boolean cancelled) {
			super(origin);
			this.cancelled = cancelled;
		}

		public boolean isCancelled() {
			return this.cancelled;
		}

	}

	/**
	 * The Jury Control Resume command. Its effect depends on the FOP state: match Break Management during an ordinary
	 * break, resume and clear during a jury cycle, no-op during an active lift before referee decisions.
	 */
	static public class JuryResume extends FOPEvent {

		public JuryResume(Object origin) {
			super(origin);
		}

	}

	/** The session on the platform was edited: its lifting settings apply while lifting goes on. */
	static public class SessionSettingsChanged extends FOPEvent {

		private final Group session;

		public SessionSettingsChanged(Object origin, Group session) {
			super(origin);
			this.session = session;
		}

		public Group getSession() {
			return this.session;
		}

	}

	/**
	 * The number of jurors on the platform is changed. The platform keeps it and the jury pages adapt. MQTT
	 * configuration publication is controlled by the caller.
	 */
	static public class JurySizeChange extends FOPEvent {

		private final Integer jurySize;
		private final boolean publishMqttConfig;

		/** @param jurySize 0, 3, 4 or 5; null to use the competition default */
		public JurySizeChange(Object origin, Integer jurySize) {
			this(origin, jurySize, true);
		}

		public JurySizeChange(Object origin, Integer jurySize, boolean publishMqttConfig) {
			super(origin);
			this.jurySize = jurySize;
			this.publishMqttConfig = publishMqttConfig;
		}

		public Integer getJurySize() {
			return this.jurySize;
		}

		public boolean isPublishMqttConfig() {
			return this.publishMqttConfig;
		}

	}

	/**
	 * The Class StartLifting.
	 */
	static public class StartLifting extends FOPEvent {

		public StartLifting(Object origin) {
			super(origin);
		}

	}

	static public class SummonReferee extends FOPEvent {

		private int refNumber;

		public SummonReferee(Object origin, int refNumber) {
			super(origin);
			this.setRefNumber(refNumber);
		}

		@Override
		public boolean equals(Object obj) {
			if (this == obj) {
				return true;
			}
			if (!super.equals(obj) || (getClass() != obj.getClass())) {
				return false;
			}
			SummonReferee other = (SummonReferee) obj;
			return getRefNumber() == other.getRefNumber();
		}

		public int getRefNumber() {
			return this.refNumber;
		}

		@Override
		public int hashCode() {
			final int prime = 31;
			int result = super.hashCode();
			result = prime * result + Objects.hash(getRefNumber());
			return result;
		}

		public void setRefNumber(int refNumber) {
			this.refNumber = refNumber;
		}

	}

	static public class SwitchGroup extends FOPEvent {

		private boolean forced;
		private Group group;

		public SwitchGroup(Group g, Object origin) {
			this(g, origin, false);
		}

		public SwitchGroup(Group g, Object origin, boolean forced) {
			super(origin);
			this.group = g;
			this.forced = forced;
		}

		@Override
		public boolean equals(Object obj) {
			if (this == obj) {
				return true;
			}
			if (!super.equals(obj) || (getClass() != obj.getClass())) {
				return false;
			}
			SwitchGroup other = (SwitchGroup) obj;
			return this.forced == other.forced && Objects.equals(this.group, other.group);
		}

		public Group getGroup() {
			// force reloading the group.
			if (group == null) {
				return null;
			}
			Group updatedGroup = JPAService.runInTransaction(em -> {
				Group updated = em.find(Group.class, this.group.getId());
				return updated;
			});
			return updatedGroup;
		}

		@Override
		public int hashCode() {
			final int prime = 31;
			int result = super.hashCode();
			result = prime * result + Objects.hash(this.group, this.forced);
			return result;
		}

		/**
		 * @return true if the reload must unconditionally reset the field of play, even when the group is unchanged.
		 */
		public boolean isForced() {
			return this.forced;
		}

	}

	static public class TimeOver extends FOPEvent {

		public TimeOver(Object origin) {
			super(origin);
		}

	}

	/**
	 * The Class StartTime.
	 */
	static public class TimeStarted extends FOPEvent {

		private boolean override;
		private boolean repeatedStart;

		public TimeStarted(Object object) {
			this(object, false);
		}

		/**
		 * @param override true when the Timekeeper, or a console to which the clock is delegated (active Speaker,
		 *                 Competition Supervisor), confirmed starting the clock although the jury has not finished
		 *                 voting on the previous lift
		 */
		public TimeStarted(Object object, boolean override) {
			super(object);
			this.override = override;
		}

		public boolean isOverride() {
			return this.override;
		}

		/** @return true when this was a second Start, accepted by the field of play as the override */
		public boolean isRepeatedStart() {
			return this.repeatedStart;
		}

		/** The field of play accepts this Start, pressed again while the override is offered, as the override. */
		void acceptAsRepeatedStart() {
			this.override = true;
			this.repeatedStart = true;
		}

	}

	/**
	 * The Class StopTime.
	 */
	static public class TimeStopped extends FOPEvent {

		public TimeStopped(Object object) {
			super(object);
		}

	}

	// /**
	// * The Class AthleteAnnounced.
	// */
	// static public class AthleteAnnounced extends FOPEvent {
	//
	// public AthleteAnnounced(Object object) {
	// super(object);
	// }
	//
	// }

	/**
	 * Class WeightChange.
	 */
	static public class WeightChange extends FOPEvent {

		private boolean resultChange;

		public WeightChange(Object origin, Athlete a, Boolean resultChange) {
			super(a, origin);
			this.setResultChange(resultChange);
		}

		public Boolean isResultChange() {
			return this.resultChange;
		}

		public void setResultChange(boolean resultChange) {
			this.resultChange = resultChange;
		}

	}

	protected Athlete athlete;
	/**
	 * When a FOPEvent (for example stopping the clock) is handled, it is often reflected as a series of UIEvents (for example, all the displays running the
	 * clock get told to stop it). The user interface that gave the order doesn't want to be notified again, so we memorize which user interface element created
	 * the original order so it can ignore it.
	 */
	protected Object origin;
	final static Logger logger = (Logger) LoggerFactory.getLogger(FOPEvent.class);
	private AuditActor auditActor;
	private FieldOfPlay fop;
	private String stackTrace;
	private long timestamp;

	public FOPEvent(Athlete athlete, Object origin) {
		this.fop = OwlcmsSession.getFop();
		this.auditActor = AuditActor.capture(origin);
		// if (this.fop == null) {
		// logger.error("no fop {}",LoggerUtils.stackTrace());
		// }
		this.stackTrace = LoggerUtils.stackTrace();
		this.athlete = athlete;
		this.origin = origin;
		this.timestamp = System.currentTimeMillis();
	}

	FOPEvent(Object origin) {
		this(null, origin);
	}

	@Override
	public boolean equals(Object obj) {
		if (this == obj) {
			return true;
		}
		if ((obj == null) || (getClass() != obj.getClass())) {
			return false;
		}
		FOPEvent other = (FOPEvent) obj;
		return Objects.equals(this.athlete, other.athlete) && Objects.equals(this.origin, other.origin);
	}

	public Athlete getAthlete() {
		return this.athlete;
	}

	public AuditActor getAuditActor() {
		return this.auditActor;
	}

	/**
	 * @return the fop
	 */
	public FieldOfPlay getFop() {
		return this.fop;
	}

	public Object getOrigin() {
		return this.origin;
	}

	public String getStackTrace() {
		return this.stackTrace;
	}

	@Override
	public int hashCode() {
		// we use the timestamp otherwise events without a value come out the same
		return Objects.hash(this.athlete, this.origin, this.timestamp, this.getClass());
	}

	/**
	 * Hash codes must not be compared for this: the timestamp is folded into the hash, so distinct events created one
	 * millisecond apart can collide (e.g. unselecting the session and then selecting one).
	 *
	 * @return true if this is the previous event, or an equal event created in the same millisecond
	 */
	boolean isDuplicateOf(FOPEvent previous) {
		return previous != null
		        && (this == previous || (this.timestamp == previous.timestamp && this.equals(previous)));
	}

	void setTimestamp(long timestamp) {
		this.timestamp = timestamp;
	}

	public void setAthlete(Athlete athlete) {
		this.athlete = athlete;
	}

	public void setAuditActor(AuditActor auditActor) {
		this.auditActor = auditActor;
	}

	void setFop(FieldOfPlay fieldOfPlay) {
		this.fop = fieldOfPlay;
	}

	/** Sends the translation key and values; the receiving page translates them in its own language. */
	public static void showEvent(FOPEvent e, FieldOfPlay fop) {
		if (e instanceof DecisionFullUpdate) {
			var rd = (DecisionFullUpdate) e;
			logger.info("Referee Decisions: {} {} {}", rd.ref1, rd.ref2, rd.ref3);
			fop.pushOutUIEvent(new UIEvent.ButtonTest(e, fop, fop,
			        "TestButtons.DecisionFullUpdate",
			        new UIEvent.ButtonTest.Decision(rd.ref1),
			        new UIEvent.ButtonTest.Decision(rd.ref2),
			        new UIEvent.ButtonTest.Decision(rd.ref3)));

		} else if (e instanceof DecisionUpdate) {
			var du = (DecisionUpdate) e;
			logger.info("Referee {} decision: {} ", du.refIndex + 1, du.decision);
			fop.pushOutUIEvent(new UIEvent.ButtonTest(e, fop, fop,
			        "TestButtons.DecisionUpdate",
			        du.refIndex + 1,
			        new UIEvent.ButtonTest.Decision(du.decision)));
		} else if (e instanceof TimeStarted) {
			logger.info("Starting Time");
			fop.pushOutUIEvent(new UIEvent.ButtonTest(e, fop, fop, "TestButtons.TimeStarted"));
		} else if (e instanceof TimeStopped) {
			logger.info("Stopping Time");
			fop.pushOutUIEvent(new UIEvent.ButtonTest(e, fop, fop, "TestButtons.TimeStopped"));
		} else if (e instanceof ForceTime) {
			var ft = (ForceTime) e;
			logger.info("Forcing Time: {}", ft.timeAllowed);
			fop.pushOutUIEvent(new UIEvent.ButtonTest(e, fop, fop, "TestButtons.ForceTime", ft.timeAllowed));
		} else if (e instanceof BreakStarted) {
			var bs = (BreakStarted) e;
			logger.info("Starting Break: {}", bs.breakType);
			fop.pushOutUIEvent(new UIEvent.ButtonTest(e, fop, fop, "TestButtons.BreakStarted", bs.breakType));
		} else if (e instanceof JuryMemberDecisionUpdate) {
			var jmdu = (JuryMemberDecisionUpdate) e;
			logger.info("Jury Member {} decision: {} ", jmdu.refIndex + 1, jmdu.decision);
			fop.pushOutUIEvent(new UIEvent.ButtonTest(e, fop, fop,
			        "TestButtons.JuryMemberDecisionUpdate",
			        jmdu.refIndex + 1,
			        new UIEvent.ButtonTest.Decision(jmdu.decision)));
		} else if (e instanceof JuryDecision) {
			var jd = (JuryDecision) e;
			logger.info("Jury Lift Decision: {}", jd.success);
			fop.pushOutUIEvent(new UIEvent.ButtonTest(e, fop, fop,
			        "TestButtons.JuryDecision",
			        new UIEvent.ButtonTest.Decision(jd.success)));
		} else if (e instanceof SummonReferee) {
			var sr = (SummonReferee) e;
			logger.info("Summon Referee: {}", sr.refNumber == 0 ? "all" : sr.refNumber);
			fop.pushOutUIEvent(new UIEvent.ButtonTest(e, fop, fop,
			        "TestButtons.SummonReferee",
			        sr.refNumber == 0 ? "all" : sr.refNumber));
		} else {
			logger.info("Other Event: {}", e.toString());
			fop.pushOutUIEvent(new UIEvent.ButtonTest(e, fop, fop, null));
		}
	}
}
