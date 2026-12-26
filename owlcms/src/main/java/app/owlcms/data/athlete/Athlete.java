/*******************************************************************************
 * Copyright © 2009-present Jean-François Lamy
 *
 * Licensed under the Non-Profit Open Software License version 3.0  ("NPOSL-3.0")
 * License text at https://opensource.org/licenses/NPOSL-3.0
 *******************************************************************************/

package app.owlcms.data.athlete;

import java.text.DecimalFormat;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import javax.persistence.Cacheable;
import javax.persistence.CascadeType;
import javax.persistence.Column;
import javax.persistence.Convert;
import javax.persistence.Entity;
import javax.persistence.EnumType;
import javax.persistence.Enumerated;
import javax.persistence.FetchType;
import javax.persistence.Id;
import javax.persistence.JoinColumn;
import javax.persistence.ManyToOne;
import javax.persistence.OneToMany;
import javax.persistence.Transient;

import org.apache.commons.codec.binary.StringUtils;
import org.apache.commons.lang3.ObjectUtils;
import org.hibernate.annotations.DynamicUpdate;
import org.slf4j.LoggerFactory;

import com.fasterxml.jackson.annotation.JsonIdentityInfo;
import com.fasterxml.jackson.annotation.JsonIdentityReference;
import com.fasterxml.jackson.annotation.JsonGetter;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonPropertyOrder;
import com.fasterxml.jackson.annotation.JsonSetter;
import com.fasterxml.jackson.annotation.ObjectIdGenerators;

import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import app.owlcms.apputils.JpaJsonConverter;
import app.owlcms.data.agegroup.AgeGroup;
import app.owlcms.data.agegroup.Championship;
import app.owlcms.data.agegroup.MedalPolicy;
import app.owlcms.data.athleteSort.AthleteSorter;
import app.owlcms.data.athleteSort.Ranking;
import app.owlcms.data.athleteSort.ScoreboardRankData;
import app.owlcms.data.category.Category;
import app.owlcms.data.category.CategoryRepository;
import app.owlcms.data.category.IWFCategories;
import app.owlcms.data.category.Participation;
import app.owlcms.data.category.RegistrationPreferenceComparator;
import app.owlcms.data.category.RobiCategories;
import app.owlcms.data.competition.Competition;
import app.owlcms.data.config.Config;
import app.owlcms.data.config.FeatureSwitch;
import app.owlcms.data.group.DisplayGroup;
import app.owlcms.data.group.Group;
import app.owlcms.data.scoring.AgeFactors;
import app.owlcms.data.scoring.GAMX2;
import app.owlcms.data.scoring.GAMX2.Lift;
import app.owlcms.data.scoring.GAMX2.Variant;
import app.owlcms.data.scoring.QPoints;
import app.owlcms.data.scoring.SinclairCoefficients;
import app.owlcms.fieldofplay.FOPState;
import app.owlcms.fieldofplay.FieldOfPlay;
import app.owlcms.fieldofplay.LiftOrderInfo;
import app.owlcms.fieldofplay.LiftOrderReconstruction;
import app.owlcms.i18n.Translator;
import app.owlcms.init.OwlcmsSession;
import app.owlcms.spreadsheet.JXLSWorkbookStreamSource;
import app.owlcms.spreadsheet.RAthlete;
import app.owlcms.utils.DateTimeUtils;
import app.owlcms.utils.HtmlSanitizer;
import app.owlcms.utils.IdUtils;
import app.owlcms.utils.LoggerUtils;
import app.owlcms.utils.URLUtils;
import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;

/**
 * This class stores all the information related to a particular athlete.
 * <p>
 * This class is an example of what not to do. This was designed prior reaching
 * a proper understanding of Hibernate/JPA and of proper separation between
 * Vaadin
 * Containers and persistence frameworks. Live and Learn.
 * <p>
 * All persistent properties are managed by Java Persistance annotations.
 * "Field" access mode is used, meaning that it is the values of the fields that
 * are
 * stored, and not the values returned by the getters. Note that it is often
 * necessary to know when a value has been captured or not -- this is why values
 * are
 * stored as Integers or Doubles, so that we can use null to indicate that a
 * value has not been captured.
 * </p>
 * <p>
 * This allows us to use the getters to return the values as they will be
 * displayed by the application
 * </p>
 * <p>
 * Computed values are exposed through JavaBeans getters. Since persistence uses
 * field access, persistence annotations belong on fields rather than getters.
 * </p>
 * <p>
 * This class uses events to notify interested user interface components that
 * fields or computed values have changed. In this way the user interface does
 * not
 * have to know that the category field on the screen is dependent on the
 * bodyweight and the gender -- all the dependency logic is kept at the business
 * object
 * level.
 * </p>
 */

// must be listed in app.owlcms.data.jpa.JPAService.entityClassNames()
@Entity
@Cacheable
@DynamicUpdate
@JsonIdentityInfo(generator = ObjectIdGenerators.PropertyGenerator.class, property = "id")
@JsonIgnoreProperties(ignoreUnknown = true, value = { "hibernateLazyInitializer", "logger" })
@JsonPropertyOrder({ "id", "participations", "category", "ligibleForIndividualRanking", "individualEligibilityStatus" })
public class Athlete {
	@JsonIgnore
	private static QPoints qPointsCoefficients = new QPoints(2023);
	@JsonIgnore
	private static final ObjectMapper EXTRA_MAPPER = new ObjectMapper();
	@JsonIgnore
	public static SinclairCoefficients sinclairProperties2020;
	@JsonIgnore
	private static SinclairCoefficients sinclairProperties2024;
	@JsonIgnore
	private static SinclairCoefficients sinclairProperties2028;
	static private boolean skipValidationsDuringImport = false;
	private static final int YEAR = LocalDateTime.now().getYear();
	/**
	 * Start number given to athletes of a session who did not weigh in, once someone in the session has weighed in.
	 * They are then treated as if they had no session when deciding whether a category is finished.
	 */
	public static final int NOT_LIFTING_START_NUMBER = -1;

	public static void conditionalCopy(Athlete dest, Athlete src, boolean copyResults, boolean copyChanges,
			boolean copyId) {
		conditionalCopy(dest, src, copyResults, copyChanges, copyId, true);
	}

	/**
	 * @param copyMetadata false when saving lifting data: names and federation codes belong to the metadata save and
	 *                     must not be written back from a copy made when a form was opened.
	 */
	public static void conditionalCopy(Athlete dest, Athlete src, boolean copyResults, boolean copyChanges,
			boolean copyId, boolean copyMetadata) {
		// System.err./**/println("> conditionalCopy");
		boolean validation = dest.isValidation();
		Level prevSrcLevel = src.getLogger().getLevel();
		Level prevDestLevel = dest.getLogger().getLevel();
		try {
			if (copyId) {
				dest.setId(src.getId());
			}
			dest.setValidation(false);
			dest.setLoggerLevel(Level.OFF);

			// System.err./**/println(">> conditionalCopy nb Participations " +
			// dest.getParticipations().size());
			// dest.getParticipations().forEach(p -> {
			// System.err./**/println(">> dest="+dest.getId()+" src="+src.getId()+"
			// p.getAthlete="+p.getAthlete().getId());
			// });

			if (copyMetadata) {
				dest.setLastName(src.getLastName());
				dest.setFirstName(src.getFirstName());
				dest.setPreferredLastName(src.getPreferredLastName());
				dest.setPreferredFirstName(src.getPreferredFirstName());
				dest.setSpeakerNotes(src.getSpeakerNotes());
			}
			dest.setIsoBirthDate(src.getIsoBirthDate());

			if (copyChanges) {
				// System.err./**/println(">> copying bodyweight "+src.getBodyWeight());
				dest.setBodyWeight(src.getBodyWeight());
			} else {
				// System.err./**/println(">> NOT copying bodyweight "+src.getBodyWeight() +
				// "\n" + LoggerUtils.stackTrace());
			}

			dest.setGroup(src.getGroup());
			// System.err./**/println(">> conditionalCopy copied group " + dest.getGroup());
			dest.setStartNumber(src.getStartNumber());
			dest.setLotNumber(src.getLotNumber());

			dest.setGender(src.getGender());
			dest.computeCategory(src.getCategory());

			if (copyChanges) {
				dest.setEntryTotal(src.getEntryTotal());
				dest.setSnatch1Declaration(src.getSnatch1Declaration());
				dest.setSnatch1Change1(src.getSnatch1Change1());
				dest.setSnatch1Change2(src.getSnatch1Change2());
			}
			if (copyResults) {
				dest.setSnatch1ActualLift(src.getSnatch1ActualLift());
				dest.setSnatch1Decisions(src.getSnatch1Decisions());
				dest.setSnatch1JuryDeliberation(src.getSnatch1JuryDeliberation());
				dest.setSnatch1Challenge(src.getSnatch1Challenge());
				dest.setSnatch1LiftTime(src.getSnatch1LiftTime());
			}

			if (copyChanges) {
				dest.setSnatch2AutomaticProgression(src.getSnatch2AutomaticProgression());
				dest.setSnatch2Declaration(src.getSnatch2Declaration());
				dest.setSnatch2Change1(src.getSnatch2Change1());
				dest.setSnatch2Change2(src.getSnatch2Change2());
			}
			if (copyResults) {
				dest.setSnatch2ActualLift(src.getSnatch2ActualLift());
				dest.setSnatch2Decisions(src.getSnatch2Decisions());
				dest.setSnatch2JuryDeliberation(src.getSnatch2JuryDeliberation());
				dest.setSnatch2Challenge(src.getSnatch2Challenge());
				dest.setSnatch2LiftTime(src.getSnatch2LiftTime());
			}

			if (copyChanges) {
				dest.setSnatch3AutomaticProgression(src.getSnatch3AutomaticProgression());
				dest.setSnatch3Declaration(src.getSnatch3Declaration());
				dest.setSnatch3Change1(src.getSnatch3Change1());
				dest.setSnatch3Change2(src.getSnatch3Change2());
			}
			if (copyResults) {
				dest.setSnatch3ActualLift(src.getSnatch3ActualLift());
				dest.setSnatch3Decisions(src.getSnatch3Decisions());
				dest.setSnatch3JuryDeliberation(src.getSnatch3JuryDeliberation());
				dest.setSnatch3Challenge(src.getSnatch3Challenge());
				dest.setSnatch3LiftTime(src.getSnatch3LiftTime());
			}

			if (copyChanges) {
				dest.setCleanJerk1Declaration(src.getCleanJerk1Declaration());
				dest.setCleanJerk1Change1(src.getCleanJerk1Change1());
				dest.setCleanJerk1Change2(src.getCleanJerk1Change2());
			}
			if (copyResults) {
				dest.setCleanJerk1ActualLift(src.getCleanJerk1ActualLift());
				dest.setCleanJerk1Decisions(src.getCleanJerk1Decisions());
				dest.setCleanJerk1JuryDeliberation(src.getCleanJerk1JuryDeliberation());
				dest.setCleanJerk1Challenge(src.getCleanJerk1Challenge());
				dest.setCleanJerk1LiftTime(src.getCleanJerk1LiftTime());
			}

			if (copyChanges) {
				dest.setCleanJerk2AutomaticProgression(src.getCleanJerk2AutomaticProgression());
				dest.setCleanJerk2Declaration(src.getCleanJerk2Declaration());
				dest.setCleanJerk2Change1(src.getCleanJerk2Change1());
				dest.setCleanJerk2Change2(src.getCleanJerk2Change2());
			}
			if (copyResults) {
				dest.setCleanJerk2ActualLift(src.getCleanJerk2ActualLift());
				dest.setCleanJerk2Decisions(src.getCleanJerk2Decisions());
				dest.setCleanJerk2JuryDeliberation(src.getCleanJerk2JuryDeliberation());
				dest.setCleanJerk2Challenge(src.getCleanJerk2Challenge());
				dest.setCleanJerk2LiftTime(src.getCleanJerk2LiftTime());
			}

			if (copyChanges) {
				dest.setCleanJerk3AutomaticProgression(src.getCleanJerk3AutomaticProgression());
				dest.setCleanJerk3Declaration(src.getCleanJerk3Declaration());
				dest.setCleanJerk3Change1(src.getCleanJerk3Change1());
				dest.setCleanJerk3Change2(src.getCleanJerk3Change2());
			}
			if (copyResults) {
				dest.setCleanJerk3ActualLift(src.getCleanJerk3ActualLift());
				dest.setCleanJerk3Decisions(src.getCleanJerk3Decisions());
				dest.setCleanJerk3JuryDeliberation(src.getCleanJerk3JuryDeliberation());
				dest.setCleanJerk3Challenge(src.getCleanJerk3Challenge());
				dest.setCleanJerk3LiftTime(src.getCleanJerk3LiftTime());
			}

			if (copyResults) {
				dest.setLiftVotes(src.getLiftVotes());
				dest.setCustomScore(src.getCustomScore());
			}

			dest.setForcedAsCurrent(src.isForcedAsCurrent());
			dest.setCoach(src.getCoach());
			dest.setCustom1(src.getCustom1());
			dest.setCustom2(src.getCustom2());
			dest.setExtraJson(src.getExtraJson());
			if (copyMetadata) {
				dest.setFederationCodes(src.getFederationCodes());
			}

			if (copyResults) {
				// Category-specific results are in the participation objects
				// Category-independent scores are here




				dest.setTeamSinclairRank(src.getTeamSinclairRank());









			}
		} catch (Exception e) {
			LoggerUtils.logError((Logger) LoggerFactory.getLogger(Athlete.class), e);
			throw e;
		} finally {
			dest.setValidation(validation);
			dest.setLoggerLevel(prevDestLevel);
			src.setLoggerLevel(prevSrcLevel);
		}
	}

	/**
	 * Checks if is empty.
	 *
	 * @param value the value
	 * @return true, if is empty
	 */
	public static boolean isEmpty(String value) {
		return (value == null) || value.trim().isEmpty();
	}

	/**
	 * @return the skipValidationsDuringImport
	 */
	public static boolean isSkipValidationsDuringImport() {
		return skipValidationsDuringImport;
	}

	/**
	 * Return the last non-zero item
	 *
	 * @param items the items
	 * @return the integer
	 */
	public static Integer last(Integer... items) {
		int lastIndex = items.length - 1;
		while (lastIndex >= 0) {
			if (items[lastIndex] > 0) {
				return items[lastIndex];
			}
			lastIndex--;
		}
		return 0;
	}

	/**
	 * @param skipValidationsDuringImport the skipValidationsDuringImport to set
	 */
	public static void setSkipValidationsDuringImport(boolean importAsIs) {
		Athlete.skipValidationsDuringImport = importAsIs;
	}

	/**
	 * Zero if invalid.
	 *
	 * @param value the value
	 * @return the int
	 */
	public static int zeroIfInvalid(String value) {
		try {
			return Integer.valueOf(value);
		} catch (NumberFormatException nfe) {
			return 0;
		}
	}

	public static Integer nullIfInvalid(String value) {
		try {
			return Integer.valueOf(value);
		} catch (NumberFormatException nfe) {
			return null;
		}
	}

	@Transient
	protected final Logger logger = (Logger) LoggerFactory.getLogger(Athlete.class);
	/**
	 * We cannot always rely on the session to be present and give us a valid Fop.
	 * LoadGroup should set the Fop.
	 */
	@Transient
	@JsonIgnore
	public FieldOfPlay fop;
	@Transient
	@JsonIgnore
	protected final Logger timingLogger = (Logger) LoggerFactory.getLogger("TimingLogger");
	@Transient
	@JsonIgnore
	DecimalFormat df = null;
	@Transient
	@JsonIgnore
	Integer liftOrderRank = 0;
	@Deprecated
	@JsonIgnore
	private Integer ageAdjustedTotalRank;
	private Double bodyWeight = null;
	private Double scaleWeight = null;
	/*
	 * eager does not hurt for us.
	 * https://vladmihalcea.com/the-best-way-to-map-a-onetomany-association-with-jpa
	 * -and-hibernate/
	 */
	@ManyToOne(cascade = { CascadeType.MERGE,
			CascadeType.REFRESH }, optional = true, fetch = FetchType.LAZY)
	@JoinColumn(name = "fk_categ", nullable = true)
	@JsonProperty(index = 300)
	@JsonIdentityReference(alwaysAsId = true)
	private Category category = null;

	// Hibernate bug workaround. The following property is kept but unused --
	// if it is made transient but the column is present in database hibernate
	// complains
	// (it should remove it from the schema).
	@Column(columnDefinition = "boolean default false")
	private Boolean categoryDone = false;
	@Transient
	@JsonIgnore
	@Column(columnDefinition = "boolean default false")
	private Boolean categoryFinished = false;
	@Deprecated
	@JsonIgnore
	@Column(columnDefinition = "integer default 0")
	private int catSinclairRank;
	@Transient
	@JsonIgnore
	private boolean checkTiming;
	private String cleanJerk1ActualLift;
	private Boolean cleanJerk1Challenge;
	private String cleanJerk1Change1;
	private String cleanJerk1Change2;
	private String cleanJerk1Declaration;
	@Convert(converter = JpaJsonConverter.class)
	private ArrayList<Boolean> cleanJerk1Decisions;
	private Boolean cleanJerk1JuryDeliberation;
	@Column(name = "isoCleanJerk1LiftTime", length = 23)
	private LocalDateTime cleanJerk1LiftTime;
	private String cleanJerk2ActualLift;
	private Boolean cleanJerk2Challenge;
	private String cleanJerk2Change1;
	private String cleanJerk2Change2;
	private String cleanJerk2Declaration;
	@Convert(converter = JpaJsonConverter.class)
	private ArrayList<Boolean> cleanJerk2Decisions;
	private Boolean cleanJerk2JuryDeliberation;
	@Column(name = "isoCleanJerk2LiftTime", length = 23)
	private LocalDateTime cleanJerk2LiftTime;
	private String cleanJerk3ActualLift;
	private Boolean cleanJerk3Challenge;
	private String cleanJerk3Change1;
	private String cleanJerk3Change2;
	private String cleanJerk3Declaration;
	@Convert(converter = JpaJsonConverter.class)
	private ArrayList<Boolean> cleanJerk3Decisions;
	private Boolean cleanJerk3JuryDeliberation;
	@Column(name = "isoCleanJerk3LiftTime", length = 23)
	private LocalDateTime cleanJerk3LiftTime;
	private String coach;
	@Column(columnDefinition = "integer default 0")
	private int combinedRank;
	private String custom1;
	private String custom2;
	private Double customScore;
	/** votes and jury decision on each lift; the referee decisions are also kept in the per-lift columns */
	@Column(name = "liftVotes", columnDefinition = "TEXT")
	@Convert(converter = LiftVotesConverter.class)
	private LiftVotes liftVotes;
	@Column(name = "extra", columnDefinition = "TEXT")
	@JsonIgnore
	private String extra;
	@Column(columnDefinition = "boolean default true")
	private boolean eligibleForIndividualRanking = true;

	// New enum status indicating reason for ineligibility or null when eligible
	@Column(name = "eligible_for_individual_ranking_status", columnDefinition = "varchar(64)")
	@Enumerated(EnumType.STRING)
	private EligibleForIndividualRankingStatus individualEligibilityStatus = null;
	private boolean eligibleForTeamRanking = true;
	private String federationCodes;
	private String firstName = "";
	/** The forced as current. */
	@Column(columnDefinition = "boolean default false")
	private boolean forcedAsCurrent = false;
	/** One minute is added to each countdown given to this athlete. */
	@Column(columnDefinition = "boolean default false")
	private boolean extraTime = false;
	private String isoBirthDate;
	@Transient
	@JsonIgnore
	private boolean isoBirthDateImported;
	@Deprecated
	@JsonIgnore
	@Column(columnDefinition = "integer default 0", name = "gmaxRank")
	private Integer gamxRank;
	@Deprecated
	@JsonIgnore
	@Column(columnDefinition = "integer default 0", name = "gamxMRank")
	private Integer gamxMRank;
	@Deprecated
	@JsonIgnore
	@Column(columnDefinition = "integer default 0", name = "gamxURank")
	private Integer gamxURank;
	@Deprecated
	@JsonIgnore
	@Column(columnDefinition = "integer default 0", name = "gamxARank")
	private Integer gamxARank;
	private Gender gender = null; // $NON-NLS-1$
	@ManyToOne(cascade = { CascadeType.PERSIST,
			CascadeType.REFRESH }, optional = true, fetch = FetchType.EAGER)
	@JoinColumn(name = "fk_group", nullable = true)
	private Group group;
	@Id
	// @GeneratedValue(strategy = GenerationType.AUTO)
	private Long id;
	private String lastName = "";
	/** Shown and announced instead of the last name; null when the registration name is used. */
	private String preferredLastName;
	/** Shown and announced instead of the first name; null when the registration name is used. */
	private String preferredFirstName;
	/** For the speaker only (pronunciation, for example), never shown to the public. */
	@Column(name = "speakerNotes", columnDefinition = "TEXT")
	private String speakerNotes;
	private Integer lotNumber = null;
	private String membership = "";
	@JsonIgnore
	private Long metadataUpdatedAt;
	@Transient
	@JsonIgnore
	private final Level NORMAL_LEVEL = Level.INFO;
	@OneToMany(mappedBy = "athlete", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.EAGER)
	@JsonProperty(index = 200)
	private List<Participation> participations = new ArrayList<>();
	private Integer personalBestCleanJerk;
	private Integer personalBestSnatch;
	private Integer personalBestTotal;
	/**
	 * body weight inferred from category, used until real bodyweight is known.
	 */
	private Double presumedBodyWeight;
	@Deprecated
	@JsonIgnore
	@Column(columnDefinition = "integer default 0")
	private int qAgeRank;
	@Deprecated
	@JsonIgnore
	@Column(columnDefinition = "integer default 0")
	private Integer qPointsRank;
	@Deprecated
	@JsonIgnore
	@Column(columnDefinition = "integer default 0")
	private Integer catQPointsRank;
	@Deprecated
	@JsonIgnore
	@Column(columnDefinition = "integer default 0")
	private Integer catGAMXRank;
	private Integer qualifyingTotal = 0;
	@Deprecated
	@JsonIgnore
	private Integer robiRank;
	@Deprecated
	@JsonIgnore
	private Integer sinclairRank;
	@Deprecated
	@JsonIgnore
	@Column(name = "smmRank", columnDefinition = "integer default 0")
	private int smhfRank;
	private String snatch1ActualLift;
	private Boolean snatch1Challenge;
	private String snatch1Change1;
	private String snatch1Change2;
	/**
	 * Using separate fields is brute force, but having embedded classes does not
	 * bring much and we don't want joins or other such logic for the Athlete card.
	 * Since the Athlete card is 6 x 4 items, we take the simple route.
	 *
	 * The use of Strings is historical. It was extremely cumbersome to handle
	 * conversions to/from Integer in Vaadin 6 circa 2009, and migration of
	 * databases
	 * would be annoying to users.
	 */
	private String snatch1Declaration;
	@Convert(converter = JpaJsonConverter.class)
	private ArrayList<Boolean> snatch1Decisions;
	private Boolean snatch1JuryDeliberation;
	@Column(name = "isoSnatch1LiftTime", length = 23)
	private LocalDateTime snatch1LiftTime;
	private String snatch2ActualLift;
	private Boolean snatch2Challenge;
	private String snatch2Change1;
	private String snatch2Change2;
	private String snatch2Declaration;
	@Convert(converter = JpaJsonConverter.class)
	private ArrayList<Boolean> snatch2Decisions;
	private Boolean snatch2JuryDeliberation;
	@Column(name = "isoSnatch2LiftTime", length = 23)
	private LocalDateTime snatch2LiftTime;
	private String snatch3ActualLift;
	private Boolean snatch3Challenge;
	private String snatch3Change1;
	private String snatch3Change2;
	private String snatch3Declaration;
	@Convert(converter = JpaJsonConverter.class)
	private ArrayList<Boolean> snatch3Decisions;
	private Boolean snatch3JuryDeliberation;
	@Column(name = "isoSnatch3LiftTime", length = 23)
	private LocalDateTime snatch3LiftTime;
	@Transient
	@JsonIgnore
	private boolean startingTotalViolation = false;
	private Integer startNumber = null;
	private String subCategory;
	private String team = "";
	private Integer teamCleanJerkRank;
	private Integer teamCombinedRank;
	private Integer teamCustomRank;
	private Integer teamRobiRank;
	private Integer teamSinclairRank;
	private Integer teamSnatchRank;
	private Integer teamTotalRank;
	@Transient
	@JsonIgnore
	private Participation mainRankings = null;
	@Transient
	@JsonIgnore
	private boolean validation = true;
	@Transient
	@JsonIgnore
	protected boolean fixNames = false;

	/**
	 * Instantiates a new athlete.
	 */
	public Athlete() {
		setId(IdUtils.getTimeBasedId());
		this.validation = true;
		this.timingLogger.setLevel(Level.WARN);
		this.fixNames = fixNamesP();
	}

	protected boolean fixNamesP() {
		return !FeatureSwitch.DONT_FIX_NAMES.isEffective();
	}

	public void addEligibleCategory(Category category) {
		addEligibleCategory(category, true);
	}

	public void addEligibleCategory(Category category, boolean teamMember) {
		addEligibleCategory(category, teamMember, false);
	}

	public void addEligibleCategory(Category category, boolean teamMember, boolean mixedTeamMember) {
		if (category == null) {
			return;
		}
		Participation participation = new Participation(this, category);
		participation.setTeamMember(teamMember);
		participation.setMixedTeamMember(mixedTeamMember);

		if (this.participations == null) {
			setParticipations(new ArrayList<>());
			setMainRankings(null);
		}
		removeCurrentAthleteCategoryParticipation(category, this.participations);
		this.participations.add(participation);
		setParticipations(this.participations);

		List<Participation> categoryParticipations = category.getParticipations();
		if (categoryParticipations == null) {
			categoryParticipations = new ArrayList<>();
		}
		removeCurrentAthleteCategoryParticipation(category, categoryParticipations);
		categoryParticipations.add(participation);
		category.setParticipations(categoryParticipations);
	}

	public void checkParticipations() {
		for (Iterator<Participation> iterator = this.participations.iterator(); iterator.hasNext();) {
			Participation p = iterator.next();
			if (p.getAthlete() == null || p.getAthlete().getId() == null || p.getCategory() == null
					|| p.getCategory().getId() == null) {
				iterator.remove();
				continue;
			}
		}
	}

	public void clearLifts() {
		String cj1Decl = this.getCleanJerk1Declaration();
		String sn1Decl = this.getSnatch1Declaration();
		boolean validate = this.isValidation();
		Level prevLevel = this.getLogger().getLevel();
		try {
			this.setValidation(false);
			this.setLoggerLevel(Level.OFF);

			this.setCleanJerk1Declaration("");
			this.setCleanJerk1AutomaticProgression("");
			this.setCleanJerk1Change1("");
			this.setCleanJerk1Change2("");
			this.setCleanJerk1ActualLift(null);
			this.setCleanJerk1Decisions(null);
			this.setCleanJerk1JuryDeliberation(null);
			this.setCleanJerk1Challenge(null);
			this.setCleanJerk1LiftTime(null);

			this.setCleanJerk2Declaration("");
			this.setCleanJerk2AutomaticProgression("");
			this.setCleanJerk2Change1("");
			this.setCleanJerk2Change2("");
			this.setCleanJerk2ActualLift(null);
			this.setCleanJerk2Decisions(null);
			this.setCleanJerk2JuryDeliberation(null);
			this.setCleanJerk2Challenge(null);
			this.setCleanJerk2LiftTime(null);

			this.setCleanJerk3Declaration("");
			this.setCleanJerk3AutomaticProgression("");
			this.setCleanJerk3Change1("");
			this.setCleanJerk3Change2("");
			this.setCleanJerk3ActualLift(null);
			this.setCleanJerk3Decisions(null);
			this.setCleanJerk3JuryDeliberation(null);
			this.setCleanJerk3Challenge(null);
			this.setCleanJerk3LiftTime(null);

			this.setSnatch1Declaration("");
			this.setSnatch1AutomaticProgression("");
			this.setSnatch1Change1("");
			this.setSnatch1Change2("");
			this.setSnatch1ActualLift(null);
			this.setSnatch1Decisions(null);
			this.setSnatch1JuryDeliberation(null);
			this.setSnatch1Challenge(null);
			this.setSnatch1LiftTime(null);

			this.setSnatch2Declaration("");
			this.setSnatch2AutomaticProgression("");
			this.setSnatch2Change1("");
			this.setSnatch2Change2("");
			this.setSnatch2ActualLift(null);
			this.setSnatch2Decisions(null);
			this.setSnatch2JuryDeliberation(null);
			this.setSnatch2Challenge(null);
			this.setSnatch2LiftTime(null);

			this.setSnatch3Declaration("");
			this.setSnatch3AutomaticProgression("");
			this.setSnatch3Change1("");
			this.setSnatch3Change2("");
			this.setSnatch3ActualLift(null);
			this.setSnatch3Decisions(null);
			this.setSnatch3JuryDeliberation(null);
			this.setSnatch3Challenge(null);
			this.setSnatch3LiftTime(null);

			this.setSnatch1Declaration(sn1Decl);
			this.setCleanJerk1Declaration(cj1Decl);
			this.setLiftVotes(null);
		} finally {
			this.setValidation(validate);
			this.setLoggerLevel(prevLevel);
		}
	}

	public void clearBodyWeight() {
		boolean validate = this.isValidation();
		Level prevLevel = this.getLogger().getLevel();
		try {
			this.setValidation(false);
			this.setLoggerLevel(Level.OFF);
			this.setBodyWeight(null);
		} finally {
			this.setValidation(validate);
			this.setLoggerLevel(prevLevel);
		}
	}

	public void clearWeighIn() {
		boolean validate = this.isValidation();
		Level prevLevel = this.getLogger().getLevel();
		try {
			this.setValidation(false);
			this.setLoggerLevel(Level.OFF);
			this.setBodyWeight(null);
			this.setSnatch1Declaration("");
			this.setCleanJerk1Declaration("");
			this.setStartNumber(0);
		} finally {
			this.setValidation(validate);
			this.setLoggerLevel(prevLevel);
		}
	}

