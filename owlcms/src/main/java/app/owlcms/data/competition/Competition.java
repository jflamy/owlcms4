/*******************************************************************************
 * Copyright © 2009-present Jean-François Lamy
 *
 * Licensed under the Non-Profit Open Software License version 3.0  ("NPOSL-3.0")
 * License text at https://opensource.org/licenses/NPOSL-3.0
 *******************************************************************************/
package app.owlcms.data.competition;

import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.util.Properties;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Collectors;

import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import javax.persistence.Cacheable;
import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.GeneratedValue;
import javax.persistence.GenerationType;
import javax.persistence.Id;
import javax.persistence.Transient;

import org.apache.commons.lang3.ObjectUtils;
import org.slf4j.LoggerFactory;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonInclude.Include;
import com.fasterxml.jackson.annotation.JsonProperty;

import app.owlcms.audit.AuditOrigin;
import app.owlcms.data.agegroup.AgeGroupRepository;
import app.owlcms.data.agegroup.AgeGroup;
import app.owlcms.data.agegroup.Championship;
import app.owlcms.data.athlete.Athlete;
import app.owlcms.data.athlete.AthleteRepository;
import app.owlcms.data.athlete.EligibleForIndividualRankingStatus;
import app.owlcms.data.athlete.Gender;
import app.owlcms.data.athleteSort.AthleteSorter;
import app.owlcms.data.athleteSort.BestAthleteRankingService;
import app.owlcms.data.athleteSort.Ranking;
import app.owlcms.data.athleteSort.RankingConfig;
import app.owlcms.data.athleteSort.WinningOrderComparator;
import app.owlcms.data.category.Category;
import app.owlcms.data.category.Participation;
import app.owlcms.data.category.ParticipationId;
import app.owlcms.data.config.Config;
import app.owlcms.data.config.FeatureSwitch;
import app.owlcms.data.config.TcrrCompliance;
import app.owlcms.data.group.Group;
import app.owlcms.data.group.GroupRepository;
import app.owlcms.data.jpa.JPAService;
import app.owlcms.data.jpa.SingletonSaves;
import app.owlcms.fieldofplay.FieldOfPlay;
import app.owlcms.i18n.Translator;
import app.owlcms.init.OwlcmsSession;
import app.owlcms.spreadsheet.PAthlete;
import app.owlcms.utils.DateTimeUtils;
import app.owlcms.utils.LoggerUtils;
import app.owlcms.utils.ResourceWalker;
import app.owlcms.utils.StartupUtils;
import ch.qos.logback.classic.Logger;

/**
 * Class Competition.
 */
@Cacheable

// must be listed in app.owlcms.data.jpa.JPAService.entityClassNames()
@Entity
@JsonIgnoreProperties(ignoreUnknown = true, value = { "hibernateLazyInitializer", "logger" })
@JsonInclude(Include.NON_NULL)
public class Competition {

	public static final int SHORT_TEAM_LENGTH = 6;
	// Athlete-timer milestones only.
	public static int athleteTimerTwoMinutes = 120000;
	public static int athleteTimerInitialWarning = 90000;
	public static int athleteTimerOneMinute = 60000;
	public static int athleteTimerFinalWarning = 30000;
	// Break-timer milestones only.
	public static int breakTimerInitialWarning = 60000;
	public static int breakTimerFinalWarning = 30000;
	// Decision and jury display durations, in milliseconds.
	public static final int DEFAULT_MINIMUM_DOWN_SIGNAL_DURATION = 1000;
	public static int minimumDownSignalDuration = DEFAULT_MINIMUM_DOWN_SIGNAL_DURATION;
	public static final int DEFAULT_DECISION_VISIBLE_DURATION = FieldOfPlay.MINIMUM_DECISION_VISIBLE_DURATION_MS;
	public static int decisionVisibleDuration = DEFAULT_DECISION_VISIBLE_DURATION;
	public static final int DEFAULT_JURY_DECISION_HOLD = 5000;
	public static int juryDecisionHold = DEFAULT_JURY_DECISION_HOLD;
	public static int juryOutcomeCardDuration = 5000;
	public static int decisionBlockHold = 20000;
	// Sound values are basenames. The server resolves .wav and the browser resolves .mp3.
	public static String athleteTimerInitialWarningSound = "initialWarning";
	public static String athleteTimerFinalWarningSound = "finalWarning";
	public static String athleteTimerTimeOverSound = "timeOver";
	public static String breakTimerInitialWarningSound = "initialWarning";
	public static String breakTimerFinalWarningSound = "finalWarning";
	public static String breakTimerTimeOverSound = "timeOver";
	private static final String ATHLETE_TIMER_TWO_MINUTES_ENV = "OWLCMS_ATHLETE_TIMER_TWO_MINUTES";
	private static final String ATHLETE_TIMER_ONE_MINUTE_ENV = "OWLCMS_ATHLETE_TIMER_ONE_MINUTE";
	private static volatile Competition competition;
	final static private Logger logger = (Logger) LoggerFactory.getLogger(Competition.class);

	/**
	 * Load timer milestone values from timing/timing.properties and environment variables.
	 * Looks first in the local override directory, then on the classpath; environment variables override file values.
	 * Falls back to the compiled-in defaults if the file is not found or a key is missing.
	 */
	public static void loadTimingConfig() {
		Properties props = new Properties();
		try (InputStream is = ResourceWalker.getFileOrResource("/timing/timing.properties")) {
			props.load(is);
		} catch (FileNotFoundException e) {
			logger.debug("timing/timing.properties not found, using compiled-in defaults");
		} catch (IOException e) {
			logger.warn("could not read timing/timing.properties: {}", e.getMessage());
		}
		applyTimingConfig(props);
	}

	/**
	 * Set the timing values from the given properties; keys that are absent or invalid keep their current value.
	 *
	 * @param props the timing properties
	 */
	public static void applyTimingConfig(Properties props) {
		int prev;
		prev = athleteTimerTwoMinutes;
		athleteTimerTwoMinutes   = parseTimingProp(props, "athleteTimerTwoMinutes",   athleteTimerTwoMinutes);
		athleteTimerTwoMinutes   = parseTimingEnv(ATHLETE_TIMER_TWO_MINUTES_ENV, athleteTimerTwoMinutes);
		if (athleteTimerTwoMinutes != prev) logger.info("timing override: athleteTimerTwoMinutes = {} ms (was {})", athleteTimerTwoMinutes, prev);

		prev = athleteTimerInitialWarning;
		athleteTimerInitialWarning = parseTimingProp(props, "athleteTimerInitialWarning", athleteTimerInitialWarning);
		if (athleteTimerInitialWarning != prev) logger.info("timing override: athleteTimerInitialWarning = {} ms (was {})", athleteTimerInitialWarning, prev);

		prev = athleteTimerOneMinute;
		athleteTimerOneMinute    = parseTimingProp(props, "athleteTimerOneMinute",    athleteTimerOneMinute);
		athleteTimerOneMinute    = parseTimingEnv(ATHLETE_TIMER_ONE_MINUTE_ENV, athleteTimerOneMinute);
		if (athleteTimerOneMinute != prev) logger.info("timing override: athleteTimerOneMinute = {} ms (was {})", athleteTimerOneMinute, prev);

		prev = athleteTimerFinalWarning;
		athleteTimerFinalWarning = parseTimingProp(props, "athleteTimerFinalWarning", athleteTimerFinalWarning);
		if (athleteTimerFinalWarning != prev) logger.info("timing override: athleteTimerFinalWarning = {} ms (was {})", athleteTimerFinalWarning, prev);

		prev = breakTimerInitialWarning;
		breakTimerInitialWarning = parseTimingProp(props, "breakTimerInitialWarning", breakTimerInitialWarning);
		if (breakTimerInitialWarning != prev) logger.info("timing override: breakTimerInitialWarning = {} ms (was {})", breakTimerInitialWarning, prev);

		prev = breakTimerFinalWarning;
		breakTimerFinalWarning = parseTimingProp(props, "breakTimerFinalWarning", breakTimerFinalWarning);
		if (breakTimerFinalWarning != prev) logger.info("timing override: breakTimerFinalWarning = {} ms (was {})", breakTimerFinalWarning, prev);

		prev = decisionVisibleDuration;
		decisionVisibleDuration = parseClampedTimingProp(props, "decisionVisibleDuration", decisionVisibleDuration,
		        FieldOfPlay.MINIMUM_DECISION_VISIBLE_DURATION_MS, null);
		if (decisionVisibleDuration != prev) {
			logger.info("timing override: decisionVisibleDuration = {} ms (was {})", decisionVisibleDuration, prev);
		}

		prev = minimumDownSignalDuration;
		minimumDownSignalDuration = parseClampedTimingProp(props, "minimumDownSignalDuration",
		        minimumDownSignalDuration, 0, FieldOfPlay.MAXIMUM_DOWN_SIGNAL_VISIBLE_MS);
		if (minimumDownSignalDuration != prev) {
			logger.info("timing override: minimumDownSignalDuration = {} ms (was {})", minimumDownSignalDuration,
			        prev);
		}

		prev = juryDecisionHold;
		juryDecisionHold = parseTimingProp(props, "juryDecisionHold", DEFAULT_JURY_DECISION_HOLD);
		if (juryDecisionHold != prev) {
			logger.info("timing override: juryDecisionHold = {} ms (was {})", juryDecisionHold, prev);
		}

		prev = juryOutcomeCardDuration;
		juryOutcomeCardDuration = parseTimingProp(props, "juryOutcomeCardDuration", juryOutcomeCardDuration);
		if (juryOutcomeCardDuration != prev) {
			logger.info("timing override: juryOutcomeCardDuration = {} ms (was {})", juryOutcomeCardDuration, prev);
		}

		prev = decisionBlockHold;
		decisionBlockHold = parseTimingProp(props, "decisionBlockHold", decisionBlockHold);
		if (decisionBlockHold != prev) {
			logger.info("timing override: decisionBlockHold = {} ms (was {})", decisionBlockHold, prev);
		}

		String prevSound = athleteTimerInitialWarningSound;
		athleteTimerInitialWarningSound = parseTimingSoundProp(props, "athleteTimerInitialWarningSound", athleteTimerInitialWarningSound);
		if (!Objects.equals(athleteTimerInitialWarningSound, prevSound)) logger.info("timing override: athleteTimerInitialWarningSound = {} (was {})", athleteTimerInitialWarningSound, prevSound);

		prevSound = athleteTimerFinalWarningSound;
		athleteTimerFinalWarningSound = parseTimingSoundProp(props, "athleteTimerFinalWarningSound", athleteTimerFinalWarningSound);
		if (!Objects.equals(athleteTimerFinalWarningSound, prevSound)) logger.info("timing override: athleteTimerFinalWarningSound = {} (was {})", athleteTimerFinalWarningSound, prevSound);

		prevSound = athleteTimerTimeOverSound;
		athleteTimerTimeOverSound = parseTimingSoundProp(props, "athleteTimerTimeOverSound", athleteTimerTimeOverSound);
		if (!Objects.equals(athleteTimerTimeOverSound, prevSound)) logger.info("timing override: athleteTimerTimeOverSound = {} (was {})", athleteTimerTimeOverSound, prevSound);

		prevSound = breakTimerInitialWarningSound;
		breakTimerInitialWarningSound = parseTimingSoundProp(props, "breakTimerInitialWarningSound", breakTimerInitialWarningSound);
		if (!Objects.equals(breakTimerInitialWarningSound, prevSound)) logger.info("timing override: breakTimerInitialWarningSound = {} (was {})", breakTimerInitialWarningSound, prevSound);

		prevSound = breakTimerFinalWarningSound;
		breakTimerFinalWarningSound = parseTimingSoundProp(props, "breakTimerFinalWarningSound", breakTimerFinalWarningSound);
		if (!Objects.equals(breakTimerFinalWarningSound, prevSound)) logger.info("timing override: breakTimerFinalWarningSound = {} (was {})", breakTimerFinalWarningSound, prevSound);

		prevSound = breakTimerTimeOverSound;
		breakTimerTimeOverSound = parseTimingSoundProp(props, "breakTimerTimeOverSound", breakTimerTimeOverSound);
		if (!Objects.equals(breakTimerTimeOverSound, prevSound)) logger.info("timing override: breakTimerTimeOverSound = {} (was {})", breakTimerTimeOverSound, prevSound);
	}

	private static int parseTimingProp(Properties props, String key, int defaultValue) {
		String v = props.getProperty(key);
		if (v == null) {
			return defaultValue;
		}
		try {
			return Integer.parseInt(v.trim());
		} catch (NumberFormatException e) {
			logger.warn("timing.properties: invalid value for {} = '{}', using default {}", key, v, defaultValue);
			return defaultValue;
		}
	}

	private static int parseClampedTimingProp(Properties props, String key, int defaultValue, int minimum,
	        Integer maximum) {
		int value = parseTimingProp(props, key, defaultValue);
		int clamped = Math.max(minimum, value);
		if (maximum != null) {
			clamped = Math.min(clamped, maximum);
		}
		if (clamped != value) {
			String range = maximum == null ? minimum + " or more" : minimum + ".." + maximum;
			logger.warn("timing.properties: value for {} = {} is outside the allowed range {}; using {}",
			        key, value, range, clamped);
		}
		return clamped;
	}

	private static int parseTimingEnv(String envVar, int defaultValue) {
		String v = System.getenv(envVar);
		if (v == null) {
			return defaultValue;
		}
		try {
			return Integer.parseInt(v.trim());
		} catch (NumberFormatException e) {
			logger.warn("environment: invalid value for {} = '{}', using default {}", envVar, v, defaultValue);
			return defaultValue;
		}
	}

	private static String parseTimingSoundProp(Properties props, String key, String defaultValue) {
		String v = props.getProperty(key);
		if (v == null) {
			return defaultValue;
		}
		String trimmed = v.trim();
		if (trimmed.isBlank()) {
			logger.warn("timing.properties: blank value for {} = '{}', using default {}", key, v, defaultValue);
			return defaultValue;
		}
		return normalizeTimingSoundName(trimmed);
	}

	private static String normalizeTimingSoundName(String soundName) {
		String lowerCase = soundName.toLowerCase(Locale.ROOT);
		if (lowerCase.endsWith(".wav") || lowerCase.endsWith(".mp3")) {
			return soundName.substring(0, soundName.lastIndexOf('.'));
		}
		return soundName;
	}

	public static void debugRanks(String label, Athlete a) {
		logger./**/warn("{} {} {} {} {} {}", label, System.identityHashCode(a), a.getId(), a.getShortName(),
		        a.getTotalRank(), a.getCategory(), a.getParticipations().size());
	}

	@SuppressWarnings("unused")
	public static void dumpAthlete(String string, Athlete a) {
		logger./**/debug("{} id={} {} {} S={} C={} T={}", string, a.getId(), a.getAbbreviatedName(), System.identityHashCode(a), a.getBestSnatch(),
		        a.getBestCleanJerk(),
		        a.getTotal());
		for (Participation p : a.getParticipations()) {
			logger./**/warn("    {} S{} C{} T{} Sc{} {}", p.getCategory(), p.getSnatchRank(), p.getCleanJerkRank(), p.getTotalRank(), p.getCategoryScoreRank(),
			        System.identityHashCode(p));
		}
	}

