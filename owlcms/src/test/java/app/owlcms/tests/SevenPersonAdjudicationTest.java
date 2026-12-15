/*******************************************************************************
 * Copyright © 2009-present Jean-François Lamy
 *
 * Licensed under the Non-Profit Open Software License version 3.0  ("NPOSL-3.0")
 * License text at https://opensource.org/licenses/NPOSL-3.0
 *******************************************************************************/
package app.owlcms.tests;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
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
import org.junit.Test;
import org.junit.experimental.categories.Category;
import org.junit.rules.TestWatcher;
import org.junit.runner.Description;

import com.google.common.eventbus.Subscribe;

import app.owlcms.audit.AuditActor;
import app.owlcms.audit.AuditLog;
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
import app.owlcms.data.platform.PlatformRepository;
import app.owlcms.fieldofplay.CountdownType;
import app.owlcms.fieldofplay.FOPEvent;
import app.owlcms.fieldofplay.FOPState;
import app.owlcms.fieldofplay.FieldOfPlay;
import app.owlcms.fieldofplay.InputKind;
import app.owlcms.fieldofplay.MockFieldOfPlay;
import app.owlcms.init.OwlcmsSession;
import app.owlcms.init.TestFopRegistry;
import app.owlcms.monitors.MQTTMonitor;
import app.owlcms.uievents.BreakType;
import app.owlcms.uievents.CeremonyType;
import app.owlcms.uievents.JuryDeliberationEventType;
import app.owlcms.uievents.JuryRejectionReasons;
import app.owlcms.uievents.ReviewLabels;
import app.owlcms.uievents.UIEvent;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Seven-person Adjudication Panel (IWF TCRR 2026, 7.5.7): a one-athlete session driven by the same FOP events that
 * the referee and jury devices send. The FOP runs in testing mode, so its delays run at once and the scenarios are
 * deterministic; only the UI events (published asynchronously) are awaited.
 *
 * See compliance/SEVEN_PERSON_ADJUDICATION.md (design and remaining work).
 */
@Category(SlowCategory.class)
public class SevenPersonAdjudicationTest {

	private static final boolean W = true;
	private static final boolean R = false;

	private static Group groupA;

	private FieldOfPlay fop;
	private Recorder recorder;
	private Athlete athlete;

