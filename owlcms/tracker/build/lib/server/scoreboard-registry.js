/**
 * Scoreboard Plugin Registry
 *
 * Discovers and manages all scoreboard types.
 * Each scoreboard plugin has:
 * - config.js: metadata (name, description, options)
 * - helpers.data.js: server-side data processing function
 * - page.svelte: display component
 *
 * Static discovery (build-time): Vite import.meta.glob eagerly imports all
 * plugins under src/plugins/* so production builds include them without
 * runtime filesystem access.
 * 
 * Runtime discovery: Plugins added to src/plugins/ after build can be
 * discovered at runtime via filesystem scan (Node.js only).
 *
 * Drop-ins: what the user puts in the plugins folder, prepared by plugin-loader.js. They are read again when they change.
 *
 * Instances: the saved settings and the uploaded files of the plugins. See plugin-instances.js. Each scoreboard has its
 * `instance`, which is given to all the functions of the plugin.
 */

import { messageText } from '../message-texts.js';
import { bumpCacheEpoch } from './cache-epoch.js';
import { competitionHub } from './competition-hub.js';
import { userPluginPath } from './folders.js';
import { waitingMessage } from './home-page-texts.js';
import { importFile } from './native-import.js';
import { readPluginTranslations } from './plugin-translations.js';
import { dropinErrors, dropinPlugins, refreshDropins } from './plugin-loader.js';
import { inheritCoreConfig, isCore, pageTypes } from './plugin-delegation.js';
import { SETTINGS_FILE, createInstance, defaultInstanceFolder, deleteInstance, filesIn, instanceContext, instanceZip, listInstances, writeInstance } from './plugin-instances.js';
import { templateFiles } from './plugin-template.js';
import { protectStoredSecrets, revealSecretDefault, savedOptionEntries, writeOverrideFile } from './override-secrets.js';
import { readSettings, settingsContent } from './settings-format.js';
import { existsSync, readFileSync, readdirSync, statSync } from 'fs';
import { resolve, join } from 'path';
import { fileURLToPath, pathToFileURL } from 'url';
import JSON5 from 'json5';

// Eager imports so Vite includes all plugins at build time
// Note: import.meta.glob is a Vite COMPILE-TIME feature - it gets transformed
// into actual imports during build. It does NOT exist as a function at runtime.
// 
// Uses ** to support nested plugins (e.g., books/iwf-startbook, books/iwf-results)
const configModules = import.meta.glob('../../plugins/**/config.js', { eager: true });
const helperModules = import.meta.glob('../../plugins/**/helpers.data.js', { eager: true });

function findPackageRoot(startDir) {
	let current = startDir;
	for (let i = 0; i < 6; i += 1) {
		if (existsSync(join(current, 'package.json'))) {
			return current;
		}
		const parent = resolve(current, '..');
		if (parent === current) break;
		current = parent;
	}
	return startDir;
}

function toFileUrl(filePath, cacheBust = null) {
	if (!filePath) return null;
	const normalized = filePath.replace(/\\/g, '/');
	return cacheBust === null ? `file:///${normalized}` : `file:///${normalized}?t=${cacheBust}`;
}

function clonePluginConfig(config) {
	if (!config || typeof config !== 'object') return config;
	return {
		...config,
		options: Array.isArray(config.options)
			? config.options.map((option) => ({
				...option,
				options: Array.isArray(option.options) ? [...option.options] : option.options
			}))
			: config.options,
		modalActions: Array.isArray(config.modalActions)
			? config.modalActions.map((action) => ({ ...action }))
			: config.modalActions,
		pages: Array.isArray(config.pages)
			? config.pages.map((page) => ({ ...page }))
			: config.pages
	};
}

/** the drop-in with this path, in use now */
const dropinAt = (pluginPath) => dropinPlugins().find((plugin) => plugin.pluginPath === pluginPath);

const standardConfigAt = (pluginPath) => configModules[`../../plugins/${pluginPath}/config.js`];

/** the path in the plugins folder -> the path of the standard plugin that is changed or replaced there */
const standardPaths = new Map(Object.keys(configModules)
	.map((file) => file.slice('../../plugins/'.length, -'/config.js'.length))
	.map((pluginPath) => [userPluginPath(pluginPath), pluginPath]));

/**
 * The drop-in that provides the pages and the helpers of a plugin, given its path in the build or in the plugins folder. A
 * drop-in with the name of a standard plugin replaces it, unless it has only a config.js: that changes the standard one.
 */
const providerAt = (pluginPath) => dropinPlugins().find((plugin) => (standardPaths.has(plugin.pluginPath)
	? plugin.hasCode && [plugin.pluginPath, standardPaths.get(plugin.pluginPath)].includes(pluginPath)
	: plugin.pluginPath === pluginPath));

/** the folder in plugins/ of what the user has for a plugin, standard or not; '' when there is nothing */
const pluginFolderOf = (pluginPath) => dropinAt(standardConfigAt(pluginPath) ? userPluginPath(pluginPath) : pluginPath)?.sourceDir || '';

/** the first part of the addresses of the instances of a core: the name of the plugin, or the one that it asks for */
const instancesNameOf = (core) => (core.config.instances === true ? core.type : core.config.instances);

