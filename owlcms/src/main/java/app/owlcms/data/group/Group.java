/*******************************************************************************
 * Copyright © 2009-present Jean-François Lamy
 *
 * Licensed under the Non-Profit Open Software License version 3.0  ("NPOSL-3.0")
 * License text at https://opensource.org/licenses/NPOSL-3.0
 *******************************************************************************/
package app.owlcms.data.group;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeFormatterBuilder;
import java.time.format.FormatStyle;
import java.util.Objects;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import javax.persistence.Cacheable;
import javax.persistence.CascadeType;
import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.FetchType;
import javax.persistence.Id;
import javax.persistence.ManyToOne;
import javax.persistence.Transient;

import org.apache.commons.lang3.ObjectUtils;
import org.slf4j.LoggerFactory;

import com.fasterxml.jackson.annotation.JsonIdentityInfo;
import com.fasterxml.jackson.annotation.JsonIdentityReference;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.ObjectIdGenerators;
import com.google.common.base.Predicates;
import com.google.common.collect.Iterables;

import app.owlcms.data.agegroup.AgeGroup;
import app.owlcms.data.athlete.Athlete;
import app.owlcms.data.athlete.AthleteRepository;
import app.owlcms.data.athleteSort.AbstractLifterComparator;
import app.owlcms.data.athleteSort.AthleteSorter;
import app.owlcms.data.competition.Competition;
import app.owlcms.data.config.TcrrCompliance;
import app.owlcms.data.config.Config;
import app.owlcms.data.config.FeatureSwitch;
import app.owlcms.data.platform.Platform;
import app.owlcms.data.records.RecordEvent;
import app.owlcms.data.records.RecordFilter;
import app.owlcms.data.records.RecordRepository;
import app.owlcms.data.technicalofficial.TechnicalOfficial;
import app.owlcms.data.technicalofficial.TechnicalOfficialRepository;
import app.owlcms.fieldofplay.FieldOfPlay;
import app.owlcms.init.OwlcmsSession;
import app.owlcms.utils.DateTimeUtils;
import app.owlcms.utils.HtmlSanitizer;
import app.owlcms.utils.IdUtils;
import app.owlcms.utils.LoggerUtils;
import app.owlcms.utils.NaturalOrderComparator;
import ch.qos.logback.classic.Logger;

/**
 * The Class Group.
 */

// must be listed in app.owlcms.data.jpa.JPAService.entityClassNames()
@Entity(name = "CompetitionGroup")
@Cacheable
@JsonIdentityInfo(generator = ObjectIdGenerators.PropertyGenerator.class, property = "id", scope = Group.class)
@JsonIgnoreProperties(ignoreUnknown = true, value = { "hibernateLazyInitializer", "logger", "athletes" })
public class Group implements Comparable<Group> {

	public record Range(Integer min, Integer max) {
		public String getFormattedRange() {
			if (this.min == Integer.MAX_VALUE && this.max == 0) {
				return "";
			} else if (this.min == this.max) {
				return this.min.toString();
			} else {
				return this.min.toString() + " - " + this.max.toString();
			}
		}
	}

	private final static Logger logger = (Logger) LoggerFactory.getLogger(Group.class);
	private final static NaturalOrderComparator<String> c = new NaturalOrderComparator<>();
	private static final String DATE_FORMAT = "yyyy-MM-dd HH:mm";
	private final static DateTimeFormatter DATE_TIME_FORMATTER = new DateTimeFormatterBuilder().parseLenient()
	        .appendPattern(DATE_FORMAT).toFormatter();
	public static Comparator<Athlete> weighinTimeComparator = (lifter1, lifter2) -> {
		Group lifter1Group = lifter1.getGroup();
		Group lifter2Group = lifter2.getGroup();

		int compare;
		// null groups go to bottom
		if (lifter1Group == null || lifter2Group == null) {
			compare = ObjectUtils.compare(lifter1Group, lifter2Group, true);
			return compare;
		}

		LocalDateTime lifter1Date = lifter1Group.getWeighInTime();
		LocalDateTime lifter2Date = lifter2Group.getWeighInTime();
		compare = ObjectUtils.compare(lifter1Date, lifter2Date, true);
		AbstractLifterComparator.traceComparison("compareGroupWeighInTime", lifter1,
		        lifter1.getGroup().getWeighInTime(),
		        lifter2, lifter2.getGroup().getWeighInTime(), compare);
		if (compare != 0) {
			return compare;
		}

		// Platform p1 = lifter1Group.getPlatform();
		// Platform p2 = lifter2Group.getPlatform();
		// String name1 = p1 != null ? p1.getName() : null;
		// String name2 = p2 != null ? p2.getName() : null;
		// compare = ObjectUtils.compare(name1, name2, false);
		// if (compare != 0) {
		// // logger.trace("different platform {} {} {}", name1, name2,
		// // LoggerUtils.whereFrom(10));
		// return compare;
		// }

		String lifter1String = lifter1Group.getName();
		String lifter2String = lifter2Group.getName();

		if (lifter1String == null || lifter2String == null) {
			compare = ObjectUtils.compare(lifter1String, lifter2String, true);
		} else {
			compare = AbstractLifterComparator.noc.compare(lifter1String, lifter2String);
		}
		compare = AbstractLifterComparator.noc.compare(lifter1String, lifter2String);
		if (compare != 0) {
			// logger.trace("different group {} {} {}", lifter1String, lifter2String,
			// LoggerUtils.whereFrom(10));
			return compare;
		}

		return 0;
	};
	public static Comparator<Group> groupWeighinTimeComparator = (lifter1Group, lifter2Group) -> compareGroupWeighinTime(
	        lifter1Group, lifter2Group, Config.getCurrent());

	public static Comparator<Group> groupWeighinTimeComparator(Config config) {
		return (lifter1Group, lifter2Group) -> compareGroupWeighinTime(lifter1Group, lifter2Group, config);
	}