	/**
	 * Gets the custom score.
	 *
	 * @return the custom score
	 */
	@JsonIgnore
	public Double computedCategoryScore() {
		AgeGroup ageGroup = getAgeGroup();

		if (ageGroup == null) {
			return 0.0;
		}
		Ranking scoringSystem = ageGroup.getComputedScoringSystem();
		if (scoringSystem != null) {
			var score = Ranking.getRankingValue(this, scoringSystem);
			// logger.debug("computing category score for athlete {} ageGroup={}
			// scoringSystem={} score={} {}",
			// this.getAbbreviatedName(), ageGroup, scoringSystem, score,
			// this.getClass().getSimpleName());
			return score;
		} else {
			return 0.0;
		}
	}

	public void computeMainAndEligibleCategories() {
		Double weight = this.getBodyWeight();
		Integer age = this.getAge();
		if (weight == null || weight < 0.01) {
			Double presumedBodyWeight = this.getPresumedBodyWeight();
			if (presumedBodyWeight != null) {
				weight = presumedBodyWeight - 0.01D;
				if (age == null || age == 0) {
					// try to set category to match sheet, with coherent eligibles
					if (this.category != null) {
						age = this.category.getAgeGroup().getMaxAge();
					}
				}
				List<Category> categories = CategoryRepository.doFindEligibleCategories(this, this.getGender(), age,
						weight,
						this.qualifyingTotal);
				setEligibles(this, categories);
				this.computeCategory(bestMatch(categories));
			}
		} else {
			List<Category> categories = CategoryRepository.doFindEligibleCategories(this, this.getGender(), age, weight,
					this.qualifyingTotal);
			setEligibles(this, categories);
			this.computeCategory(bestMatch(categories));
		}
	}

	/**
	 * for an Athlete, this will be the participation to the registration category
	 *
	 * for a PAthlete, this will be the participation to the PAthlete's category. A
	 * PAthlete only has one registration.
	 */
	public void computeMainRankings() {
		// needs to be called in setParticipations and setCategory.
		Participation curRankings = null;
		List<Participation> participations2 = getParticipations();
		for (Participation eligible : participations2) {
			Category eligibleCat = eligible.getCategory();
			if (this.category != null && eligibleCat != null) {
				String eligibleCode = eligibleCat.getComputedCode();
				String catCode = this.category.getComputedCode();
				if (StringUtils.equals(eligibleCode, catCode)) {
					curRankings = eligible;
					break;
				}
			}
		}
		setMainRankings(curRankings);
	}

	/**
	 * Records a lift with the current decision time, including simulated lifts in tests.
	 *
	 * @param liftNo
	 * @param weight
	 */
	public void doLift(int liftNo, final String weight) {
		recordLift(liftNo, weight, LocalDateTime.now());
	}

	public void setActualLift(int liftNo, String weight) {
		switch (liftNo) {
			case 1:
				setSnatch1ActualLift(weight);
				break;
			case 2:
				setSnatch2ActualLift(weight);
				break;
			case 3:
				setSnatch3ActualLift(weight);
				break;
			case 4:
				setCleanJerk1ActualLift(weight);
				break;
			case 5:
				setCleanJerk2ActualLift(weight);
				break;
			case 6:
				setCleanJerk3ActualLift(weight);
				break;
			default:
				throw new IllegalArgumentException("Invalid attempt: " + liftNo);
		}
	}

	@JsonIgnore
	public void setChallenge(int liftNo, Boolean decision) {
		switch (liftNo) {
			case 1 -> setSnatch1Challenge(decision);
			case 2 -> setSnatch2Challenge(decision);
			case 3 -> setSnatch3Challenge(decision);
			case 4 -> setCleanJerk1Challenge(decision);
			case 5 -> setCleanJerk2Challenge(decision);
			case 6 -> setCleanJerk3Challenge(decision);
			default -> throw new IllegalArgumentException("Invalid attempt: " + liftNo);
		}
	}

	@JsonIgnore
	public void setDecisions(int liftNo, List<Boolean> decisions) {
		switch (liftNo) {
			case 1 -> setSnatch1Decisions(decisions);
			case 2 -> setSnatch2Decisions(decisions);
			case 3 -> setSnatch3Decisions(decisions);
			case 4 -> setCleanJerk1Decisions(decisions);
			case 5 -> setCleanJerk2Decisions(decisions);
			case 6 -> setCleanJerk3Decisions(decisions);
			default -> throw new IllegalArgumentException("Invalid attempt: " + liftNo);
		}
	}

	/**
	 * @param liftNo 1..6
	 * @return the referee decisions recorded for that lift, null when none were recorded (decision entered by the
	 *         announcer or a single input)
	 */
	@JsonIgnore
	public List<Boolean> getDecisions(int liftNo) {
		return switch (liftNo) {
			case 1 -> getSnatch1Decisions();
			case 2 -> getSnatch2Decisions();
			case 3 -> getSnatch3Decisions();
			case 4 -> getCleanJerk1Decisions();
			case 5 -> getCleanJerk2Decisions();
			case 6 -> getCleanJerk3Decisions();
			default -> throw new IllegalArgumentException("Invalid attempt: " + liftNo);
		};
	}

	@JsonIgnore
	public void setJuryDeliberation(int liftNo, Boolean decision) {
		switch (liftNo) {
			case 1 -> setSnatch1JuryDeliberation(decision);
			case 2 -> setSnatch2JuryDeliberation(decision);
			case 3 -> setSnatch3JuryDeliberation(decision);
			case 4 -> setCleanJerk1JuryDeliberation(decision);
			case 5 -> setCleanJerk2JuryDeliberation(decision);
			case 6 -> setCleanJerk3JuryDeliberation(decision);
			default -> throw new IllegalArgumentException("Invalid attempt: " + liftNo);
		}
	}

	public List<Boolean> getCleanJerk1Decisions() {
		return this.cleanJerk1Decisions;
	}

	public void setCleanJerk1Decisions(List<Boolean> decisions) {
		this.cleanJerk1Decisions = decisions == null ? null : new ArrayList<>(decisions);
	}

	public Boolean getCleanJerk1JuryDeliberation() {
		return this.cleanJerk1JuryDeliberation;
	}

	public void setCleanJerk1JuryDeliberation(Boolean decision) {
		this.cleanJerk1JuryDeliberation = decision;
	}

	public Boolean getCleanJerk1Challenge() {
		return this.cleanJerk1Challenge;
	}

	public void setCleanJerk1Challenge(Boolean decision) {
		this.cleanJerk1Challenge = decision;
	}

	public List<Boolean> getCleanJerk2Decisions() {
		return this.cleanJerk2Decisions;
	}

	public void setCleanJerk2Decisions(List<Boolean> decisions) {
		this.cleanJerk2Decisions = decisions == null ? null : new ArrayList<>(decisions);
	}

	public Boolean getCleanJerk2JuryDeliberation() {
		return this.cleanJerk2JuryDeliberation;
	}

	public void setCleanJerk2JuryDeliberation(Boolean decision) {
		this.cleanJerk2JuryDeliberation = decision;
	}

	public Boolean getCleanJerk2Challenge() {
		return this.cleanJerk2Challenge;
	}

	public void setCleanJerk2Challenge(Boolean decision) {
		this.cleanJerk2Challenge = decision;
	}

	public List<Boolean> getCleanJerk3Decisions() {
		return this.cleanJerk3Decisions;
	}

	public void setCleanJerk3Decisions(List<Boolean> decisions) {
		this.cleanJerk3Decisions = decisions == null ? null : new ArrayList<>(decisions);
	}

	public Boolean getCleanJerk3JuryDeliberation() {
		return this.cleanJerk3JuryDeliberation;
	}

	public void setCleanJerk3JuryDeliberation(Boolean decision) {
		this.cleanJerk3JuryDeliberation = decision;
	}

	public Boolean getCleanJerk3Challenge() {
		return this.cleanJerk3Challenge;
	}

	public void setCleanJerk3Challenge(Boolean decision) {
		this.cleanJerk3Challenge = decision;
	}

	public List<Boolean> getSnatch1Decisions() {
		return this.snatch1Decisions;
	}

	public void setSnatch1Decisions(List<Boolean> decisions) {
		this.snatch1Decisions = decisions == null ? null : new ArrayList<>(decisions);
	}

	public Boolean getSnatch1JuryDeliberation() {
		return this.snatch1JuryDeliberation;
	}

	public void setSnatch1JuryDeliberation(Boolean decision) {
		this.snatch1JuryDeliberation = decision;
	}

	public Boolean getSnatch1Challenge() {
		return this.snatch1Challenge;
	}

	public void setSnatch1Challenge(Boolean decision) {
		this.snatch1Challenge = decision;
	}

	public List<Boolean> getSnatch2Decisions() {
		return this.snatch2Decisions;
	}

	public void setSnatch2Decisions(List<Boolean> decisions) {
		this.snatch2Decisions = decisions == null ? null : new ArrayList<>(decisions);
	}

	public Boolean getSnatch2JuryDeliberation() {
		return this.snatch2JuryDeliberation;
	}

	public void setSnatch2JuryDeliberation(Boolean decision) {
		this.snatch2JuryDeliberation = decision;
	}

	public Boolean getSnatch2Challenge() {
		return this.snatch2Challenge;
	}

	public void setSnatch2Challenge(Boolean decision) {
		this.snatch2Challenge = decision;
	}

	public List<Boolean> getSnatch3Decisions() {
		return this.snatch3Decisions;
	}

	public void setSnatch3Decisions(List<Boolean> decisions) {
		this.snatch3Decisions = decisions == null ? null : new ArrayList<>(decisions);
	}

	public Boolean getSnatch3JuryDeliberation() {
		return this.snatch3JuryDeliberation;
	}

	public void setSnatch3JuryDeliberation(Boolean decision) {
		this.snatch3JuryDeliberation = decision;
	}

	public Boolean getSnatch3Challenge() {
		return this.snatch3Challenge;
	}

	public void setSnatch3Challenge(Boolean decision) {
		this.snatch3Challenge = decision;
	}

	public void recordLift(int liftNo, String weight, LocalDateTime decisionTime) {
		if (decisionTime == null || nullIfInvalid(weight) == null || nullIfInvalid(weight) == 0) {
			throw new IllegalArgumentException("A live lift requires a nonzero result and a decision time");
		}
		setActualLift(liftNo, weight);
		setLiftTime(liftNo, decisionTime);
	}

	/**
	 * Erase a recorded attempt as if it had not been performed yet (announcer correction).
	 *
	 * @param liftNo 1..6
	 */
	public void clearLift(int liftNo) {
		setActualLift(liftNo, null);
		setDecisions(liftNo, null);
		setJuryDeliberation(liftNo, null);
		setChallenge(liftNo, null);
		setLiftTime(liftNo, null);
		setLiftVotes(LiftVotes.orEmpty(getLiftVotes()).without(liftNo));
	}

	/**
	 * Sets the time of a lift without changing its result (used to estimate a missing time).
	 *
	 * @param liftNo       1..6
	 * @param decisionTime the time of the decision
	 */
	public void setLiftTime(int liftNo, LocalDateTime decisionTime) {
		switch (liftNo) {
			case 1:
				this.setSnatch1LiftTime(decisionTime);
				break;
			case 2:
				this.setSnatch2LiftTime(decisionTime);
				break;
			case 3:
				this.setSnatch3LiftTime(decisionTime);
				break;
			case 4:
				this.setCleanJerk1LiftTime(decisionTime);
				break;
			case 5:
				this.setCleanJerk2LiftTime(decisionTime);
				break;
			case 6:
				this.setCleanJerk3LiftTime(decisionTime);
				break;
			default:
				throw new IllegalArgumentException("Invalid attempt: " + liftNo);
		}
	}

	/**
	 * Public for testing purposes only.
	 *
	 * @param Athlete
	 * @param athletes
	 * @param weight
	 */
	public void doLift(final String weight) {
		int liftNo = this.getAttemptsDone() + 1;
		doLift(liftNo, weight);
	}

	public void enforceCategoryIsEligible() {
		if (this.category != null) {
			// we can't have category without eligibility relationship and one with same id
			// that has it in the
			// eligibility list
			// so we find the one in the eligibility list and use it.
			Category matchingEligible = null;
			for (Category eligible : getEligibleCategories()) {
				if (sameCategory(eligible, this.category)) {
					matchingEligible = eligible;
					break;
				}
			}
			computeCategory(matchingEligible);
			this.logger.trace("category {} {} matching eligible {} {}", this.category,
					System.identityHashCode(this.category),
					matchingEligible, System.identityHashCode(matchingEligible));
		}
	}

	@Override
	public boolean equals(Object obj) {
		if (this == obj) {
			return true;
		}
		if ((obj == null) || (getClass() != obj.getClass())) {
			return false;
		}
		Athlete other = (Athlete) obj;
		return getId() != null && getId().equals(other.getId());
	}

	/**
	 * Failed lift.
	 */
	public void failedLift() {
		try {
			getLogger().info("{}no lift for {}", getFopLoggingName(), this.getShortName());
			final String weight = Integer.toString(-getNextAttemptRequestedWeight());
			doLift(weight);
		} catch (Exception e) {
			getLogger().error(e.getLocalizedMessage());
		}
	}

	@JsonIgnore
	public String getAbbreviatedName() {
		var fn = this.computeRawFullName();
		if (fn.isBlank()) {
			return fn;
		}
		return abbreviatedName(this.getLastName(), this.getFirstName());
	}

	private static String abbreviatedName(String lastName, String firstName) {
		String upperCase = lastName != null ? lastName.toUpperCase() : "";
		String firstName2 = firstName != null ? firstName : "";
		String[] hyphenatedParts = firstName2.split("-");
		String abbreviated = Arrays.stream(hyphenatedParts).map(hpart -> {
			return Arrays.stream(hpart.split("[ .]+"))
					.map(word -> (!word.isEmpty() ? (word.substring(0, 1) + ".") : ""))
					.collect(Collectors.joining(" "));
		}).collect(Collectors.joining("-"));

		if (!upperCase.isBlank() && !abbreviated.isBlank()) {
			return Translator.translate("AbbreviatedNameFormat", upperCase, abbreviated);
		} else if (!upperCase.isBlank()) {
			return upperCase;
		} else if (!firstName2.isBlank()) {
			return firstName2;
		} else {
			return "?";
		}
	}

	private boolean hasPreferredName() {
		return this.getPreferredLastName() != null || this.getPreferredFirstName() != null;
	}

	/**
	 * @return the preferred last name, or the registration last name when there is none. Used on the displays and by
	 *         the speaker; results use {@link #getLastName()}.
	 */
	@JsonIgnore
	public String getDisplayLastName() {
		String preferred = this.getPreferredLastName();
		return preferred != null ? preferred : this.getLastName();
	}

	/**
	 * @return the preferred first name, or the registration first name when there is none. Used on the displays and by
	 *         the speaker; results use {@link #getFirstName()}.
	 */
	@JsonIgnore
	public String getDisplayFirstName() {
		String preferred = this.getPreferredFirstName();
		if (preferred == null) {
			return this.getFirstName();
		}
		return this.fixNames ? this.computeFixedFirstName(OwlcmsSession.getLocale(), preferred) : preferred;
	}

	/** @return the full name with the preferred names, formatted like {@link #getFullName()}. */
	@JsonIgnore
	public String getDisplayFullName() {
		if (!hasPreferredName()) {
			return this.getFullName();
		}
		String last = this.getDisplayLastName();
		String first = this.getDisplayFirstName();
		if (isEmpty(last) || isEmpty(first)) {
			return isEmpty(last) ? (first != null ? first : "") : last.toUpperCase();
		}
		return Translator.translate(this.fixNames ? "AbbreviatedNameFormat" : "FullNameFormat", last.toUpperCase(),
		        first);
	}

	/** @return the abbreviated name with the preferred names, formatted like {@link #getAbbreviatedName()}. */
	@JsonIgnore
	public String getDisplayAbbreviatedName() {
		return hasPreferredName() ? abbreviatedName(this.getDisplayLastName(), this.getDisplayFirstName())
		        : this.getAbbreviatedName();
	}

	/** @return the display name and category, formatted like {@link #getFullId()}. */
	@JsonIgnore
	public String getDisplayFullId() {
		String fullName = this.getDisplayFullName();
		Category category2 = getCategory();
		return isEmpty(fullName) ? "" : fullName + " " + (category2 != null ? category2 : "");
	}

	/** @return the display name followed by the speaker notes in parentheses. For the speaker only. */
	@JsonIgnore
	public String getSpeakerFullName() {
		String notes = this.getSpeakerNotes();
		String shownName = this.getDisplayFullName();
		return notes == null ? shownName : shownName + " (" + notes + ")";
	}

	/** @return true if the registration or the preferred last name starts with the prefix, ignoring case. */
	public boolean lastNameStartsWith(String prefix) {
		String lowerCasePrefix = prefix != null ? prefix.toLowerCase() : "";
		return Stream.of(this.getLastName(), this.getDisplayLastName())
		        .anyMatch(n -> n != null && n.toLowerCase().startsWith(lowerCasePrefix));
	}

	public String getPreferredLastName() {
		return blankToNull(this.preferredLastName);
	}

	public String getPreferredFirstName() {
		return blankToNull(this.preferredFirstName);
	}

	public String getSpeakerNotes() {
		return blankToNull(this.speakerNotes);
	}

	public void setPreferredLastName(String preferredLastName) {
		this.preferredLastName = blankToNull(preferredLastName);
	}

	public void setPreferredFirstName(String preferredFirstName) {
		this.preferredFirstName = blankToNull(preferredFirstName);
	}

	public void setSpeakerNotes(String speakerNotes) {
		this.speakerNotes = blankToNull(speakerNotes);
	}

	private static String blankToNull(String value) {
		return value == null || value.isBlank() ? null : value.trim();
	}

	/**
	 * Copies only the names and speaker notes, on an athlete kept in memory by a platform.
	 *
	 * @return true if a name or the notes changed
	 */
	public boolean applyNames(AthleteMetadata metadata) {
		boolean changed = AthleteMetadataEdit.normalize(this.metadata())
		        .namesDiffer(AthleteMetadataEdit.normalize(metadata));
		this.setLastName(metadata.lastName());
		this.setFirstName(metadata.firstName());
		this.setPreferredLastName(metadata.preferredLastName());
		this.setPreferredFirstName(metadata.preferredFirstName());
		this.setSpeakerNotes(metadata.speakerNotes());
		return changed;
	}

	@JsonIgnore
	public String getFixedName() {
		Locale loc = OwlcmsSession.getLocale();
		var fn = this.computeRawFullName();
		if (fn.isBlank()) {
			return fn;
		}
		String upperCase = this.getLastName() != null ? this.getLastName().toUpperCase() : "";
		String firstName2 = this.firstName != null ? this.firstName.trim() : "";

		String formattedFirstName = computeFixedFirstName(loc, firstName2);

		if (!upperCase.isBlank() && !formattedFirstName.isBlank()) {
			return Translator.translate("AbbreviatedNameFormat", upperCase, formattedFirstName);
		} else if (!upperCase.isBlank()) {
			return upperCase;
		} else if (!formattedFirstName.isBlank()) {
			return formattedFirstName;
		} else {
			return "?";
		}
	}

	public String computeFixedFirstName(Locale loc, String firstName2) {
		if (FeatureSwitch.DONT_FIX_NAMES.isEffective()
		        || firstName2.matches("\\p{Lu}{2}")) {
			return firstName2;
		}
		String[] spaceParts = firstName2.split("\\s+");
		for (int spacePartIndex = 0; spacePartIndex < spaceParts.length; spacePartIndex++) {
			String spacePart = spaceParts[spacePartIndex];
			if (spacePartIndex > 0 && spacePart.matches("(?i)II|III|IV")) {
				spaceParts[spacePartIndex] = spacePart.toUpperCase(Locale.ROOT);
				continue;
			}
			String[] hyphenatedParts = spacePart.split("-");
			spaceParts[spacePartIndex] = Arrays.stream(hyphenatedParts)
					.map(part -> {
						if (part.isEmpty()) {
							return part;
						}
						int firstCodePointEnd = part.offsetByCodePoints(0, 1);
						String firstLetter = part.substring(0, firstCodePointEnd).toUpperCase(loc);
						String remainder = part.substring(firstCodePointEnd);
						if (part.equals(part.toUpperCase(loc))) {
							remainder = remainder.toLowerCase(loc);
						}
						return firstLetter + remainder;
					})
					.collect(Collectors.joining("-"));
		}
		return String.join(" ", spaceParts);
	}

	@JsonIgnore
	public Integer getActualLift(int liftNo) {
		try {
			String value = getActualLiftStringOrElseNull(liftNo);
			return value == null ? 0 : Integer.valueOf(value);
		} catch (NumberFormatException e) {
			LoggerUtils.logError(this.logger, e);
			return 0;
		}
	}

	@JsonIgnore
	public Integer getActualLiftOrNull(int liftNo) {
		try {
			String value = getActualLiftStringOrElseNull(liftNo);
			return value == null ? null : Integer.valueOf(value);
		} catch (NumberFormatException e) {
			LoggerUtils.logError(this.logger, e);
			return null;
		}
	}

	/**
	 * Gets the attempted lifts. 0 means no lift done.
	 *
	 * @return the attempted lifts
	 */
	@JsonIgnore
	public int getActuallyAttemptedLifts() {
		int i = 0;
		if (zeroIfInvalid(this.snatch1ActualLift) != 0) {
			i++;
		}
		if (zeroIfInvalid(this.snatch2ActualLift) != 0) {
			i++;
		}
		if (zeroIfInvalid(this.snatch3ActualLift) != 0) {
			i++;
		}
		if (zeroIfInvalid(this.cleanJerk1ActualLift) != 0) {
			i++;
		}
		if (zeroIfInvalid(this.cleanJerk2ActualLift) != 0) {
			i++;
		}
		if (zeroIfInvalid(this.cleanJerk3ActualLift) != 0) {
			i++;
		}
		return i; // long ago
	}

	/**
	 * @return age as of current day
	 */
	@JsonIgnore
	public Integer getAge() {
		LocalDate date = null;
		if (Config.getCurrent().isUseCompetitionDate()) {
			date = Competition.getCurrent().getCompetitionDate();
			// logger.debug("competition date {}", date);
		}
		if (date == null) {
			date = LocalDate.now();
		}
		LocalDate fullBirthDate2 = getFullBirthDate();
		if (fullBirthDate2 == null) {
			return null;
		}
		return date.getYear() - fullBirthDate2.getYear();
	}

	/** @deprecated Use getBestAthleteRank(). */
	@Deprecated
	@JsonIgnore
	public Integer getAgeAdjustedTotalRank() {
		return getBestAthleteRank();
	}

	/** @deprecated Use getBestAthleteRank(). */
	@Deprecated
	@JsonIgnore
	public Integer getQYouthRank() {
		return getBestAthleteRank();
	}

	/**
	 * Gets the age group.
	 *
	 * @return the ageGroup. M80 if male missing birth date, F70 if female missing
	 *         birth date or missing both gender and birth.
	 */
	@JsonIgnore
	public AgeGroup getAgeGroup() {
		Category cat = getCategory();
		return (cat != null ? cat.getAgeGroup() : null);
	}

	@JsonIgnore
	public MedalPolicy getMedalPolicy() {
		AgeGroup ageGroup = getAgeGroup();
		Championship championship = ageGroup != null ? ageGroup.getChampionship() : Championship.of(null);
		return championship.getMedalPolicy();
	}

	@JsonIgnore
	public boolean isMedalist() {
		MedalPolicy medalPolicy = getMedalPolicy();
		Ranking overallRanking = getComputedScoringSystem() == Ranking.TOTAL ? Ranking.TOTAL : Ranking.CATEGORY_SCORE;
		return (medalPolicy.includesSnatchAndCleanJerk()
		        && (AthleteSorter.isMedalist(this, Ranking.SNATCH)
		                || AthleteSorter.isMedalist(this, Ranking.CLEANJERK)))
		        || (medalPolicy.includesTotal() && AthleteSorter.isMedalist(this, overallRanking));
	}

	@JsonIgnore
	public String getAgeGroupCodesAsString() {
		return this.getEligibleCategories().stream()
				.map(category -> {
					return category.getAgeGroup().getCode();
				})
				.collect(Collectors.joining(", "));
	}

	@JsonIgnore
	public String getAgeGroupCodesMainFirstAsString() {
		Category mrCat = getMainRankings() != null ? this.getMainRankings().getCategory() : null;
		String mainCategory = mrCat != null ? mrCat.getAgeGroup().getCode() : "";

		String delimiter = ", ";
		String eligiblesAsString = this.getParticipations().stream()
				.filter(p -> (p.getCategory() != mrCat))
				.sorted((a, b) -> a.getCategory().getAgeGroup().compareTo(b.getCategory().getAgeGroup()))
				.map(p -> {
					String catName = p.getCategory().getAgeGroup().getCode();
					return catName;
				})
				.collect(Collectors.joining(delimiter));
		if (eligiblesAsString.isBlank()) {
			return mainCategory;
		} else {
			return (!mainCategory.isBlank() ? mainCategory + delimiter : "") + eligiblesAsString;
		}
	}

	public String getAgeGroupDisplayName() {
		AgeGroup ag = getAgeGroup();
		return ag != null ? ag.getDisplayName() : "";
	}

	@JsonIgnore
	public Set<String> getAgeGroupTeams() {
		// we use strings because I can't figure out why AgeGroups don't behave properly
		// in a checkbox group
		Set<String> s = new LinkedHashSet<>();
		List<Participation> participations2 = getParticipations();
		for (Participation p : participations2) {
			Category category2 = p.getCategory();
			if (category2 == null || category2.getAgeGroup() == null) {
				// defensive -- corrupt database?
				continue;
			}
			if (p.getTeamMember()) {
				s.add(category2.getAgeGroup().getDisplayName());
			}
		}
		return s;
	}

	@JsonIgnore
	public Set<String> getMixedAgeGroupTeams() {
		Set<String> s = new LinkedHashSet<>();
		List<Participation> participations2 = getParticipations();
		for (Participation p : participations2) {
			Category category2 = p.getCategory();
			if (category2 == null || category2.getAgeGroup() == null) {
				continue;
			}
			if (p.getMixedTeamMember()) {
				s.add(category2.getAgeGroup().getCode());
			}
		}
		return s;
	}

	@JsonIgnore
	public String getAllCategoriesAsString() {
		Category mrCat = getCategory();

		String mainCategoryAsString = mrCat != null
				? formatCategoryParticipation(mrCat.getDisplayName(), getMainRankings())
				: "";

		String eligiblesAsString = this.getParticipations().stream()
				.filter(p -> (p.getCategory() != mrCat))
				.sorted((a, b) -> a.getCategory().getAgeGroup().compareTo(b.getCategory().getAgeGroup()))
				.map(p -> {
					return formatCategoryParticipation(p.getCategory().getDisplayName(), p);
				})
				.collect(Collectors.joining(";"));
		if (eligiblesAsString.isBlank()) {
			return mainCategoryAsString;
		} else {
			return mainCategoryAsString + ";" + eligiblesAsString;
		}
	}

	/**
	 * Number of attempt 1..3, relative to current lift
	 *
	 * @return
	 */
	@JsonIgnore
	public Integer getAttemptNumber() {
		return getAttemptsDone() % 3 + 1;
	}

	@JsonIgnore
	public int getAttemptProgression(int attempt) {
		return doGetProgression(this.getRequestedWeightForAttempt(attempt), attempt);
	}

	/**
	 * Gets the attempts done.
	 *
	 * @return the attemptsDone
	 */
	@JsonIgnore
	public Integer getAttemptsDone() {
		return getSnatchAttemptsDone() + getCleanJerkAttemptsDone();
	}

	/**
	 * Gets the best clean jerk.
	 *
	 * @return the bestCleanJerk
	 */
	@JsonIgnore
	public Integer getBestCleanJerk() {
		final int cj1 = zeroIfInvalid(this.cleanJerk1ActualLift);
		final int cj2 = zeroIfInvalid(this.cleanJerk2ActualLift);
		final int cj3 = zeroIfInvalid(this.cleanJerk3ActualLift);
		if (cj3 > 0) {
			return cj3;
		} else if (cj2 > 0) {
			return cj2;
		} else if (cj1 > 0) {
			return cj1;
		} else {
			return 0;
		}
	}

	/**
	 * Gets the best clean jerk attempt number.
	 *
	 * @return the best clean jerk attempt number
	 */
	@JsonIgnore
	public int getBestCleanJerkAttemptNumber() {
		final int cj1 = zeroIfInvalid(this.cleanJerk1ActualLift);
		final int cj2 = zeroIfInvalid(this.cleanJerk2ActualLift);
		final int cj3 = zeroIfInvalid(this.cleanJerk3ActualLift);
		if (cj3 > 0) {
			return 6;
		} else if (cj2 > 0) {
			return 5;
		} else if (cj1 > 0) {
			return 4;
		} else {
			return 0;
		}
	}


	@JsonIgnore
	public int getBestAthleteRank() {
		getCategory(); // Resolves mainRankings lazily on athletes loaded from the database.
		Participation participation = getMainRankings();
		return participation != null ? participation.getBestAthleteRank() : 0;
	}

	public void setBestAthleteRank(int rank) {
		getCategory();
		Objects.requireNonNull(getMainRankings(), "Best-athlete rank requires a participation")
		        .setBestAthleteRank(rank);
	}

	@JsonIgnore
	public int getBestLifterRank() {
		EligibleForIndividualRankingStatus status = getParticipationStatus();
		if (status == EligibleForIndividualRankingStatus.DNF_NO_TOTAL) {
			return 0;
		}
		if (!status.isInclusion()) {
			return -1;
		}
		return getBestAthleteRank();
	}

	@JsonIgnore
	public Double getBestLifterScore() {
		Ranking scoringSystem = JXLSWorkbookStreamSource.getBestLifterRankingThreadLocal();
		// scoringSystem will be set by JXLSWorkbookStreamSource.doCreateStream() when
		// running in a print thread
		// fallback to the global scoring system (like getBestLifterRank() does)
		if (scoringSystem == null) {
			AgeGroup ageGroup = getAgeGroup();
			scoringSystem = ageGroup != null ? ageGroup.computedBestAthleteScoringSystem()
					: Championship.of(null).getEffectiveBestAthleteScoringSystem();
		}
		return Ranking.getRankingValue(this, scoringSystem, JXLSWorkbookStreamSource.isIncludeScoresWithoutTotalThreadLocal());
	}

