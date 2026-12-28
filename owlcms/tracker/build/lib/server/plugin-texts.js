import { competitionHub } from './competition-hub.js';
import { textsFor } from './plugin-translations.js';
import { EXISTING_TEXTS, mapDialogTexts, translateEnglish } from '../option-texts.js';
import { interfaceLanguage } from '../home-texts.js';

/** The home page and the pages of the plugins name their language in this header when they call an action */
export const LANGUAGE_HEADER = 'x-tracker-language';

/** The texts of OWLCMS in a language, with those of the plugin on top when it has a translations.xlsx */
export function textsOf(chosen, translations = null) {
	const language = interfaceLanguage(chosen) || 'en';
	const received = competitionHub.getTranslations?.({ locale: language }) || {};
	return translations ? { ...received, ...textsFor(translations, language) } : received;
}

/** the texts of a plugin are written in English: the function that translates them */
function translator(language, translations) {
	const english = textsOf('en', translations);
	const wanted = textsOf(language, translations);
	return (text) => translateEnglish(text, english, wanted);
}

/** a text written in English, such as a message made with messageText, in a language */
export const translatedText = (text, language, translations) => translator(language, translations)(text);

/** the configuration of a plugin with the texts of its options dialog in a language */
export const translatedDialog = (config, language, translations) => mapDialogTexts(config, translator(language, translations));

/**
 * The answer of an action, with what the user sees in a language: the messages, the labels of the choices and the state of the
 * files. `error` is a code, and the values of the choices are what is saved: they stay as they are.
 */
export function translatedResult(result, language, translations) {
	if (!language || !result || typeof result !== 'object') return result;
	const translate = translator(language, translations);
	const translated = { ...result };
	for (const field of ['message', 'confirmMessage', 'lastError']) {
		if (typeof result[field] === 'string') translated[field] = translate(result[field]);
	}
	// a choice without a label of its own is data, such as the name of a team or of a file
	const choice = (item) => {
		if (Array.isArray(item?.options)) return { ...item, group: translate(item.group), options: item.options.map(choice) };
		return item?.label && item.label !== item.value ? { ...item, label: translate(item.label) } : item;
	};
	const changeAll = (object, change) => Object.fromEntries(Object.entries(object).map(([key, value]) => [key, change(value)]));
	if (result.optionChoices) translated.optionChoices = changeAll(result.optionChoices, (list) => (Array.isArray(list) ? list.map(choice) : list));
	if (result.uploads) translated.uploads = changeAll(result.uploads, (state) => (state?.status ? { ...state, status: translate(state.status) } : state));
	return translated;
}

/**
 * The texts of a page, in a language.
 * @param {Record<string, string>} texts the English of the page by key, as in the texts.js of its plugin
 * @param {string} language
 * @param {{ translations?: object }} [instance] as given to the plugin: it has the translations of the plugin
 * @returns {Record<string, string>} the same keys; the English is kept for a text that has no translation
 */
export function pageTexts(texts, language, instance) {
	const received = textsOf(language, instance?.translations);
	return Object.fromEntries(Object.entries(texts).map(([key, english]) => {
		const existing = Object.hasOwn(EXISTING_TEXTS, english) && received[EXISTING_TEXTS[english]];
		return [key, received[key] || existing || english];
	}));
}
