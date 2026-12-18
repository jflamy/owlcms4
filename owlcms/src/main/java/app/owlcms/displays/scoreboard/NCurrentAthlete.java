/*******************************************************************************
 * Copyright © 2009-present Jean-François Lamy
 *
 * Licensed under the Non-Profit Open Software License version 3.0  ("NPOSL-3.0")
 * License text at https://opensource.org/licenses/NPOSL-3.0
 *******************************************************************************/
package app.owlcms.displays.scoreboard;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.slf4j.LoggerFactory;

import com.google.common.eventbus.EventBus;
import com.google.common.eventbus.Subscribe;
import com.vaadin.flow.component.AttachEvent;
import com.vaadin.flow.component.DetachEvent;
import com.vaadin.flow.component.Tag;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.dependency.JsModule;

import tools.jackson.databind.node.ArrayNode;

import app.owlcms.data.athlete.Athlete;
import app.owlcms.data.athlete.LiftDefinition.Changes;
import app.owlcms.data.athlete.LiftInfo;
import app.owlcms.data.athlete.XAthlete;
import app.owlcms.data.competition.Competition;
import app.owlcms.data.group.Group;
import app.owlcms.fieldofplay.FOPState;
import app.owlcms.fieldofplay.FieldOfPlay;
import app.owlcms.i18n.Translator;
import app.owlcms.init.OwlcmsFactory;
import app.owlcms.nui.displays.AbstractDisplayPage;
import app.owlcms.nui.lifting.UIEventProcessor;
import app.owlcms.uievents.BreakType;
import app.owlcms.uievents.JuryDeliberationEventType;
import app.owlcms.uievents.UIEvent;
import app.owlcms.uievents.UIEvent.GroupDone;
import app.owlcms.uievents.UIEventSequenceGuard;
import app.owlcms.utils.CSSUtils;
import app.owlcms.utils.JsonUtils;
import app.owlcms.utils.LoggerUtils;
import app.owlcms.utils.StartupUtils;
import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;

/**
 * NCurrentAthlete: feeds the NCurrentAthlete.js web component.
 */
@SuppressWarnings({ "serial", "deprecation" })
@Tag("ncurrentathlete-template")
@JsModule("./components/NCurrentAthlete.js")
public class NCurrentAthlete extends LowerThird {

	final private static Logger logger = (Logger) LoggerFactory.getLogger(NCurrentAthlete.class);
	final private static Logger uiEventLogger = (Logger) LoggerFactory.getLogger("UI" + logger.getName());

	static {
		logger.setLevel(Level.INFO);
		uiEventLogger.setLevel(Level.INFO);
	}
	Map<String, List<String>> urlParameterMap = new HashMap<>();
	private EventBus uiEventBus;
	private long boardStateSequence;
	// guarded by ui.access; see UIEventSequenceGuard
	private final UIEventSequenceGuard orderGuard = new UIEventSequenceGuard();

	public NCurrentAthlete(AbstractDisplayPage page) {
		uiEventLogger.setLevel(Level.INFO);
		OwlcmsFactory.waitDBInitialized();
		setDarkMode(true);
		this.getElement().setProperty("autoversion", StartupUtils.getAutoVersion());
	}

	@Override
	public void doBreak(UIEvent e) {
		uiEventLogger.debug("$$$ currentAthlete calling doBreak()");
		publishState(null);
	}

	@Override
	protected void doBreakLocked(UIEvent e) {
		doBreak(e);
	}

	@Override
	public void doCeremony(UIEvent.CeremonyStarted e) {
		uiEventLogger.debug("$$$ currentAthlete calling doCeremony()");
		publishState(null);
	}

	@Override
	public void reset() {
	}
	
	@Override
	@Subscribe
	public void slaveBreakDone(UIEvent.BreakDone e) {
		UIEventProcessor.uiAccess(this, this.uiEventBus, e, () -> doUpdate(getFop().getCurAthlete(), e));
	}

	@Override
	@Subscribe
	public void slaveCeremonyDone(UIEvent.CeremonyDone e) {
		// logger.trace"------- slaveCeremonyDone {}", e.getCeremonyType());
		uiLog(e);
		UIEventProcessor.uiAccess(this, this.uiEventBus, () -> {
			// revert to current break
			doBreak(null);
		});
	}
	
