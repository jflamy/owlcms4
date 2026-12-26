/*******************************************************************************
 * Copyright © 2009-present Jean-François Lamy
 *
 * Licensed under the Non-Profit Open Software License version 3.0  ("NPOSL-3.0")
 * License text at https://opensource.org/licenses/NPOSL-3.0
 *******************************************************************************/
/*
 * Record import replacement logic (see createRecords() and RecordRepository):
 *
 * OFFICIAL records (groupNameString is null or empty in the imported row):
 *   1. First pass: for each unique logical key (federation + recordName + ageGroup +
 *      gender + bwCat + liftType) found in the import file, ALL existing official
 *      records with that key are deleted before the new ones are inserted
 *      (clearOfficialRecordsMatchingLogicalKey). This replaces the full historical
 *      set for that slot.
 *   2. Second pass: provisional records (groupNameString IS NOT NULL AND <> '') that
 *      share the same logical key AND have identical recordValue, athleteName,
 *      recordDate, event, and eventLocation are also deleted
 *      (clearMatchingProvisionalRecordsForImportedOfficial). Only exact matches are
 *      removed; other provisionals for the same slot survive.
 *   3. The incoming official record is then persisted.
 *
 * PROVISIONAL records (groupNameString is non-empty, e.g. set during a competition):
 *   - No deletions are performed before insertion.
 *   - If an exact duplicate already exists (same key + value + athlete + date + event),
 *     the incoming row is skipped (findExactDuplicate check).
 *   - Otherwise the provisional record is persisted.
 *
 * Consequence: provisional records are never removed by a file import unless the
 * imported file contains an official record with the exact same value/athlete/event
 * details as the provisional.
 */
package app.owlcms.data.records;

import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.MessageFormat;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;

import org.apache.commons.io.FilenameUtils;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Row.MissingCellPolicy;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.slf4j.LoggerFactory;

import app.owlcms.audit.AuditContext;
import app.owlcms.Main;
import app.owlcms.data.competition.Competition;
import app.owlcms.data.jpa.JPAService;
import app.owlcms.data.records.RecordEvent.MissingAgeGroup;
import app.owlcms.data.records.RecordEvent.MissingGender;
import app.owlcms.data.records.RecordEvent.UnknownIWFBodyWeightCategory;
import app.owlcms.i18n.Translator;
import app.owlcms.utils.LoggerUtils;
import app.owlcms.utils.ResourceWalker;
import app.owlcms.utils.ZipUtils;
import ch.qos.logback.classic.Logger;

/**
 * Read records from an Excel file.
 *
 * Records for snatch, clean&jerk and total are read. All available tabs are scanned. Reading stops at first empty line. Header line is skipped.
 *
 * @author Jean-François Lamy
 *
 */
public class RecordDefinitionReader {

	public RecordDefinitionReader() {
		this(null);
	}

	public RecordDefinitionReader(Locale locale) {
		this.locale = locale;
	}

	private final static Logger logger = (Logger) LoggerFactory.getLogger(RecordDefinitionReader.class);
	private final static Logger startupLogger = Main.getStartupLogger();
	private static final int MAX_RECORD_NAMES_PER_FEDERATION = 5;

	private Locale locale;

	@FunctionalInterface
	private interface CellSetter {
		void set(RecordEvent rec, Cell cell) throws Exception;
	}

	private static final CellSetter EMPTY_SETTER = (rec, cell) -> {
	};

	private final CellSetter recordLiftSetter = (rec, cell) -> RecordEventSetters.setRecordLift(rec, cell, this.locale);
	
