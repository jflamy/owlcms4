package app.owlcms.tests;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;

import org.eclipse.paho.client.mqttv3.MqttMessage;
import org.junit.After;
import org.junit.AfterClass;
import org.junit.Before;
import org.junit.BeforeClass;
import org.junit.Rule;
import org.junit.rules.TestWatcher;
import org.junit.runner.Description;

import com.google.common.eventbus.Subscribe;

import app.owlcms.components.elements.DecisionElementState;
import app.owlcms.data.athlete.Athlete;
import app.owlcms.data.athlete.AthleteRepository;
import app.owlcms.data.athleteSort.AthleteSorter;
import app.owlcms.data.competition.Competition;
import app.owlcms.data.config.Config;
import app.owlcms.data.config.FeatureSwitch;
import app.owlcms.data.group.Group;
import app.owlcms.data.group.GroupRepository;
import app.owlcms.data.jpa.JPAService;
import app.owlcms.data.platform.Platform;
import app.owlcms.fieldofplay.CountdownType;
import app.owlcms.fieldofplay.FOPEvent;
import app.owlcms.fieldofplay.FOPState;
import app.owlcms.fieldofplay.FieldOfPlay;
import app.owlcms.fieldofplay.MockFieldOfPlay;
import app.owlcms.init.OwlcmsSession;
import app.owlcms.monitors.MQTTMonitor;
import app.owlcms.uievents.BreakType;
import app.owlcms.uievents.JuryDeliberationEventType;
import app.owlcms.uievents.ReviewLabels;
import app.owlcms.uievents.UIEvent;

import tools.jackson.databind.JsonNode;

/**
 * Shared fixture for the jury review tests: a one-athlete session driven by the same FOP events that the referee and
 * jury devices send. The FOP runs in testing mode, so its delays run at once and the scenarios are deterministic; only
 * the UI events (published asynchronously) are awaited. The name does not end in Test, so the suites do not run it.
 */
public abstract class JuryReviewFixture {

	protected static final boolean W = true;
	protected static final boolean R = false;
	protected static Group groupA;
	protected FieldOfPlay fop;
	protected Recorder recorder;
	protected Athlete athlete;

	/** end of {@link #setupSession()} and start of {@link #restoreSettings()}, for the progress line */
	private long setupDone;
	private long teardownStart;

	/**
	 * one progress line per test, with the time spent in the setup, the test and the teardown: Surefire only reports at
	 * the end of each class
	 */
	@Rule
	public final TestWatcher progress = new TestWatcher() {
		private long start;

		@Override
		protected void starting(Description description) {
			this.start = System.currentTimeMillis();
		}

		@Override
		protected void succeeded(Description description) {
			report("PASS", description, null);
		}

		@Override
		protected void failed(Throwable e, Description description) {
			report("FAIL", description, e);
		}

		private void report(String result, Description description, Throwable e) {
			long end = System.currentTimeMillis();
			System.out.println("TEST " + result + " " + description.getTestClass().getSimpleName() + "."
			        + description.getMethodName() + " (" + (end - this.start) + " ms: setup "
			        + (JuryReviewFixture.this.setupDone - this.start) + ", test "
			        + (JuryReviewFixture.this.teardownStart - JuryReviewFixture.this.setupDone) + ", teardown "
			        + (end - JuryReviewFixture.this.teardownStart) + ")" + (e != null ? ": " + e.getMessage() : ""));
		}
	};

	@BeforeClass
	public static void setupTests() {
		long start = System.currentTimeMillis();
		TestStartup.init();
		JPAService.init(true, true);
		Config.initConfig();
		System.out.println("TEST class setup (" + (System.currentTimeMillis() - start) + " ms)");
	}

	@AfterClass
	public static void tearDownTests() {
		JPAService.close();
	}