	@Override
	@Subscribe
	public void slaveCeremonyStarted(UIEvent.CeremonyStarted e) {
		// logger.trace"------- slaveCeremonyStarted {}", e.getCeremonyType());
		uiLog(e);
		UIEventProcessor.uiAccess(this, this.uiEventBus, () -> {
			doCeremony(e);
		});
	}

	@Override
	@Subscribe
	public void slaveDecision(UIEvent.Decision e) {
		uiLog(e);
		UIEventProcessor.uiAccess(this, this.uiEventBus, e, () -> {
			if (e.decision == null) {
				if (logger.isDebugEnabled()) logger.debug("waiting for decision");
				publishState(e.getAthlete(), BoardMode.CURRENT_ATHLETE, null, true);
				return;
			}
			// the decision section state machine shows the athlete under review with the lights
			forwardDecision(e);
		});
	}

	@Override
	@Subscribe
	public void slaveDecisionReset(UIEvent.DecisionReset e) {
		// the decision section state machine decides how long the decision stays
	}

	@Override
	@Subscribe
	public void slaveDownSignal(UIEvent.DownSignal e) {
		uiLog(e);
		UIEventProcessor.uiAccess(this, this.uiEventBus, e, () -> {
			publishState(e.getFop().getCurAthlete(), BoardMode.CURRENT_ATHLETE, null, true);
		});
	}

	@Override
	@Subscribe
	public void slaveGroupDone(GroupDone e) {
		uiLog(e);
		UIEventProcessor.uiAccess(this, this.uiEventBus, e, () -> {
			afterSlaveGroupDone(e);
			publishState(getFop().getPreviousAthlete());
		});
	}

	@Override
	@Subscribe
	public void slaveOrderUpdated(UIEvent.LiftingOrderUpdated e) {
		if (logger.isDebugEnabled()) logger.debug("slaveOrderUpdated called with event: {}", e);
		FieldOfPlay fop = e.getFop();
		FOPState state = fop.getState();
		if (state == FOPState.DOWN_SIGNAL_VISIBLE || state == FOPState.DECISION_VISIBLE) {
			return;
		}
		if (state == FOPState.BREAK && fop.getBreakType() != null && fop.getBreakType().isInterruption()) {
			UIEventProcessor.uiAccess(this, this.uiEventBus, e, () -> {
				if (isStaleOrderEvent(e)) {
					return;
				}
				showInterruption(fop.getBreakType());
			});
			return;
		}
		uiEventLogger.debug("### {} isDisplayToggle={}", this.getClass().getSimpleName(), e.isDisplayToggle());
		UIEventProcessor.uiAccess(this, this.uiEventBus, e, () -> {
			if (isStaleOrderEvent(e)) {
				return;
			}
			doUpdate(e.getAthlete(), e);
		});
	}

	@Override
	@Subscribe
	public void slaveStartBreak(UIEvent.BreakStarted e) {
		UIEventProcessor.uiAccess(this, this.uiEventBus, () -> {
			afterSlaveStartBreak(e);
			doBreak(e);
		});
	}

	@Override
	@Subscribe
	public void slaveStartLifting(UIEvent.StartLifting e) {
		uiLog(e);
		UIEventProcessor.uiAccess(this, this.uiEventBus, e, () -> {
			afterSlaveStartLifting(e);
			setDisplay();
		});
	}

	@Override
	@Subscribe
	public void slaveStopBreak(UIEvent.BreakDone e) {
		UIEventProcessor.uiAccess(this, this.uiEventBus, () -> {
			Athlete a = e.getAthlete();
			doUpdate(a, e);
		});
	}

	@Override
	@Subscribe
	public void slaveSwitchGroup(UIEvent.SwitchGroup e) {
		uiLog(e);
		UIEventProcessor.uiAccess(this, this.uiEventBus, () -> {
			if (this.orderGuard.isStale(e.getSequence())) {
				return;
			}
			syncWithFOP(e);
		});
	}

