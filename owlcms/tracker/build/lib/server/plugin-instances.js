/**
 * The instances of a plugin, one per competition. Each has its own copy of the settings and of the files:
 *
 *   plugins/<plugin>/instances/<instance>/config-override.json5   its name and its saved settings
 *   plugins/<plugin>/instances/<instance>/files/                  what the user can upload and download
 *
 * A plugin has instances when its config.js has `instances: '<plugin>'`, the name of its folder in plugins/, which is also
 * the start of the addresses: /<plugin>/<instance>. Its helpers export `templateEntries()`, the files that a new instance
 * starts with: [{ name: 'files/<name>', content }]. There is no code in an instance.
 */

import { existsSync, readdirSync, readFileSync, renameSync, rmSync, statSync } from 'node:fs';
import { dirname, join } from 'node:path';
import JSON5 from 'json5';
import { pluginsFolder } from './folders.js';
import { overrideFileText } from './override-secrets.js';
import { createPluginFolder, filesFolderOf, isFileName, pluginZip } from './plugin-files.js';

const SETTINGS_FILE = 'config-override.json5';

/** The path of an instance in the plugins folder, such as credentials/instances/summer-cup */
export const instancePath = (plugin, folderName) => `${plugin}/instances/${folderName}`;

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
 * The instances in the plugins folder. The signature changes when the settings of an instance do.
 * @returns {Array<{ folderName: string, folder: string, name: string, signature: string, error?: string }>}
 */
export function listInstances(plugin) {
	const parent = join(pluginsFolder(), plugin, 'instances');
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

/** The files of an instance, to copy them. */
export function fileEntries(folder) {
	const files = filesFolderOf(folder);
	if (!existsSync(files)) return [];
	return readdirSync(files).filter((name) => isFileName(name) && statSync(join(files, name)).isFile()).sort()
		.map((name) => ({ name: `files/${name}`, content: readFileSync(join(files, name)) }));
}

/**
 * Create an instance. It never replaces one.
 * @param {string} plugin
 * @param {object} instance
 * @param {string} instance.name as typed by the user
 * @param {Array<{ name: string, content: Buffer }>} instance.entries its files
 * @param {object[]} [instance.options] its settings, as they are stored
 * @returns {{ success: boolean, message: string, instance?: string }} instance: its address
 */
export function createInstance(plugin, { name, entries, options = [] }) {
	const title = String(name ?? '').trim();
	const folderName = instanceFolderName(title);
	if (!folderName) return { success: false, message: 'Please give a name with letters or digits.' };
	const folder = join(pluginsFolder(), instancePath(plugin, folderName));
	if (existsSync(folder)) return { success: false, message: `There is already one named ${folderName}. Please give another name.` };
	createPluginFolder(folder, [{ name: SETTINGS_FILE, content: overrideFileText({ name: title, options }) }, ...entries]);
	return { success: true, message: `${title} was created. Its files are in ${folder}`, instance: `${plugin}/${folderName}` };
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
		return { success: false, message: `${name} was not deleted. Close its files if they are open in another program. (${error.message})` };
	}
	rmSync(removed, { recursive: true, force: true, maxRetries: 3 });
	return { success: true, message: `${name} was deleted.` };
}

/**
 * An instance as a zip file, to unpack in the plugins folder of another tracker. The passwords are left out: they can only
 * be read on this computer.
 * @param {string} plugin
 * @param {{ folderName: string, folder: string, name: string }} instance
 * @param {string[]} secretKeys the options that are passwords
 */
export function instanceZip(plugin, { folderName, folder, name }, secretKeys = []) {
	const { options = [], ...settings } = settingsOf(folder);
	const shared = { ...settings, name, options: options.filter((option) => !secretKeys.includes(option?.key)) };
	const entries = [{ name: SETTINGS_FILE, content: Buffer.from(overrideFileText(shared)) }, ...fileEntries(folder)];
	return pluginZip(instancePath(plugin, folderName), entries);
}
