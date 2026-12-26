/*******************************************************************************
 * Copyright © 2009-present Jean-François Lamy
 *
 * Licensed under the Non-Profit Open Software License version 3.0  ("NPOSL-3.0")
 * License text at https://opensource.org/licenses/NPOSL-3.0
 *******************************************************************************/

package app.owlcms.nui.lifting;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TimerTask;
import java.util.stream.Collectors;

import org.slf4j.LoggerFactory;

import com.google.common.collect.ImmutableList;
import com.google.common.eventbus.Subscribe;
import com.vaadin.flow.component.AttachEvent;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.Key;
import com.vaadin.flow.component.KeyModifier;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.contextmenu.MenuItem;
import com.vaadin.flow.component.contextmenu.SubMenu;
import com.vaadin.flow.component.dependency.CssImport;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H1;
import com.vaadin.flow.component.html.H2;
import com.vaadin.flow.component.html.H3;
import com.vaadin.flow.component.html.NativeButton;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.Icon;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.menubar.MenuBar;
import com.vaadin.flow.component.menubar.MenuBarVariant;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.notification.Notification.Position;
import com.vaadin.flow.component.orderedlayout.FlexComponent;
import com.vaadin.flow.component.orderedlayout.FlexLayout;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.dom.Element;
import com.vaadin.flow.dom.Style;
import com.vaadin.flow.router.HasDynamicTitle;
import com.vaadin.flow.router.QueryParameters;
import app.owlcms.access.AccessUi;
import app.owlcms.access.Access;
import app.owlcms.access.RequiresAccess;
import com.vaadin.flow.router.Route;

import app.owlcms.apputils.queryparameters.SoundParameters;
import app.owlcms.audit.AuditActor;
import app.owlcms.components.ConfirmationDialog;
import app.owlcms.components.JXLSDownloader;
import app.owlcms.components.GroupSelectionMenu;
import app.owlcms.components.elements.PassiveTimerElement;
import app.owlcms.data.athlete.Athlete;
import app.owlcms.data.competition.Competition;
import app.owlcms.data.config.FeatureSwitch;
import app.owlcms.data.group.Group;
import app.owlcms.data.group.GroupRepository;
import app.owlcms.fieldofplay.BreakController;
import app.owlcms.fieldofplay.CountdownType;
import app.owlcms.fieldofplay.FOPEvent;
import app.owlcms.fieldofplay.FOPState;
import app.owlcms.fieldofplay.FieldOfPlay;
import app.owlcms.i18n.Translator;
import app.owlcms.init.OwlcmsSession;
import app.owlcms.nui.shared.AthleteGridContent;
import app.owlcms.nui.shared.BreakDialog;
import app.owlcms.nui.shared.OwlcmsLayout;
import app.owlcms.spreadsheet.JXLSMedalsSheet;
import app.owlcms.uievents.BreakType;
import app.owlcms.uievents.JuryDeliberationEventType;
import app.owlcms.uievents.UIEvent;
import app.owlcms.uievents.UIEvent.Decision;
import app.owlcms.nui.shared.SessionSelectionGuard;
import app.owlcms.nui.shared.SessionSelectionGuard.ActionKind;
import app.owlcms.utils.DelayTimer;
import app.owlcms.utils.LoggerUtils;
import app.owlcms.utils.URLUtils;
import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;

/**
 * Class AnnouncerContent.
 */

@SuppressWarnings("serial")
@RequiresAccess(value = Access.ANNOUNCER, platformBound = true)
@Route(value = "lifting/announcer", layout = OwlcmsLayout.class)
@CssImport(value = "./styles/shared-styles.css")
public class AnnouncerContent extends AthleteGridContent implements HasDynamicTitle, BreakController {

	final private static Logger logger = (Logger) LoggerFactory.getLogger(AnnouncerContent.class);
	final private static Logger uiEventLogger = (Logger) LoggerFactory.getLogger("UI" + logger.getName());
	private static final long DECISION_DEBOUNCE_MILLIS = 500L;
	private static final long WAKE_UP_REF_GRACE_PERIOD_MILLIS = 2000L;
	static {
		logger.setLevel(Level.INFO);
		uiEventLogger.setLevel(Level.INFO);
	}
	private Boolean previousDecision;
	private long previousDecisionMillis = 0L;
	private HorizontalLayout timerButtons;
	private boolean singleReferee;
	private MenuItem singleRefereeItem;
	Map<String, List<String>> urlParameterMap = new HashMap<>();
	private JuryDecisionDialog juryConfirmationDialog;
	private boolean liveLights;
	private boolean declarations;
	private boolean centerNotifications;
	private UI ui;
	private Notification waitingForDecisionNotification;
	private TimerTask waitingForDecisionNotificationTask;
	private long waitingForDecisionNotificationGeneration;
	private Notification decisionNotification;
	private Button medalsDownloadButton;
	private Button medalCeremonyButton;
	private final Element downSound = createAudioElement("down");
	private final Element initialWarningSound = createAudioElement(Competition.athleteTimerInitialWarningSound);
	private final Element finalWarningSound = createAudioElement(Competition.athleteTimerFinalWarningSound);
	private final Element timeOverSound = createAudioElement(Competition.athleteTimerTimeOverSound);

	public AnnouncerContent() {
		getElement().appendChild(this.downSound, this.initialWarningSound, this.finalWarningSound, this.timeOverSound);
		// when navigating to the page, Vaadin will call setParameter+readParameters
		// these parameters will be applied.
		setDefaultParameters(QueryParameters.simple(Map.of(
		        SoundParameters.SILENT, "true",
		        SoundParameters.DOWNSILENT, "true",
		        SoundParameters.IMMEDIATE, "true",
		        SoundParameters.SINGLEREF, "false",
		        SoundParameters.LIVE_LIGHTS, Boolean.toString(!FeatureSwitch.NO_LIVE_LIGHTS.isEffective()),
		        SoundParameters.SHOW_DECLARATIONS, "false",
		        SoundParameters.CENTER_NOTIFICATIONS, Boolean.toString(FeatureSwitch.CENTER_ANNOUNCER_NOTIFICATIONS.isEffective()),
		        SoundParameters.START_ORDER, "false")));
	}

	@Override
	protected boolean isPassiveTimerSoundSilenced(boolean serverSound) {
		return true;
	}

	/**
	 * Not used in this class. We use createInitialBar and createTopBar as required.
	 *
	 * @see app.owlcms.nui.shared.OwlcmsContent#createMenuArea()
	 */
	@Override
	public FlexLayout createMenuArea() {
		return null;
	}

