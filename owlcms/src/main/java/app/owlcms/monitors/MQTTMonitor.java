/*******************************************************************************
 * Copyright © 2009-present Jean-François Lamy
 *
 * Licensed under the Non-Profit Open Software License version 3.0  ("NPOSL-3.0")
 * License text at https://opensource.org/licenses/NPOSL-3.0
 *******************************************************************************/
package app.owlcms.monitors;

import java.io.UnsupportedEncodingException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import java.util.Optional;
import java.util.TreeMap;
import java.util.stream.Collectors;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

import org.eclipse.paho.client.mqttv3.IMqttDeliveryToken;
import org.eclipse.paho.client.mqttv3.IMqttToken;
import org.eclipse.paho.client.mqttv3.MqttAsyncClient;
import org.eclipse.paho.client.mqttv3.MqttCallback;
import org.eclipse.paho.client.mqttv3.MqttConnectOptions;
import org.eclipse.paho.client.mqttv3.MqttException;
import org.eclipse.paho.client.mqttv3.MqttMessage;
import org.eclipse.paho.client.mqttv3.MqttPersistenceException;
import org.eclipse.paho.client.mqttv3.MqttSecurityException;
import org.eclipse.paho.client.mqttv3.persist.MemoryPersistence;
import org.slf4j.LoggerFactory;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;
import com.google.common.eventbus.Subscribe;

import app.owlcms.Main;
import app.owlcms.data.athlete.Athlete;
import app.owlcms.data.athlete.LiftDefinition;
import app.owlcms.data.competition.Competition;
import app.owlcms.data.config.Config;
import app.owlcms.data.group.Group;
import app.owlcms.data.group.GroupRepository;
import app.owlcms.data.platform.PlatformRepository;
import app.owlcms.fieldofplay.AdjudicationPanel;
import app.owlcms.fieldofplay.CountdownType;
import app.owlcms.fieldofplay.FOPEvent;
import app.owlcms.fieldofplay.FOPState;
import app.owlcms.audit.AuditActor;
import app.owlcms.audit.AuditFormat;
import app.owlcms.audit.SettingsAudit;
import app.owlcms.fieldofplay.FieldOfPlay;
import app.owlcms.init.OwlcmsFactory;
import app.owlcms.uievents.BreakType;
import app.owlcms.uievents.CeremonyType;
import app.owlcms.uievents.JuryDeliberationEventType;
import app.owlcms.uievents.UIEvent;
import app.owlcms.nui.shared.SafeEventBusRegistration;
import app.owlcms.uievents.UIEvent.BreakStarted;
import app.owlcms.uievents.UIEvent.GroupDone;
import app.owlcms.utils.LoggerUtils;
import app.owlcms.utils.StartupUtils;
import ch.qos.logback.classic.Logger;
import io.moquette.broker.Server;

/**
 * This class receives and emits MQTT events.
 *
 * Events initiated by the devices start with topics that names the device
 * (owlcms/jurybox) Devices do not listen to other devices. They listen to MQTT
 * events
 * that come from the field of play. These events are of the form (owlcms/fop).
 * The field of play is always the last element in the topic.
 *
 * @author Jean-François Lamy
 */
public class MQTTMonitor extends Thread implements IUnregister, SafeEventBusRegistration {
	private static final String PLAYWRIGHT_DONE_TOPIC = "owlcms/fop/playwright/done";

	private boolean active;
	private volatile boolean reconnectEnabled = true;
	/**
	 * Serial executor so that received MQTT messages are handed downstream in
	 * arrival order.
	 * Single-threaded (FIFO) preserves ordering; submit() returns immediately so
	 * the Paho
	 * callback thread is never blocked. Daemon thread so it can never hold up JVM
	 * shutdown.
	 */
	private final ExecutorService messageExecutor = Executors.newSingleThreadExecutor(r -> {
		Thread t = new Thread(r, "MQTT-" + getMonitoredFopName());
		t.setDaemon(true);
		return t;
	});

	/**
	 * This inner class contains the routines executed when an MQTT message is
	 * received.
	 */
	private class MQTTCallback implements MqttCallback {
		Athlete athleteUnderReview;
		String juryBreakTopicName;
		String juryMemberDecisionTopicName;
		String juryDecisionTopicName;
		String downEmittedTopicName;
		String decisionTopicName;
		String jurySummonTopicName;
		String deprecatedDecisionTopicName;
		String clockTopicName;
		String testTopicName;
		String configTopicName;

		MQTTCallback() {
			// these are the device-initiated events that the monitor tracks
			this.deprecatedDecisionTopicName = "owlcms/decision/" + MQTTMonitor.this.getFop().getName();
			this.decisionTopicName = "owlcms/refbox/decision/" + MQTTMonitor.this.getFop().getName();
			this.downEmittedTopicName = "owlcms/refbox/downEmitted/" + MQTTMonitor.this.getFop().getName();
			this.clockTopicName = "owlcms/clock/" + MQTTMonitor.this.getFop().getName();
			this.juryBreakTopicName = "owlcms/jurybox/break/" + MQTTMonitor.this.getFop().getName();
			this.juryMemberDecisionTopicName = "owlcms/jurybox/juryMember/decision/"
					+ MQTTMonitor.this.getFop().getName();
			this.juryDecisionTopicName = "owlcms/jurybox/decision/" + MQTTMonitor.this.getFop().getName();
			this.jurySummonTopicName = "owlcms/jurybox/summon/" + MQTTMonitor.this.getFop().getName();
			this.testTopicName = "owlcms/test/" + MQTTMonitor.this.getFop().getName();
			// no FOP on this message, it is used for the device to query what FOPs are
			// present
			this.configTopicName = "owlcms/config";
			setMonitorActive(false);
		}

		@Override
		public void connectionLost(Throwable cause) {
			logger.debug("{}lost connection to MQTT: {}", FieldOfPlay.getLoggingName(MQTTMonitor.this.getFop()),
					cause.getLocalizedMessage());
			// Called when the client lost the connection to the broker
			try {
				if (MQTTMonitor.this.isReconnectEnabled()) {
					connectionLoop(MQTTMonitor.this.client);
				}
			} catch (Throwable e) {
				logger.error("connectionLost {}", e);
			}
		}

		@Override
		public void deliveryComplete(IMqttDeliveryToken token) {
			// required by abstract class
		}

		@Override
		public void messageArrived(String topic, MqttMessage message) throws Exception {
			String messageStr = new String(message.getPayload(), StandardCharsets.UTF_8);

			// Drop all device-initiated MQTT traffic while a database import is running.
			// The FOP map and database are in a partial state during import, so processing
			// decisions, clock events, or config queries could act on the wrong platform.
			// Note: do NOT wait on the initialization latch here; MQTT must not block.
			if (OwlcmsFactory.isImportInProgress()) {
				logger.debug("{}MQTT message dropped, import in progress: {}",
						FieldOfPlay.getLoggingName(MQTTMonitor.this.getFop()), topic);
				return;
			}

			// Try to record a human-readable descriptor for any connection id embedded in
			// the topic
			recordConnectionDescriptorFromTopic(topic);
			// record the publisher id derived from the topic for live connection listing
			recordPublisherFromTopic(topic);
			// record a signature based on topic+payload to help distinguish multiple
			// clients publishing same topic
			try {
				recordPublisherSignature(topic, message != null ? message.getPayload() : null);
			} catch (Throwable t) {
				// ignore
			}
			String dispatchedMessageStr = messageStr;
			MQTTMonitor.this.messageExecutor.submit(() -> {
				if (OwlcmsFactory.isImportInProgress()) {
					logger.debug("{}MQTT executor task dropped, import in progress: {}",
							FieldOfPlay.getLoggingName(MQTTMonitor.this.getFop()), topic);
					auditRejected(topic, dispatchedMessageStr, "import in progress");
					return;
				}
				if (topic.endsWith(this.configTopicName)) {
					logger.trace("{}MQTT received {} : {}", FieldOfPlay.getLoggingName(MQTTMonitor.this.getFop()),
							topic, dispatchedMessageStr.trim());
				} else {
					logger.info("{}MQTT received {} : {}", FieldOfPlay.getLoggingName(MQTTMonitor.this.getFop()),
							topic, dispatchedMessageStr.trim());
				}

				if (topic.endsWith(this.decisionTopicName) || topic.endsWith(this.deprecatedDecisionTopicName)) {
					postFopEventRefereeDecisionUpdate(topic, dispatchedMessageStr);
				} else if (topic.endsWith(this.downEmittedTopicName)) {
					postFopEventDownEmitted(topic, dispatchedMessageStr);
				} else if (topic.endsWith(this.clockTopicName)) {
					postFopTimeEvents(topic, dispatchedMessageStr);
				} else if (topic.endsWith(this.juryBreakTopicName)) {
					postFopJuryBreakEvents(topic, dispatchedMessageStr);
				} else if (topic.endsWith(this.juryMemberDecisionTopicName)) {
					postFopEventJuryMemberDecisionUpdate(topic, dispatchedMessageStr);
				} else if (topic.endsWith(this.juryDecisionTopicName)) {
					postFopEventJuryDecision(topic, dispatchedMessageStr);
				} else if (topic.endsWith(this.jurySummonTopicName)) {
					postFopEventSummonReferee(topic, dispatchedMessageStr);
				} else if (topic.endsWith(this.configTopicName)) {
					this.setMonitorActive(true);
					publishMqttConfig("owlcms/fop/config");
				} else if (topic.endsWith(this.testTopicName)) {
					long before = Long.parseLong(dispatchedMessageStr);
					logger.info("{} timing = {}", getFop(), System.currentTimeMillis() - before);
				} else if (topic.startsWith("$SYS/")) {
					// broker system topic; try to parse connect/disconnect lines (Moquette may
					// publish status here)
					try {
						parseSysTopic(topic, dispatchedMessageStr);
					} catch (Throwable t) {
						// ignore
					}
				} else {
					logger.error("{}Malformed MQTT unrecognized topic message topic='{}' message='{}'",
							FieldOfPlay.getLoggingName(MQTTMonitor.this.getFop()), topic, dispatchedMessageStr);
					auditRejected(topic, dispatchedMessageStr, "unrecognized topic");
				}
			});
			// Some broker runtime intercepts may expose the publisher client id or remote
			// address
			// on a different object available to intercept handlers. Here we have only the
			// topic
			// and message payload; no additional session object is available so skip this
			// step.
			// Intercept handlers (embedded broker) populate remote addresses when
			// available.
		}

