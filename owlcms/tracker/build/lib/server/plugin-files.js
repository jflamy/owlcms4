/**
 * The files that a user uploads to a plugin, and downloads. They are in the files/ folder of an instance, without subfolders
 * (see plugin-instances.js), and have the address /local/<plugin>/files/<name>, or /local/<plugin>/<instance>/files/<name>.
 * Nothing else that is saved for a plugin has an address.
 */

import { existsSync, mkdirSync, readdirSync, renameSync, rmSync, writeFileSync } from 'node:fs';
import { extname, join, parse } from 'node:path';
import { messageText } from '../message-texts.js';
import { parseOrderedList } from '../ordered-list.js';

const DEFAULT_MAX_BYTES = 50_000_000;

const CONTENT_TYPES = {
	'.html': 'text/html; charset=utf-8', '.htm': 'text/html; charset=utf-8', '.css': 'text/css; charset=utf-8',
	'.js': 'text/javascript; charset=utf-8', '.json': 'application/json', '.txt': 'text/plain; charset=utf-8',
	'.svg': 'image/svg+xml', '.png': 'image/png', '.jpg': 'image/jpeg', '.jpeg': 'image/jpeg', '.gif': 'image/gif', '.webp': 'image/webp',
	'.webm': 'video/webm', '.mp4': 'video/mp4', '.woff2': 'font/woff2', '.pdf': 'application/pdf',
	'.xlsx': 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet'
};

export const contentTypeOf = (name) => CONTENT_TYPES[extname(name).toLowerCase()] || 'application/octet-stream';

