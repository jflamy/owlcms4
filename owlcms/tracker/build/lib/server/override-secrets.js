/**
 * Saved plugin defaults (config-override.json5) and their secrets.
 *
 * Options declared with `type: 'password'` are encrypted with the key in ~/.owlcms/tracker.aes when written, and
 * decrypted when the registry reads them, so plugins only ever see plain values.
 */

import { mkdirSync, writeFileSync } from 'node:fs';
import { dirname } from 'node:path';
import { decryptSecret, encryptSecret, isEncrypted } from './secret-store.js';
import { readSettings, settingsContent } from './settings-format.js';

const OVERRIDE_HEADER = [
	'// Runtime default overrides for this plugin.',
	'// options has the default of each option. Only the options declared in the config.js of the plugin are read.',
	'// platforms has a section for each platform, with what is different there, for the options that are perPlatform.',
	'// name is that of a competition, when the plugin has a copy of its settings for each.',
	'// Password options are encrypted with ~/.owlcms/tracker.aes.',
	'// JSON5 syntax: comments and trailing commas are allowed.',
	''
].join('\n');

export const overrideFileText = (payload) => `${OVERRIDE_HEADER}${JSON.stringify(payload, null, 2)}\n`;

export function writeOverrideFile(writePath, payload) {
	mkdirSync(dirname(writePath), { recursive: true });
	writeFileSync(writePath, overrideFileText(payload), 'utf8');
}

/** The value to write for an option: encrypted for password options, unchanged otherwise. */
export function valueForStorage(option, value) {
	return option?.type === 'password' ? encryptSecret(value) : value;
}

/**
 * What is saved for the options once `suppliedOptions` are, secrets encrypted. This is the form used in memory: see
 * settings-format.js for that of the file.
 * An option declared `perPlatform: true` is saved for the platform `fop` only, when one is given; the values saved
 * for the other platforms, and the options not supplied, are kept as `stored` has them.
 *
 * @param {Array} declaredOptions the options the plugin declares
 * @param {Map<string, object>} stored the entries of the file as it is, by key
 * @param {object} suppliedOptions the values to save, by key
 * @param {string} fop the platform the values were chosen for, or '' for all platforms
 */
export function savedOptionEntries(declaredOptions, stored, suppliedOptions, fop = '') {
	const savedKeys = [];
	const entries = declaredOptions.filter((opt) => opt?.key).map((opt) => {
		const previous = stored.get(opt.key);
		if (!Object.prototype.hasOwnProperty.call(suppliedOptions, opt.key)) return previous || null;
		savedKeys.push(opt.key);
		const value = valueForStorage(opt, suppliedOptions[opt.key]);
		if (opt.perPlatform && fop) {
			return {
				key: opt.key,
				...(previous && Object.prototype.hasOwnProperty.call(previous, 'default') ? { default: previous.default } : {}),
				platforms: { ...(previous?.platforms || {}), [fop]: value }
			};
		}
		return { key: opt.key, default: value, ...(previous?.platforms ? { platforms: previous.platforms } : {}) };
	});
	return { savedKeys, payload: { options: entries.filter(Boolean) } };
}

/** A saved default that cannot be decrypted here becomes empty, so the user is asked to type it again. */
export function revealSecretDefault(key, value) {
	try {
		return decryptSecret(value);
	} catch (err) {
		console.warn(`[ScoreboardRegistry] Option ${key}: ${err.message}`);
		return '';
	}
}

/**
 * Encrypts the passwords that are in plain text, such as those typed in the file, and rewrites the file.
 *
 * @param {{path: string, config: object}} override the parsed override file; its config is updated
 * @param {{options?: Array}} config the plugin configuration that declares the option types
 */
export function protectStoredSecrets(override, config) {
	const passwordKeys = new Set(
		(config?.options || []).filter((option) => option?.type === 'password' && option.key).map((option) => option.key)
	);
	let changed = false;
	const protect = (value) => {
		if (typeof value !== 'string' || value.trim() === '' || isEncrypted(value)) return value;
		changed = true;
		return encryptSecret(value);
	};
	try {
		const { settings, options, platforms } = readSettings(override.config);
		const encrypted = options.map((option) => (!passwordKeys.has(option.key) ? option : {
			...option,
			...('default' in option ? { default: protect(option.default) } : {}),
			...(option.platforms
				? { platforms: Object.fromEntries(Object.entries(option.platforms).map(([fop, value]) => [fop, protect(value)])) }
				: {})
		}));
		if (!changed) return;
		override.config = settingsContent({ settings, options: encrypted, platforms }, config?.options);
		writeOverrideFile(override.path, override.config);
		console.log(`[ScoreboardRegistry] Encrypted saved secrets in ${override.path}`);
	} catch (err) {
		console.warn(`[ScoreboardRegistry] Could not encrypt saved secrets in ${override.path}: ${err.message}`);
	}
}