	/**
	 * Use lifting order instead of display order
	 *
	 * @see app.owlcms.nui.shared.AthleteGridContent#findAll()
	 */
	@Override
	public Collection<Athlete> findAll() {
		FieldOfPlay fop = getFop();
		if (fop != null) {
			logger.trace("{}findAll {} {}", FieldOfPlay.getLoggingName(fop),
			        fop.getGroup() == null ? null : fop.getGroup().getName(),
			        LoggerUtils.whereFrom());
			final String filterValue;
			if (this.lastNameFilter.getValue() != null) {
				filterValue = this.lastNameFilter.getValue().toLowerCase();
				return fop.getLiftingOrder().stream().filter(a -> a.lastNameStartsWith(filterValue))
				        .collect(Collectors.toList());
			} else {
				return fop.getLiftingOrder();
			}
		} else {
			// no field of play, no group, empty list
			logger.debug("findAll fop==null");
			return ImmutableList.of();
		}
	}

	@Override
	public String getMenuTitle() {
		return getPageTitle();
	}

	/**
	 * @see com.vaadin.flow.router.HasDynamicTitle#getPageTitle()
	 */
	@Override
	public String getPageTitle() {
		String suffix = FieldOfPlay.getFopNameIfMultiple(getFop());
		return Translator.translate("Announcer") + suffix;
	}

	@Override
	public boolean isCenterNotifications() {
		return this.centerNotifications;
	}

	@Override
	public boolean isDeclarations() {
		return this.declarations;
	}

	/**
	 * The URL contains the group, contrary to other screens.
	 *
	 * Normally there is only one announcer. If we have to restart the program the announcer screen will have the URL correctly set. if there is no current
	 * group in the FOP, the announcer will (exceptionally set it)
	 *
	 * @see app.owlcms.nui.shared.AthleteGridContent#isIgnoreGroupFromURL()
	 */
	@Override
	public boolean isIgnoreGroupFromURL() {
		return false;
	}

	@Override
	public boolean isGroupURLAllowedToMutateFop() {
		return !isPassiveSpeaker();
	}

	@Override
	public boolean isLiveLights() {
		// logger.debug("is live lights {} -- {}",this.liveLights, LoggerUtils.whereFrom());
		return this.liveLights;
	}

	@Override
	protected boolean isLiftReversalEnabled() {
		return !isPassiveSpeaker();
	}

	@Override
	public boolean isSingleReferee() {
		return this.singleReferee;
	}

	@Override
	public void setCenterNotifications(boolean centerNotifications) {
		// logger.debug"setCenterNotifications {} {}",centerNotifications,LoggerUtils.whereFrom());
		this.centerNotifications = centerNotifications;
	}

	@Override
	public void setDeclarations(boolean showDeclarations) {
		this.declarations = showDeclarations;
	}

	@Override
	public void setHeaderContent() {
		getRouterLayout().setMenuTitle(this.topBar == null || this.initialBar ? getMenuTitle() : "");
		getRouterLayout().setMenuArea(this.topBar != null ? this.topBar : new FlexLayout());
		getRouterLayout().showLocaleDropdown(false);
		getRouterLayout().setDrawerOpened(false);
		getRouterLayout().updateHeader(false);
	}

	@Override
	public void setLiveLights(boolean showLiveLights) {
		this.liveLights = showLiveLights;
	}

	@Override
	public void setSingleReferee(boolean b) {
		this.singleReferee = b;
	}

	/**
	 * The Speaker controls the athlete clock on behalf of the Timekeeper, and so decides whether it may start while the
	 * jury is still voting. The passive Speaker has no clock control and does not decide.
	 */
	@Override
	protected boolean isClockStartDecider() {
		return hasAthleteTimerControl();
	}

	@Override
	@Subscribe
	public void slaveJuryNotification(UIEvent.JuryNotification e) {
		ui.access(() -> {
			JuryDeliberationEventType et = e.getDeliberationEventType();
			
			String text = "";
			String style = "warning";

			logger.debug("slaveJuryNotification {} sent={} {}", et, this.deliberationNotificationSent, LoggerUtils.whereFrom());
			switch (et) {
				case CALL_REFEREES:
					text = Translator.translate("JuryNotification." + et.name());
					if (!this.deliberationNotificationSent && !isSummonBreak()) {
						doStoppageDialog(text, style, isInterruptionBreak());
					}
					this.summonNotificationSent = true;
					return;
				case START_DELIBERATION:
				case CHALLENGE:
					if (e.isRelabel()) {
						// the break keeps its type: the button takes the new label
						busyBreakButton();
					}
					if (e.isSummonBreak()) {
						// JURY.Summon: nothing to decide yet. Not a deliberation: a deliberation that follows opens the
						// decision dialog
						doStoppageDialog(Translator.translate(e.getDeliberationStartedKey()), style, true);
						return;
					}
					// every review of a lift (automatic, Challenge, Deliberation) waits for the decision: it may come
					// from the jury, or be relayed by the Technical Controller and entered by the Speaker
					if (!this.deliberationNotificationSent) {
						FieldOfPlay fop = getFop();
						if (e.getAthlete() != null || (fop != null && fop.getAthleteUnderReview() != null)) {
							juryDecisionDialog(e, null);
						} else {
							doStoppageDialog(Translator.translate(e.getDeliberationStartedKey()), style, true);
						}
					}
					this.deliberationNotificationSent = true;
					return;
			case GOOD_LIFT:
			case BAD_LIFT:
				if (e.isSpeakerEntered()) {
					// the Speaker entered the decision in the dialog, which has closed
					closeJuryConfirmationDialog();
				} else {
					// the jury's decision has been applied: the dialog shows it, with the rule, for the Speaker to
					// announce
					juryDecisionDialog(e, et);
				}
				return;
				case END_CALL_REFEREES:
				case END_DELIBERATION:
				case END_TECHNICAL_PAUSE:
				case END_CHALLENGE:
					text = Translator.translate("JuryNotification." + et.name());
					if (this.stoppageAckNotification != null) {
						this.stoppageAckNotification.close();
					}
					break;
				case CALL_TECHNICAL_CONTROLLER:
					text = Translator.translate("JuryNotification.CallTechnicalController");
					doStoppageDialog(text, style, isInterruptionBreak());
					break;
				case LOADING_ERROR:
					text = Translator.translate("JuryNotification.LoadingError");
					break;
			case END_JURY_BREAK:
				this.summonNotificationSent = false;
				this.deliberationNotificationSent = false;
				closeJuryConfirmationDialog();
				text = Translator.translate("JuryNotification.END_JURY_BREAK");
				break;
				case TECHNICAL_PAUSE:
					text = Translator.translate("BreakType.TECHNICAL");
					doStoppageDialog(text, style, true);
					return;
				case MARSHALL:
					text = Translator.translate("BreakType.MARSHAL");
					doStoppageDialog(text, style, true);
					return;
				default:
					break;
			}
			doNotification(text, style, "jury[" + et.name() + "]");
		});
	}

