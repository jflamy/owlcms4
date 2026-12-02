package app.owlcms.monitors;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.time.LocalDateTime;

import org.junit.Test;

public class MQTTMonitorClientIdTest {

	private static final LocalDateTime STARTUP_TIME = LocalDateTime.of(2026, 12, 2, 8, 49, 9);

	@Test
	public void serverClientIdKeepsPlatformTimeAndInternalMarker() {
		String clientId = MQTTMonitor.buildMqttClientId("Platform A", false, STARTUP_TIME);

		assertEquals("Platf_owlcms_084909000", clientId);
		assertTrue(clientId.contains("_owlcms_"));
		assertTrue(clientId.length() <= 23);
	}

	@Test
	public void simulatorClientIdIsDistinctAndWithinMqttLimit() {
		String clientId = MQTTMonitor.buildMqttClientId("Platform A", true, STARTUP_TIME);

		assertEquals("Platf_owlcms_s084909000", clientId);
		assertTrue(clientId.contains("_owlcms_"));
		assertTrue(clientId.length() <= 23);
	}
}
