import { resolve, join } from 'path';

const pluginsFolder = () => resolve("plugins");
const GROUPS = /^(attemptboards|documents|jury|scoreboards|teams|video-overlays)\//;
const userPluginPath = (pluginPath) => pluginPath.replace(GROUPS, "");
const userPluginFolder = (pluginPath) => join(pluginsFolder(), userPluginPath(pluginPath));
const cacheFolder = () => resolve("cache");
const localAssetFolders = () => [cacheFolder(), join(pluginsFolder(), "pages")];
const isPluginFileAddress = (pathname) => /^\/local\/[^/]+(\/[^/]+)?\/files\/[^/]+$/.test(pathname.split("?")[0]);

export { userPluginFolder as a, cacheFolder as c, isPluginFileAddress as i, localAssetFolders as l, pluginsFolder as p, userPluginPath as u };
//# sourceMappingURL=folders-DUlx5ECK.js.map
