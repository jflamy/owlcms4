/*******************************************************************************
 * Copyright © 2009-present Jean-François Lamy
 *
 * Licensed under the Non-Profit Open Software License version 3.0  ("NPOSL-3.0")
 * License text at https://opensource.org/licenses/NPOSL-3.0
 *******************************************************************************/
package app.owlcms.displays.attemptboard;

import java.text.MessageFormat;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Timer;
import java.util.TimerTask;
import java.util.stream.Collectors;

import org.slf4j.LoggerFactory;

import com.google.common.eventbus.EventBus;
import com.google.common.eventbus.Subscribe;
import com.vaadin.flow.component.AttachEvent;
import com.vaadin.flow.component.ClientCallable;
import com.vaadin.flow.component.DetachEvent;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.littemplate.LitTemplate;
import com.vaadin.flow.component.template.Id;
import com.vaadin.flow.dom.Element;
import com.vaadin.flow.router.HasDynamicTitle;
import com.vaadin.flow.theme.lumo.Lumo;

import tools.jackson.databind.node.ObjectNode;

import app.owlcms.apputils.SoundUtils;
import app.owlcms.apputils.queryparameters.DisplayParameters;
import app.owlcms.components.elements.AthleteTimerElement;
import app.owlcms.components.elements.BreakTimerElement;
import app.owlcms.components.elements.DecisionElement;
import app.owlcms.components.elements.PlatesElement;
import app.owlcms.data.athlete.Athlete;
import app.owlcms.data.athlete.AthleteRepository;
import app.owlcms.data.athlete.EligibleForIndividualRankingStatus;
import app.owlcms.data.category.Category;
import app.owlcms.data.competition.Competition;
import app.owlcms.data.config.FeatureSwitch;
import app.owlcms.data.group.Group;
import app.owlcms.data.records.PersonalRecords;
import app.owlcms.data.records.RecordEvent;
import app.owlcms.data.team.Team;
import app.owlcms.displays.DecisionDisplayRules;
import app.owlcms.displays.video.StylesDirSelection;
import app.owlcms.fieldofplay.FOPState;
import app.owlcms.i18n.Translator;
import app.owlcms.fieldofplay.FieldOfPlay;
import app.owlcms.init.OwlcmsFactory;
import app.owlcms.nui.lifting.UIEventProcessor;
import app.owlcms.nui.shared.HasBoardMode;
import app.owlcms.nui.shared.SafeEventBusRegistration;
import app.owlcms.simulation.CompetitionSimulator;
import app.owlcms.uievents.BreakDisplay;
import app.owlcms.uievents.BreakType;
import app.owlcms.uievents.CeremonyType;
import app.owlcms.uievents.JuryRejectionReasons;
import app.owlcms.uievents.ReviewLabels;
import app.owlcms.uievents.UIEvent;
import app.owlcms.uievents.UIEventSequenceGuard;
import app.owlcms.utils.CSSUtils;
import app.owlcms.utils.JsonUtils;
import app.owlcms.utils.LoggerUtils;
import app.owlcms.utils.StartupUtils;
import app.owlcms.utils.URLUtils;
import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;

/**
 * Attempt board.
 */

@SuppressWarnings({ "serial", "deprecation" })