	private static int compareGroupWeighinTime(Group lifter1Group, Group lifter2Group, Config config) {

		int compare;
		if (lifter1Group == null || lifter2Group == null) {
			compare = ObjectUtils.compare(lifter1Group, lifter2Group, true);
			AbstractLifterComparator.traceComparison("compare group null", lifter1Group,
			        lifter1Group,
			        lifter2Group, lifter2Group, compare);
			return compare;
		}

		if (FeatureSwitch.USAW_SESSION_BLOCKS.isEffective(config)) {
			var lifter1SessionBlock = lifter1Group.getSessionBlock(config);
			var lifter2SessionBlock = lifter2Group.getSessionBlock(config);
			// null sessionBlocks go last.
			compare = ObjectUtils.compare(lifter1SessionBlock, lifter2SessionBlock, true);
			if (compare != 0) {
				AbstractLifterComparator.traceComparison("compare sessionBlock", lifter1Group,
				        lifter1SessionBlock, lifter2Group, lifter2SessionBlock, compare);
				return compare;
			}

			var lifter1Platform = lifter1Group.getPlatform();
			var lifter2Platform = lifter2Group.getPlatform();
			compare = ObjectUtils.compare(lifter1Platform, lifter2Platform, true);
			AbstractLifterComparator.traceComparison("compare platform displayOrder", lifter1Group,
			        lifter1Platform, lifter2Group, lifter2Platform, compare);
			return compare;

		}
		LocalDateTime lifter1Date = lifter1Group.getWeighInTime();
		LocalDateTime lifter2Date = lifter2Group.getWeighInTime();
		compare = ObjectUtils.compare(lifter1Date, lifter2Date, true);
		if (compare != 0) {
			AbstractLifterComparator.traceComparison("compareGroupWeighInTime", lifter1Group,
			        lifter1Group.getWeighInTime(), lifter2Group, lifter2Group.getWeighInTime(), compare);
			return compare;
		}

		String lifter1String = lifter1Group.getName();
		String lifter2String = lifter2Group.getName();

		if (lifter1String == null || lifter2String == null) {
			compare = ObjectUtils.compare(lifter1String, lifter2String, true);
		} else {
			compare = AbstractLifterComparator.noc.compare(lifter1String, lifter2String);
		}
		compare = AbstractLifterComparator.noc.compare(lifter1String, lifter2String);
		if (compare != 0) {
			// logger.trace("different group {} {} {}", lifter1String, lifter2String,
			// LoggerUtils.whereFrom(10));
			return compare;
		}

		return 0;
	}
	public static Comparator<Group> groupSelectionComparator = (lifter1Group, lifter2Group) -> {

		int compare;
		if (lifter1Group == null || lifter2Group == null) {
			compare = ObjectUtils.compare(lifter1Group, lifter2Group, true);
			return compare;
		}

		Boolean lifter1Done = lifter1Group.isDone();
		Boolean lifter2Done = lifter2Group.isDone();
		compare = ObjectUtils.compare(lifter1Done, lifter2Done, true);
		if (compare != 0) {
			AbstractLifterComparator.traceComparison("compareGroup isDone", lifter1Group,
			        lifter1Group.isDone(),
			        lifter2Group, lifter2Group.isDone(), compare);
			return compare;
		}

		LocalDateTime lifter1Date = lifter1Group.getWeighInTime();
		LocalDateTime lifter2Date = lifter2Group.getWeighInTime();
		compare = ObjectUtils.compare(lifter1Date, lifter2Date, true);
		if (compare != 0) {
			AbstractLifterComparator.traceComparison("compareGroupWeighInTime", lifter1Group,
			        lifter1Group.getWeighInTime(),
			        lifter2Group, lifter2Group.getWeighInTime(), compare);
			return compare;
		}

		String lifter1String = lifter1Group.getName();
		String lifter2String = lifter2Group.getName();

		if (lifter1String == null || lifter2String == null) {
			compare = ObjectUtils.compare(lifter1String, lifter2String, true);
		} else {
			compare = AbstractLifterComparator.noc.compare(lifter1String, lifter2String);
		}
		compare = AbstractLifterComparator.noc.compare(lifter1String, lifter2String);
		if (compare != 0) {
			// logger.trace("different group {} {} {}", lifter1String, lifter2String,
			// LoggerUtils.whereFrom(10));
			return compare;
		}

		return 0;
	};

	public static DisplayGroup getEmptyDisplayGroup() {
		return new DisplayGroup("?", "", null, "", "");
	}

	@Transient
	@JsonIgnore
	private DateTimeFormatter hourFormatter;
	@Transient
	@JsonIgnore
	private DateTimeFormatter dayFormatter;
	@Transient
	@JsonIgnore
	final DateTimeFormatter isoDateFormatter = DateTimeFormatter.ISO_LOCAL_DATE;
	@Transient
	@JsonIgnore
	final DateTimeFormatter isoHourFormatter = DateTimeFormatter.ofPattern("HH:mm");
	@ManyToOne(cascade = { CascadeType.MERGE }, optional = true, fetch = FetchType.EAGER)
	@JsonIdentityReference(alwaysAsId = true)
	Platform platform;
	private String announcer;
	/** The competition short date time. */
	@Column(name = "isoCompetitionTime", length = 23)
	private LocalDateTime competitionTime;
	private String description;
	@Column(columnDefinition = "boolean default false")
	private boolean done;
	private Boolean masters;
	/**
	 * In a mixed session, call all female lifters then all male lifters. Unset means the competition setting applies.
	 */
	@Column(nullable = true)
	private Boolean genderOrder;
	/** All first attempts, then all second attempts, etc. Unset means the competition setting applies. */
	@Column(nullable = true)
	private Boolean roundRobinOrder;
	/** Lift in lot number order. Unset means the competition setting applies. */
	@Column(nullable = true)
	private Boolean fixedOrder;
	/** Number of jury members for the session. Null means the competition jury size. */
	@Column(nullable = true)
	private Integer jurySize;
	/** Number of referees for the session, 1 or 3. Null means 3. */
	@Column(nullable = true)
	private Integer refereeCount;
	@Id
	private Long id;
	private String jury1;
	private String jury2;
	private String jury3;
	private String jury4;
	private String jury5;
	private String marshall;
	private String marshal2;
	private String name;
	private String referee1;
	private String referee2;
	private String referee3;
	private String reserve;
	private String technicalController;
	private String technicalController2;
	private String technicalController3;
	private String timeKeeper;
	private String weighIn1;
	private String weighIn2;
	private String competitionDirector;
	private String competitionSecretary;
	private String competitionSecretary2;
	@Column(name = "isoWeighInTime", length = 23)
	private LocalDateTime weighInTime;
	@Column(columnDefinition = "integer default null")
	private Integer cleanJerkBreakDuration;
	@Transient
	@JsonIgnore
	Pattern pattern = Pattern.compile("(\\d+)\\s+(\\w+)");
	@Column(name = "isoFirstSnatchTime", length = 23)
	private LocalDateTime firstSnatchTime;
	@Column(name = "isoFirstCJTime", length = 23)
	private LocalDateTime firstCJTime;
	@Column(name = "isoLastSnatchDecisionTime", length = 23)
	private LocalDateTime lastSnatchDecisionTime;
	@Column(name = "isoLastCJDecisionTime", length = 23)
	private LocalDateTime lastCJDecisionTime;
	private String reserveJury;
	private String doctor;
	private String doctor2;
	private String doctor3;
	private String tis1;
	private String tis2;

	/**
	 * Instantiates a new group.
	 */
	public Group() {
		setId(IdUtils.getTimeBasedId());
		setHourFormatter(Locale.getDefault());
		setDayFormatter(Locale.getDefault());
	}

	/**
	 * Instantiates a new group.
	 *
	 * @param groupName the group name
	 */
	public Group(String groupName) {
		setId(IdUtils.getTimeBasedId());
		this.name = groupName;
		final LocalDateTime now = LocalDateTime.now();
		this.setWeighInTime(now);
		this.setCompetitionTime(now);
		setHourFormatter(Locale.getDefault());
		setDayFormatter(Locale.getDefault());
	}

	/**
	 * Instantiates a new group.
	 *
	 * @param groupName   the group name
	 * @param weighin     the weighin
	 * @param competition the competition
	 */
	public Group(String groupName, LocalDateTime weighin, LocalDateTime competition) {
		setId(IdUtils.getTimeBasedId());
		this.name = groupName;
		this.setWeighInTime(weighin);
		this.setCompetitionTime(competition);
	}

	public int cjBreakDuration() {
		return getCleanJerkBreakMinutes() * 60 * 1000;
	}

	/*
	 * (non-Javadoc)
	 *
	 * @see java.lang.Comparable#compareTo(java.lang.Object)
	 */
	@Override
	public int compareTo(Group obj) {

		if (this == obj) {
			return 0;
		}
		if (obj == null) {
			return -1;
		}
		Group other = obj;
		if (this.name == null) {
			if (other.name != null) {
				return 1;
			} else {
				return 0;
			}
		} else {
			if (other.name != null) {
				return c.compare(this.name, other.name);
			} else {
				return -1;
			}
		}
	}

	/*
	 * (non-Javadoc)
	 *
	 * @see java.lang.Comparable#compareTo(java.lang.Object)
	 */
	public int compareToWeighIn(Group obj) {
		if (this == obj) {
			return 0;
		}
		if (obj == null) {
			return -1;
		}
		int compare = ObjectUtils.compare(this.getWeighInTime(), obj.getWeighInTime(), true);
		if (compare != 0) {
			return compare;
		}
		compare = ObjectUtils.compare(this.getPlatform(), obj.getPlatform(), true);
		if (compare != 0) {
			return compare;
		}
		compare = ObjectUtils.compare(this, obj, true);
		return compare;
	}

