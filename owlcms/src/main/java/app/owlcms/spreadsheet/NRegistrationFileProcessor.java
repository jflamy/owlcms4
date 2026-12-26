/*******************************************************************************
 * Copyright © 2009-present Jean-François Lamy
 *
 * Licensed under the Non-Profit Open Software License version 3.0  ("NPOSL-3.0")
 * License text at https://opensource.org/licenses/NPOSL-3.0
 *******************************************************************************/
package app.owlcms.spreadsheet;

import java.io.IOException;
import java.io.InputStream;
import java.text.Normalizer;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.text.MessageFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.LinkedList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Collectors;

import org.apache.commons.lang3.ArrayUtils;
import org.apache.poi.EncryptedDocumentException;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.FormulaEvaluator;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.slf4j.LoggerFactory;

import app.owlcms.audit.AuditContext;
import app.owlcms.components.GroupCategorySelectionMenu.TriConsumer;
import app.owlcms.data.athlete.Athlete;
import app.owlcms.data.athlete.AthleteRepository;
import app.owlcms.data.category.Category;
import app.owlcms.data.category.Participation;
import app.owlcms.audit.AuditOrigin;
import app.owlcms.data.competition.Competition;
import app.owlcms.data.competition.CompetitionRepository;
import app.owlcms.data.config.FeatureSwitch;
import app.owlcms.data.group.Group;
import app.owlcms.data.group.GroupRepository;
import app.owlcms.data.jpa.JPAService;
import app.owlcms.data.platform.Platform;
import app.owlcms.data.platform.PlatformRepository;
import app.owlcms.i18n.Translator;
import app.owlcms.init.OwlcmsFactory;
import app.owlcms.utils.DateTimeUtils;
import app.owlcms.utils.HtmlSanitizer;
import app.owlcms.utils.LoggerUtils;
import ch.qos.logback.classic.Logger;

public class NRegistrationFileProcessor {

	/* some setters must be called in a specific order; */
	private enum DelayedSetter {
		BIRTHDATE, BODYWEIGHT, QUALIFYING_TOTAL, GENDER, CATEGORY
	}

	public enum SessionOptions {
		IGNORE_SESSIONS, UPDATE_OFFICIALS_AND_DESCRIPTION, DELETE_SESSIONS, UPDATE_ADD_SESSIONS
	}

	public enum AthleteOptions {
		IGNORE_ATHLETES, DELETE_ATHLETES, ADD_ATHLETES, UPDATE_ADD_ATHLETES
	}

	Integer[] delayedSetterColumns = new Integer[DelayedSetter.values().length];
	Logger logger = (Logger) LoggerFactory.getLogger(NRegistrationFileProcessor.class);
	// private boolean keepParticipations;
	@SuppressWarnings("unchecked")
	TriConsumer<RAthlete, String, Cell>[] setterForColumn = new TriConsumer[25];
	FormulaEvaluator formulaEvaluator;
	DataFormatter formatter;
	private boolean sbdeFormat;
	private SessionOptions sessionOptions;
	private AthleteOptions athleteOptions;
	private Locale locale;
	private boolean lastImportWasLiveSafe;
	private BirthDateColumn birthDates;
	private boolean birthDatesRejected;

	public NRegistrationFileProcessor(boolean sbdeFormat, Locale locale) {
		this.sbdeFormat = sbdeFormat;
		this.locale = locale != null ? locale : Locale.ENGLISH;
	}

	public void adjustParticipations() {
		// if (!this.keepParticipations) {
		// AthleteRepository.resetParticipations(false, true);
		// }
	}

	@SuppressWarnings("unchecked")
	public int doProcessAthletes(InputStream inputStream, boolean dryRun, Consumer<String> errorConsumer,
	        Runnable displayUpdater) {
		return AuditContext.suppressed(() -> processAthletes(inputStream, dryRun, errorConsumer, displayUpdater));
	}

	private int processAthletes(InputStream inputStream, boolean dryRun, Consumer<String> errorConsumer,
	        Runnable displayUpdater) {
		try (InputStream xlsInputStream = inputStream) {
			inputStream.reset();

			RCompetition c = new RCompetition();
			RCompetition.resetActiveCategories();
			// Don't reset activeGroups here - they should already be populated from doProcessGroups
			// Only reset if activeGroups is empty (single-pass athlete-only upload)
			if (RCompetition.getActiveGroups().isEmpty()) {
				RCompetition.resetActiveGroups();
			}
			if (isDeleteAthletes()) {
				RCompetition.resetAthleteToEligibles();
				RCompetition.resetAthleteToTeams();
				RCompetition.resetAthleteToMixedTeams();
				RCompetition.resetAthleteToRegistration();
			}

			List<RAthlete> athletes = new ArrayList<>();
			try (Workbook workbook = WorkbookFactory.create(xlsInputStream)) {
				this.formulaEvaluator = workbook.getCreationHelper().createFormulaEvaluator();
				this.formatter = new DataFormatter();
				// pass the number of rows to skip
				athletes = readAthletes(workbook, c, errorConsumer, sbdeFormat ? 8 : 0);
			} catch (IOException | EncryptedDocumentException e) {
				errorConsumer.accept(e.getLocalizedMessage());
				LoggerUtils.logError(this.logger, e);
				return 0;
			}
			if (this.birthDatesRejected) {
				return 0;
			}

			String dataProcessedTemplate = Translator.translate("Upload.DataProcessed.Athletes");
			String dataProcessedMsg = MessageFormat.format(dataProcessedTemplate, athletes.size());
			this.logger.info(dataProcessedMsg);
			// also surface in the UI via the supplied consumer/updater
			if (errorConsumer != null) {
				errorConsumer.accept(dataProcessedMsg + "\n");
			}
			if (displayUpdater != null) {
				displayUpdater.run();
			}
			if (dryRun) {
				return athletes.size();
			}

			if (athletes.size() > 0) {
				updateAthletes(errorConsumer, c, athletes);
				appendErrors(displayUpdater, errorConsumer);
			} else {
				// If the caller asked to ignore athletes, don't report this as an error
				if (!isIgnoreAthletes()) {
					errorConsumer.accept(Translator.translate("NoAthletes"));
				}
				displayUpdater.run();
			}
			return athletes.size();
		} catch (Exception e) {
			LoggerUtils.logError(this.logger, e);
		}
		return 0;
	}



	public void resetAthletes() {
		// delete all athletes and sessions (naive version).
		JPAService.runInTransaction(em -> {
			List<Athlete> athletes = AthleteRepository.doFindAll(em);
			for (Athlete a : athletes) {
				em.remove(a);
			}
			em.flush();
			return null;
		});
	}

	public void resetSessions() {
		// remove the athletes from the sessions prior to deleting the sessions.
		// same as using the delete button on a session.
		JPAService.runInTransaction(em -> {
			List<Group> oldSessions = GroupRepository.doFindAll(em);
			for (Group g : oldSessions) {
				GroupRepository.doDelete(g, em);
			}
			em.flush();
			return null;
		});
	}

	/**
	 * Update the athletes present in the database.
	 * 
	 * In the most common SBDE scenarios, the athletes are removed first.
	 * 
	 */
	Map<String, Athlete> priorAthletes = new HashMap<>();
	Map<String, List<Athlete>> priorAthletesByFoldedName = new HashMap<>();

