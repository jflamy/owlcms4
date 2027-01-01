/*******************************************************************************
 * Copyright © 2009-present Jean-François Lamy
 *
 * Licensed under the Non-Profit Open Software License version 3.0  ("NPOSL-3.0")
 * License text at https://opensource.org/licenses/NPOSL-3.0
 *******************************************************************************/
package app.owlcms.monitors;

import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Map.Entry;
import java.util.Objects;
import java.util.function.Supplier;
import org.slf4j.LoggerFactory;

import com.google.common.eventbus.EventBus;
import com.google.common.eventbus.Subscribe;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

import app.owlcms.data.agegroup.AgeGroup;
import app.owlcms.data.agegroup.Championship;
import app.owlcms.data.athlete.Athlete;
import app.owlcms.data.athlete.EligibleForIndividualRankingStatus;
import app.owlcms.data.athlete.LiftDefinition.Changes;
import app.owlcms.data.athlete.LiftInfo;
import app.owlcms.data.athlete.XAthlete;
import app.owlcms.data.athleteSort.AthleteSorter;
import app.owlcms.data.athleteSort.ScoreboardRankData;
import app.owlcms.data.category.Category;
import app.owlcms.data.category.Participation;
import app.owlcms.data.competition.Competition;
import app.owlcms.data.config.Config;
import app.owlcms.data.config.FeatureSwitch;
import app.owlcms.data.group.Group;
import app.owlcms.data.records.PersonalRecords;
import app.owlcms.data.platform.Platform;
import app.owlcms.data.team.Team;
import app.owlcms.fieldofplay.ClockAllocation;
import app.owlcms.fieldofplay.FOPState;
import app.owlcms.fieldofplay.FieldOfPlay;
import app.owlcms.fieldofplay.IBreakTimer;
import app.owlcms.fieldofplay.IProxyTimer;
import app.owlcms.i18n.Translator;
import app.owlcms.init.OwlcmsFactory;
import app.owlcms.init.OwlcmsSession;
import app.owlcms.nui.shared.HasBoardMode;
import app.owlcms.uievents.BreakDisplay;
import app.owlcms.uievents.BreakType;
import app.owlcms.uievents.CeremonyType;
import app.owlcms.uievents.DecisionEventType;
import app.owlcms.uievents.JuryDeliberationEventType;
import app.owlcms.uievents.ReviewLabels;
import app.owlcms.uievents.UIEvent;
import app.owlcms.uievents.UIEvent.BreakDone;
import app.owlcms.uievents.UIEvent.BreakPaused;
import app.owlcms.uievents.UIEvent.BreakSetTime;
import app.owlcms.uievents.UIEvent.BreakStarted;
import app.owlcms.uievents.UIEvent.CeremonyDone;
import app.owlcms.uievents.UIEvent.InitialDecision;
import app.owlcms.uievents.UIEvent.JuryNotification;
import app.owlcms.uievents.UIEvent.LiftingOrderUpdated;
import app.owlcms.uievents.UIEvent.SetTime;
import app.owlcms.uievents.UIEvent.StartTime;
import app.owlcms.uievents.UIEvent.StopTime;
import app.owlcms.monitors.websocket.AthleteExporter;
import app.owlcms.monitors.websocket.ForwarderDecisionState;
import app.owlcms.monitors.websocket.ForwarderPayloadBuilder;
import app.owlcms.monitors.websocket.ForwarderPayloadBuilder.CompetitionDataExport;
import app.owlcms.monitors.websocket.WebSocketEventSender;
import app.owlcms.utils.DatabaseZipHelper;
import app.owlcms.utils.FlagsZipHelper;
import app.owlcms.utils.GamxZipHelper;
import app.owlcms.utils.LogosZipHelper;
import app.owlcms.utils.PicturesZipHelper;
import app.owlcms.utils.StartupUtils;
import app.owlcms.utils.TranslationsZipHelper;
import app.owlcms.utils.JsonUtils;
import app.owlcms.utils.LoggerUtils;
import app.owlcms.utils.URLUtils;
import app.owlcms.utils.ZipUtils;
import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;

public class WebSocketEventForwarder implements BreakDisplay, HasBoardMode, IUnregister {

	private static final int KEEPALIVE_INTERVAL = 15000;
	final private static Logger logger = (Logger) LoggerFactory.getLogger(WebSocketEventForwarder.class);
	final private static Logger uiEventLogger = (Logger) LoggerFactory.getLogger("UI" + logger.getName());
	private static Map<String, Map<String, WebSocketEventForwarder>> eventForwardersByName = new HashMap<>();
	private static StartupDataZipBytes startupDataZipBytes;

	static {
		WebSocketEventSender.setRefreshDataCallback(WebSocketEventForwarder::clearStartupDataZipBytes);
	}

	synchronized public static WebSocketEventForwarder initEventForwarderByName(String name, FieldOfPlay fieldOfPlay) {
		List<ForwardingDestination> destinations = webSocketDestinations(Config.getCurrent());
		Map<String, WebSocketEventForwarder> existingByUrl = eventForwardersByName.computeIfAbsent(name, ignored -> new HashMap<>());
		Map<String, WebSocketEventForwarder> desiredByUrl = new HashMap<>();

		for (ForwardingDestination destination : destinations) {
			WebSocketEventForwarder forwarder = existingByUrl.get(destination.getBaseUrl());
			if (forwarder == null || !Objects.equals(forwarder.updateKey, destination.getUpdateKey())) {
				if (forwarder != null) {
					forwarder.unregister();
				}
				logger.info("{}creating WebSocket event forwarder for {}", FieldOfPlay.getLoggingName(fieldOfPlay), destination.getBaseUrl());
				forwarder = new WebSocketEventForwarder(name, fieldOfPlay, destination);
			} else {
				logger.info("{}reusing WebSocket event forwarder for {}", FieldOfPlay.getLoggingName(fieldOfPlay), destination.getBaseUrl());
				forwarder.setFop(fieldOfPlay);
			}
			desiredByUrl.put(destination.getBaseUrl(), forwarder);
		}

		for (Map.Entry<String, WebSocketEventForwarder> entry : existingByUrl.entrySet()) {
			if (!desiredByUrl.containsKey(entry.getKey())) {
				logger.info("{}removing WebSocket event forwarder for {}", FieldOfPlay.getLoggingName(fieldOfPlay), entry.getKey());
				entry.getValue().unregister();
			}
		}

		if (desiredByUrl.isEmpty()) {
			eventForwardersByName.remove(name);
			fieldOfPlay.setWebSocketEventForwarder(null);
			logger.info("{}no WebSocket URLs configured, skipping WebSocketEventForwarder creation", FieldOfPlay.getLoggingName(fieldOfPlay));
			return null;
		}

		eventForwardersByName.put(name, desiredByUrl);
		WebSocketEventForwarder firstForwarder = desiredByUrl.values().iterator().next();
		fieldOfPlay.setWebSocketEventForwarder(firstForwarder);
		return firstForwarder;
	}

	private static List<ForwardingDestination> webSocketDestinations(Config config) {
		List<ForwardingDestination> destinations = new ArrayList<>();
		for (ForwardingDestination destination : ForwardingDestination.fromConfig(config)) {
			if (destination.isWebSocket()) {
				destinations.add(destination);
			}
		}
		return destinations;
	}

	synchronized public static WebSocketEventForwarder getEventForwarderByName(String name) {
		Map<String, WebSocketEventForwarder> forwardersByUrl = eventForwardersByName.get(name);
		if (forwardersByUrl == null || forwardersByUrl.isEmpty()) {
			return null;
		}
		return forwardersByUrl.values().iterator().next();
	}

	/**
	 * Reinitialize WebSocket event forwarders for all FOPs.
	 * Call this when WebSocket URL configuration changes to create forwarders
	 * that weren't created at startup (because no URL was configured then),
	 * or to close connections when URLs are removed.
	 */
	synchronized public static void reinitializeForAllFOPs() {
		logger.info("reinitializing WebSocket event forwarders for all FOPs after config change");
		clearStartupDataZipBytes();
		
		for (FieldOfPlay fop : OwlcmsFactory.getFOPs()) {
			WebSocketEventForwarder forwarder = initEventForwarderByName(fop.getName(), fop);
			Map<String, WebSocketEventForwarder> forwardersByUrl = eventForwardersByName.get(fop.getName());
			if (forwarder != null && forwardersByUrl != null) {
				logger.info("{}triggering update on WebSocket event forwarders", FieldOfPlay.getLoggingName(fop));
				for (WebSocketEventForwarder destinationForwarder : forwardersByUrl.values()) {
					destinationForwarder.pushUpdate(null);
				}
			}
		}
	}

	/**
	 * Send the current state of every platform that forwards to a tracker that has just connected. The platforms share
	 * the connection, and a tracker that has restarted knows nothing: without this, each platform stays blank until its
	 * next event. To be sent after the database.
	 */
	private static void sendCurrentStateToTracker(String url) {
		for (WebSocketEventForwarder forwarder : forwardersForUrl(url)) {
			try {
				forwarder.sendCurrentState();
			} catch (Exception e) {
				logger.error("{}could not send the current state to {}: {}", FieldOfPlay.getLoggingName(forwarder.getFop()),
				        url, LoggerUtils.exceptionMessage(e));
			}
		}
	}

	/** A copy, so that nothing is sent while holding the class lock. */
	private static synchronized List<WebSocketEventForwarder> forwardersForUrl(String url) {
		List<WebSocketEventForwarder> forwarders = new ArrayList<>();
		for (Map<String, WebSocketEventForwarder> forwardersByUrl : eventForwardersByName.values()) {
			WebSocketEventForwarder forwarder = forwardersByUrl.get(url);
			if (forwarder != null) {
				forwarders.add(forwarder);
			}
		}
		return forwarders;
	}

	private static synchronized void clearStartupDataZipBytes() {
		startupDataZipBytes = null;
	}

	private static synchronized StartupDataZipBytes getOrCreateStartupDataZipBytes() {
		if (startupDataZipBytes != null) {
			return startupDataZipBytes;
		}

		if (!TranslationsZipHelper.hasTranslationsAvailable()) {
			logger.error("Translations not available for startup send - aborting WebSocket registration");
			return null;
		}

		byte[] translationsZipBytes = TranslationsZipHelper.createTranslationsZipBytes();
		byte[] flagsZipBytes = archiveOf(FlagsZipHelper.hasFlagsAvailable(), FlagsZipHelper::createFlagsZipBytes);
		byte[] picturesZipBytes = archiveOf(PicturesZipHelper.hasPicturesAvailable(), PicturesZipHelper::createPicturesZipBytes);
		byte[] logosZipBytes = archiveOf(LogosZipHelper.hasLogosAvailable(), LogosZipHelper::createLogosZipBytes);
		byte[] gamxZipBytes = archiveOf(GamxZipHelper.hasGamxAvailable(), GamxZipHelper::createGamxZipBytes);

		startupDataZipBytes = new StartupDataZipBytes(translationsZipBytes, flagsZipBytes,
		        picturesZipBytes, logosZipBytes, gamxZipBytes);
		return startupDataZipBytes;
	}

	/**
	 * A tracker that asked for files waits for the answer: when there are none, an empty archive says so.
	 */
	static byte[] archiveOf(boolean available, Supplier<byte[]> archive) {
		return available ? archive.get() : ZipUtils.emptyZip();
	}

	private record StartupDataZipBytes(byte[] translations, byte[] flags, byte[] pictures, byte[] logos, byte[] gamx) {
	}

	private boolean NO_KEEPALIVE = false;
	private String attempt;
	private Integer attemptNumber;
	private String categoryName;
	private ArrayNode cattempts;
	@SuppressWarnings("unused")
	private Boolean debugMode;
	private Boolean decisionLight1 = null;
	private Boolean decisionLight2 = null;
	private Boolean decisionLight3 = null;
	private boolean decisionLightsVisible = false;
	private boolean down = false;
	// private EventBus fopEventBus;
	private FieldOfPlay fop;
	private String fullName;

	private List<Athlete> groupLeaders;
	private String sessionDescription;
	private String sessionName;
	private boolean hidden;
	private JsonNode leaders;
	private List<Map<String, Object>> leadersSessionData;
	private String liftsDone;
	private EventBus postBus;
	private ArrayNode sattempts;
	private Integer startNumber;
	private String teamName;
	private Integer timeAllowed;
	private ObjectNode translationMap;
	private long translatorResetTimeStamp;
	private Integer weight;
	private boolean wideTeamNames;
	private JsonNode records;
	private Boolean teamFlags;
	private String boardMode;
	private String sessionInfo;
	private Map<String, String> lastTimerMap;
	private Map<String, Object> lastDecisionMap;
	private Map<String, Object> lastUpdate;
	/** decision information for the tracker: the attempt board state machine and the jury decision payload */
	private final ForwarderDecisionState decisionState = new ForwarderDecisionState();
	Thread keepaliveThread;
	private boolean showLiftRanks;
	private boolean showSinclair;
	private boolean showMedalScore;
	private String medalScoringName;
	private String bestScoringName;
	private boolean showSinclairRank;
	private boolean showTotalRank;
	private CeremonyType ceremonyType;
	private BreakType breakType;
	private FOPState fopState;
	private Group ceremonySession;
	private Category ceremonyCategory;
	private AgeGroup ceremonyAgeGroup;
	private Championship ceremonyChampionship;
	private String ceremonyEventType;
	private String forwardedFopName;
	private String liftType;
	private String liftTypeKey;
	private String baseUrl;
	private String updateKey;
	private Integer debouncingHash;
	private Long debouncingMillis;