public abstract class AbstractAttemptBoard extends LitTemplate implements
        DisplayParameters, SafeEventBusRegistration, UIEventProcessor, BreakDisplay, HasDynamicTitle,
        StylesDirSelection, HasBoardMode {

	protected final static Logger logger = (Logger) LoggerFactory.getLogger(AbstractAttemptBoard.class);
	protected final static Logger uiEventLogger = (Logger) LoggerFactory.getLogger("UI" + logger.getName());
	private static final DateTimeFormatter CLIENT_TIME_FORMATTER = DateTimeFormatter.ofPattern("HH:mm:ss.SSS")
			.withZone(ZoneId.systemDefault());

	static {
		logger.setLevel(Level.INFO);
		uiEventLogger.setLevel(Level.INFO);
	}

	/*
	 * The following 3 items need to be injected in the LitTemplate. Vaadin will create the slots and perform the injection based on the @Id annotation.
	 */
	@Id("athleteTimer")
	protected AthleteTimerElement athleteTimer; // created by Flow during template instantiation
	@Id("breakTimer")
	protected BreakTimerElement breakTimer; // created by Flow during template instantiation
	@Id("decisions")
	protected DecisionElement decisions; // created by Flow during template instantiation
	/** the jury decisions option of the board, null when the page does not set it (boards without jury votes) */
	private Boolean showJuryDecisionsRequested;
	private boolean athletePictures;
	protected String routeParameter;
	protected boolean teamFlags;
	protected EventBus uiEventBus;
	Map<String, List<String>> urlParameterMap = new HashMap<>();
	private boolean silenced;
	private boolean downSilenced;
	private boolean groupDone;
	private boolean publicFacing;
	private boolean showBarbell;
	private boolean hideJuryNotifications;
	private boolean video;
	private boolean publicDisplay;
	private FieldOfPlay fop;
	private Group group;
	private boolean abbreviatedName;
	private UI ui;
	private Dialog juryNotificationDialog;
	private Timer juryNotificationTimer;
	private long boardStateSequence;
	private boolean decisionLightsVisible;
	private AttemptBoardState lastBoardState;
	private Long pendingOrderEventSequence;
	private final AttemptBoardRenderCheck renderCheck = new AttemptBoardRenderCheck();
	private Timer renderCheckTimer;
	// guarded by ui.access; see UIEventSequenceGuard
	private final UIEventSequenceGuard orderGuard = new UIEventSequenceGuard();

	/**
	 * Instantiates a new attempt board.
	 */
	public AbstractAttemptBoard() {
		OwlcmsFactory.waitDBInitialized();
		// logger.debug("AttemptBoard new {}", LoggerUtils.whereFrom());
		// athleteTimer.setOrigin(this);
		this.getElement().setProperty("kgSymbol", Translator.translate("KgSymbol"));
		this.getElement().setProperty("STOP", Translator.translate("STOP"));
		// breakTimer.setParent("attemptBoard");
		checkImages();
		// js files add the build number to file names in order to prevent cache
		// collisions
		this.getElement().setProperty("autoversion", StartupUtils.getAutoVersion());

		overrideColors(this.getElement());
	}

	@Override
	public void doBreak(UIEvent e) {
		FieldOfPlay fop = getFop();
		UIEventProcessor.uiAccess(this, this.uiEventBus, () -> {
			try {
				if (isReviewDisplayHeld()) {
					// break before clean and jerk while the jury votes on the last snatch: ReviewDisplayDone shows it
					return;
				}
				publish(buildBreakState(fop));
				uiEventLogger.debug("$$$ attemptBoard calling doBreak()");
			} catch (Throwable e1) {
				LoggerUtils.logError(logger, e1);
			}
		});
	}

	@Override
	public void doCeremony(UIEvent.CeremonyStarted e) {
		FieldOfPlay fop = getFop();
		UIEventProcessor.uiAccess(this, this.uiEventBus, () -> {
			publish(buildBreakState(fop));
		});
	}

	public DecisionElement getDecisions() {
		return this.decisions;
	}

	/**
	 * The jury decisions option of the board (URL parameter or display dialog). It only takes effect while the
	 * platform has a jury, and is applied again when the jury size changes, so that a board opened before the jury was
	 * set up shows the jury votes without being reloaded.
	 *
	 * @param requested true to show the jury votes when there is a jury
	 */
	public void setShowJuryDecisionsRequested(boolean requested) {
		this.showJuryDecisionsRequested = requested;
		applyShowJuryDecisions(getFop());
	}

	private void applyShowJuryDecisions(FieldOfPlay fop) {
		if (this.showJuryDecisionsRequested == null || this.decisions == null) {
			return;
		}
		int jurySize = fop != null ? fop.getJurySize() : 0;
		this.decisions.setShowJuryDecisions(
		        DecisionDisplayRules.showJuryDecisionsOnAttemptBoard(jurySize, this.showJuryDecisionsRequested));
	}

	/** The jury size changed on Jury Control: the jury votes are shown or hidden accordingly. */
	@Subscribe
	public void slaveJurySizeChanged(UIEvent.JurySizeChanged e) {
		UIEventProcessor.uiAccess(this, this.uiEventBus, () -> applyShowJuryDecisions(e.getFop()));
	}

	@Override
	final public FieldOfPlay getFop() {
		return this.fop;
	}

	@Override
	final public Group getGroup() {
		return this.group;
	}

	@Override
	public String getPageTitle() {
		String suffix = FieldOfPlay.getFopNameIfMultiple(getFop());
		return Translator.translate("Attempt") + suffix;
	}

	@Override
	final public String getRouteParameter() {
		return this.routeParameter;
	}

	@Override
	public final boolean isAbbreviatedName() {
		return this.abbreviatedName;
	}

	@Override
	public boolean isDarkMode() {
		return true;
	}

	@Override
	public boolean isDownSilenced() {
		return this.downSilenced;
	}

	/**
	 * @return the publicFacing
	 */
	public boolean isPublicFacing() {
		return this.publicFacing;
	}

	/**
	 * @return the showBarbell
	 */
	public boolean isShowBarbell() {
		return this.showBarbell;
	}

	@Override
	public boolean isSilenced() {
		return this.silenced;
	}

	@Override
	public boolean isVideo() {
		return this.video;
	}

	@Override
	final public void setAbbreviatedName(boolean b) {
		this.abbreviatedName = b;
	}

	@Override
	final public void setDarkMode(boolean dark) {
		// always dark, see #isDarkMode
	}

	@Override
	public void setDownSilenced(boolean downSilenced) {
		this.decisions.setSilenced(downSilenced);
		this.downSilenced = downSilenced;
	}

	@Override
	public void setEmFontSize(Double emFontSize) {
	}

	@Override
	final public void setFop(FieldOfPlay fop) {
		this.fop = fop;
		// Propagate FOP to timer elements so they can register on the correct event bus
		propagateFopToTimerElements(fop);
		applyShowJuryDecisions(fop);
		if (fop != null && getUI().isPresent()) {
			syncWithFOP(fop);
		}
	}

	/**
	 * Propagate FOP to timer elements (BreakTimerElement, AthleteTimerElement, DecisionElement).
	 * Timer elements must have their FOP set before they attach to register on the correct event bus.
	 * @param fop the field of play to propagate
	 */
	protected void propagateFopToTimerElements(FieldOfPlay fop) {
		if (this.breakTimer != null) {
			this.breakTimer.setFop(fop);
		}
		if (this.athleteTimer != null) {
			this.athleteTimer.setOrigin(this);
			this.athleteTimer.setFop(fop);
		}
		if (this.decisions != null) {
			this.decisions.setFop(fop);
			// with a jury, the board stays on the athlete under review while the announcer moves to the next athlete
			this.decisions.getDecisionState().setHoldForReview(true);
		}
	}

	@Override
	public void setGroup(Group group) {
		this.group = group;

	}

	@Override
	public void setLeadersDisplay(boolean showLeaders) {
	}

	@Override
	public void setPublicDisplay(boolean publicDisplay) {
		this.publicDisplay = publicDisplay;
	}

	/**
	 * @param publicFacing the publicFacing to set
	 */
	public void setPublicFacing(boolean publicFacing) {
		this.getElement().setProperty("publicFacing", true);
		this.decisions.setPublicFacing(publicFacing);
		this.publicFacing = publicFacing;
	}

	@Override
	public void setRecordsDisplay(boolean showRecords) {
	}

	@Override
	public void setRouteParameter(String routeParameter) {
		this.routeParameter = routeParameter;
		if (routeParameter != null && routeParameter.contentEquals("video")) {
			setVideo(true);
		}
	}

	/**
	 * @param showBarbell the showBarbell to set
	 */
	public void setShowBarbell(boolean showBarbell) {
		this.getElement().setProperty("showBarbell", true);
		this.showBarbell = showBarbell;
	}

	@Override
	public void setSilenced(boolean silenced) {
		this.athleteTimer.setSilenced(silenced);
		this.breakTimer.setSilenced(silenced);
		this.silenced = silenced;
	}

	@Override
	public void setTeamWidth(Double tw) {
	}

	@Override
	public void setVideo(boolean b) {
		this.video = b;
	}

	@Subscribe
	public void slaveBarbellOrPlatesChanged(UIEvent.BarbellOrPlatesChanged e) {
		UIEventProcessor.uiAccess(this, this.uiEventBus, e, () -> {
			if (!decisionOwnsDisplay()) {
				syncWithFOP(getFop());
			}
		});
	}

	@Subscribe
	public void slaveCeremonyDone(UIEvent.CeremonyDone e) {
		UIEventProcessor.uiAccess(this, this.uiEventBus, () -> {
			syncWithFOP(e.getFop());
		});
	}

	@Subscribe
	public void slaveCeremonyStarted(UIEvent.CeremonyStarted e) {
		UIEventProcessor.uiAccess(this, this.uiEventBus, () -> {
			syncWithFOP(e.getFop());
		});
	}

	@Subscribe
	public void slaveDecision(UIEvent.Decision e) {
		uiEventLogger.debug("### {} {} {} {}", this.getClass().getSimpleName(), e.getClass().getSimpleName(),
		        this.getOrigin(), e.getOrigin());
		UIEventProcessor.uiAccess(this, this.uiEventBus, e, () -> {
			// records only: athlete fields stay frozen so the board matches the decision being shown
			publishDecisionState(e);
		});
	}

	@Subscribe
	public void slaveDecisionReset(UIEvent.DecisionReset e) {
		uiEventLogger.debug("### {} {} {} {}", this.getClass().getSimpleName(), e.getClass().getSimpleName(),
		        this.getOrigin(), e.getOrigin());
	}

	/**
	 * The board was kept on the athlete under review, with the referee and jury decisions, while the competition flow
	 * moved on: show the current state of the platform.
	 */
	@Subscribe
	public void slaveReviewDisplayDone(UIEvent.ReviewDisplayDone e) {
		uiEventLogger.debug("### {} {} {} {}", this.getClass().getSimpleName(), e.getClass().getSimpleName(),
		        this.getOrigin(), e.getOrigin());
		UIEventProcessor.uiAccess(this, this.uiEventBus, () -> {
			if (!isReviewDisplayHeld()) {
				syncWithFOP(getFop());
			}
		});
	}

	/**
	 * Multiple attempt boards and athlete-facing boards can co-exist. We need to show down on the slave devices -- the master device is the one where
	 * refereeing buttons are attached.
	 *
	 * @param e
	 */
	@Subscribe
	public void slaveDownSignal(UIEvent.DownSignal e) {
		uiEventLogger.debug("### {} {} {} {}", this.getClass().getSimpleName(), e.getClass().getSimpleName(),
		        this.getOrigin(), e.getOrigin());
		if (FeatureSwitch.PLAYWRIGHT.isEffective()) {
			logger./*playwright*/warn("{}attemptBoard slaveDownSignal received origin={} self={}", FieldOfPlay.getLoggingName(getFop()),
			        e.getOrigin(), this.getOrigin());
		}
		// Make the decision element container visible on the UI thread, in order with
		// the subsequent Decision/Reset events. (A previous version used a detached
		// thread here, which queued this property change out of order.)
		UIEventProcessor.uiAccess(this, this.uiEventBus, e, () -> {
			publishDecisionState(e);
		});
	}

	@Subscribe
	public void slaveInitialDecision(UIEvent.InitialDecision e) {
		uiEventLogger.debug("### {} {} {} {}", this.getClass().getSimpleName(), e.getClass().getSimpleName(),
		        this.getOrigin(), e.getOrigin());
		if (FeatureSwitch.PLAYWRIGHT.isEffective()) {
			logger./*playwright*/warn("{}attemptBoard slaveInitialDecision received origin={} self={} goodLift={} timingPolicy={}",
			        FieldOfPlay.getLoggingName(getFop()), e.getOrigin(), this.getOrigin(), e.decision, e.getTimingPolicy());
		}
		UIEventProcessor.uiAccess(this, this.uiEventBus, e, () -> {
			publishDecisionState(e);
		});
	}

	@Subscribe
	public void slaveGroupDone(UIEvent.GroupDone e) {
		uiEventLogger.debug("### {} {} {} {}", this.getClass().getSimpleName(), e.getClass().getSimpleName(),
		        this.getOrigin(), e.getOrigin());
		UIEventProcessor.uiAccess(this, this.uiEventBus, e, () -> {
			if (isReviewDisplayHeld()) {
				// the jury votes on the last lift of the session: ReviewDisplayDone shows the end of the session
				return;
			}
			Group g = e.getGroup();
			publish(buildDoneState(g));
			setDone(true);
		});
	}

	/**
	 * Seven-person Adjudication Panel: show or hide the review vote during the jury break. The lights themselves are
	 * driven by the decision element.
	 */
	@Subscribe
	public void slavePanelVoteCalled(UIEvent.PanelVoteCalled e) {
		if (e.getRef() == 0) {
			republishReviewBreak();
		}
	}

	@Subscribe
	public void slavePanelVoteUpdate(UIEvent.PanelVoteUpdate e) {
		republishReviewBreak();
	}

	private void republishReviewBreak() {
		FieldOfPlay fop = getFop();
		UIEventProcessor.uiAccess(this, this.uiEventBus, () -> {
			if (fop != null && fop.getState() == FOPState.BREAK) {
				publish(buildBreakState(fop));
			}
		});
	}

	public void setHideJuryNotifications(boolean hideJuryNotifications) {
		this.hideJuryNotifications = hideJuryNotifications;
	}

	@Subscribe
	public void slaveJuryNotification(UIEvent.JuryNotification e) {
		if (this.hideJuryNotifications || e.isWaitForAnnouncer()) {
			return;
		}
		UIEventProcessor.uiAccess(this, this.uiEventBus, () -> {
			String statusKey = e.getReversalStatusKey();
			String reversalText = statusKey != null ? Translator.translate(statusKey) : "";
			int previousAttemptNo;
			switch (e.getDeliberationEventType()) {
				case BAD_LIFT:
					previousAttemptNo = e.getAthlete().getAttemptsDone() - 1;
					// the technical rule relied upon, when the Jury Chair gave it (TCRR 7.5.7)
					String rule = JuryRejectionReasons.label(e.getReasonCode());
					showJuryNotification(reversalText, Translator.translate("JuryDialog.BadLiftLabel"), e.getAthlete(),
					        formatAttemptByIndex(previousAttemptNo), false, "failNotification",
					        Competition.juryOutcomeCardDuration, rule);
					break;
				case GOOD_LIFT:
					previousAttemptNo = e.getAthlete().getAttemptsDone() - 1;
					// a Good Lift has a reason only when the referees' decision stands as called
					showJuryNotification(reversalText, Translator.translate("JuryDialog.GoodLiftLabel"), e.getAthlete(),
					        formatAttemptByIndex(previousAttemptNo), e.getNewRecord(), "successNotification",
					        Competition.juryOutcomeCardDuration, JuryRejectionReasons.label(e.getReasonCode()));
					break;
				default:
					break;
			}

		});
	}

	@Subscribe
	public void slaveOrderUpdated(UIEvent.LiftingOrderUpdated e) {
		uiEventLogger.debug("### {} {} {} {}", this.getClass().getSimpleName(), e.getClass().getSimpleName(),
		        this.getOrigin(), e.getOrigin());
		if (FeatureSwitch.ATTEMPT_TRACES.isEffective()) {
			logger.warn("{}attemptBoard order received board={} seq={} athlete={} startNumber={} weight={} requested={} changedWeight={} attached={}",
					FieldOfPlay.getLoggingName(getFop()), traceBoardId(), e.getSequence(), e.getAthlete(),
					e.getAthlete() != null ? e.getAthlete().getStartNumber() : null,
					e.getAthlete() != null ? e.getAthlete().getNextAttemptRequestedWeight() : null,
					e.getAthlete() != null ? e.getAthlete().getNextAttemptRequestedWeight() : null,
					e.getNewWeight(), getUI().isPresent());
		}
		FieldOfPlay fop = e.getFop();
		FOPState state = fop.getState();
		BreakType breakType = state == FOPState.BREAK ? fop.getBreakType() : null;
		CeremonyType ceremonyType = fop.getCeremonyType();
		Group group = fop.getGroup();
		Athlete athlete = e.isDisplayToggle() ? e.getAthlete() : fop.getCurAthlete();
		Integer requestedWeight = athlete != null ? athlete.getNextAttemptRequestedWeight() : null;
		UIEventProcessor.uiAccess(this, this.uiEventBus, e, () -> {
			if (isStaleOrderEvent(e)) {
				return;
			}
			boolean attemptTraces = FeatureSwitch.ATTEMPT_TRACES.isEffective();
			if (attemptTraces) {
				if (this.pendingOrderEventSequence != null) {
					logger.warn("{}attemptBoard order superseded board={} eventSeq={} byEventSeq={}",
					        FieldOfPlay.getLoggingName(fop), traceBoardId(), this.pendingOrderEventSequence,
					        e.getSequence());
				}
				this.pendingOrderEventSequence = e.getSequence();
				logger.debug("{}attemptBoard order applying seq={} state={} athlete={} requested={}",
						FieldOfPlay.getLoggingName(fop), e.getSequence(), state, fop.getCurAthlete(),
						fop.getCurAthlete() != null ? fop.getCurAthlete().getNextAttemptRequestedWeight() : null);
			}
			uiEventLogger.debug("### {} {} isDisplayToggle={}", state, this.getClass().getSimpleName(),
			        e.isDisplayToggle());
			if (isReviewDisplayHeld()) {
				// the board stays on the athlete under review; ReviewDisplayDone shows the current athlete
				if (attemptTraces) {
					logger.warn("{}attemptBoard order deferred board={} eventSeq={} review display held",
					        FieldOfPlay.getLoggingName(fop), traceBoardId(), e.getSequence());
				}
			} else if (state == FOPState.DOWN_SIGNAL_VISIBLE || state == FOPState.DECISION_VISIBLE) {
				if (attemptTraces) {
					logger.warn("{}attemptBoard order deferred board={} eventSeq={} state={}",
					        FieldOfPlay.getLoggingName(fop), traceBoardId(), e.getSequence(), state);
				}
			} else if (state == FOPState.BREAK) {
				if (e.isDisplayToggle()) {
					setDecisionLightsVisible(false, e);
					publish(buildAthleteState(athlete, fop, state, breakType, requestedWeight));
				} else {
					publish(buildBreakState(fop, state, breakType, ceremonyType, athlete, group, requestedWeight));
				}
			} else if (state == FOPState.INACTIVE) {
				publish(buildInactiveState(fop));
			} else if (!e.isCurrentDisplayAffected()) {
				// same as next case
				// logging to see if this ever occurs
				logger.info(">>>>> isCurrentDisplayAffected false");
				setDecisionLightsVisible(false, e);
				publish(buildAthleteState(athlete, fop, state, breakType, requestedWeight));
			} else {
				setDecisionLightsVisible(false, e);
				publish(buildAthleteState(athlete, fop, state, breakType, requestedWeight));
			}
		});
	}

	@ClientCallable
	public void attemptBoardWeightRendered(String sequence, String weightUsedForRendering, Double clientEpochMillis,
			String renderedStartNumber, String renderedWeight, String mode, boolean weightVisible) {
		if (!FeatureSwitch.ATTEMPT_TRACES.isEffective()) {
			return;
		}
		String clientTime = clientEpochMillis == null ? "" : CLIENT_TIME_FORMATTER
				.format(Instant.ofEpochMilli(clientEpochMillis.longValue()));
		logger.warn("{}attemptBoard weight rendered board={} seq={} startNumber={} weight={} rendered={} mode={} weightVisible={} clientTime={}",
				FieldOfPlay.getLoggingName(getFop()), traceBoardId(), sequence, renderedStartNumber,
				weightUsedForRendering, renderedWeight, mode, weightVisible, clientTime);
		if (CompetitionSimulator.isRunning()) {
			String failure = this.renderCheck.rendered(sequence, weightUsedForRendering, renderedStartNumber,
			        renderedWeight, mode, weightVisible, System.nanoTime() / 1_000_000);
			logRenderFailure("MISMATCH", failure);
		}
	}

	@ClientCallable
	public void decisionBoardRendered(String sequence, String mode, boolean decisionVisible, String shownSections,
	        Double clientEpochMillis) {
		if (!FeatureSwitch.ATTEMPT_TRACES.isEffective()) {
			return;
		}
		String clientTime = clientEpochMillis == null ? "" : CLIENT_TIME_FORMATTER
		        .format(Instant.ofEpochMilli(clientEpochMillis.longValue()));
		logger./**/warn("{}attemptBoard decisionBoard rendered board={} seq={} mode={} decisionVisible={} shown={} clientTime={}",
		        FieldOfPlay.getLoggingName(getFop()), traceBoardId(), sequence, mode, decisionVisible, shownSections,
		        clientTime);
	}


	@Subscribe
	public void slaveStartBreak(UIEvent.BreakStarted e) {
		uiEventLogger.debug("### {} {} {} {}", this.getClass().getSimpleName(), e.getClass().getSimpleName(),
		        this.getOrigin(), e.getOrigin());
		doBreak(e);
	}

	@Subscribe
	public void slaveStartLifting(UIEvent.StartLifting e) {
		uiEventLogger.debug("### {} {} {} {}", this.getClass().getSimpleName(), e.getClass().getSimpleName(),
		        this.getOrigin(), e.getOrigin());
		UIEventProcessor.uiAccess(this, this.uiEventBus, e, () -> {
			setDecisionLightsVisible(false, e);
			FieldOfPlay fop = e.getFop();
			if (e.getGroup() == null) {
				publish(buildWaitState(fop));
				return;
			}
			Athlete curAthlete = fop.getCurAthlete();
			if (curAthlete != null) {
				Athlete refreshed = AthleteRepository.findById(curAthlete.getId());
				publish(buildAthleteState(refreshed, fop));
				this.athleteTimer.syncWithFop(fop);
			} else {
				publish(buildWaitState(fop));
			}
		});
	}

	@Subscribe
	public void slaveStopBreak(UIEvent.BreakDone e) {
		uiEventLogger.debug("### {} {} {} {}", this.getClass().getSimpleName(), e.getClass().getSimpleName(),
		        this.getOrigin(), e.getOrigin());
		UIEventProcessor.uiAccess(this, this.uiEventBus, () -> {
			syncWithFOP(e.getFop());
		});
	}

	@Subscribe
	public void slaveSwitchGroup(UIEvent.SwitchGroup e) {
		uiEventLogger.debug("### {} {} {} {}", this.getClass().getSimpleName(), e.getClass().getSimpleName(),
		        this.getOrigin(), e.getOrigin());
		UIEventProcessor.uiAccess(this, this.uiEventBus, () -> {
			if (this.orderGuard.isStale(e.getSequence())) {
				return;
			}
			FieldOfPlay fop = getFop();
			switch (fop.getState()) {
				case INACTIVE:
					publish(buildInactiveState(fop));
					break;
				case BREAK:
					if (e.getGroup() == null) {
						publish(buildWaitState(fop));
					} else {
						publish(buildBreakState(fop));
					}
					break;
				default:
					Athlete athlete = fop.getCurAthlete();
					setDecisionLightsVisible(false, e);
					publish(buildAthleteState(athlete, e.getFop()));
			}
		});
	}

	protected void checkImages() {
		this.teamFlags = URLUtils.checkFlags();
		setAthletePictures(URLUtils.checkPictures());
	}

	public String computeTeamName(Athlete a) {
		String team = a.getTeam();
		if (team == null) {
			team = "";
		}

		if (FeatureSwitch.CUSTOM_TEAM_NAME.isEffective()) {
			var customTeamFormatString = Translator.translateOrElseNull("AttemptBoard.TeamFormat");
			if (customTeamFormatString != null) {
				String custom1 = a.getCustom1();
				String custom2 = a.getCustom2();
				boolean custom1Present = custom1 != null && !custom1.isBlank();
				boolean custom2Present = custom2 != null && !custom2.isBlank();
				int count = custom1Present && custom2Present ? 3 : (custom2Present ? 2 : (custom1Present ? 1 : 0));

				// The message format is expected to be something similar to
				// {0, choice, 0#{1}|1#{1}, {2}|2#{1}, {3}|3#{1}, {2}, {3}}
				// a "binary" encoding is used to control the format
				// count = 0 show only team (00)
				// count = 1 show team and custom1 (01)
				// count = 2 show team and custom2 (10)
				// count = 3 show team, custom1 and custom 2 (11)
				
				team = MessageFormat.format(customTeamFormatString, count, team, custom1 != null ? custom1 : "", custom2 != null ? custom2 : "");
			}
		}
		return team;
	}

	private void addRecordState(AttemptBoardState.Builder builder, FieldOfPlay fop) {
		if (FeatureSwitch.DISABLE_RECORD_HIGHLIGHT.isEffective()
		        || fop.getState() == FOPState.INACTIVE || fop.getState() == FOPState.BREAK) {
			return;
		}
		addRecordState(builder, fop.getNewRecords(), fop.getChallengedRecords());
	}

	/** The personal bests are not announced to the public; the announcer is notified of them. */
	static void addRecordState(AttemptBoardState.Builder builder, List<RecordEvent> allNewRecords,
	        List<RecordEvent> allChallengedRecords) {
		List<RecordEvent> newRecords = PersonalRecords.ordinaryOnly(allNewRecords);
		if (!newRecords.isEmpty()) {
			addRecordState(builder, newRecords, Translator.translate("Scoreboard.NewRecord(s)", newRecords.size()), false,
			        true);
			return;
		}
		List<RecordEvent> challengedRecords = PersonalRecords.ordinaryOnly(allChallengedRecords);
		if (!challengedRecords.isEmpty()) {
			addRecordState(builder, challengedRecords,
			        Translator.translate("Scoreboard.RecordAttempt(s)", challengedRecords.size()), true, false);
		}
	}

	private static void addRecordState(AttemptBoardState.Builder builder, List<RecordEvent> records, String prefix,
	        boolean recordAttempt, boolean recordBroken) {
		String recordsList = records.stream().map(RecordEvent::prettyPrint).collect(Collectors.joining(", "));
		builder.recordAttempt(recordAttempt)
				.recordBroken(recordBroken)
				.recordMessage(prefix + " \u2013 " + recordsList)
				.recordMessageSpeed(5 + records.size() * 5);
	}

	private AttemptBoardState buildAthleteState(Athlete athlete, FieldOfPlay fop) {
		FOPState state = fop.getState();
		BreakType breakType = state == FOPState.BREAK ? fop.getBreakType() : null;
		Integer requestedWeight = athlete != null ? athlete.getNextAttemptRequestedWeight() : null;
		return buildAthleteState(athlete, fop, state, breakType, requestedWeight);
	}

	private AttemptBoardState buildAthleteState(Athlete athlete, FieldOfPlay fop, FOPState state,
	        BreakType breakType, Integer requestedWeight) {
		if (state == FOPState.INACTIVE || (state == FOPState.BREAK && breakType == BreakType.GROUP_DONE)) {
			return buildWaitState(fop);
		}
		if (athlete == null) {
			logger.error("{}attemptBoard cannot publish current athlete: athlete is null {}",
			        FieldOfPlay.getLoggingName(fop), LoggerUtils.whereFrom());
			return buildWaitState(fop);
		}
		if (athlete.getAttemptsDone() >= 6) {
			setDone(true);
			return buildDoneState(fop.getGroup());
		}

		if (requestedWeight == null || requestedWeight <= 0) {
			logger.error("{}attemptBoard cannot publish current athlete startNumber={}: requested weight is {} {}",
			        FieldOfPlay.getLoggingName(fop), athlete.getStartNumber(), requestedWeight, LoggerUtils.whereFrom());
			return buildWaitState(fop);
		}

		AttemptBoardState.Builder builder = AttemptBoardState.builder(nextBoardStateSequence(), BoardMode.CURRENT_ATHLETE.name())
				.decisionVisible(this.decisionLightsVisible);
		addAthleteIdentity(builder, athlete);

		builder.weight(requestedWeight.toString())
				.platesHtml(buildPlatesHtml(fop, requestedWeight))
				.category(athlete.getCategory() != null ? athlete.getCategory().getDisplayName() : "")
				.startNumber(athlete.getStartNumber())
				.attempt(formatAttempt(athlete));

		String team = athlete.getTeam();
		if (this.teamFlags && team != null && !team.isBlank()) {
			builder.teamFlagImg(Team.getImgTag(team, ""));
		}
		String pictureKey = PersonalRecords.identityFor(athlete);
		if (isAthletePictures() && pictureKey != null) {
			String athleteImg = URLUtils.getImgTag("pictures/", pictureKey, ".jpg", "");
			builder.athleteImg(athleteImg != null ? athleteImg : URLUtils.getImgTag("pictures/", pictureKey, ".jpeg", ""));
		}
		addRecordState(builder, fop);
		setDone(false);
		return builder.build();
	}

	private void addAthleteIdentity(AttemptBoardState.Builder builder, Athlete athlete) {
		String lastName = athlete.getDisplayLastName();
		builder.lastName(lastName != null ? lastName.toUpperCase() : "");
		if (lastName != null && lastName.length() > 18) {
			builder.nameSizeOverride("font-size: 8vh; line-height: 8vh; text-wrap: balance; text-overflow: hidden")
					.firstNameSizeOverride("font-size: 8vh; line-height: 12vh; text-wrap: wrap; text-overflow: hidden");
		}

		String firstName = athlete.getDisplayFirstName();
		EligibleForIndividualRankingStatus participationStatus = athlete.getParticipationStatus();
		if (participationStatus.isRestrictedParticipation()) {
			firstName = Translator.translate("Attempt.NameWithCode", firstName != null ? firstName : "",
			        participationStatus.getCode(getLocale())).trim();
		}
		builder.firstName(firstName)
				.teamName(computeTeamName(athlete));
	}

	private AttemptBoardState buildDoneState(Group group) {
		String groupDone = group != null ? Translator.translate("Group_number_done", group.toString()) : "";
		return AttemptBoardState.builder(nextBoardStateSequence(), BoardMode.SESSION_DONE.name())
				.breakType(BreakType.GROUP_DONE.name())
				.lastName(groupDone)
				.build();
	}

	private AttemptBoardState buildWaitState(FieldOfPlay fop) {
		return AttemptBoardState.builder(nextBoardStateSequence(), BoardMode.WAIT.name())
				.competitionName(Competition.getCurrent().getCompetitionName())
				.build();
	}

	/** no session is loaded: a ceremony can still take place */
	private AttemptBoardState buildInactiveState(FieldOfPlay fop) {
		return fop.getCeremonyType() != null ? buildCeremonyState(fop, fop.getCeremonyType(), null)
		        : buildWaitState(fop);
	}

	private AttemptBoardState buildCeremonyState(FieldOfPlay fop, CeremonyType ceremonyType, BreakType breakType) {
		return AttemptBoardState.builder(nextBoardStateSequence(), BoardMode.CEREMONY.name())
				.breakType(breakType != null ? breakType.name() : "")
				.breakTimerHasTime(fop.getBreakTimer().liveTimeRemaining() > 0)
				.breakTimerRunning(fop.getBreakTimer().isRunning())
				.lastName(inferMessage(breakType, ceremonyType, true))
				.build();
	}

	/**
	 * When the session is done or no session is loaded, only the ceremony is shown. During the other breaks, the
	 * ceremony is shown together with the information on the break.
	 */
	static boolean isCeremonyOnly(FOPState fopState, BreakType breakType, CeremonyType ceremonyType) {
		return ceremonyType != null && (fopState == FOPState.INACTIVE
		        || (fopState == FOPState.BREAK && breakType == BreakType.GROUP_DONE));
	}

	private AttemptBoardState buildBreakState(FieldOfPlay fop) {
		FOPState fopState = fop.getState();
		BreakType breakType = fopState == FOPState.BREAK ? fop.getBreakType() : null;
		CeremonyType ceremonyType = fop.getCeremonyType();
		Athlete athlete = fop.getCurAthlete();
		Integer requestedWeight = athlete != null ? athlete.getNextAttemptRequestedWeight() : null;
		return buildBreakState(fop, fopState, breakType, ceremonyType, athlete, fop.getGroup(), requestedWeight);
	}

	private AttemptBoardState buildBreakState(FieldOfPlay fop, FOPState fopState, BreakType breakType,
	        CeremonyType ceremonyType, Athlete athlete, Group group, Integer requestedWeight) {
		setDecisionLightsVisible(false, null);
		if (isCeremonyOnly(fopState, breakType, ceremonyType)) {
			return buildCeremonyState(fop, ceremonyType, breakType);
		}
		BoardMode boardMode = computeBoardMode(fopState, breakType, ceremonyType);
		boolean weightVisible = boardMode == BoardMode.LIFT_COUNTDOWN
				|| (boardMode == BoardMode.INTERRUPTION && breakType == BreakType.TECHNICAL);
		if (weightVisible && (requestedWeight == null || requestedWeight <= 0)) {
			logger.error("{}attemptBoard cannot publish {}: athlete={} requested weight={} {}",
			        FieldOfPlay.getLoggingName(fop), boardMode, athlete, requestedWeight, LoggerUtils.whereFrom());
			return buildWaitState(fop);
		}
		AttemptBoardState.Builder builder = AttemptBoardState
				.builder(nextBoardStateSequence(), boardMode.name())
				.decisionVisible(this.decisionLightsVisible)
				.breakType(breakType != null ? breakType.name() : "")
				.breakTimerHasTime(fop.getBreakTimer().liveTimeRemaining() > 0)
				.breakTimerRunning(fop.getBreakTimer().isRunning());

		if (breakType == BreakType.GROUP_DONE) {
			if (athlete != null && athlete.getAttemptsDone() < 6) {
				return builder.lastName(inferGroupName(group))
						.firstName(inferMessage(breakType, ceremonyType, true))
						.build();
			}
			return builder.lastName(group != null
					? Translator.translate("Group_number_done", group.toString())
					: "").build();
		}

		if (breakType == BreakType.JURY || breakType == BreakType.CHALLENGE) {
			return buildReviewState(builder, fop, breakType);
		}

		String message = inferMessage(breakType, ceremonyType, true);
		if (ceremonyType != null) {
			// no session name: the medals can be those of a session other than the one of the countdown
			builder.lastName(message);
		} else {
			builder.lastName(inferGroupName(group)).firstName(message);
		}
		if (athlete != null) {
			Category category = athlete.getCategory();
			builder.category(category != null ? category.getDisplayName() : "")
					.attempt(formatAttempt(athlete))
					.platesHtml(weightVisible ? buildPlatesHtml(fop, requestedWeight) : "")
					.weight(requestedWeight != null && requestedWeight > 0 ? requestedWeight.toString() : "");
		}
		return builder.build();
	}

	private AttemptBoardState buildReviewState(AttemptBoardState.Builder builder, FieldOfPlay fop,
	        BreakType breakType) {
		Athlete athleteUnderReview = fop.getAthleteUnderReview();
		if (athleteUnderReview == null) {
			logger.error("{}attemptBoard cannot publish {} review: athlete under review is null {}",
			        FieldOfPlay.getLoggingName(fop), breakType, LoggerUtils.whereFrom());
			return builder.reviewMessage(reviewMessage(breakType, fop)).build();
		}

		addAthleteIdentity(builder, athleteUnderReview);
		int attemptsDone = athleteUnderReview.getAttemptsDone();
		if (attemptsDone <= 0) {
			logger.error("{}attemptBoard cannot publish {} review attempt: athlete under review has {} attempts done {}",
			        FieldOfPlay.getLoggingName(fop), breakType, attemptsDone, LoggerUtils.whereFrom());
		} else {
			Integer attemptedWeight = athleteUnderReview.getActualLiftOrNull(attemptsDone);
			if (attemptedWeight == null || attemptedWeight == 0) {
				attemptedWeight = athleteUnderReview.getRequestedWeightForAttempt(attemptsDone);
			}
			builder.reviewAttempt(formatAttemptByIndex(attemptsDone - 1))
			        .weight(attemptedWeight != null && attemptedWeight != 0
			                ? Integer.toString(Math.abs(attemptedWeight)) : "");
		}
		return builder.reviewMessage(reviewMessage(breakType, fop))
				.decisionVisible(fop.isPanelVoteOpen() || fop.getPanelReviewInitialVotes() != null)
				.build();
	}

	private String reviewMessage(BreakType breakType, FieldOfPlay fop) {
		String key = ReviewLabels.key(breakType, fop);
		return key != null ? Translator.translate(key) : "";
	}

	private String inferGroupName(Group group) {
		if (group == null || group.getName().isBlank()) {
			return "";
		}
		return Translator.translate("Group_number", group.getName());
	}

	private AttemptBoardState buildRecordUpdate(FieldOfPlay fop) {
		if (this.lastBoardState == null) {
			return buildAthleteState(fop.getCurAthlete(), fop);
		}
		AttemptBoardState.Builder builder = this.lastBoardState.copy(nextBoardStateSequence())
				.decisionVisible(this.decisionLightsVisible)
				.recordAttempt(false)
				.recordBroken(false)
				.recordMessage("")
				.recordMessageSpeed(0);
		addRecordState(builder, fop);
		return builder.build();
	}

	private long nextBoardStateSequence() {
		return ++this.boardStateSequence;
	}

	private String traceBoardId() {
		return getClass().getSimpleName() + "@" + Integer.toHexString(System.identityHashCode(this));
	}

	private void setDecisionLightsVisible(boolean visible, UIEvent trigger) {
		if (FeatureSwitch.ATTEMPT_TRACES.isEffective()) {
			logger.warn("{}attemptBoard decisionVisible={} trigger={} {}", FieldOfPlay.getLoggingName(getFop()),
			        visible, trigger != null ? trigger.getClass().getSimpleName() : "syncWithFOP", LoggerUtils.whereFrom());
		}
		this.decisionLightsVisible = visible;
	}

	private boolean isStaleOrderEvent(UIEvent.LiftingOrderUpdated e) {
		long lastApplied = this.orderGuard.getLastApplied();
		boolean stale = this.orderGuard.isStale(e.getSequence());
		if (stale && FeatureSwitch.ATTEMPT_TRACES.isEffective()) {
			logger.warn("{}attemptBoard dropping out-of-order LiftingOrderUpdated board={} seq={} lastApplied={}",
			        FieldOfPlay.getLoggingName(getFop()), traceBoardId(), e.getSequence(), lastApplied);
		}
		return stale;
	}

	private void publish(AttemptBoardState state) {
		this.lastBoardState = state;
		boolean traces = FeatureSwitch.ATTEMPT_TRACES.isEffective();
		ObjectNode snapshot = state.toJson();
		snapshot.put("attemptTraces", traces);
		this.getElement().setPropertyJson("boardState", snapshot);
		if (traces && CompetitionSimulator.isRunning() && isAttached()
		        && "attempt-board-template".equals(this.getElement().getTag())) {
			this.renderCheck.published(state, this.getElement().getProperty("kgSymbol", ""), System.nanoTime() / 1_000_000);
			if (this.renderCheckTimer == null) {
				this.renderCheckTimer = new Timer("attempt-board-render-check", true);
				this.renderCheckTimer.schedule(new TimerTask() {
					@Override
					public void run() {
						if (!CompetitionSimulator.isRunning()
						        || !FeatureSwitch.ATTEMPT_TRACES.isEffective()) {
							renderCheck.clear();
							return;
						}
						logRenderFailure("TIMEOUT", renderCheck.timeout(System.nanoTime() / 1_000_000));
					}
				}, 1000, 1000);
			}
		} else {
			stopRenderCheck();
		}
		if (FeatureSwitch.ATTEMPT_TRACES.isEffective()) {
			logger.warn("{}attemptBoard state published board={} seq={}", FieldOfPlay.getLoggingName(getFop()),
			        traceBoardId(), state.getSequence());
			// a decision-time record snapshot keeps the athlete frozen; it does not resolve a deferred order event
			if (this.pendingOrderEventSequence != null && !this.decisionLightsVisible) {
				logger.warn("{}attemptBoard order published board={} eventSeq={} snapshotSeq={}",
				        FieldOfPlay.getLoggingName(getFop()), traceBoardId(), this.pendingOrderEventSequence,
				        state.getSequence());
			}
		}
		if (!this.decisionLightsVisible) {
			this.pendingOrderEventSequence = null;
		}
		this.getUI().ifPresent(UI::push);
	}


	private void logRenderFailure(String kind, String failure) {
		if (failure != null) {
			logger.error("{}SIMULATION_RENDER_{} board={}@{} {}", FieldOfPlay.getLoggingName(getFop()), kind,
			        getClass().getSimpleName(), Integer.toHexString(System.identityHashCode(this)), failure);
		}
	}

	private void stopRenderCheck() {
		if (this.renderCheckTimer != null) {
			this.renderCheckTimer.cancel();
			this.renderCheckTimer = null;
		}
		this.renderCheck.clear();
	}

	protected Object getOrigin() {
		return this;
	}

	protected boolean isAthletePictures() {
		return this.athletePictures;
	}

	/*
	 * @see com.vaadin.flow.component.Component#onAttach(com.vaadin.flow.component. AttachEvent)
	 */
	@Override
	protected void onAttach(AttachEvent attachEvent) {
		// fop obtained via FOPParameters interface default methods.
		ui = UI.getCurrent();
		FieldOfPlay fop = getFop();
		if (fop == null) {
			logger.error("No FOP available in onAttach; FOP must be provided via route parameters");
			return;
		}
		// Timer elements are injected by Vaadin @Id after setFop() was called.
		// Re-propagate FOP to timer elements now that they're available.
		propagateFopToTimerElements(fop);
		logger.debug("{}onAttach {}", FieldOfPlay.getLoggingName(fop), fop.getState());
		init();
		computeStylesDir(this);

		if (!isSilenced() || !isDownSilenced()) {
			SoundUtils.enableAudioContextNotification(this.getElement());
		}

		syncWithFOP(fop);
		this.getElement().setProperty("platformName", CSSUtils.sanitizeCSSClassName(fop.getName()));
		// we send on fopEventBus, listen on uiEventBus.
		this.uiEventBus = uiEventBusRegister(this, fop);
	}

	@Override
	protected void onDetach(DetachEvent detachEvent) {
		stopRenderCheck();
		clearJuryNotification();
		super.onDetach(detachEvent);
	}

	protected void setAthletePictures(boolean athletePictures) {
		this.athletePictures = athletePictures;
	}

	protected void setTranslationMap() {
		ObjectNode translations = JsonUtils.object();
		Enumeration<String> keys = Translator.getKeys();
		while (keys.hasMoreElements()) {
			String curKey = keys.nextElement();
			if (curKey.startsWith("Scoreboard.")) {
				translations.put(curKey.replace("Scoreboard.", ""), Translator.translate(curKey));
			}
		}
		this.getElement().setPropertyJson("t", translations);
	}

	protected void syncWithFOP(FieldOfPlay fop) {
		if (fop.getState() == FOPState.INACTIVE && fop.getCeremonyType() == null) {
			publish(buildWaitState(fop));
			return;
		}

		Athlete currentAthlete = fop.getCurAthlete();
		if (fop.getState() == FOPState.BREAK || fop.getState() == FOPState.INACTIVE) {
			publish(buildBreakState(fop));
			if (this.decisions != null) {
				this.decisions.getDecisionState().syncReviewVotes(null);
			}
			return;
		}

		if (currentAthlete == null) {
			publish(buildWaitState(fop));
			return;
		}
		Athlete refreshedAthlete = AthleteRepository.findById(currentAthlete.getId());
		setDecisionLightsVisible(false, null);
		publish(buildAthleteState(refreshedAthlete, fop));
		this.athleteTimer.syncWithFop(fop);
	}

	private String formatAttempt(Athlete a) {
		return formatAttemptByIndex(a.getAttemptsDone());
	}

	private String formatAttemptByIndex(int attemptIndex) {
		int attemptNo = attemptIndex % 3 + 1;
		String translation = Translator.translateOrElseNull("AttemptBoard_lift_attempt_number", getLocale());
		if (translation != null) {
			String liftKey = attemptIndex < 3 ? "AttemptBoard_lift.SNATCH" : "AttemptBoard_lift.CLEANJERK";
			translation = Translator.translate("AttemptBoard_lift_attempt_number", attemptNo,
			        Translator.translate(liftKey));
		} else {
			translation = Translator.translate("AttemptBoard_attempt_number", attemptNo);
		}
		return translation;
	}


	private void init() {
		FieldOfPlay fop = getFop();
		logger.trace("{}Starting attempt board", FieldOfPlay.getLoggingName(fop));
		setTranslationMap();
	}

	@SuppressWarnings("unused")
	private boolean isDone() {
		return this.groupDone;
	}

	private void setDone(boolean b) {
		this.groupDone = b;
	}

	private String buildPlatesHtml(FieldOfPlay fop, int requestedWeight) {
		PlatesElement plates = new PlatesElement();
		plates.computeImageArea(fop, false, requestedWeight);
		Element element = plates.getElement();
		element.getStyle().set("font-size", "3.3vh");
		element.getClassList().set("dark", true);
		element.getClassList().set("threeD", FeatureSwitch.THREE_D_ATTEMPT_BOARD.isEffective());
		return element.getOuterHTML();
	}

	private boolean decisionOwnsDisplay() {
		FOPState state = getFop().getState();
		return state == FOPState.DOWN_SIGNAL_VISIBLE || state == FOPState.DECISION_VISIBLE || isReviewDisplayHeld();
	}

	/** @return true while this board stays on the athlete under review, with the referee and jury decisions */
	private boolean isReviewDisplayHeld() {
		return this.decisions != null && this.decisions.getDecisionState().isReviewDisplayHeld();
	}

	private void publishDecisionState(UIEvent trigger) {
		setDecisionLightsVisible(true, trigger);
		publish(buildRecordUpdate(getFop()));
	}

	private void clearJuryNotification() {
		cancelJuryNotificationTimer();
		closeJuryNotificationDialog();
	}

	private void showJuryNotification(String status, String decision, Athlete athlete, String attempt, boolean newRecord,
	        String notificationClass, int duration, String rule) {
		clearJuryNotification();
		Dialog dialog = ensureJuryNotificationDialog();
		dialog.removeAll();
		dialog.add(new JuryNotificationCard(status, decision, athlete, attempt, newRecord, notificationClass, rule));
		dialog.open();
		scheduleJuryNotificationClose(duration);
	}

	private void cancelJuryNotificationTimer() {
		if (this.juryNotificationTimer != null) {
			this.juryNotificationTimer.cancel();
			this.juryNotificationTimer.purge();
			this.juryNotificationTimer = null;
		}
	}

	private void closeJuryNotificationDialog() {
		if (this.juryNotificationDialog != null) {
			this.juryNotificationDialog.close();
			this.juryNotificationDialog.removeAll();
		}
	}

	private Dialog ensureJuryNotificationDialog() {
		if (this.juryNotificationDialog == null) {
			this.juryNotificationDialog = new Dialog();
			this.juryNotificationDialog.addThemeName("jury-notification-dialog");
			this.juryNotificationDialog.addThemeName(Lumo.DARK);
			this.juryNotificationDialog.setCloseOnEsc(false);
			this.juryNotificationDialog.setCloseOnOutsideClick(false);
		}
		return this.juryNotificationDialog;
	}

	private void scheduleJuryNotificationClose(int duration) {
		if (duration <= 0 || this.ui == null) {
			return;
		}
		cancelJuryNotificationTimer();
		this.juryNotificationTimer = new Timer("jury-notification-dialog", true);
		this.juryNotificationTimer.schedule(new TimerTask() {
			@Override
			public void run() {
				UI currentUi = AbstractAttemptBoard.this.ui;
				if (currentUi != null) {
					currentUi.access(() -> clearJuryNotification());
				}
			}
		}, duration);
	}

	@Override
	public boolean isPublicDisplay() {
		return publicDisplay;
	}

}
