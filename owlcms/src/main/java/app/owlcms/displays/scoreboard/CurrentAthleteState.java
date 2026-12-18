/*******************************************************************************
 * Copyright © 2009-present Jean-François Lamy
 *
 * Licensed under the Non-Profit Open Software License version 3.0  ("NPOSL-3.0")
 * License text at https://opensource.org/licenses/NPOSL-3.0
 *******************************************************************************/
package app.owlcms.displays.scoreboard;

import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

import app.owlcms.utils.JsonUtils;

/** Immutable state published atomically to the current-athlete displays. */
final class CurrentAthleteState {

	private final ArrayNode athletes;
	private final ArrayNode cjIndicatorClasses;
	private final ArrayNode cjIndicators;
	private final ArrayNode decisions;
	private final String fullName;
	private final String groupDescription;
	private final ArrayNode juryDecisions;
	private final String juryLabel;
	private final String lift;
	private final String verdict;
	private final String verdictRule;
	private final String verdictText;
	private final String mode;
	private final long sequence;
	private final boolean showAthleteClock;
	private final boolean showAttemptResults;
	private final boolean showBreakClock;
	private final boolean review;
	private final boolean showDecisions;
	private final boolean showDetails;
	private final ArrayNode snIndicatorClasses;
	private final ArrayNode snIndicators;
	private final int startNumber;
	private final String team;
	private final String weight;

	private CurrentAthleteState(Builder builder) {
		this.athletes = copyArray(builder.athletes);
		this.cjIndicatorClasses = copyArray(builder.cjIndicatorClasses);
		this.cjIndicators = copyArray(builder.cjIndicators);
		this.decisions = copyArray(builder.decisions);
		this.fullName = builder.fullName;
		this.groupDescription = builder.groupDescription;
		this.juryDecisions = copyArray(builder.juryDecisions);
		this.juryLabel = builder.juryLabel;
		this.lift = builder.lift;
		this.verdict = builder.verdict;
		this.verdictRule = builder.verdictRule;
		this.verdictText = builder.verdictText;
		this.mode = builder.mode;
		this.sequence = builder.sequence;
		this.showAthleteClock = builder.showAthleteClock;
		this.showAttemptResults = builder.showAttemptResults;
		this.showBreakClock = builder.showBreakClock;
		this.review = builder.review;
		this.showDecisions = builder.showDecisions;
		this.showDetails = builder.showDetails;
		this.snIndicatorClasses = copyArray(builder.snIndicatorClasses);
		this.snIndicators = copyArray(builder.snIndicators);
		this.startNumber = builder.startNumber;
		this.team = builder.team;
		this.weight = builder.weight;
	}

	static Builder builder(long sequence, String mode) {
		return new Builder(sequence, mode);
	}

	boolean isCurrentAthlete() {
		return "CURRENT_ATHLETE".equals(this.mode);
	}

	CurrentAthleteState withDecision(long sequence) {
		Builder builder = builder(sequence, this.mode)
		        .athletes(this.athletes)
		        .cjIndicatorClasses(this.cjIndicatorClasses)
		        .cjIndicators(this.cjIndicators)
		        .decisions(this.decisions)
		        .fullName(this.fullName)
		        .groupDescription(this.groupDescription)
		        .lift(this.lift)
		        .showAthleteClock(false)
		        .showAttemptResults(this.showAttemptResults)
		        .showBreakClock(false)
		        .showDecisions(true)
		        .showDetails(this.showDetails)
		        .snIndicatorClasses(this.snIndicatorClasses)
		        .snIndicators(this.snIndicators)
		        .startNumber(this.startNumber)
		        .team(this.team);
		builder.weight = this.weight;
		return builder.build();
	}

	ObjectNode toJson() {
		ObjectNode state = JsonUtils.object();
		state.set("athletes", copyArray(this.athletes));
		state.set("cjIndicatorClasses", copyArray(this.cjIndicatorClasses));
		state.set("cjIndicators", copyArray(this.cjIndicators));
		state.set("decisions", copyArray(this.decisions));
		state.put("fullName", this.fullName);
		state.put("groupDescription", this.groupDescription);
		state.set("juryDecisions", copyArray(this.juryDecisions));
		state.put("juryLabel", this.juryLabel);
		state.put("lift", this.lift);
		state.put("mode", this.mode);
		state.put("review", this.review);
		state.put("sequence", this.sequence);
		state.put("showAthleteClock", this.showAthleteClock);
		state.put("showAttemptResults", this.showAttemptResults);
		state.put("showBreakClock", this.showBreakClock);
		state.put("showDecisions", this.showDecisions);
		state.put("showDetails", this.showDetails);
		state.set("snIndicatorClasses", copyArray(this.snIndicatorClasses));
		state.set("snIndicators", copyArray(this.snIndicators));
		state.put("startNumber", this.startNumber);
		state.put("team", this.team);
		state.put("verdict", this.verdict);
		state.put("verdictRule", this.verdictRule);
		state.put("verdictText", this.verdictText);
		state.put("weight", this.weight);
		return state;
	}

