/*******************************************************************************
 * Copyright © 2009-present Jean-François Lamy
 *
 * Licensed under the Non-Profit Open Software License version 3.0  ("NPOSL-3.0")
 * License text at https://opensource.org/licenses/NPOSL-3.0
 *******************************************************************************/
package app.owlcms.displays.scoreboard;

import java.io.FileNotFoundException;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Collections;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.BiPredicate;

import org.slf4j.LoggerFactory;

import com.google.common.collect.ImmutableList;
import com.google.common.eventbus.EventBus;
import com.google.common.eventbus.Subscribe;
import com.vaadin.flow.component.AttachEvent;
import com.vaadin.flow.component.ClientCallable;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.littemplate.LitTemplate;
import com.vaadin.flow.dom.Element;
import com.vaadin.flow.router.Location;

import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.BaseJsonNode;
import tools.jackson.databind.node.ObjectNode;

import app.owlcms.apputils.SoundUtils;
import app.owlcms.apputils.queryparameters.DisplayParameters;
import app.owlcms.apputils.queryparameters.ResultsParameters;
import app.owlcms.data.agegroup.AgeGroup;
import app.owlcms.data.agegroup.Championship;
import app.owlcms.data.athlete.Athlete;
import app.owlcms.data.athlete.LiftDefinition.Changes;
import app.owlcms.data.athlete.LiftInfo;
import app.owlcms.data.athlete.XAthlete;
import app.owlcms.data.athleteSort.AbstractLifterComparator;
import app.owlcms.data.athleteSort.AthleteSorter;
import app.owlcms.data.athleteSort.Ranking;
import app.owlcms.data.athleteSort.ScoreboardRankData;
import app.owlcms.data.category.Category;
import app.owlcms.data.category.Participation;
import app.owlcms.data.competition.Competition;
import app.owlcms.data.config.Config;
import app.owlcms.data.config.FeatureSwitch;
import app.owlcms.data.group.Group;
import app.owlcms.data.records.PersonalRecords;
import app.owlcms.data.team.Team;
import app.owlcms.displays.video.StylesDirSelection;
import app.owlcms.fieldofplay.FOPState;
import app.owlcms.fieldofplay.FieldOfPlay;
import app.owlcms.fieldofplay.FieldOfPlay.ProjectedRank;
import app.owlcms.i18n.Translator;
import app.owlcms.init.OwlcmsFactory;
import app.owlcms.init.OwlcmsSession;
import app.owlcms.nui.lifting.UIEventProcessor;
import app.owlcms.nui.shared.HasBoardMode;
import app.owlcms.nui.shared.SafeEventBusRegistration;
import app.owlcms.uievents.BreakDisplay;
import app.owlcms.uievents.BreakType;
import app.owlcms.uievents.CeremonyType;
import app.owlcms.uievents.UIEvent;
import app.owlcms.uievents.UIEvent.LiftingOrderUpdated;
import app.owlcms.utils.CSSUtils;
import app.owlcms.utils.JsonUtils;
import app.owlcms.utils.LoggerUtils;
import app.owlcms.utils.ResourceWalker;
import app.owlcms.utils.URLUtils;
import app.owlcms.utils.StartupUtils;
import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;

/**
 * Class BaseResults
 *
 * Show results scoreboard for a session, including records and leaders
 *
 */
@SuppressWarnings({ "serial", "deprecation" })