	private final Map<String, CellSetter> SETTER_MAP = Map.ofEntries(
	        Map.entry("federation", (rec, cell) -> RecordEventSetters.setFederation(rec, cell)),
	        Map.entry("recordname", (rec, cell) -> RecordEventSetters.setRecordName(rec, cell)),
	        Map.entry("agegroup", (rec, cell) -> RecordEventSetters.setAgeGroup(rec, cell)),
	        
	        Map.entry("gender", (rec, cell) -> RecordEventSetters.setGender(rec, cell)),
	        Map.entry("m/f", (rec, cell) -> RecordEventSetters.setGender(rec, cell)),

	        Map.entry("agelow", (rec, cell) -> RecordEventSetters.setAgeLower(rec, cell)),
	        Map.entry("agemin", (rec, cell) -> RecordEventSetters.setAgeLower(rec, cell)), // synonym
	        
	        Map.entry("ageupper", (rec, cell) -> RecordEventSetters.setAgeUpper(rec, cell)),
	        Map.entry("agemax", (rec, cell) -> RecordEventSetters.setAgeUpper(rec, cell)), // synonym
	        Map.entry("agecat", (rec, cell) -> RecordEventSetters.setAgeUpper(rec, cell)), // synonym

	        Map.entry("bwlow", (rec, cell) -> RecordEventSetters.setBwLower(rec, cell)),
	        Map.entry("bodyweightmin", (rec, cell) -> RecordEventSetters.setBwLower(rec, cell)),
	        
	        Map.entry("bwupper", (rec, cell) -> RecordEventSetters.setBwUpper(rec, cell)),
	        Map.entry("bwcat", (rec, cell) -> RecordEventSetters.setBwUpper(rec, cell)), // synonym
	        Map.entry("bwhigh", (rec, cell) -> RecordEventSetters.setBwUpper(rec, cell)), // synonym
	        Map.entry("bodyweightmax", (rec, cell) -> RecordEventSetters.setBwUpper(rec, cell)), // synonym

	        Map.entry("recordlift", recordLiftSetter),
	        Map.entry("lift", recordLiftSetter), // synonym

	        Map.entry("recordvalue", (rec, cell) -> RecordEventSetters.setRecordValue(rec, cell)),
	        Map.entry("record", (rec, cell) -> RecordEventSetters.setRecordValue(rec, cell)), // synonym
	        
	        Map.entry("athletename", (rec, cell) -> RecordEventSetters.setAthleteName(rec, cell)),
	        Map.entry("name", (rec, cell) -> RecordEventSetters.setAthleteName(rec, cell)), // synonym
	        Map.entry("preferredname", (rec, cell) -> RecordEventSetters.setPreferredAthleteName(rec, cell)),
	        
	        Map.entry("born", (rec, cell) -> RecordEventSetters.setBirthDate(rec, cell)),
	        Map.entry("birth date", (rec, cell) -> RecordEventSetters.setBirthDate(rec, cell)), // synonym
	        
	        Map.entry("nation", (rec, cell) -> RecordEventSetters.setNation(rec, cell)),
	        
	        Map.entry("date", (rec, cell) -> RecordEventSetters.setRecordDate(rec, cell)),
	        Map.entry("place", (rec, cell) -> RecordEventSetters.setEventLocation(rec, cell)),
	        
	        Map.entry("event", (rec, cell) -> RecordEventSetters.setEvent(rec, cell)),
	        Map.entry("group", (rec, cell) -> RecordEventSetters.setGroup(rec, cell))
	);

	private CellSetter[] createSetterTableFromHeaderRow(Row headerRow, List<String> errors) {
		List<CellSetter> setters = new ArrayList<>();
		for (int i = 0; i < headerRow.getLastCellNum(); i++) {
			Cell cell = headerRow.getCell(i);
			if (cell == null) {
				break;
			}
			// stop on empty or illicit header
			if (cell.getCellType() == CellType.BLANK 
					|| (cell.getCellType() == CellType.STRING && cell.getStringCellValue().isBlank()) 
					|| (cell.getCellType() != CellType.STRING)) {
				break;
			}
			String headerValue = cell.getStringCellValue().trim().toLowerCase();
			CellSetter setter = SETTER_MAP.get(headerValue);
			if (setter != null) {
				logger.debug("Mapped header '{}' to setter", headerValue);
			} else {
				logger./**/warn("No setter found for header '{}'", headerValue);
				errors.add(MessageFormat.format("Ignoring unknown column ''{0}'' at sheet {1} [{2}]", 
				    headerValue, cell.getSheet().getSheetName(), cell.getAddress()));
				setter = EMPTY_SETTER;
			}
			setters.add(setter);
		}
		return setters.toArray(new CellSetter[0]);
	}

