import { s as scoreboardRegistry } from './scoreboard-registry-DmmWuIAD.js';
import { competitionHub, logger } from '@owlcms/tracker-core';
import { w as withUploadButton } from './plugin-upload-Dgx2HNrl.js';
import { existsSync, readdirSync, readFileSync } from 'fs';
import { resolve, join } from 'path';
import { p as pluginsFolder } from './folders-B3AsHicd.js';
import '@owlcms/tracker-core/utils';
import './celebrations-media-BG8OEdnt.js';
import 'node:crypto';
import 'node:fs';
import 'node:path';
import 'node:os';
import 'json5';
import 'adm-zip';
import 'child_process';
import 'angular-expressions';
import '@owlcms/tracker-core/scoring';
import './plugin-loader-DHz69W4V.js';
import 'crypto';
import 'url';
import 'acorn';
import 'magic-string';
import 'svelte/compiler';
import 'node:url';

const defaultTitleByCategory = /* @__PURE__ */ new Map([
  ["standard", "Standard Scoreboards"],
  ["jury", "Jury"],
  ["team", "Team Scoreboards"],
  ["attempt-information", "Attempt Information"],
  ["documents", "Documents"],
  ["remote-control", "Remote Control"],
  ["video", "Video"],
  ["checkpoints", "Checkpoints"]
]);
const BUILT_IN_CATEGORIES = [
  "documents",
  "video",
  "jury",
  "team",
  "standard",
  "attempt-information",
  "checkpoints",
  "remote-control"
];
const SEPARATE_CATEGORIES = ["standard", "team", "attempt-information", "documents", "video", "remote-control"];
function isBuiltInTracker() {
  return process.env.TRACKER_BUILTIN === "true";
}
function defaultCategories() {
  return (isBuiltInTracker() ? BUILT_IN_CATEGORIES : SEPARATE_CATEGORIES).map((category) => ({ category, title: getDefaultTitle(category) }));
}
let cachedConfiguredLandingPageCategories = null;
function cloneCategories(categories) {
  return categories.map((section) => ({ ...section }));
}
function titleCaseCategory(category) {
  return String(category || "").split(/[-_]+/).filter(Boolean).map((part) => part.charAt(0).toUpperCase() + part.slice(1)).join(" ");
}
function getDefaultTitle(category) {
  return defaultTitleByCategory.get(category) || titleCaseCategory(category);
}
function toBooleanFlag(value) {
  return value === true;
}
function normalizeLandingPageCategories(rawConfig) {
  const rawCategories = Array.isArray(rawConfig?.categories) ? rawConfig.categories : null;
  if (!rawCategories) {
    return [];
  }
  const seenCategories = /* @__PURE__ */ new Set();
  const normalized = [];
  for (const entry of rawCategories) {
    let category = "";
    let title = "";
    let hidden = false;
    if (typeof entry === "string") {
      category = entry.trim();
    } else if (entry && typeof entry === "object") {
      category = String(entry.category || "").trim();
      title = String(entry.title || "").trim();
      hidden = toBooleanFlag(entry.hidden);
    }
    if (!category || seenCategories.has(category)) {
      continue;
    }
    seenCategories.add(category);
    normalized.push({
      category,
      title: title || getDefaultTitle(category),
      hidden
    });
  }
  return normalized;
}
function appendExtraCategories(categories, scoreboards = []) {
  const mergedCategories = cloneCategories(categories);
  const configuredCategories = new Set(mergedCategories.map((section) => section.category));
  for (const scoreboard of scoreboards) {
    const category = String(scoreboard?.category || "").trim();
    if (!category || configuredCategories.has(category) || defaultTitleByCategory.has(category)) {
      continue;
    }
    configuredCategories.add(category);
    mergedCategories.push({
      category,
      title: getDefaultTitle(category)
    });
  }
  return mergedCategories;
}
function getVisibleCategories(categories) {
  return categories.filter((section) => section?.hidden !== true).map(({ hidden, ...section }) => ({ ...section }));
}
function loadLandingPageCategoriesFromDisk() {
  const filePath = join(pluginsFolder(), "categories.json");
  if (existsSync(filePath)) {
    try {
      const normalized = normalizeLandingPageCategories(JSON.parse(readFileSync(filePath, "utf8")));
      if (normalized.length > 0) {
        logger.info(`[LandingPage] Loaded category override from ${filePath}`);
        return normalized;
      }
      logger.warn(`[LandingPage] Ignoring empty or invalid category override at ${filePath}`);
    } catch (error) {
      logger.warn(`[LandingPage] Failed to load category override from ${filePath}: ${error.message}`);
    }
  }
  return defaultCategories();
}
function loadLandingPageCategories(scoreboards = []) {
  if (!cachedConfiguredLandingPageCategories) {
    cachedConfiguredLandingPageCategories = loadLandingPageCategoriesFromDisk();
  }
  return getVisibleCategories(appendExtraCategories(cachedConfiguredLandingPageCategories, scoreboards));
}
const trackerVersion = "4.0.0-beta03";
const trackerCommit = "4ac22b9";
const trackerCoreVersion = "2.4.0-beta01";
const trackerCoreCommit = "11ef9b54946d20020814570a78e45995b6f39d81";
const builtAt = "2026-12-28T14:19:00.629Z";
const versionInfo = {
  trackerVersion,
  trackerCommit,
  trackerCoreVersion,
  trackerCoreCommit,
  builtAt
};
async function load() {
  await scoreboardRegistry.initialize();
  await scoreboardRegistry.refreshDropins();
  const allScoreboards = scoreboardRegistry.getAllScoreboards();
  const scoreboards = allScoreboards.filter((sb) => !sb.isSubPage).map((sb) => {
    const options = (sb.config.options || []).map((opt) => withUploadButton({
      ...opt,
      options: Array.isArray(opt.options) ? [...opt.options] : opt.options
    }));
    const config = {
      ...sb.config,
      options
    };
    return {
      type: sb.type,
      name: sb.config.name,
      description: sb.config.description,
      options,
      category: sb.config.category || "standard",
      hasInstances: Boolean(sb.config.instances),
      // One card, with a choice of competitions
      instanceOf: sb.config.instanceOf || null,
      // The type of the card that this competition is on
      instanceName: sb.config.instanceName || null,
      order: sb.config.order || 999,
      fopRequired: sb.config.fopRequired !== false,
      // Default to true if not specified
      standalone: sb.config.standalone || false,
      // Plugin works without OWLCMS data
      additionalDependencies: sb.config.additionalDependencies || [],
      config
      // Include full config for pages array access
    };
  });
  const availableFOPs = competitionHub.getAvailableFOPs();
  const databaseState = competitionHub.getDatabaseState();
  const competitionName = databaseState?.competition?.name || "OWLCMS Competition";
  const competitionSettings = databaseState?.competition || {};
  const hubLocales = competitionHub.getAvailableLocales();
  const availableLocales = (hubLocales.length > 0 ? hubLocales : ["en"]).filter((locale) => locale !== "es_419");
  const sanitizedLocales = availableLocales.filter((loc) => typeof loc === "string" && /^[A-Za-z0-9_-]+$/.test(loc));
  const displayLocales = sanitizedLocales.length > 0 ? sanitizedLocales : ["en"];
  const languageNames = {};
  let displayNames = null;
  if (typeof Intl !== "undefined" && Intl.DisplayNames) {
    try {
      displayNames = new Intl.DisplayNames(displayLocales, { type: "language" });
    } catch (err) {
      displayNames = null;
    }
  }
  const localePattern = /^[A-Za-z0-9_-]+$/;
  for (const locale of availableLocales) {
    const translations = competitionHub.getTranslations({ locale });
    const translated = translations?.["Tracker.LocaleName"];
    let intlName = null;
    if (displayNames && localePattern.test(locale)) {
      try {
        intlName = displayNames.of(locale);
      } catch {
      }
    }
    languageNames[locale] = translated || intlName || locale;
  }
  const confirmedFopsAvailable = typeof competitionHub.hasConfirmedFops === "function" ? competitionHub.hasConfirmedFops() : false;
  const landingPageCategories = loadLandingPageCategories(scoreboards);
  for (const sb of scoreboards) {
    if (!sb.options) continue;
    const regEntry = allScoreboards.find((r) => r.type === sb.type);
    for (const opt of sb.options) {
      if (typeof opt.options !== "string" || !opt.options.startsWith("dynamic:")) continue;
      if (opt.options === "dynamic:locales") {
        const defaultLang = opt.default || "en";
        opt.options = [...availableLocales].sort((a, b) => {
          if (a === defaultLang) return -1;
          if (b === defaultLang) return 1;
          if (a === "ia") return 1;
          if (b === "ia") return -1;
          return (languageNames[a] || a).localeCompare(languageNames[b] || b);
        });
      } else if (opt.options === "dynamic:templates") {
        const templates = [""];
        const pluginPath = regEntry?.pluginPath;
        if (pluginPath) {
          const templateDir = resolve("src/plugins", pluginPath, "templates");
          if (existsSync(templateDir)) {
            try {
              for (const entry of readdirSync(templateDir, { withFileTypes: true })) {
                if (entry.isFile() && entry.name.endsWith(".json")) {
                  templates.push(entry.name);
                }
              }
            } catch {
            }
          }
        }
        opt.options = templates;
      }
    }
  }
  return {
    scoreboards,
    dropinProblems: scoreboardRegistry.getDropinProblems(),
    landingPageCategories,
    fops: availableFOPs,
    competitionName,
    competitionSettings,
    hasData: availableFOPs.length > 0,
    hasConfirmedFops: confirmedFopsAvailable,
    availableLocales,
    languageNames,
    builtIn: isBuiltInTracker(),
    versionInfo
  };
}