	/**
	 * Gets the best result attempt number.
	 *
	 * @return the best result attempt number
	 */
	@JsonIgnore
	public int getBestResultAttemptNumber() {
		int referenceValue = getBestCleanJerk();
		if (referenceValue > 0) {
			if (zeroIfInvalid(this.cleanJerk3ActualLift) == referenceValue) {
				return 6;
			}
			if (zeroIfInvalid(this.cleanJerk2ActualLift) == referenceValue) {
				return 5;
			}
			if (zeroIfInvalid(this.cleanJerk1ActualLift) == referenceValue) {
				return 4;
			}
		} else {
			if (referenceValue > 0) {
				// there has to be a total
				referenceValue = getBestSnatch();
				if (zeroIfInvalid(this.snatch3ActualLift) == referenceValue) {
					return 3;
				}
				if (zeroIfInvalid(this.snatch2ActualLift) == referenceValue) {
					return 2;
				}
				if (zeroIfInvalid(this.snatch1ActualLift) == referenceValue) {
					return 1;
				}
			}
		}
		return 0; // no match - bomb-out.
	}

	/**
	 * Gets the best snatch.
	 *
	 * @return the bestSnatch
	 */
	@JsonIgnore
	public Integer getBestSnatch() {
		final int sn1 = zeroIfInvalid(this.snatch1ActualLift);
		final int sn2 = zeroIfInvalid(this.snatch2ActualLift);
		final int sn3 = zeroIfInvalid(this.snatch3ActualLift);
		if (sn3 > 0) {
			return sn3;
		} else if (sn2 > 0) {
			return sn2;
		} else if (sn1 > 0) {
			return sn1;
		} else {
			return 0;
		}
	}

	/**
	 * Gets the best snatch attempt number.
	 *
	 * @return the best snatch attempt number
	 */
	@JsonIgnore
	public int getBestSnatchAttemptNumber() {
		final int sn1 = zeroIfInvalid(this.snatch1ActualLift);
		final int sn2 = zeroIfInvalid(this.snatch2ActualLift);
		final int sn3 = zeroIfInvalid(this.snatch3ActualLift);
		if (sn3 > 0) {
			return 3;
		} else if (sn2 > 0) {
			return 2;
		} else if (sn1 > 0) {
			return 1;
		} else {
			return 0;
		}
	}


	/**
	 * Gets the birth date.
	 *
	 * @return the birthDate
	 * @deprecated use getYearOfBirth
	 */
	@Deprecated
	@JsonIgnore
	public Integer getBirthDate() {
		return this.getYearOfBirth();
	}

	/**
	 * Gets the body weight.
	 *
	 * @return the bodyWeight
	 */
	public Double getBodyWeight() {
		return this.bodyWeight;
	}

	/**
	 * Athlete's bodyweight category, without gender (examples: 67, >109)
	 *
	 * @return the short category
	 */
	@JsonIgnore
	public String getBWCategory() {
		// logger./**/warn("getBWCategory {}", this.getFullName());
		final Category category = getCategory();
		if (category == null) {
			// logger./**/warn("category null");
			return "";
		}
		return category.getLimitString();
	}

	/**
	 * Gets the category.
	 *
	 * @return the category
	 */
	@JsonIdentityReference(alwaysAsId = true)
	public Category getCategory() {
		if (this.category != null && this.mainRankings == null) {
			computeMainRankings();
		}
		return this.category;
	}

	@JsonIgnore
	public String getCategoryCode() {
		return this.category != null ? this.getCategory().getCode() : "-";
	}

	/**
	 * Gets the category display name safely.
	 * 
	 * @return the category display name, or empty string if no category is assigned
	 */
	public String getCategoryName() {
		return this.category != null ? this.getCategory().getDisplayName() : "";
	}

	@JsonIgnore
	public Boolean getCategoryFinished() {
		// same convention as PAthlete: no category counts as finished
		var allUnfinished = AthleteRepository.getAllUnfinishedCategories();
		Category category = this.getCategory();
		return category != null ? !allUnfinished.contains(category) : true;
	}

	public int getCategoryScoreRank() {
		if (!isEligibleForIndividualRanking()) {
			return -1;
		}
		return (getMainRankings() != null ? getMainRankings().getCategoryScoreRank() : -1);
	}

	@JsonIgnore
	public String getCategorySortCode() {
		Category sortCategory = getCategory();
		String sortCode = sortCategory != null ? sortCategory.getSortCode() : "~"; // must sort after z to put at end of
																					// list
		// logger.debug("a {} category {} sortCode {}", getAbbreviatedName(),
		// getCategory(), sortCategory.getSortCode());
		return sortCode;
	}

	/**
	 * Gets the sinclair factor.
	 *
	 * @return the sinclair factor
	 */
	@JsonIgnore
	public Double getCatSinclairFactor() {
		Category category = IWFCategories.findIWFCategory(this);
		Double categoryWeight = category != null ? computeCategorySinclairBodyWeight(category) : null;
		if (categoryWeight == null) {
			return 0.0D;
		}
		if (this.getGender() == Gender.M) {
			return sinclairFactor(categoryWeight, getSinclairProperties().menCoefficient(),
					getSinclairProperties().menMaxWeight());
		} else {
			return sinclairFactor(categoryWeight, getSinclairProperties().womenCoefficient(),
					getSinclairProperties().womenMaxWeight());
		}
	}

	/** @deprecated Use getBestAthleteRank(). */
	@Deprecated
	@JsonIgnore
	public int getCatSinclairRank() {
		return getBestAthleteRank();
	}

	/**
	 * Gets the clean jerk 1 actual lift.
	 *
	 * @return the clean jerk 1 actual lift
	 */
	public String getCleanJerk1ActualLift() {
		return emptyIfNull(this.cleanJerk1ActualLift);
	}

	/**
	 * Gets the clean jerk 1 as integer.
	 *
	 * @return the clean jerk 1 as integer
	 */
	@JsonIgnore
	public Integer getCleanJerk1AsInteger() {
		return asInteger(this.cleanJerk1ActualLift);
	}

	/**
	 * Gets the clean jerk 1 automatic progression.
	 *
	 * @return the clean jerk 1 automatic progression
	 */
	public String getCleanJerk1AutomaticProgression() {
		return "-"; // there is no such thing.
	}

	/**
	 * Gets the clean jerk 1 change 1.
	 *
	 * @return the clean jerk 1 change 1
	 */
	public String getCleanJerk1Change1() {
		return emptyIfNull(this.cleanJerk1Change1);
	}

	/**
	 * Gets the clean jerk 1 change 2.
	 *
	 * @return the clean jerk 1 change 2
	 */
	public String getCleanJerk1Change2() {
		return emptyIfNull(this.cleanJerk1Change2);
	}

	/**
	 * Gets the clean jerk 1 declaration.
	 *
	 * @return the clean jerk 1 declaration
	 */
	public String getCleanJerk1Declaration() {
		return emptyIfNull(this.cleanJerk1Declaration);
	}

	/**
	 * Gets the clean jerk 1 lift time.
	 *
	 * @return the clean jerk 1 lift time
	 */
	public LocalDateTime getCleanJerk1LiftTime() {
		return this.cleanJerk1LiftTime;
	}

	/**
	 * Gets the clean jerk 2 actual lift.
	 *
	 * @return the clean jerk 2 actual lift
	 */
	public String getCleanJerk2ActualLift() {
		return emptyIfNull(this.cleanJerk2ActualLift);
	}

	/**
	 * Gets the clean jerk 2 as integer.
	 *
	 * @return the clean jerk 2 as integer
	 */
	@JsonIgnore
	public Integer getCleanJerk2AsInteger() {
		return asInteger(this.cleanJerk2ActualLift);
	}

	/**
	 * Gets the clean jerk 2 automatic progression.
	 *
	 * @return the clean jerk 2 automatic progression
	 */
	public String getCleanJerk2AutomaticProgression() {
		final int prevVal = zeroIfInvalid(this.cleanJerk1ActualLift);
		return doAutomaticProgression(prevVal);
	}

	/**
	 * Gets the clean jerk 2 change 1.
	 *
	 * @return the clean jerk 2 change 1
	 */
	public String getCleanJerk2Change1() {
		return emptyIfNull(this.cleanJerk2Change1);
	}

	/**
	 * Gets the clean jerk 2 change 2.
	 *
	 * @return the clean jerk 2 change 2
	 */
	public String getCleanJerk2Change2() {
		return emptyIfNull(this.cleanJerk2Change2);
	}

	/**
	 * Gets the clean jerk 2 declaration.
	 *
	 * @return the clean jerk 2 declaration
	 */
	public String getCleanJerk2Declaration() {
		return emptyIfNull(this.cleanJerk2Declaration);
	}

	/**
	 * Gets the clean jerk 2 lift time.
	 *
	 * @return the clean jerk 2 lift time
	 */
	public LocalDateTime getCleanJerk2LiftTime() {
		return this.cleanJerk2LiftTime;
	}

	/**
	 * Gets the clean jerk 3 actual lift.
	 *
	 * @return the clean jerk 3 actual lift
	 */
	public String getCleanJerk3ActualLift() {
		return emptyIfNull(this.cleanJerk3ActualLift);
	}

	/**
	 * Gets the clean jerk 3 as integer.
	 *
	 * @return the clean jerk 3 as integer
	 */
	@JsonIgnore
	public Integer getCleanJerk3AsInteger() {
		return asInteger(this.cleanJerk3ActualLift);
	}

	/**
	 * Gets the clean jerk 3 automatic progression.
	 *
	 * @return the clean jerk 3 automatic progression
	 */
	public String getCleanJerk3AutomaticProgression() {
		final int prevVal = zeroIfInvalid(this.cleanJerk2ActualLift);
		return doAutomaticProgression(prevVal);
	}

	/**
	 * Gets the clean jerk 3 change 1.
	 *
	 * @return the clean jerk 3 change 1
	 */
	public String getCleanJerk3Change1() {
		return emptyIfNull(this.cleanJerk3Change1);
	}

	/**
	 * Gets the clean jerk 3 change 2.
	 *
	 * @return the clean jerk 3 change 2
	 */
	public String getCleanJerk3Change2() {
		return emptyIfNull(this.cleanJerk3Change2);
	}

	/**
	 * Gets the clean jerk 3 declaration.
	 *
	 * @return the clean jerk 3 declaration
	 */
	public String getCleanJerk3Declaration() {
		return emptyIfNull(this.cleanJerk3Declaration);
	}

	/**
	 * Gets the clean jerk 3 lift time.
	 *
	 * @return the clean jerk 3 lift time
	 */
	public LocalDateTime getCleanJerk3LiftTime() {
		return this.cleanJerk3LiftTime;
	}

	/**
	 * Gets the clean jerk attempts done.
	 *
	 * @return the cleanJerkAttemptsDone
	 */
	@JsonIgnore
	public Integer getCleanJerkAttemptsDone() {
		// if Athlete signals he wont take his remaining tries, a zero is entered
		// further lifts are not counted.
		int attempts = 0;
		if (!isEmpty(this.cleanJerk1ActualLift)) {
			attempts++;
		} else {
			return attempts;
		}
		if (!isEmpty(this.cleanJerk2ActualLift)) {
			attempts++;
		} else {
			return attempts;
		}
		if (!isEmpty(this.cleanJerk3ActualLift)) {
			attempts++;
		} else {
			return attempts;
		}
		return attempts;
	}

	/**
	 * Gets the clean jerk points.
	 *
	 * @return the clean jerk points
	 */
	@JsonIgnore
	public int getCleanJerkPoints() {
		Participation mr = getMainRankings();
		if (!AthleteSorter.includesLiftTeamPoints(mr)) {
			return 0;
		}
		int points = (mr != null ? mr.getCleanJerkPoints() : 0);
		return points;
	}

	@JsonIgnore
	public int getCleanJerkRank() {
		if (!isEligibleForIndividualRanking()) {
			return -1;
		}
		return (getMainRankings() != null ? getMainRankings().getCleanJerkRank() : -1);
	}

	/**
	 * Gets the clean jerk total.
	 *
	 * @return total for clean and jerk
	 */
	@JsonIgnore
	public int getCleanJerkTotal() {
		final int cleanJerkTotal = max(0, zeroIfInvalid(this.cleanJerk1ActualLift),
				zeroIfInvalid(this.cleanJerk2ActualLift),
				zeroIfInvalid(this.cleanJerk3ActualLift));
		return cleanJerkTotal;
	}

	/**
	 * @return the team name
	 * @deprecated use {@link #getTeamName()}; still exported so that version 68 can read exports from 69
	 */
	@Deprecated
	public String getClub() {
		return getTeam();
	}

	public String getCoach() {
		return this.coach;
	}

	/**
	 * Gets the combined points.
	 *
	 * @return the combined points
	 */
	@JsonIgnore
	public Integer getCombinedPoints() {
		return getSnatchPoints() + getCleanJerkPoints() + getTotalPoints();
	}

	public int getCombinedRank() {
		return this.combinedRank;
	}

	public Ranking getComputedScoringSystem() {
		var category2 = this.getCategory();
		if (category2 == null) {
			return Ranking.TOTAL;
		}
		var group2 = category2.getAgeGroup();
		if (group2 == null) {
			return Ranking.TOTAL;
		}
		var css = group2.getComputedScoringSystem();
		if (css == null) {
			return Ranking.TOTAL;
		}
		return css;
	}

	@JsonIgnore
	public int getCumulativeAttemptProgression(int attempt) {
		return doGetCumulativeProgression(this.getRequestedWeightForAttempt(attempt), attempt);
	}

	@JsonIgnore
	public int getCumulativeProgression(Integer requestedWeight) {
		int attempt = getAttemptsDone() + 1;
		return doGetCumulativeProgression(requestedWeight, attempt);
	}

	/**
	 * Gets the current automatic.
	 *
	 * @return the current automatic
	 */
	@JsonIgnore
	public String getCurrentAutomatic() {
		switch (this.getAttemptsDone() + 1) {
			case 1:
				return this.getSnatch1Declaration();
			case 2:
				return this.getSnatch2AutomaticProgression();
			case 3:
				return this.getSnatch3AutomaticProgression();
			case 4:
				return this.getCleanJerk1Declaration();
			case 5:
				return this.getCleanJerk2AutomaticProgression();
			case 6:
				return this.getCleanJerk3AutomaticProgression();
		}
		return null;
	}

	/**
	 * Gets the current change 1.
	 *
	 * @return the current change 1
	 */
	@JsonIgnore
	public String getCurrentChange1() {
		switch (this.getAttemptsDone() + 1) {
			case 1:
				return this.getSnatch1Change1();
			case 2:
				return this.getSnatch2Change1();
			case 3:
				return this.getSnatch3Change1();
			case 4:
				return this.getCleanJerk1Change1();
			case 5:
				return this.getCleanJerk2Change1();
			case 6:
				return this.getCleanJerk3Change1();
		}
		return null;
	}

	/**
	 * Gets the current declaration.
	 *
	 * @return the current declaration
	 */
	@JsonIgnore
	public String getCurrentDeclaration() {
		switch (this.getAttemptsDone() + 1) {
			case 1:
				return this.getSnatch1Declaration();
			case 2:
				return this.getSnatch2Declaration();
			case 3:
				return this.getSnatch3Declaration();
			case 4:
				return this.getCleanJerk1Declaration();
			case 5:
				return this.getCleanJerk2Declaration();
			case 6:
				return this.getCleanJerk3Declaration();
		}
		return null;
	}

	/**
	 * @return the custom1
	 */
	public String getCustom1() {
		return this.custom1;
	}

	/**
	 * @return the custom2
	 */
	public String getCustom2() {
		return this.custom2;
	}

	@JsonProperty("extra")
	public Map<String, Object> getExtra() {
		if (this.extra == null || this.extra.isBlank()) {
			return Collections.emptyMap();
		}
		try {
			return EXTRA_MAPPER.readValue(this.extra, new TypeReference<Map<String, Object>>() {
			});
		} catch (Exception e) {
			getLogger().error("Unable to read extra JSON for athlete {}: {}", this.id, e.getMessage());
			return Collections.emptyMap();
		}
	}

	@JsonIgnore
	public String getExtraJson() {
		return this.extra;
	}

	public static boolean isValidExtraJson(String value) {
		if (value == null || value.isBlank()) {
			return true;
		}
		try {
			return EXTRA_MAPPER.readValue(value, new TypeReference<Map<String, Object>>() {
			}) != null;
		} catch (Exception e) {
			return false;
		}
	}

	/**
	 * Gets the custom points.
	 *
	 * @return the customPoints
	 */
	@JsonIgnore
	public int getCustomPoints() {
		Participation mr = getMainRankings();
		int points = (mr != null ? mr.getCustomPoints() : 0);
		return points;
	}

	/**
	 * Gets the custom rank.
	 *
	 * @return the custom rank
	 */
	@JsonIgnore
	public int getCustomRank() {
		if (!isEligibleForIndividualRanking()) {
			return -1;
		}
		return (getMainRankings() != null ? getMainRankings().getCategoryScoreRank() : -1);
	}

	public Double getCustomScore() {
		return this.customScore;
	}

	/**
	 * Gets the display category.
	 *
	 * @return the display category
	 */
	@JsonIgnore
	public String getDisplayCategory() {
		Category category = getCategory();
		return (category != null ? category.getDisplayName() : "");
	}

	@JsonIgnore
	public DisplayGroup getDisplayGroup() {
		return this.getGroup() != null ? new DisplayGroup(
				this.getGroup().getName(),
				this.getGroup().getDescription(),
				this.getGroup().getPlatform(),
				this.getGroup().getWeighInShortDateTime(),
				this.getGroup().getCompetitionShortDateTime())
				: Group.getEmptyDisplayGroup();
	}

	@JsonIgnore
	public Set<Category> getEligibleCategories() {
		// defensive -- ignore historical corruption (category with no age group)
		Set<Category> s = new LinkedHashSet<>();
		List<Category> cats = getParticipations().stream()
				.map(p -> p.getCategory())
				.filter(c -> c.getAgeGroup() != null)
				.sorted(Category.medalingComparator())
				// .peek(c -> logger.debug("{} {}", c, c.getMedalingSortCode()))
				.toList();
		s.addAll(cats);
		return s;
	}

	@JsonIgnore
	public String getEligibleCategoriesAsString() {
		Category mrCat = getMainRankings() != null ? this.getMainRankings().getCategory() : null;
		String mainCategory = mrCat != null ? mrCat.getDisplayName() : "";

		String mainCategoryString = formatCategoryParticipation(mainCategory, getMainRankings());

		String eligiblesAsString = this.getParticipations().stream()
				.filter(p -> (p.getCategory() != mrCat))
				.sorted((a, b) -> a.getCategory().getAgeGroup().compareTo(b.getCategory().getAgeGroup()))
				.map(p -> {
					return formatCategoryParticipation(p.getCategory().getNameWithAgeGroup(), p);
				})
				.collect(Collectors.joining(";"));
		if (eligiblesAsString.isBlank()) {
			return mainCategoryString;
		} else {
			return mainCategoryString + ";" + eligiblesAsString;
		}
	}

	private String formatCategoryParticipation(String categoryName, Participation participation) {
		if (categoryName == null || categoryName.isBlank() || participation == null) {
			return categoryName;
		}
		return RAthlete.appendMembershipMarkers(categoryName, participation.getTeamMember(),
				participation.getMixedTeamMember());
	}

	public Integer getEntryTotal() {
		// intentional, this is the legacy name of the column in the database
		return getQualifyingTotal();
	}

	public String getFederationCodes() {
		return this.federationCodes;
	}

	/**
	 * Gets the first attempted lift time.
	 *
	 * @return the first attempted lift time
	 */
	@JsonIgnore
	public LocalDateTime getFirstAttemptedLiftTime() {
		LocalDateTime attemptTime = LocalDateTime.MAX;// forever in the future
		if (zeroIfInvalid(this.snatch1ActualLift) != 0) {
			attemptTime = getSnatch1LiftTime();
		} else if (zeroIfInvalid(this.snatch2ActualLift) != 0) {
			attemptTime = getSnatch2LiftTime();
		} else if (zeroIfInvalid(this.snatch3ActualLift) != 0) {
			attemptTime = getSnatch3LiftTime();
		} else if (zeroIfInvalid(this.cleanJerk1ActualLift) != 0) {
			attemptTime = getCleanJerk1LiftTime();
		} else if (zeroIfInvalid(this.cleanJerk2ActualLift) != 0) {
			attemptTime = getCleanJerk2LiftTime();
		} else if (zeroIfInvalid(this.cleanJerk3ActualLift) != 0) {
			attemptTime = getCleanJerk3LiftTime();
		}
		return attemptTime;
	}

	/**
	 * Gets the first name.
	 *
	 * @return the firstName
	 */
	public String getFirstName() {
		return this.firstName != null
				? (this.fixNames ? this.computeFixedFirstName(OwlcmsSession.getLocale(), firstName)
						: this.firstName.trim())
				: null;
	}

	@JsonIgnore
	public String getRawFirstName() {
		return this.firstName != null ? this.firstName.trim() : null;
	}

	@JsonIgnore
	public FieldOfPlay getFop() {
		if (this.fop == null) {
			return OwlcmsSession.getFop();
		}
		return this.fop;
	}

	private String getFopLoggingName() {
		return FieldOfPlay.getLoggingName(this.fop);
	}

	@JsonIgnore
	public String getFormattedBirth() {
		if (Competition.getCurrent().isUseBirthYear()) {
			Integer yearOfBirth = getYearOfBirth();
			return yearOfBirth != null ? yearOfBirth.toString() : "";
		} else {
			Locale locale = OwlcmsSession.getLocale();
			String shortPattern = DateTimeUtils.localizedShortDatePattern(locale);
			DateTimeFormatter shortStyleFormatter = DateTimeFormatter.ofPattern(shortPattern, locale);
			return getFullBirthDate().format(shortStyleFormatter);
		}
	}

	/**
	 * Gets the full birth date.
	 *
	 * @return the fullBirthDate
	 */
	@JsonGetter("fullBirthDate")
	public LocalDate getFullBirthDate() {
		if (this.isoBirthDate == null) {
			return null;
		}
		if (this.isoBirthDate.length() == 4) {
			return LocalDate.of(Integer.parseInt(this.isoBirthDate), 1, 1);
		}
		return LocalDate.parse(this.isoBirthDate);
	}

	@JsonGetter("isoBirthDate")
	public String getIsoBirthDate() {
		return this.isoBirthDate;
	}

	@JsonIgnore
	public String getFullId() {
		String fullName = computeRawFullName();
		Category category2 = getCategory();
		if (!fullName.isEmpty()) {
			return fullName + " " + (category2 != null ? category2 : "");
			// +(startNumber2 != null && startNumber2 >0 ? " ["+startNumber2+"]" : "");
		} else {
			return "";
		}
	}

	@JsonIgnore
	public String getFullName() {
		return fixNames ? getFixedName() : computeRawFullName();
	}

	@JsonIgnore
	public String computeRawFullName() {
		String upperCase = this.getLastName() != null ? this.getLastName().toUpperCase() : "";
		String firstName2 = this.getFirstName() != null ? this.getFirstName() : "";
		if ((upperCase != null) && !upperCase.trim().isEmpty() && (firstName2 != null)
				&& !firstName2.trim().isEmpty()) {
			String fullName = Translator.translate("FullNameFormat", upperCase, firstName2);
			return fullName;
		} else {
			return "";
		}
	}

	@JsonIgnore
	public Double getGamx() {
		if (!isDone()) {
			return getGamxForDelta();
		}
		return getTotal() > 0 ? getGamxForDelta() : 0.0D;
	}

	/** @deprecated Use getBestAthleteRank(). */
	@Deprecated
	@JsonIgnore
	public Integer getGamxRank() {
		return getBestAthleteRank();
	}

	@JsonIgnore
	public Double getGamxM() {
		if (!isDone()) {
			return getGamxMForDelta();
		}
		return getTotal() > 0 ? getGamxMForDelta() : 0.0D;
	}

	/** @deprecated Use getBestAthleteRank(). */
	@Deprecated
	@JsonIgnore
	public Integer getGamxMRank() {
		return getBestAthleteRank();
	}

	@JsonIgnore
	public Double getGamxMS() {
		if (!isDone()) {
			return getGamxMSForDelta();
		}
		return getTotal() > 0 ? getGamxMSForDelta() : 0.0D;
	}

	/** @deprecated Use getBestAthleteRank(). */
	@Deprecated
	@JsonIgnore
	public Integer getGamxMSRank() {
		return getBestAthleteRank();
	}

	@JsonIgnore
	public Double getGamxMC() {
		if (!isDone()) {
			return getGamxMCForDelta();
		}
		return getTotal() > 0 ? getGamxMCForDelta() : 0.0D;
	}

	/** @deprecated Use getBestAthleteRank(). */
	@Deprecated
	@JsonIgnore
	public Integer getGamxMCRank() {
		return getBestAthleteRank();
	}

	@JsonIgnore
	public Double getGamxU() {
		if (!isDone()) {
			return getGamxUForDelta();
		}
		return getTotal() > 0 ? getGamxUForDelta() : 0.0D;
	}

	/** @deprecated Use getBestAthleteRank(). */
	@Deprecated
	@JsonIgnore
	public Integer getGamxURank() {
		return getBestAthleteRank();
	}

	@JsonIgnore
	public Double getGamxA() {
		if (!isDone()) {
			return getGamxAForDelta();
		}
		return getTotal() > 0 ? getGamxAForDelta() : 0.0D;
	}

	/** @deprecated Use getBestAthleteRank(). */
	@Deprecated
	@JsonIgnore
	public Integer getGamxARank() {
		return getBestAthleteRank();
	}

	/** Like the total scores, a lift score is 0 once the athlete has finished without a total. */
	@JsonIgnore
	public Double getGamxS() {
		if (!isDone()) {
			return getGamxSForDelta();
		}
		return getTotal() > 0 ? getGamxSForDelta() : 0.0D;
	}

	/** @deprecated Use getBestAthleteRank(). */
	@Deprecated
	@JsonIgnore
	public Integer getGamxSRank() {
		return getBestAthleteRank();
	}

	@JsonIgnore
	public Double getGamxC() {
		if (!isDone()) {
			return getGamxCForDelta();
		}
		return getTotal() > 0 ? getGamxCForDelta() : 0.0D;
	}

	/** @deprecated Use getBestAthleteRank(). */
	@Deprecated
	@JsonIgnore
	public Integer getGamxCRank() {
		return getBestAthleteRank();
	}

	@JsonIgnore
	public Double getGamxForDelta() {
		Integer total = getBestCleanJerk() + getBestSnatch();
		try {
			return GAMX2.getGamx(this, total);
		} catch (IndexOutOfBoundsException e) {
			return 0.0D;
		}
	}

	@JsonIgnore
	public Double getGamxMForDelta() {
		Integer total = getBestCleanJerk() + getBestSnatch();
		try {
			return GAMX2.getGamxM(this, total);
		} catch (IndexOutOfBoundsException e) {
			return 0.0D;
		}
	}

	@JsonIgnore
	public Double getGamxMSForDelta() {
		return GAMX2.getGamxForLift(this, getBestSnatch(), Variant.MASTERS, Lift.SNATCH);
	}

	@JsonIgnore
	public Double getGamxMCForDelta() {
		return GAMX2.getGamxForLift(this, getBestCleanJerk(), Variant.MASTERS, Lift.CJ);
	}

	@JsonIgnore
	public Double getGamxUForDelta() {
		Integer total = getBestCleanJerk() + getBestSnatch();
		try {
			return GAMX2.getGamxU(this, total);
		} catch (IndexOutOfBoundsException e) {
			return 0.0D;
		}
	}

	@JsonIgnore
	public Double getGamxAForDelta() {
		Integer total = getBestCleanJerk() + getBestSnatch();
		try {
			return GAMX2.getGamxA(this, total);
		} catch (IndexOutOfBoundsException e) {
			return 0.0D;
		}
	}

	@JsonIgnore
	public Double getGamxSForDelta() {
		return GAMX2.getGamxForLift(this, getBestSnatch(), Variant.SENIOR, Lift.SNATCH);
	}

	@JsonIgnore
	public Double getGamxCForDelta() {
		return GAMX2.getGamxForLift(this, getBestCleanJerk(), Variant.SENIOR, Lift.CJ);
	}

	/**
	 * Gets the score according to the competition's global scoring system.
	 * This method returns the appropriate score (Sinclair, QPoints, Robi, etc.)
	 * based on the Competition.getScoringSystem() setting.
	 *
	 * @return the score value according to the global scoring system
	 */
	@JsonIgnore
	public Double getGlobalScore() {
		return Ranking.getRankingValue(this, Championship.of(null).getScoringSystem());
	}

	@JsonIgnore
	public void setGlobalScore(Double ignored) {
		// ignored, necessary for bean introspection
	}

	/**
	 * Gets the gender.
	 *
	 * @return the gender
	 */
	public Gender getGender() {
		return this.gender;
	}

	/**
	 * Gets the group.
	 *
	 * @return the group
	 */
	@JsonIdentityReference(alwaysAsId = true)
	public Group getGroup() {
		return this.group;
	}

	/** @return true if the athlete's session lifts each gender separately */
	private boolean isGenderOrderSession() {
		return this.group != null && this.group.isEffectiveGenderOrder();
	}

	private boolean isRoundRobinOrderSession() {
		return this.group != null ? this.group.isEffectiveRoundRobinOrder()
		        : Competition.getCurrent().isEffectiveRoundRobinOrder();
	}

	/**
	 * Gets the id.
	 *
	 * @return the id
	 */
	public Long getId() {
		return this.id;
	}

	@JsonIgnore
	public String getIsoBirth() {
		if (Competition.getCurrent().isUseBirthYear()) {
			Integer yearOfBirth = getYearOfBirth();
			return yearOfBirth != null ? yearOfBirth.toString() : "";
		} else {
			DateTimeFormatter shortStyleFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd");
			return getFullBirthDate().format(shortStyleFormatter);
		}
	}

