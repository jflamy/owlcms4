/**
 * Run an upload action, retaining the chosen bytes for a confirmed retry.
 * The server must independently enforce size, type and overwrite rules. Its answer can give the question to ask before
 * replacing a file, as `confirmMessage`.
 */
export async function runUploadAction({ action, options, pickFile, readFile, call, confirm }) {
	const file = await pickFile(action.accept);
	if (!file) return null;
	if (action.maxFileBytes !== undefined && (!Number.isSafeInteger(action.maxFileBytes) || action.maxFileBytes < 0)) {
		throw new Error('Invalid upload size limit.');
	}
	if (action.maxFileBytes !== undefined && file.size > action.maxFileBytes) {
		throw new Error(`File is too large (maximum ${action.maxFileBytes} bytes).`);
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