/** the functions of a plugin, from its helpers.data.js or its createHelpers. They are always given the instance that they work for. */
function functionsOf(helpers, instance) {
	const getData = helpers?.getScoreboardData || helpers?.processData || helpers?.default;
	const { handleAction, getAsset, checkUpload } = helpers || {};
	return {
		dataHelper: getData ? (fopName, options) => getData(fopName, options, { instance }) : null,
		handleAction: handleAction ? (request) => handleAction({ ...request, instance }) : null,
		getAsset: getAsset ? (request) => getAsset({ ...request, instance }) : null,
		checkUpload: checkUpload ? (file) => checkUpload({ ...file, instance }) : null
	};
}

/** A standard plugin with the changes made by the config.js that the user has under its name. Options are matched by key. */
function extendStandardConfig(standard, own) {
	const { options: ownOptions = [], delegateTo, pages, ...changes } = own;
	const changed = new Map(ownOptions.map((option) => [option.key, option]));
	const options = (standard.options || []).map((option) => ({ ...option, ...changed.get(option.key) }));
	const known = new Set(options.map((option) => option.key));
	return { ...standard, ...changes, options: [...options, ...ownOptions.filter((option) => !known.has(option.key))] };
}

/** the configuration of the plugin that an extension delegates to, as declared; null when there is none */
function baseConfigOf(config) {
	if (!config?.delegateTo) return null;
	const baseConfigModule = providerAt(config.delegateTo)?.configModule || standardConfigAt(config.delegateTo);
	return baseConfigModule?.default || baseConfigModule || null;
}

/** the helpers of a plugin of the build or of the plugins folder */
const helpersAt = (pluginPath) => (providerAt(pluginPath) || { helpersModule: helperModules[`../../plugins/${pluginPath}/helpers.data.js`] }).helpersModule;

/** The names of the platforms of OWLCMS, or null when it has not sent them: getAvailableFOPs would then be a guess. */
export function owlcmsPlatforms() {
	const fops = competitionHub.getDatabaseState()?.fops;
	return Array.isArray(fops) && fops.length > 0 ? competitionHub.getAvailableFOPs() : null;
}

function applyConfigOverrideDefaults(config, overrideConfig) {
	const merged = clonePluginConfig(config);
	const { options: savedOptions, platforms: savedPlatforms } = readSettings(overrideConfig);
	// for the home page, which also shows those that are no longer in OWLCMS
	if (merged?.options?.some?.((option) => option?.perPlatform)) merged.savedPlatforms = savedPlatforms;
	if (!Array.isArray(merged?.options) || savedOptions.length === 0) {
		return { config: merged, overriddenKeys: [] };
	}

	const defaultsByKey = new Map();
	// values saved for one platform, for the options declared perPlatform
	const platformsByKey = new Map();
	for (const option of savedOptions) {
		if (Object.prototype.hasOwnProperty.call(option, 'default')) defaultsByKey.set(option.key, option.default);
		if (option.platforms && typeof option.platforms === 'object') platformsByKey.set(option.key, option.platforms);
	}

	if (defaultsByKey.size === 0 && platformsByKey.size === 0) {
		return { config: merged, overriddenKeys: [] };
	}

	const reveal = (option, value) => (option.type === 'password' ? revealSecretDefault(option.key, value) : value);
	const overriddenKeys = [];
	merged.options = merged.options.map((option) => {
		if (!option?.key) return option;
		const hasDefault = defaultsByKey.has(option.key);
		const platforms = option.perPlatform ? platformsByKey.get(option.key) : null;
		if (!hasDefault && !platforms) return option;
		overriddenKeys.push(option.key);
		return {
			...option,
			...(hasDefault ? { default: reveal(option, defaultsByKey.get(option.key)) } : {}),
			...(platforms
				? { platforms: Object.fromEntries(Object.entries(platforms).map(([fop, value]) => [fop, reveal(option, value)])) }
				: {})
		};
	});

	return { config: merged, overriddenKeys };
}

/** the settings saved for an instance */
function loadRuntimeConfigOverride(overridePath) {
	if (!existsSync(overridePath)) return null;
	try {
		return { path: overridePath, config: JSON5.parse(readFileSync(overridePath, 'utf8')) };
	} catch (err) {
		console.error(`[ScoreboardRegistry] Failed to parse ${overridePath}:`, err.message);
		return null;
	}
}

/**
 * Discover plugins at runtime that weren't included in the build
 * This enables adding plugins to a pre-built application
 * 
 * @returns {Promise<Map<string, {configPath: string, helpersPath: string}>>}
 */