	/**
	 * Gets the last attempted lift time.
	 *
	 * @return the last attempted lift time
	 */
	@JsonIgnore
	public LocalDateTime getLastAttemptedLiftTime() {
		LocalDateTime max = LocalDateTime.MIN;// long ago
		if (zeroIfInvalid(this.cleanJerk3ActualLift) != 0) {
			max = getCleanJerk3LiftTime();
		} else if (zeroIfInvalid(this.cleanJerk2ActualLift) != 0) {
			max = getCleanJerk2LiftTime();
		} else if (zeroIfInvalid(this.cleanJerk1ActualLift) != 0) {
			max = getCleanJerk1LiftTime();
		} else if (zeroIfInvalid(this.snatch3ActualLift) != 0) {
			max = getSnatch3LiftTime();
		} else if (zeroIfInvalid(this.snatch2ActualLift) != 0) {
			max = getSnatch2LiftTime();
		} else if (zeroIfInvalid(this.snatch1ActualLift) != 0) {
			max = getSnatch1LiftTime();
		}
		// logger.debug("max time {} {}", this.getAbbreviatedName(), max);
		return max;
	}

	/**
	 * Gets the last name.
	 *
	 * @return the lastName
	 */
	public String getLastName() {
		return this.lastName != null ? this.lastName.trim() : null;
	}

	/**
	 * Gets the last successful lift time.
	 *
	 * @return the last successful lift time
	 */
	@JsonIgnore
	public LocalDateTime getLastSuccessfulLiftTime() {
		if (zeroIfInvalid(this.cleanJerk3ActualLift) > 0) {
			return getCleanJerk3LiftTime();
		}
		if (zeroIfInvalid(this.cleanJerk2ActualLift) > 0) {
			return getCleanJerk2LiftTime();
		}
		if (zeroIfInvalid(this.cleanJerk1ActualLift) > 0) {
			return getCleanJerk1LiftTime();
		}
		if (zeroIfInvalid(this.snatch3ActualLift) > 0) {
			return getSnatch3LiftTime();
		}
		if (zeroIfInvalid(this.snatch2ActualLift) > 0) {
			return getSnatch2LiftTime();
		}
		if (zeroIfInvalid(this.snatch1ActualLift) > 0) {
			return getSnatch1LiftTime();
		}
		return LocalDateTime.MIN; // long ago
	}

	/**
	 * Gets the lift order rank.
	 *
	 * @return the lift order rank
	 */
	public Integer getLiftOrderRank() {
		return this.liftOrderRank;
	}

	/**
	 * Gets the logger.
	 *
	 * @return the logger
	 */
	@JsonIgnore
	public Logger getLogger() {
		return this.logger;
	}

	/**
	 * Gets the long category.
	 *
	 * @return the long category
	 */
	@JsonIgnore
	public String getLongCategory() {
		Category category = getCategory();
		return (category != null ? category.getNameWithAgeGroup() : "");
	}

	/**
	 * Gets the lot number.
	 *
	 * @return the lotNumber
	 */
	public Integer getLotNumber() {
		return (this.lotNumber == null ? 0 : this.lotNumber);
	}

	/**
	 * Gets a stable key for this athlete based on lastName, firstName, team, and
	 * lotNumber.
	 * This key is deterministic and remains stable across database exports.
	 * Used by external systems (e.g., owlcms-tracker) to uniquely identify
	 * athletes.
	 *
	 * @return the athlete key (hash code)
	 */
	@JsonIgnore
	public Integer getKey() {
		String lastName = this.getLastName() != null ? this.getLastName() : "";
		String firstName = this.getFirstName() != null ? this.getFirstName() : "";
		String teamName = this.getTeam() != null ? this.getTeam() : "";
		Integer lotNum = this.getLotNumber();

		// Format: lastName|firstName|teamName|lotNumber
		String keyString = lastName + "|" + firstName + "|" + teamName + "|" + lotNum;

		// Use Java's built-in hashCode (same algorithm as JavaScript implementation)
		int hash = keyString.hashCode();

		// Make positive and offset by 1 billion to avoid collision with lotNumbers
		// (typically 1-999)
		return Math.abs(hash) + 1000000000;
	}

	@JsonIgnore
	public Participation getMainRankings() {
		return this.mainRankings;
	}

	/**
	 * Get the age group. mastersAgeGroup is a misnomer.
	 *
	 * @return the masters age group
	 */
	@JsonIgnore
	public String getMastersAgeGroup() {
		if (this.getGender() == null || this.getAgeGroup() == null) {
			return "";
		}
		return getAgeGroup().getName();
	}

	/**
	 * Gets the masters age group interval.
	 *
	 * @return the ageGroup
	 */
	@JsonIgnore
	public String getMastersAgeGroupInterval() {
		AgeGroup ag = getAgeGroup();
		if (ag == null) {
			return "";
		}

		if (ag.getMinAge() == 0) {
			return "<" + ag.getMaxAge();
		} else if (ag.getMaxAge() == 999) {
			return ">" + ag.getMinAge();
		} else {
			return ag.getMinAge() + "-" + ag.getMaxAge();
		}
	}

	/**
	 * Gets the masters gender age group interval.
	 *
	 * @return the masters gender age group interval
	 */
	@JsonIgnore
	public String getMastersGenderAgeGroupInterval() {
		String gender2 = getGender().name();
		if (gender2 == "F") {
			gender2 = "W";
		}
		return gender2.toUpperCase() + getMastersAgeGroupInterval();
	}

	/**
	 * Gets the masters category with age group.
	 *
	 * @return the masters long category
	 */
	@Deprecated
	@JsonIgnore
	public String getMastersLongCategory() {
		return getCategory().getDisplayName();
	}

	/**
	 * Gets the medal rank.
	 *
	 * @return the medal rank
	 */
	@JsonIgnore
	public Integer getMedalRank() {
		getCategory();
		return getCategoryScoreRank();
	}

	@JsonIgnore
	public Double getMedalScore() {
		return getCategoryScore();
	}

	/**
	 * Gets the membership.
	 *
	 * @return the membership
	 */
	public String getMembership() {
		return this.membership;
	}

	/**
	 * Gets the next attempt requested weight.
	 *
	 * @return the nextAttemptRequestedWeight
	 */
	@JsonIgnore
	public Integer getNextAttemptRequestedWeight() {
		int attempt = getAttemptsDone() + 1;
		return getRequestedWeightForAttempt(attempt);
	}

	public List<Participation> getParticipations() {
		return this.participations;
	}

	@JsonIgnore
	public List<Participation> getCleanParticipations() {
		return this.participations.stream()
				.filter(p -> p.getCategory() != null && p.getCategory().getAgeGroup() != null)
				.toList();
	}

	public Integer getPersonalBestCleanJerk() {
		return this.personalBestCleanJerk;
	}

	public Integer getPersonalBestSnatch() {
		return this.personalBestSnatch;
	}

	public Integer getPersonalBestTotal() {
		return this.personalBestTotal;
	}

	@JsonIgnore
	public Set<String> getPossibleAgeGroupTeams() {
		// we use strings because I can't figure out why AgeGroups don't behave properly
		// in a checkbox group
		Set<String> s = new LinkedHashSet<>();
		List<Participation> participations2 = getParticipations();
		List<Category> pcats = participations2.stream().map(p -> p.getCategory()).collect(Collectors.toList());
		pcats.sort(new RegistrationPreferenceComparator());
		for (Category p : pcats) {
			AgeGroup ageGroup = p.getAgeGroup();
			if (ageGroup != null) {
				s.add(ageGroup.getDisplayName());
			}
		}
		return s;
	}

	@JsonIgnore
	public Set<String> getPossibleMixedAgeGroupTeams() {
		Set<String> s = new LinkedHashSet<>();
		List<Participation> participations2 = getParticipations();
		List<Category> pcats = participations2.stream().map(p -> p.getCategory()).collect(Collectors.toList());
		pcats.sort(new RegistrationPreferenceComparator());
		for (Category p : pcats) {
			AgeGroup ageGroup = p.getAgeGroup();
			if (ageGroup != null && ageGroup.isMixedTeams()) {
				s.add(ageGroup.getCode());
			}
		}
		return s;
	}

	@JsonIgnore
	public Double getPresumedBodyWeight() {
		Double bodyWeight2 = getBodyWeight();
		if (bodyWeight2 != null && bodyWeight2 >= 0) {
			return bodyWeight2;
		}
		if (this.category != null) {
			return this.category.getMaximumWeight();
		}
		return this.presumedBodyWeight;
	}

	@JsonIgnore
	public String getPresumedBodyWeightString() {
		Double bodyWeight2 = getBodyWeight();
		if (this.category != null) {
			if (this.category.getMaximumWeight() > 998) {
				return this.getGender() + String.format("%04d", Math.round(this.category.getMinimumWeight() + 1));
			}
			return this.getGender() + String.format("%04d", Math.round(this.category.getMaximumWeight()));
		} else if (bodyWeight2 != null && bodyWeight2 >= 0) {
			return this.getGender() + String.format("%04d", Math.round(bodyWeight2));
		} else {
			return this.getGender() + "9999";
		}
	}

	@JsonIgnore
	public String getPresumedOpenCategoryString() {
		if (this.gender == null) {
			return "";
		}
		if (this.category != null) {
			return this.getGender().asPublicGenderCode() + " " + this.category.getUpperBound();
		}
		Double bw = getPresumedBodyWeight();
		if (bw != null && this.getGender() != null) {
			return this.getGender().asPublicGenderCode() + " " + Math.round(bw);
		}
		return "";
	}

	/**
	 * Compute the time of last lift for Athlete. Times are only compared within the
	 * same lift type (if a Athlete is at the first attempt of clean and jerk,
	 * then the last lift occurred forever ago.)
	 *
	 * @return null if Athlete has not lifted
	 */
	@JsonIgnore
	public LocalDateTime getPreviousLiftTime() {
		LocalDateTime max = null; // long ago

		if (getAttemptsDone() <= 3) {
			final LocalDateTime sn1 = getSnatch1LiftTime();
			if (sn1 != null) {
				max = sn1;
			} else {
				return max;
			}
			final LocalDateTime sn2 = getSnatch2LiftTime();
			if (sn2 != null) {
				max = (max.isAfter(sn2) ? max : sn2);
			} else {
				return max;
			}
			final LocalDateTime sn3 = getSnatch3LiftTime();
			if (sn3 != null) {
				max = (max.isAfter(sn3) ? max : sn3);
			} else {
				return max;
			}
		} else {
			final LocalDateTime cj1 = getCleanJerk1LiftTime();
			if (cj1 != null) {
				max = cj1;
			} else {
				return max;
			}
			final LocalDateTime cj2 = getCleanJerk2LiftTime();
			if (cj2 != null) {
				max = (max.isAfter(cj2) ? max : cj2);
			} else {
				return max;
			}
			final LocalDateTime cj3 = getCleanJerk3LiftTime();
			if (cj3 != null) {
				max = (max.isAfter(cj3) ? max : cj3);
			} else {
				return max;
			}
		}

		return max;
	}

	@JsonIgnore
	public int getProgression(Integer requestedWeight) {
		int attempt = getAttemptsDone() + 1;
		return doGetProgression(requestedWeight, attempt);
	}

	/** @deprecated Use getBestAthleteRank(). */
	@Deprecated
	@JsonIgnore
	public int getqAgeRank() {
		return getBestAthleteRank();
	}

	/** @deprecated Use getBestAthleteRank(). */
	@Deprecated
	@JsonIgnore
	public int getQMastersRank() {
		return getBestAthleteRank();
	}

	@JsonIgnore
	public Float getQMastersFactor() {
		final Integer birthDate1 = getYearOfBirth();
		if (birthDate1 == null) {
			return 0.0F;
		}
		return qPointsCoefficients.getAgeGenderCoefficient(YEAR - birthDate1, getGender());
	}

	@JsonIgnore
	public Double getqPoints() {
		if (!isDone()) {
			return getqPointsForDelta();
		}
		return getTotal() > 0 ? getqPointsForDelta() : 0.0D;
	}

	/**
	 * Needed because the Excel getters do not follow the weird Bean getter
	 * convention.
	 *
	 * @param bodyWeight1
	 * @param total1
	 * @return
	 */
	@JsonIgnore
	public Double getQPoints() {
		return getqPoints();
	}

	@JsonIgnore
	public Double getqPointsForDelta() {
		Integer total = getBestCleanJerk() + getBestSnatch();
		return qPointsCoefficients.getQPoints(this, total);
	}

	@JsonIgnore
	public Double getQPointsForDelta() {
		return getqPointsForDelta();
	}

	/** @deprecated Use getBestAthleteRank(). */
	@Deprecated
	@JsonIgnore
	public Integer getqPointsRank() {
		return getBestAthleteRank();
	}

	/**
	 * Gets the qualifying total.
	 *
	 * @return the qualifying total
	 */
	public Integer getQualifyingTotal() {
		if (this.qualifyingTotal == null) {
			return 0;
		}
		return this.qualifyingTotal;
	}

	/**
	 * Gets the rank.
	 *
	 * @return the rank
	 */
	@JsonIgnore
	public Integer getRank() {
		Participation mainRankings = getMainRankings();
		return mainRankings != null ? mainRankings.getTotalRank() : null;
	}

	/**
	 * Gets the registration category. Only used in reports.
	 *
	 * @return the registration category
	 */
	@JsonIgnore
	public Category getRegistrationCategory() {
		return this.category;
	}

	/**
	 * Gets the requested weight for attempt.
	 *
	 * @param attempt the attempt
	 * @return the requested weight for attempt
	 */
	@JsonIgnore
	public Integer getRequestedWeightForAttempt(int attempt) {
		switch (attempt) {
			case 1:
				return last(zeroIfInvalid(getSnatch1AutomaticProgression()), zeroIfInvalid(this.snatch1Declaration),
						zeroIfInvalid(this.snatch1Change1), zeroIfInvalid(this.snatch1Change2));
			case 2:
				return last(zeroIfInvalid(getSnatch2AutomaticProgression()), zeroIfInvalid(this.snatch2Declaration),
						zeroIfInvalid(this.snatch2Change1), zeroIfInvalid(this.snatch2Change2));
			case 3:
				return last(zeroIfInvalid(getSnatch3AutomaticProgression()), zeroIfInvalid(this.snatch3Declaration),
						zeroIfInvalid(this.snatch3Change1), zeroIfInvalid(this.snatch3Change2));
			case 4:
				return last(zeroIfInvalid(getCleanJerk1AutomaticProgression()),
						zeroIfInvalid(this.cleanJerk1Declaration),
						zeroIfInvalid(this.cleanJerk1Change1), zeroIfInvalid(this.cleanJerk1Change2));
			case 5:
				return last(zeroIfInvalid(getCleanJerk2AutomaticProgression()),
						zeroIfInvalid(this.cleanJerk2Declaration),
						zeroIfInvalid(this.cleanJerk2Change1), zeroIfInvalid(this.cleanJerk2Change2));
			case 6:
				return last(zeroIfInvalid(getCleanJerk3AutomaticProgression()),
						zeroIfInvalid(this.cleanJerk3Declaration),
						zeroIfInvalid(this.cleanJerk3Change1), zeroIfInvalid(this.cleanJerk3Change2));
		}
		return 0;
	}

	@JsonIgnore
	public String getRequiredInitialAttempts() {
		return Integer.toString(
				Math.round(this.getEntryTotal() - getStartingTotalMargin(this.getCategory(), this.getEntryTotal())));
	}

	/**
	 * Gets the robi. In a multiple age group competition, the Robi shown in the
	 * final package will depend on the age group
	 *
	 * @return the robi
	 */
	@JsonIgnore
	public Double getRobi() {
		Integer wr = getRobiWr();
		if (wr == null) {
			return 0.0D;
		}

		// assuming that ROBI_B does not change per age group -- should not
		// since is same for women and men
		double robiA = 1000.0D / Math.pow(wr, Category.ROBI_B);
		double robi = robiA * Math.pow(getTotal(), Category.ROBI_B);

		return robi;
	}

	/**
	 * Gets the robi rank.
	 *
	 * @return the robi rank
	 */
	/** @deprecated Use getBestAthleteRank(). */
	@Deprecated
	@JsonIgnore
	public Integer getRobiRank() {
		return getBestAthleteRank();
	}

	@JsonIgnore
	public Integer getRobiWr() {
		Category robiC = RobiCategories.findRobiCategory(this);
		if (robiC == null) {
			return null;
		}
		Integer age = getAge();
		return robiC.getWr(age != null ? age : 999);
	}

	@JsonIgnore
	public String getRoundedBodyWeight() {
		if (this.df == null) {
			this.df = new DecimalFormat("#.##");
		}
		return this.df.format(getBodyWeight());
	}

	public String getSessionPattern() {
		Group g = getGroup();
		return (g != null ? Translator.translate("ChallengeCard.SessionPattern", g.getName()) : "");
	}

	/**
	 * @see #getBWCategory()
	 */
	@Deprecated
	@JsonIgnore
	public String getShortCategory() {
		return getBWCategory();
	}

	@JsonIgnore
	public String getShortName() {
		String firstName2 = getFirstName();
		Integer startNumber2 = getStartNumber();
		return "#" + (startNumber2 != null ? startNumber2 : "?") + " " + getLastName() + " "
				+ (firstName2 == null || firstName2.isBlank() ? "" : firstName2.substring(0, 1) + ".");
	}

	/**
	 * Compute the Sinclair total for the Athlete, that is, the total multiplied by
	 * a value that depends on the Athlete's body weight. This value extrapolates
	 * what the Athlete would have lifted if he/she had the bodymass of a
	 * maximum-weight Athlete.
	 *
	 * @return the sinclair-adjusted value for the Athlete
	 */
	@JsonIgnore
	public Double getSinclair() {
		if (!isDone()) {
			return getSinclairForDelta();
		}
		return getTotal() > 0 ? getSinclairForDelta() : 0.0D;
	}

	/**
	 * Gets the sinclair.
	 *
	 * @param bodyWeight1 the body weight 1
	 * @return the sinclair
	 */
	@JsonIgnore
	public Double getSinclair(Double bodyWeight1) {
		Integer total1 = getTotal();
		return getSinclair(bodyWeight1, total1);
	}

	/**
	 * Gets the sinclair factor.
	 *
	 * @return the sinclair factor
	 */
	@JsonIgnore
	public Double getSinclairFactor() {
		if (this.getGender() == Gender.M) {
			return sinclairFactor(this.bodyWeight, getSinclairProperties().menCoefficient(),
					getSinclairProperties().menMaxWeight());
		} else if (getGender() == Gender.F) {
			return sinclairFactor(this.bodyWeight, getSinclairProperties().womenCoefficient(),
					getSinclairProperties().womenMaxWeight());
		} else {
			return 0.0D;
		}
	}

	/**
	 * Gets the sinclair for delta.
	 *
	 * @return a Sinclair value even if c&j has not started
	 */
	@JsonIgnore
	public Double getSinclairForDelta() {
		final Double bodyWeight1 = getBodyWeight();
		if (bodyWeight1 == null) {
			return 0.0;
		}
		Integer total1 = getBestCleanJerk() + getBestSnatch();
		return getSinclair(bodyWeight1, total1);
	}

	/**
	 * Gets the sinclair for delta.
	 *
	 * @return a Sinclair value even if c&j has not started
	 */
	@JsonIgnore
	public Double getSinclairForDelta(Double bodyWeight1) {
		if (bodyWeight1 == null) {
			return 0.0;
		}
		Integer total1 = getBestCleanJerk() + getBestSnatch();
		Double sinclair = getSinclair(bodyWeight1, total1);
		// if (getLastName().equals("Brunelle")) logger.debug("{} {} {} {} {}",
		// getAbbreviatedName(), bodyWeight1, total1, sinclair,
		// LoggerUtils.whereFrom());
		return sinclair;
	}

	/**
	 * Gets the sinclair rank.
	 *
	 * @return the sinclair rank
	 */
	/** @deprecated Use getBestAthleteRank(). */
	@Deprecated
	@JsonIgnore
	public Integer getSinclairRank() {
		return getBestAthleteRank();
	}

	/**
	 * Gets the smm.
	 *
	 * @return the smm
	 */
	@JsonIgnore
	public Double getSmhf() {
		if (!isDone()) {
			return getSmhfForDelta();
		}
		return getTotal() > 0 ? getSmhfForDelta() : 0.0D;
	}

	@JsonIgnore
	public Float getSmhfFactor() {
		final Integer birthDate1 = getYearOfBirth();
		if (birthDate1 == null) {
			return 0.0F;
		}
		return getSinclairProperties2020().getAgeGenderCoefficient(YEAR - birthDate1, getGender());
	}

	/**
	 * Gets the smm.
	 *
	 * @return the smm
	 */
	@JsonIgnore
	public Double getSmhfForDelta() {
		double d = getMastersSinclairForDelta()
				* getSmhfFactor();
		return d;
	}

	/** @deprecated Use getBestAthleteRank(). */
	@Deprecated
	@JsonIgnore
	public int getSmhfRank() {
		return getBestAthleteRank();
	}

	@JsonIgnore
	public Double getSmm() {
		return getSmhf();
	}

	/** @deprecated Use getBestAthleteRank(). */
	@Deprecated
	@JsonIgnore
	public int getSmmRank() {
		return getBestAthleteRank();
	}

	/**
	 * Gets the snatch 1 actual lift.
	 *
	 * @return the snatch 1 actual lift
	 */
	public String getSnatch1ActualLift() {
		return emptyIfNull(this.snatch1ActualLift);
	}

	/**
	 * Gets the snatch 1 as integer.
	 *
	 * @return the snatch 1 as integer
	 */
	@JsonIgnore
	public Integer getSnatch1AsInteger() {
		return asInteger(this.snatch1ActualLift);
	}

	/**
	 * Gets the snatch 1 automatic progression.
	 *
	 * @return the snatch 1 automatic progression
	 */
	public String getSnatch1AutomaticProgression() {
		return "-"; // no such thing.
	}

	/**
	 * Gets the snatch 1 change 1.
	 *
	 * @return the snatch 1 change 1
	 */
	public String getSnatch1Change1() {
		return emptyIfNull(this.snatch1Change1);
	}

	/**
	 * Gets the snatch 1 change 2.
	 *
	 * @return the snatch 1 change 2
	 */
	public String getSnatch1Change2() {
		return emptyIfNull(this.snatch1Change2);
	}

	/**
	 * Gets the snatch 1 declaration.
	 *
	 * @return the snatch 1 declaration
	 */
	public String getSnatch1Declaration() {
		return emptyIfNull(this.snatch1Declaration);
	}

	/**
	 * Gets the snatch 1 lift time.
	 *
	 * @return the snatch 1 lift time
	 */
	public LiftVotes getLiftVotes() {
		return this.liftVotes;
	}

	public void setLiftVotes(LiftVotes liftVotes) {
		this.liftVotes = liftVotes == null || liftVotes.isEmpty() ? null : liftVotes;
	}

	public LocalDateTime getSnatch1LiftTime() {
		return this.snatch1LiftTime;
	}

	/**
	 * Gets the snatch 2 actual lift.
	 *
	 * @return the snatch 2 actual lift
	 */
	public String getSnatch2ActualLift() {
		return emptyIfNull(this.snatch2ActualLift);
	}

	/**
	 * Gets the snatch 2 as integer.
	 *
	 * @return the snatch 2 as integer
	 */
	@JsonIgnore
	public Integer getSnatch2AsInteger() {
		return asInteger(this.snatch2ActualLift);
	}

	/**
	 * Gets the snatch 2 automatic progression.
	 *
	 * @return the snatch 2 automatic progression
	 */
	public String getSnatch2AutomaticProgression() {
		final int prevVal = zeroIfInvalid(this.snatch1ActualLift);
		return doAutomaticProgression(prevVal);
	}

	/**
	 * Gets the snatch 2 change 1.
	 *
	 * @return the snatch 2 change 1
	 */
	public String getSnatch2Change1() {
		return emptyIfNull(this.snatch2Change1);
	}

	/**
	 * Gets the snatch 2 change 2.
	 *
	 * @return the snatch 2 change 2
	 */
	public String getSnatch2Change2() {
		return emptyIfNull(this.snatch2Change2);
	}

	/**
	 * Gets the snatch 2 declaration.
	 *
	 * @return the snatch 2 declaration
	 */
	public String getSnatch2Declaration() {
		return emptyIfNull(this.snatch2Declaration);
	}

	/**
	 * Gets the snatch 2 lift time.
	 *
	 * @return the snatch 2 lift time
	 */
	public LocalDateTime getSnatch2LiftTime() {
		return this.snatch2LiftTime;
	}

	/**
	 * Gets the snatch 3 actual lift.
	 *
	 * @return the snatch 3 actual lift
	 */
	public String getSnatch3ActualLift() {
		return emptyIfNull(this.snatch3ActualLift);
	}

	/**
	 * Gets the snatch 3 as integer.
	 *
	 * @return the snatch 3 as integer
	 */
	@JsonIgnore
	public Integer getSnatch3AsInteger() {
		return asInteger(this.snatch3ActualLift);
	}

	/**
	 * Gets the snatch 3 automatic progression.
	 *
	 * @return the snatch 3 automatic progression
	 */
	public String getSnatch3AutomaticProgression() {
		final int prevVal = zeroIfInvalid(this.snatch2ActualLift);
		return doAutomaticProgression(prevVal);
	}

	/**
	 * Gets the snatch 3 change 1.
	 *
	 * @return the snatch 3 change 1
	 */
	public String getSnatch3Change1() {
		return emptyIfNull(this.snatch3Change1);
	}

	/**
	 * Gets the snatch 3 change 2.
	 *
	 * @return the snatch 3 change 2
	 */
	public String getSnatch3Change2() {
		return emptyIfNull(this.snatch3Change2);
	}

	/**
	 * Gets the snatch 3 declaration.
	 *
	 * @return the snatch 3 declaration
	 */
	public String getSnatch3Declaration() {
		return emptyIfNull(this.snatch3Declaration);
	}

	/**
	 * Gets the snatch 3 lift time.
	 *
	 * @return the snatch 3 lift time
	 */
	public LocalDateTime getSnatch3LiftTime() {
		return this.snatch3LiftTime;
	}

	/**
	 * Gets the snatch attempts done.
	 *
	 * @return how many snatch attempts have been performed
	 */
	@JsonIgnore
	public Integer getSnatchAttemptsDone() {
		// Athlete signals he wont take his remaining tries, a zero is entered
		// further lifts are not counted.
		int attempts = 0;
		if (!isEmpty(this.snatch1ActualLift)) {
			attempts++;
		} else {
			return attempts;
		}
		if (!isEmpty(this.snatch2ActualLift)) {
			attempts++;
		} else {
			return attempts;
		}
		if (!isEmpty(this.snatch3ActualLift)) {
			attempts++;
		} else {
			return attempts;
		}
		return attempts;
	}

	/**
	 * Gets the snatch points.
	 *
	 * @return the snatch points
	 */
	public int getSnatchPoints() {
		Participation mr = getMainRankings();
		if (!AthleteSorter.includesLiftTeamPoints(mr)) {
			return 0;
		}
		int points = (mr != null ? mr.getSnatchPoints() : 0);
		return points;
	}

	public int getSnatchRank() {
		if (!isEligibleForIndividualRanking()) {
			return -1;
		}
		int snatchRank;
		if (getMainRankings() != null) {
			snatchRank = getMainRankings().getSnatchRank();
		} else {
			snatchRank = -1;
		}
		// logger.trace("{} snatchRank {}", this.getShortName(), snatchRank);
		return snatchRank;
	}

	/**
	 * Gets the snatch total.
	 *
	 * @return total for snatch.
	 */
	@JsonIgnore
	public int getSnatchTotal() {
		final int snatchTotal = max(0, zeroIfInvalid(this.snatch1ActualLift), zeroIfInvalid(this.snatch2ActualLift),
				zeroIfInvalid(this.snatch3ActualLift));
		return snatchTotal;
	}

	@JsonIgnore
	public String getSortedCategoriesAsString() {
		String eligiblesAsString = this.getParticipations().stream()
				.sorted((a, b) -> a.getCategory().getMedalingSortCode()
						.compareTo(b.getCategory().getMedalingSortCode()))
				.map(p -> formatCategoryParticipation(p.getCategory().getDisplayName(), p))
				.collect(Collectors.joining(";"));
		return eligiblesAsString;
	}

	/**
	 * Gets the start number.
	 *
	 * @return the start number
	 */
	public Integer getStartNumber() {
		return this.startNumber != null ? this.startNumber : 0;
	}

	public String getSubCategory() {
		return this.subCategory != null ? this.subCategory : "";
	}

	/**
	 * Gets the team.
	 *
	 * @return the team
	 */
	public String getTeam() {
		return this.team;
	}

	/**
	 * The team as exported: V2 writes {@code team} as a numeric id for external readers, and the name here.
	 *
	 * @return the team name
	 */
	public String getTeamName() {
		return getTeam();
	}

	public void setTeamName(String teamName) {
		setTeam(teamName);
	}

	@JsonIgnore
	public String getTeamFlagPath() {
		// use the same approach as URLUtils to find the flag
		return URLUtils.getFlagResourcePath(this.team, new String[] { ".png" });
	}

	@JsonIgnore
	public String getTeamAgeGroupsAsString() {
		Set<String> s = new LinkedHashSet<>();
		List<Participation> participations2 = getParticipations();
		for (Participation p : participations2) {
			if (p.getTeamMember()) {
				s.add(p.getCategory().getNameWithAgeGroup());
			}
		}

		if (s == null || s.isEmpty()) {
			return "";
		} else {
			String collect = s.stream().collect(Collectors.joining(";"));
			return collect;
		}
	}

	/**
	 * Gets the team clean jerk rank.
	 *
	 * @return the team clean jerk rank
	 */
	public Integer getTeamCleanJerkRank() {
		return this.teamCleanJerkRank;
	}

	/**
	 * Gets the team combined rank.
	 *
	 * @return the teamCombinedRank
	 */
	public Integer getTeamCombinedRank() {
		return this.teamCombinedRank;
	}

	public Integer getTeamCustomRank() {
		return this.teamCustomRank;
	}

	/**
	 * Gets the team member.
	 *
	 * @return the team member
	 */
	@Deprecated
	public Boolean getTeamMember() {
		return isEligibleForTeamRanking();
	}

	@JsonIgnore
	public Boolean getMixedTeamMember() {
		return (getMainRankings() != null ? getMainRankings().getMixedTeamMember() : false);
	}

	/**
	 * Gets the team robi rank.
	 *
	 * @return the teamRobiRank
	 */
	public Integer getTeamRobiRank() {
		return this.teamRobiRank;
	}

	/**
	 * Gets the team sinclair rank.
	 *
	 * @return the teamSinclairRank
	 */
	public Integer getTeamSinclairRank() {
		return this.teamSinclairRank;
	}

