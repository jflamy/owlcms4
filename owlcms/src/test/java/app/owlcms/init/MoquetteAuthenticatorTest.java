package app.owlcms.init;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.nio.charset.StandardCharsets;

import org.junit.After;
import org.junit.AfterClass;
import org.junit.Assume;
import org.junit.Before;
import org.junit.BeforeClass;
import org.junit.Test;

import app.owlcms.access.PinHashes;
import app.owlcms.audit.AuditOrigin;
import app.owlcms.data.config.Config;
import app.owlcms.data.jpa.JPAService;
import app.owlcms.tests.TestStartup;

/**
 * Credentials expected by the embedded MQTT broker. The startup parameters are given as system properties;
 * StartupUtils.getStringParam reads the OWLCMS_ environment variables and the system properties in the same call.
 */
public class MoquetteAuthenticatorTest {

	private static final AuditOrigin ORIGIN = AuditOrigin.system("test");
	private static final String USER_PARAM = "mqttUserName";
	private static final String PASSWORD_PARAM = "mqttPassword";

	private final MoquetteAuthenticator authenticator = new MoquetteAuthenticator();

	@BeforeClass
	public static void setUpDatabase() {
		// an environment variable would take precedence over the system properties set by the tests
		Assume.assumeTrue(System.getenv("OWLCMS_MQTTUSERNAME") == null);
		Assume.assumeTrue(System.getenv("OWLCMS_MQTTPASSWORD") == null);
		TestStartup.init();
		JPAService.init(true, true);
		Config.initConfig();
	}

	@AfterClass
	public static void closeDatabase() {
		JPAService.close();
	}

	@Before
	@After
	public void noCredentials() {
		System.clearProperty(USER_PARAM);
		System.clearProperty(PASSWORD_PARAM);
		setDatabaseCredentials(null, null);
	}

	private static void setDatabaseCredentials(String userName, String password) {
		Config config = Config.getCurrent();
		config.setMqttUserName(userName);
		config.setMqttPassword(password == null ? null : PinHashes.hash(password));
		Config.setCurrentTesting(config, ORIGIN);
	}

	private static void setParameters(String userName, String password) {
		System.setProperty(USER_PARAM, userName);
		if (password != null) {
			System.setProperty(PASSWORD_PARAM, password);
		}
	}

	private boolean accepted(String userName, String password) {
		return this.authenticator.checkValid("device", userName,
		        password == null ? null : password.getBytes(StandardCharsets.UTF_8));
	}

	@Test
	public void nothingConfiguredAcceptsAnyone() {
		assertTrue(accepted("anyone", "anything"));
	}

	@Test
	public void parametersOnlyCorrectCredentials() {
		setParameters("envUser", "envPassword");
		assertTrue(accepted("envUser", "envPassword"));
	}

	@Test
	public void parametersOnlyWrongUser() {
		setParameters("envUser", "envPassword");
		assertFalse(accepted("intruder", "envPassword"));
	}

	@Test
	public void parametersOnlyWrongPassword() {
		setParameters("envUser", "envPassword");
		assertFalse(accepted("envUser", "wrong"));
		assertFalse("no password", accepted("envUser", null));
	}

	@Test
	public void databaseOnly() {
		setDatabaseCredentials("dbUser", "dbPassword");
		assertTrue(accepted("dbUser", "dbPassword"));
		assertFalse("wrong user", accepted("intruder", "dbPassword"));
		assertFalse("wrong password", accepted("dbUser", "wrong"));
		assertFalse("no password", accepted("dbUser", null));
	}

	@Test
	public void parametersTakePrecedenceOverDatabase() {
		setDatabaseCredentials("dbUser", "dbPassword");
		setParameters("envUser", "envPassword");
		assertTrue(accepted("envUser", "envPassword"));
		assertFalse(accepted("dbUser", "dbPassword"));
		assertFalse(accepted("dbUser", "envPassword"));
	}

	@Test
	public void userNameParameterWithDatabasePassword() {
		setDatabaseCredentials(null, "dbPassword");
		setParameters("envUser", null);
		assertTrue(accepted("envUser", "dbPassword"));
		assertFalse("wrong user", accepted("intruder", "dbPassword"));
		assertFalse("wrong password", accepted("envUser", "wrong"));
	}

	@Test
	public void emptyUserNameParameterTurnsOffDatabaseCredentials() {
		setDatabaseCredentials("dbUser", "dbPassword");
		setParameters("", null);
		assertTrue(accepted("dbUser", "dbPassword"));
		assertTrue(accepted("anyone", "anything"));
	}
}
