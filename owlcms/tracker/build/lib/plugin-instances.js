/** For the home page: the competitions of the plugins that have a copy of their settings for each (config.instances). */

/** the competitions of a card, by name */
export function instancesOf(scoreboards, card) {
	return scoreboards.filter((scoreboard) => scoreboard.instanceOf === card.type)
		.sort((a, b) => a.instanceName.localeCompare(b.instanceName, undefined, { numeric: true }));
}

/** the one chosen on the card, or else the first one; null when there is none */
export function chosenInstance(scoreboards, card, chosen) {
	const instances = instancesOf(scoreboards, card);
	return instances.find((instance) => instance.type === chosen[card.type]) || instances[0] || null;
}

/** whether what is typed in a dialog is different from what is saved. A field that has never been filled is the same as an empty one. */
export function hasUnsavedChanges(options, values = {}, saved = {}) {
	return options.some(({ key }) => (values[key] ?? '') !== (saved[key] ?? ''));
}

/** Whether a value is given to the server. An empty text, choice or password is one: it replaces what is saved. */
export function isSent(option, value) {
	if (value === undefined || value === null) return false;
	return value !== '' || Boolean(option && option.type !== 'number');
}
