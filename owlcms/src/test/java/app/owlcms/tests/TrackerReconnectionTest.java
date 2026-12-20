/*******************************************************************************
 * Copyright © 2009-present Jean-François Lamy
 *
 * Licensed under the Non-Profit Open Software License version 3.0  ("NPOSL-3.0")
 * License text at https://opensource.org/licenses/NPOSL-3.0
 *******************************************************************************/
package app.owlcms.tests;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import java.net.InetSocketAddress;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;

import org.java_websocket.WebSocket;
import org.java_websocket.handshake.ClientHandshake;
import org.java_websocket.server.WebSocketServer;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.experimental.categories.Category;

import app.owlcms.data.config.Config;
import app.owlcms.data.group.GroupRepository;
import app.owlcms.data.jpa.DemoData;
import app.owlcms.data.jpa.JPAService;
import app.owlcms.data.platform.Platform;
import app.owlcms.fieldofplay.FOPEvent;
import app.owlcms.fieldofplay.FOPState;
import app.owlcms.fieldofplay.FieldOfPlay;
import app.owlcms.init.OwlcmsFactory;
import app.owlcms.monitors.ForwarderSetup;
import app.owlcms.monitors.websocket.WebSocketEventSender;
import app.owlcms.uievents.BreakType;
import app.owlcms.utils.StartupUtils;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

/**
 * A tracker that restarts during a session has lost everything: the reconnection must give it the current state of all
 * the platforms, without waiting for something to happen on each. Production timers and forwarding, no Vaadin objects.
 */
@Category(SlowCategory.class)
public class TrackerReconnectionTest {
	private static final ObjectMapper MAPPER = new ObjectMapper();
	private static final int BREAK_MILLIS = 600_000;
	private static final int CLOCK_TOLERANCE_MILLIS = 300;

	/** A message received by the tracker; payload is null for the binary messages. */
	private record Received(int connection, long at, String type, JsonNode payload) {
		String text(String field) {
			return this.payload == null ? "" : this.payload.path(field).asString("");
		}

		boolean isUpdateOf(String platform) {
			return "update".equals(this.type) && platform.equals(text("fop"));
		}

		boolean isTimerOf(String platform) {
			return "timer".equals(this.type) && platform.equals(text("fopName"));
		}
	}

	private final List<Received> messages = new CopyOnWriteArrayList<>();
	private final AtomicInteger connections = new AtomicInteger();
	private final AtomicReference<WebSocket> current = new AtomicReference<>();
	private final AtomicReference<Exception> receiverError = new AtomicReference<>();
	private WebSocketServer tracker;
	private Integer previousServerPort;

	@Before
	public void startTrackerAndPlatforms() throws Exception {
		this.previousServerPort = StartupUtils.getServerPort();
		CountDownLatch listening = new CountDownLatch(1);
		this.tracker = new WebSocketServer(new InetSocketAddress("127.0.0.1", 0)) {
			@Override
			public void onStart() {
				listening.countDown();
			}

			@Override
			public void onOpen(WebSocket connection, ClientHandshake handshake) {
				connection.setAttachment(connections.incrementAndGet());
				current.set(connection);
			}

			@Override
			public void onClose(WebSocket connection, int code, String reason, boolean remote) {
			}

			@Override
			public void onError(WebSocket connection, Exception error) {
				receiverError.compareAndSet(null, error);
			}

			@Override
			public void onMessage(WebSocket connection, String text) {
				JsonNode message = MAPPER.readTree(text);
				if (message.path("payload") instanceof ObjectNode payload) {
					payload.remove("updateKey");
				}
				record(connection, message.path("type").asString(), message.path("payload"));
			}

			@Override
			public void onMessage(WebSocket connection, ByteBuffer frame) {
				readString(frame); // protocol version
				record(connection, readString(frame), null);
			}

			private void record(WebSocket connection, String type, JsonNode payload) {
				messages.add(new Received(connection.<Integer>getAttachment(), System.currentTimeMillis(), type, payload));
			}

			private String readString(ByteBuffer frame) {
				byte[] bytes = new byte[frame.getInt()];
				frame.get(bytes);
				return new String(bytes, StandardCharsets.UTF_8);
			}
		};
		this.tracker.start();
		assertTrue("tracker listens", listening.await(5, TimeUnit.SECONDS));

		TestStartup.init();
		JPAService.init(true, true);
		Config.initConfig();
		DemoData.insertInitialData(2, null);
		// the demo data has a single platform
		JPAService.runInTransaction(em -> {
			Platform platformB = new Platform("B");
			em.persist(platformB);
			GroupRepository.doFindByName("M2", em).setPlatform(platformB);
			return null;
		});
		StartupUtils.setServerPort(8080); // sent to the tracker, nothing listens on it
		System.setProperty("videodata", "ws://127.0.0.1:" + this.tracker.getPort() + "/ws");
		System.setProperty("videoDataKey", "reconnection-test");
		System.setProperty("enableEmbeddedMqtt", "false");
		// same order as the server startup
		OwlcmsFactory.initFOPByName();
		ForwarderSetup.registerStartupDataCallbacks();
	}

