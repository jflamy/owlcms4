import { fillText } from './home-texts.js';

/**
 * The texts of the page of a plugin. The keys and the English are in the texts.js of the plugin; the server gives the
 * translations with pageTexts, of server/plugin-texts.js.
 * @param {string} prefix the start of the keys, such as Tracker.Replays.
 * @param {Record<string, string>} english the texts.js of the plugin
 * @param {Record<string, string>} [translated] from the server
 * @returns {(name: string, ...values: any[]) => string} the text with this name, with its values
 */
export function pageTranslator(prefix, english, translated = {}) {
	return (name, ...values) => fillText(translated[prefix + name] ?? english[prefix + name] ?? name, ...values);
}
