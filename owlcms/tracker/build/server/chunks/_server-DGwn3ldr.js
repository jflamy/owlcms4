import { j as json } from './index-Djsj11qr.js';
import { f as LANGUAGE_HEADER, s as scoreboardRegistry, m as messageText, g as optionFileChoices, j as saveOptionFile, k as translatedResult } from './scoreboard-registry-Dsg3vMV_.js';
import { b as buildOptions } from './build-options-4i10R_Kb.js';
import { S as SAVE_FILE, L as LIST_FILES } from './plugin-upload-4vLZp0TH.js';
import '@owlcms/tracker-core';
import '@owlcms/tracker-core/utils';
import 'node:fs';
import 'node:path';
import './folders-B3AsHicd.js';
import 'path';
import './celebrations-media-BG8OEdnt.js';
import 'node:crypto';
import 'node:os';
import 'json5';
import 'adm-zip';
import 'child_process';
import 'fs';
import 'angular-expressions';
import '@owlcms/tracker-core/scoring';
import './plugin-loader-DHz69W4V.js';
import 'crypto';
import 'url';
import 'acorn';
import 'magic-string';
import 'svelte/compiler';
import 'node:url';
import './url-language-Di9rgs0B.js';

const FILE_ACTIONS = [LIST_FILES, SAVE_FILE];
const COPY_PLATFORM = "copyPlatform";
const DELETE_PLATFORM = "deletePlatform";
const INSTANCE_ACTIONS = ["createInstance", "copyInstance", "downloadInstance", "deleteInstance"];
async function GET({ url }) {
  const action = url.searchParams.get("action");
  if (["deleteInstance", COPY_PLATFORM, DELETE_PLATFORM, SAVE_FILE].includes(action)) {
    return json({ success: false, error: "post_required", message: `${action} requires POST` }, { status: 405 });
  }
  return handleRequest(url);
}
async function POST({ url, request }) {
  const language = request.headers.get(LANGUAGE_HEADER);
  if (!request.headers.get("content-type")?.startsWith("application/json")) {
    return handleRequest(url, url.searchParams, language);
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
  return handleRequest(url, searchParams, language);
}
async function handleRequest(url, optionParams = url.searchParams, language = null) {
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
  const isGeneric = ["saveOptions", COPY_PLATFORM, DELETE_PLATFORM].includes(action) || INSTANCE_ACTIONS.includes(action) || FILE_ACTIONS.includes(action);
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
          message: scoreboard.config.instanceOf ? messageText("Saved", scoreboard.config.instanceName) : messageText("DefaultsSaved", result.savedKeys.length),
          refreshRegistry: true,
          refreshData: true
        };
      } else {
        result = {
          ...result,
          message: result.message || messageText("DefaultsNotSaved", result.error)
        };
      }
    } else if (action === COPY_PLATFORM) {
      result = scoreboardRegistry.copyPlatform(pluginName, options.platformName, options);
      if (result.success) result = { ...result, refreshRegistry: true };
    } else if (action === DELETE_PLATFORM) {
      result = scoreboardRegistry.deletePlatform(pluginName, options.fop);
      if (result.success) result = { ...result, refreshRegistry: true };
    } else if (action === LIST_FILES) {
      result = { success: true, optionChoices: optionFileChoices(scoreboard) };
    } else if (action === SAVE_FILE) {
      result = await saveOptionFile(scoreboard, options);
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
    return json(translatedResult(result, language, scoreboard.translations));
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
//# sourceMappingURL=_server-DGwn3ldr.js.map