async function discoverRuntimePlugins({ verbose = true } = {}) {
	const runtimePlugins = new Map();
	
	// Only run in Node.js environment (not browser)
	if (typeof process === 'undefined' || !process.cwd) {
		return runtimePlugins;
	}
	
	try {
		const moduleDir = fileURLToPath(new URL('.', import.meta.url));
		const moduleRoot = findPackageRoot(moduleDir);

		// Recursively find plugin folders (folders containing config.js)
		const findPlugins = (dir, prefix = '') => {
			const entries = readdirSync(dir);
			
			for (const entry of entries) {
				// Skip hidden folders and node_modules
				if (entry.startsWith('.') || entry === 'node_modules') continue;
				
				const fullPath = join(dir, entry);
				const stat = statSync(fullPath);
				
				if (stat.isDirectory()) {
					const configPath = join(fullPath, 'config.js');
					const helpersPath = join(fullPath, 'helpers.data.js');
					
					if (existsSync(configPath)) {
						// Found a plugin
						const pluginPath = prefix ? `${prefix}/${entry}` : entry;
						const globKey = `../../plugins/${pluginPath}/config.js`;
						
						// Only add if not already in build-time modules
						if (!configModules[globKey]) {
							runtimePlugins.set(pluginPath, {
								configPath: configPath,
								helpersPath: existsSync(helpersPath) ? helpersPath : null
							});
							if (verbose) console.log(`[ScoreboardRegistry] Runtime discovery: found ${pluginPath}`);
						}
					}
					
					// Recurse into subdirectories
					findPlugins(fullPath, prefix ? `${prefix}/${entry}` : entry);
				}
			}
		};
		
		// Scan multiple plugin directories
		// In development: src/plugins (bundled plugins)
		// In production: extensions (user-added runtime plugins)
		// Use both process.cwd() and the module root to handle different launchers
		const pluginsDirs = [
			resolve(process.cwd(), 'src/plugins'),
			resolve(process.cwd(), 'extensions'),
			resolve(moduleRoot, 'src/plugins'),
			resolve(moduleRoot, 'extensions')
		];
		const uniquePluginDirs = Array.from(new Set(pluginsDirs));
		
		let foundAnyDir = false;
		for (const pluginsDir of uniquePluginDirs) {
			if (!existsSync(pluginsDir)) {
				continue;
			}
			foundAnyDir = true;
			if (verbose) console.log(`[ScoreboardRegistry] Runtime discovery: scanning ${pluginsDir}`);
			findPlugins(pluginsDir);
		}
		
		if (!foundAnyDir) {
			if (verbose) console.log('[ScoreboardRegistry] Runtime discovery: no plugin directories found, skipping');
		}
		
	} catch (err) {
		console.error('[ScoreboardRegistry] Runtime discovery error:', err.message);
	}
	
	return runtimePlugins;
}


class ScoreboardRegistry {
	constructor() {
		this.scoreboards = new Map();
		this.initialized = false;
		this.initializingPromise = null;  // Track ongoing initialization to prevent race conditions
		this.lastRuntimeSignature = null;  // Cache to skip no-op refreshes
		this.dropinRefresh = Promise.resolve();  // The refreshes are done one after the other
		this.dropinsRegistered = false;  // The live reload can create a registry after the plugins were read
		this.refusedDropins = [];
		this.extendedPlugins = new Set();  // Standard plugins changed by a config.js of the user
		this.replacedPlugins = new Set();  // Standard plugins replaced by a plugin of the user
		this.instanceSignatures = new Map();  // Type of an instance -> signature of its settings when it was registered
		this.refusedInstances = [];
	}

	/**
	 * Auto-discover scoreboard plugins in src/plugins/
	 * Looks for folders in plugins/ directory (excluding system folders starting with .)
	 * 
	 * Uses initialization lock to prevent race condition when multiple concurrent requests
	 * all see initialized=false and try to initialize simultaneously
	 */
	async initialize() {
		// If already initialized, return immediately. Runtime plugins are
		// discovered once on first init; if you add a new runtime plugin
		// (e.g. a new folder under extensions/), restart the server.
		if (this.initialized) {
			return;
		}
		
		// If initialization is in progress, wait for it
		if (this.initializingPromise) {
			console.log('[ScoreboardRegistry] Initialization in progress, waiting...');
			await this.initializingPromise;
			return;
		}

		// Start initialization and create promise to block other requests
		this.initializingPromise = this._doInitialize();
		await this.initializingPromise;
		this.initializingPromise = null;  // Clear after completion
	}

	async _doInitialize() {
		const discovered = new Map(); // pluginPath -> { folderName, runtime, paths }

		// Build-time plugins (from import.meta.glob)
		for (const configPath of Object.keys(configModules)) {
			// Extract plugin path relative to plugins/ directory
			// Examples:
			//   ../../plugins/lifting-order/config.js -> "lifting-order"
			//   ../../plugins/books/iwf-startbook/config.js -> "books/iwf-startbook"
			const match = configPath.match(/\.\.\/\.\.\/plugins\/(.+)\/config\.js$/);
			if (!match) continue;
			
			const pluginPath = match[1]; // e.g., "lifting-order" or "books/iwf-startbook"
			const folderName = pluginPath.split('/').pop(); // e.g., "iwf-startbook"
			discovered.set(pluginPath, { folderName, runtime: false });
		}

		// Runtime plugins (not in build)
		const runtimePlugins = await discoverRuntimePlugins();
		for (const [pluginPath, paths] of runtimePlugins) {
			const folderName = pluginPath.split('/').pop();
			discovered.set(pluginPath, { folderName, runtime: true, paths });
		}

		// Register all discovered plugins
		for (const [pluginPath, info] of discovered) {
			await this.registerScoreboard(pluginPath, info.folderName, info.runtime ? info.paths : null);
		}

		await this.refreshDropins();
		this.initialized = true;
		console.log(`[ScoreboardRegistry] Initialized with ${this.scoreboards.size} scoreboards`);
	}