	/**
	 * Check if this forwarder has any active WebSocket URLs to send to.
	 * Event handlers should call this first and return immediately if false.
	 * 
	 * @return true if there are ws:// or wss:// URLs configured, false otherwise
	 */
	public boolean isActive() {
		return this.baseUrl != null;
	}

	private WebSocketEventForwarder(String name, FieldOfPlay emittingFop, ForwardingDestination destination) {
		this.baseUrl = destination.getBaseUrl();
		this.updateKey = destination.getUpdateKey();
		this.setForwardedFopName(name);
		this.setFop(emittingFop);

		this.translatorResetTimeStamp = 0L;
		logger.info("{}WebSocket forwarding enabled for {}", FieldOfPlay.getLoggingName(getFop()), this.baseUrl);
		if (emittingFop.getState() != null) {
			pushUpdate(null);
		}

		this.NO_KEEPALIVE = true;
	}

	/**
	 * @see app.owlcms.uievents.BreakDisplay#doBreak(app.owlcms.uievents.UIEvent)
	 */
	@Override
	public void doBreak(UIEvent e) {
		if (!isBreak()) {
			return;
		}
		BreakType breakType = this.fop.getBreakType();

		Group group = this.fop.getGroup();
		if (breakType == null) {
			breakType = BreakType.BEFORE_INTRODUCTION;
		}
		switch (breakType) {
			case GROUP_DONE:
				setFullName(groupResults(group));
				break;
			default:
				setFullName((group != null ? (Translator.translate("Group_number", group.getName()) + " &ndash; ") : "")
				        + inferMessage(this.fop.getBreakType(), this.fop.getCeremonyType(), true));
				break;
		}
		setTeamName("");
		setAttempt("");
		setHidden(false);
	}

	@Override
	public void doCeremony(UIEvent.CeremonyStarted e) {
		if (!isBreak()) {
			return;
		}
		BreakType breakType = this.fop.getBreakType();
		Group group = this.fop.getGroup();
		if (breakType == null) {
			breakType = BreakType.BEFORE_INTRODUCTION;
		}
		switch (breakType) {
			case GROUP_DONE:
				setFullName(groupResults(group));
				break;
			default:
				setFullName((group != null ? (Translator.translate("Group_number", group.getName()) + " &ndash; ") : "")
				        + inferMessage(this.fop.getBreakType(), this.fop.getCeremonyType(), true));
				break;
		}
		setTeamName("");
		setAttempt("");
		setHidden(false);
		setCeremonyEventType("ceremonyStarted");
		setCeremonyType(this.ceremonyType);
		setCeremonySession(e.getCeremonySession() != null ? e.getCeremonySession() : null);
		setCeremonyCategory(e.getCeremonyCategory() != null ? e.getCeremonyCategory() : null);
		setCeremonyAgeGroup(e.getAgeGroup() != null ? e.getAgeGroup() : null);
		setCeremonyChampionship(e.getChampionship() != null ? e.getChampionship() : null);
	}

	public String getBoardMode() {
		return this.boardMode;
	}

	public BreakType getBreakType() {
		return this.breakType;
	}

	public CeremonyType getCeremonyType() {
		return this.ceremonyType;
	}

	public Boolean getDecisionLight1() {
		return this.decisionLight1;
	}

	public Boolean getDecisionLight2() {
		return this.decisionLight2;
	}

	public Boolean getDecisionLight3() {
		return this.decisionLight3;
	}

	public FOPState getFopState() {
		return this.fopState;
	}

	public String getSessionDescription() {
		return this.sessionDescription;
	}

	public String getSessionInfo() {
		return this.sessionInfo;
	}

	public String getSessionName() {
		return this.sessionName;
	}

	public String getLiftsDone() {
		return this.liftsDone;
	}

	public JsonNode getRecords() {
		return this.records;
	}

	public Boolean getTeamFlags() {
		return this.teamFlags;
	}

	public Integer getTimeAllowed() {
		return this.timeAllowed;
	}

	public ObjectNode getTranslationMap() {
		return this.translationMap;
	}

	/**
	 * Change the messages because we are not showing live timers
	 *
	 * @see app.owlcms.uievents.BreakDisplay#inferMessage(app.owlcms.uievents.BreakType)
	 */
	@Override
	// public String inferMessage(BreakType breakType, CeremonyType ceremonyType, boolean publicDisplay) {
	// if (breakType == null) {
	// return Translator.translate("PublicMsg.CompetitionPaused");
	// }
	// if (ceremonyType != null) {
	// switch (ceremonyType) {
	// case INTRODUCTION:
	// return Translator.translate("BreakMgmt.IntroductionOfAthletes");
	// case MEDALS:
	// return Translator.translate("PublicMsg.Medals");
	// case OFFICIALS_INTRODUCTION:
	// return Translator.translate("BreakMgmt.IntroductionOfOfficials");
	// }
	// }
	// switch (breakType) {
	// case FIRST_CJ:
	// return Translator.translate("BreakType.FIRST_CJ");
	// case FIRST_SNATCH:
	// return Translator.translate("BreakType.FIRST_SNATCH");
	// case BEFORE_INTRODUCTION:
	// return Translator.translate("BreakType.BEFORE_INTRODUCTION");
	// case TECHNICAL:
	// return Translator.translate("PublicMsg.CompetitionPaused");
	// case JURY:
	// return Translator.translate("PublicMsg.JuryDeliberation");
	// case GROUP_DONE:
	// return Translator.translate("PublicMsg.GroupDone");
	// case MARSHAL:
	// return Translator.translate("PublicMsg.CompetitionPaused");
	// default:
	// break;
	// }
	// // can't happen
	// return "";
	// }

	public String inferMessage(BreakType breakType, CeremonyType ceremonyType, boolean publicDisplay) {
		if (breakType == null && ceremonyType == null) {
			return Translator.translate("PublicMsg.CompetitionPaused");
		}
		if (ceremonyType != null) {
			switch (ceremonyType) {
				case INTRODUCTION:
					return Translator.translate("BreakMgmt.IntroductionOfAthletes");
				case MEDALS:
					return Translator.translate("PublicMsg.Medals");
				case OFFICIALS_INTRODUCTION:
					return Translator.translate("BreakMgmt.IntroductionOfOfficials");
			}
		}
		if (ceremonyType != null && ceremonyType == CeremonyType.INTRODUCTION) {
			// we display the introduction title even in the warmup room because it
			// is the introduction of the group that is warming up.
			return Translator.translate("BreakMgmt.IntroductionOfAthletes");
		}
		if (breakType == null) {
			return "";
		}
		switch (breakType) {
			case FIRST_CJ:
				return Translator.translate("BreakType.FIRST_CJ");
			case FIRST_SNATCH:
				return Translator.translate("BreakType.FIRST_SNATCH");
			case BEFORE_INTRODUCTION:
				return Translator.translate("BreakType.BEFORE_INTRODUCTION");
			case TECHNICAL:
				return Translator.translate("PublicMsg.CompetitionPaused");
			case JURY:
			case CHALLENGE:
				return Translator.translate(ReviewLabels.key(breakType, this.fop));
			case GROUP_DONE:
				return Translator.translate("PublicMsg.GroupDone");
			case MARSHAL:
				return Translator.translate("PublicMsg.CompetitionPaused");
			default:
				break;
		}
		// can't happen
		return "";
	}

	public boolean isDecisionLightsVisible() {
		return this.decisionLightsVisible;
	}

	public boolean isDown() {
		return this.down;
	}

	public boolean isShowLiftRanks() {
		return this.showLiftRanks;
	}

	public boolean isShowSinclair() {
		return this.showSinclair;
	}

	public boolean isShowSinclairRank() {
		return this.showSinclairRank;
	}

	public boolean isShowTotalRank() {
		return this.showTotalRank;
	}

	public void setBoardMode(String boardMode) {
		this.boardMode = boardMode;
	}

	public void setDecisionLight1(Boolean decisionLight1) {
		this.decisionLight1 = decisionLight1;
	}

	public void setDecisionLight2(Boolean decisionLight2) {
		this.decisionLight2 = decisionLight2;
	}

	public void setDecisionLight3(Boolean decisionLight3) {
		this.decisionLight3 = decisionLight3;
	}

	public void setDecisionLightsVisible(boolean decisionLightsVisible) {
		this.decisionLightsVisible = decisionLightsVisible;
	}

	public void setDown(boolean down) {
		this.down = down;
	}

	/**
	 * @param a
	 * @param ja
	 */
	public void setTeamFlag(Athlete a, ObjectNode ja) {
		String team = a.getTeam();
		String prop = null;
		if (this.teamFlags == null) {
			this.teamFlags = URLUtils.checkFlags();
		}

		if (this.teamFlags && !team.isBlank()) {
			prop = Team.getImgTag(team, "");
		}
		ja.put("teamLength", team.isBlank() ? "" : (team.length() + 2) + "ch");
		ja.put("flagURL", prop != null ? prop : "");
		ja.put("flagClass", "flags");
	}

	public void setTeamFlags(Boolean teamFlags) {
		this.teamFlags = teamFlags;
	}

	/** Plates, collars or bars changed on the technical controller page: the update carries the new equipment. */
	@Subscribe
	public void slaveBarbellOrPlatesChanged(UIEvent.BarbellOrPlatesChanged e) {
		if (!isActive()) return;
		uiLog(e);
		pushUpdate(e);
	}

	@Subscribe
	public void slaveBreakDone(UIEvent.BreakDone e) {
		if (!isActive()) return;
		uiLog(e);
		Athlete a = e.getAthlete();
		setHidden(false);
		// doBreak(e);
		doUpdate(a, e);
		pushUpdate(e);
	}

	@Subscribe
	public void slaveBreakPause(UIEvent.BreakPaused e) {
		if (!isActive()) return;
		uiLog(e);
		pushTimer(e);
	}

	@Subscribe
	public void slaveBreakSet(UIEvent.BreakSetTime e) {
		if (!isActive()) return;
		uiLog(e);
		pushTimer(e);
	}

	@Subscribe
	public void slaveBreakStart(UIEvent.BreakStarted e) {
		this.decisionState.onBreakStarted(e);
		if (!isActive()) return;
		uiLog(e);
		setHidden(false);
		doBreak(e);
		// The update must use this countdown's anchor, not the preceding timer message.
		pushTimer(e);
		pushUpdate(e);
	}

	@Subscribe
	public void slaveCeremonyDone(UIEvent.CeremonyDone e) {
		if (!isActive()) return;
		uiLog(e);
		setHidden(false);
		doCeremony(e);
		doBreak(e);
		pushUpdate(e);
	}

	@Subscribe
	public void slaveCeremonyStarted(UIEvent.CeremonyStarted e) {
		if (!isActive()) return;
		uiLog(e);
		setHidden(false);
		doCeremony(e);
		pushUpdate(e);
	}

	@Subscribe
	public void slaveDecision(UIEvent.Decision e) {
		this.decisionState.onDecision(e);
		if (!isActive()) return;
		uiLog(e);
		setDecisionLight1(e.ref1);
		setDecisionLight2(e.ref2);
		setDecisionLight3(e.ref3);
		setDecisionLightsVisible(true);
		setDown(false);
		pushDecision(DecisionEventType.FULL_DECISION, e);
	}

	@Subscribe
	public void slaveInitialDecision(InitialDecision e) {
		this.decisionState.onInitialDecision(e);
		if (!isActive()) return;
		uiLog(e);
		setDecisionLight1(e.ref1);
		setDecisionLight2(e.ref2);
		setDecisionLight3(e.ref3);
		setDecisionLightsVisible(false);
		setDown(false);
		pushDecision(DecisionEventType.INITIAL_DECISION, e);
	}

	@Subscribe
	public void slaveDecisionReset(UIEvent.DecisionReset e) {
		this.decisionState.onDecisionReset(e);
		if (!isActive()) return;
		uiLog(e);
		setDecisionLight1(null);
		setDecisionLight2(null);
		setDecisionLight3(null);
		setDecisionLightsVisible(false);
		setDown(false);
		pushDecision(DecisionEventType.RESET, e);
	}

	@Subscribe
	public void slaveDownSignal(UIEvent.DownSignal e) {
		this.decisionState.onDownSignal(e);
		if (!isActive()) return;
		uiLog(e);
		setDecisionLightsVisible(false);
		setDown(true);
		pushDecision(DecisionEventType.DOWN_SIGNAL, e);
	}

	@Subscribe
	public void slaveGlobalRankingUpdated(UIEvent.GlobalRankingUpdated e) {
		if (!isActive()) return;
		uiLog(e);
		computeCurrentGroup(getFop().getGroup());
		pushUpdate(e);
	}

	@Subscribe
	public void slaveGroupDone(UIEvent.GroupDone e) {
		if (!isActive()) return;
		uiLog(e);
		Group g = e.getGroup();
		if (isDown()) {
			// wait until next event.
			return;
		} else if (isDecisionLightsVisible()) {
			computeCurrentGroup(g);
			// wait until next event.
			return;
		} else {
			computeCurrentGroup(g);
		}
		if (g == null) {
			setHidden(true);
		} else {
			setHidden(false);
			// done is a special kind of break.
			// the done event can be triggered when the decision is being given
		// we need to wait until after the decision is shown and reset.
		doBreak(e, g);
	}
	
	// Database is now embedded in the update message for both HTTP and WebSocket
}	@Subscribe
	public void slaveOrderUpdated(UIEvent.LiftingOrderUpdated e) {
		if (!isActive()) return;
		uiLog(e);
		Athlete a = e.getAthlete();
		computeCurrentGroup(e.getAthlete() != null ? e.getAthlete().getGroup() : null);
		doUpdate(a, e);
		pushUpdate(e);
	}

	@Subscribe
	public void slaveSetTime(UIEvent.SetTime e) {
		if (!isActive()) return;
		uiLog(e);
		setHidden(false);
		pushTimer(e);
	}