	/**
	 * Gets the team snatch rank.
	 *
	 * @return the team snatch rank
	 */
	public Integer getTeamSnatchRank() {
		return this.teamSnatchRank;
	}

	/**
	 * Gets the team total rank.
	 *
	 * @return the team total rank
	 */
	public Integer getTeamTotalRank() {
		return this.teamTotalRank;
	}

	/**
	 * Total is zero if all three snatches or all three clean&jerks are failed.
	 * Failed lifts are indicated as negative amounts. Total is the sum of all good
	 * lifts otherwise. Null entries indicate that no data has been captured, and
	 * are counted as zero.
	 *
	 * @return the total
	 */
	public Integer getTotal() {
		final int snatchTotal = getSnatchTotal();
		if (snatchTotal == 0) {
			return 0;
		}
		final int cleanJerkTotal = getCleanJerkTotal();
		if (cleanJerkTotal == 0) {
			return 0;
		}
		return snatchTotal + cleanJerkTotal;
	}

	/**
	 * Gets the total points.
	 *
	 * @return the total points
	 */
	public int getTotalPoints() {
		int totalPoints = AthleteSorter.imwaPointsFormula(this);
		return totalPoints;
	}

	public int getTotalRank() {
		if (!isEligibleForIndividualRanking()) {
			return -1;
		}
		return (getMainRankings() != null ? getMainRankings().getTotalRank() : -1);
	}

	@JsonIgnore
	public Object getSnatchRankDisplay() {
		Category cat = getCategory();
		return ScoreboardRankData.formatExcelRank(this, getSnatchRank(), Ranking.SNATCH, cat, Translator.getLocale());
	}

	@JsonIgnore
	public Object getCleanJerkRankDisplay() {
		Category cat = getCategory();
		return ScoreboardRankData.formatExcelRank(this, getCleanJerkRank(), Ranking.CLEANJERK, cat,
		        Translator.getLocale());
	}

	@JsonIgnore
	public Object getTotalRankDisplay() {
		Category cat = getCategory();
		return ScoreboardRankData.formatExcelRank(this, getTotalRank(), Ranking.TOTAL, cat, Translator.getLocale());
	}

	@JsonIgnore
	public Object getCategoryScoreRankDisplay() {
		Category cat = getCategory();
		return ScoreboardRankData.formatExcelRank(this, getCategoryScoreRank(), Ranking.CATEGORY_SCORE, cat,
		        Translator.getLocale());
	}

	@JsonIgnore
	public Object getBestLifterRankDisplay() {
		Category cat = getCategory();
		return ScoreboardRankData.formatExcelRank(this, getBestLifterRank(), Ranking.BW_SINCLAIR, cat,
		        Translator.getLocale());
	}

	/**
	 * Gets the year of birth.
	 *
	 * @return the year of birth
	 */
	public Integer getYearOfBirth() {
		if (this.isoBirthDate != null) {
			// logger.trace(" getYearOfBirth {} {} {}", getFullBirthDate(),
			// getFullBirthDate().getYear(),
			// LoggerUtils.whereFrom());
			return Integer.parseInt(this.isoBirthDate.substring(0, 4));
		} else {
			return null;
		}
	}

	@Override
	public int hashCode() {
		return 31;
	}

	/**
	 * Checks if is a team member.
	 *
	 * @return true, if is a team member
	 */
	@Deprecated
	@JsonIgnore
	public boolean isATeamMember() {
		return isEligibleForTeamRanking();
	}

	@JsonIgnore
	public Boolean isCategoryFinished() {
		return getCategoryFinished();
	}

	public boolean isCheckTiming() {
		return this.checkTiming;
	}

	/**
	 * @return true if the last apparent change is a declaration
	 */
	public int isDeclaring() {
		// @formatter:off
		int attempt = getAttemptsDone() + 1;
		boolean declaring = false;
		boolean changing = false;
		switch (attempt) {
		case 1:
			declaring =
			(zeroIfInvalid(this.snatch1Declaration) > 0) &&
			(zeroIfInvalid(this.snatch1Change1) == 0) &&
			(zeroIfInvalid(this.snatch1Change2) == 0) &&
			(zeroIfInvalid(this.snatch1ActualLift) == 0);
			changing = false;
			break;
		case 2:
		{
			int ap = zeroIfInvalid(getSnatch2AutomaticProgression());
			int decl = zeroIfInvalid(this.snatch2Declaration);
			declaring =
					(ap > 0) &&
					(decl > 0) &&
					(zeroIfInvalid(this.snatch2Change1) == 0) &&
					(zeroIfInvalid(this.snatch2Change2) == 0) &&
					(zeroIfInvalid(this.snatch2ActualLift) == 0);
			changing = ap != decl;
		}
		break;
		case 3:
		{
			int ap = zeroIfInvalid(getSnatch3AutomaticProgression());
			int decl = zeroIfInvalid(this.snatch3Declaration);
			declaring =
					(ap > 0) &&
					(decl > 0) &&
					(zeroIfInvalid(this.snatch3Change1) == 0) &&
					(zeroIfInvalid(this.snatch3Change2) == 0) &&
					(zeroIfInvalid(this.snatch3ActualLift) == 0);
			changing = ap != decl;

		}
		break;
		case 4:
			declaring =
			(zeroIfInvalid(this.cleanJerk1Declaration) > 0) &&
			(zeroIfInvalid(this.cleanJerk1Change1) == 0) &&
			(zeroIfInvalid(this.cleanJerk1Change2) == 0) &&
			(zeroIfInvalid(this.cleanJerk1ActualLift) == 0);
			changing = false;
			break;
		case 5:
		{
			int ap = zeroIfInvalid(getCleanJerk2AutomaticProgression());
			int decl = zeroIfInvalid(this.cleanJerk2Declaration);
			declaring =
					(ap > 0) &&
					(decl > 0) &&
					(zeroIfInvalid(this.cleanJerk2Change1) == 0) &&
					(zeroIfInvalid(this.cleanJerk2Change2) == 0) &&
					(zeroIfInvalid(this.cleanJerk2ActualLift) == 0);
			changing = ap != decl;
		}
		break;
		case 6:
		{
			int ap = zeroIfInvalid(getCleanJerk3AutomaticProgression());
			int decl = zeroIfInvalid(this.cleanJerk3Declaration);
			declaring =
					(ap > 0) &&
					(decl > 0) &&
					(zeroIfInvalid(this.cleanJerk3Change1) == 0) &&
					(zeroIfInvalid(this.cleanJerk3Change2) == 0) &&
					(zeroIfInvalid(this.cleanJerk3ActualLift) == 0);
			changing = ap != decl;
		}
		break;
		}
		// @formatter:on
		if (declaring && changing) {
			return 1;
		} else if (declaring && !changing) {
			return 0;
		} else {
			return -1;
		}
	}

	@JsonIgnore
	public boolean isDone() {
		boolean notFinishedLifting = this.getCleanJerk3ActualLift() == null || this.getCleanJerk3ActualLift().isBlank()
				|| this.getCleanJerk3AsInteger() == null;
		if (notFinishedLifting) {
			Group g = getGroup();
			if (g == null || isNotLifting()) {
				// athlete has no session (no show was taken out), or did not weigh in when
				// their session's start numbers were assigned: ignore them in their category.
				return true;
			}
			if (g.isDone()) {
				// the session is done, the athlete did not weigh in, ignore them (no show not
				// taken out)
				boolean didNotWeighIn = getBodyWeight() == null || getBodyWeight() < 0.1;
				return didNotWeighIn;
			}
		}
		return !notFinishedLifting;
	}

	@JsonIgnore
	public boolean isDone(Group medalingSession) {
		// At the end of session "medalingSession", If a category still has athletes
		// that are not done, medals cannot be given out for that category
		Group athleteGroup = getGroup();
		if (athleteGroup == null || isNotLifting()) {
			// athletes that are registered in the medaling categories but were withdrawn
			// (have no session), or did not weigh in when their session's start numbers
			// were assigned, are considered done
			return true;
		}
		if (medalingSession != null && athleteGroup.equals(medalingSession)
				&& (getBodyWeight() == null || getBodyWeight() < 0.01)) {
			// athletes in a done session that have not weighed in are considered done.
			return true;
		}
		boolean notFinishedLifting = this.getCleanJerk3ActualLift() == null || this.getCleanJerk3ActualLift().isBlank()
				|| this.getCleanJerk3AsInteger() == null;
		return !notFinishedLifting;
	}

	/**
	 * @return true if the athlete did not weigh in for a session whose start numbers were assigned
	 * @see #NOT_LIFTING_START_NUMBER
	 */
	private boolean isNotLifting() {
		Integer startNumber = getStartNumber();
		Double bodyWeight = getBodyWeight();
		return startNumber != null && startNumber == NOT_LIFTING_START_NUMBER
				&& (bodyWeight == null || bodyWeight < 0.01);
	}

	public boolean isEligibleForIndividualRanking() {
		return this.getEffectiveIndividualEligibilityStatus() == EligibleForIndividualRankingStatus.ELIGIBLE;
	}

	public boolean isEligibleForTeamRanking() {
		return this.eligibleForTeamRanking;
	}

	/**
	 * Checks if is forced as current.
	 *
	 * @return true, if is forced as current
	 */
	@JsonIgnore
	public boolean isForcedAsCurrent() {
		return this.forcedAsCurrent;
	}

	public boolean isExtraTime() {
		return this.extraTime;
	}

	public void setExtraTime(boolean extraTime) {
		this.extraTime = extraTime;
	}

	/**
	 * Checks if is invited.
	 *
	 * @see #isEligibleForIndividualRanking()
	 * @return true, if is invited
	 */
	@Deprecated
	@JsonIgnore
	public boolean isInvited() {
		return !isEligibleForIndividualRanking();
	}

	@JsonIgnore
	public boolean isTeamMember() {
		return (getMainRankings() != null ? getMainRankings().getTeamMember() : false);
	}

	@JsonIgnore
	public boolean isMixedTeamMember() {
		return (getMainRankings() != null ? getMainRankings().getMixedTeamMember() : false);
	}

	@JsonIgnore
	public int getRawTotalPoints() {
		Participation mainRankings = getMainRankings();
		return mainRankings != null ? mainRankings.getRawTotalPoints() : 0;
	}

	@JsonIgnore
	public int getRawSnatchPoints() {
		Participation mainRankings = getMainRankings();
		return mainRankings != null ? mainRankings.getRawSnatchPoints() : 0;
	}

	@JsonIgnore
	public int getRawCleanJerkPoints() {
		Participation mainRankings = getMainRankings();
		return mainRankings != null ? mainRankings.getRawCleanJerkPoints() : 0;
	}

	@JsonIgnore
	public int getRawCombinedPoints() {
		Participation mainRankings = getMainRankings();
		return mainRankings != null ? mainRankings.getRawCombinedPoints() : 0;
	}

	@JsonIgnore
	public boolean isValidation() {
		return this.validation && !isSkipValidationsDuringImport();
	}

	/**
	 * Long dump.
	 *
	 * @return the string
	 */
	public String longDump() {
		final Category category = this.getCategory();
		final Group group = this.getGroup();
		return (new StringBuilder()).append(" lastName=" + this.getLastName())
				.append(" firstName=" + this.getFirstName()).append(" membership=" + this.getMembership())
				.append(" lotNumber=" + this.getLotNumber())
				.append(" group=" + (group != null ? group.getName() : null)).append(" team=" + this.getTeam())
				.append(" gender=" + this.getGender()).append(" bodyWeight=" + this.getBodyWeight())
				.append(" birthDate=" + this.getYearOfBirth())
				.append(" category=" + (category != null ? category.getDisplayName().toLowerCase() : null))
				.append(" actualCategory=" + this.getLongCategory().toString().toLowerCase())
				.append(" snatch1ActualLift=" + this.getSnatch1ActualLift())
				.append(" snatch2=" + this.getSnatch2ActualLift()).append(" snatch3=" + this.getSnatch3ActualLift())
				.append(" bestSnatch=" + this.getBestSnatch())
				.append(" cleanJerk1ActualLift=" + this.getCleanJerk1ActualLift())
				.append(" cleanJerk2=" + this.getCleanJerk2ActualLift())
				.append(" cleanJerk3=" + this.getCleanJerk3ActualLift()).append(" total=" + this.getTotal())
				.append(" totalRank=" + this.getRank()).append(" teamMember=" + this.getTeamMember()).toString();
	}

	public void removeEligibleCategory(Category category) {
		for (Iterator<Participation> iterator = this.participations.iterator(); iterator.hasNext();) {
			Participation participation = iterator.next();

			boolean athleteEqual = participation.getAthlete().equals(this);

			Category category2 = participation.getCategory();
			boolean categoryEqual = sameCategory(category, category2);
			if (athleteEqual && categoryEqual) {
				this.logger.trace("removeCategory removing {} {}", category, participation);
				iterator.remove();
				if (category2 != null) {
					category2.getParticipations().remove(participation);
				}
				participation.setAthlete(null);
				participation.setCategory(null);
			} else {
				this.logger.trace("removeCategory skipping {} {} {} {} {}", this, athleteEqual, participation, category,
						categoryEqual);
			}
		}
	}

	/**
	 * Reset forced as current.
	 */
	public void resetForcedAsCurrent() {
		setForcedAsCurrent(false);
	}



	@JsonIgnore
	public void setAgeGroupTeams(Set<String> s) {
		// we use strings because I can't figure out why AgeGroups don't behave properly
		// in a checkbox group
		List<Participation> participations2 = getParticipations();
		for (Participation p : participations2) {
			Category category2 = p.getCategory();
			if (category2 == null || category2.getAgeGroup() == null) {
				continue;
			}
			p.setTeamMember(s.contains(category2.getAgeGroup().getDisplayName()));
		}
	}

	@JsonIgnore
	public void setMixedAgeGroupTeams(Set<String> s) {
		List<Participation> participations2 = getParticipations();
		for (Participation p : participations2) {
			Category category2 = p.getCategory();
			if (category2 == null || category2.getAgeGroup() == null) {
				continue;
			}
			p.setMixedTeamMember(s.contains(category2.getAgeGroup().getCode()));
		}
	}

	/**
	 * Sets the attempts done.
	 *
	 * @param i the new attempts done
	 */
	public void setAttemptsDone(Integer i) {
	}

	/**
	 * Sets the best clean jerk.
	 *
	 * @param i the new best clean jerk
	 */
	public void setBestCleanJerk(Integer i) {
	}

	/**
	 * Sets the best snatch.
	 *
	 * @param i the new best snatch
	 */
	public void setBestSnatch(Integer i) {
	}

	/**
	 * Sets the birth date.
	 *
	 * @param birthYear the new birth date
	 */
	@Deprecated
	@JsonIgnore
	public void setBirthDate(Integer birthYear) {
		setYearOfBirth(birthYear);
	}

	/**
	 * Sets the body weight.
	 *
	 * @param bodyWeight the bodyWeight to set
	 */
	public void setBodyWeight(Double bodyWeight) {
		if (bodyWeight != null && bodyWeight <= 0.01) {
			this.bodyWeight = null;
		} else {
			this.bodyWeight = bodyWeight;
		}
	}

	/**
	 * Sets the category.
	 *
	 * @param newCategory the category to set
	 */
	public void computeCategory(Category newCategory) {
		if (newCategory != null) {
			// explicitly provided information, to be used if actual bodyweight is not yet
			// known
			setPresumedBodyWeight(newCategory.getMaximumWeight());
		}
		this.category = newCategory;
		computeMainRankings();
	}

	public void setCategory(Category category) {
		this.category = category;
	}

	@JsonIgnore
	public void setCategoryFinished(Boolean done) {
		// no-op, computed.
	}

	@JsonIgnore
	public void setStartingTotal80PercentRule(boolean ignored) {
		// ignored. computed property. setter needed for beans introspection.
	}

	public void setCategoryScoreCode(String unused) {
	}

	@JsonIgnore
	public void setCategoryScoreRank(int ignored) {
		// ignored. computed property. setter needed for beans introspection.
	}



	public void setCheckTiming(boolean checkTiming) {
		// logger.debug("setting timing check {}, {}", checkTiming,
		// LoggerUtils.stackTrace());
		this.checkTiming = checkTiming;
	}

	/**
	 * Sets the clean jerk 1 actual lift.
	 *
	 * @param cleanJerk1ActualLift the new clean jerk 1 actual lift
	 */
	public void setCleanJerk1ActualLift(String cleanJerk1ActualLift) {
		if (isValidation()) {
			validateCleanJerk1ActualLift(cleanJerk1ActualLift);
		}
		this.cleanJerk1ActualLift = cleanJerk1ActualLift;
		getLogger().info("{}{} cleanJerk1ActualLift={}", getFopLoggingName(), this.getShortName(),
				cleanJerk1ActualLift);
	}

	/**
	 * Sets the clean jerk 1 automatic progression.
	 *
	 * @param s the new clean jerk 1 automatic progression
	 */
	public void setCleanJerk1AutomaticProgression(String s) {
	}

	/**
	 * Sets the clean jerk 1 change 1.
	 *
	 * @param cleanJerk1Change1 the new clean jerk 1 change 1
	 */
	public void setCleanJerk1Change1(String cleanJerk1Change1) {
		if ("0".equals(cleanJerk1Change1)) {
			this.cleanJerk1Change1 = cleanJerk1Change1;
			getLogger().info("{}{} cleanJerk1Change1={}", getFopLoggingName(), this.getShortName(),
					cleanJerk1Change1);
			setCleanJerk1ActualLift("0");
			return;
		}
		if (isValidation()) {
			validateCleanJerk1Change1(cleanJerk1Change1);
		}
		this.cleanJerk1Change1 = cleanJerk1Change1;
		// validateStartingTotalsRule();

		getLogger().info("{}{} cleanJerk1Change1={}", getFopLoggingName(), this.getShortName(),
				cleanJerk1Change1);
	}

	/**
	 * Sets the clean jerk 1 change 2.
	 *
	 * @param cleanJerk1Change2 the new clean jerk 1 change 2
	 */
	public void setCleanJerk1Change2(String cleanJerk1Change2) {
		if ("0".equals(cleanJerk1Change2)) {
			this.cleanJerk1Change2 = cleanJerk1Change2;
			getLogger().info("{}{} cleanJerk1Change2={}", getFopLoggingName(), this.getShortName(),
					cleanJerk1Change2);
			setCleanJerk1ActualLift("0");
			return;
		}
		if (isValidation()) {
			validateCleanJerk1Change2(cleanJerk1Change2);
		}
		this.cleanJerk1Change2 = cleanJerk1Change2;
		// validateStartingTotalsRule();

		getLogger().info("{}{} cleanJerk1Change2={}", getFopLoggingName(), this.getShortName(),
				cleanJerk1Change2);
	}

	/**
	 * Sets the clean jerk 1 declaration.
	 *
	 * @param cleanJerk1Declaration the new clean jerk 1 declaration
	 */
	public void setCleanJerk1Declaration(String cleanJerk1Declaration) {
		// if ("0".equals(cleanJerk1Declaration)) {
		// this.cleanJerk1Declaration = cleanJerk1Declaration;
		// getLogger().info("{}{} cleanJerk1Declaration={}",
		// getFopLoggingName(), this.getShortName(),
		// cleanJerk1Declaration);
		// setCleanJerk1ActualLift("0");
		// return;
		// }

		if (isValidation()) {
			validateCleanJerk1Declaration(cleanJerk1Declaration);
		}
		this.cleanJerk1Declaration = cleanJerk1Declaration;
		// if (zeroIfInvalid(getSnatch1Declaration()) > 0)
		// // validateStartingTotalsRule();

		getLogger().info("{}{} cleanJerk1Declaration={}", getFopLoggingName(), this.getShortName(),
				cleanJerk1Declaration);
	}

	public void setCleanJerk1LiftTime(LocalDateTime cleanJerk1LiftTime) {
		this.cleanJerk1LiftTime = cleanJerk1LiftTime;
	}

	/**
	 * Sets the clean jerk 2 actual lift.
	 *
	 * @param cleanJerk2ActualLift the new clean jerk 2 actual lift
	 */
	public void setCleanJerk2ActualLift(String cleanJerk2ActualLift) {
		if (isValidation()) {
			validateCleanJerk2ActualLift(cleanJerk2ActualLift);
		}
		this.cleanJerk2ActualLift = cleanJerk2ActualLift;
		getLogger().info("{}{} cleanJerk2ActualLift={}", getFopLoggingName(), this.getShortName(),
				cleanJerk2ActualLift);

	}

	/**
	 * Sets the clean jerk 2 automatic progression.
	 *
	 * @param s the new clean jerk 2 automatic progression
	 */
	public void setCleanJerk2AutomaticProgression(String s) {
	}

	/**
	 * Sets the clean jerk 2 change 1.
	 *
	 * @param cleanJerk2Change1 the new clean jerk 2 change 1
	 */
	public void setCleanJerk2Change1(String cleanJerk2Change1) {
		if ("0".equals(cleanJerk2Change1)) {
			this.cleanJerk2Change1 = cleanJerk2Change1;
			getLogger().info("{}{} cleanJerk2Change1={}", getFopLoggingName(), this.getShortName(),
					cleanJerk2Change1);
			setCleanJerk2ActualLift("0");
			return;
		}
		if (isValidation()) {
			validateCleanJerk2Change1(cleanJerk2Change1);
		}
		this.cleanJerk2Change1 = cleanJerk2Change1;
		getLogger().info("{}{} cleanJerk2Change1={}", getFopLoggingName(), this.getShortName(),
				cleanJerk2Change1);
	}

	/**
	 * Sets the clean jerk 2 change 2.
	 *
	 * @param cleanJerk2Change2 the new clean jerk 2 change 2
	 */
	public void setCleanJerk2Change2(String cleanJerk2Change2) {
		if ("0".equals(cleanJerk2Change2)) {
			this.cleanJerk2Change2 = cleanJerk2Change2;
			getLogger().info("{}{} cleanJerk2Change2={}", getFopLoggingName(), this.getShortName(),
					cleanJerk2Change2);
			setCleanJerk2ActualLift("0");
			return;
		}
		if (isValidation()) {
			validateCleanJerk2Change2(cleanJerk2Change2);
		}
		this.cleanJerk2Change2 = cleanJerk2Change2;
		getLogger().info("{}{} cleanJerk2Change2={}", getFopLoggingName(), this.getShortName(),
				cleanJerk2Change2);
	}

	/**
	 * Sets the clean jerk 2 declaration.
	 *
	 * @param cleanJerk2Declaration the new clean jerk 2 declaration
	 */
	public void setCleanJerk2Declaration(String cleanJerk2Declaration) {
		if ("0".equals(cleanJerk2Declaration)) {
			this.cleanJerk2Declaration = cleanJerk2Declaration;
			getLogger().info("{}{} cleanJerk2Declaration={}", getFopLoggingName(), this.getShortName(),
					cleanJerk2Declaration);
			setCleanJerk2ActualLift("0");
			return;
		}
		if (isValidation()) {
			validateCleanJerk2Declaration(cleanJerk2Declaration);
		}
		this.cleanJerk2Declaration = cleanJerk2Declaration;
		getLogger().info("{}{} cleanJerk2Declaration={}", getFopLoggingName(), this.getShortName(),
				cleanJerk2Declaration);
	}

	public void setCleanJerk2LiftTime(LocalDateTime cleanJerk2LiftTime) {
		this.cleanJerk2LiftTime = cleanJerk2LiftTime;
	}

	/**
	 * Sets the clean jerk 3 actual lift.
	 *
	 * @param cleanJerk3ActualLift the new clean jerk 3 actual lift
	 */
	public void setCleanJerk3ActualLift(String cleanJerk3ActualLift) {
		if (isValidation()) {
			validateCleanJerk3ActualLift(cleanJerk3ActualLift);
		}

		this.cleanJerk3ActualLift = cleanJerk3ActualLift;
		getLogger().info("{}{} cleanJerk3ActualLift={}", getFopLoggingName(), this.getShortName(),
				cleanJerk3ActualLift);
	}

	/*
	 * General event framework: we implement the com.vaadin.event.MethodEventSource
	 * interface which defines how a notifier can call a method on a listener to
	 * signal that an event has occurred, and how the listener can
	 * register/unregister itself.
	 */

	/**
	 * Sets the clean jerk 3 automatic progression.
	 *
	 * @param s the new clean jerk 3 automatic progression
	 */
	public void setCleanJerk3AutomaticProgression(String s) {
	}

	/**
	 * Sets the clean jerk 3 change 1.
	 *
	 * @param cleanJerk3Change1 the new clean jerk 3 change 1
	 */
	public void setCleanJerk3Change1(String cleanJerk3Change1) {
		if ("0".equals(cleanJerk3Change1)) {
			this.cleanJerk3Change1 = cleanJerk3Change1;
			getLogger().info("{}{} cleanJerk3Change1={}", getFopLoggingName(), this.getShortName(),
					cleanJerk3Change1);
			setCleanJerk3ActualLift("0");
			return;
		}
		if (isValidation()) {
			validateCleanJerk3Change1(cleanJerk3Change1);
		}
		this.cleanJerk3Change1 = cleanJerk3Change1;
		getLogger().info("{}{} cleanJerk3Change1={}", getFopLoggingName(), this.getShortName(),
				cleanJerk3Change1);
	}

	/**
	 * Sets the clean jerk 3 change 2.
	 *
	 * @param cleanJerk3Change2 the new clean jerk 3 change 2
	 */
	public void setCleanJerk3Change2(String cleanJerk3Change2) {
		if ("0".equals(cleanJerk3Change2)) {
			this.cleanJerk3Change2 = cleanJerk3Change2;
			getLogger().info("{}{} cleanJerk3Change2={}", getFopLoggingName(), this.getShortName(),
					cleanJerk3Change2);
			setCleanJerk3ActualLift("0");
			return;
		}

		if (isValidation()) {
			validateCleanJerk3Change2(cleanJerk3Change2);
		}
		this.cleanJerk3Change2 = cleanJerk3Change2;
		getLogger().info("{}{} cleanJerk3Change2={}", getFopLoggingName(), this.getShortName(),
				cleanJerk3Change2);
	}

	/**
	 * Sets the clean jerk 3 declaration.
	 *
	 * @param cleanJerk3Declaration the new clean jerk 3 declaration
	 */
	public void setCleanJerk3Declaration(String cleanJerk3Declaration) {
		if ("0".equals(cleanJerk3Declaration)) {
			this.cleanJerk3Declaration = cleanJerk3Declaration;
			getLogger().info("{}{} cleanJerk3Declaration={}", getFopLoggingName(), this.getShortName(),
					cleanJerk3Declaration);
			setCleanJerk3ActualLift("0");
			return;
		}
		if (isValidation()) {
			validateCleanJerk3Declaration(cleanJerk3Declaration);
		}
		this.cleanJerk3Declaration = cleanJerk3Declaration;
		getLogger().info("{}{} cleanJerk3Declaration={}", getFopLoggingName(), this.getShortName(),
				cleanJerk3Declaration);
	}

	public void setCleanJerk3LiftTime(LocalDateTime cleanJerk3LiftTime) {
		this.cleanJerk3LiftTime = cleanJerk3LiftTime;
	}

	/**
	 * Sets the clean jerk attempts done.
	 *
	 * @param i the new clean jerk attempts done
	 */
	public void setCleanJerkAttemptsDone(Integer i) {
	}

	/**
	 * Sets the clean jerk points.
	 *
	 * @param points the new clean jerk points
	 */
	@JsonIgnore
	public void setCleanJerkPoints(Integer points) {
		// ignored. computed property. setter needed for beans introspection.
	}

	@JsonIgnore
	public void setCleanJerkRank(int ignored) {
		// ignored. computed property. setter needed for beans introspection.
	}

	/**
	 * @param club the team name
	 * @deprecated use {@link #setTeamName(String)}; still imported so that version 68 can read exports from 69
	 */
	@Deprecated
	public void setClub(String club) {
		setTeam(club);
	}

	/**
	 * @param coach the coach to set
	 */
	public void setCoach(String coach) {
		this.coach = coach;
	}

	public void setCombinedRank(int i) {
		this.combinedRank = i;
	}

	/**
	 * Text from an imported file: names and coach are plain text (tags removed), custom1 and custom2 may contain
	 * formatting (only script content removed).
	 */
	public void cleanImportedText() {
		this.lastName = HtmlSanitizer.toPlainText(this.lastName);
		this.firstName = HtmlSanitizer.toPlainText(this.firstName);
		this.preferredLastName = HtmlSanitizer.toPlainText(this.preferredLastName);
		this.preferredFirstName = HtmlSanitizer.toPlainText(this.preferredFirstName);
		this.speakerNotes = HtmlSanitizer.toPlainText(this.speakerNotes);
		this.coach = HtmlSanitizer.toPlainText(this.coach);
		this.custom1 = HtmlSanitizer.cleanFormattedText(this.custom1);
		this.custom2 = HtmlSanitizer.cleanFormattedText(this.custom2);
	}

	public void setCustom1(String v) {
		this.custom1 = v;
	}

	public void setCustom2(String v) {
		this.custom2 = v;
	}

	@JsonProperty("extra")
	public void setExtra(Map<String, Object> extra) {
		if (extra == null || extra.isEmpty()) {
			this.extra = null;
			return;
		}
		try {
			this.extra = EXTRA_MAPPER.writeValueAsString(extra);
		} catch (Exception e) {
			throw new IllegalArgumentException("Unable to write athlete extra JSON", e);
		}
	}

	@JsonIgnore
	public void setExtraJson(String extraJson) {
		this.extra = extraJson;
	}

	/**
	 * Sets the custom points.
	 *
	 * @param customPoints the new custom points
	 */
	@JsonIgnore
	public void setCustomPoints(Integer customPoints) {
		// ignored. computed property. setter needed for beans introspection.
	}

	/**
	 * Sets the custom rank.
	 *
	 * @param customRank the new custom rank
	 */
	@JsonIgnore
	public void setCustomRank(Integer customRank) {
		// ignored. computed property. setter needed for beans introspection
	}

	/**
	 * Sets the custom score.
	 *
	 * @param customScore the new custom score
	 */
	public void setCustomScore(Double customScore) {
		this.customScore = customScore;
	}