	/**
	 * Gets the current.
	 *
	 * @return the current
	 */
	public static Competition getCurrent() {
		if (competition == null) {
			competition = CompetitionRepository.findAll().get(0);
			// Initialize RankingConfig from persisted settings on first load
			competition.initializeRankingConfig();
		}
		return competition;
	}

	public static void setCurrent(Competition c) {
		competition = c;
		if (c != null) {
			// Initialize RankingConfig when competition is explicitly set
			c.initializeRankingConfig();
		}
	}

	public static void syncCurrentAfterMigration(Competition migratedCompetition) {
		if (competition != null && migratedCompetition != null
		        && Objects.equals(competition.getId(), migratedCompetition.getId())) {
			competition.copyMigrationStateFrom(migratedCompetition);
		}
	}

	public static void splitByGender(List<Athlete> athletes, List<Athlete> sortedMen, List<Athlete> sortedWomen) {
		for (Athlete l : athletes) {
			Gender gender = l.getGender();
			if (Gender.M == gender) {
				sortedMen.add(l);
			} else if (Gender.F == gender) {
				sortedWomen.add(l);
			} else {
				// throw new RuntimeException("gender is " + gender);
			}
		}
	}

	public static void splitPByGender(List<Athlete> athletes, List<Athlete> men, List<Athlete> women) {
		for (Athlete l : athletes) {
			Gender gender = l.getGender();
			if (Gender.M == gender) {
				men.add(l);
			} else if (Gender.F == gender) {
				women.add(l);
			} else {
				// throw new RuntimeException("gender is " + gender);
			}
		}
	}

	public static void splitPTeamMembersByGender(List<Athlete> athletes, List<Athlete> men, List<Athlete> women) {
		for (Athlete l : athletes) {
			if (!l.isTeamMember()) {
				continue;
			}
			Gender gender = l.getGender();
			if (Gender.M == gender) {
				men.add(l);
			} else if (Gender.F == gender) {
				women.add(l);
			} else {
				// throw new RuntimeException("gender is " + gender);
			}
		}
	}

	@Id
	@GeneratedValue(strategy = GenerationType.AUTO)
	Long id;
	private String ageGroupsFileName;
	/**
	 * announcer sees decisions as they are made by referee.
	 */
	@Column(columnDefinition = "boolean default true")
	private boolean announcerLiveDecisions = true;
	private String cardsTemplateFileName;
	private String athleteCredentialsTemplateFileName;
	private String toCredentialsTemplateFileName;
	private String coachCredentialsTemplateFileName;
	private String competitionCity;
	@Column(name = "isoCompetitionDate", length = 10)
	private LocalDate competitionDate = null;
	@Column(name = "isoCompetitionEndDate", length = 10)
	private LocalDate competitionEndDate = null;
	private String competitionName;
	private String competitionOrganizer;
	private String competitionSite;
	/**
	 * enable overriding total for kids categories with bonus points
	 */
	@Column(columnDefinition = "boolean default false")
	private boolean customScore = false;
	private boolean enforce20kgRule;
	private String federation;
	private String federationAddress;
	private String federationEMail = "";
	private String federationWebSite;
	private String finalPackageTemplateFileName;
	/**
	 * In a mixed group, call all female lifters then all male lifters
	 */
	@Column(columnDefinition = "boolean default false")
	private boolean genderOrder;
	/* in a round-robin competition, use lot number instead of ascending weight */
	@Column(columnDefinition = "boolean default false")
	private boolean fixedOrder;
	private String juryTemplateFileName;
	private boolean masters;
	/**
	 * Add W75 and W80+ masters categories
	 */
	@Column(columnDefinition = "boolean default false")
	private boolean mastersGenderEquality = false;
	@Transient
	@JsonIgnore
	private HashMap<Group, TreeMap<String, List<Athlete>>> medalsByGroup;
	private String medalScheduleTemplateFileName;
	private String medalsTemplateFileName;
	/* this is really "keep best n results", backward compatibility with database exports */
	@Column(name = "mensTeamSize", columnDefinition = "integer default 8")
	@JsonProperty("mensTeamSize")
	private Integer mensBestN = 8;
	/* Legacy explicit mixed-membership roster size; keep the JSON/database name for compatibility. */
	@Column(name = "mixedTeamSize", columnDefinition = "integer default 8")
	@JsonProperty("mixedTeamSize")
	private Integer mixedBestN = 8;
	@Column(columnDefinition = "integer default 8")
	private Integer maxTeamSize = 8;
	@Column(columnDefinition = "integer default 2")
	private Integer maxPerCategory = 2;
	private String protocolTemplateFileName;
	private String resultsTemplateFileName;
	private String introductionTemplateFileName;
	@Transient
	@JsonIgnore
	private boolean rankingsInvalid = true;
	@Column(name = "refdelay", columnDefinition = "integer default 1500")
	private int refereeWakeUpDelay = 1500;
	@Transient
	private HashMap<String, Object> reportingBeans = new HashMap<>();
	/**
	 * All first lifts, then all second lifts, then all third lifts, etc. Can be combined with genderOrder as well.
	 */
	@Column(columnDefinition = "boolean default false")
	private boolean roundRobinOrder;
	@Column(columnDefinition = "boolean default false")
	private boolean snatchCJTotalMedals = false;
	// private String startingWeightsSheetTemplateFileName;
	private String weighInFormTemplateFileName;
	private String emptyProtocolTemplateFileName;
	private String startListTemplateFileName;
	private String scheduleTemplateFileName;
	/**
	 * Do not require month and day for birth.
	 */
	@Column(columnDefinition = "boolean default false")
	private boolean useBirthYear = false;
	/**
	 * Do not require month and day for birth.
	 */
	@Column(columnDefinition = "boolean default true")
	private boolean automaticCJBreak = true;
	/**
	 * Idiosyncratic rule in Québec federation computes best lifter using Sinclair at body weight boundary.
	 */
	@Column(columnDefinition = "boolean default false")
	private boolean useCategorySinclair = false;
	@Column(columnDefinition = "integer default 2024")
	private int sinclairYear = 2024;
	/**
	 * For traditional competitions that have lower body weight comes out first. Tie breaker for identical Sinclair.
	 */
	@Column(columnDefinition = "boolean default false")
	private boolean useOldBodyWeightTieBreak = false;
	/**
	 * Obsolete. We no longer infer categories.
	 */
	@Column(columnDefinition = "boolean default false")
	@Deprecated
	private boolean useRegistrationCategory = false;
	/* this is really "keep best n results", backward compatibility with database exports */
	@Column(name = "womensTeamSize", columnDefinition = "integer default 8")
	@JsonProperty("womensTeamSize")
	private Integer womensBestN = 8;
	@Column(columnDefinition = "integer default 28")
	private Integer teamPoints1st = 28;
	@Column(columnDefinition = "integer default 25")
	private Integer teamPoints2nd = 25;
	@Column(columnDefinition = "integer default 23")
	private Integer teamPoints3rd = 23;
	@Column(columnDefinition = "boolean default false")
	private boolean sinclairMeet;
	@Column(columnDefinition = "integer default 0")
	private Integer jurySize = 0;
	// exclusive bound: the form displays longerBreakMax - 1 ("X athletes or fewer")
	@Column(columnDefinition = "integer default 7")
	private Integer longerBreakMax = 7;
	@Column(columnDefinition = "integer default 10")
	private Integer longerBreakDuration = 10;
	@Column(columnDefinition = "integer default 9")
	private Integer shorterBreakMin = 9;
	@Column(columnDefinition = "integer default 10")
	private Integer shorterBreakDuration = 10;
	@Transient
	@JsonIgnore
	private boolean simulation;
	private String categoriesListTemplateFileName;
	private String bodyWeightListTemplateFileName;
	private String officialsListTemplateFileName;
	private String teamsListTemplateFileName;
	private String teamResultsTemplateFileName;
	private String recordOrder;
	private Ranking scoringSystem;
	/**
	 * Once true, the championship template is the single source of truth for the
	 * championship/medal/team default values; the legacy columns above are wiped and
	 * the value accessors delegate to the template. Value setters throw once migrated.
	 */
	@Column(columnDefinition = "boolean default false")
	private boolean migrated = false;
	@Column(columnDefinition = "boolean default false")
	private boolean displayScores = false;
	@Column(columnDefinition = "boolean default false")
	private boolean displayScoreRanks;
	private String checkInTemplateFileName;
	@Column(columnDefinition = "boolean default false")
	private boolean displayByAgeGroup;
	/**
	 * No longer used: no jury decision waits for the Speaker. Kept so that the database column and existing exports
	 * still load.
	 */
	@Deprecated
	@Column(columnDefinition = "boolean default true")
	private boolean announcerControlledJuryDecision = true;
	@Column(columnDefinition = "boolean default false")
	private boolean videoPlaybackTechnology = false;
	private String currentRecordsTemplateFileName;
	/**
	 * JSON array of Ranking enum names that are enabled (shouldCompute=true).
	 * Exported/imported in both v1 and v2 formats.
	 */
	@Column(columnDefinition = "text")
	private String enabledRankings;
	@Column(columnDefinition = "text")
	private String teamScheduleColumnOrder;

	public String getAthleteCredentialsTemplateFileName() {
		return athleteCredentialsTemplateFileName;
	}

	public void setAthleteCredentialsTemplateFileName(String athleteCredentialsTemplateFileName) {
		this.athleteCredentialsTemplateFileName = athleteCredentialsTemplateFileName;
	}

	public String getToCredentialsTemplateFileName() {
		return toCredentialsTemplateFileName;
	}

	public void setToCredentialsTemplateFileName(String toCredentialsTemplateFileName) {
		this.toCredentialsTemplateFileName = toCredentialsTemplateFileName;
	}

	public String getCoachCredentialsTemplateFileName() {
		return coachCredentialsTemplateFileName;
	}

	public void setCoachCredentialsTemplateFileName(String coachCredentialsTemplateFileName) {
		this.coachCredentialsTemplateFileName = coachCredentialsTemplateFileName;
	}
	@Column(columnDefinition = "boolean default false")
	private boolean masters20kg = false;
	private String technicalOfficialsTemplateFileName;
	@Column(columnDefinition = "boolean default true")
	private boolean imwa = true;
	@Column(columnDefinition = "boolean default false")
	private Boolean deduct250g = false;
	@Column(columnDefinition = "boolean default false")
	private boolean manualStartNumbers = false;
	@Column(columnDefinition = "boolean default true")
	private boolean hideEmptyChampionships = true;

	/** Stale-save check: time of the last save of this row (epoch ms). Never exported. */
	@JsonIgnore
	private Long lastSavedAt;
	/** Stale-save check: who made the last save of this row. Never exported. */
	@JsonIgnore
	private String lastSavedBy;

	public Competition() {
		this.medalsByGroup = new HashMap<>();
	}

	/** When the stored row was last saved (epoch milliseconds); null if never saved since this check exists. */
	@JsonIgnore
	public Long getLastSavedAt() {
		return this.lastSavedAt;
	}

	/** Who made the last save of the stored row. */
	@JsonIgnore
	public String getLastSavedBy() {
		return this.lastSavedBy;
	}

	/**
	 * Marks this instance as saved now. Persistence use only (repository, import, migrations).
	 *
	 * @param previous the stamp of the row being replaced, null if none
	 */
	public void stamp(AuditOrigin origin, Long previous) {
		this.lastSavedAt = SingletonSaves.nextStamp(previous);
		this.lastSavedBy = SingletonSaves.savedByLabel(origin);
	}

	/** Copies the state that lives only in memory from the instance this one replaces. */
	void copyRuntimeStateFrom(Competition source) {
		if (source == null || source == this) {
			return;
		}
		this.simulation = source.simulation;
		this.rankingsInvalid = source.rankingsInvalid;
	}

	/** The published instance, without loading it. */
	static Competition peekCurrent() {
		return competition;
	}

	/**
	 * @param g a group
	 * @return for each category represented in group g where all athletes have lifted, the medals
	 */
	public TreeMap<String, List<Athlete>> computeMedals(Group g) {
		return computeMedals(null, g);
	}

	public TreeMap<String, List<Athlete>> computeMedals(FieldOfPlay fop, Group g) {
		List<Athlete> rankedAthletes = AthleteRepository.findAthletesForGlobalRanking(g, false);
		// Trace the IDs of the ranked athletes
		logger.trace("{}computeMedals rankedAthletes IDs: {}", FieldOfPlay.getLoggingName(fop),
		        rankedAthletes == null ? null : rankedAthletes.stream().map(a -> a.getId()).toList());
		var medals = computeMedals(fop, g, rankedAthletes);
		logger.debug("{}ranked athletes for group {} {}", FieldOfPlay.getLoggingName(fop), g, rankedAthletes.size());// rankedAthletes.stream().map(a -> a.getLastName()).toList());
		return medals;
	}

	/**
	 * @param g
	 * @param rankedAthletes athletes participating in the group, plus athletes in the same category that have yet to compete
	 * @return for each category, medal-winnning athletes in snatch, clean & jerk and total.
	 */
	public TreeMap<String, List<Athlete>> computeMedals(Group g, List<Athlete> rankedAthletes) {
		return computeMedals(null, g, rankedAthletes);
	}

	public TreeMap<String, List<Athlete>> computeMedals(FieldOfPlay fop, Group g, List<Athlete> rankedAthletes) {
		if (g == null) {
			return new TreeMap<>();
		}
		if (this.medalsByGroup == null) {
			logger.error("no initialization !?");
			this.medalsByGroup = new HashMap<>();
		}
		if (rankedAthletes == null || rankedAthletes.size() == 0) {
			TreeMap<String, List<Athlete>> medalsPerCategory = new TreeMap<>();
			this.medalsByGroup.put(g, medalsPerCategory);
			return medalsPerCategory;
		}

		TreeMap<String, List<Athlete>> groupMedalsByCategory = computeMedalsByCategory(fop, rankedAthletes);
		this.medalsByGroup.put(g, groupMedalsByCategory);
		return groupMedalsByCategory;
	}

	public TreeMap<String, List<Athlete>> computeMedalsByCategory(List<Athlete> rankedAthletes) {
		return computeMedalsByCategory(null, rankedAthletes);
	}

	public TreeMap<String, List<Athlete>> computeMedalsByCategory(FieldOfPlay fop, List<Athlete> rankedAthletes) {
		return computeMedalsByCategory(fop, rankedAthletes, true);
	}