	@Subscribe
	public void slaveStartLifting(UIEvent.StartLifting e) {
		this.decisionState.onStartLifting();
		if (!isActive()) return;
		uiLog(e);
		setHidden(false);
		pushUpdate(e);
	}

	@Subscribe
	public void slaveStartTime(UIEvent.StartTime e) {
		this.decisionState.onStartTime(e);
		if (!isActive()) return;
		uiLog(e);
		setHidden(false);
		pushTimer(e);
	}

	@Subscribe
	public void slaveStopTime(UIEvent.StopTime e) {
		this.decisionState.onStopTime(e);
		if (!isActive()) return;
		uiLog(e);
		setHidden(false);
		pushTimer(e);
	}

	@Subscribe
	public void slaveSwitchGroup(UIEvent.SwitchGroup e) {
		this.decisionState.resync();
		if (!isActive()) return;
		logger.debug("slaveSwitchGroup: switching to group {} state {} {}",
		        e.getGroup() != null ? e.getGroup().getName() : "null",
		        e.getState(),
		        LoggerUtils.whereFrom());
		computeCurrentGroup(e.getGroup());
		if (e.getState() == null) {
			setHidden(true);
			pushUpdate(e);
			return;
		}
		switch (e.getState()) {
			case INACTIVE:
				setHidden(true);
				break;
			case BREAK:
				if (e.getAthlete() == null) {
					setHidden(true);
				} else {
					doUpdate(e.getAthlete(), e);
					doBreak(e);
				}
				break;
			default:
			setHidden(false);
			doUpdate(e.getAthlete(), e);
	}
	pushUpdate(e);
	
	// Database is now embedded in the update message for both HTTP and WebSocket
}	@Override
	public void unregister() {
		logger.info("{}unregistering WebSocket event forwarder for {}", FieldOfPlay.getLoggingName(getFop()), baseUrl);
		if (baseUrl != null) {
			WebSocketEventSender.closeSender(baseUrl);
		}
		setFop(null);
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
		translations.put("ScoringTitle", Translator.translate("Score"));
		setTranslationMap(translations);
	}

	void setAttempt(String formattedAttempt) {
		this.attempt = formattedAttempt;
	}

	void setAttemptNumber(Integer attemptNumber) {
		this.attemptNumber = attemptNumber;
	}

	void setFullName(String fullName) {
		this.fullName = fullName;
	}

	void setSessionDescription(String description) {
		this.sessionDescription = description;
	}

	void setSessionName(String name) {
		this.sessionName = name;
	}

	void setHidden(boolean b) {
		this.hidden = b;
	}

	void setLiftsDone(String formattedDone) {
		this.liftsDone = formattedDone;
	}

	void setLiftType(String liftType) {
		this.liftType = liftType;
	}

	void setLiftTypeKey(String liftTypeKey) {
		this.liftTypeKey = liftTypeKey;
	}

	void setStartNumber(Integer integer) {
		this.startNumber = integer;
	}

	void setTeamName(String teamName) {
		this.teamName = teamName;
	}

	void setWeight(Integer weight) {
		this.weight = weight;
	}

	@Subscribe
	void slaveJuryNotification(UIEvent.JuryNotification e) {
		// logger.debug("slaveJuryNotification {} new record = {} waitForAnnouncer = {} trace\n{}",
		// e.getDeliberationEventType(),
		// e.getNewRecord(),
		// e.isWaitForAnnouncer(),
		// e.getTrace());
		this.decisionState.onJuryNotification(e);
		uiLog(e);
		pushDecision(e);
		pushJuryCorrection(e);
	}

	/**
	 * A jury decision can change the attempt, the next requested weight, the ranks and the lifting order. Send them with
	 * the decision: the next update comes only when lifting resumes, and the tracker would show the old result until then.
	 */
	private void pushJuryCorrection(JuryNotification e) {
		JuryDeliberationEventType type = e.getDeliberationEventType();
		if (e.isWaitForAnnouncer()
		        || (type != JuryDeliberationEventType.GOOD_LIFT && type != JuryDeliberationEventType.BAD_LIFT)) {
			return;
		}
		computeCurrentGroup(getFop().getGroup());
		Athlete current = getFop().getCurAthlete();
		if (current != null && current.getAttemptsDone() < 6) {
			// otherwise the session is done, which has its own event
			doUpdate(current, e);
		}
		pushUpdate(e);
	}

	/** A juror voted on the lift (review votes are reported by PanelVoteUpdate). */
	@Subscribe
	public void slaveJuryUpdate(UIEvent.JuryUpdate e) {
		this.decisionState.onJuryUpdate(e);
		pushJuryDisplay("JURY_UPDATE", e);
	}

	/** The Jury Chair called for votes (all officials). */
	@Subscribe
	public void slavePanelVoteCalled(UIEvent.PanelVoteCalled e) {
		this.decisionState.onPanelVoteCalled(e);
		if (e.getRef() == 0) {
			pushJuryDisplay("PANEL_VOTE_CALLED", e);
		}
	}

	/** A review vote arrived, the last vote revealed all, or the vote was closed or abandoned. */
	@Subscribe
	public void slavePanelVoteUpdate(UIEvent.PanelVoteUpdate e) {
		this.decisionState.onPanelVoteUpdate(e);
		pushJuryDisplay("PANEL_VOTE", e);
	}

	/** Cancel vote result, a decision entered by the Jury Chair, or Resume. */
	@Subscribe
	public void slaveJuryDisplayReset(UIEvent.JuryDisplayReset e) {
		this.decisionState.onJuryDisplayReset(e);
		pushJuryDisplay("JURY_DISPLAY_RESET", e);
	}

	/** Kept in step with the attempt board state machine; no message. */
	@Subscribe
	public void slaveReviewDisplayDone(UIEvent.ReviewDisplayDone e) {
		this.decisionState.onReviewDisplayDone(e);
	}

	/** Kept in step with the attempt board state machine; no message (live referee input is not forwarded). */
	@Subscribe
	public void slaveRefereeUpdate(UIEvent.RefereeUpdate e) {
		this.decisionState.onRefereeUpdate(e);
	}

	/** Kept in step with the attempt board state machine; no message. */
	@Subscribe
	public void slaveResetOnNewClock(UIEvent.ResetOnNewClock e) {
		this.decisionState.onResetOnNewClock(e);
	}

	private void computeCurrentGroup(Group g) {
		// Group group = getFop().getGroup();
		List<Athlete> displayOrder = getFop().getDisplayOrder();
		// int liftsDone = AthleteSorter.countLiftsDone(displayOrder);

		// setSessionName(group != null ? group.getName() : "");
		// setSessionInfo(computeSecondLine(getFop().getCurAthlete(), group != null ? group.getName() : null));
		// setLiftsDone(Translator.translate("Scoreboard.AttemptsDone", liftsDone));

		if (displayOrder != null && displayOrder.size() > 0) {
			List<Athlete> liftingOrder = getFop().getLiftingOrder();
			if (liftingOrder != null && liftingOrder.size() > 0) {
				Athlete currentAthlete = liftingOrder.get(0);
				updateSessionInfo(computeLiftType(currentAthlete));
				setLiftTypeKey(computeLiftTypeKey(currentAthlete));
				setLiftType(computeLiftType(currentAthlete));

			}
		} else {
			updateSessionInfo(null);

		}

		// String sinclair = Competition.getCurrent().isScoreMedalChampionship() ? "sinclair" : "nosinclair";
		// String ranks = Competition.getCurrent().isSnatchCJTotalMedals() ? "ranks" : "noranks";
		// setNoLiftRanks(sinclair + " " + ranks);

		// getElement().setProperty("showTotal", true);
		// getElement().setProperty("showBest", true);
		var scoreboardChampionships = this.fop != null ? this.fop.getScoreboardChampionships() : Collections.singleton(Championship.of(null));
		boolean hasScoreMedals = Championship.anyScoreMedalChampionship(scoreboardChampionships);
		boolean hasTotalMedals = scoreboardChampionships.stream()
		        .anyMatch(c -> c != null && !c.isScoreMedalChampionship());
		// Total/lift ranks are withdrawn only when every shown registration category medals by score.
		boolean scoreOnly = hasScoreMedals && !hasTotalMedals;
		setShowTotalRank(!scoreOnly);

		Config displayConfig = Config.getCurrent();
		var columns = ScoreboardRankData.columns(scoreboardChampionships,
		        FeatureSwitch.DISPLAY_BEST_SCORE.isEffective(displayConfig),
		        FeatureSwitch.DISPLAY_BEST_SCORE_RANK.isEffective(displayConfig),
		        FeatureSwitch.NO_BEST_SCORE_RANK.isEffective(displayConfig)
		                || FeatureSwitch.NO_SINCLAIR_RANK.isEffective(displayConfig));
		setShowLiftRanks(columns.liftRanks());
		this.showMedalScore = columns.medalScore();
		setShowSinclair(columns.bestScore());
		setShowSinclairRank(columns.bestRank());
		this.medalScoringName = ScoreboardRankData.title(columns.medalSystems(), displayConfig.getDefaultLocale());
		this.bestScoringName = ScoreboardRankData.title(columns.bestSystems(), displayConfig.getDefaultLocale());

		computeLeaders();
		JsonNode recordsJson = this.fop.getRecordsJson();
		// logger.debug("setting records {}",recordsJson.toJson());
		setRecords(recordsJson);
	}



	private void computeLeaders() {
		// logger.debug("|||| computeLeaders {} {} {} {} {} {}", System.identityHashCode(this), fop.getName(),
		// System.identityHashCode(fop), fop.getGroup(), fop.getCurAthlete(), LoggerUtils.stackTrace());
		Athlete curAthlete = this.fop.getCurAthlete();
		if (curAthlete != null && curAthlete.getGender() != null) {
			setCategoryName(curAthlete.getCategory().getDisplayName());
			this.groupLeaders = this.fop.getLeaders();
			if (this.groupLeaders == null || this.groupLeaders.isEmpty()) {
				setLeadersV2(null);
				return;
			}
			int size = this.groupLeaders.size();
			if (size > 16) {
				setLeadersV2(null);
			} else if (this.groupLeaders.size() > 0) {
				setLeadersV2(AthleteExporter.exportLeaderEntries(this.groupLeaders));
			} else {
				// no one has totaled, so we show the snatch leaders
				if (!this.fop.isCjStarted()) {
					if (this.groupLeaders.size() > 0) {
						setLeadersV2(AthleteExporter.exportLeaderEntries(this.groupLeaders));
					} else {
						// nothing to show
						setLeadersV2(null);
					}
				} else {
					// nothing to show
					setLeadersV2(null);
				}
			}
		}

	}

	private String computeLiftType(Athlete a) {
		String liftTypeKey = computeLiftTypeKey(a);
		return liftTypeKey == null ? null : Translator.translate(liftTypeKey);
	}

	private String computeLiftTypeKey(Athlete a) {
		if (a == null || a.getAttemptsDone() > 6) {
			return null;
		}
		return a.getAttemptsDone() >= 3 ? "Clean_and_Jerk" : "Snatch";
	}

	private String computeSecondLine(Athlete a, String groupName) {
		if (a == null) {
			return ("");
		}
		return Translator.translate("Scoreboard.GroupLiftType", groupName,
		        (a.getAttemptsDone() >= 3 ? Translator.translate("Clean_and_Jerk")
		                : Translator.translate("Snatch")));
	}

	private synchronized Map<String, Object> createDecision(UIEvent event, DecisionEventType det) {
		updateState();
		Map<String, Object> sb = new LinkedHashMap<>();
		mapPut(sb, "decisionEventType", det == DecisionEventType.INITIAL_DECISION ? "initialDecision" : det.toString());
		mapPut(sb, "updateKey", updateKey);
		mapPut(sb, "mode", getBoardMode());

		// competition state
		mapPut(sb, "competitionName", Competition.getCurrent().getCompetitionName());
		mapPut(sb, "fop", getFop().getName());
		setMapFopStateObject(sb);
		mapPut(sb, "break", String.valueOf(isBreak())); // current athlete & attempt
		mapPut(sb, "fullName", this.fullName);
		mapPut(sb, "attemptNumber", this.attemptNumber != null ? this.attemptNumber.toString() : null); // 1..3
		mapPut(sb, "liftTypeKey", this.liftTypeKey);
		mapPut(sb, "d1", getDecisionLight1() != null ? getDecisionLight1().toString() : null);
		mapPut(sb, "d2", getDecisionLight2() != null ? getDecisionLight2().toString() : null);
		mapPut(sb, "d3", getDecisionLight3() != null ? getDecisionLight3().toString() : null);
		if (event instanceof UIEvent.InitialDecision) {
			UIEvent.InitialDecision de = (UIEvent.InitialDecision) event;
			mapPut(sb, "decision", de.decision != null ? de.decision.toString() : null);
			mapPut(sb, "singleReferee", Boolean.toString(de.isSingleLight())); // backward compat
			mapPut(sb, "singleLight", Boolean.toString(de.isSingleLight()));
			if (de.getTimingPolicy() != null) {
				mapPut(sb, "timingPolicy", de.getTimingPolicy().name());
			}
			if (de.getInputKind() != null) {
				mapPut(sb, "inputKind", de.getInputKind().name());
			}
		} else if (event instanceof UIEvent.Decision) {
			UIEvent.Decision decisionEvent = (UIEvent.Decision) event;
			mapPut(sb, "decision", decisionEvent.decision != null ? decisionEvent.decision.toString() : null);
			mapPut(sb, "singleReferee", Boolean.toString(decisionEvent.isSingleLight())); // backward compat
			mapPut(sb, "singleLight", Boolean.toString(decisionEvent.isSingleLight()));
			if (decisionEvent.getTimingPolicy() != null) {
				mapPut(sb, "timingPolicy", decisionEvent.getTimingPolicy().name());
			}
			if (decisionEvent.getInputKind() != null) {
				mapPut(sb, "inputKind", decisionEvent.getInputKind().name());
			}
		}
		mapPut(sb, "decisionsVisible", Boolean.toString(isDecisionLightsVisible()));
		mapPut(sb, "down", Boolean.toString(isDown()));

		populateRecordInfo(sb);
		sb.put("decisionState", this.decisionState.toMap());
		// dumpMap("createDecision", event.getTrace(), sb);
		return sb;
	}