	private void updateAthletes(Consumer<String> errorConsumer, RCompetition c, List<RAthlete> sbdeAthletes) {
		priorAthletes.clear();
		priorAthletesByFoldedName.clear();
		// logger.debug(") step 1 - copy away participations");
		JPAService.runInTransaction(em -> {
			// retrieve existing ids
			AthleteRepository.doFindAll(em).stream()
			        .forEach(a -> {
				        String athleteKey = athleteKey(a);
				        priorAthletes.put(athleteKey, a);
				        String foldedName = accentInsensitiveNameKey(a.getLastName(), a.getRawFirstName());
				        priorAthletesByFoldedName.computeIfAbsent(foldedName, ignored -> new ArrayList<>()).add(a);

				        if (!isOnlyAddAthletes()) {
					        // copy the participation categories away
					        RCompetition.putEligibles(a.getId(), new LinkedHashSet<>(a.getEligibleCategories()));
					        RCompetition.putTeams(a.getId(), a.computeTeams());
							RCompetition.putMixedTeams(a.getId(), a.computeMixedTeams());
						// clear any registration category resolved by a previous import of this JVM run
						RCompetition.putRegistration(a.getId(), null);
					        a.getParticipations().clear();

					        if (isDeleteSessions()) {
						        // reset the group that was cleared.
						        String sessionCode = RCompetition.getSessionCode(a.getId());
						        // logger.debug("+prior session code for {} = {}", a.getFullId(), sessionCode);
						        a.setGroup(RCompetition.activeGroups.get(sessionCode));
						        // logger.debug("+new session for {} = {}", a.getFullId(), a.getGroup());
					        }
				        } else {
					        // logger.debug("skipping prior {}",a.getAbbreviatedName());
				        }

				        em.merge(a);
				        em.flush();
			        });
			return null;
		});

		List<Athlete> toBeMerged = new ArrayList<>(priorAthletes.size());
		// Create the new athletes.
		sbdeAthletes.stream().forEach(r -> {
			Athlete sbdeAthlete = r.getAthlete();
			String athleteKey = athleteKey(sbdeAthlete);

			// Capture eligibles/teams from the SBDE athlete before the updateExistingAthlete
			// path re-keys them to the existing athlete's id (parsed athletes carry their own id).
			LinkedHashSet<Category> sbdeEligibles = RCompetition.getEligibles(sbdeAthlete.getId());
			LinkedHashSet<Category> sbdeTeams = RCompetition.getTeams(sbdeAthlete.getId());
			LinkedHashSet<Category> sbdeMixedTeams = RCompetition.getMixedTeams(sbdeAthlete.getId());
			Category sbdeRegistration = RCompetition.getRegistration(sbdeAthlete.getId());

			Athlete existingAthlete = findPriorAthlete(sbdeAthlete);
			if (existingAthlete != null) {
				if (isUpdateExistingAthletes() || isDeleteAthletes()) {
					existingAthlete.getParticipations().clear();

					// can't happen, mutually exclusive from enclosing conditions, paranoia.
					if (!isOnlyAddAthletes()) {
						updateExistingAthlete(existingAthlete, sbdeAthlete,
						        sbdeEligibles, sbdeTeams, sbdeMixedTeams, sbdeRegistration);
						toBeMerged.add(existingAthlete);
					}
				} else {
					errorConsumer.accept(Translator.translate("Upload.ExistingAthleteIgnored", athleteKey));
					logger.error("Existing Athlete Entry {} {}", athleteKey, existingAthlete.getId());
				}
			} else {
				sbdeAthlete.setCategoryFinished(false);
				toBeMerged.add(sbdeAthlete);
			}
		});
		// logger.debug("( end step 1");

		// logger.debug(") step 2 - updating participations and teams");
		JPAService.runInTransaction(em -> {
			try {
				for (Athlete a : toBeMerged) {
					// logger.debug("merging {} {}", a.getAbbreviatedName(), a.getId());
					em.merge(a);
				}
				em.flush();
			} catch (Exception e) {
				LoggerUtils.stackTrace(e);
				errorConsumer.accept(e.toString());
			}
			return null;
		});
		// logger.debug("( end step 2");

		JPAService.runInTransaction(em -> {
			// logger.debug(") step 3 - database athletes");
			AthleteRepository.findAll().stream().forEach(a2 -> {
				if (isOnlyAddAthletes() && isPriorAthlete(a2)) {
					// logger.debug("skipping prior athlete {}",a2.getAbbreviatedName());
					return;
				}
				LinkedHashSet<Category> eligibles = RCompetition
				        .getAthleteToEligibles()
				        .get(a2.getId());
				LinkedHashSet<Category> teams = RCompetition
				        .getAthleteToTeams()
				        .get(a2.getId());
				LinkedHashSet<Category> mixedTeams = RCompetition
				        .getAthleteToMixedTeams()
				        .get(a2.getId());
				if (teams == null) {
					// logger.debug("no teams for athlete {}", a2.getFullId());
					teams = new LinkedHashSet<Category>();
				}
				if (mixedTeams == null) {
					mixedTeams = new LinkedHashSet<Category>();
				}
				// logger.debug("athlete {} eligibles {}", a2.getId(), eligibles);
				if (eligibles != null) {
					Category resolved = RCompetition.getRegistration(a2.getId());
					Category first = resolved != null ? resolved : eligibles.stream().findFirst().orElse(null);
					a2.setCategory(first);
					a2.setCategoryFinished(false);

					if (!a2.getEligibleCategories().isEmpty()) {
						logger.error("eligibility already set for {}", a2.getShortName());
					} else {
						// logger.debug("setting eligibility {} {}", a2.getShortName(), eligibles);
						a2.setEligibleCategories(eligibles);
					}
					List<Participation> participations2 = a2.getParticipations();
					for (Participation p : participations2) {
						if (teams.contains(p.getCategory())) {
							p.setTeamMember(true);
						} else {
							this.logger.debug("Excluding {} as team member for {}", a2.getShortName(),
							        p.getCategory().getComputedCode());
							p.setTeamMember(false);
						}
						p.setMixedTeamMember(mixedTeams.contains(p.getCategory()));
					}
					// logger.debug("participations {} {}", a2.getShortName(), a2.getParticipations());
					em.merge(a2);
				}
			});
			em.flush();
			// logger.debug(") end step 3");
			return null;
		});
	}

	private boolean isPriorAthlete(Athlete a2) {
		return findPriorAthlete(a2) != null;
	}

	private Athlete findPriorAthlete(Athlete athlete) {
		Athlete exactMatch = priorAthletes.get(athleteKey(athlete));
		if (exactMatch != null) {
			return exactMatch;
		}

		String foldedName = accentInsensitiveNameKey(athlete.getLastName(), athlete.getRawFirstName());
		List<Athlete> nameMatches = priorAthletesByFoldedName.getOrDefault(foldedName, List.of());
		if (nameMatches.size() == 1) {
			return nameMatches.get(0);
		}
		if (nameMatches.size() > 1) {
			List<Athlete> lotMatches = nameMatches.stream()
			        .filter(candidate -> Objects.equals(candidate.getLotNumber(), athlete.getLotNumber()))
			        .toList();
			if (lotMatches.size() == 1) {
				return lotMatches.get(0);
			}
		}
		return null;
	}

	/**
	 * Update the athlete, except for the athlete card information that was signed, which is kept from the current athlete.
	 * 
	 * @param existingAthlete
	 * @param sbdeAthlete
	 */
	private void updateExistingAthlete(Athlete existingAthlete, Athlete sbdeAthlete,
	        LinkedHashSet<Category> sbdeEligibles, LinkedHashSet<Category> sbdeTeams,
	        LinkedHashSet<Category> sbdeMixedTeams, Category sbdeRegistration) {
		// keep the bw, declarations, changes, and actual lifts from the existing athlete
		// must fix participations to point to the existing athlete, not the sbde athlete.
		Athlete.conditionalCopy(existingAthlete, sbdeAthlete, false, false, false);
		// Apply the SBDE eligibles/teams (captured before the null-key was overwritten).
		// If the SBDE carries categories, use them; otherwise preserve the existing ones from step 1.
		if (sbdeEligibles != null) {
			RCompetition.putEligibles(existingAthlete.getId(), sbdeEligibles);
		}
		if (sbdeRegistration != null) {
			RCompetition.putRegistration(existingAthlete.getId(), sbdeRegistration);
		}
		boolean explicitTeams = FeatureSwitch.EXPLICIT_TEAMS.isEffective();
		if (sbdeTeams != null) {
			RCompetition.putTeams(existingAthlete.getId(), sbdeTeams);
		} else if (explicitTeams) {
			RCompetition.putTeams(existingAthlete.getId(), new LinkedHashSet<>());
		}
		if (sbdeMixedTeams != null) {
			RCompetition.putMixedTeams(existingAthlete.getId(), sbdeMixedTeams);
		} else if (explicitTeams) {
			RCompetition.putMixedTeams(existingAthlete.getId(), new LinkedHashSet<>());
		}
	}

	private String athleteKey(Athlete a) {
		return athleteKey(a.getLastName(), a.getRawFirstName(), a.getLotNumber());
	}

	static String athleteKey(String lastName, String firstName, Object lotNumber) {
		return normalizeAthleteKeyPart(lastName) + "_"
		        + normalizeAthleteKeyPart(firstName) + "_"
		        + normalizeAthleteKeyPart(lotNumber);
	}

	static String accentInsensitiveNameKey(String lastName, String firstName) {
		return removeDiacritics(lastName) + "_" + removeDiacritics(firstName);
	}

	private static String removeDiacritics(String value) {
		String normalized = Normalizer.normalize(normalizeAthleteKeyPart(value), Normalizer.Form.NFD);
		return normalized.replaceAll("\\p{M}+", "");
	}

	private static String normalizeAthleteKeyPart(Object value) {
		return value != null ? value.toString().trim().toLowerCase(Locale.ROOT) : "";
	}

	@SuppressWarnings("unused")
	private void updatePlatformsAndSessions(List<RGroup> sessions) {
		Set<String> futurePlatforms = sessions.stream().map(RGroup::getPlatform).filter(p -> (p != null && !p.isBlank()))
		        .collect(Collectors.toSet());

		String defaultPlatformName = OwlcmsFactory.getDefaultFOP().getName();
		if (futurePlatforms.isEmpty()) {
			// keep the current default if no group is linked to a platform.
			futurePlatforms.add(defaultPlatformName);
		}
		this.logger.debug("to be kept if present: {}", futurePlatforms);

		PlatformRepository.deleteUnusedPlatforms(futurePlatforms);
		PlatformRepository.createMissingPlatforms(sessions);

		// recompute the available platforms, unregister the existing FOPs, etc.
		OwlcmsFactory.initDefaultFOP();
		String newDefault = OwlcmsFactory.getDefaultFOP().getName();

		JPAService.runInTransaction(em -> {
			sessions.stream().forEach(g -> {
				String platformName = g.getPlatform();
				Group readGroup = g.getGroup();
				Group existingGroup = GroupRepository.doFindByName(g.getGroupName(), em);
				if (platformName == null || platformName.isBlank()) {
					platformName = newDefault;
				}

				Platform op = PlatformRepository.findByName(platformName);
				if (existingGroup == null) {
					// create a new group
					readGroup.setPlatform(op);
					this.logger.debug("setting platform '{}' for group {}", platformName, g.getGroupName());
					em.merge(readGroup);
				} else {
					// update the existing group
					existingGroup.copyFrom(readGroup);
					existingGroup.setPlatform(op);
					// logger.debug("updating platorm for {} to {}", existingGroup, existingGroup.getPlatform());
					em.merge(existingGroup);
				}
			});
			em.flush();
			return null;
		});

		sessions.stream().forEach(g -> {
			this.logger.debug("group {} weighIn {} competition {}", g.getGroup(), g.getWeighinTime(),
			        g.getCompetitionTime());
		});
	}

	/**
	 * @see app.owlcms.spreadsheet.NRegistrationFileProcessor#appendErrors(java.lang.Runnable, java.util.function.Consumer, net.sf.jxls.reader.XLSReadStatus)
	 */
	private void appendErrors(Runnable displayUpdater, Consumer<String> errorAppender) {
		displayUpdater.run();
	}

	/** Session official names are plain text; tags from the file are removed. */
	private String officialName(Cell cell) {
		return HtmlSanitizer.toPlainText(cellToString(cell));
	}

