/*******************************************************************************
 * Copyright © 2009-present Jean-François Lamy
 *
 * Licensed under the Non-Profit Open Software License version 3.0  ("NPOSL-3.0")
 * License text at https://opensource.org/licenses/NPOSL-3.0
 *******************************************************************************/
package app.owlcms.utils;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import java.io.IOException;
import java.nio.file.Path;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

/** Which directory holds the override files: OWLCMS_LOCALDIR if it exists, else the local directory, else none. */
public class LocalOverrideDirectoryTest {

	@Rule
	public TemporaryFolder temporary = new TemporaryFolder();
	private Path local;
	private Path other;
	private Path missing;

	@Before
	public void createDirectories() throws IOException {
		this.local = this.temporary.newFolder("local").toPath();
		this.other = this.temporary.newFolder("other local").toPath();
		this.missing = this.temporary.getRoot().toPath().resolve("missing");
	}

	@Test
	public void withoutVariableTheLocalDirectoryIsUsed() {
		assertEquals(this.local, ResourceWalker.findLocalOverrideDirectory(this.local, null));
		assertEquals(this.local, ResourceWalker.findLocalOverrideDirectory(this.local, " "));
		assertNull(ResourceWalker.findLocalOverrideDirectory(this.missing, null));
	}

	@Test
	public void variableIsUsedWithOrWithoutALocalDirectory() {
		assertEquals(this.other, ResourceWalker.findLocalOverrideDirectory(this.local, this.other.toString()));
		assertEquals(this.other, ResourceWalker.findLocalOverrideDirectory(this.missing, this.other.toString()));
		assertEquals(this.other, ResourceWalker.findLocalOverrideDirectory(this.missing, " " + this.other + " "));
	}

	@Test
	public void variableCountsOnlyIfItsDirectoryExists() {
		assertEquals(this.other, ResourceWalker.findEnvironmentDirectory(this.other.toString()));
		assertNull(ResourceWalker.findEnvironmentDirectory(this.missing.toString()));
		assertNull(ResourceWalker.findEnvironmentDirectory(" "));
		assertNull(ResourceWalker.findEnvironmentDirectory(null));
	}

	@Test
	public void missingVariableDirectoryFallsBackToTheLocalDirectory() {
		assertEquals(this.local, ResourceWalker.findLocalOverrideDirectory(this.local, this.missing.toString()));
		assertNull(ResourceWalker.findLocalOverrideDirectory(this.missing, this.missing.toString()));
	}
}