		/**
		 * If the topic contains a token that looks like a connection id starting with
		 * 'mqtt',
		 * store a descriptor of the form "<platform> <topic-without-leading-owlcms/>"
		 * keyed by that id.
		 */
		private void recordConnectionDescriptorFromTopic(String topic) {
			if (topic == null || topic.isBlank())
				return;
			String[] parts = topic.split("/");
			if (parts.length == 0)
				return;
			// find any token that looks like a client id starting with mqtt
			for (String token : parts) {
				if (token != null && token.startsWith("mqtt")) {
					String clientId = token;
					// build descriptor: platform (FOP name) followed by topic without leading
					// 'owlcms/'
					String platform = (MQTTMonitor.this.getFop() != null ? MQTTMonitor.this.getFop().getName()
							: MQTTMonitor.this.monitoredFopName);
					String descriptor = topic;
					if (descriptor.startsWith("owlcms/"))
						descriptor = descriptor.substring("owlcms/".length());
					String finalDesc = (platform != null ? platform + " " + descriptor : descriptor);
					// Prefer assigning descriptor to any broker-reported client ids that start with
					// 'mqtt'
					boolean assigned = false;
					long now = System.currentTimeMillis();
					for (String gid : MQTTInterceptHandlers.getGlobalActiveClientIds()) {
						if (gid == null)
							continue;
						if (MQTTInterceptHandlers.isConfigClientId(gid))
							continue; // ignore config clients
						if (MQTTInterceptHandlers.isGenericClientId(gid)) {
							MQTTInterceptHandlers.putDescriptor(gid, finalDesc);
							MQTTInterceptHandlers.putLastSeen(gid, now);
							try {
								logger.debug("Assigned MQTT descriptor='{}' to broker clientId='{}' from topic='{}'",
										finalDesc, gid, topic);
								logger.debug("Updated connectionLastSeen: clientId='{}' ts={} (from topic)", gid, now);
							} catch (Throwable t) {
								// ignore logging failures
							}
							assigned = true;
						}
					}
					// Fallback: if no global mqtt ids found, store under the token extracted from
					// topic
					if (!assigned) {
						if (!MQTTInterceptHandlers.isConfigClientId(clientId)) {
							MQTTInterceptHandlers.putDescriptor(clientId, finalDesc);
							MQTTInterceptHandlers.putLastSeen(clientId, now);
						}
						try {
							logger.debug("Assigned MQTT descriptor='{}' to inferred client token='{}' from topic='{}'",
									finalDesc, clientId, topic);
							logger.debug("Updated connectionLastSeen: clientId='{}' ts={} (inferred token)", clientId,
									now);
						} catch (Throwable t) {
							// ignore logging failures
						}
					}
					return;
				}
			}
			// diagnostic: if we didn't find an mqtt-like token, log parts to help debugging
			// Try fallback: use the second segment (e.g. 'jurybox' in 'owlcms/jurybox/...')
			// as a candidate
			try {
				if (parts.length >= 2 && "owlcms".equals(parts[0])) {
					String candidate = parts[1];
					String platform = (MQTTMonitor.this.getFop() != null ? MQTTMonitor.this.getFop().getName()
							: MQTTMonitor.this.monitoredFopName);
					String descriptor = topic;
					if (descriptor.startsWith("owlcms/"))
						descriptor = descriptor.substring("owlcms/".length());
					String finalDesc = (platform != null ? platform + " " + descriptor : descriptor);
					boolean assigned2 = false;
					long now2 = System.currentTimeMillis();
					for (String gid : MQTTInterceptHandlers.getGlobalActiveClientIds()) {
						if (gid == null)
							continue;
						if (MQTTInterceptHandlers.isConfigClientId(gid))
							continue; // ignore config clients
						if (gid.equals(candidate) || gid.startsWith(candidate) || candidate.startsWith(gid)
								|| gid.contains(candidate) || candidate.contains(gid)) {
							MQTTInterceptHandlers.putDescriptor(gid, finalDesc);
							MQTTInterceptHandlers.putLastSeen(gid, now2);
							try {
								logger.trace(
										"Assigned fallback descriptor='{}' to broker clientId='{}' from topic='{}' (candidate='{}')",
										finalDesc, gid, topic, candidate);
								logger.trace("Updated connectionLastSeen: clientId='{}' ts={} (fallback)", gid, now2);
							} catch (Throwable t) {
								// ignore logging failures
							}
							assigned2 = true;
						}
					}
					if (!assigned2) {
						// store under the candidate token so permissive UI lookup can find it
						if (!MQTTInterceptHandlers.isConfigClientId(candidate)) {
							MQTTInterceptHandlers.putDescriptor(candidate, finalDesc);
							MQTTInterceptHandlers.putLastSeen(candidate, now2);
						}
						try {
							logger.trace(
									"Assigned fallback descriptor='{}' to inferred client token='{}' from topic='{}'",
									finalDesc, candidate, topic);
							logger.trace("Updated connectionLastSeen: clientId='{}' ts={} (fallback-inferred)",
									candidate, now2);
						} catch (Throwable t) {
							// ignore logging failures
						}
					}
					return;
				}
				String joined = String.join(",", parts);
				logger.info("No mqtt-like token found in topic='{}' parts=[{}]", topic, joined);
			} catch (Throwable t) {
				// ignore logging failures
			}
		}

		private void setMonitorActive(boolean b) {
			setActive(b);
		}

		private void parseSysTopic(String topic, String messageStr) {
			if (messageStr == null)
				return;
			String lower = messageStr.toLowerCase();
			boolean isConnect = lower.contains("connected");
			boolean isDisconnect = lower.contains("disconnected");
			if (!isConnect && !isDisconnect)
				return;
			String[] parts = messageStr.split("[ ,;:\\t\\n\\r]+");
			for (int i = 0; i < parts.length; i++) {
				String p = parts[i].trim();
				if (p.length() <= 1)
					continue;
				if (p.equalsIgnoreCase("client") && i + 1 < parts.length) {
					String cid = parts[i + 1].trim();
					if (isConnect) {
						MQTTMonitor.this.notifyClientConnected(cid);
					} else {
						MQTTMonitor.this.notifyClientDisconnected(cid);
					}
					return;
				}
			}
			// Fallback: pick first token that is not the keywords
			for (String p : parts) {
				String t = p.trim();
				if (t.length() <= 1)
					continue;
				if (t.equalsIgnoreCase("connected") || t.equalsIgnoreCase("disconnected")
						|| t.equalsIgnoreCase("client"))
					continue;
				if (isConnect) {
					MQTTMonitor.this.notifyClientConnected(t);
				} else {
					MQTTMonitor.this.notifyClientDisconnected(t);
				}
				return;
			}
		}

		/**
		 * @param athleteUnderReview the athleteUnderReview to set
		 */
		public void setAthleteUnderReview(Athlete athleteUnderReview) {
			this.athleteUnderReview = athleteUnderReview;
		}

		/**
		 * Tell others that the refbox has given the down signal
		 *
		 * @param topic
		 * @param messageStr
		 */
		private void postFopEventDownEmitted(String topic, String messageStr) {
			messageStr = messageStr.trim();
			postDeviceEvent(new FOPEvent.DownSignal(this), "REFEREE", null, "refbox");
		}

		private void postFopEventJuryDecision(String topic, String messageStr) {
			messageStr = messageStr.trim();
			// the physical jury box's Good Lift / No Lift buttons are the Jury Chair's manual decision, applied at once:
			// the box has no screen, so there is no confirmation and no technical rule
			if (messageStr.contentEquals("good") || messageStr.contentEquals("bad")) {
				postDeviceEvent(new FOPEvent.JuryDecision(this.athleteUnderReview, this, messageStr.contentEquals("good"),
				        true, null, true), "JURY_BOX", null, "jurybox");
			} else {
				logger.error("{}Malformed MQTT jury decision message topic='{}' message='{}'",
						FieldOfPlay.getLoggingName(MQTTMonitor.this.getFop()), topic, messageStr);
				auditRejected(topic, messageStr, "malformed");
			}
		}

		private void postFopEventJuryMemberDecisionUpdate(String topic, String messageStr) {
			messageStr = messageStr.trim();
			try {
				String[] parts = messageStr.split(" ");
				int refIndex = Integer.parseInt(parts[0]) - 1;
				logger.debug("JuryMemberDecisionUpdate {} {}", parts, refIndex);
				postDeviceEvent(new FOPEvent.JuryMemberDecisionUpdate(MQTTMonitor.this, refIndex,
						parts[parts.length - 1].contentEquals("good")), "JURY_MEMBER", refIndex + 1, "jurybox");
			} catch (NumberFormatException e) {
				logger.error("{}Malformed MQTT jury member decision message topic='{}' message='{}'",
						FieldOfPlay.getLoggingName(MQTTMonitor.this.getFop()), topic, messageStr);
				auditRejected(topic, messageStr, "malformed");
			}
		}

		private void postFopEventRefereeDecisionUpdate(String topic, String messageStr) {
			messageStr = messageStr.trim();
			try {
				String[] parts = messageStr.split(" ");
				int refIndex = Integer.parseInt(parts[0]) - 1;
				postDeviceEvent(new FOPEvent.DecisionUpdate(this, refIndex,
						parts[parts.length - 1].contentEquals("good")), "REFEREE", refIndex + 1, "refbox");

			} catch (NumberFormatException e) {
				logger.error("{}Malformed MQTT referee decision message topic='{}' message='{}'",
						FieldOfPlay.getLoggingName(MQTTMonitor.this.getFop()), topic, messageStr);
				auditRejected(topic, messageStr, "malformed");
			}
		}

		private void postFopEventSummonReferee(String topic, String messageStr) {
			messageStr = messageStr.trim();
			try {
				String[] parts = messageStr.split(" ");
				int refIndex = 0;
				if (parts[0].contentEquals("all")) {
					refIndex = 0;
				} else if (parts[0].contentEquals("controller")) {
					refIndex = 4;
				} else {
					refIndex = Integer.parseInt(parts[0]);
				}
				// as on Jury Control, the field of play decides from the situation at the time of the press: Summon All
				// during a running review is a call for votes, otherwise the referees are summoned and lifting stops
				if (MQTTMonitor.this.getFop() != null) {
					postDeviceEvent(new FOPEvent.SummonReferee(this, refIndex), "JURY_BOX", null, "jurybox");
				}
			} catch (NumberFormatException e) {
				logger.error("{}Malformed MQTT referee summon message topic='{}' message='{}'",
						FieldOfPlay.getLoggingName(MQTTMonitor.this.getFop()), topic, messageStr);
				auditRejected(topic, messageStr, "malformed");
			}
		}

		private void postFopJuryBreakEvents(String topic, String messageStr) {
			messageStr = messageStr.trim();
			if (messageStr.equalsIgnoreCase("technical")) {
				postDeviceEvent(new FOPEvent.BreakStarted(BreakType.TECHNICAL, CountdownType.INDEFINITE, 0, null,
						true, this), "JURY_BOX", null, "jurybox");
			} else if (messageStr.equalsIgnoreCase("deliberation")) {
				postDeviceEvent(new FOPEvent.BreakStarted(BreakType.JURY, CountdownType.INDEFINITE, 0, null, true,
						this), "JURY_BOX", null, "jurybox");
			} else if (messageStr.equalsIgnoreCase("challenge")) {
				postDeviceEvent(new FOPEvent.BreakStarted(BreakType.CHALLENGE, CountdownType.INDEFINITE, 0, null,
						true, this), "JURY_BOX", null, "jurybox");
			} else if (messageStr.equalsIgnoreCase("stop")) {
				postDeviceEvent(new FOPEvent.JuryResume(this), "JURY_BOX", null, "jurybox");
			} else {
				logger.error("{}Malformed MQTT jury break message topic='{}' message='{}'",
						FieldOfPlay.getLoggingName(MQTTMonitor.this.getFop()), topic, messageStr);
				auditRejected(topic, messageStr, "malformed");
			}
		}

		private void postFopTimeEvents(String topic, String messageStr) {
			int index = messageStr.indexOf(' ');
			if (index > 0) {
				// ignore second part
				messageStr = messageStr.substring(0, index);
			}
			messageStr = messageStr.trim();
			FieldOfPlay fop2 = MQTTMonitor.this.getFop();
			if (messageStr.equalsIgnoreCase("start")) {
				postDeviceEvent(new FOPEvent.TimeStarted(this), "TIMEKEEPER", null, "clock");
			} else if (messageStr.equalsIgnoreCase("stop")) {
				postDeviceEvent(new FOPEvent.TimeStopped(this), "TIMEKEEPER", null, "clock");
			} else if (messageStr.equalsIgnoreCase("toggle")) {
				if (fop2.getAthleteTimer().isRunning()) {
					postDeviceEvent(new FOPEvent.TimeStopped(this), "TIMEKEEPER", null, "clock");
				} else {
					postDeviceEvent(new FOPEvent.TimeStarted(this), "TIMEKEEPER", null, "clock");
				}
			} else if (messageStr.equalsIgnoreCase("60")) {
				postDeviceEvent(new FOPEvent.ForceTime(Competition.athleteTimerOneMinute, this), "TIMEKEEPER", null,
						"clock");
			} else if (messageStr.equalsIgnoreCase("120")) {
				postDeviceEvent(new FOPEvent.ForceTime(Competition.athleteTimerTwoMinutes, this), "TIMEKEEPER", null,
						"clock");
			} else {
				logger.error("{}Malformed MQTT clock message topic='{}' message='{}'",
						FieldOfPlay.getLoggingName(fop2), topic, messageStr);
				auditRejected(topic, messageStr, "malformed");
			}
		}

