/**
 * The files that a user can upload to a plugin of the plugins folder, and download: they are in its files/ folder, without
 * subfolders, and at the address /local/<plugin>/files/<name>. Nothing else in the folder of a plugin has an address.
 */

import AdmZip from 'adm-zip';
import { existsSync, mkdirSync, renameSync, rmSync, writeFileSync } from 'node:fs';
import { basename, dirname, extname, join } from 'node:path';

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

/** The files/ folder of a plugin, given the folder of the plugin. */
export const filesFolderOf = (pluginFolder) => join(pluginFolder, 'files');

/** The file at the address /local/<plugin>/files/<name>, or null. The plugins of the build have no such address. */
export function pluginFile(scoreboard, name) {
	if (!scoreboard?.runtimePaths?.dropin || !isFileName(name)) return null;
	const file = join(filesFolderOf(scoreboard.runtimePaths.sourceDir), name);
	return existsSync(file) ? file : null;
}

/**
 * Save an uploaded file in the files/ folder of a plugin. A plugin calls this from its handleAction, after checking what is
 * in the file, and gives the answer back to the tracker, which asks the user before replacing a file.
 * @param {object} upload
 * @param {string} upload.folder the files/ folder of the plugin
 * @param {string} upload.fileName
 * @param {Buffer} upload.content
 * @param {boolean} [upload.overwrite] true once the user has confirmed
 * @param {string[]} upload.types the types that are accepted, such as ['.xlsx']
 * @param {number} [upload.maxFileBytes]
 * @returns {{ success: boolean, error?: string, message?: string, file?: string }}
 */
export function savePluginFile({ folder, fileName, content, overwrite, types, maxFileBytes = DEFAULT_MAX_BYTES }) {
	if (!isFileName(fileName)) return { success: false, message: `"${fileName ?? ''}" cannot be used as a file name.` };
	if (!types.includes(extname(fileName).toLowerCase())) return { success: false, message: `Please choose a file of type ${types.join(', ')}.` };
	if (!content?.length) return { success: false, message: `${fileName} is empty.` };
	if (content.length > maxFileBytes) return { success: false, message: `${fileName} is too large (maximum ${maxFileBytes} bytes).` };

	const file = join(folder, fileName);
	if (existsSync(file) && overwrite !== true) return { success: false, error: 'file_exists', message: `${fileName} already exists.` };

	// the previous file stays until the new one is complete
	mkdirSync(folder, { recursive: true });
	const temporary = join(folder, `.${fileName}.${process.pid}.tmp`);
	writeFileSync(temporary, content);
	renameSync(temporary, file);
	return { success: true, message: `Uploaded ${fileName}`, file };
}

/** A name of folder for the extension of a meet, which is also its address: Coupe d'été 2026 gives coupe-d-ete-2026-<suffix> */
export function extensionFolderName(meetName, suffix) {
	const name = String(meetName || '').normalize('NFD').replace(/\p{M}/gu, '').toLowerCase().replace(/[^a-z0-9]+/g, '-').replace(/^-|-$/g, '');
	return `${name || 'my-competition'}-${suffix}`;
}

/*
 * Copies of a plugin. The entries are its config.js and files: [{ name: 'config.js' | 'files/<name>', content }].
 */

/** A config.js with another name for the plugin: the first name in it is that of the plugin. */
export const renamePlugin = (config, title) => config.replace(
	/(\bname["']?\s*:\s*)("(?:[^"\\\n]|\\.)*"|'(?:[^'\\\n]|\\.)*')/, (_match, start) => start + JSON.stringify(title)
);

/** The copy as a zip file, with its folder in it. @returns {Buffer} */
export function pluginZip(folderName, entries) {
	const zip = new AdmZip();
	for (const { name, content } of entries) zip.addFile(`${folderName}/${name}`, content);
	return zip.toBuffer();
}

/** The copy as a new folder. It has its name only once it is complete, because the tracker reads the plugins at any time. */
export function createPluginFolder(folder, entries) {
	const temporary = join(dirname(folder), `.${basename(folder)}.tmp`);
	rmSync(temporary, { recursive: true, force: true });
	try {
		mkdirSync(join(temporary, 'files'), { recursive: true });
		for (const { name, content } of entries) writeFileSync(join(temporary, name), content);
		renameSync(temporary, folder);
	} finally {
		rmSync(temporary, { recursive: true, force: true });
	}
}