	private String cellToString(Cell cell) {
		String raw;
		switch (cell.getCellType()) {
			case NUMERIC:
				if (DateUtil.isCellDateFormatted(cell)) {
					// the display format is locale-dependent (e.g. yyyy/mm/dd) and not parseable; use the value
					raw = isoDateTime(cell.getLocalDateTimeCellValue());
				} else {
					raw = this.formatter.formatCellValue(cell);
				}
				break;
			case FORMULA:
				raw = this.formatter.formatCellValue(cell, this.formulaEvaluator);
				break;
			default:
				raw = this.formatter.formatCellValue(cell);
		}
		if (raw == null) {
			return "";
		}
		return raw.trim();
	}

	private static String isoDateTime(LocalDateTime ldt) {
		if (ldt == null) {
			return "";
		}
		return ldt.toLocalTime().equals(LocalTime.MIDNIGHT)
		        ? ldt.toLocalDate().format(DateTimeFormatter.ISO_LOCAL_DATE)
		        : ldt.format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"));
	}

	// Use RGroup as the parsing target — it already wraps a Group and stores string fields
	@FunctionalInterface
	private interface CellSetterRG {
		void set(RGroup g, Cell cell) throws Exception;
	}

	private Map<String, CellSetterRG> groupCanonicalSetterMap;

	private static class AthleteHeaderInfo {
		/**
		 * Holds the setter to apply for a header and optional delayed-setter slot.
		 *
		 * <p>
		 * If {@code delayed} is non-null it identifies which ordered delayed slot (see {@link DelayedSetter}) this header corresponds to; the column index for
		 * that delayed slot is recorded during header parsing and the actual value is applied in a second pass after immediate setters. If {@code delayed} is
		 * {@code null} the setter is invoked immediately while reading the row.
		 */
		final TriConsumer<RAthlete, String, Cell> setter;
		final DelayedSetter delayed;

		AthleteHeaderInfo(TriConsumer<RAthlete, String, Cell> setter, DelayedSetter delayed) {
			this.setter = setter;
			this.delayed = delayed;
		}
	}

	private void addPropertyNamesToBase(Map<String, CellSetterRG> result, Map<String, CellSetterRG> base) {
		Map<String, String> propertyNames = buildPropertyNamesMap();
		for (Map.Entry<String, String> e : propertyNames.entrySet()) {
			String propertyName = e.getKey();
			String canonicalKey = e.getValue();
			CellSetterRG setter = base.get(canonicalKey);
			if (setter != null) {
				result.put(propertyName, setter);
			}
		}
	}

	private Map<String, CellSetterRG> buildGroupSetterMap() {
		Map<String, CellSetterRG> base = new HashMap<>();
		CellSetterRG groupNameSetter = (rg, cell) -> rg.setGroupName(cellToString(cell));
		base.put("Group", groupNameSetter);
		base.put("Session", groupNameSetter);
		base.put("Platform", (rg, cell) -> rg.setPlatform(cellToString(cell)));
		base.put("Group.Description", (rg, cell) -> rg.setDescription(cellToString(cell)));
		base.put("Division.MASTERS", (rg, cell) -> rg.setMasters(cellToString(cell)));
		base.put("Gender.Mixed", (rg, cell) -> rg.setGenderOrder(cellToString(cell)));

		base.put("WeighInTime", (rg, cell) -> {
			// Prefer Excel numeric/formula date values so RGroup.parse expects a numeric serial string.
			try {
				if (cell.getCellType() == CellType.NUMERIC) {
					double v = cell.getNumericCellValue();
					rg.setWeighinTime(Double.toString(v));
					return;
				} else if (cell.getCellType() == CellType.FORMULA && this.formulaEvaluator != null) {
					org.apache.poi.ss.usermodel.CellValue cv = this.formulaEvaluator.evaluate(cell);
					if (cv != null && cv.getCellType() == CellType.NUMERIC) {
						rg.setWeighinTime(Double.toString(cv.getNumberValue()));
						return;
					}
				}
			} catch (Exception e) {
				// fall through to string path
			}
			rg.setWeighinTime(cellToString(cell));
		});
		base.put("StartTime", (rg, cell) -> {
			try {
				if (cell.getCellType() == CellType.NUMERIC) {
					double v = cell.getNumericCellValue();
					rg.setCompetitionTime(Double.toString(v));
					return;
				} else if (cell.getCellType() == CellType.FORMULA && this.formulaEvaluator != null) {
					org.apache.poi.ss.usermodel.CellValue cv = this.formulaEvaluator.evaluate(cell);
					if (cv != null && cv.getCellType() == CellType.NUMERIC) {
						rg.setCompetitionTime(Double.toString(cv.getNumberValue()));
						return;
					}
				}
			} catch (Exception e) {
				// fall through
			}
			rg.setCompetitionTime(cellToString(cell));
		});
		base.put("Weighin1", (rg, cell) -> rg.setWeighInTO1(officialName(cell)));
		base.put("Weighin2", (rg, cell) -> rg.setWeighInTO2(officialName(cell)));

		base.put("Announcer", (rg, cell) -> rg.setAnnouncer(officialName(cell)));
		base.put("Marshall", (rg, cell) -> rg.setMarshall(officialName(cell)));
		base.put("Marshal2", (rg, cell) -> rg.setMarshal2(officialName(cell)));
		base.put("Timekeeper", (rg, cell) -> rg.setTimekeeper(officialName(cell)));
		base.put("TechnicalController", (rg, cell) -> rg.setTechController(officialName(cell)));
		base.put("TechnicalController2", (rg, cell) -> rg.setTechController2(officialName(cell)));
		base.put("TechnicalController3", (rg, cell) -> rg.setTechController3(officialName(cell)));
		base.put("Referee1", (rg, cell) -> rg.setRef1(officialName(cell)));
		base.put("Referee2", (rg, cell) -> rg.setRef2(officialName(cell)));
		base.put("Referee3", (rg, cell) -> rg.setRef3(officialName(cell)));
		base.put("Reserve", (rg, cell) -> rg.setReserve(officialName(cell)));

		base.put("Jury1", (rg, cell) -> rg.setJury1(officialName(cell)));
		base.put("Jury2", (rg, cell) -> rg.setJury2(officialName(cell)));
		base.put("Jury3", (rg, cell) -> rg.setJury3(officialName(cell)));
		base.put("Jury4", (rg, cell) -> rg.setJury4(officialName(cell)));
		base.put("Jury5", (rg, cell) -> rg.setJury5(officialName(cell)));
		base.put("ReserveJury", (rg, cell) -> rg.setReserveJury(officialName(cell)));

		base.put("Doctor", (rg, cell) -> rg.setDoctor(officialName(cell)));
		base.put("Doctor2", (rg, cell) -> rg.setDoctor2(officialName(cell)));
		base.put("Doctor3", (rg, cell) -> rg.setDoctor3(officialName(cell)));

		base.put("CompetitionSecretary", (rg, cell) -> rg.setCompetitionSecretary(officialName(cell)));
		base.put("CompetitionSecretary2", (rg, cell) -> rg.setCompetitionSecretary2(officialName(cell)));
		CellSetterRG competitionDirectorSetter = (rg, cell) -> rg.setCompetitionDirector(officialName(cell));
		base.put("CompetitionDirector", competitionDirectorSetter);
		base.put("AccreditationRole.COMPETITION_DIRECTOR", competitionDirectorSetter);
		base.put("TIS1", (rg, cell) -> rg.setTis1(officialName(cell)));
		base.put("TIS2", (rg, cell) -> rg.setTis2(officialName(cell)));
		base.put("CJ_BreakDuration", (rg, cell) -> rg.setCleanJerkBreakDuration(cellToString(cell)));

		Map<String, CellSetterRG> result = new HashMap<>();
		addPropertyNamesToBase(result, base);
		for (Map.Entry<String, CellSetterRG> e : base.entrySet()) {
			String key = e.getKey();
			CellSetterRG setter = e.getValue();
			// Register translations as valid header names (not the canonical key itself).
			// translateNoOverrideOrElseNull uses the locale captured by the UI before the upload callback.
			try {
				// current locale translation
				String tCurrent = Translator.translateNoOverrideOrElseNull(key, this.locale);
				if (tCurrent != null && !tCurrent.isBlank()) {
					result.putIfAbsent(tCurrent.trim().toLowerCase(), setter);
				}
			} catch (Exception ex) {
				// ignore translation failures
			}
			// Also register English translation so spreadsheets in English are accepted
			// even when the system language is not English.
			try {
				String tEng = Translator.translateNoOverrideOrElseNull(key, Locale.ENGLISH);
				if (tEng != null && !tEng.isBlank()) {
					result.putIfAbsent(tEng.trim().toLowerCase(), setter);
				}
			} catch (Exception ex) {
				// ignore
			}
		}
		// // Practical fallback: register a few common canonical English keys directly
		// // so spreadsheets that use the legacy canonical names are accepted even if
		// // translations are missing. Keys are stored lowercased to match lookup.
		// String[] explicitFallbacks = new String[] { "TimeKeeper", "Masters" };
		// for (String fk : explicitFallbacks) {
		// 	CellSetterRG s = base.get(fk);
		// 	if (s != null) {
		// 		result.putIfAbsent(fk.trim().toLowerCase(), s);
		// 	}
		// }
		groupCanonicalSetterMap = new HashMap<>();
		for (Map.Entry<String, CellSetterRG> entry : base.entrySet()) {
			String key = entry.getKey();
			if (key != null) {
				String keyLower = key.trim().toLowerCase();
				groupCanonicalSetterMap.put(keyLower, entry.getValue());
			}
		}
		return result;
	}