	private boolean isStaleOrderEvent(UIEvent.LiftingOrderUpdated e) {
		long lastApplied = this.orderGuard.getLastApplied();
		boolean stale = this.orderGuard.isStale(e.getSequence());
		if (stale) {
			logger.debug("dropping out-of-order LiftingOrderUpdated seq={} lastApplied={}", e.getSequence(), lastApplied);
		}
		return stale;
	}

	@Override
	@Subscribe
	public void slaveJuryNotification(UIEvent.JuryNotification e) {
		BreakType breakType = breakTypeFromJuryNotification(e);
		if (breakType != null) {
			uiLog(e);
			UIEventProcessor.uiAccess(this, this.uiEventBus, e, () -> {
				// a deliberation or challenge shows the athlete under review (state machine), other interruptions
				// their message
				afterSlaveJuryNotification(e);
				showInterruption(breakType);
			});
			return;
		}
		super.slaveJuryNotification(e);
	}

	private BreakType breakTypeFromJuryNotification(UIEvent.JuryNotification e) {
		JuryDeliberationEventType eventType = e.getDeliberationEventType();
		if (eventType == null) {
			return null;
		}
		switch (eventType) {
			case START_DELIBERATION:
				return BreakType.JURY;
			case CHALLENGE:
				return BreakType.CHALLENGE;
			case MARSHALL:
				return BreakType.MARSHAL;
			case TECHNICAL_PAUSE:
				return BreakType.TECHNICAL;
			default:
				return null;
		}
	}

	private void showInterruption(BreakType breakType) {
		publishState(null, BoardMode.INTERRUPTION, breakType, false);
	}
	
	@Override
	protected void doEmpty() {
		//super.doEmpty();
		if (logger.isDebugEnabled()) logger.debug("doEmpty() {}", LoggerUtils.whereFrom());
		setDisplay();
	}

	@Override
	protected void doUpdate(Athlete a, UIEvent e) {
		if (logger.isDebugEnabled()) logger.debug("doUpdate called with athlete: {} {}", a, LoggerUtils.whereFrom());
		publishState(a);
	}

	public String formatTeam(Athlete a) {
		String team = a.getTeam();
		if (team != null && !team.isBlank()) {
			return team;
		} else {
			return "";
		}
	}

	@Override
	protected void onAttach(AttachEvent attachEvent) {
		FieldOfPlay fop = getFop();
		// Timer elements are injected by Vaadin @Id after setFop() was called.
		// Re-propagate FOP to timer elements now that they're available.
		propagateFopToTimerElements(fop);
		setId("ncurrentathlete-" + fop.getName());
		init();
		computeStylesDir(this);

		syncWithFOP(new UIEvent.SwitchGroup(fop.getGroup(), fop.getState(), fop.getCurAthlete(), this, fop));
		// we listen on uiEventBus.
		this.uiEventBus = uiEventBusRegister(this, fop);
		this.getElement().setProperty("platformName", CSSUtils.sanitizeCSSClassName(fop.getName()));
		this.getElement().setProperty("logoSrc", getLogoSrc());
	}

	@Override
	protected void onDetach(DetachEvent detachEvent) {
		super.onDetach(detachEvent);
	}

	@Override
	protected void updateDisplay(String liftType, FieldOfPlay fop) {
		updateDisplay(liftType, fop, null);
	}

	protected void updateDisplay(String liftType, FieldOfPlay fop, Athlete a) {
		publishState(a);
	}


	private String formatAttempt(Integer attemptNo) {
		String liftType = attemptNo >= 3 ? Translator.translate("Clean_and_Jerk")
		        : Translator.translate("Snatch");
		String translate = Translator.translate("AttemptBoard_attempt_number", (attemptNo % 3) + 1);
		return liftType + "<br>" + translate;
	}
	
	private String formatKg(String total) {
		return (total == null || total.trim().isEmpty()) ? "-"
		        : (total.startsWith("-") ? "(" + total.substring(1) + ")" : total);
	}
	
