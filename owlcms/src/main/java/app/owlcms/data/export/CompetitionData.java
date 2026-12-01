/*******************************************************************************
 * Copyright © 2009-present Jean-François Lamy
 *
 * Licensed under the Non-Profit Open Software License version 3.0  ("NPOSL-3.0")
 * License text at https://opensource.org/licenses/NPOSL-3.0
 *******************************************************************************/
package app.owlcms.data.export;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.Objects;
import java.util.Locale;
import java.util.stream.Collectors;

import org.slf4j.LoggerFactory;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.DatabindException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.ObjectWriter;
import tools.jackson.databind.json.JsonMapper;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.notification.Notification;

import app.owlcms.audit.AuditActor;
import app.owlcms.audit.AuditOrigin;
import app.owlcms.data.agegroup.AgeGroup;
import app.owlcms.data.agegroup.AgeGroupRepository;
import app.owlcms.data.agegroup.Championship;
import app.owlcms.data.agegroup.ChampionshipRepository;
import app.owlcms.data.account.UserAccount;
import app.owlcms.data.account.UserAccountRepository;
import app.owlcms.data.access.RememberedLoginRepository;
import app.owlcms.data.athlete.Athlete;
import app.owlcms.data.athlete.AthleteRepository;
import app.owlcms.data.athleteSort.RankingConfig;
import app.owlcms.data.coach.Coach;
import app.owlcms.data.coach.CoachRepository;
import app.owlcms.data.competition.Competition;
import app.owlcms.data.competition.CompetitionRepository;
import app.owlcms.data.config.Config;
import app.owlcms.data.config.ConfigRepository;
import app.owlcms.data.export.ChecksummedJsonExport.ChecksummedInputStream;
import app.owlcms.data.group.Group;
import app.owlcms.data.group.GroupRepository;
import app.owlcms.data.jpa.JPAService;
import app.owlcms.data.platform.Platform;
import app.owlcms.data.platform.PlatformRepository;
import app.owlcms.data.records.RecordConfig;
import app.owlcms.data.records.RecordEvent;
import app.owlcms.data.records.RecordRepository;
import app.owlcms.data.technicalofficial.TechnicalOfficial;
import app.owlcms.data.technicalofficial.TechnicalOfficialRepository;
import app.owlcms.data.technicalofficial.TechnicalOfficialsTimetable;
import app.owlcms.data.technicalofficial.TechnicalOfficialsTimetableRepository;
import app.owlcms.i18n.Translator;
import app.owlcms.init.OwlcmsFactory;
import app.owlcms.utils.LoggerUtils;
import app.owlcms.utils.ResourceWalker;
import ch.qos.logback.classic.Logger;

@JsonIgnoreProperties(ignoreUnknown = true)
public class CompetitionData {

	final static Logger logger = (Logger) LoggerFactory.getLogger(CompetitionData.class);
	private List<AgeGroup> ageGroups;
	private List<UserAccount> accounts;
	private List<Athlete> athletes;
	private List<Coach> coaches;
	private List<Championship> championships;
	private Competition competition;
	private Config config;
	private List<Group> groups;
	private List<Platform> platforms;
	private List<RecordEvent> records;
	private RecordConfig recordConfig;
	private List<TechnicalOfficial> technicalOfficials;
	private List<TechnicalOfficialsTimetable> technicalOfficialsTimetable;

	public CompetitionData() {
	}

	private ObjectMapper createExportMapper() {
		return JsonMapper.builder()
		        .addMixIn(Championship.class, StoredChampionshipMixin.class)
		        .build();
	}