	public List<String> createRecords(Workbook workbook, String name, String baseName) {
		boolean[] rejected = { false };
		List<String> errors = JPAService.runInTransaction(em -> {
			int iRecord = 0;
			List<String> errorList = new ArrayList<>();
			List<RecordEvent> importedRecords = new ArrayList<>();
			CellSetter[] setterTable = null;

			for (Sheet sheet : workbook) {
				for (Row row : sheet) {
					int iRow = row.getRowNum();
					if (iRow == 0) {
						// Process header row to create setter table
						setterTable = createSetterTableFromHeaderRow(row, errorList);
						continue;
					}

					RecordEvent rec = new RecordEvent();
					rec.setFileName(baseName);

					// beware: on a truly empty row we will not enter this loop.
					// but if the row has blank non empty cells we will.
					boolean error = false;
					for (int iColumn = 0; setterTable != null && iColumn < setterTable.length; iColumn++) {
						Cell cell = row.getCell(iColumn);
						if (cell == null && setterTable[iColumn] != recordLiftSetter) {
							continue;
						}
						if (cell == null) {
							cell = row.getCell(iColumn, MissingCellPolicy.CREATE_NULL_AS_BLANK);
						}
						try {

							logger.debug("[" + sheet.getSheetName() + "," + cell.getAddress() + "]");

							if (setterTable != null && iColumn < setterTable.length) {
								setterTable[iColumn].set(rec, cell);
							}

						} catch (Exception e) {
							// do not report errors on empty rows
							if (!isEmptyRow(rec)) {
								logger.error("{}[{}] {} ", sheet.getSheetName(), cell.getAddress(), e.getMessage());
								errorList.add(MessageFormat.format("{0}[{1}] {2} ", sheet.getSheetName(),
								        cell.getAddress(), e.getMessage()));
								error = true;
							}
						}
					}

					if (!error && !isEmptyRow(rec)) {
						rec.cleanImportedText();
						try {
							rec.fillDefaults();
						} catch (MissingAgeGroup | MissingGender | UnknownIWFBodyWeightCategory e1) {
							throw new RuntimeException(e1 + " row " + iRow);
						}
						importedRecords.add(rec);
					}
				}
			}

			if (!validateRecordNames(importedRecords, errorList)) {
				rejected[0] = true;
				return errorList;
			}
			Set<String> clearedOfficialKeys = new HashSet<>();
			for (RecordEvent importedRecord : importedRecords) {
				if (!RecordRepository.isProvisional(importedRecord) && clearedOfficialKeys.add(importedRecord.getKey())) {
					RecordRepository.clearOfficialRecordsMatchingLogicalKey(em, importedRecord);
				}
			}

			for (RecordEvent importedRecord : importedRecords) {
				try {
					if (!RecordRepository.isProvisional(importedRecord)) {
						RecordRepository.clearMatchingProvisionalRecordsForImportedOfficial(em, importedRecord);
					}
					if (RecordRepository.isProvisional(importedRecord)
					        && RecordRepository.findExactDuplicate(em, importedRecord) != null) {
						logger.info("skipping duplicate provisional record {} {}", importedRecord.getKey(), importedRecord.getRecordValue());
						continue;
					}
					em.persist(importedRecord);
					iRecord++;
					if (iRecord % 100 == 0) {
						em.flush();
						em.clear();
					}
				} catch (Exception e) {
					logger.error("could not persist RecordEvent {}", LoggerUtils./**/stackTrace(e));
				}
			}
			em.flush();
			em.clear();

			Competition comp = Competition.getCurrent();
			Competition comp2 = em.contains(comp) ? comp : em.merge(comp);
			comp2.setAgeGroupsFileName(name);
			startupLogger.info("inserted {} record entries.", iRecord);
			logger.info("inserted {} record entries.", iRecord);
			errorList.add(Translator.translate("Records.Inserted", iRecord));
			return errorList;
		});
		// Make the newly loaded record names known to the display ordering, otherwise
		// RecordFilter.buildRecordJson returns null and no records are shown until a
		// database export/import is performed (issue #766).
		if (!rejected[0]) {
			RecordConfig.getCurrent().addMissing(RecordRepository.findAllRecordNames());
		}
		return errors;
	}

	public static String findFederationWithTooManyRecordNames(List<RecordEvent> records) {
		Map<String, Set<String>> namesByFederation = new java.util.LinkedHashMap<>();
		for (RecordEvent record : records) {
			String federation = record.getRecordFederation();
			String recordName = record.getRecordName();
			if (federation == null || federation.isBlank() || recordName == null || recordName.isBlank()) {
				continue;
			}
			namesByFederation.computeIfAbsent(federation.trim(), ignored -> new HashSet<>()).add(recordName.trim());
		}
		return namesByFederation.entrySet().stream()
		        .filter(e -> e.getValue().size() > MAX_RECORD_NAMES_PER_FEDERATION)
		        .map(Map.Entry::getKey)
		        .findFirst().orElse(null);
	}