	public void copyFrom(Group other) {
		if (other == null) {
			throw new IllegalArgumentException("Source instance must not be null");
		}

		setAnnouncer(other.getAnnouncer());
		setCleanJerkBreakDuration(other.getCleanJerkBreakDuration());
		setCompetitionDirector(other.getCompetitionDirector());
		setCompetitionSecretary(other.getCompetitionSecretary());
		setCompetitionSecretary2(other.getCompetitionSecretary2());
		setCompetitionTime(other.getCompetitionTime());
		setDescription(other.getDescription());
		setDoctor(other.getDoctor());
		setDoctor2(other.getDoctor2());
		setDoctor3(other.getDoctor3());
		setJury1(other.getJury1());
		setJury2(other.getJury2());
		setJury3(other.getJury3());
		setJury4(other.getJury4());
		setJury5(other.getJury5());
		setMarshall(other.getMarshall());
		setMarshal2(other.getMarshal2());
		setMasters(other.getMasters());
		// the session's own choices, not the defaults that apply when it has none
		this.genderOrder = other.genderOrder;
		this.roundRobinOrder = other.roundRobinOrder;
		this.fixedOrder = other.fixedOrder;
		this.jurySize = other.jurySize;
		this.refereeCount = other.refereeCount;
		setName(other.getName());
		setPlatform(other.getPlatform());
		setReferee1(other.getReferee1());
		setReferee2(other.getReferee2());
		setReferee3(other.getReferee3());
		setReserve(other.getReserve());
		setReserveJury(other.getReserveJury());
		setTechnicalController(other.getTechnicalController());
		setTechnicalController2(other.getTechnicalController2());
		setTechnicalController3(other.getTechnicalController3());
		setTimeKeeper(other.getTimeKeeper());
		setTis1(other.getTis1());
		setTis2(other.getTis2());
		setWeighIn1(other.getWeighIn1());
		setWeighIn2(other.getWeighIn2());
		setWeighInTime(other.getWeighInTime());
	}

	public void doDone() {
		boolean previousDone = this.isDone();
		boolean groupDone = true;
		for (Athlete a : this.getAthletes()) {
			boolean weighedIn = a.getBodyWeight() != null && a.getBodyWeight() > 0.1;
			if (weighedIn && !a.isDone()) {
				groupDone = false;
				break;
			}
		}
		// logger.debug("done? {} before={} after={} {}", getName(), this.done, groupDone, LoggerUtils.whereFrom());
		this.setDone(groupDone);
		if (this.isDone() != previousDone) {
			GroupRepository.saveRuntimeState(this);
		}
	}

	@Override
	public boolean equals(Object obj) {
		// https://vladmihalcea.com/how-to-implement-equals-and-hashcode-using-the-jpa-entity-identifier/
		if (this == obj) {
			return true;
		}
		if ((obj == null) || (getClass() != obj.getClass())) {
			return false;
		}
		Group other = (Group) obj;
		return getId() != null && getId().equals(other.getId());
	}

	public String fullDump() {
		return "Group [name=" + this.name + ", platform=" + this.platform + ", description=" + this.description
		        + ", weighInTime="
		        + this.weighInTime + ", competitionTime=" + this.competitionTime + ", done=" + this.done
		        + ", announcer=" + this.announcer
		        + ", marshall=" + this.marshall + ", marshal2=" + this.marshal2 + ", referee1=" + this.referee1
		        + ", referee2="
		        + this.referee2 + ", referee3=" + this.referee3 + ", weighIn1=" + this.weighIn1 + ", weighIn2="
		        + this.weighIn2
		        + ", timeKeeper=" + this.timeKeeper + ", technicalController=" + this.technicalController
		        + ", technicalController2=" + this.technicalController2 + ", jury1=" + this.jury1 + ", jury2="
		        + this.jury2
		        + ", jury3=" + this.jury3 + ", jury4=" + this.jury4 + ", jury5=" + this.jury5 + ", logger="
		        + Group.logger + ", reserve="
		        + this.reserve + ", id=" + this.id + "]";
	}

	@JsonIgnore
	public List<AgeGroupInfo> getAgeGroupInfo() {
		List<AgeGroupInfo> ageGroupInfos = new AgeGroupInfoFactory().getAgeGroupInfos(this);
		return ageGroupInfos;
	}

	@JsonIgnore
	public List<AgeGroupInfo> getAgeGroupInfoByAge() {
		List<AgeGroupInfo> ageGroupInfos = new AgeGroupInfoFactory().getAgeGroupInfos(this);
		return ageGroupInfos.stream().sorted().toList();
	}

	@JsonIgnore
	public List<Athlete> getAlphaAthletes() {
		List<Athlete> athletes = AthleteRepository.findAllByGroupAndWeighIn(this, null);
		athletes.sort((a, b) -> ObjectUtils.compare(a.getFullName(), b.getFullName()));
		return athletes;
	}

	/**
	 * Gets the announcer.
	 *
	 * @return the announcer
	 */
	public String getAnnouncer() {
		return this.announcer;
	}

	@JsonIgnore
	public TechnicalOfficial getAnnouncerAsTO() {
		TechnicalOfficial to = TechnicalOfficialRepository.safeFindByName(this.getAnnouncer());
		return to;
	}

	public void setAnnouncerAsTO(TechnicalOfficial ignored) {
	}

	@JsonIgnore
	public List<Athlete> getAthletes() {
		return AthleteRepository.findAllByGroupAndWeighIn(this, null);
	}

	@JsonIgnore
	public List<RecordEvent> getRecords() {
		// return RecordRepository.findFiltered(null, null, null, this.name, true);
		return RecordRepository.findWithFilters(null, null, null, null, null,
		        "PROVISIONAL", "HISTORY", this.getName());
	}

	@JsonIgnore
	public void setRecords(List<RecordEvent> ignored) {
	}

	/**
	 * Current records that the athletes in the session can break (used by the empty protocol).
	 */
	@JsonIgnore
	public List<RecordEvent> getChallengeableRecords() {
		return RecordFilter.computeChallengeableRecords(getAthletes());
	}

	public Integer getCleanJerkBreakDuration() {
		return cleanJerkBreakDuration;
	}

	@JsonIgnore
	public int getCleanJerkBreakMinutes() {
		int minutesRemaining = 0;
		Competition cCur = Competition.getCurrent();
		Integer cleanJerkBreakDuration = GroupRepository.getCleanJerkBreakDuration(this.getId());
		if (cleanJerkBreakDuration != null) {
			minutesRemaining = cleanJerkBreakDuration;
		} else {
			minutesRemaining = 10;
			int size = size();
			if (cCur.getShorterBreakMin() != null && size > cCur.getShorterBreakMin()) {
				minutesRemaining = (cCur.getShorterBreakDuration() != null ? cCur.getShorterBreakDuration() : 10);
			} else if (cCur.getLongerBreakMax() != null && size < cCur.getLongerBreakMax()) {
				minutesRemaining = (cCur.getLongerBreakDuration() != null ? cCur.getLongerBreakDuration() : 10);
			}
		}
		return minutesRemaining;
	}

	public String getCompetitionDirector() {
		return competitionDirector;
	}

	@JsonIgnore
	public TechnicalOfficial getCompetitionDirectorAsTO() {
		TechnicalOfficial to = TechnicalOfficialRepository.safeFindByName(this.getCompetitionDirector());
		return to;
	}

	public String getCompetitionSecretary() {
		return competitionSecretary;
	}

	@JsonIgnore
	public TechnicalOfficial getCompetitionSecretaryAsTO() {
		TechnicalOfficial to = TechnicalOfficialRepository.safeFindByName(this.getCompetitionSecretary());
		return to;
	}

