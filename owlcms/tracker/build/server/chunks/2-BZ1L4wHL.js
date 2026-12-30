import { h as homePageLanguage, L as LANGUAGE_COOKIE, s as scoreboardRegistry, t as translatedDialog, c as cardTexts, a as translatedSections, b as activeChampionshipNames, d as homeTexts, e as homePageState, o as owlcmsPlatforms, C as CATEGORY_TEXTS } from './scoreboard-registry-Dsg3vMV_.js';
import { competitionHub, logger } from '@owlcms/tracker-core';
import { w as withUploadButton } from './plugin-upload-4vLZp0TH.js';
import { existsSync, readdirSync, readFileSync } from 'fs';
import { resolve, join } from 'path';
import { p as pluginsFolder } from './folders-B3AsHicd.js';
import { l as languageIn } from './url-language-Di9rgs0B.js';
import '@owlcms/tracker-core/utils';
import 'node:fs';
import 'node:path';
import './celebrations-media-BG8OEdnt.js';
import 'node:crypto';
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

const defaultTitleByCategory = new Map(Object.entries(CATEGORY_TEXTS).map(([category, { english }]) => [category, english]));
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
const trackerVersion = "4.0.0-rc04";
const trackerCommit = "31808b6";
const trackerCoreVersion = "2.4.0";
const trackerCoreCommit = "91b9b984ce36d92249bd3beeed0035cbae9e95ca";
const builtAt = "2026-12-30T15:50:03.299Z";
const versionInfo = {
  trackerVersion,
  trackerCommit,
  trackerCoreVersion,
  trackerCoreCommit,
  builtAt
};
async function load({ url, cookies, request }) {
  const language = homePageLanguage({
    requested: languageIn(url.searchParams),
    saved: cookies.get(LANGUAGE_COOKIE),
    acceptLanguage: request.headers.get("accept-language")
  });
  await scoreboardRegistry.initialize();
  await scoreboardRegistry.refreshDropins();
  const allScoreboards = scoreboardRegistry.getAllScoreboards();
  const textsOf = (sb) => cardTexts(sb.type, sb.config, scoreboardRegistry.getStandardConfig(sb.pluginPath), language, sb.translations);
  const scoreboards = allScoreboards.filter((sb) => !sb.isSubPage).map((sb) => {
    const config = translatedDialog({
      ...sb.config,
      options: (sb.config.options || []).map((opt) => withUploadButton({
        ...opt,
        options: Array.isArray(opt.options) ? [...opt.options] : opt.options
      }))
    }, language, sb.translations);
    const { options } = config;
    const card = sb.config.instanceOf && scoreboardRegistry.getScoreboard(sb.config.instanceOf);
    const texts = textsOf(card || sb);
    return {
      type: sb.type,
      name: card ? `${sb.config.instanceName} - ${texts.name}` : texts.name,
      description: texts.description,
      options,
      category: sb.config.category || "standard",
      hasInstances: Boolean(sb.config.instances),
      // One card, with a choice of settings
      instanceOf: sb.config.instanceOf || null,
      // The type of the card that this instance is on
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
  const byLanguageName = (a, b) => {
    if (a === "ia") return 1;
    if (b === "ia") return -1;
    return (languageNames[a] || a).localeCompare(languageNames[b] || b);
  };
  const landingPageCategories = translatedSections(loadLandingPageCategories(scoreboards), language);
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
          return byLanguageName(a, b);
        });
      } else if (opt.options === "dynamic:championships") {
        opt.options = activeChampionshipNames(databaseState);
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
    owlcmsFops: owlcmsPlatforms(),
    // null until OWLCMS has sent its platforms
    competitionName,
    competitionSettings,
    hasData: availableFOPs.length > 0,
    ...homePageState(),
    language,
    texts: homeTexts(language),
    // for the drop-down of the page: empty until OWLCMS has sent the translations
    pageLanguages: hubLocales.length > 0 ? availableLocales.filter((locale) => locale !== "ia").sort(byLanguageName) : [],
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
const component = async () => component_cache ??= (await import('./_page.svelte-Cc7w3szI.js')).default;
const server_id = "src/routes/+page.server.js";
const imports = ["_app/immutable/nodes/2.CD1ZgfLY.js","_app/immutable/chunks/CWj6FrbW.js","_app/immutable/chunks/CwxOBB6x.js","_app/immutable/chunks/CxtfOWf-.js","_app/immutable/chunks/j6bTpuDp.js","_app/immutable/chunks/Df-ELpSR.js","_app/immutable/chunks/yUITB7ue.js","_app/immutable/chunks/AT7rfVe-.js","_app/immutable/chunks/B5ZeMTMy.js","_app/immutable/chunks/DD_k6l4G.js","_app/immutable/chunks/CLp8-Hua.js","_app/immutable/chunks/C2JKSmZw.js","_app/immutable/chunks/PBllQjkY.js","_app/immutable/chunks/BegUEJS_.js","_app/immutable/chunks/DFkucNtd.js","_app/immutable/chunks/CLwbOJgS.js","_app/immutable/chunks/T1BeAlAl.js","_app/immutable/chunks/Dy1ochh6.js","_app/immutable/chunks/DL4cD_m4.js","_app/immutable/chunks/BvzOKIkW.js"];
const stylesheets = ["_app/immutable/assets/2.D8s-UWZa.css"];
const fonts = [];

export { component, fonts, imports, index, _page_server as server, server_id, stylesheets };
//# sourceMappingURL=2-BZ1L4wHL.js.map