	private TreeMap<String, List<Athlete>> computeMedalsByCategory(FieldOfPlay fop, List<Athlete> rankedAthletes,
	        boolean save) {
		// logger.debug("computeMedalsByCategory athletes {}\n{}", rankedAthletes.size(), LoggerUtils.stackTrace());
		var before = System.currentTimeMillis();

		// pre-group participations by category once (TreeMap uses Category.compareTo which matches sameAs)
		Map<Category, List<Athlete>> pAthletesByCategory = new TreeMap<>();
		for (Athlete a : rankedAthletes) {
			Set<Category> seenForAthlete = new TreeSet<>();
			for (Participation p : a.getParticipations()) {
				Category c = p.getCategory();
				if (c == null || c.getAgeGroup() == null) {
					continue;
				}
				if (seenForAthlete.add(c)) {
					pAthletesByCategory.computeIfAbsent(c, k -> new ArrayList<>()).add(new PAthlete(p));
				}
			}
		}

		TreeMap<String, List<Athlete>> medalsByCategory = new TreeMap<>();

		// iterate over the categories that have at least one athlete
		for (Map.Entry<Category, List<Athlete>> entry : pAthletesByCategory.entrySet()) {
			Category category = entry.getKey();
			List<Athlete> currentCategoryPAthletes = entry.getValue();

			// logger.debug("category {} members {}", category, currentCategoryPAthletes.stream().map(a2 -> a2.getAbbreviatedName()).toList());

			/*
			 * when the last parameter "save" is true, AthleteSorter.updateEligibleCategoryRanks fetches the full athlete with all its participations from the
			 * database and updates the participation that matches the category being ranked. We want the medalists to be the PAthlete wrapper that contains
			 * just the participation for the medal category. For sorting to work, we need to pass the PAthlete wrapper so the values for the current category
			 * are the only ones available.
			 *
			 * All variables with a P are PAthletes with a single participation to the current category.
			 *
			 */
			List<Athlete> snatchPLeaders = null;
			List<Athlete> cjPLeaders = null;
			List<Athlete> updatedAthletes = null;

			snatchPLeaders = AthleteSorter.resultsOrderCopy(currentCategoryPAthletes, Ranking.SNATCH);
			updatedAthletes = AthleteSorter.updateEligibleCategoryRanks(snatchPLeaders, Ranking.SNATCH, category);

			cjPLeaders = AthleteSorter.resultsOrderCopy(updatedAthletes, Ranking.CLEANJERK);
			updatedAthletes = AthleteSorter.updateEligibleCategoryRanks(cjPLeaders, Ranking.CLEANJERK, category);

			for (Athlete categoryAthlete : currentCategoryPAthletes) {
				Participation participation = categoryAthlete.getMainRankings();
				if (participation != null) {
					participation.setCategoryScoreKgDelta(0);
					participation.setCategoryScoreKgTop(0);
				}
				if (categoryAthlete instanceof PAthlete pAthlete) {
					Participation original = pAthlete._getOriginalParticipation();
					if (original != null) {
						original.setCategoryScoreKgDelta(0);
						original.setCategoryScoreKgTop(0);
					}
				}
			}

			List<Athlete> pMedalists;

			if (category.getAgeGroup() != null && category.getAgeGroup().getComputedScoringSystem() == Ranking.TOTAL) {
				//logger.debug("[TOTAL] Updating TOTAL and CATEGORY_SCORE ranks for category {}", category.getCode());
				List<Athlete> totalSorted = AthleteSorter.resultsOrderCopy(updatedAthletes, Ranking.TOTAL);
				List<Athlete> totalPLeaders = totalSorted.stream()
				        .filter(a -> a.getTotal() > 0 && a.isEligibleForIndividualRanking())
				        .collect(Collectors.toList());
				List<Athlete> notPFinished = totalSorted.stream()
				        .filter(a -> a.isEligibleForIndividualRanking() && a.getActuallyAttemptedLifts() < 6)
				        .collect(Collectors.toList());

				WinningOrderComparator comparator = new WinningOrderComparator(Ranking.TOTAL, true);
				var mSet = new TreeSet<>(comparator);
				mSet.addAll(totalPLeaders);
				// filter snatch/CJ leaders for eligibility when used as bomb-out fallback for TOTAL ranking
				// (individual lift medals are computed earlier without this filter)
				mSet.addAll(cjPLeaders.stream().filter(Athlete::isEligibleForIndividualRanking).toList());
				mSet.addAll(snatchPLeaders.stream().filter(Athlete::isEligibleForIndividualRanking).toList());
				mSet.addAll(notPFinished); // for interim results
				pMedalists = new ArrayList<>(mSet);

				updatedAthletes = AthleteSorter.updateEligibleCategoryRanks(new ArrayList<>(pMedalists), Ranking.TOTAL, category);
				//logger.debug("[TOTAL] After updateEligibleCategoryRanks (TOTAL), athletes: {}",
				//        updatedAthletes.stream().map(Athlete::getAbbreviatedName).toList());
				// update CATEGORY_SCORE rankings same as TOTAL.
				updatedAthletes = AthleteSorter.updateEligibleCategoryRanks(new ArrayList<>(updatedAthletes), Ranking.CATEGORY_SCORE, category);
				//logger.debug("[CATEGORY_SCORE] After updateEligibleCategoryRanks (CATEGORY_SCORE), athletes: {}",
				//        updatedAthletes.stream().map(a -> a.getAbbreviatedName() + ": rank=" + a.getCategoryScoreRank()).toList());

				// for (Athlete a : updatedAthletes) {
				// 	dumpAthlete(category.getCode(), a);
				// }

				List<Athlete> updatedPAthletes = getPAthletes(category, updatedAthletes, false);
				medalsByCategory.put(category.getCode(), updatedPAthletes);
			} else {
				//logger.debug("[CATEGORY_SCORE] Updating CATEGORY_SCORE and TOTAL ranks for category {}", category.getCode());
				List<Athlete> scoreSorted = AthleteSorter.resultsOrderCopy(currentCategoryPAthletes, Ranking.CATEGORY_SCORE);
				List<Athlete> scorePLeaders = scoreSorted.stream()
				        .filter(a -> a.getTotal() > 0 && a.isEligibleForIndividualRanking())
				        .collect(Collectors.toList());
				List<Athlete> notPFinished = scoreSorted.stream()
				        .filter(a -> a.isEligibleForIndividualRanking() && a.getActuallyAttemptedLifts() < 6)
				        .collect(Collectors.toList());
				WinningOrderComparator comparator = new WinningOrderComparator(Ranking.CATEGORY_SCORE, true);

				var mSet = new TreeSet<>(comparator);
				mSet.addAll(scorePLeaders);
				mSet.addAll(notPFinished);
				pMedalists = new ArrayList<>(mSet);
				pMedalists.sort(new WinningOrderComparator(Ranking.TOTAL, true));
				updatedAthletes = AthleteSorter.updateEligibleCategoryRanks(new ArrayList<>(pMedalists), Ranking.TOTAL, category);
				//logger.debug("[CATEGORY_SCORE] After updateEligibleCategoryRanks (TOTAL), athletes: {}",
				//        updatedAthletes.stream().map(Athlete::getAbbreviatedName).toList());
				updatedAthletes.sort(comparator);
				updatedAthletes = AthleteSorter.updateEligibleCategoryRanks(new ArrayList<>(updatedAthletes), Ranking.CATEGORY_SCORE, category);
				//logger.debug("[CATEGORY_SCORE] After updateEligibleCategoryRanks (CATEGORY_SCORE), athletes: {}",
				//        updatedAthletes.stream().map(a -> a.getAbbreviatedName() + ": rank=" + a.getCategoryScoreRank()).toList());
				List<Athlete> updatedPAthletes = getPAthletes(category, updatedAthletes, false);

				// for (Athlete a : updatedAthletes) {
				// 	dumpAthlete(category.getCode(), a);
				// }

				medalsByCategory.put(category.getCode(), updatedPAthletes);
			}

			// logger./**/warn("medalists for {}", category);
			clearRanksForCategoryOutOfCompetition(currentCategoryPAthletes, category);
		}
		logger.info("{}computeMedalsByCategory nbAthletes={} categories={} time={}ms", FieldOfPlay.getLoggingName(fop),
		        rankedAthletes.size(), pAthletesByCategory.size(), System.currentTimeMillis() - before);
		if (save) {
			saveAthletes(fop, rankedAthletes);
		}
		return medalsByCategory;
	}

	private void clearRanksForCategoryOutOfCompetition(List<Athlete> categoryAthletes, Category category) {
		for (Athlete categoryAthlete : categoryAthletes) {
			EligibleForIndividualRankingStatus status = AthleteSorter.getEffectiveIndividualEligibilityStatus(categoryAthlete, category);
			if (status == EligibleForIndividualRankingStatus.ELIGIBLE) {
				continue;
			}
			Participation participation = categoryAthlete.getMainRankings();
			clearCategoryRanks(participation, status);
			if (categoryAthlete instanceof PAthlete) {
				Participation originalParticipation = ((PAthlete) categoryAthlete)._getOriginalParticipation();
				if (originalParticipation != participation) {
					clearCategoryRanks(originalParticipation, status);
				}
			}
		}
	}

	private void clearCategoryRanks(Participation participation, EligibleForIndividualRankingStatus status) {
		if (participation == null) {
			return;
		}
		if (status.isInsufficientTotal()) {
			int rank = status == EligibleForIndividualRankingStatus.DNF_NO_TOTAL ? 0 : -1;
			participation.setTotalRank(rank);
			participation.setCategoryScoreRank(rank);
			participation.setCategoryScoreKgDelta(0);
			participation.setCategoryScoreKgTop(0);
			participation.setCustomRank(rank);
			return;
		}
		participation.setSnatchRank(-1);
		participation.setCleanJerkRank(-1);
		participation.setTotalRank(-1);
		participation.setCategoryScoreRank(-1);
		participation.setCategoryScoreKgDelta(0);
		participation.setCategoryScoreKgTop(0);
		participation.setCustomRank(-1);
	}

	/*
	 * Used by ResultsMedals
	 *
	 * @param category
	 *
	 * @return
	 */
	public List<Athlete> computeMedalsForCategory(Category category) {
		return computeMedalsForCategory(null, category);
	}

	public List<Athlete> computeMedalsForCategory(FieldOfPlay fop, Category category) {
		// brute force - reuse what works
		List<Athlete> rankedAthletes = AthleteRepository.findAthletesForGlobalRanking(null, false);
		List<Athlete> treeSet = computeMedalsByCategory(fop, rankedAthletes).get(category.getCode());
		// logger.trace("computeMedalsForCategory {}",treeSet);
		return treeSet;
	}

	synchronized public HashMap<String, Object> computeReportingInfo() {
		List<Athlete> athletes = AgeGroupRepository.allWeighedInPAthletesForAgeGroupAgeDivision(null, null);
		doComputeReportingInfo(true, athletes, (String) null, null);
		return this.reportingBeans;
	}

	synchronized public HashMap<String, Object> computeReportingInfo(String ageGroupPrefix, Championship ad) {
		long t0 = System.currentTimeMillis();
		// this is where we will look for the athletes that have not lifted yet when computing medals
		List<Athlete> allPAthletes = AgeGroupRepository.allPAthletesForAgeGroupAgeDivision(ageGroupPrefix, ad);
		// remove people not in a session, they withdrew, possibly after weighing in.
		allPAthletes = allPAthletes.stream().filter(a -> a.getGroup() != null).collect(Collectors.toList());

		// these are all the weighed in athletes that will be potentially earning a a medal.
		// we filter the big list so we don't hit the database again.
		List<Athlete> weighedInAthletes = allPAthletes.stream()
		        .filter(a -> a.getBodyWeight() != null && a.getBodyWeight() > 0.1).collect(Collectors.toList());
		long t1 = System.currentTimeMillis();

		doComputeReportingInfo(true, weighedInAthletes, ageGroupPrefix, ad);
		long t2 = System.currentTimeMillis();
		AthleteSorter.resultsOrder(allPAthletes, Ranking.TOTAL, false);
		this.reportingBeans.put("allPAthletes", allPAthletes);
		long t3 = System.currentTimeMillis();
		logger.info("computeReportingInfo ag={} champ={} all={} weighedIn={} fetch={}ms doCompute={}ms allSort={}ms total={}ms",
		        ageGroupPrefix, ad != null ? ad.getName() : null, allPAthletes.size(), weighedInAthletes.size(),
		        t1 - t0, t2 - t1, t3 - t2, t3 - t0);

		return this.reportingBeans;
	}




	@Override
	public boolean equals(Object obj) {
		if (this == obj) {
			return true;
		}
		if ((obj == null) || (getClass() != obj.getClass())) {
			return false;
		}
		Competition other = (Competition) obj;
		return this.id != null && this.id.equals(other.getId());
	}

	public String getAgeGroupsFileName() {
		return this.ageGroupsFileName;
	}

	public String getBodyWeightListTemplateFileName() {
		return this.bodyWeightListTemplateFileName;
	}

	/**
	 * @return the cardsTemplateFileName
	 */
	public String getCardsTemplateFileName() {
		return this.cardsTemplateFileName;
	}

	public String getCategoriesListTemplateFileName() {
		return this.categoriesListTemplateFileName;
	}

	/**
	 * @return the startListTemplateFileName
	 */
	public String getCheckInTemplateFileName() {
		return this.checkInTemplateFileName;
	}

	/**
	 * Gets the competition city.
	 *
	 * @return the competition city
	 */
	public String getCompetitionCity() {
		return this.competitionCity;
	}

	/**
	 * Gets the competition date.
	 *
	 * @return the competition date
	 */
	public LocalDate getCompetitionDate() {
		return this.competitionDate;
	}

	@JsonIgnore
	public Date getCompetitionDateAsDate() {
		return DateTimeUtils.dateFromLocalDate(this.competitionDate);
	}

	/**
	 * Gets the competition name.
	 *
	 * @return the competition name
	 */
	public String getCompetitionName() {
		return this.competitionName;
	}

	/**
	 * Gets the competition organizer.
	 *
	 * @return the competition organizer
	 */
	public String getCompetitionOrganizer() {
		return this.competitionOrganizer;
	}

	/**
	 * Gets the competition site.
	 *
	 * @return the competition site
	 */
	public String getCompetitionSite() {
		return this.competitionSite;
	}

	@JsonIgnore
	public String getComputedCardsTemplateFileName() {
		// logger.trace("getComputedCardsTemplateFileName {}",cardsTemplateFileName);
		if (this.cardsTemplateFileName == null) {
			return "IWF-A4.xls";
		}
		return this.cardsTemplateFileName;
	}

	@JsonIgnore
	public String getComputedCategoriesListTemplateFileName() {
		if (this.categoriesListTemplateFileName == null) {
			return "Categories-A4.xls";
		}
		return this.categoriesListTemplateFileName;
	}

	@JsonIgnore
	public String getComputedCurrentRecordsTemplateFileName() {
		if (this.currentRecordsTemplateFileName == null) {
			return "display_groups.xlsx";
		}
		return this.currentRecordsTemplateFileName;
	}