	public String getCompetitionSecretary2() {
		return competitionSecretary2;
	}

	@JsonIgnore
	public TechnicalOfficial getCompetitionSecretary2AsTO() {
		TechnicalOfficial to = TechnicalOfficialRepository.safeFindByName(this.getCompetitionSecretary2());
		return to;
	}

	// @Override

	/**
	 * Gets the competition short date time.
	 *
	 * @return the competition time
	 */
	@JsonIgnore
	public String getCompetitionShortDateTime() {
		String formatted = "";
		try {
			LocalDateTime competitionTime2 = getCompetitionTime();
			formatted = competitionTime2 == null ? "" : DATE_TIME_FORMATTER.format(competitionTime2);
		} catch (Exception e) {
			LoggerUtils.logError(Group.logger, e);
		}
		return formatted;
	}

	/**
	 * Gets the competition time.
	 *
	 * @return the competition time
	 */
	public LocalDateTime getCompetitionTime() {
		return this.competitionTime;
	}

	@JsonIgnore
	public Date getCompetitionTimeAsDate() {
		return DateTimeUtils.dateFromLocalDateTime(this.competitionTime);
	}

	@JsonIgnore
	public Double getCompetitionTimeAsExcelDate() {
		var value = DateTimeUtils.localDateTimeToExcelDate(this.competitionTime);
		return value;
	}

	public String getDescription() {
		return this.description;
	}

	@JsonIgnore
	public String getFormattedRange() {
		List<Athlete> athletes = getAthletes();
		boolean unanimous = true;
		Double smallestWeightClass = null;
		Double largestWeightClass = null;
		String largestWeightClassLimitString = null;
		String weightClassRange = null;
		String bestSubCategory = null;
		TreeMap<String, BWCatInfo> subCats = new TreeMap<>();

		for (Athlete a : athletes) {
			AgeGroup ageGroup = a.getAgeGroup();
			if (ageGroup == null) {
				continue;
			}

			String subCategory = a.getSubCategory();
			if (subCategory.isBlank()) {
				subCategory = null;
			}

			if (weightClassRange == null) {
				smallestWeightClass = a.getCategory().getMaximumWeight();
				largestWeightClass = a.getCategory().getMaximumWeight();
				largestWeightClassLimitString = a.getCategory().getLimitString();
				weightClassRange = a.getCategory().getLimitString();
				bestSubCategory = subCategory;

				BWCatInfo bwi = new BWCatInfo(a.getCategory().getMaximumWeight().intValue(), a.getCategory().getLimitString(), a.getSubCategory());
				subCats.put(bwi.getKey(), bwi);
			} else {
				if (smallestWeightClass == null
				        || a.getCategory().getMaximumWeight() < smallestWeightClass) {
					smallestWeightClass = a.getCategory().getMaximumWeight();
				}

				if (largestWeightClass == null
				        || a.getCategory().getMaximumWeight() > largestWeightClass) {
					largestWeightClass = a.getCategory().getMaximumWeight();
					largestWeightClassLimitString = a.getCategory().getLimitString();
				}

				if (subCategory != null) {
					if (bestSubCategory != null) {
						int compare = subCategory.compareToIgnoreCase(bestSubCategory);

						if (compare < 0) {
							// A is better than B
							bestSubCategory = subCategory;
						}

						unanimous = unanimous && (compare == 0);
					} else {
						// largest was null, if we are "A", still unanimous
						int compare = "A".compareToIgnoreCase(subCategory);
						bestSubCategory = subCategory;
						unanimous = unanimous && (compare == 0);
					}
				} else {
					if (bestSubCategory != null) {
						// a null subcategory is considered to be the same as "A".
						int compare = "A".compareToIgnoreCase(bestSubCategory);
						unanimous = unanimous && (compare == 0);
					} else {
						// all null subCategories so far.
						unanimous = true;
					}
				}

				BWCatInfo bwi = new BWCatInfo(a.getCategory().getMaximumWeight().intValue(), a.getCategory().getLimitString(), a.getSubCategory());
				subCats.put(bwi.getKey(), bwi);

				if (Math.abs(largestWeightClass - smallestWeightClass) < 0.1) {
					// same
					weightClassRange = a.getCategory().getLimitString();
				} else {
					weightClassRange = (int) Math.round(smallestWeightClass) + "-"
					        + largestWeightClassLimitString;
				}
			}
		}

		if (unanimous) {
			if (bestSubCategory == null) {
				return weightClassRange;
			} else {
				return weightClassRange + " " + bestSubCategory;
			}
		} else {
			return subCats.values().stream().map(v -> v.getFormattedString()).collect(Collectors.joining(", "));
		}
	}

	/**
	 * Gets the id.
	 *
	 * @return the id
	 */
	public Long getId() {
		return this.id;
	}

	/**
	 * Gets the session short date in ISO format
	 *
	 * @return the competition time
	 */
	@JsonIgnore
	public String getIntlStartDay() {
		String formatted = "";
		try {
			LocalDateTime competitionTime2 = getCompetitionTime();
			formatted = competitionTime2 == null ? "" : this.isoDateFormatter.format(competitionTime2);
		} catch (Exception e) {
			LoggerUtils.logError(Group.logger, e);
		}
		return formatted;
	}

	/**
	 * Gets the competition start hour in ISO format
	 *
	 * @return the competition time
	 */
	@JsonIgnore
	public String getIntlStartHour() {
		String formatted = "";
		try {
			LocalDateTime competitionTime2 = getCompetitionTime();
			formatted = competitionTime2 == null ? "" : this.isoHourFormatter.format(competitionTime2);
		} catch (Exception e) {
			LoggerUtils.logError(Group.logger, e);
		}
		return formatted;
	}

	/**
	 * Gets the session short date in ISO format
	 *
	 * @return the competition time
	 */
	@JsonIgnore
	public String getIntlWeighInDay() {
		String formatted = "";
		try {
			LocalDateTime weighinTime2 = getWeighInTime();
			formatted = weighinTime2 == null ? "" : this.isoDateFormatter.format(weighinTime2);
		} catch (Exception e) {
			LoggerUtils.logError(Group.logger, e);
		}
		return formatted;
	}

	/**
	 * Gets the competition WeighIn hour in ISO format
	 *
	 * @return the competition time
	 */
	@JsonIgnore
	public String getIntlWeighInHour() {
		String formatted = "";
		try {
			LocalDateTime weighinTime2 = getWeighInTime();
			formatted = weighinTime2 == null ? "" : this.isoHourFormatter.format(weighinTime2);
		} catch (Exception e) {
			LoggerUtils.logError(Group.logger, e);
		}
		return formatted;
	}

	/**
	 * Gets the jury.
	 *
	 * @return the jury
	 */
	@JsonIgnore
	public String getJury() {
		List<String> jurors = Arrays.asList(this.jury1, this.jury2, this.jury3, this.jury4, this.jury5);
		Iterables.removeIf(jurors, Predicates.isNull());
		return String.join(", ", jurors);
	}

	/**
	 * @return the jury1
	 */
	public String getJury1() {
		return this.jury1;
	}

	@JsonIgnore
	public TechnicalOfficial getJury1AsTO() {
		TechnicalOfficial to = TechnicalOfficialRepository.safeFindByName(this.getJury1());
		return to;
	}

	/**
	 * @return the jury2
	 */
	public String getJury2() {
		return this.jury2;
	}

	@JsonIgnore
	public TechnicalOfficial getJury2AsTO() {
		TechnicalOfficial to = TechnicalOfficialRepository.safeFindByName(this.getJury2());
		return to;
	}

	/**
	 * @return the jury3
	 */
	public String getJury3() {
		return this.jury3;
	}

	@JsonIgnore
	public TechnicalOfficial getJury3AsTO() {
		TechnicalOfficial to = TechnicalOfficialRepository.safeFindByName(this.getJury3());
		return to;
	}