	public void setEligibleCategories(Set<Category> newEligibles) {

		List<Participation> participations2 = getParticipations();

		Set<String> membershipCategories = participations2.stream().filter(p -> p.getTeamMember())
				.map(p -> p.getCategory().getCode()).collect(Collectors.toSet());

		Set<Category> oldEligibles = getEligibleCategories();
		if (oldEligibles != null) {
			for (Category cat : oldEligibles) {
				removeEligibleCategory(cat);
			}
		}
		if (newEligibles != null) {
			for (Category cat : newEligibles) {
				boolean membership = membershipCategories.contains(cat.getCode());
				addEligibleCategory(cat, membership); // creates new join table entry, links from category as well.
			}
		}
	}

	public void setEligibleForIndividualRanking(boolean eligibleForIndividualRanking) {
		// setter behavior
		this.eligibleForIndividualRanking = eligibleForIndividualRanking;

		// derived values
		if (eligibleForIndividualRanking) {
			// Explicitly mark as eligible when coming from a non-inclusion state.
			if (this.individualEligibilityStatus == null
					|| !this.individualEligibilityStatus.isInclusion()) {
				this.individualEligibilityStatus = EligibleForIndividualRankingStatus.ELIGIBLE;
			}
			return;
		} else {
			// Setting to false keeps existing explicit non-eligible statuses when present.
			if (this.individualEligibilityStatus == null
					|| (this.individualEligibilityStatus != null && this.individualEligibilityStatus.isInclusion())) {
				this.individualEligibilityStatus = EligibleForIndividualRankingStatus.OOC_INVITED;
			}
		}
	}

	public EligibleForIndividualRankingStatus getIndividualEligibilityStatus() {
		return this.individualEligibilityStatus;
	}

	/**
	 * Return the effective participation status: if an explicit enum is set return
	 * it, otherwise map the legacy boolean to ELIGIBLE / OOC_INVITED.
	 */
	public EligibleForIndividualRankingStatus getEffectiveIndividualEligibilityStatus() {
		if (this.individualEligibilityStatus != null) {
			return this.individualEligibilityStatus;
		}
		return this.eligibleForIndividualRanking ? EligibleForIndividualRankingStatus.ELIGIBLE
				: EligibleForIndividualRankingStatus.OOC_INVITED;
	}

	@JsonIgnore
	public EligibleForIndividualRankingStatus getParticipationStatus() {
		return AthleteSorter.getEffectiveIndividualEligibilityStatus(this, getCategory());
	}

	public void setIndividualEligibilityStatus(EligibleForIndividualRankingStatus status) {
		if (status != null && status.isInsufficientTotal()) {
			throw new IllegalArgumentException("DNF participation statuses are computed and cannot be stored");
		}
		this.individualEligibilityStatus = status;
		// If status is non-null, derive the boolean from the enum (ELIGIBLE -> true,
		// others -> false).
		// If status is null, leave the boolean unchanged to preserve legacy database
		// semantics.
		if (status != null) {
			this.eligibleForIndividualRanking = (status == EligibleForIndividualRankingStatus.ELIGIBLE);
		}
	}

	@JsonIgnore
	public Long getMetadataUpdatedAt() {
		return this.metadataUpdatedAt;
	}

	void setMetadataUpdatedAt(Long metadataUpdatedAt) {
		this.metadataUpdatedAt = metadataUpdatedAt;
	}

	/** Raw stored values: the public getters trim names, may fix their case, and derive the eligibility boolean. */
	AthleteMetadata metadata() {
		return new AthleteMetadata(this.firstName, this.lastName, this.getPreferredFirstName(),
		        this.getPreferredLastName(), this.getSpeakerNotes(), this.team, this.federationCodes,
		        this.eligibleForIndividualRanking, this.individualEligibilityStatus, this.extraTime);
	}

	/** Bypass the coupled eligibility setters so preservation retains the exact stored boolean and nullable enum. */
	void applyMetadata(AthleteMetadata metadata) {
		this.firstName = metadata.firstName();
		this.lastName = metadata.lastName();
		this.setPreferredFirstName(metadata.preferredFirstName());
		this.setPreferredLastName(metadata.preferredLastName());
		this.setSpeakerNotes(metadata.speakerNotes());
		this.team = metadata.team();
		this.federationCodes = metadata.federationCodes();
		this.eligibleForIndividualRanking = metadata.eligibleForIndividualRanking();
		this.individualEligibilityStatus = metadata.individualEligibilityStatus();
		this.extraTime = metadata.extraTime();
	}

	public void setEligibleForTeamRanking(boolean eligibleForTeamRanking) {
		this.eligibleForTeamRanking = eligibleForTeamRanking;
	}

	public void setEntryTotal(Integer entryTotal) {
		// intentional, legacy name in database
		setQualifyingTotal(entryTotal);
	}

	public void setFederationCodes(String federationCodes) {
		this.federationCodes = federationCodes;
	}

	/**
	 * Sets the first name.
	 *
	 * @param firstName the firstName to set
	 */
	public void setFirstName(String firstName) {
		this.firstName = firstName;
	}

	public void setFop(FieldOfPlay fop) {
		// logger.debug("+setting fop {} for {}", fop, this.getShortName());
		this.fop = fop;
	}

	/**
	 * Sets the forced as current.
	 *
	 * @param forcedAsCurrent the new forced as current
	 */
	public void setForcedAsCurrent(boolean forcedAsCurrent) {
		// logger.trace("setForcedAsCurrent({}) from {}", forcedAsCurrent,
		// LoggerUtils.whereFrom());
		this.forcedAsCurrent = forcedAsCurrent;
	}

	/**
	 * Sets the full birth date.
	 *
	 * @param fullBirthDate the fullBirthDate to set
	 */
	@JsonIgnore
	public void setFullBirthDate(LocalDate fullBirthDate) {
		// logger.trace("setting {} {} {}",getShortName(), fullBirthDate,
		// LoggerUtils.whereFrom());
		this.isoBirthDate = fullBirthDate == null ? null : fullBirthDate.toString();
	}

	@JsonIgnore
	public void setIsoBirthDate(String isoBirthDate) {
		if (isoBirthDate == null || isoBirthDate.isBlank()) {
			this.isoBirthDate = null;
			return;
		}

		String normalized = isoBirthDate.trim();
		if (normalized.matches("\\d{4}")) {
			this.isoBirthDate = normalized;
			return;
		}
		if (!normalized.matches("\\d{4}-\\d{2}-\\d{2}")) {
			throw new IllegalArgumentException("Birth date must be YYYY or YYYY-MM-DD");
		}
		try {
			this.isoBirthDate = LocalDate.parse(normalized).toString();
		} catch (DateTimeException e) {
			throw new IllegalArgumentException("Birth date must be YYYY or YYYY-MM-DD", e);
		}
	}

	@JsonSetter("fullBirthDate")
	public void importFullBirthDate(LocalDate fullBirthDate) {
		if (!this.isoBirthDateImported) {
			setFullBirthDate(fullBirthDate);
		}
	}

	@JsonSetter("isoBirthDate")
	public void importIsoBirthDate(String isoBirthDate) {
		this.isoBirthDateImported = true;
		setIsoBirthDate(isoBirthDate);
	}





	/**
	 * Sets the gender.
	 *
	 * @param string the gender to set
	 */
	public void setGender(Gender gender) {
		this.gender = gender;
	}

	/**
	 * Sets the competition session.
	 *
	 * @param group the group to set
	 */
	public void setGroup(Group group) {
		// System.err./**/println("setting session
		// "+group+"\n"+LoggerUtils.whereFrom());
		this.group = group;
	}

	/**
	 * @param id the id to set
	 */
	public void setId(Long id) {
		this.id = id;
	}

	/**
	 * Sets the last name.
	 *
	 * @param lastName the lastName to set
	 */
	public void setLastName(String lastName) {
		this.lastName = lastName;
	}

	/**
	 * Sets the lift order rank.
	 *
	 * @param liftOrder the new lift order rank
	 */
	public void setLiftOrderRank(Integer liftOrder) {
		this.liftOrderRank = liftOrder;
	}

	public void setLoggerLevel(Level newLevel) {
		getLogger().setLevel(newLevel);
	}

	/**
	 * Sets the lot number.
	 *
	 * @param lotNumber the lotNumber to set
	 */
	public void setLotNumber(Integer lotNumber) {
		this.lotNumber = lotNumber;
	}

	public void setMainRankings(Participation mainRankings) {
		this.mainRankings = mainRankings;
	}

	/**
	 * Sets the membership.
	 *
	 * @param membership the new membership
	 */
	public void setMembership(String membership) {
		this.membership = membership;
	}

	/**
	 * Sets the next attempt requested weight.
	 *
	 * @param i the new next attempt requested weight
	 */
	public void setNextAttemptRequestedWeight(Integer i) {
	}

	public void setParticipations(List<Participation> participations) {
		this.participations = participations;
		computeMainRankings();
	}

	public void setPersonalBestCleanJerk(Integer personalBestCleanJerk) {
		this.personalBestCleanJerk = personalBestCleanJerk;
	}

	public void setPersonalBestSnatch(Integer personalBestSnatch) {
		this.personalBestSnatch = personalBestSnatch;
	}

	public void setPersonalBestTotal(Integer personalBestTotal) {
		this.personalBestTotal = personalBestTotal;
	}

	public void setPresumedBodyWeight(Double presumedBodyWeight) {
		this.presumedBodyWeight = presumedBodyWeight;
	}

	/**
	 * When adding/deleting categories without knowing the actual bodyweight, we
	 * need to keep the last bodyweight we were factually told about by a human
	 * (either by explicitly setting the category, or through a registration file)
	 *
	 * if cat 59kg is deleted, the presumed category will become 64kg, but the
	 * presumed bodyweight remains 59 -- the switch to 64 is not from factual
	 * information about the lifter, it is something we made up. If we reinstate 59,
	 * the lifter will be again assumed to be 59.
	 *
	 * @param category
	 */

	public void setPresumedCategory(Category category) {
		// this relies on the fact that Hibernate/JPA field accesses use reflection
		// and do NOT call setCategory (which would change the presumed body weight,
		// something
		// we do NOT want.
		this.category = category;
	}




	/**
	 * Sets the qualifying total.
	 *
	 * @param qualifyingTotal the new qualifying total
	 */
	public void setQualifyingTotal(Integer qualifyingTotal) {
		this.qualifyingTotal = qualifyingTotal;
	}

	/**
	 * Sets the category. There is no longer a registration category.
	 *
	 * @param registrationCategory the new registration category
	 */
	@Deprecated
	public void setRegistrationCategory(Category registrationCategory) {
		this.category = registrationCategory;
	}

	/**
	 * Sets the robi rank.
	 *
	 * @param robiRank the new robi rank
	 */

	public void setSessionPattern(String ignored) {

	}

	/**
	 * Sets the sinclair rank.
	 *
	 * @param sinclairRank the new sinclair rank
	 */


	/**
	 * Sets the snatch 1 actual lift.
	 *
	 * @param snatch1ActualLift the new snatch 1 actual lift
	 */
	public void setSnatch1ActualLift(String snatch1ActualLift) {
		if (isValidation()) {
			validateSnatch1ActualLift(snatch1ActualLift);
		}
		this.snatch1ActualLift = snatch1ActualLift;
		getLogger().info("{}{} snatch1ActualLift={}", getFopLoggingName(), this.getShortName(),
				snatch1ActualLift);
	}

	/**
	 * Sets the snatch 1 automatic progression.
	 *
	 * @param s the new snatch 1 automatic progression
	 */
	public void setSnatch1AutomaticProgression(String s) {
	}

	/**
	 * Sets the snatch 1 change 1.
	 *
	 * @param snatch1Change1 the new snatch 1 change 1
	 */
	public void setSnatch1Change1(String snatch1Change1) {
		if ("0".equals(snatch1Change1)) {
			this.snatch1Change1 = snatch1Change1;
			getLogger().info("{}{} snatch1Change1={}", getFopLoggingName(), this.getShortName(),
					snatch1Change1);
			setSnatch1ActualLift("0");
			return;
		}
		getLogger().info("{}{} snatch1Change1={}", getFopLoggingName(), this.getShortName(),
				snatch1Change1);
		if (isValidation()) {
			validateSnatch1Change1(snatch1Change1);
		}
		this.snatch1Change1 = snatch1Change1;
		// validateStartingTotalsRule();
	}

	/**
	 * Sets the snatch 1 change 2.
	 *
	 * @param snatch1Change2 the new snatch 1 change 2
	 */
	public void setSnatch1Change2(String snatch1Change2) {
		if ("0".equals(snatch1Change2)) {
			this.snatch1Change2 = snatch1Change2;
			getLogger().info("{}{} snatch1Change2={}", getFopLoggingName(), this.getShortName(),
					snatch1Change2);
			setSnatch1ActualLift("0");
			return;
		}
		getLogger().info("{}{} snatch1Change2={}", getFopLoggingName(), this.getShortName(),
				snatch1Change2);
		if (isValidation()) {
			try {
				validateSnatch1Change2(snatch1Change2);
			} catch (Exception e) {
				throw e;
			}
		}
		this.snatch1Change2 = snatch1Change2;

	}

	/**
	 * Sets the snatch 1 declaration.
	 *
	 * @param snatch1Declaration the new snatch 1 declaration
	 */
	public void setSnatch1Declaration(String snatch1Declaration) {
		if (isValidation()) {
			validateSnatch1Declaration(snatch1Declaration);
		}
		this.snatch1Declaration = snatch1Declaration;
		getLogger().info("{}{} snatch1Declaration={}", getFopLoggingName(), this.getShortName(),
				snatch1Declaration);
	}

	public void setSnatch1LiftTime(LocalDateTime snatch1LiftTime) {
		this.snatch1LiftTime = snatch1LiftTime;
	}

	/**
	 * Sets the snatch 2 actual lift.
	 *
	 * @param snatch2ActualLift the new snatch 2 actual lift
	 */
	public void setSnatch2ActualLift(String snatch2ActualLift) {
		if (isValidation()) {
			validateSnatch2ActualLift(snatch2ActualLift);
		}
		this.snatch2ActualLift = snatch2ActualLift;
		getLogger().info("{}{} snatch2ActualLift={}", getFopLoggingName(), this.getShortName(),
				snatch2ActualLift);
	}

	/**
	 * Sets the snatch 2 automatic progression.
	 *
	 * @param s the new snatch 2 automatic progression
	 */
	public void setSnatch2AutomaticProgression(String s) {
	}

	/**
	 * Sets the snatch 2 change 1.
	 *
	 * @param snatch2Change1 the new snatch 2 change 1
	 */
	public void setSnatch2Change1(String snatch2Change1) {
		if ("0".equals(snatch2Change1)) {
			this.snatch2Change1 = snatch2Change1;
			getLogger().info("{}{} snatch2Change1={}", getFopLoggingName(), this.getShortName(),
					snatch2Change1);
			setSnatch2ActualLift("0");
			return;
		}
		if (isValidation()) {
			validateSnatch2Change1(snatch2Change1);
		}
		this.snatch2Change1 = snatch2Change1;
		getLogger().info("{}{} snatch2Change1={}", getFopLoggingName(), this.getShortName(),
				snatch2Change1);
	}

	/**
	 * Sets the snatch 2 change 2.
	 *
	 * @param snatch2Change2 the new snatch 2 change 2
	 */
	public void setSnatch2Change2(String snatch2Change2) {
		if ("0".equals(snatch2Change2)) {
			this.snatch2Change2 = snatch2Change2;
			getLogger().info("{}{} snatch2Change2={}", getFopLoggingName(), this.getShortName(),
					snatch2Change2);
			setSnatch2ActualLift("0");
			return;
		}
		if (isValidation()) {
			validateSnatch2Change2(snatch2Change2);
		}
		this.snatch2Change2 = snatch2Change2;
		getLogger().info("{}{} snatch2Change2={}", getFopLoggingName(), this.getShortName(),
				snatch2Change2);
	}

	/**
	 * Sets the snatch 2 declaration.
	 *
	 * @param snatch2Declaration the new snatch 2 declaration
	 */
	public void setSnatch2Declaration(String snatch2Declaration) {
		if ("0".equals(snatch2Declaration)) {
			this.snatch2Declaration = snatch2Declaration;
			getLogger().info("{}{} snatch2Declaration={}", getFopLoggingName(), this.getShortName(),
					snatch2Declaration);
			setSnatch2ActualLift("0");
			return;
		}
		if (isValidation()) {
			validateSnatch2Declaration(snatch2Declaration);
		}
		this.snatch2Declaration = snatch2Declaration;
		getLogger().info("{}{} snatch2Declaration={}", getFopLoggingName(), this.getShortName(),
				snatch2Declaration);
	}

	public void setSnatch2LiftTime(LocalDateTime snatch2LiftTime) {
		this.snatch2LiftTime = snatch2LiftTime;
	}

	/**
	 * Sets the snatch 3 actual lift.
	 *
	 * @param snatch3ActualLift the new snatch 3 actual lift
	 */
	public void setSnatch3ActualLift(String snatch3ActualLift) {
		if (isValidation()) {
			validateSnatch3ActualLift(snatch3ActualLift);
		}

		this.snatch3ActualLift = snatch3ActualLift;
		getLogger().info("{}{} snatch3ActualLift={}", getFopLoggingName(), this.getShortName(),
				snatch3ActualLift);
	}

	/**
	 * Sets the snatch 3 automatic progression.
	 *
	 * @param s the new snatch 3 automatic progression
	 */
	public void setSnatch3AutomaticProgression(String s) {
	}

	/**
	 * Sets the snatch 3 change 1.
	 *
	 * @param snatch3Change1 the new snatch 3 change 1
	 */
	public void setSnatch3Change1(String snatch3Change1) {
		if ("0".equals(snatch3Change1)) {
			this.snatch3Change1 = snatch3Change1;
			getLogger().info("{}{} snatch3Change1={}", getFopLoggingName(), this.getShortName(),
					snatch3Change1);
			setSnatch3ActualLift("0");
			return;
		}
		if (isValidation()) {
			validateSnatch3Change1(snatch3Change1);
		}
		this.snatch3Change1 = snatch3Change1;
		getLogger().info("{}{} snatch3Change1={}", getFopLoggingName(), this.getShortName(),
				snatch3Change1);
	}

	/**
	 * Sets the snatch 3 change 2.
	 *
	 * @param snatch3Change2 the new snatch 3 change 2
	 */
	public void setSnatch3Change2(String snatch3Change2) {
		if ("0".equals(snatch3Change2)) {
			this.snatch3Change2 = snatch3Change2;
			getLogger().info("{}{} snatch3Change2={}", getFopLoggingName(), this.getShortName(),
					snatch3Change2);
			setSnatch3ActualLift("0");
			return;
		}
		if (isValidation()) {
			validateSnatch3Change2(snatch3Change2);
		}
		this.snatch3Change2 = snatch3Change2;
		getLogger().info("{}{} snatch3Change2={}", getFopLoggingName(), this.getShortName(),
				snatch3Change2);
	}

	/**
	 * Sets the snatch 3 declaration.
	 *
	 * @param snatch3Declaration the new snatch 3 declaration
	 */
	public void setSnatch3Declaration(String snatch3Declaration) {
		if ("0".equals(snatch3Declaration)) {
			this.snatch3Declaration = snatch3Declaration;
			getLogger().info("{}{} snatch3Declaration={}", getFopLoggingName(), this.getShortName(),
					snatch3Declaration);
			setSnatch3ActualLift("0");
			return;
		}
		if (isValidation()) {
			validateSnatch3Declaration(snatch3Declaration);
		}
		this.snatch3Declaration = snatch3Declaration;
		getLogger().info("{}{} snatch3Declaration={}", getFopLoggingName(), this.getShortName(),
				snatch3Declaration);
	}

	public void setSnatch3LiftTime(LocalDateTime snatch3LiftTime) {
		this.snatch3LiftTime = snatch3LiftTime;
	}

	/**
	 * Sets the snatch attempts done.
	 *
	 * @param i the new snatch attempts done
	 */
	public void setSnatchAttemptsDone(Integer i) {
	}

	/**
	 * Sets the snatch points.
	 *
	 * @param snatchPoints the new snatch points
	 */
	@JsonIgnore
	public void setSnatchPoints(Integer snatchPoints) {
		// ignored. computed property. setter needed for beans introspection.
	}

	@JsonIgnore
	public void setSnatchRank(int ignored) {
		// ignored. computed property. setter needed for beans introspection.
	}

	@JsonIgnore
	public void setSortedCategoriesAsString() {
	}

	public void setStartingTotalViolation(boolean startingTotalViolation) {
		this.startingTotalViolation = startingTotalViolation;
	}

	/**
	 * Sets the start number.
	 *
	 * @param startNumber the new start number
	 */
	public void setStartNumber(Integer startNumber) {
		this.startNumber = startNumber;
	}

	/**
	 * @param s = A/B/C/D group -- we don't use the word group because of confusion
	 *          with session.
	 */
	public void setSubCategory(String s) {
		this.subCategory = s;
	}

	/**
	 * Sets the team.
	 *
	 * @param club the new team
	 */
	public void setTeam(String club) {
		this.team = club;
	}

	/**
	 * Sets the team clean jerk rank.
	 *
	 * @param teamCJRank the new team clean jerk rank
	 */
	public void setTeamCleanJerkRank(Integer teamCJRank) {
		this.teamCleanJerkRank = teamCJRank;
	}

	/**
	 * Sets the team combined rank.
	 *
	 * @param teamCombinedRank the new team combined rank
	 */
	public void setTeamCombinedRank(Integer teamCombinedRank) {
		this.teamCombinedRank = teamCombinedRank;
	}

	/**
	 * Sets the team total rank.
	 *
	 * @param teamTotalRank the new team total rank
	 */
	public void setTeamCustomRank(Integer teamCustomRank) {
		this.teamCustomRank = teamCustomRank;
	}

	public void setTeamMember(boolean member) {
		throw new UnsupportedOperationException("Team Membership should be updated via PAthlete");
	}

	public void setMixedTeamMember(boolean member) {
		throw new UnsupportedOperationException("Mixed Team Membership should be updated via PAthlete");
	}

	/**
	 * Sets the team robi rank.
	 *
	 * @param teamRobiRank the new team robi rank
	 */
	public void setTeamRobiRank(Integer teamRobiRank) {
		this.teamRobiRank = teamRobiRank;
	}

	/**
	 * Sets the team sinclair rank.
	 *
	 * @param teamSinclairRank the new team sinclair rank
	 */
	public void setTeamSinclairRank(Integer teamSinclairRank) {
		this.teamSinclairRank = teamSinclairRank;
	}

	/**
	 * Sets the team snatch rank.
	 *
	 * @param teamSnatchRank the new team snatch rank
	 */
	public void setTeamSnatchRank(Integer teamSnatchRank) {
		this.teamSnatchRank = teamSnatchRank;
	}

	/**
	 * Sets the team total rank.
	 *
	 * @param teamTotalRank the new team total rank
	 */
	public void setTeamTotalRank(Integer teamTotalRank) {
		this.teamTotalRank = teamTotalRank;
	}

	/**
	 * Sets the total.
	 *
	 * @param i the new total
	 */
	public void setTotal(Integer i) {
	}

	/**
	 * Sets the total points.
	 *
	 * @param totalPoints the new total points
	 */
	@JsonIgnore
	public void setTotalPoints(Integer totalPoints) {
		// ignored. computed property. setter needed for beans introspection.
	}

	@JsonIgnore
	public void setTotalRank(int ignored) {
		// ignored. computed property. setter needed for beans introspection.
	}

	public void setValidation(boolean validation) {
		this.validation = validation;
	}

	/**
	 * Sets the year of birth.
	 *
	 * @param birthYear the new year of birth
	 */
	@JsonIgnore
	public void setYearOfBirth(Integer birthYear) {
		setFullBirthDateFromYear(birthYear);
	}

	public int startingTotalDelta() {
		if (!Competition.getCurrent().isEffectiveEnforce20kgRule()) {
			return 0;
		}
		return startingTotalDelta(getStartingTotalMargin(getCategory(), getEntryTotal()));
	}

	public int startingTotalDelta(int allowedMargin) {
		int sn1Decl = zeroIfInvalid(this.snatch1Declaration);
		int cj1Decl = zeroIfInvalid(this.cleanJerk1Declaration);
		getLogger().trace("prior to checking {} {}", sn1Decl, cj1Decl);
		if (sn1Decl == 0 && cj1Decl == 0) {
			return 0; // do not complain on registration form or empty weigh-in form.
		}
		Integer snatch1Request = last(sn1Decl, zeroIfInvalid(this.snatch1Change1), zeroIfInvalid(this.snatch1Change2));
		Integer cleanJerk1Request = last(cj1Decl, zeroIfInvalid(this.cleanJerk1Change1),
				zeroIfInvalid(this.cleanJerk1Change2));
		return startingTotalDelta(snatch1Request, cleanJerk1Request, getEntryTotal(), allowedMargin);
	}

	public int startingDeclarationTotalDelta() {
		if (!Competition.getCurrent().isEffectiveEnforce20kgRule()) {
			return 0;
		}
		return startingDeclarationTotalDelta(getStartingTotalMargin(getCategory(), getEntryTotal()));
	}

	public int startingDeclarationTotalDelta(int allowedMargin) {
		return startingTotalDelta(zeroIfInvalid(this.snatch1Declaration),
		        zeroIfInvalid(this.cleanJerk1Declaration), getEntryTotal(), allowedMargin);
	}

	public boolean hasFirstAttemptChanges() {
		return !getSnatch1Change1().isBlank() || !getSnatch1Change2().isBlank()
		        || !getCleanJerk1Change1().isBlank() || !getCleanJerk1Change2().isBlank();
	}

	public boolean hasStartingTotalDebt() {
		return hasFirstAttemptChanges() && startingTotalDelta() > 0;
	}

	public boolean hasStartingTotalDebt(int allowedMargin) {
		return hasFirstAttemptChanges() && startingTotalDelta(allowedMargin) > 0;
	}

	public int getRequiredCleanJerkForStartingTotal() {
		return getRequestedWeightForAttempt(4) + Math.max(0, startingTotalDelta());
	}

	public int getRequiredCleanJerkForStartingTotal(int allowedMargin) {
		return getRequestedWeightForAttempt(4) + Math.max(0, startingTotalDelta(allowedMargin));
	}

	/**
	 * Successful lift.
	 */
	public void successfulLift() {
		try {
			getLogger().info("{}good lift for {}", getFopLoggingName(), this.getShortName());
			final String weight = Integer.toString(getNextAttemptRequestedWeight());
			doLift(weight);
		} catch (Exception e) {
			getLogger().error(e.getLocalizedMessage());
		}
	}

	public String toShortString() {
		Integer startNumber2 = getStartNumber();
		String prefix = getGroup() + "." + (startNumber2 != null ? "[" + startNumber2.toString() + "]" : "");
		if (getLastName() != null) {
			return prefix + "_" + getLastName() + "_" + getFirstName();
		} else {
			return prefix;
		}
	}

	/*
	 * (non-Javadoc)
	 *
	 * @see java.lang.Object#toString()
	 */
	@Override
	public String toString() {
		Integer startNumber2 = getStartNumber();
		String prefix = getGroup() + "." + (startNumber2 != null ? startNumber2.toString() : "");
		String suffix = "_id" + getId() + "_" + System.identityHashCode(this);
		if (getLastName() != null) {
			return prefix + "_" + getLastName() + "_" + getFirstName() + suffix;
		} else {
			return prefix + suffix;
		}
	}

	public String toStringRanks() {
		return getSnatchRank() + " " + getCleanJerkRank() + " " + getTotalRank();
	}

	/**
	 * @param curLift
	 * @param actualLift
	 */
	public void validateActualLift(int curLift, String automaticProgression, String declaration, String change1,
			String change2, String actualLift) {
		if (actualLift == null || actualLift.trim().length() == 0 || !isValidation()) {
			return;
		}
		int lastChange = last(zeroIfInvalid(automaticProgression), zeroIfInvalid(declaration),
				zeroIfInvalid(change1), zeroIfInvalid(change2));
		final int iAutomaticProgression = zeroIfInvalid(automaticProgression);
		final int liftedWeight = zeroIfInvalid(actualLift);

		// getLogger().trace(
		// "declaredChanges={} automaticProgression={} declaration={} change1={}
		// change2={} liftedWeight={}",
		// lastChange, automaticProgression, declaration, change1, change2,
		// liftedWeight);
		if (liftedWeight == 0) {
			// Athlete is not taking try; always ok no matter what was declared.
			return;
		}
		// allow empty declaration (declaration == automatic progression).
		// if (validation) validateDeclaration(curLift, automaticProgression,
		// declaration, change1, change2, actualLift);
		final boolean lastChangeTooLow = lastChange >= iAutomaticProgression;
		final boolean liftedWeightOk = Math.abs(liftedWeight) == lastChange;
		if (liftedWeightOk && lastChangeTooLow) {
		} else {
			if (!lastChangeTooLow) {
				throw new RuleViolationException.LastChangeTooLow(this, curLift, lastChange, iAutomaticProgression);
			}
			if (!liftedWeightOk) {
				throw new RuleViolationException.LiftValueNotWhatWasRequested(this, curLift, actualLift, lastChange,
						liftedWeight);
			}
		}
	}

	public boolean validateCleanJerk1ActualLift(String cleanJerk1ActualLift) throws RuleViolationException {
		validateActualLift(3, getCleanJerk1AutomaticProgression(), this.cleanJerk1Declaration, this.cleanJerk1Change1,
				this.cleanJerk1Change2, cleanJerk1ActualLift);
		return true;
	}

	public boolean validateCleanJerk1Change1(String cleanJerk1Change1) throws RuleViolationException {
		validateChange1(3, getCleanJerk1AutomaticProgression(), this.cleanJerk1Declaration, cleanJerk1Change1,
				this.cleanJerk1Change2, this.cleanJerk1ActualLift, false);
		// validateStartingTotalsRule(snatch1Declaration, snatch1Change1,
		// snatch1Change2, cleanJerk1Declaration,
		// cleanJerk1Change1, cleanJerk1Change2);
		return true;
	}

	/**
	 * @param cleanJerk1Change2
	 * @return
	 * @throws RuleViolationException
	 */
	public boolean validateCleanJerk1Change2(String cleanJerk1Change2) throws RuleViolationException {
		validateChange2(3, getCleanJerk1AutomaticProgression(), this.cleanJerk1Declaration, this.cleanJerk1Change1,
				cleanJerk1Change2, this.cleanJerk1ActualLift, false);
		// validateStartingTotalsRule(snatch1Declaration, snatch1Change1,
		// snatch1Change2, cleanJerk1Declaration,
		// cleanJerk1Change1, cleanJerk1Change2);
		return true;
	}

