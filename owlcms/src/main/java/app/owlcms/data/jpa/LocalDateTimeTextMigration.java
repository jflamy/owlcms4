/*******************************************************************************
 * Copyright © 2009-present Jean-François Lamy
 *
 * Licensed under the Non-Profit Open Software License version 3.0  ("NPOSL-3.0")
 * License text at https://opensource.org/licenses/NPOSL-3.0
 *******************************************************************************/
package app.owlcms.data.jpa;

import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import javax.persistence.EntityManager;

import org.hibernate.Session;
import org.slf4j.LoggerFactory;

import ch.qos.logback.classic.Logger;

/**
 * Copies legacy SQL TIMESTAMP columns into their canonical millisecond ISO-8601
 * VARCHAR(23) columns for entities mapped through {@link LocalDateTimeAttributeConverter}.
 */
public final class LocalDateTimeTextMigration {

	private static final Logger logger = (Logger) LoggerFactory.getLogger(LocalDateTimeTextMigration.class);

	private static final List<ColumnMapping> ID_KEYED_MAPPINGS = List.of(
	        new ColumnMapping("Athlete", "snatch1LiftTime", "isoSnatch1LiftTime"),
	        new ColumnMapping("Athlete", "snatch2LiftTime", "isoSnatch2LiftTime"),
	        new ColumnMapping("Athlete", "snatch3LiftTime", "isoSnatch3LiftTime"),
	        new ColumnMapping("Athlete", "cleanJerk1LiftTime", "isoCleanJerk1LiftTime"),
	        new ColumnMapping("Athlete", "cleanJerk2LiftTime", "isoCleanJerk2LiftTime"),
	        new ColumnMapping("Athlete", "cleanJerk3LiftTime", "isoCleanJerk3LiftTime"),
	        new ColumnMapping("CompetitionGroup", "competitionTime", "isoCompetitionTime"),
	        new ColumnMapping("CompetitionGroup", "weighInTime", "isoWeighInTime"),
	        new ColumnMapping("CompetitionGroup", "firstSnatchTime", "isoFirstSnatchTime"),
	        new ColumnMapping("CompetitionGroup", "firstCJTime", "isoFirstCJTime"),
	        new ColumnMapping("CompetitionGroup", "lastSnatchDecisionTime", "isoLastSnatchDecisionTime"),
	        new ColumnMapping("CompetitionGroup", "lastCJDecisionTime", "isoLastCJDecisionTime"));

	private LocalDateTimeTextMigration() {
	}

	public static void migrate(EntityManager em) {
		Session session = em.unwrap(Session.class);
		session.doWork(LocalDateTimeTextMigration::migrateAllColumns);
	}

	private static void migrateAllColumns(Connection connection) throws SQLException {
		for (ColumnMapping mapping : ID_KEYED_MAPPINGS) {
			migrateIdKeyedColumn(connection, mapping);
		}
		migrateAccountTokenCreatedAt(connection);
	}

	private static void migrateIdKeyedColumn(Connection connection, ColumnMapping mapping) throws SQLException {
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
				LocalDateTime dateTime = readLocalDateTime(rs, mapping.legacyColumn);
				if (dateTime != null) {
					rows.add(new MigratedRow(rs.getLong("id"), LocalDateTimeAttributeConverter.format(dateTime)));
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
				update.setString(1, row.isoDateTime);
				update.setLong(2, row.id);
				migratedCount += update.executeUpdate();
			}
		}

		logger.info("LocalDateTimeTextMigration: migrated {} {}.{} -> {}",
		        migratedCount, mapping.tableName, mapping.legacyColumn, mapping.isoColumn);
	}

	private static void migrateAccountTokenCreatedAt(Connection connection) throws SQLException {
		String tableName = "UserAccount_tokens";
		if (!hasColumn(connection, tableName, "createdAt")
		        || !hasColumn(connection, tableName, "isoCreatedAt")) {
			return;
		}

		List<MigratedTokenRow> rows = new ArrayList<>();
		String selectSql = "SELECT UserAccount_id, tokenId, createdAt FROM " + tableName
		        + " WHERE isoCreatedAt IS NULL AND createdAt IS NOT NULL";
		try (PreparedStatement select = connection.prepareStatement(selectSql);
		        ResultSet rs = select.executeQuery()) {
			while (rs.next()) {
				LocalDateTime dateTime = readLocalDateTime(rs, "createdAt");
				if (dateTime != null) {
					rows.add(new MigratedTokenRow(
					        rs.getLong("UserAccount_id"),
					        rs.getString("tokenId"),
					        LocalDateTimeAttributeConverter.format(dateTime)));
				}
			}
		}

		if (rows.isEmpty()) {
			return;
		}

		String updateSql = "UPDATE " + tableName
		        + " SET isoCreatedAt = ? WHERE UserAccount_id = ? AND tokenId = ? AND isoCreatedAt IS NULL";
		int migratedCount = 0;
		try (PreparedStatement update = connection.prepareStatement(updateSql)) {
			for (MigratedTokenRow row : rows) {
				update.setString(1, row.isoDateTime);
				update.setLong(2, row.userAccountId);
				update.setString(3, row.tokenId);
				migratedCount += update.executeUpdate();
			}
		}

		logger.info("LocalDateTimeTextMigration: migrated {} {}.createdAt -> isoCreatedAt",
		        migratedCount, tableName);
	}

	private static LocalDateTime readLocalDateTime(ResultSet rs, String columnName) throws SQLException {
		try {
			LocalDateTime dateTime = rs.getObject(columnName, LocalDateTime.class);
			if (dateTime != null) {
				return dateTime;
			}
		} catch (SQLException | AbstractMethodError ignored) {
			// Fall back to JDBC Timestamp if driver does not support getObject(..., LocalDateTime.class)
		}
		Timestamp timestamp = rs.getTimestamp(columnName);
		return timestamp == null ? null : timestamp.toLocalDateTime();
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

	private record MigratedRow(long id, String isoDateTime) {
	}

	private record MigratedTokenRow(long userAccountId, String tokenId, String isoDateTime) {
	}
}