	/**
	 * @return the jury4
	 */
	public String getJury4() {
		return this.jury4;
	}

	@JsonIgnore
	public TechnicalOfficial getJury4AsTO() {
		TechnicalOfficial to = TechnicalOfficialRepository.safeFindByName(this.getJury4());
		return to;
	}

	/**
	 * @return the jury5
	 */
	public String getJury5() {
		return this.jury5;
	}

	@JsonIgnore
	public TechnicalOfficial getJury5AsTO() {
		TechnicalOfficial to = TechnicalOfficialRepository.safeFindByName(this.getJury5());
		return to;
	}

	/**
	 * Gets the session short date .
	 *
	 * @return the competition time
	 */
	@JsonIgnore
	public String getLocalizedStartDay() {
		String formatted = "";
		try {
			LocalDateTime competitionTime2 = getCompetitionTime();
			Locale locale = OwlcmsSession.getLocale();
			if (!locale.equals(getDayFormatter().getLocale())) {
				setDayFormatter(locale);
			}
			formatted = competitionTime2 == null ? "" : getDayFormatter().format(competitionTime2);
		} catch (Exception e) {
			LoggerUtils.logError(Group.logger, e);
		}
		return formatted;
	}

	/**
	 * Gets the session short start time.
	 *
	 * @return the competition time
	 */
	@JsonIgnore
	@Deprecated
	public String getLocalizedStartHour() {
		String formatted = "";
		try {
			LocalDateTime competitionTime2 = getCompetitionTime();
			Locale locale = OwlcmsSession.getLocale();
			if (!locale.equals(getHourFormatter().getLocale())) {
				setHourFormatter(locale);
			}
			formatted = competitionTime2 == null ? "" : getHourFormatter().format(competitionTime2);
		} catch (Exception e) {
			LoggerUtils.logError(Group.logger, e);
		}
		return formatted;
	}

	@JsonIgnore
	public String getLocalStartHour() {
		return getLocalizedStartHour();
	}

	/**
	 * Gets the session short date .
	 *
	 * @return the competition time
	 */
	@JsonIgnore
	public String getLocalWeighInDay() {
		String formatted = "";
		try {
			LocalDateTime weighinTime2 = getWeighInTime();
			Locale locale = OwlcmsSession.getLocale();
			if (!locale.equals(getDayFormatter().getLocale())) {
				setDayFormatter(locale);
			}

			formatted = weighinTime2 == null ? "" : getDayFormatter().format(weighinTime2);
		} catch (Exception e) {
			LoggerUtils.logError(Group.logger, e);
		}
		return formatted;
	}

	/**
	 * Gets the session short WeighIn time.
	 *
	 * @return the competition time
	 */
	@JsonIgnore
	public String getLocalWeighInHour() {
		String formatted = "";
		try {
			LocalDateTime weighinTime2 = getWeighInTime();
			Locale locale = OwlcmsSession.getLocale();
			if (!locale.equals(getHourFormatter().getLocale())) {
				setHourFormatter(locale);
			}
			formatted = weighinTime2 == null ? "" : getHourFormatter().format(weighinTime2);
		} catch (Exception e) {
			LoggerUtils.logError(Group.logger, e);
		}
		return formatted;
	}

	public String getMarshal2() {
		return this.marshal2;
	}

	@JsonIgnore
	public TechnicalOfficial getMarshal2AsTO() {
		TechnicalOfficial to = TechnicalOfficialRepository.safeFindByName(this.getMarshal2());
		return to;
	}

	/**
	 * Gets the marshall.
	 *
	 * @return the marshall
	 */
	public String getMarshall() {
		return this.marshall;
	}

	@JsonIgnore
	public TechnicalOfficial getMarshallAsTO() {
		TechnicalOfficial to = TechnicalOfficialRepository.safeFindByName(this.getMarshall());
		return to;
	}

	public boolean getMasters() {
		// defaults to competition setting.
		return isMasters();
	}

	/**
	 * Gets the name.
	 *
	 * @return the name
	 */
	public String getName() {
		return this.name;
	}

	/**
	 * Gets the platform.
	 *
	 * @return the platformName on which group will be lifting
	 */
	public Platform getPlatform() {
		return this.platform;
	}

	/**
	 * Gets the referee 1.
	 *
	 * @return the referee 1
	 */
	public String getReferee1() {
		return this.referee1;
	}

	/**
	 * Gets the referee 1.
	 *
	 * @return the referee 1
	 */
	@JsonIgnore
	public TechnicalOfficial getReferee1AsTO() {
		TechnicalOfficial to = TechnicalOfficialRepository.safeFindByName(this.referee1);
		return to;
	}

	/**
	 * Gets the referee 2.
	 *
	 * @return the referee 2
	 */
	public String getReferee2() {
		return this.referee2;
	}

	@JsonIgnore
	public TechnicalOfficial getReferee2AsTO() {
		TechnicalOfficial to = TechnicalOfficialRepository.safeFindByName(this.referee2);
		return to;
	}

	/**
	 * Gets the referee 3.
	 *
	 * @return the referee 3
	 */
	public String getReferee3() {
		return this.referee3;
	}

	@JsonIgnore
	public TechnicalOfficial getReferee3AsTO() {
		TechnicalOfficial to = TechnicalOfficialRepository.safeFindByName(this.referee3);
		return to;
	}

	/**
	 * @return the reserve
	 */
	public String getReserveJury() {
		return this.reserveJury;
	}

	@JsonIgnore
	public TechnicalOfficial getReserveJuryAsTO() {
		TechnicalOfficial to = TechnicalOfficialRepository.safeFindByName(this.reserveJury);
		return to;
	}

	/**
	 * @return the doctor
	 */
	public String getDoctor() {
		return this.doctor;
	}

	/** Official names from an imported file are plain text; remove any tags. */
	public void cleanImportedOfficialNames() {
		this.announcer = HtmlSanitizer.toPlainText(this.announcer);
		this.marshall = HtmlSanitizer.toPlainText(this.marshall);
		this.marshal2 = HtmlSanitizer.toPlainText(this.marshal2);
		this.timeKeeper = HtmlSanitizer.toPlainText(this.timeKeeper);
		this.technicalController = HtmlSanitizer.toPlainText(this.technicalController);
		this.technicalController2 = HtmlSanitizer.toPlainText(this.technicalController2);
		this.technicalController3 = HtmlSanitizer.toPlainText(this.technicalController3);
		this.referee1 = HtmlSanitizer.toPlainText(this.referee1);
		this.referee2 = HtmlSanitizer.toPlainText(this.referee2);
		this.referee3 = HtmlSanitizer.toPlainText(this.referee3);
		this.reserve = HtmlSanitizer.toPlainText(this.reserve);
		this.jury1 = HtmlSanitizer.toPlainText(this.jury1);
		this.jury2 = HtmlSanitizer.toPlainText(this.jury2);
		this.jury3 = HtmlSanitizer.toPlainText(this.jury3);
		this.jury4 = HtmlSanitizer.toPlainText(this.jury4);
		this.jury5 = HtmlSanitizer.toPlainText(this.jury5);
		this.reserveJury = HtmlSanitizer.toPlainText(this.reserveJury);
		this.doctor = HtmlSanitizer.toPlainText(this.doctor);
		this.doctor2 = HtmlSanitizer.toPlainText(this.doctor2);
		this.doctor3 = HtmlSanitizer.toPlainText(this.doctor3);
		this.competitionSecretary = HtmlSanitizer.toPlainText(this.competitionSecretary);
		this.competitionSecretary2 = HtmlSanitizer.toPlainText(this.competitionSecretary2);
		this.competitionDirector = HtmlSanitizer.toPlainText(this.competitionDirector);
		this.tis1 = HtmlSanitizer.toPlainText(this.tis1);
		this.tis2 = HtmlSanitizer.toPlainText(this.tis2);
		this.weighIn1 = HtmlSanitizer.toPlainText(this.weighIn1);
		this.weighIn2 = HtmlSanitizer.toPlainText(this.weighIn2);
	}