	/**
	 * Build a map of property names to canonical keys.
	 * Property names are the names used in generated Excel files (e.g., "sessionName", "jury1", etc.)
	 * Canonical keys are the English system keys (e.g., "Group", "Jury1", etc.)
	 * 
	 * @return Map<String, String> mapping property names to their canonical keys
	 */
	private Map<String, String> buildPropertyNamesMap() {
		Map<String, String> result = new HashMap<>();
		// Session/Group properties
		result.put("groupname", "Group");
		result.put("sessionname", "Group");  // Alias to groupname
		result.put("platform", "Platform");
		result.put("description", "Group.Description");
		result.put("masters", "Division.MASTERS");
		result.put("genderorder", "Gender.Mixed");
		result.put("weighintime", "WeighInTime");
		result.put("competitiontime", "StartTime");
		result.put("announcer", "Announcer");
		result.put("marshall", "Marshall");
		result.put("marshal2", "Marshal2");
		result.put("timekeeper", "Timekeeper");
		result.put("timekeeper2", "Timekeeper");  // Treat as second timekeeper → Timekeeper
		result.put("techcontroller", "TechnicalController");
		result.put("techcontroller2", "TechnicalController2");
		result.put("techcontroller3", "TechnicalController3");
		result.put("technicalcontroller3", "TechnicalController3");
		// Referee mappings: ref1 (first), ref2 (centre), ref3 (second)
		result.put("ref1", "Referee1");
		result.put("ref2", "Referee2");
		result.put("ref3", "Referee3");
		result.put("reserve", "Reserve");
		result.put("jury1", "Jury1");
		result.put("jury2", "Jury2");
		result.put("jury3", "Jury3");
		result.put("jury4", "Jury4");
		result.put("jury5", "Jury5");
		result.put("reservejury", "ReserveJury");
		result.put("doctor", "Doctor");
		result.put("doctor2", "Doctor2");
		result.put("doctor3", "Doctor3");
		result.put("competitionsecretary", "CompetitionSecretary");
		result.put("competitionsecretary2", "CompetitionSecretary2");
		result.put("competitiondirector", "CompetitionDirector");
		result.put("tis1", "TIS1");
		result.put("tis2", "TIS2");
		result.put("cleanjerkbreakduration", "CJ_BreakDuration");
		return result;
	}

	private Map<String, AthleteHeaderInfo> buildAthleteSetterMap() {
		logger.debug("Building athlete setter map for locale: {}", this.locale);
		Map<String, AthleteHeaderInfo> base = new HashMap<>();
		// simple setters
		base.put("Membership", new AthleteHeaderInfo((a, s, c) -> a.setMembership(s), null));
		base.put("Card.lotNumber", new AthleteHeaderInfo((a, s, c) -> a.setLotNumber(s), null));
		base.put("LastName", new AthleteHeaderInfo((a, s, c) -> a.setLastName(s), null));
		base.put("FirstName", new AthleteHeaderInfo((a, s, c) -> a.setFirstName(s), null));
		base.put("PreferredLastName", new AthleteHeaderInfo((a, s, c) -> a.setPreferredLastName(s), null));
		base.put("PreferredFirstName", new AthleteHeaderInfo((a, s, c) -> a.setPreferredFirstName(s), null));
		base.put("SpeakerNotes", new AthleteHeaderInfo((a, s, c) -> a.setSpeakerNotes(s), null));
		base.put("Scoreboard.Team", new AthleteHeaderInfo((a, s, c) -> a.setTeam(s), null));
		base.put("Registration.birth", new AthleteHeaderInfo((a, s, c) -> {
			try {
				a.setFullBirthDate(s);
			} catch (Exception e) {
				throw new IllegalArgumentException(e.getMessage());
			}
		}, DelayedSetter.BIRTHDATE));
		base.put("M/F", new AthleteHeaderInfo((a, s, c) -> {
			if (s != null && s.length() > 0)
				s = s.substring(0, 1).toUpperCase();
			a.setGender(s);
		}, DelayedSetter.GENDER));
		base.put("Card.category", new AthleteHeaderInfo((a, s, c) -> {
			try {
				a.setCategory(s);
			} catch (Exception e) {
				throw new IllegalArgumentException(e.getMessage());
			}
		}, DelayedSetter.CATEGORY));
		base.put("Scoreboard.BodyWeight", new AthleteHeaderInfo((a, s, c) -> {
			if (s == null || s.isBlank())
				return;
			double d = Double.parseDouble(s);
			a.setBodyWeight(d);
		}, DelayedSetter.BODYWEIGHT));
		base.put("Results.Snatch Results.Declaration_abbrev", new AthleteHeaderInfo((a, s, c) -> a.setSnatch1Declaration(s), null));
		base.put("Results.CJ_abbrev Results.Declaration_abbrev", new AthleteHeaderInfo((a, s, c) -> a.setCleanJerk1Declaration(s), null));
		base.put("Group", new AthleteHeaderInfo((a, s, c) -> {
			try {
				a.setGroup(s);
			} catch (Exception e) {
				throw new IllegalArgumentException(e.getMessage());
			}
		}, null));
		base.put("Card.entryTotal", new AthleteHeaderInfo((a, s, c) -> {
			if (s != null && !s.isBlank())
				a.setQualifyingTotal(Integer.parseInt(s));
		}, DelayedSetter.QUALIFYING_TOTAL));
		base.put("Coach", new AthleteHeaderInfo((a, s, c) -> a.setCoach(s), null));
		base.put("Custom1.Title", new AthleteHeaderInfo((a, s, c) -> a.setCustom1(s), null));
		base.put("Custom2.Title", new AthleteHeaderInfo((a, s, c) -> a.setCustom2(s), null));
		base.put("Athlete.Extra.Title", new AthleteHeaderInfo((a, s, c) -> a.setExtraJson(s), null));
		base.put("Registration.FederationCodesShort", new AthleteHeaderInfo((a, s, c) -> a.setFederationCodes(s), null));
		base.put("PersonalBestSnatch", new AthleteHeaderInfo((a, s, c) -> a.setPersonalBestSnatch(s), null));
		base.put("PersonalBestCleanJerk", new AthleteHeaderInfo((a, s, c) -> a.setPersonalBestCleanJerk(s), null));
		base.put("PersonalBestTotal", new AthleteHeaderInfo((a, s, c) -> a.setPersonalBestTotal(s), null));
		base.put("SubCategory", new AthleteHeaderInfo((a, s, c) -> a.setSubCategory(s), null));
		base.put("ComputedWeightClass", new AthleteHeaderInfo((a, s, c) -> {
			/* noop */ }, null));
		base.put("Competition.Invited/Extra", new AthleteHeaderInfo((a, s, c) -> a.setInvited(s != null && s.trim().toLowerCase().equals("true")), null));

		Map<String, AthleteHeaderInfo> result = new HashMap<>();
		for (Map.Entry<String, AthleteHeaderInfo> e : base.entrySet()) {
			String key = e.getKey();
			AthleteHeaderInfo info = e.getValue();
			// translate in current locale and in English, register both.
			// translateNoOverrideOrElseNull uses the locale captured by the UI before the upload callback.
			// For multi-word keys (space-separated parts), only register the combined result when ALL parts translate.
			try {
				String tCurrent = null;
				if (key.contains(" ")) {
					String[] parts = key.split(" ");
					StringBuilder sb = new StringBuilder();
					boolean allOk = true;
					for (String part : parts) {
						String translated = Translator.translateNoOverrideOrElseNull(part, this.locale);
						if (translated != null && !translated.isBlank()) {
							sb.append(translated).append(" ");
						} else {
							allOk = false;
							break;
						}
					}
					tCurrent = allOk ? sb.toString().trim() : null;
				} else {
					tCurrent = Translator.translateNoOverrideOrElseNull(key, this.locale);
				}
				if (tCurrent != null && !tCurrent.isBlank()) {
					logger.debug("Athlete header: '{}' -> current locale '{}' (lowercase: '{}')", key, tCurrent, tCurrent.trim().toLowerCase());
					result.putIfAbsent(tCurrent.trim().toLowerCase(), info);
				}
			} catch (Exception ex) {
				logger./**/warn("Failed to translate athlete header '{}': {}", key, ex.getMessage());
			}
			// Also register English translation so spreadsheets in English are accepted
			// even when the system language is not English.
			try {
				String tEng = null;
				if (key.contains(" ")) {
					String[] parts = key.split(" ");
					StringBuilder sb = new StringBuilder();
					boolean allOk = true;
					for (String part : parts) {
						String translated = Translator.translateNoOverrideOrElseNull(part, Locale.ENGLISH);
						if (translated != null && !translated.isBlank()) {
							sb.append(translated).append(" ");
						} else {
							allOk = false;
							break;
						}
					}
					tEng = allOk ? sb.toString().trim() : null;
				} else {
					tEng = Translator.translateNoOverrideOrElseNull(key, Locale.ENGLISH);
				}
				if (tEng != null && !tEng.isBlank()) {
					logger.debug("Athlete header: '{}' -> English '{}' (lowercase: '{}')", key, tEng, tEng.trim().toLowerCase());
					result.putIfAbsent(tEng.trim().toLowerCase(), info);
				}
			} catch (Exception ex) {
				logger./**/warn("Failed to translate athlete header '{}' to English: {}", key, ex.getMessage());
			}
		}
		result.put("extra", base.get("Athlete.Extra.Title"));
		return result;
	}