		private void auditRejected(String topic, String messageStr, String reason) {
			FieldOfPlay fop = MQTTMonitor.this.getFop();
			String[] parts = topic.split("/");
			String device = parts.length > 1 && "owlcms".equals(parts[0]) ? parts[1] : "mqtt";
			SettingsAudit.event(fop != null ? fop.getName() : "competition", "mqtt.rejected",
					AuditActor.device("MQTT", null, device), null, null, null, null,
					AuditFormat.fields("reason", reason, "topic", topic, "payload",
							messageStr != null ? messageStr.trim() : null));
		}

		private void postDeviceEvent(FOPEvent event, String station, Integer index, String device) {
			event.setAuditActor(AuditActor.device(station, index, device));
			MQTTMonitor.this.getFop().fopEventPost(event);
		}
	}

	private static Map<String, MQTTMonitor> mqttMonitorByName = new HashMap<>();
	private static Logger logger = (Logger) LoggerFactory.getLogger(MQTTMonitor.class);
	private static final DateTimeFormatter MQTT_CLIENT_TIME = DateTimeFormatter.ofPattern("HHmmssSSS");

	public static MqttAsyncClient createMQTTClient(FieldOfPlay fop) throws MqttException {
		return createMQTTClient(fop, buildMqttClientId(fop.getName(), false, startupTime()));
	}

	private static MqttAsyncClient createMQTTClient(FieldOfPlay fop, String clientId) throws MqttException {
		String server = Config.getCurrent().getParamMqttServer();
		server = (server != null && !server.isBlank() ? server : "127.0.0.1");
		String port = Config.getCurrent().getParamMqttPort();
		port = (port != null ? port : "1883");
		String string = port.startsWith("8") ? "ssl://" : "tcp://";
		logger.info("connecting to MQTT {}{}:{}", string, server, port);

		MqttAsyncClient client = new MqttAsyncClient(
				string + server + ":" + port,
				clientId, // ClientId
				new MemoryPersistence()); // Persistence
		return client;
	}

	static String buildMqttClientId(String platformName, boolean simulator, LocalDateTime startupTime) {
		String platform = platformName == null ? "" : platformName
		        .replaceAll("[^A-Za-z0-9]+", "_")
		        .replaceAll("^_+|_+$", "");
		if (platform.isEmpty()) {
			platform = "fop";
		} else if (platform.length() > 5) {
			platform = platform.substring(0, 5);
		}
		return platform + "_owlcms_" + (simulator ? "s" : "") + startupTime.format(MQTT_CLIENT_TIME);
	}

	private static LocalDateTime startupTime() {
		long epochMillis = Main.mqttStartup != null && !Main.mqttStartup.isBlank()
		        ? Long.parseLong(Main.mqttStartup)
		        : System.currentTimeMillis();
		return LocalDateTime.ofInstant(Instant.ofEpochMilli(epochMillis), ZoneId.systemDefault());
	}

	public static MQTTMonitor getMqttMonitorByName(String name) {
		return mqttMonitorByName.get(name);
	}

	synchronized public static MQTTMonitor initMQTTMonitorByName(String monitorName, FieldOfPlay fieldOfPlay) {
		MQTTMonitor existingMonitor = mqttMonitorByName.get(monitorName);
		if (existingMonitor == null) {
			logger.info("{}creating MQTT monitor", FieldOfPlay.getLoggingName(fieldOfPlay));
			MQTTMonitor newForwarder = new MQTTMonitor(monitorName, fieldOfPlay);
			// fieldOfPlay.setMqttMonitor(newForwarder);
			mqttMonitorByName.put(monitorName, newForwarder);
			return newForwarder;
		} else {
			logger.info("{}reusing MQTT monitor", FieldOfPlay.getLoggingName(fieldOfPlay));
			// existingMonitor.getFop().setMqttMonitor(existingMonitor);
			existingMonitor.setFop(fieldOfPlay);
			return existingMonitor;
		}
	}

	public static void reset() {
		for (Entry<String, MQTTMonitor> e : mqttMonitorByName.entrySet()) {
			MQTTMonitor monitor = e.getValue();
			logger.info("unregistering MQTT monitor for platform {}", monitor.getMonitoredFopName());
			monitor.setFop(null);
			monitor.disableReconnect();
			FieldOfPlay fop2 = OwlcmsFactory.getFOPByName(monitor.getMonitoredFopName());
			if (fop2 != null) {
				fop2.setEventForwarder(null);
			}
			monitor.messageExecutor.shutdown();
			try {
				monitor.client.disconnect();
				if (monitor.simulatorClient != null) {
					monitor.simulatorClient.disconnect();
				}
				monitor.setActive(false);
			} catch (MqttException ex) {
				try {
					monitor.client.disconnectForcibly();
					if (monitor.simulatorClient != null) {
						monitor.simulatorClient.disconnectForcibly();
					}
				} catch (MqttException e1) {
					LoggerUtils.logError(logger, e1);
				}
			}
		}
		mqttMonitorByName.clear();
	}

	public static void disableReconnectForAll() {
		synchronized (mqttMonitorByName) {
			for (MQTTMonitor monitor : mqttMonitorByName.values()) {
				if (monitor != null) {
					monitor.disableReconnect();
				}
			}
		}
	}

	/**
	 * Disconnects, without reconnecting, the connections that owlcms itself holds to the MQTT broker (the embedded one
	 * or an external one), so that the broker and the devices see an orderly disconnect rather than a dead connection.
	 * The disconnections are requested for all connections first, then awaited together, so that the total wait is
	 * bounded by timeoutMillis.
	 */
	public static void disconnectForAll(long timeoutMillis) {
		List<MqttAsyncClient> clients = new ArrayList<>();
		synchronized (mqttMonitorByName) {
			for (MQTTMonitor monitor : mqttMonitorByName.values()) {
				if (monitor != null) {
					monitor.disableReconnect();
					clients.add(monitor.client);
					clients.add(monitor.simulatorClient);
				}
			}
		}
		Map<MqttAsyncClient, IMqttToken> pending = new LinkedHashMap<>();
		for (MqttAsyncClient c : clients) {
			if (c != null && c.isConnected()) {
				try {
					pending.put(c, c.disconnect());
				} catch (MqttException e) {
					logger.debug("MQTT disconnect not requested for {}: {}", c.getClientId(), e.getMessage());
				}
			}
		}
		long deadline = System.currentTimeMillis() + timeoutMillis;
		for (Entry<MqttAsyncClient, IMqttToken> e : pending.entrySet()) {
			try {
				e.getValue().waitForCompletion(Math.max(1, deadline - System.currentTimeMillis()));
				logger.info("MQTT client {} disconnected", e.getKey().getClientId());
			} catch (MqttException ex) {
				logger.info("MQTT client {} did not disconnect in time: {}", e.getKey().getClientId(), ex.getMessage());
			}
		}
	}

	private MqttAsyncClient client;
	private MqttAsyncClient simulatorClient;
	private FieldOfPlay fop;
	private String password;
	private String userName;
	private MQTTCallback callback;
	private Long prevRefereeTimeStamp = 0L;
	private String monitoredFopName;

	// track recent publishers observed on topics for this monitor (publisher id ->
	// lastSeen millis)
	private final Map<String, Long> lastSeenByPublisher = new ConcurrentHashMap<>();
	// track active client ids inferred from topic segments (clientId -> lastSeen
	// millis)
	private final Map<String, Long> activeClientIds = new ConcurrentHashMap<>();
	// NOTE: global connection/descriptor state is owned by MQTTInterceptHandlers

	// Scheduled reconciliation executor for broker session checks
	private static final java.util.concurrent.ScheduledExecutorService reconciliationExecutor = java.util.concurrent.Executors
			.newSingleThreadScheduledExecutor(r -> {
				Thread t = new Thread(r, "mqtt-reconciliation");
				t.setDaemon(true);
				return t;
			});
	// Start reconciliation when class is loaded
	static {
		// schedule reconciliation every 30 seconds
		reconciliationExecutor.scheduleAtFixedRate(() -> {
			try {
				reconcileWithBroker();
			} catch (Throwable t) {
				logger.debug("Error during MQTT broker reconciliation", t);
			}
		}, 30L, 30L, java.util.concurrent.TimeUnit.SECONDS);
	}

	/**
	 * Helper: return true for generic connection ids that should be treated like
	 * mqtt clients.
	 * We consider ids starting with 'mqtt' or 'a_f_' (case-insensitive) as generic.
	 */
	// delegated to MQTTInterceptHandlers.isGenericClientId

	/**
	 * Helper: return true for configuration-related client ids that should be
	 * ignored for descriptor tracking.
	 */
	// delegated to MQTTInterceptHandlers.isConfigClientId

	// track recent publisher signatures (topic+payload hash) to distinguish
	// multiple clients publishing to same topic
	private final Map<String, Long> lastSeenByPublisherSignature = new ConcurrentHashMap<>();
	private final long PUBLISHER_TIMEOUT_MS = 30_000L;

	protected MQTTMonitor(String monitorName, FieldOfPlay fop) {
		this.setMonitoredFopName(monitorName);
		this.setFop(fop);
	}

	public FieldOfPlay getFop() {
		return this.fop;
	}

	/**
	 * Return whether the underlying MQTT client is connected.
	 */
	public boolean isConnected() {
		return this.client != null && this.client.isConnected();
	}

	/**
	 * Return a short summary of the connection state for logging.
	 */
	public String getConnectionSummary() {
		String clientId = this.client != null ? this.client.getClientId() : "(no-client)";
		String server = "(no-server)";
		try {
			if (this.client != null && this.client.getCurrentServerURI() != null) {
				server = this.client.getCurrentServerURI();
			}
		} catch (Throwable t) {
			// defensive: some client implementations throw when not connected
		}
		return String.format("connected=%b clientId=%s server=%s", isConnected(), clientId, server);
	}

	/**
	 * Return summaries for all known MQTT monitors (monitorName -> summary).
	 */
	public static Map<String, String> getAllMonitorSummaries() {
		Map<String, String> summaries = new HashMap<>();
		synchronized (mqttMonitorByName) {
			for (Map.Entry<String, MQTTMonitor> e : mqttMonitorByName.entrySet()) {
				MQTTMonitor mm = e.getValue();
				String s = mm != null ? mm.getConnectionSummary() : "(null)";
				summaries.put(e.getKey(), s);
			}
		}
		return summaries;
	}

	/**
	 * Return safe snapshot of active publishers per monitor (monitorName -> list of
	 * publishers).
	 */
	public static Map<String, List<String>> getAllActivePublishers() {
		Map<String, List<String>> result = new HashMap<>();
		synchronized (mqttMonitorByName) {
			for (Map.Entry<String, MQTTMonitor> e : mqttMonitorByName.entrySet()) {
				MQTTMonitor mm = e.getValue();
				if (mm == null) {
					result.put(e.getKey(), List.of());
					continue;
				}
				try {
					var pubs = mm.getActivePublishers();
					result.put(e.getKey(), new ArrayList<>(pubs != null ? pubs : java.util.Set.of()));
				} catch (Throwable t) {
					result.put(e.getKey(), List.of());
				}
			}
		}
		return result;
	}

