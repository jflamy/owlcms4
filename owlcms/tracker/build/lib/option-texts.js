/**
 * The texts that a plugin writes in English: those of its options dialog, in config.js, and the messages of its actions.
 *
 * They are found by their English, so a plugin only writes English. OWLCMS has the English and the translations under keys that
 * start with Tracker.Option. and Tracker.Message.; `npm run translations` chooses the keys of the options from their names. A
 * text that is not found, such as one that the user has changed, is shown as written.
 *
 * A plugin that is not part of the tracker has the same keys in a file of its own: see server/plugin-translations.js.
 */

export const OPTION_PREFIX = 'Tracker.Option.';
export const MESSAGE_PREFIX = 'Tracker.Message.';

/** the English texts that OWLCMS already has under its own keys, with the same meaning */
export const EXISTING_TEXTS = {
	'Add': 'Add',
	'All': 'Tracker.Home.All',
	'Athlete': 'Athlete',
	'Athletes': 'Athletes',
	'Break': 'Break',
	'Break Timer': 'BreakButton.Caption',
	'Cancel': 'Cancel',
	'Challenge': 'PublicMsg.CHALLENGE',
	'Checkpoints': 'Tracker.Card.checkpoints.name',
	'Clean & Jerk': 'Clean_and_Jerk',
	'Close': 'Close',
	'Coaches': 'Coaches',
	'Current': 'Current',
	'Delete': 'Delete',
	'Download': 'Download',
	'Error': 'Error',
	'Event': 'RecordEvent.EventTitle',
	'Gender': 'Gender',
	'Export Results': 'Tracker.Home.ExportResults',
	'Export the team results to Excel': 'Tracker.Home.ExportHelp',
	'General': 'Tracker.Home.General',
	'Good Lift': 'JuryDialog.GoodLiftLabel',
	'Jury Deliberation': 'PublicMsg.JuryDeliberation',
	'Jury Vote': 'PublicMsg.JuryVote',
	'Language': 'Tracker.Home.Language',
	'Medal Ceremony': 'PublicMsg.Medals',
	'Men': 'Gender.Men',
	'Mixed': 'Gender.Mixed',
	'No': 'Tracker.Home.No',
	'No Lift': 'JuryDialog.BadLiftLabel',
	'None': 'Tracker.Home.None',
	'Notes': 'Notes',
	'Officials': 'Officials',
	'Open': 'Tracker.Home.Open',
	'Options': 'Tracker.Home.Options',
	'Platform': 'Platform',
	'Points': 'Scoreboard.Points',
	'Refresh': 'Refresh',
	'Replay': 'PublicMsg.Replay',
	'Replays': 'Tracker.Card.replays.name',
	'Requested Weight': 'Requested_weight',
	'Save': 'Save',
	'Scoring System': 'Championship.scoringSystem',
	'Session': 'Session',
	'Show Records': 'DisplayParameters.ShowRecords',
	'Snatch': 'Snatch',
	'Start': 'Simulation.Start',
	'Status': 'RecordEvent.Status',
	'Stop': 'Simulation.Stop',
	'Team Points': 'Championship.TeamPoints',
	'Technical Officials': 'TechnicalOfficials',
	'Time': 'Books.Time',
	'Upload': 'Tracker.Home.Upload',
	'Women': 'Gender.Women',
	'Yes': 'Tracker.Home.Yes'
};

const capitalised = (text) => text.charAt(0).toUpperCase() + text.slice(1);

/**
 * A copy of a configuration with other texts in its options dialog.
 * @param {object} config
 * @param {(english: string, name: string) => string} text gives the text to use; name is the end of its key, if it needs one
 */