	/**
	 * Ending the break abandons an unfinished Adjudication Panel review vote (the lift keeps the referees' decision),
	 * so ask for confirmation first.
	 */
	private void endBreakConfirmingReviewVote(Runnable endBreak) {
		FieldOfPlay fop = getFop();
		if (fop == null || !fop.isPanelVoteOpen()) {
			endBreak.run();
			return;
		}
		new ConfirmationDialog(
		        Translator.translate("JuryNotification.ReviewVoteNotFinishedTitle"),
		        Translator.translate("JuryNotification.ReviewVoteNotFinishedText"),
		        Translator.translate("JuryNotification.END_JURY_BREAK"),
		        null, null, endBreak).open();
	}

	/** @return true during an interruption (technical, marshal, jury): Resume ends it, whereas a countdown must go on */
	private boolean isInterruptionBreak() {
		FieldOfPlay fop = getFop();
		return fop != null && fop.getState() == FOPState.BREAK && fop.getBreakType() != null
		        && fop.getBreakType().isInterruption();
	}

	/**
	 * @param resume true to offer Resume competition, which ends the break: only during an interruption
	 */
	private void doStoppageDialog(String text, String style, boolean resume) {

		if (this.stoppageAckNotification != null) {
			this.stoppageAckNotification.close();
		}
		this.stoppageAckNotification = new Notification();
		this.stoppageAckNotification.getElement().getThemeList().add("warning");
		this.stoppageAckNotification.setDuration(6000);

		Div label = new Div(text);

		NativeButton ackButton = new NativeButton(Translator.translate("JuryNotification.ACK"));
		ackButton.getStyle().set("margin-left", "1em");
		ackButton.addClickListener((event) -> {
			this.stoppageAckNotification.close();
			this.stoppageAckNotification = null;
		});

		NativeButton resumeButton = new NativeButton(Translator.translate("JuryNotification.END_JURY_BREAK"));
		resumeButton.getStyle().set("background-color", "darkgreen");
		resumeButton.getStyle().set("color", "white");
		resumeButton.getStyle().set("margin-left", "1em");
		resumeButton.addClickListener((event) -> {
			AuditActor actor = AuditActor.capture(getPrincipal(), this);
			endBreakConfirmingReviewVote(() -> getFop().fopEventPost(new FOPEvent.StartLifting(null), actor));
			this.stoppageAckNotification.close();
			this.stoppageAckNotification = null;
		});

		if (isCenterNotifications()) {
			label.getStyle().set("font-size", "x-large");
			ackButton.getStyle().set("font-size", "large");
			resumeButton.getStyle().set("font-size", "large");
			this.stoppageAckNotification.setPosition(Position.MIDDLE);
		} else {
			label.getStyle().set("font-size", "large");
			ackButton.getStyle().set("font-size", "normal");
			resumeButton.getStyle().set("font-size", "normal");
			this.stoppageAckNotification.setPosition(Position.TOP_START);
		}

		this.stoppageAckNotification.setDuration(0);
		this.stoppageAckNotification.add(label);
		this.stoppageAckNotification.add(ackButton);
		if (resume) {
			this.stoppageAckNotification.add(resumeButton);
		}
		this.stoppageAckNotification.open();
	}

	private void closeWaitingForDecisionNotification() {
		if (this.waitingForDecisionNotification != null) {
			this.waitingForDecisionNotification.close();
			this.waitingForDecisionNotification = null;
		}
	}

	private void cancelWaitingForDecisionNotificationTask() {
		this.waitingForDecisionNotificationGeneration++;
		if (this.waitingForDecisionNotificationTask != null) {
			this.waitingForDecisionNotificationTask.cancel();
			this.waitingForDecisionNotificationTask = null;
		}
	}

	private boolean isWaitingForDecisionNotificationShown() {
		return this.waitingForDecisionNotification != null && this.waitingForDecisionNotification.isOpened();
	}

	private void clearWaitingForDecisionReminder() {
		if (FeatureSwitch.PLAYWRIGHT.isEffective()) {
			logger./*playwright*/warn("{}announcer waiting-for-decision clear", FieldOfPlay.getLoggingName(getFop()));
		}
		cancelWaitingForDecisionNotificationTask();
		closeWaitingForDecisionNotification();
	}

	private void closeJuryConfirmationDialog() {
		if (this.juryConfirmationDialog != null) {
			this.juryConfirmationDialog.close();
			this.juryConfirmationDialog = null;
		}
	}

	private void closeJuryWaitingDialog() {
		if (this.juryConfirmationDialog != null && !this.juryConfirmationDialog.isDecisionShown()) {
			closeJuryConfirmationDialog();
		}
	}

	private void scheduleWaitingForDecisionNotification(int missingReferee) {
		cancelWaitingForDecisionNotificationTask();
		closeWaitingForDecisionNotification();
		final long generation = this.waitingForDecisionNotificationGeneration;
		if (FeatureSwitch.PLAYWRIGHT.isEffective()) {
			logger./*playwright*/warn("{}announcer waiting-for-decision schedule ref={} delayMs={}",
			        FieldOfPlay.getLoggingName(getFop()), missingReferee, WAKE_UP_REF_GRACE_PERIOD_MILLIS);
		}
		this.waitingForDecisionNotificationTask = new DelayTimer().schedule(() -> {
			UI targetUi = this.ui != null ? this.ui : currentUI;
			if (targetUi == null) {
				return;
			}
			targetUi.access(() -> {
				if (generation != this.waitingForDecisionNotificationGeneration) {
					return;
				}
				showWaitingForDecisionNotification(missingReferee);
				this.waitingForDecisionNotificationTask = null;
			});
		}, WAKE_UP_REF_GRACE_PERIOD_MILLIS);
	}

	private void showWaitingForDecisionNotification(int missingReferee) {
		if (FeatureSwitch.PLAYWRIGHT.isEffective()) {
			logger./*playwright*/warn("{}announcer waiting-for-decision show ref={}", FieldOfPlay.getLoggingName(getFop()), missingReferee);
		}
		closeWaitingForDecisionNotification();
		Notification notification = new Notification();
		notification.getElement().getThemeList().add("error");
		notification.setDuration(0);

		Div label = new Div(Translator.translate("Announcer.WaitingForDecisionFromReferee", missingReferee));
		NativeButton closeButton = new NativeButton("X");
		closeButton.getStyle().set("margin-left", "1em");
		closeButton.addClickListener(event -> {
			notification.close();
			if (this.waitingForDecisionNotification == notification) {
				this.waitingForDecisionNotification = null;
			}
		});

		HorizontalLayout content = new HorizontalLayout(label, closeButton);
		content.setPadding(false);
		content.setSpacing(true);
		content.setAlignItems(FlexComponent.Alignment.CENTER);
		if (isCenterNotifications()) {
			label.getStyle().set("font-size", "x-large");
			notification.setPosition(Position.MIDDLE);
		} else {
			label.getStyle().set("font-size", "large");
			notification.setPosition(Position.TOP_START);
		}

		notification.add(content);
		notification.open();
		this.waitingForDecisionNotification = notification;
	}