	/**
	 * @param curLift the lift shown as current (the next one), or as reviewed, counted from 0
	 * @param review  true for the athlete under review: the reviewed lift is never highlighted as current
	 * @param outcome the outcome of the reviewed lift, shown before it is recorded; null when unknown
	 */
	private IndicatorState buildIndicators(Athlete a, FieldOfPlay fop, int curLift, boolean review, Boolean outcome) {
		XAthlete x = new XAthlete(a);
		ArrayNode snIndicators = JsonUtils.array();
		ArrayNode snIndicatorClasses = JsonUtils.array();
		ArrayNode cjIndicators = JsonUtils.array();
		ArrayNode cjIndicatorClasses = JsonUtils.array();

		int ix = 0;
		for (LiftInfo i : x.getRequestInfoArray()) {
			String stringValue = i.getStringValue();
			String trim = stringValue != null ? stringValue.trim() : "";
			String className = "empty";
			String value = "";

			if (i.getChangeNo() >= 0) {
				switch (Changes.values()[i.getChangeNo()]) {
					case ACTUAL:
						if (!trim.isEmpty()) {
							if (trim.contentEquals("-") || trim.contentEquals("0")) {
								className = "red";
								value = "-";
							} else {
								boolean failed = stringValue != null && stringValue.startsWith("-");
								className = failed ? "red" : "white";
								value = formatKg(stringValue);
							}
						}
						break;
					default:
						if (stringValue != null && !trim.isEmpty()) {
								if (i.getLiftNo() == curLift) {
									if (outcome != null) {
										className = outcome ? "white" : "red";
									} else if (!review && fop.getState() != FOPState.DECISION_VISIBLE) {
										className = "current";
									} else {
										className = "empty";
									}
							} else {
								className = "empty";
							}
							value = stringValue;
						}
						break;
				}
			}

			if (ix < 3) {
				JsonUtils.set(snIndicators, ix, value);
				JsonUtils.set(snIndicatorClasses, ix, className);
			} else {
				JsonUtils.set(cjIndicators, ix % 3, value);
				JsonUtils.set(cjIndicatorClasses, ix % 3, className);
			}
			ix++;
		}
		return new IndicatorState(snIndicators, snIndicatorClasses, cjIndicators, cjIndicatorClasses);
	}

	private static class IndicatorState {

		private final ArrayNode cjIndicatorClasses;
		private final ArrayNode cjIndicators;
		private final ArrayNode snIndicatorClasses;
		private final ArrayNode snIndicators;

		private IndicatorState(ArrayNode snIndicators, ArrayNode snIndicatorClasses, ArrayNode cjIndicators,
		        ArrayNode cjIndicatorClasses) {
			this.snIndicators = snIndicators;
			this.snIndicatorClasses = snIndicatorClasses;
			this.cjIndicators = cjIndicators;
			this.cjIndicatorClasses = cjIndicatorClasses;
		}
	}
	
	protected void init() {
		FieldOfPlay fop = getFop();
		logger.trace("{}Starting result board", FieldOfPlay.getLoggingName(fop));
		setId("scoreboard-" + fop.getName());
		setWideTeamNames(false);
		this.getElement().setProperty("competitionName", Competition.getCurrent().getCompetitionName());
		setTranslationMap();
	}
	
	private void setDisplay() {
		publishState(null);
	}

	@Override
	protected void republish() {
		publishState(null);
	}

	private void publishState(Athlete eventAthlete) {
		FieldOfPlay fop = getFop();
		publishState(eventAthlete, computeBoardMode(fop.getState(), fop.getBreakType(), fop.getCeremonyType()),
		        fop.getBreakType(), false);
	}

