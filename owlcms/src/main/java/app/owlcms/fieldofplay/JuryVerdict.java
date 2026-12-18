/*******************************************************************************
 * Copyright © 2009-present Jean-François Lamy
 *
 * Licensed under the Non-Profit Open Software License version 3.0  ("NPOSL-3.0")
 * License text at https://opensource.org/licenses/NPOSL-3.0
 *******************************************************************************/
package app.owlcms.fieldofplay;

import app.owlcms.data.athlete.Athlete;

/**
 * The jury decision that displays are showing.
 *
 * @param reasonCode the reason given, null if none (see JuryRejectionReasons)
 * @param lights     the lights left on with the verdict: none when the Jury Chair decided against the vote
 * @param shownUntil when the verdict goes away, in {@link System#currentTimeMillis()} time
 */
public record JuryVerdict(Athlete athlete, boolean good, Integer reasonCode, boolean newRecord, ReviewLights lights,
        long shownUntil) {
}