	@After
	public void stopTrackerAndPlatforms() throws Exception {
		for (String platform : List.of("A", "B")) {
			FieldOfPlay fop = OwlcmsFactory.getFOPByName(platform);
			if (fop != null) {
				fop.getAthleteTimer().stop();
				fop.getBreakTimer().stop();
			}
		}
		OwlcmsFactory.resetFOPByName();
		WebSocketEventSender.closeAll();
		this.tracker.stop(2000);
		System.clearProperty("videodata");
		System.clearProperty("videoDataKey");
		System.clearProperty("enableEmbeddedMqtt");
		StartupUtils.setServerPort(this.previousServerPort);
		JPAService.close();
		saveMessages();
	}

	@Test
	public void reconnectedTrackerReceivesTheStateOfEveryPlatform() throws Exception {
		FieldOfPlay lifting = OwlcmsFactory.getFOPByName("A");
		FieldOfPlay inBreak = OwlcmsFactory.getFOPByName("B");
		await("first connection", () -> has(1, m -> "translations_zip".equals(m.type())));

		lifting.fopEventPost(new FOPEvent.SwitchGroup(GroupRepository.findByName("M1"), this));
		lifting.fopEventPost(new FOPEvent.StartLifting(this));
		assertEquals(FOPState.CURRENT_ATHLETE_DISPLAYED, lifting.getState());
		inBreak.fopEventPost(new FOPEvent.SwitchGroup(GroupRepository.findByName("M2"), this));
		inBreak.startCountdown(BreakType.BEFORE_INTRODUCTION, BREAK_MILLIS, this);
		long breakDeadline = System.currentTimeMillis() + BREAK_MILLIS;
		await("live updates", () -> has(1, m -> m.isUpdateOf("A") && "StartLifting".equals(m.text("uiEvent")))
		        && has(1, m -> m.isUpdateOf("B") && "BreakStarted".equals(m.text("uiEvent"))));

		// clock set, not started
		int connection = restartTracker();
		Received clock = checkPlatforms(connection, lifting, inBreak, breakDeadline);
		assertEquals("SetTime", clock.text("athleteTimerEventType"));
		assertEquals(lifting.getAthleteTimer().getTimeRemaining(), millis(clock, "athleteMillisRemaining"));

		// clock running
		int allowed = lifting.getAthleteTimer().getTimeRemaining();
		lifting.fopEventPost(new FOPEvent.TimeStarted(this));
		long clockDeadline = System.currentTimeMillis() + allowed;
		assertEquals(FOPState.TIME_RUNNING, lifting.getState());
		awaitTimer(connection, "StartTime");
		connection = restartTracker();
		clock = checkPlatforms(connection, lifting, inBreak, breakDeadline);
		assertRunningUntil(clockDeadline, clock);

		// same, with the callback that is in place from the start of the server until the first event
		ForwarderSetup.registerStartupDataCallbacks();
		connection = restartTracker();
		clock = checkPlatforms(connection, lifting, inBreak, breakDeadline);
		assertRunningUntil(clockDeadline, clock);

		// clock stopped
		lifting.fopEventPost(new FOPEvent.TimeStopped(this));
		assertEquals(FOPState.TIME_STOPPED, lifting.getState());
		awaitTimer(connection, "StopTime");
		connection = restartTracker();
		clock = checkPlatforms(connection, lifting, inBreak, breakDeadline);
		assertEquals("StopTime", clock.text("athleteTimerEventType"));
		assertEquals(lifting.getAthleteTimer().getTimeRemaining(), millis(clock, "athleteMillisRemaining"));

		assertEquals("receiver errors", null, this.receiverError.get());
	}

