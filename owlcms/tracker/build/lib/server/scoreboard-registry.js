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
 * Instances: the settings and files of each competition, for the plugins that have some. See plugin-instances.js.
 */

import { bumpCacheEpoch } from './cache-epoch.js';
import { competitionHub } from './competition-hub.js';
import { pluginsFolder, userPluginFolder, userPluginPath } from './folders.js';
import { importFile } from './native-import.js';
import { dropinErrors, dropinPlugins, refreshDropins } from './plugin-loader.js';
import { inheritCoreConfig, isCore, pageTypes } from './plugin-delegation.js';
import { createInstance, deleteInstance, fileEntries, instancePath, instanceZip, listInstances } from './plugin-instances.js';
import { protectStoredSecrets, revealSecretDefault, savedOptionEntries, writeOverrideFile } from './override-secrets.js';
import { existsSync, readFileSync, readdirSync, statSync } from 'fs';
import { basename, dirname, resolve, join } from 'path';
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

/** the folder with what the user has for a plugin, standard or not */
const userFolderOf = (pluginPath) => (standardConfigAt(pluginPath) ? userPluginFolder(pluginPath) : join(pluginsFolder(), pluginPath));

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

/** the folder of a plugin, for the plugins that serve files of their own */
function pluginDirectory(pluginPath, runtimePaths = null) {
	if (runtimePaths?.dropin) return runtimePaths.sourceDir;
	if (runtimePaths?.configPath) return dirname(runtimePaths.configPath);
	const moduleRoot = findPackageRoot(fileURLToPath(new URL('.', import.meta.url)));
	const candidates = [resolve(process.cwd(), 'src/plugins', pluginPath), resolve(moduleRoot, 'src/plugins', pluginPath)];
	return candidates.find((candidate) => existsSync(candidate)) || candidates[0];
}