	/** Use the drop-in plugins as they are now in the plugins folder. Called when a page is opened. */
	refreshDropins() {
		this.dropinRefresh = this.dropinRefresh
			.then(async () => {
				const changed = await refreshDropins();
				if (changed || !this.dropinsRegistered) {
					await this.registerDropins();
					this.dropinsRegistered = true;
					this.instanceSignatures.clear();  // their plugin may be different
					this.flushCaches();  // what the previous version of the plugin computed
				}
				await this.registerInstances();
			})
			.catch((err) => console.error('[ScoreboardRegistry] Could not read the plugins folder:', err));
		return this.dropinRefresh;
	}

	async registerDropins() {
		for (const [type, scoreboard] of Array.from(this.scoreboards)) {
			if (scoreboard.runtimePaths?.dropin) this.scoreboards.delete(type);
		}
		this.refusedDropins = [];
		const refuse = (plugin, message) => {
			console.error(`[ScoreboardRegistry] ${plugin.pluginPath} refused: ${message}`);
			this.refusedDropins.push({ plugin: plugin.pluginPath, message });
		};

		const plugins = dropinPlugins();
		const named = plugins.filter((plugin) => standardPaths.has(plugin.pluginPath));
		const extending = named.filter((plugin) => !plugin.hasCode);
		const standardOf = (plugin) => standardPaths.get(plugin.pluginPath);
		const extended = new Set(extending.map(standardOf));
		const replaced = new Set(named.filter((plugin) => plugin.hasCode).map(standardOf));
		const changed = new Set([...extended, ...this.extendedPlugins, ...this.replacedPlugins]);
		this.extendedPlugins = extended;
		this.replacedPlugins = replaced;
		// a replaced plugin leaves nothing behind, such as pages that the one of the user does not have
		for (const [type, { pluginPath }] of Array.from(this.scoreboards)) {
			if (replaced.has(pluginPath)) this.scoreboards.delete(type);
		}
		for (const pluginPath of changed) {
			if (!replaced.has(pluginPath)) await this.registerScoreboard(pluginPath, pluginPath.split('/').pop());
		}

		for (const plugin of plugins.filter((other) => !extending.includes(other))) {
			const type = plugin.pluginPath.split('/').pop();
			const other = this.scoreboards.get(type);
			if (other) {
				refuse(plugin, `the name "${type}" is already used by ${other.pluginPath}`);
				continue;
			}
			await this.registerScoreboard(plugin.pluginPath, type, plugin);
			const { delegateTo } = plugin.configModule.default || plugin.configModule;
			if (delegateTo && !this.scoreboards.get(type)?.dataHelper) {
				this.scoreboards.delete(type);
				refuse(plugin, `it extends ${delegateTo}, which is not installed or cannot be extended`);
			}
		}
	}

	/** Register the instances that are new or changed, and forget those that are gone. */
	async registerInstances() {
		this.refusedInstances = [];
		const present = new Set();
		for (const core of this.getAllScoreboards().filter(({ config }) => config?.instances)) {
			const plugin = instancesNameOf(core);
			for (const { folderName, folder, name, signature, error } of listInstances(plugin)) {
				const type = `${plugin}/${folderName}`;
				if (error) {
					this.refusedInstances.push({ plugin: `settings/${type}`, message: error });
					continue;
				}
				present.add(type);
				if (this.instanceSignatures.get(type) === signature) continue;
				await this.registerScoreboard(`settings/${type}`, type, {
					dropin: true,
					instanceFolder: folder,
					helpersModule: null,
					configModule: { default: {
						name: `${name} - ${core.config.name}`, instanceOf: core.type, instanceName: name, delegateTo: core.pluginPath
					} }
				});
				this.instanceSignatures.set(type, signature);
			}
		}
		for (const [type, { config, parentType }] of Array.from(this.scoreboards)) {
			if (config?.instanceOf && !present.has(parentType || type)) this.scoreboards.delete(type);
		}
		for (const type of this.instanceSignatures.keys()) {
			if (!present.has(type)) this.instanceSignatures.delete(type);
		}
	}

	/** Create an instance of the plugin `type`, from its template. */
	async createInstance(type, name) {
		const core = this.scoreboards.get(type);
		if (!isCore(core?.config)) return { success: false, message: `${type} has no instances` };
		const files = templateFiles(core.pluginPath, pluginFolderOf(core.pluginPath));
		const result = createInstance(instancesNameOf(core), { name, files });
		if (result.success) await this.refreshDropins();
		return result;
	}

	/**
	 * Copy an instance under a new name: its files, and its settings with the values given on top. What is saved for the
	 * instance itself does not change.
	 */
	async copyInstance(type, name, values = {}, fop = '') {
		const source = this.instanceAt(type);
		if (!source) return { success: false, message: `${type} is not an instance` };
		const stored = this.storedOptions(source.instance);
		const { payload } = savedOptionEntries(source.config.options, stored.entries, values, fop);
		const result = createInstance(instancesNameOf(this.scoreboards.get(source.config.instanceOf)), {
			name, files: filesIn(source.instance.filesFolder), saved: settingsContent({ ...payload, platforms: stored.platforms }, source.config.options, owlcmsPlatforms())
		});
		if (result.success) await this.refreshDropins();
		return result;
	}