	private CellSetterRG[] createGroupSetterTableFromHeaderRow(Row headerRow, List<String> errors) {
		Map<String, CellSetterRG> groupSetterMap = buildGroupSetterMap();
		List<CellSetterRG> setters = new ArrayList<>();
		for (int i = 0; i < headerRow.getLastCellNum(); i++) {
			Cell cell = headerRow.getCell(i);
			if (cell == null) {
				break;
			}
			// Require a STRING cell with non-empty trimmed content; stop at any
			// blank/non-string/whitespace-only header cell.
			if (cell.getCellType() != CellType.STRING) {
				break;
			}
			String raw = cell.getStringCellValue();
			if (raw == null || raw.trim().isEmpty()) {
				break;
			}
			String headerValue = raw.trim().toLowerCase();
			CellSetterRG setter = groupSetterMap.get(headerValue);
			if (setter != null) {
				logger.debug("Mapped group header '{}' to setter", headerValue);
			} else {
				// Try mapping property name to canonical key, then look up canonical key in setter map
				Map<String, String> propertyNamesMap = buildPropertyNamesMap();
				String canonicalKey = propertyNamesMap.get(headerValue);
				if (canonicalKey != null) {
					String canonicalKeyLower = canonicalKey.toLowerCase();
					if (groupCanonicalSetterMap != null) {
						setter = groupCanonicalSetterMap.get(canonicalKeyLower);
						if (setter != null) {
							logger.debug("Mapped property name '{}' to canonical key '{}' to setter", headerValue, canonicalKey);
						}
					}
				}
				if (setter == null) {
					logger.debug("No setter found for group header '{}'", headerValue);
					// append a newline so each error appears on its own line when displayed
					errors.add(MessageFormat.format(
					        Translator.translate("Registration.UnknownColumnIgnored"),
					        headerValue, cell.getSheet().getSheetName(), cell.getAddress()) + "\n");
					setter = (rg, c) -> {
						/* noop */ };
				}
			}
			setters.add(setter);
		}
		return setters.toArray(new CellSetterRG[0]);
	}



	/**
	 * Check whether a header cell or header text matches the given canonical key's translation. The canonical key itself is not expected to be in the sheet;
	 * the routine compares the cell text against the current-locale translation and the explicit English translation.
	 */
	private boolean headerMatches(Cell headerCell, String canonicalKey) {
		if (headerCell == null) {
			return false;
		}
		String value = cellToString(headerCell);
		return headerMatches(value, canonicalKey);
	}

	private boolean headerMatches(String valueRead, String canonicalKey) {
		if (valueRead == null) {
			return false;
		}
		String trimmed = valueRead.trim();
		try {
			String tCurrent = Translator.translateNoOverrideOrElseNull(canonicalKey, this.locale);
			if (tCurrent != null && !tCurrent.isBlank() && trimmed.equalsIgnoreCase(tCurrent.trim())) {
				return true;
			}
		} catch (Exception ex) {
			// ignore translation errors
		}
		try {
			String tEng = Translator.translateNoOverrideOrElseNull(canonicalKey, Locale.ENGLISH);
			if (tEng != null && !tEng.isBlank() && trimmed.equalsIgnoreCase(tEng.trim())) {
				return true;
			}
		} catch (Exception ex) {
			// ignore
		}
		// Fallback: compare normalized forms (remove non-alphanumerics, collapse spaces, lowercase)
		try {
			String tCurrent = Translator.translateNoOverrideOrElseNull(canonicalKey, this.locale);
			String tEng = Translator.translateNoOverrideOrElseNull(canonicalKey, Locale.ENGLISH);
			String normRead = normalizeHeader(trimmed);
			if (tCurrent != null && !tCurrent.isBlank() && normalizeHeader(tCurrent).equals(normRead))
				return true;
			if (tEng != null && !tEng.isBlank() && normalizeHeader(tEng).equals(normRead))
				return true;
		} catch (Exception ex) {
			// ignore
		}
		return false;
	}

	/**
	 * Normalize header text for more permissive matching: remove non-alphanumeric characters, replace multiple whitespace with single space, trim, and
	 * lowercase.
	 */
	private String normalizeHeader(String s) {
		if (s == null)
			return "";
		// Replace NBSP and other unicode spaces, then remove non-alphanumeric (keep letters and digits),
		// but preserve spaces so word boundaries remain. Collapse multi-space and lowercase.
		String cleaned = s.replaceAll("\\u00A0", " ");
		cleaned = cleaned.replaceAll("[^\\p{Alnum}\\s]", " ");
		cleaned = cleaned.replaceAll("\\s+", " ");
		return cleaned.trim().toLowerCase();
	}

	private void processException(RAthlete a, String s, Cell c, Exception e, Consumer<String> errorConsumer) {
		// Build the human-friendly message sent to the UI/error consumer
		String uiMsg = c.getAddress() + " " + e.getLocalizedMessage();
		if (errorConsumer != null) {
			errorConsumer.accept(uiMsg+ System.lineSeparator());
		}
		// Also log the same message (with context) and include the exception so it appears in logs
		this.logger.error(uiMsg);
		//LoggerUtils.logError(logger, e, true);
	}

	private boolean isBlankValue(String value) {
		return value == null || value.isBlank();
	}

	private boolean isNumericCategoryOnly(String categoryValue) {
		return categoryValue != null && categoryValue.trim().matches("\\d+");
	}

	private void reportCellError(Cell cell, String message, Consumer<String> errorConsumer) {
		if (cell == null || message == null || message.isBlank()) {
			return;
		}
		processException(null, null, cell, new IllegalArgumentException(message), errorConsumer);
	}

	// ... header row detection removed; SBDE uses fixed header row at index 1 when Session is in A2

	/**
	 * First step of an athlete import: refuses a sheet whose birth dates are unusable, then, if the option asks for it,
	 * deletes the existing athletes. Nothing is deleted when the sheet is refused.
	 *
	 * @param checkAthletes false when the file is not used for athletes (sessions only)
	 * @return false after reporting to errorConsumer if the sheet was refused and nothing was changed
	 */
	public boolean prepareAthleteImport(InputStream inputStream, boolean checkAthletes,
	        Consumer<String> errorConsumer) {
		if (!validateAthleteImport(inputStream, checkAthletes, errorConsumer)) {
			return false;
		}
		applyPreparedAthleteImport();
		return true;
	}

	/** Validate athlete rows without mutating competition data. */
	public boolean validateAthleteImport(InputStream inputStream, boolean checkAthletes,
	        Consumer<String> errorConsumer) {
		return !checkAthletes || checkBirthDates(inputStream, errorConsumer);
	}

	/** Apply the destructive athlete preparation after the final import latch check. */
	public void applyPreparedAthleteImport() {
		if (isDeleteAthletes()) {
			resetAthletes();
		}
	}

	/**
	 * Checks the birth dates of the athlete sheet without importing anything, so that a sheet with unusable birth dates
	 * can be refused before the database is touched. See compliance/030-BIRTHDATE_LENIENT_PARSE.md.
	 *
	 * @return true if the athletes can be read, false after reporting the problems to errorConsumer.
	 */
	public boolean checkBirthDates(InputStream inputStream, Consumer<String> errorConsumer) {
		if (isIgnoreAthletes()) {
			return true;
		}
		try {
			inputStream.reset();
			try (Workbook workbook = WorkbookFactory.create(inputStream)) {
				this.formulaEvaluator = workbook.getCreationHelper().createFormulaEvaluator();
				this.formatter = new DataFormatter();
				Sheet sheet = workbook.getSheetAt(0);
				int rowsToSkip = this.sbdeFormat ? 8 : 0;
				Row header = null;
				for (Row candidate : sheet) {
					if (candidate.getRowNum() >= rowsToSkip) {
						header = candidate;
						break;
					}
				}
				if (header == null) {
					return true;
				}
				Map<String, AthleteHeaderInfo> athleteSetterMap = buildAthleteSetterMap();
				Integer birthColumn = null;
				int stopColumn = Math.max(header.getLastCellNum(), 0);
				for (int col = 0; col < Math.max(header.getLastCellNum(), 0); col++) {
					Cell cell = header.getCell(col);
					if (cell == null || cell.getCellType() != CellType.STRING || cell.getStringCellValue().isBlank()) {
						stopColumn = col;
						break;
					}
					AthleteHeaderInfo info = athleteSetterMap.get(cell.getStringCellValue().trim().toLowerCase());
					if (info != null && info.delayed == DelayedSetter.BIRTHDATE) {
						birthColumn = col;
					}
				}
				if (birthColumn == null || birthColumn >= stopColumn) {
					return true;
				}
				BirthDateColumn column = scanBirthDates(sheet, header.getRowNum(), birthColumn, stopColumn);
				if (column.hasProblems()) {
					reportBirthDateProblems(column, errorConsumer);
					return false;
				}
				return true;
			}
		} catch (IOException | EncryptedDocumentException e) {
			LoggerUtils.logError(this.logger, e);
			return true;
		}
	}

	/** Collects the birth dates below the header row, up to the first empty row, as readAthletes does. */
	private BirthDateColumn scanBirthDates(Sheet sheet, int headerRowNum, int birthColumn, int stopColumn) {
		BirthDateColumn column = new BirthDateColumn(this.locale);
		for (Row row : sheet) {
			if (row.getRowNum() <= headerRowNum) {
				continue;
			}
			boolean empty = true;
			for (int col = 0; col < stopColumn && empty; col++) {
				Cell cell = row.getCell(col);
				empty = cell == null || cellToString(cell).isBlank();
			}
			if (empty) {
				break;
			}
			Cell birth = row.getCell(birthColumn);
			if (birth != null) {
				column.add(birth.getAddress().formatAsString(), cellToString(birth));
			}
		}
		return column;
	}

	private void reportBirthDateProblems(BirthDateColumn column, Consumer<String> errorConsumer) {
		if (errorConsumer == null) {
			return;
		}
		for (BirthDateColumn.Problem problem : column.problems()) {
			String message = switch (problem.kind()) {
				case TWO_DIGIT_YEAR -> problem.address() + " "
				        + Translator.translate("Upload.BirthDate.TwoDigitYear", problem.text());
				case INVALID -> problem.address() + " "
				        + Translator.translate("Upload.BirthDate.Invalid", problem.text());
				case CONFLICTING_ORDER -> Translator.translate("Upload.BirthDate.ConflictingOrder",
				        problem.text(), problem.address(), problem.otherText(), problem.otherAddress());
			};
			errorConsumer.accept(message + System.lineSeparator());
		}
		errorConsumer.accept(Translator.translate("Upload.BirthDate.Rejected") + System.lineSeparator());
	}