	private static ArrayNode copyArray(ArrayNode array) {
		return array.deepCopy();
	}

	static final class Builder {

		private ArrayNode athletes = JsonUtils.array();
		private ArrayNode cjIndicatorClasses = JsonUtils.array();
		private ArrayNode cjIndicators = JsonUtils.array();
		private ArrayNode decisions = JsonUtils.array();
		private String fullName = "";
		private String groupDescription = "";
		private ArrayNode juryDecisions = JsonUtils.array();
		private String juryLabel = "";
		private String lift = "";
		private String verdict = "";
		private String verdictRule = "";
		private String verdictText = "";
		private final String mode;
		private final long sequence;
		private boolean showAthleteClock;
		private boolean showAttemptResults;
		private boolean showBreakClock;
		private boolean review;
		private boolean showDecisions;
		private boolean showDetails;
		private ArrayNode snIndicatorClasses = JsonUtils.array();
		private ArrayNode snIndicators = JsonUtils.array();
		private int startNumber;
		private String team = "";
		private String weight = "";

		private Builder(long sequence, String mode) {
			this.sequence = sequence;
			this.mode = valueOrEmpty(mode);
		}

		Builder athletes(ArrayNode athletes) {
			this.athletes = athletes != null ? athletes : JsonUtils.array();
			return this;
		}

		CurrentAthleteState build() {
			return new CurrentAthleteState(this);
		}

		Builder cjIndicatorClasses(ArrayNode cjIndicatorClasses) {
			this.cjIndicatorClasses = cjIndicatorClasses != null ? cjIndicatorClasses : JsonUtils.array();
			return this;
		}

		Builder cjIndicators(ArrayNode cjIndicators) {
			this.cjIndicators = cjIndicators != null ? cjIndicators : JsonUtils.array();
			return this;
		}

		Builder decisions(ArrayNode decisions) {
			this.decisions = decisions != null ? decisions : JsonUtils.array();
			return this;
		}

		Builder fullName(String fullName) {
			this.fullName = valueOrEmpty(fullName);
			return this;
		}

		Builder groupDescription(String groupDescription) {
			this.groupDescription = valueOrEmpty(groupDescription);
			return this;
		}

		/** The jury circles next to the referee lights: empty, voted, white or red; none when there is no jury. */
		Builder juryDecisions(ArrayNode juryDecisions) {
			this.juryDecisions = juryDecisions != null ? juryDecisions : JsonUtils.array();
			return this;
		}

		/** The review stage, or the jury verdict. */
		Builder juryLabel(String juryLabel) {
			this.juryLabel = valueOrEmpty(juryLabel);
			return this;
		}

		/** The lights, jury circles and label come from the decision section state machine. */
		Builder review(boolean review) {
			this.review = review;
			return this;
		}

		Builder lift(String lift) {
			this.lift = valueOrEmpty(lift);
			return this;
		}

		/** The jury verdict ("good", "fail" or empty before it is given), its wording and its reason. */
		Builder verdict(Boolean good, String text, String rule) {
			this.verdict = good == null ? "" : good ? "good" : "fail";
			this.verdictText = valueOrEmpty(text);
			this.verdictRule = valueOrEmpty(rule);
			return this;
		}

		Builder showAthleteClock(boolean showAthleteClock) {
			this.showAthleteClock = showAthleteClock;
			return this;
		}

		Builder showAttemptResults(boolean showAttemptResults) {
			this.showAttemptResults = showAttemptResults;
			return this;
		}

		Builder showBreakClock(boolean showBreakClock) {
			this.showBreakClock = showBreakClock;
			return this;
		}

		Builder showDecisions(boolean showDecisions) {
			this.showDecisions = showDecisions;
			return this;
		}

		Builder showDetails(boolean showDetails) {
			this.showDetails = showDetails;
			return this;
		}

		Builder snIndicatorClasses(ArrayNode snIndicatorClasses) {
			this.snIndicatorClasses = snIndicatorClasses != null ? snIndicatorClasses : JsonUtils.array();
			return this;
		}

		Builder snIndicators(ArrayNode snIndicators) {
			this.snIndicators = snIndicators != null ? snIndicators : JsonUtils.array();
			return this;
		}

		Builder startNumber(Integer startNumber) {
			this.startNumber = startNumber != null ? startNumber : 0;
			return this;
		}

		Builder team(String team) {
			this.team = valueOrEmpty(team);
			return this;
		}

		Builder weight(Integer weight) {
			this.weight = weight != null && weight > 0 ? weight.toString() : "";
			return this;
		}

		private static String valueOrEmpty(String value) {
			return value != null ? value : "";
		}
	}
}