	/** Delete an instance: its settings and its files. */
	async deleteInstance(type) {
		const source = this.instanceAt(type);
		if (!source) return { success: false, message: `${type} is not an instance` };
		const result = deleteInstance(source.instance);
		if (result.success) await this.refreshDropins();
		return result;
	}

	/** An instance as a zip file, for another tracker: what is saved, without the passwords. */
	downloadInstance(type) {
		const source = this.instanceAt(type);
		if (!source) return { success: false, message: `${type} is not an instance` };
		const { instance } = source;
		return {
			success: true, binary: true, buffer: instanceZip(instance, source.config.options).toString('base64'), contentType: 'application/zip',
			filename: `${instance.address.replace('/', '-')}.zip`
		};
	}

	instanceAt(type) {
		const scoreboard = this.scoreboards.get(type);
		return scoreboard?.config?.instanceOf && !scoreboard.isSubPage ? scoreboard : null;
	}

	/** What is wrong in the plugins folder, for the home page */
	getDropinProblems() {
		return [...dropinErrors(), ...[...this.refusedDropins, ...this.refusedInstances].map((refused) => ({ ...refused, previousInUse: false }))];
	}

	/** Where the browser finds the pages of a scoreboard: those of a drop-in, or null for the pages in the build */
	getDropinPages(scoreboard) {
		const provider = scoreboard.config?.delegateTo ? providerAt(scoreboard.config.delegateTo) : scoreboard.runtimePaths;
		return provider?.dropin ? provider.pages : null;
	}

	async refreshRuntimePlugins() {
		const runtimePlugins = await discoverRuntimePlugins({ verbose: false });

		if (runtimePlugins.size === 0) {
			this.lastRuntimeSignature = '';
			return;
		}

		// Build a signature from plugin paths and source-file mtimes; skip
		// re-registration when nothing on disk has changed since last call.
		const signatureParts = [];
		for (const [pluginPath, paths] of Array.from(runtimePlugins).sort(([a], [b]) => a.localeCompare(b))) {
			let configMtime = 0;
			let helpersMtime = 0;
			try { configMtime = statSync(paths.configPath).mtimeMs; } catch {}
			if (paths.helpersPath) {
				try { helpersMtime = statSync(paths.helpersPath).mtimeMs; } catch {}
			}
			signatureParts.push(`${pluginPath}|${configMtime}|${helpersMtime}`);
		}
		const signature = signatureParts.join('\n');
		if (signature === this.lastRuntimeSignature) {
			return;
		}
		this.lastRuntimeSignature = signature;

		for (const [type, scoreboard] of Array.from(this.scoreboards.entries())) {
			if (scoreboard.runtime) {
				this.scoreboards.delete(type);
			}
		}

		for (const [pluginPath, paths] of runtimePlugins) {
			const folderName = pluginPath.split('/').pop();
			await this.registerScoreboard(pluginPath, folderName, paths);
		}
	}

	async reloadScoreboard(type) {
		const existing = this.scoreboards.get(type);
		if (!existing) {
			return false;
		}

		await this.registerScoreboard(
			existing.pluginPath,
			existing.folderName,
			existing.runtime ? existing.runtimePaths : null
		);
		return this.scoreboards.has(type);
	}