export function mapDialogTexts(config, text) {
	const change = (object, names) => {
		const result = { ...object };
		for (const [field, name] of Object.entries(names)) {
			if (typeof object[field] === 'string' && object[field].trim() !== '') result[field] = text(object[field], name);
		}
		return result;
	};
	const changeButton = (button) => {
		const name = `action.${button.action}`;
		const result = change(button, { label: name, title: `${name}.help`, question: `${name}.question` });
		if (button.prompt) result.prompt = change(button.prompt, { question: `${name}.prompt` });
		return result;
	};
	const changeAll = (object, name) => Object.fromEntries(Object.entries(object).map(([key, english]) => [key, text(english, name(key))]));

	// the label of a tab is on any of its options, or else it is the name of the group
	const labelOfGroup = new Map((config.options || []).filter((option) => option.group && option.groupLabel).map((option) => [option.group, option.groupLabel]));

	const result = change(config, { uploadsLabel: 'uploads' });
	if (Array.isArray(config.options)) {
		result.options = config.options.map((option) => {
			const changed = change(option, { label: option.key, description: `${option.key}.help` });
			if (option.group) changed.groupLabel = text(capitalised(labelOfGroup.get(option.group) || option.group), `group.${option.group}`);
			if (option.choiceLabels) changed.choiceLabels = changeAll(option.choiceLabels, (value) => `${option.key}.${value.replace(/[^\p{L}\p{N}]+/gu, '-').replace(/^-|-$/g, '') || 'none'}`);
			if (option.actions) changed.actions = option.actions.map(changeButton);
			return changed;
		});
	}
	if (config.uploads) result.uploads = config.uploads.map((upload) => change(upload, { label: `upload.${upload.key}` }));
	if (config.uploadActions) result.uploadActions = config.uploadActions.map(changeButton);
	if (config.modalActions) result.modalActions = config.modalActions.map(changeButton);
	if (config.modalLabels) result.modalLabels = changeAll(config.modalLabels, (key) => `label.${key}`);
	return result;
}

const escaped = (text) => text.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');

/** the English texts that OWLCMS has: by text, and those that have values, as patterns */
function indexOf(english) {
	const keys = new Map();
	const patterns = [];
	for (const [key, text] of Object.entries(english)) {
		if (!text || !(key.startsWith(OPTION_PREFIX) || key.startsWith(MESSAGE_PREFIX))) continue;
		if (!keys.has(text)) keys.set(text, key);
		if (key.startsWith(MESSAGE_PREFIX) && /\{\d+\}/.test(text)) {
			const places = [];
			const source = text.split(/(\{\d+\})/).map((part) => {
				const place = /^\{(\d+)\}$/.exec(part);
				if (!place) return escaped(part);
				places.push(Number(place[1]));
				return '([\\s\\S]+?)';
			}).join('');
			patterns.push({ key, places, pattern: new RegExp(`^${source}$`), fixed: text.replace(/\{\d+\}/g, '').length });
		}
	}
	// the most precise first
	patterns.sort((a, b) => b.fixed - a.fixed);
	return { keys, patterns };
}

const indexes = new WeakMap();

/**
 * The translation of a text written in English by a plugin, or the text itself.
 * @param {string} text
 * @param {Record<string, string>} english the texts of OWLCMS in English
 * @param {Record<string, string>} translations the texts of OWLCMS in the language that is wanted
 */
export function translateEnglish(text, english, translations) {
	if (typeof text !== 'string' || !text || english === translations) return text;
	if (!indexes.has(english)) indexes.set(english, indexOf(english));
	const { keys, patterns } = indexes.get(english);
	const existing = Object.hasOwn(EXISTING_TEXTS, text) ? EXISTING_TEXTS[text] : undefined;
	const exact = translations[keys.get(text)] || translations[existing];
	if (exact) return exact;
	for (const { key, places, pattern } of patterns) {
		const found = translations[key] && pattern.exec(text);
		if (!found) continue;
		// a value can also be a text of the plugin, such as the label of a file
		const values = Object.fromEntries(places.map((place, index) => [place, translateEnglish(found[index + 1], english, translations)]));
		return translations[key].replace(/\{(\d+)\}/g, (placeholder, place) => values[place] ?? placeholder);
	}
	return text;
}