	@Subscribe
	@Override
	public void slaveStartLifting(UIEvent.StartLifting s) {
		currentUI.access(() -> {
			clearWaitingForDecisionReminder();
			// the decision dialog stays when lifting resumes after the decision, until closed or the clock starts
			closeJuryWaitingDialog();
			super.slaveStartLifting(s);
			if (this.stoppageAckNotification != null) {
				this.stoppageAckNotification.close();
				this.stoppageAckNotification = null;
			}
			callFirstAthlete(s.getFop());
		});
	}

	/**
	 * The first athlete is already in the top bar when the break before the snatch or the clean and jerk ends, so there
	 * is no change of athlete to notify.
	 */
	private void callFirstAthlete(FieldOfPlay fop) {
		Athlete current = fop != null ? fop.getCurAthlete() : null;
		if (current == null) {
			return;
		}
		boolean snatchStart = fop.getLiftingOrder().stream().allMatch(a -> a.getActuallyAttemptedLifts() == 0);
		boolean cleanJerkStart = current.getAttemptsDone() == 3 && !fop.isCjStarted();
		if (snatchStart || cleanJerkStart) {
			doNotification(Translator.translate("ChangeOfAthlete", current.getDisplayFullName()),
			        changeOfAthleteNotes(current), "warning", "firstAthlete");
		}
	}

	@Override
	@Subscribe
	public void slaveNotification(UIEvent.Notification e) {
		super.slaveNotification(e);
	}

	@Subscribe
	public void slaveRefereeDecision(UIEvent.Decision e) {
		logAnnouncerDecisionVisible("received", e == null ? null : e.getFop(),
		        e == null ? null : e.decision,
		        e == null || e.getAthlete() == null ? null : e.getAthlete().getDisplayFullName(),
		        e == null ? null : e.getOrigin());
		UIEventProcessor.uiAccess(this, this.uiEventBus, e, () -> {
			logAnnouncerDecisionVisible("applied", e == null ? null : e.getFop(),
			        e == null ? null : e.decision,
			        e == null || e.getAthlete() == null ? null : e.getAthlete().getDisplayFullName(),
			        e == null ? null : e.getOrigin());
			clearWaitingForDecisionReminder();
			hideLiveDecisions();

			if (e == null || e.decision == null) {
				return;
			}
			showDecisionNotification(e.decision, e.getAthlete().getDisplayFullName());
			setDecisionLights(null);
		});
	}

	/**
	 * Display the good lift / no lift notification.
	 *
	 * The notification reference is kept so a newer decision, state sync, or close event can supersede a
	 * queued open before it reaches the browser.
	 */
	private void showDecisionNotification(boolean goodLift, String fullName) {
		closeDecisionNotification();
		int d = goodLift ? 1 : 0;
		String text = Translator.translate("NoLift_GoodLift", d, fullName);

		Notification n = new Notification();
		String themeName = goodLift ? "success" : "error";
		n.getElement().getThemeList().add(themeName);

		Div label = new Div();
		label.add(text);
		label.addClickListener((event) -> n.close());
		label.setSizeFull();
		label.getStyle().set("font-size", "large");
		n.add(label);
		if (isCenterNotifications()) {
			n.setPosition(Position.MIDDLE);
			label.getStyle().set("font-size", "x-large");
		} else {
			n.setPosition(Position.TOP_START);
		}
		n.setDuration(5000);
		n.addOpenedChangeListener(ev -> {
			if (!ev.isOpened() && this.decisionNotification == n) {
				this.decisionNotification = null;
			}
		});
		this.decisionNotification = n;
		instrumentAndPace(n, "decision[" + (goodLift ? "good" : "no") + "]",
		        () -> this.decisionNotification == n);
	}

	private void closeDecisionNotification() {
		if (this.decisionNotification != null) {
			this.decisionNotification.close();
			this.decisionNotification = null;
		}
	}

	private void logAnnouncerDecisionVisible(String phase, FieldOfPlay fop, Boolean goodLift, String fullName,
	        Object origin) {
		if (!FeatureSwitch.PLAYWRIGHT.isEffective()) {
			return;
		}
		logger./*playwright*/warn("{}announcer decisionVisible {} attached={} state={} decision={} athlete={} origin={} {}",
		        FieldOfPlay.getLoggingName(fop),
		        phase,
		        this.getUI().isPresent(),
		        fop == null ? null : fop.getState(),
		        goodLift,
		        fullName,
		        origin == null ? null : origin.getClass().getSimpleName(),
		        LoggerUtils.whereFrom());
	}

	@Subscribe
	public void slaveRefereeCountChanged(UIEvent.RefereeCountChanged e) {
		UIEventProcessor.uiAccess(this, this.uiEventBus, () -> showSessionReferees(e.getFop()));
	}

	/** The session loaded on the platform sets the number of referees. */
	private void showSessionReferees(FieldOfPlay fop) {
		if (fop != null && !isPassiveSpeaker() && isSingleReferee() != fop.isSingleReferee()) {
			setSingleReferee(fop.isSingleReferee());
			if (this.singleRefereeItem != null) {
				this.singleRefereeItem.setChecked(fop.isSingleReferee());
			}
		}
	}

	@Override
	protected void syncWithFop(boolean refreshGrid, FieldOfPlay fop) {
		super.syncWithFop(refreshGrid, fop);
		applyPassiveControls();
		showSessionReferees(fop);
		// The field of play is the source of truth after attach/refresh. If it still exposes a visible
		// decision, make sure this page also has a matching decision notification.
		if (fop != null && fop.getState() == FOPState.DECISION_VISIBLE && fop.getGoodLift() != null
		        && fop.getAthleteUnderReview() != null) {
			logAnnouncerDecisionVisible("sync", fop, fop.getGoodLift(), fop.getAthleteUnderReview().getDisplayFullName(), null);
			showDecisionNotification(fop.getGoodLift(), fop.getAthleteUnderReview().getDisplayFullName());
		} else {
			closeDecisionNotification();
		}
	}

	@Subscribe
	public void slaveStartTime(UIEvent.StartTime e) {
		UIEventProcessor.uiAccess(this, this.uiEventBus, e, () -> {
			closeJuryConfirmationDialog();
			buttonsTimeStarted();
			displayLiveDecisions();
		});
	}

	@Subscribe
	public void slaveDownSignal(UIEvent.DownSignal e) {
		// Down alone is not enough to identify the missing referee. Announcer reminders
		// follow the same trigger as the referee wake-up logic: two votes received and one missing.
		FieldOfPlay fop = getFop();
		if (isDownSilenced() || (fop != null && fop.isEmitSoundsOnServer())) {
			return;
		}
		playBrowserSound(e, this.downSound);
	}

