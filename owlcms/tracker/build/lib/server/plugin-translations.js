/**
 * The translations that a plugin brings with it, in a file named translations.xlsx: in the folder of the plugin, or in a folder
 * above it in plugins/, for the plugins that are delivered together. When there are several, the nearest one is used first.
 *
 * The first sheet is like the translation sheet of OWLCMS: the keys in the first column, and a column for each language (en, fr,
 * fr_CA...). The tracker reads it when it loads the plugin, and uses its texts before those of OWLCMS. They are for that plugin
 * only. See "Translating a plugin" in CREATE_YOUR_OWN.md.
 */

import { existsSync } from 'node:fs';
import { dirname, join, relative } from 'node:path';
import { pluginsFolder } from './folders.js';

export const TRANSLATIONS_FILE = 'translations.xlsx';

/** the files for a plugin, the nearest first */
export function translationFiles(pluginFolder, top = pluginsFolder()) {
	const files = [];
	let folder = pluginFolder;
	while (folder && relative(top, folder) && !relative(top, folder).startsWith('..')) {
		if (existsSync(join(folder, TRANSLATIONS_FILE))) files.push(join(folder, TRANSLATIONS_FILE));
		folder = dirname(folder);
	}
	return files;
}

/** @returns {Promise<Record<string, Record<string, string>>>} by language, the texts by key; the empty cells are left out */
export async function readTranslationFile(file) {
	const { default: ExcelJS } = await import('exceljs');
	const workbook = new ExcelJS.Workbook();
	await workbook.xlsx.readFile(file);
	const sheet = workbook.worksheets[0];
	const languages = new Map();
	sheet?.getRow(1).eachCell((cell, column) => {
		if (column > 1 && cell.text.trim()) languages.set(column, cell.text.trim());
	});
	const texts = Object.fromEntries([...languages.values()].map((language) => [language, {}]));
	sheet?.eachRow((row, number) => {
		const key = row.getCell(1).text.trim();
		if (number === 1 || !key) return;
		for (const [column, language] of languages) {
			const text = row.getCell(column).text.trim();
			if (text) texts[language][key] = text;
		}
	});
	return texts;
}

/** The translations of a plugin, or null when it has none. A file that cannot be read does not prevent the use of the plugin. */
export async function readPluginTranslations(pluginFolder) {
	if (!pluginFolder) return null;
	let result = null;
	for (const file of translationFiles(pluginFolder).reverse()) {
		try {
			const texts = await readTranslationFile(file);
			result ??= {};
			for (const [language, own] of Object.entries(texts)) result[language] = { ...result[language], ...own };
		} catch (error) {
			console.error(`[PluginTranslations] ${file} cannot be read: ${error.message}`);
		}
	}
	return result;
}

/** the texts of a plugin for a language such as fr_CA or fr-CA: those of French, and on top those of Canada */
export function textsFor(translations, language) {
	if (!translations) return {};
	const [base, ...variant] = String(language || 'en').split(/[-_]/);
	return { ...translations[base], ...(variant.length ? translations[[base, ...variant].join('_')] : {}) };
}