	private synchronized Map<String, Object> createJuryEvent(UIEvent.JuryNotification e) {
		updateState();
		Map<String, Object> sb = new LinkedHashMap<>();

		mapPut(sb, "updateKey", updateKey);
		mapPut(sb, "mode", getBoardMode());

		// competition state
		mapPut(sb, "fop", getFop().getName());
		setMapFopStateObject(sb);
		mapPut(sb, "break", String.valueOf(isBreak()));

		// deliberation on a lift
		JuryDeliberationEventType det = e.getDeliberationEventType();
		if (det == JuryDeliberationEventType.BAD_LIFT
		        || det == JuryDeliberationEventType.GOOD_LIFT) {
			mapPut(sb, "decisionEventType", "JURY_DECISION");
			mapPut(sb, "juryDecision", det.name());
			mapPut(sb, "juryReversal", e.getReversal().toString());
			if (e.getReasonCode() != null) {
				mapPut(sb, "juryReasonCode", e.getReasonCode().toString());
			}
			mapPut(sb, "athleteFull", e.getAthlete().getDisplayFullName());
			mapPut(sb, "athleteAbbreviated", e.getAthlete().getDisplayAbbreviatedName());
			mapPut(sb, "waitForAnnouncer", Boolean.toString(e.isWaitForAnnouncer()));
			mapPut(sb, "recordKind", getFop().getLastChallengedRecords().isEmpty() ? "none" : (e.getNewRecord() ? "new" : "denied"));
			if (e.getActualLift() != null) {
				mapPut(sb, "actualLift", Integer.toString(e.getActualLift()));
			}
		} else if (det == JuryDeliberationEventType.START_DELIBERATION
		        || det == JuryDeliberationEventType.END_DELIBERATION
		        || det == JuryDeliberationEventType.CHALLENGE
		        || det == JuryDeliberationEventType.END_CHALLENGE) {
			mapPut(sb, "decisionEventType", det.name());
		}

		sb.put("decisionState", this.decisionState.toMap());
		Map<String, Object> adjudication = ForwarderDecisionState.adjudicationDecision(e, getFop());
		if (adjudication != null) {
			sb.put("adjudicationDecision", adjudication);
		}
		// dumpMap("*** createJuryDecision", e.getTrace(), sb);
		return sb;
	}

	private void populateRecordInfo(Map<String, Object> sb) {
		if (this.records != null) {
			if (!PersonalRecords.ordinaryOnly(this.fop.getNewRecords()).isEmpty()) {
				mapPut(sb, "recordKind", "new");
				mapPut(sb, "recordMessage", Translator.translate("Scoreboard.NewRecord"));
				sb.put("recordList", ForwarderPayloadBuilder.recordList(this.fop.getNewRecords()));
			} else if (!PersonalRecords.ordinaryOnly(this.fop.getChallengedRecords()).isEmpty()) {
				mapPut(sb, "recordKind", "attempt");
				mapPut(sb, "recordMessage",
				        Translator.translate("Scoreboard.RecordAttempt"));
				sb.put("recordList", ForwarderPayloadBuilder.recordList(this.fop.getChallengedRecords()));
			} else {
				mapPut(sb, "recordKind", "none");
				sb.put("recordList", List.of());
			}
			Object convertedRecords = convertJsonValue(this.records);
			if (convertedRecords != null) {
				sb.put("records", convertedRecords);
			} else {
				mapPut(sb, "records", null);
			}
		} else {
			mapPut(sb, "records", null);
		}
	}

	private synchronized Map<String, String> createTimer(UIEvent e) {
		updateState();
		Map<String, String> sb = new LinkedHashMap<>();
		mapPut(sb, "updateKey", updateKey);
		mapPut(sb, "fopName", getFop().getName());
		setMapFopState(sb);
		mapPut(sb, "mode", getBoardMode());

		// current athlete info
		mapPut(sb, "fullName", this.fullName);
		mapPut(sb, "attemptNumber", this.attemptNumber != null ? this.attemptNumber.toString() : null); // 1..3
		mapPut(sb, "liftTypeKey", this.liftTypeKey);
		mapPut(sb, "serverLocalTime", LocalTime.now().toString());

		Integer breakMillisRemaining = null;
		Integer athleteMillisRemaining = null;
		Integer athleteTimeAllowed = null;
		Integer athleteInitialWarningMillis = null;
		Integer athleteFinalWarningMillis = null;
		Long breakStartTimeMillis = null;
		Long athleteStartTimeMillis = null;
		Boolean indefiniteBreak = null;
		String timerEventType = e.getClass().getSimpleName();

		String breakTimerEventType = "";
		String athleteTimerEventType = "";
		if (e instanceof SetTime) {
			SetTime st = (SetTime) e;
			// relative time to be displayed. start time will send the absolute value
			athleteTimerEventType = timerEventType;
			athleteStartTimeMillis = null;
			athleteMillisRemaining = st.getTimeRemaining();
			athleteTimeAllowed = resolveAthleteTimeAllowed(athleteMillisRemaining);
		} else if (e instanceof StartTime) {
			athleteTimerEventType = timerEventType;
			StartTime st = (StartTime) e;
			athleteStartTimeMillis = System.currentTimeMillis();
			athleteMillisRemaining = st.getTimeRemaining();
			athleteTimeAllowed = resolveAthleteTimeAllowed(athleteMillisRemaining);
		} else if (e instanceof StopTime) {
			athleteTimerEventType = timerEventType;
			StopTime st = (StopTime) e;
			athleteStartTimeMillis = System.currentTimeMillis();
			athleteMillisRemaining = st.getTimeRemaining();
			athleteTimeAllowed = resolveAthleteTimeAllowed(athleteMillisRemaining);
		} else if (e instanceof BreakSetTime) {
			breakTimerEventType = timerEventType;
			BreakSetTime bst = (BreakSetTime) e;
			indefiniteBreak = bst.isIndefinite();
			if (bst.getEnd() != null) {
				breakMillisRemaining = (int) LocalDateTime.now().until(bst.getEnd(), ChronoUnit.MILLIS);
			} else {
				breakMillisRemaining = bst.isIndefinite() ? null : bst.getTimeRemaining();
			}
		} else if (e instanceof BreakStarted) {
			breakTimerEventType = timerEventType;
			BreakStarted bst = (BreakStarted) e;
			breakStartTimeMillis = System.currentTimeMillis();
			breakMillisRemaining = bst.isIndefinite() ? null : bst.getTimeRemaining();
			indefiniteBreak = bst.isIndefinite();
		} else if (e instanceof BreakPaused) {
			breakTimerEventType = timerEventType;
			BreakPaused bst = (BreakPaused) e;
			breakMillisRemaining = bst.isIndefinite() ? null : bst.getTimeRemaining();
			indefiniteBreak = bst.isIndefinite();
		} else if (e instanceof BreakDone) {
			breakMillisRemaining = -1;
		}

		if (e instanceof StartTime || e instanceof SetTime || e instanceof StopTime) {
			athleteInitialWarningMillis = resolveAthleteInitialWarningMillis(athleteTimeAllowed);
			athleteFinalWarningMillis = resolveAthleteFinalWarningMillis(athleteTimeAllowed);
			mapPut(sb, "athleteTimerEventType", athleteTimerEventType);
			athleteMillisRemaining = athleteMillisRemaining != null ? athleteMillisRemaining : 0;
			mapPut(sb, "timeAllowed", athleteTimeAllowed != null ? athleteTimeAllowed.toString() : null);
			mapPut(sb, "athleteStartTimeMillis",
			        athleteStartTimeMillis != null ? Long.toString(athleteStartTimeMillis) : null);
			mapPut(sb, "athleteMillisRemaining",
			        athleteMillisRemaining != null ? athleteMillisRemaining.toString() : null);
			mapPut(sb, "athleteInitialWarningMillis",
			        athleteInitialWarningMillis != null ? athleteInitialWarningMillis.toString() : null);
			mapPut(sb, "athleteFinalWarningMillis",
			        athleteFinalWarningMillis != null ? athleteFinalWarningMillis.toString() : null);
		} else {
			mapPut(sb, "breakTimerEventType", breakTimerEventType);
			mapPut(sb, "break", String.valueOf(isBreak()));
			mapPut(sb, "breakType",
			        ((getFopState() == FOPState.BREAK) && (getFop().getBreakType() != null))
			                ? getFop().getBreakType().toString()
			                : null);
			mapPut(sb, "ceremonyType",
			        getCeremonyType() != null ? getCeremonyType().name() : null);
			if (e instanceof BreakStarted || e instanceof BreakSetTime) {
				mapPut(sb, "indefiniteBreak", indefiniteBreak != null ? Boolean.toString(indefiniteBreak) : null);
			}
			if (e instanceof BreakStarted || e instanceof BreakSetTime || e instanceof BreakPaused) {
				breakMillisRemaining = breakMillisRemaining != null ? breakMillisRemaining : 0;
				mapPut(sb, "breakMillisRemaining", breakMillisRemaining.toString());
			}
			if (e instanceof BreakStarted) {
				breakStartTimeMillis = breakStartTimeMillis != null ? breakStartTimeMillis : System.currentTimeMillis();
				mapPut(sb, "breakStartTimeMillis", Long.toString(breakStartTimeMillis));
				// logger.debug("breaktimer {} {} {} end {} indefinite {}", sb.get("timerEventType"), sb.get("break"),
				// sb.get("breakType"),
				// breakStartTimeMillis + breakMillisRemaining, sb.get("indefiniteBreak"));
			}
		}
		// dumpMap("createTimer", e.getTrace(), sb);
		return sb;
	}

	private Integer resolveAthleteTimeAllowed(Integer athleteMillisRemaining) {
		if (this.timeAllowed != null && this.timeAllowed > 0) {
			return this.timeAllowed;
		}
		return athleteMillisRemaining;
	}

	private Integer resolveAthleteInitialWarningMillis(Integer athleteTimeAllowed) {
		return ClockAllocation.initialWarningMillis(getFop() != null ? getFop().getClockAllocation() : null,
		        athleteTimeAllowed);
	}

	private Integer resolveAthleteFinalWarningMillis(Integer athleteTimeAllowed) {
		if (athleteTimeAllowed == null || athleteTimeAllowed < 1) {
			return null;
		}
		return Competition.athleteTimerFinalWarning <= athleteTimeAllowed ? Competition.athleteTimerFinalWarning : -1;
	}