	@Subscribe
	public void slaveTimeRemainingSeconds(UIEvent.TimeRemainingSeconds e) {
		FieldOfPlay fop = getFop();
		if (isSilenced() || (fop != null && fop.isEmitSoundsOnServer())) {
			return;
		}
		int secondsRemaining = e.getSecondsRemaining();
		if (secondsRemaining == Competition.athleteTimerInitialWarning / 1000) {
			playBrowserSound(e, this.initialWarningSound);
		} else if (secondsRemaining == Competition.athleteTimerFinalWarning / 1000) {
			playBrowserSound(e, this.finalWarningSound);
		} else if (secondsRemaining == 0) {
			playBrowserSound(e, this.timeOverSound);
		}
	}

	private static Element createAudioElement(String soundName) {
		Element sound = new Element("audio");
		sound.setAttribute("preload", "auto");
		sound.setAttribute("src", "local/sounds/" + soundName + ".mp3");
		sound.setAttribute("hidden", true);
		return sound;
	}

	private void playBrowserSound(UIEvent event, Element sound) {
		UIEventProcessor.uiAccess(this, this.uiEventBus, event, () -> sound.executeJs(
		        "this.currentTime = 0; const result = this.play(); if (result) result.catch(() => {});"));
	}

	@Subscribe
	public void slaveWakeUpRef(UIEvent.WakeUpRef e) {
		if (FeatureSwitch.PLAYWRIGHT.isEffective()) {
			logger./*playwright*/warn("{}announcer slaveWakeUpRef on={} ref={}", FieldOfPlay.getLoggingName(getFop()), e.on, e.ref);
		}
		UIEventProcessor.uiAccess(this, this.uiEventBus, () -> {
			if (e.on) {
				scheduleWaitingForDecisionNotification(e.ref);
			} else {
				cancelWaitingForDecisionNotificationTask();
				if (!isWaitingForDecisionNotificationShown()) {
					closeWaitingForDecisionNotification();
				}
			}
		});
	}

	@Subscribe
	public void slaveResetOnNewClock(UIEvent.ResetOnNewClock e) {
		UIEventProcessor.uiAccess(this, this.uiEventBus, e, () -> {
			clearWaitingForDecisionReminder();
			closeJuryConfirmationDialog();
			syncWithFop(true, getFop());
		});
	}

	@Override
	@Subscribe
	public void slaveUpdateGrid(Decision e) {
		// do nothing, prevents premature update of lifting order grid
	}

	/** The speaker sees the speaker notes (pronunciation, for example) when the athlete is called. */
	@Override
	protected String changeOfAthleteNotes(Athlete athlete) {
		return athlete.getSpeakerNotes();
	}

	/**
	 * @see app.owlcms.nui.shared.AthleteGridContent#announcerButtons(com.vaadin.flow.component.orderedlayout.FlexLayout)
	 */
	@Override
	protected HorizontalLayout announcerButtons(FlexLayout announcerBar) {
		createStartTimeButton();
		createStopTimeButton();
		create1MinButton();
		create2MinButton();

		this.timerButtons = new HorizontalLayout(
		        this.startTimeButton, this.stopTimeButton, this._1min, this._2min);
		this.timerButtons.setAlignItems(FlexComponent.Alignment.BASELINE);
		return this.timerButtons;
	}

	@Override
	protected void create1MinButton() {
		super.create1MinButton();
		if (!hasAthleteTimerControl()) {
			this._1min.setEnabled(false);
			return;
		}
		currentUI.access(() -> {
			currentUI.addShortcutListener(() -> do1Minute(), Key.NUMPAD_ADD).bindLifecycleTo(this);
			currentUI.addShortcutListener(() -> do1Minute(), Key.EQUAL, KeyModifier.SHIFT).bindLifecycleTo(this);
		});
	}

	@Override
	protected void create2MinButton() {
		super.create2MinButton();
		if (!hasAthleteTimerControl()) {
			this._2min.setEnabled(false);
			return;
		}
		currentUI.access(() -> {
			currentUI.addShortcutListener(() -> do2Minutes(), Key.EQUAL).bindLifecycleTo(this);
			currentUI.addShortcutListener(() -> do2Minutes(), Key.NUMPAD_EQUAL).bindLifecycleTo(this);
			currentUI.addShortcutListener(() -> do2Minutes(), Key.SEMICOLON).bindLifecycleTo(this);
		});
	}

	/**
	 * @see app.owlcms.nui.shared.AthleteGridContent#createInitialBar()
	 */
	@Override
	protected FlexLayout createInitialBar() {
		logger.debug("AnnouncerContent creating top bar {}", LoggerUtils.whereFrom());
		this.topBar = new FlexLayout();
		this.initialBar = true;

		createTopBarGroupSelect();
		createTopBarLeft();

		this.introCountdownButton = new Button(Translator.translate("introCountdown"), new Icon(VaadinIcon.TIMER),
		        (e) -> {
		        	BreakDialog dialog = new BreakDialog(getPrincipal(), getFop(), BreakType.BEFORE_INTRODUCTION, CountdownType.TARGET, null,
			                this);
			        dialog.open();
		        });
		this.introCountdownButton.getElement().setAttribute("theme", "primary contrast");

		this.startLiftingButton = new Button(Translator.translate("startLifting"), new Icon(VaadinIcon.MICROPHONE),
		        (e) -> SessionSelectionGuard.ensureReadySession(getFop(), this,
		                AuditActor.capture(getPrincipal(), this), ActionKind.START, () -> {
			        currentUI.access(() -> getRouterLayout().setMenuArea(createTopBar()));
			        getFop().fopEventPost(new FOPEvent.StartLifting(this));
		        }));
		this.startLiftingButton.addThemeNames("success", "primary");

		this.medalsDownloadButton = createMedalsDownloadButton();
		this.medalsDownloadButton.setVisible(false);
		this.medalCeremonyButton = createMedalCeremonyButton();
		this.medalCeremonyButton.setVisible(false);

		this.warning = new H3();
		this.warning.getStyle().set("margin-top", "0").set("margin-bottom", "0");

		HorizontalLayout topBarRight = new HorizontalLayout();
		this.breaks = breakButtons(topBar);
		this.breaks.setPadding(true);
		Div spacer = new Div();

		topBarRight.add(this.warning, this.introCountdownButton, this.startLiftingButton,
		        this.medalsDownloadButton, this.medalCeremonyButton, spacer, this.breaks);
		topBarRight.setWidthFull();
		topBarRight.setSpacing(true);
		topBarRight.setPadding(true);
		topBarRight.setAlignItems(FlexComponent.Alignment.CENTER);
		topBarRight.setAlignSelf(Alignment.CENTER, this.breaks);
		topBarRight.setFlexGrow(1.0, spacer);

		this.topBar.removeAll();
		this.topBar.setSizeFull();
		this.topBar.add(getTopBarLeft(), topBarRight);

		this.topBar.setJustifyContentMode(FlexComponent.JustifyContentMode.START);
		this.topBar.setAlignItems(FlexComponent.Alignment.CENTER);
		this.topBar.setFlexGrow(0.2, getTopBarLeft());
		this.topBar.setFlexGrow(0.5, topBarRight);
		applyPassiveControls();
		return this.topBar;
	}

