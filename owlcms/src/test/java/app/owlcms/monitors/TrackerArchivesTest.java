/*******************************************************************************
 * Copyright © 2009-present Jean-François Lamy
 *
 * Licensed under the Non-Profit Open Software License version 3.0  ("NPOSL-3.0")
 * License text at https://opensource.org/licenses/NPOSL-3.0
 *******************************************************************************/
package app.owlcms.monitors;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.zip.ZipFile;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

/**
 * A tracker that asks for files waits for them, so there must always be an archive to answer with.
 */
public class TrackerArchivesTest {

	@Rule
	public TemporaryFolder temporary = new TemporaryFolder();

	@Test
	public void missingFilesGiveAnEmptyArchiveThatCanBeRead() throws IOException {
		byte[] archive = WebSocketEventForwarder.archiveOf(false, () -> {
			throw new AssertionError("there is nothing to put in the archive");
		});
		File file = this.temporary.newFile();
		Files.write(file.toPath(), archive);
		try (ZipFile zip = new ZipFile(file)) {
			assertEquals(0, zip.size());
		}
	}

	@Test
	public void availableFilesAreSent() {
		byte[] files = { 1, 2, 3 };
		assertArrayEquals(files, WebSocketEventForwarder.archiveOf(true, () -> files));
	}
}