	/** Drops the connection as a stopped tracker does, and waits for OWLCMS to connect again. */
	private int restartTracker() throws InterruptedException {
		int previous = this.connections.get();
		this.current.get().closeConnection(1006, "tracker restarted");
		await("OWLCMS reconnects", () -> this.connections.get() > previous);
		return previous + 1;
	}

	/** @return the athlete clock sent for the platform where lifting is under way */
	private Received checkPlatforms(int connection, FieldOfPlay lifting, FieldOfPlay inBreak, long breakDeadline)
	        throws InterruptedException {
		await("state of both platforms on connection " + connection,
		        () -> has(connection, m -> m.isUpdateOf("A")) && has(connection, m -> m.isTimerOf("A"))
		                && has(connection, m -> m.isUpdateOf("B")));
		List<Received> received = this.messages.stream().filter(m -> m.connection() == connection).toList();

		int database = indexOf(received, m -> "database_zip".equals(m.type()));
		int liftingUpdate = indexOf(received, m -> m.isUpdateOf("A"));
		int liftingTimer = indexOf(received, m -> m.isTimerOf("A"));
		int breakUpdate = indexOf(received, m -> m.isUpdateOf("B"));
		assertTrue("database sent", database >= 0);
		assertTrue("platforms sent after the database", database < liftingUpdate && database < breakUpdate);
		assertTrue("the clock follows the update, which clears it", liftingUpdate < liftingTimer);

		Received athlete = received.get(liftingUpdate);
		assertEquals("InitialSync", athlete.text("uiEvent"));
		assertEquals("M1", athlete.text("sessionName"));
		assertEquals(lifting.getState().name(), athlete.text("fopState"));
		assertNotNull(lifting.getCurAthlete());
		assertEquals(String.valueOf(lifting.getCurAthlete().getKey()), athlete.text("currentAthleteKey"));
		assertEquals(lifting.getCurAthlete().getFullName(), athlete.text("fullName"));

		Received countdown = received.get(breakUpdate);
		assertEquals("InitialSync", countdown.text("uiEvent"));
		assertEquals("M2", countdown.text("sessionName"));
		assertEquals(inBreak.getState().name(), countdown.text("fopState"));
		assertEquals("BEFORE_INTRODUCTION", countdown.text("breakType"));
		assertEquals("live countdown", breakDeadline, countdown.at() + millis(countdown, "breakMillisRemaining"),
		        CLOCK_TOLERANCE_MILLIS);
		assertEquals("no athlete clock during a break", -1, indexOf(received, m -> m.isTimerOf("B")));
		return received.get(liftingTimer);
	}

	private void assertRunningUntil(long deadline, Received clock) {
		assertEquals("StartTime", clock.text("athleteTimerEventType"));
		assertEquals("same deadline as the running clock", deadline,
		        millis(clock, "athleteStartTimeMillis") + millis(clock, "athleteMillisRemaining"), CLOCK_TOLERANCE_MILLIS);
	}

	private void awaitTimer(int connection, String event) throws InterruptedException {
		await("live " + event, () -> has(connection,
		        m -> m.isTimerOf("A") && event.equals(m.text("athleteTimerEventType"))));
	}

	private long millis(Received message, String field) {
		return Long.parseLong(message.text(field));
	}

	private boolean has(int connection, Predicate<Received> condition) {
		return this.messages.stream().anyMatch(m -> m.connection() == connection && condition.test(m));
	}

	private int indexOf(List<Received> received, Predicate<Received> condition) {
		for (int i = 0; i < received.size(); i++) {
			if (condition.test(received.get(i))) {
				return i;
			}
		}
		return -1;
	}

	private void await(String description, BooleanSupplier ready) throws InterruptedException {
		long deadline = System.currentTimeMillis() + 10_000;
		while (!ready.getAsBoolean() && System.currentTimeMillis() < deadline) {
			Thread.sleep(20);
		}
		assertTrue(description, ready.getAsBoolean());
	}

	/** Kept for inspection. */
	private void saveMessages() throws Exception {
		ArrayNode recording = MAPPER.createArrayNode();
		for (Received m : this.messages) {
			ObjectNode node = recording.addObject().put("connection", m.connection()).put("at", m.at()).put("type", m.type());
			if (m.payload() != null) {
				node.set("payload", m.payload());
			}
		}
		Files.writeString(Path.of("target", "tracker-reconnection.json"), MAPPER.writeValueAsString(recording));
	}
}