	private void recordPublisherFromTopic(String topic) {
		if (topic == null) {
			return;
		}
		String[] parts = topic.split("/");
		if (parts.length < 2) {
			return;
		}
		// Derive a stable publisher key: join the topic segments between 'owlcms' and
		// the FOP name
		// Example: 'owlcms/refbox/decision/<fop>' -> 'refbox/decision'
		String publisherId = null;
		String fopName = (this.getFop() != null ? this.getFop().getName() : this.monitoredFopName);
		int fopIndex = -1;
		if (fopName != null) {
			for (int i = 0; i < parts.length; i++) {
				if (parts[i].equals(fopName)) {
					fopIndex = i;
					break;
				}
			}
		}
		if (fopIndex > 1) {
			// join parts[1..fopIndex-1]
			StringBuilder sb = new StringBuilder();
			for (int i = 1; i < fopIndex; i++) {
				if (sb.length() > 0)
					sb.append('/');
				sb.append(parts[i]);
			}
			publisherId = sb.toString();
		} else if (parts.length >= 2) {
			// fallback to the second segment (device/type)
			publisherId = parts[1];
		} else {
			publisherId = topic;
		}

		long now = System.currentTimeMillis();
		lastSeenByPublisher.put(publisherId, now);
		// also mark inferred client id as active
		if (publisherId != null && !publisherId.isBlank()) {
			activeClientIds.put(publisherId, now);
			MQTTInterceptHandlers.putLastSeen(publisherId, now);
			try {
				logger.trace("Updated connectionLastSeen: inferredPublisher='{}' ts={}", publisherId, now);
			} catch (Throwable t) {
				// ignore logging failures
			}
			// if a global client id matches variants of publisherId, update its last seen
			// too
			for (String gid : MQTTInterceptHandlers.getGlobalActiveClientIds()) {
				if (gid != null
						&& (gid.equals(publisherId) || gid.startsWith(publisherId) || publisherId.startsWith(gid))) {
					MQTTInterceptHandlers.putLastSeen(gid, now);
					try {
						logger.trace("Updated connectionLastSeen: brokerClient='{}' ts={} (matched publisherId='{}')",
								gid, now, publisherId);
					} catch (Throwable t) {
						// ignore logging failures
					}
				}
			}
		}

		// expire old entries: collect expired keys then remove them to avoid
		// iterator.remove() on ConcurrentHashMap
		List<String> expired = new ArrayList<>();
		for (java.util.Map.Entry<String, Long> entry : lastSeenByPublisher.entrySet()) {
			Long ts = entry.getValue();
			if (ts == null)
				continue;
			if (now - ts > PUBLISHER_TIMEOUT_MS) {
				expired.add(entry.getKey());
			}
		}
		for (String k : expired) {
			lastSeenByPublisher.remove(k);
			activeClientIds.remove(k);
		}
	}

	private void recordPublisherSignature(String topic, byte[] payload) {
		if (topic == null)
			return;
		try {
			MessageDigest md = MessageDigest.getInstance("SHA-1");
			md.update(topic.getBytes(StandardCharsets.UTF_8));
			if (payload != null)
				md.update(payload);
			byte[] digest = md.digest();
			String sig = bytesToHex(digest);
			long now = System.currentTimeMillis();
			lastSeenByPublisherSignature.put(sig, now);

			// expire old entries
			List<String> expired = new ArrayList<>();
			for (java.util.Map.Entry<String, Long> entry : lastSeenByPublisherSignature.entrySet()) {
				Long ts = entry.getValue();
				if (ts == null)
					continue;
				if (now - ts > PUBLISHER_TIMEOUT_MS)
					expired.add(entry.getKey());
			}
			for (String k : expired)
				lastSeenByPublisherSignature.remove(k);
		} catch (NoSuchAlgorithmException e) {
			// impossible for SHA-1 on standard JVMs, ignore
		}
	}

	private static String bytesToHex(byte[] bytes) {
		char[] hexArray = "0123456789abcdef".toCharArray();
		char[] hexChars = new char[bytes.length * 2];
		for (int j = 0; j < bytes.length; j++) {
			int v = bytes[j] & 0xFF;
			hexChars[j * 2] = hexArray[v >>> 4];
			hexChars[j * 2 + 1] = hexArray[v & 0x0F];
		}
		return new String(hexChars);
	}

	public Set<String> getActivePublishers() {
		// return a sorted snapshot to avoid exposing the concurrent map's live view
		java.util.Set<String> s = new java.util.TreeSet<>(lastSeenByPublisher.keySet());
		return new java.util.HashSet<>(s);
	}

	/**
	 * Return a snapshot of currently active client ids inferred for this monitor.
	 */
	public Set<String> getActiveClientIds() {
		return new java.util.HashSet<>(new java.util.TreeSet<>(activeClientIds.keySet()));
	}

	/** Return snapshot of client id -> lastSeen for this monitor */
	public Map<String, Long> getActiveClientIdLastSeen() {
		return new HashMap<>(activeClientIds);
	}

	/**
	 * Return a snapshot of active publisher signatures (payload+topic hashes)
	 * observed by this monitor.
	 */
	public Set<String> getActivePublisherSignatures() {
		return new java.util.HashSet<>(new java.util.TreeSet<>(lastSeenByPublisherSignature.keySet()));
	}

	/**
	 * Return a snapshot of the raw last-seen timestamps for publishers observed by
	 * this monitor.
	 * Useful for debugging presence and timing (publisher -> lastSeenMillis).
	 */
	public Map<String, Long> getLastSeenSnapshot() {
		return new HashMap<>(lastSeenByPublisher);
	}

	/**
	 * Return a snapshot of last-seen maps for all known monitors (monitorName ->
	 * (publisher -> lastSeenMillis)).
	 */
	public static Map<String, Map<String, Long>> getAllLastSeenSnapshots() {
		Map<String, Map<String, Long>> result = new HashMap<>();
		synchronized (mqttMonitorByName) {
			for (Map.Entry<String, MQTTMonitor> e : mqttMonitorByName.entrySet()) {
				MQTTMonitor mm = e.getValue();
				if (mm == null) {
					result.put(e.getKey(), Map.of());
					continue;
				}

				try {
					result.put(e.getKey(), mm.getLastSeenSnapshot());
				} catch (Throwable t) {
					result.put(e.getKey(), Map.of());
				}
			}
		}
		return result;
	}

	/**
	 * Return snapshot of active publisher signatures across all monitors
	 * (monitorName -> set of signatures)
	 */
	public static Map<String, java.util.Set<String>> getAllActivePublisherSignatures() {
		Map<String, java.util.Set<String>> result = new HashMap<>();
		synchronized (mqttMonitorByName) {
			for (Map.Entry<String, MQTTMonitor> e : mqttMonitorByName.entrySet()) {
				MQTTMonitor mm = e.getValue();
				if (mm == null) {
					result.put(e.getKey(), java.util.Set.of());
					continue;
				}

				try {
					result.put(e.getKey(), mm.getActivePublisherSignatures());
				} catch (Throwable t) {
					result.put(e.getKey(), java.util.Set.of());
				}
			}
		}
		return result;
	}

	/**
	 * Return active client ids snapshot for all monitors (monitorName -> set of
	 * client ids)
	 */
	public static Map<String, java.util.Set<String>> getAllActiveClientIds() {
		Map<String, java.util.Set<String>> result = new HashMap<>();
		synchronized (mqttMonitorByName) {
			for (Map.Entry<String, MQTTMonitor> e : mqttMonitorByName.entrySet()) {
				MQTTMonitor mm = e.getValue();
				if (mm == null) {
					result.put(e.getKey(), java.util.Set.of());
					continue;
				}
				try {
					result.put(e.getKey(), mm.getActiveClientIds());
				} catch (Throwable t) {
					result.put(e.getKey(), java.util.Set.of());
				}
			}
		}
		return result;
	}

	public static void publishGlobalConfig() {
		for (FieldOfPlay fop : OwlcmsFactory.getFOPs()) {
			MQTTMonitor mm = fop.getMqttMonitor();
			if (mm != null) {
				mm.publishMqttConfig();
				return;
			}
		}
	}

	public void publishMqttConfig() {
		// syncFOPs() deletes FOPs whose platform is missing from the database. During an
		// import the database is in a partial state, so skip entirely to avoid destroying
		// live FOPs and unregistering their event buses.
		if (OwlcmsFactory.isImportInProgress()) {
			return;
		}
		PlatformRepository.syncFOPs();
		if (this.fop == null) {
			return;
		}
		publishMqttConfig("owlcms/fop/config");
	}

	protected void publish(String topic, MqttMessage message) throws MqttException, MqttPersistenceException {
		// return silently during import; MQTT must not block on the initialization latch
		if (OwlcmsFactory.isImportInProgress()) {
			return;
		}
		boolean connectedBeforePublish = isConnected();
		try {
			this.client.publish(topic, message);
		} catch (MqttException e) {
			if (connectedBeforePublish) {
				throw e;
			}
			logger./**/warn("{}MQTT publish failed while disconnected topic={}: {}",
			        FieldOfPlay.getLoggingName(getFop()), topic, e.getMessage());
		}
	}

	private void publishSimulator(String topic, MqttMessage message) throws MqttException, MqttPersistenceException {
		if (OwlcmsFactory.isImportInProgress()) {
			return;
		}
		getSimulatorClient().publish(topic, message);
	}

	private synchronized MqttAsyncClient getSimulatorClient() throws MqttException {
		if (this.simulatorClient == null || !this.simulatorClient.isConnected()) {
			String clientId = buildMqttClientId(this.getFop().getName(), true, startupTime());
			this.simulatorClient = createMQTTClient(this.getFop(), clientId);
			MqttConnectOptions connOpts = setUpConnectionOptions(this.userName, this.password);
			this.simulatorClient.connect(connOpts).waitForCompletion();
		}
		return this.simulatorClient;
	}

	public void publishRefDecision(int i, boolean goodLift) throws MqttPersistenceException, MqttException {
		// 0 is the announcer decision, bump by 1.
		String message = Integer.toString(i + 1) + " " + (goodLift ? "good" : "bad");
		publishSimulator("owlcms/refbox/decision/" + this.getFop().getName(),
				new MqttMessage(message.getBytes(StandardCharsets.UTF_8)));
	}

	@SuppressWarnings("unused")
	/*
	 * used to republish a clock start event with information that the triggering
	 * device doesn't have.
	 */
	public void publishStartAthleteTimer(UIEvent.StartTime e) {
		try {
			Integer timeRemaining = e.getTimeRemaining();
			Athlete currentAthlete = getFop().getCurAthlete();
			int attemptNumber = currentAthlete.getAttemptNumber();
			LiftDefinition.Stage liftType = currentAthlete.getAttemptsDone() >= 3 ? LiftDefinition.Stage.CLEANJERK
					: LiftDefinition.Stage.SNATCH;

			if (currentAthlete != null) {
				Map<String, Object> payload = new TreeMap<>();
				// the replay files are named after the registration name, the replay screens show the display name
				payload.put("athleteName", currentAthlete.getFullName());
				payload.put("displayName", currentAthlete.getDisplayFullName());
				payload.put("liftType", liftType.toString());
				payload.put("attemptNumber", attemptNumber);
				payload.put("session", getFop().getGroup().getName());

				String json;
				try {
					json = new ObjectMapper().writeValueAsString(payload);
				} catch (JacksonException ex) {
					json = "";
				}
				publish("owlcms/fop/start/" + this.getFop().getName(),
						new MqttMessage((json + " " + timeRemaining).getBytes(StandardCharsets.UTF_8)));
			} else {
				// can't happen. parsers should ignore if less than 2 parts
				publish("owlcms/fop/start/" + this.getFop().getName(),
						new MqttMessage("{}".getBytes(StandardCharsets.UTF_8)));
			}
		} catch (MqttPersistenceException e1) {
			logger.error("cannot publish start athlete timer: {}", LoggerUtils.exceptionMessage(e1));
		} catch (MqttException e1) {
			logger.error("cannot publish start athlete timer: {}", LoggerUtils.exceptionMessage(e1));
		}
	}