	private List<RAthlete> readAthletes(Workbook workbook, RCompetition rComp, Consumer<String> errorConsumer, int rowsToSkip) {
		this.birthDates = null;
		this.birthDatesRejected = false;
		if (isIgnoreAthletes()) {
			return List.of();
		}
		Sheet sheet = workbook.getSheetAt(0);
		Iterator<Row> rowIterator = sheet.rowIterator();
		List<RAthlete> athletes = new LinkedList<>();
		int iRow = 0;
		int athleteHeaderStopColumn = Integer.MAX_VALUE;

		rows: while (rowIterator.hasNext()) {
			int iColumn = 0;
			Row row = rowIterator.next();
			try {
				Cell first = row.getCell(0);
				String firstVal = first == null ? "<null>" : cellToString(first);
				this.logger.debug("readAthletes: rowsToSkip={} rowIndex={} firstCell='{}'", rowsToSkip, iRow, firstVal);
			} catch (Exception ex) {
				this.logger.debug("readAthletes: rowsToSkip={} rowIndex={} firstCell=<error>", rowsToSkip, iRow);
			}
			if (iRow < rowsToSkip) {
				iRow++;
				continue;
			}
			if (iRow == rowsToSkip) {
				Map<String, AthleteHeaderInfo> athleteSetterMap = buildAthleteSetterMap();
				int lastCol = row.getLastCellNum() <= 0 ? 0 : row.getLastCellNum();
				if (lastCol > this.setterForColumn.length) {
					this.setterForColumn = Arrays.copyOf(this.setterForColumn, lastCol);
				}
				List<AthleteHeaderInfo> orderedAthleteHeaderInfo = new ArrayList<>();
				for (iColumn = 0; iColumn < lastCol; iColumn++) {
					Cell cell = row.getCell(iColumn);
					if (cell == null) {
						athleteHeaderStopColumn = iColumn;
						orderedAthleteHeaderInfo.add(null);
						break;
					}
					if (cell.getCellType() != CellType.STRING) {
						athleteHeaderStopColumn = iColumn;
						orderedAthleteHeaderInfo.add(null);
						break;
					}
					String cellValue = cell.getStringCellValue();
					if (cellValue == null || cellValue.trim().isEmpty()) {
						athleteHeaderStopColumn = iColumn;
						orderedAthleteHeaderInfo.add(null);
						break;
					}
					String trimmedCellValue = cellValue.trim();
					String lookupKey = trimmedCellValue.toLowerCase();
					logger.debug("Looking up athlete header '{}' (lowercase: '{}') in setter map", trimmedCellValue, lookupKey);
					AthleteHeaderInfo info = athleteSetterMap.get(lookupKey);
					if (info == null) {
						logger.error("No setter found for athlete header '{}' (tried lowercase: '{}')", trimmedCellValue, lookupKey);
					}
					orderedAthleteHeaderInfo.add(info);
					if (info != null) {
						this.setterForColumn[iColumn] = (a, s, c) -> {
							try {
								info.setter.accept(a, s, c);
							} catch (RuntimeException rex) {
								processException(a, s, c, rex.getCause() == null ? rex : (Exception) rex.getCause(), errorConsumer);
							}
						};
						if (info.delayed != null) {
							this.delayedSetterColumns[info.delayed.ordinal()] = iColumn;
						}
					} else {
						String msg = Translator.translate("Registration.UnknownColumnHeader", trimmedCellValue) + " " + trimmedCellValue;
						if (errorConsumer != null) {
							errorConsumer.accept(msg);
						}
						this.logger./**/warn("Unknown header: {} (sheet={} row={})", trimmedCellValue, row.getSheet().getSheetName(), iRow);
					}
				}
				if (athleteHeaderStopColumn == Integer.MAX_VALUE) {
					athleteHeaderStopColumn = lastCol;
				}
				Integer birthColumn = this.delayedSetterColumns[DelayedSetter.BIRTHDATE.ordinal()];
				if (birthColumn != null && birthColumn < athleteHeaderStopColumn) {
					this.birthDates = scanBirthDates(sheet, row.getRowNum(), birthColumn, athleteHeaderStopColumn);
					if (this.birthDates.hasProblems()) {
						reportBirthDateProblems(this.birthDates, errorConsumer);
						this.birthDatesRejected = true;
						return List.of();
					}
					if (this.birthDates.isOrderAssumed() && errorConsumer != null) {
						errorConsumer.accept(Translator.translate("Upload.BirthDate.AssumedOrder",
						        this.birthDates.order() == BirthDateColumn.Order.MDY ? "mm/dd/yyyy" : "dd/mm/yyyy")
						        + System.lineSeparator());
					}
				}
				try {
					AthleteHeaderInfo[] orderedHeaderTable = orderedAthleteHeaderInfo.toArray(new AthleteHeaderInfo[0]);
					this.logger.debug("readAthletes: ordered athlete header table size={} (columns 0..{})", orderedHeaderTable.length, athleteHeaderStopColumn - 1);
					for (int idx = 0; idx < orderedHeaderTable.length; idx++) {
						Cell hcCell = row.getCell(idx);
						String headerText = hcCell == null ? "<null>" : cellToString(hcCell);
						AthleteHeaderInfo ahi = orderedHeaderTable[idx];
						if (ahi == null) {
							this.logger.debug("  [{}] '{}' -> <no setter>", idx, headerText);
						} else {
							this.logger.debug("  [{}] '{}' -> setter present delayed={}", idx, headerText, ahi.delayed);
						}
					}
				} catch (Exception ex) {
					this.logger.debug("readAthletes: failed to log ordered header table", ex);
				}
				// Log header discovery for debugging: header row index, stop column, and a preview
				try {
					StringBuilder headersPreview = new StringBuilder();
					for (int hc = 0; hc < athleteHeaderStopColumn; hc++) {
						Cell hcCell = row.getCell(hc);
						String v = hcCell == null ? "<null>" : cellToString(hcCell);
						if (hc > 0) {
							headersPreview.append(" | ");
						}
						headersPreview.append(v);
					}
					this.logger.debug("readAthletes: headerFound rowIndex={} stopCol={} headers={}", iRow, athleteHeaderStopColumn, headersPreview.toString());
				} catch (Exception ex) {
					this.logger.debug("readAthletes: headerFound rowIndex={} stopCol={} headers=<error>", iRow, athleteHeaderStopColumn);
				}
				// move to next row
				iRow++;
				continue;
			} else {
				// process the values
				RAthlete ra = new RAthlete();
				Iterator<Cell> cellIterator = row.cellIterator();

				// first pass, memorize cell values for setters that need to be called in a specific order
				// setters that can be called immediately are invoked in this pass
				String[] delayedSetterValues = new String[DelayedSetter.values().length];
				Cell[] delayedSetterCells = new Cell[DelayedSetter.values().length];

				boolean curRowEmpty = true;
				while (cellIterator.hasNext()) {
					Cell cell = cellIterator.next();
					String cellValue = cellToString(cell);
					String trim = cellValue.trim();
					if (trim.isBlank()) {
						continue;
					}

					iColumn = cell.getColumnIndex();

					// Stop reading cells in this row when we've reached the first column
					// beyond the header (the first empty header column).
					if (iColumn >= athleteHeaderStopColumn) {
						break;
					}
					curRowEmpty = false;
					int delayedOrder = ArrayUtils.indexOf(this.delayedSetterColumns, iColumn);

					// If this column index has no header-mapped setter and is not a delayed setter,
					// treat it as the first empty header and stop processing further cells in this row.
					if ((iColumn >= this.setterForColumn.length || this.setterForColumn[iColumn] == null)
					        && delayedOrder < 0) {
						break;
					}

					if (delayedOrder < 0) {
						if (iColumn < this.setterForColumn.length && this.setterForColumn[iColumn] != null
						        && cell != null) {
							this.logger.debug("setting column {} {}", iColumn, cell.getAddress());
							try {
								this.setterForColumn[iColumn].accept(ra, cellValue.trim(), cell);
								this.logger.debug("applied setter for col {} value='{}'", iColumn, cellValue.trim());
							} catch (Exception e) {
								processException(ra, cellValue.trim(), cell, e, errorConsumer);
							}
						}
					} else {
						delayedSetterValues[delayedOrder] = cellValue.trim();
						delayedSetterCells[delayedOrder] = cell;
					}
				}
				if (curRowEmpty) {
					this.logger.debug("readAthletes: stopping at empty rowIndex={}", iRow);
					break rows;
				}

				for (int delayedOrder = 0; delayedOrder < DelayedSetter.values().length; delayedOrder++) {
					Integer setterColumn = this.delayedSetterColumns[delayedOrder];
					if (setterColumn != null && setterColumn < athleteHeaderStopColumn
					        && delayedSetterCells[delayedOrder] == null) {
						Cell delayedCell = row.getCell(setterColumn, Row.MissingCellPolicy.CREATE_NULL_AS_BLANK);
						delayedSetterCells[delayedOrder] = delayedCell;
						delayedSetterValues[delayedOrder] = cellToString(delayedCell).trim();
					}
				}

				String categoryValue = delayedSetterValues[DelayedSetter.CATEGORY.ordinal()];
				boolean categoryBlank = isBlankValue(categoryValue);
				boolean numericCategoryOnly = isNumericCategoryOnly(categoryValue);
				boolean genderMissing = isBlankValue(delayedSetterValues[DelayedSetter.GENDER.ordinal()]);
				boolean birthDateMissing = isBlankValue(delayedSetterValues[DelayedSetter.BIRTHDATE.ordinal()]);
				boolean bodyWeightMissing = isBlankValue(delayedSetterValues[DelayedSetter.BODYWEIGHT.ordinal()]);
				boolean canAutoAssignBlankCategory = !genderMissing && !birthDateMissing && !bodyWeightMissing;

				if (categoryBlank && !canAutoAssignBlankCategory) {
					reportCellError(delayedSetterCells[DelayedSetter.CATEGORY.ordinal()],
					        Translator.translate("Upload.CannotDetermineRegistrationCategory"), errorConsumer);
				}
				if (genderMissing) {
					reportCellError(delayedSetterCells[DelayedSetter.GENDER.ordinal()],
					        Translator.translate("Upload.MissingGender"), errorConsumer);
				}
				if ((categoryBlank || numericCategoryOnly) && birthDateMissing) {
					reportCellError(delayedSetterCells[DelayedSetter.BIRTHDATE.ordinal()],
					        Translator.translate("Upload.MissingBirthDate"), errorConsumer);
				}
				if (categoryBlank && bodyWeightMissing) {
					reportCellError(delayedSetterCells[DelayedSetter.BODYWEIGHT.ordinal()],
					        Translator.translate("Upload.MissingBodyWeight"), errorConsumer);
				}

				// second pass, call the delayed setters in the correct order.
				for (int delayedOrder = 0; delayedOrder < DelayedSetter.values().length; delayedOrder++) {
					Integer setterColumn = this.delayedSetterColumns[delayedOrder];
					this.logger.debug("delayed setter [{}] {} {}", delayedOrder, DelayedSetter.values()[delayedOrder],
					        setterColumn);
					if (setterColumn == null || delayedSetterCells[delayedOrder] == null) {
						continue;
					}
					if (delayedOrder == DelayedSetter.GENDER.ordinal() && genderMissing) {
						continue;
					}
					if (delayedOrder == DelayedSetter.BIRTHDATE.ordinal() && birthDateMissing) {
						continue;
					}
					if (delayedOrder == DelayedSetter.BODYWEIGHT.ordinal() && bodyWeightMissing) {
						continue;
					}
					if (delayedOrder == DelayedSetter.CATEGORY.ordinal()) {
						if (categoryBlank) {
							if (!canAutoAssignBlankCategory) {
								continue;
							}
						} else if (numericCategoryOnly) {
							boolean canUseNumericCategory = ra.getAthlete().getGender() != null
							        && ra.getAthlete().getFullBirthDate() != null;
							if (!canUseNumericCategory) {
								continue;
							}
						}
					}
					if (this.setterForColumn[setterColumn] != null) {
						String value = delayedSetterValues[delayedOrder];
						if (delayedOrder == DelayedSetter.BIRTHDATE.ordinal() && this.birthDates != null) {
							value = this.birthDates.normalize(value);
						}
						this.setterForColumn[setterColumn].accept(ra, value, delayedSetterCells[delayedOrder]);
					}
				}
				for (String importWarning : ra.drainImportWarnings()) {
					Cell categoryCell = delayedSetterCells[DelayedSetter.CATEGORY.ordinal()];
					String prefixed = (categoryCell != null ? categoryCell.getAddress() + " " : "") + importWarning;
					if (errorConsumer != null) {
						errorConsumer.accept(prefixed + System.lineSeparator());
					}
					this.logger.warn(prefixed);
				}
				String lastName = ra.getAthlete().getLastName();
				String firstName = ra.getAthlete().getFirstName();
				if (lastName != null && firstName != null && !lastName.isBlank() && !firstName.isBlank()) {
					athletes.add(ra);
				} else {
					this.logger./**/warn("readAthletes: skipping rowIndex={} missing names last='{}' first='{}'", iRow, lastName, firstName);
				}
			}

			iRow++;
		}
		return athletes;
	}