	private static boolean validateRecordNames(List<RecordEvent> records, List<String> errors) {
		String federation = findFederationWithTooManyRecordNames(records);
		if (federation == null) {
			return true;
		}
		logger./**/warn("Rejected record import: federation {} has more than {} distinct record names",
		        federation, MAX_RECORD_NAMES_PER_FEDERATION);
		errors.add(Translator.translate("Records.TooManyRecordNames", federation));
		return false;
	}

	/**
	 * Parse records from a workbook into memory WITHOUT persisting anything.
	 * Use {@link #previewImport(List)} to compute impact, then
	 * {@link #importParsedRecords(List, String, String)} to persist.
	 *
	 * @param workbook  already-opened workbook
	 * @param name      original file name (stored on record for traceability)
	 * @param baseName  file name without extension (used as fileName key)
	 * @param errors    list to append parse errors to
	 * @return list of parsed records, not yet saved to the database
	 */
	public List<RecordEvent> parseRecordsFromWorkbook(Workbook workbook, String name, String baseName, List<String> errors) {
		List<RecordEvent> importedRecords = new ArrayList<>();
		CellSetter[] setterTable = null;

		for (Sheet sheet : workbook) {
			for (Row row : sheet) {
				int iRow = row.getRowNum();
				if (iRow == 0) {
					setterTable = createSetterTableFromHeaderRow(row, errors);
					continue;
				}

				RecordEvent rec = new RecordEvent();
				rec.setFileName(baseName);

				boolean error = false;
				for (int iColumn = 0; setterTable != null && iColumn < setterTable.length; iColumn++) {
					Cell cell = row.getCell(iColumn);
					if (cell == null && setterTable[iColumn] != recordLiftSetter) {
						continue;
					}
					if (cell == null) {
						cell = row.getCell(iColumn, MissingCellPolicy.CREATE_NULL_AS_BLANK);
					}
					try {
						if (setterTable != null && iColumn < setterTable.length) {
							setterTable[iColumn].set(rec, cell);
						}
					} catch (Exception e) {
						if (!isEmptyRow(rec)) {
							logger.error("{}[{}] {} ", sheet.getSheetName(), cell.getAddress(), e.getMessage());
							errors.add(MessageFormat.format("{0}[{1}] {2} ", sheet.getSheetName(),
							        cell.getAddress(), e.getMessage()));
							error = true;
						}
					}
				}

				if (!error && !isEmptyRow(rec)) {
					rec.cleanImportedText();
					try {
						rec.fillDefaults();
					} catch (RecordEvent.MissingAgeGroup | RecordEvent.MissingGender | RecordEvent.UnknownIWFBodyWeightCategory e1) {
						errors.add(e1.getMessage() + " row " + iRow);
						continue;
					}
					importedRecords.add(rec);
				}
			}
		}
		if (!validateRecordNames(importedRecords, errors)) {
			importedRecords.clear();
		}
		return importedRecords;
	}