	/**
	 * Assign a connection descriptor when a publish is observed at the broker.
	 * If the publishing connection id does NOT start with 'mqtt', the descriptor is
	 * the connection id as-is.
	 * If the publishing connection id starts with 'mqtt', override descriptor using
	 * the topic:
	 * descriptor = "<platform> <device>" where device is the second topic segment
	 * and platform is the last segment.
	 */
	public static void assignDescriptorForPublish(String topic, String publishingClientId) {
		// delegate to intercept handlers which own the global state
		if (publishingClientId == null || publishingClientId.isBlank())
			return;
		// let the intercept handlers decide based on their own helpers
		try {
			MQTTInterceptHandlers.putDescriptor(publishingClientId,
					MQTTMonitor.buildDescriptorFromPublish(topic, publishingClientId));
			MQTTInterceptHandlers.putLastSeen(publishingClientId, System.currentTimeMillis());
		} catch (Throwable t) {
			// swallow to avoid affecting broker processing
		}
	}

	private static String buildDescriptorFromPublish(String topic, String publishingClientId) {
		try {
			if (publishingClientId == null || publishingClientId.isBlank())
				return null;
			// Do not assign descriptors for server-originated client IDs (contain
			// '_owlcms_')
			if (MQTTInterceptHandlers.isServerClientId(publishingClientId))
				return null;
			// Keep config descriptors when the publishing connection is an MQTT-generated
			// id
			// (i.e. starts with 'mqtt' or other generic prefixes). Only ignore config ids
			// when they are NOT generic (non-mqtt) connections.
			if (MQTTInterceptHandlers.isConfigClientId(publishingClientId)
					&& !MQTTInterceptHandlers.isGenericClientId(publishingClientId))
				return null;
			// If this is a generic MQTT client (e.g. mqttjs_* or a_f_*), default to a
			// stable
			// generic descriptor 'mqtt'. Allow topic-derived descriptors to override this
			// except when the topic represents the special 'owlcms/config' channel.
			if (MQTTInterceptHandlers.isGenericClientId(publishingClientId)) {
				if (topic == null || topic.isBlank()) {
					logger.trace("Assigned descriptor='mqtt' to publishing clientId='{}' (no topic)",
							publishingClientId);
					return "mqtt";
				}
				String[] genericParts = topic.split("/");
				if (genericParts.length >= 2) {
					// If topic is just 'owlcms/config' do NOT let 'config' override the 'mqtt'
					// descriptor
					if (genericParts.length == 2 && "owlcms".equals(genericParts[0])
							&& "config".equals(genericParts[1])) {
						logger.trace(
								"Assigned descriptor='mqtt' to publishing clientId='{}' (topic='{}' - config suppressed)",
								publishingClientId, topic);
						return "mqtt";
					}
					// Otherwise attempt to derive a meaningful descriptor from topic and use it
					String device = genericParts.length >= 2 ? genericParts[1] : null;
					String platform = genericParts.length >= 1 ? genericParts[genericParts.length - 1] : null;
					if (device != null && !device.isBlank()) {
						String finalDesc = (platform != null && platform.equals(device)) ? device
								: (platform != null ? platform + " " + device : device);
						logger.trace(
								"Assigned descriptor='{}' to publishing clientId='{}' from topic='{}' (overrode mqtt)",
								finalDesc, publishingClientId, topic);
						return finalDesc;
					}
				}
				// Fallback: keep the generic 'mqtt' descriptor
				logger.debug(
						"Assigned descriptor='mqtt' to publishing clientId='{}' (topic='{}' - no better descriptor)",
						publishingClientId, topic);
				return "mqtt";
			}
			if (topic == null || topic.isBlank())
				return null;
			// The special topic 'owlcms/config' must never override an existing descriptor
			if ("owlcms/config".equals(topic)) {
				logger.trace("Topic 'owlcms/config' detected - will not override descriptor for clientId='{}'",
						publishingClientId);
				return null;
			}
			String[] parts = topic.split("/");
			// Do not derive descriptors from 'owlcms/fop/...' or 'owlcms/led/...' topics
			if (parts.length >= 2 && ("fop".equals(parts[1]) || "led".equals(parts[1]))) {
				logger.debug("Topic '{}' is fop/led - will not derive descriptor for clientId='{}'", topic,
						publishingClientId);
				return null;
			}
			if (parts.length < 2)
				return null;
			// If topic is just 'owlcms/config' produce a clearer descriptor 'config'
			if (parts.length == 2 && "owlcms".equals(parts[0]) && "config".equals(parts[1])) {
				logger.trace("Assigned descriptor='config' to publishing clientId='{}' from topic='{}'",
						publishingClientId, topic);
				return "config";
			}
			String device = parts.length >= 2 ? parts[1] : null;
			String platform = parts.length >= 1 ? parts[parts.length - 1] : null;
			if (device == null || device.isBlank())
				return null;
			// Avoid returning duplicate "config config" when device==platform=="config"
			String finalDesc;
			if (platform != null && platform.equals(device)) {
				finalDesc = device;
			} else {
				finalDesc = (platform != null ? platform + " " + device : device);
			}
			logger.trace("Assigned descriptor='{}' to publishing clientId='{}' from topic='{}'", finalDesc,
					publishingClientId, topic);
			return finalDesc;
		} catch (Throwable t) {
			return null;
		}
	}

	/*
	 * used to republish a clock stop event with information that the triggering
	 * device doesn't have.
	 */
	public void publishStopAthleteTimer(UIEvent.StopTime s) {
		Integer timeRemaining = s.getTimeRemaining();
		try {
			publish("owlcms/fop/stop/" + this.getFop().getName(),
					new MqttMessage(("" + timeRemaining).getBytes(StandardCharsets.UTF_8)));
		} catch (MqttPersistenceException e1) {
			logger.error("cannot publish stop athlete timer: {}", LoggerUtils.exceptionMessage(e1));
		} catch (MqttException e1) {
			logger.error("cannot publish stop athlete timer: {}", LoggerUtils.exceptionMessage(e1));
		}
	}

	public void simulateStartAthleteTimer() throws MqttPersistenceException, MqttException {
		Athlete currentAthlete = getFop().getCurAthlete();
		Group group = getFop().getGroup();

		if (currentAthlete != null && group != null) {
			int attemptNumber = currentAthlete.getAttemptNumber();
			LiftDefinition.Stage liftType = currentAthlete.getAttemptsDone() >= 3 ? LiftDefinition.Stage.CLEANJERK
					: LiftDefinition.Stage.SNATCH;

			Map<String, Object> payload = new TreeMap<>();
			payload.put("athleteName", currentAthlete.getFullName());
			payload.put("displayName", currentAthlete.getDisplayFullName());
			payload.put("liftType", liftType.toString());
			payload.put("attemptNumber", attemptNumber);
			payload.put("session", group.getName());

			String json;
			try {
				json = new ObjectMapper().writeValueAsString(payload);
			} catch (JacksonException e) {
				json = "";
			}
			publishSimulator("owlcms/clock/" + this.getFop().getName(),
					new MqttMessage(("start " + json).getBytes(StandardCharsets.UTF_8)));
		} else {
			// curAthlete/group transiently null during a state transition (e.g. while a
			// concurrent screen is reloading the group). Still start the clock; the
			// payload is only informational.
			publishSimulator("owlcms/clock/" + this.getFop().getName(),
					new MqttMessage("start".getBytes(StandardCharsets.UTF_8)));
		}
	}

	public void simulateStopAthleteTimer() throws MqttPersistenceException, MqttException {
		publishSimulator("owlcms/clock/" + this.getFop().getName(),
				new MqttMessage("stop".getBytes(StandardCharsets.UTF_8)));
	}

	public void testDownSignal() throws MqttPersistenceException, MqttException {
		try {
			this.publishMqttTimeRemainingSeconds(Competition.athleteTimerInitialWarning / 1000);
			Thread.sleep(1000);
			this.publishMqttTimeRemainingSeconds(Competition.athleteTimerFinalWarning / 1000);
			Thread.sleep(1000);
			this.publishMqttTimeRemainingSeconds(0);
			Thread.sleep(1000);
			this.publishMqttDownSignal();
		} catch (InterruptedException | MqttException e) {
			LoggerUtils.logError(logger, e);
		}

	}

	public void setFop(FieldOfPlay fop) {
		this.fop = fop;
		// logger.debug("MQTTMonitor setFop {} {} {}\n{}", fop.getName(),
		// System.identityHashCode(fop), System.identityHashCode(this),
		// LoggerUtils.stackTrace());
	}

	@Subscribe
	public void slaveBreakStart(UIEvent.BreakStarted e) {
		// logger.debug("mqtt slaveBreakStart {} {}",e, e.getBreakType());
		if (!e.isDisplayToggle()) {
			boolean indefinite = e.isIndefinite();
			String action = (!indefinite && Boolean.TRUE.equals(e.getPaused())) ? "breakSetTime" : "breakStart";
			publishMqttBreakClock(action, e.getBreakType(), indefinite, e.getTimeRemaining());
		}
		if (e.getBreakType() != BreakType.JURY && e.getBreakType() != BreakType.CHALLENGE) {
			try {
				publishMqttBreak(e);
			} catch (MqttException e1) {
			}
		}
	}

	@Subscribe
	public void slaveBreakSet(UIEvent.BreakSetTime e) {
		Integer millis;
		if (e.isIndefinite()) {
			millis = null;
		} else if (e.getEnd() != null) {
			millis = (int) LocalDateTime.now().until(e.getEnd(), ChronoUnit.MILLIS);
		} else {
			millis = e.getTimeRemaining();
		}
		publishMqttBreakClock("breakSetTime", e.getBreakType(), e.isIndefinite(), millis);
	}

	@Subscribe
	public void slaveBreakPaused(UIEvent.BreakPaused e) {
		if (!e.isDisplayToggle()) {
			publishMqttBreakClock("breakStop", e.getBreakType(), e.isIndefinite(), e.getTimeRemaining());
		}
	}

	@Subscribe
	public void slaveBreakDone(UIEvent.BreakDone e) {
		publishMqttBreakClock("breakStop", e.getBreakType(), false, 0);
	}

	@Subscribe
	public void slaveJuryNotification(UIEvent.JuryNotification e) {
		JuryDeliberationEventType type = e.getDeliberationEventType();
		FieldOfPlay eventFop = e.getFop();
		if (e.isRelabel()) {
			// Deliberation pressed during a Challenge, or the reverse: the lights on the jury box do not change
			return;
		}
		if ((type == JuryDeliberationEventType.START_DELIBERATION || type == JuryDeliberationEventType.CHALLENGE)
		        && eventFop != null && eventFop.getPanelReviewInitialVotes() != null) {
			// four-member jury review: the Phase A decisions stay on the jury box until the Chair calls for
			// votes (resetDecisions); the devices clear their jury lights on juryDeliberation/challenge.
			return;
		}
		if (type == JuryDeliberationEventType.START_DELIBERATION) {
			try {
				publishMqttJuryDeliberation();
			} catch (MqttException e1) {
			}
		} else if (type == JuryDeliberationEventType.CHALLENGE) {
			try {
				publishMqttChallenge();
			} catch (MqttException e1) {
			}
		}
	}

	@Subscribe
	public void slaveCeremonyDone(UIEvent.CeremonyDone e) {
		try {
			publishMqttCeremony(e, false);
		} catch (MqttException e1) {
			logger.error(e1.toString());
		}
	}