	@Before
	public void setupSession() {
		TestData.insertInitialData(5, true);
		JPAService.runInTransaction((em) -> {
			groupA = GroupRepository.doFindByName("A", em);
			Group groupB = GroupRepository.doFindByName("B", em);
			Group groupC = GroupRepository.doFindByName("C", em);
			TestData.deleteAllLifters(em);
			TestData.insertSampleLifters(em, 5, groupA, groupB, groupC);
			return null;
		});
		AthleteRepository.resetParticipations(false, true);
		setSwitch(FeatureSwitch.SHOW_DECISIONS_IMMEDIATELY, false);
		Competition.getCurrent().setVideoPlaybackTechnology(true);
		// the competition size caps every platform: allow all sizes
		Competition.getCurrent().setJurySize(5);

		this.fop = MockFieldOfPlay.create(AthleteRepository.findAll(), new MockCountdownTimer(),
		        new MockCountdownTimer());
		OwlcmsSession.setFop(this.fop);
		this.fop.setPlatform(new Platform());
		this.fop.setJurySize(4);
		startSessionWithOneAthlete();
		this.recorder = new Recorder();
		this.fop.getUiEventBus().register(this.recorder);
		this.setupDone = System.currentTimeMillis();
	}

	@After
	public void restoreSettings() {
		this.teardownStart = System.currentTimeMillis();
		setSwitch(FeatureSwitch.AUTOMATIC_BREAK_NO_VPT, false);
		Competition.getCurrent().setVideoPlaybackTechnology(false);
		Competition.getCurrent().setJurySize(0);
	}

	protected long reviewDisplayDoneCount() {
		return this.recorder.all.stream().filter(UIEvent.ReviewDisplayDone.class::isInstance).count();
	}

	protected boolean reviewDisplayDone() {
		return this.recorder.all.stream().anyMatch(UIEvent.ReviewDisplayDone.class::isInstance);
	}

	protected long clockResets() {
		return this.recorder.all.stream().filter(ev -> ev instanceof UIEvent.ResetOnNewClock).count();
	}

	/** a clock start is refused in the current state, the timekeeper is told, and the state does not change */
	protected void assertClockStartRefused(String phase, FOPState expectedState) {
		this.recorder.errors.clear();
		post(new FOPEvent.TimeStarted(new Object()));
		assertEquals(phase + ": the clock does not start", expectedState, this.fop.getState());
		assertTrue(phase + ": the timekeeper is told", this.recorder.await(this.recorder.errors, n -> true));
	}

	protected UIEvent.JuryNotification awaitDeliberationStarted() {
		assertTrue(this.recorder.await(this.recorder.notifications,
		        n -> n.getDeliberationEventType() == JuryDeliberationEventType.START_DELIBERATION));
		return this.recorder.notifications.stream()
		        .filter(n -> n.getDeliberationEventType() == JuryDeliberationEventType.START_DELIBERATION)
		        .findFirst().orElseThrow();
	}

	protected void assertJuryOnlyResultLights(int jurySize, BreakType type) {
		Competition.getCurrent().setVideoPlaybackTechnology(false);
		this.fop.setJurySize(jurySize);
		lift(R, R, W);
		post(new FOPEvent.BreakStarted(type, CountdownType.INDEFINITE, 0, null, true, new Object()));
		assertTrue("the jury-only review vote is open", this.fop.isPanelVoteOpen());
		PanelRenderer boards = new PanelRenderer();
		DecisionElementState boardState = new DecisionElementState(boards);
		boardState.setShowJuryDecisions(true);
		boardState.setFop(this.fop);
		boardState.syncReviewVotes(null);
		assertTrue(boards.await(p -> p.referees().equals(List.of("empty", "empty", "empty"))));

		for (int j = 0; j < jurySize; j++) {
			juryVote(j, j != jurySize - 1);
		}
		assertTrue("the review vote is complete", this.fop.getPanelVoteUpdate(this).isComplete());
		boards.panels.clear();
		boardState.syncReviewVotes(null);
		List<String> expectedJury = new ArrayList<>();
		for (int j = 0; j < jurySize; j++) {
			expectedJury.add(j != jurySize - 1 ? "white" : "red");
		}
		assertTrue("only the jurors' new votes are shown when restoring the completed vote",
		        boards.await(p -> p.referees().equals(List.of("empty", "empty", "empty"))
		                && p.jury().equals(expectedJury)));
		boardState.slavePanelVoteUpdate(this.fop.getPanelVoteUpdate(this));
		assertTrue("no update restores the original referee lights", boards.panels.stream()
		        .allMatch(p -> p.referees().equals(List.of("empty", "empty", "empty"))));
	}