	private synchronized Map<String, Object> createUpdate(UIEvent event) {
		updateState();
		Map<String, Object> sb = new LinkedHashMap<>();

		// include timer info for synchronization on restart/refresh
		// the update will override common fields
		// Decision info is NOT included - decisions are sent via separate DECISION messages
		// and should not be mixed with lifting order updates
		if (getLastTimerMap() != null) {
			sb.putAll(getLastTimerMap());
		}
		recomputeRemainingTimes(sb);

		mapPut(sb, "uiEvent", event != null ? event.getClass().getSimpleName() : "InitialSync");
		mapPut(sb, "updateKey", updateKey);

		if (this.translatorResetTimeStamp != Translator.getResetTimeStamp()) {
			// translation map has been updated (reload or language change)
			setTranslationMap();
		}

		// competition state
		mapPut(sb, "competitionName", Competition.getCurrent().getCompetitionName());
		mapPut(sb, "fop", getFop().getName());
		setMapFopStateObject(sb);

		String isBreak = String.valueOf(isBreak());
		mapPut(sb, "break", isBreak);
		BreakType breakType = getFop().getBreakType();
		String bts = ((getFop().getState() == FOPState.BREAK) && (breakType != null))
		        ? getFop().getBreakType().toString()
		        : null;
		mapPut(sb, "breakType", bts);
		IBreakTimer breakTimer = getFop().getBreakTimer();
		mapPut(sb, "breakIsIndefinite", Boolean.toString(breakTimer != null ? breakTimer.isIndefinite() : false));

		CeremonyType ceremonyType = getFop().getCeremonyType();
		String cts = ceremonyType != null ? ceremonyType.name() : null;
		mapPut(sb, "ceremonyEventType", this.ceremonyEventType);
		mapPut(sb, "ceremonyType", cts);
		mapPut(sb, "ceremonySession", this.ceremonySession != null ? this.ceremonySession.getName() : null);
		mapPut(sb, "ceremonyCategory", this.ceremonyCategory != null ? this.ceremonyCategory.getDisplayName() : null);
		mapPut(sb, "ceremonyType", ceremonyType != null ? ceremonyType.name() : null);
		mapPut(sb, "ceremonyCategory", this.ceremonyCategory != null ? this.ceremonyCategory.getDisplayName() : null);
		mapPut(sb, "ceremonyAgeGroup", this.ceremonyAgeGroup != null ? this.ceremonyAgeGroup.getName() : null);
		mapPut(sb, "ceremonyChampionship", this.ceremonyChampionship != null ? this.ceremonyChampionship.getName() : null);

		// current athlete & attempt
		mapPut(sb, "startNumber", this.startNumber != null ? this.startNumber.toString() : null);
		mapPut(sb, "categoryName", this.categoryName);
		mapPut(sb, "fullName", this.fullName);
		mapPut(sb, "teamName", this.teamName);
		mapPut(sb, "attempt", this.attempt);
		mapPut(sb, "attemptNumber", this.attemptNumber != null ? this.attemptNumber.toString() : null); // 1..3
		mapPut(sb, "weight", this.weight != null ? this.weight.toString() : null);
		if (getFop() != null) {
			mapPut(sb, "barWeight", Integer.toString(getFop().getBarWeight()));
			mapPut(sb, "lightBarInUse", Boolean.toString(getFop().isLightBarInUse()));
			mapPut(sb, "useCollars", Boolean.toString(getFop().isUseCollarsIfAvailable()));
			Platform platform = getFop().getPlatform();
			if (platform != null) {
				sb.put("platformEquipment", platformEquipment(platform));
			}
		}
		mapPut(sb, "timeAllowed", this.timeAllowed != null ? this.timeAllowed.toString() : null);

		// current session
		mapPut(sb, "sessionName", getSessionName());
		mapPut(sb, "sessionDescription", getSessionDescription());
		mapPut(sb, "sessionInfo", getSessionInfo());
		mapPut(sb, "liftTypeKey", this.liftTypeKey);
		mapPut(sb, "liftsDone", getLiftsDone());

		// bottom tables
		mapPut(sb, "showLiftRanks", Boolean.toString(isShowLiftRanks()));
		mapPut(sb, "showTotalRank", Boolean.toString(isShowTotalRank()));
		mapPut(sb, "showMedalScore", Boolean.toString(this.showMedalScore));
		mapPut(sb, "medalScoringName", this.medalScoringName);
		mapPut(sb, "scoringName", this.bestScoringName);
		mapPut(sb, "showSinclair", Boolean.toString(isShowSinclair()));
		mapPut(sb, "showSinclairRank", Boolean.toString(isShowSinclairRank()));
		mapPut(sb, "showBodyWeight", Boolean.toString(FeatureSwitch.DISPLAY_BODY_WEIGHT.isEffective()));

		// Always use V2 format: send athlete order (with spacers) plus full session athlete data
		List<Athlete> displayOrder = getFop().getDisplayOrder();
		List<Athlete> liftingOrder = getFop().getLiftingOrder();
		// Do not emit legacy groupAthletesV2 / liftingOrderAthletesV2 payloads
		
		if (displayOrder != null && !displayOrder.isEmpty()) {
			sb.put("startOrderKeys", getAthleteKeyEntries(displayOrder, true));
			
			// Export enriched session athlete data (athlete DTO + displayInfo)
			// Pass liftingOrder to compute classname ("current blink", "next", "")
			List<Map<String, Object>> sessionAthletes = AthleteExporter.exportSessionAthletes(displayOrder, liftingOrder);
			sb.put("sessionAthletes", sessionAthletes);
		}
		if (liftingOrder != null && !liftingOrder.isEmpty()) {
			sb.put("liftingOrderKeys", getAthleteKeyEntries(liftingOrder, false));
			
			// Add current, next, previous athlete keys
			if (liftingOrder.size() > 0) {
				Athlete current = liftingOrder.get(0);
				mapPut(sb, "currentAthleteKey", current.getKey());
			}
			if (liftingOrder.size() > 1) {
				Athlete next = liftingOrder.get(1);
				mapPut(sb, "nextAthleteKey", next.getKey());
			}
			// Previous athlete is the one who just lifted (if available)
			if (liftingOrder.size() > 0) {
				Athlete current = liftingOrder.get(0);
				// Check if there's a recently completed athlete before current
				int currentIndex = displayOrder.indexOf(current);
				if (currentIndex > 0) {
					Athlete previous = displayOrder.get(currentIndex - 1);
					// Only include if they've actually lifted
					if (previous.getAttemptsDone() > 0) {
						mapPut(sb, "previousAthleteKey", previous.getKey());
					}
				}
			}
		}
		
		if (this.leadersSessionData != null) {
			sb.put("leaders", this.leadersSessionData);
		} else if (this.leaders != null) {
			Object convertedLeaders = convertJsonValue(this.leaders);
			if (convertedLeaders != null) {
				// Ensure each leader entry has a top-level athleteKey for readability
				if (convertedLeaders instanceof List) {
					List<?> rawList = (List<?>) convertedLeaders;
					List<Object> out = new ArrayList<>();
					for (Object item : rawList) {
						if (item instanceof Map) {
							@SuppressWarnings("unchecked")
							Map<String, Object> m = (Map<String, Object>) item;
							// Determine a sensible athlete key: prefer 'athleteKey', then 'id', then nested athlete.key/id
							String keyVal = null;
							if (m.containsKey("athleteKey") && m.get("athleteKey") != null) {
								keyVal = String.valueOf(m.get("athleteKey"));
							} else if (m.containsKey("id") && m.get("id") != null) {
								keyVal = String.valueOf(m.get("id"));
							} else if (m.containsKey("athlete") && m.get("athlete") instanceof Map) {
								@SuppressWarnings("unchecked")
								Map<String, Object> nested = (Map<String, Object>) m.get("athlete");
								if (nested.containsKey("key") && nested.get("key") != null) {
									keyVal = String.valueOf(nested.get("key"));
								} else if (nested.containsKey("id") && nested.get("id") != null) {
									keyVal = String.valueOf(nested.get("id"));
								}
							}
							if (keyVal != null) {
								Map<String, Object> newMap = new LinkedHashMap<>();
								newMap.put("athleteKey", keyVal);
								newMap.putAll(m);
								out.add(newMap);
								continue;
							}
						}
						// Fallback: pass item through unchanged
						out.add(item);
					}
					sb.put("leaders", out);
				} else {
					sb.put("leaders", convertedLeaders);
				}
			}
		}
		populateRecordInfo(sb);

		// Translations are now sent separately via 428 callback (sendTranslations)
		// No longer included in regular updates for efficiency
		
		mapPut(sb, "hidden", String.valueOf(this.hidden));
		mapPut(sb, "wideTeamNames", String.valueOf(this.wideTeamNames));
		var activeChampionships = this.fop != null ? this.fop.getScoreboardChampionships() : Collections.singleton(Championship.of(null));
		mapPut(sb, "sinclairMeet", Boolean.toString(Championship.anyScoreMedalChampionship(activeChampionships)));

		// decision information and the switches used as defaults for the tracker display options
		sb.put("decisionState", this.decisionState.toMap());
		Config switches = Config.getCurrent();
		// no longer a switch: the decision always waits for the jury; kept for the tracker's default
		mapPut(sb, "juryDecisionsOnAttemptBoard", "true");
		mapPut(sb, "juryDecisionsOnScoreboard",
		        Boolean.toString(FeatureSwitch.JURY_DECISIONS_ON_SCOREBOARD.isEffective(switches)));
		mapPut(sb, "decisionSectionOnWarmupScoreboard",
		        Boolean.toString(FeatureSwitch.DECISION_SECTION.isEffective(switches)));
		mapPut(sb, "decisionSectionStopwatch",
		        Boolean.toString(FeatureSwitch.DECISION_SECTION_STOPWATCH.isEffective(switches)));
		mapPut(sb, "decisionSectionShowAgeGroups",
		        Boolean.toString(FeatureSwitch.DECISION_SECTION_SHOW_AGE_GROUPS.isEffective(switches)));
		mapPut(sb, "showKgDelta",
		        Boolean.toString(FeatureSwitch.SHOW_KG_DELTA.isEffective(switches)));
		mapPut(sb, "showKgLeader",
		        Boolean.toString(FeatureSwitch.SHOW_KG_LEADER.isEffective(switches)));

		setBoardMode(computeBoardModeName(this.fop.getState(), this.fop.getBreakType(), this.fop.getCeremonyType()));
		mapPut(sb, "mode", getBoardMode());

		// dumpMap("createUpdate " + System.identityHashCode(sb), event.getTrace(), sb);

		return sb;
	}
	
	/**
	 * Build an order list consisting of athlete keys with spacer entries inserted
	 * whenever category boundaries (start order) or lift-phase transitions
	 * (lifting order) occur. This mirrors the EventForwarder behavior so
	 * downstream consumers can rely on identical spacing.
	 */
	private List<Object> getAthleteKeyEntries(List<Athlete> athletes, boolean startOrder) {
		if (athletes == null || athletes.isEmpty()) {
			return Collections.emptyList();
		}

		List<Object> entries = new ArrayList<>();
		Category prevCat = null;
		Athlete prevAth = null;

		for (Athlete athlete : athletes) {
			if (startOrder) {
				Category curCat = athlete.getCategory();
				if (curCat != null && !curCat.sameAs(prevCat)) {
					entries.add(createSpacerEntry());
					prevCat = curCat;
				}
			} else {
				if (prevAth == null ||
				        (athlete.getActuallyAttemptedLifts() >= 3 && prevAth.getActuallyAttemptedLifts() < 3)) {
					entries.add(createSpacerEntry());
				}
				prevAth = athlete;
			}

			Integer key = athlete.getKey();
			if (key != null) {
				entries.add(key);
			}
		}

		return entries;
	}
	
	// Session athlete export and attempt info building delegated to AthleteExporter

	private void doBreak(UIEvent e, Group g) {
		OwlcmsSession.withFop(fop -> {
			createUpdate(e);
			if (getFopState() != FOPState.BREAK) {
				logger.debug("### done not break");
			} else {
				logger.debug("### done but break");
				setFullName(groupResults(g));
				setTeamName("");
				setAttempt("");
				setHidden(false);
			}
			pushUpdate(e);
		});

	}

	private void doCeremony(CeremonyDone e) {
		setCeremonyEventType("ceremonyDone");
		setCeremonyType(null);
		setCeremonySession(null);
		setCeremonyCategory(null);
		setCeremonyAgeGroup(null);
		setCeremonyChampionship(null);
	}

	private void doDone(UIEvent e, Group g) {
		logger.debug("forwarding doDone {}", g == null ? null : g.getName());
		computeCurrentGroup(g);
		if (g == null) {
			setHidden(true);
		} else {
			setFullName(g.getName());
			setSessionName("");
			setSessionDescription("");
			setSessionInfo("");
			setLiftsDone("");
		}
		pushUpdate(e);
	}

	private void doUpdate(Athlete a, UIEvent e) {
		logger.trace("doUpdate {} {}", a, a != null ? a.getAttemptsDone() : null);
		boolean leaveTopAlone = false;
		if (e instanceof UIEvent.LiftingOrderUpdated) {
			LiftingOrderUpdated e2 = (UIEvent.LiftingOrderUpdated) e;
			if (e2.isInBreak()) {
				leaveTopAlone = !e2.isDisplayToggle();
			} else {
				leaveTopAlone = !e2.isCurrentDisplayAffected();
			}
		}
		if (a != null && a.getAttemptsDone() < 6) {
			if (!leaveTopAlone) {
				logger.trace("ef updating top {}", a.getFullName());
				setFullName(a.getDisplayFullName());
				setTeamName(a.getTeam());
				setStartNumber(a.getStartNumber());
				String formattedAttempt = formatAttempt(a.getAttemptsDone());
				setAttempt(formattedAttempt);
				setAttemptNumber(a.getAttemptNumber());
				setWeight(a.getNextAttemptRequestedWeight());
				if (e instanceof UIEvent.LiftingOrderUpdated) {
					setTimeAllowed(((LiftingOrderUpdated) e).getTimeAllowed());
				}
				String sessionName = getFop().getGroup() != null ? getFop().getGroup().getName() : null;
				String computedName = sessionName != null
				        ? computeSecondLine(a, sessionName)
				        : "";
				setSessionInfo(computedName);
			}
		} else {
			if (!leaveTopAlone) {
				logger.trace("ef doUpdate doDone");
				Group g = (a != null ? a.getGroup() : null);
				doDone(e, g);
			}
		}
		// override top scoreboard line when we are in a break
		doBreak(e);
	}

	@SuppressWarnings("unused")
	private void dumpMap(String string, String string2, Map<String, ?> map) {
		// if (StartupUtils.isDebugSetting()) {
		Level level = logger.getLevel();
		try {
			logger.setLevel(Level.TRACE);
			logger.trace("{}\n{}", string, string2);
			for (Entry<String, ?> m : map.entrySet()) {
				if (m.getKey() == "updateKey") {
					logger.trace(" {} = {}", m.getKey(), m.getValue() != null ? "masked " + String.valueOf(m.getValue()).length() : "masked null value");
				} else {
					logger.trace(" {} = {}", m.getKey(), m.getValue());
				}
			}
		} finally {
			logger.setLevel(level);
		}
		// }
	}

	private String formatAttempt(Integer attemptNo) {
		String translate = Translator.translate("AttemptBoard_attempt_number", (attemptNo % 3) + 1);
		return translate;
	}

	private String formatInt(Integer total) {
		if (total == null || total == 0) {
			return "-";
		} else if (total == -1) {
			// invited lifter, not eligible.
			return Translator.translate("Results.Extra/Invited");
		} else if (total < 0) {
			return "(" + Math.abs(total) + ")";
		} else {
			return total.toString();
		}
	}

	private String formatKg(String total) {
		return (total == null || total.trim().isEmpty()) ? "-"
		        : (total.startsWith("-") ? "(" + total.substring(1) + ")" : total);
	}