var _page_server = /*#__PURE__*/Object.freeze({
  __proto__: null,
  load: load
});

const index = 2;
let component_cache;
const component = async () => component_cache ??= (await import('./_page.svelte-eDDcm81r.js')).default;
const server_id = "src/routes/+page.server.js";
const imports = ["_app/immutable/nodes/2.DbPAmH8j.js","_app/immutable/chunks/CWj6FrbW.js","_app/immutable/chunks/YCbJj4P9.js","_app/immutable/chunks/PXmWlm-i.js","_app/immutable/chunks/CUni5J-S.js","_app/immutable/chunks/CeLKj0z5.js","_app/immutable/chunks/CCMqOrpU.js","_app/immutable/chunks/CYlGc4pQ.js","_app/immutable/chunks/CFcAtVBG.js","_app/immutable/chunks/CVrao5BB.js","_app/immutable/chunks/BQ0mq2YD.js","_app/immutable/chunks/BKRttd9K.js","_app/immutable/chunks/DUhOgfhb.js","_app/immutable/chunks/kA-S8BdF.js","_app/immutable/chunks/C7K_vQOb.js","_app/immutable/chunks/CLwbOJgS.js","_app/immutable/chunks/B4jeABcJ.js","_app/immutable/chunks/PMDvA2hp.js"];
const stylesheets = ["_app/immutable/assets/2.peD9H9EZ.css"];
const fonts = [];

export { component, fonts, imports, index, _page_server as server, server_id, stylesheets };
//# sourceMappingURL=2-iEaxOqAd.js.map