	/** four-member jury without VPT: a lift followed by a manual jury deliberation */
	protected void fourMemberDeliberationWithoutVideo(boolean... refereeVotes) {
		Competition.getCurrent().setVideoPlaybackTechnology(false);
		assertEquals(4, this.fop.getJurySize());
		lift(refereeVotes);
		post(new FOPEvent.BreakStarted(BreakType.JURY, CountdownType.INDEFINITE, 0, null, true, new Object()));
		assertEquals(FOPState.BREAK, this.fop.getState());
	}

	/** seven-person procedure off, a lift followed by a manual jury deliberation */
	protected void juryDeliberation(int jurySize, boolean... refereeVotes) {
		this.fop.setJurySize(jurySize);
		assertFalse(this.fop.isPanelProcedure());
		lift(refereeVotes);
		post(new FOPEvent.BreakStarted(BreakType.JURY, CountdownType.INDEFINITE, 0, null, true, new Object()));
		assertEquals(FOPState.BREAK, this.fop.getState());
	}

	protected void assertNoDecision() {
		assertEquals("the jury votes alone do not decide", FOPState.BREAK, this.fop.getState());
		assertFalse("no decision", this.recorder.notifications.stream()
		        .anyMatch(n -> n.getDeliberationEventType() == JuryDeliberationEventType.BAD_LIFT
		                || n.getDeliberationEventType() == JuryDeliberationEventType.GOOD_LIFT));
	}

	/** the review vote is complete: its result is locked and waits for the Jury Chair */
	protected void assertResultWaitsForTheChair() {
		assertTrue(this.recorder.await(this.recorder.updates, u -> u.isOpen() && u.isComplete()));
		assertNoDecision();
		assertTrue("the result stays open for the Chair", this.fop.isPanelVoteOpen());
	}

	/** the Jury Chair's Confirm Good Lift on the result screen (or Good Lift on the jury box) */
	protected void confirmGoodLift() {
		post(new FOPEvent.JuryDecision(this.fop.getAthleteUnderReview(), new Object(), W, true, null, true));
	}

	protected void assertReviewLabel(String expectedKey) {
		assertEquals(expectedKey, ReviewLabels.key(this.fop.getBreakType(), this.fop));
	}

