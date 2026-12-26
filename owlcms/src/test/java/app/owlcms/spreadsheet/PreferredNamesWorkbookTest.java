/*******************************************************************************
 * Copyright © 2009-present Jean-François Lamy
 *
 * Licensed under the Non-Profit Open Software License version 3.0  ("NPOSL-3.0")
 * License text at https://opensource.org/licenses/NPOSL-3.0
 *******************************************************************************/
package app.owlcms.spreadsheet;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Map.Entry;
import java.util.function.Supplier;

import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.junit.AfterClass;
import org.junit.BeforeClass;
import org.junit.Test;

import app.owlcms.data.athlete.Athlete;
import app.owlcms.data.athlete.AthleteRepository;
import app.owlcms.data.athlete.Gender;
import app.owlcms.data.athleteSort.Ranking;
import app.owlcms.data.category.CategoryRepository;
import app.owlcms.data.config.Config;
import app.owlcms.data.export.FormatDetector;
import app.owlcms.data.export.v2.CompetitionDataV2;
import app.owlcms.data.group.Group;
import app.owlcms.data.group.GroupRepository;
import app.owlcms.data.jpa.JPAService;
import app.owlcms.data.records.RecordDefinitionReader;
import app.owlcms.data.records.RecordEvent;
import app.owlcms.data.records.RecordRepository;
import app.owlcms.init.OwlcmsFactory;
import app.owlcms.tests.TestStartup;

/** Medal sheets, labels and introductions are read aloud and show the preferred names; the others do not. */
public class PreferredNamesWorkbookTest {

	private static final String FIXTURE = "/testDatabases/SBDETestDatabase_2025-08-24_18h11.json";
	private static final String PREFERRED_LAST_NAME = "Preferredlast";
	private static final String PREFERRED_FIRST_NAME = "Preferredfirst";
	private static final String NOTES = "PREF-erd";

	private static Group session;
	private static Athlete athlete;

	@BeforeClass
	public static void setup() throws Exception {
		System.setProperty("enableEmbeddedMqtt", "false");
		TestStartup.init();
		JPAService.close();
		JPAService.init(true, true);
		Config.initConfig();
		Gender.initPublicGenderCodeMapString(Locale.ENGLISH);
		OwlcmsFactory.initDefaultFOP();
		try (InputStream input = PreferredNamesWorkbookTest.class.getResourceAsStream(FIXTURE)) {
			FormatDetector.importData(input);
		}
		CategoryRepository.resetCodeMap();

		session = GroupRepository.findByName("1");
		Athlete edited = AthleteRepository.findAllByGroupAndWeighIn(session, null).get(0);
		edited.setPreferredLastName(PREFERRED_LAST_NAME);
		edited.setPreferredFirstName(PREFERRED_FIRST_NAME);
		edited.setSpeakerNotes(NOTES);
		AthleteRepository.save(edited);
		athlete = sessionAthletes().stream().filter(a -> a.getSpeakerNotes() != null).findFirst().orElseThrow();
	}

	@AfterClass
	public static void tearDown() {
		JPAService.close();
	}

	@Test
	public void introductionShowsPreferredNameAndNotes() throws Exception {
		for (String template : List.of("Introduction_A4", "Introduction_LETTER", "Introduction_x2_A4",
		        "Introduction_x2_LETTER")) {
			JXLSCategoriesListDocs introduction = new JXLSCategoriesListDocs();
			introduction.setGroup(session);
			introduction.setSortedAthletes(sessionAthletes());
			List<String> cells = cells(introduction, "/templates/introduction/" + template + ".xlsx");
			String expected = athlete.getDisplayFullName() + " (" + NOTES + ")";
			assertTrue(template + " should contain " + expected, cells.contains(expected));
			assertFalse(template, cells.contains(athlete.getFullName()));
			Athlete other = sessionAthletes().stream().filter(a -> a.getSpeakerNotes() == null).findFirst().orElseThrow();
			assertTrue(template + " without preferred name", cells.contains(other.getFullName()));
		}
	}