	/**
	 * Gets the result template file name.
	 *
	 * @return the result template file name
	 * @throws IOException Signals that an I/O exception has occurred.
	 */
	public String getComputedFinalPackageTemplateFileName() {
		if (this.finalPackageTemplateFileName == null) {
			return "Total-A4.xls";
		} else {
			return this.finalPackageTemplateFileName;
		}
	}

	@JsonIgnore
	public String getComputedJuryTemplateFileName() {
		if (this.juryTemplateFileName == null) {
			return "JurySheetTemplate.xls";
		}
		return this.juryTemplateFileName;
	}

	@JsonIgnore
	public String getComputedMedalScheduleTemplateFileName() {
		if (this.medalScheduleTemplateFileName == null) {
			return "MedalSchedule-A4.xls";
		}
		return this.medalScheduleTemplateFileName;
	}

	/**
	 * Gets the protocol file name.
	 *
	 * @return the protocol file name
	 * @throws IOException Signals that an I/O exception has occurred.
	 */
	@JsonIgnore
	public String getComputedMedalsTemplateFileName() {
		if (getMedalsTemplateFileName() == null) {
			return "Medals-A4.xls";
		} else {
			return getMedalsTemplateFileName();
		}
	}

	@JsonIgnore
	public String getComputedOfficialsListTemplateFileName() {
		if (this.officialsListTemplateFileName == null) {
			return "Officials-A4.xls";
		}
		return this.officialsListTemplateFileName;
	}

	/**
	 * Gets the protocol file name.
	 *
	 * @return the protocol file name
	 * @throws IOException Signals that an I/O exception has occurred.
	 */
	@JsonIgnore
	public String getComputedProtocolTemplateFileName() {
		if (getProtocolTemplateFileName() == null) {
			return "Protocol-A4.xls";
		} else {
			return getProtocolTemplateFileName();
		}
	}

	/**
	 * Gets the protocol file name.
	 *
	 * @return the protocol file name
	 * @throws IOException Signals that an I/O exception has occurred.
	 */
	@JsonIgnore
	public String getComputedResultsTemplateFileName() {
		if (getResultsTemplateFileName() == null) {
			return "Results-A4.xls";
		} else {
			return getResultsTemplateFileName();
		}
	}

	@JsonIgnore
	public String getComputedStartListTemplateFileName() {
		if (this.startListTemplateFileName == null) {
			return "StartSheet-A4.xls";
		}
		return this.startListTemplateFileName;
	}

	@JsonIgnore
	public String getComputedTeamsListTemplateFileName() {
		if (this.teamsListTemplateFileName == null) {
			return "Teams-A4.xls";
		}
		return this.teamsListTemplateFileName;
	}

	@JsonIgnore
	public String getComputedTeamResultsTemplateFileName() {
		if (this.teamResultsTemplateFileName == null) {
			return "TeamResults-A4.xlsx";
		}
		return this.teamResultsTemplateFileName;
	}

	@JsonIgnore
	public String getComputedTechnicalOfficialsTemplateFileName() {
		if (this.technicalOfficialsTemplateFileName == null) {
			return "toAssignments.xlsx";
		}
		return this.technicalOfficialsTemplateFileName;
	}

	public String getCurrentRecordsTemplateFileName() {
		return this.currentRecordsTemplateFileName;
	}

	@JsonIgnore
	public String getEnabledRankingsInternal() {
		return this.enabledRankings;
	}

	@JsonIgnore
	public void setEnabledRankingsInternal(String enabledRankings) {
		this.enabledRankings = enabledRankings;
	}

	/**
	 * Get the enabled rankings as a list of Ranking enum names.
	 * Returns null if no rankings have been persisted yet.
	 * Exported as a JSON array in both v1 and v2 formats.
	 *
	 * @return list of enabled ranking names, or null if not set
	 */
	@JsonProperty("enabledRankings")
	public List<String> getEnabledRankings() {
		if (this.enabledRankings == null || this.enabledRankings.trim().isEmpty()) {
			return null;
		}
		try {
			ObjectMapper mapper = new ObjectMapper();
			return mapper.readValue(this.enabledRankings, new TypeReference<List<String>>() {});
		} catch (JacksonException e) {
			logger.error("Failed to parse enabledRankings: {}", e.getMessage());
			return null;
		}
	}

	/**
	 * Set the enabled rankings from a list of Ranking enum names.
	 * Imported from a JSON array in both v1 and v2 formats.
	 *
	 * @param rankings list of enabled ranking names
	 */
	@JsonProperty("enabledRankings")
	public void setEnabledRankings(List<String> rankings) {
		if (rankings == null || rankings.isEmpty()) {
			this.enabledRankings = null;
			return;
		}
		try {
			ObjectMapper mapper = new ObjectMapper();
			this.enabledRankings = mapper.writeValueAsString(rankings);
		} catch (JacksonException e) {
			logger.error("Failed to serialize enabledRankings: {}", e.getMessage());
			this.enabledRankings = null;
		}
	}

	@JsonIgnore
	public List<String> getTeamScheduleColumnOrder() {
		if (this.teamScheduleColumnOrder == null || this.teamScheduleColumnOrder.isBlank()) {
			return List.of();
		}
		try {
			return new ObjectMapper().readValue(this.teamScheduleColumnOrder, new TypeReference<List<String>>() {});
		} catch (JacksonException e) {
			logger.error("Failed to parse team schedule column order: {}", e.getMessage());
			return List.of();
		}
	}

	@JsonIgnore
	public void setTeamScheduleColumnOrder(List<String> columnOrder) {
		if (columnOrder == null || columnOrder.isEmpty()) {
			this.teamScheduleColumnOrder = null;
			return;
		}
		try {
			this.teamScheduleColumnOrder = new ObjectMapper().writeValueAsString(columnOrder);
		} catch (JacksonException e) {
			logger.error("Failed to serialize team schedule column order: {}", e.getMessage());
			this.teamScheduleColumnOrder = null;
		}
	}

	/**
	 * Initialize RankingConfig from the persisted enabledRankings field.
	 * User preferences are loaded from the database.
	 * MustCompute rankings are derived from age groups and global scoring system.
	 * Feature switches (GAMX, usaw, fr-CA) force additional user preferences on.
	 * Should be called when loading a competition.
	 */
	public void initializeRankingConfig() {
		// Load user preferences from stored config
		List<String> stored = getEnabledRankings();
		if (stored != null) {
			// Stored configuration exists - apply user preferences
			for (Ranking r : RankingConfig.getAllScoringRankings()) {
				RankingConfig.setUserEnabled(r, stored.contains(r.name()));
			}
		} else {
			// No stored configuration - apply defaults
			RankingConfig.resetUserDefaults();
		}

		// Feature switch overrides - force user preferences on
		Locale defaultLocale = Config.getCurrent().getDefaultLocale();
		if (defaultLocale != null && "fr".equals(defaultLocale.getLanguage()) 
		        && "CA".equals(defaultLocale.getCountry())) {
			RankingConfig.setUserEnabled(Ranking.CAT_SINCLAIR, true);
		}

		// Update mustCompute from age groups and global scoring system
		RankingConfig.updateMustCompute();
	}

	/**
	 * Save the current RankingConfig user preferences to the enabledRankings field.
	 * Only user preferences are saved (not mustCompute, which is derived).
	 * Should be called before persisting the competition.
	 */
	public void saveRankingConfig() {
		List<String> enabled = new ArrayList<>();
		for (Ranking r : RankingConfig.getAllScoringRankings()) {
			if (RankingConfig.isUserEnabled(r)) {
				enabled.add(r.name());
			}
		}
		setEnabledRankings(enabled);
	}

	public boolean getDisplayByAgeGroup() {
		return this.isDisplayByAgeGroup();
	}

	public String getEmptyProtocolTemplateFileName() {
		return this.emptyProtocolTemplateFileName;
	}

	/**
	 * Gets the federation.
	 *
	 * @return the federation
	 */
	public String getFederation() {
		return this.federation;
	}

	/**
	 * Gets the federation address.
	 *
	 * @return the federation address
	 */
	public String getFederationAddress() {
		return this.federationAddress;
	}

	/**
	 * Gets the federation E mail.
	 *
	 * @return the federation E mail
	 */
	public String getFederationEMail() {
		return this.federationEMail;
	}

	/**
	 * Gets the federation web site.
	 *
	 * @return the federation web site
	 */
	public String getFederationWebSite() {
		return this.federationWebSite;
	}

	/**
	 * @return the finalPackageTemplateFileName
	 */
	public String getFinalPackageTemplateFileName() {
		return this.finalPackageTemplateFileName;
	}



	/**
	 * Gets the id.
	 *
	 * @return the id
	 */
	public Long getId() {
		return this.id;
	}

	public String getIntroductionTemplateFileName() {
		return this.introductionTemplateFileName;
	}

	/**
	 * Gets the invited if born before.
	 *
	 * @return the invited if born before
	 */
	public Integer getInvitedIfBornBefore() {
		return 0;
	}

	public Integer getJurySize() {
		if (this.jurySize == null || (this.jurySize != 0 && this.jurySize != 3
		        && this.jurySize != 4 && this.jurySize != 5)) {
			return 0;
		}
		return this.jurySize;
	}

	@JsonIgnore
	public int getEffectiveJurySize() {
		return TcrrCompliance.jurySize(getJurySize());
	}

	/**
	 * @return the juryTemplateFileName
	 */
	public String getJuryTemplateFileName() {
		return this.juryTemplateFileName;
	}


	// @Transient
	// @JsonIgnore
	public String getLocalizedCompetitionDate() {
		String shortPattern = null;
		try {
			Locale locale = OwlcmsSession.getLocale();
			shortPattern = DateTimeUtils.localizedShortDatePattern(locale);
			DateTimeFormatter shortStyleFormatter = DateTimeFormatter.ofPattern(shortPattern, locale);
			if (this.competitionDate == null) {
				return "";
			}
			String str = this.competitionDate.format(shortStyleFormatter);
			return str;
		} catch (Exception a) {
			// null or unparseable
			logger.error("cannot format {}: {} {}", this.competitionDate, a, shortPattern);
			LoggerUtils.logError(logger, a);
			return "";
		}
	}

	public Integer getLongerBreakDuration() {
		return this.longerBreakDuration;
	}

	public Integer getLongerBreakMax() {
		return this.longerBreakMax;
	}

	/**
	 * Gets the masters.C
	 *
	 * @return the masters
	 */
	public boolean getMasters() {
		return isMasters();
	}

	public Integer getMaxPerCategory() {
		if (this.migrated) {
			Championship template = getCompetitionTemplate();
			if (template != null) {
				return template.getMaxPerCategory();
			}
		}
		return this.maxPerCategory != null && this.maxPerCategory > 0 ? this.maxPerCategory : 2;
	}

	public Integer getMaxTeamSize() {
		if (this.migrated) {
			Championship template = getCompetitionTemplate();
			if (template != null) {
				return template.getMaxTeamSize();
			}
		}
		return this.maxTeamSize;
	}

	public TreeMap<String, List<Athlete>> getMedals(Group g, boolean onlyFinished) {
		return getMedals(null, g, onlyFinished);
	}

	public TreeMap<String, List<Athlete>> getMedals(FieldOfPlay fop, Group g, boolean onlyFinished) {
		TreeMap<String, List<Athlete>> medals;
		if (this.medalsByGroup == null || (medals = this.medalsByGroup.get(g)) == null || g == null) {
			medals = computeMedals(fop, g);
		}
		final TreeMap<String, List<Athlete>> m = new TreeMap<>(medals);
		// logger.debug("medals categories keyset {}", medals.keySet());
		if (onlyFinished) {
			List<String> toRemove = medals.keySet().stream()
			        .filter(k -> {
				        List<Athlete> athletes = m.get(k);
				        if (athletes.isEmpty()) {
					        return true; // remove from list.
				        }
				        // logger.trace("athletes {} {}", k, athletes);

				        // category includes an athlete that has not finished, mark it as "to be
				        // removed". Athletes out of competition don't count as not being done.
				        boolean anyMatch = athletes.stream().anyMatch(a -> (!a.isDone(g) && a.isEligibleForIndividualRanking()));

				        // logger.trace("category {} has finished {}", k, !anyMatch);
				        // return those that have not finished
				        return anyMatch;
			        })
			        .collect(Collectors.toList());
			logger.info("notFinished {}", toRemove);
			for (String notFinished : toRemove) {
				m.remove(notFinished);
			}
		}
		return m;

	}

	@JsonIgnore
	public Integer getMenBestNElseDefault() {
		if (this.migrated) {
			Championship template = getCompetitionTemplate();
			if (template != null) {
				return template.getMensBestN();
			}
		}
		return this.mensBestN != null ? this.mensBestN : this.maxTeamSize;
	}

	@JsonIgnore
	public Integer getMixedBestNElseDefault() {
		if (this.migrated) {
			Championship template = getCompetitionTemplate();
			if (template != null) {
				return template.getExplicitTeamSize();
			}
		}
		return this.mixedBestN != null ? this.mixedBestN : this.maxTeamSize;
	}

	public Integer getMensBestN() {
		if (this.migrated) {
			Championship template = getCompetitionTemplate();
			if (template != null) {
				return template.getMensBestN();
			}
		}
		return this.mensBestN;
	}

	public Integer getMixedBestN() {
		if (this.migrated) {
			Championship template = getCompetitionTemplate();
			if (template != null) {
				return template.getExplicitTeamSize();
			}
		}
		return this.mixedBestN;
	}

	public String getOfficialsListTemplateFileName() {
		return this.officialsListTemplateFileName;
	}

	/**
	 * @return the protocolTemplateFileName
	 */
	public String getProtocolTemplateFileName() {
		return this.protocolTemplateFileName;
	}

	public String getRecordOrder() {
		return this.recordOrder;
	}

	public int getRefereeWakeUpDelay() {
		return this.refereeWakeUpDelay;
	}

	@JsonIgnore
	public HashMap<String, Object> getReportingBeans() {
		return this.reportingBeans;
	}

	public String getResultsTemplateFileName() {
		return this.resultsTemplateFileName;
	}

	@JsonIgnore
	public Ranking getLegacyCompetitionScoringSystem() {
		Ranking migratedBestAthlete = getMigratedCompetitionBestAthleteScoringSystem();
		if (migratedBestAthlete != null) {
			return migratedBestAthlete;
		}
		return getRawLegacyCompetitionScoringSystem();
	}

	private Ranking getRawLegacyCompetitionScoringSystem() {
		return this.scoringSystem == null ? Ranking.BW_SINCLAIR : this.scoringSystem;
	}

	private Ranking getMigratedCompetitionBestAthleteScoringSystem() {
		if (this.migrated) {
			Championship template = getCompetitionTemplate();
			Ranking bestAthleteScoring = template != null ? template.getBestAthleteScoringSystem() : null;
			if (RankingConfig.getAllScoringRankings().contains(bestAthleteScoring)) {
				return bestAthleteScoring;
			}
		}
		return null;
	}

