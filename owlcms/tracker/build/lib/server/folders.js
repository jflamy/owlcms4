/**
 * Where the files are. See specifications/sidecar/sidecar.md.
 *
 * - plugins/ belongs to the user: it is kept on updates.
 * - cache/ belongs to the tracker: it holds what owlcms sends, and can be deleted while the tracker is stopped.
 */

import { join, resolve } from 'path';

/** The user's plugins, extensions, templates and saved settings. */
export const pluginsFolder = () => resolve('plugins');

// the folders of src/plugins that only group the standard plugins
const GROUPS = /^(attemptboards|documents|jury|scoreboards|teams|video-overlays)\//;

/** The path that users see for a standard plugin: "medal-count" for "documents/medal-count". */
export const userPluginPath = (pluginPath) => pluginPath.replace(GROUPS, '');

/** The user's folder for a standard plugin, given its path such as "documents/medal-count". */
export const userPluginFolder = (pluginPath) => join(pluginsFolder(), userPluginPath(pluginPath));

/** The files received from owlcms: flags, logos, pictures, mappings, GAMX tables. */
export const cacheFolder = () => resolve('cache');

/** The folders whose files are at the /local/ addresses, in order. */
export const localAssetFolders = () => [cacheFolder(), join(pluginsFolder(), 'pages')];

/** Whether an address is that of a file of a plugin, /local/<plugin>/files/<name> or /local/<plugin>/<instance>/files/<name>. It has a route of its own. */
export const isPluginFileAddress = (pathname) => /^\/local\/[^/]+(\/[^/]+)?\/files\/[^/]+$/.test(pathname.split('?')[0]);
