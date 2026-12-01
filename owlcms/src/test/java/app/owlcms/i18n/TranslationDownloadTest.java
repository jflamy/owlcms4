/*******************************************************************************
 * Copyright © 2009-present Jean-François Lamy
 *
 * Licensed under the Non-Profit Open Software License version 3.0  ("NPOSL-3.0")
 *******************************************************************************/
package app.owlcms.i18n;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.Test;

public class TranslationDownloadTest {

	@Test
	public void publicExportRemovesTrailingEmptyCells() throws IOException {
		Translator.TranslationCsv csv = Translator.parseTranslationCsv(
		        "key,en,fr,,\r\nOne,Hello,Bonjour,,\r\nTwo,World,,,\r\n"
		                .getBytes(StandardCharsets.UTF_8),
		        true);

		String normalized = new String(csv.bytes(), StandardCharsets.UTF_8);
		assertEquals(3, csv.rowCount());
		assertTrue(normalized.startsWith("key,en,fr"));
		assertFalse(normalized.contains("fr,,"));
		assertTrue(normalized.contains("One,Hello,Bonjour"));
	}

	@Test
	public void publicExportRejectsUnfinishedFormulaValues() {
		assertThrows(IOException.class,
		        () -> Translator.parseTranslationCsv(
		                "key,en,fr\nOne,Hello,#VALUE!\n".getBytes(StandardCharsets.UTF_8), true));
	}

	@Test
	public void rowReductionWarnsOnlyAboveOneHundred() {
		assertFalse(Translator.isSignificantTranslationRowReduction(2224, 2124));
		assertTrue(Translator.isSignificantTranslationRowReduction(2224, 2123));
		assertFalse(Translator.isSignificantTranslationRowReduction(2224, 2225));
	}

	@Test
	public void developmentTargetUsesApiKeyButPublicUsesLocalOverride() throws IOException {
		Path directory = Files.createTempDirectory("translation-target");
		Path development = Files.createFile(directory.resolve("translation4.csv"));
		Path local = directory.resolve("local/i18n/translation4.csv");

		assertEquals(development.toAbsolutePath().normalize(),
		        Translator.resolveTranslationTarget(true, development, local, false));
		assertEquals(local.toAbsolutePath().normalize(),
		        Translator.resolveTranslationTarget(false, development, local, false));
	}

	@Test
	public void publicDownloadUsesNewOrExistingLocalTarget() throws IOException {
		Path directory = Files.createTempDirectory("translation-target");
		Path local = directory.resolve("local/i18n/translation4.csv");

		assertEquals(local.toAbsolutePath().normalize(),
		        Translator.resolveTranslationTarget(false, null, local, false));
		Files.createDirectories(local.getParent());
		Files.writeString(local, "old");
		assertEquals(local.toAbsolutePath().normalize(),
		        Translator.resolveTranslationTarget(false, null, local, false));
	}

	@Test
	public void localZipOverrideCannotBeWritten() throws IOException {
		Path local = Files.createTempDirectory("translation-target").resolve("i18n/translation4.csv");

		assertThrows(IOException.class,
		        () -> Translator.resolveTranslationTarget(false, null, local, true));
	}

	@Test
	public void removingOverrideDeletesEmptyI18nDirectoryOnly() throws IOException {
		Path localDir = Files.createTempDirectory("translation-local");
		Path translation = localDir.resolve("i18n/translation4.csv");
		Files.createDirectories(translation.getParent());
		Files.writeString(translation, "key,en\n");

		Translator.deleteLocalTranslationFile(translation);
		assertFalse(Files.exists(translation.getParent()));
		assertTrue(Files.isDirectory(localDir));

		Files.createDirectories(translation.getParent());
		Files.writeString(translation, "key,en\n");
		Path other = Files.writeString(translation.resolveSibling("other.csv"), "x");
		Translator.deleteLocalTranslationFile(translation);
		assertFalse(Files.exists(translation));
		assertTrue(Files.exists(other));
	}
}