	/**
	 * Compute the import impact of the given parsed records without making any database changes.
	 * The counts mirror the actual replacement logic in {@link #importParsedRecords}.
	 *
	 * @param parsedRecords records returned by {@link #parseRecordsFromWorkbook}
	 * @return impact summary
	 */
	public RecordImportImpact previewImport(List<RecordEvent> parsedRecords) {
		RecordImportImpact impact = new RecordImportImpact();
		impact.setTotalImported(parsedRecords.size());

		// Use a map keyed by (federation|recordName|ageGrp) for the summary rows
		java.util.Map<String, RecordImportImpactRow> rowMap = new java.util.LinkedHashMap<>();

		// Counts per logical key (to avoid double-counting when multiple import rows share a key)
		java.util.Set<String> officialKeysAccounted = new java.util.HashSet<>();

		int officialImported = 0;
		int provisionalImported = 0;

		JPAService.runInTransaction(em -> {
			for (RecordEvent rec : parsedRecords) {
				boolean isProvisional = RecordRepository.isProvisional(rec);
				String bundleKey = rec.getRecordFederation() + "|" + rec.getRecordName() + "|" + rec.getAgeGrp();
				RecordImportImpactRow row = rowMap.computeIfAbsent(bundleKey,
				        k -> new RecordImportImpactRow(rec.getRecordFederation(), rec.getRecordName(), rec.getAgeGrp()));
				row.incrementImportedCount();

				if (!isProvisional) {
					// Count official replacements per logical key only once
					String logicalKey = rec.getKey();
					if (officialKeysAccounted.add(logicalKey)) {
						int toReplace = RecordRepository.countOfficialRecordsMatchingLogicalKey(em, rec);
						row.setOfficialToReplace(row.getOfficialToReplace() + toReplace);
						int toRemoveProv = RecordRepository.countMatchingProvisionalRecordsForImportedOfficial(em, rec);
						row.setProvisionalToRemove(row.getProvisionalToRemove() + toRemoveProv);
					}
				} else {
					// Provisional: count duplicates that will be skipped
					if (RecordRepository.findExactDuplicate(em, rec) != null) {
						row.setDuplicateProvisionalToSkip(row.getDuplicateProvisionalToSkip() + 1);
					}
				}
			}
			return null;
		});

		// Tally totals from rows
		for (RecordImportImpactRow row : rowMap.values()) {
			impact.addRow(row);
			impact.setOfficialToReplace(impact.getOfficialToReplace() + row.getOfficialToReplace());
			impact.setProvisionalToRemove(impact.getProvisionalToRemove() + row.getProvisionalToRemove());
			impact.setDuplicateProvisionalToSkip(impact.getDuplicateProvisionalToSkip() + row.getDuplicateProvisionalToSkip());
		}

		// Count official vs provisional totals
		for (RecordEvent rec : parsedRecords) {
			if (RecordRepository.isProvisional(rec)) {
				provisionalImported++;
			} else {
				officialImported++;
			}
		}
		impact.setOfficialImported(officialImported);
		impact.setProvisionalImported(provisionalImported);

		return impact;
	}

	/**
	 * Persist already-parsed records using the same replacement logic as {@link #createRecords}.
	 * Call this only after the user has confirmed the import preview.
	 *
	 * @param parsedRecords records from {@link #parseRecordsFromWorkbook}
	 * @param name          original file name (used to update competition metadata)
	 * @param baseName      base name without extension
	 * @return list of messages/errors from the import
	 */
	public List<String> importParsedRecords(List<RecordEvent> parsedRecords, String name, String baseName) {
		return AuditContext.suppressed(() -> doImportParsedRecords(parsedRecords, name, baseName));
	}

	private List<String> doImportParsedRecords(List<RecordEvent> parsedRecords, String name, String baseName) {
		List<String> validationErrors = new ArrayList<>();
		if (!validateRecordNames(parsedRecords, validationErrors)) {
			return validationErrors;
		}
		List<String> errors = JPAService.runInTransaction(em -> {
			int iRecord = 0;
			List<String> errorList = new ArrayList<>();

			Set<String> clearedOfficialKeys = new HashSet<>();
			for (RecordEvent importedRecord : parsedRecords) {
				if (!RecordRepository.isProvisional(importedRecord) && clearedOfficialKeys.add(importedRecord.getKey())) {
					RecordRepository.clearOfficialRecordsMatchingLogicalKey(em, importedRecord);
				}
			}

			for (RecordEvent importedRecord : parsedRecords) {
				try {
					if (!RecordRepository.isProvisional(importedRecord)) {
						RecordRepository.clearMatchingProvisionalRecordsForImportedOfficial(em, importedRecord);
					}
					if (RecordRepository.isProvisional(importedRecord)
					        && RecordRepository.findExactDuplicate(em, importedRecord) != null) {
						logger.info("skipping duplicate provisional record {} {}", importedRecord.getKey(), importedRecord.getRecordValue());
						continue;
					}
					em.persist(importedRecord);
					iRecord++;
					if (iRecord % 100 == 0) {
						em.flush();
						em.clear();
					}
				} catch (Exception e) {
					logger.error("could not persist RecordEvent {}", LoggerUtils./**/stackTrace(e));
				}
			}
			em.flush();
			em.clear();

			Competition comp = Competition.getCurrent();
			Competition comp2 = em.contains(comp) ? comp : em.merge(comp);
			comp2.setAgeGroupsFileName(name);
			startupLogger.info("inserted {} record entries.", iRecord);
			logger.info("inserted {} record entries.", iRecord);
			errorList.add(Translator.translate("Records.Inserted", iRecord));
			return errorList;
		});
		// Make the newly imported record names known to the display ordering, otherwise
		// RecordFilter.buildRecordJson returns null and no records are shown until a
		// database export/import is performed (issue #766).
		RecordConfig.getCurrent().addMissing(RecordRepository.findAllRecordNames());
		return errors;
	}