	/**
	 * Register a single scoreboard plugin
	 * @param {string} pluginPath - Path relative to plugins/ (e.g., "books/iwf-startbook")
	 * @param {string} folderName - Folder name (e.g., "iwf-startbook")
	 * @param {Object|null} runtimePaths - Paths for runtime-discovered plugins, drop-ins and instances
	 */
	async registerScoreboard(pluginPath, folderName = null, runtimePaths = null) {
		if (!folderName) {
			folderName = pluginPath;
		}
		
		try {
			let config, configModule, helpersModule;
			// what an extension of a plugin of the build gives to its createHelpers
			let extending = null;
			
			if (runtimePaths?.dropin) {
				configModule = runtimePaths.configModule;
				config = configModule.default || configModule;
				helpersModule = runtimePaths.helpersModule;
			} else if (runtimePaths) {
				// Runtime-discovered plugin - use dynamic import
				// Use direct file URL strings (no percent-encoding) for accented paths on Windows
				try {
					const configMtime = statSync(runtimePaths.configPath).mtimeMs;
					const configUrl = toFileUrl(runtimePaths.configPath, configMtime) || `${pathToFileURL(runtimePaths.configPath).href}?t=${configMtime}`;
					configModule = await importFile(configUrl);
					config = configModule.default || configModule;
					
					if (runtimePaths.helpersPath) {
						const helpersMtime = statSync(runtimePaths.helpersPath).mtimeMs;
						const helpersUrl = toFileUrl(runtimePaths.helpersPath, helpersMtime) || `${pathToFileURL(runtimePaths.helpersPath).href}?t=${helpersMtime}`;
						helpersModule = await importFile(helpersUrl);
					}
				} catch (importErr) {
					console.error(`[ScoreboardRegistry] Failed to import runtime plugin ${pluginPath}:`, importErr.message);
					return;
				}
			} else {
				// Build-time plugin - use pre-imported modules
				configModule = configModules[`../../plugins/${pluginPath}/config.js`];
				if (!configModule) {
					console.warn(`[ScoreboardRegistry] Skipping ${pluginPath}: no config.js`);
					return;
				}
				config = configModule.default || configModule;

				helpersModule = helperModules[`../../plugins/${pluginPath}/helpers.data.js`];

				if (this.extendedPlugins.has(pluginPath)) {
					const own = dropinAt(userPluginPath(pluginPath)).configModule;
					config = extendStandardConfig(config, own.default || own);
					if (own.calculateScore && helpersModule?.createHelpers) extending = own;
				}
			}

			const baseConfig = baseConfigOf(config);
			const extendsCore = isCore(baseConfig);
			config = clonePluginConfig(extendsCore ? inheritCoreConfig(this.withUserChanges(config.delegateTo, baseConfig), config) : config);
			// Inherit pages from base config if extension doesn't define its own
			const own = functionsOf(helpersModule);
			if (!config.pages && baseConfig?.pages && !own.dataHelper) config.pages = baseConfig.pages;
			// and the buttons of its dialog, when they call the actions of the base
			if (!config.modalActions && baseConfig?.modalActions && !own.dataHelper && !own.handleAction) config.modalActions = baseConfig.modalActions;
			const type = folderName;
			const codeFolder = pluginFolderOf(runtimePaths?.instanceFolder ? config.delegateTo : pluginPath);
			// an extension without translations uses those of the plugin that it extends
			const translations = await readPluginTranslations(codeFolder)
				?? (config.delegateTo ? await readPluginTranslations(pluginFolderOf(config.delegateTo)) : null);

			// a core has no settings and no files: they are those of its instances
			let instance = null;
			if (!isCore(config)) {
				const originalConfig = config;
				const pluginFolder = codeFolder;
				const folder = runtimePaths?.instanceFolder || defaultInstanceFolder(type);
				if (!runtimePaths?.instanceFolder && !existsSync(folder)) {
					let files = templateFiles(pluginPath, pluginFolder);
					if (files.length === 0 && extendsCore) files = templateFiles(config.delegateTo, pluginFolderOf(config.delegateTo));
					if (files.length > 0) writeInstance(folder, { files });
				}
				const saved = loadRuntimeConfigOverride(join(folder, SETTINGS_FILE));
				if (saved) {
					protectStoredSecrets(saved, config);
					const overrideResult = applyConfigOverrideDefaults(config, saved.config);
					config = overrideResult.config;
					if (overrideResult.overriddenKeys.length > 0) {
						console.log(`[ScoreboardRegistry] Applied ${saved.path}: ${overrideResult.overriddenKeys.join(', ')}`);
					}
				}
				instance = instanceContext({ address: type, name: config.instanceName, folder, pluginFolder, originalConfig, config, translations });
			}

			const functions = isCore(config) ? functionsOf(null) : this.pluginFunctions({ type, config, configModule, helpersModule, extending, extendsCore, instance });
			// the texts of its pages, in English: the route gives them to the page in its language
			const texts = helpersModule?.TEXTS || (config.delegateTo && helpersAt(config.delegateTo)?.TEXTS) || null;
			this.scoreboards.set(type, {
				type,
				folderName,
				pluginPath,
				config,
				instance,
				texts,
				translations,
				...functions,
				path: `../../plugins/${pluginPath}`,
				runtime: !!runtimePaths,
				runtimePaths
			});

			console.log(`[ScoreboardRegistry] Registered: ${type} (path: ${pluginPath}${runtimePaths ? ', runtime' : ''}${functions.handleAction ? ', has actions' : ''})`);

			// Register additional pages if config declares them; those of a core are registered by its extensions
			if (!isCore(config) && config.pages && Array.isArray(config.pages)) {
				for (const page of config.pages) {
					if (!page.key || !page.component) {
						console.warn(`[ScoreboardRegistry] ${type}: invalid page entry (missing key or component)`);
						continue;
					}

					const pageConfig = {
						...config,
						name: page.name || config.name,
						icon: page.icon,
						pageComponent: page.component,
						isSubPage: true,
						parentType: type
					};

					for (const pageType of pageTypes(type, page.key, { extendsCore })) {
						this.scoreboards.set(pageType, {
							type: pageType,
							folderName,
							pluginPath,
							config: pageConfig,
							instance,
							texts,
							translations,
							...functions,
							path: `../../plugins/${pluginPath}`,
							runtime: !!runtimePaths,
							runtimePaths,
							isSubPage: true,
							parentType: type
						});

						console.log(`[ScoreboardRegistry] Registered sub-page: ${pageType} (parent: ${type}, component: ${page.component})`);
					}
				}
			}
		} catch (err) {
			console.error(`[ScoreboardRegistry] Failed to register ${pluginPath}:`, err);
		}
	}

