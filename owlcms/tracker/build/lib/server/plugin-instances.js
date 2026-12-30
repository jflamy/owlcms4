/**
 * What the user saves and uploads for the plugins. It is never in the folder of the plugin, which the tracker only reads:
 *
 *   settings/<plugin>/<instance>/config-override.json5   the saved settings
 *   settings/<plugin>/<instance>/files/                  what the user can upload and download
 *
 * A plugin with `instances: true` in its config.js has as many as the user makes with New, each under the name that was typed,
 * and with the address /<plugin>/<instance>. The other plugins have a single one, in the folder `default`, and the address
 * /<plugin>. A new instance starts with the files of the template/ folder of the plugin, when there is one. There is no code
 * in an instance.
 */

import AdmZip from 'adm-zip';
import { existsSync, mkdirSync, readdirSync, readFileSync, renameSync, rmSync, statSync, writeFileSync } from 'node:fs';
import { basename, dirname, join } from 'node:path';
import JSON5 from 'json5';
import { messageText } from '../message-texts.js';
import { settingsFolder } from './folders.js';
import { overrideFileText } from './override-secrets.js';
import { readSettings, settingsContent } from './settings-format.js';
import { isFileName } from './plugin-files.js';

/** The saved settings of an instance, in its folder */
export const SETTINGS_FILE = 'config-override.json5';

/**
 * Where everything is for an instance of a plugin. The tracker gives it to the functions of the plugin, which pass it on to
 * their own. It stays on the server: it has the passwords, and folders of this computer.
 * @typedef {object} Instance
 * @property {string} name as typed by the user in New; '' for a plugin that has a single instance
 * @property {string} address the address of its page, without the first slash: automedals, or credentials/vwf1-meet
 * @property {string} folder its folder, as a full path
 * @property {string} settingsFile the file of the saved settings, which exists once something was saved
 * @property {string} filesFolder where the uploaded files are; savePluginFile creates it
 * @property {string} filesUrl the address of that folder: /local/credentials/vwf1-meet/files
 * @property {string} pluginFolder the folder of the plugin in plugins/, to read files from; '' when it is built in the tracker
 * @property {object} originalConfig config.js, as written by the author
 * @property {object} config the same with the saved settings
 * @property {object} [translations] the texts of the translations.xlsx of the plugin, when it has one: give the instance to pageTexts to use them
 */

/** @returns {Readonly<Instance>} */
export function instanceContext({ address, name = '', folder, pluginFolder = '', originalConfig, config, translations = null }) {
	return Object.freeze({
		name, address, folder,
		settingsFile: join(folder, SETTINGS_FILE),
		filesFolder: filesFolderOf(folder),
		filesUrl: `/local/${address.split('/').map(encodeURIComponent).join('/')}/files`,
		pluginFolder, originalConfig, config,
		...(translations ? { translations } : {})
	});
}

const filesFolderOf = (folder) => join(folder, 'files');

/** The folder of the single instance of a plugin */
export const defaultInstanceFolder = (plugin) => join(settingsFolder(), plugin, 'default');

/** The folder name of an instance, which is the end of its address: Coupe d'été 2026 gives coupe-d-ete-2026. '' when there is nothing to use. */
export function instanceFolderName(name) {
	return String(name || '').normalize('NFD').replace(/[\u0300-\u036f]/g, '').normalize('NFC').toLowerCase()
		.replace(/[^\p{L}\p{M}\p{N}]+/gu, '-').replace(/^-|-$/g, '').slice(0, 80).replace(/-$/, '');
}

const settingsOf = (folder) => {
	const file = join(folder, SETTINGS_FILE);
	return existsSync(file) ? JSON5.parse(readFileSync(file, 'utf8')) : {};
};

/**
 * The instances that the user made for a plugin. The signature changes when the settings of an instance do.
 * @returns {Array<{ folderName: string, folder: string, name: string, signature: string, error?: string }>}
 */
