/**
 * Where the files are. See specifications/sidecar/sidecar.md.
 *
 * - plugins/ has what the authors of the plugins wrote. The tracker only reads it.
 * - settings/ has what the user saves and uploads for the plugins, built in the tracker or not. It is always kept on updates.
 * - cache/ belongs to the tracker: it holds what owlcms sends, and can be deleted while the tracker is stopped.
 */

import { join, resolve } from 'path';

/** The plugins and extensions added by the user, categories.json and pages/. Nothing is written there by the tracker. */
export const pluginsFolder = () => resolve('plugins');

/** The saved settings and the uploaded files of all the plugins, see plugin-instances.js. */
export const settingsFolder = () => resolve('settings');

// the folders of src/plugins that only group the standard plugins
const GROUPS = /^(attemptboards|documents|jury|scoreboards|teams|video-overlays)\//;

/** The path in plugins/ that changes or replaces a standard plugin: "medal-count" for "documents/medal-count". */
export const userPluginPath = (pluginPath) => pluginPath.replace(GROUPS, '');

/** The files received from owlcms: flags, logos, pictures, mappings, GAMX tables. */
export const cacheFolder = () => resolve('cache');

/** The folders whose files are at the /local/ addresses, in order. */
export const localAssetFolders = () => [cacheFolder(), join(pluginsFolder(), 'pages')];

/** Whether an address is that of a file of a plugin, /local/<plugin>/files/<name> or /local/<plugin>/<instance>/files/<name>. It has a route of its own. */
export const isPluginFileAddress = (pathname) => /^\/local\/[^/]+(\/[^/]+)?\/files\/[^/]+$/.test(pathname.split('?')[0]);