public class BaseResults extends LitTemplate
        implements DisplayParameters, SafeEventBusRegistration, UIEventProcessor, BreakDisplay,
        HasBoardMode, StylesDirSelection {

	private static final int ABBREVIATED_NAME_MIN_LENGTH = 45;
	private static final DateTimeFormatter CLIENT_TIME_FORMATTER = DateTimeFormatter.ofPattern("HH:mm:ss.SSS")
	        .withZone(ZoneId.systemDefault());

	protected Group curGroup;
	protected List<Athlete> displayOrder;
	protected EventBus uiEventBus;
	Map<String, List<String>> urlParameterMap = new HashMap<>();
	private boolean abbreviatedName;
	private HashMap<Athlete, String> athleteToFlag = new HashMap<>();
	private ArrayNode cattempts;
	private boolean darkMode = true;
	private boolean downSilenced = true;
	private Double emFontSize;
	private FieldOfPlay fop;
	private Group group;
	private boolean leadersDisplay;
	private int liftsDone;
	private Location location;
	private UI locationUI;
	protected final Logger logger = (Logger) LoggerFactory.getLogger(BaseResults.class);
	private boolean publicDisplay;
	private boolean recordsDisplay;
	private boolean decisionSectionDecisionActive;
	private String routeParameter;
	private ArrayNode sattempts;
	private boolean silenced = true;
	private boolean teamFlags;
	private Double teamWidth;
	private final Logger uiEventLogger = (Logger) LoggerFactory.getLogger("UI" + this.logger.getName());
	private boolean video;
	private boolean currentAttempt;
	private boolean decisionSection;
	private boolean showKgDelta = FeatureSwitch.SHOW_KG_DELTA.isEffective();
	private boolean showKgLeader = FeatureSwitch.SHOW_KG_LEADER.isEffective();
	private String showMedals = "auto";
	private int topN = DisplayParameters.DEFAULT_TOP_N;
	private boolean groupPinnedFromURL;
	// captured on the UI thread; getAthleteJson runs in uiAccess closures on event-bus threads
	// where OwlcmsSession.getLocale() is unreliable.
	protected Locale capturedLocale = Locale.ENGLISH;

	public BaseResults() {
		this.uiEventLogger.setLevel(Level.INFO);
		OwlcmsFactory.waitDBInitialized();
		this.getElement().setProperty("autoversion", StartupUtils.getAutoVersion());
		this.getElement().setProperty("scoreboardType", this.getClass().getSimpleName());
		this.getElement().setProperty("attemptTraces",
		        FeatureSwitch.ATTEMPT_TRACES.isEffective());
		this.capturedLocale = OwlcmsSession.getLocale();

		overrideColors(this.getElement());
	}

	/**
	 * @see app.owlcms.uievents.BreakDisplay#doBreak(app.owlcms.uievents.UIEvent)
	 */
	@Override
	public void doBreak(UIEvent event) {
		UIEventProcessor.uiAccess(this, this.uiEventBus, () -> doBreakLocked(event));
	}

	protected void doBreakLocked(UIEvent event) {
		// this.logger.debug("BaseResults doBreakLocked {}", LoggerUtils.stackTrace());
		FieldOfPlay fop = getFop();
		if (fop == null) {
			return;
		}
		setBoardMode(fop.getState(), fop.getBreakType(), fop.getCeremonyType(), this.getElement());

		boolean medalCeremony = fop.getCeremonyType() == CeremonyType.MEDALS;
		this.getElement().setProperty("medalCeremony", medalCeremony);
		boolean hideBreakTimer = fop.getBreakType() == BreakType.GROUP_DONE
		        || fop.getCeremonyType() == CeremonyType.INTRODUCTION
		        || medalCeremony;
		this.getElement().setProperty("hideBreakTimer", hideBreakTimer);
		this.getElement().setProperty("decisionSectionBreakTimerRunning", fop.getBreakTimer().isRunning());
		String groupName = inferGroupName(fop.getCeremonyType());
		String message = inferMessage(fop.getBreakType(), fop.getCeremonyType(), medalCeremony || isPublicDisplay());
		String title = groupName.isBlank() ? message : groupName + " &ndash; " + message;
		this.getElement().setProperty("fullName", title);
		boolean juryOrChallenge = fop.getBreakType() == BreakType.JURY
		        || fop.getBreakType() == BreakType.CHALLENGE;
		this.getElement().setProperty("decisionSectionBreakText",
		        juryOrChallenge ? "" : message);
		this.getElement().setProperty("teamName", "");
		this.getElement().setProperty("attempt", "");
		this.getElement().setProperty("kgSymbol", Translator.translate("KgSymbol"));
		Athlete a = fop.getCurAthlete();

		this.getElement().setProperty("weight", "");
		Integer nextAttemptRequestedWeight = null;
		if (a != null) {
			nextAttemptRequestedWeight = a.getNextAttemptRequestedWeight();
		}
		if (fop.getCeremonyType() == null && a != null && nextAttemptRequestedWeight != null
		        && nextAttemptRequestedWeight > 0) {
			this.getElement().setProperty("weight", nextAttemptRequestedWeight);
		}
		setDisplay();
		updateDisplay(computeLiftType(a), fop);
	}

	@Override
	public void doCeremony(UIEvent.CeremonyStarted e) {
		doBreakLocked(e);
	}

	public ArrayNode getCattempts() {
		return this.cattempts;
	}

	@Override
	public final Double getEmFontSize() {
		return this.emFontSize;
	}

	@Override
	final public FieldOfPlay getFop() {
		return this.fop;
	}

	@Override
	final public Group getGroup() {
		return this.group;
	}

	public boolean isGroupPinnedFromURL() {
		return this.groupPinnedFromURL;
	}

	public void setGroupPinnedFromURL(boolean groupPinnedFromURL) {
		this.groupPinnedFromURL = groupPinnedFromURL;
	}

	final public Location getLocation() {
		return this.location;
	}

	final public UI getLocationUI() {
		return this.locationUI;
	}

	@Override
	public final String getRouteParameter() {
		return this.routeParameter;
	}

	final public ArrayNode getSattempts() {
		return this.sattempts;
	}

	@Override
	public final Double getTeamWidth() {
		return this.teamWidth;
	}

	final public Map<String, List<String>> getUrlParameterMap() {
		return this.urlParameterMap;
	}

	@Override
	public final boolean isAbbreviatedName() {
		return this.abbreviatedName;
	}

	@Override
	public final boolean isDarkMode() {
		return this.darkMode;
	}

	@Override
	public final boolean isDownSilenced() {
		return this.downSilenced;
	}

	public boolean isJury() {
		return false;
	}

	@Override
	public final boolean isLeadersDisplay() {
		return this.leadersDisplay;
	}

	@Override
	public boolean isPublicDisplay() {
		return this.publicDisplay;
	}

	@Override
	public final boolean isRecordsDisplay() {
		return this.recordsDisplay;
	}

	public boolean isShowInitialDialog() {
		return false;
	}

	@Override
	public final boolean isSilenced() {
		return this.silenced;
	}

	@Override
	public final boolean isVideo() {
		return this.video;
	}

	public final boolean isCurrentAttempt() {
		return this.currentAttempt;
	}

	@Override
	public boolean isDecisionSection() {
		return this.decisionSection;
	}

	@Override
	public boolean isShowKgDelta() {
		return this.showKgDelta;
	}

	@Override
	public boolean isShowKgLeader() {
		return this.showKgLeader;
	}

	protected void clearDecisionSectionDecisionAthlete() {
		this.decisionSectionDecisionActive = false;
		this.getElement().setProperty("decisionSectionDecisionActive", false);
		refreshDecisionSectionCurrentAthlete();
	}

	protected void setDecisionSectionDecisionAthlete(Athlete athlete) {
		this.decisionSectionDecisionActive = true;
		this.getElement().setProperty("decisionSectionDecisionActive", true);
		this.getElement().setProperty("decisionSectionCurrentActive", false);
		Integer startNumber = athlete != null ? athlete.getStartNumber() : null;
		this.getElement().setProperty("decisionSectionStartNumber", startNumber != null ? startNumber.toString() : "");
		this.getElement().setProperty("decisionSectionAthleteName", decisionSectionAthleteName(athlete));
		boolean showAgeGroups = athlete != null
		        && FeatureSwitch.DECISION_SECTION_SHOW_AGE_GROUPS.isEffective();
		this.getElement().setProperty("decisionSectionAgeGroups",
		        showAgeGroups ? athlete.getAgeGroupCodesMainFirstAsString() : "");
	}

	/** Same athlete block as the jury deliberation, shown next to the clock for the current athlete. */
	protected void refreshDecisionSectionCurrentAthlete() {
		if (this.decisionSectionDecisionActive) {
			return;
		}
		FieldOfPlay fop = getFop();
		Athlete a = fop != null ? fop.getCurAthlete() : null;
		boolean show = a != null;
		boolean showAgeGroups = show
		        && FeatureSwitch.DECISION_SECTION_SHOW_AGE_GROUPS.isEffective();
		Integer startNumber = show ? a.getStartNumber() : null;
		this.getElement().setProperty("decisionSectionCurrentActive", show);
		this.getElement().setProperty("decisionSectionStartNumber",
		        startNumber != null ? startNumber.toString() : "");
		this.getElement().setProperty("decisionSectionAthleteName", show ? decisionSectionAthleteName(a) : "");
		this.getElement().setProperty("decisionSectionAgeGroups",
		        showAgeGroups ? a.getAgeGroupCodesMainFirstAsString() : "");
	}

	private String decisionSectionAthleteName(Athlete athlete) {
		if (athlete == null) {
			return "";
		}
		String fullName = getScoreboardDisplayName(athlete);
		if (athlete.getParticipationStatus().isRestrictedParticipation() && !fullName.isBlank()) {
			return Translator.translate("Scoreboard.Extra/Invited", fullName);
		}
		return fullName;
	}

	protected String getScoreboardDisplayName(Athlete athlete) {
		if (athlete == null) {
			return "";
		}
		String fullName = athlete.getDisplayFullName() != null ? athlete.getDisplayFullName() : "";
		if (isAbbreviatedName() && fullName.length() >= ABBREVIATED_NAME_MIN_LENGTH) {
			return athlete.getDisplayAbbreviatedName() != null ? athlete.getDisplayAbbreviatedName() : "";
		}
		return fullName;
	}

	/**
	 * @see app.owlcms.apputils.queryparameters.DisplayParameters#pushEmSize(Element)
	 */
	@Override
	public void pushEmSize(Element element) {
		String formattedEm = null;
		if (this.emFontSize != null) {
			formattedEm = ResultsParameters.formatEN_US.format(this.emFontSize);
			// logger.debug("B pushing em {} {}\n{}",element.getTag(), emFontSize, LoggerUtils.stackTrace());
			element.setProperty("sizeOverride", " --tableFontSize:" + formattedEm + "em;");
		}
	}

	@Override
	public void pushTeamWidth(Element element) {
		if (this.teamWidth != null) {
			String formattedTW = ResultsParameters.formatEN_US.format(this.teamWidth);
			element.setProperty("twOverride", "--clubWidth:" + formattedTW + "em;");
		} else {
			element.setProperty("twOverride", "");
		}
	}

	/**
	 * Reset.
	 */
	public void reset() {
		this.displayOrder = ImmutableList.of();
	}

	@Override
	public final void setAbbreviatedName(boolean b) {
		this.abbreviatedName = b;
	}

	public void setCattempts(ArrayNode cattempts) {
		this.cattempts = cattempts;
	}

	@Override
	public final void setDarkMode(boolean dark) {
		this.darkMode = dark;
		getElement().getClassList().set(DisplayParameters.DARK, dark);
		getElement().getClassList().set(DisplayParameters.LIGHT, !dark);

		String value = this.darkMode ? DisplayParameters.DARK : DisplayParameters.LIGHT;
		getElement().setProperty("darkMode", value);
	}

	@Override
	public void setDownSilenced(boolean silent) {
		this.downSilenced = silent;
	}

	@Override
	public final void setEmFontSize(Double emFontSize) {
		logger.debug("setEmFontSize {}", emFontSize);
		this.emFontSize = emFontSize;
		pushEmSize(this.getElement());
	}

	@Override
	final public void setFop(FieldOfPlay fop) {
		this.fop = fop;
		// Hook for subclasses to propagate FOP to timer elements
		propagateFopToTimerElements(fop);
	}

	/**
	 * Override in subclasses to propagate FOP to timer elements (BreakTimerElement, AthleteTimerElement, DecisionElement).
	 * Timer elements must have their FOP set before they attach to register on the correct event bus.
	 * @param fop the field of play to propagate
	 */
	protected void propagateFopToTimerElements(FieldOfPlay fop) {
		// Default implementation does nothing; subclasses with timer elements should override
	}

	@Override
	final public void setGroup(Group group) {
		this.group = group;
	}

	/**
	 * @see app.owlcms.apputils.queryparameters.DisplayParameters#setLeadersDisplay(boolean)
	 */
	@Override
	public void setLeadersDisplay(boolean b) {
		this.leadersDisplay = b;
		this.getElement().setProperty("showLeaders", b);
		// provisional until the next update; computeLeaders sets the final filler height
		setLeaderFiller(b);
	}

	final public void setLocation(Location location) {
		this.location = location;

	}

	final public void setLocationUI(UI locationUI) {
		this.locationUI = locationUI;
	}

	@Override
	public void setPublicDisplay(boolean publicDisplay) {
		this.publicDisplay = publicDisplay;
	}

	@Override
	public void setRecordsDisplay(boolean b) {
		this.recordsDisplay = b;
		this.getElement().setProperty("showRecords", b);
	}

	@Override
	public final void setRouteParameter(String routeParameter) {
		this.routeParameter = routeParameter;
		if (routeParameter != null && routeParameter.contentEquals("video")) {
			setVideo(true);
		} else if (routeParameter != null && routeParameter.contentEquals("currentAttempt")) {
			setCurrentAttempt(true);
		}
	}

	public void setSattempts(ArrayNode sattempts) {
		this.sattempts = sattempts;
	}

	@Override
	public void setSilenced(boolean silent) {
		this.silenced = silent;
	}

	/**
	 * @param a
	 * @param ja
	 */
	public void setTeamFlag(Athlete a, ObjectNode ja) {
		String prop = null;
		if (this.athleteToFlag.containsKey(a)) {
			prop = this.athleteToFlag.get(a);
		} else {
			String team = a.getTeam();

			if (this.teamFlags && !team.isBlank()) {
				prop = Team.getImgTag(team, "");
			}

			// prop can be null, will be tested with ContainsKey
			this.athleteToFlag.put(a, prop);
			// ja.put("teamLength", team.isBlank() ? "" : (team.length()*1.2) + "ch");
		}
		ja.put("flagURL", prop != null ? prop : "");
		boolean longTeamWithFlag = prop != null && a.getTeam().length() > Competition.SHORT_TEAM_LENGTH;
		ja.put("flagClass", this.teamFlags ? (longTeamWithFlag ? "flags longTeam" : "flags") : "noflags");
	}

	private void initializeTeamFlags(List<Athlete> athletes) {
		if (athletes == null) {
			this.teamFlags = false;
			return;
		}
		if (!URLUtils.checkFlags()) {
			this.teamFlags = false;
			return;
		}
		for (Athlete athlete : athletes) {
			String team = athlete.getTeam();
			String flag = team != null && !team.isBlank() ? Team.getImgTag(team, "") : null;
			this.athleteToFlag.put(athlete, flag);
		}
		this.teamFlags = this.athleteToFlag.values().stream().anyMatch(flag -> flag != null);
	}

	@Override
	public void setTeamWidth(Double tw) {
		this.teamWidth = tw;
		pushTeamWidth(this.getElement());
	}

	final public void setUrlParameterMap(Map<String, List<String>> parametersMap) {
		this.urlParameterMap = parametersMap;
	}

	/**
	 * @see app.owlcms.apputils.queryparameters.DisplayParameters#setVideo(boolean)
	 */
	@Override
	public void setVideo(boolean b) {
		this.video = b;
	}

	public void setCurrentAttempt(boolean b) {
		this.currentAttempt = b;
		getElement().setProperty("currentAttempt", this.currentAttempt);
	}

	@Override
	public void setDecisionSection(boolean b) {
		this.decisionSection = b;
	}

	@Override
	public void setShowKgDelta(boolean b) {
		boolean changed = this.showKgDelta != b;
		this.showKgDelta = b;
		if (changed && isAttached()) {
			refreshShowKgDelta();
		}
	}

	@Override
	public void setShowKgLeader(boolean b) {
		boolean changed = this.showKgLeader != b;
		this.showKgLeader = b;
		if (changed && isAttached()) {
			refreshShowKgDelta();
		}
	}

	protected void refreshShowKgDelta() {
		syncWithFOP();
	}

	@Override
	public String isShowMedals() {
		return this.showMedals;
	}

	@Override
	public void setShowMedals(String value) {
		this.showMedals = value != null ? value : "auto";
		getElement().setProperty("showMedals", this.showMedals);
	}

	@Override
	public int getTopN() {
		return this.topN;
	}

	@Override
	public void setTopN(int topN) {
		this.topN = topN > 0 ? topN : DisplayParameters.DEFAULT_TOP_N;
	}

	@Subscribe
	public void slaveBreakDone(UIEvent.BreakDone e) {
		uiLog(e);
		FieldOfPlay fop = getFop();
		if (fop == null) {
			return;
		}
		UIEventProcessor.uiAccess(this, this.uiEventBus, e, () -> {
			this.getElement().setProperty("decisionSectionBreakTimerRunning", false);
			Athlete a = e.getAthlete();
			setDisplay();
			if (a == null) {
				this.displayOrder = fop.getLiftingOrder();
				a = this.displayOrder.size() > 0 ? this.displayOrder.get(0) : null;
				this.liftsDone = AthleteSorter.countLiftsDone(this.displayOrder);
				doUpdate(a, e);
			} else {
				this.liftsDone = AthleteSorter.countLiftsDone(this.displayOrder);
				doUpdate(a, e);
			}
		});
	}

	@Subscribe
	public void slaveDecisionSectionBreakPaused(UIEvent.BreakPaused e) {
		UIEventProcessor.uiAccess(this, this.uiEventBus, e,
		        () -> this.getElement().setProperty("decisionSectionBreakTimerRunning", false));
	}

	@Subscribe
	public void slaveDecisionSectionBreakSetTime(UIEvent.BreakSetTime e) {
		UIEventProcessor.uiAccess(this, this.uiEventBus, e,
		        () -> this.getElement().setProperty("decisionSectionBreakTimerRunning", false));
	}

	@Subscribe
	public void slaveCeremonyDone(UIEvent.CeremonyDone e) {
		uiLog(e);
		UIEventProcessor.uiAccess(this, this.uiEventBus, () -> {
			setDisplay();
			FieldOfPlay fop = getFop();
			if (fop != null && fop.getState() != FOPState.BREAK && fop.getState() != FOPState.INACTIVE) {
				// the countdown ran out during the medals: an athlete is already called
				syncWithFOP();
				return;
			}
			// revert to current break
			doBreakLocked(null);
		});
	}

	@Subscribe
	public void slaveCeremonyStarted(UIEvent.CeremonyStarted e) {
		// logger.trace"------- slaveCeremonyStarted {}", e.getCeremonyType());
		uiLog(e);
		UIEventProcessor.uiAccess(this, this.uiEventBus, () -> {
			setDisplay();
			doCeremony(e);
		});
	}

	@Subscribe
	public void slaveInitialDecision(UIEvent.InitialDecision e) {
		uiLog(e);
		// The decision section (athlete under review, referee lights, jury circles) is owned by the
		// DecisionBlockState state machine in Results. Nothing to do here.
	}

	@Subscribe
	public void slaveDecision(UIEvent.Decision e) {
		uiLog(e);
		UIEventProcessor.uiAccess(this, this.uiEventBus, e, () -> {
			setDisplay();
			this.getElement().setProperty("decisionVisible", true);
			Athlete a = e.getAthlete();
			// -1 because if decision in on snatch 3 we don't want to show CJ
			updateDisplay(computeLiftType(a.getAttemptsDone() - 1), e.getFop());
			afterSlaveDecision(e);
		});
	}

	@Subscribe
	public void slaveDecisionReset(UIEvent.DecisionReset e) {
		uiLog(e);
		UIEventProcessor.uiAccess(this, this.uiEventBus, e, () -> {
			setDisplay();
			this.getElement().setProperty("decisionVisible", false);
			// Athlete name in the decision section remains visible until the next clock
			// start or break — see slaveJuryStartTime / slaveStartBreak / slaveStartLifting.
			Athlete a = e.getAthlete();
			updateDisplay(computeLiftType(a.getAttemptsDone() - 1), e.getFop());
			afterSlaveDecisionReset(e);
		});
	}

	@Subscribe
	public void slaveDownSignal(UIEvent.DownSignal e) {
		uiLog(e);
		UIEventProcessor.uiAccess(this, this.uiEventBus, e, () -> {
			this.getElement().setProperty("decisionVisible", true);
			setDisplay();
		});
	}

	@Subscribe
	public void slaveGroupDone(UIEvent.GroupDone e) {
		uiLog(e);
		UIEventProcessor.uiAccess(this, this.uiEventBus, () -> {
			setDisplay();
			doDone(e.getGroup());
			afterSlaveGroupDone(e);
		});
	}

	@Subscribe
	public void slaveJuryNotification(UIEvent.JuryNotification e) {
		uiLog(e);
		UIEventProcessor.uiAccess(this, this.uiEventBus, () -> {
			setDisplay();
			if (e.getNewRecord()) {
				spotlightNewRecord();
			}
			afterSlaveJuryNotification(e);
		});
	}

	@Subscribe
	public void slaveOrderUpdated(UIEvent.LiftingOrderUpdated e) {
		uiLog(e);
		if (FeatureSwitch.ATTEMPT_TRACES.isEffective()) {
			logger.warn("{}scoreboard order received seq={} athlete={} startNumber={} weight={} requested={} changedWeight={} attached={}",
					FieldOfPlay.getLoggingName(getFop()), e.getSequence(), e.getAthlete(),
					e.getAthlete() != null ? e.getAthlete().getStartNumber() : null,
					e.getAthlete() != null ? e.getAthlete().getNextAttemptRequestedWeight() : null,
					e.getAthlete() != null ? e.getAthlete().getNextAttemptRequestedWeight() : null,
					e.getNewWeight(), getUI().isPresent());
		}
		UIEventProcessor.uiAccess(this, this.uiEventBus, e, () -> {
			if (FeatureSwitch.ATTEMPT_TRACES.isEffective()) {
				this.getElement().setProperty("scoreboardEventSequence", Long.toString(e.getSequence()));
			}
			Athlete a = e.getAthlete();
			this.displayOrder = getOrder(e.getFop());
			this.liftsDone = AthleteSorter.countLiftsDone(this.displayOrder);
			doUpdate(a, e);
		});
	}

	@ClientCallable
	public void scoreboardTopRendered(String sequence, Double clientEpochMillis, String renderedStartNumber,
	        String renderedName, String renderedWeight, String mode, boolean weightVisible) {
		if (!FeatureSwitch.ATTEMPT_TRACES.isEffective()) {
			return;
		}
		String clientTime = clientEpochMillis == null ? ""
		        : CLIENT_TIME_FORMATTER.format(Instant.ofEpochMilli(clientEpochMillis.longValue()));
		logger.warn("{}scoreboard top rendered eventSeq={} startNumber={} name={} weight={} mode={} weightVisible={} clientTime={}",
		        FieldOfPlay.getLoggingName(getFop()), sequence, renderedStartNumber, renderedName, renderedWeight, mode,
		        weightVisible, clientTime);
	}

	@Subscribe
	public void slaveStartBreak(UIEvent.BreakStarted e) {
		uiLog(e);
		UIEventProcessor.uiAccess(this, this.uiEventBus, () -> {
			setDisplay();
			doBreakLocked(e);
			afterSlaveStartBreak(e);
		});
	}

	@Subscribe
	public void slaveStartLifting(UIEvent.StartLifting e) {
		uiLog(e);
		UIEventProcessor.uiAccess(this, this.uiEventBus, e, () -> {
			setDisplay();
			this.getElement().setProperty("decisionVisible", false);
			this.getElement().setProperty("recordName", "");
			syncWithFOP();
			afterSlaveStartLifting(e);
		});
	}

	protected void afterSlaveDecision(UIEvent.Decision e) {
	}

	protected void afterSlaveDecisionReset(UIEvent.DecisionReset e) {
	}

	protected void afterSlaveGroupDone(UIEvent.GroupDone e) {
	}

	protected void afterSlaveJuryNotification(UIEvent.JuryNotification e) {
	}

	protected void afterSlaveStartBreak(UIEvent.BreakStarted e) {
	}

	protected void afterSlaveStartLifting(UIEvent.StartLifting e) {
	}

	@Subscribe
	public void slaveStopBreak(UIEvent.BreakDone e) {
		uiLog(e);
		UIEventProcessor.uiAccess(this, this.uiEventBus, () -> {
			syncWithFOP();
		});
	}

	@Subscribe
	public void slaveSwitchGroup(UIEvent.SwitchGroup e) {
		uiLog(e);
		UIEventProcessor.uiAccess(this, this.uiEventBus, () -> {
			syncWithFOPLocked(e);
		});
	}

	protected String computedScore(Athlete athlete) {
		return ScoreboardRankData.fields(athlete, this.capturedLocale, false).get("sinclair");
	}


	protected String computedScoreRank(Athlete athlete) {
		return ScoreboardRankData.fields(athlete, this.capturedLocale, false).get("sinclairRank");
	}

	protected void putRankData(Athlete athlete, ObjectNode json, boolean highlightMedals) {
		ScoreboardRankData.fields(athlete, this.capturedLocale, highlightMedals).forEach(json::put);
	}

	protected void putRankData(Athlete athlete, ObjectNode json, boolean highlightMedals, Double leaderScore) {
		ScoreboardRankData.fields(athlete, this.capturedLocale, highlightMedals).forEach(json::put);
	}


	protected void computeLeaders(boolean done) {
		FieldOfPlay fop = getFop();
		if (fop == null) {
			clearProjectedRankText();
			return;
		}
		Athlete curAthlete = fop.getCurAthlete();
		if (curAthlete == null || (FeatureSwitch.MEDALISTS_AS_LEADERS.isEffective()
		        && fop.getState() == FOPState.BREAK
		        && (fop.getBreakType() == BreakType.BEFORE_INTRODUCTION || fop.getBreakType() == BreakType.FIRST_SNATCH))) {
			clearProjectedRankText();
			this.getElement().setPropertyJson("leaders", JsonUtils.nullNode());
			setBottomSize(1);
			setLeaderFiller(false);
			return;
		}
		computeProjectedRankText(fop);
		if (curAthlete.getGender() != null) {
			this.getElement().setProperty("categoryName", curAthlete.getCategory().getDisplayName());
			// Bottom-leaders visibility follows the current athlete's registration category, not every
			// participation in the field of play.
			boolean scoreMedalChampionship = curAthlete.getComputedScoringSystem() != Ranking.TOTAL;

			List<Athlete> leaders = fop.getLeaders();
			// 0 total is not shown -- cannot be a leader from a prior group
			// (when medalistsAsLeaders is false, we show prior group leaders)
			// in a multi-medal championship, zero-total medal holders remain listed
			boolean multiMedal = fop.isCurrentCategoryMultiMedal();
			if (!FeatureSwitch.MEDALISTS_AS_LEADERS.isEffective() && leaders != null
			        && !multiMedal) {
				this.displayOrder = leaders.stream()
					.filter(a -> a.getTotal() > 0)
					.toList();
			} else {
				this.displayOrder = leaders;
			}
			if ((!done || scoreMedalChampionship) && this.displayOrder != null
			        && this.displayOrder.size() > 0) {
				// null as second argument because we do not highlight current athletes in the
				// leaderboard
				this.getElement().setPropertyJson("leaders", getAthletesJson(this.displayOrder, null, fop));
				setBottomSize(this.displayOrder.size() + 2); // spacer + title
				// leaders are shown even though the session may be done: keep the filler
				setLeaderFiller(isLeadersDisplay());
			} else {
				// nothing to show
				this.getElement().setPropertyJson("leaders", JsonUtils.nullNode());
				setBottomSize(1);
				setLeaderFiller(false);
			}
		}
	}

	/** The filler row only exists to push a visible leaderboard down; collapse it otherwise. */
	private void setLeaderFiller(boolean leadersShown) {
		this.getElement().setProperty("leaderFillerHeight", leadersShown
		        ? "--leaderFillerHeight: var(--defaultLeaderFillerHeight)"
		        : "--leaderFillerHeight: 0px");
	}

	private void computeProjectedRankText(FieldOfPlay fop) {
		if (!FeatureSwitch.DECISION_SECTION_PROJECTED_RANKS.isEffective()) {
			clearProjectedRankText();
			return;
		}
		// Snatch rank is only meaningful when snatch medals exist (multi-medal championship).
		// CJ / total rank is meaningful in all competition types (total-only, score, or multi-medal).
		if (!fop.isCjStarted() && !Championship.anyMultiMedal(fop.getActiveChampionships())) {
			clearProjectedRankText();
			return;
		}

		ProjectedRank projectedRank = fop.getProjectedRank();
		if (projectedRank == null) {
			clearProjectedRankText();
			return;
		}

		String projectedRankText;
		if (!fop.isCjStarted()) {
			projectedRankText = Translator.translate("Scoreboard.ProjectedRank.Snatch", projectedRank.liftRank());
		} else if (projectedRank.totalRank() >= 1) {
			projectedRankText = Translator.translate("Scoreboard.ProjectedRank.CJandTotal", projectedRank.liftRank(), projectedRank.totalRank());
		} else {
			projectedRankText = Translator.translate("Scoreboard.ProjectedRank.CJonly", projectedRank.liftRank());
		}
		this.getElement().setProperty("projectedRankText", projectedRankText);
	}

	private void clearProjectedRankText() {
		this.getElement().setProperty("projectedRankText", "");
	}

	/**
	 * For TV and Public scoreboards, the leaderboard is not pushed down to the bottom. The last line of the grid is not present because this leads to too much
	 * space
	 * 
	 * @param normal
	 */
	public void setBottomSize(int normal) {
		// we stretch video and TV ONLY when using the old standard nogrid or grid styles, or if the corresponding "stretch" feature toggle is present
		if (this.isPublicDisplay() || this.isVideo()) {
			// logger.debug("isPublicDisplay {} {} {} {}",
			// isPublicDisplay(),
			// Config.getCurrent().getParamPublicStylesDir().endsWith("grid"),
			// FeatureSwitch.STRETCH_PUBLIC.isEffective(),
			// (isPublicDisplay() && !(Config.getCurrent().getParamPublicStylesDir().endsWith("grid") || FeatureSwitch.STRETCH_PUBLIC.isEffective()))
			// );
			boolean noStretch = (isPublicDisplay()
			        && !(Config.getCurrent().getParamPublicStylesDir().endsWith("grid") || FeatureSwitch.STRETCH_PUBLIC.isEffective()))
			        || (isVideo() && !(Config.getCurrent().getParamVideoStylesDir().endsWith("grid") || FeatureSwitch.STRETCH_VIDEO.isEffective()));
			// noStretch = no filler line to push the leaderboard down
			this.getElement().setProperty("leaderLines", normal - (noStretch ? 1 : 0));
		} else {
			// filler line to push the leaderboard down
			this.getElement().setProperty("leaderLines", normal);
		}
	}

	protected void computeRecords(boolean done) {
		// always compute
		// if (!this.isRecordsDisplay()) {
		// return;
		// }
		FieldOfPlay fop = getFop();
		if (fop == null) {
			return;
		}
		if (FeatureSwitch.MEDALISTS_AS_LEADERS.isEffective()
		        && fop.getState() == FOPState.BREAK
		        && (fop.getBreakType() == BreakType.BEFORE_INTRODUCTION || fop.getBreakType() == BreakType.FIRST_SNATCH)) {
			this.getElement().setPropertyJson("records", JsonUtils.nullNode());
			return;
		}
		Athlete curAthlete = fop.getCurAthlete();
		if (curAthlete != null && curAthlete.getGender() != null) {
			if (!done && showCurrent(fop)) {
				this.getElement().setPropertyJson("records", (BaseJsonNode) fop.getRecordsJson());
			} else {
				// nothing to show
				this.getElement().setPropertyJson("records", JsonUtils.nullNode());
			}
		}
	}

	/**
	 * @param groupAthletes, List<Athlete> liftOrder
	 * @return
	 */
	protected int countBWClasses(List<Athlete> displayOrder) {
		int nbCats = 0;
		String prevBWCat = null;
		Category prevCat = null;
		List<Athlete> athletes = displayOrder != null ? Collections.unmodifiableList(displayOrder)
		        : Collections.emptyList();
		for (Athlete a : athletes) {
			Category curCat = a.getCategory();
			String curBWCat = a.getBWCategory();
			if (isAllBWCategory(a)) {
				if (curCat != null && !curCat.sameAs(prevCat)) {
					// changing categories, put marker before athlete
					nbCats++;
				}
			} else {
				if (curBWCat != null && (prevBWCat == null || !prevBWCat.contentEquals(curBWCat))) {
					// changing categories, put marker before athlete
					nbCats++;
				}
			}
			prevBWCat = curBWCat;
			prevCat = curCat;
		}
		return nbCats;
	}

	/**
	 * @param groupAthletes, List<Athlete> liftOrder
	 * @return
	 */
	protected int countCategories(List<Athlete> displayOrder) {
		int nbCats = 0;
		Category prevCat = null;
		List<Athlete> athletes = displayOrder != null ? Collections.unmodifiableList(displayOrder)
		        : Collections.emptyList();
		for (Athlete a : athletes) {
			Category curCat = a.getCategory();
			if (curCat != null && !curCat.sameAs(prevCat)) {
				// changing categories, put marker before athlete
				nbCats++;
			}

			prevCat = curCat;
		}
		return nbCats;
	}

	protected int countSubsets(List<Athlete> order) {
		// spacers actually emitted by getAthletesJson, +1 for the trailing filler line
		return this.emittedSpacerCount + 1;
	}

	protected void doEmpty() {
		this.setDisplay();
	}

	boolean iwfLook = FeatureSwitch.IWF_LOOK.isEffective();

	protected void doUpdate(Athlete a, UIEvent e) {
		// logger.trace("doUpdate {} {} {}", e != null ? e.getClass().getSimpleName() :
		// "no event", a, a != null ?
		// a.getAttemptsDone() : null);
		boolean leaveTopAlone = false;
		if (e instanceof UIEvent.LiftingOrderUpdated) {
			LiftingOrderUpdated e2 = (UIEvent.LiftingOrderUpdated) e;
			if (e2.isInBreak()) {
				leaveTopAlone = !e2.isDisplayToggle();
				if (a != null) {
					this.getElement().setProperty("weight", a.getNextAttemptRequestedWeight());
				}
				doBreakLocked(e);
			} else {
				leaveTopAlone = !e2.isCurrentDisplayAffected();
			}
		}

		FieldOfPlay fop = e.getFop();
		if (!leaveTopAlone) {
			if (a != null) {
				Group group = fop != null ? fop.getGroup() : null;
				if (group != null && !group.isDone()) {
					this.getElement().setProperty("fullName", getScoreboardDisplayName(a));
					refreshDecisionSectionCurrentAthlete();
					this.getElement().setProperty("teamName", a.getTeam());
					this.getElement().setProperty("startNumber", a.getStartNumber());
					String formattedAttempt = formatAttempt(a.getAttemptsDone());
					this.getElement().setProperty("attempt", formattedAttempt);
					this.getElement().setProperty("weight", a.getNextAttemptRequestedWeight());
				} else {
					// logger.debug("group done {} {}", group, System.identityHashCode(group));
					doBreakLocked(e);
				}
			}
		}
		if (fop != null) {
			updateDisplay(computeLiftType(fop.getCurAthlete()), fop);
		} else {
			updateDisplay(computeLiftType((Integer) null), fop);
		}
	}

	protected String formatInt(Integer value) {
		if (value == null || value == 0) {
			return "-";
		} else if (value < 0) {
			return "(" + Math.abs(value) + ")";
		} else {
			return value.toString();
		}
	}

	protected String formatRank(Integer total) {
		return formatRank(null, total, null, null);
	}

	protected String formatRank(Athlete athlete, Integer rank, Ranking ranking, Category category) {
		return ScoreboardRankData.formatRank(athlete, rank, ranking, category, "&nbsp;", this.capturedLocale);
	}

	protected ArrayNode getAgeGroupNamesJson(LinkedHashMap<String, Participation> currentAthleteParticipations) {
		ArrayNode ageGroups = JsonUtils.array();
		return ageGroups;
	}

	protected String getBodyWeightValue(Athlete a) {
		return ScoreboardRankData.bodyWeight(a, this.capturedLocale);
	}

	protected void getAthleteJson(Athlete a, ObjectNode ja, Category curCat, int liftOrderRank, FieldOfPlay fop) {

		String category;
		category = curCat != null ? curCat.getDisplayName() : "";
		String fullName = getScoreboardDisplayName(a);
		if (a.getParticipationStatus().isRestrictedParticipation() && !fullName.isBlank()) {
			fullName = Translator.translate("Scoreboard.Extra/Invited", fullName);
		}
		ja.put("teamName", a.getTeam() != null ? a.getTeam() : "");
		ja.put("yearOfBirth", a.getYearOfBirth() != null ? a.getYearOfBirth().toString() : "");
		Integer startNumber = a.getStartNumber();
		ja.put("startNumber", (startNumber != null ? startNumber.toString() : ""));
		ja.put("category", category != null ? category : "");
		getAttemptsJson(a, liftOrderRank, fop);
		ja.set("sattempts", getSattempts());
		ja.put("bestSnatch", formatInt(a.getBestSnatch()));
		ja.set("cattempts", getCattempts());
		ja.put("bestCleanJerk", formatInt(a.getBestCleanJerk()));
		ja.put("total", formatInt(a.getTotal()));
		Participation mainRankings = a.getMainRankings();
		if (mainRankings != null) {
			ja.put("snatchRank", formatRank(a, mainRankings.getSnatchRank(), Ranking.SNATCH, mainRankings.getCategory()));
			ja.put("cleanJerkRank", formatRank(a, mainRankings.getCleanJerkRank(), Ranking.CLEANJERK, mainRankings.getCategory()));
			ja.put("totalRank", formatRank(a, mainRankings.getTotalRank(), Ranking.TOTAL, mainRankings.getCategory()));
		} else {
			this.logger.error("main rankings null for {}", a);
		}
		ja.put("attemptNumber", formatInt(a.getAttemptsDone() + 1));
		ja.put("group", a.getGroup().getName());
		ja.put("subCategory", a.getSubCategory());

		ja.put("bodyWeight", getBodyWeightValue(a));
		ja.put("custom1", a.getCustom1() != null ? a.getCustom1() : "");
		ja.put("custom2", a.getCustom2() != null ? a.getCustom2() : "");

		putRankData(a, ja, false);

		boolean notDone = a.getAttemptsDone() < 6;
		String blink = (notDone ? " blink" : "");
		String highlight = "";
		if (fop.getState() != FOPState.DECISION_VISIBLE && notDone && showCurrent(fop)) {
			switch (liftOrderRank) {
				case 1:
					highlight = (" current" + blink);
					break;
				case 2:
					highlight = " next";
					break;
				default:
					highlight = "";
			}
		}
		Athlete previousAthlete = fop.getPreviousAthlete();
		// we use the start number because athlete equality is tricky due to participations.
		if (isJury() && previousAthlete != null && a.getStartNumber().equals(previousAthlete.getStartNumber())) {
			highlight = highlight + " previous";
			// add marker by using a unicode character defined in the translation file
			fullName = Translator.translate("PreviousAthleteOnJuryScoreboard", fullName);
		}
		if (a.getParticipationStatus().isRestrictedParticipation()) {
			highlight = highlight + " outOfCompetition";
		}
		ja.put("fullName", fullName);

		// logger.debug("{} {} {}", a.getShortName(), fop.getState(), highlight);
		ja.put("classname", highlight);
		ja.put("entryTotal", formatInt(a.getEntryTotal()));

		setTeamFlag(a, ja);
	}

	/**
	 * @param groupAthletes, List<Athlete> liftOrder
	 * @return
	 */
	/** number of spacer rows emitted by the last call to {@link #getAthletesJson} */
	protected int emittedSpacerCount = 0;

	protected BaseJsonNode getAthletesJson(List<Athlete> displayOrder, List<Athlete> liftOrder, FieldOfPlay fop) {
		ArrayNode jath = JsonUtils.array();
		int athx = 0;
		int spacerCount = 0;

		Athlete prevAthlete = null;
		long currentId = (liftOrder != null && liftOrder.size() > 0) ? liftOrder.get(0).getId() : -1L;
		long nextId = (liftOrder != null && liftOrder.size() > 1) ? liftOrder.get(1).getId() : -1L;
		List<Athlete> athletes = displayOrder != null ? Collections.unmodifiableList(displayOrder)
		        : Collections.emptyList();
		Map<String, Boolean> allSecondarySubCategory = computeAllSecondarySubCategory(athletes);
		for (Athlete a : athletes) {
			ObjectNode ja = JsonUtils.object();
			if (getSeparatorPredicate().test(a, prevAthlete)) {
				// changing categories, put marker before athlete
				ja.put("isSpacer", true);
				JsonUtils.set(jath, athx, ja);
				ja = JsonUtils.object();
				athx++;
				spacerCount++;
			}
			// compute the blinking rank (1 = current, 2 = next)
			getAthleteJson(a, ja, a.getCategory(), (a.getId() == currentId)
			        ? 1
			        : ((a.getId() == nextId)
			                ? 2
			                : 0),
			        fop);
			appendSubCategorySuffix(a, ja, allSecondarySubCategory);
			String team = a.getTeam();
			if (team != null && team.trim().length() > Competition.SHORT_TEAM_LENGTH) {
				setWideTeamNames(true);
			}
			JsonUtils.set(jath, athx, ja);
			athx++;
			prevAthlete = a;
		}
		this.emittedSpacerCount = spacerCount;
		return jath;
	}

	/**
	 * For each category shown, true if all its athletes in the current display carry a
	 * non-A subcategory (B/C/D group lifting in this session).
	 */
	private Map<String, Boolean> computeAllSecondarySubCategory(List<Athlete> athletes) {
		Map<String, Boolean> allSecondary = new HashMap<>();
		for (Athlete a : athletes) {
			Category cat = a.getCategory();
			if (cat == null) {
				continue;
			}
			String sub = a.getSubCategory();
			boolean secondary = sub != null && !sub.isBlank() && !sub.equalsIgnoreCase("A");
			allSecondary.merge(cat.getCode(), secondary, Boolean::logicalAnd);
		}
		return allSecondary;
	}

	private void appendSubCategorySuffix(Athlete a, ObjectNode ja, Map<String, Boolean> allSecondarySubCategory) {
		Category cat = a.getCategory();
		String sub = a.getSubCategory();
		if (cat != null && sub != null && !sub.isBlank()
		        && allSecondarySubCategory.getOrDefault(cat.getCode(), false)) {
			ja.put("category", cat.getDisplayName() + " " + sub);
		}
	}

	/**
	 * Compute Json string ready to be used by web component template
	 *
	 * CSS classes are pre-computed and passed along with the values; weights are formatted.
	 *
	 * @param a
	 * @param fop
	 * @return json string with nested attempts values
	 */
	protected void getAttemptsJson(Athlete a, int liftOrderRank, FieldOfPlay fop) {
		setSattempts(JsonUtils.array());
		setCattempts(JsonUtils.array());
		XAthlete x = new XAthlete(a);
		Integer curLift = x.getAttemptsDone();
		int ix = 0;
		for (LiftInfo i : x.getRequestInfoArray()) {
			ObjectNode jri = JsonUtils.object();
			String stringValue = i.getStringValue();
			boolean notDone = x.getAttemptsDone() < 6;
			String blink = (notDone ? " blink" : "");

			jri.put("liftStatus", "empty");
			jri.put("stringValue", "");
			if (i.getChangeNo() >= 0) {
				String trim = stringValue != null ? stringValue.trim() : "";
				switch (Changes.values()[i.getChangeNo()]) {
					case ACTUAL:
						if (!trim.isEmpty()) {
							if (trim.contentEquals("-") || trim.contentEquals("0")) {
								jri.put("liftStatus", "fail");
								jri.put("stringValue", "-");
							} else {
								boolean failed = stringValue != null && stringValue.startsWith("-");
								jri.put("liftStatus", failed ? "fail" : "good");
								jri.put("stringValue", formatKg(stringValue));
							}
						}
						break;
					default:
						if (stringValue != null && !trim.isEmpty()) {
							// logger.debug("{} {} {}", fop.getState(), x.getShortName(), curLift);

							String highlight = "";
							// don't blink while decision is visible. wait until lifting displayOrder has
							// been
							// recomputed and we get DECISION_RESET
							int liftBeingDisplayed = i.getLiftNo();
							if (liftBeingDisplayed == curLift && (fop.getState() != FOPState.DECISION_VISIBLE)
							        && showCurrent(fop)) {
								switch (liftOrderRank) {
									case 1:
										highlight = (" current" + blink);
										break;
									case 2:
										highlight = " next";
										break;
									default:
										highlight = "";
								}
							}
							Athlete previousAthlete = fop.getPreviousAthlete();
							if (isJury() && previousAthlete != null && a.getShortName().equals(previousAthlete.getShortName())) {
								highlight = highlight + " previous";
							}
							jri.put("liftStatus", "request");
							if (notDone) {
								jri.put("className", highlight);
							}
							jri.put("stringValue", stringValue);
						}
						break;
				}
			}

			if (ix < 3) {
				JsonUtils.set(getSattempts(), ix, jri);
			} else {
				JsonUtils.set(getCattempts(), ix % 3, jri);
			}
			ix++;
		}
	}

	protected String getDisplayType() {
		return "";
	}

	protected List<Athlete> getOrder(FieldOfPlay fop) {
		return fop.getDisplayOrder();
	}

	/**
	 * @return the separator
	 */
	protected BiPredicate<Athlete, Athlete> getSeparatorPredicate() {
		boolean displayByAgeGroup = Competition.getCurrent().isByAgeGroup();
		boolean bwClassThenAgeGroup = FeatureSwitch.BW_CLASS_THEN_AGE_GROUP.isEffective();
		// logger.debug("displayByAgeGroup {} bwClassThenAgeGroup {}", displayByAgeGroup, bwClassThenAgeGroup);
		BiPredicate<Athlete, Athlete> separator = (cur, prev) -> {
			if (prev == null) {
				return true;
			} else if (displayByAgeGroup || isAllBWCategory(cur)) {
				// score-based all-bodyweight categories need separator in spite of same bounds
				return (cur.getCategory() != null
				        && !cur.getCategory().sameAs(prev.getCategory()));
			} else if (!displayByAgeGroup && !bwClassThenAgeGroup) {
				// no separator unless switch in body weight max
				return (cur.getCategory() != null
				        && cur.getCategory().getMaximumWeight() > (prev.getCategory().getMaximumWeight()));
			} else {
				int compare = AbstractLifterComparator.compareBWCategory(cur, prev);
				return compare != 0;
			}
		};
		return separator;
	}

	/**
	 * @see com.vaadin.flow.component.Component#onAttach(com.vaadin.flow.component.AttachEvent)
	 */
	@Override
	protected void onAttach(AttachEvent attachEvent) {
		// onAttach runs on the UI thread; refresh the captured locale for use in event-bus callbacks.
		this.capturedLocale = OwlcmsSession.getLocale();
		// fop obtained via FOPParameters interface default methods.
		FieldOfPlay fop = getFop();
		if (fop == null) {
			return;
		}
		// Timer elements are injected by Vaadin @Id after setFop() was called.
		// Re-propagate FOP to timer elements now that they're available.
		propagateFopToTimerElements(fop);
		// Page page = UI.getCurrent().getPage();
		// page.retrieveExtendedClientDetails(details -> {
		// logger.debug("{} device resolution : {}x{}",
		// details.isIPad()?"iPad":(details.isIOS()?"iPhone" :
		// details.toString()), details.getScreenWidth(), details.getScreenHeight());
		// });
		resultsInit();
		computeStylesDir(this);

		// get the global category rankings (attached to each athlete)
		this.displayOrder = getOrder(fop);
		initializeTeamFlags(this.displayOrder);

		this.liftsDone = AthleteSorter.countLiftsDone(this.displayOrder);
		syncWithFOPLocked(new UIEvent.SwitchGroup(fop.getGroup(), fop.getState(), fop.getCurAthlete(), this, fop));
		// we listen on uiEventBus.
		this.uiEventBus = uiEventBusRegister(this, fop);

		this.getElement().setProperty("platformName", CSSUtils.sanitizeCSSClassName(fop.getName()));
		this.getElement().setProperty("logoSrc", getLogoSrc());

		getElement().setProperty("showTotal", true);
		getElement().setProperty("showBest", true); // overridden by media queries, not a variable
		getElement().setProperty("showBodyWeight", FeatureSwitch.DISPLAY_BODY_WEIGHT.isEffective());
		getElement().setProperty("video", this.video);
		getElement().setProperty("currentAttempt", this.currentAttempt);
		getElement().setProperty("showMedals", this.showMedals);

		if (!isSilenced() || !isDownSilenced()) {
			SoundUtils.enableAudioContextNotification(this.getElement());
		}
	}

	protected void resultsInit() {
		boolean scoring[] = { false };
		boolean totalMedals[] = { false };
		boolean multiMedals[] = { false };
		FieldOfPlay fop = getFop();
		if (fop != null) {
			setId("scoreboard-" + fop.getName());
			this.curGroup = fop.getGroup();
			setWideTeamNames(false);
			this.getElement().setProperty("competitionName", Competition.getCurrent().getCompetitionName());

			List<Athlete> athletes = getOrder(fop);
			if (athletes != null && athletes.size() > 0) {
				scoring[0] = registrationHasScoreMedals(athletes);
				totalMedals[0] = registrationHasTotalMedals(athletes);
				multiMedals[0] = registrationHasMultiMedals(athletes);
			}
		}
		setTranslationMap();


		List<Athlete> shown = fop != null ? getOrder(fop) : List.of();
		setRankColumns(shown != null ? shown : List.of());
		this.displayOrder = ImmutableList.of();
	}

	protected void setRankColumns(List<Athlete> shown) {
		var championships = shown.stream().map(Athlete::getAgeGroup)
		        .filter(ageGroup -> ageGroup != null).map(AgeGroup::getChampionship).toList();
		Config config = Config.getCurrent();
		var columns = ScoreboardRankData.columns(championships,
		        FeatureSwitch.DISPLAY_BEST_SCORE.isEffective(config),
		        FeatureSwitch.DISPLAY_BEST_SCORE_RANK.isEffective(config),
		        FeatureSwitch.NO_BEST_SCORE_RANK.isEffective(config)
		                || FeatureSwitch.NO_SINCLAIR_RANK.isEffective(config));
		getElement().setProperty("showMedalScore", columns.medalScore());
		getElement().setProperty("showMedalKgTop", columns.medalScore() && isShowKgLeader());
		getElement().setProperty("showMedalKgUp", columns.medalScore() && isShowKgDelta());
		getElement().setProperty("showSinclair", columns.bestScore());
		getElement().setProperty("showSinclairRank", columns.bestRank());
		getElement().setProperty("showLiftRanks", columns.liftRanks());
		getElement().setProperty("showTotalRank", true);
		getElement().setProperty("medalScoringName", ScoreboardRankData.title(columns.medalSystems(), this.capturedLocale));
		getElement().setProperty("scoringName", ScoreboardRankData.title(columns.bestSystems(), this.capturedLocale));

	}

	/**
	 * Whether any displayed registration category awards medals by score (non-TOTAL scoring).
	 *
	 * Registration-category based so that a secondary participation in a score-medal championship does
	 * not affect the columns shown for a total-medal registration category.
	 */
	protected boolean registrationHasScoreMedals(List<Athlete> athletes) {
		return athletes.stream()
		        .map(Athlete::getComputedScoringSystem)
		        .anyMatch(s -> s != Ranking.TOTAL);
	}

	/**
	 * Whether any displayed registration category awards medals by total.
	 */
	protected boolean registrationHasTotalMedals(List<Athlete> athletes) {
		return athletes.stream()
		        .map(Athlete::getComputedScoringSystem)
		        .anyMatch(s -> s == Ranking.TOTAL);
	}

	/**
	 * Whether any displayed registration category awards snatch/clean&jerk/total medals.
	 */
	protected boolean registrationHasMultiMedals(List<Athlete> athletes) {
		return athletes.stream()
		        .map(Athlete::getAgeGroup)
		        .filter(ageGroup -> ageGroup != null)
		        .map(AgeGroup::getChampionship)
		        .filter(championship -> championship != null)
		        .anyMatch(Championship::isSnatchCJTotalMedals);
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
		Config config = Config.getCurrent();
		String publicStylesDir = config.getParamPublicStylesDir();
		String videoStylesDir = config.getParamVideoStylesDir();
		boolean blankStartHeader = isPublicDisplay()
		        && (publicStylesDir.endsWith("paPublic") || publicStylesDir.endsWith("qcPublic"))
		        || isVideo() && (videoStylesDir.endsWith("paTV") || videoStylesDir.endsWith("qcTV"));
		if (blankStartHeader) {
			translations.put("Start", "\u00A0");
		}
		translations.put("ScoringTitle", Translator.translate("Score"));
		if (!FeatureSwitch.MEDALISTS_AS_LEADERS.isEffective()) {
			translations.put("Leaders", Translator.translate("Leaders.PreviousGroups"));
		}
		this.getElement().setPropertyJson("t", translations);
	}

	protected void setWideTeamNames(boolean wide) {
		this.getElement().setProperty("teamWidthClass", (wide ? "wideTeams" : "narrowTeams"));
	}

	protected void uiLog(UIEvent e) {
		if (this.uiEventLogger.isDebugEnabled()) {
			this.uiEventLogger.debug("### {} {} {} {}",
			        this.getClass().getSimpleName(), e.getClass().getSimpleName(), e.getOrigin(),
			        LoggerUtils.whereFrom());
		}
	}

	protected void updateDisplay(String liftType, FieldOfPlay fop) {
		if (fop == null || liftType == null) {
			if (fop == null || fop.getGroup() != null) {
				this.logger.error("updateDisplay: fop is null or liftType is null");
			}
			doEmpty();
			return;
		}
		this.curGroup = fop.getGroup();
		this.displayOrder = getOrder(fop);
		spotlightRecords(fop);
		if (liftType != null && this.curGroup != null && !this.curGroup.isDone()) {
			setDisplayTypeProperty(getDisplayType());
		}

		updateGroupInfo(liftType);
		// getAgeGroupNamesJson must be called before getAthletesJson

		if (fop.getGroup() != null) {
			this.getElement().setPropertyJson("ageGroups", getAgeGroupNamesJson(fop.getAgeGroupMap()));
		}
		this.getElement().setPropertyJson("athletes",
		        getAthletesJson(this.displayOrder, fop.getLiftingOrder(), fop));

		List<Athlete> order = getOrder(fop);
		int resultLines = (order != null ? order.size() : 0) + countSubsets(order);
		boolean done = fop.getState() == FOPState.BREAK && fop.getBreakType() == BreakType.GROUP_DONE;
		this.getElement().setProperty("resultLines", resultLines);

		// computeLeaders decides whether a leaderboard is shown and sizes the filler accordingly
		computeLeaders(done);
		computeRecords(done);
	}

	private String computeLiftType(Athlete a) {
		if (a == null || a.getAttemptsDone() > 6) {
			return null;
		}
		String liftType = a.getAttemptsDone() >= 3 ? Translator.translate("Clean_and_Jerk")
		        : Translator.translate("Snatch");
		return liftType;
	}

	private String computeLiftType(Integer curAttempt) {
		if (curAttempt == null || curAttempt > 6) {
			return null;
		}
		String liftType = curAttempt >= 3 ? Translator.translate("Clean_and_Jerk")
		        : Translator.translate("Snatch");
		return liftType;
	}

	private void doDone(Group g) {
		if (g == null) {
			doEmpty();
		} else {
			computeLeaders(true);
			this.getElement().setProperty("fullName", Translator.translate("Group_number_results", g.toString()));
		}
	}

	private String formatAttempt(Integer attemptNo) {
		String translate = Translator.translate("AttemptBoard_attempt_number", (attemptNo % 3) + 1);
		return translate;
	}

	private String formatKg(String total) {
		return (total == null || total.trim().isEmpty()) ? "-"
		        : (total.startsWith("-") ? "(" + total.substring(1) + ")" : total);
	}

	private boolean isAllBWCategory(Athlete cur) {
		// score-based all-bodyweight categories need to be identified
		var cat = cur.getCategory();
		var min = cat.getMinimumWeight();
		var max = cat.getMaximumWeight();
		return (min < 10 && max > 900);
	}

	private void setDisplay() {
		FieldOfPlay fop = getFop();
		if (fop == null) {
			return;
		}
		Group group = fop.getGroup();
		if (group == null) {
			// a break can still be running after the session is deselected; nothing to show
			this.getElement().setProperty("mode", BoardMode.WAIT.name());
			this.getElement().setProperty("breakType", (String) null);
		} else {
			setBoardMode(fop.getState(), fop.getBreakType(), fop.getCeremonyType(), this.getElement());
		}
		String description = null;
		if (group != null) {
			description = getNormalizedGroupDescription(group);
			if (description == null) {
				description = Translator.translate("Group_number", group.getName());
			}
		}
		this.getElement().setProperty("groupDescription", description != null ? description : "");
	}

	private String getNormalizedGroupDescription(Group group) {
		if (group == null) {
			return null;
		}
		String description = group.getDescription();
		return description != null && !description.isBlank() ? description : null;
	}

	private void setDisplayTypeProperty(String displayType) {
		this.getElement().setProperty("displayType", displayType);
	}

	private void setGroupDescriptionProperty(String groupDescription) {
		this.getElement().setProperty("groupDescription", groupDescription);
	}

	private void setGroupNameProperty(String value) {
		// logger.debug("setGroupNameProperty {} from {}",value,
		// LoggerUtils.whereFrom());
		this.getElement().setProperty("groupInfo", value);
	}

	private void setLiftsDoneProperty(String value) {
		this.getElement().setProperty("liftsDone", value);
	}

	private boolean showCurrent(FieldOfPlay fop) {
		if (isPublicDisplay() && fop.getState() == FOPState.BREAK && fop.getCeremonyType() != null) {
			return false;
		}
		return true;
	}

	private void spotlightNewRecord() {
		this.getElement().setProperty("recordKind", "new");
		this.getElement().setProperty("recordMessage", Translator.translate("Scoreboard.NewRecord"));
	}

	private void spotlightRecordAttempt() {
		this.getElement().setProperty("recordKind", "attempt");
		this.getElement().setProperty("recordMessage",
		        Translator.translate("Scoreboard.RecordAttempt"));
	}

	private void spotlightRecords(FieldOfPlay fop) {
		if (!PersonalRecords.ordinaryOnly(fop.getNewRecords()).isEmpty()) {
			spotlightNewRecord();
		} else if (!PersonalRecords.ordinaryOnly(fop.getChallengedRecords()).isEmpty()) {
			spotlightRecordAttempt();
		} else {
			this.getElement().setProperty("recordKind", "none");
		}
	}

	private void syncWithFOP() {
		FieldOfPlay fop = getFop();
		if (fop != null) {
			syncWithFOPLocked(new UIEvent.SwitchGroup(fop.getGroup(), fop.getState(), fop.getCurAthlete(), this, fop));
		}
	}

	protected void syncWithFOPLocked(UIEvent.SwitchGroup e) {
		var fop = e.getFop();
		setFop(fop);
		setGroup(fop != null ? fop.getGroup() : null);
		switch (e.getFop().getState()) {
			case INACTIVE:
				doEmpty();
				break;
			case BREAK:
				if (e.getGroup() == null) {
					doEmpty();
				} else {
					resultsInit();
					doUpdate(e.getAthlete(), e);
					doBreakLocked(e);
				}
				break;
			default:
				resultsInit();
				setDisplay();
				doUpdate(e.getAthlete(), e);
		}
	}

	private void updateGroupInfo(String liftType) {
		String groupDescription = getNormalizedGroupDescription(this.curGroup);
		if (this.curGroup != null && this.curGroup.isDone()) {
			setGroupNameProperty(groupDescription != null ? groupDescription : "\u00a0");
			setLiftsDoneProperty("");
		} else if (this.curGroup != null && liftType != null) {
			String name = groupDescription != null ? groupDescription : this.curGroup.getName();
			// same rule as the number of attempts next to it: after the last snatch, both are for the clean and jerk
			String countedLift = Translator
			        .translate(AthleteSorter.isSnatchDone(this.displayOrder) ? "Clean_and_Jerk" : "Snatch");
			String value = groupDescription == null ? Translator.translate("Scoreboard.GroupLiftType", name, countedLift)
			        : Translator.translate("Scoreboard.DescriptionLiftTypeFormat", groupDescription, countedLift);
			setGroupNameProperty(value);
			this.liftsDone = AthleteSorter.countLiftsDone(this.displayOrder);
			if ((isPublicDisplay() || isVideo())) {
				setLiftsDoneProperty("");
			} else {
				setLiftsDoneProperty(" \u2013 " + Translator.translate("Scoreboard.AttemptsDone", this.liftsDone));
			}
		} else {
			if ((isPublicDisplay() || isVideo()) && groupDescription != null) {
				setLiftsDoneProperty(groupDescription);
				setGroupDescriptionProperty("");
			}
			setGroupNameProperty("");
		}
	}

	protected String getLogoSrc() {
		try {
			ResourceWalker.getFileOrResourcePath("logos/bottomLogo.svg");
			return "local/logos/bottomLogo.svg";
		} catch (FileNotFoundException e) {
			try {
				ResourceWalker.getFileOrResourcePath("logos/bottomLogo.png");
				return "local/logos/bottomLogo.png";
			} catch (FileNotFoundException e2) {
				try {
					ResourceWalker.getFileOrResourcePath("logos/left.svg");
					return "local/logos/left.svg";
				} catch (FileNotFoundException e3) {
					try {
						ResourceWalker.getFileOrResourcePath("logos/left.png");
						return "local/logos/left.png";
					} catch (FileNotFoundException e4) {
						// nothing found; still point to bottomLogo.svg so the
						// missing image location is obvious in the UI
						return "local/logos/bottomLogo.svg";
					}
				}
			}
		}
	}
}