	private void getAthleteJson(Athlete a, ObjectNode ja, Category curCat, int liftOrderRank) {
		String category;
		category = curCat != null ? curCat.getNameWithAgeGroup() : "";
		ja.put("id", a.getId() != null ? a.getId().toString() : "");
		ja.put("fullName", a.getDisplayFullName() != null ? a.getDisplayFullName() : "");
		ja.put("teamName", a.getTeam() != null ? a.getTeam() : "");
		ja.put("yearOfBirth", a.getYearOfBirth() != null ? a.getYearOfBirth().toString() : "");
		ja.put("gender", a.getGender() != null ? a.getGender().toString() : "");
		Integer startNumber = a.getStartNumber();
		ja.put("startNumber", (startNumber != null ? startNumber.toString() : ""));
		Integer lotNumber = a.getLotNumber();
		ja.put("lotNumber", (lotNumber != null ? lotNumber.toString() : ""));
		ja.put("category", category != null ? category : "");
		getAttemptsJson(a, liftOrderRank);
		ja.set("sattempts", this.sattempts);
		ja.put("bestSnatch", formatInt(a.getBestSnatch()));
		ja.set("cattempts", this.cattempts);
		ja.put("bestCleanJerk", formatInt(a.getBestCleanJerk()));
		ja.put("total", formatInt(a.getTotal()));
		Participation mainRankings = a.getMainRankings();
		if (mainRankings != null) {
			Locale locale = Config.getCurrent().getDefaultLocale();
			EligibleForIndividualRankingStatus status = AthleteSorter.getEffectiveIndividualEligibilityStatus(a,
			        mainRankings.getCategory());
			ja.put("snatchRank",
			        ScoreboardRankData.formatRank(mainRankings.getSnatchRank(), status, false, locale));
			ja.put("cleanJerkRank",
			        ScoreboardRankData.formatRank(mainRankings.getCleanJerkRank(), status, false, locale));
			ja.put("totalRank",
			        ScoreboardRankData.formatRank(mainRankings.getTotalRank(), status, true, locale));
		} else {
			logger.error("main rankings null for {}", a);
		}

		ScoreboardRankData.fields(a, Config.getCurrent().getDefaultLocale(), false).forEach(ja::put);

		if (a.getGroup() != null) {
			ja.put("group", a.getGroup().getName());
		}
		ja.put("subCategory", a.getSubCategory());
		boolean notDone = a.getAttemptsDone() < 6;
		String blink = (notDone ? " blink" : "");
		if (notDone) {
			ja.put("classname", (liftOrderRank == 1 ? "current" + blink : (liftOrderRank == 2) ? "next" : ""));
		}
		ja.put("bodyWeight", ScoreboardRankData.bodyWeight(a, Config.getCurrent().getDefaultLocale()));
		ja.put("custom1", a.getCustom1() != null ? a.getCustom1() : "");
		ja.put("custom2", a.getCustom2() != null ? a.getCustom2() : "");
		ja.put("membership", a.getMembership() != null ? a.getMembership() : "");
		setTeamFlag(a, ja);
	}

	/**
	 * @param startOrder     use starting order or lifting order ?
	 * @param groupAthletes, List<Athlete> liftOrder
	 * @return
	 */
	@SuppressWarnings("unused")
	private JsonNode getAthletesJson(List<Athlete> groupAthletes, List<Athlete> liftOrder, boolean startOrder) {
		ArrayNode jath = JsonUtils.array();
		int athx = 0;
		Category prevCat = null;
		Athlete prevAth = null;
		long currentId = (liftOrder != null && liftOrder.size() > 0) ? liftOrder.get(0).getId() : -1L;
		long nextId = (liftOrder != null && liftOrder.size() > 1) ? liftOrder.get(1).getId() : -1L;
		List<Athlete> athletes = groupAthletes != null ? Collections.unmodifiableList(groupAthletes)
		        : Collections.emptyList();
		for (Athlete a : athletes) {
			ObjectNode ja = JsonUtils.object();
			Category curCat = a.getCategory();
			if (startOrder) {
				if (curCat != null && !curCat.sameAs(prevCat)) {
					// changing categories, put spacer before athlete
					ja.put("isSpacer", true);
					JsonUtils.set(jath, athx, ja);
					ja = JsonUtils.object();
					prevCat = curCat;
					athx++;
				}
			} else {
				if (prevAth == null ||
				        (a.getActuallyAttemptedLifts() >= 3
				                && prevAth.getActuallyAttemptedLifts() < 3)) {
					// lifting order, put spacer before snatch done
					ja.put("isSpacer", true);
					JsonUtils.set(jath, athx, ja);
					ja = JsonUtils.object();
					athx++;
				}
				prevAth = a;
			}
			getAthleteJson(a, ja, curCat, (a.getId() == currentId)
			        ? 1
			        : ((a.getId() == nextId)
			                ? 2
			                : 0));
			String team = a.getTeam();
			if (team != null && team.trim().length() > Competition.SHORT_TEAM_LENGTH) {
				logger.trace("long team {}", team);
				setWideTeamNames(true);
			}
			JsonUtils.set(jath, athx, ja);
			athx++;
		}
		return jath;
	}

	// Removed unused getAthletesV2Json — session athlete export now handled by exportSessionAthletes

	private Map<String, Object> createSpacerEntry() {
		Map<String, Object> spacer = new LinkedHashMap<>();
		spacer.put("isSpacer", true);
		return spacer;
	}