	/**
	 * While the decision section state machine shows a decision or a review, the athlete under review is shown with
	 * the referee lights, the jury circles and the review label; otherwise the board follows the platform.
	 */
	private void publishState(Athlete eventAthlete, BoardMode mode, BreakType breakType, boolean attemptedLift) {
		FieldOfPlay fop = getFop();
		if (isReviewShown()) {
			publishReview(fop);
			return;
		}
		FOPState fopState = fop.getState();
		if (logger.isDebugEnabled()) logger.debug("setting board mode {} {}", mode.name(), LoggerUtils.whereFrom());
		Group group = fop.getGroup();
		Athlete athlete = mode == BoardMode.SESSION_DONE ? fop.getPreviousAthlete()
		        : eventAthlete != null ? eventAthlete : fop.getCurAthlete();
		CurrentAthleteState.Builder builder = CurrentAthleteState.builder(++this.boardStateSequence, mode.name())
		        .groupDescription(groupDescription(fop))
		        .showAthleteClock((fopState == FOPState.CURRENT_ATHLETE_DISPLAYED
		                || fopState == FOPState.TIME_RUNNING || fopState == FOPState.TIME_STOPPED
		                || mode == BoardMode.LIFT_COUNTDOWN_CEREMONY)
		                && (mode == BoardMode.CURRENT_ATHLETE || mode == BoardMode.LIFT_COUNTDOWN_CEREMONY)
		                && !attemptedLift)
		        .showAttemptResults(mode == BoardMode.CURRENT_ATHLETE || mode == BoardMode.SESSION_DONE)
		        .showBreakClock(mode == BoardMode.INTRO_COUNTDOWN || mode == BoardMode.LIFT_COUNTDOWN
		                || mode == BoardMode.CEREMONY)
		        .showDecisions(false)
		        .showDetails(mode == BoardMode.CURRENT_ATHLETE);

		if (athlete != null && (mode == BoardMode.CURRENT_ATHLETE || mode == BoardMode.SESSION_DONE)) {
			IndicatorState indicators = buildIndicators(athlete, fop, athlete.getAttemptsDone(), false, null);
			builder.snIndicators(indicators.snIndicators)
			        .snIndicatorClasses(indicators.snIndicatorClasses)
			        .cjIndicators(indicators.cjIndicators)
			        .cjIndicatorClasses(indicators.cjIndicatorClasses);
		}

		if (mode == BoardMode.SESSION_DONE) {
			builder.fullName(group != null ? Translator.translate("Group_number_done", group.toString()) : "");
		} else if (mode == BoardMode.CURRENT_ATHLETE && athlete != null) {
			builder.fullName(athlete.getFullName())
			        .team(formatTeam(athlete))
			        .lift(formatAttempt(attemptedLift ? fop.getLiftsDoneAtLastStart() : athlete.getAttemptsDone()));
		} else if (mode == BoardMode.WAIT) {
			builder.fullName(Translator.translate("Scoreboard.WaitingNextGroup"));
		} else {
			builder.fullName(inferMessage(breakType,
			        mode == BoardMode.INTERRUPTION ? null : fop.getCeremonyType(), true));
		}

		publish(builder);
	}

	private void publishReview(FieldOfPlay fop) {
		Athlete athlete = getReviewedAthlete();
		int liftIndex = getReviewedLiftIndex(fop);
		IndicatorState indicators = buildIndicators(athlete, fop, liftIndex, true, getReviewOutcome());
		CurrentAthleteState.Builder builder = CurrentAthleteState
		        .builder(++this.boardStateSequence, BoardMode.CURRENT_ATHLETE.name())
		        .groupDescription(groupDescription(fop))
		        .review(true)
		        .showAttemptResults(true)
		        .showDecisions(true)
		        .showDetails(true)
		        .decisions(getRefereeLights(fop))
		        .juryDecisions(getJuryLights(fop))
		        .juryLabel(getReviewStatus())
		        .verdict(getJuryVerdict(), getVerdictText(), getVerdictRule())
		        .fullName(athlete.getFullName())
		        .team(formatTeam(athlete))
		        .lift(formatAttempt(liftIndex))
		        .snIndicators(indicators.snIndicators)
		        .snIndicatorClasses(indicators.snIndicatorClasses)
		        .cjIndicators(indicators.cjIndicators)
		        .cjIndicatorClasses(indicators.cjIndicatorClasses);
		publish(builder);
	}

	private String groupDescription(FieldOfPlay fop) {
		Group group = fop.getGroup();
		if (group == null) {
			return null;
		}
		String description = group.getDescription();
		return description != null ? description : Translator.translate("Group_number", group.getName());
	}

	private void publish(CurrentAthleteState.Builder builder) {
		this.getElement().setPropertyJson("boardState", builder.build().toJson());
		this.getUI().ifPresent(UI::push);
	}

	private void syncWithFOP(UIEvent.SwitchGroup e) {
		switch (e.getState()) {
			case INACTIVE:
				doEmpty();
				break;
			case BREAK:
				if (e.getGroup() == null) {
					doEmpty();
				} else {
					doBreak(e);
				}
				break;
			default:
				doUpdate(e.getAthlete(), e);
		}
	}
}
