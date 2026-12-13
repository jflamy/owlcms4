/*******************************************************************************
 * Copyright © 2009-present Jean-François Lamy
 *
 * Licensed under the Non-Profit Open Software License version 3.0  ("NPOSL-3.0")
 * License text at https://opensource.org/licenses/NPOSL-3.0
 *******************************************************************************/
package app.owlcms.tests;

import static org.junit.Assert.assertEquals;

import java.util.Properties;

import org.junit.After;
import org.junit.Test;

import app.owlcms.data.competition.Competition;

/**
 * Tests that the decision and jury display durations are read from the timing properties.
 */
public class TimingConfigTest {

	@After
	public void restoreDefaults() {
		Competition.minimumDownSignalDuration = Competition.DEFAULT_MINIMUM_DOWN_SIGNAL_DURATION;
		Competition.decisionVisibleDuration = Competition.DEFAULT_DECISION_VISIBLE_DURATION;
		Competition.juryDecisionHold = Competition.DEFAULT_JURY_DECISION_HOLD;
		Competition.juryOutcomeCardDuration = 5000;
		Competition.decisionBlockHold = 20000;
	}

	@Test
	public void durationsAreReadFromProperties() {
		Properties props = new Properties();
		props.setProperty("minimumDownSignalDuration", "1200");
		props.setProperty("decisionVisibleDuration", "4000");
		props.setProperty("juryDecisionHold", "2222");
		props.setProperty("juryOutcomeCardDuration", "3333");
		props.setProperty("decisionBlockHold", "4444");

		Competition.applyTimingConfig(props);

		assertEquals(1200, Competition.minimumDownSignalDuration);
		assertEquals(4000, Competition.decisionVisibleDuration);
		assertEquals(2222, Competition.juryDecisionHold);
		assertEquals(3333, Competition.juryOutcomeCardDuration);
		assertEquals(4444, Competition.decisionBlockHold);
	}

	@Test
	public void absentKeysKeepDefaults() {
		Properties props = new Properties();
		props.setProperty("juryDecisionHold", "2222");

		Competition.applyTimingConfig(props);

		assertEquals(Competition.DEFAULT_MINIMUM_DOWN_SIGNAL_DURATION, Competition.minimumDownSignalDuration);
		assertEquals(Competition.DEFAULT_DECISION_VISIBLE_DURATION, Competition.decisionVisibleDuration);
		assertEquals(2222, Competition.juryDecisionHold);
		assertEquals(5000, Competition.juryOutcomeCardDuration);
		assertEquals(20000, Competition.decisionBlockHold);
	}

	@Test
	public void decisionDurationsAreKeptWithinSafetyBounds() {
		Properties props = new Properties();
		props.setProperty("minimumDownSignalDuration", "-1");
		props.setProperty("decisionVisibleDuration", "3499");

		Competition.applyTimingConfig(props);

		assertEquals(0, Competition.minimumDownSignalDuration);
		assertEquals(Competition.DEFAULT_DECISION_VISIBLE_DURATION, Competition.decisionVisibleDuration);

		props.setProperty("minimumDownSignalDuration", "2501");
		Competition.applyTimingConfig(props);

		assertEquals(2500, Competition.minimumDownSignalDuration);
	}
}