	/**
	 * The functions of a plugin for one instance: those of its helpers.data.js, or of the plugin that it extends.
	 * `createHelpers(calculateScore, { instance, exports })` is called once for each instance; `exports` is everything that the
	 * config.js of an extension provides.
	 */
	pluginFunctions({ type, config, configModule, helpersModule, extending, extendsCore, instance }) {
		const create = (module, exports) => functionsOf(module.createHelpers(exports.calculateScore || null, { instance, exports }), instance);
		const own = functionsOf(helpersModule, instance);
		if (extending) return { ...own, dataHelper: create(helpersModule, extending).dataHelper };
		if (own.dataHelper) return own;
		if (helpersModule?.createHelpers) return create(helpersModule, configModule);
		if (!config.delegateTo) return own;

		const base = helpersAt(config.delegateTo);
		try {
			if (base?.createHelpers) return { ...create(base, configModule), ...(own.handleAction ? { handleAction: own.handleAction } : {}) };
			// the instances of a plugin that has only one set of functions, which are told which instance it is
			if (extendsCore) return functionsOf(base, instance);
			console.warn(`[ScoreboardRegistry] ${type}: base plugin ${config.delegateTo} has no createHelpers export`);
		} catch (error) {
			console.error(`[ScoreboardRegistry] ${type}: delegation failed:`, error.message);
		}
		return own;
	}

	/** the configuration of a standard plugin, with the changes made by the config.js that the user has under its name */
	withUserChanges(pluginPath, config) {
		if (!this.extendedPlugins.has(pluginPath)) return config;
		const own = dropinAt(userPluginPath(pluginPath)).configModule;
		return extendStandardConfig(config, own.default || own);
	}

	/** The configuration of a standard plugin as delivered, whatever the user has under its name; null for the other plugins. */
	getStandardConfig(pluginPath) {
		const configModule = standardConfigAt(standardPaths.get(pluginPath) || pluginPath);
		return configModule?.default || configModule || null;
	}

	/**
	 * Get scoreboard by type
	 */
	getScoreboard(type) {
		return this.scoreboards.get(type);
	}

	/**
	 * Persist the supplied option values as defaults for `type` by writing
	 * (or updating) config-override.json5 in the folder of the instance. Only keys that the
	 * plugin actually declares as options are saved.
	 *
	 * Options declared `perPlatform: true` are saved for the platform `fop` only, when one is given; the values
	 * saved for the other platforms are kept.
	 *
	 * Returns { success, path, savedKeys } on success or { success: false, error }.
	 */
	saveOptionDefaults(type, suppliedOptions = {}, fop = '') {
		const scoreboard = this.scoreboards.get(type);
		if (!scoreboard) {
			return { success: false, error: 'plugin_not_found' };
		}

		const declaredOptions = Array.isArray(scoreboard.config?.options) ? scoreboard.config.options : [];
		if (declaredOptions.length === 0) {
			return { success: false, error: 'no_options_declared' };
		}

		if (!scoreboard.instance) {
			return { success: false, error: 'no_instance' };
		}
		const writePath = scoreboard.instance.settingsFile;

		let stored;
		try {
			stored = this.storedOptions(scoreboard.instance);
		} catch (err) {
			return { success: false, error: 'read_failed', message: `Could not read ${writePath}: ${err.message}` };
		}

		let savedKeys;
		let payload;
		try {
			({ savedKeys, payload } = savedOptionEntries(declaredOptions, stored.entries, suppliedOptions, fop));
		} catch (err) {
			return { success: false, error: 'encryption_failed', message: `Could not encrypt a saved secret: ${err.message}` };
		}

		if (savedKeys.length === 0) {
			return { success: false, error: 'no_matching_options' };
		}

		try {
			writeOverrideFile(writePath, settingsContent({ settings: stored.settings, platforms: stored.platforms, ...payload }, declaredOptions, owlcmsPlatforms()));
		} catch (err) {
			return { success: false, error: 'write_failed', message: err.message };
		}

		return { success: true, path: writePath, savedKeys };
	}

	/**
	 * Copy As New, for a platform: `values` are saved for a platform that neither OWLCMS nor the settings have. It is then ready
	 * when OWLCMS gets it.
	 */
	copyPlatform(type, name, values = {}) {
		const scoreboard = this.scoreboards.get(type);
		const declared = (scoreboard?.config?.options || []).filter((option) => option?.perPlatform);
		if (!scoreboard?.instance || declared.length === 0) return { success: false, error: 'no_platform_options' };
		const fop = String(name ?? '').trim();
		if (!fop) return { success: false, message: messageText('NameNeeded') };
		const { settingsFile } = scoreboard.instance;
		try {
			const { settings, entries, platforms } = this.storedOptions(scoreboard.instance);
			const fops = owlcmsPlatforms();
			if ([...platforms, ...(fops || [])].includes(fop)) return { success: false, message: messageText('NameUsed', fop) };
			// the shared settings are not in the dialog of a platform
			const own = Object.fromEntries(declared.filter(({ key }) => key in values).map(({ key }) => [key, values[key]]));
			const { payload } = savedOptionEntries(scoreboard.config.options, entries, own, fop);
			writeOverrideFile(settingsFile, settingsContent({ settings, ...payload }, scoreboard.config.options, [...(fops || platforms), fop]));
		} catch (err) {
			return { success: false, error: 'write_failed', message: `${settingsFile}: ${err.message}` };
		}
		return { success: true };
	}

