import { j as json } from './index-Djsj11qr.js';
import { s as scoreboardRegistry } from './scoreboard-registry-B7lAu1BD.js';
import { b as buildOptions } from './build-options-BUvhquwM.js';
import '@owlcms/tracker-core';
import '@owlcms/tracker-core/utils';
import './celebrations-media-BG8OEdnt.js';
import 'node:crypto';
import 'node:fs';
import 'node:path';
import 'node:os';
import 'json5';
import './folders-DUlx5ECK.js';
import 'path';
import 'adm-zip';
import 'child_process';
import 'fs';
import 'url';
import 'angular-expressions';
import '@owlcms/tracker-core/scoring';
import './plugin-loader-D_9A7qcX.js';
import 'crypto';
import 'acorn';
import 'magic-string';
import 'svelte/compiler';

const INSTANCE_ACTIONS = ["createInstance", "copyInstance", "downloadInstance", "deleteInstance"];
async function GET({ url }) {
  if (url.searchParams.get("action") === "deleteInstance") {
    return json({ success: false, error: "post_required", message: "deleteInstance requires POST" }, { status: 405 });
  }
  return handleRequest(url);
}
async function POST({ url, request }) {
  if (!request.headers.get("content-type")?.startsWith("application/json")) {
    return handleRequest(url);
  }
  let body;
  try {
    body = await request.json();
  } catch {
    return json({ success: false, error: "invalid_options" }, { status: 400 });
  }
  if (!body || typeof body !== "object" || Array.isArray(body)) {
    return json({ success: false, error: "invalid_options" }, { status: 400 });
  }
  const searchParams = new URLSearchParams(url.searchParams);
  for (const [key, value] of Object.entries(body)) {
    if (key === "plugin" || key === "action" || value !== null && typeof value === "object") {
      return json({ success: false, error: "invalid_options" }, { status: 400 });
    }
    if (value !== void 0 && value !== null) searchParams.set(key, String(value));
  }
  return handleRequest(url, searchParams);
}
async function handleRequest(url, optionParams = url.searchParams) {
  const pluginName = url.searchParams.get("plugin");
  const action = url.searchParams.get("action") || "status";
  if (!pluginName) {
    return json({
      success: false,
      error: "missing_plugin",
      message: "Plugin name is required. Example: ?plugin=remoteControl&action=status"
    }, { status: 400 });
  }
  await scoreboardRegistry.initialize();
  const scoreboard = scoreboardRegistry.getScoreboard(pluginName);
  if (!scoreboard) {
    return json({
      success: false,
      error: "plugin_not_found",
      message: `Plugin "${pluginName}" not found`
    }, { status: 404 });
  }
  const isGeneric = action === "saveOptions" || INSTANCE_ACTIONS.includes(action);
  if (typeof scoreboard.handleAction !== "function" && !isGeneric) {
    return json({
      success: false,
      error: "no_action_handler",
      message: `Plugin "${pluginName}" does not support actions`
    }, { status: 400 });
  }
  const options = buildOptions({
    scoreboard,
    url: { searchParams: optionParams },
    reservedKeys: /* @__PURE__ */ new Set(["plugin", "action"]),
    registry: scoreboardRegistry
  });
  try {
    let result;
    if (action === "saveOptions") {
      if (scoreboard.config?.persistOptions === false) {
        return json({
          success: false,
          error: "save_disabled",
          message: `Plugin "${pluginName}" has persistOptions disabled`
        }, { status: 400 });
      }
      result = scoreboardRegistry.saveOptionDefaults(pluginName, options, options.fop || "");
      if (result.success) {
        result = {
          ...result,
          message: scoreboard.config.instanceOf ? `${scoreboard.config.instanceName} was saved.` : `Saved defaults for ${result.savedKeys.length} option(s).`,
          refreshRegistry: true,
          refreshData: true
        };
      } else {
        result = {
          ...result,
          message: result.message || `Could not save defaults: ${result.error}`
        };
      }
    } else if (action === "createInstance") {
      result = await scoreboardRegistry.createInstance(pluginName, options.instanceName);
    } else if (action === "copyInstance") {
      result = await scoreboardRegistry.copyInstance(pluginName, options.instanceName, options, options.fop || "");
    } else if (action === "downloadInstance") {
      result = scoreboardRegistry.downloadInstance(pluginName);
    } else if (action === "deleteInstance") {
      result = await scoreboardRegistry.deleteInstance(pluginName);
    } else {
      result = await scoreboard.handleAction({ action, options });
    }
    if (result?.refreshRegistry === true) {
      const registryRefreshed = await scoreboardRegistry.reloadScoreboard(pluginName);
      result = {
        ...result,
        registryRefreshed
      };
    }
    if (result.binary === true && result.buffer && result.contentType && result.filename) {
      const buffer = Buffer.from(result.buffer, "base64");
      return new Response(buffer, {
        headers: {
          "Content-Type": result.contentType,
          "Content-Disposition": `attachment; filename="${result.filename}"`,
          "Cache-Control": "no-cache"
        }
      });
    }
    return json(result);
  } catch (error) {
    console.error(`[Plugin Action] Error in ${pluginName}.${action}:`, error);
    return json({
      success: false,
      error: "action_failed",
      message: error.message
    }, { status: 500 });
  }
}

export { GET, POST };
//# sourceMappingURL=_server-B7iWsOf4.js.map
