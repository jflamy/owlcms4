/*******************************************************************************
 * Copyright © 2009-present Jean-François Lamy
 *
 * Licensed under the Non-Profit Open Software License version 3.0  ("NPOSL-3.0")
 * License text at https://opensource.org/licenses/NPOSL-3.0
 *******************************************************************************/
package app.owlcms.data.jpa;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

import javax.persistence.AttributeConverter;
import javax.persistence.Converter;

/**
 * Stores {@link LocalDateTime} values as fixed-width millisecond ISO-8601 strings
 * ({@code yyyy-MM-dd'T'HH:mm:ss.SSS}) so persistence never goes through
 * {@link java.sql.Timestamp}, {@link java.time.Instant}, or the JVM default timezone.
 */
@Converter(autoApply = true)
public class LocalDateTimeAttributeConverter implements AttributeConverter<LocalDateTime, String> {

	public static final int COLUMN_LENGTH = 23;
	private static final DateTimeFormatter ISO_MILLIS = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSS");

	public static String format(LocalDateTime attribute) {
		return attribute == null ? null : ISO_MILLIS.format(attribute);
	}

	@Override
	public String convertToDatabaseColumn(LocalDateTime attribute) {
		return format(attribute);
	}

	@Override
	public LocalDateTime convertToEntityAttribute(String dbData) {
		if (dbData == null) {
			return null;
		}
		String trimmed = dbData.trim();
		if (trimmed.isEmpty()) {
			return null;
		}
		return LocalDateTime.parse(trimmed);
	}
}