	// /**
	// * Null-safe comparison for longs.
	// *
	// * @param o1
	// * @param o2
	// * @return
	// */
	// private boolean LongEquals(Long o1, Long o2) {
	// return o1 == o2 || o1 != null && o2 != null && o1.longValue() ==
	// (o2.longValue());
	// }

	public boolean validateCleanJerk1Declaration(String cleanJerk1Declaration) throws RuleViolationException {
		// not always true. Can violate moving down rules
		validateDeclaration(3, "0", cleanJerk1Declaration, this.cleanJerk1Change1,
				this.cleanJerk1Change1, this.cleanJerk2ActualLift);
		return true;
	}

	public boolean validateCleanJerk2ActualLift(String cleanJerk2ActualLift) throws RuleViolationException {
		validateActualLift(4, getCleanJerk2AutomaticProgression(), this.cleanJerk2Declaration, this.cleanJerk2Change1,
				this.cleanJerk2Change2, cleanJerk2ActualLift);
		return true;
	}

	public boolean validateCleanJerk2Change1(String cleanJerk2Change1) throws RuleViolationException {
		validateChange1(4, getCleanJerk2AutomaticProgression(), this.cleanJerk2Declaration, cleanJerk2Change1,
				this.cleanJerk2Change2, this.cleanJerk2ActualLift, false);
		return true;
	}

	public boolean validateCleanJerk2Change2(String cleanJerk2Change2) throws RuleViolationException {
		validateChange2(4, getCleanJerk2AutomaticProgression(), this.cleanJerk2Declaration, this.cleanJerk2Change1,
				cleanJerk2Change2, this.cleanJerk2ActualLift, false);
		return true;
	}

	public boolean validateCleanJerk2Declaration(String cleanJerk2Declaration) throws RuleViolationException {
		validateDeclaration(4, getCleanJerk2AutomaticProgression(), cleanJerk2Declaration, this.cleanJerk2Change1,
				this.cleanJerk2Change2, this.cleanJerk2ActualLift);
		return true;
	}

	public boolean validateCleanJerk3ActualLift(String cleanJerk3ActualLift) throws RuleViolationException {
		validateActualLift(5, getCleanJerk3AutomaticProgression(), this.cleanJerk3Declaration, this.cleanJerk3Change1,
				this.cleanJerk3Change2, cleanJerk3ActualLift);
		// throws exception if invalid
		return true;
	}

	public boolean validateCleanJerk3Change1(String cleanJerk3Change1) throws RuleViolationException {
		validateChange1(5, getCleanJerk3AutomaticProgression(), this.cleanJerk3Declaration, cleanJerk3Change1,
				this.cleanJerk3Change2, this.cleanJerk3ActualLift, false);
		return true;
	}

	public boolean validateCleanJerk3Change2(String cleanJerk3Change2) throws RuleViolationException {
		validateChange2(5, getCleanJerk3AutomaticProgression(), this.cleanJerk3Declaration, this.cleanJerk3Change1,
				cleanJerk3Change2, this.cleanJerk3ActualLift, false);
		return true;
	}

	public boolean validateCleanJerk3Declaration(String cleanJerk3Declaration) throws RuleViolationException {
		validateDeclaration(5, getCleanJerk3AutomaticProgression(), cleanJerk3Declaration, this.cleanJerk3Change1,
				this.cleanJerk3Change2, this.cleanJerk3ActualLift);
		return true;
	}

	public boolean validateSnatch1ActualLift(String snatch1ActualLift) throws RuleViolationException {
		validateActualLift(0, getSnatch1AutomaticProgression(), this.snatch1Declaration, this.snatch1Change1,
				this.snatch1Change2,
				snatch1ActualLift);
		return true;
	}

	public boolean validateSnatch1Change1(String snatch1Change1) throws RuleViolationException {
		validateChange1(0, getSnatch1AutomaticProgression(), this.snatch1Declaration, snatch1Change1,
				this.snatch1Change2,
				this.snatch1ActualLift, true);
		return true;
	}

	public boolean validateSnatch1Change2(String snatch1Change2) throws RuleViolationException {
		validateChange2(0, getSnatch1AutomaticProgression(), this.snatch1Declaration, this.snatch1Change1,
				snatch1Change2,
				this.snatch1ActualLift, true);
		return true;
	}

	public boolean validateSnatch1Declaration(String snatch1Declaration) throws RuleViolationException {
		// can violate movingdown rules if changed inadequately by marshal.
		validateDeclaration(0, "0", snatch1Declaration, this.snatch1Change1, this.snatch1Change2,
				this.snatch1ActualLift);
		return true;
	}

	public boolean validateSnatch2ActualLift(String snatch2ActualLift) throws RuleViolationException {
		validateActualLift(1, getSnatch2AutomaticProgression(), this.snatch2Declaration, this.snatch2Change1,
				this.snatch2Change2,
				snatch2ActualLift);
		return true;
	}

	public boolean validateSnatch2Change1(String snatch2Change1) throws RuleViolationException {
		Level prevLevel = getLogger().getLevel();
		try {
			validateChange1(1, getSnatch2AutomaticProgression(), this.snatch2Declaration, snatch2Change1,
					this.snatch2Change2,
					this.snatch2ActualLift, true);
		} finally {
			getLogger().setLevel(prevLevel);
		}
		return true;
	}

	public boolean validateSnatch2Change2(String snatch2Change2) throws RuleViolationException {
		validateChange2(1, getSnatch2AutomaticProgression(), this.snatch2Declaration, this.snatch2Change1,
				snatch2Change2,
				this.snatch2ActualLift, true);
		return true;
	}

	public boolean validateSnatch2Declaration(String snatch2Declaration) throws RuleViolationException {
		validateDeclaration(1, getSnatch2AutomaticProgression(), snatch2Declaration, this.snatch2Change1,
				this.snatch2Change2,
				this.snatch2ActualLift);
		return true;
	}

	public boolean validateSnatch3ActualLift(String snatch3ActualLift) throws RuleViolationException {
		validateActualLift(2, getSnatch3AutomaticProgression(), this.snatch3Declaration, this.snatch3Change1,
				this.snatch3Change2,
				snatch3ActualLift);
		return true;
	}

	public boolean validateSnatch3Change1(String snatch3Change1) throws RuleViolationException {
		validateChange1(2, getSnatch3AutomaticProgression(), this.snatch3Declaration, snatch3Change1,
				this.snatch3Change2,
				this.snatch3ActualLift, true);
		return true;
	}

	public boolean validateSnatch3Change2(String snatch3Change2) throws RuleViolationException {
		validateChange2(2, getSnatch3AutomaticProgression(), this.snatch3Declaration, this.snatch3Change1,
				snatch3Change2,
				this.snatch3ActualLift, true);
		return true;
	}

	public boolean validateSnatch3Declaration(String snatch3Declaration) throws RuleViolationException {
		validateDeclaration(2, getSnatch3AutomaticProgression(), snatch3Declaration, this.snatch3Change1,
				this.snatch3Change2,
				this.snatch3ActualLift);
		return true;
	}

	public boolean validateStartingTotalsRule() throws RuleViolationException {
		try {
			if (!isValidation()) {
				return true;
			}
			boolean b = validateStartingTotalsRule(
					this.snatch1Declaration,
					this.snatch1Change1,
					this.snatch1Change2,
					this.cleanJerk1Declaration,
					this.cleanJerk1Change1,
					this.cleanJerk1Change2);
			return b;
		} catch (RuleViolationException e) {
			throw e;
		}
	}

	/**
	 * @param snatchDeclaration
	 * @param cleanJerkDeclaration
	 * @param entryTotal
	 * @return true if ok, exception if not
	 * @throws RuleViolationException if rule violated, exception contains details.
	 */
	public boolean validateStartingTotalsRule(Integer snatch1Request, Integer cleanJerk1Request,
			int qualTotal) throws RuleViolationException.StartingWeightDeclarationViolation {
		boolean enforce20kg = Competition.getCurrent().isEffectiveEnforce20kgRule();
		// logger.debug("validateStartingTotalsRule {} {} {} {}",
		// LoggerUtils.whereFrom(),
		// System.identityHashCode(this), isValidation(),
		// this.isStartingTotalViolation());
		if (!enforce20kg || !isValidation()) {
			// don't complain again if exception already raised.
			return true;
		}
		int missing = startingTotalDelta(snatch1Request, cleanJerk1Request, qualTotal);
		if (missing > 0) {
			this.setStartingTotalViolation(true);
			// logger.debug("FAIL missing {}", missing);
			throw new RuleViolationException.StartingWeightDeclarationViolation(this, missing);
		} else {
			this.setStartingTotalViolation(false);
			// logger.debug("OK margin={}", -(missing));
			return true;
		}
	}

	/**
	 * @param entryTotal
	 * @return true if ok, exception if not
	 * @throws RuleViolationException if rule violated, exception contains details.
	 */
	public boolean validateStartingTotalsRule(String snatch1Declaration, String snatch1Change1, String snatch1Change2,
			String cleanJerk1Declaration, String cleanJerk1Change1, String cleanJerk1Change2) {
		boolean enforce20kg = Competition.getCurrent().isEffectiveEnforce20kgRule();
		int entryTotal = getEntryTotal();
		if (!isValidation() || !enforce20kg || (entryTotal == 0)) {
			return true;
		}
		// getLogger().debug("enforcing 20kg rule {} {} {}", LoggerUtils.whereFrom(),
		// enforce20kg, entryTotal);
		int sn1Decl = zeroIfInvalid(snatch1Declaration);
		int cj1Decl = zeroIfInvalid(cleanJerk1Declaration);
		getLogger().trace("prior to checking {} {}", sn1Decl, cj1Decl);
		if (sn1Decl == 0 && cj1Decl == 0) {
			return true; // do not complain on registration form or empty weigh-in form.
		}

		Integer snatch1Request = last(sn1Decl, zeroIfInvalid(snatch1Change1), zeroIfInvalid(snatch1Change2));

		Integer cleanJerk1Request = last(cj1Decl, zeroIfInvalid(cleanJerk1Change1), zeroIfInvalid(cleanJerk1Change2));
		return validateStartingTotalsRule(snatch1Request, cleanJerk1Request, entryTotal);
	}

	/**
	 * Withdraw.
	 */
	public void withdraw() {
		if (this.snatch1ActualLift != null && this.snatch1ActualLift.trim().isEmpty()) {
			setSnatch1ActualLift("0");
			setSnatch1LiftTime(null);
		}
		if (this.snatch2ActualLift != null && this.snatch2ActualLift.trim().isEmpty()) {
			setSnatch2ActualLift("0");
			setSnatch2LiftTime(null);
		}
		if (this.snatch3ActualLift != null && this.snatch3ActualLift.trim().isEmpty()) {
			setSnatch3ActualLift("0");
			setSnatch3LiftTime(null);
		}
		if (this.cleanJerk1ActualLift != null && this.cleanJerk1ActualLift.trim().isEmpty()) {
			setCleanJerk1ActualLift("0");
			setCleanJerk1LiftTime(null);
		}
		if (this.cleanJerk2ActualLift != null && this.cleanJerk2ActualLift.trim().isEmpty()) {
			setCleanJerk2ActualLift("0");
			setCleanJerk2LiftTime(null);
		}
		if (this.cleanJerk3ActualLift != null && this.cleanJerk3ActualLift.trim().isEmpty()) {
			setCleanJerk3ActualLift("0");
			setCleanJerk3LiftTime(null);
		}
	}

	/**
	 * Withdraw from the snatch: the snatches not taken are recorded as 0. Missing (null) results count as not taken.
	 */
	public void withdrawFromSnatch() {
		if (isEmpty(this.snatch1ActualLift)) {
			setSnatch1ActualLift("0");
			setSnatch1LiftTime(null);
		}
		if (isEmpty(this.snatch2ActualLift)) {
			setSnatch2ActualLift("0");
			setSnatch2LiftTime(null);
		}
		if (isEmpty(this.snatch3ActualLift)) {
			setSnatch3ActualLift("0");
			setSnatch3LiftTime(null);
		}
	}

	/**
	 * Withdraw from the clean and jerk: the attempts not taken are recorded as 0. Missing (null) results count as not
	 * taken.
	 */
	public void withdrawFromCleanJerk() {
		if (isEmpty(this.cleanJerk1ActualLift)) {
			setCleanJerk1ActualLift("0");
			setCleanJerk1LiftTime(null);
		}
		if (isEmpty(this.cleanJerk2ActualLift)) {
			setCleanJerk2ActualLift("0");
			setCleanJerk2LiftTime(null);
		}
		if (isEmpty(this.cleanJerk3ActualLift)) {
			setCleanJerk3ActualLift("0");
			setCleanJerk3LiftTime(null);
		}
	}

	/**
	 * @return true when no snatch was taken and the first snatch was explicitly requested below 2 kg (0 or 1): the
	 *         athlete is not snatching. A blank request is not a withdrawal.
	 */
	public boolean declaresSnatchWithdrawal() {
		return getSnatchAttemptsDone() == 0
		        && !(isEmpty(this.snatch1Declaration) && isEmpty(this.snatch1Change1) && isEmpty(this.snatch1Change2))
		        && getRequestedWeightForAttempt(1) < 2;
	}

	/**
	 * @return true when no clean and jerk was taken and the first one was explicitly requested below 2 kg (0 or 1):
	 *         the athlete is not doing the clean and jerk. A blank request is not a withdrawal.
	 */
	public boolean declaresCleanJerkWithdrawal() {
		return getCleanJerkAttemptsDone() == 0
		        && !(isEmpty(this.cleanJerk1Declaration) && isEmpty(this.cleanJerk1Change1)
		                && isEmpty(this.cleanJerk1Change2))
		        && getRequestedWeightForAttempt(4) < 2;
	}

	/**
	 * As integer.
	 *
	 * @param stringValue the string value
	 * @return the integer
	 */
	protected Integer asInteger(String stringValue) {
		if (stringValue == null || stringValue.isBlank()) {
			return null;
		}
		try {
			return Integer.parseInt(stringValue);
		} catch (NumberFormatException nfe) {
			return null;
		}
	}

	private Category bestMatch(List<Category> allEligible2) {
		return allEligible2 != null ? (allEligible2.size() > 0 ? allEligible2.get(0) : null) : null;
	}

	private void checkAttemptVsLiftOrderReference(int curLift, int newVal, LiftOrderInfo reference) {
		long start = System.currentTimeMillis();
		Integer requestedWeight = newVal;
		int referenceWeight = reference.getWeight();
		int referenceAttemptNo_1 = reference.getAttemptNo();// this is the lift that was attempted by previous lifter

		int currentLiftNo_1 = getAttemptsDone() + 1;
		int checkedLift_1 = curLift + 1;
		if (checkedLift_1 < currentLiftNo_1) {
			// we are checking an earlier attempt of the athlete (e.g. when loading the
			// athlete card)
			this.logger.debug("ignoring lift {} {}", checkedLift_1, currentLiftNo_1);
			return;
		} else {
			this.logger.debug("checking lift {} {}", checkedLift_1, currentLiftNo_1);
		}

		this.logger.debug("referenceAttempt {} reference weight {} curLift {} currentLiftNo {}", referenceAttemptNo_1,
				referenceWeight, curLift, currentLiftNo_1);
		// Careful: do not mix one-based numbers with zero-based numbers.
		if (referenceAttemptNo_1 <= 3 && currentLiftNo_1 == 4) {
			getLogger().info("{}start of CJ {}", getFopLoggingName(), curLift);
			// first attempt for C&J, no check
			return;
		}

		if (requestedWeight > referenceWeight) {
			getLogger().trace("{}{} attempt {}: requested {} > previous {}", getFopLoggingName(), this,
					currentLiftNo_1,
					requestedWeight,
					referenceWeight);
			// lifting order is respected
			return;
		}

		if (requestedWeight < referenceWeight) {
			getLogger().trace("{}requestedWeight {} < referenceWeight {}", getFopLoggingName(),
					requestedWeight,
					referenceWeight);
			// someone has already lifted heavier previously
			if (requestedWeight > 0) {
				throw new RuleViolationException.WeightBelowAlreadyLifted(this, requestedWeight,
						reference.getAthlete(), referenceWeight, referenceAttemptNo_1);
			}
		} else {
			checkSameWeightAsReference(reference, requestedWeight, referenceWeight, referenceAttemptNo_1,
					currentLiftNo_1);
		}
		this.timingLogger.info("    checkAttemptVsLiftOrderReference {}", System.currentTimeMillis() - start);
	}

	private boolean checkBlank(String s) {
		return s == null || s.isBlank();
	}

	/**
	 * Check that the change does not allow lifter to lift out of order
	 *
	 * Changing requested weight and moving back
	 *
	 * @param curLift
	 * @param newVal
	 */
	/**
	 * Clearing a lift result puts the requested weight for that attempt back in the lifting order. Check it against
	 * the reconstructed lifting order: another athlete may already have lifted more.
	 *
	 * @param curLift  0-based attempt number (0..5)
	 * @param newValue the new value of the actual lift field
	 * @return true if the change is allowed
	 * @throws RuleViolationException if the requested weight is now out of order
	 */
	public boolean validateClearedLift(int curLift, String newValue) throws RuleViolationException {
		String previous = getActualLiftField(curLift);
		if (newValue != null && !newValue.isBlank()) {
			return true;
		}
		if (previous == null || previous.isBlank() || getFop() == null) {
			return true;
		}
		if (curLift != getAttemptsDone() - 1) {
			// only the latest lift result goes back to the lifting order
			return true;
		}
		int requested = getRequestedWeightForAttempt(curLift + 1);
		if (requested <= 0) {
			return true;
		}
		setActualLiftField(curLift, "");
		try {
			boolean genderOrder = isGenderOrderSession();
			LiftOrderReconstruction pastOrder = new LiftOrderReconstruction(getFop(),
					genderOrder ? this.getGender() : null);
			boolean snatch = curLift < 3;
			LiftOrderInfo reference = pastOrder.getPastOrder().descendingSet().stream()
					.filter(i -> !isSameAthleteAs(i.getAthlete()))
					.filter(i -> (i.getAttemptNo() <= 3) == snatch)
					.findFirst().orElse(null);
			if (reference == null) {
				return true;
			}
			int referenceWeight = reference.getWeight();
			if (requested < referenceWeight) {
				throw new RuleViolationException.WeightBelowAlreadyLifted(this, requested,
						reference.getAthlete(), referenceWeight, reference.getAttemptNo());
			} else if (requested == referenceWeight) {
				checkSameWeightAsReference(reference, requested, referenceWeight, reference.getAttemptNo(),
						curLift + 1);
			}
		} finally {
			setActualLiftField(curLift, previous);
		}
		return true;
	}

	private String getActualLiftField(int curLift) {
		return switch (curLift) {
			case 0 -> this.snatch1ActualLift;
			case 1 -> this.snatch2ActualLift;
			case 2 -> this.snatch3ActualLift;
			case 3 -> this.cleanJerk1ActualLift;
			case 4 -> this.cleanJerk2ActualLift;
			case 5 -> this.cleanJerk3ActualLift;
			default -> null;
		};
	}

	private void setActualLiftField(int curLift, String value) {
		switch (curLift) {
			case 0 -> this.snatch1ActualLift = value;
			case 1 -> this.snatch2ActualLift = value;
			case 2 -> this.snatch3ActualLift = value;
			case 3 -> this.cleanJerk1ActualLift = value;
			case 4 -> this.cleanJerk2ActualLift = value;
			case 5 -> this.cleanJerk3ActualLift = value;
			default -> {
			}
		}
	}

	private void checkChangeVsLiftOrder(int curLift, int newVal) {
		long start = System.currentTimeMillis();
		Level prevLoggerLevel = getLogger().getLevel();
		try {
			// getLogger().setLevel(Level.DEBUG);
			doCheckChangeVsLiftOrder(curLift, newVal);
		} finally {
			getLogger().setLevel(prevLoggerLevel);
		}
		this.timingLogger.info("    checkChangeVsLiftOrder {}ms {} {}", System.currentTimeMillis() - start, curLift,
				LoggerUtils.whereFrom());
	}

	private void checkChangeVsTimer(int curLift, String declaration, String change1, String change2) {
		if (isGenderOrderSession()) {
			return;
		}
		Integer attemptsDone = this.getAttemptsDone(); // 0..5
		if (curLift != attemptsDone) {
			return;
		}
		if (getFop() == null) {
			// no platform context (e.g. card opened from registration list); no clock to check against
			return;
		}

		// logger.debug(" checkChangeVsTimer {} {}", curLift, LoggerUtils.whereFrom());

		Object wi = OwlcmsSession.getAttribute("weighIn");
		String fopLoggingName = getFopLoggingName();
		if (wi == this) {
			// current athlete being weighed in
			getLogger().debug("{}weighin {}", fopLoggingName, wi);
			return;
		} else {
			getLogger().debug("{}lifting", fopLoggingName);
		}

		Athlete owner = getFop().getClockOwner();
		int initialTime = getFop().getClockOwnerInitialTimeAllowed();
		int clock = getFop().getAthleteTimer().liveTimeRemaining();
		if (!this.isSameAthleteAs(owner)) {
			// clock is not running for us
			this.logger.debug("NOT owning clock");
			doCheckChangeNotOwningTimer(declaration, change1, change2, getFop(), clock, initialTime);
		} else {
			this.logger.debug("OWNING clock");
			doCheckChangeOwningTimer(declaration, change1, change2, getFop(), clock, initialTime);
		}

	}

	private void checkDeclarationWasMade(int curLift, String declaration) {
		long start = System.currentTimeMillis();
		if (curLift != this.getAttemptsDone() || getFop() == null) {
			return;
		}
		int clock = getFop().getAthleteTimer().liveTimeRemaining();
		if (declaration == null || declaration.isBlank()) {
			// there was no declaration made in time
			this.logger./**/warn("{}{} change without declaration (not owning clock)",
					getFopLoggingName(),
					this.getShortName());
			throw new RuleViolationException.MustDeclareFirst(this, clock);
		}
		this.timingLogger.info("    checkDeclarationWasMade {}ms {} {}", System.currentTimeMillis() - start, curLift,
				LoggerUtils.whereFrom());
	}

	private void checkSameProgression(LiftOrderInfo reference, Integer requestedWeight, int currentProgression,
			int referenceProgression) {
		long start = System.currentTimeMillis();
		String fopLoggingName = getFopLoggingName();
		getLogger().trace("{}currentProgression {} == referenceProgression {}", fopLoggingName, currentProgression,
				referenceProgression);
		if (this.getStartNumber() > 0) {
			// same weight, same attempt, allowed if start number is greater than previous
			// lifter
			if (reference.getStartNumber() > this.getStartNumber()) {
				getLogger().trace("{}lastLift.getStartNumber() {} > this.getStartNumber() {}",
						fopLoggingName, reference.getStartNumber(), this.getStartNumber());
				throw new RuleViolationException.StartNumberTooHigh(this, requestedWeight,
						reference.getAthlete(), this);
			} else {
				getLogger().trace("{}lastLift.getStartNumber() {} <= this.getStartNumber() {}",
						fopLoggingName, reference.getStartNumber(), this.getStartNumber());
			}
		} else {
			// no start number was attributed, try with lot number
			if (reference.getLotNumber() > this.getLotNumber()) {
				getLogger().trace("{}lastLift.getLotNumber() {} > this.getLotNumber() {}",
						fopLoggingName, reference.getLotNumber(), this.getLotNumber());
				throw new RuleViolationException.LotNumberTooHigh(this, requestedWeight,
						reference.getLotNumber(), this.getLotNumber());
			} else {
				getLogger().trace("{}lastLift.getLotNumber() {} <= this.getLotNumber() {}",
						fopLoggingName, reference.getLotNumber(), this.getLotNumber());
			}
		}
		this.timingLogger.info("    checkSameProgression {}ms {}", System.currentTimeMillis() - start,
				LoggerUtils.whereFrom());
	}

	private void checkSameWeightAsReference(LiftOrderInfo reference, Integer requestedWeight, int referenceWeight,
			int referenceAttemptNo, int currentLiftNo) {
		long start = System.currentTimeMillis();
		String fopLoggingName = getFopLoggingName();
		getLogger().trace("{}requestedWeight {} == referenceWeight {}",
				fopLoggingName, requestedWeight, referenceWeight);
		// asking for same weight as previous lifter, cannot be a lower attempt number
		// Example we are asking for weight X on (say) first attempt, but someone else
		// already
		// lifted that weight on second attempt. Too late, we are out of order.
		if (currentLiftNo < referenceAttemptNo) {
			getLogger().trace("{}currentLiftNo {} < prevAttemptNo {}",
					fopLoggingName, currentLiftNo, referenceAttemptNo);
			throw new RuleViolationException.AttemptNumberTooLow(this, requestedWeight,
					reference.getAthlete(), referenceWeight, 1 + (referenceAttemptNo - 1) % 3);
		} else if (currentLiftNo == referenceAttemptNo) {
			getLogger().trace("{}currentLiftNo {} == referenceAttemptNo {}",
					fopLoggingName, currentLiftNo, referenceAttemptNo);
			int currentProgression = this.getProgression(requestedWeight);

			// BEWARE: referenceProgression is for current reference athlete and their prior
			// attempt.
			int referenceProgression = reference.getProgression();

			if (currentProgression == referenceProgression) {
				if (FeatureSwitch.PLAYWRIGHT.isEffective()) {
					getLogger()./* playwright */warn("{}progression({}) {} == referenceProgression({}) {}",
							fopLoggingName, this.getLastName(), currentProgression,
							reference.getAthlete().getLastName(),
							referenceProgression);
				}
				// look back to previous attempt if any to determine who actually lifted first.
				currentProgression = this.getCumulativeProgression(requestedWeight);
				referenceProgression = reference.getCumulativeProgression();
			}

			// check again.
			if (currentProgression == referenceProgression) {
				if (FeatureSwitch.PLAYWRIGHT.isEffective()) {
					getLogger()./* playwright */warn(
							"{}cumulativeProgression({}) {} == referenceCumulativeProgression({}) {}",
							fopLoggingName, this.getLastName(), currentProgression,
							reference.getAthlete().getLastName(),
							referenceProgression);
				}
				checkSameProgression(reference, requestedWeight, currentProgression, referenceProgression);
			} else

			if (currentProgression > referenceProgression) {
				if (FeatureSwitch.PLAYWRIGHT.isEffective()) {
					getLogger()./* playwright */warn("{}currentProgression({}) {} > referenceProgression({}) {}",
							fopLoggingName, this.getLastName(), currentProgression,
							reference.getAthlete().getLastName(),
							referenceProgression);
				}
				// larger progression means a smaller previous attempt, hence lifted earlier
				// than the last lift.
				// so we should already have lifted.
				getLogger().trace("{}{} lifted previous attempt earlier than {}, should already have done attempt",
						fopLoggingName, reference.getAthlete().getShortName(), this.getShortName());
				throw new RuleViolationException.LiftedEarlier(this, requestedWeight, reference.getAthlete(),
						this);
			} else {
				getLogger().trace("{}currentProgression {} < referenceProgression {}", fopLoggingName,
						currentProgression, referenceProgression);
			}
		} else {
			// ok because does not change lift order.
			getLogger().trace("{}currentLiftNo {} > referenceAttemptNo {}",
					fopLoggingName, currentLiftNo, referenceAttemptNo);
		}
		this.timingLogger.info("    checkSameWeightAsReference {}ms", System.currentTimeMillis() - start);
	}

	/**
	 * @param prevVal
	 * @return
	 */
	private String doAutomaticProgression(final int prevVal) {
		if (prevVal > 0) {
			return Integer.toString(prevVal + 1);
		} else {
			return Integer.toString(Math.abs(prevVal));
		}
	}

	private void doCheckChangeNotOwningTimer(String declaration, String change1, String change2, FieldOfPlay fop,
			int clock, int initialTime) {
		if ((declaration != null && !declaration.isBlank()) && (change1 == null || change1.isBlank())
				&& (change2 == null || change2.isBlank())) {
			this.logger.trace("{}{} declaration accepted (not owning clock)", getFopLoggingName(),
					this.getShortName());
		} else {
			this.logger.trace("{}{} change accepted (not owning clock)", getFopLoggingName(),
					this.getShortName());
		}
	}

	private void doCheckChangeOwningTimer(String declaration, String change1, String change2, FieldOfPlay fop,
			int clock, int initialTime) {
		// logger.debug("{}doCheckChangeOwningTimer ===== initialTime={} clock={} {} {}
		// {}\n{}",
		// FieldOfPlay.getLoggingName(fop), initialTime, clock, declaration, change1,
		// change2,
		// LoggerUtils.stackTrace());
		if ((change1 == null || change1.isBlank()) && (change2 == null || change2.isBlank())) {
			// validate declaration
			if (clock < initialTime - Competition.athleteTimerFinalWarning) {
				this.logger./**/warn("{}{} late declaration denied ({})", getFopLoggingName(),
						this.getShortName(),
						clock / 1000.0);
				throw new RuleViolationException.LateDeclaration(this, clock);
			}
			this.logger.debug("{}{}valid declaration", getFopLoggingName(), this.getShortName(),
					clock / 1000.0);
		} else {
			if (clock < Competition.athleteTimerFinalWarning) {
				this.logger./**/warn("{}{} late change denied after final warning ({})",
						getFopLoggingName(),
						this.getShortName(), clock / 1000.0);
				throw new RuleViolationException.MustChangeBeforeFinalWarning(this, clock);
			}
			this.logger.debug("{}change before final warning", getFopLoggingName(), clock);
		}
	}