	/**
	 * Remove a platform that is no longer in OWLCMS from the settings of `type`. One that is in OWLCMS stays: its values can
	 * only be reset.
	 */
	deletePlatform(type, fop) {
		const scoreboard = this.scoreboards.get(type);
		const fops = owlcmsPlatforms();
		if (!scoreboard?.instance || !fops || fops.includes(fop)) return { success: false, error: 'platform_in_use' };
		const { settingsFile } = scoreboard.instance;
		try {
			const { settings, entries, platforms } = this.storedOptions(scoreboard.instance);
			if (!platforms.includes(fop)) return { success: false, error: 'platform_not_found' };
			const options = [...entries.values()].map(({ platforms: values, ...entry }) => ({
				...entry, platforms: Object.fromEntries(Object.entries(values || {}).filter(([name]) => name !== fop))
			}));
			writeOverrideFile(settingsFile, settingsContent({ settings, options }, scoreboard.config.options, fops));
		} catch (err) {
			return { success: false, error: 'write_failed', message: `${settingsFile}: ${err.message}` };
		}
		return { success: true, message: messageText('Deleted', fop) };
	}

	/**
	 * What is saved for an instance, as stored (secrets still encrypted): the entries by key, which have the values of all the
	 * platforms, the names of these platforms, and what the file has besides the options, such as the name of an instance.
	 */
	storedOptions({ settingsFile }) {
		const { settings, options, platforms } = readSettings(existsSync(settingsFile) ? JSON5.parse(readFileSync(settingsFile, 'utf8')) : null);
		return { settings, platforms, entries: new Map(options.map((entry) => [entry.key, entry])) };
	}

	/**
	 * Get base scoreboard if this scoreboard delegates to another
	 * Returns null if no delegation or base not found
	 */
	getBaseScoreboard(type) {
		const scoreboard = this.scoreboards.get(type);
		if (!scoreboard?.config?.delegateTo) return null;
		
		// Find the base plugin by its path
		const basePath = scoreboard.config.delegateTo;
		for (const [baseType, baseScoreboard] of this.scoreboards) {
			if (baseScoreboard.pluginPath === basePath) {
				return baseScoreboard;
			}
		}
		return null;
	}

	/**
	 * Get all registered scoreboards
	 */
	getAllScoreboards() {
		return Array.from(this.scoreboards.values());
	}

	/**
	 * Check if any registered scoreboard requires pictures
	 */
	anyScoreboardRequiresPictures() {
		for (const scoreboard of this.scoreboards.values()) {
			if (scoreboard.config && scoreboard.config.requiresPictures === true) {
				return true;
			}
		}
		return false;
	}

	/**
	 * Process data for a specific scoreboard type
	 * 
	 * Resource preconditions (config.requires) are checked only on cache miss.
	 * If a valid cache entry exists, resources were already loaded when it was built.
	 */
	async processData(type, fopName, options = {}) {
		const scoreboard = this.getScoreboard(type);

		if (!scoreboard) {
			throw new Error(`Unknown scoreboard type: ${type}`);
		}

		if (!scoreboard.dataHelper) {
			throw new Error(`Scoreboard ${type} has no data helper`);
		}

		// Resource preconditions are checked inside helpers on cache miss.
		// Helpers call competitionHub methods which short-circuit if already loaded.
		// We move the check here to centralize it, but helpers still have caching.
		// 
		// Note: ensurePluginPreconditions is fast when resources are loaded (flag check only).
		// We could skip this on cache hit, but that requires helpers to return cache status.
		// Current design: check every time (fast path) for simplicity.
		const requires = scoreboard.config?.requires || [];
		if (requires.length > 0) {
			const ready = await competitionHub.ensurePluginPreconditions(requires);
			if (!ready) {
				// A document is produced once, on request: better without the missing files than never.
				if (scoreboard.config.category !== 'documents') {
					return { status: 'waiting', message: waitingMessage(options.lang || options.language) };
				}
				const missing = competitionHub.checkPluginPreconditions(requires);
				console.warn(`[ScoreboardRegistry] ${type} produced without ${missing.join(', ')}: not received from OWLCMS`);
			}
		}

		// Call the scoreboard's data processing function
		return scoreboard.dataHelper(fopName, options);
	}

	/**
	 * Flush all plugin caches
	 * Called when OWLCMS establishes a new connection to clear stale cached data
	 */
	flushCaches() {
		// Force invalidation of any cache keys that include the global cache epoch.
		// Many plugin helpers build cache keys using $lib/server/cache-utils.js; we append
		// this epoch there. Document plugins that build custom keys should include it too.
		//
		// Note: we do not attempt to directly clear plugin-private Map instances.
		// This avoids tight coupling and keeps plugins in control of their own caches.
		//
		const newEpoch = bumpCacheEpoch();
		console.log(`[ScoreboardRegistry] Cache epoch bumped to ${newEpoch} (was ${newEpoch - 1})`);
		return newEpoch;
	}
}

// Singleton instance
export const scoreboardRegistry = new ScoreboardRegistry();

