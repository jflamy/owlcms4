/**
 * What an extension (a config.js with `delegateTo`) gets from its base plugin.
 *
 * A base plugin with `hidden: true` is a core: it has no card and no pages of its own, and is only used through its
 * extensions, which inherit its whole configuration. The extensions of the other plugins inherit only its pages.
 */

export function isHidden(config) {
	return config?.hidden === true;
}

/**
 * The configuration of an extension of a core: that of the core, with what the extension declares on top.
 * An option declared by both keeps its place in the core, and takes the fields given by the extension.
 */
export function inheritCoreConfig(coreConfig, config) {
	const { hidden, options: coreOptions = [], ...inherited } = coreConfig;
	const ownOptions = new Map((config.options || []).filter((option) => option?.key).map((option) => [option.key, option]));
	const coreKeys = new Set(coreOptions.map((option) => option.key));
	return {
		...inherited,
		...config,
		options: [
			...coreOptions.map((option) => ({ ...option, ...ownOptions.get(option.key) })),
			...(config.options || []).filter((option) => !coreKeys.has(option?.key))
		]
	};
}

/**
 * The addresses of an additional page (config.pages) of a plugin or extension.
 * Each has its page under its own name: /team-scoreboard/team-export. The short address (/team-export) is shared by a
 * plugin and its extensions, the last one registered has it; it is kept for the addresses already in use, and the pages
 * of a core, which are only reached through its extensions, do not have it.
 */
export function pageTypes(type, pageKey, { extendsCore = false } = {}) {
	const own = `${type}/${pageKey}`;
	return extendsCore ? [own] : [pageKey, own];
}