	private Button createMedalsDownloadButton() {
		JXLSDownloader downloadDialog = new JXLSDownloader(
		        () -> {
			        JXLSMedalsSheet medalsSheet = new JXLSMedalsSheet();
			        Group group = getFop() != null ? getFop().getGroup() : null;
			        medalsSheet.setGroup(group != null ? GroupRepository.getById(group.getId()) : null);
			        return medalsSheet;
		        },
		        "/templates/medals",
		        Competition::getComputedMedalsTemplateFileName,
		        Competition::setMedalsTemplateFileName,
		        Translator.translate("Results.Medals"),
		        Translator.translate("Download"));
		return downloadDialog.createDownloadButton();
	}

	private Button createMedalCeremonyButton() {
		Button button = new Button(Translator.translate("PublicMsg.Medals"), new Icon(VaadinIcon.TROPHY));
		FieldOfPlay fop = getFop();
		QueryParameters parameters = fop != null
		        ? QueryParameters.simple(Map.of("fop", fop.getName()))
		        : QueryParameters.empty();
		button.getElement().setAttribute("onClick",
		        "window.open('" + URLUtils.getUrlFromTargetClass(MedalCeremonyContent.class, null, parameters)
		                + "','MedalCeremonyContent" + (fop != null ? "_" + fop.getName() : "") + "')");
		button.setVisible(AccessUi.canOpen(getPrincipal(), MedalCeremonyContent.class, fop));
		return button;
	}

	@Override
	protected void topBarWarning(Group group, Integer attemptsDone, FOPState state, List<Athlete> liftingOrder) {
		super.topBarWarning(group, attemptsDone, state, liftingOrder);
		boolean sessionDone = this.initialBar && group != null && attemptsDone >= 6;
		if (this.medalsDownloadButton != null) {
			this.medalsDownloadButton.setVisible(sessionDone);
		}
		if (this.medalCeremonyButton != null) {
			this.medalCeremonyButton.setVisible(sessionDone);
		}
		applyPassiveControls();
	}

	/**
	 * @see app.owlcms.nui.shared.AthleteGridContent#createReset()
	 */
	@Override
	protected Component createReset() {
		if (isPassiveSpeaker()) {
			return null;
		}
		this.reset = new Button(Translator.translate("Announcer.ReloadGroup"), new Icon(VaadinIcon.REFRESH),
		        (e) -> {
			        var fop = getFop();
			        Group group = fop.getGroup();
			        FOPState state = fop.getState();
			        if (state == FOPState.INACTIVE || state == FOPState.BREAK
			                || state == FOPState.CURRENT_ATHLETE_DISPLAYED) {
				        reloadGroup(fop, group, false);
			        } else {
				        new ConfirmationDialog(Translator.translate("ForcedReload.Title"),
				                Translator.translate("ForcedReload.Question"),
				                Translator.translate("Announcer.ReloadGroup"), null,
				                () -> reloadGroup(fop, group, true)).open();
			        }
		        });
		this.reset.getElement().setProperty("title", Translator.translate("Announcer.ReloadGroupTooltip"));

		this.reset.getElement().setAttribute("title", Translator.translate("Reload_group"));
		this.reset.getElement().setAttribute("theme", "secondary contrast small icon");
		return this.reset;
	}

	private void reloadGroup(FieldOfPlay fop, Group group, boolean forced) {
		logger.info("resetting {} from database (forced={})", group, forced);
		fop.fopEventPost(new FOPEvent.SwitchGroup(group, this, forced));
		syncWithFop(true, fop); // loadgroup does not refresh grid, true=ask for refresh
		fop.forceResendCurrentStateToLegacyDisplay();
	}

	/**
	 * Add key shortcuts to parent
	 *
	 * @see app.owlcms.nui.shared.AthleteGridContent#createStartTimeButton()
	 */
	@Override
	protected void createStartTimeButton() {
		super.createStartTimeButton();
		if (!hasAthleteTimerControl()) {
			this.startTimeButton.setEnabled(false);
			return;
		}
		boolean notSpanish = !OwlcmsSession.getLocale().getLanguage().startsWith("es");
		boolean keepSpanishKeypadShortcut = FeatureSwitch.KEEP_SPANISH_HYPHEN_SHORTCUT.isEffective();
		currentUI.access(() -> {
			currentUI.addShortcutListener(() -> doStartTime(), Key.COMMA).bindLifecycleTo(this);
			if (notSpanish || keepSpanishKeypadShortcut) {
				currentUI.addShortcutListener(() -> doStartTime(), Key.SLASH).bindLifecycleTo(this);
			}
			currentUI.addShortcutListener(() -> doStartTime(), Key.NUMPAD_DIVIDE).bindLifecycleTo(this);
			currentUI.addShortcutListener(() -> doToggleTime(), Key.NUMPAD_MULTIPLY).bindLifecycleTo(this);
			currentUI.addShortcutListener(() -> doToggleTime(), Key.DIGIT_8, KeyModifier.SHIFT).bindLifecycleTo(this);
		});
	}

	/**
	 * Add key shortcuts to parent
	 *
	 * @see app.owlcms.nui.shared.AthleteGridContent#createStartTimeButton()
	 */
	@Override
	protected void createStopTimeButton() {
		super.createStopTimeButton();
		if (!hasAthleteTimerControl()) {
			this.stopTimeButton.setEnabled(false);
			return;
		}
		currentUI.access(() -> {
			currentUI.addShortcutListener(() -> doStopTime(), Key.PERIOD).bindLifecycleTo(this);
			currentUI.addShortcutListener(() -> doStopTime(), Key.NUMPAD_DECIMAL).bindLifecycleTo(this);
		});
	}