	protected void fullReview(boolean[] refereeReview, boolean[] juryReview, boolean good) {
		PanelRenderer board = new PanelRenderer();
		DecisionElementState boardState = new DecisionElementState(board);
		boardState.setShowJuryDecisions(true);
		boardState.setFop(this.fop);
		this.fop.getUiEventBus().register(boardState);
		Boolean[] expectedVotes = new Boolean[7];
		for (int i = 0; i < 3; i++) {
			expectedVotes[i] = refereeReview[i];
		}
		for (int i = 0; i < 4; i++) {
			expectedVotes[3 + i] = juryReview[i];
		}
		List<String> expectedRefs = cells(refereeReview);
		List<String> expectedJury = cells(juryReview);

		// phase A: the lift, the jury opposes the referees
		lift(W, W, W);
		juryVotes(R, R, R, R);
		assertPanelReviewBreak();
		// phase B: the review vote
		callForVotes();
		assertTrue(board.await(p -> p.referees().equals(List.of("empty", "empty", "empty"))));
		reviewVotes(refereeReview);
		juryVotes(juryReview);
		assertResultWaitsForTheChair();
		assertTrue("the attempt board reveals the votes as soon as the last one is in, before the decision",
		        board.await(p -> p.referees().equals(expectedRefs) && p.jury().equals(expectedJury)));
		assertFalse("the decision is not flagged as applied before the Chair",
		        this.recorder.updates.stream().anyMatch(UIEvent.PanelVoteUpdate::isPublicReveal));
		if (!good) {
			assertTrue("the vote asks the Jury Control pages for the rule",
			        this.recorder.await(this.recorder.ruleRequests, r -> r.isForVote() && !r.isCancelled()));
			// the Chair gives the rule in the dialog opened by the vote
			post(new FOPEvent.JuryDecision(this.fop.getAthleteUnderReview(), new Object(), R, true, 3));
		} else {
			confirmGoodLift();
		}
		UIEvent.JuryNotification verdict = awaitVerdict();
		assertGoodLift(good);
		assertEquals("lifting resumes automatically", FOPState.CURRENT_ATHLETE_DISPLAYED, this.fop.getState());
		this.fop.expireJuryDecisionCardForTests();
		Boolean[] retainedJuryVotes = this.fop.getJuryMemberDecision();
		for (int i = 0; i < retainedJuryVotes.length; i++) {
			if (i < juryReview.length) {
				assertEquals("jury member " + (i + 1) + "'s vote stays until the next clock",
				        Boolean.valueOf(juryReview[i]), retainedJuryVotes[i]);
			} else {
				assertNull("unused jury slots stay empty", retainedJuryVotes[i]);
			}
		}

		long clockResets = this.recorder.all.stream().filter(UIEvent.ResetOnNewClock.class::isInstance).count();
		post(new FOPEvent.TimeStarted(new Object()));
		assertEquals("the next clock starts", FOPState.TIME_RUNNING, this.fop.getState());
		assertTrue("the next clock publishes the decision reset", awaitCondition(() -> this.recorder.all.stream()
		        .filter(UIEvent.ResetOnNewClock.class::isInstance).count() > clockResets));
		for (Boolean vote : this.fop.getJuryMemberDecision()) {
			assertNull("the next clock clears the jury votes", vote);
		}

		List<UIEvent> events = settledEvents();
		String trace = trace(events);
		assertInOrder(events, trace,
		        // phase A
		        step("referee decision WWW", UIEvent.Decision.class,
		                d -> Boolean.TRUE.equals(d.decision) && Boolean.TRUE.equals(d.ref1)
		                        && Boolean.TRUE.equals(d.ref2) && Boolean.TRUE.equals(d.ref3)),
		        step("jury vote 1", UIEvent.JuryUpdate.class, j -> juryIs(j, R, null, null, null)),
		        step("jury vote 2", UIEvent.JuryUpdate.class, j -> juryIs(j, R, R, null, null)),
		        step("jury vote 3", UIEvent.JuryUpdate.class, j -> juryIs(j, R, R, R, null)),
		        step("jury vote 4", UIEvent.JuryUpdate.class, j -> juryIs(j, R, R, R, R)),
		        step("automatic review break", UIEvent.JuryNotification.class,
		                n -> n.getDeliberationEventType() == JuryDeliberationEventType.START_DELIBERATION),
		        // phase B: the vote call is what summons the referees
		        step("vote called", UIEvent.PanelVoteCalled.class, c -> c.getRef() == 0),
		        step("seven empty cells", UIEvent.PanelVoteUpdate.class,
		                u -> u.isOpen() && votedCount(u) == 0 && u.getVotes() == null),
		        step("referee 1 voted", UIEvent.PanelVoteUpdate.class, u -> refereeVoted(u, 0, 1)),
		        step("referee 2 voted", UIEvent.PanelVoteUpdate.class, u -> refereeVoted(u, 1, 2)),
		        step("referee 3 voted", UIEvent.PanelVoteUpdate.class, u -> refereeVoted(u, 2, 3)),
		        step("juror 1 vote", UIEvent.JuryUpdate.class, j -> juryIs(j, juryReview[0], null, null, null)),
		        step("juror 1 voted", UIEvent.PanelVoteUpdate.class, u -> hidden(u, 4)),
		        step("juror 2 vote", UIEvent.JuryUpdate.class,
		                j -> juryIs(j, juryReview[0], juryReview[1], null, null)),
		        step("juror 2 voted", UIEvent.PanelVoteUpdate.class, u -> hidden(u, 5)),
		        step("juror 3 vote", UIEvent.JuryUpdate.class,
		                j -> juryIs(j, juryReview[0], juryReview[1], juryReview[2], null)),
		        step("juror 3 voted", UIEvent.PanelVoteUpdate.class, u -> hidden(u, 6)),
		        step("juror 4 vote", UIEvent.JuryUpdate.class,
		                j -> juryIs(j, juryReview[0], juryReview[1], juryReview[2], juryReview[3])),
		        step("private reveal at the last vote", UIEvent.PanelVoteUpdate.class,
		                u -> u.isOpen() && u.isComplete() && !u.isPublicReveal()
		                        && Boolean.valueOf(good).equals(u.getMajority())
		                        && Arrays.equals(expectedVotes, u.getVotes())),
		        step("decision flagged as revealed", UIEvent.PanelVoteUpdate.class,
		                u -> u.isPublicReveal() && Arrays.equals(expectedVotes, u.getVotes())),
		        step("vote closed", UIEvent.PanelVoteUpdate.class,
		                u -> !u.isOpen() && u.isComplete() && u.isPublicReveal()),
		        step("decision", UIEvent.JuryNotification.class,
		                n -> n.getDeliberationEventType() == (good ? JuryDeliberationEventType.GOOD_LIFT
		                        : JuryDeliberationEventType.BAD_LIFT)),
		        step("lifting resumes", UIEvent.StartLifting.class, x -> true),
		        step("the next clock clears the jury displays", UIEvent.ResetOnNewClock.class, x -> true));

		// the decision
		assertEquals(good ? null : Integer.valueOf(3), verdict.getReasonCode());
		assertFalse("the result of the vote is not marked as entered by the Chair", verdict.isChairEntered());
		assertFalse("the Speaker is only informed", verdict.isWaitForAnnouncer());
		assertEquals("reversal", !good, Boolean.TRUE.equals(verdict.getReversal()));
		assertEquals(trace, 1, events.stream().filter(e -> e instanceof UIEvent.JuryNotification n
		        && (n.getDeliberationEventType() == JuryDeliberationEventType.GOOD_LIFT
		                || n.getDeliberationEventType() == JuryDeliberationEventType.BAD_LIFT))
		        .count());
		// nothing disclosed early, nothing refused
		long completeIndex = events.indexOf(events.stream()
		        .filter(e -> e instanceof UIEvent.PanelVoteUpdate u && u.isComplete()).findFirst().get());
		assertFalse(trace, events.subList(0, (int) completeIndex).stream()
		        .anyMatch(e -> e instanceof UIEvent.PanelVoteUpdate u && u.getVotes() != null));
		assertTrue(trace, events.stream().noneMatch(e -> e instanceof UIEvent.Notification n
		        && n.getLevel() == UIEvent.Notification.Level.ERROR));
		assertEquals("the rule is asked only for a No Lift", good ? 0 : 1, this.recorder.ruleRequests.size());
		assertEquals("no separate summon: the vote call summons the referees", 0, this.recorder.summons.size());
		assertEquals("the referees are summoned once, by the vote call", 1,
		        this.recorder.voteCalls.stream().filter(c -> c.getRef() == 0).count());

		// the attempt board: who has voted in gray, then the seven votes revealed together
		assertTrue(board.panels.stream().anyMatch(
		        p -> p.referees().equals(List.of("voted", "voted", "voted"))
		                && p.jury().equals(List.of("voted", "voted", "voted", "empty"))));
		assertTrue(board.panels.stream()
		        .anyMatch(p -> p.referees().equals(expectedRefs) && p.jury().equals(expectedJury)));
	}

