import { resolve, join } from 'path';

const pluginsFolder = () => resolve("plugins");
const GROUPS = /^(attemptboards|documents|jury|scoreboards|teams|video-overlays)\//;
const userPluginPath = (pluginPath) => pluginPath.replace(GROUPS, "");
const userPluginFolder = (pluginPath) => join(pluginsFolder(), userPluginPath(pluginPath));
const cacheFolder = () => resolve("cache");
const localAssetFolders = () => [cacheFolder(), join(pluginsFolder(), "pages")];

export { userPluginFolder as a, cacheFolder as c, localAssetFolders as l, pluginsFolder as p, userPluginPath as u };
//# sourceMappingURL=folders-8MefNjby.js.map