	private void doCheckChangeVsLiftOrder(int curLift, int newVal) throws RuleViolationException {
		if (getFop() == null) {
			return;
		}
		int currentLiftNo = getAttemptsDone() + 1; // check
		int checkedLift = curLift + 1;
		if (checkedLift < currentLiftNo) {
			// we are checking an earlier attempt of the athlete (e.g. when loading the
			// athlete card)
			// getLogger().debug("doCheckChangeVsLiftOrder ignoring lift {} {}",
			// checkedLift, currentLiftNo);
			return;
		} else {
			// getLogger().debug("doCheckChangeVsLiftOrder checking lift {} {} from {}",
			// checkedLift, currentLiftNo,
			// LoggerUtils.whereFrom(1));
		}

		if (currentLiftNo <= 3 && checkedLift > 3) {
			// ignore CJ while doing snatch
			// getLogger().debug("doCheckChangeVsLiftOrder ignoring cj lift {} {}",
			// checkedLift, currentLiftNo);
			return;
		}

		Object wi = OwlcmsSession.getAttribute("weighIn");
		String fopLoggingName = getFopLoggingName();
		if (wi == this) {
			// athlete being weighed in
			getLogger().trace("{}weighin {}", fopLoggingName, wi);
			return;
		} else {
			getLogger().trace("{}lifting", fopLoggingName);
		}
		// with gender order, each gender is a separate lifting order: the first athlete of the
		// second gender is at the start of the session for these checks.
		boolean genderOrder = isGenderOrderSession();
		Integer weightAtLastStart = getFop().getWeightAtLastStart();
		if (getFop().getState() == FOPState.INACTIVE
				|| (genderOrder && getFop().getGenderAtLastStart() != this.getGender())) {
			weightAtLastStart = null;
		}
		if (weightAtLastStart == null || weightAtLastStart == 0 || newVal == weightAtLastStart) {
			getLogger().trace("{}weight at last start: {} request = {}", fopLoggingName, weightAtLastStart, newVal);
			// program has just been started, or first athlete in group, or moving down to
			// clock value
			// compare with what the lifting order rules say.
			LiftOrderReconstruction pastOrder = new LiftOrderReconstruction(getFop(),
					genderOrder ? this.getGender() : null);
			LiftOrderInfo reference = null;

			Athlete clockOwner = getFop().getClockOwner();
			// there are cases where there is a clock owner and the clock is not running
			if (clockOwner != null && getFop().getState() == FOPState.TIME_RUNNING
					&& (!genderOrder || clockOwner.getGender() == this.getGender())) {
				// if clock is running, reference becomes the weight requested by the clock
				// owner
				// and not the last good/bad lift.
				// e.g. 137 is on the bar as the requested weight, and clock has been started,
				// one cannot request 136
				reference = clockOwner.getRunningLiftOrderInfo();
				pastOrder.shortDump("lastLift info clock running", getLogger());
			} else {
				reference = pastOrder.getLastLift();
				pastOrder.shortDump("lastLift info no clock", getLogger());
			}

			if (reference != null) {
				checkAttemptVsLiftOrderReference(curLift, newVal, reference);
			} else {
				// no last lift, go ahead
			}
		} else if (newVal > 0 && newVal < weightAtLastStart) {
			// check that we are comparing the value for the same lift
			boolean cjClock = getFop().getLiftsDoneAtLastStart() >= 3;
			boolean cjStarted = getAttemptsDone() >= 3;
			// logger.trace("newval {} weightAtLastStart {}", newVal, weightAtLastStart);
			// logger.trace("lifts done at last start {} current lifts done {}",
			// fop.getLiftsDoneAtLastStart(),
			// getAttemptsDone());
			if (!isRoundRobinOrderSession()
					&& ((!cjClock && !cjStarted) || (cjStarted && cjClock))) {
				throw new RuleViolationException.ValueBelowStartedClock(this, newVal, weightAtLastStart);
			}
		} else {
			// ok, nothing to do.
		}
	}

	private int doGetCumulativeProgression(Integer requestedWeight, int attempt) {
		int progression = 0;
		switch (attempt) {
			case 1:
				progression = 0;
				break;
			case 2:
				progression = Math.abs(requestedWeight)
						- Math.abs(zeroIfInvalid(getSnatch1ActualLift()));
				break;
			case 3:
				progression = Math.abs(requestedWeight)
						- Math.abs(zeroIfInvalid(getSnatch2ActualLift()))
						+ Math.abs(zeroIfInvalid(getSnatch2ActualLift()))
						- Math.abs(zeroIfInvalid(getSnatch1ActualLift()));
				break;
			case 4:
				progression = 0;
				break;
			case 5:
				progression = Math.abs(requestedWeight)
						- Math.abs(zeroIfInvalid(getCleanJerk1ActualLift()));
				break;
			case 6:
				progression = Math.abs(requestedWeight)
						- Math.abs(zeroIfInvalid(getCleanJerk2ActualLift()))
						+ (Math.abs(zeroIfInvalid(getCleanJerk2ActualLift())))
						- Math.abs(zeroIfInvalid(getCleanJerk1ActualLift()));
				break;
		}
		// logger.debug("athlete {}, requestedWeight {}, attempt {},
		// cumulativeProgression {} {}",
		// this.getLastName(), requestedWeight, attempt, progression,
		// LoggerUtils.whereFrom());
		return progression;
	}

	private int doGetProgression(Integer requestedWeight, int attempt) {
		switch (attempt) {
			case 1:
				return 0;
			case 2:
				return Math.abs(requestedWeight) - Math.abs(zeroIfInvalid(getSnatch1ActualLift()));
			case 3:
				return Math.abs(requestedWeight) - Math.abs(zeroIfInvalid(getSnatch2ActualLift()));
			case 4:
				return 0;
			case 5:
				return Math.abs(requestedWeight) - Math.abs(zeroIfInvalid(getCleanJerk1ActualLift()));
			case 6:
				return Math.abs(requestedWeight) - Math.abs(zeroIfInvalid(getCleanJerk2ActualLift()));
		}
		return 0;
	}

	private String emptyIfNull(String value) {
		return (value == null ? "" : value);
	}

	@JsonIgnore
	private String getActualLiftStringOrElseNull(int liftNo) {
		String value = null;
		switch (liftNo) {
			case 1:
				value = this.getSnatch1ActualLift();
				break;
			case 2:
				value = this.getSnatch2ActualLift();
				break;
			case 3:
				value = this.getSnatch3ActualLift();
				break;
			case 4:
				value = this.getCleanJerk1ActualLift();
				break;
			case 5:
				value = this.getCleanJerk2ActualLift();
				break;
			case 6:
				value = this.getCleanJerk3ActualLift();
				break;
			default:
				value = null;
				break;
		}
		if (value == null || value.isBlank()) {
			return null;
		}
		return value;
	}

	/**
	 * Gets the 2020 Sinclair for use in SMF for Delta
	 *
	 * @return a Sinclair value even if c&j has not started
	 */
	@JsonIgnore
	private Double getMastersSinclair() {
		final Double bodyWeight1 = getBodyWeight();
		if (bodyWeight1 == null) {
			return 0.0;
		}
		Integer total1 = getTotal();
		if (total1 == null || total1 < 0.1 || (this.getGender() == null)) {
			return 0.0;
		}
		SinclairCoefficients mastersSinclair = getSinclairProperties2020();
		if (this.getGender() == Gender.M) { // $NON-NLS-1$
			return total1 * sinclairFactor(bodyWeight1, mastersSinclair.menCoefficient(),
					mastersSinclair.menMaxWeight());
		} else if (this.getGender() == Gender.F) {
			return total1 * sinclairFactor(bodyWeight1, mastersSinclair.womenCoefficient(),
					mastersSinclair.womenMaxWeight());
		} else {
			return 1.0;
		}
	}

	/**
	 * Gets the 2020 Sinclair for use in SMF for Delta
	 *
	 * @return a Sinclair value even if c&j has not started
	 */
	@JsonIgnore
	private Double getMastersSinclairForDelta() {
		final Double bodyWeight1 = getBodyWeight();
		if (bodyWeight1 == null) {
			return 0.0;
		}
		Integer total1 = getBestCleanJerk() + getBestSnatch();
		if (this.getGender() == null) {
			return 0.0;
		}
		SinclairCoefficients mastersSinclair = getSinclairProperties2020();
		if (this.getGender() == Gender.M) { // $NON-NLS-1$

			double d = total1 * sinclairFactor(bodyWeight1, mastersSinclair.menCoefficient(),
					mastersSinclair.menMaxWeight());
			return d;
		} else if (this.getGender() == Gender.F) {
			double d = total1 * sinclairFactor(bodyWeight1, mastersSinclair.womenCoefficient(),
					mastersSinclair.womenMaxWeight());
			return d;
		} else {
			return 1.0;
		}
	}

	@JsonIgnore
	private LiftOrderInfo getRunningLiftOrderInfo() {
		LiftOrderInfo loi = new LiftOrderInfo();
		loi.setAthlete(this);
		Integer nextAttemptRequestedWeight = this.getNextAttemptRequestedWeight();
		loi.setWeight(nextAttemptRequestedWeight);
		// the clock is running for our current attempt, so done+1
		int attemptsDone = this.getAttemptsDone() + 1;
		loi.setAttemptNo(attemptsDone);
		loi.setProgression(this.getProgression(nextAttemptRequestedWeight));
		loi.setCumulativeProgression(this.getCumulativeProgression(nextAttemptRequestedWeight));
		loi.setStartNumber(this.getStartNumber());
		loi.setLotNumber(this.getLotNumber());
		// getLogger().trace("{}clockOwner: {}", getFopLoggingName(),
		// loi);
		return loi;
	}

	@JsonIgnore
	private Double getSinclair(Double bodyWeight1, Integer total1) {
		var gender = getGender();
		if (total1 == null || total1 < 0.1 || (gender == null)) {
			return 0.0;
		}
		if (gender == Gender.M) { // $NON-NLS-1$
			return total1 * sinclairFactor(bodyWeight1, getSinclairProperties().menCoefficient(),
					getSinclairProperties().menMaxWeight());
		} else if (gender == Gender.F) {
			return total1 * sinclairFactor(bodyWeight1, getSinclairProperties().womenCoefficient(),
					getSinclairProperties().womenMaxWeight());
		} else {
			return (double) total1;
		}
	}

	private SinclairCoefficients getSinclairProperties() {
		int sinclairYear = Competition.getCurrent().getSinclairYear();
		if (sinclairYear == 2024) {
			return getSinclairProperties2024();
		} else if (sinclairYear == 2028) {
			return getSinclairProperties2028();
		} else {
			return getSinclairProperties2020();
		}
	}

	private static synchronized SinclairCoefficients getSinclairProperties2020() {
		if (sinclairProperties2020 == null) {
			sinclairProperties2020 = new SinclairCoefficients(2020);
		}
		return sinclairProperties2020;
	}

	private static synchronized SinclairCoefficients getSinclairProperties2024() {
		if (sinclairProperties2024 == null) {
			sinclairProperties2024 = new SinclairCoefficients(2024);
		}
		return sinclairProperties2024;
	}

	private static synchronized SinclairCoefficients getSinclairProperties2028() {
		if (sinclairProperties2028 == null) {
			sinclairProperties2028 = new SinclairCoefficients(2028);
		}
		return sinclairProperties2028;
	}

	/**
	 * 20kg rule or 80% rule for Masters
	 *
	 * @param cat
	 * @param entryTotal
	 * @return the allowed gap (inclusive) between sum of initial declarations and
	 *         entry total.
	 */
	@JsonIgnore
	private int getStartingTotalMargin(Category cat, Integer entryTotal) {
		if (isStartingTotal80PercentRule(cat)) {
			double margin = 0.2D * entryTotal;
			// we would round up the required total, so we round down the allowed margin
			double floor = Math.floor(margin);
			int asInt = (int) Math.round(floor);
			return asInt;
		}
		return 20;
	}

	/**
	 * Masters athletes use the 80% rule instead of the 20kg rule when IMWA rules
	 * are in effect. Used by the athlete card templates to label
	 * {@link #getRequiredInitialAttempts()}.
	 *
	 * The championship type is a display option, so a Masters category is
	 * recognized from its age group: Masters age groups start at 30 or more, on
	 * a multiple of 5.
	 *
	 * @return true if the starting total is 80% of the entry total
	 */
	@JsonIgnore
	public boolean isStartingTotal80PercentRule() {
		return isStartingTotal80PercentRule(this.getCategory());
	}

	@JsonIgnore
	public String getStartingTotalRuleKey() {
		return isStartingTotal80PercentRule() ? "Card.80percent" : "Card.20kg_20percent";
	}

	private static boolean isStartingTotal80PercentRule(Category cat) {
		if (cat == null) {
			return false;
		}
		AgeGroup ag = cat.getAgeGroup();
		if (ag == null || ag.getMinAge() == null) {
			return false;
		}
		int minAge = ag.getMinAge();
		return minAge >= 30 && minAge % 5 == 0
		        && Competition.getCurrent().isEffectiveImwa();
	}

	@JsonIgnore
	private boolean isSameAthleteAs(Athlete other) {
		if (other == null) {
			return false;
		}
		boolean weak = Integer.compare(this.getStartNumber(), other.getStartNumber()) == 0
				&& Integer.compare(this.getLotNumber(), other.getLotNumber()) == 0;
		boolean strong = Long.compare(this.getId(), other.getId()) == 0;
		if (weak && !strong) {
			this.logger.error("same athlete, different ids {} ", this);
		}
		return weak;

	}

	@SuppressWarnings("unused")
	private boolean isStartingTotalViolation() {
		return this.startingTotalViolation;
	}

	private Integer max(Integer... items) {
		List<Integer> itemList = Arrays.asList(items);
		final Integer max = Collections.max(itemList);
		return max;
	}

	@SuppressWarnings("unused")
	private Integer max(String... items) {
		List<String> itemList = Arrays.asList(items);
		List<Integer> intItemList = new ArrayList<>(itemList.size());
		for (String curString : itemList) {
			intItemList.add(zeroIfInvalid(curString));
		}
		final Integer max = Collections.max(intItemList);
		return max;
	}

	/**
	 * Prevent JPA conflict between two versions of the same object. Likely not
	 * needed anymore now that we allocate an Id to the Athlete in the constructor.
	 *
	 * @param category
	 * @param participations
	 */
	private void removeCurrentAthleteCategoryParticipation(Category category, List<Participation> participations) {
		for (Iterator<Participation> iterator = participations.iterator(); iterator.hasNext();) {
			Participation part = iterator.next();
			long athId = getId();
			long catId = category.getId();
			// defensive null checks due to broken import files (not needed otherwise)
			Athlete athlete = part.getAthlete();
			Category category2 = part.getCategory();
			if (category2 == null || athlete == null) {
				iterator.remove();
				continue;
			} else {
				Long partAthId = athlete.getId();
				Long partCatId = category2.getId();
				if (partAthId == null || partCatId == null) {
					iterator.remove();
					continue;
				}
				if (partAthId == athId && partCatId == catId) {
					// logger.trace(" removing {}", part);
					iterator.remove();
				} else {
					// logger.trace(" ok {} {}-{} {}-{}", part, athId, partAthId, catId, partCatId);
				}
			}
		}
	}

	private void rethrow(RuleViolationException e) throws RuleViolationException {
		// logger.debug("rethrowing {} at {}", e, LoggerUtils.whereFrom());
		throw e;
	}

	private boolean sameCategory(Category category1, Category category2) {
		boolean categoryEqual = category2 != null && category2.getCode().contentEquals(category1.getCode());
		return categoryEqual;
	}

	private void setEligibles(Athlete a, List<Category> categories) {
		TreeSet<Category> eligibles = new TreeSet<>(
				(x, y) -> ObjectUtils.compare(x.getAgeGroup(), y.getAgeGroup()));
		eligibles.addAll(categories);
		a.setEligibleCategories(eligibles);
	}

	/**
	 * Set all date fields consistently.
	 *
	 * @param newBirthDateAsDate
	 */

	private void setFullBirthDateFromYear(Integer yearOfBirth) {
		if (yearOfBirth != null) {
			this.setIsoBirthDate(String.format(Locale.ROOT, "%04d", yearOfBirth));
			// logger.trace("{} {}",yearOfBirth,getFullBirthDate());
		} else {
			this.setIsoBirthDate(null);
		}
	}

	/**
	 * Compute the Sinclair formula given its parameters.
	 *
	 * @param coefficient
	 * @param maxWeight
	 */
	@JsonIgnore
	public static Double sinclairFactor(Double bodyWeight1, Double coefficient, Double maxWeight) {
		if (bodyWeight1 == null) {
			return 0.0;
		}
		if (bodyWeight1 >= maxWeight) {
			return 1.0;
		} else {
			return Math.pow(10.0, coefficient * (Math.pow(Math.log10(bodyWeight1 / maxWeight), 2)));
		}
	}

	private int startingTotalDelta(Integer snatch1Request, Integer cleanJerk1Request, int qualTotal) {
		boolean enforce20kg = Competition.getCurrent().isEffectiveEnforce20kgRule();
		if (!enforce20kg) {
			return 0;
		}
		return startingTotalDelta(snatch1Request, cleanJerk1Request, qualTotal,
		        getStartingTotalMargin(this.getCategory(), qualTotal));
	}

	private int startingTotalDelta(Integer snatch1Request, Integer cleanJerk1Request, int qualTotal,
			int allowedMargin) {
		int curStartingTotal = 0;
		curStartingTotal = snatch1Request + cleanJerk1Request;
		int delta = qualTotal - curStartingTotal;

		if (snatch1Request == 0 && cleanJerk1Request == 0) {
			// not checking starting total - no declarations
			return 0;
		}
		int missing = delta - allowedMargin;
		return missing;
	}

	/**
	 * @param curLift
	 * @param actualLift
	 */
	private void validateChange1(int curLift, String automaticProgression, String declaration, String change1,
			String change2, String actualLift, boolean isSnatch) throws RuleViolationException {
		if ((actualLift != null && !actualLift.isBlank()) || (curLift > 3 && getAttemptsDone() <= 2)) {
			// ignore cj value when still in snatch
			return;
		}
		long start = System.currentTimeMillis();
		if (change1 == null || change1.trim().length() == 0) {
			return; // allow reset of field.
		}
		int newVal = zeroIfInvalid(change1);
		int prevVal = zeroIfInvalid(automaticProgression);
		if (newVal < prevVal) {
			throw new RuleViolationException.LastChangeTooLow(this, curLift, newVal, prevVal);
		}
		try {
			// logger.debug("validateChange1 {} {}
			// {}",isCheckTiming(),checkBlank(change2),checkBlank(actualLift));
			if (isCheckTiming() && checkBlank(change2) && checkBlank(actualLift)) {
				checkChangeVsTimer(curLift, declaration, change1, change2);
				checkDeclarationWasMade(curLift, declaration);
				checkChangeVsLiftOrder(curLift, newVal);
			}
		} catch (RuleViolationException e) {
			rethrow(e);
		}
		// catch (Exception e) {
		// throw new RuntimeException(e);
		// }
		this.timingLogger.info("validateChange1 {}ms {} {}", System.currentTimeMillis() - start, curLift,
				LoggerUtils.whereFrom());
	}

	/**
	 * @param curLift
	 * @param actualLift
	 */
	private void validateChange2(int curLift, String automaticProgression, String declaration, String change1,
			String change2, String actualLift, boolean isSnatch) throws RuleViolationException {
		if (actualLift != null && !actualLift.isBlank()) {
			return;
		}
		long start = System.currentTimeMillis();
		if (change2 == null || change2.trim().length() == 0) {
			return; // allow reset of field.
		}
		int newVal = zeroIfInvalid(change2);
		int prevVal = zeroIfInvalid(automaticProgression);
		if (newVal < prevVal) {
			throw new RuleViolationException.LastChangeTooLow(this, curLift, newVal, prevVal);
		}
		try {
			// logger.debug("validateChange2 {} {}
			// {}",isCheckTiming(),checkBlank(actualLift));
			if (isCheckTiming() && checkBlank(actualLift)) {
				checkChangeVsTimer(curLift, declaration, change1, change2);
				checkDeclarationWasMade(curLift, declaration);
				checkChangeVsLiftOrder(curLift, newVal);
			}
		} catch (RuleViolationException e) {
			rethrow(e);
		} catch (Exception e) {
			this.logger.error("{}", LoggerUtils.exceptionMessage(e));
			throw new RuntimeException(e);
		}
		this.timingLogger.info("validateChange2 {}ms {} {}", System.currentTimeMillis() - start, curLift,
				LoggerUtils.whereFrom());
	}

	/**
	 * @param curLift
	 * @param actualLift
	 */
	private void validateDeclaration(int curLift, String automaticProgression, String declaration, String change1,
			String change2, String actualLift) throws RuleViolationException {
		if (declaration == null || declaration.isBlank() || (actualLift != null && !actualLift.isBlank())) {
			return;
		}
		long start = System.currentTimeMillis();
		// getLogger().debug("{}{} validateDeclaration {} {} {} from {}",
		// getFopLoggingName(), this,
		// declaration, change1, change2, LoggerUtils.stackTrace());
		int newVal = zeroIfInvalid(declaration);
		int iAutomaticProgression = zeroIfInvalid(automaticProgression);
		// allow null declaration for reloading old results.
		if (iAutomaticProgression > 0 && newVal > 0 && newVal < iAutomaticProgression) {
			throw new RuleViolationException.DeclarationValueTooSmall(this, curLift, newVal, iAutomaticProgression);
		}
		try {
			// logger.debug("validateDeclaration {} {}
			// {}",isCheckTiming(),checkBlank(change1),checkBlank(actualLift));
			if (isCheckTiming() && (checkBlank(change1) && checkBlank(actualLift))) {
				checkChangeVsTimer(curLift, declaration, change1, change2);
				checkChangeVsLiftOrder(curLift, newVal);
			}
		} catch (RuleViolationException e) {
			rethrow(e);
		} catch (Exception e) {
			throw new RuntimeException(e);
		}
		this.timingLogger.info("validateDeclaration {}ms {} {}", System.currentTimeMillis() - start, curLift,
				LoggerUtils.whereFrom());
	}

	@JsonIgnore
	public Double getQYouth() {
		return this.getAgeAdjustedTotal();
	}

	@JsonIgnore
	@Deprecated
	public Double getAgeAdjustedTotal() {
		if (!isDone()) {
			return getAgeAdjustedTotalForDelta();
		}
		return getTotal() > 0 ? getAgeAdjustedTotalForDelta() : 0.0D;
	}

	@JsonIgnore
	public Double getQYouthForDelta() {
		return getAgeAdjustedTotalForDelta();
	}

	@JsonIgnore
	@Deprecated
	public Double getAgeAdjustedTotalForDelta() {
		Integer total = getBestCleanJerk() + getBestSnatch();
		var val = (double) AgeFactors.getAgeAdjustedTotal(this, total);
		return val;
	}

	@JsonIgnore
	public Double getQMasters() {
		return getQAge();
	}

	@JsonIgnore
	@Deprecated
	public Double getQAge() {
		double d = getQPoints() * getQMastersFactor();
		return d;
	}

	@JsonIgnore
	public Double getQMastersForDelta() {
		return getQAgeForDelta();
	}

	@JsonIgnore
	@Deprecated
	public Double getQAgeForDelta() {
		double d = getQPointsForDelta() * getQMastersFactor();
		return d;
	}

	@JsonIgnore
	public Double getCategoryScore() {
		return computedCategoryScore();
	}

	@JsonIgnore
	public void setCategoryScore(Double ignored) {
		// ignored, necessary for bean introspection
	}

	@JsonIgnore
	public Double getCategoryScoreForDelta() {
		AgeGroup ageGroup = getAgeGroup();

		if (ageGroup == null) {
			return 0.0D;
		}
		Ranking scoringSystem = ageGroup.getComputedScoringSystem();
		if (scoringSystem != null) {
			return Ranking.getRankingValueForDelta(this, scoringSystem);
		} else {
			return 0.0D;
		}
	}

	@JsonIgnore
	public void setCategoryScoreForDelta(Double ignored) {
		// ignored, necessary for bean introspection
	}

	@JsonIgnore
	public Double getCategorySinclair() {
		return (!isDone() || getTotal() > 0.0) ? getCategorySinclairForDelta() : 0.0D;
	}

	@JsonIgnore
	public Double getCategoryQPoints() {
		return (!isDone() || getTotal() > 0.0) ? getCategoryQPointsForDelta() : 0.0D;
	}

	/**
	 * Compute the body weight at the maximum weight of the Athlete's category.
	 * Note: for the purpose of this computation, only "official" categories are
	 * used
	 * as the purpose is to totalRank athletes according to their competition
	 * potential.
	 *
	 * @return the category sinclair
	 */
	@JsonIgnore
	public Double getCategorySinclairForDelta() {
		// Category category = getCategory();
		Category category = IWFCategories.findIWFCategory(this);
		if (category == null) {
			logger./**/warn("getCategorySinclairForDelta: category not found {}", this);
			return 0.0;
		}
		Double categoryWeight = computeCategorySinclairBodyWeight(category);
		if (categoryWeight == null) {
			return 0.0D;
		}
		return getSinclairForDelta(categoryWeight);
	}

	/** Senior reference category limit used for category Sinclair; null when the gender has no Sinclair. */
	private Double computeCategorySinclairBodyWeight(Category category) {
		Double categoryWeight = category.getMaximumWeight();
		Gender gender = getGender();
		if (gender == Gender.M) { // $NON-NLS-1$
			if (categoryWeight < 55.0) {
				categoryWeight = 55.0;
			} else if (categoryWeight > getSinclairProperties().menMaxWeight()) {
				categoryWeight = getSinclairProperties().menMaxWeight();
			}
		} else if (gender == Gender.F) {
			if (categoryWeight < 45.0) {
				categoryWeight = 45.0;
			} else if (categoryWeight > getSinclairProperties().womenMaxWeight()) {
				categoryWeight = getSinclairProperties().womenMaxWeight();
			}
		} else {
			return null;
		}
		return categoryWeight;
	}

	/**
	 * Compute the body weight at the maximum weight of the Athlete's category.
	 * Note: for the purpose of this computation, only "official" categories are
	 * used
	 * as the purpose is to totalRank athletes according to their competition
	 * potential.
	 *
	 * @return the category sinclair
	 */
	@JsonIgnore
	public Double getCategoryQPointsForDelta() {
		Integer value = getBestCleanJerk() + getBestSnatch();
		return value * getCatQPointsFactor();
	}

	/** Q-points factor at the senior reference category limit, as used for category Q-points. */
	@JsonIgnore
	public Double getCatQPointsFactor() {
		Category category = IWFCategories.findIWFCategory(this);
		if (category == null || getGender() == Gender.I) {
			return 0.0D;
		}
		int intCatWeight = (int) Math.round(computeCategoryBodyWeight(category));
		return qPointsCoefficients.qPointsFactor(getGender(), (double) intCatWeight);
	}

	@JsonIgnore
	public Double getCategoryGAMX() {
		return (!isDone() || getTotal() > 0.0) ? getCategoryGAMXForDelta() : 0.0D;
	}

	@JsonIgnore
	public Double getCategoryGAMXForDelta() {
		Category category = IWFCategories.findIWFCategory(this);
		if (category == null) {
			return 0.0;
		}

		Double categoryWeight = computeCategoryBodyWeight(category);
		// outside of validity range
		if ((getGender() == Gender.M && categoryWeight <= 45.0D) || (getGender() == Gender.F && categoryWeight <= 40.0D)
				|| (getGender() == Gender.I)) {
			return 0.0D;
		}

		Integer value = getBestCleanJerk() + getBestSnatch();
		try {
			return GAMX2.getGamx(this, value, categoryWeight);
		} catch (IndexOutOfBoundsException e) {
			return 0.0D;
		}
	}

	@JsonIgnore
	public Double computeIwfCategoryBodyWeight() {
		Category category = IWFCategories.findIWFCategory(this);
		if (category == null) {
			return 0.0D;
		}
		return computeCategoryBodyWeight(category);
	}

	private Double computeCategoryBodyWeight(Category category) {
		Double categoryWeight = category.getMaximumWeight();
		if (getGender() == Gender.M) { // $NON-NLS-1$
			if (categoryWeight < 55.0) {
				categoryWeight = 55.0;
			} else if (categoryWeight > 900) {
				categoryWeight = 150D;
			}
		} else if (getGender() == Gender.F) {
			if (categoryWeight < 45.0) {
				categoryWeight = 45.0;
			} else if (categoryWeight > 900) {
				categoryWeight = 125D;
			}
		} else {
			return 0.0D;
		}
		return categoryWeight;
	}

	public boolean withdrawnFromCJ() {
		return getCleanJerk3ActualLift().equals("0");
	}

	public boolean withdrawnFromSnatch() {
		return getSnatch3ActualLift().equals("0");
	}

	public LinkedHashSet<Category> computeTeams() {
		LinkedHashSet<Category> collect = getParticipations().stream()
				.filter(p -> p.getTeamMember())
				.map(p -> p.getCategory())
				.collect(Collectors.toCollection(LinkedHashSet::new));
		return collect;
	}

	public LinkedHashSet<Category> computeMixedTeams() {
		LinkedHashSet<Category> collect = getParticipations().stream()
				.filter(p -> p.getMixedTeamMember())
				.map(p -> p.getCategory())
				.collect(Collectors.toCollection(LinkedHashSet::new));
		return collect;
	}

	/** @deprecated Use getBestAthleteRank(). */
	@Deprecated
	@JsonIgnore
	public Integer getCatQPointsRank() {
		return getBestAthleteRank();
	}


	/** @deprecated Use getBestAthleteRank(). */
	@Deprecated
	@JsonIgnore
	public Integer getCatGAMXRank() {
		return getBestAthleteRank();
	}


	@JsonIgnore
	public LocalDateTime getLiftTime(int i) {
		switch (i) {
			case 1:
				return getSnatch1LiftTime();
			case 2:
				return getSnatch2LiftTime();
			case 3:
				return getSnatch3LiftTime();
			case 4:
				return getCleanJerk1LiftTime();
			case 5:
				return getCleanJerk2LiftTime();
			case 6:
				return getCleanJerk3LiftTime();
		}
		return null;
	}

	public Double getScaleWeight() {
		return scaleWeight;
	}

	public void setScaleWeight(Double scaleWeight) {
		this.scaleWeight = scaleWeight;
	}

	public void dump(String string) {
		var a = this;
		logger./**/warn("{} id={} {} {} S={} C={} T={} {}", string, a.getId(), a.getAbbreviatedName(),
				System.identityHashCode(a), a.getBestSnatch(),
				a.getBestCleanJerk(),
				a.getTotal(), app.owlcms.utils.LoggerUtils.whereFrom());
		for (Participation p : a.getParticipations()) {
			logger./**/warn("    {} S{} C{} T{} Sc{} {}", p.getCategory(), p.getSnatchRank(), p.getCleanJerkRank(),
					p.getTotalRank(), p.getCategoryScoreRank(),
					System.identityHashCode(p));
		}
	}

}