	@Test
	public void medalSheetsAndLabelsShowPreferredName() throws Exception {
		for (String template : List.of("Medals-A4", "Medals-LETTER", "Medal-Labels")) {
			JXLSMedalsSheet medals = new JXLSMedalsSheet();
			medals.setGroup(session);
			medals.setSortedAthletes(new ArrayList<>(List.of(
			        new MAthlete(new PAthlete(athlete.getParticipations().get(0)), Ranking.TOTAL, 1, 100.0D))));
			String text = text(medals, "/templates/medals/" + template + ".xlsx");
			assertTrue(template + " last name\n" + text, text.contains(PREFERRED_LAST_NAME.toLowerCase()));
			assertTrue(template + " first name\n" + text, text.contains(PREFERRED_FIRST_NAME.toLowerCase()));
			assertFalse(template, text.contains(athlete.getLastName().toLowerCase()));
			assertFalse(template + " notes", text.contains(NOTES.toLowerCase()));
		}
	}

	@Test
	public void recordsRoundTripBothNames() throws Exception {
		for (String template : List.of("dataExchange_groups", "dataExchange_sheets")) {
			byte[] bytes = generate(new JXLSExportRecords(null, List.of(newRecord())),
			        "/templates/records/" + template + ".xlsx");
			List<String> errors = new ArrayList<>();
			RecordEvent imported = importRecord(bytes, false, errors);
			assertEquals(template + " import messages", List.of(), errors);
			assertEquals(template, athlete.getFullName(), imported.getAthleteName());
			assertEquals(template, athlete.getDisplayFullName(), imported.getPreferredAthleteName());
		}
	}

	@Test
	public void storedRecordsAreExportedWithBothNames() throws Exception {
		RecordEvent withoutPreferredName = newRecord();
		withoutPreferredName.setPreferredAthleteName(null);
		new RecordDefinitionReader().importParsedRecords(List.of(withoutPreferredName), "before.xlsx", "before");
		assertNull(storedRecord(RecordRepository.findAll()).getPreferredAthleteName());

		byte[] bytes = generate(new JXLSExportRecords(null, List.of(newRecord())),
		        "/templates/records/dataExchange_groups.xlsx");
		RecordEvent imported = importRecord(bytes, false, new ArrayList<>());
		new RecordDefinitionReader().importParsedRecords(List.of(imported), "records.xlsx", "records");
		assertEquals("the imported record replaces the previous one", athlete.getDisplayFullName(),
		        storedRecord(RecordRepository.findAll()).getPreferredAthleteName());

		try (InputStream database = new CompetitionDataV2().fromDatabase().exportData()) {
			RecordEvent exported = storedRecord(new CompetitionDataV2().importData(database).getRecords());
			assertEquals("database export", athlete.getFullName(), exported.getAthleteName());
			assertEquals("database export", athlete.getDisplayFullName(), exported.getPreferredAthleteName());
		}
	}

	private static RecordEvent storedRecord(List<RecordEvent> records) {
		List<RecordEvent> matches = records.stream().filter(r -> "TEST".equals(r.getRecordFederation())).toList();
		assertEquals(1, matches.size());
		return matches.get(0);
	}

	@Test
	public void recordListsShowTheNameOfTheirTemplate() throws Exception {
		RecordEvent registrationNameOnly = newRecord();
		registrationNameOnly.setAthleteName("OTHER, Holder");
		registrationNameOnly.setPreferredAthleteName(null);
		registrationNameOnly.setRecordLift(Ranking.CLEANJERK);
		for (String suffix : List.of("groups", "sheets")) {
			List<RecordEvent> records = List.of(newRecord(), registrationNameOnly);
			List<String> display = cells(new JXLSExportRecords(null, records),
			        "/templates/records/display_" + suffix + ".xlsx");
			assertTrue(suffix + display, display.contains(athlete.getFullName()));
			assertFalse(suffix + display, display.contains(athlete.getDisplayFullName()));

			List<String> preferred = cells(new JXLSExportRecords(null, records),
			        "/templates/records/preferred_" + suffix + ".xlsx");
			assertTrue(suffix + preferred, preferred.contains(athlete.getDisplayFullName()));
			assertFalse(suffix + preferred, preferred.contains(athlete.getFullName()));
			assertTrue("no preferred name: registration name", preferred.contains("OTHER, Holder"));
			assertEquals("same layout", display.size(), preferred.size());
		}
	}

	@Test
	public void recordsWithoutPreferredNameColumnAreImported() throws Exception {
		byte[] bytes = generate(new JXLSExportRecords(null, List.of(newRecord())),
		        "/templates/records/dataExchange_groups.xlsx");
		List<String> errors = new ArrayList<>();
		RecordEvent imported = importRecord(bytes, true, errors);
		assertEquals("a missing column is not an error", List.of(), errors);
		assertEquals(athlete.getFullName(), imported.getAthleteName());
		assertNull(imported.getPreferredAthleteName());
	}

