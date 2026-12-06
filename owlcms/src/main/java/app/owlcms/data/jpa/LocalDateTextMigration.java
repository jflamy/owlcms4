/*******************************************************************************
 * Copyright © 2009-present Jean-François Lamy
 *
 * Licensed under the Non-Profit Open Software License version 3.0  ("NPOSL-3.0")
 * License text at https://opensource.org/licenses/NPOSL-3.0
 *******************************************************************************/
package app.owlcms.data.jpa;

import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import javax.persistence.EntityManager;

import org.hibernate.Session;
import org.slf4j.LoggerFactory;

import ch.qos.logback.classic.Logger;

/**
 * Copies legacy SQL DATE columns into their canonical ISO-8601 VARCHAR columns
 * for entities mapped through {@link LocalDateAttributeConverter}.
 */
public final class LocalDateTextMigration {

	private static final Logger logger = (Logger) LoggerFactory.getLogger(LocalDateTextMigration.class);

	private static final List<ColumnMapping> MAPPINGS = List.of(
	        new ColumnMapping("RecordEvent", "birthDate", "isoBirthDate"),
	        new ColumnMapping("RecordEvent", "recordDate", "isoRecordDate"),
	        new ColumnMapping("Competition", "competitionDate", "isoCompetitionDate"),
	        new ColumnMapping("Competition", "competitionEndDate", "isoCompetitionEndDate"));

	private LocalDateTextMigration() {
	}

	public static void migrate(EntityManager em) {
		Session session = em.unwrap(Session.class);
		session.doWork(LocalDateTextMigration::migrateAllColumns);
	}

	private static void migrateAllColumns(Connection connection) throws SQLException {
		for (ColumnMapping mapping : MAPPINGS) {
			migrateColumn(connection, mapping);
		}
	}

	private static void migrateColumn(Connection connection, ColumnMapping mapping) throws SQLException {
		if (!hasColumn(connection, mapping.tableName, mapping.legacyColumn)
		        || !hasColumn(connection, mapping.tableName, mapping.isoColumn)) {
			return;
		}

		List<MigratedRow> rows = new ArrayList<>();
		String selectSql = "SELECT id, " + mapping.legacyColumn + " FROM " + mapping.tableName
		        + " WHERE " + mapping.isoColumn + " IS NULL AND " + mapping.legacyColumn + " IS NOT NULL";
		try (PreparedStatement select = connection.prepareStatement(selectSql);
		        ResultSet rs = select.executeQuery()) {
			while (rs.next()) {
				LocalDate date = readLocalDate(rs, mapping.legacyColumn);
				if (date != null) {
					rows.add(new MigratedRow(rs.getLong("id"), date.toString()));
				}
			}
		}

		if (rows.isEmpty()) {
			return;
		}

		String updateSql = "UPDATE " + mapping.tableName + " SET " + mapping.isoColumn
		        + " = ? WHERE id = ? AND " + mapping.isoColumn + " IS NULL";
		int migratedCount = 0;
		try (PreparedStatement update = connection.prepareStatement(updateSql)) {
			for (MigratedRow row : rows) {
				update.setString(1, row.isoDate);
				update.setLong(2, row.id);
				migratedCount += update.executeUpdate();
			}
		}

		logger.info("LocalDateTextMigration: migrated {} {}.{} -> {}",
		        migratedCount, mapping.tableName, mapping.legacyColumn, mapping.isoColumn);
	}

	private static LocalDate readLocalDate(ResultSet rs, String columnName) throws SQLException {
		try {
			LocalDate date = rs.getObject(columnName, LocalDate.class);
			if (date != null) {
				return date;
			}
		} catch (SQLException | AbstractMethodError ignored) {
			// Fall back to JDBC Date if driver does not support getObject(..., LocalDate.class)
		}
		Date sqlDate = rs.getDate(columnName);
		return sqlDate == null ? null : sqlDate.toLocalDate();
	}

	private static boolean hasColumn(Connection connection, String tableName, String columnName) throws SQLException {
		DatabaseMetaData metadata = connection.getMetaData();
		try (ResultSet columns = metadata.getColumns(null, null, "%", "%")) {
			while (columns.next()) {
				String existingTable = columns.getString("TABLE_NAME");
				String existingColumn = columns.getString("COLUMN_NAME");
				if (tableName.equalsIgnoreCase(existingTable) && columnName.equalsIgnoreCase(existingColumn)) {
					return true;
				}
			}
		}
		return false;
	}

	private record ColumnMapping(String tableName, String legacyColumn, String isoColumn) {
	}

	private record MigratedRow(long id, String isoDate) {
	}
}