	@JsonIgnore
	private Ranking getLegacyCompetitionBestAthleteScoringSystemForMigration() {
		Ranking legacyScoring = getRawLegacyCompetitionScoringSystem();
		// Legacy Competition stored medal and best-athlete scoring in the same field.
		// TOTAL is meaningful for medals but is not a valid best-athlete ranking.
		return RankingConfig.getAllScoringRankings().contains(legacyScoring) ? legacyScoring : null;
	}

	@JsonIgnore
	public Ranking getLegacyCompetitionBestAthleteScoringSystemOrDefault() {
		Ranking migratedBestAthlete = getMigratedCompetitionBestAthleteScoringSystem();
		if (migratedBestAthlete != null) {
			return migratedBestAthlete;
		}
		Ranking legacyBestAthlete = getLegacyCompetitionBestAthleteScoringSystemForMigration();
		return legacyBestAthlete != null ? legacyBestAthlete : Ranking.BW_SINCLAIR;
	}

	public boolean isMigrated() {
		return this.migrated;
	}

	public void setMigrated(boolean migrated) {
		this.migrated = migrated;
	}

	/**
	 * One-time migration: validate that the championship template faithfully represents the
	 * legacy Competition championship/medal/team values, then flip {@code migrated} to true and
	 * wipe the legacy columns. After this, the template is the single source of truth and the
	 * Competition value accessors delegate to it. Team-size fields are excluded from the sanity
	 * check because they are intentionally re-derived by legacy team-size inference.
	 *
	 * @return true if the Competition is migrated (already, or as a result of this call)
	 */
	@JsonIgnore
	public boolean migrateToChampionship(Championship template) {
		if (this.migrated) {
			return true;
		}
		if (template == null) {
			return false;
		}
		Ranking legacyScoring = getLegacyCompetitionScoringSystem();
		Ranking expectedBestAthlete = getLegacyCompetitionBestAthleteScoringSystemForMigration();
		Ranking expectedMedal = isSnatchCJTotalMedals() || !isScoreMedalChampionship() ? Ranking.TOTAL : legacyScoring;
		Integer expectedMaxPerCategory = this.maxPerCategory != null && this.maxPerCategory > 0 ? this.maxPerCategory : 2;
		// The legacy single scoringSystem field is only a deliberate best-athlete choice when it
		// also drove the medals (a score-medal meet). When medals are by TOTAL, that field is just
		// a leftover default and must not veto migration: the template's best-athlete value wins.
		boolean legacyBestAthleteReliable = expectedMedal != Ranking.TOTAL;
		boolean bestAthleteSane = !legacyBestAthleteReliable
		        || expectedBestAthlete == null
		        || template.getBestAthleteScoringSystem() == expectedBestAthlete;
		boolean sane = bestAthleteSane
		        && template.getScoringSystem() == expectedMedal
		        && template.isSnatchCJTotalMedals() == this.snatchCJTotalMedals
		        && Objects.equals(template.getTeamPoints1st(), this.teamPoints1st)
		        && Objects.equals(template.getTeamPoints2nd(), this.teamPoints2nd)
		        && Objects.equals(template.getTeamPoints3rd(), this.teamPoints3rd)
		        && Objects.equals(template.getMaxPerCategory(), expectedMaxPerCategory);
		if (!sane) {
			logger.error(
			        "Championship migration sanity check failed; leaving Competition as source of truth. "
			                + "medal expected={} actual={}, bestAthlete expected={} actual={}",
			        expectedMedal, template.getScoringSystem(), expectedBestAthlete,
			        template.getBestAthleteScoringSystem());
			return false;
		}
		// Migration succeeded: the championship template is now the single source of truth.
		// Wipe the legacy columns so nothing forensic remains and NON_NULL serialization never
		// re-triggers the now-throwing setters on a subsequent import.
		clearLegacyColumns();
		this.migrated = true;
		return true;
	}

	/**
	 * Reset all legacy championship/medal/team-scoring columns to their wiped state. The
	 * championship template is the single source of truth once migrated, so this is the one
	 * place that knows the full set of legacy columns.
	 */
	private void clearLegacyColumns() {
		this.scoringSystem = null;
		this.sinclairMeet = false;
		this.snatchCJTotalMedals = false;
		this.teamPoints1st = null;
		this.teamPoints2nd = null;
		this.teamPoints3rd = null;
		this.maxTeamSize = null;
		this.maxPerCategory = null;
		this.mensBestN = null;
		this.womensBestN = null;
		this.mixedBestN = null;
	}

	private void copyMigrationStateFrom(Competition source) {
		// A migrated source has already had its legacy columns wiped, so mirroring that wiped
		// state on the cached singleton is equivalent to copying the (now-null/false) values.
		if (source.migrated) {
			clearLegacyColumns();
		}
		this.migrated = source.migrated;
	}

	@JsonIgnore
	public Ranking getBestAthleteScoringSystem() {
		if (this.migrated) {
			Championship template = getCompetitionTemplate();
			if (template != null && template.getBestAthleteScoringSystem() != null) {
				return template.getBestAthleteScoringSystem();
			}
		}
		return getLegacyCompetitionScoringSystem();
	}

	public String getScheduleTemplateFileName() {
		return this.scheduleTemplateFileName;
	}

	public Ranking getScoringSystem() {
		if (this.migrated) {
			Championship template = getCompetitionTemplate();
			if (template != null && template.getScoringSystem() != null) {
				return template.getScoringSystem();
			}
		}
		return isScoreMedalChampionship() ? getLegacyCompetitionScoringSystem() : Ranking.TOTAL;
	}

	public Integer getShorterBreakDuration() {
		return this.shorterBreakDuration;
	}

	public Integer getShorterBreakMin() {
		return this.shorterBreakMin;
	}

	public int getSinclairYear() {
		return this.sinclairYear;
	}

	/**
	 * @return the startListTemplateFileName
	 */
	public String getStartListTemplateFileName() {
		return this.startListTemplateFileName;
	}

	public String getTeamsListTemplateFileName() {
		return this.teamsListTemplateFileName;
	}

	public String getTeamResultsTemplateFileName() {
		return this.teamResultsTemplateFileName;
	}

	public String getTechnicalOfficialsTemplateFileName() {
		return this.technicalOfficialsTemplateFileName;
	}

	public String getTranslatedScoringSystemName() {
		String translate = Translator.translateOrElseNull("Ranking." + getScoringSystem(), OwlcmsSession.getLocale());
		return translate != null ? translate : Translator.translate("Score");
	}

	public String getWeighInFormTemplateFileName() {
		return this.weighInFormTemplateFileName;
	}

	@JsonIgnore
	public Integer getWomenBestNElseDefault() {
		if (this.migrated) {
			Championship template = getCompetitionTemplate();
			if (template != null) {
				return template.getWomensBestN();
			}
		}
		return this.womensBestN != null ? this.womensBestN : this.maxTeamSize;
	}

	public Integer getWomensBestN() {
		if (this.migrated) {
			Championship template = getCompetitionTemplate();
			if (template != null) {
				return template.getWomensBestN();
			}
		}
		return this.womensBestN;
	}

	@Override
	public int hashCode() {
		return 31;
	}

	/** @deprecated no longer used, see the field */
	@Deprecated
	public boolean isAnnouncerControlledJuryDecision() {
		return this.announcerControlledJuryDecision;
	}

	public boolean isVideoPlaybackTechnology() {
		return this.videoPlaybackTechnology;
	}

	public void setVideoPlaybackTechnology(boolean videoPlaybackTechnology) {
		this.videoPlaybackTechnology = videoPlaybackTechnology;
	}

	public boolean isAnnouncerLiveDecisions() {
		return this.announcerLiveDecisions;
	}

	public boolean isAutomaticCJBreak() {
		return this.automaticCJBreak;
	}

	@JsonIgnore
	public boolean isByAgeGroup() {
		return this.isDisplayByAgeGroup() || this.isMasters();
	}

	public boolean isCustomScore() {
		return this.customScore;
	}

	public boolean isDisplayByAgeGroup() {
		return this.displayByAgeGroup;
	}

	public boolean isDisplayScoreRanks() {
		return this.displayScoreRanks || FeatureSwitch.DISPLAY_BEST_SCORE_RANK.isEffective();
	}

	public boolean isDisplayScores() {
		return this.displayScores || FeatureSwitch.DISPLAY_BEST_SCORE.isEffective();
	}

	public boolean isManualStartNumbers() {
		return this.manualStartNumbers || FeatureSwitch.MANUAL_START_NUMBERS.isEffective();
	}

	public void setManualStartNumbers(boolean manualStartNumbers) {
		this.manualStartNumbers = manualStartNumbers;
	}

	/**
	 * Checks if is enforce 20 kg rule.
	 *
	 * @return true, if is enforce 20 kg rule
	 */
	public boolean isEnforce20kgRule() {
		return this.enforce20kgRule;
	}

	@JsonIgnore
	public boolean isEffectiveEnforce20kgRule() {
		return TcrrCompliance.enforce20kgRule(this.enforce20kgRule);
	}

	public boolean isFixedOrder() {
		if (StartupUtils.getBooleanParam("fixedOrder")) {
			setFixedOrder(true);
		}
		return this.fixedOrder;
	}

	@JsonIgnore
	public boolean isEffectiveFixedOrder() {
		return TcrrCompliance.alternativeLiftingOrder(isFixedOrder());
	}

	public boolean isGenderInclusive() {
		return FeatureSwitch.GENDER_INCLUSIVE.isEffective();
	}

	public boolean isGenderOrder() {
		if (StartupUtils.getBooleanParam("genderOrder")) {
			setGenderOrder(true);
		}
		return this.genderOrder;
	}

	@JsonIgnore
	public boolean isEffectiveGenderOrder() {
		return TcrrCompliance.alternativeLiftingOrder(isGenderOrder());
	}

	// public boolean isSimulation() {
	// return this.simulation;
	// }

	/**
	 * Checks if is masters.
	 *
	 * @return true, if is masters
	 */
	public boolean isMasters() {
		return this.masters;
	}

	public boolean isMastersGenderEquality() {
		return this.mastersGenderEquality;
	}

	public boolean isHideEmptyChampionships() {
		return this.hideEmptyChampionships;
	}

	synchronized public boolean isRankingsInvalid() {
		return this.rankingsInvalid;
	}

	public boolean isRoundRobinOrder() {
		return this.roundRobinOrder;
	}

	@JsonIgnore
	public boolean isEffectiveRoundRobinOrder() {
		return TcrrCompliance.alternativeLiftingOrder(this.roundRobinOrder);
	}

	public boolean isScoreMedalChampionship() {
		if (this.migrated) {
			Championship template = getCompetitionTemplate();
			if (template != null) {
				return template.isScoreMedalChampionship();
			}
		}
		return this.sinclairMeet || FeatureSwitch.SINCLAIR_MEET.isEffective();
	}

	@Deprecated
	public boolean isSinclair() {
		return isScoreMedalChampionship();
	}

	public boolean isSnatchCJTotalMedals() {
		if (this.migrated) {
			Championship template = getCompetitionTemplate();
			if (template != null) {
				return template.isSnatchCJTotalMedals();
			}
		}
		return this.snatchCJTotalMedals;
	}

	/**
	 * Checks if is use birth year.
	 *
	 * @return the useBirthYear
	 */
	public boolean isUseBirthYear() {
		return this.useBirthYear;
	}

	/**
	 * Checks if is use category sinclair.
	 *
	 * @return true, use category sinclair
	 */
	public boolean isUseCategorySinclair() {
		return this.useCategorySinclair;
	}

	/**
	 * Checks if is use old body weight tie break.
	 *
	 * @return true, if is use old body weight tie break
	 */
	public boolean isUseOldBodyWeightTieBreak() {
		return this.useOldBodyWeightTieBreak;
	}

	/**
	 * Checks if is use registration category.
	 *
	 * @return true, if is use registration category
	 */
	@Deprecated
	@JsonIgnore
	public boolean isUseRegistrationCategory() {
		return false;
	}

	public List<Athlete> mapToParticipations(List<Athlete> rankedAthletes, boolean resultsByCategory) {
		List<Athlete> pAthletes;
		if (resultsByCategory) {
			pAthletes = new ArrayList<>(rankedAthletes.size() * 2);
			for (Athlete a : rankedAthletes) {
				Athlete pa = a;
				if (a instanceof PAthlete) {
					pa = ((PAthlete) a)._getAthlete();
				}
				for (Participation p : pa.getParticipations()) {
					PAthlete e = new PAthlete(p);
					// logger.debug("pa {} participation {} paCat {}", pa.getFullName(), p.getCategory().getCode(), e.getCategory().getCode());
					pAthletes.add(e);
				}
			}
		} else {
			// we sometimes get pAthletes and but here we need the wrapped athlete.
			pAthletes = rankedAthletes.stream()
			        .peek(r -> {
				        // logger.debug("{} {}", r.getShortName(), r.getClass().getSimpleName());
			        })
			        .map(r -> r instanceof PAthlete ? r : new PAthlete(r))
			        .collect(Collectors.toList());
		}
		return pAthletes;
	}


	public void setAgeGroupsFileName(String localizedName) {
		this.ageGroupsFileName = localizedName;
	}

	/** @deprecated no longer used, see the field */
	@Deprecated
	public void setAnnouncerControlledJuryDecision(boolean announcerControlledJuryDecision) {
		this.announcerControlledJuryDecision = announcerControlledJuryDecision;
	}

	public void setAnnouncerLiveDecisions(boolean announcerLiveDecisions) {
		this.announcerLiveDecisions = announcerLiveDecisions;
	}

	public void setAutomaticCJBreak(boolean automaticCJBreak) {
		this.automaticCJBreak = automaticCJBreak;
	}

	public void setBodyWeightListTemplateFileName(String bodyweightListTemplateFileName) {
		this.bodyWeightListTemplateFileName = bodyweightListTemplateFileName;
	}

	/**
	 * @param cardsTemplateFileName the cardsTemplateFileName to set
	 */
	public void setCardsTemplateFileName(String cardsFileName) {
		this.cardsTemplateFileName = cardsFileName;
	}

	public void setCategoriesListTemplateFileName(String categoriesListTemplateFileName) {
		this.categoriesListTemplateFileName = categoriesListTemplateFileName;
	}

	public void setCheckInTemplateFileName(String startingListFileName) {
		this.checkInTemplateFileName = startingListFileName;
	}

	/**
	 * Sets the competition city.
	 *
	 * @param competitionCity the new competition city
	 */
	public void setCompetitionCity(String competitionCity) {
		this.competitionCity = competitionCity;
	}

	/**
	 * Sets the competition date.
	 *
	 * @param localDate the new competition date
	 */
	public void setCompetitionDate(LocalDate localDate) {
		this.competitionDate = localDate;
	}

	public void setCompetitionDateAsDate(Date ignored) {
	}

	/**
	 * Sets the competition name.
	 *
	 * @param competitionName the new competition name
	 */
	public void setCompetitionName(String competitionName) {
		this.competitionName = competitionName;
	}

