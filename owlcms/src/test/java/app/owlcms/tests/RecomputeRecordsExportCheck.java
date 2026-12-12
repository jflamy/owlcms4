/*******************************************************************************
 * Copyright © 2009-present Jean-François Lamy
 *
 * Licensed under the Non-Profit Open Software License version 3.0  ("NPOSL-3.0")
 * License text at https://opensource.org/licenses/NPOSL-3.0
 *******************************************************************************/
package app.owlcms.tests;

import static org.junit.Assume.assumeTrue;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.TreeSet;
import java.util.UUID;

import org.junit.After;
import org.junit.Test;

import app.owlcms.audit.AuditOrigin;
import app.owlcms.data.athlete.LiftTimeEstimator.Estimate;
import app.owlcms.data.competition.Competition;
import app.owlcms.data.config.Config;
import app.owlcms.data.export.CompetitionData;
import app.owlcms.data.jpa.JPAService;
import app.owlcms.data.records.RecordEvent;
import app.owlcms.data.records.RecordRepository;
import app.owlcms.data.records.RecordRepository.OrderConflict;
import app.owlcms.data.records.RecordRepository.RecomputeResult;

/**
 * Manual check: restore a database export, recompute the new records with its own record definitions, and list the
 * provisional records that differ. Run with -Dowlcms.recomputeCheck.database=export.json
 */
public class RecomputeRecordsExportCheck {

	private static final String DATABASE_PROPERTY = "owlcms.recomputeCheck.database";
	private String originalJdbcUrl;

	@After
	public void tearDown() {
		Competition.setCurrent(null);
		JPAService.close();
		if (originalJdbcUrl == null) {
			System.clearProperty("JDBC_DATABASE_URL");
		} else {
			System.setProperty("JDBC_DATABASE_URL", originalJdbcUrl);
		}
	}

	@Test
	public void recomputeExport() throws Exception {
		String databaseValue = System.getProperty(DATABASE_PROPERTY);
		assumeTrue("Set -D" + DATABASE_PROPERTY, databaseValue != null);
		TestStartup.init();
		JPAService.close();
		Competition.setCurrent(null);
		originalJdbcUrl = System.getProperty("JDBC_DATABASE_URL");
		System.setProperty("JDBC_DATABASE_URL",
		        "jdbc:h2:mem:recomputeCheck-" + UUID.randomUUID() + ";DB_CLOSE_DELAY=-1;TRACE_LEVEL_FILE=0");
		JPAService.init(true, true);
		Config.initConfig();
		try (InputStream input = Files.newInputStream(Path.of(databaseValue))) {
			new CompetitionData().restore(input);
		}

		TreeSet<String> before = keys(newRecords());
		RecomputeResult result = RecordRepository.recomputeNewRecords(AuditOrigin.system("recompute export check"));
		TreeSet<String> after = keys(newRecords());

		System.out.println("CHECK provisional records before=" + before.size() + " after=" + after.size());
		for (Estimate e : result.estimates()) {
			System.out.println("CHECK estimate " + e.athlete().getShortName() + " lift " + e.liftNo() + " "
			        + e.athlete().getActualLiftOrNull(e.liftNo()) + " at " + e.time() + " window " + e.earliest()
			        + ".." + e.latest() + " basis " + e.basis());
		}
		for (OrderConflict c : result.conflicts()) {
			System.out.println("CHECK conflict " + c.estimate().athlete().getShortName() + " lift "
			        + c.estimate().liftNo() + " vs " + c.other().getShortName() + " lift " + c.otherLiftNo() + " at "
			        + c.otherTime() + " records " + c.records().size());
		}
		for (String k : before) {
			if (!after.contains(k)) {
				System.out.println("CHECK only before: " + k);
			}
		}
		for (String k : after) {
			if (!before.contains(k)) {
				System.out.println("CHECK only after:  " + k);
			}
		}
	}

	private static List<RecordEvent> newRecords() {
		return JPAService.runInTransaction(em -> em.createQuery(
		        "SELECT rec FROM RecordEvent rec WHERE rec.groupNameString IS NOT NULL AND TRIM(BOTH ' ' FROM rec.groupNameString) <> ''",
		        RecordEvent.class).getResultList());
	}

	private static TreeSet<String> keys(List<RecordEvent> records) {
		TreeSet<String> keys = new TreeSet<>();
		for (RecordEvent r : records) {
			keys.add(r.getRecordFederation() + " | " + r.getRecordName() + " | " + r.getAgeGrp() + " | "
			        + r.getGender() + " | " + r.getBwCatString() + " | " + r.getRecordLift() + " | "
			        + r.getRecordValue() + " | " + r.getAthleteName() + " | " + r.getGroupNameString());
		}
		return keys;
	}
}