	@Test
	public void otherDocumentsKeepRegistrationName() throws Exception {
		Map<String, Supplier<JXLSWorkbookStreamSource>> documents = Map.of(
		        "cards/Card-A4", JXLSCardsDocs::new,
		        "weighin/WeighInForm-A4", JXLSWeighInSheet::new,
		        "jury/Jury-A4", JXLSJurySheet::new,
		        "protocol/Protocol-A4", JXLSResultSheet::new);
		for (Entry<String, Supplier<JXLSWorkbookStreamSource>> document : documents.entrySet()) {
			JXLSWorkbookStreamSource source = document.getValue().get();
			source.setGroup(session);
			source.setSortedAthletes(sessionAthletes());
			String text = text(source, "/templates/" + document.getKey() + ".xlsx");
			assertTrue(document.getKey() + "\n" + text, text.contains(athlete.getLastName().toLowerCase()));
			assertFalse(document.getKey(), text.contains(PREFERRED_LAST_NAME.toLowerCase()));
			assertFalse(document.getKey(), text.contains(NOTES.toLowerCase()));
		}
	}

	private static RecordEvent newRecord() {
		RecordEvent record = new RecordEvent();
		record.copyNamesFrom(athlete);
		record.setRecordFederation("TEST");
		record.setRecordName("Test");
		record.setGender(athlete.getGender());
		record.setAgeGrp("SR");
		record.setAgeGrpLower(15);
		record.setAgeGrpUpper(999);
		record.setBwCatLower(0);
		record.setBwCatUpper(999);
		record.setBwCatString("999");
		record.setRecordLift(Ranking.SNATCH);
		record.setRecordValue(100.0D);
		return record;
	}

	private static RecordEvent importRecord(byte[] bytes, boolean dropPreferredName, List<String> errors)
	        throws Exception {
		try (Workbook workbook = WorkbookFactory.create(new ByteArrayInputStream(bytes))) {
			Row header = workbook.getSheetAt(0).getRow(0);
			Cell last = header.getCell(header.getLastCellNum() - 1);
			assertEquals("PreferredName", last.getStringCellValue());
			if (dropPreferredName) {
				for (Row row : workbook.getSheetAt(0)) {
					Cell cell = row.getCell(last.getColumnIndex());
					if (cell != null && row != header) {
						row.removeCell(cell);
					}
				}
				header.removeCell(last);
			}
			List<RecordEvent> records = new RecordDefinitionReader().parseRecordsFromWorkbook(workbook, "test.xlsx",
			        "test", errors);
			assertEquals(1, records.size());
			return records.get(0);
		}
	}

	@Test
	public void emptyRegistrationWorkbookIsGenerated() throws Exception {
		assertFalse(cells(new JXLSRegistrationEmptyExport(), null).isEmpty());
	}

	private static List<Athlete> sessionAthletes() {
		return new ArrayList<>(AthleteRepository.findAllByGroupAndWeighIn(session, null));
	}

	private static String text(JXLSWorkbookStreamSource source, String template) throws Exception {
		return String.join("\n", cells(source, template)).toLowerCase();
	}

	private static byte[] generate(JXLSWorkbookStreamSource source, String template) throws Exception {
		if (template != null) {
			InputStream templateStream = PreferredNamesWorkbookTest.class.getResourceAsStream(template);
			assertNotNull(template, templateStream);
			source.setInputStream(templateStream);
		}
		try (InputStream input = source.createInputStream()) {
			return input.readAllBytes();
		}
	}

	private static List<String> cells(JXLSWorkbookStreamSource source, String template) throws Exception {
		byte[] bytes = generate(source, template);
		DataFormatter formatter = new DataFormatter(Locale.ENGLISH);
		List<String> values = new ArrayList<>();
		try (Workbook workbook = WorkbookFactory.create(new ByteArrayInputStream(bytes))) {
			for (Sheet sheet : workbook) {
				for (Row row : sheet) {
					for (Cell cell : row) {
						String value = formatter.formatCellValue(cell);
						if (!value.isBlank()) {
							values.add(value);
						}
					}
				}
			}
		}
		return values;
	}
}