	@Subscribe
	public void slaveCeremonyStarted(UIEvent.CeremonyStarted e) {
		try {
			publishMqttCeremony(e, true);
		} catch (MqttException e1) {
			logger.error(e1.toString());
		}
	}

	/**
	 * A display or console has triggered the down signal (e.g. keypad connected to
	 * a laptop) and down signal post connected via MQTT.
	 *
	 * @param d
	 */
	@Subscribe
	public void slaveDownSignal(UIEvent.DownSignal d) {
		try {
			publishMqttDownSignal();
		} catch (MqttException e) {
			logger./**/warn("{}MQTT down signal publish failed: {}", FieldOfPlay.getLoggingName(getFop()), e.getMessage());
		}
	}

	@Subscribe
	public void slaveGroupDone(UIEvent.GroupDone e) {
		try {
			publishMqttGroupDone(e);
			publishMqttPlaywrightDoneIfAllGroupsDone(e);
		} catch (MqttException e1) {
			logger.error(e1.toString());
		}
	}

	@Subscribe
	public void slaveJuryDecision(FOPEvent.JuryDecision jd) {
		logger.debug("MQTT monitor received FOPEvent {}", jd.getClass().getSimpleName());
	}

	@Subscribe
	public void slaveJuryUpdate(UIEvent.JuryUpdate e) {
		if (e.getCollective() == null) {
			// individual decision hidden
			publishMqttJuryMemberDecision(e.getJuryMemberUpdated());
		} else {
			Boolean[] decisions = e.getJuryMemberDecision();
			int nbDecisions = 0;
			for (int i = 0; i < e.getJurySize(); i++) {
				nbDecisions += (decisions[i] != null ? 1 : 0);
			}
			if (nbDecisions == e.getJurySize()) {
				publishMqttJuryReveal(nbDecisions, decisions);
			}
		}
	}

	@Subscribe
	public void slaveLiftingOrderUpdated(UIEvent.LiftingOrderUpdated e) {
		try {
			publishMqttLiftingOrderUpdated();
		} catch (MqttException e1) {
		}
	}

	@Subscribe
	public void slaveRefereeDecision(UIEvent.Decision e) {
		logger.trace("slaveRefereeDecision");
		// the deliberation is about the last athlete judged, not on the current
		// athlete.
		this.callback.setAthleteUnderReview(e.getAthlete());
		publishMqttRefereeDecision(e.ref1, e.ref2, e.ref3);
	}

	@Subscribe
	public void slaveRefereeUpdate(UIEvent.RefereeUpdate e) {
		// the deliberation is about the last athlete judged, not on the current
		// athlete.
		this.callback.setAthleteUnderReview(e.getAthlete());
		publishMqttRefereeUpdates(e.ref1, e.ref2, e.ref3, e.ref1Time, e.ref2Time, e.ref3Time);
	}

	@Subscribe
	public void slaveResetOnNewClock(UIEvent.ResetOnNewClock e) {
		// we switched lifter, or we switched attempt. reset the decisions.
		this.prevRefereeTimeStamp = 0L;
		publishMqttResetAllDecisions();
	}

	@Subscribe
	public void slaveJuryDisplayReset(UIEvent.JuryDisplayReset e) {
		publishMqttResetAllDecisions();
	}

	@Subscribe
	public void slaveStartLifting(UIEvent.StartLifting e) {
		try {
			publishMqttStartLifting();
		} catch (MqttException e1) {
		}
	}

	@Subscribe
	public void slaveSummonRef(UIEvent.SummonRef e) {
		// e.ref is 1..3 for a single referee, 0 for all, 4 for the technical controller
		int ref = e.ref;

		publishMqttSummonRef(ref);
	}

	/**
	 * Review vote (seven-person panel or jury vote). For a new vote (ref 0): reset the boxes so that boxes that lock
	 * after voting are re-armed (this also clears the referee and jury lights on the jury box). Seven-person panel:
	 * buzz all referees with the summon signal. Jury vote: the jury box shows the referees' decision on the lift again
	 * (only the jury lights are cleared, as before version 69). For a re-call: buzz that referee only.
	 */
	@Subscribe
	public void slavePanelVoteCalled(UIEvent.PanelVoteCalled e) {
		if (e.getRef() == 0) {
			publishMqttResetAllDecisions();
			if (e.getFop() != null && e.getFop().isPanelProcedure()) {
				publishMqttSummonRef(0);
			} else if (e.getFop() != null) {
				Boolean[] refs = e.getFop().getReviewedLiftRefereeDecision();
				for (int i = 0; refs != null && i < Math.min(refs.length, AdjudicationPanel.NB_REFEREES); i++) {
					if (refs[i] != null) {
						publishMqttRefereeLight(i + 1, refs[i] ? "good" : "bad");
					}
				}
			}
		} else if (e.getFop() != null && e.getFop().isPanelProcedure()) {
			publishMqttSummonRef(e.getRef());
		}
	}

	@Subscribe
	public void slavePanelVoteUpdate(UIEvent.PanelVoteUpdate e) {
		FieldOfPlay eventFop = e.getFop();
		Integer refereeUpdated = e.getRefereeUpdated();
		if (eventFop != null && eventFop.isPanelProcedure() && e.isOpen() && refereeUpdated != null) {
			publishMqttRefereeLight(refereeUpdated + 1, "hidden");
		}
		if (eventFop != null && eventFop.hasJuryReviewVote() && e.isComplete() && !e.isPublicReveal()) {
			Boolean[] votes = e.getVotes();
			for (int i = 0; i < AdjudicationPanel.NB_REFEREES; i++) {
				publishMqttRefereeLight(i + 1, Boolean.TRUE.equals(votes[i]) ? "good" : "bad");
			}
		}
	}

	@Subscribe
	public void slaveBreakTimeRemainingSeconds(UIEvent.BreakTimeRemainingSeconds e) {
		int secondsRemaining = e.getSecondsRemaining();
		publishMqttBreakTimeRemainingSeconds(secondsRemaining);
	}

	@Subscribe
	public void slaveTimeRemainingSeconds(UIEvent.TimeRemainingSeconds e) {
		int secondsRemaining = e.getSecondsRemaining();
		publishMqttTimeRemainingSeconds(secondsRemaining);
	}

	@Subscribe
	public void slaveTimeSet(UIEvent.SetTime e) {
		publishSetAthleteTimer(e);
	}

	@Subscribe
	public void slaveTimeStarted(UIEvent.StartTime e) {
		publishStartAthleteTimer(e);
	}

	@Subscribe
	public void slaveTimeStopped(UIEvent.StopTime e) {
		publishStopAthleteTimer(e);
	}

	@Subscribe
	public void slaveWakeUpRef(UIEvent.WakeUpRef e) {
		// e.ref is 1..3
		// logger.debug("slaveWakeUp {}", e.on);
		int ref = e.ref;
		publishMqttWakeUpRef(ref, e.on);
	}

	@Override
	public void start() {
		// this.setFop(this.getFop());
		// explicitly use the generic subscriber overload (not a Vaadin Component)
		this.uiEventBusRegisterNoUI((Object) this, this.getFop());
		this.getFop().getFopEventBus().register(this);
		enableReconnect();

		try {
			logger.info("{}starting MQTT monitoring for {}", FieldOfPlay.getLoggingName(this.getFop()),
					System.identityHashCode(this));
			String paramMqttServer = Config.getCurrent().getParamMqttServer();
			if (Config.getCurrent().getParamMqttInternal() || (paramMqttServer != null && !paramMqttServer.isBlank())) {
				this.client = createMQTTClient(this.getFop());
				connectionLoop(this.client);
			} else {
				logger.info("no MQTT server configured, skipping");
			}
		} catch (MqttException e) {
			logger.error("cannot initialize MQTT: {}", LoggerUtils.stackTrace(e));
		}
	}

	@Override
	public void unregister() {
		// we do nothing. We now have exactly one MQTTMonitor per platform name
		// and we reuse it if we ever recreate the field of play
	}

	private void connectionLoop(MqttAsyncClient mqttAsyncClient) {
		while (!mqttAsyncClient.isConnected() && isReconnectEnabled()) {
			try {
				// doConnect will generate a new client Id, and wait for completion
				// client.reconnect() and automaticReconnection do not work as I expect.
				doConnect();
			} catch (MqttException me) {
				if (me.getReasonCode() == MqttException.REASON_CODE_CLIENT_CONNECTED) {
					try {
						doConnect();
					} catch (MqttException e) {
						e.printStackTrace();
					}
				}
			} catch (Exception e1) {
				Main.getStartupLogger().error("{}MQTT refereeing device server: {}",
						FieldOfPlay.getLoggingName(this.getFop()),
						e1.getCause() != null ? e1.getCause().getMessage() : e1);
				logger.error("{}MQTT refereeing device server: {}", FieldOfPlay.getLoggingName(this.getFop()),
						e1.getCause() != null ? e1.getCause().getMessage() : e1);
				break;
			}
			sleep(1000);
		}
	}

	private void doConnect() throws MqttSecurityException, MqttException {
		Config curConfig = Config.getCurrent();
		boolean external = false;
		if (curConfig.getParamMqttServer() != null && !Config.getCurrent().getParamMqttServer().isBlank()) {
			external = true;
			Config current2 = Config.getCurrent();
			this.userName = current2.getParamMqttUserName();
			Config current3 = Config.getCurrent();
			this.password = current3.getParamMqttPassword();
		} else {
			Config current4 = Config.getCurrent();
			if (current4.getParamMqttInternal()) {
				Config current5 = Config.getCurrent();
				this.userName = current5.getParamMqttUserName();
				this.password = Main.mqttInternalSecret;
			}
		}
		MqttConnectOptions connOpts = setupMQTTClient(this.userName, this.password);
		this.client.connect(connOpts).waitForCompletion();

		publishMqttLedOnOff();
		logger.info("{}connected to {} MQTT broker {}",
				FieldOfPlay.getLoggingName(this.fop),
				(external ? "external" : "embedded"),
				this.client.getCurrentServerURI());

		this.client.subscribe(this.callback.deprecatedDecisionTopicName, 0);
		this.client.subscribe(this.callback.decisionTopicName, 0);
		this.client.subscribe(this.callback.downEmittedTopicName, 0);
		this.client.subscribe(this.callback.juryBreakTopicName, 0);
		this.client.subscribe(this.callback.juryMemberDecisionTopicName, 0);
		this.client.subscribe(this.callback.juryDecisionTopicName, 0);
		this.client.subscribe(this.callback.jurySummonTopicName, 0);
		this.client.subscribe(this.callback.clockTopicName, 0);
		this.client.subscribe(this.callback.testTopicName, 0);
		this.client.subscribe(this.callback.configTopicName, 0);
		// subscribe to broker $SYS topics to detect client connections when available
		try {
			this.client.subscribe("$SYS/#", 0);
		} catch (MqttException me) {
			logger.debug("{}could not subscribe to $SYS topics: {}", FieldOfPlay.getLoggingName(this.getFop()),
					me.getMessage());
		}
	}

	private void doPublishMQTTSummon(int ref) throws MqttException, MqttPersistenceException {
		String topic = "owlcms/fop/summon/" + this.getFop().getName();
		publish(topic, new MqttMessage(Integer.toString(ref).getBytes(StandardCharsets.UTF_8)));
		String deprecatedTopic = "owlcms/summon/" + this.getFop().getName() + "/" + ref;
		publish(deprecatedTopic, new MqttMessage(("on").getBytes(StandardCharsets.UTF_8)));
	}

	@SuppressWarnings("unused")
	private String getMonitoredFopName() {
		return this.monitoredFopName;
	}

