/*******************************************************************************
 * Copyright © 2009-present Jean-François Lamy
 *
 * Licensed under the Non-Profit Open Software License version 3.0  ("NPOSL-3.0")
 * License text at https://opensource.org/licenses/NPOSL-3.0
 *******************************************************************************/
package app.owlcms.data.jpa;

import java.time.LocalDate;

import javax.persistence.AttributeConverter;
import javax.persistence.Converter;

/**
 * Persists {@link LocalDate} values as ISO-8601 civil date strings ({@code YYYY-MM-DD}).
 *
 * A {@code LocalDate} such as a record date, birth date, or competition date is a
 * calendar date, not an instant in time. Storing it as text bypasses Hibernate's
 * {@code java.sql.Date} / {@code Instant} conversion and guarantees that the
 * stored date never shifts with the JVM timezone.
 */
@Converter(autoApply = true)
public class LocalDateAttributeConverter implements AttributeConverter<LocalDate, String> {

	@Override
	public String convertToDatabaseColumn(LocalDate locDate) {
		return locDate == null ? null : locDate.toString();
	}

	@Override
	public LocalDate convertToEntityAttribute(String dbData) {
		if (dbData == null || dbData.isBlank()) {
			return null;
		}
		return LocalDate.parse(dbData.trim());
	}
}