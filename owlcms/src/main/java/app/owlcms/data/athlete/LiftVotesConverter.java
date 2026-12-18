/*******************************************************************************
 * Copyright © 2009-present Jean-François Lamy
 *
 * Licensed under the Non-Profit Open Software License version 3.0  ("NPOSL-3.0")
 * License text at https://opensource.org/licenses/NPOSL-3.0
 *******************************************************************************/
package app.owlcms.data.athlete;

import javax.persistence.AttributeConverter;

import org.slf4j.LoggerFactory;

import ch.qos.logback.classic.Logger;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

/** Stores {@link LiftVotes} as JSON text. */
public class LiftVotesConverter implements AttributeConverter<LiftVotes, String> {
	private static final ObjectMapper MAPPER = new ObjectMapper();
	private static final Logger logger = (Logger) LoggerFactory.getLogger(LiftVotesConverter.class);

	@Override
	public String convertToDatabaseColumn(LiftVotes votes) {
		return votes == null || votes.isEmpty() ? null : MAPPER.writeValueAsString(votes);
	}

	@Override
	public LiftVotes convertToEntityAttribute(String json) {
		if (json == null || json.isBlank()) {
			return null;
		}
		try {
			return MAPPER.readValue(json, LiftVotes.class);
		} catch (JacksonException e) {
			logger./**/warn("unreadable lift votes ignored: {} {}", e.getMessage(), json);
			return null;
		}
	}
}
