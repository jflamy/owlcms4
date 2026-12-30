/*******************************************************************************
 * Copyright © 2009-present Jean-François Lamy
 *
 * Licensed under the Non-Profit Open Software License version 3.0  ("NPOSL-3.0")
 * License text at https://opensource.org/licenses/NPOSL-3.0
 *******************************************************************************/
package app.owlcms.data.config;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import org.junit.After;
import org.junit.AfterClass;
import org.junit.Before;
import org.junit.BeforeClass;
import org.junit.Test;

import app.owlcms.audit.AuditOrigin;
import app.owlcms.data.jpa.JPAService;
import app.owlcms.tests.TestStartup;
import app.owlcms.utils.ResourceWalker;
import app.owlcms.utils.ZipUtils;

/**
 * The zip of override files loaded from the System Settings: saved in the database, used once OWLCMS has restarted. No
 * UI objects, and the restart is limited to what startup does to find the override files.
 */
public class LocalOverrideZipTest {

	private static final AuditOrigin ORIGIN = AuditOrigin.system("test");
	/** not provided with OWLCMS, and not in a developer's local folder */
	private static final String PROBE = "css/localOverrideZipTest/probe.css";

	@BeforeClass
	public static void setUpDatabase() {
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
	public void noStoredZip() {
		ConfigRepository.apply(Config::clearLocalOverride, ORIGIN);
		findOverrideFilesAsStartupDoes();
	}

	private static void findOverrideFilesAsStartupDoes() {
		ResourceWalker.setInitializedLocalDir(false);
		ResourceWalker.initLocalDir();
	}

	private static byte[] zipOf(String name, String content) throws IOException {
		ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		try (ZipOutputStream zip = new ZipOutputStream(bytes)) {
			zip.putNextEntry(new ZipEntry(name));
			zip.write(content.getBytes(StandardCharsets.UTF_8));
			zip.closeEntry();
		}
		return bytes.toByteArray();
	}

	private static String probe() throws IOException {
		return new String(ResourceWalker.getBytes(PROBE), StandardCharsets.UTF_8);
	}

	@Test
	public void savedZipIsUsedAfterRestart() throws Exception {
		assertThrows(FileNotFoundException.class, () -> probe());

		ConfigRepository.saveLocalOverrideZip(zipOf("local/" + PROBE, "first"), ORIGIN);
		assertThrows("the files in use change at the restart only", FileNotFoundException.class, () -> probe());
		findOverrideFilesAsStartupDoes();
		assertTrue(ResourceWalker.isLocalDirFromZip());
		assertEquals("first", probe());

		ConfigRepository.saveLocalOverrideZip(zipOf(PROBE, "second"), ORIGIN);
		findOverrideFilesAsStartupDoes();
		assertEquals("second", probe());
	}

	@Test
	public void unusableZipIsRefusedAndTheStoredOneKept() throws Exception {
		byte[] stored = zipOf(PROBE, "stored");
		ConfigRepository.saveLocalOverrideZip(stored, ORIGIN);

		byte[][] unusable = {
		        new byte[0],
		        "this is not a zip archive, it is only a text file".getBytes(StandardCharsets.UTF_8),
		        ZipUtils.emptyZip(),
		        zipOf("../outside.css", "outside") };
		for (byte[] zip : unusable) {
			assertThrows(IOException.class, () -> ConfigRepository.saveLocalOverrideZip(zip, ORIGIN));
			assertArrayEquals(stored, Config.getCurrent().getLocalZipBlob());
		}
		findOverrideFilesAsStartupDoes();
		assertEquals("stored", probe());
	}
}
