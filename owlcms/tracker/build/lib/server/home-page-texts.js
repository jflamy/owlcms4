import { competitionHub } from './competition-hub.js';
import { textsFor } from './plugin-translations.js';
import { CATEGORY_TEXTS, HOME_TEXTS, OWLCMS_TEXTS, WAITING_KEY, cardKeys, interfaceLanguage } from '../home-texts.js';
// Node loads this file as it is for the plugins of the plugins folder: it needs the type
import waitingTexts from './waiting-texts.json' with { type: 'json' };

/** the choice made in the drop-down of the home page */
export const LANGUAGE_COOKIE = 'tracker-language';

/** the time given to the translations to arrive after the database, before the page is shown in English */
export const TRANSLATIONS_WAIT_MS = 10000;

// what the browsers call Norwegian
const SAME_LANGUAGE = { nb: 'no', nn: 'no' };

/** The available language for a request such as fr, fr_CA or fr-CA: itself, or its language, or a variant of it; or null. */
export function matchLanguage(requested, available) {
	const [language, ...variant] = String(requested || '').trim().split(/[-_]/);
	if (!language) return null;
	const base = SAME_LANGUAGE[language.toLowerCase()] || language.toLowerCase();
	const wanted = [base, ...variant].join('_').toLowerCase();
	return available.find((locale) => locale.toLowerCase() === wanted)
		|| available.find((locale) => locale === base)
		|| available.find((locale) => locale.startsWith(`${base}_`))
		|| null;
}

/** the languages of the browser, the preferred one first */
function browserLanguages(acceptLanguage) {
	return String(acceptLanguage || '').split(',')
		.map((entry) => {
			const [language, ...parameters] = entry.trim().split(';');
			const quality = parameters.map((parameter) => parameter.trim()).find((parameter) => parameter.startsWith('q='));
			return { language, quality: quality ? Number(quality.slice(2)) || 0 : 1 };
		})
		.filter(({ language, quality }) => language && language !== '*' && quality > 0)
		.sort((a, b) => b.quality - a.quality)
		.map(({ language }) => language);
}

/**
 * The language of the home page: the address, the last choice in the drop-down, the one chosen in the control panel (which
 * gives it to the programs that it starts, as OWLCMS_LOCALE), the browser, English.
 */
export function homePageLanguage({ requested, saved, acceptLanguage, installed = process.env.OWLCMS_LOCALE }, available = pageLanguages()) {
	for (const language of [requested, saved, installed, ...browserLanguages(acceptLanguage)]) {
		const match = matchLanguage(language, available);
		if (match) return match;
	}
	return 'en';
}

/** The languages of OWLCMS, or else those of the waiting message. "ia" is not a language: that column of the sheet has line numbers. */
export function pageLanguages() {
	const received = competitionHub.getAvailableLocales().filter((locale) => locale !== 'ia');
	return received.length > 0 ? received : Object.keys(waitingTexts);
}

/** The text in a language, or else the English. The hub has already completed the regional languages with their base one. */
function translated(key, chosen, english, own = null) {
	const locale = interfaceLanguage(chosen);
	const text = textsFor(own, locale)[key];
	if (text) return text;
	const received = competitionHub.getAvailableLocales().includes(locale) ? competitionHub.getTranslations({ locale }) : {};
	return received[key] || english;
}

/** The message of all the pages while there is no data from OWLCMS; the tracker has its own copy for when nothing was received. */
export function waitingMessage(chosen) {
	const language = interfaceLanguage(chosen);
	return competitionHub.getTranslations({ locale: language })?.[WAITING_KEY]
		|| waitingTexts[matchLanguage(language, Object.keys(waitingTexts))]
		|| OWLCMS_TEXTS[WAITING_KEY];
}

/** all the texts of the page itself, by key */
export function homeTexts(locale) {
	const texts = Object.fromEntries(Object.entries({ ...OWLCMS_TEXTS, ...HOME_TEXTS })
		.map(([key, english]) => [key, translated(key, locale, english)]));
	texts[WAITING_KEY] = waitingMessage(locale);
	return texts;
}

/**
 * The name and the description of a card. `standard` is the configuration that is delivered for a standard plugin: a text that
 * the user has changed is shown as written. `own` are the translations that the plugin brings with it.
 */
export function cardTexts(type, config, standard, locale, own = null) {
	const keys = cardKeys(type, config);
	const text = (field) => (standard && standard[field] !== config[field]
		? config[field]
		: translated(keys[field], locale, config[field], own));
	return { name: text('name'), description: text('description') };
}

/** the sections with their titles; a title chosen by the user in plugins/categories.json is shown as written */
export function translatedSections(sections, locale) {
	return sections.map((section) => {
		const text = CATEGORY_TEXTS[section.category];
		return text && text.english === section.title
			? { ...section, title: translated(text.key, locale, text.english) }
			: section;
	});
}

/**
 * Whether the cards can be shown: the database and the translations are there. If the translations do not come after the
 * database, the page is shown in English; `retryIn` is the time left before that.
 */
export function homePageState(now = Date.now()) {
	if (competitionHub.isReady()) return { ready: true };
	const database = competitionHub.getDatabaseState();
	const received = competitionHub.lastDatabaseLoad;
	if (!received || !(database?.competition || Array.isArray(database?.athletes))) return { ready: false };
	const retryIn = received + TRANSLATIONS_WAIT_MS - now;
	return retryIn > 0 ? { ready: false, retryIn } : { ready: true };
}