	public void setDoctor(String doctor) {
		this.doctor = doctor;
	}

	public String getDoctor2() {
		return this.doctor2;
	}

	public void setDoctor2(String doctor2) {
		this.doctor2 = doctor2;
	}

	public String getDoctor3() {
		return this.doctor3;
	}

	public void setDoctor3(String doctor3) {
		this.doctor3 = doctor3;
	}

	public String getTis1() {
		return this.tis1;
	}

	public void setTis1(String tis1) {
		this.tis1 = tis1;
	}

	public String getTis2() {
		return this.tis2;
	}

	public void setTis2(String tis2) {
		this.tis2 = tis2;
	}

	@JsonIgnore
	public TechnicalOfficial getDoctorAsTO() {
		TechnicalOfficial to = TechnicalOfficialRepository.safeFindByName(this.doctor);
		return to;
	}

	@JsonIgnore
	public TechnicalOfficial getDoctor2AsTO() {
		TechnicalOfficial to = TechnicalOfficialRepository.safeFindByName(this.doctor2);
		return to;
	}

	@JsonIgnore
	public TechnicalOfficial getDoctor3AsTO() {
		TechnicalOfficial to = TechnicalOfficialRepository.safeFindByName(this.doctor3);
		return to;
	}

	/**
	 * @return the reserve
	 */
	public String getReserve() {
		return this.reserve;
	}

	@JsonIgnore
	public TechnicalOfficial getReserveAsTO() {
		TechnicalOfficial to = TechnicalOfficialRepository.safeFindByName(this.reserve);
		return to;
	}

	@JsonIgnore
	public Integer getSessionBlock() {
		return getSessionBlock(Config.getCurrent());
	}

	private Integer getSessionBlock(Config config) {
		if (FeatureSwitch.USAW_SESSION_BLOCKS.isEffective(config)) {
			Matcher matcher = this.pattern.matcher(this.getName());
			if (matcher.find()) {
				String number = matcher.group(1);
				// String word = matcher.group(2);
				try {
					return Integer.parseInt(number);
				} catch (NumberFormatException e) {
					return 999;
				}
			}
			return 999;
		}
		return 1;
	}

	@JsonIgnore
	public Range getStartingRange() {
		int min = Integer.MAX_VALUE;
		int max = 0;
		for (Athlete a : getAthletes()) {
			Integer q = a.getQualifyingTotal();
			if (q == null) {
				continue;
			}
			min = q < min ? q : min;
			max = q > max ? q : max;
		}
		return new Range(min, max);
	}

	/**
	 * Gets the technical controller.
	 *
	 * @return the technical controller
	 */
	public String getTechnicalController() {
		return this.technicalController;
	}

	public String getTechnicalController2() {
		return this.technicalController2;
	}

	public String getTechnicalController3() {
		return this.technicalController3;
	}

	@JsonIgnore
	public TechnicalOfficial getTechnicalController2AsTO() {
		TechnicalOfficial to = TechnicalOfficialRepository.safeFindByName(this.getTechnicalController2());
		return to;
	}

	@JsonIgnore
	public TechnicalOfficial getTechnicalController3AsTO() {
		TechnicalOfficial to = TechnicalOfficialRepository.safeFindByName(this.getTechnicalController3());
		return to;
	}

	@JsonIgnore
	public TechnicalOfficial getTechnicalControllerAsTO() {
		TechnicalOfficial to = TechnicalOfficialRepository.safeFindByName(this.getTechnicalController());
		return to;
	}

	/**
	 * Gets the time keeper.
	 *
	 * @return the time keeper
	 */
	public String getTimeKeeper() {
		return this.timeKeeper;
	}

	@JsonIgnore
	public TechnicalOfficial getTimeKeeperAsTO() {
		TechnicalOfficial to = TechnicalOfficialRepository.safeFindByName(this.getTimeKeeper());
		return to;
	}

	public String getWeighIn1() {
		return this.weighIn1;
	}

	@JsonIgnore
	public TechnicalOfficial getWeighIn1AsTO() {
		TechnicalOfficial to = TechnicalOfficialRepository.safeFindByName(this.getWeighIn1());
		return to;
	}

	public String getWeighIn2() {
		return this.weighIn2;
	}

	@JsonIgnore
	public TechnicalOfficial getWeighIn2AsTO() {
		TechnicalOfficial to = TechnicalOfficialRepository.safeFindByName(this.getWeighIn2());
		return to;
	}

	/**
	 * Gets the weigh in short date time.
	 *
	 * @return the weigh-in time (two hours before competition, normally)
	 */
	@JsonIgnore
	public String getWeighInShortDateTime() {
		String formatted = "";
		try {
			LocalDateTime weighInTime2 = getWeighInTime();
			formatted = weighInTime2 == null ? "" : DATE_TIME_FORMATTER.format(weighInTime2);
		} catch (Exception e) {
			LoggerUtils.logError(Group.logger, e);
		}
		return formatted;
	}

	/**
	 * Gets the weigh in time.
	 *
	 * @return the weigh-in time (two hours before competition, normally)
	 */
	public LocalDateTime getWeighInTime() {
		return this.weighInTime;
	}

	@JsonIgnore
	public Date getWeighInTimeAsDate() {
		return DateTimeUtils.dateFromLocalDateTime(this.weighInTime);
	}

	@Override
	public int hashCode() {
		// https://vladmihalcea.com/how-to-implement-equals-and-hashcode-using-the-jpa-entity-identifier/
		return 31;
	}

	public boolean isDone() {
		return this.done;
	}

	public boolean isMasters() {
		// defaults to competition setting.
		return masters == null ? Competition.getCurrent().isMasters() : this.masters;
	}

	/**
	 * @return true if the session is set up to call all women, then all men. Defaults to the competition setting.
	 */
	@JsonIgnore
	public boolean isGenderOrder() {
		return this.genderOrder == null ? Competition.getCurrent().isGenderOrder() : this.genderOrder;
	}

	/**
	 * @return the session setting, unless the TCRR compliance feature imposes the standard lifting order
	 */
	@JsonIgnore
	public boolean isEffectiveGenderOrder() {
		return TcrrCompliance.alternativeLiftingOrder(isGenderOrder());
	}

	public void setAlphaAthletes(List<Athlete> a) {
	}

	/**
	 * Sets the announcer.
	 *
	 * @param announcer the new announcer
	 */
	public void setAnnouncer(String announcer) {
		this.announcer = announcer;
	}

	public void setAthletes(List<Athlete> a) {
	}

	public void setCleanJerkBreakDuration(Integer cleanJerkBreakDuration) {
		this.cleanJerkBreakDuration = cleanJerkBreakDuration;
	}

	public void setCleanJerkBreakMinutes(int ignored) {
	}

	public void setCompetitionDirector(String competitionDirector) {
		this.competitionDirector = competitionDirector;
	}

	public void setCompetitionSecretary(String competitionSecretary) {
		this.competitionSecretary = competitionSecretary;
	}

	public void setCompetitionSecretary2(String competitionSecretary2) {
		this.competitionSecretary2 = competitionSecretary2;
	}

	/**
	 * Sets the competition time.
	 *
	 * @param c the competition time to set
	 */
	public void setCompetitionTime(LocalDateTime c) {
		this.competitionTime = c;
	}

	public void setDescription(String description) {
		this.description = description;
	}

	public void setFormattedRange(String unused) {

	}

	/**
	 * @param id the id to set
	 */
	public void setId(Long id) {
		// logger.debug("settingId {} {}\\n{}",id,name,LoggerUtils.stackTrace());
		this.id = id;
	}

