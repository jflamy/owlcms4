/**
 * The format of the saved settings (config-override.json5). `options` has the defaults, `platforms` has a section for each platform
 * with only what is different there. A section is empty when the platform only has the defaults:
 *
 *   {
 *     name: 'Senior Open',
 *     options: [{ key: 'language', default: 'fr' }, { key: 'camera', default: '', perPlatform: true }],
 *     platforms: { A: { camera: 'C2' }, B: {} }
 *   }
 *
 * In memory, each option has the values of its platforms: { key: 'camera', default: '', platforms: { A: 'C2' } }. The files of
 * Tracker 3.6.0 and of the 4.0.0 pre-releases are written that way. They are still read, and any write converts the whole file.
 */

import { defaultOf } from '../plugin-instances.js';

const isObject = (value) => Boolean(value) && typeof value === 'object' && !Array.isArray(value);
const byName = (a, b) => a.localeCompare(b, undefined, { numeric: true });
const has = (object, key) => Object.prototype.hasOwnProperty.call(object, key);

/**
 * What is saved, from the content of a file in either format.
 * @param {object | null} content the parsed file
 * @returns {{ settings: object, options: object[], platforms: string[] }} settings: what the file has besides the options, such as
 *   the name of an instance; platforms: the names of those that the file has something for, or an empty section
 */
export function readSettings(content) {
	const { options, platforms, ...settings } = isObject(content) ? content : {};
	const entries = new Map((Array.isArray(options) ? options : []).filter((option) => option?.key)
		.map(({ perPlatform, ...entry }) => [entry.key, entry]));
	for (const [fop, section] of Object.entries(isObject(platforms) ? platforms : {})) {
		for (const [key, value] of Object.entries(isObject(section) ? section : {})) {
			const entry = entries.get(key) || { key };
			entries.set(key, { ...entry, platforms: { ...entry.platforms, [fop]: value } });
		}
	}
	const names = new Set([...entries.values()].flatMap((entry) => Object.keys(entry.platforms || {})));
	for (const fop of Object.keys(isObject(platforms) ? platforms : {})) names.add(fop);
	return { settings, options: [...entries.values()], platforms: [...names].sort(byName) };
}

/**
 * The content of a file, always in the current format. Values are compared as they are stored: an encrypted password is never
 * the same as the default, so one that cannot be read on this computer is kept.
 *
 * All the perPlatform options are listed with their default. A platform that has nothing of its own then keeps the same values
 * if a new version of the plugin has other defaults.
 *
 * There is a section for each platform of OWLCMS, and for the others that have values: these are only removed by the user.
 *
 * @param {{ settings?: object, options: object[], platforms?: string[] }} saved as given by readSettings
 * @param {object[]} [declared] the options that the plugin declares
 * @param {string[] | null} [fops] the platforms of OWLCMS; when they are not known, the sections stay those of `saved`
 */
export function settingsContent({ settings = {}, options, platforms: savedPlatforms = [] }, declared = [], fops = null) {
	const perPlatform = new Map(declared.filter((option) => option?.key && option.perPlatform).map((option) => [option.key, option]));
	const saved = new Set(options.map(({ key }) => key));
	const entries = [...options, ...[...perPlatform.keys()].filter((key) => !saved.has(key)).map((key) => ({ key }))];

	const listed = [];
	const sections = new Map(perPlatform.size > 0 ? (fops || savedPlatforms).map((fop) => [fop, {}]) : []);
	for (const { platforms, ...entry } of entries) {
		const option = perPlatform.get(entry.key);
		if (option && !has(entry, 'default')) entry.default = defaultOf(option);
		if (has(entry, 'default')) listed.push({ ...entry, ...(option ? { perPlatform: true } : {}) });
		for (const [fop, value] of Object.entries(platforms || {})) {
			if (has(entry, 'default') && value === entry.default) continue;
			sections.set(fop, { ...sections.get(fop), [entry.key]: value });
		}
	}
	const sorted = [...sections].sort(([a], [b]) => byName(a, b));
	return { ...settings, options: listed, ...(sorted.length > 0 ? { platforms: Object.fromEntries(sorted) } : {}) };
}
