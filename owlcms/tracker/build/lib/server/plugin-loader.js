/**
 * Prepares the drop-in plugins, those that the user puts in the plugins folder: it does when the tracker runs what the build
 * does for the standard plugins. See specifications/sidecar/sidecar.md.
 *
 * - Each top-level folder of plugins/ is a unit, prepared as a whole in cache/plugins/<unit>/<version>/, because its plugins
 *   can share files. The version is a signature of the files, so a change has a new address for Node and the browsers.
 * - server/ has the JavaScript files, client/ has the pages and what they import. Templates, graphics and other files are
 *   not copied: `import.meta.url` gives the address of the original file, in the plugins folder.
 * - A version is used only once it is prepared and its server files are loaded. Until then the previous one stays in use,
 *   also after a restart.
 */

import fs from 'fs';
import path from 'path';
import { createHash } from 'crypto';
import { pathToFileURL } from 'url';
import * as acorn from 'acorn';
import MagicString from 'magic-string';
import * as svelte from 'svelte/compiler';
import { cacheFolder, pluginsFolder } from './folders.js';
import { importFile } from './native-import.js';

/** what the drop-ins import from the tracker, see scripts/copy-runtime-server-files.js */
const libFolder = () => path.resolve('build/lib');
// files/ has what the user uploads, private/ is for what a plugin keeps to itself, instances/ has the settings and files of each
// competition: a change there does not change the plugin
const IGNORED_FOLDERS = new Set(['node_modules', 'tests', 'uploads', 'files', 'private', 'instances']);
const IGNORED_FILES = /^config-override\.json5$|\.(test|spec)\.js$|\.tmp$/;

const posix = path.posix;
const isFolder = (folder) => fs.statSync(folder, { throwIfNoEntry: false })?.isDirectory() === true;

function filesOf(folder, relative = '') {
	return fs.readdirSync(path.join(folder, relative), { withFileTypes: true }).flatMap((entry) => {
		const file = posix.join(relative, entry.name);
		if (entry.name.startsWith('.')) return [];
		if (isFolder(path.join(folder, file))) return IGNORED_FOLDERS.has(entry.name) ? [] : filesOf(folder, file);
		return IGNORED_FILES.test(entry.name) ? [] : [file];
	});
}

/** The locations count, because the prepared files contain the addresses of the original files and of the tracker's. */
function signatureOf(folder, files) {
	const hash = createHash('sha1').update(`${svelte.VERSION}\n${folder}\n${libFolder()}\n`);
	const libSignature = path.join(libFolder(), 'signature.txt');
	if (fs.existsSync(libSignature)) hash.update(fs.readFileSync(libSignature));
	for (const file of files) {
		const { size, mtimeMs } = fs.statSync(path.join(folder, file));
		hash.update(`${file}|${size}|${mtimeMs}\n`);
	}
	return hash.digest('hex').slice(0, 12);
}

/** An error to show to the user: the file, relative to the plugins folder, the line when it is known, and the reason. */
function pluginError(unit, file, line, message) {
	return new Error(`${unit}/${file}${line ? ` line ${line}` : ''}: ${message.split('\n')[0]}`);
}

/** Replace the modules named in the imports, and import.meta.url. */
function link(code, { fail, moduleFor, url }) {
	let tree;
	try {
		tree = acorn.parse(code, { ecmaVersion: 'latest', sourceType: 'module', locations: true });
	} catch (error) {
		throw fail(error.message.replace(/ \(\d+:\d+\)$/, ''), error.loc?.line);
	}
	const output = new MagicString(code);
	const visit = (node) => {
		if (Array.isArray(node)) return node.forEach(visit);
		if (!node || typeof node.type !== 'string') return;
		if (/^(ImportDeclaration|ExportNamedDeclaration|ExportAllDeclaration|ImportExpression)$/.test(node.type) && node.source?.type === 'Literal') {
			const name = node.source.value;
			const target = moduleFor(name, (message) => fail(message, node.loc.start.line));
			if (target !== name) output.overwrite(node.source.start, node.source.end, JSON.stringify(target));
		}
		if (url && node.type === 'MemberExpression' && node.object.type === 'MetaProperty' && node.property.name === 'url') {
			output.overwrite(node.start, node.end, JSON.stringify(url));
		}
		for (const key in node) if (key !== 'loc' && typeof node[key] === 'object') visit(node[key]);
	};
	visit(tree);
	return output.toString();
}