	@Override
	protected FlexLayout createTopBar() {

		this.topBar = new FlexLayout();
		this.topBar.setClassName("athleteGridTopBar");
		this.initialBar = false;

		HorizontalLayout topBarLeft = createTopBarLeft();

		this.lastName = new H2();
		this.lastName.setText("\u2013");
		this.lastName.getStyle().set("margin", "0px 0px 0px 0px");

		setFirstNameWrapper(new H3(""));
		getFirstNameWrapper().getStyle().set("margin", "0px 0px 0px 0px");
		this.firstName = new Span("");
		this.firstName.getStyle().set("margin", "0px 0px 0px 0px");
		this.startNumber = new Span("");
		Style style = this.startNumber.getStyle();
		style.set("margin", "0px 0px 0px 1em");
		style.set("padding", "0px 0px 0px 0px");
		style.set("border", "2px solid var(--lumo-primary-color)");
		style.set("font-size", "90%");
		style.set("width", "1.4em");
		style.set("text-align", "center");
		style.set("display", "inline-block");
		this.startNumber.setVisible(false);
		getFirstNameWrapper().add(this.firstName, this.startNumber);
		Div fullName = new Div(this.lastName, getFirstNameWrapper());
		fullName.getElement().setAttribute("data-testid", "current-athlete-name");

		this.attempt = new H2();
		this.attempt.getElement().setAttribute("data-testid", "current-athlete-attempt");
		this.weight = new H2();
		this.weight.setText("");
		this.weight.getElement().setAttribute("data-testid", "current-athlete-weight");
		PassiveTimerElement passiveTimer = createPassiveAthleteTimer();
		H1 time = new H1(passiveTimer);
		clearVerticalMargins(this.attempt);
		clearVerticalMargins(time);
		clearVerticalMargins(this.weight);

		this.buttons = announcerButtons(this.topBar);
		this.buttons.setPadding(false);
		this.buttons.setMargin(false);
		this.buttons.setSpacing(true);

		this.breaks = breakButtons(this.topBar);
		this.breaks.setPadding(false);
		this.breaks.setMargin(false);
		this.breaks.setSpacing(true);

		this.decisions = decisionButtons(this.topBar);
		this.decisions.setPadding(false);
		this.decisions.setMargin(false);
		this.decisions.setSpacing(true);
		this.decisions.setAlignItems(FlexComponent.Alignment.BASELINE);

		this.topBar.setSizeFull();
		this.topBar.add(topBarLeft, fullName, this.attempt, this.weight, time);
		if (this.buttons != null) {
			this.topBar.add(this.buttons);
		}
		if (this.decisions != null) {
			this.topBar.add(this.decisions);
		}
		if (this.breaks != null) {
			this.topBar.add(this.breaks);
		}

		this.topBar.setJustifyContentMode(FlexComponent.JustifyContentMode.AROUND);
		this.topBar.setAlignItems(FlexComponent.Alignment.CENTER);
		this.topBar.setAlignSelf(Alignment.CENTER, this.attempt, this.weight, time);
		this.topBar.setFlexGrow(0.5, fullName);
		this.topBar.setFlexGrow(0.2, topBarLeft);
		applyPassiveControls();
		return this.topBar;
	}

	/**
	 * @see app.owlcms.nui.shared.AthleteGridContent#createTopBarGroupSelect()
	 */
	@Override
	protected void createTopBarGroupSelect() {
		// there is already all the SQL filtering logic for the group attached
		// hidden field in the crudGrid part of the page so we just set that
		// filter.

		List<Group> groups = GroupRepository.findAll();
		groups.sort(Group.groupSelectionComparator);

		var fop = getFop();
		Group group = fop.getGroup();
		logger.trace("initial setting group to {} {}", group, LoggerUtils.whereFrom());
		currentUI.access(() -> getGroupFilter().setValue(group));

		this.topBarMenu = new GroupSelectionMenu(groups, fop.getGroup(),
		        fop,
		        (g1) -> {
			        Group target = g1.compareTo(fop.getGroup()) == 0 ? null : g1;
			        SessionSelectionGuard.warnIfNotReady(target);
			        fop.fopEventPost(new FOPEvent.SwitchGroup(target, this));
		        },
		        (g1) -> fop.fopEventPost(new FOPEvent.SwitchGroup(null, this)));
		this.topBarMenu.setEnabled(!isPassiveSpeaker());
		createTopBarSettingsMenu();
	}

	@Override
	protected void createTopBarSettingsMenu() {
		this.topBarSettings = new MenuBar();
		this.topBarSettings.addThemeVariants(MenuBarVariant.LUMO_SMALL, MenuBarVariant.LUMO_TERTIARY_INLINE);
		MenuItem item2 = this.topBarSettings.addItem(new Icon(VaadinIcon.COG));
		SubMenu subMenu2 = item2.getSubMenu();

		addSpeakerModeSwitch(subMenu2);

		// FieldOfPlay fop = OwlcmsSession.getFop();
		MenuItem subItemSoundOn = subMenu2.addItem(
		        Translator.translate("DisplayParameters.ClockSoundOn"),
		        e -> {
			        switchSoundMode(!this.isSilenced(), true);
			        e.getSource().setChecked(!this.isSilenced());
		        });
		subItemSoundOn.setCheckable(true);
		subItemSoundOn.setChecked(!this.isSilenced());

		MenuItem subItemDownOn = subMenu2.addItem(
		        Translator.translate("DisplayParameters.DownSoundOn"),
		        e -> {
			        switchDownMode(!this.isDownSilenced(), true);
			        e.getSource().setChecked(!this.isDownSilenced());
		        });
		subItemDownOn.setCheckable(true);
		subItemDownOn.setChecked(!this.isDownSilenced());

		MenuItem subItemSingleRef = subMenu2.addItem(
		        Translator.translate("Settings.SingleReferee"));
		this.singleRefereeItem = subItemSingleRef;
		subItemSingleRef.setCheckable(true);
		subItemSingleRef.setChecked(this.isSingleReferee());
		subItemSingleRef.setEnabled(!isPassiveSpeaker());

		// MenuItem immediateDecision = subMenu2.addItem(
		// Translator.translate("Settings.ImmediateDecision"));
		// immediateDecision.setCheckable(true);
		// immediateDecision.setChecked(fop.isAnnouncerDecisionImmediate());

		MenuItem showLights = subMenu2.addItem(
		        Translator.translate("DisplayParameters.showDecisionLights"),
		        e -> {
			        switchLiveLightsMode(this, !this.isLiveLights(), true);
			        e.getSource().setChecked(this.isLiveLights());
		        });
		showLights.setCheckable(true);
		showLights.setChecked(this.isLiveLights());

		MenuItem centerDeclarations = subMenu2.addItem(
		        Translator.translate("DisplayParameters.centerNotifications"),
		        e -> {
			        switchCenteringMode(this, !this.isCenterNotifications(), true);
			        e.getSource().setChecked(this.isCenterNotifications());
		        });
		centerDeclarations.setCheckable(true);
		centerDeclarations.setChecked(this.isCenterNotifications());

		MenuItem showDeclarations = subMenu2.addItem(
		        Translator.translate("DisplayParameters.showDeclarationNotifications"),
		        e -> {
			        switchDeclarationsMode(this, !this.isDeclarations(), true);
			        e.getSource().setChecked(this.isDeclarations());
		        });
		showDeclarations.setCheckable(true);
		showDeclarations.setChecked(this.isDeclarations());

		// immediateDecision.addClickListener(e -> {
		// boolean announcerDecisionImmediate = !fop.isAnnouncerDecisionImmediate();
		// switchImmediateDecisionMode(this, announcerDecisionImmediate, true);
		// switchSingleRefereeMode(this, !announcerDecisionImmediate, true);
		// switchLiveLightsMode(this, !announcerDecisionImmediate, true);
		// subItemSingleRef.setChecked(!announcerDecisionImmediate);
		// immediateDecision.setChecked(announcerDecisionImmediate);
		// showLights.setChecked(isLiveLights());
		// });

		subItemSingleRef.addClickListener(e -> {
			if (isPassiveSpeaker()) {
				return;
			}
			boolean singleReferee2 = !this.isSingleReferee();
			switchSingleRefereeMode(this, singleReferee2, true);
			FieldOfPlay fop2 = getFop();
			if (fop2 != null) {
				fop2.setSingleReferee(singleReferee2);
			}
			e.getSource().setChecked(singleReferee2);
		});

	}