	private void publishMqttBreak(BreakStarted e) throws MqttPersistenceException, MqttException {
		try {
			publish("owlcms/fop/break/" + this.getFop().getName(),
					new MqttMessage(e.getBreakType().name().getBytes(StandardCharsets.UTF_8)));
		} catch (Exception e1) {
			logger.error("mqttBreak event error - {}", e.getTrace());
		}
	}

	private void publishMqttCeremony(UIEvent e, boolean b) throws MqttPersistenceException, MqttException {
		String topic = "owlcms/fop/ceremony/" + this.getFop().getName();
		try {
			CeremonyType ceremonyType;
			if (e instanceof UIEvent.CeremonyStarted) {
				ceremonyType = ((UIEvent.CeremonyStarted) e).getCeremonyType();
			} else {
				ceremonyType = ((UIEvent.CeremonyDone) e).getCeremonyType();
			}
			publish(
					topic,
					new MqttMessage(
							(ceremonyType.name() + " " + (e instanceof UIEvent.CeremonyStarted ? "start" : "stop"))
									.getBytes("UTF-8")));
		} catch (UnsupportedEncodingException e1) {
		}
	}

	private void publishMqttChallenge() throws MqttPersistenceException, MqttException {
		String topic = "owlcms/fop/challenge/" + this.getFop().getName();
		publish(topic, new MqttMessage());
	}

	private void publishMqttConfig(String topic) {
		Map<String, Object> payload = new TreeMap<>();
		Collection<FieldOfPlay> fops = OwlcmsFactory.getFOPs();
		if (fops != null && fops.isEmpty()) {
			// there is always a default Fop unless we get the message prematurely
			// when are not fully initialized
			return;
		}
		List<FieldOfPlay> orderedFops = fops != null
				? fops.stream().sorted(Comparator.comparing(FieldOfPlay::getPlatform)).toList()
				: List.of();
		List<String> platforms = orderedFops.stream().map(f -> f.getPlatform().getName())
				.collect(Collectors.toList());
		List<Map<String, Object>> platformInfo = new ArrayList<>();
		for (FieldOfPlay f : orderedFops) {
			Map<String, Object> info = new LinkedHashMap<>();
			info.put("name", f.getPlatform().getName());
			info.put("jurySize", f.getJurySize());
			platformInfo.add(info);
		}
		// "platforms" is kept for older devices; "platformInfo" carries the exact per-platform jury sizes
		payload.put("platforms", platforms);
		payload.put("platformInfo", platformInfo);
		payload.put("version", StartupUtils.getVersion());
		// upper bound for every platform: devices can set up that many jury stations
		payload.put("jurySize", Competition.getCurrent().getEffectiveJurySize());
		try {
			String json = new ObjectMapper().writeValueAsString(payload);
			logger.trace("{}MQTT device configuration sent: platforms {}, jury size {}",
					FieldOfPlay.getLoggingName(this.getFop()), platforms, payload.get("jurySize"));
			logger.trace("{}{} MQTT Config: {}", FieldOfPlay.getLoggingName(this.getFop()),
					System.identityHashCode(this), json);
			logger.trace("Publishing MQTT config to topic '{}' with payload: {}", topic, json);
			publish(topic, new MqttMessage(json.getBytes(StandardCharsets.UTF_8)));
			logger.trace("Successfully published MQTT config to topic '{}'", topic);
		} catch (JacksonException | MqttException e) {
			logger.error("Error publishing MQTT config to topic {}", topic, e);
		}
	}

	private void publishMqttDownSignal() throws MqttException, MqttPersistenceException {
		logger.debug("{}MQTT down", FieldOfPlay.getLoggingName(this.getFop()));
		String topic = "owlcms/fop/down/" + this.getFop().getName();
		publish(topic, new MqttMessage());
	}

	private void publishMqttGroupDone(GroupDone e) throws MqttPersistenceException, MqttException {
		publish("owlcms/fop/break/" + this.getFop().getName(),
				new MqttMessage(BreakType.GROUP_DONE.name().getBytes(StandardCharsets.UTF_8)));
	}

	private void publishMqttPlaywrightDoneIfAllGroupsDone(GroupDone e) throws MqttPersistenceException, MqttException {
		if (getFop() == null || this.client == null || !allGroupsDone()) {
			return;
		}
		Group group = e.getGroup();
		Map<String, Object> payload = new TreeMap<>();
		payload.put("group", group == null ? "" : group.getName());
		payload.put("reason", "allGroupsDone");
		payload.put("sequence", e.getSequence());
		try {
			String json = new ObjectMapper().writeValueAsString(payload);
			publish(PLAYWRIGHT_DONE_TOPIC, new MqttMessage(json.getBytes(StandardCharsets.UTF_8)));
		} catch (JacksonException e1) {
			logger.debug("{}MQTT playwright done publish failed", FieldOfPlay.getLoggingName(getFop()), e1);
		}
	}

	private boolean allGroupsDone() {
		List<Group> groups = GroupRepository.findAll();
		return !groups.isEmpty() && groups.stream().allMatch(Group::isDone);
	}

	private void publishMqttJuryDeliberation() throws MqttPersistenceException, MqttException {
		String topic = "owlcms/fop/juryDeliberation/" + this.getFop().getName();
		publish(topic, new MqttMessage());
	}

	private void publishMqttJuryMemberDecision(Integer juryMemberUpdated) {
		String topic = "owlcms/fop/juryMemberDecision/" + this.getFop().getName();
		try {
			String message = Integer.toString(juryMemberUpdated + 1) + " hidden";
			publish(topic, new MqttMessage(message.getBytes(StandardCharsets.UTF_8)));
		} catch (MqttException e) {
		}
	}

	private void publishMqttJuryReveal(int jurySize, Boolean[] juryMemberDecision) {
		String topic = "owlcms/fop/juryMemberDecision/" + this.getFop().getName();
		for (int i = 0; i < jurySize; i++) {
			try {
				String message = Integer.toString(i + 1) + (juryMemberDecision[i] ? " good" : " bad");
				publish(topic, new MqttMessage(message.getBytes(StandardCharsets.UTF_8)));
			} catch (MqttException e) {
			}
		}
	}

	private void publishMqttLedOnOff() throws MqttException, MqttPersistenceException {
		// logger.debug("{}MQTT LedOnOff", fop.getLoggingName());
		String topic = "owlcms/fop/startup/" + this.getFop().getName();
		String deprecatedTopic = "owlcms/led/" + this.getFop().getName();
		publish(topic, new MqttMessage("on".getBytes(StandardCharsets.UTF_8)));
		publish(deprecatedTopic, new MqttMessage("on".getBytes(StandardCharsets.UTF_8)));
		sleep(1000);
		publish(topic, new MqttMessage("off".getBytes(StandardCharsets.UTF_8)));
		publish(deprecatedTopic, new MqttMessage("off".getBytes(StandardCharsets.UTF_8)));
	}

	private void publishMqttLiftingOrderUpdated() throws MqttPersistenceException, MqttException {
		if (getFop() == null) {
			return;
		}
		String topic = "owlcms/fop/liftingOrderUpdated/" + this.getFop().getName();
		publish(topic, new MqttMessage());
	}

	private void publishSetAthleteTimer(UIEvent.SetTime e) {
		if (getFop() == null) {
			return;
		}
		Integer timeRemaining = e.getTimeRemaining();
		if (timeRemaining == null) {
			return;
		}
		try {
			publish("owlcms/fop/setTime/" + this.getFop().getName(),
					new MqttMessage(Integer.toString(timeRemaining).getBytes(StandardCharsets.UTF_8)));
		} catch (MqttException e1) {
			logger.error("cannot publish set athlete timer: {}", LoggerUtils.exceptionMessage(e1));
		}
	}

	private void publishMqttBreakClock(String action, BreakType breakType, boolean indefinite, Integer timeRemaining) {
		if (getFop() == null) {
			return;
		}
		Map<String, Object> payload = new TreeMap<>();
		payload.put("breakType", breakType != null ? breakType.name() : null);
		payload.put("indefinite", indefinite);
		payload.put("timeRemaining", indefinite ? null : timeRemaining);
		try {
			String json = new ObjectMapper().writeValueAsString(payload);
			publish("owlcms/fop/" + action + "/" + this.getFop().getName(),
					new MqttMessage(json.getBytes(StandardCharsets.UTF_8)));
		} catch (JacksonException | MqttException e1) {
			logger.error("cannot publish {}: {}", action, LoggerUtils.exceptionMessage(e1));
		}
	}

	public void publishMqttPlaywrightLiftingOrder(UIEvent.LiftingOrderUpdated e) {
		if (getFop() == null || this.client == null) {
			return;
		}
		if (e.isInBreak()) {
			publishMqttPlaywrightPause(e, "liftingOrderInBreak");
			return;
		}
		Athlete athlete = e.getAthlete();
		Map<String, Object> payload = new TreeMap<>();
		payload.put("athleteName", athlete == null ? "" : athlete.getDisplayFullName());
		payload.put("displayName", athlete == null ? "" : formatPlaywrightDisplayName(athlete));
		payload.put("attempt", athlete == null ? "" : formatPlaywrightAttempt(athlete));
		payload.put("attemptNumber", athlete == null ? null : athlete.getAttemptNumber());
		payload.put("attemptsDone", athlete == null ? null : athlete.getAttemptsDone());
		payload.put("inBreak", e.isInBreak());
		// requestedWeight: the authoritative current requested weight, always present
		// so the watcher can verify the rendered display even when the event was not
		// triggered by a weight change.
		payload.put("requestedWeight", athlete == null ? null : athlete.getNextAttemptRequestedWeight());
		// newWeight: change indicator, only set when the weight changed for this event
		payload.put("newWeight", e.getNewWeight());
		payload.put("sequence", e.getSequence());
		try {
			String json = new ObjectMapper().writeValueAsString(payload);
			publish("owlcms/fop/playwright/currentAthlete/" + this.getFop().getName(),
					new MqttMessage(json.getBytes(StandardCharsets.UTF_8)));
		} catch (JacksonException | MqttException e1) {
			logger.debug("{}MQTT playwright publish failed", FieldOfPlay.getLoggingName(getFop()), e1);
		}
	}

	public void publishMqttPlaywrightPause(UIEvent e, String reason) {
		if (getFop() == null || this.client == null) {
			return;
		}
		Map<String, Object> payload = new TreeMap<>();
		payload.put("reason", reason);
		payload.put("sequence", e.getSequence());
		try {
			String json = new ObjectMapper().writeValueAsString(payload);
			publish("owlcms/fop/playwright/pause/" + this.getFop().getName(),
					new MqttMessage(json.getBytes(StandardCharsets.UTF_8)));
		} catch (JacksonException | MqttException e1) {
			logger.debug("{}MQTT playwright pause publish failed", FieldOfPlay.getLoggingName(getFop()), e1);
		}
	}

	private String formatPlaywrightDisplayName(Athlete athlete) {
		String lastName = athlete.getDisplayLastName() == null ? "" : athlete.getDisplayLastName().toUpperCase();
		String firstName = athlete.getDisplayFirstName() == null ? "" : athlete.getDisplayFirstName();
		Integer startNumber = athlete.getStartNumber();
		String startNumberText = startNumber != null && startNumber > 0 ? startNumber.toString() : "";
		return (lastName + " " + firstName + startNumberText).trim();
	}

	private String formatPlaywrightAttempt(Athlete athlete) {
		String liftName = athlete.getAttemptsDone() >= 3 ? "C&J" : "Snatch";
		return liftName + " #" + athlete.getAttemptNumber();
	}