	private boolean isIgnoreAthletes() {
		return athleteOptions == NRegistrationFileProcessor.AthleteOptions.IGNORE_ATHLETES;
	}

	public boolean isDeleteAthletes() {
		return this.getAthleteOptions() == AthleteOptions.DELETE_ATHLETES;
	}

	public void doProcessCompetitionHeader(InputStream inputStream, Consumer<String> errorConsumer, Runnable displayUpdater) {
		try (InputStream xlsInputStream = inputStream) {
			inputStream.reset();

			try (Workbook workbook = WorkbookFactory.create(xlsInputStream)) {
				this.formulaEvaluator = workbook.getCreationHelper().createFormulaEvaluator();
				this.formatter = new DataFormatter();

				Sheet sheet = workbook.getSheetAt(0);
				CompetitionRepository.apply(competition -> readCompetitionHeader(sheet, competition),
				        AuditOrigin.fromUi("registration upload"));
				if (displayUpdater != null) {
					displayUpdater.run();
				}
			} catch (IOException | EncryptedDocumentException e) {
				errorConsumer.accept(e.getLocalizedMessage());
				LoggerUtils.logError(this.logger, e);
			}

		} catch (IOException e) {
			LoggerUtils.stackTrace(e);
			LoggerUtils.logError(this.logger, e);
		}
	}

	/** Copies the competition fields from the header rows of the registration file. */
	private void readCompetitionHeader(Sheet sheet, Competition competition) {
		Row row;

		row = sheet.getRow(0);
		if (row != null) {
			setCompetitionString(competition::setFederation, row.getCell('A' - 'A')); // A1
			setCompetitionString(competition::setCompetitionName, row.getCell('F' - 'A')); // F1
			setCompetitionDate(competition::setCompetitionDate, row.getCell('M' - 'A')); // M1
			setCompetitionDate(competition::setCompetitionEndDate, row.getCell('N' - 'A')); // N1
		}

		row = sheet.getRow(1);
		if (row != null) {
			setCompetitionString(competition::setFederationAddress, row.getCell('A' - 'A')); // A2
			setCompetitionString(competition::setCompetitionCity, row.getCell('F' - 'A')); // F2
		}

		row = sheet.getRow(2);
		if (row != null) {
			setCompetitionString(competition::setFederationWebSite, row.getCell('A' - 'A')); // A3
			setCompetitionString(competition::setCompetitionSite, row.getCell('F' - 'A')); // F3
		}

		row = sheet.getRow(3);
		if (row != null) {
			setCompetitionString(competition::setFederationEMail, row.getCell('A' - 'A')); // A4
			setCompetitionString(competition::setCompetitionOrganizer, row.getCell('F' - 'A')); // F4
		}
	}

	private void setCompetitionDate(Consumer<LocalDate> setter, Cell cell) {
		if (cell == null) {
			return;
		}
		LocalDate ld = null;
		if (cell.getCellType() == CellType.NUMERIC) {
			ld = cell.getLocalDateTimeCellValue().toLocalDate();
		} else if (cell.getCellType() == CellType.STRING) {
			try {
				ld = DateTimeUtils.parseExcelDate(cell.getStringCellValue(), this.locale);
			} catch (Exception e) {
			}
		}
		if (ld != null) {
			setter.accept(ld);
		}
	}

	private void setCompetitionString(Consumer<String> setter, Cell cell) {
		if (cell == null) {
			return;
		}
		String stringCellValue = null;
		if (cell.getCellType() == CellType.STRING) {
			stringCellValue = cell.getStringCellValue();
		} else if (cell.getCellType() == CellType.NUMERIC) {
			stringCellValue = this.formatter.formatCellValue(cell);
		}
		if (stringCellValue != null) {
			setter.accept(stringCellValue.trim());
		}
	}

	private boolean isUpdateExistingAthletes() {
		return this.getAthleteOptions() == AthleteOptions.UPDATE_ADD_ATHLETES;
	}

	private boolean isOnlyAddAthletes() {
		return this.getAthleteOptions() == AthleteOptions.ADD_ATHLETES;
	}

	public AthleteOptions getAthleteOptions() {
		return athleteOptions;
	}

	public void setAthleteOptions(AthleteOptions athleteOptions) {
		this.athleteOptions = athleteOptions;
	}

	public SessionOptions getSessionOptions() {
		return sessionOptions;
	}

	public void setSessionOptions(SessionOptions sessionOptions) {
		this.sessionOptions = sessionOptions;
	}

	public boolean isIgnoreSessions() {
		return sessionOptions == SessionOptions.IGNORE_SESSIONS;
	}

	public boolean isDeleteSessions() {
		return sessionOptions == SessionOptions.DELETE_SESSIONS;
	}

	public boolean isUpdateAddSessions() {
		return sessionOptions == SessionOptions.UPDATE_ADD_SESSIONS;
	}

	public boolean isUpdateOfficialsAndDescription() {
		return sessionOptions == SessionOptions.UPDATE_OFFICIALS_AND_DESCRIPTION;
	}

	/**
	 * @return true when the most recent {@link #doProcessGroups(InputStream, boolean, Consumer, Runnable)} call
	 *         applied changes via the live-safe path (no FOP teardown, no platform changes, only TO + description fields).
	 */
	public boolean wasLiveSafeImport() {
		return this.lastImportWasLiveSafe;
	}