	/**
	 * Sets the competition organizer.
	 *
	 * @param competitionOrganizer the new competition organizer
	 */
	public void setCompetitionOrganizer(String competitionOrganizer) {
		this.competitionOrganizer = competitionOrganizer;
	}

	/**
	 * Sets the competition site.
	 *
	 * @param competitionSite the new competition site
	 */
	public void setCompetitionSite(String competitionSite) {
		this.competitionSite = competitionSite;
	}

	public void setCurrentRecordsTemplateFileName(String currentRecordsTemplateFileName) {
		this.currentRecordsTemplateFileName = currentRecordsTemplateFileName;
	}

	public void setCustomScore(boolean customScore) {
		this.customScore = customScore;
	}

	public void setDisplayByAgeGroup(boolean displayByAgeGroup) {
		this.displayByAgeGroup = displayByAgeGroup;
	}

	public void setDisplayScoreRanks(boolean displayScoreRanks) {
		this.displayScoreRanks = displayScoreRanks;
	}

	public void setDisplayScores(boolean score) {
		this.displayScores = score;
	}

	public void setEmptyProtocolTemplateFileName(String emptyProtocolFileName) {
		this.emptyProtocolTemplateFileName = emptyProtocolFileName;
	}

	public void setEnforce20kgRule(boolean enforce20kgRule) {
		this.enforce20kgRule = enforce20kgRule;
	}

	/**
	 * Sets the federation.
	 *
	 * @param federation the new federation
	 */
	public void setFederation(String federation) {
		this.federation = federation;
	}

	/**
	 * Sets the federation address.
	 *
	 * @param federationAddress the new federation address
	 */
	public void setFederationAddress(String federationAddress) {
		this.federationAddress = federationAddress;
	}

	/**
	 * Sets the federation E mail.
	 *
	 * @param federationEMail the new federation E mail
	 */
	public void setFederationEMail(String federationEMail) {
		this.federationEMail = federationEMail;
	}

	/**
	 * Sets the federation web site.
	 *
	 * @param federationWebSite the new federation web site
	 */
	public void setFederationWebSite(String federationWebSite) {
		this.federationWebSite = federationWebSite;
	}

	/**
	 * Sets the result template file name.
	 *
	 * @param finalPackageTemplateFileName the new result template file name
	 */
	public void setFinalPackageTemplateFileName(String finalPackageTemplateFileName) {
		this.finalPackageTemplateFileName = finalPackageTemplateFileName;
	}

	public void setFixedOrder(boolean fixedOrder) {
		this.fixedOrder = fixedOrder;
	}

	public void setGenderOrder(boolean genderOrder) {
		this.genderOrder = genderOrder;
	}

	public void setIntroductionTemplateFileName(String introductionTemplateFileName) {
		this.introductionTemplateFileName = introductionTemplateFileName;
	}

	/**
	 * Sets the invited if born before.
	 *
	 * @param invitedIfBornBefore the new invited if born before
	 */
	public void setInvitedIfBornBefore(Integer invitedIfBornBefore) {
	}

	public void setJurySize(Integer jurySize) {
		this.jurySize = jurySize != null && (jurySize == 0 || jurySize == 3 || jurySize == 4 || jurySize == 5)
		        ? jurySize
		        : 0;
	}

	public void setJuryTemplateFileName(String juryTemplateFileName) {
		this.juryTemplateFileName = juryTemplateFileName;
	}

	public void setLocalizedCompetitionDate(String ignored) {
	}

	public void setLongerBreakDuration(Integer longerBreakDuration) {
		this.longerBreakDuration = longerBreakDuration;
	}

	public void setLongerBreakMax(Integer longerBreakMax) {
		this.longerBreakMax = longerBreakMax;
	}

	public void setMasters(boolean masters) {
		this.masters = masters;
	}

	public void setMastersGenderEquality(boolean mastersGenderEquality) {
		this.mastersGenderEquality = mastersGenderEquality;
	}

	public void setHideEmptyChampionships(boolean hideEmptyChampionships) {
		this.hideEmptyChampionships = hideEmptyChampionships;
	}

	public void setMaxPerCategory(Integer maxPerCategory) {
		if (this.migrated) {
			// Legacy field is dead: the championship template owns this value. Ignore writes
			// (e.g. Jackson re-import of an exported migrated competition).
			return;
		}
		this.maxPerCategory = maxPerCategory;
	}

	public void setMaxTeamSize(Integer maxTeamSize) {
		if (this.migrated) {
			// Legacy field is dead: the championship template owns this value. Ignore writes.
			return;
		}
		this.maxTeamSize = maxTeamSize;
	}

	public void setMedalScheduleTemplateFileName(String medalScheduleTemplateFileName) {
		this.medalScheduleTemplateFileName = medalScheduleTemplateFileName;
	}

	public void setMedalsTemplateFileName(String medalsTemplateFileName) {
		this.medalsTemplateFileName = medalsTemplateFileName;
	}

	public void setMensBestN(Integer mensTeamSize) {
		if (this.migrated) {
			// Legacy field is dead: the championship template owns this value. Ignore writes.
			return;
		}
		this.mensBestN = mensTeamSize;
	}

	public void setMixedBestN(Integer mixedTeamSize) {
		if (this.migrated) {
			// Legacy field is dead: the championship template owns this value. Ignore writes.
			return;
		}
		this.mixedBestN = mixedTeamSize;
	}

	public void setOfficialsListTemplateFileName(String officialsListTemplateFileName) {
		this.officialsListTemplateFileName = officialsListTemplateFileName;
	}

	/**
	 * Sets the protocol file name.
	 *
	 * @param protocolTemplateFileName the new protocol file name
	 */
	public void setProtocolTemplateFileName(String protocolFileName) {
		this.protocolTemplateFileName = protocolFileName;
	}

	synchronized public void setRankingsInvalid(boolean invalid) {
		this.rankingsInvalid = invalid;
	}

	public void setRecordOrder(String recordOrder) {
		this.recordOrder = recordOrder;
	}

	public void setRefereeWakeUpDelay(int refereeWakeUpDelay) {
		this.refereeWakeUpDelay = refereeWakeUpDelay;
	}

	public void setResultsTemplateFileName(String resultsTemplateFileName) {
		this.resultsTemplateFileName = resultsTemplateFileName;
	}

	public void setRoundRobinOrder(boolean roundRobinOrder) {
		this.roundRobinOrder = roundRobinOrder;
	}

	public void setScheduleTemplateFileName(String scheduleTemplateFileName) {
		this.scheduleTemplateFileName = scheduleTemplateFileName;
	}

	public void setScoringSystem(Ranking scoringSystem) {
		if (this.migrated) {
			// Legacy field is dead: the championship template owns this value. Ignore writes.
			return;
		}
		this.scoringSystem = scoringSystem;
	}

	public void setShorterBreakDuration(Integer shorterBreakDuration) {
		this.shorterBreakDuration = shorterBreakDuration;
	}

	public void setShorterBreakMin(Integer shorterBreakMin) {
		this.shorterBreakMin = shorterBreakMin;
	}

	public void setSimulation(boolean b) {
		this.simulation = b;
	}

	public void setSinclair(boolean b) {
		if (this.migrated) {
			// Legacy field is dead: the championship template owns this value. Ignore writes.
			return;
		}
		this.sinclairMeet = b;
	}

	public void setSinclairYear(int sinclairYear) {
		this.sinclairYear = sinclairYear;
	}

	public void setSnatchCJTotalMedals(boolean snatchCJTotalMedals) {
		if (this.migrated) {
			// Legacy field is dead: the championship template owns this value. Ignore writes.
			return;
		}
		this.snatchCJTotalMedals = snatchCJTotalMedals;
	}

	public void setStartListTemplateFileName(String startingListFileName) {
		this.startListTemplateFileName = startingListFileName;
	}

	public void setTeamsListTemplateFileName(String teamsListTemplateFileName) {
		this.teamsListTemplateFileName = teamsListTemplateFileName;
	}

	public void setTeamResultsTemplateFileName(String teamResultsTemplateFileName) {
		this.teamResultsTemplateFileName = teamResultsTemplateFileName;
	}

	public void setTechnicalOfficialsTemplateFileName(String technicalOfficialsTemplateFileName) {
		this.technicalOfficialsTemplateFileName = technicalOfficialsTemplateFileName;
	}

	/**
	 * Sets the use birth year.
	 *
	 * @param b the new use birth year
	 */
	public void setUseBirthYear(boolean b) {
		this.useBirthYear = b;
	}

	/**
	 * Sets the use registration category. No longer used. We always use the category. Only kept for backward compatibility.
	 *
	 * @param useRegistrationCategory the useRegistrationCategory to set
	 */
	@Deprecated
	@JsonIgnore
	public void setUseRegistrationCategory(boolean useRegistrationCategory) {
		this.useRegistrationCategory = false;
	}

	public void setWeighInFormTemplateFileName(String weighInFormTemplateFileName) {
		this.weighInFormTemplateFileName = weighInFormTemplateFileName;
	}

	public void setWomensBestN(Integer womensTeamSize) {
		if (this.migrated) {
			// Legacy field is dead: the championship template owns this value. Ignore writes.
			return;
		}
		this.womensBestN = womensTeamSize;
	}

	public Integer getTeamPoints1st() {
		if (this.migrated) {
			Championship template = getCompetitionTemplate();
			if (template != null) {
				return template.getTeamPoints1st();
			}
		}
		return this.teamPoints1st;
	}

	public Integer getTeamPoints2nd() {
		if (this.migrated) {
			Championship template = getCompetitionTemplate();
			if (template != null) {
				return template.getTeamPoints2nd();
			}
		}
		return this.teamPoints2nd;
	}

	public Integer getTeamPoints3rd() {
		if (this.migrated) {
			Championship template = getCompetitionTemplate();
			if (template != null) {
				return template.getTeamPoints3rd();
			}
		}
		return this.teamPoints3rd;
	}

	private Championship getCompetitionTemplate() {
		// Use the cached lookup (static allChampionshipsMap, invalidated by Championship.reset() on
		// save) instead of ChampionshipRepository.findCompetitionTemplate(), which runs a full DB
		// transaction + HQL query on every call. This accessor backs hot getters (getScoringSystem,
		// getBestAthleteScoringSystem, getTeamPointsNth, getMaxTeamSize, ...) that are evaluated many
		// times during reporting/rendering, so a per-call DB query would blow up the same way the
		// final-package grid did.
		return Championship.findCompetitionTemplate();
	}

	public void setTeamPoints1st(Integer teamPoints1st) {
		if (this.migrated) {
			// Legacy field is dead: the championship template owns this value. Ignore writes.
			return;
		}
		this.teamPoints1st = teamPoints1st;
	}

	public void setTeamPoints2nd(Integer teamPoints2nd) {
		if (this.migrated) {
			// Legacy field is dead: the championship template owns this value. Ignore writes.
			return;
		}
		this.teamPoints2nd = teamPoints2nd;
	}

	public void setTeamPoints3rd(Integer teamPoints3rd) {
		if (this.migrated) {
			// Legacy field is dead: the championship template owns this value. Ignore writes.
			return;
		}
		this.teamPoints3rd = teamPoints3rd;
	}

	@Override
	public String toString() {
		return "Competition [id=" + this.id + ", competitionName=" + this.competitionName + ", competitionDate="
		        + this.competitionDate
		        + ", competitionOrganizer=" + this.competitionOrganizer + ", competitionSite=" + this.competitionSite
		        + ", competitionCity=" + this.competitionCity + ", federation=" + this.federation
		        + ", federationAddress="
		        + this.federationAddress + ", federationEMail=" + this.federationEMail + ", federationWebSite="
		        + this.federationWebSite + ", protocolTemplateFileName=" + getProtocolTemplateFileName()
		        + ", finalPackageTemplateFileName=" + this.finalPackageTemplateFileName
		        + ", ageGroupsFileName=" + this.ageGroupsFileName + ", enforce20kgRule="
		        + this.enforce20kgRule + ", masters=" + this.masters + ", mensTeamSize=" + this.mensBestN
		        + ", womensTeamSize="
		        + this.womensBestN + ", customScore=" + this.customScore + ", mastersGenderEquality="
		        + this.mastersGenderEquality
		        + ", useBirthYear=" + isUseBirthYear() + ", useCategorySinclair=" + this.useCategorySinclair
		        + ", useOldBodyWeightTieBreak=" + this.useOldBodyWeightTieBreak + ", useRegistrationCategory="
		        + this.useRegistrationCategory + ", reportingBeans=" + this.reportingBeans + "]";
	}

	private void addToReportingBean(String string, List<Athlete> sorted) {
		List<Athlete> athletes = getOrCreateBean(string);
		athletes.addAll(sorted);
	}

	private void categoryRankings(List<Athlete> athletes) {
		this.reportingBeans.clear();

		this.reportingBeans.put("competition", Competition.getCurrent());
		this.reportingBeans.put("groups", GroupRepository.findAll().stream().sorted((a, b) -> {
			int compare = ObjectUtils.compare(a.getWeighInTime(), b.getWeighInTime(), true);
			if (compare != 0) {
				return compare;
			}
			return compare = ObjectUtils.compare(a.getPlatform(), b.getPlatform(), true);
		}).collect(Collectors.toList()));
		this.reportingBeans.put("t", Translator.getMap());

		doReporting(athletes, Ranking.SNATCH);
		doReporting(athletes, Ranking.CLEANJERK);
		doMixedReporting(athletes, Ranking.TOTAL);
		doReporting(athletes, Ranking.CUSTOM);
		// you can have two robi (one for junior, one for senior)

	}

	private void clearTeamReportingBeans(String suffix) {
		suffix = suffix != null ? suffix : "";
		getOrCreateBean("mCombined" + suffix).clear();
		getOrCreateBean("wCombined" + suffix).clear();
		getOrCreateBean("mwCombined" + suffix).clear();
		getOrCreateBean("mTeam" + suffix).clear();
		getOrCreateBean("wTeam" + suffix).clear();
		getOrCreateBean("mwTeam" + suffix).clear();
		getOrCreateBean("mCustom" + suffix).clear();
		getOrCreateBean("wCustom" + suffix).clear();
		getOrCreateBean("mwCustom" + suffix).clear();
		getOrCreateBean("mTeamBest" + suffix).clear();
		getOrCreateBean("wTeamBest" + suffix).clear();
	}