	private void publishMqttRefereeDecision(Boolean ref1, Boolean ref2, Boolean ref3) {
		boolean decision = false;
		if (ref1 == null || ref2 == null || ref3 == null) {
			if (ref1 != null) {
				decision = ref1;
			} else if (ref2 != null) {
				decision = ref2;
			} else if (ref3 != null) {
				decision = ref3;
			}

		} else {
			decision = (ref1 && ref2) || (ref1 && ref3) || (ref2 && ref3);
		}
		try {
			publish("owlcms/fop/refereesDecision/" + this.getFop().getName(),
					new MqttMessage((decision ? "good" : "bad").getBytes(StandardCharsets.UTF_8)));
		} catch (MqttException e) {
		}
	}

	private void publishMqttRefereeLight(int ref, String state) {
		try {
			publish("owlcms/fop/decision/" + this.getFop().getName(),
			        new MqttMessage((ref + " " + state).getBytes(StandardCharsets.UTF_8)));
		} catch (MqttException e) {
			logger.error("could not publish referee light {} {}", ref, state, e);
		}
	}

	private void publishMqttRefereeUpdates(Boolean ref1, Boolean ref2, Boolean ref3, Long ref1Time, Long ref2Time,
			Long ref3Time) {
		Optional<Long> curRefereeUpdateTimeStamp = Arrays.asList(ref1Time, ref2Time, ref3Time)
				.stream()
				.filter(ts -> {
					return ts != null;
				})
				.max(Long::compare);
		if (curRefereeUpdateTimeStamp.isPresent()
				&& curRefereeUpdateTimeStamp.get() >= this.prevRefereeTimeStamp) {
			logger.trace("{}MQTT publishMqttRefereeUpdates {}({}) {}({}) {}({})",
					FieldOfPlay.getLoggingName(this.getFop()), ref1,
					ref1Time,
					ref2, ref2Time, ref3, ref3Time);
			try {
				if (ref1 != null) {
					publish("owlcms/fop/decision/" + this.getFop().getName(),
							new MqttMessage((1 + " " + (ref1 ? "good" : "bad")).getBytes(StandardCharsets.UTF_8)));
				}
				if (ref2 != null) {
					publish("owlcms/fop/decision/" + this.getFop().getName(),
							new MqttMessage((2 + " " + (ref2 ? "good" : "bad")).getBytes(StandardCharsets.UTF_8)));
				}
				if (ref3 != null) {
					publish("owlcms/fop/decision/" + this.getFop().getName(),
							new MqttMessage((3 + " " + (ref3 ? "good" : "bad")).getBytes(StandardCharsets.UTF_8)));
				}
			} catch (MqttException e1) {
			}
		} else {
			logger.debug("{}MQTT skipping out-of-date publishMqttRefereeUpdates {}({}) {}({}) {}({})",
					FieldOfPlay.getLoggingName(this.getFop()), ref1, ref1Time,
					ref2, ref2Time, ref3, ref3Time);
		}
		this.prevRefereeTimeStamp = curRefereeUpdateTimeStamp.isPresent() ? curRefereeUpdateTimeStamp.get() : 0L;
	}

	private void publishMqttResetAllDecisions() {
		// logger.debug("{}MQTT resetDecisions",
		// FieldOfPlay.getLoggingName(this.getFop()));
		try {
			publish("owlcms/fop/resetDecisions/" + this.getFop().getName(),
					new MqttMessage("reset".getBytes(StandardCharsets.UTF_8)));
		} catch (MqttException e1) {

		}
	}

	private void publishMqttStartLifting() throws MqttPersistenceException, MqttException {
		String topic = "owlcms/fop/startLifting/" + this.getFop().getName();
		publish(topic, new MqttMessage());
	}

	private void publishMqttSummonRef(int ref) {
		logger.debug("{}MQTT summon {}", FieldOfPlay.getLoggingName(this.getFop()), ref);
		try {
			if (ref > 0 && ref <= 4) {
				doPublishMQTTSummon(ref);
			} else if (ref == 0) {
				// 0 = all referees
				for (int i = 1; i <= 3; i++) {
					doPublishMQTTSummon(i);
				}
			}
		} catch (MqttException e1) {
			logger.error("could not publish summon {}", e1.getCause());
		}
	}

	private void publishMqttTimeRemainingSeconds(int secondsRemaining) {
		logger.debug("{}MQTT timeRemaining {}", FieldOfPlay.getLoggingName(this.getFop()), secondsRemaining);
		try {
			publish("owlcms/fop/timeRemaining/" + this.getFop().getName(),
					new MqttMessage(Integer.toString(secondsRemaining).getBytes(StandardCharsets.UTF_8)));
		} catch (MqttException e1) {
			logger.error("could not publish timeRemaining {}", e1.getCause());
		}
	}

	private void publishMqttBreakTimeRemainingSeconds(int secondsRemaining) {
		logger.debug("{}MQTT breakTimeRemaining {}", FieldOfPlay.getLoggingName(this.getFop()), secondsRemaining);
		try {
			publish("owlcms/fop/breakTimeRemaining/" + this.getFop().getName(),
					new MqttMessage(Integer.toString(secondsRemaining).getBytes(StandardCharsets.UTF_8)));
		} catch (MqttException e1) {
			logger.error("could not publish breakTimeRemaining {}", e1.getCause());
		}
	}

	private void publishMqttWakeUpRef(int ref, boolean on) {
		logger.debug("{}MQTT decisionRequest {} {}", FieldOfPlay.getLoggingName(this.getFop()), ref, on);
		try {
			FOPState state = this.getFop().getState();
			if (state != FOPState.DOWN_SIGNAL_VISIBLE
					&& state != FOPState.TIME_RUNNING
					&& state != FOPState.TIME_STOPPED) {
				// boundary condition where the wait thread to remind referee is not cancelled
				// in time; should not happen, this is defensive.
				return;
			}
			String topic = "owlcms/fop/decisionRequest/" + this.getFop().getName();
			if (on) {
				publish(topic, new MqttMessage(Integer.toString(ref).getBytes(StandardCharsets.UTF_8)));
			} else {
				// off is not sent in modern mode.
			}

			// Legacy : specific referee is added at the end of the topic.
			String deprecatedTopic = "owlcms/decisionRequest/" + this.getFop().getName() + "/" + ref;
			if (on) {
				publish(deprecatedTopic,
						new MqttMessage(("on").getBytes(StandardCharsets.UTF_8)));
			} else {
				publish(deprecatedTopic,
						new MqttMessage(("off").getBytes(StandardCharsets.UTF_8)));
			}
		} catch (MqttException e1) {
			logger.error("could not publish decisionRequest {}", e1.getCause());
		}
	}

	private void setMonitoredFopName(String monitorName) {
		this.monitoredFopName = monitorName;
	}

	private MqttConnectOptions setUpConnectionOptions(String username, String password) {
		MqttConnectOptions connOpts = new MqttConnectOptions();
		connOpts.setCleanSession(true);
		// Only set username/password when they are explicitly provided and non-blank.
		// Passing empty strings previously caused the client to attempt authentication
		// with an empty credential which may be rejected by some brokers (e.g.
		// Moquette)
		// or produce unexpected behavior. Treat blank as not-configured.
		if (username != null && !username.isBlank()) {
			connOpts.setUserName(username);
		}
		if (password != null && !password.isBlank()) {
			connOpts.setPassword(password.toCharArray());
		}
		connOpts.setCleanSession(true);
		// connOpts.setAutomaticReconnect(true);
		return connOpts;
	}

	private MqttConnectOptions setupMQTTClient(String userName, String password) {
		MqttConnectOptions connOpts = setUpConnectionOptions(userName != null ? userName : "",
				password != null ? password : "");
		this.callback = new MQTTCallback();
		this.client.setCallback(this.callback);
		return connOpts;
	}

	private void sleep(int ms) {
		try {
			Thread.sleep(ms);
		} catch (InterruptedException e) {
		}
	}

	public boolean isActive() {
		return active;
	}

	public boolean isReconnectEnabled() {
		return reconnectEnabled;
	}

	public void setActive(boolean active) {
		this.active = active;
	}

	public void enableReconnect() {
		this.reconnectEnabled = true;
	}

	public void disableReconnect() {
		this.reconnectEnabled = false;
	}

	/**
	 * Called by broker integrations or $SYS parsing when a client connected.
	 */
	public void notifyClientConnected(String clientId) {
		if (clientId == null || clientId.isBlank())
			return;
		activeClientIds.put(clientId, System.currentTimeMillis());
		try {
			String monitorName = this.getMonitoredFopName();
			logger.debug("{} MQTT client connected: monitor={} clientId={}", FieldOfPlay.getLoggingName(this.getFop()),
					monitorName, clientId);
		} catch (Throwable t) {
			// defensive: logging must not throw
		}
	}

	/**
	 * Called by broker integrations or $SYS parsing when a client disconnected.
	 */
	public void notifyClientDisconnected(String clientId) {
		if (clientId == null || clientId.isBlank())
			return;
		activeClientIds.remove(clientId);
		// cleanup any descriptor we kept for this connection
		MQTTInterceptHandlers.removeDescriptor(clientId);
		MQTTInterceptHandlers.removeLastSeen(clientId);
	}

	/**
	 * Broker-level notification: record a globally active client id across the
	 * application.
	 */
	public static void notifyGlobalClientConnected(String clientId) {
		MQTTInterceptHandlers.notifyGlobalClientConnected(clientId);
	}

	/**
	 * Broker-level notification: remove a globally active client id.
	 */
	public static void notifyGlobalClientDisconnected(String clientId) {
		MQTTInterceptHandlers.notifyGlobalClientDisconnected(clientId);
	}

	/**
	 * Return a snapshot of connection descriptors (clientId -> descriptor).
	 */
	public static Map<String, String> getConnectionDescriptorsSnapshot() {
		return MQTTInterceptHandlers.getConnectionDescriptorsSnapshot();
	}

	/**
	 * Return a snapshot of connection last-seen timestamps (clientId ->
	 * lastSeenMillis).
	 */
	public static Map<String, Long> getConnectionLastSeenSnapshot() {
		return MQTTInterceptHandlers.getConnectionLastSeenSnapshot();
	}

	// Remote address snapshot API removed.

	/**
	 * Return a snapshot of global active client ids as reported by the broker.
	 */
	public static java.util.Set<String> getGlobalActiveClientIds() {
		return MQTTInterceptHandlers.getGlobalActiveClientIds();
	}

	/**
	 * Remove a specific global client id from the registry (manual cleanup API).
	 */
	public static void removeGlobalClient(String clientId) {
		MQTTInterceptHandlers.removeGlobalClient(clientId);
	}

	/**
	 * Clear all known global client ids. Useful for testing or manual reset.
	 */
	public static void resetGlobalActiveClients() {
		MQTTInterceptHandlers.resetGlobalActiveClients();
	}

	/**
	 * Reconcile the application registry with the broker's session list.
	 * This method uses the embedded Moquette broker instance exposed by Main. It
	 * will
	 * remove any global client id that is not present in the broker's authoritative
	 * list.
	 */
	private static void reconcileWithBroker() {
		// Skip reconciliation if MQTT server is disabled
		if (!Config.getCurrent().getParamMqttInternal()) {
			return;
		}

		try {
			Server broker = Main.getMqttBroker();
			if (broker == null)
				return;

			Set<String> brokerClients = new HashSet<>();
			for (io.moquette.broker.ClientDescriptor cd : broker.listConnectedClients()) {
				brokerClients.add(cd.getClientID());
			}

			Set<String> known = new HashSet<>(MQTTInterceptHandlers.getGlobalActiveClientIds());
			for (String k : known) {
				if (!brokerClients.contains(k)) {
					// remove stale
					MQTTInterceptHandlers.removeGlobalClient(k);
					try {
						logger.debug(
								"Broker-level client reconciled and removed: clientId={} reason=missing_in_broker_sessions",
								k);
					} catch (Throwable t) {
					}
				}
			}
		} catch (Throwable t) {
			logger.debug("Unexpected error during broker reconciliation", t);
		}
	}

}
