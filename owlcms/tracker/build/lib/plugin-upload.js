/**
 * Uploading a file to a plugin.
 *
 * An option of config.js with `upload: { accept: '.svg,.png', maxFileBytes, saveAs }` lets the user choose one of the files
 * that were uploaded, or upload one. The options dialog has the button for it. The page of a plugin can also have one, that calls
 * uploadFile. Tracker saves the file and applies the same rules again on the server: see plugin-files.js.
 */

import { messageText } from './message-texts.js';

/** Action names of the tracker, for the options that have `upload` */
export const LIST_FILES = 'listOptionFiles';
export const SAVE_FILE = 'saveOptionFile';

/** What the options dialog needs for an option with `upload`: its choices, and its button. */
export function withUploadButton(option) {
	if (!option?.upload) return option;
	const button = {
		action: SAVE_FILE, label: 'Upload', title: messageText('UploadFile', option.upload.accept), upload: true, confirmOverwrite: true,
		accept: option.upload.accept, maxFileBytes: option.upload.maxFileBytes, params: { uploadOption: option.key }
	};
	return { refreshButton: false, ...option, refreshAction: LIST_FILES, actions: [...(option.actions || []), button] };
}

/** The address of an uploaded file, for the page of a plugin. '' when there is no name. */
export const fileUrl = (scoreboardType, name) => (name
	? `/local/${scoreboardType.split('/').map(encodeURIComponent).join('/')}/files/${encodeURIComponent(name)}` : '');

/**
 * Let the user choose a file and upload it, from a button of the page of a plugin. It checks the type and the size, and asks
 * before replacing a file. The page receives scoreboardType and config from Tracker.
 * @param {object} upload
 * @param {string} upload.scoreboardType
 * @param {object} upload.config
 * @param {string} upload.key the option with `upload` that gives the types and the size
 * @returns {Promise<{ success: boolean, message: string, fileName?: string, url?: string }|null>} null when the user cancelled
 */
export async function uploadFile({ scoreboardType, config, key }) {
	const option = config?.options?.find((candidate) => candidate.key === key && candidate.upload);
	if (!option) throw new Error(`The option ${key} of ${scoreboardType} has no upload in config.js`);
	const action = withUploadButton(option).actions.at(-1);
	const call = async (values) => {
		const response = await fetch(`/api/plugin-action?${new URLSearchParams({ plugin: scoreboardType, action: SAVE_FILE })}`, {
			method: 'POST', headers: { 'content-type': 'application/json' }, body: JSON.stringify(values)
		});
		return response.json();
	};
	try {
		const result = await runUploadAction({ action, options: {}, call });
		return result?.success ? { success: true, message: result.message, fileName: result.fileName, url: fileUrl(scoreboardType, result.fileName) } : result;
	} catch (error) {
		return { success: false, message: error.message };
	}
}

/** Let the user choose a file; resolves to null if the choice is cancelled. */
export function pickFile(accept) {
	return new Promise((resolve) => {
		const input = document.createElement('input');
		input.type = 'file';
		if (accept) input.accept = accept;
		input.addEventListener('change', () => resolve(input.files?.[0] || null), { once: true });
		input.addEventListener('cancel', () => resolve(null), { once: true });
		input.click();
	});
}

async function fileToBase64(file) {
	const bytes = new Uint8Array(await file.arrayBuffer());
	let binary = '';
	for (let i = 0; i < bytes.length; i += 0x8000) {
		binary += String.fromCharCode(...bytes.subarray(i, i + 0x8000));
	}
	return btoa(binary);
}

/** Ask before replacing a file. The question can come from the server. */
export const confirmReplace = (name, question) => window.confirm(question || `A file named "${name}" already exists. Overwrite it?`);

/**
 * Run an upload action, retaining the chosen bytes for a confirmed retry.
 * The server must independently enforce size, type and overwrite rules. Its answer can give the question to ask before
 * replacing a file, as `confirmMessage`.
 */
export async function runUploadAction({ action, options, call, pickFile: pick = pickFile, readFile = fileToBase64, confirm = confirmReplace }) {
	const file = await pick(action.accept);
	if (!file) return null;
	if (action.maxFileBytes !== undefined && (!Number.isSafeInteger(action.maxFileBytes) || action.maxFileBytes < 0)) {
		throw new Error('Invalid upload size limit.');
	}
	if (action.maxFileBytes !== undefined && file.size > action.maxFileBytes) {
		throw new Error(messageText('FileTooLarge', file.name, action.maxFileBytes));
	}
	const values = { ...options, ...action.params, fileName: file.name, fileContent: await readFile(file) };
	if (action.confirmOverwrite) values.overwrite = false;
	let result = await call(values, action.confirmOverwrite ? ['file_exists'] : []);
	if (action.confirmOverwrite && result?.error === 'file_exists') {
		const question = result.confirmMessage ? [result.confirmMessage] : [];
		if (!await confirm(file.name, ...question)) return null;
		result = await call({ ...values, overwrite: true }, []);
	}
	return result;
}

/** Only declared option keys and values of the matching primitive type can be updated. */
export function returnedOptionValues(definitions, values) {
	if (!values || typeof values !== 'object' || Array.isArray(values)) return {};
	const result = {};
	for (const option of definitions || []) {
		if (!Object.hasOwn(values, option.key)) continue;
		const value = values[option.key];
		const expected = option.type === 'boolean' ? 'boolean' : option.type === 'number' ? 'number' : 'string';
		if (typeof value === expected && (expected !== 'number' || Number.isFinite(value))) result[option.key] = value;
	}
	return result;
}