	/**
	 * Compute Json string ready to be used by web component template
	 *
	 * CSS classes are pre-computed and passed along with the values; weights are formatted.
	 *
	 * @param a
	 * @param liftOrderRank2
	 * @return json string with nested attempts values
	 */
	private synchronized void getAttemptsJson(Athlete a, int liftOrderRank) {
		this.sattempts = JsonUtils.array();
		this.cattempts = JsonUtils.array();
		for (int i = 0; i < 3; i++) {
			JsonUtils.set(this.sattempts, i, JsonUtils.nullNode());
			JsonUtils.set(this.cattempts, i, JsonUtils.nullNode());
		}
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
							String highlight = i.getLiftNo() == curLift && liftOrderRank == 1 ? (" current" + blink)
							        : (i.getLiftNo() == curLift && liftOrderRank == 2) ? " next" : "";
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
				JsonUtils.set(this.sattempts, ix, jri);
			} else {
				JsonUtils.set(this.cattempts, ix % 3, jri);
			}
			ix++;
		}
	}

	/**
	 * @return the fop
	 */
	@Override
	public FieldOfPlay getFop() {
		return this.fop;
	}

	@SuppressWarnings("unused")
	private String getForwardedFopName() {
		return this.forwardedFopName;
	}

	private Map<String, Object> getLastDecisionMap() {
		return this.lastDecisionMap;
	}

	private Map<String, String> getLastTimerMap() {
		return this.lastTimerMap;
	}

	private String groupResults(Group g) {
		return Translator.translate("Group_number_results", g.toString());
	}

	private boolean isBreak() {
		return getFop().getState() == FOPState.BREAK;
	}

	private void mapPut(Map<String, Object> wr, String key, Object value) {
		if (value == null) {
			return;
		}
		wr.put(key, value);
	}

	private void mapPut(Map<String, String> wr, String key, String value) {
		if (value == null) {
			return;
		}
		wr.put(key, value);
	}

	// Competition data export and hash computation delegated to ForwarderPayloadBuilder

	private Object convertJsonValue(JsonNode value) {
		if (value == null || value.isNull()) {
			return null;
		}
		if (value.isString()) {
			return value.asString();
		}
		if (value.isNumber()) {
			double number = value.asDouble();
			if (Math.rint(number) == number) {
				long longVal = (long) number;
				if (longVal >= Integer.MIN_VALUE && longVal <= Integer.MAX_VALUE) {
					return (int) longVal;
				}
				return longVal;
			}
			return number;
		}
		if (value.isBoolean()) {
			return value.asBoolean();
		}
		if (value.isArray()) {
			List<Object> list = new ArrayList<>();
			for (JsonNode item : value) {
				list.add(convertJsonValue(item));
			}
			return list;
		}
		if (value.isObject()) {
			Map<String, Object> map = new LinkedHashMap<>();
			for (Map.Entry<String, JsonNode> property : value.properties()) {
				map.put(property.getKey(), convertJsonValue(property.getValue()));
			}
			return map;
		}
		return null;
	}

	private synchronized void pushDecision(DecisionEventType det, UIEvent e) {
		setLastDecisionMap(createDecision(e, det));
		if (!isActive()) {
			return;
		}
		sendWebSocketMessage(getLastDecisionMap(), "decision");
	}

	private void pushDecision(JuryNotification e) {
		setLastDecisionMap(createJuryEvent(e));

		if (!isActive()) {
			return;
		}

		sendWebSocketMessage(getLastDecisionMap(), "decision");
	}

	/**
	 * Jury vote or review vote display change: a decision message carrying only the decision state (the referee
	 * decision fields are those of the last referee decision and are not repeated).
	 */
	private void pushJuryDisplay(String decisionEventType, UIEvent e) {
		if (!isActive()) {
			return;
		}
		uiLog(e);
		Map<String, Object> sb = createJuryDisplay(decisionEventType);
		sendWebSocketMessage(sb, "decision");
	}

	private synchronized Map<String, Object> createJuryDisplay(String decisionEventType) {
		updateState();
		Map<String, Object> sb = new LinkedHashMap<>();
		mapPut(sb, "decisionEventType", decisionEventType);
		mapPut(sb, "updateKey", updateKey);
		mapPut(sb, "mode", getBoardMode());
		mapPut(sb, "fop", getFop().getName());
		setMapFopStateObject(sb);
		mapPut(sb, "break", String.valueOf(isBreak()));
		sb.put("decisionState", this.decisionState.toMap());
		return sb;
	}

	private synchronized void pushTimer(UIEvent e) {
		setLastTimerMap(createTimer(e));
		if (!isActive()) {
			return;
		}

		sendWebSocketMessage(getLastTimerMap(), "timer");
	}

	/**
	 * push updates every n seconds in case publicresults is restarted. The individual instances for each viewer need to debounce because they will get
	 * duplicate events.
	 *
	 */
	@SuppressWarnings("deprecation")
	private synchronized void pushUpdate(UIEvent e2) {
		if (this.NO_KEEPALIVE) {
			pushUpdateDoIt(e2);
			return;
		}
		if (this.keepaliveThread != null) {
			this.keepaliveThread.interrupt();
		}
		this.keepaliveThread = new Thread(() -> {
			while (!Thread.currentThread().isInterrupted()) {
				try {
					pushUpdateDoIt(e2);
					Thread.sleep(KEEPALIVE_INTERVAL);
				} catch (InterruptedException e) {
					logger.debug("thread {} interrupted", Thread.currentThread().getId());
					break;
				}
			}
		});
		this.keepaliveThread.start();
	}

	/**
	 * Send the state of the platform, then its athlete clock if it is shown: the tracker takes the break countdown from
	 * an update, but the athlete clock only from a timer message.
	 */
	private synchronized void sendCurrentState() {
		FieldOfPlay curFop = getFop();
		if (!isActive() || curFop == null || curFop.getState() == null) {
			// unregistered, or the platform is still being created
			return;
		}
		logger.info("{}sending current state to {}", FieldOfPlay.getLoggingName(curFop), baseUrl);
		this.lastUpdate = createUpdate(null);
		sendWebSocketMessage(this.lastUpdate, "update", true);

		IProxyTimer athleteTimer = curFop.getAthleteTimer();
		FOPState state = getFopState();
		if (athleteTimer == null || (state != FOPState.CURRENT_ATHLETE_DISPLAYED && state != FOPState.TIME_RUNNING
		        && state != FOPState.TIME_STOPPED)) {
			return;
		}
		// these events are only used to build the message, they are not posted
		int timeRemaining = Math.max(0, athleteTimer.liveTimeRemaining());
		if (athleteTimer.isRunning()) {
			pushTimer(new StartTime(timeRemaining, this, false, curFop));
		} else if (state == FOPState.TIME_STOPPED) {
			pushTimer(new StopTime(timeRemaining, this, curFop));
		} else {
			pushTimer(new SetTime(timeRemaining, this, null, curFop));
		}
	}

	private void pushUpdateDoIt(UIEvent e2) {
		setBoardMode(computeBoardModeName(this.fop.getState(), this.fop.getBreakType(),
		        this.fop.getCeremonyType()));
		this.lastUpdate = createUpdate(e2);

		logger.debug("pushUpdateDoIt: url={} {}", baseUrl, LoggerUtils.whereFrom());
		if (!isActive()) {
			return;
		}

		sendWebSocketMessage(this.lastUpdate, "update");
	}

	private void recomputeRemainingTimes(Map<String, Object> sb) {
		try {
			if (sb == null) return;
			if (getFop() == null) return;

			long now = System.currentTimeMillis();

			// Helper: parse long/int/boolean from payload values (strings or numbers)
			java.util.function.Function<Object, Long> toLong = (o) -> {
				if (o == null) return null;
				if (o instanceof Number) return ((Number) o).longValue();
				try { return Long.parseLong(String.valueOf(o)); } catch (Exception e) { return null; }
			};
			java.util.function.Function<Object, Integer> toInt = (o) -> {
				if (o == null) return null;
				if (o instanceof Number) return ((Number) o).intValue();
				try { return Integer.parseInt(String.valueOf(o)); } catch (Exception e) { return null; }
			};
			java.util.function.Function<Object, Boolean> toBool = (o) -> {
				if (o == null) return Boolean.FALSE;
				if (o instanceof Boolean) return (Boolean) o;
				String s = String.valueOf(o);
				return "true".equalsIgnoreCase(s) || "yes".equalsIgnoreCase(s) || "1".equals(s);
			};

			// ATHLETE: If the update payload already contains athlete start+remaining, recompute remaining from that, else fallback to live timer
			try {
				Long existingAthStart = toLong.apply(sb.get("athleteStartTimeMillis"));
				Integer existingAthRemaining = toInt.apply(sb.get("athleteMillisRemaining"));
				String existingAthEvent = sb.get("athleteTimerEventType") != null ? sb.get("athleteTimerEventType").toString() : null;
				if (existingAthStart != null && existingAthRemaining != null && existingAthStart > 0
						&& "StartTime".equals(existingAthEvent)) {
					long elapsed = now - existingAthStart;
					int recomputed = Math.max(0, existingAthRemaining - (int) elapsed);
					sb.put("athleteMillisRemaining", recomputed);
					// keep event type as StartTime and preserve start timestamp
				} else {
					// fallback to live timer
					try {
						IProxyTimer athleteTimer = getFop().getAthleteTimer();
						if (athleteTimer != null) {
							int athleteRemaining = athleteTimer.liveTimeRemaining();
							sb.put("athleteMillisRemaining", athleteRemaining);
							sb.put("athleteTimerEventType", athleteTimer.isRunning() ? "StartTime" : "SetTime");
							if (athleteTimer.isRunning()) {
								sb.put("athleteStartTimeMillis", now);
							}
						}
					} catch (Throwable t) {
						logger.debug("{}could not recompute athlete timer: {}", FieldOfPlay.getLoggingName(getFop()), LoggerUtils.exceptionMessage(t));
					}
				}
			} catch (Throwable t) {
				logger.debug("{}athlete timer recomputation failed: {}", FieldOfPlay.getLoggingName(getFop()), LoggerUtils.exceptionMessage(t));
			}

			// BREAK: Prefer values present in the update payload (e.g., from lastTimerMap) and recompute remaining based on stored start time; otherwise fall back to live timer
			try {
				Long existingBreakStart = toLong.apply(sb.get("breakStartTimeMillis"));
				Integer existingBreakRemaining = toInt.apply(sb.get("breakMillisRemaining"));
				Boolean existingIndefinite = toBool.apply(sb.get("indefiniteBreak"));
				String existingBreakEvent = sb.get("breakTimerEventType") != null ? sb.get("breakTimerEventType").toString() : null;

				if (existingBreakStart != null && existingBreakStart > 0 && existingBreakRemaining != null
						&& "BreakStarted".equals(existingBreakEvent)) {
					long elapsed = now - existingBreakStart;
					int recomputed = Math.max(0, existingBreakRemaining - (int) elapsed);
					if (existingIndefinite != null && existingIndefinite) {
						sb.put("indefiniteBreak", Boolean.TRUE);
						sb.put("breakMillisRemaining", null);
						sb.put("breakIsIndefinite", Boolean.toString(true));
					} else {
						sb.put("indefiniteBreak", Boolean.FALSE);
						sb.put("breakMillisRemaining", recomputed);
						sb.put("breakIsIndefinite", Boolean.toString(false));
					}
					// preserve breakStartTimeMillis as provided
				} else if (existingIndefinite != null && existingIndefinite) {
					// explicit indefinite marker in payload
					sb.put("indefiniteBreak", Boolean.TRUE);
					sb.put("breakMillisRemaining", null);
					sb.put("breakIsIndefinite", Boolean.toString(true));
				} else {
					// fallback to live break timer
					try {
						IBreakTimer breakTimer = getFop().getBreakTimer();
						if (breakTimer != null) {
							boolean indefinite = breakTimer.isIndefinite();
							int breakRemaining = breakTimer.liveTimeRemaining();
							if (indefinite) {
								sb.put("indefiniteBreak", Boolean.TRUE);
								sb.put("breakMillisRemaining", null);
							} else {
								sb.put("indefiniteBreak", Boolean.FALSE);
								sb.put("breakMillisRemaining", breakRemaining);
							}
							sb.put("breakIsIndefinite", Boolean.toString(indefinite));
							if (breakTimer.isRunning()) {
								sb.put("breakStartTimeMillis", now);
								sb.put("breakTimerEventType", "BreakStarted");
							}
						}
					} catch (Throwable t) {
						logger.debug("{}could not recompute break timer: {}", FieldOfPlay.getLoggingName(getFop()), LoggerUtils.exceptionMessage(t));
					}
				}
			} catch (Throwable t) {
				logger.debug("{}break timer recomputation failed: {}", FieldOfPlay.getLoggingName(getFop()), LoggerUtils.exceptionMessage(t));
			}

		} catch (Throwable ex) {
			logger.debug("{}recomputeRemainingTimes failed: {}", FieldOfPlay.getLoggingName(getFop()), LoggerUtils.exceptionMessage(ex));
		}

	}
	/**
	 * Send competition database via WebSocket using compressed binary ZIP format.
	 * SINGLE DATABASE SENDING ROUTINE - always uses binary ZIP for efficiency (70-80% reduction).
	 * 
	 * Called in these scenarios:
	 * 1. Initial connection (response to 428 Precondition Required)
	 * 2. Platform configuration changes (plate/weight updates)
	 * 3. Session switches (group selection)
	 * 
	 * ZIP format handles large competition databases efficiently:
	 * - Typical database: ~700KB JSON → ~200KB ZIP
	 * - Scales better than JSON for competitions with 100+ athletes
	 * 
	 */
	public void sendDatabase() {
		logger.info("{}sendDatabase called for url: {}", FieldOfPlay.getLoggingName(getFop()), baseUrl);

		if (!isActive()) {
			logger.error("cannot send database, url is null");
			return;
		}

		CompetitionDataExport export = ForwarderPayloadBuilder.exportCompetitionData(getFop());
		if (export == null) {
			logger.error("{}unable to build competition data for database", FieldOfPlay.getLoggingName(getFop()));
			return;
		}

		WebSocketEventSender sender = WebSocketEventSender.getOrCreate(baseUrl, () -> baseUrl, null, updateKey);
		if (sender != null) {
			byte[] databaseZipBytes = DatabaseZipHelper.createDatabaseZipBytes(export.bytes());

			if (databaseZipBytes.length > 0) {
				sendDatabaseMetadata(sender, export.databaseChecksum());
				boolean sent = sender.sendBinary("database_zip", databaseZipBytes);
				if (sent) {
					int jsonLength = export.bytes().length;
					double ratio = 100.0 * (1.0 - (double) databaseZipBytes.length / jsonLength);
					logger.info(
						"{}sent database ZIP via WebSocket to {} ({} bytes, from {}, {}% reduction)",
						FieldOfPlay.getLoggingName(getFop()), baseUrl, databaseZipBytes.length,
						jsonLength, String.format("%.1f", ratio)
					);
				} else {
					logger.debug(
						"{}could not send database ZIP via WebSocket to {} (socket not ready)",
						FieldOfPlay.getLoggingName(getFop()), baseUrl
					);
				}
			} else {
				logger.error("{}failed to create database ZIP for {}",
					FieldOfPlay.getLoggingName(getFop()), baseUrl);
			}
		}
	}

	/**
	 * Send competition database via WebSocket using compressed binary ZIP format.
	 * PRIMARY static method to broadcast database to all remote trackers/scoreboards.
	 */
	public static void sendDatabaseToAll() {
		for (Map<String, WebSocketEventForwarder> forwardersByUrl : eventForwardersByName.values()) {
			for (WebSocketEventForwarder forwarder : forwardersByUrl.values()) {
				forwarder.sendDatabase();
			}
		}
	}

	/**
	 * Send flags directory as a zipped archive via WebSocket.
	 * Called when the remote system requests flags (via 428 response with "flags" in missing array).
	 * Uses binary transmission for maximum efficiency.
	 * 
	 */
	private void sendFlags() {
		logger.debug("{}sendFlags called for url: {}", FieldOfPlay.getLoggingName(getFop()), baseUrl);

		if (!isActive()) {
			logger.error("cannot send flags, url is null");
			return;
		}

		StartupDataZipBytes startupData = getOrCreateStartupDataZipBytes();
		if (startupData == null) {
			return;
		}

		WebSocketEventSender sender = WebSocketEventSender.getOrCreate(baseUrl, () -> baseUrl, null, updateKey);
		if (sender != null) {
			sendCachedZipData(sender, "flags_zip", startupData.flags());
		}
	}

	private void sendStartupDataZipBytes() {
		StartupDataZipBytes startupData = getOrCreateStartupDataZipBytes();
		if (startupData == null) {
			return;
		}
		WebSocketEventSender sender = WebSocketEventSender.getOrCreate(baseUrl, () -> baseUrl, null, updateKey);
		if (sender == null) {
			return;
		}
		sendCachedZipData(sender, "translations_zip", startupData.translations());
		sendCachedZipData(sender, "flags_zip", startupData.flags());
	}

	private void sendCachedZipData(WebSocketEventSender sender, String messageType, byte[] zipBytes) {
		if (zipBytes.length == 0) {
			return;
		}
		boolean sent = sender.sendBinary(messageType, zipBytes);
		if (sent) {
			logger.info("{}sent cached {} via WebSocket to {}",
			        FieldOfPlay.getLoggingName(getFop()), messageType, baseUrl);
		} else {
			logger.error("{}could not send cached {} via WebSocket to {} (socket not ready)",
			        FieldOfPlay.getLoggingName(getFop()), messageType, baseUrl);
		}
	}

	/**
	 * Send athlete pictures as a zipped archive via WebSocket when a tracker requests them.
	 */
	private void sendPictures() {
		logger.debug("{}sendPictures called for url: {}", FieldOfPlay.getLoggingName(getFop()), baseUrl);

		if (!isActive()) {
			logger.error("cannot send pictures, url is null");
			return;
		}

		StartupDataZipBytes startupData = getOrCreateStartupDataZipBytes();
		if (startupData == null) {
			return;
		}

		WebSocketEventSender sender = WebSocketEventSender.getOrCreate(baseUrl, () -> baseUrl, null, updateKey);
		if (sender != null) {
			sendCachedZipData(sender, "pictures_zip", startupData.pictures());
		}
	}

	/**
	 * Send logos as a zipped archive via WebSocket when a tracker requests them.
	 */
	private void sendLogos() {
		logger.debug("{}sendLogos called for url: {}", FieldOfPlay.getLoggingName(getFop()), baseUrl);

		if (!isActive()) {
			logger.error("cannot send logos, url is null");
			return;
		}

		StartupDataZipBytes startupData = getOrCreateStartupDataZipBytes();
		if (startupData == null) {
			return;
		}

		WebSocketEventSender sender = WebSocketEventSender.getOrCreate(baseUrl, () -> baseUrl, null, updateKey);
		if (sender != null) {
			sendCachedZipData(sender, "logos_zip", startupData.logos());
		}
	}

	/**
	 * Send the GAMX parameter tables as a zipped archive via WebSocket.
	 * Called when the remote system requests gamx (via 428 response with "gamx" in missing array),
	 * which only happens when a tracker plugin declares {@code requires: ['gamx_zip']}.
	 * Uses binary transmission for maximum efficiency.
	 */
	private void sendGamx() {
		logger.debug("{}sendGamx called for url: {}", FieldOfPlay.getLoggingName(getFop()), baseUrl);

		if (!isActive()) {
			logger.error("cannot send gamx, url is null");
			return;
		}

		StartupDataZipBytes startupData = getOrCreateStartupDataZipBytes();
		if (startupData == null) {
			return;
		}

		WebSocketEventSender sender = WebSocketEventSender.getOrCreate(baseUrl, () -> baseUrl, null, updateKey);
		if (sender != null) {
			sendCachedZipData(sender, "gamx_zip", startupData.gamx());
		}
	}

	/**
	 * Send all translations for all 26 locales as a zipped JSON archive via WebSocket.
	 * Called when the remote system requests translations (via 428 response with "translations" in missing array).
	 * Sends complete translation maps with regional variant merging (e.g., fr-CA gets all fr keys + 10 overrides).
	 * Uses binary transmission for maximum efficiency.
	 * 
	 */
	private void sendTranslations() {
		logger.debug("{}sendTranslations called for url: {}", FieldOfPlay.getLoggingName(getFop()), baseUrl);

		if (!isActive()) {
			logger.error("cannot send translations, url is null");
			return;
		}

		StartupDataZipBytes startupData = getOrCreateStartupDataZipBytes();
		if (startupData == null) {
			return;
		}

		WebSocketEventSender sender = WebSocketEventSender.getOrCreate(baseUrl, () -> baseUrl, null, updateKey);
		if (sender != null) {
			sendCachedZipData(sender, "translations_zip", startupData.translations());
		}
	}

	private void sendWebSocketMessage(Map<String, ?> parameters, String messageType) {
		sendWebSocketMessage(parameters, messageType, false);
	}

	private void sendWebSocketMessage(Map<String, ?> parameters, String messageType, boolean force) {
		if (!isActive()) {
			return;
		}

		sendWebSocket(messageType, parameters, force);
	}

	/**
	 * Send data via WebSocket connection with message type
	 */
	private void sendWebSocket(String messageType, Map<String, ?> parameters, boolean force) {
		Integer previousDebounceHash = this.debouncingHash;
		Long previousDebounceMillis = this.debouncingMillis;
		long deltaMillis = System.currentTimeMillis() - (previousDebounceMillis != null ? previousDebounceMillis : 0);
		Integer hashCode = ForwarderPayloadBuilder.computeParametersHash(parameters);

		// debounce, sometimes several identical updates in a rapid succession
		// identical updates are ok after 1 sec.
		if (force || hashCode != previousDebounceHash || (deltaMillis > 1000)) {
			// Create sender with onOpen callback to send database/translations/flags
			// Callback fires on EVERY connection (including reconnects) because tracker may have restarted
			Runnable onOpenCallback = () -> {
				logger.info("{}WebSocket connection established to {}, proactively sending database and startup data",
				        FieldOfPlay.getLoggingName(getFop()), baseUrl);
				sendServerInfo();
				sendDatabase();
				sendStartupDataZipBytes();
				sendCurrentStateToTracker(baseUrl);
			};
			
			WebSocketEventSender sender = WebSocketEventSender.getOrCreate(baseUrl, () -> baseUrl, onOpenCallback, updateKey);
			
			if (sender != null) {
				// Set up callbacks for 428 status responses.
				registerMissingDataCallbackAliases(sender, "database", () -> sendDatabase());
				registerMissingDataCallbackAliases(sender, "translations", () -> sendTranslations());
				registerMissingDataCallbackAliases(sender, "flags", () -> sendFlags());
				registerMissingDataCallbackAliases(sender, "pictures", () -> sendPictures());
				registerMissingDataCallbackAliases(sender, "logos", () -> sendLogos());
				// GAMX is delivered lazily: only sent when a tracker plugin requires it (428 response)
				registerMissingDataCallbackAliases(sender, "gamx", () -> sendGamx());

				sender.send(messageType, parameters);
			}

			this.debouncingHash = hashCode;
			this.debouncingMillis = System.currentTimeMillis();
		}
	}

	private void setBreakType(BreakType breakType) {
		this.breakType = breakType;
	}

	private void setCategoryName(String name) {
		this.categoryName = name;
	}

	private void setCeremonyAgeGroup(AgeGroup ceremonyAgeGroup) {
		this.ceremonyAgeGroup = ceremonyAgeGroup;
	}

	private void setCeremonyCategory(Category ceremonyCategory) {
		this.ceremonyCategory = ceremonyCategory;
	}

	private void setCeremonyChampionship(Championship ceremonyChampionship) {
		this.ceremonyChampionship = ceremonyChampionship;
	}

	private void setCeremonyEventType(String ceremonyEventType) {
		this.ceremonyEventType = ceremonyEventType;
	}

	private void setCeremonySession(Group ceremonySession) {
		this.ceremonySession = ceremonySession;
	}

	private void setCeremonyType(CeremonyType ceremonyType) {
		this.ceremonyType = ceremonyType;
	}

	/**
	 * @param fop the fop to set
	 */
	private void setFop(FieldOfPlay newFop) {
		if (this.fop == newFop) {
			return;
		}

		EventBus previousBus = this.postBus;
		if (previousBus != null) {
			try {
				previousBus.unregister(this);
			} catch (IllegalArgumentException ex) {
				logger.debug("WebSocketEventForwarder was not registered on previous bus, ignoring: {}", ex.getMessage());
			}
		}

		this.fop = newFop;
		this.decisionState.setFop(newFop);
		this.postBus = newFop != null ? newFop.getEventForwardingBus() : null;
		if (this.postBus != null) {
			try {
				this.postBus.register(this);
			} catch (IllegalArgumentException ex) {
				logger.debug("WebSocketEventForwarder already registered on event bus for FOP {}: {}", newFop.getName(), ex.getMessage());
			}
		}
	}

	private void setFopState(FOPState state) {
		this.fopState = state;
	}

	private void setForwardedFopName(String name) {
		this.forwardedFopName = name;
	}

	private void setSessionInfo(String computeSecondLine) {
		this.sessionInfo = computeSecondLine;
	}

	private void setLastDecisionMap(Map<String, Object> lastDecisionMap) {
		this.lastDecisionMap = lastDecisionMap;
	}

	private void setLastTimerMap(Map<String, String> lastTimerMap) {
		this.lastTimerMap = lastTimerMap;
	}

	@SuppressWarnings("unused")
	private void setLeaders(JsonNode athletesJson) {
		this.leaders = athletesJson;
		this.leadersSessionData = null;
	}

	private void setLeadersV2(List<Map<String, Object>> leaders) {
		if (leaders != null && leaders.isEmpty()) {
			leaders = null;
		}
		this.leadersSessionData = leaders;
		// Always null legacy payload when using the V2 structure
		this.leaders = null;
	}



	private void setMapFopState(Map<String, String> sb) {
		FOPState state = getFopState();
		String value = state != null ? state.toString() : FOPState.INACTIVE.name();
		mapPut(sb, "fopState", value);
	}

	/**
	 * Plate, collar and bar inventory of the platform, sent with every update so a technical controller change
	 * reaches the trackers without resending the database.
	 */
	private static Map<String, Object> platformEquipment(Platform platform) {
		Map<String, Object> equipment = new LinkedHashMap<>();
		equipment.put("nbL_25", platform.getNbL_25());
		equipment.put("nbL_20", platform.getNbL_20());
		equipment.put("nbL_15", platform.getNbL_15());
		equipment.put("nbL_10", platform.getNbL_10());
		equipment.put("nbL_5", platform.getNbL_5());
		equipment.put("nbL_2_5", platform.getNbL_2_5());
		equipment.put("nbS_5", platform.getNbS_5());
		equipment.put("nbS_2_5", platform.getNbS_2_5());
		equipment.put("nbS_2", platform.getNbS_2());
		equipment.put("nbS_1_5", platform.getNbS_1_5());
		equipment.put("nbS_1", platform.getNbS_1());
		equipment.put("nbS_0_5", platform.getNbS_0_5());
		equipment.put("nbC_2_5", platform.getNbC_2_5());
		equipment.put("nbB_20", platform.getNbB_20());
		equipment.put("nbB_15", platform.getNbB_15());
		equipment.put("nbB_10", platform.getNbB_10());
		equipment.put("nbB_5", platform.getNbB_5());
		equipment.put("nonStandardBarAvailable", platform.isUseNonStandardBar());
		equipment.put("nonStandardBarWeight", platform.getNonStandardBarWeight());
		equipment.put("collarThreshold", platform.getCollarThreshold());
		return equipment;
	}

	private void setMapFopStateObject(Map<String, Object> sb) {
		Map<String, String> temp = new LinkedHashMap<>();
		setMapFopState(temp);
		temp.forEach((k, v) -> sb.put(k, v));
	}

	private void setRecords(JsonNode recordsJson) {
		this.records = recordsJson;
	}

	private void setShowLiftRanks(boolean b) {
		this.showLiftRanks = b;
	}

	private void setShowSinclair(boolean b) {
		this.showSinclair = b;
	}

	private void setShowSinclairRank(boolean b) {
		this.showSinclairRank = b;
	}

	private void setShowTotalRank(boolean b) {
		this.showTotalRank = b;
	}

	private void setTimeAllowed(Integer timeAllowed) {
		this.timeAllowed = timeAllowed;
	}

	private void setTranslationMap(ObjectNode translations) {
		this.translationMap = translations;
	}

	private void setWideTeamNames(boolean b) {
		this.wideTeamNames = b;
	}

	private void uiLog(UIEvent e) {
		uiEventLogger.debug("### {} {} {} {} {}", this.getClass().getSimpleName(), e.getClass().getSimpleName(),
		        null, e.getOrigin(), LoggerUtils.whereFrom());
	}

	private void updateSessionInfo(String pLiftType) {
		Group lCurGroup = this.fop.getGroup();
		int lNbLiftsDone = AthleteSorter.countLiftsDone(this.fop.getDisplayOrder());

		String lGroupDescription = lCurGroup != null ? lCurGroup.getDescription() : null;
		String lSessionInfo = lGroupDescription;
		String lLiftsDone = "";
		if (lCurGroup != null && lCurGroup.isDone()) {
			lLiftsDone = "";
		} else if (lCurGroup != null && pLiftType != null) {
			String name = lGroupDescription != null ? lGroupDescription : lCurGroup.getName();
			lSessionInfo = lGroupDescription == null ? Translator.translate("Scoreboard.GroupLiftType", name, pLiftType)
			        : Translator.translate("Scoreboard.DescriptionLiftTypeFormat", lGroupDescription, pLiftType);
			lLiftsDone = Translator.translate("Scoreboard.AttemptsDone", lNbLiftsDone);
		}
		setSessionName(lCurGroup != null ? lCurGroup.getName() : "");
		setSessionDescription(lGroupDescription != null ? lGroupDescription : "");
		setSessionInfo(lSessionInfo);
		setLiftsDone(lLiftsDone);
	}

	private synchronized void updateState() {
		FOPState state = this.fop.getState();
		BreakType breakType = this.fop.getBreakType();
		CeremonyType ceremonyType = this.fop.getCeremonyType();
		setBoardMode(computeBoardModeName(state, breakType, ceremonyType));
		setFopState(state);
		setBreakType(breakType);
		setCeremonyType(ceremonyType);
	}

	public String getLiftType() {
		return liftType;
	}

	/**
	 * Register startup data callbacks for configured WebSocket destinations.
	 */
	public static void registerStartupDataCallbacks() {
		List<ForwardingDestination> destinations = webSocketDestinations(Config.getCurrent());
		logger.info("Registering startup data callbacks for {} WebSocket destinations", destinations.size());
		if (destinations.isEmpty()) {
			logger.info("No WebSocket destinations configured; skipping startup data callback registration");
			return;
		}

		StartupDataZipBytes startupData = getOrCreateStartupDataZipBytes();
		if (startupData == null) {
			return;
		}

		for (ForwardingDestination destination : destinations) {
			registerStartupCallbacksForDestination(destination, startupData);
		}
	}

	private static void registerMissingDataCallbackAliases(WebSocketEventSender sender, String baseName, Runnable callback) {
		sender.setMissingDataCallback(baseName, callback);
		sender.setMissingDataCallback(baseName + "_zip", callback);
	}

	private static DatabaseZipExport createFreshDatabaseZipExport(String url) {
		CompetitionDataExport export = ForwarderPayloadBuilder.exportCompetitionDataStatic();
		if (export == null) {
			logger.error("Unable to build competition data payload for {}", url);
			return null;
		}

		byte[] zipBytes = DatabaseZipHelper.createDatabaseZipBytes(export.bytes());
		if (zipBytes.length == 0) {
			logger.error("No database ZIP available to send to {}", url);
			return null;
		}
		return new DatabaseZipExport(zipBytes, export.databaseChecksum());
	}

	private static void sendDatabaseMetadata(WebSocketEventSender sender, String databaseChecksum) {
		if (databaseChecksum != null) {
			sender.send("database_metadata", Map.of("databaseChecksum", databaseChecksum));
		}
	}

	private static void sendServerInfo(WebSocketEventSender sender) {
		sender.send("server_info", Map.of(
		        "port", StartupUtils.getServerPort(),
		        "scheme", "http"));
	}

	private void sendServerInfo() {
		WebSocketEventSender sender = WebSocketEventSender.getOrCreate(baseUrl, () -> baseUrl, null, updateKey);
		if (sender != null) {
			sendServerInfo(sender);
		}
	}

	private record DatabaseZipExport(byte[] zipBytes, String databaseChecksum) {
	}

	private static void registerStartupCallbacksForDestination(ForwardingDestination destination,
			StartupDataZipBytes startupData) {
		String url = destination.getBaseUrl();
		String updateKey = destination.getUpdateKey();
		logger.info("Startup send mode for {}: BINARY(database_zip)", url);

		synchronized (WebSocketEventSender.class) {
			WebSocketEventSender sender = WebSocketEventSender.getOrCreate(url, () -> url, null, updateKey);
			if (sender != null) {
				Runnable databaseCallback = () -> {
					DatabaseZipExport export = createFreshDatabaseZipExport(url);
					if (export != null) {
						sendDatabaseMetadata(sender, export.databaseChecksum());
						sender.sendBinary("database_zip", export.zipBytes());
					}
				};
				registerMissingDataCallbackAliases(sender, "database", databaseCallback);

				Runnable translationsCallback = () -> sender.sendBinary("translations_zip", startupData.translations());
				registerMissingDataCallbackAliases(sender, "translations", translationsCallback);
				Runnable flagsCallback = () -> sender.sendBinary("flags_zip", startupData.flags());
				registerMissingDataCallbackAliases(sender, "flags", flagsCallback);
				Runnable picturesCallback = () -> {
					if (startupData.pictures().length > 0) {
						sender.sendBinary("pictures_zip", startupData.pictures());
					}
				};
				registerMissingDataCallbackAliases(sender, "pictures", picturesCallback);
				Runnable logosCallback = () -> {
					if (startupData.logos().length > 0) {
						sender.sendBinary("logos_zip", startupData.logos());
					}
				};
				registerMissingDataCallbackAliases(sender, "logos", logosCallback);
				// GAMX is delivered lazily: only sent when a tracker plugin requires it (428 response)
				Runnable gamxCallback = () -> {
					if (startupData.gamx().length > 0) {
						sender.sendBinary("gamx_zip", startupData.gamx());
					}
				};
				registerMissingDataCallbackAliases(sender, "gamx", gamxCallback);

				sender.setOnOpenCallback(() -> {
					logger.info("WebSocket connected to {}, sending startup data (mode=BINARY)", url);
					sendServerInfo(sender);
					DatabaseZipExport export = createFreshDatabaseZipExport(url);
					if (export != null) {
						sendDatabaseMetadata(sender, export.databaseChecksum());
						boolean sent = sender.sendBinary("database_zip", export.zipBytes());
						if (sent) {
							logger.info("Sent startup database_zip via WebSocket to {}", url);
						} else {
							logger.error("Could not send startup database_zip via WebSocket to {} (socket not ready)", url);
						}
					}

					boolean sentTranslations = sender.sendBinary("translations_zip", startupData.translations());
					if (sentTranslations) {
						logger.info("Sent startup translations_zip via WebSocket to {}", url);
					} else {
						logger.error("Could not send startup translations_zip via WebSocket to {} (socket not ready)", url);
					}

					if (startupData.flags().length > 0) {
						boolean sentFlags = sender.sendBinary("flags_zip", startupData.flags());
						if (sentFlags) {
							logger.info("Sent startup flags_zip via WebSocket to {}", url);
						} else {
							logger.error("Could not send startup flags_zip via WebSocket to {} (socket not ready)", url);
						}
					}
					sendCurrentStateToTracker(url);
				});
			}
		}
	}
}
