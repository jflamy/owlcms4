package app.owlcms.apputils;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.After;
import org.junit.AfterClass;
import org.junit.Assume;
import org.junit.Before;
import org.junit.BeforeClass;
import org.junit.Test;

import app.owlcms.access.LoginThrottle;
import app.owlcms.access.PinHashes;
import app.owlcms.apputils.AccessUtils.PinCheck;
import app.owlcms.audit.AuditOrigin;
import app.owlcms.data.config.Config;
import app.owlcms.data.jpa.JPAService;
import app.owlcms.tests.TestStartup;

/** Simple Access mode login: the officials PIN, the address list and the control panel token. */
public class OfficialsPinCheckTest {

	private static final AuditOrigin ORIGIN = AuditOrigin.system("test");
	private static final String PIN = "4821";
	private static final String TOKEN = "abcDEF123-_x";
	private static final String LISTED = "192.168.1.20";
	private static final String UNLISTED = "192.168.1.99";

	private final LoginThrottle throttle = new LoginThrottle(() -> 1_000_000L);

	@BeforeClass
	public static void setUpDatabase() {
		// environment variables would take precedence over the values set by the tests
		Assume.assumeTrue(System.getenv("OWLCMS_PIN") == null);
		Assume.assumeTrue(System.getenv("OWLCMS_IP") == null);
		TestStartup.init();
		JPAService.init(true, true);
		Config.initConfig();
	}

	@AfterClass
	public static void closeDatabase() {
		JPAService.close();
	}

	@Before
	public void pinAndAddressList() {
		System.clearProperty("pin");
		configure(PIN, LISTED);
	}

	@After
	public void clear() {
		System.clearProperty("pin");
		configure(null, null);
	}

	private static void configure(String pin, String accessList) {
		Config config = Config.getCurrent();
		config.setPin(pin == null ? null : PinHashes.hash(pin));
		config.setIpAccessList(accessList);
		Config.setCurrentTesting(config, ORIGIN);
	}

	private PinCheck check(String password, String clientIp) {
		return AccessUtils.checkOfficialsPin(password, clientIp, TOKEN, this.throttle);
	}

	@Test
	public void listedAddressTakesThePinOrTheToken() {
		assertEquals(new PinCheck(true, false, 0), check(PIN, LISTED));
		assertEquals(new PinCheck(true, true, 0), check(TOKEN, LISTED));
		assertFalse(check("wrong", LISTED).accepted());
	}

	@Test
	public void unlistedAddressTakesOnlyTheToken() {
		assertEquals(new PinCheck(true, true, 0), check(TOKEN, UNLISTED));
		assertFalse("correct PIN", check(PIN, UNLISTED).accepted());
		assertFalse("wrong token", check("wrong", UNLISTED).accepted());
	}

	@Test
	public void unlistedAddressIsRefusedWhenOwlcmsHasNoToken() {
		assertFalse(AccessUtils.checkOfficialsPin(PIN, UNLISTED, null, this.throttle).accepted());
		assertFalse(AccessUtils.checkOfficialsPin("", UNLISTED, null, this.throttle).accepted());
	}

	@Test
	public void failuresFromUnlistedAddressesAreThrottledWithoutBlockingTheOfficials() {
		for (int i = 0; i < 5; i++) {
			check("wrong", UNLISTED);
		}
		assertTrue(check(TOKEN, UNLISTED).blockedSeconds() > 0);
		assertTrue(check(PIN, LISTED).accepted());
	}

	@Test
	public void emptyPinParameterIsIgnored() {
		System.setProperty("pin", "");
		assertNull(Config.getCurrent().getParamPin());
		assertFalse(check("", LISTED).accepted());
		assertTrue(check(PIN, LISTED).accepted());
	}

	@Test
	public void pinParameterHasPriorityOverTheDatabase() {
		System.setProperty("pin", "9999");
		assertTrue(check("9999", LISTED).accepted());
		assertFalse(check(PIN, LISTED).accepted());
	}
}