	/** UI events are delivered asynchronously: wait up to 2 s for the condition */
	protected static boolean awaitCondition(BooleanSupplier condition) {
		long deadline = System.currentTimeMillis() + 2000;
		while (!condition.getAsBoolean()) {
			if (System.currentTimeMillis() > deadline) {
				return false;
			}
			try {
				Thread.sleep(20);
			} catch (InterruptedException e) {
				Thread.currentThread().interrupt();
				return false;
			}
		}
		return true;
	}

	protected record Step(String label, Predicate<UIEvent> matcher) {
	}

	protected static <T extends UIEvent> Step step(String label, Class<T> type, Predicate<T> condition) {
		return new Step(label, e -> type.isInstance(e) && condition.test(type.cast(e)));
	}

	/** the steps occur in this order (other events may come in between) */
	protected static void assertInOrder(List<UIEvent> events, String trace, Step... steps) {
		int index = 0;
		for (Step step : steps) {
			while (index < events.size() && !step.matcher().test(events.get(index))) {
				index++;
			}
			assertTrue("missing or out of order: " + step.label() + "\n" + trace, index < events.size());
			index++;
		}
	}

	/** the recorded UI events in emission order, once delivery has settled */
	protected List<UIEvent> settledEvents() {
		int size = -1;
		while (size != this.recorder.all.size()) {
			size = this.recorder.all.size();
			try {
				Thread.sleep(150);
			} catch (InterruptedException e) {
				Thread.currentThread().interrupt();
			}
		}
		List<UIEvent> events = new ArrayList<>(this.recorder.all);
		events.sort(Comparator.comparingLong(UIEvent::getSequence));
		return events;
	}

