import { resolve, join } from 'path';

const pluginsFolder = () => resolve("plugins");
const settingsFolder = () => resolve("settings");
const GROUPS = /^(attemptboards|documents|jury|scoreboards|teams|video-overlays)\//;
const userPluginPath = (pluginPath) => pluginPath.replace(GROUPS, "");
const cacheFolder = () => resolve("cache");
const localAssetFolders = () => [cacheFolder(), join(pluginsFolder(), "pages")];
const isPluginFileAddress = (pathname) => /^\/local\/[^/]+(\/[^/]+)?\/files\/[^/]+$/.test(pathname.split("?")[0]);

export { cacheFolder as c, isPluginFileAddress as i, localAssetFolders as l, pluginsFolder as p, settingsFolder as s, userPluginPath as u };
//# sourceMappingURL=folders-B3AsHicd.js.map