	/** one progress line per test: the class takes about a minute and Surefire only reports at the end */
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
			System.out.println("TEST " + result + " " + description.getMethodName() + " ("
			        + (System.currentTimeMillis() - this.start) + " ms)" + (e != null ? ": " + e.getMessage() : ""));
		}
	};

	@BeforeClass
	public static void setupTests() {
		TestStartup.init();
		JPAService.init(true, true);
		Config.initConfig();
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
	}

	@After
	public void restoreSettings() {
		setSwitch(FeatureSwitch.AUTOMATIC_BREAK_NO_VPT, false);
		Competition.getCurrent().setVideoPlaybackTechnology(false);
		Competition.getCurrent().setJurySize(0);
	}

	// ---------------------------------------------------------------- configuration

	@Test
	public void jurySizeFourWithVideoUsesThePanelProcedure() {
		assertEquals(4, this.fop.getJurySize());
		assertTrue(this.fop.isFourMemberJury());
		assertTrue(this.fop.isPanelProcedure());
		this.fop.setJurySize(3);
		assertFalse(this.fop.isFourMemberJury());
		assertFalse(this.fop.isPanelProcedure());
	}

	@Test
	public void jurySizeChangeIsAFopEventThatTheJuryPagesFollow() {
		Object page = new Object();
		post(new FOPEvent.JurySizeChange(page, 3));
		assertEquals(3, this.fop.getJurySize());
		assertFalse(this.fop.isPanelProcedure());
		assertTrue("the jury pages are told", this.recorder.await(this.recorder.jurySizeChanges,
		        e -> e.getOrigin() == page));
	}

	@Test
	public void juryControlJurySizeChangePublishesExactPlatformJurySize() throws Exception {
		Integer originalGlobal = Competition.getCurrent().getJurySize();
		Platform platform = PlatformRepository.findAll().get(0);
		Integer originalPlatformSize = platform.getJurySize();
		Map<String, FieldOfPlay> registry = new LinkedHashMap<>();
		Map<String, FieldOfPlay> previousFops = TestFopRegistry.replace(registry);
		try {
			Competition.getCurrent().setJurySize(5);
			List<RecordingMqttMonitor> created = new ArrayList<>();
			FieldOfPlay testFop = MockFieldOfPlay.createWithMqttMonitor(platform, f -> {
				RecordingMqttMonitor monitor = new RecordingMqttMonitor(f.getName(), f);
				created.add(monitor);
				return monitor;
			});
			RecordingMqttMonitor monitor = created.get(0);
			Recorder uiRecorder = new Recorder();
			testFop.getUiEventBus().register(uiRecorder);

			registry.put(testFop.getName(), testFop);

			Object page = new Object();
			testFop.fopEventPost(new FOPEvent.JurySizeChange(page, 3));

			assertEquals(3, testFop.getJurySize());
			assertTrue("the jury pages are told", uiRecorder.await(uiRecorder.jurySizeChanges,
			        e -> e.getOrigin() == page));
			assertEquals("Jury Control change publishes the MQTT config", 1, monitor.published.size());
			PublishedMqttMessage msg = monitor.published.get(0);
			assertEquals("owlcms/fop/config", msg.topic);
			JsonNode json = new ObjectMapper().readTree(msg.payload);
			assertEquals("jurySize is the competition upper bound", 5, json.get("jurySize").asInt());
			assertEquals(platform.getName(), json.get("platforms").get(0).asString());
			JsonNode info = json.get("platformInfo").get(0);
			assertEquals(platform.getName(), info.get("name").asString());
			assertEquals("platformInfo carries the exact platform jury size", 3, info.get("jurySize").asInt());
		} finally {
			platform.setJurySize(originalPlatformSize);
			PlatformRepository.saveJurySize(platform);
			Competition.getCurrent().setJurySize(originalGlobal);
			TestFopRegistry.replace(previousFops);
		}
	}

	@Test
	public void competitionJurySizeIsUpperBoundForPlatformsAndPublishedOnce() throws Exception {
		Integer originalGlobal = Competition.getCurrent().getJurySize();
		// two platforms with distinct names: the fixture platforms can share a name
		Platform p1 = new Platform("RED");
		Platform p2 = new Platform("WHITE");
		JPAService.runInTransaction(em -> {
			em.persist(p1);
			em.persist(p2);
			return null;
		});
		Map<String, FieldOfPlay> registry = new LinkedHashMap<>();
		Map<String, FieldOfPlay> previousFops = TestFopRegistry.replace(registry);
		try {
			Competition.getCurrent().setJurySize(3);
			p1.setJurySize(5);
			PlatformRepository.saveJurySize(p1);
			p2.setJurySize(0);
			PlatformRepository.saveJurySize(p2);

			List<PublishedMqttMessage> allPublished = new CopyOnWriteArrayList<>();
			FieldOfPlay fop1 = MockFieldOfPlay.createWithMqttMonitor(p1,
			        f -> new RecordingMqttMonitor(f.getName(), f, allPublished));
			FieldOfPlay fop2 = MockFieldOfPlay.createWithMqttMonitor(p2,
			        f -> new RecordingMqttMonitor(f.getName(), f, allPublished));
			Recorder rec1 = new Recorder();
			Recorder rec2 = new Recorder();
			fop1.getUiEventBus().register(rec1);
			fop2.getUiEventBus().register(rec2);

			registry.put(fop1.getName(), fop1);
			registry.put(fop2.getName(), fop2);

			assertEquals("the competition size caps the platform's own size", 3, fop1.getJurySize());

			Competition.getCurrent().setJurySize(4);
			assertTrue("Competition.setJurySize must not publish MQTT config before save", allPublished.isEmpty());

			Object origin = new Object();
			FieldOfPlay.notifyCompetitionJurySizeChanged(origin, AuditActor.system());

			assertEquals("MQTT config is published once for a competition change", 1, allPublished.size());
			JsonNode json = new ObjectMapper().readTree(allPublished.get(0).payload);
			assertEquals("owlcms/fop/config", allPublished.get(0).topic);
			assertEquals(4, json.get("jurySize").asInt());
			assertEquals(List.of("RED", "WHITE"), new ObjectMapper().convertValue(json.get("platforms"),
			        new TypeReference<List<String>>() {
			        }));
			Map<String, Integer> sizes = platformInfoSizes(json);
			assertEquals(List.of("RED", "WHITE"), new ArrayList<>(sizes.keySet()));
			assertEquals("capped by the competition size", Integer.valueOf(4), sizes.get("RED"));
			assertEquals(Integer.valueOf(0), sizes.get("WHITE"));
			assertEquals(4, fop1.getJurySize());
			assertEquals(0, fop2.getJurySize());
			assertEquals("the platform keeps its own setting", Integer.valueOf(5), p1.getJurySize());
			assertTrue("capped platform gets JurySizeChanged", rec1.await(rec1.jurySizeChanges,
			        e -> e.getOrigin() == origin));

			// Platform 2 returns to inheriting the competition default; global change updates its UI and publishes once
			p2.setJurySize(null);
			PlatformRepository.saveJurySize(p2);
			allPublished.clear();
			Competition.getCurrent().setJurySize(5);
			Object secondOrigin = new Object();
			FieldOfPlay.notifyCompetitionJurySizeChanged(secondOrigin, AuditActor.system());

			assertEquals(1, allPublished.size());
			JsonNode second = new ObjectMapper().readTree(allPublished.get(0).payload);
			assertEquals(5, second.get("jurySize").asInt());
			sizes = platformInfoSizes(second);
			assertEquals(Integer.valueOf(5), sizes.get("RED"));
			assertEquals(Integer.valueOf(5), sizes.get("WHITE"));
			assertEquals(5, fop1.getJurySize());
			assertEquals(5, fop2.getJurySize());
			assertTrue("inheriting platform gets JurySizeChanged", rec2.await(rec2.jurySizeChanges,
			        e -> e.getOrigin() == secondOrigin));
		} finally {
			JPAService.runInTransaction(em -> {
				em.remove(em.find(Platform.class, p1.getId()));
				em.remove(em.find(Platform.class, p2.getId()));
				return null;
			});
			Competition.getCurrent().setJurySize(originalGlobal);
			TestFopRegistry.replace(previousFops);
		}
	}

	@Test
	public void challengeIsOnWhenTheRefereesGiveNoLiftAndOffOnceTheLiftIsReviewed() {
		assertFalse("no lift yet", this.fop.isChallengeAllowed());
		lift(R, R, W);
		assertTrue("the referees' majority is red", this.fop.isChallengeAllowed());
		juryVotes(W, W, R, R);
		assertTrue("the panel keeps the No Lift: no review", this.fop.isChallengeAllowed());

		post(new FOPEvent.BreakStarted(BreakType.CHALLENGE, CountdownType.INDEFINITE, 0, null, true, new Object()));
		assertFalse("not during the review", this.fop.isChallengeAllowed());
		callForVotes();
		reviewVotes(R, R, W);
		juryVotes(W, R, W, W);
		post(new FOPEvent.JuryDecision(this.fop.getAthleteUnderReview(), new Object(), R, true, 1, true));
		assertFalse("the panel's result cannot be challenged", this.fop.isChallengeAllowed());
	}

	@Test
	public void reviewRecordsNameTheAttemptUnderReview() throws Exception {
		this.fop.setName("review-audit-" + UUID.randomUUID());
		lift(R, R, W);
		juryVotes(W, W, R, R);
		post(new FOPEvent.BreakStarted(BreakType.CHALLENGE, CountdownType.INDEFINITE, 0, null, true, new Object()));
		callForVotes();
		reviewVotes(R, R, W);
		juryVotes(W, R, W, W);
		// the Chair cancels the result and the panel votes again
		post(new FOPEvent.PanelVoteCancelled(new Object()));
		callForVotes();
		reviewVotes(R, R, W);
		juryVotes(R, R, W, W);
		this.fop.fopEventPost(new FOPEvent.JuryDecision(this.fop.getAthleteUnderReview(), new Object(), R, true, null, true),
		        AuditActor.device("JURY_BOX", null, "jurybox"));
		post(new FOPEvent.JuryResume(new Object()));

		Path log = AuditLog.openFiles().stream()
		        .filter(path -> path.getFileName().toString().startsWith(this.fop.getName() + "_"))
		        .findFirst().orElseThrow();
		List<String[]> lines = Files.readAllLines(log).stream()
		        .map(line -> line.split(" \\| "))
		        .filter(columns -> columns.length > 6)
		        .toList();
		List<String[]> review = lines.stream()
		        .filter(columns -> columns[3].trim().startsWith("jury.") || columns[3].trim().equals("break.start")
		                || columns[3].trim().equals("referee.vote"))
		        .toList();
		List<String[]> results = review.stream().filter(columns -> columns[3].trim().equals("jury.result")).toList();
		assertTrue("the jury decision is recorded with the station that entered it", review.stream()
		        .anyMatch(columns -> columns[3].trim().equals("jury.decision") && columns[2].trim().equals("JURY_BOX")));
		assertTrue("the Resume is recorded",
		        review.stream().anyMatch(columns -> columns[3].trim().equals("jury.resume")));
		assertEquals("the decision, then two review votes", 9,
		        review.stream().filter(columns -> columns[3].trim().equals("referee.vote")).count());
		assertEquals("one result per vote", 2, results.size());
		assertTrue(results.get(0)[7], results.get(0)[7].contains("decision=\"GOOD LIFT\""));
		assertTrue(results.get(0)[7], results.get(0)[7].contains("vote=1"));
		assertTrue(results.get(1)[7], results.get(1)[7].contains("decision=\"NO LIFT\""));
		assertTrue(results.get(1)[7], results.get(1)[7].contains("vote=2"));
		for (String[] columns : review) {
			assertEquals(String.join(" | ", columns), this.athlete.getFullName(), columns[4].trim());
			assertEquals(String.join(" | ", columns), groupA.getName(), columns[5].trim());
			assertEquals(String.join(" | ", columns), "SN1", columns[6].trim());
		}
	}

	@Test
	public void aGoodLiftCannotBeChallenged() {
		lift(W, W, R);
		assertFalse(this.fop.isChallengeAllowed());
	}

	@Test
	public void theAutomaticReviewTurnsChallengeOff() {
		lift(R, R, W);
		assertTrue(this.fop.isChallengeAllowed());
		juryVotes(W, W, W, W);
		assertPanelReviewBreak();
		assertFalse("the automatic review deals with the lift", this.fop.isChallengeAllowed());
	}

	@Test
	public void aChallengeDuringADeliberationRenamesIt() {
		this.fop.setJurySize(3);
		lift(R, R, W);
		juryVotes(W, W, W);
		post(new FOPEvent.BreakStarted(BreakType.JURY, CountdownType.INDEFINITE, 0, null, true, new Object()));
		assertTrue("the vote opens at once", this.fop.isPanelVoteOpen());
		assertTrue("a Deliberation does not deal with the lift: it can become a Challenge",
		        this.fop.isChallengeAllowed());
		juryVote(0, W);
		int voteCalls = this.recorder.voteCalls.size();

		post(new FOPEvent.BreakStarted(BreakType.CHALLENGE, CountdownType.INDEFINITE, 0, null, true, new Object()));
		assertEquals(BreakType.CHALLENGE, this.fop.getBreakType());
		assertTrue("renamed", this.recorder.await(this.recorder.notifications,
		        n -> n.isRelabel() && n.getDeliberationEventType() == JuryDeliberationEventType.CHALLENGE));
		assertTrue("the vote goes on", this.fop.isPanelVoteOpen());
		assertEquals("the vote in progress is kept", Boolean.TRUE, this.fop.getJuryMemberDecision()[0]);
		assertEquals("no new vote", voteCalls, this.recorder.voteCalls.size());
		assertFalse("not during the Challenge", this.fop.isChallengeAllowed());

		post(new FOPEvent.BreakStarted(BreakType.JURY, CountdownType.INDEFINITE, 0, null, true, new Object()));
		assertEquals("renamed back", BreakType.JURY, this.fop.getBreakType());
		assertEquals("the vote in progress is kept", Boolean.TRUE, this.fop.getJuryMemberDecision()[0]);
		assertEquals("no new vote", voteCalls, this.recorder.voteCalls.size());

		post(new FOPEvent.JuryDecision(this.fop.getAthleteUnderReview(), new Object(), W, true, null, true));
		awaitVerdict();
		assertFalse("the jury has decided the lift", this.fop.isChallengeAllowed());
	}

	@Test
	public void theSameButtonPressedAgainChangesNothing() {
		this.fop.setJurySize(3);
		lift(R, R, W);
		post(new FOPEvent.BreakStarted(BreakType.CHALLENGE, CountdownType.INDEFINITE, 0, null, true, new Object()));
		juryVote(0, W);
		int notifications = this.recorder.notifications.size();
		int voteCalls = this.recorder.voteCalls.size();
		post(new FOPEvent.BreakStarted(BreakType.CHALLENGE, CountdownType.INDEFINITE, 0, null, true, new Object()));
		assertEquals(BreakType.CHALLENGE, this.fop.getBreakType());
		assertEquals("the vote in progress is kept", Boolean.TRUE, this.fop.getJuryMemberDecision()[0]);
		assertEquals("no notification", notifications, this.recorder.notifications.size());
		assertEquals("no new vote", voteCalls, this.recorder.voteCalls.size());
	}

	@Test
	public void anInvalidChallengeIsIgnored() {
		this.fop.setJurySize(3);
		lift(W, W, R);
		post(new FOPEvent.BreakStarted(BreakType.CHALLENGE, CountdownType.INDEFINITE, 0, null, true, new Object()));
		assertNotEquals("a Good Lift cannot be challenged", FOPState.BREAK, this.fop.getState());

		post(new FOPEvent.BreakStarted(BreakType.JURY, CountdownType.INDEFINITE, 0, null, true, new Object()));
		post(new FOPEvent.BreakStarted(BreakType.CHALLENGE, CountdownType.INDEFINITE, 0, null, true, new Object()));
		assertEquals("the Deliberation goes on", BreakType.JURY, this.fop.getBreakType());
		assertFalse("not renamed", this.recorder.notifications.stream().anyMatch(UIEvent.JuryNotification::isRelabel));
	}

	@Test
	public void aChallengeIsValidAfterTheNextAthleteIsCalled() {
		this.fop.setJurySize(3);
		lift(R, R, W);
		juryVotes(W, W, R);
		// the next athlete (here the same one, for the next attempt) is called and the clock runs
		post(new FOPEvent.TimeStarted(new Object()));
		assertEquals(FOPState.TIME_RUNNING, this.fop.getState());
		assertNull("the lights are cleared", this.fop.getRefereeDecision()[0]);
		assertTrue("the lift under review can still be challenged", this.fop.isChallengeAllowed());

		post(new FOPEvent.BreakStarted(BreakType.CHALLENGE, CountdownType.INDEFINITE, 0, null, true, new Object()));
		assertEquals("the clock stops", FOPState.BREAK, this.fop.getState());
		assertEquals(BreakType.CHALLENGE, this.fop.getBreakType());
		assertTrue(this.fop.isPanelVoteOpen());
		juryVotes(W, W, R);
		assertResultWaitsForTheChair();
		assertEquals("not unanimous: the referees' No Lift on the lift under review stands", Boolean.FALSE,
		        this.fop.getPanelVoteMajority());
		assertEquals("the referees' decision on the lift under review", Boolean.FALSE,
		        this.fop.getReviewRefereeDecision()[0]);
	}

	@Test
	public void competitionAndPlatformAcceptJurySizeFour() {
		Integer original = Competition.getCurrent().getJurySize();
		try {
			Competition.getCurrent().setJurySize(4);
			assertEquals(Integer.valueOf(4), Competition.getCurrent().getJurySize());
			Platform platform = new Platform();
			platform.setJurySize(4);
			assertEquals(Integer.valueOf(4), platform.getJurySize());
		} finally {
			Competition.getCurrent().setJurySize(original);
		}
	}

	@Test
	public void votesFromAFifthJuryStationAreIgnored() {
		post(new FOPEvent.JuryMemberDecisionUpdate(new Object(), 4, R));
		assertNull(this.fop.getJuryMemberDecision()[4]);
		post(new FOPEvent.JuryMemberDecisionUpdate(new Object(), 3, R));
		assertEquals(Boolean.FALSE, this.fop.getJuryMemberDecision()[3]);
	}

	// ---------------------------------------------------------------- phase A: the lift

	@Test
	public void panelAgreesWithTheReferees() {
		lift(W, W, W);
		assertTrue("jury votes are awaited", this.fop.isPanelVotePending());
		juryVotes(W, W, R, R); // 2-2 jury split: the referees' decision stands
		assertFalse(this.fop.isPanelVotePending());
		assertEquals(FOPState.CURRENT_ATHLETE_DISPLAYED, this.fop.getState());
		assertGoodLift(true);
	}

	@Test
	public void panelMajorityOppositeStopsTheCompetition() {
		lift(W, W, W);
		juryVotes(R, R, R, R);
		assertPanelReviewBreak();
		assertTrue("Adjudication Panel Review notification",
		        this.recorder.await(this.recorder.notifications, n -> n.isPanelReview()));
		assertEquals("the jury votes that caused the review are kept", Boolean.FALSE,
		        this.fop.getJuryMemberDecision()[3]);
		post(new FOPEvent.SummonReferee(new Object(), 0));
		assertTrue("Summon All on the jury device calls the vote",
		        this.recorder.await(this.recorder.voteCalls, c -> c.getRef() == 0));
		assertTrue("the referees are summoned only by the vote call", this.recorder.summons.isEmpty());
		assertFalse("no referee call is announced",
		        this.recorder.notifications.stream()
		                .anyMatch(n -> n.getDeliberationEventType() == JuryDeliberationEventType.CALL_REFEREES));
	}

	@Test
	public void competitionFlowDoesNotWaitForTheJury() {
		lift(W, W, W);
		assertEquals("the announcer moves to the next athlete", FOPState.CURRENT_ATHLETE_DISPLAYED,
		        this.fop.getState());
		assertTrue("the next clock waits for the jury", this.fop.isJuryVotesAwaited());
		juryVotes(W, W, W, W);
		assertFalse(this.fop.isJuryVotesAwaited());
		assertEquals(FOPState.CURRENT_ATHLETE_DISPLAYED, this.fop.getState());
	}

	@Test
	public void attemptBoardsStayOnTheAthleteUnderReviewUntilTheNextClock() {
		lift(W, W, W);
		assertTrue("the boards wait for the jury", this.fop.isReviewDisplayHeld());
		juryVotes(W, W, W, W);
		assertTrue("the complete votes stay visible", this.fop.isReviewDisplayHeld());
		assertFalse(reviewDisplayDone());

		post(new FOPEvent.TimeStarted(new Object()));
		assertEquals(FOPState.TIME_RUNNING, this.fop.getState());
		assertFalse(this.fop.isReviewDisplayHeld());
		assertTrue("the boards are told", awaitCondition(this::reviewDisplayDone));
	}

	@Test
	public void announcerDecisionStaysASingleDecisionAfterTheNextClock() {
		post(new FOPEvent.TimeStarted(new Object()));
		post(new FOPEvent.TimeStopped(new Object()));
		post(new FOPEvent.DecisionUpdate(new Object(), -1, W));
		assertNotNull("the lift was recorded", this.fop.getAthleteUnderReview());
		assertEquals(InputKind.ANNOUNCER_ENTRY, this.fop.getReviewedLiftInputKind());

		// the lift of the athlete under review can still be challenged once the next clock has started
		post(new FOPEvent.TimeStarted(new Object(), true));
		assertEquals(FOPState.TIME_RUNNING, this.fop.getState());
		assertNull("the live lights are cleared", this.fop.getCurrentInputKind());
		assertEquals(Arrays.asList(W, W, W), Arrays.asList(this.fop.getReviewedLiftRefereeDecision()));
		assertEquals("still an announcer decision", InputKind.ANNOUNCER_ENTRY, this.fop.getReviewedLiftInputKind());
	}

	@Test
	public void threeRefereeDecisionKeepsItsInputKindAfterTheNextClock() {
		lift(W, W, R);
		juryVotes(W, W, W, W);
		post(new FOPEvent.TimeStarted(new Object()));
		assertEquals(FOPState.TIME_RUNNING, this.fop.getState());
		assertEquals(InputKind.THREE_REFEREE_INPUT, this.fop.getReviewedLiftInputKind());
	}

	@Test
	public void refusedClockStartKeepsTheReviewDisplayAndTheOverrideEndsIt() {
		lift(W, W, W);
		post(new FOPEvent.TimeStarted(new Object()));
		assertEquals("the next clock is refused", FOPState.CURRENT_ATHLETE_DISPLAYED, this.fop.getState());
		assertTrue(this.fop.isReviewDisplayHeld());

		post(new FOPEvent.TimeStarted(new Object(), true));
		assertEquals(FOPState.TIME_RUNNING, this.fop.getState());
		assertFalse(this.fop.isReviewDisplayHeld());
		assertTrue("the boards are told", awaitCondition(this::reviewDisplayDone));
	}

	@Test
	public void deliberationTakesOverTheReviewDisplay() {
		lift(W, W, R);
		assertTrue(this.fop.isReviewDisplayHeld());
		post(new FOPEvent.BreakStarted(BreakType.JURY, CountdownType.INDEFINITE, 0, null, true, new Object()));
		assertEquals(FOPState.BREAK, this.fop.getState());
		assertFalse(this.fop.isReviewDisplayHeld());
		settledEvents();
		assertFalse("no reset that could wipe the review display", reviewDisplayDone());
	}

	@Test
	public void otherBreaksEndTheReviewDisplay() {
		lift(W, W, R);
		assertTrue(this.fop.isReviewDisplayHeld());
		post(new FOPEvent.BreakStarted(BreakType.TECHNICAL, CountdownType.INDEFINITE, 0, null, true, new Object()));
		assertEquals(FOPState.BREAK, this.fop.getState());
		assertFalse(this.fop.isReviewDisplayHeld());
		assertTrue("the boards are told", awaitCondition(this::reviewDisplayDone));
	}

	@Test
	public void noReviewDisplayWithoutJury() {
		this.fop.setJurySize(0);
		lift(W, W, W);
		assertFalse(this.fop.isJuryVotesAwaited());
		assertFalse(this.fop.isReviewDisplayHeld());
		assertEquals(FOPState.CURRENT_ATHLETE_DISPLAYED, this.fop.getState());
	}

	@Test
	public void attemptBoardsWaitForTheJuryThroughTheBreakBeforeCleanAndJerkAndTheEndOfTheSession() {
		this.fop.setJurySize(3);
		lift(W, W, W);
		juryVotes(W, W, W);
		lift(W, W, W);
		juryVotes(W, W, W);

		// last snatch of the session: the platform starts the break before clean and jerk
		lift(W, W, W);
		assertEquals(FOPState.BREAK, this.fop.getState());
		assertEquals(BreakType.FIRST_CJ, this.fop.getBreakType());
		assertTrue("the jury is still voting on the last snatch", this.fop.isReviewDisplayHeld());
		juryVotes(W, W, W);
		assertTrue("the complete votes stay visible", this.fop.isReviewDisplayHeld());
		long before = reviewDisplayDoneCount();
		post(new FOPEvent.StartLifting(new Object()));
		assertFalse("lifting resumes: the boards follow", this.fop.isReviewDisplayHeld());
		assertTrue("the boards are told", awaitCondition(() -> reviewDisplayDoneCount() > before));

		lift(W, W, W);
		juryVotes(W, W, W);
		lift(W, W, W);
		juryVotes(W, W, W);

		// last lift of the session
		lift(W, W, W);
		assertEquals(FOPState.BREAK, this.fop.getState());
		assertEquals(BreakType.GROUP_DONE, this.fop.getBreakType());
		assertTrue("the jury is still voting on the last lift", this.fop.isReviewDisplayHeld());
		long beforeReload = reviewDisplayDoneCount();
		// a jury device that never votes: reloading the session releases the boards
		post(new FOPEvent.SwitchGroup(groupA, new Object()));
		assertFalse(this.fop.isReviewDisplayHeld());
		assertTrue("the boards are told", awaitCondition(() -> reviewDisplayDoneCount() > beforeReload));
	}

	@Test
	public void aCeremonyReleasesTheBoardsHeldDuringABreak() {
		this.fop.setJurySize(3);
		lift(W, W, W);
		juryVotes(W, W, W);
		lift(W, W, W);
		juryVotes(W, W, W);
		// last snatch: the break before clean and jerk starts while the jury is still voting; a ceremony can only
		// start during a break or between sessions
		lift(W, W, W);
		assertEquals(FOPState.BREAK, this.fop.getState());
		assertTrue(this.fop.isReviewDisplayHeld());
		post(new FOPEvent.CeremonyStarted(CeremonyType.MEDALS, groupA, null, new Object()));
		assertFalse("the session has moved on", this.fop.isReviewDisplayHeld());
	}

	private long reviewDisplayDoneCount() {
		return this.recorder.all.stream().filter(UIEvent.ReviewDisplayDone.class::isInstance).count();
	}

	private boolean reviewDisplayDone() {
		return this.recorder.all.stream().anyMatch(UIEvent.ReviewDisplayDone.class::isInstance);
	}

	@Test
	public void reviewStartsWhenTheLastJuryVoteArrives() {
		lift(W, W, W);
		juryVotes(R, R, R, R);
		assertPanelReviewBreak();
	}

	@Test
	public void chairDeliberationDealsWithABrokenJuryBox() {
		lift(W, W, R);
		// jury box 1 does not work
		juryVote(1, R);
		juryVote(2, R);
		juryVote(3, R);
		assertEquals(FOPState.CURRENT_ATHLETE_DISPLAYED, this.fop.getState());
		assertTrue("the missing jury vote is awaited", this.fop.isJuryVotesAwaited());
		post(new FOPEvent.BreakStarted(BreakType.JURY, CountdownType.INDEFINITE, 0, null, true, new Object()));
		assertTrue("the Chair's deliberation starts", this.recorder.await(this.recorder.notifications,
		        n -> n.getDeliberationEventType() == JuryDeliberationEventType.START_DELIBERATION));
		assertEquals(FOPState.BREAK, this.fop.getState());
		assertEquals(BreakType.JURY, this.fop.getBreakType());
		assertEquals("the votes on the lift are kept", Boolean.FALSE, this.fop.getJuryMemberDecision()[1]);

		// the vote never completes without jury box 1: the Chair gives the decision
		callForVotes();
		reviewVotes(R, R, R);
		juryVote(1, R);
		juryVote(2, R);
		juryVote(3, R);
		assertNull("no result: the vote is incomplete", this.fop.getPanelVoteMajority());
		post(new FOPEvent.JuryRuleRequest(new Object(), false));
		assertTrue(this.recorder.await(this.recorder.ruleRequests, r -> !r.isCancelled() && !r.isForVote()));
		post(new FOPEvent.JuryDecision(this.fop.getAthleteUnderReview(), new Object(), R, true, 1, true));
		UIEvent.JuryNotification verdict = awaitVerdict();
		assertEquals(JuryDeliberationEventType.BAD_LIFT, verdict.getDeliberationEventType());
		assertTrue("not the result of a vote", verdict.isChairEntered());
		assertGoodLift(false);
	}

	@Test
	public void clockStartIsRefusedUntilTheSupervisorOverrides() {
		lift(W, W, W);
		juryVotes(W, W, W);
		post(new FOPEvent.TimeStarted(new Object()));
		assertEquals(FOPState.CURRENT_ATHLETE_DISPLAYED, this.fop.getState());
		assertTrue("the deciding console is asked",
		        this.recorder.await(this.recorder.pending, p -> p.isPending()));

		post(new FOPEvent.TimeStarted(new Object(), true));
		assertEquals(FOPState.TIME_RUNNING, this.fop.getState());
		assertFalse(this.fop.isPanelVotePending());
		assertNull("incomplete jury votes are discarded", this.fop.getJuryMemberDecision()[0]);
		assertTrue("the consoles are told", this.recorder.await(this.recorder.pending, p -> !p.isPending()));
	}

	@Test
	public void clockStartOverrideWorksWhenNoJurorHasVoted() {
		lift(W, W, W);
		post(new FOPEvent.TimeStarted(new Object()));
		assertEquals("the next clock is refused", FOPState.CURRENT_ATHLETE_DISPLAYED, this.fop.getState());
		post(new FOPEvent.TimeStarted(new Object(), true));
		assertEquals(FOPState.TIME_RUNNING, this.fop.getState());
	}

	@Test
	public void threeMemberJuryWithVideoBlocksTheNextClockUntilAllHaveVoted() {
		this.fop.setJurySize(3);
		assertTrue(Competition.getCurrent().isVideoPlaybackTechnology());
		lift(W, W, R);
		juryVotes(W, W);
		assertTrue(this.fop.isJuryVotesAwaited());

		post(new FOPEvent.TimeStarted(new Object()));
		assertEquals("the next clock is refused", FOPState.CURRENT_ATHLETE_DISPLAYED, this.fop.getState());
		assertTrue(this.recorder.await(this.recorder.pending, UIEvent.JuryVotesPending::isPending));

		juryVote(2, W);
		assertFalse(this.fop.isJuryVotesAwaited());
		post(new FOPEvent.TimeStarted(new Object()));
		assertEquals(FOPState.TIME_RUNNING, this.fop.getState());
	}

	@Test
	public void fiveMemberJuryStartClockAnywayLeavesTheRefereesDecision() {
		Competition.getCurrent().setVideoPlaybackTechnology(false);
		this.fop.setJurySize(5);
		lift(W, W, R);
		juryVotes(R, R, R, R);
		assertTrue(this.fop.isJuryVotesAwaited());

		post(new FOPEvent.TimeStarted(new Object()));
		assertEquals(FOPState.CURRENT_ATHLETE_DISPLAYED, this.fop.getState());
		post(new FOPEvent.TimeStarted(new Object(), true));

		assertEquals(FOPState.TIME_RUNNING, this.fop.getState());
		assertFalse(this.fop.isJuryVotesAwaited());
		assertNull("incomplete jury votes are discarded", this.fop.getJuryMemberDecision()[0]);
		assertGoodLift(true);
	}

	@Test
	public void startPressedAgainWithinTheReflexDelayIsRefused() {
		this.fop.setClockStartRepeatDelayForTests(60_000);
		lift(W, W, W);
		juryVotes(W, W, W);
		post(new FOPEvent.TimeStarted(new Object()));
		post(new FOPEvent.TimeStarted(new Object()));
		assertEquals("a reflex press does not start the clock", FOPState.CURRENT_ATHLETE_DISPLAYED,
		        this.fop.getState());
		assertTrue(this.fop.isJuryVotesAwaited());
		assertTrue(this.recorder.await(this.recorder.pending, UIEvent.JuryVotesPending::isPending));
		assertEquals("the consoles are told once", 1,
		        this.recorder.pending.stream().filter(UIEvent.JuryVotesPending::isPending).count());
	}

	@Test
	public void startPressedAgainAfterTheReflexDelayStartsTheClockWithoutTheMissingVote() {
		Competition.getCurrent().setVideoPlaybackTechnology(false);
		this.fop.setJurySize(3);
		this.fop.setClockStartRepeatDelayForTests(0);
		lift(R, R, R);
		juryVotes(R, R);
		post(new FOPEvent.TimeStarted(new Object()));
		assertEquals("the first start is refused", FOPState.CURRENT_ATHLETE_DISPLAYED, this.fop.getState());

		FOPEvent.TimeStarted again = new FOPEvent.TimeStarted(new Object());
		this.fop.fopEventPost(again, AuditActor.device("TIMEKEEPER", null, "clock"));

		assertEquals(FOPState.TIME_RUNNING, this.fop.getState());
		assertTrue("accepted as the override", again.isOverride() && again.isRepeatedStart());
		assertFalse(this.fop.isJuryVotesAwaited());
		assertNull("incomplete jury votes are discarded", this.fop.getJuryMemberDecision()[0]);
		assertGoodLift(false);
		assertTrue("the consoles are told who started the clock", this.recorder.await(this.recorder.pending,
		        p -> !p.isPending() && "TIMEKEEPER".equals(p.getClockStartedBy())));
	}

	@Test
	public void fiveMemberJuryReleasesTheNextClockWhenTheLastJurorVotes() {
		Competition.getCurrent().setVideoPlaybackTechnology(false);
		this.fop.setJurySize(5);
		lift(W, W, R);
		juryVotes(W, W, W, W);
		assertTrue(this.fop.isJuryVotesAwaited());

		juryVote(4, W);

		assertFalse(this.fop.isJuryVotesAwaited());
		assertEquals("a 5-member jury does not trigger an automatic review", FOPState.CURRENT_ATHLETE_DISPLAYED,
		        this.fop.getState());
		post(new FOPEvent.TimeStarted(new Object()));
		assertEquals(FOPState.TIME_RUNNING, this.fop.getState());
	}

	@Test
	public void chairDecisionReleasesAnIncompleteThreeMemberJuryVote() {
		Competition.getCurrent().setVideoPlaybackTechnology(false);
		this.fop.setJurySize(3);
		lift(W, W, R);
		juryVotes(R, R);
		assertTrue(this.fop.isJuryVotesAwaited());

		post(new FOPEvent.JuryDecision(this.fop.getAthleteUnderReview(), new Object(), R, true, 1, true));

		assertFalse(this.fop.isJuryVotesAwaited());
		assertEquals(JuryDeliberationEventType.BAD_LIFT, awaitVerdict().getDeliberationEventType());
		assertGoodLift(false);
	}

	@Test
	public void threeMemberJuryVotesAreAwaitedWhileTheCompetitionMovesOn() {
		this.fop.setJurySize(3);
		lift(W, W, R);
		assertEquals(FOPState.CURRENT_ATHLETE_DISPLAYED, this.fop.getState());
		assertTrue(this.fop.isJuryVotesAwaited());

		juryVotes(W, W, W);

		assertFalse(this.fop.isJuryVotesAwaited());
		assertEquals(FOPState.CURRENT_ATHLETE_DISPLAYED, this.fop.getState());
	}

	@Test
	public void juryResumeEndsANormalBreakLikeBreakManagement() {
		post(new FOPEvent.BreakStarted(BreakType.TECHNICAL, CountdownType.INDEFINITE, 0, null, true, new Object()));
		assertEquals(FOPState.BREAK, this.fop.getState());

		post(new FOPEvent.JuryResume(new Object()));

		assertEquals(FOPState.CURRENT_ATHLETE_DISPLAYED, this.fop.getState());
		assertTrue("an ordinary break does not add a jury reset", this.recorder.displayResets.isEmpty());
	}

	@Test
	public void juryResumeDuringAnActiveLiftIsANoOp() {
		post(new FOPEvent.TimeStarted(new Object()));
		assertEquals(FOPState.TIME_RUNNING, this.fop.getState());

		post(new FOPEvent.JuryResume(new Object()));

		assertEquals(FOPState.TIME_RUNNING, this.fop.getState());
		assertTrue(this.recorder.displayResets.isEmpty());
	}

	@Test
	public void juryResumeEndsADeliberation() {
		this.fop.setJurySize(3);
		lift(W, W, R);
		juryVotes(W, W, W);
		post(new FOPEvent.BreakStarted(BreakType.JURY, CountdownType.INDEFINITE, 0, null, true, new Object()));
		assertEquals(BreakType.JURY, this.fop.getBreakType());
		assertTrue("the vote opens at once", this.fop.isPanelVoteOpen());

		post(new FOPEvent.JuryResume(new Object()));

		assertTrue("lifting resumes", awaitCondition(() -> this.fop.getState() != FOPState.BREAK));
		assertFalse("the unfinished vote is abandoned", this.fop.isPanelVoteOpen());
		assertTrue(this.recorder.await(this.recorder.notifications,
		        n -> n.getDeliberationEventType() == JuryDeliberationEventType.END_JURY_BREAK));
	}

	@Test
	public void juryResumeWithNothingUnderWayClearsTheJuryLights() {
		this.fop.setJurySize(3);
		lift(R, R, W);
		juryVotes(W, W, W);
		assertEquals(FOPState.CURRENT_ATHLETE_DISPLAYED, this.fop.getState());
		assertFalse(this.fop.isJuryVotesAwaited());
		boolean challengeAllowed = this.fop.isChallengeAllowed();
		long clockResets = clockResets();

		post(new FOPEvent.JuryResume(new Object()));

		assertTrue("the jury box and the jury displays are told",
		        this.recorder.await(this.recorder.displayResets, r -> true));
		assertEquals("lifting is unchanged", FOPState.CURRENT_ATHLETE_DISPLAYED, this.fop.getState());
		assertEquals("referee lights cleared", Arrays.asList(null, null, null),
		        Arrays.asList(this.fop.getRefereeDecision()));
		assertNull("jury lights cleared", this.fop.getJuryMemberDecision()[0]);
		assertFalse(this.fop.isJuryTopLineDecisionActive());
		assertEquals("the lift keeps its decision", Arrays.asList(R, R, W),
		        Arrays.asList(this.fop.getReviewedLiftRefereeDecision()));
		assertEquals("a challenge is still possible", challengeAllowed, this.fop.isChallengeAllowed());
		assertEquals("no clock reset: the scoreboards keep their own clearing", clockResets, clockResets());
	}

	private long clockResets() {
		return this.recorder.all.stream().filter(ev -> ev instanceof UIEvent.ResetOnNewClock).count();
	}

	@Test
	public void juryResumeDuringACountdownClearsTheLightsAndKeepsTheCountdown() {
		this.fop.setJurySize(3);
		lift(W, W, W);
		juryVotes(W, W, W);
		post(new FOPEvent.BreakStarted(BreakType.FIRST_CJ, CountdownType.DURATION, 600_000, null, true,
		        new Object()));
		assertEquals(BreakType.FIRST_CJ, this.fop.getBreakType());

		post(new FOPEvent.JuryResume(new Object()));

		assertTrue(this.recorder.await(this.recorder.displayResets, r -> true));
		assertEquals("the countdown belongs to the announcer", FOPState.BREAK, this.fop.getState());
		assertEquals(BreakType.FIRST_CJ, this.fop.getBreakType());
		assertTrue("the countdown still runs", this.fop.getBreakTimer().isRunning());
		assertEquals(Arrays.asList(null, null, null), Arrays.asList(this.fop.getRefereeDecision()));
		assertNull(this.fop.getJuryMemberDecision()[0]);
	}

	@Test
	public void juryResumeAbandonsPendingJuryVotesButKeepsTheDisplaysUntilTheNextClock() {
		lift(W, W, W);
		assertTrue(this.fop.isJuryVotesAwaited());
		juryVote(0, R);

		post(new FOPEvent.JuryResume(new Object()));

		assertEquals(FOPState.CURRENT_ATHLETE_DISPLAYED, this.fop.getState());
		assertFalse(this.fop.isJuryVotesAwaited());
		assertEquals("Resume leaves the vote displayed", Boolean.FALSE, this.fop.getJuryMemberDecision()[0]);
		assertTrue("Resume does not reset a display", this.recorder.displayResets.isEmpty());

		post(new FOPEvent.TimeStarted(new Object()));
		assertNull("the next clock clears the vote", this.fop.getJuryMemberDecision()[0]);
	}

	@Test
	public void withoutVideoPlaybackASplitJuryDoesNotStopTheCompetition() {
		Competition.getCurrent().setVideoPlaybackTechnology(false);
		lift(W, W, W);
		juryVotes(R, R, R, W);
		assertEquals("unanimity is needed without VPT", FOPState.CURRENT_ATHLETE_DISPLAYED, this.fop.getState());
		assertFalse(this.fop.isJuryReview());
		post(new FOPEvent.TimeStarted(new Object()));
		assertEquals(FOPState.TIME_RUNNING, this.fop.getState());
	}

	@Test
	public void threeMemberJuryUnanimousAgainstTheRefereesStopsWhenTheSwitchIsOn() {
		setSwitch(FeatureSwitch.AUTOMATIC_BREAK_NO_VPT, true);
		this.fop.setJurySize(3);
		lift(W, W, W);
		juryVotes(R, R, R);
		assertTrue(this.fop.isJuryReview());
		assertEquals(FOPState.BREAK, this.fop.getState());
		assertEquals(BreakType.JURY, this.fop.getBreakType());
		assertEquals("the jury votes are kept", Boolean.FALSE, this.fop.getJuryMemberDecision()[0]);
	}

	@Test
	public void threeMemberJurySplitAgainstTheRefereesDoesNotStop() {
		setSwitch(FeatureSwitch.AUTOMATIC_BREAK_NO_VPT, true);
		this.fop.setJurySize(3);
		lift(W, W, W);
		juryVotes(R, R, W);
		assertFalse(this.fop.isJuryReview());
		assertEquals(FOPState.CURRENT_ATHLETE_DISPLAYED, this.fop.getState());
	}

	@Test
	public void threeMemberJuryUnanimousAgainstTheRefereesDoesNotStopWhenTheSwitchIsOff() {
		setSwitch(FeatureSwitch.AUTOMATIC_BREAK_NO_VPT, false);
		this.fop.setJurySize(3);
		lift(W, W, W);
		juryVotes(R, R, R);
		assertFalse(this.fop.isJuryReview());
		assertEquals(FOPState.CURRENT_ATHLETE_DISPLAYED, this.fop.getState());
	}

	@Test
	public void fiveMemberJuryWithoutVideoNeedsUnanimityToStop() {
		Competition.getCurrent().setVideoPlaybackTechnology(false);
		setSwitch(FeatureSwitch.AUTOMATIC_BREAK_NO_VPT, true);
		this.fop.setJurySize(5);
		lift(W, W, W);
		juryVotes(R, R, R, R, W);
		assertFalse("4 to 1 is not unanimous", this.fop.isJuryReview());
		assertEquals(FOPState.CURRENT_ATHLETE_DISPLAYED, this.fop.getState());
	}

	@Test
	public void fiveMemberJuryWithoutVideoStopsWhenUnanimousAgainstTheReferees() {
		Competition.getCurrent().setVideoPlaybackTechnology(false);
		setSwitch(FeatureSwitch.AUTOMATIC_BREAK_NO_VPT, true);
		this.fop.setJurySize(5);
		lift(W, W, W);
		juryVotes(R, R, R, R, R);
		assertTrue("5 to 0 stops", this.fop.isJuryReview());
		assertEquals(FOPState.BREAK, this.fop.getState());
	}

	@Test
	public void fiveMemberJuryWithVideoStopsOnAMajorityAgainstTheReferees() {
		setSwitch(FeatureSwitch.AUTOMATIC_BREAK_NO_VPT, true);
		this.fop.setJurySize(5);
		lift(W, W, W);
		juryVotes(R, R, R, W, W);
		assertTrue(this.fop.isJuryReview());
		assertEquals(FOPState.BREAK, this.fop.getState());
		assertEquals(BreakType.JURY, this.fop.getBreakType());
	}

	@Test
	public void withoutVideoPlaybackTheClockWaitsForTheJury() {
		Competition.getCurrent().setVideoPlaybackTechnology(false);
		lift(W, W, W);
		assertEquals(FOPState.CURRENT_ATHLETE_DISPLAYED, this.fop.getState());
		assertTrue(this.fop.isJuryVotesAwaited());
		juryVotes(W, W, W);
		post(new FOPEvent.TimeStarted(new Object()));
		assertEquals("the clock waits for the jury", FOPState.CURRENT_ATHLETE_DISPLAYED, this.fop.getState());
		assertTrue("the deciding console is asked",
		        this.recorder.await(this.recorder.pending, p -> p.isPending()));

		juryVote(3, R);
		assertFalse(this.fop.isJuryVotesAwaited());
		assertEquals("no automatic review without VPT", FOPState.CURRENT_ATHLETE_DISPLAYED, this.fop.getState());
	}

	@Test
	public void withoutVideoPlaybackTheOverrideStartsTheClock() {
		Competition.getCurrent().setVideoPlaybackTechnology(false);
		lift(W, W, W);
		post(new FOPEvent.TimeStarted(new Object(), true));
		assertEquals(FOPState.TIME_RUNNING, this.fop.getState());
		assertFalse(this.fop.isJuryVotesAwaited());
	}

	@Test
	public void withoutVideoPlaybackTheClockWaitsWhenTheDecisionIsNotHeld() {
		Competition.getCurrent().setVideoPlaybackTechnology(false);
		lift(W, W, W);
		juryVotes(W, W, W);
		post(new FOPEvent.TimeStarted(new Object()));
		assertEquals(FOPState.CURRENT_ATHLETE_DISPLAYED, this.fop.getState());
		assertTrue(this.recorder.await(this.recorder.pending, UIEvent.JuryVotesPending::isPending));

		post(new FOPEvent.TimeStarted(new Object(), true));
		assertEquals(FOPState.TIME_RUNNING, this.fop.getState());
		assertFalse(this.fop.isJuryVotesAwaited());
		assertGoodLift(true);
	}

	// ---------------------------------------------------------------- phase B: the review vote

	@Test
	public void reviewVoteConfirmsTheGoodLift() {
		reviewAfterLift(W, W, W);
		callForVotes();
		assertTrue(this.fop.isPanelVoteOpen());
		assertTrue("referee devices re-arm and buzz", this.recorder.await(this.recorder.voteCalls, c -> c.getRef() == 0));
		assertNull("jury votes are cleared for the review vote", this.fop.getJuryMemberDecision()[0]);

		reviewVotes(W, W, W);
		juryVotes(W, W, W);
		assertEquals(FOPState.BREAK, this.fop.getState());
		assertTrue(this.recorder.await(this.recorder.updates, u -> u.getVoted()[5]));
		assertFalse("votes stay hidden until all seven are in",
		        this.recorder.updates.stream().anyMatch(UIEvent.PanelVoteUpdate::isComplete));

		juryVote(3, R);
		assertTrue("jury displays reveal when the seventh vote arrives",
		        this.recorder.await(this.recorder.updates,
		                u -> u.isComplete() && !u.isPublicReveal()));
		assertResultWaitsForTheChair();
		confirmGoodLift();
		UIEvent.JuryNotification verdict = awaitVerdict();
		assertTrue("the decision is flagged as revealed when applied",
		        this.recorder.await(this.recorder.updates, UIEvent.PanelVoteUpdate::isPublicReveal));
		assertEquals(JuryDeliberationEventType.GOOD_LIFT, verdict.getDeliberationEventType());
		assertFalse("decided by the panel", verdict.isChairEntered());
		assertFalse("shown without waiting for the Speaker", verdict.isWaitForAnnouncer());
		assertEquals("the break ends by itself", FOPState.CURRENT_ATHLETE_DISPLAYED, this.fop.getState());
		assertGoodLift(true);
	}

	@Test
	public void clockStartIsRefusedWhileTheJuryDecisionCardIsShown() {
		reviewAfterLift(W, W, W);
		callForVotes();
		reviewVotes(W, W, W);
		juryVotes(W, W, W, W);
		confirmGoodLift();
		awaitVerdict();
		// the test timers fire at once: the FOP has already resumed lifting, but the attempt boards still show
		// the jury decision card for 5 s
		assertEquals(FOPState.CURRENT_ATHLETE_DISPLAYED, this.fop.getState());
		this.recorder.errors.clear();
		post(new FOPEvent.TimeStarted(new Object()));
		assertEquals("the clock does not start while the card is shown", FOPState.CURRENT_ATHLETE_DISPLAYED,
		        this.fop.getState());
		assertTrue("the timekeeper is told", this.recorder.await(this.recorder.errors, n -> true));

		// an explicit Resume ends the decision cycle
		post(new FOPEvent.JuryResume(new Object()));
		post(new FOPEvent.TimeStarted(new Object()));
		assertEquals("the clock starts after the Resume", FOPState.TIME_RUNNING, this.fop.getState());
	}

	@Test
	public void juryBoxResumeEndsAReviewWaitingForTheRule() {
		reviewAfterLift(W, W, R);
		callForVotes();
		reviewVotes(W, R, R);
		juryVotes(W, R, R, R);
		assertTrue("the No Lift result waits for the rule", this.fop.getPanelVoteUpdate(this).isComplete());

		// the jury box (MQTT) has no session: the StartLifting that follows Resume must still reach this platform
		OwlcmsSession.setFop(null);
		post(new FOPEvent.JuryResume(new Object()));
		assertEquals("the review ends", FOPState.CURRENT_ATHLETE_DISPLAYED, this.fop.getState());
		assertFalse("the review vote is closed", this.fop.isPanelVoteOpen());
		assertFalse("the result is cleared", this.fop.getPanelVoteUpdate(this).isComplete());
	}

	// ---------------------------------------------------------------- clock start in each phase of the review

	@Test
	public void clockStartIsRefusedDuringTheReviewBreakBeforeTheVote() {
		reviewAfterLift(W, W, W);
		assertClockStartRefused("Phase B, video review in progress", FOPState.BREAK);
		assertTrue("the vote can still be called", this.fop.isPanelVoteCallable());
	}

	@Test
	public void clockStartIsRefusedWhileTheReviewVoteIsOpen() {
		reviewAfterLift(W, W, W);
		callForVotes();
		reviewVotes(R, R);
		juryVotes(R, R);
		assertClockStartRefused("Phase B, vote open", FOPState.BREAK);
		assertTrue("the vote stays open", this.fop.isPanelVoteOpen());
		assertEquals("the votes received are kept", Boolean.FALSE, this.fop.getReviewRefereeDecision()[0]);
	}

	@Test
	public void clockStartIsRefusedWhileTheNoLiftRuleIsAwaited() {
		reviewAfterLift(W, W, W);
		callForVotes();
		reviewVotes(R, R, R);
		juryVotes(R, R, R, R);
		assertTrue(this.recorder.await(this.recorder.updates, u -> Boolean.FALSE.equals(u.getMajority())));
		assertClockStartRefused("Phase B, No Lift waiting for the rule", FOPState.BREAK);
		assertTrue("the vote is still open for the Chair's rule", this.fop.isPanelVoteOpen());
	}

	@Test
	public void clockStartIsRefusedWhileTheNoLiftCardIsShown() {
		reviewAfterLift(W, W, W);
		callForVotes();
		reviewVotes(R, R, R);
		juryVotes(R, R, R, R);
		post(new FOPEvent.JuryDecision(this.fop.getAthleteUnderReview(), new Object(), R, true, 5));
		awaitVerdict();
		assertEquals(FOPState.CURRENT_ATHLETE_DISPLAYED, this.fop.getState());
		assertTrue(this.fop.isJuryDecisionCardShown());
		assertClockStartRefused("Phase C, No Lift card shown", FOPState.CURRENT_ATHLETE_DISPLAYED);

		post(new FOPEvent.JuryResume(new Object()));
		assertFalse("Resume ends the cycle", this.fop.isJuryDecisionCardShown());
		post(new FOPEvent.TimeStarted(new Object()));
		assertEquals(FOPState.TIME_RUNNING, this.fop.getState());
	}

	@Test
	public void clockStartIsAcceptedOnceTheCardHasExpired() {
		reviewAfterLift(W, W, W);
		callForVotes();
		reviewVotes(W, W, W);
		juryVotes(W, W, W, W);
		confirmGoodLift();
		awaitVerdict();
		assertTrue(this.fop.isJuryDecisionCardShown());
		this.fop.expireJuryDecisionCardForTests();
		this.recorder.errors.clear();
		post(new FOPEvent.TimeStarted(new Object()));
		assertEquals("the clock starts once the card is gone", FOPState.TIME_RUNNING, this.fop.getState());
		assertTrue("no refusal", this.recorder.errors.isEmpty());
	}

	/** a clock start is refused in the current state, the timekeeper is told, and the state does not change */
	private void assertClockStartRefused(String phase, FOPState expectedState) {
		this.recorder.errors.clear();
		post(new FOPEvent.TimeStarted(new Object()));
		assertEquals(phase + ": the clock does not start", expectedState, this.fop.getState());
		assertTrue(phase + ": the timekeeper is told", this.recorder.await(this.recorder.errors, n -> true));
	}

	@Test
	public void resumeAfterASummonDoesNotLeaveTheJuryVotesAwaited() {
		reviewAfterLift(W, W, W);
		callForVotes();
		reviewVotes(W, W, W);
		juryVotes(W, W, W, W);
		confirmGoodLift();
		awaitVerdict();
		assertEquals("the break ends by itself", FOPState.CURRENT_ATHLETE_DISPLAYED, this.fop.getState());
		assertFalse("the review is over", this.fop.isPanelReview());
		// the attempt boards show the jury decision card for 5 s; the Chair's Resume ends the cycle
		post(new FOPEvent.JuryResume(new Object()));

		// next lift, the jury does not vote; the Chair summons the referees, deliberates, then resumes
		lift(W, W, W);
		post(new FOPEvent.SummonReferee(new Object(), 0));
		assertTrue("the referees are summoned", this.recorder.await(this.recorder.summons, r -> r.ref == 0));
		assertEquals("the summon stops lifting", FOPState.BREAK, this.fop.getState());
		assertEquals(BreakType.JURY, this.fop.getBreakType());
		assertFalse("a deliberation is not a panel review", this.fop.isPanelReview());
		post(new FOPEvent.StartLifting(new Object()));
		assertFalse(this.fop.isJuryVotesAwaited());
		post(new FOPEvent.TimeStarted(new Object()));
		assertEquals("the clock starts after the resume", FOPState.TIME_RUNNING, this.fop.getState());
	}

	@Test
	public void reviewVoteReversesToNoLiftWithTheChairsRule() {
		reviewAfterLift(W, W, R);
		// the Referee call button of the jury box requests the new decision
		post(new FOPEvent.SummonReferee(new Object(), 0));
		assertTrue(this.fop.isPanelVoteOpen());
		reviewVotes(R, R, R);
		juryVotes(R, R, R, R);
		assertEquals("a No Lift waits for the technical rule", FOPState.BREAK, this.fop.getState());
		assertTrue("jury displays reveal when the last vote arrives",
		        this.recorder.await(this.recorder.updates,
		                u -> u.isComplete() && !u.isPublicReveal()));
		assertFalse("the decision is not flagged as revealed before the rule is given",
		        this.recorder.updates.stream().anyMatch(UIEvent.PanelVoteUpdate::isPublicReveal));

		post(new FOPEvent.JuryDecision(this.fop.getAthleteUnderReview(), new Object(), R, true, 3));
		assertTrue("the decision is flagged as revealed with the rule",
		        this.recorder.await(this.recorder.updates, UIEvent.PanelVoteUpdate::isPublicReveal));
		UIEvent.JuryNotification verdict = awaitVerdict();
		assertEquals(JuryDeliberationEventType.BAD_LIFT, verdict.getDeliberationEventType());
		assertEquals(Integer.valueOf(3), verdict.getReasonCode());
		assertFalse(verdict.isChairEntered());
		assertFalse(verdict.isWaitForAnnouncer());
		assertEquals(FOPState.CURRENT_ATHLETE_DISPLAYED, this.fop.getState());
		assertGoodLift(false);
	}

	@Test
	public void noLiftButtonAfterANoLiftVoteIsTheVotesDecision() {
		reviewAfterLift(W, W, R);
		callForVotes();
		reviewVotes(R, R, R);
		juryVotes(R, R, R, R);
		assertEquals("a No Lift waits for the technical rule", FOPState.BREAK, this.fop.getState());
		int resetsBefore = this.recorder.displayResets.size();

		// the Chair closed the rule dialog, then used the No Lift button to give the rule
		post(new FOPEvent.JuryDecision(this.fop.getAthleteUnderReview(), new Object(), R, true, 3, true));
		UIEvent.JuryNotification verdict = awaitVerdict();
		assertFalse("the decision of the vote is not marked as entered by the Chair", verdict.isChairEntered());
		assertEquals("the votes are not cleared", resetsBefore, this.recorder.displayResets.size());
		assertTrue("the vote is revealed with the decision",
		        this.recorder.await(this.recorder.updates, UIEvent.PanelVoteUpdate::isPublicReveal));
		assertGoodLift(false);
	}

	@Test
	public void goodLiftButtonAgainstANoLiftVoteIsFlagged() {
		reviewAfterLift(W, W, R);
		callForVotes();
		reviewVotes(R, R, R);
		juryVotes(R, R, R, R);
		post(new FOPEvent.JuryDecision(this.fop.getAthleteUnderReview(), new Object(), W, true, null, true));
		UIEvent.JuryNotification verdict = awaitVerdict();
		assertTrue("Jury Chair Decision Against the Vote", verdict.isAgainstVote());
		assertFalse("not the informational trace", verdict.isChairEntered());
		assertFalse("the votes are cleared", this.recorder.displayResets.isEmpty());
		assertGoodLift(true);
	}

	@Test
	public void chairOverrideIsMarkedAndAppliedWithoutTheSpeaker() {
		reviewAfterLift(W, W, W);
		callForVotes();
		reviewVotes(R);
		Athlete underReview = this.fop.getAthleteUnderReview();
		// the Chair uses the No Lift button while the review vote is in progress
		post(new FOPEvent.JuryDecision(underReview, new Object(), R, true, 2, true));
		assertFalse("the vote is closed", this.fop.isPanelVoteOpen());
		assertTrue("the review vote is abandoned", this.recorder.updates.stream()
		        .anyMatch(u -> !u.isOpen() && !u.isComplete()));
		assertFalse("the jury displays are cleared", this.recorder.displayResets.isEmpty());
		for (Boolean vote : this.fop.getJuryMemberDecision()) {
			assertNull("the jury votes are cleared", vote);
		}
		UIEvent.JuryNotification verdict = awaitVerdict();
		assertTrue("Jury Chair Entered Decision", verdict.isChairEntered());
		assertFalse("the vote was incomplete", verdict.isAgainstVote());
		assertFalse("the Speaker is only informed", verdict.isWaitForAnnouncer());
		assertEquals(Integer.valueOf(2), verdict.getReasonCode());
		assertEquals(FOPState.CURRENT_ATHLETE_DISPLAYED, this.fop.getState());
		assertGoodLift(false);
	}

	@Test
	public void recallBuzzesOneRefereeWithoutClearingVotes() {
		reviewAfterLift(W, W, W);
		callForVotes();
		reviewVotes(R);
		post(new FOPEvent.SummonReferee(new Object(), 2));
		assertTrue(this.recorder.await(this.recorder.voteCalls, c -> c.getRef() == 2));
		assertEquals(Boolean.FALSE, this.fop.getReviewRefereeDecision()[0]);
		assertTrue(this.fop.isPanelVoteOpen());
	}

	@Test
	public void cancelledVoteKeepsTheBreak() {
		reviewAfterLift(W, W, W);
		callForVotes();
		reviewVotes(R, R);
		juryVotes(R);
		post(new FOPEvent.PanelVoteCancelled(new Object()));
		assertFalse(this.fop.isPanelVoteOpen());
		assertEquals(FOPState.BREAK, this.fop.getState());
		assertNull(this.fop.getReviewRefereeDecision()[0]);
		assertNull(this.fop.getJuryMemberDecision()[0]);
		callForVotes();
		assertTrue("the vote can be called again", this.fop.isPanelVoteOpen());
	}

	@Test
	public void completedVoteIsLocked() {
		reviewAfterLift(W, W, W);
		callForVotes();
		reviewVotes(W, W, W);
		juryVotes(W, W, W, W);
		assertResultWaitsForTheChair();
		juryVote(0, R);
		reviewVotes(R);
		assertEquals("a changed jury vote is ignored", Boolean.TRUE, this.fop.getJuryMemberDecision()[0]);
		assertEquals("a changed referee vote is ignored", Boolean.TRUE, this.fop.getReviewRefereeDecision()[0]);
		assertEquals(Boolean.TRUE, this.fop.getPanelVoteMajority());
	}

	@Test
	public void cancelVoteResultClearsEverythingAndAllowsANewVote() {
		reviewAfterLift(W, W, W);
		callForVotes();
		reviewVotes(R, R, R);
		juryVotes(R, R, R, R);
		assertTrue(this.recorder.await(this.recorder.ruleRequests, r -> r.isForVote() && !r.isCancelled()));
		int resetsBefore = this.recorder.displayResets.size();

		// the jury says a vote was entered by mistake
		post(new FOPEvent.PanelVoteCancelled(new Object()));
		assertFalse(this.fop.isPanelVoteOpen());
		assertNull(this.fop.getPanelVoteMajority());
		assertEquals(FOPState.BREAK, this.fop.getState());
		assertTrue("the rule dialog is withdrawn", this.recorder.await(this.recorder.ruleRequests,
		        UIEvent.JuryRuleRequired::isCancelled));
		assertTrue("the displays and devices are cleared",
		        this.recorder.await(this.recorder.displayResets, r -> this.recorder.displayResets.size() > resetsBefore));
		assertNoDecision();

		// the new vote gives the other result
		callForVotes();
		reviewVotes(W, W, W);
		juryVotes(W, W, W, W);
		assertResultWaitsForTheChair();
		confirmGoodLift();
		assertFalse(awaitVerdict().isChairEntered());
		assertGoodLift(true);
	}

	@Test
	public void summonAllMeansSummonInAReviewStartedByTheChairWithoutVideo() {
		fourMemberDeliberationWithoutVideo(W, W, W);
		assertFalse(this.fop.isSummonAllVote());
		juryVotes(R, R);
		post(new FOPEvent.SummonReferee(new Object(), 0));
		assertTrue("the referees are summoned", this.recorder.await(this.recorder.summons, r -> r.ref == 0));
		assertEquals("the votes are not cleared", Boolean.FALSE, this.fop.getJuryMemberDecision()[0]);
	}

	@Test
	public void summonAllCallsTheVoteAfterAnAutomaticStopWithoutVideo() {
		Competition.getCurrent().setVideoPlaybackTechnology(false);
		setSwitch(FeatureSwitch.AUTOMATIC_BREAK_NO_VPT, true);
		lift(W, W, W);
		juryVotes(R, R, R, R);
		assertTrue(this.fop.isJuryReview());
		assertTrue("Summon All is a vote", this.fop.isSummonAllVote());
		post(new FOPEvent.SummonReferee(new Object(), 0));
		assertTrue("the vote is called", awaitCondition(() -> this.fop.isPanelVoteOpen()));
		assertNull("the jury votes are cleared", this.fop.getJuryMemberDecision()[0]);
		assertTrue("the referees are not summoned", this.recorder.summons.isEmpty());
	}

	@Test
	public void summonAllCallsTheVoteOfAThreeMemberJuryWhenTheAutomaticStopIsOn() {
		setSwitch(FeatureSwitch.AUTOMATIC_BREAK_NO_VPT, true);
		juryDeliberation(3, W, W, W);
		assertFalse("the vote is not open", this.fop.isPanelVoteOpen());
		assertTrue("Summon All is a vote", this.fop.isSummonAllVote());
		post(new FOPEvent.SummonReferee(new Object(), 0));
		assertTrue("the vote is open", awaitCondition(() -> this.fop.isPanelVoteOpen()));
		assertTrue("the referees are not summoned", this.recorder.summons.isEmpty());
	}

	@Test
	public void summonAllSummonsForAThreeMemberJuryWhenTheAutomaticStopIsOff() {
		setSwitch(FeatureSwitch.AUTOMATIC_BREAK_NO_VPT, false);
		juryDeliberation(3, W, W, W);
		assertFalse("Summon All is not a vote", this.fop.isSummonAllVote());
		post(new FOPEvent.SummonReferee(new Object(), 0));
		assertTrue("the referees are summoned", this.recorder.await(this.recorder.summons, r -> r.ref == 0));
	}

	@Test
	public void individualSummonSummonsOneRefereeWhenTheAutomaticStopIsOn() {
		setSwitch(FeatureSwitch.AUTOMATIC_BREAK_NO_VPT, true);
		juryDeliberation(3, W, W, W);
		post(new FOPEvent.SummonReferee(new Object(), 1));
		assertTrue("the referee is summoned", this.recorder.await(this.recorder.summons, r -> r.ref == 1));
		assertFalse("the vote is not opened", this.fop.isPanelVoteOpen());
	}

	@Test
	public void summonAllOutsideABreakStopsLifting() {
		lift(W, W, W);
		juryVotes(W, W, W, W);
		assertEquals(FOPState.CURRENT_ATHLETE_DISPLAYED, this.fop.getState());
		post(new FOPEvent.SummonReferee(new Object(), 0));
		assertTrue("the referees are summoned", this.recorder.await(this.recorder.summons, r -> r.ref == 0));
		assertEquals("lifting stops", FOPState.BREAK, this.fop.getState());
		assertEquals("as for summoning one referee", BreakType.JURY, this.fop.getBreakType());
		assertFalse("no vote", this.fop.isPanelVoteOpen());
		assertTrue("no vote call", this.recorder.voteCalls.isEmpty());
	}

	@Test
	public void summonDuringLiftingStartsAJurySummonBreak() {
		lift(W, W, W);
		juryVotes(W, W, W, W);
		post(new FOPEvent.SummonReferee(new Object(), 2));
		assertTrue("the referee is summoned", this.recorder.await(this.recorder.summons, r -> r.ref == 2));
		assertEquals("a jury break", BreakType.JURY, this.fop.getBreakType());
		assertTrue("JURY.Summon", this.fop.isSummonBreak());
		assertReviewLabel(ReviewLabels.JURY_DISCUSSION);
		UIEvent.JuryNotification started = awaitDeliberationStarted();
		assertTrue(started.isSummonBreak());
		assertEquals(ReviewLabels.JURY_DISCUSSION, started.getDeliberationStartedKey());
	}

	@Test
	public void summonAllDuringLiftingStartsAJurySummonBreak() {
		lift(W, W, W);
		juryVotes(W, W, W, W);
		post(new FOPEvent.SummonReferee(new Object(), 0));
		assertTrue("the referees are summoned", this.recorder.await(this.recorder.summons, r -> r.ref == 0));
		assertTrue("JURY.Summon", this.fop.isSummonBreak());
		assertReviewLabel(ReviewLabels.JURY_DISCUSSION);
		assertTrue("no vote call", this.recorder.voteCalls.isEmpty());

		// a summon is not a review: Summon All summons the referees again, it does not call for votes
		assertFalse(this.fop.isSummonAllVote());
		post(new FOPEvent.SummonReferee(new Object(), 0));
		assertTrue("summoned again", awaitCondition(
		        () -> this.recorder.summons.stream().filter(r -> r.ref == 0).count() == 2));
		assertFalse("no vote", this.fop.isPanelVoteOpen());
		assertTrue("no vote call", this.recorder.voteCalls.isEmpty());
		assertTrue("still JURY.Summon", this.fop.isSummonBreak());
	}

	@Test
	public void summonDuringATechnicalBreakSwitchesToAJurySummonBreak() {
		lift(W, W, W);
		juryVotes(W, W, W, W);
		post(new FOPEvent.BreakStarted(BreakType.TECHNICAL, CountdownType.INDEFINITE, 0, null, true, new Object()));
		assertEquals(BreakType.TECHNICAL, this.fop.getBreakType());
		post(new FOPEvent.SummonReferee(new Object(), 1));
		assertTrue("the referee is summoned", this.recorder.await(this.recorder.summons, r -> r.ref == 1));
		assertEquals("a jury break", BreakType.JURY, this.fop.getBreakType());
		assertTrue("JURY.Summon", this.fop.isSummonBreak());
		assertReviewLabel(ReviewLabels.JURY_DISCUSSION);
	}

	@Test
	public void summonDuringAMarshalBreakSwitchesToAJurySummonBreak() {
		lift(W, W, W);
		juryVotes(W, W, W, W);
		post(new FOPEvent.BreakStarted(BreakType.MARSHAL, CountdownType.INDEFINITE, 0, null, true, new Object()));
		post(new FOPEvent.SummonReferee(new Object(), 0));
		assertTrue("the referees are summoned", this.recorder.await(this.recorder.summons, r -> r.ref == 0));
		assertEquals(BreakType.JURY, this.fop.getBreakType());
		assertTrue("JURY.Summon", this.fop.isSummonBreak());
	}

	@Test
	public void summonDuringACountdownKeepsTheCountdown() {
		lift(W, W, W);
		juryVotes(W, W, W, W);
		post(new FOPEvent.BreakStarted(BreakType.FIRST_CJ, CountdownType.DURATION, 600_000, null, true,
		        new Object()));
		assertEquals(BreakType.FIRST_CJ, this.fop.getBreakType());
		assertTrue("the countdown runs", this.fop.getBreakTimer().isRunning());
		post(new FOPEvent.SummonReferee(new Object(), 1));
		assertTrue("the referee is summoned", this.recorder.await(this.recorder.summons, r -> r.ref == 1));
		assertEquals("the countdown goes on", BreakType.FIRST_CJ, this.fop.getBreakType());
		assertTrue("the countdown still runs", this.fop.getBreakTimer().isRunning());
		assertFalse("not JURY.Summon", this.fop.isSummonBreak());
	}

	@Test
	public void deliberationDuringAJurySummonBreakRelabelsIt() {
		lift(W, W, W);
		juryVotes(W, W, W, W);
		post(new FOPEvent.SummonReferee(new Object(), 1));
		assertReviewLabel(ReviewLabels.JURY_DISCUSSION);
		post(new FOPEvent.BreakStarted(BreakType.JURY, CountdownType.INDEFINITE, 0, null, true, new Object()));
		assertTrue("renamed", this.recorder.await(this.recorder.notifications,
		        n -> n.isRelabel() && n.getDeliberationEventType() == JuryDeliberationEventType.START_DELIBERATION));
		assertEquals("still a jury break", BreakType.JURY, this.fop.getBreakType());
		assertFalse("no longer JURY.Summon", this.fop.isSummonBreak());
		assertReviewLabel(ReviewLabels.PANEL_REVIEW);
		UIEvent.JuryNotification relabel = this.recorder.notifications.stream()
		        .filter(UIEvent.JuryNotification::isRelabel).findFirst().orElseThrow();
		assertEquals("JuryNotification.PanelDeliberationStarted", relabel.getDeliberationStartedKey());
	}

	@Test
	public void challengeDuringAJurySummonBreakEndsIt() {
		lift(R, R, W);
		juryVotes(R, R, R, R);
		post(new FOPEvent.SummonReferee(new Object(), 1));
		assertTrue("JURY.Summon", this.fop.isSummonBreak());
		post(new FOPEvent.BreakStarted(BreakType.CHALLENGE, CountdownType.INDEFINITE, 0, null, true, new Object()));
		assertEquals(BreakType.CHALLENGE, this.fop.getBreakType());
		assertFalse(this.fop.isSummonBreak());
		assertReviewLabel(ReviewLabels.CHALLENGE);
	}

	@Test
	public void callForVotesIsRefusedDuringAJurySummonBreak() {
		lift(W, W, W);
		juryVotes(W, W, W, W);
		post(new FOPEvent.SummonReferee(new Object(), 3));
		assertReviewLabel(ReviewLabels.JURY_DISCUSSION);
		assertFalse("no review: nothing to vote on", this.fop.isPanelVoteCallable());
		callForVotes();
		assertTrue(this.recorder.await(this.recorder.errors, n -> "PanelVoteCalled".equals(n.getFopEventString())));
		assertFalse(this.fop.isPanelVoteOpen());
		assertReviewLabel(ReviewLabels.JURY_DISCUSSION);

		// Deliberation turns the summon into a review: the vote can then be called
		post(new FOPEvent.BreakStarted(BreakType.JURY, CountdownType.INDEFINITE, 0, null, true, new Object()));
		assertTrue(this.fop.isPanelVoteCallable());
		callForVotes();
		assertTrue(awaitCondition(() -> this.fop.isPanelVoteOpen()));
		assertReviewLabel(ReviewLabels.PANEL_VOTE);
	}

	@Test
	public void resumeEndsTheJurySummonBreak() {
		lift(W, W, W);
		juryVotes(W, W, W, W);
		post(new FOPEvent.SummonReferee(new Object(), 1));
		post(new FOPEvent.JuryResume(new Object()));
		assertTrue("lifting resumes", awaitCondition(() -> this.fop.getState() != FOPState.BREAK));
		assertFalse(this.fop.isSummonBreak());
		assertTrue("a jury break ends as usual", this.recorder.await(this.recorder.notifications,
		        n -> n.getDeliberationEventType() == JuryDeliberationEventType.END_JURY_BREAK));
	}

	@Test
	public void jurySummonBreakOpensNoVoteForAThreeMemberJury() {
		this.fop.setJurySize(3);
		lift(W, W, W);
		juryVotes(W, R);
		post(new FOPEvent.SummonReferee(new Object(), 1));
		assertTrue("the referee is summoned", this.recorder.await(this.recorder.summons, r -> r.ref == 1));
		assertTrue("JURY.Summon", this.fop.isSummonBreak());
		assertFalse("a pause, not a vote", this.fop.isPanelVoteOpen());
		assertTrue("no vote call", this.recorder.voteCalls.isEmpty());
		assertEquals("the jury votes are kept", Boolean.FALSE, this.fop.getJuryMemberDecision()[1]);
		assertNotNull("and shown", this.fop.getPanelReviewInitialVotes());

		// no unfinished vote for the announcer to confirm
		post(new FOPEvent.JuryResume(new Object()));
		assertTrue("lifting resumes", awaitCondition(() -> this.fop.getState() != FOPState.BREAK));
		assertFalse(this.fop.isPanelVoteOpen());
	}

	@Test
	public void deliberationDuringAJurySummonBreakOpensTheVoteForAThreeMemberJury() {
		this.fop.setJurySize(3);
		lift(W, W, W);
		juryVotes(W, R, R);
		post(new FOPEvent.SummonReferee(new Object(), 1));
		assertFalse(this.fop.isPanelVoteOpen());

		post(new FOPEvent.BreakStarted(BreakType.JURY, CountdownType.INDEFINITE, 0, null, true, new Object()));
		assertFalse("no longer JURY.Summon", this.fop.isSummonBreak());
		assertTrue("the vote opens at once, as for a Deliberation", this.fop.isPanelVoteOpen());
		assertNull("the jury lights are cleared", this.fop.getJuryMemberDecision()[1]);
		assertNull(this.fop.getPanelReviewInitialVotes());
	}

	@Test
	public void challengeDuringAJurySummonBreakOpensTheVoteForAThreeMemberJury() {
		this.fop.setJurySize(3);
		lift(R, R, W);
		juryVotes(W, W, W);
		post(new FOPEvent.SummonReferee(new Object(), 1));
		assertFalse(this.fop.isPanelVoteOpen());

		post(new FOPEvent.BreakStarted(BreakType.CHALLENGE, CountdownType.INDEFINITE, 0, null, true, new Object()));
		assertEquals(BreakType.CHALLENGE, this.fop.getBreakType());
		assertTrue("the vote opens at once, as for a Challenge", this.fop.isPanelVoteOpen());
		assertNull("the jury lights are cleared", this.fop.getJuryMemberDecision()[0]);
	}

	@Test
	public void summonDuringADeliberationKeepsTheDeliberation() {
		lift(W, W, W);
		juryVotes(W, W, W, W);
		post(new FOPEvent.BreakStarted(BreakType.JURY, CountdownType.INDEFINITE, 0, null, true, new Object()));
		post(new FOPEvent.SummonReferee(new Object(), 1));
		assertTrue("the referee is summoned", this.recorder.await(this.recorder.summons, r -> r.ref == 1));
		assertFalse("not JURY.Summon", this.fop.isSummonBreak());
		assertReviewLabel(ReviewLabels.PANEL_REVIEW);
	}

	@Test
	public void summoningTheTechnicalControllerIsNotABreak() {
		lift(W, W, W);
		juryVotes(W, W, W, W);
		post(new FOPEvent.SummonReferee(new Object(), 4));
		assertTrue("the TC is summoned", this.recorder.await(this.recorder.summons, r -> r.ref == 4));
		assertEquals(FOPState.CURRENT_ATHLETE_DISPLAYED, this.fop.getState());
		assertFalse(this.fop.isSummonBreak());
	}

	private UIEvent.JuryNotification awaitDeliberationStarted() {
		assertTrue(this.recorder.await(this.recorder.notifications,
		        n -> n.getDeliberationEventType() == JuryDeliberationEventType.START_DELIBERATION));
		return this.recorder.notifications.stream()
		        .filter(n -> n.getDeliberationEventType() == JuryDeliberationEventType.START_DELIBERATION)
		        .findFirst().orElseThrow();
	}

	@Test
	public void deliberationIsIgnoredAfterAnAutomaticStopWithoutVideo() {
		Competition.getCurrent().setVideoPlaybackTechnology(false);
		setSwitch(FeatureSwitch.AUTOMATIC_BREAK_NO_VPT, true);
		lift(W, W, W);
		juryVotes(R, R, R, R);
		assertTrue(this.fop.isJuryReview());
		post(new FOPEvent.BreakStarted(BreakType.JURY, CountdownType.INDEFINITE, 0, null, true, new Object()));
		post(new FOPEvent.BreakStarted(BreakType.CHALLENGE, CountdownType.INDEFINITE, 0, null, true, new Object()));
		assertEquals(BreakType.JURY, this.fop.getBreakType());
		assertTrue("still the automatic deliberation", this.fop.isJuryReview());
		assertFalse("no vote is called", this.fop.isPanelVoteOpen());
		assertEquals("the jury votes are kept", Boolean.FALSE, this.fop.getJuryMemberDecision()[0]);
		assertTrue("the referees are not summoned", this.recorder.summons.isEmpty());
		assertFalse("not renamed", this.recorder.notifications.stream().anyMatch(UIEvent.JuryNotification::isRelabel));
	}

	@Test
	public void deliberationIsIgnoredInAnAdjudicationPanelReview() {
		reviewAfterLift(W, W, W);
		post(new FOPEvent.BreakStarted(BreakType.JURY, CountdownType.INDEFINITE, 0, null, true, new Object()));
		post(new FOPEvent.BreakStarted(BreakType.CHALLENGE, CountdownType.INDEFINITE, 0, null, true, new Object()));
		assertEquals(BreakType.JURY, this.fop.getBreakType());
		assertTrue("still the Adjudication Panel Review", this.fop.isPanelReview());
		assertFalse("no vote is called", this.fop.isPanelVoteOpen());
		assertTrue("no vote call", this.recorder.voteCalls.isEmpty());
		assertEquals("the jury votes are kept", Boolean.FALSE, this.fop.getJuryMemberDecision()[0]);
		assertFalse("not renamed", this.recorder.notifications.stream().anyMatch(UIEvent.JuryNotification::isRelabel));
	}

	@Test
	public void deliberationRenamesAChallengeWithVideo() {
		lift(R, R, W);
		juryVotes(R, R, R, R);
		post(new FOPEvent.BreakStarted(BreakType.CHALLENGE, CountdownType.INDEFINITE, 0, null, true, new Object()));
		assertEquals(BreakType.CHALLENGE, this.fop.getBreakType());
		post(new FOPEvent.BreakStarted(BreakType.JURY, CountdownType.INDEFINITE, 0, null, true, new Object()));
		assertEquals("renamed", BreakType.JURY, this.fop.getBreakType());
		assertTrue(this.recorder.await(this.recorder.notifications,
		        n -> n.isRelabel() && n.getDeliberationEventType() == JuryDeliberationEventType.START_DELIBERATION));
		assertFalse("no vote until it is called", this.fop.isPanelVoteOpen());
		assertTrue("no vote call", this.recorder.voteCalls.isEmpty());
		assertEquals("the lift's votes stay", Boolean.FALSE, this.fop.getJuryMemberDecision()[0]);
		assertNotNull("the lift's votes are shown", this.fop.getPanelReviewInitialVotes());
	}

	@Test
	public void chairDeliberationOnThePanelKeepsTheLightsUntilTheVote() {
		lift(W, W, W);
		juryVotes(W, W, W, W);
		assertEquals("the panel agrees: lifting goes on", FOPState.CURRENT_ATHLETE_DISPLAYED, this.fop.getState());
		post(new FOPEvent.BreakStarted(BreakType.JURY, CountdownType.INDEFINITE, 0, null, true, new Object()));
		assertEquals(BreakType.JURY, this.fop.getBreakType());
		assertFalse("no vote until it is called", this.fop.isPanelVoteOpen());
		assertTrue("no vote call", this.recorder.voteCalls.isEmpty());
		assertEquals("the votes on the lift stay", Boolean.TRUE, this.fop.getJuryMemberDecision()[0]);
		assertNotNull("the votes on the lift are shown", this.fop.getPanelReviewInitialVotes());
		assertEquals("the referees' lights stay", Boolean.TRUE, this.fop.getRefereeDecision()[0]);

		// pressed again, Deliberation does nothing
		int notifications = this.recorder.notifications.size();
		post(new FOPEvent.BreakStarted(BreakType.JURY, CountdownType.INDEFINITE, 0, null, true, new Object()));
		assertFalse(this.fop.isPanelVoteOpen());
		assertEquals(notifications, this.recorder.notifications.size());

		// Summon All on the jury device: let's vote
		post(new FOPEvent.SummonReferee(new Object(), 0));
		assertTrue("the vote is called", this.recorder.await(this.recorder.voteCalls, c -> c.getRef() == 0));
		assertTrue(this.fop.isPanelVoteOpen());
		assertNull("the votes are cleared for the vote", this.fop.getJuryMemberDecision()[0]);
	}

	@Test
	public void endingTheBreakDiscardsAnUnfinishedVote() {
		reviewAfterLift(W, W, W);
		callForVotes();
		reviewVotes(R, R, R);
		post(new FOPEvent.StartLifting(new Object()));
		assertFalse(this.fop.isPanelVoteOpen());
		assertEquals(FOPState.CURRENT_ATHLETE_DISPLAYED, this.fop.getState());
		assertGoodLift(true);
	}

	@Test
	public void refereeVotesInABreakAreRefusedWithoutAReviewVote() {
		reviewAfterLift(W, W, W);
		reviewVotes(R);
		assertNull(this.fop.getReviewRefereeDecision()[0]);
		assertEquals(FOPState.BREAK, this.fop.getState());
	}

	@Test
	public void challengeAllowsTheVoteWithoutSummoningTheReferees() {
		lift(R, R, R);
		juryVotes(R, R, R, R);
		post(new FOPEvent.BreakStarted(BreakType.CHALLENGE, CountdownType.INDEFINITE, 0, null, true, new Object()));
		assertEquals(BreakType.CHALLENGE, this.fop.getBreakType());
		assertTrue(this.fop.isPanelVoteCallable());
		callForVotes();
		assertTrue(this.fop.isPanelVoteOpen());
		assertTrue("the vote call summons the referees",
		        this.recorder.await(this.recorder.voteCalls, c -> c.getRef() == 0));
		assertTrue("no summon at break start", this.recorder.summons.isEmpty());
	}

	@Test
	public void challengeWithVideoIsTheAdjudicationPanelReview() {
		lift(R, R, W);
		juryVotes(R, R, R, R);
		assertFalse("the panel agrees with the referees", this.fop.isPanelReview());
		post(new FOPEvent.BreakStarted(BreakType.CHALLENGE, CountdownType.INDEFINITE, 0, null, true, new Object()));
		assertEquals(BreakType.CHALLENGE, this.fop.getBreakType());
		assertTrue("labelled Challenge", this.recorder.await(this.recorder.notifications,
		        n -> n.getDeliberationEventType() == JuryDeliberationEventType.CHALLENGE));
		assertEquals("the lift's jury votes are kept until the vote is called", Boolean.FALSE,
		        this.fop.getJuryMemberDecision()[0]);
		assertNotNull("the lift's votes are shown", this.fop.getPanelReviewInitialVotes());

		callForVotes();
		assertNull("jury votes cleared", this.fop.getJuryMemberDecision()[0]);
		reviewVotes(W, W, R);
		juryVotes(W, W, R, R);
		assertResultWaitsForTheChair();
		assertEquals("4 white, 3 red: the 7-person majority reverses", Boolean.TRUE,
		        this.fop.getPanelVoteMajority());
		confirmGoodLift();
		UIEvent.JuryNotification verdict = awaitVerdict();
		assertEquals(JuryDeliberationEventType.GOOD_LIFT, verdict.getDeliberationEventType());
		assertFalse("the result of the vote", verdict.isChairEntered());
		assertGoodLift(true);
	}

	@Test
	public void challengeWithoutVideoIsAJuryDeliberation() {
		Competition.getCurrent().setVideoPlaybackTechnology(false);
		lift(R, R, W);
		juryVotes(W, W, W, R);
		post(new FOPEvent.BreakStarted(BreakType.CHALLENGE, CountdownType.INDEFINITE, 0, null, true, new Object()));
		assertEquals(BreakType.CHALLENGE, this.fop.getBreakType());
		assertTrue("labelled Challenge", this.recorder.await(this.recorder.notifications,
		        n -> n.getDeliberationEventType() == JuryDeliberationEventType.CHALLENGE));
		assertFalse("summoning the referees is the Chair's decision",
		        this.recorder.summons.stream().anyMatch(s -> s.ref == 0));

		callForVotes();
		reviewVotes(R);
		assertNull("the referees do not vote again", this.fop.getReviewRefereeDecision()[0]);
		juryVotes(W, W, W, R);
		// not unanimous: the referees' decision stands, once the Chair confirms it
		assertResultWaitsForTheChair();
		assertEquals(Boolean.FALSE, this.fop.getPanelVoteMajority());
		post(new FOPEvent.JuryDecision(this.fop.getAthleteUnderReview(), new Object(), R, true, 1, true));
		UIEvent.JuryNotification verdict = awaitVerdict();
		assertEquals(JuryDeliberationEventType.BAD_LIFT, verdict.getDeliberationEventType());
		assertFalse(verdict.isChairEntered());
		assertFalse(verdict.isAgainstVote());
		assertGoodLift(false);
	}

	@Test
	public void threeMemberDeliberationResultsShowOnlyTheJuryVotes() {
		assertJuryOnlyResultLights(3, BreakType.JURY);
	}

	@Test
	public void threeMemberChallengeResultsShowOnlyTheJuryVotes() {
		assertJuryOnlyResultLights(3, BreakType.CHALLENGE);
	}

	@Test
	public void fourMemberDeliberationResultsShowOnlyTheJuryVotes() {
		assertJuryOnlyResultLights(4, BreakType.JURY);
	}

	@Test
	public void fourMemberChallengeResultsShowOnlyTheJuryVotes() {
		assertJuryOnlyResultLights(4, BreakType.CHALLENGE);
	}

	@Test
	public void fiveMemberDeliberationResultsShowOnlyTheJuryVotes() {
		assertJuryOnlyResultLights(5, BreakType.JURY);
	}

	@Test
	public void fiveMemberChallengeResultsShowOnlyTheJuryVotes() {
		assertJuryOnlyResultLights(5, BreakType.CHALLENGE);
	}

	private void assertJuryOnlyResultLights(int jurySize, BreakType type) {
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

	@Test
	public void boardsShowTheSevenVotesTogether() {
		PanelRenderer boards = new PanelRenderer();
		DecisionElementState boardState = new DecisionElementState(boards);
		boardState.setShowJuryDecisions(true);
		boardState.setFop(this.fop);
		this.fop.getUiEventBus().register(boardState);

		reviewAfterLift(W, W, W);
		callForVotes();
		assertTrue("cells cleared when the vote is called", boards.await(
		        p -> p.referees().equals(List.of("empty", "empty", "empty"))
		                && p.jury().equals(List.of("empty", "empty", "empty", "empty"))));
		reviewVotes(R, R, R);
		juryVotes(R, R, R);
		assertTrue("who has voted, values hidden", boards.await(
		        p -> p.referees().equals(List.of("voted", "voted", "voted"))
		                && p.jury().equals(List.of("voted", "voted", "voted", "empty"))));
		assertFalse(boards.panels.stream().anyMatch(p -> p.referees().contains("red")));

		juryVote(3, W);
		assertTrue("the result is known", this.recorder.await(this.recorder.updates,
		        u -> Boolean.FALSE.equals(u.getMajority())));
		assertTrue("the boards reveal the seven votes as soon as the last one is in, before the rule",
		        boards.await(p -> p.referees().equals(List.of("red", "red", "red"))
		                && p.jury().equals(List.of("red", "red", "red", "white"))));

		int shown = boards.panels.size();
		post(new FOPEvent.JuryDecision(this.fop.getAthleteUnderReview(), new Object(), R, true, 17));
		awaitVerdict();
		settledEvents();
		assertTrue("the votes stay revealed under the decision", boards.panels.subList(shown, boards.panels.size())
		        .stream().allMatch(p -> p.referees().equals(List.of("red", "red", "red"))));
	}

	@Test
	public void boardsClearTheVotesWhenTheChairEntersTheDecision() {
		PanelRenderer boards = new PanelRenderer();
		DecisionElementState boardState = new DecisionElementState(boards);
		boardState.setShowJuryDecisions(true);
		boardState.setFop(this.fop);
		this.fop.getUiEventBus().register(boardState);

		reviewAfterLift(W, W, W);
		callForVotes();
		reviewVotes(R, R, R);
		juryVotes(W, W);
		assertTrue("who has voted", boards.await(
		        p -> p.referees().equals(List.of("voted", "voted", "voted"))
		                && p.jury().equals(List.of("voted", "voted", "empty", "empty"))));
		int shownBefore = boards.panels.size();
		int resetsBefore = boards.resets.get();

		// the Chair uses the No Lift button without waiting for the end of the vote
		post(new FOPEvent.JuryDecision(this.fop.getAthleteUnderReview(), new Object(), R, true, 2, true));
		UIEvent.JuryNotification verdict = awaitVerdict();
		assertTrue(verdict.isChairEntered());
		assertTrue("the board is cleared", boards.resets.get() > resetsBefore);
		assertFalse("no vote is revealed",
		        boards.panels.subList(shownBefore, boards.panels.size()).stream()
		                .anyMatch(p -> p.referees().contains("red") || p.referees().contains("white")));
	}

	@Test
	public void boardsShowTheVotesThatLedToTheReview() {
		PanelRenderer boards = new PanelRenderer();
		DecisionElementState boardState = new DecisionElementState(boards);
		boardState.setShowJuryDecisions(true);
		boardState.setFop(this.fop);
		this.fop.getUiEventBus().register(boardState);

		reviewAfterLift(W, R, W);
		assertTrue("the lift votes are shown during the review", boards.await(
		        p -> p.referees().equals(List.of("white", "red", "white"))
		                && p.jury().equals(List.of("red", "red", "red", "red"))));
		assertNotNull(this.fop.getPanelReviewInitialVotes());

		callForVotes();
		assertNull("the lift votes are no longer shown once the vote is called",
		        this.fop.getPanelReviewInitialVotes());
		assertTrue("cells cleared when the vote is called", boards.await(
		        p -> p.referees().equals(List.of("empty", "empty", "empty"))
		                && p.jury().equals(List.of("empty", "empty", "empty", "empty"))));
	}

	@Test
	public void challengeShowsTheVotesOfTheLift() {
		PanelRenderer boards = new PanelRenderer();
		DecisionElementState boardState = new DecisionElementState(boards);
		boardState.setShowJuryDecisions(true);
		boardState.setFop(this.fop);
		this.fop.getUiEventBus().register(boardState);

		lift(R, R, W);
		juryVotes(R, R, R, W);
		post(new FOPEvent.BreakStarted(BreakType.CHALLENGE, CountdownType.INDEFINITE, 0, null, true, new Object()));
		assertTrue("the lift votes are shown during the challenge", boards.await(
		        p -> p.referees().equals(List.of("red", "red", "white"))
		                && p.jury().equals(List.of("red", "red", "red", "white"))));

		post(new FOPEvent.StartLifting(new Object()));
		assertNull("nothing is shown after the break", this.fop.getPanelReviewInitialVotes());
	}

	// ---------------------------------------------------------------- referee input outside the review vote

	@Test
	public void refereeInputDuringAnOrdinaryBreakIsRefusedSilently() throws InterruptedException {
		post(new FOPEvent.BreakStarted(BreakType.TECHNICAL, CountdownType.INDEFINITE, 0, null, true, new Object()));
		assertEquals(FOPState.BREAK, this.fop.getState());
		post(new FOPEvent.DecisionUpdate(new Object(), 0, W));
		post(new FOPEvent.DownSignal(new Object()));
		assertNull(this.fop.getRefereeDecision()[0]);
		Thread.sleep(300);
		assertFalse(this.recorder.errors.stream().anyMatch(n -> "DecisionUpdate".equals(n.getFopEventString())
		        || "DownSignal".equals(n.getFopEventString())));
	}

	@Test
	public void refereeInputDuringAJuryBreakBeforeTheVoteIsSignaled() {
		reviewAfterLift(W, W, W);
		assertFalse(this.fop.isPanelVoteOpen());
		post(new FOPEvent.DecisionUpdate(new Object(), 0, R));
		assertTrue(this.recorder.await(this.recorder.errors, n -> "DecisionUpdate".equals(n.getFopEventString())));
	}

	// ---------------------------------------------------------------- traditional 3 or 5 member jury

	@Test
	public void threeOrFiveMemberJuryVotesDoNotDecide() {
		juryDeliberation(3, W, W, W);
		juryVotes(R, R, R);
		assertResultWaitsForTheChair();
		assertTrue("the No Lift waits for the Chair's rule", this.recorder.await(this.recorder.ruleRequests,
		        r -> r.isForVote() && !r.isCancelled()));
	}

	@Test
	public void fiveMemberJuryVotesDoNotDecide() {
		Competition.getCurrent().setVideoPlaybackTechnology(false);
		juryDeliberation(5, W, W, R);
		juryVotes(R, R, R, R, R);
		assertNoDecision();
	}

	@Test
	public void chairNoLiftAsksForTheRuleThenApplies() {
		juryDeliberation(3, W, W, W);
		// the jury vote is optional: No Lift on Jury Control or on the jury box, the same request
		post(new FOPEvent.JuryRuleRequest(new Object(), false));
		assertTrue("the Jury Control pages are asked for the rule", this.recorder.await(this.recorder.ruleRequests,
		        r -> !r.isCancelled() && !r.isForVote()));
		assertTrue(this.fop.isJuryRuleRequested());
		assertNoDecision();

		post(new FOPEvent.JuryDecision(this.fop.getAthleteUnderReview(), new Object(), R, true, 1, true));
		UIEvent.JuryNotification verdict = awaitVerdict();
		assertEquals(JuryDeliberationEventType.BAD_LIFT, verdict.getDeliberationEventType());
		assertEquals(Integer.valueOf(1), verdict.getReasonCode());
		assertTrue("no vote: Jury Chair Entered Decision, without VPT too", verdict.isChairEntered());
		assertFalse(verdict.isAgainstVote());
		assertFalse(verdict.isWaitForAnnouncer());
		assertFalse(this.fop.isJuryRuleRequested());
		assertEquals(FOPState.CURRENT_ATHLETE_DISPLAYED, this.fop.getState());
		assertGoodLift(false);
	}

	@Test
	public void cancelledRuleRequestIsWithdrawnEverywhere() {
		juryDeliberation(3, W, W, W);
		post(new FOPEvent.JuryRuleRequest(new Object(), false));
		post(new FOPEvent.JuryRuleRequest(new Object(), true));
		assertTrue(this.recorder.await(this.recorder.ruleRequests, UIEvent.JuryRuleRequired::isCancelled));
		assertFalse(this.fop.isJuryRuleRequested());
		assertEquals(FOPState.BREAK, this.fop.getState());
	}

	@Test
	public void speakerEnteredDecisionIsFlagged() {
		juryDeliberation(3, W, W, W);
		// relayed by the Technical Controller and entered in the Speaker's dialog
		post(new FOPEvent.JuryDecision(this.fop.getAthleteUnderReview(), new Object(), R, false));
		UIEvent.JuryNotification verdict = awaitVerdict();
		assertTrue(verdict.isSpeakerEntered());
		assertFalse(verdict.isChairEntered());
		assertGoodLift(false);
	}

	@Test
	public void threeMemberJuryWithVideoVotesAsWithout() {
		// VPT in use: a 3-member jury has no automatic trigger, the Chair starts the review as without VPT
		assertTrue(Competition.getCurrent().isVideoPlaybackTechnology());
		juryDeliberation(3, W, W, W);
		assertNull("the votes on the lift are not kept", this.fop.getPanelReviewInitialVotes());
		assertTrue("the jury vote is open at once", this.fop.isPanelVoteOpen());
		assertNull("the jury votes are cleared", this.fop.getJuryMemberDecision()[0]);
		assertEquals("the referees' decision stays", Boolean.TRUE, this.fop.getRefereeDecision()[0]);
		assertFalse("Summon All is not a vote", this.fop.isSummonAllVote());
		post(new FOPEvent.SummonReferee(new Object(), 0));
		assertTrue("Summon All summons the referees", this.recorder.await(this.recorder.summons, r -> r.ref == 0));
		reviewVotes(R);
		assertNull("the referees do not vote again", this.fop.getReviewRefereeDecision()[0]);
		juryVotes(R, R, R);
		assertTrue(this.recorder.await(this.recorder.updates,
		        u -> u.isComplete() && u.getVotes() != null && u.getVotes().length == 6));
		assertTrue("unanimous: the No Lift waits for the rule", this.recorder.await(this.recorder.ruleRequests,
		        r -> r.isForVote() && !r.isCancelled()));
		post(new FOPEvent.JuryDecision(this.fop.getAthleteUnderReview(), new Object(), R, true, 4, true));
		UIEvent.JuryNotification verdict = awaitVerdict();
		assertEquals(Integer.valueOf(4), verdict.getReasonCode());
		assertFalse("the result of the vote", verdict.isChairEntered());
		assertGoodLift(false);
	}

	@Test
	public void summonCueEndsOnceTheJuryHasDecided() {
		Competition.getCurrent().setVideoPlaybackTechnology(false);
		this.fop.setJurySize(3);
		lift(W, W, R);
		juryVotes(R, R, R);
		assertTrue("unanimous jury against the referees: Jury Control prompts the Chair",
		        this.fop.isJuryVoteAgainstReferees());
		post(new FOPEvent.BreakStarted(BreakType.JURY, CountdownType.INDEFINITE, 0, null, true, new Object()));
		juryVotes(R, R, R);
		// the Speaker enters the decision relayed by the Technical Controller
		post(new FOPEvent.JuryDecision(this.fop.getAthleteUnderReview(), new Object(), R, false));
		awaitVerdict();
		assertFalse("the jury has decided: no more prompt", this.fop.isJuryVoteAgainstReferees());
	}

	@Test
	public void threeMemberJurySplitVoteLeavesTheRefereesDecision() {
		juryDeliberation(3, W, W, W);
		juryVotes(R, R, W);
		assertResultWaitsForTheChair();
		assertEquals("not unanimous: the referees' decision", Boolean.TRUE, this.fop.getPanelVoteMajority());
		assertTrue("the referees' Good Lift stands as called", this.fop.isRefereeDecisionStanding());
		confirmGoodLift();
		UIEvent.JuryNotification verdict = awaitVerdict();
		assertEquals(JuryDeliberationEventType.GOOD_LIFT, verdict.getDeliberationEventType());
		assertEquals("the Good Lift is given with the reason", Integer.valueOf(JuryRejectionReasons.STANDS_AS_CALLED),
		        verdict.getReasonCode());
	}

	@Test
	public void challengeNotReachingTheJuryRuleLeavesTheNoLiftStandingWithoutRule() {
		Competition.getCurrent().setVideoPlaybackTechnology(false);
		this.fop.setJurySize(3);
		lift(R, R, W);
		post(new FOPEvent.BreakStarted(BreakType.CHALLENGE, CountdownType.INDEFINITE, 0, null, true, new Object()));
		juryVotes(W, W, R);
		assertResultWaitsForTheChair();
		assertEquals("not unanimous: the referees' No Lift", Boolean.FALSE, this.fop.getPanelVoteMajority());
		assertTrue("the referees' No Lift stands as called", this.fop.isRefereeDecisionStanding());
		assertFalse("no technical rule is asked for", this.fop.isJuryRuleRequested());
		assertTrue("no rule dialog is opened", this.recorder.ruleRequests.isEmpty());

		post(new FOPEvent.JuryDecision(this.fop.getAthleteUnderReview(), new Object(), R, true,
		        JuryRejectionReasons.STANDS_AS_CALLED, true));
		UIEvent.JuryNotification verdict = awaitVerdict();
		assertEquals(JuryDeliberationEventType.BAD_LIFT, verdict.getDeliberationEventType());
		assertEquals(Integer.valueOf(JuryRejectionReasons.STANDS_AS_CALLED), verdict.getReasonCode());
		assertFalse("the vote's decision, not the Chair's", verdict.isChairEntered() || verdict.isAgainstVote());
		assertGoodLift(false);
	}

	@Test
	public void juryBoxNoLiftAfterAVoteNotReachingTheRuleGetsTheStandingReason() {
		Competition.getCurrent().setVideoPlaybackTechnology(false);
		this.fop.setJurySize(4);
		lift(R, R, W);
		post(new FOPEvent.BreakStarted(BreakType.CHALLENGE, CountdownType.INDEFINITE, 0, null, true, new Object()));
		juryVotes(W, W, W, R);
		assertResultWaitsForTheChair();
		assertTrue(this.fop.isRefereeDecisionStanding());
		// the jury box gives no reason
		post(new FOPEvent.JuryDecision(this.fop.getAthleteUnderReview(), new Object(), R, true, null, true));
		UIEvent.JuryNotification verdict = awaitVerdict();
		assertEquals(Integer.valueOf(JuryRejectionReasons.STANDS_AS_CALLED), verdict.getReasonCode());
		assertFalse(verdict.isChairEntered() || verdict.isAgainstVote());
	}

	@Test
	public void unanimousConfirmationOfTheNoLiftStillAsksForTheRule() {
		Competition.getCurrent().setVideoPlaybackTechnology(false);
		this.fop.setJurySize(3);
		lift(R, R, W);
		post(new FOPEvent.BreakStarted(BreakType.CHALLENGE, CountdownType.INDEFINITE, 0, null, true, new Object()));
		juryVotes(R, R, R);
		assertResultWaitsForTheChair();
		assertFalse("the jury reached its rule", this.fop.isRefereeDecisionStanding());
		assertTrue("the rule is asked for", this.recorder.await(this.recorder.ruleRequests, r -> !r.isCancelled()));
	}

	@Test
	public void cancellingAStandingResultOpensNoRuleDialog() {
		Competition.getCurrent().setVideoPlaybackTechnology(false);
		this.fop.setJurySize(3);
		lift(R, R, W);
		post(new FOPEvent.BreakStarted(BreakType.CHALLENGE, CountdownType.INDEFINITE, 0, null, true, new Object()));
		juryVotes(W, W, R);
		assertResultWaitsForTheChair();
		post(new FOPEvent.PanelVoteCancelled(new Object()));
		assertFalse(this.fop.isRefereeDecisionStanding());
		assertTrue("no rule request, not even a cancelled one", this.recorder.ruleRequests.isEmpty());
	}

	@Test
	public void fiveMemberJuryWithVideoReversesByMajority() {
		juryDeliberation(5, W, W, R);
		juryVotes(R, R, R, W, W);
		assertResultWaitsForTheChair();
		assertEquals(Boolean.FALSE, this.fop.getPanelVoteMajority());
		assertFalse("five votes always give a majority", this.fop.isRefereeDecisionStanding());
	}

	@Test
	public void fiveMemberJuryWithoutVideoNeedsUnanimity() {
		Competition.getCurrent().setVideoPlaybackTechnology(false);
		juryDeliberation(5, W, W, R);
		assertTrue("without VPT the jurors may vote at once", this.fop.isPanelVoteOpen());
		assertFalse(this.fop.isSummonAllVote());
		juryVotes(R, R, R, R, W);
		assertResultWaitsForTheChair();
		assertEquals("not unanimous: the referees' decision", Boolean.TRUE, this.fop.getPanelVoteMajority());
	}

	@Test
	public void threeMemberJuryWithoutVideoSummonAllSummons() {
		Competition.getCurrent().setVideoPlaybackTechnology(false);
		juryDeliberation(3, W, W, W);
		juryVotes(R);
		post(new FOPEvent.SummonReferee(new Object(), 0));
		assertTrue("the referees are summoned", this.recorder.await(this.recorder.summons, r -> r.ref == 0));
		assertEquals("the vote goes on", Boolean.FALSE, this.fop.getJuryMemberDecision()[0]);
	}

	@Test
	public void voteCallIsExplicitForThePanelAndForTheAutomaticStopOption() {
		assertTrue("seven-person panel", this.fop.isVoteCallExplicit());
		this.fop.setJurySize(3);
		assertFalse("3 jurors, automatic stop off", this.fop.isVoteCallExplicit());
		setSwitch(FeatureSwitch.AUTOMATIC_BREAK_NO_VPT, true);
		assertTrue("3 jurors, automatic stop on", this.fop.isVoteCallExplicit());
		this.fop.setJurySize(0);
		assertFalse("no jury", this.fop.isVoteCallExplicit());
	}

	@Test
	public void deliberationWaitsForTheCallForVotesWhenTheAutomaticStopIsOn() {
		setSwitch(FeatureSwitch.AUTOMATIC_BREAK_NO_VPT, true);
		this.fop.setJurySize(3);
		lift(W, W, W);
		juryVotes(W, W, W);
		assertEquals("the jury agrees: no automatic stop", FOPState.CURRENT_ATHLETE_DISPLAYED, this.fop.getState());
		post(new FOPEvent.BreakStarted(BreakType.JURY, CountdownType.INDEFINITE, 0, null, true, new Object()));
		assertEquals(FOPState.BREAK, this.fop.getState());
		assertFalse("the vote is not open", this.fop.isPanelVoteOpen());
		assertTrue("the Chair can call for votes", this.fop.isPanelVoteCallable());
		assertEquals("the first votes are kept", List.of(W, W, W, W, W, W),
		        Arrays.asList(this.fop.getPanelReviewInitialVotes()));
		assertEquals("the jury votes are not reset", Boolean.TRUE, this.fop.getJuryMemberDecision()[0]);

		callForVotes();
		assertTrue("the vote is open", this.fop.isPanelVoteOpen());
		assertNull("the first votes are no longer kept", this.fop.getPanelReviewInitialVotes());
		assertNull("the jury votes are cleared", this.fop.getJuryMemberDecision()[0]);
	}

	@Test
	public void challengeWaitsForTheCallForVotesWhenTheAutomaticStopIsOn() {
		setSwitch(FeatureSwitch.AUTOMATIC_BREAK_NO_VPT, true);
		this.fop.setJurySize(3);
		lift(R, R, W);
		juryVotes(R, R, R);
		assertEquals("the jury agrees: no automatic stop", FOPState.CURRENT_ATHLETE_DISPLAYED, this.fop.getState());
		assertTrue(this.fop.isChallengeAllowed());
		post(new FOPEvent.BreakStarted(BreakType.CHALLENGE, CountdownType.INDEFINITE, 0, null, true, new Object()));
		assertEquals(BreakType.CHALLENGE, this.fop.getBreakType());
		assertFalse("the vote is not open", this.fop.isPanelVoteOpen());
		assertEquals("the first votes are kept", List.of(R, R, W, R, R, R),
		        Arrays.asList(this.fop.getPanelReviewInitialVotes()));
		assertEquals("the jury votes are not reset", Boolean.FALSE, this.fop.getJuryMemberDecision()[0]);

		callForVotes();
		assertTrue("the vote is open", this.fop.isPanelVoteOpen());
		assertNull("the jury votes are cleared", this.fop.getJuryMemberDecision()[0]);
	}

	@Test
	public void cancelVoteResultWaitsForTheCallForVotesWhenTheAutomaticStopIsOn() {
		setSwitch(FeatureSwitch.AUTOMATIC_BREAK_NO_VPT, true);
		juryDeliberation(3, W, W, W);
		callForVotes();
		juryVotes(W, W, W);
		post(new FOPEvent.PanelVoteCancelled(new Object()));
		assertFalse("the Chair has to call again", this.fop.isPanelVoteOpen());
		assertTrue(this.fop.isPanelVoteCallable());
		callForVotes();
		assertTrue(this.fop.isPanelVoteOpen());
	}

	@Test
	public void deliberationOpensTheVoteAtOnceWhenTheAutomaticStopIsOff() {
		setSwitch(FeatureSwitch.AUTOMATIC_BREAK_NO_VPT, false);
		juryDeliberation(3, W, W, W);
		assertTrue("the vote is open at once", this.fop.isPanelVoteOpen());
		assertNull("the votes on the lift are not kept", this.fop.getPanelReviewInitialVotes());
	}

	@Test
	public void publicBoardsWithHiddenJuryVotesShowNothingOfTheReviewVote() {
		PanelRenderer boards = new PanelRenderer();
		DecisionElementState boardState = new DecisionElementState(boards);
		boardState.setFop(this.fop);
		this.fop.getUiEventBus().register(boardState);
		reviewAfterLift(W, W, W);
		callForVotes();
		assertTrue("the board is cleared when the vote is called", awaitCondition(() -> boards.resets.get() > 0));
		reviewVotes(R, R, R);
		juryVotes(R, R, R, R);
		post(new FOPEvent.JuryDecision(this.fop.getAthleteUnderReview(), new Object(), R, true, 2));
		awaitVerdict();
		settledEvents();
		assertTrue("no jury circles, no review vote", boards.panels.stream()
		        .noneMatch(p -> !p.jury().isEmpty() || p.referees().contains("voted")
		                || p.referees().contains("red")));
	}

	@Test
	public void withoutVideoPlaybackAUnanimousJuryStopsAndRevotes() {
		Competition.getCurrent().setVideoPlaybackTechnology(false);
		setSwitch(FeatureSwitch.AUTOMATIC_BREAK_NO_VPT, true);
		lift(W, W, W);
		juryVotes(R, R, R, R);
		assertEquals(FOPState.BREAK, this.fop.getState());
		assertEquals(BreakType.JURY, this.fop.getBreakType());
		assertTrue("automatic jury deliberation", this.fop.isJuryReview());
		assertFalse("not an Adjudication Panel Review", this.fop.isPanelReview());
		assertFalse("summoning the referees is the Chair's decision (7.5.8)",
		        this.recorder.summons.stream().anyMatch(s -> s.ref == 0));
		assertEquals("the jury votes are kept until the vote is called", Boolean.FALSE,
		        this.fop.getJuryMemberDecision()[0]);

		callForVotes();
		assertTrue(this.fop.isPanelVoteOpen());
		assertNull("jury votes cleared", this.fop.getJuryMemberDecision()[0]);
		reviewVotes(R);
		assertNull("the referees do not vote again", this.fop.getReviewRefereeDecision()[0]);
		juryVotes(R, R, R, R);
		assertEquals("a No Lift waits for the technical rule", FOPState.BREAK, this.fop.getState());

		post(new FOPEvent.JuryDecision(this.fop.getAthleteUnderReview(), new Object(), R, true, 4));
		UIEvent.JuryNotification verdict = awaitVerdict();
		assertEquals(JuryDeliberationEventType.BAD_LIFT, verdict.getDeliberationEventType());
		assertEquals(Integer.valueOf(4), verdict.getReasonCode());
		assertFalse("the result of the vote", verdict.isChairEntered());
		assertFalse("the Speaker is only informed", verdict.isWaitForAnnouncer());
		assertEquals(FOPState.CURRENT_ATHLETE_DISPLAYED, this.fop.getState());
		assertGoodLift(false);
	}

	@Test
	public void withoutVideoPlaybackAUnanimousJuryDoesNotStopByDefault() {
		Competition.getCurrent().setVideoPlaybackTechnology(false);
		lift(W, W, W);
		juryVotes(R, R, R, R);
		assertEquals("TCRR 7.5.8: the jury deliberates by hand", FOPState.CURRENT_ATHLETE_DISPLAYED,
		        this.fop.getState());
		assertFalse(this.fop.isJuryReview());
		assertFalse("the jury votes are no longer awaited", this.fop.isJuryVotesAwaited());

		// the Chair starts the deliberation and calls the vote by hand
		post(new FOPEvent.BreakStarted(BreakType.JURY, CountdownType.INDEFINITE, 0, null, true, new Object()));
		assertTrue(this.fop.isPanelVoteCallable());
		callForVotes();
		juryVotes(R, R, R, R);
		assertEquals("a No Lift waits for the technical rule", FOPState.BREAK, this.fop.getState());
	}

	@Test
	public void withoutVideoPlaybackASplitSecondVoteLeavesTheRefereesDecision() {
		Competition.getCurrent().setVideoPlaybackTechnology(false);
		setSwitch(FeatureSwitch.AUTOMATIC_BREAK_NO_VPT, true);
		lift(W, W, W);
		juryVotes(R, R, R, R);
		callForVotes();
		juryVotes(R, R, R, W);
		assertResultWaitsForTheChair();
		confirmGoodLift();
		UIEvent.JuryNotification verdict = awaitVerdict();
		assertEquals("decision stands", JuryDeliberationEventType.GOOD_LIFT, verdict.getDeliberationEventType());
		assertFalse(verdict.isChairEntered());
		assertEquals(FOPState.CURRENT_ATHLETE_DISPLAYED, this.fop.getState());
		assertGoodLift(true);
	}

	@Test
	public void withoutVideoPlaybackAUnanimousSecondVoteReversesToGoodLift() {
		Competition.getCurrent().setVideoPlaybackTechnology(false);
		setSwitch(FeatureSwitch.AUTOMATIC_BREAK_NO_VPT, true);
		lift(R, R, R);
		juryVotes(W, W, W, W);
		assertTrue(this.fop.isJuryReview());
		callForVotes();
		juryVotes(W, W, W, W);
		confirmGoodLift();
		UIEvent.JuryNotification verdict = awaitVerdict();
		assertEquals(JuryDeliberationEventType.GOOD_LIFT, verdict.getDeliberationEventType());
		assertFalse(verdict.isWaitForAnnouncer());
		assertEquals(FOPState.CURRENT_ATHLETE_DISPLAYED, this.fop.getState());
		assertGoodLift(true);
	}

	@Test
	public void fourMemberChairDecisionWithoutVideoIsAppliedWithoutTheSpeaker() {
		fourMemberDeliberationWithoutVideo(W, W, W);
		assertTrue("the jurors may vote at once", this.fop.isPanelVoteOpen());
		juryVotes(R, R);
		post(new FOPEvent.JuryDecision(this.fop.getAthleteUnderReview(), new Object(), R, true, 2, true));
		UIEvent.JuryNotification verdict = awaitVerdict();
		assertTrue("an incomplete vote: Jury Chair Entered Decision, without VPT too", verdict.isChairEntered());
		assertFalse(verdict.isAgainstVote());
		assertFalse("the Speaker is only informed", verdict.isWaitForAnnouncer());
		assertEquals(FOPState.CURRENT_ATHLETE_DISPLAYED, this.fop.getState());
		assertGoodLift(false);
	}

	@Test
	public void withoutVideoAUnanimousRedVoteAsksTheChairForTheRule() {
		fourMemberDeliberationWithoutVideo(W, W, W);
		juryVotes(R, R, R, R);
		assertTrue("Jury Control asks for the rule", this.recorder.await(this.recorder.ruleRequests,
		        r -> r.isForVote() && !r.isCancelled()));
		assertNoDecision();
		post(new FOPEvent.JuryDecision(this.fop.getAthleteUnderReview(), new Object(), R, true, 3, true));
		UIEvent.JuryNotification verdict = awaitVerdict();
		assertEquals(Integer.valueOf(3), verdict.getReasonCode());
		assertFalse("the result of the vote", verdict.isChairEntered());
		assertFalse("the result of the vote", verdict.isAgainstVote());
		assertGoodLift(false);
	}

	@Test
	public void withoutVideoNoLiftAgainstASplitVoteIsFlagged() {
		fourMemberDeliberationWithoutVideo(W, W, W);
		// not unanimous: the referees' Good Lift stands
		juryVotes(R, R, R, W);
		assertEquals(Boolean.TRUE, this.fop.getPanelVoteMajority());
		post(new FOPEvent.JuryDecision(this.fop.getAthleteUnderReview(), new Object(), R, true, 2, true));
		UIEvent.JuryNotification verdict = awaitVerdict();
		assertTrue("Jury Chair Decision Against the Vote", verdict.isAgainstVote());
		assertFalse(verdict.isChairEntered());
		assertGoodLift(false);
	}

	@Test
	public void juryBoxNoLiftAfterARedVoteIsTheVotesDecision() {
		fourMemberDeliberationWithoutVideo(W, W, W);
		juryVotes(R, R, R, R);
		assertTrue("Jury Control asks for the rule", this.recorder.await(this.recorder.ruleRequests,
		        r -> r.isForVote() && !r.isCancelled()));
		// the Chair presses No Lift on the jury box instead of giving the rule on Jury Control
		post(new FOPEvent.JuryDecision(this.fop.getAthleteUnderReview(), new Object(), R, true, null, true));
		UIEvent.JuryNotification verdict = awaitVerdict();
		assertNull("no rule", verdict.getReasonCode());
		assertFalse("the result of the vote", verdict.isChairEntered());
		assertFalse("the result of the vote", verdict.isAgainstVote());
		assertFalse(this.fop.isJuryRuleRequested());
		assertGoodLift(false);
	}

	@Test
	public void withoutVideoChairNoLiftAsksForTheRule() {
		fourMemberDeliberationWithoutVideo(W, W, W);
		// No Lift on Jury Control
		post(new FOPEvent.JuryRuleRequest(new Object(), false));
		assertTrue("Jury Control asks for the rule", this.recorder.await(this.recorder.ruleRequests,
		        r -> !r.isForVote() && !r.isCancelled()));
		assertTrue(this.fop.isJuryRuleRequested());
		assertNoDecision();
		post(new FOPEvent.JuryDecision(this.fop.getAthleteUnderReview(), new Object(), R, true, 2, true));
		UIEvent.JuryNotification verdict = awaitVerdict();
		assertEquals(Integer.valueOf(2), verdict.getReasonCode());
		assertFalse(this.fop.isJuryRuleRequested());
		assertGoodLift(false);
	}

	@Test
	public void juryBoxNoLiftIsAppliedAtOnceWithoutRule() {
		fourMemberDeliberationWithoutVideo(W, W, W);
		// the event posted by MQTTMonitor for the jury box's No Lift: no confirmation, no rule
		post(new FOPEvent.JuryDecision(this.fop.getAthleteUnderReview(), new Object(), R, true, null, true));
		UIEvent.JuryNotification verdict = awaitVerdict();
		assertEquals(JuryDeliberationEventType.BAD_LIFT, verdict.getDeliberationEventType());
		assertNull("no rule", verdict.getReasonCode());
		assertFalse(verdict.isSpeakerEntered());
		assertTrue("no vote: Jury Chair Entered Decision", verdict.isChairEntered());
		assertFalse(verdict.isAgainstVote());
		assertTrue("no rule is asked", this.recorder.ruleRequests.isEmpty());
		assertGoodLift(false);
	}

	@Test
	public void threeMemberChairDecisionIsAppliedWithoutTheSpeaker() {
		juryDeliberation(3, W, W, W);
		post(new FOPEvent.JuryDecision(this.fop.getAthleteUnderReview(), new Object(), R, true, 1));
		UIEvent.JuryNotification verdict = awaitVerdict();
		assertFalse("the Speaker announces after the decision is shown", verdict.isWaitForAnnouncer());
		assertEquals(FOPState.CURRENT_ATHLETE_DISPLAYED, this.fop.getState());
	}

	/** four-member jury without VPT: a lift followed by a manual jury deliberation */
	private void fourMemberDeliberationWithoutVideo(boolean... refereeVotes) {
		Competition.getCurrent().setVideoPlaybackTechnology(false);
		assertEquals(4, this.fop.getJurySize());
		lift(refereeVotes);
		post(new FOPEvent.BreakStarted(BreakType.JURY, CountdownType.INDEFINITE, 0, null, true, new Object()));
		assertEquals(FOPState.BREAK, this.fop.getState());
	}

	/** seven-person procedure off, a lift followed by a manual jury deliberation */
	private void juryDeliberation(int jurySize, boolean... refereeVotes) {
		this.fop.setJurySize(jurySize);
		assertFalse(this.fop.isPanelProcedure());
		lift(refereeVotes);
		post(new FOPEvent.BreakStarted(BreakType.JURY, CountdownType.INDEFINITE, 0, null, true, new Object()));
		assertEquals(FOPState.BREAK, this.fop.getState());
	}

	private void assertNoDecision() {
		assertEquals("the jury votes alone do not decide", FOPState.BREAK, this.fop.getState());
		assertFalse("no decision", this.recorder.notifications.stream()
		        .anyMatch(n -> n.getDeliberationEventType() == JuryDeliberationEventType.BAD_LIFT
		                || n.getDeliberationEventType() == JuryDeliberationEventType.GOOD_LIFT));
	}

	/** the review vote is complete: its result is locked and waits for the Jury Chair */
	private void assertResultWaitsForTheChair() {
		assertTrue(this.recorder.await(this.recorder.updates, u -> u.isOpen() && u.isComplete()));
		assertNoDecision();
		assertTrue("the result stays open for the Chair", this.fop.isPanelVoteOpen());
	}

	/** the Jury Chair's Confirm Good Lift on the result screen (or Good Lift on the jury box) */
	private void confirmGoodLift() {
		post(new FOPEvent.JuryDecision(this.fop.getAthleteUnderReview(), new Object(), W, true, null, true));
	}

	// ---------------------------------------------------------------- review labels on the displays

	@Test
	public void automaticPanelReviewBecomesThePanelVoteOnceCalled() {
		reviewAfterLift(W, W, W);
		assertReviewLabel(ReviewLabels.PANEL_REVIEW);
		callForVotes();
		assertReviewLabel(ReviewLabels.PANEL_VOTE);
		reviewVotes(R, R, R);
		juryVotes(R, R, R, R);

		post(new FOPEvent.PanelVoteCancelled(new Object()));
		assertReviewLabel(ReviewLabels.PANEL_REVIEW);
		callForVotes();
		assertReviewLabel(ReviewLabels.PANEL_VOTE);

		post(new FOPEvent.StartLifting(new Object()));
		assertFalse("the next review starts with its own label", this.fop.isReviewVoteCalled());
	}

	@Test
	public void chairDeliberationOnThePanelIsAPanelReviewUntilTheVoteIsCalled() {
		lift(W, W, W);
		juryVotes(W, W, W, W);
		post(new FOPEvent.BreakStarted(BreakType.JURY, CountdownType.INDEFINITE, 0, null, true, new Object()));
		assertReviewLabel(ReviewLabels.PANEL_REVIEW);
		post(new FOPEvent.SummonReferee(new Object(), 0));
		assertTrue(awaitCondition(() -> this.fop.isPanelVoteOpen()));
		assertReviewLabel(ReviewLabels.PANEL_VOTE);
	}

	@Test
	public void challengeBecomesThePanelVoteOnceCalled() {
		lift(R, R, W);
		juryVotes(R, R, R, R);
		post(new FOPEvent.BreakStarted(BreakType.CHALLENGE, CountdownType.INDEFINITE, 0, null, true, new Object()));
		assertReviewLabel(ReviewLabels.CHALLENGE);
		callForVotes();
		assertReviewLabel(ReviewLabels.PANEL_VOTE);
	}

	@Test
	public void automaticJuryStopBecomesTheJuryVoteOnceCalled() {
		Competition.getCurrent().setVideoPlaybackTechnology(false);
		setSwitch(FeatureSwitch.AUTOMATIC_BREAK_NO_VPT, true);
		lift(W, W, W);
		juryVotes(R, R, R, R);
		assertTrue(this.fop.isJuryReview());
		assertReviewLabel(ReviewLabels.JURY_REVIEW);
		post(new FOPEvent.SummonReferee(new Object(), 0));
		assertTrue(awaitCondition(() -> this.fop.isPanelVoteOpen()));
		assertReviewLabel(ReviewLabels.JURY_VOTE);
	}

	@Test
	public void voteOpenedByTheDeliberationKeepsTheDeliberationLabel() {
		setSwitch(FeatureSwitch.AUTOMATIC_BREAK_NO_VPT, false);
		juryDeliberation(3, W, W, W);
		assertTrue("the vote is open at once", this.fop.isPanelVoteOpen());
		assertReviewLabel(ReviewLabels.JURY_DELIBERATION);
		callForVotes();
		assertReviewLabel(ReviewLabels.JURY_VOTE);
	}

	private void assertReviewLabel(String expectedKey) {
		assertEquals(expectedKey, ReviewLabels.key(this.fop.getBreakType(), this.fop));
	}

	// ---------------------------------------------------------------- full review, UI events in order

	/**
	 * One athlete, one lift judged good by the referees, four red jury votes, automatic Adjudication Panel Review,
	 * Call for Votes, seven votes, decision, automatic resume, next clock. Checks every UI event the displays, consoles
	 * and devices rely on, in order.
	 */
	@Test
	public void fullReviewEndingInNoLiftSendsTheExpectedUiEvents() {
		fullReview(new boolean[] { R, R, W }, new boolean[] { R, R, R, W }, false);
	}

	@Test
	public void fullReviewEndingInGoodLiftSendsTheExpectedUiEvents() {
		fullReview(new boolean[] { W, W, W }, new boolean[] { W, W, W, R }, true);
	}

	private void fullReview(boolean[] refereeReview, boolean[] juryReview, boolean good) {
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
	private static boolean awaitCondition(BooleanSupplier condition) {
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

	private record Step(String label, Predicate<UIEvent> matcher) {
	}

	private static <T extends UIEvent> Step step(String label, Class<T> type, Predicate<T> condition) {
		return new Step(label, e -> type.isInstance(e) && condition.test(type.cast(e)));
	}

	/** the steps occur in this order (other events may come in between) */
	private static void assertInOrder(List<UIEvent> events, String trace, Step... steps) {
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
	private List<UIEvent> settledEvents() {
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

	private static String trace(List<UIEvent> events) {
		StringBuilder sb = new StringBuilder();
		for (UIEvent e : events) {
			sb.append(e.getSequence()).append(' ').append(e.getClass().getSimpleName()).append(' ')
			        .append(describe(e)).append('\n');
		}
		return sb.toString();
	}

	private static boolean juryIs(UIEvent.JuryUpdate j, Boolean... expected) {
		Boolean[] votes = j.getJuryMemberDecision();
		if (votes == null || votes.length < expected.length || j.getJurySize() != 4) {
			return false;
		}
		return Arrays.equals(expected, Arrays.copyOf(votes, expected.length));
	}

	private static int votedCount(UIEvent.PanelVoteUpdate u) {
		int n = 0;
		for (boolean v : u.getVoted()) {
			n += v ? 1 : 0;
		}
		return n;
	}

	private static boolean refereeVoted(UIEvent.PanelVoteUpdate u, int referee, int count) {
		return hidden(u, count) && Integer.valueOf(referee).equals(u.getRefereeUpdated()) && u.getVoted()[referee];
	}

	/** who has voted is known, the values are not */
	private static boolean hidden(UIEvent.PanelVoteUpdate u, int count) {
		return u.isOpen() && !u.isComplete() && u.getVotes() == null && votedCount(u) == count;
	}

	private static List<String> cells(boolean[] votes) {
		List<String> cells = new ArrayList<>();
		for (boolean v : votes) {
			cells.add(v ? "white" : "red");
		}
		return cells;
	}

	private static String describe(UIEvent e) {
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

	// ---------------------------------------------------------------- scenario helpers

	/** the referees' initial decision on the current athlete's attempt */
	private void lift(boolean... refereeVotes) {
		post(new FOPEvent.TimeStarted(new Object()));
		assertEquals(FOPState.TIME_RUNNING, this.fop.getState());
		post(new FOPEvent.TimeStopped(new Object()));
		for (int i = 0; i < refereeVotes.length; i++) {
			post(new FOPEvent.DecisionUpdate(new Object(), i, refereeVotes[i]));
		}
		assertNotNull("the lift was recorded", this.fop.getAthleteUnderReview());
	}

	/** a lift followed by four red jury votes: automatic Adjudication Panel Review */
	private void reviewAfterLift(boolean... refereeVotes) {
		lift(refereeVotes);
		juryVotes(R, R, R, R);
		assertPanelReviewBreak();
	}

	private void juryVotes(boolean... votes) {
		for (int i = 0; i < votes.length; i++) {
			juryVote(i, votes[i]);
		}
	}

	private void juryVote(int juror, boolean vote) {
		post(new FOPEvent.JuryMemberDecisionUpdate(new Object(), juror, vote));
	}

	private void reviewVotes(boolean... votes) {
		for (int i = 0; i < votes.length; i++) {
			post(new FOPEvent.DecisionUpdate(new Object(), i, votes[i]));
		}
	}

	private void callForVotes() {
		post(new FOPEvent.PanelVoteCalled(new Object()));
	}

	private void post(FOPEvent e) {
		this.fop.fopEventPost(e);
	}

	private void assertPanelReviewBreak() {
		assertEquals(FOPState.BREAK, this.fop.getState());
		assertEquals(BreakType.JURY, this.fop.getBreakType());
		assertTrue(this.fop.isPanelReview());
	}

	private void assertGoodLift(boolean good) {
		Integer lift = this.fop.getAthleteUnderReview().getActualLift(1);
		assertNotNull(lift);
		assertEquals(good, lift > 0);
	}

	private UIEvent.JuryNotification awaitVerdict() {
		assertTrue("jury decision notification",
		        this.recorder.await(this.recorder.notifications,
		                n -> n.getDeliberationEventType() == JuryDeliberationEventType.GOOD_LIFT
		                        || n.getDeliberationEventType() == JuryDeliberationEventType.BAD_LIFT));
		return this.recorder.notifications.stream()
		        .filter(n -> n.getDeliberationEventType() == JuryDeliberationEventType.GOOD_LIFT
		                || n.getDeliberationEventType() == JuryDeliberationEventType.BAD_LIFT)
		        .findFirst().get();
	}

	private void startSessionWithOneAthlete() {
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

	private static void setSwitch(FeatureSwitch featureSwitch, boolean enabled) {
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

	private record PublishedMqttMessage(String topic, String payload) {
	}

	private static Map<String, Integer> platformInfoSizes(JsonNode config) {
		Map<String, Integer> sizes = new LinkedHashMap<>();
		for (JsonNode info : config.get("platformInfo")) {
			sizes.put(info.get("name").asString(), info.get("jurySize").asInt());
		}
		return sizes;
	}

	private static final class RecordingMqttMonitor extends MQTTMonitor {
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