	protected static String trace(List<UIEvent> events) {
		StringBuilder sb = new StringBuilder();
		for (UIEvent e : events) {
			sb.append(e.getSequence()).append(' ').append(e.getClass().getSimpleName()).append(' ')
			        .append(describe(e)).append('\n');
		}
		return sb.toString();
	}

	protected static boolean juryIs(UIEvent.JuryUpdate j, Boolean... expected) {
		Boolean[] votes = j.getJuryMemberDecision();
		if (votes == null || votes.length < expected.length || j.getJurySize() != 4) {
			return false;
		}
		return Arrays.equals(expected, Arrays.copyOf(votes, expected.length));
	}

	protected static int votedCount(UIEvent.PanelVoteUpdate u) {
		int n = 0;
		for (boolean v : u.getVoted()) {
			n += v ? 1 : 0;
		}
		return n;
	}

	protected static boolean refereeVoted(UIEvent.PanelVoteUpdate u, int referee, int count) {
		return hidden(u, count) && Integer.valueOf(referee).equals(u.getRefereeUpdated()) && u.getVoted()[referee];
	}

	/** who has voted is known, the values are not */
	protected static boolean hidden(UIEvent.PanelVoteUpdate u, int count) {
		return u.isOpen() && !u.isComplete() && u.getVotes() == null && votedCount(u) == count;
	}

	protected static List<String> cells(boolean[] votes) {
		List<String> cells = new ArrayList<>();
		for (boolean v : votes) {
			cells.add(v ? "white" : "red");
		}
		return cells;
	}

	protected static String describe(UIEvent e) {
		if (e instanceof UIEvent.PanelVoteUpdate u) {
			return "open=" + u.isOpen() + " complete=" + u.isComplete() + " public=" + u.isPublicReveal()
			        + " majority=" + u.getMajority() + " voted=" + Arrays.toString(u.getVoted())
			        + " votes=" + Arrays.toString(u.getVotes()) + " ref=" + u.getRefereeUpdated();
		}
		if (e instanceof UIEvent.JuryNotification n) {
			return n.getDeliberationEventType() + " reason=" + n.getReasonCode() + " chair=" + n.isChairEntered()
			        + " against=" + n.isAgainstVote()
			        + " wait=" + n.isWaitForAnnouncer() + " reversal=" + n.getReversal();
		}
		if (e instanceof UIEvent.SummonRef r) {
			return "ref=" + r.ref;
		}
		if (e instanceof UIEvent.PanelVoteCalled c) {
			return "ref=" + c.getRef();
		}
		if (e instanceof UIEvent.JuryUpdate j) {
			return Arrays.toString(j.getJuryMemberDecision()) + " size=" + j.getJurySize();
		}
		if (e instanceof UIEvent.Decision d) {
			return "decision=" + d.decision + " " + d.ref1 + d.ref2 + d.ref3;
		}
		if (e instanceof UIEvent.BreakStarted b) {
			return "" + b.getBreakType();
		}
		if (e instanceof UIEvent.Notification n) {
			return n.getLevel() + " " + n.getFopEventString();
		}
		return "";
	}

	/** the referees' initial decision on the current athlete's attempt */
	protected void lift(boolean... refereeVotes) {
		post(new FOPEvent.TimeStarted(new Object()));
		assertEquals(FOPState.TIME_RUNNING, this.fop.getState());
		post(new FOPEvent.TimeStopped(new Object()));
		for (int i = 0; i < refereeVotes.length; i++) {
			post(new FOPEvent.DecisionUpdate(new Object(), i, refereeVotes[i]));
		}
		assertNotNull("the lift was recorded", this.fop.getAthleteUnderReview());
	}

	/** a lift followed by four red jury votes: automatic Adjudication Panel Review */
	protected void reviewAfterLift(boolean... refereeVotes) {
		lift(refereeVotes);
		juryVotes(R, R, R, R);
		assertPanelReviewBreak();
	}

	protected void juryVotes(boolean... votes) {
		for (int i = 0; i < votes.length; i++) {
			juryVote(i, votes[i]);
		}
	}

