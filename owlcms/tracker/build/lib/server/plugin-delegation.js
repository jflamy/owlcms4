/**
 * What an extension (a config.js with `delegateTo`), or an instance, gets from its base plugin.
 *
 * A base plugin with `instances` (see plugin-instances.js) is a core: it has a card, but its pages are those of its instances,
 * which inherit its whole configuration. The extensions of the other plugins inherit only its pages.
 */

/** Whether a plugin has no page of its own, and gives its whole configuration to those that use it. */
export function isCore(config) {
	return Boolean(config?.instances);
}

/**
 * The configuration of an instance of a core: that of the core, with what the instance declares on top.
 * An option declared by both keeps its place in the core, and takes the fields given by the instance.
 */
export function inheritCoreConfig(coreConfig, config) {
	const { instances, options: coreOptions = [], ...inherited } = coreConfig;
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
 * of a core, which are only reached through its instances, do not have it.
 */
export function pageTypes(type, pageKey, { extendsCore = false } = {}) {
	const own = `${type}/${pageKey}`;
	return extendsCore ? [own] : [pageKey, own];
}