	public void loadRecords() {
		Path recordsPath;
		try {
			recordsPath = ResourceWalker.getFileOrResourcePath("/records");
			try {
				if (recordsPath != null && Files.exists(recordsPath)) {
					readFolder(recordsPath);
				} else {
					logger.info("no record definition files in local/records");
				}
			} catch (IOException e) {
				logger.error("cannot process records {}");
			}
		} catch (FileNotFoundException e1) {
			logger.error("cannot find records {}", LoggerUtils.stackTrace(e1));
		}

	}

	public void readFolder(Path recordsPath) throws IOException {
		if (recordsPath == null || !Files.exists(recordsPath)) {
			return;
		}
		Files.walk(recordsPath).filter(f -> f.toString().endsWith(".xls") || f.toString().endsWith(".xlsx"))
		        .forEach(f -> {
			        InputStream is;
			        String fileName = f.getFileName().toString();
			        try {
				        is = Files.newInputStream(f);
				        readInputStream(is, fileName);
			        } catch (IOException e1) {
				        logger.error("could not open record definition file {}\n{}", fileName,
				                LoggerUtils./**/stackTrace(e1));
				        startupLogger.error("could not open record definition file {}.  See log files for details.",
				                fileName);
			        }

		        });

	}

	public List<String> readInputStream(InputStream is, String fileName) {
		List<String> errors = new ArrayList<>();
		try (Workbook workbook = WorkbookFactory.create(is)) {
			logger.info("loading record definition file {} {}", fileName,
			        FilenameUtils.removeExtension(fileName));
			startupLogger.info("loading record definition file {}", fileName);

			errors = createRecords(workbook, fileName,
			        FilenameUtils.removeExtension(fileName.toString()));
			return errors;
		} catch (Exception e) {
			logger.error("could not process record definition file {}\n{}", fileName,
			        LoggerUtils./**/stackTrace(e));
			startupLogger.error(
			        "could not process record definition file {}. See log files for details.",
			        fileName);
			errors.add(Translator.translate("Records.couldNotProcess", fileName));
			return errors;
		}
	}

	public void readZip(InputStream source) throws IOException {
		// so that each workbook does not close the zip stream
		final ZipUtils.NoCloseInputStream zipStream = new ZipUtils.NoCloseInputStream(source);
		RecordRepository.clearLoadedRecords();

		ZipEntry nextEntry;
		while ((nextEntry = zipStream.getNextEntry()) != null) {
			String name = nextEntry.getName();
			if (!name.endsWith("/")) {
				Logger startupLogger = (Logger) LoggerFactory.getLogger(Main.class);
				logger.info("unzipping {}", name);
				startupLogger.info("unzipping {}", name);
				// read the current zip entry
				try (Workbook workbook = WorkbookFactory.create(zipStream)) {
					String fileName = FilenameUtils.removeExtension(name);
					logger.info("loading record definition file {} {}", name, fileName);
					startupLogger.info("loading record definition file {}", name);
					createRecords(workbook, name, fileName);
				} catch (Exception e) {
					logger.error("could not process record definition file {}\n{}", name,
					        LoggerUtils./**/stackTrace(e));
					startupLogger.error("could not process record definition file {}. See log files for details.",
					        name);
				}
			}
		}
		zipStream.doClose(); // a real close
	}

	public void resetRecords() {
		Path recordsPath;
		try {
			recordsPath = ResourceWalker.getFileOrResourcePath("/records");
			try {
				RecordRepository.clearLoadedRecords();
				if (recordsPath != null && Files.exists(recordsPath)) {
					readFolder(recordsPath);
				} else {
					logger.info("no record definition files in local/records");
				}
			} catch (IOException e) {
				logger.error("cannot process records {}");
			}
		} catch (FileNotFoundException e1) {
			logger.error("cannot find records {}", LoggerUtils.stackTrace(e1));
		}
	}

	private static boolean isEmptyRow(RecordEvent rec) {
		return rec.getRecordFederation() == null || rec.getRecordFederation().isBlank();
	}

}