	private void doComputeReportingInfo(boolean full, List<Athlete> athletes, String ageGroupPrefix,
	        Championship ad) {

		// reporting does many database queries. fork a low-priority thread.
		// logger.trace("doComputeReportingInfo {}",LoggerUtils.whereFrom());
		runInThread(() -> {
			if (athletes.isEmpty()) {
				// prevent outputting silliness.
				logger./**/warn("no athletes");
				this.reportingBeans.clear();
				return;
			}

			try {
				long t0 = System.currentTimeMillis();
				// the ranks within a category are stored in the database and
				// not recomputed
				categoryRankings(athletes);
				long t1 = System.currentTimeMillis();

				// splitResultsByGroups(athletes);
				if (full) {
					this.reportingBeans.put("athletes", athletes);
					// logger.trace("championship={} ageGroupPrefix={}", ad, ageGroupPrefix);
					if (ad != null && (ageGroupPrefix == null || ageGroupPrefix.isBlank())) {
						// iterate over all age groups present in championship ad
						teamRankingsForAgeDivision(ad, athletes);
					} else {
						teamRankings(athletes, ageGroupPrefix, ad);
					}
				}
				long t2 = System.currentTimeMillis();
				logger.info("doComputeReportingInfo full={} athletes={} categoryRankings={}ms teamRankings={}ms total={}ms",
				        full, athletes.size(), t1 - t0, t2 - t1, t2 - t0);

			} catch (Throwable t) {
				t.printStackTrace();
				throw t;
			}
			// globalRankings();
		}, Thread.MIN_PRIORITY);
	}

	private void doMixedReporting(List<Athlete> athletes, Ranking ranking) {
		List<Athlete> sortedAthletes;
		List<Athlete> sortedMen;
		List<Athlete> sortedWomen;
		String mBeanName;
		String wBeanName;
		String mwBeanName;
		sortedAthletes = AthleteSorter.resultsOrderCopy(athletes, ranking);
		sortedMen = new ArrayList<>(sortedAthletes.size());
		sortedWomen = new ArrayList<>(sortedAthletes.size());
		splitByGender(sortedAthletes, sortedMen, sortedWomen);
		mBeanName = ranking.getMReportingName();
		wBeanName = ranking.getWReportingName();
		mwBeanName = ranking.getMWReportingName();
		this.reportingBeans.put(mBeanName, sortedMen);
		this.reportingBeans.put(wBeanName, sortedWomen);
		this.reportingBeans.put(mwBeanName, sortedAthletes);
		// logger.trace("{} {}", mBeanName, sortedMen);
		// logger.trace("{} {}", wBeanName, sortedWomen);
		// logger.trace("{} {}", mwBeanName, sortedAthletes);
	}

	private void doReporting(List<Athlete> athletes, Ranking ranking) {
		List<Athlete> sortedAthletes;
		List<Athlete> sortedMen;
		List<Athlete> sortedWomen;
		String mBeanName;
		String wBeanName;
		sortedAthletes = AthleteSorter.resultsOrderCopy(athletes, ranking);
		sortedMen = new ArrayList<>(sortedAthletes.size());
		sortedWomen = new ArrayList<>(sortedAthletes.size());
		splitByGender(sortedAthletes, sortedMen, sortedWomen);
		mBeanName = ranking.getMReportingName();
		wBeanName = ranking.getWReportingName();
		this.reportingBeans.put(mBeanName, sortedMen);
		this.reportingBeans.put(wBeanName, sortedWomen);
		// logger.trace("{} {}", mBeanName, sortedMen);
		// logger.trace("{} {}", wBeanName, sortedWomen);
		// additional entry in the map so we can have a simple book with
		// just the global score.
	}

	/**
	 * Compute a team-ranking for the specified PAthletes.
	 *
	 * PAthletes have a single participation, which is the one that will be used for ranking. Caller is responsible for putting several age groups together
	 * (e.g. for Masters), or using a single age group (e.g. SR)
	 *
	 * Reporting beans are modified. Caller must clear them beforehand if needed.
	 *
	 * @param athletes
	 * @param singleAgeGroup true if not called in a loop, can compute team stats.
	 * @param ageGroupPrefix
	 */
	private void doTeamRankings(List<Athlete> athletes, String suffix, boolean singleAgeGroup, Championship championship) {
		Set<Long> championshipCategoryIds = (championship != null && championship.isMixed())
		        ? getChampionshipCategoryIds(championship)
		        : Collections.emptySet();
		doTeamRankings(athletes, suffix, singleAgeGroup, championship, championshipCategoryIds);
	}

	private void doTeamRankings(List<Athlete> athletes, String suffix, boolean singleAgeGroup, Championship championship,
	        Set<Long> championshipCategoryIds) {
		// team-oriented rankings. These rankings put all the athletes from the same
		// team together, sorted according to their points, so the top n can be kept if
		// needed.
		// substitutes are not included -- they should be marked as
		// !isEligibleForTeamRanking
		suffix = suffix != null ? suffix : "";

		List<Athlete> sortedAthletes;
		List<Athlete> sortedMen;
		List<Athlete> sortedWomen;
		List<Athlete> teamMen = new ArrayList<>();
		List<Athlete> teamWomen = new ArrayList<>();
		splitPTeamMembersByGender(athletes, teamMen, teamWomen);
		boolean genderedTeamsEnabled = championship == null || championship.isGenderedTeamsEnabled();

		boolean explicitMixed = championship != null && championship.isMixed();
		List<Athlete> mixedAthletes;
		if (explicitMixed) {
			mixedAthletes = athletes.stream()
			        .filter(a -> isExplicitMixedTeamMember(a, championshipCategoryIds))
			        .collect(Collectors.toList());
		} else {
			mixedAthletes = new ArrayList<>(teamMen.size() + teamWomen.size());
			mixedAthletes.addAll(teamMen);
			mixedAthletes.addAll(teamWomen);
		}

		Championship effectiveChampionship = championship != null ? championship : Championship.of(null);
		Ranking bestScoring = effectiveChampionship.getScoringSystem();

		suffix = suffix != null ? suffix : "";
		sortedAthletes = explicitMixed
		        ? AthleteSorter.teamPointsOrderCopyMixed(mixedAthletes, Ranking.TOTAL)
		        : AthleteSorter.teamPointsOrderCopy(mixedAthletes, Ranking.TOTAL);
		sortedMen = genderedTeamsEnabled ? AthleteSorter.teamPointsOrderCopy(teamMen, Ranking.TOTAL) : List.of();
		sortedWomen = genderedTeamsEnabled ? AthleteSorter.teamPointsOrderCopy(teamWomen, Ranking.TOTAL) : List.of();
		addToReportingBean("mTeam" + suffix, sortedMen);
		addToReportingBean("wTeam" + suffix, sortedWomen);
		addToReportingBean("mwTeam" + suffix, sortedAthletes);
		if (singleAgeGroup) {
			reportTeams(sortedAthletes, sortedMen, sortedWomen);
		}

		sortedAthletes = explicitMixed
		        ? AthleteSorter.teamPointsOrderCopyMixed(mixedAthletes, Ranking.SNATCH_CJ_TOTAL)
		        : AthleteSorter.teamPointsOrderCopy(mixedAthletes, Ranking.SNATCH_CJ_TOTAL);
		sortedMen = genderedTeamsEnabled ? AthleteSorter.teamPointsOrderCopy(teamMen, Ranking.SNATCH_CJ_TOTAL) : List.of();
		sortedWomen = genderedTeamsEnabled ? AthleteSorter.teamPointsOrderCopy(teamWomen, Ranking.SNATCH_CJ_TOTAL) : List.of();
		addToReportingBean("mCombined" + suffix, sortedMen);
		addToReportingBean("wCombined" + suffix, sortedWomen);
		addToReportingBean("mwCombined" + suffix, sortedAthletes);
		if (singleAgeGroup) {
			reportCombined(sortedAthletes, sortedMen, sortedWomen);
		}

		// this is per age group ranking
		sortedAthletes = explicitMixed
		        ? AthleteSorter.teamPointsOrderCopyMixed(mixedAthletes, Ranking.CUSTOM)
		        : AthleteSorter.teamPointsOrderCopy(mixedAthletes, Ranking.CUSTOM);
		sortedMen = genderedTeamsEnabled ? AthleteSorter.teamPointsOrderCopy(teamMen, Ranking.CUSTOM) : List.of();
		sortedWomen = genderedTeamsEnabled ? AthleteSorter.teamPointsOrderCopy(teamWomen, Ranking.CUSTOM) : List.of();
		addToReportingBean("mCustom" + suffix, sortedMen);
		addToReportingBean("wCustom" + suffix, sortedWomen);
		addToReportingBean("mwCustom" + suffix, sortedAthletes);
		if (singleAgeGroup) {
			reportCustom(sortedAthletes, sortedMen, sortedWomen);
		}

		sortedAthletes = explicitMixed
		        ? AthleteSorter.teamPointsOrderCopyMixed(mixedAthletes, bestScoring)
		        : AthleteSorter.teamPointsOrderCopy(mixedAthletes, bestScoring);
		sortedMen = genderedTeamsEnabled ? AthleteSorter.teamPointsOrderCopy(teamMen, bestScoring) : List.of();
		sortedWomen = genderedTeamsEnabled ? AthleteSorter.teamPointsOrderCopy(teamWomen, bestScoring) : List.of();
		addToReportingBean("mTeamBest" + suffix, sortedMen);
		addToReportingBean("wTeamBest" + suffix, sortedWomen);
		addToReportingBean("mwTeamBest" + suffix, sortedAthletes);
		if (singleAgeGroup) {
			reportTeamBest(sortedAthletes, sortedMen, sortedWomen);
		}
	}

	private Set<Long> getChampionshipCategoryIds(Championship championship) {
		if (championship == null) {
			return Collections.emptySet();
		}
		return AgeGroupRepository.findFiltered(null, null, championship, null, true, -1, -1).stream()
		        .map(AgeGroup::getCategories)
		        .flatMap(List::stream)
		        .map(Category::getId)
		        .filter(id -> id != null)
		        .collect(Collectors.toSet());
	}

	private boolean isExplicitMixedTeamMember(Athlete athlete, Set<Long> championshipCategoryIds) {
		if (athlete == null || championshipCategoryIds == null || championshipCategoryIds.isEmpty()) {
			return false;
		}
		return athlete.getParticipations().stream()
		        .anyMatch(p -> p.getCategory() != null
		                && p.getCategory().getId() != null
		                && championshipCategoryIds.contains(p.getCategory().getId())
		                && p.getMixedTeamMember());
	}

	private String getMedalsTemplateFileName() {
		return this.medalsTemplateFileName;
	}

	@SuppressWarnings("unchecked")
	private List<Athlete> getOrCreateBean(String string) {
		List<Athlete> list = (List<Athlete>) this.reportingBeans.get(string);
		if (list == null) {
			list = new ArrayList<>();
			this.reportingBeans.put(string, list);
		}
		return list;
	}

	private List<Athlete> getPAthletes(Category category, List<Athlete> medalists, boolean debug) {
		// logger.trace("getPathletes {} ({})", category, LoggerUtils.whereFrom());
		List<Athlete> nMedalists = new ArrayList<>();
		for (Athlete med : medalists) {
			// need the right participation with the right category.
			Optional<Participation> part = med.getParticipations().stream()
			        .filter(p -> Objects.equals(p.getCategory().getCode(), category.getCode()))
			        .findFirst();
			if (part.isPresent()) {
				var particip = part.get();
				if (debug) {
					logger./**/debug("    {}\tS{} C{} T{} Sc{} {} {}", med.getAbbreviatedName(), particip.getSnatchRank(),
					        particip.getCleanJerkRank(), particip.getTotalRank(), particip.getCategoryScoreRank(), System.identityHashCode(particip),
					        System.identityHashCode(particip.getAthlete()));
				}
				nMedalists.add(new PAthlete(particip));
			}
		}
		return nMedalists;
	}

	private void reportCombined(List<Athlete> sortedAthletes, List<Athlete> sortedMen, List<Athlete> sortedWomen) {
		getOrCreateBean("mCombined");
		this.reportingBeans.put("mCombined", sortedMen);
		getOrCreateBean("wCombined");
		this.reportingBeans.put("wCombined", sortedWomen);
		getOrCreateBean("mwCombined");
		this.reportingBeans.put("mwCombined", sortedAthletes);
	}

	private void reportCustom(List<Athlete> sortedAthletes, List<Athlete> sortedMen, List<Athlete> sortedWomen) {
		// these are the per-age-group values
		getOrCreateBean("mCustom");
		this.reportingBeans.put("mCustom", sortedMen);
		getOrCreateBean("wCustom");
		this.reportingBeans.put("wCustom", sortedWomen);
		getOrCreateBean("mwCustom");
		this.reportingBeans.put("mwCustom", sortedAthletes);
	}

	private void reportTeamBest(List<Athlete> sortedAthletes, List<Athlete> sortedMen, List<Athlete> sortedWomen) {
		// these are the per-age-group values
		getOrCreateBean("mTeamBest");
		this.reportingBeans.put("mTeamBest", sortedMen);
		getOrCreateBean("wTeamBest");
		this.reportingBeans.put("wTeamBest", sortedWomen);
		getOrCreateBean("mwTeamBest");
		this.reportingBeans.put("mwTeamBest", sortedAthletes);
	}

	private void reportQAge(List<Athlete> sortedMen, List<Athlete> sortedWomen) {
		getOrCreateBean("mQAge");
		this.reportingBeans.put("mQAge", sortedMen);
		getOrCreateBean("wQAge");
		this.reportingBeans.put("wQAge", sortedWomen);
	}

	private void reportQPoints(List<Athlete> sortedMen, List<Athlete> sortedWomen) {
		getOrCreateBean("mQPoints");
		this.reportingBeans.put("mQPoints", sortedMen);
		getOrCreateBean("wQPoints");
		this.reportingBeans.put("wQPoints", sortedWomen);
	}

	private void reportSinclair(List<Athlete> sortedMen, List<Athlete> sortedWomen) {
		getOrCreateBean("mSinclair");
		this.reportingBeans.put("mSinclair", sortedMen);
		getOrCreateBean("wSinclair");
		this.reportingBeans.put("wSinclair", sortedWomen);
	}

	private void reportSMF(List<Athlete> sortedMen, List<Athlete> sortedWomen) {
		getOrCreateBean("mSMF");
		this.reportingBeans.put("mSMF", sortedMen);
		getOrCreateBean("wSMF");
		this.reportingBeans.put("wSMF", sortedWomen);
	}

	private void reportTeams(List<Athlete> sortedAthletes, List<Athlete> sortedMen,
	        List<Athlete> sortedWomen) {
		// only needed once
		this.reportingBeans.put("nbMen", sortedMen.size());
		this.reportingBeans.put("nbWomen", sortedWomen.size());
		this.reportingBeans.put("nbAthletes", sortedAthletes.size());
		// logger.trace("sortedMen {} sortedWomen {} sortedCombined {}", sortedMen.size(), sortedWomen.size(), sortedAthletes.size());

		// extract club lists
		TreeSet<String> teams = new TreeSet<>();
		for (Athlete curAthlete : sortedAthletes) {
			if (curAthlete.getTeam() != null) {
				teams.add(curAthlete.getTeam());
			}
		}

		getOrCreateBean("mTeam");
		this.reportingBeans.put("mTeam", sortedMen);
		getOrCreateBean("wTeam");
		this.reportingBeans.put("wTeam", sortedWomen);
		getOrCreateBean("mwTeam");
		this.reportingBeans.put("mwTeam", sortedAthletes);

		this.reportingBeans.put("clubs", teams);
		this.reportingBeans.put("nbClubs", teams.size());
		if (sortedMen.size() > 0) {
			this.reportingBeans.put("mClubs", teams);
		} else {
			this.reportingBeans.put("mClubs", new ArrayList<>());
		}
		if (sortedWomen.size() > 0) {
			this.reportingBeans.put("wClubs", teams);
		} else {
			this.reportingBeans.put("wClubs", new ArrayList<>());
		}
	}

