/*******************************************************************************
 * Copyright © 2009-present Jean-François Lamy
 *
 * Licensed under the Non-Profit Open Software License version 3.0  ("NPOSL-3.0")
 * License text at https://opensource.org/licenses/NPOSL-3.0
 *******************************************************************************/
package app.owlcms.data.athlete;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonValue;

/**
 * The votes and jury decision on each lift of an athlete, keyed by lift number (1 to 6). In the lists of votes, true is
 * a white light, false a red light, and null a person who did not vote. A list is absent when the group was not asked,
 * or when its votes were not kept. Instances are immutable: every change returns a new instance, so that the persistence
 * layer sees it.
 */
public final class LiftVotes {

	public static final String CHALLENGE = "challenge";
	public static final String DELIBERATION = "deliberation";

	/** the decision is the result of a completed review vote */
	public static final String VOTE = "VOTE";
	/** the Jury Chair entered the decision without following a completed vote */
	public static final String CHAIR = "CHAIR";
	/** the decision was entered by the announcer on behalf of the jury */
	public static final String ANNOUNCER = "ANNOUNCER";

	private static final LiftVotes EMPTY = new LiftVotes(Map.of());

	/** The votes on the lift before any review. */
	@JsonInclude(JsonInclude.Include.NON_NULL)
	@JsonIgnoreProperties(ignoreUnknown = true)
	public record Votes(List<Boolean> referees, List<Boolean> jury) {
		public Votes {
			referees = copy(referees);
			jury = copy(jury);
		}
	}

	/**
	 * The review of the lift; only the last completed vote is kept.
	 *
	 * @param type  {@link LiftVotes#CHALLENGE} or {@link LiftVotes#DELIBERATION}
	 * @param size  the number of review voters: 7 for the adjudication panel, otherwise the jury size. Readers rely on
	 *              the lists present, not on the size.
	 * @param round the number of votes completed on the lift, null if none was
	 */
	@JsonInclude(JsonInclude.Include.NON_NULL)
	@JsonIgnoreProperties(ignoreUnknown = true)
	public record Review(String type, int size, Integer round, List<Boolean> referees, List<Boolean> jury) {
		public Review {
			referees = copy(referees);
			jury = copy(jury);
		}
	}

	/**
	 * The jury decision on the lift.
	 *
	 * @param reason the code of the reason given (see JuryRejectionReasons), null if none
	 * @param source {@link LiftVotes#VOTE}, {@link LiftVotes#CHAIR} or {@link LiftVotes#ANNOUNCER}
	 */
	@JsonInclude(JsonInclude.Include.NON_NULL)
	@JsonIgnoreProperties(ignoreUnknown = true)
	public record Decision(boolean good, Integer reason, String source) {
	}

	@JsonInclude(JsonInclude.Include.NON_NULL)
	@JsonIgnoreProperties(ignoreUnknown = true)
	public record LiftVote(Votes initial, Review review, Decision decision) {
	}

	private final Map<Integer, LiftVote> lifts;

	@JsonCreator(mode = JsonCreator.Mode.DELEGATING)
	public LiftVotes(Map<Integer, LiftVote> lifts) {
		this.lifts = lifts == null ? Map.of() : Collections.unmodifiableMap(new TreeMap<>(lifts));
	}

	public static LiftVotes orEmpty(LiftVotes votes) {
		return votes == null ? EMPTY : votes;
	}

	private static List<Boolean> copy(List<Boolean> votes) {
		// List.copyOf does not accept the null of a person who did not vote
		return votes == null ? null : Collections.unmodifiableList(new ArrayList<>(votes));
	}

	@JsonValue
	public Map<Integer, LiftVote> lifts() {
		return this.lifts;
	}

	public LiftVote lift(int liftNo) {
		return this.lifts.get(liftNo);
	}

	public boolean isEmpty() {
		return this.lifts.isEmpty();
	}

	public LiftVotes without(int liftNo) {
		Map<Integer, LiftVote> changed = new TreeMap<>(this.lifts);
		changed.remove(liftNo);
		return new LiftVotes(changed);
	}

	public LiftVotes withInitialReferees(int liftNo, List<Boolean> referees) {
		LiftVote lift = lift(liftNo);
		List<Boolean> jury = lift != null && lift.initial() != null ? lift.initial().jury() : null;
		return withInitial(liftNo, new Votes(referees, jury));
	}

	public LiftVotes withInitialJury(int liftNo, List<Boolean> jury) {
		LiftVote lift = lift(liftNo);
		List<Boolean> referees = lift != null && lift.initial() != null ? lift.initial().referees() : null;
		return withInitial(liftNo, new Votes(referees, jury));
	}

	/** The jury decision on the lift; the review is null when the decision was entered outside a review. */
	public LiftVotes withDecision(int liftNo, Review review, Decision decision) {
		LiftVote lift = lift(liftNo);
		return with(liftNo, new LiftVote(lift == null ? null : lift.initial(), review, decision));
	}

	private LiftVotes withInitial(int liftNo, Votes initial) {
		LiftVote lift = lift(liftNo);
		return with(liftNo, lift == null ? new LiftVote(initial, null, null)
		        : new LiftVote(initial, lift.review(), lift.decision()));
	}

	private LiftVotes with(int liftNo, LiftVote lift) {
		Map<Integer, LiftVote> changed = new TreeMap<>(this.lifts);
		changed.put(liftNo, lift);
		return new LiftVotes(changed);
	}

	@Override
	public boolean equals(Object other) {
		return this == other || other instanceof LiftVotes votes && this.lifts.equals(votes.lifts);
	}

	@Override
	public int hashCode() {
		return this.lifts.hashCode();
	}

	@Override
	public String toString() {
		return this.lifts.toString();
	}
}
