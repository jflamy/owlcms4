/** For the home page: the instances of the plugins that can have several, each with its own settings (config.instances). */

/** the instances of a card, by name */
export function instancesOf(scoreboards, card) {
	return scoreboards.filter((scoreboard) => scoreboard.instanceOf === card.type)
		.sort((a, b) => a.instanceName.localeCompare(b.instanceName, undefined, { numeric: true }));
}

/** the one chosen on the card, or else the first one; null when there is none */
export function chosenInstance(scoreboards, card, chosen) {
	const instances = instancesOf(scoreboards, card);
	return instances.find((instance) => instance.type === chosen[card.type]) || instances[0] || null;
}

/** Whether a plugin has a page for each platform. */
export function usesPlatforms(scoreboard) {
	return scoreboard?.fopRequired !== false && !scoreboard?.standalone;
}

/** Whether some options are saved per platform (perPlatform): each platform then has a dialog for its own. */
export function hasPlatformSettings(scoreboard) {
	return usesPlatforms(scoreboard) && (scoreboard?.options || []).some((option) => option.perPlatform);
}

/** The platforms that have saved settings and are no longer in OWLCMS. `fops` is null when OWLCMS has not sent its platforms. */
export function removedPlatforms(scoreboard, fops) {
	if (!fops || !hasPlatformSettings(scoreboard)) return [];
	return (scoreboard.config?.savedPlatforms || []).filter((fop) => !fops.includes(fop));
}

/** The value of an option when nothing is saved for a platform. */
export const defaultOf = (option) => option.default ?? (option.type === 'boolean' ? false : '');

/** The options in the dialog of the platform `fop`: its own. Without `fop`, those of the plugin, or of one of its instances. */
export function optionsInDialog(scoreboard, fop = '') {
	const options = scoreboard?.options || [];
	if (!usesPlatforms(scoreboard)) return options;
	return options.filter((option) => (fop ? option.perPlatform : !option.perPlatform));
}

/**
 * What a dialog without any field says instead: 'managedByPlugin' when all its options are hidden, 'noSettings' when the plugin
 * declares none. '' when the dialog has something to show, or when the options are in the dialogs of the platforms.
 */
export function emptyDialogReason(scoreboard, fop = '') {
	if (!fop && scoreboard?.config?.uploads?.length > 0) return '';
	if (!scoreboard?.options?.length) return 'noSettings';
	const options = optionsInDialog(scoreboard, fop);
	return options.length > 0 && options.every((option) => option.hidden) ? 'managedByPlugin' : '';
}

/** The platforms that a dialog can open the page for; '' is for a page without a platform. */
export function platformsToOpen(scoreboard, fop, fops = []) {
	if (fop || !usesPlatforms(scoreboard)) return [fop || ''];
	return scoreboard.fopRequired === 'optional' ? [...fops, ''] : fops;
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