export function listInstances(plugin) {
	const parent = join(settingsFolder(), plugin);
	if (!existsSync(parent)) return [];
	return readdirSync(parent).filter((entry) => !entry.startsWith('.') && statSync(join(parent, entry), { throwIfNoEntry: false })?.isDirectory()).map((folderName) => {
		const folder = join(parent, folderName);
		const { mtimeMs = 0, size = 0 } = statSync(join(folder, SETTINGS_FILE), { throwIfNoEntry: false }) || {};
		const instance = { folderName, folder, name: folderName, signature: `${folder}|${mtimeMs}|${size}` };
		// an address with a dot is that of a file
		if (folderName.includes('.')) return { ...instance, error: 'the name of the folder cannot contain a dot' };
		try {
			const { name } = settingsOf(folder);
			return { ...instance, name: typeof name === 'string' && name.trim() ? name.trim() : folderName };
		} catch (error) {
			return { ...instance, error: `${SETTINGS_FILE} cannot be read: ${error.message}` };
		}
	});
}

/** The files in a folder, to copy them: [{ name, content }] */
export function filesIn(folder) {
	if (!existsSync(folder)) return [];
	return readdirSync(folder).filter((name) => isFileName(name) && statSync(join(folder, name)).isFile()).sort()
		.map((name) => ({ name, content: readFileSync(join(folder, name)) }));
}

/** Write an instance. The folder has its name only once it is complete, because the tracker can read it at any time. */
export function writeInstance(folder, { settings = null, files = [] }) {
	const temporary = join(dirname(folder), `.${basename(folder)}.tmp`);
	rmSync(temporary, { recursive: true, force: true });
	try {
		mkdirSync(filesFolderOf(temporary), { recursive: true });
		if (settings) writeFileSync(join(temporary, SETTINGS_FILE), overrideFileText(settings));
		for (const { name, content } of files) writeFileSync(join(filesFolderOf(temporary), name), content);
		renameSync(temporary, folder);
	} finally {
		rmSync(temporary, { recursive: true, force: true });
	}
}

/**
 * Create an instance. It never replaces one.
 * @param {string} plugin
 * @param {object} instance
 * @param {string} instance.name as typed by the user
 * @param {Array<{ name: string, content: Buffer }>} instance.files
 * @param {object} [instance.saved] its settings, as they are in the file
 * @returns {{ success: boolean, message: string, instance?: string }} instance: its address
 */
export function createInstance(plugin, { name, files, saved = { options: [] } }) {
	const title = String(name ?? '').trim();
	const folderName = instanceFolderName(title);
	if (!folderName) return { success: false, message: messageText('NameNeeded') };
	const folder = join(settingsFolder(), plugin, folderName);
	if (existsSync(folder)) return { success: false, message: messageText('NameUsed', folderName) };
	writeInstance(folder, { settings: { name: title, ...saved }, files });
	return { success: true, message: messageText('Created', title, folder), instance: `${plugin}/${folderName}` };
}

/**
 * Delete an instance: its settings and its files. The folder is renamed first, which Windows refuses while one of the files
 * is open: nothing is deleted then.
 * @param {{ folder: string, name: string }} instance
 * @returns {{ success: boolean, message: string }}
 */
export function deleteInstance({ folder, name }) {
	const removed = join(dirname(folder), `.deleted-${Date.now()}`);
	try {
		renameSync(folder, removed);
	} catch (error) {
		return { success: false, message: messageText('NotDeleted', name, error.message) };
	}
	rmSync(removed, { recursive: true, force: true, maxRetries: 3 });
	return { success: true, message: messageText('Deleted', name) };
}

/**
 * An instance as a zip file, to unpack in the settings folder of another tracker. The passwords are left out: they can only
 * be read on this computer.
 * @param {{ address: string, folder: string, name: string }} instance
 * @param {object[]} declared the options of the plugin
 * @returns {Buffer}
 */
export function instanceZip({ address, folder, name }, declared = []) {
	const { settings, options, platforms } = readSettings(settingsOf(folder));
	const secretKeys = declared.filter((option) => option.type === 'password').map((option) => option.key);
	const withoutSecrets = (list) => list.filter((option) => !secretKeys.includes(option.key));
	const shared = settingsContent({ settings: { ...settings, name }, options: withoutSecrets(options), platforms }, withoutSecrets(declared));
	const zip = new AdmZip();
	zip.addFile(`${address}/${SETTINGS_FILE}`, Buffer.from(overrideFileText(shared)));
	for (const file of filesIn(filesFolderOf(folder))) zip.addFile(`${address}/files/${file.name}`, file.content);
	return zip.toBuffer();
}