	/**
	 * Apply only safe (TO + description) field changes from parsed sessions onto the corresponding existing
	 * database groups. Goes through {@link GroupRepository#save(Group)} so the active-FOP refresh hook fires.
	 *
	 * <p>Sessions without a matching DB entry are silently skipped. Other spreadsheet changes (platform, times,
	 * masters flag) are ignored — use the restart-required path to apply structural changes.
	 */
	public void applySafeSessionUpdates(List<RGroup> parsed) {
		if (parsed == null || parsed.isEmpty()) {
			return;
		}
		for (RGroup rg : parsed) {
			String name = rg.getGroupName();
			if (name == null || name.isBlank()) {
				continue;
			}
			Group existing = GroupRepository.findByName(name);
			if (existing == null) {
				continue;
			}
			Group src = rg.getGroup();
			existing.setDescription(src.getDescription());
			existing.setAnnouncer(src.getAnnouncer());
			existing.setMarshall(src.getMarshall());
			existing.setMarshal2(src.getMarshal2());
			existing.setTimeKeeper(src.getTimeKeeper());
			existing.setTechnicalController(src.getTechnicalController());
			existing.setTechnicalController2(src.getTechnicalController2());
			existing.setTechnicalController3(src.getTechnicalController3());
			existing.setReferee1(src.getReferee1());
			existing.setReferee2(src.getReferee2());
			existing.setReferee3(src.getReferee3());
			existing.setReserve(src.getReserve());
			existing.setJury1(src.getJury1());
			existing.setJury2(src.getJury2());
			existing.setJury3(src.getJury3());
			existing.setJury4(src.getJury4());
			existing.setJury5(src.getJury5());
			existing.setReserveJury(src.getReserveJury());
			existing.setWeighIn1(src.getWeighIn1());
			existing.setWeighIn2(src.getWeighIn2());
			existing.setDoctor(src.getDoctor());
			existing.setDoctor2(src.getDoctor2());
			existing.setDoctor3(src.getDoctor3());
			existing.setCompetitionSecretary(src.getCompetitionSecretary());
			existing.setCompetitionSecretary2(src.getCompetitionSecretary2());
			existing.setCompetitionDirector(src.getCompetitionDirector());
			existing.setTis1(src.getTis1());
			existing.setTis2(src.getTis2());
			GroupRepository.save(existing);
		}
	}

	/**
	 * Read groups (sessions) from the workbook using a header-driven approach.
	 * 
	 * @param determineValidSessionsOnly if true, only parse and populate activeGroups for validation;
	 *        if false, also save sessions to database
	 */
	public int doProcessGroups(InputStream inputStream, boolean determineValidSessionsOnly, Consumer<String> errorConsumer,
	        Runnable displayUpdater) {
		return AuditContext.suppressed(
				() -> processGroups(inputStream, determineValidSessionsOnly, errorConsumer, displayUpdater));
	}

	private int processGroups(InputStream inputStream, boolean determineValidSessionsOnly, Consumer<String> errorConsumer,
	        Runnable displayUpdater) {
		try (InputStream xlsInputStream = inputStream) {
			inputStream.reset();
			List<RGroup> parsed = new ArrayList<>();
			List<String> errors = new ArrayList<>();

			try (Workbook workbook = WorkbookFactory.create(xlsInputStream)) {
				this.formulaEvaluator = workbook.getCreationHelper().createFormulaEvaluator();
				this.formatter = new DataFormatter();

				// Only process sheets that have the translated key "Session" in cell A2 (row index 1, col 0).
				// If no sheet meets this criterion, nothing will be processed.
				if (isIgnoreAthletes()) {
					this.logger.info("Import configured to ignore athletes; athlete sheets will be skipped.");
				}
				for (Sheet sheet : workbook) {
					Row rCheck = sheet.getRow(1); // A2
					if (rCheck == null) {
						continue;
					}
					Cell cCheck = rCheck.getCell(0);
					if (cCheck == null) {
						continue;
					}
				String a2Text = cellToString(cCheck);
				boolean isSessionHeader = headerMatches(cCheck, "Session");
				boolean isGroupHeader = headerMatches(cCheck, "Group");
				
				// Also check if A2 text is a property name that was added to the setter map
				// (e.g., "sessionName" which was added by addPropertyNamesToBase)
				if (!isGroupHeader && !isSessionHeader) {
					Map<String, CellSetterRG> groupSetterMap = buildGroupSetterMap();
					String a2Lower = a2Text.toLowerCase().trim();
					
					// Check both original case and lowercased (property names are stored as-is, translations are lowercased)
					if (groupSetterMap.containsKey(a2Text) || groupSetterMap.containsKey(a2Lower)) {
						// Check if this property maps to a Group-related setter by looking at the property names
						Map<String, String> propertyNames = buildPropertyNamesMap();
						// buildPropertyNamesMap has all lowercase keys
						String canonicalKey = propertyNames.get(a2Lower);
						if ("Group".equals(canonicalKey)) {
							isGroupHeader = true;
						}
					}
				}					String tSessionCur = "";
					String tSessionEng = "";
					String tGroupCur = "";
					String tGroupEng = "";
					try {
						tSessionCur = Translator.translateNoOverrideOrElseNull("Session", this.locale);
					} catch (Exception ex) {
						// ignore
					}
					try {
						tSessionEng = Translator.translateNoOverrideOrElseNull("Session", Locale.ENGLISH);
					} catch (Exception ex) {
						// ignore
					}
					try {
						tGroupCur = Translator.translateNoOverrideOrElseNull("Group", this.locale);
					} catch (Exception ex) {
						// ignore
					}
					try {
						tGroupEng = Translator.translateNoOverrideOrElseNull("Group", Locale.ENGLISH);
					} catch (Exception ex) {
						// ignore
					}
					boolean isSessionSheet = isSessionHeader || isGroupHeader;
					this.logger.debug(
					        "Sheet '{}' A2='{}'. headerMatches(Session)={} headerMatches(Group)={} (session current='{}' en='{}'; group current='{}' en='{}')",
					        sheet.getSheetName(), a2Text, isSessionHeader, isGroupHeader, tSessionCur, tSessionEng, tGroupCur, tGroupEng);
					if (!isSessionSheet) {
						// not the sessions sheet -> skip
						continue;
					}
					Iterator<Row> rowIter = sheet.rowIterator();
					CellSetterRG[] setterTable = null;
					int headerRowIndex = 0;
					// For sessions sheets, the header row is fixed to index 1 (row 2 human).
					headerRowIndex = 1; // A2 indicates headers start on the next row (row 2 human)
					this.logger.debug("Sheet '{}': Starting row iteration, headerRowIndex={}", sheet.getSheetName(), headerRowIndex);

					rows: while (rowIter.hasNext()) {
						Row row = rowIter.next();
						int currentRowNum = row.getRowNum();
						if (currentRowNum < headerRowIndex) {
							continue;
						}
						if (currentRowNum == headerRowIndex) {
							setterTable = createGroupSetterTableFromHeaderRow(row, errors);
							continue;
						}

						RGroup rg = new RGroup();
						boolean rowHasData = false;
						for (Cell cell : row) {
							int iColumn = cell.getAddress().getColumn();
							// Stop processing cells in this row at the first column beyond the header
							if (setterTable == null || iColumn >= setterTable.length) {
								break;
							}
							try {
								setterTable[iColumn].set(rg, cell);
								rowHasData = true;
							} catch (Exception e) {
								String msg = MessageFormat.format("{0}[{1}] {2}\n", sheet.getSheetName(), cell.getAddress(), e.getMessage());
								errors.add(msg);
								logger.error(msg);
							}
						}

						if (!rowHasData || rg.getGroupName() == null || rg.getGroupName().isBlank()) {
							// empty row -> stop processing this sheet
							break rows;
						}

						parsed.add(rg);
					}
				}
			} catch (IOException e) {
				LoggerUtils.logError(this.logger, e);
				return 0;
			}

			String dataReadMsg;
			try {
				if (determineValidSessionsOnly) {
					// Validation pass: keep this as plain English for logs/UI-suppressed callers.
					dataReadMsg = MessageFormat.format("{0} sessions identified.", Integer.valueOf(parsed.size()));
				} else {
					String tpl = Translator.translate("Upload.DataProcessed.Sessions");
					dataReadMsg = MessageFormat.format(tpl, Integer.valueOf(parsed.size()));
				}
			} catch (Exception ex) {
				dataReadMsg = Translator.translate("DataRead") + " " + parsed.size() + " sessions.";
			}
			this.logger.info(dataReadMsg);
			if (!determineValidSessionsOnly) {
				if (isUpdateOfficialsAndDescription()) {
					// Live-safe path: only update officials and description on existing sessions.
					// Other changes in the spreadsheet (platform, times, masters flag, new sessions) are ignored.
					applySafeSessionUpdates(parsed);
					this.lastImportWasLiveSafe = true;
				} else {
					// UPDATE_ADD_SESSIONS or any other write path: always full update, restart required.
					updatePlatformsAndSessions(parsed);
					this.lastImportWasLiveSafe = false;
				}
			}
			
			// Populate activeGroups so athlete processing can validate group references.
			// - IGNORE_SESSIONS: only DB groups are valid (spreadsheet groups ignored)
			// - DELETE_SESSIONS: only spreadsheet groups are valid (DB was/will be cleared)
			// - UPDATE_ADD_SESSIONS: DB groups + spreadsheet groups (spreadsheet overrides)
			if (isIgnoreSessions() || !determineValidSessionsOnly) {
				// Only use groups from database; after a real pass it holds the persisted spreadsheet sessions
				RCompetition.resetActiveGroups();
			} else if (isDeleteSessions()) {
				// Only use groups from spreadsheet (DB was/will be cleared)
				RCompetition.getActiveGroups().clear();
				for (RGroup rg : parsed) {
					String groupName = rg.getGroupName();
					if (groupName != null && !groupName.isBlank()) {
						RCompetition.getActiveGroups().put(groupName, rg.getGroup());
					}
				}
			} else {
				// UPDATE_ADD_SESSIONS: start with DB, add/override with spreadsheet
				RCompetition.resetActiveGroups();
				for (RGroup rg : parsed) {
					String groupName = rg.getGroupName();
					if (groupName != null && !groupName.isBlank()) {
						RCompetition.getActiveGroups().put(groupName, rg.getGroup());
					}
				}
			}

			// surface a summary message so the UI status shows the number of sessions (dry-run = identified, real = processed)
			errorConsumer.accept(dataReadMsg);
			// surface errors
			for (String e : errors) {
				errorConsumer.accept(e);
			}
			displayUpdater.run();
			return parsed.size();
		} catch (Exception e) {
			LoggerUtils.logError(this.logger, e);
		}
		return 0;
	}

}