	protected void juryVote(int juror, boolean vote) {
		post(new FOPEvent.JuryMemberDecisionUpdate(new Object(), juror, vote));
	}

	protected void reviewVotes(boolean... votes) {
		for (int i = 0; i < votes.length; i++) {
			post(new FOPEvent.DecisionUpdate(new Object(), i, votes[i]));
		}
	}

	protected void callForVotes() {
		post(new FOPEvent.PanelVoteCalled(new Object()));
	}

	protected void post(FOPEvent e) {
		this.fop.fopEventPost(e);
	}

	protected void assertPanelReviewBreak() {
		assertEquals(FOPState.BREAK, this.fop.getState());
		assertEquals(BreakType.JURY, this.fop.getBreakType());
		assertTrue(this.fop.isPanelReview());
	}

	protected void assertGoodLift(boolean good) {
		Integer lift = this.fop.getAthleteUnderReview().getActualLift(1);
		assertNotNull(lift);
		assertEquals(good, lift > 0);
	}

	protected UIEvent.JuryNotification awaitVerdict() {
		assertTrue("jury decision notification",
		        this.recorder.await(this.recorder.notifications,
		                n -> n.getDeliberationEventType() == JuryDeliberationEventType.GOOD_LIFT
		                        || n.getDeliberationEventType() == JuryDeliberationEventType.BAD_LIFT));
		return this.recorder.notifications.stream()
		        .filter(n -> n.getDeliberationEventType() == JuryDeliberationEventType.GOOD_LIFT
		                || n.getDeliberationEventType() == JuryDeliberationEventType.BAD_LIFT)
		        .findFirst().get();
	}

	protected void startSessionWithOneAthlete() {
		this.fop.testBefore();
		this.fop.loadGroup(groupA, this, true);
		this.fop.testStartLifting(groupA, this.fop);
		List<Athlete> athletes = this.fop.getDisplayOrder();
		Athlete only = athletes.get(0);
		JPAService.runInTransaction(em -> {
			AthleteSorter.testAssignStartNumbers(athletes);
			only.setSnatch1Declaration(Integer.toString(60));
			only.setCleanJerk1Declaration(Integer.toString(80));
			em.merge(only);
			for (int i = 1; i < athletes.size(); i++) {
				Athlete other = athletes.get(i);
				other.setGroup(null);
				em.merge(other);
			}
			em.flush();
			return null;
		});
		this.fop.loadGroup(groupA, this, true);
		this.fop.fopEventPost(new FOPEvent.SwitchGroup(groupA, this));
		this.fop.fopEventPost(new FOPEvent.StartLifting(this));
		assertEquals(FOPState.CURRENT_ATHLETE_DISPLAYED, this.fop.getState());
		this.athlete = this.fop.getCurAthlete();
		assertEquals(0, this.athlete.getAttemptsDone().intValue());
	}

	protected static void setSwitch(FeatureSwitch featureSwitch, boolean enabled) {
		Config config = Config.getCurrent();
		config.setFeatureSwitchValue(featureSwitch, enabled);
		Config.setCurrentTesting(config);
	}

	/** records what the boards are asked to draw for the review vote */
	public static final class PanelRenderer implements DecisionElementState.IDecisionRenderer {
		record Panel(List<String> referees, List<String> jury) {
		}

		final List<Panel> panels = new CopyOnWriteArrayList<>();

		@Override
		public void showPanelVote(UIEvent event, List<String> refereeStates, List<String> juryStates,
		        long generation) {
			this.panels.add(new Panel(refereeStates, juryStates));
		}

		@Override
		public void setEnabled(UIEvent event, boolean enabled) {
		}

		final AtomicInteger resets = new AtomicInteger();

		@Override
		public void resetDecisionDisplay(UIEvent event, long generation) {
			this.resets.incrementAndGet();
		}

		@Override
		public void showDecisionLights(UIEvent event, Boolean decision, Boolean ref1, Boolean ref2, Boolean ref3,
		        boolean singleLight, boolean announcerForced) {
		}

		@Override
		public void showDownSignal(UIEvent.DownSignal event, boolean silent) {
		}