	/**
	 * @param jury1 the jury1 to set
	 */
	public void setJury1(String jury1) {
		this.jury1 = jury1;
	}

	/**
	 * @param jury2 the jury2 to set
	 */
	public void setJury2(String jury2) {
		this.jury2 = jury2;
	}

	/**
	 * @param jury3 the jury3 to set
	 */
	public void setJury3(String jury3) {
		this.jury3 = jury3;
	}

	/**
	 * @param jury4 the jury4 to set
	 */
	public void setJury4(String jury4) {
		this.jury4 = jury4;
	}

	/**
	 * @param jury5 the jury5 to set
	 */
	public void setJury5(String jury5) {
		this.jury5 = jury5;
	}

	public void setMarshal2(String marshal2) {
		this.marshal2 = marshal2;
	}

	/**
	 * Sets the marshall.
	 *
	 * @param announcer the new marshall
	 */
	public void setMarshall(String announcer) {
		this.marshall = announcer;
	}

	public void setMasters(boolean masters) {
		this.masters = masters;
	}

	/** @return the session's own order setting, null if it has none */
	@JsonProperty("genderOrder")
	public Boolean getGenderOrderSetting() {
		return this.genderOrder;
	}

	@JsonProperty("genderOrder")
	public void setGenderOrder(Boolean genderOrder) {
		this.genderOrder = genderOrder;
	}

	@JsonIgnore
	public boolean isRoundRobinOrder() {
		return this.roundRobinOrder == null ? Competition.getCurrent().isRoundRobinOrder() : this.roundRobinOrder;
	}

	@JsonIgnore
	public boolean isEffectiveRoundRobinOrder() {
		return TcrrCompliance.alternativeLiftingOrder(isRoundRobinOrder());
	}

	/** @return the session's own round-robin setting, null if it has none */
	@JsonProperty("roundRobinOrder")
	public Boolean getRoundRobinOrderSetting() {
		return this.roundRobinOrder;
	}

	@JsonProperty("roundRobinOrder")
	public void setRoundRobinOrder(Boolean roundRobinOrder) {
		this.roundRobinOrder = roundRobinOrder;
	}

	@JsonIgnore
	public boolean isFixedOrder() {
		return this.fixedOrder == null ? Competition.getCurrent().isFixedOrder() : this.fixedOrder;
	}

	@JsonIgnore
	public boolean isEffectiveFixedOrder() {
		return TcrrCompliance.alternativeLiftingOrder(isFixedOrder());
	}

	/** @return the session's own fixed order setting, null if it has none */
	@JsonProperty("fixedOrder")
	public Boolean getFixedOrderSetting() {
		return this.fixedOrder;
	}

	@JsonProperty("fixedOrder")
	public void setFixedOrder(Boolean fixedOrder) {
		this.fixedOrder = fixedOrder;
	}

	/** @return true if both sessions sort their athletes the same way */
	public boolean hasSameOrderSettings(Group other) {
		return isGenderOrder() == other.isGenderOrder() && isRoundRobinOrder() == other.isRoundRobinOrder()
		        && isFixedOrder() == other.isFixedOrder();
	}

	/**
	 * @return the number of jury members for the session: the competition size if the session has none, never more
	 *         than the competition size (the upper bound), and as imposed by the TCRR compliance feature
	 */
	@JsonIgnore
	public Integer getJurySize() {
		int competitionSize = Competition.getCurrent().getEffectiveJurySize();
		return TcrrCompliance.jurySize(this.jurySize == null ? competitionSize : Math.min(this.jurySize, competitionSize));
	}

	/** @return the session's own jury size, null if it has none and follows the competition */
	@JsonProperty("jurySize")
	public Integer getJurySizeSetting() {
		return this.jurySize;
	}

	@JsonProperty("jurySize")
	public void setJurySize(Integer jurySize) {
		this.jurySize = jurySize;
	}

	/** @return the number of referees for the session, 1 or 3. Defaults to 3. */
	@JsonIgnore
	public Integer getRefereeCount() {
		return this.refereeCount != null && this.refereeCount == 1 ? 1 : 3;
	}

	/** @return the session's own number of referees, null if it has none */
	@JsonProperty("refereeCount")
	public Integer getRefereeCountSetting() {
		return this.refereeCount;
	}

	@JsonIgnore
	public boolean isSingleReferee() {
		return getRefereeCount() == 1;
	}

	@JsonProperty("refereeCount")
	public void setRefereeCount(Integer refereeCount) {
		this.refereeCount = refereeCount;
	}

	/** @return true if both have the same settings for how lifting is run: order, jury size, referees */
	public boolean hasSameLiftingSettings(Group other) {
		return hasSameOrderSettings(other) && Objects.equals(this.jurySize, other.jurySize)
		        && Objects.equals(this.refereeCount, other.refereeCount);
	}

	/** Copy the settings for how lifting is run: order, jury size, referees. */
	public void copyLiftingSettings(Group other) {
		this.genderOrder = other.genderOrder;
		this.roundRobinOrder = other.roundRobinOrder;
		this.fixedOrder = other.fixedOrder;
		this.jurySize = other.jurySize;
		this.refereeCount = other.refereeCount;
	}

	/**
	 * Sets the name.
	 *
	 * @param name the name to set
	 */
	public void setName(String name) {
		this.name = name;
	}

	/**
	 * Sets the platform.
	 *
	 * @param platform the new platform
	 */
	public void setPlatform(Platform platform) {
		this.platform = platform;
	}

	/**
	 * Sets the referee 1.
	 *
	 * @param referee1 the new referee 1
	 */
	public void setReferee1(String referee1) {
		this.referee1 = referee1;
	}

	/**
	 * Sets the referee 2.
	 *
	 * @param referee2 the new referee 2
	 */
	public void setReferee2(String referee2) {
		this.referee2 = referee2;
	}

	/**
	 * Sets the referee 3.
	 *
	 * @param referee3 the new referee 3
	 */
	public void setReferee3(String referee3) {
		this.referee3 = referee3;
	}

	/**
	 * @param reserve the reserve to set
	 */
	public void setReserve(String reserve) {
		this.reserve = reserve;
	}

	/**
	 * Sets the technical controller.
	 *
	 * @param technicalController the new technical controller
	 */
	public void setTechnicalController(String technicalController) {
		this.technicalController = technicalController;
	}

	public void setTechnicalController2(String technicalController2) {
		this.technicalController2 = technicalController2;
	}

	public void setTechnicalController3(String technicalController3) {
		this.technicalController3 = technicalController3;
	}

	/**
	 * Sets the time keeper.
	 *
	 * @param timeKeeper the new time keeper
	 */
	public void setTimeKeeper(String timeKeeper) {
		this.timeKeeper = timeKeeper;
	}

	public void setWeighIn1(String weighInTO1) {
		this.weighIn1 = weighInTO1;
	}

	public void setWeighIn2(String weighInTO2) {
		this.weighIn2 = weighInTO2;
	}

	/**
	 * Sets the weigh in time.
	 *
	 * @param w the weigh-in time to set
	 */
	public void setWeighInTime(LocalDateTime w) {
		this.weighInTime = w;
	}

	public int size() {
		return getNbAthletes();
	}

	@Override
	public String toString() {
		return getName();
	}

	DateTimeFormatter getDayFormatter() {
		return this.dayFormatter;
	}

	DateTimeFormatter getHourFormatter() {
		return this.hourFormatter;
	}

	void setDayFormatter(DateTimeFormatter dayFormatter) {
		this.dayFormatter = dayFormatter;
	}

	void setHourFormatter(DateTimeFormatter hourFormatter) {
		this.hourFormatter = hourFormatter;
	}

	private void setDayFormatter(Locale locale) {
		setDayFormatter(DateTimeFormatter
		        .ofLocalizedDate(FormatStyle.SHORT)
		        .withLocale(locale));
	}