	private ObjectMapper createImportMapper() {
		// Jackson 3 defaults FAIL_ON_NULL_FOR_PRIMITIVES to true; Jackson 2 defaulted to false.
		// Restore the lenient behavior so null primitive fields (e.g. ranks) map to their default value.
		return JsonMapper.builder()
		        .configure(DeserializationFeature.FAIL_ON_NULL_FOR_PRIMITIVES, false)
		        .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false)
		        .configure(DeserializationFeature.FAIL_ON_TRAILING_TOKENS, true)
		        .build();
	}

	/** Exports the current database contents; the SHA-256 of the exact bytes is written to the audit log. */
	public ChecksummedInputStream exportData(AuditActor actor, String channel) {
		return exportData(null, null, actor, channel);
	}

	public ChecksummedInputStream exportData(UI ui, Notification notification, AuditActor actor, String channel) {
		if (ui != null) {
			ui.access(() -> notification.open());
		}
		ObjectWriter writerWithDefaultPrettyPrinter = createExportMapper().writerWithDefaultPrettyPrinter();
		try {
			return ChecksummedJsonExport.audited(1, channel, actor, out -> {
				try {
					writerWithDefaultPrettyPrinter.writeValue(out, this.fromDatabase());
				} finally {
					if (ui != null) {
						ui.access(() -> notification.close());
					}
				}
			});
		} catch (IOException e) {
			throw new RuntimeException(e);
		}
	}

	/**
	 * For debugging
	 *
	 * @return
	 */
	public String exportDataAsString() {
		ObjectMapper mapper = createExportMapper();
		ObjectWriter writerWithDefaultPrettyPrinter = mapper.writerWithDefaultPrettyPrinter();
		String serialized;
		try {
			serialized = writerWithDefaultPrettyPrinter.writeValueAsString(this.fromDatabase());
			// System.out.println(serialized);
			return serialized;
		} catch (JacksonException e) {
			throw new RuntimeException(e);
		}
	}

	public CompetitionData fromDatabase() {
		// categories are only serialized nested under their age group; a category with a null age
		// group is dropped from the export while its participations are still written out.
		AthleteRepository.removeBrokenParticipationsAndCategories();
		setAgeGroups(AgeGroupRepository.findAll());
		setAccounts(UserAccountRepository.findAll());
		List<Athlete> allAthletes = AthleteRepository
		        .findAll()
		        .stream()
		        // .findFirst()
		        // .map(Arrays::asList).orElseGet(List::of);
		        .collect(Collectors.toList());

		setAthletes(allAthletes);
		setCoaches(CoachRepository.findAll());
		setGroups(GroupRepository.findAll());
		setPlatforms(PlatformRepository.findAll());
		setConfigForExport(Config.getCurrent());
		setCompetitionForExport(Competition.getCurrent());
		setRecords(RecordRepository.findAll());
		setRecordConfig(RecordConfig.getCurrent());
		// Read championships through the cache (Championship.findAllIncludingTemplate) rather than
		// the per-call DB query in ChampionshipRepository.
		setChampionships(Championship.findAllIncludingTemplate());
		setTechnicalOfficials(TechnicalOfficialRepository.findAll());
		setTechnicalOfficialsTimetable(
			JPAService.runInTransaction(em -> TechnicalOfficialsTimetableRepository.findAll(em)));
		return this;
	}

	@JsonProperty(index = 30)
	public List<AgeGroup> getAgeGroups() {
		return this.ageGroups;
	}

	@JsonProperty(index = 15)
	public List<UserAccount> getAccounts() {
		return this.accounts;
	}

	@JsonProperty(index = 40)
	public List<Athlete> getAthletes() {
		return this.athletes;
	}

	@JsonProperty(index = 45)
	public List<Coach> getCoaches() {
		return this.coaches;
	}

	@JsonProperty(index = 35)
	public List<Championship> getChampionships() {
		return this.championships;
	}

	@JsonProperty(index = 5)
	public Competition getCompetition() {
		return this.competition;
	}

	@JsonProperty(index = 1)
	public Config getConfig() {
		return this.config;
	}

	@JsonProperty(index = 20)
	public List<Group> getGroups() {
		return this.groups;
	}

	@JsonProperty(index = 10)
	public List<Platform> getPlatforms() {
		return this.platforms;
	}

	@JsonProperty(index = 60)
	public RecordConfig getRecordConfig() {
		return this.recordConfig;
	}

	@JsonProperty(index = 50)
	public List<RecordEvent> getRecords() {
		return this.records;
	}

	public CompetitionData importData(InputStream serialized) throws Exception {
		ObjectMapper mapper = createImportMapper();
		CompetitionData newData = mapper.readValue(serialized, CompetitionData.class);
		Championship.assignMissingOrder(newData.getChampionships());
		normalizeTeamPointsPolicies(newData.getChampionships());
		normalizeQualificationTotalPolicies(newData.getChampionships(), newData.getCompetition());
		newData.normalizeImportedCompetitionTemplate();
		RecordConfig.normalizeImportedRecordNames(newData.getRecords(), newData.getRecordConfig());
		newData.setPlatforms(PlatformRepository.canonicalizeImportedPlatforms(newData.getPlatforms(), newData.getGroups()));
		logger.debug("after unmarshall {}", newData.getPlatforms());
		return newData;
	}

	public CompetitionData importDataFromString(String serialized)
	        throws DatabindException, JacksonException {
		ObjectMapper mapper = createImportMapper();
		CompetitionData newData = mapper.readValue(serialized, CompetitionData.class);
		Championship.assignMissingOrder(newData.getChampionships());
		normalizeTeamPointsPolicies(newData.getChampionships());
		normalizeQualificationTotalPolicies(newData.getChampionships(), newData.getCompetition());
		newData.normalizeImportedCompetitionTemplate();
		RecordConfig.normalizeImportedRecordNames(newData.getRecords(), newData.getRecordConfig());
		newData.setPlatforms(PlatformRepository.canonicalizeImportedPlatforms(newData.getPlatforms(), newData.getGroups()));
		// logger.debug("after unmarshall {}", newData.getPlatforms());
		return newData;
	}

	private static void normalizeTeamPointsPolicies(List<Championship> championships) {
		if (championships != null) {
			championships.stream().filter(Objects::nonNull).forEach(Championship::normalizeTeamPointsPolicy);
		}
	}

	private static void normalizeQualificationTotalPolicies(List<Championship> championships,
	        Competition competition) {
		if (championships == null) {
			return;
		}
		boolean requireRanking = competition == null || !competition.isImwa();
		championships.stream().filter(Objects::nonNull)
		        .forEach(championship -> championship.initializeQualificationTotalPolicies(true, requireRanking));
	}

	private void normalizeImportedCompetitionTemplate() {
		if (this.championships == null) {
			return;
		}
		for (Championship championship : this.championships) {
			if (championship.getName() != null
			        && championship.getName().trim().equalsIgnoreCase(Championship.COMPETITION_TEMPLATE_NAME)) {
				championship.setCompetitionTemplate(true);
			}
		}
	}

	public void restore(InputStream inputStream) {
		restore(inputStream, AuditOrigin.system("import"));
	}

	/** @param origin who imported and from where; recorded as the last saver of the replaced settings */
	public void restore(InputStream inputStream, AuditOrigin origin) {
		this.removeAll();
		JPAService.runInTransaction(em -> {
			try {
				Athlete.setSkipValidationsDuringImport(true);
				OwlcmsFactory.resetFOPByName();

				CompetitionData updated = this.importData(inputStream);
				Config config = updated.getConfig();
				
				// all LocalDates and LocalDateTimes will be stored in the database as UTC Date.
				config.setLocalDateTimeUtcNormalized(true);
				
				byte[] blob = config.getLocalZipBlob();
				if (blob != null) {
					logger.info("override zip found {} bytes", blob.length);
				}
				// this writes out the config as well.
				ConfigRepository.replaceForImport(config, origin);
				
				ResourceWalker.setInitializedLocalDir(false);
				ResourceWalker.initLocalDir();

				Locale defaultLocale = config.getDefaultLocale();
				Translator.reset();
				Translator.setForcedLocale(defaultLocale);

				Competition competition = updated.getCompetition();

				for (AgeGroup ag : updated.getAgeGroups()) {
					ag.stamp(origin, null);
					em.persist(ag);
				}

				if (updated.getChampionships() != null) {
					for (Championship c : updated.getChampionships()) {
						// removeAll() cleared the Championship table already, so restore the imported rows directly.
						c.setName(Championship.canonicalizeChampionshipName(c.getName()));
						em.merge(c);
					}
					Championship.reset();
				}

				for (Athlete a : updated.getAthletes()) {
					a.cleanImportedText();
					em.persist(a);
				}

				if (updated.getCoaches() != null) {
					for (Coach coach : updated.getCoaches()) {
						em.persist(coach);
					}
				}

				for (Group g : updated.getGroups()) {
					g.cleanImportedOfficialNames();
					em.merge(g);
				}

				if (updated.getRecords() != null) {
					for (RecordEvent r : updated.getRecords()) {
						r.cleanImportedText();
						em.merge(r);
					}
				}

				if (updated.getPlatforms() != null) {
					for (Platform p : updated.getPlatforms()) {
						em.merge(p);
					}
				}

				if (updated.getAccounts() != null) {
					UserAccountRepository.replaceAll(em, updated.getAccounts());
				}
				RememberedLoginRepository.deleteAll(em);

				if (updated.getRecordConfig() != null) {
					RecordConfig importedRecordConfig = updated.getRecordConfig();
					// the record settings row is not deleted before an import: it is replaced in place
					RecordConfig existing = em.find(RecordConfig.class, importedRecordConfig.getId());
					importedRecordConfig.stamp(origin, existing != null ? existing.getLastSavedAt() : null);
					em.merge(importedRecordConfig);
				}

				if (updated.getTechnicalOfficials() != null) {
					for (TechnicalOfficial p : updated.getTechnicalOfficials()) {
						p.cleanImportedNames();
						em.merge(p);
					}
				}
				
				if (updated.getTechnicalOfficialsTimetable() != null) {
					for (TechnicalOfficialsTimetable t : updated.getTechnicalOfficialsTimetable()) {
						em.merge(t);
					}
				}
				
				competition.stamp(origin, null);
				em.merge(competition);
				em.flush();
			} catch (Exception e) {
				LoggerUtils.logError(logger, e);
				throw new RuntimeException("Import failed: " + e.getMessage(), e);
			} finally {
				Athlete.setSkipValidationsDuringImport(false);

			}
			return null;
		});
		// the account cache may have been refilled with the old accounts before the import committed
		UserAccountRepository.invalidate();
		ChampionshipRepository.reconcileImportedAgeGroups();
		Competition.setCurrent(CompetitionRepository.findAll().stream().findFirst().orElse(null));
		Championship.reset();
		Championship.recomputeParticipantCounts();
		Competition.recomputeAllAthleteRanks();
//		CategoryRepository.resetCodeMap();
//		// register the new FOPs for events and MQTT
//		OwlcmsFactory.initDefaultFOP();

		// set the record order if empty (compensate for issue #766)
		RecordConfig current = RecordConfig.getCurrent();
		current.addMissing(RecordRepository.findAllRecordNames());
	}

	public void setAgeGroups(List<AgeGroup> ageGroups) {
		this.ageGroups = ageGroups;
	}

	public void setAthletes(List<Athlete> athletes) {
		this.athletes = athletes;
	}

	public void setCoaches(List<Coach> coaches) {
		this.coaches = coaches;
	}

	public void setChampionships(List<Championship> championships) {
		this.championships = championships;
	}

	/**
	 * When importing data, set the imported Competition instance as the current instance. This is required because it affects how some objects are processed
	 * (e.g., birth dates).
	 *
	 * @param competition the competition to set
	 */
	public void setCompetition(Competition competition) {
		this.competition = competition;
		Competition.setCurrent(this.competition);
		logger.info("Applied imported Competition settings. useBirthYear={}",
		        Competition.getCurrent().isUseBirthYear());
		// Recompute mustCompute rankings based on imported Competition and age groups
		RankingConfig.updateMustCompute();
	}

	/**
	 * When importing data, set the imported Competition instance as the current instance. This is prudent in case the configuration might affect further
	 * processing.
	 *
	 * @param config the config to set
	 */
	public void setConfig(Config config) {
		this.config = config;
		// import setter (export uses setConfigForExport): the imported settings are in force while the rest is read
		ConfigRepository.replaceForImport(this.getConfig(), AuditOrigin.system("import"));
		logger.info("Applied imported language and system settings.");
	}

	public void setGroups(List<Group> groups) {
		this.groups = groups;
	}

	public void setAccounts(List<UserAccount> accounts) {
		this.accounts = accounts;
	}

	public void setPlatforms(List<Platform> platforms) {
		this.platforms = platforms;
	}

	public void setRecordConfig(RecordConfig recordConfig) {
		this.recordConfig = recordConfig;
	}

	public void setRecords(List<RecordEvent> records) {
		this.records = records;
	}

	private void removeAll() {
		JPAService.runInTransaction(em -> {
			// bulk-deletes athletes, sessions, age groups, platforms, config and competition
			CompetitionRepository.doRemoveAll(em);
			for (Championship c : em.createQuery("select c from Championship c", Championship.class).getResultList()) {
				em.remove(c);
			}
			for (TechnicalOfficial to : em.createQuery("select t from TechnicalOfficial t", TechnicalOfficial.class)
			        .getResultList()) {
				em.remove(to);
			}
			return null;
		});
	}

	/**
	 * @param competition the competition to set
	 */
	private void setCompetitionForExport(Competition competition) {
		this.competition = competition;
	}

	/**
	 *
	 * @param config the config to set
	 */
	private void setConfigForExport(Config config) {
		this.config = config;
	}

	public List<TechnicalOfficial> getTechnicalOfficials() {
		return technicalOfficials;
	}

	public void setTechnicalOfficials(List<TechnicalOfficial> technicalOfficials) {
		logger.info("read {} technical officials",technicalOfficials.size());
		this.technicalOfficials = technicalOfficials;
	}

	@JsonProperty(index = 180)
	public List<TechnicalOfficialsTimetable> getTechnicalOfficialsTimetable() {
		return technicalOfficialsTimetable;
	}

	public void setTechnicalOfficialsTimetable(List<TechnicalOfficialsTimetable> timetable) {
		if (timetable != null) {
			logger.info("read {} timetable entries", timetable.size());
			this.technicalOfficialsTimetable = timetable;
		} else {
			this.technicalOfficialsTimetable = List.of();
		}
	}
}