		boolean await(Predicate<Panel> condition) {
			long deadline = System.currentTimeMillis() + 2_000;
			while (System.currentTimeMillis() < deadline) {
				if (this.panels.stream().anyMatch(condition)) {
					return true;
				}
				try {
					Thread.sleep(10);
				} catch (InterruptedException e) {
					Thread.currentThread().interrupt();
					return false;
				}
			}
			return false;
		}
	}

	protected record PublishedMqttMessage(String topic, String payload) {
	}

	protected static Map<String, Integer> platformInfoSizes(JsonNode config) {
		Map<String, Integer> sizes = new LinkedHashMap<>();
		for (JsonNode info : config.get("platformInfo")) {
			sizes.put(info.get("name").asString(), info.get("jurySize").asInt());
		}
		return sizes;
	}

	protected static final class RecordingMqttMonitor extends MQTTMonitor {
		final List<PublishedMqttMessage> published;

		RecordingMqttMonitor(String monitorName, FieldOfPlay fop) {
			this(monitorName, fop, new CopyOnWriteArrayList<>());
		}

		RecordingMqttMonitor(String monitorName, FieldOfPlay fop, List<PublishedMqttMessage> published) {
			super(monitorName, fop);
			this.published = published;
		}

		@Override
		protected void publish(String topic, MqttMessage message) {
			this.published.add(new PublishedMqttMessage(topic,
			        new String(message.getPayload(), StandardCharsets.UTF_8)));
		}
	}

	/** records the UI events that devices, consoles and MQTT react to */
	public static final class Recorder {
		final List<UIEvent.JuryNotification> notifications = new CopyOnWriteArrayList<>();
		final List<UIEvent.SummonRef> summons = new CopyOnWriteArrayList<>();
		final List<UIEvent.PanelVoteCalled> voteCalls = new CopyOnWriteArrayList<>();
		final List<UIEvent.PanelVoteUpdate> updates = new CopyOnWriteArrayList<>();
		final List<UIEvent.JuryVotesPending> pending = new CopyOnWriteArrayList<>();
		final List<UIEvent.Notification> errors = new CopyOnWriteArrayList<>();
		final List<UIEvent.JuryRuleRequired> ruleRequests = new CopyOnWriteArrayList<>();
		final List<UIEvent.JuryDisplayReset> displayResets = new CopyOnWriteArrayList<>();
		final List<UIEvent.JurySizeChanged> jurySizeChanges = new CopyOnWriteArrayList<>();
		/** every UI event, in delivery order (sort by sequence for emission order) */
		final List<UIEvent> all = new CopyOnWriteArrayList<>();

		@Subscribe
		public void any(UIEvent e) {
			this.all.add(e);
		}

		@Subscribe
		public void juryDisplayReset(UIEvent.JuryDisplayReset e) {
			this.displayResets.add(e);
		}

		@Subscribe
		public void jurySizeChanged(UIEvent.JurySizeChanged e) {
			this.jurySizeChanges.add(e);
		}

		@Subscribe
		public void juryRuleRequired(UIEvent.JuryRuleRequired e) {
			this.ruleRequests.add(e);
		}

		@Subscribe
		public void notification(UIEvent.Notification e) {
			if (e.getLevel() == UIEvent.Notification.Level.ERROR) {
				this.errors.add(e);
			}
		}

		@Subscribe
		public void juryNotification(UIEvent.JuryNotification e) {
			this.notifications.add(e);
		}

		@Subscribe
		public void summonRef(UIEvent.SummonRef e) {
			this.summons.add(e);
		}

		@Subscribe
		public void panelVoteCalled(UIEvent.PanelVoteCalled e) {
			this.voteCalls.add(e);
		}

		@Subscribe
		public void panelVoteUpdate(UIEvent.PanelVoteUpdate e) {
			this.updates.add(e);
		}

		@Subscribe
		public void juryVotesPending(UIEvent.JuryVotesPending e) {
			this.pending.add(e);
		}

		<T> boolean await(List<T> events, Predicate<T> condition) {
			long deadline = System.currentTimeMillis() + 2_000;
			while (System.currentTimeMillis() < deadline) {
				if (events.stream().anyMatch(condition)) {
					return true;
				}
				try {
					Thread.sleep(10);
				} catch (InterruptedException e) {
					Thread.currentThread().interrupt();
					return false;
				}
			}
			return false;
		}
	}
}