	public void setDone(boolean b) {
		this.done = b;
	}

	private void setHourFormatter(Locale locale) {
		setHourFormatter(DateTimeFormatter
		        .ofLocalizedTime(FormatStyle.SHORT)
		        .withLocale(locale));
	}

	public void setFirstSnatchTime(LocalDateTime now, FieldOfPlay fop) {
		logger.debug("{} {} setFirstSnatchTime {} {}", FieldOfPlay.getLoggingName(fop), this, now, LoggerUtils.whereFrom());
		this.firstSnatchTime = now;
	}

	/** Bean setter, so that exports restore the value. */
	public void setFirstSnatchTime(LocalDateTime firstSnatchTime) {
		this.firstSnatchTime = firstSnatchTime;
	}

	public void setFirstCJTime(LocalDateTime now, FieldOfPlay fop) {
		logger.debug("{} {} setFirstCJTime {} {}", FieldOfPlay.getLoggingName(fop), this, now, LoggerUtils.whereFrom());
		this.firstCJTime = now;
	}

	/** Bean setter, so that exports restore the value. */
	public void setFirstCJTime(LocalDateTime firstCJTime) {
		this.firstCJTime = firstCJTime;
	}

	public void setLastSnatchDecisionTime(LocalDateTime now, Group session, FieldOfPlay fop) {
		logger.debug("{} {} setLastSnatchDecision {} {}", FieldOfPlay.getLoggingName(fop), this, now, LoggerUtils.whereFrom());
		this.lastSnatchDecisionTime = now;
	}

	/** Bean setter, so that exports restore the value. */
	public void setLastSnatchDecisionTime(LocalDateTime lastSnatchDecisionTime) {
		this.lastSnatchDecisionTime = lastSnatchDecisionTime;
	}

	public void setLastCJDecisionTime(LocalDateTime now, Group session, FieldOfPlay fop) {
		logger.debug("{} {} setLastCJDecision {} {}", FieldOfPlay.getLoggingName(fop), this, now, LoggerUtils.whereFrom());
		this.lastCJDecisionTime = now;
	}

	/** Bean setter, so that exports restore the value. */
	public void setLastCJDecisionTime(LocalDateTime lastCJDecisionTime) {
		this.lastCJDecisionTime = lastCJDecisionTime;
	}

	public void setFirstSnatchExcelTime(double ignored) {
		return;
	}

	public void setFirstCJExcelTime(double ignored) {
		return;
	}

	public void setLastSnatchDecisionExcelTime(double ignored) {
		return;
	}

	public void setLastCJDecisionExcelTime(double ignored) {
		return;
	}

	@JsonIgnore
	public double getFirstSnatchExcelTime() {
		double time = DateTimeUtils.localDateTimeToExcelDate(firstSnatchTime);
		return time;
	}

	@JsonIgnore
	public double getFirstCJExcelTime() {
		return DateTimeUtils.localDateTimeToExcelDate(firstCJTime);
	}

	@JsonIgnore
	public double getLastSnatchDecisionExcelTime() {
		return DateTimeUtils.localDateTimeToExcelDate(lastSnatchDecisionTime);
	}

	@JsonIgnore
	public double getLastCJDecisionExcelTime() {
		return DateTimeUtils.localDateTimeToExcelDate(lastCJDecisionTime);
	}

	public LocalDateTime getFirstSnatchTime() {
		return firstSnatchTime;
	}

	public LocalDateTime getFirstCJTime() {
		return firstCJTime;
	}

	public LocalDateTime getLastSnatchDecisionTime() {
		return lastSnatchDecisionTime;
	}

	public LocalDateTime getLastCJDecisionTime() {
		return lastCJDecisionTime;
	}

	/**
	 * Returns the planned count until weigh-in data entry starts, then the weighed-in count.
	 * Data entry is quick, the number will look wrong stange for that duration.
	 */
	public int getNbAthletes() {
		List<Athlete> athletes = getAthletes();
		int weighedInCount = (int) athletes.stream()
		        .filter(a -> a.getBodyWeight() != null && a.getBodyWeight() > 0.1)
		        .count();
		return weighedInCount > 0 ? weighedInCount : athletes.size();
	}

	public int getNbAttemptedLifts() {
		return AthleteSorter.countAllLiftsDone(getAthletes());
	}

	public void setReserveJury(String reserveJury) {
		this.reserveJury = reserveJury;
	}

	/**
	 * Clears all technical official assignments for this session.
	 * Used when importing a new timetable to ensure clean state.
	 */
	public void clearAllAssignments() {
		// Jury assignments
		this.jury1 = null;
		this.jury2 = null;
		this.jury3 = null;
		this.jury4 = null;
		this.jury5 = null;
		this.reserveJury = null;
		
		// Referee assignments
		this.referee1 = null;
		this.referee2 = null;
		this.referee3 = null;
		this.reserve = null;
		
		// Marshall assignments
		this.marshall = null;
		this.marshal2 = null;
		
		// Other official assignments
		this.timeKeeper = null;
		this.technicalController = null;
		this.technicalController2 = null;
		this.technicalController3 = null;
		this.doctor = null;
		this.doctor2 = null;
		this.doctor3 = null;
		this.competitionSecretary = null;
		this.competitionSecretary2 = null;
		this.announcer = null;
		this.weighIn1 = null;
		this.weighIn2 = null;
	}

	/**
	 * Find all technical officials assigned to this group. Returns a list of all TOs in various roles (announcer, jury, technical controllers, etc.)
	 * 
	 * @return List of TechnicalOfficials assigned to this group (may contain duplicates if a TO has multiple roles)
	 */
	public List<TechnicalOfficial> findAssignedTechnicalOfficials() {
		List<TechnicalOfficial> officials = new java.util.ArrayList<>();

		addIfNotNull(officials, getAnnouncerAsTO());
		addIfNotNull(officials, getCompetitionDirectorAsTO());
		addIfNotNull(officials, getCompetitionSecretaryAsTO());
		addIfNotNull(officials, getCompetitionSecretary2AsTO());
		addIfNotNull(officials, getJury1AsTO());
		addIfNotNull(officials, getJury2AsTO());
		addIfNotNull(officials, getJury3AsTO());
		addIfNotNull(officials, getJury4AsTO());
		addIfNotNull(officials, getJury5AsTO());
		addIfNotNull(officials, getReserveJuryAsTO());
		addIfNotNull(officials, getMarshallAsTO());
		addIfNotNull(officials, getMarshal2AsTO());
		addIfNotNull(officials, getReferee1AsTO());
		addIfNotNull(officials, getReferee2AsTO());
		addIfNotNull(officials, getReferee3AsTO());
		addIfNotNull(officials, getReserveAsTO());
		addIfNotNull(officials, getTechnicalControllerAsTO());
		addIfNotNull(officials, getTechnicalController2AsTO());
		addIfNotNull(officials, getTechnicalController3AsTO());
		addIfNotNull(officials, getDoctorAsTO());
		addIfNotNull(officials, getDoctor2AsTO());
		addIfNotNull(officials, getDoctor3AsTO());
		addIfNotNull(officials, getTimeKeeperAsTO());
		addIfNotNull(officials, getWeighIn1AsTO());
		addIfNotNull(officials, getWeighIn2AsTO());
		addIfNotNull(officials, TechnicalOfficialRepository.safeFindByName(getTis1()));
		addIfNotNull(officials, TechnicalOfficialRepository.safeFindByName(getTis2()));

		return officials;
	}

	/**
	 * Helper method to add a technical official to the list if not null and has a valid ID
	 */
	private void addIfNotNull(List<TechnicalOfficial> list, TechnicalOfficial to) {
		if (to != null && to.getId() != null) {
			list.add(to);
		}
	}
}
