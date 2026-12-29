/**
 * What the home page shows when it gets new data. When OWLCMS is disconnected the server has no translations and no
 * platforms: a page that already has them keeps them, with what else has changed, such as the options that were just saved.
 */
export function keepWhileWaiting(shown, received) {
	if (received.ready || !shown?.ready) return received;
	const before = new Map(shown.scoreboards.map((scoreboard) => [scoreboard.type, scoreboard]));
	return {
		...shown,
		dropinProblems: received.dropinProblems,
		scoreboards: received.scoreboards.map((scoreboard) => {
			const known = before.get(scoreboard.type);
			if (!known) return scoreboard;
			// the lists of languages and of championships come from OWLCMS too
			const choices = new Map((known.options || []).map((option) => [option.key, option.options]));
			const options = (scoreboard.options || []).map((option) => (['language', 'championships'].includes(option.key) && choices.has(option.key)
				? { ...option, options: choices.get(option.key) }
				: option));
			return { ...scoreboard, name: known.name, description: known.description, options, config: { ...scoreboard.config, options } };
		})
	};
}