/** A plain file name for all systems: no folder, no hidden file, no Excel lock file (~$...). */
export function isFileName(name) {
	// eslint-disable-next-line no-control-regex
	return typeof name === 'string' && name.length <= 200 && /^(?!\.|~\$)[^/\\:*?"<>|\u0000-\u001f]+$/.test(name) && !/[. ]$/.test(name);
}

const typeOf = (name) => extname(String(name ?? '')).toLowerCase();

/** ['.svg', '.png'] for '.svg,.png' */
const acceptedTypes = (accept) => String(accept || '').split(',').map((type) => type.trim().toLowerCase()).filter(Boolean);

const namesIn = (folder) => (existsSync(folder) ? readdirSync(folder) : []);

/** The file at the address /local/<plugin>/files/<name>, or null. */
export function pluginFile(scoreboard, name) {
	if (!scoreboard?.instance || !isFileName(name)) return null;
	const file = join(scoreboard.instance.filesFolder, name);
	return existsSync(file) ? file : null;
}

/** Why a file cannot be saved, or null. */
function refusalOf({ fileName, content, accept, maxFileBytes = DEFAULT_MAX_BYTES }) {
	const types = acceptedTypes(accept);
	if (!isFileName(fileName)) return messageText('BadFileName', fileName ?? '');
	if (!types.includes(typeOf(fileName))) return messageText('FileType', types.join(', '));
	if (!content?.length) return messageText('FileEmpty', fileName);
	if (content.length > maxFileBytes) return messageText('FileTooLarge', fileName, maxFileBytes);
	return null;
}

/**
 * Delete the files that a new one replaces, once it is complete. background.PNG and background.png are two files on Linux, where
 * both are listed, and a single one on macOS and Windows, where it is the new one.
 * @param {string} folder
 * @param {string} saved the new file
 * @param {string[]} names those that it replaces, which can include it
 */
export function deleteReplaced(folder, saved, names) {
	const present = namesIn(folder);
	const isSaved = (name) => name === saved || (name.toLowerCase() === saved.toLowerCase() && !present.includes(saved));
	for (const name of names) if (present.includes(name) && !isSaved(name)) rmSync(join(folder, name));
}

/**
 * Save a file for a plugin, in the files/ folder of an instance: for an upload that the plugin handles itself, or a file that it
 * makes. An option with `upload` in config.js needs no code.
 * @param {object} file
 * @param {import('./plugin-instances.js').Instance} file.instance as given to the plugin
 * @param {string} file.fileName
 * @param {Buffer} file.content
 * @param {string} file.accept the types that are accepted, such as '.svg,.png'
 * @param {number} [file.maxFileBytes]
 * @param {string} [file.saveAs] the name to give to the file, without its type: it replaces the one with that name, of any
 *   accepted type
 * @param {boolean} [file.overwrite] true to replace a file. The options dialog asks the user, when the answer is file_exists.
 * @returns {{ success: boolean, error?: string, message?: string, confirmMessage?: string, fileName?: string, file?: string }}
 */
export function savePluginFile({ instance, fileName, content, accept, maxFileBytes, saveAs, overwrite }) {
	const refusal = refusalOf({ fileName, content, accept, maxFileBytes });
	if (refusal) return { success: false, message: refusal };

	const folder = instance.filesFolder;
	const name = saveAs ? `${saveAs}${typeOf(fileName)}` : fileName;
	const isReplaced = (other) => parse(other).name.toLowerCase() === saveAs.toLowerCase() && acceptedTypes(accept).includes(typeOf(other));
	const replaced = saveAs ? namesIn(folder).filter(isReplaced) : [];
	if (overwrite !== true && (replaced.length > 0 || existsSync(join(folder, name)))) {
		return {
			success: false, error: 'file_exists', message: messageText('FileExists', replaced[0] || name),
			...(saveAs ? { confirmMessage: messageText('ReplaceFile', replaced.join(', ')) } : {})
		};
	}

	// the previous file stays until the new one is complete
	mkdirSync(folder, { recursive: true });
	const temporary = join(folder, `.${name}.${process.pid}.tmp`);
	writeFileSync(temporary, content);
	renameSync(temporary, join(folder, name));
	deleteReplaced(folder, name, replaced);
	return { success: true, message: messageText('Uploaded', fileName), fileName: name, file: join(folder, name) };
}

/*
 * The options with `upload: { accept, maxFileBytes, saveAs }` in config.js: the user chooses an uploaded file, or uploads one.
 */

/** The choices of these options: those in config.js, such as '' for none, then the files of the right type. */
export function optionFileChoices({ config, instance }) {
	const files = instance ? namesIn(instance.filesFolder).filter(isFileName).sort((a, b) => a.localeCompare(b)) : [];
	return Object.fromEntries((config.options || []).filter((option) => option.upload).map((option) => {
		const { accept, saveAs } = option.upload;
		const names = files.filter((name) => acceptedTypes(accept).includes(typeOf(name))
			&& (!saveAs || parse(name).name.toLowerCase() === saveAs.toLowerCase()));
		return [option.key, [...new Set([...(option.options || []), ...names])].map((name) => ({ value: name, label: name || 'None' }))];
	}));
}

/**
 * Save the file uploaded for one of these options, with the rules in config.js, unless the plugin refuses what is in it: its
 * `checkUpload({ key, fileName, content, instance })` returns the reason. The option then has the file as its value.
 */
export async function saveOptionFile(scoreboard, { uploadOption: key, fileName, fileContent, overwrite, ...values }) {
	const { instance, config } = scoreboard;
	const option = config.options?.find((candidate) => candidate.upload && candidate.key === key);
	if (!option || !instance) return { success: false, message: `${key ?? ''} is not an option with an upload.` };
	const file = { fileName, content: Buffer.from(String(fileContent ?? ''), 'base64') };
	const refusal = refusalOf({ ...option.upload, ...file }) || await scoreboard.checkUpload?.({ key, ...file });
	if (refusal) return { success: false, message: refusal };
	const result = savePluginFile({ ...option.upload, ...file, instance, overwrite });
	if (!result.success) return result;
	const saved = result.fileName;
	let value = saved;
	if (option.type === 'ordered-list') {
		const list = parseOrderedList(values[key] || '[]');
		value = JSON.stringify(list.includes(saved) ? list : [...list, saved]);
	}
	return { success: true, message: result.message, fileName: saved, optionChoices: optionFileChoices(scoreboard), optionValues: { [key]: value } };
}