function write(file, text) {
	fs.mkdirSync(path.dirname(file), { recursive: true });
	fs.writeFileSync(file, text);
}

/** Write a unit in the output folder, ready for Node and for the browsers. */
function prepare(unit, folder, files, output) {
	const known = new Set(files);
	const read = (file) => fs.readFileSync(path.join(folder, file), 'utf8');

	/** a file of the unit imported by another one, with or without its .js */
	const target = (from, name, fail) => {
		const file = posix.join(posix.dirname(from), name);
		if (known.has(file)) return { file, name };
		if (known.has(`${file}.js`)) return { file: `${file}.js`, name: `${name}.js` };
		throw fail(`cannot find '${name}'`);
	};
	const rawText = (from, name, side, fail) => {
		const { file } = target(from, name.slice(0, -'?raw'.length), fail);
		write(path.join(output, side, `${file}.raw.js`), `export default ${JSON.stringify(read(file))};\n`);
		return name.replace(/\?raw$/, '.raw.js');
	};

	for (const file of files.filter((name) => name.endsWith('.js'))) {
		write(path.join(output, 'server', file), link(read(file), {
			fail: (message, line) => pluginError(unit, file, line, message),
			url: pathToFileURL(path.join(folder, file)).href,
			moduleFor: (name, fail) => {
				if (name.endsWith('?raw')) return rawText(file, name, 'server', fail);
				if (name.startsWith('.')) return target(file, name, fail).name;
				if (!name.startsWith('$')) return name;
				const lib = path.join(libFolder(), name.replace(/^\$lib\//, '').replace(/(\.js)?$/, '.js'));
				if (!name.startsWith('$lib/') || !fs.existsSync(lib)) throw fail(`'${name}' is not provided by this version of the tracker`);
				return pathToFileURL(lib).href;
			}
		}));
	}

	const pages = files.filter((name) => /(^|\/)page[^/]*\.svelte$/.test(name));
	const done = new Set();
	while (pages.length > 0) {
		const file = pages.pop();
		if (done.has(file)) continue;
		done.add(file);
		const isSvelte = file.endsWith('.svelte');
		const fail = (message, line) => pluginError(unit, file, line, message);
		let code = read(file);
		if (isSvelte) {
			try {
				code = svelte.compile(code, { filename: file, generate: 'client', css: 'injected', dev: false }).js.code;
			} catch (error) {
				throw fail(error.message, error.start?.line);
			}
		}
		write(path.join(output, 'client', isSvelte ? `${file}.js` : file), link(code, {
			// the lines of a translated page are not those of the user's file
			fail: (message, line) => fail(message, isSvelte ? null : line),
			moduleFor: (name, failHere) => {
				if (name.endsWith('?raw')) return rawText(file, name, 'client', failHere);
				if (name === 'svelte' || name.startsWith('svelte/')) return `/plugin-runtime/${name}.js`;
				if (/^\$(lib|app)\//.test(name)) return `/plugin-runtime/${name.slice(1).replace(/\.js$/, '')}.js`;
				if (!name.startsWith('.')) throw failHere(`'${name}' cannot be used in a page`);
				const imported = target(file, name, failHere);
				pages.push(imported.file);
				return imported.file.endsWith('.svelte') ? `${imported.name}.js` : imported.name;
			}
		}));
	}
}

/** The plugins of a prepared unit, with their server modules. */
async function loadPlugins(unit, folder, version) {
	const server = path.join(cacheFolder(), 'plugins', unit, version, 'server');
	const plugins = [];
	const load = async (file) => {
		try {
			return await importFile(pathToFileURL(path.join(server, file)).href);
		} catch (error) {
			throw pluginError(unit, file, null, error.message);
		}
	};
	const files = isFolder(server) ? filesOf(server) : [];
	for (const file of files.filter((name) => posix.basename(name) === 'config.js')) {
		const relative = posix.dirname(file);
		const helpers = posix.join(relative, 'helpers.data.js');
		plugins.push({
			dropin: true,
			pluginPath: posix.join(unit, relative),
			sourceDir: path.join(folder, relative),
			configModule: await load(file),
			helpersModule: files.includes(helpers) ? await load(helpers) : null,
			hasCode: files.includes(helpers) || filesOf(path.join(folder, relative)).some((name) => /^page[^/]*\.svelte$/.test(name)),
			pages: encodeURI(posix.join('/plugins', unit, version, relative))
		});
	}
	return plugins;
}

/** unit -> { version in use, tried: last signature seen, plugins, error } */
const units = new Map();

async function refreshUnit(unit, folder, files) {
	const cache = path.join(cacheFolder(), 'plugins', unit);
	const marker = path.join(cache, 'current.txt');
	const signature = signatureOf(folder, files);
	const state = units.get(unit) ?? { version: null, tried: null, plugins: [], error: null };
	units.set(unit, state);
	if (state.tried === signature) return false;
	state.tried = signature;

	const use = async (version) => {
		state.plugins = await loadPlugins(unit, folder, version);
		state.version = version;
	};
	const started = performance.now();
	try {
		if (!isFolder(path.join(cache, signature))) {
			const temporary = path.join(cache, `${signature}.tmp`);
			fs.rmSync(temporary, { recursive: true, force: true });
			try {
				prepare(unit, folder, files, temporary);
				fs.renameSync(temporary, path.join(cache, signature));
			} finally {
				fs.rmSync(temporary, { recursive: true, force: true });
			}
		}
		const previous = state.version;
		await use(signature);
		state.error = null;
		write(marker, signature);
		// the previous version is kept for the pages that are being opened
		for (const entry of fs.readdirSync(cache, { withFileTypes: true })) {
			if (entry.isDirectory() && ![signature, previous].includes(entry.name)) fs.rmSync(path.join(cache, entry.name), { recursive: true, force: true });
		}
		console.log(`[PluginLoader] ${unit}: ready in ${Math.round(performance.now() - started)} ms`);
	} catch (error) {
		state.error = error.message;
		if (!state.version && fs.existsSync(marker)) {
			try {
				await use(fs.readFileSync(marker, 'utf8'));
			} catch (previousError) {
				console.error(`[PluginLoader] ${unit}: the previous version cannot be used either: ${previousError.message}`);
			}
		}
		console.error(`[PluginLoader] ${state.error}${state.version ? ', using the previous version' : ''}`);
	}
	return true;
}

/**
 * Prepare the drop-ins that changed since the last call. The caller must wait for one call to end before the next.
 * @returns {Promise<boolean>} true when the plugins or their errors may be different
 */
export async function refreshDropins() {
	const folder = pluginsFolder();
	const names = isFolder(folder) ? fs.readdirSync(folder).filter((name) => !name.startsWith('.') && isFolder(path.join(folder, name))) : [];
	let changed = false;
	const present = new Set();
	for (const unit of names) {
		if (IGNORED_FOLDERS.has(unit)) continue;
		const files = filesOf(path.join(folder, unit));
		// a folder can have only templates or saved settings
		if (!files.some((file) => /\.(js|svelte)$/.test(file))) continue;
		present.add(unit);
		if (await refreshUnit(unit, path.join(folder, unit), files)) changed = true;
	}
	for (const unit of [...units.keys()]) {
		if (present.has(unit)) continue;
		units.delete(unit);
		changed = true;
	}
	return changed;
}

/** The plugins in use, in the order of their folders. */
export const dropinPlugins = () => [...units.values()].flatMap((state) => state.plugins);

/** The errors to show: what is wrong, and whether a previous version is in use. */
export const dropinErrors = () => [...units].filter(([, state]) => state.error)
	.map(([unit, state]) => ({ plugin: unit, message: state.error, previousInUse: Boolean(state.version) }));

/** The file for an address /plugins/<unit>/<version>/<file>, or null. */
export function dropinClientFile(address) {
	const [unit, version, ...file] = address.split('/');
	if (!units.has(unit) || !/^[0-9a-f]{12}$/.test(version ?? '')) return null;
	const client = path.join(cacheFolder(), 'plugins', unit, version, 'client');
	const resolved = path.resolve(client, file.join('/'));
	return resolved.startsWith(client + path.sep) && resolved.endsWith('.js') && fs.existsSync(resolved) ? resolved : null;
}