function applyConfigOverrideDefaults(config, overrideConfig) {
	const merged = clonePluginConfig(config);
	if (!Array.isArray(merged?.options) || !Array.isArray(overrideConfig?.options)) {
		return { config: merged, overriddenKeys: [] };
	}

	const defaultsByKey = new Map();
	// values saved for one platform, for the options declared perPlatform
	const platformsByKey = new Map();
	for (const option of overrideConfig.options) {
		if (!option?.key) continue;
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

/** the settings saved for a plugin, in the user's folder for it */
const overridePathOf = (pluginPath) => join(userFolderOf(pluginPath), 'config-override.json5');

function loadRuntimeConfigOverride(pluginPath) {
	const overridePath = overridePathOf(pluginPath);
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
				if (await refreshDropins()) {
					await this.registerDropins();
					this.instanceSignatures.clear();  // their plugin may be different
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
			const plugin = core.config.instances;
			for (const { folderName, folder, name, signature, error } of listInstances(plugin)) {
				const type = `${plugin}/${folderName}`;
				if (error) {
					this.refusedInstances.push({ plugin: instancePath(plugin, folderName), message: error });
					continue;
				}
				present.add(type);
				if (this.instanceSignatures.get(type) === signature) continue;
				await this.registerScoreboard(instancePath(plugin, folderName), type, {
					dropin: true,
					sourceDir: folder,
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
		const plugin = core?.config?.instances;
		const templateEntries = plugin && helpersAt(core.pluginPath)?.templateEntries;
		if (!templateEntries) return { success: false, message: `${type} has no instances` };
		const result = createInstance(plugin, { name, entries: await templateEntries() });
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
		const stored = this.storedOptions(source.pluginPath);
		const { payload } = savedOptionEntries(source.config.options, stored.entries, values, fop);
		const result = createInstance(this.scoreboards.get(source.config.instanceOf).config.instances, {
			name, entries: fileEntries(source.runtimePaths.sourceDir), options: payload.options
		});
		if (result.success) await this.refreshDropins();
		return result;
	}

	/** Delete an instance: its settings and its files. */
	async deleteInstance(type) {
		const source = this.instanceAt(type);
		if (!source) return { success: false, message: `${type} is not an instance` };
		const result = deleteInstance({ folder: source.runtimePaths.sourceDir, name: source.config.instanceName });
		if (result.success) await this.refreshDropins();
		return result;
	}

	/** An instance as a zip file, for another tracker: what is saved, without the passwords. */
	downloadInstance(type) {
		const source = this.instanceAt(type);
		if (!source) return { success: false, message: `${type} is not an instance` };
		const folder = source.runtimePaths.sourceDir;
		const folderName = basename(folder);
		const plugin = this.scoreboards.get(source.config.instanceOf).config.instances;
		const secretKeys = source.config.options.filter((option) => option.type === 'password').map((option) => option.key);
		const zip = instanceZip(plugin, { folderName, folder, name: source.config.instanceName }, secretKeys);
		return { success: true, binary: true, buffer: zip.toString('base64'), contentType: 'application/zip', filename: `${plugin}-${folderName}.zip` };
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
	 * @param {Object|null} runtimePaths - Paths for runtime-discovered plugins
	 */
	async registerScoreboard(pluginPath, folderName = null, runtimePaths = null) {
		if (!folderName) {
			folderName = pluginPath;
		}
		
		try {
			let config, configModule, dataHelper, actionHandler, assetHandler = null;
			
			if (runtimePaths?.dropin) {
				configModule = runtimePaths.configModule;
				config = configModule.default || configModule;
				const helpersModule = runtimePaths.helpersModule;
				dataHelper = helpersModule?.getScoreboardData || helpersModule?.processData || helpersModule?.default;
				actionHandler = helpersModule?.handleAction || null;
				assetHandler = helpersModule?.getAsset || null;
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
						const helpersModule = await importFile(helpersUrl);
						dataHelper = helpersModule.getScoreboardData || helpersModule.processData || helpersModule.default;
						actionHandler = helpersModule.handleAction || null;
						assetHandler = helpersModule.getAsset || null;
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

				const helpersModule = helperModules[`../../plugins/${pluginPath}/helpers.data.js`];
				dataHelper = helpersModule
					? helpersModule.getScoreboardData || helpersModule.processData || helpersModule.default
					: null;
				actionHandler = helpersModule?.handleAction || null;
				assetHandler = helpersModule?.getAsset || null;

				if (this.extendedPlugins.has(pluginPath)) {
					const own = dropinAt(userPluginPath(pluginPath)).configModule;
					config = extendStandardConfig(config, own.default || own);
					if (own.calculateScore && helpersModule?.createHelpers) {
						dataHelper = helpersModule.createHelpers(own.calculateScore, { name: folderName, exports: own }).getScoreboardData;
					}
				}
			}

			const baseConfig = baseConfigOf(config);
			const extendsCore = isCore(baseConfig);
			config = clonePluginConfig(extendsCore ? inheritCoreConfig(this.withUserChanges(config.delegateTo, baseConfig), config) : config);
			const runtimeConfigOverride = loadRuntimeConfigOverride(pluginPath);
			if (runtimeConfigOverride) {
				protectStoredSecrets(runtimeConfigOverride, config);
				const overrideResult = applyConfigOverrideDefaults(config, runtimeConfigOverride.config);
				config = overrideResult.config;
				if (overrideResult.overriddenKeys.length > 0) {
					console.log(`[ScoreboardRegistry] Applied config-override.json5 for ${pluginPath}: ${overrideResult.overriddenKeys.join(', ')}`);
				}
			}

			// Handle delegateTo pattern: config-only plugins that extend a base plugin
			// If no dataHelper but config has delegateTo, load base plugin's createHelpers
			if (!dataHelper && config.delegateTo) {
				try {
					const basePluginPath = config.delegateTo;
					console.log(`[ScoreboardRegistry] ${folderName}: delegating to ${basePluginPath}`);
					
					// Get base plugin's helpers module
					let baseHelpersModule;
					const baseGlobKey = `../../plugins/${basePluginPath}/helpers.data.js`;
					
					if (providerAt(basePluginPath)) {
						baseHelpersModule = providerAt(basePluginPath).helpersModule;
					} else if (helperModules[baseGlobKey]) {
						// Build-time: use pre-imported module
						baseHelpersModule = helperModules[baseGlobKey];
					} else {
						// Runtime: try dynamic import from src/plugins
						const baseHelpersPath = resolve(process.cwd(), `src/plugins/${basePluginPath}/helpers.data.js`);
						if (existsSync(baseHelpersPath)) {
							baseHelpersModule = await import(/* @vite-ignore */ 'file://' + baseHelpersPath);
						}
					}
					
					if (baseHelpersModule?.createHelpers) {
						// Check if config exports a custom calculateScore function
						const customCalculateScore = configModule.calculateScore || null;
						
						if (customCalculateScore) {
							console.log(`[ScoreboardRegistry] ${folderName}: using custom calculateScore from config`);
						}
						
						// Create helpers with custom scoring (or null for default)
						// The second argument is everything the extension provides, for the base plugins that use more
						const derivedHelpers = baseHelpersModule.createHelpers(customCalculateScore, {
							name: folderName,
							directory: pluginDirectory(pluginPath, runtimePaths),
							userDirectory: userFolderOf(pluginPath),
							exports: configModule
						});
						assetHandler = derivedHelpers.getAsset || assetHandler;
						dataHelper = derivedHelpers.getScoreboardData;
						if (!actionHandler && derivedHelpers.handleAction) {
							actionHandler = derivedHelpers.handleAction;
						}

						// Inherit pages from base config if extension doesn't define its own
						if (!config.pages && baseConfig?.pages) {
							config.pages = baseConfig.pages;
						}
					} else {
						console.warn(`[ScoreboardRegistry] ${folderName}: base plugin ${basePluginPath} has no createHelpers export`);
					}
				} catch (delegateErr) {
					console.error(`[ScoreboardRegistry] ${folderName}: delegation failed:`, delegateErr.message);
				}
			}

			const type = folderName;

			this.scoreboards.set(type, {
				type,
				folderName,
				pluginPath,
				config,
				dataHelper,
				handleAction: actionHandler,
				getAsset: assetHandler,
				path: `../../plugins/${pluginPath}`,
				runtime: !!runtimePaths,
				runtimePaths
			});

			console.log(`[ScoreboardRegistry] Registered: ${type} (path: ${pluginPath}${runtimePaths ? ', runtime' : ''}${actionHandler ? ', has actions' : ''})`);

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
							dataHelper,
							handleAction: actionHandler,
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

	/** the configuration of a standard plugin, with the changes made by the config.js that the user has under its name */
	withUserChanges(pluginPath, config) {
		if (!this.extendedPlugins.has(pluginPath)) return config;
		const own = dropinAt(userPluginPath(pluginPath)).configModule;
		return extendStandardConfig(config, own.default || own);
	}

	/**
	 * Get scoreboard by type
	 */
	getScoreboard(type) {
		return this.scoreboards.get(type);
	}

	/**
	 * Persist the supplied option values as defaults for `type` by writing
	 * (or updating) config-override.json5 in the user's folder for the plugin. Only keys that the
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

		const writePath = overridePathOf(scoreboard.pluginPath);

		let stored;
		try {
			stored = this.storedOptions(scoreboard.pluginPath);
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
			writeOverrideFile(writePath, { ...stored.settings, ...payload });
		} catch (err) {
			return { success: false, error: 'write_failed', message: err.message };
		}

		return { success: true, path: writePath, savedKeys };
	}

	/**
	 * What is saved for a plugin, as stored (secrets still encrypted): the entries by key, which have the values of all the
	 * platforms, and what the file has besides the options, such as the name of an instance.
	 */
	storedOptions(pluginPath) {
		const path = overridePathOf(pluginPath);
		const { options = [], ...settings } = (existsSync(path) && JSON5.parse(readFileSync(path, 'utf8'))) || {};
		return { settings, entries: new Map(options.filter((entry) => entry?.key).map((entry) => [entry.key, entry])) };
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
					return { status: 'waiting', message: 'Waiting for resources...' };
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