	/**
	 * @see app.owlcms.nui.shared.AthleteGridContent#decisionButtons(com.vaadin.flow.component.orderedlayout.HorizontalLayout)
	 */
	@Override
	protected HorizontalLayout decisionButtons(FlexLayout announcerBar) {
		Button good = new Button(new Icon(VaadinIcon.CHECK), (e) -> goodLift());
		good.getElement().setAttribute("theme", "success icon");

		Button bad = new Button(new Icon(VaadinIcon.CLOSE), (e) -> badLift());
		bad.getElement().setAttribute("theme", "error icon");
		boolean canDecide = hasDecisionButtonsControl();
		good.setEnabled(canDecide);
		bad.setEnabled(canDecide);

		if (canDecide) {
			currentUI.access(() -> {
				currentUI.addShortcutListener(() -> goodLift(), Key.F2).bindLifecycleTo(this);
				currentUI.addShortcutListener(() -> badLift(), Key.F4).bindLifecycleTo(this);
			});
		}

		HorizontalLayout decisions = new HorizontalLayout(good, bad);
		return decisions;
	}

	protected void addSpeakerModeSwitch(SubMenu settings) {
		if (isPassiveSpeaker() && !AccessUi.canOpen(getPrincipal(), AnnouncerContent.class, getFop())) {
			return;
		}
		MenuItem controlsActive = settings.addItem(Translator.translate(isPassiveSpeaker() ? "Announcer.SwitchToActive" : "Announcer.SwitchToPassive"), event -> {
			Map<String, List<String>> parameters = new HashMap<>(getDefaultParameters().getParameters());
			parameters.putAll(getLocation().getQueryParameters().getParameters());
			parameters.put(FOP, List.of(getFop().getName()));
			parameters.put(SoundParameters.SILENT, List.of(Boolean.toString(isSilenced())));
			parameters.put(SoundParameters.DOWNSILENT, List.of(Boolean.toString(isDownSilenced())));
			parameters.put(SoundParameters.SINGLEREF, List.of(Boolean.toString(isSingleReferee())));
			parameters.put(SoundParameters.LIVE_LIGHTS, List.of(Boolean.toString(isLiveLights())));
			parameters.put(SoundParameters.SHOW_DECLARATIONS, List.of(Boolean.toString(isDeclarations())));
			parameters.put(SoundParameters.CENTER_NOTIFICATIONS, List.of(Boolean.toString(isCenterNotifications())));
			getUI().ifPresent(attachedUI -> {
				Class<? extends AnnouncerContent> target = isPassiveSpeaker() ? AnnouncerContent.class : PassiveAnnouncerContent.class;
				attachedUI.getPage().setLocation(URLUtils.getUrlFromTargetClass(target, null, new QueryParameters(parameters)));
			});
		});
		controlsActive.setCheckable(true);
		controlsActive.setChecked(!isPassiveSpeaker());
	}

	@Override
	protected void onAttach(AttachEvent attachEvent) {
		super.onAttach(attachEvent);
		this.ui = UI.getCurrent();
		createTopBarGroupSelect();
		FieldOfPlay fop = getFop();
		if (fop != null && !isPassiveSpeaker()) {
			fop.forceResendCurrentStateToLegacyDisplay();
		}
		// setLiveLights(!FeatureSwitch.NO_LIVE_LIGHTS.isEffective());
		// setCenterNotifications(FeatureSwitch.CENTER_ANNOUNCER_NOTIFICATIONS.isEffective());
		defineFilters(this.getCrudGrid());
	}

	private void applyPassiveControls() {
		if (!isPassiveSpeaker()) {
			return;
		}
		for (Component control : new Component[] { this.buttons, this.decisions, this.introCountdownButton,
		        this.startLiftingButton, this.medalsDownloadButton, this.medalCeremonyButton }) {
			if (control != null) {
				control.setVisible(false);
				control.getElement().setEnabled(false);
			}
		}
		if (this.breakButton != null) {
			this.breakButton.setEnabled(false);
			this.breakButton.setVisible(true);
			boolean paused = getFop() != null && getFop().getState() == FOPState.BREAK;
			this.breakButton.getStyle().set("opacity", "1")
			        .set("background-color", paused ? "var(--lumo-error-color)" : "var(--lumo-error-color-10pct)")
			        .set("color", paused ? "var(--lumo-error-contrast-color)" : "var(--lumo-error-text-color)");
		}
	}

	private void badLift() {
		postDecision(false);
	}

	private void goodLift() {
		postDecision(true);
	}

	private void postDecision(boolean decision) {
		var fop = getFop();
		if (!hasDecisionButtonsControl() || fop == null || !isDecisionDebounceExpired(decision)) {
			return;
		}
		fop.fopEventPost(new FOPEvent.ExplicitDecision(fop.getCurAthlete(), this.getOrigin(), decision,
		        decision, decision, decision));
	}

	private boolean isDecisionDebounceExpired(boolean decision) {
		long now = System.currentTimeMillis();
		long timeElapsed = now - this.previousDecisionMillis;
		boolean repeatedDecision = this.previousDecision != null && this.previousDecision == decision;
		this.previousDecision = decision;
		this.previousDecisionMillis = now;
		return !repeatedDecision || timeElapsed > DECISION_DEBOUNCE_MILLIS;
	}

	private void juryDecisionDialog(UIEvent.JuryNotification e, JuryDeliberationEventType juryDecision) {
		logger.debug("juryDecisionDialog called: juryDecision={} existingDialog={} {}", 
			juryDecision, (this.juryConfirmationDialog != null), LoggerUtils.whereFrom());
		if (this.juryConfirmationDialog != null && juryDecision == null) {
			// Dialog already exists, don't recreate it on START_DELIBERATION
			logger.debug("Dialog already exists, not recreating for START_DELIBERATION");
			return;
		}
		
		if (this.juryConfirmationDialog != null) {
			// Jury made a decision, close existing dialog
			logger.debug("Closing existing dialog for jury decision update");
			this.juryConfirmationDialog.close();
		}
		if (this.stoppageAckNotification != null) {
			this.stoppageAckNotification.close();
		}
		
		// Create custom dialog with proper footer
		logger.debug("Creating new JuryDecisionDialog");
		JuryDecisionDialog dialog = new JuryDecisionDialog(getPrincipal(), this, e, juryDecision, () -> {
			this.deliberationNotificationSent = false;
			this.juryConfirmationDialog = null;
		});
		
		this.juryConfirmationDialog = dialog;
		dialog.open();
		logger.debug("Dialog opened");
	}

}