	private void runInThread(Runnable runnable, int priority) {
		Thread t = new Thread(runnable);
		AtomicReference<Throwable> errorReference = new AtomicReference<>();
		t.setUncaughtExceptionHandler((th, ex) -> {
			errorReference.set(ex);
		});
		t.setPriority(priority);
		try {
			t.start();
			t.join();
			Throwable throwable = errorReference.get();
			if (throwable != null) {
				throw new RuntimeException(throwable);
			}
		} catch (InterruptedException e) {
			throw new RuntimeException(e);
		}
	}

	private void saveAthletes(FieldOfPlay fop, List<Athlete> updatedAthletes) {
		var msBefore = System.currentTimeMillis();
		int[] counts = new int[2]; // [0] = updated participations, [1] = total participations
		JPAService.runInTransaction(em -> {
			List<Long> ids = updatedAthletes.stream()
			        .map(Athlete::getId)
			        .filter(Objects::nonNull)
			        .distinct()
			        .toList();
			Map<Long, Athlete> existingById = new HashMap<>(ids.size() * 2);
			final int chunkSize = 200;
			for (int i = 0; i < ids.size(); i += chunkSize) {
				List<Long> chunk = ids.subList(i, Math.min(i + chunkSize, ids.size()));
				List<Athlete> loaded = em.createQuery(
				        "select distinct a from Athlete a left join fetch a.participations p where a.id in :ids",
				        Athlete.class)
				        .setParameter("ids", chunk)
				        .getResultList();
				for (Athlete existing : loaded) {
					existingById.put(existing.getId(), existing);
				}
			}

			for (Athlete a : updatedAthletes) {
				Athlete oldAthlete = a.getId() != null ? existingById.get(a.getId()) : null;
				if (oldAthlete == null) {
					BestAthleteRankingService.preserveRanks(null, a);
					em.merge(a);
					continue;
				}
				BestAthleteRankingService.preserveRanks(oldAthlete, a);
				Map<ParticipationId, Participation> managedById = new HashMap<>();
				for (Participation mp : oldAthlete.getParticipations()) {
					if (mp.getId() != null) {
						managedById.put(mp.getId(), mp);
					}
				}
				for (Participation updatedP : a.getParticipations()) {
					counts[1]++;
					Participation managedP = updatedP.getId() != null ? managedById.get(updatedP.getId()) : null;
					if (managedP == null) {
						em.merge(a);
						break;
					}
					boolean changed = false;
					if (managedP.getSnatchRank() != updatedP.getSnatchRank()) {
						managedP.setSnatchRank(updatedP.getSnatchRank());
						changed = true;
					}
					if (managedP.getCleanJerkRank() != updatedP.getCleanJerkRank()) {
						managedP.setCleanJerkRank(updatedP.getCleanJerkRank());
						changed = true;
					}
					if (managedP.getTotalRank() != updatedP.getTotalRank()) {
						managedP.setTotalRank(updatedP.getTotalRank());
						changed = true;
					}
					if (managedP.getCategoryScoreRank() != updatedP.getCategoryScoreRank()) {
						managedP.setCategoryScoreRank(updatedP.getCategoryScoreRank());
						changed = true;
					}
					if (managedP.getCategoryScoreKgDelta() != updatedP.getCategoryScoreKgDelta()) {
						managedP.setCategoryScoreKgDelta(updatedP.getCategoryScoreKgDelta());
						changed = true;
					}
					if (managedP.getCategoryScoreKgTop() != updatedP.getCategoryScoreKgTop()) {
						managedP.setCategoryScoreKgTop(updatedP.getCategoryScoreKgTop());
						changed = true;
					}
					if (managedP.getCombinedRank() != updatedP.getCombinedRank()) {
						managedP.setCombinedRank(updatedP.getCombinedRank());
						changed = true;
					}
					if (managedP.getCustomRank() != updatedP.getCustomRank()) {
						managedP.setCustomRank(updatedP.getCustomRank());
						changed = true;
					}
					if (changed) {
						counts[0]++;
					}
				}
			}
			return null;
		});
		logger.info("{}computeMedalsByCategory saving {}ms (updated={}/{})", FieldOfPlay.getLoggingName(fop),
		        System.currentTimeMillis() - msBefore, counts[0], counts[1]);
	}

	@SuppressWarnings({ "unchecked", "unused" })
	private void splitResultsByGroups(List<PAthlete> athletes) {
		// create one list per competition group
		for (Group g : GroupRepository.findAll()) {
			String name = g.getName();
			if (name != null) {
				this.reportingBeans.remove(name);
				this.reportingBeans.put(name, new ArrayList<>());
			}
		}

		AthleteSorter.displayOrder(athletes);
		for (Athlete a : athletes) {
			Group group = a.getGroup();
			if (group != null && group.getName() != null) {
				List<Athlete> list = (List<Athlete>) this.reportingBeans.get(group.getName());
				// logger.trace("adding {} to {}", a.getShortName(), group.getName());
				list.add(a);
			}
		}
		logger.debug("updated reporting data");
	}

	private void teamRankings(List<Athlete> athletes, String ageGroupPrefix, Championship championship) {
		clearTeamReportingBeans(ageGroupPrefix);
		doTeamRankings(athletes, ageGroupPrefix, true, championship);
	}

	/**
	 * Iterate over all age prefixes in the age division and accumulate results.
	 *
	 * @param athletes
	 * @param ageGroupPrefix
	 */
	private void teamRankingsForAgeDivision(Championship ad, List<Athlete> divisionAthletes) {
		if (ad == null) {
			return;
		}
		String adName = ad.getName();
		adName = adName != null ? adName : "";
		boolean explicitMixed = ad.isMixed();
		Set<Long> championshipCategoryIds = explicitMixed ? getChampionshipCategoryIds(ad) : Collections.emptySet();

		Map<String, List<Athlete>> byAgeGroup = new LinkedHashMap<>();
		for (Athlete a : divisionAthletes) {
			Category c = a.getCategory();
			AgeGroup ag = c != null ? c.getAgeGroup() : null;
			if (ag != null && ag.isActive() && ag.getCode() != null) {
				byAgeGroup.computeIfAbsent(ag.getCode(), k -> new ArrayList<>()).add(a);
			}
		}
		for (List<Athlete> athletes : byAgeGroup.values()) {
			doTeamRankings(athletes, adName, false, ad, championshipCategoryIds);
		}

		List<Athlete> sortedAthletes;
		List<Athlete> sortedMen;
		List<Athlete> sortedWomen;

		sortedMen = getOrCreateBean("mTeam" + adName);
		sortedWomen = getOrCreateBean("wTeam" + adName);
		sortedAthletes = getOrCreateBean("mwTeam" + adName);
		AthleteSorter.teamPointsOrder(sortedMen, Ranking.TOTAL);
		AthleteSorter.teamPointsOrder(sortedWomen, Ranking.TOTAL);
		if (explicitMixed) {
			AthleteSorter.teamPointsOrderMixed(sortedAthletes, Ranking.TOTAL);
		} else {
			AthleteSorter.teamPointsOrder(sortedAthletes, Ranking.TOTAL);
		}

		reportTeams(sortedAthletes, sortedMen, sortedWomen);

		sortedMen = getOrCreateBean("mCombined" + adName);
		sortedWomen = getOrCreateBean("wCombined" + adName);
		sortedAthletes = getOrCreateBean("mwCombined" + adName);
		AthleteSorter.teamPointsOrder(sortedMen, Ranking.SNATCH_CJ_TOTAL);
		AthleteSorter.teamPointsOrder(sortedWomen, Ranking.SNATCH_CJ_TOTAL);
		if (explicitMixed) {
			AthleteSorter.teamPointsOrderMixed(sortedAthletes, Ranking.SNATCH_CJ_TOTAL);
		} else {
			AthleteSorter.teamPointsOrder(sortedAthletes, Ranking.SNATCH_CJ_TOTAL);
		}

		reportCombined(sortedAthletes, sortedMen, sortedWomen);

		sortedMen = getOrCreateBean("mCustom" + adName);
		sortedWomen = getOrCreateBean("wCustom" + adName);
		sortedAthletes = getOrCreateBean("mwCustom" + adName);
		AthleteSorter.teamPointsOrder(sortedMen, Ranking.CUSTOM);
		AthleteSorter.teamPointsOrder(sortedWomen, Ranking.CUSTOM);
		if (explicitMixed) {
			AthleteSorter.teamPointsOrderMixed(sortedAthletes, Ranking.CUSTOM);
		} else {
			AthleteSorter.teamPointsOrder(sortedAthletes, Ranking.CUSTOM);
		}

		reportCustom(sortedAthletes, sortedMen, sortedWomen);

		sortedMen = getOrCreateBean("mTeamSinclair" + adName);
		sortedWomen = getOrCreateBean("wTeamSinclair" + adName);
		AthleteSorter.teamPointsOrder(sortedMen, Ranking.BW_SINCLAIR);
		AthleteSorter.teamPointsOrder(sortedWomen, Ranking.BW_SINCLAIR);

		reportSinclair(sortedMen, sortedWomen);

		sortedMen = getOrCreateBean("mTeamSMF" + adName);
		sortedWomen = getOrCreateBean("wTeamSMF" + adName);
		AthleteSorter.teamPointsOrder(sortedMen, Ranking.SMM);
		AthleteSorter.teamPointsOrder(sortedWomen, Ranking.SMM);

		reportSMF(sortedMen, sortedWomen);

		sortedMen = getOrCreateBean("mTeamQPoints" + adName);
		sortedWomen = getOrCreateBean("wTeamQPoints" + adName);
		AthleteSorter.teamPointsOrder(sortedMen, Ranking.QPOINTS);
		AthleteSorter.teamPointsOrder(sortedWomen, Ranking.QPOINTS);

		reportQPoints(sortedMen, sortedWomen);

		sortedMen = getOrCreateBean("mTeamQAge" + adName);
		sortedWomen = getOrCreateBean("wTeamQAge" + adName);
		AthleteSorter.teamPointsOrder(sortedMen, Ranking.QAGE);
		AthleteSorter.teamPointsOrder(sortedWomen, Ranking.QAGE);

		reportQAge(sortedMen, sortedWomen);

		Ranking bestScoring = ad.getScoringSystem() != null ? ad.getScoringSystem() : Championship.of(null).getScoringSystem();
		sortedMen = getOrCreateBean("mTeamBest" + adName);
		sortedWomen = getOrCreateBean("wTeamBest" + adName);
		sortedAthletes = getOrCreateBean("mwTeamBest" + adName);
		AthleteSorter.teamPointsOrder(sortedMen, bestScoring);
		AthleteSorter.teamPointsOrder(sortedWomen, bestScoring);
		if (explicitMixed) {
			AthleteSorter.teamPointsOrderMixed(sortedAthletes, bestScoring);
		} else {
			AthleteSorter.teamPointsOrder(sortedAthletes, bestScoring);
		}

		reportTeamBest(sortedAthletes, sortedMen, sortedWomen);
	}

	public boolean isMasters20kg() {
		return !imwa;
	}

	// public void setMasters20kg(boolean masters20kg) {
	// this.masters20kg = masters20kg;
	// }

	public LocalDate getCompetitionEndDate() {
		return competitionEndDate;
	}

	public void setCompetitionEndDate(LocalDate competitionEndDate) {
		this.competitionEndDate = competitionEndDate;
	}

	public boolean isImwa() {
		return this.imwa;
	}

	@JsonIgnore
	public boolean isEffectiveImwa() {
		return TcrrCompliance.imwaRules(this.imwa);
	}

	public void setImwa(boolean imwa) {
		this.imwa = imwa;
	}

	public List<Category> computeReferenceCategories(Gender g) {
		// logger.debug("all {}", AgeGroupRepository.findAll().stream()
		// .map(ag -> ag.getCode())
		// .collect(Collectors.joining(", ")));

		var ag = AgeGroupRepository.findFiltered("SR", g, null, null, false, 0, 0);
		List<Category> allCategories;
		if (ag.size() > 0) {
			allCategories = ag.get(0).getAllCategories();
		} else {
			allCategories = null;
		}
		return allCategories;
	}

	public Boolean getDeduct250g() {
		return this.deduct250g;
	}

	public void setDeduct250g(Boolean deduct250g) {
		this.deduct250g = deduct250g;
	}

	private static final ExecutorService RECOMPUTE_RANKS_EXECUTOR = Executors.newSingleThreadExecutor(r -> {
		Thread t = new Thread(r, "recompute-ranks");
		t.setDaemon(true);
		return t;
	});

	/**
	 * Runs {@link #recomputeAllAthleteRanks()} on a single worker thread, so requests from several pages are queued
	 * instead of rewriting the ranks concurrently. A failure is logged here, whether or not a page is still waiting.
	 */
	public static CompletableFuture<Void> recomputeAllAthleteRanksAsync() {
		return CompletableFuture.runAsync(Competition::recomputeAllAthleteRanks, RECOMPUTE_RANKS_EXECUTOR)
		        .whenComplete((ignored, error) -> {
			        if (error != null) {
				        Throwable cause = error instanceof CompletionException && error.getCause() != null
				                ? error.getCause()
				                : error;
				        logger.error("{}recomputeAllAthleteRanks failed", FieldOfPlay.getLoggingName(null), cause);
			        }
		        });
	}

	public static void recomputeAllAthleteRanks() {
		long t0 = System.currentTimeMillis();
		long[] timings = new long[3]; // [0]=nbAthletes, [1]=fetchMs, [2]=flushMs
		JPAService.runInTransaction(em -> {
			long f0 = System.currentTimeMillis();
			List<Athlete> athletes = AthleteRepository.findWeighedInWithParticipations(em);
			long f1 = System.currentTimeMillis();
			getCurrent().computeMedalsByCategory(null, athletes, false);
			long f2 = System.currentTimeMillis();
			em.flush();
			long f3 = System.currentTimeMillis();
			timings[0] = athletes.size();
			timings[1] = f1 - f0;
			timings[2] = f3 - f2;
			return null;
		});
		long t2 = System.currentTimeMillis();
		BestAthleteRankingService.recomputeAll();
		long t3 = System.currentTimeMillis();
		logger.info("{}recomputeAllAthleteRanks nbAthletes={} fetch={}ms medals={}ms (flush={}ms) bestAthlete={}ms total={}ms",
		        FieldOfPlay.getLoggingName(null), timings[0], timings[1], (t2 - t0) - timings[1], timings[2],
		        t3 - t2, t3 - t0);
	}


}
