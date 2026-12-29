import { competitionHub, logger, formatCategoryDisplay } from '@owlcms/tracker-core';
import { parseFormattedNumber, buildCacheKey, extractTimerAndDecisionState, findSessionAthlete, extractTimers, extractDecisionState, computeDisplayMode, computeAttemptBarVisibility as computeAttemptBarVisibility$1, hasCurrentAthlete as hasCurrentAthlete$1, logAttemptBarDebug, isBreakMode as isBreakMode$1, getFlagUrl as getFlagUrl$1, compareIsoDateTimes, formatIsoDate, formatIsoTime, buildMedalLiftsResolver, extractDecisionDisplayDefaults, findDecisionLift, attemptsOf, formatLiftLabel, buildJuryReviewLabels, extractCurrentAttempt as extractCurrentAttempt$1, inferGroupName as inferGroupName$2, buildSessionInfo as buildSessionInfo$1, snapshotDecisionBlock, buildDecisionBlockLabels, getPictureUrl as getPictureUrl$1, buildJuryReview, formatJuryReview, isLiftAttempted, isJuryComplete, parseIsoDate, inferBreakMessage as inferBreakMessage$2, resolveRankLabels, buildCategoryLookup as buildCategoryLookup$1, getLogoUrl, formatRankDisplay, registerCache as registerCache$1 } from '@owlcms/tracker-core/utils';
import { existsSync as existsSync$1, readdirSync, statSync as statSync$1, readFileSync as readFileSync$1, renameSync, rmSync, mkdirSync, writeFileSync, openSync, writeSync, closeSync } from 'node:fs';
import { join, extname, parse, basename, dirname, relative, resolve as resolve$1, sep } from 'node:path';
import { u as userPluginPath, s as settingsFolder, p as pluginsFolder } from './folders-B3AsHicd.js';
import { r as registerCelebrationsMediaDirectory } from './celebrations-media-BG8OEdnt.js';
import { homedir } from 'node:os';
import JSON5 from 'json5';
import { createDecipheriv, randomBytes, createCipheriv, createHash } from 'node:crypto';
import AdmZip from 'adm-zip';
import { spawn } from 'child_process';
import fs, { statSync, existsSync, readFileSync, readdirSync as readdirSync$1 } from 'fs';
import path$1, { join as join$1, resolve } from 'path';
import expressions from 'angular-expressions';
import { normalizeSinclairYear, normalizeMastersAgeFactorYear, getMastersAgeFactor, calculateGamx, Variant, calculateSinclairMasters, calculateSinclair2024, calculateSinclair2020, calculateSinclair, calculateQPoints, calculateTeamPoints } from '@owlcms/tracker-core/scoring';
import { r as refreshDropins, d as dropinPlugins, a as dropinErrors, i as importFile } from './plugin-loader-DHz69W4V.js';
import { fileURLToPath as fileURLToPath$1 } from 'node:url';
import { pathToFileURL, fileURLToPath } from 'url';

const HOME_TEXTS = {
  "Tracker.Home.Connected": "Connected · Platforms: {0}",
  "Tracker.Home.PluginErrors": "Plugins with errors",
  "Tracker.Home.PreviousVersion": "Using the previous version.",
  "Tracker.Home.Language": "Language",
  "Tracker.Home.Open": "Open",
  "Tracker.Home.Generate": "Generate",
  "Tracker.Home.Options": "Options",
  "Tracker.Home.EventSettingsHelp": "Settings shared by all platforms",
  "Tracker.Home.New": "New",
  "Tracker.Home.NewHelp": "Create new settings, starting from the default files and values",
  "Tracker.Home.NewPrompt": "Name of the new settings for {0}:",
  "Tracker.Home.Settings": "Settings",
  "Tracker.Home.NoSettings": "No settings yet",
  "Tracker.Home.PdfDelay": "Creating the PDF can take more than a minute.",
  "Tracker.Home.ReplaysFailed": "Unable to open Replays: {0}",
  "Tracker.Home.SettingsMissing": "These settings are no longer in the settings folder",
  // the options dialog
  "Tracker.Home.General": "General",
  "Tracker.Home.Files": "Files",
  "Tracker.Home.Yes": "Yes",
  "Tracker.Home.No": "No",
  "Tracker.Home.All": "All",
  "Tracker.Home.None": "None",
  "Tracker.Home.SelectedValue": "Selected value",
  "Tracker.Home.NotDetected": "{0} (not detected)",
  "Tracker.Home.RefreshList": "Refresh the list",
  "Tracker.Home.SaveDefaults": "Save as Defaults",
  "Tracker.Home.SaveDefaultsHelp": "Use these values from now on, for all platforms",
  "Tracker.Home.SaveHelp": "Save these settings for {0}",
  "Tracker.Home.CopyAsNew": "Copy As New",
  "Tracker.Home.CopyHelp": "Save these settings and the files under a new name. You stay on {0}.",
  "Tracker.Home.CopyPrompt": "Copy {0} as:",
  "Tracker.Home.Copied": "{0} was created. You are still editing {1}.",
  "Tracker.Home.DownloadHelp": "Download the settings and the files of {0} as a zip file, to unpack in the settings folder of another tracker",
  "Tracker.Home.DeleteHelp": "Delete {0}: its settings and its files",
  "Tracker.Home.DeleteConfirm": "Delete {0}? Its settings and its files are deleted from this computer. This cannot be undone.",
  "Tracker.Home.ExportResults": "Export Results",
  "Tracker.Home.ExportHelp": "Export the team results to Excel",
  "Tracker.Home.UnsavedPassword": "A changed password or token is used only once it is saved",
  "Tracker.Home.Upload": "Upload",
  "Tracker.Home.DownloadFile": "Download the file",
  "Tracker.Home.ReplaceFile": "Replace by a file ({0})",
  "Tracker.Home.AnyType": "any type",
  "Tracker.Home.Overwrite": 'A file named "{0}" already exists. Overwrite it?',
  "Tracker.Home.MoveUp": "Move {0} up",
  "Tracker.Home.MoveDown": "Move {0} down",
  "Tracker.Home.Remove": "Remove {0}",
  "Tracker.Home.ChooseItem": "Choose an item…",
  "Tracker.Home.InvalidList": "Invalid {0}: {1}",
  // what the notifications say
  "Tracker.Home.ActionDone": "Done",
  "Tracker.Home.ActionFailed": "This could not be done",
  "Tracker.Home.ErrorMessage": "Error: {0}",
  "Tracker.Home.UploadFailed": "Upload failed: {0}",
  "Tracker.Home.DownloadStarted": "Download started",
  "Tracker.Home.ProtocolMismatch": "Protocol version mismatch",
  "Tracker.Home.ProtocolReceived": "Received: {0}",
  "Tracker.Home.ProtocolRequired": "Required: {0} or later",
  "Tracker.Home.Dismiss": "Dismiss the notification"
};
const WAITING_KEY = "Tracker.WaitingForData";
const OWLCMS_TEXTS = {
  [WAITING_KEY]: "Waiting for competition data...",
  "Plugins_Menu": "Plug-ins",
  "Platform": "Platform",
  "SelectPlatform": "Select Platform",
  "Access.Grant.AllPlatforms": "All platforms",
  "Save": "Save",
  "Cancel": "Cancel",
  "Close": "Close",
  "Delete": "Delete",
  "Download": "Download",
  "Add": "Add",
  "ColorScheme.Light": "Light Mode",
  "ColorScheme.Dark": "Dark Mode"
};
const CATEGORY_TEXTS = {
  "standard": { key: "Tracker.Category.standard", english: "Standard Scoreboards" },
  "jury": { key: "Jury", english: "Jury" },
  "team": { key: "Tracker.Category.team", english: "Team Scoreboards" },
  "attempt-information": { key: "Tracker.Category.attempt-information", english: "Attempt Information" },
  "documents": { key: "Documents.Title", english: "Documents" },
  "remote-control": { key: "Tracker.Category.remote-control", english: "Remote Control" },
  "video": { key: "Tracker.Category.video", english: "Video" },
  "checkpoints": { key: "Tracker.Card.checkpoints.name", english: "Checkpoints" }
};
function cardKeys(type, config = {}) {
  return {
    name: config.nameKey || `Tracker.Card.${type}.name`,
    description: `Tracker.Card.${type}.description`
  };
}
function fillText(text, ...values) {
  return String(text).replace(/\{(\d+)\}/g, (placeholder, index) => index in values ? String(values[index]) : placeholder);
}
const RIGHT_TO_LEFT = ["ar", "he"];
const interfaceLanguage = (language) => RIGHT_TO_LEFT.includes(String(language || "").split(/[-_]/)[0].toLowerCase()) ? "en" : language;

const config$d = {
  // Display name
  name: "Attempt Bar",
  // Description on the home page. The name and the description are translated: see src/lib/home-texts.js
  description: "The current athlete in one bar, with the attempt, weight, clock or decisions, and the results underneath. Can be used as a video overlay.",
  // Category for grouping in the UI
  category: "attempt-information",
  // on the home page, sort order within the category
  order: 200,
  // Whether this scoreboard requires athlete pictures
  requiresPictures: false,
  // the board is computed on the server, also for decisions and jury votes
  refreshOnDecision: true,
  // User-configurable options
  options: [
    {
      key: "language",
      label: "Language",
      type: "select",
      options: "dynamic:locales",
      default: "en",
      description: "Language of the texts"
    }
  ]
};
const __vite_glob_0_0$1 = /* @__PURE__ */ Object.freeze(/* @__PURE__ */ Object.defineProperty({
  __proto__: null,
  default: config$d
}, Symbol.toStringTag, { value: "Module" }));
const config$c = {
  name: "Attempt Board",
  // OWLCMS already has the translations of the name
  nameKey: "AttemptBoard",
  description: "Full-screen display of the current athlete, with the weight, plates, clock and decisions.",
  category: "attempt-information",
  order: 30,
  requiresPictures: false,
  // the athlete under review and the review label are computed on the server
  refreshOnDecision: true,
  options: [
    {
      key: "language",
      label: "Language",
      type: "select",
      options: "dynamic:locales",
      default: "en",
      description: "Language of the texts"
    },
    {
      key: "showPlates",
      label: "Show Plates",
      type: "boolean",
      default: true,
      description: "Show the plates on the bar"
    },
    {
      key: "threeDPlates",
      label: "3D Plates",
      type: "boolean",
      default: true,
      description: "Draw the bar and the plates in 3D"
    },
    {
      key: "platesGallery",
      label: "Plates Gallery",
      type: "boolean",
      default: false,
      description: "Show the loading of the bar for any weight, to check the plates and the colors of the bars"
    },
    {
      key: "showTimer",
      label: "Show Timer",
      type: "boolean",
      default: true,
      description: "Show countdown timer"
    },
    {
      key: "showDecisions",
      label: "Show Decisions",
      type: "boolean",
      default: true,
      description: "Show referee decision lights"
    },
    {
      key: "showJuryVotes",
      label: "Show Jury Votes",
      type: "select",
      options: ["auto", "true", "false"],
      choiceLabels: { auto: "As set in OWLCMS", true: "Yes", false: "No" },
      default: "auto",
      description: "Show the circles of the jury under the referee lights"
    },
    {
      key: "juryCardSeconds",
      label: "Jury Card Duration (seconds)",
      type: "number",
      default: 5,
      min: 0,
      description: "How long the decision of the jury stays on the screen. 0: it is not shown"
    }
  ]
};
const __vite_glob_0_1$1 = /* @__PURE__ */ Object.freeze(/* @__PURE__ */ Object.defineProperty({
  __proto__: null,
  default: config$c
}, Symbol.toStringTag, { value: "Module" }));
const config$b = {
  name: "Celebrations",
  description: "An OWLCMS scoreboard, with a video shown for good lifts, no lifts and new records.",
  category: "video",
  order: 100,
  requiresPictures: false,
  options: [
    {
      key: "scoreboardUrl",
      label: "OWLCMS Scoreboard URL",
      type: "text",
      default: "",
      description: "Required. Address of the OWLCMS scoreboard to show, such as /displays/scoreboard?fop=A&token=..."
    },
    {
      key: "localVideoDirectory",
      label: "Local Celebration Video Folder",
      type: "text",
      default: "",
      description: "Optional. Full path of a folder on the tracker computer with goodLift.mp4, noLift.mp4 and newRecord.mp4. It is used instead of the three addresses."
    },
    {
      key: "videoGoodLiftUrl",
      label: "Good Lift Video URL",
      type: "text",
      default: "",
      description: "Video shown for a good lift, when no local folder is given"
    },
    {
      key: "videoNoLiftUrl",
      label: "No Lift Video URL",
      type: "text",
      default: "",
      description: "Video shown for a no lift, when no local folder is given"
    },
    {
      key: "videoNewRecordUrl",
      label: "New Record Video URL",
      type: "text",
      default: "",
      description: "Video shown for a new record, when no local folder is given"
    },
    {
      key: "videoMuted",
      label: "Mute Celebration Videos",
      type: "boolean",
      default: true,
      description: "Browsers can refuse to start a video that has sound. Uncheck only if the browser allows it."
    }
  ]
};
const __vite_glob_0_2$1 = /* @__PURE__ */ Object.freeze(/* @__PURE__ */ Object.defineProperty({
  __proto__: null,
  default: config$b
}, Symbol.toStringTag, { value: "Module" }));
const config$a = {
  name: "Checkpoints",
  description: "Copies the competition and its logs from OWLCMS to a folder on this computer at regular intervals.",
  category: "checkpoints",
  // on the home page, sort order within the category
  order: 10,
  // works on the whole competition, not on a platform
  fopRequired: false,
  // the page polls the plugin's status itself
  customSSE: true,
  // settings are edited and saved on the plugin page, not in the options dialog
  persistOptions: false,
  options: []
};
const __vite_glob_0_3$1 = /* @__PURE__ */ Object.freeze(/* @__PURE__ */ Object.defineProperty({
  __proto__: null,
  default: config$a
}, Symbol.toStringTag, { value: "Module" }));
const SECTIONS$1 = [
  {
    group: "athletes",
    label: "Athletes",
    print: "printAthletes",
    template: "athletesTemplate",
    defaultTemplate: "Athletes_A4.xlsx",
    printByDefault: true,
    filters: [
      { key: "athletesName", label: "Name" },
      { key: "athletesTeam", label: "Team", choices: true },
      { key: "athletesSession", label: "Session", choices: true }
    ]
  },
  {
    group: "coaches",
    label: "Coaches",
    print: "printCoaches",
    template: "coachesTemplate",
    defaultTemplate: "Coaches_A4.xlsx",
    printByDefault: false,
    filters: [
      { key: "coachesName", label: "Name" },
      { key: "coachesTeam", label: "Team", choices: true }
    ]
  },
  {
    group: "officials",
    label: "Officials",
    print: "printOfficials",
    template: "officialsTemplate",
    defaultTemplate: "TOs_A4.xlsx",
    printByDefault: false,
    filters: [
      { key: "officialsName", label: "Name" },
      { key: "officialsFederation", label: "Federation", choices: true }
    ]
  }
];
const PAGE_LAYOUTS = [
  "A4 1 per page (A6)",
  "A4 2 per page (A6)",
  "A4 4 per page (A6)",
  "Letter 1 per page (4x6 in)",
  "Letter 2 per page (4x6 in)"
];
function templateActions(section) {
  const params = { templateOption: section.template };
  return [
    {
      action: "downloadTemplate",
      label: "Download",
      title: "Download the selected template",
      params,
      download: true
    },
    {
      action: "openTemplate",
      label: "Open",
      title: "Open the selected template in Excel (only when the tracker runs on this computer)",
      params
    }
  ];
}
function sectionOptions(section) {
  const tab = { group: section.group, groupLabel: section.label };
  return [
    {
      key: section.print,
      label: `Print ${section.label} Badges`,
      type: "boolean",
      default: section.printByDefault,
      ...tab,
      description: `Include the ${section.label.toLowerCase()} in the document`
    },
    {
      key: section.template,
      label: "Template",
      type: "select",
      options: [],
      default: section.defaultTemplate,
      // checkUpload, in helpers.data.js, refuses the files that cannot be used as a template
      upload: { accept: ".xlsx" },
      actions: templateActions(section),
      ...tab,
      description: "Excel template for these badges"
    },
    // filters at the bottom of the tab; all the filled ones must match.
    // Filters with choices are checkbox lists filled from the competition data.
    ...section.filters.map(
      (filter) => filter.choices ? {
        key: filter.key,
        label: `${filter.label} Filter`,
        type: "multiselect",
        options: [],
        default: "",
        refreshAction: "listChoices",
        ...tab
      } : {
        key: filter.key,
        label: `${filter.label} Filter`,
        type: "text",
        default: "",
        ...tab,
        description: `Only the ${section.label.toLowerCase()} whose ${filter.label.toLowerCase()} contains this text (case and accents ignored). Empty for no restriction.`
      }
    )
  ];
}
const config$9 = {
  // Display name
  name: "Credentials",
  // OWLCMS already has the translations of the name
  nameKey: "Credentials",
  // Description on the home page. The name and the description are translated: see src/lib/home-texts.js
  description: "Accreditation badges for athletes, coaches and officials, made from Excel templates.",
  // one per competition, made with New. They inherit everything below
  instances: true,
  // Category for grouping in the UI
  category: "documents",
  // on the home page, sort order within the category
  order: 106,
  // FOP requirement: false = not used, true = required, 'optional' = show All button
  fopRequired: false,
  // Required resources, refreshed from OWLCMS before the document is produced
  requires: ["flags_zip", "pictures_zip", "logos_zip"],
  // Whether this document requires athlete pictures
  requiresPictures: true,
  // User-configurable options
  options: [
    ...SECTIONS$1.flatMap(sectionOptions),
    {
      key: "pageLayout",
      label: "Page Layout",
      type: "select",
      options: PAGE_LAYOUTS,
      choiceLabels: Object.fromEntries(PAGE_LAYOUTS.map((layout) => [layout, layout])),
      default: "A4 4 per page (A6)",
      group: "layout",
      groupLabel: "Layout",
      description: "Paper size and number of badges per sheet. Badges are made as large as possible, with the same proportions."
    },
    {
      key: "includeBackground",
      label: "Include Background Image",
      type: "boolean",
      default: true,
      group: "layout",
      groupLabel: "Layout",
      // shown on the Background tab, with the picture
      withUploads: true,
      description: "Draw the background picture behind every badge"
    },
    {
      key: "cutMarks",
      label: "Cut Marks",
      type: "boolean",
      default: false,
      group: "layout",
      groupLabel: "Layout",
      description: "Draw marks, or lines when the badges touch each other, where the sheet is cut"
    },
    {
      key: "language",
      label: "Language",
      type: "select",
      options: "dynamic:locales",
      default: "en",
      group: "layout",
      groupLabel: "Layout",
      description: "Language of translated texts, dates and numbers"
    },
    {
      key: "showGrid",
      label: "Show Grid",
      type: "boolean",
      default: false,
      group: "layout",
      groupLabel: "Layout",
      description: "Show the cells of the template and their names, to compare with Excel"
    }
  ],
  // the tab of the files that are replaced one at a time, handled in helpers.data.js: the templates have buttons next to their choice
  uploadsLabel: "Background",
  uploads: [
    { key: "background", label: "Background picture", accept: ".svg,.png,.jpg,.jpeg" }
  ],
  // The options dialog stays open after Open, to print other badges
  keepOptionsOpen: true,
  // This document covers the whole competition
  multiPlatform: true
};
const __vite_glob_0_4 = /* @__PURE__ */ Object.freeze(/* @__PURE__ */ Object.defineProperty({
  __proto__: null,
  default: config$9
}, Symbol.toStringTag, { value: "Module" }));
const config$8 = {
  // Display name
  name: "Medal Count",
  // Description on the home page. The name and the description are translated: see src/lib/home-texts.js
  description: "Number of gold, silver and bronze medals needed for each session.",
  // Category for grouping in the UI
  category: "documents",
  // on the home page, sort order within the category
  order: 105,
  // FOP requirement: false = not used, true = required, 'optional' = show All button
  fopRequired: false,
  // Whether this scoreboard requires athlete pictures
  requiresPictures: false,
  // User-configurable options
  options: [
    {
      key: "language",
      label: "Language",
      type: "select",
      options: "dynamic:locales",
      default: "en",
      group: "general",
      groupLabel: "General",
      description: "Language of the texts"
    }
  ],
  // This document aggregates the whole competition
  multiPlatform: true
};
const __vite_glob_0_5 = /* @__PURE__ */ Object.freeze(/* @__PURE__ */ Object.defineProperty({
  __proto__: null,
  default: config$8
}, Symbol.toStringTag, { value: "Module" }));
const config$7 = {
  // Display name
  name: "Referee Assignments",
  // Description on the home page. The name and the description are translated: see src/lib/home-texts.js
  description: "The referees and other officials of each session, in one table.",
  // Category for grouping in the UI
  category: "documents",
  // on the home page, sort order within the category
  order: 100,
  // FOP requirement: false = not used, true = required, 'optional' = show All button
  fopRequired: false,
  // Whether this scoreboard requires athlete pictures
  requiresPictures: false,
  // User-configurable options
  options: [
    {
      key: "language",
      label: "Language",
      type: "select",
      options: "dynamic:locales",
      default: "en",
      description: "Language of the texts"
    }
  ],
  // This scoreboard works with any FOP (doesn't need current athlete data)
  multiPlatform: true
};
const __vite_glob_0_6 = /* @__PURE__ */ Object.freeze(/* @__PURE__ */ Object.defineProperty({
  __proto__: null,
  default: config$7
}, Symbol.toStringTag, { value: "Module" }));
const config$6 = {
  name: "Replays",
  description: "The latest replay from the replays server, in a full-screen player.",
  category: "jury",
  order: 260,
  customSSE: true,
  fopRequired: false,
  standalone: true,
  options: [
    {
      key: "replaysBaseUrl",
      label: "Replays Server URL",
      type: "text",
      default: "http://localhost:8091",
      description: "Address of the replays server, such as http://192.168.1.50:8091"
    },
    {
      key: "replayToken",
      label: "Replays token",
      type: "password",
      default: "",
      description: "Viewer token generated in Video, if access tokens are enabled."
    },
    {
      key: "enableSlowMotion",
      label: "Enable Slow Motion",
      type: "boolean",
      default: false,
      description: "Show the button that plays the replay at half speed"
    }
  ]
};
const __vite_glob_0_7 = /* @__PURE__ */ Object.freeze(/* @__PURE__ */ Object.defineProperty({
  __proto__: null,
  default: config$6
}, Symbol.toStringTag, { value: "Module" }));
const config$5 = {
  // Display name
  name: "Lifting Order",
  // OWLCMS already has the translations of the name
  nameKey: "DisplayParameters.LiftingOrder",
  // Description on the home page. The name and the description are translated: see src/lib/home-texts.js
  description: "The athletes of the session, in lifting order.",
  // Category for grouping in the UI
  category: "standard",
  // on the home page, sort order within the category
  order: 200,
  // Whether this scoreboard requires athlete pictures
  requiresPictures: false,
  // User-configurable options
  options: [
    {
      key: "language",
      label: "Language",
      type: "select",
      options: "dynamic:locales",
      default: "en",
      description: "Language of the texts"
    },
    {
      key: "showLeaders",
      label: "Show Leaders Section",
      type: "boolean",
      default: true,
      description: "Show the leaders under the athletes of the session"
    },
    {
      key: "showRecords",
      label: "Show Records",
      type: "boolean",
      default: true,
      description: "Show the records of the competition"
    },
    {
      key: "showKgLeader",
      label: "Show kg to Lead",
      type: "boolean",
      default: true,
      description: "Show the kilograms needed to take the lead of the category"
    },
    {
      key: "showKgDelta",
      label: "Show kg Up",
      type: "boolean",
      default: true,
      description: "Show the kilograms needed to move up one rank among the medals"
    },
    {
      key: "showDecisionSection",
      label: "Show Decision Section",
      type: "boolean",
      default: true,
      description: "Show the referee decisions and the jury decision at the bottom"
    }
  ]
};
const __vite_glob_0_8 = /* @__PURE__ */ Object.freeze(/* @__PURE__ */ Object.defineProperty({
  __proto__: null,
  default: config$5
}, Symbol.toStringTag, { value: "Module" }));
const config$4 = {
  name: "Rankings",
  // OWLCMS already has the translations of the name
  nameKey: "Scoreboard.RankingOrder",
  description: "The athletes of the session, in ranking order.",
  // Category for grouping in the UI
  category: "standard",
  // on the home page, sort order within the category
  order: 300,
  // Whether this scoreboard requires athlete pictures
  requiresPictures: false,
  options: [
    {
      key: "language",
      label: "Language",
      type: "select",
      options: "dynamic:locales",
      default: "en",
      description: "Language of the texts"
    },
    {
      key: "showLeaders",
      label: "Show Leaders Section",
      type: "boolean",
      default: true,
      description: "Show the leaders under the athletes of the session"
    },
    {
      key: "showKgLeader",
      label: "Show kg to Lead",
      type: "boolean",
      default: true,
      description: "Show the kilograms needed to take the lead of the category"
    },
    {
      key: "showKgDelta",
      label: "Show kg Up",
      type: "boolean",
      default: true,
      description: "Show the kilograms needed to move up one rank among the medals"
    },
    {
      key: "showDecisionSection",
      label: "Show Decision Section",
      type: "boolean",
      default: true,
      description: "Show the referee decisions and the jury decision at the bottom"
    }
  ]
};
const __vite_glob_0_9 = /* @__PURE__ */ Object.freeze(/* @__PURE__ */ Object.defineProperty({
  __proto__: null,
  default: config$4
}, Symbol.toStringTag, { value: "Module" }));
const config$3 = {
  // Display name
  name: "Standard Scoreboard",
  // Description on the home page. The name and the description are translated: see src/lib/home-texts.js
  description: "All the athletes of the session, in start number order.",
  // Category for grouping in the UI
  category: "standard",
  // on the home page, sort order within the category
  order: 100,
  // Whether this scoreboard requires athlete pictures
  requiresPictures: false,
  // User-configurable options
  options: [
    {
      key: "language",
      label: "Language",
      type: "select",
      options: "dynamic:locales",
      default: "en",
      description: "Language of the texts"
    },
    {
      key: "showLeaders",
      label: "Show Leaders Section",
      type: "boolean",
      default: true,
      description: "Show the leaders under the athletes of the session"
    },
    {
      key: "showRecords",
      label: "Show Records",
      type: "boolean",
      default: true,
      description: "Show the records of the competition"
    },
    {
      key: "showKgLeader",
      label: "Show kg to Lead",
      type: "boolean",
      default: true,
      description: "Show the kilograms needed to take the lead of the category"
    },
    {
      key: "showKgDelta",
      label: "Show kg Up",
      type: "boolean",
      default: true,
      description: "Show the kilograms needed to move up one rank among the medals"
    },
    {
      key: "showDecisionSection",
      label: "Show Decision Section",
      type: "boolean",
      default: true,
      description: "Show the referee decisions and the jury decision at the bottom"
    }
  ]
};
const __vite_glob_0_10 = /* @__PURE__ */ Object.freeze(/* @__PURE__ */ Object.defineProperty({
  __proto__: null,
  default: config$3
}, Symbol.toStringTag, { value: "Module" }));
const config$2 = {
  name: "Team Rankings",
  description: "Team rankings of the championships, shown page by page.",
  category: "team",
  order: 110,
  fopRequired: false,
  requiresPictures: false,
  // Only plugin that computes GAMX locally (team aggregation), so it pulls the GAMX param tables.
  requires: ["gamx_zip"],
  options: [
    {
      key: "language",
      label: "Language",
      type: "select",
      options: "dynamic:locales",
      default: "en",
      group: "display",
      description: "Language of the texts"
    },
    {
      key: "championships",
      label: "Championship Filter",
      type: "text",
      default: "",
      group: "display",
      description: "Names of the championships to show, separated by commas. Empty: all the active championships."
    },
    {
      key: "onlyTotalPoints",
      label: "Only Use Total Points",
      type: "boolean",
      default: false,
      group: "display",
      description: "When teams are ranked by points, count the points of the total only, without those of the snatch and of the clean & jerk"
    },
    {
      key: "teamLimit",
      label: "Teams Shown",
      type: "number",
      default: 0,
      min: 0,
      max: 100,
      group: "display",
      description: "Number of teams to show, from the first. 0: all the teams."
    },
    {
      key: "pageSize",
      label: "Rows Per Page",
      type: "number",
      default: 10,
      min: 5,
      max: 25,
      group: "display",
      description: "Maximum number of teams on each page"
    },
    {
      key: "pagePauseMs",
      label: "Time per Page (ms)",
      type: "number",
      default: 5e3,
      min: 1e3,
      max: 15e3,
      group: "display",
      description: "Time before the next page, once all the rows are shown"
    },
    {
      key: "sweepDurationMs",
      label: "Row Animation (ms)",
      type: "number",
      default: 1200,
      min: 200,
      max: 5e3,
      group: "display",
      description: "Time taken by the rows to appear, from top to bottom"
    },
    {
      key: "smhfOverrideSinclairYear",
      label: "Sinclair Year for SMHF",
      type: "select",
      options: ["2020", "2024", "2028"],
      default: "2020",
      group: "smhf",
      groupLabel: "SMHF",
      description: "Year of the Sinclair coefficients used to calculate the SMHF scores. OWLCMS uses 2020."
    },
    {
      key: "smhfAgeFactorYear",
      label: "Age Factor Year for SMHF",
      type: "select",
      options: ["2020", "2025"],
      default: "2020",
      group: "smhf",
      groupLabel: "SMHF",
      description: "Year of the masters age factors used to calculate the SMHF scores. 2020 is the standard table."
    }
  ]
};
const __vite_glob_0_11 = /* @__PURE__ */ Object.freeze(/* @__PURE__ */ Object.defineProperty({
  __proto__: null,
  default: config$2
}, Symbol.toStringTag, { value: "Module" }));
const config$1 = {
  // Display name
  name: "Team Scoreboard",
  // Description on the home page. The name and the description are translated: see src/lib/home-texts.js
  description: "Athletes grouped by team, with the current and predicted scores.",
  // Category for grouping in the UI
  category: "team",
  // on the home page, sort order within the category
  order: 100,
  // Required resources that must be loaded before this plugin can render
  // When accessed, missing resources will be requested from OWLCMS via 428
  // Computes GAMX team scoring locally, so it pulls the GAMX param tables.
  requires: ["flags_zip", "gamx_zip"],
  // Whether this scoreboard requires athlete pictures
  requiresPictures: false,
  // Runtime dependencies that are not bundled (externalized)
  additionalDependencies: ["exceljs"],
  // Additional pages this plugin provides (for export, configuration, etc.)
  pages: [
    {
      key: "team-export",
      name: "Export Results",
      icon: "📊",
      component: "page-export.svelte"
    }
  ],
  // User-configurable options
  options: [
    {
      key: "scoringSystem",
      label: "Scoring System",
      type: "select",
      options: ["Sinclair", "SMHF", "Q-Points", "Q-Masters", "GAMX", "GAMX-M", "GAMX-A", "GAMX-U", "TeamPoints"],
      choiceLabels: { TeamPoints: "Team Points" },
      default: "Sinclair",
      group: "display",
      description: "Team Points gives points for the ranks, for the total or for each lift according to the medals of the competition. There are no predicted scores then."
    },
    {
      key: "gender",
      label: "Gender",
      type: "select",
      options: ["M", "F", "MF", "Current"],
      choiceLabels: { M: "Men", F: "Women", MF: "Mixed", Current: "Current" },
      default: "Current",
      group: "display",
      description: "Current: the scoreboard follows the gender of the current athlete. Otherwise the scoreboard always shows the same teams."
    },
    {
      key: "currentAttemptInfo",
      label: "Show Current Attempt Info",
      type: "boolean",
      default: true,
      group: "display",
      description: "Show the current athlete at the top"
    },
    {
      key: "language",
      label: "Language",
      type: "select",
      options: "dynamic:locales",
      default: "en",
      group: "display",
      description: "Language of the texts"
    },
    {
      key: "fixedTeamOrder",
      label: "Keep Teams in Fixed Order",
      type: "boolean",
      default: true,
      group: "display",
      description: "Keep teams in alphabetical order instead of re-sorting them by score"
    },
    {
      key: "showPredicted",
      label: "Show Predicted Totals",
      type: "boolean",
      default: false,
      group: "display",
      description: "Show the columns for the predicted total and score"
    },
    {
      key: "cjDecl",
      label: "Include Clean & Jerk Declaration",
      type: "boolean",
      default: true,
      group: "display",
      description: "Use the first clean & jerk attempt in the predicted total"
    },
    {
      key: "enforceBombout",
      label: "No Total After Three Failed Attempts",
      type: "boolean",
      default: false,
      group: "scoring",
      description: "IWF rule: an athlete who fails the three attempts of the snatch or of the clean & jerk has no total, and no score"
    },
    {
      key: "allAthletes",
      label: "Include All Athletes",
      type: "boolean",
      default: true,
      group: "scoring",
      description: "Count all the athletes in the score of the team, instead of the best ones"
    },
    {
      key: "exportOnlyScoringAthletes",
      label: "Export Only the Athletes Included in the Team Score",
      type: "boolean",
      default: true,
      group: "export",
      groupLabel: "Export",
      description: "The Excel files have only the athletes who count in the score of their team"
    },
    {
      key: "topM",
      label: "Best Scores, Men's Team",
      type: "number",
      default: 4,
      min: 1,
      max: 10,
      group: "scoring",
      disabledBy: "allAthletes",
      description: "Number of athletes who count in the score of a men's team"
    },
    {
      key: "topF",
      label: "Best Scores, Women's Team",
      type: "number",
      default: 4,
      min: 1,
      max: 10,
      group: "scoring",
      disabledBy: "allAthletes",
      description: "Number of athletes who count in the score of a women's team"
    },
    {
      key: "topMFm",
      label: "Best Men's Scores, Mixed Team",
      type: "number",
      default: 2,
      min: 1,
      max: 10,
      group: "scoring",
      disabledBy: "allAthletes",
      description: "Number of men who count in the score of a mixed team"
    },
    {
      key: "topMFf",
      label: "Best Women's Scores, Mixed Team",
      type: "number",
      default: 2,
      min: 1,
      max: 10,
      group: "scoring",
      disabledBy: "allAthletes",
      description: "Number of women who count in the score of a mixed team"
    },
    {
      key: "smhfOverrideSinclairYear",
      label: "Sinclair Year for SMHF",
      type: "select",
      options: ["2020", "2024", "2028"],
      default: "2020",
      group: "smhf",
      groupLabel: "SMHF",
      description: "Year of the Sinclair coefficients used to calculate the SMHF scores. OWLCMS uses 2020."
    },
    {
      key: "smhfAgeFactorYear",
      label: "Age Factor Year for SMHF",
      type: "select",
      options: ["2020", "2025"],
      default: "2020",
      group: "smhf",
      groupLabel: "SMHF",
      description: "Year of the masters age factors used to calculate the SMHF scores. 2020 is the standard table."
    }
  ]
};
const __vite_glob_0_12 = /* @__PURE__ */ Object.freeze(/* @__PURE__ */ Object.defineProperty({
  __proto__: null,
  default: config$1
}, Symbol.toStringTag, { value: "Module" }));
const config = {
  name: "Lower Third",
  description: "Video overlay with the current attempt, the athlete's results, the decisions and the jury reviews.",
  // Category for grouping in the UI
  category: "attempt-information",
  // on the home page, sort order within the category
  order: 100,
  // Whether this scoreboard requires athlete pictures
  requiresPictures: false,
  // the jury review is computed on the server, also for jury votes
  refreshOnDecision: true,
  options: [
    {
      key: "language",
      label: "Language",
      type: "select",
      options: "dynamic:locales",
      default: "en",
      description: "Language of the texts"
    },
    {
      key: "position",
      label: "Position",
      type: "select",
      options: ["bottom-right", "bottom-left", "top-right", "top-left"],
      choiceLabels: { "bottom-right": "Bottom right", "bottom-left": "Bottom left", "top-right": "Top right", "top-left": "Top left" },
      default: "bottom-left",
      description: "Screen position for the overlay"
    },
    {
      key: "fontSize",
      label: "Font Size",
      type: "select",
      options: ["small", "medium", "large"],
      choiceLabels: { small: "Small", medium: "Medium", large: "Large" },
      default: "medium",
      description: "Text size of the athlete's name and of the weight"
    },
    {
      key: "holdSeconds",
      label: "Result Hold (seconds)",
      type: "select",
      options: ["5", "8", "10", "15"],
      default: "8",
      description: "How long the decision stays before the current athlete is shown again"
    },
    {
      key: "backgroundColor",
      label: "Background",
      type: "color",
      default: "#000000",
      group: "colors",
      groupLabel: "colors"
    },
    {
      key: "backgroundOpacity",
      label: "Background Opacity (%)",
      type: "number",
      // a slider beside this color box, without a header of its own
      attachTo: "backgroundColor",
      min: 0,
      max: 100,
      default: 85,
      group: "colors",
      groupLabel: "colors"
    },
    {
      key: "timerColor",
      label: "Athlete Timer",
      type: "color",
      default: "#fde047",
      group: "colors",
      groupLabel: "colors"
    },
    {
      key: "breakTimerColor",
      label: "Break Timer",
      type: "color",
      default: "#87ceeb",
      group: "colors",
      groupLabel: "colors"
    },
    {
      key: "weightColor",
      label: "Requested Weight",
      type: "color",
      default: "#2597f1",
      group: "colors",
      groupLabel: "colors"
    }
  ]
};
const __vite_glob_0_13 = /* @__PURE__ */ Object.freeze(/* @__PURE__ */ Object.defineProperty({
  __proto__: null,
  default: config
}, Symbol.toStringTag, { value: "Module" }));
function getFlagUrl(teamName, returnNull = false) {
  const url = getFlagUrl$1({ teamName });
  if (url) {
    return url;
  }
  if (returnNull) {
    return null;
  }
  return "data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNk+M9QDwADhgGAWjR9awAAAABJRU5ErkJggg==";
}
function getPictureUrl(athleteId, returnNull = false) {
  const url = getPictureUrl$1({ athleteId });
  if (url) {
    return url;
  }
  if (returnNull) {
    return null;
  }
  return "data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNk+M9QDwADhgGAWjR9awAAAABJRU5ErkJggg==";
}
function buildSessionInfo(fopUpdate, locale = "en") {
  return buildSessionInfo$1(fopUpdate, competitionHub, locale);
}
function inferGroupName$1(fopUpdate, locale = "en") {
  return inferGroupName$2(fopUpdate, competitionHub, locale);
}
function inferBreakMessage$1(breakType, ceremonyType, locale = "en") {
  return inferBreakMessage$2(breakType, ceremonyType, competitionHub, locale);
}
function extractCurrentAttempt(fopUpdate, locale = "en") {
  return extractCurrentAttempt$1(fopUpdate, competitionHub, getFlagUrl, locale);
}
function clean$1(value) {
  return String(value ?? "").replace(/&ndash;/g, "–").replace(/&mdash;/g, "—").replace(/&nbsp;/g, " ").replace(/&amp;/g, "&");
}
function showJuryOnScoreboard(fopUpdate) {
  return extractDecisionDisplayDefaults(fopUpdate)?.juryDecisionsOnScoreboard === true;
}
function getJuryReview(fopName, fopUpdate, { lang = "en", showJury = showJuryOnScoreboard(fopUpdate) } = {}) {
  const review = buildJuryReview({
    fopUpdate,
    athletes: competitionHub.getSessionAthletes({ fopName }) || [],
    showJury
  });
  if (!review) return null;
  const labels = buildJuryReviewLabels(competitionHub.getTranslations({ locale: lang }) || {});
  const a = review.athlete;
  return {
    ...review,
    texts: formatJuryReview(review, labels),
    athlete: {
      fullName: clean$1(a.fullName),
      teamName: clean$1(a.teamName),
      flagUrl: getFlagUrl(a.teamName),
      startNumber: a.startNumber ?? "",
      category: clean$1(a.category),
      sattempts: a.sattempts || [],
      cattempts: a.cattempts || [],
      snatchRank: a.snatchRank ?? "",
      cleanJerkRank: a.cleanJerkRank ?? "",
      total: a.total ?? "",
      totalRank: a.medalRank ?? a.totalRank ?? ""
    }
  };
}
function getDatabaseState$3() {
  return competitionHub.getDatabaseState();
}
function getFopUpdate$3(fopName = "A") {
  return competitionHub.getFopUpdate({ fopName });
}
const ATTEMPT_CLASSES = { good: "good", bad: "fail", current: "current", next: "next", request: "request" };
function clean(value) {
  return String(value ?? "").replace(/&ndash;/g, "–").replace(/&mdash;/g, "—");
}
function attemptText(number, lang) {
  if (!number) return "";
  return competitionHub.translate("AttemptBoard_attempt_number", lang).replace(/\{0,choice,([^}]*)\}/g, (match, choices) => {
    const options = choices.split("|").map((choice) => {
      const at = choice.indexOf("#");
      return { limit: parseFloat(choice.slice(0, at)), text: choice.slice(at + 1) };
    });
    return (options.filter((option) => option.limit <= Number(number)).pop() || options[0]).text;
  }).replace(/\{0\}/g, number).replace(/\\u([0-9a-fA-F]{4})/g, (match, code) => String.fromCharCode(parseInt(code, 16)));
}
function attemptCells$1(attempts, review) {
  return [0, 1, 2].map((i) => {
    const attempt = attempts?.[i] || {};
    let className = ATTEMPT_CLASSES[attempt.liftStatus] || "empty";
    if (review && (attempt.liftStatus === "current" || attempt.liftStatus === "next")) className = "request";
    return { value: attempt.stringValue ?? "", className };
  });
}
function resultsRow(athlete, review = false) {
  if (!athlete) return null;
  return {
    category: clean(athlete.category),
    sattempts: attemptCells$1(athlete.sattempts, review),
    cattempts: attemptCells$1(athlete.cattempts, review),
    snatchRank: athlete.snatchRank ?? "",
    cleanJerkRank: athlete.cleanJerkRank ?? "",
    total: athlete.total ?? "",
    totalRank: athlete.medalRank ?? athlete.totalRank ?? ""
  };
}
const LEGACY_CELLS = { good: "white", bad: "red" };
function decisionLights(decision, showJury) {
  const ds = decision?.decisionState || null;
  let refs = ds ? ds.refs || [] : [decision?.ref1, decision?.ref2, decision?.ref3].map((v) => LEGACY_CELLS[v] || "empty");
  const single = ds ? ds.singleRef === true : decision?.isSingleReferee === true;
  if (single) refs = [refs[1] || "empty"];
  return { decisions: refs, juryDecisions: showJury && Array.isArray(ds?.jury) ? ds.jury : [] };
}
function emptyBoard(mode) {
  return {
    mode,
    startNumber: "",
    fullName: "",
    team: "",
    lift: "",
    weight: "",
    showDecisions: false,
    down: false,
    review: false,
    decisions: [],
    juryDecisions: [],
    juryLabel: "",
    verdict: "",
    verdictText: "",
    verdictRule: "",
    athlete: null,
    expiresAt: null,
    key: null
  };
}
function reviewBoard(review, lang) {
  const a = review.athlete;
  return {
    ...emptyBoard("CURRENT_ATHLETE"),
    startNumber: a.startNumber,
    fullName: a.fullName,
    team: a.teamName,
    lift: attemptText(review.liftIndex % 3 + 1, lang),
    weight: review.weight,
    showDecisions: true,
    review: true,
    decisions: review.referees,
    juryDecisions: review.jury,
    juryLabel: review.texts.status,
    verdict: review.texts.verdictClass,
    verdictText: review.texts.verdict,
    verdictRule: review.texts.rule,
    athlete: resultsRow(a, true),
    expiresAt: review.expiresAt,
    key: review.key
  };
}
function platformBoard(fopName, fopUpdate, decision, lang, showJury) {
  const mode = fopUpdate?.mode || "WAIT";
  const board = emptyBoard(mode);
  if (!fopUpdate || mode === "WAIT") return board;
  const athletes = competitionHub.getSessionAthletes({ fopName }) || [];
  const current = findSessionAthlete(athletes, fopUpdate.currentAthleteKey) || athletes.find((a) => String(a?.classname || "").includes("current")) || null;
  const groupName = inferGroupName$1(fopUpdate, lang);
  if (mode === "SESSION_DONE") {
    const session = fopUpdate.sessionName || fopUpdate.groupName || "";
    board.fullName = competitionHub.translate("Group_number_done", lang).replace("{0}", session);
    board.athlete = resultsRow(current);
    return board;
  }
  if (mode !== "CURRENT_ATHLETE") {
    board.fullName = [groupName, clean(inferBreakMessage$1(fopUpdate.breakType, fopUpdate.ceremonyType, lang))].filter(Boolean).join(" – ");
    if (mode === "LIFT_COUNTDOWN" || mode === "LIFT_COUNTDOWN_CEREMONY") {
      board.weight = fopUpdate.weight || "";
    }
    board.athlete = resultsRow(current);
    return board;
  }
  const attempt = extractCurrentAttempt(fopUpdate, lang) || {};
  board.startNumber = attempt.startNumber ?? current?.startNumber ?? "";
  board.fullName = clean(attempt.fullName);
  board.team = attempt.teamName || "";
  board.lift = attemptText(attempt.attemptNumber, lang);
  board.weight = attempt.weight || "";
  board.athlete = resultsRow(current);
  if (isLiftAttempted(fopUpdate)) {
    const lift = findDecisionLift(fopUpdate, athletes);
    if (lift) {
      board.startNumber = lift.athlete.startNumber ?? "";
      board.fullName = clean(lift.athlete.fullName);
      board.team = clean(lift.athlete.teamName);
      board.lift = attemptText(lift.liftIndex % 3 + 1, lang);
      board.weight = lift.weight;
      board.athlete = resultsRow(lift.athlete, true);
    }
    const down = decision?.decisionState ? decision.decisionState.down === true : decision?.down === true;
    board.showDecisions = true;
    board.down = down;
    board.review = !down;
    Object.assign(board, down ? {} : decisionLights(decision, showJury));
  }
  return board;
}
function getScoreboardData$d(fopName = "A", options = {}) {
  const fopUpdate = getFopUpdate$3(fopName);
  const lang = options.lang || options.language || "en";
  const t = (key) => competitionHub.translate(key, lang);
  const { timer, breakTimer, decision } = extractTimerAndDecisionState(fopUpdate, fopName);
  const showJury = showJuryOnScoreboard(fopUpdate);
  const review = fopUpdate ? getJuryReview(fopName, fopUpdate, { lang, showJury }) : null;
  return {
    scoreboardName: "Attempt Bar",
    competition: { name: fopUpdate?.competitionName || "", fop: fopName },
    board: platformBoard(fopName, fopUpdate, decision, lang, showJury),
    reviewBoard: review ? reviewBoard(review, lang) : null,
    timer,
    breakTimer,
    labels: {
      snatch: t("Scoreboard.Snatch"),
      cleanJerk: t("Scoreboard.Clean_and_Jerk"),
      total: t("Scoreboard.Total"),
      rank: t("Scoreboard.Rank"),
      kg: t("Scoreboard.KgSymbol").replace(/\\u00a0/g, " "),
      waiting: t("Scoreboard.WaitingNextGroup")
    },
    status: fopUpdate ? "ready" : "waiting",
    lastUpdate: fopUpdate?.lastUpdate || Date.now(),
    learningMode: process.env.LEARNING_MODE === "true" ? "enabled" : "disabled"
  };
}
const __vite_glob_1_0 = /* @__PURE__ */ Object.freeze(/* @__PURE__ */ Object.defineProperty({
  __proto__: null,
  getDatabaseState: getDatabaseState$3,
  getFopUpdate: getFopUpdate$3,
  getScoreboardData: getScoreboardData$d
}, Symbol.toStringTag, { value: "Module" }));
const TRANSLATIONS_FILE = "translations.xlsx";
function translationFiles(pluginFolder, top = pluginsFolder()) {
  const files = [];
  let folder = pluginFolder;
  while (folder && relative(top, folder) && !relative(top, folder).startsWith("..")) {
    if (existsSync$1(join(folder, TRANSLATIONS_FILE))) files.push(join(folder, TRANSLATIONS_FILE));
    folder = dirname(folder);
  }
  return files;
}
async function readTranslationFile(file) {
  const { default: ExcelJS } = await import('./excel-Cs7ok7JO.js').then(function (n) { return n.e; });
  const workbook = new ExcelJS.Workbook();
  await workbook.xlsx.readFile(file);
  const sheet = workbook.worksheets[0];
  const languages = /* @__PURE__ */ new Map();
  sheet?.getRow(1).eachCell((cell, column) => {
    if (column > 1 && cell.text.trim()) languages.set(column, cell.text.trim());
  });
  const texts = Object.fromEntries([...languages.values()].map((language) => [language, {}]));
  sheet?.eachRow((row, number) => {
    const key = row.getCell(1).text.trim();
    if (number === 1 || !key) return;
    for (const [column, language] of languages) {
      const text = row.getCell(column).text.trim();
      if (text) texts[language][key] = text;
    }
  });
  return texts;
}
async function readPluginTranslations(pluginFolder) {
  if (!pluginFolder) return null;
  let result = null;
  for (const file of translationFiles(pluginFolder).reverse()) {
    try {
      const texts = await readTranslationFile(file);
      result ??= {};
      for (const [language, own] of Object.entries(texts)) result[language] = { ...result[language], ...own };
    } catch (error) {
      console.error(`[PluginTranslations] ${file} cannot be read: ${error.message}`);
    }
  }
  return result;
}
function textsFor(translations, language) {
  if (!translations) return {};
  const [base, ...variant] = String(language || "en").split(/[-_]/);
  return { ...translations[base], ...variant.length ? translations[[base, ...variant].join("_")] : {} };
}
const en = "Waiting for competition data...";
const es = "Esperando datos de competición...";
const es_ES = "Esperando datos de competición...";
const es_SV = "Esperando datos de competición...";
const es_EC = "Esperando datos de competición...";
const fr = "En attente des données...";
const pt = "Aguardando dados...";
const ru = "Ожидание данных...";
const de = "Warte auf Daten...";
const sv = "Väntar på data...";
const da = "Venter på data...";
const fi = "Odotetaan tietoja...";
const no = "Venter på konkurransedata...";
const fo = "Bíðar eftir kappingardátum...";
const hu = "Várakozás...";
const ro = "Se așteaptă datele...";
const pl = "Oczekiwanie na dane...";
const hy = "Waiting for data...";
const he = "ממתין לנתונים...";
const ar = "في انتظار البيانات...";
const el = "Αναμονή δεδομένων...";
const ja = "データ待ち...";
const zh_HANT = "等待數據...";
const et = "Ootan andmeid...";
const waitingTexts = {
  en,
  es,
  es_ES,
  es_SV,
  es_EC,
  fr,
  pt,
  ru,
  de,
  sv,
  da,
  fi,
  no,
  fo,
  hu,
  ro,
  pl,
  hy,
  he,
  ar,
  el,
  ja,
  zh_HANT,
  et
};
const LANGUAGE_COOKIE = "tracker-language";
const TRANSLATIONS_WAIT_MS = 1e4;
const SAME_LANGUAGE = { nb: "no", nn: "no" };
function matchLanguage(requested, available) {
  const [language, ...variant] = String(requested || "").trim().split(/[-_]/);
  if (!language) return null;
  const base = SAME_LANGUAGE[language.toLowerCase()] || language.toLowerCase();
  const wanted = [base, ...variant].join("_").toLowerCase();
  return available.find((locale) => locale.toLowerCase() === wanted) || available.find((locale) => locale === base) || available.find((locale) => locale.startsWith(`${base}_`)) || null;
}
function browserLanguages(acceptLanguage) {
  return String(acceptLanguage || "").split(",").map((entry) => {
    const [language, ...parameters] = entry.trim().split(";");
    const quality = parameters.map((parameter) => parameter.trim()).find((parameter) => parameter.startsWith("q="));
    return { language, quality: quality ? Number(quality.slice(2)) || 0 : 1 };
  }).filter(({ language, quality }) => language && language !== "*" && quality > 0).sort((a, b) => b.quality - a.quality).map(({ language }) => language);
}
function homePageLanguage({ requested, saved, acceptLanguage, installed = process.env.OWLCMS_LOCALE }, available = pageLanguages()) {
  for (const language of [requested, saved, installed, ...browserLanguages(acceptLanguage)]) {
    const match = matchLanguage(language, available);
    if (match) return match;
  }
  return "en";
}
function pageLanguages() {
  const received = competitionHub.getAvailableLocales().filter((locale) => locale !== "ia");
  return received.length > 0 ? received : Object.keys(waitingTexts);
}
function translated(key, chosen, english, own = null) {
  const locale = interfaceLanguage(chosen);
  const text = textsFor(own, locale)[key];
  if (text) return text;
  const received = competitionHub.getAvailableLocales().includes(locale) ? competitionHub.getTranslations({ locale }) : {};
  return received[key] || english;
}
function waitingMessage(chosen) {
  const language = interfaceLanguage(chosen);
  return competitionHub.getTranslations({ locale: language })?.[WAITING_KEY] || waitingTexts[matchLanguage(language, Object.keys(waitingTexts))] || OWLCMS_TEXTS[WAITING_KEY];
}
function homeTexts(locale) {
  const texts = Object.fromEntries(Object.entries({ ...OWLCMS_TEXTS, ...HOME_TEXTS }).map(([key, english]) => [key, translated(key, locale, english)]));
  texts[WAITING_KEY] = waitingMessage(locale);
  return texts;
}
function cardTexts(type, config2, standard, locale, own = null) {
  const keys = cardKeys(type, config2);
  const text = (field) => standard && standard[field] !== config2[field] ? config2[field] : translated(keys[field], locale, config2[field], own);
  return { name: text("name"), description: text("description") };
}
function translatedSections(sections, locale) {
  return sections.map((section) => {
    const text = CATEGORY_TEXTS[section.category];
    return text && text.english === section.title ? { ...section, title: translated(text.key, locale, text.english) } : section;
  });
}
function homePageState(now = Date.now()) {
  if (competitionHub.isReady()) return { ready: true };
  const database = competitionHub.getDatabaseState();
  const received = competitionHub.lastDatabaseLoad;
  if (!received || !(database?.competition || Array.isArray(database?.athletes))) return { ready: false };
  const retryIn = received + TRANSLATIONS_WAIT_MS - now;
  return retryIn > 0 ? { ready: false, retryIn } : { ready: true };
}
const DEFAULT_CARD_SECONDS = 5;
const JURY_LABEL_KEYS = [
  "JuryNotification.Reversal",
  "JuryNotification.Confirmed",
  "JuryNotification.PanelReversal",
  "JuryNotification.PanelConfirmed",
  "JuryDialog.GoodLiftLabel",
  "JuryDialog.BadLiftLabel",
  "Scoreboard.NewRecord",
  "AttemptBoard_lift_attempt_number",
  "AttemptBoard_lift.SNATCH",
  "AttemptBoard_lift.CLEANJERK",
  "Snatch_number",
  "C_and_J_number",
  "Jury.StandsAsCalled",
  ...Array.from({ length: 17 }, (_, i) => `Jury.incorrect.${i + 1}`)
];
function resolveShowJuryVotes(value, displayDefaults) {
  if (value === true || value === "true") return true;
  if (value === false || value === "false") return false;
  return displayDefaults?.juryDecisionsOnAttemptBoard === true;
}
function resolveCardSeconds(value) {
  if (value === void 0 || value === null || value === "") return DEFAULT_CARD_SECONDS;
  const seconds = Number(value);
  return Number.isFinite(seconds) && seconds >= 0 ? seconds : DEFAULT_CARD_SECONDS;
}
function reviewLabelKey(decisionState) {
  const review = decisionState?.review;
  if (!review || review === "none") return null;
  if (decisionState.reviewVoteCalled === true) {
    return decisionState.panelProcedure === true ? "PublicMsg.AdjudicationPanelVote" : "PublicMsg.JuryVote";
  }
  if (review === "challenge") return "PublicMsg.CHALLENGE";
  if (decisionState.summonBreak === true) return "PublicMsg.JuryRefereeDiscussion";
  if (decisionState.panelReview || decisionState.panelProcedure === true) return "PublicMsg.AdjudicationPanelReview";
  if (decisionState.juryReview === true) return "PublicMsg.JuryReview";
  return "PublicMsg.JuryDeliberation";
}
function isJuryBreak(breakType) {
  return breakType === "JURY" || breakType === "CHALLENGE";
}
function buildJuryLabels(translations) {
  const labels = {};
  for (const key of JURY_LABEL_KEYS) {
    if (translations?.[key]) labels[key] = translations[key];
  }
  return labels;
}
function adjudicationKey(adjudication, receivedAt) {
  if (!adjudication) return null;
  return receivedAt ? String(receivedAt) : JSON.stringify(adjudication);
}
function getDatabaseState$2() {
  return competitionHub.getDatabaseState();
}
function getFopUpdate$2(fopName = "A") {
  return competitionHub.getFopUpdate({ fopName });
}
function calculatePlates(targetWeight, barWeight, platform) {
  if (!targetWeight || targetWeight <= 0) return [];
  if (!platform) return [];
  const plates = [];
  let remainingWeight = targetWeight - barWeight;
  const collarAvailable = platform.nbC_2_5 || 0;
  const allowCollar = platform.useCollars !== void 0 ? Boolean(platform.useCollars) : true;
  const useCollar = allowCollar && collarAvailable > 0 && remainingWeight >= 5;
  if (useCollar) {
    remainingWeight -= 5;
  }
  plates.push({ type: "bar", class: "bar", weight: 0 });
  plates.push({ type: "barInner", class: "barInner", weight: 0 });
  const largePlates = [
    { class: "L_25", pairWeight: 50, available: platform.nbL_25 || 0 },
    { class: "L_20", pairWeight: 40, available: platform.nbL_20 || 0 },
    { class: "L_15", pairWeight: 30, available: platform.nbL_15 || 0 },
    { class: "L_10", pairWeight: 20, available: platform.nbL_10 || 0 },
    { class: "L_5", pairWeight: 10, available: platform.nbL_5 || 0 },
    { class: "L_2_5", pairWeight: 5, available: platform.nbL_2_5 || 0 }
  ];
  let usedLargePlate = false;
  for (const plate of largePlates) {
    let count = plate.available;
    while (count > 0 && remainingWeight >= plate.pairWeight) {
      if (plate.class === "L_5" && !usedLargePlate && remainingWeight < 10) break;
      if (plate.class === "L_2_5" && !usedLargePlate && remainingWeight < 5) break;
      plates.push({ type: "large", class: plate.class, weight: plate.pairWeight / 2 });
      remainingWeight -= plate.pairWeight;
      count--;
      usedLargePlate = true;
    }
  }
  const smallPlates = [
    { class: "S_5", pairWeight: 10, available: platform.nbS_5 || 0 },
    { class: "S_2_5", pairWeight: 5, available: platform.nbS_2_5 || 0 }
  ];
  for (const plate of smallPlates) {
    let count = plate.available;
    while (count > 0 && remainingWeight >= plate.pairWeight) {
      plates.push({ type: "small", class: plate.class, weight: plate.pairWeight / 2 });
      remainingWeight -= plate.pairWeight;
      count--;
    }
  }
  if (useCollar) {
    plates.push({ type: "collar", class: "C_2_5", weight: 2.5 });
    remainingWeight += 5;
    remainingWeight -= 5;
  }
  const remainingSmallPlates = [
    { class: "S_2", pairWeight: 4, available: platform.nbS_2 || 0 },
    { class: "S_1_5", pairWeight: 3, available: platform.nbS_1_5 || 0 },
    { class: "S_1", pairWeight: 2, available: platform.nbS_1 || 0 },
    { class: "S_0_5", pairWeight: 1, available: platform.nbS_0_5 || 0 }
  ];
  for (const plate of remainingSmallPlates) {
    let count = plate.available;
    while (count > 0 && remainingWeight >= plate.pairWeight) {
      plates.push({ type: "small", class: plate.class, weight: plate.pairWeight / 2 });
      remainingWeight -= plate.pairWeight;
      count--;
    }
  }
  plates.push({ type: "barOuter", class: "barOuter", weight: 0 });
  return plates;
}
function isTrue$1(value) {
  return value === true || value === "true";
}
function isBreakMode(mode) {
  return mode === "INTERRUPTION" || mode === "INTRO_COUNTDOWN" || mode === "LIFT_COUNTDOWN" || mode === "LIFT_COUNTDOWN_CEREMONY" || mode === "SESSION_DONE" || mode === "CEREMONY";
}
function isCountdownMode(mode) {
  return mode === "INTRO_COUNTDOWN" || mode === "LIFT_COUNTDOWN" || mode === "LIFT_COUNTDOWN_CEREMONY";
}
function formatAttempt(liftTypeKey, attemptNumber, translations) {
  if (!liftTypeKey || !attemptNumber) {
    return "";
  }
  let template;
  if (liftTypeKey === "Snatch" || liftTypeKey === "SNATCH") {
    template = translations?.Snatch_number || translations?.["Snatch_number"] || "Snatch #{0}";
  } else {
    template = translations?.C_and_J_number || translations?.["C_and_J_number"] || "C&J #{0}";
  }
  return template.replace("{0}", attemptNumber);
}
function inferGroupName(fopUpdate, translations) {
  const sessionName = fopUpdate?.sessionName || fopUpdate?.groupName || "";
  if (!sessionName) {
    return "";
  }
  const template = translations?.Group_number || translations?.["Group_number"] || "!Group_number {0}";
  return template.replace("{0}", sessionName);
}
function inferBreakMessage(breakType, ceremonyType, translations, mode) {
  if (!breakType && !ceremonyType) {
    return translations?.["PublicMsg.CompetitionPaused"] || "!PublicMsg.CompetitionPaused";
  }
  if (ceremonyType && (mode === "CEREMONY" || mode === "LIFT_COUNTDOWN_CEREMONY" || breakType === "CEREMONY")) {
    switch (ceremonyType) {
      case "INTRODUCTION":
        return translations?.["BreakMgmt.IntroductionOfAthletes"] || "!BreakMgmt.IntroductionOfAthletes";
      case "MEDALS":
        return translations?.["PublicMsg.Medals"] || "!PublicMsg.Medals";
      case "OFFICIALS_INTRODUCTION":
        return translations?.["BreakMgmt.IntroductionOfOfficials"] || "!BreakMgmt.IntroductionOfOfficials";
    }
  }
  if (breakType) {
    switch (breakType) {
      case "FIRST_CJ":
        return translations?.["BreakType.FIRST_CJ"] || "!BreakType.FIRST_CJ";
      case "FIRST_SNATCH":
        return translations?.["BreakType.FIRST_SNATCH"] || "!BreakType.FIRST_SNATCH";
      case "BEFORE_INTRODUCTION":
        return translations?.["BreakType.BEFORE_INTRODUCTION"] || "!BreakType.BEFORE_INTRODUCTION";
      case "TECHNICAL":
        return translations?.["PublicMsg.CompetitionPaused"] || "!PublicMsg.CompetitionPaused";
      case "JURY":
        return translations?.["PublicMsg.JuryDeliberation"] || "!PublicMsg.JuryDeliberation";
      case "CHALLENGE":
        return translations?.["PublicMsg.CHALLENGE"] || "!PublicMsg.CHALLENGE";
      case "GROUP_DONE":
        return translations?.["PublicMsg.GroupDone"] || "!PublicMsg.GroupDone";
      case "MARSHAL":
        return translations?.["PublicMsg.CompetitionPaused"] || "!PublicMsg.CompetitionPaused";
      case "CEREMONY":
        break;
      default:
        return `!BreakType.${breakType}`;
    }
  }
  return translations?.["PublicMsg.CompetitionPaused"] || "!PublicMsg.CompetitionPaused";
}
function isEnabledOption(value) {
  return value !== false && value !== "false";
}
function buildReview(fopName, fopUpdate, label2, lang) {
  const review = getJuryReview(fopName, fopUpdate, { lang });
  if (review?.kind !== "review") return null;
  const [lastName, ...rest] = review.athlete.fullName.split(",");
  return {
    lastName: lastName.trim(),
    firstName: rest.join(",").trim(),
    label: label2,
    attempt: review.texts.attempt,
    weight: review.weight
  };
}
function getScoreboardData$c(fopName = "A", options = {}) {
  const fopUpdate = getFopUpdate$2(fopName);
  const databaseState = getDatabaseState$2();
  const showPlates = isEnabledOption(options.showPlates);
  const threeDPlates = options.threeDPlates !== void 0 ? isEnabledOption(options.threeDPlates) : options["3DattemptBoard"] !== void 0 ? isEnabledOption(options["3DattemptBoard"]) : isEnabledOption(options.threeD ?? true);
  const platesGallery = options.platesGallery === true || options.platesGallery === "true" || options.gallery === true || options.gallery === "true";
  const showTimer = isEnabledOption(options.showTimer);
  const showDecisions = isEnabledOption(options.showDecisions);
  const lang = options.lang || options.language || "en";
  const showJuryVotes = resolveShowJuryVotes(options.showJuryVotes, extractDecisionDisplayDefaults(fopUpdate));
  const juryCardSeconds = resolveCardSeconds(options.juryCardSeconds);
  const learningMode = process.env.LEARNING_MODE === "true" ? "enabled" : "disabled";
  const { timer, breakTimer, decision: baseDecision, displayMode } = extractTimerAndDecisionState(fopUpdate, fopName);
  const adjudicationReceivedAt = baseDecision?.adjudicationDecisionReceivedAt || null;
  const decision = baseDecision?.adjudicationDecision ? { ...baseDecision, athleteFull: fopUpdate?.athleteFull || null } : baseDecision;
  const mode = fopUpdate?.mode || "WAIT";
  const breakType = fopUpdate?.breakType || null;
  const ceremonyType = fopUpdate?.ceremonyType || null;
  logger.warn(`[Attempt Board] mode="${mode}", breakType="${breakType}", ceremonyType="${ceremonyType}"`);
  logger.warn(`[Attempt Board] fopUpdate keys: ${fopUpdate ? Object.keys(fopUpdate).filter((k) => k.toLowerCase().includes("break") || k.toLowerCase().includes("ceremony")).join(", ") : "null"}`);
  const translations = competitionHub.getTranslations({ locale: lang }) || {};
  const translationKeys = Object.keys(translations);
  const hasBreakTypeKeys = translationKeys.filter((k) => k.startsWith("BreakType.")).length;
  logger.debug(`[Attempt Board] Translations: ${translationKeys.length} keys, ${hasBreakTypeKeys} BreakType keys, breakType="${breakType}"`);
  if (breakType) {
    const key = `BreakType.${breakType}`;
    logger.debug(`[Attempt Board] Looking for key "${key}": ${translations[key] || "NOT FOUND"}`);
  }
  if (!fopUpdate && !databaseState) {
    return {
      scoreboardName: "Attempt Board",
      competition: { name: "", fop: fopName },
      currentAttempt: null,
      plates: [],
      timer,
      breakTimer,
      decision,
      displayMode,
      mode,
      breakType,
      ceremonyType,
      sessionStatus: { isDone: false },
      options: { showPlates, threeDPlates, platesGallery, showTimer, showDecisions, showJuryVotes, juryCardSeconds, showFlag: false, showPicture: false },
      juryLabels: buildJuryLabels(translations),
      status: "waiting",
      message: waitingMessage(lang),
      learningMode
    };
  }
  const sessionStatus = competitionHub.getSessionStatus({ fopName });
  const competition = {
    name: fopUpdate?.competitionName || databaseState?.competition?.name || "Competition",
    fop: fopName,
    state: fopUpdate?.fopState || "INACTIVE",
    session: fopUpdate?.sessionName || "",
    sessionInfo: (fopUpdate?.sessionInfo || "").replace(/&ndash;/g, "–").replace(/&mdash;/g, "—"),
    liftsDone: fopUpdate?.liftsDone || ""
  };
  const platform = fopUpdate?.platformEquipment && typeof fopUpdate.platformEquipment === "object" ? { name: fopName, ...fopUpdate.platformEquipment } : null;
  let currentAttempt = null;
  let plates = [];
  const barWeight = parseInt(fopUpdate?.barWeight, 10) || 0;
  const useCollars = isTrue$1(fopUpdate?.useCollars);
  const lightBar = isTrue$1(fopUpdate?.lightBarInUse);
  const sessionAthletes = competitionHub.getSessionAthletes({ fopName }) || [];
  const currentAthlete = sessionAthletes.find(
    (a) => a.classname && a.classname.includes("current")
  );
  if (currentAthlete) {
    const fullName = currentAthlete.fullName || "";
    let lastName = "";
    let firstName = "";
    if (fullName.includes(",")) {
      const parts = fullName.split(",");
      lastName = parts[0].trim();
      firstName = parts.slice(1).join(",").trim();
    } else {
      lastName = fullName;
    }
    const weight = parseInt(fopUpdate?.weight) || 0;
    const gender = currentAthlete.gender || fopUpdate?.gender || "M";
    const pictureUrl = getPictureUrl(currentAthlete.membership, true);
    const flagUrl = getFlagUrl(currentAthlete.teamName, true);
    const liftTypeKey = fopUpdate?.liftTypeKey || "";
    const attemptNumber = fopUpdate?.attemptNumber || "";
    const attempt = formatAttempt(liftTypeKey, attemptNumber, translations);
    currentAttempt = {
      fullName,
      lastName,
      firstName,
      teamName: currentAthlete.teamName || "",
      flagUrl,
      pictureUrl,
      startNumber: currentAthlete.startNumber || fopUpdate?.startNumber || "",
      categoryName: currentAthlete.category || fopUpdate?.categoryName || "",
      attempt,
      attemptNumber,
      weight,
      gender,
      barWeight,
      useCollars,
      lightBar
    };
    if (showPlates && weight > 0 && barWeight > 0 && platform) {
      plates = calculatePlates(weight, barWeight, { ...platform, useCollars });
    }
  }
  const inBreak = isBreakMode(mode);
  const inCountdown = isCountdownMode(mode);
  const reviewKey = reviewLabelKey(decision?.decisionState);
  const reviewLabel = reviewKey ? translations?.[reviewKey] || `!${reviewKey}` : null;
  let breakTitle = null;
  let breakMessage = null;
  if (inBreak) {
    breakTitle = inferGroupName(fopUpdate, translations);
    breakMessage = inferBreakMessage(breakType, ceremonyType, translations, mode);
    if (reviewLabel && isJuryBreak(breakType)) {
      breakMessage = reviewLabel;
    }
    logger.debug(`[Attempt Board] Break: breakType="${breakType}", breakTitle="${breakTitle}", breakMessage="${breakMessage}"`);
  }
  const review = inBreak && reviewLabel && isJuryBreak(breakType) ? buildReview(fopName, fopUpdate, reviewLabel, lang) : null;
  const hasData = !!(fopUpdate || databaseState);
  const status = hasData ? "ready" : "waiting";
  const message = hasData ? null : waitingMessage(lang);
  return {
    scoreboardName: "Attempt Board",
    competition,
    currentAttempt,
    plates,
    barWeight,
    platform: platform ? {
      name: platform.name,
      hasCollar: (platform.nbC_2_5 || 0) > 0
    } : null,
    // Full platform plate configuration for PlatesElement component
    platformPlates: platform ? { ...platform, useCollars } : null,
    timer,
    breakTimer,
    decision,
    displayMode,
    // Board mode from OWLCMS
    mode,
    breakType,
    ceremonyType,
    // Break state helpers
    isBreak: inBreak,
    isCountdown: inCountdown,
    // Break display content (computed by tracker, not from OWLCMS fullName)
    breakTitle,
    // Shows in lastName position during breaks
    breakMessage,
    // Shows in firstName position during breaks
    reviewLabel,
    review,
    // Jury card: texts, identity and age (server clock) of the latest adjudicationDecision
    juryLabels: buildJuryLabels(translations),
    adjudicationKey: adjudicationKey(decision?.adjudicationDecision, adjudicationReceivedAt),
    adjudicationAgeMs: adjudicationReceivedAt ? Math.max(0, Date.now() - adjudicationReceivedAt) : 0,
    sessionStatus,
    options: {
      showPlates,
      threeDPlates,
      platesGallery,
      showTimer,
      showDecisions,
      showJuryVotes,
      juryCardSeconds,
      showFlag: !!currentAttempt?.flagUrl,
      showPicture: !!currentAttempt?.pictureUrl
    },
    status,
    message,
    lastUpdate: fopUpdate?.lastUpdate || Date.now(),
    learningMode
  };
}
const __vite_glob_1_1 = /* @__PURE__ */ Object.freeze(/* @__PURE__ */ Object.defineProperty({
  __proto__: null,
  getDatabaseState: getDatabaseState$2,
  getFopUpdate: getFopUpdate$2,
  getScoreboardData: getScoreboardData$c
}, Symbol.toStringTag, { value: "Module" }));
const CLIP_PATHS = {
  goodLift: "good-lift",
  noLift: "no-lift",
  newRecord: "new-record"
};
function buildCelebrationsMediaUrls(source) {
  if (!source) return {};
  return Object.fromEntries(
    Object.entries(CLIP_PATHS).map(([clip, path2]) => [clip, `/api/celebrations-media/${source}/${path2}`])
  );
}
function resolveVisibleDecisionVideo(displayMode, decision) {
  if (displayMode !== "decision" || decision?.visible !== true || decision?.type !== "FULL_DECISION") {
    return null;
  }
  if (decision.recordKind === "new") {
    return "newRecord";
  }
  if (decision.isSingleReferee) {
    return decision.ref2 === "good" ? "goodLift" : "noLift";
  }
  const refereeDecisions = [decision.ref1, decision.ref2, decision.ref3];
  const goodVotes = refereeDecisions.filter((value) => value === "good").length;
  const badVotes = refereeDecisions.filter((value) => value === "bad").length;
  if (goodVotes === 0 && badVotes === 0) {
    return null;
  }
  return goodVotes > badVotes ? "goodLift" : "noLift";
}
const TEXTS$5 = {
  "Tracker.Celebrations.NoScoreboard": "Give the address of an OWLCMS scoreboard in the options."
};
function resolveDecisionVideo(displayMode, decision) {
  return resolveVisibleDecisionVideo(displayMode, decision);
}
function buildDecisionToken(fopName, fopUpdate, decision) {
  return [
    fopName,
    fopUpdate?.decisionTimestamp || "",
    fopUpdate?.fullName || "",
    fopUpdate?.liftTypeKey || "",
    fopUpdate?.attemptNumber || "",
    decision?.type || "",
    decision?.recordKind || "",
    decision?.ref1 || "",
    decision?.ref2 || "",
    decision?.ref3 || ""
  ].join("|");
}
function getScoreboardData$b(fopName, options = {}) {
  const fopUpdate = competitionHub.getFopUpdate({ fopName });
  const { decision, displayMode } = extractTimerAndDecisionState(fopUpdate);
  const decisionVideo = resolveDecisionVideo(displayMode, decision);
  const localMediaSource = registerCelebrationsMediaDirectory(options.localVideoDirectory);
  const videoUrls = buildCelebrationsMediaUrls(localMediaSource);
  return {
    options,
    fopUpdate,
    decision,
    displayMode,
    videoUrls,
    decisionVideo,
    decisionToken: decisionVideo ? buildDecisionToken(fopName, fopUpdate, decision) : null
  };
}
const __vite_glob_1_2 = /* @__PURE__ */ Object.freeze(/* @__PURE__ */ Object.defineProperty({
  __proto__: null,
  TEXTS: TEXTS$5,
  default: getScoreboardData$b,
  getScoreboardData: getScoreboardData$b,
  resolveDecisionVideo
}, Symbol.toStringTag, { value: "Module" }));
const MESSAGE_TEXTS = {
  "Tracker.Message.Saved": "{0} was saved.",
  "Tracker.Message.DefaultsSaved": "Defaults were saved for {0} option(s).",
  "Tracker.Message.DefaultsNotSaved": "The defaults could not be saved: {0}",
  "Tracker.Message.NameNeeded": "Please give a name with letters or digits.",
  "Tracker.Message.NameUsed": "There is already one named {0}. Please give another name.",
  "Tracker.Message.Created": "{0} was created. Its files are in {1}",
  "Tracker.Message.Deleted": "{0} was deleted.",
  "Tracker.Message.NotDeleted": "{0} was not deleted. Close its files if they are open in another program. ({1})",
  "Tracker.Message.UploadFile": "Upload a file ({0})",
  "Tracker.Message.Uploaded": "Uploaded {0}",
  "Tracker.Message.BadFileName": '"{0}" cannot be used as a file name.',
  "Tracker.Message.FileType": "Please choose a file of type {0}.",
  "Tracker.Message.FileEmpty": "{0} is empty.",
  "Tracker.Message.FileTooLarge": "{0} is too large (maximum {1} bytes).",
  "Tracker.Message.FileExists": "{0} already exists.",
  "Tracker.Message.ReplaceFile": "Replace {0}?",
  // credentials
  "Tracker.Message.NoTemplate": "There is no Excel template in {0}",
  "Tracker.Message.NoBadges": "No badges to print: select a section, or change the filters",
  "Tracker.Message.NoTemplateToDownload": "There is no template to download.",
  "Tracker.Message.NoTemplateToOpen": "There is no template to open.",
  "Tracker.Message.NoBackground": "There is no background to download.",
  "Tracker.Message.BackgroundUsed": "{0} is now the background",
  "Tracker.Message.OpenElsewhere": "Templates can only be opened when the tracker runs on this computer. Use Download instead.",
  "Tracker.Message.NotOpened": "Could not open {0}: {1}",
  "Tracker.Message.Opened": "Opened {0}",
  "Tracker.Message.BadTemplate": "{0} is not a usable template: {1}",
  // checkpoints
  "Tracker.Message.CheckpointsRunning": "Stop checkpoints before changing the settings.",
  "Tracker.Message.BadInterval": "The interval is a number of minutes, at least 1.",
  "Tracker.Message.NoAddress": "Enter the OWLCMS address first.",
  "Tracker.Message.NoFolder": "Choose an existing checkpoint folder first.",
  "Tracker.Message.CheckpointBusy": "A checkpoint is being taken; try again in a moment.",
  "Tracker.Message.SecretRefused": "OWLCMS refused the secret (missing or wrong token or PIN)",
  "Tracker.Message.AccessRefused": "OWLCMS refused access (role or address not allowed)",
  "Tracker.Message.TooManyAttempts": "OWLCMS is refusing attempts after repeated failures",
  "Tracker.Message.FolderNotListed": "Cannot list {0}: {1}"
};
function messageText(name, ...values) {
  return fillText(MESSAGE_TEXTS[`Tracker.Message.${name}`], ...values);
}
const KEY_FILE_NAME = "tracker.aes";
const PREFIX = "enc:v1:";
const NONCE_LENGTH = 12;
const TAG_LENGTH = 16;
class SecretReentryRequired extends Error {
  constructor(reason) {
    super(`the saved key must be entered again: ${reason}`);
    this.name = "SecretReentryRequired";
  }
}
function defaultKeyPath() {
  return join(homedir(), ".owlcms", KEY_FILE_NAME);
}
function isEncrypted(value) {
  return typeof value === "string" && value.trim().startsWith(PREFIX);
}
function fingerprint(key) {
  return createHash("sha256").update(key).digest("hex").slice(0, 8);
}
function readKey(keyPath) {
  const key = Buffer.from(readFileSync$1(keyPath, "utf8").trim(), "base64");
  if (key.length !== 32) {
    throw new Error(`invalid encryption key in ${keyPath}`);
  }
  return key;
}
function loadKey(keyPath, create) {
  try {
    return readKey(keyPath);
  } catch (error) {
    if (error.code !== "ENOENT" || !create) throw error;
  }
  mkdirSync(dirname(keyPath), { recursive: true, mode: 448 });
  let fd;
  try {
    fd = openSync(keyPath, "wx", 384);
  } catch (error) {
    if (error.code === "EEXIST") return readKey(keyPath);
    throw error;
  }
  const key = randomBytes(32);
  try {
    writeSync(fd, `${key.toString("base64")}
`);
  } finally {
    closeSync(fd);
  }
  return key;
}
function createSecretStore(keyPathProvider = defaultKeyPath) {
  return {
    /** Blank gives an empty value; a value that is already encrypted is returned unchanged. */
    encrypt(plain) {
      const text = String(plain ?? "").trim();
      if (text === "" || isEncrypted(text)) return text;
      const key = loadKey(keyPathProvider(), true);
      const nonce = randomBytes(NONCE_LENGTH);
      const cipher = createCipheriv("aes-256-gcm", key, nonce);
      const encrypted = Buffer.concat([cipher.update(text, "utf8"), cipher.final()]);
      const sealed = Buffer.concat([nonce, encrypted, cipher.getAuthTag()]);
      return `${PREFIX}${fingerprint(key)}:${sealed.toString("base64")}`;
    },
    /** @throws {SecretReentryRequired} when the value was encrypted with another key, or is damaged */
    decrypt(value) {
      if (typeof value !== "string" || value.trim() === "") return typeof value === "string" ? "" : value;
      const text = value.trim();
      if (!isEncrypted(text)) return value;
      const payload = text.slice(PREFIX.length);
      const separator = payload.indexOf(":");
      if (separator < 0) throw new SecretReentryRequired("the saved value is invalid");
      let key;
      try {
        key = loadKey(keyPathProvider(), false);
      } catch (error) {
        if (error.code === "ENOENT") {
          throw new SecretReentryRequired("it was encrypted on another computer or the key was removed");
        }
        throw error;
      }
      if (payload.slice(0, separator) !== fingerprint(key)) {
        throw new SecretReentryRequired("it was encrypted on another computer");
      }
      const sealed = Buffer.from(payload.slice(separator + 1), "base64");
      if (sealed.length < NONCE_LENGTH + TAG_LENGTH) {
        throw new SecretReentryRequired("the saved value is invalid");
      }
      try {
        const decipher = createDecipheriv("aes-256-gcm", key, sealed.subarray(0, NONCE_LENGTH));
        decipher.setAuthTag(sealed.subarray(sealed.length - TAG_LENGTH));
        return Buffer.concat([
          decipher.update(sealed.subarray(NONCE_LENGTH, sealed.length - TAG_LENGTH)),
          decipher.final()
        ]).toString("utf8");
      } catch {
        throw new SecretReentryRequired("the saved value is invalid");
      }
    }
  };
}
const defaultStore = createSecretStore();
const encryptSecret = (plain) => defaultStore.encrypt(plain);
const decryptSecret = (value) => defaultStore.decrypt(value);
const ZIPS_DIR = "zips";
const PENDING_DIR = ".pending";
const PART_SUFFIX = ".part";
const CHECKPOINT_NAME = /^\d{4}-\d{2}-\d{2}T\d{2}-\d{2}-\d{2}\.\d{3}Z\.zip$/;
const FORBIDDEN_NAME_CHARS = /[<>:"/\\|?*\u0000-\u001f]/;
function isCheckpointName(name) {
  return typeof name === "string" && CHECKPOINT_NAME.test(name);
}
function dispositionFileName(header) {
  if (!header) return null;
  const match = /filename\*?=(?:UTF-8'')?"?([^";]+)"?/i.exec(header);
  return match ? decodeURIComponent(match[1].trim()) : null;
}
function listCheckpoints(folder) {
  const dir = join(folder, ZIPS_DIR);
  if (!existsSync$1(dir)) return [];
  return readdirSync(dir).filter(isCheckpointName).sort();
}
function newestCheckpoint(folder) {
  const zips = listCheckpoints(folder);
  return zips.length > 0 ? zips[zips.length - 1] : null;
}
function folderSummary(folder) {
  if (!folder || !existsSync$1(folder)) {
    return { exists: false, zipCount: 0, newest: null };
  }
  const zips = listCheckpoints(folder);
  return { exists: true, zipCount: zips.length, newest: zips.length > 0 ? zips[zips.length - 1] : null };
}
function isSafeEntryName(name) {
  if (!name || name.startsWith("/") || name.startsWith("\\") || /^[a-zA-Z]:/.test(name) || name.includes("\\")) {
    return false;
  }
  return !name.split("/").some((segment) => segment === "..");
}
function inspectEntries(zip) {
  let entries;
  try {
    entries = zip.getEntries();
  } catch (error) {
    return { ok: false, reason: `not a complete zip: ${error.message}` };
  }
  const unsafe = entries.find((entry) => !isSafeEntryName(entry.entryName));
  if (unsafe) {
    return { ok: false, reason: `entry outside the checkpoint: ${unsafe.entryName}` };
  }
  const exports = entries.filter((entry) => !entry.isDirectory && !entry.entryName.includes("/") && entry.entryName.endsWith(".json")).map((entry) => entry.entryName);
  if (exports.length === 0) {
    return { ok: false, reason: "no export (.json) in the checkpoint" };
  }
  return { ok: true, entries, exports };
}
function writeAtomically(target, data) {
  mkdirSync(dirname(target), { recursive: true });
  const temporary = `${target}.${process.pid}.part`;
  writeFileSync(temporary, data);
  renameSync(temporary, target);
}
function pendingArchiveName(file) {
  if (!file.endsWith(PART_SUFFIX)) return null;
  const name = file.slice(0, -PART_SUFFIX.length);
  return isCheckpointName(name) ? name : null;
}
function pendingArchives(folder) {
  const dir = join(folder, ZIPS_DIR);
  if (!existsSync$1(dir)) return [];
  return readdirSync(dir).map((file) => ({ file, name: pendingArchiveName(file) })).filter(({ name }) => name !== null).sort((a, b) => a.name.localeCompare(b.name));
}
function removeIfEmpty(path2) {
  if (existsSync$1(path2) && readdirSync(path2).length === 0) {
    rmSync(path2, { recursive: true });
  }
}
function pendingDirectory(root) {
  return join(root, ZIPS_DIR, PENDING_DIR);
}
function discardPending(root, partPath) {
  rmSync(pendingDirectory(root), { recursive: true, force: true });
  rmSync(partPath, { force: true });
  removeIfEmpty(join(root, ZIPS_DIR));
}
function stageArchive(root, buffer) {
  let zip;
  try {
    zip = new AdmZip(buffer);
  } catch (error) {
    return { outcome: "invalid", message: `not a complete zip: ${error.message}` };
  }
  const inspected = inspectEntries(zip);
  if (!inspected.ok) {
    return { outcome: "invalid", message: inspected.reason };
  }
  const pending = pendingDirectory(root);
  rmSync(pending, { recursive: true, force: true });
  try {
    for (const entry of inspected.entries) {
      if (entry.isDirectory) continue;
      let data;
      try {
        data = entry.getData();
      } catch (error) {
        rmSync(pending, { recursive: true, force: true });
        return { outcome: "invalid", message: `not a complete zip: ${error.message}` };
      }
      writeAtomically(resolve$1(pending, entry.entryName), data);
    }
  } catch (error) {
    rmSync(pending, { recursive: true, force: true });
    return { outcome: "local-error", message: `cannot extract the checkpoint: ${error.message}` };
  }
  return {
    outcome: "staged",
    exports: inspected.exports,
    files: [...new Set(inspected.entries.filter((entry) => !entry.isDirectory).map((entry) => entry.entryName))]
  };
}
function moveStagedFile(root, name) {
  const pending = resolve$1(pendingDirectory(root));
  const source = resolve$1(pending, name);
  const target = resolve$1(root, name);
  if (!source.startsWith(pending + sep) || !target.startsWith(root + sep)) {
    throw new Error(`entry outside the checkpoint: ${name}`);
  }
  mkdirSync(dirname(target), { recursive: true });
  renameSync(source, target);
}
function completePendingArchive(folder, name, partPath, buffer = null) {
  const root = resolve$1(folder);
  const finalPath = join(root, ZIPS_DIR, name);
  if (existsSync$1(finalPath)) {
    discardPending(root, partPath);
    return { outcome: "stored", name, bytes: statSync$1(finalPath).size, recovered: true };
  }
  let archive;
  try {
    archive = buffer ?? readFileSync$1(partPath);
  } catch (error) {
    return { outcome: "local-error", message: `cannot read pending checkpoint ${name}: ${error.message}` };
  }
  const staged = stageArchive(root, archive);
  if (staged.outcome === "invalid") {
    discardPending(root, partPath);
    return { outcome: "discarded", message: `discarded incomplete checkpoint ${name}: ${staged.message}` };
  }
  if (staged.outcome === "local-error") {
    return staged;
  }
  try {
    for (const file of staged.exports) {
      moveStagedFile(root, file);
    }
    for (const file of staged.files) {
      if (!staged.exports.includes(file)) {
        moveStagedFile(root, file);
      }
    }
    for (const file of readdirSync(root)) {
      if (file.endsWith(".json") && !staged.exports.includes(file) && statSync$1(join(root, file)).isFile()) {
        rmSync(join(root, file));
      }
    }
    rmSync(pendingDirectory(root), { recursive: true });
    const bytes = statSync$1(partPath).size;
    renameSync(partPath, finalPath);
    return { outcome: "stored", name, bytes, recovered: buffer === null };
  } catch (error) {
    rmSync(pendingDirectory(root), { recursive: true, force: true });
    return { outcome: "local-error", message: `cannot apply checkpoint ${name}: ${error.message}` };
  }
}
function storeCheckpoint(folder, name, buffer) {
  if (!isCheckpointName(name)) {
    return { outcome: "discarded", message: `unexpected checkpoint name: ${name}` };
  }
  const root = resolve$1(folder);
  const partPath = join(root, ZIPS_DIR, `${name}${PART_SUFFIX}`);
  try {
    mkdirSync(dirname(partPath), { recursive: true });
    writeFileSync(partPath, buffer);
  } catch (error) {
    rmSync(partPath, { force: true });
    removeIfEmpty(join(root, ZIPS_DIR));
    return { outcome: "local-error", message: `cannot save checkpoint ${name}: ${error.message}` };
  }
  return completePendingArchive(root, name, partPath, buffer);
}
function recoverPendingCheckpoints(folder) {
  if (!folder || !existsSync$1(folder)) return { outcome: "none" };
  let recovered = null;
  const discarded = [];
  for (const pending of pendingArchives(folder)) {
    const result = completePendingArchive(folder, pending.name, join(folder, ZIPS_DIR, pending.file));
    if (result.outcome === "local-error") return result;
    if (result.outcome === "discarded") {
      discarded.push(result.message);
    } else if (result.outcome === "stored") {
      recovered = result;
    }
  }
  if (recovered) return recovered;
  if (discarded.length > 0) return { outcome: "discarded", message: discarded.join("; ") };
  rmSync(pendingDirectory(resolve$1(folder)), { recursive: true, force: true });
  return { outcome: "none" };
}
function refusalMessage(status) {
  switch (status) {
    case 401:
      return messageText("SecretRefused");
    case 403:
      return messageText("AccessRefused");
    case 429:
      return messageText("TooManyAttempts");
    default:
      return `OWLCMS refused the request (HTTP ${status})`;
  }
}
function networkError(error) {
  if (error.name === "AbortError") return "no answer from OWLCMS (timed out)";
  const cause = error.cause;
  const code = cause?.code || cause?.errors?.find((e) => e?.code)?.code;
  return code ? `cannot reach OWLCMS (${code})` : cause?.message || error.message;
}
function checkpointUrl(owlcmsUrl, since) {
  const base = owlcmsUrl.includes("://") ? owlcmsUrl : `http://${owlcmsUrl}`;
  const url = new URL("/competition/checkpoint", base);
  if (since) url.searchParams.set("since", since);
  return url;
}
async function pullCheckpoint({ owlcmsUrl, secret, folder, fetchImpl = fetch, timeoutMs = 12e4 }) {
  const recovered = recoverPendingCheckpoints(folder);
  if (recovered.outcome === "stored" || recovered.outcome === "local-error") {
    return recovered;
  }
  const url = checkpointUrl(owlcmsUrl, newestCheckpoint(folder));
  const headers = secret ? { Authorization: `Bearer ${secret}` } : {};
  let response;
  let buffer = null;
  const controller = new AbortController();
  const timer = setTimeout(() => controller.abort(), timeoutMs);
  try {
    response = await fetchImpl(url, { headers, signal: controller.signal });
    if (response.status === 200) {
      buffer = Buffer.from(await response.arrayBuffer());
    }
  } catch (error) {
    return { outcome: "unreachable", message: networkError(error) };
  } finally {
    clearTimeout(timer);
  }
  if ([400, 401, 403, 429].includes(response.status)) {
    return { outcome: "refused", status: response.status, message: refusalMessage(response.status) };
  }
  if (response.status !== 200) {
    return { outcome: "unreachable", message: `HTTP ${response.status}` };
  }
  const name = dispositionFileName(response.headers.get("content-disposition"));
  if (!isCheckpointName(name)) {
    return { outcome: "unreachable", message: `unexpected checkpoint name: ${name}` };
  }
  const stored = storeCheckpoint(folder, name, buffer);
  if (stored.outcome === "discarded") {
    return { outcome: "unreachable", message: stored.message };
  }
  return stored;
}
function listFolders(path2) {
  const dir = resolve$1(path2);
  const folders = readdirSync(dir, { withFileTypes: true }).filter((entry) => !entry.name.startsWith(".")).filter((entry) => {
    if (entry.isDirectory()) return true;
    if (!entry.isSymbolicLink()) return false;
    try {
      return statSync$1(join(dir, entry.name)).isDirectory();
    } catch {
      return false;
    }
  }).map((entry) => entry.name).sort((a, b) => a.localeCompare(b));
  const parent = dirname(dir);
  return { path: dir, parent: parent === dir ? null : parent, root: parse(dir).root, folders };
}
function isValidFolderName(name) {
  return typeof name === "string" && name.trim() === name && name.length > 0 && name !== "." && name !== ".." && !name.endsWith(".") && !FORBIDDEN_NAME_CHARS.test(name);
}
function createFolder(parent, name) {
  if (!isValidFolderName(name)) {
    throw new Error(`not a valid folder name: ${name}`);
  }
  const target = join(resolve$1(parent), name);
  if (existsSync$1(target)) {
    throw new Error(`already exists: ${target}`);
  }
  mkdirSync(target);
  return target;
}
const RETRY_MS = 6e4;
const DEFAULT_INTERVAL_MINUTES = 5;
class CheckpointRunner {
  /**
   * @param {object} p
   * @param {(settings: object) => Promise<object>} p.pull  pulls and stores one checkpoint (see pullCheckpoint)
   * @param {(runner: CheckpointRunner) => void} [p.persist]  called when the settings or the started state change
   */
  constructor({ pull, persist = () => {
  }, now = Date.now, setTimer = setTimeout, clearTimer = clearTimeout }) {
    this.pull = pull;
    this.persist = persist;
    this.now = now;
    this.setTimer = setTimer;
    this.clearTimer = clearTimer;
    this.settings = { owlcmsUrl: "", secret: "", folder: "", intervalMinutes: DEFAULT_INTERVAL_MINUTES };
    this.started = false;
    this.pulling = false;
    this.again = false;
    this.timer = null;
    this.status = {
      lastCheckpoint: null,
      lastCheckpointAt: null,
      lastAttemptAt: null,
      nextPullAt: null,
      lastError: null,
      waiting: false,
      folderError: false
    };
  }
  intervalMs() {
    const minutes = Number(this.settings.intervalMinutes);
    return Math.max(1, Number.isFinite(minutes) ? minutes : DEFAULT_INTERVAL_MINUTES) * 6e4;
  }
  /** Settings are changed only while stopped. A blank secret keeps the current one. */
  configure({ owlcmsUrl, secret, folder, intervalMinutes } = {}) {
    if (this.started) {
      return { success: false, message: messageText("CheckpointsRunning") };
    }
    if (owlcmsUrl !== void 0) this.settings.owlcmsUrl = String(owlcmsUrl).trim();
    if (secret !== void 0 && String(secret) !== "") this.settings.secret = String(secret);
    if (folder !== void 0) this.settings.folder = String(folder).trim();
    if (intervalMinutes !== void 0 && intervalMinutes !== "") {
      const minutes = Math.round(Number(intervalMinutes));
      if (!Number.isFinite(minutes) || minutes < 1) {
        return { success: false, message: messageText("BadInterval") };
      }
      this.settings.intervalMinutes = minutes;
    }
    this.persist(this);
    return { success: true };
  }
  /** @returns a refusal when a pull cannot be made with the current settings, else null */
  checkSettings(folderExists) {
    if (!this.settings.owlcmsUrl) {
      return { success: false, message: messageText("NoAddress") };
    }
    if (!this.settings.folder || !folderExists(this.settings.folder)) {
      return { success: false, message: messageText("NoFolder") };
    }
    return null;
  }
  /** @param {(folder: string) => boolean} folderExists */
  start(folderExists) {
    if (this.started) return { success: true };
    const refusal = this.checkSettings(folderExists);
    if (refusal) return refusal;
    this.started = true;
    this.status.lastError = null;
    this.status.waiting = false;
    this.status.folderError = false;
    this.persist(this);
    this.pullNow();
    return { success: true };
  }
  stop() {
    this.started = false;
    this.cancelTimer();
    this.status.nextPullAt = null;
    this.status.waiting = false;
    this.persist(this);
    return { success: true };
  }
  /**
   * One checkpoint now, for instance at the end of a competition. While started, it also restarts the interval;
   * while stopped, polling stays stopped.
   */
  async requestCheckpoint(folderExists) {
    const refusal = this.checkSettings(folderExists);
    if (refusal) return refusal;
    if (this.pulling) {
      return { success: false, message: messageText("CheckpointBusy") };
    }
    this.cancelTimer();
    const result = await this.runPull();
    return result.outcome === "stored" ? { success: true, name: result.name } : { success: false, message: result.message };
  }
  /** After a tracker restart: resume polling without counting it as a new Start. */
  resume() {
    if (this.started) this.pullNow();
  }
  databaseReceived() {
    this.pullNow();
  }
  pullNow() {
    if (!this.started) return Promise.resolve();
    if (this.pulling) {
      this.again = true;
      return Promise.resolve();
    }
    this.cancelTimer();
    return this.runPull();
  }
  async tick() {
    this.timer = null;
    if (!this.started || this.pulling) return;
    await this.runPull();
  }
  async runPull() {
    this.pulling = true;
    this.status.lastAttemptAt = this.now();
    let result;
    try {
      result = await this.pull({ ...this.settings });
    } catch (error) {
      result = { outcome: "unreachable", message: error.message };
    }
    this.pulling = false;
    if (result.outcome === "stored") {
      this.status.lastCheckpoint = result.name;
      this.status.lastCheckpointAt = this.now();
      this.status.lastError = null;
      this.status.waiting = false;
      this.status.folderError = false;
    } else {
      this.status.lastError = result.message;
      this.status.waiting = result.outcome === "unreachable";
      this.status.folderError = result.outcome === "local-error";
    }
    if (!this.started) return result;
    if (result.outcome === "stored") {
      this.schedule(this.intervalMs());
    } else if (result.outcome === "refused") {
      this.stop();
      return result;
    } else {
      this.schedule(RETRY_MS);
    }
    if (this.again) {
      this.again = false;
      await this.pullNow();
    }
    return result;
  }
  schedule(delayMs) {
    this.cancelTimer();
    this.status.nextPullAt = this.now() + delayMs;
    this.timer = this.setTimer(() => this.tick(), delayMs);
  }
  cancelTimer() {
    if (this.timer) {
      this.clearTimer(this.timer);
      this.timer = null;
    }
  }
  snapshot() {
    const { secret, ...settings } = this.settings;
    return { started: this.started, pulling: this.pulling, settings: { ...settings, hasSecret: !!secret }, ...this.status };
  }
}
const TEXTS$4 = {
  "Tracker.Checkpoints.Title": "Checkpoints",
  "Tracker.Checkpoints.Started": "Started",
  "Tracker.Checkpoints.Stopped": "Stopped",
  "Tracker.Checkpoints.FolderError": "Checkpoint folder error",
  "Tracker.Checkpoints.WaitingForOwlcms": "Waiting for OWLCMS",
  "Tracker.Checkpoints.Address": "Address",
  "Tracker.Checkpoints.Secret": "Secret",
  "Tracker.Checkpoints.SecretUnchanged": "unchanged",
  "Tracker.Checkpoints.SecretHelp": "account token, or officials PIN",
  "Tracker.Checkpoints.Interval": "Interval (minutes)",
  "Tracker.Checkpoints.Folder": "Checkpoint folder",
  "Tracker.Checkpoints.FolderHelp": "folder on the tracker computer",
  "Tracker.Checkpoints.Browse": "Browse…",
  "Tracker.Checkpoints.NoFolder": "No folder chosen yet.",
  "Tracker.Checkpoints.FolderMissing": "The saved folder does not exist.",
  "Tracker.Checkpoints.NoCheckpoints": "No checkpoints yet: the first one will be complete.",
  "Tracker.Checkpoints.Count": "Checkpoints: {0}. The newest is {1}.",
  "Tracker.Checkpoints.Start": "Start",
  "Tracker.Checkpoints.Stop": "Stop",
  "Tracker.Checkpoints.Now": "Checkpoint now",
  "Tracker.Checkpoints.Status": "Status",
  "Tracker.Checkpoints.LastCheckpoint": "Last checkpoint",
  "Tracker.Checkpoints.LastAttempt": "Last try",
  "Tracker.Checkpoints.NextCheckpoint": "Next checkpoint",
  "Tracker.Checkpoints.LastError": "Last error",
  "Tracker.Checkpoints.StartedAfter": "Started, continuing after {0}.",
  "Tracker.Checkpoints.StartedFull": "Started, beginning with a full checkpoint.",
  "Tracker.Checkpoints.Taking": "Taking a checkpoint…",
  "Tracker.Checkpoints.Stored": "Checkpoint {0} stored.",
  "Tracker.Checkpoints.Failed": "This could not be done.",
  "Tracker.Checkpoints.ChooseFolder": "Choose the checkpoint folder",
  "Tracker.Checkpoints.FoldersHelp": "Folders on the tracker computer.",
  "Tracker.Checkpoints.Up": "Parent folder",
  "Tracker.Checkpoints.NoSubfolders": "No folders in this one.",
  "Tracker.Checkpoints.NewFolderName": "name of the new folder",
  "Tracker.Checkpoints.NewFolder": "New Folder",
  "Tracker.Checkpoints.Cancel": "Cancel",
  "Tracker.Checkpoints.UseFolder": "Use this folder"
};
const TAG = "[Checkpoints]";
const SETTINGS_KEYS = ["owlcmsUrl", "secret", "folder", "intervalMinutes", "started"];
function isFolder(path2) {
  try {
    return !!path2 && statSync$1(path2).isDirectory();
  } catch {
    return false;
  }
}
function loadSaved({ settingsFile }) {
  if (!existsSync$1(settingsFile)) return { saved: {}, plainSecret: false };
  try {
    const parsed = JSON5.parse(readFileSync$1(settingsFile, "utf8"));
    const saved = {};
    let plainSecret = false;
    for (const option of parsed?.options || []) {
      if (!SETTINGS_KEYS.includes(option?.key)) continue;
      saved[option.key] = option.default;
      if (option.key === "secret" && typeof option.default === "string" && option.default.trim() !== "") {
        plainSecret = !isEncrypted(option.default);
        try {
          saved.secret = decryptSecret(option.default);
        } catch (error) {
          console.warn(`${TAG} ${error.message}`);
          saved.secret = "";
        }
      }
    }
    return { saved, plainSecret };
  } catch (error) {
    console.warn(`${TAG} cannot read ${settingsFile}: ${error.message}`);
    return { saved: {}, plainSecret: false };
  }
}
function save(runner, { settingsFile }) {
  const values = { ...runner.settings, started: runner.started };
  try {
    values.secret = encryptSecret(values.secret);
  } catch (error) {
    console.warn(`${TAG} cannot encrypt the secret, it is not saved: ${error.message}`);
    values.secret = "";
  }
  const payload = { options: SETTINGS_KEYS.map((key) => ({ key, default: values[key] })) };
  const header = "// Checkpoints settings, written by the plugin page. JSON5.\n";
  try {
    mkdirSync(dirname(settingsFile), { recursive: true });
    writeFileSync(settingsFile, `${header}${JSON.stringify(payload, null, 2)}
`, "utf8");
  } catch (error) {
    console.warn(`${TAG} cannot save ${settingsFile}: ${error.message}`);
  }
}
function createRunner(instance) {
  const created = new CheckpointRunner({
    pull: async (settings) => {
      const result = await pullCheckpoint(settings);
      if (result.outcome === "stored") {
        console.log(`${TAG} stored ${result.name} (${result.bytes} bytes) in ${settings.folder}`);
      } else {
        console.warn(`${TAG} ${result.outcome}: ${result.message}`);
      }
      return result;
    },
    persist: (changed) => save(changed, instance)
  });
  const { saved, plainSecret } = loadSaved(instance);
  created.settings = {
    ...created.settings,
    ...Object.fromEntries(Object.entries(saved).filter(([key, value]) => key !== "started" && value != null))
  };
  created.started = saved.started === true;
  if (plainSecret) save(created, instance);
  const recovered = recoverPendingCheckpoints(created.settings.folder);
  if (recovered.outcome === "stored") {
    created.status.lastCheckpoint = recovered.name;
    created.status.lastCheckpointAt = Date.now();
    console.log(`${TAG} completed pending checkpoint ${recovered.name}`);
  } else if (recovered.outcome === "local-error" || recovered.outcome === "discarded") {
    created.status.lastError = recovered.message;
    created.status.folderError = recovered.outcome === "local-error";
    console.warn(`${TAG} ${recovered.message}`);
  }
  return created;
}
const runnerOf = (instance) => globalThis.__checkpointRunner ??= createRunner(instance);
function createHelpers$1(_calculateScore, { instance }) {
  const runner = runnerOf(instance);
  const onDatabase = runner.onDatabase ??= () => runner.databaseReceived();
  function ensureListeners() {
    if (!competitionHub.listeners("database:received").includes(onDatabase)) {
      competitionHub.on("database:received", onDatabase);
    }
  }
  ensureListeners();
  if (runner.started && !globalThis.__checkpointRunnerResumed) {
    globalThis.__checkpointRunnerResumed = true;
    console.log(`${TAG} resuming checkpoints into ${runner.settings.folder}`);
    runner.resume();
  }
  return {
    getScoreboardData: () => {
      ensureListeners();
      return { checkpoints: statusOf(runner) };
    },
    handleAction: ({ action, options = {} }) => {
      ensureListeners();
      return runAction(runner, action, options);
    }
  };
}
function statusOf(runner) {
  return { success: true, ...runner.snapshot(), folder: folderSummary(runner.settings.folder) };
}
async function runAction(runner, action, options) {
  switch (action) {
    case "status":
      return statusOf(runner);
    case "save": {
      const result = runner.configure({
        owlcmsUrl: options.owlcmsUrl,
        secret: options.secret,
        folder: options.folder,
        intervalMinutes: options.intervalMinutes
      });
      return result.success ? statusOf(runner) : result;
    }
    case "start": {
      const result = runner.start(isFolder);
      return result.success ? statusOf(runner) : result;
    }
    case "stop":
      runner.stop();
      return statusOf(runner);
    case "checkpoint": {
      const result = await runner.requestCheckpoint(isFolder);
      return result.success ? { ...statusOf(runner), name: result.name } : result;
    }
    case "browse": {
      const requested = options.path || homedir();
      const path2 = isFolder(requested) ? requested : homedir();
      try {
        return { success: true, ...listFolders(path2) };
      } catch (error) {
        return { success: false, message: messageText("FolderNotListed", path2, error.message) };
      }
    }
    case "mkdir": {
      try {
        const created = createFolder(options.parent, options.name);
        return { success: true, created, ...listFolders(options.parent) };
      } catch (error) {
        return { success: false, message: error.message };
      }
    }
    default:
      return { success: false, message: `Unknown action: ${action}` };
  }
}
const __vite_glob_1_3 = /* @__PURE__ */ Object.freeze(/* @__PURE__ */ Object.defineProperty({
  __proto__: null,
  TEXTS: TEXTS$4,
  createHelpers: createHelpers$1
}, Symbol.toStringTag, { value: "Module" }));
const OPTION_PREFIX = "Tracker.Option.";
const MESSAGE_PREFIX = "Tracker.Message.";
const EXISTING_TEXTS = {
  "Add": "Add",
  "All": "Tracker.Home.All",
  "Athlete": "Athlete",
  "Athletes": "Athletes",
  "Break": "Break",
  "Break Timer": "BreakButton.Caption",
  "Cancel": "Cancel",
  "Challenge": "PublicMsg.CHALLENGE",
  "Checkpoints": "Tracker.Card.checkpoints.name",
  "Clean & Jerk": "Clean_and_Jerk",
  "Close": "Close",
  "Coaches": "Coaches",
  "Current": "Current",
  "Delete": "Delete",
  "Download": "Download",
  "Error": "Error",
  "Event": "RecordEvent.EventTitle",
  "Gender": "Gender",
  "General": "Tracker.Home.General",
  "Good Lift": "JuryDialog.GoodLiftLabel",
  "Jury Deliberation": "PublicMsg.JuryDeliberation",
  "Jury Vote": "PublicMsg.JuryVote",
  "Language": "Tracker.Home.Language",
  "Medal Ceremony": "PublicMsg.Medals",
  "Men": "Gender.Men",
  "Mixed": "Gender.Mixed",
  "No": "Tracker.Home.No",
  "No Lift": "JuryDialog.BadLiftLabel",
  "None": "Tracker.Home.None",
  "Notes": "Notes",
  "Officials": "Officials",
  "Open": "Tracker.Home.Open",
  "Options": "Tracker.Home.Options",
  "Platform": "Platform",
  "Points": "Scoreboard.Points",
  "Refresh": "Refresh",
  "Replay": "PublicMsg.Replay",
  "Replays": "Tracker.Card.replays.name",
  "Requested Weight": "Requested_weight",
  "Save": "Save",
  "Scoring System": "Championship.scoringSystem",
  "Session": "Session",
  "Show Records": "DisplayParameters.ShowRecords",
  "Snatch": "Snatch",
  "Start": "Simulation.Start",
  "Status": "RecordEvent.Status",
  "Stop": "Simulation.Stop",
  "Team Points": "Championship.TeamPoints",
  "Technical Officials": "TechnicalOfficials",
  "Time": "Books.Time",
  "Upload": "Tracker.Home.Upload",
  "Women": "Gender.Women",
  "Yes": "Tracker.Home.Yes"
};
const capitalised = (text) => text.charAt(0).toUpperCase() + text.slice(1);
function mapDialogTexts(config2, text) {
  const change = (object, names) => {
    const result2 = { ...object };
    for (const [field, name] of Object.entries(names)) {
      if (typeof object[field] === "string" && object[field].trim() !== "") result2[field] = text(object[field], name);
    }
    return result2;
  };
  const changeButton = (button) => {
    const name = `action.${button.action}`;
    const result2 = change(button, { label: name, title: `${name}.help`, question: `${name}.question` });
    if (button.prompt) result2.prompt = change(button.prompt, { question: `${name}.prompt` });
    return result2;
  };
  const changeAll = (object, name) => Object.fromEntries(Object.entries(object).map(([key, english]) => [key, text(english, name(key))]));
  const labelOfGroup = new Map((config2.options || []).filter((option) => option.group && option.groupLabel).map((option) => [option.group, option.groupLabel]));
  const result = change(config2, { uploadsLabel: "uploads" });
  if (Array.isArray(config2.options)) {
    result.options = config2.options.map((option) => {
      const changed = change(option, { label: option.key, description: `${option.key}.help` });
      if (option.group) changed.groupLabel = text(capitalised(labelOfGroup.get(option.group) || option.group), `group.${option.group}`);
      if (option.choiceLabels) changed.choiceLabels = changeAll(option.choiceLabels, (value) => `${option.key}.${value.replace(/[^\p{L}\p{N}]+/gu, "-").replace(/^-|-$/g, "") || "none"}`);
      if (option.actions) changed.actions = option.actions.map(changeButton);
      return changed;
    });
  }
  if (config2.uploads) result.uploads = config2.uploads.map((upload) => change(upload, { label: `upload.${upload.key}` }));
  if (config2.uploadActions) result.uploadActions = config2.uploadActions.map(changeButton);
  if (config2.modalActions) result.modalActions = config2.modalActions.map(changeButton);
  if (config2.modalLabels) result.modalLabels = changeAll(config2.modalLabels, (key) => `label.${key}`);
  return result;
}
const escaped = (text) => text.replace(/[.*+?^${}()|[\]\\]/g, "\\$&");
function indexOf(english) {
  const keys = /* @__PURE__ */ new Map();
  const patterns = [];
  for (const [key, text] of Object.entries(english)) {
    if (!text || !(key.startsWith(OPTION_PREFIX) || key.startsWith(MESSAGE_PREFIX))) continue;
    if (!keys.has(text)) keys.set(text, key);
    if (key.startsWith(MESSAGE_PREFIX) && /\{\d+\}/.test(text)) {
      const places = [];
      const source = text.split(/(\{\d+\})/).map((part) => {
        const place = /^\{(\d+)\}$/.exec(part);
        if (!place) return escaped(part);
        places.push(Number(place[1]));
        return "([\\s\\S]+?)";
      }).join("");
      patterns.push({ key, places, pattern: new RegExp(`^${source}$`), fixed: text.replace(/\{\d+\}/g, "").length });
    }
  }
  patterns.sort((a, b) => b.fixed - a.fixed);
  return { keys, patterns };
}
const indexes = /* @__PURE__ */ new WeakMap();
function translateEnglish(text, english, translations) {
  if (typeof text !== "string" || !text || english === translations) return text;
  if (!indexes.has(english)) indexes.set(english, indexOf(english));
  const { keys, patterns } = indexes.get(english);
  const existing = Object.hasOwn(EXISTING_TEXTS, text) ? EXISTING_TEXTS[text] : void 0;
  const exact = translations[keys.get(text)] || translations[existing];
  if (exact) return exact;
  for (const { key, places, pattern } of patterns) {
    const found = translations[key] && pattern.exec(text);
    if (!found) continue;
    const values = Object.fromEntries(places.map((place, index) => [place, translateEnglish(found[index + 1], english, translations)]));
    return translations[key].replace(/\{(\d+)\}/g, (placeholder, place) => values[place] ?? placeholder);
  }
  return text;
}
const LANGUAGE_HEADER = "x-tracker-language";
function textsOf(chosen, translations = null) {
  const language = interfaceLanguage(chosen) || "en";
  const received = competitionHub.getTranslations?.({ locale: language }) || {};
  return translations ? { ...received, ...textsFor(translations, language) } : received;
}
function translator(language, translations) {
  const english = textsOf("en", translations);
  const wanted = textsOf(language, translations);
  return (text) => translateEnglish(text, english, wanted);
}
const translatedText = (text, language, translations) => translator(language, translations)(text);
const translatedDialog = (config2, language, translations) => mapDialogTexts(config2, translator(language, translations));
function translatedResult(result, language, translations) {
  if (!language || !result || typeof result !== "object") return result;
  const translate = translator(language, translations);
  const translated2 = { ...result };
  for (const field of ["message", "confirmMessage", "lastError"]) {
    if (typeof result[field] === "string") translated2[field] = translate(result[field]);
  }
  const choice = (item) => {
    if (Array.isArray(item?.options)) return { ...item, group: translate(item.group), options: item.options.map(choice) };
    return item?.label && item.label !== item.value ? { ...item, label: translate(item.label) } : item;
  };
  const changeAll = (object, change) => Object.fromEntries(Object.entries(object).map(([key, value]) => [key, change(value)]));
  if (result.optionChoices) translated2.optionChoices = changeAll(result.optionChoices, (list) => Array.isArray(list) ? list.map(choice) : list);
  if (result.uploads) translated2.uploads = changeAll(result.uploads, (state2) => state2?.status ? { ...state2, status: translate(state2.status) } : state2);
  return translated2;
}
function pageTexts(texts, language, instance) {
  const received = textsOf(language, instance?.translations);
  return Object.fromEntries(Object.entries(texts).map(([key, english]) => {
    const existing = Object.hasOwn(EXISTING_TEXTS, english) && received[EXISTING_TEXTS[english]];
    return [key, received[key] || existing || english];
  }));
}
function parseOrderedList(value) {
  const parsed = JSON.parse(value);
  if (!Array.isArray(parsed) || !parsed.every((item) => typeof item === "string" && item !== "")) {
    throw new Error("Expected a JSON array of nonempty strings.");
  }
  return parsed;
}
const DEFAULT_MAX_BYTES = 5e7;
const CONTENT_TYPES = {
  ".html": "text/html; charset=utf-8",
  ".htm": "text/html; charset=utf-8",
  ".css": "text/css; charset=utf-8",
  ".js": "text/javascript; charset=utf-8",
  ".json": "application/json",
  ".txt": "text/plain; charset=utf-8",
  ".svg": "image/svg+xml",
  ".png": "image/png",
  ".jpg": "image/jpeg",
  ".jpeg": "image/jpeg",
  ".gif": "image/gif",
  ".webp": "image/webp",
  ".webm": "video/webm",
  ".mp4": "video/mp4",
  ".woff2": "font/woff2",
  ".pdf": "application/pdf",
  ".xlsx": "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
};
const contentTypeOf = (name) => CONTENT_TYPES[extname(name).toLowerCase()] || "application/octet-stream";
function isFileName(name) {
  return typeof name === "string" && name.length <= 200 && /^(?!\.|~\$)[^/\\:*?"<>|\u0000-\u001f]+$/.test(name) && !/[. ]$/.test(name);
}
const typeOf = (name) => extname(String(name ?? "")).toLowerCase();
const acceptedTypes = (accept) => String(accept || "").split(",").map((type) => type.trim().toLowerCase()).filter(Boolean);
const namesIn$1 = (folder) => existsSync$1(folder) ? readdirSync(folder) : [];
function pluginFile(scoreboard, name) {
  if (!scoreboard?.instance || !isFileName(name)) return null;
  const file = join(scoreboard.instance.filesFolder, name);
  return existsSync$1(file) ? file : null;
}
function refusalOf({ fileName, content, accept, maxFileBytes = DEFAULT_MAX_BYTES }) {
  const types = acceptedTypes(accept);
  if (!isFileName(fileName)) return messageText("BadFileName", fileName ?? "");
  if (!types.includes(typeOf(fileName))) return messageText("FileType", types.join(", "));
  if (!content?.length) return messageText("FileEmpty", fileName);
  if (content.length > maxFileBytes) return messageText("FileTooLarge", fileName, maxFileBytes);
  return null;
}
function deleteReplaced(folder, saved, names) {
  const present = namesIn$1(folder);
  const isSaved = (name) => name === saved || name.toLowerCase() === saved.toLowerCase() && !present.includes(saved);
  for (const name of names) if (present.includes(name) && !isSaved(name)) rmSync(join(folder, name));
}
function savePluginFile({ instance, fileName, content, accept, maxFileBytes, saveAs, overwrite }) {
  const refusal = refusalOf({ fileName, content, accept, maxFileBytes });
  if (refusal) return { success: false, message: refusal };
  const folder = instance.filesFolder;
  const name = saveAs ? `${saveAs}${typeOf(fileName)}` : fileName;
  const isReplaced = (other) => parse(other).name.toLowerCase() === saveAs.toLowerCase() && acceptedTypes(accept).includes(typeOf(other));
  const replaced = saveAs ? namesIn$1(folder).filter(isReplaced) : [];
  if (overwrite !== true && (replaced.length > 0 || existsSync$1(join(folder, name)))) {
    return {
      success: false,
      error: "file_exists",
      message: messageText("FileExists", replaced[0] || name),
      ...saveAs ? { confirmMessage: messageText("ReplaceFile", replaced.join(", ")) } : {}
    };
  }
  mkdirSync(folder, { recursive: true });
  const temporary = join(folder, `.${name}.${process.pid}.tmp`);
  writeFileSync(temporary, content);
  renameSync(temporary, join(folder, name));
  deleteReplaced(folder, name, replaced);
  return { success: true, message: messageText("Uploaded", fileName), fileName: name, file: join(folder, name) };
}
function optionFileChoices({ config: config2, instance }) {
  const files = instance ? namesIn$1(instance.filesFolder).filter(isFileName).sort((a, b) => a.localeCompare(b)) : [];
  return Object.fromEntries((config2.options || []).filter((option) => option.upload).map((option) => {
    const { accept, saveAs } = option.upload;
    const names = files.filter((name) => acceptedTypes(accept).includes(typeOf(name)) && (!saveAs || parse(name).name.toLowerCase() === saveAs.toLowerCase()));
    return [option.key, [.../* @__PURE__ */ new Set([...option.options || [], ...names])].map((name) => ({ value: name, label: name || "None" }))];
  }));
}
async function saveOptionFile(scoreboard, { uploadOption: key, fileName, fileContent, overwrite, ...values }) {
  const { instance, config: config2 } = scoreboard;
  const option = config2.options?.find((candidate) => candidate.upload && candidate.key === key);
  if (!option || !instance) return { success: false, message: `${key ?? ""} is not an option with an upload.` };
  const file = { fileName, content: Buffer.from(String(fileContent ?? ""), "base64") };
  const refusal = refusalOf({ ...option.upload, ...file }) || await scoreboard.checkUpload?.({ key, ...file });
  if (refusal) return { success: false, message: refusal };
  const result = savePluginFile({ ...option.upload, ...file, instance, overwrite });
  if (!result.success) return result;
  const saved = result.fileName;
  let value = saved;
  if (option.type === "ordered-list") {
    const list = parseOrderedList(values[key] || "[]");
    value = JSON.stringify(list.includes(saved) ? list : [...list, saved]);
  }
  return { success: true, message: result.message, fileName: saved, optionChoices: optionFileChoices(scoreboard), optionValues: { [key]: value } };
}
const BACKGROUND_TYPES = { ".svg": "image/svg+xml", ".png": "image/png", ".jpg": "image/jpeg", ".jpeg": "image/jpeg" };
const namesIn = (folder) => fs.existsSync(folder) ? fs.readdirSync(folder) : [];
const isTemplateName = (name) => isFileName(name) && /\.xlsx$/i.test(name);
const listTemplates = ({ filesFolder }) => namesIn(filesFolder).filter(isTemplateName).sort((a, b) => a.localeCompare(b));
function templateFile({ filesFolder }, name) {
  const file = path$1.join(filesFolder, String(name));
  return isTemplateName(name) && fs.existsSync(file) ? file : null;
}
function backgroundOf({ filesFolder }) {
  for (const [extension, type] of Object.entries(BACKGROUND_TYPES)) {
    const name = namesIn(filesFolder).find((entry) => entry.toLowerCase() === `background${extension}`);
    if (name) return { name, type, content: fs.readFileSync(path$1.join(filesFolder, name)) };
  }
  return null;
}
const ENTITIES = { amp: "&", lt: "<", gt: ">", quot: '"', apos: "'" };
function decodeEntities$1(text) {
  if (!text.includes("&")) return text;
  return text.replace(/&(#x[0-9a-fA-F]+|#\d+|\w+);/g, (match, code) => {
    if (code[0] === "#") {
      const value = code[1] === "x" ? parseInt(code.slice(2), 16) : parseInt(code.slice(1), 10);
      return String.fromCodePoint(value);
    }
    return ENTITIES[code] ?? match;
  });
}
function localName(name) {
  const colon = name.indexOf(":");
  return colon >= 0 ? name.slice(colon + 1) : name;
}
const ATTRIBUTE_RE = /([^\s=]+)\s*=\s*("([^"]*)"|'([^']*)')/g;
function parseAttributes(source) {
  const attrs = {};
  for (const match of source.matchAll(ATTRIBUTE_RE)) {
    attrs[match[1]] = decodeEntities$1(match[3] ?? match[4] ?? "");
  }
  return attrs;
}
function parseXml(xml) {
  const root = { name: "#document", attrs: {}, children: [], text: "" };
  const stack = [root];
  let pos = 0;
  while (pos < xml.length) {
    const lt = xml.indexOf("<", pos);
    if (lt < 0) break;
    if (lt > pos) {
      stack[stack.length - 1].text += decodeEntities$1(xml.slice(pos, lt));
    }
    if (xml.startsWith("<?", lt)) {
      pos = xml.indexOf("?>", lt) + 2;
    } else if (xml.startsWith("<!--", lt)) {
      pos = xml.indexOf("-->", lt) + 3;
    } else if (xml.startsWith("<![CDATA[", lt)) {
      const end = xml.indexOf("]]>", lt);
      stack[stack.length - 1].text += xml.slice(lt + 9, end);
      pos = end + 3;
    } else if (xml.startsWith("<!", lt)) {
      pos = xml.indexOf(">", lt) + 1;
    } else if (xml[lt + 1] === "/") {
      stack.pop();
      pos = xml.indexOf(">", lt) + 1;
    } else {
      const gt = xml.indexOf(">", lt);
      const selfClosing = xml[gt - 1] === "/";
      const body = xml.slice(lt + 1, selfClosing ? gt - 1 : gt);
      const nameEnd = body.search(/\s|$/);
      const element = {
        name: localName(body.slice(0, nameEnd)),
        attrs: parseAttributes(body.slice(nameEnd)),
        children: [],
        text: ""
      };
      stack[stack.length - 1].children.push(element);
      if (!selfClosing) stack.push(element);
      pos = gt + 1;
    }
  }
  return root.children[0] || root;
}
function child(element, name) {
  return element?.children.find((c) => c.name === name) || null;
}
function childrenNamed(element, name) {
  return element ? element.children.filter((c) => c.name === name) : [];
}
function path(element, ...names) {
  let current = element;
  for (const name of names) {
    current = child(current, name);
    if (!current) return null;
  }
  return current;
}
function descendants(element, name, found = []) {
  if (!element) return found;
  for (const c of element.children) {
    if (c.name === name) found.push(c);
    descendants(c, name, found);
  }
  return found;
}
function textContent(element) {
  if (!element) return "";
  return element.text + element.children.map(textContent).join("");
}
const EMU_PER_PT = 12700;
const PX_TO_PT = 0.75;
const THEME_ORDER = ["lt1", "dk1", "lt2", "dk2", "accent1", "accent2", "accent3", "accent4", "accent5", "accent6", "hlink", "folHlink"];
const INDEXED_COLORS = [
  "000000",
  "FFFFFF",
  "FF0000",
  "00FF00",
  "0000FF",
  "FFFF00",
  "FF00FF",
  "00FFFF",
  "000000",
  "FFFFFF",
  "FF0000",
  "00FF00",
  "0000FF",
  "FFFF00",
  "FF00FF",
  "00FFFF",
  "800000",
  "008000",
  "000080",
  "808000",
  "800080",
  "008080",
  "C0C0C0",
  "808080",
  "9999FF",
  "993366",
  "FFFFCC",
  "CCFFFF",
  "660066",
  "FF8080",
  "0066CC",
  "CCCCFF",
  "000080",
  "FF00FF",
  "FFFF00",
  "00FFFF",
  "800080",
  "800000",
  "008080",
  "0000FF",
  "00CCFF",
  "CCFFFF",
  "CCFFCC",
  "FFFF99",
  "99CCFF",
  "FF99CC",
  "CC99FF",
  "FFCC99",
  "3366FF",
  "33CCCC",
  "99CC00",
  "FFCC00",
  "FF9900",
  "FF6600",
  "666699",
  "969696",
  "003366",
  "339966",
  "003300",
  "333300",
  "993300",
  "993366",
  "333399",
  "333333",
  "000000",
  "FFFFFF"
];
const BORDER_STYLES = {
  hair: { width: 0.5, css: "solid", rank: 1 },
  dotted: { width: 0.75, css: "dotted", rank: 2 },
  dashDotDot: { width: 0.75, css: "dotted", rank: 3 },
  dashDot: { width: 0.75, css: "dashed", rank: 4 },
  dashed: { width: 0.75, css: "dashed", rank: 5 },
  thin: { width: 0.75, css: "solid", rank: 6 },
  mediumDashDotDot: { width: 1.5, css: "dashed", rank: 7 },
  slantDashDot: { width: 1.5, css: "dashed", rank: 8 },
  mediumDashDot: { width: 1.5, css: "dashed", rank: 9 },
  mediumDashed: { width: 1.5, css: "dashed", rank: 10 },
  medium: { width: 1.5, css: "solid", rank: 11 },
  thick: { width: 2.25, css: "solid", rank: 12 },
  double: { width: 2.25, css: "double", rank: 13 }
};
const PAPER_SIZES = {
  1: [215.9, 279.4],
  // Letter
  5: [215.9, 355.6],
  // Legal
  8: [297, 420],
  // A3
  9: [210, 297],
  // A4
  11: [148, 210]
  // A5
};
const IMAGE_TYPES = { png: "image/png", jpg: "image/jpeg", jpeg: "image/jpeg", gif: "image/gif", svg: "image/svg+xml", webp: "image/webp" };
function parseCellRef(ref) {
  const match = /^\$?([A-Z]+)\$?(\d+)$/.exec(String(ref).trim().toUpperCase());
  if (!match) return null;
  let col = 0;
  for (const ch of match[1]) col = col * 26 + ch.charCodeAt(0) - 64;
  return { row: Number(match[2]) - 1, col: col - 1 };
}
function toCellRef(row, col) {
  let letters = "";
  for (let n = col + 1; n > 0; n = Math.floor((n - 1) / 26)) {
    letters = String.fromCharCode(65 + (n - 1) % 26) + letters;
  }
  return `${letters}${row + 1}`;
}
function parseRange(range) {
  const [first, last] = String(range).split(":");
  const start = parseCellRef(first);
  const end = parseCellRef(last || first);
  if (!start || !end) return null;
  return {
    firstRow: Math.min(start.row, end.row),
    firstCol: Math.min(start.col, end.col),
    lastRow: Math.max(start.row, end.row),
    lastCol: Math.max(start.col, end.col)
  };
}
function resolveTarget(basePart, target) {
  if (target.startsWith("/")) return target.slice(1);
  const parts = basePart.split("/").slice(0, -1);
  for (const segment of target.split("/")) {
    if (segment === "..") parts.pop();
    else if (segment !== ".") parts.push(segment);
  }
  return parts.join("/");
}
function relsPath(part) {
  const slash = part.lastIndexOf("/");
  return `${part.slice(0, slash + 1)}_rels/${part.slice(slash + 1)}.rels`;
}
class Package {
  constructor(buffer) {
    this.zip = new AdmZip(buffer);
  }
  has(part) {
    return Boolean(part && this.zip.getEntry(part));
  }
  buffer(part) {
    const entry = part ? this.zip.getEntry(part) : null;
    return entry ? entry.getData() : null;
  }
  xml(part) {
    const data = this.buffer(part);
    return data ? parseXml(data.toString("utf8")) : null;
  }
  /** Relationships of a part: Map id -> { type, target (resolved part name) } */
  rels(part) {
    const map = /* @__PURE__ */ new Map();
    const root = this.xml(relsPath(part));
    for (const rel of childrenNamed(root, "Relationship")) {
      const external = rel.attrs.TargetMode === "External";
      map.set(rel.attrs.Id, {
        type: rel.attrs.Type || "",
        target: external ? rel.attrs.Target : resolveTarget(part, rel.attrs.Target)
      });
    }
    return map;
  }
  relOfType(part, suffix) {
    for (const rel of this.rels(part).values()) {
      if (rel.type.endsWith(suffix)) return rel.target;
    }
    return null;
  }
  dataUrl(part) {
    const data = this.buffer(part);
    if (!data) return null;
    const ext = part.split(".").pop().toLowerCase();
    const mime = IMAGE_TYPES[ext];
    if (!mime) return null;
    return `data:${mime};base64,${data.toString("base64")}`;
  }
}
function readTheme(pkg, workbookPart) {
  const themePart = pkg.relOfType(workbookPart, "/theme");
  const theme = pkg.xml(themePart);
  const scheme = descendants(theme, "clrScheme")[0];
  return THEME_ORDER.map((name) => {
    const entry = child(scheme, name);
    const srgb = child(entry, "srgbClr");
    if (srgb) return srgb.attrs.val;
    const sys = child(entry, "sysClr");
    if (sys) return sys.attrs.lastClr || (sys.attrs.val === "window" ? "FFFFFF" : "000000");
    return null;
  });
}
function applyTint(hex, tint) {
  if (!tint) return hex;
  let r = parseInt(hex.slice(0, 2), 16) / 255;
  let g = parseInt(hex.slice(2, 4), 16) / 255;
  let b = parseInt(hex.slice(4, 6), 16) / 255;
  const max = Math.max(r, g, b);
  const min = Math.min(r, g, b);
  let h = 0;
  let s = 0;
  let l = (max + min) / 2;
  if (max !== min) {
    const d = max - min;
    s = l > 0.5 ? d / (2 - max - min) : d / (max + min);
    if (max === r) h = (g - b) / d + (g < b ? 6 : 0);
    else if (max === g) h = (b - r) / d + 2;
    else h = (r - g) / d + 4;
    h /= 6;
  }
  l = tint < 0 ? l * (1 + tint) : l * (1 - tint) + tint;
  const hue = (p, q, t) => {
    if (t < 0) t += 1;
    if (t > 1) t -= 1;
    if (t < 1 / 6) return p + (q - p) * 6 * t;
    if (t < 1 / 2) return q;
    if (t < 2 / 3) return p + (q - p) * (2 / 3 - t) * 6;
    return p;
  };
  if (s === 0) {
    r = g = b = l;
  } else {
    const q = l < 0.5 ? l * (1 + s) : l + s - l * s;
    const p = 2 * l - q;
    r = hue(p, q, h + 1 / 3);
    g = hue(p, q, h);
    b = hue(p, q, h - 1 / 3);
  }
  const toHex = (v) => Math.round(v * 255).toString(16).padStart(2, "0");
  return `${toHex(r)}${toHex(g)}${toHex(b)}`.toUpperCase();
}
function resolveColor(colorElement, themeColors) {
  if (!colorElement) return null;
  const { rgb, theme, indexed, tint, auto } = colorElement.attrs;
  let hex = null;
  if (rgb) hex = rgb.length === 8 ? rgb.slice(2) : rgb;
  else if (theme !== void 0) hex = themeColors[Number(theme)] || null;
  else if (indexed !== void 0) hex = INDEXED_COLORS[Number(indexed)] || "000000";
  else if (auto) hex = "000000";
  if (!hex) return null;
  return `#${applyTint(hex.toUpperCase(), Number(tint || 0))}`;
}
function fontFamily(name) {
  const fallbacks = /narrow|condensed/i.test(name) ? "'Arial Narrow', 'Roboto Condensed', sans-serif" : "Arial, Helvetica, sans-serif";
  return name ? `'${name}', ${fallbacks}` : fallbacks;
}
function readStyles(pkg, workbookPart, themeColors) {
  const styles = pkg.xml(pkg.relOfType(workbookPart, "/styles"));
  const fonts = childrenNamed(child(styles, "fonts"), "font").map((font) => {
    const underline = child(font, "u");
    return {
      name: child(font, "name")?.attrs.val || "",
      size: Number(child(font, "sz")?.attrs.val || 11),
      bold: Boolean(child(font, "b")) && child(font, "b").attrs.val !== "0",
      italic: Boolean(child(font, "i")) && child(font, "i").attrs.val !== "0",
      underline: Boolean(underline) && underline.attrs.val !== "none",
      strike: Boolean(child(font, "strike")) && child(font, "strike").attrs.val !== "0",
      color: resolveColor(child(font, "color"), themeColors)
    };
  });
  const fills = childrenNamed(child(styles, "fills"), "fill").map((fill) => {
    const pattern = child(fill, "patternFill");
    if (!pattern || !pattern.attrs.patternType || pattern.attrs.patternType === "none") return null;
    if (pattern.attrs.patternType === "solid") {
      return resolveColor(child(pattern, "fgColor"), themeColors);
    }
    return resolveColor(child(pattern, "fgColor"), themeColors) || resolveColor(child(pattern, "bgColor"), themeColors);
  });
  const borders = childrenNamed(child(styles, "borders"), "border").map((border) => {
    const side = (...names) => {
      for (const name of names) {
        const element = child(border, name);
        const style = element?.attrs.style;
        if (style && BORDER_STYLES[style]) {
          return { style, color: resolveColor(child(element, "color"), themeColors) || "#000000" };
        }
      }
      return null;
    };
    return {
      left: side("left", "start"),
      right: side("right", "end"),
      top: side("top"),
      bottom: side("bottom")
    };
  });
  const xfs = childrenNamed(child(styles, "cellXfs"), "xf").map((xf) => {
    const alignment = child(xf, "alignment")?.attrs || {};
    return {
      font: fonts[Number(xf.attrs.fontId || 0)] || fonts[0],
      fill: fills[Number(xf.attrs.fillId || 0)] || null,
      border: borders[Number(xf.attrs.borderId || 0)] || borders[0],
      horizontal: alignment.horizontal || "general",
      vertical: alignment.vertical || "bottom",
      wrap: alignment.wrapText === "1" || alignment.wrapText === "true",
      indent: Number(alignment.indent || 0),
      rotation: Number(alignment.textRotation || 0),
      shrink: alignment.shrinkToFit === "1" || alignment.shrinkToFit === "true"
    };
  });
  return { fonts, xfs };
}
function readSharedStrings(pkg, workbookPart) {
  const root = pkg.xml(pkg.relOfType(workbookPart, "/sharedStrings"));
  return childrenNamed(root, "si").map((si) => {
    const plain = child(si, "t");
    if (plain) return textContent(plain);
    return childrenNamed(si, "r").map((run) => textContent(child(run, "t"))).join("");
  });
}
function readCellImages(pkg, workbookPart) {
  const metadataPart = pkg.relOfType(workbookPart, "/sheetMetadata");
  const richValuePart = pkg.relOfType(workbookPart, "/rdRichValue");
  const structurePart = pkg.relOfType(workbookPart, "/rdRichValueStructure");
  const relPart = pkg.relOfType(workbookPart, "/richValueRel");
  if (!metadataPart || !richValuePart || !relPart) return () => null;
  const metadata = pkg.xml(metadataPart);
  const futureRichValues = childrenNamed(metadata, "futureMetadata").find((f) => f.attrs.name === "XLRICHVALUE");
  const richValueIndexByBlock = childrenNamed(futureRichValues, "bk").map((bk) => {
    const rvb = descendants(bk, "rvb")[0];
    return rvb ? Number(rvb.attrs.i) : null;
  });
  const valueBlocks = childrenNamed(child(metadata, "valueMetadata"), "bk").map((bk) => {
    const rc = child(bk, "rc");
    return rc ? Number(rc.attrs.v) : null;
  });
  const structures = childrenNamed(pkg.xml(structurePart), "s").map(
    (s) => childrenNamed(s, "k").findIndex((k) => k.attrs.n === "_rvRel:LocalImageIdentifier")
  );
  const richValues = childrenNamed(pkg.xml(richValuePart), "rv");
  const relIds = childrenNamed(pkg.xml(relPart), "rel").map((rel) => rel.attrs["r:id"]);
  const relTargets = pkg.rels(relPart);
  const cache = /* @__PURE__ */ new Map();
  return (vm) => {
    if (cache.has(vm)) return cache.get(vm);
    let url = null;
    const block = valueBlocks[vm - 1];
    const richValueIndex = block === null || block === void 0 ? null : richValueIndexByBlock[block];
    const richValue = richValueIndex === null || richValueIndex === void 0 ? null : richValues[richValueIndex];
    if (richValue) {
      const keyIndex = structures[Number(richValue.attrs.s || 0)];
      const value = childrenNamed(richValue, "v")[keyIndex >= 0 ? keyIndex : 0];
      const relId = relIds[Number(textContent(value))];
      const target = relTargets.get(relId)?.target;
      url = target ? pkg.dataUrl(target) : null;
    }
    cache.set(vm, url);
    return url;
  };
}
function readComments(pkg, sheetPart) {
  const comments = [];
  const part = pkg.relOfType(sheetPart, "/comments");
  for (const comment of descendants(pkg.xml(part), "comment")) {
    comments.push({ ref: comment.attrs.ref, text: textContent(child(comment, "text")) });
  }
  return comments;
}
function readPrintArea(workbook, sheetIndex, baseArea) {
  const definedName = descendants(workbook, "definedName").find(
    (d) => d.attrs.name === "_xlnm.Print_Area" && Number(d.attrs.localSheetId ?? -1) === sheetIndex
  );
  if (!definedName) return null;
  const first = textContent(definedName).split(",")[0];
  const reference = first.slice(first.lastIndexOf("!") + 1).replace(/\$/g, "");
  const [start, end = start] = reference.split(":");
  const columns = /^[A-Z]+$/i;
  const rows = /^\d+$/;
  if (columns.test(start) && columns.test(end)) {
    const firstCol = parseCellRef(`${start}1`).col;
    const lastCol = parseCellRef(`${end}1`).col;
    return { ...baseArea, firstCol: Math.min(firstCol, lastCol), lastCol: Math.max(firstCol, lastCol) };
  }
  if (rows.test(start) && rows.test(end)) {
    const firstRow = Number(start) - 1;
    const lastRow = Number(end) - 1;
    return { ...baseArea, firstRow: Math.min(firstRow, lastRow), lastRow: Math.max(firstRow, lastRow) };
  }
  return parseRange(`${start}:${end}`);
}
function readJxlsArea(comments) {
  for (const { ref, text } of comments) {
    const area = /jx:area\s*\(\s*lastCell\s*=\s*"([^"]+)"/.exec(text);
    if (!area) continue;
    const each = /jx:each\s*\(([^)]*)\)/.exec(text);
    const attr = (name) => each ? new RegExp(`${name}\\s*=\\s*"([^"]*)"`).exec(each[1])?.[1] : void 0;
    return {
      range: parseRange(`${ref}:${area[1]}`),
      each: each ? { items: attr("items"), var: attr("var") } : null
    };
  }
  return null;
}
function columnWidthPt(width, maxDigitWidth) {
  const px = Math.trunc((256 * width + Math.trunc(128 / maxDigitWidth)) / 256 * maxDigitWidth);
  return px * PX_TO_PT;
}
function cumulative(sizes) {
  const offsets = [0];
  for (const size of sizes) offsets.push(offsets[offsets.length - 1] + size);
  return offsets;
}
const round = (value) => Math.round(value * 100) / 100;
function readFloatingImages(pkg, sheetPart, colOffsets, rowOffsets, columnSize, rowSize) {
  const drawingPart = pkg.relOfType(sheetPart, "/drawing");
  const drawing = pkg.xml(drawingPart);
  if (!drawing) return [];
  const rels = pkg.rels(drawingPart);
  const colX = (col) => col < colOffsets.length ? colOffsets[col] : colOffsets[colOffsets.length - 1] + (col - colOffsets.length + 1) * columnSize;
  const rowY = (row) => row < rowOffsets.length ? rowOffsets[row] : rowOffsets[rowOffsets.length - 1] + (row - rowOffsets.length + 1) * rowSize;
  const point = (marker) => {
    const col = Number(textContent(child(marker, "col")));
    const row = Number(textContent(child(marker, "row")));
    const colOff = Number(textContent(child(marker, "colOff"))) / EMU_PER_PT;
    const rowOff = Number(textContent(child(marker, "rowOff"))) / EMU_PER_PT;
    return {
      x: colX(col) + Math.min(colOff, colX(col + 1) - colX(col)),
      y: rowY(row) + Math.min(rowOff, rowY(row + 1) - rowY(row))
    };
  };
  const images = [];
  for (const anchor of drawing.children) {
    const pic = child(anchor, "pic");
    if (!pic) continue;
    const properties = path(pic, "nvPicPr", "cNvPr");
    if (properties?.attrs.hidden === "1") continue;
    let from;
    let to;
    if (anchor.name === "twoCellAnchor") {
      from = point(child(anchor, "from"));
      to = point(child(anchor, "to"));
    } else {
      const ext = child(anchor, "ext");
      const cx = Number(ext?.attrs.cx || 0) / EMU_PER_PT;
      const cy = Number(ext?.attrs.cy || 0) / EMU_PER_PT;
      if (anchor.name === "oneCellAnchor") {
        from = point(child(anchor, "from"));
      } else {
        const pos = child(anchor, "pos");
        from = { x: Number(pos?.attrs.x || 0) / EMU_PER_PT, y: Number(pos?.attrs.y || 0) / EMU_PER_PT };
      }
      to = { x: from.x + cx, y: from.y + cy };
    }
    const blip = path(pic, "blipFill", "blip");
    const svgBlip = descendants(blip, "svgBlip")[0];
    const relId = svgBlip?.attrs["r:embed"] || blip?.attrs["r:embed"];
    const target = rels.get(relId)?.target;
    const src = target ? pkg.dataUrl(target) : null;
    if (!src) continue;
    images.push({
      name: properties?.attrs.name || "",
      description: properties?.attrs.descr || "",
      src,
      left: from.x,
      top: from.y,
      width: to.x - from.x,
      height: to.y - from.y
    });
  }
  return images;
}
function isSingleExpression(text) {
  if (typeof text !== "string") return false;
  const trimmed = text.trim();
  return trimmed.startsWith("${") && trimmed.endsWith("}") && trimmed.indexOf("${", 2) < 0;
}
function fontCss(font) {
  const parts = [
    `font-family: ${fontFamily(font.name)}`,
    `font-size: ${font.size}pt`,
    `font-weight: ${font.bold ? 700 : 400}`,
    `font-style: ${font.italic ? "italic" : "normal"}`
  ];
  if (font.color) parts.push(`color: ${font.color}`);
  const decorations = [font.underline && "underline", font.strike && "line-through"].filter(Boolean);
  if (decorations.length) parts.push(`text-decoration: ${decorations.join(" ")}`);
  return parts.join("; ");
}
const JUSTIFY = { left: "flex-start", center: "center", centerContinuous: "center", right: "flex-end", fill: "flex-start", justify: "flex-start", distributed: "center" };
const ALIGN = { top: "flex-start", center: "center", bottom: "flex-end", justify: "flex-start", distributed: "center" };
function blockCss(xf, isNumber) {
  let horizontal = xf.horizontal;
  if (horizontal === "general") horizontal = isNumber ? "right" : "left";
  const textAlign = horizontal === "centerContinuous" ? "center" : horizontal === "fill" ? "left" : horizontal;
  const parts = [
    fontCss(xf.font),
    `justify-content: ${JUSTIFY[horizontal] || "flex-start"}`,
    `align-items: ${ALIGN[xf.vertical] || "flex-end"}`,
    `text-align: ${textAlign}`,
    `white-space: ${xf.wrap ? "pre-wrap" : "pre"}`
  ];
  if (xf.fill) parts.push(`background-color: ${xf.fill}`);
  if (xf.indent) parts.push(`padding-${horizontal === "right" ? "right" : "left"}: ${xf.indent * 9}pt`);
  return parts.join("; ");
}
function textCss(xf) {
  const rotation = xf.rotation;
  if (!rotation) return "";
  if (rotation === 255) return "writing-mode: vertical-rl; text-orientation: upright";
  const degrees = rotation <= 90 ? -rotation : rotation - 90;
  return `display: inline-block; transform: rotate(${degrees}deg)`;
}
function buildLayout(buffer) {
  const pkg = new Package(Buffer.from(buffer));
  const workbookPart = resolveTarget("", [...pkg.rels("").values()].find((r) => r.type.endsWith("/officeDocument"))?.target || "xl/workbook.xml");
  const workbook = pkg.xml(workbookPart);
  const sheetIndex = 0;
  const firstSheet = descendants(workbook, "sheet")[sheetIndex];
  const sheetPart = pkg.rels(workbookPart).get(firstSheet?.attrs["r:id"])?.target;
  const sheet = pkg.xml(sheetPart);
  if (!sheet) throw new Error("No worksheet found in template");
  const themeColors = readTheme(pkg, workbookPart);
  const { fonts, xfs } = readStyles(pkg, workbookPart, themeColors);
  const sharedStrings = readSharedStrings(pkg, workbookPart);
  const cellImage = readCellImages(pkg, workbookPart);
  const comments = readComments(pkg, sheetPart);
  const jxls = readJxlsArea(comments);
  const dimension = parseRange(child(sheet, "dimension")?.attrs.ref || "A1");
  const area = readPrintArea(workbook, sheetIndex, jxls?.range || dimension) || jxls?.range || dimension;
  const defaultFont = fonts[0] || { size: 11 };
  const maxDigitWidth = Math.max(5, Math.round(7 * defaultFont.size / 11));
  const format = child(sheet, "sheetFormatPr")?.attrs || {};
  const defaultColumnChars = Number(format.defaultColWidth || Number(format.baseColWidth || 8) + 0.43);
  const defaultColumnPt = columnWidthPt(defaultColumnChars, maxDigitWidth);
  const defaultRowPt = Number(format.defaultRowHeight || 15);
  const columnWidths = [];
  const columnStyles = [];
  for (let c = 0; c <= area.lastCol; c++) columnWidths.push(defaultColumnPt);
  for (const col of childrenNamed(child(sheet, "cols"), "col")) {
    const min = Number(col.attrs.min) - 1;
    const max = Number(col.attrs.max) - 1;
    for (let c = min; c <= Math.min(max, area.lastCol); c++) {
      columnWidths[c] = col.attrs.hidden === "1" ? 0 : col.attrs.width !== void 0 ? columnWidthPt(Number(col.attrs.width), maxDigitWidth) : defaultColumnPt;
      if (col.attrs.style !== void 0) columnStyles[c] = Number(col.attrs.style);
    }
  }
  const rowHeights = [];
  const rowStyles = [];
  for (let r = 0; r <= area.lastRow; r++) rowHeights.push(defaultRowPt);
  const cells = /* @__PURE__ */ new Map();
  for (const row of childrenNamed(child(sheet, "sheetData"), "row")) {
    const r = Number(row.attrs.r) - 1;
    if (r <= area.lastRow) {
      if (row.attrs.hidden === "1") rowHeights[r] = 0;
      else if (row.attrs.ht !== void 0) rowHeights[r] = Number(row.attrs.ht);
      if (row.attrs.customFormat === "1" && row.attrs.s !== void 0) rowStyles[r] = Number(row.attrs.s);
    }
    for (const c of childrenNamed(row, "c")) {
      const ref = parseCellRef(c.attrs.r);
      if (!ref) continue;
      const type = c.attrs.t || "n";
      const raw = textContent(child(c, "v"));
      let text = "";
      if (type === "s") text = sharedStrings[Number(raw)] ?? "";
      else if (type === "inlineStr") text = textContent(child(c, "is"));
      else if (type === "b") text = raw === "1" ? "TRUE" : "FALSE";
      else if (type !== "e") text = raw;
      const image = c.attrs.vm !== void 0 ? cellImage(Number(c.attrs.vm)) : null;
      cells.set(`${ref.row},${ref.col}`, {
        style: c.attrs.s !== void 0 ? Number(c.attrs.s) : void 0,
        text,
        isNumber: type === "n" && raw !== "",
        image
      });
    }
  }
  const styleAt = (r, c) => {
    const cell = cells.get(`${r},${c}`);
    const index = cell?.style ?? rowStyles[r] ?? columnStyles[c] ?? 0;
    return xfs[index] || xfs[0];
  };
  const merges = childrenNamed(child(sheet, "mergeCells"), "mergeCell").map((m) => parseRange(m.attrs.ref)).filter((m) => m && m.firstRow <= area.lastRow && m.lastRow >= area.firstRow && m.firstCol <= area.lastCol && m.lastCol >= area.firstCol);
  const mergeAt = /* @__PURE__ */ new Map();
  for (const m of merges) {
    for (let r = m.firstRow; r <= m.lastRow; r++) {
      for (let c = m.firstCol; c <= m.lastCol; c++) mergeAt.set(`${r},${c}`, m);
    }
  }
  const areaColumnWidths = columnWidths.slice(area.firstCol, area.lastCol + 1);
  const areaRowHeights = rowHeights.slice(area.firstRow, area.lastRow + 1);
  const colX = cumulative(areaColumnWidths);
  const rowY = cumulative(areaRowHeights);
  const x = (c) => colX[c - area.firstCol];
  const y = (r) => rowY[r - area.firstRow];
  const blocks = [];
  const framed = [];
  for (let r = area.firstRow; r <= area.lastRow; r++) {
    for (let c = area.firstCol; c <= area.lastCol; c++) {
      const merge = mergeAt.get(`${r},${c}`);
      if (merge && (r !== Math.max(merge.firstRow, area.firstRow) || c !== Math.max(merge.firstCol, area.firstCol))) continue;
      const lastRow = merge ? Math.min(merge.lastRow, area.lastRow) : r;
      const lastCol = merge ? Math.min(merge.lastCol, area.lastCol) : c;
      const cell = cells.get(`${r},${c}`);
      const xf = styleAt(r, c);
      if (!cell?.text && !cell?.image && !xf.fill) continue;
      const block = {
        ref: toCellRef(r, c),
        range: merge ? `${toCellRef(r, c)}:${toCellRef(lastRow, lastCol)}` : toCellRef(r, c),
        left: round(x(c)),
        top: round(y(r)),
        width: round(x(lastCol + 1) - x(c)),
        height: round(y(lastRow + 1) - y(r)),
        text: cell?.image ? "" : cell?.text || "",
        image: cell?.image || null,
        css: blockCss(xf, cell?.isNumber),
        textCss: textCss(xf),
        // text that does not fit is reduced when the cell wraps or shrinks to fit
        fit: xf.wrap ? "wrap" : xf.shrink ? "shrink" : null,
        fontSize: xf.font.size
      };
      blocks.push(block);
      if (isSingleExpression(cell?.text)) {
        framed.push({ block, firstRow: r, firstCol: c, lastRow, lastCol, frame: {} });
      }
    }
  }
  const borderAt = (r, c, side) => {
    if (r < area.firstRow || r > area.lastRow || c < area.firstCol || c > area.lastCol) return null;
    return styleAt(r, c).border?.[side] || null;
  };
  const stronger = (a, b) => {
    if (!a) return b;
    if (!b) return a;
    return BORDER_STYLES[b.style].rank > BORDER_STYLES[a.style].rank ? b : a;
  };
  const sameMerge = (r1, c1, r2, c2) => {
    const m = mergeAt.get(`${r1},${c1}`);
    return Boolean(m) && m === mergeAt.get(`${r2},${c2}`);
  };
  const frameOwner = (orientation, line, index) => {
    for (const f of framed) {
      if (orientation === "v" && index >= f.firstRow && index <= f.lastRow) {
        if (line === f.firstCol) return { f, side: "left" };
        if (line === f.lastCol + 1) return { f, side: "right" };
      }
      if (orientation === "h" && index >= f.firstCol && index <= f.lastCol) {
        if (line === f.firstRow) return { f, side: "top" };
        if (line === f.lastRow + 1) return { f, side: "bottom" };
      }
    }
    return null;
  };
  const segments = [];
  const pushSegment = (orientation, border, start, end, at, owner) => {
    const { width: width2, css } = BORDER_STYLES[border.style];
    const frame = owner ? owner.f.block.range : void 0;
    if (owner) owner.f.frame[owner.side] = stronger(owner.f.frame[owner.side], border);
    const last = segments[segments.length - 1];
    if (last && last.orientation === orientation && last.at === at && last.end === start && last.style === css && last.color === border.color && last.thickness === width2 && last.frame === frame) {
      last.end = end;
      return;
    }
    segments.push({ orientation, at, start, end, style: css, color: border.color, thickness: width2, ...frame ? { frame } : {} });
  };
  for (let c = area.firstCol; c <= area.lastCol + 1; c++) {
    for (let r = area.firstRow; r <= area.lastRow; r++) {
      if (sameMerge(r, c - 1, r, c)) continue;
      const border = stronger(borderAt(r, c - 1, "right"), borderAt(r, c, "left"));
      if (border) pushSegment("v", border, round(y(r)), round(y(r + 1)), round(x(c)), frameOwner("v", c, r));
    }
  }
  for (let r = area.firstRow; r <= area.lastRow + 1; r++) {
    for (let c = area.firstCol; c <= area.lastCol; c++) {
      if (sameMerge(r - 1, c, r, c)) continue;
      const border = stronger(borderAt(r - 1, c, "bottom"), borderAt(r, c, "top"));
      if (border) pushSegment("h", border, round(x(c)), round(x(c + 1)), round(y(r)), frameOwner("h", r, c));
    }
  }
  for (const f of framed) {
    const sides = Object.entries(f.frame).filter(([, border]) => border);
    if (!sides.length) continue;
    f.block.frame = Object.fromEntries(
      sides.map(([side, border]) => [side, { thickness: BORDER_STYLES[border.style].width, style: BORDER_STYLES[border.style].css, color: border.color }])
    );
  }
  const allColumnWidths = [];
  for (let c = 0; c <= area.lastCol; c++) allColumnWidths.push(columnWidths[c]);
  const allRowHeights = [];
  for (let r = 0; r <= area.lastRow; r++) allRowHeights.push(rowHeights[r]);
  const sheetColX = cumulative(allColumnWidths);
  const sheetRowY = cumulative(allRowHeights);
  const images = readFloatingImages(pkg, sheetPart, sheetColX, sheetRowY, defaultColumnPt, defaultRowPt).map((image) => ({
    ...image,
    left: round(image.left - sheetColX[area.firstCol]),
    top: round(image.top - sheetRowY[area.firstRow]),
    width: round(image.width),
    height: round(image.height)
  }));
  const pageSetup = child(sheet, "pageSetup")?.attrs || {};
  const margins = child(sheet, "pageMargins")?.attrs || {};
  const printOptions = child(sheet, "printOptions")?.attrs || {};
  const [paperWidth, paperHeight] = PAPER_SIZES[Number(pageSetup.paperSize || 9)] || PAPER_SIZES[9];
  const landscape = pageSetup.orientation === "landscape";
  const pageWidthMm = landscape ? paperHeight : paperWidth;
  const pageHeightMm = landscape ? paperWidth : paperHeight;
  const marginsIn = {
    top: Number(margins.top ?? 0.75),
    right: Number(margins.right ?? 0.7),
    bottom: Number(margins.bottom ?? 0.75),
    left: Number(margins.left ?? 0.7)
  };
  const width = colX[colX.length - 1];
  const height = rowY[rowY.length - 1];
  let scale = Number(pageSetup.scale || 100) / 100;
  if (path(sheet, "sheetPr", "pageSetUpPr")?.attrs.fitToPage === "1") {
    const mmToPt = 72 / 25.4;
    const printableWidth = pageWidthMm * mmToPt - (marginsIn.left + marginsIn.right) * 72;
    const printableHeight = pageHeightMm * mmToPt - (marginsIn.top + marginsIn.bottom) * 72;
    const pagesWide = Number(pageSetup.fitToWidth ?? 1);
    const pagesTall = Number(pageSetup.fitToHeight ?? 1);
    scale = Math.min(
      1,
      pagesWide > 0 ? printableWidth * pagesWide / width : 1,
      pagesTall > 0 ? printableHeight * pagesTall / height : 1
    );
  }
  return {
    area: `${toCellRef(area.firstRow, area.firstCol)}:${toCellRef(area.lastRow, area.lastCol)}`,
    each: jxls?.each || null,
    width: round(width),
    height: round(height),
    columns: colX.map(round),
    rows: rowY.map(round),
    firstCol: area.firstCol,
    firstRow: area.firstRow,
    blocks,
    segments,
    images,
    page: {
      widthMm: pageWidthMm,
      heightMm: pageHeightMm,
      marginsIn,
      centerHorizontally: printOptions.horizontalCentered === "1" || printOptions.horizontalCentered === "true",
      centerVertically: printOptions.verticalCentered === "1" || printOptions.verticalCentered === "true",
      scale: Math.round(scale * 1e4) / 1e4
    }
  };
}
const STYLES = ["short", "medium", "long", "full"];
function toDate(value) {
  if (!value) return null;
  if (value instanceof Date) return Number.isNaN(value.getTime()) ? null : value;
  if (Array.isArray(value)) {
    const [year, month = 1, day = 1, hour = 0, minute = 0, second = 0] = value;
    return new Date(year, month - 1, day, hour, minute, second);
  }
  const date = new Date(value);
  return Number.isNaN(date.getTime()) ? null : date;
}
function toLocaleTag(language) {
  return String(language || "en").replace(/_/g, "-");
}
const empty = (value) => value === null || value === void 0 || value === "";
function makeFilters(locale) {
  const style = (value) => STYLES.includes(value) ? value : "short";
  return {
    upper: (value) => empty(value) ? "" : String(value).toLocaleUpperCase(locale),
    lower: (value) => empty(value) ? "" : String(value).toLocaleLowerCase(locale),
    date: (value, dateStyle) => {
      const date = toDate(value);
      return date ? new Intl.DateTimeFormat(locale, { dateStyle: style(dateStyle) }).format(date) : "";
    },
    time: (value, timeStyle) => {
      const date = toDate(value);
      return date ? new Intl.DateTimeFormat(locale, { timeStyle: style(timeStyle) }).format(date) : "";
    },
    number: (value, decimals) => {
      if (empty(value) || Number.isNaN(Number(value))) return empty(value) ? "" : String(value);
      const digits = decimals === void 0 ? void 0 : Math.max(0, Math.min(10, Number(decimals) || 0));
      return new Intl.NumberFormat(locale, digits === void 0 ? {} : { minimumFractionDigits: digits, maximumFractionDigits: digits }).format(Number(value));
    }
  };
}
const byLocale = /* @__PURE__ */ new Map();
function compile(expression, locale) {
  let entry = byLocale.get(locale);
  if (!entry) {
    entry = { filters: makeFilters(locale), compiled: /* @__PURE__ */ new Map() };
    byLocale.set(locale, entry);
  }
  let fn = entry.compiled.get(expression);
  if (!fn) {
    fn = expressions.compile(expression, { filters: entry.filters });
    entry.compiled.set(expression, fn);
  }
  return fn;
}
function toText(value) {
  if (value === null || value === void 0) return "";
  return String(value);
}
function splitTemplate(text) {
  const parts = [];
  let pos = 0;
  while (pos < text.length) {
    const start = text.indexOf("${", pos);
    if (start < 0) break;
    let i = start + 2;
    let depth = 1;
    let quote = null;
    for (; i < text.length && depth > 0; i++) {
      const ch = text[i];
      if (quote) {
        if (ch === "\\") i++;
        else if (ch === quote) quote = null;
      } else if (ch === '"' || ch === "'") quote = ch;
      else if (ch === "{") depth++;
      else if (ch === "}") depth--;
    }
    if (depth > 0) break;
    if (start > pos) parts.push({ text: text.slice(pos, start) });
    parts.push({ expression: text.slice(start + 2, i - 1) });
    pos = i;
  }
  if (pos < text.length) parts.push({ text: text.slice(pos) });
  return parts;
}
function hasExpression(text) {
  return typeof text === "string" && text.includes("${");
}
function evaluateTemplate(text, variables, locale = "en") {
  const values = [];
  const errors = [];
  const output = splitTemplate(text).map((part) => {
    if (part.expression === void 0) return part.text;
    try {
      const value = compile(part.expression, locale)(variables);
      values.push(value);
      return toText(value);
    } catch (err) {
      errors.push(`\${${part.expression}}: ${String(err.message).split("\n")[0]}`);
      values.push(void 0);
      return "";
    }
  }).join("");
  return { text: output, values, errors };
}
class ImageValue {
  constructor(url) {
    this.url = url || null;
  }
  toString() {
    return "";
  }
}
function formatMessage(pattern, ...args) {
  return String(pattern).replace(/\{(\d+)\}/g, (match, index) => args[Number(index)] ?? "");
}
function fixFirstName(firstName, locale) {
  if (new RegExp("^\\p{Lu}{2}$", "u").test(firstName)) return firstName;
  return firstName.split(/\s+/).map((spacePart, index) => {
    if (index > 0 && /^(II|III|IV)$/i.test(spacePart)) return spacePart.toUpperCase();
    return spacePart.split("-").map((part) => {
      if (!part) return part;
      const [first, ...rest] = Array.from(part);
      let remainder = rest.join("");
      if (part === part.toLocaleUpperCase(locale)) remainder = remainder.toLocaleLowerCase(locale);
      return first.toLocaleUpperCase(locale) + remainder;
    }).join("-");
  }).join(" ");
}
function personNames(person, translate, locale) {
  const lastName = (person.lastName || "").trim();
  const firstName = (person.firstName || "").trim();
  const upperLastName = lastName.toLocaleUpperCase(locale);
  const fixedFirstName = fixFirstName(firstName, locale);
  const join2 = (key, last, first) => last && first ? formatMessage(translate(key), last, first) : last || first;
  return {
    fullName: person.fullName || join2("FullNameFormat", upperLastName, firstName),
    fixedName: join2("AbbreviatedNameFormat", upperLastName, fixedFirstName)
  };
}
function withImages(person, pictureId, flagName) {
  let picture;
  let flag;
  return Object.defineProperties(person, {
    picture: {
      get: () => picture ??= new ImageValue(pictureId ? getPictureUrl$1({ athleteId: String(pictureId) }) : null),
      enumerable: true
    },
    flag: {
      get: () => flag ??= new ImageValue(flagName ? getFlagUrl$1({ teamName: String(flagName) }) : null),
      enumerable: true
    }
  });
}
function sessionValue(session, locale) {
  const start = toDate(session?.competitionTime);
  const name = session?.name || "";
  return {
    ...session || {},
    name,
    description: session?.description || "",
    platform: session?.platformName || "",
    localizedStartDay: start ? new Intl.DateTimeFormat(locale, { dateStyle: "short" }).format(start) : "",
    localizedStartHour: start ? new Intl.DateTimeFormat(locale, { timeStyle: "short" }).format(start) : "",
    toString: () => name
  };
}
function buildCredentialContext(database, translations, language) {
  const locale = toLocaleTag(language);
  const translate = (key) => translations?.[key] ?? key;
  const teamNames = new Map((database.teams || []).map((team) => [team.id, team.name]));
  const teamName = (team) => typeof team === "number" ? teamNames.get(team) || "" : team || "";
  const sessions = new Map((database.sessions || []).map((session) => [session.name, sessionValue(session, locale)]));
  const noSession = sessionValue(null, locale);
  const athletes = (database.athletes || []).map((athlete) => {
    const person = {
      ...athlete,
      ...personNames(athlete, translate, locale),
      team: teamName(athlete.team),
      membershipId: athlete.membership || "",
      group: sessions.get(athlete.sessionName || athlete.group) || noSession
    };
    return withImages(person, person.membershipId, person.team);
  });
  const coaches = (database.coaches || []).map((coach) => {
    const person = {
      ...coach,
      ...personNames(coach, translate, locale),
      team: teamName(coach.team),
      membershipId: coach.membershipId || coach.membership || ""
    };
    return withImages(person, person.membershipId, person.team);
  });
  const tos = (database.technicalOfficials || []).map((official) => {
    const person = {
      ...official,
      ...personNames(official, translate, locale),
      translatedRole: official.accreditationRole ? translate(`AccreditationRole.${official.accreditationRole}`) : ""
    };
    return withImages(person, person.federationId, person.federation);
  });
  return {
    lists: { athletes, coaches, tos },
    variables: {
      competition: { ...database.competition || {} },
      t: translate,
      logo: (name) => new ImageValue(name ? getLogoUrl({ teamName: String(name) }) : null)
    }
  };
}
const XLSX_TYPE = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";
const SECTIONS = [
  {
    list: "athletes",
    variable: "athlete",
    print: "printAthletes",
    template: "athletesTemplate",
    defaultTemplate: "Athletes_A4.xlsx",
    filters: {
      athletesName: personNameValues,
      athletesTeam: { value: (p) => p.team },
      athletesSession: { value: (p) => p.group?.name }
    }
  },
  {
    list: "coaches",
    variable: "coach",
    print: "printCoaches",
    template: "coachesTemplate",
    defaultTemplate: "Coaches_A4.xlsx",
    filters: {
      coachesName: personNameValues,
      coachesTeam: { value: (p) => p.team }
    }
  },
  {
    list: "tos",
    variable: "to",
    print: "printOfficials",
    template: "officialsTemplate",
    defaultTemplate: "TOs_A4.xlsx",
    filters: {
      officialsName: personNameValues,
      officialsFederation: { value: (p) => p.federation }
    }
  }
];
const TEMPLATE_OPTIONS = SECTIONS.map((section) => section.template);
const layoutCache = /* @__PURE__ */ new Map();
function getLayout(instance, name) {
  const file = templateFile(instance, name);
  if (!file) throw new Error("template not found");
  const { mtimeMs } = statSync(file);
  const cached = layoutCache.get(file);
  if (cached && cached.mtimeMs === mtimeMs) return cached.layout;
  const layout = buildLayout(readFileSync(file));
  layoutCache.set(file, { mtimeMs, layout });
  return layout;
}
function templateName(instance, option, fallback) {
  const base = path$1.basename(String(option || ""));
  const name = /\.xlsx$/i.test(base) ? base : `${base}.xlsx`;
  const available = listTemplates(instance);
  if (available.includes(name)) return name;
  return available.includes(fallback) ? fallback : available[0];
}
function filterChoices(options) {
  const database = competitionHub.getDatabaseState();
  if (!database?.competition) return {};
  const language = options.language || "en";
  const { lists } = buildCredentialContext(database, competitionHub.getTranslations({ locale: language }), language);
  const distinct = (people, value) => [...new Set(people.map(value).filter((item) => item !== null && item !== void 0 && item !== ""))];
  const alphabetical = (values) => values.sort((a, b) => String(a).localeCompare(String(b))).map((value) => ({ value, label: value }));
  const start = (session) => toDate(session?.competitionTime)?.getTime() ?? Number.MAX_SAFE_INTEGER;
  const sessions = new Map(lists.athletes.filter((p) => p.group?.name).map((p) => [p.group.name, p.group]));
  const sessionChoices = [...sessions.values()].sort((a, b) => start(a) - start(b) || a.name.localeCompare(b.name)).map((session) => ({
    value: session.name,
    label: session.description && session.description !== session.name ? `${session.name} — ${session.description}` : session.name
  }));
  return {
    athletesTeam: alphabetical(distinct(lists.athletes, (p) => p.team)),
    athletesSession: sessionChoices,
    coachesTeam: alphabetical(distinct(lists.coaches, (p) => p.team)),
    officialsFederation: alphabetical(distinct(lists.tos, (p) => p.federation))
  };
}
const isTrue = (value) => value === true || value === "true";
const isFalse = (value) => value === false || value === "false";
function normalize(text) {
  return String(text ?? "").normalize("NFD").replace(new RegExp("\\p{Diacritic}", "gu"), "").toLowerCase().trim();
}
function personNameValues(person) {
  return [person.firstName, person.lastName, person.fullName, person.fixedName];
}
function sectionFilter(section, options) {
  const tests = Object.entries(section.filters).map(([key, filter]) => {
    if (typeof filter === "function") {
      const text = normalize(options[key]);
      return text && ((person) => filter(person).some((value) => value !== null && value !== void 0 && normalize(value).includes(text)));
    }
    const checked = new Set(String(options[key] ?? "").split(",").filter((item) => item !== ""));
    return checked.size > 0 && ((person) => checked.has(String(filter.value(person) ?? "")));
  }).filter(Boolean);
  return (person) => tests.every((test) => test(person));
}
function fillBadge(blocks, variables, locale) {
  const values = {};
  const errors = [];
  for (const block of blocks) {
    const result = evaluateTemplate(block.text, variables, locale);
    errors.push(...result.errors.map((error) => `${block.range} ${error}`));
    const single = splitTemplate(block.text).length === 1 && result.values[0] instanceof ImageValue;
    values[block.range] = single ? { text: "", image: result.values[0].url, isPicture: true } : { text: result.text, image: null, isPicture: false };
  }
  return { values, errors };
}
function getCredentials(instance, options) {
  const language = options.language || options.lang || "en";
  const common = {
    showGrid: isTrue(options.showGrid),
    cutMarks: isTrue(options.cutMarks),
    pageLayout: options.pageLayout
  };
  const database = competitionHub.getDatabaseState();
  if (!database?.competition) {
    return { status: "no_data", message: waitingMessage(language), ...common, layouts: [], badges: [] };
  }
  if (listTemplates(instance).length === 0) {
    return { status: "error", message: translatedText(messageText("NoTemplate", instance.filesFolder), language), ...common, layouts: [], badges: [] };
  }
  const translations = competitionHub.getTranslations({ locale: language });
  const { lists, variables } = buildCredentialContext(database, translations, language);
  const locale = toLocaleTag(language);
  const layouts = [];
  const badges = [];
  const sections = [];
  const errors = /* @__PURE__ */ new Set();
  for (const section of SECTIONS.filter((s) => isTrue(options[s.print]))) {
    const template = templateName(instance, options[section.template], section.defaultTemplate);
    let layout;
    try {
      layout = getLayout(instance, template);
    } catch (err) {
      console.error(`[Credentials] Cannot build layout for ${template}:`, err);
      errors.add(`${template}: ${err.message}`);
      continue;
    }
    const layoutIndex = layouts.push(layout) - 1;
    const variableName = layout.each?.var || section.variable;
    const expressionBlocks = layout.blocks.filter((block) => hasExpression(block.text));
    const people = (lists[section.list] || []).filter(sectionFilter(section, options));
    for (const [index, person] of people.entries()) {
      const filled = fillBadge(expressionBlocks, { ...variables, [variableName]: person }, locale);
      filled.errors.forEach((error) => errors.add(`${template} ${error}`));
      badges.push({ key: `${section.list}-${person.key ?? person.id ?? index}`, layout: layoutIndex, values: filled.values });
    }
    sections.push({ list: section.list, template, selected: people.length });
  }
  return {
    status: "ready",
    message: badges.length ? "" : translatedText(messageText("NoBadges"), language),
    ...common,
    background: isFalse(options.includeBackground) ? null : backgroundAddress(instance),
    layouts,
    sections,
    badges,
    errors: [...errors]
  };
}
function backgroundAddress(instance) {
  const background = backgroundOf(instance);
  return background && `data:${background.type};base64,${background.content.toString("base64")}`;
}
function backgroundUploads(instance) {
  const background = backgroundOf(instance);
  return {
    background: { url: backgroundAddress(instance), status: background?.name || "None", canDownload: Boolean(background), canUpload: true }
  };
}
function openWithDefaultApplication(file) {
  const [command, args] = process.platform === "darwin" ? ["open", [file]] : process.platform === "win32" ? ["cmd", ["/c", "start", "", file]] : ["xdg-open", [file]];
  return new Promise((resolve2, reject) => {
    const child2 = spawn(command, args, { detached: true, stdio: "ignore" });
    child2.once("error", reject);
    child2.once("spawn", () => {
      child2.unref();
      resolve2();
    });
  });
}
function selectedTemplateOption(options) {
  return TEMPLATE_OPTIONS.includes(options.templateOption) ? options.templateOption : TEMPLATE_OPTIONS[0];
}
async function handleAction$1({ action, options = {}, instance }) {
  const selected = () => templateName(instance, options[selectedTemplateOption(options)]);
  switch (action) {
    case "listChoices":
      return { success: true, optionChoices: filterChoices(options) };
    case "downloadTemplate": {
      const template = selected();
      const file = templateFile(instance, template);
      if (!file) return { success: false, message: messageText("NoTemplateToDownload") };
      return { success: true, binary: true, buffer: readFileSync(file).toString("base64"), contentType: XLSX_TYPE, filename: template };
    }
    case "listUploads":
      return { success: true, uploads: backgroundUploads(instance) };
    case "downloadUpload": {
      const background = backgroundOf(instance);
      if (!background) return { success: false, message: messageText("NoBackground") };
      return { success: true, binary: true, buffer: background.content.toString("base64"), contentType: background.type, filename: background.name };
    }
    case "uploadFile": {
      const { fileName, fileContent, overwrite } = options;
      const result = savePluginFile({
        instance,
        fileName,
        content: Buffer.from(String(fileContent || ""), "base64"),
        overwrite,
        accept: Object.keys(BACKGROUND_TYPES).join(","),
        saveAs: "background"
      });
      return result.success ? { ...result, message: messageText("BackgroundUsed", fileName), uploads: backgroundUploads(instance) } : result;
    }
    case "openTemplate": {
      if (process.env.DOCKER || process.env.FLY_APP_NAME) {
        return { success: false, message: messageText("OpenElsewhere") };
      }
      const file = templateFile(instance, selected());
      if (!file) return { success: false, message: messageText("NoTemplateToOpen") };
      try {
        await openWithDefaultApplication(file);
      } catch (err) {
        return { success: false, message: messageText("NotOpened", file, err.message) };
      }
      return { success: true, message: messageText("Opened", file) };
    }
    default:
      return { success: false, error: "unknown_action", message: `Unknown action "${action}"` };
  }
}
function checkUpload({ fileName, content }) {
  try {
    buildLayout(content);
    return null;
  } catch (error) {
    return messageText("BadTemplate", fileName, error.message);
  }
}
function getScoreboardData$a(_fopName, options = {}, { instance }) {
  return getCredentials(instance, options);
}
const __vite_glob_1_4 = /* @__PURE__ */ Object.freeze(/* @__PURE__ */ Object.defineProperty({
  __proto__: null,
  checkUpload,
  getScoreboardData: getScoreboardData$a,
  handleAction: handleAction$1
}, Symbol.toStringTag, { value: "Module" }));
const state = globalThis.__trackerCacheEpoch ??= { epoch: 0, caches: /* @__PURE__ */ new Set() };
function registerCache(cacheMap) {
  state.caches.add(cacheMap);
}
function bumpCacheEpoch() {
  state.epoch += 1;
  let totalCleared = 0;
  for (const cache of state.caches) {
    totalCleared += cache.size;
    cache.clear();
  }
  if (totalCleared > 0) {
    console.log(`[CacheEpoch] Cleared ${totalCleared} entries from ${state.caches.size} caches`);
  }
  return state.epoch;
}
const medalCountCache = /* @__PURE__ */ new Map();
registerCache(medalCountCache);
function clearCache() {
  medalCountCache.clear();
}
function formatProductionTimestamp$1() {
  const now = /* @__PURE__ */ new Date();
  const date = [
    now.getFullYear(),
    String(now.getMonth() + 1).padStart(2, "0"),
    String(now.getDate()).padStart(2, "0")
  ].join("-");
  const time = String(now.getHours()).padStart(2, "0") + "h" + String(now.getMinutes()).padStart(2, "0");
  return `${date} ${time}`;
}
function medalPlaces(ageGroup) {
  const medals = ageGroup?.medals;
  if (medals === false) return 0;
  if (typeof medals === "number") return Math.max(0, Math.min(3, medals));
  return 3;
}
function buildCategoryLookup(ageGroups = []) {
  const byCode = /* @__PURE__ */ new Map();
  const ageGroupCodes = [];
  ageGroups.forEach((ageGroup) => {
    if (ageGroup?.active === false) return;
    if (ageGroup.code) ageGroupCodes.push({ code: String(ageGroup.code), ageGroup });
    (ageGroup.categories || []).forEach((category) => {
      const entry = { ageGroup, category };
      const keys = [category.code, category.categoryCode];
      if (ageGroup.code && category.gender && category.maximumWeight != null) {
        keys.push(`${ageGroup.code}_${category.gender}${category.maximumWeight}`);
      }
      keys.forEach((key) => {
        if (key && !byCode.has(String(key))) byCode.set(String(key), entry);
      });
    });
  });
  ageGroupCodes.sort((a, b) => b.code.length - a.code.length);
  return { byCode, ageGroupCodes };
}
function resolveCategory(catCode, lookup) {
  if (!catCode) return null;
  const code = String(catCode);
  const direct = lookup.byCode.get(code);
  if (direct) return direct;
  const prefixMatch = lookup.ageGroupCodes.find((entry) => code.startsWith(`${entry.code}_`));
  if (prefixMatch) return { ageGroup: prefixMatch.ageGroup, category: null };
  return null;
}
function categoryDisplayName(catCode, category) {
  const name = category?.categoryName || category?.name;
  if (name) return formatCategoryDisplay(name);
  return String(catCode || "").replace(/_/g, " ");
}
function getScoreboardData$9(fopName = "*", options = {}) {
  const databaseState = competitionHub.getDatabaseState();
  const language = options.lang || options.language || "en";
  const translations = competitionHub.getTranslations({ locale: language }) || {};
  const labels = buildLabels$1(translations);
  const translationsChecksum = competitionHub.lastTranslationsChecksum || "none";
  const cacheKey = buildCacheKey({ includeFop: false, opts: options }) + `-v2-txcs:${translationsChecksum.substring(0, 8)}`;
  if (medalCountCache.has(cacheKey)) {
    return { ...medalCountCache.get(cacheKey), productionTimestamp: formatProductionTimestamp$1() };
  }
  if (!databaseState || !databaseState.competition) {
    return {
      status: "no_data",
      header: {},
      sessions: [],
      labels,
      productionTimestamp: formatProductionTimestamp$1()
    };
  }
  const competition = databaseState.competition;
  const medalLiftsFor = buildMedalLiftsResolver(databaseState);
  const liftLabels = (lifts) => [
    lifts.snatch ? labels.snatch : null,
    lifts.cleanJerk ? labels.cleanJerk : null,
    lifts.total ? labels.total : null
  ].filter(Boolean);
  const dbSessions = databaseState.sessions || [];
  const sortedSessions = [...dbSessions].sort((a, b) => {
    const timeCompare = compareIsoDateTimes(a.competitionTime, b.competitionTime);
    if (timeCompare !== 0) return timeCompare;
    return (a.name || "").localeCompare(b.name || "", void 0, { numeric: true, sensitivity: "base" });
  });
  const sessionOrder = /* @__PURE__ */ new Map();
  sortedSessions.forEach((session, index) => sessionOrder.set(session.name, index));
  const lookup = buildCategoryLookup(databaseState.ageGroups);
  const categories = /* @__PURE__ */ new Map();
  let unassignedAthletes = 0;
  (databaseState.athletes || []).forEach((athlete) => {
    if (athlete.eligibleForIndividualRanking === false) return;
    const sessionName = athlete.sessionName || athlete.group || null;
    if (!sessionName) {
      unassignedAthletes += 1;
      return;
    }
    let participations = athlete.participations;
    if (!participations || participations.length === 0) {
      if (!athlete.categoryCode) return;
      participations = [{ categoryCode: athlete.categoryCode }];
    }
    participations.forEach((participation) => {
      const catCode = participation.categoryCode || athlete.categoryCode;
      if (!catCode) return;
      const resolved = resolveCategory(catCode, lookup);
      if (!resolved) return;
      const places = medalPlaces(resolved.ageGroup);
      if (places === 0) return;
      let entry = categories.get(String(catCode));
      if (!entry) {
        const championshipName = resolved.ageGroup.championshipName || resolved.ageGroup.code || "";
        const lifts = liftLabels(medalLiftsFor(championshipName));
        entry = {
          championshipName,
          lifts,
          code: String(catCode),
          name: categoryDisplayName(catCode, resolved.category),
          ageGroup: resolved.ageGroup.championshipName || resolved.ageGroup.code || "",
          gender: resolved.category?.gender || resolved.ageGroup.gender || "",
          places,
          athleteCount: 0,
          sessionNames: /* @__PURE__ */ new Set()
        };
        categories.set(String(catCode), entry);
      }
      entry.athleteCount += 1;
      entry.sessionNames.add(sessionName);
    });
  });
  const bySession = /* @__PURE__ */ new Map();
  sortedSessions.forEach((session) => bySession.set(session.name, []));
  categories.forEach((entry) => {
    const sessionNames = Array.from(entry.sessionNames);
    const awardSession = sessionNames.reduce((latest, name) => {
      if (latest === null) return name;
      const latestIndex = sessionOrder.has(latest) ? sessionOrder.get(latest) : Number.MAX_SAFE_INTEGER;
      const candidateIndex = sessionOrder.has(name) ? sessionOrder.get(name) : Number.MAX_SAFE_INTEGER;
      return candidateIndex > latestIndex ? name : latest;
    }, null);
    const awarded = Math.min(entry.athleteCount, entry.places);
    const row = {
      code: entry.code,
      name: entry.name,
      ageGroup: entry.ageGroup,
      gender: entry.gender,
      athleteCount: entry.athleteCount,
      gold: (awarded >= 1 ? 1 : 0) * entry.lifts.length,
      silver: (awarded >= 2 ? 1 : 0) * entry.lifts.length,
      bronze: (awarded >= 3 ? 1 : 0) * entry.lifts.length,
      spansSessions: sessionNames.length > 1,
      sessionNames: sessionNames.sort((a, b) => (sessionOrder.get(a) ?? 0) - (sessionOrder.get(b) ?? 0))
    };
    if (!bySession.has(awardSession)) bySession.set(awardSession, []);
    bySession.get(awardSession).push(row);
  });
  const sessionsById = new Map(sortedSessions.map((session) => [session.name, session]));
  const platformNames = /* @__PURE__ */ new Set();
  const sessions = [];
  bySession.forEach((rows, sessionName) => {
    const session = sessionsById.get(sessionName) || {};
    platformNames.add(session.platformName || "");
    rows.sort((a, b) => {
      const ageCompare = (a.ageGroup || "").localeCompare(b.ageGroup || "");
      if (ageCompare !== 0) return ageCompare;
      const genderCompare = (a.gender || "").localeCompare(b.gender || "");
      if (genderCompare !== 0) return genderCompare;
      return a.name.localeCompare(b.name, void 0, { numeric: true, sensitivity: "base" });
    });
    const totals = rows.reduce(
      (acc, row) => ({
        categories: acc.categories + 1,
        gold: acc.gold + row.gold,
        silver: acc.silver + row.silver,
        bronze: acc.bronze + row.bronze
      }),
      { categories: 0, gold: 0, silver: 0, bronze: 0 }
    );
    sessions.push({
      id: `session-${sessionName}`,
      name: sessionName,
      description: session.description || "",
      platform: session.platformName || "",
      date: formatIsoDate(session.competitionTime),
      time: formatIsoTime(session.competitionTime),
      order: sessionOrder.has(sessionName) ? sessionOrder.get(sessionName) : Number.MAX_SAFE_INTEGER,
      categories: rows,
      totals
    });
  });
  sessions.sort((a, b) => {
    if (a.order !== b.order) return a.order - b.order;
    return a.name.localeCompare(b.name, void 0, { numeric: true, sensitivity: "base" });
  });
  const grandTotal = sessions.reduce(
    (acc, session) => ({
      categories: acc.categories + session.totals.categories,
      gold: acc.gold + session.totals.gold,
      silver: acc.silver + session.totals.silver,
      bronze: acc.bronze + session.totals.bronze
    }),
    { categories: 0, gold: 0, silver: 0, bronze: 0 }
  );
  grandTotal.medals = grandTotal.gold + grandTotal.silver + grandTotal.bronze;
  const liftsByChampionship = /* @__PURE__ */ new Map();
  categories.forEach((entry) => {
    if (!liftsByChampionship.has(entry.championshipName)) {
      liftsByChampionship.set(entry.championshipName, entry.lifts.join(" / "));
    }
  });
  const distinctLifts = new Set(liftsByChampionship.values());
  const medalLifts = distinctLifts.size <= 1 ? Array.from(distinctLifts) : Array.from(liftsByChampionship, ([name, lifts]) => name ? `${name}: ${lifts}` : lifts);
  const competitionName = competition.competitionName || "";
  const result = {
    status: sessions.length > 0 ? "ready" : "no_sessions",
    header: {
      competitionName,
      locationLine: buildLocationLine(competition),
      title: labels.title,
      fileTitle: competitionName ? `${labels.title} - ${competitionName}` : labels.title
    },
    sessions,
    grandTotal,
    medalLifts,
    unassignedAthletes,
    hasMultiplePlatforms: platformNames.size > 1,
    labels
  };
  medalCountCache.set(cacheKey, result);
  if (medalCountCache.size > 3) {
    medalCountCache.delete(medalCountCache.keys().next().value);
  }
  return { ...result, productionTimestamp: formatProductionTimestamp$1() };
}
function buildLocationLine(competition) {
  const parts = [];
  if (competition.competitionSite) parts.push(competition.competitionSite);
  if (competition.competitionCity) parts.push(competition.competitionCity);
  const startDate = formatIsoDate(competition.competitionDate);
  const endDate = formatIsoDate(competition.competitionEndDate);
  if (startDate && endDate && startDate !== endDate) {
    parts.push(`${startDate} - ${endDate}`);
  } else if (startDate) {
    parts.push(startDate);
  }
  return parts.filter((part) => part).join(", ");
}
function label(translations, key) {
  return translations[key] || key;
}
function buildLabels$1(translations) {
  return {
    title: label(translations, "Results.Medals"),
    session: label(translations, "Session"),
    description: label(translations, "Group.Description"),
    platform: label(translations, "Platform"),
    category: label(translations, "Results.Category"),
    ageGroup: label(translations, "Results.RecordAgeGroup"),
    athletes: label(translations, "Athletes"),
    gold: label(translations, "Medal.Gold"),
    silver: label(translations, "Medal.Silver"),
    bronze: label(translations, "Medal.Bronze"),
    medals: label(translations, "Results.Medals"),
    snatch: label(translations, "Results.Snatch"),
    cleanJerk: label(translations, "Results.Clean_and_Jerk"),
    total: label(translations, "Results.Total"),
    summary: label(translations, "Books.Statistics"),
    categories: label(translations, "Preparation_Categories"),
    waitingForData: label(translations, "Tracker.WaitingForData")
  };
}
const __vite_glob_1_5 = /* @__PURE__ */ Object.freeze(/* @__PURE__ */ Object.defineProperty({
  __proto__: null,
  clearCache,
  getScoreboardData: getScoreboardData$9
}, Symbol.toStringTag, { value: "Module" }));
const TEXTS$3 = {
  "Tracker.RefereeAssignments.TechnicalControllers": "Technical Controllers",
  "Tracker.RefereeAssignments.NoSessions": "There are no sessions in this competition"
};
const refereeAssignmentsCache = /* @__PURE__ */ new Map();
registerCache(refereeAssignmentsCache);
function formatProductionTimestamp() {
  const now = /* @__PURE__ */ new Date();
  const date = [
    now.getFullYear(),
    String(now.getMonth() + 1).padStart(2, "0"),
    String(now.getDate()).padStart(2, "0")
  ].join("-");
  const time = String(now.getHours()).padStart(2, "0") + "h" + String(now.getMinutes()).padStart(2, "0");
  return `${date} ${time}`;
}
function getScoreboardData$8(fopName = "A", options = {}) {
  const databaseState = competitionHub.getDatabaseState();
  const language = options.lang || options.language || "en";
  const translations = competitionHub.getTranslations({ locale: language });
  const translationsChecksum = competitionHub.lastTranslationsChecksum || "none";
  const cacheKey = buildCacheKey({ includeFop: false, opts: options }) + `-txcs:${translationsChecksum.substring(0, 8)}`;
  if (refereeAssignmentsCache.has(cacheKey)) {
    return { ...refereeAssignmentsCache.get(cacheKey), productionTimestamp: formatProductionTimestamp() };
  }
  if (!databaseState || !databaseState.competition) {
    return {
      status: "no_data",
      message: waitingMessage(language),
      days: [],
      header: {},
      productionTimestamp: formatProductionTimestamp()
    };
  }
  let sessions = databaseState.sessions || [];
  if (sessions.length === 0 && databaseState.athletes) {
    const groupMap = /* @__PURE__ */ new Map();
    databaseState.athletes.forEach((athlete) => {
      if (athlete.group && !groupMap.has(athlete.group)) {
        groupMap.set(athlete.group, { name: athlete.group, description: athlete.group });
      }
    });
    sessions = Array.from(groupMap.values());
  }
  if (sessions.length === 0) {
    const competition2 = databaseState.competition;
    const result2 = {
      status: "ready",
      header: {
        competitionName: competition2.competitionName || "Competition",
        fileTitle: `Referee Assignments - ${competition2.competitionName || "Competition"}`,
        locationLine: "",
        title: translations["OfficialAssignments"] || `!${language}:OfficialAssignments`
      },
      days: [],
      totalSessions: 0,
      labels: buildLabels(translations, language)
    };
    refereeAssignmentsCache.set(cacheKey, result2);
    return { ...result2, productionTimestamp: formatProductionTimestamp() };
  }
  const sortedSessions = [...sessions].sort((a, b) => {
    const timeCompare = compareIsoDateTimes(a.competitionTime, b.competitionTime);
    if (timeCompare !== 0) return timeCompare;
    return (a.name || "").localeCompare(b.name || "", void 0, { numeric: true, sensitivity: "base" });
  });
  const competition = databaseState.competition;
  function buildLocationLine2() {
    const parts = [];
    if (competition.competitionSite) parts.push(competition.competitionSite);
    if (competition.competitionCity) parts.push(competition.competitionCity);
    const startDate = competition.competitionDate ? formatIsoDate(competition.competitionDate) : "";
    const endDate = competition.competitionEndDate ? formatIsoDate(competition.competitionEndDate) : "";
    if (startDate && endDate) {
      parts.push(`${startDate} - ${endDate}`);
    } else if (startDate) {
      parts.push(startDate);
    }
    return parts.filter((p) => p).join(", ");
  }
  function formatNames(value) {
    if (!value || value.trim() === "") {
      return null;
    }
    const trimmed = value.trim();
    const names = trimmed.split(/\s+(?:et|and)\s+/i).map((n) => n.trim()).filter((n) => n.length > 0);
    return {
      raw: trimmed,
      split: names.length > 1 ? names : []
    };
  }
  const sessionColumns = sortedSessions.map((session, idx) => {
    const sessionAthletes = (databaseState.athletes || []).filter((a) => a.group === session.name);
    return {
      id: `session-${idx}`,
      name: session.name,
      displayName: session.description || session.name,
      platformName: session.platformName || "",
      weighInTime: session.weighInTime ? formatIsoTime(session.weighInTime) : "",
      competitionTime: session.competitionTime ? formatIsoTime(session.competitionTime) : "",
      competitionDay: session.competitionTime ? formatIsoDate(session.competitionTime) : "",
      athleteCount: sessionAthletes.length,
      officials: {
        weighIn1: formatNames(session.weighIn1),
        weighIn2: formatNames(session.weighIn2),
        announcer: formatNames(session.announcer),
        marshall: formatNames(session.marshall),
        marshal2: formatNames(session.marshal2),
        technicalController: formatNames(session.technicalController),
        technicalController2: formatNames(session.technicalController2),
        technicalController3: formatNames(session.technicalController3),
        timeKeeper: formatNames(session.timeKeeper),
        referee1: formatNames(session.referee1),
        referee2: formatNames(session.referee2),
        referee3: formatNames(session.referee3),
        reserve: formatNames(session.reserve),
        jury1: formatNames(session.jury1),
        jury2: formatNames(session.jury2),
        jury3: formatNames(session.jury3),
        jury4: formatNames(session.jury4),
        jury5: formatNames(session.jury5),
        reserveJury: formatNames(session.reserveJury),
        competitionDirector: formatNames(session.competitionDirector),
        competitionSecretary: formatNames(session.competitionSecretary),
        competitionSecretary2: formatNames(session.competitionSecretary2),
        doctor: formatNames(session.doctor),
        doctor2: formatNames(session.doctor2),
        doctor3: formatNames(session.doctor3)
      }
    };
  });
  const dayPlatformGroups = /* @__PURE__ */ new Map();
  sessionColumns.forEach((session) => {
    const day = session.competitionDay || "unknown";
    const platform = session.platformName || "Platform";
    const key = `${day}|${platform}`;
    if (!dayPlatformGroups.has(key)) {
      dayPlatformGroups.set(key, {
        day,
        platform,
        sessions: []
      });
    }
    dayPlatformGroups.get(key).sessions.push(session);
  });
  const groupedByDay = /* @__PURE__ */ new Map();
  Array.from(dayPlatformGroups.values()).sort((a, b) => {
    const dayCompare = a.day.localeCompare(b.day);
    if (dayCompare !== 0) return dayCompare;
    return a.platform.localeCompare(b.platform);
  }).forEach((group) => {
    if (!groupedByDay.has(group.day)) {
      groupedByDay.set(group.day, []);
    }
    groupedByDay.get(group.day).push({
      platform: group.platform,
      sessions: group.sessions
    });
  });
  const days = Array.from(groupedByDay.entries()).map(([date, platforms]) => ({
    date,
    platforms,
    hasMultiplePlatforms: platforms.length > 1
  }));
  translations["SideReferee"] || `!${language}:SideReferee`;
  const allPlatforms = /* @__PURE__ */ new Set();
  sessionColumns.forEach((s) => allPlatforms.add(s.platformName || "Platform"));
  const hasMultiplePlatforms = allPlatforms.size > 1;
  const competitionName = competition.competitionName || "Competition";
  const result = {
    status: "ready",
    header: {
      competitionName,
      locationLine: buildLocationLine2(),
      title: translations["OfficialAssignments"] || `!${language}:OfficialAssignments`,
      fileTitle: `Referee Assignments - ${competitionName}`
    },
    days,
    hasMultiplePlatforms,
    totalSessions: sortedSessions.length,
    // Pass translations and labels for use in component
    labels: buildLabels(translations, language)
  };
  refereeAssignmentsCache.set(cacheKey, result);
  if (refereeAssignmentsCache.size > 3) {
    const firstKey = refereeAssignmentsCache.keys().next().value;
    const expiredEntry = refereeAssignmentsCache.get(firstKey);
    if (expiredEntry) {
      if (expiredEntry.referees) expiredEntry.referees = null;
      if (expiredEntry.sessions) expiredEntry.sessions = null;
    }
    refereeAssignmentsCache.delete(firstKey);
  }
  return { ...result, productionTimestamp: formatProductionTimestamp() };
}
function buildLabels(translations, language) {
  const texts = pageTexts(TEXTS$3, language);
  const sideRefereeBase = translations["SideReferee"] || `!${language}:SideReferee`;
  return {
    group: translations["Group"] || `!${language}:Group`,
    weigh_in: translations["WeighIn"] || "Weigh-In",
    official_at_weighin: translations["WeighInOfficials"] || `!${language}:WeighInOfficials`,
    officials: translations["Officials"] || "Officials",
    weighin_time: translations["WeighInTime_StartList"] || `!${language}:WeighInTime_StartList`,
    competition_time: translations["StartTime"] || `!${language}:StartTime`,
    announcer: translations["Books.Speaker"] || "Speaker",
    referees: translations["Referees"] || `!${language}:Referees`,
    center_referee: translations["CenterReferee"] || `!${language}:CenterReferee`,
    side_referee_1: sideRefereeBase + " 1",
    side_referee_2: sideRefereeBase + " 3",
    reserve_referee: translations["ReserveReferee"] || `!${language}:ReserveReferee`,
    marshals: translations["Marshals"] || `!${language}:Marshals`,
    marshall: translations["Marshals"] || translations["Marshall"] || `!${language}:Marshall`,
    timekeeper: translations["Timekeeper"] || `!${language}:Timekeeper`,
    technical_controller: texts["Tracker.RefereeAssignments.TechnicalControllers"],
    no_sessions: texts["Tracker.RefereeAssignments.NoSessions"],
    secretaries: translations["Secretaries"] || `!${language}:Secretaries`,
    secretary: translations["Secretary"] || `!${language}:Secretary`,
    competition_secretaries: translations["CompetitionSecretaries"] || "Competition Secretaries",
    doctor: translations["Doctor"] || `!${language}:Doctor`,
    jury: translations["Jury"] || `!${language}:Jury`,
    jury_president: translations["JuryPresident"] || `!${language}:JuryPresident`,
    jury_members: translations["JuryMembers"] || `!${language}:JuryMembers`,
    reserve: translations["Reserve"] || `!${language}:Reserve`,
    support_it: translations["TechnologySupport"] || `!${language}:TechnologySupport`,
    tis1: translations["TIS1"] || `!${language}:TIS1`,
    tis2: translations["TIS2"] || `!${language}:TIS2`
  };
}
const __vite_glob_1_6 = /* @__PURE__ */ Object.freeze(/* @__PURE__ */ Object.defineProperty({
  __proto__: null,
  getScoreboardData: getScoreboardData$8
}, Symbol.toStringTag, { value: "Module" }));
const TEXTS$2 = {
  "Tracker.Replays.Title": "Replays",
  "Tracker.Replays.Session": "Session",
  "Tracker.Replays.Snatch": "Snatch",
  "Tracker.Replays.CleanJerk": "Clean & Jerk",
  "Tracker.Replays.Attempt": "attempt {0}",
  "Tracker.Replays.Camera": "Camera {0}",
  // the state of the replays server
  "Tracker.Replays.Ready": "Ready",
  "Tracker.Replays.Recording": "Recording",
  "Tracker.Replays.Trimming": "Preparing the replay",
  "Tracker.Replays.Error": "Error",
  "Tracker.Replays.NoReplay": "No replay available.",
  "Tracker.Replays.LoadFailed": "The replay could not be loaded.",
  "Tracker.Replays.NotConfigured": "The address of the replays server is not set.",
  "Tracker.Replays.NotConfiguredHelp": "Give the address in the options of the Replays card, on the home page of the tracker.",
  // the buttons
  "Tracker.Replays.FullPage": "Full page",
  "Tracker.Replays.ExitFullPage": "Exit full page",
  "Tracker.Replays.SelectReplay": "Select a replay",
  "Tracker.Replays.ClickToMove": "Click in the slider area to move",
  "Tracker.Replays.Restart": "Restart",
  "Tracker.Replays.Back": "Back 2 s",
  "Tracker.Replays.Play": "Play",
  "Tracker.Replays.PlaySlow": "Play at half speed",
  "Tracker.Replays.Stop": "Stop",
  // the list of the replays
  "Tracker.Replays.SelectHelp": "Choose a session, then the replay to load.",
  "Tracker.Replays.SortOrder": "Order of the replays",
  "Tracker.Replays.Time": "Time",
  "Tracker.Replays.Athlete": "Athlete",
  "Tracker.Replays.Replay": "Replay",
  "Tracker.Replays.LoadingList": "Loading the list of replays…",
  "Tracker.Replays.NoneInSession": "There are no replays for this session.",
  "Tracker.Replays.NoSessions": "No sessions are available.",
  "Tracker.Replays.Close": "Close",
  // the errors
  "Tracker.Replays.Blocked": "The browser did not let the replay start. Press Play.",
  "Tracker.Replays.NoPlayer": "The video player is not available.",
  "Tracker.Replays.BadSelection": "This replay cannot be played.",
  "Tracker.Replays.VideoFailed": "The video could not be loaded. Check the address of the replays server, and that there is a replay for camera {0}.",
  "Tracker.Replays.NoFullPage": "This browser cannot show the page in full screen.",
  "Tracker.Replays.TokenNotRead": "The replays token cannot be read: {0}",
  "Tracker.Replays.BadToken": "Replays token missing, wrong or expired",
  "Tracker.Replays.BadAddress": "The address of the replays server is not valid. It must be like http://192.168.1.50:8091.",
  "Tracker.Replays.NoHistory": "There is no list of replays for this session yet.",
  "Tracker.Replays.HistoryFailed": "The list of replays could not be loaded from the replays server."
};
function normalizeReplaySessionId(value) {
  return String(value || "").trim().replaceAll(" ", "_");
}
function buildFallbackSessions(databaseState) {
  const groupMap = /* @__PURE__ */ new Map();
  for (const athlete of databaseState?.athletes || []) {
    const sessionName = athlete?.sessionName || athlete?.group || "";
    if (!sessionName || groupMap.has(sessionName)) {
      continue;
    }
    groupMap.set(sessionName, {
      name: sessionName,
      description: sessionName,
      platformName: ""
    });
  }
  return Array.from(groupMap.values());
}
function getScoreboardData$7(_fopName = "*", options = {}) {
  const databaseState = competitionHub.getDatabaseState() || {};
  const rawSessions = Array.isArray(databaseState.sessions) && databaseState.sessions.length > 0 ? databaseState.sessions : buildFallbackSessions(databaseState);
  const trackerSessions = [...rawSessions].sort((left, right) => {
    const timeCompare = compareIsoDateTimes(left?.competitionTime, right?.competitionTime);
    if (timeCompare !== 0) {
      return timeCompare;
    }
    return String(left?.name || "").localeCompare(String(right?.name || ""), void 0, {
      numeric: true,
      sensitivity: "base"
    });
  }).map((session) => ({
    id: normalizeReplaySessionId(session?.name || session?.description || ""),
    name: session?.name || "",
    displayName: session?.description || session?.name || "",
    platformName: session?.platformName || "",
    competitionTime: session?.competitionTime ?? null
  })).filter((session) => session.id);
  return {
    trackerSessions,
    options
  };
}
const __vite_glob_1_7 = /* @__PURE__ */ Object.freeze(/* @__PURE__ */ Object.defineProperty({
  __proto__: null,
  TEXTS: TEXTS$2,
  default: getScoreboardData$7,
  getScoreboardData: getScoreboardData$7
}, Symbol.toStringTag, { value: "Module" }));
function extractRecordsFromUpdate(fopUpdate) {
  if (!fopUpdate?.records) {
    return { records: [], personalRecords: null };
  }
  try {
    const recordsData = typeof fopUpdate.records === "string" ? JSON.parse(fopUpdate.records) : fopUpdate.records;
    if (!recordsData) return { records: [], personalRecords: null };
    const isBlockFormat = Array.isArray(recordsData.recordTable) && recordsData.recordTable.length > 0 && !!recordsData.recordTable[0]?.records;
    const isEmpty = (val) => val === null || val === void 0 || typeof val === "string" && val.trim() === "";
    if (isBlockFormat) {
      const federations2 = Array.isArray(recordsData.recordNames) ? recordsData.recordNames : [];
      const recordsByFederation = {};
      let personalRecords = null;
      for (const fed of federations2) {
        recordsByFederation[fed] = {};
      }
      for (const block of recordsData.recordTable) {
        const category = block.cat || block.category || "";
        if (!category) continue;
        const blockRecords = Array.isArray(block.records) ? block.records : [];
        if (block.recordClass === "recordBoxPersonal") {
          const personal = blockRecords[0] || {};
          personalRecords = {
            title: category,
            S: { value: isEmpty(personal.SNATCH) ? "-" : personal.SNATCH, highlight: !!personal.snatchHighlight },
            CJ: { value: isEmpty(personal.CLEANJERK) ? "-" : personal.CLEANJERK, highlight: !!personal.cjHighlight },
            T: { value: isEmpty(personal.TOTAL) ? "-" : personal.TOTAL, highlight: !!personal.totalHighlight }
          };
          continue;
        }
        for (let fedIndex = 0; fedIndex < federations2.length; fedIndex++) {
          const fedName = federations2[fedIndex];
          const rec = blockRecords[fedIndex] || {};
          if (!recordsByFederation[fedName][category]) {
            recordsByFederation[fedName][category] = { displayName: category, S: { value: "-", highlight: false }, CJ: { value: "-", highlight: false }, T: { value: "-", highlight: false } };
          }
          if (!isEmpty(rec.SNATCH)) {
            recordsByFederation[fedName][category].S = { value: rec.SNATCH, highlight: !!rec.snatchHighlight };
          }
          if (!isEmpty(rec.CLEANJERK)) {
            recordsByFederation[fedName][category].CJ = { value: rec.CLEANJERK, highlight: !!rec.cjHighlight };
          }
          if (!isEmpty(rec.TOTAL)) {
            recordsByFederation[fedName][category].T = { value: rec.TOTAL, highlight: !!rec.totalHighlight };
          }
        }
      }
      const records2 = Object.entries(recordsByFederation).filter(([, data]) => Object.keys(data).length > 0).map(([fedName, data]) => ({ federation: fedName, records: data }));
      return { records: records2, personalRecords };
    }
    if (!recordsData?.recordTable || !recordsData?.recordNames) {
      return { records: [], personalRecords: null };
    }
    const categorySet = /* @__PURE__ */ new Set();
    const records = [];
    for (const entry of recordsData.recordTable) {
      const category = recordsData.recordCategories?.[entry.catindex];
      const federation = recordsData.recordNames?.[entry.fedindex];
      if (!category || !federation) continue;
      categorySet.add(category);
      const liftType = entry.index % 3 === 0 ? "S" : entry.index % 3 === 1 ? "CJ" : "T";
      let value = entry.value ?? "";
      const highlight = entry.highlight === 1 || entry.highlight === true;
      records.push({
        federation,
        category,
        liftType,
        value: isEmpty(value) ? "-" : value,
        highlight
      });
    }
    const federations = [...new Set(records.map((r) => r.federation))];
    const normalizedRecords = federations.map((fed) => {
      const fedRecords = records.filter((r) => r.federation === fed);
      const categories = [...new Set(fedRecords.map((r) => r.category))];
      return {
        federation: fed,
        records: Object.fromEntries(categories.map((cat) => {
          const catRecords = fedRecords.filter((r) => r.category === cat);
          return [
            cat,
            {
              displayName: cat,
              S: catRecords.find((r) => r.liftType === "S") || { value: "-", highlight: false },
              CJ: catRecords.find((r) => r.liftType === "CJ") || { value: "-", highlight: false },
              T: catRecords.find((r) => r.liftType === "T") || { value: "-", highlight: false }
            }
          ];
        }))
      };
    });
    return { records: normalizedRecords, personalRecords: null };
  } catch (error) {
    console.error("[RecordsExtractor] Failed to parse records:", error);
    return { records: [], personalRecords: null };
  }
}
function computeAttemptBarVisibility(fopUpdate) {
  const platformState = fopUpdate?.fopState || "INACTIVE";
  const hasCurrentAthleteKey = Boolean(fopUpdate?.currentAthleteKey);
  const hasActiveSession = platformState !== "INACTIVE";
  if (!hasActiveSession && !hasCurrentAthleteKey) {
    return "hide-because-null-session";
  }
  return "";
}
function hasCurrentAthlete(fopUpdate, sessionStatus) {
  const platformState = fopUpdate?.fopState || "INACTIVE";
  return Boolean(
    fopUpdate?.fullName && platformState !== "INACTIVE" && !sessionStatus?.isDone
  );
}
function hasValue(value) {
  return value !== void 0 && value !== null;
}
function isEnabled(option, owlcmsSwitch) {
  return option !== void 0 ? option === true : owlcmsSwitch === "true";
}
function extractDisplaySettings(fopUpdate, athletes = [], leaders = [], options = {}) {
  const entries = [
    ...Array.isArray(athletes) ? athletes : [],
    ...Array.isArray(leaders) ? leaders : []
  ].filter((entry) => entry && !entry.isSpacer);
  const hasMedalRank = entries.some((entry) => hasValue(entry.medalRank) && entry.medalRank !== "");
  const hasAge = entries.some((entry) => hasValue(entry.age));
  const hasKgDifferentials = entries.some((entry) => hasValue(entry.medalKgTop) || hasValue(entry.medalKgUp));
  const showMedalScore = fopUpdate?.showMedalScore === "true";
  const showKgDifferentials = showMedalScore && hasKgDifferentials;
  return {
    showTotalRank: fopUpdate?.showTotalRank === "true",
    showSinclair: fopUpdate?.showSinclair === "true",
    showLiftRanks: fopUpdate?.showLiftRanks === "true",
    showSinclairRank: fopUpdate?.showSinclairRank === "true",
    showMedalScore,
    medalScoringName: fopUpdate?.medalScoringName || "",
    showAge: showMedalScore && hasAge,
    showMedalKgTop: showKgDifferentials && isEnabled(options?.showKgLeader, fopUpdate?.showKgLeader),
    showMedalKgUp: showKgDifferentials && isEnabled(options?.showKgDelta, fopUpdate?.showKgDelta),
    hasMedalRank
  };
}
const scoreboardCache = /* @__PURE__ */ new Map();
registerCache(scoreboardCache);
function resolveFlagUrl(source, teamName = source?.teamName) {
  return teamName ? getFlagUrl(teamName, true) : null;
}
function hasFeatureSwitch(databaseState, featureName) {
  const featureSwitches = databaseState?.config?.featureSwitches;
  if (typeof featureSwitches === "string") {
    return featureSwitches.split(",").map((entry) => entry.trim()).filter(Boolean).includes(featureName);
  }
  if (Array.isArray(featureSwitches)) {
    return featureSwitches.includes(featureName);
  }
  return false;
}
function getLeadersHeader(databaseState, lang) {
  const translationKey = hasFeatureSwitch(databaseState, "medalistsAsLeaders") ? "Leaders" : "Leaders.PreviousGroups";
  return competitionHub.translate(translationKey, lang);
}
const SCOREBOARD_CONFIGS = {
  "lifting-order": {
    scoreboardName: "Lifting Order",
    dataSource: "liftingOrder",
    sortStrategy: "none"
    // Already sorted by OWLCMS
  },
  "session-results": {
    scoreboardName: "Session Results",
    dataSource: "startOrder",
    sortStrategy: "none"
    // Already sorted by OWLCMS
  },
  "rankings": {
    scoreboardName: "Rankings",
    dataSource: "startOrder",
    sortStrategy: "byRank"
    // Re-sort by totalRank or snatchRank
  },
  "attempt-bar": {
    scoreboardName: "Attempt Bar",
    dataSource: "liftingOrder",
    sortStrategy: "none"
    // Only needs current athlete
  }
};
function getDatabaseState$1() {
  return competitionHub.getDatabaseState();
}
function getFopUpdate$1(fopName = "A") {
  return competitionHub.getFopUpdate({ fopName });
}
function getScoreboardData$6(scoreboardType, fopName = "A", options = {}) {
  const config2 = SCOREBOARD_CONFIGS[scoreboardType];
  if (!config2) {
    throw new Error(`Unknown scoreboard type: ${scoreboardType}`);
  }
  const fopUpdate = getFopUpdate$1(fopName);
  const databaseState = getDatabaseState$1();
  const showRecords = options.showRecords ?? true;
  const showDecisionSection = options.showDecisionSection !== false && options.showDecisionSection !== "false";
  const showTopDecisions = options.showTopDecisions !== false && options.showTopDecisions !== "false";
  const learningMode = process.env.LEARNING_MODE === "true" ? "enabled" : "disabled";
  const sessionStatus = competitionHub.getSessionStatus({ fopName });
  const lang = options.lang || options.language || "en";
  const translations = competitionHub.getTranslations({ locale: lang });
  const { timer, breakTimer, decision, displayMode, activeTimer } = extractTimerAndDecisionState(fopUpdate, lang);
  const decisionDisplayDefaults = extractDecisionDisplayDefaults(fopUpdate);
  const decisionBlock = fopUpdate?.decisionBlock || snapshotDecisionBlock(null);
  const decisionBlockOptions = {
    showStopwatch: decisionDisplayDefaults.decisionSectionStopwatch === true,
    showAgeGroups: decisionDisplayDefaults.decisionSectionShowAgeGroups === true
  };
  const currentAthleteAgeGroups = fopUpdate?.currentAthleteAgeGroups || "";
  const hasActiveSession = fopUpdate?.fopState && fopUpdate.fopState !== "INACTIVE";
  const sessionInfo = buildSessionInfo(fopUpdate, lang);
  const competition = {
    name: fopUpdate?.competitionName || databaseState?.competition?.name || "Competition",
    fop: fopName,
    state: fopUpdate?.fopState || "INACTIVE",
    session: fopUpdate?.sessionName || "A",
    sessionInfo,
    liftsDone: fopUpdate?.liftsDone || "",
    showTimer: hasActiveSession,
    showWeight: true
  };
  let athleteEntries = getAthleteEntries(config2.dataSource, fopName, fopUpdate);
  const mode = fopUpdate?.mode || "WAIT";
  const inBreakState = isBreakMode$1(mode) || fopUpdate?.break === "true" || fopUpdate?.break === true || fopUpdate?.fopState === "BREAK";
  const hasLiveCurrentAthlete = !inBreakState && hasCurrentAthlete(fopUpdate, sessionStatus);
  const recordDisplay = hasLiveCurrentAthlete ? extractRecordsFromUpdate(fopUpdate) : { records: [], personalRecords: null };
  const { records, personalRecords } = recordDisplay;
  const hasLiveRecordAttempt = fopUpdate?.recordKind !== "attempt" || hasLiveCurrentAthlete;
  const recordStatus = fopUpdate?.recordKind && fopUpdate.recordKind !== "none" && hasLiveRecordAttempt ? {
    kind: fopUpdate.recordKind,
    message: fopUpdate.recordMessage || null
  } : null;
  const cacheKey = buildCacheKey({ fopName, includeFop: true, opts: { ...options, type: scoreboardType } });
  let currentAttempt = extractCurrentAttempt(fopUpdate, lang);
  const hasRenderableFopState = Boolean(
    currentAttempt || fopUpdate?.fullName || fopUpdate?.sessionName || fopUpdate?.groupName || fopUpdate?.fopState && fopUpdate.fopState !== "INACTIVE" || sessionStatus?.isDone
  );
  const breakTitle = isBreakMode$1(mode) ? inferGroupName$1(fopUpdate, lang) : null;
  const breakTypeUpper = String(fopUpdate?.breakType || "").toUpperCase();
  const isJuryOrChallengeBreak = breakTypeUpper === "JURY" || breakTypeUpper === "CHALLENGE";
  const decisionBlockBreakText = isBreakMode$1(mode) && !isJuryOrChallengeBreak ? inferBreakMessage$1(fopUpdate?.breakType, fopUpdate?.ceremonyType, lang) : "";
  const decisionBlockLabels = buildDecisionBlockLabels(translations);
  let sessionStatusMessage = null;
  if (sessionStatus.isDone && fopUpdate?.fullName) {
    sessionStatusMessage = (fopUpdate.fullName || "").replace(/&ndash;/g, "–").replace(/&mdash;/g, "—");
  }
  const attemptBarClass = computeAttemptBarVisibility(fopUpdate);
  const headers = {
    start: competitionHub.translate("Scoreboard.Start", lang),
    name: competitionHub.translate("Name", lang),
    category: competitionHub.translate("Scoreboard.Category", lang),
    birth: competitionHub.translate("Scoreboard.Birth", lang),
    team: competitionHub.translate("Team", lang),
    snatch: competitionHub.translate("Snatch", lang),
    cleanJerk: competitionHub.translate("Clean_and_Jerk", lang),
    total: competitionHub.translate("Total", lang),
    age: competitionHub.translate("Age", lang),
    score: competitionHub.translate("Score", lang),
    deltaTop: competitionHub.translate("Scoreboard.DeltaTop", lang),
    deltaUp: competitionHub.translate("Scoreboard.DeltaUp", lang),
    rank: competitionHub.translate("Rank", lang),
    best: competitionHub.translate("Scoreboard.Best", lang),
    leaders: getLeadersHeader(databaseState, lang),
    records: competitionHub.translate("Scoreboard.records", lang),
    waitingNextSession: competitionHub.translate("Scoreboard.WaitingNextGroup", lang)
  };
  const inactivity = {
    title: competitionHub.translate("PublicResults.sessionExpiredTitle", lang),
    text: competitionHub.translate("PublicResults.sessionExpiredText", lang),
    reload: competitionHub.translate("PublicResults.sessionExpiredLabel", lang).replace("{0}", "").trim()
  };
  if (scoreboardCache.has(cacheKey)) {
    const cached = scoreboardCache.get(cacheKey);
    return {
      ...cached,
      currentAttempt,
      timer,
      breakTimer,
      decision,
      decisionBlock,
      decisionBlockBreakText,
      decisionBlockOptions,
      currentAthleteAgeGroups,
      mode,
      breakType: fopUpdate?.breakType || null,
      displayMode,
      sessionStatus,
      sessionStatusMessage,
      breakTitle,
      records,
      personalRecords,
      recordStatus,
      attemptBarClass,
      options: { showRecords, showDecisionSection, showTopDecisions },
      learningMode
    };
  }
  const stats = getCompetitionStats$1(databaseState);
  const rankContext = buildRankContext(databaseState, lang);
  const leaders = extractLeaders(fopUpdate, rankContext);
  if (athleteEntries.length === 0) {
    const status2 = hasRenderableFopState ? "ready" : "waiting";
    const message2 = hasRenderableFopState ? null : waitingMessage(lang);
    return {
      scoreboardName: config2.scoreboardName,
      competition,
      currentAttempt,
      timer,
      breakTimer,
      decision,
      decisionBlock,
      decisionBlockBreakText,
      decisionBlockOptions,
      decisionBlockLabels,
      currentAthleteAgeGroups,
      mode,
      breakType: fopUpdate?.breakType || null,
      displayMode,
      records,
      personalRecords,
      sessionStatus,
      sessionStatusMessage,
      sortedAthletes: [],
      liftingOrderAthletes: [],
      startOrderAthletes: [],
      leaders,
      stats,
      status: status2,
      message: message2,
      attemptBarClass,
      lastUpdate: fopUpdate?.lastUpdate || Date.now(),
      learningMode,
      options: { showRecords, showDecisionSection, showTopDecisions },
      resultRows: 0,
      leaderRows: 0,
      headers,
      inactivity
    };
  }
  let athletesWithFlags = processAthletes(athleteEntries, rankContext);
  if (config2.sortStrategy === "byRank") {
    athletesWithFlags = sortByRank(athletesWithFlags);
  }
  const hasData = !!(fopUpdate || databaseState);
  const status = hasData ? "ready" : "waiting";
  const message = hasData ? null : waitingMessage(lang);
  const maxTeamNameLength = Math.max(
    0,
    ...athletesWithFlags.filter((a) => !a.isSpacer).map((a) => (a.teamName || "").length)
  );
  const compactTeamColumn = maxTeamNameLength < 7;
  const { resultRows, leaderRows, gridTemplateRows } = calculateGridLayout(athletesWithFlags, leaders);
  const result = {
    scoreboardName: config2.scoreboardName,
    competition,
    currentAttempt,
    timer,
    breakTimer,
    decision,
    decisionBlock,
    decisionBlockBreakText,
    decisionBlockOptions,
    decisionBlockLabels,
    currentAthleteAgeGroups,
    mode,
    displayMode,
    sessionStatusMessage,
    breakTitle,
    sortedAthletes: athletesWithFlags,
    // Primary array for display
    // liftingOrderAthletes: athletesWithFlags,  // Remove duplicate
    // startOrderAthletes: athletesWithFlags,   // Remove duplicate  
    // rankedAthletes: athletesWithFlags,       // Remove duplicate
    leaders,
    stats,
    displaySettings: extractDisplaySettings(fopUpdate, athletesWithFlags, leaders, options),
    isBreak: fopUpdate?.break === "true" || false,
    breakType: fopUpdate?.breakType,
    sessionStatus,
    compactTeamColumn,
    gridTemplateRows,
    resultRows,
    leaderRows,
    records,
    personalRecords,
    recordStatus,
    status,
    message,
    attemptBarClass,
    lastUpdate: fopUpdate?.lastUpdate || Date.now(),
    options: { showRecords, showDecisionSection, showTopDecisions },
    // translations,  // Remove full translation dict - use headers instead
    headers,
    // Include pre-translated headers (only ~150 bytes)
    inactivity
    // Pre-translated inactivity-timeout overlay strings
  };
  scoreboardCache.set(cacheKey, {
    scoreboardName: result.scoreboardName,
    competition: result.competition,
    sortedAthletes: result.sortedAthletes,
    // Only cache primary array
    // liftingOrderAthletes: result.liftingOrderAthletes,  // Remove duplicate
    // startOrderAthletes: result.startOrderAthletes,     // Remove duplicate
    // rankedAthletes: result.rankedAthletes,             // Remove duplicate
    leaders: result.leaders,
    records: result.records,
    personalRecords: result.personalRecords,
    recordStatus: result.recordStatus,
    stats: result.stats,
    displaySettings: result.displaySettings,
    isBreak: result.isBreak,
    breakType: result.breakType,
    status: result.status,
    message: result.message,
    attemptBarClass: result.attemptBarClass,
    compactTeamColumn: result.compactTeamColumn,
    gridTemplateRows: result.gridTemplateRows,
    resultRows: result.resultRows,
    leaderRows: result.leaderRows,
    lastUpdate: result.lastUpdate,
    options: result.options,
    decisionBlockLabels: result.decisionBlockLabels,
    // translations: result.translations,  // Remove full translation dict
    headers: result.headers,
    // Cache only pre-translated headers
    inactivity: result.inactivity
    // Cache inactivity overlay strings
  });
  if (scoreboardCache.size > 10) {
    const firstKey = scoreboardCache.keys().next().value;
    const expiredEntry = scoreboardCache.get(firstKey);
    if (expiredEntry) {
      if (expiredEntry.resultRows) expiredEntry.resultRows = null;
      if (expiredEntry.leaderRows) expiredEntry.leaderRows = null;
    }
    scoreboardCache.delete(firstKey);
  }
  return {
    ...result,
    sessionStatus,
    learningMode
  };
}
function getAthleteEntries(dataSource, fopName, fopUpdate) {
  let entries = [];
  try {
    if (dataSource === "liftingOrder") {
      entries = competitionHub.getLiftingOrderEntries({ fopName, includeSpacers: true }) || [];
    } else {
      entries = competitionHub.getStartOrderEntries({ fopName, includeSpacers: true }) || [];
    }
  } catch (err) {
    entries = [];
  }
  if ((!Array.isArray(entries) || entries.length === 0) && fopUpdate) {
    let raw;
    if (dataSource === "liftingOrder") {
      raw = fopUpdate?.liftingOrderAthletes ?? fopUpdate?.liftingOrderKeys ?? [];
    } else {
      raw = fopUpdate?.startOrderAthletes ?? fopUpdate?.startOrderKeys ?? [];
    }
    if (typeof raw === "string") {
      try {
        raw = JSON.parse(raw);
      } catch (e) {
        raw = [];
      }
    }
    if (Array.isArray(raw) && raw.length > 0) {
      entries = raw.map((e) => {
        if (!e) return { isSpacer: true };
        if (typeof e === "object" && (e.isSpacer || e.type === "spacer")) return { isSpacer: true };
        if (typeof e === "string" || typeof e === "number") return { athleteKey: e };
        if (e.athlete || e.athleteKey || e.key) {
          return {
            athlete: e.athlete || null,
            athleteKey: e.athleteKey || e.key || null,
            classname: e.classname || e.className || "",
            ...e
          };
        }
        return e;
      });
    }
  }
  return entries;
}
function stripToDisplayFields(athlete) {
  return {
    // Identity
    key: athlete.key,
    fullName: athlete.fullName,
    startNumber: athlete.startNumber,
    yearOfBirth: athlete.yearOfBirth,
    // Team & Category
    teamName: athlete.teamName,
    category: athlete.category,
    // Attempts (display arrays)
    sattempts: athlete.sattempts,
    cattempts: athlete.cattempts,
    // Best lifts & totals
    bestSnatch: athlete.bestSnatch,
    bestCleanJerk: athlete.bestCleanJerk,
    total: athlete.total,
    // Core ranks (shown by default)
    snatchRank: athlete.snatchRank,
    cleanJerkRank: athlete.cleanJerkRank,
    totalRank: athlete.totalRank,
    medalRank: athlete.medalRank,
    // Medal score and independent kg differentials
    age: athlete.age,
    medalScore: athlete.medalScore,
    medalKgTop: athlete.medalKgTop,
    medalKgUp: athlete.medalKgUp,
    // Visual state
    classname: athlete.classname,
    flagUrl: athlete.flagUrl
  };
}
function buildRankContext(databaseState, lang) {
  const rankLabels = resolveRankLabels((key) => competitionHub.translate(key, lang));
  const categoryByCode = buildCategoryLookup$1(databaseState?.ageGroups);
  const athleteByKey = /* @__PURE__ */ new Map();
  for (const athlete of databaseState?.athletes || []) {
    const key = athlete?.key ?? athlete?.id;
    if (key != null) {
      athleteByKey.set(String(key), athlete);
    }
  }
  return {
    database: databaseState || null,
    rankLabels,
    categoryByCode,
    athleteByKey
  };
}
function localizeEntryRanks(entry, rankContext) {
  if (!entry || !rankContext) {
    return entry;
  }
  const key = entry.athleteKey ?? entry.key ?? entry.id ?? entry.athlete?.key ?? entry.athlete?.id;
  const dbAthlete = key != null ? rankContext.athleteByKey.get(String(key)) : null;
  const rawAthlete = entry.athlete && typeof entry.athlete === "object" ? entry.athlete : dbAthlete;
  const athleteForRules = rawAthlete ? { ...dbAthlete, ...rawAthlete } : entry;
  const participations = Array.isArray(athleteForRules?.participations) ? athleteForRules.participations : [];
  const catCode = athleteForRules?.categoryCode || entry.categoryCode || null;
  const mainParticipation = participations.find((p) => catCode && p?.categoryCode === catCode) || participations[0] || null;
  const category = catCode && rankContext.categoryByCode.get(catCode) || null;
  const rawSnatch = entry.rawSnatchRank ?? mainParticipation?.snatchRank ?? rawAthlete?.snatchRank;
  const rawCleanJerk = entry.rawCleanJerkRank ?? mainParticipation?.cleanJerkRank ?? rawAthlete?.cleanJerkRank;
  const rawTotal = entry.rawTotalRank ?? mainParticipation?.totalRank ?? rawAthlete?.totalRank;
  const rawMedal = entry.rawMedalRank ?? mainParticipation?.categoryScoreRank ?? mainParticipation?.totalRank ?? rawAthlete?.totalRank;
  const common = {
    athlete: athleteForRules,
    category,
    database: rankContext.database,
    labels: rankContext.rankLabels,
    inProgress: "-"
  };
  const localized = { ...entry };
  if (rawSnatch !== void 0 && rawSnatch !== null) {
    localized.snatchRank = formatRankDisplay({ ...common, rank: rawSnatch, rankingType: "snatch" });
  }
  if (rawCleanJerk !== void 0 && rawCleanJerk !== null) {
    localized.cleanJerkRank = formatRankDisplay({ ...common, rank: rawCleanJerk, rankingType: "cleanJerk" });
  }
  if (rawTotal !== void 0 && rawTotal !== null) {
    localized.totalRank = formatRankDisplay({ ...common, rank: rawTotal, rankingType: "total" });
  }
  if (rawMedal !== void 0 && rawMedal !== null) {
    localized.medalRank = formatRankDisplay({ ...common, rank: rawMedal, rankingType: "medal" });
  }
  return localized;
}
function processAthletes(entries, rankContext = null) {
  return entries.map((entry) => {
    if (!entry || entry.isSpacer) return { isSpacer: true };
    const classname = entry.classname || "";
    let sattempts = Array.isArray(entry.sattempts) ? [...entry.sattempts] : [];
    let cattempts = Array.isArray(entry.cattempts) ? [...entry.cattempts] : [];
    while (sattempts.length < 3) sattempts.push(null);
    while (cattempts.length < 3) cattempts.push(null);
    const withFlags = localizeEntryRanks({
      ...entry,
      classname,
      sattempts,
      cattempts,
      flagUrl: resolveFlagUrl(entry)
    }, rankContext);
    return stripToDisplayFields(withFlags);
  });
}
function sortByRank(athletes) {
  const athletesOnly = athletes.filter((a) => !a.isSpacer);
  const cjStarted = athletesOnly.some((a) => a.bestCleanJerk && a.bestCleanJerk !== "-");
  const sorted = [...athletesOnly].sort((a, b) => {
    const catA = a.category || "";
    const catB = b.category || "";
    if (catA !== catB) {
      return catA.localeCompare(catB);
    }
    const rankFieldFor = (athlete) => {
      if (!cjStarted) return "snatchRank";
      if (athlete.medalRank !== void 0 && athlete.medalRank !== null && athlete.medalRank !== "") {
        return "medalRank";
      }
      return "totalRank";
    };
    const rankAField = rankFieldFor(a);
    const rankBField = rankFieldFor(b);
    const parsedA = parseInt(a[rankAField], 10);
    const parsedB = parseInt(b[rankBField], 10);
    const rankA = Number.isFinite(parsedA) && parsedA > 0 ? parsedA : Infinity;
    const rankB = Number.isFinite(parsedB) && parsedB > 0 ? parsedB : Infinity;
    return rankA - rankB;
  });
  const categories = [...new Set(athletesOnly.map((a) => a.category).filter(Boolean))];
  if (categories.length > 1) {
    const result = [];
    let lastCategory = "";
    sorted.forEach((athlete) => {
      if (athlete.category && athlete.category !== lastCategory) {
        result.push({ isSpacer: true });
      }
      result.push({
        ...athlete,
        displayRank: cjStarted ? athlete.medalRank !== void 0 && athlete.medalRank !== null && athlete.medalRank !== "" ? athlete.medalRank !== "-" ? athlete.medalRank : "-" : athlete.totalRank !== "-" ? athlete.totalRank : "-" : athlete.snatchRank !== "-" ? athlete.snatchRank : "-"
      });
      lastCategory = athlete.category;
    });
    return result;
  }
  return sorted.map((athlete) => ({
    ...athlete,
    displayRank: cjStarted ? athlete.medalRank !== void 0 && athlete.medalRank !== null && athlete.medalRank !== "" ? athlete.medalRank !== "-" ? athlete.medalRank : "-" : athlete.totalRank !== "-" ? athlete.totalRank : "-" : athlete.snatchRank !== "-" ? athlete.snatchRank : "-"
  }));
}
function extractLeaders(fopUpdate, rankContext = null) {
  if (!fopUpdate?.leaders || !Array.isArray(fopUpdate.leaders)) return [];
  return fopUpdate.leaders.map((leader) => {
    if (!leader) return null;
    if (leader.isSpacer) return { isSpacer: true };
    if (leader.athlete && leader.displayInfo) {
      const flat = {
        ...leader.athlete,
        ...leader.displayInfo
      };
      flat.athlete = leader.athlete;
      flat.displayInfo = leader.displayInfo;
      flat.athleteKey = leader.athlete?.key ?? leader.athlete?.id ?? flat.athleteKey ?? null;
      flat.flagUrl = resolveFlagUrl(flat);
      let sattempts = Array.isArray(flat.sattempts) ? [...flat.sattempts] : [];
      let cattempts = Array.isArray(flat.cattempts) ? [...flat.cattempts] : [];
      while (sattempts.length < 3) sattempts.push(null);
      while (cattempts.length < 3) cattempts.push(null);
      flat.sattempts = sattempts;
      flat.cattempts = cattempts;
      return localizeEntryRanks(flat, rankContext);
    }
    return localizeEntryRanks({
      ...leader,
      flagUrl: resolveFlagUrl(leader)
    }, rankContext);
  }).filter(Boolean);
}
function calculateGridLayout(athletes, leaders) {
  const resultRows = athletes.length;
  let leaderRows = 0;
  if (leaders && leaders.length > 0) {
    leaderRows = 1 + leaders.length;
  }
  const gridTemplateRows = leaders && leaders.length > 0 ? `repeat(${resultRows}, minmax(10px, auto)) 1fr repeat(${leaderRows}, minmax(10px, auto))` : `repeat(${resultRows}, minmax(10px, auto))`;
  return { resultRows, leaderRows, gridTemplateRows };
}
function getCompetitionStats$1(databaseState) {
  if (!databaseState?.athletes || !Array.isArray(databaseState.athletes)) {
    return {
      totalAthletes: 0,
      activeAthletes: 0,
      completedAthletes: 0,
      categories: [],
      teams: []
    };
  }
  const athletes = databaseState.athletes;
  const categories = [...new Set(athletes.map((a) => a.categoryName || a.category).filter(Boolean))];
  const teams = [...new Set(athletes.map((a) => a.teamName || a.team).filter(Boolean))];
  return {
    totalAthletes: athletes.length,
    activeAthletes: athletes.filter((a) => a.total > 0 || a.bestSnatch > 0 || a.bestCleanJerk > 0).length,
    completedAthletes: athletes.filter((a) => a.total > 0).length,
    categories,
    teams,
    averageTotal: athletes.filter((a) => a.total > 0).reduce((sum, a, _, arr) => sum + a.total / arr.length, 0) || 0
  };
}
function getTopAthletes$1(competitionState, limit = 10) {
  if (!competitionState?.athletes || !Array.isArray(competitionState.athletes)) {
    return [];
  }
  return competitionState.athletes.filter((athlete) => athlete && (athlete.total > 0 || athlete.bestSnatch > 0 || athlete.bestCleanJerk > 0)).sort((a, b) => {
    const totalA = a.total || 0;
    const totalB = b.total || 0;
    if (totalA !== totalB) return totalB - totalA;
    const sinclairA = a.sinclair || 0;
    const sinclairB = b.sinclair || 0;
    if (sinclairA !== sinclairB) return sinclairB - sinclairA;
    const snatchA = a.bestSnatch || 0;
    const snatchB = b.bestSnatch || 0;
    return snatchB - snatchA;
  }).slice(0, limit);
}
function getTeamRankings$1() {
  return competitionHub.getTeamRankings();
}
function getAthletesByCategory(weightClass = null, gender = null) {
  const state2 = competitionHub.getState();
  if (!state2?.athletes) return [];
  return state2.athletes.filter((athlete) => {
    if (weightClass && athlete.category !== weightClass) return false;
    if (gender && athlete.gender !== gender) return false;
    return true;
  });
}
function getLiftingOrder() {
  const state2 = competitionHub.getState();
  return state2?.liftingOrder || [];
}
function getScoreboardData$5(fopName = "A", options = {}) {
  return getScoreboardData$6("lifting-order", fopName, options);
}
const __vite_glob_1_8 = /* @__PURE__ */ Object.freeze(/* @__PURE__ */ Object.defineProperty({
  __proto__: null,
  getAthletesByCategory,
  getCompetitionStats: getCompetitionStats$1,
  getDatabaseState: getDatabaseState$1,
  getFopUpdate: getFopUpdate$1,
  getLiftingOrder,
  getScoreboardData: getScoreboardData$5,
  getTeamRankings: getTeamRankings$1,
  getTopAthletes: getTopAthletes$1
}, Symbol.toStringTag, { value: "Module" }));
function getScoreboardData$4(fopName = "A", options = {}) {
  return getScoreboardData$6("rankings", fopName, options);
}
const __vite_glob_1_9 = /* @__PURE__ */ Object.freeze(/* @__PURE__ */ Object.defineProperty({
  __proto__: null,
  getAthletesByCategory,
  getCompetitionStats: getCompetitionStats$1,
  getDatabaseState: getDatabaseState$1,
  getFopUpdate: getFopUpdate$1,
  getLiftingOrder,
  getScoreboardData: getScoreboardData$4,
  getTeamRankings: getTeamRankings$1,
  getTopAthletes: getTopAthletes$1
}, Symbol.toStringTag, { value: "Module" }));
function getScoreboardData$3(fopName = "A", options = {}) {
  return getScoreboardData$6("session-results", fopName, options);
}
const __vite_glob_1_10 = /* @__PURE__ */ Object.freeze(/* @__PURE__ */ Object.defineProperty({
  __proto__: null,
  getAthletesByCategory,
  getCompetitionStats: getCompetitionStats$1,
  getDatabaseState: getDatabaseState$1,
  getFopUpdate: getFopUpdate$1,
  getLiftingOrder,
  getScoreboardData: getScoreboardData$3,
  getTeamRankings: getTeamRankings$1,
  getTopAthletes: getTopAthletes$1
}, Symbol.toStringTag, { value: "Module" }));
const TEXTS$1 = {
  "Tracker.TeamRankings.LiveScore": "Live Score",
  "Tracker.TeamRankings.ConfirmedScore": "Confirmed Score",
  "Tracker.TeamRankings.Points": "Points",
  "Tracker.TeamRankings.SnatchPoints": "Snatch Points",
  "Tracker.TeamRankings.CleanJerkPoints": "Clean & Jerk Points",
  "Tracker.TeamRankings.TotalPoints": "Total Points",
  "Tracker.TeamRankings.Page": "Page {0} / {1}"
};
const rankingsCache = /* @__PURE__ */ new Map();
registerCache(rankingsCache);
const SECTION_CONFIG = {
  M: { type: "M", variant: "men", label: "Men" },
  F: { type: "F", variant: "women", label: "Women" },
  MF: { type: "MF", variant: "mixed", label: "Mixed" }
};
const DEFAULT_PAGE_SIZE = 10;
const TEMPORARY_MIN_TEAMS_PER_SECTION = 0;
const DEFAULT_SINCLAIR_YEAR$1 = 2024;
const DEFAULT_SMHF_SINCLAIR_YEAR$1 = 2020;
const DEFAULT_SMHF_AGE_FACTOR_YEAR$1 = 2020;
function positiveCap(value) {
  return Number.isFinite(value) && value > 0 ? value : null;
}
function parseNumber(value) {
  if (typeof value === "number") {
    return Number.isFinite(value) ? value : 0;
  }
  if (typeof value === "string" && value.trim() !== "") {
    const parsed = Number(value);
    return Number.isFinite(parsed) ? parsed : 0;
  }
  return 0;
}
function normalizeGender$1(gender) {
  const normalized = String(gender || "").trim().toUpperCase();
  return normalized === "W" ? "F" : normalized;
}
function normalizeScoreSystem(scoreSystem) {
  return String(scoreSystem || "").trim().toUpperCase().replace(/[^A-Z0-9]+/g, "_");
}
function parseChampionshipFilter(value) {
  if (!value) {
    return null;
  }
  if (Array.isArray(value)) {
    const normalized2 = value.map((item) => String(item || "").trim()).filter(Boolean);
    return normalized2.length > 0 ? new Set(normalized2) : null;
  }
  const normalized = String(value).split(",").map((item) => item.trim()).filter(Boolean);
  return normalized.length > 0 ? new Set(normalized) : null;
}
function getCompetitionSinclairYear$1(databaseState) {
  return normalizeSinclairYear(databaseState?.competition?.sinclairYear, DEFAULT_SINCLAIR_YEAR$1);
}
function resolveSinclairYearOption$1(optionValue, competitionYear) {
  const normalizedOption = String(optionValue ?? "").trim();
  if (!normalizedOption || normalizedOption.toLowerCase() === "competition") {
    return competitionYear;
  }
  const parsedYear = Number.parseInt(normalizedOption, 10);
  return normalizeSinclairYear(parsedYear, competitionYear);
}
function getCompetitionDate(databaseState) {
  return parseIsoDate(databaseState?.competition?.competitionDate);
}
function calculateAge(athlete, competitionDate) {
  if (!competitionDate) {
    return 0;
  }
  const birthDate = parseIsoDate(athlete?.fullBirthDate);
  if (!birthDate) {
    return 0;
  }
  let age = competitionDate.getUTCFullYear() - birthDate.getUTCFullYear();
  const beforeBirthday = competitionDate.getUTCMonth() < birthDate.getUTCMonth() || competitionDate.getUTCMonth() === birthDate.getUTCMonth() && competitionDate.getUTCDate() < birthDate.getUTCDate();
  if (beforeBirthday) {
    age -= 1;
  }
  return Math.max(age, 0);
}
function buildCategoryCodeMap(databaseState) {
  const categoryCodeToChampionshipName = /* @__PURE__ */ new Map();
  const activeChampionshipNames = [];
  const activeChampionshipSet = /* @__PURE__ */ new Set();
  for (const ageGroup of databaseState?.ageGroups || []) {
    if (!ageGroup?.active || !ageGroup?.championshipName) {
      continue;
    }
    if (!activeChampionshipSet.has(ageGroup.championshipName)) {
      activeChampionshipSet.add(ageGroup.championshipName);
      activeChampionshipNames.push(ageGroup.championshipName);
    }
    for (const category of ageGroup.categories || []) {
      if (category?.code) {
        categoryCodeToChampionshipName.set(category.code, ageGroup.championshipName);
      }
    }
  }
  return { categoryCodeToChampionshipName, activeChampionshipNames };
}
function buildDoneSessionSet(databaseState) {
  const doneSessions = /* @__PURE__ */ new Set();
  for (const session of databaseState?.sessions || []) {
    if (session?.name && session?.done) {
      doneSessions.add(String(session.name));
    }
  }
  return doneSessions;
}
function getParticipationForChampionship(athlete, championshipName, categoryCodeToChampionshipName) {
  for (const participation of athlete?.participations || []) {
    if (categoryCodeToChampionshipName.get(participation?.categoryCode) === championshipName) {
      return participation;
    }
  }
  return null;
}
function resolveTeamName(athlete) {
  const explicitTeamName = String(athlete?.teamName || "").trim();
  if (explicitTeamName) {
    return explicitTeamName;
  }
  const teamId = athlete?.team;
  if (teamId != null && typeof competitionHub.getTeamNameById === "function") {
    const resolved = String(competitionHub.getTeamNameById({ teamId }) || "").trim();
    if (resolved) {
      return resolved;
    }
  }
  return "";
}
function getScoreMode(sectionType, championship) {
  const scoreSystem = sectionType === "MF" ? championship?.mixedTeamScoringSystem : championship?.teamScoringSystem;
  return scoreSystem ? "score" : "points";
}
function getSectionDenominator(sectionType, championship, rosterSize) {
  if (sectionType === "M") {
    return Math.min(positiveCap(championship?.mensBestN) ?? rosterSize, rosterSize);
  }
  if (sectionType === "F") {
    return Math.min(positiveCap(championship?.womensBestN) ?? rosterSize, rosterSize);
  }
  const mixedBestN = positiveCap(championship?.mixedBestN);
  if (mixedBestN != null) {
    return Math.min(mixedBestN, rosterSize);
  }
  const menCap = positiveCap(championship?.mixedMensBestN);
  const womenCap = positiveCap(championship?.mixedWomensBestN);
  if (menCap != null || womenCap != null) {
    return Math.min((menCap ?? 0) + (womenCap ?? 0), rosterSize);
  }
  return rosterSize;
}
function getPrimaryRank(participation, rankKey) {
  if (!participation) {
    return Number.POSITIVE_INFINITY;
  }
  switch (rankKey) {
    case "SNATCH":
      return participation.snatchRank > 0 ? participation.snatchRank : Number.POSITIVE_INFINITY;
    case "CJ":
    case "CLEAN_JERK":
      return participation.cleanJerkRank > 0 ? participation.cleanJerkRank : Number.POSITIVE_INFINITY;
    case "COMBINED":
      return participation.combinedRank > 0 ? participation.combinedRank : Number.POSITIVE_INFINITY;
    case "TOTAL":
    default:
      return participation.totalRank > 0 ? participation.totalRank : Number.POSITIVE_INFINITY;
  }
}
function comparePointCandidates(left, right) {
  if (left.primaryRank !== right.primaryRank) {
    return left.primaryRank - right.primaryRank;
  }
  if (right.total !== left.total) {
    return right.total - left.total;
  }
  if (right.bestSnatch !== left.bestSnatch) {
    return right.bestSnatch - left.bestSnatch;
  }
  if (right.bestCleanJerk !== left.bestCleanJerk) {
    return right.bestCleanJerk - left.bestCleanJerk;
  }
  if (left.bodyWeight !== right.bodyWeight) {
    return left.bodyWeight - right.bodyWeight;
  }
  return left.sortName.localeCompare(right.sortName, void 0, { sensitivity: "base" });
}
function compareScoreCandidates(left, right) {
  if (right.scoreMetric !== left.scoreMetric) {
    return right.scoreMetric - left.scoreMetric;
  }
  if (right.total !== left.total) {
    return right.total - left.total;
  }
  if (right.bestSnatch !== left.bestSnatch) {
    return right.bestSnatch - left.bestSnatch;
  }
  if (right.bestCleanJerk !== left.bestCleanJerk) {
    return right.bestCleanJerk - left.bestCleanJerk;
  }
  if (left.bodyWeight !== right.bodyWeight) {
    return left.bodyWeight - right.bodyWeight;
  }
  return left.sortName.localeCompare(right.sortName, void 0, { sensitivity: "base" });
}
function selectCandidates(candidates, sectionType, championship) {
  if (sectionType !== "MF") {
    const cap = sectionType === "M" ? positiveCap(championship?.mensBestN) : positiveCap(championship?.womensBestN);
    return cap == null ? [...candidates] : candidates.slice(0, cap);
  }
  const mixedBestN = positiveCap(championship?.mixedBestN);
  if (mixedBestN != null) {
    return candidates.slice(0, mixedBestN);
  }
  const menCap = positiveCap(championship?.mixedMensBestN);
  const womenCap = positiveCap(championship?.mixedWomensBestN);
  const selected = [];
  let menCount = 0;
  let womenCount = 0;
  for (const candidate of candidates) {
    if (candidate.gender === "M") {
      if (menCap != null && menCount >= menCap) {
        continue;
      }
      menCount += 1;
      selected.push(candidate);
      continue;
    }
    if (candidate.gender === "F") {
      if (womenCap != null && womenCount >= womenCap) {
        continue;
      }
      womenCount += 1;
      selected.push(candidate);
    }
  }
  return selected;
}
function buildPointValues(candidate, championship) {
  const teamPoints1st = parseNumber(championship?.teamPoints1st) || 28;
  const teamPoints2nd = parseNumber(championship?.teamPoints2nd) || 25;
  const teamPoints3rd = parseNumber(championship?.teamPoints3rd) || 23;
  const teamMember = true;
  const snatchPoints = calculateTeamPoints(candidate.participation?.snatchRank, candidate.bestSnatch, teamMember, teamPoints1st, teamPoints2nd, teamPoints3rd);
  const cjPoints = calculateTeamPoints(candidate.participation?.cleanJerkRank, candidate.bestCleanJerk, teamMember, teamPoints1st, teamPoints2nd, teamPoints3rd);
  const totalPoints = calculateTeamPoints(candidate.participation?.totalRank, candidate.total, teamMember, teamPoints1st, teamPoints2nd, teamPoints3rd);
  return {
    snatchPoints,
    cjPoints,
    totalPoints,
    combinedPoints: snatchPoints + cjPoints + totalPoints
  };
}
function computeScoreMetric(athlete, scoreSystem, competitionDate, scoringConfig) {
  const system = normalizeScoreSystem(scoreSystem);
  const total = parseNumber(athlete?.total);
  const bodyWeight = parseNumber(athlete?.bodyWeight || athlete?.presumedBodyWeight);
  const gender = normalizeGender$1(athlete?.gender);
  const age = calculateAge(athlete, competitionDate);
  const {
    sinclairYear,
    smhfOverrideSinclairYear = DEFAULT_SMHF_SINCLAIR_YEAR$1,
    smhfAgeFactorYear = DEFAULT_SMHF_AGE_FACTOR_YEAR$1
  } = scoringConfig;
  if (total <= 0) {
    return 0;
  }
  switch (system) {
    case "BW_SINCLAIR":
    case "SINCLAIR":
      return calculateSinclair(total, bodyWeight, gender, sinclairYear);
    case "SMM":
    case "SMHF":
      return calculateSinclairMasters(total, bodyWeight, gender, age, smhfOverrideSinclairYear, smhfAgeFactorYear);
    case "Q_POINTS":
    case "QPOINTS":
      return calculateQPoints(total, bodyWeight, gender, 0);
    case "Q_MASTERS":
    case "QMASTERS":
      return calculateQPoints(total, bodyWeight, gender, age);
    case "GAMX":
      return calculateGamx(gender, bodyWeight, total, Variant.SENIOR, null);
    case "GAMX_M":
    case "GAMX_MASTERS":
      return calculateGamx(gender, bodyWeight, total, Variant.MASTERS, age);
    case "GAMX_A":
    case "CAT_GAMX":
      return calculateGamx(gender, bodyWeight, total, Variant.AGE_ADJUSTED, age);
    case "GAMX_U":
      return calculateGamx(gender, bodyWeight, total, Variant.U17, age);
    case "TOTAL":
    default:
      return total;
  }
}
function buildHeaders(locale) {
  const texts = pageTexts(TEXTS$1, locale);
  return {
    rank: competitionHub.translate("Rank", locale),
    team: competitionHub.translate("Team", locale),
    count: competitionHub.getTranslations({ locale })?.Athletes || "Athletes",
    liveScore: texts["Tracker.TeamRankings.LiveScore"],
    confirmedScore: texts["Tracker.TeamRankings.ConfirmedScore"],
    confirmedPoints: texts["Tracker.TeamRankings.Points"],
    snatchPoints: texts["Tracker.TeamRankings.SnatchPoints"],
    cjPoints: texts["Tracker.TeamRankings.CleanJerkPoints"],
    totalPoints: texts["Tracker.TeamRankings.TotalPoints"],
    page: texts["Tracker.TeamRankings.Page"],
    waitingForData: waitingMessage(locale)
  };
}
function createCandidate(athlete, participation, championship, competitionDate, doneSessions, scoringConfig) {
  const teamName = resolveTeamName(athlete);
  if (!teamName || teamName.trim().toLowerCase() === "unaffiliated") {
    return null;
  }
  const bodyWeight = parseNumber(athlete?.bodyWeight || athlete?.presumedBodyWeight);
  const total = parseNumber(athlete?.total);
  const bestSnatch = parseNumber(athlete?.bestSnatch);
  const bestCleanJerk = parseNumber(athlete?.bestCleanJerk);
  const groupDone = athlete?.sessionName ? doneSessions.has(String(athlete.sessionName)) : false;
  return {
    athlete,
    participation,
    teamName,
    teamId: athlete?.team,
    gender: normalizeGender$1(athlete?.gender),
    bodyWeight,
    total,
    bestSnatch,
    bestCleanJerk,
    groupDone,
    sortName: `${athlete?.lastName || ""} ${athlete?.firstName || ""}`.trim(),
    flagUrl: athlete?.flagUrl || athlete?.flagURL || getFlagUrl(teamName, true),
    scoreMetric: computeScoreMetric(athlete, championship?.teamScoringSystem, competitionDate, scoringConfig),
    mixedScoreMetric: computeScoreMetric(athlete, championship?.mixedTeamScoringSystem, competitionDate, scoringConfig),
    primaryRank: getPrimaryRank(participation, "TOTAL")
  };
}
function buildSectionCandidates(databaseState, championshipName, championship, sectionType, categoryCodeToChampionshipName, doneSessions, scoringConfig) {
  const competitionDate = getCompetitionDate(databaseState);
  const candidates = [];
  for (const athlete of databaseState?.athletes || []) {
    const athleteGender = normalizeGender$1(athlete?.gender);
    if ((sectionType === "M" || sectionType === "F") && athleteGender !== sectionType) {
      continue;
    }
    const participation = getParticipationForChampionship(athlete, championshipName, categoryCodeToChampionshipName);
    if (!participation) {
      continue;
    }
    let eligible = false;
    if (sectionType === "MF") {
      eligible = championship?.explicitMixedTeamMembers ? participation.mixedTeamMember === true : participation.teamMember === true;
    } else {
      eligible = participation.teamMember === true;
    }
    if (!eligible) {
      continue;
    }
    const candidate = createCandidate(athlete, participation, championship, competitionDate, doneSessions, scoringConfig);
    if (!candidate) {
      continue;
    }
    candidate.scoreMetric = sectionType === "MF" ? candidate.mixedScoreMetric : computeScoreMetric(athlete, championship?.teamScoringSystem, competitionDate, scoringConfig);
    candidates.push(candidate);
  }
  return candidates;
}
function buildTeamRows(sectionCandidates, sectionType, championship, mode, onlyTotalPoints = false) {
  const teamMap = /* @__PURE__ */ new Map();
  for (const candidate of sectionCandidates) {
    if (!teamMap.has(candidate.teamName)) {
      teamMap.set(candidate.teamName, []);
    }
    teamMap.get(candidate.teamName).push(candidate);
  }
  const rows = [];
  for (const [teamName, candidates] of teamMap.entries()) {
    const rosterSize = candidates.length;
    const countDenominator = getSectionDenominator(sectionType, championship, rosterSize);
    const pointOrder = [...candidates].sort(comparePointCandidates);
    const scoreOrder = [...candidates].sort(compareScoreCandidates);
    if (mode === "points") {
      const selectedCandidates = selectCandidates(pointOrder, sectionType, championship);
      const doneSelectedCount = selectedCandidates.filter((candidate) => candidate.groupDone).length;
      const pointTotals = selectedCandidates.reduce((totals, candidate) => {
        if (!candidate.groupDone) {
          return totals;
        }
        const values = buildPointValues(candidate, championship);
        totals.snatchPoints += values.snatchPoints;
        totals.cjPoints += values.cjPoints;
        totals.totalPoints += values.totalPoints;
        totals.confirmedPoints += onlyTotalPoints || !championship?.snatchCJTotalMedals ? values.totalPoints : values.combinedPoints;
        return totals;
      }, {
        snatchPoints: 0,
        cjPoints: 0,
        totalPoints: 0,
        confirmedPoints: 0
      });
      rows.push({
        teamName,
        flagUrl: candidates[0]?.flagUrl || null,
        countNumerator: doneSelectedCount,
        countDenominator,
        isMultiMedals: championship?.snatchCJTotalMedals === true,
        confirmedPoints: pointTotals.confirmedPoints,
        snatchPoints: pointTotals.snatchPoints,
        cjPoints: pointTotals.cjPoints,
        totalPoints: pointTotals.totalPoints,
        sortValue: pointTotals.confirmedPoints,
        stableName: teamName
      });
      continue;
    }
    const liveSelected = selectCandidates(scoreOrder, sectionType, championship);
    const confirmedSelected = selectCandidates(scoreOrder.filter((candidate) => candidate.groupDone), sectionType, championship);
    const liveScore = liveSelected.reduce((sum, candidate) => sum + candidate.scoreMetric, 0);
    const confirmedScore = confirmedSelected.reduce((sum, candidate) => sum + candidate.scoreMetric, 0);
    const countNumerator = liveSelected.filter((candidate) => candidate.scoreMetric > 0).length;
    rows.push({
      teamName,
      flagUrl: candidates[0]?.flagUrl || null,
      countNumerator,
      countDenominator,
      liveScore,
      confirmedScore,
      sortValue: confirmedScore,
      stableName: teamName
    });
  }
  rows.sort((left, right) => {
    if (right.sortValue !== left.sortValue) {
      return right.sortValue - left.sortValue;
    }
    return left.stableName.localeCompare(right.stableName, void 0, { sensitivity: "base" });
  });
  while (rows.length < TEMPORARY_MIN_TEAMS_PER_SECTION) {
    const index = rows.length + 1;
    rows.push({
      teamName: `Demo Team ${String(index).padStart(2, "0")}`,
      flagUrl: null,
      countNumerator: 0,
      countDenominator: 0,
      isMultiMedals: championship?.snatchCJTotalMedals === true,
      confirmedPoints: 0,
      snatchPoints: 0,
      cjPoints: 0,
      totalPoints: 0,
      liveScore: 0,
      confirmedScore: 0,
      sortValue: Number.NEGATIVE_INFINITY,
      stableName: `zz-demo-team-${String(index).padStart(2, "0")}`,
      isDummy: true
    });
  }
  return rows.map((row, index) => ({
    ...row,
    rank: index + 1
  }));
}
function buildPagesForSection(sectionRows, championshipName, sectionType, locale, options) {
  if (sectionRows.length === 0) {
    return [];
  }
  const sectionInfo = SECTION_CONFIG[sectionType];
  const pageSize = Math.max(1, parseNumber(options?.pageSize) || DEFAULT_PAGE_SIZE);
  const teamLimit = Math.max(0, parseNumber(options?.teamLimit) || 0);
  const limitedRows = teamLimit > 0 ? sectionRows.slice(0, teamLimit) : sectionRows;
  const pageCount = Math.ceil(limitedRows.length / pageSize);
  const mode = sectionRows[0]?.liveScore != null ? "score" : "points";
  const sectionLabel = `${championshipName} ${sectionInfo.label}`;
  const headers = buildHeaders(locale);
  return Array.from({ length: pageCount }, (_, pageIndex) => ({
    pageKey: `${championshipName}-${sectionType}-${pageIndex + 1}`,
    championshipName,
    sectionType,
    sectionLabel,
    sectionColorVariant: sectionInfo.variant,
    pageNumber: pageIndex + 1,
    pageCount,
    headers,
    mode,
    onlyTotalPoints: options?.onlyTotalPoints === true,
    rows: limitedRows.slice(pageIndex * pageSize, (pageIndex + 1) * pageSize)
  }));
}
function hasMixedConfiguration(championship) {
  return Boolean(
    championship?.mixedTeamEnabled || championship?.explicitMixedTeamMembers || championship?.mixedTeamScoringSystem || positiveCap(championship?.mixedBestN) != null || positiveCap(championship?.mixedMensBestN) != null || positiveCap(championship?.mixedWomensBestN) != null
  );
}
function getScoreboardData$2(_fopName = "*", options = {}) {
  const databaseState = competitionHub.getDatabaseState();
  const locale = options?.lang || options?.language || "en";
  const headers = buildHeaders(locale);
  const competitionSinclairYear = getCompetitionSinclairYear$1(databaseState);
  const scoringConfig = {
    sinclairYear: competitionSinclairYear,
    smhfOverrideSinclairYear: resolveSinclairYearOption$1(options?.smhfOverrideSinclairYear, competitionSinclairYear),
    smhfAgeFactorYear: normalizeMastersAgeFactorYear(options?.smhfAgeFactorYear, DEFAULT_SMHF_AGE_FACTOR_YEAR$1)
  };
  if (!databaseState?.athletes || !databaseState?.championshipMap) {
    return {
      scoreboardName: "Team Rankings",
      competition: { name: databaseState?.competition?.competitionName || "Competition" },
      status: "waiting",
      message: headers.waitingForData,
      headers,
      options: {
        smhfOverrideSinclairYear: scoringConfig.smhfOverrideSinclairYear,
        smhfAgeFactorYear: scoringConfig.smhfAgeFactorYear,
        pageSize: Math.max(1, parseNumber(options?.pageSize) || DEFAULT_PAGE_SIZE),
        pagePauseMs: Math.max(500, parseNumber(options?.pagePauseMs) || 5e3),
        sweepDurationMs: Math.max(200, parseNumber(options?.sweepDurationMs) || 1200),
        championships: [],
        teamLimit: Math.max(0, parseNumber(options?.teamLimit) || 0),
        onlyTotalPoints: options?.onlyTotalPoints === true || String(options?.onlyTotalPoints).toLowerCase() === "true"
      },
      pages: []
    };
  }
  const normalizedOptions = {
    smhfOverrideSinclairYear: scoringConfig.smhfOverrideSinclairYear,
    smhfAgeFactorYear: scoringConfig.smhfAgeFactorYear,
    pageSize: Math.max(1, parseNumber(options?.pageSize) || DEFAULT_PAGE_SIZE),
    pagePauseMs: Math.max(500, parseNumber(options?.pagePauseMs) || 5e3),
    sweepDurationMs: Math.max(200, parseNumber(options?.sweepDurationMs) || 1200),
    championships: parseChampionshipFilter(options?.championships),
    teamLimit: Math.max(0, parseNumber(options?.teamLimit) || 0),
    onlyTotalPoints: options?.onlyTotalPoints === true || String(options?.onlyTotalPoints).toLowerCase() === "true"
  };
  const cacheKey = JSON.stringify({
    lastUpdate: databaseState?.lastUpdate || 0,
    checksum: databaseState?.databaseChecksum || null,
    locale,
    normalizedOptions: {
      sinclairYear: scoringConfig.sinclairYear,
      smhfOverrideSinclairYear: normalizedOptions.smhfOverrideSinclairYear,
      smhfAgeFactorYear: normalizedOptions.smhfAgeFactorYear,
      pageSize: normalizedOptions.pageSize,
      pagePauseMs: normalizedOptions.pagePauseMs,
      sweepDurationMs: normalizedOptions.sweepDurationMs,
      championships: normalizedOptions.championships ? [...normalizedOptions.championships] : null,
      teamLimit: normalizedOptions.teamLimit,
      onlyTotalPoints: normalizedOptions.onlyTotalPoints
    }
  });
  if (rankingsCache.has(cacheKey)) {
    return rankingsCache.get(cacheKey);
  }
  const { categoryCodeToChampionshipName, activeChampionshipNames } = buildCategoryCodeMap(databaseState);
  const doneSessions = buildDoneSessionSet(databaseState);
  const selectedChampionshipNames = normalizedOptions.championships ? activeChampionshipNames.filter((name) => normalizedOptions.championships.has(name)) : activeChampionshipNames;
  const pages = [];
  for (const championshipName of selectedChampionshipNames) {
    const championship = databaseState.championshipMap[championshipName];
    if (!championship) {
      continue;
    }
    for (const sectionType of ["M", "F"]) {
      const candidates = buildSectionCandidates(databaseState, championshipName, championship, sectionType, categoryCodeToChampionshipName, doneSessions, scoringConfig);
      if (candidates.length === 0) {
        continue;
      }
      const mode = getScoreMode(sectionType, championship);
      const rows = buildTeamRows(candidates, sectionType, championship, mode, normalizedOptions.onlyTotalPoints);
      pages.push(...buildPagesForSection(rows, championshipName, sectionType, locale, normalizedOptions));
    }
    if (!hasMixedConfiguration(championship)) {
      continue;
    }
    const mixedCandidates = buildSectionCandidates(databaseState, championshipName, championship, "MF", categoryCodeToChampionshipName, doneSessions, scoringConfig);
    if (mixedCandidates.length === 0) {
      continue;
    }
    const mixedMode = getScoreMode("MF", championship);
    const mixedRows = buildTeamRows(mixedCandidates, "MF", championship, mixedMode, normalizedOptions.onlyTotalPoints);
    pages.push(...buildPagesForSection(mixedRows, championshipName, "MF", locale, normalizedOptions));
  }
  const result = {
    scoreboardName: "Team Rankings",
    competition: {
      name: databaseState?.competition?.competitionName || "Competition"
    },
    status: pages.length > 0 ? "ready" : "waiting",
    message: pages.length > 0 ? null : headers.waitingForData,
    headers,
    options: {
      smhfOverrideSinclairYear: normalizedOptions.smhfOverrideSinclairYear,
      smhfAgeFactorYear: normalizedOptions.smhfAgeFactorYear,
      pageSize: normalizedOptions.pageSize,
      pagePauseMs: normalizedOptions.pagePauseMs,
      sweepDurationMs: normalizedOptions.sweepDurationMs,
      championships: selectedChampionshipNames,
      teamLimit: normalizedOptions.teamLimit,
      onlyTotalPoints: normalizedOptions.onlyTotalPoints
    },
    pages,
    lastUpdate: databaseState?.lastUpdate || Date.now()
  };
  rankingsCache.set(cacheKey, result);
  return result;
}
const __vite_glob_1_11 = /* @__PURE__ */ Object.freeze(/* @__PURE__ */ Object.defineProperty({
  __proto__: null,
  default: getScoreboardData$2,
  getScoreboardData: getScoreboardData$2
}, Symbol.toStringTag, { value: "Module" }));
const TEXTS = {
  "Tracker.TeamExport.Title": "Export Team Results",
  "Tracker.TeamExport.Settings": "Export Settings",
  "Tracker.TeamExport.Platform": "Platform",
  "Tracker.TeamExport.ScoringSystem": "Scoring System",
  "Tracker.TeamExport.Gender": "Gender",
  "Tracker.TeamExport.Men": "Men",
  "Tracker.TeamExport.Women": "Women",
  "Tracker.TeamExport.Mixed": "Mixed",
  "Tracker.TeamExport.Current": "Current",
  "Tracker.TeamExport.TeamPoints": "Team Points",
  "Tracker.TeamExport.Athletes": "Exported Athletes",
  "Tracker.TeamExport.AllAthletes": "All the athletes",
  "Tracker.TeamExport.ScoringAthletes": "Only the athletes included in the team score",
  "Tracker.TeamExport.BestScores": "Best Scores per Team",
  "Tracker.TeamExport.BestMixed": "{0} men and {1} women",
  "Tracker.TeamExport.ByGender": "According to the options",
  "Tracker.TeamExport.ScoreboardFormat": "Scoreboard Format",
  "Tracker.TeamExport.ScoreboardHelp": "The athletes grouped by team, with the score of each team",
  "Tracker.TeamExport.FlatFormat": "Simple Table",
  "Tracker.TeamExport.FlatHelp": "One row per athlete, sorted by team",
  "Tracker.TeamExport.Generating": "Creating the Excel file…",
  "Tracker.TeamExport.Done": "The file was downloaded",
  "Tracker.TeamExport.Failed": "The file could not be created: {0}",
  "Tracker.TeamExport.Notes": "Notes",
  "Tracker.TeamExport.NotePredicted": "The predicted totals and scores are not in the files.",
  "Tracker.TeamExport.NoteAttempts": "Good lifts are in bold, and failed attempts are crossed out."
};
let _customCalculateScore = null;
const teamScoreboardCache = /* @__PURE__ */ new Map();
registerCache$1(teamScoreboardCache);
const lastKnownGenderByFop = /* @__PURE__ */ new Map();
function normalizeKey(value) {
  if (value === void 0 || value === null) return "";
  return String(value).trim();
}
const DEFAULT_SINCLAIR_YEAR = 2024;
const DEFAULT_SMHF_SINCLAIR_YEAR = 2020;
const DEFAULT_SMHF_AGE_FACTOR_YEAR = 2020;
function getCompetitionSinclairYear(databaseState) {
  return normalizeSinclairYear(databaseState?.competition?.sinclairYear, DEFAULT_SINCLAIR_YEAR);
}
function resolveSinclairYearOption(optionValue, competitionYear, fallbackYear = competitionYear) {
  const normalizedOption = String(optionValue ?? "").trim();
  if (!normalizedOption || normalizedOption.toLowerCase() === "competition") {
    return competitionYear;
  }
  const parsedYear = Number.parseInt(normalizedOption, 10);
  return normalizeSinclairYear(parsedYear, fallbackYear);
}
function defaultCalculateScore(total, bw, gender, age, system = "Sinclair", scoringConfig = {}) {
  if (!total || total <= 0 || !bw || bw <= 0 || !gender) return 0;
  const normalizedGender = gender === "M" || gender === "F" ? gender : gender.startsWith("M") ? "M" : "F";
  const {
    sinclairYear = DEFAULT_SINCLAIR_YEAR,
    smhfOverrideSinclairYear = DEFAULT_SMHF_SINCLAIR_YEAR,
    smhfAgeFactorYear = DEFAULT_SMHF_AGE_FACTOR_YEAR
  } = scoringConfig;
  switch (system) {
    case "SMHF":
      return calculateSinclairMasters(total, bw, normalizedGender, age, smhfOverrideSinclairYear, smhfAgeFactorYear);
    case "Q-Points":
      return calculateQPoints(total, bw, normalizedGender, 0);
    case "Q-Masters":
      return calculateQPoints(total, bw, normalizedGender, age);
    case "GAMX":
      return calculateGamx(normalizedGender, bw, total, Variant.SENIOR, null);
    case "GAMX-M":
      return calculateGamx(normalizedGender, bw, total, Variant.MASTERS, age);
    case "GAMX-A":
      return calculateGamx(normalizedGender, bw, total, Variant.AGE_ADJUSTED, age);
    case "GAMX-U":
      return calculateGamx(normalizedGender, bw, total, Variant.U17, age);
    case "Sinclair":
    default:
      return calculateSinclair(total, bw, normalizedGender, sinclairYear);
  }
}
function calculateScoreWithContext(total, bw, gender, age, system, context, customCalculateScore) {
  if (customCalculateScore) {
    const customResult = customCalculateScore(total, bw, gender, age, system, context);
    if (customResult !== null) {
      return customResult;
    }
  }
  return defaultCalculateScore(total, bw, gender, age, system, context?.scoringConfig);
}
function normalizeGender(g) {
  if (g === void 0 || g === null) return null;
  const s = String(g).trim().toLowerCase();
  if (s === "m" || s === "male" || s === "men") return "M";
  if (s === "f" || s === "female" || s === "women") return "F";
  return null;
}
function getDatabaseState() {
  return competitionHub.getDatabaseState();
}
function getFopUpdate(fopName = "A") {
  return competitionHub.getFopUpdate({ fopName });
}
function getSessionAthletes(fopName) {
  return competitionHub.getSessionAthletes({ fopName }) || [];
}
function countCompletedSnatches(athlete) {
  if (!athlete?.sattempts || !Array.isArray(athlete.sattempts)) return 0;
  let count = 0;
  for (const a of athlete.sattempts) {
    if (!a) continue;
    const status = (a.liftStatus || a.status || "").toString().toLowerCase();
    if (status === "good" || status === "bad") count++;
  }
  return count;
}
function countCompletedCleanJerks(athlete) {
  if (!athlete?.cattempts || !Array.isArray(athlete.cattempts)) return 0;
  let count = 0;
  for (const a of athlete.cattempts) {
    if (!a) continue;
    const status = (a.liftStatus || a.status || "").toString().toLowerCase();
    if (status === "good" || status === "bad") count++;
  }
  return count;
}
function isAthleteDoneLifting(athlete) {
  if (!athlete) return false;
  const totalAttemptsDone = countCompletedSnatches(athlete) + countCompletedCleanJerks(athlete);
  return totalAttemptsDone >= 6 || hasBombedOut(athlete);
}
function hasBombedOut(athlete) {
  if (!athlete) return false;
  if (Array.isArray(athlete.sattempts) && athlete.sattempts.length >= 3) {
    let completedCount = 0;
    let successCount = 0;
    for (let i = 0; i < 3; i++) {
      const a = athlete.sattempts[i];
      if (!a) continue;
      const status = (a.liftStatus || a.status || "").toString().toLowerCase();
      if (status === "good" || status === "bad") {
        completedCount++;
        if (status === "good") successCount++;
      }
    }
    if (completedCount === 3 && successCount === 0) {
      return true;
    }
  }
  if (Array.isArray(athlete.cattempts) && athlete.cattempts.length >= 3) {
    let completedCount = 0;
    let successCount = 0;
    for (let i = 0; i < 3; i++) {
      const a = athlete.cattempts[i];
      if (!a) continue;
      const status = (a.liftStatus || a.status || "").toString().toLowerCase();
      if (status === "good" || status === "bad") {
        completedCount++;
        if (status === "good") successCount++;
      }
    }
    if (completedCount === 3 && successCount === 0) {
      return true;
    }
  }
  return false;
}
function getNextRequest(attempts) {
  if (!Array.isArray(attempts)) return 0;
  for (const a of attempts) {
    if (!a) continue;
    const status = (a.liftStatus || a.status || "").toString().toLowerCase();
    if (status === "request" || status === "current" || status === "next") {
      const weight = parseInt(a.value ?? a.stringValue, 10);
      return isNaN(weight) ? 0 : weight;
    }
  }
  return 0;
}
function calculatePredictedIfNext(athlete) {
  if (!athlete) return 0;
  const bestSnatch = parseFormattedNumber(athlete.bestSnatch) || 0;
  const bestCJ = parseFormattedNumber(athlete.bestCleanJerk) || 0;
  const snatchesDone = countCompletedSnatches(athlete);
  const cjsDone = countCompletedCleanJerks(athlete);
  const totalAttemptsDone = snatchesDone + cjsDone;
  if (totalAttemptsDone >= 6) {
    return bestSnatch + bestCJ;
  }
  if (totalAttemptsDone >= 4 && totalAttemptsDone < 6) {
    const nextCJ = getNextRequest(athlete.cattempts);
    if (nextCJ > 0) {
      return bestSnatch + nextCJ;
    }
    return bestSnatch + bestCJ;
  }
  if (totalAttemptsDone === 3) {
    const firstCJ = getNextRequest(athlete.cattempts);
    if (firstCJ > 0) {
      return bestSnatch + firstCJ;
    }
    return bestSnatch;
  }
  if (totalAttemptsDone >= 1 && totalAttemptsDone < 3) {
    const nextSnatch = getNextRequest(athlete.sattempts);
    if (nextSnatch > 0) {
      return nextSnatch;
    }
    return bestSnatch;
  }
  if (totalAttemptsDone === 0) {
    const firstSnatch = getNextRequest(athlete.sattempts);
    if (firstSnatch > 0) {
      return firstSnatch;
    }
    return 0;
  }
  return bestSnatch + bestCJ;
}
function calculatePredictedTotal(athlete, includeCjDeclaration = true) {
  if (!athlete) return 0;
  const snatchesDone = countCompletedSnatches(athlete);
  countCompletedCleanJerks(athlete);
  if (snatchesDone < 3) {
    const nextSnatch = getNextRequest(athlete.sattempts);
    const bestSnatch = nextSnatch > 0 ? nextSnatch : parseFormattedNumber(athlete.bestSnatch) || 0;
    if (includeCjDeclaration) {
      const firstCJ = getNextRequest(athlete.cattempts);
      if (firstCJ > 0) {
        return bestSnatch + firstCJ;
      }
    }
    return bestSnatch;
  }
  return calculatePredictedIfNext(athlete);
}
function isDefinitiveTotalZero(athlete) {
  if (!athlete) return false;
  const total = parseFormattedNumber(athlete.total ?? athlete.displayTotal ?? 0);
  if (total !== 0) return false;
  const attempts = [];
  if (Array.isArray(athlete.sattempts)) attempts.push(...athlete.sattempts);
  if (Array.isArray(athlete.cattempts)) attempts.push(...athlete.cattempts);
  for (const a of attempts) {
    if (!a) return false;
    const status = (a.liftStatus || a.status || "").toString().toLowerCase();
    if (status === "request" || status === "empty" || status === "current" || status === "next") return false;
  }
  return true;
}
function teamAthleteFromSession(sessionAthlete, context = {}) {
  const { liftingOrder = null, bodyWeight = null, includeCjDeclaration = true } = context;
  const displayLiftingOrder = isAthleteDoneLifting(sessionAthlete) ? null : liftingOrder;
  const athleteBodyWeight = bodyWeight ?? sessionAthlete.bodyWeight ?? 0;
  const normalizedGender = normalizeGender(sessionAthlete.gender);
  const birthYear = parseInt(sessionAthlete.yearOfBirth || 0);
  const currentYear = (/* @__PURE__ */ new Date()).getFullYear();
  const age = birthYear > 0 ? currentYear - birthYear : 0;
  const bombed = hasBombedOut(sessionAthlete);
  const bestSnatchValue = parseFormattedNumber(sessionAthlete.bestSnatch);
  const bestCleanJerkValue = parseFormattedNumber(sessionAthlete.bestCleanJerk);
  const rawTotal = bestSnatchValue + bestCleanJerkValue;
  const hasResults = bestSnatchValue > 0 || bestCleanJerkValue > 0;
  const rawPredictedTotal = calculatePredictedTotal(sessionAthlete, includeCjDeclaration);
  const snatchRank = parseInt(sessionAthlete.snatchRank || 0);
  const cleanJerkRank = parseInt(sessionAthlete.cleanJerkRank || 0);
  const totalRank = parseInt(sessionAthlete.totalRank || 0);
  const definitiveZero = isDefinitiveTotalZero(sessionAthlete);
  const athleteKey = normalizeKey(sessionAthlete.key ?? sessionAthlete.athleteKey);
  return {
    // Original session athlete data (spread to preserve all fields)
    ...sessionAthlete,
    // Key for lookups (normalized)
    athleteKey,
    // Mark source
    _source: "session",
    _originalDto: sessionAthlete,
    // Body weight (may be enriched from database)
    bodyWeight: athleteBodyWeight,
    gender: normalizedGender,
    age,
    // Raw values (bombout NOT applied - that's done at display/scoring time)
    rawTotal,
    rawPredictedTotal,
    bombed,
    // Flag indicating if athlete bombed out (for enforceBombout to use)
    hasResults,
    isDefinitiveZero: definitiveZero,
    // Best lift values for reference
    bestSnatchValue,
    bestCleanJerkValue,
    // Enrichment: rank fields (for team points)
    snatchRank,
    cleanJerkRank,
    totalRank,
    // Enrichment: ordering
    liftingOrder: displayLiftingOrder,
    // Markers
    inCurrentSession: true
  };
}
function computeBestLift(attempts) {
  let best = 0;
  for (const attempt of attempts) {
    if (attempt === null || attempt === void 0 || attempt === "" || attempt === "-") continue;
    const val = parseInt(attempt, 10);
    if (isNaN(val) || val <= 0) continue;
    if (val > best) best = val;
  }
  return best;
}
function getLastRequestWeight(attempt) {
  if (!attempt) return null;
  const candidates = [
    attempt.change2,
    attempt.change1,
    attempt.declaration,
    attempt.automaticProgression
  ];
  for (const candidate of candidates) {
    if (candidate === null || candidate === void 0 || candidate === "") continue;
    const val = parseInt(candidate, 10);
    if (!isNaN(val) && val > 0) {
      return val;
    }
  }
  return null;
}
const NBSP = " ";
function buildFormattedAttempts(attemptDtos) {
  if (!Array.isArray(attemptDtos)) return [];
  let foundFirstRequest = false;
  return attemptDtos.map((dto) => {
    if (!dto) return { stringValue: NBSP, liftStatus: "empty" };
    if (dto.actualLift !== null && dto.actualLift !== void 0) {
      const val = parseInt(dto.actualLift, 10);
      if (!isNaN(val)) {
        if (val > 0) {
          return { stringValue: String(val), liftStatus: "good" };
        } else {
          const absVal = Math.abs(val);
          const displayVal = absVal === 0 ? "-" : String(absVal || dto.declaration || "-");
          return { stringValue: displayVal, liftStatus: "bad" };
        }
      }
    }
    const requestWeight = getLastRequestWeight(dto);
    if (requestWeight !== null) {
      if (!foundFirstRequest) {
        foundFirstRequest = true;
        return { stringValue: String(requestWeight), liftStatus: "request" };
      } else {
        return { stringValue: NBSP, liftStatus: "empty" };
      }
    }
    return { stringValue: NBSP, liftStatus: "empty" };
  });
}
function teamAthleteFromDatabase(dbAthlete, context = {}) {
  const { liftingOrder = null, includeCjDeclaration = true } = context;
  if (!dbAthlete) return null;
  normalizeGender(dbAthlete.gender);
  const athleteBodyWeight = parseFormattedNumber(dbAthlete.bodyWeight) || 0;
  const birthYear = parseInt(dbAthlete.yearOfBirth || 0);
  const currentYear = (/* @__PURE__ */ new Date()).getFullYear();
  const age = birthYear > 0 ? currentYear - birthYear : 0;
  (dbAthlete.lastName || "").toUpperCase();
  const firstName = dbAthlete.firstName || "";
  const displayLastName = (dbAthlete.preferredLastName || dbAthlete.lastName || "").toUpperCase();
  const displayFirstName = dbAthlete.preferredFirstName || firstName;
  const fullName = displayLastName && displayFirstName ? `${displayLastName}, ${displayFirstName}` : displayLastName || displayFirstName;
  const teamName = dbAthlete.teamName || competitionHub.getTeamNameById({ teamId: dbAthlete.team }) || "";
  const participations = dbAthlete.participations || [];
  const firstParticipation = participations[0] || {};
  const snatchRank = parseInt(firstParticipation.snatchRank, 10) || 0;
  const cleanJerkRank = parseInt(firstParticipation.cleanJerkRank, 10) || 0;
  const totalRank = parseInt(firstParticipation.totalRank, 10) || 0;
  const championshipType = firstParticipation.championshipType || "";
  const snatchAttempts = [
    { declaration: dbAthlete.snatch1Declaration, change1: dbAthlete.snatch1Change1, change2: dbAthlete.snatch1Change2, actualLift: dbAthlete.snatch1ActualLift, automaticProgression: dbAthlete.snatch1AutomaticProgression },
    { declaration: dbAthlete.snatch2Declaration, change1: dbAthlete.snatch2Change1, change2: dbAthlete.snatch2Change2, actualLift: dbAthlete.snatch2ActualLift, automaticProgression: dbAthlete.snatch2AutomaticProgression },
    { declaration: dbAthlete.snatch3Declaration, change1: dbAthlete.snatch3Change1, change2: dbAthlete.snatch3Change2, actualLift: dbAthlete.snatch3ActualLift, automaticProgression: dbAthlete.snatch3AutomaticProgression }
  ];
  const sattempts = buildFormattedAttempts(snatchAttempts);
  const cjAttempts = [
    { declaration: dbAthlete.cleanJerk1Declaration, change1: dbAthlete.cleanJerk1Change1, change2: dbAthlete.cleanJerk1Change2, actualLift: dbAthlete.cleanJerk1ActualLift, automaticProgression: dbAthlete.cleanJerk1AutomaticProgression },
    { declaration: dbAthlete.cleanJerk2Declaration, change1: dbAthlete.cleanJerk2Change1, change2: dbAthlete.cleanJerk2Change2, actualLift: dbAthlete.cleanJerk2ActualLift, automaticProgression: dbAthlete.cleanJerk2AutomaticProgression },
    { declaration: dbAthlete.cleanJerk3Declaration, change1: dbAthlete.cleanJerk3Change1, change2: dbAthlete.cleanJerk3Change2, actualLift: dbAthlete.cleanJerk3ActualLift, automaticProgression: dbAthlete.cleanJerk3AutomaticProgression }
  ];
  const cattempts = buildFormattedAttempts(cjAttempts);
  const bestSnatch = computeBestLift([
    dbAthlete.snatch1ActualLift,
    dbAthlete.snatch2ActualLift,
    dbAthlete.snatch3ActualLift
  ]);
  const bestCleanJerk = computeBestLift([
    dbAthlete.cleanJerk1ActualLift,
    dbAthlete.cleanJerk2ActualLift,
    dbAthlete.cleanJerk3ActualLift
  ]);
  const normalizedAthlete = {
    sattempts,
    cattempts,
    bestSnatch,
    bestCleanJerk
  };
  const displayLiftingOrder = isAthleteDoneLifting(normalizedAthlete) ? null : liftingOrder;
  const bombed = hasBombedOut(normalizedAthlete);
  const rawTotal = bestSnatch + bestCleanJerk;
  const hasResults = bestSnatch > 0 || bestCleanJerk > 0;
  const rawPredictedTotal = calculatePredictedTotal(normalizedAthlete, includeCjDeclaration);
  const definitiveZero = isDefinitiveTotalZero(normalizedAthlete);
  const athleteKey = normalizeKey(dbAthlete.key);
  const categoryDisplay = (dbAthlete.categoryCode || "").replace(/_/g, " ");
  return {
    // Key for lookups (OWLCMS unique identifier)
    key: dbAthlete.key,
    athleteKey,
    // Computed display fields (matching session athlete format)
    fullName,
    firstName: dbAthlete.firstName,
    lastName: dbAthlete.lastName,
    membership: dbAthlete.membership || "",
    teamName,
    // Resolved from team ID using hub's indexed teams
    team: dbAthlete.team,
    // Original team ID
    startNumber: dbAthlete.startNumber,
    lotNumber: dbAthlete.lotNumber,
    category: categoryDisplay,
    categoryName: categoryDisplay,
    gender: dbAthlete.gender,
    bodyWeight: athleteBodyWeight,
    yearOfBirth: dbAthlete.yearOfBirth || "",
    sessionName: dbAthlete.sessionName || "",
    // Computed attempts arrays (same format as session athlete)
    sattempts,
    cattempts,
    // Mark source
    _source: "database",
    _originalDto: dbAthlete,
    // Body weight (may be enriched from database)
    // gender already included above
    age,
    // Computed from birth year
    // Raw values (bombout NOT applied - that's done at display/scoring time)
    rawTotal,
    rawPredictedTotal,
    bombed,
    // Flag indicating if athlete bombed out (for enforceBombout to use)
    hasResults,
    isDefinitiveZero: definitiveZero,
    // Best lift values for reference
    bestSnatchValue: bestSnatch,
    bestCleanJerkValue: bestCleanJerk,
    // Legacy aliases for compatibility
    bestSnatch,
    bestCleanJerk,
    // Enrichment: rank fields (from first participation - for team points)
    snatchRank,
    cleanJerkRank,
    totalRank,
    championshipType,
    // Enrichment: ordering
    liftingOrder: displayLiftingOrder,
    // Markers
    inCurrentSession: false
  };
}
function computeScore(total, bodyWeight, gender, scoringSystem, age = 0, athlete = null, scoringConfig = {}) {
  if (!total || total <= 0 || !bodyWeight || bodyWeight <= 0) return 0;
  const normalizedGender = normalizeGender(gender) || "M";
  const context = {
    athlete: athlete || {},
    hub: competitionHub,
    scoringConfig
  };
  return calculateScoreWithContext(total, bodyWeight, normalizedGender, age, scoringSystem, context, _customCalculateScore);
}
function formatScore(score, scoringSystem) {
  if (!score || score <= 0 || !Number.isFinite(score)) return "-";
  if (scoringSystem === "PDC") {
    return score.toFixed(2);
  }
  return score.toFixed(3);
}
function computeAthleteScoring(athlete, context = {}) {
  if (!athlete) return athlete;
  const {
    enforceBombout = false,
    scoringSystem = "Sinclair",
    scoringConfig = {}
  } = context;
  const { rawTotal = 0, rawPredictedTotal = 0, bombed = false, bodyWeight = 0, gender = "M", age = 0 } = athlete;
  const actualTotal = enforceBombout && bombed ? 0 : rawTotal;
  const predictedTotal = enforceBombout && bombed ? 0 : rawPredictedTotal;
  const actualScore = computeScore(actualTotal, bodyWeight, gender, scoringSystem, age, athlete, scoringConfig);
  const nextScore = computeScore(predictedTotal, bodyWeight, gender, scoringSystem, age, athlete, scoringConfig);
  const displayTotal = actualTotal > 0 ? String(actualTotal) : "-";
  const displayScore = actualScore > 0 ? formatScore(actualScore, scoringSystem) : "-";
  const displayNextScore = nextScore > 0 ? formatScore(nextScore, scoringSystem) : "-";
  let displayInfo = athlete.displayInfo;
  if (!displayInfo || athlete._source === "database") {
    displayInfo = buildDisplayInfo(athlete, displayTotal);
  }
  return {
    ...athlete,
    // Computed totals (bombout applied if enforced)
    total: actualTotal,
    actualTotal,
    predictedTotal,
    nextTotal: predictedTotal,
    // Legacy alias
    // Computed scores
    actualScore,
    nextScore,
    // Display values
    displayTotal,
    displayScore,
    displayNextScore,
    displayInfo
  };
}
function buildDisplayInfo(athlete, displayTotal) {
  const mapAttemptsToDisplayInfo = (attempts) => {
    return (attempts || []).map((attempt) => {
      if (!attempt || !attempt.stringValue || attempt.stringValue === "-" || attempt.stringValue === " ") {
        return { value: null, status: null };
      }
      const status = attempt.liftStatus === "empty" ? null : attempt.liftStatus;
      return {
        value: attempt.stringValue,
        status
      };
    });
  };
  const displayInfoSattempts = mapAttemptsToDisplayInfo(athlete.sattempts);
  const displayInfoCattempts = mapAttemptsToDisplayInfo(athlete.cattempts);
  return {
    fullName: athlete.fullName || "",
    teamName: athlete.teamName || "",
    yearOfBirth: athlete.yearOfBirth || "",
    gender: athlete.gender || "",
    startNumber: String(athlete.startNumber || ""),
    lotNumber: String(athlete.lotNumber || ""),
    category: athlete.category || athlete.categoryName || "",
    sattempts: displayInfoSattempts,
    cattempts: displayInfoCattempts,
    bestSnatch: (athlete.bestSnatchValue || athlete.bestSnatch) > 0 ? String(athlete.bestSnatchValue || athlete.bestSnatch) : "-",
    bestCleanJerk: (athlete.bestCleanJerkValue || athlete.bestCleanJerk) > 0 ? String(athlete.bestCleanJerkValue || athlete.bestCleanJerk) : "-",
    total: displayTotal,
    sinclairRank: "-",
    classname: athlete.classname || "",
    session: athlete.sessionName || athlete.group || "",
    subCategory: "",
    flagURL: athlete.flagURL || "",
    flagClass: athlete.flagClass || "",
    teamLength: (athlete.teamName || "").length,
    custom1: "",
    custom2: "",
    membership: athlete.membership || ""
  };
}
function getAthleteMembership(athlete) {
  if (!athlete) return "";
  if (athlete.membership !== void 0 && athlete.membership !== null) {
    return String(athlete.membership);
  }
  if (athlete.displayInfo?.membership !== void 0 && athlete.displayInfo?.membership !== null) {
    return String(athlete.displayInfo.membership);
  }
  return "";
}
function getAthleteBodyWeight(athlete) {
  const bodyWeight = parseFormattedNumber(athlete?.bodyWeight);
  return bodyWeight > 0 ? bodyWeight : "";
}
function applyScoring(athletes, context = {}) {
  return athletes.map((a) => computeAthleteScoring(a, context));
}
function getAthleteScore(athlete) {
  if (!athlete) return 0;
  if (typeof athlete.actualScore === "number" && Number.isFinite(athlete.actualScore)) {
    return athlete.actualScore;
  }
  return 0;
}
function compareAthletesForTeamOrder(a, b) {
  const sessionA = (a.group || a.sessionName || "").toString();
  const sessionB = (b.group || b.sessionName || "").toString();
  if (sessionA !== sessionB) {
    return sessionA.localeCompare(sessionB, void 0, { numeric: true });
  }
  const startA = parseInt(a.startNumber, 10) || 999999;
  const startB = parseInt(b.startNumber, 10) || 999999;
  if (startA !== startB) {
    return startA - startB;
  }
  const lotA = parseInt(a.lotNumber, 10) || 999999;
  const lotB = parseInt(b.lotNumber, 10) || 999999;
  return lotA - lotB;
}
function getAthletePredictedScore(athlete) {
  if (!athlete) return 0;
  if (typeof athlete.nextScore === "number" && Number.isFinite(athlete.nextScore)) {
    return athlete.nextScore;
  }
  return parseFormattedNumber(athlete.nextScore) || 0;
}
function calculateAthleteTeamPoints(athlete, competition) {
  const tp1 = competition?.teamPoints1st || 28;
  const tp2 = competition?.teamPoints2nd || 25;
  const tp3 = competition?.teamPoints3rd || 23;
  const snatchCJTotal = competition?.snatchCJTotalMedals || false;
  const parseRank = (value) => {
    const n = parseInt(value, 10);
    return Number.isFinite(n) && n > 0 ? n : 0;
  };
  const snatchRank = parseRank(
    athlete.snatchRank ?? athlete.snatchRankSession ?? athlete.snatchRankInGroup ?? athlete.snatchSessionRank
  );
  const cleanJerkRank = parseRank(
    athlete.cleanJerkRank ?? athlete.cjRank ?? athlete.cleanJerkRankSession ?? athlete.cleanJerkRankInGroup
  );
  const totalRank = parseRank(
    athlete.totalRank ?? athlete.totalRankSession ?? athlete.totalRankInGroup ?? athlete.rankTotal ?? athlete.rank
  );
  if (!calculateAthleteTeamPoints._debugLogged) {
    logger.debug(`[TeamPoints DEBUG] Sample athlete keys with 'rank':`, Object.keys(athlete).filter((k) => k.toLowerCase().includes("rank")));
    logger.debug(`[TeamPoints DEBUG] snatchRank=${snatchRank}, cleanJerkRank=${cleanJerkRank}, totalRank=${totalRank}`);
    logger.debug(`[TeamPoints DEBUG] Raw values: athlete.snatchRank=${athlete.snatchRank}, athlete.totalRank=${athlete.totalRank}, athlete.championshipType=${athlete.championshipType}`);
    logger.debug(`[TeamPoints DEBUG] tp1=${tp1}, tp2=${tp2}, tp3=${tp3}, snatchCJTotal=${snatchCJTotal}`);
    calculateAthleteTeamPoints._debugLogged = true;
  }
  let points = 0;
  const bestSnatch = parseInt(athlete.bestSnatch) || 0;
  const bestCleanJerk = parseInt(athlete.bestCleanJerk) || 0;
  const total = parseInt(athlete.total) || 0;
  const teamMember = true;
  if (!calculateAthleteTeamPoints._loggedOnce) {
    logger.debug(`[TeamPoints] First athlete:`, {
      fullName: athlete.fullName,
      lastName: athlete.lastName,
      bestSnatch,
      bestCleanJerk,
      total,
      snatchRank,
      cleanJerkRank,
      totalRank
    });
    calculateAthleteTeamPoints._loggedOnce = true;
  }
  if (athlete.lastName?.includes("ALJASIM") || athlete.fullName?.includes("ALJASIM") || athlete.fullName?.includes("aljasim")) {
    logger.debug(`[TeamPoints ALJASIM]`, {
      fullName: athlete.fullName,
      lastName: athlete.lastName,
      snatchRank,
      cleanJerkRank,
      totalRank,
      bestSnatch,
      bestCleanJerk,
      total,
      tp1,
      tp2,
      tp3,
      snatchCJTotal
    });
  }
  if (snatchCJTotal) {
    const snatchPoints = calculateTeamPoints(snatchRank, bestSnatch, teamMember, tp1, tp2, tp3);
    const cjPoints = calculateTeamPoints(cleanJerkRank, bestCleanJerk, teamMember, tp1, tp2, tp3);
    const totalPoints = calculateTeamPoints(totalRank, total, teamMember, tp1, tp2, tp3);
    if (athlete.lastName?.includes("ALJASIM") || athlete.fullName?.includes("ALJASIM") || athlete.fullName?.includes("aljasim")) {
      logger.debug(`[TeamPoints ALJASIM CALC]`, { snatchPoints, cjPoints, totalPoints, sum: snatchPoints + cjPoints + totalPoints });
    }
    points += snatchPoints;
    points += cjPoints;
    points += totalPoints;
  } else {
    points += calculateTeamPoints(totalRank, total, teamMember, tp1, tp2, tp3);
  }
  return points;
}
function compareByScoreWithSessionTiebreaker(a, b, scoreFn) {
  const scoreA = scoreFn(a);
  const scoreB = scoreFn(b);
  if (scoreB !== scoreA) {
    return scoreB - scoreA;
  }
  const sessionA = (a.group || a.sessionName || "").toString();
  const sessionB = (b.group || b.sessionName || "").toString();
  return sessionA.localeCompare(sessionB, void 0, { numeric: true });
}
function findTopContributors(athletes, gender, scoreFn, topCounts = {}) {
  const { topM = 4, topF = 4, topMFm = 2, topMFf = 2 } = topCounts;
  let topContributors = [];
  if (gender === "MF") {
    const males = athletes.filter((a) => normalizeGender(a.gender) === "M");
    const females = athletes.filter((a) => normalizeGender(a.gender) === "F");
    males.sort((a, b) => compareByScoreWithSessionTiebreaker(a, b, scoreFn));
    females.sort((a, b) => compareByScoreWithSessionTiebreaker(a, b, scoreFn));
    topContributors = [...males.slice(0, topMFm), ...females.slice(0, topMFf)];
  } else if (gender === "F") {
    const byScore = [...athletes].sort((a, b) => compareByScoreWithSessionTiebreaker(a, b, scoreFn));
    topContributors = byScore.slice(0, topF);
  } else {
    const byScore = [...athletes].sort((a, b) => compareByScoreWithSessionTiebreaker(a, b, scoreFn));
    topContributors = byScore.slice(0, topM);
  }
  return new Set(
    topContributors.map((a) => normalizeKey(a.athleteKey ?? a.key)).filter(Boolean)
  );
}
function groupByTeams(teamAthletes, gender, headers, topCounts = {}, includeAllAthletes = false, competition = {}, options = {}) {
  const { topM = 4, topF = 4, topMFm = 2, topMFf = 2 } = topCounts;
  const keepFixedTeamOrder = options.fixedTeamOrder !== false && options.fixedTeamOrder !== "false";
  logger.debug(`[Team groupByTeams] Input: ${teamAthletes.length} athletes, gender filter: ${gender}, topCounts: M=${topM}, F=${topF}, MFm=${topMFm}, MFf=${topMFf}, includeAll=${includeAllAthletes}`);
  const athletesWithTeams = teamAthletes.filter((a) => {
    const teamName = (a.teamName ?? a.team ?? "").toString().trim();
    return teamName.length > 0;
  });
  logger.debug(`[Team groupByTeams] After team filter: ${athletesWithTeams.length} athletes with teams`);
  const filteredAthletes = gender !== "MF" ? athletesWithTeams.filter((a) => normalizeGender(a.gender) === gender) : athletesWithTeams;
  logger.debug(`[Team groupByTeams] After gender filter: ${filteredAthletes.length} athletes`);
  const teamMap = /* @__PURE__ */ new Map();
  filteredAthletes.forEach((athlete) => {
    const teamName = (athlete.teamName ?? athlete.team ?? "").toString().trim();
    if (!teamMap.has(teamName)) {
      teamMap.set(teamName, []);
    }
    teamMap.get(teamName).push(athlete);
  });
  const teams = Array.from(teamMap.entries()).map(([teamName, allTeamAthletes]) => {
    const athletes = allTeamAthletes.filter((a) => !a.isSpacer);
    const useTeamPoints = options.scoringSystem === "TeamPoints";
    const scoringFunction = useTeamPoints ? (athlete) => calculateAthleteTeamPoints(athlete, competition) : getAthleteScore;
    const actualTopContributors = findTopContributors(athletes, gender, scoringFunction, topCounts);
    const predictedTopContributors = useTeamPoints ? actualTopContributors : findTopContributors(athletes, gender, getAthletePredictedScore, topCounts);
    let teamScore = 0;
    let teamNextScore = 0;
    let count1st = 0, count2nd = 0, count3rd = 0, count4th = 0;
    athletes.forEach((a) => {
      const athleteKey = normalizeKey(a.athleteKey ?? a.key);
      if (actualTopContributors.has(athleteKey)) {
        const athletePoints = useTeamPoints ? calculateAthleteTeamPoints(a, competition) : getAthleteScore(a);
        teamScore += athletePoints;
        if (useTeamPoints) {
          const snatchCJTotal = competition?.snatchCJTotalMedals || false;
          const ranksToCount = snatchCJTotal ? [a.snatchRank, a.cleanJerkRank, a.totalRank] : [a.totalRank];
          ranksToCount.forEach((rank) => {
            const r = parseInt(rank, 10) || 0;
            if (r === 1) count1st++;
            else if (r === 2) count2nd++;
            else if (r === 3) count3rd++;
            else if (r === 4) count4th++;
          });
        }
      }
      if (predictedTopContributors.has(athleteKey)) {
        teamNextScore += useTeamPoints ? calculateAthleteTeamPoints(a, competition) : getAthletePredictedScore(a);
      }
    });
    if (useTeamPoints) {
      teamScore += count1st * 0.1 + count2nd * 0.01 + count3rd * 1e-3 + count4th * 1e-4;
    }
    const athletesWithHighlighting = athletes.map((a) => {
      const athleteKey = normalizeKey(a.athleteKey ?? a.key);
      const isActualContributor = actualTopContributors.has(athleteKey);
      const isPredictedContributor = predictedTopContributors.has(athleteKey);
      const includedInTeamScore = includeAllAthletes || isActualContributor;
      const includedInProjectedTeamScore = includeAllAthletes || isPredictedContributor;
      const athleteGender = normalizeGender(a.gender);
      const athleteTeamPoints = useTeamPoints ? calculateAthleteTeamPoints(a, competition) : a.teamPoints;
      const displayTeamPoints = athleteTeamPoints > 0 ? String(athleteTeamPoints) : "-";
      let scoreHighlightClass = "";
      if (!includeAllAthletes && isActualContributor) {
        if (gender === "MF") {
          scoreHighlightClass = athleteGender === "F" ? "top-contributor-f" : "top-contributor-m";
        } else {
          scoreHighlightClass = "top-contributor";
        }
      }
      let nextScoreHighlightClass = "";
      if (!includeAllAthletes && isPredictedContributor) {
        if (gender === "MF") {
          nextScoreHighlightClass = athleteGender === "F" ? "top-contributor-f" : "top-contributor-m";
        } else {
          nextScoreHighlightClass = "top-contributor";
        }
      }
      return {
        ...a,
        teamPoints: athleteTeamPoints,
        displayTeamPoints,
        includedInTeamScore,
        includedInProjectedTeamScore,
        scoreHighlightClass,
        nextScoreHighlightClass
      };
    });
    athletesWithHighlighting.sort(compareAthletesForTeamOrder);
    const contributorCount = actualTopContributors.size;
    let totalLabel;
    if (includeAllAthletes) {
      totalLabel = "";
    } else if (gender === "MF") {
      const template = headers?.topMFScores || "top {0}+{1} scores";
      totalLabel = template.replace("{0}", topMFm).replace("{1}", topMFf);
    } else if (gender === "F") {
      const template = headers?.topMScores || "top {0} scores";
      totalLabel = template.replace("{0}", topF);
    } else {
      const template = headers?.topMScores || "top {0} scores";
      totalLabel = template.replace("{0}", topM);
    }
    return {
      teamName,
      flagUrl: getFlagUrl$1({ teamName }),
      athletes: athletesWithHighlighting,
      athleteCount: athletes.length,
      // Label describing which athletes contribute to the team total
      totalLabel,
      teamScore,
      teamNextScore,
      contributorCount,
      contributorLabel: totalLabel
    };
  });
  if (keepFixedTeamOrder) {
    teams.sort((a, b) => a.teamName.localeCompare(b.teamName, void 0, { sensitivity: "base" }));
  } else {
    teams.sort((a, b) => {
      const scoreDiff = b.teamScore - a.teamScore;
      if (scoreDiff !== 0) return scoreDiff;
      return b.teamNextScore - a.teamNextScore;
    });
  }
  return teams;
}
function getScoreboardData$1(fopName = "A", options = {}) {
  logger.debug(`[TeamScoreboard] ===== START getScoreboardData fop=${fopName}, scoringSystem=${options.scoringSystem} =====`);
  const fopUpdate = getFopUpdate(fopName);
  const databaseState = getDatabaseState();
  const showRecords = options.showRecords ?? false;
  const sortBy = "score";
  const currentAttemptInfo = options.currentAttemptInfo ?? true;
  const scoringSystem = options.scoringSystem || "Sinclair";
  const includeCjDeclaration = options.cjDecl ?? true;
  const showPredicted = scoringSystem === "TeamPoints" ? false : options.showPredicted ?? false;
  const topN = options.topN ?? 0;
  const language = options.lang || options.language || "no";
  const translations = competitionHub.getTranslations({ locale: language });
  const learningMode = process.env.LEARNING_MODE === "true" ? "enabled" : "disabled";
  const competitionSinclairYear = getCompetitionSinclairYear(databaseState);
  const scoringConfig = {
    sinclairYear: competitionSinclairYear,
    smhfOverrideSinclairYear: resolveSinclairYearOption(options.smhfOverrideSinclairYear, competitionSinclairYear, DEFAULT_SMHF_SINCLAIR_YEAR),
    smhfAgeFactorYear: normalizeMastersAgeFactorYear(options.smhfAgeFactorYear, DEFAULT_SMHF_AGE_FACTOR_YEAR)
  };
  const enforceBombout = options.enforceBombout ?? false;
  const includeAllAthletes = options.allAthletes === true || options.allAthletes === "true";
  const exportOnlyScoringAthletes = options.exportOnlyScoringAthletes !== false && options.exportOnlyScoringAthletes !== "false";
  const topCounts = includeAllAthletes ? {
    topM: 10,
    topF: 10,
    topMFm: 10,
    topMFf: 10
  } : {
    topM: parseInt(options.topM, 10) || 4,
    topF: parseInt(options.topF, 10) || 4,
    topMFm: parseInt(options.topMFm, 10) || 2,
    topMFf: parseInt(options.topMFf, 10) || 2
  };
  logger.debug(`[TeamScoreboard] includeAllAthletes=${includeAllAthletes}, topCounts: M=${topCounts.topM}, F=${topCounts.topF}, MFm=${topCounts.topMFm}, MFf=${topCounts.topMFf}`);
  const sessionStatus = competitionHub.getSessionStatus({ fopName });
  let helperDetectedGender = "unknown";
  let helperDetectedAthlete = null;
  const sessionAthletes = getSessionAthletes(fopName);
  if (sessionAthletes.length > 0) {
    helperDetectedAthlete = sessionAthletes.find((a) => a.fullName || a.startNumber) || sessionAthletes[0];
    helperDetectedGender = normalizeGender(helperDetectedAthlete?.gender) || normalizeGender(fopUpdate?.gender) || "unknown";
  } else {
    helperDetectedGender = normalizeGender(fopUpdate?.gender) || "unknown";
  }
  if (helperDetectedGender && helperDetectedGender !== "unknown") {
    lastKnownGenderByFop.set(fopName, helperDetectedGender);
  }
  const lastKnownGender = lastKnownGenderByFop.get(fopName);
  logger.debug(`[Team helpers] Detected session athlete: "${helperDetectedAthlete?.fullName || "none"}" gender: ${helperDetectedGender}, lastKnown: ${lastKnownGender || "none"}`);
  let noGenderHistory = false;
  let gender = "M";
  if (options.gender === true) {
    gender = "MF";
  } else if (typeof options.gender === "string") {
    const genderOption = String(options.gender).trim().toUpperCase();
    if (genderOption === "CURRENT") {
      if (helperDetectedGender && helperDetectedGender !== "unknown") {
        gender = helperDetectedGender;
      } else if (lastKnownGender) {
        gender = lastKnownGender;
      } else {
        noGenderHistory = true;
        gender = "M";
      }
    } else if (genderOption === "MF" || genderOption === "M" || genderOption === "F") {
      gender = genderOption === "MF" ? "MF" : normalizeGender(genderOption);
    } else {
      gender = normalizeGender(options.gender) || lastKnownGender || "M";
    }
  } else {
    if (helperDetectedGender && helperDetectedGender !== "unknown") {
      gender = helperDetectedGender;
    } else if (lastKnownGender) {
      gender = lastKnownGender;
    } else {
      noGenderHistory = true;
      gender = "M";
    }
  }
  const isExplicitMixedMode = typeof options.gender === "string" && String(options.gender).trim().toUpperCase() === "MF";
  const headers = {
    order: translations["Tracker.Order"] || translations.Start || translations.Order || "Order",
    membership: translations["Results.Membership"] || translations.Membership || "Membership",
    name: translations.Name || "Name",
    category: translations.Category || "Cat.",
    bodyWeight: translations["Results.BodyWeight"] || translations["Scoreboard.BodyWeight"] || translations.BodyWeight || "B.W.",
    birth: translations["Scoreboard.Birth"] || translations.Birth || "Born",
    team: translations.Team || "Team",
    snatch: translations.Snatch || "Snatch",
    cleanJerk: translations.Clean_and_Jerk || "Clean & Jerk",
    total: translations["Scoreboard.Total"] || translations.TOTAL || "Total",
    score: translations.Score || "Score",
    best: translations.Best || "✔",
    rank: translations.Rank || "Rank",
    session: translations["Tracker.Session"] || translations.Session || "Session",
    scoringSystem: translations["Tracker.ScoringSystem"] || translations.ScoringSystems || "Scoring System",
    // Translation templates for top scores labels
    topMScores: translations["Tracker.TopNScores"] || "top {0} scores",
    topMFScores: translations["Tracker.TopNPlusNScores"] || "top {0}+{1} scores",
    totalNextS: translations["Tracker.TotalNextScore"] || "Total Next S",
    scoreNextS: translations["Tracker.ScoreNextScore"] || "Score Next S",
    waitingForData: waitingMessage(language),
    noCompetitionData: waitingMessage(language),
    noAthleteLifting: translations["Tracker.NoAthleteLifting"] || "No athlete currently lifting"
  };
  if (!fopUpdate && !databaseState) {
    return {
      competition: { name: headers.noCompetitionData, fop: "unknown" },
      currentAthlete: null,
      timer: { state: "stopped", timeRemaining: 0 },
      sessionStatus: { isDone: false, sessionName: "", lastActivity: 0 },
      teams: [],
      headers,
      status: "waiting",
      message: headers.waitingForData,
      learningMode
    };
  }
  if (noGenderHistory && helperDetectedGender === "unknown" && (!databaseState?.athletes || databaseState.athletes.length === 0)) {
    logger.debug(`[Team helpers] No gender history, no active session, and no database data - showing minimal UI`);
    const { timer: timer2, breakTimer: breakTimer2 } = extractTimers(fopUpdate, language);
    const decision2 = extractDecisionState(fopUpdate);
    const { displayMode: displayMode2, displayClass: displayClass2, activeTimer: activeTimer2 } = computeDisplayMode(timer2, breakTimer2, decision2);
    const platformLabel = translations.Platform || "Platform";
    const platformSessionInfo = `${platformLabel} ${fopName}`;
    return {
      competition: {
        name: databaseState?.competition?.competitionName || fopUpdate?.competitionName || "Competition",
        fop: fopName,
        sessionInfo: platformSessionInfo,
        showWeight: false,
        showTimer: true,
        showLiftType: false
      },
      currentAthlete: null,
      timer: activeTimer2,
      breakTimer: breakTimer2,
      decision: decision2,
      displayMode: displayMode2,
      displayClass: displayClass2,
      sessionStatus: { isDone: false, sessionName: platformSessionInfo, lastActivity: 0 },
      teams: [],
      headers,
      hideHeaders: true,
      // Signal to hide table headers when no data
      status: "waiting_for_session",
      message: headers.noAthleteLifting || "No athlete currently lifting",
      hasCurrentAthlete: false,
      attemptBarClass: "hide-because-null-session",
      // Always hide when no active session
      gender,
      learningMode
    };
  }
  if (gender === "MF" && !isExplicitMixedMode && helperDetectedGender === "unknown" && databaseState?.athletes?.length > 0) {
    gender = "M";
    logger.debug(`[Team helpers] No active session, defaulting to M (show men from database)`);
  }
  const platformState = fopUpdate?.fopState || "INACTIVE";
  const hasActiveSession = platformState !== "INACTIVE";
  const sessionKeyState = fopUpdate?.sessionName != null && fopUpdate?.sessionName !== "" ? "session" : "no-session";
  const cacheKey = buildCacheKey({
    fopName,
    includeFop: true,
    opts: {
      gender,
      sessionKeyState,
      ...options,
      resolvedSinclairYear: scoringConfig.sinclairYear,
      resolvedSmhfOverrideSinclairYear: scoringConfig.smhfOverrideSinclairYear,
      resolvedSmhfAgeFactorYear: scoringConfig.smhfAgeFactorYear
    }
  });
  logger.debug(`[Team helpers] Cache check: key=${String(cacheKey).substring(0, 120)}..., gender=${gender}`);
  logger.debug(`[Team helpers] Debug state: fopState=${fopUpdate?.fopState}, currentAthleteKey=${fopUpdate?.currentAthleteKey}, sessionName=${fopUpdate?.sessionName}`);
  if (teamScoreboardCache.has(cacheKey)) {
    const cached = teamScoreboardCache.get(cacheKey);
    logger.debug(`[Team helpers] Cache HIT - returning cached data with ${cached.teams?.length || 0} teams`);
    let sessionStatusMessage2 = null;
    if (sessionStatus.isDone && fopUpdate?.fullName) {
      sessionStatusMessage2 = (fopUpdate.fullName || "").replace(/&ndash;/g, "–").replace(/&mdash;/g, "—");
    }
    const { timer: timer2, breakTimer: breakTimer2 } = extractTimers(fopUpdate, language);
    const decision2 = extractDecisionState(fopUpdate);
    const { displayMode: displayMode2, displayClass: displayClass2, activeTimer: activeTimer2 } = computeDisplayMode(timer2, breakTimer2, decision2);
    const attemptBarClass2 = computeAttemptBarVisibility$1(fopUpdate);
    const hasCurrentAthleteFlag2 = hasCurrentAthlete$1(fopUpdate, sessionStatus);
    logAttemptBarDebug(fopUpdate, sessionStatus, "Team helpers [cache HIT]");
    const currentAttempt2 = extractCurrentAttempt(fopUpdate, language);
    const mode2 = fopUpdate?.mode || "WAIT";
    const breakTitle2 = isBreakMode$1(mode2) ? inferGroupName$1(fopUpdate, language) : null;
    const liftTypeKey2 = fopUpdate?.liftTypeKey || "Snatch";
    const liftType2 = liftTypeKey2 === "Snatch" ? "snatch" : "cleanJerk";
    const hasSessionName = fopUpdate?.sessionName != null && fopUpdate?.sessionName !== "";
    const sessionInfo2 = hasSessionName ? buildSessionInfo(fopUpdate, language) : "&nbsp;";
    const hasCurrentAthleteForCompetition = hasCurrentAthlete$1(fopUpdate, sessionStatus);
    return {
      ...cached,
      competition: {
        name: fopUpdate?.competitionName || databaseState?.competition?.name || "Competition",
        fop: fopName,
        state: platformState,
        session: hasSessionName ? fopUpdate?.sessionName || "" : "",
        liftType: hasActiveSession ? liftType2 : null,
        sessionInfo: sessionInfo2,
        // Visibility flags - must match cache miss path
        showWeight: hasCurrentAthleteForCompetition,
        showTimer: hasActiveSession,
        showLiftType: hasActiveSession
      },
      currentAttempt: currentAttempt2,
      breakTitle: breakTitle2,
      timer: activeTimer2,
      breakTimer: breakTimer2,
      displayMode: displayMode2,
      displayClass: displayClass2,
      decision: decision2,
      sessionStatus,
      sessionStatusMessage: sessionStatusMessage2,
      isBreak: fopUpdate?.break === "true" || isBreakMode$1(mode2),
      hasCurrentAthlete: hasCurrentAthleteFlag2,
      attemptBarClass: attemptBarClass2,
      learningMode
    };
  }
  logger.debug(`[Team helpers] Cache MISS - computing data for gender=${gender}`);
  const liftTypeKey = fopUpdate?.liftTypeKey || "Snatch";
  const liftType = liftTypeKey === "Snatch" ? "snatch" : "cleanJerk";
  liftType === "snatch" ? translations.Snatch || "Snatch" : translations.Clean_and_Jerk || "Clean & Jerk";
  const liftingOrderMap = /* @__PURE__ */ new Map();
  if (Array.isArray(fopUpdate?.liftingOrderAthletes)) {
    let orderPosition = 1;
    for (const entry of fopUpdate.liftingOrderAthletes) {
      if (!entry || entry.isSpacer) continue;
      const athleteKey = normalizeKey(entry.athleteKey ?? entry.key);
      if (athleteKey && !liftingOrderMap.has(athleteKey)) {
        liftingOrderMap.set(athleteKey, orderPosition);
      }
      orderPosition += 1;
    }
  }
  const sessionAthletesByKey = /* @__PURE__ */ new Map();
  if (hasActiveSession) {
    sessionAthletes.filter((athlete) => !athlete.isSpacer).forEach((sessionAthlete) => {
      const athleteKey = normalizeKey(sessionAthlete.athleteKey ?? sessionAthlete.key);
      if (athleteKey) {
        sessionAthletesByKey.set(athleteKey, sessionAthlete);
      }
    });
    const sessionKeys = Array.from(sessionAthletesByKey.keys()).slice(0, 3);
    logger.warn(`[Team DEBUG] Session athlete keys (first 3): ${JSON.stringify(sessionKeys)}`);
  } else {
    logger.warn(`[Team DEBUG] hasActiveSession is FALSE, platformState=${platformState}`);
  }
  const allTeamAthletes = [];
  logger.debug(`[Team helpers] Database has ${databaseState?.athletes?.length || 0} athletes, session has ${sessionAthletesByKey.size} athletes`);
  if (databaseState?.athletes && Array.isArray(databaseState.athletes)) {
    const dbKeys = databaseState.athletes.slice(0, 3).map((a) => normalizeKey(a.key));
    logger.warn(`[Team DEBUG] Database athlete keys (first 3): ${JSON.stringify(dbKeys)}`);
    for (const dbAthlete of databaseState.athletes) {
      const athleteKey = normalizeKey(dbAthlete.key);
      if (!athleteKey) {
        logger.debug(`[Team helpers] Skipping athlete with no key:`, dbAthlete?.lastName);
        continue;
      }
      const sessionAthlete = sessionAthletesByKey.get(athleteKey);
      if (sessionAthlete) {
        if (sessionAthlete.classname && sessionAthlete.classname !== "") {
          logger.warn(`[Team DEBUG] Session athlete ${sessionAthlete.fullName} has classname: "${sessionAthlete.classname}", liftingOrder: ${liftingOrderMap.get(athleteKey)}`);
        }
        const wrapped = teamAthleteFromSession(sessionAthlete, {
          liftingOrder: liftingOrderMap.get(athleteKey) ?? null,
          bodyWeight: dbAthlete.bodyWeight || sessionAthlete.bodyWeight || 0,
          includeCjDeclaration
          // NOTE: enforceBombout and scoringSystem are applied in Layer 2.5 (applyScoring)
        });
        allTeamAthletes.push(wrapped);
      } else {
        const wrapped = teamAthleteFromDatabase(dbAthlete, {
          liftingOrder: null,
          // Not in current lifting order
          includeCjDeclaration
          // NOTE: enforceBombout and scoringSystem are applied in Layer 2.5 (applyScoring)
        });
        if (wrapped) {
          allTeamAthletes.push(wrapped);
        } else {
          logger.debug(`[Team helpers] teamAthleteFromDatabase returned null for:`, dbAthlete?.lastName);
        }
      }
    }
  }
  logger.debug(`[Team helpers] Built ${allTeamAthletes.length} team athletes from database`);
  const scoringContext = {
    enforceBombout,
    scoringSystem,
    scoringConfig
  };
  const scoredAthletes = applyScoring(allTeamAthletes, scoringContext);
  logger.debug(`[Team helpers] Applied scoring to ${scoredAthletes.length} athletes (enforceBombout=${enforceBombout})`);
  const athletesWithFlags = scoredAthletes.map((athlete) => ({
    ...athlete,
    flagUrl: athlete.flagUrl || athlete.flagURL || getFlagUrl$1({ teamName: athlete.teamName || athlete.team })
  }));
  const competitionSettings = {
    teamPoints1st: databaseState?.competition?.teamPoints1st || 28,
    teamPoints2nd: databaseState?.competition?.teamPoints2nd || 25,
    teamPoints3rd: databaseState?.competition?.teamPoints3rd || 23,
    snatchCJTotalMedals: databaseState?.competition?.snatchCJTotalMedals || false
  };
  const teams = groupByTeams(athletesWithFlags, gender, headers, topCounts, includeAllAthletes, competitionSettings, options);
  logger.debug(`[Team helpers] Grouped ${allTeamAthletes.length} athletes into ${teams.length} teams (gender=${gender})`);
  if (teams.length > 0) {
    teams.forEach((t) => logger.debug(`[Team helpers]   Team "${t.teamName}": ${t.athleteCount} athletes, score=${t.teamScore?.toFixed(2)}`));
  }
  const hasCurrentAthleteFlag = hasCurrentAthlete$1(fopUpdate, sessionStatus);
  const hasCurrentAthleteKey = Boolean(fopUpdate?.currentAthleteKey);
  const hasSessionSelected = hasCurrentAthleteKey || platformState !== "INACTIVE";
  const sessionInfo = hasSessionSelected && fopUpdate?.sessionName ? buildSessionInfo(fopUpdate, language) : "&nbsp;";
  const competition = {
    name: fopUpdate?.competitionName || databaseState?.competition?.name || "Competition",
    fop: fopName,
    state: platformState,
    // Only show session name if a session is actually selected (sessionName/currentAthleteKey present)
    session: hasSessionSelected ? fopUpdate?.sessionName || "" : "",
    liftType: hasActiveSession ? liftType : null,
    sessionInfo,
    // Visibility flags - no logic in svelte, all controlled here
    // showTimer: true if fopState indicates active competition (not INACTIVE)
    showWeight: hasCurrentAthleteFlag,
    showTimer: hasActiveSession,
    showLiftType: hasActiveSession
  };
  if (!hasActiveSession) {
    teams.forEach((team) => {
      team.athletes.forEach((athlete) => {
        athlete.startNumber = "";
      });
    });
  }
  const currentAttempt = extractCurrentAttempt(fopUpdate, language);
  const mode = fopUpdate?.mode || "WAIT";
  const breakTitle = isBreakMode$1(mode) ? inferGroupName$1(fopUpdate, language) : null;
  let sessionStatusMessage = null;
  if (sessionStatus.isDone && fopUpdate?.fullName) {
    sessionStatusMessage = (fopUpdate.fullName || "").replace(/&ndash;/g, "–").replace(/&mdash;/g, "—");
  }
  const { timer, breakTimer } = extractTimers(fopUpdate, language);
  const decision = extractDecisionState(fopUpdate);
  const { displayMode, displayClass, activeTimer } = computeDisplayMode(timer, breakTimer, decision);
  const maxTeamNameLength = Math.max(0, ...teams.map((t) => (t.teamName || "").length));
  const compactTeamColumn = maxTeamNameLength < 7;
  const responseOptions = {
    showRecords,
    sortBy,
    gender: options.gender !== void 0 ? options.gender : void 0,
    currentAttemptInfo,
    showPredicted,
    topN,
    cjDecl: includeCjDeclaration,
    scoringSystem,
    smhfOverrideSinclairYear: scoringConfig.smhfOverrideSinclairYear,
    smhfAgeFactorYear: scoringConfig.smhfAgeFactorYear,
    allAthletes: includeAllAthletes,
    exportOnlyScoringAthletes
  };
  let attemptBarClass = "";
  if (!hasActiveSession && !hasCurrentAthleteKey) {
    attemptBarClass = "hide-because-null-session";
  }
  const result = {
    competition,
    currentAttempt,
    hasCurrentAthlete: hasCurrentAthleteFlag,
    attemptBarClass,
    breakTitle,
    // Group name during breaks
    detectedAthlete: {
      fullName: helperDetectedAthlete?.fullName || helperDetectedAthlete?.startNumber || null,
      gender: helperDetectedGender || null
    },
    timer: activeTimer,
    breakTimer,
    displayMode,
    displayClass,
    sessionStatusMessage,
    teams,
    allAthletes: athletesWithFlags,
    stats: getCompetitionStats(databaseState),
    headers,
    displaySettings: fopUpdate?.showTotalRank || fopUpdate?.showSinclair ? {
      showTotalRank: fopUpdate.showTotalRank === "true",
      showSinclair: fopUpdate.showSinclair === "true",
      showLiftRanks: fopUpdate.showLiftRanks === "true",
      showSinclairRank: fopUpdate.showSinclairRank === "true"
    } : {},
    isBreak: fopUpdate?.break === "true" || isBreakMode$1(mode),
    breakType: fopUpdate?.breakType,
    sessionStatus,
    compactTeamColumn,
    status: fopUpdate || databaseState ? "ready" : "waiting",
    lastUpdate: fopUpdate?.lastUpdate || Date.now(),
    options: responseOptions
  };
  teamScoreboardCache.set(cacheKey, {
    // NOTE: competition object is NOT cached because it contains session-dependent fields
    // sessionInfo and session change based on current sessionName, so we recompute them
    // on every request even if everything else is cached
    currentAttempt: result.currentAttempt,
    hasCurrentAthlete: hasCurrentAthleteFlag,
    attemptBarClass: result.attemptBarClass,
    detectedAthlete: result.detectedAthlete,
    teams: result.teams,
    allAthletes: result.allAthletes,
    stats: result.stats,
    displaySettings: result.displaySettings,
    headers: result.headers,
    isBreak: result.isBreak,
    breakType: result.breakType,
    status: result.status,
    lastUpdate: result.lastUpdate,
    options: responseOptions
  });
  logger.debug(`[Team] Cache now has ${teamScoreboardCache.size} entries`);
  if (teamScoreboardCache.size > 3) {
    const firstKey = teamScoreboardCache.keys().next().value;
    const expiredEntry = teamScoreboardCache.get(firstKey);
    if (expiredEntry) {
      if (expiredEntry.teams) expiredEntry.teams = null;
      if (expiredEntry.allAthletes) expiredEntry.allAthletes = null;
    }
    teamScoreboardCache.delete(firstKey);
  }
  const finalResult = {
    ...result,
    sessionStatus,
    decision,
    learningMode
  };
  if (!finalResult.competition) {
    finalResult.competition = result.competition;
  }
  return finalResult;
}
function getCompetitionStats(competitionState = null) {
  if (!competitionState) {
    competitionState = getDatabaseState();
  }
  if (!competitionState?.athletes) {
    return {
      totalAthletes: 0,
      activeAthletes: 0,
      completedAthletes: 0,
      categories: [],
      teams: []
    };
  }
  const athletes = competitionState.athletes;
  const categories = [...new Set(athletes.map((a) => a.categoryName || a.category).filter(Boolean))];
  const teamsSet = [...new Set(athletes.map((a) => a.teamName || a.team).filter(Boolean))];
  return {
    totalAthletes: athletes.length,
    activeAthletes: athletes.filter((a) => a.total > 0 || a.bestSnatch > 0 || a.bestCleanJerk > 0).length,
    completedAthletes: athletes.filter((a) => a.total > 0).length,
    categories,
    teams: teamsSet,
    averageTotal: athletes.filter((a) => a.total > 0).reduce((sum, a, _, arr) => sum + a.total / arr.length, 0) || 0
  };
}
function getTopAthletes(competitionState, limit = 10) {
  if (!competitionState?.athletes || !Array.isArray(competitionState.athletes)) {
    return [];
  }
  return competitionState.athletes.filter((athlete) => athlete && (athlete.total > 0 || athlete.bestSnatch > 0 || athlete.bestCleanJerk > 0)).sort((a, b) => {
    const totalA = a.total || 0;
    const totalB = b.total || 0;
    if (totalA !== totalB) return totalB - totalA;
    const sinclairA = a.sinclair || 0;
    const sinclairB = b.sinclair || 0;
    if (sinclairA !== sinclairB) return sinclairB - sinclairA;
    return (b.bestSnatch || 0) - (a.bestSnatch || 0);
  }).slice(0, limit);
}
function getTeamRankings() {
  return competitionHub.getTeamRankings();
}
async function handleAction({ action, options }) {
  if (action === "exportScoreboard" || action === "exportFlat") {
    try {
      let ExcelJS;
      try {
        const module = await import('./excel-Cs7ok7JO.js').then(function (n) { return n.e; });
        ExcelJS = module.default || module;
      } catch (importErr) {
        return {
          success: false,
          error: "missing_dependency",
          message: "ExcelJS is not installed. Run: npm install exceljs"
        };
      }
      const fopName = options.platform || options.fop;
      if (!fopName) {
        return {
          success: false,
          error: "missing_fop",
          message: "Platform/FOP parameter is required"
        };
      }
      logger.warn(
        `[Team Scoreboard][Excel] action=${action} fop=${fopName} language=${options.lang || options.language || "no"}`
      );
      const data = await getScoreboardData$1(fopName, options);
      if (!data || !data.teams) {
        return {
          success: false,
          error: "no_data",
          message: "No team data available for this platform"
        };
      }
      const workbook = new ExcelJS.Workbook();
      workbook.creator = "OWLCMS Tracker";
      workbook.created = /* @__PURE__ */ new Date();
      const worksheet = workbook.addWorksheet("Team Results");
      if (action === "exportScoreboard") {
        return await generateScoreboardFormat(workbook, worksheet, data, options);
      } else {
        return await generateFlatFormat(workbook, worksheet, data, options);
      }
    } catch (error) {
      logger.error("[Team Scoreboard] Excel export error:", error.message);
      return {
        success: false,
        error: "export_failed",
        message: error.message
      };
    }
  }
  return {
    success: false,
    error: "unknown_action",
    message: `Unknown action: ${action}`
  };
}
function shouldExportOnlyScoringAthletes(options = {}) {
  return options.exportOnlyScoringAthletes !== false && options.exportOnlyScoringAthletes !== "false";
}
function getExportTeamAthletes(team, options = {}) {
  const athletes = team?.athletes || [];
  if (!shouldExportOnlyScoringAthletes(options)) {
    return athletes;
  }
  return athletes.filter((athlete) => athlete.includedInTeamScore);
}
async function generateScoreboardFormat(workbook, worksheet, data, options) {
  const { teams, headers, competition } = data;
  const scoringSystem = options.scoringSystem || "Sinclair";
  const colWidths = [14, 25, 10, 10, 8, 20, 8, 8, 8, 10, 8, 8, 8, 10, 10, 12];
  colWidths.forEach((w, i) => {
    worksheet.getColumn(i + 1).width = w;
  });
  const headerFill = { type: "pattern", pattern: "solid", fgColor: { argb: "FF4472C4" } };
  const headerFont = { bold: true, color: { argb: "FFFFFFFF" }, size: 11 };
  const headerBorder = {
    top: { style: "thin" },
    bottom: { style: "thin" },
    left: { style: "thin" },
    right: { style: "thin" }
  };
  const centerAlign = { vertical: "middle", horizontal: "center" };
  worksheet.mergeCells(1, 1, 2, 1);
  worksheet.mergeCells(1, 2, 2, 2);
  worksheet.mergeCells(1, 3, 2, 3);
  worksheet.mergeCells(1, 4, 2, 4);
  worksheet.mergeCells(1, 5, 2, 5);
  worksheet.mergeCells(1, 6, 2, 6);
  worksheet.mergeCells(1, 7, 1, 10);
  worksheet.mergeCells(1, 11, 1, 14);
  worksheet.mergeCells(1, 15, 2, 15);
  worksheet.mergeCells(1, 16, 2, 16);
  const row1 = worksheet.getRow(1);
  row1.getCell(1).value = headers?.membership || "Membership";
  row1.getCell(2).value = headers?.name || "Name";
  row1.getCell(3).value = headers?.category || "Cat.";
  row1.getCell(4).value = headers?.bodyWeight || "B.W.";
  row1.getCell(5).value = headers?.birth || "Born";
  row1.getCell(6).value = headers?.team || "Team";
  row1.getCell(7).value = headers?.snatch || "Snatch";
  row1.getCell(11).value = headers?.cleanJerk || "Clean & Jerk";
  row1.getCell(15).value = headers?.total || "Total";
  row1.getCell(16).value = headers?.score || "Score";
  for (let col = 1; col <= 16; col++) {
    const cell = row1.getCell(col);
    cell.fill = headerFill;
    cell.font = headerFont;
    cell.alignment = centerAlign;
    cell.border = headerBorder;
  }
  const row2 = worksheet.getRow(2);
  row2.getCell(7).value = "1";
  row2.getCell(8).value = "2";
  row2.getCell(9).value = "3";
  row2.getCell(10).value = headers?.best || "✔";
  row2.getCell(11).value = "1";
  row2.getCell(12).value = "2";
  row2.getCell(13).value = "3";
  row2.getCell(14).value = headers?.best || "✔";
  for (let col = 1; col <= 16; col++) {
    const cell = row2.getCell(col);
    cell.fill = headerFill;
    cell.font = headerFont;
    cell.alignment = centerAlign;
    cell.border = headerBorder;
  }
  let currentRow = 3;
  for (const team of teams) {
    const teamAthletes = getExportTeamAthletes(team, options);
    if (teamAthletes.length === 0) {
      continue;
    }
    const teamRow = worksheet.getRow(currentRow);
    worksheet.mergeCells(currentRow, 1, currentRow, 6);
    const teamCell = teamRow.getCell(1);
    teamCell.value = team.teamName;
    teamCell.font = { bold: true, size: 12 };
    teamCell.fill = {
      type: "pattern",
      pattern: "solid",
      fgColor: { argb: "FFE7E6E6" }
    };
    teamCell.alignment = { vertical: "middle", horizontal: "left" };
    const scoreCell = teamRow.getCell(16);
    scoreCell.value = team.teamScore;
    scoreCell.font = { bold: true, size: 12 };
    scoreCell.fill = {
      type: "pattern",
      pattern: "solid",
      fgColor: { argb: "FFE7E6E6" }
    };
    scoreCell.alignment = { vertical: "middle", horizontal: "right" };
    scoreCell.numFmt = scoringSystem === "TeamPoints" ? "0" : "0.00";
    for (let col = 1; col <= 16; col++) {
      teamRow.getCell(col).border = {
        top: { style: "thin" },
        bottom: { style: "thin" },
        left: { style: "thin" },
        right: { style: "thin" }
      };
    }
    currentRow++;
    for (const athlete of teamAthletes) {
      const row = worksheet.getRow(currentRow);
      row.getCell(1).value = getAthleteMembership(athlete);
      row.getCell(2).value = athlete.fullName || "";
      row.getCell(3).value = athlete.category || "";
      const bodyWeightCell = row.getCell(4);
      bodyWeightCell.value = getAthleteBodyWeight(athlete);
      bodyWeightCell.alignment = { horizontal: "right" };
      bodyWeightCell.numFmt = "0.00";
      row.getCell(5).value = athlete.yearOfBirth || "";
      row.getCell(6).value = athlete.teamName || "";
      const sattempts = athlete.sattempts || [];
      const cattempts = athlete.cattempts || [];
      for (let i = 0; i < 3; i++) {
        const snCell = row.getCell(7 + i);
        const attempt = sattempts[i];
        snCell.alignment = { horizontal: "right" };
        if (attempt && attempt.stringValue && attempt.stringValue !== " ") {
          snCell.value = attempt.stringValue;
          if (attempt.liftStatus === "bad") {
            snCell.font = { strike: true, color: { argb: "FFFF0000" } };
          }
        }
      }
      const bestSnCell = row.getCell(10);
      bestSnCell.value = athlete.bestSnatch || "";
      bestSnCell.alignment = { horizontal: "right" };
      bestSnCell.font = { bold: true };
      for (let i = 0; i < 3; i++) {
        const cjCell = row.getCell(11 + i);
        const attempt = cattempts[i];
        cjCell.alignment = { horizontal: "right" };
        if (attempt && attempt.stringValue && attempt.stringValue !== " ") {
          cjCell.value = attempt.stringValue;
          if (attempt.liftStatus === "bad") {
            cjCell.font = { strike: true, color: { argb: "FFFF0000" } };
          }
        }
      }
      const bestCjCell = row.getCell(14);
      bestCjCell.value = athlete.bestCleanJerk || "";
      bestCjCell.alignment = { horizontal: "right" };
      bestCjCell.font = { bold: true };
      const totalCell = row.getCell(15);
      totalCell.value = athlete.displayTotal || "";
      totalCell.alignment = { horizontal: "right" };
      totalCell.font = { bold: true };
      const scoreValue = scoringSystem === "TeamPoints" ? athlete.displayTeamPoints : athlete.displayScore;
      const scoreCell2 = row.getCell(16);
      scoreCell2.value = scoreValue || "";
      scoreCell2.numFmt = scoringSystem === "TeamPoints" ? "0" : "0.00";
      scoreCell2.alignment = { horizontal: "right" };
      if (athlete.includedInTeamScore) {
        scoreCell2.fill = {
          type: "pattern",
          pattern: "solid",
          fgColor: { argb: "FFFFF2CC" }
          // Light gold
        };
        scoreCell2.font = { bold: true };
      }
      for (let col = 1; col <= 16; col++) {
        row.getCell(col).border = {
          top: { style: "thin" },
          bottom: { style: "thin" },
          left: { style: "thin" },
          right: { style: "thin" }
        };
      }
      currentRow++;
    }
    currentRow++;
  }
  const buffer = await workbook.xlsx.writeBuffer();
  const base64 = buffer.toString("base64");
  const timestamp = (/* @__PURE__ */ new Date()).toISOString().slice(0, 10);
  const filename = `Team_Results_Scoreboard_${competition?.fop || "Platform"}_${timestamp}.xlsx`;
  return {
    success: true,
    binary: true,
    contentType: "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
    filename,
    buffer: base64
  };
}
async function generateFlatFormat(workbook, worksheet, data, options) {
  const { teams, headers, competition } = data;
  const scoringSystem = options.scoringSystem || "Sinclair";
  const flatAthletes = [];
  if (teams) {
    for (const team of teams) {
      for (const athlete of getExportTeamAthletes(team, options)) {
        flatAthletes.push(athlete);
      }
    }
  }
  flatAthletes.sort((a, b) => {
    const teamCompare = (a.teamName || "").localeCompare(b.teamName || "");
    if (teamCompare !== 0) return teamCompare;
    const scoreA = parseFloat(a.displayScore) || 0;
    const scoreB = parseFloat(b.displayScore) || 0;
    return scoreB - scoreA;
  });
  const columns = [
    { header: headers?.membership || "Membership", key: "membership", width: 14 },
    { header: headers?.team || "Team", key: "team", width: 20 },
    { header: headers?.name || "Name", key: "name", width: 25 },
    { header: headers?.category || "Category", key: "category", width: 10 },
    { header: headers?.bodyWeight || "B.W.", key: "bodyWeight", width: 10 },
    { header: headers?.birth || "Born", key: "born", width: 8 },
    { header: "Sn1", key: "sn1", width: 8 },
    { header: "Sn2", key: "sn2", width: 8 },
    { header: "Sn3", key: "sn3", width: 8 },
    { header: headers?.best || "Best Snatch", key: "bestSnatch", width: 12 },
    { header: "CJ1", key: "cj1", width: 8 },
    { header: "CJ2", key: "cj2", width: 8 },
    { header: "CJ3", key: "cj3", width: 8 },
    { header: headers?.best || "Best CJ", key: "bestCj", width: 12 },
    { header: headers?.total || "Total", key: "total", width: 10 },
    { header: headers?.score || "Score", key: "score", width: 12 },
    { header: headers?.team || "Team", key: "teamGender", width: 8 }
  ];
  worksheet.columns = columns;
  const headerRow = worksheet.getRow(1);
  headerRow.font = { bold: true, size: 11 };
  headerRow.fill = {
    type: "pattern",
    pattern: "solid",
    fgColor: { argb: "FF4472C4" }
  };
  headerRow.font = { bold: true, color: { argb: "FFFFFFFF" } };
  headerRow.alignment = { vertical: "middle", horizontal: "center" };
  headerRow.border = {
    top: { style: "thin" },
    bottom: { style: "thin" },
    left: { style: "thin" },
    right: { style: "thin" }
  };
  let currentRow = 2;
  for (const athlete of flatAthletes) {
    const row = worksheet.getRow(currentRow);
    row.getCell(1).value = getAthleteMembership(athlete);
    row.getCell(2).value = athlete.teamName || "";
    row.getCell(3).value = athlete.fullName || "";
    row.getCell(4).value = athlete.category || "";
    const bodyWeightCell = row.getCell(5);
    bodyWeightCell.value = getAthleteBodyWeight(athlete);
    bodyWeightCell.alignment = { horizontal: "right" };
    bodyWeightCell.numFmt = "0.00";
    row.getCell(6).value = athlete.yearOfBirth || "";
    const sattempts = athlete.sattempts || [];
    const cattempts = athlete.cattempts || [];
    for (let i = 0; i < 3; i++) {
      const snCell = row.getCell(7 + i);
      const attempt = sattempts[i];
      snCell.alignment = { horizontal: "right" };
      if (attempt && attempt.stringValue && attempt.stringValue !== " ") {
        snCell.value = attempt.stringValue;
        if (attempt.liftStatus === "bad") {
          snCell.font = { strike: true, color: { argb: "FFFF0000" } };
        }
      }
    }
    const bestSnCell = row.getCell(10);
    bestSnCell.value = athlete.bestSnatch || "";
    bestSnCell.alignment = { horizontal: "right" };
    bestSnCell.font = { bold: true };
    for (let i = 0; i < 3; i++) {
      const cjCell = row.getCell(11 + i);
      const attempt = cattempts[i];
      cjCell.alignment = { horizontal: "right" };
      if (attempt && attempt.stringValue && attempt.stringValue !== " ") {
        cjCell.value = attempt.stringValue;
        if (attempt.liftStatus === "bad") {
          cjCell.font = { strike: true, color: { argb: "FFFF0000" } };
        }
      }
    }
    const bestCjCell = row.getCell(14);
    bestCjCell.value = athlete.bestCleanJerk || "";
    bestCjCell.alignment = { horizontal: "right" };
    bestCjCell.font = { bold: true };
    const totalCell = row.getCell(15);
    totalCell.value = athlete.displayTotal || "";
    totalCell.alignment = { horizontal: "right" };
    totalCell.font = { bold: true };
    const scoreValue = scoringSystem === "TeamPoints" ? athlete.displayTeamPoints : athlete.displayScore;
    const scoreCell = row.getCell(16);
    scoreCell.value = scoreValue || "";
    scoreCell.numFmt = scoringSystem === "TeamPoints" ? "0" : "0.00";
    scoreCell.alignment = { horizontal: "right" };
    const contributes = athlete.includedInTeamScore;
    if (contributes) {
      scoreCell.fill = {
        type: "pattern",
        pattern: "solid",
        fgColor: { argb: "FFFFF2CC" }
        // Light gold
      };
      scoreCell.font = { bold: true };
    }
    const teamGenderCell = row.getCell(17);
    if (contributes) {
      const normalizedGender = normalizeGender(athlete.gender);
      teamGenderCell.value = normalizedGender || "";
      teamGenderCell.alignment = { horizontal: "center" };
    }
    for (let col = 1; col <= 17; col++) {
      row.getCell(col).border = {
        top: { style: "thin" },
        bottom: { style: "thin" },
        left: { style: "thin" },
        right: { style: "thin" }
      };
    }
    currentRow++;
  }
  const buffer = await workbook.xlsx.writeBuffer();
  const base64 = buffer.toString("base64");
  const timestamp = (/* @__PURE__ */ new Date()).toISOString().slice(0, 10);
  const filename = `Team_Results_Flat_${competition?.fop || "Platform"}_${timestamp}.xlsx`;
  return {
    success: true,
    binary: true,
    contentType: "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
    filename,
    buffer: base64
  };
}
function createHelpers(customCalculateScore = null) {
  _customCalculateScore = customCalculateScore;
  return {
    getScoreboardData: getScoreboardData$1,
    getDatabaseState,
    getFopUpdate,
    getCompetitionStats,
    getTopAthletes,
    getTeamRankings,
    handleAction
  };
}
const __vite_glob_1_12 = /* @__PURE__ */ Object.freeze(/* @__PURE__ */ Object.defineProperty({
  __proto__: null,
  CalculateQPoints: calculateQPoints,
  CalculateSinclair: calculateSinclair,
  CalculateSinclair2020: calculateSinclair2020,
  CalculateSinclair2024: calculateSinclair2024,
  CalculateSinclairMasters: calculateSinclairMasters,
  TEXTS,
  Variant,
  applyScoring,
  calculatePredictedIfNext,
  calculatePredictedTotal,
  computeAthleteScoring,
  computeGamx: calculateGamx,
  createHelpers,
  getCompetitionStats,
  getDatabaseState,
  getFopUpdate,
  getMastersAgeFactor,
  getScoreboardData: getScoreboardData$1,
  getTeamRankings,
  getTopAthletes,
  handleAction,
  normalizeMastersAgeFactorYear,
  normalizeSinclairYear,
  parseFormattedNumber,
  teamAthleteFromDatabase,
  teamAthleteFromSession
}, Symbol.toStringTag, { value: "Module" }));
const lowerThirdCache = /* @__PURE__ */ new Map();
registerCache(lowerThirdCache);
function decodeEntities(str) {
  if (!str) return "";
  return str.replace(/&ndash;/g, "–").replace(/&mdash;/g, "—").replace(/&nbsp;/g, " ").replace(/&amp;/g, "&").replace(/&lt;/g, "<").replace(/&gt;/g, ">");
}
const LIGHTS = { good: "white", bad: "red" };
function liftIndexOf(liftTypeKey, attemptNumber) {
  return (String(liftTypeKey).toUpperCase() === "SNATCH" ? 0 : 3) + Number(attemptNumber) - 1;
}
function breakInfo(fopUpdate) {
  const parts = decodeEntities(fopUpdate.fullName).split(/\s+[–—]\s+/);
  const session = parts.length > 1 ? parts.shift() : fopUpdate.sessionName || "";
  return {
    session,
    description: decodeEntities(fopUpdate.sessionDescription),
    reason: parts.join(" – ")
  };
}
function attemptLabel(liftIndex, lang) {
  return formatLiftLabel(liftIndex, buildJuryReviewLabels(competitionHub.getTranslations({ locale: lang }) || {}));
}
function showReviewLine(juryReview, decisionState, showJury) {
  if (juryReview?.kind !== "review") return;
  if (!juryReview.revote) {
    const empty2 = (count) => Array(count).fill("empty");
    const panel = juryReview.statusKey === "PublicMsg.AdjudicationPanelReview" || decisionState?.panelProcedure === true;
    juryReview.revote = {
      referees: empty2(showJury && panel ? 3 : 0),
      jury: empty2(!showJury ? 0 : panel ? 4 : decisionState?.jury?.length || 0),
      round: null
    };
  }
  juryReview.revote.labelKey = juryReview.statusKey;
  juryReview.texts.revote = juryReview.texts.status;
}
function clockText(millis) {
  if (!Number.isFinite(millis)) return "";
  const seconds = Math.max(0, Math.ceil(millis / 1e3));
  return `${Math.floor(seconds / 60)}:${String(seconds % 60).padStart(2, "0")}`;
}
function attemptCells(athlete, highlight = false) {
  return attemptsOf(athlete).map((attempt) => {
    const status = attempt?.liftStatus || "empty";
    return {
      value: String(attempt?.stringValue ?? "").trim(),
      status: !highlight && (status === "current" || status === "next") ? "request" : status
    };
  });
}
function liftInfo(lift, lang) {
  return {
    fullName: decodeEntities(lift.athlete.fullName),
    teamName: decodeEntities(lift.athlete.teamName),
    flagUrl: getFlagUrl(lift.athlete.teamName),
    weight: lift.weight,
    category: decodeEntities(lift.athlete.category),
    attempt: attemptLabel(lift.liftIndex, lang),
    attempts: attemptCells(lift.athlete),
    total: lift.athlete.total ?? ""
  };
}
function liftDecision(fopUpdate, athletes, decision, showJury, lang) {
  if (decision?.down) return null;
  const last = fopUpdate?.lastDecision;
  const lift = last ? { ...last, athlete: findSessionAthlete(athletes, last.athleteKey) } : isLiftAttempted(fopUpdate) && decision?.visible ? findDecisionLift(fopUpdate, athletes) : null;
  if (!lift?.athlete) return null;
  const athleteKey = String(lift.athlete.athleteKey);
  const verdict = fopUpdate.adjudicationDecision;
  if (verdict && String(verdict.athleteKey) === athleteKey && liftIndexOf(verdict.liftTypeKey, verdict.attemptNumber) === lift.liftIndex) return null;
  const shown = [decision.ref1, decision.ref2, decision.ref3].map((ref) => LIGHTS[ref] || "empty");
  const jury = last?.jury || [];
  return {
    key: `${athleteKey}:${lift.liftIndex}`,
    final: isJuryComplete(jury),
    athlete: liftInfo(lift, lang),
    decisions: {
      referees: last ? last.referees : decision.isSingleReferee ? [shown[1]] : shown,
      jury: showJury ? jury : []
    }
  };
}
function juryBoards(fopUpdate, fopName, decision, lang) {
  const showJury = showJuryOnScoreboard(fopUpdate);
  const juryReview = fopUpdate ? getJuryReview(fopName, fopUpdate, { lang, showJury }) : null;
  showReviewLine(juryReview, fopUpdate?.decisionState, showJury);
  if (juryReview) {
    juryReview.athlete.attempts = attemptCells(juryReview.athlete);
    const judged = juryReview.verdict && juryReview.athlete.attempts[juryReview.liftIndex];
    if (judged) judged.status = juryReview.verdict.good ? "good" : "bad";
  }
  const t = (key) => competitionHub.translate(key, lang);
  const labels = {
    // the line has the referees and the jury; OWLCMS versions without the key have the referee label only
    decisions: competitionHub.getTranslations({ locale: lang })?.Decisions || t("RefereeDecisions"),
    snatch: t("Snatch_short"),
    cleanJerk: t("Clean_and_Jerk_short"),
    total: t("Scoreboard.Total"),
    kg: t("Scoreboard.KgSymbol").replace(/\\u00a0/g, " ")
  };
  const athletes = competitionHub.getSessionAthletes({ fopName }) || [];
  const boards = {
    labels,
    juryReview,
    liftDecision: liftDecision(fopUpdate, athletes, decision, showJury, lang),
    // shown with the empty referee lights during the down signal
    juryCells: showJury ? fopUpdate?.decisionState?.jury || [] : [],
    // the clock of the lift, OWLCMS already has the one of the next athlete
    stoppedClock: clockText(fopUpdate?.stoppedClockMillis)
  };
  const lift = findDecisionLift(fopUpdate, athletes);
  if (lift) {
    boards.currentAthleteInfo = liftInfo(lift, lang);
  }
  return boards;
}
const DEFAULT_COLORS = { backgroundColor: "#000000", timerColor: "#fde047", breakTimerColor: "#87ceeb", weightColor: "#2597f1" };
function colorOptions(options) {
  return Object.fromEntries(Object.entries(DEFAULT_COLORS).map(([key, fallback]) => [key, /^#[0-9a-f]{6}$/i.test(options[key]) ? options[key] : fallback]));
}
function opacityOption(value) {
  const percent = Number(value ?? 85);
  return value === "" || !Number.isFinite(percent) ? 85 : Math.min(100, Math.max(0, percent));
}
function getScoreboardData(fopName = "A", options = {}) {
  const fopUpdate = competitionHub.getFopUpdate({ fopName });
  const databaseState = competitionHub.getDatabaseState();
  const sessionStatus = competitionHub.getSessionStatus({ fopName });
  const learningMode = process.env.LEARNING_MODE === "true";
  const position = options.position || "bottom-left";
  const fontSize = options.fontSize || "medium";
  const holdSeconds = Number(options.holdSeconds ?? 8);
  const lang = options.lang || options.language || "en";
  const colors = { ...colorOptions(options), backgroundOpacity: opacityOption(options.backgroundOpacity) };
  const cacheKey = buildCacheKey({ fopName, includeFop: true, opts: { position, fontSize, lang, holdSeconds, ...colors } });
  if (lowerThirdCache.has(cacheKey)) {
    const cached = lowerThirdCache.get(cacheKey);
    const { timer: timer2, breakTimer: breakTimer2, decision: decision2, displayMode: displayMode2 } = extractTimerAndDecisionState(fopUpdate, fopName);
    return {
      ...cached,
      timer: timer2,
      breakTimer: breakTimer2,
      decision: decision2,
      displayMode: displayMode2,
      sessionStatus,
      ...juryBoards(fopUpdate, fopName, decision2, lang),
      learningMode
    };
  }
  if (!fopUpdate && !databaseState) {
    return {
      competition: { name: waitingMessage(lang), fop: fopName },
      currentAthleteInfo: null,
      timer: { state: "stopped", timeRemaining: 0, duration: 0, initialWarningMillis: -1, finalWarningMillis: -1 },
      breakTimer: { state: "stopped", timeRemaining: 0, duration: 3e5 },
      decision: { visible: false, isSingleReferee: false, ref1: null, ref2: null, ref3: null },
      displayMode: "none",
      sessionStatus: { isDone: false, sessionName: "", lastActivity: 0 },
      status: "waiting",
      options: { position, fontSize, holdSeconds, ...colors }
    };
  }
  const competition = {
    name: fopUpdate?.competitionName || databaseState?.competition?.name || "Competition",
    fop: fopName
  };
  let currentAthleteInfo = null;
  const inBreak = fopUpdate?.mode === "INTERRUPTION" || fopUpdate?.fopState === "BREAK";
  if (inBreak && fopUpdate?.fullName && (fopUpdate.mode === "INTERRUPTION" || !sessionStatus.isDone)) {
    const info = breakInfo(fopUpdate);
    currentAthleteInfo = {
      fullName: info.reason,
      teamName: "",
      flagUrl: null,
      weight: "",
      break: info
    };
  } else if (fopUpdate?.fullName && !sessionStatus.isDone && fopUpdate?.mode !== "INTERRUPTION") {
    const lifting = !fopUpdate.mode || fopUpdate.mode === "CURRENT_ATHLETE";
    const athlete = findSessionAthlete(competitionHub.getSessionAthletes({ fopName }) || [], fopUpdate.currentAthleteKey);
    currentAthleteInfo = {
      fullName: decodeEntities(fopUpdate.fullName),
      teamName: decodeEntities(fopUpdate.teamName),
      flagUrl: fopUpdate.flagUrl || fopUpdate.flagURL || getFlagUrl(fopUpdate.teamName),
      weight: fopUpdate.weight || "",
      category: decodeEntities(athlete?.category || fopUpdate.categoryName),
      attempt: lifting && fopUpdate.attemptNumber ? attemptLabel(liftIndexOf(fopUpdate.liftTypeKey, fopUpdate.attemptNumber), lang) : "",
      attempts: attemptCells(athlete, true),
      total: athlete?.total ?? ""
    };
  }
  const { timer, breakTimer, decision, displayMode } = extractTimerAndDecisionState(fopUpdate, fopName);
  const result = {
    competition,
    currentAthleteInfo,
    timer,
    breakTimer,
    decision,
    displayMode,
    sessionStatus,
    ...juryBoards(fopUpdate, fopName, decision, lang),
    status: "ready",
    options: { position, fontSize, holdSeconds, ...colors }
  };
  lowerThirdCache.set(cacheKey, {
    competition,
    currentAthleteInfo,
    sessionStatus,
    status: "ready",
    options: { position, fontSize, holdSeconds, ...colors }
  });
  if (lowerThirdCache.size > 3) {
    const firstKey = lowerThirdCache.keys().next().value;
    const expiredEntry = lowerThirdCache.get(firstKey);
    if (expiredEntry) {
      if (expiredEntry.currentAthleteInfo) expiredEntry.currentAthleteInfo = null;
    }
    lowerThirdCache.delete(firstKey);
  }
  return result;
}
const __vite_glob_1_13 = /* @__PURE__ */ Object.freeze(/* @__PURE__ */ Object.defineProperty({
  __proto__: null,
  getScoreboardData
}, Symbol.toStringTag, { value: "Module" }));
function isCore(config2) {
  return Boolean(config2?.instances);
}
function inheritCoreConfig(coreConfig, config2) {
  const { instances, options: coreOptions = [], ...inherited } = coreConfig;
  const ownOptions = new Map((config2.options || []).filter((option) => option?.key).map((option) => [option.key, option]));
  const coreKeys = new Set(coreOptions.map((option) => option.key));
  return {
    ...inherited,
    ...config2,
    options: [
      ...coreOptions.map((option) => ({ ...option, ...ownOptions.get(option.key) })),
      ...(config2.options || []).filter((option) => !coreKeys.has(option?.key))
    ]
  };
}
function pageTypes(type, pageKey, { extendsCore = false } = {}) {
  const own = `${type}/${pageKey}`;
  return extendsCore ? [own] : [pageKey, own];
}
const OVERRIDE_HEADER = [
  "// Runtime default overrides for this plugin.",
  "// The tracker reads only options[].default, and options[].platforms for the options saved per platform.",
  "// name is that of a competition, when the plugin has a copy of its settings for each.",
  "// Password options are encrypted with ~/.owlcms/tracker.aes.",
  "// JSON5 syntax: comments and trailing commas are allowed.",
  ""
].join("\n");
const overrideFileText = (payload) => `${OVERRIDE_HEADER}${JSON.stringify(payload, null, 2)}
`;
function writeOverrideFile(writePath, payload) {
  mkdirSync(dirname(writePath), { recursive: true });
  writeFileSync(writePath, overrideFileText(payload), "utf8");
}
function valueForStorage(option, value) {
  return option?.type === "password" ? encryptSecret(value) : value;
}
function savedOptionEntries(declaredOptions, stored, suppliedOptions, fop = "") {
  const savedKeys = [];
  const entries = declaredOptions.filter((opt) => opt?.key).map((opt) => {
    const previous = stored.get(opt.key);
    if (!Object.prototype.hasOwnProperty.call(suppliedOptions, opt.key)) return previous || null;
    savedKeys.push(opt.key);
    const value = valueForStorage(opt, suppliedOptions[opt.key]);
    if (opt.perPlatform && fop) {
      return {
        key: opt.key,
        ...previous && Object.prototype.hasOwnProperty.call(previous, "default") ? { default: previous.default } : {},
        platforms: { ...previous?.platforms || {}, [fop]: value }
      };
    }
    return { key: opt.key, default: value, ...previous?.platforms ? { platforms: previous.platforms } : {} };
  });
  return { savedKeys, payload: { options: entries.filter(Boolean) } };
}
function revealSecretDefault(key, value) {
  try {
    return decryptSecret(value);
  } catch (err) {
    console.warn(`[ScoreboardRegistry] Option ${key}: ${err.message}`);
    return "";
  }
}
function protectStoredSecrets(override, config2) {
  const passwordKeys = new Set(
    (config2?.options || []).filter((option) => option?.type === "password" && option.key).map((option) => option.key)
  );
  let changed = false;
  try {
    const options = (override.config?.options || []).map((option) => {
      if (!passwordKeys.has(option?.key) || typeof option.default !== "string" || option.default.trim() === "" || isEncrypted(option.default)) {
        return option;
      }
      changed = true;
      return { ...option, default: encryptSecret(option.default) };
    });
    if (!changed) return;
    override.config = { ...override.config, options };
    writeOverrideFile(override.path, override.config);
    console.log(`[ScoreboardRegistry] Encrypted saved secrets in ${override.path}`);
  } catch (err) {
    console.warn(`[ScoreboardRegistry] Could not encrypt saved secrets in ${override.path}: ${err.message}`);
  }
}
const SETTINGS_FILE = "config-override.json5";
function instanceContext({ address, name = "", folder, pluginFolder = "", originalConfig, config: config2, translations = null }) {
  return Object.freeze({
    name,
    address,
    folder,
    settingsFile: join(folder, SETTINGS_FILE),
    filesFolder: filesFolderOf(folder),
    filesUrl: `/local/${address.split("/").map(encodeURIComponent).join("/")}/files`,
    pluginFolder,
    originalConfig,
    config: config2,
    ...translations ? { translations } : {}
  });
}
const filesFolderOf = (folder) => join(folder, "files");
const defaultInstanceFolder = (plugin) => join(settingsFolder(), plugin, "default");
function instanceFolderName(name) {
  return String(name || "").normalize("NFD").replace(/[\u0300-\u036f]/g, "").normalize("NFC").toLowerCase().replace(/[^\p{L}\p{M}\p{N}]+/gu, "-").replace(/^-|-$/g, "").slice(0, 80).replace(/-$/, "");
}
const settingsOf = (folder) => {
  const file = join(folder, SETTINGS_FILE);
  return existsSync$1(file) ? JSON5.parse(readFileSync$1(file, "utf8")) : {};
};
function listInstances(plugin) {
  const parent = join(settingsFolder(), plugin);
  if (!existsSync$1(parent)) return [];
  return readdirSync(parent).filter((entry) => !entry.startsWith(".") && statSync$1(join(parent, entry), { throwIfNoEntry: false })?.isDirectory()).map((folderName) => {
    const folder = join(parent, folderName);
    const { mtimeMs = 0, size = 0 } = statSync$1(join(folder, SETTINGS_FILE), { throwIfNoEntry: false }) || {};
    const instance = { folderName, folder, name: folderName, signature: `${folder}|${mtimeMs}|${size}` };
    if (folderName.includes(".")) return { ...instance, error: "the name of the folder cannot contain a dot" };
    try {
      const { name } = settingsOf(folder);
      return { ...instance, name: typeof name === "string" && name.trim() ? name.trim() : folderName };
    } catch (error) {
      return { ...instance, error: `${SETTINGS_FILE} cannot be read: ${error.message}` };
    }
  });
}
function filesIn(folder) {
  if (!existsSync$1(folder)) return [];
  return readdirSync(folder).filter((name) => isFileName(name) && statSync$1(join(folder, name)).isFile()).sort().map((name) => ({ name, content: readFileSync$1(join(folder, name)) }));
}
function writeInstance(folder, { settings = null, files = [] }) {
  const temporary = join(dirname(folder), `.${basename(folder)}.tmp`);
  rmSync(temporary, { recursive: true, force: true });
  try {
    mkdirSync(filesFolderOf(temporary), { recursive: true });
    if (settings) writeFileSync(join(temporary, SETTINGS_FILE), overrideFileText(settings));
    for (const { name, content } of files) writeFileSync(join(filesFolderOf(temporary), name), content);
    renameSync(temporary, folder);
  } finally {
    rmSync(temporary, { recursive: true, force: true });
  }
}
function createInstance(plugin, { name, files, options = [] }) {
  const title = String(name ?? "").trim();
  const folderName = instanceFolderName(title);
  if (!folderName) return { success: false, message: messageText("NameNeeded") };
  const folder = join(settingsFolder(), plugin, folderName);
  if (existsSync$1(folder)) return { success: false, message: messageText("NameUsed", folderName) };
  writeInstance(folder, { settings: { name: title, options }, files });
  return { success: true, message: messageText("Created", title, folder), instance: `${plugin}/${folderName}` };
}
function deleteInstance({ folder, name }) {
  const removed = join(dirname(folder), `.deleted-${Date.now()}`);
  try {
    renameSync(folder, removed);
  } catch (error) {
    return { success: false, message: messageText("NotDeleted", name, error.message) };
  }
  rmSync(removed, { recursive: true, force: true, maxRetries: 3 });
  return { success: true, message: messageText("Deleted", name) };
}
function instanceZip({ address, folder, name }, secretKeys = []) {
  const { options = [], ...settings } = settingsOf(folder);
  const shared = { ...settings, name, options: options.filter((option) => !secretKeys.includes(option?.key)) };
  const zip = new AdmZip();
  zip.addFile(`${address}/${SETTINGS_FILE}`, Buffer.from(overrideFileText(shared)));
  for (const file of filesIn(filesFolderOf(folder))) zip.addFile(`${address}/files/${file.name}`, file.content);
  return zip.toBuffer();
}
const __vite_glob_0_0 = "/_app/immutable/assets/Athletes_A4.D8bXVXxs.xlsx";
const __vite_glob_0_1 = "/_app/immutable/assets/Coaches_A4.dfXIaauA.xlsx";
const __vite_glob_0_2 = "/_app/immutable/assets/TOs_A4.DDGAWMGC.xlsx";
const __vite_glob_0_3 = "/_app/immutable/assets/background.ClE4Rdar.svg";
const bundled = /* @__PURE__ */ Object.assign({ "../../plugins/documents/credentials/template/Athletes_A4.xlsx": __vite_glob_0_0, "../../plugins/documents/credentials/template/Coaches_A4.xlsx": __vite_glob_0_1, "../../plugins/documents/credentials/template/TOs_A4.xlsx": __vite_glob_0_2, "../../plugins/documents/credentials/template/background.svg": __vite_glob_0_3 });
function templateFiles(pluginPath, pluginFolder = "") {
  const own = pluginFolder ? filesIn(join(pluginFolder, "template")) : [];
  if (own.length > 0) return own;
  const folder = `../../plugins/${pluginPath}/template/`;
  return Object.entries(bundled).filter(([path2]) => path2.startsWith(folder) && isFileName(basename(path2))).map(([path2, url]) => ({ name: basename(path2), content: readFileSync$1(bundledFile(url)) }));
}
function bundledFile(url) {
  const relative2 = decodeURIComponent(url.split("?")[0]).replace(/^\/+/, "");
  const candidates = [join(process.cwd(), relative2), join(process.cwd(), "build", "client", relative2)];
  let folder = dirname(fileURLToPath$1(import.meta.url));
  for (let i = 0; i < 6; i++) {
    candidates.push(join(folder, "client", relative2), join(folder, "server", relative2), join(folder, relative2));
    folder = dirname(folder);
  }
  const file = candidates.find((candidate) => existsSync$1(candidate));
  if (!file) throw new Error(`${relative2} is missing from this tracker`);
  return file;
}
const configModules = /* @__PURE__ */ Object.assign({ "../../plugins/attemptboards/attempt-bar/config.js": __vite_glob_0_0$1, "../../plugins/attemptboards/attempt-board/config.js": __vite_glob_0_1$1, "../../plugins/celebrations/config.js": __vite_glob_0_2$1, "../../plugins/checkpoints/config.js": __vite_glob_0_3$1, "../../plugins/documents/credentials/config.js": __vite_glob_0_4, "../../plugins/documents/medal-count/config.js": __vite_glob_0_5, "../../plugins/documents/referee-assignments/config.js": __vite_glob_0_6, "../../plugins/jury/replays/config.js": __vite_glob_0_7, "../../plugins/scoreboards/lifting-order/config.js": __vite_glob_0_8, "../../plugins/scoreboards/rankings/config.js": __vite_glob_0_9, "../../plugins/scoreboards/start-order/config.js": __vite_glob_0_10, "../../plugins/teams/team-rankings/config.js": __vite_glob_0_11, "../../plugins/teams/team-scoreboard/config.js": __vite_glob_0_12, "../../plugins/video-overlays/lower-third/config.js": __vite_glob_0_13 });
const helperModules = /* @__PURE__ */ Object.assign({ "../../plugins/attemptboards/attempt-bar/helpers.data.js": __vite_glob_1_0, "../../plugins/attemptboards/attempt-board/helpers.data.js": __vite_glob_1_1, "../../plugins/celebrations/helpers.data.js": __vite_glob_1_2, "../../plugins/checkpoints/helpers.data.js": __vite_glob_1_3, "../../plugins/documents/credentials/helpers.data.js": __vite_glob_1_4, "../../plugins/documents/medal-count/helpers.data.js": __vite_glob_1_5, "../../plugins/documents/referee-assignments/helpers.data.js": __vite_glob_1_6, "../../plugins/jury/replays/helpers.data.js": __vite_glob_1_7, "../../plugins/scoreboards/lifting-order/helpers.data.js": __vite_glob_1_8, "../../plugins/scoreboards/rankings/helpers.data.js": __vite_glob_1_9, "../../plugins/scoreboards/start-order/helpers.data.js": __vite_glob_1_10, "../../plugins/teams/team-rankings/helpers.data.js": __vite_glob_1_11, "../../plugins/teams/team-scoreboard/helpers.data.js": __vite_glob_1_12, "../../plugins/video-overlays/lower-third/helpers.data.js": __vite_glob_1_13 });
function findPackageRoot(startDir) {
  let current = startDir;
  for (let i = 0; i < 6; i += 1) {
    if (existsSync(join$1(current, "package.json"))) {
      return current;
    }
    const parent = resolve(current, "..");
    if (parent === current) break;
    current = parent;
  }
  return startDir;
}
function toFileUrl(filePath, cacheBust = null) {
  if (!filePath) return null;
  const normalized = filePath.replace(/\\/g, "/");
  return cacheBust === null ? `file:///${normalized}` : `file:///${normalized}?t=${cacheBust}`;
}
function clonePluginConfig(config2) {
  if (!config2 || typeof config2 !== "object") return config2;
  return {
    ...config2,
    options: Array.isArray(config2.options) ? config2.options.map((option) => ({
      ...option,
      options: Array.isArray(option.options) ? [...option.options] : option.options
    })) : config2.options,
    modalActions: Array.isArray(config2.modalActions) ? config2.modalActions.map((action) => ({ ...action })) : config2.modalActions,
    pages: Array.isArray(config2.pages) ? config2.pages.map((page) => ({ ...page })) : config2.pages
  };
}
const dropinAt = (pluginPath) => dropinPlugins().find((plugin) => plugin.pluginPath === pluginPath);
const standardConfigAt = (pluginPath) => configModules[`../../plugins/${pluginPath}/config.js`];
const standardPaths = new Map(Object.keys(configModules).map((file) => file.slice("../../plugins/".length, -"/config.js".length)).map((pluginPath) => [userPluginPath(pluginPath), pluginPath]));
const providerAt = (pluginPath) => dropinPlugins().find((plugin) => standardPaths.has(plugin.pluginPath) ? plugin.hasCode && [plugin.pluginPath, standardPaths.get(plugin.pluginPath)].includes(pluginPath) : plugin.pluginPath === pluginPath);
const pluginFolderOf = (pluginPath) => dropinAt(standardConfigAt(pluginPath) ? userPluginPath(pluginPath) : pluginPath)?.sourceDir || "";
const instancesNameOf = (core) => core.config.instances === true ? core.type : core.config.instances;
function functionsOf(helpers, instance) {
  const getData = helpers?.getScoreboardData || helpers?.processData || helpers?.default;
  const { handleAction: handleAction2, getAsset, checkUpload: checkUpload2 } = helpers || {};
  return {
    dataHelper: getData ? (fopName, options) => getData(fopName, options, { instance }) : null,
    handleAction: handleAction2 ? (request) => handleAction2({ ...request, instance }) : null,
    getAsset: getAsset ? (request) => getAsset({ ...request, instance }) : null,
    checkUpload: checkUpload2 ? (file) => checkUpload2({ ...file, instance }) : null
  };
}
function extendStandardConfig(standard, own) {
  const { options: ownOptions = [], delegateTo, pages, ...changes } = own;
  const changed = new Map(ownOptions.map((option) => [option.key, option]));
  const options = (standard.options || []).map((option) => ({ ...option, ...changed.get(option.key) }));
  const known = new Set(options.map((option) => option.key));
  return { ...standard, ...changes, options: [...options, ...ownOptions.filter((option) => !known.has(option.key))] };
}
function baseConfigOf(config2) {
  if (!config2?.delegateTo) return null;
  const baseConfigModule = providerAt(config2.delegateTo)?.configModule || standardConfigAt(config2.delegateTo);
  return baseConfigModule?.default || baseConfigModule || null;
}
const helpersAt = (pluginPath) => (providerAt(pluginPath) || { helpersModule: helperModules[`../../plugins/${pluginPath}/helpers.data.js`] }).helpersModule;
function applyConfigOverrideDefaults(config2, overrideConfig) {
  const merged = clonePluginConfig(config2);
  if (!Array.isArray(merged?.options) || !Array.isArray(overrideConfig?.options)) {
    return { config: merged, overriddenKeys: [] };
  }
  const defaultsByKey = /* @__PURE__ */ new Map();
  const platformsByKey = /* @__PURE__ */ new Map();
  for (const option of overrideConfig.options) {
    if (!option?.key) continue;
    if (Object.prototype.hasOwnProperty.call(option, "default")) defaultsByKey.set(option.key, option.default);
    if (option.platforms && typeof option.platforms === "object") platformsByKey.set(option.key, option.platforms);
  }
  if (defaultsByKey.size === 0 && platformsByKey.size === 0) {
    return { config: merged, overriddenKeys: [] };
  }
  const reveal = (option, value) => option.type === "password" ? revealSecretDefault(option.key, value) : value;
  const overriddenKeys = [];
  merged.options = merged.options.map((option) => {
    if (!option?.key) return option;
    const hasDefault = defaultsByKey.has(option.key);
    const platforms = option.perPlatform ? platformsByKey.get(option.key) : null;
    if (!hasDefault && !platforms) return option;
    overriddenKeys.push(option.key);
    return {
      ...option,
      ...hasDefault ? { default: reveal(option, defaultsByKey.get(option.key)) } : {},
      ...platforms ? { platforms: Object.fromEntries(Object.entries(platforms).map(([fop, value]) => [fop, reveal(option, value)])) } : {}
    };
  });
  return { config: merged, overriddenKeys };
}
function loadRuntimeConfigOverride(overridePath) {
  if (!existsSync(overridePath)) return null;
  try {
    return { path: overridePath, config: JSON5.parse(readFileSync(overridePath, "utf8")) };
  } catch (err) {
    console.error(`[ScoreboardRegistry] Failed to parse ${overridePath}:`, err.message);
    return null;
  }
}
async function discoverRuntimePlugins({ verbose = true } = {}) {
  const runtimePlugins = /* @__PURE__ */ new Map();
  if (typeof process === "undefined" || !process.cwd) {
    return runtimePlugins;
  }
  try {
    const moduleDir = fileURLToPath(new URL(".", import.meta.url));
    const moduleRoot = findPackageRoot(moduleDir);
    const findPlugins = (dir, prefix = "") => {
      const entries = readdirSync$1(dir);
      for (const entry of entries) {
        if (entry.startsWith(".") || entry === "node_modules") continue;
        const fullPath = join$1(dir, entry);
        const stat = statSync(fullPath);
        if (stat.isDirectory()) {
          const configPath = join$1(fullPath, "config.js");
          const helpersPath = join$1(fullPath, "helpers.data.js");
          if (existsSync(configPath)) {
            const pluginPath = prefix ? `${prefix}/${entry}` : entry;
            const globKey = `../../plugins/${pluginPath}/config.js`;
            if (!configModules[globKey]) {
              runtimePlugins.set(pluginPath, {
                configPath,
                helpersPath: existsSync(helpersPath) ? helpersPath : null
              });
              if (verbose) console.log(`[ScoreboardRegistry] Runtime discovery: found ${pluginPath}`);
            }
          }
          findPlugins(fullPath, prefix ? `${prefix}/${entry}` : entry);
        }
      }
    };
    const pluginsDirs = [
      resolve(process.cwd(), "src/plugins"),
      resolve(process.cwd(), "extensions"),
      resolve(moduleRoot, "src/plugins"),
      resolve(moduleRoot, "extensions")
    ];
    const uniquePluginDirs = Array.from(new Set(pluginsDirs));
    let foundAnyDir = false;
    for (const pluginsDir of uniquePluginDirs) {
      if (!existsSync(pluginsDir)) {
        continue;
      }
      foundAnyDir = true;
      if (verbose) console.log(`[ScoreboardRegistry] Runtime discovery: scanning ${pluginsDir}`);
      findPlugins(pluginsDir);
    }
    if (!foundAnyDir) {
      if (verbose) console.log("[ScoreboardRegistry] Runtime discovery: no plugin directories found, skipping");
    }
  } catch (err) {
    console.error("[ScoreboardRegistry] Runtime discovery error:", err.message);
  }
  return runtimePlugins;
}
class ScoreboardRegistry {
  constructor() {
    this.scoreboards = /* @__PURE__ */ new Map();
    this.initialized = false;
    this.initializingPromise = null;
    this.lastRuntimeSignature = null;
    this.dropinRefresh = Promise.resolve();
    this.dropinsRegistered = false;
    this.refusedDropins = [];
    this.extendedPlugins = /* @__PURE__ */ new Set();
    this.replacedPlugins = /* @__PURE__ */ new Set();
    this.instanceSignatures = /* @__PURE__ */ new Map();
    this.refusedInstances = [];
  }
  /**
   * Auto-discover scoreboard plugins in src/plugins/
   * Looks for folders in plugins/ directory (excluding system folders starting with .)
   * 
   * Uses initialization lock to prevent race condition when multiple concurrent requests
   * all see initialized=false and try to initialize simultaneously
   */
  async initialize() {
    if (this.initialized) {
      return;
    }
    if (this.initializingPromise) {
      console.log("[ScoreboardRegistry] Initialization in progress, waiting...");
      await this.initializingPromise;
      return;
    }
    this.initializingPromise = this._doInitialize();
    await this.initializingPromise;
    this.initializingPromise = null;
  }
  async _doInitialize() {
    const discovered = /* @__PURE__ */ new Map();
    for (const configPath of Object.keys(configModules)) {
      const match = configPath.match(/\.\.\/\.\.\/plugins\/(.+)\/config\.js$/);
      if (!match) continue;
      const pluginPath = match[1];
      const folderName = pluginPath.split("/").pop();
      discovered.set(pluginPath, { folderName, runtime: false });
    }
    const runtimePlugins = await discoverRuntimePlugins();
    for (const [pluginPath, paths] of runtimePlugins) {
      const folderName = pluginPath.split("/").pop();
      discovered.set(pluginPath, { folderName, runtime: true, paths });
    }
    for (const [pluginPath, info] of discovered) {
      await this.registerScoreboard(pluginPath, info.folderName, info.runtime ? info.paths : null);
    }
    await this.refreshDropins();
    this.initialized = true;
    console.log(`[ScoreboardRegistry] Initialized with ${this.scoreboards.size} scoreboards`);
  }
  /** Use the drop-in plugins as they are now in the plugins folder. Called when a page is opened. */
  refreshDropins() {
    this.dropinRefresh = this.dropinRefresh.then(async () => {
      const changed = await refreshDropins();
      if (changed || !this.dropinsRegistered) {
        await this.registerDropins();
        this.dropinsRegistered = true;
        this.instanceSignatures.clear();
        this.flushCaches();
      }
      await this.registerInstances();
    }).catch((err) => console.error("[ScoreboardRegistry] Could not read the plugins folder:", err));
    return this.dropinRefresh;
  }
  async registerDropins() {
    for (const [type, scoreboard] of Array.from(this.scoreboards)) {
      if (scoreboard.runtimePaths?.dropin) this.scoreboards.delete(type);
    }
    this.refusedDropins = [];
    const refuse = (plugin, message) => {
      console.error(`[ScoreboardRegistry] ${plugin.pluginPath} refused: ${message}`);
      this.refusedDropins.push({ plugin: plugin.pluginPath, message });
    };
    const plugins = dropinPlugins();
    const named = plugins.filter((plugin) => standardPaths.has(plugin.pluginPath));
    const extending = named.filter((plugin) => !plugin.hasCode);
    const standardOf = (plugin) => standardPaths.get(plugin.pluginPath);
    const extended = new Set(extending.map(standardOf));
    const replaced = new Set(named.filter((plugin) => plugin.hasCode).map(standardOf));
    const changed = /* @__PURE__ */ new Set([...extended, ...this.extendedPlugins, ...this.replacedPlugins]);
    this.extendedPlugins = extended;
    this.replacedPlugins = replaced;
    for (const [type, { pluginPath }] of Array.from(this.scoreboards)) {
      if (replaced.has(pluginPath)) this.scoreboards.delete(type);
    }
    for (const pluginPath of changed) {
      if (!replaced.has(pluginPath)) await this.registerScoreboard(pluginPath, pluginPath.split("/").pop());
    }
    for (const plugin of plugins.filter((other) => !extending.includes(other))) {
      const type = plugin.pluginPath.split("/").pop();
      const other = this.scoreboards.get(type);
      if (other) {
        refuse(plugin, `the name "${type}" is already used by ${other.pluginPath}`);
        continue;
      }
      await this.registerScoreboard(plugin.pluginPath, type, plugin);
      const { delegateTo } = plugin.configModule.default || plugin.configModule;
      if (delegateTo && !this.scoreboards.get(type)?.dataHelper) {
        this.scoreboards.delete(type);
        refuse(plugin, `it extends ${delegateTo}, which is not installed or cannot be extended`);
      }
    }
  }
  /** Register the instances that are new or changed, and forget those that are gone. */
  async registerInstances() {
    this.refusedInstances = [];
    const present = /* @__PURE__ */ new Set();
    for (const core of this.getAllScoreboards().filter(({ config: config2 }) => config2?.instances)) {
      const plugin = instancesNameOf(core);
      for (const { folderName, folder, name, signature, error } of listInstances(plugin)) {
        const type = `${plugin}/${folderName}`;
        if (error) {
          this.refusedInstances.push({ plugin: `settings/${type}`, message: error });
          continue;
        }
        present.add(type);
        if (this.instanceSignatures.get(type) === signature) continue;
        await this.registerScoreboard(`settings/${type}`, type, {
          dropin: true,
          instanceFolder: folder,
          helpersModule: null,
          configModule: { default: {
            name: `${name} - ${core.config.name}`,
            instanceOf: core.type,
            instanceName: name,
            delegateTo: core.pluginPath
          } }
        });
        this.instanceSignatures.set(type, signature);
      }
    }
    for (const [type, { config: config2, parentType }] of Array.from(this.scoreboards)) {
      if (config2?.instanceOf && !present.has(parentType || type)) this.scoreboards.delete(type);
    }
    for (const type of this.instanceSignatures.keys()) {
      if (!present.has(type)) this.instanceSignatures.delete(type);
    }
  }
  /** Create an instance of the plugin `type`, from its template. */
  async createInstance(type, name) {
    const core = this.scoreboards.get(type);
    if (!isCore(core?.config)) return { success: false, message: `${type} has no instances` };
    const files = templateFiles(core.pluginPath, pluginFolderOf(core.pluginPath));
    const result = createInstance(instancesNameOf(core), { name, files });
    if (result.success) await this.refreshDropins();
    return result;
  }
  /**
   * Copy an instance under a new name: its files, and its settings with the values given on top. What is saved for the
   * instance itself does not change.
   */
  async copyInstance(type, name, values = {}, fop = "") {
    const source = this.instanceAt(type);
    if (!source) return { success: false, message: `${type} is not an instance` };
    const stored = this.storedOptions(source.instance);
    const { payload } = savedOptionEntries(source.config.options, stored.entries, values, fop);
    const result = createInstance(instancesNameOf(this.scoreboards.get(source.config.instanceOf)), {
      name,
      files: filesIn(source.instance.filesFolder),
      options: payload.options
    });
    if (result.success) await this.refreshDropins();
    return result;
  }
  /** Delete an instance: its settings and its files. */
  async deleteInstance(type) {
    const source = this.instanceAt(type);
    if (!source) return { success: false, message: `${type} is not an instance` };
    const result = deleteInstance(source.instance);
    if (result.success) await this.refreshDropins();
    return result;
  }
  /** An instance as a zip file, for another tracker: what is saved, without the passwords. */
  downloadInstance(type) {
    const source = this.instanceAt(type);
    if (!source) return { success: false, message: `${type} is not an instance` };
    const { instance } = source;
    const secretKeys = source.config.options.filter((option) => option.type === "password").map((option) => option.key);
    return {
      success: true,
      binary: true,
      buffer: instanceZip(instance, secretKeys).toString("base64"),
      contentType: "application/zip",
      filename: `${instance.address.replace("/", "-")}.zip`
    };
  }
  instanceAt(type) {
    const scoreboard = this.scoreboards.get(type);
    return scoreboard?.config?.instanceOf && !scoreboard.isSubPage ? scoreboard : null;
  }
  /** What is wrong in the plugins folder, for the home page */
  getDropinProblems() {
    return [...dropinErrors(), ...[...this.refusedDropins, ...this.refusedInstances].map((refused) => ({ ...refused, previousInUse: false }))];
  }
  /** Where the browser finds the pages of a scoreboard: those of a drop-in, or null for the pages in the build */
  getDropinPages(scoreboard) {
    const provider = scoreboard.config?.delegateTo ? providerAt(scoreboard.config.delegateTo) : scoreboard.runtimePaths;
    return provider?.dropin ? provider.pages : null;
  }
  async refreshRuntimePlugins() {
    const runtimePlugins = await discoverRuntimePlugins({ verbose: false });
    if (runtimePlugins.size === 0) {
      this.lastRuntimeSignature = "";
      return;
    }
    const signatureParts = [];
    for (const [pluginPath, paths] of Array.from(runtimePlugins).sort(([a], [b]) => a.localeCompare(b))) {
      let configMtime = 0;
      let helpersMtime = 0;
      try {
        configMtime = statSync(paths.configPath).mtimeMs;
      } catch {
      }
      if (paths.helpersPath) {
        try {
          helpersMtime = statSync(paths.helpersPath).mtimeMs;
        } catch {
        }
      }
      signatureParts.push(`${pluginPath}|${configMtime}|${helpersMtime}`);
    }
    const signature = signatureParts.join("\n");
    if (signature === this.lastRuntimeSignature) {
      return;
    }
    this.lastRuntimeSignature = signature;
    for (const [type, scoreboard] of Array.from(this.scoreboards.entries())) {
      if (scoreboard.runtime) {
        this.scoreboards.delete(type);
      }
    }
    for (const [pluginPath, paths] of runtimePlugins) {
      const folderName = pluginPath.split("/").pop();
      await this.registerScoreboard(pluginPath, folderName, paths);
    }
  }
  async reloadScoreboard(type) {
    const existing = this.scoreboards.get(type);
    if (!existing) {
      return false;
    }
    await this.registerScoreboard(
      existing.pluginPath,
      existing.folderName,
      existing.runtime ? existing.runtimePaths : null
    );
    return this.scoreboards.has(type);
  }
  /**
   * Register a single scoreboard plugin
   * @param {string} pluginPath - Path relative to plugins/ (e.g., "books/iwf-startbook")
   * @param {string} folderName - Folder name (e.g., "iwf-startbook")
   * @param {Object|null} runtimePaths - Paths for runtime-discovered plugins, drop-ins and instances
   */
  async registerScoreboard(pluginPath, folderName = null, runtimePaths = null) {
    if (!folderName) {
      folderName = pluginPath;
    }
    try {
      let config2, configModule, helpersModule;
      let extending = null;
      if (runtimePaths?.dropin) {
        configModule = runtimePaths.configModule;
        config2 = configModule.default || configModule;
        helpersModule = runtimePaths.helpersModule;
      } else if (runtimePaths) {
        try {
          const configMtime = statSync(runtimePaths.configPath).mtimeMs;
          const configUrl = toFileUrl(runtimePaths.configPath, configMtime) || `${pathToFileURL(runtimePaths.configPath).href}?t=${configMtime}`;
          configModule = await importFile(configUrl);
          config2 = configModule.default || configModule;
          if (runtimePaths.helpersPath) {
            const helpersMtime = statSync(runtimePaths.helpersPath).mtimeMs;
            const helpersUrl = toFileUrl(runtimePaths.helpersPath, helpersMtime) || `${pathToFileURL(runtimePaths.helpersPath).href}?t=${helpersMtime}`;
            helpersModule = await importFile(helpersUrl);
          }
        } catch (importErr) {
          console.error(`[ScoreboardRegistry] Failed to import runtime plugin ${pluginPath}:`, importErr.message);
          return;
        }
      } else {
        configModule = configModules[`../../plugins/${pluginPath}/config.js`];
        if (!configModule) {
          console.warn(`[ScoreboardRegistry] Skipping ${pluginPath}: no config.js`);
          return;
        }
        config2 = configModule.default || configModule;
        helpersModule = helperModules[`../../plugins/${pluginPath}/helpers.data.js`];
        if (this.extendedPlugins.has(pluginPath)) {
          const own = dropinAt(userPluginPath(pluginPath)).configModule;
          config2 = extendStandardConfig(config2, own.default || own);
          if (own.calculateScore && helpersModule?.createHelpers) extending = own;
        }
      }
      const baseConfig = baseConfigOf(config2);
      const extendsCore = isCore(baseConfig);
      config2 = clonePluginConfig(extendsCore ? inheritCoreConfig(this.withUserChanges(config2.delegateTo, baseConfig), config2) : config2);
      if (!config2.pages && baseConfig?.pages && !functionsOf(helpersModule).dataHelper) config2.pages = baseConfig.pages;
      const type = folderName;
      const codeFolder = pluginFolderOf(runtimePaths?.instanceFolder ? config2.delegateTo : pluginPath);
      const translations = await readPluginTranslations(codeFolder) ?? (config2.delegateTo ? await readPluginTranslations(pluginFolderOf(config2.delegateTo)) : null);
      let instance = null;
      if (!isCore(config2)) {
        const originalConfig = config2;
        const pluginFolder = codeFolder;
        const folder = runtimePaths?.instanceFolder || defaultInstanceFolder(type);
        if (!runtimePaths?.instanceFolder && !existsSync(folder)) {
          let files = templateFiles(pluginPath, pluginFolder);
          if (files.length === 0 && extendsCore) files = templateFiles(config2.delegateTo, pluginFolderOf(config2.delegateTo));
          if (files.length > 0) writeInstance(folder, { files });
        }
        const saved = loadRuntimeConfigOverride(join$1(folder, SETTINGS_FILE));
        if (saved) {
          protectStoredSecrets(saved, config2);
          const overrideResult = applyConfigOverrideDefaults(config2, saved.config);
          config2 = overrideResult.config;
          if (overrideResult.overriddenKeys.length > 0) {
            console.log(`[ScoreboardRegistry] Applied ${saved.path}: ${overrideResult.overriddenKeys.join(", ")}`);
          }
        }
        instance = instanceContext({ address: type, name: config2.instanceName, folder, pluginFolder, originalConfig, config: config2, translations });
      }
      const functions = isCore(config2) ? functionsOf(null) : this.pluginFunctions({ type, config: config2, configModule, helpersModule, extending, extendsCore, instance });
      const texts = helpersModule?.TEXTS || config2.delegateTo && helpersAt(config2.delegateTo)?.TEXTS || null;
      this.scoreboards.set(type, {
        type,
        folderName,
        pluginPath,
        config: config2,
        instance,
        texts,
        translations,
        ...functions,
        path: `../../plugins/${pluginPath}`,
        runtime: !!runtimePaths,
        runtimePaths
      });
      console.log(`[ScoreboardRegistry] Registered: ${type} (path: ${pluginPath}${runtimePaths ? ", runtime" : ""}${functions.handleAction ? ", has actions" : ""})`);
      if (!isCore(config2) && config2.pages && Array.isArray(config2.pages)) {
        for (const page of config2.pages) {
          if (!page.key || !page.component) {
            console.warn(`[ScoreboardRegistry] ${type}: invalid page entry (missing key or component)`);
            continue;
          }
          const pageConfig = {
            ...config2,
            name: page.name || config2.name,
            icon: page.icon,
            pageComponent: page.component,
            isSubPage: true,
            parentType: type
          };
          for (const pageType of pageTypes(type, page.key, { extendsCore })) {
            this.scoreboards.set(pageType, {
              type: pageType,
              folderName,
              pluginPath,
              config: pageConfig,
              instance,
              texts,
              translations,
              ...functions,
              path: `../../plugins/${pluginPath}`,
              runtime: !!runtimePaths,
              runtimePaths,
              isSubPage: true,
              parentType: type
            });
            console.log(`[ScoreboardRegistry] Registered sub-page: ${pageType} (parent: ${type}, component: ${page.component})`);
          }
        }
      }
    } catch (err) {
      console.error(`[ScoreboardRegistry] Failed to register ${pluginPath}:`, err);
    }
  }
  /**
   * The functions of a plugin for one instance: those of its helpers.data.js, or of the plugin that it extends.
   * `createHelpers(calculateScore, { instance, exports })` is called once for each instance; `exports` is everything that the
   * config.js of an extension provides.
   */
  pluginFunctions({ type, config: config2, configModule, helpersModule, extending, extendsCore, instance }) {
    const create = (module, exports) => functionsOf(module.createHelpers(exports.calculateScore || null, { instance, exports }), instance);
    const own = functionsOf(helpersModule, instance);
    if (extending) return { ...own, dataHelper: create(helpersModule, extending).dataHelper };
    if (own.dataHelper) return own;
    if (helpersModule?.createHelpers) return create(helpersModule, configModule);
    if (!config2.delegateTo) return own;
    const base = helpersAt(config2.delegateTo);
    try {
      if (base?.createHelpers) return { ...create(base, configModule), ...own.handleAction ? { handleAction: own.handleAction } : {} };
      if (extendsCore) return functionsOf(base, instance);
      console.warn(`[ScoreboardRegistry] ${type}: base plugin ${config2.delegateTo} has no createHelpers export`);
    } catch (error) {
      console.error(`[ScoreboardRegistry] ${type}: delegation failed:`, error.message);
    }
    return own;
  }
  /** the configuration of a standard plugin, with the changes made by the config.js that the user has under its name */
  withUserChanges(pluginPath, config2) {
    if (!this.extendedPlugins.has(pluginPath)) return config2;
    const own = dropinAt(userPluginPath(pluginPath)).configModule;
    return extendStandardConfig(config2, own.default || own);
  }
  /** The configuration of a standard plugin as delivered, whatever the user has under its name; null for the other plugins. */
  getStandardConfig(pluginPath) {
    const configModule = standardConfigAt(standardPaths.get(pluginPath) || pluginPath);
    return configModule?.default || configModule || null;
  }
  /**
   * Get scoreboard by type
   */
  getScoreboard(type) {
    return this.scoreboards.get(type);
  }
  /**
   * Persist the supplied option values as defaults for `type` by writing
   * (or updating) config-override.json5 in the folder of the instance. Only keys that the
   * plugin actually declares as options are saved.
   *
   * Options declared `perPlatform: true` are saved for the platform `fop` only, when one is given; the values
   * saved for the other platforms are kept.
   *
   * Returns { success, path, savedKeys } on success or { success: false, error }.
   */
  saveOptionDefaults(type, suppliedOptions = {}, fop = "") {
    const scoreboard = this.scoreboards.get(type);
    if (!scoreboard) {
      return { success: false, error: "plugin_not_found" };
    }
    const declaredOptions = Array.isArray(scoreboard.config?.options) ? scoreboard.config.options : [];
    if (declaredOptions.length === 0) {
      return { success: false, error: "no_options_declared" };
    }
    if (!scoreboard.instance) {
      return { success: false, error: "no_instance" };
    }
    const writePath = scoreboard.instance.settingsFile;
    let stored;
    try {
      stored = this.storedOptions(scoreboard.instance);
    } catch (err) {
      return { success: false, error: "read_failed", message: `Could not read ${writePath}: ${err.message}` };
    }
    let savedKeys;
    let payload;
    try {
      ({ savedKeys, payload } = savedOptionEntries(declaredOptions, stored.entries, suppliedOptions, fop));
    } catch (err) {
      return { success: false, error: "encryption_failed", message: `Could not encrypt a saved secret: ${err.message}` };
    }
    if (savedKeys.length === 0) {
      return { success: false, error: "no_matching_options" };
    }
    try {
      writeOverrideFile(writePath, { ...stored.settings, ...payload });
    } catch (err) {
      return { success: false, error: "write_failed", message: err.message };
    }
    return { success: true, path: writePath, savedKeys };
  }
  /**
   * What is saved for an instance, as stored (secrets still encrypted): the entries by key, which have the values of all the
   * platforms, and what the file has besides the options, such as the name of an instance.
   */
  storedOptions({ settingsFile }) {
    const { options = [], ...settings } = existsSync(settingsFile) && JSON5.parse(readFileSync(settingsFile, "utf8")) || {};
    return { settings, entries: new Map(options.filter((entry) => entry?.key).map((entry) => [entry.key, entry])) };
  }
  /**
   * Get base scoreboard if this scoreboard delegates to another
   * Returns null if no delegation or base not found
   */
  getBaseScoreboard(type) {
    const scoreboard = this.scoreboards.get(type);
    if (!scoreboard?.config?.delegateTo) return null;
    const basePath = scoreboard.config.delegateTo;
    for (const [baseType, baseScoreboard] of this.scoreboards) {
      if (baseScoreboard.pluginPath === basePath) {
        return baseScoreboard;
      }
    }
    return null;
  }
  /**
   * Get all registered scoreboards
   */
  getAllScoreboards() {
    return Array.from(this.scoreboards.values());
  }
  /**
   * Check if any registered scoreboard requires pictures
   */
  anyScoreboardRequiresPictures() {
    for (const scoreboard of this.scoreboards.values()) {
      if (scoreboard.config && scoreboard.config.requiresPictures === true) {
        return true;
      }
    }
    return false;
  }
  /**
   * Process data for a specific scoreboard type
   * 
   * Resource preconditions (config.requires) are checked only on cache miss.
   * If a valid cache entry exists, resources were already loaded when it was built.
   */
  async processData(type, fopName, options = {}) {
    const scoreboard = this.getScoreboard(type);
    if (!scoreboard) {
      throw new Error(`Unknown scoreboard type: ${type}`);
    }
    if (!scoreboard.dataHelper) {
      throw new Error(`Scoreboard ${type} has no data helper`);
    }
    const requires = scoreboard.config?.requires || [];
    if (requires.length > 0) {
      const ready = await competitionHub.ensurePluginPreconditions(requires);
      if (!ready) {
        if (scoreboard.config.category !== "documents") {
          return { status: "waiting", message: waitingMessage(options.lang || options.language) };
        }
        const missing = competitionHub.checkPluginPreconditions(requires);
        console.warn(`[ScoreboardRegistry] ${type} produced without ${missing.join(", ")}: not received from OWLCMS`);
      }
    }
    return scoreboard.dataHelper(fopName, options);
  }
  /**
   * Flush all plugin caches
   * Called when OWLCMS establishes a new connection to clear stale cached data
   */
  flushCaches() {
    const newEpoch = bumpCacheEpoch();
    console.log(`[ScoreboardRegistry] Cache epoch bumped to ${newEpoch} (was ${newEpoch - 1})`);
    return newEpoch;
  }
}
const scoreboardRegistry = new ScoreboardRegistry();

export { CATEGORY_TEXTS as C, LANGUAGE_COOKIE as L, translatedSections as a, homeTexts as b, cardTexts as c, homePageState as d, LANGUAGE_HEADER as e, saveOptionFile as f, translatedResult as g, homePageLanguage as h, isCore as i, pluginFile as j, contentTypeOf as k, fillText as l, messageText as m, optionFileChoices as o, pageTexts as p, registerCache as r, scoreboardRegistry as s, translatedDialog as t };
//# sourceMappingURL=scoreboard-registry-B9U-b89-.js.map
